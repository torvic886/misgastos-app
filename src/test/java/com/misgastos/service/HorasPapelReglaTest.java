package com.misgastos.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.misgastos.model.ClaveParametro;
import com.misgastos.model.Empleado;
import com.misgastos.model.Programacion;
import com.misgastos.repository.DescansoRepository;
import com.misgastos.repository.ProgramacionRepository;
import com.misgastos.service.HorasQuincenaService.FilaHoras;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import com.misgastos.repository.NovedadRepository;
import org.mockito.Mockito;

class HorasPapelReglaTest {

    private static final Empleado CRISTINA = cristina();
    private static final LocalDate LUN_9 = LocalDate.of(2026, 11, 9);
    private static final LocalDate DOM_15 = LocalDate.of(2026, 11, 15);

    private static Empleado cristina() {
        Empleado e = new Empleado();
        e.setId(5L);
        e.setNombre("Cristina Arévalo");
        return e;
    }

    private static Programacion turno(int dia, String entrada, String salida) {
        Programacion p = new Programacion();
        p.setFecha(LocalDate.of(2026, 11, dia));
        p.setEmpleado(CRISTINA);
        p.setHoraEntrada(LocalTime.parse(entrada));
        p.setHoraSalida(LocalTime.parse(salida));
        return p;
    }

    private static FilaHoras calcular(boolean papel, List<Programacion> filas, Set<LocalDate> festivos,
            LocalDate desde, LocalDate hasta) {
        ProgramacionRepository programacionRepo = mock(ProgramacionRepository.class);
        DescansoRepository descansoRepo = mock(DescansoRepository.class);
        FestivoService festivoService = mock(FestivoService.class);
        EmpleadoService empleadoService = mock(EmpleadoService.class);
        ParametroNominaService parametros = mock(ParametroNominaService.class);
        when(programacionRepo.findByFechaBetweenOrderByFechaAscTurnoOrdenAscPosicionAsc(any(), any()))
                .thenReturn(filas);
        when(festivoService.fechasEntre(any(), any())).thenReturn(festivos);
        when(parametros.valorVigente(eq(ClaveParametro.INICIO_JORNADA_NOCTURNA), any())).thenReturn(19);
        when(parametros.valorVigente(eq(ClaveParametro.FIN_JORNADA_NOCTURNA), any())).thenReturn(6);

        HorasQuincenaService servicio = new HorasQuincenaService(programacionRepo, descansoRepo, festivoService,
                empleadoService, parametros,
                mock(NovedadRepository.class));
        servicio.setReglaPapel(papel);
        List<FilaHoras> resultado = servicio.calcular(desde, hasta);
        assertThat(resultado).hasSize(1);
        return resultado.get(0);
    }

    /** Semana del 9 al 15 de Cristina: 4 T1 entre semana, sábado 14 T2 (17:00-00:30) y domingo 15 T1. */
    private static List<Programacion> semanaDeCristina() {
        return List.of(turno(9, "08:30", "16:00"), turno(11, "08:30", "16:00"), turno(12, "08:30", "16:00"),
                turno(13, "08:30", "16:00"), turno(14, "17:00", "00:30"), turno(15, "08:30", "15:30"));
    }

    @Test
    void reglaDelPapel_sabadoT2CuentaCompletoEnSabado() {
        FilaHoras f = calcular(true, semanaDeCristina(), Set.of(), LUN_9, DOM_15);

        assertThat(f.minRN()).isEqualTo(300);
        assertThat(f.minHED()).isEqualTo(120);
        assertThat(f.minHEN()).isEqualTo(30);
        assertThat(f.minHDF()).isEqualTo(420);
        assertThat(f.minHFN()).isZero();
    }

    @Test
    void reglaDeLaLey_laMediaHoraDespuesDeMedianocheEsDomingo() {
        FilaHoras f = calcular(false, semanaDeCristina(), Set.of(), LUN_9, DOM_15);

        assertThat(f.minRN()).isEqualTo(300);
        assertThat(f.minHEN()).isZero();
        assertThat(f.minHFN()).isEqualTo(30);
    }

    @Test
    void domingoT2SeParteEnCincoHorasDeDiaYDosDeNocheSegunElPapel() {
        List<Programacion> filas = List.of(turno(8, "15:30", "22:30"));
        LocalDate desde = LocalDate.of(2026, 11, 2);
        LocalDate hasta = LocalDate.of(2026, 11, 8);

        FilaHoras papel = calcular(true, filas, Set.of(), desde, hasta);
        FilaHoras ley = calcular(false, filas, Set.of(), desde, hasta);

        assertThat(papel.minHDF()).isEqualTo(300);
        assertThat(papel.minHFN()).isEqualTo(120);
        assertThat(ley.minHDF()).isEqualTo(210);
        assertThat(ley.minHFN()).isEqualTo(210);
    }

    @Test
    void festivoT2TambienSeParteEnCincoYDos() {
        LocalDate festivo = LocalDate.of(2026, 11, 2);
        FilaHoras f = calcular(true, List.of(turno(2, "15:30", "22:30")), Set.of(festivo), festivo,
                LocalDate.of(2026, 11, 8));

        assertThat(f.minHDF()).isEqualTo(300);
        assertThat(f.minHFN()).isEqualTo(120);
    }
    
    /** Quincena 1-15/11 de Katherine segun su hoja: 2/11 es festivo; sabado 14 es T1 (08:30-17:00). */
    @Test
    void quincenaDeKatherineSegunLaHoja() {
        List<Programacion> filas = List.of(
                turno(1, "15:30", "22:30"),
                turno(2, "08:30", "15:30"),
                turno(3, "08:30", "16:00"),
                turno(4, "08:30", "16:00"),
                turno(5, "08:30", "16:00"),
                turno(7, "17:00", "00:30"),
                turno(8, "08:30", "15:30"),
                turno(9, "16:00", "23:30"),
                turno(10, "16:00", "23:30"),
                turno(11, "16:00", "23:30"),
                turno(12, "16:00", "23:30"),
                turno(13, "16:00", "23:30"),
                turno(14, "08:30", "17:00"));

        FilaHoras f = calcular(true, filas, Set.of(LocalDate.of(2026, 11, 2)),
                LocalDate.of(2026, 11, 1), DOM_15);

        assertThat(f.minRN()).isEqualTo(1500);   // 25 h
        assertThat(f.minHED()).isEqualTo(180);   // 3 h
        assertThat(f.minHEN()).isEqualTo(180);   // 3 h
        assertThat(f.minHDF()).isEqualTo(1140);  // 19 h
        assertThat(f.minHFN()).isEqualTo(120);   // 2 h
    }

    /** DEC-040: una semana corta (30 h) también paga lo que pasa de 7 h en cada turno. */
    @Test
    void semanaCortaTambienPagaExtrasPorTurno() {
        List<Programacion> filas = List.of(turno(9, "08:30", "16:00"), turno(10, "08:30", "16:00"),
                turno(11, "16:00", "23:30"), turno(12, "16:00", "23:30"));

        FilaHoras f = calcular(true, filas, Set.of(), LUN_9, DOM_15);

        assertThat(f.minHED()).isEqualTo(60);   // 0,5 h por cada T1
        assertThat(f.minHEN()).isEqualTo(60);   // 0,5 h por cada T2
        assertThat(f.minRN()).isEqualTo(480);   // 4 h de noche normal por cada T2
        assertThat(f.minOrdinariaDiurna()).isEqualTo(840 + 360);
    }

    /** DEC-040: cada quincena se calcula sola; solo se lee el día anterior por los turnos que pasan la medianoche. */
    @Test
    void laQuincenaNoLeeLaSemanaDeOtroMes() {
        ProgramacionRepository programacionRepo = mock(ProgramacionRepository.class);
        FestivoService festivoService = mock(FestivoService.class);
        ParametroNominaService parametros = mock(ParametroNominaService.class);
        when(programacionRepo.findByFechaBetweenOrderByFechaAscTurnoOrdenAscPosicionAsc(any(), any()))
                .thenReturn(List.of(turno(16, "16:00", "23:30")));
        when(festivoService.fechasEntre(any(), any())).thenReturn(Set.of());
        when(parametros.valorVigente(eq(ClaveParametro.INICIO_JORNADA_NOCTURNA), any())).thenReturn(19);
        when(parametros.valorVigente(eq(ClaveParametro.FIN_JORNADA_NOCTURNA), any())).thenReturn(6);
        HorasQuincenaService servicio = new HorasQuincenaService(programacionRepo, mock(DescansoRepository.class),
                festivoService, mock(EmpleadoService.class), parametros, mock(NovedadRepository.class));

        FilaHoras f = servicio.calcular(LocalDate.of(2026, 11, 16), LocalDate.of(2026, 11, 30)).get(0);

        Mockito.verify(programacionRepo).findByFechaBetweenOrderByFechaAscTurnoOrdenAscPosicionAsc(
                LocalDate.of(2026, 11, 15), LocalDate.of(2026, 11, 30));
        assertThat(f.minHEN()).as("un solo turno de 7,5 h ya deja media hora extra").isEqualTo(30);
    }
}