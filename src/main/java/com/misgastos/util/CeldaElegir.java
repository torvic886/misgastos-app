package com.misgastos.util;

import javafx.beans.value.ChangeListener;
import javafx.scene.control.CheckBox;
import javafx.scene.control.TableCell;
import javafx.scene.input.MouseEvent;

/** Casilla que suma o quita su fila de la selección de la tabla (Clientes y Máquinas). */
public class CeldaElegir<T> extends TableCell<T, Void> {

    private final CheckBox casilla = new CheckBox();
    private final ChangeListener<Boolean> alElegirFila = (o, a, elegida) -> casilla.setSelected(elegida);

    public CeldaElegir(String ayuda) {
        casilla.setAccessibleText(ayuda);
        casilla.setOnAction(e -> {
            if (casilla.isSelected()) {
                getTableView().getSelectionModel().select(getIndex());
            } else {
                getTableView().getSelectionModel().clearSelection(getIndex());
            }
        });
        // El clic es de la casilla: si llega a la tabla, dejaría elegida solo esta fila
        casilla.addEventHandler(MouseEvent.ANY, MouseEvent::consume);
        tableRowProperty().addListener((o, antes, fila) -> {
            if (antes != null) {
                antes.selectedProperty().removeListener(alElegirFila);
            }
            if (fila != null) {
                fila.selectedProperty().addListener(alElegirFila);
                casilla.setSelected(fila.isSelected());
            }
        });
    }

    @Override
    protected void updateItem(Void item, boolean empty) {
        super.updateItem(item, empty);
        setGraphic(empty ? null : casilla);
        if (getTableRow() != null) {
            casilla.setSelected(getTableRow().isSelected());
        }
    }
}
