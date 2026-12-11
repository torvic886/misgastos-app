package com.misgastos.controller;

import com.misgastos.diagnostico.CodigoError;
import com.misgastos.util.AvisoExportacion;
import com.misgastos.util.NombreArchivo;
import com.misgastos.model.Gasto;
import com.misgastos.service.GastoService;
import javafx.beans.binding.Bindings;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.scene.control.cell.PropertyValueFactory;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.HorizontalAlignment;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.io.File;
import java.io.FileOutputStream;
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
import com.misgastos.service.diseno.HojaExcel;
import org.apache.poi.ss.util.CellRangeAddress;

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

    @Autowired
    private GastoService gastoService;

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
        configurarTabla();
        configurarFechasPorDefecto();
        cargarGastos();
        escucharCambiosDePeriodo();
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

        int eliminados = 0;
        int fallidos = 0;
        for (Gasto g : seleccionados) {
            try {
                gastoService.eliminarGasto(g.getId());
                eliminados++;
            } catch (Exception e) {
                fallidos++;
                log.error("No se pudo eliminar el gasto id={}", g.getId(), e);
            }
        }

        log.info("Eliminación múltiple terminada: {} enviados a la papelera, {} con error",
                eliminados, fallidos);

        if (fallidos == 0) {
            mostrarAlerta("Éxito",
                    eliminados == 1 ? "Gasto enviado a la papelera"
                                    : eliminados + " gastos enviados a la papelera",
                    Alert.AlertType.INFORMATION);
        } else {
            mostrarAlerta("Advertencia",
                    eliminados + " gastos enviados a la papelera, " + fallidos + " no se pudieron eliminar",
                    Alert.AlertType.WARNING);
        }

        recargarConservandoFiltros();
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

        try (Workbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet("Gastos");

            // Estilos
            CellStyle headerStyle = workbook.createCellStyle();
            Font headerFont = workbook.createFont();
            headerFont.setBold(true);
            headerFont.setFontHeightInPoints((short) 12);
            headerStyle.setFont(headerFont);
            headerStyle.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
            headerStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            headerStyle.setAlignment(HorizontalAlignment.CENTER);

            CellStyle numberStyle = workbook.createCellStyle();
            numberStyle.setDataFormat(workbook.createDataFormat().getFormat("#,##0"));

            CellStyle dateStyle = workbook.createCellStyle();
            dateStyle.setDataFormat(workbook.createDataFormat().getFormat("yyyy-mm-dd"));

            // Título del informe con filtro (si existe)
            Row titleRow = sheet.createRow(0);
            org.apache.poi.ss.usermodel.Cell titleCell = titleRow.createCell(0);
            String titulo = "HISTORIAL DE GASTOS - " + inicio + " a " + fin;
            if (filtro != null && !filtro.isEmpty()) {
                titulo += " | Filtro: \"" + filtro + "\"";
            }
            titleCell.setCellValue(titulo);
            CellStyle titleStyle = workbook.createCellStyle();
            Font titleFont = workbook.createFont();
            titleFont.setBold(true);
            titleFont.setFontHeightInPoints((short) 14);
            titleStyle.setFont(titleFont);
            titleCell.setCellStyle(titleStyle);

            // Fusionar celdas del título (8 columnas)
            sheet.addMergedRegion(new CellRangeAddress(0, 0, 0, 9));

            // Crear encabezados (fila 1, justo debajo del título)
            Row headerRow = sheet.createRow(1);
            String[] columnas = {"ID", "Fecha", "Hora", "Categoría", "Producto", "Cédula", "Nombre", "Cantidad", "Valor Unitario", "Valor Total"};

            for (int i = 0; i < columnas.length; i++) {
                org.apache.poi.ss.usermodel.Cell cell = headerRow.createCell(i);
                cell.setCellValue(columnas[i]);
                cell.setCellStyle(headerStyle);
            }

            // Llenar datos (comienza en fila 2)
            int rowNum = 2;
            BigDecimal totalGeneral = BigDecimal.ZERO;

            for (Gasto gasto : gastos) {
                Row row = sheet.createRow(rowNum++);

                row.createCell(0).setCellValue(gasto.getId());

                org.apache.poi.ss.usermodel.Cell fechaCell = row.createCell(1);
                fechaCell.setCellValue(gasto.getFecha().toString());
                fechaCell.setCellStyle(dateStyle);

                row.createCell(2).setCellValue(horaTexto(gasto));

                row.createCell(3).setCellValue(gasto.getCategoria().getNombre());
                row.createCell(4).setCellValue(gasto.getProducto());
                row.createCell(5).setCellValue(gasto.getCedula() == null ? "" : gasto.getCedula());
                row.createCell(6).setCellValue(gasto.getNombrePersona() == null ? "" : gasto.getNombrePersona());
                row.createCell(7).setCellValue(gasto.getCantidad());

                org.apache.poi.ss.usermodel.Cell valorUnitCell = row.createCell(8);
                valorUnitCell.setCellValue(gasto.getValorUnitario().doubleValue());
                valorUnitCell.setCellStyle(numberStyle);

                org.apache.poi.ss.usermodel.Cell valorTotalCell = row.createCell(9);
                valorTotalCell.setCellValue(gasto.getValorTotal().doubleValue());
                valorTotalCell.setCellStyle(numberStyle);

                totalGeneral = totalGeneral.add(gasto.getValorTotal());
            }

            // Fila de total (etiqueta en la columna 6, valor en la 7)
            Row totalRow = sheet.createRow(rowNum);
            org.apache.poi.ss.usermodel.Cell totalLabelCell = totalRow.createCell(8);
            totalLabelCell.setCellValue("TOTAL:");

            Font boldFont = workbook.createFont();
            boldFont.setBold(true);
            CellStyle boldStyle = workbook.createCellStyle();
            boldStyle.setFont(boldFont);
            boldStyle.setAlignment(HorizontalAlignment.RIGHT);
            totalLabelCell.setCellStyle(boldStyle);

            org.apache.poi.ss.usermodel.Cell totalValueCell = totalRow.createCell(9);
            totalValueCell.setCellValue(totalGeneral.doubleValue());
            CellStyle totalStyle = workbook.createCellStyle();
            totalStyle.cloneStyleFrom(numberStyle);
            totalStyle.setFont(boldFont);
            totalValueCell.setCellStyle(totalStyle);

            // Ajustar ancho de columnas
            for (int i = 0; i < columnas.length; i++) {
                sheet.autoSizeColumn(i);
            }
            // Carta, todo el ancho en una página (DEC-023)
            HojaExcel.configurarImpresion(sheet, columnas.length > 6);

            // Escribir archivo
            try (FileOutputStream fos = new FileOutputStream(archivo)) {
                workbook.write(fos);
            }

            log.info("Excel de gastos exportado: {} gastos", gastos.size());
        }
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