package com.misgastos.controller;

import com.misgastos.diagnostico.CodigoError;
import com.misgastos.model.Empleado;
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
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.function.ToIntFunction;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.scene.text.Text;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import com.misgastos.util.Avatares;
import com.misgastos.util.CeldaFila;
import com.misgastos.util.Formatos;
import com.misgastos.util.Visibilidad;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import javafx.beans.property.SimpleObjectProperty;

/**
 * Pestaña «Reparto» de Turnos (mejora 8): cuántos turnos, domingos, festivos y horas lleva cada
 * persona en el periodo elegido. Solo consulta. Se recalcula al abrir la pestaña.
 */
@Slf4j
@Component
public class RepartoTurnosController {

    private static final DateTimeFormatter FECHA = Formatos.FECHA;
    private static final Locale ES = new Locale("es", "CO");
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
    @FXML private Label lblAviso;
    @FXML private HBox cajaResumen;
    @FXML private VBox tarjetaDomingo;
    @FXML private Label lblDestacado;
    @FXML private Label lblDestacadoDetalle;
    @FXML private Label lblDomingos;
    @FXML private Label lblDomingosDetalle;
    @FXML private Label lblHoras;
    @FXML private Label lblHorasDetalle;
    @FXML private TableView<FilaReparto> tablaReparto;
    @FXML private HBox barraPromedio;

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
        tablaReparto.getItems().clear();
        mostrarResumen(List.of(), LocalDate.now());
        Visibilidad.mostrar(lblAviso, false);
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
            armarColumnas(filas, hasta);
            tablaReparto.setItems(FXCollections.observableArrayList(filas));
            mostrarResumen(filas, hasta);
            Visibilidad.mostrar(lblAviso, false);
            log.debug("Reparto mostrado: {} personas", filas.size());
        } catch (Exception e) {
            log.error("No se pudo calcular el reparto de turnos", e);
            tablaReparto.getItems().clear();
            mostrarResumen(List.of(), hasta);
            lblAviso.setText("⚠ No se pudo calcular el reparto: " + CodigoError.texto(e));
            Visibilidad.mostrar(lblAviso, true);
        }
    }

    /** Una columna por turno activo (y por los inactivos que aparezcan en el periodo). */
    private void armarColumnas(List<FilaReparto> filas, LocalDate hasta) {
        tablaReparto.getColumns().clear();
        barraPromedio.getChildren().clear();
        TableColumn<FilaReparto, String> persona = new TableColumn<>("Persona");
        persona.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().empleado().getNombre()));
        persona.setCellFactory(c -> new CeldaFila<>((f, celda) -> dibujoPersona(f.empleado(), persona)));
        persona.setMinWidth(180);
        persona.setPrefWidth(250);
        tablaReparto.getColumns().add(persona);
        promedio("Promedio por persona", persona).getStyleClass().add("hq-total-equipo");

        List<Turno> turnos = new ArrayList<>();
        for (Turno t : turnoService.listarTodos()) {
            boolean aparece = filas.stream().anyMatch(f -> f.turnos(t.getId()) > 0);
            if (t.isActivo() || aparece) {
                turnos.add(t);
            }
        }
        turnos.sort(Comparator.comparingInt(Turno::getOrden));
        for (Turno t : turnos) {
            agregarNumero(filas, t.getNombre(), "veces", 88, f -> f.turnos(t.getId()));
        }
        agregarNumero(filas, "Domingos", "trabajados", 84, FilaReparto::domingosTrabajados);
        agregarNumero(filas, "Domingos", "libres", 84, FilaReparto::domingosLibres);
        agregarNumero(filas, "Festivos", "trabajados", 84, FilaReparto::festivosTrabajados);

        TableColumn<FilaReparto, String> horas = columna(filas, "Horas", "programadas", 116, FilaReparto::minutos,
                RepartoTurnosController::horas);
        horas.setComparator(Comparator.comparingInt(RepartoTurnosController::minutos));
        promedio(horas((int) Math.round(media(filas, FilaReparto::minutos))), horas);

        TableColumn<FilaReparto, LocalDate> ultimo = new TableColumn<>();
        titulo(ultimo, "Último domingo", "libre");
        ultimo.setCellValueFactory(c -> new SimpleObjectProperty<>(c.getValue().ultimoDomingoLibre()));
        ultimo.setMinWidth(126);
        ultimo.setPrefWidth(140);
        ultimo.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(LocalDate fecha, boolean empty) {
                super.updateItem(fecha, empty);
                boolean vacia = empty || getTableRow() == null || getTableRow().getItem() == null;
                setGraphic(vacia ? null : dibujoUltimo(fecha, hasta));
            }
        });
        tablaReparto.getColumns().add(ultimo);
    }

    private void agregarNumero(List<FilaReparto> filas, String nombre, String detalle, double ancho,
            ToIntFunction<FilaReparto> valor) {
        TableColumn<FilaReparto, String> columna = columna(filas, nombre, detalle, ancho, valor, String::valueOf);
        columna.setComparator(Comparator.comparingInt(Integer::parseInt));
        promedio(new DecimalFormat("0.#", DecimalFormatSymbols.getInstance(ES)).format(media(filas, valor)), columna);
    }

    /** Columna centrada; resalta el valor más alto, salvo que todos estén iguales. */
    private TableColumn<FilaReparto, String> columna(List<FilaReparto> filas, String nombre, String detalle,
            double ancho, ToIntFunction<FilaReparto> valor, Function<Integer, String> texto) {
        int mayor = filas.stream().mapToInt(valor).max().orElse(0);
        int menor = filas.stream().mapToInt(valor).min().orElse(0);
        TableColumn<FilaReparto, String> columna = new TableColumn<>();
        titulo(columna, nombre, detalle);
        columna.setCellValueFactory(c -> new SimpleStringProperty(texto.apply(valor.applyAsInt(c.getValue()))));
        columna.setCellFactory(c -> new CeldaFila<>((f, celda) -> {
            int n = valor.applyAsInt(f);
            return etiqueta(texto.apply(n), "rep-valor",
                    n == mayor && mayor > menor ? "rep-mayor" : n == 0 ? "hq-cero" : null);
        }));
        columna.setMinWidth(ancho);
        columna.setPrefWidth(ancho + 8);
        tablaReparto.getColumns().add(columna);
        return columna;
    }

    private static void titulo(TableColumn<?, ?> columna, String nombre, String detalle) {
        VBox caja = new VBox(etiqueta(nombre, "hq-sigla", null), etiqueta(detalle, "hq-significado", null));
        caja.setAlignment(Pos.CENTER);
        columna.setGraphic(caja);
        columna.getStyleClass().add("tur-columna-centro");
    }

    private static double media(List<FilaReparto> filas, ToIntFunction<FilaReparto> valor) {
        return filas.stream().mapToInt(valor).average().orElse(0);
    }

    /** El promedio mide lo mismo que su columna, para quedar justo debajo. */
    private Label promedio(String texto, TableColumn<?, ?> columna) {
        Label promedio = new Label(texto);
        promedio.prefWidthProperty().bind(columna.widthProperty());
        barraPromedio.getChildren().add(promedio);
        return promedio;
    }

    private static Label etiqueta(String texto, String clase, String otraClase) {
        Label etiqueta = new Label(texto);
        etiqueta.getStyleClass().add(clase);
        if (otraClase != null) {
            etiqueta.getStyleClass().add(otraClase);
        }
        return etiqueta;
    }

    private static HBox dibujoPersona(Empleado e, TableColumn<?, ?> columna) {
        // Un nombre largo pasa a otro renglón en lugar de cortarse
        Text nombre = new Text(e.getNombre());
        nombre.getStyleClass().add("rep-nombre");
        nombre.wrappingWidthProperty().bind(columna.widthProperty().subtract(66));
        VBox textos = new VBox(nombre,
                etiqueta(e.isEsEncargada() ? "Encargada" : "Rotativo", "emp-tiempo", null));
        textos.setAlignment(Pos.CENTER_LEFT);
        HBox caja = new HBox(9, Avatares.dibujo(e.getAvatar(), Avatares.iniciales(e.getNombre()), 30, "emp-iniciales"),
                textos);
        caja.setAlignment(Pos.CENTER_LEFT);
        return caja;
    }

    private static VBox dibujoUltimo(LocalDate fecha, LocalDate hasta) {
        String clase = atrasado(fecha, hasta) ? "rep-atrasado" : null;
        VBox caja = new VBox(etiqueta(fecha == null ? "Ninguno" : fecha.format(FECHA), "rep-valor", clase),
                etiqueta(hace(fecha, hasta), "emp-tiempo", clase));
        caja.setAlignment(Pos.CENTER);
        return caja;
    }

    /** Las semanas se cuentan hasta el domingo en que termina el periodo, igual en la tabla y en la tarjeta. */
    static boolean atrasado(LocalDate ultimoLibre, LocalDate hasta) {
        return ultimoLibre == null || ChronoUnit.WEEKS.between(ultimoLibre, hasta) > SEMANAS_ALERTA;
    }

    static String hace(LocalDate ultimoLibre, LocalDate hasta) {
        if (ultimoLibre == null) {
            return "en el último año";
        }
        long semanas = ChronoUnit.WEEKS.between(ultimoLibre, hasta);
        return semanas == 0 ? "esta semana" : "hace " + semanas + (semanas == 1 ? " semana" : " semanas");
    }

    /** Tarjetas: quien lleva más tiempo sin domingo libre (la tabla ya viene en ese orden) y qué tan parejos van. */
    private void mostrarResumen(List<FilaReparto> filas, LocalDate hasta) {
        Visibilidad.mostrar(cajaResumen, !filas.isEmpty());
        Visibilidad.mostrar(barraPromedio, !filas.isEmpty());
        tarjetaDomingo.getStyleClass().remove("cam-tarjeta-aviso");
        if (filas.isEmpty()) {
            return;
        }
        FilaReparto primero = filas.get(0);
        LocalDate ultimo = primero.ultimoDomingoLibre();
        lblDestacado.setText(primero.empleado().getNombre());
        lblDestacadoDetalle.setText(ultimo == null ? "ninguno en el último año"
                : "último: " + ultimo.format(FECHA) + ", " + hace(ultimo, hasta));
        if (atrasado(ultimo, hasta)) {
            tarjetaDomingo.getStyleClass().add("cam-tarjeta-aviso");
        }
        mostrarRango(filas, FilaReparto::domingosTrabajados, String::valueOf, lblDomingos, lblDomingosDetalle);
        mostrarRango(filas, FilaReparto::minutos, RepartoTurnosController::horas, lblHoras, lblHorasDetalle);
    }

    private static void mostrarRango(List<FilaReparto> filas, ToIntFunction<FilaReparto> valor,
            Function<Integer, String> texto, Label rango, Label detalle) {
        int menor = filas.stream().mapToInt(valor).min().orElse(0);
        int mayor = filas.stream().mapToInt(valor).max().orElse(0);
        rango.setText(menor == mayor ? texto.apply(mayor) : "Entre " + texto.apply(menor) + " y " + texto.apply(mayor));
        detalle.setText(menor == mayor ? "igual para todos" : "diferencia de " + texto.apply(mayor - menor));
    }

    /** "7 h 30 min" a 450, para ordenar por tiempo y no por texto. */
    static int minutos(String horas) {
        String[] partes = horas.split(" ");
        return Integer.parseInt(partes[0]) * 60 + (partes.length > 2 ? Integer.parseInt(partes[2]) : 0);
    }

    /** 450 minutos = "7 h 30 min". */
    static String horas(int minutos) {
        int h = minutos / 60;
        int m = minutos % 60;
        return m == 0 ? h + " h" : h + " h " + m + " min";
    }
}
