package com.misgastos.controller;

import java.util.List;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.Region;

/**
 * Un día del Calendario (DEC-078): el número y tantos eventos completos como quepan en la altura que le toque;
 * los demás se resumen en «+N más». Así el mes entero cabe en la pantalla sin cortar textos a la mitad.
 * Arriba a la derecha lleva el «+» para agregar, que se ve al pasar el ratón (DEC-103).
 */
class CeldaDia extends Region {

    private static final double SEPARACION = 2;

    private final Label numero;
    private final List<Label> eventos;
    private final Label mas = new Label();
    private final Button agregar;

    CeldaDia(Label numero, List<Label> eventos, Button agregar) {
        this.agregar = agregar;
        this.numero = numero;
        this.eventos = eventos;
        mas.getStyleClass().add("cal-mas");
        getChildren().add(numero);
        getChildren().addAll(eventos);
        getChildren().addAll(mas, agregar);
        setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);
    }

    /** Cuántos eventos se ven completos; el primero siempre se muestra, aunque no quepa entero. */
    static int caben(double[] altos, double disponible, double altoMas) {
        double total = 0;
        for (double a : altos) {
            total += a + SEPARACION;
        }
        if (total <= disponible) {
            return altos.length;
        }
        double usado = 0;
        int n = 0;
        while (n < altos.length && usado + altos[n] + SEPARACION + altoMas <= disponible) {
            usado += altos[n++] + SEPARACION;
        }
        return Math.max(n, Math.min(1, altos.length));
    }

    @Override
    protected void layoutChildren() {
        double x = snappedLeftInset();
        double ancho = Math.max(0, getWidth() - x - snappedRightInset());
        double y = snappedTopInset();
        double fin = getHeight() - snappedBottomInset();
        double altoNumero = numero.prefHeight(-1);
        numero.resizeRelocate(x, y, Math.min(ancho, numero.prefWidth(-1)), altoNumero);
        double lado = agregar.prefHeight(-1);
        agregar.resizeRelocate(x + ancho - lado, y, lado, lado);
        y += altoNumero + SEPARACION;

        double[] altos = eventos.stream().mapToDouble(l -> l.prefHeight(ancho)).toArray();
        double altoMas = eventos.isEmpty() ? 0 : numero.prefHeight(-1);
        int n = caben(altos, fin - y, altoMas);
        boolean hayMas = n < eventos.size();
        for (int i = 0; i < eventos.size(); i++) {
            Label l = eventos.get(i);
            l.setVisible(i < n);
            if (i < n) {
                double alto = Math.max(0, Math.min(altos[i], fin - y - (hayMas ? altoMas : 0)));
                l.resizeRelocate(x, y, ancho, alto);
                y += alto + SEPARACION;
            }
        }
        mas.setVisible(hayMas);
        if (hayMas) {
            mas.setText("+" + (eventos.size() - n) + " más");
            mas.resizeRelocate(x, y, ancho, altoMas);
        }
    }

    // La altura la reparte la cuadrícula por igual entre las semanas, no según el contenido de cada día
    @Override
    protected double computePrefHeight(double ancho) {
        return 0;
    }

    @Override
    protected double computeMinHeight(double ancho) {
        return 0;
    }

    @Override
    protected double computePrefWidth(double alto) {
        return 0;
    }

    @Override
    protected double computeMinWidth(double alto) {
        return 0;
    }
}
