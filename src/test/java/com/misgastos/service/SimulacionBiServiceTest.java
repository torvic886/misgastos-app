package com.misgastos.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.misgastos.model.EscenarioBi;
import com.misgastos.repository.EscenarioBiRepository;
import com.misgastos.service.MapaCalorService.CeldaMaquina;
import com.misgastos.service.MapaCalorService.CeldaZona;
import com.misgastos.service.MapaCalorService.MapaCalor;
import com.misgastos.service.PlanoService.ElementoPlano;
import com.misgastos.service.PlanoService.EstadoPlano;
import com.misgastos.service.PlanoService.MaquinaPlano;
import com.misgastos.service.PlanoService.ZonaPlano;
import com.misgastos.service.SimulacionBiService.FilaSimulacion;
import com.misgastos.service.SimulacionBiService.Movimiento;
import com.misgastos.service.SimulacionBiService.ResultadoSimulacion;
import com.misgastos.service.TableroBiService.Periodo;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Simulación de traslados (fase 5, DEC-056), con un plano y cifras inventadas. */
class SimulacionBiServiceTest {

    private static final Periodo BASE = Periodo.quincena(YearMonth.of(2026, 11), 2);
    private PlanoService plano;
    private EscenarioBiRepository escenarios;
    private SimulacionBiService servicio;

    @BeforeEach
    void preparar() {
        plano = mock(PlanoService.class);
        MapaCalorService mapas = mock(MapaCalorService.class);
        escenarios = mock(EscenarioBiRepository.class);
        servicio = new SimulacionBiService(mapas, plano, escenarios, mock(SesionActual.class));
        when(plano.cargarEn(any())).thenReturn(Optional.of(new EstadoPlano(1L, "Plano", LocalDate.now(),
                List.of(new ElementoPlano(PlanoService.RESTRINGIDA, "NO TOCAR", GeometriaPlano.rectangulo(400, 0, 100, 100))),
                List.of(new ZonaPlano("A", "Zona A", "#000000", 5, GeometriaPlano.rectangulo(0, 0, 100, 100)),
                        new ZonaPlano("B", "Zona B", "#000000", 1, GeometriaPlano.rectangulo(200, 0, 100, 100)),
                        new ZonaPlano("C", "Zona C", "#000000", 5, GeometriaPlano.rectangulo(0, 200, 100, 100))),
                List.of(maq(1, 50, 50, "A"), maq(2, 60, 60, "A"), maq(3, 70, 70, "A"), maq(4, 250, 50, "B")),
                List.of(), 1, false, true)));
        when(mapas.mapa(BASE)).thenReturn(new MapaCalor(BASE, null, false,
                List.of(celda(1, 80), celda(2, 100), celda(4, 150)),
                List.of(zona("A", 100), zona("B", 120), zona("C", 400)), BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, null, BigDecimal.ZERO, false));
    }

    private static MaquinaPlano maq(long id, double x, double y, String zona) {
        return new MaquinaPlano(id, 9000 + id, "", "", x, y, 0, 44, 30, zona, LocalDate.now());
    }

    private static CeldaMaquina celda(long id, long porDia) {
        return new CeldaMaquina(id, 9000 + id, BigDecimal.valueOf(porDia * 15), 15, BigDecimal.valueOf(porDia), false);
    }

    private static CeldaZona zona(String c, long porDia) {
        return new CeldaZona(c, "Zona " + c, "#000000", 2, BigDecimal.valueOf(porDia * 30), 30,
                BigDecimal.valueOf(porDia), false);
    }

    private static FilaSimulacion fila(ResultadoSimulacion r, long id) {
        return r.filas().stream().filter(f -> f.maquinaId() == id).findFirst().orElseThrow();
    }

    @Test
    void estimaConLaDiferenciaDeZonasLimitadaYNoTocaElPlano() {
        ResultadoSimulacion r = servicio.simular(BASE, List.of(new Movimiento(1L, 250, 50),
                new Movimiento(2L, 50, 250), new Movimiento(3L, 250, 60), new Movimiento(4L, 450, 50)));
        FilaSimulacion f1 = fila(r, 1);
        assertEquals(new BigDecimal("96"), f1.porDiaEstimado()); // 80 × 120/100
        FilaSimulacion f2 = fila(r, 2);
        assertEquals(new BigDecimal("150"), f2.porDiaEstimado()); // 100 × 4,0 limitado a 1,5
        assertTrue(f2.nota().contains("±50"));
        assertNull(fila(r, 3).porDiaEstimado(), "sin lecturas en la base");
        assertNull(fila(r, 4).porDiaEstimado(), "área NO TOCAR");
        assertEquals(new BigDecimal("66"), r.cambioPorDia()); // +16 +50
        assertEquals(new BigDecimal("990"), r.cambioQuincena());
        // La zona B (capacidad 1) queda con la 1 y la 3; la 4 sale hacia el área restringida pero no se cuenta allí
        assertTrue(r.zonasSobreCapacidad().get(0).startsWith("Zona B: 2"), r.zonasSobreCapacidad().toString());
        assertTrue(r.avisos().get(0).contains("no una predicción"));
        verify(plano, never()).guardar(any(), any(), any(), any());
    }

    @Test
    void moverDentroDeLaMismaZonaNoCambiaNada() {
        ResultadoSimulacion r = servicio.simular(BASE, List.of(new Movimiento(1L, 20, 20)));
        assertEquals(new BigDecimal("80"), fila(r, 1).porDiaEstimado());
        assertEquals(0, r.cambioPorDia().signum());
    }

    @Test
    void losEscenariosSeGuardanAparteYSeLeenIgual() {
        when(escenarios.save(any())).thenAnswer(i -> {
            EscenarioBi e = i.getArgument(0);
            e.setId(7L);
            return e;
        });
        List<Movimiento> movs = List.of(new Movimiento(1L, 250.25, 50), new Movimiento(2L, 50, 250.5));
        assertEquals(movs.size(), servicio.guardar(" Prueba ", 1L, movs).maquinas());
        String texto = SimulacionBiService.aTexto(movs);
        assertEquals("1,250.3,50.0;2,50.0,250.5", texto);
        assertEquals(2, SimulacionBiService.desdeTexto(texto).size());
        assertEquals(250.5, SimulacionBiService.desdeTexto(texto).get(1).y());
        assertThrows(IllegalArgumentException.class, () -> servicio.guardar(" ", 1L, movs));
        assertThrows(IllegalArgumentException.class, () -> servicio.guardar("Vacío", 1L, List.of()));
    }
}
