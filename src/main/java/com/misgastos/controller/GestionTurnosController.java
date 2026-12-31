package com.misgastos.controller;

import javafx.scene.layout.VBox;
import javafx.scene.text.Text;
import javafx.scene.Node;
import javafx.geometry.Pos;
import javafx.collections.transformation.SortedList;
import javafx.collections.transformation.FilteredList;
import java.util.function.Predicate;
import java.util.Comparator;
import java.time.Period;
import com.misgastos.util.Avatares;
import com.misgastos.util.Visibilidad;
import com.misgastos.service.ControlPermisos;
import com.misgastos.model.Ventana;
import com.misgastos.diagnostico.CodigoError;
import com.misgastos.util.CeldaAcciones;
import com.misgastos.util.CeldaFila;
import com.misgastos.model.Empleado;
import com.misgastos.service.EmpleadoService;
import com.misgastos.model.Turno;
import com.misgastos.service.TurnoService;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import com.misgastos.model.Festivo;
import com.misgastos.model.Novedad;
import com.misgastos.model.TipoNovedad;
import com.misgastos.service.NovedadService;
import java.time.YearMonth;
import javafx.scene.control.Label;
import com.misgastos.service.FestivoService;
import com.misgastos.service.HorarioEspecialService;
import com.misgastos.util.FestivosColombia;
import javafx.scene.control.ComboBox;
import java.time.format.TextStyle;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import com.misgastos.model.HorarioEspecial;
import com.misgastos.model.TipoDiaHorario;
import com.misgastos.service.MaestrosExcelService;
import java.util.HashMap;
import java.util.Map;
import java.util.stream.Collectors;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Tab;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.beans.binding.Bindings;
import javafx.scene.control.Button;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TableRow;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.time.Month;
import java.time.temporal.ChronoUnit;
import java.time.format.DateTimeFormatter;
import java.util.Optional;
import com.misgastos.util.Formatos;
import com.misgastos.util.Avisos;
import javafx.scene.layout.Region;
import javafx.stage.Screen;

/** Pantalla Turnos. Por ahora solo la pestaña Empleados. */
@Slf4j
@Component
public class GestionTurnosController {

    @FXML private TableView<Empleado> tablaEmpleados;
    @FXML private TableColumn<Empleado, String> colEmpNombre;
    @FXML private TableColumn<Empleado, String> colEmpRol;
    /** Posición en Horas por quincena y Recibos (DEC-041); vacía si no tiene. */
    @FXML private TableColumn<Empleado, String> colEmpOrden;
    @FXML private TableColumn<Empleado, String> colEmpIngreso;
    @FXML private TableColumn<Empleado, String> colEmpRetiro;
    @FXML private TableColumn<Empleado, String> colEmpEstado;
    @FXML private TableColumn<Empleado, Void> colEmpAcciones;
    @FXML private Button btnEmpTodos;
    @FXML private Button btnEmpActivos;
    @FXML private Button btnEmpRetirados;
    @FXML private Label lblEmpVacio;
    @FXML private Label lblEmpResumen;
    @FXML private Label lblEmpRoles;
    @FXML private TableView<Turno> tablaTurnos;
    @FXML private Label lblTurResumen;
    @FXML private Button btnDiaSemana;
    @FXML private Button btnDiaSabado;
    @FXML private Button btnDiaDomingo;
    @FXML private DiaTurnosVista vistaDia;
    @FXML private TableColumn<Turno, String> colTurOrden;
    @FXML private TableColumn<Turno, String> colTurNombre;
    @FXML private TableColumn<Turno, String> colTurHorario;
    @FXML private TableColumn<Turno, String> colTurCupos;
    @FXML private TableColumn<Turno, String> colTurEstado;
    @FXML private TableColumn<Turno, Void> colTurAcciones;
    @FXML private TableColumn<Turno, String> colTurSabado;
    @FXML private TableColumn<Turno, String> colTurDomingo;
    @FXML private ComboBox<Integer> cmbAnioFestivos;
    @FXML private TableView<Festivo> tablaFestivos;
    @FXML private TableColumn<Festivo, String> colFesFecha;
    @FXML private TableColumn<Festivo, String> colFesDia;
    @FXML private TableColumn<Festivo, String> colFesCuando;
    @FXML private Button btnGenerarFestivos;
    @FXML private Button btnNuevoFestivo;
    @FXML private HBox boxFaltanFestivos;
    @FXML private Label lblFaltanFestivos;
    @FXML private Label lblFesVacio;
    @FXML private Label lblFesMeses;
    @FXML private VBox boxFesMeses;
    @FXML private Label lblFesResumen;
    @FXML private Label lblFesProximo;
    @FXML private TableColumn<Festivo, Void> colFesAcciones;
    @FXML private CalendarioTurnosController calendarioController;
    @FXML private Tab tabCalendario;
    /** Pestaña «Reparto» (mejora 8): se calcula cada vez que se elige. */
    @FXML private Tab tabReparto;
    @FXML private RepartoTurnosController repartoController;
    /** Pestaña «Estadísticas» (DEC-045): se calcula cada vez que se elige. */
    @FXML private Tab tabEstadisticas;
    @FXML private EstadisticasTurnosController estadisticasTurnosController;
    @FXML private HBox boxBotonesCalendario;
    @FXML private TableView<Novedad> tablaNovedades;
    @FXML private TableColumn<Novedad, String> colNovEmpleado;
    @FXML private TableColumn<Novedad, String> colNovTipo;
    @FXML private TableColumn<Novedad, String> colNovDesde;
    @FXML private TableColumn<Novedad, String> colNovHasta;
    @FXML private TableColumn<Novedad, String> colNovDias;
    @FXML private TableColumn<Novedad, String> colNovSegunda;
    @FXML private TableColumn<Novedad, String> colNovMotivo;
    @FXML private TableColumn<Novedad, String> colNovRegistrado;
    @FXML private TableColumn<Novedad, Void> colNovAcciones;
    @FXML private Label lblMesNovedades;
    @FXML private Button btnNovEsteMes;
    @FXML private HBox cajaNovResumen;
    @FXML private Label lblNovTotal;
    @FXML private Label lblNovPersonas;
    @FXML private Label lblNovPagadas;
    @FXML private Label lblNovDescuentan;
    @FXML private Label lblNovOtras;
    @FXML private Label lblNovVacio;
    
    @Autowired
    private ControlPermisos controlPermisos;
    @FXML
    private Button btnBorrarRango;
    private boolean puedeAdministrar;

    @Autowired
    private EmpleadoService empleadoService;

    @Autowired
    private TurnoService turnoService;
    

    @Autowired
    private HorarioEspecialService horarioEspecialService;
    
    @Autowired
    private FestivoService festivoService;
    

    @Autowired
    private NovedadService novedadService;
    
    @Autowired
    private ApplicationContext springContext;

    private final ObservableList<Empleado> empleados = FXCollections.observableArrayList();
    private final FilteredList<Empleado> empleadosVistos = new FilteredList<>(empleados);
    private final ObservableList<Turno> turnos = FXCollections.observableArrayList();
    /** Horarios especiales para las columnas de la tabla. Clave: "idTurno|TIPO_DIA". */
    private final Map<String, HorarioEspecial> horariosEspeciales = new HashMap<>();
    /** Día que muestra «Así queda el día»; null = entre semana, con el horario base. */
    private TipoDiaHorario diaElegido;
    /** La misma etiqueta con la que se guarda el medio turno (ModalTurnoController). */
    private static final String ETIQUETA_MEDIO = "½";
    private static final double ALTO_ENCABEZADO = 42;
    private static final Locale ES = new Locale("es", "CO");
    private static final DateTimeFormatter REGISTRADA = DateTimeFormatter.ofPattern("dd/MM HH:mm");
    /** Letras del motivo que se ven en la tabla de novedades. */
    private static final int MOTIVO_A_LA_VISTA = 60;
    private final ObservableList<Festivo> festivos = FXCollections.observableArrayList();
    private final ObservableList<Novedad> novedades = FXCollections.observableArrayList();
    private YearMonth mesNovedades = YearMonth.now();
    private final DateTimeFormatter formatoFecha = Formatos.FECHA;
    private final DateTimeFormatter formatoHora = Formatos.HORA;
    
    @FXML
    public void initialize() {
        aplicarPermisos();
        log.debug("Inicializando pantalla de turnos");
        configurarTablaEmpleados();
        cargarEmpleados();
        handleEmpTodos();
        configurarTablaTurnos();
        cargarTurnos();
        handleDiaSemana();
        configurarTablaFestivos();
        configurarFiltroAnio();
        configurarTablaNovedades();
        cargarNovedades();
        configurarBotonesCalendario();
        configurarCargaDeReparto();
        configurarCargaDeEstadisticas();
    }

    /** Eliminar empleados y borrar un rango de turnos: solo administradores (DEC-075). */
    private void aplicarPermisos() {
        puedeAdministrar = controlPermisos.puedeAdministrar(Ventana.TURNOS);
        Visibilidad.mostrar(btnBorrarRango, puedeAdministrar);
    }

    private void configurarBotonesCalendario() {
        // Los botones del calendario solo se ven cuando la pestaña Calendario está activa
        boxBotonesCalendario.visibleProperty().bind(tabCalendario.selectedProperty());
        boxBotonesCalendario.managedProperty().bind(boxBotonesCalendario.visibleProperty());
        // Al volver al calendario se redibuja: así se ven las novedades, festivos, empleados u horarios
        // que se cambiaron en las otras pestañas sin salir de Turnos
        tabCalendario.selectedProperty().addListener((o, antes, elegida) -> {
            if (elegida) {
                calendarioController.handleActualizar();
            }
        });
    }

    private void configurarCargaDeEstadisticas() {
        tabEstadisticas.selectedProperty().addListener((o, antes, elegida) -> {
            if (elegida) {
                estadisticasTurnosController.recargar();
            }
        });
    }

    private void configurarCargaDeReparto() {
        tabReparto.selectedProperty().addListener((o, antes, elegida) -> {
            if (elegida) {
                repartoController.cargar();
            }
        });
    }

    private void configurarTablaEmpleados() {
        colEmpNombre.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getNombre()));
        colEmpRol.setCellValueFactory(c ->
                new SimpleStringProperty(c.getValue().isEsEncargada() ? "Encargada" : "Rotativo"));
        colEmpOrden.setCellValueFactory(c -> new SimpleStringProperty(
                c.getValue().getOrdenNomina() == null ? "" : String.valueOf(c.getValue().getOrdenNomina())));
        // Al ordenar por esta columna: por número (2 antes que 10) y los vacíos al final
        colEmpOrden.setComparator((a, b) -> a.isEmpty() || b.isEmpty() ? Boolean.compare(a.isEmpty(), b.isEmpty())
                : Integer.compare(Integer.parseInt(a), Integer.parseInt(b)));
        colEmpIngreso.setCellValueFactory(c -> new SimpleStringProperty(fecha(c.getValue().getFechaIngreso())));
        colEmpRetiro.setCellValueFactory(c -> new SimpleStringProperty(fecha(c.getValue().getFechaRetiro())));
        colEmpEstado.setCellValueFactory(c ->
                new SimpleStringProperty(c.getValue().getFechaRetiro() == null ? "Activo" : "Retirado"));
        Comparator<String> porFecha = Comparator.comparing(GestionTurnosController::fechaParaOrdenar);
        colEmpIngreso.setComparator(porFecha);
        colEmpRetiro.setComparator(porFecha);
        colEmpNombre.setCellFactory(c -> new CeldaFila<Empleado>((e, celda) -> {
            celda.setText(e.getNombre());
            return Avatares.dibujo(e.getAvatar(), Avatares.iniciales(e.getNombre()), 32, "emp-iniciales");
        }));
        colEmpRol.setCellFactory(c -> new CeldaFila<Empleado>((e, celda) -> insignia(
                e.isEsEncargada() ? "Encargada" : "Rotativo", e.isEsEncargada() ? "emp-encargada" : "emp-rotativo")));
        colEmpIngreso.setCellFactory(c -> new CeldaFila<Empleado>((e, celda) -> {
            Label tiempo = new Label(antiguedad(e.getFechaIngreso(), e.getFechaRetiro(), LocalDate.now()));
            tiempo.getStyleClass().add("emp-tiempo");
            return new VBox(new Label(fecha(e.getFechaIngreso())), tiempo);
        }));
        colEmpRetiro.setCellFactory(c -> new CeldaFila<Empleado>((e, celda) -> {
            celda.setText(e.getFechaRetiro() == null ? "—" : fecha(e.getFechaRetiro()));
            return null;
        }));
        colEmpEstado.setCellFactory(c -> new CeldaFila<Empleado>((e, celda) -> insignia(
                e.getFechaRetiro() == null ? "Activo" : "Retirado",
                e.getFechaRetiro() == null ? "emp-activo" : "emp-retirado")));
        colEmpAcciones.setCellFactory(c -> new CeldaAcciones<>(e -> handleEditarEmpleado()));

        // Clic derecho sobre la fila (mismo patrón que Máquinas)
        tablaEmpleados.setRowFactory(tv -> {
            TableRow<Empleado> fila = new TableRow<>() {
                @Override
                protected void updateItem(Empleado item, boolean empty) {
                    super.updateItem(item, empty);
                    getStyleClass().remove("emp-fila-retirada");
                    if (!empty && item != null && item.getFechaRetiro() != null) {
                        getStyleClass().add("emp-fila-retirada");
                    }
                }
            };
            MenuItem editar = new MenuItem("Editar");
            editar.setOnAction(e -> {
                if (fila.getItem() != null) {
                    tablaEmpleados.getSelectionModel().select(fila.getItem());
                    handleEditarEmpleado();
                }
            });
            MenuItem eliminar = new MenuItem("Eliminar");
            eliminar.setOnAction(e -> {
                if (fila.getItem() != null) {
                    tablaEmpleados.getSelectionModel().select(fila.getItem());
                    handleEliminarEmpleado();
                }
            });
            eliminar.getStyleClass().add("menu-peligro");
            eliminar.setVisible(puedeAdministrar);
            ContextMenu menu = new ContextMenu(editar, eliminar);
            fila.contextMenuProperty().bind(
                    Bindings.when(fila.emptyProperty()).then((ContextMenu) null).otherwise(menu));
            return fila;
        });
        SortedList<Empleado> ordenados = new SortedList<>(empleadosVistos);
        ordenados.comparatorProperty().bind(tablaEmpleados.comparatorProperty());
        tablaEmpleados.setItems(ordenados);
        tablaEmpleados.setOnMouseClicked(e -> {
            if (e.getClickCount() == 2) {
                handleEditarEmpleado();
            }
        });
    }

    // ==================== LISTA DE EMPLEADOS (DEC-104) ====================

    private static Label insignia(String texto, String clase) {
        Label l = new Label(texto);
        l.getStyleClass().addAll("insignia", clase);
        l.setMinWidth(Region.USE_PREF_SIZE);
        return l;
    }

    /** «dd/MM/aaaa» como «aaaaMMdd», para ordenar por fecha y no por texto; las vacías quedan juntas. */
    private static String fechaParaOrdenar(String texto) {
        return texto == null || texto.length() != 10 ? ""
                : texto.substring(6) + texto.substring(3, 5) + texto.substring(0, 2);
    }

    /** Tiempo que lleva, o que trabajó si ya se retiró. Solo informa: la nómina no lo usa. */
    static String antiguedad(LocalDate ingreso, LocalDate retiro, LocalDate hoy) {
        LocalDate hasta = retiro != null && retiro.isBefore(hoy) ? retiro : hoy;
        if (ingreso == null || ingreso.isAfter(hasta)) {
            return "";
        }
        Period tiempo = Period.between(ingreso, hasta);
        if (tiempo.getYears() > 0) {
            return tiempo.getYears() + (tiempo.getYears() == 1 ? " año" : " años");
        }
        return tiempo.getMonths() == 0 ? "Menos de un mes"
                : tiempo.getMonths() + (tiempo.getMonths() == 1 ? " mes" : " meses");
    }

    @FXML
    private void handleEmpTodos() {
        filtrarEmpleados(btnEmpTodos, e -> true);
    }

    @FXML
    private void handleEmpActivos() {
        filtrarEmpleados(btnEmpActivos, e -> e.getFechaRetiro() == null);
    }

    @FXML
    private void handleEmpRetirados() {
        filtrarEmpleados(btnEmpRetirados, e -> e.getFechaRetiro() != null);
    }

    private void filtrarEmpleados(Button elegido, Predicate<Empleado> filtro) {
        for (Button b : List.of(btnEmpTodos, btnEmpActivos, btnEmpRetirados)) {
            b.getStyleClass().remove("seg-activo");
        }
        elegido.getStyleClass().add("seg-activo");
        tablaEmpleados.getSelectionModel().clearSelection();
        empleadosVistos.setPredicate(filtro);
        lblEmpVacio.setText(empleados.isEmpty() ? "No hay empleados registrados"
                : elegido == btnEmpRetirados ? "No hay empleados retirados" : "No hay empleados activos");
    }

    private void actualizarResumenEmpleados() {
        List<Empleado> activos = empleados.stream().filter(e -> e.getFechaRetiro() == null).toList();
        long encargadas = activos.stream().filter(Empleado::isEsEncargada).count();
        long rotativos = activos.size() - encargadas;
        btnEmpTodos.setText("Todos (" + empleados.size() + ")");
        btnEmpActivos.setText("Activos (" + activos.size() + ")");
        btnEmpRetirados.setText("Retirados (" + (empleados.size() - activos.size()) + ")");
        lblEmpResumen.setText(empleados.size() + (empleados.size() == 1 ? " empleado" : " empleados"));
        lblEmpRoles.setText("Activos: " + encargadas + (encargadas == 1 ? " encargada" : " encargadas") + " · "
                + rotativos + (rotativos == 1 ? " rotativo" : " rotativos"));
    }

    private void cargarEmpleados() {
        try {
            empleados.setAll(empleadoService.listarTodos());
            actualizarResumenEmpleados();
            log.debug("Empleados cargados: {}", empleados.size());
        } catch (Exception e) {
            log.error("No se pudieron cargar los empleados", e);
            mostrarError("Error al cargar", CodigoError.texto(e));
        }
    }

    @FXML
    private void handleNuevoEmpleado() {
        abrirModalEmpleado(null);
    }

    @FXML
    private void handleEditarEmpleado() {
        Empleado seleccionado = tablaEmpleados.getSelectionModel().getSelectedItem();
        if (seleccionado == null) {
            mostrarAviso("Seleccione un empleado de la tabla");
            return;
        }
        abrirModalEmpleado(seleccionado);
    }

    @FXML
    private void handleEliminarEmpleado() {
        Empleado seleccionado = tablaEmpleados.getSelectionModel().getSelectedItem();
        if (seleccionado == null) {
            mostrarAviso("Seleccione un empleado de la tabla");
            return;
        }
        Alert confirmar = new Alert(Alert.AlertType.CONFIRMATION,
                "¿Eliminar a " + seleccionado.getNombre() + "?\nSolo se puede si no tiene turnos, "
                        + "descansos ni novedades. Si ya trabajó, edítelo y ponga su fecha de retiro.",
                ButtonType.YES, ButtonType.NO);
        confirmar.setHeaderText(null);
        Optional<ButtonType> respuesta = confirmar.showAndWait();
        if (respuesta.isEmpty() || respuesta.get() != ButtonType.YES) {
            return;
        }
        try {
            empleadoService.eliminar(seleccionado.getId());
            cargarEmpleados();
        } catch (Exception e) {
            log.error("No se pudo eliminar el empleado {}", seleccionado.getId(), e);
            mostrarError("No se pudo eliminar", CodigoError.texto(e));
        }
    }

    @FXML
    private void handleActualizarEmpleados() {
        cargarEmpleados();
    }

    private void abrirModalEmpleado(Empleado empleado) {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/modal-empleado.fxml"));
            loader.setControllerFactory(springContext::getBean);
            Parent root = loader.load();

            ModalEmpleadoController controller = loader.getController();
            controller.setEmpleado(empleado);
            controller.setOnGuardarCallback(this::cargarEmpleados);

            // En pantallas bajas (portátil 1366×768) la ventana no debe tapar Guardar: el formulario
            // tiene desplazamiento, así que se recorta al alto disponible
            double altoDisponible = Screen.getPrimary().getVisualBounds().getHeight() - 60;
            if (root instanceof Region region && region.getPrefHeight() > altoDisponible) {
                region.setPrefHeight(altoDisponible);
            }

            Stage stage = new Stage();
            stage.setTitle(empleado == null ? "Nuevo empleado" : "Editar empleado");
            stage.initModality(Modality.APPLICATION_MODAL);
            stage.setScene(new Scene(root));
            stage.setResizable(false);
            stage.getScene().getStylesheets().add(getClass().getResource("/css/styles.css").toExternalForm());
            stage.showAndWait();
        } catch (Exception e) {
            log.error("No se pudo abrir el modal de empleado", e);
            mostrarError("Error al abrir la ventana", CodigoError.texto(e));
        }
    }

    private String fecha(LocalDate f) {
        return f == null ? "" : f.format(formatoFecha);
    }
    
    // ====================== FESTIVOS ======================

    private void configurarTablaFestivos() {
        colFesFecha.setCellValueFactory(c -> new SimpleStringProperty(fecha(c.getValue().getFecha())));
        colFesDia.setCellValueFactory(c -> new SimpleStringProperty(diaSemana(c.getValue().getFecha())));
        colFesCuando.setCellValueFactory(c -> new SimpleStringProperty(cuando(c.getValue().getFecha(), LocalDate.now())));
        colFesFecha.setComparator(Comparator.comparing(GestionTurnosController::fechaParaOrdenar));
        colFesFecha.setCellFactory(c -> new CeldaFila<Festivo>((f, celda) -> {
            HBox festivo = new HBox(12, cuadroFecha(f.getFecha()), dosLineas(f.getNombre(), fecha(f.getFecha())));
            festivo.setAlignment(Pos.CENTER_LEFT);
            return festivo;
        }));
        colFesDia.setCellFactory(c -> new CeldaFila<Festivo>((f, celda) -> dosLineas(diaSemana(f.getFecha()),
                haceFinDeSemanaLargo(f.getFecha()) ? "Fin de semana largo" : null)));

        colFesAcciones.setCellFactory(c -> new CeldaAcciones<>(this::abrirModalFestivo));

        tablaFestivos.setRowFactory(tv -> {
            TableRow<Festivo> fila = new TableRow<>();
            MenuItem editar = new MenuItem("Editar");
            editar.setOnAction(e -> {
                if (fila.getItem() != null) {
                    abrirModalFestivo(fila.getItem());
                }
            });
            MenuItem eliminar = new MenuItem("Eliminar");
            eliminar.setOnAction(e -> {
                if (fila.getItem() != null) {
                    eliminarFestivo(fila.getItem());
                }
            });
            eliminar.getStyleClass().add("menu-peligro");
            ContextMenu menu = new ContextMenu(editar, eliminar);
            fila.contextMenuProperty().bind(
                    Bindings.when(fila.emptyProperty()).then((ContextMenu) null).otherwise(menu));
            fila.setOnMouseClicked(e -> {
                if (e.getClickCount() == 2 && fila.getItem() != null) {
                    abrirModalFestivo(fila.getItem());
                }
            });
            return fila;
        });

        tablaFestivos.setItems(festivos);
    }

    private void configurarFiltroAnio() {
        int actual = LocalDate.now().getYear();
        cmbAnioFestivos.setItems(FXCollections.observableArrayList(
                actual - 1, actual, actual + 1, actual + 2));
        cmbAnioFestivos.valueProperty().addListener((o, a, b) -> cargarFestivos());
        cmbAnioFestivos.setValue(actual);
    }

    // ---- Vista de Festivos (DEC-106): solo muestra; generar y guardar siguen igual ----

    /** Aviso de los que faltan según la ley, meses y barra de total del año elegido. */
    private void actualizarVistaFestivos(int anio) {
        Set<LocalDate> fechas = festivos.stream().map(Festivo::getFecha).collect(Collectors.toSet());
        long faltan = FestivosColombia.deAnio(anio).stream().filter(f -> !fechas.contains(f.fecha())).count();
        Visibilidad.mostrar(boxFaltanFestivos, faltan > 0);
        lblFaltanFestivos.setText(faltan == 1 ? "Falta 1 festivo de " + anio + "."
                : "Faltan " + faltan + " festivos de " + anio + ".");
        // El botón morado es el que conviene pulsar: generar si faltan, agregar si no
        resaltar(btnGenerarFestivos, faltan > 0);
        resaltar(btnNuevoFestivo, faltan == 0);
        lblFesVacio.setText("No hay festivos en " + anio + ". Pulsa «Generar festivos del año» para agregarlos.");
        lblFesResumen.setText(festivos.size() + (festivos.size() == 1 ? " festivo" : " festivos"));
        LocalDate hoy = LocalDate.now();
        lblFesProximo.setText(festivos.stream().filter(f -> !f.getFecha().isBefore(hoy))
                .min(Comparator.comparing(Festivo::getFecha))
                .map(f -> "Próximo: " + f.getNombre() + " · " + cuando(f.getFecha(), hoy).toLowerCase(ES)).orElse(""));
        dibujarMeses(anio);
    }

    private static void resaltar(Button boton, boolean principal) {
        boton.getStyleClass().removeAll("toolbar-blue", "toolbar-neutral");
        boton.getStyleClass().add(principal ? "toolbar-blue" : "toolbar-neutral");
    }

    private void dibujarMeses(int anio) {
        lblFesMeses.setText(anio + " mes a mes");
        boxFesMeses.getChildren().clear();
        for (Month mes : Month.values()) {
            Label nombre = new Label(enMayuscula(mes.getDisplayName(TextStyle.FULL, ES)));
            nombre.getStyleClass().add("fes-mes");
            HBox fila = new HBox(6, nombre);
            fila.setAlignment(Pos.CENTER_LEFT);
            fila.getStyleClass().add("fes-fila-mes");
            festivos.stream().filter(f -> f.getFecha().getMonth() == mes).sorted(Comparator.comparing(Festivo::getFecha))
                    .forEach(f -> {
                        Label dia = insignia(diaSemana(f.getFecha()).substring(0, 3).toLowerCase(ES) + " "
                                + f.getFecha().getDayOfMonth(), "fes-dia");
                        dia.setTooltip(new Tooltip(f.getNombre()));
                        fila.getChildren().add(dia);
                    });
            if (fila.getChildren().size() == 1) {
                Label ninguno = new Label("Sin festivos");
                ninguno.getStyleClass().add("emp-tiempo");
                fila.getChildren().add(ninguno);
            }
            boxFesMeses.getChildren().add(fila);
        }
    }

    private static VBox cuadroFecha(LocalDate f) {
        Label dia = new Label(String.valueOf(f.getDayOfMonth()));
        dia.getStyleClass().add("fes-cuadro-dia");
        Label mes = new Label(f.getMonth().getDisplayName(TextStyle.FULL, ES).substring(0, 3).toUpperCase(ES));
        mes.getStyleClass().add("fes-cuadro-mes");
        VBox cuadro = new VBox(dia, mes);
        cuadro.getStyleClass().add("fes-cuadro");
        return cuadro;
    }

    /** Lunes o viernes: queda pegado al sábado y al domingo. */
    static boolean haceFinDeSemanaLargo(LocalDate f) {
        return f.getDayOfWeek() == DayOfWeek.MONDAY || f.getDayOfWeek() == DayOfWeek.FRIDAY;
    }

    static String cuando(LocalDate f, LocalDate hoy) {
        long dias = ChronoUnit.DAYS.between(hoy, f);
        if (dias < 0) {
            return "Ya pasó";
        }
        return dias == 0 ? "Hoy" : dias == 1 ? "Mañana" : "En " + dias + " días";
    }

    private static String enMayuscula(String texto) {
        return texto.substring(0, 1).toUpperCase(ES) + texto.substring(1);
    }

    private void cargarFestivos() {
        Integer anio = cmbAnioFestivos.getValue();
        if (anio == null) {
            return;
        }
        try {
            festivos.setAll(festivoService.listarPorAnio(anio));
            actualizarVistaFestivos(anio);
            log.debug("Festivos cargados: {}", festivos.size());
        } catch (Exception e) {
            log.error("No se pudieron cargar los festivos", e);
            mostrarError("Error al cargar", CodigoError.texto(e));
        }
    }

    @FXML
    private void handleNuevoFestivo() {
        abrirModalFestivo(null);
    }

    @FXML
    private void handleActualizarFestivos() {
        cargarFestivos();
    }

    /** Propone los festivos de Colombia del año elegido y guarda solo los que faltan. */
    @FXML
    private void handleGenerarFestivos() {
        Integer anio = cmbAnioFestivos.getValue();
        if (anio == null) {
            mostrarAviso("Elija el año");
            return;
        }
        try {
            Set<LocalDate> existentes = festivoService.listarPorAnio(anio).stream()
                    .map(Festivo::getFecha)
                    .collect(Collectors.toSet());
            List<FestivosColombia.FestivoCalculado> faltantes = FestivosColombia.deAnio(anio).stream()
                    .filter(f -> !existentes.contains(f.fecha()))
                    .toList();

            if (faltantes.isEmpty()) {
                mostrarAviso("Los festivos de " + anio + " ya están todos cargados.");
                return;
            }

            StringBuilder texto = new StringBuilder("Se van a agregar " + faltantes.size()
                    + " festivos de " + anio + ":\n\n");
            for (FestivosColombia.FestivoCalculado f : faltantes) {
                texto.append(fecha(f.fecha())).append("  ")
                        .append(diaSemana(f.fecha())).append("  -  ")
                        .append(f.nombre()).append("\n");
            }
            texto.append("\nSon los que da la ley. Confírmelos con quien lleva la nómina. "
                    + "Después puede editar o quitar cualquiera.");

            Alert confirmar = new Alert(Alert.AlertType.CONFIRMATION, texto.toString(),
                    ButtonType.YES, ButtonType.NO);
            confirmar.setHeaderText(null);
            confirmar.setTitle("Generar festivos");
            Optional<ButtonType> respuesta = confirmar.showAndWait();
            if (respuesta.isEmpty() || respuesta.get() != ButtonType.YES) {
                return;
            }

            for (FestivosColombia.FestivoCalculado f : faltantes) {
                festivoService.crear(f.fecha(), f.nombre());
            }
            log.info("Festivos generados: {}", faltantes.size());
            cargarFestivos();
        } catch (Exception e) {
            log.error("No se pudieron generar los festivos", e);
            mostrarError("No se pudieron generar", CodigoError.texto(e));
            cargarFestivos();
        }
    }

    private void eliminarFestivo(Festivo festivo) {
        Alert confirmar = new Alert(Alert.AlertType.CONFIRMATION,
                "¿Eliminar el festivo " + festivo.getNombre() + " (" + fecha(festivo.getFecha()) + ")?",
                ButtonType.YES, ButtonType.NO);
        confirmar.setHeaderText(null);
        Optional<ButtonType> respuesta = confirmar.showAndWait();
        if (respuesta.isEmpty() || respuesta.get() != ButtonType.YES) {
            return;
        }
        try {
            festivoService.eliminar(festivo.getId());
            cargarFestivos();
        } catch (Exception e) {
            log.error("No se pudo eliminar el festivo {}", festivo.getId(), e);
            mostrarError("No se pudo eliminar", CodigoError.texto(e));
        }
    }

    private void abrirModalFestivo(Festivo festivo) {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/modal-festivo.fxml"));
            loader.setControllerFactory(springContext::getBean);
            Parent root = loader.load();

            ModalFestivoController controller = loader.getController();
            controller.setFestivo(festivo);
            controller.setOnGuardarCallback(this::cargarFestivos);

            Stage stage = new Stage();
            stage.setTitle(festivo == null ? "Nuevo festivo" : "Editar festivo");
            stage.initModality(Modality.APPLICATION_MODAL);
            stage.setScene(new Scene(root));
            stage.setResizable(false);
            stage.getScene().getStylesheets().add(getClass().getResource("/css/styles.css").toExternalForm());
            stage.showAndWait();
        } catch (Exception e) {
            log.error("No se pudo abrir el modal de festivo", e);
            mostrarError("Error al abrir la ventana", CodigoError.texto(e));
        }
    }

    /** Nombre del día en español con la primera letra en mayúscula: "Lunes". */
    private String diaSemana(LocalDate f) {
        String dia = f.getDayOfWeek().getDisplayName(TextStyle.FULL, new Locale("es", "CO"));
        return dia.substring(0, 1).toUpperCase() + dia.substring(1);
    }
    
    // ====================== HORARIOS (TURNOS) ======================

    private void configurarTablaTurnos() {
        colTurOrden.setCellValueFactory(c -> new SimpleStringProperty(String.valueOf(c.getValue().getOrden())));
        colTurNombre.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getNombre()));
        colTurHorario.setCellValueFactory(c -> new SimpleStringProperty(
                c.getValue().getHoraInicio().format(formatoHora) + " – "
                        + c.getValue().getHoraFin().format(formatoHora)));
        colTurCupos.setCellValueFactory(c -> new SimpleStringProperty(String.valueOf(c.getValue().getCupos())));
        colTurEstado.setCellValueFactory(c ->
                new SimpleStringProperty(c.getValue().isActivo() ? "Activo" : "Inactivo"));

        colTurSabado.setCellValueFactory(c ->
        new SimpleStringProperty(textoEspecial(c.getValue(), TipoDiaHorario.SABADO)));
colTurDomingo.setCellValueFactory(c ->
        new SimpleStringProperty(textoEspecial(c.getValue(), TipoDiaHorario.DOMINGO_FESTIVO)));
        colTurNombre.setCellFactory(c -> new CeldaFila<Turno>((x, celda) -> {
            Label etiqueta = new Label(x.getEtiqueta());
            etiqueta.getStyleClass().addAll("tur-etiqueta", tono(x));
            HBox nombre = new HBox(10, etiqueta, dosLineas(x.getNombre(), esMedio(x) ? "Medio turno" : "Turno completo"));
            nombre.setAlignment(Pos.CENTER_LEFT);
            return nombre;
        }));
        colTurHorario.setCellFactory(c -> new CeldaFila<Turno>((x, celda) -> horario(x.getHoraInicio(), x.getHoraFin())));
        colTurSabado.setCellFactory(c -> new CeldaFila<Turno>((x, celda) -> horarioEspecial(x, TipoDiaHorario.SABADO)));
        colTurDomingo.setCellFactory(c -> new CeldaFila<Turno>((x, celda) ->
                horarioEspecial(x, TipoDiaHorario.DOMINGO_FESTIVO)));
        colTurCupos.setCellFactory(c -> new CeldaFila<Turno>((x, celda) -> dosLineas(personas(x.getCupos()),
                x.isRefuerzoRecaudo() ? "Día de recaudo: " + (x.getCupos() + 1) : null)));
        colTurEstado.setCellFactory(c -> new CeldaFila<Turno>((x, celda) -> insignia(
                x.isActivo() ? "Activo" : "Inactivo", x.isActivo() ? "emp-activo" : "emp-retirado")));
        colTurAcciones.setCellFactory(c -> new CeldaAcciones<>(this::abrirModalTurno));

        tablaTurnos.setRowFactory(tv -> {
            TableRow<Turno> fila = new TableRow<>();
            MenuItem editar = new MenuItem("Editar");
            editar.setOnAction(e -> {
                if (fila.getItem() != null) {
                    abrirModalTurno(fila.getItem());
                }
            });
            MenuItem alternar = new MenuItem("Desactivar");
            alternar.setOnAction(e -> {
                if (fila.getItem() != null) {
                    alternarActivoTurno(fila.getItem());
                }
            });
            MenuItem eliminar = new MenuItem("Eliminar");
            eliminar.setOnAction(e -> {
                if (fila.getItem() != null) {
                    eliminarTurno(fila.getItem());
                }
            });
            eliminar.getStyleClass().add("menu-peligro");
            ContextMenu menu = new ContextMenu(editar, alternar, eliminar);
            menu.setOnShowing(e -> {
                if (fila.getItem() != null) {
                    alternar.setText(fila.getItem().isActivo() ? "Desactivar" : "Reactivar");
                }
            });
            fila.contextMenuProperty().bind(
                    Bindings.when(fila.emptyProperty()).then((ContextMenu) null).otherwise(menu));
            fila.setOnMouseClicked(e -> {
                if (e.getClickCount() == 2 && fila.getItem() != null) {
                    abrirModalTurno(fila.getItem());
                }
            });
            return fila;
        });

        tablaTurnos.setItems(turnos);
    }
    
    /** Carga los horarios especiales para mostrarlos en las columnas Sábado y Dom. o festivo. */
    private void cargarHorariosEspeciales() {
        horariosEspeciales.clear();
        for (HorarioEspecial h : horarioEspecialService.listarTodos()) {
            horariosEspeciales.put(h.getTurnoId() + "|" + h.getTipoDia(), h);
        }
    }

    /** Horario especial de un turno para un tipo de día, o un guion si usa el horario base. */
    private String textoEspecial(Turno turno, TipoDiaHorario tipo) {
        HorarioEspecial h = especial(turno, tipo);
        return h == null ? "—" : h.getHoraInicio().format(formatoHora) + " – " + h.getHoraFin().format(formatoHora);
    }

    private HorarioEspecial especial(Turno turno, TipoDiaHorario tipo) {
        return tipo == null ? null : horariosEspeciales.get(turno.getId() + "|" + tipo.name());
    }

    private Node horarioEspecial(Turno turno, TipoDiaHorario tipo) {
        HorarioEspecial h = especial(turno, tipo);
        if (h != null) {
            return horario(h.getHoraInicio(), h.getHoraFin());
        }
        Label mismo = new Label("Mismo horario");
        mismo.getStyleClass().add("emp-tiempo");
        return mismo;
    }

    private Node horario(LocalTime inicio, LocalTime fin) {
        return dosLineas(inicio.format(formatoHora) + " – " + fin.format(formatoHora), duracion(inicio, fin));
    }

    /** «7 h 30 min»; si pasa de la medianoche, «· al otro día». */
    static String duracion(LocalTime inicio, LocalTime fin) {
        int minutos = DiaTurnosVista.minutos(inicio, fin);
        return minutos / 60 + " h" + (minutos % 60 == 0 ? "" : " " + minutos % 60 + " min")
                + (fin.isBefore(inicio) ? " · al otro día" : "");
    }

    private static VBox dosLineas(String principal, String detalle) {
        VBox caja = new VBox(new Label(principal));
        caja.setAlignment(Pos.CENTER_LEFT);
        if (detalle != null) {
            Label l = new Label(detalle);
            l.getStyleClass().add("emp-tiempo");
            caja.getChildren().add(l);
        }
        return caja;
    }

    private static String personas(int cupos) {
        return cupos == 1 ? "1 persona" : cupos + " personas";
    }

    private static boolean esMedio(Turno turno) {
        return ETIQUETA_MEDIO.equals(turno.getEtiqueta());
    }

    /** Color del turno en la tabla y en el dibujo: sale de su número, así no cambia al ordenar. */
    private static String tono(Turno turno) {
        if (esMedio(turno)) {
            return "tono-medio";
        }
        return "tono-" + Math.floorMod(turno.getEtiqueta().hashCode() - "1".hashCode(), 4);
    }

    // ---- «Así queda el día» (DEC-105): solo muestra los horarios definidos, no quién trabaja ----

    @FXML
    private void handleDiaSemana() {
        elegirDia(btnDiaSemana, null);
    }

    @FXML
    private void handleDiaSabado() {
        elegirDia(btnDiaSabado, TipoDiaHorario.SABADO);
    }

    @FXML
    private void handleDiaDomingo() {
        elegirDia(btnDiaDomingo, TipoDiaHorario.DOMINGO_FESTIVO);
    }

    private void elegirDia(Button elegido, TipoDiaHorario tipo) {
        for (Button b : List.of(btnDiaSemana, btnDiaSabado, btnDiaDomingo)) {
            b.getStyleClass().remove("seg-activo");
        }
        elegido.getStyleClass().add("seg-activo");
        diaElegido = tipo;
        dibujarDia();
    }

    private void dibujarDia() {
        vistaDia.mostrar(turnos.stream().filter(Turno::isActivo).map(x -> {
            HorarioEspecial h = especial(x, diaElegido);
            // El medio turno solo se espera viernes y sábado (ProgramacionService)
            String detalle = personas(x.getCupos()) + (esMedio(x) ? " · viernes y sábados" : "");
            return new DiaTurnosVista.Barra(x.getNombre(), h == null ? x.getHoraInicio() : h.getHoraInicio(),
                    h == null ? x.getHoraFin() : h.getHoraFin(), detalle, tono(x));
        }).toList());
    }

    /** Resumen, dibujo y alto de la tabla: muestra todos los turnos y deja debajo el dibujo del día. */
    private void actualizarVistaHorarios() {
        long activos = turnos.stream().filter(Turno::isActivo).count();
        long inactivos = turnos.size() - activos;
        lblTurResumen.setText(activos + (activos == 1 ? " horario activo" : " horarios activos")
                + (inactivos == 0 ? "" : " · " + inactivos + (inactivos == 1 ? " inactivo" : " inactivos")));
        double alto = turnos.isEmpty() ? 150 : ALTO_ENCABEZADO + turnos.size() * tablaTurnos.getFixedCellSize();
        tablaTurnos.setMinHeight(alto);
        tablaTurnos.setPrefHeight(alto);
        tablaTurnos.setMaxHeight(alto);
        dibujarDia();
    }

    private void cargarTurnos() {
        try {
            cargarHorariosEspeciales();
            turnos.setAll(turnoService.listarTodos());
            actualizarVistaHorarios();
            log.debug("Turnos cargados: {}", turnos.size());
        } catch (Exception e) {
            log.error("No se pudieron cargar los turnos", e);
            mostrarError("Error al cargar", CodigoError.texto(e));
        }
    }

    @FXML
    private void handleNuevoTurno() {
        abrirModalTurno(null);
    }

    @FXML
    private void handleActualizarTurnos() {
        cargarTurnos();
    }

    private void eliminarTurno(Turno turno) {
        // Si ya se usó en la programación, no se puede borrar: se ofrece desactivar
        if (turnoService.tieneHistorial(turno.getId())) {
            if (!turno.isActivo()) {
                mostrarAviso(turno.getNombre() + " ya tiene días programados y no se puede eliminar. "
                        + "Ya está inactivo.");
                return;
            }
            Alert desactivar = new Alert(Alert.AlertType.CONFIRMATION,
                    turno.getNombre() + " ya tiene días programados, así que no se puede eliminar.\n"
                            + "¿Desactivarlo? Deja de ofrecerse, pero el historial se conserva.",
                    ButtonType.YES, ButtonType.NO);
            desactivar.setHeaderText(null);
            Optional<ButtonType> r = desactivar.showAndWait();
            if (r.isPresent() && r.get() == ButtonType.YES) {
                alternarActivoTurno(turno);
            }
            return;
        }
        Alert confirmar = new Alert(Alert.AlertType.CONFIRMATION,
                "¿Eliminar el turno " + turno.getNombre() + "?", ButtonType.YES, ButtonType.NO);
        confirmar.setHeaderText(null);
        Optional<ButtonType> respuesta = confirmar.showAndWait();
        if (respuesta.isEmpty() || respuesta.get() != ButtonType.YES) {
            return;
        }
        try {
            turnoService.eliminar(turno.getId());
            cargarTurnos();
        } catch (Exception e) {
            log.error("No se pudo eliminar el turno {}", turno.getId(), e);
            mostrarError("No se pudo eliminar", CodigoError.texto(e));
        }
    }

    private void alternarActivoTurno(Turno turno) {
        try {
            if (turno.isActivo()) {
                turnoService.desactivar(turno.getId());
            } else {
                turnoService.reactivar(turno.getId());
            }
            cargarTurnos();
        } catch (Exception e) {
            log.error("No se pudo cambiar el estado del turno {}", turno.getId(), e);
            mostrarError("No se pudo cambiar el estado", CodigoError.texto(e));
        }
    }

    private void abrirModalTurno(Turno turno) {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/modal-turno.fxml"));
            loader.setControllerFactory(springContext::getBean);
            Parent root = loader.load();

            ModalTurnoController controller = loader.getController();
            controller.setTurno(turno);
            controller.setOnGuardarCallback(this::cargarTurnos);

            Stage stage = new Stage();
            stage.setTitle(turno == null ? "Nuevo turno" : "Editar turno");
            stage.initModality(Modality.APPLICATION_MODAL);
            stage.setScene(new Scene(root));
            stage.setResizable(false);
            stage.getScene().getStylesheets().add(getClass().getResource("/css/styles.css").toExternalForm());
            stage.showAndWait();
        } catch (Exception e) {
            log.error("No se pudo abrir el modal de turno", e);
            mostrarError("Error al abrir la ventana", CodigoError.texto(e));
        }
    }

    @Autowired
    private MaestrosExcelService maestrosExcel;

    @FXML
    private void handleExportarEmpleados() {
        MaestrosExcelDialogo.exportar(tablaEmpleados.getScene().getWindow(), "Empleados", maestrosExcel);
    }

    @FXML
    private void handleImportarEmpleados() {
        MaestrosExcelDialogo.importar(tablaEmpleados.getScene().getWindow(), "Empleados", maestrosExcel,
                this::cargarEmpleados);
    }

    @FXML
    private void handleExportarHorarios() {
        MaestrosExcelDialogo.exportar(tablaTurnos.getScene().getWindow(), "Horarios", maestrosExcel);
    }

    @FXML
    private void handleImportarHorarios() {
        MaestrosExcelDialogo.importar(tablaTurnos.getScene().getWindow(), "Horarios", maestrosExcel,
                this::cargarTurnos);
    }

    private void mostrarAviso(String mensaje) {
        Alert alert = new Alert(Alert.AlertType.INFORMATION, mensaje);
        alert.setHeaderText(null);
        alert.showAndWait();
    }

    private void mostrarError(String titulo, String mensaje) {
        Avisos.mostrar(Alert.AlertType.ERROR, titulo, mensaje == null ? "Error inesperado" : mensaje);
    }
    

    // ====================== NOVEDADES ======================

    private void configurarTablaNovedades() {
        colNovEmpleado.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getEmpleado().getNombre()));
        colNovTipo.setCellValueFactory(c -> {
            TipoNovedad t = TipoNovedad.deNombre(c.getValue().getTipo());
            return new SimpleStringProperty(t == null ? c.getValue().getTipo() : t.getEtiqueta());
        });
        colNovDesde.setCellValueFactory(c -> new SimpleStringProperty(fecha(c.getValue().getFechaDesde())));
        colNovHasta.setCellValueFactory(c -> new SimpleStringProperty(fecha(c.getValue().getFechaHasta())));
        colNovDias.setCellValueFactory(c -> new SimpleStringProperty(String.valueOf(NovedadService.dias(c.getValue()))));
        colNovSegunda.setCellValueFactory(c -> new SimpleStringProperty(
                c.getValue().getEmpleado2() == null ? "—" : c.getValue().getEmpleado2().getNombre()));
        colNovMotivo.setCellValueFactory(c -> new SimpleStringProperty(
                c.getValue().getMotivo() == null ? "" : c.getValue().getMotivo()));
        colNovRegistrado.setCellValueFactory(c -> new SimpleStringProperty(
                c.getValue().getRegistradoPor() == null ? "" : c.getValue().getRegistradoPor().getUsername()));

        colNovDesde.setComparator(Comparator.comparing(GestionTurnosController::fechaParaOrdenar));
        colNovHasta.setComparator(Comparator.comparing(GestionTurnosController::fechaParaOrdenar));
        colNovDias.setComparator(Comparator.comparingInt(Integer::parseInt));

        colNovEmpleado.setCellFactory(c -> new CeldaFila<Novedad>((n, celda) -> dibujoPersona(n.getEmpleado(), colNovEmpleado)));
        colNovTipo.setCellFactory(c -> new CeldaFila<Novedad>((n, celda) -> dibujoTipo(n)));
        colNovHasta.setCellFactory(c -> new CeldaFila<Novedad>((n, celda) -> dibujoHasta(n, LocalDate.now())));
        colNovSegunda.setCellFactory(c -> new CeldaFila<Novedad>((n, celda) -> dibujoTexto(
                n.getEmpleado2() == null ? null : n.getEmpleado2().getNombre(), colNovSegunda)));
        colNovMotivo.setCellFactory(c -> new CeldaFila<Novedad>((n, celda) -> dibujoTexto(n.getMotivo(), colNovMotivo)));
        colNovRegistrado.setCellFactory(c -> new CeldaFila<Novedad>((n, celda) -> dosLineas(
                n.getRegistradoPor() == null ? "—" : n.getRegistradoPor().getUsername(),
                n.getRegistradaEn() == null ? null : n.getRegistradaEn().format(REGISTRADA))));
        colNovAcciones.setCellFactory(c -> new CeldaAcciones<>(this::abrirModalNovedad));

        tablaNovedades.setRowFactory(tv -> {
            TableRow<Novedad> fila = new TableRow<>();
            MenuItem editar = new MenuItem("Editar");
            editar.setOnAction(e -> {
                if (fila.getItem() != null) {
                    abrirModalNovedad(fila.getItem());
                }
            });
            MenuItem eliminar = new MenuItem("Eliminar");
            eliminar.setOnAction(e -> {
                if (fila.getItem() != null) {
                    eliminarNovedad(fila.getItem());
                }
            });
            eliminar.getStyleClass().add("menu-peligro");
            ContextMenu menu = new ContextMenu(editar, eliminar);
            fila.contextMenuProperty().bind(
                    Bindings.when(fila.emptyProperty()).then((ContextMenu) null).otherwise(menu));
            fila.setOnMouseClicked(e -> {
                if (e.getClickCount() == 2 && fila.getItem() != null) {
                    abrirModalNovedad(fila.getItem());
                }
            });
            return fila;
        });

        tablaNovedades.setItems(novedades);
    }

    private static HBox dibujoPersona(Empleado e, TableColumn<?, ?> columna) {
        // Un nombre largo pasa a otro renglón en lugar de cortarse
        Text nombre = new Text(e.getNombre());
        nombre.wrappingWidthProperty().bind(columna.widthProperty().subtract(66));
        nombre.getStyleClass().add("nov-nombre");
        HBox caja = new HBox(9, Avatares.dibujo(e.getAvatar(), Avatares.iniciales(e.getNombre()), 30, "emp-iniciales"),
                nombre);
        caja.setAlignment(Pos.CENTER_LEFT);
        return caja;
    }

    private static VBox dibujoTipo(Novedad n) {
        TipoNovedad tipo = TipoNovedad.deNombre(n.getTipo());
        Label efecto = new Label(efecto(tipo));
        efecto.getStyleClass().add("emp-tiempo");
        VBox caja = new VBox(1, insignia(tipo == null ? n.getTipo() : tipo.getEtiqueta(),
                sePagaAparte(tipo) ? "nov-pagada" : descuenta(tipo) ? "nov-descuenta" : "nov-otra"), efecto);
        caja.setAlignment(Pos.CENTER);
        return caja;
    }

    /** Incapacidad y vacaciones: fuera del básico, pagadas aparte (NOM-011). Solo explica; la nómina calcula sola. */
    static boolean sePagaAparte(TipoNovedad tipo) {
        return tipo == TipoNovedad.INCAPACIDAD || tipo == TipoNovedad.INCAPACIDAD_LABORAL
                || tipo == TipoNovedad.VACACIONES;
    }

    /** Permiso y falta: impiden trabajar y no se pagan aparte (NOM-004). */
    static boolean descuenta(TipoNovedad tipo) {
        return tipo != null && tipo.impideTrabajar() && !sePagaAparte(tipo);
    }

    static String efecto(TipoNovedad tipo) {
        return sePagaAparte(tipo) ? "se paga aparte" : descuenta(tipo) ? "descuenta el día" : "no descuenta";
    }

    private VBox dibujoHasta(Novedad n, LocalDate hoy) {
        VBox caja = dosLineas(fecha(n.getFechaHasta()), enCurso(n, hoy) ? "en curso hoy" : null);
        caja.setAlignment(Pos.CENTER);
        if (enCurso(n, hoy)) {
            caja.getChildren().get(1).getStyleClass().add("nov-en-curso");
        }
        return caja;
    }

    static boolean enCurso(Novedad n, LocalDate hoy) {
        return !n.getFechaDesde().isAfter(hoy) && !n.getFechaHasta().isBefore(hoy);
    }

    /** Pasa a otro renglón si no cabe; uno muy largo se recorta y se lee completo al pasar el ratón. */
    private static Text dibujoTexto(String texto, TableColumn<?, ?> columna) {
        boolean vacio = texto == null || texto.isBlank();
        boolean largo = !vacio && texto.length() > MOTIVO_A_LA_VISTA;
        Text dibujo = new Text(vacio ? "—" : largo ? texto.substring(0, MOTIVO_A_LA_VISTA).strip() + "…" : texto);
        dibujo.getStyleClass().add(vacio ? "nov-vacio" : "nov-texto");
        dibujo.wrappingWidthProperty().bind(columna.widthProperty().subtract(20));
        if (largo) {
            Tooltip completo = new Tooltip(texto);
            completo.setWrapText(true);
            completo.setMaxWidth(360);
            Tooltip.install(dibujo, completo);
        }
        return dibujo;
    }

    /** Cuenta novedades, no días: una que pasa de un mes a otro sale en los dos. */
    private void mostrarResumenNovedades() {
        long personas = novedades.stream().map(n -> n.getEmpleado().getId()).distinct().count();
        long pagadas = novedades.stream().filter(n -> sePagaAparte(TipoNovedad.deNombre(n.getTipo()))).count();
        long descuentan = novedades.stream().filter(n -> descuenta(TipoNovedad.deNombre(n.getTipo()))).count();
        lblNovTotal.setText(String.valueOf(novedades.size()));
        lblNovPersonas.setText(personas == 1 ? "1 persona" : personas + " personas");
        lblNovPagadas.setText(String.valueOf(pagadas));
        lblNovDescuentan.setText(String.valueOf(descuentan));
        lblNovOtras.setText(String.valueOf(novedades.size() - pagadas - descuentan));
        Visibilidad.mostrar(cajaNovResumen, !novedades.isEmpty());
    }

    private void cargarNovedades() {
        String mes = mesNovedades.getMonth().getDisplayName(TextStyle.FULL, new Locale("es", "CO"));
        lblMesNovedades.setText(mes.substring(0, 1).toUpperCase() + mes.substring(1) + " " + mesNovedades.getYear());
        lblNovVacio.setText("No hay novedades en " + mes + " " + mesNovedades.getYear());
        btnNovEsteMes.getStyleClass().remove("nov-mes-actual");
        if (mesNovedades.equals(YearMonth.now())) {
            btnNovEsteMes.getStyleClass().add("nov-mes-actual");
        }
        try {
            novedades.setAll(novedadService.listarEntre(mesNovedades.atDay(1), mesNovedades.atEndOfMonth()));
            log.debug("Novedades cargadas: {}", novedades.size());
        } catch (Exception e) {
            log.error("No se pudieron cargar las novedades", e);
            novedades.clear();
            lblNovVacio.setText("No se pudieron cargar las novedades");
            mostrarError("Error al cargar", CodigoError.texto(e));
        }
        mostrarResumenNovedades();
    }

    @FXML
    private void handleNovAnterior() {
        mesNovedades = mesNovedades.minusMonths(1);
        cargarNovedades();
    }

    @FXML
    private void handleNovSiguiente() {
        mesNovedades = mesNovedades.plusMonths(1);
        cargarNovedades();
    }

    @FXML
    private void handleNovEsteMes() {
        mesNovedades = YearMonth.now();
        cargarNovedades();
    }

    @FXML
    private void handleNovActualizar() {
        cargarNovedades();
    }

    @FXML
    private void handleNuevaNovedad() {
        abrirModalNovedad(null);
    }

    private void eliminarNovedad(Novedad novedad) {
        Alert confirmar = new Alert(Alert.AlertType.CONFIRMATION,
                "¿Eliminar esta novedad?\n\n" + novedadService.texto(novedad),
                ButtonType.YES, ButtonType.NO);
        confirmar.setHeaderText(null);
        Optional<ButtonType> respuesta = confirmar.showAndWait();
        if (respuesta.isEmpty() || respuesta.get() != ButtonType.YES) {
            return;
        }
        try {
            novedadService.eliminar(novedad.getId());
            cargarNovedades();
        } catch (Exception e) {
            log.error("No se pudo eliminar la novedad {}", novedad.getId(), e);
            mostrarError("No se pudo eliminar", CodigoError.texto(e));
        }
    }

    private void abrirModalNovedad(Novedad novedad) {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/modal-novedad.fxml"));
            loader.setControllerFactory(springContext::getBean);
            Parent root = loader.load();

            ModalNovedadController controller = loader.getController();
            controller.setNovedad(novedad);
            controller.setOnGuardarCallback(this::cargarNovedades);

            Stage stage = new Stage();
            stage.setTitle(novedad == null ? "Nueva novedad" : "Editar novedad");
            stage.initModality(Modality.APPLICATION_MODAL);
            stage.setScene(new Scene(root));
            stage.setResizable(false);
            stage.getScene().getStylesheets().add(getClass().getResource("/css/styles.css").toExternalForm());
            stage.showAndWait();
        } catch (Exception e) {
            log.error("No se pudo abrir el modal de novedad", e);
            mostrarError("Error al abrir la ventana", CodigoError.texto(e));
        }
    }
    
    @FXML private void handleCalAnterior() { calendarioController.handleAnterior(); }
    @FXML private void handleCalEsteMes() { calendarioController.handleEsteMes(); }
    @FXML private void handleCalSiguiente() { calendarioController.handleSiguiente(); }
    @FXML private void handleCalActualizar() { calendarioController.handleActualizar(); }
    @FXML private void handleCalIngresarSemana() { calendarioController.handleIngresarSemana(); }
    @FXML private void handleCalExportar() { calendarioController.handleExportar(); }
    @FXML private void handleCalImportar() { calendarioController.handleImportar(); }
    @FXML private void handleCalBorrarRango() { calendarioController.handleBorrarRango(); }
    
}