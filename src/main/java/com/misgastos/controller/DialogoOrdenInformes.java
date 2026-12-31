package com.misgastos.controller;

import com.misgastos.util.NombreArchivo;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.css.PseudoClass;
import javafx.event.ActionEvent;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.Tooltip;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.Dragboard;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Window;

/** Ventana «Ordenar informes»: se arrastran o se mueven con las flechas (DEC-115). No guarda: devuelve el orden. */
final class DialogoOrdenInformes {

    private static final double ALTO_FILA = 32;
    private static final PseudoClass DESTINO = PseudoClass.getPseudoClass("destino");

    private final ObservableList<String> orden;
    private final ListView<String> lista;
    private final Dialog<ButtonType> dialogo = new Dialog<>();
    private final ButtonType guardar = new ButtonType("Guardar", ButtonBar.ButtonData.OK_DONE);

    DialogoOrdenInformes(Window duena, List<String> actual, List<String> originales) {
        orden = FXCollections.observableArrayList(actual);
        lista = new ListView<>(orden);
        lista.getStyleClass().add("orden-lista");
        lista.setFixedCellSize(ALTO_FILA);
        lista.setPrefSize(470, orden.size() * ALTO_FILA + 4);
        lista.setCellFactory(l -> new Fila());
        VBox.setVgrow(lista, Priority.ALWAYS);
        Label ayuda = new Label("Arrastra un informe o usa las flechas. El primero es el que se abre al entrar.");
        ayuda.getStyleClass().add("nom-tenue");

        ButtonType original = new ButtonType("Volver al orden original", ButtonBar.ButtonData.LEFT);
        dialogo.initOwner(duena);
        dialogo.setTitle("Ordenar informes");
        dialogo.setHeaderText("Ordenar informes");
        dialogo.getDialogPane().setContent(new VBox(8, ayuda, lista));
        dialogo.getDialogPane().getButtonTypes().addAll(original, guardar, ButtonType.CANCEL);
        dialogo.getDialogPane().lookupButton(original).addEventFilter(ActionEvent.ACTION, e -> {
            orden.setAll(originales);
            e.consume();
        });
    }

    /** El orden nuevo, o vacío si se canceló. */
    Optional<List<String>> pedir() {
        return dialogo.showAndWait().filter(b -> b == guardar).map(b -> new ArrayList<>(orden));
    }

    /** Pasa un informe a otra posición; los demás se corren. */
    private void mover(int desde, int hasta) {
        if (desde != hasta && desde >= 0 && hasta >= 0 && desde < orden.size() && hasta < orden.size()) {
            orden.add(hasta, orden.remove(desde));
            lista.getSelectionModel().clearAndSelect(hasta);
        }
    }

    private final class Fila extends ListCell<String> {

        private final Label numero = new Label();
        private final Label nombre = new Label();
        private final Button subir = flecha("▲", "Subir", -1);
        private final Button bajar = flecha("▼", "Bajar", 1);
        private final HBox caja;

        Fila() {
            numero.getStyleClass().add("orden-numero");
            Label asa = new Label("⋮⋮");
            asa.getStyleClass().add("orden-numero");
            Region espacio = new Region();
            HBox.setHgrow(espacio, Priority.ALWAYS);
            caja = new HBox(9, numero, asa, nombre, espacio, subir, bajar);
            caja.setAlignment(Pos.CENTER_LEFT);
            configurarArrastre();
        }

        private Button flecha(String signo, String ayuda, int paso) {
            Button b = new Button(signo);
            b.getStyleClass().add("orden-flecha");
            b.setTooltip(new Tooltip(ayuda));
            b.setFocusTraversable(false);
            b.setOnAction(e -> mover(getIndex(), getIndex() + paso));
            return b;
        }

        private void configurarArrastre() {
            setOnDragDetected(e -> {
                if (!isEmpty()) {
                    Dragboard tablero = startDragAndDrop(TransferMode.MOVE);
                    ClipboardContent contenido = new ClipboardContent();
                    contenido.putString(nombre.getText());
                    tablero.setContent(contenido);
                    tablero.setDragView(caja.snapshot(null, null));
                    lista.getSelectionModel().select(getIndex());
                }
                e.consume();
            });
            setOnDragOver(e -> {
                if (!isEmpty() && e.getGestureSource() instanceof Fila) {
                    e.acceptTransferModes(TransferMode.MOVE);
                }
                e.consume();
            });
            setOnDragEntered(e -> pseudoClassStateChanged(DESTINO,
                !isEmpty() && e.getGestureSource() != this && e.getGestureSource() instanceof Fila));
            setOnDragExited(e -> pseudoClassStateChanged(DESTINO, false));
            setOnDragDropped(e -> {
                boolean soltar = !isEmpty() && e.getGestureSource() instanceof Fila;
                if (soltar) {
                    mover(((Fila) e.getGestureSource()).getIndex(), getIndex());
                }
                e.setDropCompleted(soltar);
                e.consume();
            });
        }

        @Override
        protected void updateItem(String tipo, boolean vacio) {
            super.updateItem(tipo, vacio);
            setText(null);
            setGraphic(vacio ? null : caja);
            if (!vacio) {
                numero.setText(String.valueOf(getIndex() + 1));
                nombre.setText(NombreArchivo.limpiar(tipo));
                subir.setDisable(getIndex() == 0);
                bajar.setDisable(getIndex() == orden.size() - 1);
            }
        }
    }
}
