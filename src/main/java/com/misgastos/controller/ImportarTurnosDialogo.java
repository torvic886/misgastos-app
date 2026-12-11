package com.misgastos.controller;

import com.misgastos.service.TurnosImportService;
import com.misgastos.service.TurnosImportService.Analisis;
import com.misgastos.service.TurnosImportService.CeldaImport;
import com.misgastos.service.TurnosImportService.Estado;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.cell.CheckBoxTableCell;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.Window;

import java.time.format.DateTimeFormatter;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import com.misgastos.util.Formatos;
import java.util.function.Function;

/** Vista previa de la importación: una fila por celda nueva, que cambia o rechazada; nada se guarda aquí. */
public final class ImportarTurnosDialogo {

    private static final DateTimeFormatter DIA = Formatos.FECHA;

    public record Seleccion(Set<String> marcadas, boolean proteger) {
    }

    private static final class Fila {
        final CeldaImport celda;
        final BooleanProperty marcada = new SimpleBooleanProperty();

        Fila(CeldaImport celda) {
            this.celda = celda;
            this.marcada.set(celda.estado() == Estado.NUEVA || celda.estado() == Estado.CAMBIA);
        }

        boolean editable() {
            return celda.estado() != Estado.RECHAZADA;
        }
    }

    private ImportarTurnosDialogo() {
    }

    public static Optional<Seleccion> mostrar(Window dueno, Analisis analisis) {
        List<Fila> filas = analisis.celdas().stream().filter(c -> c.estado() != Estado.IGUAL).map(Fila::new).toList();

        Dialog<ButtonType> dialogo = new Dialog<>();
        dialogo.setTitle("Importar turnos");
        dialogo.setHeaderText("Vista previa de " + analisis.mes() + ". Nada se guarda hasta pulsar «Aplicar».");
        dialogo.setResizable(true);
        if (dueno != null) {
            dialogo.initOwner(dueno);
        }

        Label resumen = new Label("Nuevas: " + analisis.contar(Estado.NUEVA) + "   ·   Cambian: "
                + analisis.contar(Estado.CAMBIA) + "   ·   Iguales: " + analisis.contar(Estado.IGUAL)
                + "   ·   Rechazadas: " + analisis.contar(Estado.RECHAZADA));
        Label avisos = new Label();
        StringBuilder av = new StringBuilder();
        if (!analisis.sinResolver().isEmpty()) {
            av.append("Columnas ignoradas (sin empleado): ").append(String.join(", ", analisis.sinResolver()))
                    .append('\n');
        }
        analisis.notas().stream().limit(5).forEach(n -> av.append(n).append('\n'));
        avisos.setText(av.toString().trim());
        avisos.setWrapText(true);
        avisos.setVisible(!av.isEmpty());
        avisos.setManaged(!av.isEmpty());

        CheckBox proteger = new CheckBox("Proteger semanas ya guardadas (solo toca semanas sin guardar)");
        proteger.setSelected(true);

        TableView<Fila> tabla = new TableView<>();
        tabla.setEditable(true);
        tabla.getItems().addAll(filas);

        TableColumn<Fila, Boolean> colMarca = new TableColumn<>("Aplicar");
        colMarca.setCellValueFactory(d -> d.getValue().marcada);
        colMarca.setCellFactory(c -> new CheckBoxTableCell<>() {
            @Override
            public void updateItem(Boolean item, boolean empty) {
                super.updateItem(item, empty);
                if (!empty && getTableRow() != null && getTableRow().getItem() != null) {
                    setDisable(!getTableRow().getItem().editable());
                }
            }
        });
        colMarca.setEditable(true);
        colMarca.setPrefWidth(70);

        TableColumn<Fila, String> colFecha = texto("Fecha", 100, f -> f.celda.fecha().format(DIA));
        TableColumn<Fila, String> colEmp = texto("Empleado", 170, f -> f.celda.empleado());
        TableColumn<Fila, String> colAntes = texto("Antes", 60, f -> f.celda.antes() == null ? "—" : f.celda.antes());
        TableColumn<Fila, String> colDespues = texto("Después", 70, f -> f.celda.despues());
        TableColumn<Fila, String> colEstado = texto("Estado", 170, f -> estadoTexto(f, proteger.isSelected()));
        TableColumn<Fila, String> colNota = texto("Nota", 220, f -> f.celda.motivo() == null ? "" : f.celda.motivo());
        tabla.getColumns().addAll(List.of(colMarca, colFecha, colEmp, colAntes, colDespues, colEstado, colNota));
        VBox.setVgrow(tabla, Priority.ALWAYS);

        Label conteo = new Label();
        conteo.setStyle("-fx-font-weight: bold;");

        VBox caja = new VBox(8, resumen, avisos, proteger, tabla, conteo);
        caja.setPadding(new Insets(12));
        caja.setPrefSize(900, 520);

        ButtonType btnAplicar = new ButtonType("Aplicar", ButtonBar.ButtonData.OK_DONE);
        ButtonType btnCancelar = new ButtonType("Cancelar", ButtonBar.ButtonData.CANCEL_CLOSE);
        dialogo.getDialogPane().getButtonTypes().addAll(btnAplicar, btnCancelar);
        dialogo.getDialogPane().setContent(caja);
        Node ok = dialogo.getDialogPane().lookupButton(btnAplicar);

        Runnable actualizar = () -> {
            int n = TurnosImportService.aplicables(analisis, marcadas(filas), proteger.isSelected()).size();
            if (n > TurnosImportService.UMBRAL_AVISO) {
                conteo.setStyle("-fx-font-weight: bold; -fx-text-fill: -danger;");
                conteo.setText("Se aplicarán " + n + " celdas (más de " + TurnosImportService.UMBRAL_AVISO
                        + "): se pedirá confirmar otra vez.");
            } else {
                conteo.setStyle("-fx-font-weight: bold;");
                conteo.setText("Se aplicarán " + n + " celda(s).");
            }
            ok.setDisable(n == 0);
            tabla.refresh();
        };
        filas.forEach(f -> f.marcada.addListener((o, a, b) -> actualizar.run()));
        proteger.selectedProperty().addListener((o, a, b) -> actualizar.run());
        actualizar.run();

        Optional<ButtonType> res = dialogo.showAndWait();
        if (res.isPresent() && res.get() == btnAplicar) {
            return Optional.of(new Seleccion(marcadas(filas), proteger.isSelected()));
        }
        return Optional.empty();
    }

    private static Set<String> marcadas(List<Fila> filas) {
        Set<String> s = new HashSet<>();
        for (Fila f : filas) {
            if (f.marcada.get() && f.editable()) {
                s.add(f.celda.clave());
            }
        }
        return s;
    }

    private static String estadoTexto(Fila f, boolean proteger) {
        Estado e = f.celda.estado();
        if (e == Estado.RECHAZADA) {
            return "Rechazada";
        }
        if (proteger && f.celda.semanaGuardada()) {
            return "Protegida (semana guardada)";
        }
        String base = e == Estado.NUEVA ? "Nueva" : "Cambia";
        return f.celda.semanaGuardada() ? base + " (semana guardada)" : base;
    }

    private static TableColumn<Fila, String> texto(String titulo, int ancho,
            Function<Fila, String> valor) {
        TableColumn<Fila, String> c = new TableColumn<>(titulo);
        c.setCellValueFactory(d -> new SimpleStringProperty(valor.apply(d.getValue())));
        c.setPrefWidth(ancho);
        c.setSortable(false);
        return c;
    }
}