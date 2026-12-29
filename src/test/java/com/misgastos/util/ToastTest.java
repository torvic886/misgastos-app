package com.misgastos.util;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.misgastos.model.Gasto;
import com.misgastos.service.GastoService;
import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;
import javafx.stage.Popup;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** DEC-077: el aviso no interrumpe, hay uno a la vez y «Deshacer» restaura. Se omite si no hay JavaFX. */
class ToastTest {

    private static boolean javafx;
    private Stage ventana;

    @BeforeAll
    static void iniciar() {
        try {
            Platform.startup(() -> { });
            javafx = true;
        } catch (IllegalStateException yaIniciado) {
            javafx = true;
        } catch (UnsupportedOperationException | Error sinPantalla) {
            javafx = false;
        }
        if (javafx) {
            Platform.setImplicitExit(false);
        }
    }

    @BeforeEach
    void abrir() throws Exception {
        assumeTrue(javafx);
        enFx(() -> {
            ventana = new Stage();
            ventana.setScene(new Scene(new StackPane(), 900, 500));
            ventana.show();
        });
    }

    @AfterEach
    void cerrar() throws Exception {
        if (ventana != null) {
            enFx(ventana::close);
        }
    }

    @Test
    void elNuevoReemplazaAlAnteriorYSuBotonNoRecibeElFoco() throws Exception {
        enFx(() -> {
            Toast.exito("Uno", null);
            Toast.exito("Dos", "detalle");
            assertThat(toasts()).hasSize(1);
            Popup p = toasts().get(0);
            assertThat(texto(p, ".toast-titulo")).isEqualTo("Dos");
            assertThat(p.getScene().getFocusOwner()).isNull();
        });
    }

    @Test
    void elDeEliminarSeVaAlCambiarDePantallaYElDePresupuestoSeQueda() throws Exception {
        enFx(() -> {
            Toast.conAccion("Eliminado", null, "Deshacer", () -> { });
            Toast.alCambiarPantalla();
            assertThat(toasts()).isEmpty();
            Toast.fijo("Gasto registrado", "Presupuesto superado");
            Toast.alCambiarPantalla();
            assertThat(toasts()).hasSize(1);
        });
    }

    @Test
    void deshacerRestauraCadaGastoYRecargaUnaVez() throws Exception {
        GastoService servicio = mock(GastoService.class);
        AtomicInteger recargas = new AtomicInteger();
        enFx(() -> {
            new AvisosGasto(servicio).eliminados(List.of(gasto(1L), gasto(2L)), recargas::incrementAndGet);
            verify(servicio, never()).restaurarGasto(any());
            ((Button) toasts().get(0).getScene().getRoot().lookup(".toast-accion")).fire();
            assertThat(texto(toasts().get(0), ".toast-titulo")).isEqualTo("2 gastos restaurados");
        });
        verify(servicio).restaurarGasto(1L);
        verify(servicio).restaurarGasto(2L);
        assertThat(recargas).hasValue(1);
    }

    @Test
    void deshacerUnaRestauracionDevuelveElGastoALaPapelera() throws Exception {
        GastoService servicio = mock(GastoService.class);
        AtomicInteger recargas = new AtomicInteger();
        enFx(() -> {
            new AvisosGasto(servicio).restaurados(List.of(gasto(1L)), recargas::incrementAndGet);
            ((Button) toasts().get(0).getScene().getRoot().lookup(".toast-accion")).fire();
            assertThat(texto(toasts().get(0), ".toast-titulo")).isEqualTo("Gasto devuelto a la papelera");
        });
        verify(servicio).eliminarGasto(1L);
        verify(servicio, never()).eliminarDefinitivamente(any());
        assertThat(recargas).hasValue(1);
    }

    @Test
    void laPapeleraAvisaAlRestaurarEliminarYVaciar() throws Exception {
        AvisosGasto avisos = new AvisosGasto(mock(GastoService.class));
        enFx(() -> {
            avisos.restaurados(List.of(gasto(1L)), () -> { });
            assertThat(texto(toasts().get(0), ".toast-titulo")).isEqualTo("Gasto restaurado");
            assertThat(texto(toasts().get(0), ".toast-detalle")).contains("Aseo", "32.000");
            avisos.eliminadosDefinitivamente(List.of(gasto(1L), gasto(2L)));
            assertThat(texto(toasts().get(0), ".toast-titulo")).isEqualTo("2 gastos eliminados definitivamente");
            avisos.papeleraVaciada(3);
            assertThat(texto(toasts().get(0), ".toast-titulo")).isEqualTo("Papelera vaciada");
        });
    }

    @Test
    void elAvisoDePresupuestoVaSinElEmoji() {
        assertThat(AvisosGasto.sinSimbolo("🚨 Presupuesto superado en Aseo")).isEqualTo("Presupuesto superado en Aseo");
        assertThat(AvisosGasto.sinSimbolo("⚠ Aseo ya va en el 85 %")).isEqualTo("Aseo ya va en el 85 %");
    }

    private static Gasto gasto(Long id) {
        Gasto g = new Gasto();
        g.setId(id);
        g.setProducto("Aseo");
        g.setValorTotal(new BigDecimal("32000"));
        return g;
    }

    private static List<Popup> toasts() {
        return Window.getWindows().stream().filter(Popup.class::isInstance).map(Popup.class::cast)
                .filter(Window::isShowing).toList();
    }

    private static String texto(Popup p, String estilo) {
        return ((Label) p.getScene().getRoot().lookup(estilo)).getText();
    }

    private static void enFx(Runnable r) throws Exception {
        FutureTask<Void> t = new FutureTask<>(r, null);
        Platform.runLater(t);
        t.get(20, TimeUnit.SECONDS);
    }
}
