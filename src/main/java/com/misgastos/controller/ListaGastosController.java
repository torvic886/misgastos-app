package com.misgastos.controller;

import com.misgastos.util.AvisosGasto;
import com.misgastos.diagnostico.CodigoError;
import com.misgastos.util.AvisoExportacion;
import com.misgastos.util.NombreArchivo;
import com.misgastos.model.Gasto;
import com.misgastos.service.GastoService;
import com.misgastos.service.ListaGastosExcelService;
import javafx.beans.binding.Bindings;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.scene.control.cell.PropertyValueFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.io.File;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import lombok.extern.slf4j.Slf4j;
import com.misgastos.util.FiltroExcel;
import com.misgastos.util.GastoDialogos;
import com.misgastos.util.SelectorFecha;

import javafx.scene.control.SelectionMode;
import java.util.ArrayList;

@Slf4j
@Component
public class ListaGastosController {

    @FXML
    private TableView<Gasto> tableGastos;

    @FXML
    private TableColumn<Gasto, Long> colId;

    @FXML
    private TableColumn<Gasto, LocalDate> colFecha;

    @FXML
    private TableColumn<Gasto, String> colHora;

    @FXML
    private TableColumn<Gasto, String> colCategoria;

    @FXML
    private TableColumn<Gasto, String> colProducto;

    @FXML
    private TableColumn<Gasto, Integer> colCantidad;

    @FXML
    private TableColumn<Gasto, BigDecimal> colValorUnitario;

    @FXML
    private TableColumn<Gasto, BigDecimal> colValorTotal;

    @FXML private TableColumn<Gasto, String> colCedula;
    @FXML private TableColumn<Gasto, String> colNombre;
    
    @FXML
    private TextField txtBuscar;

    @FXML
    private DatePicker dpFechaInicio;

    @FXML
    private DatePicker dpFechaFin;

    @FXML
    private Label lblTotalGastos;
    
    @FXML private TableColumn<Gasto, String> colUsuario;
    private FiltroExcel<Gasto> filtro;

    @FXML
    private Button btnEliminar;

    @Autowired
    private GastoService gastoService;
    @Autowired private AvisosGasto avisosGasto;

    @Autowired
    private ListaGastosExcelService listaGastosExcelService;

    @Autowired
    private GastoDialogos gastoDialogos;

    // Editar y eliminar con clic derecho: solo si el dashboard lo permite (administradores)
    private final BooleanProperty edicionPermitida = new SimpleBooleanProperty(false);

    public void setEdicionPermitida(boolean permitida) {
        edicionPermitida.set(permitida);
    }

    private ObservableList<Gasto> listaGastos;

    // Formato de pesos colombianos
    private static final NumberFormat formatoPesos = NumberFormat.getInstance(new Locale("es", "CO"));

    static {
        formatoPesos.setMinimumFractionDigits(0);
        formatoPesos.setMaximumFractionDigits(0);
    }

    @FXML
    public void initialize() {
        configurarBotonEliminar();
        configurarTabla();
        configurarFechasPorDefecto();
        cargarGastos();
        escucharCambiosDePeriodo();
    }

    /** «Eliminar» sigue la misma regla que el clic derecho: solo administradores (DEC-075). */
    private void configurarBotonEliminar() {
        btnEliminar.visibleProperty().bind(edicionPermitida);
        btnEliminar.managedProperty().bind(edicionPermitida);
    }

    private void escucharCambiosDePeriodo() {
        // La tabla muestra solo el periodo Desde–Hasta: al cambiar una fecha se recarga (DEC-037)
        dpFechaInicio.valueProperty().addListener((obs, antes, ahora) -> alCambiarPeriodo());
        dpFechaFin.valueProperty().addListener((obs, antes, ahora) -> alCambiarPeriodo());
    }

    private void configurarFechasPorDefecto() {
        LocalDate hoy = LocalDate.now();
        SelectorFecha.configurar(dpFechaInicio);
        SelectorFecha.configurar(dpFechaFin);
        dpFechaInicio.setValue(hoy.withDayOfMonth(1)); // Primer día del mes actual
        dpFechaFin.setValue(hoy);
    }

    /**
     * Revisa el periodo elegido. Devuelve null si es válido o el mensaje que se muestra
     * al usuario si falta una fecha o Desde es posterior a Hasta.
     */
    static String errorPeriodo(LocalDate inicio, LocalDate fin) {
        if (inicio == null || fin == null) {
            return "Por favor seleccione ambas fechas";
        }
        if (inicio.isAfter(fin)) {
            return "La fecha de inicio debe ser anterior a la fecha fin";
        }
        return null;
    }

    private void alCambiarPeriodo() {
        String error = errorPeriodo(dpFechaInicio.getValue(), dpFechaFin.getValue());
        if (error != null) {
            log.debug("Periodo del historial no válido; la tabla se deja como estaba");
            mostrarAlerta("Validación", error, Alert.AlertType.WARNING);
            return;
        }
        recargarConservandoFiltros();
    }

    /**
     * Gastos del periodo Desde–Hasta, en el mismo orden que antes (por ID).
     * Con un periodo no válido devuelve los que ya se muestran.
     */
    private List<Gasto> gastosDelPeriodo() {
        LocalDate inicio = dpFechaInicio.getValue();
        LocalDate fin = dpFechaFin.getValue();
        if (errorPeriodo(inicio, fin) != null) {
            return listaGastos == null ? List.of() : new ArrayList<>(listaGastos);
        }
        List<Gasto> gastos = new ArrayList<>(gastoService.listarPorPeriodo(inicio, fin));
        gastos.sort(Comparator.comparing(Gasto::getId));
        return gastos;
    }

    /**
     * Devuelve la hora del gasto como texto (vacío si no tiene).
     */
    private String horaTexto(Gasto gasto) {
        Object hora = gasto.getHora();
        return hora == null ? "" : hora.toString();
    }

    private void configurarTabla() {
        colId.setCellValueFactory(new PropertyValueFactory<>("id"));
        colFecha.setCellValueFactory(new PropertyValueFactory<>("fecha"));
        colHora.setCellValueFactory(cellData ->
            new SimpleStringProperty(horaTexto(cellData.getValue()))
        );
        colCategoria.setCellValueFactory(cellData ->
            new SimpleStringProperty(
                cellData.getValue().getCategoria().getNombre()
            )
        );
        colProducto.setCellValueFactory(new PropertyValueFactory<>("producto"));
        colCantidad.setCellValueFactory(new PropertyValueFactory<>("cantidad"));

        // Configurar formato de pesos colombianos para Valor Unitario
        colValorUnitario.setCellValueFactory(new PropertyValueFactory<>("valorUnitario"));
        colValorUnitario.setCellFactory(col -> new TableCell<Gasto, BigDecimal>() {
            @Override
            protected void updateItem(BigDecimal valor, boolean empty) {
                super.updateItem(valor, empty);
                if (empty || valor == null) {
                    setText(null);
                } else {
                    setText("$" + formatoPesos.format(valor));
                }
            }
        });

        // Configurar formato de pesos colombianos para Valor Total
        colValorTotal.setCellValueFactory(new PropertyValueFactory<>("valorTotal"));
        colValorTotal.setCellFactory(col -> new TableCell<Gasto, BigDecimal>() {
            @Override
            protected void updateItem(BigDecimal valor, boolean empty) {
                super.updateItem(valor, empty);
                if (empty || valor == null) {
                    setText(null);
                } else {
                    setText("$" + formatoPesos.format(valor));
                }
            }
        });
        
        colUsuario.setCellValueFactory(c -> new SimpleStringProperty(
        	    c.getValue().getUsuario() == null ? "" : c.getValue().getUsuario().getUsername()));

        	filtro = new FiltroExcel<>(tableGastos, this::actualizarTotal);
        	filtro.agregar(colId, "ID", g -> String.valueOf(g.getId()));
        	filtro.agregar(colFecha, "Fecha", g -> String.valueOf(g.getFecha()));
        	filtro.agregar(colHora, "Hora", g -> {
        	    String h = horaTexto(g);
        	    return h.length() > 5 ? h.substring(0, 5) : h;
        	});
        	filtro.agregar(colUsuario, "Registrado por",
        	    g -> g.getUsuario() == null ? "" : g.getUsuario().getUsername());
        	filtro.agregar(colCategoria, "Categoría", g -> g.getCategoria().getNombre());
        	filtro.agregar(colProducto, "Producto", Gasto::getProducto);
        	filtro.agregar(colCedula, "Cédula", g -> g.getCedula() == null ? "" : g.getCedula());
        	filtro.agregar(colNombre, "Nombre", g -> g.getNombrePersona() == null ? "" : g.getNombrePersona());
        	filtro.agregar(colCantidad, "Cantidad", g -> String.valueOf(g.getCantidad()));
        	filtro.agregar(colValorUnitario, "Valor Unit.",
        	    g -> g.getValorUnitario() == null ? "" : "$" + formatoPesos.format(g.getValorUnitario()));
        	filtro.agregar(colValorTotal, "Total",
        	    g -> g.getValorTotal() == null ? "" : "$" + formatoPesos.format(g.getValorTotal()));
        
        	colCedula.setCellValueFactory(c -> new SimpleStringProperty(
        		    c.getValue().getCedula() == null ? "" : c.getValue().getCedula()));
        		colNombre.setCellValueFactory(c -> new SimpleStringProperty(
        		    c.getValue().getNombrePersona() == null ? "" : c.getValue().getNombrePersona()));
               
        		tableGastos.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);

        configurarMenuContextual();
    }

    /**
     * Clic derecho sobre una fila: Editar o Eliminar, igual que en Buscar y Editar
     * (solo para quien tenga permitida la edición).
     * Eliminar respeta la selección múltiple: si la fila no estaba seleccionada,
     * se elimina solo esa; si lo estaba, se eliminan todas las seleccionadas.
     */
    private void configurarMenuContextual() {
        tableGastos.setRowFactory(tv -> {
            TableRow<Gasto> fila = new TableRow<>();

            MenuItem miEditar = new MenuItem("Editar");
            miEditar.setOnAction(e -> {
                if (!fila.isEmpty()) {
                    log.debug("Editar gasto desde el historial, id={}", fila.getItem().getId());
                    gastoDialogos.editar(fila.getItem(), this::recargarConservandoFiltros);
                }
            });

            MenuItem miEliminar = new MenuItem("Eliminar");
            miEliminar.setOnAction(e -> {
                if (fila.isEmpty()) {
                    return;
                }
                if (!tableGastos.getSelectionModel().getSelectedItems().contains(fila.getItem())) {
                    tableGastos.getSelectionModel().clearSelection();
                    tableGastos.getSelectionModel().select(fila.getItem());
                }
                log.debug("Eliminar desde el historial con clic derecho ({} seleccionado(s))",
                        tableGastos.getSelectionModel().getSelectedItems().size());
                handleEliminar();
            });

            ContextMenu menu = new ContextMenu(miEditar, miEliminar);
            fila.contextMenuProperty().bind(
                    Bindings.when(fila.emptyProperty().or(edicionPermitida.not()))
                            .then((ContextMenu) null)
                            .otherwise(menu));
            return fila;
        });
    }

    private void cargarGastos() {
        List<Gasto> gastos = gastosDelPeriodo();
        listaGastos = FXCollections.observableArrayList(gastos);
        filtro.setDatos(gastos);

        log.debug("Gastos cargados: {}", gastos.size());
    }
    
    /**
     * Recarga los gastos desde la base de datos conservando el texto de búsqueda
     * y los filtros de columna que estén activos.
     */
    private void recargarConservandoFiltros() {
        List<Gasto> gastos = gastosDelPeriodo();
        listaGastos = FXCollections.observableArrayList(gastos);

        String busqueda = txtBuscar.getText() == null ? "" : txtBuscar.getText().toLowerCase();
        List<Gasto> base = busqueda.isEmpty()
                ? gastos
                : gastos.stream().filter(g -> coincideBusqueda(g, busqueda)).toList();

        filtro.actualizarDatos(base);
        log.debug("Gastos recargados conservando filtros: {} cargados, {} tras la búsqueda",
                gastos.size(), base.size());
    }

    /**
     * Suma el valor total de los gastos que se están mostrando en la tabla.
     */
    private void actualizarTotal(List<Gasto> gastos) {
        BigDecimal total = gastos.stream()
            .map(Gasto::getValorTotal)
            .filter(Objects::nonNull)
            .reduce(BigDecimal.ZERO, BigDecimal::add);
        lblTotalGastos.setText("TOTAL: $" + formatoPesos.format(total));
    }

    @FXML
    public void handleBuscar() {
        String busqueda = txtBuscar.getText().toLowerCase();
        if (busqueda.isEmpty()) {
            cargarGastos();
            return;
        }

        List<Gasto> gastosFiltrados = listaGastos.stream()
        		.filter(g -> coincideBusqueda(g, busqueda))
            .toList();

        filtro.setDatos(gastosFiltrados);
    }

    @FXML
    public void handleEliminar() {
        List<Gasto> seleccionados = new ArrayList<>(tableGastos.getSelectionModel().getSelectedItems());

        if (seleccionados.isEmpty()) {
            mostrarAlerta("Advertencia", "Seleccione uno o más gastos para eliminar", Alert.AlertType.WARNING);
            return;
        }

        Alert confirmacion = new Alert(Alert.AlertType.CONFIRMATION);
        confirmacion.setTitle("Confirmar eliminación");
        confirmacion.setHeaderText(null);
        confirmacion.setContentText(seleccionados.size() == 1
                ? "¿Está seguro de eliminar este gasto?"
                : "¿Está seguro de eliminar los " + seleccionados.size() + " gastos seleccionados?");

        if (confirmacion.showAndWait().orElse(ButtonType.CANCEL) != ButtonType.OK) {
            log.debug("Eliminación de {} gasto(s) cancelada por el usuario", seleccionados.size());
            return;
        }

        List<Gasto> enviados = new ArrayList<>();
        int fallidos = 0;
        for (Gasto g : seleccionados) {
            try {
                gastoService.eliminarGasto(g.getId());
                enviados.add(g);
            } catch (Exception e) {
                fallidos++;
                log.error("No se pudo eliminar el gasto id={}", g.getId(), e);
            }
        }

        log.info("Eliminación múltiple terminada: {} enviados a la papelera, {} con error",
                enviados.size(), fallidos);

        if (fallidos > 0) {
            mostrarAlerta("Advertencia",
                    enviados.size() + " gastos enviados a la papelera, " + fallidos + " no se pudieron eliminar",
                    Alert.AlertType.WARNING);
        }

        recargarConservandoFiltros();
        if (fallidos == 0) {
            avisosGasto.eliminados(enviados, this::recargarConservandoFiltros);
        }
    }

    @FXML
    public void handleRefrescar() {
        cargarGastos();
        txtBuscar.clear();
    }

    @FXML
    public void handleExportarExcel() {
        LocalDate fechaInicio = dpFechaInicio.getValue();
        LocalDate fechaFin = dpFechaFin.getValue();

        String error = errorPeriodo(fechaInicio, fechaFin);
        if (error != null) {
            mostrarAlerta("Validación", error, Alert.AlertType.WARNING);
            return;
        }

        try {
            String busqueda = txtBuscar.getText().trim();
            String periodo = NombreArchivo.periodo(fechaInicio, fechaFin);
            File archivo = NombreArchivo.elegir(tableGastos.getScene().getWindow(), "Exportar gastos a Excel",
                    NombreArchivo.armar("Gastos", busqueda.length() > 40 ? busqueda.substring(0, 40) : busqueda, periodo),
                    "xlsx");
            if (archivo != null) {
                exportarGastosExcel(fechaInicio, fechaFin, busqueda, archivo);
                AvisoExportacion.mostrar(tableGastos.getScene().getWindow(), "Gastos exportados",
                        "Lista de gastos  ·  Excel  ·  " + periodo
                                + (busqueda.isEmpty() ? "" : "  ·  filtro «" + busqueda + "»"),
                        archivo);
            }
        } catch (Exception e) {
        	log.error("No se pudo exportar la lista de gastos a Excel", e);
            mostrarAlerta("Error",
                "No se pudo exportar el archivo:\n" + CodigoError.texto(e),
                Alert.AlertType.ERROR);
        }
    }

    private void exportarGastosExcel(LocalDate inicio, LocalDate fin, String filtro, File archivo) throws Exception {
        // Obtener gastos del período
        List<Gasto> gastos = gastoService.listarPorPeriodo(inicio, fin);

        // Aplicar filtro de búsqueda si existe
        if (filtro != null && !filtro.isEmpty()) {
            String busqueda = filtro.toLowerCase();
            gastos = gastos.stream()
                .filter(g -> g.getProducto().toLowerCase().contains(busqueda) ||
                            g.getCategoria().getNombre().toLowerCase().contains(busqueda))
                .toList();
        }

        // Diseño común de la app (franja, título, resumen, encabezado, filas alternas y total)
        listaGastosExcelService.guardar(gastos, inicio, fin, filtro, archivo.getAbsolutePath());
    }

    private void mostrarAlerta(String titulo, String mensaje, Alert.AlertType tipo) {
        Alert alert = new Alert(tipo);
        alert.setTitle(titulo);
        alert.setHeaderText(null);
        alert.setContentText(mensaje);
        alert.showAndWait();
    }
    
    private boolean coincideBusqueda(Gasto g, String busqueda) {
        return contiene(g.getProducto(), busqueda)
            || contiene(g.getCategoria().getNombre(), busqueda)
            || contiene(g.getCedula(), busqueda)
            || contiene(g.getNombrePersona(), busqueda);
    }

    private boolean contiene(String texto, String busqueda) {
        return texto != null && texto.toLowerCase().contains(busqueda);
    }
    
}