package com.misgastos.controller;

import com.misgastos.model.Ventana;
import com.misgastos.controller.GraficoBarras.Barra;
import com.misgastos.controller.GraficoBarras.Grupo;
import com.misgastos.model.Tarea;
import com.misgastos.service.PresupuestoService.EstadoPresupuesto;
import com.misgastos.service.ResumenInicioService.TramoMes;
import com.misgastos.service.SesionActual;
import com.misgastos.service.TareaService;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import javafx.geometry.Side;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.MenuItem;
import com.misgastos.service.GastoService;
import com.misgastos.service.PresupuestoService;
import com.misgastos.service.ResumenInicioService;
import com.misgastos.service.ResumenInicioService.Destino;
import com.misgastos.service.ResumenInicioService.Negocio;
import com.misgastos.service.ResumenInicioService.Pendiente;
import com.misgastos.service.TableroBiService.FilaEquipo;
import java.util.function.Consumer;
import java.util.function.Predicate;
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
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.time.DayOfWeek;
import javafx.geometry.Insets;

@Slf4j
@Component
public class InicioController {

    private static final Locale CO = Locale.forLanguageTag("es-CO");
    /** Categorías con nombre propio en «En qué se gasta»; las demás van juntas en «Otras». */
    private static final int CATEGORIAS_VISIBLES = 5;
    /** Clases barra-categoria-0 a 5: alcanzan para las visibles y la que se muestra en vez de «Otras 1». */
    static final int COLORES_CATEGORIA = CATEGORIAS_VISIBLES + 1;
    /** Avisos a la vista en «Para hoy»; los demás salen al pulsar «N más». */
    private static final int AVISOS_VISIBLES = 5;

    /** Una tarea o un pendiente de «Para hoy» y lo que abre al pulsarlo. */
    private record AvisoHoy(boolean urgente, String texto, Runnable accion) {
    }

    @FXML private Label lblTotales;

    @FXML private VBox vboxTopProductos;
    @FXML private VBox vboxCategorias;
    @FXML private Label lblPareto;
    @FXML private Label lblSuma;

    @FXML private VBox panelPresupuestos;
    @FXML private FlowPane flowPresupuestos;
    @FXML private Label lblPresupuestoResumen;

    @FXML private Button btnVerHistorial;
    @FXML private Button btnBuscarEditar;
    private Runnable alVerHistorial;
    private Runnable alBuscarEditar;

    @FXML private BarChart<String, Number> chartUltimosDias;
    @FXML private LineChart<String, Number> chartTendencia;
    @FXML private NumberAxis ejeY;
    @FXML private NumberAxis ejeTendencia;
    private Map<LocalDate, BigDecimal> totalesDia = Map.of();
    /** Categorías del mes con su tope y lo gastado; null si no se pudieron leer. */
    private List<EstadoPresupuesto> categoriasMes = List.of();

    @Autowired
    private GastoService gastoService;

    @Autowired
    private PresupuestoService presupuestoService;

    @Autowired
    private ResumenInicioService resumenInicioService;

    // ===== El negocio de un vistazo y pendientes (DEC-060): solo con el permiso de negocios =====
    @FXML private VBox cardMes;
    @FXML private GraficoBarras barrasMes;
    @FXML private Label lblNotaMes;
    @FXML private GraficoBarras barrasSemana;
    @FXML private FlowPane franjaHoy;
    private final List<AvisoHoy> avisosTareas = new ArrayList<>();
    private final List<AvisoHoy> avisosNegocio = new ArrayList<>();
    private boolean revisandoNegocio;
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

        cargarTotales();
        cargarTopProductos();
        cargarGraficoUltimosDias();
        cargarGastoPorSemana();
        cargarCategoriasDelMes();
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

    /** Las consultas de Inicio: los totales por día y las categorías con sus topes se piden una sola vez. */
    private void consultarDatos() {
        LocalDate hoy = LocalDate.now();
        totalesDia = gastoService.totalesPorDia(
                hoy.minusYears(1).withDayOfYear(1),
                hoy.with(TemporalAdjusters.lastDayOfYear()).plusDays(7));
        try {
            categoriasMes = presupuestoService.estadoDelMes(hoy);
        } catch (Exception e) {
            log.warn("No se pudieron leer las categorías y los topes del mes para Inicio", e);
            categoriasMes = null;
        }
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

    // ==================== TOTALES ====================

    private void cargarTotales() {
        LocalDate hoy = LocalDate.now();
        LocalDate lunes = hoy.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        lblTotales.setText("Gastos: hoy " + formatearMonto(total(hoy, hoy))
                + "  ·  semana " + formatearMonto(total(lunes, lunes.plusDays(6)))
                + "  ·  mes " + formatearMonto(total(hoy.withDayOfMonth(1), hoy.with(TemporalAdjusters.lastDayOfMonth())))
                + "  ·  año " + formatearMonto(total(hoy.withDayOfYear(1), hoy.with(TemporalAdjusters.lastDayOfYear()))));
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

    // ==================== PRESUPUESTO ====================

    /** Panel de presupuesto del mes: se muestra debajo del encabezado cuando hay topes fijados. */
    private void cargarPresupuestos() {
        try {
            flowPresupuestos.getChildren().clear();
            List<EstadoPresupuesto> filas = (categoriasMes == null ? List.<EstadoPresupuesto>of()
                    : categoriasMes).stream()
                    .filter(EstadoPresupuesto::tieneTope)
                    .sorted((a, b) -> Double.compare(b.porcentaje(), a.porcentaje()))
                    .collect(Collectors.toList());

            boolean hay = !filas.isEmpty();
            panelPresupuestos.setVisible(hay);
            panelPresupuestos.setManaged(hay);
            if (!hay) {
                return;
            }

            BigDecimal totalGastado = filas.stream()
                    .map(EstadoPresupuesto::gastado)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal totalTope = filas.stream()
                    .map(EstadoPresupuesto::tope)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            lblPresupuestoResumen.setText(formatearMonto(totalGastado) + " de " + formatearMonto(totalTope) + " este mes");

            final int maximo = 6;
            for (EstadoPresupuesto fila : filas.subList(0, Math.min(maximo, filas.size()))) {
                double pct = fila.porcentaje();
                String estiloBarra = pct >= 100 ? "tope-superado" : (pct >= 80 ? "tope-cerca" : "tope-bien");
                String colorTexto = pct >= 100 ? "-ini-exceso" : (pct >= 80 ? "-warning" : "-success");

                Label nombre = new Label(fila.categoria());
                nombre.setMaxWidth(150);
                nombre.setStyle("-fx-font-size: 12px; -fx-font-weight: bold; -fx-text-fill: -text-label;");

                Label porcentaje = new Label(Math.round(pct) + " %");
                porcentaje.setStyle("-fx-font-size: 11px; -fx-font-weight: bold; -fx-text-fill: " + colorTexto + ";");

                Region espacio = new Region();
                HBox.setHgrow(espacio, Priority.ALWAYS);

                ProgressBar barra = new ProgressBar(Math.min(pct / 100.0, 1.0));
                barra.setMaxWidth(Double.MAX_VALUE);
                barra.getStyleClass().add(estiloBarra);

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

    /** Cada semana del mes junto a los mismos días del mes anterior. La que va en curso está incompleta. */
    private void cargarGastoPorSemana() {
        LocalDate hoy = LocalDate.now();
        List<Grupo> grupos = new ArrayList<>();
        StringBuilder descripcion = new StringBuilder("Gasto por semana, este mes y el anterior.");
        for (TramoMes s : ResumenInicioService.gastoPorSemana(totalesDia, YearMonth.from(hoy))) {
            boolean enCurso = hoy.getDayOfMonth() >= s.desde() && hoy.getDayOfMonth() <= s.hasta();
            String dias = "Días " + s.etiqueta();
            grupos.add(new Grupo(s.etiqueta(), List.of(
                    new Barra("barra-gasto", s.actual().doubleValue(),
                            s.actual().signum() == 0 ? null : montoCorto(s.actual()),
                            dias + ", este mes" + (enCurso ? " (en curso)" : "") + "\n" + formatearMonto(s.actual())),
                    new Barra("barra-anterior", s.anterior().doubleValue(), null,
                            dias + ", mes anterior\n" + formatearMonto(s.anterior())))));
            descripcion.append(' ').append(dias).append(": ").append(formatearMonto(s.actual())).append(" y ")
                    .append(formatearMonto(s.anterior())).append('.');
        }
        barrasSemana.poner(grupos, descripcion.toString());
    }

    /**
     * Las categorías con más gasto del mes y el resto junto en «Otras», con lo que van sumando y la línea del 80 %
     * ({@link ParetoGastos}). Con tope, la ayuda dice cuánto lleva.
     */
    private void cargarCategoriasDelMes() {
        vboxCategorias.getChildren().clear();
        lblPareto.setText("Este mes, de mayor a menor");
        lblSuma.setVisible(false);
        if (categoriasMes == null) {
            vboxCategorias.getChildren().add(notaGris("No se pudieron leer las categorías."));
            return;
        }
        List<EstadoPresupuesto> ordenadas = categoriasMes.stream()
                .filter(c -> c.gastado().signum() > 0)
                .sorted((a, b) -> b.gastado().compareTo(a.gastado()))
                .collect(Collectors.toList());
        if (ordenadas.isEmpty()) {
            vboxCategorias.getChildren().add(notaGris("Sin gastos este mes"));
            return;
        }
        // Si solo sobra una, se muestra con su nombre en lugar de «Otras 1»
        int visibles = ordenadas.size() <= CATEGORIAS_VISIBLES + 1 ? ordenadas.size() : CATEGORIAS_VISIBLES;
        List<EstadoPresupuesto> resto = ordenadas.subList(visibles, ordenadas.size());
        BigDecimal otras = resto.stream().map(EstadoPresupuesto::gastado).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal mayor = ordenadas.get(0).gastado().max(otras);
        Map<Long, Integer> colores = coloresPorCategoria(
                ordenadas.subList(0, visibles).stream().map(EstadoPresupuesto::categoriaId).toList());
        ParetoGastos pareto = ParetoGastos.de(ordenadas.stream().map(EstadoPresupuesto::gastado).toList(), visibles);
        lblPareto.setText(pareto.frase());
        lblSuma.setVisible(true);
        for (int i = 0; i < visibles; i++) {
            EstadoPresupuesto c = ordenadas.get(i);
            String ayuda = c.categoria() + "\n" + formatearMonto(c.gastado())
                    + (c.tieneTope() ? "\nTope: " + formatearMonto(c.tope()) + " (lleva " + Math.round(c.porcentaje())
                            + " %)" : "");
            vboxCategorias.getChildren().add(filaCategoria(c.categoria(), c.gastado(), mayor, pareto.sumas().get(i),
                    "barra-categoria-" + colores.get(c.categoriaId()), ayuda));
            if (pareto.conLinea() && i == pareto.corte()) {
                vboxCategorias.getChildren().add(lineaPareto(pareto.sumas().get(i)));
            }
        }
        if (!resto.isEmpty()) {
            String ayuda = resto.stream().map(c -> c.categoria() + ": " + formatearMonto(c.gastado()))
                    .collect(Collectors.joining("\n"));
            vboxCategorias.getChildren().add(filaCategoria("Otras " + resto.size(), otras, mayor, 100,
                    "barra-referencia", ayuda));
        }
    }

    /**
     * Un color distinto para cada categoría a la vista. Depende de cuáles se ven y no de su puesto, para que una
     * categoría no cambie de color solo por subir o bajar en la lista.
     */
    static Map<Long, Integer> coloresPorCategoria(List<Long> ids) {
        Map<Long, Integer> colores = new HashMap<>();
        Set<Integer> usados = new HashSet<>();
        for (Long id : ids.stream().sorted().toList()) {
            int color = (int) Math.floorMod(id, (long) COLORES_CATEGORIA);
            while (usados.size() < COLORES_CATEGORIA && usados.contains(color)) {
                color = (color + 1) % COLORES_CATEGORIA;
            }
            usados.add(color);
            colores.put(id, color);
        }
        return colores;
    }

    /** Raya punteada debajo de la categoría con la que se llega al 80 % del gasto. */
    private static HBox lineaPareto(int suma) {
        Region raya = new Region();
        raya.getStyleClass().add("pareto-raya");
        HBox.setHgrow(raya, Priority.ALWAYS);
        Label texto = new Label("Hasta aquí, el " + suma + " % del gasto");
        texto.getStyleClass().add("pareto-texto");
        texto.setMinWidth(Region.USE_PREF_SIZE);
        HBox linea = new HBox(6, raya, texto);
        linea.setAlignment(Pos.CENTER);
        return linea;
    }

    private VBox filaCategoria(String nombre, BigDecimal valor, BigDecimal mayor, int suma, String estilo,
                               String ayuda) {
        Label lblNombre = new Label(nombre);
        lblNombre.getStyleClass().add("barra-etiqueta");
        lblNombre.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(lblNombre, Priority.ALWAYS);
        Label lblValor = new Label(formatearMonto(valor));
        lblValor.getStyleClass().add("barra-valor");
        lblValor.setMinWidth(Region.USE_PREF_SIZE);
        Label lblAcumulado = new Label(suma + " %");
        lblAcumulado.getStyleClass().add("pareto-suma");
        Region barra = new Region();
        barra.getStyleClass().addAll("barra-horizontal", estilo);
        VBox fila = new VBox(1, new HBox(8, lblNombre, lblValor, lblAcumulado), barra);
        barra.maxWidthProperty().bind(fila.widthProperty().multiply(valor.doubleValue() / mayor.doubleValue()));
        Tooltip.install(fila, new Tooltip(ayuda));
        return fila;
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
     * Lo llama el Dashboard después de cargar Inicio. Con el permiso de negocios, «Este mes» (utilidad, gastos y lo
     * que queda) reemplaza los últimos 7 días, «Para hoy» suma los pendientes del negocio, la tendencia suma la
     * utilidad y aparece «Top máquinas». Sin el permiso solo se ven los gastos.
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
    private TareaService tareaService;

    @Autowired
    private SesionActual sesionActual;

    /** Lo llama el Dashboard: con el permiso de Tareas suma a «Para hoy» las del usuario en aviso o vencidas. */
    public void mostrarTareas(boolean permitidas, Runnable abrirTareas) {
        if (!permitidas) {
            return;
        }
        avisosTareas.clear();
        try {
            for (TareaService.Aviso av : tareaService.avisos(sesionActual.getUsuarioId(), LocalDateTime.now()).lista()) {
                Tarea t = av.tarea();
                avisosTareas.add(new AvisoHoy(av.situacion() == TareaService.Situacion.VENCIDA,
                        t.getTitulo() + (av.propia() ? "" : " · de " + t.getResponsable().getUsername()) + " · "
                                + AvisoTareas.cuando(t, av.situacion()), abrirTareas));
            }
        } catch (Exception e) {
            log.warn("No se pudieron leer las tareas para Inicio", e);
            avisosTareas.add(new AvisoHoy(false, "No se pudieron leer las tareas.", abrirTareas));
        }
        pintarFranjaHoy();
    }

    // ==================== PARA HOY (DEC-081) ====================

    /** Primero lo urgente (vencidas, topes superados, alertas de utilidad) y después los demás avisos. */
    private void pintarFranjaHoy() {
        mostrar(franjaHoy, true);
        Label titulo = new Label("Para hoy");
        titulo.getStyleClass().add("ini-texto-fuerte-2");
        franjaHoy.getChildren().setAll(titulo);
        List<AvisoHoy> todos = new ArrayList<>(avisosTareas);
        todos.addAll(avisosNegocio);
        todos.sort(Comparator.comparing(AvisoHoy::urgente).reversed());
        int visibles = todos.size() <= AVISOS_VISIBLES + 1 ? todos.size() : AVISOS_VISIBLES;
        for (AvisoHoy a : todos.subList(0, visibles)) {
            franjaHoy.getChildren().add(botonAviso(a));
        }
        if (visibles < todos.size()) {
            franjaHoy.getChildren().add(botonMas(todos.subList(visibles, todos.size())));
        }
        if (revisandoNegocio) {
            franjaHoy.getChildren().add(notaGris("Revisando…"));
        } else if (todos.isEmpty()) {
            Label ok = new Label("Todo al día");
            ok.getStyleClass().add("ini-pendiente-ok");
            franjaHoy.getChildren().add(ok);
        }
    }

    private Button botonAviso(AvisoHoy a) {
        Region punto = new Region();
        punto.getStyleClass().addAll("ini-pendiente-punto", a.urgente() ? "ini-pendiente-urgente" : "ini-pendiente-aviso");
        Button b = new Button(a.texto(), punto);
        b.getStyleClass().setAll("ini-aviso-hoy");
        b.setWrapText(true);
        b.setOnAction(e -> a.accion().run());
        return b;
    }

    private Button botonMas(List<AvisoHoy> resto) {
        ContextMenu menu = new ContextMenu();
        for (AvisoHoy a : resto) {
            MenuItem item = new MenuItem(a.texto());
            item.setMnemonicParsing(false);
            item.setOnAction(e -> a.accion().run());
            menu.getItems().add(item);
        }
        Button mas = new Button(resto.size() + " más…");
        mas.getStyleClass().setAll("ini-aviso-hoy", "ini-pendiente-ir");
        mas.setOnAction(e -> menu.show(mas, Side.BOTTOM, 0, 2));
        return mas;
    }

    private void cambiarAVistaDeNegocio() {
        mostrar(cardUltimosDias, false);
        mostrar(cardMes, true);
        mostrar(leyendaTendencia, true);
        revisandoNegocio = true;
        pintarFranjaHoy();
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
        revisandoNegocio = false;
        cargarBarrasDelMes(n);
        cargarPendientes(pendientes);
        agregarUtilidadALaTendencia(n.utilidadPorMes());
        agregarTopMaquinas(n.topMaquinas());
    }

    private void mostrarErrorNegocio() {
        revisandoNegocio = false;
        lblNotaMes.setText("No se pudo calcular");
        avisosNegocio.clear();
        avisosNegocio.add(new AvisoHoy(false, "No se pudieron revisar los pendientes del negocio.",
                () -> abrir.accept(Destino.ANALISIS)));
        pintarFranjaHoy();
    }

    /** Utilidad, gastos y lo que queda; si los gastos superan la utilidad, la última barra baja en rojo. */
    private void cargarBarrasDelMes(Negocio n) {
        BigDecimal queda = n.resultadoMes();
        barrasMes.poner(List.of(
                barraDelMes("Utilidad", "barra-utilidad", n.utilidadMes()),
                barraDelMes("Gastos", "barra-gasto", n.gastosMes()),
                barraDelMes(queda.signum() < 0 ? "Falta" : "Queda", queda.signum() < 0 ? "barra-falta" : "barra-queda",
                        queda)),
                "Este mes. Utilidad de las máquinas " + formatearMonto(n.utilidadMes()) + ", gastos "
                        + formatearMonto(n.gastosMes()) + ", resultado " + formatearMonto(queda));
        lblNotaMes.setText(notaDelMes(n));
    }

    private Grupo barraDelMes(String etiqueta, String estilo, BigDecimal valor) {
        // «Falta» ya dice que es negativo; una utilidad negativa sí conserva el signo
        BigDecimal monto = "Falta".equals(etiqueta) ? valor.abs() : valor;
        return new Grupo(etiqueta, List.of(new Barra(estilo, valor.doubleValue(), formatearMonto(monto),
                etiqueta + "\n" + formatearMonto(monto))));
    }

    private String notaDelMes(Negocio n) {
        if (n.utilidadMes().signum() <= 0) {
            return "Sin utilidad de máquinas este mes";
        }
        if (n.resultadoMes().signum() < 0) {
            return "Los gastos superan la utilidad";
        }
        return "Se gastó el " + n.gastosMes().multiply(BigDecimal.valueOf(100))
                .divide(n.utilidadMes(), 0, RoundingMode.HALF_UP) + " % de la utilidad";
    }

    /** Cada pendiente lleva a la pantalla donde se resuelve. */
    private void cargarPendientes(List<Pendiente> pendientes) {
        avisosNegocio.clear();
        for (Pendiente p : pendientes) {
            // Sin permiso de Contadores, las máquinas sin lectura se ven en Análisis (antes, en la tarjeta «Alertas»)
            Destino destino = p.destino() == Destino.CONTADORES && !permitida.test(Ventana.CONTADORES)
                    ? Destino.ANALISIS : p.destino();
            if (permitida.test(ventanaDe(destino))) {
                avisosNegocio.add(new AvisoHoy(p.nivel() == ResumenInicioService.Nivel.URGENTE, p.texto(),
                        () -> abrir.accept(destino)));
            }
        }
        pintarFranjaHoy();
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

    /** Para poco espacio: «12,5 M», «850 mil» o el valor completo. */
    static String montoCorto(BigDecimal monto) {
        double v = monto.doubleValue();
        if (Math.abs(v) >= 999_500) {
            return String.format(CO, "%.1f M", v / 1_000_000).replace(",0 M", " M");
        }
        return Math.abs(v) >= 1_000 ? Math.round(v / 1_000) + " mil" : String.valueOf(Math.round(v));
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