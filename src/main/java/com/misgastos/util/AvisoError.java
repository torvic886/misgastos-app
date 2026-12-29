package com.misgastos.util;

import com.misgastos.diagnostico.CodigoError;
import java.util.Arrays;
import javafx.application.Platform;
import javafx.scene.control.Alert;

/**
 * Aviso de que algo falló, con el código para buscarlo en «Diagnóstico y registros» y sin detalles
 * técnicos (DEC-076). Sale uno a la vez: si ya hay uno abierto, el siguiente solo queda en el registro.
 */
public final class AvisoError {

    /** Entre dos avisos de fallas inesperadas; una falla que se repite al dibujar no llena la pantalla. */
    private static final long ESPERA_MS = 60_000;

    private static volatile boolean abierto;
    private static volatile long ultimoInesperado;

    private AvisoError() {
    }

    /** Una pantalla no abrió. */
    public static void pantalla(String nombre, Throwable error) {
        mostrar("No se pudo abrir la pantalla", CodigoError.conCodigo(error,
                "No se pudo abrir «" + nombre + "». Tus datos no se modificaron."));
    }

    /** Algo que la pantalla intentó hacer no se pudo. */
    public static void operacion(String titulo, Throwable error) {
        mostrar(titulo, CodigoError.texto(error));
    }

    /** Falla que ninguna pantalla atrapó. Las internas de JavaFX, sin código nuestro, solo se registran. */
    public static void inesperado(Throwable error) {
        long ahora = System.currentTimeMillis();
        if (!pasaPorElPrograma(error) || ahora - ultimoInesperado < ESPERA_MS) {
            return;
        }
        ultimoInesperado = ahora;
        mostrar("Algo falló", CodigoError.conCodigo(error,
                "Algo falló y es posible que la última acción no se haya completado. Revísala antes de seguir."));
    }

    static boolean pasaPorElPrograma(Throwable error) {
        for (Throwable t = error; t != null; t = t.getCause() == t ? null : t.getCause()) {
            if (Arrays.stream(t.getStackTrace()).anyMatch(f -> f.getClassName().startsWith("com.misgastos."))) {
                return true;
            }
        }
        return false;
    }

    /** Después de lo que se esté haciendo: así también sirve mientras una pantalla se está cargando. */
    private static void mostrar(String titulo, String texto) {
        Platform.runLater(() -> {
            if (abierto) {
                return;
            }
            abierto = true;
            try {
                Avisos.mostrar(Alert.AlertType.ERROR, titulo, texto);
            } finally {
                abierto = false;
            }
        });
    }
}
