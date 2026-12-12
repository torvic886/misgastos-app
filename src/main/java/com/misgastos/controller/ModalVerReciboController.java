package com.misgastos.controller;

import com.misgastos.service.CalculadoraRecibo.Entrada;
import com.misgastos.service.CalculadoraRecibo.Resultado;
import com.misgastos.service.ReciboService.Recibo;
import com.misgastos.service.diseno.ReciboPdf;
import com.misgastos.service.diseno.ReciboPdf.Linea;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.List;
import java.util.Locale;
import javafx.fxml.FXML;
import javafx.geometry.HPos;
import javafx.scene.control.Label;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * «Ver recibo» (DEC-044): el recibo de una persona en pantalla, con los mismos conceptos que el PDF
 * ({@link ReciboPdf#devengados} y {@link ReciboPdf#deducciones}) y el porcentaje de cada recargo. Solo
 * lectura: no crea comprobantes.
 */
@Slf4j
@Component
public class ModalVerReciboController {

    private static final Locale ES = new Locale("es", "CO");

    @FXML private Label lblTitulo;
    @FXML private Label lblSubtitulo;
    @FXML private HBox boxIndicadores;
    @FXML private GridPane gridDevengado;
    @FXML private GridPane gridDeducciones;
    @FXML private Label lblNeto;

    private final DecimalFormat formatoPesos = new DecimalFormat("#,##0", DecimalFormatSymbols.getInstance(ES));
    private Runnable alExportar;

    /** Muestra el recibo; {@code alExportar} se ejecuta después de cerrar la ventana con «Exportar PDF». */
    public void mostrar(Recibo r, String periodo, Runnable alExportar) {
        this.alExportar = alExportar;
        Entrada en = r.entrada();
        Resultado res = r.resultado();
        lblTitulo.setText("Recibo de " + r.empleado().getNombre());
        lblSubtitulo.setText(periodo);
        boxIndicadores.getChildren().setAll(
                indicador("Días liquidados", String.valueOf(r.diasLiquidados())),
                indicador("Salario mensual", pesos(en.salarioMensual())),
                indicador("Valor hora", pesos(Math.round((double) en.salarioMensual() / en.divisorHora()))));

        List<Linea> devengados = ReciboPdf.devengados(r);
        prepararTabla(gridDevengado, true);
        int fila = 1;
        long extras = 0;
        for (Linea l : devengados) {
            String pct = porcentaje(l.concepto(), en);
            agregar(gridDevengado, fila++, l.concepto(), l.cantidad(), pct, pesos(l.valor()), false, false);
            if (!pct.isEmpty()) {
                extras += l.valor();
            }
        }
        agregar(gridDevengado, fila++, "Extras y recargos", "", "", pesos(extras), true, false);
        agregar(gridDevengado, fila, "Total devengado", "", "", pesos(res.totalDevengado()), true, false);

        prepararTabla(gridDeducciones, false);
        fila = 1;
        for (Linea l : ReciboPdf.deducciones(r)) {
            agregar(gridDeducciones, fila++, l.concepto(), l.cantidad(), "", "− " + pesos(l.valor()), false, true);
        }
        agregar(gridDeducciones, fila, "Total deducciones", "", "", "− " + pesos(res.totalDeducciones()), true, true);

        lblNeto.setText(pesos(res.neto()));
        log.debug("Recibo mostrado en pantalla");
    }

    /**
     * Porcentaje con que se paga cada hora, como lo calcula {@code CalculadoraRecibo}: HED y HEN, el valor
     * total de la hora; RN, solo el recargo; dominicales, la hora completa más los recargos. Vacío si no es
     * un recargo.
     */
    static String porcentaje(String concepto, Entrada en) {
        return switch (concepto) {
            case "Horas extras diurnas" -> en.pctHED() + " %";
            case "Horas extras nocturnas" -> en.pctHEN() + " %";
            case "Recargo nocturno" -> en.pctRecargoNocturno() + " %";
            case "Dominical o festivo diurno" -> (100 + en.pctRecargoDominical()) + " %";
            case "Dominical o festivo nocturno" -> (100 + en.pctRecargoDominical() + en.pctRecargoNocturno()) + " %";
            default -> "";
        };
    }

    private void prepararTabla(GridPane grid, boolean conPorcentaje) {
        grid.getChildren().clear();
        grid.getColumnConstraints().clear();
        ColumnConstraints concepto = new ColumnConstraints();
        concepto.setHgrow(Priority.ALWAYS);
        grid.getColumnConstraints().add(concepto);
        for (int i = 0; i < 3; i++) {
            ColumnConstraints c = new ColumnConstraints();
            c.setHalignment(HPos.RIGHT);
            c.setMinWidth(i == 2 ? 120 : 90);
            grid.getColumnConstraints().add(c);
        }
        String[] titulos = { "Concepto", "Cantidad", conPorcentaje ? "%" : "", "Valor" };
        for (int i = 0; i < titulos.length; i++) {
            Label t = new Label(titulos[i]);
            t.setStyle("-fx-text-fill: #64748B; -fx-font-size: 12px; -fx-padding: 0 0 4 0;");
            grid.add(t, i, 0);
        }
    }

    private void agregar(GridPane grid, int fila, String concepto, String cantidad, String pct, String valor,
            boolean fuerte, boolean deduccion) {
        String base = "-fx-font-size: 13px; -fx-padding: 5 0; -fx-border-color: transparent transparent #E5E7EB "
                + "transparent;" + (fuerte ? " -fx-font-weight: bold; -fx-background-color: #F1F5F9;" : "");
        String[] textos = { concepto, cantidad, pct, valor };
        for (int i = 0; i < textos.length; i++) {
            Label l = new Label(textos[i]);
            l.setMaxWidth(Double.MAX_VALUE);
            String color = i == 3 && deduccion ? " -fx-text-fill: #B91C1C;" : i == 1 || i == 2 ? " -fx-text-fill: #475569;" : "";
            l.setStyle(base + color + (i == 0 ? " -fx-padding: 5 6;" : " -fx-padding: 5 6 5 0;"));
            l.setAlignment(i == 0 ? javafx.geometry.Pos.CENTER_LEFT : javafx.geometry.Pos.CENTER_RIGHT);
            grid.add(l, i, fila);
        }
    }

    private VBox indicador(String etiqueta, String valor) {
        Label e = new Label(etiqueta);
        e.setStyle("-fx-font-size: 11px; -fx-text-fill: #64748B;");
        Label v = new Label(valor);
        v.setStyle("-fx-font-size: 15px; -fx-font-weight: bold; -fx-text-fill: #1A2236;");
        VBox caja = new VBox(1, e, v);
        caja.setStyle("-fx-background-color: #F8FAFC; -fx-border-width: 1 1 1 3; "
                + "-fx-border-color: #CBD5E1 #CBD5E1 #CBD5E1 #4F46E5; -fx-background-radius: 6; "
                + "-fx-border-radius: 6; -fx-padding: 6 12;");
        return caja;
    }

    private String pesos(long valor) {
        return "$ " + formatoPesos.format(valor);
    }

    @FXML
    private void handleExportar() {
        Runnable accion = alExportar;
        ventana().close();
        if (accion != null) {
            accion.run();
        }
    }

    @FXML
    private void handleCerrar() {
        ventana().close();
    }

    private Stage ventana() {
        return (Stage) lblNeto.getScene().getWindow();
    }
}
