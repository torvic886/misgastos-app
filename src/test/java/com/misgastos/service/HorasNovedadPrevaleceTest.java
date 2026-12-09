package com.misgastos.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.misgastos.model.ClaveParametro;
import com.misgastos.model.Empleado;
import com.misgastos.model.Novedad;
import com.misgastos.model.Programacion;
import com.misgastos.model.TipoNovedad;
import com.misgastos.model.Turno;
import com.misgastos.repository.DescansoRepository;
import com.misgastos.repository.NovedadRepository;
import com.misgastos.repository.ProgramacionRepository;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * DEC-004, opción A: si el mismo día hay turno y una novedad que impide trabajar, la novedad
 * prevalece y ese turno no se paga ni cuenta para el tope semanal. Datos sintéticos, sin base.
 */
class HorasNovedadPrevaleceTest {

    private static final LocalDate DESDE = LocalDate.of(2026, 12, 1);
    private static final LocalDate HASTA = LocalDate.of(2026, 12, 15);
    private static final LocalDate LUNES_14 = LocalDate.of(2026, 12, 14);
    private static final LocalDate DOMINGO_13 = LocalDate.of(2026, 12, 13);

    private final Empleado ivan = empleado(3L, "Iván Sintético");
    private final Empleado ana = empleado(1L, "Ana Sintética");
    private final List<Programacion> turnos = new ArrayList<>();
    private final List<Novedad> novedades = new ArrayList<>();
    private HorasQuincenaService servicio;

    @BeforeEach
    void preparar() {
        ProgramacionRepository progRepo = mock(ProgramacionRepository.class);
        DescansoRepository descRepo = mock(DescansoRepository.class);
        FestivoService festivos = mock(FestivoService.class);
        EmpleadoService empleados = mock(EmpleadoService.class);
        ParametroNominaService parametros = mock(ParametroNominaService.class);
        NovedadRepository novRepo = mock(NovedadRepository.class);
        when(empleados.listarTodos()).thenReturn(List.of(ana, ivan));
        when(festivos.fechasEntre(any(), any())).thenReturn(Set.of());
        when(parametros.valorVigente(eq(ClaveParametro.INICIO_JORNADA_NOCTURNA), any(LocalDate.class))).thenReturn(19);
        when(parametros.valorVigente(eq(ClaveParametro.FIN_JORNADA_NOCTURNA), any(LocalDate.class))).thenReturn(6);
        when(descRepo.findByFechaBetweenOrderByFechaAsc(any(), any())).thenReturn(List.of());
        when(progRepo.findByFechaBetweenOrderByFechaAscTurnoOrdenAscPosicionAsc(any(), any())).thenReturn(turnos);
        when(novRepo.findByFechaDesdeLessThanEqualAndFechaHastaGreaterThanEqualOrderByFechaDesdeAsc(any(), any()))
                .thenReturn(novedades);
        servicio = new HorasQuincenaService(progRepo, descRepo, festivos, empleados, parametros, novRepo);
    }

    @Test
    void conIncapacidadElTurnoDeEseDiaNoSePaga() {
        turnos.add(turno(ivan, DOMINGO_13, 8, 15));
        turnos.add(turno(ivan, LUNES_14, 8, 15));
        novedades.add(novedad(ivan, TipoNovedad.INCAPACIDAD, DOMINGO_13, DOMINGO_13));

        HorasQuincenaService.FilaHoras f = de(servicio.calcular(DESDE, HASTA), ivan);

        assertThat(f.minHDF()).as("el domingo incapacitado no paga dominical").isZero();
        assertThat(f.minOrdinariaDiurna()).isEqualTo(420); // solo el lunes
        assertThat(f.diasConTurno()).isEqualTo(1);
    }

    @Test
    void permisoVacacionesYFaltaTambienPrevalecen() {
        for (TipoNovedad tipo : List.of(TipoNovedad.PERMISO, TipoNovedad.VACACIONES, TipoNovedad.FALTA)) {
            turnos.clear();
            novedades.clear();
            turnos.add(turno(ivan, LUNES_14, 8, 15));
            novedades.add(novedad(ivan, tipo, LUNES_14, LUNES_14));
            assertThat(de(servicio.calcular(DESDE, HASTA), ivan).diasConTurno()).as(tipo.name()).isZero();
        }
    }

    @Test
    void cambioDeTurnoYNotaNoQuitanHoras() {
        turnos.add(turno(ivan, LUNES_14, 8, 15));
        novedades.add(novedad(ivan, TipoNovedad.CAMBIO_TURNO, LUNES_14, LUNES_14));
        novedades.add(novedad(ivan, TipoNovedad.NOTA, LUNES_14, LUNES_14));
        assertThat(de(servicio.calcular(DESDE, HASTA), ivan).minOrdinariaDiurna()).isEqualTo(420);
    }

    @Test
    void soloAfectaALaPersonaConNovedadYQuienCubreCobra() {
        turnos.add(turno(ivan, DOMINGO_13, 8, 15));
        turnos.add(turno(ana, DOMINGO_13, 8, 15)); // Ana lo cubre
        novedades.add(novedad(ivan, TipoNovedad.INCAPACIDAD, LocalDate.of(2026, 12, 10), DOMINGO_13));

        assertThat(de(servicio.calcular(DESDE, HASTA), ivan).minHDF()).isZero();
        assertThat(de(servicio.calcular(DESDE, HASTA), ana).minHDF()).isEqualTo(420);
    }

    @Test
    void sinNovedadesTodoSigueIgual() {
        turnos.add(turno(ivan, DOMINGO_13, 8, 15));
        assertThat(de(servicio.calcular(DESDE, HASTA), ivan).minHDF()).isEqualTo(420);
    }

    private static HorasQuincenaService.FilaHoras de(List<HorasQuincenaService.FilaHoras> filas, Empleado e) {
        return filas.stream().filter(f -> f.empleado().getId().equals(e.getId())).findFirst().orElseThrow();
    }

    private static Programacion turno(Empleado e, LocalDate fecha, int entrada, int salida) {
        Turno t = new Turno();
        t.setId(1L);
        t.setNombre("Turno 1");
        t.setOrden(1);
        Programacion p = new Programacion();
        p.setEmpleado(e);
        p.setTurno(t);
        p.setFecha(fecha);
        p.setPosicion(1);
        p.setHoraEntrada(LocalTime.of(entrada, 0));
        p.setHoraSalida(LocalTime.of(salida, 0));
        return p;
    }

    private static Novedad novedad(Empleado e, TipoNovedad tipo, LocalDate desde, LocalDate hasta) {
        Novedad n = new Novedad();
        n.setEmpleado(e);
        n.setTipo(tipo.name());
        n.setFechaDesde(desde);
        n.setFechaHasta(hasta);
        return n;
    }

    private static Empleado empleado(Long id, String nombre) {
        Empleado e = new Empleado();
        e.setId(id);
        e.setNombre(nombre);
        e.setFechaIngreso(LocalDate.of(2026, 1, 1));
        return e;
    }
}
