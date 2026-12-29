package com.misgastos.controller;

import com.misgastos.diagnostico.CodigoError;
import com.misgastos.service.AnalisisBiService;
import com.misgastos.service.AnalisisBiService.Alerta;
import com.misgastos.service.AnalisisBiService.GrupoJuego;
import com.misgastos.service.AnalisisBiService.GrupoRespuesta;
import com.misgastos.service.AnalisisBiService.MaquinaRespuesta;
import com.misgastos.service.AnalisisBiService.Pronostico;
import com.misgastos.service.AnalisisBiService.ResultadoAlertas;
import com.misgastos.service.AnalisisBiService.ResultadoRespuesta;
import com.misgastos.service.AnalisisBiService.ResultadoPronosticos;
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
import javafx.geometry.Pos;
import javafx.scene.layout.Region;
import javafx.scene.layout.Priority;
import javafx.scene.layout.HBox;
import javafx.scene.control.Tooltip;
import javafx.scene.control.Hyperlink;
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
 * Inteligencia de negocios, fase 2 (DEC-052): alertas, qué máquinas responden (DEC-083) y pronósticos.
 * Solo consulta. Calcula en un hilo aparte; aquí solo se pinta.
 */
@Slf4j
@Component
public class BiAnalisisController {

    private static final String MES = "Mes completo";
    private static final String QUINCENA = "Quincena";
    private static final String[] QUINCENAS = { "1 al 16", "17 al fin de mes" };

    @FXML private ComboBox<String> cmbTipo;
    @FXML private ComboBox<YearMonth> cmbMes;
    @FXML private Label lblQuincena;
    @FXML private ComboBox<String> cmbQuincena;
    @FXML private Label lblActualizado;
    @FXML private Label lblAviso;
    @FXML private VBox boxAlertas;
    @FXML private VBox boxRespuesta;
    @FXML private VBox boxPronosticos;

    @Autowired
    private AnalisisBiService analisisBiService;

    private int consulta;

    private record Resultado(ResultadoAlertas alertas, ResultadoRespuesta respuesta,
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
                return new Resultado(analisisBiService.alertas(periodo, hoy), analisisBiService.respuesta(periodo),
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
            boxRespuesta.getChildren().clear();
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
        boxRespuesta.getChildren().setAll(respuesta(r.respuesta()));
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

    // ==================== ¿QUÉ MÁQUINAS RESPONDEN? ====================

    /** Máquinas a la vista en cada grupo; las demás salen con «Ver las N». */
    private static final int MAQUINAS_POR_GRUPO = 4;

    private List<Node> respuesta(ResultadoRespuesta r) {
        List<Node> nodos = new ArrayList<>();
        Label detalle = new Label(r.detalle());
        detalle.setWrapText(true);
        detalle.setStyle("-fx-font-size: 13px; -fx-text-fill: #334155;");
        VBox conclusion = Graficos.tarjeta(r.titulo(), r.periodo().etiqueta() + " contra "
                + r.periodo().anterior().etiqueta(), detalle);
        if (r.suficiente()) {
            conclusion.getChildren().add(nota("La máquina del medio pasó de " + pesos(r.medioAntes()) + " a "
                    + pesos(r.medioAhora()) + " por día."));
        }
        if (!r.periodo().hasta().isBefore(LocalDate.now())) {
            conclusion.getChildren().add(nota("Este periodo todavía no termina: el resultado puede cambiar."));
        }
        nodos.add(conclusion);
        if (r.suficiente()) {
            nodos.add(Graficos.columnas(2, java.util.Arrays.stream(GrupoRespuesta.values())
                    .map(g -> grupo(g, r.de(g))).toArray(Node[]::new)));
            nodos.add(comoLeerlo(r));
        }
        nodos.add(juegos(r.juegos()));
        return nodos;
    }

    private static Node grupo(GrupoRespuesta grupo, List<MaquinaRespuesta> maquinas) {
        Label titulo = new Label(grupo.titulo());
        titulo.setStyle("-fx-font-size: 14px; -fx-font-weight: bold; -fx-text-fill: #1A2236;");
        Label cuantas = new Label(String.valueOf(maquinas.size()));
        cuantas.setStyle("-fx-font-size: 20px; -fx-font-weight: bold; -fx-text-fill: #1A2236;");
        VBox lista = new VBox();
        VBox caja = new VBox(4, extremos(titulo, cuantas), nota(grupo.consejo()), lista);
        if (maquinas.isEmpty()) {
            lista.getChildren().add(Graficos.vacio("Ninguna en este periodo"));
        } else {
            lista.getChildren().add(extremos(nota("Máquina"), nota("Ganaba → gana por día")));
            maquinas.stream().limit(MAQUINAS_POR_GRUPO).forEach(m -> lista.getChildren().add(filaMaquina(m)));
        }
        if (maquinas.size() > MAQUINAS_POR_GRUPO) {
            Hyperlink ver = new Hyperlink("Ver las " + maquinas.size());
            ver.setOnAction(e -> {
                maquinas.stream().skip(MAQUINAS_POR_GRUPO).forEach(m -> lista.getChildren().add(filaMaquina(m)));
                caja.getChildren().remove(ver);
            });
            caja.getChildren().add(ver);
        }
        String color = switch (grupo) {
            case SIGUEN_ARRIBA -> "#1D4ED8";
            case BAJARON -> "#FB7185";
            case SUBIERON -> "#06B6D4";
            case SIGUEN_ABAJO -> "#94A3B8";
        };
        caja.setStyle("-fx-background-color: white; -fx-border-color: #E5E7EB #E5E7EB #E5E7EB " + color
                + "; -fx-border-width: 1 1 1 4; -fx-border-radius: 10; -fx-background-radius: 10; -fx-padding: 10 14;");
        caja.setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);
        return caja;
    }

    private static Node filaMaquina(MaquinaRespuesta m) {
        String texto = m.clave() + (m.nombre() == null || m.nombre().isBlank() ? "" : " · " + m.nombre());
        Label nombre = new Label(texto);
        nombre.setTooltip(new Tooltip(texto));
        Label valores = new Label(pesos(m.antes()) + " → " + pesos(m.ahora()));
        valores.setStyle(m.ahora().signum() < 0 ? "-fx-text-fill: #B91C1C;" : "-fx-text-fill: #1A2236;");
        HBox fila = extremos(nombre, valores);
        fila.setStyle("-fx-border-color: #EEF0F6 transparent transparent transparent; -fx-padding: 4 0;");
        return fila;
    }

    /** El primero a la izquierda (se acorta si no cabe) y el segundo completo a la derecha. */
    private static HBox extremos(Label izquierda, Label derecha) {
        izquierda.setMinWidth(0);
        izquierda.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(izquierda, Priority.ALWAYS);
        derecha.setMinWidth(Region.USE_PREF_SIZE);
        HBox fila = new HBox(8, izquierda, derecha);
        fila.setAlignment(Pos.CENTER_LEFT);
        return fila;
    }

    private static Node comoLeerlo(ResultadoRespuesta r) {
        VBox caja = Graficos.tarjeta("Cómo leer esto", "En palabras sencillas",
                nota("• Imagina todas las máquinas en fila, de la que menos gana a la que más gana. La del centro es "
                        + "«la máquina del medio»."),
                nota("• «Arriba» es ganar por día lo mismo o más que la del medio. «Abajo» es ganar menos que ella."),
                nota("• Si todo el casino gana menos, una máquina puede seguir arriba aunque también haya bajado. "
                        + "Por eso se ven los dos valores."),
                nota("• Si una máquina gana casi lo mismo que la del medio, puede cambiar de grupo por muy poca plata."),
                nota("• Esto muestra dónde mirar, no por qué cambió. Revisa si hubo un daño, un traslado o un cambio "
                        + "de juego antes de decidir."));
        if (!r.sinComparar().isEmpty()) {
            caja.getChildren().add(nota("• Sin comparar, porque les faltan lecturas en uno de los dos periodos: "
                    + String.join(", ", r.sinComparar()) + "."));
        }
        return caja;
    }

    private static Node juegos(List<GrupoJuego> juegos) {
        VBox caja = Graficos.tarjeta("Qué tipo de juego gana más",
                "Lo que gana por día la máquina del medio de cada juego");
        if (juegos.isEmpty()) {
            caja.getChildren().add(Graficos.vacio("Sin datos en este periodo"));
            return caja;
        }
        double mayor = juegos.stream().mapToDouble(g -> g.medianaDia().doubleValue()).max().orElse(0);
        for (GrupoJuego g : juegos) {
            Label nombre = new Label(g.juego() + "  ·  " + g.n() + (g.n() == 1 ? " máquina" : " máquinas"));
            Label valor = new Label(pesos(g.medianaDia()));
            valor.setStyle("-fx-font-weight: bold;");
            Region barra = new Region();
            barra.setMinSize(0, 8);
            barra.setPrefHeight(8);
            barra.setStyle("-fx-background-color: #1D4ED8; -fx-background-radius: 0 4 4 0;");
            HBox pista = new HBox(barra);
            double parte = mayor <= 0 ? 0 : Math.max(0, g.medianaDia().doubleValue() / mayor);
            barra.prefWidthProperty().bind(pista.widthProperty().multiply(parte));
            caja.getChildren().add(new VBox(2, extremos(nombre, valor), pista));
        }
        caja.getChildren().add(nota("Si un juego tiene pocas máquinas, tómalo con cuidado: una sola puede cambiar el "
                + "resultado."));
        return caja;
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
