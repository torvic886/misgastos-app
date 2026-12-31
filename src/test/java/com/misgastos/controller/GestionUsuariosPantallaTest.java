package com.misgastos.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.misgastos.model.Usuario;
import com.misgastos.model.Ventana;
import com.misgastos.service.UsuarioService;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

/** DEC-096: el diseño nuevo de Usuarios envía al servicio los mismos datos. Nombres inventados. */
class GestionUsuariosPantallaTest {

    private final UsuarioService servicio = mock(UsuarioService.class);
    private GestionUsuariosController controlador;
    private Stage ventana;

    @BeforeEach
    void abrir() throws Exception {
        try {
            Platform.startup(() -> { });
        } catch (IllegalStateException e) {
            // JavaFX ya estaba encendido por otra prueba
        }
        Platform.setImplicitExit(false);
        when(servicio.listarTodos()).thenAnswer(i -> List.of(
            usuario(1, "Laura", "ADMINISTRADOR", "MUJER", true), usuario(2, "Marta", "ADMINISTRADOR", null, true),
            usuario(3, "Pedro", "USUARIO", "HOMBRE", false), usuario(4, "Jefe", "ADMIN_GENERAL", "HOMBRE", true)));
        enPantalla(() -> {
            controlador = new GestionUsuariosController();
            ReflectionTestUtils.setField(controlador, "usuarioService", servicio);
            FXMLLoader fxml = new FXMLLoader(getClass().getResource("/fxml/gestion-usuarios.fxml"));
            fxml.setControllerFactory(t -> controlador);
            Parent raiz = fxml.load();
            controlador.setUsuarioActual("Jefe");
            ventana = new Stage();
            ventana.setX(-4000);
            ventana.setScene(new Scene(raiz, 1224, 590));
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
    void alEntrarSoloSePuedeCrear() throws Exception {
        assertThat(apagados()).containsExactly(false, true, true, true);
        assertThat(this.<Node>campo("boxSinSeleccion").isVisible()).isTrue();
        assertThat(this.<Node>campo("panelPermisos").isVisible()).isFalse();
        enPantalla(() -> {
            this.<TextField>campo("txtUsername").setText(" Sofia ");
            this.<TextField>campo("txtPassword").setText("dato-de-prueba");
            this.<ComboBox<String>>campo("cmbRol").setValue("USUARIO");
            this.<ComboBox<String>>campo("cmbAvatar").setValue("MUJER");
            controlador.handleCrear();
            return null;
        });
        verify(servicio).crearUsuario("Sofia", "dato-de-prueba", "USUARIO", "Jefe", "MUJER");
        assertThat(this.<TextField>campo("txtUsername").getText()).isEmpty();
    }

    @Test
    void alElegirSeEditaYSeGuardaLoMismoDeSiempre() throws Exception {
        elegir(2);
        assertThat(apagados()).containsExactly(true, false, false, false);
        assertThat(this.<Label>campo("lblModo").getText()).isEqualTo("Editando a Pedro");
        enPantalla(() -> {
            this.<TextField>campo("txtPassword").setText("otro-dato");
            controlador.handleCambiarPassword();
            // Guardar permisos vuelve a leer a la persona, como siempre
            controlador.handleGuardarPermisos();
            this.<CheckBox>campo("chkActivo").setSelected(true);
            controlador.handleActualizar();
            return null;
        });
        verify(servicio).cambiarPassword(3L, "otro-dato", "Jefe");
        // Tareas y Calendario son de todos y no tienen casilla
        var esperadas = Ventana.porDefecto("USUARIO");
        esperadas.removeIf(Ventana::esDeTodos);
        verify(servicio).guardarPermisos(3L, esperadas, "Jefe");
        verify(servicio).actualizarUsuario(3L, "Pedro", "USUARIO", true, "Jefe", "HOMBRE");
        assertThat(apagados()).containsExactly(false, true, true, true);
    }

    @Test
    void elAdministradorGeneralNoSePuedeEliminarNiLimitar() throws Exception {
        elegir(3);
        assertThat(apagados()).containsExactly(true, false, false, true);
        assertThat(this.<Node>campo("cmbRol").isDisabled()).isTrue();
        assertThat(textoDe("cmbRol")).isEqualTo("Administrador general");
        enPantalla(() -> {
            controlador.handleTextoActivo();
            return null;
        });
        assertThat(this.<CheckBox>campo("chkActivo").isSelected()).isTrue();
        assertThat(this.<Node>campo("chkActivo").isDisabled()).isTrue();
        assertThat(this.<Node>campo("boxGuardarPermisos").isVisible()).isFalse();
        enPantalla(() -> {
            controlador.handleActualizar();
            return null;
        });
        verify(servicio).actualizarUsuario(4L, "Jefe", "ADMIN_GENERAL", true, "Jefe", "HOMBRE");
        verify(servicio, never()).guardarPermisos(any(), any(), eq("Jefe"));
        assertThat(textoDe("cmbRol")).isEqualTo("Seleccione rol");
        elegir(2);
        assertThat(textoDe("cmbRol")).isEqualTo("Usuario");
        assertThat(textoDe("cmbAvatar")).isEqualTo("Hombre");
    }

    @Test
    void actualizarLaListaConservaLoEscritoYElOjoSeCierraAlCambiar() throws Exception {
        elegir(0);
        enPantalla(() -> {
            this.<TextField>campo("txtUsername").setText("Laura M");
            this.<TextField>campo("txtPassword").setText("dato");
            this.<ToggleButton>campo("btnVerPassword").setSelected(true);
            controlador.handleRefrescar();
            return null;
        });
        assertThat(this.<TextField>campo("txtUsername").getText()).isEqualTo("Laura M");
        assertThat(this.<TextField>campo("txtPasswordVisible").getText()).isEqualTo("dato");
        assertThat(this.<TextField>campo("txtPasswordVisible").isVisible()).isTrue();
        assertThat(this.<TableView<Usuario>>campo("tblUsuarios").getSelectionModel().getSelectedIndex()).isZero();
        elegir(1);
        assertThat(this.<TextField>campo("txtPassword").getText()).isEmpty();
        assertThat(this.<TextField>campo("txtPassword").isVisible()).isTrue();
    }

    @Test
    void todoCabeSinBajarConLaVentanaMaximizada() throws Exception {
        elegir(0);
        Bounds permisos = enPantalla(() -> {
            Node nodo = campo("boxGuardarPermisos");
            return nodo.localToScene(nodo.getBoundsInLocal());
        });
        assertThat(permisos.getMaxY()).isLessThan(580);
        assertThat(this.<TableView<Usuario>>campo("tblUsuarios").lookupAll(".scroll-bar").stream()
            .anyMatch(Node::isVisible)).isFalse();
    }

    /** Lo que se lee en el combo cerrado. */
    private String textoDe(String combo) throws Exception {
        return enPantalla(() -> this.<ComboBox<String>>campo(combo).getButtonCell().getText());
    }

    private List<Boolean> apagados() {
        return List.of("btnCrear", "btnGuardar", "btnPassword", "btnEliminar").stream()
            .map(nombre -> this.<Button>campo(nombre).isDisabled()).toList();
    }

    private void elegir(int fila) throws Exception {
        enPantalla(() -> {
            this.<TableView<Usuario>>campo("tblUsuarios").getSelectionModel().select(fila);
            ventana.getScene().getRoot().applyCss();
            ventana.getScene().getRoot().layout();
            return null;
        });
        enPantalla(() -> null);
    }

    private static Usuario usuario(long id, String nombre, String rol, String avatar, boolean activo) {
        Usuario u = new Usuario();
        u.setId(id);
        u.setUsername(nombre);
        u.setRol(rol);
        u.setAvatar(avatar);
        u.setActivo(activo);
        u.setFechaCreacion(LocalDateTime.of(2026, 10, 20, 14, 52));
        return u;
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
