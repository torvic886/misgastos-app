package com.misgastos.service;

import com.misgastos.model.Maquina;
import com.misgastos.model.PlanoVersion;
import com.misgastos.model.TrasladoMaquina;
import com.misgastos.model.UbicacionMaquina;
import com.misgastos.model.Zona;
import com.misgastos.repository.MaquinaRepository;
import com.misgastos.repository.PlanoVersionRepository;
import com.misgastos.repository.TrasladoMaquinaRepository;
import com.misgastos.repository.UbicacionMaquinaRepository;
import com.misgastos.repository.ZonaRepository;
import com.misgastos.model.FilaContador;
import com.misgastos.service.PlanoService.EstadoPlano;
import com.misgastos.service.PlanoService.ZonaPlano;
import com.misgastos.service.TableroBiService.Periodo;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Fase 4 de BI (DEC-055, REP-008): mapa de calor del plano, utilidad por zona y efecto de cada traslado.
 * Solo consulta. La utilidad de cada tramo entre lecturas (la misma de {@link LecturaService#filas}) se
 * atribuye a la zona donde estaba la máquina; un traslado sin lectura deja su tramo «sin ubicación
 * asignada»; antes de que la máquina estuviera en el plano se supone su primera ubicación (estimado).
 * La suma de zonas, fuera de zonas y sin ubicación es igual al Informe Casino. Los puestos de la ruleta
 * son máquinas (DEC-063) que no se ubican uno por uno: su utilidad va a la zona donde está dibujada la
 * ruleta en el plano mostrado; {@code ruleta} y {@code ruletaPorDia} son solo un resumen.
 */
@Service
public class MapaCalorService {

    /** Mínimo de días leídos después de un traslado para comparar. */
    public static final int MINIMO_DIAS_EFECTO = 7;
    /** Días a cada lado del traslado como máximo. */
    public static final int VENTANA_EFECTO = 30;

    /** Utilidad de una máquina en el periodo (toda, aunque haya cambiado de zona). */
    public record CeldaMaquina(Long maquinaId, long codigo, BigDecimal utilidad, int dias, BigDecimal porDia,
            boolean estimado) {
    }

    /** Utilidad atribuida a una zona: la de los tramos que sus máquinas pasaron en ella. */
    public record CeldaZona(String codigo, String nombre, String color, int maquinas, BigDecimal utilidad,
            int diasMaquina, BigDecimal porDia, boolean estimado) {
    }

    public record MapaCalor(Periodo periodo, EstadoPlano plano, boolean planoSupuesto, List<CeldaMaquina> maquinas,
            List<CeldaZona> zonas, BigDecimal fueraDeZonas, BigDecimal sinUbicacion, BigDecimal ruleta,
            BigDecimal ruletaPorDia, BigDecimal total, boolean hayEstimado) {
    }

    /** estado: CALCULADO, POCOS_DATOS (menos de 7 días leídos después) o SIN_LECTURAS. */
    public record EfectoTraslado(long codigo, LocalDate fecha, String zonaAntes, String zonaDespues, int dias,
            BigDecimal antesPorDia, BigDecimal despuesPorDia, BigDecimal casinoAntesPorDia,
            BigDecimal casinoDespuesPorDia, boolean conLectura, String estado) {
    }

    private final LecturaService lecturaService;
    private final PlanoService planoService;
    private final TableroBiService tableroBiService;
    private final MaquinaRepository maquinas;
    private final UbicacionMaquinaRepository ubicaciones;
    private final TrasladoMaquinaRepository traslados;
    private final ZonaRepository zonas;
    private final PlanoVersionRepository versiones;

    public MapaCalorService(LecturaService lecturaService, PlanoService planoService,
            TableroBiService tableroBiService, MaquinaRepository maquinas, UbicacionMaquinaRepository ubicaciones,
            TrasladoMaquinaRepository traslados, ZonaRepository zonas, PlanoVersionRepository versiones) {
        this.lecturaService = lecturaService;
        this.planoService = planoService;
        this.tableroBiService = tableroBiService;
        this.maquinas = maquinas;
        this.ubicaciones = ubicaciones;
        this.traslados = traslados;
        this.zonas = zonas;
        this.versiones = versiones;
    }

    // ==================== MAPA DE CALOR ====================

    /** Dónde quedó atribuido un tramo. */
    enum Destino {
        ZONA, FUERA_DE_ZONAS, SIN_UBICACION
    }

    record Atribucion(Destino destino, Long zonaId, boolean estimado) {
    }

    @Transactional(readOnly = true)
    public MapaCalor mapa(Periodo periodo) {
        LocalDate hoy = LocalDate.now();
        LocalDate fechaPlano = periodo.hasta().isAfter(hoy) ? hoy : periodo.hasta();
        Optional<EstadoPlano> plano = planoService.cargarEn(fechaPlano);
        boolean supuesto = false;
        if (plano.isEmpty()) {
            // El periodo es de antes del plano: se muestra la primera versión (estimado)
            Optional<LocalDate> primera = versiones.findAll().stream()
                    .filter(v -> PlanoVersion.OFICIAL.equals(v.getEstado())).map(PlanoVersion::getVigenteDesde)
                    .min(Comparator.naturalOrder());
            plano = primera.flatMap(planoService::cargarEn);
            supuesto = plano.isPresent();
        }

        Map<Long, Maquina> todas = new HashMap<>();
        maquinas.findAll().forEach(m -> todas.put(m.getId(), m));
        Map<Long, List<UbicacionMaquina>> lugares = lugaresPorMaquina();
        Map<Long, List<TrasladoMaquina>> movimientos = trasladosPorMaquina();
        List<FilaContador> filas = lecturaService.filas(null, null, periodo.hasta());
        Set<Long> lecturasValidas = new HashSet<>();
        filas.forEach(f -> lecturasValidas.add(f.lectura().getId()));

        Map<String, Long> idPorCodigo = new HashMap<>();
        for (Zona z : zonas.findAll()) {
            idPorCodigo.put(z.getCodigo(), z.getId());
        }
        Atribucion lugarRuleta = lugarDeLaRuleta(plano.orElse(null), idPorCodigo, supuesto);

        Map<Long, BigDecimal[]> porMaquina = new LinkedHashMap<>();
        Map<Long, Boolean> maquinaEstimada = new HashMap<>();
        Map<Long, BigDecimal> utilidadZona = new HashMap<>();
        Map<Long, Integer> diasZona = new HashMap<>();
        Map<Long, Set<Long>> maquinasZona = new HashMap<>();
        Set<Long> zonasEstimadas = new HashSet<>();
        BigDecimal fuera = BigDecimal.ZERO;
        BigDecimal sin = BigDecimal.ZERO;
        BigDecimal ruleta = BigDecimal.ZERO;
        int diasRuleta = 0;
        BigDecimal total = BigDecimal.ZERO;
        boolean hayEstimado = supuesto;

        Map<Long, FilaContador> anterior = new HashMap<>();
        for (FilaContador f : filas) {
            Long id = f.lectura().getMaquina().getId();
            FilaContador previa = anterior.put(id, f);
            LocalDate fecha = f.lectura().getFecha();
            if (f.total() == null || fecha.isBefore(periodo.desde()) || fecha.isAfter(periodo.hasta())) {
                continue;
            }
            BigDecimal utilidad = f.total();
            int dias = previa == null ? 0 : (int) ChronoUnit.DAYS.between(previa.lectura().getFecha(), fecha);
            total = total.add(utilidad);
            Maquina m = todas.get(id);
            boolean puesto = m != null && tableroBiService.esRuleta(m);
            if (puesto) {
                ruleta = ruleta.add(utilidad);
                diasRuleta = Math.max(diasRuleta, dias);
            }
            BigDecimal[] acumulado = porMaquina.computeIfAbsent(id, k -> new BigDecimal[] { BigDecimal.ZERO,
                    BigDecimal.ZERO });
            acumulado[0] = acumulado[0].add(utilidad);
            acumulado[1] = acumulado[1].add(BigDecimal.valueOf(dias));

            Atribucion a = puesto ? lugarRuleta
                    : atribuir(lugares.getOrDefault(id, List.of()), movimientos.getOrDefault(id, List.of()),
                            lecturasValidas, previa == null ? null : previa.lectura().getFecha(), fecha,
                            f.lectura().getId());
            if (a.estimado()) {
                hayEstimado = true;
                maquinaEstimada.put(id, true);
            }
            switch (a.destino()) {
                case ZONA -> {
                    utilidadZona.merge(a.zonaId(), utilidad, BigDecimal::add);
                    diasZona.merge(a.zonaId(), dias, Integer::sum);
                    maquinasZona.computeIfAbsent(a.zonaId(), k -> new HashSet<>()).add(id);
                    if (a.estimado()) {
                        zonasEstimadas.add(a.zonaId());
                    }
                }
                case FUERA_DE_ZONAS -> fuera = fuera.add(utilidad);
                default -> sin = sin.add(utilidad);
            }
        }

        List<CeldaMaquina> celdas = new ArrayList<>();
        for (Map.Entry<Long, BigDecimal[]> e : porMaquina.entrySet()) {
            Maquina m = todas.get(e.getKey());
            int dias = e.getValue()[1].intValue();
            celdas.add(new CeldaMaquina(e.getKey(), m == null ? 0 : m.getCodigo(), e.getValue()[0], dias,
                    porDia(e.getValue()[0], dias), maquinaEstimada.getOrDefault(e.getKey(), false)));
        }

        List<CeldaZona> celdasZona = new ArrayList<>();
        Set<Long> mostradas = new HashSet<>();
        for (ZonaPlano z : plano.map(EstadoPlano::zonas).orElse(List.of())) {
            Long zid = idPorCodigo.get(z.codigo());
            mostradas.add(zid);
            celdasZona.add(celdaZona(zid, z.codigo(), z.nombre(), z.color(), utilidadZona, diasZona, maquinasZona,
                    zonasEstimadas));
        }
        // Zonas que ya no están en el plano pero recibieron utilidad en el periodo
        for (Zona z : zonas.findAll()) {
            if (!mostradas.contains(z.getId()) && utilidadZona.containsKey(z.getId())) {
                celdasZona.add(celdaZona(z.getId(), z.getCodigo(), z.getNombre() + " (ya no está)", z.getColor(),
                        utilidadZona, diasZona, maquinasZona, zonasEstimadas));
            }
        }
        return new MapaCalor(periodo, plano.orElse(null), supuesto, celdas, celdasZona, fuera, sin, ruleta,
                porDia(ruleta, diasRuleta), total, hayEstimado);
    }

    /**
     * Código de la zona donde está dibujada la ruleta (la primera, por código, que contiene su centro), o
     * null si no hay ruleta o queda fuera de las zonas.
     */
    public static String zonaDeLaRuleta(EstadoPlano plano) {
        if (plano == null) {
            return null;
        }
        PlanoService.ElementoPlano r = plano.elementos().stream().filter(e -> "RULETA".equals(e.tipo()))
                .findFirst().orElse(null);
        if (r == null || r.vertices().isEmpty()) {
            return null;
        }
        GeometriaPlano.Vertice c = GeometriaPlano.centro(r.vertices());
        return plano.zonas().stream().sorted(Comparator.comparing(ZonaPlano::codigo))
                .filter(z -> GeometriaPlano.contiene(z.vertices(), c.x(), c.y())).map(ZonaPlano::codigo)
                .findFirst().orElse(null);
    }

    /** Destino de los tramos de los puestos de la ruleta: la zona donde está la ruleta en el plano mostrado. */
    static Atribucion lugarDeLaRuleta(EstadoPlano plano, Map<String, Long> idPorCodigo, boolean supuesto) {
        if (plano == null || plano.elementos().stream().noneMatch(e -> "RULETA".equals(e.tipo()))) {
            return new Atribucion(Destino.SIN_UBICACION, null, false);
        }
        String codigo = zonaDeLaRuleta(plano);
        Long zid = codigo == null ? null : idPorCodigo.get(codigo);
        return zid == null ? new Atribucion(Destino.FUERA_DE_ZONAS, null, supuesto)
                : new Atribucion(Destino.ZONA, zid, supuesto);
    }

    private static CeldaZona celdaZona(Long zid, String codigo, String nombre, String color,
            Map<Long, BigDecimal> utilidad, Map<Long, Integer> dias, Map<Long, Set<Long>> maquinasZona,
            Set<Long> estimadas) {
        BigDecimal u = utilidad.getOrDefault(zid, BigDecimal.ZERO);
        int d = dias.getOrDefault(zid, 0);
        return new CeldaZona(codigo, nombre, color, maquinasZona.getOrDefault(zid, Set.of()).size(), u, d,
                porDia(u, d), estimadas.contains(zid));
    }

    /**
     * Zona del tramo (previa, fecha] que termina en la lectura lecturaId. Un traslado sin lectura dentro
     * del tramo lo deja sin ubicación asignada; uno ligado a esta lectura la deja en la zona de antes;
     * si no, cuenta la ubicación vigente en la fecha; antes de la primera ubicación se supone esa
     * (estimado).
     */
    static Atribucion atribuir(List<UbicacionMaquina> lugares, List<TrasladoMaquina> movimientos,
            Set<Long> lecturasValidas, LocalDate previa, LocalDate fecha, Long lecturaId) {
        for (TrasladoMaquina t : movimientos) {
            boolean ligado = t.getLecturaId() != null && lecturasValidas.contains(t.getLecturaId());
            if (!ligado && previa != null && t.getFecha().isAfter(previa) && !t.getFecha().isAfter(fecha)) {
                return new Atribucion(Destino.SIN_UBICACION, null, false);
            }
        }
        for (TrasladoMaquina t : movimientos) {
            if (lecturaId != null && lecturaId.equals(t.getLecturaId())) {
                return destino(t.getZonaAntesId(), false);
            }
        }
        if (lugares.isEmpty()) {
            return new Atribucion(Destino.SIN_UBICACION, null, false);
        }
        UbicacionMaquina primera = lugares.get(0);
        UbicacionMaquina vigente = null;
        for (UbicacionMaquina u : lugares) {
            if (!u.getVigenteDesde().isAfter(fecha) && (u.getVigenteHasta() == null
                    || !u.getVigenteHasta().isBefore(fecha))) {
                vigente = u; // la más reciente que cubre la fecha
            }
        }
        if (vigente == null) {
            if (fecha.isBefore(primera.getVigenteDesde())) {
                return destino(primera.getZonaId(), true);
            }
            return new Atribucion(Destino.SIN_UBICACION, null, false); // ya no estaba en el plano
        }
        boolean estimado = vigente == primera && previa != null && previa.isBefore(primera.getVigenteDesde());
        return destino(vigente.getZonaId(), estimado);
    }

    private static Atribucion destino(Long zonaId, boolean estimado) {
        return zonaId == null ? new Atribucion(Destino.FUERA_DE_ZONAS, null, estimado)
                : new Atribucion(Destino.ZONA, zonaId, estimado);
    }

    private Map<Long, List<UbicacionMaquina>> lugaresPorMaquina() {
        Map<Long, List<UbicacionMaquina>> r = new HashMap<>();
        ubicaciones.findAll().stream()
                .sorted(Comparator.comparing(UbicacionMaquina::getVigenteDesde).thenComparing(UbicacionMaquina::getId))
                .forEach(u -> r.computeIfAbsent(u.getMaquinaId(), k -> new ArrayList<>()).add(u));
        return r;
    }

    private Map<Long, List<TrasladoMaquina>> trasladosPorMaquina() {
        Map<Long, List<TrasladoMaquina>> r = new HashMap<>();
        traslados.findAll().stream()
                .sorted(Comparator.comparing(TrasladoMaquina::getFecha).thenComparing(TrasladoMaquina::getId))
                .forEach(t -> r.computeIfAbsent(t.getMaquinaId(), k -> new ArrayList<>()).add(t));
        return r;
    }

    // ==================== EFECTO DE LOS TRASLADOS ====================

    /**
     * Cada traslado, del más reciente al más antiguo: utilidad por día de la máquina en los mismos días
     * antes y después (hasta 30 a cada lado, sin pasar de hoy) y la del casino en esos mismos días.
     */
    @Transactional(readOnly = true)
    public List<EfectoTraslado> efectos() {
        LocalDate hoy = LocalDate.now();
        List<TrasladoMaquina> lista = traslados.findAll().stream()
                .sorted(Comparator.comparing(TrasladoMaquina::getFecha).thenComparing(TrasladoMaquina::getId)
                        .reversed())
                .toList();
        if (lista.isEmpty()) {
            return List.of();
        }
        Map<Long, String> codigoZona = new HashMap<>();
        zonas.findAll().forEach(z -> codigoZona.put(z.getId(), z.getCodigo()));
        Map<Long, Maquina> todas = new HashMap<>();
        maquinas.findAll().forEach(m -> todas.put(m.getId(), m));
        List<FilaContador> filas = lecturaService.filas(null, null, hoy);

        List<EfectoTraslado> r = new ArrayList<>();
        for (TrasladoMaquina t : lista) {
            int dias = (int) Math.min(VENTANA_EFECTO, ChronoUnit.DAYS.between(t.getFecha(), hoy));
            Maquina m = todas.get(t.getMaquinaId());
            long codigo = m == null ? 0 : m.getCodigo();
            String antes = t.getZonaAntesId() == null ? "Sin zona" : "Zona " + codigoZona.get(t.getZonaAntesId());
            String despues = t.getZonaDespuesId() == null ? "Sin zona"
                    : "Zona " + codigoZona.get(t.getZonaDespuesId());
            LocalDate desdeAntes = t.getFecha().minusDays(dias - 1L);
            Map<Long, TableroBiService.Medida> medAntes = TableroBiService.medir(filas, desdeAntes, t.getFecha());
            Map<Long, TableroBiService.Medida> medDespues = TableroBiService.medir(filas, t.getFecha().plusDays(1),
                    t.getFecha().plusDays(dias));
            TableroBiService.Medida a = medAntes.getOrDefault(t.getMaquinaId(), TableroBiService.Medida.VACIA);
            TableroBiService.Medida d = medDespues.getOrDefault(t.getMaquinaId(), TableroBiService.Medida.VACIA);
            String estado = d.diasLeidos() < MINIMO_DIAS_EFECTO || dias < MINIMO_DIAS_EFECTO ? "POCOS_DATOS"
                    : a.diasLeidos() == 0 ? "SIN_LECTURAS" : "CALCULADO";
            r.add(new EfectoTraslado(codigo, t.getFecha(), antes, despues, dias,
                    porDia(a.utilidad(), a.diasLeidos()), porDia(d.utilidad(), d.diasLeidos()),
                    casinoPorDia(medAntes, todas), casinoPorDia(medDespues, todas), t.getLecturaId() != null, estado));
        }
        return r;
    }

    /** Utilidad por día-máquina del casino en esos días (cada puesto de la ruleta como máquina, DEC-063). */
    private BigDecimal casinoPorDia(Map<Long, TableroBiService.Medida> medidas, Map<Long, Maquina> todas) {
        BigDecimal u = BigDecimal.ZERO;
        int d = 0;
        for (Map.Entry<Long, TableroBiService.Medida> e : medidas.entrySet()) {
            u = u.add(e.getValue().utilidad());
            d += e.getValue().diasLeidos();
        }
        return porDia(u, d);
    }

    // ==================== ESCALA DE COLOR (DEC-064) ====================

    /**
     * Mínimo, mediana y máximo de la utilidad por día. La mediana es la de las máquinas (si no hay ninguna con
     * datos, la de las zonas); mínimo y máximo cubren también las zonas, que usan la misma escala.
     */
    public static double[] escala(MapaCalor m) {
        List<BigDecimal> maquinasDia = m.maquinas().stream().map(CeldaMaquina::porDia).filter(v -> v != null).toList();
        List<BigDecimal> zonasDia = m.zonas().stream().map(CeldaZona::porDia).filter(v -> v != null).toList();
        List<BigDecimal> todos = new ArrayList<>(maquinasDia);
        todos.addAll(zonasDia);
        if (todos.isEmpty()) {
            return new double[] { 0, 0, 0 };
        }
        double min = todos.stream().mapToDouble(BigDecimal::doubleValue).min().orElse(0);
        double max = todos.stream().mapToDouble(BigDecimal::doubleValue).max().orElse(0);
        BigDecimal med = TableroBiService.mediana(maquinasDia.isEmpty() ? zonasDia : maquinasDia);
        return new double[] { min, med == null ? (min + max) / 2 : med.doubleValue(), max };
    }

    /**
     * Posición en la escala, de 0 a 1: la mitad baja va del mínimo a la mediana y la alta de la mediana al
     * máximo, así la mediana siempre cae en el color del medio (0,5).
     */
    public static double posicion(double valor, double[] escala) {
        double min = escala[0];
        double med = escala[1];
        double max = escala[2];
        if (valor <= med) {
            return med <= min ? 0.5 : 0.5 * Math.max(0, (valor - min) / (med - min));
        }
        return max <= med ? 0.5 : 0.5 + 0.5 * Math.min(1, (valor - med) / (max - med));
    }

    /** Color (rojo, verde y azul de 0 a 255) para una posición de 0 a 1, con la paleta vigente (DEC-065). */
    public static int[] color(double posicion) {
        return color(posicion, PaletaMapaCalor.actual());
    }

    /** Color para una posición de 0 a 1 con los colores dados (baja, media en 0,5 y alta). */
    public static int[] color(double posicion, String[] colores) {
        double x = Math.max(0, Math.min(1, posicion)) * (colores.length - 1);
        int i = Math.min(colores.length - 2, (int) Math.floor(x));
        double f = x - i;
        int[] a = rgb(colores[i]);
        int[] b = rgb(colores[i + 1]);
        return new int[] { (int) Math.round(a[0] + (b[0] - a[0]) * f), (int) Math.round(a[1] + (b[1] - a[1]) * f),
                (int) Math.round(a[2] + (b[2] - a[2]) * f) };
    }

    /** true si sobre ese fondo el texto se lee mejor oscuro (fondos claros). */
    public static boolean textoOscuro(int[] fondo) {
        double luz = (0.299 * fondo[0] + 0.587 * fondo[1] + 0.114 * fondo[2]) / 255;
        return luz > 0.6;
    }

    static int[] rgb(String hex) {
        int v = Integer.parseInt(hex.substring(1), 16);
        return new int[] { (v >> 16) & 0xFF, (v >> 8) & 0xFF, v & 0xFF };
    }

    static BigDecimal porDia(BigDecimal utilidad, int dias) {
        return dias <= 0 ? null : utilidad.divide(BigDecimal.valueOf(dias), 0, RoundingMode.HALF_UP);
    }
}
