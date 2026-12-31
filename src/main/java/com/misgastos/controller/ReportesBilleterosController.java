package com.misgastos.controller;

import com.misgastos.diagnostico.CodigoError;
import com.misgastos.util.AvisoExportacion;
import com.misgastos.util.NombreArchivo;
import com.misgastos.service.ReporteBilleteroService;
import com.misgastos.util.CopiarTabla;
import com.misgastos.util.SelectorFecha;
import com.misgastos.util.Visibilidad;

import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.scene.control.cell.PropertyValueFactory;
import javafx.scene.layout.HBox;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.io.File;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import javafx.scene.control.SelectionMode;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import lombok.extern.slf4j.Slf4j;
import com.misgastos.util.Avisos;
import javafx.stage.Window;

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
    @FXML private Label lblTotalGastos;
    @FXML private Label lblCantidad;
    @FXML private Label lblAviso;

    @FXML private Button btnPorMes;
    @FXML private Button btnPorDia;
    @FXML private Button btnPeriodoActual;
    @FXML private HBox fechasMensual;
    @FXML private HBox fechasDiario;

    /** true: una fila por mes. false: una fila por día, con lo acumulado. */
    private boolean porMes;
    /** true mientras se ponen las dos fechas juntas, para cargar una sola vez. */
    private boolean cambiandoFechas;

    @Autowired
    private ReporteBilleteroService reporteService;

    private static final NumberFormat FORMATO_PESOS = pesosSinDecimales();
    private static final DateTimeFormatter NOMBRE_MES =
        DateTimeFormatter.ofPattern("MMMM yyyy", new Locale("es", "CO"));

    private static NumberFormat pesosSinDecimales() {
        NumberFormat formato = NumberFormat.getCurrencyInstance(new Locale("es", "CO"));
        formato.setMaximumFractionDigits(0);
        return formato;
    }

    @FXML
    public void initialize() {
        log.debug("Inicializando reportes de billeteros");

        configurarFechasPorDefecto();
        configurarTabla();
        configurarOrden();
        escucharFechas();
        mostrarReporte(true); // la pantalla abre con el año en curso, mes a mes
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

    private void escucharFechas() {
        for (DatePicker fecha : List.of(dpMensualInicio, dpMensualFin, dpDiarioInicio, dpDiarioFin)) {
            fecha.valueProperty().addListener((obs, antes, ahora) -> {
                if (!cambiandoFechas) {
                    cargarReporte();
                }
            });
        }
    }

    private void configurarTabla() {
        tblVistaPrevia.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);
        CopiarTabla.habilitar(tblVistaPrevia);
        // En una ventana angosta sale la barra horizontal, para que la utilidad no quede por fuera
        tblVistaPrevia.widthProperty().addListener((obs, antes, ahora) -> BiTableroController.elegirAjuste(tblVistaPrevia));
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

        colUtilidadNeta.setCellFactory(columna -> new TableCell<ReporteRow, String>() {
            @Override
            protected void updateItem(String valor, boolean empty) {
                super.updateItem(valor, empty);
                getStyleClass().removeAll("valor-positivo", "valor-negativo");
                setText(empty ? null : valor);
                if (!empty && valor != null) {
                    double numero = numero(valor);
                    if (numero != 0) {
                        getStyleClass().add(numero < 0 ? "valor-negativo" : "valor-positivo");
                    }
                }
            }
        });
        tblVistaPrevia.setRowFactory(tabla -> new TableRow<ReporteRow>() {
            @Override
            protected void updateItem(ReporteRow fila, boolean empty) {
                super.updateItem(fila, empty);
                getStyleClass().remove("fila-total");
                if (!empty && fila != null && fila.isTotal()) {
                    getStyleClass().add("fila-total");
                }
            }
        });
    }

    /** Al ordenar por una columna, los valores se comparan como números y el total sigue al final. */
    private void configurarOrden() {
        colPeriodo.setSortable(false);
        for (TableColumn<ReporteRow, String> columna : List.of(colBilletero, colPremios, colDiferencia,
                colGastosLocal, colPagosManuel, colInversion, colGastoTotal, colUtilidadNeta)) {
            columna.setComparator(Comparator.comparingDouble(ReportesBilleterosController::numero));
        }
        tblVistaPrevia.setSortPolicy(tabla -> {
            Comparator<ReporteRow> elegido = tabla.getComparator();
            Comparator<ReporteRow> porFecha = Comparator.comparingInt(ReporteRow::getOrden);
            FXCollections.sort(tabla.getItems(), Comparator.comparing(ReporteRow::isTotal)
                    .thenComparing(elegido != null ? elegido : porFecha));
            return true;
        });
    }

    /** «-$ 1.250.000» → -1250000 */
    private static double numero(String pesos) {
        return Double.parseDouble(pesos.replaceAll("[^0-9-]", ""));
    }

    // ==================== REPORTE EN PANTALLA ====================

    @FXML
    private void handlePorMes() {
        mostrarReporte(true);
    }

    @FXML
    private void handlePorDia() {
        mostrarReporte(false);
    }

    /** «Este año» en Por mes y «Este mes» en Por día. */
    @FXML
    private void handlePeriodoActual() {
        LocalDate hoy = LocalDate.now();
        cambiandoFechas = true;
        try {
            inicio().setValue(porMes ? hoy.withDayOfYear(1) : hoy.withDayOfMonth(1));
            fin().setValue(hoy);
        } finally {
            cambiandoFechas = false;
        }
        cargarReporte();
    }

    @FXML
    private void handleExportarExcel() {
        if (porMes) {
            handleMensualExcel();
        } else {
            handleDiarioExcel();
        }
    }

    @FXML
    private void handleExportarPDF() {
        if (porMes) {
            handleMensualPDF();
        } else {
            handleDiarioPDF();
        }
    }

    private DatePicker inicio() {
        return porMes ? dpMensualInicio : dpDiarioInicio;
    }

    private DatePicker fin() {
        return porMes ? dpMensualFin : dpDiarioFin;
    }

    private void mostrarReporte(boolean mensual) {
        porMes = mensual;
        Visibilidad.mostrar(fechasMensual, mensual);
        Visibilidad.mostrar(fechasDiario, !mensual);
        btnPorMes.getStyleClass().remove("seg-activo");
        btnPorDia.getStyleClass().remove("seg-activo");
        (mensual ? btnPorMes : btnPorDia).getStyleClass().add("seg-activo");
        btnPeriodoActual.setText(mensual ? "Este año" : "Este mes");
        colPeriodo.setText(mensual ? "Mes" : "Hasta el día");
        lblRangoFechas.setText(mensual
                ? "Cada fila es lo de ese mes."
                : "Cada fila suma ese día y los anteriores, hasta el último día con billetero.");
        cargarReporte();
    }

    private void cargarReporte() {
        LocalDate desde = inicio().getValue();
        LocalDate hasta = fin().getValue();
        tblVistaPrevia.getSortOrder().clear();

        if (desde == null || hasta == null || desde.isAfter(hasta)) {
            avisar(desde == null || hasta == null ? "Elige las dos fechas." : "Desde es posterior a Hasta.");
            mostrarFilas(FXCollections.observableArrayList());
            return;
        }
        avisar(porMes && mesAMedias(desde, hasta)
                ? "Elegiste un mes a medias: los billeteros se cuentan entre tus fechas, "
                    + "pero los gastos son del mes completo."
                : null);
        mostrarFilas(porMes
                ? conNombreDeMes(reporteService.vistaPreviaMensual(desde, hasta), YearMonth.from(desde))
                : aFilas(reporteService.vistaPreviaDiario(desde, hasta)));
    }

    /** El mes en curso no cuenta como a medias si el rango llega hasta hoy. */
    private static boolean mesAMedias(LocalDate desde, LocalDate hasta) {
        boolean cortadoAlFinal = !hasta.equals(YearMonth.from(hasta).atEndOfMonth()) && hasta.isBefore(LocalDate.now());
        return desde.getDayOfMonth() != 1 || cortadoAlFinal;
    }

    private void avisar(String texto) {
        lblAviso.setText(texto);
        Visibilidad.mostrar(lblAviso, texto != null);
    }

    private void mostrarFilas(ObservableList<ReporteRow> datos) {
        int cantidad = datos.size();
        String unidad = porMes ? (cantidad == 1 ? " mes" : " meses") : (cantidad == 1 ? " día" : " días");
        lblCantidad.setText(cantidad + unidad);
        ReporteRow total = filaTotal(datos);
        mostrarTotales(total);
        if (cantidad > 0) {
            datos.add(total);
        }
        tblVistaPrevia.setItems(datos);
    }

    private ObservableList<ReporteRow> aFilas(List<ReporteBilleteroService.FilaVista> filas) {
        ObservableList<ReporteRow> datos = FXCollections.observableArrayList();
        for (ReporteBilleteroService.FilaVista f : filas) {
            datos.add(new ReporteRow(datos.size(), f.periodo(), f, false));
        }
        return datos;
    }

    /** El servicio entrega una fila por cada mes del rango, en orden; aquí se le agrega el año. */
    private ObservableList<ReporteRow> conNombreDeMes(List<ReporteBilleteroService.FilaVista> filas, YearMonth primero) {
        ObservableList<ReporteRow> datos = FXCollections.observableArrayList();
        for (ReporteBilleteroService.FilaVista f : filas) {
            String mes = primero.plusMonths(datos.size()).format(NOMBRE_MES);
            datos.add(new ReporteRow(datos.size(), mes.substring(0, 1).toUpperCase() + mes.substring(1), f, false));
        }
        return datos;
    }

    /** Por mes suma las filas; por día cada fila ya trae lo acumulado, así que el total es la última. */
    private ReporteRow filaTotal(List<ReporteRow> datos) {
        if (!porMes && !datos.isEmpty()) {
            ReporteRow ultima = datos.get(datos.size() - 1);
            return new ReporteRow(datos.size(), "Total al " + ultima.getPeriodo(), ultima.getValores(), true);
        }
        long[] suma = new long[8];
        for (ReporteRow fila : datos) {
            ReporteBilleteroService.FilaVista f = fila.getValores();
            long[] valores = {f.bill(), f.premios(), f.diferencia(), f.gastosLocal(), f.pagosManuel(),
                    f.inversion(), f.gastoTotal(), f.utilidadNeta()};
            for (int i = 0; i < suma.length; i++) {
                suma[i] += valores[i];
            }
        }
        return new ReporteRow(datos.size(), "Total", new ReporteBilleteroService.FilaVista("Total", suma[0], suma[1],
                suma[2], suma[3], suma[4], suma[5], suma[6], suma[7]), true);
    }

    private void mostrarTotales(ReporteRow total) {
        lblTotalBilletero.setText(total.getBilletero());
        lblTotalPremios.setText(total.getPremios());
        lblTotalGastos.setText(total.getGastoTotal());
        lblUtilidadTotal.setText(total.getUtilidadNeta());
        List<String> estilos = lblUtilidadTotal.getParent().getStyleClass();
        estilos.remove("res-neta-negativa");
        if (total.getValores().utilidadNeta() < 0) {
            estilos.add("res-neta-negativa");
        }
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

    private Window ventana() {
        return dpMensualInicio.getScene() == null ? null : dpMensualInicio.getScene().getWindow();
    }

    private void mostrarAdvertencia(String mensaje) {
        Avisos.mostrar(Alert.AlertType.WARNING, "Validación", mensaje);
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
        private final int orden;
        private final String periodo;
        private final ReporteBilleteroService.FilaVista valores;
        private final boolean total;

        public ReporteRow(int orden, String periodo, ReporteBilleteroService.FilaVista valores, boolean total) {
            this.orden = orden;
            this.periodo = periodo;
            this.valores = valores;
            this.total = total;
        }

        // Getters para la tabla
        public String getPeriodo() { return periodo; }
        public String getBilletero() { return FORMATO_PESOS.format(valores.bill()); }
        public String getPremios() { return FORMATO_PESOS.format(valores.premios()); }
        public String getDiferencia() { return FORMATO_PESOS.format(valores.diferencia()); }
        public String getGastosLocal() { return FORMATO_PESOS.format(valores.gastosLocal()); }
        public String getPagosManuel() { return FORMATO_PESOS.format(valores.pagosManuel()); }
        public String getInversion() { return FORMATO_PESOS.format(valores.inversion()); }
        public String getGastoTotal() { return FORMATO_PESOS.format(valores.gastoTotal()); }
        public String getUtilidadNeta() { return FORMATO_PESOS.format(valores.utilidadNeta()); }

        public int getOrden() { return orden; }
        public ReporteBilleteroService.FilaVista getValores() { return valores; }
        public boolean isTotal() { return total; }
    }
}
