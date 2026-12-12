package com.misgastos.controller;

import com.misgastos.diagnostico.CodigoError;
import com.misgastos.service.HorasCambiadasService;
import com.misgastos.service.HorasCambiadasService.HoraCambiada;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import javafx.beans.property.ReadOnlyStringProperty;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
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
    @FXML private Label lblResumen;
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
        lblResumen.setText("");
        tabla.getItems().clear();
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
        cmbMes.valueProperty().addListener((o, a, b) -> cargar());
        cmbQuincena.valueProperty().addListener((o, a, b) -> cargar());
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
        colDiferencia.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String texto, boolean empty) {
                super.updateItem(texto, empty);
                setText(empty ? null : texto);
                boolean mas = !empty && texto != null && texto.startsWith("+");
                boolean menos = !empty && texto != null && texto.startsWith("−");
                setStyle("-fx-alignment: CENTER;" + (mas ? " -fx-text-fill: -success; -fx-font-weight: bold;"
                        : menos ? " -fx-text-fill: -danger-dark; -fx-font-weight: bold;" : ""));
            }
        });
        colQuien.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().usuario() == null ? "—"
                : c.getValue().usuario() + " · " + c.getValue().cambiadoEn().format(CUANDO)));
        colMotivo.setCellValueFactory(c -> new SimpleStringProperty(
                c.getValue().motivo() == null || c.getValue().motivo().isEmpty() ? "—" : c.getValue().motivo()));
        tabla.getSelectionModel().selectedItemProperty()
                .addListener((o, a, fila) -> resumenSeleccion.set(fila == null ? "" : textoResumen(fila)));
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
        try {
            List<HoraCambiada> filas = horasCambiadasService.calcular(mes, quincena);
            tabla.setItems(FXCollections.observableArrayList(filas));
            lblResumen.setText(resumen(filas));
        } catch (Exception e) {
            log.error("No se pudo calcular el reporte de horas cambiadas", e);
            tabla.getItems().clear();
            lblResumen.setText("No se pudo calcular el reporte: " + CodigoError.texto(e));
        }
    }

    /** "3 días de 2 personas · +2 h 30 min · −1 h · 1 sin motivo". */
    static String resumen(List<HoraCambiada> filas) {
        if (filas.isEmpty()) {
            return "";
        }
        Set<String> personas = new LinkedHashSet<>();
        int mas = 0;
        int menos = 0;
        int sinMotivo = 0;
        for (HoraCambiada h : filas) {
            personas.add(h.persona());
            if (h.diferenciaMin() > 0) {
                mas += h.diferenciaMin();
            } else {
                menos += h.diferenciaMin();
            }
            if (h.motivo() == null || h.motivo().isEmpty()) {
                sinMotivo++;
            }
        }
        StringBuilder sb = new StringBuilder();
        sb.append(filas.size()).append(filas.size() == 1 ? " día" : " días").append(" de ").append(personas.size())
                .append(personas.size() == 1 ? " persona" : " personas");
        if (mas > 0) {
            sb.append(" · ").append(diferencia(mas)).append(" en total");
        }
        if (menos < 0) {
            sb.append(" · ").append(diferencia(menos)).append(" en total");
        }
        if (sinMotivo > 0) {
            sb.append(" · ").append(sinMotivo).append(sinMotivo == 1 ? " sin motivo" : " sin motivo");
        }
        return sb.toString();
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
