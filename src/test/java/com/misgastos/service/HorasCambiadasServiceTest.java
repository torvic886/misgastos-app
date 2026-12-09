package com.misgastos.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.misgastos.model.AuditoriaLog;
import com.misgastos.model.Empleado;
import com.misgastos.model.Novedad;
import com.misgastos.model.Programacion;
import com.misgastos.model.TipoNovedad;
import com.misgastos.model.Turno;
import com.misgastos.model.Usuario;
import com.misgastos.repository.NovedadRepository;
import com.misgastos.repository.ProgramacionRepository;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Mejora 7: reporte de horas cambiadas. Datos sintéticos en memoria, sin base de datos. */
class HorasCambiadasServiceTest {

    private static final YearMonth DIC = YearMonth.of(2026, 12);
    private static final LocalDate MARTES = LocalDate.of(2026, 12, 1);
    private static final LocalDate MIERCOLES = LocalDate.of(2026, 12, 2);

    private final Turno t1 = turno();
    private final Empleado ana = empleado(1L, "Ana Sintética");
    private final Empleado ivan = empleado(3L, "Iván Sintético");
    private final List<Programacion> filas = new ArrayList<>();
    private final List<Novedad> novedades = new ArrayList<>();
    private final List<AuditoriaLog> registro = new ArrayList<>();
    private HorasCambiadasService servicio;

    @BeforeEach
    void preparar() {
        ProgramacionRepository progRepo = mock(ProgramacionRepository.class);
        NovedadRepository novRepo = mock(NovedadRepository.class);
        HorarioEspecialService horarios = mock(HorarioEspecialService.class);
        FestivoService festivos = mock(FestivoService.class);
        AuditoriaService auditoria = mock(AuditoriaService.class);
        when(progRepo.findByFechaBetweenOrderByFechaAscTurnoOrdenAscPosicionAsc(any(), any())).thenReturn(filas);
        when(novRepo.findByFechaDesdeLessThanEqualAndFechaHastaGreaterThanEqualOrderByFechaDesdeAsc(any(), any()))
                .thenReturn(novedades);
        when(horarios.horarioDelDia(any(), any(), anyBoolean()))
                .thenReturn(new HorarioEspecialService.Horario(LocalTime.of(7, 0), LocalTime.of(15, 0)));
        when(festivos.fechasEntre(any(), any())).thenReturn(Set.of());
        when(auditoria.buscar(isNull(), eq("EDITAR_HORAS_DIA"), any(), isNull())).thenReturn(registro);
        servicio = new HorasCambiadasService(progRepo, novRepo, horarios, festivos, auditoria);
    }

    @Test
    void soloListaLosDiasConHorasDistintasAlHorario() {
        filas.add(fila(ana, MARTES, 7, 15));
        filas.add(fila(ivan, MARTES, 7, 17));
        List<HorasCambiadasService.HoraCambiada> r = servicio.calcular(DIC, 1);
        assertThat(r).hasSize(1);
        assertThat(r.get(0).persona()).isEqualTo("Iván Sintético");
        assertThat(r.get(0).diferenciaMin()).isEqualTo(120);
    }

    @Test
    void tomaQuienCuandoYMotivoDeLaUltimaEdicionQueDejoEsasHoras() {
        filas.add(fila(ivan, MARTES, 7, 17));
        registro.add(log("01/12/2026 Iván Sintético (Turno 1): 07:00-15:00 → 07:00-16:00. Motivo: primero",
                LocalDateTime.of(2026, 12, 1, 18, 0)));
        registro.add(log("01/12/2026 Iván Sintético (Turno 1): 07:00-16:00 → 07:00-17:00. Motivo: cubrió a Ana",
                LocalDateTime.of(2026, 12, 2, 9, 30)));
        HorasCambiadasService.HoraCambiada h = servicio.calcular(DIC, 1).get(0);
        assertThat(h.motivo()).isEqualTo("cubrió a Ana");
        assertThat(h.usuario()).isEqualTo("admin_sintetico");
        assertThat(h.cambiadoEn()).isEqualTo(LocalDateTime.of(2026, 12, 2, 9, 30));
    }

    @Test
    void sinEdicionRegistradaQuedaSinMotivo() {
        filas.add(fila(ana, MIERCOLES, 6, 15)); // por ejemplo, importado desde Excel
        HorasCambiadasService.HoraCambiada h = servicio.calcular(DIC, 1).get(0);
        assertThat(h.usuario()).isNull();
        assertThat(h.motivo()).isNull();
        assertThat(h.diferenciaMin()).isEqualTo(60);
    }

    @Test
    void losDiasConNovedadNoSalen() {
        filas.add(fila(ivan, MARTES, 7, 17));
        Novedad n = new Novedad();
        n.setEmpleado(ivan);
        n.setTipo(TipoNovedad.INCAPACIDAD.name());
        n.setFechaDesde(MARTES);
        n.setFechaHasta(MARTES);
        novedades.add(n);
        assertThat(servicio.calcular(DIC, 1)).isEmpty();
    }

    @Test
    void menosHorasDaDiferenciaNegativa() {
        filas.add(fila(ana, MARTES, 9, 15));
        assertThat(servicio.calcular(DIC, 1).get(0).diferenciaMin()).isEqualTo(-120);
    }

    @Test
    void elMotivoSeLeeDelTextoDelRegistro() {
        assertThat(HorasCambiadasService.motivo("x: 07:00-15:00 → 08:00-15:00. Motivo: cita médica"))
                .isEqualTo("cita médica");
        assertThat(HorasCambiadasService.motivo("x: 07:00-15:00 → 08:00-15:00")).isEmpty();
    }

    private AuditoriaLog log(String detalle, LocalDateTime cuando) {
        Usuario u = new Usuario();
        u.setUsername("admin_sintetico");
        AuditoriaLog a = new AuditoriaLog();
        a.setUsuario(u);
        a.setAccion("EDITAR_HORAS_DIA");
        a.setDetalles(detalle);
        a.setFecha(cuando);
        return a;
    }

    private Programacion fila(Empleado e, LocalDate fecha, int entrada, int salida) {
        Programacion p = new Programacion();
        p.setEmpleado(e);
        p.setTurno(t1);
        p.setFecha(fecha);
        p.setPosicion(1);
        p.setHoraEntrada(LocalTime.of(entrada, 0));
        p.setHoraSalida(LocalTime.of(salida, 0));
        return p;
    }

    private static Turno turno() {
        Turno t = new Turno();
        t.setId(1L);
        t.setNombre("Turno 1");
        t.setOrden(1);
        return t;
    }

    private static Empleado empleado(Long id, String nombre) {
        Empleado e = new Empleado();
        e.setId(id);
        e.setNombre(nombre);
        return e;
    }
}
