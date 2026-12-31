package com.misgastos.util;

import java.time.YearMonth;
import java.time.format.TextStyle;
import java.util.Locale;
import java.util.stream.LongStream;
import javafx.scene.control.ComboBox;
import javafx.util.StringConverter;

/** Lista para elegir un mes: «Diciembre 2026», del más reciente al más antiguo. */
public final class SelectorMes {

    private static final Locale ES = new Locale("es");

    private SelectorMes() {
    }

    /** Llena la lista con los meses de {@code desde} a {@code hasta}. Un mes de fuera también se puede mostrar. */
    public static void configurar(ComboBox<YearMonth> lista, YearMonth desde, YearMonth hasta) {
        lista.setConverter(new StringConverter<>() {
            @Override
            public String toString(YearMonth mes) {
                return mes == null ? "" : nombre(mes);
            }

            @Override
            public YearMonth fromString(String texto) {
                return lista.getValue();
            }
        });
        lista.getItems().setAll(LongStream.iterate(0, i -> !hasta.minusMonths(i).isBefore(desde), i -> i + 1)
            .mapToObj(hasta::minusMonths).toList());
    }

    /** "Diciembre 2026" */
    public static String nombre(YearMonth mes) {
        String nombre = mes.getMonth().getDisplayName(TextStyle.FULL_STANDALONE, ES);
        return nombre.substring(0, 1).toUpperCase(ES) + nombre.substring(1) + " " + mes.getYear();
    }
}
