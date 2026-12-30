package com.misgastos.controller;

import com.misgastos.diagnostico.CodigoError;
import com.misgastos.model.Empleado;
import com.misgastos.service.HorasDiaService;
import com.misgastos.service.HorasQuincenaService;
import com.misgastos.service.HorasQuincenaService.FilaHoras;
import com.misgastos.service.NovedadService;
import com.misgastos.service.NovedadesQuincena;
import com.misgastos.service.NovedadesQuincena.Resumen;
import com.misgastos.service.ProgramacionService;
import com.misgastos.util.AvisoExportacion;
import javafx.beans.property.ReadOnlyStringProperty;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.Tooltip;
import javafx.util.StringConverter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.ToIntFunction;
import com.misgastos.util.Formatos;
import com.misgastos.util.NombreArchivo;
import java.io.File;
import java.time.LocalTime;
import java.util.HashSet;
import java.util.stream.Collectors;
import javafx.animation.FadeTransition;
import javafx.animation.PauseTransition;
import javafx.beans.binding.Bindings;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.TableRow;
import javafx.scene.shape.SVGPath;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.Window;
import javafx.util.Duration;
import org.springframework.context.ApplicationContext;

/** Pestaña "Horas por quincena" de Nómina: la tabla del papel (RN, HED, HEN, HDF, HFN y Observaciones). */
@Slf4j
@Component
public class HorasQuincenaController {

    private static final Locale ES = new Locale("es", "CO");
    private static final String[] QUINCENAS = {"Primera (1 al 15)", "Segunda (16 al fin de mes)"};
    /** Días de cada quincena, aunque haya descansos (como la tabla en papel). Las novedades los descuentan. */
    private static final int DIAS_QUINCENA = 15;
    
    /** El papel cuenta como RN todas las horas de noche, incluidas las extra nocturnas (HEN). */
    private static final boolean RN_INCLUYE_HEN = true;

    private int minRN(FilaHoras f) {
        return f.minRN() + (RN_INCLUYE_HEN ? f.minHEN() : 0);
    }

    @FXML private ComboBox<YearMonth> cmbMes;
    @FXML private ComboBox<String> cmbQuincena;
    @FXML private Label lblPeriodo;
    @FXML private Label lblAviso;
    @FXML private TableView<FilaHoras> tablaHoras;
    @FXML private TableColumn<FilaHoras, String> colEmpleado;
    @FXML private TableColumn<FilaHoras, String> colDiasTrabajados;
    @FXML private TableColumn<FilaHoras, String> colRN;
    @FXML private TableColumn<FilaHoras, String> colHED;
    @FXML private TableColumn<FilaHoras, String> colHEN;
    @FXML private TableColumn<FilaHoras, String> colHDF;
    @FXML private TableColumn<FilaHoras, String> colHFN;
    @FXML private TableColumn<FilaHoras, String> colObservaciones;
    @FXML private Label lblTotales;

    @Autowired
    private HorasQuincenaService horasService;
    @Autowired
    private NovedadService novedadService;
    @Autowired
    private ProgramacionService programacionService;
    @Autowired
    private ApplicationContext springContext;
    /** Quita el resaltado del periodo un momento después de cambiarlo. */
    private final PauseTransition finResaltado =
            new PauseTransition(Duration.millis(1600));

    private final ObservableList<FilaHoras> filas = FXCollections.observableArrayList();
    /** Resumen de la fila elegida, para el encabezado de Nómina; vacío si no hay fila elegida. */
    private final ReadOnlyStringWrapper resumenSeleccion = new ReadOnlyStringWrapper("");

    public ReadOnlyStringProperty resumenSeleccionProperty() {
        return resumenSeleccion.getReadOnlyProperty();
    }
    private Map<Long, Resumen> resumenes = new HashMap<>();
    /** Días de doble turno de cada persona en la quincena (DEC-042). */
    private Map<Long, List<LocalDate>> dobles = new HashMap<>();
    private final DecimalFormat formatoHoras = new DecimalFormat("0.##", DecimalFormatSymbols.getInstance(ES));
    private final DateTimeFormatter formatoFecha = Formatos.FECHA;

    {
        formatoHoras.setRoundingMode(RoundingMode.HALF_UP);
    }

    @FXML
    public void initialize() {
        log.debug("Inicializando la pestaña de horas por quincena");
        configurarSelectores();
        configurarTabla();
        cargar();
    }

    private void configurarSelectores() {
        YearMonth actual = YearMonth.now();
        List<YearMonth> meses = new ArrayList<>();
        // Desde 12 meses atrás hasta el mes siguiente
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

        // Los listeners van al final: así no se calcula varias veces mientras se preparan los combos
        cmbMes.valueProperty().addListener((o, a, b) -> cargar());
        cmbQuincena.valueProperty().addListener((o, a, b) -> cargar());
    }

    private void configurarTabla() {
        configurarMenuDeFila();
        colEmpleado.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().empleado().getNombre()));
        colDiasTrabajados.setCellValueFactory(c -> new SimpleStringProperty(String.valueOf(diasTrabajados(c.getValue()))));
        colRN.setCellValueFactory(c -> new SimpleStringProperty(horas(minRN(c.getValue()))));
        colHED.setCellValueFactory(c -> new SimpleStringProperty(horas(c.getValue().minHED())));
        colHEN.setCellValueFactory(c -> new SimpleStringProperty(horas(c.getValue().minHEN())));
        colHDF.setCellValueFactory(c -> new SimpleStringProperty(horas(c.getValue().minHDF())));
        colHFN.setCellValueFactory(c -> new SimpleStringProperty(horas(c.getValue().minHFN())));
        colObservaciones.setCellValueFactory(c -> new SimpleStringProperty(observaciones(c.getValue())));
        colObservaciones.setCellFactory(col -> new TableCell<FilaHoras, String>() {
            @Override
            protected void updateItem(String texto, boolean empty) {
                super.updateItem(texto, empty);
                setText(empty ? null : texto);
                if (empty || texto == null || texto.isBlank()) {
                    setTooltip(null);
                } else {
                    Tooltip tip = new Tooltip(texto);
                    tip.setWrapText(true);
                    tip.setMaxWidth(320);
                    setTooltip(tip);
                }
            }
        });
        filas.clear();
        tablaHoras.setItems(filas);
        tablaHoras.getSelectionModel().selectedItemProperty()
                .addListener((o, a, fila) -> resumenSeleccion.set(fila == null ? "" : textoResumen(fila)));
    }

    private int diasTrabajados(FilaHoras fila) {
        return Math.max(0, DIAS_QUINCENA - resumenDe(fila).diasDescontados());
    }

    /** "Cristina Arévalo · 15 días · 13 turnos · RN 28 h · … · Descansos: 4, 8, 15 · observaciones". */
    private String textoResumen(FilaHoras f) {
        StringBuilder sb = new StringBuilder(f.empleado().getNombre())
                .append(" · ").append(diasTrabajados(f)).append(" días · ")
                .append(f.diasConTurno()).append(f.diasConTurno() == 1 ? " turno" : " turnos")
                .append(" · RN ").append(horas(minRN(f))).append(" h · HED ").append(horas(f.minHED()))
                .append(" h · HEN ").append(horas(f.minHEN())).append(" h · HDF ").append(horas(f.minHDF()))
                .append(" h · HFN ").append(horas(f.minHFN())).append(" h");
        if (!f.descansos().isEmpty()) {
            sb.append(" · Descansos: ").append(f.descansos().stream().map(d -> String.valueOf(d.getDayOfMonth()))
                    .collect(Collectors.joining(", ")));
        }
        String observaciones = observaciones(f);
        if (!observaciones.isBlank()) {
            sb.append(" · ").append(observaciones);
        }
        return sb.toString();
    }

    /** Las novedades de la quincena y, si dobló, «Doble turno 24/12, 31/12». */
    private String observaciones(FilaHoras fila) {
        return HorasDiaService.observaciones(resumenDe(fila).observaciones(),
                dobles.getOrDefault(fila.empleado().getId(), List.of()));
    }

    /** Clic derecho «Ver horas día por día» o doble clic en la fila (DEC-043). */
    private void configurarMenuDeFila() {
        tablaHoras.setRowFactory(t -> {
            TableRow<FilaHoras> fila = new TableRow<>();
            MenuItem ver = new MenuItem("Ver horas día por día");
            ver.setOnAction(ev -> abrirHorasDia(fila.getItem()));
            MenuItem exportar = new MenuItem("Exportar horas a PDF…");
            exportar.setOnAction(ev -> abrirExportar(Set.of(fila.getItem().empleado().getId())));
            ver.setGraphic(iconoMenu("M3 5h2v2H3V5zm4 0h14v2H7V5zM3 11h2v2H3v-2zm4 0h14v2H7v-2zm-4 6h2v2H3v-2zm4 0h14v2H7v-2z"));
            ver.setStyle("-fx-font-weight: bold;");
            exportar.setGraphic(iconoMenu("M14 2H6c-1.1 0-2 .9-2 2v16c0 1.1.9 2 2 2h12c1.1 0 2-.9 2-2V8l-6-6zm-1 7V3.5L18.5 9H13zM8 13h8v2H8v-2zm0 4h8v2H8v-2z"));
            MenuItem ayuda = new MenuItem("También: doble clic en la fila");
            ayuda.setDisable(true);
            ContextMenu menu = new ContextMenu(ver, exportar,
                    new SeparatorMenuItem(), ayuda);
            fila.contextMenuProperty().bind(Bindings
                    .when(fila.emptyProperty()).then((ContextMenu) null).otherwise(menu));
            fila.setOnMouseClicked(ev -> {
                if (ev.getClickCount() == 2 && !fila.isEmpty()) {
                    abrirHorasDia(fila.getItem());
                }
            });
            return fila;
        });
    }

    private static SVGPath iconoMenu(String contenido) {
        SVGPath icono = new SVGPath();
        icono.setContent(contenido);
        icono.setScaleX(0.7);
        icono.setScaleY(0.7);
        icono.setStyle("-fx-fill: #4F46E5;");
        return icono;
    }

    private void abrirHorasDia(FilaHoras fila) {
        HorasQuincenaService.Quincena q = quincenaElegida();
        if (fila == null || q == null) {
            return;
        }
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/modal-horas-dia.fxml"));
            loader.setControllerFactory(springContext::getBean);
            Parent root = loader.load();
            ModalHorasDiaController controller = loader.getController();
            controller.mostrar(q.desde(), q.hasta(), fila.empleado().getId());
            Stage stage = new Stage();
            stage.setTitle("Horas día por día");
            stage.initOwner(tablaHoras.getScene().getWindow());
            stage.initModality(Modality.APPLICATION_MODAL);
            stage.setScene(new Scene(root));
            stage.getScene().getStylesheets().add(getClass().getResource("/css/styles.css").toExternalForm());
            stage.showAndWait();
        } catch (Exception e) {
            log.error("No se pudo abrir la ventana de horas día por día", e);
            mostrarAviso("No se pudo abrir la ventana: " + CodigoError.texto(e));
        }
    }

    @FXML
    private void handleExportarPdf() {
        FilaHoras elegida = tablaHoras.getSelectionModel().getSelectedItem();
        abrirExportar(elegida == null
                ? filas.stream().map(f -> f.empleado().getId()).collect(Collectors.toSet())
                : Set.of(elegida.empleado().getId()));
    }

    private void abrirExportar(Set<Long> marcados) {
        HorasQuincenaService.Quincena q = quincenaElegida();
        if (q == null || filas.isEmpty()) {
            return;
        }
        ModalExportarHorasDiaController.abrir(springContext, tablaHoras.getScene().getWindow(), q.desde(), q.hasta(),
                filas.stream().map(FilaHoras::empleado).toList(), marcados);
    }

    @Autowired
    private HorasDiaService horasDiaService;

    @FXML
    private void handleExportarTablaQuincena() {
        int indice = cmbQuincena.getSelectionModel().getSelectedIndex();
        if (indice >= 0) {
            exportarTabla(indice + 1);
        }
    }

    @FXML
    private void handleExportarTablaMes() {
        exportarTabla(0);
    }

    /** La tabla en PDF: quincena 1 o 2; 0 = mes completo. */
    private void exportarTabla(int quincena) {
        YearMonth mes = cmbMes.getValue();
        if (mes == null) {
            return;
        }
        ocultarAviso();
        Window ventana = tablaHoras.getScene().getWindow();
        String parte = quincena == 0 ? "mes completo" : quincena == 1 ? "1a quincena" : "2a quincena";
        String nombreMes = NombreArchivo.mesAnio(mes);
        File archivo = NombreArchivo.elegir(ventana, "Exportar tabla de horas a PDF",
                NombreArchivo.armar("Horas por quincena", "", parte, nombreMes), "pdf");
        if (archivo == null) {
            return;
        }
        try {
            Set<Long> personas = new HashSet<>();
            for (int n = 1; n <= 2; n++) {
                if (quincena == 0 || quincena == n) {
                    HorasQuincenaService.Quincena q = HorasQuincenaService.quincena(mes, n);
                    horasDiaService.resumen(q.desde(), q.hasta())
                            .forEach(f -> personas.add(f.empleado().getId()));
                }
            }
            if (!horasDiaService.exportarResumenPdf(mes, quincena, personas, archivo)) {
                mostrarAviso("No hay horas para exportar");
                return;
            }
            AvisoExportacion.mostrar(ventana, "Horas exportadas",
                    "Tabla de horas  \u00b7  " + parte + " de " + nombreMes + "  \u00b7  " + personas.size()
                            + (personas.size() == 1 ? " persona" : " personas"),
                    archivo);
        } catch (Exception e) {
            log.error("No se pudo exportar la tabla de horas", e);
            mostrarAviso("Revise que el archivo no este abierto en otro programa. " + CodigoError.texto(e));
        }
    }

    private HorasQuincenaService.Quincena quincenaElegida() {
        YearMonth mes = cmbMes.getValue();
        int indice = cmbQuincena.getSelectionModel().getSelectedIndex();
        return mes == null || indice < 0 ? null : HorasQuincenaService.quincena(mes, indice + 1);
    }

    private Resumen resumenDe(FilaHoras fila) {
        Empleado e = fila.empleado();
        return resumenes.getOrDefault(e.getId(), Resumen.VACIO);
    }

    @FXML
    private void handleActualizar() {
        cargar();
    }

    /** Se llama al abrir la pestaña, para que muestre los parámetros, la programación y las novedades más recientes. */
    public void recargar() {
        log.debug("Recargando las horas por quincena al abrir la pestaña");
        cargar();
    }

    private void cargar() {
        YearMonth mes = cmbMes.getValue();
        int indice = cmbQuincena.getSelectionModel().getSelectedIndex();
        if (mes == null || indice < 0) {
            return;
        }
        HorasQuincenaService.Quincena q = HorasQuincenaService.quincena(mes, indice + 1);
        lblPeriodo.setText("Mostrando: " + (indice == 0 ? "primera" : "segunda") + " quincena de "
                + cmbMes.getConverter().toString(mes).toLowerCase(ES) + "  ·  del " + formatoFecha.format(q.desde())
                + " al " + formatoFecha.format(q.hasta()) + "  ·  actualizado a las "
                + LocalTime.now().format(DateTimeFormatter.ofPattern("h:mm:ss a", Locale.US)).toLowerCase(ES));
        try {
            List<FilaHoras> resultado = horasService.calcular(q.desde(), q.hasta());
            resumenes = NovedadesQuincena.resumir(novedadService.listarEntre(q.desde(), q.hasta()), q.desde(),
                    q.hasta());
            dobles = programacionService.doblesTurnoEntre(q.desde(), q.hasta());
            filas.setAll(resultado);
            tablaHoras.refresh();
            mostrarTotales(resultado);
            ocultarAviso();
            resaltarCambio();
            log.debug("Horas por quincena mostradas: {} empleados, {} con novedades", resultado.size(),
                    resumenes.size());
        } catch (Exception e) {
            filas.clear();
            lblTotales.setText("");
            log.warn("No se pudieron calcular las horas de la quincena: {}", e.getMessage());
            mostrarAviso(CodigoError.texto(e));
        }
    }

    /**
     * Al cambiar de mes o quincena (o al actualizar) la tabla aparece de nuevo con un desvanecido y el
     * periodo se resalta un momento, para que se note que los datos cambiaron.
     */
    private void resaltarCambio() {
        FadeTransition aparecer = new FadeTransition(Duration.millis(450),
                tablaHoras);
        aparecer.setFromValue(0.15);
        aparecer.setToValue(1);
        aparecer.play();
        lblPeriodo.setStyle(ESTILO_PERIODO + " -fx-background-color: #C7D2FE; -fx-border-color: #4F46E5;");
        finResaltado.setOnFinished(ev -> lblPeriodo.setStyle(ESTILO_PERIODO));
        finResaltado.playFromStart();
    }

    private static final String ESTILO_PERIODO = "-fx-font-size: 13px; -fx-font-weight: bold; -fx-text-fill: #3730A3; "
            + "-fx-background-color: #EEF2FF; -fx-border-color: #C7D2FE; -fx-border-radius: 8; "
            + "-fx-background-radius: 8; -fx-padding: 5 12;";

    private void mostrarTotales(List<FilaHoras> resultado) {
        lblTotales.setText("Total del equipo: RN " + horas(suma(resultado, this::minRN))
                + " h · HED " + horas(suma(resultado, FilaHoras::minHED))
                + " h · HEN " + horas(suma(resultado, FilaHoras::minHEN))
                + " h · HDF " + horas(suma(resultado, FilaHoras::minHDF))
                + " h · HFN " + horas(suma(resultado, FilaHoras::minHFN)) + " h");
    }

    private int suma(List<FilaHoras> resultado, ToIntFunction<FilaHoras> campo) {
        return resultado.stream().mapToInt(campo).sum();
    }

    /** Minutos a horas en decimales con coma: 450 pasa a "7,5". */
    private String horas(int minutos) {
        return formatoHoras.format(HorasQuincenaService.aHoras(minutos));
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