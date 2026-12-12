package com.misgastos.controller;

import com.misgastos.diagnostico.CodigoError;
import com.misgastos.model.Empleado;
import com.misgastos.service.HorasQuincenaService;
import com.misgastos.service.HorasQuincenaService.FilaHoras;
import com.misgastos.service.NovedadService;
import com.misgastos.service.NovedadesQuincena;
import com.misgastos.service.NovedadesQuincena.Resumen;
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
import java.util.function.ToIntFunction;
import com.misgastos.util.Formatos;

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
    private com.misgastos.service.ProgramacionService programacionService;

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
                    .collect(java.util.stream.Collectors.joining(", ")));
        }
        String observaciones = observaciones(f);
        if (!observaciones.isBlank()) {
            sb.append(" · ").append(observaciones);
        }
        return sb.toString();
    }

    /** Las novedades de la quincena y, si dobló, «Doble turno 24/12, 31/12». */
    private String observaciones(FilaHoras fila) {
        String novedades = resumenDe(fila).observaciones();
        List<LocalDate> dias = dobles.getOrDefault(fila.empleado().getId(), List.of());
        String doble = dias.isEmpty() ? "" : "Doble turno " + dias.stream()
                .map(d -> String.format("%02d/%02d", d.getDayOfMonth(), d.getMonthValue()))
                .collect(java.util.stream.Collectors.joining(", "));
        if (novedades == null || novedades.isBlank()) {
            return doble;
        }
        return doble.isEmpty() ? novedades : novedades + "; " + doble;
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
        lblPeriodo.setText("Periodo: del " + formatoFecha.format(q.desde()) + " al " + formatoFecha.format(q.hasta()));
        try {
            List<FilaHoras> resultado = horasService.calcular(q.desde(), q.hasta());
            resumenes = NovedadesQuincena.resumir(novedadService.listarEntre(q.desde(), q.hasta()), q.desde(),
                    q.hasta());
            dobles = programacionService.doblesTurnoEntre(q.desde(), q.hasta());
            filas.setAll(resultado);
            tablaHoras.refresh();
            mostrarTotales(resultado);
            ocultarAviso();
            log.debug("Horas por quincena mostradas: {} empleados, {} con novedades", resultado.size(),
                    resumenes.size());
        } catch (Exception e) {
            filas.clear();
            lblTotales.setText("");
            log.warn("No se pudieron calcular las horas de la quincena: {}", e.getMessage());
            mostrarAviso(CodigoError.texto(e));
        }
    }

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