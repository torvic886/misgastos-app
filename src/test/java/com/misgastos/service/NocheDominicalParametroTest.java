package com.misgastos.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.misgastos.model.ClaveParametro;
import com.misgastos.model.Empleado;
import com.misgastos.model.Programacion;
import com.misgastos.repository.DescansoRepository;
import com.misgastos.repository.NovedadRepository;
import com.misgastos.repository.ProgramacionRepository;
import com.misgastos.service.HorasQuincenaService.FilaHoras;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * DEC-047: el inicio de la noche en domingos y festivos sale de Parámetros (regla de papel). Datos sintéticos:
 * un T2 de 15:30 a 22:30 el domingo 8 o el lunes 9 de noviembre de 2026.
 */
class NocheDominicalParametroTest {

    private static final LocalDate DOM_8 = LocalDate.of(2026, 11, 8);
    private static final LocalDate LUN_9 = LocalDate.of(2026, 11, 9);

    private static Programacion t2(LocalDate dia) {
        Empleado e = new Empleado();
        e.setId(1L);
        e.setNombre("Empleada de prueba");
        Programacion p = new Programacion();
        p.setFecha(dia);
        p.setEmpleado(e);
        p.setHoraEntrada(LocalTime.of(15, 30));
        p.setHoraSalida(LocalTime.of(22, 30));
        return p;
    }

    /** @param dominical minutos desde la medianoche, o null si no hay valor vigente en Parámetros */
    private static FilaHoras calcular(LocalDate dia, int inicioEntreSemana, Integer dominical) {
        ProgramacionRepository programacionRepo = mock(ProgramacionRepository.class);
        FestivoService festivoService = mock(FestivoService.class);
        ParametroNominaService parametros = mock(ParametroNominaService.class);
        when(programacionRepo.findByFechaBetweenOrderByFechaAscTurnoOrdenAscPosicionAsc(any(), any()))
                .thenReturn(List.of(t2(dia)));
        when(festivoService.fechasEntre(any(), any())).thenReturn(Set.of());
        when(parametros.valorVigente(eq(ClaveParametro.INICIO_JORNADA_NOCTURNA), any())).thenReturn(inicioEntreSemana);
        when(parametros.valorVigente(eq(ClaveParametro.FIN_JORNADA_NOCTURNA), any())).thenReturn(6);
        when(parametros.valorVigenteOpcional(eq(ClaveParametro.INICIO_NOCHE_DOMINICAL_FESTIVA), any()))
                .thenReturn(Optional.ofNullable(dominical));

        HorasQuincenaService servicio = new HorasQuincenaService(programacionRepo, mock(DescansoRepository.class),
                festivoService, mock(EmpleadoService.class), parametros, mock(NovedadRepository.class));
        servicio.setReglaPapel(true);
        List<FilaHoras> resultado = servicio.calcular(dia, dia);
        assertThat(resultado).hasSize(1);
        return resultado.get(0);
    }

    @Test
    void sinValorEnParametros_elDomingoSigueDesdeLas2030() {
        FilaHoras f = calcular(DOM_8, 19, null);

        assertThat(f.minHDF()).isEqualTo(300);
        assertThat(f.minHFN()).isEqualTo(120);
    }

    @Test
    void conDomingoA19_quedaComoLaLey() {
        FilaHoras f = calcular(DOM_8, 19, 19 * 60);

        assertThat(f.minHDF()).isEqualTo(210);
        assertThat(f.minHFN()).isEqualTo(210);
    }

    @Test
    void conDomingoA21_soloHoraYMediaDeNoche() {
        FilaHoras f = calcular(DOM_8, 19, 21 * 60);

        assertThat(f.minHDF()).isEqualTo(330);
        assertThat(f.minHFN()).isEqualTo(90);
    }

    @Test
    void elValorDominicalNoCambiaEntreSemana() {
        FilaHoras f = calcular(LUN_9, 19, 21 * 60);

        assertThat(f.minRN()).isEqualTo(210);
        assertThat(f.minHDF()).isZero();
        assertThat(f.minHFN()).isZero();
    }

    @Test
    void sinValorYConNocheDeEntreSemanaA21_elDomingoTambienDesdeLas21ComoAntes() {
        FilaHoras f = calcular(DOM_8, 21, null);

        assertThat(f.minHDF()).isEqualTo(330);
        assertThat(f.minHFN()).isEqualTo(90);
    }

    @Test
    void domingoIgualAlFinDeLaNoche_seDetiene() {
        assertThatThrownBy(() -> calcular(DOM_8, 19, 6 * 60))
                .hasMessageContaining("noche en domingos y festivos");
    }
}
