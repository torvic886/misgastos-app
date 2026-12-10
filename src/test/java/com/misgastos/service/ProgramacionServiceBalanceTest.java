package com.misgastos.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.misgastos.service.ProgramacionService.Asignacion;
import com.misgastos.service.ProgramacionService.Aviso;
import com.misgastos.service.ProgramacionService.HistorialTurnos;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * Aviso de desbalance entre Turno 1 y Turno 2 en las últimas 8 semanas. Datos sintéticos en
 * memoria, sin base de datos: solo avisa, nunca cambia la grilla.
 */
class ProgramacionServiceBalanceTest {

    private static final Long T1 = 1L;
    private static final Long T2 = 2L;
    private static final Long MEDIO = 3L;
    private static final Long LUISA = 10L;
    private static final Long CARLOS = 11L;
    private static final LocalDate LUNES = LocalDate.of(2026, 12, 7);
    private static final Map<Long, String> PERSONAS = Map.of(LUISA, "Luisa Sintética", CARLOS, "Carlos Sintético");
    private static final Map<Long, String> TURNOS = Map.of(T1, "Turno 1", T2, "Turno 2");

    @Test
    void cuentaLaSemanaPorElTurnoDondeEstuvoMasDias() {
        List<Asignacion> historia = new ArrayList<>();
        semana(historia, LUNES.minusWeeks(1), LUISA, T1, 4, T2, 1);   // T1
        semana(historia, LUNES.minusWeeks(2), LUISA, T2, 5, T1, 0);   // T2
        semana(historia, LUNES.minusWeeks(3), LUISA, T1, 2, T2, 2);   // partida: no cuenta
        semana(historia, LUNES.minusWeeks(4), LUISA, MEDIO, 5, T1, 0); // medio turno: no cuenta
        HistorialTurnos h = ProgramacionService.contarSemanas(historia, T1, T2);
        assertThat(h.semanas().get(LUISA)).containsExactly(1, 1);
    }

    @Test
    void avisaSiLlevaMuchasSemanasEnElMismoTurnoYEstaSemanaSigueAhi() {
        HistorialTurnos h = historial(LUISA, 6, 2);
        List<Aviso> avisos = ProgramacionService.desbalance(h, estaSemana(LUISA, T1), PERSONAS, TURNOS);
        assertThat(avisos).hasSize(1);
        assertThat(avisos.get(0).fecha()).isEqualTo(LUNES);
        assertThat(avisos.get(0).mensaje()).contains("Luisa Sintética lleva 6 de las últimas 8 semanas en Turno 1");
    }

    @Test
    void noAvisaSiEstaSemanaYaLaPasaronAlOtroTurno() {
        assertThat(ProgramacionService.desbalance(historial(LUISA, 6, 2), estaSemana(LUISA, T2), PERSONAS, TURNOS))
            .isEmpty();
    }

    @Test
    void noAvisaConPocaDiferenciaOPocaHistoria() {
        assertThat(ProgramacionService.desbalance(historial(LUISA, 5, 3), estaSemana(LUISA, T1), PERSONAS, TURNOS))
            .isEmpty();   // diferencia 2
        assertThat(ProgramacionService.desbalance(historial(CARLOS, 3, 0), estaSemana(CARLOS, T1), PERSONAS, TURNOS))
            .isEmpty();   // solo 3 semanas: alguien nuevo
        assertThat(ProgramacionService.desbalance(historial(LUISA, 2, 6), estaSemana(LUISA, T2), PERSONAS, TURNOS))
            .hasSize(1);  // también al revés
    }

    @Test
    void sinTurnosPrincipalesNoHayAvisos() {
        assertThat(ProgramacionService.desbalance(HistorialTurnos.vacio(), estaSemana(LUISA, T1), PERSONAS, TURNOS))
            .isEmpty();
    }

    // ==================== AUXILIARES ====================

    private static HistorialTurnos historial(Long empleado, int enT1, int enT2) {
        return new HistorialTurnos(T1, T2, Map.of(empleado, new int[] {enT1, enT2}));
    }

    /** Cinco días en el turno indicado y descanso el resto. */
    private static List<Asignacion> estaSemana(Long empleado, Long turno) {
        List<Asignacion> celdas = new ArrayList<>();
        for (int d = 0; d < 7; d++) {
            celdas.add(new Asignacion(LUNES.plusDays(d), empleado, d < 5 ? turno : null));
        }
        return celdas;
    }

    private static void semana(List<Asignacion> lista, LocalDate lunes, Long empleado, Long turnoA, int diasA,
                               Long turnoB, int diasB) {
        int d = 0;
        for (int i = 0; i < diasA; i++) {
            lista.add(new Asignacion(lunes.plusDays(d++), empleado, turnoA));
        }
        for (int i = 0; i < diasB; i++) {
            lista.add(new Asignacion(lunes.plusDays(d++), empleado, turnoB));
        }
    }
}
