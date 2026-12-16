package com.misgastos.controller;

import com.misgastos.diagnostico.CodigoError;
import com.misgastos.util.AvisoExportacion;
import com.misgastos.util.NombreArchivo;
import com.misgastos.util.ColoresTurno;
import com.misgastos.service.CalendarioExportService;
import javafx.scene.control.ButtonBar;
import com.misgastos.model.Empleado;
import com.misgastos.model.Programacion;
import com.misgastos.model.Turno;
import com.misgastos.service.EmpleadoService;
import com.misgastos.service.ProgramacionService;
import com.misgastos.service.ProgramacionService.Asignacion;
import com.misgastos.service.ProgramacionService.Aviso;
import com.misgastos.service.ProgramacionService.DiaProgramado;
import com.misgastos.service.TurnoService;
import com.misgastos.service.TurnosBorradoService;

import javafx.fxml.FXML;
import com.misgastos.service.TurnosImportService;
import com.misgastos.service.TurnosRespaldoService;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ChoiceDialog;
import javafx.scene.control.Label;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.RowConstraints;
import javafx.scene.control.OverrunStyle;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Circle;
import javafx.scene.text.Text;
import javafx.scene.text.TextFlow;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Modality;
import javafx.stage.Stage;
import org.springframework.context.ApplicationContext;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.Locale;
import com.misgastos.model.Novedad;
import com.misgastos.model.TipoNovedad;
import com.misgastos.service.NovedadService;
import com.misgastos.service.TurnosExportService;
import javafx.stage.FileChooser;
import java.io.File;
import java.util.stream.Collectors;
import com.misgastos.util.Formatos;
import com.misgastos.util.Avisos;
import javafx.scene.Cursor;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Dialog;
import javafx.scene.control.MenuItem;

/** Calendario mensual de turnos (solo lectura). Es la pestaña "Calendario" de la pantalla Turnos. */
@Slf4j
@Component
public class CalendarioTurnosController {

    /** Etiqueta del medio turno (½), la misma que usa el modal de turnos. */
    private static final String ETIQUETA_MEDIO = "\u00BD";
    private static final Locale ES = new Locale("es", "CO");
    private static final String[] NOMBRES_DIA = {"LUN", "MAR", "MIÉ", "JUE", "VIE", "SÁB", "DOM"};

    // Colores {fondo, texto}
    private static final String[] AZUL = ColoresTurno.AZUL;
    private static final String TEXTO_GRIS = "#5B6378";
    private static final String ROJO = "#BE123C";

    @FXML private Label lblMes;
    @FXML private HBox boxResumen;
    @FXML private HBox boxLeyenda;
    @FXML private GridPane gridMes;

    @Autowired
    private ProgramacionService programacionService;

    @Autowired
    private EmpleadoService empleadoService;

    @Autowired
    private TurnoService turnoService;
    
    @Autowired
    private ApplicationContext springContext;

    private YearMonth mes = YearMonth.now();

    /** Algún turno activo lleva refuerzo de recaudo: se marcan los días 1 y 16 (domingo → lunes). */
    private boolean hayRefuerzoRecaudo;

    private Map<LocalDate, List<Novedad>> novedadesPorDia = new HashMap<>();
    /** Dobles turnos del mes («fecha|empleadoId», DEC-042) y los dos turnos que cubren. */
    private Set<String> doblesMes = Set.of();
    private List<Turno> turnosDoble = List.of();

    @Autowired
    private NovedadService novedadService;
    
    @Autowired
    private CalendarioExportService calendarioExportService;

    @Autowired
    private TurnosExportService turnosExportService;
    
    @Autowired
    private TurnosImportService turnosImportService;
    
    @Autowired
    private TurnosRespaldoService turnosRespaldoService;
    
    @Autowired
    private TurnosBorradoService turnosBorradoService;
    
    @FXML
    public void initialize() {
        log.debug("Inicializando calendario de turnos");
        configurarColumnasDelMes();
        irAlMesActual();
    }

    private void configurarColumnasDelMes() {
        gridMes.getColumnConstraints().clear();
        for (int i = 0; i < 7; i++) {
            ColumnConstraints columna = new ColumnConstraints();
            columna.setPercentWidth(100.0 / 7);
            columna.setHgrow(Priority.ALWAYS);
            gridMes.getColumnConstraints().add(columna);
        }
    }

    private void irAlMesActual() {
        mes = YearMonth.now();
        cargar();
    }

    
    public void handleAnterior() {
        mes = mes.minusMonths(1);
        cargar();
    }

    
    public void handleSiguiente() {
        mes = mes.plusMonths(1);
        cargar();
    }

    
    public  void handleEsteMes() {
        mes = YearMonth.now();
        cargar();
    }

    
    public  void handleActualizar() {
        cargar();
    }
    
    /** Abre el ingreso de la semana: la de hoy si se ve el mes actual, o la primera del mes que se ve. */
    @FXML
    public  void handleIngresarSemana() {
        LocalDate base = mes.equals(YearMonth.now()) ? LocalDate.now() : mes.atDay(1);
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/modal-semana.fxml"));
            loader.setControllerFactory(springContext::getBean);
            Parent root = loader.load();

            ModalSemanaController controller = loader.getController();
            controller.setSemana(base);

            Stage stage = new Stage();
            stage.setTitle("Ingresar semana");
            stage.initModality(Modality.APPLICATION_MODAL);
            stage.setScene(new Scene(root));
            stage.getScene().getStylesheets().add(getClass().getResource("/css/styles.css").toExternalForm());
            stage.showAndWait();
            cargar();
        } catch (Exception e) {
            log.error("No se pudo abrir el ingreso de la semana", e);
            Alert alert = new Alert(Alert.AlertType.ERROR,
                    CodigoError.texto(e));
            alert.setTitle("Error al abrir la ventana");
            alert.setHeaderText(null);
            alert.showAndWait();
        }
    }
    
    /**
     * Exporta a Excel los turnos del mes que se ve en el calendario (hoja "Turnos" y hoja "Configuracion").
     * Solo lee: no cambia ningún dato.
     */
    /**
     * Botón Exportar del calendario: pregunta el formato. Excel exporta la tabla del mes;
     * PDF guarda el calendario tal como se ve en pantalla. Ninguno cambia datos.
     */
    public void handleExportar() {
        ButtonType excel = new ButtonType("Excel");
        ButtonType pdf = new ButtonType("PDF (como se ve)");
        ButtonType cancelar = new ButtonType("Cancelar", ButtonBar.ButtonData.CANCEL_CLOSE);
        Alert formato = new Alert(Alert.AlertType.CONFIRMATION,
                "¿En qué formato quieres exportar el calendario del mes?", excel, pdf, cancelar);
        formato.setTitle("Exportar calendario");
        formato.setHeaderText(null);
        Optional<ButtonType> r = formato.showAndWait();
        if (r.isEmpty() || r.get() == cancelar) {
            return;
        }
        if (r.get() == pdf) {
            exportarPdf();
        } else {
            exportarExcel();
        }
    }

    /** Guarda el calendario del mes en PDF, con el estilo del comprobante de nómina (blanco y negro). */
    private void exportarPdf() {
        String nombreMes = mes.getMonth().getDisplayName(TextStyle.FULL, ES);
        nombreMes = Character.toUpperCase(nombreMes.charAt(0)) + nombreMes.substring(1);
        try {
            File archivo = NombreArchivo.elegir(gridMes.getScene().getWindow(), "Exportar calendario a PDF",
                    NombreArchivo.armar("Calendario de turnos", NombreArchivo.mesAnio(mes)), "pdf");
            if (archivo == null) {
                log.debug("Exportar calendario a PDF cancelado por el usuario");
                return;
            }
            if (!calendarioExportService.exportarPdf(mes, archivo)) {
                avisoExportacion(Alert.AlertType.INFORMATION, "Exportar calendario",
                        "No hay turnos guardados en " + nombreMes + " " + mes.getYear() + " para exportar.");
                return;
            }
            AvisoExportacion.mostrar(gridMes.getScene().getWindow(), "Calendario exportado",
                    "Calendario de turnos  ·  PDF  ·  " + NombreArchivo.mesAnio(mes), archivo);
        } catch (Exception e) {
            log.error("No se pudo exportar el calendario a PDF", e);
            avisoExportacion(Alert.AlertType.ERROR, "No se pudo exportar",
                    "Revisa que el archivo no esté abierto en otro programa.\n\n"
                            + CodigoError.texto(e));
        }
    }

    private void exportarExcel() {
        String nombreMes = mes.getMonth().getDisplayName(TextStyle.FULL, ES);
        nombreMes = Character.toUpperCase(nombreMes.charAt(0)) + nombreMes.substring(1);
        try {
            TurnosExportService.Tabla tabla = turnosExportService.tabla(mes);
            if (tabla.vacia()) {
                log.info("Exportar turnos: el mes no tiene turnos guardados");
                avisoExportacion(Alert.AlertType.INFORMATION, "Exportar turnos",
                        "No hay turnos guardados en " + nombreMes + " " + mes.getYear() + " para exportar.");
                return;
            }

            File archivo = NombreArchivo.elegir(gridMes.getScene().getWindow(), "Exportar turnos a Excel",
                    NombreArchivo.armar("Turnos", NombreArchivo.mesAnio(mes)), "xlsx");
            if (archivo == null) {
                log.debug("Exportar turnos cancelado por el usuario");
                return;
            }

            turnosExportService.guardar(tabla, archivo);
            AvisoExportacion.mostrar(gridMes.getScene().getWindow(), "Turnos exportados",
                    NombreArchivo.mesAnio(mes) + "  ·  Excel  ·  " + tabla.fechas().size() + " días y "
                            + tabla.empleados().size() + " empleado(s)", archivo);
        } catch (Exception e) {
            log.error("No se pudieron exportar los turnos a Excel", e);
            avisoExportacion(Alert.AlertType.ERROR, "No se pudo exportar",
                    "Revisa que el archivo no esté abierto en otro programa.\n\n"
                            + CodigoError.texto(e));
        }
    }

    private void avisoExportacion(Alert.AlertType tipo, String titulo, String mensaje) {
        Avisos.mostrar(tipo, titulo, mensaje);
    }
    
    /**
     * Importa turnos desde Excel: lee, pide resolver columnas dudosas, muestra la vista previa y, solo si
     * confirmas, guarda un respaldo (.db y Excel del mes) y aplica todo en una transacción.
     */
    public void handleImportar() {
        try {
            FileChooser selector = new FileChooser();
            selector.setTitle("Importar turnos desde Excel");
            selector.getExtensionFilters().add(new FileChooser.ExtensionFilter("Excel (*.xlsx)", "*.xlsx"));
            File archivo = selector.showOpenDialog(gridMes.getScene().getWindow());
            if (archivo == null) {
                log.debug("Importar turnos cancelado al elegir archivo");
                return;
            }

            Map<String, Long> manual = new HashMap<>();
            TurnosImportService.Analisis analisis = turnosImportService.analizar(archivo, manual);
            if (analisis.mes() == null) {
                avisoExportacion(Alert.AlertType.INFORMATION, "Importar turnos",
                        "El archivo no tiene filas con una fecha válida en la columna A.");
                return;
            }

            if (!analisis.sinResolver().isEmpty()) {
                Map<String, Long> porNombre = new LinkedHashMap<>();
                turnosImportService.empleados().forEach(e -> porNombre.put(e.getNombre(), e.getId()));
                final String OMITIR = "(Omitir esta columna)";
                for (String enc : analisis.sinResolver()) {
                    List<String> opciones = new ArrayList<>(porNombre.keySet());
                    opciones.add(OMITIR);
                    ChoiceDialog<String> d = new ChoiceDialog<>(opciones.get(0), opciones);
                    d.setTitle("Importar turnos");
                    d.setHeaderText("La columna «" + enc + "» no coincide con ningún empleado.");
                    d.setContentText("¿A quién corresponde?");
                    Optional<String> elegido = d.showAndWait();
                    if (elegido.isEmpty()) {
                        log.info("Importar turnos cancelado al resolver la columna {}", enc);
                        return;
                    }
                    if (!OMITIR.equals(elegido.get())) {
                        manual.put(enc, porNombre.get(elegido.get()));
                    }
                }
                if (!manual.isEmpty()) {
                    analisis = turnosImportService.analizar(archivo, manual);
                }
            }

            Optional<ImportarTurnosDialogo.Seleccion> sel = ImportarTurnosDialogo
                    .mostrar(gridMes.getScene().getWindow(), analisis);
            if (sel.isEmpty()) {
                log.info("Importar turnos cancelado en la vista previa");
                return;
            }
            Set<String> marcadas = sel.get().marcadas();
            boolean proteger = sel.get().proteger();
            int n = TurnosImportService.aplicables(analisis, marcadas, proteger).size();
            if (n == 0) {
                return;
            }
            if (n > TurnosImportService.UMBRAL_AVISO && !confirmarMuchasCeldas(n)) {
                log.info("Importar turnos cancelado en la confirmación de {} celdas", n);
                return;
            }

            TurnosRespaldoService.Copia copia = turnosRespaldoService.crear(analisis.mes());
            TurnosImportService.Resultado r = turnosImportService.aplicar(analisis, marcadas, proteger);

            StringBuilder msg = new StringBuilder();
            msg.append("Celdas aplicadas: ").append(r.celdasAplicadas()).append(" en ").append(r.semanas())
                    .append(" semana(s).\nCambios guardados: ").append(r.cambios()).append('\n');
            if (r.celdasProtegidas() > 0) {
                msg.append("Celdas protegidas (semana guardada): ").append(r.celdasProtegidas()).append('\n');
            }
            msg.append("\nRespaldo de la base: ").append(copia.base());
            if (copia.excel() != null) {
                msg.append("\nPara deshacer, importa: ").append(copia.excel());
            }
            avisoExportacion(Alert.AlertType.INFORMATION, "Turnos importados", msg.toString());
            cargar();
        } catch (Exception e) {
            log.error("No se pudieron importar los turnos", e);
            avisoExportacion(Alert.AlertType.ERROR, "No se importó nada",
                    "No se cambió ningún dato.\n\n" + CodigoError.texto(e));
        }
    }

    private boolean confirmarMuchasCeldas(int n) {
        ButtonType si = new ButtonType("Sí, aplicar", ButtonBar.ButtonData.OK_DONE);
        ButtonType no = new ButtonType("Cancelar", ButtonBar.ButtonData.CANCEL_CLOSE);
        Alert alert = new Alert(Alert.AlertType.WARNING, "", si, no);
        alert.setTitle("Muchos cambios");
        alert.setHeaderText(null);
        Label texto = new Label("Vas a cambiar " + n + " celdas de una vez.\n¿Seguro que quieres aplicarlas?");
        texto.setStyle("-fx-text-fill: -danger; -fx-font-weight: bold;");
        alert.getDialogPane().setContent(texto);
        return alert.showAndWait().filter(b -> b == si).isPresent();
    }

    /** Abre "Editar este día": turno, descanso o vacío de cada persona ese día; al guardar se redibuja. */
    private void abrirEditarDia(LocalDate dia) {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/modal-editar-dia.fxml"));
            loader.setControllerFactory(springContext::getBean);
            Parent root = loader.load();

            ModalEditarDiaController controller = loader.getController();
            controller.setDia(dia);
            controller.setOnGuardarCallback(this::cargar);

            Stage stage = new Stage();
            stage.setTitle("Editar este día");
            stage.initModality(Modality.APPLICATION_MODAL);
            stage.setScene(new Scene(root));
            stage.getScene().getStylesheets().add(getClass().getResource("/css/styles.css").toExternalForm());
            stage.showAndWait();
        } catch (Exception e) {
            log.error("No se pudo abrir editar este día", e);
            Alert alert = new Alert(Alert.AlertType.ERROR,
                    CodigoError.texto(e));
            alert.setTitle("Error al abrir la ventana");
            alert.setHeaderText(null);
            alert.showAndWait();
        }
    }

    /** Abre el modal "Editar un día" para una persona; al guardar se redibuja el calendario. */
    private void abrirModalDia(Programacion fila) {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/modal-dia.fxml"));
            loader.setControllerFactory(springContext::getBean);
            Parent root = loader.load();

            ModalDiaController controller = loader.getController();
            controller.setProgramacion(fila);
            controller.setOnGuardarCallback(this::cargar);

            Stage stage = new Stage();
            stage.setTitle("Editar un día");
            stage.initModality(Modality.APPLICATION_MODAL);
            stage.setScene(new Scene(root));
            stage.setResizable(false);
            stage.getScene().getStylesheets().add(getClass().getResource("/css/styles.css").toExternalForm());
            stage.showAndWait();
        } catch (Exception e) {
            log.error("No se pudo abrir el modal de editar un día", e);
            Alert alert = new Alert(Alert.AlertType.ERROR,
                    CodigoError.texto(e));
            alert.setTitle("Error al abrir la ventana");
            alert.setHeaderText(null);
            alert.showAndWait();
        }
    }
    
    private void cargar() {
        try {
            List<Turno> turnos = turnoService.listarTodos();
            hayRefuerzoRecaudo = turnos.stream().anyMatch(t -> t.isActivo() && t.isRefuerzoRecaudo());
            Map<Long, String[]> colores = coloresPorTurno(turnos);

            LocalDate primero = mes.atDay(1);
            LocalDate ultimo = mes.atEndOfMonth();
            // Se leen las semanas completas (de lunes a domingo) que toca el mes
            LocalDate desde = ProgramacionService.lunesDe(primero);
            LocalDate hasta = ProgramacionService.lunesDe(ultimo).plusDays(6);
            List<DiaProgramado> dias = programacionService.leerRango(desde, hasta);
            Map<LocalDate, List<String>> avisos = avisosPorDia(dias, primero, ultimo);
            turnosDoble = programacionService.turnosDelDoble();
            doblesMes = programacionService.clavesDobleTurno(primero, ultimo);

            cargarNovedades(primero, ultimo);
            
            lblMes.setText(nombreMes());
            dibujarResumen(dias, turnos, primero, ultimo);
            dibujarLeyenda(turnos, colores);
            dibujarCuadricula(dias, colores, avisos, primero, ultimo);
            log.debug("Calendario cargado: {}", mes);
        } catch (Exception e) {
            log.error("No se pudo cargar el calendario", e);
            Alert alert = new Alert(Alert.AlertType.ERROR,
                    CodigoError.texto(e));
            alert.setTitle("Error al cargar el calendario");
            alert.setHeaderText(null);
            alert.showAndWait();
        }
    }

    /** Turno completo 1 = azul, el 2 = verde, otros = morado, medio turno = naranja. */
    private Map<Long, String[]> coloresPorTurno(List<Turno> turnos) {
        return ColoresTurno.porTurno(turnos, ETIQUETA_MEDIO);
    }

    /**
     * Avisos de cobertura por día, solo de las semanas que tienen algo programado (un mes sin
     * programar no se llena de avisos) y solo de los días del mes que se muestra.
     */
    private Map<LocalDate, List<String>> avisosPorDia(List<DiaProgramado> dias,
                                                      LocalDate primero, LocalDate ultimo) {
        Map<LocalDate, List<String>> resultado = new HashMap<>();
        
        boolean mesConDatos = dias.stream()
                .filter(d -> !d.fecha().isBefore(primero) && !d.fecha().isAfter(ultimo))
                .anyMatch(d -> !d.trabajan().isEmpty() || !d.descansan().isEmpty());
        if (!mesConDatos) {
            return resultado;
        }
        
        for (int i = 0; i + 7 <= dias.size(); i += 7) {
            List<DiaProgramado> semana = dias.subList(i, i + 7);
            boolean hayDatos = semana.stream()
                    .anyMatch(d -> !d.trabajan().isEmpty() || !d.descansan().isEmpty());
            if (!hayDatos) {
                continue;
            }
            List<Asignacion> celdas = new ArrayList<>();
            for (DiaProgramado d : semana) {
                for (Programacion p : d.trabajan()) {
                    celdas.add(new Asignacion(d.fecha(), p.getEmpleado().getId(), p.getTurno().getId()));
                }
                for (Empleado e : d.descansan()) {
                    celdas.add(new Asignacion(d.fecha(), e.getId(), null));
                }
            }
            for (Aviso a : programacionService.avisos(semana.get(0).fecha(), celdas)) {
                if (!a.fecha().isBefore(primero) && !a.fecha().isAfter(ultimo)) {
                    resultado.computeIfAbsent(a.fecha(), k -> new ArrayList<>()).add(a.mensaje());
                }
            }
        }
        return resultado;
    }

    private void dibujarResumen(List<DiaProgramado> dias, List<Turno> turnos,
                                LocalDate primero, LocalDate ultimo) {
        LocalDate hoy = LocalDate.now();
        long vigentes = empleadoService.listarTodos().stream().filter(e -> e.vigenteEn(hoy)).count();
        long completos = turnos.stream()
                .filter(t -> t.isActivo() && !ETIQUETA_MEDIO.equals(t.getEtiqueta()))
                .count();
        long medios = dias.stream()
                .filter(d -> !d.fecha().isBefore(primero) && !d.fecha().isAfter(ultimo))
                .flatMap(d -> d.trabajan().stream())
                .filter(p -> ETIQUETA_MEDIO.equals(p.getTurno().getEtiqueta()))
                .count();
        boxResumen.getChildren().setAll(
                chip("Empleados", String.valueOf(vigentes)),
                chip("Turnos por día", String.valueOf(completos)),
                chip("Medios turnos al mes", String.valueOf(medios)));
    }

    private HBox chip(String titulo, String valor) {
        Label caption = new Label(titulo);
        caption.setStyle("-fx-text-fill: " + TEXTO_GRIS + "; -fx-font-size: 12px;");
        Label numero = new Label(valor);
        numero.setStyle("-fx-text-fill: #1F2437; -fx-font-size: 15px; -fx-font-weight: bold;");
        HBox caja = new HBox(8, caption, numero);
        caja.setAlignment(Pos.CENTER_LEFT);
        caja.setStyle("-fx-background-color: white; -fx-border-color: #E3E6F0; -fx-border-radius: 10; "
                + "-fx-background-radius: 10; -fx-padding: 4 10;");
        return caja;
    }

    private void dibujarLeyenda(List<Turno> turnos, Map<Long, String[]> colores) {
        boxLeyenda.getChildren().clear();
        for (Turno t : turnos) {
            if (t.isActivo()) {
                boxLeyenda.getChildren().add(itemLeyenda(colores.get(t.getId())[1], t.getNombre()));
            }
        }
        boxLeyenda.getChildren().add(itemLeyenda(ROJO, "Domingo o festivo"));

        Label negrita = new Label("Negrita");
        negrita.setStyle("-fx-font-weight: bold; -fx-font-size: 12px;");
        Label explicacion = new Label("= encargada");
        explicacion.setStyle("-fx-text-fill: " + TEXTO_GRIS + "; -fx-font-size: 12px;");
        HBox encargada = new HBox(3, negrita, explicacion);
        encargada.setAlignment(Pos.CENTER_LEFT);
        boxLeyenda.getChildren().add(encargada);
    }

    private HBox itemLeyenda(String color, String texto) {
        Circle punto = new Circle(5);
        punto.setStyle("-fx-fill: " + color + ";");
        Label etiqueta = new Label(texto);
        etiqueta.setStyle("-fx-text-fill: " + TEXTO_GRIS + "; -fx-font-size: 12px;");
        HBox item = new HBox(5, punto, etiqueta);
        item.setAlignment(Pos.CENTER_LEFT);
        return item;
    }

    private void dibujarCuadricula(List<DiaProgramado> dias, Map<Long, String[]> colores,
                                   Map<LocalDate, List<String>> avisos,
                                   LocalDate primero, LocalDate ultimo) {
        gridMes.getChildren().clear();
        gridMes.getColumnConstraints().clear();
        gridMes.getRowConstraints().clear();
        for (int c = 0; c < 7; c++) {
            ColumnConstraints col = new ColumnConstraints();
            col.setPercentWidth(100.0 / 7);
            col.setHgrow(Priority.ALWAYS);
            gridMes.getColumnConstraints().add(col);
        }
        RowConstraints filaEncabezado = new RowConstraints();
        filaEncabezado.setMinHeight(18);
        filaEncabezado.setVgrow(Priority.NEVER);
        gridMes.getRowConstraints().add(filaEncabezado);
        for (int s = 0; s < dias.size() / 7; s++) {
            RowConstraints semana = new RowConstraints();
            // Minimo bajo para que 6 semanas quepan sin desplazarse; crecen si hay espacio.
            // La altura preferida sale del contenido: una franja de tres nombres ocupa dos
            // líneas y la semana debe crecer para que el turno siguiente no quede cortado.
            semana.setMinHeight(60);
            semana.setVgrow(Priority.ALWAYS);
            gridMes.getRowConstraints().add(semana);
        }
        for (int c = 0; c < 7; c++) {
            Label encabezado = new Label(NOMBRES_DIA[c]);
            encabezado.setMaxWidth(Double.MAX_VALUE);
            encabezado.setAlignment(Pos.CENTER);
            encabezado.setStyle("-fx-text-fill: " + TEXTO_GRIS + "; -fx-font-size: 12px; -fx-font-weight: bold;");
            gridMes.add(encabezado, c, 0);
        }
        for (int i = 0; i < dias.size(); i++) {
            DiaProgramado dia = dias.get(i);
            boolean delMes = !dia.fecha().isBefore(primero) && !dia.fecha().isAfter(ultimo);
            Node tarjeta = delMes
                    ? tarjetaDia(dia, colores, avisos.get(dia.fecha()))
                    : tarjetaVacia();
            gridMes.add(tarjeta, i % 7, 1 + i / 7);
        }
    }

    /** Casilla de un día que no es del mes (gris con borde punteado). */
    private Node tarjetaVacia() {
        VBox tarjeta = new VBox();
        tarjeta.setMinHeight(50);
        tarjeta.setStyle("-fx-background-color: #EFF0F6; -fx-border-color: #D9DCE8; "
                + "-fx-border-style: dashed; -fx-border-radius: 10; -fx-background-radius: 10;");
        return tarjeta;
    }

    private Node tarjetaDia(DiaProgramado dia, Map<Long, String[]> colores, List<String> avisosDelDia) {
        boolean especial = dia.esDomingoOFestivo();
        VBox tarjeta = new VBox(1);
        tarjeta.setMinHeight(50);
        tarjeta.setPadding(new Insets(3, 6, 3, 6));
        tarjeta.setStyle("-fx-background-color: " + (especial ? "#FFF6F8" : "white") + "; "
                + "-fx-border-color: " + (especial ? "#F5C2CE" : "#E3E6F0") + "; "
                + "-fx-border-radius: 10; -fx-background-radius: 10;");

        Label numero = new Label(String.valueOf(dia.fecha().getDayOfMonth()));
        numero.setStyle("-fx-font-size: 12px; -fx-font-weight: bold; -fx-text-fill: "
                + (especial ? ROJO : "#3A4056") + ";");
        // El número nunca se acorta a «…»: si falta espacio, se acortan los descansos
        numero.setMinWidth(Region.USE_PREF_SIZE);
        HBox cabecera = new HBox(numero);
        cabecera.setAlignment(Pos.CENTER_LEFT);
        boolean recaudo = hayRefuerzoRecaudo && ProgramacionService.esDiaRecaudo(dia.fecha());
        if (recaudo) {
            Label marca = new Label("Recaudo");
            marca.setStyle("-fx-font-size: 10px; -fx-font-weight: bold; -fx-text-fill: #0B6B5C; "
                    + "-fx-background-color: #D5F1EB; -fx-background-radius: 6; -fx-padding: 0 4;");
            cabecera.setSpacing(6);
            cabecera.getChildren().add(marca);
        }
        if (avisosDelDia != null && !avisosDelDia.isEmpty()) {
            Region relleno = new Region();
            HBox.setHgrow(relleno, Priority.ALWAYS);
            Label aviso = new Label("⚠");
            aviso.setStyle("-fx-font-size: 13px; -fx-text-fill: -warning; -fx-padding: 0 0 0 4;");
            aviso.setMinWidth(Region.USE_PREF_SIZE);
            cabecera.getChildren().addAll(relleno, aviso);
        }
        tarjeta.getChildren().add(cabecera);

        // Una franja por turno. El repositorio ya los entrega por turno y posición (encargada primero)
        Map<Long, List<Programacion>> porTurno = new LinkedHashMap<>();
        for (Programacion p : dia.trabajan()) {
            porTurno.computeIfAbsent(p.getTurno().getId(), k -> new ArrayList<>()).add(p);
            // Quien dobla aparece también en el segundo turno, con la marca ×2
            if (esDoble(p)) {
                porTurno.computeIfAbsent(turnosDoble.get(1).getId(), k -> new ArrayList<>()).add(p);
            }
        }
        for (Map.Entry<Long, List<Programacion>> e : porTurno.entrySet()) {
            String[] color = colores.getOrDefault(e.getKey(), AZUL);
            boolean esMedio = ETIQUETA_MEDIO.equals(e.getValue().get(0).getTurno().getEtiqueta());
            if (esMedio) {
                // El medio turno va en la línea del número para que la celda no crezca
                cabecera.setSpacing(6);
                cabecera.getChildren().add(1, franja(e.getValue(), color));
            } else {
                tarjeta.getChildren().add(franja(e.getValue(), color));
            }
        }

        if (!dia.descansan().isEmpty()) {
            String nombres = dia.descansan().stream()
                    .map(e -> primerNombre(e.getNombre()))
                    .collect(Collectors.joining(", "));
            Label descanso = new Label("Des. " + nombres);
            
            descanso.setStyle("-fx-text-fill: " + TEXTO_GRIS + "; -fx-font-size: 11px; -fx-padding: 0 0 0 8;");
            // Con varios nombres se acorta con «…» sin pisar el aviso; la lista completa va en la ayuda del día
            descanso.setMinWidth(0);
            descanso.setTextOverrun(OverrunStyle.ELLIPSIS);
            cabecera.getChildren().add(1, descanso);
        }
        

        // Novedades del día: máximo 2 líneas cortas y "+N más"
        List<Novedad> novedadesDia = novedadesPorDia.getOrDefault(dia.fecha(), List.of());
        int maxLineas = 2;
        for (int k = 0; k < novedadesDia.size() && k < maxLineas; k++) {
            Label l = new Label(textoCorto(novedadesDia.get(k)));
            l.setStyle("-fx-text-fill: -warning; -fx-font-size: 10px; -fx-padding: 0 0 0 2;");
            tarjeta.getChildren().add(l);
        }
        if (novedadesDia.size() > maxLineas) {
            Label mas = new Label("+" + (novedadesDia.size() - maxLineas) + " más");
            mas.setStyle("-fx-text-fill: " + TEXTO_GRIS + "; -fx-font-size: 10px; -fx-padding: 0 0 0 2;");
            tarjeta.getChildren().add(mas);
        }

        List<String> lineas = new ArrayList<>();
        if (dia.descansan().size() > 1) {
            lineas.add("Descansan: " + dia.descansan().stream().map(e -> primerNombre(e.getNombre()))
                    .collect(Collectors.joining(", ")));
        }
        if (dia.esFestivo()) {
            lineas.add("Festivo: " + dia.nombreFestivo());
        }
        if (recaudo) {
            lineas.add("Día de recaudo: una encargada más en el turno con refuerzo");
        }
        if (avisosDelDia != null) {
            for (String a : avisosDelDia) {
                lineas.add("⚠ " + a);
            }
        }
        for (Novedad n : novedadesDia) {
            lineas.add("• " + novedadService.texto(n));
        }
        if (!lineas.isEmpty()) {
            Tooltip.install(tarjeta, new Tooltip(String.join("\n", lineas)));
        }
        // Clic derecho en el día: cambiar quién trabaja, descansa o queda sin asignar ese día
        MenuItem editarDia = new MenuItem("Editar este día");
        editarDia.setOnAction(ev -> abrirEditarDia(dia.fecha()));
        ContextMenu menuTarjeta = new ContextMenu(editarDia);
        tarjeta.setOnContextMenuRequested(ev -> {
            menuTarjeta.show(tarjeta, ev.getScreenX(), ev.getScreenY());
            ev.consume();
        });
        return tarjeta;
    }

    /** Franja de un turno: "Katherine · Marisella", con la encargada en negrita. */
    private Node franja(List<Programacion> grupo, String[] color) {
        TextFlow flujo = new TextFlow();
        flujo.setStyle("-fx-background-color: " + color[0] + "; -fx-background-radius: 6; -fx-padding: 1 5;");

        if (ETIQUETA_MEDIO.equals(grupo.get(0).getTurno().getEtiqueta())) {
            flujo.getChildren().add(texto(ETIQUETA_MEDIO + " ", color[1], false));
        }
        for (int i = 0; i < grupo.size(); i++) {
            if (i > 0) {
                flujo.getChildren().add(texto(" · ", color[1], false));
            }
            Empleado empleado = grupo.get(i).getEmpleado();
            final Programacion fila = grupo.get(i);
            Text nombre = texto(primerNombre(empleado.getNombre()), color[1], empleado.isEsEncargada());
            nombre.setCursor(Cursor.HAND);
            Tooltip.install(nombre, new Tooltip(fila.getHoraEntrada() + " - " + fila.getHoraSalida()
                    + "\nDoble clic: editar las horas. Clic derecho: más opciones"));
            MenuItem editarHoras = new MenuItem("Editar horas");
            editarHoras.setOnAction(ev -> abrirModalDia(fila));
            MenuItem editarDiaNombre = new MenuItem("Editar este día");
            editarDiaNombre.setOnAction(ev -> abrirEditarDia(fila.getFecha()));
            ContextMenu menuDia = new ContextMenu(editarHoras,
                    editarDiaNombre);
            nombre.setOnContextMenuRequested(ev -> {
                menuDia.show(nombre, ev.getScreenX(), ev.getScreenY());
                ev.consume();
            });
            nombre.setOnMouseClicked(ev -> {
                if (ev.getClickCount() == 2) {
                    abrirModalDia(fila);
                }
            });
            flujo.getChildren().add(nombre);
            if (esDoble(fila)) {
                Text marca = texto(" ×2", color[1], true);
                Tooltip.install(marca, new Tooltip("Doble turno: " + fila.getHoraEntrada() + " - " + fila.getHoraSalida()));
                flujo.getChildren().add(marca);
            }
        }
        return flujo;
    }

    private boolean esDoble(Programacion p) {
        return turnosDoble.size() == 2 && doblesMes.contains(p.getFecha() + "|" + p.getEmpleado().getId());
    }

    private Text texto(String contenido, String color, boolean negrita) {
        Text t = new Text(contenido);
        t.setStyle("-fx-font-size: 11px; -fx-fill: " + color + ";" + (negrita ? " -fx-font-weight: bold;" : ""));
        return t;
    }

    /** Solo el primer nombre, con la primera letra en mayúscula: "KATHERINE LÓPEZ" pasa a "Katherine". */
    private String primerNombre(String nombre) {
        String limpio = nombre == null ? "" : nombre.trim();
        if (limpio.isEmpty()) {
            return "?";
        }
        String primero = limpio.split("\\s+")[0];
        return primero.substring(0, 1).toUpperCase(ES) + primero.substring(1).toLowerCase(ES);
    }

    private String nombreMes() {
        String nombre = mes.getMonth().getDisplayName(TextStyle.FULL, ES);
        return nombre.substring(0, 1).toUpperCase(ES) + nombre.substring(1) + " " + mes.getYear();
    }
    

    /** Llena el mapa día → novedades que cubren ese día, solo con los días del mes mostrado. */
    private void cargarNovedades(LocalDate primero, LocalDate ultimo) {
        novedadesPorDia = new HashMap<>();
        for (Novedad n : novedadService.listarEntre(primero, ultimo)) {
            LocalDate ini = n.getFechaDesde().isBefore(primero) ? primero : n.getFechaDesde();
            LocalDate fin = n.getFechaHasta().isAfter(ultimo) ? ultimo : n.getFechaHasta();
            ini.datesUntil(fin.plusDays(1)).forEach(
                    dia -> novedadesPorDia.computeIfAbsent(dia, k -> new ArrayList<>()).add(n));
        }
        log.debug("Novedades del calendario cargadas: {} días con novedad", novedadesPorDia.size());
    }

    /** Línea corta para la tarjeta: "Inc. Cristian", o "Cambio Cristian ↔ Iván". */
    private String textoCorto(Novedad n) {
        TipoNovedad tipo = TipoNovedad.deNombre(n.getTipo());
        String abreviatura;
        if (tipo == null) {
            abreviatura = "Nov.";
        } else {
            switch (tipo) {
                case INCAPACIDAD -> abreviatura = "Inc.";
                case INCAPACIDAD_LABORAL -> abreviatura = "Inc. lab.";
                case PERMISO -> abreviatura = "Perm.";
                case VACACIONES -> abreviatura = "Vac.";
                case FALTA -> abreviatura = "Falta";
                case CAMBIO_TURNO -> abreviatura = "Cambio";
                default -> abreviatura = "Nota";
            }
        }
        String texto = abreviatura + " " + primerNombre(n.getEmpleado().getNombre());
        if (n.getEmpleado2() != null) {
            texto += " ↔ " + primerNombre(n.getEmpleado2().getNombre());
        }
        return texto;
    }
    
    /** Borra la programación entre dos fechas, de un turno o de todos. Respalda antes. */
    @FXML
    public void handleBorrarRango() {
        try {
            DatePicker dpDesde = new DatePicker(mes.atDay(1));
            DatePicker dpHasta = new DatePicker(mes.atEndOfMonth());

            Map<String, Long> opciones = new LinkedHashMap<>();
            opciones.put("Todos (incluye descansos)", null);
            turnoService.listarTodos().forEach(t -> opciones.put(t.getNombre(), t.getId()));
            ComboBox<String> cbTurno = new ComboBox<>();
            cbTurno.getItems().addAll(opciones.keySet());

            GridPane form = new GridPane();
            form.setHgap(10);
            form.setVgap(10);
            form.addRow(0, new Label("Fecha inicio:"), dpDesde);
            form.addRow(1, new Label("Fecha fin:"), dpHasta);
            form.addRow(2, new Label("Turno:"), cbTurno);

            Dialog<ButtonType> dialogo = new Dialog<>();
            dialogo.setTitle("Borrar rango");
            dialogo.getDialogPane().setContent(form);
            dialogo.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
            if (dialogo.showAndWait().filter(b -> b == ButtonType.OK).isEmpty()) {
                return;
            }

            // Toma también las fechas escritas a mano sin presionar Enter
            LocalDate desde = dpDesde.getConverter().fromString(dpDesde.getEditor().getText());
            LocalDate hasta = dpHasta.getConverter().fromString(dpHasta.getEditor().getText());
            String turno = cbTurno.getValue();
            if (turno == null) {
                avisoExportacion(Alert.AlertType.WARNING, "Borrar rango", "Elige un turno o «Todos».");
                return;
            }
            Long turnoId = opciones.get(turno);

            var conteo = turnosBorradoService.contar(desde, hasta, turnoId);
            if (conteo.vacio()) {
                avisoExportacion(Alert.AlertType.INFORMATION, "Borrar rango", "No hay nada que borrar en ese rango.");
                return;
            }

            var formato = Formatos.FECHA;
            Alert confirmar = new Alert(Alert.AlertType.CONFIRMATION,
                    "Del " + desde.format(formato) + " al " + hasta.format(formato) + " (" + turno + ")\n\n"
                            + "Se borrarán " + conteo.turnos() + " turno(s) y " + conteo.descansos()
                            + " descanso(s). ¿Continuar?");
            confirmar.setTitle("Borrar rango");
            confirmar.setHeaderText(null);
            if (confirmar.showAndWait().filter(b -> b == ButtonType.OK).isEmpty()) {
                return;
            }

            TurnosRespaldoService.Copia copia = turnosRespaldoService.crear(YearMonth.from(desde));
            turnosBorradoService.borrar(desde, hasta, turnoId, turno);
            cargar();
            avisoExportacion(Alert.AlertType.INFORMATION, "Borrar rango",
                    "Listo.\n\nRespaldo de la base: " + copia.base());
        } catch (Exception e) {
            log.error("No se pudo borrar el rango", e);
            avisoExportacion(Alert.AlertType.ERROR, "No se pudo borrar",
                    CodigoError.texto(e));
        }
    }
    
}