package com.misgastos.service;

import com.misgastos.service.PlanoService.ElementoPlano;
import com.misgastos.service.PlanoService.ZonaPlano;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Archivo del plano del casino (DEC-061): pasa el plano a otra instalación o a una versión nueva del
 * programa. Texto UTF-8, una línea por elemento fijo, zona o máquina, con los campos separados por
 * tabulador. Las máquinas van por su código (no por el número interno de la base), así el archivo sirve
 * en una base distinta. Solo lee y escribe: emparejar y validar el plano lo hacen la pantalla y
 * {@link PlanoService#guardar}.
 */
public final class ArchivoPlano {

    /** Primera línea del archivo; el número es la versión del formato. */
    public static final String CABECERA = "EXPENSEFLOW-PLANO\t1";
    public static final String EXTENSION = "plano";

    /** Máquina del archivo: código, centro, giro y tamaño. */
    public record MaquinaArchivo(long codigo, double x, double y, double rotacion, double ancho, double alto) {
    }

    public record Contenido(List<ElementoPlano> elementos, List<ZonaPlano> zonas, List<MaquinaArchivo> maquinas) {
    }

    private ArchivoPlano() {
    }

    public static String escribir(Contenido c) {
        StringBuilder sb = new StringBuilder(CABECERA).append('\n');
        for (ElementoPlano e : c.elementos()) {
            linea(sb, "ELEMENTO", e.tipo(), e.etiqueta(), GeometriaPlano.aTexto(e.vertices()));
        }
        for (ZonaPlano z : c.zonas()) {
            linea(sb, "ZONA", z.codigo(), z.nombre(), z.color(),
                    z.capacidad() == null ? "" : String.valueOf(z.capacidad()), GeometriaPlano.aTexto(z.vertices()));
        }
        for (MaquinaArchivo m : c.maquinas()) {
            linea(sb, "MAQUINA", String.valueOf(m.codigo()), numero(m.x()), numero(m.y()), numero(m.rotacion()),
                    numero(m.ancho()), numero(m.alto()));
        }
        return sb.toString();
    }

    /** Lee el archivo. Un error dice la línea que falla y no deja nada a medias. */
    public static Contenido leer(String texto) {
        if (texto == null) {
            throw new IllegalArgumentException("El archivo está vacío");
        }
        String[] lineas = texto.replace("﻿", "").split("\r?\n");
        if (lineas.length == 0 || !CABECERA.equals(lineas[0].trim())) {
            throw new IllegalArgumentException("El archivo no es un plano exportado desde ExpenseFlow");
        }
        List<ElementoPlano> elementos = new ArrayList<>();
        List<ZonaPlano> zonas = new ArrayList<>();
        List<MaquinaArchivo> maquinas = new ArrayList<>();
        Set<Long> codigos = new HashSet<>();
        for (int i = 1; i < lineas.length; i++) {
            String l = lineas[i];
            if (l.isBlank()) {
                continue;
            }
            String[] c = l.split("\t", -1);
            try {
                switch (c[0]) {
                    case "ELEMENTO" -> {
                        exigir(c, 4);
                        elementos.add(new ElementoPlano(c[1], c[2], GeometriaPlano.desdeTexto(c[3])));
                    }
                    case "ZONA" -> {
                        exigir(c, 6);
                        Integer capacidad = c[4].isBlank() ? null : Integer.valueOf(c[4].trim());
                        zonas.add(new ZonaPlano(c[1], c[2], c[3], capacidad, GeometriaPlano.desdeTexto(c[5])));
                    }
                    case "MAQUINA" -> {
                        exigir(c, 7);
                        long codigo = Long.parseLong(c[1].trim());
                        if (!codigos.add(codigo)) {
                            throw new IllegalArgumentException("la máquina " + codigo + " está dos veces");
                        }
                        maquinas.add(new MaquinaArchivo(codigo, num(c[2]), num(c[3]), num(c[4]), num(c[5]), num(c[6])));
                    }
                    default -> throw new IllegalArgumentException("tipo de línea desconocido «" + c[0] + "»");
                }
            } catch (NumberFormatException ex) {
                throw new IllegalArgumentException("Línea " + (i + 1) + " del archivo: número mal escrito");
            } catch (IllegalArgumentException ex) {
                throw new IllegalArgumentException("Línea " + (i + 1) + " del archivo: " + ex.getMessage());
            }
        }
        if (elementos.stream().noneMatch(e -> "CONTORNO".equals(e.tipo()))) {
            throw new IllegalArgumentException("El archivo no trae el contorno del casino");
        }
        return new Contenido(elementos, zonas, maquinas);
    }

    private static void exigir(String[] c, int campos) {
        if (c.length != campos) {
            throw new IllegalArgumentException("se esperaban " + campos + " campos y hay " + c.length);
        }
    }

    private static double num(String s) {
        return Double.parseDouble(s.trim());
    }

    private static void linea(StringBuilder sb, String... campos) {
        for (int i = 0; i < campos.length; i++) {
            if (i > 0) {
                sb.append('\t');
            }
            sb.append(limpio(campos[i]));
        }
        sb.append('\n');
    }

    /** Un nombre con tabulador o salto de línea rompería la línea: se cambian por espacios. */
    private static String limpio(String s) {
        return s == null ? "" : s.replace('\t', ' ').replace('\r', ' ').replace('\n', ' ');
    }

    private static String numero(double d) {
        double r = Math.round(d * 10) / 10.0;
        return r == Math.rint(r) ? String.valueOf((long) r) : String.format(Locale.ROOT, "%.1f", r);
    }
}
