package com.misgastos.controller;

import com.misgastos.diagnostico.CodigoError;
import com.misgastos.service.EstadisticasService;
import com.misgastos.service.EstadisticasService.Indicador;
import com.misgastos.service.EstadisticasService.Puesto;
import com.misgastos.service.EstadisticasService.Tono;
import com.misgastos.service.TableroBiService;
import com.misgastos.service.TableroBiService.FilaEquipo;
import com.misgastos.service.TableroBiService.Periodo;
import com.misgastos.service.TableroBiService.PuestoRuleta;
import com.misgastos.service.TableroBiService.SerieEquipo;
import com.misgastos.service.TableroBiService.Tablero;
import com.misgastos.service.TableroBiService.Tendencias;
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
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * Inteligencia de negocios, fase 1: tablero ejecutivo, máquinas, comparativo y tendencias. Solo
 * consulta. El cálculo corre fuera del hilo de la pantalla; aquí solo se pinta.
 */
@Slf4j
@Component
public class BiTableroController {

    private static final String MES = "Mes completo";
    private static final String QUINCENA = "Quincena";
    private static final String[] QUINCENAS = { "1 al 16", "17 al fin de mes" };
    private static final String NOTA_ESTIMADO = "* Los gastos cargados a una máquina van enteros a ella; el resto se "
            + "reparte en partes iguales por día en servicio de cada máquina (los días fuera de servicio no cuentan); "
            + "cada puesto de la ruleta cuenta como una máquina. Esa parte repartida es un estimado.";
    private static final int TOP = 5;

    @FXML private ComboBox<String> cmbTipo;
    @FXML private ComboBox<YearMonth> cmbMes;
    @FXML private Label lblQuincena;
    @FXML private ComboBox<String> cmbQuincena;
    @FXML private Label lblActualizado;
    @FXML private Label lblAviso;
    @FXML private VBox boxEjecutivo;
    @FXML private VBox boxMaquinas;
    @FXML private VBox boxComparativo;
    @FXML private VBox boxTendencias;

    @Autowired
    private TableroBiService tableroBiService;
    @Autowired
    private com.misgastos.service.RentabilidadBiService rentabilidadBiService;
    @FXML private VBox boxRentabilidad;

    /** Evita pintar un cálculo viejo si el usuario cambió el periodo mientras tanto. */
    private int consulta;

    private record Resultado(Tablero tablero, Tendencias tendencias,
            List<com.misgastos.service.RentabilidadBiService.GrupoMarca> marcas,
            List<com.misgastos.service.RentabilidadBiService.Recuperacion> compras) {
    }

    @FXML
    public void initialize() {
        configurarExportar();
        log.debug("Inicializando tablero de inteligencia de negocios");
        configurarPeriodo();
        mostrarQuincena();
        escucharCambiosDePeriodo();
        cargar();
    }

    /** Por defecto el mes actual y la quincena en curso. */
    private void configurarPeriodo() {
        cmbTipo.setItems(FXCollections.observableArrayList(MES, QUINCENA));
        cmbTipo.setValue(MES);
        SelectorMes.configurar(cmbMes);
        cmbQuincena.setItems(FXCollections.observableArrayList(QUINCENAS));
        cmbQuincena.getSelectionModel().select(LocalDate.now().getDayOfMonth() <= 16 ? 0 : 1);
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
            int q = cmbQuincena.getSelectionModel().getSelectedIndex();
            return Periodo.quincena(mes, q <= 0 ? 1 : 2);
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
        Task<Resultado> tarea = new Task<>() {
            @Override
            protected Resultado call() {
                Tablero t = tableroBiService.tablero(periodo);
                return new Resultado(t, tableroBiService.tendencias(periodo), rentabilidadBiService.porMarca(t),
                        rentabilidadBiService.recuperacion(java.time.LocalDate.now()));
            }
        };
        tarea.setOnSucceeded(e -> {
            if (esta == consulta) {
                pintar(tarea.getValue());
            }
        });
        tarea.setOnFailed(e -> {
            if (esta != consulta) {
                return;
            }
            Throwable error = tarea.getException();
            log.warn("No se pudo calcular el tablero de negocios: {}", error == null ? "" : error.getMessage(), error);
            limpiar();
            lblActualizado.setText("");
            mostrarAviso(CodigoError.texto(error));
        });
        Thread hilo = new Thread(tarea, "tablero-bi");
        hilo.setDaemon(true);
        hilo.start();
    }

    private void pintar(Resultado r) {
        ocultarAviso();
        Tablero t = r.tablero();
        boxEjecutivo.getChildren().setAll(ejecutivo(t));
        boxMaquinas.getChildren().setAll(maquinas(t));
        boxComparativo.getChildren().setAll(comparativo(t));
        boxTendencias.getChildren().setAll(tendencias(r.tendencias()));
        boxRentabilidad.getChildren().setAll(rentabilidad(t, r.marcas(), r.compras()));
        lblActualizado.setText(t.periodo().etiqueta() + " · actualizado a las "
                + LocalTime.now().format(DateTimeFormatter.ofPattern("h:mm a", Locale.US)).toLowerCase(Locale.ROOT));
    }

    private void limpiar() {
        boxEjecutivo.getChildren().clear();
        boxMaquinas.getChildren().clear();
        boxComparativo.getChildren().clear();
        boxTendencias.getChildren().clear();
        boxRentabilidad.getChildren().clear();
    }

    // ==================== RENTABILIDAD (fase 6, DEC-058) ====================

    private List<Node> rentabilidad(Tablero t, List<com.misgastos.service.RentabilidadBiService.GrupoMarca> marcas,
            List<com.misgastos.service.RentabilidadBiService.Recuperacion> compras) {
        List<Node> nodos = new ArrayList<>();
        boolean sinMarcas = marcas.stream()
                .allMatch(g -> com.misgastos.service.RentabilidadBiService.SIN_MARCA.equals(g.marca()));
        if (marcas.isEmpty() || sinMarcas) {
            nodos.add(Graficos.tarjeta("Por marca", "Máquinas de " + t.periodo().etiqueta(),
                    Graficos.vacio("Todavía no hay marcas: escríbalas al editar cada máquina en Gestión de Máquinas")));
        } else {
            TableView<com.misgastos.service.RentabilidadBiService.GrupoMarca> tm =
                    new TableView<>(FXCollections.observableArrayList(marcas));
            tm.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
            tm.getColumns().add(col("Marca", g -> g.marca(), false));
            tm.getColumns().add(col("Máquinas", g -> String.valueOf(g.maquinas()), true));
            tm.getColumns().add(col("Con lecturas", g -> String.valueOf(g.conLecturas()), true));
            tm.getColumns().add(col("Utilidad", g -> pesos(g.utilidad()), true));
            tm.getColumns().add(col("Mediana / día", g -> g.medianaDia() == null ? "—" : pesos(g.medianaDia()), true));
            tm.getColumns().add(col("En servicio", g -> porcentaje(g.disponibilidad()), true));
            tm.getColumns().add(col("Gastos cargados", g -> pesos(g.gastoDirecto()), true));
            anchoSegunTexto(tm);
            tm.setPrefHeight(altoTabla(marcas.size()));
            tm.setMinHeight(120);
            nodos.add(Graficos.tarjeta("Por marca", "Máquinas de " + t.periodo().etiqueta()
                    + ", la marca con mejor mediana por día primero", tm,
                    nota("La mediana evita que una sola máquina muy alta o muy baja cambie el resultado de su marca.")));
        }
        if (compras.isEmpty()) {
            nodos.add(Graficos.tarjeta("Recuperación de la compra", "Desde la fecha de compra hasta hoy",
                    Graficos.vacio("Todavía no hay valores de compra: escríbalos al editar cada máquina")));
        } else {
            TableView<com.misgastos.service.RentabilidadBiService.Recuperacion> tc =
                    new TableView<>(FXCollections.observableArrayList(compras));
            tc.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
            tc.getColumns().add(col("Código", c -> c.clave(), false));
            tc.getColumns().add(col("Marca", c -> c.marca(), false));
            tc.getColumns().add(col("Desde", c -> c.desde() == null ? "—" : Periodo.fechaCorta(c.desde()), false));
            tc.getColumns().add(col("Valor de compra", c -> pesos(c.valorCompra()), true));
            tc.getColumns().add(col("Utilidad", c -> pesos(c.utilidad()), true));
            tc.getColumns().add(col("Gastos cargados", c -> pesos(c.gastoDirecto()), true));
            tc.getColumns().add(col("Recuperado", c -> String.format(Locale.forLanguageTag("es-CO"), "%.1f %%",
                    c.porcentaje()), true));
            tc.getColumns().add(col("Estado", BiTableroController::estadoCompra, false));
            anchoSegunTexto(tc);
            tc.setPrefHeight(altoTabla(compras.size()));
            tc.setMinHeight(120);
            nodos.add(Graficos.tarjeta("Recuperación de la compra",
                    "Utilidad de sus lecturas desde la compra menos los gastos cargados a ella", tc,
                    nota("No incluye los gastos generales del casino. «Faltan» es una proyección al ritmo que lleva "
                            + "desde la compra, no una promesa.")));
        }
        return nodos;
    }

    static String estadoCompra(com.misgastos.service.RentabilidadBiService.Recuperacion c) {
        if (c.fechaRecuperada() != null) {
            return "Recuperada el " + Periodo.fechaCorta(c.fechaRecuperada())
                    + (c.mesesParaRecuperar() == null ? "" : " (" + c.mesesParaRecuperar() + " meses)");
        }
        if (c.mesesRestantes() == null) {
            return c.neto().signum() <= 0 ? "Sin recuperar: lleva pérdida" : "Sin datos para proyectar";
        }
        return String.format(Locale.forLanguageTag("es-CO"), "Faltan unos %.0f meses", Math.ceil(c.mesesRestantes()));
    }

    private static String porcentaje(Double v) {
        return v == null ? "—" : String.format(Locale.forLanguageTag("es-CO"), "%.0f %%", v);
    }

    private static <T> TableColumn<T, String> col(String titulo, Function<T, String> valor, boolean derecha) {
        TableColumn<T, String> c = new TableColumn<>(titulo);
        c.setCellValueFactory(d -> new SimpleStringProperty(valor.apply(d.getValue())));
        c.setSortable(false);
        if (derecha) {
            c.setStyle("-fx-alignment: CENTER-RIGHT;");
        }
        return c;
    }

    // ==================== EJECUTIVO ====================

    private List<Node> ejecutivo(Tablero t) {
        List<FilaEquipo> conDatos = t.tragamonedas().stream().filter(f -> f.utilidadDia() != null).toList();
        int totalMaquinas = t.tragamonedas().size();
        int puestos = t.puestosRuleta().size();
        List<Indicador> indicadores = List.of(
                new Indicador("Utilidad del periodo", pesos(t.utilidadTotal()),
                        variacion(t.utilidadTotal(), t.utilidadAnterior(), t.periodo().anterior().etiqueta()),
                        tono(t.utilidadTotal(), t.utilidadAnterior())),
                new Indicador("Tragamonedas", pesos(t.utilidadTragamonedas()),
                        "Sin la ruleta · " + (totalMaquinas - t.tragamonedasSinLecturas()) + " de " + totalMaquinas
                                + " máquinas con lecturas", Tono.NEUTRO),
                new Indicador("Ruleta (total)", t.ruleta() == null ? "—" : pesos(t.utilidadRuleta()),
                        t.ruleta() == null ? "Sin puestos configurados"
                                : puestos + " puestos, cada uno como máquina", Tono.NEUTRO),
                new Indicador("Gastos del periodo", pesos(t.gastos()), "Los mismos del Informe de gestión", Tono.NEUTRO),
                new Indicador("Resultado", pesos(t.resultadoEstimado()), "Utilidad menos gastos",
                        tonoUtilidad(t.resultadoEstimado().signum())));

        List<Puesto> mejores = new ArrayList<>();
        for (int i = 0; i < Math.min(TOP, conDatos.size()); i++) {
            mejores.add(puestoDia(conDatos.get(i)));
        }
        List<FilaEquipo> bajas = new ArrayList<>();
        for (int i = conDatos.size() - 1; i >= Math.max(0, conDatos.size() - TOP); i--) {
            bajas.add(conDatos.get(i));
        }
        return List.of(
                Graficos.filaIndicadores(indicadores),
                Graficos.columnas(2,
                        Graficos.tarjeta("Más utilidad por día", "Máquinas, mismo periodo (con los puestos de la ruleta)",
                                Graficos.ranking(mejores, Graficos.VERDE)),
                        Graficos.tarjeta("Menos utilidad por día", "De la más baja hacia arriba",
                                listaBajas(bajas))),
                Graficos.conclusion(t.conclusion()));
    }

    /** Las más bajas, sin barras ni trofeo: código, nombre y utilidad por día (en rojo si es negativa). */
    private static Node listaBajas(List<FilaEquipo> filas) {
        if (filas.isEmpty()) {
            return Graficos.vacio("Sin datos en este periodo");
        }
        GridPane g = new GridPane();
        g.setHgap(12);
        g.setVgap(7);
        for (int i = 0; i < filas.size(); i++) {
            FilaEquipo f = filas.get(i);
            Label pos = new Label(String.valueOf(i + 1));
            pos.setStyle("-fx-text-fill: #94A3B8; -fx-font-size: 11px;");
            Label nombre = new Label(f.clave() + (f.nombre().isEmpty() ? "" : " · " + f.nombre()));
            nombre.setStyle("-fx-font-size: 12.5px;");
            GridPane.setHgrow(nombre, Priority.ALWAYS);
            nombre.setMaxWidth(Double.MAX_VALUE);
            Label valor = new Label(pesos(f.utilidadDia()) + " / día");
            valor.setStyle("-fx-font-size: 12px; -fx-text-fill: "
                    + (f.utilidadDia().signum() < 0 ? "#B91C1C" : "#475569") + ";");
            g.addRow(i, pos, nombre, valor);
        }
        return g;
    }

    private static Puesto puestoDia(FilaEquipo f) {
        return new Puesto(f.clave(), f.utilidadDia().doubleValue(), pesos(f.utilidadDia()) + " / día");
    }

    // ==================== MÁQUINAS ====================

    private List<Node> maquinas(Tablero t) {
        TableView<FilaEquipo> tabla = new TableView<>(FXCollections.observableArrayList(t.tragamonedas()));
        tabla.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        tabla.getColumns().add(columna("#", f -> {
            int i = t.tragamonedas().indexOf(f);
            return f.utilidadDia() == null ? "" : String.valueOf(i + 1);
        }, false));
        tabla.getColumns().add(columna("Código", FilaEquipo::clave, false));
        tabla.getColumns().add(columna("Nombre", FilaEquipo::nombre, false));
        tabla.getColumns().add(columna("Juego", FilaEquipo::juego, false));
        tabla.getColumns().add(columna("Den.", f -> f.denominacion() == null ? "" : pesos(f.denominacion()), true));
        tabla.getColumns().add(columna("Días leídos", f -> String.valueOf(f.diasLeidos()), true));
        tabla.getColumns().add(columna("Utilidad", f -> f.conLecturas() ? pesos(f.utilidad()) : "Sin lecturas", true));
        tabla.getColumns().add(columna("Utilidad / día", f -> f.utilidadDia() == null ? "—" : pesos(f.utilidadDia()), true));
        tabla.getColumns().add(columna("vs mediana", f -> frenteAMediana(f.utilidadDia(), t.medianaDia()), true));
        tabla.getColumns().add(columna("Días activa", f -> String.valueOf(f.diasActivo()), true));
        tabla.getColumns().add(columna("En servicio", f -> porcentaje(f.disponibilidad()), true));
        tabla.getColumns().add(columna("Gasto cargado", f -> pesos(f.gastoDirecto()), true));
        tabla.getColumns().add(columna("Gasto *", f -> pesos(f.gastoEstimado()), true));
        tabla.getColumns().add(columna("Resultado *", f -> pesos(f.resultadoEstimado()), true));
        anchoSegunTexto(tabla);
        tabla.setPrefHeight(altoTabla(t.tragamonedas().size()));
        tabla.setMinHeight(200);

        Label nota = nota(NOTA_ESTIMADO + " La mediana de utilidad por día es "
                + (t.medianaDia() == null ? "—" : pesos(t.medianaDia())) + ".");

        List<Node> nodos = new ArrayList<>();
        nodos.add(Graficos.tarjeta("Máquinas en " + t.periodo().etiqueta(),
                "Ordenadas por utilidad por día de operación (días entre lecturas); los puestos de la ruleta van "
                        + "como máquinas", tabla, nota));
        nodos.add(fichaRuleta(t));
        return nodos;
    }

    private Node fichaRuleta(Tablero t) {
        FilaEquipo r = t.ruleta();
        if (r == null) {
            return Graficos.tarjeta("Ruleta (total)", "Resumen de sus puestos",
                    Graficos.vacio("No hay puestos de ruleta configurados entre las máquinas"));
        }
        TableView<PuestoRuleta> tabla = new TableView<>(FXCollections.observableArrayList(t.puestosRuleta()));
        tabla.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        tabla.getColumns().add(columnaPuesto("Puesto", p -> String.valueOf(p.codigo()), false));
        tabla.getColumns().add(columnaPuesto("Nombre", PuestoRuleta::nombre, false));
        tabla.getColumns().add(columnaPuesto("Días leídos", p -> String.valueOf(p.diasLeidos()), true));
        tabla.getColumns().add(columnaPuesto("Utilidad", p -> p.conLecturas() ? pesos(p.utilidad()) : "Sin lecturas", true));
        anchoSegunTexto(tabla);
        tabla.setPrefHeight(altoTabla(t.puestosRuleta().size()));
        tabla.setMinHeight(120);

        Label resumen = nota("Total de la ruleta: " + pesos(r.utilidad())
                + (r.utilidadDia() == null ? "" : " · " + pesos(r.utilidadDia()) + " por día")
                + " · gasto * " + pesos(r.gastoEstimado()) + " · resultado * " + pesos(r.resultadoEstimado())
                + " · periodo anterior " + pesos(r.utilidadAnterior()));
        return Graficos.tarjeta(r.nombre(),
                "Solo resumen: cada puesto ya va como máquina en la tabla de arriba y en los totales", resumen, tabla);
    }

    // ==================== COMPARATIVO ====================

    private List<Node> comparativo(Tablero t) {
        String anterior = t.periodo().anterior().etiqueta();
        TableView<FilaEquipo> tabla = new TableView<>(FXCollections.observableArrayList(t.tragamonedas()));
        tabla.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        tabla.getColumns().add(columna("Código", FilaEquipo::clave, false));
        tabla.getColumns().add(columna("Nombre", FilaEquipo::nombre, false));
        tabla.getColumns().add(columna("Utilidad / día · " + anterior,
                f -> f.utilidadDiaAnterior() == null ? "—" : pesos(f.utilidadDiaAnterior()), true));
        tabla.getColumns().add(columna("Utilidad / día · " + t.periodo().etiqueta(),
                f -> f.utilidadDia() == null ? "—" : pesos(f.utilidadDia()), true));
        tabla.getColumns().add(columna("Cambio", f -> cambio(f.utilidadDia(), f.utilidadDiaAnterior()), true));
        anchoSegunTexto(tabla);
        tabla.setPrefHeight(altoTabla(t.tragamonedas().size()));
        tabla.setMinHeight(200);

        List<Puesto> todas = t.tragamonedas().stream().filter(f -> f.utilidadDia() != null)
                .map(BiTableroController::puestoDia).toList();
        return List.of(
                Graficos.tarjeta("Todas las máquinas, utilidad por día",
                        t.periodo().etiqueta() + " · la barra más larga es la mejor; las negativas no tienen barra",
                        Graficos.ranking(todas, Graficos.INDIGO)),
                Graficos.tarjeta("Frente al periodo anterior", "Utilidad por día de cada máquina en los dos periodos",
                        tabla));
    }

    // ==================== TENDENCIAS ====================

    private List<Node> tendencias(Tendencias td) {
        Node casino = td.casino().size() < 2
                ? Graficos.vacio("Hacen falta al menos dos quincenas con lecturas")
                : Graficos.tendencia(td.casino());

        ComboBox<SerieEquipo> cmbEquipo = new ComboBox<>(FXCollections.observableArrayList(td.equipos()));
        cmbEquipo.setPrefWidth(280);
        cmbEquipo.setConverter(new StringConverter<>() {
            @Override
            public String toString(SerieEquipo s) {
                return s == null ? "" : s.nombre();
            }

            @Override
            public SerieEquipo fromString(String texto) {
                return null;
            }
        });
        VBox serie = new VBox(8);
        cmbEquipo.valueProperty().addListener((o, a, s) -> serie.getChildren().setAll(serieDe(s)));
        if (!td.equipos().isEmpty()) {
            cmbEquipo.getSelectionModel().select(0);
        }
        return List.of(
                Graficos.tarjeta("Utilidad del casino por quincena",
                        "Últimas " + TableroBiService.QUINCENAS_TENDENCIA + " quincenas, tragamonedas y ruleta", casino),
                Graficos.tarjeta("Tendencia de una máquina", "Se muestra con al menos "
                        + TableroBiService.MINIMO_TENDENCIA + " quincenas con lecturas (unos 3 meses)", cmbEquipo, serie));
    }

    private Node serieDe(SerieEquipo s) {
        if (s == null) {
            return Graficos.vacio("Elija una máquina");
        }
        if (!s.suficiente()) {
            return Graficos.vacio("Pocos datos para tendencia: " + s.quincenasConDatos() + " de "
                    + TableroBiService.MINIMO_TENDENCIA + " quincenas con lecturas");
        }
        return Graficos.tendencia(s.puntos());
    }

    // ==================== AYUDAS ====================

    /**
     * Cada columna mide al menos lo que su título y su texto más largo, para que nada se corte; el espacio que
     * sobra se reparte. Si no cabe, la tabla muestra su barra horizontal.
     */
    static <T> void anchoSegunTexto(TableView<T> tabla) {
        javafx.scene.text.Text medida = new javafx.scene.text.Text();
        medida.setFont(javafx.scene.text.Font.font("Segoe UI", javafx.scene.text.FontWeight.BOLD, 13));
        for (TableColumn<T, ?> c : tabla.getColumns()) {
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
        // Con «ajustar al ancho» JavaFX no muestra la barra horizontal: si las columnas no caben, la última
        // quedaba fuera de la vista. Se ajusta al ancho solo cuando caben; si no, aparece la barra.
        tabla.widthProperty().addListener((o, antes, ahora) -> elegirAjuste(tabla));
        elegirAjuste(tabla);
    }

    /** true si las columnas, cada una en su ancho mínimo, caben en la tabla sin barra horizontal. */
    static <T> boolean columnasCaben(TableView<T> tabla) {
        double total = 0;
        for (TableColumn<T, ?> c : tabla.getColumns()) {
            total += c.getMinWidth();
        }
        // Bordes de la tabla y lugar por si aparece la barra vertical
        return total <= tabla.getWidth() - tabla.snappedLeftInset() - tabla.snappedRightInset() - 18;
    }

    private static <T> void elegirAjuste(TableView<T> tabla) {
        if (tabla.getWidth() <= 0) {
            return;
        }
        javafx.util.Callback<TableView.ResizeFeatures, Boolean> ajuste = columnasCaben(tabla)
                ? TableView.CONSTRAINED_RESIZE_POLICY : TableView.UNCONSTRAINED_RESIZE_POLICY;
        if (tabla.getColumnResizePolicy() != ajuste) {
            tabla.setColumnResizePolicy(ajuste);
        }
    }

    private static TableColumn<FilaEquipo, String> columna(String titulo, Function<FilaEquipo, String> valor,
            boolean derecha) {
        TableColumn<FilaEquipo, String> c = new TableColumn<>(titulo);
        c.setCellValueFactory(d -> new SimpleStringProperty(valor.apply(d.getValue())));
        c.setSortable(false);

        if (derecha) {
            c.setStyle("-fx-alignment: CENTER-RIGHT;");
        }
        return c;
    }

    private static TableColumn<PuestoRuleta, String> columnaPuesto(String titulo,
            Function<PuestoRuleta, String> valor, boolean derecha) {
        TableColumn<PuestoRuleta, String> c = new TableColumn<>(titulo);
        c.setCellValueFactory(d -> new SimpleStringProperty(valor.apply(d.getValue())));
        c.setSortable(false);
        if (derecha) {
            c.setStyle("-fx-alignment: CENTER-RIGHT;");
        }
        return c;
    }

    /** Alto para ver todas las filas sin barra (hasta 30), con el alto de fila del estilo de la app. */
    private static double altoTabla(int filas) {
        return Math.min(Math.max(filas, 1), 30) * 34 + 48;
    }

    private static Label nota(String texto) {
        Label l = new Label(texto);
        l.setWrapText(true);
        l.setStyle("-fx-text-fill: #64748B; -fx-font-size: 11.5px;");
        return l;
    }

    private static String pesos(BigDecimal valor) {
        return valor == null ? "—" : EstadisticasService.pesos(valor.longValue());
    }

    private static String variacion(BigDecimal actual, BigDecimal anterior, String etiquetaAnterior) {
        if (anterior == null || anterior.signum() == 0) {
            return "Sin datos de " + etiquetaAnterior;
        }
        double cambio = actual.subtract(anterior).doubleValue() / anterior.abs().doubleValue() * 100;
        return String.format(Locale.forLanguageTag("es-CO"), "%s%.1f %% vs %s", cambio >= 0 ? "+" : "−",
                Math.abs(cambio), etiquetaAnterior);
    }

    private static Tono tono(BigDecimal actual, BigDecimal anterior) {
        if (anterior == null || anterior.signum() == 0) {
            return Tono.NEUTRO;
        }
        return tonoUtilidad(actual.compareTo(anterior));
    }

    /**
     * En Graficos el tono SUBE se pinta en rojo y BAJA en verde porque se pensó para costos de nómina.
     * Aquí más utilidad es bueno: positivo va en verde (BAJA) y negativo en rojo (SUBE).
     */
    private static Tono tonoUtilidad(int signo) {
        return signo > 0 ? Tono.BAJA : signo < 0 ? Tono.SUBE : Tono.NEUTRO;
    }

    private static String cambio(BigDecimal actual, BigDecimal anterior) {
        if (actual == null || anterior == null || anterior.signum() == 0) {
            return "—";
        }
        double c = actual.subtract(anterior).doubleValue() / anterior.abs().doubleValue() * 100;
        return String.format(Locale.forLanguageTag("es-CO"), "%s%.1f %%", c >= 0 ? "+" : "−", Math.abs(c));
    }

    private static String frenteAMediana(BigDecimal valor, BigDecimal mediana) {
        if (valor == null || mediana == null || mediana.signum() == 0) {
            return "—";
        }
        return cambio(valor, mediana);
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
