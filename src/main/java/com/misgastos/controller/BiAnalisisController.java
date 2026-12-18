package com.misgastos.controller;

import com.misgastos.diagnostico.CodigoError;
import com.misgastos.service.AnalisisBiService;
import com.misgastos.service.AnalisisBiService.Alerta;
import com.misgastos.service.AnalisisBiService.Correlacion;
import com.misgastos.service.AnalisisBiService.EstadoCorrelacion;
import com.misgastos.service.AnalisisBiService.GrupoJuego;
import com.misgastos.service.AnalisisBiService.Pronostico;
import com.misgastos.service.AnalisisBiService.ResultadoAlertas;
import com.misgastos.service.AnalisisBiService.ResultadoCorrelacion;
import com.misgastos.service.AnalisisBiService.ResultadoPronosticos;
import com.misgastos.service.EstadisticaBi;
import com.misgastos.service.EstadisticasService;
import com.misgastos.service.EstadisticasService.Indicador;
import com.misgastos.service.EstadisticasService.Tono;
import com.misgastos.service.TableroBiService.Periodo;
import com.misgastos.util.Graficos;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.layout.VBox;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * Inteligencia de negocios, fase 2 (DEC-052): alertas, correlación entre máquinas y pronósticos.
 * Solo consulta. Calcula en un hilo aparte; aquí solo se pinta.
 */
@Slf4j
@Component
public class BiAnalisisController {

    private static final String MES = "Mes completo";
    private static final String QUINCENA = "Quincena";
    private static final String[] QUINCENAS = { "1 al 16", "17 al fin de mes" };
    private static final Locale ES = Locale.forLanguageTag("es-CO");

    @FXML private ComboBox<String> cmbTipo;
    @FXML private ComboBox<YearMonth> cmbMes;
    @FXML private Label lblQuincena;
    @FXML private ComboBox<String> cmbQuincena;
    @FXML private Label lblActualizado;
    @FXML private Label lblAviso;
    @FXML private VBox boxAlertas;
    @FXML private VBox boxCorrelacion;
    @FXML private VBox boxPronosticos;

    @Autowired
    private AnalisisBiService analisisBiService;

    private int consulta;

    private record Resultado(ResultadoAlertas alertas, ResultadoCorrelacion correlacion,
            ResultadoPronosticos pronosticos, com.misgastos.service.DiagnosticoBiService.Diagnostico diagnostico) {
    }

    @Autowired
    private com.misgastos.service.DiagnosticoBiService diagnosticoBiService;
    @FXML private VBox boxDiagnostico;

    @FXML
    public void initialize() {
        configurarExportar();
        log.debug("Inicializando análisis de negocios");
        configurarPeriodo();
        mostrarQuincena();
        escucharCambiosDePeriodo();
        cargar();
    }

    /** Por defecto la última quincena ya terminada. */
    private void configurarPeriodo() {
        cmbTipo.setItems(FXCollections.observableArrayList(MES, QUINCENA));
        cmbTipo.setValue(QUINCENA);
        SelectorMes.configurar(cmbMes);
        LocalDate hoy = LocalDate.now();
        if (hoy.getDayOfMonth() <= 16) {
            cmbMes.setValue(YearMonth.from(hoy).minusMonths(1));
            cmbQuincena.setItems(FXCollections.observableArrayList(QUINCENAS));
            cmbQuincena.getSelectionModel().select(1);
        } else {
            cmbQuincena.setItems(FXCollections.observableArrayList(QUINCENAS));
            cmbQuincena.getSelectionModel().select(0);
        }
    }

    private void escucharCambiosDePeriodo() {
        cmbTipo.valueProperty().addListener((o, a, b) -> {
            mostrarQuincena();
            cargar();
        });
        cmbMes.valueProperty().addListener((o, a, b) -> cargar());
        cmbQuincena.valueProperty().addListener((o, a, b) -> cargar());
    }

    @FXML
    private void handleActualizar() {
        cargar();
    }

    private void mostrarQuincena() {
        boolean q = QUINCENA.equals(cmbTipo.getValue());
        lblQuincena.setVisible(q);
        lblQuincena.setManaged(q);
        cmbQuincena.setVisible(q);
        cmbQuincena.setManaged(q);
    }

    @FXML private javafx.scene.control.MenuButton mnuExportar;
    @Autowired
    private com.misgastos.service.InformeBiService informeBiService;

    /** Botón «Exportar»: el informe de negocios completo del periodo elegido (DEC-057). */
    private void configurarExportar() {
        ExportarInformeBi.configurar(mnuExportar, informeBiService, this::periodoElegido);
    }

    private Periodo periodoElegido() {
        YearMonth mes = cmbMes.getValue();
        if (mes == null) {
            return null;
        }
        if (QUINCENA.equals(cmbTipo.getValue())) {
            return Periodo.quincena(mes, cmbQuincena.getSelectionModel().getSelectedIndex() <= 0 ? 1 : 2);
        }
        return Periodo.mes(mes);
    }

    private void cargar() {
        Periodo periodo = periodoElegido();
        if (periodo == null) {
            return;
        }
        int esta = ++consulta;
        lblActualizado.setText("Calculando…");
        LocalDate hoy = LocalDate.now();
        Task<Resultado> tarea = new Task<>() {
            @Override
            protected Resultado call() {
                return new Resultado(analisisBiService.alertas(periodo, hoy), analisisBiService.correlacion(periodo),
                        analisisBiService.pronosticos(periodo), diagnosticoBiService.evaluar(periodo));
            }
        };
        tarea.setOnSucceeded(e -> {
            if (esta == consulta) {
                pintar(periodo, tarea.getValue());
            }
        });
        tarea.setOnFailed(e -> {
            if (esta != consulta) {
                return;
            }
            Throwable error = tarea.getException();
            log.warn("No se pudo calcular el análisis de negocios: {}", error == null ? "" : error.getMessage(), error);
            boxAlertas.getChildren().clear();
            boxCorrelacion.getChildren().clear();
            boxPronosticos.getChildren().clear();
            boxDiagnostico.getChildren().clear();
            lblActualizado.setText("");
            mostrarAviso(CodigoError.texto(error));
        });
        Thread hilo = new Thread(tarea, "analisis-bi");
        hilo.setDaemon(true);
        hilo.start();
    }

    private void pintar(Periodo periodo, Resultado r) {
        ocultarAviso();
        boxAlertas.getChildren().setAll(alertas(r.alertas()));
        boxCorrelacion.getChildren().setAll(correlacion(r.correlacion()));
        boxPronosticos.getChildren().setAll(pronosticos(r.pronosticos()));
        boxDiagnostico.getChildren().setAll(diagnostico(r.diagnostico()));
        lblActualizado.setText(periodo.etiqueta() + " · actualizado a las "
                + LocalTime.now().format(DateTimeFormatter.ofPattern("h:mm a", Locale.US)).toLowerCase(Locale.ROOT));
    }

    // ==================== DIAGNÓSTICO (fase 5, DEC-056) ====================

    private List<Node> diagnostico(com.misgastos.service.DiagnosticoBiService.Diagnostico d) {
        List<Node> nodos = new ArrayList<>();
        long pendientes = d.recomendaciones().stream()
                .filter(r -> com.misgastos.model.SeguimientoBi.PENDIENTE.equals(r.decision())).count();
        long aceptadas = d.recomendaciones().stream()
                .filter(r -> com.misgastos.model.SeguimientoBi.ACEPTADA.equals(r.decision())).count();
        long descartadas = d.recomendaciones().size() - pendientes - aceptadas;
        nodos.add(Graficos.filaIndicadores(List.of(
                new Indicador("Pendientes", String.valueOf(pendientes), "Esperan su decisión",
                        pendientes > 0 ? Tono.SUBE : Tono.NEUTRO),
                new Indicador("Aceptadas", String.valueOf(aceptadas), "Usted decidió actuar", Tono.NEUTRO),
                new Indicador("Descartadas", String.valueOf(descartadas), "Usted decidió no actuar", Tono.NEUTRO),
                new Indicador("Quincenas evaluadas", "3", "Hasta " + d.ultima().etiqueta(), Tono.NEUTRO))));
        List<Node> tarjeta = new ArrayList<>();
        if (d.recomendaciones().isEmpty()) {
            tarjeta.add(Graficos.vacio("Sin recomendaciones por ahora"));
        }
        for (com.misgastos.service.DiagnosticoBiService.Recomendacion r : d.recomendaciones()) {
            tarjeta.add(recomendacion(r));
        }
        tarjeta.add(nota("Reglas: máquina en el 20 % más bajo del casino por utilidad por día 3 quincenas seguidas "
                + "(con al menos " + com.misgastos.service.DiagnosticoBiService.MINIMO_MAQUINAS
                + " máquinas con lecturas); zona por debajo de la mediana de las zonas 3 quincenas seguidas (con al "
                + "menos " + com.misgastos.service.DiagnosticoBiService.MINIMO_ZONAS + " zonas con datos); zona con "
                + "más máquinas que su capacidad en el plano de hoy. Cada puesto de la ruleta cuenta como máquina. Cada recomendación se "
                + "guarda una vez y conserva su decisión. Son sugerencias, no causas: revise antes de actuar."));
        for (String a : d.avisos()) {
            tarjeta.add(nota("⚠ " + a));
        }
        nodos.add(Graficos.tarjeta("Recomendaciones y seguimiento", "Pendientes primero; luego las más recientes",
                tarjeta.toArray(Node[]::new)));
        return nodos;
    }

    private Node recomendacion(com.misgastos.service.DiagnosticoBiService.Recomendacion r) {
        Label titulo = new Label(r.titulo() + " · detectada el " + fecha(r.detectada()));
        titulo.setStyle("-fx-font-weight: bold;");
        Label texto = new Label(r.texto());
        texto.setWrapText(true);
        texto.setMinHeight(javafx.scene.layout.Region.USE_PREF_SIZE);
        String seguimiento;
        if (com.misgastos.service.DiagnosticoBiService.SOBRE_CAPACIDAD.equals(r.regla())) {
            seguimiento = "Máquinas cuando se detectó: " + numeroEntero(r.valor()) + " · hoy: "
                    + numeroEntero(r.valorActual());
        } else {
            seguimiento = "Por día cuando se detectó: " + pesosLargo(r.valor()) + " · en la última quincena: "
                    + pesosLargo(r.valorActual());
        }
        Label seg = nota(seguimiento);
        String estado = switch (r.decision()) {
            case com.misgastos.model.SeguimientoBi.ACEPTADA -> "Aceptada";
            case com.misgastos.model.SeguimientoBi.DESCARTADA -> "Descartada";
            default -> "Pendiente";
        };
        Label lblEstado = new Label(estado + (r.usuario() == null ? "" : " por " + r.usuario())
                + (r.nota() == null ? "" : " · «" + r.nota() + "»"));
        lblEstado.setWrapText(true);
        lblEstado.setMinHeight(javafx.scene.layout.Region.USE_PREF_SIZE);
        lblEstado.setStyle("-fx-font-weight: bold; -fx-text-fill: " + switch (r.decision()) {
            case com.misgastos.model.SeguimientoBi.ACEPTADA -> "#047857";
            case com.misgastos.model.SeguimientoBi.DESCARTADA -> "#64748B";
            default -> "#B45309";
        } + ";");
        javafx.scene.control.TextField txtNota = new javafx.scene.control.TextField(r.nota() == null ? "" : r.nota());
        txtNota.setPromptText("Nota (opcional)");
        txtNota.setPrefColumnCount(28);
        javafx.scene.control.Button aceptar = boton("Aceptar", "toolbar-blue");
        javafx.scene.control.Button descartar = boton("Descartar", "toolbar-neutral");
        javafx.scene.control.Button pendiente = boton("Dejar pendiente", "toolbar-neutral");
        aceptar.setOnAction(e -> decidir(r.id(), com.misgastos.model.SeguimientoBi.ACEPTADA, txtNota.getText()));
        descartar.setOnAction(e -> decidir(r.id(), com.misgastos.model.SeguimientoBi.DESCARTADA, txtNota.getText()));
        pendiente.setOnAction(e -> decidir(r.id(), com.misgastos.model.SeguimientoBi.PENDIENTE, txtNota.getText()));
        javafx.scene.layout.HBox acciones = new javafx.scene.layout.HBox(8, txtNota, aceptar, descartar, pendiente);
        acciones.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        VBox caja = new VBox(4, titulo, texto, seg, lblEstado, acciones);
        caja.setStyle("-fx-padding: 8 10; -fx-background-color: #F8FAFC; -fx-background-radius: 8; "
                + "-fx-border-color: #E2E8F0; -fx-border-radius: 8;");
        return caja;
    }

    private static javafx.scene.control.Button boton(String texto, String estilo) {
        javafx.scene.control.Button b = new javafx.scene.control.Button(texto);
        b.getStyleClass().addAll("toolbar-button", estilo);
        return b;
    }

    private void decidir(Long id, String decision, String nota) {
        Task<Void> tarea = new Task<>() {
            @Override
            protected Void call() {
                diagnosticoBiService.decidir(id, decision, nota);
                return null;
            }
        };
        tarea.setOnSucceeded(e -> cargar());
        tarea.setOnFailed(e -> mostrarAviso(CodigoError.texto(tarea.getException())));
        Thread hilo = new Thread(tarea, "decision-bi");
        hilo.setDaemon(true);
        hilo.start();
    }

    private static String fecha(LocalDate f) {
        return f == null ? "" : String.format("%02d/%02d/%d", f.getDayOfMonth(), f.getMonthValue(), f.getYear());
    }

    private static String pesosLargo(Long v) {
        return v == null ? "sin datos" : EstadisticasService.pesos(v);
    }

    private static String numeroEntero(Long v) {
        return v == null ? "—" : String.valueOf(v);
    }

    // ==================== ALERTAS ====================

    private List<Node> alertas(ResultadoAlertas r) {
        List<Node> nodos = new ArrayList<>();
        long caidas = r.alertas().stream().filter(a -> a.tipo() == AnalisisBiService.TipoAlerta.CAIDA).count();
        long negativas = r.alertas().stream().filter(a -> a.tipo() == AnalisisBiService.TipoAlerta.NEGATIVA_SEGUIDA)
                .count();
        long sinLecturas = r.alertas().stream().filter(a -> a.tipo() == AnalisisBiService.TipoAlerta.SIN_LECTURAS)
                .count();
        nodos.add(Graficos.filaIndicadores(List.of(
                new Indicador("Equipos revisados", String.valueOf(r.revisados()), r.quincena().etiqueta(), Tono.NEUTRO),
                new Indicador("Caídas fuera de lo normal", String.valueOf(caidas), "Frente a sus últimas quincenas",
                        caidas > 0 ? Tono.SUBE : Tono.NEUTRO),
                new Indicador("Negativas dos veces seguidas", String.valueOf(negativas), "Esta y la quincena anterior",
                        negativas > 0 ? Tono.SUBE : Tono.NEUTRO),
                new Indicador("Sin lecturas", r.cerrada() ? String.valueOf(sinLecturas) : "—",
                        r.cerrada() ? "Máquinas activas" : "La quincena aún no termina",
                        sinLecturas > 0 ? Tono.SUBE : Tono.NEUTRO))));

        Node contenido;
        if (r.alertas().isEmpty()) {
            contenido = Graficos.vacio("Sin alertas en esta quincena");
        } else {
            TableView<Alerta> tabla = new TableView<>(FXCollections.observableArrayList(r.alertas()));
            tabla.getColumns().add(columna("Alerta", a -> a.tipo().titulo(), false));
            tabla.getColumns().add(columna("Equipo", Alerta::clave, false));
            tabla.getColumns().add(columna("Nombre", Alerta::nombre, false));
            tabla.getColumns().add(columna("Detalle", Alerta::detalle, false));
            anchos(tabla, 0.27, 0.07, 0.13, 0.53);
            tabla.setPrefHeight(altoTabla(r.alertas().size()));
            contenido = tabla;
        }
        String reglas = "Caída: la utilidad por día de la quincena queda por debajo de la mediana de sus últimas "
                + AnalisisBiService.VENTANA_CAIDA + " quincenas menos " + (int) AnalisisBiService.DESVIACIONES_CAIDA
                + " desviaciones robustas; necesita " + AnalisisBiService.MINIMO_CAIDA
                + " quincenas previas con lecturas. Cada puesto de la ruleta se revisa como una máquina. "
                + "Las alertas dicen qué cambió, no la causa: revise la máquina antes de decidir.";
        List<Node> tarjeta = new ArrayList<>(List.of(contenido, nota(reglas)));
        if (!r.sinHistoria().isEmpty()) {
            tarjeta.add(nota("Datos insuficientes para la alerta de caída (menos de " + AnalisisBiService.MINIMO_CAIDA
                    + " quincenas previas): " + String.join(", ", r.sinHistoria()) + "."));
        }
        nodos.add(Graficos.tarjeta("Alertas de " + r.quincena().etiqueta(), "Ordenadas por tipo y equipo",
                tarjeta.toArray(Node[]::new)));
        return nodos;
    }

    // ==================== CORRELACIÓN ====================

    private List<Node> correlacion(ResultadoCorrelacion r) {
        TableView<Correlacion> tabla = new TableView<>(FXCollections.observableArrayList(r.pares()));
        tabla.getColumns().add(columna("Variables", c -> c.variableA() + " · " + c.variableB(), false));
        tabla.getColumns().add(columna("n", c -> String.valueOf(c.n()), true));
        tabla.getColumns().add(columna("Pearson r", c -> numero(c.pearson()), true));
        tabla.getColumns().add(columna("p", c -> valorP(c.pPearson()), true));
        tabla.getColumns().add(columna("Spearman ρ", c -> numero(c.spearman()), true));
        tabla.getColumns().add(columna("p", c -> valorP(c.pSpearman()), true));
        tabla.getColumns().add(columna("Lectura", BiAnalisisController::lectura, false));
        anchos(tabla, 0.3, 0.04, 0.07, 0.06, 0.08, 0.06, 0.39);
        tabla.setPrefHeight(altoTabla(r.pares().size()));

        TableView<GrupoJuego> juegos = new TableView<>(FXCollections.observableArrayList(r.juegos()));
        juegos.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        juegos.getColumns().add(columna("Juego", GrupoJuego::juego, false));
        juegos.getColumns().add(columna("Máquinas", g -> String.valueOf(g.n()), true));
        juegos.getColumns().add(columna("Mediana de utilidad por día", g -> pesos(g.medianaDia()), true));
        BiTableroController.anchoSegunTexto(juegos);
        juegos.setPrefHeight(altoTabla(r.juegos().size()));

        return List.of(
                Graficos.tarjeta("Correlación entre máquinas", r.periodo().etiqueta() + " · " + r.maquinasConDatos()
                        + " máquinas con lecturas (los puestos de la ruleta incluidos)", tabla,
                        nota("Pearson mide si van juntas en línea recta; Spearman, si suben o bajan juntas aunque no "
                                + "sea en línea recta. Con menos de " + EstadisticaBi.MINIMO_CORRELACION
                                + " máquinas no se calcula; con menos de " + EstadisticaBi.AVISO_MUESTRA_PEQUENA
                                + " se marca «muestra pequeña». p menor que 0,05 indica que es poco probable que sea "
                                + "azar. Correlación no es causalidad: que dos cosas se muevan juntas no dice que una "
                                + "cause la otra.")),
                Graficos.tarjeta("Por juego", "El juego es una categoría: se compara por grupos, no con números",
                        r.juegos().isEmpty() ? Graficos.vacio("Sin datos en este periodo") : juegos,
                        nota("Grupos de pocas máquinas no permiten concluir.")));
    }

    private static String lectura(Correlacion c) {
        if (c.estado() == EstadoCorrelacion.DATOS_INSUFICIENTES) {
            return "Datos insuficientes (menos de " + EstadisticaBi.MINIMO_CORRELACION + " máquinas)";
        }
        if (c.estado() == EstadoCorrelacion.SIN_VARIACION) {
            return "No se puede calcular: una de las dos no varía entre máquinas";
        }
        String texto = "Asociación " + EstadisticaBi.fuerza(c.spearman()) + (c.spearman() >= 0 ? " positiva" : " negativa");
        if (!(c.pSpearman() < 0.05)) {
            texto += "; podría ser azar (p ≥ 0,05)";
        }
        if (c.estado() == EstadoCorrelacion.MUESTRA_PEQUENA) {
            texto += " · muestra pequeña";
        }
        return texto;
    }

    // ==================== PRONÓSTICOS ====================

    private List<Node> pronosticos(ResultadoPronosticos r) {
        Pronostico c = r.casino();
        Node casino;
        if (!c.suficiente()) {
            casino = Graficos.vacio("Pocos datos para pronosticar: " + c.quincenasConDatos() + " de "
                    + AnalisisBiService.MINIMO_PRONOSTICO + " quincenas con lecturas");
        } else {
            casino = new VBox(8,
                    Graficos.filaIndicadores(List.of(
                            new Indicador("Utilidad por día estimada", pesos(c.porDia()), c.siguiente().etiqueta(),
                                    Tono.NEUTRO),
                            new Indicador("Rango probable por día", pesos(c.rangoMin()) + " a " + pesos(c.rangoMax()),
                                    "Según los errores de las últimas " + AnalisisBiService.VALIDACION + " quincenas",
                                    Tono.NEUTRO),
                            new Indicador("Quincena completa estimada", pesos(c.totalQuincena()),
                                    "Utilidad por día × días de la quincena", Tono.NEUTRO))),
                    nota("Método: " + c.metodo() + ". Error medio probado: promedio " + pesos(c.errorPromedio())
                            + " por día, tendencia " + pesos(c.errorTendencia()) + " por día."),
                    c.historia().size() < 2 ? Graficos.vacio("Sin historia") : Graficos.tendenciaPesos(c.historia()));
        }

        TableView<Pronostico> tabla = new TableView<>(FXCollections.observableArrayList(r.equipos()));
        tabla.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        tabla.getColumns().add(columna("Equipo", Pronostico::nombre, false));
        tabla.getColumns().add(columna("Quincenas con datos", p -> String.valueOf(p.quincenasConDatos()), true));
        tabla.getColumns().add(columna("Método", p -> p.suficiente() ? p.metodo() : "Pocos datos", false));
        tabla.getColumns().add(columna("Utilidad por día", p -> p.suficiente() ? pesos(p.porDia()) : "—", true));
        tabla.getColumns().add(columna("Rango por día",
                p -> p.suficiente() ? pesos(p.rangoMin()) + " a " + pesos(p.rangoMax()) : "—", true));
        tabla.getColumns().add(columna("Quincena completa", p -> p.suficiente() ? pesos(p.totalQuincena()) : "—", true));
        BiTableroController.anchoSegunTexto(tabla);
        tabla.setPrefHeight(altoTabla(r.equipos().size()));

        String supuestos = "Es una estimación: supone que cada equipo sigue como en sus últimas quincenas. No sabe de "
                + "traslados, daños, cierres ni temporadas. Se prueban dos métodos (promedio de las últimas "
                + AnalisisBiService.VENTANA_PROMEDIO + " quincenas y tendencia en línea recta) contra las últimas "
                + AnalisisBiService.VALIDACION + " quincenas conocidas y se usa el que menos se equivocó. Necesita "
                + AnalisisBiService.MINIMO_PRONOSTICO + " quincenas con lecturas.";
        return List.of(
                Graficos.tarjeta("Casino completo · " + c.siguiente().etiqueta(),
                        "Utilidad por día de todas las máquinas", casino),
                Graficos.tarjeta("Por máquina · " + c.siguiente().etiqueta(), "Cada puesto de la ruleta cuenta como una máquina",
                        tabla, nota(supuestos)));
    }

    // ==================== AYUDAS ====================

    private static <T> TableColumn<T, String> columna(String titulo, Function<T, String> valor, boolean derecha) {
        TableColumn<T, String> c = new TableColumn<>(titulo);
        c.setCellValueFactory(d -> new SimpleStringProperty(valor.apply(d.getValue())));
        c.setSortable(false);
        if (derecha) {
            c.setStyle("-fx-alignment: CENTER-RIGHT;");
        }
        return c;
    }

    /**
     * Reparte el ancho de la tabla entre sus columnas según las fracciones dadas (los textos largos
     * no se cortan como con el reparto en partes iguales).
     */
    private static void anchos(TableView<?> tabla, double... fracciones) {
        tabla.setColumnResizePolicy(TableView.UNCONSTRAINED_RESIZE_POLICY);
        for (int i = 0; i < fracciones.length && i < tabla.getColumns().size(); i++) {
            tabla.getColumns().get(i).prefWidthProperty().bind(tabla.widthProperty().subtract(20).multiply(fracciones[i]));
        }
        // Todas miden al menos su título y su dato más largo, también la última (el texto largo, que se
        // cortaba con «…»); si no caben, la tabla muestra su barra horizontal
        javafx.scene.text.Text medida = new javafx.scene.text.Text();
        medida.setFont(javafx.scene.text.Font.font("Segoe UI", javafx.scene.text.FontWeight.BOLD, 13));
        for (int i = 0; i < tabla.getColumns().size(); i++) {
            minimoSegunTexto(tabla, i, medida);
        }
    }

    private static <T> void minimoSegunTexto(TableView<T> tabla, int i, javafx.scene.text.Text medida) {
        TableColumn<T, ?> c = tabla.getColumns().get(i);
        medida.setFont(javafx.scene.text.Font.font("Segoe UI", javafx.scene.text.FontWeight.BOLD, 12));
        medida.setText(c.getText());
        double ancho = medida.getLayoutBounds().getWidth();
        medida.setFont(javafx.scene.text.Font.font("Segoe UI", 12.5));
        for (T fila : tabla.getItems()) {
            Object v = c.getCellObservableValue(fila) == null ? null : c.getCellObservableValue(fila).getValue();
            if (v != null) {
                medida.setText(v.toString());
                ancho = Math.max(ancho, medida.getLayoutBounds().getWidth());
            }
        }
        c.setMinWidth(Math.ceil(ancho) + 20);
    }

    private static double altoTabla(int filas) {
        return Math.min(Math.max(filas, 1), 30) * 34 + 48;
    }

    private static Label nota(String texto) {
        Label l = new Label(texto);
        l.setWrapText(true);
        l.setStyle("-fx-text-fill: #64748B; -fx-font-size: 11.5px;");
        return l;
    }

    private static String numero(double v) {
        return Double.isNaN(v) ? "—" : String.format(ES, "%.2f", v);
    }

    private static String valorP(double p) {
        if (Double.isNaN(p)) {
            return "—";
        }
        return p < 0.001 ? "< 0,001" : String.format(ES, "%.3f", p);
    }

    private static String pesos(double v) {
        return Double.isNaN(v) ? "—" : EstadisticasService.pesos(Math.round(v));
    }

    private static String pesos(BigDecimal v) {
        return v == null ? "—" : EstadisticasService.pesos(v.longValue());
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
