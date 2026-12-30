package com.misgastos.controller;

import java.math.BigDecimal;
import java.time.format.DateTimeFormatter;
import java.util.List;
import lombok.extern.slf4j.Slf4j;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import com.misgastos.model.Gasto;
import com.misgastos.service.GastoService;
import com.misgastos.service.diseno.Diseno;

import javafx.beans.binding.Bindings;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.Alert;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SelectionMode;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import com.misgastos.util.Formatos;
import com.misgastos.util.Avisos;
import com.misgastos.util.AvisosGasto;
import java.util.Objects;

/**
 * Papelera de gastos: lista los gastos eliminados y permite restaurarlos
 * o borrarlos de forma definitiva. Solo se muestra a administradores.
 */
@Slf4j
@Component
public class PapeleraController {

    private static final DateTimeFormatter FECHA_HORA = Formatos.FECHA_HORA;
    private static final DateTimeFormatter HORA = Formatos.HORA;

    @FXML private TableView<Gasto> tablaPapelera;
    @FXML private TableColumn<Gasto, String> colEliminado;
    @FXML private TableColumn<Gasto, String> colFecha;
    @FXML private TableColumn<Gasto, String> colHora;
    @FXML private TableColumn<Gasto, String> colUsuario;
    @FXML private TableColumn<Gasto, String> colCategoria;
    @FXML private TableColumn<Gasto, String> colProducto;
    @FXML private TableColumn<Gasto, String> colCedula;
    @FXML private TableColumn<Gasto, String> colNombre;
    @FXML private TableColumn<Gasto, String> colCantidad;
    @FXML private TableColumn<Gasto, String> colTotal;
    @FXML private Label lblResumen;
    @FXML private Label lblTotal;

    @Autowired
    private GastoService gastoService;

    @Autowired
    private AvisosGasto avisosGasto;

    @FXML
    public void initialize() {
        permitirSeleccionMultiple();
        configurarColumnas();
        configurarMenuContextual();
        mostrarMensajeVacio();
        cargar();
    }

    private void permitirSeleccionMultiple() {
        tablaPapelera.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);
    }

    /** Clic derecho: las mismas acciones de los botones, sobre la fila o sobre todas las seleccionadas. */
    private void configurarMenuContextual() {
        tablaPapelera.setRowFactory(tv -> {
            TableRow<Gasto> fila = new TableRow<>();
            MenuItem restaurar = new MenuItem("Restaurar");
            restaurar.setOnAction(e -> conFilaSeleccionada(fila, this::handleRestaurar));
            MenuItem eliminar = new MenuItem("Eliminar definitivamente");
            eliminar.getStyleClass().add("menu-peligro");
            eliminar.setOnAction(e -> conFilaSeleccionada(fila, this::handleEliminarDefinitivo));

            ContextMenu menu = new ContextMenu(restaurar, new SeparatorMenuItem(), eliminar);
            fila.contextMenuProperty().bind(Bindings.when(fila.emptyProperty())
                    .then((ContextMenu) null).otherwise(menu));
            return fila;
        });
    }

    /** Si la fila no estaba seleccionada, la acción va solo sobre ella. */
    private void conFilaSeleccionada(TableRow<Gasto> fila, Runnable accion) {
        if (fila.isEmpty()) {
            return;
        }
        var seleccion = tablaPapelera.getSelectionModel();
        if (!seleccion.getSelectedItems().contains(fila.getItem())) {
            seleccion.clearAndSelect(fila.getIndex());
        }
        accion.run();
    }

    private void mostrarMensajeVacio() {
        tablaPapelera.setPlaceholder(new Label("La papelera está vacía"));
    }
    
    private void configurarColumnas() {
        colEliminado.setCellValueFactory(c -> texto(c.getValue().getFechaEliminacion() == null
            ? "" : c.getValue().getFechaEliminacion().format(FECHA_HORA)));
        colFecha.setCellValueFactory(c -> texto(Diseno.fecha(c.getValue().getFecha())));
        colHora.setCellValueFactory(c -> texto(c.getValue().getHora() == null
            ? "" : c.getValue().getHora().format(HORA)));
        colUsuario.setCellValueFactory(c -> texto(c.getValue().getUsuario() == null
            ? "" : c.getValue().getUsuario().getUsername()));
        colCategoria.setCellValueFactory(c -> texto(c.getValue().getCategoria().getNombre()));
        colProducto.setCellValueFactory(c -> texto(c.getValue().getProducto()));
        colCedula.setCellValueFactory(c -> texto(c.getValue().getCedula()));
        colNombre.setCellValueFactory(c -> texto(c.getValue().getNombrePersona()));
        colCantidad.setCellValueFactory(c -> texto(String.valueOf(c.getValue().getCantidad())));
        colTotal.setCellValueFactory(c -> texto(Diseno.moneda(c.getValue().getValorTotal())));
    }

    private SimpleStringProperty texto(String valor) {
        return new SimpleStringProperty(valor == null ? "" : valor);
    }

    private void cargar() {
        List<Gasto> eliminados = gastoService.listarEliminados();
        tablaPapelera.setItems(FXCollections.observableArrayList(eliminados));

        BigDecimal total = eliminados.stream()
            .map(Gasto::getValorTotal)
            .reduce(BigDecimal.ZERO, BigDecimal::add);
        lblResumen.setText(eliminados.isEmpty()
            ? "La papelera está vacía" : eliminados.size() + " gasto(s) en la papelera");
        lblTotal.setText("TOTAL: " + Diseno.moneda(total));
    }

    @FXML
    public void handleRestaurar() {
        List<Gasto> seleccion = List.copyOf(tablaPapelera.getSelectionModel().getSelectedItems());
        if (seleccion.isEmpty()) {
            avisar("Seleccione uno o más gastos para restaurar");
            return;
        }
        // Uno solo no pregunta: el aviso trae «Deshacer» (DEC-077)
        if (seleccion.size() > 1 && !confirmar("Restaurar gastos", mensajeRestaurar(seleccion))) {
            log.debug("Restauración cancelada por el usuario");
            return;
        }
        log.debug("Restaurando {} gasto(s) desde la papelera", seleccion.size());
        for (Gasto g : seleccion) {
            gastoService.restaurarGasto(g.getId());
        }
        cargar();
        avisosGasto.restaurados(seleccion, this::cargar);
    }

    @FXML
    public void handleEliminarDefinitivo() {
        List<Gasto> seleccion = List.copyOf(tablaPapelera.getSelectionModel().getSelectedItems());
        if (seleccion.isEmpty()) {
            avisar("Seleccione uno o más gastos para eliminar");
            return;
        }
        if (!confirmar("Eliminar definitivamente",
            "Se eliminarán " + seleccion.size() + " gasto(s) para siempre. Esta acción no se puede deshacer.")) {
            return;
        }
        log.debug("Eliminando definitivamente {} gasto(s)", seleccion.size());
        for (Gasto g : seleccion) {
            gastoService.eliminarDefinitivamente(g.getId());
        }
        cargar();
        avisosGasto.eliminadosDefinitivamente(seleccion);
    }

    @FXML
    public void handleVaciar() {
        if (tablaPapelera.getItems().isEmpty()) {
            avisar("La papelera ya está vacía");
            return;
        }
        if (!confirmar("Vaciar papelera",
            "Se eliminarán para siempre todos los gastos de la papelera. Esta acción no se puede deshacer.")) {
            return;
        }
        log.debug("Vaciando la papelera");
        int eliminados = gastoService.vaciarPapelera();
        cargar();
        avisosGasto.papeleraVaciada(eliminados);
    }

    private void avisar(String mensaje) {
        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        alert.setTitle("Papelera");
        alert.setHeaderText(null);
        alert.setContentText(mensaje);
        alert.showAndWait();
    }

    /**
     * Aviso antes de restaurar varios gastos: cuántos vuelven y por cuánto, y que
     * vuelve a contar en la lista, los totales y los informes.
     */
    static String mensajeRestaurar(List<Gasto> seleccion) {
        BigDecimal total = seleccion.stream().map(Gasto::getValorTotal)
                .filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);
        return "Se restaurarán " + seleccion.size() + " gastos por un total de " + Diseno.moneda(total) + "."
                + "\n\nVolverán a aparecer en Mis Gastos y a sumar en los totales, consultas e informes "
                + "de sus fechas. ¿Desea continuar?";
    }

    private boolean confirmar(String titulo, String mensaje) {
        return Avisos.confirmar(titulo, mensaje);
    }
}
