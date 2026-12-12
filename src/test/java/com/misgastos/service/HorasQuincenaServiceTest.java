package com.misgastos.service;

import com.misgastos.model.ClaveParametro;
import com.misgastos.model.Descanso;
import com.misgastos.model.Empleado;
import com.misgastos.model.Programacion;
import com.misgastos.repository.DescansoRepository;
import com.misgastos.repository.ProgramacionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.YearMonth;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import com.misgastos.repository.NovedadRepository;

/** Horas por quincena, clasificadas por día calendario. Todo en memoria: no toca misgastos.db. */
class HorasQuincenaServiceTest {

    // Diciembre de 2026: el 1 es martes, el 5 sábado, el 6 domingo y el 8 festivo (martes)
    private static final LocalDate D1 = LocalDate.of(2026, 12, 1);
    private static final LocalDate D2 = LocalDate.of(2026, 12, 2);
    private static final LocalDate SABADO_5 = LocalDate.of(2026, 12, 5);
    private static final LocalDate DOMINGO_6 = LocalDate.of(2026, 12, 6);
    private static final LocalDate FESTIVO_8 = LocalDate.of(2026, 12, 8);
    private static final LocalDate DESDE = LocalDate.of(2026, 12, 1);
    private static final LocalDate HASTA = LocalDate.of(2026, 12, 15);

    private ProgramacionRepository progRepo;
    private DescansoRepository descRepo;
    private FestivoService festivoService;
    private EmpleadoService empleadoService;
    private ParametroNominaService parametros;
    private HorasQuincenaService servicio;
    private Empleado katherine;
    private Empleado cristian;

    @BeforeEach
    void preparar() {
        progRepo = mock(ProgramacionRepository.class);
        descRepo = mock(DescansoRepository.class);
        festivoService = mock(FestivoService.class);
        empleadoService = mock(EmpleadoService.class);
        parametros = mock(ParametroNominaService.class);
        servicio = new HorasQuincenaService(progRepo, descRepo, festivoService, empleadoService, parametros,
                mock(NovedadRepository.class));

        katherine = empleado(1L, "Katherine López", LocalDate.of(2026, 1, 1), null);
        cristian = empleado(3L, "Cristian Angarita", LocalDate.of(2026, 1, 1), null);
        when(empleadoService.listarTodos()).thenReturn(List.of(katherine, cristian));
        when(festivoService.fechasEntre(any(), any())).thenReturn(Set.of(FESTIVO_8));
        when(parametros.valorVigente(eq(ClaveParametro.INICIO_JORNADA_NOCTURNA), any(LocalDate.class))).thenReturn(19);
        when(parametros.valorVigente(eq(ClaveParametro.FIN_JORNADA_NOCTURNA), any(LocalDate.class))).thenReturn(6);
        when(descRepo.findByFechaBetweenOrderByFechaAsc(any(), any())).thenReturn(List.of());
        when(progRepo.findByFechaBetweenOrderByFechaAscTurnoOrdenAscPosicionAsc(any(), any())).thenReturn(List.of());
    }

    // ---------- Ayudas ----------

    private static Empleado empleado(Long id, String nombre, LocalDate ingreso, LocalDate retiro) {
        Empleado e = new Empleado();
        e.setId(id);
        e.setNombre(nombre);
        e.setFechaIngreso(ingreso);
        e.setFechaRetiro(retiro);
        return e;
    }

    private static Programacion turno(Empleado e, LocalDate fecha, int horaIn, int minIn, int horaOut, int minOut) {
        Programacion p = new Programacion();
        p.setFecha(fecha);
        p.setEmpleado(e);
        p.setHoraEntrada(LocalTime.of(horaIn, minIn));
        p.setHoraSalida(LocalTime.of(horaOut, minOut));
        return p;
    }

    private void conTurnos(Programacion... filas) {
        when(progRepo.findByFechaBetweenOrderByFechaAscTurnoOrdenAscPosicionAsc(any(), any()))
                .thenReturn(List.of(filas));
    }

    private static HorasQuincenaService.FilaHoras de(List<HorasQuincenaService.FilaHoras> r, Long empleadoId) {
        return r.stream().filter(f -> f.empleado().getId().equals(empleadoId)).findFirst().orElseThrow();
    }

    // ---------- Clasificación ----------

    @Test
    void ordinariaDiurna_diaNormal() {
        conTurnos(turno(katherine, D1, 8, 30, 16, 0));

        HorasQuincenaService.FilaHoras f = de(servicio.calcular(DESDE, HASTA), 1L);

        assertThat(f.minOrdinariaDiurna()).isEqualTo(420);
        assertThat(f.minHED()).as("DEC-040: lo que pasa de 7 h en el turno").isEqualTo(30);
        assertThat(f.minRN()).isZero();
        assertThat(f.minHDF()).isZero();
        assertThat(f.minHFN()).isZero();
        assertThat(f.diasConTurno()).isEqualTo(1);
    }

    @Test
    void turno2_conCorteDe7pm() {
        conTurnos(turno(katherine, D1, 16, 0, 23, 30));

        HorasQuincenaService.FilaHoras f = de(servicio.calcular(DESDE, HASTA), 1L);

        assertThat(f.minOrdinariaDiurna()).isEqualTo(180);
        assertThat(f.minRN()).isEqualTo(240);
        assertThat(f.minHEN()).as("DEC-040: la última media hora es extra nocturna").isEqualTo(30);
    }

    @Test
    void domingoTurno1_todoDominical() {
        conTurnos(turno(katherine, DOMINGO_6, 8, 30, 15, 30));

        HorasQuincenaService.FilaHoras f = de(servicio.calcular(DESDE, HASTA), 1L);

        assertThat(f.minHDF()).isEqualTo(420);
        assertThat(f.minTotal()).isEqualTo(420);
    }

    @Test
    void domingoTurno2_diurnaYNocturnaDominical() {
        conTurnos(turno(katherine, DOMINGO_6, 15, 30, 22, 30));

        HorasQuincenaService.FilaHoras f = de(servicio.calcular(DESDE, HASTA), 1L);

        assertThat(f.minHDF()).isEqualTo(210);
        assertThat(f.minHFN()).isEqualTo(210);
    }

    @Test
    void sabadoTurno2_cruzaMedianoche_clasificaPorDiaCalendario() {
        conTurnos(turno(katherine, SABADO_5, 17, 0, 0, 30));

        HorasQuincenaService.FilaHoras f = de(servicio.calcular(DESDE, HASTA), 1L);

        assertThat(f.minOrdinariaDiurna()).isEqualTo(120);   // sábado 17:00 a 19:00
        assertThat(f.minRN()).isEqualTo(300);                // sábado 19:00 a 24:00
        assertThat(f.minHFN()).isEqualTo(30);                // domingo 00:00 a 00:30
        assertThat(f.minTotal()).isEqualTo(450);
        assertThat(f.diasConTurno()).isEqualTo(1);
    }

    @Test
    void festivoEntreSemana_cuentaComoDominical() {
        conTurnos(turno(katherine, FESTIVO_8, 8, 30, 15, 30));

        HorasQuincenaService.FilaHoras f = de(servicio.calcular(DESDE, HASTA), 1L);

        assertThat(f.minHDF()).isEqualTo(420);
    }

    @Test
    void variasFilas_sumanYContanDias() {
        conTurnos(turno(katherine, D1, 8, 30, 16, 0), turno(katherine, D2, 8, 30, 16, 0));

        HorasQuincenaService.FilaHoras f = de(servicio.calcular(DESDE, HASTA), 1L);

        assertThat(f.minOrdinariaDiurna()).isEqualTo(840);
        assertThat(f.minHED()).isEqualTo(60);
        assertThat(f.diasConTurno()).isEqualTo(2);
    }

    // ---------- Bordes del rango ----------

    @Test
    void turnoDelDiaAnterior_aportaSusMinutosDelDiaDentroDelRango() {
        // Sábado 31/10 T2 hasta las 00:30 del domingo 1/11: esa media hora es de la quincena 1 de noviembre
        when(festivoService.fechasEntre(any(), any())).thenReturn(Set.of());
        conTurnos(turno(katherine, LocalDate.of(2026, 10, 31), 17, 0, 0, 30));

        HorasQuincenaService.FilaHoras f = de(
                servicio.calcular(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 15)), 1L);

        assertThat(f.minHFN()).isEqualTo(30);
        assertThat(f.minTotal()).isEqualTo(30);
        assertThat(f.diasConTurno()).isZero();
    }

    @Test
    void turnoDelUltimoDia_noAportaLoQueCaeDespuesDelRango() {
        when(festivoService.fechasEntre(any(), any())).thenReturn(Set.of());
        conTurnos(turno(katherine, LocalDate.of(2026, 11, 28), 17, 0, 0, 30));

        HorasQuincenaService.FilaHoras f = de(
                servicio.calcular(LocalDate.of(2026, 11, 16), LocalDate.of(2026, 11, 28)), 1L);

        assertThat(f.minOrdinariaDiurna()).isEqualTo(120);
        assertThat(f.minRN()).isEqualTo(300);
        assertThat(f.minHFN()).isZero();
        assertThat(f.minTotal()).isEqualTo(420);
    }

    // ---------- Descansos y empleados ----------

    @Test
    void descansos_seListanOrdenadosPorEmpleado() {
        Descanso d1 = descanso(katherine, LocalDate.of(2026, 12, 3));
        Descanso d2 = descanso(cristian, DOMINGO_6);
        Descanso d3 = descanso(katherine, LocalDate.of(2026, 12, 10));
        when(descRepo.findByFechaBetweenOrderByFechaAsc(any(), any())).thenReturn(List.of(d1, d2, d3));

        List<HorasQuincenaService.FilaHoras> r = servicio.calcular(DESDE, HASTA);

        assertThat(de(r, 1L).descansos()).containsExactly(LocalDate.of(2026, 12, 3), LocalDate.of(2026, 12, 10));
        assertThat(de(r, 3L).descansos()).containsExactly(DOMINGO_6);
    }

    private static Descanso descanso(Empleado e, LocalDate fecha) {
        Descanso d = new Descanso();
        d.setEmpleado(e);
        d.setFecha(fecha);
        return d;
    }

    @Test
    void empleados_soloLosVigentesEnElRango() {
        Empleado retirado = empleado(4L, "Iván Rendón", LocalDate.of(2026, 1, 1), LocalDate.of(2026, 11, 20));
        Empleado futuro = empleado(5L, "Marisella Grajales", LocalDate.of(2026, 12, 20), null);
        when(empleadoService.listarTodos()).thenReturn(List.of(katherine, cristian, retirado, futuro));

        List<HorasQuincenaService.FilaHoras> r = servicio.calcular(DESDE, HASTA);

        assertThat(r).extracting(f -> f.empleado().getId()).containsExactlyInAnyOrder(1L, 3L);
        // Ordenados por nombre
        assertThat(r.get(0).empleado().getNombre()).isEqualTo("Cristian Angarita");
    }

    // ---------- Parámetros ----------

    @Test
    void jornadaNocturna_seLeePorDia() {
        // Hipótesis de prueba: el 1/12 el inicio vale 21 y el 2/12 vale 19
        when(parametros.valorVigente(ClaveParametro.INICIO_JORNADA_NOCTURNA, D1)).thenReturn(21);
        conTurnos(turno(katherine, D1, 16, 0, 23, 30), turno(katherine, D2, 16, 0, 23, 30));

        HorasQuincenaService.FilaHoras f = de(servicio.calcular(DESDE, HASTA), 1L);

        // 1/12: 16:00-21:00 diurna (300), 21:00-23:00 RN (120). 2/12: 16:00-19:00 diurna (180), 19:00-23:00 RN (240).
        // La última media hora de cada turno es HEN (DEC-040).
        assertThat(f.minOrdinariaDiurna()).isEqualTo(480);
        assertThat(f.minRN()).isEqualTo(360);
        assertThat(f.minHEN()).isEqualTo(60);
    }

    @Test
    void faltaParametro_seDetiene() {
        when(parametros.valorVigente(eq(ClaveParametro.INICIO_JORNADA_NOCTURNA), any(LocalDate.class)))
                .thenThrow(new RuntimeException("Falta el parámetro 'Inicio de la jornada nocturna' vigente el 2026-12-01"));
        conTurnos(turno(katherine, D1, 8, 30, 16, 0));

        assertThatThrownBy(() -> servicio.calcular(DESDE, HASTA)).hasMessageContaining("Falta el parámetro");
    }

    @Test
    void sinFilas_noPideParametros() {
        when(parametros.valorVigente(eq(ClaveParametro.INICIO_JORNADA_NOCTURNA), any(LocalDate.class)))
                .thenThrow(new RuntimeException("Falta el parámetro"));

        List<HorasQuincenaService.FilaHoras> r = servicio.calcular(DESDE, HASTA);

        assertThat(r).hasSize(2);
        assertThat(r).allMatch(f -> f.minTotal() == 0 && f.diasConTurno() == 0);
    }

    @Test
    void inicioIgualAFin_seDetiene() {
        when(parametros.valorVigente(eq(ClaveParametro.FIN_JORNADA_NOCTURNA), any(LocalDate.class))).thenReturn(19);
        conTurnos(turno(katherine, D1, 8, 30, 16, 0));

        assertThatThrownBy(() -> servicio.calcular(DESDE, HASTA)).hasMessageContaining("no pueden ser iguales");
    }

    // ---------- Validaciones y ayudas puras ----------

    @Test
    void rangoInvalido() {
        assertThatThrownBy(() -> servicio.calcular(null, HASTA)).hasMessageContaining("obligatorio");
        assertThatThrownBy(() -> servicio.calcular(HASTA, DESDE)).hasMessageContaining("posterior");
        assertThatThrownBy(() -> servicio.calcular(DESDE, DESDE.plusDays(62))).hasMessageContaining("62");
    }

    @Test
    void quincena_fechas() {
        HorasQuincenaService.Quincena q1 = HorasQuincenaService.quincena(YearMonth.of(2026, 11), 1);
        HorasQuincenaService.Quincena q2 = HorasQuincenaService.quincena(YearMonth.of(2026, 11), 2);
        HorasQuincenaService.Quincena feb = HorasQuincenaService.quincena(YearMonth.of(2026, 2), 2);

        assertThat(q1.desde()).isEqualTo(LocalDate.of(2026, 11, 1));
        assertThat(q1.hasta()).isEqualTo(LocalDate.of(2026, 11, 15));
        assertThat(q2.desde()).isEqualTo(LocalDate.of(2026, 11, 16));
        assertThat(q2.hasta()).isEqualTo(LocalDate.of(2026, 11, 30));
        assertThat(feb.hasta()).isEqualTo(LocalDate.of(2026, 2, 28));
        assertThatThrownBy(() -> HorasQuincenaService.quincena(YearMonth.of(2026, 11), 3))
                .hasMessageContaining("1 o 2");
    }

    @Test
    void esNocturna_limites() {
        int inicio = 19 * 60;
        int fin = 6 * 60;
        assertThat(HorasQuincenaService.esNocturna(18 * 60 + 59, inicio, fin)).isFalse();
        assertThat(HorasQuincenaService.esNocturna(19 * 60, inicio, fin)).isTrue();
        assertThat(HorasQuincenaService.esNocturna(0, inicio, fin)).isTrue();
        assertThat(HorasQuincenaService.esNocturna(5 * 60 + 59, inicio, fin)).isTrue();
        assertThat(HorasQuincenaService.esNocturna(6 * 60, inicio, fin)).isFalse();
    }

    @Test
    void claseHora_clasifica() {
        assertThat(HorasQuincenaService.ClaseHora.de(false, false)).isEqualTo(HorasQuincenaService.ClaseHora.ORDINARIA_DIURNA);
        assertThat(HorasQuincenaService.ClaseHora.de(false, true)).isEqualTo(HorasQuincenaService.ClaseHora.RN);
        assertThat(HorasQuincenaService.ClaseHora.de(true, false)).isEqualTo(HorasQuincenaService.ClaseHora.HDF);
        assertThat(HorasQuincenaService.ClaseHora.de(true, true)).isEqualTo(HorasQuincenaService.ClaseHora.HFN);
    }
}