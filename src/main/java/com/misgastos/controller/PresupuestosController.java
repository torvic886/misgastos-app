package com.misgastos.controller;

import com.misgastos.diagnostico.CodigoError;
import com.misgastos.service.PresupuestoService;
import com.misgastos.service.PresupuestoService.EstadoPresupuesto;
import com.misgastos.util.Avisos;
import com.misgastos.util.CampoPesos;
import com.misgastos.util.Toast;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import javafx.fxml.FXML;
import javafx.geometry.HPos;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/** Pantalla "Presupuestos": fija el tope mensual de cada categoría. Solo administradores. */
@Slf4j
@Component
public class PresupuestosController {

    private static final Locale CO = new Locale("es", "CO");
    private static final BigDecimal CIEN = BigDecimal.valueOf(100);

    /** Los mismos límites con los que PresupuestoService avisa al registrar un gasto (PRE-002). */
    enum Uso {
        BIEN("Bien", "pre-bien"), CERCA("Cerca del tope", "pre-cerca"), PASADO("Pasado", "pre-pasado");

        final String texto;
        final String estilo;

        Uso(String texto, String estilo) {
            this.texto = texto;
            this.estilo = estilo;
        }

        static Uso de(EstadoPresupuesto e) {
            return alcanza(e, 100) ? PASADO : alcanza(e, 80) ? CERCA : BIEN;
        }
    }

    @FXML private Label lblMes;
    @FXML private Label lblConTope;
    @FXML private Label lblUsoTotal;
    @FXML private Label lblCerca;
    @FXML private Label lblPasadas;
    @FXML private ToggleButton tglTodas;
    @FXML private ToggleButton tglConTope;
    @FXML private ToggleButton tglSinTope;
    @FXML private StackPane boxEncabezado;
    @FXML private VBox boxFilas;

    @Autowired
    private PresupuestoService presupuestoService;

    private List<EstadoPresupuesto> estados = List.of();
    private Map<Long, BigDecimal> gastadoMesPasado = new HashMap<>();
    /** Categoría cuyo tope se está escribiendo; null si ninguna. */
    private Long editando;
    private TextField campoTope;
    private Label lblErrorTope;

    @FXML
    public void initialize() {
        editando = null;
        configurarFiltros();
        mostrarMes();
        mostrarEncabezado();
        recargar();
    }

    private void configurarFiltros() {
        ToggleGroup filtros = new ToggleGroup();
        filtros.getToggles().addAll(tglTodas, tglConTope, tglSinTope);
        filtros.selectedToggleProperty().addListener((obs, antes, ahora) -> {
            if (ahora == null) {
                antes.setSelected(true); // siempre queda uno elegido
                return;
            }
            editando = null;
            pintarFilas();
        });
    }

    private void mostrarMes() {
        String mes = LocalDate.now().format(DateTimeFormatter.ofPattern("MMMM yyyy", CO));
        lblMes.setText(mes.substring(0, 1).toUpperCase(CO) + mes.substring(1)
                + " · El programa avisa al llegar al 80 % y al pasarse");
    }

    private void mostrarEncabezado() {
        GridPane titulos = fila(new Label("Categoría"), new Label("Uso"), new Label("Gastado"),
                new Label("Tope"), new Label("Queda"), new Region());
        boxEncabezado.getChildren().setAll(titulos);
    }

    private void recargar() {
        LocalDate hoy = LocalDate.now();
        estados = presupuestoService.estadoDelMes(hoy);
        gastadoMesPasado = new HashMap<>();
        for (EstadoPresupuesto e : presupuestoService.estadoDelMes(hoy.minusMonths(1))) {
            gastadoMesPasado.put(e.categoriaId(), e.gastado());
        }
        pintarResumen();
        pintarFilas();
    }

    // ==================== RESUMEN Y FILAS ====================

    private void pintarResumen() {
        List<EstadoPresupuesto> conTope = conTope();
        BigDecimal topes = sumar(conTope, true);
        long cerca = conTope.stream().filter(e -> Uso.de(e) == Uso.CERCA).count();
        long pasadas = conTope.stream().filter(e -> Uso.de(e) == Uso.PASADO).count();
        lblConTope.setText(conTope.size() + " de " + estados.size());
        lblUsoTotal.setText(topes.signum() == 0 ? "—"
                : sumar(conTope, false).multiply(CIEN).divide(topes, 0, RoundingMode.HALF_UP) + " %");
        lblCerca.setText(String.valueOf(cerca));
        lblPasadas.setText(String.valueOf(pasadas));
        marcar(lblCerca, Uso.CERCA.estilo, cerca > 0);
        marcar(lblPasadas, Uso.PASADO.estilo, pasadas > 0);
    }

    private void pintarFilas() {
        campoTope = null;
        boxFilas.getChildren().clear();
        if (estados.isEmpty()) {
            boxFilas.getChildren().add(nota("No hay categorías todavía"));
            return;
        }
        List<EstadoPresupuesto> conTope = conTope();
        List<EstadoPresupuesto> sinTope = estados.stream().filter(e -> !e.tieneTope()).toList();
        if (!tglSinTope.isSelected()) {
            grupo("Con tope (" + conTope.size() + ")", conTope,
                    "Todavía no hay topes. Pulsa «Fijar tope» en las categorías que quieras controlar.");
        }
        if (!tglConTope.isSelected()) {
            grupo("Sin tope (" + sinTope.size() + ")", sinTope, "Todas las categorías tienen tope.");
        }
        if (campoTope != null) {
            campoTope.requestFocus();
            campoTope.selectAll();
        }
    }

    private void grupo(String titulo, List<EstadoPresupuesto> filas, String siVacio) {
        Label etiqueta = new Label(titulo);
        etiqueta.getStyleClass().add("pre-grupo");
        boxFilas.getChildren().add(etiqueta);
        if (filas.isEmpty()) {
            boxFilas.getChildren().add(nota(siVacio));
        }
        for (EstadoPresupuesto e : filas) {
            boxFilas.getChildren().add(e.categoriaId().equals(editando) ? filaEditable(e) : filaNormal(e));
        }
    }

    private Node filaNormal(EstadoPresupuesto e) {
        Label nombre = new Label(e.categoria());
        nombre.getStyleClass().add("pre-nombre");
        nombre.setTooltip(new Tooltip(e.categoria()));

        BigDecimal queda = e.tieneTope() ? e.tope().subtract(e.gastado()) : null;
        Label lblQueda = new Label(queda == null ? "—" : dinero(queda));
        marcar(lblQueda, Uso.PASADO.estilo, queda != null && queda.signum() < 0);

        Button accion = new Button(e.tieneTope() ? "Cambiar" : "Fijar tope");
        accion.getStyleClass().add(e.tieneTope() ? "pre-boton" : "pre-boton-suave");
        accion.setMaxWidth(Double.MAX_VALUE);
        accion.setAccessibleText(accion.getText() + ": " + e.categoria());
        accion.setOnAction(ev -> editar(e.categoriaId()));

        GridPane fila = fila(nombre, uso(e), new Label(dinero(e.gastado())),
                new Label(e.tieneTope() ? dinero(e.tope()) : "—"), lblQueda, accion);
        fila.getStyleClass().add("pre-fila");
        return fila;
    }

    /** Barra y texto: el estado nunca depende solo del color. */
    private Node uso(EstadoPresupuesto e) {
        if (!e.tieneTope()) {
            Label sin = new Label("Sin tope");
            sin.getStyleClass().add("pre-sin-tope");
            return sin;
        }
        Uso uso = Uso.de(e);
        Region relleno = new Region();
        relleno.getStyleClass().addAll("pre-relleno", uso.estilo);
        StackPane barra = new StackPane(relleno);
        barra.getStyleClass().add("pre-barra");
        barra.setAlignment(Pos.CENTER_LEFT);
        double parte = Math.max(0, Math.min(1, e.porcentaje() / 100));
        relleno.maxWidthProperty().bind(barra.widthProperty().multiply(parte));

        Label texto = new Label(porcentaje(e, uso) + " % · " + uso.texto);
        texto.getStyleClass().addAll("pre-uso", uso.estilo);
        return new VBox(4, barra, texto);
    }

    /** Redondeado, pero sin decir «80» ni «100» si todavía no se llega a ese límite. */
    private static long porcentaje(EstadoPresupuesto e, Uso uso) {
        long redondeado = Math.round(e.porcentaje());
        return uso == Uso.BIEN ? Math.min(redondeado, 79) : uso == Uso.CERCA ? Math.min(redondeado, 99) : redondeado;
    }

    private Node filaEditable(EstadoPresupuesto e) {
        Label nombre = new Label(e.categoria());
        nombre.getStyleClass().add("pre-nombre");
        campoTope = new TextField();
        campoTope.setPromptText("500.000");
        campoTope.setAccessibleText("Tope mensual de " + e.categoria() + " en pesos");
        CampoPesos.aplicar(campoTope);
        if (e.tieneTope()) {
            campoTope.setText(e.tope().toBigInteger().toString());
        }
        campoTope.setPrefWidth(140);
        campoTope.setOnAction(ev -> guardarTope());
        campoTope.setOnKeyPressed(ev -> {
            if (ev.getCode() == KeyCode.ESCAPE) {
                ev.consume();
                editar(null);
            }
        });
        lblErrorTope = new Label();
        lblErrorTope.getStyleClass().add("pre-pasado");
        campoTope.textProperty().addListener((obs, antes, ahora) -> lblErrorTope.setText(""));

        FlowPane caja = new FlowPane(8, 8, nombre, new Label("Tope mensual  $"), campoTope,
                boton("Guardar", "primary-button", this::guardarTope), boton("Cancelar", "pre-boton", () -> editar(null)));
        if (e.tieneTope()) {
            caja.getChildren().add(boton("Quitar tope", "pre-boton-quitar", this::quitarTope));
        }
        Label mesPasado = new Label("Mes pasado: "
                + dinero(gastadoMesPasado.getOrDefault(e.categoriaId(), BigDecimal.ZERO)));
        mesPasado.getStyleClass().add("pre-sin-tope");
        caja.getChildren().addAll(mesPasado, lblErrorTope);
        caja.setAlignment(Pos.CENTER_LEFT);
        caja.getStyleClass().add("pre-edicion");
        return caja;
    }

    // ==================== ACCIONES ====================

    private void editar(Long categoriaId) {
        editando = categoriaId;
        pintarFilas();
    }

    private void guardarTope() {
        String soloNumeros = campoTope.getText() == null ? "" : campoTope.getText().replaceAll("[^0-9]", "");
        if (soloNumeros.isEmpty() || new BigDecimal(soloNumeros).signum() <= 0) {
            lblErrorTope.setText("Escribe un valor mayor que cero");
            campoTope.requestFocus();
            return;
        }
        Long id = editando;
        try {
            presupuestoService.fijarTope(id, new BigDecimal(soloNumeros));
            editando = null;
            recargar();
            Toast.exito("Tope guardado", null);
        } catch (Exception e) {
            log.error("No se pudo fijar el tope de la categoría {}", id, e);
            Avisos.mostrar(Alert.AlertType.ERROR, "No se pudo guardar", "Motivo: " + CodigoError.texto(e));
        }
    }

    private void quitarTope() {
        Long id = editando;
        try {
            presupuestoService.quitarTope(id);
            editando = null;
            recargar();
            Toast.exito("Tope quitado", null);
        } catch (Exception e) {
            log.error("No se pudo quitar el tope de la categoría {}", id, e);
            Avisos.mostrar(Alert.AlertType.ERROR, "No se pudo quitar", "Motivo: " + CodigoError.texto(e));
        }
    }

    // ==================== AUXILIARES ====================

    /** Las que tienen tope, de la más usada a la menos usada. */
    private List<EstadoPresupuesto> conTope() {
        return estados.stream().filter(EstadoPresupuesto::tieneTope)
                .sorted(Comparator.comparing((EstadoPresupuesto e) ->
                        e.gastado().divide(e.tope(), 8, RoundingMode.HALF_UP)).reversed()).toList();
    }

    private static BigDecimal sumar(List<EstadoPresupuesto> filas, boolean topes) {
        return filas.stream().map(e -> topes ? e.tope() : e.gastado()).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static boolean alcanza(EstadoPresupuesto e, int porcentaje) {
        return e.gastado().multiply(CIEN).compareTo(e.tope().multiply(BigDecimal.valueOf(porcentaje))) >= 0;
    }

    /** Todas las filas usan los mismos anchos, así las columnas quedan alineadas. */
    private static GridPane fila(Node... celdas) {
        GridPane fila = new GridPane();
        fila.setHgap(16);
        for (int i = 0; i < celdas.length; i++) {
            boolean crece = i < 2;
            double ancho = crece ? 240 : 110;
            ColumnConstraints columna = new ColumnConstraints(crece ? 130 : ancho, ancho, crece ? Double.MAX_VALUE : ancho);
            columna.setHgrow(crece ? Priority.ALWAYS : Priority.NEVER);
            columna.setHalignment(i >= 2 && i <= 4 ? HPos.RIGHT : HPos.LEFT);
            fila.getColumnConstraints().add(columna);
            fila.add(celdas[i], i, 0);
        }
        return fila;
    }

    private static Button boton(String texto, String estilo, Runnable accion) {
        Button boton = new Button(texto);
        boton.getStyleClass().add(estilo);
        boton.setMinWidth(Region.USE_PREF_SIZE);
        boton.setOnAction(ev -> accion.run());
        return boton;
    }

    private static Label nota(String texto) {
        Label nota = new Label(texto);
        nota.setMaxWidth(Double.MAX_VALUE);
        nota.getStyleClass().add("pre-nota");
        return nota;
    }

    private static void marcar(Label etiqueta, String estilo, boolean poner) {
        etiqueta.getStyleClass().remove(estilo);
        if (poner) {
            etiqueta.getStyleClass().add(estilo);
        }
    }

    private static String dinero(BigDecimal v) {
        NumberFormat f = NumberFormat.getInstance(CO);
        f.setMaximumFractionDigits(0);
        return (v.signum() < 0 ? "-$ " : "$ ") + f.format(v.abs());
    }
}
