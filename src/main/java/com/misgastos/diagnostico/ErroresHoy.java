package com.misgastos.diagnostico;

import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.prefs.Preferences;
import java.util.regex.Pattern;

/**
 * Cuenta los errores de hoy en el registro activo (misgastos.log) para el aviso del botón de
 * Diagnóstico. Lee solo lo que se agregó desde la última vez, así que se puede llamar cada minuto.
 * Recuerda cuántos ya vio el administrador hoy (al abrir Diagnóstico), para mostrar solo los nuevos.
 *
 * Límite conocido: si el registro pasa de 10 MB el mismo día y el programa se abre después, los
 * errores de la parte ya archivada (.gz) no se cuentan; siguen visibles en Diagnóstico.
 */
public final class ErroresHoy {

    private static final Pattern LINEA_ERROR =
            Pattern.compile("^\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}:\\d{2}\\.\\d{3} ERROR\\b");
    private static final String CLAVE_VISTOS = "erroresVistos";
    private static final ErroresHoy INSTANCIA = new ErroresHoy(
            LectorLogsCarpeta.archivoActivo(), Preferences.userNodeForPackage(ErroresHoy.class));

    private final Path archivo;
    private final Preferences preferencias;
    private LocalDate dia;
    private long posicion;
    private int total;

    ErroresHoy(Path archivo, Preferences preferencias) {
        this.archivo = archivo;
        this.preferencias = preferencias;
    }

    public static ErroresHoy instancia() {
        return INSTANCIA;
    }

    /** Errores de hoy que el administrador todavía no vio. Lee el archivo: llamar fuera del hilo de pantalla. */
    public synchronized int sinVer(LocalDate hoy) {
        int vistos = vistosDe(hoy);
        return Math.max(0, contar(hoy) - vistos);
    }

    /** Al abrir Diagnóstico: los errores de hoy quedan como vistos. */
    public synchronized void marcarVistos(LocalDate hoy) {
        preferencias.put(CLAVE_VISTOS, hoy + ":" + contar(hoy));
    }

    synchronized int contar(LocalDate hoy) {
        if (!hoy.equals(dia)) {
            dia = hoy;
            posicion = 0;
            total = 0;
        }
        try {
            if (!Files.isRegularFile(archivo)) {
                return total;
            }
            long tamano = Files.size(archivo);
            if (tamano < posicion) {
                posicion = 0;   // el archivo se archivó y empezó de nuevo: lo ya contado se conserva
            }
            if (tamano == posicion) {
                return total;
            }
            byte[] nuevo;
            try (RandomAccessFile raf = new RandomAccessFile(archivo.toFile(), "r")) {
                raf.seek(posicion);
                nuevo = new byte[(int) Math.min(tamano - posicion, Integer.MAX_VALUE - 8)];
                raf.readFully(nuevo);
            }
            // Solo líneas completas: la última puede estar a medio escribir
            int fin = ultimoSalto(nuevo);
            if (fin < 0) {
                return total;
            }
            String texto = new String(nuevo, 0, fin + 1, StandardCharsets.UTF_8);
            String prefijoHoy = hoy.toString();
            for (String linea : texto.split("\n")) {
                if (linea.startsWith(prefijoHoy) && LINEA_ERROR.matcher(linea).find()) {
                    total++;
                }
            }
            posicion += fin + 1;
        } catch (IOException e) {
            // Sin lectura no hay número; el programa sigue igual
        }
        return total;
    }

    private int vistosDe(LocalDate hoy) {
        String guardado = preferencias.get(CLAVE_VISTOS, "");
        String prefijo = hoy + ":";
        if (!guardado.startsWith(prefijo)) {
            return 0;
        }
        try {
            return Integer.parseInt(guardado.substring(prefijo.length()));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static int ultimoSalto(byte[] datos) {
        for (int i = datos.length - 1; i >= 0; i--) {
            if (datos[i] == '\n') {
                return i;
            }
        }
        return -1;
    }

    /** Carpeta del registro, la misma que usa LectorLogs (LOG_DIR en logback-spring.xml). */
    static final class LectorLogsCarpeta {
        static Path archivoActivo() {
            return new LectorLogs().carpeta().resolve("misgastos.log");
        }
    }
}
