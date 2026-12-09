package com.misgastos.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.misgastos.model.Empleado;
import com.misgastos.model.Programacion;
import com.misgastos.model.Turno;
import com.misgastos.repository.DescansoRepository;
import com.misgastos.repository.EncargadaSemanaRepository;
import com.misgastos.repository.ProgramacionRepository;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Al cambiar el horario de un turno, solo sus celdas programadas en el rango
 * toman el horario nuevo. Datos sintéticos en memoria, sin base de datos.
 */
class ProgramacionServiceHorarioTurnoTest {

    private static final LocalDate DESDE = LocalDate.of(2026, 12, 7);
    private static final LocalDate HASTA = DESDE.plusWeeks(26).minusDays(1);

    private final Turno t1 = turno(1L, "1");
    private final Turno t2 = turno(2L, "2");
    private final Empleado ana = empleado(1L, "Ana Sintética");

    private ProgramacionRepository repo;
    private HorarioEspecialService horarios;
    private AuditoriaService auditoria;
    private ProgramacionService servicio;

    private Programacion filaT1;
    private Programacion filaT1YaAlDia;
    private Programacion filaT2;

    @BeforeEach
    void preparar() {
        repo = mock(ProgramacionRepository.class);
        horarios = mock(HorarioEspecialService.class);
        auditoria = mock(AuditoriaService.class);
        servicio = new ProgramacionService(repo, mock(DescansoRepository.class),
                mock(EncargadaSemanaRepository.class), mock(FestivoService.class), mock(EmpleadoService.class),
                mock(TurnoService.class), auditoria, horarios, mock(NovedadService.class),
                mock(PreferenciaService.class));
        // El Turno 1 pasó de 06:00-14:00 a 07:00-15:00; el Turno 2 no cambió
        filaT1 = fila(10L, DESDE, t1, LocalTime.of(6, 0), LocalTime.of(14, 0));
        filaT1YaAlDia = fila(11L, DESDE.plusDays(1), t1, LocalTime.of(7, 0), LocalTime.of(15, 0));
        filaT2 = fila(12L, DESDE, t2, LocalTime.of(10, 0), LocalTime.of(18, 0));
        when(repo.findByFechaBetweenOrderByFechaAscTurnoOrdenAscPosicionAsc(DESDE, HASTA))
                .thenReturn(List.of(filaT1, filaT1YaAlDia, filaT2));
        when(repo.findById(10L)).thenReturn(Optional.of(filaT1));
        when(horarios.horarioDelDia(eq(t1), any(), anyBoolean()))
                .thenReturn(new HorarioEspecialService.Horario(LocalTime.of(7, 0), LocalTime.of(15, 0)));
        when(horarios.horarioDelDia(eq(t2), any(), anyBoolean()))
                .thenReturn(new HorarioEspecialService.Horario(LocalTime.of(14, 0), LocalTime.of(22, 0)));
    }

    @Test
    void laVistaPreviaSoloListaLasCeldasDelTurnoConHorarioAnterior() {
        List<ProgramacionService.CambioHora> cambios = servicio.previsualizarRecalculoTurno(1L, DESDE, HASTA);
        assertThat(cambios).extracting(ProgramacionService.CambioHora::programacionId).containsExactly(10L);
    }

    @Test
    void actualizaSoloElTurnoIndicadoYDejaUnSoloRegistro() {
        int n = servicio.recalcularHorasTurno(1L, DESDE, HASTA);
        assertThat(n).isEqualTo(1);
        assertThat(filaT1.getHoraEntrada()).isEqualTo(LocalTime.of(7, 0));
        assertThat(filaT1.getHoraSalida()).isEqualTo(LocalTime.of(15, 0));
        // El Turno 2 tiene otra hora que su horario (cambio manual) y no se toca
        assertThat(filaT2.getHoraEntrada()).isEqualTo(LocalTime.of(10, 0));
        verify(repo, times(1)).save(filaT1);
        verify(repo, never()).save(filaT2);
        verify(auditoria, times(1)).registrarCambio(eq("RECALCULAR_HORAS"), anyString());
    }

    @Test
    void sinCambiosNoGuardaNiRegistra() {
        when(repo.findByFechaBetweenOrderByFechaAscTurnoOrdenAscPosicionAsc(DESDE, HASTA))
                .thenReturn(List.of(filaT1YaAlDia));
        assertThat(servicio.recalcularHorasTurno(1L, DESDE, HASTA)).isZero();
        verify(repo, never()).save(any());
        verify(auditoria, never()).registrarCambio(anyString(), anyString());
    }

    @Test
    void rechazaFechasInvertidas() {
        assertThatThrownBy(() -> servicio.previsualizarRecalculoTurno(1L, HASTA, DESDE))
                .hasMessageContaining("no válidos");
    }

    private static Programacion fila(Long id, LocalDate fecha, Turno t, LocalTime entrada, LocalTime salida) {
        Programacion p = new Programacion();
        p.setId(id);
        p.setFecha(fecha);
        p.setTurno(t);
        p.setEmpleado(empleado(5L, "Rotativo Sintético"));
        p.setPosicion(1);
        p.setHoraEntrada(entrada);
        p.setHoraSalida(salida);
        return p;
    }

    private static Turno turno(Long id, String etiqueta) {
        Turno t = new Turno();
        t.setId(id);
        t.setNombre("Turno " + etiqueta);
        t.setEtiqueta(etiqueta);
        t.setCupos(2);
        t.setOrden(id.intValue());
        return t;
    }

    private static Empleado empleado(Long id, String nombre) {
        Empleado e = new Empleado();
        e.setId(id);
        e.setNombre(nombre);
        e.setFechaIngreso(LocalDate.of(2026, 1, 1));
        return e;
    }
}
