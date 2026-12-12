package com.misgastos.controller;

import com.misgastos.diagnostico.CodigoError;
import com.misgastos.service.CalculadoraRecibo.Resultado;
import com.misgastos.service.HorasQuincenaService;
import com.misgastos.service.ReciboService;
import com.misgastos.service.ReciboService.Recibo;
import javafx.beans.property.ReadOnlyStringProperty;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.util.StringConverter;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.stage.Modality;
import javafx.stage.Stage;
import org.springframework.context.ApplicationContext;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.ToLongFunction;

/** Pestaña "Recibos" de Nómina: devengado, deducciones y neto de cada empleado en la quincena. */
@Slf4j
@Component
public class RecibosQuincenaController {

    private static final Locale ES = new Locale("es", "CO");
    private static final String[] QUINCENAS = {"Primera (1 al 15)", "Segunda (16 al fin de mes)"};

    @FXML private ComboBox<YearMonth> cmbMes;
    @FXML private ComboBox<String> cmbQuincena;
    @FXML private Label lblPeriodo;
    @FXML private Label lblAviso;
    @FXML private TableView<Recibo> tablaRecibos;
    @FXML private TableColumn<Recibo, String> colEmpleado;
    @FXML private TableColumn<Recibo, String> colDias;
    @FXML private TableColumn<Recibo, String> colSalario;
    @FXML private TableColumn<Recibo, String> colAuxilio;
    @FXML private TableColumn<Recibo, String> colExtras;
    /** Incapacidad y vacaciones pagadas aparte (DEC-019). */
    @FXML private TableColumn<Recibo, String> colIncapVac;
    @FXML private TableColumn<Recibo, String> colDevengado;
    @FXML private TableColumn<Recibo, String> colSalud;
    @FXML private TableColumn<Recibo, String> colPension;
    @FXML private TableColumn<Recibo, String> colNeto;
    @FXML private Label lblTotales;

    @Autowired
    private ReciboService reciboService;
    
    @Autowired
    private ApplicationContext springContext;

    private final ObservableList<Recibo> filas = FXCollections.observableArrayList();
    /** Resumen de la fila elegida, para el encabezado de Nómina; vacío si no hay fila elegida. */
    private final ReadOnlyStringWrapper resumenSeleccion = new ReadOnlyStringWrapper("");

    public ReadOnlyStringProperty resumenSeleccionProperty() {
        return resumenSeleccion.getReadOnlyProperty();
    }
    private final DecimalFormat formatoPesos = new DecimalFormat("#,##0", DecimalFormatSymbols.getInstance(ES));

    @FXML
    public void initialize() {
        log.debug("Inicializando la pestaña de recibos");
        configurarSelectores();
        configurarTabla();
        cargar();
    }

    private void configurarSelectores() {
        YearMonth actual = YearMonth.now();
        List<YearMonth> meses = new ArrayList<>();
        for (int i = 12; i >= -1; i--) {
            meses.add(actual.minusMonths(i));
        }
        cmbMes.setItems(FXCollections.observableArrayList(meses));
        cmbMes.setConverter(new StringConverter<YearMonth>() {
            @Override
            public String toString(YearMonth mes) {
                if (mes == null) {
                    return "";
                }
                String nombre = mes.getMonth().getDisplayName(TextStyle.FULL, ES);
                return nombre.substring(0, 1).toUpperCase(ES) + nombre.substring(1) + " " + mes.getYear();
            }

            @Override
            public YearMonth fromString(String texto) {
                return null;
            }
        });
        cmbMes.setValue(actual);

        cmbQuincena.setItems(FXCollections.observableArrayList(QUINCENAS));
        cmbQuincena.getSelectionModel().select(LocalDate.now().getDayOfMonth() <= 15 ? 0 : 1);

        // Los listeners van al final para no calcular varias veces mientras se preparan los combos
        cmbMes.valueProperty().addListener((o, a, b) -> cargar());
        cmbQuincena.valueProperty().addListener((o, a, b) -> cargar());
    }

    private void configurarTabla() {
        colEmpleado.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().empleado().getNombre()));
        colDias.setCellValueFactory(c -> new SimpleStringProperty(String.valueOf(c.getValue().diasLiquidados())));
        colSalario.setCellValueFactory(c -> pesos(c.getValue().resultado().salario()));
        colAuxilio.setCellValueFactory(c -> pesos(c.getValue().resultado().auxilioTransporte()));
        colExtras.setCellValueFactory(c -> pesos(extras(c.getValue().resultado())));
        colIncapVac.setCellValueFactory(
                c -> pesos(c.getValue().resultado().incapacidad() + c.getValue().resultado().vacaciones()));
        colDevengado.setCellValueFactory(c -> pesos(c.getValue().resultado().totalDevengado()));
        colSalud.setCellValueFactory(c -> pesos(c.getValue().resultado().salud()));
        colPension.setCellValueFactory(c -> pesos(c.getValue().resultado().pension()));
        colNeto.setCellValueFactory(c -> pesos(c.getValue().resultado().neto()));
        tablaRecibos.setItems(filas);
        configurarMenuDeFila();
        tablaRecibos.getSelectionModel().selectedItemProperty()
                .addListener((o, a, fila) -> resumenSeleccion.set(fila == null ? "" : textoResumen(fila)));
    }

    /** "Cristina Arévalo · 15 días · Devengado $ … · Salud $ … · Pensión $ … · Neto $ …". */
    private String textoResumen(Recibo r) {
        Resultado x = r.resultado();
        return r.empleado().getNombre() + " · " + r.diasLiquidados() + " días · Devengado " + pesos(x.totalDevengado()).get()
                + " · Salud " + pesos(x.salud()).get() + " · Pensión " + pesos(x.pension()).get() + " · Neto "
                + pesos(x.neto()).get();
    }

    /** Horas extra y todos los recargos juntos, para que la tabla quepa. */
    private static long extras(Resultado r) {
        return r.horasExtraDiurnas() + r.horasExtraNocturnas() + r.recargoNocturno()
                + r.recargoDominicalDiurno() + r.recargoDominicalNocturno();
    }

    private SimpleStringProperty pesos(long valor) {
        return new SimpleStringProperty("$ " + formatoPesos.format(valor));
    }

    @FXML
    private void handleActualizar() {
        cargar();
    }
    
    /** Clic derecho: ver recibo, horas día por día o exportar el de esa persona; doble clic: ver recibo (DEC-044). */
    private void configurarMenuDeFila() {
        tablaRecibos.setRowFactory(t -> {
            javafx.scene.control.TableRow<Recibo> fila = new javafx.scene.control.TableRow<>();
            javafx.scene.control.MenuItem ver = new javafx.scene.control.MenuItem("Ver recibo");
            ver.setStyle("-fx-font-weight: bold;");
            ver.setOnAction(ev -> verRecibo(fila.getItem()));
            javafx.scene.control.MenuItem horas = new javafx.scene.control.MenuItem("Ver horas día por día");
            horas.setOnAction(ev -> verHoras(fila.getItem()));
            javafx.scene.control.MenuItem exportar = new javafx.scene.control.MenuItem("Exportar el recibo de esta persona…");
            exportar.setOnAction(ev -> abrirExportar(fila.getItem().empleado().getId()));
            javafx.scene.control.MenuItem ayuda = new javafx.scene.control.MenuItem("También: doble clic en la fila");
            ayuda.setDisable(true);
            javafx.scene.control.ContextMenu menu = new javafx.scene.control.ContextMenu(ver, horas, exportar,
                    new javafx.scene.control.SeparatorMenuItem(), ayuda);
            fila.contextMenuProperty().bind(javafx.beans.binding.Bindings.when(fila.emptyProperty())
                    .then((javafx.scene.control.ContextMenu) null).otherwise(menu));
            fila.setOnMouseClicked(ev -> {
                if (ev.getClickCount() == 2 && !fila.isEmpty()) {
                    verRecibo(fila.getItem());
                }
            });
            return fila;
        });
    }

    private HorasQuincenaService.Quincena quincenaElegida() {
        YearMonth mes = cmbMes.getValue();
        int indice = cmbQuincena.getSelectionModel().getSelectedIndex();
        return mes == null || indice < 0 ? null : HorasQuincenaService.quincena(mes, indice + 1);
    }

    private void verRecibo(Recibo r) {
        HorasQuincenaService.Quincena q = quincenaElegida();
        if (r == null || q == null) {
            return;
        }
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/modal-ver-recibo.fxml"));
            loader.setControllerFactory(springContext::getBean);
            Parent root = loader.load();
            ModalVerReciboController controller = loader.getController();
            Long id = r.empleado().getId();
            // «Exportar PDF» cierra esta ventana y abre la de exportar con la persona elegida
            controller.mostrar(r, com.misgastos.service.HorasDiaService.quincenaTexto(q.desde(), q.hasta()),
                    () -> javafx.application.Platform.runLater(() -> abrirExportar(id)));
            Stage stage = new Stage();
            stage.setTitle("Recibo");
            stage.initOwner(tablaRecibos.getScene().getWindow());
            stage.initModality(Modality.APPLICATION_MODAL);
            stage.setScene(new Scene(root));
            stage.getScene().getStylesheets().add(getClass().getResource("/css/styles.css").toExternalForm());
            stage.showAndWait();
        } catch (Exception e) {
            log.error("No se pudo abrir la ventana del recibo", e);
            Alert alerta = new Alert(Alert.AlertType.ERROR, "No se pudo abrir la ventana: " + CodigoError.texto(e));
            alerta.setHeaderText(null);
            alerta.showAndWait();
        }
    }

    private void verHoras(Recibo r) {
        HorasQuincenaService.Quincena q = quincenaElegida();
        if (r != null && q != null) {
            ModalHorasDiaController.abrir(springContext, tablaRecibos.getScene().getWindow(), q.desde(), q.hasta(),
                    r.empleado().getId());
        }
    }

    @FXML
    private void handleExportar() {
        abrirExportar(null);
    }

    /** Ventana de exportar con la quincena de la pestaña; con una persona elegida si se indica. */
    private void abrirExportar(Long empleadoId) {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/modal-exportar-recibos.fxml"));
            loader.setControllerFactory(springContext::getBean);
            Parent root = loader.load();

            ModalExportarRecibosController controller = loader.getController();
            controller.setPeriodoInicial(cmbMes.getValue(), cmbQuincena.getSelectionModel().getSelectedIndex() + 1);
            if (empleadoId != null) {
                controller.setEmpleadoInicial(empleadoId);
            }

            Stage stage = new Stage();
            stage.setTitle("Exportar recibos");
            stage.initOwner(cmbMes.getScene().getWindow());
            stage.initModality(Modality.APPLICATION_MODAL);
            stage.setScene(new Scene(root));
            stage.setResizable(false);
            stage.getScene().getStylesheets().add(getClass().getResource("/css/styles.css").toExternalForm());
            stage.showAndWait();
        } catch (Exception e) {
            log.error("No se pudo abrir el modal de exportar recibos", e);
            Alert alerta = new Alert(Alert.AlertType.ERROR, "No se pudo abrir la ventana: " + CodigoError.texto(e));
            alerta.setHeaderText(null);
            alerta.showAndWait();
        }
    }

    /** Se llama al abrir la pestaña, para tomar los parámetros, salarios y horas más recientes. */
    public void recargar() {
        log.debug("Recargando los recibos al abrir la pestaña");
        cargar();
    }

    private void cargar() {
        YearMonth mes = cmbMes.getValue();
        int indice = cmbQuincena.getSelectionModel().getSelectedIndex();
        if (mes == null || indice < 0) {
            return;
        }
        lblPeriodo.setText("Periodo: " + QUINCENAS[indice] + " de " + cmbMes.getConverter().toString(mes));
        try {
            List<Recibo> resultado = reciboService.calcular(mes, indice + 1);
            filas.setAll(resultado);
            tablaRecibos.refresh();
            mostrarTotales(resultado);
            ocultarAviso();
            log.debug("Recibos mostrados: {} empleados", resultado.size());
        } catch (Exception e) {
            filas.clear();
            lblTotales.setText("");
            log.warn("No se pudieron calcular los recibos de la quincena: {}", e.getMessage());
            mostrarAviso(CodigoError.texto(e));
        }
    }

    private void mostrarTotales(List<Recibo> recibos) {
        lblTotales.setText("Total del equipo: devengado $ " + formatoPesos.format(suma(recibos, r -> r.totalDevengado()))
                + " · deducciones $ " + formatoPesos.format(suma(recibos, r -> r.totalDeducciones()))
                + " · neto $ " + formatoPesos.format(suma(recibos, r -> r.neto())));
    }

    private long suma(List<Recibo> recibos, ToLongFunction<Resultado> campo) {
        return recibos.stream().mapToLong(r -> campo.applyAsLong(r.resultado())).sum();
    }

    private void mostrarAviso(String mensaje) {
        lblAviso.setText("⚠ " + (mensaje == null ? "Error inesperado" : mensaje));
        lblAviso.setVisible(true);
        lblAviso.setManaged(true);
    }

    private void ocultarAviso() {
        lblAviso.setVisible(false);
        lblAviso.setManaged(false);
    }
}