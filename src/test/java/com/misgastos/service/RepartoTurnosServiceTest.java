package com.misgastos.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.misgastos.model.Descanso;
import com.misgastos.model.Empleado;
import com.misgastos.model.Programacion;
import com.misgastos.model.Turno;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Mejora 8: indicador de reparto parejo. Datos sintéticos en memoria, sin base de datos. */
class RepartoTurnosServiceTest {

    private static final LocalDate LUNES = LocalDate.of(2026, 11, 30);
    private static final LocalDate DOMINGO = LUNES.plusDays(6);
    private static final LocalDate DESDE = LUNES;
    private static final LocalDate HASTA = LUNES.plusDays(13);

    private final Turno t1 = turno(1L);
    private final Turno t2 = turno(2L);
    private final Empleado ana = empleado(1L, "Ana Sintética");
    private final Empleado ivan = empleado(3L, "Iván Sintético");

    @Test
    void cuentaTurnosDomingosFestivosYHoras() {
        LocalDate festivo = LUNES.plusDays(7); // lunes 7/12, festivo sintético
        List<Programacion> filas = List.of(
                fila(ana, LUNES, t1), fila(ana, LUNES.plusDays(1), t1), fila(ana, DOMINGO, t2),
                fila(ana, festivo, t2));
        List<RepartoTurnosService.FilaReparto> r = RepartoTurnosService.calcular(List.of(ana), filas, List.of(),
                Set.of(festivo), Map.of(), DESDE, HASTA);
        RepartoTurnosService.FilaReparto f = r.get(0);
        assertThat(f.turnos(1L)).isEqualTo(2);
        assertThat(f.turnos(2L)).isEqualTo(2);
        assertThat(f.domingosTrabajados()).isEqualTo(1);
        assertThat(f.festivosTrabajados()).isEqualTo(1);
        assertThat(f.minutos()).isEqualTo(4 * 480);
    }

    @Test
    void losDiasConNovedadNoCuentanComoTrabajados() {
        List<Programacion> filas = List.of(fila(ivan, DOMINGO, t1), fila(ivan, LUNES, t1));
        RepartoTurnosService.FilaReparto f = RepartoTurnosService.calcular(List.of(ivan), filas, List.of(), Set.of(),
                Map.of(ivan.getId(), Set.of(DOMINGO)), DESDE, HASTA).get(0);
        assertThat(f.domingosTrabajados()).isZero();
        assertThat(f.turnos(1L)).isEqualTo(1);
    }

    @Test
    void domingosLibresDelPeriodoYUltimoDomingoLibreDelHistorial() {
        LocalDate domingoViejo = LocalDate.of(2026, 9, 6);
        List<Descanso> descansos = List.of(descanso(ana, domingoViejo), descanso(ana, DOMINGO),
                descanso(ana, LUNES.plusDays(2)) /* miércoles: no es domingo */);
        RepartoTurnosService.FilaReparto f = RepartoTurnosService.calcular(List.of(ana), List.of(), descansos,
                Set.of(), Map.of(), DESDE, HASTA).get(0);
        assertThat(f.domingosLibres()).isEqualTo(1); // el de septiembre queda fuera del periodo
        assertThat(f.ultimoDomingoLibre()).isEqualTo(DOMINGO);
    }

    @Test
    void primeroQuienLlevaMasTiempoSinDomingoLibre() {
        Empleado bea = empleado(2L, "Bea Sintética");
        List<Descanso> descansos = List.of(descanso(ana, DOMINGO), descanso(ivan, LocalDate.of(2026, 10, 4)));
        List<RepartoTurnosService.FilaReparto> r = RepartoTurnosService.calcular(List.of(ana, bea, ivan), List.of(),
                descansos, Set.of(), Map.of(), DESDE, HASTA);
        // Bea nunca ha descansado un domingo, luego Iván (octubre), luego Ana
        assertThat(r).extracting(f -> f.empleado().getNombre())
                .containsExactly("Bea Sintética", "Iván Sintético", "Ana Sintética");
    }

    @Test
    void ignoraFilasFueraDelPeriodoYPersonasNoListadas() {
        Empleado otro = empleado(9L, "Otra Sintética");
        List<Programacion> filas = List.of(fila(ana, HASTA.plusDays(1), t1), fila(otro, LUNES, t1));
        List<RepartoTurnosService.FilaReparto> r = RepartoTurnosService.calcular(List.of(ana), filas, List.of(),
                Set.of(), Map.of(), DESDE, HASTA);
        assertThat(r).hasSize(1);
        assertThat(r.get(0).turnos(1L)).isZero();
    }

    private static Programacion fila(Empleado e, LocalDate fecha, Turno t) {
        Programacion p = new Programacion();
        p.setEmpleado(e);
        p.setFecha(fecha);
        p.setTurno(t);
        p.setPosicion(1);
        p.setHoraEntrada(LocalTime.of(7, 0));
        p.setHoraSalida(LocalTime.of(15, 0));
        return p;
    }

    private static Descanso descanso(Empleado e, LocalDate fecha) {
        Descanso d = new Descanso();
        d.setEmpleado(e);
        d.setFecha(fecha);
        return d;
    }

    private static Turno turno(Long id) {
        Turno t = new Turno();
        t.setId(id);
        t.setNombre("Turno " + id);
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
