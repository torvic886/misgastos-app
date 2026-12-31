package com.misgastos.controller;

import com.misgastos.diagnostico.CodigoError;
import com.misgastos.licencia.LicenciaService;
import com.misgastos.model.NotaCalendario;
import com.misgastos.model.Tarea;
import com.misgastos.service.CalendarioService;
import com.misgastos.service.CalendarioService.Evento;
import com.misgastos.service.CalendarioService.Pendientes;
import com.misgastos.service.CalendarioService.Tipo;
import com.misgastos.service.CategoriaService;
import com.misgastos.service.SesionActual;
import com.misgastos.service.TareaFijaService;
import com.misgastos.service.TareaService;
import com.misgastos.util.Iconos;
import com.misgastos.util.Toast;
import com.misgastos.service.TareaService.Situacion;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Supplier;
import java.util.prefs.Preferences;
import javafx.application.Platform;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.geometry.Side;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Dialog;
import javafx.scene.control.MenuItem;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.Tooltip;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.RowConstraints;
import javafx.scene.layout.VBox;
import javafx.stage.Window;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Scope;
import org.springframework.stereotype.Component;

/**
 * Pantalla «Calendario» (DEC-069, TAR-019 a TAR-025): vistas de mes y de semana con tareas, tareas fijas (y sus
 * periodos futuros), notas del día (DEC-072) y festivos; al lado, el día elegido con «Ya lo hice» y «Agregar»,
 * y los pendientes (DEC-078). «Lista» y «Se repiten» son la antigua pantalla Tareas (DEC-085); clic derecho en días, tareas y notas (DEC-071).
 */
@Component
@Scope("prototype")
public class CalendarioController {

    private static final Logger log = LoggerFactory.getLogger(CalendarioController.class);
    private static final Locale CO = Locale.forLanguageTag("es-CO");
    private static final DateTimeFormatter DDMM = DateTimeFormatter.ofPattern("dd/MM");
    /** Altura mínima de una semana; si no caben todas, aparece la barra para bajar. */
    private static final int ALTO_MIN_SEMANA = 62;
    /** Clave en el registro del equipo para las casillas de qué mostrar (TAR-024). */
    static final String CLAVE_MOSTRAR = "calendario.mostrar";

    /** Clave en el registro del equipo: si el panel del día está a la vista (TAR-034). */
    static final String CLAVE_PANEL = "calendario.panel";

    /** Las cuatro vistas de la pantalla (DEC-085, TAR-035). */
    enum Vista {
        MES, SEMANA, LISTA, REPITEN
    }

    /** Grupos de las casillas. */
    enum Grupo {
        TAREAS, FIJAS, NOTAS, FESTIVOS
    }

    @FXML private Label lblPeriodo;
    @FXML private Button btnMes;
    @FXML private Button btnSemana;
    @FXML private CheckBox chkTareas;
    @FXML private CheckBox chkFijas;
    @FXML private CheckBox chkNotas;
    @FXML private CheckBox chkFestivos;
    @FXML private GridPane encabezadoDias;
    @FXML private GridPane cuadricula;
    @FXML private Label lblDia;
    @FXML private VBox listaDia;
    @FXML private VBox listaPendientes;
    @FXML private VBox panelDia;
    @FXML private VBox tiraPanel;
    @FXML private Button btnOcultarPanel;
    @FXML private Button btnMostrarPanel;
    @FXML private Button btnLista;
    @FXML private Button btnRepiten;
    @FXML private HBox barraPeriodo;
    @FXML private HBox barraCasillas;
    @FXML private HBox zonaCalendario;
    /** La vista de tareas incluida con fx:include (fx:id «tareas»): «Lista» y «Se repiten». */
    @FXML private Parent tareas;
    @FXML private TareasController tareasController;

    @Autowired
    private CalendarioService calendarioService;
    @Autowired
    private TareaService tareaService;
    @Autowired
    private TareaFijaService fijaService;
    @Autowired
    private CategoriaService categoriaService;
    @Autowired
    private SesionActual sesion;

    private LocalDate referencia = LocalDate.now();
    private LocalDate elegido = LocalDate.now();
    private Vista vista = Vista.MES;
    /** Entre Mes y Semana, la última usada. */
    private boolean vistaSemana;
    private Map<LocalDate, List<Evento>> porDia = new TreeMap<>();
    private Pendientes pendientes = new Pendientes(List.of(), List.of(), List.of());
    private Runnable alCambiar = () -> { };

    @FXML
    public void initialize() {
        configurarCasillas();
        configurarEncabezado();
        configurarTareas();
        verPanel(leerPanelVisible());
        verVista(Vista.MES);
    }

    /** El Dashboard lo usa para actualizar el número del menú después de un cambio. */
    public void setAlCambiar(Runnable alCambiar) {
        this.alCambiar = alCambiar == null ? () -> { } : alCambiar;
    }

    /** El Dashboard la abre así desde los avisos de tareas. */
    void verLista() {
        verVista(Vista.LISTA);
    }

    private void configurarTareas() {
        tareasController.setAlCambiar(() -> alCambiar.run());
        tareasController.setAlAgregar(repite -> agregar(LocalDate.now(), repite));
    }

    // ==================== CASILLAS (TAR-024) ====================

    private void configurarCasillas() {
        Set<Grupo> visibles = leerVisibles();
        chkTareas.setSelected(visibles.contains(Grupo.TAREAS));
        chkFijas.setSelected(visibles.contains(Grupo.FIJAS));
        chkNotas.setSelected(visibles.contains(Grupo.NOTAS));
        chkFestivos.setSelected(visibles.contains(Grupo.FESTIVOS));
        for (CheckBox c : List.of(chkTareas, chkFijas, chkNotas, chkFestivos)) {
            c.selectedProperty().addListener((o, a, b) -> {
                guardarVisibles();
                dibujar();
            });
        }
    }

    private Set<Grupo> leerVisibles() {
        Set<Grupo> s = EnumSet.noneOf(Grupo.class);
        try {
            String texto = Preferences.userNodeForPackage(CalendarioController.class).get(CLAVE_MOSTRAR, null);
            if (texto == null) {
                return EnumSet.allOf(Grupo.class);
            }
            for (String x : texto.split(",")) {
                String nombre = "PAGOS".equals(x.trim()) ? "NOTAS" : x.trim();
                try {
                    s.add(Grupo.valueOf(nombre));
                } catch (IllegalArgumentException viejo) {
                    // un nombre de una versión anterior: se ignora
                }
            }
        } catch (Exception e) {
            return EnumSet.allOf(Grupo.class);
        }
        return s;
    }

    private void guardarVisibles() {
        List<String> l = new ArrayList<>();
        for (Grupo g : Grupo.values()) {
            if (mostrar(g)) {
                l.add(g.name());
            }
        }
        try {
            Preferences.userNodeForPackage(CalendarioController.class).put(CLAVE_MOSTRAR, String.join(",", l));
        } catch (Exception e) {
            log.debug("No se pudo recordar qué mostrar en el calendario", e);
        }
    }

    private boolean mostrar(Grupo g) {
        return switch (g) {
            case TAREAS -> chkTareas.isSelected();
            case FIJAS -> chkFijas.isSelected();
            case NOTAS -> chkNotas.isSelected();
            case FESTIVOS -> chkFestivos.isSelected();
        };
    }

    static Grupo grupo(Tipo t) {
        return switch (t) {
            case TAREA -> Grupo.TAREAS;
            case FIJA, FIJA_FUTURA -> Grupo.FIJAS;
            case NOTA, LICENCIA -> Grupo.NOTAS;
            case FESTIVO, FESTIVO_CALCULADO -> Grupo.FESTIVOS;
        };
    }

    // ==================== OCULTAR Y MOSTRAR EL PANEL (TAR-034) ====================

    @FXML
    private void handleOcultarPanel() {
        verPanel(false);
        guardarPanelVisible(false);
        btnMostrarPanel.requestFocus();
    }

    @FXML
    private void handleMostrarPanel() {
        verPanel(true);
        guardarPanelVisible(true);
        btnOcultarPanel.requestFocus();
    }

    /** Oculto, el calendario toma su ancho y queda solo el botón para volver a mostrarlo. */
    private void verPanel(boolean visible) {
        panelDia.setVisible(visible);
        panelDia.setManaged(visible);
        tiraPanel.setVisible(!visible);
        tiraPanel.setManaged(!visible);
    }

    private static boolean leerPanelVisible() {
        try {
            return Preferences.userNodeForPackage(CalendarioController.class).getBoolean(CLAVE_PANEL, true);
        } catch (Exception e) {
            return true;
        }
    }

    private static void guardarPanelVisible(boolean visible) {
        try {
            Preferences.userNodeForPackage(CalendarioController.class).putBoolean(CLAVE_PANEL, visible);
        } catch (Exception e) {
            log.debug("No se pudo recordar si el panel del calendario está a la vista", e);
        }
    }

    // ==================== NOTAS DEL DÍA (DEC-072, TAR-030 a TAR-032) ====================

    /** Ventana para cambiar una nota: texto, si se repite y color. Las nuevas se agregan con {@link DialogoAgregar}. */
    private void editarNota(NotaCalendario existente) {
        LocalDate base = existente.getFecha();
        TextField texto = new TextField(existente.getTexto());
        texto.setPromptText("Viene el técnico, Nómina, Cumpleaños de Ana…");
        texto.setPrefColumnCount(28);
        ComboBox<NotaCalendario.Repeticion> repeticion = new ComboBox<>();
        repeticion.getItems().setAll(NotaCalendario.Repeticion.values());
        repeticion.setConverter(DialogoTareaFija.convertidor(x -> switch (x) {
            case UNA -> "Solo el " + base.getDayOfMonth() + " de " + base.getMonth().getDisplayName(TextStyle.FULL, CO)
                    + " de " + base.getYear();
            case MES -> "Cada mes, el día " + base.getDayOfMonth();
            case ANIO -> "Cada año, el " + base.getDayOfMonth() + " de "
                    + base.getMonth().getDisplayName(TextStyle.FULL, CO);
        }));
        repeticion.setValue(existente.getRepeticion());
        repeticion.setMaxWidth(Double.MAX_VALUE);
        ToggleGroup grupoColor = new ToggleGroup();
        HBox colores = new HBox(6);
        for (NotaCalendario.Color c : NotaCalendario.Color.values()) {
            ToggleButton b = new ToggleButton();
            b.setUserData(c);
            b.setToggleGroup(grupoColor);
            b.getStyleClass().addAll("cal-color", "cal-nota-" + c.name().toLowerCase(Locale.ROOT));
            b.setPrefSize(28, 28);
            b.setTooltip(new Tooltip(mayuscula(c.name().toLowerCase(CO))));
            b.setSelected(c == existente.getColor());
            colores.getChildren().add(b);
        }
        Label error = new Label();
        error.setStyle("-fx-text-fill: #B91C1C; -fx-font-size: 12px;");
        GridPane g = new GridPane();
        g.setHgap(10);
        g.setVgap(8);
        g.addRow(0, new Label("Nota"), texto);
        g.addRow(1, new Label("Se ve"), repeticion);
        g.addRow(2, new Label("Color"), colores);
        Dialog<ButtonType> dlg = new Dialog<>();
        dlg.setTitle("Editar nota");
        dlg.setHeaderText("Nota del " + base.getDayOfMonth() + " de "
                + base.getMonth().getDisplayName(TextStyle.FULL, CO));
        ButtonType guardar = new ButtonType("Guardar", ButtonBar.ButtonData.OK_DONE);
        dlg.getDialogPane().getButtonTypes().addAll(guardar, ButtonType.CANCEL);
        dlg.getDialogPane().setContent(new VBox(10, g, error));
        dlg.getDialogPane().getStylesheets().addAll(estilos());
        dueno(dlg);
        dlg.getDialogPane().lookupButton(guardar).addEventFilter(ActionEvent.ACTION, e -> {
            NotaCalendario.Color color = grupoColor.getSelectedToggle() == null ? NotaCalendario.Color.NARANJA
                    : (NotaCalendario.Color) grupoColor.getSelectedToggle().getUserData();
            try {
                calendarioService.editarNota(existente.getId(), texto.getText(), repeticion.getValue(), color);
            } catch (IllegalArgumentException | IllegalStateException ex) {
                error.setText(ex.getMessage());
                e.consume();
            } catch (Exception ex) {
                log.error("No se pudo guardar la nota", ex);
                error.setText(CodigoError.texto(ex));
                e.consume();
            }
        });
        texto.textProperty().addListener((o, a, b) -> error.setText(""));
        Platform.runLater(texto::requestFocus);
        if (dlg.showAndWait().filter(b -> b == guardar).isPresent()) {
            cargar();
        }
    }

    private void borrarNota(NotaCalendario n) {
        Alert a = new Alert(Alert.AlertType.CONFIRMATION, "", ButtonType.CANCEL, ButtonType.OK);
        a.setTitle("Borrar nota");
        a.setHeaderText("¿Borrar la nota «" + n.getTexto() + "»?");
        a.setContentText(n.getRepeticion() == NotaCalendario.Repeticion.MES ? "Deja de verse en todos los meses."
                : n.getRepeticion() == NotaCalendario.Repeticion.ANIO ? "Deja de verse en todos los años."
                        : "Se borra de este día.");
        dueno(a);
        if (a.showAndWait().orElse(ButtonType.CANCEL) == ButtonType.OK) {
            hacer(() -> {
                calendarioService.borrarNota(n.getId());
                return null;
            }, "No se pudo borrar la nota");
        }
    }

    /** Menú de una nota: editar y borrar si se puede (TAR-031). */
    private ContextMenu menuNota(NotaCalendario n) {
        ContextMenu m = new ContextMenu();
        if (calendarioService.puedeEditar(n)) {
            MenuItem editar = new MenuItem("Editar nota…");
            editar.setOnAction(x -> editarNota(n));
            MenuItem borrar = new MenuItem("Borrar nota");
            borrar.getStyleClass().add("menu-peligro");
            borrar.setOnAction(x -> borrarNota(n));
            m.getItems().addAll(editar, borrar);
        } else {
            MenuItem nada = new MenuItem("Solo quien escribió la nota o un administrador puede cambiarla");
            nada.setDisable(true);
            m.getItems().add(nada);
        }
        return m;
    }

    // ==================== CLIC DERECHO ====================

    private ContextMenu menuDia(LocalDate d) {
        MenuItem agregar = new MenuItem("Agregar este día…");
        agregar.setOnAction(x -> agregar(d, DialogoAgregar.Repite.NO));
        return new ContextMenu(agregar);
    }

    /** Menú de una tarea: «Ya lo hice», editar y borrar, según los permisos de Tareas (TAR-005). */
    private ContextMenu menuTarea(Tarea t) {
        ContextMenu m = new ContextMenu();
        if (t.esPendiente() && tareaService.puedeCerrar(t)) {
            MenuItem hecho = new MenuItem("Ya lo hice");
            hecho.setOnAction(x -> yaLoHice(t));
            m.getItems().add(hecho);
        }
        if (t.esPendiente() && tareaService.puedeEditar(t)) {
            MenuItem editar = new MenuItem("Editar tarea");
            editar.setOnAction(x -> editar(t));
            MenuItem borrar = new MenuItem("Borrar tarea");
            borrar.getStyleClass().add("menu-peligro");
            borrar.setOnAction(x -> borrar(t));
            m.getItems().addAll(editar, borrar);
        }
        if (m.getItems().isEmpty()) {
            MenuItem nada = new MenuItem(t.esPendiente() ? "Solo quien la creó, el responsable o un administrador "
                    + "puede cambiarla" : "La tarea ya está hecha");
            nada.setDisable(true);
            m.getItems().add(nada);
        }
        return m;
    }

    private void mostrarMenu(ContextMenu m, MouseEvent e) {
        if (ventana() != null) {
            m.show(ventana(), e.getScreenX(), e.getScreenY());
        }
    }

    // ==================== NAVEGACIÓN ====================

    private void configurarEncabezado() {
        for (int i = 0; i < 7; i++) {
            ColumnConstraints c = new ColumnConstraints();
            c.setPercentWidth(100.0 / 7);
            encabezadoDias.getColumnConstraints().add(c);
            Label l = new Label(DayOfWeek.of(i + 1).getDisplayName(TextStyle.SHORT, CO));
            l.getStyleClass().add("cal-dia-semana");
            if (i == 6) {
                l.getStyleClass().add("cal-domingo");
            }
            l.setMaxWidth(Double.MAX_VALUE);
            l.setAlignment(Pos.CENTER);
            encabezadoDias.add(l, i, 0);
        }
    }

    @FXML
    private void handleAnterior() {
        referencia = vistaSemana ? referencia.minusWeeks(1) : referencia.minusMonths(1);
        cargar();
    }

    @FXML
    private void handleSiguiente() {
        referencia = vistaSemana ? referencia.plusWeeks(1) : referencia.plusMonths(1);
        cargar();
    }

    @FXML
    private void handleHoy() {
        referencia = LocalDate.now();
        elegido = referencia;
        cargar();
    }

    @FXML
    private void handleMes() {
        referencia = elegido;
        verVista(Vista.MES);
    }

    @FXML
    private void handleSemana() {
        referencia = elegido;
        verVista(Vista.SEMANA);
    }

    @FXML
    private void handleLista() {
        verVista(Vista.LISTA);
    }

    @FXML
    private void handleRepiten() {
        verVista(Vista.REPITEN);
    }

    /** Muestra una vista con sus datos al día. En las listas no aplican el periodo ni las casillas. */
    private void verVista(Vista nueva) {
        vista = nueva;
        boolean calendario = nueva == Vista.MES || nueva == Vista.SEMANA;
        if (calendario) {
            vistaSemana = nueva == Vista.SEMANA;
        }
        for (Button b : List.of(btnMes, btnSemana, btnLista, btnRepiten)) {
            b.getStyleClass().remove("seg-activo");
        }
        (switch (nueva) {
            case MES -> btnMes;
            case SEMANA -> btnSemana;
            case LISTA -> btnLista;
            case REPITEN -> btnRepiten;
        }).getStyleClass().add("seg-activo");
        for (Node n : List.of(barraPeriodo, barraCasillas, zonaCalendario)) {
            n.setVisible(calendario);
            n.setManaged(calendario);
        }
        tareas.setVisible(!calendario);
        tareas.setManaged(!calendario);
        refrescar();
    }

    private void refrescar() {
        switch (vista) {
            case MES, SEMANA -> cargar();
            case LISTA -> tareasController.mostrarLista();
            case REPITEN -> tareasController.mostrarRepiten();
        }
    }

    /** Primer y último día que se dibujan: semanas completas de lunes a domingo. */
    LocalDate[] rango() {
        if (vistaSemana) {
            LocalDate lunes = referencia.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
            return new LocalDate[] { lunes, lunes.plusDays(6) };
        }
        LocalDate primero = referencia.withDayOfMonth(1);
        LocalDate lunes = primero.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        LocalDate ultimo = referencia.with(TemporalAdjusters.lastDayOfMonth());
        LocalDate domingo = ultimo.with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY));
        return new LocalDate[] { lunes, domingo };
    }

    // ==================== DATOS ====================

    private void cargar() {
        LocalDate[] r = rango();
        porDia = new TreeMap<>();
        try {
            fijaService.crearPeriodosPendientes(LocalDate.now());
            boolean general = esAdministradorGeneral();
            LocalDate licencia = general ? venceLicencia() : null;
            for (Evento e : calendarioService.eventos(r[0], r[1], LocalDate.now(), general, licencia)) {
                porDia.computeIfAbsent(e.fecha(), k -> new ArrayList<>()).add(e);
            }
            pendientes = calendarioService.pendientes(LocalDateTime.now());
        } catch (Exception e) {
            log.error("No se pudo leer el calendario", e);
            aviso(Alert.AlertType.ERROR, "No se pudo leer el calendario", CodigoError.texto(e));
        }
        if (elegido.isBefore(r[0]) || elegido.isAfter(r[1])) {
            elegido = vistaSemana ? r[0] : referencia.withDayOfMonth(1);
            if (!LocalDate.now().isBefore(r[0]) && !LocalDate.now().isAfter(r[1])) {
                elegido = LocalDate.now();
            }
        }
        dibujar();
    }

    private boolean esAdministradorGeneral() {
        Long yo = sesion.getUsuarioId();
        return tareaService.responsablesPosibles().stream()
                .anyMatch(u -> Objects.equals(u.getId(), yo) && "ADMIN_GENERAL".equals(u.getRol()));
    }

    /** TAR-025: la fecha de renovación de la licencia, si se puede leer. */
    private static LocalDate venceLicencia() {
        try {
            return new LicenciaService().evaluar().vence();
        } catch (Exception e) {
            log.debug("No se pudo leer la renovación de la licencia", e);
            return null;
        }
    }

    private List<Evento> visiblesDe(LocalDate d) {
        return porDia.getOrDefault(d, List.of()).stream().filter(e -> mostrar(grupo(e.tipo()))).toList();
    }

    // ==================== DIBUJO ====================

    private void dibujar() {
        LocalDate[] r = rango();
        lblPeriodo.setText(vistaSemana ? "Semana del " + r[0].format(DDMM) + " al " + r[1].format(DDMM)
                : mayuscula(referencia.getMonth().getDisplayName(TextStyle.FULL, CO)) + " " + referencia.getYear());
        cuadricula.getChildren().clear();
        cuadricula.getColumnConstraints().clear();
        cuadricula.getRowConstraints().clear();
        for (int i = 0; i < 7; i++) {
            ColumnConstraints c = new ColumnConstraints();
            c.setPercentWidth(100.0 / 7);
            cuadricula.getColumnConstraints().add(c);
        }
        int semanas = (int) ((r[1].toEpochDay() - r[0].toEpochDay() + 1) / 7);
        for (int i = 0; i < semanas; i++) {
            RowConstraints f = new RowConstraints();
            f.setVgrow(Priority.ALWAYS);
            f.setMinHeight(vistaSemana ? 240 : ALTO_MIN_SEMANA);
            f.setPercentHeight(100.0 / semanas);
            cuadricula.getRowConstraints().add(f);
        }
        int i = 0;
        for (LocalDate d = r[0]; !d.isAfter(r[1]); d = d.plusDays(1), i++) {
            cuadricula.add(celda(d), i % 7, i / 7);
        }
        mostrarDia();
    }

    private Region celda(LocalDate d) {
        Label numero = new Label(d.getDayOfMonth() == 1 && !vistaSemana
                ? d.getDayOfMonth() + " " + d.getMonth().getDisplayName(TextStyle.SHORT, CO)
                : vistaSemana ? d.getDayOfWeek().getDisplayName(TextStyle.SHORT, CO) + " " + d.format(DDMM)
                        : String.valueOf(d.getDayOfMonth()));
        numero.getStyleClass().add("cal-numero");
        CeldaDia v = new CeldaDia(numero, visiblesDe(d).stream()
                .sorted(Comparator.comparing(e -> !porHacer(e))).map(this::etiqueta).toList(), botonAgregar(d));
        v.getStyleClass().add("cal-celda");
        if (esDescanso(d)) {
            v.getStyleClass().add("cal-descanso");
        }
        if (!vistaSemana && d.getMonthValue() != referencia.getMonthValue()) {
            v.getStyleClass().add("cal-fuera");
        }
        if (d.equals(LocalDate.now())) {
            v.getStyleClass().add("cal-hoy");
        }
        if (d.equals(elegido)) {
            v.getStyleClass().add("cal-elegido");
        }
        v.setOnMouseClicked(e -> {
            if (e.getButton() == MouseButton.PRIMARY) {
                if (!d.equals(elegido)) {
                    elegido = d;
                    dibujar();
                }
                if (e.getClickCount() == 2) {
                    agregar(d, DialogoAgregar.Repite.NO);
                }
            } else if (e.getButton() == MouseButton.SECONDARY) {
                elegido = d;
                dibujar();
                mostrarMenu(menuDia(d), e);
            }
        });
        return v;
    }

    /** Domingo, o festivo si la casilla Festivos está marcada. Solo cambia el aspecto del día (DEC-103). */
    private boolean esDescanso(LocalDate d) {
        return d.getDayOfWeek() == DayOfWeek.SUNDAY
                || visiblesDe(d).stream().anyMatch(e -> grupo(e.tipo()) == Grupo.FESTIVOS);
    }

    /** El «+» del día: hace lo mismo que el doble clic. Con el teclado se usa «+ Agregar» del panel. */
    private Button botonAgregar(LocalDate d) {
        Button b = new Button("+");
        b.getStyleClass().add("cal-agregar-dia");
        b.setFocusTraversable(false);
        b.setTooltip(new Tooltip("Agregar este día"));
        b.setAccessibleText("Agregar el " + fechaLarga(d));
        b.setOnMouseClicked(MouseEvent::consume);
        b.setOnAction(x -> {
            elegido = d;
            dibujar();
            agregar(d, DialogoAgregar.Repite.NO);
        });
        return b;
    }

    /** Las tareas sin hacer van primero en el día, para que no queden detrás de «+N más». */
    private static boolean porHacer(Evento e) {
        return e.tarea() != null && e.tarea().esPendiente();
    }

    private Label etiqueta(Evento e) {
        Label l = new Label(e.texto());
        l.getStyleClass().addAll("cal-ev", claseEvento(e), claseEvento(e) + "-borde");
        l.setMaxWidth(Double.MAX_VALUE);
        l.setMinSize(0, 0);
        l.setWrapText(true);
        l.setTooltip(new Tooltip(e.texto()));
        if (e.tarea() != null) {
            l.setOnMouseClicked(x -> {
                if (x.getButton() == MouseButton.SECONDARY) {
                    x.consume();
                    elegido = e.fecha();
                    dibujar();
                    mostrarMenu(menuTarea(e.tarea()), x);
                } else if (x.getClickCount() == 2) {
                    x.consume();
                    editar(e.tarea());
                }
            });
        } else if (e.nota() != null) {
            l.setOnMouseClicked(x -> {
                if (x.getButton() == MouseButton.SECONDARY) {
                    x.consume();
                    elegido = e.fecha();
                    dibujar();
                    mostrarMenu(menuNota(e.nota()), x);
                } else if (x.getClickCount() == 2) {
                    x.consume();
                    if (calendarioService.puedeEditar(e.nota())) {
                        editarNota(e.nota());
                    }
                }
            });
        }
        return l;
    }

    /** Color de cada evento; una tarea vencida o hecha toma ese estado sobre su tipo. */
    static String claseEvento(Evento e) {
        if (e.tarea() != null) {
            Situacion s = TareaService.situacion(e.tarea(), LocalDateTime.now());
            if (s == Situacion.VENCIDA) {
                return "cal-vencida";
            }
            if (s == Situacion.HECHA) {
                return "cal-hecha";
            }
        }
        return switch (e.tipo()) {
            case TAREA -> "cal-tarea";
            case FIJA -> "cal-fija";
            case FIJA_FUTURA -> "cal-futura";
            case NOTA -> "cal-nota-" + e.nota().getColor().name().toLowerCase(Locale.ROOT);
            case FESTIVO, FESTIVO_CALCULADO -> "cal-festivo";
            case LICENCIA -> "cal-licencia";
        };
    }

    // ==================== DETALLE DEL DÍA ====================

    private void mostrarDia() {
        lblDia.setText(fechaLarga(elegido) + (elegido.equals(LocalDate.now()) ? " · hoy" : ""));
        listaDia.getChildren().clear();
        List<Evento> eventos = visiblesDe(elegido);
        if (eventos.isEmpty()) {
            Label vacio = new Label("Nada para este día.");
            vacio.getStyleClass().add("cal-vacio");
            listaDia.getChildren().add(vacio);
        }
        for (Evento e : eventos) {
            listaDia.getChildren().add(filaDetalle(e));
        }
        mostrarPendientes();
    }

    // ==================== PENDIENTES (DEC-078, TAR-033) ====================

    private void mostrarPendientes() {
        listaPendientes.getChildren().clear();
        List<Evento> vencidas = visibles(pendientes.vencidas());
        List<Evento> hoy = visibles(pendientes.hoy());
        List<Evento> proximas = visibles(pendientes.proximas());
        grupoPendientes("Vencidas", vencidas, "cal-grupo-vencidas");
        // Con hoy elegido, lo de hoy ya está arriba con su detalle
        if (!elegido.equals(LocalDate.now())) {
            grupoPendientes("Hoy", hoy, "cal-grupo-hoy");
        }
        grupoPendientes("Próximas", proximas, "cal-grupo-proximas");

        int total = pendientes.vencidas().size() + pendientes.hoy().size() + pendientes.proximas().size();
        int ocultas = total - vencidas.size() - hoy.size() - proximas.size();
        if (total == 0) {
            textoPendientes("No tienes nada pendiente en los próximos " + CalendarioService.DIAS_PROXIMOS + " días.");
        } else if (ocultas > 0) {
            textoPendientes("Hay " + ocultas + (ocultas == 1 ? " pendiente oculto" : " pendientes ocultos")
                    + " por las casillas de arriba.");
        }
    }

    private List<Evento> visibles(List<Evento> eventos) {
        return eventos.stream().filter(e -> mostrar(grupo(e.tipo()))).toList();
    }

    private void textoPendientes(String texto) {
        Label l = new Label(texto);
        l.setWrapText(true);
        l.getStyleClass().add("cal-vacio");
        listaPendientes.getChildren().add(l);
    }

    private void grupoPendientes(String nombre, List<Evento> eventos, String estilo) {
        if (eventos.isEmpty()) {
            return;
        }
        Label titulo = new Label(nombre + " (" + eventos.size() + ")");
        titulo.getStyleClass().addAll("cal-grupo", estilo);
        listaPendientes.getChildren().add(titulo);
        for (Evento e : eventos) {
            listaPendientes.getChildren().add(filaPendiente(e));
        }
    }

    /** El texto va completo, en las líneas que necesite. Un clic lleva al día; clic derecho, las acciones. */
    private Node filaPendiente(Evento e) {
        Label titulo = new Label(e.texto());
        titulo.setWrapText(true);
        titulo.setMinHeight(Region.USE_PREF_SIZE);
        titulo.getStyleClass().add("cal-pendiente-titulo");
        Label sub = new Label(cuando(e, LocalDate.now()));
        sub.setWrapText(true);
        sub.setMinHeight(Region.USE_PREF_SIZE);
        sub.getStyleClass().add("cal-detalle-sub");
        VBox caja = new VBox(1, conPuntos(titulo, e), sub);
        caja.getStyleClass().addAll("cal-pendiente", claseEvento(e) + "-borde");
        caja.setOnMouseClicked(x -> {
            if (x.getButton() == MouseButton.SECONDARY && e.tarea() != null) {
                mostrarMenu(menuTarea(e.tarea()), x);
            } else if (x.getButton() == MouseButton.SECONDARY && e.nota() != null) {
                mostrarMenu(menuNota(e.nota()), x);
            } else if (x.getButton() == MouseButton.PRIMARY) {
                elegido = e.fecha();
                referencia = e.fecha();
                cargar();
            }
        });
        return caja;
    }

    /** El título con los tres puntos, que abren el menú del clic derecho; sin menú propio, solo el título. */
    private Node conPuntos(Label titulo, Evento e) {
        if (e.tarea() == null && e.nota() == null) {
            return titulo;
        }
        Button puntos = Iconos.botonSoloIcono("puntos", "Más acciones");
        puntos.getStyleClass().addAll("boton-puntos", "cal-puntos");
        puntos.setMinWidth(Region.USE_PREF_SIZE);
        puntos.setOnMouseClicked(MouseEvent::consume);
        puntos.setOnAction(x -> (e.tarea() != null ? menuTarea(e.tarea()) : menuNota(e.nota()))
                .show(puntos, Side.BOTTOM, 0, 0));
        titulo.setMinWidth(0);
        titulo.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(titulo, Priority.ALWAYS);
        return new HBox(4, titulo, puntos);
    }

    static String cuando(Evento e, LocalDate hoy) {
        long dias = e.fecha().toEpochDay() - hoy.toEpochDay();
        String cerca = dias == 0 ? "Hoy" : dias == 1 ? "Mañana" : dias == -1 ? "Ayer"
                : dias < 0 ? fechaLarga(e.fecha()) + " · hace " + -dias + " días"
                        : fechaLarga(e.fecha()) + " · en " + dias + " días";
        Tarea t = e.tarea();
        return cerca + (t == null || t.getHoraLimite() == null ? "" : " · " + t.getHoraLimite())
                + (t == null || t.getResponsable() == null ? "" : " · " + t.getResponsable().getUsername());
    }

    private static String fechaLarga(LocalDate d) {
        return mayuscula(d.getDayOfWeek().getDisplayName(TextStyle.FULL, CO)) + " " + d.getDayOfMonth() + " de "
                + d.getMonth().getDisplayName(TextStyle.FULL, CO);
    }

    // ==================== FILAS DEL DÍA ====================

    private Node filaDetalle(Evento e) {
        VBox caja = new VBox(4);
        caja.getStyleClass().addAll("cal-detalle", claseEvento(e) + "-borde");
        Label titulo = new Label(e.texto());
        titulo.setWrapText(true);
        titulo.getStyleClass().add("cal-detalle-titulo");
        caja.getChildren().add(conPuntos(titulo, e));
        Label sub = new Label(subtitulo(e));
        sub.setWrapText(true);
        sub.getStyleClass().add("cal-detalle-sub");
        caja.getChildren().add(sub);
        Tarea t = e.tarea();
        if (t != null && t.esPendiente() && tareaService.puedeCerrar(t)) {
            Button hecho = new Button("Ya lo hice");
            hecho.getStyleClass().addAll("toolbar-button", "toolbar-neutral", "cal-boton-chico");
            hecho.setOnAction(x -> yaLoHice(t));
            HBox fila = new HBox(hecho);
            fila.setAlignment(Pos.CENTER_RIGHT);
            caja.getChildren().add(fila);
        }
        if (t != null) {
            caja.setOnMouseClicked(x -> {
                if (x.getButton() == MouseButton.SECONDARY) {
                    mostrarMenu(menuTarea(t), x);
                } else if (x.getClickCount() == 2) {
                    editar(t);
                }
            });
        } else if (e.nota() != null) {
            NotaCalendario n = e.nota();
            caja.setOnMouseClicked(x -> {
                if (x.getButton() == MouseButton.SECONDARY) {
                    mostrarMenu(menuNota(n), x);
                } else if (x.getClickCount() == 2 && calendarioService.puedeEditar(n)) {
                    editarNota(n);
                }
            });
        }
        return caja;
    }

    private String subtitulo(Evento e) {
        Tarea t = e.tarea();
        return switch (e.tipo()) {
            case TAREA, FIJA -> {
                Situacion s = TareaService.situacion(t, LocalDateTime.now());
                String quien = t.getResponsable() == null ? "" : " · " + t.getResponsable().getUsername();
                String hora = t.getHoraLimite() == null ? "" : " · " + t.getHoraLimite();
                yield TareasController.textoSituacion(s) + quien + hora
                        + (e.tipo() == Tipo.FIJA ? " · tarea fija" : "");
            }
            case FIJA_FUTURA -> "Tarea fija · se crea cuando llegue su periodo";
            case NOTA -> switch (e.nota().getRepeticion()) {
                case UNA -> "Nota";
                case MES -> "Nota de cada mes";
                case ANIO -> "Nota de cada año";
            } + (e.nota().getCreadaPor() == null ? "" : " · " + e.nota().getCreadaPor().getUsername());
            case FESTIVO -> "Festivo";
            case FESTIVO_CALCULADO -> "Festivo de Colombia. No está en la lista de festivos de Turnos, así que "
                    + "todavía no cuenta para la nómina";
            case LICENCIA -> "Solo la ve el Administrador general";
        };
    }

    // ==================== ACCIONES (TAR-023) ====================

    private void yaLoHice(Tarea t) {
        DialogoHecho.preguntar(ventana(), estilos(), t, fijaService, categoriaService)
                .ifPresent(r -> hacer(() -> fijaService.hacer(t.getId(), r.gasto()), r.gasto() == null
                        ? "No se pudo marcar como hecha" : "No se pudo registrar el gasto"));
    }

    private void editar(Tarea t) {
        if (!t.esPendiente() || !tareaService.puedeEditar(t)) {
            return;
        }
        DialogoTarea.pedir(ventana(), estilos(), tareaService.responsablesPosibles(), sesion.getUsuarioId(), t)
                .ifPresent(d -> hacer(() -> tareaService.editar(t.getId(), d), "No se pudo guardar la tarea"));
    }

    private void borrar(Tarea t) {
        Alert a = new Alert(Alert.AlertType.CONFIRMATION, "", ButtonType.CANCEL, ButtonType.OK);
        a.setTitle("Borrar tarea");
        a.setHeaderText("¿Borrar la tarea «" + t.getTitulo() + "»?");
        a.setContentText("No se puede deshacer. Si ya se hizo, mejor use «Ya lo hice».");
        dueno(a);
        if (a.showAndWait().orElse(ButtonType.CANCEL) == ButtonType.OK) {
            hacer(() -> {
                tareaService.borrar(t.getId());
                return null;
            }, "No se pudo borrar la tarea");
        }
    }

    private void dueno(Dialog<?> d) {
        if (ventana() != null) {
            d.initOwner(ventana());
        }
    }

    // ==================== AGREGAR (DEC-085, TAR-036) ====================

    @FXML
    private void handleAgregar() {
        agregar(elegido, DialogoAgregar.Repite.NO);
    }

    /** Ventana única para una tarea, una que se repite o una nota; guarda con los servicios de siempre. */
    private void agregar(LocalDate dia, DialogoAgregar.Repite repite) {
        DialogoAgregar d = new DialogoAgregar(tareaService.responsablesPosibles(), sesion.getUsuarioId(),
                categoriaService.listarCategorias(), categoriaService::listarSubcategoriasPorCategoria, dia, repite);
        if (d.mostrar(ventana(), estilos(), this::guardar)) {
            refrescar();
            alCambiar.run();
        }
    }

    private void guardar(DialogoAgregar.Pedido p) {
        if (p.tarea() != null) {
            tareaService.crear(p.tarea());
            Toast.exito("Tarea agregada", p.tarea().titulo());
        } else if (p.fija() != null) {
            fijaService.crear(p.fija());
            Toast.exito("Tarea agregada", p.fija().nombre() + " · " + TareaFijaService.cuando(
                    p.fija().frecuencia(), p.fija().dia(), p.fija().mes()).toLowerCase(CO));
        } else {
            calendarioService.crearNota(p.nota().texto(), p.nota().fecha(), p.nota().repeticion(), p.nota().color());
            Toast.exito("Nota agregada", p.nota().texto());
        }
    }

    private void hacer(Supplier<?> accion, String titulo) {
        try {
            accion.get();
        } catch (IllegalArgumentException | IllegalStateException e) {
            aviso(Alert.AlertType.WARNING, titulo, e.getMessage());
        } catch (Exception e) {
            log.error(titulo, e);
            aviso(Alert.AlertType.ERROR, titulo, CodigoError.texto(e));
        }
        cargar();
        alCambiar.run();
    }

    private void aviso(Alert.AlertType tipo, String titulo, String texto) {
        Alert a = new Alert(tipo);
        a.setTitle(titulo);
        a.setHeaderText(titulo);
        a.setContentText(texto);
        if (ventana() != null) {
            a.initOwner(ventana());
        }
        a.showAndWait();
    }

    private static String mayuscula(String s) {
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    private Window ventana() {
        return cuadricula.getScene() == null ? null : cuadricula.getScene().getWindow();
    }

    private List<String> estilos() {
        return cuadricula.getScene() == null ? List.of() : cuadricula.getScene().getStylesheets();
    }
}
