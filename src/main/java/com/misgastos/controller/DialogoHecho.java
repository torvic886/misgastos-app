package com.misgastos.controller;

import com.misgastos.model.Categoria;
import com.misgastos.model.Subcategoria;
import com.misgastos.model.Tarea;
import com.misgastos.model.TareaFija;
import com.misgastos.service.CategoriaService;
import com.misgastos.service.TareaFijaService;
import com.misgastos.service.TareaFijaService.GastoPedido;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Function;
import javafx.application.Platform;
import javafx.event.ActionEvent;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Control;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.VBox;
import javafx.stage.Window;

/**
 * «Ya lo hice» de una tarea que es un pago (TAR-015): registrar también el gasto o solo marcarla hecha. El
 * valor se escribe cada vez; el del periodo anterior solo se propone como guía.
 */
final class DialogoHecho {

    private static final Locale CO = Locale.forLanguageTag("es-CO");

    /** gasto = null: «Solo marcar hecho». */
    record Respuesta(GastoPedido gasto) {
    }

    private DialogoHecho() {
    }

    /**
     * «Ya lo hice» de cualquier tarea: si viene de una tarea fija que es un pago, pregunta por el gasto; si no,
     * responde «solo marcar hecho» sin preguntar. Vacío si se canceló. Lo usan Tareas y Calendario.
     */
    static Optional<Respuesta> preguntar(Window dueno, List<String> hojasDeEstilo, Tarea t,
            TareaFijaService fijaService, CategoriaService categorias) {
        TareaFija fija = t.getTareaFijaId() == null ? null : fijaService.buscar(t.getTareaFijaId()).orElse(null);
        if (fija == null || !fija.esPago()) {
            return Optional.of(new Respuesta(null));
        }
        return pedir(dueno, hojasDeEstilo, t.getTitulo(), fija, fijaService.valorAnterior(fija.getId()),
                categorias.listarCategorias(), categorias::listarSubcategoriasPorCategoria);
    }

    /** Vacío si se canceló. */
    static Optional<Respuesta> pedir(Window dueno, List<String> hojasDeEstilo, String tituloTarea, TareaFija fija,
            Optional<BigDecimal> valorAnterior, List<Categoria> categorias,
            Function<Long, List<Subcategoria>> subcategoriasDe) {
        TextField valor = new TextField(valorAnterior.map(DialogoHecho::pesos).orElse(""));
        valor.setPromptText("Valor del recibo");
        valor.setPrefColumnCount(14);
        Label guia = new Label(valorAnterior.map(v -> "La vez anterior fue $ " + pesos(v) + ": cámbielo si el recibo "
                + "llegó por otro valor.").orElse("Escriba el valor de este pago."));
        guia.setStyle("-fx-text-fill: -text-subtle; -fx-font-size: 12px;");
        guia.setWrapText(true);
        guia.setMaxWidth(340);

        ComboBox<Categoria> categoria = new ComboBox<>();
        categoria.getItems().setAll(categorias);
        categoria.setConverter(DialogoTareaFija.convertidor(Categoria::getNombre));
        categoria.setMaxWidth(Double.MAX_VALUE);
        ComboBox<Subcategoria> subcategoria = new ComboBox<>();
        subcategoria.setConverter(DialogoTareaFija.convertidor(Subcategoria::getNombre));
        subcategoria.setMaxWidth(Double.MAX_VALUE);
        categoria.valueProperty().addListener((o, a, b) -> {
            subcategoria.getItems().setAll(b == null ? List.of() : subcategoriasDe.apply(b.getId()));
            subcategoria.setValue(subcategoria.getItems().isEmpty() ? null : subcategoria.getItems().get(0));
        });
        categorias.stream().filter(c -> c.getId().equals(fija.getCategoria().getId())).findFirst()
                .ifPresent(categoria::setValue);
        subcategoria.getItems().stream().filter(s -> s.getId().equals(fija.getSubcategoria().getId())).findFirst()
                .ifPresent(subcategoria::setValue);
        DatePicker fecha = new DatePicker(LocalDate.now());

        GridPane g = new GridPane();
        g.setHgap(10);
        g.setVgap(8);
        g.addRow(0, etiqueta("Valor $"), valor);
        g.add(guia, 1, 1);
        g.addRow(2, etiqueta("Categoría"), categoria);
        g.addRow(3, etiqueta("Subcategoría"), subcategoria);
        g.addRow(4, etiqueta("Fecha"), fecha);
        Label error = new Label();
        error.setStyle("-fx-text-fill: #B91C1C; -fx-font-size: 12px;");
        error.setWrapText(true);
        error.setMaxWidth(380);

        Dialog<ButtonType> d = new Dialog<>();
        d.setTitle("Ya lo hice");
        d.setHeaderText(tituloTarea + "\n¿Lo registro también como gasto?");
        ButtonType registrar = new ButtonType("Hecho y registrar gasto", ButtonBar.ButtonData.OK_DONE);
        ButtonType solo = new ButtonType("Solo marcar hecho", ButtonBar.ButtonData.OTHER);
        d.getDialogPane().getButtonTypes().addAll(registrar, solo, ButtonType.CANCEL);
        d.getDialogPane().setContent(new VBox(10, g, error));
        d.getDialogPane().getStylesheets().addAll(hojasDeEstilo);
        for (ButtonType b : d.getDialogPane().getButtonTypes()) {
            if (d.getDialogPane().lookupButton(b) instanceof Button boton) {
                boton.setMinWidth(Control.USE_PREF_SIZE);
            }
        }
        if (dueno != null) {
            d.initOwner(dueno);
        }
        GastoPedido[] pedido = new GastoPedido[1];
        Node botonRegistrar = d.getDialogPane().lookupButton(registrar);
        botonRegistrar.addEventFilter(ActionEvent.ACTION, e -> {
            BigDecimal v = leerPesos(valor.getText());
            String problema = v == null || v.signum() <= 0 ? "Escriba el valor del pago, por ejemplo 480.000."
                    : categoria.getValue() == null || subcategoria.getValue() == null
                            ? "Elija la categoría y la subcategoría."
                            : fecha.getValue() == null ? "Elija la fecha del pago." : null;
            if (problema != null) {
                error.setText(problema);
                e.consume();
                return;
            }
            pedido[0] = new GastoPedido(v, categoria.getValue().getId(), subcategoria.getValue().getId(),
                    fecha.getValue());
        });
        valor.textProperty().addListener((o, a, b) -> error.setText(""));
        Platform.runLater(() -> {
            valor.requestFocus();
            valor.selectAll();
        });
        Optional<ButtonType> r = d.showAndWait();
        if (r.isEmpty() || r.get() == ButtonType.CANCEL) {
            return Optional.empty();
        }
        return Optional.of(new Respuesta(r.get() == registrar ? pedido[0] : null));
    }

    /** «480.000», «$ 480000» o «480 000» → 480000. Sin dígitos → null. */
    static BigDecimal leerPesos(String texto) {
        String digitos = texto == null ? "" : texto.replaceAll("[^0-9]", "");
        return digitos.isEmpty() ? null : new BigDecimal(digitos);
    }

    static String pesos(BigDecimal v) {
        NumberFormat f = NumberFormat.getIntegerInstance(CO);
        return f.format(v.setScale(0, RoundingMode.HALF_UP));
    }

    private static Label etiqueta(String texto) {
        Label l = new Label(texto);
        l.getStyleClass().add("form-label");
        l.setMinWidth(Label.USE_PREF_SIZE);
        return l;
    }
}
