package com.misgastos.controller;

import com.misgastos.model.AuditoriaLog;
import com.misgastos.model.Usuario;
import com.misgastos.service.AuditoriaService;
import com.misgastos.service.UsuarioService;
import com.misgastos.util.Formatos;
import com.misgastos.util.SelectorFecha;
import com.misgastos.util.Visibilidad;

import javafx.beans.property.SimpleStringProperty;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.text.Normalizer;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;
import lombok.extern.slf4j.Slf4j;

/**
 * Pantalla "Registro de cambios": muestra quién hizo qué y cuándo (tabla auditoria_logs).
 * Solo lectura. El acceso se limita a administradores desde el Dashboard.
 */
@Slf4j
@Component
public class RegistroCambiosController {

    private static final DateTimeFormatter FECHA_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss");
    private static final DateTimeFormatter FECHA_TABLA = Formatos.FECHA_HORA;
    private static final int MAX_FILAS = 1000;
    private static final String TODOS = "Todos los usuarios";
    private static final String TODAS = "Todas las acciones";
    private static final String HOY = "Hoy";
    private static final String ULTIMOS_30 = "Últimos 30 días";
    private static final String ELEGIR = "Elegir fechas";
    /** Códigos de acciones que borran algo: son las únicas que van en rojo. */
    private static final Pattern ELIMINACION = Pattern.compile("^(BORRAR|ELIMINAR|VACIAR|ANULAR)_.*|.*_BORRADA$");

    private static final Map<String, String> NOMBRES_ACCION = Map.ofEntries(
            Map.entry("EDITAR_GASTO", "Editar gasto"),
            Map.entry("ACCESO_DENEGADO", "Intento sin permiso"),
            Map.entry("BORRAR_GASTO", "Borrar gasto (a la papelera)"),
            Map.entry("RESTAURAR_GASTO", "Restaurar gasto"),
            Map.entry("ELIMINAR_DEFINITIVO", "Eliminar definitivamente"),
            Map.entry("VACIAR_PAPELERA", "Vaciar papelera"),
            Map.entry("LOGIN", "Inicio de sesión"),
            Map.entry("CREAR_USUARIO", "Crear usuario"),
            Map.entry("ACTUALIZAR_USUARIO", "Modificar usuario"),
            Map.entry("CAMBIAR_PASSWORD", "Cambiar contraseña"),
            Map.entry("ELIMINAR_USUARIO", "Eliminar usuario"),
            Map.entry("SOPORTE_ACCESO", "Acceso con código de soporte"),
            Map.entry("SOPORTE_CONTRASENA", "Contraseña restablecida con código de soporte"),
            Map.entry("SOPORTE_USUARIO", "Usuario restableció su contraseña con código"),
            Map.entry("SOPORTE_CLAVE_RESPALDO", "Clave de Respaldo restablecida con código de soporte"));

    @FXML private TextField txtBuscar;
    @FXML private ComboBox<String> cmbUsuario;
    @FXML private ComboBox<String> cmbAccion;
    @FXML private ComboBox<String> cmbFechas;
    @FXML private HBox boxFechas;
    @FXML private DatePicker dpDesde;
    @FXML private DatePicker dpHasta;
    @FXML private TableView<AuditoriaLog> tablaRegistros;
    @FXML private TableColumn<AuditoriaLog, String> colFecha;
    @FXML private TableColumn<AuditoriaLog, String> colUsuario;
    @FXML private TableColumn<AuditoriaLog, String> colAccion;
    @FXML private TableColumn<AuditoriaLog, String> colDetalles;
    @FXML private Label lblResultados;
    @FXML private Label lblVacio;
    @FXML private Button btnQuitarFiltros;
    @FXML private Label lblSinSeleccion;
    @FXML private VBox boxDetalle;
    @FXML private Label lblDetalleAccion;
    @FXML private Label lblDetalleUsuario;
    @FXML private Label lblDetalleFecha;
    @FXML private Label lblDetalle;

    @Autowired
    private AuditoriaService auditoriaService;

    @Autowired
    private UsuarioService usuarioService;

    // Se comparan ids y códigos (texto), nunca entidades
    private final Map<String, Long> idPorUsuario = new LinkedHashMap<>();
    private final Map<String, String> codigoPorEtiqueta = new LinkedHashMap<>();

    /** Lo que trajo la última consulta; el buscador filtra sobre esto sin volver a la base. */
    private List<AuditoriaLog> encontrados = List.of();
    /** Mientras se cambian varios filtros a la vez no se consulta por cada uno. */
    private boolean preparando;

    @FXML
    public void initialize() {
        configurarTabla();
        cargarFiltros();
        valoresPorDefecto();
        escucharFiltros();
        consultar();
    }

    private void configurarTabla() {
        colFecha.setCellValueFactory(c -> new SimpleStringProperty(
                c.getValue().getFecha() == null ? "" : c.getValue().getFecha().format(FECHA_TABLA)));
        colUsuario.setCellValueFactory(c -> new SimpleStringProperty(nombreUsuario(c.getValue())));
        colAccion.setCellValueFactory(c -> new SimpleStringProperty(etiquetaAccion(c.getValue().getAccion())));
        colAccion.setCellFactory(c -> new TableCell<>() {
            @Override
            protected void updateItem(String accion, boolean vacia) {
                super.updateItem(accion, vacia);
                getStyleClass().remove("reg-eliminacion");
                setText(vacia ? null : accion);
                setTooltip(vacia || accion == null ? null : new Tooltip(accion));
                AuditoriaLog registro = vacia || getTableRow() == null ? null : getTableRow().getItem();
                if (registro != null && esEliminacion(registro)) {
                    getStyleClass().add("reg-eliminacion");
                }
            }
        });
        // Año, mes, día y hora: comparando el texto tal cual, 01/12 quedaría antes que 30/11
        colFecha.setComparator(Comparator.comparing(f -> f.length() < 10 ? ""
                : f.substring(6, 10) + f.substring(3, 5) + f.substring(0, 2) + f.substring(10)));
        colDetalles.setCellValueFactory(c -> new SimpleStringProperty(
                c.getValue().getDetalles() == null ? "" : c.getValue().getDetalles()));
        tablaRegistros.getSelectionModel().selectedItemProperty()
                .addListener((obs, antes, ahora) -> mostrarDetalle(ahora));
        mostrarDetalle(null);
    }

    private void mostrarDetalle(AuditoriaLog registro) {
        Visibilidad.mostrar(lblSinSeleccion, registro == null);
        Visibilidad.mostrar(boxDetalle, registro != null);
        if (registro == null) {
            return;
        }
        String detalle = registro.getDetalles();
        lblDetalleAccion.setText(etiquetaAccion(registro.getAccion()));
        lblDetalleAccion.getStyleClass().remove("reg-eliminacion");
        if (esEliminacion(registro)) {
            lblDetalleAccion.getStyleClass().add("reg-eliminacion");
        }
        lblDetalleUsuario.setText(nombreUsuario(registro));
        lblDetalleFecha.setText(registro.getFecha() == null ? "" : registro.getFecha().format(FECHA_HORA));
        lblDetalle.setText(detalle == null || detalle.isBlank() ? "(sin detalle)" : detalle);
    }

    private static String nombreUsuario(AuditoriaLog registro) {
        return registro.getUsuario() == null ? "" : registro.getUsuario().getUsername();
    }

    private static boolean esEliminacion(AuditoriaLog registro) {
        return registro.getAccion() != null && ELIMINACION.matcher(registro.getAccion()).matches();
    }

    private void cargarFiltros() {
        SelectorFecha.configurar(dpHasta);
        SelectorFecha.configurar(dpDesde);
        cmbFechas.getItems().setAll(HOY, ULTIMOS_30, ELEGIR);
        idPorUsuario.clear();
        List<Usuario> usuarios = usuarioService.listarTodos().stream()
                .sorted(Comparator.comparing(u -> u.getUsername().toLowerCase(Locale.ROOT)))
                .toList();
        cmbUsuario.getItems().clear();
        cmbUsuario.getItems().add(TODOS);
        for (Usuario u : usuarios) {
            idPorUsuario.put(u.getUsername(), u.getId());
            cmbUsuario.getItems().add(u.getUsername());
        }

        codigoPorEtiqueta.clear();
        cmbAccion.getItems().clear();
        cmbAccion.getItems().add(TODAS);
        for (String codigo : auditoriaService.listarAcciones()) {
            String etiqueta = etiquetaAccion(codigo);
            codigoPorEtiqueta.put(etiqueta, codigo);
            cmbAccion.getItems().add(etiqueta);
        }
    }

    private void valoresPorDefecto() {
        txtBuscar.clear();
        cmbUsuario.setValue(TODOS);
        cmbAccion.setValue(TODAS);
        cmbFechas.setValue(ULTIMOS_30);
        ponerFechas();
    }

    private void escucharFiltros() {
        txtBuscar.textProperty().addListener((obs, antes, ahora) -> {
            if (!preparando) {
                mostrarResultados();
            }
        });
        cmbUsuario.valueProperty().addListener((obs, antes, ahora) -> consultar());
        cmbAccion.valueProperty().addListener((obs, antes, ahora) -> consultar());
        dpDesde.valueProperty().addListener((obs, antes, ahora) -> consultar());
        dpHasta.valueProperty().addListener((obs, antes, ahora) -> consultar());
        cmbFechas.valueProperty().addListener((obs, antes, ahora) -> juntos(this::ponerFechas));
    }

    /** «Elegir fechas» deja las que estaban y muestra los dos calendarios. */
    private void ponerFechas() {
        Visibilidad.mostrar(boxFechas, ELEGIR.equals(cmbFechas.getValue()));
        if (!ELEGIR.equals(cmbFechas.getValue())) {
            LocalDate hoy = LocalDate.now();
            dpDesde.setValue(HOY.equals(cmbFechas.getValue()) ? hoy : hoy.minusDays(30));
            dpHasta.setValue(hoy);
        }
    }

    /** Varios cambios de filtro con una sola consulta al final. */
    private void juntos(Runnable cambios) {
        if (preparando) {
            cambios.run();
            return;
        }
        preparando = true;
        try {
            cambios.run();
        } finally {
            preparando = false;
        }
        consultar();
    }

    private String etiquetaAccion(String codigo) {
        if (codigo == null) {
            return "";
        }
        String nombre = NOMBRES_ACCION.get(codigo);
        if (nombre != null) {
            return nombre;
        }
        String legible = codigo.replace('_', ' ').toLowerCase(Locale.ROOT);
        return legible.substring(0, 1).toUpperCase(Locale.ROOT) + legible.substring(1);
    }

    private void consultar() {
        if (preparando) {
            return;
        }
        LocalDate desde = dpDesde.getValue();
        LocalDate hasta = dpHasta.getValue();
        if (desde != null && hasta != null && desde.isAfter(hasta)) {
            encontrados = List.of();
            mostrarResultados();
            lblVacio.setText("Revisa las fechas: la de inicio no puede ser posterior a la final.");
            return;
        }
        String usuario = cmbUsuario.getValue();
        Long usuarioId = (usuario == null || TODOS.equals(usuario)) ? null : idPorUsuario.get(usuario);
        String accion = cmbAccion.getValue();
        String codigo = (accion == null || TODAS.equals(accion)) ? null : codigoPorEtiqueta.get(accion);

        encontrados = auditoriaService.buscar(usuarioId, codigo, desde, hasta);
        log.debug("Registro de cambios: {} resultado(s)", encontrados.size());
        mostrarResultados();
    }

    /** Aplica el buscador y conserva el registro elegido si sigue en la lista. */
    private void mostrarResultados() {
        String buscado = sinTildes(txtBuscar.getText());
        List<AuditoriaLog> resultado = buscado.isBlank() ? encontrados : encontrados.stream()
                .filter(r -> sinTildes(nombreUsuario(r) + " " + etiquetaAccion(r.getAccion()) + " " + r.getDetalles())
                        .contains(buscado))
                .toList();
        int total = resultado.size();
        if (total > MAX_FILAS) {
            lblResultados.setText("Los 1.000 más recientes de " + String.format(Locale.GERMANY, "%,d", total)
                    + ": acota las fechas para ver el resto");
            resultado = resultado.subList(0, MAX_FILAS);
        } else {
            lblResultados.setText(total + (total == 1 ? " registro" : " registros"));
        }
        lblVacio.setText("Ningún registro coincide con esos filtros.");
        Visibilidad.mostrar(btnQuitarFiltros, hayFiltros());

        AuditoriaLog elegido = tablaRegistros.getSelectionModel().getSelectedItem();
        Long id = elegido == null ? null : elegido.getId();
        tablaRegistros.getItems().setAll(resultado);
        tablaRegistros.getSelectionModel().clearSelection();
        resultado.stream().filter(r -> id != null && Objects.equals(r.getId(), id)).findFirst()
                .or(() -> tablaRegistros.getItems().stream().findFirst())
                .ifPresent(r -> tablaRegistros.getSelectionModel().select(r));
    }

    private boolean hayFiltros() {
        return !txtBuscar.getText().isBlank() || !TODOS.equals(cmbUsuario.getValue())
                || !TODAS.equals(cmbAccion.getValue()) || !ULTIMOS_30.equals(cmbFechas.getValue());
    }

    private static String sinTildes(String texto) {
        return Normalizer.normalize(texto == null ? "" : texto, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT).trim();
    }

    @FXML
    public void handleQuitarFiltros() {
        juntos(this::valoresPorDefecto);
    }
}
