package com.misgastos.util;

import javafx.geometry.Side;
import javafx.scene.control.Button;
import javafx.scene.control.TableCell;

/**
 * Tres puntos que abren el menú del clic derecho de la fila. Si la fila no estaba elegida, queda solo ella:
 * así el menú nunca actúa sobre otras que se habían marcado antes.
 */
public class CeldaPuntos<T> extends TableCell<T, Void> {

    private final Button boton = Iconos.botonSoloIcono("puntos", "Más acciones");

    public CeldaPuntos() {
        boton.getStyleClass().add("boton-puntos");
        boton.setOnAction(e -> {
            var seleccion = getTableView().getSelectionModel();
            if (!seleccion.isSelected(getIndex())) {
                seleccion.clearAndSelect(getIndex());
            }
            getTableRow().getContextMenu().show(boton, Side.BOTTOM, 0, 0);
        });
    }

    @Override
    protected void updateItem(Void item, boolean empty) {
        super.updateItem(item, empty);
        setGraphic(empty ? null : boton);
    }
}
