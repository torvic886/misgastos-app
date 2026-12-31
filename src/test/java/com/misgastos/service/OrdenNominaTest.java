package com.misgastos.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.misgastos.model.ClaveParametro;
import com.misgastos.model.Empleado;
import com.misgastos.model.Programacion;
import com.misgastos.repository.DescansoRepository;
import com.misgastos.repository.EmpleadoRepository;
import com.misgastos.repository.NovedadRepository;
import com.misgastos.repository.ProgramacionRepository;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

/** DEC-041: «Orden en nómina» del empleado. Datos sintéticos, sin base. */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class OrdenNominaTest {

    @Mock
    private EmpleadoRepository repo;
    @Mock
    private AuditoriaService auditoria;
    @InjectMocks
    private EmpleadoService servicio;

    private static Empleado empleado(long id, String nombre, Integer orden) {
        Empleado e = new Empleado();
        e.setId(id);
        e.setNombre(nombre);
        e.setFechaIngreso(LocalDate.of(2020, 1, 1));
        e.setOrdenNomina(orden);
        return e;
    }

    @Test
    void primeroElNumeroYLosVaciosAlFinalPorNombre() {
        List<Empleado> lista = new ArrayList<>(List.of(empleado(1, "Beta", null), empleado(2, "Delta", 2),
                empleado(3, "Alfa", null), empleado(4, "Gamma", 1), empleado(5, "Ana", 2)));

        lista.sort(Empleado.ORDEN_NOMINA);

        assertThat(lista).extracting(Empleado::getNombre).containsExactly("Gamma", "Ana", "Delta", "Alfa", "Beta");
    }

    @Test
    void sinNumerosQuedaElOrdenAlfabeticoDeAntes() {
        List<Empleado> lista = new ArrayList<>(List.of(empleado(1, "cristina", null), empleado(2, "Cristian", null)));

        lista.sort(Empleado.ORDEN_NOMINA);

        assertThat(lista).extracting(Empleado::getNombre).containsExactly("Cristian", "cristina");
    }

    @Test
    void lasHorasDeLaQuincenaSalenEnEseOrden() {
        Empleado segunda = empleado(1, "Ana Sintética", 2);
        Empleado primera = empleado(2, "Bruno Sintético", 1);
        Empleado sinOrden = empleado(3, "Abel Sintético", null);
        EmpleadoService empleados = mock(EmpleadoService.class);
        when(empleados.listarTodos()).thenReturn(List.of(sinOrden, segunda, primera));
        ParametroNominaService parametros = mock(ParametroNominaService.class);
        when(parametros.valorVigente(eq(ClaveParametro.INICIO_JORNADA_NOCTURNA), any())).thenReturn(19);
        when(parametros.valorVigente(eq(ClaveParametro.FIN_JORNADA_NOCTURNA), any())).thenReturn(6);
        FestivoService festivos = mock(FestivoService.class);
        when(festivos.fechasEntre(any(), any())).thenReturn(Set.of());
        ProgramacionRepository programacion = mock(ProgramacionRepository.class);
        Programacion p = new Programacion();
        p.setEmpleado(segunda);
        p.setFecha(LocalDate.of(2026, 11, 3));
        p.setHoraEntrada(LocalTime.of(8, 30));
        p.setHoraSalida(LocalTime.of(16, 0));
        when(programacion.findByFechaBetweenOrderByFechaAscTurnoOrdenAscPosicionAsc(any(), any())).thenReturn(List.of(p));
        HorasQuincenaService servicio = new HorasQuincenaService(programacion, mock(DescansoRepository.class), festivos,
                empleados, parametros, mock(NovedadRepository.class));

        var filas = servicio.calcular(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 15));

        assertThat(filas).extracting(f -> f.empleado().getNombre())
                .containsExactly("Bruno Sintético", "Ana Sintética", "Abel Sintético");
    }

    @Test
    void guardarValidaElRangoYRegistraElCambio() {
        Empleado e = empleado(7, "Encargada Sintética", null);
        when(repo.findById(7L)).thenReturn(Optional.of(e));
        when(repo.save(any())).thenAnswer(i -> i.getArgument(0));

        assertThatThrownBy(() -> servicio.actualizarOrdenNomina(7L, 0)).hasMessageContaining("entre 1 y 999");
        assertThatThrownBy(() -> servicio.actualizarOrdenNomina(7L, 1000)).hasMessageContaining("entre 1 y 999");

        assertThat(servicio.actualizarOrdenNomina(7L, 3).getOrdenNomina()).isEqualTo(3);
        verify(auditoria).registrarCambio(eq("EDITAR_DATOS_NOMINA"), anyString());

        assertThat(servicio.actualizarOrdenNomina(7L, null).getOrdenNomina()).isNull();
    }

    @Test
    void sinCambioNoGuardaNiAudita() {
        Empleado e = empleado(7, "Encargada Sintética", 2);
        when(repo.findById(7L)).thenReturn(Optional.of(e));

        servicio.actualizarOrdenNomina(7L, 2);

        verify(repo, never()).save(any());
        verify(auditoria, never()).registrarCambio(anyString(), anyString());
    }

    /** DEC-104: la carita se guarda aparte y no toca nada más del empleado. */
    @Test
    void laCaritaSoloCambiaLaCarita() {
        Empleado e = empleado(7, "Ana", 3);
        when(repo.findById(7L)).thenReturn(Optional.of(e));
        when(repo.save(any())).thenAnswer(i -> i.getArgument(0));

        servicio.actualizarAvatar(7L, "MUJER");
        servicio.actualizarAvatar(7L, "MUJER");
        assertThat(e.getAvatar()).isEqualTo("MUJER");
        assertThat(e.getOrdenNomina()).isEqualTo(3);
        verify(repo).save(e);

        servicio.actualizarAvatar(7L, null);
        assertThat(e.getAvatar()).isNull();
        assertThatThrownBy(() -> servicio.actualizarAvatar(7L, "OTRA")).hasMessageContaining("no es válida");
    }
}
