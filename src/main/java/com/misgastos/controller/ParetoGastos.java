package com.misgastos.controller;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

/**
 * Pareto de «En qué se gasta» (DEC-086): cuánto va sumando cada categoría, de mayor a menor, y con cuál se llega
 * al 80 % del gasto. Solo hace cuentas; no consulta datos.
 *
 * @param sumas porcentaje acumulado hasta cada categoría, sin decimales, en el orden recibido
 * @param corte posición de la categoría con la que se llega al 80 %; -1 si las que se ven no alcanzan
 * @param total cuántas categorías tienen gasto, también las que van juntas en «Otras»
 */
record ParetoGastos(List<Integer> sumas, int corte, int total) {

    static final int META = 80;

    /**
     * @param valores gasto de cada categoría, mayor que cero y de mayor a menor
     * @param visibles cuántas se muestran con su nombre
     */
    static ParetoGastos de(List<BigDecimal> valores, int visibles) {
        BigDecimal todo = valores.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        List<Integer> sumas = new ArrayList<>();
        BigDecimal suma = BigDecimal.ZERO;
        int corte = -1;
        for (int i = 0; i < visibles; i++) {
            suma = suma.add(valores.get(i));
            int porcentaje = suma.multiply(BigDecimal.valueOf(100)).divide(todo, 0, RoundingMode.HALF_UP).intValue();
            // 100 % solo cuando de verdad está todo: 99,7 % se muestra como 99 %
            if (suma.compareTo(todo) < 0) {
                porcentaje = Math.min(porcentaje, 99);
            }
            sumas.add(porcentaje);
            // Se compara lo que se ve, para que la línea y el número siempre coincidan
            if (corte < 0 && porcentaje >= META) {
                corte = i;
            }
        }
        return new ParetoGastos(List.copyOf(sumas), corte, valores.size());
    }

    /** La línea sobra si para llegar al 80 % hacen falta todas las categorías. */
    boolean conLinea() {
        return corte >= 0 && corte < total - 1;
    }

    /** Lo que se lee bajo el título. */
    String frase() {
        if (total == 1) {
            return "Todo el gasto está en una categoría";
        }
        if (corte < 0) {
            return "Las " + sumas.size() + " mayores suman el " + sumas.get(sumas.size() - 1) + " % del gasto";
        }
        if (!conLinea()) {
            return "El gasto está repartido entre las " + total + " categorías";
        }
        return (corte + 1) + " de " + total + " categorías " + (corte == 0 ? "suma" : "suman") + " el "
                + sumas.get(corte) + " % del gasto";
    }
}
