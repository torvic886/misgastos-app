package com.misgastos.controller;

import com.misgastos.diagnostico.CodigoError;
import com.misgastos.model.ComprobanteNomina;
import com.misgastos.model.Empleado;
import com.misgastos.service.ComprobanteNominaService;
import com.misgastos.service.EmpleadoService;
import com.misgastos.service.HorasQuincenaService;
import com.misgastos.service.HorasQuincenaService.Quincena;
import com.misgastos.service.ReciboExportacionService;
import com.misgastos.service.ReciboExportacionService.Periodo;
import com.misgastos.service.ReciboExportacionService.ReciboExportable;
import com.misgastos.service.SesionActual;
import com.misgastos.service.diseno.ReciboPdf;
import com.misgastos.util.AvisoExportacion;
import com.misgastos.util.NombreArchivo;
import com.misgastos.util.SelectorFecha;
import com.misgastos.service.EmpresaDatos;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.stage.DirectoryChooser;
import javafx.stage.Stage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.io.File;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Modal para exportar los recibos a PDF: rango de fechas, empleado (o todos) y
 * carpeta.
 */
@Slf4j
@Component
public class ModalExportarRecibosController {

	/** Opción del combo de empleados; id null = todos. */
	private record Opcion(Long id, String nombre) {
		@Override
		public String toString() {
			return nombre;
		}
	}

	@FXML
	private DatePicker dpDesde;
	@FXML
	private DatePicker dpHasta;
	@FXML
	private Label lblPeriodos;
	@FXML
	private ComboBox<Opcion> cmbEmpleado;
	@FXML
	private javafx.scene.layout.VBox panelElegir;
	@FXML
	private javafx.scene.layout.VBox panelListo;
	@FXML
	private javafx.scene.layout.VBox boxAviso;
	@FXML
	private javafx.scene.control.Button btnExportar;
	@FXML
	private javafx.scene.control.Button btnAbrirCarpeta;
	@FXML
	private javafx.scene.control.Button btnAbrirArchivo;
	/** El PDF guardado cuando se exportó un solo recibo (para «Abrir archivo»); null con varios. */
	private File unico;
	@FXML
	private Label lblCarpetaNombre;
	@FXML
	private Label lblCarpetaRuta;
	@FXML
	private Label lblError;

	@Autowired
	private ReciboExportacionService exportacionService;

	@Autowired
	private ComprobanteNominaService comprobanteService;

	@Autowired
	private EmpleadoService empleadoService;

	@Autowired
	private SesionActual sesionActual;

	@Autowired
	private EmpresaDatos empresaDatos;

	private File carpeta;

	@FXML
	public void initialize() {
		log.debug("Inicializando modal de exportar recibos");
		olvidarArchivoAnterior();
		olvidarCarpetaAnterior();
		configurarFechas();
		cargarOpcionesEmpleado();
		escucharCambiosDeFecha();
	}

	/** Clave de la última carpeta usada para recibos (se recuerda entre aperturas del programa). */
	private static final String CLAVE_CARPETA = "carpetaRecibos";

	/** Sin el recibo exportado en la apertura anterior. */
	private void olvidarArchivoAnterior() {
		unico = null;
	}

	private void olvidarCarpetaAnterior() {
		// Propone la última carpeta usada para recibos (o el Escritorio); «Cambiar…» la reemplaza
		mostrarCarpeta(NombreArchivo.carpetaRecordada(CLAVE_CARPETA));
	}

	private void mostrarCarpeta(File elegida) {
		carpeta = elegida;
		lblCarpetaNombre.setText(elegida == null ? "Elija una carpeta" : NombreArchivo.nombreCarpeta(elegida));
		lblCarpetaRuta.setText(elegida == null ? "" : elegida.getAbsolutePath());
		lblCarpetaRuta.setTooltip(elegida == null ? null : new javafx.scene.control.Tooltip(elegida.getAbsolutePath()));
	}

	private void configurarFechas() {
		SelectorFecha.configurar(dpDesde);
		SelectorFecha.configurar(dpHasta);
	}

	private void cargarOpcionesEmpleado() {
		List<Opcion> opciones = new ArrayList<>();
		opciones.add(new Opcion(null, "Todos los empleados"));
		for (Empleado e : empleadoService.listarTodos().stream().sorted(Empleado.ORDEN_NOMINA).toList()) {
			opciones.add(new Opcion(e.getId(), e.getNombre()));
		}
		cmbEmpleado.setItems(FXCollections.observableArrayList(opciones));
		cmbEmpleado.getSelectionModel().selectFirst();
	}

	private void escucharCambiosDeFecha() {
		dpDesde.valueProperty().addListener((o, a, b) -> mostrarPeriodos());
		dpHasta.valueProperty().addListener((o, a, b) -> mostrarPeriodos());
	}

	/** Deja elegida a esa persona (desde el clic derecho de Recibos); null = todos. */
	public void setEmpleadoInicial(Long empleadoId) {
		cmbEmpleado.getItems().stream().filter(o -> java.util.Objects.equals(o.id(), empleadoId)).findFirst()
				.ifPresent(o -> cmbEmpleado.getSelectionModel().select(o));
	}

	/** Propone como rango la quincena que se está viendo en la pestaña. */
	public void setPeriodoInicial(YearMonth mes, int quincena) {
		Quincena q = HorasQuincenaService.quincena(mes, quincena);
		dpDesde.setValue(q.desde());
		dpHasta.setValue(q.hasta());
		mostrarPeriodos();
	}

	private void mostrarPeriodos() {
		ocultarError();
		try {
			List<Periodo> periodos = exportacionService.periodos(dpDesde.getValue(), dpHasta.getValue());
			lblPeriodos.setText("Se exportarán: " + etiquetas(periodos));
		} catch (Exception e) {
			lblPeriodos.setText(CodigoError.texto(e));
		}
	}

	private String etiquetas(List<Periodo> periodos) {
		return periodos.stream().map(Periodo::etiqueta).collect(Collectors.joining("; "));
	}

	@FXML
	private void handleElegirCarpeta() {
		DirectoryChooser selector = new DirectoryChooser();
		selector.setTitle("Carpeta donde guardar los recibos");
		if (carpeta != null && carpeta.isDirectory()) {
			selector.setInitialDirectory(carpeta);
		}
		File elegida = selector.showDialog(ventana());
		if (elegida != null) {
			mostrarCarpeta(elegida);
			ocultarError();
		}
	}

	@FXML
	private void handleExportar() {
		ocultarError();
		try {
			List<Periodo> periodos = exportacionService.periodos(dpDesde.getValue(), dpHasta.getValue());
			if (carpeta == null || !carpeta.isDirectory()) {
				throw new RuntimeException("Elija la carpeta donde guardar los recibos");
			}
			if (!sesionActual.hayUsuario()) {
				throw new RuntimeException("No se pudo identificar al usuario que exporta");
			}

			LocalDate hoy = LocalDate.now();
			List<Periodo> sinTerminar = periodos.stream().filter(p -> p.fechas().hasta().isAfter(hoy))
					.collect(Collectors.toList());
			if (!sinTerminar.isEmpty() && !confirmar("Estas quincenas aún no terminan: " + etiquetas(sinTerminar)
					+ ".\nSe les asignará número de comprobante. ¿Exportar de todos modos?")) {
				return;
			}

			Opcion opcion = cmbEmpleado.getValue();
			Long empleadoId = opcion == null ? null : opcion.id();
			List<ReciboExportable> recibos = exportacionService.prepararRecibos(periodos, empleadoId);

			long existentes = recibos.stream().filter(r -> new File(carpeta, r.nombreArchivo()).exists()).count();
			if (existentes > 0
					&& !confirmar("En la carpeta ya hay " + existentes + " de estos archivos. ¿Reemplazarlos?")) {
				return;
			}

			guardar(recibos);
		} catch (Exception e) {
			log.error("No se pudieron exportar los recibos", e);
			mostrarError(CodigoError.texto(e));
		}
	}

	/** Escribe un PDF por recibo y registra solo los que sí quedaron guardados. */
	private void guardar(List<ReciboExportable> recibos) {
		List<ComprobanteNomina> guardados = new ArrayList<>();
		List<File> archivos = new ArrayList<>();
		List<String> fallidos = new ArrayList<>();
		for (ReciboExportable r : recibos) {
			File destino = new File(carpeta, r.nombreArchivo());
			try {
				ReciboPdf.generar(destino.getAbsolutePath(), r, empresaDatos);
				guardados.add(r.comprobante());
				archivos.add(destino);
			} catch (Exception e) {
				log.error("No se pudo generar el PDF del comprobante {}", r.comprobante().getNumero(), e);
				fallidos.add(r.nombreArchivo());
			}
		}
		if (guardados.isEmpty()) {
			throw new RuntimeException("No se guardó ningún PDF. Revise que la carpeta permita escribir"
					+ " y que los archivos no estén abiertos.");
		}
		comprobanteService.registrarExportacion(guardados, sesionActual.getUsuarioId(), carpeta.getAbsolutePath());
		NombreArchivo.recordarCarpeta(CLAVE_CARPETA, carpeta);

		String detalle = "Recibos de nómina  ·  PDF  ·  " + guardados.size()
				+ (guardados.size() == 1 ? " recibo" : " recibos");
		if (!fallidos.isEmpty()) {
			detalle += "\nNo se pudieron guardar: " + String.join(", ", fallidos);
		}
		// El aviso común (DEC-023) se muestra en esta misma ventana: abierto aparte quedaba escondido
		// Un solo recibo: ficha del PDF con «Abrir archivo» y «Abrir carpeta», como las demás exportaciones.
		// Varios: ficha de la carpeta con «Abrir carpeta»
		unico = archivos.size() == 1 ? archivos.get(0) : null;
		boxAviso.getChildren().setAll(unico != null
				? AvisoExportacion.contenido("Recibos exportados", detalle, unico)
				: AvisoExportacion.contenidoCarpeta("Recibos exportados", detalle, carpeta, guardados.size()));
		btnAbrirArchivo.setVisible(unico != null);
		btnAbrirArchivo.setManaged(unico != null);
		if (unico != null) {
			btnAbrirCarpeta.getStyleClass().setAll("button", "btn-limpiar");
		}
		panelElegir.setVisible(false);
		panelElegir.setManaged(false);
		panelListo.setVisible(true);
		panelListo.setManaged(true);
		btnExportar.setDefaultButton(false);
		javafx.scene.control.Button principal = unico != null ? btnAbrirArchivo : btnAbrirCarpeta;
		principal.setDefaultButton(true);
		ventana().setTitle("Recibos exportados");
		ventana().sizeToScene();
		principal.requestFocus();
		log.debug("Aviso de recibos exportados mostrado en la misma ventana");
	}

	private boolean confirmar(String mensaje) {
		Alert alerta = new Alert(Alert.AlertType.CONFIRMATION, mensaje, ButtonType.YES, ButtonType.NO);
		alerta.setHeaderText(null);
		Optional<ButtonType> respuesta = alerta.showAndWait();
		return respuesta.isPresent() && respuesta.get() == ButtonType.YES;
	}

	@FXML
	private void handleAbrirCarpeta() {
		javafx.stage.Window dueno = ventana().getOwner();
		ventana().close();
		if (unico != null) {
			AvisoExportacion.abrirCarpeta(unico, dueno);   // con el PDF seleccionado
		} else {
			AvisoExportacion.abrirLaCarpeta(carpeta, dueno);
		}
	}

	@FXML
	private void handleAbrirArchivo() {
		javafx.stage.Window dueno = ventana().getOwner();
		ventana().close();
		AvisoExportacion.abrirArchivo(unico, dueno);
	}

	@FXML
	private void handleCancelar() {
		ventana().close();
	}

	private Stage ventana() {
		return (Stage) lblCarpetaNombre.getScene().getWindow();
	}

	private void mostrarError(String mensaje) {
		lblError.setText("⚠ " + (mensaje == null ? "Error inesperado" : mensaje));
		lblError.setVisible(true);
		lblError.setManaged(true);
	}

	private void ocultarError() {
		lblError.setVisible(false);
		lblError.setManaged(false);
	}
}