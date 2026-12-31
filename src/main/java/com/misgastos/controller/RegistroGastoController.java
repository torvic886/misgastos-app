package com.misgastos.controller;

import com.misgastos.util.ProductoNormalizador;
import com.misgastos.util.AvisosGasto;
import com.misgastos.util.AvisoError;
import com.misgastos.diagnostico.CodigoError;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.scene.control.ListCell;
import javafx.scene.control.TextField;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.KeyCode;
import javafx.scene.Node;
import javafx.scene.control.DatePicker;
import javafx.scene.control.TableCell;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import com.misgastos.util.SelectorFecha;
import javafx.scene.control.*;
import javafx.scene.layout.GridPane;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.Text;
import javafx.beans.binding.Bindings;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TableRow;

import com.misgastos.model.Categoria;
import com.misgastos.model.Cliente;
import com.misgastos.model.Gasto;
import com.misgastos.model.Maquina;
import com.misgastos.model.Subcategoria;
import com.misgastos.service.CategoriaService;
import com.misgastos.service.GastoService;
import com.misgastos.service.MaquinaService;
import javafx.fxml.FXML;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.scene.control.cell.PropertyValueFactory;
import java.text.NumberFormat;
import java.util.Locale;

import javafx.scene.control.SelectionMode;
import javafx.collections.ObservableList;

import javafx.collections.transformation.FilteredList;
import javafx.collections.transformation.SortedList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.geometry.Side;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import com.misgastos.service.UsuarioService;
import com.misgastos.service.PresupuestoService;
import com.misgastos.util.Formatos;
import com.misgastos.util.Avisos;
import com.misgastos.util.GastoDialogos;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import javafx.animation.Animation;
import javafx.animation.PauseTransition;
import javafx.collections.ListChangeListener;
import javafx.event.EventHandler;
import javafx.scene.Scene;
import javafx.scene.control.skin.ComboBoxListViewSkin;
import javafx.scene.input.MouseEvent;
import javafx.util.Duration;
import javafx.util.StringConverter;

@Slf4j
@Component
public class RegistroGastoController {

    @FXML private ComboBox<Categoria> cmbCategoria;
    @FXML private ComboBox<Subcategoria> cmbSubcategoria;
    @FXML private ComboBox<String> cmbProducto;
    @FXML private TextField txtCantidad;
    @FXML private TextField txtValorUnitario;
    @FXML private TextField txtValorTotal;
    @FXML private TextArea txtNotas;
    @FXML private ComboBox<Maquina> cmbMaquina;
    @Autowired
    private MaquinaService maquinaService;
    @FXML private TableView<Gasto> tblUltimosGastos;
    @FXML private DatePicker dpDesde;
    @FXML private DatePicker dpHasta;
    @FXML private CheckBox chkMesAnterior;
    @FXML private Label lblAvisoMesAnterior;
    @FXML private TableColumn<Gasto, LocalDate> colFecha;
    @FXML private TableColumn<Gasto, String> colCategoria;
    @FXML private TableColumn<Gasto, String> colProducto;
    @FXML private TableColumn<Gasto, Integer> colCantidad;
    @FXML private TableColumn<Gasto, BigDecimal> colValorUnitario;
    @FXML private TableColumn<Gasto, BigDecimal> colTotal;
    @FXML private Label lblCedula;
    @FXML private TextField txtCedula;
    @FXML private Label lblNombre;
    @FXML private TextField txtNombre;
    @FXML private TableColumn<Gasto, String> colHora;
    @FXML private Label lblTotalGastos;
    @FXML private Label lblDetalleGasto;
    @Autowired private UsuarioService usuarioService;
    @FXML private TableColumn<Gasto, String> colUsuario;
    @FXML private TableColumn<Gasto, String> colBeneficiario;


    @Autowired private CategoriaService categoriaService;
    @Autowired private GastoService gastoService;
    @Autowired private AvisosGasto avisosGasto;
    @Autowired private PresupuestoService presupuestoService;
    @Autowired private GastoDialogos gastoDialogos;
    private final BooleanProperty edicionPermitida = new SimpleBooleanProperty(false);
    
    private Long usuarioId = 1L;

    // ✅ Flags de control
    private boolean productoNuevoYaConfigurado = false;
    private String ultimoProductoAutocompletado = null;
    private final ContextMenu menuCedulas = new ContextMenu();
    private boolean eligiendoCedula = false;
    private boolean formateandoMoneda = false;
    private boolean ignorarCambioTexto = false;
    private boolean actualizandoLista = false;
    /** true si hay un producto marcado en la lista (aún no se elige). */
    private boolean navegandoProductoConFlechas = false;
    /** La lista de sugerencias de Producto; null hasta que se dibuja el campo. */
    private ListView<?> listaProductos;
    /** Lo escrito, cuando la última fila lo ofrece como producto nuevo; null si no la hay. */
    private String productoNuevoEnLista;
    /** Clase de estilo de la lista mientras hay un producto marcado. */
    private static final String LISTA_CON_MARCA = "con-marca";
    /** Filas que muestra la lista sin desplazarse (el valor que trae ComboBox). */
    private static final int FILAS_A_LA_VISTA = 10;
    private final PauseTransition pausaFiltroProducto =
            new PauseTransition(Duration.millis(180));
    private Set<String> productosYaUsados = new HashSet<>();

    private final ObservableList<Gasto> gastosMaestro = FXCollections.observableArrayList();
    private FilteredList<Gasto> gastosFiltrados;
    private final Map<TableColumn<Gasto, ?>, Function<Gasto, String>> extractores = new LinkedHashMap<>();
    private final Map<TableColumn<Gasto, ?>, Set<String>> seleccionados = new HashMap<>();
    private final Map<TableColumn<Gasto, ?>, Button> botonesFiltro = new HashMap<>();
    private final NumberFormat fmtMoneda = NumberFormat.getCurrencyInstance(new Locale("es", "CO"));
    private Font fuenteCeldaBeneficiario;
 // Para recargar una sola vez al mover Desde y Hasta juntos, y para saber si el filtro de fechas ya está listo
    private boolean cambiandoRango = false;
    private boolean fechasConfiguradas = false;
    private boolean ajusteAnchoPendiente = false;


    @FXML
    public void initialize() {
        configurarMaquina();
        configurarCalculoAutomatico();
        configurarProductoAutocomplete();
        configurarGuardarConEnter();
        configurarTabla();
        configurarMenuContextualTabla();
        configurarFiltros();
        configurarFiltroFechas();
        configurarCopiaPegadoTabla();
        configurarDetalleGasto();
        configurarValidacionCedula();
        configurarCampoCedula();
        configurarCedulaAutocomplete();
        configurarFormatoMoneda(); // ✅ NUEVO

        enfocarProducto();
    }

    private void enfocarProducto() {
        Platform.runLater(() -> cmbProducto.requestFocus());
    }

    private void configurarCalculoAutomatico() {
        txtCantidad.textProperty().addListener((obs, old, newVal) -> calcularTotal());
        txtValorUnitario.textProperty().addListener((obs, old, newVal) -> calcularTotal());
    }

    private void calcularTotal() {
        try {
            // Obtener cantidad
            int cantidad = Integer.parseInt(txtCantidad.getText());

            // Obtener valor unitario (quitar formato si existe)
            String valorTexto = txtValorUnitario.getText().replaceAll("[^0-9]", "");
            if (valorTexto.isEmpty()) {
                txtValorTotal.setText("0.00");
                return;
            }

            BigDecimal valorUnit = new BigDecimal(valorTexto);
            BigDecimal total = valorUnit.multiply(BigDecimal.valueOf(cantidad));

            // Formatear el total
            NumberFormat formatoPeso = NumberFormat.getInstance(new Locale("es", "CO"));
            txtValorTotal.setText("$ " + formatoPeso.format(total));
        } catch (Exception e) {
            txtValorTotal.setText("$ 0");
        }
    }

    private void configurarProductoAutocomplete() {
        cmbProducto.setEditable(true);
        TextField editor = cmbProducto.getEditor();

        // El filtro espera un momento a que se deje de teclear (borrar rápido ya no traba el campo)
        pausaFiltroProducto.setOnFinished(e -> filtrarProductos(editor));

        // Con la lista cerrada las teclas llegan aquí; con la lista abierta llegan primero a ella (prepararLista)
        cmbProducto.addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            if (event.getCode() == KeyCode.UP || event.getCode() == KeyCode.DOWN) {
                event.consume();
                if (cmbProducto.isShowing()) {
                    marcarProducto(event.getCode() == KeyCode.DOWN ? 1 : -1);
                } else if (event.getCode() == KeyCode.DOWN) {
                    pausaFiltroProducto.stop();
                    filtrarProductos(editor);
                }
            } else if (event.getCode() == KeyCode.ENTER) {
                enterEnProducto(event);
            }
        });

        cmbProducto.setCellFactory(lista -> new ListCell<>() {
            @Override
            protected void updateItem(String producto, boolean vacia) {
                super.updateItem(producto, vacia);
                boolean esNuevo = !vacia && producto != null && producto.equals(productoNuevoEnLista);
                getStyleClass().remove("fila-producto-nuevo");
                if (esNuevo) {
                    getStyleClass().add("fila-producto-nuevo");
                }
                setText(vacia ? null : esNuevo ? "+ Usar «" + producto + "» como nuevo" : producto);
            }
        });
        cmbProducto.skinProperty().addListener((obs, antes, skin) -> prepararLista(skin));
        prepararLista(cmbProducto.getSkin());
        cmbProducto.showingProperty().addListener((obs, antes, abierta) -> quitarMarcaProducto());

        // Se dispara cuando el usuario ESCRIBE
        editor.textProperty().addListener((obs, oldText, newText) -> {
            if (ignorarCambioTexto) {
                return;
            }
            // Se volvió a escribir o borrar: lo marcado en la lista ya no cuenta
            quitarMarcaProducto();

            log.debug("Texto del producto cambió");

            if (newText == null || !newText.equals(ultimoProductoAutocompletado)) {
                productoNuevoYaConfigurado = false;
                log.debug("Flag reseteado (producto diferente)");
            }

            if (newText == null || newText.isBlank()) {
                pausaFiltroProducto.stop();
                Platform.runLater(() -> {
                    cmbProducto.hide();
                    cmbProducto.getSelectionModel().clearSelection();
                    cmbProducto.getItems().clear();
                });
                return;
            }

            pausaFiltroProducto.playFromStart();
        });

        // Se dispara cuando se SELECCIONA del dropdown
        cmbProducto.valueProperty().addListener((obs, oldVal, newVal) -> {
            if (actualizandoLista || ignorarCambioTexto) {
                return;
            }

            if (newVal != null && !newVal.isBlank()) {
                productoElegido(newVal);
            }
        });
    }

    /** Lo que pasa al elegir un producto de la lista (clic o Enter): igual en los dos casos. */
    private void productoElegido(String producto) {
        log.debug("Producto seleccionado del autocomplete");

        autocompletarDatosPorProducto(producto);
        productosYaUsados.add(producto.trim());
        ultimoProductoAutocompletado = producto;
    }

    /** Filtra la lista con el texto escrito (se llama tras una pausa corta al teclear). */
    private void filtrarProductos(TextField editor) {
        if (!(editor.isFocused() || cmbProducto.isFocused())) {
            return;
        }
        String textoEscrito = editor.getText();
        if (textoEscrito == null || textoEscrito.isBlank()) {
            return;
        }

        List<String> productos = sugerencias(textoEscrito);

        // Al cambiar la lista, el ComboBox puede reescribir el editor con el valor viejo.
        // Se descarta la selección anterior y se restaura lo que el usuario tiene escrito.
        int posicionCursor = editor.getCaretPosition();

        ignorarCambioTexto = true;
        actualizandoLista = true;
        try {
            cmbProducto.getSelectionModel().clearSelection();
            cmbProducto.getItems().setAll(productos);
            if (!textoEscrito.equals(editor.getText())) {
                editor.setText(textoEscrito);
                editor.positionCaret(Math.min(posicionCursor, textoEscrito.length()));
            }
            int filas = Math.min(FILAS_A_LA_VISTA, productos.size());
            if (cmbProducto.getVisibleRowCount() != filas) {
                cmbProducto.hide(); // solo al abrirse la lista toma la altura de las filas nuevas
                cmbProducto.setVisibleRowCount(filas);
            }
            cmbProducto.show();
            quitarMarcaProducto();
            marcarProducto(1);
        } finally {
            ignorarCambioTexto = false;
            actualizandoLista = false;
        }
    }

    /** Los productos parecidos, con el nombre exacto de primero; si no existe, al final se ofrece lo escrito como nuevo. */
    private List<String> sugerencias(String textoEscrito) {
        List<String> productos = new ArrayList<>(gastoService.buscarProductos(textoEscrito));
        String clave = ProductoNormalizador.clave(textoEscrito);
        productos.sort(Comparator.comparing((String p) -> !ProductoNormalizador.clave(p).equals(clave)));
        boolean existe = !productos.isEmpty() && ProductoNormalizador.clave(productos.get(0)).equals(clave);
        productoNuevoEnLista = existe ? null : ProductoNormalizador.limpiar(textoEscrito);
        if (!existe) {
            productos.add(productoNuevoEnLista);
        }
        return productos;
    }

    /**
     * Con la lista abierta, las teclas llegan primero a ella y por su cuenta elegiría un producto con el espacio o
     * al mover la flecha. Aquí se le quitan: las flechas solo marcan, Enter elige y lo demás es para el texto.
     */
    private void prepararLista(Skin<?> skin) {
        if (!(skin instanceof ComboBoxListViewSkin<?> s) || !(s.getPopupContent() instanceof ListView<?> lista)) {
            return;
        }
        listaProductos = lista;
        lista.addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            switch (event.getCode()) {
                case DOWN, UP -> {
                    event.consume();
                    marcarProducto(event.getCode() == KeyCode.DOWN ? 1 : -1);
                }
                case ENTER -> enterEnProducto(event);
                // El espacio se escribe con KEY_TYPED, que sigue su camino hasta el texto
                case SPACE, PAGE_UP, PAGE_DOWN -> event.consume();
                case HOME, END -> {
                    event.consume();
                    moverCursorProducto(event.getCode() == KeyCode.HOME, event.isShiftDown());
                }
                case A -> {
                    if (event.isShortcutDown()) {
                        event.consume();
                        cmbProducto.getEditor().selectAll();
                    }
                }
                default -> { }
            }
        });
    }

    private void moverCursorProducto(boolean alInicio, boolean seleccionando) {
        TextField editor = cmbProducto.getEditor();
        int posicion = alInicio ? 0 : editor.getLength();
        if (seleccionando) {
            editor.selectPositionCaret(posicion);
        } else {
            editor.positionCaret(posicion);
        }
    }

    /** Baja (1) o sube (-1) la marca en la lista, sin elegir ni cambiar lo escrito. */
    private void marcarProducto(int paso) {
        int cantidad = cmbProducto.getItems().size();
        if (listaProductos == null || cantidad == 0) {
            return;
        }
        int actual = navegandoProductoConFlechas ? listaProductos.getFocusModel().getFocusedIndex() : -1;
        int nuevo = Math.max(0, Math.min(cantidad - 1, actual + paso));
        navegandoProductoConFlechas = true;
        if (!listaProductos.getStyleClass().contains(LISTA_CON_MARCA)) {
            listaProductos.getStyleClass().add(LISTA_CON_MARCA);
        }
        listaProductos.getFocusModel().focus(nuevo);
        if (cantidad > FILAS_A_LA_VISTA) {
            listaProductos.scrollTo(Math.max(0, nuevo - FILAS_A_LA_VISTA / 2));
        }
    }

    private void quitarMarcaProducto() {
        navegandoProductoConFlechas = false;
        if (listaProductos != null) {
            listaProductos.getStyleClass().remove(LISTA_CON_MARCA);
        }
    }

    /**
     * Enter elige el producto marcado y pasa al campo siguiente. Si la lista aún no se ve, la abre con la primera
     * marcada; solo elige de una vez cuando no hay duda: el nombre ya existe o nada se le parece.
     */
    private void enterEnProducto(KeyEvent event) {
        boolean buscando = pausaFiltroProducto.getStatus() == Animation.Status.RUNNING;
        pausaFiltroProducto.stop();
        event.consume();
        TextField editor = cmbProducto.getEditor();
        String escrito = editor.getText();
        if (escrito == null || escrito.isBlank()) {
            cmbProducto.hide();
            return;
        }
        if (!buscando && !cmbProducto.isShowing() && escrito.equals(cmbProducto.getValue())) {
            enfocarDespuesDeProducto(); // ya estaba elegido: no se vuelven a llenar sus datos
            return;
        }
        if (!navegandoProductoConFlechas) {
            filtrarProductos(editor);
            if (cmbProducto.getItems().isEmpty()) {
                return;
            }
            String primero = cmbProducto.getItems().get(0);
            if (!ProductoNormalizador.clave(primero).equals(ProductoNormalizador.clave(escrito))) {
                return;
            }
        }
        int marcado = navegandoProductoConFlechas ? listaProductos.getFocusModel().getFocusedIndex() : 0;
        String producto = cmbProducto.getItems().get(Math.max(0, marcado));
        cmbProducto.hide();
        ignorarCambioTexto = true;
        try {
            cmbProducto.setValue(producto);
            editor.setText(producto);
            editor.positionCaret(producto.length());
        } finally {
            ignorarCambioTexto = false;
        }
        productoElegido(producto);
        Platform.runLater(this::enfocarDespuesDeProducto);
    }

    /** Después de Producto sigue Cédula (si se ve) o Cantidad, como antes. */
    private void enfocarDespuesDeProducto() {
        if (txtCedula.isVisible()) {
            txtCedula.requestFocus();
        } else {
            txtCantidad.requestFocus();
        }
    }

    private void autocompletarDatosPorProducto(String producto) {
        if (producto == null || producto.isBlank()) return;

        String textoProducto = producto.trim();

        log.debug("Autocompletando datos del producto");

        gastoService.buscarUltimoGastoPorProducto(textoProducto).ifPresentOrElse(
            gasto -> {
            	log.debug("Gasto anterior encontrado");
            	log.debug("Categoría: {} | Subcategoría: {}",
            	        gasto.getCategoria().getNombre(), gasto.getSubcategoria().getNombre());

                cargarCategoriasIniciales();
                cmbCategoria.setValue(gasto.getCategoria());
                cargarSubcategorias(gasto.getCategoria().getId());
                cmbSubcategoria.setValue(gasto.getSubcategoria());
                txtValorUnitario.setText(gasto.getValorUnitario().toString());
                txtCantidad.setText("");

                calcularTotal();

                Platform.runLater(() -> {
                    pausaFiltroProducto.stop(); // ya se eligió: la lista no se vuelve a abrir
                    ignorarCambioTexto = true;
                    cmbProducto.setValue(textoProducto);
                    cmbProducto.getEditor().setText(textoProducto);
                    cmbProducto.getEditor().positionCaret(textoProducto.length());
                    ignorarCambioTexto = false;

                    // ✅ SIEMPRE mantener foco en producto
                    cmbProducto.requestFocus();
                    log.debug("Foco mantenido en Producto");
                });

                productoNuevoYaConfigurado = true;
            },
            () -> {
                log.debug("No se encontró gasto anterior para este producto");
                productoNuevoYaConfigurado = false;
            }
        );
    }

    private void configurarGuardarConEnter() {
        txtCedula.setOnKeyPressed(event -> {
            if (event.getCode() == KeyCode.ENTER) {
                (txtNombre.isEditable() ? txtNombre : txtCantidad).requestFocus();
                event.consume();
            }
        });

        txtNombre.setOnKeyPressed(event -> {
            if (event.getCode() == KeyCode.ENTER) {
                txtCantidad.requestFocus();
                event.consume();
            }
        });

        txtCantidad.setOnKeyPressed(event -> {
            if (event.getCode() == KeyCode.ENTER) {
                txtValorUnitario.requestFocus();
                event.consume();
            }
        });

        txtValorUnitario.setOnKeyPressed(event -> {
            if (event.getCode() == KeyCode.ENTER) {
                handleGuardar();
                event.consume();
            }
        });
    }


    @FXML
    public void handleGuardar() {
    	log.debug("handleGuardar() ejecutado");

        String producto = obtenerProductoSeleccionado();

        if (producto == null || producto.trim().isBlank()) {
            mostrarAlerta("Validación", "Ingrese un producto", Alert.AlertType.WARNING);
            cmbProducto.requestFocus();
            return;
        }
        producto = producto.trim();

        try {
            if (!productoNuevoYaConfigurado) {
                boolean productoExiste = gastoService.existeProducto(producto);
                log.debug("Producto existe: {}", productoExiste);

                if (!productoExiste) {
                	log.debug("Producto nuevo, abriendo popup");

                    SeleccionProductoNueva resultado = mostrarPopupProductoNuevo(producto);

                    if (resultado == null) {
                    	log.debug("Popup cancelado");
                        return;
                    }

                    cargarCategoriasIniciales();
                    cmbCategoria.setValue(resultado.categoria);
                    cargarSubcategorias(resultado.categoria.getId());
                    cmbSubcategoria.setValue(resultado.subcategoria);

                    productoNuevoYaConfigurado = true;
                    ultimoProductoAutocompletado = producto;
                    productosYaUsados.add(producto); // ✅ Agregar al historial

                    log.debug("Popup completado. Categoría: {} | Subcategoría: {}",
                            resultado.categoria.getNombre(), resultado.subcategoria.getNombre());

                    txtCantidad.setText("");
                    
                    if (txtCedula.isVisible()) {
                        txtCedula.requestFocus();
                        return;
                    }

                    if (txtCantidad.getText() == null || txtCantidad.getText().trim().isEmpty()) {
                        mostrarAlerta("Validación", "Ingrese la cantidad", Alert.AlertType.WARNING);
                        txtCantidad.requestFocus();
                        return;
                    }

                    if (txtValorUnitario.getText() == null || txtValorUnitario.getText().trim().isEmpty()) {
                        mostrarAlerta("Validación", "Ingrese el valor unitario", Alert.AlertType.WARNING);
                        txtValorUnitario.requestFocus();
                        return;
                    }
                }
            } else {
            	log.debug("Producto ya configurado anteriormente, omitiendo popup");
            }

            if (cmbCategoria.getValue() == null) {
                mostrarAlerta("Validación", "Seleccione una categoría", Alert.AlertType.WARNING);
                cmbCategoria.requestFocus();
                return;
            }

            if (cmbSubcategoria.getValue() == null) {
                mostrarAlerta("Validación", "Seleccione una subcategoría", Alert.AlertType.WARNING);
                cmbSubcategoria.requestFocus();
                return;
            }

            if (txtCantidad.getText() == null || txtCantidad.getText().trim().isEmpty()) {
                mostrarAlerta("Validación", "Ingrese la cantidad", Alert.AlertType.WARNING);
                txtCantidad.requestFocus();
                return;
            }

            if (txtValorUnitario.getText() == null || txtValorUnitario.getText().trim().isEmpty()) {
                mostrarAlerta("Validación", "Ingrese el valor unitario", Alert.AlertType.WARNING);
                txtValorUnitario.requestFocus();
                return;
            }

            String cedula = null;
            String nombrePersona = null;
            if (txtCedula.isVisible()) {
                cedula = txtCedula.getText() == null ? "" : txtCedula.getText().trim();
                nombrePersona = txtNombre.getText() == null ? "" : txtNombre.getText().trim();
                if (cedula.isEmpty()) {
                    mostrarAlerta("Validación", "Ingrese la cédula de la persona", Alert.AlertType.WARNING);
                    txtCedula.requestFocus();
                    return;
                }
                if (nombrePersona.isEmpty()) {
                    mostrarAlerta("Validación", "Ingrese el nombre de la persona", Alert.AlertType.WARNING);
                    txtNombre.requestFocus();
                    return;
                }
                log.debug("Cédula ingresada para el gasto");
            }

            // ✅ Limpiar formato de moneda antes de guardar
            String valorUnitarioLimpio = txtValorUnitario.getText().replaceAll("[^0-9]", "");

            // CAMBIO 1: se guarda el resultado en la variable "guardado"
            Gasto guardado = gastoService.registrarGasto(
                usuarioId,
                cmbCategoria.getValue().getId(),
                cmbSubcategoria.getValue().getId(),
                producto,
                Integer.parseInt(txtCantidad.getText().trim()),
                new BigDecimal(valorUnitarioLimpio), // ✅ Usar valor limpio
                txtNotas.getText(),
                cedula,
                nombrePersona,
                fechaParaGuardar(),
                cmbMaquina.getValue() == null ? null : cmbMaquina.getValue().getId()
            );

            log.info("Gasto guardado exitosamente");

            // CAMBIO 2: calcula el aviso de presupuesto y lo muestra junto al aviso de gasto registrado
            String aviso = null;
            try {
                aviso = presupuestoService.avisoTrasGasto(guardado);
            } catch (Exception ex) {
            	log.warn("No se pudo calcular el aviso de presupuesto", ex);
            }
            cargarUltimosGastos();
            limpiarFormulario();
            avisosGasto.registrado(guardado, aviso);

        } catch (NumberFormatException e) {
            mostrarAlerta("Error", "Cantidad o valor inválido", Alert.AlertType.ERROR);
        } catch (Exception e) {
        	log.error("No se pudo guardar el gasto", e);
            mostrarAlerta("Error", "No se pudo guardar: " + CodigoError.texto(e), Alert.AlertType.ERROR);
        }
    }

    /** Máquinas activas para cargarles el gasto (DEC-058); vacío = gasto general del casino. */
    private void configurarMaquina() {
        try {
            List<Maquina> activas = new ArrayList<>(maquinaService.listarActivas());
            activas.sort(Comparator.comparing(Maquina::getCodigo));
            cmbMaquina.getItems().setAll(activas);
        } catch (Exception e) {
            log.warn("No se pudieron cargar las máquinas para el gasto", e);
        }
        StringConverter<Maquina> texto = new StringConverter<>() {
            @Override
            public String toString(Maquina m) {
                if (m == null) {
                    return "";
                }
                return m.getCodigo() + (m.getNombre() == null || m.getNombre().isBlank() ? "" : " · " + m.getNombre());
            }

            @Override
            public Maquina fromString(String s) {
                return null;
            }
        };
        cmbMaquina.setConverter(texto);
        // Botón para dejarlo otra vez como gasto general
        cmbMaquina.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.DELETE || e.getCode() == KeyCode.BACK_SPACE) {
                cmbMaquina.setValue(null);
            }
        });
    }

    @FXML
    public void handleLimpiar() {
        cmbCategoria.setValue(null);
        cmbSubcategoria.getItems().clear();
        cmbSubcategoria.setValue(null);
        limpiarFormulario();
    }

    private void limpiarFormulario() {
        productoNuevoYaConfigurado = false;
        // ✅ NO resetear productosYaUsados ni ultimoProductoAutocompletado
        // Esto permite que el historial se mantenga durante toda la sesión

        cmbProducto.getEditor().clear();
        cmbProducto.setValue(null);
        cmbProducto.getItems().clear();

        cmbCategoria.setValue(null);
        cmbSubcategoria.setValue(null);
        cmbSubcategoria.getItems().clear();

        txtCantidad.clear();
        txtValorUnitario.clear();
        txtValorTotal.setText("$ 0");
        txtNotas.clear();
        cmbMaquina.setValue(null);
        txtCedula.clear();
        txtNombre.clear();
        txtNombre.setEditable(true);

        Platform.runLater(() -> cmbProducto.requestFocus());

        log.debug("Formulario limpiado (historial de productos preservado)");
    }

    private void cargarCategoriasIniciales() {
        List<Categoria> categorias = categoriaService.listarCategorias();
        cmbCategoria.getItems().setAll(categorias);

        cmbCategoria.setOnAction(e -> {
            Categoria selected = cmbCategoria.getValue();
            if (selected != null) {
                cargarSubcategorias(selected.getId());
            }
        });
    }
    
    private void configurarMenuContextualTabla() {
        tblUltimosGastos.setRowFactory(tv -> {
            TableRow<Gasto> fila = new TableRow<>();

            MenuItem miEditar = new MenuItem("Editar");
            miEditar.setOnAction(e -> {
                if (!fila.isEmpty()) {
                    log.debug("Editar gasto desde últimos gastos, id={}", fila.getItem().getId());
                    gastoDialogos.editar(fila.getItem(), this::recargarTablaConservandoFiltros);
                }
            });

            MenuItem miEliminar = new MenuItem("Eliminar");
            miEliminar.setOnAction(e -> {
                if (!fila.isEmpty()) {
                    log.debug("Eliminar gasto desde últimos gastos, id={}", fila.getItem().getId());
                    gastoDialogos.eliminar(fila.getItem(), this::recargarTablaConservandoFiltros);
                }
            });

            ContextMenu menu = new ContextMenu(miEditar, miEliminar);
            fila.contextMenuProperty().bind(
                Bindings.when(fila.emptyProperty().or(edicionPermitida.not()))
                    .then((ContextMenu) null)
                    .otherwise(menu));
            return fila;
        });
    }

    private void cargarSubcategorias(Long categoriaId) {
        cmbSubcategoria.getItems().clear();
        List<Subcategoria> subcategorias = categoriaService.listarSubcategoriasPorCategoria(categoriaId);
        cmbSubcategoria.getItems().addAll(subcategorias);
    }

    private void configurarTabla() {
        tblUltimosGastos.setColumnResizePolicy(TableView.UNCONSTRAINED_RESIZE_POLICY);

        colFecha.setCellValueFactory(data -> new SimpleObjectProperty<>(data.getValue().getFecha()));
        colFecha.setCellFactory(col -> new TableCell<Gasto, LocalDate>() {
            private boolean editando = false;

            {
                setOnMouseClicked(ev -> {
                    if (ev.getButton() == MouseButton.PRIMARY && ev.getClickCount() == 2
                            && !isEmpty() && !editando && edicionPermitida.get()) {
                        iniciarEdicion();
                    }
                });
            }

            @Override
            protected void updateItem(LocalDate item, boolean empty) {
                super.updateItem(item, empty);
                if (!editando) {
                    setGraphic(null);
                    setText(empty || item == null ? null : item.format(Formatos.FECHA));
                }
            }

            private void iniciarEdicion() {
                Gasto gasto = getTableRow() == null ? null : getTableRow().getItem();
                if (gasto == null) {
                    return;
                }
                editando = true;
                DatePicker dp = new DatePicker(gasto.getFecha());
                SelectorFecha.configurar(dp);
                dp.setMaxWidth(Double.MAX_VALUE);
                setText(null);
                setGraphic(dp);

                boolean[] terminado = {false};
                Scene escena = getScene();
                AtomicReference<EventHandler<MouseEvent>> filtroClic =
                        new AtomicReference<>();

                Runnable cerrar = () -> {
                    if (escena != null && filtroClic.get() != null) {
                        escena.removeEventFilter(MouseEvent.MOUSE_PRESSED, filtroClic.get());
                    }
                    editando = false;
                    setGraphic(null);
                    setText(getItem() == null ? null : getItem().format(Formatos.FECHA));
                };
                Runnable guardar = () -> {
                    if (terminado[0]) {
                        return;
                    }
                    terminado[0] = true;
                    LocalDate leida = null;
                    try {
                        leida = dp.getConverter().fromString(dp.getEditor().getText());
                    } catch (RuntimeException ex) {
                        log.debug("Fecha escrita no válida; se deja la que tenía");
                    }
                    cerrar.run();
                    final LocalDate nueva = leida;
                    if (nueva == null || nueva.equals(gasto.getFecha())) {
                        return;
                    }
                    Platform.runLater(() -> {
                        try {
                            gastoService.actualizarFecha(gasto.getId(), nueva);
                        } catch (RuntimeException ex) {
                            log.error("No se pudo cambiar la fecha del gasto", ex);
                            mostrarAlerta("Cambiar fecha", CodigoError.texto(ex), Alert.AlertType.ERROR);
                        }
                        recargarTablaConservandoFiltros();
                    });
                };

                // Un clic en cualquier sitio fuera del selector de fecha cierra y guarda la edición
                filtroClic.set(ev -> {
                    Node n = ev.getPickResult().getIntersectedNode();
                    while (n != null && n != dp) {
                        n = n.getParent();
                    }
                    if (n == null && !dp.isShowing()) {
                        Platform.runLater(guardar);
                    }
                });
                if (escena != null) {
                    escena.addEventFilter(MouseEvent.MOUSE_PRESSED, filtroClic.get());
                }

                dp.getEditor().addEventFilter(KeyEvent.KEY_PRESSED, ke -> {
                    if (ke.getCode() == KeyCode.ENTER) {
                        ke.consume();
                        guardar.run();
                    } else if (ke.getCode() == KeyCode.ESCAPE) {
                        ke.consume();
                        terminado[0] = true;
                        cerrar.run();
                    }
                });
                dp.getEditor().focusedProperty().addListener((obs, antes, enfocado) -> {
                    if (!enfocado && !dp.isShowing()) {
                        guardar.run();
                    }
                });
                Platform.runLater(() -> {
                    dp.getEditor().requestFocus();
                    dp.getEditor().selectAll();
                });
            }
        });
        colHora.setCellValueFactory(data -> {
            Object h = data.getValue().getHora();
            String texto = h == null ? "" : String.valueOf(h);
            return new SimpleStringProperty(texto.length() > 8 ? texto.substring(0, 8) : texto);
        });
        // Se ve la hora y los minutos; el valor de la celda, que es el que se copia, conserva los segundos
        colHora.setCellFactory(col -> new TableCell<Gasto, String>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? "" : item.length() > 5 ? item.substring(0, 5) : item);
            }
        });
        colUsuario.setCellValueFactory(data -> new SimpleStringProperty(
                    data.getValue().getUsuario() == null ? "" : data.getValue().getUsuario().getUsername()));
        colBeneficiario.setCellValueFactory(d -> new SimpleStringProperty(textoBeneficiario(d.getValue())));
        colBeneficiario.setCellFactory(col -> {
            TableCell<Gasto, String> celda = new TableCell<>() {
                @Override
                protected void updateItem(String item, boolean empty) {
                    super.updateItem(item, empty);
                    setText(empty || item == null ? "" : item);
                }
            };
            celda.fontProperty().addListener((obs, anterior, nueva) -> recordarFuenteBeneficiario(nueva));
            recordarFuenteBeneficiario(celda.getFont());
            return celda;
        });
        colCategoria.setCellValueFactory(data -> new SimpleStringProperty(data.getValue().getCategoria().getNombre()));
        colProducto.setCellValueFactory(data -> new SimpleStringProperty(data.getValue().getProducto()));
        colCantidad.setCellValueFactory(new PropertyValueFactory<>("cantidad"));

        colValorUnitario.setCellValueFactory(new PropertyValueFactory<>("valorUnitario"));
        colValorUnitario.setCellFactory(col -> new TableCell<Gasto, BigDecimal>() {
            @Override
            protected void updateItem(BigDecimal item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? "" : pesosEnTabla(item));
            }
        });

        colTotal.setCellValueFactory(new PropertyValueFactory<>("valorTotal"));
        colTotal.setCellFactory(col -> new TableCell<Gasto, BigDecimal>() {
            @Override
            protected void updateItem(BigDecimal item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? "" : pesosEnTabla(item));
            }
        });

        colCantidad.setStyle("-fx-alignment: CENTER-RIGHT;");
        colValorUnitario.setStyle("-fx-alignment: CENTER-RIGHT;");
        colTotal.setStyle("-fx-alignment: CENTER-RIGHT; -fx-font-weight: bold;");
        // Sin esto, el texto queda unos píxeles más abajo que las cifras
        for (TableColumn<Gasto, ?> columna : List.of(colFecha, colHora, colProducto, colCategoria,
                colUsuario, colBeneficiario)) {
            columna.setStyle("-fx-alignment: CENTER-LEFT;");
        }
    }

    /** «$ 10.000»; si el valor tiene centavos, se muestran: «$ 10.000,50». */
    private static String pesosEnTabla(BigDecimal valor) {
        NumberFormat formato = NumberFormat.getCurrencyInstance(new Locale("es", "CO"));
        if (valor.stripTrailingZeros().scale() <= 0) {
            formato.setMaximumFractionDigits(0);
        }
        return formato.format(valor);
    }
    
    /** Solo los administradores pueden editar o eliminar gastos con clic derecho. */
    public void setEdicionPermitida(boolean permitida) {
        edicionPermitida.set(permitida);
    }


    /** Recarga la tabla después de editar o eliminar, sin perder los filtros de columna. */
    private void recargarTablaConservandoFiltros() {
        // Se difiere un instante: la recarga ocurre dentro del evento del clic derecho de una fila,
        // y cambiar el número de filas en ese momento puede dejar la tabla sin dibujar.
        Platform.runLater(() -> {
            try {
            	List<Gasto> gastos = consultarGastosDelRango();

                tblUltimosGastos.getSelectionModel().clearSelection();
                gastosMaestro.setAll(gastos);
                aplicarFiltros();

                // Se vuelve a asignar la lista para que la tabla reconstruya sus filas
                ObservableList<Gasto> items = tblUltimosGastos.getItems();
                tblUltimosGastos.setItems(null);
                tblUltimosGastos.setItems(items);
                tblUltimosGastos.refresh();

                log.info("Tabla de últimos gastos recargada: {} cargados, {} visibles, alto de la tabla {}",
                        gastos.size(), tblUltimosGastos.getItems().size(), Math.round(tblUltimosGastos.getHeight()));
            } catch (Exception e) {
                log.error("No se pudieron recargar los últimos gastos", e);
                AvisoError.operacion("No se pudieron cargar los gastos", e);
            }
        });
    }
    
    /** Pide a la base solo los gastos del rango Desde/Hasta (antes se traían todos y se recortaban en Java). */
    private List<Gasto> consultarGastosDelRango() {
        LocalDate desde = dpDesde.getValue();
        LocalDate hasta = dpHasta.getValue();
        if (!fechasConfiguradas) {
            // Arranque: initialize() carga la tabla antes de poner las fechas del filtro
            YearMonth mes = YearMonth.now();
            desde = mes.atDay(1);
            hasta = mes.atEndOfMonth();
        }
        // Un selector vacío significa "sin límite", igual que antes
        LocalDate d = desde != null ? desde : LocalDate.of(1900, 1, 1);
        LocalDate h = hasta != null ? hasta : LocalDate.of(9999, 12, 31);
        log.debug("Consultando gastos del {} al {}", d, h);
        long t0 = System.nanoTime();
        List<Gasto> gastos = gastoService.buscarTodosPorPeriodo(d, h);
        log.info("Gastos del rango cargados: {} filas en {} ms", gastos.size(), (System.nanoTime() - t0) / 1_000_000);
        return gastos;
    }

    private void cargarUltimosGastos() {
        log.debug("Cargando últimos gastos para usuario {}", usuarioId);

        try {
        	List<Gasto> gastos = consultarGastosDelRango();

            log.debug("Total de gastos obtenidos: {}", gastos.size());

            if (gastos.isEmpty()) {
                log.debug("No hay gastos registrados para el usuario {}", usuarioId);
            }

            seleccionados.clear();
            gastosMaestro.setAll(gastos);
            aplicarFiltros();

            actualizarTotal();

            log.debug("Tabla actualizada: {} items", tblUltimosGastos.getItems().size());

        } catch (Exception e) {
            log.error("No se pudieron cargar los últimos gastos", e);
            AvisoError.operacion("No se pudieron cargar los gastos", e);
        }
    }

    private SeleccionProductoNueva mostrarPopupProductoNuevo(String producto) {
        Dialog<SeleccionProductoNueva> dialog = new Dialog<>();
        dialog.setTitle("🆕 Producto Nuevo");
        dialog.setHeaderText(
            "El producto \"" + producto + "\" no existe.\n" +
            "Selecciona o crea su categoría y subcategoría:"
        );

        ButtonType btnGuardar = new ButtonType("Guardar", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(btnGuardar, ButtonType.CANCEL);

        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(15);
        grid.setPadding(new Insets(20));

        Label lblCategoria = new Label("Categoría:");
        ComboBox<Categoria> cmbCat = new ComboBox<>();
        cmbCat.setPromptText("Selecciona categoría");
        cmbCat.setMaxWidth(Double.MAX_VALUE);
        cmbCat.getItems().setAll(categoriaService.listarCategorias());

        TextField txtNuevaCat = new TextField();
        txtNuevaCat.setPromptText("Nueva categoría");
        txtNuevaCat.setMaxWidth(Double.MAX_VALUE);
        txtNuevaCat.setVisible(false);
        txtNuevaCat.setManaged(false);

        CheckBox chkNuevaCat = new CheckBox("Crear nueva categoría");

        Label lblSubcat = new Label("Subcategoría:");
        ComboBox<Subcategoria> cmbSub = new ComboBox<>();
        cmbSub.setPromptText("Selecciona subcategoría");
        cmbSub.setMaxWidth(Double.MAX_VALUE);
        cmbSub.setDisable(true);

        TextField txtNuevaSub = new TextField();
        txtNuevaSub.setPromptText("Nueva subcategoría");
        txtNuevaSub.setMaxWidth(Double.MAX_VALUE);
        txtNuevaSub.setVisible(false);
        txtNuevaSub.setManaged(false);
        txtNuevaSub.setDisable(true);

        CheckBox chkNuevaSub = new CheckBox("Crear nueva subcategoría");
        chkNuevaSub.setDisable(true);

        grid.add(lblCategoria, 0, 0);
        grid.add(cmbCat, 1, 0);
        grid.add(txtNuevaCat, 1, 0);
        grid.add(chkNuevaCat, 1, 1);
        grid.add(lblSubcat, 0, 2);
        grid.add(cmbSub, 1, 2);
        grid.add(txtNuevaSub, 1, 2);
        grid.add(chkNuevaSub, 1, 3);

        dialog.getDialogPane().setContent(grid);

        chkNuevaCat.selectedProperty().addListener((obs, was, is) -> {
            if (is) {
                cmbCat.setVisible(false);
                cmbCat.setManaged(false);
                txtNuevaCat.setVisible(true);
                txtNuevaCat.setManaged(true);
                txtNuevaCat.requestFocus();
                cmbSub.getItems().clear();
                cmbSub.setDisable(true);
                chkNuevaSub.setDisable(true);
            } else {
                txtNuevaCat.setVisible(false);
                txtNuevaCat.setManaged(false);
                cmbCat.setVisible(true);
                cmbCat.setManaged(true);
                txtNuevaCat.clear();
            }
        });

        chkNuevaSub.selectedProperty().addListener((obs, was, is) -> {
            if (is) {
                cmbSub.setVisible(false);
                cmbSub.setManaged(false);
                txtNuevaSub.setVisible(true);
                txtNuevaSub.setManaged(true);
                txtNuevaSub.setDisable(false);
                txtNuevaSub.requestFocus();
            } else {
                txtNuevaSub.setVisible(false);
                txtNuevaSub.setManaged(false);
                cmbSub.setVisible(true);
                cmbSub.setManaged(true);
                txtNuevaSub.clear();
            }
        });

        cmbCat.setOnAction(e -> {
            Categoria cat = cmbCat.getValue();
            if (cat != null) {
                List<Subcategoria> subs = categoriaService.listarSubcategoriasPorCategoria(cat.getId());
                cmbSub.getItems().setAll(subs);
                cmbSub.setDisable(false);
                chkNuevaSub.setDisable(false);
                if (!subs.isEmpty()) cmbSub.getSelectionModel().selectFirst();
            }
        });

        txtNuevaCat.textProperty().addListener((obs, old, nue) -> {
            boolean ok = nue != null && !nue.trim().isEmpty();
            cmbSub.setDisable(!ok);
            txtNuevaSub.setDisable(!ok);
            chkNuevaSub.setDisable(!ok);
            if (ok) cmbSub.getItems().clear();
        });

        Node btnOk = dialog.getDialogPane().lookupButton(btnGuardar);
        btnOk.setDisable(true);

        Runnable validar = () -> {
            boolean catOk = chkNuevaCat.isSelected()
                ? (txtNuevaCat.getText() != null && !txtNuevaCat.getText().trim().isEmpty())
                : cmbCat.getValue() != null;

            boolean subOk = chkNuevaSub.isSelected()
                ? (txtNuevaSub.getText() != null && !txtNuevaSub.getText().trim().isEmpty())
                : cmbSub.getValue() != null;

            btnOk.setDisable(!(catOk && subOk));
        };

        cmbCat.valueProperty().addListener((o,a,b) -> validar.run());
        cmbSub.valueProperty().addListener((o,a,b) -> validar.run());
        txtNuevaCat.textProperty().addListener((o,a,b) -> validar.run());
        txtNuevaSub.textProperty().addListener((o,a,b) -> validar.run());
        chkNuevaCat.selectedProperty().addListener((o,a,b) -> validar.run());
        chkNuevaSub.selectedProperty().addListener((o,a,b) -> validar.run());

        dialog.setResultConverter(bt -> {
            if (bt != btnGuardar) return null;

            try {
                Categoria cat = chkNuevaCat.isSelected()
                    ? categoriaService.crearSiNoExiste(txtNuevaCat.getText().trim())
                    : cmbCat.getValue();

                Subcategoria sub = chkNuevaSub.isSelected()
                    ? categoriaService.crearSubcategoriaSiNoExiste(cat.getId(), txtNuevaSub.getText().trim())
                    : cmbSub.getValue();

                return new SeleccionProductoNueva(cat, sub);
            } catch (Exception e) {
            	log.error("No se pudo crear la categoría o subcategoría del producto nuevo", e);
            	AvisoError.operacion("No se pudo crear la categoría", e);
                return null;
            }
        });

        return dialog.showAndWait().orElse(null);
    }

    private void mostrarAlerta(String titulo, String mensaje, Alert.AlertType tipo) {
        Avisos.mostrar(tipo, titulo, mensaje);
    }

    private String obtenerProductoSeleccionado() {
        String producto = null;

        if (cmbProducto.getValue() != null && !cmbProducto.getValue().isBlank()) {
            producto = cmbProducto.getValue();
            log.debug("Producto obtenido de ComboBox.getValue()");
        }
        else if (cmbProducto.getEditor().getText() != null && !cmbProducto.getEditor().getText().isBlank()) {
            producto = cmbProducto.getEditor().getText();
            log.debug("Producto obtenido de Editor.getText()");
        }

        if (producto != null) {
            producto = producto.trim().replaceAll("\\s+", " ");
            log.debug("Producto normalizado");
        }

        return producto;
    }

    private void configurarValidacionCedula() {
        txtCedula.textProperty().addListener((obs, oldVal, newVal) -> {
            if (newVal != null && !newVal.matches("\\d*")) {
                txtCedula.setText(oldVal);
            }
        });
        txtCedula.textProperty().addListener((obs, oldVal, newVal) -> autocompletarNombre(newVal));
    }

    public void setUsuarioActual(String username) {
        usuarioService.buscarPorUsername(username).ifPresent(u -> this.usuarioId = u.getId());
        cargarUltimosGastos();
    }

    private void autocompletarNombre(String cedula) {
        if (cedula != null && !cedula.trim().isEmpty()) {
            Optional<String> nombre = gastoService.buscarNombrePorCedula(cedula.trim());
            if (nombre.isPresent()) {
                txtNombre.setText(nombre.get());
                txtNombre.setEditable(false);
                return;
            }
        }
        if (!txtNombre.isEditable()) {
            txtNombre.clear();
        }
        txtNombre.setEditable(true);
    }

    // ✅ NUEVO: Configurar formato de moneda en tiempo real
    private void configurarFormatoMoneda() {
        NumberFormat formatoPeso = NumberFormat.getInstance(new Locale("es", "CO"));
        formatoPeso.setGroupingUsed(true);

        // Formateador en tiempo real para Valor Unitario
        txtValorUnitario.textProperty().addListener((obs, oldVal, newVal) -> {
            // Evitar loop infinito
            if (formateandoMoneda) {
                return;
            }

            if (newVal == null || newVal.isEmpty()) {
                return;
            }

            // Quitar todo excepto números
            String soloNumeros = newVal.replaceAll("[^0-9]", "");

            if (soloNumeros.isEmpty()) {
                formateandoMoneda = true;
                txtValorUnitario.setText("");
                formateandoMoneda = false;
                return;
            }

            // Formatear el número
            try {
                long numero = Long.parseLong(soloNumeros);
                String formateado = "$ " + formatoPeso.format(numero);

                // Solo actualizar si el formato es diferente
                if (!newVal.equals(formateado)) {
                    formateandoMoneda = true;

                    // Guardar posición del cursor relativa al final
                    int posicionCursor = txtValorUnitario.getCaretPosition();
                    int distanciaDelFinal = newVal.length() - posicionCursor;

                    // Actualizar texto
                    txtValorUnitario.setText(formateado);

                    // Restaurar cursor
                    int nuevaPosicion = formateado.length() - distanciaDelFinal;
                    nuevaPosicion = Math.max(2, Math.min(nuevaPosicion, formateado.length())); // Mínimo después de "$ "

                    txtValorUnitario.positionCaret(nuevaPosicion);

                    formateandoMoneda = false;
                }

            } catch (NumberFormatException e) {
                // Si hay error, no hacer nada
            	log.warn("Error formateando el valor unitario: {}", e.getMessage());
            }
        });

        log.debug("Formato de moneda configurado");
    }

    
    /** Sugiere clientes mientras se escribe la cédula; al escoger uno se llenan cédula y nombre. */
    private void configurarCedulaAutocomplete() {
        txtCedula.textProperty().addListener((obs, antes, nuevo) -> {
            if (eligiendoCedula) {
                return;
            }
            if (!txtCedula.isVisible() || nuevo == null || nuevo.isBlank()) {
                menuCedulas.hide();
                return;
            }
            String escrito = nuevo.trim();
            List<Cliente> clientes = gastoService.buscarClientesPorCedula(escrito);
            if (clientes.isEmpty()
                    || (clientes.size() == 1 && clientes.get(0).getCedula().equals(escrito))) {
                menuCedulas.hide();
                return;
            }

            menuCedulas.getItems().clear();
            for (Cliente c : clientes) {
                MenuItem item = new MenuItem(c.getCedula() + " - " + c.getNombre());
                item.setOnAction(e -> {
                    eligiendoCedula = true;
                    try {
                        txtCedula.setText(c.getCedula());
                    } finally {
                        eligiendoCedula = false;
                    }
                    txtCedula.positionCaret(txtCedula.getText().length());
                    (txtNombre.isEditable() ? txtNombre : txtCantidad).requestFocus();
                });
                menuCedulas.getItems().add(item);
            }
            if (!menuCedulas.isShowing()) {
                menuCedulas.show(txtCedula, Side.BOTTOM, 0, 0);
            }
        });

        txtCedula.focusedProperty().addListener((obs, antes, enfocado) -> {
            if (!enfocado) {
                menuCedulas.hide();
            }
        });
    }

    private void configurarCampoCedula() {
        cmbCategoria.valueProperty().addListener((obs, oldVal, newVal) -> {
            verificarMostrarCampoCedula();
        });

        cmbSubcategoria.valueProperty().addListener((obs, oldVal, newVal) -> {
            verificarMostrarCampoCedula();
        });
    }

    private void verificarMostrarCampoCedula() {
        boolean mostrar = false;

        Categoria categoria = cmbCategoria.getValue();
        Subcategoria subcategoria = cmbSubcategoria.getValue();

        if (categoria != null && subcategoria != null) {
            String nombreCategoria = categoria.getNombre();
            String nombreSubcategoria = subcategoria.getNombre();

            String sub = nombreSubcategoria.toLowerCase();
            mostrar = nombreCategoria.equalsIgnoreCase("Beneficios Clientes")
                    && (sub.contains("bono") || sub.contains("parqueo")
                        || sub.contains("parqueadero") || sub.contains("bingo"));
        }

        lblCedula.setVisible(mostrar);
        lblCedula.setManaged(mostrar);
        txtCedula.setVisible(mostrar);
        txtCedula.setManaged(mostrar);
        lblNombre.setVisible(mostrar);
        lblNombre.setManaged(mostrar);
        txtNombre.setVisible(mostrar);
        txtNombre.setManaged(mostrar);

        if (!mostrar) {
            txtCedula.clear();
            txtNombre.clear();
            txtNombre.setEditable(true);
        }

        log.debug("Campo cédula: {}", mostrar ? "VISIBLE" : "OCULTO");
    }

    private static class SeleccionProductoNueva {
        final Categoria categoria;
        final Subcategoria subcategoria;

        SeleccionProductoNueva(Categoria c, Subcategoria s) {
            this.categoria = c;
            this.subcategoria = s;
        }
    }

 // ✅ AGREGAR estos métodos en RegistroGastoController.java

    private void configurarCopiaPegadoTabla() {
        // Habilitar selección múltiple
        tblUltimosGastos.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);
        tblUltimosGastos.getSelectionModel().setCellSelectionEnabled(true);

        tblUltimosGastos.setOnKeyPressed(event -> {
            // Detectar Ctrl+C
            if (event.isControlDown() && event.getCode() == KeyCode.C) {
                copiarSeleccionAlPortapapeles();
                event.consume();
            }
        });
    }

    private void actualizarTotal() {
        BigDecimal suma = tblUltimosGastos.getItems().stream()
            .map(Gasto::getValorTotal)
            .filter(Objects::nonNull)
            .reduce(BigDecimal.ZERO, BigDecimal::add);
        lblTotalGastos.setText(
            NumberFormat.getCurrencyInstance(new Locale("es", "CO")).format(suma));
    }
    
    // ==================== DETALLE DEL GASTO SELECCIONADO ====================

    /** Al seleccionar un gasto se muestra su resumen en la barra de total. */
    @SuppressWarnings("rawtypes")
    private void configurarDetalleGasto() {
        tblUltimosGastos.getSelectionModel().getSelectedCells()
            .addListener((ListChangeListener<TablePosition>) c -> actualizarDetalleGasto());
        actualizarDetalleGasto();
    }

    @SuppressWarnings("rawtypes")
    private void actualizarDetalleGasto() {
        if (lblDetalleGasto == null) {
            return;
        }
        ObservableList<Gasto> items = tblUltimosGastos.getItems();
        Set<Integer> filas = new HashSet<>();
        for (TablePosition pos : tblUltimosGastos.getSelectionModel().getSelectedCells()) {
            filas.add(pos.getRow());
        }
        // Solo se muestra cuando hay exactamente un gasto seleccionado
        if (items == null || filas.size() != 1) {
            lblDetalleGasto.setText("");
            return;
        }
        int fila = filas.iterator().next();
        if (fila < 0 || fila >= items.size()) {
            lblDetalleGasto.setText("");
            return;
        }
        Gasto g = items.get(fila);
        String fecha = g.getFecha() == null ? "" : g.getFecha().toString();
        String categoria = g.getCategoria() == null ? "" : g.getCategoria().getNombre();
        String total = g.getValorTotal() == null ? "" : fmtMoneda.format(g.getValorTotal());
        lblDetalleGasto.setText("Fecha: " + fecha + " | " + categoria
                + " | " + g.getProducto() + " | Cant: " + g.getCantidad()
                + " | Total: " + total);
        log.debug("Detalle mostrado del gasto id={}", g.getId());
    }

    private void configurarFiltros() {
        gastosFiltrados = new FilteredList<>(gastosMaestro, g -> true);
        SortedList<Gasto> ordenados = new SortedList<>(gastosFiltrados);
        ordenados.comparatorProperty().bind(tblUltimosGastos.comparatorProperty());
        tblUltimosGastos.setItems(ordenados);

        agregarFiltro(colFecha, "Fecha", g -> String.valueOf(g.getFecha()));
        agregarFiltro(colHora, "Hora", g -> {
            Object h = g.getHora();
            String t = h == null ? "" : String.valueOf(h);
            return t.length() > 5 ? t.substring(0, 5) : t;
        });
        agregarFiltro(colUsuario, "Registrado por",
                    g -> g.getUsuario() == null ? "" : g.getUsuario().getUsername());
        agregarFiltro(colCategoria, "Categoría", g -> g.getCategoria().getNombre());
        agregarFiltro(colProducto, "Producto", g -> g.getProducto());
        agregarFiltro(colCantidad, "Cant", g -> String.valueOf(g.getCantidad()));
        agregarFiltro(colValorUnitario, "V. Unit",
            g -> g.getValorUnitario() == null ? "" : fmtMoneda.format(g.getValorUnitario()));
        agregarFiltro(colTotal, "Total",
            g -> g.getValorTotal() == null ? "" : fmtMoneda.format(g.getValorTotal()));
        agregarFiltro(colBeneficiario, "Beneficiario", g -> textoBeneficiario(g));
    }

    private void agregarFiltro(TableColumn<Gasto, ?> col, String titulo, Function<Gasto, String> extractor) {
        Label lbl = new Label(titulo);
        lbl.setStyle("-fx-font-weight: bold;");
        Button btn = new Button("▼");
        btn.setFocusTraversable(false);
        btn.setStyle(ESTILO_FILTRO_NORMAL);
        btn.setOnAction(e -> mostrarMenuFiltro(col, btn));

        HBox caja = new HBox(4, lbl, btn);
        caja.setAlignment(Pos.CENTER);
        col.setText("");
        col.setGraphic(caja);

        // El título nunca se corta con «…»: la columna mide al menos lo que ocupa el
        // encabezado (título + botón + 8 px de margen a cada lado, 4 px más en las columnas
        // de cifras y aire para el redondeo de la escala de Windows).
        // Se recalcula cuando la letra y el botón ya tienen su tamaño real (CSS y escala).
        lbl.setMinWidth(Region.USE_PREF_SIZE);
        btn.setMinWidth(Region.USE_PREF_SIZE);
        Runnable ajustarAncho = () -> {
            double necesario = Math.ceil(caja.prefWidth(-1) + 30);
            if (col.getMinWidth() < necesario) {
                col.setMinWidth(necesario);
            }
            if (col.getPrefWidth() < necesario) {
                col.setPrefWidth(necesario);
            }
        };
        lbl.fontProperty().addListener(o -> ajustarAncho.run());
        btn.widthProperty().addListener(o -> ajustarAncho.run());

        extractores.put(col, extractor);
        botonesFiltro.put(col, btn);
    }

    private static final String ESTILO_FILTRO_NORMAL =
        "-fx-padding: 0 4 0 4; -fx-font-size: 10px; -fx-background-color: transparent; -fx-text-fill: -text-muted; -fx-cursor: hand;";
    private static final String ESTILO_FILTRO_ACTIVO =
        "-fx-padding: 0 4 0 4; -fx-font-size: 10px; -fx-background-color: -primary-suave; -fx-text-fill: -primary; -fx-font-weight: bold; -fx-cursor: hand;";

    /** El filtro compara los mismos valores de siempre; aquí solo se escriben como se ven en la tabla. */
    private String etiquetaFiltro(TableColumn<Gasto, ?> col, String valor) {
        if (valor.isEmpty()) {
            return "(vacío)";
        }
        if (col == colFecha && valor.matches("\\d{4}-\\d{2}-\\d{2}")) {
            return LocalDate.parse(valor).format(Formatos.FECHA);
        }
        if (col == colValorUnitario || col == colTotal) {
            return valor.replaceAll(",00$", "");
        }
        return valor;
    }

    private void mostrarMenuFiltro(TableColumn<Gasto, ?> col, Button anchor) {
        Function<Gasto, String> ext = extractores.get(col);
        TreeSet<String> valores = gastosMaestro.stream()
            .map(g -> { String v = ext.apply(g); return v == null ? "" : v; })
            .collect(Collectors.toCollection(TreeSet::new));
        Set<String> actuales = seleccionados.containsKey(col)
            ? new HashSet<>(seleccionados.get(col)) : new HashSet<>(valores);

        TextField buscar = new TextField();
        buscar.setPromptText("Buscar...");
        CheckBox chkTodo = new CheckBox("(Seleccionar todo)");
        chkTodo.setSelected(actuales.containsAll(valores));
        VBox lista = new VBox(4);
        lista.setPadding(new Insets(4));
        ScrollPane sp = new ScrollPane(lista);
        sp.setFitToWidth(true);
        sp.setPrefHeight(200);
        sp.setPrefWidth(230);
        Button ok = new Button("Aceptar");
        Button limpiar = new Button("Limpiar filtro");
        HBox botones = new HBox(8, ok, limpiar);
        VBox contenido = new VBox(8, buscar, chkTodo, sp, botones);
        contenido.setPadding(new Insets(8));

        ContextMenu menu = new ContextMenu();
        CustomMenuItem item = new CustomMenuItem(contenido, false);
        menu.getItems().add(item);

        Runnable[] refrescar = new Runnable[1];
        refrescar[0] = () -> {
            String q = buscar.getText() == null ? "" : buscar.getText().trim().toLowerCase();
            lista.getChildren().clear();
            for (String v : valores) {
                String etiqueta = etiquetaFiltro(col, v);
                if (!q.isEmpty() && !etiqueta.toLowerCase().contains(q)) continue;
                CheckBox cb = new CheckBox(etiqueta);
                cb.setSelected(actuales.contains(v));
                cb.selectedProperty().addListener((o, a, sel) -> {
                    if (sel) actuales.add(v); else actuales.remove(v);
                });
                lista.getChildren().add(cb);
            }
        };
        buscar.textProperty().addListener((o, a, b) -> refrescar[0].run());
        chkTodo.setOnAction(e -> {
            for (Node n : lista.getChildren()) ((CheckBox) n).setSelected(chkTodo.isSelected());
        });
        ok.setOnAction(e -> {
            if (actuales.containsAll(valores)) seleccionados.remove(col);
            else seleccionados.put(col, new HashSet<>(actuales));
            menu.hide();
            aplicarFiltros();
        });
        limpiar.setOnAction(e -> {
            seleccionados.remove(col);
            menu.hide();
            aplicarFiltros();
        });

        refrescar[0].run();
        menu.show(anchor, Side.BOTTOM, 0, 0);
    }
    
    // ==================== FILTRO DE FECHAS ====================
    private static final DateTimeFormatter FMT_AVISO =
        Formatos.FECHA;

    /** Último día del mes anterior a hoy (hoy 01/11 -> 31/10). */
    private LocalDate fechaCierreMesAnterior() {
        return LocalDate.now().withDayOfMonth(1).minusDays(1);
    }

    /** null = el gasto queda con la fecha de hoy; con la casilla marcada, el último día del mes anterior. */
    private LocalDate fechaParaGuardar() {
        return chkMesAnterior.isSelected() ? fechaCierreMesAnterior() : null;
    }

    private void configurarFiltroFechas() {
        SelectorFecha.configurar(dpDesde);
        SelectorFecha.configurar(dpHasta);
        YearMonth actual = YearMonth.now();
        dpDesde.setValue(actual.atDay(1));
        dpHasta.setValue(actual.atEndOfMonth());
        dpDesde.valueProperty().addListener((o, a, b) -> alCambiarRango());
        dpHasta.valueProperty().addListener((o, a, b) -> alCambiarRango());

        lblAvisoMesAnterior.managedProperty().bind(chkMesAnterior.selectedProperty());
        lblAvisoMesAnterior.visibleProperty().bind(chkMesAnterior.selectedProperty());
        lblAvisoMesAnterior.setText("Se guardarán con fecha "
                + fechaCierreMesAnterior().format(FMT_AVISO));
        chkMesAnterior.selectedProperty().addListener((o, a, marcada) -> {
            YearMonth m = marcada ? YearMonth.now().minusMonths(1)
                                            : YearMonth.now();
            ponerRangoFechas(m.atDay(1), m.atEndOfMonth());
        });
        fechasConfiguradas = true;
        aplicarFiltros();
    }
    
    /** Al cambiar Desde/Hasta se consulta la base de nuevo; ponerRangoFechas ya recarga por su cuenta. */
    private void alCambiarRango() {
        if (cambiandoRango) {
            return;
        }
        cargarUltimosGastos();
    }

    private void ponerRangoFechas(LocalDate desde, LocalDate hasta) {
        LocalDate actual = dpDesde.getValue();
        cambiandoRango = true;
        try {
            // Orden que nunca deja Desde > Hasta, ni un instante
            if (actual == null || desde.isAfter(actual)) {
                dpHasta.setValue(hasta);
                dpDesde.setValue(desde);
            } else {
                dpDesde.setValue(desde);
                dpHasta.setValue(hasta);
            }
        } finally {
            cambiandoRango = false;
        }
        cargarUltimosGastos();
    }

    private YearMonth mesFiltrado() {
        LocalDate d = dpDesde.getValue() != null ? dpDesde.getValue() : LocalDate.now();
        return YearMonth.from(d);
    }

    @FXML private void handleFechasAnterior() {
        YearMonth m = mesFiltrado().minusMonths(1);
        ponerRangoFechas(m.atDay(1), m.atEndOfMonth());
    }

    @FXML private void handleFechasEsteMes() {
        YearMonth m = YearMonth.now();
        ponerRangoFechas(m.atDay(1), m.atEndOfMonth());
    }

    @FXML private void handleFechasSiguiente() {
        YearMonth m = mesFiltrado().plusMonths(1);
        ponerRangoFechas(m.atDay(1), m.atEndOfMonth());
    }

    private void aplicarFiltros() {
        if (gastosFiltrados == null) return;
        LocalDate desde = dpDesde == null ? null : dpDesde.getValue();
        LocalDate hasta = dpHasta == null ? null : dpHasta.getValue();
        gastosFiltrados.setPredicate(g -> {
            LocalDate fechaGasto = g.getFecha();
            if (desde != null && fechaGasto != null && fechaGasto.isBefore(desde)) return false;
            if (hasta != null && fechaGasto != null && fechaGasto.isAfter(hasta)) return false;
            for (Map.Entry<TableColumn<Gasto, ?>, Set<String>> f : seleccionados.entrySet()) {
                String v = extractores.get(f.getKey()).apply(g);
                if (!f.getValue().contains(v == null ? "" : v)) return false;
            }
            return true;
        });
        botonesFiltro.forEach((c, b) ->
            b.setStyle(seleccionados.containsKey(c) ? ESTILO_FILTRO_ACTIVO : ESTILO_FILTRO_NORMAL));
        actualizarTotal();
        actualizarDetalleGasto();
        actualizarColumnaBeneficiario();
        Platform.runLater(() -> {
            tblUltimosGastos.scrollToColumnIndex(0);
//            tblUltimosGastos.scrollToColumnIndex(0);
            tblUltimosGastos.scrollTo(0);
            programarAjusteAnchoBeneficiario();
        });
    }
    
    /** Junta varias peticiones de ajuste en una sola ejecución. */
    private void programarAjusteAnchoBeneficiario() {
        if (ajusteAnchoPendiente) {
            return;
        }
        ajusteAnchoPendiente = true;
        Platform.runLater(() -> {
            ajusteAnchoPendiente = false;
            ajustarAnchoBeneficiario();
        });
    }
    
    /** Ajusta el ancho de Beneficiario al nombre más largo que se está mostrando. */
    private void ajustarAnchoBeneficiario() {
        if (gastosFiltrados == null) {
            return;
        }
        Font fuente = fuenteCeldaBeneficiario != null ? fuenteCeldaBeneficiario : Font.getDefault();
        Font fuenteTitulo = Font.font(fuente.getFamily(), FontWeight.BOLD, fuente.getSize());

        // Mínimo: lo que ocupa el encabezado (título + botón de filtro + márgenes)
        double minimo = anchoTexto("Beneficiario", fuenteTitulo) + 54;

        // Se miden solo los nombres distintos, para no frenar la tabla
        Set<String> nombres = new HashSet<>();
        for (Gasto g : gastosFiltrados) {
            String t = textoBeneficiario(g);
            if (t != null && !t.isEmpty()) {
                nombres.add(t);
            }
        }
        double masAncho = 0;
        for (String nombre : nombres) {
            masAncho = Math.max(masAncho, anchoTexto(nombre, fuente));
        }

        // Nombre más largo + margen de la celda, sin pasar de 700 px
        double deseado = Math.min(700, Math.max(minimo, masAncho + 40));
        colBeneficiario.setMinWidth(minimo);
        colBeneficiario.setPrefWidth(deseado);
        log.debug("Ancho de Beneficiario ajustado a {} px ({} nombres distintos)",
            Math.round(deseado), nombres.size());
    }

    /** La celda avisa su letra real; solo recalcula cuando esa letra cambia. */
    private void recordarFuenteBeneficiario(Font fuente) {
        if (fuente != null && !fuente.equals(fuenteCeldaBeneficiario)) {
            fuenteCeldaBeneficiario = fuente;
            programarAjusteAnchoBeneficiario();
        }
    }

    private double anchoTexto(String texto, Font fuente) {
        Text medidor = new Text(texto);
        medidor.setFont(fuente);
        return medidor.getLayoutBounds().getWidth();
    }

    private String textoBeneficiario(Gasto g) {
        String nom = g.getNombrePersona() == null ? "" : g.getNombrePersona().trim();
        String ced = g.getCedula() == null ? "" : g.getCedula().trim();
        if (nom.isEmpty() && ced.isEmpty()) return "";
        if (ced.isEmpty()) return nom;
        if (nom.isEmpty()) return ced;
        return nom + " (" + ced + ")";
    }

    // Muestra la columna solo si alguna fila visible tiene beneficiario
    // (o si hay un filtro activo en ella, para no dejarlo atrapado)
    private void actualizarColumnaBeneficiario() {
        boolean hay = gastosFiltrados != null && gastosFiltrados.stream()
                .anyMatch(g -> !textoBeneficiario(g).isEmpty());
        colBeneficiario.setVisible(hay || seleccionados.containsKey(colBeneficiario));
    
        
    }

    @SuppressWarnings("rawtypes")
    private void copiarSeleccionAlPortapapeles() {
        StringBuilder clipboardString = new StringBuilder();

        // Obtener todas las posiciones seleccionadas
        ObservableList<TablePosition> posList = tblUltimosGastos.getSelectionModel().getSelectedCells();

        if (posList.isEmpty()) {
            return;
        }

        // Organizar por fila y columna
        int previousRow = -1;

        for (TablePosition pos : posList) {
            int currentRow = pos.getRow();

            // Si cambió de fila, agregar salto de línea
            if (previousRow != -1 && previousRow != currentRow) {
                clipboardString.append("\n");
            }

            // Si es la misma fila pero no es la primera celda, agregar tabulador
            if (previousRow == currentRow && clipboardString.length() > 0) {
                clipboardString.append("\t");
            }

            // Obtener el dato de la celda
            Object cellData = pos.getTableColumn().getCellData(currentRow);

            if (cellData != null) {
                clipboardString.append(cellData.toString());
            }

            previousRow = currentRow;
        }

        // Copiar al portapapeles
        final ClipboardContent content = new ClipboardContent();
        content.putString(clipboardString.toString());
        Clipboard.getSystemClipboard().setContent(content);

        log.debug("Copiadas {} celdas", posList.size());
    }

    // ✅ LLAMAR este método en initialize(), agregar esta línea:
    // configurarCopiaPegadoTabla();
}