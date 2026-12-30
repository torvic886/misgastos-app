package com.misgastos.controller;

import com.misgastos.model.Categoria;
import com.misgastos.model.Subcategoria;
import com.misgastos.model.Tarea.Prioridad;
import com.misgastos.model.TareaFija;
import com.misgastos.model.TareaFija.Frecuencia;
import com.misgastos.model.Usuario;
import com.misgastos.service.TareaFijaService;
import com.misgastos.service.TareaFijaService.Datos;
import com.misgastos.service.TareaService;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.Month;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import javafx.application.Platform;
import javafx.event.ActionEvent;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.Window;
import javafx.util.StringConverter;

/**
 * Ficha de una tarea fija (DEC-068, TAR-011): cada cuánto se repite, el día, el responsable y, si es un pago,
 * la categoría del gasto. Muestra cuándo vence la próxima vez mientras se llena.
 */
final class DialogoTareaFija {

    private static final Locale CO = Locale.forLanguageTag("es-CO");

    private DialogoTareaFija() {
    }

    /**
     * null en existente = nueva. subcategoriasDe da las subcategorías de una categoría. Devuelve los datos
     * escritos, o vacío si se canceló.
     */
    static Optional<Datos> pedir(Window dueno, List<String> hojasDeEstilo, List<Usuario> responsables,
            Long usuarioActual, List<Categoria> categorias, Function<Long, List<Subcategoria>> subcategoriasDe,
            TareaFija existente) {
        TextField nombre = new TextField(existente == null ? "" : existente.getNombre());
        nombre.setPromptText("Pagar arriendo");
        nombre.setPrefColumnCount(30);
        TextArea detalle = new TextArea(existente == null || existente.getDetalle() == null ? "" : existente.getDetalle());
        detalle.setPromptText("Opcional");
        detalle.setPrefRowCount(2);
        detalle.setWrapText(true);

        ComboBox<Frecuencia> frecuencia = new ComboBox<>();
        frecuencia.getItems().setAll(Frecuencia.values());
        frecuencia.setValue(existente == null ? Frecuencia.MES : existente.getFrecuencia());

        ComboBox<Integer> dia = new ComboBox<>();
        dia.setVisibleRowCount(10);
        ComboBox<Integer> mes = new ComboBox<>();
        for (int m = 1; m <= 12; m++) {
            mes.getItems().add(m);
        }
        mes.setConverter(convertidor(m -> Month.of(m).getDisplayName(TextStyle.FULL, CO)));
        mes.setValue(existente == null || existente.getMes() == null ? 1 : existente.getMes());
        Label etiquetaMes = new Label("de");
        HBox cuando = new HBox(8, dia, etiquetaMes, mes);
        cuando.setAlignment(Pos.CENTER_LEFT);

        ComboBox<Usuario> responsable = new ComboBox<>();
        responsable.getItems().setAll(responsables);
        responsable.setConverter(convertidor(Usuario::getUsername));
        Long elegido = existente == null ? usuarioActual : existente.getResponsable().getId();
        responsables.stream().filter(u -> Objects.equals(u.getId(), elegido)).findFirst().ifPresent(responsable::setValue);
        responsable.setMaxWidth(Double.MAX_VALUE);

        ComboBox<Prioridad> prioridad = new ComboBox<>();
        prioridad.getItems().setAll(Prioridad.values());
        prioridad.setValue(existente == null ? Prioridad.NORMAL : existente.getPrioridad());

        ComboBox<Integer> aviso = new ComboBox<>();
        aviso.getItems().setAll(TareaService.DIAS_AVISO);
        aviso.setConverter(convertidor(d -> d == 0 ? "El mismo día" : d == 1 ? "1 día antes" : d + " días antes"));
        aviso.setValue(existente == null ? 3 : existente.getAvisoDias());

        CheckBox esPago = new CheckBox("Es un pago: al hacerla, ofrecer registrar el gasto");
        ComboBox<Categoria> categoria = new ComboBox<>();
        categoria.getItems().setAll(categorias);
        categoria.setConverter(convertidor(Categoria::getNombre));
        categoria.setMaxWidth(Double.MAX_VALUE);
        ComboBox<Subcategoria> subcategoria = new ComboBox<>();
        subcategoria.setConverter(convertidor(Subcategoria::getNombre));
        subcategoria.setMaxWidth(Double.MAX_VALUE);
        categoria.valueProperty().addListener((o, a, b) -> {
            subcategoria.getItems().setAll(b == null ? List.of() : subcategoriasDe.apply(b.getId()));
            subcategoria.setValue(subcategoria.getItems().isEmpty() ? null : subcategoria.getItems().get(0));
        });
        if (existente != null && existente.esPago()) {
            esPago.setSelected(true);
            categorias.stream().filter(c -> c.getId().equals(existente.getCategoria().getId())).findFirst()
                    .ifPresent(categoria::setValue);
            subcategoria.getItems().stream().filter(s -> s.getId().equals(existente.getSubcategoria().getId()))
                    .findFirst().ifPresent(subcategoria::setValue);
        } else {
            // Sugerencia: la categoría de servicios públicos, si existe
            categorias.stream().filter(c -> c.getNombre() != null && c.getNombre().toLowerCase(CO).contains("servicio"))
                    .findFirst().ifPresent(categoria::setValue);
        }
        categoria.disableProperty().bind(esPago.selectedProperty().not());
        subcategoria.disableProperty().bind(esPago.selectedProperty().not());

        Label proxima = new Label();
        proxima.setStyle("-fx-text-fill: -text-subtle; -fx-font-size: 12px;");
        proxima.setWrapText(true);
        proxima.setMaxWidth(380);
        Runnable mostrar = () -> {
            Frecuencia f = frecuencia.getValue();
            Integer d = dia.getValue();
            if (f == null || d == null) {
                proxima.setText("");
                return;
            }
            LocalDate hoy = LocalDate.now();
            TareaFijaService.Periodo p = TareaFijaService.periodo(f, hoy);
            LocalDate limite = TareaFijaService.fechaLimite(f, d, mes.getValue(), p);
            if (limite.isBefore(hoy)) {
                p = TareaFijaService.periodo(f, p.hasta().plusDays(1));
                limite = TareaFijaService.fechaLimite(f, d, mes.getValue(), p);
            }
            proxima.setText(TareaFijaService.cuando(f, d, mes.getValue()) + ". La próxima vence el "
                    + DialogoTarea.diaYFecha(limite) + (existente == null ? "" : " (los cambios valen desde el periodo "
                            + "que aún no se ha creado)"));
        };
        Runnable llenarDias = () -> {
            Frecuencia f = frecuencia.getValue();
            Integer antes = dia.getValue();
            int max = f == Frecuencia.SEMANA ? 7 : f == Frecuencia.QUINCENA ? 15 : 31;
            List<Integer> dias = new ArrayList<>();
            for (int i = 1; i <= max; i++) {
                dias.add(i);
            }
            dia.getItems().setAll(dias);
            dia.setConverter(convertidor(f == Frecuencia.SEMANA
                    ? (Integer i) -> DayOfWeek.of(i).getDisplayName(TextStyle.FULL, CO)
                    : (Integer i) -> "Día " + i));
            dia.setValue(antes != null && antes <= max ? antes : 1);
            boolean anual = f == Frecuencia.ANIO;
            etiquetaMes.setVisible(anual);
            etiquetaMes.setManaged(anual);
            mes.setVisible(anual);
            mes.setManaged(anual);
            mostrar.run();
        };
        if (existente != null) {
            dia.setValue(existente.getDia());
        } else {
            dia.setValue(5);
        }
        llenarDias.run();
        frecuencia.valueProperty().addListener((o, a, b) -> llenarDias.run());
        dia.valueProperty().addListener((o, a, b) -> mostrar.run());
        mes.valueProperty().addListener((o, a, b) -> mostrar.run());

        GridPane g = new GridPane();
        g.setHgap(10);
        g.setVgap(8);
        int fila = 0;
        g.addRow(fila++, etiqueta("Nombre *"), nombre);
        g.addRow(fila++, etiqueta("Detalle"), detalle);
        g.addRow(fila++, etiqueta("Se repite"), frecuencia);
        g.addRow(fila++, etiqueta("Vence"), cuando);
        g.add(proxima, 1, fila++);
        g.addRow(fila++, etiqueta("Responsable"), responsable);
        g.addRow(fila++, etiqueta("Prioridad"), prioridad);
        g.addRow(fila++, etiqueta("Avisar"), aviso);
        g.add(esPago, 1, fila++);
        g.addRow(fila++, etiqueta("Categoría"), categoria);
        g.addRow(fila++, etiqueta("Subcategoría"), subcategoria);
        Label error = new Label();
        error.setStyle("-fx-text-fill: #B91C1C; -fx-font-size: 12px;");
        error.setWrapText(true);
        error.setMaxWidth(420);

        Dialog<ButtonType> d = new Dialog<>();
        d.setTitle(existente == null ? "Nueva tarea fija" : "Editar tarea fija");
        d.setHeaderText(existente == null ? "Nueva tarea fija" : "Editar «" + existente.getNombre() + "»");
        ButtonType guardar = new ButtonType("Guardar", ButtonBar.ButtonData.OK_DONE);
        d.getDialogPane().getButtonTypes().addAll(guardar, ButtonType.CANCEL);
        d.getDialogPane().setContent(new VBox(10, g, error));
        d.getDialogPane().getStylesheets().addAll(hojasDeEstilo);
        if (dueno != null) {
            d.initOwner(dueno);
        }
        Datos[] resultado = new Datos[1];
        Node botonGuardar = d.getDialogPane().lookupButton(guardar);
        botonGuardar.addEventFilter(ActionEvent.ACTION, e -> {
            String problema = null;
            if (nombre.getText().isBlank()) {
                problema = "Escriba el nombre, por ejemplo «Pagar arriendo».";
            } else if (nombre.getText().trim().length() > TareaService.MAX_TITULO) {
                problema = "El nombre puede tener hasta " + TareaService.MAX_TITULO + " caracteres.";
            } else if (responsable.getValue() == null) {
                problema = "Elija el responsable.";
            } else if (esPago.isSelected() && (categoria.getValue() == null || subcategoria.getValue() == null)) {
                problema = "Elija la categoría y la subcategoría del gasto, o quite «Es un pago».";
            }
            if (problema != null) {
                error.setText(problema);
                e.consume();
                return;
            }
            boolean pago = esPago.isSelected();
            resultado[0] = new Datos(nombre.getText(), detalle.getText(), frecuencia.getValue(), dia.getValue(),
                    frecuencia.getValue() == Frecuencia.ANIO ? mes.getValue() : null, responsable.getValue().getId(),
                    prioridad.getValue(), aviso.getValue(), pago ? categoria.getValue().getId() : null,
                    pago ? subcategoria.getValue().getId() : null);
        });
        nombre.textProperty().addListener((o, a, b) -> error.setText(""));
        Platform.runLater(nombre::requestFocus);
        return d.showAndWait().filter(b -> b == guardar).map(b -> resultado[0]);
    }

    static <T> StringConverter<T> convertidor(Function<T, String> texto) {
        return new StringConverter<>() {
            @Override
            public String toString(T t) {
                return t == null ? "" : texto.apply(t);
            }

            @Override
            public T fromString(String s) {
                return null;
            }
        };
    }

    private static Label etiqueta(String texto) {
        Label l = new Label(texto);
        l.getStyleClass().add("form-label");
        l.setMinWidth(Label.USE_PREF_SIZE);
        return l;
    }
}
