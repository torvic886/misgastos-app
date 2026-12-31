package com.misgastos.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.misgastos.model.ClaveParametro;
import com.misgastos.model.ParametroNomina;
import com.misgastos.model.Ventana;
import com.misgastos.service.ControlPermisos;
import com.misgastos.service.ParametroNominaService;
import java.lang.reflect.Field;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.scene.text.Text;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.util.ReflectionTestUtils;

/** DEC-107: pestaña Parámetros de Nómina. Servicios simulados y valores inventados. */
class ParametrosPantallaTest {

    private static final LocalDate HOY = LocalDate.now();
    private static final int ANIO = NominaController.anioPorRevisar(HOY);
    private final Map<Class<?>, Object> servicios = new HashMap<>();
    private final Map<Class<?>, Object> controladores = new HashMap<>();
    private final ParametroNominaService parametros = servicio(ParametroNominaService.class);
    private final List<ParametroNomina> datos = new ArrayList<>();
    private Stage ventana;

    @BeforeEach
    void preparar() {
        try {
            Platform.startup(() -> { });
        } catch (IllegalStateException e) {
            // JavaFX ya estaba encendido por otra prueba
        }
        Platform.setImplicitExit(false);
        when(servicio(ControlPermisos.class).puedeAdministrar(Ventana.NOMINA)).thenReturn(true);
        for (ClaveParametro c : ClaveParametro.values()) {
            agregar(c, valorDe(c), LocalDate.of(ANIO - 1, 1, 1));
        }
        agregar(ClaveParametro.DIVISOR_HORA, 220, LocalDate.of(ANIO - 2, 7, 15));
        when(parametros.listar()).thenReturn(datos);
    }

    @AfterEach
    void cerrar() throws Exception {
        enPantalla(() -> {
            if (ventana != null) {
                ventana.close();
            }
            return null;
        });
    }

    @Test
    void abreEnLosVigentesOrdenadosPorTema() throws Exception {
        abrir(1077);
        assertThat(tabla().getItems()).hasSize(14).extracting(ParametroNomina::getClave)
                .startsWith("SALARIO_MINIMO", "AUXILIO_TRANSPORTE", "DIVISOR_HORA");
        assertThat(this.<Button>campo("btnParVigentes").getText()).isEqualTo("Vigentes hoy (14)");
        assertThat(this.<Button>campo("btnParAnteriores").getText()).isEqualTo("Anteriores (1)");
        assertThat(textos(0)).contains("Salario mínimo mensual", "Valores del año", "$ 1.000.000", "Vigente hoy");
        enPantalla(() -> {
            this.<Button>campo("btnParTodos").fire();
            return null;
        });
        assertThat(tabla().getItems()).hasSize(15);
    }

    @Test
    void elFiltroPorConceptoSigueYCuentaSoloEseConcepto() throws Exception {
        abrir(1077);
        enPantalla(() -> {
            this.<ComboBox<String>>campo("cmbConcepto").setValue("Divisor de la hora ordinaria");
            this.<Button>campo("btnParAnteriores").fire();
            return null;
        });
        assertThat(tabla().getItems()).extracting(ParametroNomina::getValor).containsExactly(220);
        assertThat(this.<Button>campo("btnParTodos").getText()).isEqualTo("Todos (2)");
    }

    @Test
    void avisaSiFaltanLosValoresDelAnioYSeCallaAlTenerlos() throws Exception {
        abrir(1077);
        assertThat(this.<HBox>campo("boxAvisoAnio").isVisible()).isTrue();
        assertThat(this.<Label>campo("lblAvisoAnioDetalle").getText()).isEqualTo(
                "Sin valor de " + ANIO + ": Salario mínimo mensual y Auxilio de transporte mensual.");
        agregar(ClaveParametro.SALARIO_MINIMO, 1100000, LocalDate.of(ANIO, 1, 1));
        agregar(ClaveParametro.AUXILIO_TRANSPORTE, 110000, LocalDate.of(ANIO, 1, 1));
        enPantalla(() -> {
            ReflectionTestUtils.invokeMethod(controladores.get(NominaController.class), "cargar");
            return null;
        });
        assertThat(this.<HBox>campo("boxAvisoAnio").isVisible()).isFalse();
    }

    @Test
    void desdeDiciembreSeRevisaElAnioSiguiente() {
        assertThat(NominaController.anioPorRevisar(LocalDate.of(2026, 12, 31))).isEqualTo(2027);
        assertThat(NominaController.anioPorRevisar(LocalDate.of(2027, 1, 1))).isEqualTo(2027);
        assertThat(NominaController.anioPorRevisar(LocalDate.of(2027, 11, 30))).isEqualTo(2027);
    }

    @Test
    void elDetalleMuestraElHistorialYSigueElegidoAlActualizar() throws Exception {
        abrir(1077);
        enPantalla(() -> {
            tabla().getSelectionModel().select(2);
            return null;
        });
        assertThat(this.<Label>campo("lblDetValor").getText()).isEqualTo("210 h/mes");
        assertThat(this.<VBox>campo("boxHistorial").getChildren()).hasSize(2);
        enPantalla(() -> {
            ReflectionTestUtils.invokeMethod(controladores.get(NominaController.class), "handleActualizar");
            return null;
        });
        assertThat(tabla().getSelectionModel().getSelectedItem().getClave()).isEqualTo("DIVISOR_HORA");
    }

    @Test
    void losTresPuntosAbrenElMenuSinCambiarNada() throws Exception {
        abrir(1077);
        assertThat(menuDe(1)).containsExactly("Editar", "Poner un valor nuevo", "Eliminar");
        verify(parametros, never()).eliminar(any());
    }

    @Test
    void sinPermisoSoloSeMira() throws Exception {
        when(servicio(ControlPermisos.class).puedeAdministrar(Ventana.NOMINA)).thenReturn(false);
        abrir(1077);
        enPantalla(() -> {
            tabla().getSelectionModel().select(0);
            return null;
        });
        assertThat(this.<Button>campo("btnValorNuevo").isVisible()).isFalse();
        assertThat(this.<Button>campo("btnNuevoParametro").isVisible()).isFalse();
        assertThat(enPantalla(() -> fila(0).getContextMenu())).isNull();
    }

    @Test
    void unValorNuevoCreaOtraFilaYNoEditaLaAnterior() throws Exception {
        LocalDate enero = LocalDate.of(ANIO, 1, 1);
        abrirVentanaValorNuevo(enero);
        ModalParametroNominaController modal =
                (ModalParametroNominaController) controladores.get(ModalParametroNominaController.class);
        assertThat(((DatePicker) ReflectionTestUtils.getField(modal, "dpDesde")).getValue()).isEqualTo(enero);
        assertThat(((Label) ReflectionTestUtils.getField(modal, "lblConserva")).isVisible()).isTrue();
        enPantalla(() -> {
            ((TextField) ReflectionTestUtils.getField(modal, "txtValor")).setText("1100000");
            ReflectionTestUtils.invokeMethod(modal, "handleGuardar");
            return null;
        });
        verify(parametros).crear(ClaveParametro.SALARIO_MINIMO, 1100000, enero, "");
        verify(parametros, never()).actualizar(any(), any(), any(), any());
    }

    @Test
    void nadaSeCortaEnUnaVentanaAngosta() throws Exception {
        abrir(1000);
        List<String> cortados = enPantalla(() -> tabla().lookupAll(".table-row-cell").stream()
                .flatMap(f -> f.lookupAll(".text").stream()).map(Text.class::cast).map(Text::getText)
                .filter(t -> t.endsWith("...") || t.endsWith("…")).toList());
        assertThat(cortados).isEmpty();
        double columnas = enPantalla(() -> tabla().getColumns().stream().mapToDouble(c -> c.getWidth()).sum());
        assertThat(columnas).as("todas las columnas caben").isLessThanOrEqualTo(tabla().getWidth());
    }

    private void agregar(ClaveParametro clave, int valor, LocalDate desde) {
        ParametroNomina p = new ParametroNomina();
        p.setId(datos.size() + 1L);
        p.setClave(clave.name());
        p.setValor(valor);
        p.setFechaDesde(desde);
        datos.add(p);
    }

    private static int valorDe(ClaveParametro c) {
        return switch (c) {
            case SALARIO_MINIMO -> 1000000;
            case AUXILIO_TRANSPORTE -> 100000;
            case DIVISOR_HORA -> 210;
            case JORNADA_SEMANAL_HORAS -> 42;
            case INICIO_JORNADA_NOCTURNA -> 19;
            case FIN_JORNADA_NOCTURNA -> 6;
            case INICIO_NOCHE_DOMINICAL_FESTIVA -> 1230;
            case PCT_INCAPACIDAD_COMUN -> 6667;
            default -> 10;
        };
    }

    private void abrir(double ancho) throws Exception {
        controladores.clear();
        enPantalla(() -> {
            mostrar("/fxml/nomina.fxml", ancho, 590);
            return null;
        });
        acomodar();
        acomodar();
    }

    private void abrirVentanaValorNuevo(LocalDate desde) throws Exception {
        enPantalla(() -> {
            FXMLLoader f = mostrar("/fxml/modal-parametro-nomina.fxml", -1, -1);
            f.<ModalParametroNominaController>getController().setValorNuevo(ClaveParametro.SALARIO_MINIMO,
                    "Hoy vale $ 1.000.000, desde el 01/01/" + (ANIO - 1), desde);
            ventana.sizeToScene();
            return null;
        });
        acomodar();
    }

    private FXMLLoader mostrar(String fxml, double ancho, double alto) throws Exception {
        FXMLLoader f = new FXMLLoader(getClass().getResource(fxml));
        f.setControllerFactory(this::controlador);
        Parent raiz = f.load();
        Scene escena = new Scene(raiz, ancho, alto);
        escena.getStylesheets().add(getClass().getResource("/css/styles.css").toExternalForm());
        ventana = new Stage();
        ventana.setScene(escena);
        ventana.setOpacity(0);
        ventana.show();
        return f;
    }

    private void acomodar() throws Exception {
        enPantalla(() -> {
            ventana.getScene().getRoot().applyCss();
            ventana.getScene().getRoot().layout();
            return null;
        });
    }

    /** Controlador real con todos sus servicios simulados. */
    private Object controlador(Class<?> tipo) {
        try {
            Object c = tipo.getDeclaredConstructor().newInstance();
            for (Field campo : tipo.getDeclaredFields()) {
                if (campo.isAnnotationPresent(Autowired.class)) {
                    ReflectionTestUtils.setField(c, campo.getName(), servicio(campo.getType()));
                }
            }
            controladores.put(tipo, c);
            return c;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    @SuppressWarnings("unchecked")
    private <T> T servicio(Class<T> tipo) {
        return (T) servicios.computeIfAbsent(tipo, t -> mock(t));
    }

    @SuppressWarnings("unchecked")
    private <T> T campo(String nombre) {
        return (T) ReflectionTestUtils.getField(controladores.get(NominaController.class), nombre);
    }

    private TableView<ParametroNomina> tabla() {
        return campo("tablaParametros");
    }

    private TableRow<?> fila(int n) {
        return tabla().lookupAll(".table-row-cell").stream().map(TableRow.class::cast)
                .filter(f -> f.getIndex() == n).findFirst().orElseThrow();
    }

    private List<String> textos(int n) throws Exception {
        return enPantalla(() -> fila(n).lookupAll(".label").stream().filter(Label.class::isInstance)
                .map(l -> ((Label) l).getText()).toList());
    }

    private List<String> menuDe(int n) throws Exception {
        return enPantalla(() -> {
            ((Button) fila(n).lookup(".boton-puntos")).fire();
            ContextMenu menu = Window.getWindows().stream().filter(ContextMenu.class::isInstance)
                    .map(ContextMenu.class::cast).findFirst().orElseThrow();
            List<String> textos = menu.getItems().stream().map(MenuItem::getText).toList();
            menu.hide();
            return textos;
        });
    }

    private static <T> T enPantalla(Callable<T> accion) throws Exception {
        FutureTask<T> t = new FutureTask<>(accion);
        Platform.runLater(t);
        return t.get(20, TimeUnit.SECONDS);
    }
}
