package com.misgastos.util;

import java.util.function.Consumer;
import javafx.geometry.Pos;
import javafx.geometry.Side;
import javafx.scene.control.Button;
import javafx.scene.control.TableCell;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;

/** La acción principal (Editar, si no se dice otra) a la vista; los tres puntos abren el menú del clic derecho. Los dos eligen antes su fila. */
public final class CeldaAcciones<T> extends TableCell<T, Void> {

    private final HBox contenedor;

    public CeldaAcciones(Consumer<T> editar) {
        this(Iconos.boton("editar", "Editar"), editar);
    }

    /** Con otra acción principal, sin icono. */
    public CeldaAcciones(String texto, Consumer<T> accion) {
        this(new Button(texto), accion);
    }

    private CeldaAcciones(Button btnPrincipal, Consumer<T> accion) {
        btnPrincipal.setMinWidth(Region.USE_PREF_SIZE);
        Button btnPuntos = Iconos.botonSoloIcono("puntos", "Más acciones");
        contenedor = new HBox(5, btnPrincipal, btnPuntos);
        contenedor.setAlignment(Pos.CENTER);
        btnPrincipal.getStyleClass().add("secondary-button");
        btnPrincipal.setStyle("-fx-font-size: 11px; -fx-padding: 5 10;");
        btnPuntos.getStyleClass().add("boton-puntos");
        btnPrincipal.setOnAction(e -> {
            getTableView().getSelectionModel().select(getIndex());
            accion.accept(getTableView().getItems().get(getIndex()));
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
