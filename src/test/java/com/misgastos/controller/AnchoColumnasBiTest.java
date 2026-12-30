package com.misgastos.controller;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import javafx.application.Platform;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.geometry.Orientation;
import javafx.scene.Scene;
import javafx.scene.control.ScrollBar;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.layout.StackPane;
import javafx.scene.text.Font;
import javafx.scene.text.Text;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * Tablas de inteligencia de negocios: la última columna de «Máquinas» quedaba fuera de la vista sin barra
 * horizontal, y la «Lectura» de Correlación se cortaba con «…» (2026-12-17). Datos inventados; las tablas
 * se dibujan en memoria, sin abrir ventanas.
 */
class AnchoColumnasBiTest {

    private static boolean hayPantalla;

    @BeforeAll
    static void iniciar() {
        try {
            Platform.startup(() -> { });
            hayPantalla = true;
        } catch (IllegalStateException yaIniciado) {
            hayPantalla = true;
        } catch (Throwable sinPantalla) {
            hayPantalla = false;
        }
        if (hayPantalla) {
            Platform.setImplicitExit(false);
        }
    }

    private static void enFx(Runnable r) throws Exception {
        CountDownLatch listo = new CountDownLatch(1);
        AtomicReference<Throwable> error = new AtomicReference<>();
        Platform.runLater(() -> {
            try {
                r.run();
            } catch (Throwable t) {
                error.set(t);
            }
            listo.countDown();
        });
        assertTrue(listo.await(20, TimeUnit.SECONDS), "la pantalla no respondió");
        if (error.get() != null) {
            throw new AssertionError(error.get());
        }
    }

    private static TableView<String[]> tabla(int columnas, String textoLargo) {
        TableView<String[]> t = new TableView<>(FXCollections.observableArrayList(List.<String[]>of(new String[] { "x" })));
        for (int i = 0; i < columnas; i++) {
            int k = i;
            TableColumn<String[], String> c = new TableColumn<>("Columna " + (i + 1));
            c.setCellValueFactory(d -> new SimpleStringProperty(k == columnas - 1 ? textoLargo : "$ 1.234.567"));
            t.getColumns().add(c);
        }
        return t;
    }

    /** Dibuja la tabla en una escena de ese ancho (sin mostrarla) y devuelve si tiene barra horizontal. */
    private static boolean barraHorizontal(TableView<?> t, double ancho) {
        Scene escena = new Scene(new StackPane(t), ancho, 300);
        escena.getStylesheets().add(AnchoColumnasBiTest.class.getResource("/css/styles.css").toExternalForm());
        escena.snapshot(null);
        escena.snapshot(null);
        return t.lookupAll(".scroll-bar").stream().map(n -> (ScrollBar) n)
                .anyMatch(b -> b.getOrientation() == Orientation.HORIZONTAL && b.isVisible());
    }

    @Test
    void enTableroSiLasColumnasNoCabenApareceLaBarra() throws Exception {
        assumeTrue(hayPantalla, "JavaFX no disponible en este equipo");
        boolean[] r = new boolean[4];
        enFx(() -> {
            TableView<String[]> angosta = tabla(14, "$ 9.999.999");
            BiTableroController.anchoSegunTexto(angosta);
            r[0] = barraHorizontal(angosta, 700);
            r[1] = angosta.getColumnResizePolicy() == TableView.UNCONSTRAINED_RESIZE_POLICY;
            TableView<String[]> ancha = tabla(14, "$ 9.999.999");
            BiTableroController.anchoSegunTexto(ancha);
            r[2] = barraHorizontal(ancha, 2400);
            r[3] = ancha.getColumnResizePolicy() == TableView.CONSTRAINED_RESIZE_POLICY;
        });
        assertTrue(r[0], "con 14 columnas en 700 px debe aparecer la barra para llegar a la última");
        assertTrue(r[1], "sin espacio no se ajusta al ancho");
        assertTrue(!r[2], "si caben, no hay barra");
        assertTrue(r[3], "si caben, se reparten el ancho");
    }

    @Test
    void enAnalisisLaLecturaNoSeCorta() throws Exception {
        assumeTrue(hayPantalla, "JavaFX no disponible en este equipo");
        String lectura = "Asociación moderada positiva; podría ser azar (p ≥ 0,05) · muestra pequeña";
        double[] anchos = new double[2];
        enFx(() -> {
            TableView<String[]> t = tabla(7, lectura);
            ReflectionTestUtils.invokeMethod(BiAnalisisController.class, "anchos", t,
                    new double[] { 0.3, 0.04, 0.07, 0.06, 0.08, 0.06, 0.39 });
            barraHorizontal(t, 900);
            TableColumn<String[], ?> ultima = t.getColumns().get(6);
            Text medida = new Text(lectura);
            medida.setFont(Font.font("Segoe UI", 12.5));
            anchos[0] = ultima.getWidth();
            anchos[1] = medida.getLayoutBounds().getWidth();
        });
        assertTrue(anchos[0] >= anchos[1] + 10, "la lectura mide " + anchos[0] + " y su texto " + anchos[1]);
    }
}
