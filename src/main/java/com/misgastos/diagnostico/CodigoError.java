package com.misgastos.diagnostico;

import com.misgastos.licencia.ModoSoloConsulta;
import java.io.IOException;
import java.util.Collections;
import java.util.Locale;
import java.util.Map;
import java.util.WeakHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Lo que se le dice al usuario cuando algo falla, con un código que conecta el aviso con la línea
 * del registro (pantalla «Diagnóstico y registros»).
 *
 * - Si el error lo lanzó nuestro propio código con un mensaje pensado para el usuario
 *   («La fecha de inicio debe ser anterior…»), se muestra ese mensaje tal cual, sin código.
 * - Si es un error inesperado (base de datos, archivo, fallo interno), se muestra un texto claro
 *   y el código «E-7F3A2» en lugar del mensaje técnico. El mismo código aparece en la línea ERROR
 *   del registro ({@link ConvertidorCodigo}); si nadie lo había registrado, se registra aquí.
 */
public final class CodigoError {

    private static final Logger log = LoggerFactory.getLogger("com.misgastos.errores");

    /** Errores que ya quedaron en el registro con su código (sin retenerlos en memoria). */
    private static final Map<Throwable, Boolean> REGISTRADOS = Collections.synchronizedMap(new WeakHashMap<>());

    private CodigoError() {
    }

    /** «E-7F3A2»: sale de la identidad del error, así el aviso y el registro dan el mismo. */
    public static String codigo(Throwable error) {
        int h = System.identityHashCode(error);
        int mezcla = (h ^ (h >>> 16)) & 0xFFFFF;
        return "E-" + String.format(Locale.ROOT, "%05X", mezcla);
    }

    static void marcarRegistrado(Throwable error) {
        REGISTRADOS.put(error, Boolean.TRUE);
    }

    /** Texto para el usuario. Úsalo en vez de {@code e.getMessage()} en los avisos. */
    public static String texto(Throwable error) {
        if (error == null) {
            return "Ocurrió un error inesperado.";
        }
        if (esParaElUsuario(error)) {
            return error.getMessage();
        }
        String explicacion = tieneCausa(error, IOException.class)
            ? "No se pudo leer o escribir el archivo. Si está abierto en otro programa (por ejemplo, Excel), "
                + "ciérralo e inténtalo de nuevo."
            : "Ocurrió un error inesperado.";
        return conCodigo(error, explicacion);
    }

    /** La explicación dada más el código del error, que queda en el registro si no estaba. */
    public static String conCodigo(Throwable error, String explicacion) {
        if (!REGISTRADOS.containsKey(error)) {
            log.error("Error mostrado al usuario sin registro previo", error);
        }
        return explicacion + "\n\nCódigo: " + codigo(error)
            + "\nSi se repite, búscalo en «Diagnóstico y registros» o dáselo a quien te da soporte.";
    }

    /**
     * Texto para cuando el programa no pudo abrir: el mensaje escrito para el usuario, si lo hay, y el código
     * cuando detrás hay un error técnico. Sin mencionar Diagnóstico, que todavía no se puede abrir.
     */
    public static String textoArranque(Throwable error) {
        boolean propio = esParaElUsuario(error);
        String texto = propio ? error.getMessage() : "No se pudo preparar la base de datos. "
            + "Tus copias están en la carpeta MisGastos\\respaldos.";
        return propio && error.getCause() == null ? texto : texto + "\n\nCódigo: " + codigo(error)
            + "\nDáselo a quien te da soporte: el detalle quedó en la carpeta MisGastos\\logs.";
    }

    /**
     * Mensaje escrito para el usuario: lo lanzó nuestro código (paquete com.misgastos) como
     * validación o regla de negocio, o es el aviso de solo consulta de la licencia. Las reglas de
     * negocio escritas como {@code new RuntimeException("texto")} (sin otra excepción detrás) también
     * cuentan: así están escritas casi todas las de los servicios. Un error técnico envuelto lleva su
     * causa y sigue saliendo con código.
     */
    static boolean esParaElUsuario(Throwable error) {
        if (error instanceof ModoSoloConsulta.SoloConsultaException) {
            return true;
        }
        String mensaje = error.getMessage();
        if (mensaje == null || mensaje.isBlank()) {
            return false;
        }
        boolean validacion = error instanceof IllegalArgumentException || error instanceof IllegalStateException
            || error.getClass().getName().startsWith("com.misgastos.")
            || (error.getClass() == RuntimeException.class && error.getCause() == null);
        if (!validacion) {
            return false;
        }
        StackTraceElement[] pila = error.getStackTrace();
        return pila.length > 0 && pila[0].getClassName().startsWith("com.misgastos.");
    }

    private static boolean tieneCausa(Throwable error, Class<? extends Throwable> tipo) {
        for (Throwable t = error; t != null; t = t.getCause() == t ? null : t.getCause()) {
            if (tipo.isInstance(t)) {
                return true;
            }
        }
        return false;
    }
}
