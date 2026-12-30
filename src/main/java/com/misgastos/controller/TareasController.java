package com.misgastos.controller;

import com.misgastos.util.AvisoError;
import com.misgastos.diagnostico.CodigoError;
import com.misgastos.model.Tarea;
import com.misgastos.model.Tarea.Prioridad;
import com.misgastos.model.TareaFija;
import com.misgastos.model.TareaFija.Frecuencia;
import com.misgastos.service.ArchivoTareas;
import com.misgastos.service.CategoriaService;
import com.misgastos.service.SesionActual;
import com.misgastos.service.TareaFijaService;
import com.misgastos.service.TareaFijaService.Fila;
import com.misgastos.service.TareaFijaService.Punto;
import com.misgastos.service.TareaService;
import com.misgastos.service.TareaService.Situacion;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Supplier;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Circle;
import javafx.scene.shape.SVGPath;
import javafx.stage.FileChooser;
import javafx.stage.Window;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Scope;
import org.springframework.stereotype.Component;

/**
 * Vistas «Lista» y «Se repiten» del Calendario (DEC-085; antes, la pantalla «Tareas» de DEC-067). Lista: todas las
 * tareas, de todos, con filtros. Los botones se habilitan según
 * quién puede editar o cerrar la tarea elegida (TAR-005). «Se repiten» (DEC-068): las tareas fijas, con
 * «Ya lo hice» que puede registrar el gasto, y exportar o importar a un archivo .tareas.
 */
@Component
@Scope("prototype")
public class TareasController {

    private static final Logger log = LoggerFactory.getLogger(TareasController.class);
    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final String TODOS = "Todos";
    private static final List<String> ESTADOS = List.of("Pendientes", "Hechas", "Todas");

    @FXML private VBox vistaLista;
    @FXML private VBox vistaRepiten;
    @FXML private TextField txtBuscar;
    @FXML private Label lblResumen;
    @FXML private Button btnEditar;
    @FXML private Button btnHecha;
    @FXML private Button btnReabrir;
    @FXML private Button btnBorrar;
    @FXML private Button btnMias;
    @FXML private Button btnTodas;
    @FXML private ComboBox<String> cmbEstado;
    @FXML private ComboBox<String> cmbResponsable;
    @FXML private TableView<Tarea> tabla;
    @FXML private TableColumn<Tarea, String> colSituacion;
    @FXML private TableColumn<Tarea, String> colTitulo;
    @FXML private TableColumn<Tarea, String> colResponsable;
    @FXML private TableColumn<Tarea, String> colVence;
    @FXML private TableColumn<Tarea, String> colAviso;
    @FXML private TableColumn<Tarea, String> colPrioridad;
    @FXML private TableColumn<Tarea, String> colCreada;
    @FXML private Button btnYaLoHice;
    @FXML private Button btnEditarFija;
    @FXML private Button btnPausar;
    @FXML private Button btnBorrarFija;
    @FXML private TextField txtBuscarFija;
    @FXML private ComboBox<String> cmbFrecuencia;
    @FXML private TableView<Fila> tablaFijas;
    @FXML private TableColumn<Fila, String> colFijaEstado;
    @FXML private TableColumn<Fila, String> colFijaNombre;
    @FXML private TableColumn<Fila, String> colFijaCuando;
    @FXML private TableColumn<Fila, String> colFijaResponsable;
    @FXML private TableColumn<Fila, String> colFijaGasto;
    @FXML private TableColumn<Fila, String> colFijaHistorial;

    @Autowired
    private TareaService tareaService;
    @Autowired
    private SesionActual sesion;
    @Autowired
    private TareaFijaService fijaService;
    @Autowired
    private CategoriaService categoriaService;

    private List<Tarea> todas = new ArrayList<>();
    private List<Fila> filasFijas = new ArrayList<>();
    private boolean soloMias = true;
    private Runnable alCambiar = () -> { };
    private Consumer<DialogoAgregar.Repite> alAgregar = r -> { };

    @FXML
    public void initialize() {
        configurarColumnas();
        configurarFiltros();
        configurarSeleccion();
        configurarFijas();
    }

    /** Vista «Lista»: todas las tareas. */
    void mostrarLista() {
        ver(true);
    }

    /** Vista «Se repiten»: las tareas fijas. */
    void mostrarRepiten() {
        ver(false);
    }

    private void ver(boolean lista) {
        vistaLista.setVisible(lista);
        vistaLista.setManaged(lista);
        vistaRepiten.setVisible(!lista);
        vistaRepiten.setManaged(!lista);
        cargar();
    }

    /** La ventana para agregar es la del Calendario (DEC-085); recibe cómo viene «¿Se repite?». */
    void setAlAgregar(Consumer<DialogoAgregar.Repite> alAgregar) {
        this.alAgregar = alAgregar;
    }

    /** El Calendario lo usa para actualizar el número del menú después de un cambio. */
    public void setAlCambiar(Runnable alCambiar) {
        this.alCambiar = alCambiar == null ? () -> { } : alCambiar;
    }

    // ==================== TABLA ====================

    private void configurarColumnas() {
        colSituacion.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getId().toString()));
        colSituacion.setCellFactory(c -> new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean vacio) {
                super.updateItem(item, vacio);
                Tarea t = vacio || getTableRow() == null ? null : getTableRow().getItem();
                if (t == null) {
                    setGraphic(null);
                    setText(null);
                    return;
                }
                Situacion s = TareaService.situacion(t, LocalDateTime.now());
                Label chip = new Label(textoSituacion(s));
                chip.getStyleClass().addAll("tarea-chip", claseSituacion(s));
                setGraphic(chip);
                setText(null);
            }
        });
        colTitulo.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getTitulo()));
        colTitulo.setCellFactory(c -> new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean vacio) {
                super.updateItem(item, vacio);
                Tarea t = vacio || getTableRow() == null ? null : getTableRow().getItem();
                getStyleClass().remove("tarea-titulo-hecha");
                setText(t == null ? null : item);
                setGraphic(t == null || t.getTareaFijaId() == null ? null : iconoRepetida());
                setTooltip(t == null || t.getDetalle() == null ? null : new Tooltip(t.getDetalle()));
                if (t != null && !t.esPendiente()) {
                    getStyleClass().add("tarea-titulo-hecha");
                }
            }
        });
        colResponsable.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getResponsable().getUsername()));
        colVence.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getFechaLimite().format(FECHA)
                + (c.getValue().getHoraLimite() == null ? "" : " " + c.getValue().getHoraLimite())));
        colAviso.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().esPendiente()
                ? TareaService.fechaAviso(c.getValue().getFechaLimite(), c.getValue().getAvisoDias()).format(FECHA)
                : "—"));
        colPrioridad.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getPrioridad().toString()));
        colPrioridad.setCellFactory(c -> new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean vacio) {
                super.updateItem(item, vacio);
                getStyleClass().removeAll("tarea-alta", "tarea-media");
                setText(vacio ? null : item);
                if (!vacio && Prioridad.ALTA.toString().equals(item)) {
                    getStyleClass().add("tarea-alta");
                } else if (!vacio && Prioridad.MEDIA.toString().equals(item)) {
                    getStyleClass().add("tarea-media");
                }
            }
        });
        colCreada.setCellValueFactory(c -> {
            Tarea t = c.getValue();
            return new SimpleStringProperty(t.getCreadaPor().getUsername() + (t.esPendiente() || t.getHechaPor() == null
                    ? "" : " · hecha por " + t.getHechaPor().getUsername()));
        });
        tabla.setRowFactory(tv -> {
            TableRow<Tarea> fila = new TableRow<>();
            fila.setOnMouseClicked(e -> {
                if (e.getClickCount() == 2 && !fila.isEmpty()) {
                    handleEditar();
                }
            });
            return fila;
        });
    }

    /** Ícono de las tareas que vienen de una tarea fija. */
    private static Node iconoRepetida() {
        SVGPath p = new SVGPath();
        p.setContent("M7 7h10v3l4-4-4-4v3H5v6h2V7zm10 10H7v-3l-4 4 4 4v-3h12v-6h-2v4z");
        p.getStyleClass().add("tarea-icono-fija");
        p.setScaleX(0.6);
        p.setScaleY(0.6);
        Group g = new Group(p);
        Tooltip.install(g, new Tooltip("Viene de una tarea fija"));
        return g;
    }

        static String textoSituacion(Situacion s) {
        return switch (s) {
            case VENCIDA -> "Vencida";
            case HOY -> "Vence hoy";
            case PRONTO -> "Vence pronto";
            case MAS_ADELANTE -> "Pendiente";
            case HECHA -> "Hecha";
        };
    }

    static String claseSituacion(Situacion s) {
        return switch (s) {
            case VENCIDA -> "tarea-vencida";
            case HOY -> "tarea-hoy";
            case PRONTO -> "tarea-pronto";
            case MAS_ADELANTE -> "tarea-adelante";
            case HECHA -> "tarea-hecha";
        };
    }

    // ==================== FILTROS ====================

    private void configurarFiltros() {
        cmbEstado.setItems(FXCollections.observableArrayList(ESTADOS));
        cmbEstado.setValue(ESTADOS.get(0));
        cmbEstado.valueProperty().addListener((o, a, b) -> filtrar());
        cmbResponsable.valueProperty().addListener((o, a, b) -> filtrar());
        txtBuscar.textProperty().addListener((o, a, b) -> filtrar());
        marcarMias(true);
    }

    @FXML
    private void handleMias() {
        marcarMias(true);
        filtrar();
    }

    @FXML
    private void handleTodas() {
        marcarMias(false);
        filtrar();
    }

    private void marcarMias(boolean mias) {
        soloMias = mias;
        btnMias.getStyleClass().remove("seg-activo");
        btnTodas.getStyleClass().remove("seg-activo");
        (mias ? btnMias : btnTodas).getStyleClass().add("seg-activo");
        cmbResponsable.setDisable(mias);
    }

    private void cargar() {
        try {
            fijaService.crearPeriodosPendientes(LocalDate.now());
            todas = tareaService.todas();
            List<String> nombres = new ArrayList<>();
            nombres.add(TODOS);
            tareaService.responsablesPosibles().forEach(u -> nombres.add(u.getUsername()));
            String antes = cmbResponsable.getValue();
            cmbResponsable.setItems(FXCollections.observableArrayList(nombres));
            cmbResponsable.setValue(antes != null && nombres.contains(antes) ? antes : TODOS);
        } catch (Exception e) {
            log.error("No se pudieron leer las tareas", e);
            todas = new ArrayList<>();
            aviso(Alert.AlertType.ERROR, "No se pudieron leer las tareas", CodigoError.texto(e));
        }
        filtrar();
        cargarFijas();
    }

    private void filtrar() {
        Tarea elegida = tabla.getSelectionModel().getSelectedItem();
        String estado = cmbEstado.getValue();
        String quien = cmbResponsable.getValue();
        String buscar = txtBuscar.getText() == null ? "" : txtBuscar.getText().trim().toLowerCase();
        Long yo = sesion.getUsuarioId();
        List<Tarea> visibles = todas.stream()
                .filter(t -> buscar.isEmpty() || t.getTitulo().toLowerCase().contains(buscar))
                .filter(t -> !soloMias || Objects.equals(t.getResponsable().getId(), yo)
                        || Objects.equals(t.getCreadaPor().getId(), yo))
                .filter(t -> soloMias || quien == null || TODOS.equals(quien)
                        || quien.equals(t.getResponsable().getUsername()))
                .filter(t -> "Todas".equals(estado) || ("Hechas".equals(estado) != t.esPendiente()))
                .toList();
        tabla.setItems(FXCollections.observableArrayList(visibles));
        if (elegida != null) {
            visibles.stream().filter(t -> t.getId().equals(elegida.getId())).findFirst()
                    .ifPresent(t -> tabla.getSelectionModel().select(t));
        }
        resumir();
        actualizarBotones();
    }

    private void resumir() {
        LocalDateTime ahora = LocalDateTime.now();
        long pendientes = todas.stream().filter(Tarea::esPendiente).count();
        long vencidas = todas.stream().filter(t -> TareaService.vencida(t, ahora)).count();
        lblResumen.setText(pendientes + (pendientes == 1 ? " pendiente" : " pendientes")
                + (vencidas > 0 ? " · " + vencidas + (vencidas == 1 ? " vencida" : " vencidas") : ""));
    }

    // ==================== ACCIONES ====================

    private void configurarSeleccion() {
        tabla.getSelectionModel().selectedItemProperty().addListener((o, a, b) -> actualizarBotones());
    }

    private void actualizarBotones() {
        Tarea t = tabla.getSelectionModel().getSelectedItem();
        boolean editar = t != null && t.esPendiente() && tareaService.puedeEditar(t);
        btnEditar.setDisable(!editar);
        btnBorrar.setDisable(!editar);
        btnHecha.setDisable(t == null || !t.esPendiente() || !tareaService.puedeCerrar(t));
        btnReabrir.setDisable(t == null || t.esPendiente() || !tareaService.puedeCerrar(t));
    }

    @FXML
    private void handleNueva() {
        alAgregar.accept(DialogoAgregar.Repite.NO);
    }

    @FXML
    private void handleEditar() {
        Tarea t = tabla.getSelectionModel().getSelectedItem();
        if (t == null) {
            return;
        }
        if (!t.esPendiente() || !tareaService.puedeEditar(t)) {
            aviso(Alert.AlertType.INFORMATION, "No se puede editar",
                    !t.esPendiente() ? "La tarea ya está hecha: reábrala si hace falta cambiarla."
                            : "Solo quien creó la tarea o un administrador puede editarla.");
            return;
        }
        DialogoTarea.pedir(ventana(), estilos(), tareaService.responsablesPosibles(), sesion.getUsuarioId(), t)
                .ifPresent(d -> hacer(() -> tareaService.editar(t.getId(), d), "No se pudo guardar la tarea"));
    }

    @FXML
    private void handleHecha() {
        Tarea t = tabla.getSelectionModel().getSelectedItem();
        if (t != null) {
            yaLoHice(t);
        }
    }

    /** Si viene de una tarea fija que es un pago, pregunta si registrar el gasto (TAR-015). */
    private void yaLoHice(Tarea t) {
        DialogoHecho.preguntar(ventana(), estilos(), t, fijaService, categoriaService)
                .ifPresent(r -> hacer(() -> fijaService.hacer(t.getId(), r.gasto()), r.gasto() == null
                        ? "No se pudo marcar como hecha" : "No se pudo registrar el gasto"));
    }

    @FXML
    private void handleReabrir() {
        Tarea t = tabla.getSelectionModel().getSelectedItem();
        if (t != null) {
            hacer(() -> tareaService.reabrir(t.getId()), "No se pudo reabrir");
        }
    }

    @FXML
    private void handleBorrar() {
        Tarea t = tabla.getSelectionModel().getSelectedItem();
        if (t == null) {
            return;
        }
        Alert confirmar = new Alert(Alert.AlertType.CONFIRMATION, "", ButtonType.CANCEL, ButtonType.OK);
        confirmar.setTitle("Borrar tarea");
        confirmar.setHeaderText("¿Borrar la tarea «" + t.getTitulo() + "»?");
        confirmar.setContentText("No se puede deshacer. Si ya se hizo, mejor márquela como hecha.");
        confirmar.initOwner(ventana());
        if (confirmar.showAndWait().orElse(ButtonType.CANCEL) == ButtonType.OK) {
            hacer(() -> {
                tareaService.borrar(t.getId());
                return null;
            }, "No se pudo borrar la tarea");
        }
    }

    // ==================== FIJAS (DEC-068) ====================

    private static final String TODAS_FRECUENCIAS = "Todas";

    private void configurarFijas() {
        List<String> frecuencias = new ArrayList<>();
        frecuencias.add(TODAS_FRECUENCIAS);
        for (Frecuencia x : Frecuencia.values()) {
            frecuencias.add(x.toString());
        }
        cmbFrecuencia.setItems(FXCollections.observableArrayList(frecuencias));
        cmbFrecuencia.setValue(TODAS_FRECUENCIAS);
        cmbFrecuencia.valueProperty().addListener((o, a, b) -> filtrarFijas());
        txtBuscarFija.textProperty().addListener((o, a, b) -> filtrarFijas());
        colFijaEstado.setCellValueFactory(c -> new SimpleStringProperty(""));
        colFijaEstado.setCellFactory(c -> new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean vacio) {
                super.updateItem(item, vacio);
                Fila fila = vacio || getTableRow() == null ? null : getTableRow().getItem();
                setText(null);
                if (fila == null) {
                    setGraphic(null);
                    return;
                }
                Label chip;
                if (!Boolean.TRUE.equals(fila.fija().getActiva())) {
                    chip = new Label("Pausada");
                    chip.getStyleClass().addAll("tarea-chip", "tarea-hecha");
                } else if (fila.actual() == null) {
                    chip = new Label("Desde el próximo");
                    chip.getStyleClass().addAll("tarea-chip", "tarea-adelante");
                } else if (!fila.actual().esPendiente()) {
                    chip = new Label("Hecha " + (fila.actual().getHechaEn() == null ? ""
                            : fila.actual().getHechaEn().format(DateTimeFormatter.ofPattern("dd/MM"))));
                    chip.getStyleClass().addAll("tarea-chip", "tarea-fija-hecha");
                } else {
                    Situacion s = TareaService.situacion(fila.actual(), LocalDateTime.now());
                    chip = new Label(textoSituacion(s));
                    chip.getStyleClass().addAll("tarea-chip", claseSituacion(s));
                }
                setGraphic(chip);
            }
        });
        colFijaNombre.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().fija().getNombre()));
        colFijaCuando.setCellValueFactory(c -> {
            TareaFija f = c.getValue().fija();
            String vence = c.getValue().actual() == null ? "" : " · vence " + c.getValue().actual().getFechaLimite()
                    .format(DateTimeFormatter.ofPattern("dd/MM"));
            return new SimpleStringProperty(TareaFijaService.cuando(f.getFrecuencia(), f.getDia(), f.getMes()) + vence);
        });
        colFijaResponsable.setCellValueFactory(c -> new SimpleStringProperty(
                c.getValue().fija().getResponsable().getUsername()));
        colFijaGasto.setCellValueFactory(c -> {
            TareaFija f = c.getValue().fija();
            return new SimpleStringProperty(f.esPago() ? f.getCategoria().getNombre() + " › "
                    + f.getSubcategoria().getNombre() : "—");
        });
        colFijaHistorial.setCellValueFactory(c -> new SimpleStringProperty(""));
        colFijaHistorial.setCellFactory(c -> new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean vacio) {
                super.updateItem(item, vacio);
                Fila fila = vacio || getTableRow() == null ? null : getTableRow().getItem();
                setText(null);
                if (fila == null) {
                    setGraphic(null);
                    setTooltip(null);
                    return;
                }
                HBox puntos = new HBox(4);
                puntos.setAlignment(Pos.CENTER_LEFT);
                for (Punto p : fila.historial()) {
                    Circle ci = new Circle(5);
                    ci.getStyleClass().add(p == Punto.A_TIEMPO ? "punto-a-tiempo" : p == Punto.TARDE ? "punto-tarde"
                            : "punto-pendiente");
                    puntos.getChildren().add(ci);
                }
                setGraphic(puntos);
                setTooltip(new Tooltip("Últimos periodos, del más viejo al más nuevo: verde a tiempo, rojo tarde o sin "
                        + "hacer, gris aún a tiempo"));
            }
        });
        tablaFijas.setRowFactory(tv -> {
            TableRow<Fila> fila = new TableRow<>();
            fila.setOnMouseClicked(e -> {
                if (e.getClickCount() == 2 && !fila.isEmpty()) {
                    handleEditarFija();
                }
            });
            return fila;
        });
        tablaFijas.getSelectionModel().selectedItemProperty().addListener((o, a, b) -> botonesFijas());
    }

    private void cargarFijas() {
        try {
            filasFijas = fijaService.filas(LocalDate.now(), 6);
        } catch (Exception e) {
            log.error("No se pudieron leer las tareas fijas", e);
            AvisoError.operacion("No se pudieron leer las tareas fijas", e);
            filasFijas = new ArrayList<>();
        }
        filtrarFijas();
    }

    private void filtrarFijas() {
        Fila elegida = tablaFijas.getSelectionModel().getSelectedItem();
        String buscar = txtBuscarFija.getText() == null ? "" : txtBuscarFija.getText().trim().toLowerCase();
        String frecuencia = cmbFrecuencia.getValue();
        List<Fila> visibles = filasFijas.stream()
                .filter(f -> buscar.isEmpty() || f.fija().getNombre().toLowerCase().contains(buscar))
                .filter(f -> frecuencia == null || TODAS_FRECUENCIAS.equals(frecuencia)
                        || frecuencia.equals(f.fija().getFrecuencia().toString()))
                .toList();
        tablaFijas.setItems(FXCollections.observableArrayList(visibles));
        if (elegida != null) {
            visibles.stream().filter(f -> f.fija().getId().equals(elegida.fija().getId())).findFirst()
                    .ifPresent(f -> tablaFijas.getSelectionModel().select(f));
        }
        botonesFijas();
    }

    private void botonesFijas() {
        Fila f = tablaFijas.getSelectionModel().getSelectedItem();
        boolean editar = f != null && fijaService.puedeEditar(f.fija());
        btnEditarFija.setDisable(!editar);
        btnBorrarFija.setDisable(!editar);
        btnPausar.setDisable(!editar);
        btnPausar.setText(f != null && !Boolean.TRUE.equals(f.fija().getActiva()) ? "Reactivar" : "Pausar");
        btnYaLoHice.setDisable(f == null || f.actual() == null || !f.actual().esPendiente()
                || !tareaService.puedeCerrar(f.actual()));
    }

    @FXML
    private void handleNuevaFija() {
        alAgregar.accept(DialogoAgregar.Repite.MES);
    }

    @FXML
    private void handleEditarFija() {
        Fila f = tablaFijas.getSelectionModel().getSelectedItem();
        if (f == null) {
            return;
        }
        if (!fijaService.puedeEditar(f.fija())) {
            aviso(Alert.AlertType.INFORMATION, "No se puede editar",
                    "Solo quien creó la tarea fija o un administrador puede editarla.");
            return;
        }
        DialogoTareaFija.pedir(ventana(), estilos(), tareaService.responsablesPosibles(), sesion.getUsuarioId(),
                categoriaService.listarCategorias(), categoriaService::listarSubcategoriasPorCategoria, f.fija())
                .ifPresent(d -> hacer(() -> fijaService.editar(f.fija().getId(), d), "No se pudo guardar la tarea fija"));
    }

    @FXML
    private void handleYaLoHice() {
        Fila f = tablaFijas.getSelectionModel().getSelectedItem();
        if (f != null && f.actual() != null) {
            yaLoHice(f.actual());
        }
    }

    @FXML
    private void handlePausar() {
        Fila f = tablaFijas.getSelectionModel().getSelectedItem();
        if (f != null) {
            boolean pausar = Boolean.TRUE.equals(f.fija().getActiva());
            hacer(() -> fijaService.pausar(f.fija().getId(), pausar), "No se pudo cambiar la tarea fija");
        }
    }

    @FXML
    private void handleBorrarFija() {
        Fila f = tablaFijas.getSelectionModel().getSelectedItem();
        if (f == null) {
            return;
        }
        Alert confirmar = new Alert(Alert.AlertType.CONFIRMATION, "", ButtonType.CANCEL, ButtonType.OK);
        confirmar.setTitle("Borrar tarea fija");
        confirmar.setHeaderText("¿Borrar la tarea fija «" + f.fija().getNombre() + "»?");
        confirmar.setContentText("Si ya tiene periodos creados, solo se pausa: el historial se conserva.");
        confirmar.initOwner(ventana());
        if (confirmar.showAndWait().orElse(ButtonType.CANCEL) == ButtonType.OK) {
            hacer(() -> {
                if (!fijaService.borrar(f.fija().getId())) {
                    aviso(Alert.AlertType.INFORMATION, "Tarea fija pausada",
                            "«" + f.fija().getNombre() + "» tiene historial: quedó pausada en vez de borrarse.");
                }
                return null;
            }, "No se pudo borrar la tarea fija");
        }
    }

    // ==================== EXPORTAR E IMPORTAR (TAR-018) ====================

    private FileChooser selector(String titulo) {
        FileChooser s = new FileChooser();
        s.setTitle(titulo);
        s.getExtensionFilters().add(new FileChooser.ExtensionFilter(
                "Tareas de ExpenseFlow (*." + ArchivoTareas.EXTENSION + ")", "*." + ArchivoTareas.EXTENSION));
        return s;
    }

    @FXML
    private void handleExportar() {
        FileChooser s = selector("Exportar tareas");
        s.setInitialFileName("tareas-" + LocalDate.now() + "." + ArchivoTareas.EXTENSION);
        File destino = s.showSaveDialog(ventana());
        if (destino == null) {
            return;
        }
        try {
            ArchivoTareas.Contenido c = fijaService.exportar();
            Files.writeString(destino.toPath(), ArchivoTareas.escribir(c),
                    StandardCharsets.UTF_8);
            log.info("Tareas exportadas: {} fijas, {} pendientes", c.fijas().size(), c.tareas().size());
            aviso(Alert.AlertType.INFORMATION, "Tareas exportadas", c.fijas().size() + " tareas fijas y "
                    + c.tareas().size() + " tareas pendientes en «" + destino.getName() + "».\n\nEl historial de "
                    + "tareas hechas no va en el archivo: queda en la base de datos y en su respaldo.");
        } catch (Exception e) {
            log.error("No se pudieron exportar las tareas", e);
            aviso(Alert.AlertType.ERROR, "No se pudieron exportar las tareas", CodigoError.texto(e));
        }
    }

    @FXML
    private void handleImportar() {
        File origen = selector("Importar tareas").showOpenDialog(ventana());
        if (origen == null) {
            return;
        }
        ArchivoTareas.Contenido c;
        try {
            c = ArchivoTareas.leer(Files.readString(origen.toPath(), StandardCharsets.UTF_8));
        } catch (IllegalArgumentException e) {
            aviso(Alert.AlertType.WARNING, "No se pudo leer el archivo", e.getMessage());
            return;
        } catch (Exception e) {
            log.error("No se pudo leer el archivo de tareas", e);
            aviso(Alert.AlertType.ERROR, "No se pudo leer el archivo", CodigoError.texto(e));
            return;
        }
        Alert confirmar = new Alert(Alert.AlertType.CONFIRMATION, "", ButtonType.CANCEL, ButtonType.OK);
        confirmar.setTitle("Importar tareas");
        confirmar.setHeaderText("¿Importar " + c.fijas().size() + " tareas fijas y " + c.tareas().size()
                + " tareas pendientes?");
        confirmar.setContentText("Las que ya existen no se duplican.");
        confirmar.initOwner(ventana());
        if (confirmar.showAndWait().orElse(ButtonType.CANCEL) != ButtonType.OK) {
            return;
        }
        hacer(() -> {
            TareaFijaService.ResultadoImportar r = fijaService.importar(c);
            StringBuilder sb = new StringBuilder();
            sb.append("Tareas fijas: ").append(r.fijasNuevas()).append(" nuevas");
            if (r.fijasExistentes() > 0) {
                sb.append(", ").append(r.fijasExistentes()).append(" ya estaban");
            }
            sb.append(".\nTareas pendientes: ").append(r.tareasNuevas()).append(" nuevas");
            if (r.tareasExistentes() > 0) {
                sb.append(", ").append(r.tareasExistentes()).append(" ya estaban");
            }
            sb.append('.');
            if (!r.avisos().isEmpty()) {
                sb.append("\n\nRevise:\n• ").append(String.join("\n• ", r.avisos()));
            }
            aviso(Alert.AlertType.INFORMATION, "Tareas importadas", sb.toString());
            return r;
        }, "No se pudieron importar las tareas");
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

    private Window ventana() {
        return tabla.getScene() == null ? null : tabla.getScene().getWindow();
    }

    private List<String> estilos() {
        return tabla.getScene() == null ? List.of() : tabla.getScene().getStylesheets();
    }
}
