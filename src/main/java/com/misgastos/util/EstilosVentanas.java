package com.misgastos.util;

import javafx.collections.ListChangeListener;
import javafx.scene.Scene;
import javafx.scene.image.Image;
import javafx.stage.Stage;
import javafx.stage.Window;
import lombok.extern.slf4j.Slf4j;
import javafx.application.Platform;

/**
 * Da a cada ventana nueva (avisos, confirmaciones, diálogos y modales) la hoja de estilos de la
 * aplicación y su icono, para que ninguna se vea con el aspecto por defecto de JavaFX. Se instala una
 * vez al arrancar; las ventanas que ya cargan la hoja no cambian. Solo aspecto: no toca la lógica.
 */
@Slf4j
public final class EstilosVentanas {

    private static final String CSS = "/css/styles.css";
    private static boolean instalado;

    private EstilosVentanas() {
    }

    /** Llamar en el hilo de JavaFX, al arrancar. {@code icono} puede ser null. */
    public static void instalar(Image icono) {
        if (instalado) {
            return;
        }
        String css = rutaCss();
        if (css == null) {
            return;
        }
        instalado = true;
        Window.getWindows().addListener((ListChangeListener<Window>) cambio -> {
            while (cambio.next()) {
                for (Window w : cambio.getAddedSubList()) {
                    if (w instanceof Stage stage) {
                        preparar(stage, css, icono);
                    }
                }
            }
        });
        log.debug("Estilos de la aplicación activados para todas las ventanas nuevas");
    }

    private static void preparar(Stage stage, String css, Image icono) {
        aplicar(stage.getScene(), css);
        // Algunas ventanas cambian de escena después de abrirse
        stage.sceneProperty().addListener((o, anterior, nueva) -> aplicar(nueva, css));
        if (icono != null && stage.getIcons().isEmpty()) {
            stage.getIcons().add(icono);
        }
        // Barra de título de Windows con el color del encabezado (DEC-050); la ventana ya existe al
        // mostrarse, se pinta en la siguiente vuelta del hilo de JavaFX
        Platform.runLater(() -> BarraTituloWindows.aplicar(stage));
        // Avisos (Alert): franja de color, ícono propio y título (DEC-033). La ventana se agrega a
        // la lista justo al mostrarse: se aplica ahora y se reajusta su tamaño.
        try {
            if (AvisosConEstilo.preparar(stage)) {
                // Que tome los estilos nuevos antes de medir, y medir otra vez al terminar de abrir
                stage.getScene().getRoot().applyCss();
                stage.getScene().getRoot().layout();
                stage.sizeToScene();
                Platform.runLater(stage::sizeToScene);
            }
        } catch (Exception ex) {
            log.debug("No se pudo dar estilo al aviso; se muestra con el aspecto normal", ex);
        }
    }

    static void aplicar(Scene escena, String css) {
        if (escena != null && !escena.getStylesheets().contains(css)) {
            escena.getStylesheets().add(css);
        }
    }

    private static String rutaCss() {
        try {
            return EstilosVentanas.class.getResource(CSS).toExternalForm();
        } catch (Exception e) {
            log.warn("No se encontró la hoja de estilos; las ventanas usarán el aspecto por defecto", e);
            return null;
        }
    }
}
