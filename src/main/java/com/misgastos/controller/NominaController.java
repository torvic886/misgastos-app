package com.misgastos.controller;

import com.misgastos.diagnostico.CodigoError;
import com.misgastos.util.Iconos;
import com.misgastos.model.ClaveParametro;
import com.misgastos.model.ParametroNomina;
import com.misgastos.service.ParametroNominaService;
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
import javafx.scene.layout.HBox;
import javafx.stage.Modality;
import javafx.stage.Stage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import com.misgastos.util.Formatos;
import com.misgastos.util.Avisos;
import java.util.Locale;

/**
 * Pantalla Nómina (solo Administrador general). Por ahora solo la pestaña
 * Parámetros.
 */
@Slf4j
@Component
public class NominaController {

	private static final String TODOS = "Todos";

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
		log.debug("Inicializando pantalla de nómina");
		configurarRecargaDePestanas();
		configurarFiltro();
		configurarTabla();
		configurarResumenDeFila();
		cargar();
	}

	private static final String SUBTITULO = "Parámetros de nómina con fecha de vigencia";
	private final ReadOnlyStringWrapper resumenParametro = new ReadOnlyStringWrapper("");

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
		colParConcepto.setCellFactory(c -> celdaConTextoCompleto());
		colParNota.setCellFactory(c -> celdaConTextoCompleto());
		colParValor.setCellValueFactory(c -> new SimpleStringProperty(formatearValor(c.getValue())));
		colParDesde
				.setCellValueFactory(c -> new SimpleStringProperty(formatoFecha.format(c.getValue().getFechaDesde())));
		colParEstado.setCellValueFactory(c -> new SimpleStringProperty(estadoDe(c.getValue())));
		colParNota.setCellValueFactory(
				c -> new SimpleStringProperty(c.getValue().getNota() == null ? "" : c.getValue().getNota()));

		colParAcciones.setCellFactory(column -> new TableCell<ParametroNomina, Void>() {
			private final Button btnEditar = Iconos.boton("editar", "Editar");
			private final Button btnEliminar = Iconos.botonSoloIcono("eliminar", "Eliminar");
			private final HBox contenedor = new HBox(5, btnEditar, btnEliminar);

			{
				btnEditar.getStyleClass().add("secondary-button");
				btnEditar.setStyle("-fx-font-size: 11px; -fx-padding: 5 10;");

				btnEliminar.getStyleClass().add("danger-button");
				btnEliminar.setStyle("-fx-font-size: 11px; -fx-padding: 5 10; "
						+ "-fx-background-color: -danger; -fx-text-fill: white; -icono-color: white;");

				btnEditar.setOnAction(e -> abrirModal(getTableView().getItems().get(getIndex())));
				btnEliminar.setOnAction(e -> eliminar(getTableView().getItems().get(getIndex())));
			}

			@Override
			protected void updateItem(Void item, boolean empty) {
				super.updateItem(item, empty);
				setGraphic(empty ? null : contenedor);
			}
		});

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
			ContextMenu menu = new ContextMenu(editar, eliminar);
			fila.contextMenuProperty()
					.bind(Bindings.when(fila.emptyProperty()).then((ContextMenu) null).otherwise(menu));
			fila.setOnMouseClicked(e -> {
				if (e.getClickCount() == 2 && fila.getItem() != null) {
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

	private void aplicarFiltro() {
		String elegido = cmbConcepto.getValue();
		if (elegido == null || TODOS.equals(elegido)) {
			mostrados.setAll(todos);
		} else {
			mostrados.setAll(
					todos.stream().filter(p -> etiquetaDe(p.getClave()).equals(elegido)).collect(Collectors.toList()));
		}
	}

	private String estadoDe(ParametroNomina p) {
		if (p.getFechaDesde().isAfter(hoy)) {
			return "Futuro";
		}
		return p.getFechaDesde().equals(vigenteDesde.get(p.getClave())) ? "Vigente hoy" : "Anterior";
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
		try {
			FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/modal-parametro-nomina.fxml"));
			loader.setControllerFactory(springContext::getBean);
			Parent root = loader.load();

			ModalParametroNominaController controller = loader.getController();
			controller.setParametro(parametro);
			controller.setOnGuardarCallback(this::cargar);

			Stage stage = new Stage();
			stage.setTitle(parametro == null ? "Nuevo parámetro" : "Editar parámetro");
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