package com.misgastos.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Geometría del plano del casino (DEC-053), sin pantalla: puntos en unidades del plano (lienzo de
 * {@link #ANCHO} × {@link #ALTO}), texto «x,y;x,y;…» para guardarlos, área, punto dentro de un polígono
 * (también cóncavo: L, U, C) y detección de lados que se cruzan.
 */
public final class GeometriaPlano {

    public static final double ANCHO = 1000;
    public static final double ALTO = 750;

    private GeometriaPlano() {
    }

    /** Un punto del plano. */
    public record Vertice(double x, double y) {
    }

    public static String aTexto(List<Vertice> vertices) {
        StringBuilder sb = new StringBuilder();
        for (Vertice v : vertices) {
            if (sb.length() > 0) {
                sb.append(';');
            }
            sb.append(numero(v.x())).append(',').append(numero(v.y()));
        }
        return sb.toString();
    }

    private static String numero(double d) {
        double r = Math.round(d * 10) / 10.0;
        return r == Math.rint(r) ? String.valueOf((long) r) : String.format(Locale.ROOT, "%.1f", r);
    }

    public static List<Vertice> desdeTexto(String texto) {
        List<Vertice> lista = new ArrayList<>();
        if (texto == null || texto.isBlank()) {
            return lista;
        }
        for (String par : texto.split(";")) {
            String[] xy = par.trim().split(",");
            if (xy.length != 2) {
                throw new IllegalArgumentException("Punto mal escrito: «" + par + "»");
            }
            lista.add(new Vertice(Double.parseDouble(xy[0].trim()), Double.parseDouble(xy[1].trim())));
        }
        return lista;
    }

    /** Área con signo (fórmula del cordón de zapato); su valor absoluto es el área. */
    public static double areaConSigno(List<Vertice> p) {
        double s = 0;
        for (int i = 0; i < p.size(); i++) {
            Vertice a = p.get(i);
            Vertice b = p.get((i + 1) % p.size());
            s += a.x() * b.y() - b.x() * a.y();
        }
        return s / 2;
    }

    /** Centro de los vértices (promedio): sirve para poner la etiqueta y para duplicar. */
    public static Vertice centro(List<Vertice> p) {
        double x = 0;
        double y = 0;
        for (Vertice v : p) {
            x += v.x();
            y += v.y();
        }
        return new Vertice(x / p.size(), y / p.size());
    }

    /** Punto dentro del polígono (rayo horizontal); funciona con polígonos cóncavos. */
    public static boolean contiene(List<Vertice> p, double x, double y) {
        boolean dentro = false;
        for (int i = 0, j = p.size() - 1; i < p.size(); j = i++) {
            Vertice a = p.get(i);
            Vertice b = p.get(j);
            if ((a.y() > y) != (b.y() > y) && x < (b.x() - a.x()) * (y - a.y()) / (b.y() - a.y()) + a.x()) {
                dentro = !dentro;
            }
        }
        return dentro;
    }

    /** true si dos lados no vecinos del polígono se cruzan o se tocan. */
    public static boolean seCruza(List<Vertice> p) {
        int n = p.size();
        for (int i = 0; i < n; i++) {
            Vertice a1 = p.get(i);
            Vertice a2 = p.get((i + 1) % n);
            for (int j = i + 1; j < n; j++) {
                if (j == i + 1 || (i == 0 && j == n - 1)) {
                    continue; // lados vecinos: comparten un vértice
                }
                if (segmentosSeTocan(a1, a2, p.get(j), p.get((j + 1) % n))) {
                    return true;
                }
            }
        }
        return false;
    }

    static boolean segmentosSeTocan(Vertice p1, Vertice p2, Vertice q1, Vertice q2) {
        double d1 = cruz(q1, q2, p1);
        double d2 = cruz(q1, q2, p2);
        double d3 = cruz(p1, p2, q1);
        double d4 = cruz(p1, p2, q2);
        if (((d1 > 0 && d2 < 0) || (d1 < 0 && d2 > 0)) && ((d3 > 0 && d4 < 0) || (d3 < 0 && d4 > 0))) {
            return true;
        }
        return (d1 == 0 && sobre(q1, q2, p1)) || (d2 == 0 && sobre(q1, q2, p2))
                || (d3 == 0 && sobre(p1, p2, q1)) || (d4 == 0 && sobre(p1, p2, q2));
    }

    private static double cruz(Vertice a, Vertice b, Vertice c) {
        return (b.x() - a.x()) * (c.y() - a.y()) - (b.y() - a.y()) * (c.x() - a.x());
    }

    private static boolean sobre(Vertice a, Vertice b, Vertice c) {
        return Math.min(a.x(), b.x()) <= c.x() && c.x() <= Math.max(a.x(), b.x())
                && Math.min(a.y(), b.y()) <= c.y() && c.y() <= Math.max(a.y(), b.y());
    }

    /**
     * Por qué una forma no sirve, o null si sirve: al menos 3 puntos, dentro del lienzo, con área y sin
     * lados que se crucen.
     */
    public static String problema(List<Vertice> p) {
        if (p.size() < 3) {
            return "Una forma necesita al menos 3 puntos";
        }
        for (Vertice v : p) {
            if (v.x() < 0 || v.y() < 0 || v.x() > ANCHO || v.y() > ALTO) {
                return "La forma se sale del plano";
            }
        }
        if (seCruza(p)) {
            return "Los lados de la forma se cruzan";
        }
        if (Math.abs(areaConSigno(p)) < 1) {
            return "La forma no tiene área";
        }
        return null;
    }

    /** Polígono regular de n lados (para la ruleta). */
    public static List<Vertice> circulo(double cx, double cy, double radio, int lados) {
        List<Vertice> p = new ArrayList<>();
        for (int i = 0; i < lados; i++) {
            double a = 2 * Math.PI * i / lados;
            p.add(new Vertice(cx + radio * Math.cos(a), cy + radio * Math.sin(a)));
        }
        return p;
    }

    public static List<Vertice> rectangulo(double x, double y, double ancho, double alto) {
        return List.of(new Vertice(x, y), new Vertice(x + ancho, y), new Vertice(x + ancho, y + alto),
                new Vertice(x, y + alto));
    }

    /** Lista de puntos «x,y» a vértices (para escribir las formas del plano inicial). */
    public static List<Vertice> puntos(double... xy) {
        List<Vertice> p = new ArrayList<>();
        for (int i = 0; i + 1 < xy.length; i += 2) {
            p.add(new Vertice(xy[i], xy[i + 1]));
        }
        return p;
    }
}
