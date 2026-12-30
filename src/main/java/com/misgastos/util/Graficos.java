package com.misgastos.util;

import com.misgastos.service.EstadisticasService;
import com.misgastos.service.EstadisticasService.FilaMapa;
import com.misgastos.service.EstadisticasService.Indicador;
import com.misgastos.service.EstadisticasService.Parte;
import com.misgastos.service.EstadisticasService.Puesto;
import com.misgastos.service.EstadisticasService.Punto;
import com.misgastos.service.EstadisticasService.Recargos;
import java.util.List;
import java.util.Locale;
import java.util.function.DoubleFunction;
import javafx.geometry.HPos;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.chart.CategoryAxis;
import javafx.scene.chart.LineChart;
import javafx.scene.chart.NumberAxis;
import javafx.scene.chart.PieChart;
import javafx.scene.chart.XYChart;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.util.StringConverter;

/**
 * Piezas de las pestañas «Estadísticas» (DEC-045): indicadores, tarjetas, rankings ordenados, barras
 * apiladas, línea de tendencia, dona y barra de días por persona, con el estilo del programa. Solo dibujan.
 */
public final class Graficos {

    private static final Locale ES = new Locale("es", "CO");
    public static final String INDIGO = "#4F46E5";
    public static final String VERDE = "#10B981";
    public static final String ROSA = "#EC4899";
    public static final String NARANJA = "#F97316";
    /** RN, HED, HEN, HDF y HFN. */
    public static final String[] COLORES_RECARGOS = { "#6366F1", "#10B981", "#0EA5E9", "#F59E0B", "#EC4899" };
    public static final String[] NOMBRES_RECARGOS = { "Recargo nocturno", "Extra diurna", "Extra nocturna",
            "Dominical diurna", "Dominical nocturna" };
    public static final String[] COLORES_DONA = { "#4F46E5", "#A5B4FC", "#F59E0B", "#10B981" };

    private static final String TARJETA = "-fx-background-color: white; -fx-border-color: #E5E7EB; "
            + "-fx-border-radius: 12; -fx-background-radius: 12; -fx-padding: 12 14;";

    private Graficos() {
    }

    // ==================== BLOQUES ====================

    /** Tarjeta de indicador: etiqueta, valor grande y variación coloreada. */
    public static Node indicador(Indicador i) {
        Label l = new Label(i.etiqueta());
        l.setStyle("-fx-font-size: 12px; -fx-text-fill: #64748B;");
        Label v = new Label(i.valor());
        v.setStyle("-fx-font-size: 21px; -fx-font-weight: bold; -fx-text-fill: #1A2236;");
        Label d = new Label(i.detalle());
        d.setWrapText(true);
        String color = i.tono() == EstadisticasService.Tono.SUBE ? "#B91C1C"
                : i.tono() == EstadisticasService.Tono.BAJA ? "#15803D" : "#64748B";
        d.setStyle("-fx-font-size: 11.5px; -fx-text-fill: " + color + ";");
        VBox caja = new VBox(2, l, v, d);
        caja.setStyle("-fx-background-color: white; -fx-border-color: #E5E7EB #E5E7EB #E5E7EB #4F46E5; "
                + "-fx-border-width: 1 1 1 4; -fx-border-radius: 10; -fx-background-radius: 10; -fx-padding: 10 14;");
        caja.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(caja, Priority.ALWAYS);
        return caja;
    }

    /** Fila de indicadores del mismo ancho. */
    public static Node filaIndicadores(List<Indicador> indicadores) {
        HBox fila = new HBox(10);
        indicadores.forEach(i -> fila.getChildren().add(indicador(i)));
        fila.getChildren().forEach(n -> ((Region) n).setPrefWidth(10));
        return fila;
    }

    /** Tarjeta blanca con título, subtítulo y contenido. */
    public static VBox tarjeta(String titulo, String subtitulo, Node... contenido) {
        Label t = new Label(titulo);
        t.setStyle("-fx-font-size: 14px; -fx-font-weight: bold; -fx-text-fill: #1A2236;");
        Label s = new Label(subtitulo);
        s.setStyle("-fx-font-size: 12px; -fx-text-fill: #64748B;");
        VBox caja = new VBox(6, t, s);
        caja.getChildren().addAll(contenido);
        caja.setStyle(TARJETA);
        caja.setMaxWidth(Double.MAX_VALUE);
        return caja;
    }

    /** Frase de conclusión con el 💡. */
    public static Node conclusion(String texto) {
        Label l = new Label("💡  " + texto);
        l.setWrapText(true);
        l.setMaxWidth(Double.MAX_VALUE);
        l.setStyle("-fx-background-color: #EEF2FF; -fx-text-fill: #3730A3; -fx-font-size: 13px; "
                + "-fx-background-radius: 9; -fx-padding: 9 12;");
        return l;
    }

    /** Grilla de columnas del mismo ancho. */
    public static GridPane columnas(int n, Node... nodos) {
        GridPane g = new GridPane();
        g.setHgap(10);
        g.setVgap(10);
        for (int i = 0; i < n; i++) {
            ColumnConstraints c = new ColumnConstraints();
            c.setPercentWidth(100.0 / n);
            c.setHgrow(Priority.ALWAYS);
            g.getColumnConstraints().add(c);
        }
        for (int i = 0; i < nodos.length; i++) {
            g.add(nodos[i], i % n, i / n);
        }
        return g;
    }

    public static Node leyenda(String[] colores, String[] nombres) {
        FlowPane f = new FlowPane(12, 4);
        for (int i = 0; i < nombres.length; i++) {
            Region cuadro = new Region();
            cuadro.setMinSize(10, 10);
            cuadro.setMaxSize(10, 10);
            cuadro.setStyle("-fx-background-color: " + colores[i] + "; -fx-background-radius: 2;");
            Label l = new Label(nombres[i]);
            l.setStyle("-fx-font-size: 11.5px; -fx-text-fill: #64748B;");
            HBox item = new HBox(4, cuadro, l);
            item.setAlignment(Pos.CENTER_LEFT);
            f.getChildren().add(item);
        }
        return f;
    }

    public static Node vacio(String texto) {
        Label l = new Label(texto);
        l.setStyle("-fx-text-fill: #94A3B8; -fx-font-size: 12px; -fx-padding: 10 0;");
        return l;
    }

    // ==================== BARRAS ====================

    /** Ranking de mayor a menor: puesto, nombre (🏆 al primero), barra proporcional y valor. */
    public static Node ranking(List<Puesto> puestos, String color) {
        if (puestos.isEmpty()) {
            return vacio("Sin datos en este periodo");
        }
        double max = puestos.stream().mapToDouble(Puesto::valor).max().orElse(1);
        GridPane g = grillaBarras();
        for (int i = 0; i < puestos.size(); i++) {
            Puesto p = puestos.get(i);
            Label pos = new Label(String.valueOf(i + 1));
            pos.setStyle("-fx-text-fill: #94A3B8; -fx-font-size: 11px;");
            Label nombre = new Label(p.nombre() + (i == 0 && puestos.size() > 1 ? "  🏆" : ""));
            nombre.setStyle("-fx-font-size: 12.5px;");
            HBox pista = pista();
            pista.getChildren().add(segmento(pista, p.valor() / max, color, i == 0 ? 1 : 0.6, p.nombre() + ": " + p.texto()));
            Label valor = new Label(p.texto());
            valor.setStyle("-fx-font-size: 12px; -fx-text-fill: #475569;");
            g.addRow(i, pos, nombre, pista, valor);
        }
        return g;
    }

    /** Barras apiladas de RN, HED, HEN, HDF y HFN por persona. */
    public static Node recargos(List<Recargos> filas) {
        if (filas.isEmpty()) {
            return vacio("Sin recargos en este periodo");
        }
        double max = filas.stream().mapToInt(Recargos::total).max().orElse(1);
        GridPane g = grillaBarras();
        for (int i = 0; i < filas.size(); i++) {
            Recargos r = filas.get(i);
            Label nombre = new Label(r.nombre());
            nombre.setStyle("-fx-font-size: 12.5px;");
            HBox pista = pista();
            for (int k = 0; k < r.minutos().length; k++) {
                if (r.minutos()[k] > 0) {
                    pista.getChildren().add(segmento(pista, r.minutos()[k] / max, COLORES_RECARGOS[k], 1,
                            NOMBRES_RECARGOS[k] + ": " + horas(r.minutos()[k]) + " h"));
                }
            }
            Label valor = new Label(horas(r.total()) + " h");
            valor.setStyle("-fx-font-size: 12px; -fx-text-fill: #475569;");
            g.addRow(i, new Label(""), nombre, pista, valor);
        }
        return g;
    }

    private static GridPane grillaBarras() {
        GridPane g = new GridPane();
        g.setHgap(8);
        g.setVgap(7);
        ColumnConstraints pos = new ColumnConstraints(16);
        ColumnConstraints nombre = new ColumnConstraints(90);
        ColumnConstraints barra = new ColumnConstraints();
        barra.setHgrow(Priority.ALWAYS);
        ColumnConstraints valor = new ColumnConstraints(96);
        valor.setHalignment(HPos.RIGHT);
        g.getColumnConstraints().addAll(pos, nombre, barra, valor);
        return g;
    }

    private static HBox pista() {
        HBox pista = new HBox();
        pista.setMinHeight(14);
        pista.setPrefHeight(14);
        pista.setMaxWidth(Double.MAX_VALUE);
        pista.setStyle("-fx-background-color: #F1F5F9; -fx-background-radius: 4;");
        return pista;
    }

    private static Region segmento(HBox pista, double fraccion, String color, double opacidad, String ayuda) {
        Region r = new Region();
        r.setMinWidth(0);
        r.prefWidthProperty().bind(pista.widthProperty().multiply(Math.max(0, Math.min(1, fraccion))));
        r.setStyle("-fx-background-color: " + color + "; -fx-background-radius: 4;");
        r.setOpacity(opacidad);
        Tooltip.install(r, new Tooltip(ayuda));
        return r;
    }

    // ==================== LÍNEA Y DONA ====================

    /** Línea de tendencia en millones de pesos, con un punto por quincena. */
    public static Node tendencia(List<Punto> puntos) {
        if (puntos.size() < 2) {
            return vacio("Hacen falta al menos dos quincenas con recibos para ver la tendencia");
        }
        return linea(puntos, n -> "$" + String.format(ES, "%.1f", n / 1_000_000) + " M");
    }

    /** Igual que {@link #tendencia} pero con el eje en pesos completos, para valores por día. */
    public static Node tendenciaPesos(List<Punto> puntos) {
        if (puntos.size() < 2) {
            return vacio("Hacen falta al menos dos quincenas con lecturas");
        }
        return linea(puntos, n -> EstadisticasService.pesos(Math.round(n)));
    }

    private static Node linea(List<Punto> puntos, DoubleFunction<String> eje) {
        CategoryAxis x = new CategoryAxis();
        NumberAxis y = new NumberAxis();
        y.setForceZeroInRange(false);
        y.setTickLabelFormatter(new StringConverter<>() {
            @Override
            public String toString(Number n) {
                return eje.apply(n.doubleValue());
            }

            @Override
            public Number fromString(String s) {
                return 0;
            }
        });
        LineChart<String, Number> chart = new LineChart<>(x, y);
        chart.setLegendVisible(false);
        chart.setAnimated(false);
        chart.setCreateSymbols(true);
        chart.setHorizontalGridLinesVisible(true);
        chart.setVerticalGridLinesVisible(false);
        chart.setPrefHeight(200);
        chart.setMinHeight(180);
        XYChart.Series<String, Number> serie = new XYChart.Series<>();
        for (Punto p : puntos) {
            XYChart.Data<String, Number> d = new XYChart.Data<>(p.etiqueta(), p.valor());
            serie.getData().add(d);
        }
        chart.getData().add(serie);
        serie.getNode().setStyle("-fx-stroke: " + INDIGO + "; -fx-stroke-width: 3px;");
        for (XYChart.Data<String, Number> d : serie.getData()) {
            if (d.getNode() != null) {
                d.getNode().setStyle("-fx-background-color: " + INDIGO + ", white; -fx-background-radius: 6; "
                        + "-fx-padding: 4;");
                Tooltip.install(d.getNode(), new Tooltip(d.getXValue() + ": "
                        + EstadisticasService.pesos(d.getYValue().longValue())));
            }
        }
        return chart;
    }

    /** Dona con el total en el centro y la leyenda con porcentajes a la derecha. */
    public static Node dona(List<Parte> partes, String centro) {
        long total = partes.stream().mapToLong(Parte::valor).sum();
        if (total <= 0) {
            return vacio("Sin recibos en este periodo");
        }
        PieChart pie = new PieChart();
        pie.setLegendVisible(false);
        pie.setLabelsVisible(false);
        pie.setAnimated(false);
        pie.setStartAngle(90);
        pie.setPrefSize(170, 170);
        pie.setMinSize(170, 170);
        pie.setMaxSize(170, 170);
        VBox leyenda = new VBox(6);
        for (int i = 0; i < partes.size(); i++) {
            Parte p = partes.get(i);
            if (p.valor() <= 0) {
                continue;
            }
            String color = COLORES_DONA[i % COLORES_DONA.length];
            PieChart.Data d = new PieChart.Data(p.etiqueta(), p.valor());
            pie.getData().add(d);
            d.getNode().setStyle("-fx-pie-color: " + color + ";");
            long pct = Math.round(p.valor() * 100.0 / total);
            Tooltip.install(d.getNode(), new Tooltip(p.etiqueta() + ": " + EstadisticasService.pesos(p.valor())
                    + " (" + pct + " %)"));
            Region cuadro = new Region();
            cuadro.setMinSize(11, 11);
            cuadro.setMaxSize(11, 11);
            cuadro.setStyle("-fx-background-color: " + color + "; -fx-background-radius: 2;");
            Label l = new Label(p.etiqueta() + "  " + pct + " %");
            l.setStyle("-fx-font-size: 12.5px;");
            HBox item = new HBox(6, cuadro, l);
            item.setAlignment(Pos.CENTER_LEFT);
            leyenda.getChildren().add(item);
        }
        Circle hueco = new Circle(44, Color.WHITE);
        Label c1 = new Label("Devengado");
        c1.setStyle("-fx-font-size: 11px; -fx-text-fill: #64748B;");
        Label c2 = new Label(centro);
        c2.setStyle("-fx-font-size: 13px; -fx-font-weight: bold; -fx-text-fill: #1A2236;");
        VBox textoCentro = new VBox(0, c1, c2);
        textoCentro.setAlignment(Pos.CENTER);
        textoCentro.setMouseTransparent(true);
        hueco.setMouseTransparent(true);
        StackPane dona = new StackPane(pie, hueco, textoCentro);
        dona.setMinSize(170, 170);
        dona.setMaxSize(170, 170);
        HBox fila = new HBox(16, dona, leyenda);
        fila.setAlignment(Pos.CENTER_LEFT);
        return fila;
    }

    // ==================== BARRA DE DÍAS ====================

    /** Códigos de la barra de días, en el orden en que se dibujan. */
    private static final String[][] TIPOS_DIA = {
            { "1", "#3B82F6", "T1", "Turno 1" },
            { "2", "#10B981", "T2", "Turno 2 (noche)" },
            { "\u00BD", "#F97316", "medio", "Medio turno" },
            { EstadisticasService.DOBLE, "#7C3AED", "doble", "Doble turno ×2" },
            { EstadisticasService.DESCANSO, "#CBD5E1", "desc.", "Descanso" },
            { EstadisticasService.NOVEDAD, "#EF4444", "novedad", "Incapacidad, permiso o falta" } };

    /** Una barra por persona con los días del periodo partidos por tipo y el detalle al lado. */
    public static Node repartoDias(List<FilaMapa> filas) {
        if (filas.isEmpty()) {
            return vacio("No hay turnos guardados en este periodo");
        }
        int dias = filas.get(0).codigos().size();
        GridPane g = new GridPane();
        g.setHgap(10);
        g.setVgap(8);
        ColumnConstraints nombre = new ColumnConstraints(90);
        ColumnConstraints barra = new ColumnConstraints();
        barra.setHgrow(Priority.ALWAYS);
        ColumnConstraints detalle = new ColumnConstraints(250);
        g.getColumnConstraints().addAll(nombre, barra, detalle);
        for (int r = 0; r < filas.size(); r++) {
            FilaMapa f = filas.get(r);
            Label n = new Label(f.nombre());
            n.setStyle("-fx-font-size: 12.5px; -fx-font-weight: bold;");
            HBox pista = pista();
            pista.setMinHeight(16);
            pista.setPrefHeight(16);
            StringBuilder texto = new StringBuilder();
            for (String[] tipo : TIPOS_DIA) {
                long veces = f.codigos().stream().filter(c -> esTipo(c, tipo[0])).count();
                if (veces == 0) {
                    continue;
                }
                pista.getChildren().add(segmento(pista, veces / (double) dias, tipo[1], 1,
                        tipo[3] + ": " + veces + (veces == 1 ? " día" : " días")));
                texto.append(texto.length() == 0 ? "" : " · ").append(veces).append(' ')
                        .append(veces > 1 && "novedad".equals(tipo[2]) ? "novedades" : tipo[2]);
            }
            Label d = new Label(texto.toString());
            d.setStyle("-fx-font-size: 12px; -fx-text-fill: #475569;");
            g.addRow(r, n, pista, d);
        }
        String[] colores = new String[TIPOS_DIA.length];
        String[] nombres = new String[TIPOS_DIA.length];
        for (int i = 0; i < TIPOS_DIA.length; i++) {
            colores[i] = TIPOS_DIA[i][1];
            nombres[i] = TIPOS_DIA[i][3];
        }
        return new VBox(8, g, leyenda(colores, nombres));
    }

    /** Las etiquetas de turno que no son 1, 2 ni ½ cuentan como turno 1 si es completo; aquí van con su código. */
    private static boolean esTipo(String codigo, String tipo) {
        if (codigo.equals(tipo)) {
            return true;
        }
        // Otros turnos completos (etiquetas distintas) se suman al turno 1
        return "1".equals(tipo) && !codigo.isEmpty() && !codigo.equals("2") && !codigo.equals("\u00BD")
                && !codigo.equals(EstadisticasService.DOBLE) && !codigo.equals(EstadisticasService.DESCANSO)
                && !codigo.equals(EstadisticasService.NOVEDAD);
    }

    private static String horas(int minutos) {
        double h = minutos / 60.0;
        return h == Math.rint(h) ? String.valueOf((long) h) : String.format(ES, "%.1f", h);
    }
}
