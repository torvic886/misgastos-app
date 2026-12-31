package com.misgastos.controller;

import com.misgastos.diagnostico.CodigoError;
import com.misgastos.model.Empleado;
import com.misgastos.service.EmpleadoService;
import com.misgastos.service.HorasCambiadasService;
import com.misgastos.service.HorasCambiadasService.HoraCambiada;
import com.misgastos.service.HorasQuincenaService;
import com.misgastos.util.Avatares;
import com.misgastos.util.CeldaFila;
import com.misgastos.util.Formatos;
import com.misgastos.util.Visibilidad;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import javafx.beans.property.ReadOnlyStringProperty;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.scene.text.Text;
import javafx.util.StringConverter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/** Pestaña «Horas cambiadas» de Nómina (mejora 7). Solo consulta. */
@Slf4j
@Component
public class HorasCambiadasController {

    private static final Locale ES = new Locale("es", "CO");
    private static final String[] QUINCENAS = { "Primera (1 al 15)", "Segunda (16 al fin de mes)" };
    private static final DateTimeFormatter DIA = DateTimeFormatter.ofPattern("EEE dd/MM", ES);
    private static final DateTimeFormatter CUANDO = DateTimeFormatter.ofPattern("dd/MM HH:mm");

    @FXML private ComboBox<YearMonth> cmbMes;
    @FXML private ComboBox<String> cmbQuincena;
    @FXML private Button btnAnterior;
    @FXML private Button btnSiguiente;
    @FXML private Label lblPeriodo;
    @FXML private Label lblFechas;
    @FXML private Label lblAviso;
    @FXML private HBox cajaResumen;
    @FXML private VBox tarjetaMenos;
    @FXML private VBox tarjetaSinMotivo;
    @FXML private Label lblDias;
    @FXML private Label lblMas;
    @FXML private Label lblMenos;
    @FXML private Label lblSinMotivo;
    @FXML private TableView<HoraCambiada> tabla;
    @FXML private TableColumn<HoraCambiada, String> colPersona;
    @FXML private TableColumn<HoraCambiada, String> colFecha;
    @FXML private TableColumn<HoraCambiada, String> colTurno;
    @FXML private TableColumn<HoraCambiada, String> colHorario;
    @FXML private TableColumn<HoraCambiada, String> colReal;
    @FXML private TableColumn<HoraCambiada, String> colDiferencia;
    @FXML private TableColumn<HoraCambiada, String> colQuien;
    @FXML private TableColumn<HoraCambiada, String> colMotivo;

    @Autowired
    private HorasCambiadasService horasCambiadasService;
    @Autowired
    private EmpleadoService empleadoService;
    /** Carita de cada persona por su nombre; sin carita elegida se ven las iniciales. */
    private final Map<String, String> avatares = new HashMap<>();
    /** Mientras las flechas cambian mes y quincena a la vez, para calcular una sola vez. */
    private boolean cambiandoQuincena;

    /** Resumen de la fila elegida, para el encabezado de Nómina; vacío si no hay fila elegida. */
    private final ReadOnlyStringWrapper resumenSeleccion = new ReadOnlyStringWrapper("");

    public ReadOnlyStringProperty resumenSeleccionProperty() {
        return resumenSeleccion.getReadOnlyProperty();
    }

    @FXML
    public void initialize() {
        configurarSelectores();
        configurarTabla();
        limpiarResultados();
    }

    private void limpiarResultados() {
        tabla.getItems().clear();
        mostrarResumen(List.of());
        Visibilidad.mostrar(lblAviso, false);
    }

    /** La llama Nómina al elegir la pestaña. */
    public void recargar() {
        cargar();
    }

    @FXML
    private void handleActualizar() {
        cargar();
    }

    private void configurarSelectores() {
        YearMonth actual = YearMonth.now();
        List<YearMonth> meses = new ArrayList<>();
        for (int i = 12; i >= 0; i--) {
            meses.add(actual.minusMonths(i));
        }
        cmbMes.setItems(FXCollections.observableArrayList(meses));
        cmbMes.setConverter(new StringConverter<>() {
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
        colPersona.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().persona()));
        colFecha.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().fecha().format(DIA)));
        colTurno.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().turno()));
        colHorario.setCellValueFactory(c -> new SimpleStringProperty(
                c.getValue().horarioInicio() + " – " + c.getValue().horarioFin()));
        colReal.setCellValueFactory(c -> new SimpleStringProperty(
                c.getValue().realEntrada() + " – " + c.getValue().realSalida()));
        colDiferencia.setCellValueFactory(c -> new SimpleStringProperty(diferencia(c.getValue().diferenciaMin())));
        colQuien.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().usuario() == null ? "—"
                : c.getValue().usuario() + " · " + c.getValue().cambiadoEn().format(CUANDO)));
        colMotivo.setCellValueFactory(c -> new SimpleStringProperty(
                c.getValue().motivo() == null || c.getValue().motivo().isEmpty() ? "—" : c.getValue().motivo()));
        colPersona.setCellFactory(c -> new CeldaFila<>((h, celda) -> dibujoPersona(h)));
        colHorario.setCellFactory(c -> new CeldaFila<>((h, celda) ->
                etiqueta(h.horarioInicio() + " – " + h.horarioFin(), "cam-horario", null)));
        colReal.setCellFactory(c -> new CeldaFila<>((h, celda) -> dibujoGuardadas(h)));
        colDiferencia.setCellFactory(c -> new CeldaFila<>((h, celda) ->
                etiqueta(diferencia(h.diferenciaMin()), "insignia", claseDiferencia(h.diferenciaMin()))));
        colQuien.setCellFactory(c -> new CeldaFila<>((h, celda) -> dibujoQuien(h)));
        colMotivo.setCellFactory(c -> new CeldaFila<>((h, celda) -> dibujoMotivo(h)));
        colFecha.setComparator(Comparator.comparing(HorasCambiadasController::diaDelMes));
        colDiferencia.setComparator(Comparator.comparingInt(HorasCambiadasController::minutos));
        tabla.getSelectionModel().selectedItemProperty()
                .addListener((o, a, fila) -> resumenSeleccion.set(fila == null ? "" : textoResumen(fila)));
    }

    private static Label etiqueta(String texto, String clase, String otraClase) {
        Label etiqueta = new Label(texto);
        etiqueta.getStyleClass().add(clase);
        if (otraClase != null) {
            etiqueta.getStyleClass().add(otraClase);
        }
        return etiqueta;
    }

    private HBox dibujoPersona(HoraCambiada h) {
        HBox caja = new HBox(9, Avatares.dibujo(avatares.get(h.persona()), Avatares.iniciales(h.persona()), 28,
                "emp-iniciales"), etiqueta(h.persona(), "hq-nombre", null));
        caja.setAlignment(Pos.CENTER_LEFT);
        return caja;
    }

    /** Las horas guardadas, en negrita la que no es la del horario del turno. */
    private static HBox dibujoGuardadas(HoraCambiada h) {
        HBox caja = new HBox(hora(h.realEntrada(), h.horarioInicio()), etiqueta(" – ", "cam-hora", null),
                hora(h.realSalida(), h.horarioFin()));
        caja.setAlignment(Pos.CENTER);
        return caja;
    }

    private static Label hora(LocalTime guardada, LocalTime delTurno) {
        return etiqueta(guardada.toString(), "cam-hora", guardada.equals(delTurno) ? null : "cam-distinta");
    }

    private static String claseDiferencia(int minutos) {
        return minutos > 0 ? "cam-mas" : minutos < 0 ? "cam-menos" : "hq-nota";
    }

    private static Node dibujoQuien(HoraCambiada h) {
        if (h.usuario() == null) {
            return etiqueta("Sin registro", "insignia", "hq-nota");
        }
        VBox caja = new VBox(etiqueta(h.usuario(), "cam-texto", null),
                etiqueta(h.cambiadoEn().format(CUANDO), "emp-tiempo", null));
        caja.setAlignment(Pos.CENTER_LEFT);
        return caja;
    }

    /** «Falta el motivo» solo si alguien editó las horas; sin registro no hay a quién pedírselo. */
    private Node dibujoMotivo(HoraCambiada h) {
        if (sinMotivo(h)) {
            return h.usuario() == null ? etiqueta("—", "hq-cero", null) : etiqueta("Falta el motivo", "insignia", "hq-doble");
        }
        // Texto libre: si es largo pasa a otro renglón en lugar de cortarse
        Text motivo = new Text(h.motivo());
        motivo.getStyleClass().add("cam-motivo");
        motivo.wrappingWidthProperty().bind(colMotivo.widthProperty().subtract(22));
        return motivo;
    }

    private static boolean sinMotivo(HoraCambiada h) {
        return h.motivo() == null || h.motivo().isEmpty();
    }

    /** "jue 24/12" a 24: la tabla es de una sola quincena, así que basta el día para ordenar. */
    private static int diaDelMes(String dia) {
        return Integer.parseInt(dia.replaceAll("^.*?(\\d+)/.*$", "$1"));
    }

    /** "−1 h 30 min" a −90, para ordenar por tiempo y no por texto. */
    static int minutos(String diferencia) {
        int horas = diferencia.contains(" h") ? Integer.parseInt(diferencia.replaceAll("^\\D*(\\d+) h.*$", "$1")) : 0;
        int resto = diferencia.contains(" min") ? Integer.parseInt(diferencia.replaceAll("^.*?(\\d+) min$", "$1")) : 0;
        return (diferencia.startsWith("−") ? -1 : 1) * (horas * 60 + resto);
    }

    /** "Cristina · mié 12/09 · Turno 2 · 16:00 – 23:30 → 16:00 – 00:00 (+30 min) · motivo". */
    static String textoResumen(HoraCambiada h) {
        String motivo = h.motivo() == null || h.motivo().isEmpty() ? "sin motivo" : h.motivo();
        return h.persona() + " · " + h.fecha().format(DIA) + " · " + h.turno() + " · " + h.horarioInicio() + " – "
                + h.horarioFin() + " → " + h.realEntrada() + " – " + h.realSalida() + " ("
                + diferencia(h.diferenciaMin()) + ") · " + motivo;
    }

    private void cargar() {
        YearMonth mes = cmbMes.getValue();
        int quincena = cmbQuincena.getSelectionModel().getSelectedIndex() + 1;
        if (mes == null || quincena < 1) {
            return;
        }
        mostrarPeriodo(mes, quincena);
        try {
            avatares.clear();
            for (Empleado e : empleadoService.listarTodos()) {
                avatares.put(e.getNombre(), e.getAvatar());
            }
            List<HoraCambiada> filas = horasCambiadasService.calcular(mes, quincena);
            tabla.setItems(FXCollections.observableArrayList(filas));
            mostrarResumen(filas);
            Visibilidad.mostrar(lblAviso, false);
        } catch (Exception e) {
            log.error("No se pudo calcular el reporte de horas cambiadas", e);
            tabla.getItems().clear();
            mostrarResumen(List.of());
            lblAviso.setText("⚠ No se pudo calcular el reporte: " + CodigoError.texto(e));
            Visibilidad.mostrar(lblAviso, true);
        }
    }

    private void mostrarPeriodo(YearMonth mes, int quincena) {
        HorasQuincenaService.Quincena q = HorasQuincenaService.quincena(mes, quincena);
        lblPeriodo.setText((quincena == 1 ? "Primera" : "Segunda") + " quincena de "
                + cmbMes.getConverter().toString(mes).toLowerCase(ES));
        lblFechas.setText("·  del " + Formatos.FECHA.format(q.desde()) + " al " + Formatos.FECHA.format(q.hasta()));
        btnAnterior.setDisable(posicionQuincena() <= 0);
        btnSiguiente.setDisable(posicionQuincena() >= cmbMes.getItems().size() * 2 - 1);
    }

    /** Días y personas, horas de más y de menos, y los días sin motivo (también los que no tienen registro). */
    private void mostrarResumen(List<HoraCambiada> filas) {
        long personas = filas.stream().map(HoraCambiada::persona).distinct().count();
        int mas = filas.stream().mapToInt(h -> Math.max(0, h.diferenciaMin())).sum();
        int menos = filas.stream().mapToInt(h -> Math.min(0, h.diferenciaMin())).sum();
        long sinMotivo = filas.stream().filter(HorasCambiadasController::sinMotivo).count();
        lblDias.setText(filas.size() + (filas.size() == 1 ? " día · " : " días · ") + personas
                + (personas == 1 ? " persona" : " personas"));
        lblMas.setText(diferencia(mas));
        lblMenos.setText(diferencia(menos));
        lblSinMotivo.setText(String.valueOf(sinMotivo));
        colorear(tarjetaMenos, "cam-tarjeta-menos", menos < 0);
        colorear(tarjetaSinMotivo, "cam-tarjeta-aviso", sinMotivo > 0);
        Visibilidad.mostrar(cajaResumen, !filas.isEmpty());
    }

    /** Color solo si hay algo que mirar; en cero la tarjeta queda blanca. */
    private static void colorear(VBox tarjeta, String clase, boolean conColor) {
        tarjeta.getStyleClass().remove(clase);
        if (conColor) {
            tarjeta.getStyleClass().add(clase);
        }
    }

    /** +90 = "+1 h 30 min", −60 = "−1 h", 0 = "0". */
    static String diferencia(int minutos) {
        if (minutos == 0) {
            return "0";
        }
        int abs = Math.abs(minutos);
        String texto = abs / 60 == 0 ? abs + " min"
                : abs % 60 == 0 ? (abs / 60) + " h" : (abs / 60) + " h " + (abs % 60) + " min";
        return (minutos > 0 ? "+" : "−") + texto;
    }
}
