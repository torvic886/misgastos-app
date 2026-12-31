package com.misgastos.controller;

import com.misgastos.util.AvisoError;
import com.misgastos.diagnostico.CodigoError;
import com.misgastos.util.AvisoExportacion;
import com.misgastos.util.NombreArchivo;
import com.misgastos.util.OrdenInformes;
import com.misgastos.util.Toast;
import com.misgastos.util.VistaAmpliada;
import com.misgastos.util.PeriodoInforme;
import com.misgastos.util.PeriodoInforme.Tramo;
import com.misgastos.model.Categoria;
import com.misgastos.model.Gasto;
import com.misgastos.service.CategoriaService;
import com.misgastos.service.ClienteInformeService;
import com.misgastos.service.ClienteInformeService.Orden;
import com.misgastos.service.ClienteInformeService.Resultado;
import com.misgastos.service.ClienteInformeService.Tipo;
import com.misgastos.service.GastoService;
import com.misgastos.service.InformeService;
import com.misgastos.service.diseno.Diseno;
import com.misgastos.util.SelectorFecha;
import com.misgastos.util.SelectorMes;
import com.misgastos.service.ContadoresInformeService;
import com.misgastos.service.InformeGestionService;
import com.misgastos.service.LiquidacionMensualService;
import com.misgastos.service.UtilidadMensualService;
import java.util.ArrayList;
import java.util.prefs.Preferences;
import javafx.animation.Animation;
import javafx.animation.PauseTransition;
import javafx.beans.InvalidationListener;
import javafx.beans.Observable;
import javafx.util.Duration;
import javafx.util.StringConverter;
import java.util.Optional;
import java.util.stream.Stream;
import javafx.geometry.Insets;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.shape.SVGPath;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.scene.layout.VBox;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.stage.Popup;
import com.misgastos.util.ProductoNormalizador;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.io.File;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Objects;
import java.text.NumberFormat;
import java.util.Locale;
import lombok.extern.slf4j.Slf4j;
import com.misgastos.util.Avisos;
import java.math.BigInteger;
import java.util.function.BiConsumer;
import javafx.geometry.Pos;
import javafx.stage.Window;

@Slf4j
@Component
public class InformesController {

	// NUEVO: texto que identifica el informe de parqueaderos y bonos
	private static final String CLAVE_CLIENTES = "Consolidado por cliente";
	private static final String CLAVE_CAT_PROD = "categoría y producto";
	private static final String CLAVE_CONTADORES = "Contadores por rango";
	private static final String CLAVE_CASINO = "Casino Victory";
	private static final String CLAVE_GESTION = "Mensual de Gestión";
	private static final String CLAVE_UTILIDAD = UtilidadMensualService.NOMBRE;
	private static final String CLAVE_LIQUIDACION = LiquidacionMensualService.NOMBRE;
	/** Orden original, elegido por el propietario (DEC-092). El texto completo también da nombre al archivo. */
	private static final List<String> TIPOS = List.of("📊 Informe General Mensual", "📦 Gastos por categoría y producto",
			"👥 Consolidado por cliente", "🏆 Informe Casino Victory Armenia",
			"📈 Informe Mensual de Gestión", "🎰 Contadores por rango",
			"📂 Informe por Categoría", "📦 Informe por Producto",
			"⚖️ Informe Comparativo", "🎯 Dashboard Ejecutivo",
			"📋 Desglose por Subcategorías", "📅 Informe Anual",
			"📆 " + CLAVE_UTILIDAD, "🧾 " + CLAVE_LIQUIDACION);
	/** Más meses harían una tabla imposible de leer; también evita un año mal escrito. */
	private static final int MESES_MAXIMOS = 60;

	@FXML
	private ComboBox<String> cmbTipoInforme;
	@FXML
	private DatePicker dpFechaInicio;
	@FXML
	private DatePicker dpFechaFin;
	@FXML
	private Button btnPeriodoAnterior;
	@FXML
	private Button btnPeriodoActual;
	@FXML
	private Button btnPeriodoSiguiente;
	@FXML
	private ComboBox<Categoria> cmbCategoria;
	@FXML
	private TextField txtProducto;
	@FXML
	private Label lblCategoria;
	@FXML
	private Label lblProducto;

	// Sugerencias del campo Producto
	private ListView<String> listaSugerencias;
	private Popup popupProductos;
	private List<String> productosActivos = List.of();
	private boolean eligiendoProducto = false;
	@FXML
	private TextArea txtPreview;
	@FXML
	private Label lblTotalGastos;
	@FXML
	private Label lblMontoTotal;
	@FXML
	private Label lblCategorias;

	// NUEVO: filtros del informe de parqueaderos y bonos
	@FXML
	private VBox boxFiltrosClientes;
	@FXML
	private ComboBox<String> cmbTipoCliente;
	@FXML
	private ComboBox<String> cmbOrdenCliente;
	@FXML
	private TextField txtBuscarCliente;

	@Autowired
	private GastoService gastoService;
	@Autowired
	private CategoriaService categoriaService;
	@Autowired
	private InformeService informeService;
	@Autowired
	private ClienteInformeService clienteInformeService; // NUEVO
	@Autowired
	private ContadoresInformeService contadoresInformeService;
	@Autowired
	private InformeGestionService informeGestionService;
	@Autowired
	private UtilidadMensualService utilidadMensualService;

	// Periodos de «Utilidad por meses» (DEC-113)
	@FXML
	private VBox cajaTramos;
	@FXML
	private Button btnAnio;
	@FXML
	private Button btnSemestre;
	@FXML
	private Button btnTrimestre;
	@FXML
	private Button btnMisFechas;
	@FXML
	private Label lblTramo;
	@FXML
	private Button btnOrdenar;
	/** Al reordenar, la lista queda un instante sin elegido: eso no es un cambio de informe. */
	private boolean reordenando;

	/** Fechas que tenían los demás informes; vuelven al salir de uno con periodo propio. */
	private PeriodoInforme.Periodo fechasDeLosDemas;
	/** Informe con periodo propio que se está viendo: por meses, la liquidación o null. */
	private String periodoPropio;

	// Mes de la liquidación (DEC-114)
	@Autowired
	private LiquidacionMensualService liquidacionMensualService;
	@FXML
	private HBox cajaFechas;
	@FXML
	private VBox cajaMes;
	@FXML
	private ComboBox<YearMonth> cmbMes;

	private String informeActual = "";

	// Vista previa: «Hoja» (igual al PDF) o «Texto» (DEC-092)
	private static final String CLAVE_VISTA_HOJA = "vistaHoja";
	private static final String ELIGE_CATEGORIA = "Elige una categoría para ver el informe.";
	private static final String ELIGE_PRODUCTO = "Elige un producto para ver el informe.";
	/** Iconos del botón de ampliar: agrandar y volver al tamaño normal (DEC-116). */
	private static final String ICONO_AMPLIAR =
			"M7 14H5v5h5v-2H7v-3zm-2-4h2V7h3V5H5v5zm12 7h-3v2h5v-5h-2v3zM14 5v2h3v3h2V5h-5z";
	private static final String ICONO_REDUCIR =
			"M5 16h3v3h2v-5H5v2zm3-8H5v2h5V5H8v3zm6 11h2v-3h3v-2h-5v5zm2-11V5h-2v5h5V8h-3z";
	@FXML
	private BorderPane raiz;
	@FXML
	private Button btnAmpliar;
	@FXML
	private Tooltip ayudaAmpliar;
	@FXML
	private SVGPath iconoAmpliar;
	/** La vista previa a pantalla completa; null si está en su lugar. */
	private VistaAmpliada ampliada;

	@FXML
	private Button btnHoja;
	@FXML
	private Button btnTexto;
	@FXML
	private ScrollPane scrollHoja;
	@FXML
	private HBox barraTotales;
	@FXML
	private Label lblDescripcion;
	@FXML
	private Label lblTituloGastos;
	@FXML
	private Label lblTituloMonto;
	@FXML
	private Label lblTituloCategorias;
	@FXML
	private Region separadorCategorias;
	@FXML
	private VBox cajaCategorias;
	private boolean prefiereHoja;
	/** Espera un momento tras el último cambio para no generar el informe en cada tecla. */
	private final PauseTransition espera = new PauseTransition(Duration.millis(350));

	@FXML
	public void initialize() {
		configurarTiposInforme();
		configurarFechasPorDefecto();
		cargarCategorias();
		configurarSugerenciasProducto();
		configurarListeners();
		configurarFiltrosClientes(); // NUEVO
		configurarVistaPrevia();
		configurarActualizacionAutomatica();

		log.debug("Módulo de informes cargado");
	}

	private void configurarVistaPrevia() {
		prefiereHoja = leerPreferenciaHoja();
		mostrarVista();
	}

	private boolean leerPreferenciaHoja() {
		try {
			return Preferences.userNodeForPackage(InformesController.class).getBoolean(CLAVE_VISTA_HOJA, true);
		} catch (RuntimeException e) {
			log.debug("No se pudo leer la vista previa preferida", e);
			return true;
		}
	}

	private void guardarPreferenciaHoja() {
		try {
			Preferences.userNodeForPackage(InformesController.class).putBoolean(CLAVE_VISTA_HOJA, prefiereHoja);
		} catch (RuntimeException e) {
			log.debug("No se pudo guardar la vista previa preferida", e);
		}
	}

	/** Cualquier cambio de tipo, fechas o filtros vuelve a generar la vista previa. */
	private void configurarActualizacionAutomatica() {
		espera.setOnFinished(e -> generarVista());
		InvalidationListener cambio = o -> {
			if (!reordenando) {
				espera.playFromStart();
			}
		};
		List.<Observable>of(cmbTipoInforme.valueProperty(), dpFechaInicio.valueProperty(), dpFechaFin.valueProperty(),
				cmbCategoria.valueProperty(), txtProducto.textProperty(), cmbTipoCliente.valueProperty(),
				cmbOrdenCliente.valueProperty(), txtBuscarCliente.textProperty())
				.forEach(o -> o.addListener(cambio));
		espera.playFromStart();
	}

	/** Muestra la vista previa en toda la pantalla, o la devuelve a su lugar (DEC-116). */
	@FXML
	private void handleAmpliar() {
		if (ampliada != null) {
			ampliada.cerrar();
			return;
		}
		ampliada = new VistaAmpliada(raiz, NombreArchivo.limpiar(cmbTipoInforme.getValue()), () -> {
			ampliada = null;
			dibujarBotonAmpliar(false);
		});
		dibujarBotonAmpliar(true);
	}

	private void dibujarBotonAmpliar(boolean grande) {
		String ayuda = grande ? "Volver al tamaño normal (Esc)" : "Ver en toda la pantalla";
		iconoAmpliar.setContent(grande ? ICONO_REDUCIR : ICONO_AMPLIAR);
		ayudaAmpliar.setText(ayuda);
		btnAmpliar.setAccessibleText(ayuda);
	}

	@FXML
	private void handleVerHoja() {
		elegirVista(true);
	}

	@FXML
	private void handleVerTexto() {
		elegirVista(false);
	}

	private void elegirVista(boolean hoja) {
		prefiereHoja = hoja;
		guardarPreferenciaHoja();
		mostrarVista();
	}

	/** Los informes que todavía no tienen hoja se ven en texto. */
	private void mostrarVista() {
		boolean tieneHoja = conHoja();
		boolean hoja = tieneHoja && prefiereHoja;
		btnHoja.setDisable(!tieneHoja);
		marcar(btnHoja, hoja);
		marcar(btnTexto, !hoja);
		mostrar(scrollHoja, hoja);
		mostrar(txtPreview, !hoja);
		mostrar(barraTotales, !hoja);
	}

	private static void marcar(Button boton, boolean activo) {
		boton.getStyleClass().remove("seg-activo");
		if (activo) {
			boton.getStyleClass().add("seg-activo");
		}
	}

	/** Los informes que ya tienen vista «Hoja» (DEC-092, DEC-093). */
	private boolean conHoja() {
		String tipo = cmbTipoInforme.getValue();
		return tipo != null && Stream.of("General Mensual", CLAVE_CAT_PROD, CLAVE_CLIENTES, CLAVE_CASINO, CLAVE_GESTION,
				CLAVE_UTILIDAD, CLAVE_LIQUIDACION)
				.anyMatch(tipo::contains);
	}

	/** Deja la vista previa sin informe y dice qué falta. */
	private void vistaSinInforme(String mensaje) {
		informeActual = "";
		txtPreview.setText(mensaje);
		Label aviso = new Label(mensaje);
		aviso.getStyleClass().add("hoja-aviso");
		aviso.setWrapText(true);
		scrollHoja.setContent(aviso);
		lblTotalGastos.setText("0");
		lblMontoTotal.setText("$ 0");
		lblCategorias.setText("0");
	}

	/** Nombre correcto de cada total de abajo; el tercero se oculta cuando no aporta. */
	private void rotularTotales(String cantidad, String monto, String grupos) {
		lblTituloGastos.setText(cantidad);
		lblTituloMonto.setText(monto);
		lblTituloCategorias.setText(grupos == null ? "" : grupos);
		mostrar(separadorCategorias, grupos != null);
		mostrar(cajaCategorias, grupos != null);
	}

	private void configurarTiposInforme() {
        cmbTipoInforme.getItems().setAll(OrdenInformes.leer(TIPOS));
        cmbTipoInforme.setConverter(new StringConverter<>() {
            @Override
            public String toString(String tipo) {
                return tipo == null ? "" : NombreArchivo.limpiar(tipo);
            }

            @Override
            public String fromString(String texto) {
                return texto;
            }
        });
        cmbTipoInforme.getSelectionModel().selectFirst();
}

	/** Ventana para cambiar el orden de la lista. El informe que se está viendo no cambia (DEC-115). */
	@FXML
	private void handleOrdenar() {
		new DialogoOrdenInformes(btnOrdenar.getScene().getWindow(), new ArrayList<>(cmbTipoInforme.getItems()), TIPOS)
			.pedir().ifPresent(this::cambiarOrden);
	}

	private void cambiarOrden(List<String> orden) {
		try {
			OrdenInformes.guardar(orden, TIPOS);
		} catch (RuntimeException e) {
			log.error("No se pudo guardar el orden de los informes", e);
			mostrarAlerta("Error", "No se pudo guardar el orden: " + CodigoError.texto(e), Alert.AlertType.ERROR);
			return;
		}
		String viendo = cmbTipoInforme.getValue();
		reordenando = true;
		try {
			cmbTipoInforme.getItems().setAll(orden);
			cmbTipoInforme.getSelectionModel().select(viendo);
		} finally {
			reordenando = false;
		}
		Toast.exito("Orden guardado", "Al entrar se abre: " + NombreArchivo.limpiar(orden.get(0)));
	}

	// NUEVO
	private static String descripcion(String tipo) {
		if (tipo == null) {
			return "";
		}
		if (tipo.contains(CLAVE_CAT_PROD)) {
			return "Qué productos se compraron en cada categoría.";
		} else if (tipo.contains(CLAVE_CLIENTES)) {
			return "Bonos y parqueaderos de cada cliente.";
		} else if (tipo.contains(CLAVE_CONTADORES)) {
			return "Lecturas y utilidad de cada máquina.";
		} else if (tipo.contains(CLAVE_CASINO)) {
			return "Utilidad por máquina entre las fechas.";
		} else if (tipo.contains(CLAVE_UTILIDAD)) {
			return "Utilidad de cada máquina, mes por mes.";
		} else if (tipo.contains(CLAVE_LIQUIDACION)) {
			return "Utilidad del mes y lo que se paga por ella. Los valores se cambian en Máquinas › Parámetros.";
		} else if (tipo.contains(CLAVE_GESTION)) {
			return "Utilidad y gastos del mes, en cuatro partes.";
		} else if (tipo.contains("General Mensual")) {
			return "Gasto de cada categoría, mes por mes.";
		} else if (tipo.contains("Subcategorías")) {
			return "Cada categoría, abierta en sus subcategorías.";
		} else if (tipo.contains("Categoría")) {
			return "El detalle de una sola categoría.";
		} else if (tipo.contains("Producto")) {
			return "Cuánto se ha gastado en un producto.";
		} else if (tipo.contains("Comparativo")) {
			return "Compara los gastos de un mes con otro.";
		} else if (tipo.contains("Dashboard")) {
			return "Resumen con lo más importante.";
		}
		return "Los gastos de todo el año de la fecha inicial.";
	}

	private void configurarFiltrosClientes() {
		cmbTipoCliente.getItems().addAll("Todos", "Solo bonos", "Solo parqueaderos");
		cmbTipoCliente.getSelectionModel().selectFirst();
		cmbOrdenCliente.getItems().addAll("Nombre", "Mayor total", "Cédula", "Apellido");
		cmbOrdenCliente.getSelectionModel().selectFirst();
	}

	private void configurarFechasPorDefecto() {
		LocalDate hoy = LocalDate.now();
		SelectorFecha.configurar(dpFechaInicio);
		SelectorFecha.configurar(dpFechaFin);
		dpFechaInicio.setValue(hoy.withDayOfMonth(1));
		dpFechaFin.setValue(hoy);
	}

	private void cargarCategorias() {
		List<Categoria> categorias = categoriaService.listarCategorias();
		cmbCategoria.getItems().clear();
		cmbCategoria.getItems().addAll(categorias);
		cmbCategoria.setPromptText("Todas las categorías");
	}

	private void configurarListeners() {
		// Mostrar/ocultar filtros según el tipo de informe
		cmbTipoInforme.setOnAction(e -> {
			if (!reordenando) {
				actualizarFiltrosVisibles();
			}
		});
		dpFechaInicio.valueProperty().addListener(o -> marcarTramo());
		dpFechaFin.valueProperty().addListener(o -> marcarTramo());
		SelectorMes.configurar(cmbMes, YearMonth.now().minusYears(5), YearMonth.now());
		cmbMes.valueProperty().addListener((o, antes, mes) -> verMes(mes));
		actualizarFiltrosVisibles(); // estado inicial
	}

	private void actualizarFiltrosVisibles() {
		String tipo = cmbTipoInforme.getValue();
		boolean verClientes = tipo != null && tipo.contains(CLAVE_CLIENTES);
		boolean verCategoria = !verClientes && tipo != null && tipo.contains("Categoría");
		boolean verProducto = !verClientes && !verCategoria && tipo != null && tipo.contains("Producto");

		mostrar(lblCategoria, verCategoria);
		mostrar(cmbCategoria, verCategoria);
		mostrar(lblProducto, verProducto);
		mostrar(txtProducto, verProducto);
		mostrar(boxFiltrosClientes, verClientes);

		lblDescripcion.setText(descripcion(tipo));
		mostrarVista();

		// El informe anual se mueve por años; los demás, por meses o por su rango de días
		boolean anual = esAnual();
		btnPeriodoActual.setText(anual ? "Este año" : "Este mes");
		prepararPeriodoPropio();

		if (!verProducto && popupProductos != null) {
			popupProductos.hide();
		}
	}
	
    /** Fin del rango de gastos: la Fecha fin, pero sin pasar del último día del mes de la Fecha inicio. */
    private LocalDate recortarFinAlMes(LocalDate inicio, LocalDate fin) {
        LocalDate finMes = YearMonth.of(inicio.getYear(), inicio.getMonthValue()).atEndOfMonth();
        return fin.isAfter(finMes) ? finMes : fin;
    }

    /** Pregunta los ingresos o gastos extraordinarios del mes. Devuelve null si se cancela. */
    private List<InformeGestionService.Extra> pedirExtras(int anio, int mes, LocalDate gastosDesde,
            LocalDate gastosHasta, String formato) {
    List<InformeGestionService.Extra> sugeridos = informeGestionService.sugeridos(anio, mes, gastosDesde,
                    gastosHasta);
            String[] efectos = {"Suma a la utilidad", "Resta a la utilidad", "Solo informativo"};

            Dialog<ButtonType> dialogo = new Dialog<>();
            dialogo.setTitle("Informe Mensual de Gestión");
            dialogo.setHeaderText(null);
            dialogo.setGraphic(null);
            dialogo.setResizable(true);
            dialogo.getDialogPane().getStylesheets()
                            .add(getClass().getResource("/css/styles.css").toExternalForm());
            dialogo.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
            dialogo.getDialogPane().setPrefWidth(760);

            // ---------- Encabezado ----------
            SVGPath iconoEnc = new SVGPath();
            iconoEnc.setContent("M3.5 18.49l6-6.01 4 4L22 6.92l-1.41-1.41-7.09 7.97-4-4L2 16.99z");
            iconoEnc.getStyleClass().add("icon-white");
            Label circulo = new Label();
            circulo.setGraphic(iconoEnc);
            circulo.getStyleClass().add("icon-circle");

            Label titulo = new Label("Extraordinarios del mes");
            titulo.getStyleClass().add("panel-title");
            Label subtitulo = new Label("Revisa los valores. Déjalos en 0 si no hubo. Usa «Agregar otro» para más filas.");
            subtitulo.getStyleClass().add("panel-subtitle");
            VBox textos = new VBox(2, titulo, subtitulo);
            HBox encabezado = new HBox(10, circulo, textos);
            encabezado.setAlignment(Pos.CENTER_LEFT);
            encabezado.getStyleClass().add("panel-header");

            // ---------- Filas ----------
            GridPane rejilla = new GridPane();
            rejilla.setHgap(10);
            rejilla.setVgap(8);
            rejilla.setPadding(new Insets(4, 4, 4, 0));
            String[] titulos = {"Concepto", "Valor", "Efecto"};
            for (int c = 0; c < 3; c++) {
                    Label etiqueta = new Label(titulos[c]);
                    etiqueta.getStyleClass().add("field-caption");
                    rejilla.add(etiqueta, c, 0);
            }

            List<TextField> conceptos = new ArrayList<>();
            List<TextField> valores = new ArrayList<>();
            List<ComboBox<String>> efectosBox = new ArrayList<>();
            int[] fila = {1};

            BiConsumer<String, BigDecimal> agregarFila = (concepto, valorInicial) -> {
                    TextField txtConcepto = new TextField(concepto == null ? "" : concepto);
                    txtConcepto.setPromptText("Otro extraordinario");
                    txtConcepto.getStyleClass().add("search-field");
                    txtConcepto.setPrefWidth(290);
                    if (concepto != null) {
                            txtConcepto.setEditable(false); // las filas sugeridas tienen concepto fijo
                    }
                    TextField txtValor = new TextField();
                    txtValor.getStyleClass().add("search-field");
                    txtValor.setPrefWidth(170);
                    formatoPesos(txtValor);
                    txtValor.setText(valorInicial.toBigInteger().toString());
                    ComboBox<String> efecto = new ComboBox<>();
                    efecto.getItems().addAll(efectos);
                    efecto.getSelectionModel().selectFirst();
                    efecto.setPrefWidth(180);

                    rejilla.add(txtConcepto, 0, fila[0]);
                    rejilla.add(txtValor, 1, fila[0]);
                    rejilla.add(efecto, 2, fila[0]);

                    // Solo las filas libres se pueden quitar
                    if (concepto == null) {
                            SVGPath cruz = new SVGPath();
                            cruz.setContent("M19 6.41L17.59 5 12 10.59 6.41 5 5 6.41 10.59 12 5 17.59 6.41 19 12 13.41 17.59 19 19 17.59 13.41 12z");
                            cruz.getStyleClass().add("toolbar-icon");
                            Button btnQuitar = new Button();
                            btnQuitar.setGraphic(cruz);
                            btnQuitar.getStyleClass().addAll("toolbar-button", "toolbar-neutral");
                            btnQuitar.setOnAction(ev -> {
                                    rejilla.getChildren().removeAll(txtConcepto, txtValor, efecto, btnQuitar);
                                    conceptos.remove(txtConcepto);
                                    valores.remove(txtValor);
                                    efectosBox.remove(efecto);
                                    log.debug("Informe de gestión: fila extraordinaria quitada del diálogo");
                            });
                            rejilla.add(btnQuitar, 3, fila[0]);
                    }

                    fila[0]++;
                    conceptos.add(txtConcepto);
                    valores.add(txtValor);
                    efectosBox.add(efecto);
            };

            for (InformeGestionService.Extra s : sugeridos) {
                    agregarFila.accept(s.concepto(), s.valor());
            }
            agregarFila.accept(null, BigDecimal.ZERO);
            agregarFila.accept(null, BigDecimal.ZERO);

            ScrollPane scroll = new ScrollPane(rejilla);
            scroll.setFitToWidth(true);
            scroll.setPrefViewportHeight(250);
            scroll.setStyle("-fx-background-color: transparent; -fx-background: transparent;");

            // ---------- Botones (mismo estilo que Buscar y Editar Gastos) ----------
            SVGPath mas = new SVGPath();
            mas.setContent("M19 13h-6v6h-2v-6H5v-2h6V5h2v6h6v2z");
            mas.getStyleClass().add("toolbar-icon");
            Button btnAgregar = new Button("Agregar otro");
            btnAgregar.setGraphic(mas);
            btnAgregar.getStyleClass().addAll("toolbar-button", "toolbar-neutral");
            btnAgregar.setOnAction(e -> agregarFila.accept(null, BigDecimal.ZERO));

            SVGPath iconoCancelar = new SVGPath();
            iconoCancelar.setContent("M19 6.41L17.59 5 12 10.59 6.41 5 5 6.41 10.59 12 5 17.59 6.41 19 12 13.41 17.59 19 19 17.59 13.41 12z");
            iconoCancelar.getStyleClass().add("toolbar-icon");
            Button btnCancelarModal = new Button("Cancelar");
            btnCancelarModal.setGraphic(iconoCancelar);
            btnCancelarModal.getStyleClass().addAll("toolbar-button", "toolbar-neutral");
            btnCancelarModal.setOnAction(e -> dialogo.setResult(ButtonType.CANCEL));

            SVGPath iconoGenerar = new SVGPath();
            iconoGenerar.setContent("M19 9h-4V3H9v6H5l7 7 7-7zM5 18v2h14v-2H5z");
            iconoGenerar.getStyleClass().add("toolbar-icon");
            Button btnGenerarModal = new Button("Generar " + formato);
            btnGenerarModal.setGraphic(iconoGenerar);
            btnGenerarModal.getStyleClass().addAll("toolbar-button", "toolbar-blue");
            btnGenerarModal.setDefaultButton(true);
            btnGenerarModal.setOnAction(e -> dialogo.setResult(ButtonType.OK));

            Region espacio = new Region();
            HBox.setHgrow(espacio, Priority.ALWAYS);
            HBox botones = new HBox(10, btnAgregar, espacio, btnCancelarModal, btnGenerarModal);
            botones.setAlignment(Pos.CENTER_LEFT);

            VBox tarjeta = new VBox(10, encabezado, scroll, botones);
            tarjeta.getStyleClass().add("table-card");
            VBox raiz = new VBox(tarjeta);
            raiz.getStyleClass().addAll("content", "gasto-screen");
            VBox.setVgrow(tarjeta, Priority.ALWAYS);
            dialogo.getDialogPane().setContent(raiz);

            // La barra de botones del diálogo se esconde: se sigue cerrando con la X de la ventana
            Button okOculto = (Button) dialogo.getDialogPane().lookupButton(ButtonType.OK);
            Button cancelOculto = (Button) dialogo.getDialogPane().lookupButton(ButtonType.CANCEL);
            okOculto.setVisible(false);
            okOculto.setManaged(false);
            cancelOculto.setVisible(false);
            cancelOculto.setManaged(false);
            Node barra = dialogo.getDialogPane().lookup(".button-bar");
            if (barra != null) {
                    barra.setVisible(false);
                    barra.setManaged(false);
            }

            Optional<ButtonType> respuesta = dialogo.showAndWait();
            if (respuesta.isEmpty() || respuesta.get() != ButtonType.OK) {
                    return null;
            }

            List<InformeGestionService.Extra> resultado = new ArrayList<>();
            for (int i = 0; i < conceptos.size(); i++) {
                    BigDecimal valor = leerValorEntero(valores.get(i).getText());
                    int pos = efectosBox.get(i).getSelectionModel().getSelectedIndex();
                    InformeGestionService.Tipo tipo = pos == 1 ? InformeGestionService.Tipo.RESTA
                                    : pos == 2 ? InformeGestionService.Tipo.INFORMATIVO
                                                    : InformeGestionService.Tipo.SUMA;
                    TextField txtConcepto = conceptos.get(i);
                    String concepto = txtConcepto.getText();
                    if (!txtConcepto.isEditable()) {
                            resultado.add(new InformeGestionService.Extra(concepto, valor, tipo));
                    } else if (concepto != null && !concepto.isBlank() && valor.signum() != 0) {
                            resultado.add(new InformeGestionService.Extra(concepto.trim(), valor, tipo));
                    }
            }
            log.debug("Informe de gestión: {} fila(s) extraordinarias confirmadas", resultado.size());
            return resultado;
    }

	/** Muestra lo que se escribe como pesos: $ 1.234.567 */
	private void formatoPesos(TextField campo) {
		campo.textProperty().addListener((obs, antes, ahora) -> {
			String digitos = ahora == null ? "" : ahora.replaceAll("[^0-9]", "");
			String nuevo = digitos.isEmpty() ? ""
					: "$ " + NumberFormat.getIntegerInstance(new Locale("es", "CO"))
							.format(new BigInteger(digitos));
			if (!nuevo.equals(ahora)) {
				campo.setText(nuevo);
				campo.positionCaret(nuevo.length());
			}
		});
	}

	/** Convierte "1.234.567" o "$ 1234567" en número entero; vacío = 0. */
	private BigDecimal leerValorEntero(String texto) {
		String limpio = texto == null ? "" : texto.replaceAll("[^0-9]", "");
		return limpio.isEmpty() ? BigDecimal.ZERO : new BigDecimal(limpio);
	}

	private void mostrar(Node nodo, boolean visible) {
		nodo.setVisible(visible);
		nodo.setManaged(visible);
	}

// ==================== Sugerencias del campo Producto ====================

	private void configurarSugerenciasProducto() {
		listaSugerencias = new ListView<>();
		listaSugerencias.setFocusTraversable(false);

		popupProductos = new Popup();
		popupProductos.setAutoHide(true);
		popupProductos.setConsumeAutoHidingEvents(false); // el clic en el campo sigue llegando al campo
		popupProductos.getContent().add(listaSugerencias);

		// Clic en un producto de la lista
		listaSugerencias.setOnMouseClicked(e -> {
			String elegido = listaSugerencias.getSelectionModel().getSelectedItem();
			if (elegido != null) {
				elegirProducto(elegido);
			}
		});

		// Al entrar al campo se cargan los productos; al salir se cierra la lista
		txtProducto.focusedProperty().addListener((o, antes, enfocado) -> {
			if (enfocado) {
				productosActivos = gastoService.listarProductos();
			} else {
				popupProductos.hide();
			}
		});

		// Clic en el campo: muestra todos los productos
		txtProducto.setOnMouseClicked(e -> mostrarSugerencias());

		// Al escribir: filtra
		txtProducto.textProperty().addListener((o, antes, ahora) -> {
			if (!eligiendoProducto && txtProducto.isFocused()) {
				mostrarSugerencias();
			}
		});

		// Teclado: abajo/arriba para moverse, Enter para elegir, Esc para cerrar
		txtProducto.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
			boolean abierta = popupProductos.isShowing();
			if (e.getCode() == KeyCode.DOWN) {
				if (abierta) {
					moverSeleccion(1);
				} else {
					mostrarSugerencias();
				}
				e.consume();
			} else if (e.getCode() == KeyCode.UP && abierta) {
				moverSeleccion(-1);
				e.consume();
			} else if (e.getCode() == KeyCode.ENTER && abierta
					&& listaSugerencias.getSelectionModel().getSelectedItem() != null) {
				elegirProducto(listaSugerencias.getSelectionModel().getSelectedItem());
				e.consume();
			} else if (e.getCode() == KeyCode.ESCAPE && abierta) {
				popupProductos.hide();
				e.consume();
			}
		});
	}

	private void mostrarSugerencias() {
		String q = ProductoNormalizador.clave(txtProducto.getText());
		List<String> coincidencias = productosActivos.stream()
				.filter(p -> q.isEmpty() || ProductoNormalizador.clave(p).contains(q)).toList();
		if (coincidencias.isEmpty() || txtProducto.getScene() == null) {
			popupProductos.hide();
			return;
		}
		listaSugerencias.getItems().setAll(coincidencias);
		listaSugerencias.getSelectionModel().clearSelection();
		listaSugerencias.setPrefWidth(txtProducto.getWidth());
		listaSugerencias.setPrefHeight(Math.min(coincidencias.size(), 8) * 24 + 2);
		Bounds b = txtProducto.localToScreen(txtProducto.getBoundsInLocal());
		if (b != null) {
			popupProductos.show(txtProducto, b.getMinX(), b.getMaxY());
		}
	}

	private void moverSeleccion(int paso) {
		int total = listaSugerencias.getItems().size();
		if (total == 0) {
			return;
		}
		int actual = listaSugerencias.getSelectionModel().getSelectedIndex();
		int nuevo = Math.max(0, Math.min(total - 1, actual + paso));
		listaSugerencias.getSelectionModel().select(nuevo);
		listaSugerencias.scrollTo(nuevo);
	}

	private void elegirProducto(String producto) {
		eligiendoProducto = true;
		try {
			txtProducto.setText(producto);
			txtProducto.positionCaret(producto.length());
		} finally {
			eligiendoProducto = false;
		}
		popupProductos.hide();
		txtProducto.requestFocus();
	}

	// ==================== ANTERIOR · ESTE MES · SIGUIENTE ====================

	@FXML
	private void handlePeriodoAnterior() {
		ponerPeriodo(PeriodoInforme.mover(dpFechaInicio.getValue(), dpFechaFin.getValue(), -1, esAnual(),
				LocalDate.now()));
	}

	@FXML
	private void handlePeriodoActual() {
		Tramo tramo = esPorMeses() ? Tramo.de(dpFechaInicio.getValue(), dpFechaFin.getValue()) : null;
		ponerPeriodo(tramo != null ? tramo.de(LocalDate.now()) : PeriodoInforme.actual(esAnual(), LocalDate.now()));
	}

	@FXML
	private void handlePeriodoSiguiente() {
		ponerPeriodo(PeriodoInforme.mover(dpFechaInicio.getValue(), dpFechaFin.getValue(), 1, esAnual(),
				LocalDate.now()));
	}

	/** Pone las fechas; la vista previa se actualiza sola. */
	private void ponerPeriodo(PeriodoInforme.Periodo periodo) {
		dpFechaInicio.setValue(periodo.inicio());
		dpFechaFin.setValue(periodo.fin());
		if (esLiquidacion()) {
			cmbMes.setValue(YearMonth.from(periodo.inicio()));
		}
		log.debug("Periodo del informe: {} a {}", periodo.inicio(), periodo.fin());
	}

	private boolean esAnual() {
		String tipo = cmbTipoInforme.getValue();
		return tipo != null && tipo.contains("Anual");
	}

	// ==================== AÑO · SEMESTRE · TRIMESTRE · MIS FECHAS (DEC-113) ====================

	private boolean esPorMeses() {
		String tipo = cmbTipoInforme.getValue();
		return tipo != null && tipo.contains(CLAVE_UTILIDAD);
	}

	private boolean esLiquidacion() {
		String tipo = cmbTipoInforme.getValue();
		return tipo != null && tipo.contains(CLAVE_LIQUIDACION);
	}

	/** Por meses abre en el año actual y la liquidación en este mes; al salir, los demás recuperan sus fechas. */
	private void prepararPeriodoPropio() {
		boolean porMeses = esPorMeses();
		boolean liquidacion = esLiquidacion();
		String propio = porMeses ? CLAVE_UTILIDAD : liquidacion ? CLAVE_LIQUIDACION : null;
		if (Objects.equals(propio, periodoPropio)) {
			return;
		}
		if (periodoPropio == null) {
			fechasDeLosDemas = new PeriodoInforme.Periodo(dpFechaInicio.getValue(), dpFechaFin.getValue());
		}
		periodoPropio = propio;
		mostrar(cajaTramos, porMeses);
		mostrar(lblTramo, porMeses);
		mostrar(cajaFechas, !liquidacion);
		mostrar(cajaMes, liquidacion);
		if (porMeses) {
			ponerPeriodo(Tramo.ANIO.de(LocalDate.now()));
			marcarTramo();
		} else if (liquidacion) {
			ponerPeriodo(PeriodoInforme.actual(false, LocalDate.now()));
		} else if (fechasDeLosDemas != null) {
			ponerPeriodo(fechasDeLosDemas);
			fechasDeLosDemas = null;
		}
	}

	/** El mes elegido en la lista pone las fechas del mes completo. */
	private void verMes(YearMonth mes) {
		if (mes != null && esLiquidacion() && !mes.atDay(1).equals(dpFechaInicio.getValue())) {
			ponerPeriodo(PeriodoInforme.actual(false, mes.atDay(1)));
		}
	}

	@FXML
	private void handleVerAnio() {
		elegirTramo(Tramo.ANIO);
	}

	@FXML
	private void handleVerSemestre() {
		elegirTramo(Tramo.SEMESTRE);
	}

	@FXML
	private void handleVerTrimestre() {
		elegirTramo(Tramo.TRIMESTRE);
	}

	@FXML
	private void handleMisFechas() {
		pintarTramo(null, "Escribe las fechas en Desde y Hasta");
		dpFechaInicio.requestFocus();
	}

	/** El tramo de hoy si hoy está entre las fechas; si no, el último tramo de lo que se está viendo. */
	private void elegirTramo(Tramo tramo) {
		LocalDate hoy = LocalDate.now();
		LocalDate inicio = dpFechaInicio.getValue();
		LocalDate fin = dpFechaFin.getValue();
		boolean conHoy = inicio == null || fin == null || !hoy.isBefore(inicio) && !hoy.isAfter(fin);
		ponerPeriodo(tramo.de(conHoy ? hoy : fin));
		marcarTramo();
	}

	/** Marca el botón que corresponde a las fechas, también cuando se escriben a mano. */
	private void marcarTramo() {
		if (!esPorMeses()) {
			return;
		}
		LocalDate inicio = dpFechaInicio.getValue();
		Tramo tramo = Tramo.de(inicio, dpFechaFin.getValue());
		pintarTramo(tramo, tramo == null ? "Fechas elegidas por ti" : tramo.nombre(inicio));
	}

	private void pintarTramo(Tramo tramo, String texto) {
		marcar(btnAnio, tramo == Tramo.ANIO);
		marcar(btnSemestre, tramo == Tramo.SEMESTRE);
		marcar(btnTrimestre, tramo == Tramo.TRIMESTRE);
		marcar(btnMisFechas, tramo == null);
		btnPeriodoActual.setText(tramo == null ? "Este mes" : "Actual");
		lblTramo.setText(texto);
	}

	/** Si quedaba un cambio por mostrar, genera la vista previa ya, para exportar lo mismo que se ve. */
	private void terminarActualizacion() {
		if (espera.getStatus() == Animation.Status.RUNNING) {
			espera.stop();
			generarVista();
		}
	}

	private void generarVista() {
		String fechas = problemaFechas();
		if (fechas != null) {
			vistaSinInforme(fechas);
			return;
		}

		String tipoInforme = cmbTipoInforme.getValue();
		LocalDate inicio = dpFechaInicio.getValue();
		LocalDate fin = dpFechaFin.getValue();

		log.debug("Fecha inicio: {}", inicio);
		log.debug("Fecha fin: {}", fin);

		try {
			String informe = "";
			boolean esClientes = false;
			rotularTotales("Gastos", "Total gastado", "Categorías");

			if (tipoInforme.contains(CLAVE_GESTION)) {
				esClientes = true; // pone sus propias cifras
                LocalDate finGastos = recortarFinAlMes(inicio, fin);
                var r = informeGestionService.resumen(inicio.getYear(), inicio.getMonthValue(), inicio, finGastos);
                informe = informeGestionService.textoVistaPrevia(inicio.getYear(), inicio.getMonthValue(), r,
                                inicio, finGastos);
				scrollHoja.setContent(HojaInforme.crear(informeGestionService.hoja(inicio.getYear(),
						inicio.getMonthValue(), r, inicio, finGastos)));
				lblTotalGastos.setText(String.valueOf(r.transacciones()));
				lblMontoTotal.setText(Diseno.moneda(r.gastos()));
				lblCategorias.setText(String.valueOf(r.categorias()));
			} else if (tipoInforme.contains(CLAVE_CONTADORES)) {
				esClientes = true; // ya pone sus propias cifras abajo
				rotularTotales("Lecturas", "Utilidad total", "Máquinas");
				var r = contadoresInformeService.generarContadores(inicio, fin);
				informe = contadoresInformeService.textoContadores(inicio, fin);
				lblTotalGastos.setText(String.valueOf(r.lecturas()));
				lblMontoTotal.setText(Diseno.moneda(r.total()));
				lblCategorias.setText(String.valueOf(r.grupos().size()));
			} else if (tipoInforme.contains(CLAVE_CASINO)) {
				esClientes = true;
				rotularTotales("Máquinas", "Utilidad total", null);
				var r = contadoresInformeService.generarCasino(inicio, fin);
				informe = contadoresInformeService.textoCasino(inicio, fin);
				scrollHoja.setContent(HojaInforme.crear(contadoresInformeService.hojaCasino(r, inicio, fin)));
				lblTotalGastos.setText(String.valueOf(r.filas().size()));
				lblMontoTotal.setText(Diseno.moneda(r.total()));
				lblCategorias.setText(String.valueOf(r.filas().size()));
			} else if (tipoInforme.contains(CLAVE_LIQUIDACION)) {
				esClientes = true;
				YearMonth mes = YearMonth.from(inicio);
				String faltantes = liquidacionMensualService.faltantes(mes);
				if (faltantes != null) {
					vistaSinInforme(faltantes);
					return;
				}
				rotularTotales("Máquinas", "Total a pagar", null);
				var r = liquidacionMensualService.generar(mes);
				informe = liquidacionMensualService.texto(r);
				scrollHoja.setContent(HojaInforme.crear(liquidacionMensualService.hoja(r)));
				lblTotalGastos.setText(String.valueOf(r.filas().size()));
				lblMontoTotal.setText(Diseno.moneda(r.total()));
			} else if (tipoInforme.contains(CLAVE_UTILIDAD)) {
				esClientes = true;
				rotularTotales("Máquinas", "Utilidad total", "Meses");
				var r = utilidadMensualService.generar(inicio, fin);
				informe = utilidadMensualService.texto(r, inicio, fin);
				scrollHoja.setContent(HojaInforme.crear(utilidadMensualService.hoja(r, inicio, fin)));
				lblTotalGastos.setText(String.valueOf(r.filas().size()));
				lblMontoTotal.setText(Diseno.moneda(r.total()));
				lblCategorias.setText(String.valueOf(r.meses().size()));
			} else if (tipoInforme.contains(CLAVE_CAT_PROD)) {
				informe = informeService.generarInformeCategoriaProducto(inicio, fin);
				scrollHoja.setContent(HojaInforme.crear(informeService.datosCategoriaProducto(inicio, fin)));
			} else if (tipoInforme.contains(CLAVE_CLIENTES)) { // NUEVO
				esClientes = true;
				rotularTotales("Clientes", "Total", null);
				Resultado r = clienteInformeService.generar(inicio, fin, tipoCliente(), txtBuscarCliente.getText(),
						ordenCliente());
				informe = clienteInformeService.textoVistaPrevia(r, periodoCliente(inicio, fin), filtrosCliente());
				scrollHoja.setContent(HojaInforme
						.crear(clienteInformeService.hoja(r, periodoCliente(inicio, fin), filtrosCliente())));
				lblTotalGastos.setText(String.valueOf(r.filas().size()));
				lblMontoTotal.setText(Diseno.moneda(r.total()));
				lblCategorias.setText("1");
			} else if (tipoInforme.contains("General Mensual")) {
				informe = informeService.generarInformeGeneralMensual(inicio, fin);
				scrollHoja.setContent(HojaInforme.crear(informeService.datosInformeGeneral(inicio, fin)));
				log.debug("Fecha inicio InformeGeneralMensual: {}", inicio);
				log.debug("Fecha fin InformeGeneralMensual: {}", fin);
			} else if (tipoInforme.contains("Categoría")) {
				Categoria categoria = cmbCategoria.getValue();
				if (categoria == null) {
					vistaSinInforme(ELIGE_CATEGORIA);
					return;
				}
				informe = informeService.generarInformePorCategoria(categoria.getNombre(), inicio, fin);
				log.debug("Fecha inicio InformePorCategoria: {}", inicio);
				log.debug("Fecha fin InformePorCategoria: {}", fin);
			} else if (tipoInforme.contains("Producto")) {
				String producto = txtProducto.getText();
				if (producto == null || producto.trim().isEmpty()) {
					vistaSinInforme(ELIGE_PRODUCTO);
					return;
				}

				log.debug("Fecha inicio InformePorProducto: {}", inicio);
				log.debug("Fecha fin InformePorProducto: {}", fin);

				informe = informeService.generarInformePorProducto(producto.trim(), inicio, fin);
			} else if (tipoInforme.contains("Comparativo")) {

				log.debug("Fecha inicio InformeComparativo: {}", inicio);
				log.debug("Fecha fin InformeComparativo: {}", fin);

				informe = informeService.generarInformeComparativo(inicio, fin);
			} else if (tipoInforme.contains("Dashboard")) {

				log.debug("Fecha inicio DashboardEjecutivo: {}", inicio);
				log.debug("Fecha fin DashboardEjecutivo: {}", fin);

				informe = informeService.generarDashboardEjecutivo(inicio, fin);
			} else if (tipoInforme.contains("Subcategorías")) {

				log.debug("Fecha inicio InformeSubcategorias: {}", inicio);
				log.debug("Fecha fin InformeSubcategorias: {}", fin);

				informe = informeService.generarInformeSubcategorias(inicio, fin);
			} else if (tipoInforme.contains("Anual")) {
				rotularTotales("Gastos entre las fechas", "Total entre las fechas", "Categorías");
				int anio = inicio.getYear();

				log.debug("Fecha inicio InformeAnual: {}", inicio);
				log.debug("Fecha fin InformeAnual: {}", fin);

				informe = informeService.generarInformeAnual(anio);
			}

			informeActual = informe;
			txtPreview.setText(informe);
			txtPreview.positionCaret(0);

			// Actualizar estadísticas (el informe de parqueaderos y bonos ya puso las
			// suyas)
			if (!esClientes) {
				actualizarEstadisticas(inicio, fin);
			}

			log.info("Informe generado: {}", tipoInforme);

		} catch (Exception e) {
			log.error("No se pudo generar el informe '{}'", tipoInforme, e);
			vistaSinInforme("No se pudo generar el informe:\n" + CodigoError.texto(e));
		}
	}

	private void actualizarEstadisticas(LocalDate inicio, LocalDate fin) {
		try {
			List<Gasto> gastos = gastoService.listarPorPeriodo(inicio, fin);

			// Filtrar si hay categoría seleccionada
			Categoria categoria = cmbCategoria.getValue();
			if (categoria != null && cmbCategoria.isVisible()) {
				Long catId = categoria.getId();
				gastos = gastos.stream().filter(g -> g.getCategoria().getId().equals(catId)).toList();
			}

			// Filtrar si hay producto ingresado
			String producto = txtProducto.getText();
			if (producto != null && !producto.trim().isEmpty() && txtProducto.isVisible()) {
				gastos = gastos.stream().filter(g -> InformeService.mismoProducto(g.getProducto(), producto)).toList();
			}

			// Actualizar labels
			lblTotalGastos.setText(String.valueOf(gastos.size()));

			BigDecimal total = gastos.stream().map(Gasto::getValorTotal).reduce(BigDecimal.ZERO, BigDecimal::add);
			NumberFormat formatoCOP = NumberFormat.getCurrencyInstance(new Locale("es", "CO"));
			formatoCOP.setMaximumFractionDigits(0);
			lblMontoTotal.setText(formatoCOP.format(total));

			long categorias = gastos.stream().map(g -> g.getCategoria().getId()).distinct().count();
			lblCategorias.setText(String.valueOf(categorias));

		} catch (Exception e) {
			log.error("Error al actualizar estadísticas", e);
			AvisoError.operacion("No se pudieron calcular los totales", e);
		}
	}

	/** Extraordinarios del informe de gestión, iguales para PDF y Excel; null si se cancela. */
	private List<InformeGestionService.Extra> pedirExtrasDelMes(String formato) {
		LocalDate inicio = dpFechaInicio.getValue();
		List<InformeGestionService.Extra> extras = pedirExtras(inicio.getYear(), inicio.getMonthValue(), inicio,
				recortarFinAlMes(inicio, dpFechaFin.getValue()), formato);
		if (extras == null) {
			log.debug("Informe de gestión: exportación cancelada en el diálogo de extraordinarios");
		}
		return extras;
	}

	@FXML
	public void handleExportarPDF() {
		terminarActualizacion();
		if (informeActual.isEmpty()) {
			mostrarAlerta("No hay informe para exportar", txtPreview.getText(), Alert.AlertType.WARNING);
			return;
		}

		if (!validarFechas())
			return;

		boolean gestion = cmbTipoInforme.getValue().contains(CLAVE_GESTION);
		List<InformeGestionService.Extra> extrasGestion = gestion ? pedirExtrasDelMes("PDF") : null;
		if (gestion && extrasGestion == null) {
			return;
		}

		try {
			File archivo = seleccionarArchivo("Exportar Informe - PDF", "pdf");
			if (archivo != null) {
				String tipoInforme = cmbTipoInforme.getValue();
				LocalDate inicio = dpFechaInicio.getValue();
				LocalDate fin = dpFechaFin.getValue();

				if (tipoInforme.contains(CLAVE_CONTADORES)) {
					contadoresInformeService.exportarContadoresPDF(inicio, fin, archivo.getAbsolutePath());
				} else if (tipoInforme.contains(CLAVE_CASINO)) {
					contadoresInformeService.exportarCasinoPDF(inicio, fin, archivo.getAbsolutePath());
				} else if (tipoInforme.contains(CLAVE_LIQUIDACION)) {
					liquidacionMensualService.exportarPDF(YearMonth.from(inicio), archivo.getAbsolutePath());
				} else if (tipoInforme.contains(CLAVE_UTILIDAD)) {
					utilidadMensualService.exportarPDF(inicio, fin, archivo.getAbsolutePath());
				} else if (tipoInforme.contains(CLAVE_CAT_PROD)) {
					informeService.exportarCategoriaProductoPDF(inicio, fin, archivo.getAbsolutePath());
				} else if (gestion) {
					informeGestionService.exportarPDF(inicio.getYear(), inicio.getMonthValue(), inicio,
							recortarFinAlMes(inicio, fin), extrasGestion, archivo.getAbsolutePath());
				} else if (tipoInforme.contains(CLAVE_CLIENTES)) { // NUEVO
					exportarClientes(false, archivo, inicio, fin);
				} else if (tipoInforme.contains("General Mensual")) {
					informeService.exportarInformeGeneralPDF(inicio, fin, archivo.getAbsolutePath());
				} else if (tipoInforme.contains("Categoría")) {
					Categoria categoria = cmbCategoria.getValue();
					if (categoria == null) {
						mostrarAlerta("Validación", "Seleccione una categoría", Alert.AlertType.WARNING);
						return;
					}
					informeService.exportarInformeCategoriaPDF(categoria.getNombre(), inicio, fin,
							archivo.getAbsolutePath());
				} else if (tipoInforme.contains("Producto")) {
					String producto = txtProducto.getText();
					if (producto == null || producto.trim().isEmpty()) {
						mostrarAlerta("Validación", "Ingrese un producto", Alert.AlertType.WARNING);
						return;
					}
					informeService.exportarInformeProductoPDF(producto.trim(), inicio, fin, archivo.getAbsolutePath());
				} else if (tipoInforme.contains("Dashboard")) {
					informeService.exportarDashboardPDF(inicio, fin, archivo.getAbsolutePath());
				} else if (tipoInforme.contains("Comparativo")) {
					informeService.exportarComparativoPDF(inicio, fin, archivo.getAbsolutePath());
				} else if (tipoInforme.contains("Subcategorías")) {
					informeService.exportarSubCategoriasPDF(inicio, fin, archivo.getAbsolutePath());
				} else {
					// Para otros informes, usar exportación genérica de texto
					int anio = inicio.getYear();
					informeService.exportarAnualPDF(anio, archivo.getAbsolutePath());
				}

				AvisoExportacion.mostrar(ventana(), "Informe exportado", detalleExportacion("PDF"), archivo);
			}
		} catch (Exception e) {
			log.error("No se pudo exportar el informe a PDF", e);
			mostrarAlerta("Error", "No se pudo exportar el PDF:\n" + CodigoError.texto(e), Alert.AlertType.ERROR);
		}
	}

	@FXML
	public void handleExportarExcel() {
		terminarActualizacion();
		if (informeActual.isEmpty()) {
			mostrarAlerta("No hay informe para exportar", txtPreview.getText(), Alert.AlertType.WARNING);
			return;
		}

		if (!validarFechas())
			return;

		boolean gestion = cmbTipoInforme.getValue().contains(CLAVE_GESTION);
		List<InformeGestionService.Extra> extrasGestion = gestion ? pedirExtrasDelMes("Excel") : null;
		if (gestion && extrasGestion == null) {
			return;
		}

		try {
			File archivo = seleccionarArchivo("Exportar Informe - Excel", "xlsx");
			if (archivo != null) {
				String tipoInforme = cmbTipoInforme.getValue();
				LocalDate inicio = dpFechaInicio.getValue();
				LocalDate fin = dpFechaFin.getValue();

				if (tipoInforme.contains(CLAVE_CONTADORES)) {
					contadoresInformeService.exportarContadoresExcel(inicio, fin, archivo.getAbsolutePath());
				} else if (tipoInforme.contains(CLAVE_CASINO)) {
					contadoresInformeService.exportarCasinoExcel(inicio, fin, archivo.getAbsolutePath());
				} else if (tipoInforme.contains(CLAVE_LIQUIDACION)) {
					liquidacionMensualService.exportarExcel(YearMonth.from(inicio), archivo.getAbsolutePath());
				} else if (tipoInforme.contains(CLAVE_UTILIDAD)) {
					utilidadMensualService.exportarExcel(inicio, fin, archivo.getAbsolutePath());
				} else if (tipoInforme.contains(CLAVE_CAT_PROD)) {
					informeService.exportarCategoriaProductoExcel(inicio, fin, archivo.getAbsolutePath());
				} else if (tipoInforme.contains(CLAVE_GESTION)) {
                    informeGestionService.exportarExcel(inicio.getYear(), inicio.getMonthValue(), inicio,
                            recortarFinAlMes(inicio, fin), extrasGestion, archivo.getAbsolutePath());
				} else if (tipoInforme.contains(CLAVE_CLIENTES)) { // NUEVO
					exportarClientes(true, archivo, inicio, fin);
				} else if (tipoInforme.contains("General Mensual")) {
					informeService.exportarInformeGeneralExcel(inicio, fin, archivo.getAbsolutePath());
				} else if (tipoInforme.contains("Categoría")) {
					Categoria categoria = cmbCategoria.getValue();
					if (categoria == null) {
						mostrarAlerta("Validación", "Seleccione una categoría", Alert.AlertType.WARNING);
						return;
					}
					informeService.exportarInformeCategoriaExcel(categoria.getNombre(), inicio, fin,
							archivo.getAbsolutePath());
				} else if (tipoInforme.contains("Producto")) {
					String producto = txtProducto.getText();
					if (producto == null || producto.trim().isEmpty()) {
						mostrarAlerta("Validación", "Ingrese un producto", Alert.AlertType.WARNING);
						return;
					}
					informeService.exportarInformeProductoExcel(producto.trim(), inicio, fin,
							archivo.getAbsolutePath());
				} else if (tipoInforme.contains("Dashboard")) {
					informeService.exportarDashboardExcel(inicio, fin, archivo.getAbsolutePath());
				} else if (tipoInforme.contains("Comparativo")) {
					informeService.exportarComparativoExcel(inicio, fin, archivo.getAbsolutePath());
				} else if (tipoInforme.contains("Subcategorías")) {
					informeService.exportarSubCategoriasExcel(inicio, fin, archivo.getAbsolutePath());
				} else {
					informeService.exportarAnualExcel(inicio.getYear(), archivo.getAbsolutePath());
				}

				AvisoExportacion.mostrar(ventana(), "Informe exportado", detalleExportacion("Excel"), archivo);
			}
		} catch (Exception e) {
			log.error("No se pudo exportar el informe a Excel", e);
			mostrarAlerta("Error", "No se pudo exportar el Excel:\n" + CodigoError.texto(e), Alert.AlertType.ERROR);
		}
	}

	@FXML
	public void handleLimpiar() {
		fechasDeLosDemas = null; // vuelve a las fechas por defecto, no a las de antes
		configurarFechasPorDefecto();
		cmbCategoria.setValue(null);
		txtProducto.clear();
		cmbTipoCliente.getSelectionModel().selectFirst(); // NUEVO
		cmbOrdenCliente.getSelectionModel().selectFirst(); // NUEVO
		txtBuscarCliente.clear(); // NUEVO
		cmbTipoInforme.getSelectionModel().selectFirst();
	}

	// ==================== NUEVO: parqueaderos y bonos ====================

	private Tipo tipoCliente() {
		return switch (cmbTipoCliente.getSelectionModel().getSelectedIndex()) {
		case 1 -> Tipo.BONOS;
		case 2 -> Tipo.PARQUEADEROS;
		default -> Tipo.TODOS;
		};
	}

	private Orden ordenCliente() {
		return switch (cmbOrdenCliente.getSelectionModel().getSelectedIndex()) {
		case 1 -> Orden.MAYOR_TOTAL;
		case 2 -> Orden.CEDULA;
		case 3 -> Orden.APELLIDO;
		default -> Orden.NOMBRE;
		};
	}

	private String periodoCliente(LocalDate inicio, LocalDate fin) {
		return Diseno.fecha(inicio) + " al " + Diseno.fecha(fin);
	}

	private String filtrosCliente() {
		StringBuilder sb = new StringBuilder();
		if (cmbTipoCliente.getSelectionModel().getSelectedIndex() > 0) {
			sb.append(cmbTipoCliente.getValue());
		}
		String q = txtBuscarCliente.getText() == null ? "" : txtBuscarCliente.getText().trim();
		if (!q.isEmpty()) {
			if (sb.length() > 0)
				sb.append(", ");
			sb.append("búsqueda: ").append(q);
		}
		return sb.toString();
	}

	private void exportarClientes(boolean excel, File archivo, LocalDate inicio, LocalDate fin) throws Exception {
		Resultado r = clienteInformeService.generar(inicio, fin, tipoCliente(), txtBuscarCliente.getText(),
				ordenCliente());
		if (excel) {
			clienteInformeService.exportarExcel(r, periodoCliente(inicio, fin), filtrosCliente(),
					archivo.getAbsolutePath());
		} else {
			clienteInformeService.exportarPDF(r, periodoCliente(inicio, fin), filtrosCliente(),
					archivo.getAbsolutePath());
		}
		log.info("Informe parqueaderos y bonos exportado: {} clientes", r.filas().size());
	}

	// ==================== comunes ====================

	private boolean validarFechas() {
		String problema = problemaFechas();
		if (problema != null) {
			mostrarAlerta("Validación", problema, Alert.AlertType.WARNING);
		}
		return problema == null;
	}

	/** Qué está mal en las fechas, o null si sirven. */
	private String problemaFechas() {
		LocalDate inicio = dpFechaInicio.getValue();
		LocalDate fin = dpFechaFin.getValue();
		if (inicio == null || fin == null) {
			return "Por favor seleccione ambas fechas";
		}
		if (esPorMeses() && ChronoUnit.MONTHS.between(YearMonth.from(inicio), YearMonth.from(fin)) >= MESES_MAXIMOS) {
			return "Elige hasta " + MESES_MAXIMOS + " meses (5 años).";
		}
		return inicio.isAfter(fin) ? "La fecha de inicio debe ser anterior a la fecha fin" : null;
	}

	/** «Guardar como» con un nombre que dice qué informe es: «Tipo - filtro - período». */
	private File seleccionarArchivo(String titulo, String extension) {
		return NombreArchivo.elegir(ventana(), titulo, nombreSugerido(), extension);
	}

	/**
	 * «Consolidado por cliente - Solo bonos - noviembre 2026», «Informe por Categoría - Cafetería -
	 * 2026-11-01 a 2026-11-15», «Informe Anual - 2026»... (DEC-023).
	 */
	private String nombreSugerido() {
		String tipo = cmbTipoInforme.getValue() == null ? "Informe" : cmbTipoInforme.getValue();
		LocalDate inicio = dpFechaInicio.getValue();
		LocalDate fin = dpFechaFin.getValue();
		String filtro = "";
		String periodo = NombreArchivo.periodo(inicio, fin);

		if (tipo.contains(CLAVE_CLIENTES)) {
			if (cmbTipoCliente.getSelectionModel().getSelectedIndex() > 0) {
				filtro = cmbTipoCliente.getValue();
			}
		} else if (tipo.contains(CLAVE_GESTION) && inicio != null) {
			periodo = NombreArchivo.mesAnio(YearMonth.from(inicio));
		} else if (tipo.contains(CLAVE_CAT_PROD)) {
			// sin filtro propio
		} else if (tipo.contains("Categoría") && cmbCategoria.getValue() != null) {
			filtro = cmbCategoria.getValue().getNombre();
		} else if (tipo.contains("Producto") && txtProducto.getText() != null) {
			filtro = txtProducto.getText().trim();
		} else if (tipo.contains("Anual") && inicio != null) {
			periodo = String.valueOf(inicio.getYear());
		}
		if (filtro.length() > 40) {
			filtro = filtro.substring(0, 40);
		}
		return NombreArchivo.armar(tipo, filtro, periodo);
	}

	/** «Consolidado por cliente · Excel · noviembre 2026» para el aviso. */
	private String detalleExportacion(String formato) {
		String tipo = NombreArchivo.limpiar(cmbTipoInforme.getValue());
		String periodo = NombreArchivo.periodo(dpFechaInicio.getValue(), dpFechaFin.getValue());
		return tipo + "  ·  " + formato + (periodo.isEmpty() ? "" : "  ·  " + periodo);
	}

	private Window ventana() {
		return cmbTipoInforme.getScene() == null ? null : cmbTipoInforme.getScene().getWindow();
	}

	private void mostrarAlerta(String titulo, String mensaje, Alert.AlertType tipo) {
		Avisos.mostrar(tipo, titulo, mensaje);
	}
}