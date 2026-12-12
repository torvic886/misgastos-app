package com.misgastos.controller;

import com.misgastos.diagnostico.CodigoError;
import com.misgastos.service.EstadisticasService;
import com.misgastos.service.EstadisticasService.TableroNomina;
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
 * Pestaña «Estadísticas» de Nómina (DEC-045): indicadores con variación, tendencia del devengado,
 * composición, ranking del neto y horas de recargo por persona. Solo consulta; se recalcula al abrirla.
 */
@Slf4j
@Component
public class EstadisticasNominaController {

    private static final String[] PERIODOS = { "Primera quincena (1 al 15)", "Segunda quincena (16 al fin)" };

    @FXML private ComboBox<YearMonth> cmbMes;
    @FXML private ComboBox<String> cmbPeriodo;
    @FXML private Label lblActualizado;
    @FXML private Label lblAviso;
    @FXML private VBox boxContenido;

    @Autowired
    private EstadisticasService estadisticasService;

    @FXML
    public void initialize() {
        log.debug("Inicializando estadísticas de nómina");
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
            TableroNomina t = estadisticasService.nomina(mes, indice + 1);
            boxContenido.getChildren().setAll(
                    Graficos.filaIndicadores(t.indicadores()),
                    Graficos.columnas(2,
                            Graficos.tarjeta("Tendencia del devengado", "Últimas quincenas, en millones de pesos",
                                    Graficos.tendencia(t.tendencia())),
                            Graficos.tarjeta("¿En qué se va la nómina?", "Composición del devengado de la quincena",
                                    Graficos.dona(t.composicion(), devengado(t))),
                            Graficos.tarjeta("Ranking: neto a pagar", "Quién recibe más esta quincena",
                                    Graficos.ranking(t.rankingNeto(), Graficos.INDIGO)),
                            Graficos.tarjeta("Horas de recargo por persona", "De qué está hecho cada recargo",
                                    Graficos.recargos(t.recargos()),
                                    Graficos.leyenda(Graficos.COLORES_RECARGOS, Graficos.NOMBRES_RECARGOS))),
                    Graficos.conclusion(t.conclusion()));
            lblActualizado.setText("Actualizado a las "
                    + LocalTime.now().format(DateTimeFormatter.ofPattern("h:mm a", Locale.US)).toLowerCase(Locale.ROOT));
            ocultarAviso();
            log.debug("Estadísticas de nómina mostradas: {}", t.periodo());
        } catch (Exception e) {
            log.warn("No se pudieron calcular las estadísticas de nómina: {}", e.getMessage());
            boxContenido.getChildren().clear();
            mostrarAviso(CodigoError.texto(e));
        }
    }

    /** «$7,07 M» para el centro de la dona. */
    private static String devengado(TableroNomina t) {
        long total = t.composicion().stream().mapToLong(EstadisticasService.Parte::valor).sum();
        return "$" + String.format(new Locale("es", "CO"), "%.2f", total / 1_000_000.0) + " M";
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
