package com.misgastos.controller;

import com.misgastos.service.ControlPermisos;
import com.misgastos.model.Ventana;
import com.misgastos.diagnostico.CodigoError;
import com.misgastos.util.AvisoExportacion;
import com.misgastos.util.NombreArchivo;
import com.misgastos.model.Lectura;
import com.misgastos.model.Maquina;
import com.misgastos.service.FueraServicioService;
import com.misgastos.service.LecturaService;
import com.misgastos.service.MaquinaService;
import com.misgastos.util.CeldaElegir;
import com.misgastos.util.CeldaPuntos;
import com.misgastos.util.CopiarTabla;
import com.misgastos.util.FiltroExcel;
import com.misgastos.util.SelectorFecha;
import com.misgastos.service.MaquinaImportService;
import com.misgastos.service.MaquinaExportService;
import javafx.stage.FileChooser;
import java.io.File;
import javafx.scene.control.TabPane;
import javafx.geometry.Pos;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.binding.Bindings;
import javafx.collections.FXCollections;
import javafx.collections.ListChangeListener;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Insets;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.Modality;
import javafx.stage.Stage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import com.misgastos.util.Formatos;
import com.misgastos.util.Avisos;
import com.misgastos.util.Toast;
import com.misgastos.util.Visibilidad;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Slf4j
@Component
public class GestionMaquinasController {

    @FXML private TextField txtBuscar;
    @FXML private Tab tabActivas;
    @FXML private Tab tabBajas;
    @FXML private Tab tabParametros;
    @FXML private ParametrosLiquidacionController parametrosLiquidacionController;

    @FXML private TableView<Maquina> tablaActivas;
    @FXML private TableColumn<Maquina, String> colActCodigo;
    @FXML private TableColumn<Maquina, String> colActDenominacion;
    @FXML private TableColumn<Maquina, String> colActFechaAlta;
    
    @FXML private TableView<Maquina> tablaBajas;
    @FXML private TableColumn<Maquina, String> colBajaCodigo;
    @FXML private TableColumn<Maquina, String> colBajaDenominacion;
    @FXML private TableColumn<Maquina, String> colBajaFecha;
    @FXML private TableColumn<Maquina, String> colBajaMotivo;
    
    @FXML private TableColumn<Maquina, String> colActNombre;
    @FXML private TableColumn<Maquina, String> colActSerial;
    @FXML private TableColumn<Maquina, String> colActJuego;
    @FXML private TableColumn<Maquina, String> colBajaNombre;
    @FXML private TableColumn<Maquina, String> colBajaJuego;
    @FXML private TableColumn<Maquina, String> colBajaIn;
    @FXML private TableColumn<Maquina, String> colBajaOut;
    @FXML private TableColumn<Maquina, String> colBajaPrem;
    @FXML private TableColumn<Maquina, String> colActIn;
    @FXML private TableColumn<Maquina, String> colActOut;
    @FXML private TableColumn<Maquina, String> colActPrem;
    @FXML private TabPane tabPane;
    @FXML private TextField txtBuscarBajas;
    @FXML private TableColumn<Maquina, Void> colActElegir;
    @FXML private TableColumn<Maquina, Void> colActAcciones;
    @FXML private TableColumn<Maquina, Void> colBajaElegir;
    @FXML private TableColumn<Maquina, Void> colBajaAcciones;
    @FXML private Button btnEditar;
    @FXML private Button btnFueraServicio;
    @FXML private Button btnDarDeBaja;
    @FXML private Button btnReactivar;
    @FXML private Button btnEliminar;
    @FXML private Label lblResumenActivas;
    @FXML private Label lblFueraHoy;
    @FXML private Label lblResumenBajas;
    
    @Autowired
    private ControlPermisos controlPermisos;

    @Autowired
    private MaquinaService maquinaService;

    @Autowired
    private FueraServicioService fueraServicioService;
    
    @Autowired
    private LecturaService lecturaService;

    @Autowired
    private MaquinaImportService importService;
    

    @Autowired
    private MaquinaExportService exportService;
    
    private final Map<Long, Lectura> ultimasLecturas = new HashMap<>();

    @Autowired
    private ApplicationContext springContext;

    private final ObservableList<Maquina> activas = FXCollections.observableArrayList();
    private final ObservableList<Maquina> bajas = FXCollections.observableArrayList();
    /** Máquinas fuera de servicio hoy: solo para la etiqueta y el resumen. */
    private Set<Long> fueraHoy = Set.of();
    private FilteredList<Maquina> activasFiltradas;
    private FilteredList<Maquina> bajasFiltradas;
    private FiltroExcel<Maquina> filtroActivas;
    private FiltroExcel<Maquina> filtroBajas;

    private final DateTimeFormatter dateFormatter = Formatos.FECHA;
    private final NumberFormat currencyFormat;

    public GestionMaquinasController() {
        DecimalFormatSymbols symbols = new DecimalFormatSymbols(new Locale("es", "CO"));
        symbols.setGroupingSeparator('.');
        symbols.setDecimalSeparator(',');
        this.currencyFormat = new DecimalFormat("$ #,##0", symbols);
    }

    @FXML
    public void initialize() {
        log.debug("Inicializando gestión de máquinas");

        configurarListasFiltradas();
        configurarTablaActivas();
        permitirSeleccionMultiple();
        configurarTablaBajas();
        mostrarTextoCompletoAlPasar();
        configurarFiltrosColumnas();
        configurarMenus();
        configurarColumnasDeFila();
        configurarBotones();
        configurarBusqueda();
        configurarParametros();

        cargarDatos();
    }

    private void permitirSeleccionMultiple() {
        tablaActivas.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);
    }
    
    private void configurarListasFiltradas() {
        activasFiltradas = new FilteredList<>(activas, m -> true);
        bajasFiltradas = new FilteredList<>(bajas, m -> true);
        // La búsqueda de texto filtra primero; los filtros ▼ de los encabezados trabajan sobre
        // ese resultado y conservan lo que esté marcado al buscar o recargar.
        filtroActivas = new FiltroExcel<>(tablaActivas, visibles -> alFiltrar(tablaActivas));
        filtroBajas = new FiltroExcel<>(tablaBajas, visibles -> alFiltrar(tablaBajas));
        activasFiltradas.addListener((ListChangeListener<Maquina>) c ->
                filtroActivas.actualizarDatos(new ArrayList<>(activasFiltradas)));
        bajasFiltradas.addListener((ListChangeListener<Maquina>) c ->
                filtroBajas.actualizarDatos(new ArrayList<>(bajasFiltradas)));
    }

    /** Botón ▼ de filtro en cada encabezado, igual que en la lista de gastos. */
    /** Juego y nombre largos se cortan con «…»: al pasar el mouse se ve el texto completo. */
    private void mostrarTextoCompletoAlPasar() {
        for (TableColumn<Maquina, String> col : List.of(colActNombre, colActJuego, colBajaNombre, colBajaJuego,
                colBajaMotivo)) {
            col.setCellFactory(c -> new TableCell<>() {
                @Override
                protected void updateItem(String texto, boolean vacio) {
                    super.updateItem(texto, vacio);
                    boolean hay = !vacio && texto != null && !texto.isBlank();
                    setText(hay ? texto : null);
                    setTooltip(hay ? new Tooltip(texto) : null);
                }
            });
        }
    }

    private void configurarFiltrosColumnas() {
        filtroActivas.agregar(colActCodigo, "Código", m -> String.valueOf(m.getCodigo()));
        filtroActivas.agregar(colActNombre, "Nombre", m -> texto(m.getNombre()));
        filtroActivas.agregar(colActSerial, "Serial", m -> texto(m.getSerial()));
        filtroActivas.agregar(colActJuego, "Juego", m -> texto(m.getJuego()));
        filtroActivas.agregar(colActDenominacion, "Denomin.", m -> formatearMoneda(m.getDenominacion()));
        filtroActivas.agregar(colActIn, "Contador IN", m -> contadorBaja(m, 0));
        filtroActivas.agregar(colActOut, "Contador OUT", m -> contadorBaja(m, 1));
        filtroActivas.agregar(colActPrem, "PREM", m -> contadorBaja(m, 2));
        filtroActivas.agregar(colActFechaAlta, "Fecha de alta", m -> formatearFecha(m.getFechaAlta()));

        filtroBajas.agregar(colBajaCodigo, "Código", m -> String.valueOf(m.getCodigo()));
        filtroBajas.agregar(colBajaNombre, "Nombre", m -> texto(m.getNombre()));
        filtroBajas.agregar(colBajaJuego, "Juego", m -> texto(m.getJuego()));
        filtroBajas.agregar(colBajaDenominacion, "Denomin.", m -> formatearMoneda(m.getDenominacion()));
        filtroBajas.agregar(colBajaFecha, "Fecha de baja", m -> formatearFecha(m.getFechaBaja()));
        filtroBajas.agregar(colBajaIn, "Contador IN", m -> contadorBaja(m, 0));
        filtroBajas.agregar(colBajaOut, "Contador OUT", m -> contadorBaja(m, 1));
        filtroBajas.agregar(colBajaPrem, "PREM", m -> contadorBaja(m, 2));
        filtroBajas.agregar(colBajaMotivo, "Motivo", m -> texto(m.getMotivoBaja()));
    }

    private void configurarParametros() {
        tabParametros.setOnSelectionChanged(e -> {
            if (tabParametros.isSelected()) {
                parametrosLiquidacionController.recargar();
            }
        });
    }

    private void configurarBusqueda() {
        txtBuscarBajas.textProperty().bindBidirectional(txtBuscar.textProperty());
        txtBuscar.textProperty().addListener((obs, anterior, nuevo) -> filtrar(nuevo));
    }

    /** Al cambiar la lista se quita lo elegido: un botón nunca actúa sobre una máquina que ya no se ve. */
    private void alFiltrar(TableView<Maquina> tabla) {
        tabla.getSelectionModel().clearSelection();
        actualizarResumen();
    }

    private void configurarColumnasDeFila() {
        colActElegir.setCellFactory(c -> new CeldaElegir<>("Elegir máquina"));
        colBajaElegir.setCellFactory(c -> new CeldaElegir<>("Elegir máquina"));
        colActAcciones.setCellFactory(c -> new CeldaPuntos<>());
        colBajaAcciones.setCellFactory(c -> new CeldaPuntos<>());
        colActCodigo.setCellFactory(c -> new CeldaCodigo());
        colActPrem.setCellFactory(c -> new CeldaPrem());
        colBajaPrem.setCellFactory(c -> new CeldaPrem());
    }

    /** Código con la etiqueta «Fuera» si hoy está fuera de servicio. */
    private final class CeldaCodigo extends TableCell<Maquina, String> {
        private final Label etiqueta = new Label("Fuera");

        CeldaCodigo() {
            etiqueta.getStyleClass().addAll("insignia", "maq-fuera");
            etiqueta.setTooltip(new Tooltip("Fuera de servicio hoy"));
            setContentDisplay(ContentDisplay.RIGHT);
        }

        @Override
        protected void updateItem(String codigo, boolean vacio) {
            super.updateItem(codigo, vacio);
            setText(vacio ? null : codigo);
            Maquina m = vacio || getTableRow() == null ? null : getTableRow().getItem();
            setGraphic(m != null && fueraHoy.contains(m.getId()) ? etiqueta : null);
        }
    }

    /** Los premios en cero se ven más suaves. */
    private static final class CeldaPrem extends TableCell<Maquina, String> {
        @Override
        protected void updateItem(String valor, boolean vacio) {
            super.updateItem(valor, vacio);
            setText(vacio ? null : valor);
            getStyleClass().remove("maq-suave");
            if (!vacio && "$ 0".equals(valor)) {
                getStyleClass().add("maq-suave");
            }
        }
    }

    private void configurarBotones() {
        var activasElegidas = tablaActivas.getSelectionModel().getSelectedItems();
        var bajasElegidas = tablaBajas.getSelectionModel().getSelectedItems();
        btnEditar.disableProperty().bind(Bindings.size(activasElegidas).isNotEqualTo(1));
        btnFueraServicio.disableProperty().bind(Bindings.size(activasElegidas).isNotEqualTo(1));
        btnDarDeBaja.disableProperty().bind(Bindings.isEmpty(activasElegidas));
        btnReactivar.disableProperty().bind(Bindings.size(bajasElegidas).isNotEqualTo(1));
        btnEliminar.disableProperty().bind(Bindings.isEmpty(bajasElegidas));
        Visibilidad.mostrar(btnEliminar, controlPermisos.puedeAdministrar(Ventana.MAQUINAS));
        activasElegidas.addListener((ListChangeListener<Maquina>) c -> actualizarResumen());
        bajasElegidas.addListener((ListChangeListener<Maquina>) c -> actualizarResumen());
    }

    private void actualizarResumen() {
        lblResumenActivas.setText(resumen(tablaActivas, activas));
        lblResumenBajas.setText(resumen(tablaBajas, bajas));
        long fuera = activas.stream().filter(m -> fueraHoy.contains(m.getId())).count();
        lblFueraHoy.setText(fuera == 0 ? "" : fuera + " fuera de servicio hoy");
    }

    private static String resumen(TableView<Maquina> tabla, List<Maquina> todas) {
        int elegidas = tabla.getSelectionModel().getSelectedItems().size();
        return tabla.getItems().size() + " de " + todas.size() + " máquina(s)"
                + (elegidas == 0 ? "" : "  ·  " + elegidas + " elegida(s)");
    }

    /** Si no se pueden leer los periodos, la lista se muestra igual, sin etiquetas. */
    private void cargarFueraHoy() {
        try {
            LocalDate hoy = LocalDate.now();
            fueraHoy = Set.copyOf(fueraServicioService.diasFuera(hoy, hoy, hoy).keySet());
        } catch (Exception e) {
            fueraHoy = Set.of();
            log.warn("No se pudo consultar qué máquinas están fuera de servicio hoy", e);
        }
    }

    @FXML
    private void handleEditar() {
        Maquina m = tablaActivas.getSelectionModel().getSelectedItem();
        if (m != null) {
            abrirModal(m);
        }
    }

    @FXML
    private void handleReactivarElegida() {
        Maquina m = tablaBajas.getSelectionModel().getSelectedItem();
        if (m != null) {
            handleReactivar(m);
        }
    }

    @FXML
    private void handleDarDeBajaElegidas() {
        List<Maquina> elegidas = new ArrayList<>(tablaActivas.getSelectionModel().getSelectedItems());
        if (elegidas.size() == 1) {
            handleDarDeBaja(elegidas.get(0));
        } else if (elegidas.size() > 1) {
            handleDarDeBajaVarias(elegidas);
        }
    }

    @FXML
    private void handleEliminarElegidas() {
        List<Maquina> elegidas = new ArrayList<>(tablaBajas.getSelectionModel().getSelectedItems());
        if (elegidas.size() == 1) {
            handleEliminar(elegidas.get(0));
        } else if (elegidas.size() > 1) {
            handleEliminarVarias(elegidas);
        }
    }

    // ==================== TABLAS ====================

    private void configurarTablaActivas() {
        colActIn.setCellValueFactory(c -> new SimpleStringProperty(contadorBaja(c.getValue(), 0)));
        colActOut.setCellValueFactory(c -> new SimpleStringProperty(contadorBaja(c.getValue(), 1)));
        colActPrem.setCellValueFactory(c -> new SimpleStringProperty(contadorBaja(c.getValue(), 2)));
    	colActCodigo.setCellValueFactory(c ->
                new SimpleStringProperty(String.valueOf(c.getValue().getCodigo())));
        colActNombre.setCellValueFactory(c -> new SimpleStringProperty(texto(c.getValue().getNombre())));
        colActSerial.setCellValueFactory(c -> new SimpleStringProperty(texto(c.getValue().getSerial())));
        colActJuego.setCellValueFactory(c -> new SimpleStringProperty(texto(c.getValue().getJuego())));
        colActDenominacion.setCellValueFactory(c ->
                new SimpleStringProperty(formatearMoneda(c.getValue().getDenominacion())));
        colActFechaAlta.setCellValueFactory(c ->
                new SimpleStringProperty(formatearFecha(c.getValue().getFechaAlta())));

    }

    private void configurarTablaBajas() {
        colBajaCodigo.setCellValueFactory(c ->
                new SimpleStringProperty(String.valueOf(c.getValue().getCodigo())));
        colBajaNombre.setCellValueFactory(c -> new SimpleStringProperty(texto(c.getValue().getNombre())));
        colBajaJuego.setCellValueFactory(c -> new SimpleStringProperty(texto(c.getValue().getJuego())));
        colBajaDenominacion.setCellValueFactory(c ->
                new SimpleStringProperty(formatearMoneda(c.getValue().getDenominacion())));
        colBajaFecha.setCellValueFactory(c ->
                new SimpleStringProperty(formatearFecha(c.getValue().getFechaBaja())));
        colBajaMotivo.setCellValueFactory(c -> {
            String motivo = c.getValue().getMotivoBaja();
            return new SimpleStringProperty(motivo == null ? "" : motivo);
        });

        colBajaIn.setCellValueFactory(c -> new SimpleStringProperty(contadorBaja(c.getValue(), 0)));
        colBajaOut.setCellValueFactory(c -> new SimpleStringProperty(contadorBaja(c.getValue(), 1)));
        colBajaPrem.setCellValueFactory(c -> new SimpleStringProperty(contadorBaja(c.getValue(), 2)));
    }

    // ==================== DATOS Y FILTRO ====================

    private void cargarDatos() {
        try {
            List<Maquina> nuevasActivas = maquinaService.listarActivas();
            List<Maquina> nuevasBajas = maquinaService.listarBajas();

            // Primero las últimas lecturas: los filtros de los encabezados leen los contadores
            // en cuanto cambian las listas.
            ultimasLecturas.clear();
            List<Maquina> todas = new ArrayList<>(nuevasActivas);
            todas.addAll(nuevasBajas);
            for (Maquina m : todas) {
                Lectura u = lecturaService.ultimaLectura(m.getId());
                if (u != null) {
                    ultimasLecturas.put(m.getId(), u);
                }
            }

            cargarFueraHoy();
            activas.setAll(nuevasActivas);
            bajas.setAll(nuevasBajas);
            
            tabActivas.setText("Activas (" + activas.size() + ")");
            tabBajas.setText("Bajas (" + bajas.size() + ")");
            actualizarResumen();

            log.debug("Máquinas cargadas: {} activas, {} de baja", activas.size(), bajas.size());
        } catch (Exception e) {
            mostrarError("Error al cargar datos", CodigoError.texto(e));
            log.error("No se pudieron cargar las máquinas", e);
        }
    }
    
    /** Último contador de la máquina (0 = In, 1 = Out, 2 = Prem); vacío si no tiene lecturas. */
    private String contadorBaja(Maquina m, int cual) {
        Lectura u = ultimasLecturas.get(m.getId());
        if (u == null) {
            return "";
        }
        long valor = cual == 0 ? u.getContadorIn() : cual == 1 ? u.getContadorOut() : u.getContadorPrem();
        return currencyFormat.format(valor);
    }

    private void filtrar(String texto) {
        String t = texto == null ? "" : texto.trim().toLowerCase();

        activasFiltradas.setPredicate(m -> t.isEmpty() || coincide(m, t));

        bajasFiltradas.setPredicate(m -> {
            if (t.isEmpty() || coincide(m, t)) {
                return true;
            }
            return m.getMotivoBaja() != null && m.getMotivoBaja().toLowerCase().contains(t);
        });
    }

    private boolean coincide(Maquina m, String t) {
        return String.valueOf(m.getCodigo()).contains(t)
                || texto(m.getNombre()).toLowerCase().contains(t)
                || texto(m.getSerial()).toLowerCase().contains(t)
                || texto(m.getJuego()).toLowerCase().contains(t);
    }

    private String texto(String valor) {
        return valor == null ? "" : valor;
    }

    // ==================== ACCIONES ====================

    @FXML
    private void handleNueva() {
        abrirModal(null);
    }

    @FXML
    private void handleRefresh() {
        txtBuscar.clear();
        cargarDatos();
    }
    
    @FXML
    private void handleImportar() {
        FileChooser selector = new FileChooser();
        selector.setTitle("Elegir Excel de máquinas");
        selector.getExtensionFilters().add(
            new FileChooser.ExtensionFilter("Excel (*.xlsx, *.xls)", "*.xlsx", "*.xls"));
        File archivo = selector.showOpenDialog(tablaActivas.getScene().getWindow());
        if (archivo == null) {
            return;
        }

        MaquinaImportService.VistaPrevia vista;
        try {
            vista = importService.analizar(archivo);
        } catch (Exception e) {
            log.error("No se pudo leer el Excel de máquinas: {}", archivo.getName(), e);
            mostrarError("No se pudo leer el archivo",
                "Revisa que sea un Excel válido y que no esté abierto en otro programa.\n\n" + CodigoError.texto(e));
            return;
        }

        StringBuilder detalle = new StringBuilder();
        if (!vista.problemas().isEmpty()) {
            detalle.append("Filas con problema (no se importan):\n")
                   .append(String.join("\n", vista.problemas()));
        }
        if (!vista.yaExisten().isEmpty()) {
            if (detalle.length() > 0) {
                detalle.append("\n\n");
            }
            detalle.append("Códigos que ya existen (se omiten): ")
                   .append(vista.yaExisten().stream().map(String::valueOf)
                       .collect(Collectors.joining(", ")));
        }

        int fichas = vista.fichas().size();
        String resumen = "Máquinas nuevas: " + vista.nuevas().size() + "\n"
            + "Ya existen (se omiten): " + vista.yaExisten().size()
            + (fichas > 0 ? " · de ellas, fichas a actualizar: " + fichas : "") + "\n"
            + "Filas con problema (no se importan): " + vista.problemas().size() + "\n"
            + (vista.traeContadores()
                ? "El archivo trae contadores: se guardan como lectura inicial."
                : "El archivo no trae contadores: quedan en cero.");

        if (vista.nuevas().isEmpty() && fichas > 0) {
            // Solo fichas de máquinas que ya existen (DEC-058): una celda vacía no borra lo que ya tienen
            Dialog<ButtonType> soloFichas = new Dialog<>();
            soloFichas.setTitle("Importar máquinas");
            soloFichas.setHeaderText("Archivo: " + archivo.getName());
            Label texto = new Label(resumen + "\n\nSe actualiza la ficha (marca, modelo, fabricante, fecha y valor "
                + "de compra) de " + fichas + (fichas == 1 ? " máquina" : " máquinas")
                + ". Una celda vacía no borra lo que ya tienen.");
            texto.setWrapText(true);
            texto.setMaxWidth(460);
            VBox caja = new VBox(texto);
            caja.setPadding(new Insets(10));
            soloFichas.getDialogPane().setContent(caja);
            if (detalle.length() > 0) {
                TextArea area = new TextArea(detalle.toString());
                area.setEditable(false);
                area.setPrefRowCount(8);
                soloFichas.getDialogPane().setExpandableContent(area);
            }
            ButtonType actualizar = new ButtonType("Actualizar fichas", ButtonBar.ButtonData.OK_DONE);
            soloFichas.getDialogPane().getButtonTypes().addAll(actualizar, ButtonType.CANCEL);
            Optional<ButtonType> r = soloFichas.showAndWait();
            if (r.isEmpty() || r.get() != actualizar) {
                return;
            }
            MaquinaImportService.Resultado res = importService.aplicar(vista, LocalDate.now());
            cargarDatos();
            Alert fin = new Alert(res.errores().isEmpty() ? Alert.AlertType.INFORMATION : Alert.AlertType.WARNING);
            fin.setTitle("Importación lista");
            fin.setHeaderText(null);
            fin.setContentText("Fichas actualizadas: " + res.fichas()
                + (res.errores().isEmpty() ? "" : "\nCon error: " + res.errores().size()));
            if (!res.errores().isEmpty()) {
                TextArea area = new TextArea(String.join("\n", res.errores()));
                area.setEditable(false);
                area.setPrefRowCount(8);
                fin.getDialogPane().setExpandableContent(area);
                fin.getDialogPane().setExpanded(true);
            }
            fin.showAndWait();
            return;
        }

        if (vista.nuevas().isEmpty()) {
            Alert nada = new Alert(Alert.AlertType.INFORMATION);
            nada.setTitle("Nada para importar");
            nada.setHeaderText(null);
            nada.setContentText(resumen + "\n\nNo hay máquinas nuevas para guardar.");
            if (detalle.length() > 0) {
                TextArea area = new TextArea(detalle.toString());
                area.setEditable(false);
                area.setPrefRowCount(10);
                nada.getDialogPane().setExpandableContent(area);
                nada.getDialogPane().setExpanded(true);
            }
            nada.showAndWait();
            return;
        }

        Dialog<ButtonType> dialogo = new Dialog<>();
        dialogo.setTitle("Importar máquinas");
        dialogo.setHeaderText("Archivo: " + archivo.getName());

        DatePicker dpFecha = new DatePicker(LocalDate.now());
        SelectorFecha.configurar(dpFecha);
        HBox filaFecha = new HBox(8, new Label("Fecha de alta:"), dpFecha);
        filaFecha.setAlignment(Pos.CENTER_LEFT);
        VBox contenido = new VBox(12, new Label(resumen), filaFecha);
        contenido.setPadding(new Insets(10));
        dialogo.getDialogPane().setContent(contenido);

        if (detalle.length() > 0) {
            TextArea area = new TextArea(detalle.toString());
            area.setEditable(false);
            area.setPrefRowCount(8);
            dialogo.getDialogPane().setExpandableContent(area);
            dialogo.getDialogPane().setExpanded(true);
        }

        ButtonType importar = new ButtonType("Importar", ButtonBar.ButtonData.OK_DONE);
        dialogo.getDialogPane().getButtonTypes().addAll(importar, ButtonType.CANCEL);

        Optional<ButtonType> resp = dialogo.showAndWait();
        if (resp.isEmpty() || resp.get() != importar) {
            log.info("Importación de máquinas cancelada por el usuario");
            return;
        }
        LocalDate fecha = dpFecha.getValue();
        if (fecha == null) {
            mostrarError("Fecha de alta", "Escoge la fecha de alta y vuelve a importar.");
            return;
        }

        MaquinaImportService.Resultado resultado = importService.aplicar(vista, fecha);
        cargarDatos();

        Alert fin = new Alert(resultado.errores().isEmpty()
            ? Alert.AlertType.INFORMATION : Alert.AlertType.WARNING);
        fin.setTitle("Importación lista");
        fin.setHeaderText(null);
        fin.setContentText("Máquinas creadas: " + resultado.creadas()
            + (resultado.fichas() > 0 ? "\nFichas guardadas: " + resultado.fichas() : "")
            + (resultado.errores().isEmpty() ? "" : "\nCon error: " + resultado.errores().size()));
        if (!resultado.errores().isEmpty()) {
            TextArea area = new TextArea(String.join("\n", resultado.errores()));
            area.setEditable(false);
            area.setPrefRowCount(8);
            fin.getDialogPane().setExpandableContent(area);
            fin.getDialogPane().setExpanded(true);
        }
        fin.showAndWait();
    }
    
    @FXML
    private void handleFueraServicio() {
        List<Maquina> seleccion = new ArrayList<>(tablaActivas.getSelectionModel().getSelectedItems());
        if (seleccion.size() != 1) {
            mostrarError("Fuera de servicio", "Elija una sola máquina en la lista de activas.");
            return;
        }
        DialogoFueraServicio.abrir(tablaActivas, seleccion.get(0), fueraServicioService);
        cargarFueraHoy();
        tablaActivas.refresh();
        actualizarResumen();
    }

    @FXML
    private void handleCambiarFecha() {
        List<Maquina> seleccion = new ArrayList<>(tablaActivas.getSelectionModel().getSelectedItems());

        Dialog<ButtonType> dialogo = new Dialog<>();
        dialogo.setTitle("Cambiar fecha de alta");
        dialogo.setHeaderText("Mueve la fecha de alta y su lectura inicial");

        ToggleGroup grupo = new ToggleGroup();
        RadioButton rbSeleccion = new RadioButton("Solo las seleccionadas (" + seleccion.size() + ")");
        RadioButton rbTodas = new RadioButton("Todas las activas (" + activas.size() + ")");
        rbSeleccion.setToggleGroup(grupo);
        rbTodas.setToggleGroup(grupo);
        if (seleccion.isEmpty()) {
            rbSeleccion.setDisable(true);
            rbTodas.setSelected(true);
        } else {
            rbSeleccion.setSelected(true);
        }

        DatePicker dpFecha = new DatePicker(LocalDate.now());
        SelectorFecha.configurar(dpFecha);
        HBox filaFecha = new HBox(8, new Label("Nueva fecha de alta:"), dpFecha);
        filaFecha.setAlignment(Pos.CENTER_LEFT);

        VBox contenido = new VBox(12, rbSeleccion, rbTodas, filaFecha);
        contenido.setPadding(new Insets(10));
        dialogo.getDialogPane().setContent(contenido);
        dialogo.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);

        if (dialogo.showAndWait().orElse(ButtonType.CANCEL) != ButtonType.OK) {
            return;
        }
        LocalDate fecha = dpFecha.getValue();
        if (fecha == null) {
            mostrarError("Fecha de alta", "Elige una fecha.");
            return;
        }

        List<Maquina> destino = rbTodas.isSelected() ? new ArrayList<>(activas) : seleccion;
        Alert confirmar = new Alert(Alert.AlertType.CONFIRMATION,
                "Se cambiará la fecha de alta de " + destino.size() + " máquina(s) a "
                + fecha.format(dateFormatter) + ".\n\nTambién se moverá su lectura inicial.\n¿Continuar?",
                ButtonType.YES, ButtonType.NO);
        confirmar.setHeaderText(null);
        if (confirmar.showAndWait().orElse(ButtonType.NO) != ButtonType.YES) {
            return;
        }

        try {
            List<Long> ids = destino.stream().map(Maquina::getId).toList();
            int cambiadas = maquinaService.cambiarFechaAlta(ids, fecha);
            log.info("Fecha de alta cambiada desde la pantalla: {} máquina(s)", cambiadas);
            Alert listo = new Alert(Alert.AlertType.INFORMATION,
                    "Fecha de alta cambiada en " + cambiadas + " máquina(s).");
            listo.setHeaderText(null);
            listo.showAndWait();
            cargarDatos();
        } catch (Exception e) {
            log.error("No se pudo cambiar la fecha de alta", e);
            mostrarError("No se pudo cambiar la fecha", CodigoError.texto(e));
        }
    }

    private void handleDarDeBaja(Maquina maquina) {
        Dialog<ButtonType> dialogo = new Dialog<>();
        dialogo.setTitle("Dar de baja la máquina");
        dialogo.setHeaderText("Máquina " + maquina.getCodigo());

        DatePicker dpFecha = new DatePicker();
        SelectorFecha.configurar(dpFecha);
        dpFecha.setValue(LocalDate.now());
        dpFecha.setMaxWidth(Double.MAX_VALUE);
        TextField txtMotivo = new TextField();
        txtMotivo.setPromptText("Motivo de la baja");
        Label lblError = new Label();
        lblError.setStyle("-fx-text-fill: -danger;");

        VBox contenido = new VBox(8,
                new Label("Fecha de baja:"), dpFecha,
                new Label("Motivo:"), txtMotivo,
                lblError);
        contenido.setPadding(new Insets(10));

        dialogo.getDialogPane().setContent(contenido);
        dialogo.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        dialogo.getDialogPane().getStylesheets().add(
                getClass().getResource("/css/styles.css").toExternalForm());

        Button ok = (Button) dialogo.getDialogPane().lookupButton(ButtonType.OK);
        ok.addEventFilter(ActionEvent.ACTION, ev -> {
            if (dpFecha.getValue() == null) {
                lblError.setText("Seleccione la fecha de baja");
                ev.consume();
            } else if (txtMotivo.getText() == null || txtMotivo.getText().isBlank()) {
                lblError.setText("Escriba el motivo de la baja");
                ev.consume();
            }
        });

        Optional<ButtonType> resultado = dialogo.showAndWait();
        if (resultado.isPresent() && resultado.get() == ButtonType.OK) {
            try {
                maquinaService.darDeBaja(maquina.getId(), dpFecha.getValue(), txtMotivo.getText());
                cargarDatos();
                Toast.exito("Máquina dada de baja", "Código " + maquina.getCodigo());
            } catch (Exception e) {
                mostrarError("Error al dar de baja", CodigoError.texto(e));
                log.error("No se pudo dar de baja la máquina {}", maquina.getId(), e);
            }
        }
    }

    private void handleReactivar(Maquina maquina) {
        Alert confirmacion = new Alert(Alert.AlertType.CONFIRMATION);
        confirmacion.setTitle("Confirmar reactivación");
        confirmacion.setHeaderText("¿Reactivar la máquina " + maquina.getCodigo() + "?");
        confirmacion.setContentText("Volverá a aparecer en el ingreso de contadores. "
                + "Su historial se conserva.");

        Optional<ButtonType> resultado = confirmacion.showAndWait();
        if (resultado.isPresent() && resultado.get() == ButtonType.OK) {
            try {
                maquinaService.reactivar(maquina.getId());
                cargarDatos();
                Toast.exito("Máquina reactivada", "Código " + maquina.getCodigo());
            } catch (Exception e) {
                mostrarError("Error al reactivar", CodigoError.texto(e));
                log.error("No se pudo reactivar la máquina {}", maquina.getId(), e);
            }
        }
    }
    
    private void handleEliminar(Maquina maquina) {
        long lecturas = maquinaService.contarLecturas(maquina.getId());

        Alert confirmacion = new Alert(Alert.AlertType.CONFIRMATION);
        confirmacion.setTitle("Eliminar definitivamente");
        confirmacion.setHeaderText("¿Eliminar la máquina " + maquina.getCodigo() + " para siempre?");
        confirmacion.setContentText(lecturas > 0
                ? "También se borrarán sus " + lecturas + " lectura(s) y dejará de salir en los informes. "
                  + "Esto no se puede deshacer."
                : "Esto no se puede deshacer.");

        Optional<ButtonType> resultado = confirmacion.showAndWait();
        if (resultado.isPresent() && resultado.get() == ButtonType.OK) {
            try {
                maquinaService.eliminarDefinitivamente(maquina.getId());
                cargarDatos();
                Toast.exito("Máquina eliminada", "Código " + maquina.getCodigo());
            } catch (Exception e) {
                mostrarError("Error al eliminar", CodigoError.texto(e));
                log.error("No se pudo eliminar la máquina {}", maquina.getId(), e);
            }
        }
    }

    private void abrirModal(Maquina maquina) {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/modal-maquina.fxml"));
            loader.setControllerFactory(springContext::getBean);

            Parent root = loader.load();

            ModalMaquinaController controller = loader.getController();
            controller.setMaquina(maquina);
            controller.setContadoresBloqueados(false);
            controller.setOnGuardarCallback(this::cargarDatos);

            Stage stage = new Stage();
            stage.setTitle(maquina == null ? "Ingresar máquina" : "Editar máquina");
            stage.initModality(Modality.APPLICATION_MODAL);
            stage.setScene(new Scene(root));
            stage.setResizable(false);

            String css = getClass().getResource("/css/styles.css").toExternalForm();
            stage.getScene().getStylesheets().add(css);

            stage.showAndWait();

        } catch (Exception e) {
            mostrarError("Error al abrir la ventana", CodigoError.texto(e));
            log.error("No se pudo abrir el modal de máquina", e);
        }
    }
    
    @FXML
    private void handleExportar() {
        File archivo = NombreArchivo.elegir(tablaActivas.getScene().getWindow(), "Exportar máquinas a Excel",
                NombreArchivo.armar("Máquinas", String.valueOf(LocalDate.now())), "xlsx");
        if (archivo == null) {
            return;
        }
        try {
            exportService.exportar(new ArrayList<>(activas), new ArrayList<>(bajas), archivo);
            AvisoExportacion.mostrar(tablaActivas.getScene().getWindow(), "Máquinas exportadas",
                    "Excel  ·  " + activas.size() + " activas y " + bajas.size() + " de baja", archivo);
        } catch (Exception e) {
            log.error("No se pudieron exportar las máquinas a Excel", e);
            mostrarError("No se pudo exportar",
                    "Revisa que el archivo no esté abierto en otro programa.\n\n" + CodigoError.texto(e));
        }
    }

    // ==================== UTILIDADES ====================

    private String formatearMoneda(BigDecimal valor) {
        if (valor == null) return "$ 0";
        return currencyFormat.format(valor.longValue());
    }

    private String formatearFecha(LocalDate fecha) {
        return fecha == null ? "" : fecha.format(dateFormatter);
    }

    private void mostrarError(String titulo, String mensaje) {
        Avisos.mostrar(Alert.AlertType.ERROR, titulo, mensaje);
    }
    
    /** Clic derecho: actúa sobre todas las filas seleccionadas (Ctrl+clic, Shift+clic o Ctrl+A). */
    private void configurarMenus() {
        tablaActivas.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);
        tablaBajas.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);

        CopiarTabla.habilitar(tablaActivas, fila -> true, colActElegir, colActAcciones);
        CopiarTabla.habilitar(tablaBajas, fila -> true, colBajaElegir, colBajaAcciones);
        
        tablaActivas.setRowFactory(tv -> {
            TableRow<Maquina> fila = new TableRow<>();
            MenuItem editar = new MenuItem("Editar");
            editar.setOnAction(e -> {
                if (fila.getItem() != null) abrirModal(fila.getItem());
            });
            MenuItem baja = new MenuItem("Dar de baja");
            baja.getStyleClass().add("menu-peligro");
            baja.setOnAction(e -> handleDarDeBajaElegidas());
            MenuItem fuera = new MenuItem("Fuera de servicio");
            fuera.setOnAction(e -> handleFueraServicio());
            ContextMenu menu = new ContextMenu(editar, fuera, new SeparatorMenuItem(), baja);
            menu.setOnShowing(e -> {
                int n = tablaActivas.getSelectionModel().getSelectedItems().size();
                editar.setDisable(n > 1);
                fuera.setDisable(n > 1);
                baja.setText(n > 1 ? "Dar de baja (" + n + " máquinas)" : "Dar de baja");
            });
            fila.contextMenuProperty().bind(
                    Bindings.when(fila.emptyProperty()).then((ContextMenu) null).otherwise(menu));
            return fila;
        });

        tablaBajas.setRowFactory(tv -> {
            TableRow<Maquina> fila = new TableRow<>();
            MenuItem reactivar = new MenuItem("Reactivar");
            reactivar.setOnAction(e -> {
                if (fila.getItem() != null) handleReactivar(fila.getItem());
            });
            MenuItem eliminar = new MenuItem("Eliminar");
            eliminar.getStyleClass().add("menu-peligro");
            eliminar.setOnAction(e -> handleEliminarElegidas());
            eliminar.setVisible(controlPermisos.puedeAdministrar(Ventana.MAQUINAS));
            ContextMenu menu = new ContextMenu(reactivar, eliminar);
            menu.setOnShowing(e -> {
                int n = tablaBajas.getSelectionModel().getSelectedItems().size();
                reactivar.setDisable(n > 1);
                eliminar.setText(n > 1 ? "Eliminar (" + n + " máquinas)" : "Eliminar");
            });
            fila.contextMenuProperty().bind(
                    Bindings.when(fila.emptyProperty()).then((ContextMenu) null).otherwise(menu));
            return fila;
        });
    }

    // ==================== VARIAS A LA VEZ ====================

    private String codigos(List<Maquina> lista) {
        return lista.stream().map(m -> String.valueOf(m.getCodigo()))
                .collect(Collectors.joining(", "));
    }

    /** Una sola fecha y un solo motivo para todas; cada máquina se da de baja por separado. */
    private void handleDarDeBajaVarias(List<Maquina> elegidas) {
        Dialog<ButtonType> dialogo = new Dialog<>();
        dialogo.setTitle("Dar de baja varias máquinas");
        dialogo.setHeaderText("Se darán de baja " + elegidas.size() + " máquinas");

        Label lblCodigos = new Label("Códigos: " + codigos(elegidas));
        lblCodigos.setWrapText(true);
        lblCodigos.setMaxWidth(420);

        DatePicker dpFecha = new DatePicker();
        SelectorFecha.configurar(dpFecha);
        dpFecha.setValue(LocalDate.now());
        dpFecha.setMaxWidth(Double.MAX_VALUE);
        TextField txtMotivo = new TextField();
        txtMotivo.setPromptText("Motivo de la baja (el mismo para todas)");
        Label lblError = new Label();
        lblError.setStyle("-fx-text-fill: -danger;");

        VBox contenido = new VBox(8, lblCodigos,
                new Label("Fecha de baja:"), dpFecha,
                new Label("Motivo:"), txtMotivo,
                lblError);
        contenido.setPadding(new Insets(10));

        dialogo.getDialogPane().setContent(contenido);
        dialogo.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        dialogo.getDialogPane().getStylesheets().add(
                getClass().getResource("/css/styles.css").toExternalForm());

        Button ok = (Button) dialogo.getDialogPane().lookupButton(ButtonType.OK);
        ok.addEventFilter(ActionEvent.ACTION, ev -> {
            if (dpFecha.getValue() == null) {
                lblError.setText("Seleccione la fecha de baja");
                ev.consume();
            } else if (txtMotivo.getText() == null || txtMotivo.getText().isBlank()) {
                lblError.setText("Escriba el motivo de la baja");
                ev.consume();
            }
        });

        Optional<ButtonType> respuesta = dialogo.showAndWait();
        if (respuesta.isEmpty() || respuesta.get() != ButtonType.OK) {
            return;
        }

        LocalDate fecha = dpFecha.getValue();
        String motivo = txtMotivo.getText();
        int hechas = 0;
        List<String> errores = new ArrayList<>();
        for (Maquina m : elegidas) {
            try {
                maquinaService.darDeBaja(m.getId(), fecha, motivo);
                hechas++;
            } catch (Exception e) {
                errores.add("Código " + m.getCodigo() + ": " + CodigoError.texto(e));
                log.error("No se pudo dar de baja la máquina {}", m.getId(), e);
            }
        }
        cargarDatos();
        mostrarResumen("Bajas", "dadas de baja", hechas, errores);
    }

    /** Pide confirmación mostrando los códigos y el total de lecturas que se borrarán. */
    private void handleEliminarVarias(List<Maquina> elegidas) {
        long lecturas = 0;
        for (Maquina m : elegidas) {
            lecturas += maquinaService.contarLecturas(m.getId());
        }

        Alert confirmacion = new Alert(Alert.AlertType.CONFIRMATION);
        confirmacion.setTitle("Eliminar definitivamente");
        confirmacion.setHeaderText("¿Eliminar " + elegidas.size() + " máquinas para siempre?");
        Label detalle = new Label("Códigos: " + codigos(elegidas) + "\n\n"
                + (lecturas > 0
                    ? "También se borrarán sus " + lecturas + " lectura(s) en total y dejarán de salir "
                      + "en los informes. "
                    : "")
                + "Esto no se puede deshacer.");
        detalle.setWrapText(true);
        detalle.setMaxWidth(420);
        confirmacion.getDialogPane().setContent(detalle);

        Optional<ButtonType> respuesta = confirmacion.showAndWait();
        if (respuesta.isEmpty() || respuesta.get() != ButtonType.OK) {
            return;
        }

        int hechas = 0;
        List<String> errores = new ArrayList<>();
        for (Maquina m : elegidas) {
            try {
                maquinaService.eliminarDefinitivamente(m.getId());
                hechas++;
            } catch (Exception e) {
                errores.add("Código " + m.getCodigo() + ": " + CodigoError.texto(e));
                log.error("No se pudo eliminar la máquina {}", m.getId(), e);
            }
        }
        cargarDatos();
        mostrarResumen("Eliminación", "eliminadas", hechas, errores);
    }

    private void mostrarResumen(String titulo, String accion, int hechas, List<String> errores) {
        Alert fin = new Alert(errores.isEmpty() ? Alert.AlertType.INFORMATION : Alert.AlertType.WARNING);
        fin.setTitle(titulo);
        fin.setHeaderText(null);
        fin.setContentText("Máquinas " + accion + ": " + hechas
                + (errores.isEmpty() ? "" : "\nCon error: " + errores.size()));
        if (!errores.isEmpty()) {
            TextArea area = new TextArea(String.join("\n", errores));
            area.setEditable(false);
            area.setPrefRowCount(8);
            fin.getDialogPane().setExpandableContent(area);
            fin.getDialogPane().setExpanded(true);
        }
        fin.showAndWait();
    }
}
