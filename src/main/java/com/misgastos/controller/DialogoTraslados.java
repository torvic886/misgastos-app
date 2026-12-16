package com.misgastos.controller;

import com.misgastos.service.PlanoService.TrasladoPedido;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import javafx.event.ActionEvent;
import javafx.scene.Node;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.VBox;

/**
 * Ventana que pide fecha, motivo y lectura (opcional) de cada máquina que cambió de zona al guardar el
 * plano (fase 3b, DEC-054). Sin lectura, si ese día ya hay una se liga; si no, el tramo queda sin
 * ubicación asignada.
 */
final class DialogoTraslados {

    private DialogoTraslados() {
    }

    /** Los traslados escritos, o null si se cancela. */
    static List<TrasladoPedido> pedir(Node dueno, List<BiPlanoController.EMaq> movidas,
            Function<String, String> nombreZona) {
        Dialog<ButtonType> d = new Dialog<>();
        d.setTitle("Traslado de máquinas");
        d.setHeaderText(movidas.size() == 1 ? "Una máquina cambió de zona" : movidas.size() + " máquinas cambiaron de zona");
        if (dueno.getScene() != null) {
            d.initOwner(dueno.getScene().getWindow());
            d.getDialogPane().getStylesheets().addAll(dueno.getScene().getStylesheets());
        }
        ButtonType guardar = new ButtonType("Registrar traslados", ButtonBar.ButtonData.OK_DONE);
        d.getDialogPane().getButtonTypes().addAll(guardar, ButtonType.CANCEL);

        GridPane g = new GridPane();
        g.setHgap(8);
        g.setVgap(8);
        String[] titulos = { "Máquina", "Fecha", "Motivo", "IN", "OUT", "PREM" };
        for (int i = 0; i < titulos.length; i++) {
            Label t = new Label(titulos[i]);
            t.setStyle("-fx-font-weight: bold;");
            g.add(t, i, 0);
        }
        List<DatePicker> fechas = new ArrayList<>();
        List<TextField> motivos = new ArrayList<>();
        List<TextField[]> lecturas = new ArrayList<>();
        int fila = 1;
        for (BiPlanoController.EMaq m : movidas) {
            Label maquina = new Label(m.codigo + ": " + nombreZona.apply(m.zonaGuardada) + " → "
                    + nombreZona.apply(zonaActual(m)));
            DatePicker fecha = new DatePicker(LocalDate.now());
            fecha.setPrefWidth(130);
            TextField motivo = new TextField();
            motivo.setPromptText("Por qué se movió");
            motivo.setPrefColumnCount(18);
            TextField[] cont = { numero(), numero(), numero() };
            g.addRow(fila++, maquina, fecha, motivo, cont[0], cont[1], cont[2]);
            fechas.add(fecha);
            motivos.add(motivo);
            lecturas.add(cont);
        }
        Label ayuda = new Label("La lectura es opcional. Si la toma ahora, escriba IN, OUT y PREM: se guarda como "
                + "lectura intermedia y la utilidad se reparte exacta entre el lugar viejo y el nuevo. Si la deja "
                + "vacía y ese día ya hay una lectura, se usa esa; si no, ese tramo queda «sin ubicación asignada».");
        ayuda.setWrapText(true);
        ayuda.setMaxWidth(760);
        ayuda.setStyle("-fx-text-fill: #64748B; -fx-font-size: 11.5px;");
        Label error = new Label();
        error.setStyle("-fx-text-fill: #B45309;");
        error.setWrapText(true);
        d.getDialogPane().setContent(new VBox(10, g, ayuda, error));

        List<TrasladoPedido> resultado = new ArrayList<>();
        d.getDialogPane().lookupButton(guardar).addEventFilter(ActionEvent.ACTION, ev -> {
            resultado.clear();
            for (int i = 0; i < movidas.size(); i++) {
                BiPlanoController.EMaq m = movidas.get(i);
                LocalDate f = fechas.get(i).getValue();
                String motivo = motivos.get(i).getText().trim();
                if (f == null || f.isAfter(LocalDate.now()) || (m.desde != null && f.isBefore(m.desde))) {
                    error.setText("Máquina " + m.codigo + ": la fecha debe estar entre el día en que se ubicó y hoy.");
                    ev.consume();
                    return;
                }
                if (motivo.isEmpty() || motivo.length() > 200) {
                    error.setText("Máquina " + m.codigo + ": escriba el motivo (hasta 200 letras).");
                    ev.consume();
                    return;
                }
                Long[] valores = new Long[3];
                int llenos = 0;
                for (int k = 0; k < 3; k++) {
                    String t = lecturas.get(i)[k].getText().trim().replace(".", "").replace(",", "");
                    if (!t.isEmpty()) {
                        try {
                            valores[k] = Long.parseLong(t);
                            llenos++;
                        } catch (NumberFormatException ex) {
                            error.setText("Máquina " + m.codigo + ": IN, OUT y PREM van en números enteros.");
                            ev.consume();
                            return;
                        }
                    }
                }
                if (llenos != 0 && llenos != 3) {
                    error.setText("Máquina " + m.codigo + ": escriba IN, OUT y PREM, o deje los tres vacíos.");
                    ev.consume();
                    return;
                }
                resultado.add(new TrasladoPedido(m.id, f, motivo, valores[0], valores[1], valores[2]));
            }
        });
        Optional<ButtonType> r = d.showAndWait();
        return r.isPresent() && r.get() == guardar ? resultado : null;
    }

    private static TextField numero() {
        TextField t = new TextField();
        t.setPrefColumnCount(7);
        t.setPromptText("—");
        return t;
    }

    /** Zona actual, guardada en el campo de trabajo por el controlador antes de abrir la ventana. */
    private static String zonaActual(BiPlanoController.EMaq m) {
        return m.zonaNueva == null ? "" : m.zonaNueva;
    }
}
