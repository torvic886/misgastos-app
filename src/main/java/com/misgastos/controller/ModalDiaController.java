package com.misgastos.controller;

import com.misgastos.diagnostico.CodigoError;
import com.misgastos.model.Programacion;
import com.misgastos.service.ProgramacionService;
import javafx.fxml.FXML;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.stage.Stage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Optional;
import com.misgastos.util.Formatos;
import com.misgastos.service.ImpactoNominaService;
import java.util.List;

/** Modal "Editar un día": cambia las horas reales de una persona en un día (no cambia el turno). */
@Slf4j
@Component
public class ModalDiaController {

    private static final DateTimeFormatter FORMATO_HORA = DateTimeFormatter.ofPattern("H:mm");
    private static final DateTimeFormatter FORMATO_FECHA = Formatos.FECHA;

    @FXML private Label lblDetalle;
    @FXML private TextField txtEntrada;
    @FXML private TextField txtSalida;
    @FXML private Label lblDuracion;
    @FXML private TextField txtMotivo;
    @FXML private Label lblError;

    @Autowired
    private ProgramacionService programacionService;
    @Autowired
    private ImpactoNominaService impactoNominaService;

    private Programacion programacion;
    private Runnable onGuardarCallback;

    @FXML
    public void initialize() {
        log.debug("Inicializando modal de editar un día");
        escucharCambiosDeHora();
    }

    private void escucharCambiosDeHora() {
        txtEntrada.textProperty().addListener((o, a, b) -> actualizarDuracion());
        txtSalida.textProperty().addListener((o, a, b) -> actualizarDuracion());
    }

    public void setProgramacion(Programacion programacion) {
        this.programacion = programacion;
        ocultarError();
        lblDetalle.setText(programacion.getEmpleado().getNombre() + " · "
                + programacion.getFecha().format(FORMATO_FECHA) + " · " + programacion.getTurno().getNombre());
        txtEntrada.setText(programacion.getHoraEntrada().toString());
        txtSalida.setText(programacion.getHoraSalida().toString());
        txtMotivo.clear();
        actualizarDuracion();
        log.debug("Modal de editar un día preparado: fila {}", programacion.getId());
    }

    public void setOnGuardarCallback(Runnable callback) {
        this.onGuardarCallback = callback;
    }

    /** Lee una hora sin lanzar error: devuelve null si el texto no es una hora válida. */
    private LocalTime leerHora(String texto) {
        if (texto == null || texto.isBlank()) {
            return null;
        }
        try {
            return LocalTime.parse(texto.trim(), FORMATO_HORA);
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    private void actualizarDuracion() {
        LocalTime entrada = leerHora(txtEntrada.getText());
        LocalTime salida = leerHora(txtSalida.getText());
        if (entrada == null || salida == null || entrada.equals(salida)) {
            lblDuracion.setText("");
            return;
        }
        int minutos = ProgramacionService.minutosTrabajados(entrada, salida);
        String texto = "Duración: " + (minutos / 60) + " h" + (minutos % 60 == 0 ? "" : " " + (minutos % 60) + " min");
        if (salida.isBefore(entrada)) {
            texto += " · termina al día siguiente (+1)";
        }
        lblDuracion.setText(texto);
    }

    @FXML
    private void handleGuardar() {
        ocultarError();
        try {
            LocalTime entrada = leerHora(txtEntrada.getText());
            if (entrada == null) {
                log.warn("No se guardó el día: la hora de entrada no es válida");
                throw new RuntimeException("La hora de entrada no es válida. Escríbala como 08:30");
            }
            LocalTime salida = leerHora(txtSalida.getText());
            if (salida == null) {
                log.warn("No se guardó el día: la hora de salida no es válida");
                throw new RuntimeException("La hora de salida no es válida. Escríbala como 16:00");
            }
            if (!entrada.equals(salida)) {
                int minutos = ProgramacionService.minutosTrabajados(entrada, salida);
                if (minutos > ProgramacionService.MINUTOS_AVISO && !confirmarTurnoLargo(minutos)) {
                    return;
                }
            }

            boolean distintas = !entrada.equals(programacion.getHoraEntrada())
                    || !salida.equals(programacion.getHoraSalida());
            String motivo = txtMotivo.getText();
            boolean[] cambios = { false };
            if (!AvisoQuincenaCerrada.guardar(impactoNominaService,
                    distintas ? List.of(programacion.getFecha()) : List.of(),
                    "editar horas de " + programacion.getEmpleado().getNombre() + " el " + programacion.getFecha(),
                    () -> cambios[0] = programacionService.editarHorasDia(programacion.getId(), entrada, salida,
                            motivo))) {
                return;
            }
            boolean cambio = cambios[0];
            log.info(cambio ? "Horas del día guardadas" : "Horas del día sin cambios");
            terminar();
        } catch (Exception e) {
            mostrarError(CodigoError.texto(e));
            log.error("No se pudieron guardar las horas del día", e);
        }
    }

    @FXML
    private void handleRestablecer() {
        ocultarError();
        try {
            boolean[] cambios = { false };
            if (!AvisoQuincenaCerrada.guardar(impactoNominaService, List.of(programacion.getFecha()),
                    "restablecer horas de " + programacion.getEmpleado().getNombre() + " el "
                            + programacion.getFecha(),
                    () -> cambios[0] = programacionService.restablecerHorasDia(programacion.getId()))) {
                return;
            }
            boolean cambio = cambios[0];
            log.info(cambio ? "Horas del día restablecidas" : "El día ya tenía el horario del turno");
            terminar();
        } catch (Exception e) {
            mostrarError(CodigoError.texto(e));
            log.error("No se pudieron restablecer las horas del día", e);
        }
    }

    private boolean confirmarTurnoLargo(int minutos) {
        Alert confirmar = new Alert(Alert.AlertType.CONFIRMATION,
                "El día queda de " + (minutos / 60) + " h" + (minutos % 60 == 0 ? "" : " " + (minutos % 60) + " min")
                        + ". ¿Guardar de todos modos?",
                ButtonType.YES, ButtonType.NO);
        confirmar.setHeaderText(null);
        Optional<ButtonType> respuesta = confirmar.showAndWait();
        return respuesta.isPresent() && respuesta.get() == ButtonType.YES;
    }

    @FXML
    private void handleCancelar() {
        cerrar();
    }

    private void terminar() {
        if (onGuardarCallback != null) {
            onGuardarCallback.run();
        }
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

    private void cerrar() {
        Stage stage = (Stage) txtEntrada.getScene().getWindow();
        stage.close();
    }
}