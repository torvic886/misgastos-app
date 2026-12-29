package com.misgastos.controller;

import com.misgastos.util.AvisosGasto;
import com.misgastos.diagnostico.CodigoError;
import com.misgastos.model.Categoria;
import com.misgastos.model.Gasto;
import com.misgastos.model.Subcategoria;
import com.misgastos.service.CategoriaService;
import com.misgastos.service.GastoService;
import javafx.fxml.FXML;
import javafx.geometry.Insets;
import javafx.scene.control.*;
import javafx.scene.control.cell.PropertyValueFactory;
import javafx.scene.layout.GridPane;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.stream.Collectors;
import com.misgastos.util.FiltroExcel;
import com.misgastos.util.SelectorFecha;

import lombok.extern.slf4j.Slf4j;
import javafx.beans.property.SimpleStringProperty;
import com.misgastos.util.Formatos;
import com.misgastos.util.Avisos;
import javafx.beans.binding.Bindings;
import javafx.beans.binding.BooleanBinding;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.KeyCode;
import javafx.scene.input.MouseButton;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.scene.control.cell.CheckBoxTableCell;
import java.util.HashMap;
import java.util.Map;

@Slf4j
@Component
public class BuscarEditarGastosController {

    @FXML private DatePicker dpFechaInicio;
    @FXML private DatePicker dpFechaFin;
    @FXML private TextField txtBuscarProducto;
    @FXML private Button btnBuscar;
    @FXML private Button btnLimpiar;
    @FXML private TableView<Gasto> tableGastos;
    @FXML private TableColumn<Gasto, Long> colId;
    @FXML private TableColumn<Gasto, LocalDate> colFecha;
    @FXML private TableColumn<Gasto, LocalTime> colHora;
    @FXML private TableColumn<Gasto, String> colCategoria;
    @FXML private TableColumn<Gasto, String> colSubcategoria;
    @FXML private TableColumn<Gasto, String> colProducto;
    @FXML private TableColumn<Gasto, Integer> colCantidad;
    @FXML private TableColumn<Gasto, BigDecimal> colValorUnitario;
    @FXML private TableColumn<Gasto, BigDecimal> colTotal;
    @FXML private TableColumn<Gasto, Void> colAcciones;
    @FXML private Label lblResultados;
    @FXML private Label lblTotalGastos;
    @FXML private TableColumn<Gasto, String> colUsuario;
    @FXML private TableColumn<Gasto, String> colCedula;
    @FXML private TableColumn<Gasto, String> colNombre;
    @FXML private Button btnEditar;
    @FXML private Button btnEliminar;
    @FXML private TableColumn<Gasto, Boolean> colMarca;
    @FXML private Label lblSeleccion;
    @FXML private Button btnCambiarGrupo;
    private FiltroExcel<Gasto> filtro;

    /** Casilla de cada gasto por id (DEC-074); se vacía en cada búsqueda nueva. */
    private final Map<Long, BooleanProperty> marcas = new HashMap<>();
    private final CheckBox chkTodos = new CheckBox();
    private boolean marcandoTodos = false;

    @Autowired private GastoService gastoService;
    @Autowired private AvisosGasto avisosGasto;
    @Autowired private com.misgastos.service.MaquinaService maquinaService;
    @Autowired private CategoriaService categoriaService;

    private List<Gasto> gastosActuales;

    // Formato para peso colombiano sin decimales
    private static final NumberFormat formatoCOP;

    static {
        formatoCOP = NumberFormat.getCurrencyInstance(new Locale("es", "CO"));
        formatoCOP.setMaximumFractionDigits(0);
        formatoCOP.setMinimumFractionDigits(0);
    }

    @FXML
    public void initialize() {
        configurarTabla();
        configurarFechas();
        habilitarCopiaDeCeldas();
        configurarAcciones();
        configurarMarcas();
        cargarGastosRecientes();
    }

    private void configurarFechas() {
    	SelectorFecha.configurar(dpFechaFin);
    	SelectorFecha.configurar(dpFechaInicio);
    	dpFechaFin.setValue(LocalDate.now());
        dpFechaInicio.setValue(LocalDate.now().minusMonths(1));
    }

    /**
     * Muestra en la tabla la lista indicada y actualiza el TOTAL de lo que se ve.
     */
    private void mostrarGastos(List<Gasto> gastos) {
        marcas.clear();
    	filtro.setDatos(gastos);
        actualizarSeleccion();
    }

    private void actualizarTotal(List<Gasto> gastos) {
        BigDecimal total = gastos.stream()
            .map(Gasto::getValorTotal)
            .filter(Objects::nonNull)
            .reduce(BigDecimal.ZERO, BigDecimal::add);
        lblTotalGastos.setText("TOTAL: " + formatoCOP.format(total));
        actualizarSeleccion();
    }

    // ==================== Cambio en grupo (DEC-074) ====================

    /** Columna de casillas, casilla del encabezado para marcar todos los visibles y botón del grupo. */
    private void configurarMarcas() {
        tableGastos.setEditable(true); // la casilla necesita la tabla editable; las demás columnas no editan
        colMarca.setEditable(true);
        colMarca.setCellValueFactory(c -> marca(c.getValue()));
        colMarca.setCellFactory(CheckBoxTableCell.forTableColumn(colMarca));
        chkTodos.setOnAction(e -> marcarVisibles(chkTodos.isSelected()));
        colMarca.setGraphic(chkTodos);
        btnCambiarGrupo.setOnAction(e -> abrirCambioEnGrupo());
        actualizarSeleccion();
    }

    private BooleanProperty marca(Gasto g) {
        return marcas.computeIfAbsent(g.getId(), id -> {
            BooleanProperty p = new SimpleBooleanProperty(false);
            p.addListener((o, antes, ahora) -> {
                if (!marcandoTodos) {
                    actualizarSeleccion();
                }
            });
            return p;
        });
    }

    private void marcarVisibles(boolean marcar) {
        marcandoTodos = true;
        try {
            tableGastos.getItems().forEach(g -> marca(g).set(marcar));
        } finally {
            marcandoTodos = false;
        }
        actualizarSeleccion();
    }

    /** Solo cuentan los marcados que se ven: lo que el filtro esconde no se cambia. */
    private List<Gasto> marcadosVisibles() {
        return tableGastos.getItems().stream()
                .filter(g -> marcas.containsKey(g.getId()) && marcas.get(g.getId()).get())
                .collect(Collectors.toList());
    }

    private void actualizarSeleccion() {
        if (lblSeleccion == null || btnCambiarGrupo == null) {
            return;
        }
        List<Gasto> marcados = marcadosVisibles();
        BigDecimal total = marcados.stream().map(Gasto::getValorTotal).filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        lblSeleccion.setText(marcados.size() + " seleccionados · " + formatoCOP.format(total));
        btnCambiarGrupo.setDisable(marcados.isEmpty());
        int visibles = tableGastos.getItems().size();
        chkTodos.setSelected(visibles > 0 && marcados.size() == visibles);
    }

    private void abrirCambioEnGrupo() {
        List<Gasto> marcados = marcadosVisibles();
        if (marcados.isEmpty()) {
            mostrarAlerta("Cambiar en grupo", "Marca al menos un gasto en la tabla.", Alert.AlertType.WARNING);
            return;
        }
        CambioGrupoGastosDialogo dialogo = new CambioGrupoGastosDialogo(marcados,
                categoriaService.listarCategorias(), categoriaService::listarSubcategoriasPorCategoria,
                gastoService.listarProductos());
        dialogo.mostrar(tableGastos.getScene()).ifPresent(r -> aplicarCambioEnGrupo(marcados, r));
    }

    private void aplicarCambioEnGrupo(List<Gasto> marcados, CambioGrupoGastosDialogo.Resultado r) {
        if (!Avisos.confirmar("Confirmar cambio en grupo", "¿Aplicar estos cambios?\n\n" + r.resumen())) {
            return;
        }
        try {
            int cambiados = gastoService.cambiarEnGrupo(
                    marcados.stream().map(Gasto::getId).collect(Collectors.toList()), r.cambio());
            log.info("Cambio en grupo aplicado: {} de {} gasto(s)", cambiados, marcados.size());
            mostrarAlerta("Cambio en grupo", cambiados == 0
                    ? "Los gastos ya tenían esos datos; no cambió nada."
                    : cambiados + " de " + marcados.size() + " gastos cambiados.", Alert.AlertType.INFORMATION);
            handleBuscar();
        } catch (IllegalArgumentException e) {
            mostrarAlerta("Cambio en grupo", e.getMessage(), Alert.AlertType.WARNING);
        } catch (Exception e) {
            log.error("No se pudo aplicar el cambio en grupo", e);
            mostrarAlerta("Error", "No se cambió ningún gasto: " + CodigoError.texto(e), Alert.AlertType.ERROR);
        }
    }

    private void habilitarCopiaDeCeldas() {
        tableGastos.setOnKeyPressed(event -> {
            if (event.isControlDown() && event.getCode() == KeyCode.C) {
                copiarCeldaSeleccionada();
            }
        });

        // Permitir doble clic para copiar
        tableGastos.setOnMouseClicked(event -> {
            if (event.getClickCount() == 2) {
                copiarCeldaSeleccionada();
            }
        });
    }
    
    /** Fila seleccionada (la tabla selecciona por celda). */
    private Gasto gastoSeleccionado() {
        var celdas = tableGastos.getSelectionModel().getSelectedCells();
        if (celdas.isEmpty()) {
            return null;
        }
        int fila = celdas.get(0).getRow();
        if (fila < 0 || fila >= tableGastos.getItems().size()) {
            return null;
        }
        return tableGastos.getItems().get(fila);
    }

    private void configurarAcciones() {
        // Botones activos solo si hay una fila seleccionada
        BooleanBinding sinSeleccion = Bindings.createBooleanBinding(
                () -> gastoSeleccionado() == null,
                tableGastos.getSelectionModel().getSelectedCells());
        btnEditar.disableProperty().bind(sinSeleccion);
        btnEliminar.disableProperty().bind(sinSeleccion);

        btnEditar.setOnAction(e -> {
            Gasto g = gastoSeleccionado();
            if (g != null) {
                log.debug("Editar gasto desde boton, id={}", g.getId());
                abrirDialogoEditar(g);
            }
        });
        btnEliminar.setOnAction(e -> {
            Gasto g = gastoSeleccionado();
            if (g != null) {
                log.debug("Eliminar gasto desde boton, id={}", g.getId());
                confirmarEliminar(g);
            }
        });

        // Doble clic = editar; clic derecho = menu contextual
        tableGastos.setRowFactory(tv -> {
            TableRow<Gasto> fila = new TableRow<>();

            MenuItem miEditar = new MenuItem("Editar");
            miEditar.setOnAction(e -> {
                if (!fila.isEmpty()) {
                    abrirDialogoEditar(fila.getItem());
                }
            });
            MenuItem miEliminar = new MenuItem("Eliminar");
            miEliminar.setOnAction(e -> {
                if (!fila.isEmpty()) {
                    confirmarEliminar(fila.getItem());
                }
            });
            MenuItem miCopiar = new MenuItem("Copiar celda");
            miCopiar.setOnAction(e -> copiarCeldaSeleccionada());

            ContextMenu menu = new ContextMenu(miEditar, miEliminar, new SeparatorMenuItem(), miCopiar);
            fila.contextMenuProperty().bind(
                    Bindings.when(fila.emptyProperty())
                            .then((ContextMenu) null)
                            .otherwise(menu));

            fila.setOnMouseClicked(e -> {
                if (e.getButton() == MouseButton.PRIMARY
                        && e.getClickCount() == 2 && !fila.isEmpty()) {
                    log.debug("Editar gasto con doble clic, id={}", fila.getItem().getId());
                    abrirDialogoEditar(fila.getItem());
                }
            });
            return fila;
        });
    }

    @SuppressWarnings("unchecked")
    private void copiarCeldaSeleccionada() {
        TablePosition<Gasto, ?> pos = tableGastos.getFocusModel().getFocusedCell();
        if (pos != null) {
            Object cell = pos.getTableColumn().getCellData(pos.getRow());
            if (cell != null) {
                String texto = cell.toString();

                // Si es un BigDecimal, aplicar formato
                if (cell instanceof BigDecimal) {
                    texto = formatoCOP.format((BigDecimal) cell);
                }

                Clipboard clipboard = Clipboard.getSystemClipboard();
                ClipboardContent content = new ClipboardContent();
                content.putString(texto);
                clipboard.setContent(content);

                // Feedback visual
                log.debug("Celda copiada al portapapeles");
            }
        }
    }

    private void configurarTabla() {
        // Habilitar selección por celda en lugar de por fila
        tableGastos.getSelectionModel().setCellSelectionEnabled(true);
        tableGastos.setEditable(false);

        colId.setCellValueFactory(new PropertyValueFactory<>("id"));
        colFecha.setCellValueFactory(new PropertyValueFactory<>("fecha"));

        colHora.setCellValueFactory(new PropertyValueFactory<>("hora"));
        colHora.setCellFactory(column -> new TableCell<Gasto, LocalTime>() {
            @Override
            protected void updateItem(LocalTime time, boolean empty) {
                super.updateItem(time, empty);
                if (empty || time == null) {
                    setText(null);
                } else {
                    setText(time.format(DateTimeFormatter.ofPattern("HH:mm:ss")));
                }
            }
        });

        colCategoria.setCellValueFactory(cellData ->
            new SimpleStringProperty(
                cellData.getValue().getCategoria().getNombre()
            )
        );

        colSubcategoria.setCellValueFactory(cellData ->
            new SimpleStringProperty(
                cellData.getValue().getSubcategoria().getNombre()
            )
        );

        colProducto.setCellValueFactory(new PropertyValueFactory<>("producto"));
        colCantidad.setCellValueFactory(new PropertyValueFactory<>("cantidad"));

        // FORMATO PESO COLOMBIANO PARA VALOR UNITARIO
        colValorUnitario.setCellValueFactory(new PropertyValueFactory<>("valorUnitario"));
        colValorUnitario.setCellFactory(column -> new TableCell<Gasto, BigDecimal>() {
            @Override
            protected void updateItem(BigDecimal valor, boolean empty) {
                super.updateItem(valor, empty);
                if (empty || valor == null) {
                    setText(null);
                } else {
                    setText(formatoCOP.format(valor));
                }
            }
        });

        // FORMATO PESO COLOMBIANO PARA TOTAL
        colTotal.setCellValueFactory(new PropertyValueFactory<>("valorTotal"));
        colTotal.setCellFactory(column -> new TableCell<Gasto, BigDecimal>() {
            @Override
            protected void updateItem(BigDecimal valor, boolean empty) {
                super.updateItem(valor, empty);
                if (empty || valor == null) {
                    setText(null);
                } else {
                    setText(formatoCOP.format(valor));
                }
            }
        });

       
        
        colUsuario.setCellValueFactory(c -> new SimpleStringProperty(
        	    c.getValue().getUsuario() == null ? "" : c.getValue().getUsuario().getUsername()));

        colCedula.setCellValueFactory(c -> new SimpleStringProperty(
        	    c.getValue().getCedula() == null ? "" : c.getValue().getCedula()));
        colNombre.setCellValueFactory(c -> new SimpleStringProperty(
        	    c.getValue().getNombrePersona() == null ? "" : c.getValue().getNombrePersona()));
        
        	filtro = new FiltroExcel<>(tableGastos, this::actualizarTotal);
        	filtro.agregar(colId, "ID", g -> String.valueOf(g.getId()));
        	filtro.agregar(colFecha, "Fecha", g -> String.valueOf(g.getFecha()));
        	filtro.agregar(colHora, "Hora", g -> {
        	    String h = g.getHora() == null ? "" : g.getHora().toString();
        	    return h.length() > 5 ? h.substring(0, 5) : h;
        	});
        	filtro.agregar(colUsuario, "Registrado por",
        	    g -> g.getUsuario() == null ? "" : g.getUsuario().getUsername());
        	filtro.agregar(colCategoria, "Categoría", g -> g.getCategoria().getNombre());
        	filtro.agregar(colSubcategoria, "Subcategoría", g -> g.getSubcategoria().getNombre());
        	filtro.agregar(colProducto, "Producto", Gasto::getProducto);
        	filtro.agregar(colCedula, "Cédula", g -> g.getCedula() == null ? "" : g.getCedula());
        	filtro.agregar(colNombre, "Nombre", g -> g.getNombrePersona() == null ? "" : g.getNombrePersona());
        	filtro.agregar(colCantidad, "Cant.", g -> String.valueOf(g.getCantidad()));
        	filtro.agregar(colValorUnitario, "Valor Unit.",
        	    g -> g.getValorUnitario() == null ? "" : formatoCOP.format(g.getValorUnitario()));
        	filtro.agregar(colTotal, "Total",
        	    g -> g.getValorTotal() == null ? "" : formatoCOP.format(g.getValorTotal()));
        
    }

    @FXML
    public void handleBuscar() {
        LocalDate inicio = dpFechaInicio.getValue();
        LocalDate fin = dpFechaFin.getValue();

        if (inicio == null || fin == null) {
            mostrarAlerta("Validación", "Seleccione ambas fechas", Alert.AlertType.WARNING);
            return;
        }

        if (inicio.isAfter(fin)) {
            mostrarAlerta("Validación", "La fecha de inicio no puede ser posterior a la fecha fin", Alert.AlertType.WARNING);
            return;
        }

        gastosActuales = gastoService.buscarTodosPorPeriodo(inicio, fin);
        mostrarGastos(gastosActuales);

        lblResultados.setText(gastosActuales.size() + " gasto(s) encontrado(s)");
        txtBuscarProducto.clear();
    }

    @FXML
    public void handleBuscarProducto() {
        String textoBusqueda = txtBuscarProducto.getText();

        if (textoBusqueda == null || textoBusqueda.trim().isEmpty()) {
            mostrarAlerta("Validación", "Ingrese un texto para buscar", Alert.AlertType.WARNING);
            return;
        }

        LocalDate inicio = dpFechaInicio.getValue();
        LocalDate fin = dpFechaFin.getValue();

        if (inicio == null || fin == null) {
            mostrarAlerta("Validación", "Seleccione ambas fechas", Alert.AlertType.WARNING);
            return;
        }

        if (inicio.isAfter(fin)) {
            mostrarAlerta("Validación", "La fecha de inicio no puede ser posterior a la fecha fin", Alert.AlertType.WARNING);
            return;
        }

        List<Gasto> todosLosGastos = gastoService.buscarTodosPorPeriodo(inicio, fin);
        gastosActuales = todosLosGastos.stream()
            .filter(gasto -> gasto.getProducto().toLowerCase().contains(textoBusqueda.toLowerCase()))
            .collect(Collectors.toList());

        mostrarGastos(gastosActuales);
        lblResultados.setText(gastosActuales.size() + " gasto(s) encontrado(s) con '" + textoBusqueda + "'");
    }

    @FXML
    public void handleLimpiarBusqueda() {
        txtBuscarProducto.clear();
        handleBuscar();
    }

    @FXML
    public void handleLimpiar() {
        dpFechaInicio.setValue(LocalDate.now().minusMonths(1));
        dpFechaFin.setValue(LocalDate.now());
        txtBuscarProducto.clear();
        cargarGastosRecientes();
    }

    private void cargarGastosRecientes() {
        LocalDate inicio = LocalDate.now().minusMonths(1);
        LocalDate fin = LocalDate.now();
        gastosActuales = gastoService.buscarTodosPorPeriodo(inicio, fin);
        mostrarGastos(gastosActuales);
        lblResultados.setText(gastosActuales.size() + " gasto(s) en el último mes");
    }

    private void abrirDialogoEditar(Gasto gasto) {
        Dialog<Gasto> dialog = new Dialog<>();
        dialog.setTitle("✏️ Editar Gasto");
        dialog.setHeaderText("Editar gasto #" + gasto.getId());

        ButtonType btnGuardar = new ButtonType("💾 Guardar", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(btnGuardar, ButtonType.CANCEL);

        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(10);
        grid.setPadding(new Insets(20));

        DatePicker dpFecha = new DatePicker();
        SelectorFecha.configurar(dpFecha);
        dpFecha.setValue(gasto.getFecha());
        TextField txtHora = new TextField(gasto.getHora().format(Formatos.HORA));

        ComboBox<Categoria> cmbCategoria = new ComboBox<>();
        cmbCategoria.getItems().setAll(categoriaService.listarCategorias());
        cmbCategoria.setValue(gasto.getCategoria());

        ComboBox<Subcategoria> cmbSubcategoria = new ComboBox<>();
        cmbSubcategoria.getItems().setAll(
            categoriaService.listarSubcategoriasPorCategoria(gasto.getCategoria().getId())
        );
        cmbSubcategoria.setValue(gasto.getSubcategoria());

        TextField txtProducto = new TextField(gasto.getProducto());
        TextField txtCantidad = new TextField(String.valueOf(gasto.getCantidad()));
        TextField txtValorUnitario = new TextField(gasto.getValorUnitario().toString());
        TextField txtValorTotal = new TextField(formatoCOP.format(gasto.getValorTotal()));
        txtValorTotal.setEditable(false);
        txtValorTotal.setStyle("-fx-background-color: #f3f4f6;");

        TextArea txtNotas = new TextArea(gasto.getNotas());
        txtNotas.setPrefRowCount(3);

        cmbCategoria.setOnAction(e -> {
            Categoria selected = cmbCategoria.getValue();
            if (selected != null) {
                cmbSubcategoria.getItems().setAll(
                    categoriaService.listarSubcategoriasPorCategoria(selected.getId())
                );
            }
        });

        Runnable calcularTotal = () -> {
            try {
                int cantidad = Integer.parseInt(txtCantidad.getText());
                BigDecimal valorUnit = new BigDecimal(txtValorUnitario.getText());
                BigDecimal total = valorUnit.multiply(BigDecimal.valueOf(cantidad));
                txtValorTotal.setText(formatoCOP.format(total));
            } catch (Exception e) {
            	log.debug("Cantidad o valor incompletos en la edición; el total queda en 0");
            	txtValorTotal.setText(formatoCOP.format(0));
            }
        };

        txtCantidad.textProperty().addListener((obs, old, newVal) -> calcularTotal.run());
        txtValorUnitario.textProperty().addListener((obs, old, newVal) -> calcularTotal.run());

        int row = 0;
        grid.add(new Label("Fecha:"), 0, row);
        grid.add(dpFecha, 1, row++);

        grid.add(new Label("Hora (HH:mm):"), 0, row);
        grid.add(txtHora, 1, row++);

        grid.add(new Label("Categoría:"), 0, row);
        grid.add(cmbCategoria, 1, row++);

        grid.add(new Label("Subcategoría:"), 0, row);
        grid.add(cmbSubcategoria, 1, row++);

        grid.add(new Label("Producto:"), 0, row);
        grid.add(txtProducto, 1, row++);

        grid.add(new Label("Cantidad:"), 0, row);
        grid.add(txtCantidad, 1, row++);

        grid.add(new Label("Valor Unitario:"), 0, row);
        grid.add(txtValorUnitario, 1, row++);

        grid.add(new Label("Valor Total:"), 0, row);
        grid.add(txtValorTotal, 1, row++);

        grid.add(new Label("Notas:"), 0, row);
        grid.add(txtNotas, 1, row++);

        // Máquina a la que se carga el gasto (DEC-058); la primera opción deja el gasto general
        ComboBox<com.misgastos.model.Maquina> cmbMaquina = new ComboBox<>();
        cmbMaquina.setMaxWidth(Double.MAX_VALUE);
        java.util.List<com.misgastos.model.Maquina> opciones = new java.util.ArrayList<>();
        opciones.add(null);
        java.util.List<com.misgastos.model.Maquina> activas = new java.util.ArrayList<>(maquinaService.listarActivas());
        activas.sort(java.util.Comparator.comparing(com.misgastos.model.Maquina::getCodigo));
        opciones.addAll(activas);
        if (gasto.getMaquina() != null && activas.stream().noneMatch(m -> m.getId().equals(gasto.getMaquina().getId()))) {
            opciones.add(gasto.getMaquina());
        }
        cmbMaquina.getItems().setAll(opciones);
        cmbMaquina.setConverter(new javafx.util.StringConverter<>() {
            @Override
            public String toString(com.misgastos.model.Maquina m) {
                return m == null ? "Gasto general del casino"
                        : m.getCodigo() + (m.getNombre() == null || m.getNombre().isBlank() ? "" : " · " + m.getNombre());
            }

            @Override
            public com.misgastos.model.Maquina fromString(String s) {
                return null;
            }
        });
        cmbMaquina.setValue(gasto.getMaquina() == null ? null : opciones.stream()
                .filter(m -> m != null && m.getId().equals(gasto.getMaquina().getId())).findFirst().orElse(null));
        grid.add(new Label("Máquina:"), 0, row);
        grid.add(cmbMaquina, 1, row++);

        dialog.getDialogPane().setContent(grid);

        dialog.setResultConverter(dialogButton -> {
            if (dialogButton == btnGuardar) {
                try {
                    LocalTime hora = LocalTime.parse(txtHora.getText(), Formatos.HORA);

                    gastoService.actualizarGasto(
                        gasto.getId(),
                        cmbCategoria.getValue().getId(),
                        cmbSubcategoria.getValue().getId(),
                        txtProducto.getText(),
                        Integer.parseInt(txtCantidad.getText()),
                        new BigDecimal(txtValorUnitario.getText()),
                        txtNotas.getText(),
                        dpFecha.getValue(),
                        hora
                    );
                    gastoService.asignarMaquina(gasto.getId(),
                            cmbMaquina.getValue() == null ? null : cmbMaquina.getValue().getId());
                   
                    
                    return gasto;
                } catch (Exception e) {
                	log.error("No se pudo actualizar el gasto", e);
                	mostrarAlerta("Error", "Error al guardar: " + CodigoError.texto(e), Alert.AlertType.ERROR);
                    return null;
                }
            }
            return null;
        });

        dialog.showAndWait().ifPresent(gastoActualizado -> {
            handleBuscar();
            avisosGasto.actualizado();
        });
    }

    private void confirmarEliminar(Gasto gasto) {
        Alert confirmacion = new Alert(Alert.AlertType.CONFIRMATION);
        confirmacion.setTitle("Confirmar eliminación");
        confirmacion.setHeaderText("¿Eliminar este gasto?");
        confirmacion.setContentText(
            "Producto: " + gasto.getProducto() + "\n" +
            "Valor: " + formatoCOP.format(gasto.getValorTotal()) + "\n" +
            "Fecha: " + gasto.getFecha()
        );

        confirmacion.showAndWait().ifPresent(response -> {
            if (response == ButtonType.OK) {
                gastoService.eliminarGasto(gasto.getId());

                handleBuscar();
                avisosGasto.eliminados(List.of(gasto), this::handleBuscar);
            }
        });
    }

    private void mostrarAlerta(String titulo, String mensaje, Alert.AlertType tipo) {
        Avisos.mostrar(tipo, titulo, mensaje);
    }
}