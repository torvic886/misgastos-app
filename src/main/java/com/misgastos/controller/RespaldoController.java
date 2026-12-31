package com.misgastos.controller;

import com.misgastos.util.Visibilidad;
import com.misgastos.service.ControlPermisos;
import com.misgastos.model.Ventana;
import com.misgastos.service.RespaldoCifrado;
import com.misgastos.diagnostico.CodigoError;
import com.misgastos.MigracionesBase;
import com.misgastos.MisGastosLauncher;
import com.misgastos.licencia.LicenciaService;
import com.misgastos.service.ContadoresExportService;
import com.misgastos.service.CopiaBaseDatos;
import com.misgastos.service.ContadoresImportService;
import com.misgastos.service.LecturasBorradoService;
import javafx.scene.control.RadioButton;
import javafx.scene.control.ToggleGroup;
import javafx.collections.FXCollections;
import javafx.scene.control.ComboBox;
import java.time.LocalDate;
import javafx.fxml.FXML;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.stage.FileChooser;
import javafx.stage.Window;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import javafx.event.ActionEvent;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.Dialog;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javax.sql.DataSource;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.sql.Connection;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Stream;
import lombok.extern.slf4j.Slf4j;
import com.misgastos.util.Formatos;
import com.misgastos.licencia.ModoSoloConsulta;
import com.misgastos.util.AvisoExportacion;
import com.misgastos.util.NombreArchivo;
import java.time.YearMonth;
import javafx.concurrent.Task;
import javafx.scene.Cursor;
import org.springframework.beans.factory.ObjectProvider;

/**
 * Pantalla "Respaldo de datos": abrir la carpeta de datos, exportar una copia
 * de la base y importar una copia.
 *
 * Importar NO reemplaza la base mientras el programa está abierto (Windows no
 * deja reemplazar un archivo en uso). La copia se deja preparada y
 * MisGastosLauncher la aplica en el siguiente arranque, después de guardar un
 * respaldo de lo actual.
 */
@Slf4j
@Component
public class RespaldoController {

	private static final Locale CO = Locale.forLanguageTag("es-CO");
	private static final DateTimeFormatter FECHA_ARCHIVO = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss");
	private static final DateTimeFormatter FECHA_PANTALLA = Formatos.FECHA_HORA;

	@FXML
	private Label lblCarpeta;
	@FXML
	private Label lblBase;
	@FXML
	private Label lblRespaldos;
	@FXML
	private Label lblUltima;
	@FXML
	private Label lblTamano;
	@FXML
	private Region icoEstado;
	@FXML
	private Label lblEstado;
	@FXML
	private Label lblEstadoDetalle;
	@FXML
	private Label lblLicencia;
	@FXML
	private Label lblLicenciaAviso;
	@FXML
	private GridPane rejilla;
	@FXML
	private ColumnConstraints colAcciones;
	@FXML
	private ColumnConstraints colInformacion;
	@FXML
	private VBox boxInformacion;
	@FXML
	private HBox filaBorrarLecturas;
	@FXML
	private Button btnCancelarPendiente;

	@Autowired
	private ControlPermisos controlPermisos;
	@FXML
	private Button btnBorrarLecturas;

	@Autowired
	private DataSource dataSource;
	
	@Autowired
    private ContadoresImportService contadoresImportService;


    @Autowired
private ContadoresExportService contadoresExportService;
	
	@Autowired
    private LecturasBorradoService lecturasBorradoService;
	
	private static final int DIAS_AVISO_LICENCIA = 30;
	/** Con menos ancho, la columna de información pasa debajo de las acciones. */
	private static final double ANCHO_DOS_COLUMNAS = 760;

	@Autowired
	private ObjectProvider<DashboardController> dashboard;
	private final LicenciaService licenciaService = new LicenciaService();

	// ==================== RUTAS ====================

	private Path carpetaDatos() {
		return Paths.get(System.getProperty("user.home"), "MisGastos");
	}

	private Path archivoBase() {
		return carpetaDatos().resolve("misgastos.db");
	}

	private Path carpetaRespaldos() {
		return carpetaDatos().resolve("respaldos");
	}

	private Path archivoPendiente() {
		return carpetaDatos().resolve(MisGastosLauncher.ARCHIVO_IMPORTACION);
	}

	// ==================== PANTALLA ====================

	@FXML
	public void initialize() {
		aplicarPermisos();
		acomodarColumnas();
		actualizarResumen();
		actualizarLicencia();
	}

	/** Borrar lecturas: solo administradores (DEC-075). */
	private void aplicarPermisos() {
		boolean puede = controlPermisos.puedeAdministrar(Ventana.RESPALDO);
		Visibilidad.mostrar(btnBorrarLecturas, puede);
		Visibilidad.mostrar(filaBorrarLecturas, puede);
	}

	private void acomodarColumnas() {
		rejilla.widthProperty().addListener((obs, antes, ahora) -> {
			boolean dos = ahora.doubleValue() >= ANCHO_DOS_COLUMNAS;
			rejilla.setHgap(dos ? 16 : 0);
			colAcciones.setPercentWidth(dos ? 64 : 100);
			colInformacion.setPercentWidth(dos ? 36 : 0);
			GridPane.setConstraints(boxInformacion, dos ? 1 : 0, dos ? 0 : 1);
		});
	}

	/**
	 * Muestra los días que quedan de licencia o de prueba; en naranja si faltan
	 * pocos.
	 */
	private void actualizarLicencia() {
		try {
			LicenciaService.Resultado r = licenciaService.evaluar();
			long dias = r.diasRestantes();
			String texto;
			String color = "-text-label";
			String fin = r.vence() == null ? ""
					: " (hasta el " + r.vence().format(Formatos.FECHA) + ")";
			if (r.estado() == LicenciaService.Estado.LICENCIADA) {
				texto = (dias == 0 ? "Licencia: vence hoy" : "Licencia: vence en " + dias + " día(s)") + fin;
			} else if (r.estado() == LicenciaService.Estado.PRUEBA) {
				texto = "Periodo de prueba: te quedan " + dias + " día(s)" + fin;
			} else {
				texto = ModoSoloConsulta.activo()
						? "Prueba terminada: modo solo consulta (no se guardan cambios)"
						: "Licencia vencida";
				color = "-danger";
			}
			lblLicenciaAviso.setText("Hay una licencia guardada que no es válida para este equipo o ya venció. "
					+ "Pide una nueva con el código del equipo.");
			Visibilidad.mostrar(lblLicenciaAviso, r.licenciaGuardadaNoValida());
			if (r.estado() != LicenciaService.Estado.VENCIDA && dias <= DIAS_AVISO_LICENCIA) {
				color = "-warning-dark";
			}
			lblLicencia.setText(texto);
			lblLicencia.setStyle("-fx-font-size: 13px; -fx-font-weight: bold; -fx-text-fill: " + color + ";");
		} catch (Exception e) {
			log.warn("No se pudo leer el estado de la licencia ({})", e.getClass().getSimpleName());
			lblLicencia.setText("");
			Visibilidad.mostrar(lblLicenciaAviso, false);
		}
	}

	/** Permite pegar una clave nueva sin esperar a que la licencia venza. */
	@FXML
	public void handleActivarLicencia() {
		Dialog<ButtonType> dialogo = new Dialog<>();
		dialogo.setTitle("Activar / renovar licencia");
		dialogo.setHeaderText("Pega la clave que te entregó tu proveedor.");
		if (ventana() != null) {
			dialogo.initOwner(ventana());
		}

		TextField txtCodigo = new TextField(licenciaService.codigoEquipo());
		txtCodigo.setEditable(false);

		TextArea txtClave = new TextArea();
		txtClave.setPromptText("Pega aquí la clave de activación");
		txtClave.setWrapText(true);
		txtClave.setPrefRowCount(4);

		Label lblError = new Label();
		lblError.setStyle("-fx-text-fill: -danger;");

		VBox caja = new VBox(10, new Label("Código de tu equipo (envíalo para recibir la clave):"), txtCodigo,
				new Label("Clave de activación:"), txtClave, lblError);
		caja.setPadding(new Insets(20));
		caja.setPrefWidth(460);

		ButtonType btnActivar = new ButtonType("Activar", ButtonBar.ButtonData.OK_DONE);
		ButtonType btnCancelar = new ButtonType("Cancelar", ButtonBar.ButtonData.CANCEL_CLOSE);
		dialogo.getDialogPane().getButtonTypes().addAll(btnActivar, btnCancelar);
		dialogo.getDialogPane().setContent(caja);
		aplicarEstilos(dialogo);

		Node okBtn = dialogo.getDialogPane().lookupButton(btnActivar);
		okBtn.addEventFilter(ActionEvent.ACTION, ev -> {
			if (!licenciaService.activar(txtClave.getText())) {
				ev.consume(); // no cierra el diálogo
				lblError.setText("Clave inválida, vencida o de otro equipo.");
			}
		});

		Optional<ButtonType> res = dialogo.showAndWait();
		if (res.isPresent() && res.get() == btnActivar) {
			log.info("Licencia activada desde la pantalla de Respaldo");
			ModoSoloConsulta.desactivar();
			actualizarLicencia();
			DashboardController d = dashboard.getIfAvailable();
			if (d != null) {
				d.actualizarAvisoLicencia();
			}
			alerta(Alert.AlertType.INFORMATION, "Licencia activada", lblLicencia.getText());
		}
	}

	private void actualizarResumen() {
		lblCarpeta.setText(carpetaDatos().toString());

		try {
			double mb = Files.size(archivoBase()) / 1048576.0;
			lblBase.setText("misgastos.db");
			lblTamano.setText(String.format(CO, "%.2f MB", mb));
		} catch (Exception e) {
			log.warn("No se pudo leer el tamaño de la base de datos: {}", e.getMessage());
			lblBase.setText("No se encontró la base de datos");
			lblTamano.setText("—");
		}

		List<Path> respaldos = listarRespaldos();
		if (respaldos.isEmpty()) {
			lblRespaldos.setText("Ninguna");
			lblUltima.setText("—");
		} else {
			Path ultimo = respaldos.get(respaldos.size() - 1);
			String cuando;
			try {
				cuando = LocalDateTime.ofInstant(Instant.ofEpochMilli(Files.getLastModifiedTime(ultimo).toMillis()),
						ZoneId.systemDefault()).format(FECHA_PANTALLA);
			} catch (Exception e) {
				log.debug("No se pudo leer la fecha de la última copia automática: {}", e.getMessage());
				cuando = ultimo.getFileName().toString();
			}
			lblRespaldos.setText(String.valueOf(respaldos.size()));
			lblUltima.setText(cuando);
		}

		boolean hayPendiente = Files.exists(archivoPendiente());
		Visibilidad.mostrar(btnCancelarPendiente, hayPendiente);
		// El nombre lleva la fecha en que se hizo la copia (MisGastosLauncher)
		String deHoy = "misgastos_" + LocalDate.now();
		mostrarEstado(hayPendiente, respaldos.stream().anyMatch(p -> p.getFileName().toString().startsWith(deHoy)));
	}

	private void mostrarEstado(boolean hayPendiente, boolean copiaDeHoy) {
		icoEstado.getStyleClass().removeAll("icono-reloj", "icono-check", "res-estado-espera", "res-estado-bien",
				"res-estado-falta");
		if (hayPendiente) {
			icoEstado.getStyleClass().addAll("icono-reloj", "res-estado-espera");
			lblEstado.setText("Hay una copia lista para aplicar");
			lblEstadoDetalle.setText("Cierra el programa y ábrelo de nuevo para aplicarla.");
		} else if (copiaDeHoy) {
			icoEstado.getStyleClass().addAll("icono-check", "res-estado-bien");
			lblEstado.setText("La copia de hoy está hecha");
			lblEstadoDetalle.setText("Guardada en este equipo. Para tener una en otro lugar, usa Exportar copia.");
		} else {
			icoEstado.getStyleClass().addAll("icono-reloj", "res-estado-falta");
			lblEstado.setText("Falta la copia automática de hoy");
			lblEstadoDetalle.setText("Se hace al abrir el programa. Ciérralo y ábrelo de nuevo, o usa Exportar copia.");
		}
	}

	private List<Path> listarRespaldos() {
		Path carpeta = carpetaRespaldos();
		if (!Files.isDirectory(carpeta)) {
			return List.of();
		}
		try (Stream<Path> archivos = Files.list(carpeta)) {
			return archivos.filter(p -> {
				String n = p.getFileName().toString();
				return n.startsWith("misgastos_") && n.endsWith(".db");
			}).sorted().toList();
		} catch (Exception e) {
			log.warn("No se pudo listar la carpeta de respaldos", e);
			return List.of();
		}
	}

	// ==================== ABRIR CARPETAS ====================

	@FXML
	public void handleAbrirCarpetaDatos() {
		abrirCarpeta(carpetaDatos());
	}

	@FXML
	public void handleAbrirCarpetaRespaldos() {
		abrirCarpeta(carpetaRespaldos());
	}

	private void abrirCarpeta(Path carpeta) {
		try {
			Files.createDirectories(carpeta);
			String os = System.getProperty("os.name", "").toLowerCase();
			ProcessBuilder pb;
			if (os.contains("win")) {
				pb = new ProcessBuilder("explorer.exe", carpeta.toString());
			} else if (os.contains("mac")) {
				pb = new ProcessBuilder("open", carpeta.toString());
			} else {
				pb = new ProcessBuilder("xdg-open", carpeta.toString());
			}
			pb.start();
		} catch (Exception e) {
			log.error("No se pudo abrir la carpeta {}", carpeta, e);
			alerta(Alert.AlertType.ERROR, "No se pudo abrir la carpeta",
					"Puedes abrirla a mano desde el Explorador de archivos:\n" + carpeta);
		}
	}

	// ==================== EXPORTAR ====================

	/**
	 * Exporta un respaldo cifrado «.mgbak» (DEC-028): se propone una contraseña fuerte, se copia la base
	 * de forma consistente a un temporal dentro de la carpeta de datos, se cifra en el destino y se
	 * borra el temporal. Sin la contraseña el respaldo no se puede abrir.
	 */
	@FXML
	public void handleExportar() {
		Window w = ventana();
		File elegido = NombreArchivo.elegir(w, "Exportar respaldo cifrado",
				NombreArchivo.armar("Respaldo ExpenseFlow", LocalDate.now().toString()),
				RespaldoCifrado.EXTENSION);
		if (elegido == null) {
			return;
		}
		Path destino = elegido.toPath();
		Optional<String> clave = DialogosRespaldoCifrado.claveParaExportar(w, destino.getFileName().toString());
		if (clave.isEmpty()) {
			return;
		}
		Path temporal = carpetaDatos().resolve("exportando-respaldo.tmp");
		Task<Void> tarea = new Task<>() {
			@Override
			protected Void call() throws Exception {
				try {
					Files.deleteIfExists(temporal);
					copiarBaseConsistente(temporal);
					RespaldoCifrado.cifrar(temporal, destino, clave.get().toCharArray());
				} finally {
					Files.deleteIfExists(temporal);
				}
				return null;
			}
		};
		esperando(true);
		tarea.setOnSucceeded(e -> {
			esperando(false);
			log.info("Respaldo cifrado exportado");
			AvisoExportacion.mostrar(w, "Respaldo exportado",
					"Cifrado · para importarlo necesitarás su contraseña", destino.toFile());
		});
		tarea.setOnFailed(e -> {
			esperando(false);
			log.error("No se pudo exportar el respaldo cifrado", tarea.getException());
			alerta(Alert.AlertType.ERROR, "No se pudo exportar", CodigoError.texto(tarea.getException()));
		});
		Thread hilo = new Thread(tarea, "exportar-respaldo");
		hilo.setDaemon(true);
		hilo.start();
	}

	private void esperando(boolean si) {
		if (lblCarpeta.getScene() != null) {
			lblCarpeta.getScene().setCursor(si ? Cursor.WAIT : Cursor.DEFAULT);
		}
	}

	/**
	 * Deja en {@code preparado} la base que trae {@code origen}: copiada tal cual si es un «.db» o
	 * descifrada si es un respaldo cifrado (pide la contraseña). Devuelve false si se canceló.
	 */
	private boolean prepararArchivo(Path origen, Path preparado) throws Exception {
		if (!RespaldoCifrado.esCifrado(origen)) {
			Files.copy(origen, preparado, StandardCopyOption.REPLACE_EXISTING);
			return true;
		}
		String error = null;
		while (true) {
			Optional<String> clave = DialogosRespaldoCifrado.claveParaImportar(ventana(),
					origen.getFileName().toString(), error);
			if (clave.isEmpty()) {
				log.info("Importación cancelada: no se escribió la contraseña del respaldo");
				return false;
			}
			esperando(true);
			try {
				RespaldoCifrado.descifrar(origen, preparado, clave.get().toCharArray());
				return true;
			} catch (RespaldoCifrado.ClaveIncorrecta e) {
				// La contraseña propuesta va en mayúsculas: si la escribieron en minúsculas, se prueba también así
				String mayus = clave.get().toUpperCase(Locale.ROOT);
				if (!mayus.equals(clave.get())) {
					try {
						RespaldoCifrado.descifrar(origen, preparado, mayus.toCharArray());
						return true;
					} catch (RespaldoCifrado.ClaveIncorrecta otra) {
						// sigue siendo incorrecta
					}
				}
				log.info("Contraseña incorrecta al importar un respaldo cifrado");
				error = "La contraseña no corresponde a este respaldo. Revísala e inténtalo de nuevo.";
			} finally {
				esperando(false);
			}
		}
	}

	/**
	 * Copia la base mientras el programa está abierto. VACUUM INTO genera una copia
	 * completa y consistente aunque haya datos recién guardados, y la copia se verifica.
	 * DEC-009: ya no se copia el archivo directamente si falla, porque con el programa
	 * abierto esa copia puede quedar incompleta; se informa el error.
	 */
	private void copiarBaseConsistente(Path destino) throws Exception {
		try (Connection c = dataSource.getConnection()) {
			CopiaBaseDatos.copiar(c, destino);
		}
	}

	// ==================== IMPORTAR ====================

	@FXML
	public void handleImportar() {
		FileChooser selector = new FileChooser();
		selector.setTitle("Elige la copia que quieres importar");
		selector.getExtensionFilters().add(new FileChooser.ExtensionFilter(
				"Respaldos de ExpenseFlow (*." + RespaldoCifrado.EXTENSION + ", *.db)", "*." + RespaldoCifrado.EXTENSION, "*.db"));
		if (Files.isDirectory(carpetaRespaldos())) {
			selector.setInitialDirectory(carpetaRespaldos().toFile());
		}

		File elegido = selector.showOpenDialog(ventana());
		if (elegido == null) {
			return;
		}
		Path origen = elegido.toPath();

		try {
			if (Files.isSameFile(origen, archivoBase())) {
				alerta(Alert.AlertType.WARNING, "Ese es el archivo actual",
						"Elige una copia guardada en otro lugar (por ejemplo, una de la carpeta de respaldos).");
				return;
			}
		} catch (Exception ignorada) {
			// seguimos
		}

		Path preparado = archivoPendiente();
		try {
			if (!prepararArchivo(origen, preparado)) {
				Files.deleteIfExists(preparado);
				actualizarResumen();
				return;
			}

			String problema = validarBase(preparado);
			if (problema != null) {
				Files.deleteIfExists(preparado);
				log.warn("Importación rechazada, el archivo no sirve: {}", problema);
				alerta(Alert.AlertType.ERROR, "Esa copia no sirve", problema);
				actualizarResumen();
				return;
			}

			Alert confirmar = new Alert(Alert.AlertType.CONFIRMATION);
			confirmar.setTitle("Importar copia");
			confirmar.setHeaderText("Se reemplazarán TODOS los datos actuales");
			confirmar.setContentText("Los datos de este archivo sustituirán a los que tienes ahora.\n\n"
					+ "• El cambio se aplica la próxima vez que abras el programa.\n"
					+ "• Antes de aplicarlo se guarda una copia de lo actual en la carpeta de respaldos.\n"
					+ "• Si registras gastos antes de cerrar, quedarán en esa copia, no en los datos nuevos.\n\n"
					+ "¿Quieres continuar?");
			aplicarEstilos(confirmar);
			ButtonType si = new ButtonType("Sí, importar", ButtonBar.ButtonData.OK_DONE);
			ButtonType no = new ButtonType("Cancelar", ButtonBar.ButtonData.CANCEL_CLOSE);
			confirmar.getButtonTypes().setAll(si, no);

			Optional<ButtonType> respuesta = confirmar.showAndWait();
			if (respuesta.isEmpty() || respuesta.get() != si) {
				Files.deleteIfExists(preparado);
				log.info("Importación cancelada por el usuario");
				actualizarResumen();
				return;
			}

			actualizarResumen();
			log.info("Importación preparada desde {}. Se aplicará al reiniciar el programa", origen);
			alerta(Alert.AlertType.INFORMATION, "Copia lista para aplicar",
					"Cierra el programa y vuelve a abrirlo. Al iniciar se cargarán los datos de la copia importada.");
		} catch (Exception e) {
			log.error("No se pudo importar la copia de la base de datos", e);
			try {
				Files.deleteIfExists(preparado);
			} catch (Exception ignorada) {
				// nada más que hacer
			}
			alerta(Alert.AlertType.ERROR, "No se pudo importar", "Motivo: " + CodigoError.texto(e));
			actualizarResumen();
		}
	}

	@FXML
	public void handleCancelarPendiente() {
		try {
			Files.deleteIfExists(archivoPendiente());
			log.info("Importación pendiente cancelada");
		} catch (Exception e) {
			log.error("No se pudo cancelar la importación pendiente", e);
			alerta(Alert.AlertType.ERROR, "No se pudo cancelar", "Motivo: " + CodigoError.texto(e));
		}
		actualizarResumen();
	}

	/**
	 * Revisa que el archivo sea una base de MisGastos sana. Devuelve null si está
	 * bien, o el motivo en palabras sencillas si no.
	 */
	private String validarBase(Path archivo) {
		// Misma verificación que las copias automáticas, más la versión de la copia (DEC-009)
		String problema = CopiaBaseDatos.validarParaRestaurar(archivo, MigracionesBase.ultimaVersion());
		if (problema != null) {
			log.warn("Copia a importar no válida: {}", problema);
		}
		return problema;
	}
	
    // ==================== IMPORTAR CONTADORES DESDE EXCEL ====================

    private static final String[] MESES = { "Enero", "Febrero", "Marzo", "Abril", "Mayo", "Junio", "Julio",
                    "Agosto", "Septiembre", "Octubre", "Noviembre", "Diciembre" };

    @FXML
    public void handleImportarContadores() {
            FileChooser selector = new FileChooser();
            selector.setTitle("Elige el Excel de contadores");
            selector.getExtensionFilters().add(new FileChooser.ExtensionFilter("Excel (*.xlsx, *.xls)", "*.xlsx", "*.xls"));
            File archivo = selector.showOpenDialog(ventana());
            if (archivo == null) {
                    return;
            }

            int[] anioMes = pedirMesYAnio();
            if (anioMes == null) {
                    return;
            }
            int anio = anioMes[0];
            int mes = anioMes[1];

            ContadoresImportService.VistaPrevia vista;
            try {
                    vista = contadoresImportService.analizar(archivo, anio, mes);
            } catch (Exception e) {
                    log.error("No se pudo leer el Excel de contadores", e);
                    alerta(Alert.AlertType.ERROR, "No se pudo leer el Excel", CodigoError.texto(e));
                    return;
            }

            String resumen = textoVista(vista, anio, mes);
            if (vista.porInsertar().isEmpty()) {
                    mostrarTexto(Alert.AlertType.INFORMATION, "Importar contadores", "No hay lecturas nuevas para guardar.", resumen);
                    return;
            }

            ButtonType si = new ButtonType("Sí, importar", ButtonBar.ButtonData.OK_DONE);
            ButtonType no = new ButtonType("Cancelar", ButtonBar.ButtonData.CANCEL_CLOSE);
            Optional<ButtonType> respuesta = mostrarTexto(Alert.AlertType.CONFIRMATION, "Importar contadores",
                            "Esto es lo que se va a importar. Antes se guarda una copia de tus datos actuales.", resumen, si, no);
            if (respuesta.isEmpty() || respuesta.get() != si) {
                    log.info("Importación de contadores cancelada por el usuario");
                    return;
            }

            Path respaldo = carpetaRespaldos()
                            .resolve("antes-importar-excel_" + LocalDateTime.now().format(FECHA_ARCHIVO) + ".db");
            try {
                    Files.createDirectories(carpetaRespaldos());
                    copiarBaseConsistente(respaldo);
                    log.debug("Copia previa a importar contadores: {}", respaldo);
            } catch (Exception e) {
                    log.error("No se pudo guardar la copia previa a importar contadores", e);
                    alerta(Alert.AlertType.ERROR, "No se importó nada",
                                    "No se pudo guardar la copia de seguridad previa. Motivo: " + CodigoError.texto(e));
                    return;
            }

            ContadoresImportService.Resultado r = contadoresImportService.aplicar(vista);

            StringBuilder fin = new StringBuilder();
            fin.append("Lecturas importadas: ").append(r.importadas());
            if (r.reinicios() > 0) {
                    fin.append(" (").append(r.reinicios()).append(" como reinicio de contador)");
            }
            if (r.denominacionesAjustadas() > 0) {
                    fin.append("\nLecturas con la denominación del Excel (distinta a la de la máquina): ")
                                    .append(r.denominacionesAjustadas());
            }
            agregarLista(fin, "Errores al guardar", r.errores());
            fin.append("\n\nCopia guardada antes de importar:\n").append(respaldo);
            log.info("Importación de contadores terminada desde la pantalla de Respaldo");
            mostrarTexto(r.errores().isEmpty() ? Alert.AlertType.INFORMATION : Alert.AlertType.WARNING,
                            "Importar contadores", "Importación terminada. Revisa la pantalla Contadores.", fin.toString());
    }

    /** Devuelve {año, mes} o null si cancela. */
    private int[] pedirMesYAnio() {
            Dialog<ButtonType> dialogo = new Dialog<>();
            dialogo.setTitle("Importar contadores");
            dialogo.setHeaderText("¿De qué mes son las lecturas del Excel?");
            if (ventana() != null) {
                    dialogo.initOwner(ventana());
            }

            ComboBox<String> cmbMes = new ComboBox<>(FXCollections.observableArrayList(MESES));
            LocalDate hoy = LocalDate.now();
            cmbMes.getSelectionModel().select(hoy.getMonthValue() - 1);
            TextField txtAnio = new TextField(String.valueOf(hoy.getYear()));
            Label lblAyuda = new Label("fecha_1 = último día del mes anterior, fecha_2 = día 16, fecha_3 = último día del mes.");
            lblAyuda.setWrapText(true);
            Label lblError = new Label();
            lblError.setStyle("-fx-text-fill: -danger;");

            VBox caja = new VBox(10, new Label("Mes:"), cmbMes, new Label("Año:"), txtAnio, lblAyuda, lblError);
            caja.setPadding(new Insets(20));
            caja.setPrefWidth(420);

            ButtonType btnOk = new ButtonType("Continuar", ButtonBar.ButtonData.OK_DONE);
            ButtonType btnCancelar = new ButtonType("Cancelar", ButtonBar.ButtonData.CANCEL_CLOSE);
            dialogo.getDialogPane().getButtonTypes().addAll(btnOk, btnCancelar);
            dialogo.getDialogPane().setContent(caja);
            aplicarEstilos(dialogo);

            int[] resultado = new int[2];
            Node ok = dialogo.getDialogPane().lookupButton(btnOk);
            ok.addEventFilter(ActionEvent.ACTION, ev -> {
                    try {
                            int a = Integer.parseInt(txtAnio.getText().trim());
                            if (a < 2000 || a > 2100) {
                                    throw new NumberFormatException();
                            }
                            resultado[0] = a;
                            resultado[1] = cmbMes.getSelectionModel().getSelectedIndex() + 1;
                    } catch (NumberFormatException ex) {
                            ev.consume();
                            lblError.setText("Escribe un año válido (por ejemplo 2026).");
                    }
            });

            Optional<ButtonType> res = dialogo.showAndWait();
            return res.isPresent() && res.get() == btnOk ? resultado : null;
    }

    private String textoVista(ContadoresImportService.VistaPrevia v, int anio, int mes) {
            DateTimeFormatter f = Formatos.FECHA;
            StringBuilder sb = new StringBuilder();
            sb.append(MESES[mes - 1]).append(" ").append(anio).append(":\n");
            for (int p = 1; p <= 3; p++) {
                    sb.append("  Periodo ").append(p).append(" = ")
                                    .append(ContadoresImportService.fechaPeriodo(p, anio, mes).format(f)).append("\n");
            }
            sb.append("\nLecturas nuevas por guardar: ").append(v.porInsertar().size());
            if (v.reinicios() > 0) {
                    sb.append(" (").append(v.reinicios()).append(" como reinicio de contador)");
            }
            sb.append("\nYa existen y son iguales (se dejan): ").append(v.iguales());
            agregarLista(sb, "Máquinas del Excel que NO existen (no se importan)",
                            v.noEncontradas().stream().map(String::valueOf).toList());
            agregarLista(sb, "Contador bajo (revisar)", v.bajos());
            agregarLista(sb, "Ya existen con valores distintos (no se tocan)", v.conflictos());
            agregarLista(sb, "Otros problemas", v.problemas());
            return sb.toString();
    }

    private void agregarLista(StringBuilder sb, String titulo, List<String> items) {
            if (items.isEmpty()) {
                    return;
            }
            int max = 15;
            sb.append("\n\n").append(titulo).append(" (").append(items.size()).append("):");
            for (int i = 0; i < Math.min(max, items.size()); i++) {
                    sb.append("\n  • ").append(items.get(i));
            }
            if (items.size() > max) {
                    sb.append("\n  … y ").append(items.size() - max).append(" más");
            }
    }

    private Optional<ButtonType> mostrarTexto(Alert.AlertType tipo, String titulo, String encabezado, String texto,
                    ButtonType... botones) {
            Alert a = new Alert(tipo);
            a.setTitle(titulo);
            a.setHeaderText(encabezado);
            TextArea area = new TextArea(texto);
            area.setEditable(false);
            area.setWrapText(true);
            area.setPrefRowCount(16);
            area.setPrefColumnCount(60);
            a.getDialogPane().setContent(area);
            if (botones.length > 0) {
                    a.getButtonTypes().setAll(botones);
            }
            aplicarEstilos(a);
            return a.showAndWait();
    }
    
    // ==================== EXPORTAR CONTADORES A EXCEL ====================

    @FXML
    public void handleExportarContadores() {
            int[] anioMes = pedirMesParaExportar();
            if (anioMes == null) {
                    return;
            }
            int anio = anioMes[0];
            int mes = anioMes[1];

            try {
                    List<ContadoresExportService.Fila> filas = contadoresExportService.filas(anio, mes);
                    if (filas.isEmpty()) {
                            alerta(Alert.AlertType.INFORMATION, "Exportar contadores",
                                            "No hay lecturas de " + MESES[mes - 1] + " " + anio + " para exportar.");
                            return;
                    }

                    // Mismo «Guardar como» y aviso que las demás exportaciones (DEC-023)
                    File archivo = NombreArchivo.elegir(ventana(), "Exportar contadores a Excel",
                                    NombreArchivo.armar("Contadores", NombreArchivo.mesAnio(YearMonth.of(anio, mes))),
                                    "xlsx");
                    if (archivo == null) {
                            return;
                    }

                    contadoresExportService.guardar(filas, archivo);
                    long maquinas = filas.stream().map(ContadoresExportService.Fila::codigo).distinct().count();
                    AvisoExportacion.mostrar(ventana(), "Contadores exportados",
                                    filas.size() + " lecturas de " + maquinas + " máquina(s)  ·  Excel  ·  "
                                    + MESES[mes - 1] + " " + anio
                                    + "\nPara volver a importarlo use «Importar Excel» con el mismo mes y año.",
                                    archivo);
            } catch (Exception e) {
                    log.error("No se pudieron exportar los contadores a Excel", e);
                    alerta(Alert.AlertType.ERROR, "No se pudo exportar",
                                    "Revisa que el archivo no esté abierto en otro programa.\n\n" + CodigoError.texto(e));
            }
    }

    /** Devuelve {año, mes} o null si cancela. */
    private int[] pedirMesParaExportar() {
            Dialog<ButtonType> dialogo = new Dialog<>();
            dialogo.setTitle("Exportar contadores");
            dialogo.setHeaderText("¿De qué mes quieres exportar las lecturas?");
            if (ventana() != null) {
                    dialogo.initOwner(ventana());
            }

            ComboBox<String> cmbMes = new ComboBox<>(FXCollections.observableArrayList(MESES));
            LocalDate hoy = LocalDate.now();
            cmbMes.getSelectionModel().select(hoy.getMonthValue() - 1);
            TextField txtAnio = new TextField(String.valueOf(hoy.getYear()));
            Label lblAyuda = new Label("Sale en el formato de «Importar Excel»: fecha_1 = último día del mes anterior, "
                            + "fecha_2 = día 16, fecha_3 = último día del mes.");
            lblAyuda.setWrapText(true);
            Label lblError = new Label();
            lblError.setStyle("-fx-text-fill: -danger;");

            VBox caja = new VBox(10, new Label("Mes:"), cmbMes, new Label("Año:"), txtAnio, lblAyuda, lblError);
            caja.setPadding(new Insets(20));
            caja.setPrefWidth(420);

            ButtonType btnOk = new ButtonType("Continuar", ButtonBar.ButtonData.OK_DONE);
            ButtonType btnCancelar = new ButtonType("Cancelar", ButtonBar.ButtonData.CANCEL_CLOSE);
            dialogo.getDialogPane().getButtonTypes().addAll(btnOk, btnCancelar);
            dialogo.getDialogPane().setContent(caja);
            aplicarEstilos(dialogo);

            int[] resultado = new int[2];
            Node ok = dialogo.getDialogPane().lookupButton(btnOk);
            ok.addEventFilter(ActionEvent.ACTION, ev -> {
                    try {
                            int a = Integer.parseInt(txtAnio.getText().trim());
                            if (a < 2000 || a > 2100) {
                                    throw new NumberFormatException();
                            }
                            resultado[0] = a;
                            resultado[1] = cmbMes.getSelectionModel().getSelectedIndex() + 1;
                    } catch (NumberFormatException ex) {
                            ev.consume();
                            lblError.setText("Escribe un año válido (por ejemplo 2026).");
                    }
            });

            Optional<ButtonType> res = dialogo.showAndWait();
            return res.isPresent() && res.get() == btnOk ? resultado : null;
    }
    
    // ==================== BORRAR LECTURAS DE CONTADORES ====================

    @FXML
    public void handleBorrarLecturas() {
            // 1) Qué borrar
            Dialog<ButtonType> dialogo = new Dialog<>();
            dialogo.setTitle("Borrar lecturas de contadores");
            dialogo.setHeaderText("¿Qué lecturas quieres borrar? Las máquinas NO se borran.");
            if (ventana() != null) {
                    dialogo.initOwner(ventana());
            }

            ToggleGroup grupo = new ToggleGroup();
            RadioButton rbMes = new RadioButton("Un mes");
            RadioButton rbDesde = new RadioButton("Desde un mes hasta el final");
            RadioButton rbTodo = new RadioButton("Todo (menos la primera lectura de cada máquina)");
            rbMes.setToggleGroup(grupo);
            rbDesde.setToggleGroup(grupo);
            rbTodo.setToggleGroup(grupo);
            rbMes.setSelected(true);

            ComboBox<String> cmbMes = new ComboBox<>(FXCollections.observableArrayList(MESES));
            LocalDate hoy = LocalDate.now();
            cmbMes.getSelectionModel().select(hoy.getMonthValue() - 1);
            TextField txtAnio = new TextField(String.valueOf(hoy.getYear()));
            grupo.selectedToggleProperty().addListener((obs, antes, ahora) -> {
                    boolean pideMes = ahora != rbTodo;
                    cmbMes.setDisable(!pideMes);
                    txtAnio.setDisable(!pideMes);
            });

            Label lblNota = new Label("La primera lectura de cada máquina (la fila gris del periodo 1) nunca se borra.");
            lblNota.setWrapText(true);
            Label lblError = new Label();
            lblError.setStyle("-fx-text-fill: -danger;");

            VBox caja = new VBox(10, rbMes, rbDesde, rbTodo, new Label("Mes:"), cmbMes, new Label("Año:"), txtAnio,
                            lblNota, lblError);
            caja.setPadding(new Insets(20));
            caja.setPrefWidth(440);

            ButtonType btnContinuar = new ButtonType("Continuar", ButtonBar.ButtonData.OK_DONE);
            ButtonType btnCancelar = new ButtonType("Cancelar", ButtonBar.ButtonData.CANCEL_CLOSE);
            dialogo.getDialogPane().getButtonTypes().addAll(btnContinuar, btnCancelar);
            dialogo.getDialogPane().setContent(caja);
            aplicarEstilos(dialogo);

            LecturasBorradoService.Modo[] modo = new LecturasBorradoService.Modo[1];
            int[] anioMes = new int[2];
            Node okPaso1 = dialogo.getDialogPane().lookupButton(btnContinuar);
            okPaso1.addEventFilter(ActionEvent.ACTION, ev -> {
                    if (grupo.getSelectedToggle() == rbTodo) {
                            modo[0] = LecturasBorradoService.Modo.TODO;
                            return;
                    }
                    try {
                            int a = Integer.parseInt(txtAnio.getText().trim());
                            if (a < 2000 || a > 2100) {
                                    throw new NumberFormatException();
                            }
                            anioMes[0] = a;
                            anioMes[1] = cmbMes.getSelectionModel().getSelectedIndex() + 1;
                            modo[0] = grupo.getSelectedToggle() == rbMes ? LecturasBorradoService.Modo.MES
                                            : LecturasBorradoService.Modo.DESDE_MES;
                    } catch (NumberFormatException ex) {
                            ev.consume();
                            lblError.setText("Escribe un año válido (por ejemplo 2026).");
                    }
            });

            Optional<ButtonType> paso1 = dialogo.showAndWait();
            if (paso1.isEmpty() || paso1.get() != btnContinuar) {
                    return;
            }

            // 2) Cuántas se borrarían
            LecturasBorradoService.Seleccion seleccion = lecturasBorradoService.seleccionar(modo[0], anioMes[0],
                            anioMes[1]);
            if (seleccion.ids().isEmpty()) {
                    alerta(Alert.AlertType.INFORMATION, "Borrar lecturas", "No hay lecturas para borrar con ese criterio.");
                    return;
            }
            String que = switch (modo[0]) {
                    case MES -> MESES[anioMes[1] - 1] + " " + anioMes[0] + " (solo ese mes)";
                    case DESDE_MES -> "desde " + MESES[anioMes[1] - 1] + " " + anioMes[0] + " hasta el final";
                    case TODO -> "todas las fechas";
            };

            // 3) Confirmar escribiendo BORRAR
            Dialog<ButtonType> conf = new Dialog<>();
            conf.setTitle("Confirmar borrado");
            conf.setHeaderText("Se borrarán " + seleccion.ids().size() + " lectura(s) de " + seleccion.maquinas()
                            + " máquina(s)");
            if (ventana() != null) {
                    conf.initOwner(ventana());
            }
            Label detalle = new Label("Rango: " + que + ".\n\nLas máquinas y su primera lectura se conservan.\n"
                            + "Antes de borrar se guarda una copia de tus datos.\n"
                            + "Esto no se puede deshacer desde el programa.");
            detalle.setWrapText(true);
            TextField txtConfirmar = new TextField();
            txtConfirmar.setPromptText("Escribe BORRAR");
            Label lblErrorConf = new Label();
            lblErrorConf.setStyle("-fx-text-fill: -danger;");
            VBox cajaConf = new VBox(10, detalle, new Label("Para continuar escribe BORRAR:"), txtConfirmar, lblErrorConf);
            cajaConf.setPadding(new Insets(20));
            cajaConf.setPrefWidth(440);

            ButtonType btnBorrar = new ButtonType("Borrar", ButtonBar.ButtonData.OK_DONE);
            ButtonType btnNo = new ButtonType("Cancelar", ButtonBar.ButtonData.CANCEL_CLOSE);
            conf.getDialogPane().getButtonTypes().addAll(btnBorrar, btnNo);
            conf.getDialogPane().setContent(cajaConf);
            aplicarEstilos(conf);
            Node okPaso3 = conf.getDialogPane().lookupButton(btnBorrar);
            okPaso3.addEventFilter(ActionEvent.ACTION, ev -> {
                    if (!"BORRAR".equals(txtConfirmar.getText().trim())) {
                            ev.consume();
                            lblErrorConf.setText("Escribe la palabra BORRAR en mayúsculas.");
                    }
            });

            Optional<ButtonType> paso3 = conf.showAndWait();
            if (paso3.isEmpty() || paso3.get() != btnBorrar) {
                    log.info("Borrado de lecturas cancelado por el usuario");
                    return;
            }

            // 4) Copia de seguridad y borrado
            Path respaldo = carpetaRespaldos()
                            .resolve("antes-borrar-lecturas_" + LocalDateTime.now().format(FECHA_ARCHIVO) + ".db");
            try {
                    Files.createDirectories(carpetaRespaldos());
                    copiarBaseConsistente(respaldo);
            } catch (Exception e) {
                    log.error("No se pudo guardar la copia previa a borrar lecturas", e);
                    alerta(Alert.AlertType.ERROR, "No se borró nada",
                                    "No se pudo guardar la copia de seguridad previa. Motivo: " + CodigoError.texto(e));
                    return;
            }

            try {
                    int borradas = lecturasBorradoService.borrar(seleccion, "Rango: " + que);
                    alerta(Alert.AlertType.INFORMATION, "Lecturas borradas", "Lecturas borradas: " + borradas
                                    + "\n\nCopia guardada antes de borrar:\n" + respaldo);
            } catch (Exception e) {
                    log.error("No se pudieron borrar las lecturas", e);
                    alerta(Alert.AlertType.ERROR, "No se pudo borrar", "Motivo: " + CodigoError.texto(e)
                                    + "\n\nLa copia previa quedó en:\n" + respaldo);
            }
    }

	// ==================== AUXILIARES ====================

	private Window ventana() {
		return lblCarpeta.getScene() == null ? null : lblCarpeta.getScene().getWindow();
	}

	private void alerta(Alert.AlertType tipo, String titulo, String mensaje) {
		Alert a = new Alert(tipo);
		a.setTitle(titulo);
		a.setHeaderText(null);
		a.setContentText(mensaje);
		aplicarEstilos(a);
		a.showAndWait();
	}

	private void aplicarEstilos(Dialog<?> a) {
		try {
			a.getDialogPane().getStylesheets().add(getClass().getResource("/css/styles.css").toExternalForm());
		} catch (Exception ignorada) {
			// sin estilos, el diálogo funciona igual
			log.debug("No se pudieron aplicar los estilos al diálogo");
		}
	}
}
