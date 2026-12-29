package com.misgastos.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.misgastos.service.AnalisisBiService.Alerta;
import com.misgastos.service.AnalisisBiService.ResultadoAlertas;
import com.misgastos.service.AnalisisBiService.TipoAlerta;
import com.misgastos.service.ResumenInicioService.Destino;
import com.misgastos.service.ResumenInicioService.Negocio;
import com.misgastos.service.ResumenInicioService.Nivel;
import com.misgastos.service.ResumenInicioService.Pendiente;
import com.misgastos.service.ResumenInicioService.TramoMes;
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
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Inicio: el negocio del mes y los pendientes (DEC-060). Datos inventados. */
class ResumenInicioServiceTest {

    private static final LocalDate HOY = LocalDate.of(2026, 12, 15);

    private static BigDecimal p(long v) {
        return BigDecimal.valueOf(v);
    }

    private static FilaEquipo fila(String clave, long utilidad, boolean conLecturas, boolean ruleta) {
        return new FilaEquipo(clave, "Sintética " + clave, "Juego", BigDecimal.ONE, ruleta, true, conLecturas,
                p(utilidad), 10, p(utilidad / 10), 15, p(0), p(utilidad), p(0), p(0), 0, p(0));
    }

    private final TableroBiService tablero = mock(TableroBiService.class);
    private final AnalisisBiService analisis = mock(AnalisisBiService.class);
    private final PresupuestoService presupuestos = mock(PresupuestoService.class);
    private final ResumenInicioService servicio = new ResumenInicioService(tablero, analisis, presupuestos);

    private void prepararNegocio(List<Alerta> alertas) {
        Periodo mes = Periodo.mes(YearMonth.of(2026, 12));
        List<FilaEquipo> tragamonedas = List.of(fila("9001", 300, true, false), fila("9002", 900, true, false),
                fila("9003", 0, false, false));
        when(tablero.tablero(mes)).thenReturn(new Tablero(mes, p(1_500), p(1_000), p(1_200), p(300), p(400), p(1_100),
                tragamonedas, fila("RUL", 300, true, true), List.of(), 1, p(50), ""));
        // 24 quincenas: la máquina A deja 10 en cada una; la B solo en las dos últimas (mes en curso)
        List<Medida> a = new ArrayList<>(Collections.nCopies(24, new Medida(p(10), 15, true)));
        List<Medida> b = new ArrayList<>(Collections.nCopies(24, (Medida) null));
        b.set(22, new Medida(p(5), 15, true));
        b.set(23, new Medida(p(-2), 15, true));
        when(tablero.historia(eq(Periodo.quincena(YearMonth.of(2026, 12), 2)), eq(24))).thenReturn(new Historia(
                List.of(), List.of(new HistoriaEquipo("9001", "A", "J", false, true, a),
                        new HistoriaEquipo("9002", "B", "J", false, true, b))));
        Periodo q = Periodo.quincena(YearMonth.of(2026, 11), 2);
        when(analisis.alertas(eq(q), eq(HOY))).thenReturn(new ResultadoAlertas(q, true, alertas, 30, List.of()));
    }

    @Test
    void elNegocioSaleDelTableroYDeLasAlertasDeLaUltimaQuincenaCerrada() {
        prepararNegocio(List.of(new Alerta(TipoAlerta.SIN_LECTURAS, "9003", "x", ""),
                new Alerta(TipoAlerta.SIN_LECTURAS, "9004", "x", ""), new Alerta(TipoAlerta.CAIDA, "9001", "x", "")));
        Negocio n = servicio.negocio(HOY);

        assertEquals(p(1_500), n.utilidadMes());
        assertEquals(p(400), n.gastosMes());
        assertEquals(p(1_100), n.resultadoMes(), "el mismo resultado del Tablero de negocios");
        assertEquals(50.0, n.cambioUtilidad(), 1e-9);
        assertEquals(Periodo.quincena(YearMonth.of(2026, 11), 2), n.quincenaAlertas(),
                "el 15/12 la quincena 1–16 sigue abierta: se usan las alertas de la anterior, como en Análisis");
        assertEquals(2, n.alertasSinLecturas());
        assertEquals(1, n.alertasUtilidad());
        assertEquals(3, n.alertas());
        // 12 meses: cada uno suma sus dos quincenas; el último incluye a la B (5 − 2)
        assertEquals(12, n.utilidadPorMes().size());
        assertEquals(p(20), n.utilidadPorMes().get(0));
        assertEquals(p(23), n.utilidadPorMes().get(11));
        // Top: solo con lecturas, de mayor a menor; la fila «Ruleta (total)» es solo resumen y no entra: sus
        // puestos ya van en la lista de máquinas (DEC-063)
        assertEquals(List.of("9002", "9001"), n.topMaquinas().stream().map(FilaEquipo::clave).toList());
    }

    @Test
    void sinUtilidadAnteriorNoHayCambio() {
        Negocio n = new Negocio(YearMonth.of(2026, 12), p(10), p(0), p(1), p(9), Periodo.quincenaDe(HOY), 0, 0,
                List.of(), List.of());
        assertNull(n.cambioUtilidad());
    }

    @Test
    void pendientesDeMaquinasPresupuestosYNomina() {
        prepararNegocio(List.of(new Alerta(TipoAlerta.SIN_LECTURAS, "9003", "x", ""),
                new Alerta(TipoAlerta.NEGATIVA_SEGUIDA, "9001", "x", "")));
        when(presupuestos.estadoDelMes(any())).thenReturn(List.of(
                new PresupuestoService.EstadoPresupuesto(1L, "Insumos", p(100), p(92)),
                new PresupuestoService.EstadoPresupuesto(2L, "Servicios", p(100), p(105)),
                new PresupuestoService.EstadoPresupuesto(3L, "Aseo", p(100), p(40)),
                new PresupuestoService.EstadoPresupuesto(4L, "Sin tope", null, p(999))));
        List<Pendiente> lista = servicio.pendientes(HOY, servicio.negocio(HOY));

        assertEquals(List.of(Destino.CONTADORES, Destino.ANALISIS, Destino.PRESUPUESTOS, Destino.PRESUPUESTOS,
                Destino.NOMINA), lista.stream().map(Pendiente::destino).toList());
        assertEquals("1 máquina sin lectura en la quincena Q2 nov 26", lista.get(0).texto());
        assertEquals("Presupuesto «Servicios» al 105 %", lista.get(2).texto(), "el más pasado primero");
        assertEquals(Nivel.URGENTE, lista.get(2).nivel());
        assertEquals(Nivel.AVISO, lista.get(3).nivel());
        assertEquals("La quincena de nómina del 1 al 15 cierra hoy: revise turnos y novedades", lista.get(4).texto());
    }

    @Test
    void sinPermisoDeNegociosSoloPendientesDeGastosYNomina() {
        when(presupuestos.estadoDelMes(any())).thenReturn(List.of());
        assertTrue(servicio.pendientes(LocalDate.of(2026, 12, 10), null).isEmpty(),
                "a 5 días del cierre de la nómina todavía no se avisa");
        List<Pendiente> fin = servicio.pendientes(LocalDate.of(2026, 12, 30), null);
        assertEquals(1, fin.size());
        assertEquals("La quincena de nómina del 16 al 31 cierra mañana: revise turnos y novedades", fin.get(0).texto());
    }

    @Test
    void cadaSemanaSeComparaConLosMismosDiasDelMesAnterior() {
        List<TramoMes> s = ResumenInicioService.gastoPorSemana(Map.of(
                LocalDate.of(2026, 12, 1), p(10), LocalDate.of(2026, 12, 7), p(5), LocalDate.of(2026, 12, 8), p(3),
                LocalDate.of(2026, 12, 31), p(7), LocalDate.of(2026, 11, 7), p(20), LocalDate.of(2026, 11, 30), p(4),
                LocalDate.of(2026, 10, 7), p(99)), YearMonth.of(2026, 12));

        assertEquals(List.of("1–7", "8–14", "15–21", "22–28", "29–31"), s.stream().map(TramoMes::etiqueta).toList());
        assertEquals(List.of(p(15), p(3), p(0), p(0), p(7)), s.stream().map(TramoMes::actual).toList());
        assertEquals(List.of(p(20), p(0), p(0), p(0), p(4)), s.stream().map(TramoMes::anterior).toList());
    }

    @Test
    void enMesesCortosNoSePierdenLosUltimosDiasDelAnterior() {
        // Febrero de 28 días contra enero: el tramo final conserva los días 29 a 31 de enero
        List<TramoMes> febrero = ResumenInicioService.gastoPorSemana(Map.of(LocalDate.of(2027, 1, 31), p(8)),
                YearMonth.of(2027, 2));
        assertEquals("29–31", febrero.get(4).etiqueta());
        assertEquals(p(0), febrero.get(4).actual());
        assertEquals(p(8), febrero.get(4).anterior());
        // En enero, el mes anterior es diciembre del otro año
        assertEquals(p(6), ResumenInicioService.gastoPorSemana(Map.of(LocalDate.of(2026, 12, 2), p(6)),
                YearMonth.of(2027, 1)).get(0).anterior());
    }
}
