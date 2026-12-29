package com.misgastos.licencia;

import com.misgastos.util.AvisoError;
import javafx.application.Platform;
import javafx.scene.control.Alert;

/**
 * Muestra el aviso de modo solo consulta cuando una pantalla intenta guardar y no atrapa el error.
 * Las pantallas que sí lo atrapan ya muestran el mensaje con su propio aviso.
 */
public final class AvisoSoloConsulta {

    private AvisoSoloConsulta() {
    }

    /** true si el error (o alguna de sus causas) es el rechazo del modo solo consulta. */
    public static boolean esSoloConsulta(Throwable error) {
        for (Throwable t = error; t != null; t = t.getCause()) {
            if (t instanceof ModoSoloConsulta.SoloConsultaException) {
                return true;
            }
            if (t.getCause() == t) {
                break;
            }
        }
        return false;
    }

    /** Se llama en el hilo de JavaFX al arrancar. Las demás fallas sin atrapar se registran y se avisan con código. */
    public static void instalarEnHiloActual() {
        Thread hilo = Thread.currentThread();
        Thread.UncaughtExceptionHandler anterior = hilo.getUncaughtExceptionHandler();
        hilo.setUncaughtExceptionHandler((h, error) -> {
            if (esSoloConsulta(error)) {
                Platform.runLater(AvisoSoloConsulta::mostrar);
                return;
            }
            if (anterior != null) {
                anterior.uncaughtException(h, error);
            }
            AvisoError.inesperado(error);
        });
    }

    public static void mostrar() {
        Alert a = new Alert(Alert.AlertType.WARNING);
        a.setTitle("Modo solo consulta");
        a.setHeaderText("No se guardó el cambio");
        a.setContentText(ModoSoloConsulta.MENSAJE);
        a.showAndWait();
    }
}
