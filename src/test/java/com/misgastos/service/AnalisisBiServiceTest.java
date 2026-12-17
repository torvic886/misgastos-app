package com.misgastos.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.misgastos.service.AnalisisBiService.Alerta;
import com.misgastos.service.AnalisisBiService.Correlacion;
import com.misgastos.service.AnalisisBiService.EstadoCorrelacion;
import com.misgastos.service.AnalisisBiService.Pronostico;
import com.misgastos.service.AnalisisBiService.ResultadoAlertas;
import com.misgastos.service.AnalisisBiService.ResultadoCorrelacion;
import com.misgastos.service.AnalisisBiService.ResultadoPronosticos;
import com.misgastos.service.AnalisisBiService.TipoAlerta;
import com.misgastos.service.TableroBiService.FilaEquipo;
import com.misgastos.service.TableroBiService.Historia;
import com.misgastos.service.TableroBiService.HistoriaEquipo;
import com.misgastos.service.TableroBiService.Medida;
import com.misgastos.service.TableroBiService.Periodo;
import com.misgastos.service.TableroBiService.Tablero;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Fase 2 de BI (DEC-052) con historias y tableros inventados; sin base. */
class AnalisisBiServiceTest {

    private static final Periodo Q = Periodo.quincena(YearMonth.of(2026, 6), 2);
    private static final LocalDate DESPUES = LocalDate.of(2026, 7, 5);

    private final TableroBiService tablero = mock(TableroBiService.class);
    private final AnalisisBiService analisis = new AnalisisBiService(tablero);

    private static List<Periodo> quincenas(Periodo ultima, int n) {
        List<Periodo> lista = new ArrayList<>();
        Periodo p = ultima;
        for (int i = 0; i < n; i++) {
            lista.add(p);
            p = p.anterior();
        }
        Collections.reverse(lista);
        return lista;
    }

    /** 15 días por quincena; valores en utilidad por día. null = sin lecturas. */
    private static HistoriaEquipo equipo(String clave, boolean ruleta, boolean activa, Double... porDia) {
        List<Medida> fila = new ArrayList<>();
        for (Double d : porDia) {
            fila.add(d == null ? null : new Medida(BigDecimal.valueOf(Math.round(d * 15)), 15, true));
        }
        return new HistoriaEquipo(clave, "Sintética " + clave, "Juego", ruleta, activa, fila);
    }

    private void historia(Periodo ultima, HistoriaEquipo... equipos) {
        int n = equipos[0].porQuincena().size();
        when(tablero.historia(any(), anyInt())).thenReturn(new Historia(quincenas(ultima, n), List.of(equipos)));
    }

    private static List<TipoAlerta> tipos(ResultadoAlertas r, String clave) {
        return r.alertas().stream().filter(a -> a.clave().equals(clave)).map(Alerta::tipo).toList();
    }

    // ==================== ALERTAS ====================

    @Test
    void caidaFueraDeLoNormalConSeisQuincenasPrevias() {
        Double[] normal = { 1000.0, 1040.0, 980.0, 1010.0, 990.0, 1020.0, 1005.0, 995.0, 1030.0, 970.0, 1000.0, 1015.0 };
        Double[] cae = java.util.Arrays.copyOf(normal, 13);
        cae[12] = 100.0;
        Double[] bien = java.util.Arrays.copyOf(normal, 13);
        bien[12] = 960.0;
        historia(Q, equipo("101", false, true, cae), equipo("102", false, true, bien));
        ResultadoAlertas r = analisis.alertas(Q, DESPUES);
        assertEquals(List.of(TipoAlerta.CAIDA), tipos(r, "101"));
        assertTrue(tipos(r, "102").isEmpty());
        Alerta a = r.alertas().get(0);
        assertTrue(a.detalle().contains("mediana de 12 quincenas"), a.detalle());
        assertEquals(2, r.revisados());
    }

    @Test
    void conMenosDeSeisQuincenasPreviasNoHayAlertaDeCaida() {
        Double[] pocas = new Double[13];
        pocas[8] = 1000.0;
        pocas[9] = 1000.0;
        pocas[10] = 1010.0;
        pocas[11] = 990.0;
        pocas[12] = 10.0;
        historia(Q, equipo("101", false, true, pocas));
        ResultadoAlertas r = analisis.alertas(Q, DESPUES);
        assertTrue(r.alertas().isEmpty());
        assertEquals(List.of("101"), r.sinHistoria());
    }

    @Test
    void dosQuincenasSeguidasEnNegativo() {
        Double[] v = new Double[13];
        v[11] = -50.0;
        v[12] = -20.0;
        Double[] una = new Double[13];
        una[11] = 30.0;
        una[12] = -20.0;
        historia(Q, equipo("101", false, true, v), equipo("102", false, true, una));
        ResultadoAlertas r = analisis.alertas(Q, DESPUES);
        assertEquals(List.of(TipoAlerta.NEGATIVA_SEGUIDA), tipos(r, "101"));
        assertTrue(tipos(r, "102").isEmpty());
    }

    @Test
    void sinLecturasSoloSiLaQuincenaYaTermino() {
        Double[] v = new Double[13];
        v[11] = 100.0;
        historia(Q, equipo("101", false, true, v), equipo("104", false, false, v), equipo("Ruleta", true, true, v));
        ResultadoAlertas cerrada = analisis.alertas(Q, DESPUES);
        assertTrue(cerrada.cerrada());
        assertEquals(List.of(TipoAlerta.SIN_LECTURAS), tipos(cerrada, "101"));
        assertEquals(List.of(TipoAlerta.SIN_LECTURAS), tipos(cerrada, "Ruleta"));
        assertTrue(tipos(cerrada, "104").isEmpty(), "una de baja no avisa");
        ResultadoAlertas enCurso = analisis.alertas(Q, LocalDate.of(2026, 6, 25));
        assertFalse(enCurso.cerrada());
        assertTrue(enCurso.alertas().isEmpty());
    }

    /** DEC-058: una máquina fuera de servicio en la quincena no dispara «sin lecturas». */
    @Test
    void fueraDeServicioNoAvisaSinLecturas() {
        Double[] v = new Double[13];
        v[11] = 100.0;
        historia(Q, equipo("101", false, true, v), equipo("102", false, true, v));
        org.mockito.Mockito.when(tablero.fueraDeServicio(org.mockito.ArgumentMatchers.any()))
                .thenReturn(java.util.Set.of("101"));
        ResultadoAlertas r = analisis.alertas(Q, DESPUES);
        assertTrue(tipos(r, "101").isEmpty());
        assertEquals(List.of(TipoAlerta.SIN_LECTURAS), tipos(r, "102"));
    }

    @Test
    void unMesSeAnalizaPorSuSegundaQuincena() {
        assertEquals(Q, AnalisisBiService.quincenaDe(Periodo.mes(YearMonth.of(2026, 6))));
        assertEquals(Periodo.quincena(YearMonth.of(2026, 7), 1), AnalisisBiService.siguiente(Q));
        assertEquals(Periodo.quincena(YearMonth.of(2026, 6), 2),
                AnalisisBiService.siguiente(Periodo.quincena(YearMonth.of(2026, 6), 1)));
        assertEquals(14, AnalisisBiService.dias(Q));
        assertEquals(16, AnalisisBiService.dias(Periodo.quincena(YearMonth.of(2026, 6), 1)));
    }

    // ==================== CORRELACIÓN ====================

    private static FilaEquipo fila(int codigo, String juego, Long dia, Long diaAnterior, int den, int diasLeidos) {
        BigDecimal d = dia == null ? null : BigDecimal.valueOf(dia);
        return new FilaEquipo(String.valueOf(codigo), "", juego, BigDecimal.valueOf(den), false, true, dia != null,
                d == null ? BigDecimal.ZERO : d.multiply(BigDecimal.valueOf(diasLeidos)), dia == null ? 0 : diasLeidos,
                d, 30, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                diaAnterior == null ? null : BigDecimal.valueOf(diaAnterior), 0, BigDecimal.ZERO);
    }

    private void tablero(List<FilaEquipo> filas) {
        when(tablero.tablero(any())).thenReturn(new Tablero(Q, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, filas, null, List.of(), 0, null, ""));
    }

    private static Correlacion par(ResultadoCorrelacion r, String a, String b) {
        return r.pares().stream().filter(c -> c.variableA().equals(a) && c.variableB().equals(b)).findFirst()
                .orElseThrow();
    }

    @Test
    void correlacionConAvisoDeMuestraPequenaYSinVariacion() {
        List<FilaEquipo> filas = new ArrayList<>();
        for (int i = 0; i < 12; i++) {
            filas.add(fila(100 + i, i % 2 == 0 ? "A" : "B", (long) (100 + 10 * i), (long) (50 + 5 * i), 1, 15));
        }
        filas.add(fila(199, "A", null, 10L, 1, 0)); // sin lecturas: no entra
        tablero(filas);
        ResultadoCorrelacion r = analisis.correlacion(Q);
        assertEquals(12, r.maquinasConDatos());
        assertEquals(6, r.pares().size());
        Correlacion c = par(r, "Utilidad por día", "Utilidad por día del periodo anterior");
        assertEquals(EstadoCorrelacion.MUESTRA_PEQUENA, c.estado());
        assertEquals(12, c.n());
        assertEquals(1.0, c.pearson(), 1e-12);
        assertEquals(1.0, c.spearman(), 1e-12);
        assertEquals(EstadoCorrelacion.SIN_VARIACION, par(r, "Utilidad por día", "Denominación").estado());
        // Juego se compara por grupos, sin números: medianas 150 (A: 100, 120…200) y 160 (B: 110, 130…210)
        assertEquals(2, r.juegos().size());
        assertEquals("B", r.juegos().get(0).juego());
        assertEquals(0, new BigDecimal("160").compareTo(r.juegos().get(0).medianaDia()));
        assertEquals(0, new BigDecimal("150").compareTo(r.juegos().get(1).medianaDia()));
    }

    @Test
    void conMenosDeDiezMaquinasNoSeCalcula() {
        List<FilaEquipo> filas = new ArrayList<>();
        for (int i = 0; i < 9; i++) {
            filas.add(fila(100 + i, "A", (long) (100 + i * 7 % 5), (long) i, 1 + i % 2, 15));
        }
        tablero(filas);
        ResultadoCorrelacion r = analisis.correlacion(Q);
        assertTrue(r.pares().stream().allMatch(c -> c.estado() == EstadoCorrelacion.DATOS_INSUFICIENTES));
        assertTrue(Double.isNaN(r.pares().get(0).pearson()));
    }

    @Test
    void conTreintaOMasSeCalculaSinAvisoYConValorP() {
        List<FilaEquipo> filas = new ArrayList<>();
        java.util.Random azar = new java.util.Random(7);
        for (int i = 0; i < 30; i++) {
            filas.add(fila(100 + i, "A", 1000L + azar.nextInt(500), 1000L + azar.nextInt(500), 1 + i % 3, 15));
        }
        tablero(filas);
        Correlacion c = par(analisis.correlacion(Q), "Utilidad por día", "Utilidad por día del periodo anterior");
        assertEquals(EstadoCorrelacion.CALCULADA, c.estado());
        assertTrue(c.pPearson() > 0 && c.pPearson() <= 1);
        assertEquals(EstadisticaBi.valorP(c.pearson(), 30), c.pPearson(), 1e-12);
    }

    // ==================== PRONÓSTICOS ====================

    @Test
    void unaSerieQueSubeUsaLaTendenciaYAciertaExacto() {
        List<Double> serie = new ArrayList<>();
        for (int i = 0; i < 12; i++) {
            serie.add(100.0 + 10 * i);
        }
        Pronostico p = AnalisisBiService.pronosticar("101", "x", serie, List.of(), Q);
        assertTrue(p.suficiente());
        assertEquals("Tendencia en línea recta", p.metodo());
        assertEquals(220.0, p.porDia(), 1e-9);
        assertEquals(220.0, p.rangoMin(), 1e-9);
        assertEquals(220.0, p.rangoMax(), 1e-9);
        assertEquals(0, p.errorTendencia(), 1e-9);
        assertEquals(220.0 * 14, p.totalQuincena(), 1e-6);
    }

    @Test
    void unaSerieQueOscilaUsaElPromedioConSuRango() {
        List<Double> serie = new ArrayList<>();
        for (int i = 0; i < 14; i++) {
            serie.add(i % 2 == 0 ? 90.0 : 110.0);
        }
        Pronostico p = AnalisisBiService.pronosticar("101", "x", serie, List.of(), Q);
        assertEquals("Promedio de las últimas 6 quincenas", p.metodo());
        assertEquals(100.0, p.porDia(), 1e-9);
        assertEquals(90.0, p.rangoMin(), 1e-9);
        assertEquals(110.0, p.rangoMax(), 1e-9);
    }

    @Test
    void conMenosDeDoceQuincenasNoHayPronostico() {
        Pronostico p = AnalisisBiService.pronosticar("101", "x", List.of(1.0, 2.0, 3.0), List.of(), Q);
        assertFalse(p.suficiente());
        assertEquals(3, p.quincenasConDatos());
        assertTrue(Double.isNaN(p.porDia()));
    }

    @Test
    void pronosticosDelCasinoYDeCadaEquipo() {
        Double[] crece = new Double[24];
        Double[] pocas = new Double[24];
        for (int i = 0; i < 24; i++) {
            crece[i] = 1000.0 + 20 * i;
        }
        pocas[22] = 50.0;
        pocas[23] = 60.0;
        historia(Q, equipo("Ruleta", true, true, crece), equipo("101", false, true, pocas));
        ResultadoPronosticos r = analisis.pronosticos(Q);
        assertTrue(r.casino().suficiente());
        assertEquals(24, r.casino().quincenasConDatos());
        assertEquals(Periodo.quincena(YearMonth.of(2026, 7), 1), r.casino().siguiente());
        assertEquals(2, r.equipos().size());
        assertTrue(r.equipos().get(0).suficiente());
        assertFalse(r.equipos().get(1).suficiente());
    }
}
