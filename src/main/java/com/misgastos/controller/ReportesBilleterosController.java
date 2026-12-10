package com.misgastos.controller;

import com.misgastos.diagnostico.CodigoError;
import com.misgastos.util.AvisoExportacion;
import com.misgastos.util.NombreArchivo;
import com.misgastos.service.ReporteBilleteroService;
import com.misgastos.util.CopiarTabla;
import com.misgastos.util.SelectorFecha;

import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.scene.control.cell.PropertyValueFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.io.File;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import javafx.scene.control.SelectionMode;
import java.util.List;
import java.util.Locale;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component
public class ReportesBilleterosController {

    @FXML private DatePicker dpMensualInicio;
    @FXML private DatePicker dpMensualFin;
    @FXML private DatePicker dpDiarioInicio;
    @FXML private DatePicker dpDiarioFin;

    // Tabla de vista previa
    @FXML private TableView<ReporteRow> tblVistaPrevia;
    @FXML private TableColumn<ReporteRow, String> colPeriodo;
    @FXML private TableColumn<ReporteRow, String> colBilletero;
    @FXML private TableColumn<ReporteRow, String> colPremios;
    @FXML private TableColumn<ReporteRow, String> colDiferencia;
    @FXML private TableColumn<ReporteRow, String> colGastosLocal;
    @FXML private TableColumn<ReporteRow, String> colPagosManuel;
    @FXML private TableColumn<ReporteRow, String> colInversion;
    @FXML private TableColumn<ReporteRow, String> colGastoTotal;
    @FXML private TableColumn<ReporteRow, String> colUtilidadNeta;

    // Labels
    @FXML private Label lblRangoFechas;
    @FXML private Label lblTotalBilletero;
    @FXML private Label lblTotalPremios;
    @FXML private Label lblUtilidadTotal;

    @Autowired
    private ReporteBilleteroService reporteService;

    private NumberFormat formatoMoneda = NumberFormat.getCurrencyInstance(new Locale("es", "CO"));

    @FXML
    public void initialize() {
        log.debug("Inicializando reportes de billeteros");

        configurarFechasPorDefecto();
        configurarTabla();
        limpiarTotales();
    }
    
    private void configurarFechasPorDefecto() {
        // Configurar fechas por defecto
        LocalDate hoy = LocalDate.now();
        LocalDate inicioAnio = hoy.withDayOfYear(1);

        SelectorFecha.configurar(dpMensualInicio);
        SelectorFecha.configurar(dpMensualFin);
        SelectorFecha.configurar(dpDiarioInicio);
        SelectorFecha.configurar(dpDiarioFin);

        dpMensualInicio.setValue(inicioAnio);
        dpMensualFin.setValue(hoy);

        dpDiarioInicio.setValue(hoy.withDayOfMonth(1));
        dpDiarioFin.setValue(hoy);
    }

    private void configurarTabla() {
        tblVistaPrevia.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);
        CopiarTabla.habilitar(tblVistaPrevia);
        colPeriodo.setCellValueFactory(new PropertyValueFactory<>("periodo"));
        colBilletero.setCellValueFactory(new PropertyValueFactory<>("billetero"));
        colPremios.setCellValueFactory(new PropertyValueFactory<>("premios"));
        colDiferencia.setCellValueFactory(new PropertyValueFactory<>("diferencia"));
        colGastosLocal.setCellValueFactory(new PropertyValueFactory<>("gastosLocal"));
        colPagosManuel.setCellValueFactory(new PropertyValueFactory<>("pagosManuel"));
        colInversion.setCellValueFactory(new PropertyValueFactory<>("inversion"));
        colGastoTotal.setCellValueFactory(new PropertyValueFactory<>("gastoTotal"));
        colUtilidadNeta.setCellValueFactory(new PropertyValueFactory<>("utilidadNeta"));

        // Alineación a la derecha para columnas numéricas
        colBilletero.setStyle("-fx-alignment: CENTER-RIGHT;");
        colPremios.setStyle("-fx-alignment: CENTER-RIGHT;");
        colDiferencia.setStyle("-fx-alignment: CENTER-RIGHT;");
        colGastosLocal.setStyle("-fx-alignment: CENTER-RIGHT;");
        colPagosManuel.setStyle("-fx-alignment: CENTER-RIGHT;");
        colInversion.setStyle("-fx-alignment: CENTER-RIGHT;");
        colGastoTotal.setStyle("-fx-alignment: CENTER-RIGHT;");
        colUtilidadNeta.setStyle("-fx-alignment: CENTER-RIGHT;");
    }

    // ==================== VISTA PREVIA ====================

    @FXML
    private void handleVistaPreviaMensual() {
        LocalDate inicio = dpMensualInicio.getValue();
        LocalDate fin = dpMensualFin.getValue();

        if (!validarFechas(inicio, fin)) {
            return;
        }

        ObservableList<ReporteRow> datos = aFilas(reporteService.vistaPreviaMensual(inicio, fin));
        tblVistaPrevia.setItems(datos);
        actualizarTotales(datos, false);

        lblRangoFechas.setText(String.format("Reporte Mensual: %s - %s",
            inicio.format(DateTimeFormatter.ofPattern("dd/MM/yyyy")),
            fin.format(DateTimeFormatter.ofPattern("dd/MM/yyyy"))));
    }

    @FXML
    private void handleVistaPreviaDiario() {
        LocalDate inicio = dpDiarioInicio.getValue();
        LocalDate fin = dpDiarioFin.getValue();

        if (!validarFechas(inicio, fin)) {
            return;
        }

        ObservableList<ReporteRow> datos = aFilas(reporteService.vistaPreviaDiario(inicio, fin));
        tblVistaPrevia.setItems(datos);
        actualizarTotales(datos, true);

        lblRangoFechas.setText(String.format("Reporte Diario: %s - %s",
            inicio.format(DateTimeFormatter.ofPattern("dd/MM/yyyy")),
            fin.format(DateTimeFormatter.ofPattern("dd/MM/yyyy"))));
    }

    @FXML
    private void handleLimpiarVista() {
        tblVistaPrevia.getItems().clear();
        limpiarTotales();
        lblRangoFechas.setText("Seleccione fechas y presione 'Vista Previa' para generar el reporte");
    }

    private ObservableList<ReporteRow> aFilas(List<ReporteBilleteroService.FilaVista> filas) {
        ObservableList<ReporteRow> datos = FXCollections.observableArrayList();
        for (ReporteBilleteroService.FilaVista f : filas) {
            datos.add(new ReporteRow(f.periodo(), f.bill(), f.premios(), f.diferencia(),
                    f.gastosLocal(), f.pagosManuel(), f.inversion(), f.gastoTotal(), f.utilidadNeta()));
        }
        return datos;
    }

    private void actualizarTotales(ObservableList<ReporteRow> datos, boolean acumulado) {
        if (datos.isEmpty()) {
            limpiarTotales();
            return;
        }

        double totalBill;
        double totalPrem;
        double totalUtil;

        if (acumulado) {
            // Cada fila ya trae lo acumulado: el total es la última fila
            ReporteRow ultima = datos.get(datos.size() - 1);
            totalBill = ultima.getBilleteroNum();
            totalPrem = ultima.getPremiosNum();
            totalUtil = ultima.getUtilidadNetaNum();
        } else {
            totalBill = datos.stream().mapToDouble(r -> r.getBilleteroNum()).sum();
            totalPrem = datos.stream().mapToDouble(r -> r.getPremiosNum()).sum();
            totalUtil = datos.stream().mapToDouble(r -> r.getUtilidadNetaNum()).sum();
        }

        lblTotalBilletero.setText(formatoMoneda.format(totalBill));
        lblTotalPremios.setText(formatoMoneda.format(totalPrem));
        lblUtilidadTotal.setText(formatoMoneda.format(totalUtil));
    }

    private void limpiarTotales() {
        lblTotalBilletero.setText("$0.00");
        lblTotalPremios.setText("$0.00");
        lblUtilidadTotal.setText("$0.00");
    }

    // ==================== REPORTE MENSUAL ====================

    @FXML
    private void handleMensualExcel() {
        LocalDate inicio = dpMensualInicio.getValue();
        LocalDate fin = dpMensualFin.getValue();

        if (!validarFechas(inicio, fin)) {
            return;
        }

        try {
            File archivo = seleccionarArchivo("Reporte mensual de billeteros", inicio, fin, "xlsx");
            if (archivo != null) {
                reporteService.exportarReporteMensualExcel(inicio, fin, archivo.getAbsolutePath());
                AvisoExportacion.mostrar(ventana(), "Reporte exportado",
                        "Reporte mensual de billeteros  ·  Excel  ·  " + NombreArchivo.periodo(inicio, fin), archivo);
            }
        } catch (Exception e) {
            mostrarError("No se pudo generar el reporte Excel", e);
        }
    }

    @FXML
    private void handleMensualPDF() {
        LocalDate inicio = dpMensualInicio.getValue();
        LocalDate fin = dpMensualFin.getValue();

        if (!validarFechas(inicio, fin)) {
            return;
        }

        try {
            File archivo = seleccionarArchivo("Reporte mensual de billeteros", inicio, fin, "pdf");
            if (archivo != null) {
                reporteService.exportarReporteMensualPDF(inicio, fin, archivo.getAbsolutePath());
                AvisoExportacion.mostrar(ventana(), "Reporte exportado",
                        "Reporte mensual de billeteros  ·  PDF  ·  " + NombreArchivo.periodo(inicio, fin), archivo);
            }
        } catch (Exception e) {
            mostrarError("No se pudo generar el reporte PDF", e);
        }
    }

    // ==================== REPORTE DIARIO ====================

    @FXML
    private void handleDiarioExcel() {
        LocalDate inicio = dpDiarioInicio.getValue();
        LocalDate fin = dpDiarioFin.getValue();

        if (!validarFechas(inicio, fin)) {
            return;
        }

        try {
            File archivo = seleccionarArchivo("Reporte diario de billeteros", inicio, fin, "xlsx");
            if (archivo != null) {
                reporteService.exportarReporteDiarioExcel(inicio, fin, archivo.getAbsolutePath());
                AvisoExportacion.mostrar(ventana(), "Reporte exportado",
                        "Reporte diario de billeteros  ·  Excel  ·  " + NombreArchivo.periodo(inicio, fin), archivo);
            }
        } catch (Exception e) {
            mostrarError("No se pudo generar el reporte Excel", e);
        }
    }

    @FXML
    private void handleDiarioPDF() {
        LocalDate inicio = dpDiarioInicio.getValue();
        LocalDate fin = dpDiarioFin.getValue();

        if (!validarFechas(inicio, fin)) {
            return;
        }

        try {
            File archivo = seleccionarArchivo("Reporte diario de billeteros", inicio, fin, "pdf");
            if (archivo != null) {
                reporteService.exportarReporteDiarioPDF(inicio, fin, archivo.getAbsolutePath());
                AvisoExportacion.mostrar(ventana(), "Reporte exportado",
                        "Reporte diario de billeteros  ·  PDF  ·  " + NombreArchivo.periodo(inicio, fin), archivo);
            }
        } catch (Exception e) {
            mostrarError("No se pudo generar el reporte PDF", e);
        }
    }

    // ==================== MÉTODOS AUXILIARES ====================

    private boolean validarFechas(LocalDate inicio, LocalDate fin) {
        if (inicio == null || fin == null) {
            mostrarAdvertencia("Seleccione ambas fechas (inicio y fin)");
            return false;
        }

        if (inicio.isAfter(fin)) {
            mostrarAdvertencia("La fecha de inicio debe ser anterior o igual a la fecha fin");
            return false;
        }

        return true;
    }

    /** «Reporte mensual de billeteros - noviembre 2026.xlsx» (DEC-023). */
    private File seleccionarArchivo(String nombre, LocalDate inicio, LocalDate fin, String extension) {
        return NombreArchivo.elegir(ventana(), "Guardar " + nombre.toLowerCase(),
                NombreArchivo.armar(nombre, NombreArchivo.periodo(inicio, fin)), extension);
    }

    private javafx.stage.Window ventana() {
        return dpMensualInicio.getScene() == null ? null : dpMensualInicio.getScene().getWindow();
    }

    private void mostrarExito(String mensaje) {
        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        alert.setTitle("Éxito");
        alert.setHeaderText(null);
        alert.setContentText(mensaje);
        alert.showAndWait();
    }

    private void mostrarAdvertencia(String mensaje) {
        Alert alert = new Alert(Alert.AlertType.WARNING);
        alert.setTitle("Validación");
        alert.setHeaderText(null);
        alert.setContentText(mensaje);
        alert.showAndWait();
    }

    private void mostrarError(String mensaje, Exception e) {
        log.error(mensaje, e);
        Alert alert = new Alert(Alert.AlertType.ERROR);
        alert.setTitle("Error");
        alert.setHeaderText(mensaje);
        alert.setContentText(CodigoError.texto(e));
        alert.showAndWait();
    }

    // ==================== CLASE INTERNA PARA LA TABLA ====================

    public static class ReporteRow {
        private final SimpleStringProperty periodo;
        private final SimpleStringProperty billetero;
        private final SimpleStringProperty premios;
        private final SimpleStringProperty diferencia;
        private final SimpleStringProperty gastosLocal;
        private final SimpleStringProperty pagosManuel;
        private final SimpleStringProperty inversion;
        private final SimpleStringProperty gastoTotal;
        private final SimpleStringProperty utilidadNeta;

        private double billeteroNum;
        private double premiosNum;
        private double utilidadNetaNum;

        private static final NumberFormat formato = NumberFormat.getCurrencyInstance(new Locale("es", "CO"));

        public ReporteRow(String periodo, double billetero, double premios, double diferencia,
                         double gastosLocal, double pagosManuel, double inversion,
                         double gastoTotal, double utilidadNeta) {
            this.periodo = new SimpleStringProperty(periodo);
            this.billetero = new SimpleStringProperty(formato.format(billetero));
            this.premios = new SimpleStringProperty(formato.format(premios));
            this.diferencia = new SimpleStringProperty(formato.format(diferencia));
            this.gastosLocal = new SimpleStringProperty(formato.format(gastosLocal));
            this.pagosManuel = new SimpleStringProperty(formato.format(pagosManuel));
            this.inversion = new SimpleStringProperty(formato.format(inversion));
            this.gastoTotal = new SimpleStringProperty(formato.format(gastoTotal));
            this.utilidadNeta = new SimpleStringProperty(formato.format(utilidadNeta));

            this.billeteroNum = billetero;
            this.premiosNum = premios;
            this.utilidadNetaNum = utilidadNeta;
        }

        // Getters para la tabla
        public String getPeriodo() { return periodo.get(); }
        public String getBilletero() { return billetero.get(); }
        public String getPremios() { return premios.get(); }
        public String getDiferencia() { return diferencia.get(); }
        public String getGastosLocal() { return gastosLocal.get(); }
        public String getPagosManuel() { return pagosManuel.get(); }
        public String getInversion() { return inversion.get(); }
        public String getGastoTotal() { return gastoTotal.get(); }
        public String getUtilidadNeta() { return utilidadNeta.get(); }

        // Getters numéricos para cálculos
        public double getBilleteroNum() { return billeteroNum; }
        public double getPremiosNum() { return premiosNum; }
        public double getUtilidadNetaNum() { return utilidadNetaNum; }
    }
}