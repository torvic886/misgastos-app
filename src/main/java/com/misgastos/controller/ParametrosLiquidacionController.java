package com.misgastos.controller;

import com.misgastos.diagnostico.CodigoError;
import com.misgastos.model.ClaveLiquidacion;
import com.misgastos.model.ParametroLiquidacion;
import com.misgastos.model.Ventana;
import com.misgastos.service.ControlPermisos;
import com.misgastos.service.ParametroLiquidacionService;
import com.misgastos.util.Avisos;
import com.misgastos.util.CeldaAcciones;
import com.misgastos.util.CeldaFila;
import com.misgastos.util.SelectorMes;
import com.misgastos.util.Toast;
import com.misgastos.util.Visibilidad;
import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import javafx.beans.binding.Bindings;
import javafx.beans.property.SimpleStringProperty;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/** Pestaña «Parámetros» de Máquinas: los valores de la liquidación mensual y su historial (DEC-114). */
@Slf4j
@Component
public class ParametrosLiquidacionController {

    private static final String VALOR_NUEVO = "Poner un valor nuevo";

    @FXML private ComboBox<YearMonth> cmbMes;
    @FXML private TableView<ClaveLiquidacion> tabla;
    @FXML private TableColumn<ClaveLiquidacion, String> colConcepto;
    @FXML private TableColumn<ClaveLiquidacion, String> colValor;
    @FXML private TableColumn<ClaveLiquidacion, String> colDesde;
    @FXML private TableColumn<ClaveLiquidacion, Void> colAcciones;
    @FXML private Label lblNombre;
    @FXML private Label lblValor;
    @FXML private Label lblDesde;
    @FXML private Label lblUso;
    @FXML private VBox cajaHistorial;
    @FXML private Button btnNuevo;

    @Autowired
    private ParametroLiquidacionService servicio;
    @Autowired
    private ControlPermisos controlPermisos;

    private List<ParametroLiquidacion> todos = List.of();
    private Map<ClaveLiquidacion, ParametroLiquidacion> vigentes = Map.of();
    private boolean puedeCambiar;

    @FXML
    public void initialize() {
        configurarPermiso();
        configurarMes();
        configurarTabla();
    }

    private void configurarPermiso() {
        puedeCambiar = controlPermisos.puedeAdministrar(Ventana.MAQUINAS);
        Visibilidad.mostrar(btnNuevo, puedeCambiar);
        colAcciones.setVisible(puedeCambiar);
    }

    private void configurarMes() {
        YearMonth hoy = YearMonth.now();
        SelectorMes.configurar(cmbMes, hoy.minusYears(3), hoy.plusYears(1));
        cmbMes.setValue(hoy);
        cmbMes.valueProperty().addListener(o -> mostrar());
    }

    private void configurarTabla() {
        colConcepto.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getEtiqueta()));
        colValor.setCellValueFactory(c -> new SimpleStringProperty(valor(c.getValue())));
        colDesde.setCellValueFactory(c -> new SimpleStringProperty(desde(c.getValue())));
        colConcepto.setCellFactory(c -> new CeldaFila<>((clave, celda) -> dibujoConcepto(clave)));
        colValor.setCellFactory(c -> new CeldaFila<>((clave, celda) -> etiqueta(valor(clave), "nom-valor")));
        colAcciones.setCellFactory(c -> new CeldaAcciones<>(VALOR_NUEVO, this::ponerValorNuevo));
        tabla.setRowFactory(t -> filaConMenu());
        tabla.getSelectionModel().selectedItemProperty().addListener(o -> mostrarDetalle());
        tabla.getItems().setAll(ClaveLiquidacion.values());
    }

    private TableRow<ClaveLiquidacion> filaConMenu() {
        TableRow<ClaveLiquidacion> fila = new TableRow<>();
        MenuItem nuevo = new MenuItem(VALOR_NUEVO);
        nuevo.setOnAction(e -> ponerValorNuevo(fila.getItem()));
        MenuItem editar = new MenuItem("Editar");
        editar.setOnAction(e -> editar(fila.getItem()));
        MenuItem eliminar = new MenuItem("Eliminar");
        eliminar.getStyleClass().add("menu-peligro");
        eliminar.setOnAction(e -> eliminar(fila.getItem()));
        ContextMenu menu = new ContextMenu(nuevo, editar, eliminar);
        menu.setOnShowing(e -> {
            boolean sinValor = !vigentes.containsKey(fila.getItem());
            editar.setDisable(sinValor);
            eliminar.setDisable(sinValor);
        });
        if (puedeCambiar) {
            fila.contextMenuProperty().bind(Bindings.when(fila.emptyProperty()).then((ContextMenu) null).otherwise(menu));
        }
        return fila;
    }

    private static Node dibujoConcepto(ClaveLiquidacion clave) {
        VBox caja = new VBox(1, etiqueta(clave.getEtiqueta(), "nom-concepto"), etiqueta(clave.getUso(), "nom-tenue"));
        caja.setAlignment(Pos.CENTER_LEFT);
        return caja;
    }

    private static Label etiqueta(String texto, String estilo) {
        Label etiqueta = new Label(texto);
        etiqueta.getStyleClass().add(estilo);
        return etiqueta;
    }

    /** Lee los valores; Máquinas lo llama cada vez que se abre la pestaña. */
    void recargar() {
        try {
            todos = servicio.listar();
        } catch (Exception e) {
            log.error("No se pudieron cargar los parámetros de la liquidación", e);
            Avisos.mostrar(Alert.AlertType.ERROR, "No se pudieron cargar los valores", CodigoError.texto(e));
        }
        mostrar();
    }

    private void mostrar() {
        vigentes = ParametroLiquidacionService.vigentes(todos, cmbMes.getValue());
        tabla.refresh();
        if (tabla.getSelectionModel().isEmpty()) {
            tabla.getSelectionModel().selectFirst();
        }
        mostrarDetalle();
    }

    private String valor(ClaveLiquidacion clave) {
        ParametroLiquidacion p = vigentes.get(clave);
        return p == null ? "Falta" : ParametroLiquidacionService.mostrar(clave, p.getValor());
    }

    private String desde(ClaveLiquidacion clave) {
        ParametroLiquidacion p = vigentes.get(clave);
        return p == null ? "" : SelectorMes.nombre(YearMonth.from(p.getDesde()));
    }

    private void mostrarDetalle() {
        ClaveLiquidacion clave = tabla.getSelectionModel().getSelectedItem();
        if (clave == null) {
            return;
        }
        lblNombre.setText(clave.getEtiqueta());
        lblValor.setText(valor(clave));
        String desde = desde(clave);
        lblDesde.setText(desde.isEmpty() ? "Sin valor para " + SelectorMes.nombre(cmbMes.getValue())
            : "Vigente desde " + desde.toLowerCase());
        lblUso.setText(clave.getUso());
        cajaHistorial.getChildren().setAll(todos.stream().filter(p -> p.getClave() == clave)
            .map(ParametrosLiquidacionController::dibujoHistorial).toList());
    }

    private static Node dibujoHistorial(ParametroLiquidacion p) {
        Region espacio = new Region();
        HBox.setHgrow(espacio, Priority.ALWAYS);
        HBox fila = new HBox(6, etiqueta(SelectorMes.nombre(YearMonth.from(p.getDesde())), "nom-tenue"), espacio,
            etiqueta(ParametroLiquidacionService.mostrar(p.getClave(), p.getValor()), "nom-hist-valor"));
        fila.getStyleClass().add("nom-hist-fila");
        return fila;
    }

    // ==================== CAMBIOS ====================

    @FXML
    private void handleNuevo() {
        ponerValorNuevo(tabla.getSelectionModel().getSelectedItem());
    }

    private void ponerValorNuevo(ClaveLiquidacion clave) {
        if (clave != null) {
            pedir(clave, null);
        }
    }

    private void editar(ClaveLiquidacion clave) {
        ParametroLiquidacion actual = vigentes.get(clave);
        if (actual != null) {
            pedir(clave, actual);
        }
    }

    private void eliminar(ClaveLiquidacion clave) {
        ParametroLiquidacion p = vigentes.get(clave);
        if (p == null || !Avisos.confirmar("Eliminar valor", "¿Eliminar «" + clave.getEtiqueta() + "» de "
            + valor(clave) + ", vigente desde " + desde(clave).toLowerCase() + "?\n\n"
            + "Esos meses usarán el valor anterior. Si no hay otro, el informe no se podrá calcular.")) {
            return;
        }
        try {
            servicio.eliminar(p.getId());
            recargar();
            Toast.exito("Valor eliminado", clave.getEtiqueta());
        } catch (Exception e) {
            log.error("No se pudo eliminar el parámetro de la liquidación", e);
            Avisos.mostrar(Alert.AlertType.ERROR, "No se pudo eliminar", CodigoError.texto(e));
        }
    }

    /** Ventana para un valor nuevo ({@code actual} null) o para corregir uno. Con un error, sigue abierta. */
    private void pedir(ClaveLiquidacion clave, ParametroLiquidacion actual) {
        TextField txtValor = new TextField(actual == null ? "" : escrito(clave, actual.getValor()));
        txtValor.setPromptText(clave.esPorcentaje() ? "Porcentaje, por ejemplo 12 o 12,5" : "Pesos, por ejemplo 189.236");
        ComboBox<YearMonth> cmbDesde = new ComboBox<>();
        SelectorMes.configurar(cmbDesde, YearMonth.now().minusYears(3), YearMonth.now().plusYears(1));
        cmbDesde.setMaxWidth(Double.MAX_VALUE);
        cmbDesde.setValue(actual == null ? mesSugerido(clave) : YearMonth.from(actual.getDesde()));
        Label ayuda = etiqueta(actual == null
            ? "En " + SelectorMes.nombre(cmbMes.getValue()).toLowerCase() + " vale: " + valor(clave)
                + ". Los meses anteriores conservan su valor."
            : "Esto corrige el valor ya escrito y cambia los informes de esos meses.", "nom-conserva");
        ayuda.setWrapText(true);
        ayuda.setMaxWidth(Double.MAX_VALUE);
        Label error = etiqueta("", "error-message");
        error.setWrapText(true);
        Visibilidad.mostrar(error, false);
        VBox contenido = new VBox(7, etiqueta(clave.esPorcentaje() ? "Porcentaje:" : "Valor en pesos:", "form-label"),
            txtValor, etiqueta("Desde el mes:", "form-label"), cmbDesde, ayuda, error);
        contenido.setPrefWidth(390);

        Dialog<ButtonType> dialogo = new Dialog<>();
        dialogo.initOwner(tabla.getScene().getWindow());
        dialogo.setTitle(actual == null ? VALOR_NUEVO : "Editar valor");
        dialogo.setHeaderText(clave.getEtiqueta());
        dialogo.getDialogPane().setContent(contenido);
        ButtonType guardar = new ButtonType("Guardar", ButtonBar.ButtonData.OK_DONE);
        dialogo.getDialogPane().getButtonTypes().addAll(guardar, ButtonType.CANCEL);
        dialogo.getDialogPane().lookupButton(guardar).addEventFilter(ActionEvent.ACTION, e -> {
            try {
                guardar(clave, actual, leer(clave, txtValor.getText()), cmbDesde.getValue());
            } catch (Exception ex) {
                log.warn("No se guardó el parámetro de la liquidación", ex);
                error.setText(CodigoError.texto(ex));
                Visibilidad.mostrar(error, true);
                dialogo.getDialogPane().getScene().getWindow().sizeToScene();
                e.consume();
            }
        });
        dialogo.setOnShown(e -> txtValor.requestFocus());
        dialogo.showAndWait();
    }

    /** El mes que se está viendo o, si ya tiene su propio valor, el siguiente. */
    private YearMonth mesSugerido(ClaveLiquidacion clave) {
        YearMonth mes = cmbMes.getValue();
        ParametroLiquidacion p = vigentes.get(clave);
        return p != null && p.getDesde().equals(mes.atDay(1)) ? mes.plusMonths(1) : mes;
    }

    private void guardar(ClaveLiquidacion clave, ParametroLiquidacion actual, BigDecimal valor, YearMonth desde) {
        if (actual == null) {
            servicio.crear(clave, valor, desde);
        } else {
            servicio.actualizar(actual.getId(), valor, desde);
        }
        recargar();
        Toast.exito("Valor guardado", clave.getEtiqueta() + ": " + ParametroLiquidacionService.mostrar(clave, valor)
            + " desde " + SelectorMes.nombre(desde).toLowerCase());
    }

    private static String escrito(ClaveLiquidacion clave, BigDecimal valor) {
        return clave.esPorcentaje() ? ParametroLiquidacionService.numero(valor)
            : ParametroLiquidacionService.mostrar(clave, valor).replace("$", "");
    }

    /** Pesos: el punto separa miles («189.236»). Porcentaje: punto o coma son decimales («12,5»). */
    static BigDecimal leer(ClaveLiquidacion clave, String texto) {
        String limpio = texto == null ? "" : texto.replaceAll("[$%\\s]", "");
        if (clave.esPorcentaje() ? !limpio.matches("\\d{1,3}([.,]\\d{1,2})?")
            : !limpio.matches("\\d{1,10}|\\d{1,3}(\\.\\d{3})+")) {
            throw new RuntimeException(clave.esPorcentaje() ? "Escribe el porcentaje, por ejemplo 12 o 12,5"
                : "Escribe el valor en pesos, sin centavos, por ejemplo 189.236");
        }
        return new BigDecimal(clave.esPorcentaje() ? limpio.replace(',', '.') : limpio.replace(".", ""));
    }
}
