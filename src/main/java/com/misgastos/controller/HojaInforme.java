package com.misgastos.controller;

import com.misgastos.service.diseno.Diseno;
import com.misgastos.service.diseno.InformeHoja;
import com.misgastos.service.diseno.InformeHoja.Bloque;
import com.misgastos.service.diseno.InformeHoja.FilaHoja;
import com.misgastos.service.diseno.InformeHoja.Lado;
import java.util.List;
import java.util.function.IntPredicate;
import java.util.stream.IntStream;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.text.TextAlignment;

/**
 * Vista «Hoja» de un informe (DEC-092, DEC-093): los mismos textos y el mismo orden que su PDF.
 * Solo dibuja lo que trae {@link InformeHoja}; no calcula nada.
 */
final class HojaInforme {

    /** Con más filas la pantalla se vuelve lenta; el PDF, el Excel y el texto sí las traen todas. */
    static final int FILAS_EN_PANTALLA = 400;

    private HojaInforme() {
    }

    static Region crear(InformeHoja informe) {
        Label periodo = texto(informe.periodo() == null ? "" : informe.periodo(), "hoja-periodo");
        periodo.setMaxWidth(Double.MAX_VALUE);
        VBox cuerpo = new VBox(texto(informe.titulo(), "hoja-titulo"), periodo);
        cuerpo.getStyleClass().add("hoja-cuerpo");
        for (String[] dato : informe.datos()) {
            cuerpo.getChildren().add(new HBox(5, texto(dato[0] + ":", "hoja-etiqueta"), texto(dato[1], "hoja-dato")));
        }
        if (!informe.resumen().isBlank()) {
            cuerpo.getChildren().add(parrafo(informe.resumen(), "hoja-resumen"));
        }
        if (!informe.indicadores().isEmpty()) {
            cuerpo.getChildren().add(indicadores(informe.indicadores()));
        }
        for (Bloque bloque : informe.bloques()) {
            cuerpo.getChildren().addAll(texto(bloque.seccion().toUpperCase(), "hoja-seccion"), tabla(bloque));
            if (bloque.filas().size() > FILAS_EN_PANTALLA) {
                cuerpo.getChildren().add(parrafo("Aquí se ven las primeras " + Diseno.entero(FILAS_EN_PANTALLA - 1)
                        + " filas y el total. El PDF, el Excel y la vista Texto traen las "
                        + Diseno.entero(bloque.filas().size()) + ".", "hoja-nota"));
            }
        }
        if (!informe.nota().isBlank()) {
            cuerpo.getChildren().add(parrafo(informe.nota(), "hoja-nota"));
        }

        Region espacio = new Region();
        HBox.setHgrow(espacio, Priority.ALWAYS);
        HBox franja = new HBox(texto(Diseno.APP + "  ·  " + informe.nombre(), "hoja-franja-texto"), espacio,
                texto("Vista previa", "hoja-franja-texto"));
        franja.getStyleClass().add("hoja-franja");

        VBox hoja = new VBox(franja, cuerpo);
        hoja.getStyleClass().add("hoja");
        return hoja;
    }

    private static Node indicadores(List<String[]> pares) {
        HBox fila = new HBox(8);
        for (String[] par : pares) {
            VBox tarjeta = new VBox(1, texto(par[0], "hoja-etiqueta"), texto(par[1], "hoja-valor"));
            tarjeta.getStyleClass().add("hoja-indicador");
            HBox.setHgrow(tarjeta, Priority.ALWAYS);
            fila.getChildren().add(tarjeta);
        }
        return fila;
    }

    private static GridPane tabla(Bloque bloque) {
        GridPane tabla = new GridPane();
        int linea = 0;
        if (!bloque.columnas().isEmpty()) {
            agregar(tabla, linea++, bloque.columnas(), bloque.lados(), "hoja-encabezado", c -> false,
                    bloque::destacada);
        }
        int total = bloque.filas().size();
        for (int i = 0; i < total; i++) {
            // Si son demasiadas, se saltan las del medio y queda la última, que es la del total
            if (i >= FILAS_EN_PANTALLA - 1 && i < total - 1) {
                continue;
            }
            FilaHoja fila = bloque.filas().get(i);
            List<Lado> lados = IntStream.range(0, fila.textos().size())
                    .mapToObj(c -> fila.lado(c, bloque.lados())).toList();
            agregar(tabla, linea++, fila.textos(), lados, estilo(fila), fila::roja, bloque::destacada);
        }
        return tabla;
    }

    private static String estilo(FilaHoja fila) {
        return switch (fila.tipo()) {
            case DESTACADA -> "hoja-destacada";
            case GRUPO -> "hoja-grupo";
            case SUBTOTAL -> "hoja-subtotal";
            case TOTAL -> "hoja-total";
            default -> "hoja-fila";
        };
    }

    private static void agregar(GridPane tabla, int linea, List<String> textos, List<Lado> lados, String estilo,
            IntPredicate roja, IntPredicate destacada) {
        for (int c = 0; c < textos.size(); c++) {
            Label celda = texto(textos.get(c), "hoja-celda");
            celda.getStyleClass().add(estilo);
            if (destacada.test(c)) {
                celda.getStyleClass().add("hoja-columna-total");
            }
            if (roja.test(c)) {
                celda.getStyleClass().add("hoja-negativo");
            }
            celda.setMaxWidth(Double.MAX_VALUE);
            celda.setAlignment(posicion(lados.get(c)));
            if (linea == 0) {
                // Con títulos de uno y de dos renglones, todos llenan el alto del encabezado
                celda.setMaxHeight(Double.MAX_VALUE);
                celda.setTextAlignment(lados.get(c) == Lado.DERECHA ? TextAlignment.RIGHT : TextAlignment.CENTER);
            }
            GridPane.setHgrow(celda, Priority.ALWAYS);
            tabla.add(celda, c, linea);
        }
    }

    private static Pos posicion(Lado lado) {
        return switch (lado) {
            case IZQUIERDA -> Pos.CENTER_LEFT;
            case CENTRO -> Pos.CENTER;
            case DERECHA -> Pos.CENTER_RIGHT;
        };
    }

    private static Label parrafo(String texto, String estilo) {
        Label parrafo = texto(texto, estilo);
        parrafo.setWrapText(true);
        parrafo.setMinSize(0, Region.USE_PREF_SIZE);
        return parrafo;
    }

    private static Label texto(String texto, String estilo) {
        Label etiqueta = new Label(texto);
        etiqueta.getStyleClass().add(estilo);
        etiqueta.setMinWidth(Region.USE_PREF_SIZE);
        return etiqueta;
    }
}
