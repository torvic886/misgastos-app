package com.misgastos.controller;

import com.misgastos.util.Visibilidad;
import com.misgastos.service.ControlPermisos;
import com.misgastos.model.Ventana;
import com.misgastos.diagnostico.CodigoError;
import com.misgastos.util.CeldaAcciones;
import com.misgastos.util.CeldaFila;
import com.misgastos.model.ClaveParametro;
import com.misgastos.model.ParametroNomina;
import com.misgastos.service.ParametroNominaExcelService;
import com.misgastos.service.ParametroNominaService;
import com.misgastos.util.AvisoExportacion;
import javafx.beans.binding.Bindings;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.control.Tab;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.Tooltip;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.geometry.Pos;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.stage.Modality;
import javafx.stage.Stage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.Month;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;
import com.misgastos.util.Formatos;
import com.misgastos.util.Avisos;
import com.misgastos.util.NombreArchivo;
import java.io.File;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Function;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.Dialog;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.stage.Window;

/**
 * Pantalla Nómina (solo Administrador general). Por ahora solo la pestaña
 * Parámetros.
 */
@Slf4j
@Component
public class NominaController {

	private static final String TODOS = "Todos";
	private static final String VIGENTE = "Vigente hoy";
	private static final String FUTURO = "Futuro";
	private static final String ANTERIOR = "Anterior";
	/** Orden de la lista por tema (DEC-107). */
	private static final List<ClaveParametro> ORDEN = List.of(ClaveParametro.SALARIO_MINIMO,
			ClaveParametro.AUXILIO_TRANSPORTE, ClaveParametro.DIVISOR_HORA, ClaveParametro.JORNADA_SEMANAL_HORAS,
			ClaveParametro.INICIO_JORNADA_NOCTURNA, ClaveParametro.FIN_JORNADA_NOCTURNA,
			ClaveParametro.INICIO_NOCHE_DOMINICAL_FESTIVA, ClaveParametro.EXTRA_DIURNA, ClaveParametro.EXTRA_NOCTURNA,
			ClaveParametro.RECARGO_NOCTURNO, ClaveParametro.RECARGO_DOMINICAL_FESTIVO,
			ClaveParametro.PCT_SALUD_TRABAJADOR, ClaveParametro.PCT_PENSION_TRABAJADOR,
			ClaveParametro.PCT_INCAPACIDAD_COMUN);
	/** Los que cambian por ley cada 1 de enero. */
	private static final List<ClaveParametro> DEL_ANIO = List.of(ClaveParametro.SALARIO_MINIMO,
			ClaveParametro.AUXILIO_TRANSPORTE);
	/** Estado que se ve en la lista; TODOS no filtra. */
	private String estadoElegido = VIGENTE;

	@FXML
	private Label lblAviso;
	/** Subtítulo del encabezado: el texto fijo o el resumen de la fila elegida en la pestaña visible. */
	@FXML
	private Label lblSubtitulo;
	@FXML
	private Tab tabHoras;
    @FXML
    private Tab tabRecibos;
    @FXML
    private RecibosQuincenaController recibosQuincenaController;
    /** Pestaña «Horas cambiadas» (mejora 7). */
    @FXML
    private Tab tabHorasCambiadas;
    @FXML
    private HorasCambiadasController horasCambiadasController;
	@FXML
	private HorasQuincenaController horasQuincenaController;
	/** Pestaña «Estadísticas» (DEC-045): se recalcula cada vez que se abre. */
	@FXML
	private Tab tabEstadisticas;
	@FXML
	private EstadisticasNominaController estadisticasNominaController;
	@FXML
	private ComboBox<String> cmbConcepto;
	@FXML private Button btnParVigentes;
	@FXML private Button btnParFuturos;
	@FXML private Button btnParAnteriores;
	@FXML private Button btnParTodos;
	@FXML private HBox boxAvisoAnio;
	@FXML private Label lblAvisoAnio;
	@FXML private Label lblAvisoAnioDetalle;
	@FXML private Label lblParVacio;
	@FXML private Label lblDetNombre;
	@FXML private Label lblDetValor;
	@FXML private Label lblDetDesde;
	@FXML private Label lblDetUso;
	@FXML private VBox boxDetalle;
	@FXML private VBox boxHistorial;
	@FXML private Button btnValorNuevo;
	@FXML
	private TableView<ParametroNomina> tablaParametros;
	@FXML
	private TableColumn<ParametroNomina, String> colParConcepto;
	@FXML
	private TableColumn<ParametroNomina, String> colParValor;
	@FXML
	private TableColumn<ParametroNomina, String> colParDesde;
	@FXML
	private TableColumn<ParametroNomina, String> colParEstado;
	@FXML
	private TableColumn<ParametroNomina, String> colParNota;
	@FXML
	private TableColumn<ParametroNomina, Void> colParAcciones;

	@Autowired
	private ControlPermisos controlPermisos;
	@FXML
	private MenuItem menuImportarParametros;
	@FXML
	private Button btnNuevoParametro;
	private boolean puedeAdministrar;

	@Autowired
	private ParametroNominaService parametroService;

	@Autowired
	private ApplicationContext springContext;

	/** Todas las filas de la base; la tabla muestra las que pasan el filtro. */
	private List<ParametroNomina> todos = new ArrayList<>();
	private final ObservableList<ParametroNomina> mostrados = FXCollections.observableArrayList();
	/**
	 * Por clave: la fecha_desde de la fila vigente hoy. Se recalcula al cargar, no
	 * se guarda.
	 */
	private final Map<String, LocalDate> vigenteDesde = new HashMap<>();
	private LocalDate hoy = LocalDate.now();
	private final DateTimeFormatter formatoFecha = Formatos.FECHA;

	@FXML
	public void initialize() {
		aplicarPermisos();
		log.debug("Inicializando pantalla de nómina");
		configurarRecargaDePestanas();
		configurarFiltro();
		configurarTabla();
		configurarResumenDeFila();
		configurarDetalle();
		cargar();
	}

	private static final String SUBTITULO = "Parámetros de nómina con fecha de vigencia";
	private final ReadOnlyStringWrapper resumenParametro = new ReadOnlyStringWrapper("");

	/** Cambiar los parámetros de nómina: solo administradores con permiso de Nómina (DEC-075). */
	private void aplicarPermisos() {
		puedeAdministrar = controlPermisos.puedeAdministrar(Ventana.NOMINA);
		menuImportarParametros.setVisible(puedeAdministrar);
		Visibilidad.mostrar(btnNuevoParametro, puedeAdministrar);
		colParAcciones.setVisible(puedeAdministrar);
	}

	/** Al elegir una fila en cualquier pestaña, el subtítulo muestra su resumen; sin fila, el texto de siempre. */
	private void configurarResumenDeFila() {
		tablaParametros.getSelectionModel().selectedItemProperty()
				.addListener((o, a, p) -> resumenParametro.set(p == null ? "" : resumenDe(p)));
		lblSubtitulo.textProperty().bind(Bindings.createStringBinding(() -> {
			String resumen = tabHoras.isSelected() ? horasQuincenaController.resumenSeleccionProperty().get()
					: tabRecibos.isSelected() ? recibosQuincenaController.resumenSeleccionProperty().get()
					: tabHorasCambiadas.isSelected() ? horasCambiadasController.resumenSeleccionProperty().get()
					: resumenParametro.get();
			return resumen == null || resumen.isEmpty() ? SUBTITULO : resumen;
		}, tabHoras.selectedProperty(), tabRecibos.selectedProperty(), tabHorasCambiadas.selectedProperty(),
				horasQuincenaController.resumenSeleccionProperty(), recibosQuincenaController.resumenSeleccionProperty(),
				horasCambiadasController.resumenSeleccionProperty(), resumenParametro));
	}

	/** "Recargo nocturno: 35 · vigente desde 01/01/2026 · Vigente · nota". */
	private String resumenDe(ParametroNomina p) {
		String texto = etiquetaDe(p.getClave()) + ": " + formatearValor(p) + " · vigente desde "
				+ formatoFecha.format(p.getFechaDesde()) + " · " + estadoDe(p);
		return p.getNota() == null || p.getNota().isBlank() ? texto : texto + " · " + p.getNota();
	}

	private void configurarRecargaDePestanas() {
		tabHoras.setOnSelectionChanged(e -> {
			if (tabHoras.isSelected()) {
				horasQuincenaController.recargar();
			}
		});
        tabHorasCambiadas.setOnSelectionChanged(e -> {
            if (tabHorasCambiadas.isSelected()) {
                horasCambiadasController.recargar();
            }
        });
        tabEstadisticas.setOnSelectionChanged(e -> {
            if (tabEstadisticas.isSelected()) {
                estadisticasNominaController.recargar();
            }
        });
        tabRecibos.setOnSelectionChanged(e -> {
            if (tabRecibos.isSelected()) {
                    recibosQuincenaController.recargar();
            }
    });
	}

	private void configurarFiltro() {
		List<String> opciones = new ArrayList<>();
		opciones.add(TODOS);
		for (ClaveParametro c : ClaveParametro.values()) {
			opciones.add(c.getEtiqueta());
		}
		cmbConcepto.setItems(FXCollections.observableArrayList(opciones));
		cmbConcepto.valueProperty().addListener((o, a, b) -> aplicarFiltro());
		cmbConcepto.setValue(TODOS);
	}

	private void configurarTabla() {
		colParConcepto.setCellValueFactory(c -> new SimpleStringProperty(etiquetaDe(c.getValue().getClave())));
		colParConcepto.setCellFactory(c -> new CeldaFila<>((p, celda) -> concepto(p)));
		colParValor.setCellFactory(c -> new CeldaFila<>((p, celda) -> etiqueta(formatearValor(p), "nom-valor")));
		colParEstado.setCellFactory(c -> new CeldaFila<>((p, celda) -> insigniaEstado(p)));
		colParDesde.setComparator(Comparator.comparing(f -> LocalDate.parse(f, formatoFecha)));
		colParNota.setCellFactory(c -> celdaConTextoCompleto());
		colParValor.setCellValueFactory(c -> new SimpleStringProperty(formatearValor(c.getValue())));
		colParDesde
				.setCellValueFactory(c -> new SimpleStringProperty(formatoFecha.format(c.getValue().getFechaDesde())));
		colParEstado.setCellValueFactory(c -> new SimpleStringProperty(estadoDe(c.getValue())));
		colParNota.setCellValueFactory(
				c -> new SimpleStringProperty(c.getValue().getNota() == null ? "" : c.getValue().getNota()));

		colParAcciones.setCellFactory(c -> new CeldaAcciones<>(this::abrirModal));
		tablaParametros.setRowFactory(tv -> {
			TableRow<ParametroNomina> fila = new TableRow<>();
			MenuItem editar = new MenuItem("Editar");
			editar.setOnAction(e -> {
				if (fila.getItem() != null) {
					abrirModal(fila.getItem());
				}
			});
			MenuItem eliminar = new MenuItem("Eliminar");
			eliminar.setOnAction(e -> {
				if (fila.getItem() != null) {
					eliminar(fila.getItem());
				}
			});
			eliminar.getStyleClass().add("menu-peligro");
			MenuItem valorNuevo = new MenuItem("Poner un valor nuevo");
			valorNuevo.setOnAction(e -> {
				if (fila.getItem() != null) {
					abrirValorNuevo(ClaveParametro.deNombre(fila.getItem().getClave()));
				}
			});
			ContextMenu menu = new ContextMenu(editar, valorNuevo, eliminar);
			fila.contextMenuProperty()
					.bind(Bindings.when(fila.emptyProperty().or(Bindings.createBooleanBinding(() -> !puedeAdministrar)))
							.then((ContextMenu) null).otherwise(menu));
			fila.setOnMouseClicked(e -> {
				if (puedeAdministrar && e.getClickCount() == 2 && fila.getItem() != null) {
					abrirModal(fila.getItem());
				}
			});
			return fila;
		});

		tablaParametros.setItems(mostrados);
	}

	private void cargar() {
		try {
			todos = new ArrayList<>(parametroService.listar());
			hoy = LocalDate.now();
			recalcularVigentes();
			actualizarAviso();
			actualizarAvisoAnio();
			aplicarFiltro();
			log.debug("Parámetros de nómina cargados: {}", todos.size());
		} catch (Exception e) {
			log.error("No se pudieron cargar los parámetros de nómina", e);
			mostrarError("Error al cargar", CodigoError.texto(e));
		}
	}

	/**
	 * Por cada clave, la fila vigente hoy es la de fecha_desde más reciente que no
	 * pase de hoy.
	 */
	private void recalcularVigentes() {
		vigenteDesde.clear();
		for (ParametroNomina p : todos) {
			if (!p.getFechaDesde().isAfter(hoy)) {
				vigenteDesde.merge(p.getClave(), p.getFechaDesde(), (a, b) -> a.isAfter(b) ? a : b);
			}
		}
	}

	private void actualizarAviso() {
		List<String> faltan = new ArrayList<>();
		for (ClaveParametro c : ClaveParametro.values()) {
			// La noche dominical es opcional: sin valor se usa 20:30 (DEC-047)
			if (c != ClaveParametro.INICIO_NOCHE_DOMINICAL_FESTIVA && !vigenteDesde.containsKey(c.name())) {
				faltan.add(c.getEtiqueta());
			}
		}
		boolean hayFaltantes = !faltan.isEmpty();
		lblAviso.setText(hayFaltantes ? "⚠ Falta valor vigente hoy: " + String.join(", ", faltan) : "");
		lblAviso.setVisible(hayFaltantes);
		lblAviso.setManaged(hayFaltantes);
	}

	/** Recuerda poner los valores del año nuevo; solo informa y no cambia ningún cálculo. */
	private void actualizarAvisoAnio() {
		int anio = anioPorRevisar(hoy);
		List<String> faltan = DEL_ANIO.stream().filter(this::faltaDelAnio).map(ClaveParametro::getEtiqueta).toList();
		Visibilidad.mostrar(boxAvisoAnio, !faltan.isEmpty());
		lblAvisoAnio.setText("Revisa los valores de " + anio + ".");
		lblAvisoAnioDetalle.setText("Sin valor de " + anio + ": " + String.join(" y ", faltan) + ".");
	}

	/** Desde diciembre se revisa el año siguiente. */
	static int anioPorRevisar(LocalDate hoy) {
		return hoy.getMonth() == Month.DECEMBER ? hoy.getYear() + 1 : hoy.getYear();
	}

	/** Ya tiene un valor vigente, pero ninguno desde el 1 de enero del año que toca revisar. */
	private boolean faltaDelAnio(ClaveParametro c) {
		LocalDate enero = LocalDate.of(anioPorRevisar(hoy), 1, 1);
		return DEL_ANIO.contains(c) && vigenteDesde.containsKey(c.name()) && todos.stream()
				.noneMatch(p -> c.name().equals(p.getClave()) && !p.getFechaDesde().isBefore(enero));
	}

	@FXML
	private void handleParVigentes() {
		elegirEstado(VIGENTE);
	}

	@FXML
	private void handleParFuturos() {
		elegirEstado(FUTURO);
	}

	@FXML
	private void handleParAnteriores() {
		elegirEstado(ANTERIOR);
	}

	@FXML
	private void handleParTodos() {
		elegirEstado(TODOS);
	}

	private void elegirEstado(String estado) {
		estadoElegido = estado;
		aplicarFiltro();
	}

	private void aplicarFiltro() {
		ParametroNomina antes = tablaParametros.getSelectionModel().getSelectedItem();
		String elegido = cmbConcepto.getValue();
		List<ParametroNomina> delConcepto = todos.stream()
				.filter(p -> elegido == null || TODOS.equals(elegido) || etiquetaDe(p.getClave()).equals(elegido))
				.sorted(Comparator.comparingInt((ParametroNomina p) -> posicion(p.getClave()))
						.thenComparing(ParametroNomina::getFechaDesde, Comparator.reverseOrder()))
				.toList();
		mostrados.setAll(delConcepto.stream()
				.filter(p -> TODOS.equals(estadoElegido) || estadoDe(p).equals(estadoElegido)).toList());
		tablaParametros.sort();
		marcarEstado(btnParVigentes, "Vigentes hoy", VIGENTE, delConcepto);
		marcarEstado(btnParFuturos, "Futuros", FUTURO, delConcepto);
		marcarEstado(btnParAnteriores, "Anteriores", ANTERIOR, delConcepto);
		marcarEstado(btnParTodos, TODOS, TODOS, delConcepto);
		lblParVacio.setText(todos.isEmpty() ? "No hay parámetros cargados. Use «Nuevo parámetro»"
				: "No hay valores para este filtro");
		volverAElegir(antes);
	}

	private void marcarEstado(Button boton, String texto, String estado, List<ParametroNomina> filas) {
		long cuantos = filas.stream().filter(p -> TODOS.equals(estado) || estadoDe(p).equals(estado)).count();
		boton.setText(texto + " (" + cuantos + ")");
		boton.getStyleClass().remove("seg-activo");
		if (estado.equals(estadoElegido)) {
			boton.getStyleClass().add("seg-activo");
		}
	}

	/** Conserva la fila elegida; si ya no se ve, otra del mismo concepto. */
	private void volverAElegir(ParametroNomina antes) {
		tablaParametros.getSelectionModel().clearSelection();
		if (antes != null) {
			mostrados.stream().filter(p -> Objects.equals(p.getId(), antes.getId())).findFirst()
					.or(() -> mostrados.stream().filter(p -> p.getClave().equals(antes.getClave())).findFirst())
					.ifPresent(p -> tablaParametros.getSelectionModel().select(p));
		}
	}

	private static int posicion(String nombreClave) {
		int i = ORDEN.indexOf(ClaveParametro.deNombre(nombreClave));
		return i < 0 ? ORDEN.size() : i;
	}

	private void configurarDetalle() {
		tablaParametros.getSelectionModel().selectedItemProperty().addListener((o, a, p) -> mostrarDetalle(p));
		mostrarDetalle(null);
	}

	private void mostrarDetalle(ParametroNomina p) {
		boxDetalle.setVisible(p != null);
		Visibilidad.mostrar(lblDetValor, p != null);
		Visibilidad.mostrar(btnValorNuevo, p != null && puedeAdministrar && ClaveParametro.deNombre(p.getClave()) != null);
		boxHistorial.getChildren().clear();
		if (p == null) {
			lblDetNombre.setText("Detalle");
			lblDetDesde.setText("Elige una fila para ver su historial");
			return;
		}
		lblDetNombre.setText(nombreCorto(p));
		lblDetValor.setText(formatearValor(p));
		lblDetDesde.setText(estadoDe(p) + " · desde el " + formatoFecha.format(p.getFechaDesde()));
		lblDetUso.setText(usoDe(ClaveParametro.deNombre(p.getClave())));
		todos.stream().filter(x -> x.getClave().equals(p.getClave()))
				.sorted(Comparator.comparing(ParametroNomina::getFechaDesde).reversed())
				.forEach(x -> boxHistorial.getChildren().add(filaHistorial(x)));
	}

	private VBox filaHistorial(ParametroNomina p) {
		Region espacio = new Region();
		HBox.setHgrow(espacio, Priority.ALWAYS);
		HBox arriba = new HBox(6, etiqueta(formatearValor(p), "nom-hist-valor"), espacio, insigniaEstado(p));
		arriba.setAlignment(Pos.CENTER_LEFT);
		VBox fila = new VBox(1, arriba,
				etiqueta("Desde el " + formatoFecha.format(p.getFechaDesde()), "nom-tenue"));
		fila.getStyleClass().add("nom-hist-fila");
		return fila;
	}

	private VBox concepto(ParametroNomina p) {
		VBox caja = new VBox(etiqueta(nombreCorto(p), "nom-concepto"),
				etiqueta(temaDe(ClaveParametro.deNombre(p.getClave())), "emp-tiempo"));
		caja.setAlignment(Pos.CENTER_LEFT);
		Tooltip.install(caja, new Tooltip(etiquetaDe(p.getClave())));
		return caja;
	}

	private Label insigniaEstado(ParametroNomina p) {
		String estado = estadoDe(p);
		Label l = etiqueta(estado, "insignia");
		l.getStyleClass().add(VIGENTE.equals(estado) ? "emp-activo"
				: FUTURO.equals(estado) ? "emp-rotativo" : "emp-retirado");
		l.setMinWidth(Region.USE_PREF_SIZE);
		return l;
	}

	private static Label etiqueta(String texto, String clase) {
		Label l = new Label(texto);
		l.getStyleClass().add(clase);
		return l;
	}

	/** Sin la aclaración entre paréntesis, que se lee al pasar el ratón. */
	private String nombreCorto(ParametroNomina p) {
		return etiquetaDe(p.getClave()).replaceAll(" \\(.*\\)$", "");
	}

	private static String temaDe(ClaveParametro c) {
		if (c == null) {
			return "";
		}
		return switch (c) {
		case SALARIO_MINIMO, AUXILIO_TRANSPORTE -> "Valores del año";
		case DIVISOR_HORA, JORNADA_SEMANAL_HORAS, INICIO_JORNADA_NOCTURNA, FIN_JORNADA_NOCTURNA,
				INICIO_NOCHE_DOMINICAL_FESTIVA -> "Jornada";
		case EXTRA_DIURNA, EXTRA_NOCTURNA, RECARGO_NOCTURNO, RECARGO_DOMINICAL_FESTIVO -> "Recargos y extras";
		case PCT_SALUD_TRABAJADOR, PCT_PENSION_TRABAJADOR -> "Descuentos";
		case PCT_INCAPACIDAD_COMUN -> "Incapacidad";
		};
	}

	/** Explica cada valor según lo que hacen hoy ReciboService y HorasQuincenaService. */
	private static String usoDe(ClaveParametro c) {
		if (c == null) {
			return "Este programa no usa este valor.";
		}
		return switch (c) {
		case SALARIO_MINIMO -> "El pago de quienes ganan el salario mínimo, y quién recibe auxilio de transporte.";
		case AUXILIO_TRANSPORTE -> "Se paga a quien gana hasta dos salarios mínimos, según sus días de la quincena.";
		case DIVISOR_HORA -> "El valor de cada hora: el salario del mes dividido entre estas horas.";
		case JORNADA_SEMANAL_HORAS ->
			"Solo informa: no cambia los cálculos. El programa usa las horas de ley que ya trae por fecha.";
		case INICIO_JORNADA_NOCTURNA -> "La hora en que empieza la noche los días que no son domingo ni festivo.";
		case FIN_JORNADA_NOCTURNA -> "La hora en que termina la noche.";
		case INICIO_NOCHE_DOMINICAL_FESTIVA ->
			"La hora en que empieza la noche los domingos y festivos. Si falta, se usa 20:30.";
		case EXTRA_DIURNA -> "Lo que se paga por cada hora extra de día, sobre el valor de la hora.";
		case EXTRA_NOCTURNA -> "Lo que se paga por cada hora extra de noche, sobre el valor de la hora.";
		case RECARGO_NOCTURNO -> "Lo que se suma al valor de la hora cuando se trabaja de noche.";
		case RECARGO_DOMINICAL_FESTIVO -> "Lo que se suma al valor de la hora en domingos y festivos.";
		case PCT_SALUD_TRABAJADOR, PCT_PENSION_TRABAJADOR ->
			"Se descuenta al trabajador en cada recibo, sin contar el auxilio de transporte.";
		case PCT_INCAPACIDAD_COMUN ->
			"La parte del salario que se paga por cada día de incapacidad común. Si falta, se usa 66,67 %.";
		};
	}

	@FXML
	private void handleValorNuevo() {
		ParametroNomina p = tablaParametros.getSelectionModel().getSelectedItem();
		if (p != null) {
			abrirValorNuevo(ClaveParametro.deNombre(p.getClave()));
		}
	}

	private void abrirValorNuevo(ClaveParametro clave) {
		if (clave == null) {
			return;
		}
		LocalDate desde = faltaDelAnio(clave) ? LocalDate.of(anioPorRevisar(hoy), 1, 1) : LocalDate.now();
		String valorHoy = todos.stream()
				.filter(p -> p.getClave().equals(clave.name()) && VIGENTE.equals(estadoDe(p))).findFirst()
				.map(p -> "Hoy vale " + formatearValor(p) + ", desde el " + formatoFecha.format(p.getFechaDesde()))
				.orElse("");
		abrirVentana("Poner un valor nuevo", c -> c.setValorNuevo(clave, valorHoy, desde));
	}

	private String estadoDe(ParametroNomina p) {
		if (p.getFechaDesde().isAfter(hoy)) {
			return FUTURO;
		}
		return p.getFechaDesde().equals(vigenteDesde.get(p.getClave())) ? VIGENTE : ANTERIOR;
	}

	/** Celda de texto que, si no cabe, muestra el texto completo al pasar el mouse. */
	private static TableCell<ParametroNomina, String> celdaConTextoCompleto() {
		return new TableCell<>() {
			@Override
			protected void updateItem(String texto, boolean vacia) {
				super.updateItem(texto, vacia);
				boolean sinTexto = vacia || texto == null || texto.isBlank();
				setText(sinTexto ? null : texto);
				setTooltip(sinTexto ? null : new Tooltip(texto));
			}
		};
	}

	private String etiquetaDe(String nombreClave) {
		ClaveParametro c = ClaveParametro.deNombre(nombreClave);
		return c != null ? c.getEtiqueta() : nombreClave;
	}

	/** Valor con su unidad: 90 %, 19:00 (horas de jornada nocturna) o 42 h. */
	private String formatearValor(ParametroNomina p) {
		ClaveParametro c = ClaveParametro.deNombre(p.getClave());
		int v = p.getValor();
		if (c == null) {
			return String.valueOf(v);
		}
		return switch (c) {
		case INICIO_JORNADA_NOCTURNA, FIN_JORNADA_NOCTURNA -> String.format("%02d:00", v);
		// Minutos desde la medianoche: 1230 se muestra 20:30 (DEC-047)
		case INICIO_NOCHE_DOMINICAL_FESTIVA -> String.format("%02d:%02d", v / 60, v % 60);
		case SALARIO_MINIMO, AUXILIO_TRANSPORTE ->
			"$ " + String.format(Locale.forLanguageTag("es-CO"), "%,d", v);
		case DIVISOR_HORA -> v + " h/mes";
		case JORNADA_SEMANAL_HORAS -> v + " h";
		// Centésimas de %: 6667 se muestra 66,67 % (DEC-019)
		case PCT_INCAPACIDAD_COMUN -> String.format(Locale.forLanguageTag("es-CO"), "%.2f %%", v / 100.0);
		default -> v + " %";
		};
	}

	@FXML
	private void handleNuevoParametro() {
		abrirModal(null);
	}

	@FXML
	private void handleActualizar() {
		cargar();
	}

	@Autowired
    private ParametroNominaExcelService excelService;

    @FXML
    private void handleExportarParametros() {
        Window ventana = tablaParametros.getScene().getWindow();
        File archivo = NombreArchivo.elegir(ventana, "Exportar par\u00e1metros",
                NombreArchivo.armar("Parametros de nomina", LocalDate.now().toString()), "xlsx");
        if (archivo == null) {
            return;
        }
        try {
            int n = excelService.exportar(archivo);
            AvisoExportacion.mostrar(ventana, "Par\u00e1metros exportados",
                    "Todo el historial  \u00b7  " + n + " registros", archivo);
        } catch (Exception e) {
            log.error("No se pudieron exportar los par\u00e1metros", e);
            mostrarError("No se pudo exportar", CodigoError.texto(e));
        }
    }

    @FXML
    private void handleImportarParametros() {
        Window ventana = tablaParametros.getScene().getWindow();
        FileChooser selector = new FileChooser();
        selector.setTitle("Importar par\u00e1metros");
        selector.getExtensionFilters().add(
                new FileChooser.ExtensionFilter("Libro de Excel (*.xlsx)", "*.xlsx"));
        File archivo = selector.showOpenDialog(ventana);
        if (archivo == null) {
            return;
        }
        try {
            var revision = excelService.revisar(archivo);
            if (!revision.errores().isEmpty()) {
                mostrarError("No se import\u00f3 nada", revision.errores().stream().limit(10)
                        .collect(Collectors.joining("\n")));
                return;
            }
            long nuevos = revision.filas().stream().filter(f -> f.estado().equals("Nuevo")).count();
            long distintos = revision.filas().stream().filter(f -> f.estado().equals("Distinto")).count();

            TableView<ParametroNominaExcelService.Fila> tabla = new TableView<>(
                    FXCollections.observableArrayList(revision.filas()));
            columna(tabla, "Concepto", 280, f -> etiquetaDe(f.dato().getClave()));
            columna(tabla, "Vigente desde", 100, f -> formatoFecha.format(f.dato().getFechaDesde()));
            columna(tabla, "En el archivo", 100, f -> formatearValor(f.dato()));
            columna(tabla, "Actual", 100, f -> f.actual() == null ? "" : formatearValor(f.actual()));
            columna(tabla, "Resultado", 80, f -> f.estado());
            tabla.setPrefSize(680, 340);

            Dialog<ButtonType> dialogo = new Dialog<>();
            dialogo.setTitle("Revisar antes de importar");
            dialogo.initOwner(ventana);
            dialogo.getDialogPane().getStylesheets().add(getClass().getResource("/css/styles.css").toExternalForm());
            dialogo.getDialogPane().setContent(new VBox(10,
                    new Label(nuevos + " nuevos  \u00b7  " + distintos + " distintos  \u00b7  "
                            + (revision.filas().size() - nuevos - distintos) + " iguales"),
                    tabla));
            ButtonType todo = new ButtonType("Importar y reemplazar", ButtonBar.ButtonData.OTHER);
            ButtonType soloNuevos = new ButtonType("Importar solo nuevos",
                    ButtonBar.ButtonData.OTHER);
            ButtonType cancelar = new ButtonType("Cancelar", ButtonBar.ButtonData.CANCEL_CLOSE);
            dialogo.getDialogPane().getButtonTypes().add(cancelar);
            if (distintos > 0) {
                dialogo.getDialogPane().getButtonTypes().add(todo);
            }
            if (nuevos > 0) {
                dialogo.getDialogPane().getButtonTypes().add(soloNuevos);
            }
            ButtonType respuesta = dialogo.showAndWait().orElse(cancelar);
            if (respuesta != todo && respuesta != soloNuevos) {
                return;
            }
            int cambios = excelService.importar(revision.filas(), respuesta == todo);
            cargar();
            Avisos.mostrar(Alert.AlertType.INFORMATION, "Importaci\u00f3n terminada",
                    cambios + " registros guardados");
        } catch (Exception e) {
            log.error("No se pudieron importar los par\u00e1metros", e);
            mostrarError("No se pudo importar", CodigoError.texto(e));
        }
    }

    private static <T> void columna(TableView<T> tabla, String titulo, double ancho,
            Function<T, String> valor) {
        TableColumn<T, String> c = new TableColumn<>(titulo);
        c.setPrefWidth(ancho);
        c.setCellValueFactory(d -> new SimpleStringProperty(valor.apply(d.getValue())));
        tabla.getColumns().add(c);
    }

    private void eliminar(ParametroNomina p) {
		Alert confirmar = new Alert(Alert.AlertType.CONFIRMATION, "¿Eliminar el valor " + formatearValor(p) + " de «"
				+ etiquetaDe(p.getClave()) + "» vigente desde el " + formatoFecha.format(p.getFechaDesde()) + "?",
				ButtonType.YES, ButtonType.NO);
		confirmar.setHeaderText(null);
		Optional<ButtonType> respuesta = confirmar.showAndWait();
		if (respuesta.isEmpty() || respuesta.get() != ButtonType.YES) {
			return;
		}
		try {
			parametroService.eliminar(p.getId());
			cargar();
		} catch (Exception e) {
			log.error("No se pudo eliminar el parámetro de nómina {}", p.getId(), e);
			mostrarError("No se pudo eliminar", CodigoError.texto(e));
		}
	}

	private void abrirModal(ParametroNomina parametro) {
		abrirVentana(parametro == null ? "Nuevo parámetro" : "Editar parámetro", c -> c.setParametro(parametro));
	}

	private void abrirVentana(String titulo, Consumer<ModalParametroNominaController> preparar) {
		try {
			FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/modal-parametro-nomina.fxml"));
			loader.setControllerFactory(springContext::getBean);
			Parent root = loader.load();

			ModalParametroNominaController controller = loader.getController();
			preparar.accept(controller);
			controller.setOnGuardarCallback(this::cargar);

			Stage stage = new Stage();
			stage.setTitle(titulo);
			stage.initModality(Modality.APPLICATION_MODAL);
			stage.setScene(new Scene(root));
			stage.setResizable(false);
			stage.getScene().getStylesheets().add(getClass().getResource("/css/styles.css").toExternalForm());
			stage.showAndWait();
		} catch (Exception e) {
			log.error("No se pudo abrir el modal de parámetro de nómina", e);
			mostrarError("Error al abrir la ventana", CodigoError.texto(e));
		}
	}

	private void mostrarError(String titulo, String mensaje) {
		Avisos.mostrar(Alert.AlertType.ERROR, titulo, mensaje == null ? "Error inesperado" : mensaje);
	}
}