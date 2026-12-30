package com.misgastos.controller;

import com.misgastos.diagnostico.CodigoError;
import com.misgastos.model.FueraServicio;
import com.misgastos.model.Maquina;
import com.misgastos.service.FueraServicioService;
import com.misgastos.util.Avisos;
import com.misgastos.util.SelectorFecha;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.function.Function;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/**
 * Periodos fuera de servicio de una máquina (DEC-058): agregar, marcar que volvió a funcionar y eliminar. Esos días
 * no cuentan como activos en el reparto de gastos de BI ni disparan la alerta «sin lecturas».
 */
final class DialogoFueraServicio {

    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private DialogoFueraServicio() {
    }

    static void abrir(Node dueno, Maquina maquina, FueraServicioService servicio) {
        Dialog<ButtonType> d = new Dialog<>();
        d.setTitle("Fuera de servicio");
        d.setHeaderText("Máquina " + maquina.getCodigo()
                + (maquina.getNombre() == null || maquina.getNombre().isBlank() ? "" : " · " + maquina.getNombre()));
        if (dueno.getScene() != null) {
            d.initOwner(dueno.getScene().getWindow());
            d.getDialogPane().getStylesheets().addAll(dueno.getScene().getStylesheets());
        }
        d.getDialogPane().getButtonTypes().add(new ButtonType("Cerrar", ButtonBar.ButtonData.CANCEL_CLOSE));

        TableView<FueraServicio> tabla = new TableView<>();
        tabla.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        tabla.setPlaceholder(new Label("Sin periodos fuera de servicio"));
        tabla.getColumns().add(columna("Desde", f -> f.getDesde().format(FECHA)));
        tabla.getColumns().add(columna("Hasta", f -> f.getHasta() == null ? "Sigue fuera" : f.getHasta().format(FECHA)));
        tabla.getColumns().add(columna("Motivo", FueraServicio::getMotivo));
        tabla.getColumns().add(columna("Registró", f -> f.getRegistradoPor() == null ? "" : f.getRegistradoPor()));
        tabla.setPrefHeight(180);
        Runnable recargar = () -> tabla.setItems(FXCollections.observableArrayList(servicio.listar(maquina.getId())));
        recargar.run();

        DatePicker desde = new DatePicker(LocalDate.now());
        DatePicker hasta = new DatePicker();
        SelectorFecha.configurar(desde);
        SelectorFecha.configurar(hasta);
        hasta.setPromptText("Vacío = sigue fuera");
        TextField motivo = new TextField();
        motivo.setPromptText("Ej: dañada, en arreglo, sin billetero");
        GridPane form = new GridPane();
        form.setHgap(8);
        form.setVgap(6);
        form.addRow(0, new Label("Desde"), desde, new Label("Hasta"), hasta);
        form.add(new Label("Motivo"), 0, 1);
        form.add(motivo, 1, 1, 3, 1);

        Button agregar = new Button("Agregar periodo");
        agregar.getStyleClass().addAll("toolbar-button", "toolbar-blue");
        Button volvio = new Button("Volvió a funcionar hoy");
        volvio.getStyleClass().addAll("toolbar-button", "toolbar-neutral");
        Button eliminar = new Button("Eliminar periodo");
        eliminar.getStyleClass().addAll("toolbar-button", "toolbar-neutral");
        volvio.disableProperty().bind(tabla.getSelectionModel().selectedItemProperty().isNull());
        eliminar.disableProperty().bind(tabla.getSelectionModel().selectedItemProperty().isNull());

        agregar.setOnAction(e -> intentar(() -> {
            servicio.registrar(maquina, desde.getValue(), hasta.getValue(), motivo.getText(), LocalDate.now());
            motivo.clear();
            hasta.setValue(null);
            recargar.run();
        }));
        volvio.setOnAction(e -> intentar(() -> {
            FueraServicio f = tabla.getSelectionModel().getSelectedItem();
            servicio.actualizar(f.getId(), f.getDesde(), LocalDate.now(), f.getMotivo(), LocalDate.now());
            recargar.run();
        }));
        eliminar.setOnAction(e -> {
            FueraServicio f = tabla.getSelectionModel().getSelectedItem();
            if (Avisos.confirmar("Eliminar periodo", "¿Eliminar el periodo fuera de servicio desde el "
                    + f.getDesde().format(FECHA) + "? Esos días vuelven a contar como activos.")) {
                intentar(() -> {
                    servicio.eliminar(f.getId());
                    recargar.run();
                });
            }
        });

        Label ayuda = new Label("Los días fuera de servicio no cuentan en el reparto de gastos de Inteligencia de "
                + "negocios ni disparan la alerta «sin lecturas».");
        ayuda.setWrapText(true);
        ayuda.setMinHeight(Region.USE_PREF_SIZE);
        ayuda.setStyle("-fx-font-size: 11px; -fx-text-fill: -text-subtle;");
        HBox acciones = new HBox(8, agregar, volvio, eliminar);
        VBox contenido = new VBox(10, tabla, form, acciones, ayuda);
        contenido.setPadding(new Insets(4));
        contenido.setPrefWidth(560);
        d.getDialogPane().setContent(contenido);
        d.showAndWait();
    }

    private static void intentar(Runnable accion) {
        try {
            accion.run();
        } catch (IllegalArgumentException ex) {
            Avisos.mostrar(Alert.AlertType.WARNING, "Revise los datos", ex.getMessage());
        } catch (Exception ex) {
            Avisos.mostrar(Alert.AlertType.ERROR, "No se pudo guardar", CodigoError.texto(ex));
        }
    }

    private static TableColumn<FueraServicio, String> columna(String titulo,
            Function<FueraServicio, String> valor) {
        TableColumn<FueraServicio, String> c = new TableColumn<>(titulo);
        c.setCellValueFactory(x -> new SimpleStringProperty(valor.apply(x.getValue())));
        c.setSortable(false);
        return c;
    }
}
