package com.misgastos.controller;

import com.misgastos.diagnostico.CodigoError;
import com.misgastos.model.ClaveParametro;
import com.misgastos.model.ParametroNomina;
import com.misgastos.service.ParametroNominaService;
import com.misgastos.util.SelectorFecha;
import javafx.collections.FXCollections;
import com.misgastos.util.Visibilidad;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.layout.VBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.stage.Stage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Modal para crear o editar un parámetro de nómina. Al editar, el concepto queda bloqueado. */
@Slf4j
@Component
public class ModalParametroNominaController {

    @FXML private Label lblTitulo;
    @FXML private ComboBox<ClaveParametro> cmbConcepto;
    @FXML private TextField txtValor;
    @FXML private Label lblUnidad;
    @FXML private VBox raiz;
    @FXML private Label lblValorHoy;
    @FXML private Label lblConserva;
    @FXML private DatePicker dpDesde;
    @FXML private TextField txtNota;
    @FXML private Label lblError;

    @Autowired
    private ParametroNominaService parametroService;

    private ParametroNomina parametro;
    private Runnable onGuardarCallback;

    @FXML
    public void initialize() {
        log.debug("Inicializando modal de parámetro de nómina");
        configurarFecha();
        configurarConceptos();
    }

    private void configurarFecha() {
        SelectorFecha.configurar(dpDesde);
    }

    private void configurarConceptos() {
        cmbConcepto.setItems(FXCollections.observableArrayList(ClaveParametro.values()));
        cmbConcepto.valueProperty().addListener((o, a, c) -> actualizarUnidad(c));
    }

    public void setParametro(ParametroNomina parametro) {
        this.parametro = parametro;
        ocultarError();
        if (parametro != null) {
            lblTitulo.setText("Editar parámetro");
            cmbConcepto.setValue(ClaveParametro.deNombre(parametro.getClave()));
            cmbConcepto.setDisable(true);
            int v = parametro.getValor();
            txtValor.setText(ClaveParametro.INICIO_NOCHE_DOMINICAL_FESTIVA.name().equals(parametro.getClave())
                    ? String.format("%02d:%02d", v / 60, v % 60)
                    : String.valueOf(v));
            dpDesde.setValue(parametro.getFechaDesde());
            txtNota.setText(parametro.getNota() == null ? "" : parametro.getNota());
        } else {
            lblTitulo.setText("Nuevo parámetro");
            cmbConcepto.setDisable(false);
            cmbConcepto.setValue(null);
            txtValor.clear();
            dpDesde.setValue(LocalDate.now());
            txtNota.clear();
        }
        log.debug("Modal de parámetro de nómina preparado: {}", parametro == null ? "nuevo" : "edición");
    }

    /** Un valor nuevo para un concepto que ya tiene otro: guarda una fila nueva y no toca la anterior (DEC-107). */
    public void setValorNuevo(ClaveParametro clave, String valorHoy, LocalDate desde) {
        setParametro(null);
        cmbConcepto.setValue(clave);
        dpDesde.setValue(desde);
        lblValorHoy.setText(valorHoy);
        Visibilidad.mostrar(lblValorHoy, !valorHoy.isEmpty());
        Visibilidad.mostrar(lblConserva, true);
        raiz.setPrefHeight(520);
        cmbConcepto.valueProperty().addListener((o, a, b) -> {
            Visibilidad.mostrar(lblValorHoy, b == clave && !valorHoy.isEmpty());
            Visibilidad.mostrar(lblConserva, b == clave);
        });
        Platform.runLater(txtValor::requestFocus);
    }

    public void setOnGuardarCallback(Runnable callback) {
        this.onGuardarCallback = callback;
    }

    private void actualizarUnidad(ClaveParametro c) {
        if (c == null) {
            lblUnidad.setText("");
        } else if (c == ClaveParametro.INICIO_NOCHE_DOMINICAL_FESTIVA) {
            lblUnidad.setText("Unidad: " + c.getUnidad() + " · entre 00:00 y 23:59");
        } else {
            lblUnidad.setText("Unidad: " + c.getUnidad() + " · entre " + c.getMinimo() + " y " + c.getMaximo());
        }
    }

    @FXML
    private void handleGuardar() {
        ocultarError();
        try {
            ClaveParametro clave = cmbConcepto.getValue();
            if (clave == null) {
                log.warn("No se guardó el parámetro de nómina: falta el concepto");
                throw new RuntimeException("Elija el concepto");
            }
            Integer valor = clave == ClaveParametro.INICIO_NOCHE_DOMINICAL_FESTIVA ? leerHoraMinutos() : leerValor();
            LocalDate desde = dpDesde.getValue();
            if (desde == null) {
                log.warn("No se guardó el parámetro de nómina: falta la fecha de vigencia");
                throw new RuntimeException("Elija la fecha desde la que vale");
            }

            if (parametro == null) {
                parametroService.crear(clave, valor, desde, txtNota.getText());
            } else {
                parametroService.actualizar(parametro.getId(), valor, desde, txtNota.getText());
            }

            log.info("Parámetro de nómina guardado correctamente");
            if (onGuardarCallback != null) {
                onGuardarCallback.run();
            }
            cerrar();
        } catch (Exception e) {
            mostrarError(CodigoError.texto(e));
            log.error("No se pudo guardar el parámetro de nómina", e);
        }
    }

    private Integer leerValor() {
        String texto = txtValor.getText() == null ? "" : txtValor.getText().trim();
        if (texto.isEmpty()) {
            log.warn("No se guardó el parámetro de nómina: falta el valor");
            throw new RuntimeException("Escriba el valor");
        }
        try {
            return Integer.valueOf(texto);
        } catch (NumberFormatException e) {
            log.warn("No se guardó el parámetro de nómina: el valor no es un número entero");
            throw new RuntimeException("El valor debe ser un número entero, sin decimales");
        }
    }

    /** Lee «20:30» (o «20») y lo devuelve en minutos desde la medianoche: 1230 (DEC-047). */
    private Integer leerHoraMinutos() {
        String texto = txtValor.getText() == null ? "" : txtValor.getText().trim();
        if (texto.isEmpty()) {
            log.warn("No se guardó el parámetro de nómina: falta la hora");
            throw new RuntimeException("Escriba la hora, por ejemplo 20:30");
        }
        Matcher m = Pattern.compile("(\\d{1,2})(?:[:.](\\d{2}))?").matcher(texto);
        if (m.matches()) {
            int horas = Integer.parseInt(m.group(1));
            int minutos = m.group(2) == null ? 0 : Integer.parseInt(m.group(2));
            if (horas <= 23 && minutos <= 59) {
                return horas * 60 + minutos;
            }
        }
        log.warn("No se guardó el parámetro de nómina: la hora no tiene el formato hora:minutos");
        throw new RuntimeException("Escriba la hora en formato 24 h con minutos, por ejemplo 20:30 o 19:00");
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

    private void cerrar() {
        Stage stage = (Stage) txtValor.getScene().getWindow();
        stage.close();
    }
}