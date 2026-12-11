package com.misgastos.util;

import java.time.format.DateTimeFormatter;

/**
 * Formatos de fecha y hora que usa todo el programa, en un solo lugar. Son los mismos patrones
 * que antes se escribían en cada clase: solo números, así que el resultado no depende del idioma
 * del equipo. {@link DateTimeFormatter} no cambia y se puede compartir entre hilos.
 */
public final class Formatos {

    /** 31/12/2026 */
    public static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    /** 14:05 */
    public static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm");

    /** 31/12/2026 14:05 */
    public static final DateTimeFormatter FECHA_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private Formatos() {
    }
}
