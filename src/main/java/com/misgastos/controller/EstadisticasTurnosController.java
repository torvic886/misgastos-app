package com.misgastos.controller;

import com.misgastos.diagnostico.CodigoError;
import com.misgastos.service.EstadisticasService;
import com.misgastos.service.EstadisticasService.TableroTurnos;
import com.misgastos.util.Graficos;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * Pestaña «Estadísticas» de Turnos (DEC-045): indicadores, barra de días por persona y rankings de
 * horas, noches, días seguidos y domingos. Solo consulta; se recalcula al abrirla.
 */
@Slf4j
@Component
public class EstadisticasTurnosController {

    /** El índice 0 y 1 son las quincenas; el 2, el mes completo. */
    private static final String[] PERIODOS = { "Primera quincena (1 al 15)", "Segunda quincena (16 al fin)",
            "Mes completo" };

    @FXML private ComboBox<YearMonth> cmbMes;
    @FXML private ComboBox<String> cmbPeriodo;
    @FXML private Label lblActualizado;
    @FXML private Label lblAviso;
    @FXML private VBox boxContenido;

    @Autowired
    private EstadisticasService estadisticasService;

    @FXML
    public void initialize() {
        log.debug("Inicializando estadísticas de turnos");
        configurarFiltros();
    }

    private void configurarFiltros() {
        SelectorMes.configurar(cmbMes);
        cmbPeriodo.setItems(FXCollections.observableArrayList(PERIODOS));
        cmbPeriodo.getSelectionModel().select(LocalDate.now().getDayOfMonth() <= 15 ? 0 : 1);
        cmbMes.valueProperty().addListener((o, a, b) -> cargar());
        cmbPeriodo.valueProperty().addListener((o, a, b) -> cargar());
    }

    /** Se llama al abrir la pestaña. */
    public void recargar() {
        cargar();
    }

    @FXML
    private void handleActualizar() {
        cargar();
    }

    private void cargar() {
        YearMonth mes = cmbMes.getValue();
        int indice = cmbPeriodo.getSelectionModel().getSelectedIndex();
        if (mes == null || indice < 0) {
            return;
        }
        try {
            TableroTurnos t = estadisticasService.turnos(mes, indice == 2 ? 0 : indice + 1);
            String periodo = indice == 2 ? "En el mes" : "En la quincena";
            boxContenido.getChildren().setAll(
                    Graficos.filaIndicadores(t.indicadores()),
                    Graficos.tarjeta("¿Cómo se reparten los días?",
                            "Días del periodo de cada persona, por tipo de turno",
                            Graficos.repartoDias(t.mapa())),
                    Graficos.columnas(2,
                            Graficos.tarjeta("¿Quién trabaja más?", "Horas trabajadas · " + periodo.toLowerCase(Locale.ROOT),
                                    Graficos.ranking(t.rankingHoras(), Graficos.INDIGO)),
                            Graficos.tarjeta("¿Quién trasnocha más?", "Noches (turno 2) · " + periodo.toLowerCase(Locale.ROOT),
                                    Graficos.ranking(t.rankingNoches(), Graficos.VERDE)),
                            Graficos.tarjeta("¿Quién trabaja más días seguidos?",
                                    "Racha más larga sin descanso · " + periodo.toLowerCase(Locale.ROOT),
                                    Graficos.ranking(t.rankingSeguidos(), Graficos.NARANJA)),
                            Graficos.tarjeta("Domingos y festivos", "Trabajados · " + periodo.toLowerCase(Locale.ROOT),
                                    Graficos.ranking(t.rankingDomingos(), Graficos.ROSA))),
                    Graficos.conclusion(t.conclusion()));
            lblActualizado.setText("Actualizado a las "
                    + LocalTime.now().format(DateTimeFormatter.ofPattern("h:mm a", Locale.US)).toLowerCase(Locale.ROOT));
            ocultarAviso();
            log.debug("Estadísticas de turnos mostradas: {}", t.periodo());
        } catch (Exception e) {
            log.warn("No se pudieron calcular las estadísticas de turnos: {}", e.getMessage());
            boxContenido.getChildren().clear();
            mostrarAviso(CodigoError.texto(e));
        }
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
