package com.misgastos.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.misgastos.model.NotaCalendario;
import com.misgastos.model.TareaFija.Frecuencia;
import com.misgastos.model.Usuario;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** DEC-085, TAR-036: la ventana única entrega los mismos datos que pedían las tres ventanas anteriores. */
class DialogoAgregarTest {

    private static final LocalDate DIA = LocalDate.of(2027, 3, 11);

    @BeforeAll
    static void iniciarJavaFx() {
        try {
            Platform.startup(() -> { });
        } catch (IllegalStateException yaIniciado) {
            // otra prueba del mismo proceso ya lo inició
        }
        Platform.setImplicitExit(false);
    }

    private static void enFx(Runnable r) throws Exception {
        CompletableFuture<Void> f = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                r.run();
                f.complete(null);
            } catch (Throwable t) {
                f.completeExceptionally(t);
            }
        });
        f.get(20, TimeUnit.SECONDS);
    }

    private static DialogoAgregar nuevo(DialogoAgregar.Repite repite) {
        Usuario ana = new Usuario();
        ana.setId(7L);
        ana.setUsername("ana");
        return new DialogoAgregar(List.of(ana), 7L, List.of(), id -> List.of(), DIA, repite);
    }

    @Test
    void tareaDeUnaVezConHora() throws Exception {
        enFx(() -> {
            DialogoAgregar d = nuevo(DialogoAgregar.Repite.NO);
            d.texto.setText("  Llamar al técnico ");
            d.hora.setText("9:30");
            DialogoAgregar.Pedido p = d.leer();
            assertNull(p.fija());
            assertNull(p.nota());
            assertEquals("Llamar al técnico", p.tarea().titulo());
            assertEquals(DIA, p.tarea().fechaLimite());
            assertEquals(LocalTime.of(9, 30), p.tarea().hora());
            assertEquals(7L, p.tarea().responsableId());
            assertEquals(3, p.tarea().avisoDias());
            d.hora.setText("tarde");
            assertThrows(IllegalArgumentException.class, d::leer);
        });
    }

    @Test
    void tareaQueSeRepiteTomaElDiaDeLaFecha() throws Exception {
        enFx(() -> {
            DialogoAgregar d = nuevo(DialogoAgregar.Repite.MES);
            d.texto.setText("Pagar arriendo");
            DialogoAgregar.Pedido p = d.leer();
            assertNull(p.tarea());
            assertEquals(Frecuencia.MES, p.fija().frecuencia());
            assertEquals(11, p.fija().dia());
            assertNull(p.fija().mes(), "el mes es solo de las anuales");
            assertNull(p.fija().categoriaId());
            d.repite.set(DialogoAgregar.Repite.ANIO);
            assertEquals(3, d.leer().fija().mes());
            d.repite.set(DialogoAgregar.Repite.SEMANA);
            assertEquals(4, d.leer().fija().dia(), "11/03/2027 es jueves");
            assertFalse(d.hora.isVisible(), "una tarea que se repite no guarda hora");
            d.esPago.setSelected(true);
            assertThrows(IllegalArgumentException.class, d::leer, "un pago necesita categoría");
        });
    }

    @Test
    void notaSinResponsableNiSemana() throws Exception {
        enFx(() -> {
            DialogoAgregar d = nuevo(DialogoAgregar.Repite.SEMANA);
            d.tipo.set(DialogoAgregar.Tipo.NOTA);
            assertEquals(DialogoAgregar.Repite.NO, d.repite.get(), "las notas no se repiten cada semana");
            assertThrows(IllegalArgumentException.class, d::leer, "falta el texto");
            d.texto.setText("Día de pagos");
            d.repite.set(DialogoAgregar.Repite.MES);
            DialogoAgregar.Pedido p = d.leer();
            assertNotNull(p.nota());
            assertNull(p.tarea());
            assertNull(p.fija());
            assertEquals(NotaCalendario.Repeticion.MES, p.nota().repeticion());
            assertEquals(NotaCalendario.Color.NARANJA, p.nota().color());
            d.texto.setText("x".repeat(121));
            assertThrows(IllegalArgumentException.class, d::leer);
        });
    }

    @Test
    void quincenaYPrimeraFecha() {
        assertEquals(5, DialogoAgregar.dia(Frecuencia.QUINCENA, LocalDate.of(2027, 1, 20)));
        assertEquals(15, DialogoAgregar.dia(Frecuencia.QUINCENA, LocalDate.of(2027, 1, 31)));
        LocalDate hoy = LocalDate.of(2026, 12, 28);
        assertEquals(LocalDate.of(2027, 1, 11), DialogoAgregar.primera(Frecuencia.MES, DIA, hoy),
                "la de diciembre ya pasó");
        assertEquals(LocalDate.of(2026, 12, 30),
                DialogoAgregar.primera(Frecuencia.MES, LocalDate.of(2027, 1, 30), hoy));
        assertEquals(DIA, DialogoAgregar.primera(Frecuencia.ANIO, DIA, hoy));
    }

    @Test
    void laFraseDiceCuandoVence() throws Exception {
        enFx(() -> {
            DialogoAgregar d = nuevo(DialogoAgregar.Repite.MES);
            String f = d.frase(LocalDate.of(2026, 12, 28));
            assertTrue(f.startsWith("Cada mes, día 11. La primera vence el lunes 11/01/2027"), f);
        });
    }
}
