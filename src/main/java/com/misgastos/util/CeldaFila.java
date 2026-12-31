package com.misgastos.util;

import java.util.function.BiFunction;
import javafx.scene.Node;
import javafx.scene.control.TableCell;

/** Celda que dibuja el elemento de su fila; el valor de texto de la columna sigue sirviendo para ordenar. */
public final class CeldaFila<T> extends TableCell<T, String> {

    private final BiFunction<T, CeldaFila<T>, Node> dibujo;

    public CeldaFila(BiFunction<T, CeldaFila<T>, Node> dibujo) {
        this.dibujo = dibujo;
        setGraphicTextGap(10);
    }

    @Override
    protected void updateItem(String item, boolean empty) {
        super.updateItem(item, empty);
        setText(null);
        setGraphic(empty ? null : dibujo.apply(getTableView().getItems().get(getIndex()), this));
    }
}
