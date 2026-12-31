package com.misgastos.util;

import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.BorderPane;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.Window;

/**
 * Pasa el centro de una pantalla a una ventana que ocupa todo el monitor y lo devuelve al cerrarla
 * (DEC-116). Es el mismo contenido, no una copia: no se vuelve a generar nada.
 */
public final class VistaAmpliada {

    private final Stage ventana = new Stage();

    /** Abre la ventana. Se cierra con {@link #cerrar()}, con Esc o con la X. */
    public VistaAmpliada(BorderPane pantalla, String titulo, Runnable alCerrar) {
        Window duena = pantalla.getScene().getWindow();
        Node vista = pantalla.getCenter();
        pantalla.setCenter(null);
        BorderPane marco = new BorderPane(vista);
        marco.getStyleClass().addAll(pantalla.getStyleClass());

        Scene escena = new Scene(marco, duena.getWidth(), duena.getHeight());
        escena.getStylesheets().setAll(pantalla.getScene().getStylesheets());
        escena.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() == KeyCode.ESCAPE) {
                e.consume();
                ventana.close();
            }
        });
        ventana.initOwner(duena);
        ventana.initModality(Modality.WINDOW_MODAL);
        ventana.setTitle(titulo);
        ventana.setScene(escena);
        // En el mismo monitor de la aplicación
        ventana.setX(duena.getX());
        ventana.setY(duena.getY());
        ventana.setMaximized(true);
        ventana.setOnHidden(e -> {
            marco.setCenter(null);
            pantalla.setCenter(vista);
            alCerrar.run();
        });
        ventana.show();
    }

    public void cerrar() {
        ventana.close();
    }
}
