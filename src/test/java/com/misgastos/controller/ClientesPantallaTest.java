package com.misgastos.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.misgastos.model.Cliente;
import com.misgastos.model.Ventana;
import com.misgastos.service.ClienteMovimientoService;
import com.misgastos.service.ClienteService;
import com.misgastos.service.ControlPermisos;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.event.Event;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.stage.Popup;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

/** DEC-101: buscador, filtros, selección y Deshacer de Clientes. Servicios simulados y datos inventados. */
class ClientesPantallaTest {

    private final ClienteService clientes = mock(ClienteService.class);
    private final ClienteMovimientoService movimientos = mock(ClienteMovimientoService.class);
    private final ControlPermisos permisos = mock(ControlPermisos.class);
    private final List<Cliente> lista = new ArrayList<>();
    private ClientesController controlador;
    private Stage ventana;

    @BeforeEach
    void preparar() {
        try {
            Platform.startup(() -> { });
        } catch (IllegalStateException e) {
            // JavaFX ya estaba encendido por otra prueba
        }
        Platform.setImplicitExit(false);
        lista.addAll(List.of(cliente("10000001", "ANA EJEMPLO"), cliente("10000002", "BRUNO MUÑOZ LONDOÑO"),
            cliente("10000003", "CARLA PRUEBA")));
        when(clientes.listarTodos()).thenAnswer(i -> List.copyOf(lista));
        when(movimientos.contar(any(), any())).thenReturn(
            Map.of("10000002", new ClienteMovimientoService.Conteo(1, 6, 2)));
        when(permisos.puedeAdministrar(Ventana.CLIENTES)).thenReturn(true);
    }

    @AfterEach
    void cerrar() throws Exception {
        enPantalla(() -> {
            List.copyOf(Window.getWindows()).stream().filter(Popup.class::isInstance).forEach(Window::hide);
            ventana.close();
            return null;
        });
    }

    @Test
    void buscaLaCedulaConPuntosYElNombreSinTildes() throws Exception {
        abrir();
        assertThat(buscar("10.000.003")).containsExactly("10000003");
        assertThat(buscar("10000003")).containsExactly("10000003");
        assertThat(buscar("londono")).containsExactly("10000002");
        assertThat(buscar("LONDOÑO")).containsExactly("10000002");
        assertThat(buscar("zzz")).isEmpty();
        assertThat(buscar("")).hasSize(3);
    }

    @Test
    void filtraPorMovimientosDelPeriodo() throws Exception {
        abrir();
        pulsar("btnConMovimientos");
        assertThat(visibles()).containsExactly("10000002");
        assertThat(this.<Label>campo("lblMovimientos").getText()).contains("Parqueaderos: 6");
        pulsar("btnSinMovimientos");
        assertThat(visibles()).containsExactly("10000001", "10000003");
        pulsar("btnTodos");
        assertThat(visibles()).hasSize(3);
    }

    @Test
    void editarYEliminarSeEnciendenSegunLoElegidoYLoOcultoSeQuita() throws Exception {
        abrir();
        assertThat(apagado("btnEditar")).isTrue();
        assertThat(apagado("btnEliminar")).isTrue();
        casilla(0);
        assertThat(apagado("btnEditar")).isFalse();
        casilla(2);
        assertThat(elegidas()).containsExactlyInAnyOrder("10000001", "10000003");
        assertThat(apagado("btnEditar")).isTrue();
        assertThat(apagado("btnEliminar")).isFalse();
        assertThat(this.<Label>campo("lblResumen").getText()).contains("2 elegido(s)");
        buscar("carla");
        assertThat(elegidas()).containsExactly("10000003");
        casilla(0);
        assertThat(elegidas()).isEmpty();
    }

    /** Con clics de ratón: la casilla suma filas en vez de dejar solo la última. */
    @Test
    void elClicEnLaCasillaSumaFilas() throws Exception {
        abrir();
        clicCasilla(0);
        clicCasilla(1);
        assertThat(elegidas()).containsExactlyInAnyOrder("10000001", "10000002");
        clicCasilla(0);
        assertThat(elegidas()).containsExactly("10000002");
    }

    @Test
    void siElClienteCambioDespuesNoDeshace() throws Exception {
        abrir();
        cambiarNombre("ANA MODELO", 0);
        Button deshacer = botonDeshacer();
        lista.set(0, cliente("10000001", "OTRO NOMBRE"));
        Platform.runLater(deshacer::fire);
        enPantalla(() -> {
            Window.getWindows().stream().filter(v -> v instanceof Stage && v != ventana).toList().forEach(Window::hide);
            return null;
        });
        verify(clientes, never()).actualizar("10000001", "ANA EJEMPLO", "3000000000", "Tipo 1",
            LocalDate.of(1980, 2, 14), false);
        assertThat(lista.get(0).getNombre()).isEqualTo("OTRO NOMBRE");
    }

    @Test
    void deshacerDevuelveLosDatosDeAntes() throws Exception {
        abrir();
        cambiarNombre("ANA MODELO", 0);
        Button deshacer = botonDeshacer();
        assertThat(deshacer).isNotNull();
        enPantalla(() -> {
            deshacer.fire();
            return null;
        });
        verify(clientes).actualizar("10000001", "ANA EJEMPLO", "3000000000", "Tipo 1", LocalDate.of(1980, 2, 14), false);
        assertThat(lista.get(0).getNombre()).isEqualTo("ANA EJEMPLO");
    }

    @Test
    void siSeCorrigieronGastosNoOfreceDeshacer() throws Exception {
        abrir();
        cambiarNombre("ANA MODELO", 4);
        assertThat(botonDeshacer()).isNull();
    }

    @Test
    void sinPermisoNoSeVenImportarNiEliminar() throws Exception {
        when(permisos.puedeAdministrar(Ventana.CLIENTES)).thenReturn(false);
        abrir();
        assertThat(this.<Button>campo("btnImportar").isVisible()).isFalse();
        assertThat(this.<Button>campo("btnEliminar").isVisible()).isFalse();
        verify(clientes, never()).eliminar(any());
    }

    private void cambiarNombre(String nuevo, int gastos) throws Exception {
        when(clientes.actualizar(anyString(), anyString(), any(), any(), any(), anyBoolean())).thenAnswer(i -> {
            Cliente c = cliente(i.getArgument(0), i.getArgument(1));
            c.setTelefono(i.getArgument(2));
            c.setEtiqueta(i.getArgument(3));
            c.setCumpleanos(i.getArgument(4));
            lista.set(0, c);
            return new ClienteService.ResultadoEdicion(c, gastos);
        });
        enPantalla(() -> {
            ReflectionTestUtils.invokeMethod(controlador, "guardarNombre", lista.get(0), nuevo);
            return null;
        });
    }

    private Button botonDeshacer() throws Exception {
        return enPantalla(() -> Window.getWindows().stream().filter(Popup.class::isInstance)
            .map(v -> (Button) v.getScene().getRoot().lookup(".toast-accion"))
            .filter(b -> b != null && "Deshacer".equals(b.getText())).findFirst().orElse(null));
    }

    private static Cliente cliente(String cedula, String nombre) {
        Cliente c = new Cliente();
        c.setCedula(cedula);
        c.setNombre(nombre);
        if (cedula.endsWith("1")) {
            c.setTelefono("3000000000");
            c.setEtiqueta("Tipo 1");
            c.setCumpleanos(LocalDate.of(1980, 2, 14));
        }
        return c;
    }

    private List<String> buscar(String texto) throws Exception {
        enPantalla(() -> {
            this.<TextField>campo("txtBuscar").setText(texto);
            return null;
        });
        return visibles();
    }

    private List<String> visibles() throws Exception {
        return enPantalla(() -> tabla().getItems().stream().map(Cliente::getCedula).toList());
    }

    private List<String> elegidas() throws Exception {
        return enPantalla(() -> tabla().getSelectionModel().getSelectedItems().stream().map(Cliente::getCedula).toList());
    }

    private void casilla(int fila) throws Exception {
        enPantalla(() -> {
            buscarCasilla(fila).fire();
            return null;
        });
    }

    private void clicCasilla(int fila) throws Exception {
        enPantalla(() -> {
            CheckBox c = buscarCasilla(fila);
            for (var tipo : List.of(MouseEvent.MOUSE_ENTERED, MouseEvent.MOUSE_PRESSED, MouseEvent.MOUSE_RELEASED,
                    MouseEvent.MOUSE_CLICKED)) {
                boolean abajo = tipo == MouseEvent.MOUSE_PRESSED;
                Event.fireEvent(c, new MouseEvent(tipo, 5, 5, 5, 5, MouseButton.PRIMARY, 1, false, false, false, false,
                    abajo, false, false, true, false, true, null));
            }
            return null;
        });
    }

    private CheckBox buscarCasilla(int fila) {
        ventana.getScene().getRoot().applyCss();
        ventana.getScene().getRoot().layout();
        return tabla().lookupAll(".table-row-cell").stream()
            .filter(n -> ((TableRow<?>) n).getIndex() == fila)
            .map(n -> (CheckBox) n.lookup(".check-box")).findFirst().orElseThrow();
    }

    private void pulsar(String boton) throws Exception {
        enPantalla(() -> {
            this.<Button>campo(boton).fire();
            return null;
        });
    }

    private boolean apagado(String boton) {
        return this.<Button>campo(boton).isDisabled();
    }

    private TableView<Cliente> tabla() {
        return campo("tablaClientes");
    }

    private void abrir() throws Exception {
        enPantalla(() -> {
            controlador = new ClientesController();
            ReflectionTestUtils.setField(controlador, "clienteService", clientes);
            ReflectionTestUtils.setField(controlador, "movimientoService", movimientos);
            ReflectionTestUtils.setField(controlador, "controlPermisos", permisos);
            FXMLLoader fxml = new FXMLLoader(getClass().getResource("/fxml/clientes.fxml"));
            fxml.setControllerFactory(t -> controlador);
            Parent raiz = fxml.load();
            ventana = new Stage();
            ventana.setOpacity(0);
            ventana.setScene(new Scene(raiz, 1080, 590));
            ventana.getScene().getStylesheets().add(getClass().getResource("/css/styles.css").toExternalForm());
            ventana.show();
            return null;
        });
        enPantalla(() -> null);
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
