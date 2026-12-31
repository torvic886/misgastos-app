package com.misgastos.util;

import java.text.Normalizer;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.function.ToLongFunction;

/**
 * Señala textos que quizá están mal escritos: espacios de más, parecidos a otro más usado o solo números
 * (DEC-117). Solo sugiere; no cambia nada.
 */
public final class TextoSospechoso {

    /** Con menos letras, una de diferencia suele ser otra palabra (casa y caja). */
    private static final int MINIMO_LETRAS = 5;

    /** {@code parecido}: el texto más usado al que se parece, o null. */
    public record Sugerencia(String etiqueta, String parecido) {
    }

    private TextoSospechoso() {
    }

    /** Sugerencia de cada texto que la tiene. */
    public static <T> Map<String, Sugerencia> revisar(List<T> todos, Function<T, String> texto, ToLongFunction<T> usos) {
        Map<String, Sugerencia> r = new HashMap<>();
        List<String> claves = todos.stream().map(t -> clave(texto.apply(t))).toList();
        for (int i = 0; i < todos.size(); i++) {
            String valor = texto.apply(todos.get(i));
            T mejor = null;
            for (int j = 0; j < todos.size(); j++) {
                T otro = todos.get(j);
                if (i != j && gana(otro, todos.get(i), texto, usos) && parecidos(claves.get(i), claves.get(j))
                        && (mejor == null || gana(otro, mejor, texto, usos))) {
                    mejor = otro;
                }
            }
            String parecido = mejor == null ? null : sinEspaciosDeMas(texto.apply(mejor));
            if (!valor.equals(sinEspaciosDeMas(valor))) {
                r.put(valor, new Sugerencia("Espacios de más", parecido));
            } else if (parecido != null) {
                r.put(valor, new Sugerencia("Parecido a «" + parecido + "»", parecido));
            } else if (valor.matches("[\\d .,-]+")) {
                r.put(valor, new Sugerencia("Solo números", null));
            }
        }
        return r;
    }

    public static String sinEspaciosDeMas(String texto) {
        return texto.replaceAll("\\s+", " ").trim();
    }

    /** El más usado; si empatan, uno fijo, para que no se señalen el uno al otro. */
    private static <T> boolean gana(T a, T b, Function<T, String> texto, ToLongFunction<T> usos) {
        int c = Long.compare(usos.applyAsLong(a), usos.applyAsLong(b));
        return c > 0 || c == 0 && texto.apply(a).compareTo(texto.apply(b)) < 0;
    }

    private static String clave(String texto) {
        return Normalizer.normalize(sinEspaciosDeMas(texto), Normalizer.Form.NFD).replaceAll("\\p{M}", "")
            .toLowerCase(Locale.ROOT);
    }

    /** Iguales sin tildes ni mayúsculas, o con una sola letra puesta, quitada o cambiada. Un número distinto no cuenta. */
    static boolean parecidos(String a, String b) {
        if (a.equals(b)) {
            return true;
        }
        if (Math.min(a.length(), b.length()) < MINIMO_LETRAS || Math.abs(a.length() - b.length()) > 1
                || !a.replaceAll("\\D", "").equals(b.replaceAll("\\D", ""))) {
            return false;
        }
        int i = 0;
        while (i < a.length() && i < b.length() && a.charAt(i) == b.charAt(i)) {
            i++;
        }
        String restoA = a.substring(i);
        String restoB = b.substring(i);
        return !restoA.isEmpty() && restoA.substring(1).equals(restoB)
            || !restoB.isEmpty() && restoB.substring(1).equals(restoA)
            || !restoA.isEmpty() && !restoB.isEmpty() && restoA.substring(1).equals(restoB.substring(1));
    }
}
