package com.misgastos.controller;

import java.time.Duration;
import java.time.LocalTime;
import java.util.List;
import javafx.beans.binding.DoubleBinding;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/** «Así queda el día» (DEC-105): una barra por turno sobre las horas del día. Solo dibuja lo que recibe. */
public class DiaTurnosVista extends VBox {

    /** Turno por dibujar. {@code detalle} va después de las horas; {@code tono} es la clase CSS del color. */
    public record Barra(String nombre, LocalTime inicio, LocalTime fin, String detalle, String tono) {
    }

    private static final int DIA = 24 * 60;
    private static final int PASO = 2 * 60;
    private static final double ANCHO_NOMBRE = 140;

    /** Minutos que dura; si termina antes de empezar, sigue al otro día. */
    static int minutos(LocalTime inicio, LocalTime fin) {
        int m = (int) Duration.between(inicio, fin).toMinutes();
        return m < 0 ? m + DIA : m;
    }

    public void mostrar(List<Barra> barras) {
        getChildren().clear();
        if (barras.isEmpty()) {
            Label vacio = new Label("No hay turnos activos");
            vacio.getStyleClass().add("card-hint");
            getChildren().add(vacio);
            return;
        }
        int desde = barras.stream().mapToInt(DiaTurnosVista::inicio).min().orElse(0) / PASO * PASO;
        int ultimo = barras.stream().mapToInt(b -> inicio(b) + minutos(b.inicio(), b.fin())).max().orElse(DIA);
        int hasta = (ultimo + PASO - 1) / PASO * PASO;
        for (Barra b : barras) {
            getChildren().add(fila(b, desde, hasta));
        }
        getChildren().add(horas(desde, hasta));
    }

    private static int inicio(Barra b) {
        return b.inicio().toSecondOfDay() / 60;
    }

    private static HBox fila(Barra b, int desde, int hasta) {
        Label nombre = new Label(b.nombre());
        nombre.getStyleClass().add("dia-nombre");
        Pane franja = franja(38);
        for (int m = desde; m <= hasta; m += PASO) {
            Region linea = new Region();
            linea.getStyleClass().add("dia-linea");
            linea.layoutXProperty().bind(posicion(franja, m, desde, hasta));
            linea.resize(1, 38);
            linea.setPrefSize(1, 38);
            franja.getChildren().add(linea);
        }
        Label barra = new Label(b.inicio() + " – " + b.fin() + " · " + b.detalle());
        barra.getStyleClass().addAll("dia-barra", b.tono());
        barra.setTooltip(new Tooltip(b.nombre() + ": " + barra.getText()));
        barra.setLayoutY(4);
        barra.setMinHeight(30);
        barra.setPrefHeight(30);
        barra.layoutXProperty().bind(posicion(franja, inicio(b), desde, hasta));
        DoubleBinding ancho = franja.widthProperty()
                .multiply(minutos(b.inicio(), b.fin()) / (double) (hasta - desde));
        barra.minWidthProperty().bind(ancho);
        barra.prefWidthProperty().bind(ancho);
        barra.maxWidthProperty().bind(ancho);
        franja.getChildren().add(barra);
        return renglon(nombre, franja);
    }

    private static HBox horas(int desde, int hasta) {
        Pane franja = franja(18);
        for (int m = desde; m <= hasta; m += PASO) {
            Label hora = new Label(LocalTime.of(m / 60 % 24, 0).toString());
            hora.getStyleClass().add("dia-hora");
            // La primera y la última se alinean con el borde para no salirse
            double corrido = m == desde ? 0 : m == hasta ? 1 : 0.5;
            hora.layoutXProperty().bind(posicion(franja, m, desde, hasta)
                    .subtract(hora.widthProperty().multiply(corrido)));
            franja.getChildren().add(hora);
        }
        return renglon(new Label(), franja);
    }

    private static HBox renglon(Label nombre, Pane franja) {
        nombre.setMinWidth(ANCHO_NOMBRE);
        nombre.setPrefWidth(ANCHO_NOMBRE);
        nombre.setMaxWidth(ANCHO_NOMBRE);
        HBox renglon = new HBox(nombre, franja);
        renglon.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(franja, Priority.ALWAYS);
        return renglon;
    }

    private static Pane franja(double alto) {
        Pane p = new Pane();
        p.setMinSize(0, alto);
        p.setPrefSize(400, alto);
        return p;
    }

    private static DoubleBinding posicion(Pane franja, int minuto, int desde, int hasta) {
        return franja.widthProperty().multiply((minuto - desde) / (double) (hasta - desde));
    }
}
