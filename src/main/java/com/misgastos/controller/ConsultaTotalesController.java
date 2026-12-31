package com.misgastos.controller;

import com.misgastos.diagnostico.CodigoError;
import com.misgastos.util.AvisoExportacion;
import com.misgastos.util.NombreArchivo;
import com.misgastos.model.Categoria;
import com.misgastos.model.Gasto;
import com.misgastos.model.Subcategoria;
import com.misgastos.model.Usuario;
import com.misgastos.service.ConsultaTotalesService;
import com.misgastos.service.ConsultaTotalesService.Fila;
import com.misgastos.service.ConsultaTotalesService.Filtro;
import com.misgastos.service.ConsultaTotalesService.Resultado;
import com.misgastos.util.SelectorFecha;
import com.misgastos.util.Visibilidad;

import javafx.animation.PauseTransition;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.value.ChangeListener;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.Region;
import javafx.util.Duration;
import javafx.util.StringConverter;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import com.misgastos.service.ConsultaExcelService;
import java.io.File;
import java.nio.file.Path;
import lombok.extern.slf4j.Slf4j;
import com.misgastos.util.Formatos;
import com.misgastos.util.Avisos;
import javafx.application.Platform;

/**
 * Pantalla "Consulta de totales": el usuario elige filtros (periodo, categoría,
 * subcategoría, producto, persona, quién registró) y ve al instante cuánto suman,
 * con el desglose y la lista exacta de gastos que forman ese total.
 */

@Slf4j
@Component
public class ConsultaTotalesController {

    private static final Locale CO = Locale.forLanguageTag("es-CO");
    private static final DateTimeFormatter FECHA = Formatos.FECHA;

    private static final String PERIODO_HOY = "Hoy";
    private static final String PERIODO_SEMANA = "Esta semana";
    private static final String PERIODO_MES = "Este mes";
    private static final String PERIODO_ANIO = "Este año";
    private static final String PERIODO_TODO = "Todo el tiempo";
    private static final String PERIODO_PERSONALIZADO = "Personalizado";

    // ----- Filtros -----
    @FXML private ComboBox<String> cmbPeriodo;
    @FXML private DatePicker dpDesde;
    @FXML private DatePicker dpHasta;
    @FXML private ComboBox<Categoria> cmbCategoria;
    @FXML private ComboBox<Subcategoria> cmbSubcategoria;
    @FXML private TextField txtProducto;
    @FXML private CheckBox chkExacto;
    @FXML private TextField txtPersona;
    @FXML private ComboBox<Usuario> cmbUsuario;
    @FXML private ComboBox<String> cmbAgrupar;

    // ----- Resultado -----
    @FXML private Label lblFiltros;
    @FXML private Label lblTotal;
    @FXML private Label lblCantidad;
    @FXML private Label lblCantidadTexto;
    @FXML private Label lblPromedio;
    @FXML private Label lblTituloDesglose;
    @FXML private Label lblTituloDetalle;
    @FXML private Label lblAyudaDesglose;
    @FXML private Button btnVerTodas;

    @FXML private TableView<Fila> tblDesglose;
    @FXML private TableColumn<Fila, String> colGrupoNombre;
    @FXML private TableColumn<Fila, Long> colGrupoCantidad;
    @FXML private TableColumn<Fila, BigDecimal> colGrupoTotal;
    @FXML private TableColumn<Fila, Double> colGrupoPorcentaje;
    @FXML private TableColumn<Fila, Double> colGrupoBarra;

    @FXML private TableView<Gasto> tblDetalle;
    @FXML private TableColumn<Gasto, LocalDate> colFecha;
    @FXML private TableColumn<Gasto, String> colCategoria;
    @FXML private TableColumn<Gasto, String> colSubcategoria;
    @FXML private TableColumn<Gasto, String> colProducto;
    @FXML private TableColumn<Gasto, Integer> colCantidad;
    @FXML private TableColumn<Gasto, BigDecimal> colValorUnitario;
    @FXML private TableColumn<Gasto, BigDecimal> colValorTotal;
    @FXML private TableColumn<Gasto, String> colUsuario;
    @FXML private TableColumn<Gasto, String> colPersona;

    @Autowired
    private ConsultaTotalesService servicio;
    
    @Autowired
    private ConsultaExcelService excelService;

    // Lo último que se muestra en pantalla: es lo que se exporta
    private Resultado ultimoResultado;
    private String ultimaDescripcion = "";

    // Opciones "sin filtro" de las listas desplegables
    private final Categoria todasCategorias = nuevaCategoria("Todas las categorías");
    private final Subcategoria todasSubcategorias = nuevaSubcategoria("Todas las subcategorías");
    private final Usuario todosUsuarios = nuevoUsuario("Todos los usuarios");

    private PauseTransition espera;
    /** Hay filtros cambiados que todavía no se han consultado (TASK-025). */
    private boolean consultaPendiente;
    private boolean sincronizando = false;
    private String agrupadoActual = "";
    /** Filtros que había antes del primer doble clic en el desglose; null si no se ha entrado a ninguna fila. */
    private Clasificacion antesDeEntrar;
    private boolean cambiandoClasificacion;

    private record Clasificacion(Categoria categoria, Subcategoria subcategoria, String producto,
                                 boolean exacto, String agrupar) {
    }

    private NumberFormat monedaEntera;
    private NumberFormat monedaDecimal;

    // ==================== INICIO ====================

    @FXML
    public void initialize() {
        configurarFormatosMoneda();
        configurarEspera();
        configurarCombosPeriodoYAgrupar();

        cargarListasDeFiltros();
        configurarTablas();
        configurarListeners();

        consultaInicial();
    }
    
    private void configurarFormatosMoneda() {
        monedaEntera = NumberFormat.getCurrencyInstance(CO);
        monedaEntera.setMaximumFractionDigits(0);
        monedaDecimal = NumberFormat.getCurrencyInstance(CO);
        monedaDecimal.setMinimumFractionDigits(2);
        monedaDecimal.setMaximumFractionDigits(2);
    }

    private void configurarEspera() {
        // Espera corta para no consultar en cada tecla mientras se escribe
        espera = new PauseTransition(Duration.millis(250));
        espera.setOnFinished(e -> Platform.runLater(this::consultar));
    }

    private void configurarCombosPeriodoYAgrupar() {
        cmbPeriodo.getItems().setAll(PERIODO_HOY, PERIODO_SEMANA, PERIODO_MES, PERIODO_ANIO,
                PERIODO_TODO, PERIODO_PERSONALIZADO);

        cmbAgrupar.getItems().setAll(ConsultaTotalesService.AGRUPAR_AUTOMATICO,
                ConsultaTotalesService.AGRUPAR_CATEGORIA,
                ConsultaTotalesService.AGRUPAR_SUBCATEGORIA,
                ConsultaTotalesService.AGRUPAR_PRODUCTO,
                ConsultaTotalesService.AGRUPAR_MES,
                ConsultaTotalesService.AGRUPAR_USUARIO);
        cmbAgrupar.setValue(ConsultaTotalesService.AGRUPAR_AUTOMATICO);
    }

    private void consultaInicial() {
        cmbPeriodo.setValue(PERIODO_MES);
        consultar();
        espera.stop(); // la consulta inicial ya se hizo
    }

    private void cargarListasDeFiltros() {
        cmbCategoria.getItems().setAll(todasCategorias);
        cmbCategoria.getItems().addAll(servicio.categorias());
        cmbCategoria.setValue(todasCategorias);

        cmbSubcategoria.getItems().setAll(todasSubcategorias);
        cmbSubcategoria.setValue(todasSubcategorias);
        cmbSubcategoria.setDisable(true);

        cmbUsuario.setConverter(new StringConverter<Usuario>() {
            @Override
            public String toString(Usuario u) {
                return u == null ? "" : u.getUsername();
            }

            @Override
            public Usuario fromString(String s) {
                return null;
            }
        });
        cmbUsuario.getItems().setAll(todosUsuarios);
        cmbUsuario.getItems().addAll(servicio.usuarios());
        cmbUsuario.setValue(todosUsuarios);
    }

    private void configurarListeners() {
        cmbPeriodo.valueProperty().addListener((o, antes, ahora) -> {
            aplicarPeriodo();
            programarConsulta();
        });

        // Si el usuario cambia una fecha a mano, el periodo pasa a "Personalizado"
        ChangeListener<LocalDate> alCambiarFecha = (o, antes, ahora) -> {
            if (!sincronizando) {
                sincronizando = true;
                cmbPeriodo.setValue(PERIODO_PERSONALIZADO);
                sincronizando = false;
            }
            programarConsulta();
        };
        SelectorFecha.configurar(dpDesde);
        SelectorFecha.configurar(dpHasta);
        dpDesde.valueProperty().addListener(alCambiarFecha);
        dpHasta.valueProperty().addListener(alCambiarFecha);

        cmbCategoria.valueProperty().addListener((o, antes, ahora) -> {
            cargarSubcategorias();
            olvidarRegreso();
            programarConsulta();
        });
        cmbSubcategoria.valueProperty().addListener((o, antes, ahora) -> {
            olvidarRegreso();
            programarConsulta();
        });
        txtProducto.textProperty().addListener((o, antes, ahora) -> {
            olvidarRegreso();
            programarConsulta();
        });
        chkExacto.selectedProperty().addListener((o, antes, ahora) -> {
            olvidarRegreso();
            programarConsulta();
        });
        txtPersona.textProperty().addListener((o, antes, ahora) -> programarConsulta());
        cmbUsuario.valueProperty().addListener((o, antes, ahora) -> programarConsulta());
        cmbAgrupar.valueProperty().addListener((o, antes, ahora) -> programarConsulta());
    }

    private void programarConsulta() {
        consultaPendiente = true;
        if (espera != null) {
            espera.playFromStart();
        }
    }

    // ==================== FILTROS ====================

    private void aplicarPeriodo() {
        String periodo = cmbPeriodo.getValue();
        if (periodo == null || PERIODO_PERSONALIZADO.equals(periodo)) {
            return;
        }
        LocalDate hoy = LocalDate.now();
        sincronizando = true;
        switch (periodo) {
            case PERIODO_HOY -> {
                dpDesde.setValue(hoy);
                dpHasta.setValue(hoy);
            }
            case PERIODO_SEMANA -> {
                LocalDate lunes = hoy.with(DayOfWeek.MONDAY);
                dpDesde.setValue(lunes);
                dpHasta.setValue(lunes.plusDays(6));
            }
            case PERIODO_MES -> {
                dpDesde.setValue(hoy.withDayOfMonth(1));
                dpHasta.setValue(hoy.withDayOfMonth(hoy.lengthOfMonth()));
            }
            case PERIODO_ANIO -> {
                dpDesde.setValue(LocalDate.of(hoy.getYear(), 1, 1));
                dpHasta.setValue(LocalDate.of(hoy.getYear(), 12, 31));
            }
            case PERIODO_TODO -> {
                dpDesde.setValue(null);
                dpHasta.setValue(null);
            }
            default -> {
            }
        }
        sincronizando = false;
    }

    private void cargarSubcategorias() {
        Long categoriaId = idCategoria(cmbCategoria.getValue());
        cmbSubcategoria.getItems().setAll(todasSubcategorias);
        if (categoriaId != null) {
            cmbSubcategoria.getItems().addAll(servicio.subcategorias(categoriaId));
        }
        cmbSubcategoria.setValue(todasSubcategorias);
        cmbSubcategoria.setDisable(categoriaId == null);
    }

    @FXML
    public void handleLimpiar() {
        cmbPeriodo.setValue(PERIODO_MES);
        aplicarPeriodo();
        cmbCategoria.setValue(todasCategorias);
        cmbUsuario.setValue(todosUsuarios);
        txtProducto.clear();
        chkExacto.setSelected(false);
        txtPersona.clear();
        cmbAgrupar.setValue(ConsultaTotalesService.AGRUPAR_AUTOMATICO);
        olvidarRegreso();
        consultar();
        espera.stop();
    }

    // ==================== CONSULTA ====================

    private void consultar() {
        consultaPendiente = false;
        LocalDate desde = dpDesde.getValue();
        LocalDate hasta = dpHasta.getValue();

        if (desde != null && hasta != null && desde.isAfter(hasta)) {
            lblFiltros.setText("⚠ La fecha \"Desde\" es posterior a \"Hasta\". Corrígela para ver el resultado.");
            ultimoResultado = null; // lo que se ve ya no corresponde a los filtros: no se exporta
            return;
        }

        Filtro filtro = new Filtro();
        filtro.desde = desde;
        filtro.hasta = hasta;
        filtro.categoriaId = idCategoria(cmbCategoria.getValue());
        filtro.subcategoriaId = idSubcategoria(cmbSubcategoria.getValue());
        filtro.usuarioId = idUsuario(cmbUsuario.getValue());
        filtro.producto = txtProducto.getText();
        filtro.productoExacto = chkExacto.isSelected();
        filtro.persona = txtPersona.getText();

        try {
            Resultado r = servicio.consultar(filtro, cmbAgrupar.getValue());

            lblTotal.setText(moneda(r.total()));
            lblCantidad.setText(String.valueOf(r.cantidad()));
            lblCantidadTexto.setText(r.cantidad() == 1 ? "gasto" : "gastos");
            lblPromedio.setText(r.cantidad() == 0 ? "-" : moneda(r.promedio()));

            agrupadoActual = r.agrupadoPor();
            lblAyudaDesglose.setText(sePuedeEntrar() ? "Doble clic en una fila para filtrar por ella" : "");
            lblTituloDesglose.setText(tituloDesglose(r.agrupadoPor()));
            lblTituloDetalle.setText(r.cantidad() == 1
                    ? "Detalle: el gasto que forma el total"
                    : "Detalle: los " + r.cantidad() + " gastos que forman el total");

            tblDesglose.setItems(FXCollections.observableArrayList(r.desglose()));
            tblDetalle.setItems(FXCollections.observableArrayList(r.gastos()));

            lblFiltros.setText(describirFiltros(filtro));
            ultimoResultado = r;
            ultimaDescripcion = lblFiltros.getText();
        } catch (Exception e) {
            ultimoResultado = null; // la consulta falló: no se exporta el resultado anterior
        	log.error("No se pudo hacer la consulta de totales", e);
            mostrarAlerta("Error", "No se pudo hacer la consulta:\n" + CodigoError.texto(e));
        }
    }

    private String tituloDesglose(String agrupadoPor) {
        if (ConsultaTotalesService.AGRUPAR_USUARIO.equals(agrupadoPor)) {
            return "Desglose por quién registró el gasto";
        }
        return "Desglose por " + agrupadoPor.toLowerCase(CO);
    }

    /** Dice, en palabras, exactamente qué se está sumando. */
    private String describirFiltros(Filtro f) {
        List<String> partes = new ArrayList<>();

        if (f.desde == null && f.hasta == null) {
            partes.add("Todo el tiempo");
        } else if (f.desde != null && f.hasta != null) {
            partes.add(f.desde.equals(f.hasta)
                    ? FECHA.format(f.desde)
                    : FECHA.format(f.desde) + " al " + FECHA.format(f.hasta));
        } else if (f.desde != null) {
            partes.add("Desde " + FECHA.format(f.desde));
        } else {
            partes.add("Hasta " + FECHA.format(f.hasta));
        }

        if (f.categoriaId != null) {
            partes.add("Categoría: " + cmbCategoria.getValue().getNombre());
        }
        if (f.subcategoriaId != null) {
            partes.add("Subcategoría: " + cmbSubcategoria.getValue().getNombre());
        }
        if (f.producto != null && !f.producto.isBlank()) {
            partes.add(f.productoExacto
                    ? "Producto: \"" + f.producto.trim() + "\" (nombre exacto)"
                    : "Producto: contiene \"" + f.producto.trim() + "\"");
        }
        if (f.persona != null && !f.persona.isBlank()) {
            partes.add("Persona: contiene \"" + f.persona.trim() + "\"");
        }
        if (f.usuarioId != null) {
            partes.add("Registrado por: " + cmbUsuario.getValue().getUsername());
        }
        return "Sumando: " + String.join("  ·  ", partes);
    }

    // ==================== PROFUNDIZAR (doble clic en el desglose) ====================

    private boolean sePuedeEntrar() {
        return ConsultaTotalesService.AGRUPAR_CATEGORIA.equals(agrupadoActual)
                || ConsultaTotalesService.AGRUPAR_SUBCATEGORIA.equals(agrupadoActual)
                || ConsultaTotalesService.AGRUPAR_PRODUCTO.equals(agrupadoActual);
    }

    private void profundizar(Fila fila) {
        if (!sePuedeEntrar()) {
            return; // Mes y "Registrado por" no se pueden profundizar
        }
        if (antesDeEntrar == null) {
            antesDeEntrar = new Clasificacion(cmbCategoria.getValue(), cmbSubcategoria.getValue(),
                    txtProducto.getText(), chkExacto.isSelected(), cmbAgrupar.getValue());
        }
        cambiandoClasificacion = true;
        try {
            entrar(fila);
        } finally {
            cambiandoClasificacion = false;
        }
        Visibilidad.mostrar(btnVerTodas, true);
    }

    /** Deshace los dobles clics del desglose; fechas, persona y quién registró se quedan como están. */
    @FXML
    public void handleVerTodas() {
        Clasificacion c = antesDeEntrar;
        if (c == null) {
            return;
        }
        cambiandoClasificacion = true;
        try {
            cmbCategoria.setValue(c.categoria());
            cmbSubcategoria.setValue(c.subcategoria());
            txtProducto.setText(c.producto());
            chkExacto.setSelected(c.exacto());
            cmbAgrupar.setValue(c.agrupar());
        } finally {
            cambiandoClasificacion = false;
        }
        olvidarRegreso();
    }

    /** Si el usuario cambia a mano la clasificación, ya no hay un punto al que volver. */
    private void olvidarRegreso() {
        if (!cambiandoClasificacion) {
            antesDeEntrar = null;
            Visibilidad.mostrar(btnVerTodas, false);
        }
    }

    private void entrar(Fila fila) {
        switch (agrupadoActual) {
            case ConsultaTotalesService.AGRUPAR_CATEGORIA -> seleccionarCategoria(fila.categoriaId());
            case ConsultaTotalesService.AGRUPAR_SUBCATEGORIA -> {
                seleccionarCategoria(fila.categoriaId());
                seleccionarSubcategoria(fila.subcategoriaId());
            }
            case ConsultaTotalesService.AGRUPAR_PRODUCTO -> {
                txtProducto.setText(fila.producto());
                chkExacto.setSelected(true);
            }
            default -> {
                return; // Mes y "Registrado por" no se pueden profundizar
            }
        }
        cmbAgrupar.setValue(ConsultaTotalesService.AGRUPAR_AUTOMATICO);
    }

    private void seleccionarCategoria(Long id) {
        if (id == null) {
            return;
        }
        for (Categoria c : cmbCategoria.getItems()) {
            if (c.getId() != null && c.getId().equals(id)) {
                cmbCategoria.setValue(c);
                return;
            }
        }
    }

    private void seleccionarSubcategoria(Long id) {
        if (id == null) {
            return;
        }
        for (Subcategoria s : cmbSubcategoria.getItems()) {
            if (s.getId() != null && s.getId().equals(id)) {
                cmbSubcategoria.setValue(s);
                return;
            }
        }
    }

    // ==================== TABLAS ====================

    private void configurarTablas() {
        // ----- Desglose -----
        colGrupoNombre.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().nombre()));
        colGrupoCantidad.setCellValueFactory(c -> new SimpleObjectProperty<>(c.getValue().cantidad()));
        colGrupoTotal.setCellValueFactory(c -> new SimpleObjectProperty<>(c.getValue().total()));
        colGrupoTotal.setCellFactory(col -> this.<Fila>celdaMoneda());
        colGrupoPorcentaje.setCellValueFactory(c -> new SimpleObjectProperty<>(c.getValue().porcentaje()));
        colGrupoPorcentaje.setCellFactory(col -> new TableCell<Fila, Double>() {
            @Override
            protected void updateItem(Double item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : String.format(CO, "%.1f %%", item));
                setAlignment(Pos.CENTER_RIGHT);
            }
        });

        colGrupoBarra.setCellValueFactory(c -> new SimpleObjectProperty<>(c.getValue().porcentaje()));
        colGrupoBarra.setCellFactory(col -> new CeldaBarra());
        tblDesglose.setPlaceholder(new Label("No hay gastos con estos filtros"));
        tblDesglose.setRowFactory(tv -> {
            TableRow<Fila> fila = new TableRow<>();
            fila.setOnMouseClicked(e -> {
                if (e.getClickCount() == 2 && !fila.isEmpty()) {
                    profundizar(fila.getItem());
                }
            });
            return fila;
        });

        // ----- Detalle -----
        colFecha.setCellValueFactory(c -> new SimpleObjectProperty<>(c.getValue().getFecha()));
        colFecha.setCellFactory(col -> new TableCell<Gasto, LocalDate>() {
            @Override
            protected void updateItem(LocalDate item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : FECHA.format(item));
            }
        });
        colCategoria.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getCategoria().getNombre()));
        colSubcategoria.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getSubcategoria().getNombre()));
        colProducto.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getProducto()));
        colCantidad.setCellValueFactory(c -> new SimpleObjectProperty<>(c.getValue().getCantidad()));
        colValorUnitario.setCellValueFactory(c -> new SimpleObjectProperty<>(c.getValue().getValorUnitario()));
        colValorUnitario.setCellFactory(col -> this.<Gasto>celdaMoneda());
        colValorTotal.setCellValueFactory(c -> new SimpleObjectProperty<>(c.getValue().getValorTotal()));
        colValorTotal.setCellFactory(col -> this.<Gasto>celdaMoneda());
        colUsuario.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getUsuario().getUsername()));
        colPersona.setCellValueFactory(c -> new SimpleStringProperty(textoPersona(c.getValue())));
        for (TableColumn<Gasto, String> columna : List.of(colProducto, colPersona, colCategoria, colSubcategoria,
                colUsuario)) {
            columna.setCellFactory(col -> celdaTexto());
        }
        // En una ventana angosta sale la barra horizontal, para que ninguna columna quede por fuera
        tblDetalle.widthProperty().addListener((o, antes, ahora) -> BiTableroController.elegirAjuste(tblDetalle));

        tblDetalle.setPlaceholder(new Label("No hay gastos con estos filtros"));
    }

    /** Barra del desglose: la fila que más suma llena el ancho y las demás van en proporción. */
    private static final class CeldaBarra extends TableCell<Fila, Double> {
        private final Region barra = new Region();

        private CeldaBarra() {
            barra.getStyleClass().add("consulta-barra");
            setAlignment(Pos.CENTER_LEFT);
        }

        @Override
        protected void updateItem(Double item, boolean empty) {
            super.updateItem(item, empty);
            setText(null);
            setGraphic(empty || item == null ? null : barra);
            requestLayout();
        }

        @Override
        protected void layoutChildren() {
            if (getGraphic() != null && getItem() != null) {
                double mayor = getTableView().getItems().stream().mapToDouble(Fila::porcentaje).max().orElse(0);
                double parte = mayor <= 0 ? 0 : Math.max(0, getItem() / mayor);
                double disponible = Math.max(0, getWidth() - snappedLeftInset() - snappedRightInset());
                double ancho = Math.max(2, disponible * parte);
                barra.setMinWidth(ancho);
                barra.setPrefWidth(ancho);
                barra.setMaxWidth(ancho);
            }
            super.layoutChildren();
        }
    }

    /** Texto que se puede leer completo al dejar el mouse encima, por si la columna lo recorta. */
    private static TableCell<Gasto, String> celdaTexto() {
        return new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty ? null : item);
                setTooltip(empty || item == null || item.isBlank() ? null : new Tooltip(item));
            }
        };
    }

    private <S> TableCell<S, BigDecimal> celdaMoneda() {
        return new TableCell<S, BigDecimal>() {
            @Override
            protected void updateItem(BigDecimal item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : moneda(item));
                setAlignment(Pos.CENTER_RIGHT);
            }
        };
    }

    private String textoPersona(Gasto g) {
        boolean hayNombre = g.getNombrePersona() != null && !g.getNombrePersona().isBlank();
        boolean hayCedula = g.getCedula() != null && !g.getCedula().isBlank();
        if (hayNombre && hayCedula) {
            return g.getNombrePersona() + " (" + g.getCedula() + ")";
        }
        if (hayNombre) {
            return g.getNombrePersona();
        }
        return hayCedula ? g.getCedula() : "";
    }
    
    // ==================== EXPORTAR A EXCEL ====================

    @FXML
    public void handleExportarExcel() {
        // Si hay filtros cambiados que aún no se consultaron, se consulta ahora
        if (consultaPendiente) {
            espera.stop();
            consultar();
        }
        if (ultimoResultado == null) {
            mostrarAlerta("No se puede exportar",
                    "Corrige los filtros y vuelve a consultar antes de exportar.");
            return;
        }
        if (ultimoResultado.cantidad() == 0) {
            Alert aviso = new Alert(Alert.AlertType.INFORMATION);
            aviso.setTitle("Nada que exportar");
            aviso.setHeaderText(null);
            aviso.setContentText("La consulta actual no tiene gastos. Cambia los filtros y vuelve a intentarlo.");
            aviso.showAndWait();
            return;
        }

        String periodo = NombreArchivo.periodo(dpDesde.getValue(), dpHasta.getValue());
        File elegido = NombreArchivo.elegir(lblTotal.getScene().getWindow(), "Guardar consulta en Excel",
                NombreArchivo.armar("Consulta de totales", periodo), "xlsx");
        if (elegido == null) {
            return;
        }
        Path destino = elegido.toPath();
        if (!destino.getFileName().toString().toLowerCase().endsWith(".xlsx")) {
            destino = destino.resolveSibling(destino.getFileName() + ".xlsx");
        }

        try {
            excelService.exportar(ultimoResultado, ultimaDescripcion,
                    tituloDesglose(ultimoResultado.agrupadoPor()), destino);
            AvisoExportacion.mostrar(lblTotal.getScene().getWindow(), "Consulta exportada",
                    "Consulta de totales  ·  Excel" + (periodo.isEmpty() ? "" : "  ·  " + periodo), destino.toFile());
        } catch (Exception e) {
        	log.error("No se pudo exportar la consulta a Excel", e);
            mostrarAlerta("No se pudo guardar",
                    "Si tienes ese archivo abierto en Excel, ciérralo e inténtalo de nuevo.\n\nMotivo: " + CodigoError.texto(e));
        }
    }

    // ==================== AUXILIARES ====================

    /** Pesos sin decimales; solo muestra los centavos cuando de verdad existen. */
    private String moneda(BigDecimal valor) {
        if (valor == null) {
            return monedaEntera.format(BigDecimal.ZERO);
        }
        return valor.stripTrailingZeros().scale() > 0
                ? monedaDecimal.format(valor)
                : monedaEntera.format(valor);
    }

    private Long idCategoria(Categoria c) {
        return c == null ? null : c.getId();
    }

    private Long idSubcategoria(Subcategoria s) {
        return s == null ? null : s.getId();
    }

    private Long idUsuario(Usuario u) {
        return u == null ? null : u.getId();
    }

    private static Categoria nuevaCategoria(String nombre) {
        Categoria c = new Categoria();
        c.setNombre(nombre);
        return c;
    }

    private static Subcategoria nuevaSubcategoria(String nombre) {
        Subcategoria s = new Subcategoria();
        s.setNombre(nombre);
        return s;
    }

    private static Usuario nuevoUsuario(String nombre) {
        Usuario u = new Usuario();
        u.setUsername(nombre);
        return u;
    }

    private void mostrarAlerta(String titulo, String mensaje) {
        Avisos.mostrar(Alert.AlertType.ERROR, titulo, mensaje);
    }
}