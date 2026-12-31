package com.misgastos.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.misgastos.model.AuditoriaLog;
import com.misgastos.model.Usuario;
import com.misgastos.service.AuditoriaService;
import com.misgastos.service.UsuarioService;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.stream.LongStream;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

/** DEC-098: la pantalla nueva consulta igual y solo cambia cómo se muestra. Datos inventados. */
class RegistroCambiosPantallaTest {

    private static final LocalDate HOY = LocalDate.now();

    private final AuditoriaService servicio = mock(AuditoriaService.class);
    private final UsuarioService usuarios = mock(UsuarioService.class);
    private RegistroCambiosController controlador;
    private Stage ventana;

    @BeforeEach
    void abrir() throws Exception {
        try {
            Platform.startup(() -> { });
        } catch (IllegalStateException e) {
            // JavaFX ya estaba encendido por otra prueba
        }
        Platform.setImplicitExit(false);
        when(usuarios.listarTodos()).thenReturn(List.of(usuario(7, "Pedro"), usuario(3, "Laura")));
        when(servicio.listarAcciones()).thenReturn(List.of("BORRAR_GASTO", "LOGIN", "TAREA_CREADA"));
        when(servicio.buscar(any(), any(), any(), any())).thenReturn(List.of(
            registro(4, "Laura", "LOGIN", "Inicio de sesión exitoso"),
            registro(3, "Pedro", "BORRAR_GASTO", "Borrado a la papelera del gasto 498 (cafetería): 2 x $15.000 = $30.000, "
                + "Insumos Operacion / refrigerios, fecha 2026-12-27, sin beneficiario"),
            registro(2, "Laura", "TAREA_CREADA", "Tarea «Pagar servicios» para Laura"),
            registro(1, "Laura", "TAREA_BORRADA", null)));
        enPantalla(() -> {
            controlador = new RegistroCambiosController();
            ReflectionTestUtils.setField(controlador, "auditoriaService", servicio);
            ReflectionTestUtils.setField(controlador, "usuarioService", usuarios);
            FXMLLoader fxml = new FXMLLoader(getClass().getResource("/fxml/registro-cambios.fxml"));
            fxml.setControllerFactory(t -> controlador);
            Parent raiz = fxml.load();
            ventana = new Stage();
            ventana.setX(-4000);
            ventana.setScene(new Scene(raiz, 1080, 590));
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
    void abreConLosUltimos30DiasYUnaSolaConsulta() {
        verify(servicio, times(1)).buscar(null, null, HOY.minusDays(30), HOY);
        assertThat(texto("lblResultados")).isEqualTo("4 registros");
        assertThat(texto("lblDetalleAccion")).isEqualTo("Inicio de sesión");
        assertThat(this.<Node>campo("btnQuitarFiltros").isVisible()).isFalse();
        assertThat(this.<Node>campo("boxFechas").isVisible()).isFalse();
    }

    @Test
    void elegirUnaFilaMuestraTodoYSoloLasEliminacionesVanEnRojo() throws Exception {
        elegirFila(1);
        assertThat(texto("lblDetalleUsuario")).isEqualTo("Pedro");
        assertThat(texto("lblDetalleFecha")).endsWith(":23");
        assertThat(texto("lblDetalle")).endsWith("sin beneficiario");
        assertThat(this.<Label>campo("lblDetalleAccion").getStyleClass()).contains("reg-eliminacion");
        elegirFila(2);
        assertThat(this.<Label>campo("lblDetalleAccion").getStyleClass()).doesNotContain("reg-eliminacion");
        elegirFila(3);
        assertThat(texto("lblDetalle")).isEqualTo("(sin detalle)");
        assertThat(ventana.getScene().getRoot().lookupAll(".table-cell.reg-eliminacion")).hasSize(2);
    }

    @Test
    void elBuscadorNoDistingueTildesNiVuelveALaBase() throws Exception {
        clearInvocations(servicio);
        enPantalla(() -> {
            this.<TextField>campo("txtBuscar").setText("CAFETERIA");
            return null;
        });
        assertThat(filas()).extracting(AuditoriaLog::getId).containsExactly(3L);
        assertThat(texto("lblResultados")).isEqualTo("1 registro");
        verify(servicio, times(0)).buscar(any(), any(), any(), any());
        assertThat(this.<Node>campo("btnQuitarFiltros").isVisible()).isTrue();
        enPantalla(() -> {
            controlador.handleQuitarFiltros();
            return null;
        });
        assertThat(filas()).hasSize(4);
        verify(servicio, times(1)).buscar(null, null, HOY.minusDays(30), HOY);
    }

    @Test
    void losFiltrosSeAplicanSolos() throws Exception {
        poner("cmbUsuario", "Pedro");
        verify(servicio).buscar(7L, null, HOY.minusDays(30), HOY);
        poner("cmbAccion", "Borrar gasto (a la papelera)");
        verify(servicio).buscar(7L, "BORRAR_GASTO", HOY.minusDays(30), HOY);
        clearInvocations(servicio);
        poner("cmbFechas", "Hoy");
        verify(servicio, times(1)).buscar(7L, "BORRAR_GASTO", HOY, HOY);
        poner("cmbFechas", "Elegir fechas");
        assertThat(this.<Node>campo("boxFechas").isVisible()).isTrue();
        enPantalla(() -> {
            this.<DatePicker>campo("dpDesde").setValue(HOY.plusDays(1));
            return null;
        });
        assertThat(filas()).isEmpty();
        assertThat(texto("lblVacio")).contains("Revisa las fechas");
    }

    @Test
    void muestraHasta1000PeroElBuscadorRevisaTodos() throws Exception {
        List<AuditoriaLog> muchos = LongStream.rangeClosed(1, 1200)
            .mapToObj(i -> registro(i, "Laura", "LOGIN", "registro " + i + ".")).toList();
        when(servicio.buscar(any(), any(), any(), any())).thenReturn(muchos);
        poner("cmbFechas", "Hoy");
        assertThat(filas()).hasSize(1000);
        assertThat(texto("lblResultados")).contains("1.000", "1.200");
        enPantalla(() -> {
            this.<TextField>campo("txtBuscar").setText("registro 1150.");
            return null;
        });
        assertThat(filas()).extracting(AuditoriaLog::getId).containsExactly(1150L);
    }

    @Test
    void laFechaSeOrdenaPorFechaYNoComoTexto() {
        TableView<AuditoriaLog> tabla = campo("tablaRegistros");
        @SuppressWarnings("unchecked")
        TableColumn<AuditoriaLog, String> fecha = (TableColumn<AuditoriaLog, String>) tabla.getColumns().get(0);
        assertThat(List.of("01/12/2026 08:00", "", "30/11/2026 21:00", "01/12/2026 07:59").stream()
            .sorted(fecha.getComparator()).toList())
            .containsExactly("", "30/11/2026 21:00", "01/12/2026 07:59", "01/12/2026 08:00");
    }

    private List<AuditoriaLog> filas() {
        return this.<TableView<AuditoriaLog>>campo("tablaRegistros").getItems();
    }

    private void elegirFila(int fila) throws Exception {
        enPantalla(() -> {
            this.<TableView<AuditoriaLog>>campo("tablaRegistros").getSelectionModel().clearAndSelect(fila);
            return null;
        });
    }

    private void poner(String combo, String valor) throws Exception {
        enPantalla(() -> {
            assertThat(this.<ComboBox<String>>campo(combo).getItems()).contains(valor);
            this.<ComboBox<String>>campo(combo).setValue(valor);
            return null;
        });
    }

    private static Usuario usuario(long id, String nombre) {
        Usuario u = new Usuario();
        u.setId(id);
        u.setUsername(nombre);
        return u;
    }

    private static AuditoriaLog registro(long id, String usuario, String accion, String detalle) {
        AuditoriaLog r = new AuditoriaLog();
        r.setId(id);
        r.setUsuario(usuario(1, usuario));
        r.setAccion(accion);
        r.setDetalles(detalle);
        r.setFecha(LocalDateTime.of(2026, 12, 28, 10, 28, 23));
        return r;
    }

    private String texto(String etiqueta) {
        return this.<Label>campo(etiqueta).getText();
    }

    @SuppressWarnings("unchecked")
    private <T> T campo(String nombre) {
        return (T) ReflectionTestUtils.getField(controlador, nombre);
    }

    private static <T> T enPantalla(Callable<T> accion) throws Exception {
        FutureTask<T> tarea = new FutureTask<>(accion);
        Platform.runLater(tarea);
        return tarea.get(20, TimeUnit.SECONDS);
    }
}
