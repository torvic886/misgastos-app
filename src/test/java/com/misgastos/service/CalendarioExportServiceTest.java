package com.misgastos.service;

import com.misgastos.model.Empleado;
import com.misgastos.model.Programacion;
import com.misgastos.model.Turno;
import com.misgastos.service.ProgramacionService.DiaProgramado;
import com.misgastos.service.diseno.CalendarioPdf;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import java.time.DayOfWeek;

/** Armado del calendario para el PDF con datos sintéticos (sin base de datos). */
class CalendarioExportServiceTest {

    private static final YearMonth MES = YearMonth.of(2026, 12);

    @TempDir
    Path carpeta;

    private final Turno turno1 = turno(1L, "1", "Turno 1", 1, true);
    private final Turno medio = turno(3L, "½", "Medio turno", 3, false);
    private final Empleado ana = empleado(1L, "ANA SINTÉTICA", true);
    private final Empleado luis = empleado(2L, "luis sintético", false);

    private CalendarioExportService servicio(List<DiaProgramado> dias) {
        ProgramacionService programacion = mock(ProgramacionService.class);
        when(programacion.leerRango(any(), any())).thenReturn(dias);
        TurnoService turnos = mock(TurnoService.class);
        when(turnos.listarTodos()).thenReturn(List.of(medio, turno1));
        EmpleadoService empleados = mock(EmpleadoService.class);
        when(empleados.listarTodos()).thenReturn(List.of(ana, luis));
        return new CalendarioExportService(programacion, turnos, empleados);
    }

    @Test
    void armaLasFranjasConEtiquetasNombresCortosYEncargadaEnNegrita() {
        LocalDate dia1 = MES.atDay(1);
        List<DiaProgramado> dias = new ArrayList<>(mesVacio());
        dias.set(0, new DiaProgramado(dia1, false, null,
                List.of(prog(dia1, medio, luis), prog(dia1, turno1, ana)), List.of(luis)));

        CalendarioPdf.Calendario cal = servicio(dias).armar(MES);

        CalendarioPdf.Dia primero = cal.dias().get(0);
        assertThat(primero.recaudo()).isTrue();
        // El turno completo primero y el medio turno al final
        assertThat(primero.franjas()).extracting(CalendarioPdf.Franja::etiqueta).containsExactly("T1", "½");
        assertThat(primero.franjas().get(0).personas())
                .containsExactly(new CalendarioPdf.Persona("Ana", true));
        assertThat(primero.descansan()).containsExactly("Luis");
        assertThat(cal.resumen()).extracting(CalendarioPdf.Dato::valor).containsExactly("2", "1", "1");
        assertThat(cal.turnos()).extracting(CalendarioPdf.TurnoLeyenda::etiqueta).containsExactly("T1", "½");
        assertThat(cal.turnos().get(0).horario()).isEqualTo("08:30 – 16:00");
    }

    @Test
    void unMesSinNadaGuardadoNoCreaElPdf() throws Exception {
        var archivo = carpeta.resolve("vacio.pdf").toFile();

        boolean creado = servicio(mesVacio()).exportarPdf(MES, archivo);

        assertThat(creado).isFalse();
        assertThat(archivo).doesNotExist();
    }

    @Test
    void unMesConTurnosCreaElPdf() throws Exception {
        LocalDate dia2 = MES.atDay(2);
        List<DiaProgramado> dias = new ArrayList<>(mesVacio());
        dias.set(1, new DiaProgramado(dia2, false, null, List.of(prog(dia2, turno1, ana)), List.of()));
        var archivo = carpeta.resolve("mes.pdf").toFile();

        assertThat(servicio(dias).exportarPdf(MES, archivo)).isTrue();
        assertThat(archivo).exists();
    }

    // ---------- Ayudas ----------

    private static List<DiaProgramado> mesVacio() {
        List<DiaProgramado> dias = new ArrayList<>();
        for (int d = 1; d <= MES.lengthOfMonth(); d++) {
            LocalDate f = MES.atDay(d);
            dias.add(new DiaProgramado(f, f.getDayOfWeek() == DayOfWeek.SUNDAY, null, List.of(),
                    List.of()));
        }
        return dias;
    }

    private static Turno turno(Long id, String etiqueta, String nombre, int orden, boolean refuerzo) {
        Turno t = new Turno();
        t.setId(id);
        t.setEtiqueta(etiqueta);
        t.setNombre(nombre);
        t.setOrden(orden);
        t.setHoraInicio(LocalTime.of(8, 30));
        t.setHoraFin(LocalTime.of(16, 0));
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

    private static Programacion prog(LocalDate fecha, Turno turno, Empleado e) {
        Programacion p = new Programacion();
        p.setFecha(fecha);
        p.setTurno(turno);
        p.setEmpleado(e);
        return p;
    }
}
