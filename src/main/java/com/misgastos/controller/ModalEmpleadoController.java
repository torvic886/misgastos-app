package com.misgastos.controller;

import com.misgastos.diagnostico.CodigoError;
import com.misgastos.util.Avatares;
import com.misgastos.util.CampoPesos;
import javafx.scene.layout.VBox;
import javafx.scene.control.ComboBox;
import com.misgastos.service.ParametroNominaService;
import com.misgastos.model.ClaveParametro;
import com.misgastos.model.TipoSalario;
import com.misgastos.model.DiaSemanaEs;
import com.misgastos.model.Empleado;
import com.misgastos.service.EmpleadoService;
import com.misgastos.service.PreferenciaService;
import com.misgastos.util.SelectorFecha;
import javafx.fxml.FXML;
import javafx.scene.control.CheckBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.ContentDisplay;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.stage.Stage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.text.NumberFormat;
import java.util.Locale;

/** Modal para crear o editar un empleado. El retiro se pone o se quita aquí. */
@Slf4j
@Component
public class ModalEmpleadoController {

	@FXML
	private Label lblTitulo;
	@FXML
	private TextField txtNombre;
	@FXML
	private CheckBox chkEncargada;
	@FXML
	private DatePicker dpIngreso;
	@FXML
	private DatePicker dpRetiro;
	@FXML
	private Label lblError;
	@FXML
	private HBox boxCaritas;
	@FXML
	private FlowPane panelDias;
	@FXML
	private TextField txtNombreCompleto;
	@FXML
	private TextField txtCedula;
	@FXML
	private TextField txtCargo;
	@FXML
	private TextField txtSalario;
	@FXML
	private TextField txtCuenta;
	@FXML
	private TextField txtOrdenNomina;
	@FXML
	private ComboBox<TipoSalario> cmbTipoSalario;
	@FXML
	private VBox boxSalario;
	@FXML
	private VBox boxAdicional;
	@FXML
	private TextField txtAdicional;
	@FXML
	private Label lblSalarioAyuda;

	@Autowired
	private EmpleadoService empleadoService;

	@Autowired
	private PreferenciaService preferenciaService;

	@Autowired
	private ParametroNominaService parametroNominaService;

	private Empleado empleado;
	private Runnable onGuardarCallback;

	// Mismo orden que el enum DiaSemanaEs: LUNES a DOMINGO
	private static final String[] NOMBRES_DIA = { "Lunes", "Martes", "Miércoles", "Jueves", "Viernes", "Sábado",
			"Domingo" };
	private final List<CheckBox> checksDias = new ArrayList<>();
	private final ToggleGroup caritas = new ToggleGroup();
	private ToggleButton btnIniciales;

	@FXML
	public void initialize() {
		log.debug("Inicializando modal de empleado");
		configurarFechas();
		crearCaritas();
		crearChecksDias();
		configurarSalario();
		actualizarTipoSalario();

	}

	private void configurarFechas() {
		SelectorFecha.configurar(dpIngreso);
		SelectorFecha.configurar(dpRetiro);
		dpIngreso.setValue(LocalDate.now());
	}

	/** Mujer, Hombre o Iniciales (DEC-104). Siempre queda una elegida; al empezar, Iniciales. */
	private void crearCaritas() {
		btnIniciales = carita("Iniciales", null);
		boxCaritas.getChildren().setAll(carita("Mujer", Avatares.MUJER), carita("Hombre", Avatares.HOMBRE),
				btnIniciales);
		caritas.selectToggle(btnIniciales);
		caritas.selectedToggleProperty().addListener((o, antes, elegida) -> {
			if (elegida == null) {
				caritas.selectToggle(antes);
			}
		});
		txtNombre.textProperty().addListener((o, a, b) -> dibujarIniciales());
	}

	private ToggleButton carita(String texto, String avatar) {
		ToggleButton b = new ToggleButton(texto, Avatares.dibujo(avatar, "?", 44, "emp-iniciales"));
		b.setUserData(avatar);
		b.setToggleGroup(caritas);
		b.setContentDisplay(ContentDisplay.TOP);
		b.getStyleClass().add("emp-carita");
		return b;
	}

	private void dibujarIniciales() {
		btnIniciales.setGraphic(Avatares.dibujo(null, Avatares.iniciales(txtNombre.getText()), 44, "emp-iniciales"));
	}

	private void elegirCarita(String avatar) {
		caritas.getToggles().stream().filter(t -> Objects.equals(t.getUserData(), avatar)).findFirst()
				.ifPresent(caritas::selectToggle);
	}

	private String caritaElegida() {
		return caritas.getSelectedToggle() == null ? null : (String) caritas.getSelectedToggle().getUserData();
	}

	private void crearChecksDias() {
		checksDias.clear();
		for (int i = 0; i < NOMBRES_DIA.length; i++) {
			CheckBox c = new CheckBox(NOMBRES_DIA[i]);
			c.setUserData(DiaSemanaEs.values()[i].name());
			checksDias.add(c);
			panelDias.getChildren().add(c);
		}
	}

	private void configurarSalario() {
		CampoPesos.aplicar(txtSalario);
		CampoPesos.aplicar(txtAdicional);
		cmbTipoSalario.getItems().setAll(TipoSalario.values());
		cmbTipoSalario.setValue(TipoSalario.FIJO);
		cmbTipoSalario.valueProperty().addListener((o, a, b) -> actualizarTipoSalario());
		txtAdicional.textProperty().addListener((o, a, b) -> actualizarTipoSalario());
	}

	public void setEmpleado(Empleado empleado) {
		this.empleado = empleado;
		if (empleado != null) {
			lblTitulo.setText("Editar empleado");
			txtNombre.setText(empleado.getNombre());
			elegirCarita(empleado.getAvatar());
			chkEncargada.setSelected(empleado.isEsEncargada());
			dpIngreso.setValue(empleado.getFechaIngreso());
			dpRetiro.setValue(empleado.getFechaRetiro());
			marcarDias(preferenciaService.diasDeDescanso(empleado.getId()));
			txtNombreCompleto.setText(empleado.getNombreCompleto()); // <- nuevas
			txtCedula.setText(empleado.getCedula());
			txtCargo.setText(empleado.getCargo());
			txtSalario.setText(empleado.getSalarioMensual() == null ? ""
					: CampoPesos.formatear(String.valueOf(empleado.getSalarioMensual())));
			txtCuenta.setText(empleado.getCuentaBancaria());
			txtOrdenNomina.setText(empleado.getOrdenNomina() == null ? "" : String.valueOf(empleado.getOrdenNomina()));
			txtAdicional.setText(empleado.getAdicionalSalario() > 0
					? CampoPesos.formatear(String.valueOf(empleado.getAdicionalSalario())) : "");
			cmbTipoSalario.setValue(empleado.getTipoSalario());
			actualizarTipoSalario();
		} else {
			lblTitulo.setText("Nuevo empleado");
		}
	}

	public void setOnGuardarCallback(Runnable callback) {
		this.onGuardarCallback = callback;
	}

	@FXML
	private void handleGuardar() {
		ocultarError();
		boolean recienCreado = false;
		try {
			String nombre = txtNombre.getText();
			LocalDate ingreso = dpIngreso.getValue();
			LocalDate retiro = dpRetiro.getValue();

			Empleado guardado;
			if (empleado == null) {
				if (retiro != null) {
					throw new RuntimeException("Un empleado nuevo no puede tener fecha de retiro");
				}
				guardado = empleadoService.crear(nombre, ingreso, chkEncargada.isSelected());
				empleado = guardado;
				recienCreado = true;
			} else {
				guardado = empleadoService.actualizar(empleado.getId(), nombre, ingreso, chkEncargada.isSelected(),
						retiro);
			}
			// Si algo falla después, volver a pulsar Guardar edita al empleado y no intenta
			// crearlo otra vez
            guardado = empleadoService.actualizarDatosNomina(guardado.getId(), txtNombreCompleto.getText(),
            txtCedula.getText(), txtCargo.getText(), leerSalario(), txtCuenta.getText(),
            cmbTipoSalario.getValue(), leerAdicional());
			guardado = empleadoService.actualizarOrdenNomina(guardado.getId(), leerOrdenNomina());
			guardado = empleadoService.actualizarAvatar(guardado.getId(), caritaElegida());
			empleado = guardado;
			preferenciaService.guardarDias(guardado.getId(), diasMarcados());

			log.info("Empleado guardado correctamente");
			if (onGuardarCallback != null) {
				onGuardarCallback.run();
			}
			cerrar();
		} catch (Exception e) {
			if (recienCreado) {
				avisarCreadoIncompleto(CodigoError.texto(e));
			} else {
				mostrarError(CodigoError.texto(e));
			}
			log.error("No se pudo guardar el empleado", e);
		}
	}

	/** El empleado ya existe pero falló otro dato: la ventana pasa a editarlo y la lista lo muestra. */
	private void avisarCreadoIncompleto(String motivo) {
		lblTitulo.setText("Editar empleado");
		mostrarError("El empleado ya quedó creado, pero falta guardar otros datos: " + motivo
				+ ". Corrígelo y pulsa Guardar otra vez.");
		if (onGuardarCallback != null) {
			onGuardarCallback.run();
		}
	}

	@FXML
	private void handleCancelar() {
		cerrar();
	}

	private void mostrarError(String mensaje) {
		lblError.setText("⚠ " + mensaje);
		lblError.setVisible(true);
		lblError.setManaged(true);
	}

	private void ocultarError() {
		lblError.setVisible(false);
		lblError.setManaged(false);
	}

	/**
	 * Marca las casillas de los días indicados (nombres del enum) y desmarca las
	 * demás.
	 */
	private void marcarDias(Set<String> dias) {
		for (CheckBox c : checksDias) {
			c.setSelected(dias.contains((String) c.getUserData()));
		}
	}

	/** Nombres del enum de los días marcados. */
	private List<String> diasMarcados() {
		List<String> dias = new ArrayList<>();
		for (CheckBox c : checksDias) {
			if (c.isSelected()) {
				dias.add((String) c.getUserData());
			}
		}
		return dias;
	}
	
    /** Solo digitos: acepta "1.750.905" o "$ 1750905". Vacio = no cambiar el salario. */
    /** Muestra el campo que corresponde al tipo y cuánto queda con el mínimo vigente hoy. */
	private void actualizarTipoSalario() {
		TipoSalario tipo = cmbTipoSalario.getValue() == null ? TipoSalario.FIJO : cmbTipoSalario.getValue();
		boolean fijo = tipo == TipoSalario.FIJO;
		boolean conAdicional = tipo == TipoSalario.MINIMO_MAS_ADICIONAL;
		boxSalario.setVisible(fijo);
		boxSalario.setManaged(fijo);
		boxAdicional.setVisible(conAdicional);
		boxAdicional.setManaged(conAdicional);
		if (fijo) {
			lblSalarioAyuda.setText("No cambia con el salario mínimo: si sube, hay que escribir el nuevo valor.");
			return;
		}
		int minimo = minimoVigenteHoy();
		String base = "Usa el salario mínimo vigente de cada quincena (Nómina → Parámetros); en enero se actualiza solo.";
		if (minimo <= 0) {
			lblSalarioAyuda.setText(base + " Todavía no hay salario mínimo cargado.");
			return;
		}
		Long adicional = conAdicional ? leerAdicionalSinError() : Long.valueOf(0);
		long total = minimo + (adicional == null ? 0 : adicional);
		lblSalarioAyuda.setText(base + " Hoy: " + pesos(total) + " al mes (" + pesos(Math.round(total / 2.0))
				+ " la quincena completa).");
	}

	private int minimoVigenteHoy() {
		try {
			return parametroNominaService.valorVigenteODefecto(ClaveParametro.SALARIO_MINIMO, LocalDate.now(), 0);
		} catch (Exception e) {
			log.debug("No se pudo leer el salario mínimo vigente para la ayuda", e);
			return 0;
		}
	}

	private static String pesos(long valor) {
		return "$" + NumberFormat.getIntegerInstance(new Locale("es", "CO")).format(valor);
	}

	private Long leerAdicional() {
		if (cmbTipoSalario.getValue() != TipoSalario.MINIMO_MAS_ADICIONAL) {
			return null;
		}
		Long valor = leerAdicionalSinError();
		if (valor == null) {
			throw new RuntimeException("Escribe el adicional que se suma al salario mínimo");
		}
		return valor;
	}

	private Long leerAdicionalSinError() {
		String digitos = txtAdicional.getText() == null ? "" : txtAdicional.getText().replaceAll("[^0-9]", "");
		if (digitos.isEmpty() || digitos.length() > 12) {
			return null;
		}
		return Long.valueOf(digitos);
	}

	/** Vacío = sin orden (va al final, por nombre). */
	private Integer leerOrdenNomina() {
		String texto = txtOrdenNomina.getText() == null ? "" : txtOrdenNomina.getText().trim();
		if (texto.isEmpty()) {
			return null;
		}
		if (!texto.matches("\\d{1,3}")) {
			throw new RuntimeException("El orden en nómina debe ser un número entre 1 y 999");
		}
		return Integer.valueOf(texto);
	}

    private Long leerSalario() {
            String digitos = txtSalario.getText() == null ? "" : txtSalario.getText().replaceAll("[^0-9]", "");
            if (digitos.length() > 10) {
                    throw new RuntimeException("El salario no es valido");
            }
            return digitos.isEmpty() ? null : Long.valueOf(digitos);
    }

	private void cerrar() {
		Stage stage = (Stage) txtNombre.getScene().getWindow();
		stage.close();
	}
}