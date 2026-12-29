package com.misgastos.controller;

import com.misgastos.model.Usuario;
import com.misgastos.service.SesionRecordadaService;
import com.misgastos.service.UsuarioService;
import com.misgastos.service.SesionActual;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.layout.Pane;
import javafx.fxml.FXMLLoader;
import javafx.fxml.Initializable;
import javafx.geometry.Rectangle2D;
import javafx.scene.layout.Region;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.stage.Screen;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import javafx.scene.paint.Color;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.stereotype.Component;
import java.net.URL;
import java.util.Optional;
import java.util.ResourceBundle;
import com.misgastos.licencia.LicenciaService;
import com.misgastos.licencia.ModoSoloConsulta;
import javafx.event.ActionEvent;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.layout.VBox;
import java.util.ArrayList;
import java.util.List;
import java.util.prefs.Preferences;
import javafx.geometry.Bounds;
import javafx.scene.input.MouseEvent;
import javafx.stage.Popup;
import javafx.geometry.Pos;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.SVGPath;
import lombok.extern.slf4j.Slf4j;
import com.misgastos.util.Formatos;
import java.time.format.DateTimeFormatter;
import java.util.Set;
import javafx.scene.text.TextAlignment;


@Slf4j
@Component
public class LoginController implements Initializable {
    
    @FXML
    private TextField txtUsername;
    
    @FXML
    private PasswordField txtPassword;
    
    @FXML
    private CheckBox checkRecordarme;
    
    @FXML
    private Button btnLogin;
    
    @Autowired
    private UsuarioService usuarioService;
    
    @Autowired 
    private SesionActual sesionActual;
    
    @Autowired
    private SesionRecordadaService sesionService;
    
    @Autowired
    private ApplicationContext springContext;
 
    private final LicenciaService licenciaService = new LicenciaService();    
    
    private boolean dashboardAbierto = false;
    
    private boolean ajustandoVentana = false;
    
    private static final String PREF_USUARIOS = "usuarios_recientes";
    private static final int MAX_USUARIOS = 8;
    
    // Lista de usuarios usados antes (se crea de nuevo cada vez que se carga el login)
    private Popup popupUsuarios;
    private VBox listaPopup;
    private List<String> sugerencias = new ArrayList<>();
    private int indiceSugerencia = 0;
    private boolean eligiendoUsuario = false;
    private Label lblAvisoLicencia;
    
    private boolean esperandoPantallaCarga;

    @Override
    public void initialize(URL location, ResourceBundle resources) {
    	reiniciarEstado();
    	programarConfiguracionInicial();
    }

    private void reiniciarEstado() {
    	dashboardAbierto = false;
    }

    private void programarConfiguracionInicial() {
    	Platform.runLater(() -> {
            configurarEventosEnter();
            configurarNavegacionTab();
            configurarUsuariosRecientes();
            configurarVentanaLogin(); // 🔥 NUEVO: Configurar ventana de login
            if (!esperandoPantallaCarga) {
                comprobacionesIniciales();
            }
        });
    }

    /**
     * Al arrancar el programa: la licencia y el inicio automático de «Recordarme» esperan a que
     * la pantalla de carga se cierre (MisGastosApplication llama a {@link #continuarTrasCarga()}).
     * Al volver al login tras cerrar sesión no hay pantalla de carga y corren enseguida.
     */
    public void esperarPantallaCarga() {
        esperandoPantallaCarga = true;
    }

    public void continuarTrasCarga() {
        esperandoPantallaCarga = false;
        // Después de los runLater de initialize, para que la ventana ya esté configurada
        Platform.runLater(this::comprobacionesIniciales);
    }

    private void comprobacionesIniciales() {
        if (!verificarLicencia()) {
            return;
        }
        verificarSesionGuardada();
        txtUsername.requestFocus();
    }
    
    /**
     * 🔥 NUEVO: Configura el tamaño de la ventana de login
     */
    private void configurarVentanaLogin() {
        try {
            // Usar Platform.runLater para asegurar que el Stage esté completamente inicializado
            Platform.runLater(() -> {
                Stage stage = obtenerStageActual();
                if (stage != null && !dashboardAbierto) {
                    // Asegurar que NO esté maximizado
                    if (stage.isMaximized()) {
                        stage.setMaximized(false);
                    }
                    
                    // Calcular tamaño más grande (75% ancho, 90% alto)
                    Rectangle2D screenBounds = Screen.getPrimary().getVisualBounds();
                    double loginWidth = screenBounds.getWidth() * 0.75;
                    double loginHeight = screenBounds.getHeight() * 0.90;
                    
                    // Establecer tamaño del login
                    stage.setWidth(loginWidth);
                    stage.setHeight(loginHeight);
                    stage.centerOnScreen();
                    
                    log.debug("Ventana de login configurada ({}x{})",
                            (int) loginWidth, (int) loginHeight);
                }
            });
        } catch (Exception e) {
        	log.warn("No se pudo configurar la ventana de login", e);
        }
    }
    
    /**
     * Configura Enter para login rápido
     */
    private void configurarEventosEnter() {
        txtUsername.setOnKeyPressed(this::handleKeyPressed);
        txtPassword.setOnKeyPressed(this::handleKeyPressed);
        checkRecordarme.setOnKeyPressed(this::handleKeyPressed);
    }
    
    /**
     * Configura navegación con Tab
     */
    private void configurarNavegacionTab() {
        txtUsername.setOnKeyPressed(event -> {
            KeyCode codigo = event.getCode();
            if (codigo == KeyCode.DOWN) {
                event.consume();
                if (sugerenciasVisibles()) {
                    indiceSugerencia = (indiceSugerencia + 1) % sugerencias.size();
                    resaltarSugerencia();
                } else {
                    mostrarSugerencias(true);
                }
            } else if (codigo == KeyCode.UP) {
                event.consume();
                if (sugerenciasVisibles()) {
                    indiceSugerencia = (indiceSugerencia - 1 + sugerencias.size()) % sugerencias.size();
                    resaltarSugerencia();
                }
            } else if (codigo == KeyCode.ESCAPE) {
                ocultarSugerencias();
            } else if (codigo == KeyCode.TAB || codigo == KeyCode.ENTER) {
                event.consume();
                if (sugerenciasVisibles()) {
                    // Enter/Tab eligen la sugerencia resaltada y pasan a la contraseña
                    elegirSugerencia(sugerencias.get(indiceSugerencia));
                } else if (codigo == KeyCode.ENTER
                        && !txtPassword.getText().isEmpty()
                        && !txtUsername.getText().isBlank()) {
                    handleLogin();
                } else {
                    txtPassword.requestFocus();
                }
            }
        });
        
        txtPassword.setOnKeyPressed(event -> {
            if (event.getCode() == KeyCode.TAB) {
                event.consume();
                checkRecordarme.requestFocus();
            } else if (event.getCode() == KeyCode.ENTER) {
                handleLogin();
            }
        });
        
        checkRecordarme.setOnKeyPressed(event -> {
            if (event.getCode() == KeyCode.TAB) {
                event.consume();
                if (btnLogin != null) {
                    btnLogin.requestFocus();
                }
            } else if (event.getCode() == KeyCode.ENTER) {
                handleLogin();
            }
        });
    }
    
    private void handleKeyPressed(KeyEvent event) {
        if (event.getCode() == KeyCode.ENTER) {
            handleLogin();
        }
    }
    
    // ==================== USUARIOS RECIENTES ====================
    
    private List<String> leerUsuariosRecientes() {
        String raw = Preferences.userNodeForPackage(LoginController.class).get(PREF_USUARIOS, "");
        List<String> lista = new ArrayList<>();
        for (String u : raw.split("\\|")) {
            if (!u.isBlank()) {
                lista.add(u.trim());
            }
        }
        return lista;
    }

    private void guardarUsuarioReciente(String username) {
        List<String> lista = leerUsuariosRecientes();
        lista.removeIf(u -> u.equalsIgnoreCase(username));
        lista.add(0, username);
        while (lista.size() > MAX_USUARIOS) {
            lista.remove(lista.size() - 1);
        }
        Preferences.userNodeForPackage(LoginController.class)
            .put(PREF_USUARIOS, String.join("|", lista));
    }

    private void configurarUsuariosRecientes() {
        // El campo de usuario siempre empieza en blanco.
        // Los usuarios usados antes se ven al hacer clic en el campo.
        txtUsername.clear();

        // La lista se crea de nuevo cada vez que se carga el login,
        // así funciona igual después de cerrar sesión.
        if (popupUsuarios != null) {
            popupUsuarios.hide();
        }
        popupUsuarios = new Popup();
        popupUsuarios.setAutoHide(false);
        listaPopup = new VBox(2);
        listaPopup.setStyle(
            "-fx-background-color: white; -fx-background-radius: 10; "
            + "-fx-border-color: #e2e8f0; -fx-border-radius: 10; -fx-padding: 6; "
            + "-fx-effect: dropshadow(gaussian, rgba(0,0,0,0.25), 12, 0, 0, 4);");
        popupUsuarios.getContent().add(listaPopup);
        sugerencias = new ArrayList<>();
        indiceSugerencia = 0;

        // Al escribir: la lista se filtra por lo que se escribe
        txtUsername.textProperty().addListener((o, a, b) -> {
            if (!eligiendoUsuario) {
                mostrarSugerencias(false);
            }
        });

        // Al hacer clic con el mouse: siempre se muestra la lista completa
        txtUsername.setOnMouseClicked(e -> mostrarSugerencias(true));

        // La lista se cierra al salir del campo de usuario
        txtUsername.focusedProperty().addListener((o, a, enfocado) -> {
            if (!enfocado) {
                ocultarSugerencias();
            }
        });

        // ... y al hacer clic en cualquier otra parte de la ventana
        if (txtUsername.getScene() != null) {
            txtUsername.getScene().addEventFilter(MouseEvent.MOUSE_PRESSED, e -> {
                if (!(e.getTarget() instanceof Node) || !esDescendiente((Node) e.getTarget(), txtUsername)) {
                    ocultarSugerencias();
                }
            });
        }
    }

    private boolean esDescendiente(Node nodo, Node ancestro) {
        for (Node n = nodo; n != null; n = n.getParent()) {
            if (n == ancestro) {
                return true;
            }
        }
        return false;
    }

    private boolean sugerenciasVisibles() {
        return popupUsuarios != null && popupUsuarios.isShowing() && !sugerencias.isEmpty();
    }

    /**
     * Muestra la lista de usuarios usados antes.
     * @param todos true = muestra todos los usuarios (clic del mouse);
     *              false = filtra por lo que hay escrito (al escribir).
     */
    private void mostrarSugerencias(boolean todos) {
        String filtro = txtUsername.getText() == null ? "" : txtUsername.getText().trim().toLowerCase();
        sugerencias = leerUsuariosRecientes().stream()
            .filter(u -> todos || filtro.isEmpty() || u.toLowerCase().contains(filtro))
            .filter(u -> todos || !u.equalsIgnoreCase(filtro))
            .toList();

        if (sugerencias.isEmpty() || !txtUsername.isFocused()) {
            ocultarSugerencias();
            return;
        }

        indiceSugerencia = 0;
        pintarSugerencias();

        Bounds b = txtUsername.localToScreen(txtUsername.getBoundsInLocal());
        if (b == null) {
            return;
        }
        listaPopup.setPrefWidth(b.getWidth());
        if (popupUsuarios.isShowing()) {
            popupUsuarios.setAnchorX(b.getMinX());
            popupUsuarios.setAnchorY(b.getMaxY() + 2);
        } else {
            popupUsuarios.show(txtUsername, b.getMinX(), b.getMaxY() + 2);
        }
    }

    private void pintarSugerencias() {
        listaPopup.getChildren().clear();
        for (int i = 0; i < sugerencias.size(); i++) {
            final int pos = i;
            final String usuario = sugerencias.get(i);
            Label lbl = new Label(usuario);
            lbl.setMaxWidth(Double.MAX_VALUE);
            lbl.setOnMouseEntered(e -> {
                indiceSugerencia = pos;
                resaltarSugerencia();
            });
            lbl.setOnMousePressed(e -> elegirSugerencia(usuario));
            listaPopup.getChildren().add(lbl);
        }
        resaltarSugerencia();
    }

    private void resaltarSugerencia() {
        String base = "-fx-font-size: 14px; -fx-padding: 8 12; -fx-background-radius: 6; -fx-cursor: hand;";
        for (int i = 0; i < listaPopup.getChildren().size(); i++) {
            Node n = listaPopup.getChildren().get(i);
            n.setStyle(i == indiceSugerencia
                ? base + " -fx-background-color: #eef2ff; -fx-text-fill: #3730a3; -fx-font-weight: bold;"
                : base + " -fx-background-color: transparent; -fx-text-fill: #1e293b;");
        }
    }

    private void elegirSugerencia(String usuario) {
        eligiendoUsuario = true;
        ocultarSugerencias();
        txtUsername.setText(usuario);
        txtUsername.positionCaret(usuario.length());
        eligiendoUsuario = false;
        txtPassword.requestFocus();
    }

    private void ocultarSugerencias() {
        if (popupUsuarios != null && popupUsuarios.isShowing()) {
            popupUsuarios.hide();
        }
    }
    
    /**
     * Verifica si existe una sesión "Recordarme" válida
     */
    
    /**
     * Revisa la licencia antes de permitir el acceso.
     * Devuelve false si no hay licencia ni prueba vigente (la app se cierra).
     */
    private boolean verificarLicencia() {
        LicenciaService.Resultado r = licenciaService.evaluar();
        if (r.estado() != LicenciaService.Estado.VENCIDA) {
            ModoSoloConsulta.desactivar();
        }

        if (r.estado() == LicenciaService.Estado.LICENCIADA) {
            // Solo en los últimos días de la licencia, igual que en la prueba
            if (r.diasRestantes() <= DIAS_AVISO_PRUEBA) {
                String fin = r.vence() == null ? "" : " (" + r.vence().format(FECHA_AVISO) + ")";
                String texto = r.diasRestantes() == 0
                    ? "Tu licencia vence hoy" + fin + "."
                    : "Tu licencia vence en " + r.diasRestantes() + " día(s)" + fin + ".";
                log.info("Aviso de licencia por vencer en el login ({} día(s))", r.diasRestantes());
                mostrarAvisoLicencia(texto + " Comunícate con tu proveedor para renovarla.");
            }
            return true;
        }
        
        if (r.estado() == LicenciaService.Estado.PRUEBA) {
            long dias = r.diasRestantes();
            if (dias <= DIAS_AVISO_PRUEBA) {
                String fin = r.vence() == null ? "" : " (" + r.vence().format(FECHA_AVISO) + ")";
                String texto = dias == 0 ? "Tu periodo de prueba termina hoy" + fin + "."
                    : "Tu periodo de prueba termina en " + dias + " día(s)" + fin + ".";
                mostrarAvisoLicencia(texto + " Para seguir guardando datos, activa tu licencia en Respaldo.");
                // Ventana emergente solo en días clave, para no molestar cada vez
                if (DIAS_VENTANA_PRUEBA.contains(dias)) {
                    log.info("Aviso de fin de prueba en el login ({} día(s))", dias);
                    mostrarAlerta("Periodo de prueba", texto
                        + "\nCuando termine, el programa queda en modo solo consulta: podrás ver y exportar"
                        + " tus datos, pero no guardar cambios hasta activar la licencia.",
                        Alert.AlertType.INFORMATION);
                }
            }
            return true;
        }
        return mostrarActivacion(r.motivo(), r.licenciaGuardadaNoValida());
    }

    /** Días antes del fin de la prueba o de la licencia en que se muestra la franja del login. */
    private static final int DIAS_AVISO_PRUEBA = 15;
    /** Días en que, además, sale una ventana emergente. */
    private static final Set<Long> DIAS_VENTANA_PRUEBA = Set.of(15L, 7L, 3L, 1L, 0L);
    private static final DateTimeFormatter FECHA_AVISO =
        Formatos.FECHA;
    
    

    private void mostrarAvisoLicencia(String texto) {
        if (lblAvisoLicencia == null) {
            lblAvisoLicencia = new Label();
            lblAvisoLicencia.setWrapText(true);
            lblAvisoLicencia.setMaxWidth(Double.MAX_VALUE);
            lblAvisoLicencia.setMinHeight(Region.USE_PREF_SIZE); // permite varias líneas sin cortar
            lblAvisoLicencia.setAlignment(Pos.CENTER);
            lblAvisoLicencia.setTextAlignment(TextAlignment.CENTER);
            lblAvisoLicencia.setStyle(
                "-fx-background-color: #fffbeb; -fx-text-fill: #92400e; -fx-font-size: 12.5px; "
                + "-fx-font-weight: bold; -fx-padding: 10 12; -fx-background-radius: 8; "
                + "-fx-border-color: #fcd34d; -fx-border-radius: 8;");
            VBox.setMargin(lblAvisoLicencia, new Insets(10, 0, 0, 0)); // separacion del boton
            Parent padre = btnLogin.getParent();
            if (padre instanceof Pane p) {
                p.getChildren().add(p.getChildren().indexOf(btnLogin) + 1, lblAvisoLicencia);
                // El card tiene alto fijo: se agranda para que la franja no apriete el footer
                if (p.getParent() instanceof Region card) {
                    card.setPrefHeight(card.getPrefHeight() + 90);
                    card.setMaxHeight(card.getMaxHeight() + 90);
                }
            } else {
                log.warn("No se pudo mostrar el aviso de licencia: el botón de login no está en un contenedor compatible");
            }
        }
        lblAvisoLicencia.setText(texto);
    }

    private boolean mostrarActivacion(String motivo, boolean licenciaGuardadaNoValida) {
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.setTitle("Activación requerida");
        dialog.setHeaderText(motivo + ".\nIngresa tu clave de activación, o entra en modo solo consulta"
            + "\npara ver y exportar tus datos sin guardar cambios."
            + (licenciaGuardadaNoValida
                ? "\nLa licencia guardada en este equipo no es válida (es de otro equipo, venció o está dañada)."
                : ""));

        if (txtUsername.getScene() != null && txtUsername.getScene().getWindow() != null) {
            dialog.initOwner(txtUsername.getScene().getWindow());
        }

        TextField txtCodigo = new TextField(licenciaService.codigoEquipo());
        txtCodigo.setEditable(false);

        TextArea txtClave = new TextArea();
        txtClave.setPromptText("Pega aquí la clave de activación");
        txtClave.setWrapText(true);
        txtClave.setPrefRowCount(4);

        Label lblError = new Label();
        lblError.setStyle("-fx-text-fill: #dc2626;");

        VBox box = new VBox(10,
            new Label("Código de tu equipo (envíalo para recibir la clave):"),
            txtCodigo,
            new Label("Clave de activación:"),
            txtClave,
            lblError);
        box.setPadding(new Insets(20));
        box.setPrefWidth(460);

        ButtonType btnActivar = new ButtonType("Activar", ButtonBar.ButtonData.OK_DONE);
        ButtonType btnConsultar = new ButtonType("Solo consultar", ButtonBar.ButtonData.OTHER);
        ButtonType btnSalir = new ButtonType("Salir", ButtonBar.ButtonData.CANCEL_CLOSE);
        dialog.getDialogPane().getButtonTypes().addAll(btnActivar, btnConsultar, btnSalir);
        dialog.getDialogPane().setContent(box);

        Node okBtn = dialog.getDialogPane().lookupButton(btnActivar);
        okBtn.addEventFilter(ActionEvent.ACTION, ev -> {
            if (!licenciaService.activar(txtClave.getText())) {
                ev.consume(); // no cierra el diálogo
                lblError.setText("Clave inválida, vencida o de otro equipo.");
            }
        });

        Optional<ButtonType> res = dialog.showAndWait();
        if (res.isPresent() && res.get() == btnActivar) {
            ModoSoloConsulta.desactivar();
            return true;
        }
        if (res.isPresent() && res.get() == btnConsultar) {
            ModoSoloConsulta.activar();
            return true;
        }
        Platform.exit();
        return false;
    }    
    
    private void verificarSesionGuardada() {
        Optional<Long> usuarioIdOpt = sesionService.validarSesionLocal();
        
        if (usuarioIdOpt.isPresent()) {
            Long usuarioId = usuarioIdOpt.get();
            Optional<Usuario> usuarioOpt = usuarioService.buscarPorId(usuarioId);

            // TASK-010: solo una cuenta que existe y está activa entra con "Recordarme"
            if (usuarioOpt.isPresent() && Boolean.TRUE.equals(usuarioOpt.get().getActivo())) {
                Usuario usuario = usuarioOpt.get();
                log.info("Auto-login para: {}", usuario.getUsername());
                abrirDashboard(usuario.getUsername(), usuario.getRol());
            } else {
                log.info("Sesión recordada descartada: la cuenta ya no existe o está inactiva");
                sesionService.eliminarSesion(usuarioId);
            }
        }
    }
    
    /** «¿Olvidaste tu contraseña?» (DEC-027). */
    @FXML
    public void handleSoporte() {
        ocultarSugerencias();
        DialogoSoporte.mostrar(obtenerStageActual(), usuarioService, txtUsername.getText().trim())
            .ifPresent(u -> abrirDashboard(u.getUsername(), u.getRol()));
    }

    @FXML
    public void handleLogin() {
        String username = txtUsername.getText().trim();
        String password = txtPassword.getText();
        
        if (username.isEmpty() || password.isEmpty()) {
            mostrarAlerta("Error", "Por favor complete todos los campos", Alert.AlertType.WARNING);
            return;
        }
        
        if (usuarioService.autenticar(username, password)) {
            Usuario usuario = usuarioService.buscarPorUsername(username)
                .orElseThrow(() -> new RuntimeException("Usuario no encontrado"));
            
            guardarUsuarioReciente(usuario.getUsername());
            
            if (checkRecordarme.isSelected()) {
                sesionService.crearSesionRecordada(usuario.getId());
            }
            
            abrirDashboard(usuario.getUsername(), usuario.getRol());
        } else {
            mostrarErrorAutenticacion();
            txtPassword.clear();
            txtPassword.requestFocus();
        }
    }
    
    private void abrirDashboard(String username, String rol) {
    	usuarioService.buscarPorUsername(username)
        .ifPresent(u -> sesionActual.iniciar(u.getId(), u.getUsername()));
    	try {
            ocultarSugerencias();

            FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/dashboard.fxml"));
            loader.setControllerFactory(springContext::getBean);

            Parent root = loader.load();

            DashboardController controller = loader.getController();
            controller.setUsuario(username);
            controller.setRol(rol);

            Stage stage = obtenerStageActual();
            dashboardAbierto = true;

            Scene scene = new Scene(root);
            scene.getStylesheets().add(getClass().getResource("/css/styles.css").toExternalForm());

            stage.setScene(scene);
            stage.setTitle(controller.tituloVentana());

            // Los mínimos nunca pueden superar el área útil de la pantalla
            Rectangle2D pantalla = Screen.getPrimary().getVisualBounds();
            stage.setMinWidth(Math.min(1200, pantalla.getWidth()));
            stage.setMinHeight(Math.min(700, pantalla.getHeight()));

            // Al desmaximizar, usar 85% de la pantalla
            stage.maximizedProperty().addListener((obs, wasMaximized, isNowMaximized) -> {
            	if (!isNowMaximized && !ajustandoVentana) {
                    Platform.runLater(() -> {
                        // Al cerrar sesión la ventana se desmaximiza para mostrar el login, que pone
                        // su propio tamaño: este ajuste es solo del panel principal
                        if (stage.getScene() != scene) {
                            return;
                        }
                        Rectangle2D bounds = Screen.getPrimary().getVisualBounds();
                        double width = bounds.getWidth() * 0.85;
                        double height = bounds.getHeight() * 0.85;
                        stage.setWidth(width);
                        stage.setHeight(height);
                        stage.centerOnScreen();
                        log.debug("Ventana restaurada: {}x{}", (int) width, (int) height);
                    });
                }
            });

            stage.setMaximized(true);

            if (!stage.isShowing()) {
                stage.show();
            }

            // Reforzar el maximizado cuando la ventana ya es visible (evita contenido recortado)
            ajustandoVentana = true;
            Platform.runLater(() -> {
                stage.setMaximized(false);
                Platform.runLater(() -> {
                    stage.setMaximized(true);
                    ajustandoVentana = false;
                });
            });

            log.info("Dashboard abierto para: {} | Rol: {}", username, rol);

        } catch (Exception e) {
        	log.error("No se pudo abrir el dashboard para el usuario {}", username, e);
            mostrarAlerta("Error Crítico",
                         "No se pudo abrir el dashboard. Contacte al administrador.",
                         Alert.AlertType.ERROR);
        }
    }
    
    /**
     * Obtiene el Stage actual de forma robusta
     */
    private Stage obtenerStageActual() {
        // Prioridad 1: Desde txtUsername
        if (txtUsername != null && txtUsername.getScene() != null && txtUsername.getScene().getWindow() != null) {
            return (Stage) txtUsername.getScene().getWindow();
        }
        
        // Prioridad 2: Desde txtPassword
        if (txtPassword != null && txtPassword.getScene() != null && txtPassword.getScene().getWindow() != null) {
            return (Stage) txtPassword.getScene().getWindow();
        }
        
        // Prioridad 3: Buscar Stage activo
        Optional<Stage> stageOpt = Stage.getWindows().stream()
            .filter(window -> window instanceof Stage)
            .map(window -> (Stage) window)
            .filter(Stage::isShowing)
            .findFirst();
        
        if (stageOpt.isPresent()) {
            return stageOpt.get();
        }
        
        // Si no hay Stage, crear uno nuevo
        Stage newStage = new Stage();
        return newStage;
    }
    
    /**
     * 🔥 Método público para restaurar ventana al cerrar sesión
     */
    public void restaurarVentana() {
        Platform.runLater(() -> {
            try {
                // Al cerrar sesión, el usuario y la contraseña quedan en blanco.
                // Los usuarios usados antes se ven al hacer clic en el campo de usuario.
                ocultarSugerencias();
                txtUsername.clear();
                txtPassword.clear();
                checkRecordarme.setSelected(false);
                txtUsername.requestFocus();
                
                log.debug("Campos de login limpiados");
            } catch (Exception e) {
            	log.warn("Error al limpiar campos de login", e);
            }
        });
    }
    
    private void mostrarAlerta(String titulo, String mensaje, Alert.AlertType tipo) {
        Alert alert = new Alert(tipo);
        alert.setTitle(titulo);
        alert.setHeaderText(null);
        alert.setContentText(mensaje);
        
        DialogPane dialogPane = alert.getDialogPane();
        dialogPane.getStylesheets().add(
            getClass().getResource("/css/styles.css").toExternalForm()
        );
        
        alert.showAndWait();
    }
    
    /** Aviso de usuario o contraseña incorrectos, con el estilo de la app. */
    private void mostrarErrorAutenticacion() {
        Alert alert = new Alert(Alert.AlertType.ERROR);
        alert.setTitle("Error de Autenticación");
        alert.setHeaderText(null);
        alert.setGraphic(null);

        SVGPath candado = new SVGPath();
        candado.setContent("M18 8h-1V6c0-2.76-2.24-5-5-5S7 3.24 7 6v2H6c-1.1 0-2 .9-2 2v10c0 1.1.9 2 2 2h12c1.1 0 2-.9 2-2V10c0-1.1-.9-2-2-2zm-6 9c-1.1 0-2-.9-2-2s.9-2 2-2 2 .9 2 2-.9 2-2 2zm3.1-9H8.9V6c0-1.71 1.39-3.1 3.1-3.1 1.71 0 3.1 1.39 3.1 3.1v2z");
        candado.getStyleClass().add("auth-error-icono");
        StackPane circulo = new StackPane(candado);
        circulo.getStyleClass().add("auth-error-circulo");
        circulo.setMinSize(56, 56);
        circulo.setMaxSize(56, 56);

        Label titulo = new Label("No se pudo iniciar sesión");
        titulo.getStyleClass().add("auth-error-titulo");
        Label mensaje = new Label("El usuario o la contraseña no son correctos. Revisa los datos e inténtalo de nuevo.");
        mensaje.getStyleClass().add("auth-error-mensaje");
        mensaje.setWrapText(true);
        mensaje.setMaxWidth(300);

        VBox textos = new VBox(4, titulo, mensaje);
        textos.setAlignment(Pos.CENTER_LEFT);
        HBox contenido = new HBox(16, circulo, textos);
        contenido.setAlignment(Pos.CENTER_LEFT);
        contenido.setPadding(new Insets(8, 12, 4, 8));

        DialogPane panel = alert.getDialogPane();
        panel.getStylesheets().add(getClass().getResource("/css/styles.css").toExternalForm());
        panel.getStyleClass().add("auth-dialog");
        panel.setContent(contenido);
        panel.setPrefWidth(440);

        // Tarjeta sin la barra de Windows: esquinas redondeadas y franja con el degradado de marca
        alert.initStyle(StageStyle.TRANSPARENT);
        panel.getScene().setFill(Color.TRANSPARENT);
        panel.addEventHandler(KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() == KeyCode.ESCAPE) {
                alert.close();
            }
        });

        if (txtUsername.getScene() != null && txtUsername.getScene().getWindow() != null) {
            alert.initOwner(txtUsername.getScene().getWindow());
        }
        alert.showAndWait();
    }
}