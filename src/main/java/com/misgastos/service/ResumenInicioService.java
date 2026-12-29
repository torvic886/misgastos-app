package com.misgastos.service;

import com.misgastos.service.AnalisisBiService.Alerta;
import com.misgastos.service.AnalisisBiService.ResultadoAlertas;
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
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * Lo que muestra Inicio además de los gastos (DEC-060): el negocio del mes (utilidad de las máquinas, gastos,
 * resultado y alertas), la utilidad de cada uno de los últimos 12 meses, las máquinas que más dejaron y los
 * pendientes del día. Solo lee: no cambia cálculos ni datos. Las cifras salen de los mismos servicios que el
 * Tablero y el Análisis de negocios, así que coinciden con ellos.
 */
@Slf4j
@Service
public class ResumenInicioService {

    /** Meses de la línea de utilidad en la tendencia mensual. */
    public static final int MESES_TENDENCIA = 12;
    /** Máquinas en la pestaña «Top máquinas». */
    public static final int TOP_MAQUINAS = 10;
    /** Un presupuesto entra en pendientes desde este porcentaje. */
    public static final double PRESUPUESTO_AVISO = 80;
    /** La quincena de nómina entra en pendientes cuando le quedan estos días o menos. */
    public static final int DIAS_AVISO_NOMINA = 2;

    public record Negocio(YearMonth mes, BigDecimal utilidadMes, BigDecimal utilidadAnterior, BigDecimal gastosMes,
            BigDecimal resultadoMes, Periodo quincenaAlertas, int alertasSinLecturas, int alertasUtilidad,
            List<BigDecimal> utilidadPorMes, List<FilaEquipo> topMaquinas) {

        public int alertas() {
            return alertasSinLecturas + alertasUtilidad;
        }

        /** Cambio de la utilidad frente al mes anterior en porcentaje; null sin utilidad anterior. */
        public Double cambioUtilidad() {
            if (utilidadAnterior == null || utilidadAnterior.signum() <= 0) {
                return null;
            }
            return utilidadMes.subtract(utilidadAnterior).doubleValue() * 100 / utilidadAnterior.doubleValue();
        }
    }

    /** A qué pantalla lleva cada pendiente. */
    public enum Destino { CONTADORES, ANALISIS, PRESUPUESTOS, NOMINA }

    public enum Nivel { AVISO, URGENTE }

    public record Pendiente(Destino destino, Nivel nivel, String texto) {
    }

    private final TableroBiService tableroBiService;
    private final AnalisisBiService analisisBiService;
    private final PresupuestoService presupuestoService;

    public ResumenInicioService(TableroBiService tableroBiService, AnalisisBiService analisisBiService,
            PresupuestoService presupuestoService) {
        this.tableroBiService = tableroBiService;
        this.analisisBiService = analisisBiService;
        this.presupuestoService = presupuestoService;
    }

    // ==================== NEGOCIO ====================

    public Negocio negocio(LocalDate hoy) {
        YearMonth mes = YearMonth.from(hoy);
        Tablero t = tableroBiService.tablero(Periodo.mes(mes));
        // Las alertas son de la última quincena ya terminada, como en Análisis
        Periodo quincena = ultimaQuincenaCerrada(hoy);
        ResultadoAlertas r = analisisBiService.alertas(quincena, hoy);
        int sinLecturas = 0;
        int utilidad = 0;
        for (Alerta a : r.alertas()) {
            if (a.tipo() == TipoAlerta.SIN_LECTURAS) {
                sinLecturas++;
            } else {
                utilidad++;
            }
        }
        List<FilaEquipo> top = new ArrayList<>();
        for (FilaEquipo f : t.tragamonedas()) {
            if (f.conLecturas()) {
                top.add(f);
            }
        }
        // Los puestos de la ruleta ya van en la lista como máquinas (DEC-063)
        top.sort(Comparator.comparing(FilaEquipo::utilidad).reversed());
        return new Negocio(mes, t.utilidadTotal(), t.utilidadAnterior(), t.gastos(), t.resultadoEstimado(), quincena,
                sinLecturas, utilidad, utilidadPorMes(mes), List.copyOf(top.subList(0, Math.min(TOP_MAQUINAS,
                        top.size()))));
    }

    /** La quincena que terminó más recientemente antes de hoy. */
    static Periodo ultimaQuincenaCerrada(LocalDate hoy) {
        Periodo actual = Periodo.quincenaDe(hoy);
        return actual.hasta().isBefore(hoy) ? actual : actual.anterior();
    }

    /**
     * Utilidad de cada uno de los últimos {@link #MESES_TENDENCIA} meses, el último el mes en curso: suma de las dos
     * quincenas de todas las máquinas y la ruleta (lo mismo que la tendencia del Tablero).
     */
    private List<BigDecimal> utilidadPorMes(YearMonth ultimo) {
        Historia h = tableroBiService.historia(Periodo.quincena(ultimo, 2), MESES_TENDENCIA * 2);
        List<BigDecimal> porMes = new ArrayList<>();
        for (int m = 0; m < MESES_TENDENCIA; m++) {
            BigDecimal suma = BigDecimal.ZERO;
            for (HistoriaEquipo e : h.equipos()) {
                for (int q = m * 2; q < m * 2 + 2; q++) {
                    Medida med = e.porQuincena().get(q);
                    if (med != null) {
                        suma = suma.add(med.utilidad());
                    }
                }
            }
            porMes.add(suma);
        }
        return porMes;
    }

    // ==================== GASTO POR SEMANA (DEC-081) ====================

    /** Gasto de unos mismos días en el mes y en el anterior. */
    public record TramoMes(int desde, int hasta, BigDecimal actual, BigDecimal anterior) {
        public String etiqueta() {
            return desde == hasta ? String.valueOf(desde) : desde + "–" + hasta;
        }
    }

    /**
     * Parte el mes en los días 1–7, 8–14, 15–21, 22–28 y 29 al final, para comparar las mismas fechas de los dos
     * meses. El último tramo llega hasta el fin del mes más largo de los dos y no sale si ninguno pasa del 28.
     */
    public static List<TramoMes> gastoPorSemana(Map<LocalDate, BigDecimal> totalesDia, YearMonth mes) {
        YearMonth anterior = mes.minusMonths(1);
        int ultimo = Math.max(mes.lengthOfMonth(), anterior.lengthOfMonth());
        List<TramoMes> tramos = new ArrayList<>();
        for (int desde = 1; desde <= ultimo; desde += 7) {
            int hasta = Math.min(desde + 6, ultimo);
            tramos.add(new TramoMes(desde, hasta, sumar(totalesDia, mes, desde, hasta),
                    sumar(totalesDia, anterior, desde, hasta)));
        }
        return tramos;
    }

    private static BigDecimal sumar(Map<LocalDate, BigDecimal> totalesDia, YearMonth mes, int desde, int hasta) {
        BigDecimal suma = BigDecimal.ZERO;
        for (int d = desde; d <= Math.min(hasta, mes.lengthOfMonth()); d++) {
            suma = suma.add(totalesDia.getOrDefault(mes.atDay(d), BigDecimal.ZERO));
        }
        return suma;
    }

    // ==================== PENDIENTES ====================

    /**
     * Lo que conviene atender hoy. {@code negocio} puede ser null (sin permiso de negocios): entonces no hay
     * pendientes de máquinas. La pantalla quita los de las pantallas que el usuario no puede abrir.
     */
    public List<Pendiente> pendientes(LocalDate hoy, Negocio negocio) {
        List<Pendiente> lista = new ArrayList<>();
        if (negocio != null) {
            String q = negocio.quincenaAlertas().etiquetaCorta();
            if (negocio.alertasSinLecturas() > 0) {
                int n = negocio.alertasSinLecturas();
                lista.add(new Pendiente(Destino.CONTADORES, Nivel.AVISO,
                        n + (n == 1 ? " máquina sin lectura" : " máquinas sin lectura") + " en la quincena " + q));
            }
            if (negocio.alertasUtilidad() > 0) {
                int n = negocio.alertasUtilidad();
                lista.add(new Pendiente(Destino.ANALISIS, Nivel.URGENTE,
                        n + (n == 1 ? " alerta de utilidad" : " alertas de utilidad") + " en la quincena " + q));
            }
        }
        try {
            List<PresupuestoService.EstadoPresupuesto> cerca = new ArrayList<>();
            for (PresupuestoService.EstadoPresupuesto e : presupuestoService.estadoDelMes(hoy)) {
                if (e.tieneTope() && e.porcentaje() >= PRESUPUESTO_AVISO) {
                    cerca.add(e);
                }
            }
            cerca.sort(Comparator.comparingDouble(PresupuestoService.EstadoPresupuesto::porcentaje).reversed());
            for (PresupuestoService.EstadoPresupuesto e : cerca) {
                lista.add(new Pendiente(Destino.PRESUPUESTOS, e.porcentaje() >= 100 ? Nivel.URGENTE : Nivel.AVISO,
                        "Presupuesto «" + e.categoria() + "» al " + Math.round(e.porcentaje()) + " %"));
            }
        } catch (RuntimeException e) {
            log.warn("No se pudieron revisar los presupuestos para Inicio", e);
        }
        // La nómina va del 1 al 15 y del 16 al fin de mes (no como las quincenas de las máquinas)
        YearMonth mes = YearMonth.from(hoy);
        boolean primera = hoy.getDayOfMonth() <= 15;
        LocalDate desde = primera ? mes.atDay(1) : mes.atDay(16);
        LocalDate hasta = primera ? mes.atDay(15) : mes.atEndOfMonth();
        long dias = ChronoUnit.DAYS.between(hoy, hasta);
        if (dias <= DIAS_AVISO_NOMINA) {
            String cuando = dias == 0 ? "hoy" : dias == 1 ? "mañana" : "en " + dias + " días";
            lista.add(new Pendiente(Destino.NOMINA, Nivel.AVISO,
                    "La quincena de nómina del " + desde.getDayOfMonth() + " al " + hasta.getDayOfMonth()
                            + " cierra " + cuando + ": revise turnos y novedades"));
        }
        return lista;
    }
}
