package com.misgastos.controller;

import com.misgastos.diagnostico.CodigoError;
import com.misgastos.model.Turno;
import com.misgastos.service.ProgramacionService;
import com.misgastos.service.RepartoTurnosService;
import com.misgastos.service.RepartoTurnosService.FilaReparto;
import com.misgastos.service.TurnoService;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import com.misgastos.util.Formatos;
import javafx.beans.property.SimpleObjectProperty;

/**
 * Pestaña «Reparto» de Turnos (mejora 8): cuántos turnos, domingos, festivos y horas lleva cada
 * persona en el periodo elegido. Solo consulta. Se recalcula al abrir la pestaña.
 */
@Slf4j
@Component
public class RepartoTurnosController {

    private static final DateTimeFormatter FECHA = Formatos.FECHA;
    /** Más de 4 semanas sin domingo libre se marca en naranja. */
    private static final int SEMANAS_ALERTA = 4;

    /** Opciones del periodo: semanas hacia atrás desde el domingo de esta semana. */
    private static final Map<String, Function<LocalDate, LocalDate>> PERIODOS = new LinkedHashMap<>();
    static {
        PERIODOS.put("Últimas 4 semanas", fin -> fin.minusWeeks(4).plusDays(1));
        PERIODOS.put("Últimas 8 semanas", fin -> fin.minusWeeks(8).plusDays(1));
        PERIODOS.put("Últimos 3 meses", fin -> ProgramacionService.lunesDe(fin.minusMonths(3)));
        PERIODOS.put("Últimos 6 meses", fin -> ProgramacionService.lunesDe(fin.minusMonths(6)));
        PERIODOS.put("Este año", fin -> fin.withDayOfYear(1));
    }

    @FXML private ComboBox<String> cmbPeriodo;
    @FXML private Label lblRango;
    @FXML private Label lblDestacado;
    @FXML private TableView<FilaReparto> tablaReparto;

    @Autowired
    private RepartoTurnosService repartoService;
    @Autowired
    private TurnoService turnoService;

    @FXML
    public void initialize() {
        configurarPeriodo();
        limpiarResultados();
    }

    private void configurarPeriodo() {
        cmbPeriodo.setItems(FXCollections.observableArrayList(PERIODOS.keySet()));
        cmbPeriodo.setValue("Últimas 8 semanas");
        cmbPeriodo.valueProperty().addListener((o, a, b) -> cargar());
    }

    private void limpiarResultados() {
        // Se calcula cuando se elige la pestaña (GestionTurnosController), no al abrir Turnos
        lblDestacado.setText("");
        tablaReparto.getItems().clear();
    }

    @FXML
    private void handleActualizar() {
        cargar();
    }

    /** Recalcula el reparto del periodo elegido. Lo llama la pestaña al elegirse. */
    void cargar() {
        LocalDate hasta = ProgramacionService.lunesDe(LocalDate.now()).plusDays(6);
        LocalDate desde = PERIODOS.getOrDefault(cmbPeriodo.getValue(), fin -> fin.minusWeeks(8).plusDays(1))
                .apply(hasta);
        lblRango.setText("del " + desde.format(FECHA) + " al " + hasta.format(FECHA));
        try {
            List<FilaReparto> filas = repartoService.calcular(desde, hasta);
            armarColumnas(filas);
            tablaReparto.setItems(FXCollections.observableArrayList(filas));
            lblDestacado.setText(destacado(filas, hasta));
            log.debug("Reparto mostrado: {} personas", filas.size());
        } catch (Exception e) {
            log.error("No se pudo calcular el reparto de turnos", e);
            tablaReparto.getItems().clear();
            lblDestacado.setText("No se pudo calcular el reparto: " + CodigoError.texto(e));
        }
    }

    /** Una columna por turno activo (y por los inactivos que aparezcan en el periodo). */
    private void armarColumnas(List<FilaReparto> filas) {
        tablaReparto.getColumns().clear();
        TableColumn<FilaReparto, String> persona = new TableColumn<>("Persona");
        persona.setCellValueFactory(c -> new SimpleStringProperty(
                c.getValue().empleado().getNombre() + (c.getValue().empleado().isEsEncargada() ? " ★" : "")));
        persona.setPrefWidth(180);
        tablaReparto.getColumns().add(persona);

        List<Turno> turnos = new ArrayList<>();
        for (Turno t : turnoService.listarTodos()) {
            boolean aparece = filas.stream().anyMatch(f -> f.turnos(t.getId()) > 0);
            if (t.isActivo() || aparece) {
                turnos.add(t);
            }
        }
        turnos.sort(Comparator.comparingInt(Turno::getOrden));
        for (Turno t : turnos) {
            tablaReparto.getColumns().add(numero(t.getNombre(), f -> f.turnos(t.getId())));
        }
        tablaReparto.getColumns().add(numero("Domingos trabajados", FilaReparto::domingosTrabajados));
        tablaReparto.getColumns().add(numero("Domingos libres", FilaReparto::domingosLibres));
        tablaReparto.getColumns().add(numero("Festivos trabajados", FilaReparto::festivosTrabajados));

        TableColumn<FilaReparto, String> horas = new TableColumn<>("Horas");
        horas.setCellValueFactory(c -> new SimpleStringProperty(horas(c.getValue().minutos())));
        horas.setStyle("-fx-alignment: CENTER;");
        tablaReparto.getColumns().add(horas);

        TableColumn<FilaReparto, LocalDate> ultimo = new TableColumn<>("Último domingo libre");
        ultimo.setCellValueFactory(c -> new SimpleObjectProperty<>(c.getValue().ultimoDomingoLibre()));
        ultimo.setPrefWidth(150);
        ultimo.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(LocalDate fecha, boolean empty) {
                super.updateItem(fecha, empty);
                if (empty || getTableRow() == null || getTableRow().getItem() == null) {
                    setText(null);
                    setStyle("");
                    return;
                }
                setText(fecha == null ? "Ninguno en el último año" : fecha.format(FECHA));
                boolean atrasado = fecha == null || ChronoUnit.WEEKS.between(fecha, LocalDate.now()) > SEMANAS_ALERTA;
                setStyle("-fx-alignment: CENTER;" + (atrasado ? " -fx-text-fill: -warning-dark; -fx-font-weight: bold;" : ""));
            }
        });
        tablaReparto.getColumns().add(ultimo);
    }

    private static TableColumn<FilaReparto, String> numero(String titulo, Function<FilaReparto, Integer> valor) {
        TableColumn<FilaReparto, String> col = new TableColumn<>(titulo);
        col.setCellValueFactory(c -> new SimpleStringProperty(String.valueOf(valor.apply(c.getValue()))));
        col.setStyle("-fx-alignment: CENTER;");
        return col;
    }

    /** Quien lleva más tiempo sin domingo libre (la tabla ya viene en ese orden). */
    static String destacado(List<FilaReparto> filas, LocalDate hasta) {
        if (filas.isEmpty()) {
            return "";
        }
        FilaReparto primero = filas.get(0);
        String nombre = primero.empleado().getNombre();
        if (primero.ultimoDomingoLibre() == null) {
            return "Lleva más tiempo sin domingo libre: " + nombre + " (ninguno en el último año).";
        }
        long semanas = ChronoUnit.WEEKS.between(primero.ultimoDomingoLibre(), hasta);
        return "Lleva más tiempo sin domingo libre: " + nombre + " (último: "
                + primero.ultimoDomingoLibre().format(FECHA) + ", hace " + semanas
                + (semanas == 1 ? " semana)." : " semanas).");
    }

    /** 450 minutos = "7 h 30 min". */
    static String horas(int minutos) {
        int h = minutos / 60;
        int m = minutos % 60;
        return m == 0 ? h + " h" : h + " h " + m + " min";
    }
}
