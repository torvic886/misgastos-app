package com.misgastos.controller;

import com.misgastos.model.Ventana;
import com.misgastos.service.GastoService;
import com.misgastos.service.PresupuestoService;
import com.misgastos.service.ResumenInicioService;
import com.misgastos.service.ResumenInicioService.Destino;
import com.misgastos.service.ResumenInicioService.Negocio;
import com.misgastos.service.ResumenInicioService.Pendiente;
import com.misgastos.service.TableroBiService.FilaEquipo;
import java.util.function.Consumer;
import java.util.function.Predicate;
import javafx.scene.Cursor;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.chart.BarChart;
import javafx.scene.chart.LineChart;
import javafx.scene.chart.NumberAxis;
import javafx.scene.chart.PieChart;
import javafx.scene.chart.XYChart;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Rectangle;
import javafx.util.StringConverter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;
import java.time.DayOfWeek;
import javafx.geometry.Insets;
import javafx.scene.paint.Color;

@Slf4j
@Component
public class InicioController {

    private static final Locale CO = Locale.forLanguageTag("es-CO");

    @FXML private Label lblTotalHoy;
    @FXML private Label lblTotalSemana;
    @FXML private Label lblTotalMes;
    @FXML private Label lblTotalAnio;

    @FXML private Label lblCambioHoy;
    @FXML private Label lblCambioSemana;
    @FXML private Label lblCambioMes;
    @FXML private Label lblCambioAnio;

    @FXML private HBox hboxCambioHoy;
    @FXML private HBox hboxCambioSemana;
    @FXML private HBox hboxCambioMes;
    @FXML private HBox hboxCambioAnio;

    @FXML private VBox vboxTopProductos;
    @FXML private VBox vboxCategorias;
    @FXML private VBox vboxLeyendaCategorias;

    @FXML private HBox panelEncabezado;
    @FXML private VBox panelPresupuestos;
    @FXML private FlowPane flowPresupuestos;
    @FXML private Label lblPresupuestoResumen;

    @FXML private Button btnVerHistorial;
    @FXML private Button btnBuscarEditar;
    private Runnable alVerHistorial;
    private Runnable alBuscarEditar;

    @FXML private BarChart<String, Number> chartUltimosDias;
    @FXML private PieChart chartCategorias;
    @FXML private LineChart<String, Number> chartTendencia;
    @FXML private NumberAxis ejeY;
    @FXML private NumberAxis ejeTendencia;
    @FXML private Label lblTotalCentro;
    private Map<LocalDate, BigDecimal> totalesDia = Map.of();
    private Map<String, BigDecimal> categorias = Map.of();

    @Autowired
    private GastoService gastoService;

    @Autowired
    private PresupuestoService presupuestoService;

    @Autowired
    private ResumenInicioService resumenInicioService;

    // ===== El negocio de un vistazo y pendientes (DEC-060): solo con el permiso de negocios =====
    @FXML private VBox cardHoy;
    @FXML private VBox cardSemana;
    @FXML private VBox cardAnio;
    @FXML private VBox cardUtilidad;
    @FXML private VBox cardResultado;
    @FXML private VBox cardAlertas;
    @FXML private Label lblTituloMes;
    @FXML private Label lblSubtitulo;
    @FXML private Label lblDetalleGastos;
    @FXML private Label lblUtilidad;
    @FXML private Label lblCambioUtilidad;
    @FXML private HBox hboxCambioUtilidad;
    @FXML private Label lblResultado;
    @FXML private Label lblAlertas;
    @FXML private Label lblDetalleAlertas;
    @FXML private VBox panelPendientes;
    @FXML private VBox panelTareas;
    @FXML private VBox vboxTareas;
    @FXML private Label lblEstadoTareas;
    @FXML private VBox vboxPendientes;
    @FXML private VBox cardUltimosDias;
    @FXML private HBox leyendaTendencia;
    @FXML private TabPane tabsListas;
    private XYChart.Series<String, Number> serieGastos;
    private Predicate<Ventana> permitida = v -> false;
    private Consumer<Destino> abrir = d -> { };

    @FXML
    public void initialize() {
        configurarFormatoEjes();
        consultarDatos();

        cargarIndicadores();
        cargarTopProductos();
        cargarCategoriasResumen(categorias);
        cargarGraficoUltimosDias();
        cargarGraficoCategorias(categorias);
        cargarTendenciaMensual();
        cargarPresupuestos();
    }
    
    /** Los ejes de los gráficos muestran pesos colombianos. */
    private void configurarFormatoEjes() {
        StringConverter<Number> conversorPesos = new StringConverter<>() {
            @Override public String toString(Number n) {
                return formatearMonto(BigDecimal.valueOf(n.doubleValue()));
            }
            @Override public Number fromString(String s) { return null; }
        };
        ejeY.setTickLabelFormatter(conversorPesos);
        ejeTendencia.setTickLabelFormatter(conversorPesos);
    }

    /** Las consultas de Inicio: los totales por día y las categorías se piden una sola vez. */
    private void consultarDatos() {
        LocalDate hoy = LocalDate.now();
        totalesDia = gastoService.totalesPorDia(
                hoy.minusYears(1).withDayOfYear(1),
                hoy.with(TemporalAdjusters.lastDayOfYear()).plusDays(7));
        categorias = gastoService.obtenerGastosPorCategoria();
    }

    /** Lo llama el Dashboard al cargar Inicio: decide qué botones se ven y qué hacen. */
    public void configurarAcciones(boolean verHistorial, boolean buscarEditar,
                                   Runnable alHistorial, Runnable alBuscar) {
        this.alVerHistorial = alHistorial;
        this.alBuscarEditar = alBuscar;
        if (btnVerHistorial != null) {
            btnVerHistorial.setVisible(verHistorial);
            btnVerHistorial.setManaged(verHistorial);
        }
        if (btnBuscarEditar != null) {
            btnBuscarEditar.setVisible(buscarEditar);
            btnBuscarEditar.setManaged(buscarEditar);
        }
    }

    @FXML
    private void handleVerHistorial() {
        if (alVerHistorial != null) alVerHistorial.run();
    }

    @FXML
    private void handleBuscarEditar() {
        if (alBuscarEditar != null) alBuscarEditar.run();
    }

    // ==================== TARJETAS ====================

    private void cargarIndicadores() {
        LocalDate hoy = LocalDate.now();

        BigDecimal totalHoy = total(hoy, hoy);
        lblTotalHoy.setText(formatearMonto(totalHoy));
        LocalDate ayer = hoy.minusDays(1);
        actualizarCambio(lblCambioHoy, hboxCambioHoy, totalHoy,
                total(ayer, ayer));

        LocalDate inicioSemana = hoy.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        LocalDate finSemana = hoy.with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY));
        BigDecimal totalSemana = total(inicioSemana, finSemana);
        lblTotalSemana.setText(formatearMonto(totalSemana));
        actualizarCambio(lblCambioSemana, hboxCambioSemana, totalSemana,
                total(inicioSemana.minusWeeks(1), finSemana.minusWeeks(1)));

        LocalDate inicioMes = hoy.withDayOfMonth(1);
        LocalDate finMes = hoy.with(TemporalAdjusters.lastDayOfMonth());
        BigDecimal totalMes = total(inicioMes, finMes);
        lblTotalMes.setText(formatearMonto(totalMes));
        actualizarCambio(lblCambioMes, hboxCambioMes, totalMes,
                total(inicioMes.minusMonths(1), inicioMes.minusDays(1)));

        LocalDate inicioAnio = hoy.withDayOfYear(1);
        LocalDate finAnio = hoy.with(TemporalAdjusters.lastDayOfYear());
        BigDecimal totalAnio = total(inicioAnio, finAnio);
        lblTotalAnio.setText(formatearMonto(totalAnio));
        actualizarCambio(lblCambioAnio, hboxCambioAnio, totalAnio,
                total(inicioAnio.minusYears(1), finAnio.minusYears(1)));
    }

    private void actualizarCambio(Label label, HBox container, BigDecimal actual, BigDecimal anterior) {
        container.getStyleClass().removeAll("stat-change-positive", "stat-change-negative", "stat-change-neutral");

        if (anterior.compareTo(BigDecimal.ZERO) == 0) {
            label.setText("Sin datos previos");
            container.getStyleClass().add("stat-change-neutral");
            return;
        }

        BigDecimal diferencia = actual.subtract(anterior);
        BigDecimal porcentaje = diferencia.divide(anterior, 4, RoundingMode.HALF_UP)
                                         .multiply(BigDecimal.valueOf(100));

        String simbolo = diferencia.signum() >= 0 ? "\u2191" : "\u2193";
        label.setText(String.format(CO, "%s %.1f%% vs. anterior", simbolo, Math.abs(porcentaje.doubleValue())));

        if (diferencia.signum() > 0) {
            container.getStyleClass().add("stat-change-negative");   // más gasto = rojo
        } else if (diferencia.signum() < 0) {
            container.getStyleClass().add("stat-change-positive");   // menos gasto = verde
        } else {
            container.getStyleClass().add("stat-change-neutral");
        }
    }

    // ==================== LISTAS (PESTAÑAS) ====================

    private void cargarTopProductos() {
        List<Map<String, Object>> topProductos = gastoService.obtenerTopProductos(10);
        vboxTopProductos.getChildren().clear();

        int posicion = 1;
        for (Map<String, Object> item : topProductos) {
            String producto = (String) item.get("producto");
            BigDecimal total = (BigDecimal) item.get("total");

            Label lblPosicion = new Label(posicion + ".");
            lblPosicion.setMinWidth(22);
            lblPosicion.setStyle("-fx-font-size: 11px; -fx-font-weight: bold; -fx-text-fill: -text-subtle;");

            Label lblProducto = new Label(producto);
            lblProducto.setMaxWidth(Double.MAX_VALUE);
            lblProducto.setStyle("-fx-font-size: 11px; -fx-text-fill: -text-label;");
            HBox.setHgrow(lblProducto, Priority.ALWAYS);

            Label lblTotal = new Label(formatearMonto(total));
            lblTotal.setStyle("-fx-font-size: 11px; -fx-font-weight: bold; -fx-text-fill: -text-body;");

            HBox fila = new HBox(8, lblPosicion, lblProducto, lblTotal);
            fila.setAlignment(Pos.CENTER_LEFT);
            vboxTopProductos.getChildren().add(fila);
            posicion++;
        }

        if (topProductos.isEmpty()) {
            Label vacio = new Label("No hay productos registrados");
            vacio.setStyle("-fx-text-fill: -text-subtle; -fx-font-style: italic; -fx-font-size: 11px;");
            vboxTopProductos.getChildren().add(vacio);
        }
    }

    private void cargarCategoriasResumen(Map<String, BigDecimal> categorias) {
        vboxCategorias.getChildren().clear();

        List<Map.Entry<String, BigDecimal>> ordenadas = categorias.entrySet().stream()
                .sorted((a, b) -> b.getValue().compareTo(a.getValue()))
                .collect(Collectors.toList());

        int posicion = 1;
        for (Map.Entry<String, BigDecimal> entry : ordenadas) {
            Label lblPosicion = new Label(posicion + ".");
            lblPosicion.setMinWidth(22);
            lblPosicion.setStyle("-fx-font-size: 11px; -fx-font-weight: bold; -fx-text-fill: -text-subtle;");

            Label lblCategoria = new Label(entry.getKey());
            lblCategoria.setMaxWidth(Double.MAX_VALUE);
            lblCategoria.setStyle("-fx-font-size: 11px; -fx-text-fill: -text-label;");
            HBox.setHgrow(lblCategoria, Priority.ALWAYS);

            Label lblTotal = new Label(formatearMonto(entry.getValue()));
            lblTotal.setStyle("-fx-font-size: 11px; -fx-font-weight: bold; -fx-text-fill: -text-body;");

            HBox fila = new HBox(8, lblPosicion, lblCategoria, lblTotal);
            fila.setAlignment(Pos.CENTER_LEFT);
            vboxCategorias.getChildren().add(fila);
            posicion++;
        }

        if (categorias.isEmpty()) {
            Label vacio = new Label("No hay categorías registradas");
            vacio.setStyle("-fx-text-fill: -text-subtle; -fx-font-style: italic; -fx-font-size: 11px;");
            vboxCategorias.getChildren().add(vacio);
        }
    }

    // ==================== PRESUPUESTO ====================

    /** Panel de presupuesto del mes: se muestra debajo del encabezado cuando hay topes fijados. */
    private void cargarPresupuestos() {
        try {
            flowPresupuestos.getChildren().clear();
            List<PresupuestoService.EstadoPresupuesto> filas = presupuestoService.estadoDelMes(LocalDate.now()).stream()
                    .filter(PresupuestoService.EstadoPresupuesto::tieneTope)
                    .sorted((a, b) -> Double.compare(b.porcentaje(), a.porcentaje()))
                    .collect(Collectors.toList());

            boolean hay = !filas.isEmpty();
            panelPresupuestos.setVisible(hay);
            panelPresupuestos.setManaged(hay);
            if (!hay) {
                return;
            }

            BigDecimal totalGastado = filas.stream()
                    .map(PresupuestoService.EstadoPresupuesto::gastado)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal totalTope = filas.stream()
                    .map(PresupuestoService.EstadoPresupuesto::tope)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            lblPresupuestoResumen.setText(formatearMonto(totalGastado) + " de " + formatearMonto(totalTope) + " este mes");

            final int maximo = 6;
            for (PresupuestoService.EstadoPresupuesto fila : filas.subList(0, Math.min(maximo, filas.size()))) {
                double pct = fila.porcentaje();
                String colorBarra = pct >= 100 ? "-danger" : (pct >= 80 ? "-warning" : "-success");
                String colorTexto = pct >= 100 ? "-danger" : (pct >= 80 ? "-warning" : "-success");

                Label nombre = new Label(fila.categoria());
                nombre.setMaxWidth(150);
                nombre.setStyle("-fx-font-size: 12px; -fx-font-weight: bold; -fx-text-fill: -text-label;");

                Label porcentaje = new Label(Math.round(pct) + " %");
                porcentaje.setStyle("-fx-font-size: 11px; -fx-font-weight: bold; -fx-text-fill: " + colorTexto + ";");

                Region espacio = new Region();
                HBox.setHgrow(espacio, Priority.ALWAYS);

                ProgressBar barra = new ProgressBar(Math.min(pct / 100.0, 1.0));
                barra.setMaxWidth(Double.MAX_VALUE);
                barra.setStyle("-fx-accent: " + colorBarra + ";");

                Label detalle = new Label(formatearMonto(fila.gastado()) + " de " + formatearMonto(fila.tope()));
                detalle.setStyle("-fx-font-size: 11px; -fx-text-fill: -text-muted;");

                VBox item = new VBox(4, new HBox(8, nombre, espacio, porcentaje), barra, detalle);
                item.setPrefWidth(230);
                item.setMinWidth(180);
                flowPresupuestos.getChildren().add(item);
            }

            if (filas.size() > maximo) {
                Label mas = new Label("y " + (filas.size() - maximo) + " más");
                mas.setStyle("-fx-font-size: 11px; -fx-text-fill: -text-subtle; -fx-font-style: italic;");
                flowPresupuestos.getChildren().add(mas);
            }
        } catch (Exception e) {
            log.warn("No se pudo cargar el presupuesto", e);
        }
    }

    // ==================== GRÁFICOS ====================

    private void cargarGraficoUltimosDias() {
        chartUltimosDias.getData().clear();

        XYChart.Series<String, Number> series = new XYChart.Series<>();

        LocalDate hoy = LocalDate.now();
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("dd/MM");

        for (int i = 6; i >= 0; i--) {
            LocalDate fecha = hoy.minusDays(i);
            BigDecimal total = total(fecha, fecha);
            String etiqueta = i == 0 ? "Hoy" : fecha.format(formatter);
            series.getData().add(new XYChart.Data<>(etiqueta, total.doubleValue()));
        }

        // Eje con margen arriba para que quepa el valor sobre la barra más alta
        double max = series.getData().stream().mapToDouble(d -> d.getYValue().doubleValue()).max().orElse(0);
        double tope = max <= 0 ? 100 : max * 1.25;
        double paso = Math.pow(10, Math.floor(Math.log10(tope / 4)));
        paso = Math.ceil((tope / 4) / paso) * paso;
        ejeY.setAutoRanging(false);
        ejeY.setLowerBound(0);
        ejeY.setUpperBound(paso * 4);
        ejeY.setTickUnit(paso);
        ejeY.setMinorTickVisible(false);

        chartUltimosDias.getData().add(series);
        chartUltimosDias.setLegendVisible(false);

        Platform.runLater(() -> {
            for (XYChart.Series<String, Number> serie : chartUltimosDias.getData()) {
                for (XYChart.Data<String, Number> data : serie.getData()) {
                    double valor = data.getYValue().doubleValue();
                    if (valor <= 0) continue;

                    Node node = data.getNode();
                    if (node instanceof StackPane bar) {
                        Label label = new Label(formatearMonto(BigDecimal.valueOf(valor)));
                        label.setStyle(
                            "-fx-font-size: 10px; " +
                            "-fx-font-weight: bold; " +
                            "-fx-text-fill: -text-label; " +
                            "-fx-background-color: rgba(255, 255, 255, 0.95); " +
                            "-fx-background-radius: 4; " +
                            "-fx-padding: 3 8;"
                        );
                        label.setMouseTransparent(true);
                        label.setMinWidth(Region.USE_PREF_SIZE);
                        StackPane.setAlignment(label, Pos.TOP_CENTER);
                        StackPane.setMargin(label, new Insets(-22, 0, 0, 0));
                        bar.getChildren().add(label);

                        Tooltip.install(bar, new Tooltip(
                                data.getXValue() + "\n" + formatearMonto(BigDecimal.valueOf(valor))));
                    }
                }
            }
        });
    }

    private void cargarGraficoCategorias(Map<String, BigDecimal> categorias) {
        chartCategorias.getData().clear();
        vboxLeyendaCategorias.getChildren().clear();
        
        BigDecimal totalGeneral = categorias.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        lblTotalCentro.setText(formatearMonto(totalGeneral));

        String[] colores = {"#4f46e5", "#0891b2", "#7c3aed", "#059669", "#d97706", "#db2777", "#94a3b8"};

        List<Map.Entry<String, BigDecimal>> ordenadas = categorias.entrySet().stream()
                .sorted((a, b) -> b.getValue().compareTo(a.getValue()))
                .collect(Collectors.toList());

        int i = 0;
        for (Map.Entry<String, BigDecimal> entry : ordenadas) {
            final String color = colores[i % colores.length];
            double pct = totalGeneral.signum() == 0 ? 0
                    : entry.getValue().multiply(BigDecimal.valueOf(100))
                            .divide(totalGeneral, 1, RoundingMode.HALF_UP).doubleValue();
            String pctTexto = String.format(CO, "%.1f%%", pct);

            PieChart.Data slice = new PieChart.Data(entry.getKey(), entry.getValue().doubleValue());
            chartCategorias.getData().add(slice);
            if (slice.getNode() != null) {
                slice.getNode().setStyle("-fx-pie-color: " + color + ";");
                Tooltip.install(slice.getNode(), new Tooltip(
                        entry.getKey() + "\n" + formatearMonto(entry.getValue()) + "\n" + pctTexto));
            }

            Rectangle cuadro = new Rectangle(10, 10);
            cuadro.setFill(Color.web(color));
            cuadro.setArcWidth(3);
            cuadro.setArcHeight(3);

            Label lbl = new Label(entry.getKey() + "  (" + pctTexto + ")");
            lbl.setStyle("-fx-font-size: 11px; -fx-text-fill: -text-label;");

            HBox fila = new HBox(8, cuadro, lbl);
            fila.setAlignment(Pos.CENTER_LEFT);
            vboxLeyendaCategorias.getChildren().add(fila);
            i++;
        }

        if (ordenadas.isEmpty()) {
            Label vacio = new Label("Sin gastos registrados");
            vacio.setStyle("-fx-text-fill: -text-subtle; -fx-font-style: italic;");
            vboxLeyendaCategorias.getChildren().add(vacio);
        }
    }

    /** Total de cada uno de los últimos 12 meses. El mes actual (incompleto) va marcado con *. */
    private void cargarTendenciaMensual() {
        chartTendencia.getData().clear();

        XYChart.Series<String, Number> serie = new XYChart.Series<>();
        DateTimeFormatter fmt = DateTimeFormatter.ofPattern("MMM yy", CO);
        YearMonth actual = YearMonth.now();

        double max = 0;
        for (int i = 11; i >= 0; i--) {
            YearMonth ym = actual.minusMonths(i);
            BigDecimal total = total(ym.atDay(1), ym.atEndOfMonth());
            String etiqueta = ym.format(fmt).replace(".", "") + (i == 0 ? "*" : "");
            serie.getData().add(new XYChart.Data<>(etiqueta, total.doubleValue()));
            max = Math.max(max, total.doubleValue());
        }

        double tope = max <= 0 ? 100 : max * 1.15;
        double paso = Math.pow(10, Math.floor(Math.log10(tope / 4)));
        paso = Math.ceil((tope / 4) / paso) * paso;
        ejeTendencia.setAutoRanging(false);
        ejeTendencia.setLowerBound(0);
        ejeTendencia.setUpperBound(paso * 4);
        ejeTendencia.setTickUnit(paso);
        ejeTendencia.setMinorTickVisible(false);

        chartTendencia.getData().add(serie);
        serieGastos = serie;

        Platform.runLater(() -> {
            int n = serie.getData().size();
            int idx = 0;
            for (XYChart.Data<String, Number> d : serie.getData()) {
                if (d.getNode() != null) {
                    String extra = (idx == n - 1) ? "\n(mes en curso)" : "";
                    Tooltip.install(d.getNode(), new Tooltip(
                            d.getXValue().replace("*", "") + "\n"
                            + formatearMonto(BigDecimal.valueOf(d.getYValue().doubleValue())) + extra));
                }
                idx++;
            }
        });
    }

    // ==================== EL NEGOCIO DE UN VISTAZO (DEC-060) ====================

    /**
     * Lo llama el Dashboard después de cargar Inicio. Con el permiso de negocios, la fila de arriba muestra la
     * utilidad de las máquinas, los gastos, el resultado y las alertas; los pendientes reemplazan los últimos
     * 7 días; la tendencia suma la utilidad y aparece «Top máquinas». Sin el permiso, Inicio queda como antes.
     */
    public void mostrarNegocio(Predicate<Ventana> permitida, Consumer<Destino> abrir) {
        this.permitida = permitida;
        this.abrir = abrir;
        if (!permitida.test(Ventana.BI_TABLERO)) {
            return;
        }
        cambiarAVistaDeNegocio();
        calcularNegocioEnSegundoPlano();
    }

    // ==================== TAREAS DE HOY (DEC-067) ====================

    @Autowired
    private com.misgastos.service.TareaService tareaService;

    @Autowired
    private com.misgastos.service.SesionActual sesionActual;

    /** Lo llama el Dashboard: con el permiso de Tareas muestra las del usuario en aviso o vencidas. */
    public void mostrarTareas(boolean permitidas, Runnable abrirTareas) {
        if (!permitidas || panelTareas == null) {
            return;
        }
        mostrar(panelTareas, true);
        com.misgastos.service.TareaService.Avisos a;
        try {
            a = tareaService.avisos(sesionActual.getUsuarioId(), java.time.LocalDateTime.now());
        } catch (Exception e) {
            log.warn("No se pudieron leer las tareas para Inicio", e);
            vboxTareas.getChildren().setAll(notaGris("No se pudieron leer las tareas."));
            return;
        }
        lblEstadoTareas.getStyleClass().setAll("tarea-chip");
        if (a.vencidas() > 0) {
            lblEstadoTareas.setText(a.vencidas() + (a.vencidas() == 1 ? " vencida" : " vencidas"));
            lblEstadoTareas.getStyleClass().add("tarea-vencida");
        } else {
            lblEstadoTareas.setText(a.lista().size() + (a.lista().size() == 1 ? " pendiente" : " pendientes"));
            lblEstadoTareas.getStyleClass().add(a.vacio() ? "tarea-hecha" : "tarea-hoy");
        }
        vboxTareas.getChildren().clear();
        for (com.misgastos.service.TareaService.Aviso av : a.lista()) {
            vboxTareas.getChildren().add(filaTarea(av, abrirTareas));
        }
        if (a.vacio()) {
            Label todo = new Label("Sin tareas para estos días.");
            todo.getStyleClass().add("ini-pendiente-ok");
            vboxTareas.getChildren().add(todo);
        }
        panelTareas.setCursor(Cursor.HAND);
        panelTareas.setOnMouseClicked(e -> abrirTareas.run());
        Tooltip.install(panelTareas, new Tooltip("Abrir Tareas"));
    }

    private HBox filaTarea(com.misgastos.service.TareaService.Aviso av, Runnable abrirTareas) {
        Region punto = new Region();
        punto.getStyleClass().addAll("ini-pendiente-punto",
                av.situacion() == com.misgastos.service.TareaService.Situacion.VENCIDA ? "ini-pendiente-urgente"
                        : "ini-pendiente-aviso");
        com.misgastos.model.Tarea t = av.tarea();
        Label texto = new Label(t.getTitulo() + (av.propia() ? "" : " · de " + t.getResponsable().getUsername()));
        texto.getStyleClass().add("ini-pendiente-texto");
        texto.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(texto, Priority.ALWAYS);
        Label cuando = new Label(AvisoTareas.cuando(t, av.situacion()));
        cuando.getStyleClass().add(av.situacion() == com.misgastos.service.TareaService.Situacion.VENCIDA
                ? "tarea-alta" : "ini-pendiente-texto");
        cuando.setMinWidth(Region.USE_PREF_SIZE);
        HBox fila = new HBox(10, punto, texto, cuando);
        fila.setAlignment(Pos.CENTER_LEFT);
        fila.getStyleClass().add("ini-pendiente");
        fila.setOnMouseClicked(e -> abrirTareas.run());
        return fila;
    }

    private void cambiarAVistaDeNegocio() {
        for (VBox oculta : List.of(cardHoy, cardSemana, cardAnio, cardUltimosDias)) {
            mostrar(oculta, false);
        }
        for (Node visible : List.of(cardUtilidad, cardResultado, cardAlertas, panelPendientes, lblDetalleGastos,
                leyendaTendencia)) {
            mostrar(visible, true);
        }
        lblTituloMes.setText("Gastos del mes");
        lblSubtitulo.setText("Tu negocio y tus gastos");
        lblDetalleGastos.setText("hoy " + lblTotalHoy.getText() + " · semana " + lblTotalSemana.getText()
                + " · año " + lblTotalAnio.getText());
        cardAlertas.setCursor(Cursor.HAND);
        cardAlertas.setOnMouseClicked(e -> abrir.accept(Destino.ANALISIS));
        Tooltip.install(cardAlertas, new Tooltip("Ver las alertas en Análisis de negocios"));
        vboxPendientes.getChildren().setAll(notaGris("Revisando…"));
    }

    private static void mostrar(Node nodo, boolean ver) {
        nodo.setVisible(ver);
        nodo.setManaged(ver);
    }

    /** Lee lecturas y gastos de varios meses: fuera del hilo de la pantalla. */
    private void calcularNegocioEnSegundoPlano() {
        LocalDate hoy = LocalDate.now();
        Thread hilo = new Thread(() -> {
            try {
                Negocio n = resumenInicioService.negocio(hoy);
                List<Pendiente> p = resumenInicioService.pendientes(hoy, n);
                Platform.runLater(() -> mostrarResultadoNegocio(n, p));
            } catch (Exception e) {
                log.warn("No se pudo calcular el resumen del negocio en Inicio", e);
                Platform.runLater(this::mostrarErrorNegocio);
            }
        }, "inicio-negocio");
        hilo.setDaemon(true);
        hilo.start();
    }

    private void mostrarResultadoNegocio(Negocio n, List<Pendiente> pendientes) {
        cargarTarjetasNegocio(n);
        cargarPendientes(pendientes);
        agregarUtilidadALaTendencia(n.utilidadPorMes());
        agregarTopMaquinas(n.topMaquinas());
    }

    private void mostrarErrorNegocio() {
        lblUtilidad.setText("—");
        lblResultado.setText("—");
        lblAlertas.setText("—");
        lblCambioUtilidad.setText("No se pudo calcular");
        vboxPendientes.getChildren().setAll(notaGris("No se pudieron revisar los pendientes."));
    }

    private void cargarTarjetasNegocio(Negocio n) {
        lblUtilidad.setText(formatearMonto(n.utilidadMes()));
        hboxCambioUtilidad.getStyleClass().removeAll("stat-change-positive", "stat-change-negative",
                "stat-change-neutral");
        Double cambio = n.cambioUtilidad();
        if (cambio == null) {
            lblCambioUtilidad.setText("Sin mes anterior");
            hboxCambioUtilidad.getStyleClass().add("stat-change-neutral");
        } else {
            // Más utilidad = verde (al revés que en los gastos)
            lblCambioUtilidad.setText(String.format(CO, "%s %.1f%% vs. anterior", cambio >= 0 ? "\u2191" : "\u2193",
                    Math.abs(cambio)));
            hboxCambioUtilidad.getStyleClass().add(cambio >= 0 ? "stat-change-positive" : "stat-change-negative");
        }
        lblResultado.setText(formatearMonto(n.resultadoMes()));
        lblResultado.getStyleClass().removeAll("ini-valor-positivo", "ini-valor-negativo");
        lblResultado.getStyleClass().add(n.resultadoMes().signum() < 0 ? "ini-valor-negativo" : "ini-valor-positivo");
        lblAlertas.setText(String.valueOf(n.alertas()));
        lblAlertas.getStyleClass().removeAll("ini-valor-aviso", "ini-valor-positivo");
        lblAlertas.getStyleClass().add(n.alertas() > 0 ? "ini-valor-aviso" : "ini-valor-positivo");
        lblDetalleAlertas.setText("quincena " + n.quincenaAlertas().etiquetaCorta());
    }

    private void cargarPendientes(List<Pendiente> pendientes) {
        vboxPendientes.getChildren().clear();
        for (Pendiente p : pendientes) {
            if (permitida.test(ventanaDe(p.destino()))) {
                vboxPendientes.getChildren().add(filaPendiente(p));
            }
        }
        if (vboxPendientes.getChildren().isEmpty()) {
            Label todo = new Label("Todo al día: no hay pendientes.");
            todo.getStyleClass().add("ini-pendiente-ok");
            vboxPendientes.getChildren().add(todo);
        }
    }

    /** Cada pendiente lleva a la pantalla donde se resuelve. */
    private HBox filaPendiente(Pendiente p) {
        Region punto = new Region();
        punto.getStyleClass().addAll("ini-pendiente-punto",
                p.nivel() == ResumenInicioService.Nivel.URGENTE ? "ini-pendiente-urgente" : "ini-pendiente-aviso");
        Label texto = new Label(p.texto());
        texto.getStyleClass().add("ini-pendiente-texto");
        texto.setWrapText(true);
        texto.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(texto, Priority.ALWAYS);
        Label ir = new Label("Ver →");
        ir.getStyleClass().add("ini-pendiente-ir");
        ir.setMinWidth(Region.USE_PREF_SIZE);
        HBox fila = new HBox(10, punto, texto, ir);
        fila.setAlignment(Pos.CENTER_LEFT);
        fila.getStyleClass().add("ini-pendiente");
        fila.setCursor(Cursor.HAND);
        fila.setOnMouseClicked(e -> abrir.accept(p.destino()));
        return fila;
    }

    private static Ventana ventanaDe(Destino d) {
        return switch (d) {
            case CONTADORES -> Ventana.CONTADORES;
            case ANALISIS -> Ventana.BI_TABLERO;
            case PRESUPUESTOS -> Ventana.PRESUPUESTOS;
            case NOMINA -> Ventana.NOMINA;
        };
    }

    private static Label notaGris(String texto) {
        Label l = new Label(texto);
        l.setStyle("-fx-text-fill: -text-subtle; -fx-font-style: italic; -fx-font-size: 11px;");
        return l;
    }

    /** Línea punteada con la utilidad de cada mes, sobre los mismos meses de los gastos. */
    private void agregarUtilidadALaTendencia(List<BigDecimal> utilidadPorMes) {
        if (serieGastos == null || utilidadPorMes.size() != serieGastos.getData().size()) {
            return;
        }
        XYChart.Series<String, Number> utilidad = new XYChart.Series<>();
        double max = 0;
        double min = 0;
        for (int i = 0; i < utilidadPorMes.size(); i++) {
            double v = utilidadPorMes.get(i).doubleValue();
            utilidad.getData().add(new XYChart.Data<>(serieGastos.getData().get(i).getXValue(), v));
            max = Math.max(max, v);
            min = Math.min(min, v);
        }
        for (XYChart.Data<String, Number> d : serieGastos.getData()) {
            max = Math.max(max, d.getYValue().doubleValue());
        }
        double tope = max <= 0 ? 100 : max * 1.15;
        double paso = Math.pow(10, Math.floor(Math.log10(tope / 4)));
        paso = Math.ceil((tope / 4) / paso) * paso;
        ejeTendencia.setLowerBound(min < 0 ? -Math.ceil(-min / paso) * paso : 0);
        ejeTendencia.setUpperBound(paso * 4);
        ejeTendencia.setTickUnit(paso);
        chartTendencia.getData().add(utilidad);
        Platform.runLater(() -> {
            for (XYChart.Data<String, Number> d : utilidad.getData()) {
                if (d.getNode() != null) {
                    Tooltip.install(d.getNode(), new Tooltip(d.getXValue().replace("*", "") + "\nUtilidad máquinas: "
                            + formatearMonto(BigDecimal.valueOf(d.getYValue().doubleValue()))));
                }
            }
        });
    }

    /** Pestaña con las máquinas (y la ruleta) que más dejaron en el mes. */
    private void agregarTopMaquinas(List<FilaEquipo> top) {
        VBox lista = new VBox(4);
        lista.getStyleClass().add("ini-caja-4");
        int posicion = 1;
        for (FilaEquipo f : top) {
            Label lblPosicion = new Label(posicion++ + ".");
            lblPosicion.setMinWidth(22);
            lblPosicion.setStyle("-fx-font-size: 11px; -fx-font-weight: bold; -fx-text-fill: -text-subtle;");
            String nombre = f.ruleta() ? "Ruleta" : f.clave() + (f.nombre().isBlank() ? "" : " · " + f.nombre());
            Label lblNombre = new Label(nombre);
            lblNombre.setMaxWidth(Double.MAX_VALUE);
            lblNombre.setStyle("-fx-font-size: 11px; -fx-text-fill: -text-label;");
            HBox.setHgrow(lblNombre, Priority.ALWAYS);
            Label lblTotal = new Label(formatearMonto(f.utilidad()));
            lblTotal.setStyle("-fx-font-size: 11px; -fx-font-weight: bold; -fx-text-fill: -text-body;");
            HBox fila = new HBox(8, lblPosicion, lblNombre, lblTotal);
            fila.setAlignment(Pos.CENTER_LEFT);
            lista.getChildren().add(fila);
        }
        if (top.isEmpty()) {
            lista.getChildren().add(notaGris("Sin lecturas este mes"));
        }
        ScrollPane desplazable = new ScrollPane(lista);
        desplazable.getStyleClass().add("ini-desplazable");
        desplazable.setFitToWidth(true);
        desplazable.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        Region icono = new Region();
        icono.getStyleClass().addAll("icono", "icono-tendencia");
        Tab tab = new Tab("Top máquinas", desplazable);
        tab.setGraphic(icono);
        tabsListas.getTabs().add(tab);
    }

    /** Pesos colombianos sin decimales: $ 1.234.567 */
    private String formatearMonto(BigDecimal monto) {
        if (monto == null) monto = BigDecimal.ZERO;
        NumberFormat f = NumberFormat.getIntegerInstance(CO);
        return "$ " + f.format(monto);
    }
    
    private BigDecimal total(LocalDate desde, LocalDate hasta) {
        BigDecimal suma = BigDecimal.ZERO;
        for (Map.Entry<LocalDate, BigDecimal> e : totalesDia.entrySet()) {
            if (!e.getKey().isBefore(desde) && !e.getKey().isAfter(hasta)) {
                suma = suma.add(e.getValue());
            }
        }
        return suma;
    }
}