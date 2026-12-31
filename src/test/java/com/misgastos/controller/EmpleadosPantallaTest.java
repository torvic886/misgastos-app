package com.misgastos.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.misgastos.model.Empleado;
import com.misgastos.model.Ventana;
import com.misgastos.service.ControlPermisos;
import com.misgastos.service.EmpleadoService;
import com.misgastos.util.Avatares;
import java.lang.reflect.Field;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TabPane;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.image.ImageView;
import javafx.scene.text.Text;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.util.ReflectionTestUtils;

/** DEC-104: lista de Empleados y elección de la carita. Servicios simulados, datos inventados. */
class EmpleadosPantallaTest {

    private final Map<Class<?>, Object> servicios = new HashMap<>();
    private final Map<Class<?>, Object> controladores = new HashMap<>();
    private final EmpleadoService empleados = servicio(EmpleadoService.class);
    private final ControlPermisos permisos = servicio(ControlPermisos.class);
    private Stage ventana;

    @BeforeEach
    void preparar() {
        try {
            Platform.startup(() -> { });
        } catch (IllegalStateException e) {
            // JavaFX ya estaba encendido por otra prueba
        }
        Platform.setImplicitExit(false);
        when(permisos.puedeAdministrar(Ventana.TURNOS)).thenReturn(true);
        when(empleados.listarTodos()).thenReturn(List.of(
                empleado(1, "Ana Ejemplo", true, "2011-11-01", null, Avatares.MUJER),
                empleado(2, "Beto Muestra", false, "2020-11-12", null, Avatares.HOMBRE),
                empleado(3, "Carla Prueba", false, "2021-02-11", null, null),
                empleado(4, "Fabio Prueba", false, "2019-02-03", "2025-06-30", null)));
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
    void losFiltrosMuestranActivosYRetirados() throws Exception {
        abrirLista();
        assertThat(List.of(boton("btnEmpTodos"), boton("btnEmpActivos"), boton("btnEmpRetirados")))
                .extracting(Button::getText).containsExactly("Todos (4)", "Activos (3)", "Retirados (1)");
        assertThat(nombres()).hasSize(4);
        pulsar("btnEmpActivos");
        assertThat(nombres()).containsExactly("Ana Ejemplo", "Beto Muestra", "Carla Prueba");
        pulsar("btnEmpRetirados");
        assertThat(nombres()).containsExactly("Fabio Prueba");
        assertThat(this.<Label>campo("lblEmpResumen").getText()).isEqualTo("4 empleados");
        assertThat(this.<Label>campo("lblEmpRoles").getText()).isEqualTo("Activos: 1 encargada · 2 rotativos");
    }

    @Test
    void ingresoOrdenaPorFechaYNoPorTexto() throws Exception {
        abrirLista();
        enPantalla(() -> tabla().getSortOrder().setAll(List.of(tabla().getColumns().get(3))));
        assertThat(nombres()).containsExactly("Ana Ejemplo", "Fabio Prueba", "Beto Muestra", "Carla Prueba");
    }

    @Test
    void cadaFilaLlevaSuCaritaOSusIniciales() throws Exception {
        abrirLista();
        assertThat(enPantalla(() -> fila(0).lookupAll(".image-view"))).hasSize(1);
        assertThat(enPantalla(() -> ((Label) fila(2).lookup(".emp-iniciales")).getText())).isEqualTo("CP");
        assertThat(fila(3).getStyleClass()).contains("emp-fila-retirada");
        assertThat(fila(0).getStyleClass()).doesNotContain("emp-fila-retirada");
    }

    @Test
    void losTresPuntosAbrenElMenuDeSuFilaYEliminarDependeDelPermiso() throws Exception {
        abrirLista();
        assertThat(menuDe(1)).containsExactly("Editar", "Eliminar");
        assertThat(tabla().getSelectionModel().getSelectedItem().getNombre()).isEqualTo("Beto Muestra");
        verify(empleados, never()).eliminar(anyLong());
        cerrar();
        when(permisos.puedeAdministrar(Ventana.TURNOS)).thenReturn(false);
        abrirLista();
        assertThat(menuDe(1)).containsExactly("Editar");
    }

    @Test
    void elTiempoSeCuentaHastaHoyOHastaElRetiro() {
        LocalDate hoy = LocalDate.of(2026, 12, 31);
        assertThat(tiempo("2016-01-01", null, hoy)).isEqualTo("10 años");
        assertThat(tiempo("2025-12-31", null, hoy)).isEqualTo("1 año");
        assertThat(tiempo("2026-09-15", null, hoy)).isEqualTo("3 meses");
        assertThat(tiempo("2026-12-20", null, hoy)).isEqualTo("Menos de un mes");
        assertThat(tiempo("2019-02-03", "2025-06-30", hoy)).isEqualTo("6 años");
        assertThat(tiempo("2027-01-05", null, hoy)).isEmpty();
    }

    @Test
    void laVentanaMuestraYGuardaLaCarita() throws Exception {
        Empleado beto = empleado(2, "Beto Muestra", false, "2020-11-12", null, Avatares.HOMBRE);
        when(empleados.actualizar(any(), any(), any(), anyBoolean(), any())).thenReturn(beto);
        when(empleados.actualizarDatosNomina(any(), any(), any(), any(), any(), any(), any(), any())).thenReturn(beto);
        when(empleados.actualizarOrdenNomina(any(), any())).thenReturn(beto);
        when(empleados.actualizarAvatar(any(), any())).thenReturn(beto);
        abrirVentana(beto);
        assertThat(elegidas()).containsExactly("Hombre");
        pulsarCarita("Hombre");
        assertThat(elegidas()).as("siempre queda una").containsExactly("Hombre");
        pulsarCarita("Mujer");
        enPantalla(() -> {
            ReflectionTestUtils.invokeMethod(controladores.get(ModalEmpleadoController.class), "handleGuardar");
            return null;
        });
        verify(empleados).actualizarAvatar(2L, Avatares.MUJER);
        verify(empleados).actualizar(eq(2L), eq("Beto Muestra"), eq(LocalDate.of(2020, 11, 12)), eq(false), any());
    }

    @Test
    void siFallaUnDatoDeUnoNuevoElSegundoGuardarLoEditaYNoLoRepite() throws Exception {
        Empleado nuevo = empleado(9, "Dora Ejemplo", false, "2026-12-01", null, null);
        when(empleados.crear(any(), any(), anyBoolean())).thenReturn(nuevo);
        when(empleados.actualizar(any(), any(), any(), anyBoolean(), any())).thenReturn(nuevo);
        when(empleados.actualizarDatosNomina(any(), any(), any(), any(), any(), any(), any(), any()))
                .thenThrow(new RuntimeException("Cédula de prueba")).thenReturn(nuevo);
        when(empleados.actualizarOrdenNomina(any(), any())).thenReturn(nuevo);
        when(empleados.actualizarAvatar(any(), any())).thenReturn(nuevo);
        abrirVentana(null);
        ModalEmpleadoController modal = (ModalEmpleadoController) controladores.get(ModalEmpleadoController.class);
        AtomicInteger recargas = new AtomicInteger();
        modal.setOnGuardarCallback(recargas::incrementAndGet);
        guardar(modal);
        assertThat(((Label) ReflectionTestUtils.getField(modal, "lblError")).getText())
                .contains("ya quedó creado", "Cédula de prueba");
        assertThat(recargas).hasValue(1);
        assertThat(ventana.isShowing()).isTrue();
        guardar(modal);
        verify(empleados, times(1)).crear(any(), any(), anyBoolean());
        verify(empleados).actualizar(eq(9L), any(), any(), anyBoolean(), any());
        assertThat(ventana.isShowing()).isFalse();
    }

    @Test
    void lasEtiquetasNoSeCortanEnUnaVentanaAngosta() throws Exception {
        abrir("/fxml/gestion-turnos.fxml", 1000, 590,
                () -> this.<TabPane>campo("tabPane").getSelectionModel().select(1));
        assertThat(enPantalla(() -> tabla().lookupAll(".insignia").stream().map(Label.class::cast)
                .map(l -> ((Text) l.lookup(".text")).getText()).distinct().toList()))
                .containsExactlyInAnyOrder("Encargada", "Rotativo", "Activo", "Retirado");
    }

    @Test
    void unEmpleadoNuevoEmpiezaConIniciales() throws Exception {
        abrirVentana(null);
        assertThat(elegidas()).containsExactly("Iniciales");
        String letras = enPantalla(() -> {
            ((TextField) ReflectionTestUtils.getField(controladores.get(ModalEmpleadoController.class), "txtNombre"))
                    .setText("dora ejemplo");
            return caritas().stream().map(ToggleButton::getGraphic).map(Label.class::cast)
                    .filter(l -> !(l.getGraphic() instanceof ImageView)).findFirst().orElseThrow().getText();
        });
        assertThat(letras).isEqualTo("DE");
    }

    private static void guardar(ModalEmpleadoController modal) throws Exception {
        enPantalla(() -> {
            ReflectionTestUtils.invokeMethod(modal, "handleGuardar");
            return null;
        });
    }

    private static String tiempo(String ingreso, String retiro, LocalDate hoy) {
        return GestionTurnosController.antiguedad(LocalDate.parse(ingreso),
                retiro == null ? null : LocalDate.parse(retiro), hoy);
    }

    private static Empleado empleado(long id, String nombre, boolean encargada, String ingreso, String retiro,
            String avatar) {
        Empleado e = new Empleado();
        e.setId(id);
        e.setNombre(nombre);
        e.setEsEncargada(encargada);
        e.setFechaIngreso(LocalDate.parse(ingreso));
        e.setFechaRetiro(retiro == null ? null : LocalDate.parse(retiro));
        e.setOrdenNomina(retiro == null ? (int) id : null);
        e.setAvatar(avatar);
        return e;
    }

    private void abrirLista() throws Exception {
        abrir("/fxml/gestion-turnos.fxml", 1250, 700, () -> this.<TabPane>campo("tabPane").getSelectionModel().select(1));
    }

    private void abrirVentana(Empleado e) throws Exception {
        abrir("/fxml/modal-empleado.fxml", 420, 660,
                () -> ((ModalEmpleadoController) controladores.get(ModalEmpleadoController.class)).setEmpleado(e));
    }

    private void abrir(String fxml, double ancho, double alto, Runnable despues) throws Exception {
        controladores.clear();
        enPantalla(() -> {
            FXMLLoader f = new FXMLLoader(getClass().getResource(fxml));
            f.setControllerFactory(this::controlador);
            Parent raiz = f.load();
            Scene escena = new Scene(raiz, ancho, alto);
            escena.getStylesheets().add(getClass().getResource("/css/styles.css").toExternalForm());
            ventana = new Stage();
            ventana.setScene(escena);
            ventana.setOpacity(0);
            ventana.show();
            despues.run();
            raiz.applyCss();
            raiz.layout();
            return null;
        });
        // Un segundo turno del hilo de JavaFX para que la tabla dibuje sus filas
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
        if ("tabPane".equals(nombre)) {
            return (T) ventana.getScene().lookup(".tab-pane");
        }
        return (T) ReflectionTestUtils.getField(controladores.get(GestionTurnosController.class), nombre);
    }

    private Button boton(String nombre) {
        return campo(nombre);
    }

    private TableView<Empleado> tabla() {
        return campo("tablaEmpleados");
    }

    private List<String> nombres() throws Exception {
        return enPantalla(() -> tabla().getItems().stream().map(Empleado::getNombre).toList());
    }

    private void pulsar(String nombre) throws Exception {
        enPantalla(() -> {
            boton(nombre).fire();
            return null;
        });
    }

    private TableRow<?> fila(int n) {
        return tabla().lookupAll(".table-row-cell").stream().map(TableRow.class::cast)
                .filter(f -> f.getIndex() == n).findFirst().orElseThrow();
    }

    private List<String> menuDe(int n) throws Exception {
        return enPantalla(() -> {
            Node puntos = fila(n).lookup(".boton-puntos");
            ((Button) puntos).fire();
            ContextMenu menu = Window.getWindows().stream().filter(ContextMenu.class::isInstance)
                    .map(ContextMenu.class::cast).findFirst().orElseThrow();
            List<String> textos = menu.getItems().stream().filter(MenuItem::isVisible).map(MenuItem::getText).toList();
            menu.hide();
            return textos;
        });
    }

    private List<ToggleButton> caritas() {
        return ventana.getScene().getRoot().lookupAll(".emp-carita").stream().map(ToggleButton.class::cast).toList();
    }

    private List<String> elegidas() throws Exception {
        return enPantalla(() -> caritas().stream().filter(ToggleButton::isSelected).map(ToggleButton::getText).toList());
    }

    private void pulsarCarita(String texto) throws Exception {
        enPantalla(() -> {
            caritas().stream().filter(b -> b.getText().equals(texto)).findFirst().orElseThrow().fire();
            return null;
        });
    }

    private static <T> T enPantalla(Callable<T> accion) throws Exception {
        FutureTask<T> t = new FutureTask<>(accion);
        Platform.runLater(t);
        return t.get(20, TimeUnit.SECONDS);
    }
}
