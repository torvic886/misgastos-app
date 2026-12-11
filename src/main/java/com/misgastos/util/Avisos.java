package com.misgastos.util;

import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;

import java.util.Optional;

/**
 * Aviso simple de una línea de título y un texto, igual al que varias pantallas armaban cada una
 * por su cuenta: tipo, título, sin cabecera y el mensaje. El aspecto común lo pone
 * {@link EstilosVentanas} al abrirse, como antes. Se llama desde el hilo de JavaFX.
 */
public final class Avisos {

    private Avisos() {
    }

    /** Arma el aviso sin mostrarlo. */
    public static Alert crear(Alert.AlertType tipo, String titulo, String mensaje) {
        Alert alert = new Alert(tipo);
        alert.setTitle(titulo);
        alert.setHeaderText(null);
        alert.setContentText(mensaje);
        return alert;
    }

    /** Muestra el aviso, espera a que se cierre y devuelve el botón elegido. */
    public static Optional<ButtonType> mostrar(Alert.AlertType tipo, String titulo, String mensaje) {
        return crear(tipo, titulo, mensaje).showAndWait();
    }

    /** Confirmación con Aceptar y Cancelar: true solo si se eligió Aceptar. */
    public static boolean confirmar(String titulo, String mensaje) {
        Optional<ButtonType> respuesta = mostrar(Alert.AlertType.CONFIRMATION, titulo, mensaje);
        return respuesta.isPresent() && respuesta.get() == ButtonType.OK;
    }
}
