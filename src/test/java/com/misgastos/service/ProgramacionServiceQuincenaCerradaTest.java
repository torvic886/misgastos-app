package com.misgastos.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

/** DEC-016: aviso al cambiar una quincena que ya terminó. Solo por fecha, sin base de datos. */
class ProgramacionServiceQuincenaCerradaTest {

    private static String aviso(LocalDate hoy, LocalDate... fechas) {
        return ProgramacionService.avisoQuincenasCerradas(List.of(fechas), hoy);
    }

    @Test
    void laQuincenaEnCursoNoAvisa() {
        assertThat(aviso(LocalDate.of(2026, 12, 9), LocalDate.of(2026, 12, 14))).isNull();
        // El último día de la quincena todavía está en curso
        assertThat(aviso(LocalDate.of(2026, 12, 15), LocalDate.of(2026, 12, 1))).isNull();
    }

    @Test
    void desdeElDia16LaPrimeraQuincenaEstaCerrada() {
        assertThat(aviso(LocalDate.of(2026, 12, 16), LocalDate.of(2026, 12, 15)))
                .isEqualTo("• Quincena del 1 al 15 de diciembre de 2026");
    }

    @Test
    void unaSemanaQueCruzaQuincenasSoloAvisaLaTerminada() {
        String a = aviso(LocalDate.of(2026, 12, 17), LocalDate.of(2026, 12, 14), LocalDate.of(2026, 12, 15),
                LocalDate.of(2026, 12, 16), LocalDate.of(2026, 12, 20));
        assertThat(a).isEqualTo("• Quincena del 1 al 15 de diciembre de 2026");
    }

    @Test
    void laSegundaQuincenaTerminaElUltimoDiaDelMes() {
        assertThat(aviso(LocalDate.of(2027, 2, 28), LocalDate.of(2027, 2, 20))).isNull();
        assertThat(aviso(LocalDate.of(2027, 3, 1), LocalDate.of(2027, 2, 20)))
                .isEqualTo("• Quincena del 16 al 28 de febrero de 2027");
    }

    @Test
    void variasQuincenasSalenUnaVezYEnOrden() {
        String a = aviso(LocalDate.of(2027, 1, 20), LocalDate.of(2026, 12, 20), LocalDate.of(2026, 12, 3),
                LocalDate.of(2026, 12, 5));
        assertThat(a).isEqualTo("• Quincena del 1 al 15 de diciembre de 2026\n"
                + "• Quincena del 16 al 31 de diciembre de 2026");
    }

    @Test
    void sinFechasNoAvisa() {
        assertThat(aviso(LocalDate.of(2026, 12, 9))).isNull();
    }
}
