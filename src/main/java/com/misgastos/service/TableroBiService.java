package com.misgastos.service;

import com.misgastos.model.FilaContador;
import com.misgastos.model.Gasto;
import com.misgastos.model.Maquina;
import com.misgastos.service.EstadisticasService.Punto;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.TextStyle;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Inteligencia de negocios, fase 1 (tableros). Solo consulta: no guarda nada ni cambia la base.
 *
 * <p>La utilidad sale de {@link LecturaService#filas}: el mismo total por lectura que muestran
 * Contadores y el Informe Casino (CON-004). Aquí solo se suma por máquina y periodo y se cuentan los
 * días que cubre cada tramo entre dos lecturas, para comparar máquinas por día de operación.
 *
 * <p>La ruleta (decisión A del propietario, 2026-12-16) son las máquinas cuyos códigos dice
 * {@code misgastos.bi.ruleta.codigos}: se suman en una sola línea, cuentan en los totales y quedan
 * fuera del ranking de tragamonedas.
 *
 * <p>Costos (decisión C): los gastos del periodo se reparten como estimado, en partes iguales por día
 * activo de cada equipo; la ruleta cuenta como un solo equipo. Desde la fase 6 (DEC-058, REP-011): un gasto
 * cargado a una máquina va entero a ella (a la ruleta si es uno de sus puestos) y solo el resto se reparte;
 * los días fuera de servicio no cuentan como activos.
 */
@Service
public class TableroBiService {

    private static final Logger log = LoggerFactory.getLogger(TableroBiService.class);
    private static final Locale ES = new Locale("es", "CO");

    /** Quincenas que muestra la tendencia. */
    public static final int QUINCENAS_TENDENCIA = 12;
    /** Quincenas con lecturas (unos 3 meses) para mostrar la tendencia de una máquina. */
    public static final int MINIMO_TENDENCIA = 6;

    public enum TipoPeriodo { MES, QUINCENA }

    /**
     * Mes completo o quincena. La primera quincena va del 1 al 16 porque la lectura del corte se toma
     * el día 16 (CON-005); la segunda, del 17 al fin de mes.
     */
    public record Periodo(TipoPeriodo tipo, YearMonth mes, int quincena) {

        public static Periodo mes(YearMonth mes) {
            return new Periodo(TipoPeriodo.MES, mes, 0);
        }

        public static Periodo quincena(YearMonth mes, int quincena) {
            if (quincena != 1 && quincena != 2) {
                throw new IllegalArgumentException("La quincena es 1 o 2");
            }
            return new Periodo(TipoPeriodo.QUINCENA, mes, quincena);
        }

        /** La quincena a la que pertenece una fecha. */
        public static Periodo quincenaDe(LocalDate fecha) {
            return quincena(YearMonth.from(fecha), fecha.getDayOfMonth() <= 16 ? 1 : 2);
        }

        public LocalDate desde() {
            return tipo == TipoPeriodo.QUINCENA && quincena == 2 ? mes.atDay(17) : mes.atDay(1);
        }

        public LocalDate hasta() {
            return tipo == TipoPeriodo.QUINCENA && quincena == 1 ? mes.atDay(16) : mes.atEndOfMonth();
        }

        public Periodo anterior() {
            if (tipo == TipoPeriodo.MES) {
                return mes(mes.minusMonths(1));
            }
            return quincena == 2 ? quincena(mes, 1) : quincena(mes.minusMonths(1), 2);
        }

        public String etiqueta() {
            String nombre = mes.getMonth().getDisplayName(TextStyle.FULL, ES);
            String mesTexto = Character.toUpperCase(nombre.charAt(0)) + nombre.substring(1) + " " + mes.getYear();
            if (tipo == TipoPeriodo.MES) {
                return mesTexto;
            }
            return (quincena == 1 ? "1–16 " : "17–" + mes.lengthOfMonth() + " ") + mesTexto;
        }

        /** «16/12/2026» para los textos de alertas. */
        public static String fechaCorta(LocalDate fecha) {
            return String.format("%02d/%02d/%d", fecha.getDayOfMonth(), fecha.getMonthValue(), fecha.getYear());
        }

        /** «Q1 dic» para el eje de la tendencia. */
        public String etiquetaCorta() {
            String m = mes.getMonth().getDisplayName(TextStyle.SHORT, ES).replace(".", "");
            return (tipo == TipoPeriodo.MES ? "" : "Q" + quincena + " ") + m + " " + (mes.getYear() % 100);
        }
    }

    /**
     * Una tragamonedas o la ruleta completa en el periodo. utilidadDia es null si no hubo tramos con
     * total (sin lecturas que comparar). Gasto y resultado son estimados por reparto.
     */
    public record FilaEquipo(String clave, String nombre, String juego, BigDecimal denominacion,
            boolean ruleta, boolean activa, boolean conLecturas, BigDecimal utilidad, int diasLeidos,
            BigDecimal utilidadDia, int diasActivo, BigDecimal gastoEstimado, BigDecimal resultadoEstimado,
            BigDecimal utilidadAnterior, BigDecimal utilidadDiaAnterior, int diasFuera, BigDecimal gastoDirecto) {

        /** Porcentaje de días activos en servicio (0 a 100); null sin días activos. */
        public Double disponibilidad() {
            return diasActivo <= 0 ? null : 100.0 * (diasActivo - diasFuera) / diasActivo;
        }
    }

    /** Un puesto de la ruleta, para su ficha. */
    public record PuestoRuleta(long codigo, String nombre, boolean conLecturas, BigDecimal utilidad,
            int diasLeidos) {
    }

    public record Tablero(Periodo periodo, BigDecimal utilidadTotal, BigDecimal utilidadAnterior,
            BigDecimal utilidadTragamonedas, BigDecimal utilidadRuleta, BigDecimal gastos,
            BigDecimal resultadoEstimado, List<FilaEquipo> tragamonedas, FilaEquipo ruleta,
            List<PuestoRuleta> puestosRuleta, int tragamonedasSinLecturas, BigDecimal medianaDia,
            String conclusion) {
    }

    /** Serie de una máquina o de la ruleta. suficiente = al menos {@link #MINIMO_TENDENCIA} quincenas con datos. */
    public record SerieEquipo(String clave, String nombre, List<Punto> puntos, int quincenasConDatos,
            boolean suficiente) {
    }

    public record Tendencias(List<Punto> casino, List<SerieEquipo> equipos) {
    }

    /** Lo medido de una máquina (o de la ruleta completa) en un periodo. */
    public record Medida(BigDecimal utilidad, int diasLeidos, boolean conLecturas) {
        static final Medida VACIA = new Medida(BigDecimal.ZERO, 0, false);
    }

    private final LecturaService lecturaService;
    private final MaquinaService maquinaService;
    private final GastoService gastoService;
    private final Set<Long> codigosRuleta;

    private FueraServicioService fueraServicio;

    /** Opcional: sin él (pruebas viejas) no hay días fuera de servicio. */
    @Autowired(required = false)
    public void setFueraServicio(FueraServicioService fueraServicio) {
        this.fueraServicio = fueraServicio;
    }

    /** Días fuera de servicio por máquina en el periodo; un periodo abierto llega al final del periodo. */
    public Map<Long, Integer> diasFuera(Periodo p) {
        return fueraServicio == null ? Map.of() : fueraServicio.diasFuera(p.desde(), p.hasta(), p.hasta());
    }

    /** Claves de los equipos (código o «Ruleta») que estuvieron fuera de servicio algún día del periodo. */
    public Set<String> fueraDeServicio(Periodo p) {
        Map<Long, Integer> dias = diasFuera(p);
        Set<String> claves = new java.util.HashSet<>();
        if (dias.isEmpty()) {
            return claves;
        }
        List<Maquina> maquinas = new ArrayList<>(maquinaService.listarActivas());
        maquinas.addAll(maquinaService.listarBajas());
        for (Maquina m : maquinas) {
            if (dias.getOrDefault(m.getId(), 0) > 0) {
                claves.add(esRuleta(m) ? "Ruleta" : String.valueOf(m.getCodigo()));
            }
        }
        return claves;
    }

    @Autowired
    public TableroBiService(LecturaService lecturaService, MaquinaService maquinaService,
            GastoService gastoService, @Value("${misgastos.bi.ruleta.codigos:}") String codigosRuleta) {
        this.lecturaService = lecturaService;
        this.maquinaService = maquinaService;
        this.gastoService = gastoService;
        this.codigosRuleta = leerCodigos(codigosRuleta);
    }

    static Set<Long> leerCodigos(String texto) {
        Set<Long> codigos = new LinkedHashSet<>();
        if (texto == null) {
            return codigos;
        }
        for (String parte : texto.split(",")) {
            String p = parte.trim();
            if (!p.isEmpty()) {
                try {
                    codigos.add(Long.parseLong(p));
                } catch (NumberFormatException e) {
                    log.warn("Código de ruleta no válido en la configuración: '{}'", p);
                }
            }
        }
        return codigos;
    }

    public boolean esRuleta(Maquina m) {
        return m.getCodigo() != null && codigosRuleta.contains(m.getCodigo());
    }

    // ==================== TABLERO ====================

    public Tablero tablero(Periodo periodo) {
        Periodo anterior = periodo.anterior();
        List<FilaContador> filas = lecturaService.filas(null, null, periodo.hasta());
        Map<Long, Medida> actual = medir(filas, periodo.desde(), periodo.hasta());
        Map<Long, Medida> previo = medir(filas, anterior.desde(), anterior.hasta());

        List<Maquina> maquinas = new ArrayList<>(maquinaService.listarActivas());
        maquinas.addAll(maquinaService.listarBajas());
        maquinas.sort(Comparator.comparing(Maquina::getCodigo));

        List<Gasto> listaGastos = gastoService.listarPorPeriodo(periodo.desde(), periodo.hasta());
        BigDecimal gastos = sumarGastos(listaGastos);
        Map<Long, BigDecimal> directos = gastosDirectos(listaGastos);
        Map<Long, Integer> fuera = diasFuera(periodo);

        List<Maquina> slots = new ArrayList<>();
        List<Maquina> puestos = new ArrayList<>();
        for (Maquina m : maquinas) {
            Medida med = actual.getOrDefault(m.getId(), Medida.VACIA);
            // Igual que el Informe Casino: las de baja solo cuentan si tuvieron lecturas en el periodo
            // (o un gasto cargado a ella, para que el gasto no se pierda)
            boolean cuenta = m.isActiva() || med.conLecturas() || diasActivo(m, periodo) > 0
                    || directos.containsKey(m.getId());
            if (!cuenta) {
                continue;
            }
            (esRuleta(m) ? puestos : slots).add(m);
        }

        // Días activos en servicio por equipo para repartir los gastos generales (la ruleta es un solo equipo,
        // fuera de servicio solo los días en que lo están todos sus puestos: se toma el menor)
        List<Integer> dias = new ArrayList<>();
        List<Integer> diasFueraEquipo = new ArrayList<>();
        BigDecimal totalDirecto = BigDecimal.ZERO;
        List<BigDecimal> directoEquipo = new ArrayList<>();
        for (Maquina m : slots) {
            int activo = diasActivo(m, periodo);
            int f = Math.min(activo, fuera.getOrDefault(m.getId(), 0));
            dias.add(activo - f);
            diasFueraEquipo.add(f);
            BigDecimal d = directos.getOrDefault(m.getId(), BigDecimal.ZERO);
            directoEquipo.add(d);
            totalDirecto = totalDirecto.add(d);
        }
        int diasRuleta = puestos.stream().mapToInt(m -> diasActivo(m, periodo)).max().orElse(0);
        if (!puestos.isEmpty()) {
            int f = Math.min(diasRuleta, puestos.stream().mapToInt(m -> fuera.getOrDefault(m.getId(), 0)).min().orElse(0));
            dias.add(diasRuleta - f);
            diasFueraEquipo.add(f);
            BigDecimal d = puestos.stream().map(m -> directos.getOrDefault(m.getId(), BigDecimal.ZERO))
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            directoEquipo.add(d);
            totalDirecto = totalDirecto.add(d);
        }
        List<BigDecimal> reparto = repartir(gastos.subtract(totalDirecto), dias);
        for (int i = 0; i < reparto.size(); i++) {
            reparto.set(i, reparto.get(i).add(directoEquipo.get(i)));
        }

        List<FilaEquipo> filasSlots = new ArrayList<>();
        BigDecimal totalSlots = BigDecimal.ZERO;
        int sinLecturas = 0;
        for (int i = 0; i < slots.size(); i++) {
            Maquina m = slots.get(i);
            Medida med = actual.getOrDefault(m.getId(), Medida.VACIA);
            Medida ant = previo.getOrDefault(m.getId(), Medida.VACIA);
            BigDecimal gasto = reparto.get(i);
            filasSlots.add(new FilaEquipo(String.valueOf(m.getCodigo()), texto(m.getNombre()), texto(m.getJuego()),
                    m.getDenominacion(), false, m.isActiva(), med.conLecturas(), med.utilidad(), med.diasLeidos(),
                    porDia(med), dias.get(i) + diasFueraEquipo.get(i), gasto, med.utilidad().subtract(gasto),
                    ant.utilidad(), porDia(ant), diasFueraEquipo.get(i), directoEquipo.get(i)));
            totalSlots = totalSlots.add(med.utilidad());
            if (!med.conLecturas()) {
                sinLecturas++;
            }
        }
        filasSlots.sort(Comparator.comparing(FilaEquipo::utilidadDia,
                Comparator.nullsLast(Comparator.reverseOrder())));

        FilaEquipo ruleta = null;
        List<PuestoRuleta> fichaRuleta = new ArrayList<>();
        BigDecimal totalRuleta = BigDecimal.ZERO;
        if (!puestos.isEmpty()) {
            BigDecimal utilAnt = BigDecimal.ZERO;
            int leidos = 0;
            int leidosAnt = 0;
            boolean con = false;
            boolean activa = false;
            for (Maquina m : puestos) {
                Medida med = actual.getOrDefault(m.getId(), Medida.VACIA);
                Medida ant = previo.getOrDefault(m.getId(), Medida.VACIA);
                fichaRuleta.add(new PuestoRuleta(m.getCodigo(), texto(m.getNombre()), med.conLecturas(),
                        med.utilidad(), med.diasLeidos()));
                totalRuleta = totalRuleta.add(med.utilidad());
                utilAnt = utilAnt.add(ant.utilidad());
                leidos = Math.max(leidos, med.diasLeidos());
                leidosAnt = Math.max(leidosAnt, ant.diasLeidos());
                con |= med.conLecturas();
                activa |= m.isActiva();
            }
            BigDecimal gasto = reparto.get(reparto.size() - 1);
            ruleta = new FilaEquipo("Ruleta", puestos.size() + " puestos", "", null, true, activa, con, totalRuleta,
                    leidos, porDia(new Medida(totalRuleta, leidos, con)), diasRuleta, gasto,
                    totalRuleta.subtract(gasto), utilAnt, porDia(new Medida(utilAnt, leidosAnt, leidosAnt > 0)),
                    diasFueraEquipo.get(diasFueraEquipo.size() - 1), directoEquipo.get(directoEquipo.size() - 1));
        }

        BigDecimal total = totalSlots.add(totalRuleta);
        BigDecimal totalAnterior = previo.values().stream().map(Medida::utilidad).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal mediana = mediana(filasSlots.stream().map(FilaEquipo::utilidadDia).filter(Objects::nonNull).toList());

        Tablero t = new Tablero(periodo, total, totalAnterior, totalSlots, totalRuleta, gastos, total.subtract(gastos),
                filasSlots, ruleta, fichaRuleta, sinLecturas, mediana, null);
        log.debug("Tablero BI {}: utilidad={} ({} tragamonedas, ruleta={}) gastos={}", periodo.etiqueta(), total,
                filasSlots.size(), totalRuleta, gastos);
        return new Tablero(t.periodo(), t.utilidadTotal(), t.utilidadAnterior(), t.utilidadTragamonedas(),
                t.utilidadRuleta(), t.gastos(), t.resultadoEstimado(), t.tragamonedas(), t.ruleta(),
                t.puestosRuleta(), t.tragamonedasSinLecturas(), t.medianaDia(), conclusion(t));
    }

    // ==================== TENDENCIAS ====================

    /** Las últimas {@link #QUINCENAS_TENDENCIA} quincenas hasta la del periodo elegido. */
    public Tendencias tendencias(Periodo hasta) {
        Periodo ultima = hasta.tipo() == TipoPeriodo.QUINCENA ? hasta : Periodo.quincena(hasta.mes(), 2);
        List<Periodo> quincenas = new ArrayList<>();
        Periodo p = ultima;
        for (int i = 0; i < QUINCENAS_TENDENCIA; i++) {
            quincenas.add(p);
            p = p.anterior();
        }
        Collections.reverse(quincenas);

        List<FilaContador> filas = lecturaService.filas(null, null, ultima.hasta());
        List<Map<Long, Medida>> medidas = new ArrayList<>();
        for (Periodo q : quincenas) {
            medidas.add(medir(filas, q.desde(), q.hasta()));
        }

        List<Maquina> maquinas = new ArrayList<>(maquinaService.listarActivas());
        maquinas.addAll(maquinaService.listarBajas());
        maquinas.sort(Comparator.comparing(Maquina::getCodigo));

        List<Punto> casino = new ArrayList<>();
        for (int i = 0; i < quincenas.size(); i++) {
            BigDecimal suma = medidas.get(i).values().stream().map(Medida::utilidad)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            casino.add(new Punto(quincenas.get(i).etiquetaCorta(), suma.longValue()));
        }

        List<SerieEquipo> series = new ArrayList<>();
        List<Maquina> puestos = new ArrayList<>();
        for (Maquina m : maquinas) {
            if (esRuleta(m)) {
                puestos.add(m);
                continue;
            }
            if (!m.isActiva() && medidas.stream().noneMatch(x -> x.containsKey(m.getId()))) {
                continue;
            }
            series.add(serie(String.valueOf(m.getCodigo()),
                    m.getCodigo() + (texto(m.getNombre()).isEmpty() ? "" : " · " + m.getNombre()),
                    quincenas, medidas, List.of(m)));
        }
        if (!puestos.isEmpty()) {
            series.add(0, serie("Ruleta", "Ruleta (" + puestos.size() + " puestos)", quincenas, medidas, puestos));
        }
        return new Tendencias(casino, series);
    }

    private static SerieEquipo serie(String clave, String nombre, List<Periodo> quincenas,
            List<Map<Long, Medida>> medidas, List<Maquina> maquinas) {
        List<Punto> puntos = new ArrayList<>();
        int conDatos = 0;
        for (int i = 0; i < quincenas.size(); i++) {
            BigDecimal suma = BigDecimal.ZERO;
            boolean hay = false;
            for (Maquina m : maquinas) {
                Medida med = medidas.get(i).get(m.getId());
                if (med != null && med.diasLeidos() > 0) {
                    suma = suma.add(med.utilidad());
                    hay = true;
                }
            }
            if (hay) {
                conDatos++;
                puntos.add(new Punto(quincenas.get(i).etiquetaCorta(), suma.longValue()));
            }
        }
        return new SerieEquipo(clave, nombre, puntos, conDatos, conDatos >= MINIMO_TENDENCIA);
    }

    // ==================== HISTORIA POR QUINCENAS ====================

    /**
     * Un equipo (tragamonedas o la ruleta completa) con su medida en cada quincena de la historia;
     * null donde no tuvo lecturas.
     */
    public record HistoriaEquipo(String clave, String nombre, String juego, boolean ruleta, boolean activa,
            List<Medida> porQuincena) {
    }

    public record Historia(List<Periodo> quincenas, List<HistoriaEquipo> equipos) {
    }

    /**
     * Las {@code n} quincenas que terminan en {@code ultima}, con la medida de cada tragamonedas
     * (activas, y de baja si tuvieron lecturas en la ventana) y de la ruleta como un solo equipo:
     * utilidad sumada, días leídos los del puesto con más días. Ruleta primero.
     */
    public Historia historia(Periodo ultima, int n) {
        Periodo q = ultima.tipo() == TipoPeriodo.QUINCENA ? ultima : Periodo.quincena(ultima.mes(), 2);
        List<Periodo> quincenas = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            quincenas.add(q);
            q = q.anterior();
        }
        Collections.reverse(quincenas);
        List<FilaContador> filas = lecturaService.filas(null, null, quincenas.get(n - 1).hasta());
        List<Map<Long, Medida>> medidas = new ArrayList<>();
        for (Periodo p : quincenas) {
            medidas.add(medir(filas, p.desde(), p.hasta()));
        }
        List<Maquina> maquinas = new ArrayList<>(maquinaService.listarActivas());
        maquinas.addAll(maquinaService.listarBajas());
        maquinas.sort(Comparator.comparing(Maquina::getCodigo));

        List<HistoriaEquipo> equipos = new ArrayList<>();
        List<Maquina> puestos = new ArrayList<>();
        for (Maquina m : maquinas) {
            if (esRuleta(m)) {
                puestos.add(m);
                continue;
            }
            List<Medida> fila = new ArrayList<>();
            boolean alguna = false;
            for (Map<Long, Medida> porMaquina : medidas) {
                Medida med = porMaquina.get(m.getId());
                fila.add(med);
                alguna |= med != null;
            }
            if (m.isActiva() || alguna) {
                equipos.add(new HistoriaEquipo(String.valueOf(m.getCodigo()), texto(m.getNombre()),
                        texto(m.getJuego()), false, m.isActiva(), fila));
            }
        }
        if (!puestos.isEmpty()) {
            List<Medida> fila = new ArrayList<>();
            for (Map<Long, Medida> porMaquina : medidas) {
                BigDecimal suma = BigDecimal.ZERO;
                int dias = 0;
                boolean con = false;
                for (Maquina m : puestos) {
                    Medida med = porMaquina.get(m.getId());
                    if (med != null) {
                        suma = suma.add(med.utilidad());
                        dias = Math.max(dias, med.diasLeidos());
                        con |= med.conLecturas();
                    }
                }
                fila.add(con ? new Medida(suma, dias, true) : null);
            }
            boolean activa = puestos.stream().anyMatch(Maquina::isActiva);
            equipos.add(0, new HistoriaEquipo("Ruleta", "Ruleta (" + puestos.size() + " puestos)", "", true,
                    activa, fila));
        }
        return new Historia(quincenas, equipos);
    }

    // ==================== CÁLCULO ====================

    /**
     * Suma por máquina los totales de las lecturas fechadas en el rango, como LecturaService.utilidad, y
     * los días de cada tramo con total (desde la lectura válida anterior). filas: las de
     * {@link LecturaService#filas} desde el principio, en su orden (por máquina, fecha e ID).
     */
    static Map<Long, Medida> medir(List<FilaContador> filas, LocalDate desde, LocalDate hasta) {
        Map<Long, Medida> resultado = new HashMap<>();
        Map<Long, LocalDate> anterior = new HashMap<>();
        for (FilaContador f : filas) {
            Long id = f.lectura().getMaquina().getId();
            LocalDate fecha = f.lectura().getFecha();
            LocalDate previa = anterior.put(id, fecha);
            if (fecha.isBefore(desde) || fecha.isAfter(hasta)) {
                continue;
            }
            Medida m = resultado.getOrDefault(id, Medida.VACIA);
            BigDecimal utilidad = m.utilidad();
            int dias = m.diasLeidos();
            if (f.total() != null) {
                utilidad = utilidad.add(f.total());
                if (previa != null) {
                    dias += (int) ChronoUnit.DAYS.between(previa, fecha);
                }
            }
            resultado.put(id, new Medida(utilidad, dias, true));
        }
        return resultado;
    }

    /** Días del periodo en que la máquina estaba de alta (desde la fecha de alta hasta la de baja). */
    static int diasActivo(Maquina m, Periodo p) {
        LocalDate inicio = p.desde();
        LocalDate fin = p.hasta();
        if (m.getFechaAlta() != null && m.getFechaAlta().isAfter(inicio)) {
            inicio = m.getFechaAlta();
        }
        if (!m.isActiva() && m.getFechaBaja() != null && m.getFechaBaja().isBefore(fin)) {
            fin = m.getFechaBaja();
        }
        return fin.isBefore(inicio) ? 0 : (int) ChronoUnit.DAYS.between(inicio, fin) + 1;
    }

    /**
     * Reparte el total en proporción a los días, redondeado a pesos. El último equipo con días recibe
     * el ajuste del redondeo para que la suma sea exacta.
     */
    static List<BigDecimal> repartir(BigDecimal total, List<Integer> dias) {
        long suma = dias.stream().mapToLong(Integer::longValue).sum();
        List<BigDecimal> partes = new ArrayList<>();
        if (suma == 0) {
            dias.forEach(d -> partes.add(BigDecimal.ZERO));
            return partes;
        }
        BigDecimal asignado = BigDecimal.ZERO;
        int ultimo = -1;
        for (int i = 0; i < dias.size(); i++) {
            BigDecimal parte = total.multiply(BigDecimal.valueOf(dias.get(i)))
                    .divide(BigDecimal.valueOf(suma), 0, RoundingMode.HALF_UP);
            partes.add(parte);
            asignado = asignado.add(parte);
            if (dias.get(i) > 0) {
                ultimo = i;
            }
        }
        partes.set(ultimo, partes.get(ultimo).add(total.subtract(asignado)));
        return partes;
    }

    private static BigDecimal porDia(Medida m) {
        if (m.diasLeidos() <= 0) {
            return null;
        }
        return m.utilidad().divide(BigDecimal.valueOf(m.diasLeidos()), 0, RoundingMode.HALF_UP);
    }

    static BigDecimal mediana(List<BigDecimal> valores) {
        if (valores.isEmpty()) {
            return null;
        }
        List<BigDecimal> orden = new ArrayList<>(valores);
        Collections.sort(orden);
        int n = orden.size();
        if (n % 2 == 1) {
            return orden.get(n / 2);
        }
        return orden.get(n / 2 - 1).add(orden.get(n / 2)).divide(BigDecimal.valueOf(2), 0, RoundingMode.HALF_UP);
    }

    private static BigDecimal sumarGastos(List<Gasto> lista) {
        // La misma lista que usa el Informe de gestión para los gastos del rango
        BigDecimal total = BigDecimal.ZERO;
        for (Gasto g : lista) {
            if (g.getValorTotal() != null) {
                total = total.add(g.getValorTotal());
            }
        }
        return total;
    }

    /** Gastos cargados a una máquina, por id de máquina (DEC-058). */
    static Map<Long, BigDecimal> gastosDirectos(List<Gasto> lista) {
        Map<Long, BigDecimal> r = new HashMap<>();
        for (Gasto g : lista) {
            if (g.getMaquina() != null && g.getMaquina().getId() != null && g.getValorTotal() != null) {
                r.merge(g.getMaquina().getId(), g.getValorTotal(), BigDecimal::add);
            }
        }
        return r;
    }

    /** Solo hechos del periodo, sin causas: qué cambió, cuántas faltan y quién va primero. */
    private static String conclusion(Tablero t) {
        StringBuilder sb = new StringBuilder();
        sb.append("La utilidad de ").append(t.periodo().etiqueta()).append(" fue ")
                .append(EstadisticasService.pesos(t.utilidadTotal().longValue()));
        if (t.utilidadAnterior().signum() != 0) {
            double cambio = t.utilidadTotal().subtract(t.utilidadAnterior()).doubleValue()
                    / t.utilidadAnterior().abs().doubleValue() * 100;
            sb.append(String.format(ES, ", %s %.1f %% frente a %s", cambio >= 0 ? "sube" : "baja",
                    Math.abs(cambio), t.periodo().anterior().etiqueta()));
        }
        sb.append(".");
        if (!t.tragamonedas().isEmpty() && t.tragamonedas().get(0).utilidadDia() != null) {
            FilaEquipo primera = t.tragamonedas().get(0);
            sb.append(" La tragamonedas con más utilidad por día fue la ").append(primera.clave());
            if (!primera.nombre().isEmpty()) {
                sb.append(" (").append(primera.nombre()).append(")");
            }
            sb.append(": ").append(EstadisticasService.pesos(primera.utilidadDia().longValue())).append(" por día.");
        }
        if (t.tragamonedasSinLecturas() > 0) {
            sb.append(" ").append(t.tragamonedasSinLecturas())
                    .append(t.tragamonedasSinLecturas() == 1 ? " tragamonedas no tiene" : " tragamonedas no tienen")
                    .append(" lecturas en el periodo.");
        }
        sb.append(" Gastos y resultado por máquina son un reparto estimado.");
        return sb.toString();
    }

    private static String texto(String s) {
        return s == null ? "" : s;
    }
}
