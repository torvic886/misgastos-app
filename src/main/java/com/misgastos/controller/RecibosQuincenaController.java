package com.misgastos.controller;

import com.misgastos.diagnostico.CodigoError;
import com.misgastos.model.Empleado;
import com.misgastos.service.CalculadoraRecibo.Resultado;
import com.misgastos.service.HorasDiaService;
import com.misgastos.service.HorasQuincenaService;
import com.misgastos.service.ReciboService;
import com.misgastos.service.ReciboService.Recibo;
import com.misgastos.util.Avatares;
import com.misgastos.util.CeldaAcciones;
import com.misgastos.util.CeldaFila;
import com.misgastos.util.Formatos;
import com.misgastos.util.Visibilidad;
import javafx.beans.property.ReadOnlyStringProperty;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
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
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.ToLongFunction;
import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.TableRow;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

/** Pestaña "Recibos" de Nómina: devengado, deducciones y neto de cada empleado en la quincena. */
@Slf4j
@Component
public class RecibosQuincenaController {

    private static final Locale ES = new Locale("es", "CO");
    private static final String[] QUINCENAS = {"Primera (1 al 15)", "Segunda (16 al fin de mes)"};
    /** Con menos días que estos, los días de la persona salen en rojo. Solo es presentación. */
    private static final int DIAS_QUINCENA = 15;

    @FXML private ComboBox<YearMonth> cmbMes;
    @FXML private ComboBox<String> cmbQuincena;
    @FXML private Button btnAnterior;
    @FXML private Button btnSiguiente;
    @FXML private Label lblPeriodo;
    @FXML private Label lblFechas;
    @FXML private HBox cajaResumen;
    @FXML private Label lblDevengado;
    @FXML private Label lblDeducciones;
    @FXML private Label lblNeto;
    @FXML private Label lblAviso;
    @FXML private TableView<Recibo> tablaRecibos;
    @FXML private TableColumn<Recibo, String> colEmpleado;
    @FXML private TableColumn<Recibo, String> colSalario;
    @FXML private TableColumn<Recibo, String> colAuxilio;
    @FXML private TableColumn<Recibo, String> colExtras;
    /** Incapacidad y vacaciones pagadas aparte (DEC-019). */
    @FXML private TableColumn<Recibo, String> colIncapVac;
    @FXML private TableColumn<Recibo, String> colDevengado;
    @FXML private TableColumn<Recibo, String> colSalud;
    @FXML private TableColumn<Recibo, String> colPension;
    @FXML private TableColumn<Recibo, String> colNeto;
    @FXML private TableColumn<Recibo, Void> colAcciones;
    @FXML private HBox barraTotales;
    @FXML private Label lblTotEquipo;
    @FXML private Label lblTotSalario;
    @FXML private Label lblTotAuxilio;
    @FXML private Label lblTotIncapVac;
    @FXML private Label lblTotExtras;
    @FXML private Label lblTotDevengado;
    @FXML private Label lblTotSalud;
    @FXML private Label lblTotPension;
    @FXML private Label lblTotNeto;

    @Autowired
    private ReciboService reciboService;
    
    @Autowired
    private ApplicationContext springContext;

    private final ObservableList<Recibo> filas = FXCollections.observableArrayList();
    /** Mientras las flechas cambian mes y quincena a la vez, para calcular una sola vez. */
    private boolean cambiandoQuincena;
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
        cmbMes.valueProperty().addListener((o, a, b) -> alCambiarQuincena());
        cmbQuincena.valueProperty().addListener((o, a, b) -> alCambiarQuincena());
    }

    private void alCambiarQuincena() {
        if (!cambiandoQuincena) {
            cargar();
        }
    }

    @FXML
    private void handleAnterior() {
        moverQuincena(-1);
    }

    @FXML
    private void handleSiguiente() {
        moverQuincena(1);
    }

    /** Pasa a la quincena anterior o siguiente, dentro de los meses de la lista. */
    private void moverQuincena(int paso) {
        int destino = posicionQuincena() + paso;
        if (destino < 0 || destino >= cmbMes.getItems().size() * 2) {
            return;
        }
        cambiandoQuincena = true;
        try {
            cmbMes.getSelectionModel().select(destino / 2);
            cmbQuincena.getSelectionModel().select(destino % 2);
        } finally {
            cambiandoQuincena = false;
        }
        cargar();
    }

    /** Lugar de la quincena elegida contando todas las de la lista: 0 es la primera del mes más antiguo. */
    private int posicionQuincena() {
        return cmbMes.getSelectionModel().getSelectedIndex() * 2 + cmbQuincena.getSelectionModel().getSelectedIndex();
    }

    private void configurarTabla() {
        colEmpleado.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().empleado().getNombre()));
        colSalario.setCellValueFactory(c -> pesos(c.getValue().resultado().salario()));
        colAuxilio.setCellValueFactory(c -> pesos(c.getValue().resultado().auxilioTransporte()));
        colExtras.setCellValueFactory(c -> pesos(extras(c.getValue().resultado())));
        colIncapVac.setCellValueFactory(
                c -> pesos(c.getValue().resultado().incapacidad() + c.getValue().resultado().vacaciones()));
        colDevengado.setCellValueFactory(c -> pesos(c.getValue().resultado().totalDevengado()));
        colSalud.setCellValueFactory(c -> pesos(c.getValue().resultado().salud()));
        colPension.setCellValueFactory(c -> pesos(c.getValue().resultado().pension()));
        colNeto.setCellValueFactory(c -> pesos(c.getValue().resultado().neto()));
        colEmpleado.setCellFactory(c -> new CeldaFila<>((r, celda) -> dibujoEmpleado(r)));
        for (TableColumn<Recibo, String> columna : columnasDePesos()) {
            columna.setCellFactory(c -> new CeldaFila<>((r, celda) -> dibujoPesos(columna, r)));
            columna.setComparator(Comparator.comparingLong(RecibosQuincenaController::numero));
        }
        colAcciones.setCellFactory(c -> new CeldaAcciones<>("Ver recibo", this::verRecibo));
        configurarEncabezados();
        configurarTotales();
        tablaRecibos.setItems(filas);
        configurarMenuDeFila();
        tablaRecibos.getSelectionModel().selectedItemProperty()
                .addListener((o, a, fila) -> resumenSeleccion.set(fila == null ? "" : textoResumen(fila)));
    }

    private List<TableColumn<Recibo, String>> columnasDePesos() {
        return List.of(colSalario, colAuxilio, colIncapVac, colExtras, colDevengado, colSalud, colPension, colNeto);
    }

    private void configurarEncabezados() {
        titulo(colSalario, "Salario", "básico");
        titulo(colAuxilio, "Auxilio", "transporte");
        titulo(colIncapVac, "Incap. y vac.", "pagadas aparte");
        titulo(colExtras, "Extras", "y recargos");
        titulo(colDevengado, "Devengado", "total");
        titulo(colSalud, "Salud", "descuento");
        titulo(colPension, "Pensión", "descuento");
        titulo(colNeto, "Neto", "a pagar");
    }

    private static void titulo(TableColumn<?, ?> columna, String nombre, String detalle) {
        VBox caja = new VBox(etiqueta(nombre, "hq-sigla", null), etiqueta(detalle, "hq-significado", null));
        caja.setAlignment(Pos.CENTER_RIGHT);
        columna.setText("");
        columna.setGraphic(caja);
    }

    /** Cada total mide lo mismo que su columna, para quedar justo debajo. */
    private void configurarTotales() {
        lblTotEquipo.prefWidthProperty().bind(colEmpleado.widthProperty());
        List<Label> totales = etiquetasDeTotales();
        for (int i = 0; i < totales.size(); i++) {
            totales.get(i).prefWidthProperty().bind(columnasDePesos().get(i).widthProperty());
        }
    }

    private List<Label> etiquetasDeTotales() {
        return List.of(lblTotSalario, lblTotAuxilio, lblTotIncapVac, lblTotExtras, lblTotDevengado, lblTotSalud,
                lblTotPension, lblTotNeto);
    }

    private static Label etiqueta(String texto, String clase, String otraClase) {
        Label etiqueta = new Label(texto);
        etiqueta.getStyleClass().add(clase);
        if (otraClase != null) {
            etiqueta.getStyleClass().add(otraClase);
        }
        return etiqueta;
    }

    private static HBox dibujoEmpleado(Recibo r) {
        Empleado e = r.empleado();
        int dias = r.diasLiquidados();
        VBox textos = new VBox(etiqueta(e.getNombre(), "hq-nombre", null),
                etiqueta(dias + (dias == 1 ? " día" : " días"), "emp-tiempo", dias < DIAS_QUINCENA ? "rec-menos" : null));
        textos.setAlignment(Pos.CENTER_LEFT);
        HBox caja = new HBox(9, Avatares.dibujo(e.getAvatar(), Avatares.iniciales(e.getNombre()), 30, "emp-iniciales"),
                textos);
        caja.setAlignment(Pos.CENTER_LEFT);
        return caja;
    }

    private Label dibujoPesos(TableColumn<Recibo, String> columna, Recibo r) {
        String valor = columna.getCellData(r);
        String clase = columna == colNeto ? "rec-neto" : columna == colDevengado ? "rec-devengado" : null;
        return etiqueta(valor, "rec-valor", numero(valor) == 0 ? "hq-cero" : clase);
    }

    /** "$ 1.311.181" a 1311181, para ordenar por valor y no por texto. */
    private static long numero(String pesos) {
        return Long.parseLong(pesos.replaceAll("[^0-9-]", ""));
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
            TableRow<Recibo> fila = new TableRow<>();
            MenuItem ver = new MenuItem("Ver recibo");
            ver.setStyle("-fx-font-weight: bold;");
            ver.setOnAction(ev -> verRecibo(fila.getItem()));
            MenuItem horas = new MenuItem("Ver horas día por día");
            horas.setOnAction(ev -> verHoras(fila.getItem()));
            MenuItem exportar = new MenuItem("Exportar el recibo de esta persona…");
            exportar.setOnAction(ev -> abrirExportar(fila.getItem().empleado().getId()));
            MenuItem ayuda = new MenuItem("También: doble clic en la fila");
            ayuda.setDisable(true);
            ContextMenu menu = new ContextMenu(ver, horas, exportar,
                    new SeparatorMenuItem(), ayuda);
            fila.contextMenuProperty().bind(Bindings.when(fila.emptyProperty())
                    .then((ContextMenu) null).otherwise(menu));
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
            controller.mostrar(r, HorasDiaService.quincenaTexto(q.desde(), q.hasta()),
                    () -> Platform.runLater(() -> abrirExportar(id)));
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
        lblPeriodo.setText((indice == 0 ? "Primera" : "Segunda") + " quincena de "
                + cmbMes.getConverter().toString(mes).toLowerCase(ES));
        HorasQuincenaService.Quincena q = quincenaElegida();
        lblFechas.setText("·  del " + Formatos.FECHA.format(q.desde()) + " al " + Formatos.FECHA.format(q.hasta()));
        btnAnterior.setDisable(posicionQuincena() <= 0);
        btnSiguiente.setDisable(posicionQuincena() >= cmbMes.getItems().size() * 2 - 1);
        try {
            List<Recibo> resultado = reciboService.calcular(mes, indice + 1);
            filas.setAll(resultado);
            tablaRecibos.refresh();
            mostrarTotales(resultado);
            ocultarAviso();
            log.debug("Recibos mostrados: {} empleados", resultado.size());
        } catch (Exception e) {
            filas.clear();
            mostrarTotales(List.of());
            log.warn("No se pudieron calcular los recibos de la quincena: {}", e.getMessage());
            mostrarAviso(CodigoError.texto(e));
        }
    }

    private void mostrarTotales(List<Recibo> recibos) {
        long devengado = suma(recibos, Resultado::totalDevengado);
        long neto = suma(recibos, Resultado::neto);
        List<Long> totales = List.of(suma(recibos, Resultado::salario), suma(recibos, Resultado::auxilioTransporte),
                suma(recibos, r -> r.incapacidad() + r.vacaciones()), suma(recibos, RecibosQuincenaController::extras),
                devengado, suma(recibos, Resultado::salud), suma(recibos, Resultado::pension), neto);
        List<Label> etiquetas = etiquetasDeTotales();
        for (int i = 0; i < etiquetas.size(); i++) {
            etiquetas.get(i).setText(pesos(totales.get(i)).get());
        }
        lblDevengado.setText(pesos(devengado).get());
        lblDeducciones.setText(pesos(suma(recibos, Resultado::totalDeducciones)).get());
        lblNeto.setText(pesos(neto).get());
        if (!recibos.isEmpty()) {
            lblFechas.setText(lblFechas.getText() + "  ·  " + recibos.size()
                    + (recibos.size() == 1 ? " persona" : " personas"));
        }
        Visibilidad.mostrar(cajaResumen, !recibos.isEmpty());
        Visibilidad.mostrar(barraTotales, !recibos.isEmpty());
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