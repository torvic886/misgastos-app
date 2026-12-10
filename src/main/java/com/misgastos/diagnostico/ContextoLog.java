package com.misgastos.diagnostico;

/**
 * Quién está usando el programa y en qué pantalla, para escribirlo en cada línea del registro:
 * {@code 2026-12-10 11:14:29.512 ERROR [JavaFX Application Thread] {owner · Informes} ...}.
 *
 * Es estático y no por hilo (MDC) a propósito: es una aplicación de escritorio de un solo usuario
 * a la vez, y así también lo ven los hilos de fondo (exportaciones, consultas, importaciones).
 */
public final class ContextoLog {

    private static volatile String usuario;
    private static volatile String pantalla;

    private ContextoLog() {
    }

    /** Al iniciar sesión. */
    public static void iniciarSesion(String nombreUsuario) {
        usuario = vacioANull(nombreUsuario);
        pantalla = null;
    }

    /** Al cerrar sesión. */
    public static void cerrarSesion() {
        usuario = null;
        pantalla = null;
    }

    /** Al abrir una pantalla desde el menú. */
    public static void pantalla(String nombre) {
        pantalla = vacioANull(nombre);
    }

    /** «owner · Informes», «owner», «Informes» o "" si no hay nada. */
    public static String texto() {
        String u = usuario;
        String p = pantalla;
        if (u == null && p == null) {
            return "";
        }
        if (u == null) {
            return p;
        }
        return p == null ? u : u + " · " + p;
    }

    private static String vacioANull(String texto) {
        if (texto == null) {
            return null;
        }
        // Las llaves y saltos de línea romperían la lectura de la línea en Diagnóstico
        String limpio = texto.replace('{', '(').replace('}', ')').replaceAll("\\s+", " ").trim();
        return limpio.isEmpty() ? null : limpio;
    }
}
