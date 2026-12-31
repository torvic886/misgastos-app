package com.misgastos.controller;

import com.misgastos.util.Visibilidad;
import com.misgastos.service.ControlPermisos;
import com.misgastos.model.Ventana;
import com.misgastos.diagnostico.CodigoError;
import com.misgastos.util.AvisoExportacion;
import com.misgastos.util.NombreArchivo;
import java.io.File;
import java.util.List;
import java.util.Optional;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.HashMap;
import java.util.Map;
import java.util.ArrayList;
import javafx.scene.layout.VBox;
import javafx.scene.control.Dialog;
import com.misgastos.service.ClienteExcelService;
import javafx.beans.property.SimpleObjectProperty;
import com.misgastos.service.ClienteMovimientoService;
import javafx.scene.control.DatePicker;

import com.misgastos.util.CopiarTabla;
import com.misgastos.util.SelectorFecha;
import com.misgastos.util.Toast;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import com.misgastos.model.Cliente;
import com.misgastos.service.ClienteImportService;
import com.misgastos.service.ClienteImportService.VistaPrevia;
import com.misgastos.service.ClienteService;

import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.collections.transformation.SortedList;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.geometry.Insets;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
//import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.SelectionMode;
import javafx.scene.control.TableColumn;
//import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.GridPane;
import javafx.stage.FileChooser;
import javafx.scene.control.ComboBoxBase;
import javafx.scene.control.ContextMenu;
//import javafx.scene.control.DatePicker;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableRow;
//import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import com.misgastos.util.Formatos;
import com.misgastos.util.Iconos;
import java.text.Normalizer;
import javafx.beans.value.ChangeListener;
import javafx.collections.ListChangeListener;
import javafx.geometry.Side;
import javafx.scene.input.MouseEvent;
import java.text.Collator;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Supplier;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Control;
import javafx.scene.layout.HBox;
//import javafx.scene.input.MouseButton;

/**
 * Pantalla Clientes: lista los clientes, permite agregar y editar uno a mano,
 * e importarlos desde un Excel (cédula en la columna A, nombre en la B).
 * Antes de guardar una importación muestra un resumen y pide confirmación.
 */
@Component
public class ClientesController {

	private static final Logger log = LoggerFactory.getLogger(ClientesController.class);

	@FXML private TableView<Cliente> tablaClientes;
	@FXML private TableColumn<Cliente, String> colCedula;
	@FXML private TableColumn<Cliente, String> colNombre;
	@FXML private TextField txtBuscar;
	@FXML private Label lblResumen;
	@FXML private Label lblMovimientos;
	@FXML private ComboBox<String> cmbOrden;
	@FXML private TableColumn<Cliente, String> colTelefono;
	@FXML private TableColumn<Cliente, String> colEtiqueta;
	@FXML private TableColumn<Cliente, String> colCumple;
	@FXML private TableColumn<Cliente, Integer> colBonos;
	@FXML private TableColumn<Cliente, Integer> colParqueaderos;
	@FXML private TableColumn<Cliente, Integer> colBingos;
	@FXML private DatePicker dpDesde;
	@FXML private DatePicker dpHasta;

	@Autowired private ClienteMovimientoService movimientoService;

	@Autowired private ClienteExcelService excelService;

	private String ultimoTituloExport = "Lista de clientes";

	private static final ClienteMovimientoService.Conteo SIN_MOVIMIENTO =
			new ClienteMovimientoService.Conteo(0, 0, 0);
	private Map<String, ClienteMovimientoService.Conteo> conteos = new HashMap<>();


	@Autowired private ClienteImportService importService;
	@Autowired private ClienteService clienteService;
	@Autowired private ControlPermisos controlPermisos;
	@FXML private Button btnImportar;
	@FXML private Button btnEliminar;
	@FXML private Button btnEditar;
	@FXML private Button btnTodos;
	@FXML private Button btnConMovimientos;
	@FXML private Button btnSinMovimientos;
	@FXML private TableColumn<Cliente, Void> colElegir;
	@FXML private TableColumn<Cliente, Void> colAcciones;
	/** Borrar, importar y cambiar gastos ya registrados: solo administradores (DEC-075). */
	private boolean puedeAdministrar;

	private final ObservableList<Cliente> maestro = FXCollections.observableArrayList();
	private FilteredList<Cliente> filtrados;

	private enum FiltroMovimientos { TODOS, CON, SIN }
	private FiltroMovimientos filtroMovimientos = FiltroMovimientos.TODOS;

	@FXML
	public void initialize() {
		aplicarPermisos();
		configurarSeleccionYCopia();
		configurarMenuContextual();
		configurarColumnasDeFila();
		configurarColumnasDatos();
		configurarOrdenYItems();
		configurarEdicionEnCeldas();
		configurarBusqueda();
		configurarFiltroMovimientos();
		configurarColumnasConteos();
		configurarFiltroFechas();
		cargar();
	}

	private void aplicarPermisos() {
		puedeAdministrar = controlPermisos.puedeAdministrar(Ventana.CLIENTES);
		Visibilidad.mostrar(btnImportar, puedeAdministrar);
		Visibilidad.mostrar(btnEliminar, puedeAdministrar);
	}

	private void configurarSeleccionYCopia() {
		tablaClientes.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);
		CopiarTabla.habilitar(tablaClientes, fila -> true, colElegir, colAcciones);
		var elegidos = tablaClientes.getSelectionModel().getSelectedItems();
		btnEditar.disableProperty().bind(Bindings.size(elegidos).isNotEqualTo(1));
		btnEliminar.disableProperty().bind(Bindings.isEmpty(elegidos));
		elegidos.addListener((ListChangeListener<Cliente>) c -> actualizarResumen());
	}

	/** Casilla para elegir (suma o quita la fila de la selección) y tres puntos con el menú del clic derecho. */
	private void configurarColumnasDeFila() {
		colElegir.setCellFactory(c -> new CeldaElegir());
		colAcciones.setCellFactory(c -> new TableCell<>() {
			private final Button btnPuntos = Iconos.botonSoloIcono("puntos", "Más acciones");

			{
				btnPuntos.getStyleClass().add("boton-puntos");
				btnPuntos.setOnAction(e -> getTableRow().getContextMenu().show(btnPuntos, Side.BOTTOM, 0, 0));
			}

			@Override
			protected void updateItem(Void item, boolean empty) {
				super.updateItem(item, empty);
				setGraphic(empty ? null : btnPuntos);
			}
		});
	}

	private final class CeldaElegir extends TableCell<Cliente, Void> {
		private final CheckBox casilla = new CheckBox();
		private final ChangeListener<Boolean> alElegirFila = (o, a, elegida) -> casilla.setSelected(elegida);

		CeldaElegir() {
			casilla.setAccessibleText("Elegir cliente");
			casilla.setOnAction(e -> {
				if (casilla.isSelected()) {
					tablaClientes.getSelectionModel().select(getIndex());
				} else {
					tablaClientes.getSelectionModel().clearSelection(getIndex());
				}
			});
			// El clic es de la casilla: si llega a la tabla, dejaría elegida solo esta fila
			casilla.addEventHandler(MouseEvent.ANY, MouseEvent::consume);
			tableRowProperty().addListener((o, antes, fila) -> {
				if (antes != null) {
					antes.selectedProperty().removeListener(alElegirFila);
				}
				if (fila != null) {
					fila.selectedProperty().addListener(alElegirFila);
					casilla.setSelected(fila.isSelected());
				}
			});
		}

		@Override
		protected void updateItem(Void item, boolean empty) {
			super.updateItem(item, empty);
			setGraphic(empty ? null : casilla);
			if (getTableRow() != null) {
				casilla.setSelected(getTableRow().isSelected());
			}
		}
	}

	/** Clic derecho en cualquier parte de la fila: editar ese cliente o eliminar los seleccionados. */
	private void configurarMenuContextual() {
		tablaClientes.setRowFactory(tv -> {
			TableRow<Cliente> fila = new TableRow<>();
			MenuItem editar = new MenuItem("Editar cliente");
			editar.setOnAction(e -> {
				if (!fila.isEmpty()) {
					abrirFormulario(fila.getItem());
				}
			});
			ContextMenu menu = new ContextMenu(editar);
			if (puedeAdministrar) {
				MenuItem eliminar = new MenuItem("Eliminar");
				eliminar.getStyleClass().add("menu-peligro");
				eliminar.setOnAction(e -> conFilaSeleccionada(fila, this::handleEliminar));
				menu.getItems().addAll(new SeparatorMenuItem(), eliminar);
			}
			fila.contextMenuProperty().bind(Bindings.when(fila.emptyProperty())
					.then((ContextMenu) null).otherwise(menu));
			return fila;
		});
	}

	/** Si la fila no estaba seleccionada, la acción va solo sobre ella. */
	private void conFilaSeleccionada(TableRow<Cliente> fila, Runnable accion) {
		if (fila.isEmpty()) {
			return;
		}
		var seleccion = tablaClientes.getSelectionModel();
		if (!seleccion.getSelectedItems().contains(fila.getItem())) {
			seleccion.clearAndSelect(fila.getIndex());
		}
		accion.run();
	}

	private void configurarColumnasDatos() {
		colCedula.setCellValueFactory(c -> new SimpleStringProperty(formatearCedula(c.getValue().getCedula())));
		colNombre.setCellValueFactory(c -> new SimpleStringProperty(tituloNombre(c.getValue().getNombre())));
		colTelefono.setCellValueFactory(c -> new SimpleStringProperty(
				c.getValue().getTelefono() == null ? "" : c.getValue().getTelefono()));
		colEtiqueta.setCellValueFactory(c -> new SimpleStringProperty(
				c.getValue().getEtiqueta() == null ? "" : c.getValue().getEtiqueta()));
		colCumple.setCellValueFactory(c -> new SimpleStringProperty(
				c.getValue().getCumpleanos() == null ? ""
						: c.getValue().getCumpleanos().format(Formatos.FECHA)));
	}

	private void configurarOrdenYItems() {
		filtrados = new FilteredList<>(maestro, c -> true);
		SortedList<Cliente> ordenados = new SortedList<>(filtrados);
		// Orden por defecto: nombre. El selector cambia el criterio.
		cmbOrden.getItems().addAll("Nombre", "Cédula", "Apellido");
		cmbOrden.getSelectionModel().selectFirst();
		ordenados.setComparator(comparadorPor("Nombre"));
		cmbOrden.valueProperty().addListener((obs, a, n) -> {
			tablaClientes.getSortOrder().clear();
			ordenados.comparatorProperty().unbind();
			ordenados.setComparator(comparadorPor(n));
		});
		// Clic en un encabezado: ordena por esa columna
		tablaClientes.comparatorProperty().addListener((obs, a, n) -> {
			if (n != null) {
				ordenados.comparatorProperty().unbind();
				ordenados.setComparator(n);
			}
		});
		tablaClientes.setItems(ordenados);
		Label vacia = new Label();
		vacia.textProperty().bind(Bindings.when(Bindings.isEmpty(maestro))
				.then("Todavía no hay clientes. Usa «Agregar cliente» o «Importar desde Excel».")
				.otherwise("Ningún cliente coincide con la búsqueda o el filtro."));
		tablaClientes.setPlaceholder(vacia);
	}

	private void configurarBusqueda() {
		txtBuscar.textProperty().addListener((obs, a, b) -> aplicarFiltros());
	}

	private void configurarFiltroMovimientos() {
		btnTodos.setOnAction(e -> filtrarMovimientos(FiltroMovimientos.TODOS));
		btnConMovimientos.setOnAction(e -> filtrarMovimientos(FiltroMovimientos.CON));
		btnSinMovimientos.setOnAction(e -> filtrarMovimientos(FiltroMovimientos.SIN));
		filtrarMovimientos(FiltroMovimientos.TODOS);
	}

	private void filtrarMovimientos(FiltroMovimientos filtro) {
		filtroMovimientos = filtro;
		marcarFiltro(btnTodos, filtro == FiltroMovimientos.TODOS);
		marcarFiltro(btnConMovimientos, filtro == FiltroMovimientos.CON);
		marcarFiltro(btnSinMovimientos, filtro == FiltroMovimientos.SIN);
		aplicarFiltros();
	}

	private static void marcarFiltro(Button boton, boolean activo) {
		boton.getStyleClass().remove("seg-activo");
		if (activo) {
			boton.getStyleClass().add("seg-activo");
		}
	}

	/** Filtra la lista. Lo elegido que deja de verse se quita: nada oculto se edita ni se elimina. */
	private void aplicarFiltros() {
		String texto = paraBuscar(txtBuscar.getText());
		String cedula = texto.replaceAll("[\\s.,]", "");
		List<Cliente> elegidos = List.copyOf(tablaClientes.getSelectionModel().getSelectedItems());
		tablaClientes.getSelectionModel().clearSelection();
		filtrados.setPredicate(c -> coincideMovimiento(c) && (texto.isEmpty()
				|| paraBuscar(c.getNombre()).contains(texto)
				|| (!cedula.isEmpty() && c.getCedula().toLowerCase().contains(cedula))));
		for (Cliente c : elegidos) {
			if (tablaClientes.getItems().contains(c)) {
				tablaClientes.getSelectionModel().select(c);
			}
		}
		actualizarResumen();
	}

	private boolean coincideMovimiento(Cliente c) {
		if (filtroMovimientos == FiltroMovimientos.TODOS) {
			return true;
		}
		ClienteMovimientoService.Conteo n = conteos.getOrDefault(c.getCedula().trim(), SIN_MOVIMIENTO);
		boolean tiene = n.bonos() + n.parqueaderos() + n.bingos() > 0;
		return tiene == (filtroMovimientos == FiltroMovimientos.CON);
	}

	/** Minúsculas, sin tildes y con un solo espacio entre palabras. */
	private static String paraBuscar(String texto) {
		return texto == null ? "" : Normalizer.normalize(texto, Normalizer.Form.NFD)
				.replaceAll("\\p{M}", "").replaceAll("\\s+", " ").trim().toLowerCase();
	}

	private void configurarColumnasConteos() {
		colBonos.setCellValueFactory(c -> new SimpleObjectProperty<>(
				conteos.getOrDefault(c.getValue().getCedula().trim(), SIN_MOVIMIENTO).bonos()));
		colParqueaderos.setCellValueFactory(c -> new SimpleObjectProperty<>(
				conteos.getOrDefault(c.getValue().getCedula().trim(), SIN_MOVIMIENTO).parqueaderos()));
		colBingos.setCellValueFactory(c -> new SimpleObjectProperty<>(
				conteos.getOrDefault(c.getValue().getCedula().trim(), SIN_MOVIMIENTO).bingos()));
		for (TableColumn<Cliente, Integer> col : List.of(colBonos, colParqueaderos, colBingos)) {
			col.setCellFactory(c -> new CeldaConteo());
		}
	}

	/** Los movimientos resaltan y los ceros quedan suaves. */
	private static final class CeldaConteo extends TableCell<Cliente, Integer> {
		@Override
		protected void updateItem(Integer n, boolean empty) {
			super.updateItem(n, empty);
			setText(empty || n == null ? null : n.toString());
			getStyleClass().removeAll("cli-suave", "cli-conteo");
			if (!empty && n != null) {
				getStyleClass().add(n == 0 ? "cli-suave" : "cli-conteo");
			}
		}
	}

	private void configurarFiltroFechas() {
		LocalDate hoy = LocalDate.now();
		dpDesde.setValue(hoy.withDayOfMonth(1));
		dpHasta.setValue(hoy.withDayOfMonth(hoy.lengthOfMonth()));
		SelectorFecha.configurar(dpDesde);
		SelectorFecha.configurar(dpHasta);
		dpDesde.valueProperty().addListener((obs, a, n) -> recalcularConteos());
		dpHasta.valueProperty().addListener((obs, a, n) -> recalcularConteos());
		recalcularConteos();
	}

	/** 41911884 -> 41.911.884 (solo visual; lo guardado no cambia). */
	private static String formatearCedula(String cedula) {
		if (cedula == null || !cedula.matches("\\d+")) {
			return cedula == null ? "" : cedula;
		}
		return new DecimalFormat("#,##0",
				new DecimalFormatSymbols(new Locale("es", "CO")))
				.format(Long.parseLong(cedula));
	}

	/** "daniel  hurtado" -> "Daniel Hurtado" (solo visual; lo guardado no cambia). */
	private static String tituloNombre(String nombre) {
		if (nombre == null || nombre.isBlank()) {
			return "";
		}
		StringBuilder sb = new StringBuilder();
		for (String p : nombre.trim().split("\\s+")) {
			if (sb.length() > 0) {
				sb.append(' ');
			}
			sb.append(Character.toUpperCase(p.charAt(0))).append(p.substring(1).toLowerCase());
		}
		return sb.toString();
	}

	private static String apellidoDe(String nombre) {
		if (nombre == null || nombre.isBlank()) {
			return "";
		}
		String[] p = nombre.trim().split("\\s+");
		return p.length >= 4 ? p[p.length - 2] + " " + p[p.length - 1] : p[p.length - 1];
	}

	private Comparator<Cliente> comparadorPor(String criterio) {
		Collator col = Collator.getInstance(new Locale("es", "CO"));
		if ("Cédula".equals(criterio)) {
			return Comparator
					.comparingInt((Cliente c) -> c.getCedula().length())
					.thenComparing(Cliente::getCedula);
		}
		if ("Apellido".equals(criterio)) {
			return (a, b) -> {
				int r = col.compare(apellidoDe(a.getNombre()), apellidoDe(b.getNombre()));
				return r != 0 ? r : col.compare(a.getNombre(), b.getNombre());
			};
		}
		return (a, b) -> col.compare(a.getNombre().trim(), b.getNombre().trim());
	}

	private void cargar() {
		maestro.setAll(clienteService.listarTodos());
		actualizarResumen();
	}

	/** Cuenta bonos, parqueaderos y bingos por cédula en el rango Desde/Hasta. */
	private void recalcularConteos() {
		LocalDate desde = dpDesde.getValue();
		LocalDate hasta = dpHasta.getValue();
		if (desde == null || hasta == null || desde.isAfter(hasta)) {
			return;
		}
		conteos = movimientoService.contar(desde, hasta);
		aplicarFiltros();
		tablaClientes.refresh();
	}

	// ==================== Exportar a Excel ====================

	private static final String[] COLUMNAS_EXPORT = {"Cédula", "Nombre", "Apellido", "Teléfono",
			"Etiqueta", "Cumpleaños", "Bonos", "Parqueaderos", "Bingos"};

	/** Valor de la columna i de COLUMNAS_EXPORT para un cliente. */
	private Object valorExport(int i, Cliente c) {
		ClienteMovimientoService.Conteo n = conteos.getOrDefault(c.getCedula().trim(), SIN_MOVIMIENTO);
		switch (i) {
		case 0: return formatearCedula(c.getCedula());
		case 1: return tituloNombre(c.getNombre());
		case 2: return tituloNombre(apellidoDe(c.getNombre()));
		case 3: return c.getTelefono() == null ? "" : c.getTelefono();
		case 4: return c.getEtiqueta() == null ? "" : c.getEtiqueta();
		case 5: return c.getCumpleanos() == null ? ""
				: c.getCumpleanos().format(Formatos.FECHA);
		case 6: return n.bonos();
		case 7: return n.parqueaderos();
		default: return n.bingos();
		}
	}

	/** Una línea por columna propia: «Nombre» o «Nombre = valor fijo». */
	private List<String[]> columnasPropias(String texto) {
		List<String[]> r = new ArrayList<>();
		if (texto == null) {
			return r;
		}
		for (String linea : texto.split("\\R")) {
			String l = linea.trim();
			if (l.isEmpty()) {
				continue;
			}
			int eq = l.indexOf('=');
			String nombre = (eq < 0 ? l : l.substring(0, eq)).trim();
			String valor = eq < 0 ? "" : l.substring(eq + 1).trim();
			if (!nombre.isEmpty()) {
				r.add(new String[] {nombre, valor});
			}
		}
		return r;
	}

	private String validarExport(boolean prellenar, CheckBox[] chk, String propias, String filasTxt) {
		int n;
		try {
			n = Integer.parseInt(filasTxt.trim());
		} catch (NumberFormatException e) {
			return "Las filas deben ser un número entero.";
		}
		if (n < 0 || n > 500) {
			return "Las filas deben estar entre 0 y 500.";
		}
		boolean hayLista = false;
		for (CheckBox c : chk) {
			hayLista |= c.isSelected();
		}
		if (!hayLista && columnasPropias(propias).isEmpty()) {
			return "Elige al menos una columna o escribe una propia.";
		}
		if (!prellenar && n == 0) {
			return "Escribe cuántas filas quieres.";
		}
		return null;
	}

	@FXML
	public void handleExportar() {
		Dialog<ButtonType> dialogo = new Dialog<>();
		dialogo.setTitle("Exportar a Excel");
		dialogo.setHeaderText(null);
		dialogo.initOwner(tablaClientes.getScene().getWindow());

		TextField txtTitulo = new TextField(ultimoTituloExport);
		txtTitulo.setPrefWidth(360);

		CheckBox chkPrellenar = new CheckBox("Prellenar con los clientes que se ven en la tabla ("
				+ tablaClientes.getItems().size() + ")");
		chkPrellenar.setSelected(true);
		chkPrellenar.setWrapText(true);
		chkPrellenar.setMaxWidth(380);

		CheckBox[] chk = new CheckBox[COLUMNAS_EXPORT.length];
		GridPane cols = new GridPane();
		cols.setHgap(16);
		cols.setVgap(6);
		for (int i = 0; i < chk.length; i++) {
			chk[i] = new CheckBox(COLUMNAS_EXPORT[i]);
			chk[i].setSelected(i < 2);
			cols.add(chk[i], i % 3, i / 3);
		}

		TextArea txtPropias = new TextArea();
		txtPropias.setPromptText("Una columna por línea. Ejemplos:\nJugador\nMarcador\nValor = 10000");
		txtPropias.setPrefRowCount(5);
		txtPropias.setPrefWidth(360);

		CheckBox chkNumerar = new CheckBox("Numerar las filas (columna #)");
		chkNumerar.setSelected(true);

		Label lblFilas = new Label("Filas en blanco al final:");
		TextField txtFilas = new TextField("0");
		txtFilas.setPrefWidth(70);

		chkPrellenar.selectedProperty().addListener((obs, a, sel) -> {

			lblFilas.setText(sel ? "Filas en blanco al final:" : "Cantidad de filas:");
			txtFilas.setText(sel ? "0" : "30");
		});

		ComboBox<String> cmbOrientacion = new ComboBox<>();
		cmbOrientacion.getItems().addAll("Vertical", "Horizontal");
		cmbOrientacion.setValue("Vertical");

		Label lblError = new Label();
		lblError.setStyle("-fx-text-fill: -danger;");
		lblError.setWrapText(true);
		lblError.setMaxWidth(380);

		HBox filaFilas = new HBox(8, lblFilas, txtFilas);
		filaFilas.setAlignment(Pos.CENTER_LEFT);
		HBox filaOrient = new HBox(8, new Label("Hoja:"), cmbOrientacion);
		filaOrient.setAlignment(Pos.CENTER_LEFT);

		VBox contenido = new VBox(10,
				new Label("Título de la hoja"), txtTitulo,
				chkPrellenar,
				new Label("Columnas de la lista"), cols,
				new Label("Columnas propias (vacías, o con valor fijo: Nombre = valor)"), txtPropias,
				chkNumerar, filaFilas, filaOrient, lblError);
		contenido.setPadding(new Insets(10, 10, 0, 10));

		dialogo.getDialogPane().setContent(contenido);
		dialogo.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
		Button btnOk = (Button) dialogo.getDialogPane().lookupButton(ButtonType.OK);
		btnOk.setText("Exportar");
		((Button) dialogo.getDialogPane().lookupButton(ButtonType.CANCEL)).setText("Cancelar");

		btnOk.addEventFilter(ActionEvent.ACTION, ev -> {
			String error = validarExport(chkPrellenar.isSelected(), chk, txtPropias.getText(), txtFilas.getText());
			if (error != null) {
				lblError.setText(error);
				ev.consume();
			}
		});

		Optional<ButtonType> resp = dialogo.showAndWait();
		if (resp.isEmpty() || resp.get() != ButtonType.OK) {
			return;
		}

		ultimoTituloExport = txtTitulo.getText();


		boolean prellenar = chkPrellenar.isSelected();
		int filasBlanco = Integer.parseInt(txtFilas.getText().trim());
		List<String[]> propias = columnasPropias(txtPropias.getText());

		List<ClienteExcelService.Columna> columnas = new ArrayList<>();
		List<Integer> indices = new ArrayList<>();
		for (int i = 0; i < chk.length; i++) {
			if (chk[i].isSelected()) {
				indices.add(i);
				columnas.add(new ClienteExcelService.Columna(COLUMNAS_EXPORT[i], i >= 4));
			}
		}
		for (String[] p : propias) {
			columnas.add(new ClienteExcelService.Columna(p[0], false));
		}

		List<List<Object>> filas = new ArrayList<>();
		if (prellenar) {
			for (Cliente c : new ArrayList<>(tablaClientes.getItems())) {
				List<Object> f = new ArrayList<>();
				for (int idx : indices) {
					f.add(valorExport(idx, c));
				}
				for (String[] p : propias) {
					f.add(p[1]);
				}
				filas.add(f);
			}
		}
		for (int i = 0; i < filasBlanco; i++) {
			List<Object> f = new ArrayList<>();
			for (int k = 0; k < indices.size(); k++) {
                f.add("");
            }
			for (String[] p : propias) {
				f.add(p[1]);
			}
			filas.add(f);
		}

		String subtitulo = "";
		boolean usaConteos = indices.contains(6) || indices.contains(7) || indices.contains(8);
		if (usaConteos && dpDesde.getValue() != null && dpHasta.getValue() != null) {
			DateTimeFormatter fmt = Formatos.FECHA;
			subtitulo = "Del " + dpDesde.getValue().format(fmt) + " al " + dpHasta.getValue().format(fmt);
		}

		String base = NombreArchivo.limpiar(txtTitulo.getText());
		File destino = NombreArchivo.elegir(tablaClientes.getScene().getWindow(), "Guardar Excel",
				base.isEmpty() ? "Lista de clientes" : base, "xlsx");
		if (destino == null) {
			return;
		}
		String ruta = destino.getAbsolutePath();
		if (!ruta.toLowerCase().endsWith(".xlsx")) {
			ruta += ".xlsx";
		}

		try {
			excelService.exportar(txtTitulo.getText(), subtitulo, columnas, filas,
					chkNumerar.isSelected(), 0, "Horizontal".equals(cmbOrientacion.getValue()), ruta);
			AvisoExportacion.mostrar(tablaClientes.getScene().getWindow(), "Lista exportada",
					(base.isEmpty() ? "Lista de clientes" : base) + "  ·  Excel  ·  " + filas.size() + " clientes",
					new File(ruta));
		} catch (Exception e) {
			log.error("No se pudo exportar el Excel de clientes", e);
			mostrar(Alert.AlertType.ERROR, "Exportar a Excel",
					"No se pudo guardar el archivo. Si lo tienes abierto en Excel, ciérralo e intenta de nuevo.", null);
		}
	}

	private void ponerRango(LocalDate desde, LocalDate hasta) {
		LocalDate actual = dpDesde.getValue();
		// Orden que nunca deja Desde > Hasta, ni un instante
		if (actual == null || desde.isAfter(actual)) {
			dpHasta.setValue(hasta);
			dpDesde.setValue(desde);
		} else {
			dpDesde.setValue(desde);
			dpHasta.setValue(hasta);
		}
	}

	private YearMonth mesVisible() {
		return YearMonth.from(dpDesde.getValue() != null ? dpDesde.getValue() : LocalDate.now());
	}

	@FXML private void handleMesAnterior() {
		YearMonth ym = mesVisible().minusMonths(1);
		ponerRango(ym.atDay(1), ym.atEndOfMonth());
	}

	@FXML private void handleMesSiguiente() {
		YearMonth ym = mesVisible().plusMonths(1);
		ponerRango(ym.atDay(1), ym.atEndOfMonth());
	}

	@FXML private void handleEsteMes() {
		YearMonth ym = YearMonth.now();
		ponerRango(ym.atDay(1), ym.atEndOfMonth());
	}

	@FXML private void handleQuincena1() {
		YearMonth ym = mesVisible();
		ponerRango(ym.atDay(1), ym.atDay(15));
	}

	@FXML private void handleQuincena2() {
		YearMonth ym = mesVisible();
		ponerRango(ym.atDay(16), ym.atEndOfMonth());
	}

	private void actualizarResumen() {
		int elegidos = tablaClientes.getSelectionModel().getSelectedItems().size();
		lblResumen.setText(filtrados.size() + " de " + maestro.size() + " cliente(s)"
				+ (elegidos == 0 ? "" : "  ·  " + elegidos + " elegido(s)"));
		int bonos = 0;
		int parqueaderos = 0;
		int bingos = 0;
		for (Cliente c : filtrados) {
			ClienteMovimientoService.Conteo n = conteos.getOrDefault(c.getCedula().trim(), SIN_MOVIMIENTO);
			bonos += n.bonos();
			parqueaderos += n.parqueaderos();
			bingos += n.bingos();
		}
		lblMovimientos.setText("Bonos: " + bonos + "  ·  Parqueaderos: " + parqueaderos + "  ·  Bingos: " + bingos);
	}

	// ==================== Agregar y editar ====================

	@FXML
	public void handleAgregar() {
		log.debug("Abriendo formulario para agregar cliente");
		abrirFormulario(null);
	}

	@FXML
	public void handleEditar() {
		List<Cliente> seleccion = tablaClientes.getSelectionModel().getSelectedItems();
		if (seleccion.size() != 1) {
			log.warn("Editar cliente: hay que seleccionar exactamente uno (seleccionados: {})", seleccion.size());
			mostrar(Alert.AlertType.INFORMATION, "Editar cliente",
					"Selecciona un solo cliente en la tabla.", null);
			return;
		}
		log.debug("Abriendo formulario para editar cliente");
		abrirFormulario(seleccion.get(0));
	}

	/**
	 * Formulario para agregar (existente == null) o editar un cliente.
	 * Al editar solo se cambia el nombre: la cédula es la llave y no se modifica.
	 * Si los datos no son válidos, el formulario sigue abierto mostrando el motivo.
	 */
	private void abrirFormulario(Cliente existente) {
		boolean editando = existente != null;

		Dialog<ButtonType> dialogo = new Dialog<>();
		dialogo.setTitle(editando ? "Editar cliente" : "Agregar cliente");
		dialogo.setHeaderText(null);
		dialogo.initOwner(tablaClientes.getScene().getWindow());

		TextField txtCedulaForm = new TextField(editando ? existente.getCedula() : "");
		txtCedulaForm.setPromptText("Solo números");
		txtCedulaForm.setEditable(!editando);
		txtCedulaForm.setDisable(editando);
		txtCedulaForm.setPrefWidth(280);

		TextField txtNombreForm = new TextField(editando ? existente.getNombre() : "");
		txtNombreForm.setPromptText("Nombre completo");
		txtNombreForm.setPrefWidth(280);

		TextField txtTelefonoForm = new TextField(editando && existente.getTelefono() != null
				? existente.getTelefono() : "");
		txtTelefonoForm.setPromptText("Opcional");
		txtTelefonoForm.setPrefWidth(280);

		ComboBox<String> cmbEtiquetaForm = new ComboBox<>();
		cmbEtiquetaForm.getItems().addAll("Sin etiqueta", "Tipo 1", "Tipo 2", "Tipo 3");
		cmbEtiquetaForm.setValue(editando && existente.getEtiqueta() != null
				? existente.getEtiqueta() : "Sin etiqueta");
		cmbEtiquetaForm.setPrefWidth(280);

		DatePicker dpCumpleForm = new DatePicker();
		SelectorFecha.configurar(dpCumpleForm);
		dpCumpleForm.setValue(editando ? existente.getCumpleanos() : null);
		dpCumpleForm.setPrefWidth(280);


		CheckBox chkCorregirGastos = new CheckBox(
				"Corregir también el nombre en los gastos ya registrados de este cliente");
		chkCorregirGastos.setSelected(puedeAdministrar);
		chkCorregirGastos.setWrapText(true);
		chkCorregirGastos.setMaxWidth(380);

		Label lblError = new Label();
		lblError.setStyle("-fx-text-fill: -danger;");
		lblError.setWrapText(true);
		lblError.setMaxWidth(380);

		GridPane grid = new GridPane();
		grid.setHgap(10);
		grid.setVgap(10);
		grid.setPadding(new Insets(10, 10, 0, 10));
		grid.add(new Label("Cédula"), 0, 0);
		grid.add(txtCedulaForm, 1, 0);
		grid.add(new Label("Nombre"), 0, 1);
		grid.add(txtNombreForm, 1, 1);
		grid.add(new Label("Teléfono"), 0, 2);
		grid.add(txtTelefonoForm, 1, 2);
		grid.add(new Label("Etiqueta"), 0, 3);
		grid.add(cmbEtiquetaForm, 1, 3);
		grid.add(new Label("Cumpleaños"), 0, 4);
		grid.add(dpCumpleForm, 1, 4);
		int fila = 5;
		if (editando) {
			Label nota = new Label("La cédula no se puede cambiar. Si está mal, elimina el cliente y créalo de nuevo.");
			nota.setStyle("-fx-text-fill: -text-muted;");
			nota.setWrapText(true);
			nota.setMaxWidth(380);
			grid.add(nota, 0, fila++, 2, 1);
			if (puedeAdministrar) {
				grid.add(chkCorregirGastos, 0, fila++, 2, 1);
			}
		}
		grid.add(lblError, 0, fila, 2, 1);

		dialogo.getDialogPane().setContent(grid);
		dialogo.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
		Button btnGuardar = (Button) dialogo.getDialogPane().lookupButton(ButtonType.OK);
		btnGuardar.setText("Guardar");
		((Button) dialogo.getDialogPane().lookupButton(ButtonType.CANCEL)).setText("Cancelar");

		// Guarda antes de cerrar; si algo no es válido, el formulario queda abierto
		Runnable[] avisoEdicion = {null};
		btnGuardar.addEventFilter(ActionEvent.ACTION, ev -> {
			try {
				String etiqueta = "Sin etiqueta".equals(cmbEtiquetaForm.getValue())
						? null : cmbEtiquetaForm.getValue();
				if (editando) {
					Datos antes = Datos.de(existente);
					ClienteService.ResultadoEdicion resultado = clienteService.actualizar(
							existente.getCedula(), txtNombreForm.getText(), txtTelefonoForm.getText(),
							etiqueta, dpCumpleForm.getValue(), chkCorregirGastos.isSelected());
					avisoEdicion[0] = () -> avisarEdicion(antes, resultado);
				} else {
					clienteService.crear(txtCedulaForm.getText(), txtNombreForm.getText(),
							txtTelefonoForm.getText(), etiqueta, dpCumpleForm.getValue());
				}
			} catch (IllegalArgumentException ex) {
				lblError.setText(CodigoError.texto(ex));
				ev.consume();
			} catch (Exception ex) {
				log.error("No se pudo guardar el cliente", ex);
				lblError.setText("No se pudo guardar el cliente. Revisa el registro de errores.");
				ev.consume();
			}
		});

		Platform.runLater(() -> (editando ? txtNombreForm : txtCedulaForm).requestFocus());

		Optional<ButtonType> resp = dialogo.showAndWait();
		if (resp.isPresent() && resp.get() == ButtonType.OK) {
			cargar();
			if (editando) {
				avisoEdicion[0].run();
			} else {
				Toast.exito("Cliente agregado", tituloNombre(txtNombreForm.getText()));
			}
		} else {
			log.debug("Formulario de cliente cerrado sin guardar");
		}
	}

	// ==================== Edición en la tabla ====================

	private enum TipoCelda { NOMBRE, TELEFONO, ETIQUETA, CUMPLE }

	private void configurarEdicionEnCeldas() {
		colNombre.setCellFactory(c -> new CeldaEditable(TipoCelda.NOMBRE));
		colTelefono.setCellFactory(c -> new CeldaEditable(TipoCelda.TELEFONO));
		colEtiqueta.setCellFactory(c -> new CeldaEditable(TipoCelda.ETIQUETA));
		colCumple.setCellFactory(c -> new CeldaEditable(TipoCelda.CUMPLE));
	}

	/** Celda que se edita con doble clic. La cédula no se edita. */
	private final class CeldaEditable extends TableCell<Cliente, String> {
		private final TipoCelda tipo;
		private boolean editando = false;

		CeldaEditable(TipoCelda tipo) {
			this.tipo = tipo;
			setOnMouseClicked(ev -> {
				if (ev.getButton() == MouseButton.PRIMARY && ev.getClickCount() == 2 && !isEmpty()) {
					iniciarEdicion();
				}
			});
		}

		@Override
		protected void updateItem(String item, boolean empty) {
			super.updateItem(item, empty);
			if (!editando) {
				setGraphic(null);
				mostrarTexto();
			}
		}

		/** Un dato vacío se ve como «—»; al copiar o exportar sigue vacío. */
		private void mostrarTexto() {
			boolean vacio = !isEmpty() && (getItem() == null || getItem().isEmpty());
			setText(isEmpty() ? null : vacio ? "—" : getItem());
			getStyleClass().remove("cli-suave");
			if (vacio) {
				getStyleClass().add("cli-suave");
			}
		}

		private void iniciarEdicion() {
			Cliente cliente = getTableRow() == null ? null : getTableRow().getItem();
			if (cliente == null || editando) {
				return;
			}
			editando = true;
			boolean[] terminado = {false};

			Control editor;
			Supplier<Object> leer;
			if (tipo == TipoCelda.ETIQUETA) {
				ComboBox<String> cmb = new ComboBox<>();
				cmb.getItems().addAll("Sin etiqueta", "Tipo 1", "Tipo 2", "Tipo 3");
				cmb.setValue(cliente.getEtiqueta() == null ? "Sin etiqueta" : cliente.getEtiqueta());
				cmb.setMaxWidth(Double.MAX_VALUE);
				editor = cmb;
				leer = cmb::getValue;
			} else if (tipo == TipoCelda.CUMPLE) {
				DatePicker dp = new DatePicker(cliente.getCumpleanos());
				SelectorFecha.configurar(dp);
				dp.setMaxWidth(Double.MAX_VALUE);
				editor = dp;
				leer = () -> dp.getConverter().fromString(dp.getEditor().getText());
			} else {
				String actual = tipo == TipoCelda.NOMBRE ? cliente.getNombre() : cliente.getTelefono();
				TextField tf = new TextField(actual == null ? "" : actual);
				editor = tf;
				leer = tf::getText;
			}
			setText(null);
			setGraphic(editor);

			Runnable cerrar = () -> {
				editando = false;
				setGraphic(null);
				mostrarTexto();
			};
			Runnable guardar = () -> {
				if (terminado[0]) {
					return;
				}
				terminado[0] = true;
				Object valor = leer.get();
				cerrar.run();
				Platform.runLater(() -> aplicarCambio(cliente, tipo, valor));
			};

			editor.addEventFilter(KeyEvent.KEY_PRESSED, ke -> {
				if (ke.getCode() == KeyCode.ENTER) {
					ke.consume();
					guardar.run();
				} else if (ke.getCode() == KeyCode.ESCAPE) {
					ke.consume();
					terminado[0] = true;
					cerrar.run();
				}
			});
			if (editor instanceof ComboBox<?> cb) {
				cb.setOnAction(e -> guardar.run());
			}

			Node foco = editor instanceof DatePicker d ? d.getEditor() : editor;
			foco.focusedProperty().addListener((obs, antes, enfocado) -> {
				if (enfocado) {
					return;
				}
				if (editor instanceof ComboBoxBase<?> b && b.isShowing()) {
					return;
				}
				if (tipo == TipoCelda.ETIQUETA) {
					if (!terminado[0]) {
						terminado[0] = true;
						cerrar.run();
					}
				} else {
					guardar.run();
				}
			});
			Platform.runLater(() -> {
				foco.requestFocus();
				if (editor instanceof TextField t) {
					t.selectAll();
				}
				if (editor instanceof ComboBox<?> cb) {
					cb.show();
				}
			});
		}
	}

	/** Lo que se puede editar de un cliente, para poder volver atrás. */
	private record Datos(String cedula, String nombre, String telefono, String etiqueta, LocalDate cumpleanos) {
		static Datos de(Cliente c) {
			return new Datos(c.getCedula(), c.getNombre(), c.getTelefono(), c.getEtiqueta(), c.getCumpleanos());
		}
	}

	private void guardarYAvisar(Cliente c, String nombre, String telefono, String etiqueta,
			LocalDate cumpleanos, boolean corregirGastos) {
		Datos antes = Datos.de(c);
		avisarEdicion(antes, clienteService.actualizar(c.getCedula(), nombre, telefono, etiqueta,
				cumpleanos, corregirGastos));
	}

	/**
	 * Aviso con Deshacer (DEC-101). Si también se corrigieron gastos no se ofrece: podían tener el
	 * nombre escrito de varias formas y no volverían a quedar como estaban.
	 */
	private void avisarEdicion(Datos antes, ClienteService.ResultadoEdicion resultado) {
		Datos despues = Datos.de(resultado.cliente());
		if (resultado.gastosCorregidos() > 0) {
			Toast.exito("Cliente actualizado",
					"Se corrigió el nombre en " + resultado.gastosCorregidos() + " gasto(s) ya registrado(s).");
		} else if (antes.equals(despues)) {
			Toast.exito("Cliente actualizado", tituloNombre(despues.nombre()));
		} else {
			Toast.conAccion("Cliente actualizado", tituloNombre(despues.nombre()), "Deshacer",
					() -> deshacerEdicion(antes, despues));
		}
	}

	/** Devuelve los datos de antes, solo si el cliente sigue como quedó con esa edición. */
	private void deshacerEdicion(Datos antes, Datos despues) {
		try {
			boolean igual = clienteService.listarTodos().stream().map(Datos::de).anyMatch(despues::equals);
			if (!igual) {
				mostrar(Alert.AlertType.INFORMATION, "No se pudo deshacer",
						"El cliente cambió o se eliminó después de esa edición.", null);
				cargar();
				return;
			}
			clienteService.actualizar(antes.cedula(), antes.nombre(), antes.telefono(), antes.etiqueta(),
					antes.cumpleanos(), false);
			recargarYSeleccionar(antes.cedula(), false);
			Toast.exito("Cambio deshecho", tituloNombre(antes.nombre()));
		} catch (Exception e) {
			log.error("No se pudo deshacer la edición del cliente", e);
			mostrar(Alert.AlertType.ERROR, "No se pudo deshacer",
					"El cliente quedó con los datos nuevos.\n\n" + CodigoError.texto(e), null);
		}
	}

	/** Guarda el cambio de una celda editada en la tabla y recarga la lista. */
	private void aplicarCambio(Cliente c, TipoCelda tipo, Object valor) {
		boolean cambioNombre = false;
		try {
			cambioNombre = guardarCambio(c, tipo, valor);
		} catch (IllegalArgumentException ex) {
			mostrar(Alert.AlertType.WARNING, "Editar cliente", CodigoError.texto(ex), null);
		} catch (Exception ex) {
			log.error("No se pudo guardar el cambio del cliente", ex);
			mostrar(Alert.AlertType.ERROR, "Editar cliente",
					"No se pudo guardar el cambio. Revisa el registro de errores.", null);
		}
		recargarYSeleccionar(c.getCedula(), cambioNombre);
	}

	/** Valida y guarda un cambio. Lanza IllegalArgumentException con el mensaje para el usuario. */
	private boolean guardarCambio(Cliente c, TipoCelda tipo, Object valor) {
		if (tipo == TipoCelda.NOMBRE) {
			return guardarNombre(c, (String) valor);
		}
		if (tipo == TipoCelda.TELEFONO) {
			String nuevo = valor == null ? "" : ((String) valor).trim();
			String actual = c.getTelefono() == null ? "" : c.getTelefono();
			if (!nuevo.equals(actual)) {
				guardarYAvisar(c, c.getNombre(), nuevo, c.getEtiqueta(), c.getCumpleanos(), false);
			}
		} else if (tipo == TipoCelda.ETIQUETA) {
			String nueva = "Sin etiqueta".equals(valor) ? null : (String) valor;
			if (!Objects.equals(nueva, c.getEtiqueta())) {
				guardarYAvisar(c, c.getNombre(), c.getTelefono(), nueva, c.getCumpleanos(), false);
			}
		} else {
			LocalDate nueva = (LocalDate) valor;
			if (!Objects.equals(nueva, c.getCumpleanos())) {
				guardarYAvisar(c, c.getNombre(), c.getTelefono(), c.getEtiqueta(), nueva, false);
			}
		}
		return false;
	}

	private void recargarYSeleccionar(String cedula, boolean desplazar) {
		cargar();
		for (Cliente x : tablaClientes.getItems()) {
			if (x.getCedula().equals(cedula)) {
				tablaClientes.getSelectionModel().clearSelection();
				tablaClientes.getSelectionModel().select(x);
				if (desplazar) {
					tablaClientes.scrollTo(x);
				}
				break;
			}
		}
	}

	/** Cambia el nombre; si hay gastos afectados, pide confirmación con la cantidad. */
	private boolean guardarNombre(Cliente c, String texto) {
		String nuevo = texto == null ? "" : texto.replaceAll("\\s+", " ").trim();
		if (nuevo.equals(c.getNombre())) {
			return false;
		}
		int afectados = puedeAdministrar ? clienteService.contarGastosPorCorregir(c.getCedula(), nuevo) : 0;
		if (afectados > 0) {
			Optional<ButtonType> resp = mostrar(Alert.AlertType.CONFIRMATION, "Cambiar nombre",
					"Nombre actual: " + c.getNombre() + "\nNombre nuevo: " + nuevo + "\n\n"
							+ "También se cambiará en " + afectados
							+ " gasto(s) ya registrado(s) (incluye los de la papelera).\n\n¿Continuar?", null);
			if (resp.isEmpty() || resp.get() != ButtonType.OK) {
				return false;
			}
		}
		guardarYAvisar(c, nuevo, c.getTelefono(), c.getEtiqueta(), c.getCumpleanos(), afectados > 0);
		return true;
	}

	// ==================== Importar desde Excel ====================

	@FXML
	public void handleImportar() {
		FileChooser selector = new FileChooser();
		selector.setTitle("Elegir Excel de clientes");
		selector.getExtensionFilters().add(
				new FileChooser.ExtensionFilter("Excel (*.xlsx, *.xls)", "*.xlsx", "*.xls"));
		File archivo = selector.showOpenDialog(tablaClientes.getScene().getWindow());
		if (archivo == null) {
			return;
		}

		VistaPrevia vista;
		try {
			vista = importService.analizar(archivo);
		} catch (Exception e) {
			log.error("No se pudo leer el Excel de clientes: {}", archivo.getName(), e);
			mostrar(Alert.AlertType.ERROR, "No se pudo leer el archivo",
					"Revisa que sea un Excel válido y que no esté abierto en otro programa.\n\n"
							+ CodigoError.texto(e), null);
			return;
		}

		String problemas = String.join("\n", vista.problemas());
		String resumen = "Archivo: " + archivo.getName() + "\n\n"
				+ "Clientes nuevos: " + vista.nuevos().size() + "\n"
				+ "Nombres que se actualizan: " + vista.actualizados().size() + "\n"
				+ "Sin cambios: " + vista.sinCambios() + "\n"
				+ "Filas con problema (no se importan): " + vista.problemas().size();

		if (vista.totalAplicables() == 0) {
			mostrar(Alert.AlertType.INFORMATION, "Nada para guardar",
					resumen + "\n\nNo hay clientes nuevos ni cambios.",
					problemas.isEmpty() ? null : problemas);
			return;
		}

		Optional<ButtonType> resp = mostrar(Alert.AlertType.CONFIRMATION, "Confirmar importación",
				resumen + "\n\nSe guardarán " + vista.totalAplicables() + " cliente(s). ¿Continuar?",
				problemas.isEmpty() ? null : problemas);
		if (resp.isEmpty() || resp.get() != ButtonType.OK) {
			log.info("Importación de clientes cancelada por el usuario");
			return;
		}

		try {
			importService.aplicar(vista);
			log.info("Clientes importados: {} nuevos, {} actualizados, {} con problema",
					vista.nuevos().size(), vista.actualizados().size(), vista.problemas().size());
			cargar();
			mostrar(Alert.AlertType.INFORMATION, "Importación lista",
					"Se guardaron " + vista.totalAplicables() + " cliente(s).", null);
		} catch (Exception e) {
			log.error("No se pudieron guardar los clientes importados", e);
			mostrar(Alert.AlertType.ERROR, "No se pudo guardar",
					"No se guardó ningún cambio.\n\n" + CodigoError.texto(e), null);
		}
	}

	// ==================== Eliminar ====================

	@FXML
	public void handleEliminar() {
		List<Cliente> seleccion = List.copyOf(tablaClientes.getSelectionModel().getSelectedItems());
		if (seleccion.isEmpty()) {
			mostrar(Alert.AlertType.INFORMATION, "Eliminar clientes",
					"Selecciona uno o más clientes en la tabla.", null);
			return;
		}
		Optional<ButtonType> resp = mostrar(Alert.AlertType.CONFIRMATION, "Eliminar clientes",
				"Se eliminarán " + seleccion.size() + " cliente(s) de la lista.\n"
						+ "Los gastos ya registrados no se tocan. ¿Continuar?", null);
		if (resp.isEmpty() || resp.get() != ButtonType.OK) {
			return;
		}
		try {
			clienteService.eliminar(seleccion);
			log.info("Clientes eliminados: {}", seleccion.size());
			cargar();
			boolean uno = seleccion.size() == 1;
			Toast.conAccion(uno ? "Cliente eliminado" : seleccion.size() + " clientes eliminados",
					uno ? tituloNombre(seleccion.get(0).getNombre()) : null, "Deshacer",
					() -> deshacerEliminar(seleccion));
		} catch (Exception e) {
			log.error("No se pudieron eliminar los clientes", e);
			mostrar(Alert.AlertType.ERROR, "No se pudo eliminar",
					"No se eliminó ningún cliente.\n\n" + CodigoError.texto(e), null);
		}
	}

	private void deshacerEliminar(List<Cliente> eliminados) {
		try {
			int restaurados = clienteService.restaurarEliminados(eliminados);
			cargar();
			Toast.exito(restaurados == 1 ? "Cliente restaurado" : restaurados + " clientes restaurados", null);
		} catch (Exception e) {
			log.error("No se pudo deshacer la eliminación de clientes", e);
			mostrar(Alert.AlertType.ERROR, "No se pudo deshacer",
					"Los clientes siguen eliminados.\n\n" + CodigoError.texto(e), null);
		}
	}

	private Optional<ButtonType> mostrar(Alert.AlertType tipo, String titulo, String mensaje, String detalle) {
		Alert alerta = new Alert(tipo);
		alerta.setTitle(titulo);
		alerta.setHeaderText(null);
		alerta.setContentText(mensaje);
		if (detalle != null) {
			TextArea area = new TextArea(detalle);
			area.setEditable(false);
			area.setPrefRowCount(10);
			alerta.getDialogPane().setExpandableContent(area);
			alerta.getDialogPane().setExpanded(true);
		}
		return alerta.showAndWait();
	}
}