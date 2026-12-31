package com.misgastos.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.misgastos.model.Billetero;
import com.misgastos.model.Ventana;
import com.misgastos.service.BilleteroService;
import com.misgastos.service.ControlPermisos;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import javafx.application.Platform;
import javafx.event.Event;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationContext;
import org.springframework.test.util.ReflectionTestUtils;

/** DEC-088: el diseño nuevo de Billeteros conserva búsquedas, totales, permisos y guardado. */
class GestionBilleterosPantallaTest {

    private static final YearMonth ESTE_MES = YearMonth.now();

    private final BilleteroService servicio = mock(BilleteroService.class);
    private final ControlPermisos permisos = mock(ControlPermisos.class);
    private final List<Billetero> guardados = new ArrayList<>();
    private GestionBilleterosController controlador;
    private Stage ventana;

    @BeforeEach
    void abrir() throws Exception {
        try {
            Platform.startup(() -> { });
        } catch (IllegalStateException e) {
            // JavaFX ya estaba encendido por otra prueba
        }
        Platform.setImplicitExit(false);
        guardados.add(registro(2L, ESTE_MES.atDay(2), 9_000_000, 9_800_000));
        guardados.add(registro(1L, ESTE_MES.atDay(1), 10_000_000, 8_500_000));
        guardados.add(registro(3L, ESTE_MES.minusMonths(1).atDay(5), 7_000_000, 5_000_000));
        when(servicio.listarTodos()).thenAnswer(l -> List.copyOf(guardados));
        when(servicio.buscarPorRangoFechas(any(), any())).thenAnswer(l -> guardados.stream()
                .filter(b -> !b.getFecha().isBefore(l.getArgument(0)) && !b.getFecha().isAfter(l.getArgument(1)))
                .toList());
        Map<String, BigDecimal> totales = Map.of("billetero", BigDecimal.TEN, "premios", BigDecimal.ONE,
                "diferencia", BigDecimal.valueOf(9));
        when(servicio.obtenerTotales()).thenReturn(totales);
        when(servicio.obtenerTotalesPorFechas(any(), any())).thenReturn(totales);
        mostrar(true);
    }

    private void mostrar(boolean administrador) throws Exception {
        when(permisos.puedeAdministrar(Ventana.BILLETEROS)).thenReturn(administrador);
        enPantalla(() -> {
            controlador = new GestionBilleterosController();
            ReflectionTestUtils.setField(controlador, "billeteroService", servicio);
            ReflectionTestUtils.setField(controlador, "controlPermisos", permisos);
            ApplicationContext contexto = mock(ApplicationContext.class);
            when(contexto.getBean(ModalBilleteroController.class)).thenAnswer(l -> {
                ModalBilleteroController formulario = new ModalBilleteroController();
                ReflectionTestUtils.setField(formulario, "billeteroService", servicio);
                return formulario;
            });
            ReflectionTestUtils.setField(controlador, "springContext", contexto);
            FXMLLoader fxml = new FXMLLoader(getClass().getResource("/fxml/gestion-billeteros.fxml"));
            fxml.setControllerFactory(t -> controlador);
            Parent raiz = fxml.load();
            if (ventana != null) {
                ventana.close();
            }
            ventana = new Stage();
            ventana.setX(-4000);
            ventana.setScene(new Scene(raiz, 1070, 590));
            ventana.getScene().getStylesheets().add(getClass().getResource("/css/styles.css").toExternalForm());
            ventana.show();
            return null;
        });
    }

    @AfterEach
    void cerrar() throws Exception {
        enPantalla(() -> {
            ventana.close();
            return null;
        });
    }

    @Test
    void abreEnElMesActual() throws Exception {
        assertThat(fechas()).containsExactly(ESTE_MES.atDay(2), ESTE_MES.atDay(1));
        assertThat(texto("lblTotalRegistros")).isEqualTo("2 registros");
        assertThat(this.<Label>campo("lblMes").getText()).endsWith(String.valueOf(ESTE_MES.getYear()));
        assertThat(this.<Node>campo("btnEsteMes").isVisible()).isFalse();
    }

    @Test
    void actualizarConservaElMesYLaBusqueda() throws Exception {
        llamar("handleMesAnterior");
        assertThat(fechas()).containsExactly(ESTE_MES.minusMonths(1).atDay(5));
        enPantalla(() -> {
            this.<TextField>campo("txtBuscar").setText("no existe");
            return null;
        });
        llamar("handleRefresh");
        assertThat(fechas()).isEmpty();
        assertThat(texto("lblTotalRegistros")).isEqualTo("0 registros");
        enPantalla(() -> {
            this.<TextField>campo("txtBuscar").clear();
            return null;
        });
        assertThat(fechas()).containsExactly(ESTE_MES.minusMonths(1).atDay(5));
    }

    @Test
    void enRangoSePuedeVerTodoYAvisaSiLasFechasEstanAlReves() throws Exception {
        llamar("handlePorRango");
        llamar("handleTodo");
        assertThat(fechas()).hasSize(3);
        enPantalla(() -> {
            this.<DatePicker>campo("dpFechaHasta").setValue(ESTE_MES.atDay(1));
            this.<DatePicker>campo("dpFechaDesde").setValue(ESTE_MES.atDay(2));
            return null;
        });
        assertThat(this.<Node>campo("lblAvisoRango").isVisible()).isTrue();
        llamar("handlePorMes");
        assertThat(this.<Node>campo("lblAvisoRango").isVisible()).isFalse();
        assertThat(fechas()).hasSize(2);
    }

    @Test
    void eliminarEImportarSoloLosVeElAdministrador() throws Exception {
        assertThat(opciones()).containsExactly("Editar", "Eliminar");
        assertThat(this.<MenuItem>campo("opImportarExcel").isVisible()).isTrue();
        mostrar(false);
        assertThat(opciones()).containsExactly("Editar");
        assertThat(this.<MenuItem>campo("opImportarExcel").isVisible()).isFalse();
    }

    @Test
    void guardaDesdeElPanelInferiorYLoCierra() throws Exception {
        when(servicio.guardar(any())).thenAnswer(l -> {
            Billetero nuevo = l.getArgument(0);
            nuevo.setId(9L);
            nuevo.calcularDiferencia();
            guardados.add(0, nuevo);
            return nuevo;
        });
        llamar("handleNuevo");
        ModalBilleteroController formulario = campo("formulario");
        assertThat(this.<Node>campo("panelInferior").isVisible()).isTrue();
        assertThat(formulario.tieneCambios()).isFalse();

        enPantalla(() -> ReflectionTestUtils.invokeMethod(formulario, "handleGuardar"));
        verify(servicio, never()).guardar(any()); // vacío: avisa y no guarda

        enPantalla(() -> {
            this.<TextField>de(formulario, "txtBilletero").setText("12000000");
            this.<TextField>de(formulario, "txtPremios").setText("9500000");
            return null;
        });
        assertThat(formulario.tieneCambios()).isTrue();
        assertThat(this.<TextField>de(formulario, "txtDiferencia").getText()).isEqualTo("2,500,000");
        enPantalla(() -> ReflectionTestUtils.invokeMethod(formulario, "handleGuardar"));

        assertThat(guardados.get(0).getBilletero()).isEqualByComparingTo("12000000");
        assertThat(guardados.get(0).getPremios()).isEqualByComparingTo("9500000");
        assertThat(this.<Node>campo("panelInferior").isVisible()).isFalse();
        assertThat(fechas()).hasSize(3);
    }

    @Test
    void ctrlNAbreNuevoSinBorrarLoEscritoYSeQuitaAlSalir() throws Exception {
        KeyCombination ctrlN = new KeyCodeCombination(KeyCode.N, KeyCombination.SHORTCUT_DOWN);
        Scene escena = ventana.getScene();
        pulsarCtrlN();
        ModalBilleteroController formulario = campo("formulario");
        assertThat(formulario.esNuevo()).isTrue();

        enPantalla(() -> {
            this.<TextField>de(formulario, "txtBilletero").setText("5000");
            return null;
        });
        pulsarCtrlN();
        assertThat(this.<ModalBilleteroController>campo("formulario")).isSameAs(formulario);
        assertThat(this.<TextField>de(formulario, "txtBilletero").getText()).isEqualTo("5,000");

        enPantalla(() -> {
            escena.setRoot(new VBox());
            return null;
        });
        assertThat(escena.getAccelerators()).doesNotContainKey(ctrlN);
    }

    private void pulsarCtrlN() throws Exception {
        enPantalla(() -> {
            Event.fireEvent(this.<Node>campo("txtBuscar"),
                    new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.N, false, true, false, false));
            return null;
        });
    }

    @Test
    void cancelarNoGuarda() throws Exception {
        enPantalla(() -> ReflectionTestUtils.invokeMethod(controlador, "handleEditar", guardados.get(0)));
        ModalBilleteroController formulario = campo("formulario");
        assertThat(this.<TextField>de(formulario, "txtPremios").getText()).isEqualTo("9,800,000");
        enPantalla(() -> ReflectionTestUtils.invokeMethod(formulario, "handleCancelar"));
        assertThat(this.<Node>campo("panelInferior").isVisible()).isFalse();
        verify(servicio, never()).guardar(any());
    }

    private List<String> opciones() throws Exception {
        return enPantalla(() -> {
            Supplier<Billetero> registro = () -> guardados.get(0);
            ContextMenu menu = ReflectionTestUtils.invokeMethod(controlador, "crearMenu", registro);
            return menu.getItems().stream().map(MenuItem::getText).filter(t -> t != null).toList();
        });
    }

    private static Billetero registro(Long id, LocalDate fecha, long billetero, long premios) {
        Billetero b = new Billetero(fecha, BigDecimal.valueOf(billetero), BigDecimal.valueOf(premios));
        b.setId(id);
        return b;
    }

    private List<LocalDate> fechas() throws Exception {
        TableView<Billetero> tabla = campo("tablaBilleteros");
        return enPantalla(() -> tabla.getItems().stream().map(Billetero::getFecha).toList());
    }

    private String texto(String etiqueta) {
        return this.<Label>campo(etiqueta).getText();
    }

    private void llamar(String metodo) throws Exception {
        enPantalla(() -> ReflectionTestUtils.invokeMethod(controlador, metodo));
    }

    private <T> T campo(String nombre) {
        return de(controlador, nombre);
    }

    @SuppressWarnings("unchecked")
    private <T> T de(Object dueno, String nombre) {
        return (T) ReflectionTestUtils.getField(dueno, nombre);
    }

    private static <T> T enPantalla(Callable<T> accion) throws Exception {
        FutureTask<T> tarea = new FutureTask<>(accion);
        Platform.runLater(tarea);
        return tarea.get(30, TimeUnit.SECONDS);
    }
}
