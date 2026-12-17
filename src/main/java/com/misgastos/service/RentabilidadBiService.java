package com.misgastos.service;

import com.misgastos.model.FilaContador;
import com.misgastos.model.Gasto;
import com.misgastos.model.Maquina;
import com.misgastos.service.TableroBiService.FilaEquipo;
import com.misgastos.service.TableroBiService.Tablero;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import org.springframework.stereotype.Service;

/**
 * Fase 6 de BI (DEC-058, REP-011), solo consulta: comparación por marca en el periodo y recuperación del valor
 * de compra de cada tragamonedas. La utilidad sale de {@link LecturaService} como en el Informe Casino.
 */
@Service
public class RentabilidadBiService {

    public static final String SIN_MARCA = "Sin marca";
    /** Días por mes para pasar el ritmo diario a meses. */
    static final double DIAS_MES = 30.4375;

    /** Tragamonedas de una marca en el periodo. medianaDia y disponibilidad son null sin datos. */
    public record GrupoMarca(String marca, int maquinas, int conLecturas, BigDecimal utilidad, BigDecimal medianaDia,
            Double disponibilidad, BigDecimal gastoDirecto) {
    }

    /**
     * Cuánto lleva recuperado una tragamonedas de su valor de compra: utilidad de sus lecturas desde la compra (o el
     * alta) menos los gastos cargados a ella; sin los gastos generales del casino. fechaRecuperada es el primer día en
     * que el neto llegó al valor; mesesRestantes es una proyección al ritmo actual, null si no se puede.
     */
    public record Recuperacion(String clave, String nombre, String marca, LocalDate desde, BigDecimal valorCompra,
            BigDecimal utilidad, BigDecimal gastoDirecto, BigDecimal neto, double porcentaje,
            LocalDate fechaRecuperada, Long mesesParaRecuperar, Double mesesRestantes) {
    }

    private final TableroBiService tableroBiService;
    private final MaquinaService maquinaService;
    private final LecturaService lecturaService;
    private final GastoService gastoService;

    public RentabilidadBiService(TableroBiService tableroBiService, MaquinaService maquinaService,
            LecturaService lecturaService, GastoService gastoService) {
        this.tableroBiService = tableroBiService;
        this.maquinaService = maquinaService;
        this.lecturaService = lecturaService;
        this.gastoService = gastoService;
    }

    private List<Maquina> todas() {
        List<Maquina> m = new ArrayList<>(maquinaService.listarActivas());
        m.addAll(maquinaService.listarBajas());
        return m;
    }

    // ==================== POR MARCA ====================

    public List<GrupoMarca> porMarca(Tablero t) {
        Map<String, Maquina> porCodigo = new HashMap<>();
        for (Maquina m : todas()) {
            porCodigo.put(String.valueOf(m.getCodigo()), m);
        }
        return agrupar(t.tragamonedas(), clave -> {
            Maquina m = porCodigo.get(clave);
            return m == null ? null : m.getMarca();
        });
    }

    public static List<GrupoMarca> agrupar(List<FilaEquipo> filas, java.util.function.Function<String, String> marcaDe) {
        Map<String, List<FilaEquipo>> grupos = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (FilaEquipo f : filas) {
            String marca = marcaDe.apply(f.clave());
            marca = marca == null || marca.isBlank() ? SIN_MARCA : marca.trim();
            grupos.computeIfAbsent(marca, k -> new ArrayList<>()).add(f);
        }
        List<GrupoMarca> r = new ArrayList<>();
        grupos.forEach((marca, lista) -> {
            BigDecimal utilidad = lista.stream().map(FilaEquipo::utilidad).reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal directo = lista.stream().map(FilaEquipo::gastoDirecto).filter(Objects::nonNull)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            int activos = lista.stream().mapToInt(FilaEquipo::diasActivo).sum();
            int fuera = lista.stream().mapToInt(FilaEquipo::diasFuera).sum();
            BigDecimal mediana = TableroBiService.mediana(
                    lista.stream().map(FilaEquipo::utilidadDia).filter(Objects::nonNull).toList());
            r.add(new GrupoMarca(marca, lista.size(), (int) lista.stream().filter(FilaEquipo::conLecturas).count(),
                    utilidad, mediana, activos <= 0 ? null : 100.0 * (activos - fuera) / activos, directo));
        });
        // Mejor marca primero; «Sin marca» y sin datos al final
        r.sort(Comparator.comparing((GrupoMarca g) -> SIN_MARCA.equals(g.marca()))
                .thenComparing(GrupoMarca::medianaDia, Comparator.nullsLast(Comparator.reverseOrder())));
        return r;
    }

    // ==================== RECUPERACIÓN DE LA COMPRA ====================

    public List<Recuperacion> recuperacion(LocalDate hoy) {
        List<Maquina> conCompra = todas().stream()
                .filter(m -> !tableroBiService.esRuleta(m))
                .filter(m -> m.getValorCompra() != null && m.getValorCompra().signum() > 0)
                .sorted(Comparator.comparing(Maquina::getCodigo)).toList();
        if (conCompra.isEmpty()) {
            return List.of();
        }
        LocalDate primera = conCompra.stream().map(RentabilidadBiService::desde).filter(Objects::nonNull)
                .min(LocalDate::compareTo).orElse(hoy);
        List<FilaContador> filas = lecturaService.filas(null, null, hoy);
        List<Gasto> gastos = primera.isAfter(hoy) ? List.of() : gastoService.listarPorPeriodo(primera, hoy);
        List<Recuperacion> r = new ArrayList<>();
        for (Maquina m : conCompra) {
            r.add(calcular(m, filas, gastos, hoy));
        }
        return r;
    }

    static LocalDate desde(Maquina m) {
        return m.getFechaCompra() != null ? m.getFechaCompra() : m.getFechaAlta();
    }

    static Recuperacion calcular(Maquina m, List<FilaContador> filas, List<Gasto> gastos, LocalDate hoy) {
        LocalDate desde = desde(m);
        BigDecimal valor = m.getValorCompra();
        // Movimientos por día: + utilidad de cada lectura con total, − gastos cargados a la máquina
        TreeMap<LocalDate, BigDecimal> movimientos = new TreeMap<>();
        BigDecimal utilidad = BigDecimal.ZERO;
        BigDecimal directo = BigDecimal.ZERO;
        for (FilaContador f : filas) {
            if (!m.getId().equals(f.lectura().getMaquina().getId()) || f.total() == null) {
                continue;
            }
            LocalDate fecha = f.lectura().getFecha();
            if ((desde != null && fecha.isBefore(desde)) || fecha.isAfter(hoy)) {
                continue;
            }
            utilidad = utilidad.add(f.total());
            movimientos.merge(fecha, f.total(), BigDecimal::add);
        }
        for (Gasto g : gastos) {
            if (g.getMaquina() == null || !m.getId().equals(g.getMaquina().getId()) || g.getValorTotal() == null) {
                continue;
            }
            if ((desde != null && g.getFecha().isBefore(desde)) || g.getFecha().isAfter(hoy)) {
                continue;
            }
            directo = directo.add(g.getValorTotal());
            movimientos.merge(g.getFecha(), g.getValorTotal().negate(), BigDecimal::add);
        }
        BigDecimal neto = utilidad.subtract(directo);
        LocalDate recuperada = null;
        BigDecimal acumulado = BigDecimal.ZERO;
        for (Map.Entry<LocalDate, BigDecimal> e : movimientos.entrySet()) {
            acumulado = acumulado.add(e.getValue());
            if (acumulado.compareTo(valor) >= 0) {
                recuperada = e.getKey();
                break;
            }
        }
        double porcentaje = neto.multiply(BigDecimal.valueOf(100)).divide(valor, 1, RoundingMode.HALF_UP).doubleValue();
        Long meses = recuperada == null || desde == null ? null : ChronoUnit.MONTHS.between(desde, recuperada);
        Double restantes = null;
        if (recuperada == null && desde != null && neto.signum() > 0) {
            long dias = ChronoUnit.DAYS.between(desde, hoy) + 1;
            if (dias > 0) {
                double porDia = neto.doubleValue() / dias;
                restantes = (valor.doubleValue() - neto.doubleValue()) / porDia / DIAS_MES;
            }
        }
        return new Recuperacion(String.valueOf(m.getCodigo()), m.getNombre() == null ? "" : m.getNombre(),
                m.getMarca() == null || m.getMarca().isBlank() ? SIN_MARCA : m.getMarca().trim(), desde, valor,
                utilidad, directo, neto, porcentaje, recuperada, meses, restantes);
    }

    /** Para pruebas: marcas por clave. */
    static Map<String, String> mapa(String... pares) {
        Map<String, String> r = new LinkedHashMap<>();
        for (int i = 0; i + 1 < pares.length; i += 2) {
            r.put(pares[i], pares[i + 1]);
        }
        return r;
    }
}
