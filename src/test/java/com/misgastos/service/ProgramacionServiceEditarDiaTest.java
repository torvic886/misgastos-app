package com.misgastos.service;

import com.misgastos.model.Empleado;
import com.misgastos.model.Programacion;
import com.misgastos.model.Turno;
import com.misgastos.repository.DescansoRepository;
import com.misgastos.repository.EncargadaSemanaRepository;
import com.misgastos.repository.ProgramacionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** Editar un día (horas reales) y restablecer. Todo en memoria: no toca misgastos.db. */
class ProgramacionServiceEditarDiaTest {

    private static final LocalDate SABADO = LocalDate.of(2026, 12, 5);

    private ProgramacionRepository repo;
    private AuditoriaService auditoria;
    private ProgramacionService servicio;
    private Programacion fila;

    @BeforeEach
    void preparar() {
        repo = mock(ProgramacionRepository.class);
        auditoria = mock(AuditoriaService.class);
        HorarioEspecialService horarios = mock(HorarioEspecialService.class);
        servicio = new ProgramacionService(repo, mock(DescansoRepository.class),
                mock(EncargadaSemanaRepository.class), mock(FestivoService.class), mock(EmpleadoService.class),
                mock(TurnoService.class), auditoria, horarios, mock(NovedadService.class),
                mock(PreferenciaService.class));

        Turno turno = new Turno();
        turno.setId(1L);
        turno.setNombre("Turno 1");
        turno.setEtiqueta("1");
        turno.setHoraInicio(LocalTime.of(8, 30));
        turno.setHoraFin(LocalTime.of(16, 0));

        Empleado empleado = new Empleado();
        empleado.setId(7L);
        empleado.setNombre("Katherine López");

        fila = new Programacion();
        fila.setId(10L);
        fila.setFecha(SABADO);
        fila.setTurno(turno);
        fila.setEmpleado(empleado);
        fila.setHoraEntrada(LocalTime.of(8, 30));
        fila.setHoraSalida(LocalTime.of(17, 0));

        when(repo.findById(10L)).thenReturn(Optional.of(fila));
        // El sábado el turno 1 va de 8:30 a 17:00
        when(horarios.horarioDelDia(turno, SABADO, false))
                .thenReturn(new HorarioEspecialService.Horario(LocalTime.of(8, 30), LocalTime.of(17, 0)));
    }

    @Test
    void editarHoras_cambiaGuardaYAudita() {
        boolean cambio = servicio.editarHorasDia(10L, LocalTime.of(9, 0), LocalTime.of(18, 0), "  Se quedó   a cerrar ");

        assertThat(cambio).isTrue();
        assertThat(fila.getHoraEntrada()).isEqualTo(LocalTime.of(9, 0));
        assertThat(fila.getHoraSalida()).isEqualTo(LocalTime.of(18, 0));
        verify(repo).save(fila);
        verify(auditoria).registrarCambio(eq("EDITAR_HORAS_DIA"), contains("Motivo: Se quedó a cerrar"));
    }

    @Test
    void editarHoras_sinCambios_noGuarda() {
        boolean cambio = servicio.editarHorasDia(10L, LocalTime.of(8, 30), LocalTime.of(17, 0), null);

        assertThat(cambio).isFalse();
        verify(repo, never()).save(any());
        verifyNoInteractions(auditoria);
    }

    @Test
    void editarHoras_entradaIgualASalida() {
        assertThatThrownBy(() -> servicio.editarHorasDia(10L, LocalTime.of(8, 30), LocalTime.of(8, 30), null))
                .hasMessageContaining("no pueden ser iguales");
        verify(repo, never()).save(any());
    }

    @Test
    void editarHoras_sinHoras() {
        assertThatThrownBy(() -> servicio.editarHorasDia(10L, null, LocalTime.of(17, 0), null))
                .hasMessageContaining("obligatorias");
        assertThatThrownBy(() -> servicio.editarHorasDia(10L, LocalTime.of(8, 30), null, null))
                .hasMessageContaining("obligatorias");
        verify(repo, never()).save(any());
    }

    @Test
    void editarHoras_filaNoExiste() {
        when(repo.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> servicio.editarHorasDia(99L, LocalTime.of(9, 0), LocalTime.of(18, 0), null))
                .hasMessageContaining("ya no está");
        verify(repo, never()).save(any());
    }

    @Test
    void editarHoras_motivoMuyLargo() {
        String largo = "x".repeat(201);
        assertThatThrownBy(() -> servicio.editarHorasDia(10L, LocalTime.of(9, 0), LocalTime.of(18, 0), largo))
                .hasMessageContaining("200");
        verify(repo, never()).save(any());
    }

    @Test
    void editarHoras_cruzaMedianoche_esValido() {
        boolean cambio = servicio.editarHorasDia(10L, LocalTime.of(17, 0), LocalTime.of(0, 30), null);

        assertThat(cambio).isTrue();
        assertThat(fila.getHoraEntrada()).isEqualTo(LocalTime.of(17, 0));
        assertThat(fila.getHoraSalida()).isEqualTo(LocalTime.of(0, 30));
        verify(repo).save(fila);
    }

    @Test
    void minutosTrabajados_normalYCruzandoMedianoche() {
        assertThat(ProgramacionService.minutosTrabajados(LocalTime.of(8, 30), LocalTime.of(16, 0))).isEqualTo(450);
        assertThat(ProgramacionService.minutosTrabajados(LocalTime.of(17, 0), LocalTime.of(0, 30))).isEqualTo(450);
        assertThat(ProgramacionService.minutosTrabajados(LocalTime.of(8, 0), LocalTime.of(20, 30)))
                .isEqualTo(750)
                .isGreaterThan(ProgramacionService.MINUTOS_AVISO);
    }

    @Test
    void restablecer_vuelveAlHorarioDelTurno() {
        fila.setHoraEntrada(LocalTime.of(9, 0));
        fila.setHoraSalida(LocalTime.of(18, 0));

        boolean cambio = servicio.restablecerHorasDia(10L);

        assertThat(cambio).isTrue();
        assertThat(fila.getHoraEntrada()).isEqualTo(LocalTime.of(8, 30));
        assertThat(fila.getHoraSalida()).isEqualTo(LocalTime.of(17, 0));
        verify(repo).save(fila);
        verify(auditoria).registrarCambio(eq("RESTABLECER_HORAS_DIA"), contains("horario del turno"));
    }

    @Test
    void restablecer_yaTieneElHorarioDelTurno_noGuarda() {
        boolean cambio = servicio.restablecerHorasDia(10L);

        assertThat(cambio).isFalse();
        verify(repo, never()).save(any());
        verifyNoInteractions(auditoria);
    }
}