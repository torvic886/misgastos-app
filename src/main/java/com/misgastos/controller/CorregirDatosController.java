package com.misgastos.controller;

import com.misgastos.diagnostico.CodigoError;
import com.misgastos.service.CorreccionDatosService.Campo;
import com.misgastos.service.CorreccionDatosService.Resultado;
import com.misgastos.service.CorreccionDatosService.ValorConteo;
import com.misgastos.service.CorreccionDatosService;
import com.misgastos.util.Avisos;
import com.misgastos.util.TextoSospechoso.Sugerencia;
import com.misgastos.util.TextoSospechoso;
import com.misgastos.util.Visibilidad;
import java.text.NumberFormat;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.beans.property.SimpleLongProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.collections.transformation.SortedList;
import javafx.css.PseudoClass;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * Pantalla "Corregir datos": lista los valores distintos de un campo de los
 * gastos (producto o nombre de la persona) con su cantidad, y permite
 * reemplazar uno o varios mal escritos por el texto correcto.
 * Antes de aplicar muestra cuántos gastos cambiarán y pide confirmación.
 */
@Component
public class CorregirDatosController {

    private static final Logger log = LoggerFactory.getLogger(CorregirDatosController.class);

    private static final PseudoClass ELEGIDA = PseudoClass.getPseudoClass("elegida");

    @FXML private Button btnProducto;
    @FXML private Button btnPersona;
    @FXML private Button btnTodos;
    @FXML private Button btnRevisar;
    @FXML private Label lblCuantos;
    @FXML private Label lblElegidos;
    @FXML private VBox cajaPasos;
    @FXML private VBox cajaElegidos;
    @FXML private VBox listaElegidos;
    @FXML private TableColumn<ValorConteo, Void> colElegir;
    @FXML private TextField txtBuscar;
    @FXML private Label lblResumen;
    @FXML private TableView<ValorConteo> tablaValores;
    @FXML private TableColumn<ValorConteo, String> colValor;
    @FXML private TableColumn<ValorConteo, Number> colCantidad;
    @FXML private TableColumn<ValorConteo, Number> colTotal;
    @FXML private TextField txtCorrecto;
    @FXML private CheckBox chkClientes;
    @FXML private Label lblAviso;
    @FXML private Button btnAplicar;

    @Autowired private CorreccionDatosService servicio;

    private final ObservableList<ValorConteo> maestro = FXCollections.observableArrayList();
    private FilteredList<ValorConteo> filtrados;
    private String ultimoAutorelleno = "";
    private Campo campo = Campo.PRODUCTO;
    private boolean soloRevisar;
    /** Lo marcado, en el orden en que se marcó. Se conserva al buscar o filtrar: se ve a la derecha. */
    private final Map<String, ValorConteo> elegidos = new LinkedHashMap<>();
    private Map<String, Sugerencia> sugerencias = Map.of();

    @FXML
    public void initialize() {
        configurarColumnasBasicas();
        configurarColumnaTotal();
        configurarColumnaValorConAviso();
        configurarOrdenYItems();
        configurarBusqueda();
        configurarEleccion();
        txtCorrecto.textProperty().addListener((obs, a, b) -> actualizarAviso());
        cargar();
    }
    

    private void configurarColumnasBasicas() {
        colValor.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().valor()));
        colCantidad.setCellValueFactory(c -> new SimpleLongProperty(c.getValue().cantidad()));
    }

    private void configurarColumnaTotal() {
        NumberFormat peso = NumberFormat.getCurrencyInstance(new Locale("es", "CO"));
        peso.setMaximumFractionDigits(0);
        colTotal.setCellValueFactory(c -> new SimpleDoubleProperty(c.getValue().total()));
        colTotal.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(Number valor, boolean vacio) {
                super.updateItem(valor, vacio);
                setText(vacio || valor == null ? null : peso.format(valor.doubleValue()));
            }
        });
    }

    private void configurarColumnaValorConAviso() {
        // La etiqueta dice por qué conviene revisar el valor; los espacios de más a simple vista no se notan
        colValor.setCellFactory(col -> new TableCell<>() {
            private final Label etiqueta = new Label();
            {
                etiqueta.getStyleClass().add("insignia");
                etiqueta.setMinWidth(Region.USE_PREF_SIZE);
                setContentDisplay(ContentDisplay.RIGHT);
                setGraphicTextGap(10);
            }

            @Override
            protected void updateItem(String valor, boolean vacio) {
                super.updateItem(valor, vacio);
                Sugerencia s = vacio || valor == null ? null : sugerencias.get(valor);
                setText(vacio ? null : valor);
                setGraphic(s == null ? null : etiqueta);
                if (s != null) {
                    etiqueta.setText(s.etiqueta());
                    etiqueta.getStyleClass().removeAll("cor-parecido", "cor-revisar");
                    etiqueta.getStyleClass().add(s.etiqueta().startsWith("Parecido") ? "cor-parecido" : "cor-revisar");
                }
            }
        });
    }

    private void configurarOrdenYItems() {
        filtrados = new FilteredList<>(maestro, v -> true);
        SortedList<ValorConteo> ordenados = new SortedList<>(filtrados);
        ordenados.comparatorProperty().bind(tablaValores.comparatorProperty());
        tablaValores.setItems(ordenados);
        tablaValores.setPlaceholder(new Label("No hay valores para mostrar."));
    }

    private void configurarBusqueda() {
        txtBuscar.textProperty().addListener((obs, a, b) -> filtrar());
    }

    private void filtrar() {
        String t = txtBuscar.getText() == null ? "" : txtBuscar.getText().trim().toLowerCase();
        filtrados.setPredicate(v -> (t.isEmpty() || v.valor().toLowerCase().contains(t))
            && (!soloRevisar || sugerencias.containsKey(v.valor())));
        actualizarResumen();
    }

    @FXML
    private void handleProducto() {
        cambiarCampo(Campo.PRODUCTO);
    }

    @FXML
    private void handlePersona() {
        cambiarCampo(Campo.NOMBRE_PERSONA);
    }

    private void cambiarCampo(Campo nuevo) {
        if (campo != nuevo) {
            log.debug("Campo a corregir: {}", nuevo);
            campo = nuevo;
            cargar();
        }
    }

    @FXML
    private void handleTodos() {
        soloRevisar = false;
        filtrar();
    }

    @FXML
    private void handleRevisar() {
        soloRevisar = true;
        filtrar();
    }

    private static void marcar(Button boton, boolean activo) {
        boton.getStyleClass().remove("seg-activo");
        if (activo) {
            boton.getStyleClass().add("seg-activo");
        }
    }

    /** Un clic en la fila, o la barra espaciadora, la marca o la desmarca; no hace falta Ctrl. */
    private void configurarEleccion() {
        colElegir.setCellFactory(col -> new TableCell<>() {
            private final CheckBox casilla = new CheckBox();
            {
                casilla.setMouseTransparent(true);
                casilla.setFocusTraversable(false);
            }

            @Override
            protected void updateItem(Void nada, boolean vacio) {
                super.updateItem(nada, vacio);
                ValorConteo v = vacio || getTableRow() == null ? null : getTableRow().getItem();
                setGraphic(v == null ? null : casilla);
                casilla.setSelected(v != null && elegidos.containsKey(v.valor()));
            }
        });
        tablaValores.setRowFactory(tabla -> {
            TableRow<ValorConteo> fila = new TableRow<>() {
                @Override
                protected void updateItem(ValorConteo v, boolean vacio) {
                    super.updateItem(v, vacio);
                    pseudoClassStateChanged(ELEGIDA, !vacio && v != null && elegidos.containsKey(v.valor()));
                }
            };
            fila.setOnMouseClicked(e -> {
                if (e.getButton() == MouseButton.PRIMARY && !fila.isEmpty()) {
                    alternar(fila.getItem());
                }
            });
            return fila;
        });
        tablaValores.addEventHandler(KeyEvent.KEY_PRESSED, e -> {
            ValorConteo v = tablaValores.getFocusModel().getFocusedItem();
            if (e.getCode() == KeyCode.SPACE && v != null) {
                alternar(v);
                e.consume();
            }
        });
    }

    private void alternar(ValorConteo v) {
        if (elegidos.remove(v.valor()) == null) {
            elegidos.put(v.valor(), v);
        }
        tablaValores.refresh();
        alCambiarSeleccion();
    }

    private void mostrarElegidos() {
        boolean hay = !elegidos.isEmpty();
        Visibilidad.mostrar(cajaPasos, !hay);
        Visibilidad.mostrar(cajaElegidos, hay);
        lblElegidos.setText("Elegidos (" + elegidos.size() + ")");
        lblCuantos.setText(hay ? elegidos.size() + (elegidos.size() == 1 ? " elegido" : " elegidos") : "Ninguno elegido");
        listaElegidos.getChildren().setAll(elegidos.values().stream().map(this::filaElegida).toList());
    }

    private HBox filaElegida(ValorConteo v) {
        Label nombre = new Label(v.valor());
        nombre.setMinWidth(0);
        nombre.getStyleClass().add("cor-nombre");
        Region espacio = new Region();
        HBox.setHgrow(espacio, Priority.ALWAYS);
        Label usos = new Label(v.cantidad() + (v.cantidad() == 1 ? " gasto" : " gastos"));
        usos.getStyleClass().add("cor-paso");
        usos.setMinWidth(Region.USE_PREF_SIZE);
        Button quitar = new Button("✕");
        quitar.getStyleClass().add("cor-quitar");
        quitar.setMinWidth(Region.USE_PREF_SIZE);
        quitar.setAccessibleText("Quitar " + v.valor());
        quitar.setOnAction(e -> alternar(v));
        HBox fila = new HBox(6, nombre, espacio, usos, quitar);
        fila.setAlignment(Pos.CENTER_LEFT);
        fila.getStyleClass().add("cor-elegido");
        return fila;
    }

    private Campo campo() {
        return campo;
    }

    private void cargar() {
        List<ValorConteo> valores = servicio.listar(campo());
        sugerencias = TextoSospechoso.revisar(valores, ValorConteo::valor, ValorConteo::cantidad);
        elegidos.clear();
        maestro.setAll(valores);
        marcar(btnProducto, campo == Campo.PRODUCTO);
        marcar(btnPersona, campo == Campo.NOMBRE_PERSONA);
        chkClientes.setVisible(campo() == Campo.NOMBRE_PERSONA);
        chkClientes.setManaged(campo() == Campo.NOMBRE_PERSONA);
        chkClientes.setSelected(true);
        txtCorrecto.clear();
        ultimoAutorelleno = "";
        filtrar();
        mostrarElegidos();
        actualizarAviso();
    }

    private void actualizarResumen() {
        marcar(btnTodos, !soloRevisar);
        marcar(btnRevisar, soloRevisar);
        btnTodos.setText("Todos (" + maestro.size() + ")");
        btnRevisar.setText("Por revisar (" + sugerencias.size() + ")");
        lblResumen.setText(filtrados.size() + " de " + maestro.size()
            + (campo == Campo.PRODUCTO ? " productos" : " nombres"));
    }

    private List<String> valoresSeleccionados() {
        return List.copyOf(elegidos.keySet());
    }

    /** Si todavía no escribiste nada propio, sugiere el más usado de los elegidos, o aquel al que se parece. */
    private void alCambiarSeleccion() {
        mostrarElegidos();
        List<ValorConteo> sel = List.copyOf(elegidos.values());
        String actual = txtCorrecto.getText() == null ? "" : txtCorrecto.getText();
        if (!sel.isEmpty() && (actual.isEmpty() || actual.equals(ultimoAutorelleno))) {
            String sugerido = sel.stream()
                .max(Comparator.comparingLong(ValorConteo::cantidad))
                .map(this::sugerido).orElse("");
            ultimoAutorelleno = sugerido;
            txtCorrecto.setText(sugerido);
        }
        actualizarAviso();
    }

    private String sugerido(ValorConteo v) {
        Sugerencia s = sugerencias.get(v.valor());
        return s != null && s.parecido() != null ? s.parecido() : TextoSospechoso.sinEspaciosDeMas(v.valor());
    }

    private void actualizarAviso() {
        lblAviso.getStyleClass().remove("cor-listo");
        List<String> valores = valoresSeleccionados();
        String nuevo = txtCorrecto.getText() == null ? "" : txtCorrecto.getText();
        // Sin nada elegido ya están los tres pasos
        Visibilidad.mostrar(lblAviso, !valores.isEmpty());
        if (valores.isEmpty() || nuevo.trim().isEmpty()) {
            lblAviso.setText("Selecciona uno o más valores y escribe el texto correcto.");
            btnAplicar.setDisable(true);
            return;
        }
        long afectados = servicio.contarAfectados(campo(), valores, nuevo);
        StringBuilder sb = new StringBuilder();
        if (afectados == 0 && campo() != Campo.NOMBRE_PERSONA) {
            sb.append("Sin cambios: ya está escrito así.");
        } else {
            sb.append(afectados == 1 ? "Se cambiará 1 gasto a «" : "Se cambiarán " + afectados + " gastos a «")
              .append(nuevo.replaceAll("\\s+", " ").trim()).append("». También cuenta los de la papelera.");
        }
        if (campo() == Campo.NOMBRE_PERSONA) {
            int cedulas = servicio.contarCedulas(valores);
            sb.append("\nCédulas distintas afectadas: ").append(cedulas).append(".");
            if (cedulas > 1) {
                sb.append(" Revisa que sea la misma persona.");
            }
        }
        lblAviso.setText(sb.toString());
        btnAplicar.setDisable(afectados == 0 && campo() != Campo.NOMBRE_PERSONA);
        if (afectados > 0) {
            lblAviso.getStyleClass().add("cor-listo");
        }
    }

    @FXML
    public void handleAplicar() {
        List<String> valores = List.copyOf(valoresSeleccionados());
        String nuevo = txtCorrecto.getText();
        if (valores.isEmpty()) {
            mostrar(Alert.AlertType.INFORMATION, "Corregir datos", "Selecciona uno o más valores de la lista.");
            return;
        }

        long afectados = servicio.contarAfectados(campo(), valores, nuevo);
        Optional<ButtonType> resp = mostrar(Alert.AlertType.CONFIRMATION, "Confirmar corrección",
            "Se cambiarán " + afectados + " gasto(s) (incluidos los de la papelera) para que "
            + campo().toString().toLowerCase() + " quede como:\n\n«"
            + nuevo.replaceAll("\\s+", " ").trim() + "»\n\n¿Continuar?");
        if (resp.isEmpty() || resp.get() != ButtonType.OK) {
            log.info("Corrección de datos cancelada por el usuario");
            return;
        }

        try {
            Resultado r = servicio.corregir(campo(), valores, nuevo, chkClientes.isSelected());
            String msg = "Se corrigieron " + r.gastos() + " gasto(s).";
            if (campo() == Campo.NOMBRE_PERSONA && chkClientes.isSelected()) {
                msg += "\nSe actualizaron " + r.clientes() + " cliente(s) en la lista de Clientes.";
            }
            cargar();
            mostrar(Alert.AlertType.INFORMATION, "Corrección lista", msg);
        } catch (IllegalArgumentException ex) {
            log.warn("Corrección de datos rechazada: {}", ex.getMessage());
            mostrar(Alert.AlertType.WARNING, "No se pudo corregir", CodigoError.texto(ex));
        } catch (Exception ex) {
            log.error("No se pudo aplicar la corrección de datos", ex);
            mostrar(Alert.AlertType.ERROR, "No se pudo corregir",
                "No se guardó ningún cambio. Revisa el registro de errores.");
        }
    }

    @FXML
    public void handleLimpiar() {
        elegidos.clear();
        tablaValores.refresh();
        txtCorrecto.clear();
        ultimoAutorelleno = "";
        txtBuscar.clear();
        soloRevisar = false;
        filtrar();
        mostrarElegidos();
        actualizarAviso();
    }

    private Optional<ButtonType> mostrar(Alert.AlertType tipo, String titulo, String mensaje) {
        return Avisos.mostrar(tipo, titulo, mensaje);
    }
}