package com.misgastos.service;

import java.util.Arrays;
import java.util.regex.Pattern;
import java.util.prefs.Preferences;

/**
 * Colores de baja, media (la mediana) y alta del mapa de calor del plano (DEC-064, DEC-065). Los escoge quien
 * usa el plano y se guardan en este equipo (registro de Windows del usuario), no en la base: solo cambian cómo
 * se ve el plano y el informe, nunca las cifras.
 */
public final class PaletaMapaCalor {

    /** Morado, azul y verde esmeralda: la paleta elegida por el propietario el 2026-12-18. */
    public static final String[] PREDETERMINADA = { "#9333EA", "#3B82F6", "#10B981" };

    private static final String CLAVE = "mapaCalor.colores";
    private static final Pattern HEX = Pattern.compile("#[0-9A-Fa-f]{6}");

    /** Dónde quedan los colores. Las pruebas usan uno en memoria para no tocar el registro real. */
    interface Almacen {
        String leer();

        void guardar(String valor);

        void borrar();
    }

    private static Almacen almacen = new Almacen() {
        private Preferences prefs() {
            return Preferences.userNodeForPackage(PaletaMapaCalor.class);
        }

        @Override
        public String leer() {
            return prefs().get(CLAVE, null);
        }

        @Override
        public void guardar(String valor) {
            prefs().put(CLAVE, valor);
        }

        @Override
        public void borrar() {
            prefs().remove(CLAVE);
        }
    };

    private static volatile String[] actual;

    private PaletaMapaCalor() {
    }

    static void usarAlmacen(Almacen otro) {
        almacen = otro;
        actual = null;
    }

    /** Los tres colores vigentes (baja, media, alta); si no hay guardados o están dañados, los predeterminados. */
    public static String[] actual() {
        String[] a = actual;
        if (a == null) {
            String guardado = null;
            try {
                guardado = almacen.leer();
            } catch (RuntimeException e) {
                guardado = null;
            }
            a = leer(guardado);
            actual = a;
        }
        return a.clone();
    }

    /** Guarda los tres colores, en formato #RRGGBB. */
    public static void guardar(String baja, String media, String alta) {
        String[] nuevos = { normalizar(baja), normalizar(media), normalizar(alta) };
        almacen.guardar(String.join(",", nuevos));
        actual = nuevos;
    }

    /** Vuelve a la paleta predeterminada. */
    public static void restablecer() {
        almacen.borrar();
        actual = PREDETERMINADA.clone();
    }

    public static boolean esPredeterminada() {
        return Arrays.equals(actual(), PREDETERMINADA);
    }

    static String[] leer(String guardado) {
        if (guardado == null) {
            return PREDETERMINADA.clone();
        }
        String[] partes = guardado.split(",");
        if (partes.length != 3) {
            return PREDETERMINADA.clone();
        }
        for (int i = 0; i < 3; i++) {
            partes[i] = partes[i].trim();
            if (!HEX.matcher(partes[i]).matches()) {
                return PREDETERMINADA.clone();
            }
            partes[i] = partes[i].toUpperCase();
        }
        return partes;
    }

    private static String normalizar(String hex) {
        if (hex == null || !HEX.matcher(hex.trim()).matches()) {
            throw new IllegalArgumentException("Color no válido: " + hex + ". Use el formato #RRGGBB.");
        }
        return hex.trim().toUpperCase();
    }
}
