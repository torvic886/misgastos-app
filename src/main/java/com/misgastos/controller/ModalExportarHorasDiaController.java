package com.misgastos.controller;

import com.misgastos.diagnostico.CodigoError;
import com.misgastos.model.Empleado;
import com.misgastos.service.HorasDiaService;
import com.misgastos.util.AvisoExportacion;
import com.misgastos.util.NombreArchivo;
import java.io.File;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.Window;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.stereotype.Component;

/**
 * Elige a quiénes llevar al PDF de «Horas día por día» (DEC-043): una hoja por persona, en el orden de
 * la nómina. Solo lee las horas; no registra comprobantes.
 */
@Slf4j
@Component
public class ModalExportarHorasDiaController {

    @FXML private Label lblQuincena;
    @FXML private VBox boxEmpleados;
    @FXML private Label lblElegidos;
    @FXML private Label lblError;
    @FXML private VBox panelElegir;
    @FXML private javafx.scene.control.RadioButton rbQuincena;
    @FXML private javafx.scene.control.RadioButton rbMes;
    @FXML private VBox panelListo;
    @FXML private VBox boxAviso;
    @FXML private javafx.scene.control.Button btnExportar;
    @FXML private javafx.scene.control.Button btnAbrirArchivo;

    @Autowired
    private HorasDiaService horasDiaService;

    private LocalDate desde;
    private LocalDate hasta;
    private final Map<Long, CheckBox> casillas = new LinkedHashMap<>();
    private File exportado;

    /** Abre la ventana con la quincena y las personas marcadas de antemano. */
    public static void abrir(ApplicationContext contexto, Window dueno, LocalDate desde, LocalDate hasta,
            List<Empleado> empleados, Set<Long> marcados) {
        try {
            FXMLLoader loader = new FXMLLoader(
                    ModalExportarHorasDiaController.class.getResource("/fxml/modal-exportar-horas-dia.fxml"));
            loader.setControllerFactory(contexto::getBean);
            Parent root = loader.load();
            ModalExportarHorasDiaController controller = loader.getController();
            controller.preparar(desde, hasta, empleados, marcados);
            Stage stage = new Stage();
            stage.setTitle("Exportar horas día por día");
            stage.initOwner(dueno);
            stage.initModality(Modality.APPLICATION_MODAL);
            stage.setScene(new Scene(root));
            stage.setResizable(false);
            stage.getScene().getStylesheets().add(
                    ModalExportarHorasDiaController.class.getResource("/css/styles.css").toExternalForm());
            stage.showAndWait();
        } catch (Exception e) {
            log.error("No se pudo abrir la ventana de exportar horas día por día", e);
            Alert alerta = new Alert(Alert.AlertType.ERROR, "No se pudo abrir la ventana: " + CodigoError.texto(e));
            alerta.setHeaderText(null);
            alerta.showAndWait();
        }
    }

    @FXML
    public void initialize() {
        empezarSinSeleccion();
        ocultarError();
    }

    /** El controlador puede reutilizarse: sin casillas ni archivo de la apertura anterior. */
    private void empezarSinSeleccion() {
        casillas.clear();
        exportado = null;
    }

    private void preparar(LocalDate desde, LocalDate hasta, List<Empleado> empleados, Set<Long> marcados) {
        this.desde = desde;
        this.hasta = hasta;
        lblQuincena.setText(HorasDiaService.quincenaTexto(desde, hasta));
        javafx.scene.control.ToggleGroup periodo = new javafx.scene.control.ToggleGroup();
        rbQuincena.setToggleGroup(periodo);
        rbMes.setToggleGroup(periodo);
        rbQuincena.setText("Solo esta quincena (" + (desde.getDayOfMonth() == 1 ? "1 al 15" : "16 al "
                + hasta.getDayOfMonth()) + ")");
        rbMes.setText("Las 2 quincenas: " + mesTexto() + " completo (cada persona con la 1.ª arriba, "
                + "la 2.ª abajo y el resumen del mes)");
        rbQuincena.setSelected(true);
        periodo.selectedToggleProperty().addListener((o, a, b) -> contar());
        boxEmpleados.getChildren().clear();
        casillas.clear();
        for (Empleado e : empleados) {
            CheckBox casilla = new CheckBox(e.getNombre());
            casilla.setSelected(marcados.contains(e.getId()));
            casilla.selectedProperty().addListener((o, a, b) -> contar());
            casilla.setStyle("-fx-font-size: 14px;");
            casillas.put(e.getId(), casilla);
            boxEmpleados.getChildren().add(casilla);
        }
        contar();
    }

    private void contar() {
        long n = casillas.values().stream().filter(CheckBox::isSelected).count();
        long hojas = (n + 1) / 2;
        lblElegidos.setText(n == 0 ? "No hay nadie elegido"
                : (n == 1 ? "1 persona" : n + " personas") + ": " + hojas + (hojas == 1 ? " hoja" : " hojas")
                        + " (dos personas por hoja)");
    }

    /** «noviembre 2026». */
    private String mesTexto() {
        return NombreArchivo.mesAnio(YearMonth.from(desde));
    }

    @FXML
    private void handleTodos() {
        casillas.values().forEach(c -> c.setSelected(true));
    }

    @FXML
    private void handleNinguno() {
        casillas.values().forEach(c -> c.setSelected(false));
    }

    @FXML
    private void handleExportar() {
        ocultarError();
        List<Long> elegidos = new ArrayList<>();
        casillas.forEach((id, c) -> {
            if (c.isSelected()) {
                elegidos.add(id);
            }
        });
        if (elegidos.isEmpty()) {
            mostrarError("Marque al menos una persona");
            return;
        }
        String quien = elegidos.size() == 1 ? casillas.get(elegidos.get(0)).getText() : "";
        boolean mes = rbMes.isSelected();
        String parte = mes ? "mes completo" : desde.getDayOfMonth() == 1 ? "1a quincena" : "2a quincena";
        File archivo = NombreArchivo.elegir(ventana(), "Exportar horas día por día a PDF",
                NombreArchivo.armar("Horas por dia", quien, parte, NombreArchivo.mesAnio(YearMonth.from(desde))),
                "pdf");
        if (archivo == null) {
            log.debug("Exportar horas día por día cancelado por el usuario");
            return;
        }
        try {
            boolean hay = mes ? horasDiaService.exportarPdfMes(YearMonth.from(desde), elegidos, archivo)
                    : horasDiaService.exportarPdf(desde, hasta, elegidos, archivo);
            if (!hay) {
                mostrarError("No hay horas para exportar de las personas elegidas");
                return;
            }
            mostrarListo(archivo, elegidos.size(), mes);
        } catch (Exception e) {
            log.error("No se pudo exportar el PDF de horas día por día", e);
            mostrarError("Revise que el archivo no esté abierto en otro programa. " + CodigoError.texto(e));
        }
    }

    /**
     * El aviso de exportado se muestra en esta misma ventana, con el diseño de siempre. Un aviso aparte
     * quedaba detrás de las ventanas de Nómina y bloqueaba el programa sin verse.
     */
    private void mostrarListo(File archivo, int personas, boolean mes) {
        exportado = archivo;
        boxAviso.getChildren().setAll(AvisoExportacion.contenido("Horas exportadas",
                "Horas día por día  ·  " + (mes ? mesTexto() + " completo" : "quincena") + "  ·  " + personas
                        + (personas == 1 ? " persona" : " personas"), archivo));
        panelElegir.setVisible(false);
        panelElegir.setManaged(false);
        panelListo.setVisible(true);
        panelListo.setManaged(true);
        btnExportar.setDefaultButton(false);
        btnAbrirArchivo.setDefaultButton(true);
        Stage stage = ventana();
        stage.setTitle("Horas exportadas");
        ((javafx.scene.layout.Region) panelListo.getScene().getRoot()).setPrefHeight(javafx.scene.layout.Region.USE_COMPUTED_SIZE);
        stage.sizeToScene();
        btnAbrirArchivo.requestFocus();
        log.debug("Aviso de exportación mostrado en la misma ventana");
    }

    @FXML
    private void handleAbrirArchivo() {
        Window dueno = ventana().getOwner();
        ventana().close();
        AvisoExportacion.abrirArchivo(exportado, dueno);
    }

    @FXML
    private void handleAbrirCarpeta() {
        Window dueno = ventana().getOwner();
        ventana().close();
        AvisoExportacion.abrirCarpeta(exportado, dueno);
    }

    @FXML
    private void handleCancelar() {
        ventana().close();
    }

    private Stage ventana() {
        return (Stage) boxEmpleados.getScene().getWindow();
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
