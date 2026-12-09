package com.misgastos.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.misgastos.model.Empleado;
import jakarta.persistence.EntityManager;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.SimpleTransactionStatus;

/** DEC-017: valor de los recibos antes y después de cambiar una quincena terminada. Datos sintéticos, sin base. */
class ImpactoNominaServiceTest {

    private static final LocalDate HOY = LocalDate.of(2026, 12, 20);
    private static final YearMonth DIC = YearMonth.of(2026, 12);

    private final Empleado ivan = empleado(3L, "Iván Sintético");
    private final Empleado ana = empleado(1L, "Ana Sintética");

    private ReciboService recibos;
    private AuditoriaService auditoria;
    private PlatformTransactionManager tm;
    private SimpleTransactionStatus status;
    private ImpactoNominaService servicio;

    @BeforeEach
    void preparar() {
        recibos = mock(ReciboService.class);
        auditoria = mock(AuditoriaService.class);
        tm = mock(PlatformTransactionManager.class);
        status = new SimpleTransactionStatus();
        when(tm.getTransaction(any())).thenReturn(status);
        servicio = new ImpactoNominaService(recibos, auditoria, mock(UsuarioService.class), tm);
        ReflectionTestUtils.setField(servicio, "entityManager", mock(EntityManager.class));
    }

    @Test
    void elEnsayoMuestraAntesYDespuesYSiempreSeDeshace() {
        AtomicBoolean aplicado = new AtomicBoolean(false);
        when(recibos.calcular(DIC, 1)).thenAnswer(inv -> aplicado.get()
                ? List.of(recibo(ivan, 580_000), recibo(ana, 700_000))
                : List.of(recibo(ivan, 612_000), recibo(ana, 700_000)));

        ImpactoNominaService.Impacto impacto = servicio.simular(List.of(LocalDate.of(2026, 12, 14)), HOY,
                () -> aplicado.set(true));

        assertThat(aplicado).isTrue();
        assertThat(status.isRollbackOnly()).as("el ensayo nunca se guarda").isTrue();
        assertThat(impacto.error()).isNull();
        assertThat(impacto.diferencias()).hasSize(1); // Ana no cambia
        assertThat(impacto.texto()).contains("Quincena del 1 al 15 de diciembre de 2026:")
                .contains("Iván Sintético: 612.000 → 580.000 (−32.000)").doesNotContain("Ana");
        assertThat(impacto.resumen())
                .isEqualTo("Quincena del 1 al 15 de diciembre de 2026: Iván Sintético: 612.000 → 580.000 (−32.000)");
    }

    @Test
    void laQuincenaEnCursoNoHaceEnsayoNiCambiaNada() {
        AtomicBoolean aplicado = new AtomicBoolean(false);
        assertThat(servicio.simular(List.of(LocalDate.of(2026, 12, 18)), HOY, () -> aplicado.set(true))).isNull();
        assertThat(aplicado).as("no ensaya: el guardado real lo hace quien llama").isFalse();
        verifyNoInteractions(recibos, tm);
    }

    @Test
    void sinDiferenciasLoDiceYQuienApareceCuentaDesdeCero() {
        AtomicBoolean aplicado = new AtomicBoolean(false);
        when(recibos.calcular(DIC, 1)).thenAnswer(inv -> List.of(recibo(ana, 700_000)));
        when(recibos.calcular(YearMonth.of(2026, 11), 2)).thenAnswer(inv -> aplicado.get()
                ? List.of(recibo(ivan, 50_000)) : List.of());

        ImpactoNominaService.Impacto impacto = servicio.simular(
                List.of(LocalDate.of(2026, 11, 30), LocalDate.of(2026, 12, 1)), HOY, () -> aplicado.set(true));

        assertThat(impacto.texto()).contains("Quincena del 16 al 30 de noviembre de 2026:\n   Iván Sintético: 0 → 50.000 (+50.000)")
                .contains("Quincena del 1 al 15 de diciembre de 2026:\n   El valor de los recibos no cambia.");
    }

    @Test
    void siElCalculoFallaDevuelveElErrorYNoGuarda() {
        when(recibos.calcular(eq(DIC), anyInt())).thenThrow(new RuntimeException("Falta el salario mensual de Iván"));
        ImpactoNominaService.Impacto impacto = servicio.simular(List.of(LocalDate.of(2026, 12, 2)), HOY, () -> { });
        assertThat(impacto.error()).contains("Falta el salario");
        assertThat(impacto.texto()).startsWith("No se pudo calcular el valor de los recibos");
        verify(tm, never()).commit(any(TransactionStatus.class));
    }

    @Test
    void registrarAnotaElOrigenYElValor() {
        ImpactoNominaService.Impacto impacto = new ImpactoNominaService.Impacto(List.of(LocalDate.of(2026, 12, 15)),
                List.of(new ImpactoNominaService.Diferencia(LocalDate.of(2026, 12, 15), "Iván Sintético", 612_000, 580_000)),
                null);
        servicio.registrar(impacto, "editar el día 2026-12-14");
        ArgumentCaptor<String> detalle = ArgumentCaptor.forClass(String.class);
        verify(auditoria).registrarCambio(eq("VALOR_NOMINA_CAMBIADO"), detalle.capture());
        assertThat(detalle.getValue()).startsWith("Cambio en quincena terminada (editar el día 2026-12-14)")
                .contains("612.000 → 580.000 (−32.000)");
        servicio.registrar(null, "x");
        verify(auditoria, never()).registrarCambio(eq("VALOR_NOMINA_CAMBIADO"), startsWith("Cambio en quincena terminada (x)"));
    }

    private static ReciboService.Recibo recibo(Empleado e, long neto) {
        CalculadoraRecibo.Resultado r = new CalculadoraRecibo.Resultado(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, neto);
        return new ReciboService.Recibo(e, 15, null, r);
    }

    private static Empleado empleado(Long id, String nombre) {
        Empleado e = new Empleado();
        e.setId(id);
        e.setNombre(nombre);
        return e;
    }
}
