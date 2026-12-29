package com.misgastos.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.misgastos.service.PlanoService;
import com.misgastos.service.PlanoService.EstadoPlano;
import com.misgastos.service.PlanoService.ItemInventario;
import com.misgastos.service.PlanoService.MaquinaPlano;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import javafx.application.Platform;
import javafx.scene.control.ButtonBar;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * El ajuste automático del zoom del plano debe detenerse solo. Un ajuste que se disparaba a sí mismo dejó el
 * programa colgado y abierto sin ventana (2026-12-16). Plano y máquinas inventados.
 */
class BiPlanoVistaTest {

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
        // Cerrar la ventana de la prueba no debe apagar JavaFX para las pruebas siguientes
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

    /** Cambios del área visible y del desplazamiento mientras nadie toca nada. */
    private final int[] cambiosVista = new int[1];
    private javafx.scene.control.ScrollPane observado;

    private void contarCambios(javafx.scene.control.ScrollPane sp) {
        cambiosVista[0] = 0;
        if (observado != sp) {
            observado = sp;
            sp.viewportBoundsProperty().addListener((o, a, b) -> cambiosVista[0]++);
            sp.hvalueProperty().addListener((o, a, b) -> cambiosVista[0]++);
            sp.vvalueProperty().addListener((o, a, b) -> cambiosVista[0]++);
        }
    }

    /**
     * true cuando el contador lleva 1 segundo sin cambiar; false si en 10 segundos no se detuvo. No se mira a una
     * hora fija: con el equipo ocupado, el último ajuste normal al abrir puede llegar más tarde.
     */
    private static boolean quedaQuieto(java.util.function.IntSupplier contador) throws Exception {
        long limite = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        long desde = System.nanoTime();
        int[] visto = {-1};
        while (System.nanoTime() < limite) {
            int[] ahora = new int[1];
            enFx(() -> ahora[0] = contador.getAsInt());
            if (ahora[0] != visto[0]) {
                visto[0] = ahora[0];
                desde = System.nanoTime();
            } else if (ahora[0] > 0 && System.nanoTime() - desde >= TimeUnit.SECONDS.toNanos(1)) {
                return true;
            }
            Thread.sleep(50);
        }
        return false;
    }

    @Test
    void siElAjusteNoSeDetieneLaEsperaLoDetecta() throws Exception {
        assumeTrue(javafx, "JavaFX no disponible en este equipo");
        int[] sinFin = new int[1];
        assertEquals(false, quedaQuieto(() -> ++sinFin[0]));
    }

    @Test
    void elAjusteDelZoomSeDetieneEnVariosTamanosDeVentana() throws Exception {
        assumeTrue(javafx, "JavaFX no disponible en este equipo");
        PlanoService servicio = mock(PlanoService.class);
        List<MaquinaPlano> maquinas = List.of(
                new MaquinaPlano(1L, 9001, "Sintética", "Juego", 600, 55, 0, 44, 30, "A", LocalDate.of(2026, 12, 1)),
                new MaquinaPlano(2L, 9002, "Sintética", "Juego", 120, 675, 0, 44, 30, "D", LocalDate.of(2026, 12, 1)));
        when(servicio.cargar()).thenReturn(Optional.of(new EstadoPlano(1L, "Plano inicial", LocalDate.of(2026, 12, 1),
                PlanoService.elementosIniciales(), PlanoService.zonasIniciales(), maquinas,
                List.of(new ItemInventario(3L, 9003, "Sintética", "Juego")), 8, true, false)));
        AtomicReference<BiPlanoController> controlador = new AtomicReference<>();
        AtomicReference<Stage> ventana = new AtomicReference<>();
        enFx(() -> {
            try {
                FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/bi-plano.fxml"));
                loader.setControllerFactory(c -> {
                    BiPlanoController ctl = new BiPlanoController();
                    ReflectionTestUtils.setField(ctl, "planoService", servicio);
                    controlador.set(ctl);
                    return ctl;
                });
                Parent raiz = loader.load();
                // Como en el programa: menú a la izquierda y la pantalla en el centro
                javafx.scene.layout.BorderPane marco = new javafx.scene.layout.BorderPane(raiz);
                javafx.scene.layout.Region menu = new javafx.scene.layout.Region();
                menu.setPrefWidth(230);
                marco.setLeft(menu);
                javafx.scene.layout.Region barra = new javafx.scene.layout.Region();
                barra.setPrefHeight(56);
                marco.setTop(barra);
                Stage st = new Stage();
                Scene escena = new Scene(marco, 1120, 640);
                escena.getStylesheets().add(getClass().getResource("/css/styles.css").toExternalForm());
                st.setScene(escena);
                st.show();
                ventana.set(st);
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        });
        try {
            for (double[] tam : new double[][] { { 1120, 640 }, { 1366, 768 }, { 900, 600 }, { 1500, 950 },
                    { 1280, 720 }, { 1024, 700 } }) {
                enFx(() -> {
                    ventana.get().setWidth(tam[0]);
                    ventana.get().setHeight(tam[1]);
                });
                assertTrue(quedaQuieto(() -> controlador.get().vecesAjustado),
                        "el zoom se sigue ajustando solo en " + (int) tam[0] + " x " + (int) tam[1]);
                double[] vista = new double[8];
                enFx(() -> {
                    vista[0] = controlador.get().zoomActual();
                    javafx.scene.control.ScrollPane sp = (javafx.scene.control.ScrollPane) ventana.get().getScene().lookup("#scrollPlano");
                    vista[1] = sp.getWidth();
                    vista[4] = sp.getViewportBounds().getWidth() + 1000 * sp.getViewportBounds().getHeight();
                    vista[5] = sp.getHvalue() + 10 * sp.getVvalue();
                    contarCambios(sp);
                });
                Thread.sleep(700);
                enFx(() -> {
                    vista[2] = controlador.get().zoomActual();
                    javafx.scene.control.ScrollPane sp = (javafx.scene.control.ScrollPane) ventana.get().getScene().lookup("#scrollPlano");
                    vista[3] = sp.getWidth();
                    vista[6] = sp.getViewportBounds().getWidth() + 1000 * sp.getViewportBounds().getHeight();
                    vista[7] = sp.getHvalue() + 10 * sp.getVvalue();
                });
                assertEquals(0, cambiosVista[0], "el área visible del plano sigue cambiando sola en " + (int) tam[0] + " x " + (int) tam[1]);
                assertEquals(vista[0], vista[2], 1e-9, "el zoom cambia solo en " + (int) tam[0] + " x " + (int) tam[1]);
                assertEquals(vista[1], vista[3], 0.5, "el recuadro cambia de ancho solo en " + (int) tam[0] + " x " + (int) tam[1]);
            }
            assertTrue(controlador.get().vecesAjustado > 0, "la vista se ajusta al abrir");
        } finally {
            enFx(() -> ventana.get().close());
        }
    }

    /** DEC-062: sin cambios, o en el plano de un día pasado, se sale del plano sin preguntar. */
    @Test
    void sinCambiosSeSaleSinPreguntar() throws Exception {
        assumeTrue(javafx, "JavaFX no disponible en este equipo");
        PlanoService servicio = mock(PlanoService.class);
        EstadoPlano hoy = new EstadoPlano(1L, "Plano inicial", LocalDate.of(2026, 12, 1),
                PlanoService.elementosIniciales(), PlanoService.zonasIniciales(), List.of(), List.of(), 8, true, false);
        when(servicio.cargar()).thenReturn(Optional.empty());
        BiPlanoController ctl = new BiPlanoController();
        ReflectionTestUtils.setField(ctl, "planoService", servicio);
        boolean[] puede = new boolean[3];
        enFx(() -> {
            try {
                FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/bi-plano.fxml"));
                loader.setControllerFactory(c -> ctl);
                loader.load();
                puede[0] = ctl.confirmarSalida();
                ReflectionTestUtils.setField(ctl, "base", hoy);
                puede[1] = ctl.confirmarSalida();
                ReflectionTestUtils.setField(ctl, "hayCambios", true);
                ReflectionTestUtils.setField(ctl, "base", new EstadoPlano(1L, "Plano inicial", LocalDate.of(2026, 12, 1),
                        List.of(), List.of(), List.of(), List.of(), 8, false, true));
                puede[2] = ctl.confirmarSalida();
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        });
        assertTrue(puede[0], "sin plano cargado se puede salir");
        assertTrue(puede[1], "sin cambios se puede salir");
        assertTrue(puede[2], "el plano de un día pasado no se edita: se puede salir");
        assertTrue(SalidaConCambios.class.isAssignableFrom(BiPlanoController.class),
                "el menú le pregunta al plano antes de cambiar de pantalla");
    }

    /** DEC-062: con un cambio (mover un elemento), salir muestra el aviso y «Cancelar» deja en el plano. */
    @Test
    void conCambiosAvisaYCancelarNoDejaSalir() throws Exception {
        assumeTrue(javafx, "JavaFX no disponible en este equipo");
        PlanoService servicio = mock(PlanoService.class);
        when(servicio.cargar()).thenReturn(Optional.empty());
        BiPlanoController ctl = new BiPlanoController();
        ReflectionTestUtils.setField(ctl, "planoService", servicio);
        boolean[] puede = { true };
        String[] texto = new String[1];
        AtomicReference<Stage> ventana = new AtomicReference<>();
        enFx(() -> {
            try {
                FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/bi-plano.fxml"));
                loader.setControllerFactory(c -> ctl);
                Stage st = new Stage();
                st.setScene(new Scene(loader.load(), 900, 600));
                st.show();
                ventana.set(st);
                ReflectionTestUtils.setField(ctl, "base", new EstadoPlano(1L, "Plano inicial",
                        LocalDate.of(2026, 12, 1), PlanoService.elementosIniciales(), PlanoService.zonasIniciales(),
                        List.of(), List.of(), 8, true, false));
                ReflectionTestUtils.invokeMethod(ctl, "registrar", (Object) ReflectionTestUtils.invokeMethod(ctl, "foto"));
                // Cuando aparezca el aviso, pulsar «Cancelar»
                Platform.runLater(() -> Stage.getWindows().stream()
                        .filter(w -> w.getScene() != null && w.getScene().getRoot() instanceof javafx.scene.control.DialogPane)
                        .findFirst().ifPresent(w -> {
                            javafx.scene.control.DialogPane dp = (javafx.scene.control.DialogPane) w.getScene().getRoot();
                            texto[0] = dp.getContentText();
                            dp.getButtonTypes().stream()
                                    .filter(b -> b.getButtonData() == ButtonBar.ButtonData.CANCEL_CLOSE)
                                    .findFirst().ifPresent(b -> ((javafx.scene.control.Button) dp.lookupButton(b)).fire());
                        }));
                puede[0] = ctl.confirmarSalida();
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        });
        enFx(() -> ventana.get().close());
        assertTrue(texto[0] != null && texto[0].contains("cambios sin guardar"), "debe aparecer el aviso");
        assertTrue(!puede[0], "con «Cancelar» se queda en el plano");
        long cancelan = java.util.stream.Stream.of(ButtonBar.ButtonData.CANCEL_CLOSE, ButtonBar.ButtonData.OTHER,
                ButtonBar.ButtonData.YES).filter(ButtonBar.ButtonData::isCancelButton).count();
        assertEquals(1, cancelan, "solo «Cancelar» responde a la tecla Esc; «Descartar cambios» no");
    }

    @Test
    void abrirLaPantallaOtraVezNoAchicaElPlano() throws Exception {
        assumeTrue(javafx, "JavaFX no disponible en este equipo");
        org.springframework.context.annotation.Scope alcance =
                BiPlanoController.class.getAnnotation(org.springframework.context.annotation.Scope.class);
        assertTrue(alcance != null && "prototype".equals(alcance.value()),
                "cada vez que se abre la pantalla debe usar un controlador nuevo");
        PlanoService servicio = mock(PlanoService.class);
        when(servicio.cargar()).thenReturn(Optional.of(new EstadoPlano(1L, "Plano inicial", LocalDate.of(2026, 12, 1),
                PlanoService.elementosIniciales(), PlanoService.zonasIniciales(), List.of(), List.of(), 8, true, false)));
        // Aun si se reusara la misma instancia (como pasaba), el plano debe tener un solo zoom
        BiPlanoController ctl = new BiPlanoController();
        ReflectionTestUtils.setField(ctl, "planoService", servicio);
        AtomicReference<Stage> ventana = new AtomicReference<>();
        double[] escalaEnPantalla = new double[3];
        for (int vez = 0; vez < 3; vez++) {
            int v = vez;
            enFx(() -> {
                try {
                    FXMLLoader loader = new FXMLLoader(getClass().getResource("/fxml/bi-plano.fxml"));
                    loader.setControllerFactory(c -> ctl);
                    Parent raiz = loader.load();
                    if (ventana.get() == null) {
                        Stage st = new Stage();
                        st.setScene(new Scene(raiz, 1300, 850));
                        st.show();
                        ventana.set(st);
                    } else {
                        ventana.get().getScene().setRoot(raiz);
                    }
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                }
            });
            Thread.sleep(1500);
            enFx(() -> {
                javafx.scene.layout.Pane plano = (javafx.scene.layout.Pane) ReflectionTestUtils.getField(ctl, "plano");
                assertEquals(1, plano.getTransforms().size(), "el plano tiene el zoom repetido");
                escalaEnPantalla[v] = plano.localToScene(0, 0).distance(plano.localToScene(100, 0));
            });
        }
        assertEquals(escalaEnPantalla[0], escalaEnPantalla[1], 0.5, "el plano se achicó al abrir la pantalla otra vez");
        assertEquals(escalaEnPantalla[0], escalaEnPantalla[2], 0.5, "el plano se achicó al abrir la pantalla otra vez");
        enFx(() -> ventana.get().close());
    }
}
