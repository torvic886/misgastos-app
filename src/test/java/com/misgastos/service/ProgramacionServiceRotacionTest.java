package com.misgastos.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.misgastos.model.Descanso;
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
import org.junit.jupiter.api.Test;
import java.util.LinkedHashMap;

/**
 * "Copiar semana anterior": encargadas y rotativos pasan al turno contrario y
 * conservan sus descansos; altas y retiros. Datos sintéticos en memoria, sin base
 * de datos.
 */
class ProgramacionServiceRotacionTest {

    private final Turno t1 = turno(1L, "1", 2);
    private final Turno t2 = turno(2L, "2", 2);
    private final Turno medio = turno(3L, "M", 1);
    private final Empleado ana = empleado(1L, "Ana Sintética", true);
    private final Empleado bea = empleado(2L, "Bea Sintética", true);

    private ProgramacionRepository programacionRepository;
    private DescansoRepository descansoRepository;
    private EncargadaSemanaRepository encargadaSemanaRepository;

    // ---------- Mejora 1: alternancia ----------

    @Test
    void dosRotativosAlternan() {
        Empleado c = empleado(3L, "C", false), d = empleado(4L, "D", false);
        LocalDate lunes = LocalDate.of(2026, 11, 30);
        var p = copiar(lunes, List.of(ana, bea, c, d), Map.of(c, t1, d, t2));
        assertTurnoToda(p, lunes, c, t2);
        assertTurnoToda(p, lunes, d, t1);
        assertTurnoToda(p, lunes, ana, t2);
        assertTurnoToda(p, lunes, bea, t1);
    }

    @Test
    void cuatroRotativosConIdsSeguidosEnElMismoTurnoAlternanTodos() {
        Empleado c = empleado(3L, "C", false), d = empleado(4L, "D", false);
        Empleado e = empleado(5L, "E", false), f = empleado(6L, "F", false);
        LocalDate lunes = LocalDate.of(2026, 11, 30);
        var p = copiar(lunes, List.of(ana, bea, c, d, e, f), Map.of(c, t1, d, t1, e, t2, f, t2));
        assertTurnoToda(p, lunes, c, t2);
        assertTurnoToda(p, lunes, d, t2);
        assertTurnoToda(p, lunes, e, t1);
        assertTurnoToda(p, lunes, f, t1);
    }

    @Test
    void cuatroRotativosIntercaladosAlternan() {
        Empleado c = empleado(3L, "C", false), d = empleado(4L, "D", false);
        Empleado e = empleado(5L, "E", false), f = empleado(6L, "F", false);
        LocalDate lunes = LocalDate.of(2026, 11, 30);
        var p = copiar(lunes, List.of(ana, bea, c, d, e, f), Map.of(c, t1, d, t2, e, t1, f, t2));
        assertTurnoToda(p, lunes, c, t2);
        assertTurnoToda(p, lunes, d, t1);
        assertTurnoToda(p, lunes, e, t2);
        assertTurnoToda(p, lunes, f, t1);
    }

    @Test
    void tresRotativosAlternanSinDesbalancearLaCopia() {
        Empleado c = empleado(3L, "C", false), d = empleado(4L, "D", false), e = empleado(5L, "E", false);
        LocalDate lunes = LocalDate.of(2026, 11, 30);
        var p = copiar(lunes, List.of(ana, bea, c, d, e), Map.of(c, t1, d, t2, e, t1));
        assertTurnoToda(p, lunes, c, t2);
        assertTurnoToda(p, lunes, d, t1);
        assertTurnoToda(p, lunes, e, t2);
        // La semana anterior T1 tenía 3 (Ana, C, E); ahora es T2 el que tiene 3
        LocalDate lunesNuevo = lunes.plusDays(7);
        assertThat(cuantos(p, lunesNuevo, t2)).isEqualTo(3);
        assertThat(cuantos(p, lunesNuevo, t1)).isEqualTo(2);
    }

    @Test
    void cadaRotativoConservaSusDiasDeDescanso() {
        Empleado c = empleado(3L, "C", false), d = empleado(4L, "D", false);
        LocalDate lunes = LocalDate.of(2026, 11, 30);
        LocalDate miercoles = lunes.plusDays(2), domingo = lunes.plusDays(6);
        preparar(lunes, List.of(ana, bea, c, d), Map.of(c, t1, d, t2),
                List.of(descanso(miercoles, c), descanso(domingo, d)));
        var p = servicio(List.of(ana, bea, c, d)).copiarDeAnterior(lunes.plusDays(7));
        assertThat(turnoDe(p, c, miercoles.plusDays(7))).isNull();
        assertThat(turnoDe(p, d, domingo.plusDays(7))).isNull();
        assertThat(turnoDe(p, c, lunes.plusDays(7))).isEqualTo(t2.getId());
        assertThat(turnoDe(p, d, lunes.plusDays(7))).isEqualTo(t1.getId());
    }

    @Test
    void elMedioTurnoNoCambia() {
        Empleado c = empleado(3L, "C", false), d = empleado(4L, "D", false);
        LocalDate lunes = LocalDate.of(2026, 11, 30);
        var p = copiar(lunes, List.of(ana, bea, c, d), Map.of(c, medio, d, t2));
        assertTurnoToda(p, lunes, c, medio);
        assertTurnoToda(p, lunes, d, t1);
    }

    @Test
    void laRotacionContinuaAlCambiarDeMes() {
        // Semana del 26/10 al 1/11/2026: la copia cae en noviembre
        Empleado c = empleado(3L, "C", false), d = empleado(4L, "D", false);
        LocalDate lunes = LocalDate.of(2026, 10, 26);
        var p = copiar(lunes, List.of(ana, bea, c, d), Map.of(c, t1, d, t2));
        assertTurnoToda(p, lunes, c, t2);
        assertTurnoToda(p, lunes, d, t1);
    }

    @Test
    void laRotacionContinuaAlCambiarDeAnio() {
        // Semana del 28/12/2026 al 3/1/2027: la copia es del 4 al 10/1/2027
        Empleado c = empleado(3L, "C", false), d = empleado(4L, "D", false);
        LocalDate lunes = LocalDate.of(2026, 12, 28);
        var p = copiar(lunes, List.of(ana, bea, c, d), Map.of(c, t1, d, t2));
        assertThat(p.lunes()).isEqualTo(LocalDate.of(2027, 1, 4));
        assertTurnoToda(p, lunes, c, t2);
        assertTurnoToda(p, lunes, d, t1);
    }

    // ---------- Mejora 2: altas y retiros ----------

    @Test
    void quienSeRetiraNoQuedaProgramado() {
        Empleado c = empleado(3L, "C", false), d = empleado(4L, "D", false), e = empleado(5L, "E", false);
        LocalDate lunes = LocalDate.of(2026, 11, 30);
        e.setFechaRetiro(lunes.plusDays(6)); // último día: domingo de la semana anterior
        var p = copiar(lunes, List.of(ana, bea, c, d, e), Map.of(c, t1, d, t2, e, t1));
        assertThat(p.asignaciones()).noneMatch(a -> a.empleadoId().equals(e.getId()));
        assertTurnoToda(p, lunes, c, t2);
        assertTurnoToda(p, lunes, d, t1);
    }

    @Test
    void quienSeRetiraAMitadDeSemanaSoloQuedaLosDiasVigentes() {
        Empleado c = empleado(3L, "C", false), d = empleado(4L, "D", false);
        LocalDate lunes = LocalDate.of(2026, 11, 30);
        LocalDate miercolesNuevo = lunes.plusDays(9);
        d.setFechaRetiro(miercolesNuevo);
        var p = copiar(lunes, List.of(ana, bea, c, d), Map.of(c, t1, d, t2));
        long diasDeD = p.asignaciones().stream().filter(a -> a.empleadoId().equals(d.getId())).count();
        assertThat(diasDeD).isEqualTo(3); // lunes, martes y miércoles
    }

    @Test
    void unRotativoNuevoEntraSinDejarANadieSinCelda() {
        Empleado c = empleado(3L, "C", false), d = empleado(4L, "D", false);
        Empleado nuevo = empleado(7L, "G nuevo", false);
        LocalDate lunes = LocalDate.of(2026, 11, 30);
        nuevo.setFechaIngreso(lunes.plusDays(7));
        var p = copiar(lunes, List.of(ana, bea, c, d, nuevo), Map.of(c, t1, d, t2));
        LocalDate lunesNuevo = lunes.plusDays(7);
        for (int i = 0; i < 7; i++) {
            LocalDate f = lunesNuevo.plusDays(i);
            for (Empleado e : List.of(ana, bea, c, d, nuevo)) {
                assertThat(tieneCelda(p, e, f)).as(e.getNombre() + " el " + f).isTrue();
            }
        }
        assertTurnoToda(p, lunes, c, t2);
        assertTurnoToda(p, lunes, d, t1);
        // Ambos turnos tienen 2; empatan y el nuevo entra al Turno 1
        assertThat(turnoDe(p, nuevo, lunesNuevo)).isEqualTo(t1.getId());
    }

    @Test
    void unRotativoNuevoEntraAlTurnoConMenosGente() {
        Empleado c = empleado(3L, "C", false), d = empleado(4L, "D", false), e = empleado(5L, "E", false);
        Empleado nuevo = empleado(7L, "G nuevo", false);
        LocalDate lunes = LocalDate.of(2026, 11, 30);
        nuevo.setFechaIngreso(lunes.plusDays(9)); // entra el miércoles
        var p = copiar(lunes, List.of(ana, bea, c, d, e, nuevo), Map.of(c, t1, d, t2, e, t1));
        LocalDate miercoles = lunes.plusDays(9);
        // Copia: T2 = Ana, C, E (3) y T1 = Bea, D (2) → el nuevo va al T1
        assertThat(turnoDe(p, nuevo, miercoles)).isEqualTo(t1.getId());
        assertThat(tieneCelda(p, nuevo, lunes.plusDays(8))).isFalse();
    }

    @Test
    void unRotativoAntiguoSinFilaNoSeAgregaSolo() {
        // Lleva meses vinculado pero la semana anterior no tuvo celdas (por ejemplo, vacaciones)
        Empleado c = empleado(3L, "C", false), d = empleado(4L, "D", false), e = empleado(5L, "E", false);
        LocalDate lunes = LocalDate.of(2026, 11, 30);
        var p = copiar(lunes, List.of(ana, bea, c, d, e), Map.of(c, t1, d, t2));
        assertThat(p.asignaciones()).noneMatch(a -> a.empleadoId().equals(e.getId()));
    }

    // ---------- Domingo libre según el historial ----------

    private static final LocalDate LUNES = LocalDate.of(2026, 11, 30);
    private static final LocalDate DOMINGO = LUNES.plusDays(6);

    @Test
    void elDomingoPasaAQuienNuncaLoHaDescansado() {
        // C y D en el Turno 1 (pasan juntos al 2). D descansó el domingo; C, el miércoles
        Empleado c = empleado(3L, "C", false), d = empleado(4L, "D", false);
        preparar(LUNES, List.of(ana, bea, c, d), Map.of(c, t1, d, t1),
                List.of(descanso(LUNES.plusDays(2), c), descanso(DOMINGO, d)));
        var p = servicio(List.of(ana, bea, c, d)).copiarDeAnterior(LUNES.plusDays(7));
        LocalDate domingoNuevo = DOMINGO.plusDays(7), miercolesNuevo = LUNES.plusDays(9);
        assertThat(turnoDe(p, c, domingoNuevo)).isNull();
        assertThat(turnoDe(p, c, miercolesNuevo)).isEqualTo(t2.getId());
        assertThat(turnoDe(p, d, domingoNuevo)).isEqualTo(t2.getId());
        assertThat(turnoDe(p, d, miercolesNuevo)).isNull();
        // Los cupos de cada turno no cambian
        assertThat(cuantos(p, domingoNuevo, t2)).isEqualTo(cuantos(p, miercolesNuevo, t2));
    }

    @Test
    void elDomingoPasaAQuienLlevaMasTiempoSinDescansarlo() {
        Empleado c = empleado(3L, "C", false), d = empleado(4L, "D", false), e = empleado(5L, "E", false);
        preparar(LUNES, List.of(ana, bea, c, d, e), Map.of(c, t1, d, t1, e, t1),
                List.of(descanso(DOMINGO, c), descanso(LUNES.plusDays(1), d), descanso(LUNES.plusDays(3), e)),
                List.of(descanso(DOMINGO.minusWeeks(3), d), descanso(DOMINGO.minusWeeks(6), e)));
        var p = servicio(List.of(ana, bea, c, d, e)).copiarDeAnterior(LUNES.plusDays(7));
        LocalDate domingoNuevo = DOMINGO.plusDays(7);
        assertThat(turnoDe(p, e, domingoNuevo)).isNull();
        assertThat(turnoDe(p, c, LUNES.plusDays(10))).isNull(); // C toma el jueves de E
        assertThat(turnoDe(p, d, domingoNuevo)).isEqualTo(t2.getId());
        assertThat(turnoDe(p, d, LUNES.plusDays(8))).isNull(); // D conserva su martes
    }

    @Test
    void unaEncargadaTambienEntraEnLaRotacionDelDomingo() {
        // Ana (encargada del Turno 1) descansa el lunes y nunca ha descansado domingo
        Empleado c = empleado(3L, "C", false), d = empleado(4L, "D", false);
        preparar(LUNES, List.of(ana, bea, c, d), Map.of(c, t1, d, t2),
                List.of(descanso(LUNES, ana), descanso(DOMINGO, c)));
        var p = servicio(List.of(ana, bea, c, d)).copiarDeAnterior(LUNES.plusDays(7));
        assertThat(turnoDe(p, ana, DOMINGO.plusDays(7))).isNull();
        assertThat(turnoDe(p, c, LUNES.plusDays(7))).isNull();
        assertThat(turnoDe(p, ana, LUNES.plusDays(7))).isEqualTo(t2.getId());
        assertThat(turnoDe(p, c, DOMINGO.plusDays(7))).isEqualTo(t2.getId());
    }

    @Test
    void sinNadieDelMismoTurnoParaCambiarElDomingoSeQueda() {
        // C (pasa al Turno 2) descansa el domingo; en el Turno 2 solo queda Ana, sin descanso entre semana
        Empleado c = empleado(3L, "C", false), d = empleado(4L, "D", false);
        preparar(LUNES, List.of(ana, bea, c, d), Map.of(c, t1, d, t2),
                List.of(descanso(DOMINGO, c), descanso(LUNES.plusDays(2), d)));
        var p = servicio(List.of(ana, bea, c, d)).copiarDeAnterior(LUNES.plusDays(7));
        assertThat(turnoDe(p, c, DOMINGO.plusDays(7))).isNull();
        assertThat(turnoDe(p, d, LUNES.plusDays(9))).isNull();
    }

    // ---------- Ayudas ----------

    private ProgramacionService.PropuestaSemana copiar(LocalDate lunes, List<Empleado> todos,
            Map<Empleado, Turno> rotativos) {
        preparar(lunes, todos, rotativos, List.of());
        return servicio(todos).copiarDeAnterior(lunes.plusDays(7));
    }

    private void preparar(LocalDate lunes, List<Empleado> todos, Map<Empleado, Turno> rotativos,
            List<Descanso> descansos) {
        preparar(lunes, todos, rotativos, descansos, List.of());
    }

    /** historial: domingos descansados en semanas más antiguas, guardados en la base. */
    private void preparar(LocalDate lunes, List<Empleado> todos, Map<Empleado, Turno> rotativos,
            List<Descanso> descansos, List<Descanso> historial) {
        programacionRepository = mock(ProgramacionRepository.class);
        descansoRepository = mock(DescansoRepository.class);
        encargadaSemanaRepository = mock(EncargadaSemanaRepository.class);
        List<Programacion> filas = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            LocalDate f = lunes.plusDays(i);
            Map<Empleado, Turno> todosLosDelDia = new LinkedHashMap<>();
            todosLosDelDia.put(ana, t1);
            todosLosDelDia.put(bea, t2);
            todosLosDelDia.putAll(rotativos);
            todosLosDelDia.forEach((e, t) -> {
                boolean descansa = descansos.stream()
                        .anyMatch(ds -> ds.getFecha().equals(f) && ds.getEmpleado().equals(e));
                if (!descansa && (t != medio || f.getDayOfWeek().getValue() >= 5)) {
                    filas.add(programacion(f, t, e));
                }
            });
        }
        when(programacionRepository.findByFechaBetweenOrderByFechaAscTurnoOrdenAscPosicionAsc(lunes,
                lunes.plusDays(6))).thenReturn(filas);
        when(descansoRepository.findByFechaBetweenOrderByFechaAsc(lunes, lunes.plusDays(6))).thenReturn(descansos);
        List<Descanso> guardados = new ArrayList<>(historial);
        guardados.addAll(descansos);
        when(descansoRepository.findAll()).thenReturn(guardados);
        when(encargadaSemanaRepository.deSemana(lunes)).thenReturn(List.of(encargada(lunes, t1, ana),
                encargada(lunes, t2, bea)));
    }

    private ProgramacionService servicio(List<Empleado> todos) {
        EmpleadoService empleadoService = mock(EmpleadoService.class);
        when(empleadoService.listarTodos()).thenReturn(todos);
        TurnoService turnoService = mock(TurnoService.class);
        when(turnoService.listarTodos()).thenReturn(List.of(t1, t2, medio));
        when(turnoService.listarActivos()).thenReturn(List.of(t1, t2, medio));
        return new ProgramacionService(programacionRepository, descansoRepository, encargadaSemanaRepository,
                mock(FestivoService.class), empleadoService, turnoService, mock(AuditoriaService.class),
                mock(HorarioEspecialService.class), mock(NovedadService.class), mock(PreferenciaService.class));
    }

    /** El turno esperado en todos los días en que la persona trabaja la semana copiada. */
    private static void assertTurnoToda(ProgramacionService.PropuestaSemana p, LocalDate lunesAnterior, Empleado e,
            Turno esperado) {
        List<Long> turnos = p.asignaciones().stream()
                .filter(a -> a.empleadoId().equals(e.getId()) && a.turnoId() != null)
                .map(ProgramacionService.Asignacion::turnoId).distinct().toList();
        assertThat(turnos).as(e.getNombre()).containsExactly(esperado.getId());
        assertThat(p.asignaciones()).allMatch(a -> !a.fecha().isBefore(lunesAnterior.plusDays(7)));
    }

    private static long cuantos(ProgramacionService.PropuestaSemana p, LocalDate fecha, Turno t) {
        return p.asignaciones().stream().filter(a -> a.fecha().equals(fecha) && t.getId().equals(a.turnoId()))
                .count();
    }

    private static boolean tieneCelda(ProgramacionService.PropuestaSemana p, Empleado e, LocalDate fecha) {
        return p.asignaciones().stream().anyMatch(a -> a.fecha().equals(fecha) && a.empleadoId().equals(e.getId()));
    }

    private static Long turnoDe(ProgramacionService.PropuestaSemana p, Empleado e, LocalDate fecha) {
        // null = descanso; -1 = sin celda
        for (ProgramacionService.Asignacion a : p.asignaciones()) {
            if (a.fecha().equals(fecha) && a.empleadoId().equals(e.getId())) {
                return a.turnoId();
            }
        }
        return -1L;
    }

    private static Turno turno(Long id, String etiqueta, int cupos) {
        Turno t = new Turno();
        t.setId(id);
        t.setNombre("Turno " + etiqueta);
        t.setEtiqueta(etiqueta);
        t.setCupos(cupos);
        t.setOrden(id.intValue());
        t.setHoraInicio(LocalTime.of(6 + id.intValue() * 4, 0));
        t.setHoraFin(LocalTime.of(10 + id.intValue() * 4, 0));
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

    private static Programacion programacion(LocalDate fecha, Turno t, Empleado e) {
        Programacion p = new Programacion();
        p.setFecha(fecha);
        p.setTurno(t);
        p.setEmpleado(e);
        p.setPosicion(1);
        p.setHoraEntrada(t.getHoraInicio());
        p.setHoraSalida(t.getHoraFin());
        return p;
    }

    private static Descanso descanso(LocalDate fecha, Empleado e) {
        Descanso d = new Descanso();
        d.setFecha(fecha);
        d.setEmpleado(e);
        return d;
    }

    private static EncargadaSemana encargada(LocalDate lunes, Turno t, Empleado e) {
        EncargadaSemana x = new EncargadaSemana();
        x.setSemanaInicio(lunes.toString());
        x.setTurno(t);
        x.setEmpleado(e);
        return x;
    }
}
