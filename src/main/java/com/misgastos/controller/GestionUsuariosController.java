package com.misgastos.controller;

import com.misgastos.util.Toast;
import com.misgastos.diagnostico.CodigoError;
import com.misgastos.model.Usuario;
import com.misgastos.model.Rol;
import com.misgastos.model.Ventana;
import com.misgastos.service.UsuarioService;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.scene.control.cell.PropertyValueFactory;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import lombok.extern.slf4j.Slf4j;

import java.time.LocalDateTime;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import com.misgastos.util.Formatos;
import com.misgastos.util.Avisos;
import com.misgastos.util.Iconos;
import com.misgastos.util.Visibilidad;

@Slf4j
@Component
public class GestionUsuariosController {

	private static final String[] GRUPOS = { "GASTOS", "PERSONAS", "MAQUINAS", "BI", "SISTEMA" };
	private static final int FILAS_VISIBLES = 6;
	private static final double ALTO_ENCABEZADO = 29;

	@FXML
	private TextField txtUsername;
	@FXML
	private PasswordField txtPassword;
	@FXML
	private TextField txtPasswordVisible;
	@FXML
	private ToggleButton btnVerPassword;
	@FXML
	private Label lblIcono;
	@FXML
	private Label lblModo;
	@FXML
	private Label lblPassword;
	@FXML
	private Button btnCrear;
	@FXML
	private Button btnGuardar;
	@FXML
	private Button btnPassword;
	@FXML
	private Button btnEliminar;
	@FXML
	private ComboBox<String> cmbRol;
	@FXML
	private ComboBox<String> cmbAvatar;
	@FXML
	private CheckBox chkActivo;

	@FXML
	private TableView<Usuario> tblUsuarios;
	@FXML
	private TableColumn<Usuario, Long> colId;
	@FXML
	private TableColumn<Usuario, String> colUsername;
	@FXML
	private TableColumn<Usuario, String> colRol;
	@FXML
	private TableColumn<Usuario, Boolean> colActivo;
	@FXML
	private TableColumn<Usuario, LocalDateTime> colFechaCreacion;

	@FXML
	private Label lblTotalUsuarios;

	// Panel de permisos por ventana
	@FXML
	private VBox panelPermisos;
	@FXML
	private VBox boxSinSeleccion;
	@FXML
	private HBox boxPlantilla;
	@FXML
	private VBox boxGuardarPermisos;
	@FXML
	private Label lblPermisosDe;
	@FXML
	private Label lblPermisosEstado;
	@FXML
	private ComboBox<String> cmbPlantilla;
	@FXML
	private FlowPane boxPermisos;

	private final Map<Ventana, CheckBox> casillas = new EnumMap<>(Ventana.class);

	@Autowired
	private UsuarioService usuarioService;

	private final Map<String, Image> avatares = new HashMap<>();
	private Usuario usuarioSeleccionado;
	/** Mientras se relee la lista, lo que ya está escrito en el formulario no se toca. */
	private boolean releyendo;
	private String usuarioActual;
	private Runnable alActualizarUsuarioActual;

	@FXML
	public void initialize() {
		configurarComboRol();
		configurarComboAvatar();
		configurarVerPassword();
		configurarTabla();
		construirPanelPermisos();
		cargarUsuarios();
		configurarSeleccionTabla();
		limpiarPanelPermisos();
		mostrarModo();

		log.debug("Módulo de gestión de usuarios cargado");
	}

	public void setUsuarioActual(String username) {
		this.usuarioActual = username;
	}

	// El dashboard registra aquí qué hacer cuando se actualiza el usuario que tiene
	// la sesión abierta
	public void setAlActualizarUsuarioActual(Runnable accion) {
		this.alActualizarUsuarioActual = accion;
	}

	private void configurarComboRol() {
		cmbRol.setItems(FXCollections.observableArrayList(Rol.ADMINISTRADOR.name(), Rol.USUARIO.name()));
		mostrarComo(cmbRol, GestionUsuariosController::nombreDeRol);
	}

	private void configurarComboAvatar() {
		cmbAvatar.setItems(FXCollections.observableArrayList("HOMBRE", "MUJER"));
		mostrarComo(cmbAvatar, avatar -> "HOMBRE".equals(avatar) ? "Hombre" : "MUJER".equals(avatar) ? "Mujer" : avatar);
	}

	/** Cambia solo el texto que se lee; el valor que se guarda es el mismo. */
	private static void mostrarComo(ComboBox<String> combo, Function<String, String> nombre) {
		combo.setConverter(new StringConverter<>() {
			@Override
			public String toString(String valor) {
				return valor == null ? "" : nombre.apply(valor);
			}

			@Override
			public String fromString(String texto) {
				return texto;
			}
		});
		// JavaFX deja vacío el texto al borrar el valor o si no está entre las opciones (el rol
		// Administrador general): aquí siempre se lee el valor, o «Seleccione…» si no hay
		ListCell<String> texto = new ListCell<>();
		Runnable escribir = () -> {
			String actual = combo.getValue() == null ? combo.getPromptText() : nombre.apply(combo.getValue());
			if (!Objects.equals(actual, texto.getText())) {
				texto.setText(actual);
			}
		};
		texto.textProperty().addListener((obs, antes, ahora) -> escribir.run());
		combo.valueProperty().addListener((obs, antes, ahora) -> escribir.run());
		combo.setButtonCell(texto);
		escribir.run();
	}

	/** El ojo muestra lo escrito en el mismo campo; las acciones siguen leyendo txtPassword. */
	private void configurarVerPassword() {
		txtPasswordVisible.textProperty().bindBidirectional(txtPassword.textProperty());
		txtPasswordVisible.promptTextProperty().bind(txtPassword.promptTextProperty());
		txtPasswordVisible.visibleProperty().bind(btnVerPassword.selectedProperty());
		txtPassword.visibleProperty().bind(btnVerPassword.selectedProperty().not());
		// Al quedar vacío (guardado, limpiado o cambio de persona) lo siguiente que se escriba va oculto
		txtPassword.textProperty().addListener((obs, antes, ahora) -> {
			if (ahora == null || ahora.isEmpty()) {
				btnVerPassword.setSelected(false);
			}
		});
	}

	private void configurarTabla() {
		colId.setCellValueFactory(new PropertyValueFactory<>("id"));
		colUsername.setCellValueFactory(new PropertyValueFactory<>("username"));
		colUsername.setCellFactory(col -> new TableCell<Usuario, String>() {
			@Override
			protected void updateItem(String item, boolean empty) {
				super.updateItem(item, empty);
				getStyleClass().remove("usr-nombre");
				Usuario usuario = empty || getTableRow() == null ? null : getTableRow().getItem();
				setText(empty ? null : item);
				setGraphic(usuario == null ? null : avatar(usuario, 26));
				if (!empty) {
					getStyleClass().add("usr-nombre");
				}
			}
		});
		colRol.setCellValueFactory(new PropertyValueFactory<>("rol"));
		colRol.setCellFactory(col -> new TableCell<Usuario, String>() {
			@Override
			protected void updateItem(String item, boolean empty) {
				super.updateItem(item, empty);
				if (empty || item == null) {
					setGraphic(null);
					return;
				}
				Label etiqueta = new Label(nombreDeRol(item));
				etiqueta.getStyleClass().add("usr-rol");
				if (Rol.ADMIN_GENERAL.name().equals(item)) {
					etiqueta.getStyleClass().add("usr-rol-general");
				}
				setGraphic(etiqueta);
			}
		});

		colActivo.setCellValueFactory(new PropertyValueFactory<>("activo"));
		colActivo.setCellFactory(col -> new TableCell<Usuario, Boolean>() {
			@Override
			protected void updateItem(Boolean item, boolean empty) {
				super.updateItem(item, empty);
				if (empty || item == null) {
					setGraphic(null);
					return;
				}
				Region punto = new Region();
				punto.getStyleClass().add("usr-punto");
				Label etiqueta = new Label(item ? "Activo" : "Inactivo", punto);
				etiqueta.getStyleClass().add("usr-estado");
				if (item) {
					etiqueta.getStyleClass().add("usr-estado-activo");
				}
				setGraphic(etiqueta);
			}
		});

		colFechaCreacion.setCellValueFactory(new PropertyValueFactory<>("fechaCreacion"));
		colFechaCreacion.setCellFactory(col -> new TableCell<Usuario, LocalDateTime>() {
			@Override
			protected void updateItem(LocalDateTime item, boolean empty) {
				super.updateItem(item, empty);
				if (empty || item == null) {
					setText(null);
				} else {
					setText(item.format(Formatos.FECHA_HORA));
				}
			}
		});
	}

	/** «ADMIN_GENERAL» → «Administrador general»; un rol desconocido se muestra tal cual. */
	private static String nombreDeRol(String rol) {
		try {
			return Rol.valueOf(rol).getDisplayName();
		} catch (IllegalArgumentException desconocido) {
			return rol;
		}
	}

	private void configurarSeleccionTabla() {
		tblUsuarios.getSelectionModel().selectedItemProperty().addListener((obs, oldVal, newVal) -> {
			if (newVal != null) {
				usuarioSeleccionado = newVal;
				if (releyendo) {
					return;
				}
				mostrarModo();
				cargarDatosEnFormulario(newVal);
				mostrarPermisos(newVal);
			}
		});
	}

	/** El texto «Usuario activo» también marca y desmarca la casilla. */
	@FXML
	public void handleTextoActivo() {
		if (!chkActivo.isDisabled()) {
			chkActivo.setSelected(!chkActivo.isSelected());
		}
	}

	/** Deja encendido solo lo que se puede hacer: crear, o editar a la persona elegida. */
	private void mostrarModo() {
		boolean editando = usuarioSeleccionado != null;
		boolean general = editando && Rol.ADMIN_GENERAL.name().equals(usuarioSeleccionado.getRol());
		lblModo.setText(editando ? "Editando a " + usuarioSeleccionado.getUsername() : "Crea una persona nueva");
		if (editando) {
			lblIcono.setGraphic(avatar(usuarioSeleccionado, 30));
		} else {
			Region icono = Iconos.de("usuario");
			icono.getStyleClass().add("icono-md");
			lblIcono.setGraphic(icono);
		}
		lblPassword.setText(editando ? "Nueva contraseña" : "Contraseña");
		txtPassword.setPromptText(editando ? "Escribe la nueva contraseña" : "Contraseña");
		btnVerPassword.setSelected(false);

		btnCrear.setDisable(editando);
		btnGuardar.setDisable(!editando);
		btnPassword.setDisable(!editando);
		// El servicio ya impide estos cambios sobre el Administrador general
		btnEliminar.setDisable(!editando || general);
		cmbRol.setDisable(general);
		chkActivo.setDisable(general);
		btnCrear.getStyleClass().remove("usr-boton-principal");
		btnGuardar.getStyleClass().remove("usr-boton-principal");
		(editando ? btnGuardar : btnCrear).getStyleClass().add("usr-boton-principal");
	}

	/** La imagen elegida o, si no tiene, la inicial del nombre. */
	private Region avatar(Usuario usuario, double tamano) {
		Label dibujo = new Label();
		dibujo.setMinSize(tamano, tamano);
		dibujo.setPrefSize(tamano, tamano);
		String archivo = "HOMBRE".equals(usuario.getAvatar()) ? "avatar-hombre"
				: "MUJER".equals(usuario.getAvatar()) ? "avatar-mujer" : null;
		if (archivo == null) {
			String nombre = usuario.getUsername();
			dibujo.setText(nombre == null || nombre.isBlank() ? "?" : nombre.substring(0, 1).toUpperCase());
			dibujo.getStyleClass().add("usr-inicial");
		} else {
			ImageView vista = new ImageView(avatares.computeIfAbsent(archivo,
					a -> new Image(getClass().getResource("/images/" + a + ".png").toExternalForm(), 90, 90, true, true)));
			vista.setFitWidth(tamano);
			vista.setFitHeight(tamano);
			dibujo.setGraphic(vista);
		}
		return dibujo;
	}

	private void cargarDatosEnFormulario(Usuario usuario) {
		txtUsername.setText(usuario.getUsername());
		txtPassword.clear();
		cmbRol.setValue(usuario.getRol());
		cmbAvatar.setValue(usuario.getAvatar());
		chkActivo.setSelected(usuario.getActivo());
	}

	private void cargarUsuarios() {
		var usuarios = usuarioService.listarTodos();
		tblUsuarios.setItems(FXCollections.observableArrayList(usuarios));
		lblTotalUsuarios.setText(String.valueOf(usuarios.size()));
		double alto = ALTO_ENCABEZADO + tblUsuarios.getFixedCellSize() * Math.max(2, Math.min(usuarios.size(), FILAS_VISIBLES));
		tblUsuarios.setMinHeight(alto);
		tblUsuarios.setPrefHeight(alto);
		tblUsuarios.setMaxHeight(alto);
	}

	// ==================== PERMISOS POR VENTANA ====================

	/** Crea las casillas por grupo, tomando las ventanas del enum Ventana. */
	private void construirPanelPermisos() {
		cmbPlantilla.setItems(FXCollections.observableArrayList(Rol.USUARIO.name(), Rol.ADMINISTRADOR.name()));
		cmbPlantilla.setValue(Rol.USUARIO.name());
		mostrarComo(cmbPlantilla, GestionUsuariosController::nombreDeRol);

		boxPermisos.getChildren().clear();
		casillas.clear();
		for (String grupo : GRUPOS) {
			VBox columna = new VBox(5);
			// Nunca más angosta que su texto: así los nombres no se cortan con «…»
			columna.setMinWidth(Region.USE_PREF_SIZE);
			Label titulo = new Label(nombreDeGrupo(grupo));
			titulo.getStyleClass().add("usr-grupo-permisos");
			columna.getChildren().add(titulo);
			for (Ventana v : Ventana.values()) {
				if (grupo.equals(v.getGrupo()) && !v.esDeTodos()) {
					CheckBox casilla = new CheckBox(v.getEtiqueta());
					casilla.getStyleClass().add("usr-permiso");
					casilla.setMinWidth(Region.USE_PREF_SIZE);
					casillas.put(v, casilla);
					columna.getChildren().add(casilla);
				}
			}
			boxPermisos.getChildren().add(columna);
		}
	}

	private static String nombreDeGrupo(String grupo) {
		return switch (grupo) {
			case "MAQUINAS" -> "Máquinas";
			case "BI" -> "Negocios (BI)";
			default -> grupo.charAt(0) + grupo.substring(1).toLowerCase();
		};
	}

	private void mostrarPermisos(Usuario usuario) {
		boolean general = Rol.ADMIN_GENERAL.name().equals(usuario.getRol());
		panelPermisos.setDisable(false);
		Visibilidad.mostrar(panelPermisos, true);
		Visibilidad.mostrar(boxSinSeleccion, false);
		Visibilidad.mostrar(boxPlantilla, !general);
		Visibilidad.mostrar(boxGuardarPermisos, !general);
		lblPermisosDe.setText("Permisos de " + usuario.getUsername());
		marcarCasillas(Ventana.efectivas(usuario.getRol(), usuario.getPermisos()), usuario.getRol());
		lblPermisosEstado
				.setText(general ? "Tiene acceso a todo el programa" : usuario.getPermisos() == null ? "Usa los permisos de su rol" : "Permisos personalizados");
	}

	private void marcarCasillas(Set<Ventana> ventanas, String rol) {
		boolean general = Rol.ADMIN_GENERAL.name().equals(rol);
		for (Map.Entry<Ventana, CheckBox> e : casillas.entrySet()) {
			CheckBox casilla = e.getValue();
			if (general) {
				casilla.setSelected(true);
				casilla.setDisable(true);
			} else if (!e.getKey().sePuedeDarA(rol)) {
				casilla.setSelected(false);
				casilla.setDisable(true);
			} else {
				casilla.setSelected(ventanas.contains(e.getKey()));
				casilla.setDisable(false);
			}
		}
	}

	private Set<Ventana> leerCasillas() {
		Set<Ventana> marcadas = EnumSet.noneOf(Ventana.class);
		for (Map.Entry<Ventana, CheckBox> e : casillas.entrySet()) {
			if (e.getValue().isSelected()) {
				marcadas.add(e.getKey());
			}
		}
		return marcadas;
	}

	private void limpiarPanelPermisos() {
		panelPermisos.setDisable(true);
		Visibilidad.mostrar(panelPermisos, false);
		Visibilidad.mostrar(boxSinSeleccion, true);
		lblPermisosDe.setText("");
		lblPermisosEstado.setText("");
		for (CheckBox casilla : casillas.values()) {
			casilla.setSelected(false);
		}
	}

	private void reseleccionar(Long id) {
		for (Usuario u : tblUsuarios.getItems()) {
			if (u.getId().equals(id)) {
				tblUsuarios.getSelectionModel().select(u);
				tblUsuarios.scrollTo(u);
				return;
			}
		}
	}

	@FXML
	public void handleAplicarPlantilla() {
		if (usuarioSeleccionado == null || cmbPlantilla.getValue() == null) {
			return;
		}
		marcarCasillas(Ventana.porDefecto(cmbPlantilla.getValue()), usuarioSeleccionado.getRol());
		lblPermisosEstado.setText("Plantilla " + nombreDeRol(cmbPlantilla.getValue()) + " aplicada: falta guardar");
	}

	@FXML
	public void handleGuardarPermisos() {
		if (usuarioSeleccionado == null) {
			mostrarAlerta("Advertencia", "Seleccione un usuario de la tabla", Alert.AlertType.WARNING);
			return;
		}

		Set<Ventana> marcadas = leerCasillas();
		if (marcadas.isEmpty()) {
			Alert confirmacion = new Alert(Alert.AlertType.CONFIRMATION);
			confirmacion.setTitle("Sin ventanas");
			confirmacion.setHeaderText("Este usuario no podrá abrir ninguna ventana");
			confirmacion.setContentText("¿Desea guardar de todos modos?");
			if (confirmacion.showAndWait().orElse(ButtonType.CANCEL) != ButtonType.OK) {
				return;
			}
		}

		guardarPermisos(marcadas);
	}

	@FXML
	public void handleRestaurarPermisos() {
		if (usuarioSeleccionado == null) {
			mostrarAlerta("Advertencia", "Seleccione un usuario de la tabla", Alert.AlertType.WARNING);
			return;
		}
		guardarPermisos(null);
	}

	/** ventanas = null: el usuario vuelve a los permisos de su rol. */
	private void guardarPermisos(Set<Ventana> ventanas) {
		try {
			Long id = usuarioSeleccionado.getId();
			usuarioService.guardarPermisos(id, ventanas, usuarioActual != null ? usuarioActual : "admin");

			log.info("Permisos de un usuario guardados");
			log.debug("Permisos guardados: usuario id {}, ventanas {}", id, ventanas);
			Toast.exito("Permisos guardados", "Se aplican la próxima vez que ese usuario inicie sesión.");

			cargarUsuarios();
			reseleccionar(id);

		} catch (Exception e) {
			log.error("No se pudieron guardar los permisos", e);
			mostrarAlerta("Error", "No se pudieron guardar los permisos: " + CodigoError.texto(e), Alert.AlertType.ERROR);
		}
	}

	// ==================== USUARIOS ====================

	@FXML
	public void handleCrear() {
		if (!validarCampos())
			return;

		try {
			usuarioService.crearUsuario(txtUsername.getText().trim(), txtPassword.getText(), cmbRol.getValue(),
					usuarioActual != null ? usuarioActual : "admin", cmbAvatar.getValue());

			log.info("Usuario creado");
			log.debug("Usuario creado: nombre '{}', rol {}", txtUsername.getText().trim(), cmbRol.getValue());
			Toast.exito("Usuario creado", null);
			handleLimpiar();
			cargarUsuarios();

		} catch (Exception e) {
			log.error("No se pudo crear el usuario", e);
			mostrarAlerta("Error", "No se pudo crear el usuario: " + CodigoError.texto(e), Alert.AlertType.ERROR);
		}
	}

	@FXML
	public void handleActualizar() {
		if (usuarioSeleccionado == null) {
			mostrarAlerta("Advertencia", "Seleccione un usuario de la tabla", Alert.AlertType.WARNING);
			return;
		}

		if (txtUsername.getText().trim().isEmpty() || cmbRol.getValue() == null) {
			mostrarAlerta("Validación", "Complete los campos obligatorios", Alert.AlertType.WARNING);
			return;
		}

		try {
			// ¿Se está editando al usuario que tiene la sesión abierta?
			boolean esUsuarioActual = usuarioActual != null && usuarioActual.equals(usuarioSeleccionado.getUsername());

			usuarioService.actualizarUsuario(usuarioSeleccionado.getId(), txtUsername.getText().trim(),
					cmbRol.getValue(), chkActivo.isSelected(), usuarioActual != null ? usuarioActual : "admin",
					cmbAvatar.getValue());

			if (esUsuarioActual && alActualizarUsuarioActual != null) {
				alActualizarUsuarioActual.run();
			}

			log.info("Usuario actualizado");
			log.debug("Usuario actualizado: id {}, rol {}, activo {}, es el usuario de la sesión: {}",
					usuarioSeleccionado.getId(), cmbRol.getValue(), chkActivo.isSelected(), esUsuarioActual);
			Toast.exito("Usuario actualizado", null);
			handleLimpiar();
			cargarUsuarios();

		} catch (Exception e) {
			log.error("No se pudo actualizar el usuario", e);
			mostrarAlerta("Error", "No se pudo actualizar el usuario: " + CodigoError.texto(e), Alert.AlertType.ERROR);
		}
	}

	@FXML
	public void handleCambiarPassword() {
		if (usuarioSeleccionado == null) {
			mostrarAlerta("Advertencia", "Seleccione un usuario de la tabla", Alert.AlertType.WARNING);
			return;
		}

		if (txtPassword.getText().isEmpty()) {
			mostrarAlerta("Validación", "Ingrese la nueva contraseña", Alert.AlertType.WARNING);
			return;
		}

		try {
			usuarioService.cambiarPassword(usuarioSeleccionado.getId(), txtPassword.getText(),
					usuarioActual != null ? usuarioActual : "admin");

			log.info("Contraseña de un usuario cambiada");
			log.debug("Contraseña cambiada: usuario id {}", usuarioSeleccionado.getId());
			Toast.exito("Contraseña cambiada", null);
			txtPassword.clear();

		} catch (Exception e) {
			log.error("No se pudo cambiar la contraseña de un usuario", e);
			mostrarAlerta("Error", "No se pudo cambiar la contraseña: " + CodigoError.texto(e), Alert.AlertType.ERROR);
		}
	}

	@FXML
	public void handleEliminar() {
		if (usuarioSeleccionado == null) {
			mostrarAlerta("Advertencia", "Seleccione un usuario de la tabla", Alert.AlertType.WARNING);
			return;
		}

		Alert confirmacion = new Alert(Alert.AlertType.CONFIRMATION);
		confirmacion.setTitle("Confirmar Eliminación");
		confirmacion.setHeaderText("¿Está seguro de eliminar este usuario?");
		confirmacion.setContentText("Usuario: " + usuarioSeleccionado.getUsername());

		if (confirmacion.showAndWait().get() == ButtonType.OK) {
			try {
				usuarioService.eliminarUsuario(usuarioSeleccionado.getId(),
						usuarioActual != null ? usuarioActual : "admin");

				log.info("Usuario eliminado");
				log.debug("Usuario eliminado: id {}, nombre '{}'", usuarioSeleccionado.getId(),
						usuarioSeleccionado.getUsername());
				Toast.exito("Usuario eliminado", null);
				handleLimpiar();
				cargarUsuarios();

			} catch (Exception e) {
				log.error("No se pudo eliminar el usuario", e);
				mostrarAlerta("Error", "No se pudo eliminar el usuario: " + CodigoError.texto(e), Alert.AlertType.ERROR);
			}
		}
	}

	@FXML
	public void handleLimpiar() {
		txtUsername.clear();
		txtPassword.clear();
		cmbRol.setValue(null);
		cmbAvatar.setValue(null);
		chkActivo.setSelected(true);
		usuarioSeleccionado = null;
		tblUsuarios.getSelectionModel().clearSelection();
		limpiarPanelPermisos();
		mostrarModo();
	}

	@FXML
	public void handleRefrescar() {
		Long elegido = usuarioSeleccionado == null ? null : usuarioSeleccionado.getId();
		releyendo = true;
		try {
			cargarUsuarios();
			if (elegido != null) {
				reseleccionar(elegido);
			}
		} finally {
			releyendo = false;
		}
		if (elegido != null && tblUsuarios.getSelectionModel().getSelectedItem() == null) {
			handleLimpiar();
		}
	}

	private boolean validarCampos() {
		if (txtUsername.getText().trim().isEmpty()) {
			mostrarAlerta("Validación", "Ingrese un nombre de usuario", Alert.AlertType.WARNING);
			return false;
		}

		if (txtPassword.getText().isEmpty()) {
			mostrarAlerta("Validación", "Ingrese una contraseña", Alert.AlertType.WARNING);
			return false;
		}

		if (cmbRol.getValue() == null) {
			mostrarAlerta("Validación", "Seleccione un rol", Alert.AlertType.WARNING);
			return false;
		}

		return true;
	}

	private void mostrarAlerta(String titulo, String mensaje, Alert.AlertType tipo) {
		Avisos.mostrar(tipo, titulo, mensaje);
	}
}