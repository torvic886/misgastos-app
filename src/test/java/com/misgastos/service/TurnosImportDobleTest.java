package com.misgastos.service;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.misgastos.model.Turno;
import com.misgastos.service.TurnosImportService.Analisis;
import com.misgastos.service.TurnosImportService.CeldaImport;
import com.misgastos.service.TurnosImportService.Estado;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentMatchers;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

/** DEC-048: el código DT del Excel pone o quita el doble turno al aplicar. Datos sintéticos, sin base. */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class TurnosImportDobleTest {

    private static final LocalDate DIA_24 = LocalDate.of(2026, 12, 24);
    private static final LocalDate LUNES = LocalDate.of(2026, 12, 21);

    @Mock
    private ProgramacionService programacionService;
    @Mock
    private TurnoService turnoService;
    @Mock
    private AuditoriaService auditoriaService;
    @Mock
    private EmpleadoService empleadoService;
    @InjectMocks
    private TurnosImportService servicio;

    @BeforeEach
    void preparar() {
        Turno t1 = turno(1L, "1");
        Turno t2 = turno(2L, "2");
        when(turnoService.listarTodos()).thenReturn(List.of(t1, t2));
        when(programacionService.turnosDelDoble()).thenReturn(List.of(t1, t2));
        when(programacionService.leerSemana(LUNES)).thenReturn(List.of());
        when(programacionService.encargadasDeSemana(LUNES)).thenReturn(Map.of());
        when(programacionService.guardarSemana(any(), anyList(), anyMap())).thenReturn(1);
    }

    @Test
    void dtGuardaElPrimerTurnoYMarcaElDoble() {
        servicio.aplicar(analisis(celda(1L, null, "DT", Estado.NUEVA)), null, false);

        verify(programacionService).guardarSemana(any(), ArgumentMatchers.argThat(
                l -> l.contains(new ProgramacionService.Asignacion(DIA_24, 1L, 1L))), anyMap());
        verify(programacionService).ajustarDoble(DIA_24, 1L, true);
    }

    @Test
    void otroCodigoSobreUnDobleLoQuita() {
        servicio.aplicar(analisis(celda(1L, "DT", "T1", Estado.CAMBIA)), null, false);

        verify(programacionService).ajustarDoble(DIA_24, 1L, false);
    }

    @Test
    void sinDobleAntesNiDespuesNoSeToca() {
        servicio.aplicar(analisis(celda(1L, "T2", "T1", Estado.CAMBIA), celda(2L, "DT", "D", Estado.CAMBIA)), null,
                false);

        verify(programacionService, never()).ajustarDoble(any(), anyLong(), anyBoolean());
    }

    private static Analisis analisis(CeldaImport... celdas) {
        return new Analisis(YearMonth.of(2026, 12), List.of(celdas), List.of(), List.of());
    }

    private static CeldaImport celda(Long empleadoId, String antes, String despues, Estado estado) {
        return new CeldaImport(DIA_24, empleadoId, "Persona " + empleadoId, antes, despues, estado, null, false);
    }

    private static Turno turno(Long id, String etiqueta) {
        Turno t = new Turno();
        t.setId(id);
        t.setNombre("Turno " + id);
        t.setEtiqueta(etiqueta);
        t.setActivo(true);
        return t;
    }
}
