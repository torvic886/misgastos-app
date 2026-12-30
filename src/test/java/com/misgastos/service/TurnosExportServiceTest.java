package com.misgastos.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import com.misgastos.model.Empleado;
import com.misgastos.model.Programacion;
import com.misgastos.model.Turno;
import com.misgastos.service.ProgramacionService.DiaProgramado;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class TurnosExportServiceTest {

    private static final YearMonth NOV = YearMonth.of(2026, 11);

    @Mock
    private ProgramacionService programacionService;

    @InjectMocks
    private TurnosExportService servicio;

    private static Empleado emp(long id, String nombre) {
        Empleado e = new Empleado();
        e.setId(id);
        e.setNombre(nombre);
        return e;
    }

    private static Turno turno(long id, String etiqueta) {
        Turno t = new Turno();
        t.setId(id);
        t.setEtiqueta(etiqueta);
        return t;
    }

    private static Programacion prog(LocalDate fecha, Turno t, Empleado e) {
        Programacion p = new Programacion();
        p.setFecha(fecha);
        p.setTurno(t);
        p.setEmpleado(e);
        return p;
    }

    private static DiaProgramado dia(LocalDate f, List<Programacion> trabajan, List<Empleado> descansan) {
        return new DiaProgramado(f, f.getDayOfWeek() == DayOfWeek.SUNDAY, null, trabajan, descansan);
    }

    @Test
    void quienDoblaSaleConDt() {
        YearMonth dic = YearMonth.of(2026, 12);
        Empleado kathe = emp(1, "Katherine López");
        Empleado cris = emp(5, "Cristina Arévalo");
        Turno t1 = turno(1, "1");
        LocalDate d24 = LocalDate.of(2026, 12, 24);
        when(programacionService.leerRango(dic.atDay(1), dic.atEndOfMonth()))
                .thenReturn(List.of(dia(d24, List.of(prog(d24, t1, kathe), prog(d24, t1, cris)), List.of())));
        when(programacionService.clavesDobleTurno(dic.atDay(1), dic.atEndOfMonth()))
                .thenReturn(Set.of("2026-12-24|1"));

        TurnosExportService.Tabla tabla = servicio.tabla(dic);

        assertThat(tabla.codigo(d24, kathe)).isEqualTo("DT");
        assertThat(tabla.codigo(d24, cris)).isEqualTo("T1");
    }

    @Test
    void traduceTurnosYDescansosACodigos() {
        Empleado kathe = emp(1, "Katherine López");
        Empleado cris = emp(5, "Cristina Arévalo");
        Empleado ivan = emp(7, "Iván Rendón");
        Empleado mary = emp(8, "Marisella Grajales");
        Turno t1 = turno(1, "1");
        Turno t2 = turno(2, "2");
        Turno mt = turno(3, "\u00BD");
        LocalDate d1 = LocalDate.of(2026, 11, 1);
        when(programacionService.leerRango(NOV.atDay(1), NOV.atEndOfMonth())).thenReturn(List
                .of(dia(d1, List.of(prog(d1, t2, kathe), prog(d1, t1, cris), prog(d1, mt, ivan)), List.of(mary))));

        TurnosExportService.Tabla tabla = servicio.tabla(NOV);

        assertThat(tabla.codigo(d1, kathe)).isEqualTo("T2");
        assertThat(tabla.codigo(d1, cris)).isEqualTo("T1");
        assertThat(tabla.codigo(d1, ivan)).isEqualTo("MT");
        assertThat(tabla.codigo(d1, mary)).isEqualTo("D");
        assertThat(tabla.vacia()).isFalse();
    }

    @Test
    void columnasOrdenadasPorIdDelEmpleado() {
        Empleado mary = emp(8, "Marisella Grajales");
        Empleado kathe = emp(1, "Katherine López");
        LocalDate d1 = LocalDate.of(2026, 11, 1);
        when(programacionService.leerRango(NOV.atDay(1), NOV.atEndOfMonth()))
                .thenReturn(List.of(dia(d1, List.of(prog(d1, turno(1, "1"), mary), prog(d1, turno(2, "2"), kathe)),
                        List.of())));

        TurnosExportService.Tabla tabla = servicio.tabla(NOV);

        assertThat(tabla.empleados()).extracting(Empleado::getNombre).containsExactly("Katherine López",
                "Marisella Grajales");
    }

    @Test
    void mesSinTurnosGuardadosEstaVacio() {
        LocalDate d1 = LocalDate.of(2026, 11, 1);
        when(programacionService.leerRango(NOV.atDay(1), NOV.atEndOfMonth()))
                .thenReturn(List.of(dia(d1, List.of(), List.of())));

        TurnosExportService.Tabla tabla = servicio.tabla(NOV);

        assertThat(tabla.vacia()).isTrue();
        assertThat(tabla.empleados()).isEmpty();
    }

    @Test
    void diaSinDatoParaUnaPersonaQuedaNulo() {
        Empleado kathe = emp(1, "Katherine López");
        LocalDate d1 = LocalDate.of(2026, 11, 1);
        LocalDate d2 = LocalDate.of(2026, 11, 2);
        when(programacionService.leerRango(NOV.atDay(1), NOV.atEndOfMonth())).thenReturn(
                List.of(dia(d1, List.of(prog(d1, turno(1, "1"), kathe)), List.of()), dia(d2, List.of(), List.of())));

        TurnosExportService.Tabla tabla = servicio.tabla(NOV);

        assertThat(tabla.fechas()).containsExactly(d1, d2);
        assertThat(tabla.codigo(d1, kathe)).isEqualTo("T1");
        assertThat(tabla.codigo(d2, kathe)).isNull();
    }

    @Test
    void codigoDeEtiquetaReconoceLasConocidasYConservaLasDemas() {
        assertThat(TurnosExportService.codigoDeEtiqueta("1")).isEqualTo("T1");
        assertThat(TurnosExportService.codigoDeEtiqueta("2")).isEqualTo("T2");
        assertThat(TurnosExportService.codigoDeEtiqueta("\u00BD")).isEqualTo("MT");
        assertThat(TurnosExportService.codigoDeEtiqueta(" m ")).isEqualTo("MT");
        assertThat(TurnosExportService.codigoDeEtiqueta("5")).isEqualTo("T5");
    }

    @Test
    void mesNuloSeRechaza() {
        assertThatThrownBy(() -> servicio.tabla(null)).isInstanceOf(RuntimeException.class)
                .hasMessageContaining("Indique el mes");
    }
}