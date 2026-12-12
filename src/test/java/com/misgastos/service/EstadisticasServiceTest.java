package com.misgastos.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anySet;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.misgastos.model.Empleado;
import com.misgastos.model.Novedad;
import com.misgastos.model.Programacion;
import com.misgastos.model.Turno;
import com.misgastos.service.EstadisticasService.TableroTurnos;
import com.misgastos.service.EstadisticasService.Tono;
import com.misgastos.service.ProgramacionService.Aviso;
import com.misgastos.service.ProgramacionService.DiaProgramado;
import com.misgastos.service.RepartoTurnosService.FilaReparto;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** DEC-045: estadísticas de Nómina y Turnos. Datos sintéticos, sin base de datos. */
class EstadisticasServiceTest {

    private final Turno t1 = turno(1L, "1");
    private final Turno t2 = turno(2L, "2");
    private final Empleado ana = empleado(1L, "Ana Sintética");
    private final Empleado beto = empleado(2L, "Beto Sintético");

    @Test
    void variacionYColorFrenteAlPeriodoAnterior() {
        assertThat(EstadisticasService.variacion(106, 100, "2.ª quincena de noviembre"))
                .isEqualTo("▲ 6 % frente a la 2.ª quincena de noviembre");
        assertThat(EstadisticasService.variacion(95, 100, "x")).startsWith("▼ 5 %");
        assertThat(EstadisticasService.variacion(100, 100, "x")).startsWith("= igual");
        assertThat(EstadisticasService.variacion(100, 0, "x")).isEqualTo("Sin datos de la x");
        assertThat(EstadisticasService.tono(110, 100)).isEqualTo(Tono.SUBE);
        assertThat(EstadisticasService.tono(90, 100)).isEqualTo(Tono.BAJA);
        assertThat(EstadisticasService.tono(90, 0)).isEqualTo(Tono.NEUTRO);
    }

    @Test
    void etiquetasDeQuincena() {
        assertThat(EstadisticasService.etiquetaQuincena(YearMonth.of(2026, 11), 2)).isEqualTo("2.ª quincena de noviembre");
        assertThat(EstadisticasService.etiquetaCorta(YearMonth.of(2026, 12), 1)).isEqualTo("1.ª dic");
        assertThat(EstadisticasService.pesos(7_069_404)).isEqualTo("$ 7.069.404");
    }

    @Test
    void tableroDeTurnosConMapaCoberturaYRankings() {
        // Semana del lunes 30/11 al domingo 6/12; la quincena es del 1 al 15 de diciembre
        LocalDate lunes = LocalDate.of(2026, 11, 30);
        List<DiaProgramado> dias = new ArrayList<>();
        for (int i = 0; i < 21; i++) {
            LocalDate f = lunes.plusDays(i);
            List<Programacion> trabajan = new ArrayList<>();
            List<Empleado> descansan = new ArrayList<>();
            if (f.getDayOfMonth() == 3 && f.getMonthValue() == 12) {
                descansan.add(ana);                       // Ana descansa el 3
            } else {
                trabajan.add(fila(f, t1, ana));
            }
            trabajan.add(fila(f, t2, beto));
            dias.add(new DiaProgramado(f, f.getDayOfWeek().getValue() == 7, null, trabajan, descansan));
        }
        ProgramacionService programacion = mock(ProgramacionService.class);
        when(programacion.turnosDelDoble()).thenReturn(List.of(t1, t2));
        when(programacion.leerRango(any(), any())).thenAnswer(inv -> {
            LocalDate d = inv.getArgument(0), h = inv.getArgument(1);
            return dias.stream().filter(x -> !x.fecha().isBefore(d) && !x.fecha().isAfter(h)).toList();
        });
        when(programacion.clavesDobleTurno(any(), any())).thenReturn(Set.of());
        when(programacion.avisos(any(), anyList(), anySet())).thenReturn(List.of());
        when(programacion.avisos(eq(lunes), anyList(), anySet()))
                .thenReturn(List.of(new Aviso(LocalDate.of(2026, 12, 3), "Falta gente en Turno 1: hay 0 de 1")));

        RepartoTurnosService reparto = mock(RepartoTurnosService.class);
        when(reparto.calcular(any(), any())).thenReturn(List.of(
                new FilaReparto(ana, Map.of(1L, 14), 2, 0, 0, 14 * 450, null),
                new FilaReparto(beto, Map.of(2L, 15), 2, 0, 0, 15 * 450, null)));
        NovedadService novedades = mock(NovedadService.class);
        Novedad inc = new Novedad();
        inc.setEmpleado(beto);
        inc.setTipo("INCAPACIDAD");
        inc.setFechaDesde(LocalDate.of(2026, 12, 10));
        inc.setFechaHasta(LocalDate.of(2026, 12, 10));
        when(novedades.listarEntre(any(), any())).thenReturn(List.of(inc));
        EmpleadoService empleados = mock(EmpleadoService.class);
        when(empleados.listarTodos()).thenReturn(List.of(ana, beto));

        EstadisticasService servicio = new EstadisticasService(mock(ReciboService.class),
                mock(HorasQuincenaService.class), reparto, programacion, novedades, empleados);
        TableroTurnos t = servicio.turnos(YearMonth.of(2026, 12), 1);

        assertThat(t.dias()).hasSize(15);
        assertThat(t.mapa()).extracting(EstadisticasService.FilaMapa::nombre).containsExactly("Ana", "Beto");
        assertThat(t.mapa().get(0).codigos().get(2)).isEqualTo(EstadisticasService.DESCANSO);
        assertThat(t.mapa().get(0).codigos().get(0)).isEqualTo("1");
        assertThat(t.mapa().get(1).codigos().get(9)).as("incapacidad el 10").isEqualTo(EstadisticasService.NOVEDAD);
        assertThat(t.indicadores().get(1).valor()).isEqualTo("93 %");
        assertThat(t.rankingNoches()).extracting(EstadisticasService.Puesto::nombre).containsExactly("Beto");
        assertThat(t.rankingHoras().get(0).nombre()).isEqualTo("Beto");
        assertThat(t.conclusion()).contains("El día 3 faltó gente");
    }

    @Test
    void diasSeguidosCortaConDescansoONovedad() {
        List<LocalDate> fechas = new ArrayList<>();
        for (int d = 1; d <= 8; d++) {
            fechas.add(LocalDate.of(2026, 12, d));
        }
        var ana = new EstadisticasService.FilaMapa("Ana", List.of("1", "2", "D", "1", "1", "2", "×2", "1"));
        var beto = new EstadisticasService.FilaMapa("Beto", List.of("2", "2", "2", "I", "1", "D", "", "1"));
        assertThat(EstadisticasService.diasSeguidos(List.of(beto, ana), fechas))
                .extracting(EstadisticasService.Puesto::nombre, EstadisticasService.Puesto::texto)
                .containsExactly(org.assertj.core.groups.Tuple.tuple("Ana", "5 días (del 4 al 8)"),
                        org.assertj.core.groups.Tuple.tuple("Beto", "3 días (del 1 al 3)"));
    }

    private static Programacion fila(LocalDate f, Turno t, Empleado e) {
        Programacion p = new Programacion();
        p.setFecha(f);
        p.setTurno(t);
        p.setEmpleado(e);
        p.setHoraEntrada(LocalTime.of(8, 30));
        p.setHoraSalida(LocalTime.of(16, 0));
        return p;
    }

    private static Turno turno(Long id, String etiqueta) {
        Turno t = new Turno();
        t.setId(id);
        t.setNombre("Turno " + id);
        t.setEtiqueta(etiqueta);
        t.setOrden(id.intValue());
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
