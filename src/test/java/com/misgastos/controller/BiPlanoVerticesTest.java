package com.misgastos.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.misgastos.service.PlanoService;
import com.misgastos.service.PlanoService.EstadoPlano;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import javafx.application.Platform;
import javafx.event.Event;
import javafx.event.EventType;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Point2D;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.ToggleButton;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Pane;
import javafx.scene.shape.Polygon;
import javafx.stage.Stage;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

/** Doble clic en el borde de un elemento fijo agrega un punto (modo estructural y «Vértices»). Plano inventado. */
class BiPlanoVerticesTest {

    private static boolean javafx;

    @BeforeAll
    static void iniciar() {
        try {
            Platform.startup(() -> { });
            javafx = true;
        } catch (IllegalStateException yaIniciado) {
            javafx = true;
        } catch (Throwable sinPantalla) {
            javafx = false;
        }
        if (javafx) {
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

    /** El grupo del contorno: el único polígono sin relleno y con borde grueso. */
    private static Group contorno(Pane plano) {
        for (Node n : plano.getChildren()) {
            if (n instanceof Group g && !g.getChildren().isEmpty() && g.getChildren().get(0) instanceof Polygon p
                    && p.getFill() == null && p.getStrokeWidth() >= 4) {
                return g;
            }
        }
        return null;
    }

    private static void clic(Node n, Point2D enEscena, EventType<MouseEvent> t, int veces) {
        Event.fireEvent(n, new MouseEvent(t, enEscena.getX(), enEscena.getY(), enEscena.getX(), enEscena.getY(), MouseButton.PRIMARY, veces,
                false, false, false, false, true, false, false, true, false, true, null));
    }

    @Test
    void dobleClicEnElContornoAgregaUnPunto() throws Exception {
        assumeTrue(javafx, "JavaFX no disponible en este equipo");
        PlanoService servicio = mock(PlanoService.class);
        when(servicio.cargar()).thenReturn(Optional.of(new EstadoPlano(1L, "Plano inicial", LocalDate.of(2026, 12, 1),
                PlanoService.elementosIniciales(), PlanoService.zonasIniciales(), List.of(), List.of(), 8, true, false)));
        AtomicReference<BiPlanoController> ctl = new AtomicReference<>();
        AtomicReference<Stage> ventana = new AtomicReference<>();
        AtomicReference<Parent> raiz = new AtomicReference<>();
        enFx(() -> {
            try {
                FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/bi-plano.fxml"));
                loader.setControllerFactory(c -> {
                    BiPlanoController b = new BiPlanoController();
                    ReflectionTestUtils.setField(b, "planoService", servicio);
                    ctl.set(b);
                    return b;
                });
                raiz.set(loader.load());
                Stage st = new Stage();
                st.setScene(new Scene(raiz.get(), 1300, 850));
                st.show();
                ventana.set(st);
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        });
        Thread.sleep(2000);
        try {
            Pane plano = (Pane) ReflectionTestUtils.getField(ctl.get(), "plano");
            int[] puntos = new int[2];
            enFx(() -> ((ToggleButton) raiz.get().lookup("#tglEstructural")).setSelected(true));
            // Un clic sobre la línea lo elige; luego «Vértices» y doble clic en la mitad de un lado
            Point2D[] medio = new Point2D[1];
            enFx(() -> {
                Group g = contorno(plano);
                assertNotNull(g, "no se encontró el contorno");
                Polygon p = (Polygon) g.getChildren().get(0);
                puntos[0] = p.getPoints().size() / 2;
                double x = (p.getPoints().get(0) + p.getPoints().get(2)) / 2;
                double y = (p.getPoints().get(1) + p.getPoints().get(3)) / 2;
                medio[0] = p.localToScene(x, y);
                clic(g, medio[0], MouseEvent.MOUSE_PRESSED, 1);
                clic(g, medio[0], MouseEvent.MOUSE_RELEASED, 1);
            });
            enFx(() -> ((ToggleButton) raiz.get().lookup("#tglVertices")).setSelected(true));
            Thread.sleep(500);
            enFx(() -> {
                Group g = contorno(plano);
                // El punto se calcula otra vez: el zoom pudo terminar de ajustarse entre tanto
                Polygon p = (Polygon) g.getChildren().get(0);
                medio[0] = p.localToScene((p.getPoints().get(0) + p.getPoints().get(2)) / 2,
                        (p.getPoints().get(1) + p.getPoints().get(3)) / 2);
                clic(g, medio[0], MouseEvent.MOUSE_PRESSED, 2);
                clic(g, medio[0], MouseEvent.MOUSE_RELEASED, 2);
                clic(g, medio[0], MouseEvent.MOUSE_CLICKED, 2);
            });
            enFx(() -> puntos[1] = ((Polygon) contorno(plano).getChildren().get(0)).getPoints().size() / 2);
            assertEquals(puntos[0] + 1, puntos[1], "el doble clic no agregó un punto al contorno");
        } finally {
            enFx(() -> ventana.get().close());
        }
    }
}
