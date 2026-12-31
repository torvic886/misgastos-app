package com.misgastos.util;

import java.util.function.Consumer;
import javafx.geometry.Pos;
import javafx.geometry.Side;
import javafx.scene.control.Button;
import javafx.scene.control.TableCell;
import javafx.scene.layout.HBox;

/** Editar a la vista; los tres puntos abren el menú del clic derecho. Los dos eligen antes su fila. */
public final class CeldaAcciones<T> extends TableCell<T, Void> {

    private final HBox contenedor;

    public CeldaAcciones(Consumer<T> editar) {
        Button btnEditar = Iconos.boton("editar", "Editar");
        Button btnPuntos = Iconos.botonSoloIcono("puntos", "Más acciones");
        contenedor = new HBox(5, btnEditar, btnPuntos);
        contenedor.setAlignment(Pos.CENTER);
        btnEditar.getStyleClass().add("secondary-button");
        btnEditar.setStyle("-fx-font-size: 11px; -fx-padding: 5 10;");
        btnPuntos.getStyleClass().add("boton-puntos");
        btnEditar.setOnAction(e -> {
            getTableView().getSelectionModel().select(getIndex());
            editar.accept(getTableView().getItems().get(getIndex()));
        });
        btnPuntos.setOnAction(e -> {
            getTableView().getSelectionModel().select(getIndex());
            getTableRow().getContextMenu().show(btnPuntos, Side.BOTTOM, 0, 0);
        });
    }

    @Override
    protected void updateItem(Void item, boolean empty) {
        super.updateItem(item, empty);
        setGraphic(empty ? null : contenedor);
    }
}
