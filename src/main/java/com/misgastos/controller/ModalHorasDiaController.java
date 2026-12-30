package com.misgastos.controller;

import com.misgastos.diagnostico.CodigoError;
import com.misgastos.model.Empleado;
import com.misgastos.service.HorasDiaService;
import com.misgastos.service.HorasDiaService.FilaDia;
import com.misgastos.service.HorasDiaService.Tarjeta;
import com.misgastos.util.ColoresTurno;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.function.ToIntFunction;
import java.util.stream.Collectors;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.Window;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.stereotype.Component;

/**
 * «Horas día por día» (DEC-043): la tarjeta de una persona en la quincena, como la de papel. Las sumas
 * son la fila de Horas por quincena. Solo lectura; el PDF se elige por personas.
 */
@Slf4j
@Component
public class ModalHorasDiaController {

    private static final String FONDO_DOMINGO = "#FDF2F8";

    @FXML private Label lblTitulo;
    @FXML private Label lblSubtitulo;
    @FXML private ComboBox<Tarjeta> cmbEmpleado;
    @FXML private HBox boxIndicadores;
    @FXML private TableView<FilaDia> tablaDias;
    @FXML private TableColumn<FilaDia, String> colDia;
    @FXML private TableColumn<FilaDia, String> colTurno;
    @FXML private TableColumn<FilaDia, String> colEntrada;
    @FXML private TableColumn<FilaDia, String> colSalida;
    @FXML private TableColumn<FilaDia, String> colHoras;
    @FXML private TableColumn<FilaDia, String> colRN;
    @FXML private TableColumn<FilaDia, String> colHED;
    @FXML private TableColumn<FilaDia, String> colHEN;
    @FXML private TableColumn<FilaDia, String> colHDF;
    @FXML private TableColumn<FilaDia, String> colHFN;
    @FXML private TableColumn<FilaDia, String> colNota;
    @FXML private Label lblTotales;
    @FXML private Label lblError;

    @Autowired
    private HorasDiaService horasDiaService;
    @Autowired
    private ApplicationContext springContext;

    private LocalDate desde;
    private LocalDate hasta;

    @FXML
    public void initialize() {
        configurarTabla();
        configurarSelector();
        ocultarError();
    }

    /** Abre la ventana «Horas día por día» de la quincena con esa persona. */
    public static void abrir(ApplicationContext contexto, Window dueno, LocalDate desde, LocalDate hasta,
            Long empleadoId) {
        try {
            FXMLLoader loader = new FXMLLoader(
                    ModalHorasDiaController.class.getResource("/fxml/modal-horas-dia.fxml"));
            loader.setControllerFactory(contexto::getBean);
            Parent root = loader.load();
            ModalHorasDiaController controller = loader.getController();
            controller.mostrar(desde, hasta, empleadoId);
            Stage stage = new Stage();
            stage.setTitle("Horas día por día");
            stage.initOwner(dueno);
            stage.initModality(Modality.APPLICATION_MODAL);
            stage.setScene(new Scene(root));
            stage.getScene().getStylesheets().add(
                    ModalHorasDiaController.class.getResource("/css/styles.css").toExternalForm());
            stage.showAndWait();
        } catch (Exception e) {
            log.error("No se pudo abrir la ventana de horas día por día", e);
            Alert alerta = new Alert(Alert.AlertType.ERROR,
                    "No se pudo abrir la ventana: " + CodigoError.texto(e));
            alerta.setHeaderText(null);
            alerta.showAndWait();
        }
    }

    /** Carga la quincena y muestra a la persona pedida (las demás quedan en el selector). */
    public void mostrar(LocalDate desde, LocalDate hasta, Long empleadoId) {
        this.desde = desde;
        this.hasta = hasta;
        lblSubtitulo.setText(HorasDiaService.quincenaTexto(desde, hasta));
        try {
            List<Tarjeta> tarjetas = horasDiaService.tarjetas(desde, hasta);
            cmbEmpleado.setItems(FXCollections.observableArrayList(tarjetas));
            Tarjeta elegida = tarjetas.stream().filter(t -> t.empleado().getId().equals(empleadoId)).findFirst()
                    .orElse(tarjetas.isEmpty() ? null : tarjetas.get(0));
            cmbEmpleado.setValue(elegida);
            pintar(elegida);
        } catch (Exception e) {
            log.error("No se pudieron calcular las horas día por día", e);
            mostrarError(CodigoError.texto(e));
        }
    }

    private void configurarSelector() {
        cmbEmpleado.setCellFactory(l -> new ListCell<>() {
            @Override
            protected void updateItem(Tarjeta t, boolean vacia) {
                super.updateItem(t, vacia);
                setText(vacia || t == null ? null : t.empleado().getNombre());
            }
        });
        cmbEmpleado.setButtonCell(cmbEmpleado.getCellFactory().call(null));
        cmbEmpleado.valueProperty().addListener((o, a, b) -> pintar(b));
    }

    private void configurarTabla() {
        colDia.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().dia()));
        colTurno.setCellValueFactory(c -> new SimpleStringProperty(
                "TURNO".equals(c.getValue().tipo()) ? c.getValue().etiqueta() : c.getValue().turno()));
        colTurno.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String texto, boolean vacia) {
                super.updateItem(texto, vacia);
                setText(null);
                setGraphic(null);
                FilaDia f = vacia ? null : getTableRow() == null ? null : getTableRow().getItem();
                if (f == null || texto == null) {
                    return;
                }
                if (!"TURNO".equals(f.tipo())) {
                    // Descanso, incapacidad...: el texto ocupa la fila, sin cortarse
                    setText(texto);
                    return;
                }
                setGraphic(chipTurno(texto));
            }
        });
        colEntrada.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().entrada()));
        colSalida.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().salida()));
        columna(colHoras, FilaDia::minTotal);
        columna(colRN, FilaDia::minRN);
        columna(colHED, FilaDia::minHED);
        columna(colHEN, FilaDia::minHEN);
        columna(colHDF, FilaDia::minHDF);
        columna(colHFN, FilaDia::minHFN);
        colNota.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().nota()));
        tablaDias.setRowFactory(t -> new TableRow<>() {
            @Override
            protected void updateItem(FilaDia f, boolean vacia) {
                super.updateItem(f, vacia);
                if (vacia || f == null) {
                    setStyle("");
                    return;
                }
                String estilo = f.domingoOFestivo() ? "-fx-background-color: " + FONDO_DOMINGO + ";" : "";
                if (!"TURNO".equals(f.tipo())) {
                    estilo += " -fx-opacity: 0.75; -fx-font-style: italic;";
                }
                setStyle(estilo);
            }
        });
        tablaDias.setPlaceholder(new Label("No hay días para mostrar"));
    }

    /** «T1» azul, «T2» verde, «½» naranja y otros morado, como el calendario. */
    private Label chipTurno(String etiqueta) {
        String[] color = "1".equals(etiqueta) ? ColoresTurno.AZUL : "2".equals(etiqueta) ? ColoresTurno.VERDE
                : "\u00BD".equals(etiqueta) ? ColoresTurno.NARANJA : ColoresTurno.MORADO;
        Label chip = new Label(etiqueta.matches("\\d+") ? "T" + etiqueta : etiqueta);
        chip.setStyle("-fx-background-color: " + color[0] + "; -fx-text-fill: " + color[1] + "; "
                + "-fx-font-weight: bold; -fx-font-size: 11px; -fx-padding: 1 8; -fx-background-radius: 6;");
        return chip;
    }

    private void columna(TableColumn<FilaDia, String> col, ToIntFunction<FilaDia> campo) {
        col.setCellValueFactory(c -> {
            FilaDia f = c.getValue();
            int m = campo.applyAsInt(f);
            return new SimpleStringProperty(!"TURNO".equals(f.tipo()) ? "" : m == 0 ? "–" : HorasDiaService.horas(m));
        });
    }

    private void pintar(Tarjeta t) {
        boxIndicadores.getChildren().clear();
        if (t == null) {
            lblTitulo.setText("Horas día por día");
            tablaDias.getItems().clear();
            lblTotales.setText("");
            return;
        }
        lblTitulo.setText("Horas de " + t.empleado().getNombre());
        boxIndicadores.getChildren().addAll(
                indicador("Días trabajados", String.valueOf(t.diasTrabajados())),
                indicador("Turnos", String.valueOf(t.turnos())),
                indicador("Descansos", t.descansos().isEmpty() ? "—" : t.descansos().stream()
                        .map(d -> String.valueOf(d.getDayOfMonth())).collect(Collectors.joining(", "))),
                indicador("Horas en total", HorasDiaService.horas(t.minTotal())));
        tablaDias.setItems(FXCollections.observableArrayList(t.filas()));
        lblTotales.setText("Total de la quincena: RN " + HorasDiaService.horas(t.minRN())
                + " · HED " + HorasDiaService.horas(t.minHED())
                + " · HEN " + HorasDiaService.horas(t.minHEN())
                + " · HDF " + HorasDiaService.horas(t.minHDF())
                + " · HFN " + HorasDiaService.horas(t.minHFN()));
    }

    private VBox indicador(String etiqueta, String valor) {
        Label e = new Label(etiqueta);
        e.setStyle("-fx-font-size: 11px; -fx-text-fill: #64748B;");
        Label v = new Label(valor);
        v.setStyle("-fx-font-size: 16px; -fx-font-weight: bold; -fx-text-fill: #1A2236;");
        VBox caja = new VBox(1, e, v);
        caja.setStyle("-fx-background-color: #F8FAFC; -fx-border-color: #CBD5E1; -fx-border-width: 1 1 1 3; "
                + "-fx-border-color: #CBD5E1 #CBD5E1 #CBD5E1 #4F46E5; -fx-background-radius: 6; "
                + "-fx-border-radius: 6; -fx-padding: 6 12;");
        return caja;
    }

    @FXML
    private void handleExportarPdf() {
        List<Empleado> empleados = cmbEmpleado.getItems().stream().map(Tarjeta::empleado).toList();
        Tarjeta actual = cmbEmpleado.getValue();
        Set<Long> marcados = actual == null ? Set.of() : Set.of(actual.empleado().getId());
        ModalExportarHorasDiaController.abrir(springContext, ventana(), desde, hasta, empleados, marcados);
    }

    @FXML
    private void handleCerrar() {
        ventana().close();
    }

    private Stage ventana() {
        return (Stage) tablaDias.getScene().getWindow();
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
}
