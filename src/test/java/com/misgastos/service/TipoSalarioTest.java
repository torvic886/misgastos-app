package com.misgastos.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.misgastos.model.Empleado;
import com.misgastos.model.TipoSalario;
import com.misgastos.repository.EmpleadoRepository;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.mockito.ArgumentMatchers;

/** V20: tipo de salario por empleado. Valores sintéticos, sin base de datos. */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class TipoSalarioTest {

    private static final int MINIMO_DIC = 1_423_500;
    private static final int MINIMO_ENE = 1_520_000;

    @Mock
    private EmpleadoRepository empleadoRepository;
    @Mock
    private AuditoriaService auditoriaService;
    @InjectMocks
    private EmpleadoService empleadoService;

    private Empleado empleada;

    @BeforeEach
    void preparar() {
        empleada = new Empleado();
        empleada.setId(7L);
        empleada.setNombre("Encargada Sintética");
        empleada.setSalarioMensual(1_800_000L);
        when(empleadoRepository.findById(7L)).thenReturn(Optional.of(empleada));
        when(empleadoRepository.findAllByOrderByNombreAsc()).thenReturn(List.of(empleada));
        when(empleadoRepository.save(any())).thenAnswer(i -> i.getArgument(0));
    }

    @Test
    void porDefectoEsFijoYUsaElSalarioEscrito() {
        assertThat(empleada.getTipoSalario()).isEqualTo(TipoSalario.FIJO);
        assertThat(ReciboService.salarioMensual(empleada, MINIMO_DIC)).isEqualTo(1_800_000L);
        assertThat(ReciboService.salarioMensual(empleada, MINIMO_ENE)).isEqualTo(1_800_000L);
    }

    @Test
    void minimoSigueAlMinimoVigenteDeCadaQuincena() {
        empleada.setTipoSalario(TipoSalario.MINIMO);
        assertThat(ReciboService.salarioMensual(empleada, MINIMO_DIC)).isEqualTo(MINIMO_DIC);
        assertThat(ReciboService.salarioMensual(empleada, MINIMO_ENE)).isEqualTo(MINIMO_ENE);
    }

    @Test
    void minimoMasAdicionalSumaElAdicionalAlMinimoVigente() {
        empleada.setTipoSalario(TipoSalario.MINIMO_MAS_ADICIONAL);
        empleada.setAdicionalSalario(100_000);
        assertThat(ReciboService.salarioMensual(empleada, MINIMO_DIC)).isEqualTo(MINIMO_DIC + 100_000L);
        assertThat(ReciboService.salarioMensual(empleada, MINIMO_ENE)).isEqualTo(MINIMO_ENE + 100_000L);
    }

    @Test
    void fijoSinSalarioAvisaComoAntes() {
        empleada.setSalarioMensual(null);
        assertThatThrownBy(() -> ReciboService.salarioMensual(empleada, MINIMO_DIC))
                .hasMessageContaining("Falta el salario mensual");
    }

    @Test
    void guardaTipoYAdicionalYLoRegistra() {
        empleadoService.actualizarDatosNomina(7L, null, null, null, null, null, TipoSalario.MINIMO_MAS_ADICIONAL,
                100_000L);
        assertThat(empleada.getTipoSalario()).isEqualTo(TipoSalario.MINIMO_MAS_ADICIONAL);
        assertThat(empleada.getAdicionalSalario()).isEqualTo(100_000L);
        verify(auditoriaService).registrarCambio(ArgumentMatchers.eq("EDITAR_DATOS_NOMINA"),
                ArgumentMatchers.contains("tipo de salario Salario fijo -> Mínimo + adicional"));
    }

    @Test
    void minimoMasAdicionalSinAdicionalNoSeGuarda() {
        assertThatThrownBy(() -> empleadoService.actualizarDatosNomina(7L, null, null, null, null, null,
                TipoSalario.MINIMO_MAS_ADICIONAL, null)).hasMessageContaining("adicional");
        verify(empleadoRepository, never()).save(any());
    }

    @Test
    void laFirmaAnteriorNoCambiaElTipo() {
        empleada.setTipoSalario(TipoSalario.MINIMO);
        empleadoService.actualizarDatosNomina(7L, null, null, null, null, null);
        assertThat(empleada.getTipoSalario()).isEqualTo(TipoSalario.MINIMO);
    }
}
