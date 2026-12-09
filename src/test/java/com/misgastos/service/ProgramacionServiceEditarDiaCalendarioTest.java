package com.misgastos.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.misgastos.model.Empleado;
import com.misgastos.model.EncargadaSemana;
import com.misgastos.model.Programacion;
import com.misgastos.model.Turno;
import com.misgastos.repository.DescansoRepository;
import com.misgastos.repository.EncargadaSemanaRepository;
import com.misgastos.repository.ProgramacionRepository;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/**
 * "Editar este día" del calendario: solo cambia las celdas de ese día y guarda con
 * guardarSemana, sin tocar los demás días ni las encargadas. Datos sintéticos en
 * memoria, sin base de datos.
 */
class ProgramacionServiceEditarDiaCalendarioTest {

    private static final LocalDate LUNES = LocalDate.of(2026, 12, 14);
    private static final LocalDate MARTES = LUNES.plusDays(1);

    private final Turno t1 = turno(1L);
    private final Turno t2 = turno(2L);
    private final Empleado ana = empleado(1L, "Ana Sintética", true);
    private final Empleado ivan = empleado(3L, "Iván Sintético", false);

    private ProgramacionService servicio;

    @BeforeEach
    void preparar() {
        ProgramacionRepository repo = mock(ProgramacionRepository.class);
        EncargadaSemanaRepository encargadas = mock(EncargadaSemanaRepository.class);
        List<Programacion> filas = new ArrayList<>();
        for (int d = 0; d < 7; d++) {
            filas.add(fila(LUNES.plusDays(d), t1, ana));
            filas.add(fila(LUNES.plusDays(d), t1, ivan));
        }
        when(repo.findByFechaBetweenOrderByFechaAscTurnoOrdenAscPosicionAsc(LUNES, LUNES.plusDays(6)))
                .thenReturn(filas);
        EncargadaSemana es = new EncargadaSemana();
        es.setSemanaInicio(LUNES.toString());
        es.setTurno(t1);
        es.setEmpleado(ana);
        when(encargadas.deSemana(LUNES)).thenReturn(List.of(es));
        EmpleadoService empleados = mock(EmpleadoService.class);
        when(empleados.listarTodos()).thenReturn(List.of(ana, ivan));
        TurnoService turnos = mock(TurnoService.class);
        when(turnos.listarTodos()).thenReturn(List.of(t1, t2));
        servicio = spy(new ProgramacionService(repo, mock(DescansoRepository.class), encargadas,
                mock(FestivoService.class), empleados, turnos, mock(AuditoriaService.class),
                mock(HorarioEspecialService.class), mock(NovedadService.class), mock(PreferenciaService.class)));
    }

    @Test
    void soloCambiaLasCeldasDelDiaYConservaLasDemas() {
        // El martes Iván pasa a descanso y Ana al Turno 2
        List<ProgramacionService.Asignacion> semana = servicio.semanaConDia(MARTES, List.of(
                new ProgramacionService.Asignacion(MARTES, ivan.getId(), null),
                new ProgramacionService.Asignacion(MARTES, ana.getId(), t2.getId())));
        assertThat(semana).hasSize(14);
        assertThat(semana).filteredOn(a -> a.fecha().equals(MARTES)).containsExactlyInAnyOrder(
                new ProgramacionService.Asignacion(MARTES, ivan.getId(), null),
                new ProgramacionService.Asignacion(MARTES, ana.getId(), t2.getId()));
        assertThat(semana).filteredOn(a -> !a.fecha().equals(MARTES))
                .allMatch(a -> t1.getId().equals(a.turnoId()));
    }

    @Test
    void dejarAAlguienSinAsignarQuitaSuCeldaDeEseDia() {
        List<ProgramacionService.Asignacion> semana = servicio.semanaConDia(MARTES, List.of(
                new ProgramacionService.Asignacion(MARTES, ana.getId(), t1.getId())));
        assertThat(semana).hasSize(13);
        assertThat(semana).noneMatch(a -> a.fecha().equals(MARTES) && a.empleadoId().equals(ivan.getId()));
    }

    @Test
    @SuppressWarnings("unchecked")
    void guardaConElGuardadoDeLaSemanaYLasMismasEncargadas() {
        doReturn(1).when(servicio).guardarSemana(eq(LUNES), anyList(), anyMap());
        int n = servicio.guardarDia(MARTES, List.of(
                new ProgramacionService.Asignacion(MARTES, ana.getId(), t1.getId()),
                new ProgramacionService.Asignacion(MARTES, ivan.getId(), null)));
        assertThat(n).isEqualTo(1);
        ArgumentCaptor<List<ProgramacionService.Asignacion>> celdas = ArgumentCaptor.forClass(List.class);
        ArgumentCaptor<Map<Long, Long>> enc = ArgumentCaptor.forClass(Map.class);
        verify(servicio).guardarSemana(eq(LUNES), celdas.capture(), enc.capture());
        assertThat(celdas.getValue()).hasSize(14);
        assertThat(enc.getValue()).containsExactly(Map.entry(t1.getId(), ana.getId()));
    }

    @Test
    void rechazaUnaCeldaDeOtroDiaSinGuardar() {
        assertThatThrownBy(() -> servicio.guardarDia(MARTES, List.of(
                new ProgramacionService.Asignacion(LUNES, ana.getId(), t1.getId()))))
                .hasMessageContaining("otro día");
        verify(servicio, never()).guardarSemana(any(), anyList(), anyMap());
    }

    private static Programacion fila(LocalDate fecha, Turno t, Empleado e) {
        Programacion p = new Programacion();
        p.setFecha(fecha);
        p.setTurno(t);
        p.setEmpleado(e);
        p.setPosicion(1);
        p.setHoraEntrada(LocalTime.of(7, 0));
        p.setHoraSalida(LocalTime.of(15, 0));
        return p;
    }

    private static Turno turno(Long id) {
        Turno t = new Turno();
        t.setId(id);
        t.setNombre("Turno " + id);
        t.setEtiqueta(String.valueOf(id));
        t.setCupos(2);
        t.setOrden(id.intValue());
        return t;
    }

    private static Empleado empleado(Long id, String nombre, boolean encargada) {
        Empleado e = new Empleado();
        e.setId(id);
        e.setNombre(nombre);
        e.setEsEncargada(encargada);
        e.setFechaIngreso(LocalDate.of(2026, 1, 1));
        return e;
    }
}
