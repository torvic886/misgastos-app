package com.misgastos.controller;

import com.misgastos.diagnostico.CodigoError;
import com.misgastos.model.Maquina;
import com.misgastos.service.MaquinaService;
import com.misgastos.util.SelectorFecha;

import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.stage.Stage;
import javafx.application.Platform;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.LocalDate;
import java.util.Locale;
import javafx.animation.PauseTransition;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.util.Duration;

import java.util.List;
import java.util.Optional;
import javafx.event.ActionEvent;
import javafx.geometry.Insets;
import javafx.scene.layout.VBox;


@Slf4j
@Component
public class ModalMaquinaController {

    @FXML private Label lblTitulo;
    @FXML private TextField txtCodigo;
    @FXML private TextField txtDenominacion;
    @FXML private TextField txtNombre;
    @FXML private TextField txtSerial;
    @FXML private TextField txtJuego;
    @FXML private TextField txtContadorIn;
    @FXML private TextField txtContadorOut;
    @FXML private TextField txtContadorPrem;
    @FXML private Label lblNotaContadores;
    @FXML private Label lblDiferencia;
    @FXML private DatePicker dpFechaAlta;
    @FXML private TextField txtMarca;
    @FXML private TextField txtModelo;
    @FXML private TextField txtFabricante;
    @FXML private DatePicker dpFechaCompra;
    @FXML private TextField txtValorCompra;
    @FXML private Label lblError;
    @FXML private Button btnGuardar;

    @Autowired
    private MaquinaService maquinaService;

    private Maquina maquina;
    private Runnable onGuardarCallback;
    private final DecimalFormat plainFormat;

    public ModalMaquinaController() {
        DecimalFormatSymbols symbols = new DecimalFormatSymbols(new Locale("es", "CO"));
        symbols.setGroupingSeparator('.');
        symbols.setDecimalSeparator(',');
        plainFormat = new DecimalFormat("#,##0", symbols);
    }

    @FXML
    public void initialize() {
        log.debug("Inicializando modal de máquina");

        configurarFechaAlta();
        configurarCampoCodigo();
        configurarCamposNumericos();
        configurarCalculoDiferencia();
        configurarEnter();
    }
    
    private void configurarFechaAlta() {
        SelectorFecha.configurar(dpFechaAlta);
        dpFechaAlta.setValue(LocalDate.now());
    }

    private void configurarCampoCodigo() {
        // Código: solo dígitos (máximo 12)
        txtCodigo.textProperty().addListener((obs, anterior, nuevo) -> {
            if (nuevo == null) return;
            String limpio = nuevo.replaceAll("[^0-9]", "");
            if (limpio.length() > 12) {
                limpio = limpio.substring(0, 12);
            }
            if (!limpio.equals(nuevo)) {
                txtCodigo.setText(limpio);
            }
        });
    }

    private void configurarCamposNumericos() {
        // Denominación y contadores: dígitos con separador de miles
        aplicarFormatoMiles(txtDenominacion, 9);
        aplicarFormatoMiles(txtContadorIn, 15);
        aplicarFormatoMiles(txtContadorOut, 15);
        aplicarFormatoMiles(txtContadorPrem, 15);
        aplicarFormatoMiles(txtValorCompra, 13);
        SelectorFecha.configurar(dpFechaCompra);
    }

    private void configurarCalculoDiferencia() {
        txtContadorIn.textProperty().addListener((obs, a, n) -> actualizarDiferencia());
        txtContadorOut.textProperty().addListener((obs, a, n) -> actualizarDiferencia());
        txtContadorPrem.textProperty().addListener((obs, a, n) -> actualizarDiferencia());
        actualizarDiferencia();
    }

    /** Deja solo dígitos con separador de miles y limita la cantidad de dígitos. */
    private void aplicarFormatoMiles(TextField campo, int maxDigitos) {
        boolean[] formateando = {false};
        campo.textProperty().addListener((obs, anterior, nuevo) -> {
            if (formateando[0] || nuevo == null) return;

            String limpio = nuevo.replaceAll("[^0-9]", "");
            if (limpio.length() > maxDigitos) {
                limpio = limpio.substring(0, maxDigitos);
            }
            String formateado = limpio.isEmpty() ? "" : plainFormat.format(Long.parseLong(limpio));
            if (formateado.equals(nuevo)) return;

            // Dígitos que quedan a la izquierda del cursor, para recolocarlo después
            int caret = Math.min(campo.getCaretPosition(), nuevo.length());
            int digitosAntes = nuevo.substring(0, caret).replaceAll("[^0-9]", "").length();
            final String texto = formateado;

            Platform.runLater(() -> {
                formateando[0] = true;
                try {
                    campo.setText(texto);
                    int pos = 0;
                    int contados = 0;
                    while (pos < texto.length() && contados < digitosAntes) {
                        if (Character.isDigit(texto.charAt(pos))) contados++;
                        pos++;
                    }
                    campo.positionCaret(pos);
                } finally {
                    formateando[0] = false;
                }
            });
        });
    }

    private Long leerEntero(TextField campo) {
        String limpio = campo.getText() == null ? "" : campo.getText().replaceAll("[^0-9]", "");
        return limpio.isEmpty() ? null : Long.parseLong(limpio);
    }
    
    /** Contador vacío = 0 (las máquinas nuevas arrancan en cero). */
    private Long contadorOCero(TextField campo) {
        Long valor = leerEntero(campo);
        return valor == null ? 0L : valor;
    }

    /** Diferencia (In - Out - Prem) en vivo; si es negativa se muestra con signo menos y en rojo. */
    private void actualizarDiferencia() {
        Long in = leerEntero(txtContadorIn);
        Long out = leerEntero(txtContadorOut);
        Long prem = leerEntero(txtContadorPrem);
        long diferencia = (in == null ? 0 : in) - (out == null ? 0 : out) - (prem == null ? 0 : prem);
        lblDiferencia.setText(plainFormat.format(diferencia));
        lblDiferencia.setStyle("-fx-font-size: 14px; -fx-font-weight: bold;"
                + (diferencia < 0 ? " -fx-text-fill: -danger;" : ""));
    }
    
    /** Enter pasa al siguiente campo; en el último, presiona Guardar. */
    private void configurarEnter() {
        List<Control> orden = List.of(txtCodigo, txtDenominacion, txtNombre, txtSerial,
                txtJuego, txtContadorIn, txtContadorOut, txtContadorPrem, dpFechaAlta);

        for (int i = 0; i < orden.size(); i++) {
            final int pos = i;
            if (orden.get(i) instanceof TextField tf) {
                tf.setOnAction(e -> siguienteCampo(orden, pos));
            }
        }

        dpFechaAlta.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() == KeyCode.ENTER) {
                try {
                    var fecha = dpFechaAlta.getConverter().fromString(dpFechaAlta.getEditor().getText());
                    if (fecha != null) {
                        dpFechaAlta.setValue(fecha);
                    }
                } catch (Exception ignorada) {
                    // si el texto no es una fecha válida, la validación de Guardar avisa
                }
                e.consume();
                siguienteCampo(orden, orden.size() - 1);
            }
        });
    }

    private void siguienteCampo(List<Control> orden, int actual) {
        for (int j = actual + 1; j < orden.size(); j++) {
            if (!orden.get(j).isDisabled()) {
                orden.get(j).requestFocus();
                return;
            }
        }
        presionarGuardar();
    }

    /** Hunde el botón Guardar un instante y lo acciona. */
    private void presionarGuardar() {
        btnGuardar.arm();
        PauseTransition pausa = new PauseTransition(Duration.millis(150));
        pausa.setOnFinished(e -> {
            btnGuardar.disarm();
            // fire() se difiere: handleGuardar puede abrir un diálogo con showAndWait,
            // y JavaFX no lo permite mientras corre una animación.
            Platform.runLater(btnGuardar::fire);
        });
        pausa.play();
    } 

    public void setMaquina(Maquina maquina) {
        this.maquina = maquina;

        if (maquina != null) {
            lblTitulo.setText("Editar máquina");
            txtCodigo.setText(String.valueOf(maquina.getCodigo()));
            txtDenominacion.setText(plainFormat.format(maquina.getDenominacion().longValue()));
            txtNombre.setText(maquina.getNombre() == null ? "" : maquina.getNombre());
            txtSerial.setText(maquina.getSerial() == null ? "" : maquina.getSerial());
            txtJuego.setText(maquina.getJuego() == null ? "" : maquina.getJuego());
            txtContadorIn.setText(maquina.getContadorIn() == null ? "" : plainFormat.format(maquina.getContadorIn()));
            txtContadorOut.setText(maquina.getContadorOut() == null ? "" : plainFormat.format(maquina.getContadorOut()));
            txtContadorPrem.setText(maquina.getContadorPrem() == null ? "" : plainFormat.format(maquina.getContadorPrem()));
            dpFechaAlta.setValue(maquina.getFechaAlta());
            txtMarca.setText(maquina.getMarca() == null ? "" : maquina.getMarca());
            txtModelo.setText(maquina.getModelo() == null ? "" : maquina.getModelo());
            txtFabricante.setText(maquina.getFabricante() == null ? "" : maquina.getFabricante());
            dpFechaCompra.setValue(maquina.getFechaCompra());
            txtValorCompra.setText(maquina.getValorCompra() == null ? ""
                    : plainFormat.format(maquina.getValorCompra().longValue()));
            // La fecha de alta no se edita
            dpFechaAlta.setDisable(true);
        } else {
            lblTitulo.setText("Ingresar máquina");
        }
    }

    public void setOnGuardarCallback(Runnable callback) {
        this.onGuardarCallback = callback;
    }
    
    /** Con lecturas registradas los contadores iniciales no se editan aquí. */
    public void setContadoresBloqueados(boolean bloqueados) {
        txtContadorIn.setDisable(bloqueados);
        txtContadorOut.setDisable(bloqueados);
        txtContadorPrem.setDisable(bloqueados);
        lblNotaContadores.setVisible(bloqueados);
        lblNotaContadores.setManaged(bloqueados);
    }

    @FXML
    private void handleGuardar() {
        if (!validarCampos()) {
            return;
        }

        try {
            Long codigo = Long.parseLong(txtCodigo.getText().trim());
            BigDecimal denominacion = new BigDecimal(txtDenominacion.getText().replaceAll("[^0-9]", ""));
            Long contadorIn = contadorOCero(txtContadorIn);
            Long contadorOut = contadorOCero(txtContadorOut);
            Long contadorPrem = contadorOCero(txtContadorPrem);
            Long valor = leerEntero(txtValorCompra);
            BigDecimal valorCompra = valor == null ? null : BigDecimal.valueOf(valor);
            // La ficha se revisa antes de guardar nada, para no dejar la máquina a medias
            MaquinaService.validarFicha(txtMarca.getText(), txtModelo.getText(), txtFabricante.getText(),
                    dpFechaCompra.getValue(), valorCompra, LocalDate.now());

            Long id;
            if (maquina == null) {
                id = maquinaService.crear(codigo, denominacion, txtNombre.getText(), txtSerial.getText(),
                        txtJuego.getText(), contadorIn, contadorOut, contadorPrem, dpFechaAlta.getValue()).getId();
            } else {
                id = maquina.getId();
                LocalDate desde = null; // null = corregir todo el historial
                if (maquina.getDenominacion().compareTo(denominacion) != 0) {
                    Optional<Alcance> alcance = preguntarAlcance(maquina.getDenominacion(), denominacion);
                    if (alcance.isEmpty()) {
                        return; // canceló: no se guarda nada
                    }
                    desde = alcance.get().desde();
                }
                maquinaService.actualizar(maquina.getId(), codigo, denominacion, txtNombre.getText(),
                        txtSerial.getText(), txtJuego.getText(), contadorIn, contadorOut, contadorPrem, desde);
            }
            maquinaService.guardarFicha(id, txtMarca.getText(), txtModelo.getText(), txtFabricante.getText(),
                    dpFechaCompra.getValue(), valorCompra);

            log.info("Máquina guardada correctamente");

            if (onGuardarCallback != null) {
                onGuardarCallback.run();
            }

            cerrarModal();

        } catch (Exception e) {
            mostrarError(CodigoError.texto(e));
            log.error("No se pudo guardar la máquina", e);
        }
    }

    private record Alcance(LocalDate desde) { }

    /** Pregunta si la nueva denominación aplica a todo el historial o solo desde una fecha. */
    private Optional<Alcance> preguntarAlcance(BigDecimal anterior, BigDecimal nueva) {
        Dialog<ButtonType> dialogo = new Dialog<>();
        dialogo.setTitle("Cambio de denominación");
        dialogo.setHeaderText("La denominación cambia de " + plainFormat.format(anterior.longValue())
                + " a " + plainFormat.format(nueva.longValue()));

        ToggleGroup grupo = new ToggleGroup();
        RadioButton rbInicio = new RadioButton("Corregir todo el historial (desde el inicio)");
        rbInicio.setToggleGroup(grupo);
        rbInicio.setSelected(true);
        RadioButton rbFecha = new RadioButton("Cambio real: aplicar solo desde una fecha");
        rbFecha.setToggleGroup(grupo);

        DatePicker dp = new DatePicker(LocalDate.now());
        SelectorFecha.configurar(dp);
        dp.setMaxWidth(Double.MAX_VALUE);
        dp.disableProperty().bind(rbFecha.selectedProperty().not());

        Label lblErrorFecha = new Label();
        lblErrorFecha.setStyle("-fx-text-fill: -danger;");

        VBox contenido = new VBox(8, rbInicio, rbFecha, dp, lblErrorFecha);
        contenido.setPadding(new Insets(10));
        dialogo.getDialogPane().setContent(contenido);
        dialogo.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        dialogo.getDialogPane().getStylesheets().add(
                getClass().getResource("/css/styles.css").toExternalForm());

        Button ok = (Button) dialogo.getDialogPane().lookupButton(ButtonType.OK);
        ok.addEventFilter(ActionEvent.ACTION, ev -> {
            if (rbFecha.isSelected() && dp.getValue() == null) {
                lblErrorFecha.setText("Seleccione la fecha");
                ev.consume();
            }
        });

        Optional<ButtonType> respuesta = dialogo.showAndWait();
        if (respuesta.isEmpty() || respuesta.get() != ButtonType.OK) {
            return Optional.empty();
        }
        return Optional.of(new Alcance(rbFecha.isSelected() ? dp.getValue() : null));
    }
    
    @FXML
    private void handleCancelar() {
        cerrarModal();
    }

    private boolean validarCampos() {
        ocultarError();

        if (txtCodigo.getText() == null || txtCodigo.getText().trim().isEmpty()) {
            mostrarError("Debe ingresar el código de la máquina");
            txtCodigo.requestFocus();
            return false;
        }

        if (Long.parseLong(txtCodigo.getText().trim()) <= 0) {
            mostrarError("El código debe ser mayor a cero");
            txtCodigo.requestFocus();
            return false;
        }

        Long den = leerEntero(txtDenominacion);
        if (den == null || den <= 0) {
            mostrarError("Debe ingresar una denominación mayor a cero");
            txtDenominacion.requestFocus();
            return false;
        }

        if (txtNombre.getText() == null || txtNombre.getText().isBlank()) {
            mostrarError("Debe ingresar el nombre");
            txtNombre.requestFocus();
            return false;
        }

        if (txtSerial.getText() == null || txtSerial.getText().isBlank()) {
            mostrarError("Debe ingresar el serial");
            txtSerial.requestFocus();
            return false;
        }

        if (txtJuego.getText() == null || txtJuego.getText().isBlank()) {
            mostrarError("Debe ingresar el juego");
            txtJuego.requestFocus();
            return false;
        }

        if (dpFechaAlta.getValue() == null) {
            mostrarError("Debe seleccionar la fecha de alta");
            dpFechaAlta.requestFocus();
            return false;
        }

        return true;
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

    private void cerrarModal() {
        Stage stage = (Stage) txtCodigo.getScene().getWindow();
        stage.close();
    }
}