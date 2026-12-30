package com.misgastos;

import com.misgastos.controller.LoginController;
import com.misgastos.util.PantallaCarga;
import com.misgastos.util.SceneManager;
import java.io.InputStream;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.image.Image;
import javafx.stage.Stage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.event.ApplicationEnvironmentPreparedEvent;
import org.springframework.boot.context.event.ApplicationPreparedEvent;
import org.springframework.context.ApplicationEvent;
import org.springframework.context.ApplicationListener;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.event.ContextRefreshedEvent;
import com.misgastos.diagnostico.FichaEquipo;
import com.misgastos.diagnostico.RevisionBase;
import com.misgastos.licencia.AvisoSoloConsulta;
import com.misgastos.util.EstilosVentanas;
import javafx.geometry.Rectangle2D;
import javafx.scene.control.Alert;
import javafx.scene.paint.Color;
import javafx.stage.Screen;
import javax.sql.DataSource;

@Slf4j
@SpringBootApplication
public class MisGastosApplication extends Application {

    private static final String RUTA_ICONO = "/images/app-icon.png";

    private static ConfigurableApplicationContext springContext;

    public static void main(String[] args) {
        launch(args);
    }

    @Override
    public void init() {
        PantallaCarga.mostrar(cargarIcono());
        try {
            SpringApplication app = new SpringApplication(MisGastosApplication.class);
            app.addListeners((ApplicationListener<ApplicationEvent>) this::registrarEtapa);
            springContext = app.run();
        } catch (RuntimeException e) {
            PantallaCarga.cerrarYa();
            throw e;
        }
    }

    // ==================== ICONO ====================

    /** Carga el icono de la billetera. Devuelve null si no se encuentra, para no romper el arranque. */
    private static Image cargarIcono() {
        try (InputStream in = MisGastosApplication.class.getResourceAsStream(RUTA_ICONO)) {
            if (in == null) {
            	log.warn("No se encontró el icono: {}", RUTA_ICONO);
                return null;
            }
            return new Image(in, 256, 256, true, true);
        } catch (Exception e) {
        	log.warn("No se pudo cargar el icono", e);
            return null;
        }
    }

    // ==================== VENTANA DE CARGA ====================

    /** Cada etapa real del arranque sube el techo de la barra de la pantalla de carga. */
    private void registrarEtapa(ApplicationEvent event) {
        if (event instanceof ApplicationEnvironmentPreparedEvent) {
            PantallaCarga.etapa(0.30, "Preparando el programa...");
        } else if (event instanceof ApplicationPreparedEvent) {
            PantallaCarga.etapa(PantallaCarga.META_DATOS, "Abriendo tus datos...");
        } else if (event instanceof ContextRefreshedEvent) {
            PantallaCarga.etapa(PantallaCarga.META_SESION, "Abriendo el inicio de sesión...");
        }
    }

    // ==================== VENTANA PRINCIPAL (LOGIN) ====================

    @Override
    public void start(Stage stage) throws Exception {
        // El login se prepara oculto; se muestra solo cuando la pantalla de carga terminó y se cerró.
        // Después corren la licencia y el inicio automático de «Recordarme» (LoginController).
        PantallaCarga.etapa(0.95, "Abriendo el inicio de sesión...");
        LoginController login;
        try {
            login = iniciar(stage);
        } catch (Exception | Error e) {
            PantallaCarga.cerrarYa();
            throw e;
        }
        PantallaCarga.cerrar(() -> mostrarInicio(stage, login));
    }

    /** Ya sin la pantalla de carga: login visible, avisos pendientes, ficha y comprobaciones del login. */
    private void mostrarInicio(Stage stage, LoginController login) {
        stage.show();

        // DEC-009 fase 3: el programa abrió, así que una restauración aplicada en este
        // arranque queda confirmada. Si hubo algo que el usuario deba saber, se le muestra.
        MisGastosLauncher.confirmarRestauracion();
        String aviso = MisGastosLauncher.tomarAvisoUsuario();
        if (aviso != null) {
            Alert alerta = new Alert(
                    Alert.AlertType.WARNING);
            alerta.initOwner(stage);
            alerta.setTitle("Restauración de datos");
            alerta.setHeaderText(null);
            alerta.setContentText(aviso);
            alerta.show();
        }

        log.info("ExpenseFlow iniciado correctamente ({}x{})", (int) stage.getWidth(), (int) stage.getHeight());
        registrarFicha();
        RevisionBase.revisarEnSegundoPlano();   // DEC-008 3a/4: solo informa

        if (login != null) {
            login.continuarTrasCarga();
        }
    }

    /** Una línea en el registro con versión, Java, Windows, pantalla, esquema y tiempo de arranque (DEC-025). */
    private static void registrarFicha() {
        try {
            FichaEquipo.registrarArranque(
                    springContext.getBean(DataSource.class),
                    FichaEquipo.pantalla());
        } catch (Exception e) {
            log.warn("No se pudo escribir la ficha de arranque", e);
        }
    }

    /** Título de la ventana en el inicio de sesión (DEC-050). */
    public static final String TITULO_LOGIN = "ExpenseFlow · Iniciar sesión";

    /** Arma la ventana del login sin mostrarla. Devuelve su controlador. */
    private LoginController iniciar(Stage stage) throws Exception {

        // Icono de la aplicación (ventana y barra de tareas)
        Image icono = cargarIcono();
        if (icono != null) {
            stage.getIcons().add(icono);
        }
        // Avisos, diálogos y modales con el estilo de la aplicación (no el de JavaFX)
        EstilosVentanas.instalar(icono);
        // Si una pantalla intenta guardar en modo solo consulta y no atrapa el error, se avisa igual
        AvisoSoloConsulta.instalarEnHiloActual();

        FXMLLoader loader = new FXMLLoader(
                getClass().getResource("/fxml/login.fxml")
        );
        loader.setControllerFactory(springContext::getBean);

        Parent root = loader.load();
        LoginController login = loader.getController();
        // Licencia e inicio automático esperan a que se cierre la pantalla de carga
        login.esperarPantallaCarga();

        // Login ocupa 75% del ancho y 90% del alto de la pantalla
        Rectangle2D screenBounds =
            Screen.getPrimary().getVisualBounds();
        double loginWidth = screenBounds.getWidth() * 0.75;
        double loginHeight = screenBounds.getHeight() * 0.90;

        Scene scene = new Scene(root, loginWidth, loginHeight);
        // Mismo tono que el borde del fondo del login: sin franjas blancas al redimensionar
        scene.setFill(Color.web("#121214"));

        SceneManager.applyStyles(scene);

        stage.setTitle(TITULO_LOGIN);
        stage.setScene(scene);

//        stage.setMinWidth(500);
//        stage.setMinHeight(700);
        stage.setMinWidth(Math.min(500, screenBounds.getWidth()));
        stage.setMinHeight(Math.min(700, screenBounds.getHeight()));

        // Asegurar que NO esté maximizado al inicio
        stage.setMaximized(false);

        stage.setWidth(loginWidth);
        stage.setHeight(loginHeight);

        stage.centerOnScreen();
        return login;
    }

    @Override
    public void stop() {
        if (springContext != null) {
            springContext.close();
        }
        Platform.exit();
    }

    public static ConfigurableApplicationContext getSpringContext() {
        return springContext;
    }
}