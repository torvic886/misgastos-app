package com.misgastos.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.misgastos.model.ClaveParametro;
import com.misgastos.model.Empleado;
import com.misgastos.model.Programacion;
import com.misgastos.model.Turno;
import com.misgastos.repository.DescansoRepository;
import com.misgastos.repository.EncargadaSemanaRepository;
import com.misgastos.repository.NovedadRepository;
import com.misgastos.repository.ProgramacionRepository;
import com.misgastos.service.HorasQuincenaService.FilaHoras;
import com.misgastos.service.ProgramacionService.Asignacion;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** DEC-042: doble turno del 24 y el 31 de diciembre. Datos sintéticos, sin base de datos. */
class DobleTurnoTest {

    private static final LocalDate JUEVES_24 = LocalDate.of(2026, 12, 24);
    private static final LocalDate LUNES = LocalDate.of(2026, 12, 21);

    private final Turno t1 = turno(1L, "1", 1);
    private final Turno t2 = turno(2L, "2", 2);
    private final Turno medio = turno(3L, "½", 3);
    private final Empleado ana = empleado(1L, "Ana Sintética");
    private final Empleado bruno = empleado(2L, "Bruno Sintético");
    private final Empleado carla = empleado(3L, "Carla Sintética");

    private ProgramacionRepository repo;
    private AuditoriaService auditoria;
    private ProgramacionService servicio;

    @BeforeEach
    void preparar() {
        repo = mock(ProgramacionRepository.class);
        auditoria = mock(AuditoriaService.class);
        TurnoService turnos = mock(TurnoService.class);
        when(turnos.listarActivos()).thenReturn(List.of(medio, t2, t1));
        when(turnos.listarTodos()).thenReturn(List.of(t1, t2, medio));
        HorarioEspecialService horarios = mock(HorarioEspecialService.class);
        when(horarios.horarioDelDia(eq(t1), any(), anyBoolean()))
                .thenReturn(new HorarioEspecialService.Horario(LocalTime.of(8, 30), LocalTime.of(16, 0)));
        when(horarios.horarioDelDia(eq(t2), any(), anyBoolean()))
                .thenReturn(new HorarioEspecialService.Horario(LocalTime.of(16, 0), LocalTime.of(23, 30)));
        EmpleadoService empleados = mock(EmpleadoService.class);
        when(empleados.listarTodos()).thenReturn(List.of(ana, bruno, carla));
        servicio = spy(new ProgramacionService(repo, mock(DescansoRepository.class),
                mock(EncargadaSemanaRepository.class), mock(FestivoService.class), empleados, turnos, auditoria,
                horarios, mock(NovedadService.class), mock(PreferenciaService.class)));
    }

    @Test
    void soloEl24YEl31DeDiciembre() {
        assertThat(ProgramacionService.esFechaDobleTurno(LocalDate.of(2026, 12, 24))).isTrue();
        assertThat(ProgramacionService.esFechaDobleTurno(LocalDate.of(2031, 12, 31))).isTrue();
        assertThat(ProgramacionService.esFechaDobleTurno(LocalDate.of(2026, 12, 25))).isFalse();
        assertThat(ProgramacionService.esFechaDobleTurno(LocalDate.of(2026, 11, 24))).isFalse();
        assertThat(ProgramacionService.esFechaDobleTurno(null)).isFalse();
    }

    @Test
    void losDosTurnosCompletosEnOrdenSinElMedio() {
        assertThat(servicio.turnosDelDoble()).containsExactly(t1, t2);
    }

    @Test
    void esDobleSiEstaEnElPrimerTurnoConElHorarioDeLosDos() {
        List<Turno> dos = servicio.turnosDelDoble();
        assertThat(servicio.esDobleTurno(fila(JUEVES_24, t1, ana, 8, 30, 23, 30), dos, false)).isTrue();
        assertThat(servicio.esDobleTurno(fila(JUEVES_24, t1, ana, 8, 30, 16, 0), dos, false)).isFalse();
        assertThat(servicio.esDobleTurno(fila(JUEVES_24, t2, ana, 8, 30, 23, 30), dos, false)).isFalse();
        assertThat(servicio.esDobleTurno(fila(JUEVES_24.minusDays(1), t1, ana, 8, 30, 23, 30), dos, false))
                .as("otro día con las mismas horas no es doble").isFalse();
    }

    @Test
    void marcarDobleAlargaLasHorasYDejaElMotivo() {
        Programacion p = fila(JUEVES_24, t1, ana, 8, 30, 16, 0);
        p.setId(10L);
        when(repo.findByFechaBetweenOrderByFechaAscTurnoOrdenAscPosicionAsc(JUEVES_24, JUEVES_24)).thenReturn(List.of(p));
        when(repo.findById(10L)).thenReturn(Optional.of(p));
        doReturn(1).when(servicio).guardarDia(eq(JUEVES_24), anyList());

        servicio.guardarDia(JUEVES_24, List.of(new Asignacion(JUEVES_24, ana.getId(), t1.getId())), Set.of(ana.getId()));

        assertThat(p.getHoraEntrada()).isEqualTo(LocalTime.of(8, 30));
        assertThat(p.getHoraSalida()).isEqualTo(LocalTime.of(23, 30));
        verify(auditoria).registrarCambio(eq("EDITAR_HORAS_DIA"), contains("Motivo: Doble turno"));
    }

    @Test
    void quitarElDobleDevuelveElHorarioDelTurno() {
        Programacion p = fila(JUEVES_24, t1, ana, 8, 30, 23, 30);
        p.setId(10L);
        when(repo.findByFechaBetweenOrderByFechaAscTurnoOrdenAscPosicionAsc(JUEVES_24, JUEVES_24)).thenReturn(List.of(p));
        when(repo.findById(10L)).thenReturn(Optional.of(p));
        doReturn(0).when(servicio).guardarDia(eq(JUEVES_24), anyList());

        servicio.guardarDia(JUEVES_24, List.of(new Asignacion(JUEVES_24, ana.getId(), t1.getId())), Set.of());

        assertThat(p.getHoraSalida()).isEqualTo(LocalTime.of(16, 0));
    }

    @Test
    void rechazaElDobleFueraDeEsasFechasOFueraDelPrimerTurno() {
        LocalDate otro = LocalDate.of(2026, 12, 23);
        assertThatThrownBy(() -> servicio.guardarDia(otro, List.of(new Asignacion(otro, ana.getId(), t1.getId())),
                Set.of(ana.getId()))).hasMessageContaining("24 y el 31 de diciembre");
        assertThatThrownBy(() -> servicio.guardarDia(JUEVES_24,
                List.of(new Asignacion(JUEVES_24, ana.getId(), t2.getId())), Set.of(ana.getId())))
                .hasMessageContaining("Turno 1");
        verify(servicio, never()).guardarSemana(any(), anyList(), anyMap());
    }

    @Test
    void quienDoblaCubreElCupoDelSegundoTurno() {
        List<Asignacion> celdas = List.of(new Asignacion(JUEVES_24, ana.getId(), t1.getId()),
                new Asignacion(JUEVES_24, bruno.getId(), t1.getId()),
                new Asignacion(JUEVES_24, carla.getId(), t2.getId()));

        List<String> sinDoble = avisosDel24(servicio.avisos(LUNES, celdas, Set.of()));
        List<String> conDoble = avisosDel24(servicio.avisos(LUNES, celdas, Set.of(JUEVES_24 + "|" + ana.getId())));

        assertThat(sinDoble).anyMatch(a -> a.contains("Falta gente en Turno 2"));
        assertThat(conDoble).noneMatch(a -> a.contains("Turno 2"));
    }

    // ---------- Nómina: lo que pase de 7 h es extra (DEC-040) ----------

    @Test
    void nominaDobleEntreSemana() {
        FilaHoras f = horas(fila(JUEVES_24, t1, ana, 8, 30, 23, 30));
        assertThat(f.minOrdinariaDiurna()).isEqualTo(420);   // 8:30 a 15:30
        assertThat(f.minHED()).isEqualTo(210);               // 15:30 a 19:00
        assertThat(f.minHEN()).isEqualTo(270);               // 19:00 a 23:30
        assertThat(f.minRN()).isZero();
    }

    @Test
    void nominaDobleEnSabado() {
        LocalDate sabado = LocalDate.of(2033, 12, 24);
        FilaHoras f = horas(fila(sabado, t1, ana, 8, 30, 0, 30));
        assertThat(f.minOrdinariaDiurna()).isEqualTo(420);
        assertThat(f.minHED()).isEqualTo(210);
        assertThat(f.minHEN()).as("19:00 a 00:30, todo del sábado como en el papel").isEqualTo(330);
    }

    @Test
    void nominaDobleEnDomingoQuedaDominical() {
        LocalDate domingo = LocalDate.of(2028, 12, 24);
        FilaHoras f = horas(fila(domingo, t1, ana, 8, 30, 22, 30));
        assertThat(f.minHDF()).isEqualTo(720);   // 8:30 a 20:30
        assertThat(f.minHFN()).isEqualTo(120);   // 20:30 a 22:30
        assertThat(f.minHED() + f.minHEN()).isZero();
    }

    private List<String> avisosDel24(List<ProgramacionService.Aviso> avisos) {
        return avisos.stream().filter(a -> a.fecha().equals(JUEVES_24)).map(ProgramacionService.Aviso::mensaje).toList();
    }

    private FilaHoras horas(Programacion p) {
        ProgramacionRepository progRepo = mock(ProgramacionRepository.class);
        when(progRepo.findByFechaBetweenOrderByFechaAscTurnoOrdenAscPosicionAsc(any(), any())).thenReturn(List.of(p));
        FestivoService festivos = mock(FestivoService.class);
        when(festivos.fechasEntre(any(), any())).thenReturn(Set.of());
        ParametroNominaService parametros = mock(ParametroNominaService.class);
        when(parametros.valorVigente(eq(ClaveParametro.INICIO_JORNADA_NOCTURNA), any())).thenReturn(19);
        when(parametros.valorVigente(eq(ClaveParametro.FIN_JORNADA_NOCTURNA), any())).thenReturn(6);
        HorasQuincenaService h = new HorasQuincenaService(progRepo, mock(DescansoRepository.class), festivos,
                mock(EmpleadoService.class), parametros, mock(NovedadRepository.class));
        h.setReglaPapel(true);
        LocalDate desde = p.getFecha().getDayOfMonth() <= 15 ? p.getFecha().withDayOfMonth(1) : p.getFecha().withDayOfMonth(16);
        return h.calcular(desde, p.getFecha().withDayOfMonth(p.getFecha().lengthOfMonth())).get(0);
    }

    private static Programacion fila(LocalDate fecha, Turno t, Empleado e, int hIn, int mIn, int hOut, int mOut) {
        Programacion p = new Programacion();
        p.setFecha(fecha);
        p.setTurno(t);
        p.setEmpleado(e);
        p.setPosicion(1);
        p.setHoraEntrada(LocalTime.of(hIn, mIn));
        p.setHoraSalida(LocalTime.of(hOut, mOut));
        return p;
    }

    private static Turno turno(Long id, String etiqueta, int orden) {
        Turno t = new Turno();
        t.setId(id);
        t.setNombre(etiqueta.equals("½") ? "Medio turno" : "Turno " + id);
        t.setEtiqueta(etiqueta);
        t.setCupos(2);
        t.setOrden(orden);
        t.setActivo(true);
        return t;
    }

    private static Empleado empleado(Long id, String nombre) {
        Empleado e = new Empleado();
        e.setId(id);
        e.setNombre(nombre);
        e.setFechaIngreso(LocalDate.of(2020, 1, 1));
        return e;
    }
}
