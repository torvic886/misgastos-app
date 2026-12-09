package com.misgastos.service;

import com.misgastos.model.Empleado;
import com.misgastos.model.EncargadaSemana;
import com.misgastos.model.Programacion;
import com.misgastos.model.Turno;
import com.misgastos.repository.DescansoRepository;
import com.misgastos.repository.EncargadaSemanaRepository;
import com.misgastos.repository.ProgramacionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Refuerzo de recaudo: los días 1 y 16 (domingo → lunes) el turno con refuerzo lleva
 * una encargada más. Datos sintéticos en memoria, sin base de datos.
 */
class ProgramacionServiceRecaudoTest {

    /** Semana del 30/11 al 6/12/2026: el martes 1/12 es día de recaudo. */
    private static final LocalDate LUNES = LocalDate.of(2026, 11, 30);
    private static final LocalDate DIA_1 = LocalDate.of(2026, 12, 1);

    private final Turno turno1 = turno(1L, "Turno 1", true);
    private final Turno turno2 = turno(2L, "Turno 2", false);
    private final Empleado ana = empleado(1L, "Ana Sintética", true);
    private final Empleado bea = empleado(2L, "Bea Sintética", true);
    private final Empleado carlos = empleado(3L, "Carlos Sintético", false);
    private final Empleado dario = empleado(4L, "Darío Sintético", false);

    private ProgramacionRepository programacionRepository;
    private EncargadaSemanaRepository encargadaSemanaRepository;
    private ProgramacionService servicio;

    @BeforeEach
    void preparar() {
        programacionRepository = mock(ProgramacionRepository.class);
        encargadaSemanaRepository = mock(EncargadaSemanaRepository.class);
        EmpleadoService empleadoService = mock(EmpleadoService.class);
        when(empleadoService.listarTodos()).thenReturn(List.of(ana, bea, carlos, dario));
        TurnoService turnoService = mock(TurnoService.class);
        when(turnoService.listarTodos()).thenReturn(List.of(turno1, turno2));
        when(turnoService.listarActivos()).thenReturn(List.of(turno1, turno2));
        servicio = new ProgramacionService(programacionRepository, mock(DescansoRepository.class),
                encargadaSemanaRepository, mock(FestivoService.class), empleadoService, turnoService,
                mock(AuditoriaService.class), mock(HorarioEspecialService.class), mock(NovedadService.class),
                mock(PreferenciaService.class));
    }

    // ---------- Regla del día ----------

    @Test
    void elUnoYElDieciseisSonDiaDeRecaudo() {
        assertThat(ProgramacionService.esDiaRecaudo(LocalDate.of(2026, 12, 1))).isTrue();  // martes
        assertThat(ProgramacionService.esDiaRecaudo(LocalDate.of(2026, 12, 16))).isTrue(); // miércoles
        assertThat(ProgramacionService.esDiaRecaudo(LocalDate.of(2026, 12, 2))).isFalse();
        assertThat(ProgramacionService.esDiaRecaudo(LocalDate.of(2026, 12, 15))).isFalse();
    }

    @Test
    void siCaeDomingoPasaAlLunes() {
        // 1/3/2026 y 16/8/2026 son domingo
        assertThat(ProgramacionService.esDiaRecaudo(LocalDate.of(2026, 3, 1))).isFalse();
        assertThat(ProgramacionService.esDiaRecaudo(LocalDate.of(2026, 3, 2))).isTrue();
        assertThat(ProgramacionService.esDiaRecaudo(LocalDate.of(2026, 8, 16))).isFalse();
        assertThat(ProgramacionService.esDiaRecaudo(LocalDate.of(2026, 8, 17))).isTrue();
        // Un 2 o 17 que no es lunes no es día de recaudo
        assertThat(ProgramacionService.esDiaRecaudo(LocalDate.of(2026, 12, 17))).isFalse();
    }

    // ---------- Avisos ----------

    @Test
    void sinElRefuerzoAvisaQueFalta() {
        List<ProgramacionService.Asignacion> celdas = List.of(
                new ProgramacionService.Asignacion(DIA_1, ana.getId(), turno1.getId()),
                new ProgramacionService.Asignacion(DIA_1, carlos.getId(), turno1.getId()));

        assertThat(mensajesDelDia(celdas)).anyMatch(m -> m.startsWith("Día de recaudo: falta el refuerzo en Turno 1"));
    }

    @Test
    void conElRefuerzoNoAvisaQueSobraGente() {
        List<ProgramacionService.Asignacion> celdas = List.of(
                new ProgramacionService.Asignacion(DIA_1, ana.getId(), turno1.getId()),
                new ProgramacionService.Asignacion(DIA_1, carlos.getId(), turno1.getId()),
                new ProgramacionService.Asignacion(DIA_1, bea.getId(), turno1.getId()));

        assertThat(mensajesDelDia(celdas))
                .noneMatch(m -> m.contains("Turno 1") && (m.contains("Sobra") || m.contains("Falta")
                        || m.contains("recaudo")));
    }

    @Test
    void unTurnoSinRefuerzoSigueConSusCupos() {
        List<ProgramacionService.Asignacion> celdas = List.of(
                new ProgramacionService.Asignacion(DIA_1, bea.getId(), turno2.getId()),
                new ProgramacionService.Asignacion(DIA_1, dario.getId(), turno2.getId()),
                new ProgramacionService.Asignacion(DIA_1, carlos.getId(), turno2.getId()));

        assertThat(mensajesDelDia(celdas)).anyMatch(m -> m.startsWith("Sobra gente en Turno 2"));
    }

    // ---------- Copia de la semana ----------

    @Test
    void alCopiarLaSemanaElRefuerzoNoSeArrastra() {
        // Semana anterior: Ana encargada del Turno 1 y Bea del Turno 2. El 1/12 Bea hace el refuerzo.
        List<Programacion> guardada = new ArrayList<>();
        for (int d = 0; d < 7; d++) {
            LocalDate f = LUNES.plusDays(d);
            guardada.add(programacion(f, turno1, ana));
            guardada.add(programacion(f, turno1, carlos));
            guardada.add(programacion(f, f.equals(DIA_1) ? turno1 : turno2, bea));
            guardada.add(programacion(f, turno2, dario));
        }
        when(programacionRepository.findByFechaBetweenOrderByFechaAscTurnoOrdenAscPosicionAsc(LUNES,
                LUNES.plusDays(6))).thenReturn(guardada);
        when(encargadaSemanaRepository.deSemana(LUNES)).thenReturn(List.of(
                encargada(turno1, ana), encargada(turno2, bea)));

        ProgramacionService.PropuestaSemana propuesta = servicio.copiarDeAnterior(LUNES.plusDays(7));

        // Las encargadas intercambian: Bea pasa al Turno 1 toda la semana, también el martes 8
        assertThat(turnoDe(propuesta, bea, DIA_1.plusDays(7))).isEqualTo(turno1.getId());
        assertThat(turnoDe(propuesta, bea, DIA_1.plusDays(8))).isEqualTo(turno1.getId());
        // Y nadie queda de más: el martes 8 el Turno 1 tiene sus 2 cupos
        long enTurno1 = propuesta.asignaciones().stream()
                .filter(a -> a.fecha().equals(DIA_1.plusDays(7)) && turno1.getId().equals(a.turnoId()))
                .count();
        assertThat(enTurno1).isEqualTo(2);
    }

    // ---------- Ayudas ----------

    private List<String> mensajesDelDia(List<ProgramacionService.Asignacion> celdas) {
        return servicio.avisos(LUNES, celdas).stream()
                .filter(a -> a.fecha().equals(DIA_1))
                .map(ProgramacionService.Aviso::mensaje)
                .toList();
    }

    private static Long turnoDe(ProgramacionService.PropuestaSemana p, Empleado e, LocalDate fecha) {
        return p.asignaciones().stream()
                .filter(a -> a.fecha().equals(fecha) && a.empleadoId().equals(e.getId()))
                .map(ProgramacionService.Asignacion::turnoId)
                .findFirst().orElse(-1L);
    }

    private static Turno turno(Long id, String nombre, boolean refuerzo) {
        Turno t = new Turno();
        t.setId(id);
        t.setNombre(nombre);
        t.setEtiqueta(String.valueOf(id));
        t.setCupos(2);
        t.setOrden(id.intValue());
        t.setRefuerzoRecaudo(refuerzo);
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

    private static Programacion programacion(LocalDate fecha, Turno turno, Empleado e) {
        Programacion p = new Programacion();
        p.setFecha(fecha);
        p.setTurno(turno);
        p.setEmpleado(e);
        return p;
    }

    private static EncargadaSemana encargada(Turno turno, Empleado e) {
        EncargadaSemana es = new EncargadaSemana();
        es.setLunes(LUNES);
        es.setTurno(turno);
        es.setEmpleado(e);
        return es;
    }
}
