package com.misgastos.controller;

import com.misgastos.util.Toast;
import com.misgastos.util.AvisoError;
import com.misgastos.util.Visibilidad;
import com.misgastos.service.ControlPermisos;
import com.misgastos.model.Ventana;
import com.misgastos.diagnostico.CodigoError;
import com.misgastos.util.Iconos;
import javafx.animation.TranslateTransition;
import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Side;
import javafx.scene.Node;
import javafx.scene.Parent;
import lombok.extern.slf4j.Slf4j;
import javafx.scene.control.*;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.stereotype.Component;

import com.misgastos.model.Billetero;
import com.misgastos.service.BilleteroService;
import com.misgastos.service.BilleteroService.Acumulado;
import com.misgastos.util.CopiarTabla;
import com.misgastos.util.SelectorFecha;
import com.misgastos.service.BilleterosImportService;
import java.io.File;
import javafx.stage.FileChooser;
import javafx.scene.control.SelectionMode;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import com.misgastos.util.Formatos;
import com.misgastos.util.Avisos;
import java.util.HashMap;
import java.util.function.Supplier;

@Slf4j
@Component
public class GestionBilleterosController {

	@FXML
	private TableView<Billetero> tablaBilleteros;
	@FXML
	private TableColumn<Billetero, String> colFecha;
	@FXML
	private TableColumn<Billetero, String> colBilletero;
	@FXML
	private TableColumn<Billetero, String> colPremios;
	@FXML
	private TableColumn<Billetero, String> colDiferencia;
	@FXML
	private TableColumn<Billetero, String> colAcumulada;
	@FXML
	private TableColumn<Billetero, String> colPromedio;
	@FXML
	private TableColumn<Billetero, Void> colAcciones;

	@FXML
	private TextField txtBuscar;
	@FXML
	private DatePicker dpFechaDesde;
	@FXML
	private DatePicker dpFechaHasta;

	@FXML
	private Label lblTotalRegistros;
	@FXML
	private Label lblTotalBilletero;
	@FXML
	private Label lblTotalPremios;
	@FXML
	private Label lblDiferenciaNeta;

	@FXML
	private Button btnPorMes;
	@FXML
	private Button btnPorRango;
	@FXML
	private HBox filtroMes;
	@FXML
	private HBox filtroRango;
	@FXML
	private Label lblMes;
	@FXML
	private Button btnEsteMes;
	@FXML
	private Label lblAvisoRango;
	@FXML
	private VBox panelInferior;
	@FXML
	private Button btnNuevo;
	private static final KeyCombination ATAJO_NUEVO =
			new KeyCodeCombination(KeyCode.N, KeyCombination.SHORTCUT_DOWN);
	/** Formulario abierto en el panel inferior; null si está cerrado. */
	private ModalBilleteroController formulario;
	/** true mientras se ponen Desde y Hasta juntas, para buscar una sola vez. */
	private boolean cambiandoFechas;

	@Autowired
	private ControlPermisos controlPermisos;
	@FXML
	private MenuItem opImportarExcel;
	private boolean puedeAdministrar;

	@Autowired
	private BilleteroService billeteroService;
	
    @Autowired
    private BilleterosImportService importService;

	@Autowired
	private ApplicationContext springContext;

	private ObservableList<Billetero> listaBilleteros;
	private ObservableList<Billetero> listaFiltrada;
	private Map<Long, Acumulado> acumulados = new HashMap<>();
	private final DateTimeFormatter dateFormatter = Formatos.FECHA;
	private static final DateTimeFormatter NOMBRE_MES = DateTimeFormatter.ofPattern("MMMM yyyy", new Locale("es", "CO"));
	private final NumberFormat currencyFormat;

	public GestionBilleterosController() {
		// Formato de moneda SIN decimales
		DecimalFormatSymbols symbols = new DecimalFormatSymbols(new Locale("es", "CO"));
		symbols.setGroupingSeparator(',');
		symbols.setDecimalSeparator('.');
		DecimalFormat format = new DecimalFormat("$ #,##0", symbols);
		this.currencyFormat = format;
	}

	@FXML
	public void initialize() {
		aplicarPermisos();
		configurarSelectoresFecha();
		log.debug("Inicializando gestión de billeteros");
		configurarTabla();
		configurarMenuDeFila();
		configurarBusqueda();
		cargarDatos();
		actualizarResumen();
		irAMes(YearMonth.now()); // la pantalla abre en el mes actual
		escucharRangoDeFechas();
		configurarAtajoNuevo();
	}

	/** Ctrl + N abre Nuevo mientras esta pantalla esté a la vista; al salir, el atajo se quita. */
	private void configurarAtajoNuevo() {
		Runnable abrirNuevo = this::handleNuevo;
		btnNuevo.sceneProperty().addListener((obs, anterior, actual) -> {
			if (anterior != null) {
				anterior.getAccelerators().remove(ATAJO_NUEVO, abrirNuevo);
			}
			if (actual != null) {
				actual.getAccelerators().put(ATAJO_NUEVO, abrirNuevo);
			}
		});
	}

	/** Borrar e importar: solo administradores (DEC-075). */
	private void aplicarPermisos() {
		puedeAdministrar = controlPermisos.puedeAdministrar(Ventana.BILLETEROS);
		opImportarExcel.setVisible(puedeAdministrar);
	}

	private void configurarSelectoresFecha() {
		SelectorFecha.configurar(dpFechaDesde);
		SelectorFecha.configurar(dpFechaHasta);
	}

	private void escucharRangoDeFechas() {
		dpFechaDesde.valueProperty().addListener((obs, anterior, nuevo) -> buscarAlCambiarFecha());
		dpFechaHasta.valueProperty().addListener((obs, anterior, nuevo) -> buscarAlCambiarFecha());
	}

	private void configurarTabla() {
		// Columna Fecha
		colFecha.setCellValueFactory(cellData -> {
			LocalDate fecha = cellData.getValue().getFecha();
			return new SimpleStringProperty(fecha.format(dateFormatter));
		});
		colFecha.setCellFactory(column -> new TableCell<Billetero, String>() {
			private final Label enContra = new Label("En contra");

			{
				enContra.getStyleClass().addAll("insignia", "insignia-peligro");
				setContentDisplay(ContentDisplay.RIGHT);
				setGraphicTextGap(8);
			}

			@Override
			protected void updateItem(String fecha, boolean empty) {
				super.updateItem(fecha, empty);
				Billetero registro = empty || getTableRow() == null ? null : getTableRow().getItem();
				boolean negativa = registro != null && registro.getDiferencia() != null
						&& registro.getDiferencia().signum() < 0;
				setText(empty ? null : fecha);
				setGraphic(negativa ? enContra : null);
			}
		});

		// Columna Billetero
		colBilletero.setCellValueFactory(cellData -> {
			BigDecimal valor = cellData.getValue().getBilletero();
			return new SimpleStringProperty(formatearMoneda(valor));
		});
		colBilletero.setStyle("-fx-alignment: CENTER-RIGHT;");

		// Columna Premios
		colPremios.setCellValueFactory(cellData -> {
			BigDecimal valor = cellData.getValue().getPremios();
			return new SimpleStringProperty(formatearMoneda(valor));
		});
		colPremios.setStyle("-fx-alignment: CENTER-RIGHT;");

		// Columna Diferencia con color
		colDiferencia.setCellValueFactory(cellData -> {
			BigDecimal valor = cellData.getValue().getDiferencia();
			return new SimpleStringProperty(formatearMoneda(valor));
		});
		colDiferencia.setCellFactory(column -> new TableCell<Billetero, String>() {
			@Override
			protected void updateItem(String item, boolean empty) {
				super.updateItem(item, empty);

				if (empty || item == null) {
					setText(null);
					setStyle("");
				} else {
					setText(item);

					Billetero billetero = getTableView().getItems().get(getIndex());
					BigDecimal diferencia = billetero.getDiferencia();

					if (diferencia.compareTo(BigDecimal.ZERO) > 0) {
						setStyle("-fx-alignment: CENTER-RIGHT; -fx-text-fill: -success; -fx-font-weight: bold;");
					} else if (diferencia.compareTo(BigDecimal.ZERO) < 0) {
						setStyle("-fx-alignment: CENTER-RIGHT; -fx-text-fill: -danger; -fx-font-weight: bold;");
					} else {
						setStyle("-fx-alignment: CENTER-RIGHT; -fx-text-fill: -text-muted; -fx-font-weight: normal;");
					}
				}
			}
		});

		// Columnas calculadas: diferencia acumulada del mes y promedio por día
		colAcumulada.setCellValueFactory(cellData -> {
			Acumulado a = acumulados.get(cellData.getValue().getId());
			return new SimpleStringProperty(a == null ? "" : formatearMoneda(a.diferenciaAcumulada()));
		});
		colAcumulada.setSortable(false);
		colPromedio.setCellValueFactory(cellData -> {
			Acumulado a = acumulados.get(cellData.getValue().getId());
			return new SimpleStringProperty(a == null ? "" : formatearMoneda(a.promedioDia()));
		});
		colPromedio.setSortable(false);

		tablaBilleteros.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);
		CopiarTabla.habilitar(tablaBilleteros, fila -> true, colAcciones);

		colAcciones.setSortable(false);
		colAcciones.setCellFactory(column -> new TableCell<Billetero, Void>() {
			private final Button btnPuntos = Iconos.botonSoloIcono("puntos", "Más acciones");
			private final ContextMenu menu = crearMenu(() -> getTableRow().getItem());

			{
				btnPuntos.getStyleClass().add("boton-puntos");
				btnPuntos.setOnAction(event -> menu.show(btnPuntos, Side.BOTTOM, 0, 0));
			}

			@Override
			protected void updateItem(Void item, boolean empty) {
				super.updateItem(item, empty);
				setGraphic(empty ? null : btnPuntos);
			}
		});
	}

	/** Clic derecho sobre un registro: lo mismo que sus tres puntos. */
	private void configurarMenuDeFila() {
		tablaBilleteros.setRowFactory(tabla -> {
			TableRow<Billetero> fila = new TableRow<>();
			ContextMenu menu = crearMenu(fila::getItem);
			fila.contextMenuProperty()
					.bind(Bindings.when(fila.emptyProperty()).then((ContextMenu) null).otherwise(menu));
			return fila;
		});
	}

	private ContextMenu crearMenu(Supplier<Billetero> registro) {
		MenuItem editar = new MenuItem("Editar");
		editar.setOnAction(e -> handleEditar(registro.get()));
		ContextMenu menu = new ContextMenu(editar);
		if (puedeAdministrar) {
			MenuItem eliminar = new MenuItem("Eliminar");
			eliminar.getStyleClass().add("menu-peligro");
			eliminar.setOnAction(e -> handleEliminar(registro.get()));
			menu.getItems().addAll(new SeparatorMenuItem(), eliminar);
		}
		return menu;
	}

	private void configurarBusqueda() {
		txtBuscar.textProperty().addListener((observable, oldValue, newValue) -> {
			filtrarDatos();
		});
	}

	private void cargarDatos() {
		try {
			List<Billetero> billeteros = billeteroService.listarTodos();
			acumulados = billeteroService.calcularAcumulados(billeteros);
			listaBilleteros = FXCollections.observableArrayList(billeteros);
			listaFiltrada = FXCollections.observableArrayList(billeteros);
			tablaBilleteros.setItems(listaFiltrada);

			filtrarDatos(); // conserva lo escrito en Buscar

			log.debug("Billeteros cargados: {} registros", billeteros.size());
		} catch (Exception e) {
			mostrarError("Error al cargar datos", CodigoError.texto(e));
			log.error("No se pudieron cargar los billeteros", e);
		}
	}

	private void filtrarDatos() {
		String busqueda = txtBuscar.getText().toLowerCase().trim();

		if (busqueda.isEmpty()) {
			listaFiltrada.setAll(listaBilleteros);
		} else {
			listaFiltrada.clear();
			for (Billetero b : listaBilleteros) {
				String fecha = b.getFecha().format(dateFormatter);
				String billetero = formatearMoneda(b.getBilletero());
				String premios = formatearMoneda(b.getPremios());
				String diferencia = formatearMoneda(b.getDiferencia());

				if (fecha.contains(busqueda) || billetero.toLowerCase().contains(busqueda)
						|| premios.toLowerCase().contains(busqueda) || diferencia.toLowerCase().contains(busqueda)) {
					listaFiltrada.add(b);
				}
			}
		}

		mostrarCantidad();
	}

	private void mostrarCantidad() {
		int cantidad = listaFiltrada.size();
		lblTotalRegistros.setText(cantidad == 1 ? "1 registro" : cantidad + " registros");
	}

	@FXML
	private void handleNuevo() {
		if (formulario != null && formulario.esNuevo()) {
			formulario.enfocar(); // ya está abierto: se conserva lo escrito
			return;
		}
		abrirFormulario(null);
	}

	/** Vuelve a leer los datos sin quitar el mes, el rango ni la búsqueda. */
	@FXML
	private void handleRefresh() {
		handleBuscar();
	}

	/** Todos los registros, sin fechas. */
	@FXML
	private void handleTodo() {
		ponerFechas(null, null);
		handleBuscar();
	}

	@FXML
	private void handlePorMes() {
		LocalDate base = dpFechaDesde.getValue();
		irAMes(base != null ? YearMonth.from(base) : YearMonth.now());
	}

	@FXML
	private void handlePorRango() {
		mostrarFiltro(false);
	}

	private void mostrarFiltro(boolean porMes) {
		Visibilidad.mostrar(filtroMes, porMes);
		Visibilidad.mostrar(filtroRango, !porMes);
		btnPorMes.getStyleClass().remove("seg-activo");
		btnPorRango.getStyleClass().remove("seg-activo");
		(porMes ? btnPorMes : btnPorRango).getStyleClass().add("seg-activo");
	}

	/** Pone las dos fechas de una vez, sin que cada una dispare su propia búsqueda. */
	private void ponerFechas(LocalDate desde, LocalDate hasta) {
		cambiandoFechas = true;
		try {
			dpFechaDesde.setValue(desde);
			dpFechaHasta.setValue(hasta);
		} finally {
			cambiandoFechas = false;
		}
		Visibilidad.mostrar(lblAvisoRango, false);
	}

	/** Busca al cambiar una fecha; si falta una, handleBuscar completa el rango. Si están al revés, lo avisa. */
	private void buscarAlCambiarFecha() {
		if (cambiandoFechas) {
			return;
		}
		LocalDate desde = dpFechaDesde.getValue();
		LocalDate hasta = dpFechaHasta.getValue() != null ? dpFechaHasta.getValue() : LocalDate.now();
		boolean alReves = desde != null && desde.isAfter(hasta);
		Visibilidad.mostrar(lblAvisoRango, alReves);
		if (!alReves) {
			handleBuscar();
		}
	}

	@FXML
	private void handleBuscar() {
		LocalDate fechaInicio = dpFechaDesde.getValue();
		LocalDate fechaFin = dpFechaHasta.getValue();

		if (fechaInicio == null && fechaFin == null) {
			cargarDatos();
			actualizarResumen();
			return;
		}

		if (fechaInicio == null)
			fechaInicio = LocalDate.of(2000, 1, 1);
		if (fechaFin == null)
			fechaFin = LocalDate.now();

		if (fechaInicio.isAfter(fechaFin)) {
			mostrarError("Error de fechas", "La fecha inicial no puede ser mayor a la fecha final");
			return;
		}

		try {
			List<Billetero> resultados = billeteroService.buscarPorRangoFechas(fechaInicio, fechaFin);
			acumulados = billeteroService.calcularAcumulados(resultados);
			listaBilleteros.setAll(resultados);
			listaFiltrada.setAll(resultados);
			tablaBilleteros.setItems(listaFiltrada);

			filtrarDatos(); // conserva lo escrito en Buscar
			actualizarResumenPorFechas(fechaInicio, fechaFin);

		} catch (Exception e) {
			mostrarError("Error al buscar", CodigoError.texto(e));
			log.error("No se pudo buscar billeteros por rango de fechas", e);
		}
	}

	@FXML
	private void handleMesAnterior() {
		moverMes(-1);
	}

	@FXML
	private void handleEsteMes() {
		irAMes(YearMonth.now());
	}

	@FXML
	private void handleMesSiguiente() {
		moverMes(1);
	}

	/**
	 * Mueve el filtro al mes anterior o siguiente al de la fecha "Desde" (o al mes
	 * actual si está vacía).
	 */
	private void moverMes(int meses) {
		LocalDate base = dpFechaDesde.getValue();
		YearMonth actual = base != null ? YearMonth.from(base) : YearMonth.now();
		irAMes(actual.plusMonths(meses));
	}

	/** Pone Desde y Hasta en el mes completo y busca. */
	private void irAMes(YearMonth mes) {
		ponerFechas(mes.atDay(1), mes.atEndOfMonth());
		mostrarFiltro(true);
		String nombre = mes.format(NOMBRE_MES);
		lblMes.setText(nombre.substring(0, 1).toUpperCase() + nombre.substring(1));
		Visibilidad.mostrar(btnEsteMes, !mes.equals(YearMonth.now()));
		log.debug("Billeteros: filtro por mes {}", mes);
		handleBuscar();
	}
	
    @FXML
    private void handleImportarExcel() {
        FileChooser selector = new FileChooser();
        selector.setTitle("Elige el Excel de billeteros (un mes)");
        selector.getExtensionFilters()
                .add(new FileChooser.ExtensionFilter("Excel (*.xlsx, *.xls)", "*.xlsx", "*.xls"));
        File archivo = selector.showOpenDialog(tablaBilleteros.getScene().getWindow());
        if (archivo == null) {
            return;
        }

        BilleterosImportService.VistaPrevia vista;
        try {
            vista = importService.analizar(archivo);
        } catch (Exception e) {
            log.error("No se pudo leer el Excel de billeteros", e);
            mostrarError("No se pudo leer el Excel",
                    "Revisa que el archivo no esté abierto en Excel y que tenga las columnas Fecha, Billeteros y Premios.\n\nMotivo: "
                            + CodigoError.texto(e));
            return;
        }

        String resumen = importService.textoResumen(vista);
        if (vista.nuevos().isEmpty()) {
            mostrarTexto(Alert.AlertType.INFORMATION, "Importar billeteros",
                    "No hay registros nuevos para guardar.", resumen, ButtonType.OK);
            return;
        }

        ButtonType si = new ButtonType("Sí, importar", ButtonBar.ButtonData.OK_DONE);
        ButtonType no = new ButtonType("Cancelar", ButtonBar.ButtonData.CANCEL_CLOSE);
        Optional<ButtonType> respuesta = mostrarTexto(Alert.AlertType.CONFIRMATION, "Importar billeteros",
                "Esto es lo que se va a importar.", resumen, si, no);
        if (respuesta.isEmpty() || respuesta.get() != si) {
            log.debug("Importar billeteros: cancelado por el usuario");
            return;
        }

        try {
            int guardados = importService.aplicar(vista);
            irAMes(YearMonth.from(vista.mes().atDay(1)));
            mostrarInfo("Importación terminada", guardados + " registro(s) creados en "
                    + BilleterosImportService.etiqueta(vista.mes()) + ".");
        } catch (Exception e) {
            log.error("No se pudo guardar la importación de billeteros", e);
            mostrarError("No se pudo importar", "Motivo: " + CodigoError.texto(e));
        }
    }

    private Optional<ButtonType> mostrarTexto(Alert.AlertType tipo, String titulo, String cabecera, String texto,
            ButtonType... botones) {
        Alert alert = new Alert(tipo, "", botones);
        alert.setTitle(titulo);
        alert.setHeaderText(cabecera);
        TextArea area = new TextArea(texto);
        area.setEditable(false);
        area.setWrapText(false);
        area.setPrefRowCount(16);
        area.setPrefColumnCount(70);
        area.setStyle("-fx-font-family: 'Consolas', monospace; -fx-font-size: 12px;");
        alert.getDialogPane().setContent(area);
        alert.getDialogPane().getStylesheets().add(getClass().getResource("/css/styles.css").toExternalForm());
        alert.setResizable(true);
        return alert.showAndWait();
    }

	private void handleEditar(Billetero billetero) {
		abrirFormulario(billetero);
	}

	private void handleEliminar(Billetero billetero) {
		Alert confirmacion = new Alert(Alert.AlertType.CONFIRMATION);
		confirmacion.setTitle("Confirmar eliminación");
		confirmacion.setHeaderText("¿Está seguro de eliminar este registro?");
		confirmacion.setContentText("Fecha: " + billetero.getFecha().format(dateFormatter) + "\nBilletero: "
				+ formatearMoneda(billetero.getBilletero()));

		Optional<ButtonType> resultado = confirmacion.showAndWait();

		if (resultado.isPresent() && resultado.get() == ButtonType.OK) {
			try {
				billeteroService.eliminar(billetero.getId());
				if (formulario != null && formulario.getBilletero() != null
						&& billetero.getId().equals(formulario.getBilletero().getId())) {
					cerrarFormulario(); // se estaba editando el que se acaba de eliminar
				}
				handleBuscar();

				Toast.exito("Registro eliminado", billetero.getFecha().format(dateFormatter) + " · "
						+ formatearMoneda(billetero.getBilletero()));
			} catch (Exception e) {
				mostrarError("Error al eliminar", CodigoError.texto(e));
				log.error("No se pudo eliminar el billetero {}", billetero.getId(), e);
			}
		}
	}

	private void abrirFormulario(Billetero billetero) {
		if (formulario != null && formulario.tieneCambios() && !confirmarDescartar()) {
			return;
		}
		try {
			FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/modal-billetero.fxml"));
			loader.setControllerFactory(springContext::getBean);
			Parent contenido = loader.load();

			formulario = loader.getController();
			formulario.setBilletero(billetero);
			formulario.setOnCerrarCallback(this::cerrarFormulario);
			ModalBilleteroController abierto = formulario;
			formulario.setOnGuardarCallback(() -> registroGuardado(abierto.getBilletero()));

			panelInferior.getChildren().setAll(contenido);
			Visibilidad.mostrar(panelInferior, true);
			animarEntrada(contenido);
			Platform.runLater(() -> {
				abierto.enfocar();
				if (billetero != null) {
					tablaBilleteros.scrollTo(billetero); // la tabla se encoge: el registro sigue a la vista
				}
			});
		} catch (Exception e) {
			mostrarError("Error al abrir el formulario", CodigoError.texto(e));
			log.error("No se pudo abrir el formulario de billetero", e);
		}
	}

	private void animarEntrada(Node contenido) {
		contenido.setTranslateY(24);
		TranslateTransition subir = new TranslateTransition(Duration.millis(160), contenido);
		subir.setToY(0);
		subir.play();
	}

	private void cerrarFormulario() {
		formulario = null;
		panelInferior.getChildren().clear();
		Visibilidad.mostrar(panelInferior, false);
	}

	private void registroGuardado(Billetero guardado) {
		handleBuscar();
		Toast.exito("Registro guardado",
				guardado.getFecha().format(dateFormatter) + " · " + formatearMoneda(guardado.getBilletero()));
	}

	private boolean confirmarDescartar() {
		ButtonType descartar = new ButtonType("Descartar", ButtonBar.ButtonData.OK_DONE);
		ButtonType seguir = new ButtonType("Seguir escribiendo", ButtonBar.ButtonData.CANCEL_CLOSE);
		Alert alerta = new Alert(Alert.AlertType.CONFIRMATION, "Hay datos escritos sin guardar.", descartar, seguir);
		alerta.setTitle("Billeteros");
		alerta.setHeaderText("¿Descartar lo que escribiste?");
		return alerta.showAndWait().filter(b -> b == descartar).isPresent();
	}

	private void actualizarResumen() {
		try {
			Map<String, BigDecimal> totales = billeteroService.obtenerTotales();

			lblTotalBilletero.setText(formatearMoneda(totales.get("billetero")));
			lblTotalPremios.setText(formatearMoneda(totales.get("premios")));

			BigDecimal diferencia = totales.get("diferencia");
			lblDiferenciaNeta.setText(formatearMoneda(diferencia));

			aplicarEstiloDiferencia(lblDiferenciaNeta, diferencia);

		} catch (Exception e) {
			log.error("No se pudo actualizar el resumen de billeteros", e);
			AvisoError.operacion("No se pudieron calcular los totales", e);
		}
	}

	private void actualizarResumenPorFechas(LocalDate inicio, LocalDate fin) {
		try {
			Map<String, BigDecimal> totales = billeteroService.obtenerTotalesPorFechas(inicio, fin);

			lblTotalBilletero.setText(formatearMoneda(totales.get("billetero")));
			lblTotalPremios.setText(formatearMoneda(totales.get("premios")));

			BigDecimal diferencia = totales.get("diferencia");
			lblDiferenciaNeta.setText(formatearMoneda(diferencia));

			aplicarEstiloDiferencia(lblDiferenciaNeta, diferencia);

		} catch (Exception e) {
			log.error("No se pudo actualizar el resumen por fechas {} a {}", inicio, fin, e);
			AvisoError.operacion("No se pudieron calcular los totales", e);
		}
	}

	private void aplicarEstiloDiferencia(Label label, BigDecimal valor) {
		label.getParent().getStyleClass().remove("res-neta-negativa");
		if (valor.signum() < 0) {
			label.getParent().getStyleClass().add("res-neta-negativa");
		}
		if (valor.compareTo(BigDecimal.ZERO) > 0) {
			label.setStyle("-fx-text-fill: -success; -fx-font-weight: bold; -fx-font-size: 18px;");
		} else if (valor.compareTo(BigDecimal.ZERO) < 0) {
			label.setStyle("-fx-text-fill: -danger; -fx-font-weight: bold; -fx-font-size: 18px;");
		} else {
			label.setStyle("-fx-text-fill: -text-muted; -fx-font-weight: normal; -fx-font-size: 18px;");
		}
	}

	private String formatearMoneda(BigDecimal valor) {
		if (valor == null)
			return "$ 0";
		return currencyFormat.format(valor.longValue());
	}

	private void mostrarError(String titulo, String mensaje) {
		Avisos.mostrar(Alert.AlertType.ERROR, titulo, mensaje);
	}

	private void mostrarInfo(String titulo, String mensaje) {
		Avisos.mostrar(Alert.AlertType.INFORMATION, titulo, mensaje);
	}
}