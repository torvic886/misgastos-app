package com.misgastos.service;

import com.misgastos.model.Tarea.Prioridad;
import com.misgastos.model.TareaFija.Frecuencia;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;

/**
 * Archivo de tareas (TAR-018, DEC-068): las tareas fijas y las tareas pendientes, para pasarlas a otra
 * instalación o a una versión nueva del programa. Texto UTF-8, una línea por tarea, campos separados por
 * tabulador; usuarios por nombre de usuario y categorías por nombre. No lleva el historial de tareas hechas ni
 * los gastos. Solo lee y escribe: emparejar lo hace {@link TareaFijaService#importar}.
 */
public final class ArchivoTareas {

    public static final String CABECERA = "EXPENSEFLOW-TAREAS\t1";
    public static final String EXTENSION = "tareas";

    public record FijaArchivo(String nombre, String detalle, Frecuencia frecuencia, int dia, Integer mes,
            String responsable, Prioridad prioridad, int avisoDias, String categoria, String subcategoria,
            boolean activa) {
    }

    /** fija y periodo: si la tarea es un periodo de una tarea fija (nombre de la fija), si no vacíos. */
    public record TareaArchivo(String titulo, String detalle, String responsable, LocalDate fecha, LocalTime hora,
            Prioridad prioridad, int avisoDias, String fija, String periodo) {
    }

    public record Contenido(List<FijaArchivo> fijas, List<TareaArchivo> tareas) {
    }

    private ArchivoTareas() {
    }

    public static String escribir(Contenido c) {
        StringBuilder sb = new StringBuilder(CABECERA).append('\n');
        for (FijaArchivo f : c.fijas()) {
            linea(sb, "FIJA", f.nombre(), f.detalle(), f.frecuencia().name(), String.valueOf(f.dia()),
                    f.mes() == null ? "" : String.valueOf(f.mes()), f.responsable(), f.prioridad().name(),
                    String.valueOf(f.avisoDias()), f.categoria(), f.subcategoria(), f.activa() ? "SI" : "NO");
        }
        for (TareaArchivo t : c.tareas()) {
            linea(sb, "TAREA", t.titulo(), t.detalle(), t.responsable(), t.fecha().toString(),
                    t.hora() == null ? "" : t.hora().toString(), t.prioridad().name(), String.valueOf(t.avisoDias()),
                    t.fija(), t.periodo());
        }
        return sb.toString();
    }

    /** Lee el archivo. Un error dice la línea que falla y no deja nada a medias. */
    public static Contenido leer(String texto) {
        if (texto == null) {
            throw new IllegalArgumentException("El archivo está vacío");
        }
        String[] lineas = texto.replace("\uFEFF", "").split("\r?\n");
        if (lineas.length == 0 || !CABECERA.equals(lineas[0].trim())) {
            throw new IllegalArgumentException("El archivo no es de tareas exportadas desde ExpenseFlow");
        }
        List<FijaArchivo> fijas = new ArrayList<>();
        List<TareaArchivo> tareas = new ArrayList<>();
        for (int i = 1; i < lineas.length; i++) {
            if (lineas[i].isBlank()) {
                continue;
            }
            String[] c = lineas[i].split("\t", -1);
            try {
                switch (c[0]) {
                    case "FIJA" -> {
                        exigir(c, 12);
                        fijas.add(new FijaArchivo(texto(c[1]), vacioANull(c[2]), Frecuencia.valueOf(c[3]),
                                Integer.parseInt(c[4]), c[5].isEmpty() ? null : Integer.valueOf(c[5]), texto(c[6]),
                                Prioridad.valueOf(c[7]), Integer.parseInt(c[8]), vacioANull(c[9]), vacioANull(c[10]),
                                "SI".equals(c[11])));
                    }
                    case "TAREA" -> {
                        exigir(c, 10);
                        tareas.add(new TareaArchivo(texto(c[1]), vacioANull(c[2]), texto(c[3]), LocalDate.parse(c[4]),
                                c[5].isEmpty() ? null : LocalTime.parse(c[5]), Prioridad.valueOf(c[6]),
                                Integer.parseInt(c[7]), vacioANull(c[8]), vacioANull(c[9])));
                    }
                    default -> throw new IllegalArgumentException("tipo de línea desconocido «" + c[0] + "»");
                }
            } catch (IllegalArgumentException | DateTimeParseException e) {
                throw new IllegalArgumentException("Línea " + (i + 1) + " del archivo: " + e.getMessage(), e);
            }
        }
        return new Contenido(fijas, tareas);
    }

    private static void exigir(String[] c, int n) {
        if (c.length != n) {
            throw new IllegalArgumentException("se esperaban " + n + " campos y hay " + c.length);
        }
    }

    private static void linea(StringBuilder sb, String... campos) {
        for (int i = 0; i < campos.length; i++) {
            if (i > 0) {
                sb.append('\t');
            }
            sb.append(i == 0 ? campos[i] : escapar(campos[i]));
        }
        sb.append('\n');
    }

    /** Tabuladores, saltos de línea y barras invertidas del texto se guardan como \t, \n y \\. */
    static String escapar(String s) {
        if (s == null) {
            return "";
        }
        return s.replace("\\", "\\\\").replace("\t", "\\t").replace("\r", "").replace("\n", "\\n");
    }

    static String texto(String s) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (ch == '\\' && i + 1 < s.length()) {
                char sig = s.charAt(++i);
                sb.append(sig == 't' ? '\t' : sig == 'n' ? '\n' : sig);
            } else {
                sb.append(ch);
            }
        }
        return sb.toString();
    }

    private static String vacioANull(String s) {
        return s.isEmpty() ? null : texto(s);
    }
}
