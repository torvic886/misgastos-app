package com.misgastos.controller;

import java.time.YearMonth;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import javafx.collections.FXCollections;
import javafx.scene.control.ComboBox;
import javafx.util.StringConverter;

/** Combo de meses de las pestañas de estadísticas: desde 12 meses atrás hasta el siguiente, con el actual elegido. */
final class SelectorMes {

    private static final Locale ES = new Locale("es", "CO");

    private SelectorMes() {
    }

    static void configurar(ComboBox<YearMonth> combo) {
        YearMonth actual = YearMonth.now();
        List<YearMonth> meses = new ArrayList<>();
        for (int i = 12; i >= -1; i--) {
            meses.add(actual.minusMonths(i));
        }
        combo.setItems(FXCollections.observableArrayList(meses));
        combo.setConverter(new StringConverter<>() {
            @Override
            public String toString(YearMonth mes) {
                if (mes == null) {
                    return "";
                }
                String nombre = mes.getMonth().getDisplayName(TextStyle.FULL, ES);
                return Character.toUpperCase(nombre.charAt(0)) + nombre.substring(1) + " " + mes.getYear();
            }

            @Override
            public YearMonth fromString(String texto) {
                return null;
            }
        });
        combo.setValue(actual);
    }
}
