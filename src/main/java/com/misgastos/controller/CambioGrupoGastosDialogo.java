package com.misgastos.controller;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.misgastos.model.Categoria;
import com.misgastos.model.Gasto;
import com.misgastos.model.Subcategoria;
import com.misgastos.service.GastoService.CambioEnGrupo;
import com.misgastos.service.diseno.Diseno;
import com.misgastos.util.Formatos;
import com.misgastos.util.ProductoNormalizador;
import com.misgastos.util.SelectorFecha;

import javafx.event.ActionEvent;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/**
 * Ventana «Cambiar N gastos» de Buscar y Editar (DEC-074): se marca qué cambiar (categoría y
 * subcategoría, producto, fecha) y lo que no se marca queda igual. Solo arma el cambio; lo
 * guarda {@code GastoService.cambiarEnGrupo}.
 */
public class CambioGrupoGastosDialogo {

    /** El cambio elegido y el resumen en texto, para la confirmación final. */
    public record Resultado(CambioEnGrupo cambio, String resumen) {
    }

    private static final String ESTILO_BLOQUE = "-fx-border-color: #e5e7eb; -fx-border-radius: 8; "
            + "-fx-background-radius: 8; -fx-padding: 10;";
    private static final String ESTILO_HOY = "-fx-text-fill: #6b7280; -fx-font-size: 12px;";
    private static final String ESTILO_ERROR = "-fx-text-fill: #dc2626;";

    private final List<Gasto> gastos;
    private final List<Categoria> categorias;
    private final Function<Long, List<Subcategoria>> subcategoriasDe;
    private final List<String> productos;

    private final CheckBox chkCategoria = new CheckBox("Categoría y subcategoría");
    private final ComboBox<Categoria> cmbCategoria = new ComboBox<>();
    private final ComboBox<Subcategoria> cmbSubcategoria = new ComboBox<>();
    private final CheckBox chkProducto = new CheckBox("Producto");
    private final TextField txtProducto = new TextField();
    private final ListView<String> lstProductos = new ListView<>();
    private final CheckBox chkFecha = new CheckBox("Fecha");
    private final DatePicker dpFecha = new DatePicker();
    private final Label lblResumen = new Label();
    private final Label lblError = new Label();

    public CambioGrupoGastosDialogo(List<Gasto> gastos, List<Categoria> categorias,
            Function<Long, List<Subcategoria>> subcategoriasDe, List<String> productos) {
        this.gastos = gastos;
        this.categorias = categorias;
        this.subcategoriasDe = subcategoriasDe;
        this.productos = productos;
    }

    /** Muestra la ventana sobre la pantalla de origen, con sus estilos, y espera; vacío si se cancela. */
    public Optional<Resultado> mostrar(Scene origen) {
        Dialog<Resultado> dialogo = new Dialog<>();
        if (origen != null) {
            dialogo.initOwner(origen.getWindow());
            dialogo.getDialogPane().getStylesheets().addAll(origen.getStylesheets());
        }
        dialogo.setTitle("Cambiar gastos en grupo");
        dialogo.setHeaderText("Cambiar " + gastos.size() + " gastos\n"
                + "Marca lo que quieres cambiar. Lo que no marques queda igual.");

        ButtonType aplicar = new ButtonType("Aplicar cambios", ButtonBar.ButtonData.OK_DONE);
        dialogo.getDialogPane().getButtonTypes().addAll(aplicar, ButtonType.CANCEL);
        dialogo.getDialogPane().setContent(contenido());
        dialogo.getDialogPane().setPrefWidth(560);

        configurarCategoria();
        configurarProducto();
        configurarFecha();
        escucharCambios();
        actualizarResumen();

        Button btnAplicar = (Button) dialogo.getDialogPane().lookupButton(aplicar);
        btnAplicar.addEventFilter(ActionEvent.ACTION, e -> {
            String error = validar();
            if (error != null) {
                lblError.setText(error);
                e.consume();
            }
        });
        dialogo.setResultConverter(b -> b == aplicar ? new Resultado(cambio(), lblResumen.getText()) : null);
        return dialogo.showAndWait();
    }

    // ==================== Armado ====================

    private Node contenido() {
        cmbCategoria.setMaxWidth(Double.MAX_VALUE);
        cmbSubcategoria.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(cmbCategoria, Priority.ALWAYS);
        HBox.setHgrow(cmbSubcategoria, Priority.ALWAYS);
        HBox combos = new HBox(8, cmbCategoria, cmbSubcategoria);

        txtProducto.setPromptText("Escribe o elige de la lista");
        lstProductos.setPrefHeight(120);
        VBox producto = new VBox(4, txtProducto, lstProductos);

        dpFecha.setMaxWidth(Double.MAX_VALUE);

        lblResumen.setWrapText(true);
        lblResumen.setStyle("-fx-background-color: #f3f4f6; -fx-background-radius: 8; -fx-padding: 10;");
        lblResumen.setMaxWidth(Double.MAX_VALUE);
        lblError.setStyle(ESTILO_ERROR);
        lblError.setWrapText(true);

        VBox caja = new VBox(10,
                bloque(chkCategoria, hoy(g -> g.getCategoria().getNombre() + " · " + g.getSubcategoria().getNombre()),
                        combos),
                bloque(chkProducto, hoy(Gasto::getProducto), producto),
                bloque(chkFecha, hoy(g -> Formatos.FECHA.format(g.getFecha())), dpFecha),
                lblResumen, lblError);
        caja.setPadding(new Insets(10));
        return caja;
    }

    private VBox bloque(CheckBox chk, String hoy, Node control) {
        chk.setStyle("-fx-font-weight: bold;");
        Label lblHoy = new Label(hoy);
        lblHoy.setStyle(ESTILO_HOY);
        Region espacio = new Region();
        HBox.setHgrow(espacio, Priority.ALWAYS);
        HBox cabecera = new HBox(8, chk, espacio, lblHoy);
        control.disableProperty().bind(chk.selectedProperty().not());
        VBox bloque = new VBox(8, cabecera, control);
        bloque.setStyle(ESTILO_BLOQUE);
        return bloque;
    }

    /** «hoy: Bingo (4)» si todos tienen lo mismo; «hoy: varios (3 distintos)» si no. */
    private String hoy(Function<Gasto, String> valor) {
        List<String> distintos = gastos.stream().map(valor).distinct().toList();
        return distintos.size() == 1
                ? "hoy: " + distintos.get(0) + " (" + gastos.size() + ")"
                : "hoy: varios (" + distintos.size() + " distintos)";
    }

    private void configurarCategoria() {
        chkCategoria.setSelected(true);
        cmbCategoria.getItems().setAll(categorias);
        Categoria comun = comun(g -> g.getCategoria().getId()) ? gastos.get(0).getCategoria() : null;
        cmbCategoria.setValue(comun == null ? null : buscarCategoria(comun.getId()));
        cargarSubcategorias();
        if (comun != null && comun(g -> g.getSubcategoria().getId())) {
            Long id = gastos.get(0).getSubcategoria().getId();
            cmbSubcategoria.getItems().stream().filter(s -> s.getId().equals(id)).findFirst()
                    .ifPresent(cmbSubcategoria::setValue);
        }
        cmbCategoria.setOnAction(e -> {
            cargarSubcategorias();
            actualizarResumen();
        });
    }

    private Categoria buscarCategoria(Long id) {
        return categorias.stream().filter(c -> c.getId().equals(id)).findFirst().orElse(null);
    }

    private void cargarSubcategorias() {
        Categoria c = cmbCategoria.getValue();
        cmbSubcategoria.getItems().setAll(c == null ? List.of() : subcategoriasDe.apply(c.getId()));
        cmbSubcategoria.setValue(null);
    }

    private void configurarProducto() {
        if (comun(Gasto::getProducto)) {
            txtProducto.setText(gastos.get(0).getProducto());
        }
        filtrarProductos();
        txtProducto.textProperty().addListener((o, a, b) -> filtrarProductos());
        lstProductos.getSelectionModel().selectedItemProperty().addListener((o, a, elegido) -> {
            if (elegido != null && !elegido.equals(txtProducto.getText())) {
                txtProducto.setText(elegido);
            }
        });
    }

    /** La lista muestra los productos que contienen lo escrito, sin importar mayúsculas ni tildes. */
    private void filtrarProductos() {
        String clave = ProductoNormalizador.clave(txtProducto.getText());
        List<String> filtrados = productos.stream()
                .filter(p -> clave.isEmpty() || ProductoNormalizador.clave(p).contains(clave))
                .collect(Collectors.toCollection(ArrayList::new));
        lstProductos.getItems().setAll(filtrados);
    }

    private void configurarFecha() {
        SelectorFecha.configurar(dpFecha);
        dpFecha.setValue(comun(Gasto::getFecha) ? gastos.get(0).getFecha() : null);
    }

    private void escucharCambios() {
        chkCategoria.selectedProperty().addListener((o, a, b) -> actualizarResumen());
        chkProducto.selectedProperty().addListener((o, a, b) -> actualizarResumen());
        chkFecha.selectedProperty().addListener((o, a, b) -> actualizarResumen());
        cmbSubcategoria.valueProperty().addListener((o, a, b) -> actualizarResumen());
        txtProducto.textProperty().addListener((o, a, b) -> actualizarResumen());
        dpFecha.valueProperty().addListener((o, a, b) -> actualizarResumen());
    }

    private boolean comun(Function<Gasto, Object> valor) {
        Object primero = valor.apply(gastos.get(0));
        return gastos.stream().allMatch(g -> Objects.equals(valor.apply(g), primero));
    }

    // ==================== Resumen, validación y resultado ====================

    private void actualizarResumen() {
        lblError.setText("");
        BigDecimal total = gastos.stream().map(Gasto::getValorTotal).filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        List<String> lineas = new ArrayList<>();
        lineas.add(gastos.size() + " gastos · " + Diseno.moneda(total));
        if (chkCategoria.isSelected()) {
            lineas.add("• Categoría y subcategoría → "
                    + (cmbCategoria.getValue() == null ? "…" : cmbCategoria.getValue().getNombre()) + " · "
                    + (cmbSubcategoria.getValue() == null ? "…" : cmbSubcategoria.getValue().getNombre()));
        }
        if (chkProducto.isSelected()) {
            String p = ProductoNormalizador.limpiar(txtProducto.getText());
            lineas.add("• Producto → " + (p.isEmpty() ? "…" : p)
                    + (p.isEmpty() || esProductoConocido(p) ? "" : " (producto nuevo)"));
        }
        if (chkFecha.isSelected()) {
            lineas.add("• Fecha → " + (dpFecha.getValue() == null ? "…" : Formatos.FECHA.format(dpFecha.getValue()))
                    + " (cada gasto conserva su hora)");
        }
        if (lineas.size() == 1) {
            lineas.add("Marca al menos un campo para cambiar.");
        }
        lineas.add("Valores, cantidades y cédulas no cambian.");
        long sinCedula = gastos.stream().filter(g -> g.getCedula() == null || g.getCedula().isBlank()).count();
        if (sinCedula > 0) {
            lineas.add("Ojo: " + sinCedula + " sin cédula; no saldrán en el consolidado por cliente.");
        }
        lblResumen.setText(String.join("\n", lineas));
    }

    private boolean esProductoConocido(String producto) {
        String clave = ProductoNormalizador.clave(producto);
        return productos.stream().anyMatch(p -> ProductoNormalizador.clave(p).equals(clave));
    }

    /** Mensaje del primer problema, o null si se puede aplicar. */
    private String validar() {
        if (!chkCategoria.isSelected() && !chkProducto.isSelected() && !chkFecha.isSelected()) {
            return "Marca al menos un campo para cambiar.";
        }
        if (chkCategoria.isSelected() && (cmbCategoria.getValue() == null || cmbSubcategoria.getValue() == null)) {
            return "Elige la categoría y la subcategoría.";
        }
        if (chkProducto.isSelected() && ProductoNormalizador.limpiar(txtProducto.getText()).isEmpty()) {
            return "Escribe o elige el producto.";
        }
        if (chkFecha.isSelected() && dpFecha.getValue() == null) {
            return "Escribe la fecha como dd/mm/aaaa.";
        }
        return null;
    }

    private CambioEnGrupo cambio() {
        boolean cat = chkCategoria.isSelected();
        LocalDate fecha = chkFecha.isSelected() ? dpFecha.getValue() : null;
        return new CambioEnGrupo(
                cat ? cmbCategoria.getValue().getId() : null,
                cat ? cmbSubcategoria.getValue().getId() : null,
                chkProducto.isSelected() ? txtProducto.getText() : null,
                fecha);
    }
}
