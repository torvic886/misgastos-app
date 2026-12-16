package com.misgastos.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.misgastos.model.SeguimientoBi;
import com.misgastos.model.Zona;
import com.misgastos.repository.SeguimientoBiRepository;
import com.misgastos.repository.ZonaRepository;
import com.misgastos.service.DiagnosticoBiService.Diagnostico;
import com.misgastos.service.DiagnosticoBiService.Recomendacion;
import com.misgastos.service.MapaCalorService.CeldaMaquina;
import com.misgastos.service.MapaCalorService.CeldaZona;
import com.misgastos.service.MapaCalorService.MapaCalor;
import com.misgastos.service.PlanoService.EstadoPlano;
import com.misgastos.service.PlanoService.MaquinaPlano;
import com.misgastos.service.PlanoService.ZonaPlano;
import com.misgastos.service.TableroBiService.Periodo;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Diagnóstico por reglas con seguimiento (fase 5, DEC-056), con máquinas y zonas inventadas. */
class DiagnosticoBiServiceTest {

    private static final YearMonth MES = YearMonth.of(2026, 10);
    private final List<SeguimientoBi> guardados = new ArrayList<>();
    private MapaCalorService mapas;
    private PlanoService plano;
    private DiagnosticoBiService servicio;

    @BeforeEach
    void preparar() {
        mapas = mock(MapaCalorService.class);
        plano = mock(PlanoService.class);
        SeguimientoBiRepository repo = mock(SeguimientoBiRepository.class);
        when(repo.findAll()).thenReturn(guardados);
        when(repo.save(any())).thenAnswer(i -> {
            SeguimientoBi s = i.getArgument(0);
            if (s.getId() == null) {
                s.setId((long) guardados.size() + 1);
                guardados.add(s);
            }
            return s;
        });
        when(repo.findByReglaAndClaveAndPeriodo(any(), any(), any())).thenAnswer(i -> guardados.stream()
                .filter(s -> s.getRegla().equals(i.getArgument(0)) && s.getClave().equals(i.getArgument(1))
                        && s.getPeriodo().equals(i.getArgument(2)))
                .findFirst());
        when(repo.findById(any())).thenAnswer(i -> guardados.stream()
                .filter(s -> s.getId().equals(i.getArgument(0))).findFirst());
        ZonaRepository zonas = mock(ZonaRepository.class);
        List<Zona> zs = new ArrayList<>();
        for (String c : List.of("A", "B", "C", "D")) {
            Zona z = new Zona();
            z.setId((long) c.charAt(0));
            z.setCodigo(c);
            zs.add(z);
        }
        when(zonas.findAll()).thenReturn(zs);
        SesionActual sesion = mock(SesionActual.class);
        when(sesion.getUsername()).thenReturn("bi_sintetico");
        servicio = new DiagnosticoBiService(mapas, plano, repo, zonas, sesion, mock(AuditoriaService.class));

        // Quincenas: 1.ª y 2.ª de octubre y 1.ª de noviembre... se evalúan las 3 que terminan en la elegida
        Periodo q3 = Periodo.quincena(MES, 2);
        Periodo q2 = q3.anterior();
        Periodo q1 = q2.anterior();
        // Máquina 1 queda en el 20 % más bajo las tres veces; la 2 solo en las dos primeras; la 3 solo en la última
        when(mapas.mapa(q1)).thenReturn(mapa(q1, new long[] { 10, 20, 90 }, new long[] { 50, 120, 100, 80 }));
        when(mapas.mapa(q2)).thenReturn(mapa(q2, new long[] { 10, 20, 90 }, new long[] { 50, 70, 100, 80 }));
        when(mapas.mapa(q3)).thenReturn(mapa(q3, new long[] { 10, 90, 20 }, new long[] { 50, 120, 100, 80 }));
        // Zona C con capacidad 1 y dos máquinas hoy
        when(plano.cargarEn(any())).thenReturn(Optional.of(new EstadoPlano(1L, "Plano", LocalDate.now(), List.of(),
                List.of(new ZonaPlano("C", "Zona C", "#000000", 1, GeometriaPlano.rectangulo(0, 0, 10, 10))),
                List.of(maq(1, "C"), maq(2, "C"), maq(3, "")), List.of(), 1, false, true)));
    }

    private static MaquinaPlano maq(long id, String zona) {
        return new MaquinaPlano(id, 9000 + id, "", "", 5, 5, 0, 44, 30, zona, LocalDate.now());
    }

    /** Tres primeras máquinas con los valores dados y siete más en 100–160; cuatro zonas A–D. */
    private static MapaCalor mapa(Periodo p, long[] primeras, long[] zonas) {
        List<CeldaMaquina> ms = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            long v = i < 3 ? primeras[i] : 100 + i * 10;
            ms.add(new CeldaMaquina((long) i + 1, 9001 + i, BigDecimal.valueOf(v * 15), 15, BigDecimal.valueOf(v),
                    false));
        }
        List<CeldaZona> zs = new ArrayList<>();
        String[] codigos = { "A", "B", "C", "D" };
        for (int i = 0; i < 4; i++) {
            zs.add(new CeldaZona(codigos[i], "Zona " + codigos[i], "#000000", 2, BigDecimal.valueOf(zonas[i] * 30), 30,
                    BigDecimal.valueOf(zonas[i]), false));
        }
        return new MapaCalor(p, null, false, ms, zs, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, null,
                BigDecimal.ZERO, false);
    }

    @Test
    void lasTresReglasSeGuardanUnaVezYConservanLaDecision() {
        Diagnostico d = servicio.evaluar(Periodo.quincena(MES, 2));
        List<String> reglas = d.recomendaciones().stream().map(r -> r.regla() + ":" + r.texto().split(" ")[2])
                .sorted().toList();
        assertEquals(3, d.recomendaciones().size(), reglas.toString());
        Recomendacion maquina = d.recomendaciones().stream()
                .filter(r -> r.regla().equals(DiagnosticoBiService.MAQUINA_BAJA)).findFirst().orElseThrow();
        assertTrue(maquina.texto().contains("9001"));
        assertEquals(10L, maquina.valorActual());
        Recomendacion zona = d.recomendaciones().stream()
                .filter(r -> r.regla().equals(DiagnosticoBiService.ZONA_BAJA)).findFirst().orElseThrow();
        assertTrue(zona.texto().startsWith("Zona A"), zona.texto());
        Recomendacion cap = d.recomendaciones().stream()
                .filter(r -> r.regla().equals(DiagnosticoBiService.SOBRE_CAPACIDAD)).findFirst().orElseThrow();
        assertEquals(2L, cap.valor());

        // Evaluar otra vez no duplica
        assertEquals(3, servicio.evaluar(Periodo.quincena(MES, 2)).recomendaciones().size());

        servicio.decidir(maquina.id(), SeguimientoBi.DESCARTADA, "  ya se revisó  ");
        Recomendacion despues = servicio.evaluar(Periodo.quincena(MES, 2)).recomendaciones().stream()
                .filter(r -> r.id().equals(maquina.id())).findFirst().orElseThrow();
        assertEquals(SeguimientoBi.DESCARTADA, despues.decision());
        assertEquals("ya se revisó", despues.nota());
        assertEquals("bi_sintetico", despues.usuario());
        // Las pendientes van primero
        assertEquals(SeguimientoBi.DESCARTADA, servicio.evaluar(Periodo.quincena(MES, 2)).recomendaciones()
                .get(2).decision());
        assertThrows(IllegalArgumentException.class, () -> servicio.decidir(maquina.id(), "OTRA", null));
    }

    @Test
    void conPocasMaquinasOZonasNoSeEvaluaYLoDice() {
        Periodo q3 = Periodo.quincena(MES, 2);
        MapaCalor pocos = new MapaCalor(q3, null, false, List.of(new CeldaMaquina(1L, 9001, BigDecimal.TEN, 1,
                BigDecimal.TEN, false)), List.of(), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, null,
                BigDecimal.TEN, false);
        when(mapas.mapa(any())).thenReturn(pocos);
        Diagnostico d = servicio.evaluar(q3);
        assertEquals(2, d.avisos().size());
        assertTrue(d.recomendaciones().stream().allMatch(r -> r.regla().equals(DiagnosticoBiService.SOBRE_CAPACIDAD)));
    }

    @Test
    void laQuincenaEvaluadaEsUnaYaTerminada() {
        LocalDate hoy = LocalDate.of(2026, 12, 16);
        assertEquals(Periodo.quincena(YearMonth.of(2026, 11), 2),
                DiagnosticoBiService.quincenaEvaluada(Periodo.mes(YearMonth.of(2026, 11)), hoy));
        assertEquals(Periodo.quincena(YearMonth.of(2026, 11), 2),
                DiagnosticoBiService.quincenaEvaluada(Periodo.quincena(YearMonth.of(2026, 12), 2), hoy));
        assertEquals(Periodo.quincena(YearMonth.of(2026, 12), 1),
                DiagnosticoBiService.quincenaEvaluada(Periodo.quincena(YearMonth.of(2026, 12), 1), hoy.plusDays(1)));
        assertEquals(new BigDecimal("2"), DiagnosticoBiService.percentil(List.of(BigDecimal.ONE,
                new BigDecimal("2"), new BigDecimal("3"), new BigDecimal("4"), new BigDecimal("5"),
                new BigDecimal("6"), new BigDecimal("7"), new BigDecimal("8"), new BigDecimal("9"),
                BigDecimal.TEN), 0.2));
    }
}
