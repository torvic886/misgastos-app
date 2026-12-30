package com.misgastos.controller;

import com.misgastos.MisGastosApplication;
import com.misgastos.util.AvisoError;
import com.misgastos.util.Toast;
import javafx.scene.Node;
import javafx.scene.layout.Priority;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.shape.Circle;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.SVGPath;
import com.misgastos.service.SesionRecordadaService;
import com.misgastos.service.UsuarioService;
import com.misgastos.model.Usuario;
import com.misgastos.model.Ventana;
import javafx.application.Platform;

import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.layout.BorderPane;
import javafx.stage.Stage;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import javafx.scene.Cursor;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.stereotype.Component;

import java.io.InputStream;
import java.util.Optional;
import com.misgastos.util.Formatos;
import com.misgastos.diagnostico.ContextoLog;
import com.misgastos.diagnostico.ErroresHoy;
import com.misgastos.licencia.LicenciaService;
import com.misgastos.licencia.ModoSoloConsulta;
import com.misgastos.service.SesionActual;
import com.misgastos.service.TareaFijaService;
import com.misgastos.service.TareaService;
import java.text.Normalizer;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Locale;
import java.util.Objects;
import java.util.stream.Stream;
import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.PauseTransition;
import javafx.animation.Timeline;
import javafx.geometry.Rectangle2D;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import javafx.scene.input.KeyEvent;
import javafx.scene.paint.Color;
import javafx.stage.Popup;
import javafx.stage.Screen;
import javafx.stage.Window;
import javafx.stage.WindowEvent;
import javafx.util.Duration;

@Slf4j
@Component
public class DashboardController {

    // Labels del usuario en la top bar
    @FXML private Label lblUsuario;  // Mantener por compatibilidad
    @FXML private Label lblUsuarioNombre;
    @FXML private Label lblUsuarioRol;
    @FXML private Label lblAvisoLicencia;
    @FXML private Label lblAvatar;

    @FXML private BorderPane mainBorderPane;
    @FXML private VBox sidebar;

    // Referencias a los botones del menú
    @FXML private Button btnInicio;
    @FXML private Button btnCalendario;
    @FXML private Button btnGastos;
    @FXML private Button btnInformes;
    @FXML private Button btnUsuarios;
    @FXML private Button btnBilleteros;
    @FXML private Button btnReportesBilleteros;
    @FXML private Button btnConsultas;
    @FXML private Button btnRespaldo;
    @FXML private Button btnRegistroCambios;
    @FXML private Button btnDiagnostico;
    @FXML private Button btnPresupuestos;
    @FXML private Button btnCorregirDatos;
    @FXML private Button btnToggleMenu;
    @FXML private Button btnMaquinas;
    @FXML private Button btnTurnos;
    @FXML private Button btnNomina;
    @FXML private Button btnContadores;
    @FXML private Label lblGrupoMaquinas;
    @FXML private Label lblGrupoGastos;
    @FXML private Label lblGrupoPersonas;
    @FXML private Label lblGrupoSistema;
    @FXML private Label lblGrupoBi;
    @FXML private Button btnBiTablero;
    @FXML private Button btnBiAnalisis;
    @FXML private Button btnBiPlano;
    private boolean menuColapsado = false;
    /** Grupos del menú plegados (SISTEMA empieza plegado). Se reinicia en cada inicio de sesión. */
    private final Set<Label> gruposCerrados = new HashSet<>();
    /** Marca de los botones que el rol oculta: plegar o desplegar su grupo no los vuelve a mostrar. */
    private static final String OCULTO_POR_ROL = "oculto-por-rol";

    @FXML private Button btnBuscarMenu;
    @FXML private Label lblHora;
    @FXML private Label lblFecha;
    @FXML private HBox boxSesionActiva;

    /** Reloj de la barra superior: uno solo; se detiene al cerrar sesión o la ventana. */
    private Timeline relojBarra;
    /** Revisa cada minuto los errores de hoy para el número sobre el botón de Diagnóstico. */
    private Timeline revisionErrores;
    private Label avisoErrores;
    /** Número de tareas sobre el ícono de «Calendario» y su revisión cada 5 minutos (DEC-067). */
    private Label avisoTareas;
    private Timeline revisionTareas;
    private PauseTransition recordatorioTareas;
    private boolean avisoTareasMostrado;
    private static final DateTimeFormatter FORMATO_FECHA_BARRA =
            DateTimeFormatter.ofPattern("EEEE, d 'de' MMMM 'de' yyyy",
                    Locale.forLanguageTag("es-CO"));
    private static final KeyCombination ATAJO_BUSCAR =
            new KeyCodeCombination(KeyCode.K,
                    KeyCombination.SHORTCUT_DOWN);

    @Autowired
    private ApplicationContext springContext;

    @Autowired
    private SesionRecordadaService sesionService;

    @Autowired
    private UsuarioService usuarioService;

    @Autowired
    private TareaService tareaService;
    @Autowired
    private TareaFijaService tareaFijaService;

    @Autowired
    private SesionActual sesionActual;

    @FXML private Button btnClientes;

    private String username;
    private String rol;
    private Button botonActivo = null;

    // Ventanas que este usuario puede abrir. Mientras no se carguen (permisosListos = false) no se bloquea nada.
    private Set<Ventana> permisos = EnumSet.noneOf(Ventana.class);
    private boolean permisosListos = false;
    private boolean permisosPersonalizados = false;

    // Tamaño (en píxeles) con el que se muestra el avatar en la barra superior
    private static final double TAM_AVATAR = 40;

    @FXML
    public void initialize() {
        reiniciarPermisosDeSesion();

        log.debug("Dashboard inicializado");
        quitarDeshacerAlCambiarDePantalla();
        cargarVista("/fxml/inicio.fxml");
        configurarGruposPlegables();
        configurarBarraYAtajos();
        iniciarReloj();

        configurarModoCompacto();
        actualizarAvisoLicencia();

        marcarInicioActivo();
    }

    private void marcarInicioActivo() {
        if (btnInicio != null) {
            establecerBotonActivo(btnInicio);
        }
    }
    
    /**
     * Franja en la barra superior: modo solo consulta, o la fecha de fin cuando faltan pocos días de prueba
     * o de licencia. Respaldo la vuelve a calcular al activar una clave.
     */
    public void actualizarAvisoLicencia() {
        if (lblAvisoLicencia == null) {
            return;
        }
        String texto = null;
        boolean fuerte = false;
        try {
            LicenciaService.Resultado r = new LicenciaService().evaluar();
            DateTimeFormatter f = Formatos.FECHA;
            if (ModoSoloConsulta.activo()) {
                texto = "Modo solo consulta: activa tu licencia en Respaldo para guardar cambios";
                fuerte = true;
            } else if (r.estado() == LicenciaService.Estado.PRUEBA
                    && r.diasRestantes() <= 15 && r.vence() != null) {
                texto = "Prueba: termina el " + r.vence().format(f) + " (" + r.diasRestantes() + " día(s))";
                fuerte = r.diasRestantes() <= 3;
            } else if (r.estado() == LicenciaService.Estado.LICENCIADA
                    && r.diasRestantes() <= 15 && r.vence() != null) {
                texto = "Licencia: vence el " + r.vence().format(f) + " (" + r.diasRestantes() + " día(s))";
                fuerte = r.diasRestantes() <= 3;
            }
        } catch (Exception e) {
            log.warn("No se pudo revisar la licencia para la barra superior ({})", e.getClass().getSimpleName());
        }
        boolean ver = texto != null;
        lblAvisoLicencia.setText(ver ? texto : "");
        lblAvisoLicencia.setVisible(ver);
        lblAvisoLicencia.setManaged(ver);
        lblAvisoLicencia.getStyleClass().remove("aviso-licencia-fuerte");
        if (fuerte) {
            lblAvisoLicencia.getStyleClass().add("aviso-licencia-fuerte");
        }
    }

    private void reiniciarPermisosDeSesion() {
        // El controlador es un singleton: se borran los permisos de la sesión anterior
        permisos = EnumSet.noneOf(Ventana.class);
        permisosListos = false;
        permisosPersonalizados = false;
    }

    private void configurarModoCompacto() {
        // Modo compacto (responsive): con ventana angosta se reducen menú y márgenes
        mainBorderPane.sceneProperty().addListener((obs, antes, escena) -> {
            if (escena != null) {
                escena.widthProperty().addListener((o, a, ancho) -> aplicarModoCompacto(ancho.doubleValue()));
                aplicarModoCompacto(escena.getWidth());
            }
        });
    }

    public void setUsuario(String username) {
        this.username = username;
        actualizarLabelUsuario();
        actualizarAvatar();
        actualizarIndicadorSesion();
    }

    public void setRol(String rol) {
        this.rol = rol;
        log.debug("Rol recibido: {}", rol);
        actualizarLabelUsuario();

        cargarPermisos();
        if (permisosPersonalizados) {
            aplicarPermisosPersonalizados();
        } else {
            // Sin permisos guardados: el menú de siempre, según el rol
            configurarMenuPorRol();
        }
        iniciarAvisoErrores();
        iniciarAvisoTareas();
    }

    // ==================== PERMISOS POR VENTANA ====================

    /** Lee los permisos del usuario. Si algo falla, se usan los de su rol (el comportamiento de siempre). */
    private void cargarPermisos() {
        permisosPersonalizados = false;
        permisos = Ventana.porDefecto(rol);
        try {
            Optional<Usuario> usuarioOpt = usuarioService.buscarPorUsername(username);
            if (usuarioOpt.isPresent() && usuarioOpt.get().getPermisos() != null) {
                permisos = Ventana.efectivas(rol, usuarioOpt.get().getPermisos());
                permisosPersonalizados = true;
            }
        } catch (Exception e) {
            log.warn("No se pudieron leer los permisos de '{}'; se usan los de su rol", username, e);
            permisosPersonalizados = false;
            permisos = Ventana.porDefecto(rol);
        }
        permisosListos = true;
        log.debug("Permisos de '{}': {} (personalizados: {})", username, permisos, permisosPersonalizados);
    }

    private boolean abrirCalendarioEnLista;

    private boolean permitida(Ventana ventana) {
        return !permisosListos || permisos.contains(ventana);
    }

    /** true (y avisa) si el usuario no puede abrir esa ventana. */
    private boolean sinPermiso(Ventana ventana) {
        if (permitida(ventana)) {
            return false;
        }
        log.warn("Ventana bloqueada: el usuario '{}' no tiene permiso para {}", username, ventana);
        mostrarAlerta("Acceso Denegado", "No tiene permisos para acceder a esta sección");
        return true;
    }

    private Button botonDe(Ventana ventana) {
        return switch (ventana) {
            case INICIO -> btnInicio;
            case TAREAS -> null; // dentro de Calendario (DEC-085)
            case CALENDARIO -> btnCalendario;
            case GASTOS -> btnGastos;
            case INFORMES -> btnInformes;
            case CONSULTAS -> btnConsultas;
            case CLIENTES -> btnClientes;
            case BILLETEROS -> btnBilleteros;
            case REPORTES_BILLETEROS -> btnReportesBilleteros;
            case USUARIOS -> btnUsuarios;
            case PRESUPUESTOS -> btnPresupuestos;
            case REGISTRO_CAMBIOS -> btnRegistroCambios;
            case CORREGIR_DATOS -> btnCorregirDatos;
            case RESPALDO -> btnRespaldo;
            case DIAGNOSTICO -> btnDiagnostico;
            case MAQUINAS -> btnMaquinas;
            case CONTADORES -> btnContadores;
            case TURNOS -> btnTurnos;
            case NOMINA -> btnNomina;
            case BI_TABLERO -> btnBiTablero;
            case MODIFICAR_QUINCENAS -> null; // permiso de acción, sin botón en el menú
        };
    }

    /** Menú según los permisos guardados: solo quedan los botones permitidos. */
    private void aplicarPermisosPersonalizados() {
        log.debug("Menú según los permisos personalizados de '{}'", username);

        for (Ventana v : Ventana.values()) {
            Button boton = botonDe(v);
            if (boton != null && !permisos.contains(v)) {
                sidebar.getChildren().remove(boton);
            }
        }
        // «Análisis» y «Plano del casino» comparten el permiso del Tablero de negocios (DEC-052, DEC-053)
        if (!permisos.contains(Ventana.BI_TABLERO)) {
            sidebar.getChildren().remove(btnBiAnalisis);
            sidebar.getChildren().remove(btnBiPlano);
        }
        quitarGrupoSiVacio(lblGrupoGastos, "GASTOS");
        quitarGrupoSiVacio(lblGrupoPersonas, "PERSONAS");
        quitarGrupoSiVacio(lblGrupoSistema, "SISTEMA");
        quitarGrupoSiVacio(lblGrupoMaquinas, "MAQUINAS");
        quitarGrupoSiVacio(lblGrupoBi, "BI");
        
        if (!permisos.contains(Ventana.INICIO)) {
            abrirPrimeraVentanaPermitida();
        }
    }

    private void quitarGrupoSiVacio(Label titulo, String grupo) {
        if (titulo == null) {
            return;
        }
        boolean hayAlguna = false;
        for (Ventana v : Ventana.values()) {
            if (v.esPantalla() && grupo.equals(v.getGrupo()) && permisos.contains(v)) {
                hayAlguna = true;
                break;
            }
        }
        if (!hayAlguna) {
            sidebar.getChildren().remove(titulo);
        }
    }

    /** Si el usuario no tiene Inicio, al entrar se abre la primera ventana que sí tenga. */
    private void abrirPrimeraVentanaPermitida() {
        // Respaldo y Diagnóstico quedan fuera: piden su clave y no deben saltar al iniciar sesión
        Ventana[] orden = {
            Ventana.GASTOS, Ventana.INFORMES, Ventana.CONSULTAS, Ventana.CLIENTES, Ventana.BILLETEROS,
            Ventana.REPORTES_BILLETEROS, Ventana.MAQUINAS, Ventana.PRESUPUESTOS, Ventana.REGISTRO_CAMBIOS,
            Ventana.CORREGIR_DATOS, Ventana.USUARIOS
            
        };
        for (Ventana v : orden) {
            if (permisos.contains(v)) {
                abrirVentana(v);
                return;
            }
        }

        Label aviso = new Label("No tienes ventanas asignadas. Pide al administrador que te dé acceso.");
        aviso.setStyle("-fx-font-size: 14px; -fx-text-fill: -text-muted;");
        VBox contenedor = new VBox(aviso);
        contenedor.setAlignment(Pos.CENTER);
        contenedor.setStyle("-fx-background-color: -background;");
        mainBorderPane.setCenter(contenedor);
    }

    private void abrirVentana(Ventana ventana) {
        switch (ventana) {
            case GASTOS -> handleGastos();
            case INFORMES -> handleInformes();
            case CONSULTAS -> handleConsultas();
            case CLIENTES -> handleClientes();
            case BILLETEROS -> handleBilleteros();
            case REPORTES_BILLETEROS -> handleReportesBilleteros();
            case MAQUINAS -> handleMaquinas();
            case CONTADORES -> handleContadores();
            case TURNOS -> handleTurnos();
            case NOMINA -> handleNomina();
            case BI_TABLERO -> handleBiTablero();
            case PRESUPUESTOS -> handlePresupuestos();
            case REGISTRO_CAMBIOS -> handleRegistroCambios();
            case CORREGIR_DATOS -> handleCorregirDatos();
            case USUARIOS -> handleUsuarios();
            default -> handleInicio();
        }
    }

    // ==================== USUARIO Y AVATAR ====================

    private void actualizarLabelUsuario() {
        if (username != null && rol != null) {
            String rolMostrar = normalizarRol(rol);

            // Labels individuales de la top bar
            if (lblUsuarioNombre != null) {
                lblUsuarioNombre.setText(username);
            }

            if (lblUsuarioRol != null) {
                lblUsuarioRol.setText(rolMostrar);
            }

            // Mantener compatibilidad con el label original
            if (lblUsuario != null) {
                lblUsuario.setText("Usuario: " + username + " (" + rolMostrar + ")");
            }
        }
    }

    // Actualiza el avatar con la inicial del usuario
    private void actualizarAvatar() {
        if (lblAvatar != null && username != null && !username.isEmpty()) {
            // Obtener la primera letra del username en mayúscula
            String inicial = username.substring(0, 1).toUpperCase();
            lblAvatar.setText(inicial);

            // Opcional: Cambiar color del avatar según el rol
            if (esAdministrador()) {
                lblAvatar.setStyle(
                                "-fx-background-color: -warning;"
                );
            } else {
                lblAvatar.setStyle(
                    "-fx-background-color: -primary;"
                );
            }

            // Si el usuario tiene avatar (hombre/mujer), se muestra la imagen en lugar de la inicial
            aplicarImagenAvatar();
        }
    }

    private void aplicarModoCompacto(double ancho) {
        boolean compacto = ancho < 1100;
        if (compacto && !mainBorderPane.getStyleClass().contains("compact")) {
            mainBorderPane.getStyleClass().add("compact");
        } else if (!compacto) {
            mainBorderPane.getStyleClass().remove("compact");
        }
    }

    private void aplicarImagenAvatar() {
        try {
            Optional<Usuario> usuarioOpt = usuarioService.buscarPorUsername(username);
            if (usuarioOpt.isEmpty()) {
                return;
            }

            String avatar = usuarioOpt.get().getAvatar();
            String ruta = null;
            if ("HOMBRE".equals(avatar)) {
                ruta = "/images/avatar-hombre.png";
            } else if ("MUJER".equals(avatar)) {
                ruta = "/images/avatar-mujer.png";
            }
            if (ruta == null) {
                return; // sin avatar: se queda la inicial de siempre
            }

            try (InputStream in = getClass().getResourceAsStream(ruta)) {
                if (in == null) {
                    log.warn("No se encontró la imagen del avatar: {}", ruta);
                    return;
                }
                Image imagen = new Image(in, TAM_AVATAR * 2, TAM_AVATAR * 2, true, true);
                ImageView vista = new ImageView(imagen);
                vista.setFitWidth(TAM_AVATAR);
                vista.setFitHeight(TAM_AVATAR);
                vista.setPreserveRatio(true);
                vista.setClip(new Circle(TAM_AVATAR / 2, TAM_AVATAR / 2, TAM_AVATAR / 2));

                lblAvatar.setText("");
                lblAvatar.setGraphic(vista);
                lblAvatar.setStyle("-fx-background-color: transparent;");
            }
        } catch (Exception e) {
            log.warn("No se pudo mostrar el avatar del usuario '{}'", username, e);
        }
    }

    private String normalizarRol(String rol) {
        if ("ADMIN".equals(rol)) return "ADMINISTRADOR";
        if ("USER".equals(rol)) return "USUARIO";
        if ("ADMIN_GENERAL".equals(rol)) return "ADMINISTRADOR GENERAL";
        return rol;
    }

    private void establecerBotonActivo(Button nuevoBotonActivo) {
        if (botonActivo != null) {
            botonActivo.getStyleClass().remove("active");
        }

        if (nuevoBotonActivo != null && !nuevoBotonActivo.getStyleClass().contains("active")) {
            nuevoBotonActivo.getStyleClass().add("active");
        }

        Label grupo = grupoDe(nuevoBotonActivo);
        if (grupo != null && gruposCerrados.remove(grupo)) {
            actualizarGrupos();
        }

        botonActivo = nuevoBotonActivo;
        // Pantalla actual en cada línea del registro (DEC-023, ContextoLog)
        ContextoLog.pantalla(
                nuevoBotonActivo == null ? null : nuevoBotonActivo.getText());
        actualizarTituloVentana();
    }

    /** Título de la ventana: «ExpenseFlow · pantalla actual» (DEC-050). */
    public String tituloVentana() {
        String pantalla = botonActivo == null || botonActivo.getText() == null ? "" : botonActivo.getText().trim();
        return pantalla.isEmpty() ? "ExpenseFlow" : "ExpenseFlow · " + pantalla;
    }

    private void actualizarTituloVentana() {
        if (sidebar != null && sidebar.getScene() != null
                && sidebar.getScene().getWindow() instanceof Stage stage) {
            stage.setTitle(tituloVentana());
        }
    }

    private boolean esAdministrador() {
        return "ADMINISTRADOR".equals(rol) || "ADMIN".equals(rol) || esAdministradorGeneral();
    }

    private boolean esAdministradorGeneral() {
        return "ADMIN_GENERAL".equals(rol);
    }

    private boolean esUsuarioNormal() {
        return "USUARIO".equals(rol) || "USER".equals(rol);
    }

    private void configurarMenuPorRol() {
        log.debug("Configurando menú para el rol {}", rol);

        if (esUsuarioNormal()) {
            log.debug("Ocultando opciones de administrador");
            sidebar.getChildren().remove(lblGrupoSistema);
            sidebar.getChildren().remove(lblGrupoMaquinas);
            sidebar.getChildren().remove(btnMaquinas);
            sidebar.getChildren().remove(btnContadores);
            sidebar.getChildren().remove(btnTurnos);
            sidebar.getChildren().removeIf(node -> {
                if (node instanceof Button) {
                    Button btn = (Button) node;
                    return btn.getText().contains("Informes") ||
                            btn.getText().contains("Usuarios") ||
                            btn.getText().contains("Consultas") ||
                            btn.getText().contains("Respaldo") ||
                            btn.getText().contains("Registro de cambios") ||
                            btn.getText().contains("Presupuestos") ||
                            btn.getText().contains("Diagnóstico") ||
                            btn.getText().contains("Corregir datos");
                }
                return false;
            });
        }

        if (!esAdministradorGeneral() && btnUsuarios != null) {
            btnUsuarios.setVisible(false);
            btnUsuarios.setManaged(false);
            btnUsuarios.getProperties().put(OCULTO_POR_ROL, Boolean.TRUE);
            log.debug("Opción Usuarios oculta: el rol {} no es Administrador general", rol);
        }

        if (!esAdministradorGeneral() && btnNomina != null) {
            btnNomina.setVisible(false);
            btnNomina.setManaged(false);
            btnNomina.getProperties().put(OCULTO_POR_ROL, Boolean.TRUE);
            log.debug("Opción Nómina oculta: el rol {} no es Administrador general", rol);
        }

        // Inteligencia de negocios: sin permisos guardados solo la ve el Administrador general
        if (!esAdministradorGeneral()) {
            sidebar.getChildren().remove(lblGrupoBi);
            sidebar.getChildren().remove(btnBiTablero);
            sidebar.getChildren().remove(btnBiAnalisis);
            sidebar.getChildren().remove(btnBiPlano);
        }
    }



    // ==================== MENÚ: GRUPOS PLEGABLES ====================

    /**
     * Cada título de grupo (GASTOS, PERSONAS, MÁQUINAS, SISTEMA) se pliega con un clic.
     * Al iniciar, SISTEMA queda plegado y los demás abiertos; al ir a una opción se abre su grupo.
     */
    private void configurarGruposPlegables() {
        gruposCerrados.clear();
        if (lblGrupoSistema != null) {
            gruposCerrados.add(lblGrupoSistema);
        }
        for (Label titulo : titulosDeGrupo()) {
            titulo.getProperties().putIfAbsent("grupo-nombre", titulo.getText().replace("▾", "").replace("▸", "").trim());
            titulo.setCursor(Cursor.HAND);
            titulo.setOnMouseClicked(e -> {
                if (!gruposCerrados.remove(titulo)) {
                    gruposCerrados.add(titulo);
                }
                log.debug("Grupo {} {}", titulo.getProperties().get("grupo-nombre"),
                        gruposCerrados.contains(titulo) ? "plegado" : "abierto");
                actualizarGrupos();
            });
        }
        actualizarGrupos();
    }

    private List<Label> titulosDeGrupo() {
        return Stream.of(lblGrupoGastos, lblGrupoPersonas, lblGrupoMaquinas, lblGrupoBi, lblGrupoSistema)
                .filter(Objects::nonNull).toList();
    }

    /** Título del grupo al que pertenece un botón, según su posición en el menú. */
    private Label grupoDe(Button boton) {
        Label actual = null;
        for (Node n : sidebar.getChildren()) {
            if (n instanceof Label l && l.getStyleClass().contains("sidebar-group")) {
                actual = l;
            } else if (n == boton) {
                return actual;
            }
        }
        return null;
    }

    /**
     * Muestra u oculta los botones de cada grupo según su flecha. Con el menú contraído
     * (solo íconos) se ven todos, porque no hay títulos que pulsar. Los botones que el rol
     * oculta siguen ocultos.
     */
    private void actualizarGrupos() {
        Label actual = null;
        for (Node n : sidebar.getChildren()) {
            if (n instanceof Label l && l.getStyleClass().contains("sidebar-group")) {
                actual = l;
                Object nombre = l.getProperties().getOrDefault("grupo-nombre", l.getText());
                l.setText((gruposCerrados.contains(l) ? "▸ " : "▾ ") + nombre);
            } else if (actual != null && n instanceof Button b) {
                boolean mostrar = (menuColapsado || !gruposCerrados.contains(actual))
                        && !Boolean.TRUE.equals(b.getProperties().get(OCULTO_POR_ROL));
                b.setVisible(mostrar);
                b.setManaged(mostrar);
            }
        }
    }

    // ==================== BÚSQUEDA RÁPIDA (Ctrl + K) ====================

    @FXML
    public void handleBuscarMenu() {
        abrirBusquedaRapida();
    }

    /** Opciones del menú que este usuario puede abrir (las que siguen en el menú). */
    private List<Button> opcionesDelMenu() {
        List<Button> opciones = new ArrayList<>();
        for (Node n : sidebar.getChildren()) {
            if (n instanceof Button b && b != btnToggleMenu && b != btnBuscarMenu
                    && !Boolean.TRUE.equals(b.getProperties().get(OCULTO_POR_ROL))) {
                opciones.add(b);
            }
        }
        return opciones;
    }

    private static String sinTildes(String s) {
        return Normalizer.normalize(s == null ? "" : s, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
    }

    /** Cajita para escribir parte del nombre de una pantalla y abrirla con Enter (como un clic en el menú). */
    private void abrirBusquedaRapida() {
        Scene escena = mainBorderPane.getScene();
        if (escena == null || escena.getWindow() == null) {
            return;
        }
        List<Button> opciones = opcionesDelMenu();

        TextField campo = new TextField();
        campo.setPromptText("Escribe el nombre de una pantalla…");
        ListView<Button> lista = new ListView<>();
        lista.setCellFactory(lv -> new ListCell<>() {
            @Override
            protected void updateItem(Button b, boolean vacio) {
                super.updateItem(b, vacio);
                setText(vacio || b == null ? null : b.getText());
            }
        });
        lista.getItems().setAll(opciones);
        lista.getSelectionModel().selectFirst();
        lista.setPrefHeight(Math.min(8, Math.max(1, opciones.size())) * 34 + 6);

        Label ayuda = new Label("↑ ↓ para moverte · Enter para abrir · Esc para cerrar");
        ayuda.getStyleClass().add("busqueda-ayuda");

        VBox caja = new VBox(8, campo, lista, ayuda);
        // "root" para que los colores del sistema de diseño (definidos en .root) apliquen en la ventana emergente
        caja.getStyleClass().addAll("root", "busqueda-rapida");
        caja.getStylesheets().addAll(escena.getStylesheets());
        caja.setPrefWidth(420);

        Popup popup = new Popup();
        popup.setAutoHide(true);
        popup.setHideOnEscape(true);
        popup.getContent().add(caja);

        Runnable abrirSeleccion = () -> {
            Button elegido = lista.getSelectionModel().getSelectedItem();
            popup.hide();
            if (elegido != null) {
                elegido.fire();   // mismo efecto que el clic en el menú (incluye la revisión de permisos)
            }
        };

        campo.textProperty().addListener((obs, antes, texto) -> {
            String buscado = sinTildes(texto).trim();
            lista.getItems().setAll(opciones.stream()
                    .filter(b -> sinTildes(b.getText()).contains(buscado)).toList());
            lista.getSelectionModel().selectFirst();
        });
        campo.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            switch (e.getCode()) {
                case DOWN -> { lista.getSelectionModel().selectNext(); lista.scrollTo(lista.getSelectionModel().getSelectedIndex()); e.consume(); }
                case UP -> { lista.getSelectionModel().selectPrevious(); lista.scrollTo(lista.getSelectionModel().getSelectedIndex()); e.consume(); }
                case ENTER -> { abrirSeleccion.run(); e.consume(); }
                default -> { }
            }
        });
        lista.setOnMouseClicked(e -> {
            if (e.getClickCount() >= 1 && lista.getSelectionModel().getSelectedItem() != null) {
                abrirSeleccion.run();
            }
        });

        Window ventana = escena.getWindow();
        popup.show(ventana, ventana.getX() + (ventana.getWidth() - 420) / 2, ventana.getY() + 110);
        Platform.runLater(campo::requestFocus);
    }

    // ==================== ERRORES DE HOY (botón de Diagnóstico) ====================

    /**
     * Solo para administradores con acceso a Diagnóstico: un número rojo sobre el ícono con los
     * errores de hoy que todavía no vio. Se revisa al entrar y cada minuto, fuera del hilo de pantalla.
     */
    private void iniciarAvisoErrores() {
        if (revisionErrores != null) {
            revisionErrores.stop();
            revisionErrores = null;
        }
        if (btnDiagnostico == null || btnDiagnostico.getParent() == null || !esAdministrador()
                || (permisosListos && !permisos.contains(Ventana.DIAGNOSTICO))) {
            mostrarAvisoErrores(0);
            return;
        }
        if (avisoErrores == null) {
            avisoErrores = new Label();
            avisoErrores.getStyleClass().add("menu-aviso-errores");
            avisoErrores.setMouseTransparent(true);
            avisoErrores.setVisible(false);
            // El número flota sobre la esquina del ícono sin ocupar espacio (el texto del botón no se mueve)
            avisoErrores.setManaged(false);
            Node icono = btnDiagnostico.getGraphic();
            StackPane conAviso = new StackPane(icono, avisoErrores) {
                @Override
                protected void layoutChildren() {
                    super.layoutChildren();
                    avisoErrores.autosize();
                    avisoErrores.relocate(getWidth() - avisoErrores.getWidth() / 2 - 1,
                            -avisoErrores.getHeight() / 2 + 1);
                }
            };
            btnDiagnostico.setGraphic(conAviso);
        }
        revisarErrores();
        revisionErrores = new Timeline(
                new KeyFrame(Duration.minutes(1), e -> revisarErrores()));
        revisionErrores.setCycleCount(Animation.INDEFINITE);
        revisionErrores.play();
    }

    private void revisarErrores() {
        Thread hilo = new Thread(() -> {
            int n = ErroresHoy.instancia().sinVer(LocalDate.now());
            Platform.runLater(() -> mostrarAvisoErrores(n));
        }, "errores-hoy");
        hilo.setDaemon(true);
        hilo.start();
    }

    private void mostrarAvisoErrores(int n) {
        if (avisoErrores == null) {
            return;
        }
        boolean hay = n > 0;
        avisoErrores.setVisible(hay);
        avisoErrores.setText(n > 99 ? "99+" : String.valueOf(n));
        btnDiagnostico.setTooltip(hay
                ? new Tooltip(n == 1
                        ? "Hay 1 error de hoy sin revisar. Abre Diagnóstico para ver el detalle."
                        : "Hay " + n + " errores de hoy sin revisar. Abre Diagnóstico para ver el detalle.")
                : null);
    }

    // ==================== BARRA SUPERIOR: RELOJ Y SESIÓN ====================

    /** Atajo Ctrl + K y parada del reloj cuando la vista deja la ventana (cerrar sesión o cerrar). */
    private void configurarBarraYAtajos() {
        mainBorderPane.sceneProperty().addListener((obs, antes, escena) -> {
            if (escena == null) {
                detenerReloj();
                return;
            }
            escena.getAccelerators().put(ATAJO_BUSCAR, this::abrirBusquedaRapida);
            escena.windowProperty().addListener((o, ventanaAntes, ventana) -> {
                if (ventana == null) {
                    detenerReloj();
                } else {
                    ventana.addEventHandler(WindowEvent.WINDOW_HIDDEN, e -> detenerReloj());
                }
            });
        });
    }

    /** Un solo reloj por vista: si ya había uno (otro inicio de sesión), se detiene antes. */
    private void iniciarReloj() {
        detenerReloj();
        if (lblHora == null || lblFecha == null) {
            return;
        }
        actualizarReloj();
        relojBarra = new Timeline(
                new KeyFrame(Duration.seconds(1), e -> actualizarReloj()));
        relojBarra.setCycleCount(Animation.INDEFINITE);
        // Arranca al cambiar de segundo para que el reloj no vaya atrasado
        relojBarra.setDelay(Duration.millis(1000 - LocalTime.now().getNano() / 1_000_000.0));
        relojBarra.play();
    }

    private void detenerReloj() {
        if (relojBarra != null) {
            relojBarra.stop();
            relojBarra = null;
        }
        if (revisionErrores != null) {
            revisionErrores.stop();
            revisionErrores = null;
        }
        if (revisionTareas != null) {
            revisionTareas.stop();
            revisionTareas = null;
        }
        if (recordatorioTareas != null) {
            recordatorioTareas.stop();
            recordatorioTareas = null;
        }
    }

    private void actualizarReloj() {
        LocalDateTime ahora = LocalDateTime.now();
        int hora12 = ahora.getHour() % 12 == 0 ? 12 : ahora.getHour() % 12;
        lblHora.setText(String.format("%02d:%02d:%02d %s", hora12, ahora.getMinute(), ahora.getSecond(),
                ahora.getHour() < 12 ? "a. m." : "p. m."));
        String fecha = ahora.format(FORMATO_FECHA_BARRA);
        lblFecha.setText(fecha.isEmpty() ? fecha : Character.toUpperCase(fecha.charAt(0)) + fecha.substring(1));
    }

    /** «Sesión activa» solo si el usuario de esta sesión existe y está activo (no toca la autenticación). */
    private void actualizarIndicadorSesion() {
        if (boxSesionActiva == null) {
            return;
        }
        boolean activa = false;
        try {
            activa = username != null && usuarioService.buscarPorUsername(username)
                    .map(u -> Boolean.TRUE.equals(u.getActivo())).orElse(false);
        } catch (Exception e) {
            log.debug("No se pudo leer el estado del usuario para el indicador de sesión", e);
        }
        boxSesionActiva.setVisible(activa);
        boxSesionActiva.setManaged(activa);
    }

    @FXML
    public void handleToggleMenu() {
        menuColapsado = !menuColapsado;
        aplicarMenuColapsado();
    }

    private void aplicarMenuColapsado() {
        if (menuColapsado) {
            if (!sidebar.getStyleClass().contains("collapsed")) {
                sidebar.getStyleClass().add("collapsed");
            }
        } else {
            sidebar.getStyleClass().remove("collapsed");
        }

        for (Node n : sidebar.getChildren()) {
            if (n instanceof Button b) {
                b.setContentDisplay(menuColapsado ? ContentDisplay.GRAPHIC_ONLY : ContentDisplay.LEFT);
                b.setTooltip(menuColapsado ? new Tooltip(b.getText()) : null);
            } else if (n instanceof Label l) {
                l.setVisible(!menuColapsado);
                l.setManaged(!menuColapsado);
            }
        }
        actualizarGrupos();
        btnToggleMenu.setTooltip(new Tooltip(menuColapsado ? "Expandir menú" : "Contraer menú"));
    }

    /** Los avisos de tareas abren el Calendario en su vista «Lista» (DEC-085). */
    private void abrirListaDeTareas() {
        abrirCalendarioEnLista = true;
        try {
            handleCalendario();
        } finally {
            abrirCalendarioEnLista = false;
        }
    }

    @FXML
    public void handleCalendario() {
        if (sinPermiso(Ventana.CALENDARIO)) {
            return;
        }
        log.debug("Navegando a Calendario");
        establecerBotonActivo(btnCalendario);
        cargarVista("/fxml/calendario.fxml");
    }

    // ==================== AVISOS DE TAREAS (DEC-067, TAR-008, TAR-009) ====================

    /** Pone el número sobre el ícono de «Calendario», lo revisa cada 5 minutos y muestra la ventana al entrar. */
    private void iniciarAvisoTareas() {
        if (revisionTareas != null) {
            revisionTareas.stop();
            revisionTareas = null;
        }
        if (btnCalendario == null || btnCalendario.getParent() == null || !permitida(Ventana.TAREAS)) {
            return;
        }
        if (avisoTareas == null) {
            avisoTareas = new Label();
            avisoTareas.getStyleClass().addAll("menu-aviso-errores", "menu-tareas");
            avisoTareas.setMouseTransparent(true);
            avisoTareas.setVisible(false);
            avisoTareas.setManaged(false);
            Node icono = btnCalendario.getGraphic();
            StackPane conAviso = new StackPane(icono, avisoTareas) {
                @Override
                protected void layoutChildren() {
                    super.layoutChildren();
                    avisoTareas.autosize();
                    avisoTareas.relocate(getWidth() - avisoTareas.getWidth() / 2 - 1,
                            -avisoTareas.getHeight() / 2 + 1);
                }
            };
            btnCalendario.setGraphic(conAviso);
        }
        crearPeriodosFijos();
        revisarTareas();
        revisionTareas = new Timeline(new KeyFrame(Duration.minutes(5), e -> revisarTareas()));
        revisionTareas.setCycleCount(Animation.INDEFINITE);
        revisionTareas.play();
        if (!avisoTareasMostrado) {
            avisoTareasMostrado = true;
            // Después de que la ventana del programa ya esté a la vista
            Platform.runLater(() -> Platform.runLater(this::mostrarVentanaTareas));
        }
    }

    /** TAR-013: al iniciar sesión, antes del aviso, crea la tarea del periodo actual de cada tarea fija. */
    private void crearPeriodosFijos() {
        try {
            tareaFijaService.crearPeriodosPendientes(LocalDate.now());
        } catch (Exception e) {
            log.warn("No se pudieron crear los periodos de las tareas fijas", e);
        }
    }

    /** Actualiza el número del menú. Lo llaman el reloj de 5 minutos, el cambio de pantalla y Calendario. */
    void revisarTareas() {
        if (avisoTareas == null) {
            return;
        }
        Long yo = sesionActual.getUsuarioId();
        Thread hilo = new Thread(() -> {
            try {
                tareaFijaService.crearPeriodosPendientes(LocalDate.now());
                TareaService.Insignia i = tareaService.insignia(yo, LocalDateTime.now());
                Platform.runLater(() -> mostrarNumeroTareas(i));
            } catch (Exception e) {
                log.warn("No se pudieron revisar las tareas", e);
            }
        }, "tareas-avisos");
        hilo.setDaemon(true);
        hilo.start();
    }

    /** TAR-010: siempre el número de pendientes; rojo con vencidas, naranja con avisos, azul si todo va al día. */
    private void mostrarNumeroTareas(TareaService.Insignia i) {
        int n = i.total();
        boolean hay = n > 0;
        avisoTareas.setVisible(hay);
        avisoTareas.setText(n > 99 ? "99+" : String.valueOf(n));
        avisoTareas.getStyleClass().removeAll("menu-tareas-aviso", "menu-tareas-al-dia");
        switch (i.nivel()) {
            case AVISO -> avisoTareas.getStyleClass().add("menu-tareas-aviso");
            case AL_DIA -> avisoTareas.getStyleClass().add("menu-tareas-al-dia");
            default -> { }
        }
        String texto = n + (n == 1 ? " tarea pendiente" : " tareas pendientes")
                + (i.avisos().vacio() ? ", ninguna por ahora en aviso." : ". " + AvisoTareas.resumen(i.avisos()));
        btnCalendario.setTooltip(hay ? new Tooltip(texto) : null);
    }

    /** TAR-008 y TAR-009: la ventana al entrar; «Recordarme en 1 hora» la vuelve a mostrar. */
    private void mostrarVentanaTareas() {
        if (mainBorderPane.getScene() == null || !permitida(Ventana.TAREAS)) {
            return;
        }
        TareaService.Avisos a;
        try {
            a = tareaService.avisos(sesionActual.getUsuarioId(), LocalDateTime.now());
        } catch (Exception e) {
            log.warn("No se pudieron leer las tareas para el aviso al entrar", e);
            return;
        }
        if (a.vacio()) {
            return;
        }
        AvisoTareas.Respuesta r = AvisoTareas.mostrar(mainBorderPane.getScene().getWindow(),
                mainBorderPane.getScene().getStylesheets(), username, a);
        if (r == AvisoTareas.Respuesta.VER) {
            abrirListaDeTareas();
        } else if (r == AvisoTareas.Respuesta.RECORDAR) {
            if (recordatorioTareas != null) {
                recordatorioTareas.stop();
            }
            recordatorioTareas = new PauseTransition(Duration.hours(1));
            recordatorioTareas.setOnFinished(e -> mostrarVentanaTareas());
            recordatorioTareas.play();
        }
    }

    @FXML
    public void handleInicio() {
        if (sinPermiso(Ventana.INICIO)) {
            return;
        }
        log.debug("Navegando a Inicio");
        establecerBotonActivo(btnInicio);
        cargarVista("/fxml/inicio.fxml");
    }

    @FXML
    public void handleGastos() {
        if (sinPermiso(Ventana.GASTOS)) {
            return;
        }
        log.debug("Navegando a Gastos");
        establecerBotonActivo(btnGastos);
        cargarVistaConSubMenu();
    }

    /** Pantalla abierta que puede tener cambios sin guardar, y el botón del menú que la abrió (DEC-062). */
    private SalidaConCambios vistaConCambios;
    private Button botonVistaConCambios;

    /**
     * Antes de cambiar de pantalla o cerrar sesión: si la pantalla actual tiene cambios sin guardar,
     * ella pregunta. Si el usuario cancela, el menú vuelve a marcar esa pantalla.
     */
    private boolean puedeDejarVistaActual() {
        if (vistaConCambios == null || vistaConCambios.confirmarSalida()) {
            vistaConCambios = null;
            botonVistaConCambios = null;
            return true;
        }
        establecerBotonActivo(botonVistaConCambios);
        return false;
    }

    private void recordarVista(Object controlador) {
        if (controlador instanceof SalidaConCambios conCambios) {
            vistaConCambios = conCambios;
            botonVistaConCambios = botonActivo;
        }
    }

    private void cargarVistaConSubMenu() {
        if (!puedeDejarVistaActual()) {
            return;
        }
        try {
            StackPane container = new StackPane();
            container.setStyle("-fx-padding: 8; -fx-background-color: -background;");

            HBox submenu = new HBox(8);
            submenu.setAlignment(Pos.CENTER_RIGHT);
            submenu.setPickOnBounds(false);
            submenu.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);

            Button btnListar = botonBarra("Ver Historial",
                    "M13 3c-4.97 0-9 4.03-9 9H1l3.89 3.89.07.14L9 12H6c0-3.87 3.13-7 7-7s7 3.13 7 7-3.13 7-7 7c-1.93 0-3.68-.79-4.94-2.06l-1.42 1.42C8.27 19.99 10.51 21 13 21c4.97 0 9-4.03 9-9s-4.03-9-9-9zm-1 5v5l4.28 2.54.72-1.21-3.5-2.08V8H12z",
                    "toolbar-neutral");
            btnListar.setOnAction(e -> cargarVistaConRegreso("/fxml/lista-gastos.fxml"));
            submenu.getChildren().add(btnListar);

            if (esAdministrador()) {
                Button btnBuscarEditar = botonBarra("Buscar y Editar",
                        "M15.5 14h-.79l-.28-.27C15.41 12.59 16 11.11 16 9.5 16 5.91 13.09 3 9.5 3S3 5.91 3 9.5 5.91 16 9.5 16c1.61 0 3.09-.59 4.23-1.57l.27.28v.79l5 4.99L20.49 19l-4.99-5zm-6 0C7.01 14 5 11.99 5 9.5S7.01 5 9.5 5 14 7.01 14 9.5 11.99 14 9.5 14z",
                        "toolbar-blue");
                btnBuscarEditar.setOnAction(e -> cargarVistaConRegreso("/fxml/buscar-editar-gastos.fxml"));
                submenu.getChildren().add(btnBuscarEditar);

                Button btnPapelera = botonBarra("Papelera",
                        "M6 19c0 1.1.9 2 2 2h8c1.1 0 2-.9 2-2V7H6v12zM19 4h-3.5l-1-1h-5l-1 1H5v2h14V4z",
                        "toolbar-neutral");
                btnPapelera.setOnAction(e -> cargarVistaConRegreso("/fxml/papelera.fxml"));
                submenu.getChildren().add(btnPapelera);
            }

            FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/registro-gasto.fxml"));
            loader.setControllerFactory(springContext::getBean);
            //Parent vista = loader.load();

//            RegistroGastoController registroCtrl = loader.getController();
//            registroCtrl.setUsuarioActual(username);
//            registroCtrl.setEdicionPermitida(esAdministrador());

            long t0 = System.nanoTime();
            Parent vista = loader.load();
            log.info("Mis Gastos: FXML {} ms", (System.nanoTime() - t0) / 1_000_000);

            long t1 = System.nanoTime();
            RegistroGastoController registroCtrl = loader.getController();
            registroCtrl.setUsuarioActual(username);
            registroCtrl.setEdicionPermitida(esAdministrador());
            
            log.info("Mis Gastos: usuario y datos {} ms", (System.nanoTime() - t1) / 1_000_000);
            
            long t2 = System.nanoTime();
            Platform.runLater(() -> log.info("Mis Gastos: primer dibujo (pulso) {} ms",
                (System.nanoTime() - t2) / 1_000_000));
            
            // La vista ocupa todo el espacio; los botones quedan encima, en la esquina del encabezado de la tabla
            container.getChildren().addAll(vista, submenu);
            StackPane.setAlignment(submenu, Pos.TOP_RIGHT);
            StackPane.setMargin(submenu, new Insets(20, 16, 0, 0));
            mainBorderPane.setCenter(container);

        } catch (Exception e) {
            log.error("No se pudo cargar la pantalla de Mis Gastos", e);
            AvisoError.pantalla(Ventana.GASTOS.getEtiqueta(), e);
        }
    }

    /** Botón compacto de la barra de Mis Gastos: icono vectorial + texto. */
    private Button botonBarra(String texto, String icono, String claseColor) {
        Button b = new Button(texto);
        b.getStyleClass().addAll("toolbar-button", claseColor);
        SVGPath ic = new SVGPath();
        ic.setContent(icono);
        ic.getStyleClass().add("toolbar-icon");
        b.setGraphic(ic);
        return b;
    }

    @FXML
    public void handleInformes() {
        if (sinPermiso(Ventana.INFORMES)) {
            return;
        }
        log.debug("Navegando a Informes");
        establecerBotonActivo(btnInformes);
        cargarVista("/fxml/informes.fxml");
    }

    @FXML
    public void handleConsultas() {
        if (sinPermiso(Ventana.CONSULTAS)) {
            return;
        }
        log.debug("Navegando a Consultas");
        establecerBotonActivo(btnConsultas);
        cargarVista("/fxml/consulta-totales.fxml");
    }

    @FXML
    public void handleRespaldo() {
        if (sinPermiso(Ventana.RESPALDO)) {
            return;
        }
        // Pide la clave propia del respaldo (la primera vez, la crea)
        if (!ClaveRespaldo.pedirAcceso(mainBorderPane.getScene().getWindow(),
                usuarioService::autorizarClaveRespaldo)) {
            return;
        }
        log.debug("Navegando a Respaldo");
        establecerBotonActivo(btnRespaldo);
        cargarVista("/fxml/respaldo.fxml");
    }

    @FXML
    public void handleDiagnostico() {
        if (sinPermiso(Ventana.DIAGNOSTICO)) {
            return;
        }
        // Misma clave que el respaldo (la primera vez, la crea)
        if (!ClaveRespaldo.pedirAcceso(mainBorderPane.getScene().getWindow(),
                usuarioService::autorizarClaveRespaldo)) {
            return;
        }
        log.debug("Navegando a Diagnóstico y registros");
        establecerBotonActivo(btnDiagnostico);
        cargarVista("/fxml/diagnostico.fxml");
        // Al abrir Diagnóstico, los errores de hoy quedan como vistos
        mostrarAvisoErrores(0);
        Thread hilo = new Thread(() -> ErroresHoy.instancia()
                .marcarVistos(LocalDate.now()), "errores-vistos");
        hilo.setDaemon(true);
        hilo.start();
    }

    @FXML
    public void handleCorregirDatos() {
        if (sinPermiso(Ventana.CORREGIR_DATOS)) {
            return;
        }
        log.debug("Navegando a Corregir datos");
        establecerBotonActivo(btnCorregirDatos);
        cargarVista("/fxml/corregir-datos.fxml");
    }

    @FXML
    public void handleRegistroCambios() {
        if (sinPermiso(Ventana.REGISTRO_CAMBIOS)) {
            return;
        }
        log.debug("Navegando a Registro de cambios");
        establecerBotonActivo(btnRegistroCambios);
        cargarVista("/fxml/registro-cambios.fxml");
    }

    @FXML
    public void handlePresupuestos() {
        if (sinPermiso(Ventana.PRESUPUESTOS)) {
            return;
        }
        log.debug("Navegando a Presupuestos");
        establecerBotonActivo(btnPresupuestos);
        cargarVista("/fxml/presupuestos.fxml");
    }

    @FXML
    public void handleUsuarios() {
        if (!permitida(Ventana.USUARIOS)) {
            log.warn("Intento de abrir Gestión de usuarios sin ser Administrador general: usuario '{}'", username);
            mostrarAlerta("Acceso Denegado", "Solo el Administrador general puede gestionar usuarios");
            return;
        }
        log.debug("Navegando a Gestión de Usuarios");
        establecerBotonActivo(btnUsuarios);
        cargarVista("/fxml/gestion-usuarios.fxml");
    }

    @FXML
    public void handleBilleteros() {
        if (sinPermiso(Ventana.BILLETEROS)) {
            return;
        }
        log.debug("Navegando a Gestión de Billeteros");
        establecerBotonActivo(btnBilleteros);
        cargarVista("/fxml/gestion-billeteros.fxml");
    }
    
    @FXML
    public void handleMaquinas() {
        if (sinPermiso(Ventana.MAQUINAS)) {
            return;
        }
        log.debug("Navegando a Gestión de Máquinas");
        establecerBotonActivo(btnMaquinas);
        cargarVista("/fxml/gestion-maquinas.fxml");
    }
    
    @FXML
    public void handleTurnos() {
        if (sinPermiso(Ventana.TURNOS)) {
            return;
        }
        log.debug("Navegando a Turnos");
        establecerBotonActivo(btnTurnos);
        cargarVista("/fxml/gestion-turnos.fxml");
    }
    

    @FXML
    public void handleNomina() {
        if (!permitida(Ventana.NOMINA)) {
            log.warn("Intento de abrir Nómina sin ser Administrador general: usuario '{}'", username);
            mostrarAlerta("Acceso Denegado", "Solo el Administrador general puede ver la nómina");
            return;
        }
        log.debug("Navegando a Nómina");
        establecerBotonActivo(btnNomina);
        cargarVista("/fxml/nomina.fxml");
    }
    
    @FXML
    public void handleContadores() {
        if (sinPermiso(Ventana.CONTADORES)) {
            return;
        }
        log.debug("Navegando a Contadores");
        establecerBotonActivo(btnContadores);
        cargarVista("/fxml/contadores.fxml");
    }

    @FXML
    public void handleBiTablero() {
        if (sinPermiso(Ventana.BI_TABLERO)) {
            return;
        }
        log.debug("Navegando a Inteligencia de negocios");
        establecerBotonActivo(btnBiTablero);
        cargarVista("/fxml/bi-tablero.fxml");
    }

    @FXML
    public void handleBiAnalisis() {
        if (sinPermiso(Ventana.BI_TABLERO)) {
            return;
        }
        log.debug("Navegando a Análisis de negocios");
        establecerBotonActivo(btnBiAnalisis);
        cargarVista("/fxml/bi-analisis.fxml");
    }

    @FXML
    public void handleBiPlano() {
        if (sinPermiso(Ventana.BI_TABLERO)) {
            return;
        }
        log.debug("Navegando a Plano del casino");
        establecerBotonActivo(btnBiPlano);
        cargarVista("/fxml/bi-plano.fxml");
    }

    @FXML
    public void handleReportesBilleteros() {
        if (sinPermiso(Ventana.REPORTES_BILLETEROS)) {
            return;
        }
        log.debug("Navegando a Reportes de Billeteros");
        establecerBotonActivo(btnReportesBilleteros);
        cargarVista("/fxml/reportes-billeteros.fxml");
    }

    @FXML
    public void handleClientes() {
        if (sinPermiso(Ventana.CLIENTES)) {
            return;
        }
        log.debug("Navegando a Clientes");
        establecerBotonActivo(btnClientes);
        cargarVista("/fxml/clientes.fxml");
    }

    @FXML
    private void handleCerrarSesion() {
        if (!puedeDejarVistaActual()) {
            return;
        }
        detenerReloj();
        try {
            // Obtener Stage actual ANTES de cualquier cambio
            Stage stage = (Stage) mainBorderPane.getScene().getWindow();

            // Limpiar sesión "Recordarme"
            Optional<Usuario> usuarioOpt = usuarioService.buscarPorUsername(this.username);
            if (usuarioOpt.isPresent()) {
                sesionService.eliminarSesion(usuarioOpt.get().getId());
                log.debug("Sesión 'Recordarme' eliminada para el usuario '{}'", this.username);
            }

            // Desde aquí el registro ya no lleva usuario ni pantalla
            ContextoLog.cerrarSesion();

            // Cargar vista de Login
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/login.fxml"));
            loader.setControllerFactory(springContext::getBean);

            Parent root = loader.load();
            LoginController loginController = loader.getController();

            // Calcular tamaño del login (55% ancho, 80% alto)
            Rectangle2D screenBounds =
                Screen.getPrimary().getVisualBounds();
            double loginWidth = screenBounds.getWidth() * 0.55;
            double loginHeight = screenBounds.getHeight() * 0.80;

            // Crear nueva escena con estilos
            Scene scene = new Scene(root);
            scene.getStylesheets().add(
                getClass().getResource("/css/styles.css").toExternalForm()
            );
            // Mismo tono que el borde del fondo del login: sin franjas blancas al redimensionar
            scene.setFill(Color.web("#121214"));

            // El login va en una ventana nueva, como al arrancar. Desmaximizar y achicar la misma
            // ventana dejaba en Windows la barra y el borde sin pintar (marco blanco y restos del panel).
            Stage ventanaLogin = new Stage();
            ventanaLogin.getIcons().setAll(stage.getIcons());
            ventanaLogin.setTitle(MisGastosApplication.TITULO_LOGIN);
            ventanaLogin.setScene(scene);
            ventanaLogin.setMinWidth(Math.min(500, screenBounds.getWidth()));
            ventanaLogin.setMinHeight(Math.min(700, screenBounds.getHeight()));
            ventanaLogin.setWidth(loginWidth);
            ventanaLogin.setHeight(loginHeight);
            ventanaLogin.centerOnScreen();
            ventanaLogin.show();
            stage.close();

            Platform.runLater(() -> {
                log.debug("Login restaurado ({}x{})", (int) loginWidth, (int) loginHeight);

                // Limpiar campos del login
                if (loginController != null) {
                    loginController.restaurarVentana();
                }
            });

            log.info("Sesión cerrada por el usuario '{}'", this.username);

        } catch (Exception e) {
            log.error("No se pudo cerrar la sesión correctamente", e);
            mostrarAlerta("Error Crítico", "No se pudo cerrar la sesión correctamente");
        }
    }

    private void cargarVista(String fxmlPath) {
        // Bloqueo central: aunque alguien llegue aquí sin pasar por el menú, sin permiso no se abre
        Ventana destino = Ventana.deRuta(fxmlPath);
        if (destino != null && sinPermiso(destino)) {
            return;
        }

        if (!puedeDejarVistaActual()) {
            return;
        }

        log.debug("Cargando vista {}", fxmlPath);
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource(fxmlPath));
            loader.setControllerFactory(springContext::getBean);
            loader.setClassLoader(getClass().getClassLoader());

            Parent vista = loader.load();

            if (fxmlPath.contains("gestion-usuarios")) {
                GestionUsuariosController controller = loader.getController();
                controller.setUsuarioActual(username);
                controller.setAlActualizarUsuarioActual(this::actualizarAvatar);
            }
            
            if (loader.getController() instanceof CalendarioController calendario) {
                calendario.setAlCambiar(this::revisarTareas);
                if (abrirCalendarioEnLista) {
                    calendario.verLista();
                }
            }

            if (loader.getController() instanceof InicioController inicio) {
                boolean puedeGastos = permitida(Ventana.GASTOS);
                inicio.configurarAcciones(
                        puedeGastos,
                        puedeGastos && esAdministrador(),
                        () -> cargarVistaConRegreso("/fxml/lista-gastos.fxml"),
                        () -> cargarVistaConRegreso("/fxml/buscar-editar-gastos.fxml"));
                inicio.mostrarNegocio(this::permitida, irA -> {
                    switch (irA) {
                        case CONTADORES -> handleContadores();
                        case ANALISIS -> handleBiAnalisis();
                        case PRESUPUESTOS -> handlePresupuestos();
                        case NOMINA -> handleNomina();
                    }
                });
                inicio.mostrarTareas(permitida(Ventana.TAREAS), this::abrirListaDeTareas);
            }

            recordarVista(loader.getController());
            mainBorderPane.setCenter(vista);
            revisarTareas();
        } catch (Exception e) {
            log.error("No se pudo cargar la pantalla {}", fxmlPath, e);
            AvisoError.pantalla(nombreDe(fxmlPath), e);
        }
    }

    private void quitarDeshacerAlCambiarDePantalla() {
        mainBorderPane.centerProperty().addListener((o, antes, nueva) -> Toast.alCambiarPantalla());
    }

    /** Nombre con el que el usuario conoce la pantalla, para los avisos. */
    private static String nombreDe(String fxmlPath) {
        return switch (fxmlPath) {
            case "/fxml/lista-gastos.fxml" -> "Historial";
            case "/fxml/buscar-editar-gastos.fxml" -> "Buscar y Editar";
            case "/fxml/papelera.fxml" -> "Papelera";
            case "/fxml/bi-analisis.fxml" -> "Análisis";
            case "/fxml/bi-plano.fxml" -> "Plano del casino";
            default -> {
                Ventana ventana = Ventana.deRuta(fxmlPath);
                yield ventana == null ? "la pantalla" : ventana.getEtiqueta();
            }
        };
    }

    /** Carga una pantalla de Mis Gastos con una barra superior para volver a Mis Gastos. */
    private void cargarVistaConRegreso(String fxmlPath) {
        Ventana destino = Ventana.deRuta(fxmlPath);
        if (destino != null && sinPermiso(destino)) {
            return;
        }

        if (!puedeDejarVistaActual()) {
            return;
        }

        log.debug("Cargando vista {} con botón de regreso", fxmlPath);
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource(fxmlPath));
            loader.setControllerFactory(springContext::getBean);
            loader.setClassLoader(getClass().getClassLoader());
            Parent vista = loader.load();

            if (loader.getController() instanceof ListaGastosController historial) {
                historial.setEdicionPermitida(esAdministrador());
            }

            Button btnVolver = botonBarra("Volver a Mis Gastos",
                    "M20 11H7.83l5.59-5.59L12 4l-8 8 8 8 1.41-1.41L7.83 13H20v-2z",
                    "toolbar-neutral");
            btnVolver.setOnAction(e -> {
                log.debug("Volviendo a Mis Gastos");
                handleGastos();
            });

            HBox barra = new HBox(btnVolver);
            barra.setAlignment(Pos.CENTER_LEFT);
            barra.setStyle("-fx-padding: 8 8 0 8; -fx-background-color: -background;");

            VBox contenedor = new VBox(barra, vista);
            contenedor.setStyle("-fx-background-color: -background;");
            VBox.setVgrow(vista, Priority.ALWAYS);

            mainBorderPane.setCenter(contenedor);
        } catch (Exception e) {
            log.error("No se pudo cargar la pantalla {}", fxmlPath, e);
            AvisoError.pantalla(nombreDe(fxmlPath), e);
        }
    }

    private void mostrarAlerta(String titulo, String mensaje) {
        Alert alert = new Alert(Alert.AlertType.WARNING);
        alert.setTitle(titulo);
        alert.setHeaderText(null);
        alert.setContentText(mensaje);

        // Aplicar estilos consistentes
        alert.getDialogPane().getStylesheets().add(
            getClass().getResource("/css/styles.css").toExternalForm()
        );

        alert.showAndWait();
    }
}