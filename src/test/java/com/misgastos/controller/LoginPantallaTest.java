package com.misgastos.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.misgastos.licencia.LicenciaService;
import com.misgastos.service.SesionActual;
import com.misgastos.service.SesionRecordadaService;
import com.misgastos.service.UsuarioService;
import java.time.LocalDate;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.event.Event;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

/** DEC-100: el diseño nuevo valida igual. Servicios y licencia simulados; nunca se llega a entrar. */
class LoginPantallaTest {

    private final UsuarioService usuarios = mock(UsuarioService.class);
    private final SesionRecordadaService sesiones = mock(SesionRecordadaService.class);
    private final LicenciaService licencia = mock(LicenciaService.class);
    private LoginController controlador;
    private Stage ventana;

    @BeforeEach
    void preparar() throws Exception {
        try {
            Platform.startup(() -> { });
        } catch (IllegalStateException e) {
            // JavaFX ya estaba encendido por otra prueba
        }
        Platform.setImplicitExit(false);
        when(sesiones.validarSesionLocal()).thenReturn(Optional.empty());
        licencia(100);
    }

    @AfterEach
    void cerrar() throws Exception {
        enPantalla(() -> {
            ventana.close();
            return null;
        });
    }

    @Test
    void losDatosQueFaltanSeAvisanDebajoYNoSeIntentaEntrar() throws Exception {
        abrir();
        entrar("", "");
        assertThat(texto("lblError")).isEqualTo("Escribe tu usuario.");
        entrar("laura", "");
        assertThat(texto("lblError")).isEqualTo("Escribe tu contraseña.");
        verify(usuarios, never()).autenticar(any(), any());
    }

    @Test
    void conDatosMalosAvisaBorraLaContrasenaYElAvisoSeQuitaAlEscribir() throws Exception {
        abrir();
        entrar(" laura ", "inventada");
        verify(usuarios).autenticar("laura", "inventada");
        assertThat(texto("lblError")).contains("incorrectos");
        assertThat(this.<TextField>campo("txtPassword").getText()).isEmpty();
        assertThat(this.<TextField>campo("txtUsername").getText()).isEqualTo(" laura ");
        enPantalla(() -> {
            this.<TextField>campo("txtPassword").setText("o");
            return null;
        });
        assertThat(visible("lblError")).isFalse();
        verify(sesiones, never()).crearSesionRecordada(any());
    }

    @Test
    void elOjoMuestraLoEscritoYEnterEntraIgual() throws Exception {
        abrir();
        enPantalla(() -> {
            this.<TextField>campo("txtUsername").setText("laura");
            this.<TextField>campo("txtPassword").setText("inventada");
            this.<ToggleButton>campo("btnVerPassword").fire();
            return null;
        });
        assertThat(visible("txtPassword")).isFalse();
        assertThat(this.<TextField>campo("txtPasswordVisible").getText()).isEqualTo("inventada");
        enPantalla(() -> {
            Event.fireEvent(this.<TextField>campo("txtPasswordVisible"),
                new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER, false, false, false, false));
            return null;
        });
        verify(usuarios, times(1)).autenticar("laura", "inventada");
        enPantalla(() -> {
            controlador.restaurarVentana();
            return null;
        });
        enPantalla(() -> null);
        assertThat(visible("txtPassword")).isTrue();
    }

    @Test
    void elAvisoDeLicenciaCabeYConVentanaAngostaQuedaSoloElFormulario() throws Exception {
        licencia(10);
        abrir();
        Label aviso = campo("lblAvisoLicencia");
        assertThat(aviso.getText()).contains("10 día(s)");
        Node pie = ventana.getScene().getRoot().lookup(".login-footer");
        assertThat(enPantalla(() -> aviso.localToScene(aviso.getBoundsInLocal()).getMaxY()))
            .isLessThanOrEqualTo(enPantalla(() -> pie.localToScene(pie.getBoundsInLocal()).getMinY()));
        assertThat(visible("panelArte")).isTrue();
        enPantalla(() -> {
            ventana.setWidth(520);
            return null;
        });
        Thread.sleep(200);
        assertThat(visible("panelArte")).isFalse();
    }

    private void licencia(long dias) {
        when(licencia.evaluar()).thenReturn(new LicenciaService.Resultado(LicenciaService.Estado.LICENCIADA, dias, "",
            LocalDate.now().plusDays(dias), false));
    }

    private void entrar(String usuario, String contrasena) throws Exception {
        enPantalla(() -> {
            this.<TextField>campo("txtUsername").setText(usuario);
            this.<TextField>campo("txtPassword").setText(contrasena);
            controlador.handleLogin();
            return null;
        });
    }

    private void abrir() throws Exception {
        enPantalla(() -> {
            controlador = new LoginController();
            ReflectionTestUtils.setField(controlador, "usuarioService", usuarios);
            ReflectionTestUtils.setField(controlador, "sesionService", sesiones);
            ReflectionTestUtils.setField(controlador, "sesionActual", mock(SesionActual.class));
            ReflectionTestUtils.setField(controlador, "licenciaService", licencia);
            FXMLLoader fxml = new FXMLLoader(getClass().getResource("/fxml/login.fxml"));
            fxml.setControllerFactory(t -> controlador);
            Parent raiz = fxml.load();
            ventana = new Stage();
            ventana.setOpacity(0);
            ventana.setScene(new Scene(raiz, 940, 566));
            ventana.getScene().getStylesheets().add(getClass().getResource("/css/styles.css").toExternalForm());
            ventana.show();
            return null;
        });
        Thread.sleep(400); // el login acomoda su ventana en dos pasos
        enPantalla(() -> {
            ventana.setWidth(960);
            ventana.setHeight(605);
            return null;
        });
        Thread.sleep(200);
    }

    private boolean visible(String nombre) {
        return this.<Node>campo(nombre).isVisible();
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
