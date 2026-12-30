package com.misgastos.controller;

import com.misgastos.model.Tarea;
import com.misgastos.model.Tarea.Prioridad;
import com.misgastos.model.Usuario;
import com.misgastos.service.TareaService;
import com.misgastos.service.TareaService.Datos;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.TextStyle;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import javafx.application.Platform;
import javafx.event.ActionEvent;
import javafx.scene.Node;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.VBox;
import javafx.stage.Window;
import javafx.util.StringConverter;

/**
 * Ficha de una tarea: crear o editar (DEC-067). Muestra desde qué día avisa (TAR-007) mientras se llena y no
 * se cierra si falta algo.
 */
final class DialogoTarea {

    private static final Locale CO = Locale.forLanguageTag("es-CO");
    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private DialogoTarea() {
    }

    /** null en existente = nueva. Devuelve los datos escritos, o vacío si se canceló. */
    static Optional<Datos> pedir(Window dueno, List<String> hojasDeEstilo, List<Usuario> responsables,
            Long usuarioActual, Tarea existente) {
        return pedir(dueno, hojasDeEstilo, responsables, usuarioActual, existente, LocalDate.now());
    }

    /** fechaNueva: la fecha que trae una tarea nueva (el Calendario pone el día elegido). */
    static Optional<Datos> pedir(Window dueno, List<String> hojasDeEstilo, List<Usuario> responsables,
            Long usuarioActual, Tarea existente, LocalDate fechaNueva) {
        TextField titulo = new TextField(existente == null ? "" : existente.getTitulo());
        titulo.setPromptText("Pagar arriendo");
        titulo.setPrefColumnCount(32);
        TextArea detalle = new TextArea(existente == null || existente.getDetalle() == null ? ""
                : existente.getDetalle());
        detalle.setPromptText("Opcional");
        detalle.setPrefRowCount(3);
        detalle.setWrapText(true);

        ComboBox<Usuario> responsable = new ComboBox<>();
        responsable.getItems().setAll(responsables);
        responsable.setConverter(new StringConverter<>() {
            @Override
            public String toString(Usuario u) {
                return u == null ? "" : u.getUsername();
            }

            @Override
            public Usuario fromString(String s) {
                return null;
            }
        });
        Long elegido = existente == null ? usuarioActual : existente.getResponsable().getId();
        responsables.stream().filter(u -> Objects.equals(u.getId(), elegido)).findFirst()
                .ifPresent(responsable::setValue);
        responsable.setMaxWidth(Double.MAX_VALUE);

        DatePicker fecha = new DatePicker(existente == null ? fechaNueva : existente.getFechaLimite());
        TextField hora = new TextField(existente == null || existente.getHoraLimite() == null ? ""
                : existente.getHoraLimite().toString());
        hora.setPromptText("Sin hora (HH:mm)");
        hora.setPrefColumnCount(8);

        ComboBox<Prioridad> prioridad = new ComboBox<>();
        prioridad.getItems().setAll(Prioridad.values());
        prioridad.setValue(existente == null ? Prioridad.NORMAL : existente.getPrioridad());

        ComboBox<Integer> aviso = new ComboBox<>();
        aviso.getItems().setAll(TareaService.DIAS_AVISO);
        aviso.setConverter(new StringConverter<>() {
            @Override
            public String toString(Integer d) {
                return d == null ? "" : d == 0 ? "El mismo día" : d == 1 ? "1 día antes" : d + " días antes";
            }

            @Override
            public Integer fromString(String s) {
                return null;
            }
        });
        aviso.setValue(existente == null ? 3 : existente.getAvisoDias());

        Label avisaDesde = new Label();
        avisaDesde.setStyle("-fx-text-fill: -text-subtle; -fx-font-size: 12px;");
        Runnable mostrarAviso = () -> {
            LocalDate f = fecha.getValue();
            Integer d = aviso.getValue();
            avisaDesde.setText(f == null || d == null ? "" : "Avisa desde el " + diaYFecha(TareaService.fechaAviso(f, d))
                    + " (de lunes a jueves)");
        };
        fecha.valueProperty().addListener((o, a, b) -> mostrarAviso.run());
        aviso.valueProperty().addListener((o, a, b) -> mostrarAviso.run());
        mostrarAviso.run();

        GridPane g = new GridPane();
        g.setHgap(10);
        g.setVgap(8);
        int fila = 0;
        g.addRow(fila++, etiqueta("Título *"), titulo);
        g.addRow(fila++, etiqueta("Detalle"), detalle);
        g.addRow(fila++, etiqueta("Responsable"), responsable);
        g.addRow(fila++, etiqueta("Vence *"), fecha);
        g.addRow(fila++, etiqueta("Hora"), hora);
        g.addRow(fila++, etiqueta("Prioridad"), prioridad);
        g.addRow(fila++, etiqueta("Avisar"), aviso);
        g.add(avisaDesde, 1, fila);
        Label error = new Label();
        error.setStyle("-fx-text-fill: #B91C1C; -fx-font-size: 12px;");
        error.setWrapText(true);
        error.setMaxWidth(420);

        Dialog<ButtonType> d = new Dialog<>();
        d.setTitle(existente == null ? "Nueva tarea" : "Editar tarea");
        d.setHeaderText(existente == null ? "Nueva tarea" : "Editar «" + existente.getTitulo() + "»");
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
            LocalTime h = null;
            String textoHora = hora.getText().trim();
            if (!textoHora.isEmpty()) {
                try {
                    h = LocalTime.parse(textoHora.length() == 4 ? "0" + textoHora : textoHora);
                } catch (DateTimeParseException ex) {
                    problema = "Escriba la hora como 18:00, o déjela vacía.";
                }
            }
            if (titulo.getText().isBlank()) {
                problema = "Escriba el título de la tarea.";
            } else if (titulo.getText().trim().length() > TareaService.MAX_TITULO) {
                problema = "El título puede tener hasta " + TareaService.MAX_TITULO + " caracteres.";
            } else if (fecha.getValue() == null) {
                problema = "Elija la fecha en que vence.";
            } else if (responsable.getValue() == null) {
                problema = "Elija el responsable.";
            }
            if (problema != null) {
                error.setText(problema);
                e.consume();
                return;
            }
            resultado[0] = new Datos(titulo.getText(), detalle.getText(), responsable.getValue().getId(),
                    fecha.getValue(), h, prioridad.getValue(), aviso.getValue());
        });
        titulo.textProperty().addListener((o, a, b) -> error.setText(""));
        Platform.runLater(titulo::requestFocus);
        return d.showAndWait().filter(b -> b == guardar).map(b -> resultado[0]);
    }

    static String diaYFecha(LocalDate f) {
        return f.getDayOfWeek().getDisplayName(TextStyle.FULL, CO) + " " + f.format(FECHA);
    }

    private static Label etiqueta(String texto) {
        Label l = new Label(texto);
        l.getStyleClass().add("form-label");
        l.setMinWidth(Label.USE_PREF_SIZE);
        return l;
    }
}
