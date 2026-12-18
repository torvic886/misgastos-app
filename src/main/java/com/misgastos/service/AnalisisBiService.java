package com.misgastos.service;

import com.misgastos.service.EstadisticasService.Punto;
import com.misgastos.service.TableroBiService.FilaEquipo;
import com.misgastos.service.TableroBiService.Historia;
import com.misgastos.service.TableroBiService.HistoriaEquipo;
import com.misgastos.service.TableroBiService.Medida;
import com.misgastos.service.TableroBiService.Periodo;
import com.misgastos.service.TableroBiService.Tablero;
import com.misgastos.service.TableroBiService.TipoPeriodo;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Function;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Inteligencia de negocios, fase 2 (DEC-052): alertas por reglas, correlación entre máquinas y
 * pronóstico de la próxima quincena. Solo consulta. Las cifras salen de {@link TableroBiService},
 * que a su vez toma la utilidad de LecturaService. Con pocos datos no se calcula: se dice.
 */
@Service
public class AnalisisBiService {

    private static final Logger log = LoggerFactory.getLogger(AnalisisBiService.class);

    /** Quincenas previas que mira la alerta de caída. */
    public static final int VENTANA_CAIDA = 12;
    /** Quincenas previas con lecturas que necesita la alerta de caída. */
    public static final int MINIMO_CAIDA = 6;
    /** Desviaciones robustas por debajo de la mediana que disparan la alerta de caída. */
    public static final double DESVIACIONES_CAIDA = 3;
    /** Quincenas de historia para el pronóstico. */
    public static final int HISTORIA_PRONOSTICO = 24;
    /** Quincenas con lecturas que necesita un pronóstico. */
    public static final int MINIMO_PRONOSTICO = 12;
    /** Quincenas ya conocidas con las que se prueba cada método. */
    public static final int VALIDACION = 4;
    /** Quincenas del promedio móvil. */
    public static final int VENTANA_PROMEDIO = 6;

    public enum TipoAlerta {
        CAIDA("Caída fuera de lo normal"),
        NEGATIVA_SEGUIDA("Dos quincenas seguidas en negativo"),
        SIN_LECTURAS("Sin lecturas en la quincena");

        private final String titulo;

        TipoAlerta(String titulo) {
            this.titulo = titulo;
        }

        public String titulo() {
            return titulo;
        }
    }

    public record Alerta(TipoAlerta tipo, String clave, String nombre, String detalle) {
    }

    /**
     * cerrada = la quincena ya terminó (antes no se avisa «sin lecturas»). sinHistoria = equipos con
     * datos en la quincena pero con menos de {@link #MINIMO_CAIDA} quincenas previas para la alerta de caída.
     */
    public record ResultadoAlertas(Periodo quincena, boolean cerrada, List<Alerta> alertas, int revisados,
            List<String> sinHistoria) {
    }

    public enum EstadoCorrelacion { CALCULADA, MUESTRA_PEQUENA, DATOS_INSUFICIENTES, SIN_VARIACION }

    public record Correlacion(String variableA, String variableB, int n, EstadoCorrelacion estado, double pearson,
            double pPearson, double spearman, double pSpearman) {
    }

    public record GrupoJuego(String juego, int n, BigDecimal medianaDia) {
    }

    public record ResultadoCorrelacion(Periodo periodo, int maquinasConDatos, List<Correlacion> pares,
            List<GrupoJuego> juegos) {
    }

    /**
     * Pronóstico de la utilidad por día de la quincena siguiente. suficiente = hay al menos
     * {@link #MINIMO_PRONOSTICO} quincenas con lecturas. El rango sale de los errores del método elegido
     * en las {@link #VALIDACION} quincenas de prueba.
     */
    public record Pronostico(String clave, String nombre, boolean suficiente, int quincenasConDatos,
            Periodo siguiente, String metodo, double porDia, double rangoMin, double rangoMax,
            double errorPromedio, double errorTendencia, List<Punto> historia) {

        /** Utilidad estimada de toda la quincena siguiente (días calendario de la quincena). */
        public double totalQuincena() {
            return porDia * dias(siguiente);
        }
    }

    public record ResultadoPronosticos(Pronostico casino, List<Pronostico> equipos) {
    }

    /** Variables numéricas por máquina para la correlación. La de juego es categórica: va aparte. */
    private static final List<String> VARIABLES = List.of("Utilidad por día", "Utilidad por día del periodo anterior",
            "Denominación", "Días leídos");
    private static final List<Function<FilaEquipo, BigDecimal>> VALORES = List.of(
            FilaEquipo::utilidadDia, FilaEquipo::utilidadDiaAnterior, FilaEquipo::denominacion,
            f -> f.utilidadDia() == null ? null : BigDecimal.valueOf(f.diasLeidos()));

    private final TableroBiService tableroBiService;

    public AnalisisBiService(TableroBiService tableroBiService) {
        this.tableroBiService = tableroBiService;
    }

    /** La quincena que se analiza: la elegida, o la segunda del mes elegido. */
    public static Periodo quincenaDe(Periodo p) {
        return p.tipo() == TipoPeriodo.QUINCENA ? p : Periodo.quincena(p.mes(), 2);
    }

    // ==================== ALERTAS ====================

    public ResultadoAlertas alertas(Periodo periodo, LocalDate hoy) {
        Periodo quincena = quincenaDe(periodo);
        Historia h = tableroBiService.historia(quincena, VENTANA_CAIDA + 1);
        int ultima = h.quincenas().size() - 1;
        boolean cerrada = quincena.hasta().isBefore(hoy);
        List<Alerta> alertas = new ArrayList<>();
        List<String> sinHistoria = new ArrayList<>();
        // Fuera de servicio algún día de la quincena: no es una falta de lecturas (DEC-058)
        java.util.Set<String> fuera = tableroBiService.fueraDeServicio(quincena);
        int revisados = 0;
        for (HistoriaEquipo e : h.equipos()) {
            Medida actual = e.porQuincena().get(ultima);
            boolean conDatos = actual != null && actual.diasLeidos() > 0;
            if (!e.activa() && actual == null) {
                continue;
            }
            revisados++;
            if (e.activa() && cerrada && (actual == null || !actual.conLecturas()) && !fuera.contains(e.clave())) {
                alertas.add(new Alerta(TipoAlerta.SIN_LECTURAS, e.clave(), e.nombre(),
                        "No tiene lecturas entre el " + Periodo.fechaCorta(quincena.desde()) + " y el "
                                + Periodo.fechaCorta(quincena.hasta()) + "."));
            }
            Medida anterior = ultima > 0 ? e.porQuincena().get(ultima - 1) : null;
            if (conDatos && actual.utilidad().signum() < 0 && anterior != null && anterior.diasLeidos() > 0
                    && anterior.utilidad().signum() < 0) {
                alertas.add(new Alerta(TipoAlerta.NEGATIVA_SEGUIDA, e.clave(), e.nombre(),
                        "Utilidad " + pesos(anterior.utilidad()) + " y luego " + pesos(actual.utilidad()) + "."));
            }
            if (!conDatos) {
                continue;
            }
            List<Double> previas = new ArrayList<>();
            for (int i = 0; i < ultima; i++) {
                Medida m = e.porQuincena().get(i);
                if (m != null && m.diasLeidos() > 0) {
                    previas.add(porDia(m));
                }
            }
            if (previas.size() < MINIMO_CAIDA) {
                sinHistoria.add(e.clave());
                continue;
            }
            double[] v = previas.stream().mapToDouble(Double::doubleValue).toArray();
            double mediana = EstadisticaBi.mediana(v);
            double desviacion = EstadisticaBi.desviacionRobusta(v);
            double limite = mediana - DESVIACIONES_CAIDA * desviacion;
            double hoyDia = porDia(actual);
            if (desviacion > 0 && hoyDia < limite) {
                alertas.add(new Alerta(TipoAlerta.CAIDA, e.clave(), e.nombre(),
                        pesos(hoyDia) + " por día; lo usual es " + pesos(mediana) + " (mediana de " + v.length
                                + " quincenas) y el límite " + pesos(limite) + "."));
            }
        }
        alertas.sort(Comparator.comparing(Alerta::tipo).thenComparing(Alerta::clave));
        log.debug("Alertas BI {}: {} alertas de {} equipos revisados", quincena.etiqueta(), alertas.size(), revisados);
        return new ResultadoAlertas(quincena, cerrada, alertas, revisados, sinHistoria);
    }

    // ==================== CORRELACIÓN ====================

    /** Entre las máquinas del periodo, puestos de la ruleta incluidos (DEC-063). Juego se compara por grupos, sin números. */
    public ResultadoCorrelacion correlacion(Periodo periodo) {
        Tablero t = tableroBiService.tablero(periodo);
        List<FilaEquipo> conDatos = t.tragamonedas().stream().filter(f -> f.utilidadDia() != null).toList();
        List<Correlacion> pares = new ArrayList<>();
        for (int a = 0; a < VARIABLES.size(); a++) {
            for (int b = a + 1; b < VARIABLES.size(); b++) {
                pares.add(par(conDatos, a, b));
            }
        }
        Map<String, List<BigDecimal>> porJuego = new TreeMap<>();
        for (FilaEquipo f : conDatos) {
            String juego = f.juego() == null || f.juego().isBlank() ? "Sin juego" : f.juego().trim();
            porJuego.computeIfAbsent(juego, k -> new ArrayList<>()).add(f.utilidadDia());
        }
        List<GrupoJuego> juegos = new ArrayList<>();
        porJuego.forEach((juego, valores) -> juegos.add(new GrupoJuego(juego, valores.size(),
                TableroBiService.mediana(valores))));
        juegos.sort(Comparator.comparing(GrupoJuego::medianaDia).reversed());
        return new ResultadoCorrelacion(periodo, conDatos.size(), pares, juegos);
    }

    private static Correlacion par(List<FilaEquipo> filas, int a, int b) {
        List<double[]> datos = new ArrayList<>();
        for (FilaEquipo f : filas) {
            BigDecimal x = VALORES.get(a).apply(f);
            BigDecimal y = VALORES.get(b).apply(f);
            if (x != null && y != null) {
                datos.add(new double[] { x.doubleValue(), y.doubleValue() });
            }
        }
        int n = datos.size();
        if (n < EstadisticaBi.MINIMO_CORRELACION) {
            return new Correlacion(VARIABLES.get(a), VARIABLES.get(b), n, EstadoCorrelacion.DATOS_INSUFICIENTES,
                    Double.NaN, Double.NaN, Double.NaN, Double.NaN);
        }
        double[] x = datos.stream().mapToDouble(d -> d[0]).toArray();
        double[] y = datos.stream().mapToDouble(d -> d[1]).toArray();
        double r = EstadisticaBi.pearson(x, y);
        double rho = EstadisticaBi.spearman(x, y);
        if (Double.isNaN(r)) {
            return new Correlacion(VARIABLES.get(a), VARIABLES.get(b), n, EstadoCorrelacion.SIN_VARIACION,
                    Double.NaN, Double.NaN, Double.NaN, Double.NaN);
        }
        EstadoCorrelacion estado = n < EstadisticaBi.AVISO_MUESTRA_PEQUENA ? EstadoCorrelacion.MUESTRA_PEQUENA
                : EstadoCorrelacion.CALCULADA;
        return new Correlacion(VARIABLES.get(a), VARIABLES.get(b), n, estado, r, EstadisticaBi.valorP(r, n), rho,
                EstadisticaBi.valorP(rho, n));
    }

    // ==================== PRONÓSTICOS ====================

    /** Casino completo y cada máquina (cada puesto de la ruleta como una, DEC-063), para la quincena siguiente a la del periodo. */
    public ResultadoPronosticos pronosticos(Periodo periodo) {
        Periodo quincena = quincenaDe(periodo);
        Historia h = tableroBiService.historia(quincena, HISTORIA_PRONOSTICO);
        Periodo siguiente = siguiente(quincena);

        List<Punto> casino = new ArrayList<>();
        List<Double> serieCasino = new ArrayList<>();
        for (int i = 0; i < h.quincenas().size(); i++) {
            BigDecimal suma = BigDecimal.ZERO;
            boolean hay = false;
            for (HistoriaEquipo e : h.equipos()) {
                Medida m = e.porQuincena().get(i);
                if (m != null && m.diasLeidos() > 0) {
                    suma = suma.add(m.utilidad());
                    hay = true;
                }
            }
            if (hay) {
                double dia = suma.doubleValue() / dias(h.quincenas().get(i));
                serieCasino.add(dia);
                casino.add(new Punto(h.quincenas().get(i).etiquetaCorta(), Math.round(dia)));
            }
        }
        Pronostico total = pronosticar("Casino", "Casino completo", serieCasino, casino, siguiente);

        List<Pronostico> equipos = new ArrayList<>();
        for (HistoriaEquipo e : h.equipos()) {
            List<Double> serie = new ArrayList<>();
            List<Punto> puntos = new ArrayList<>();
            for (int i = 0; i < h.quincenas().size(); i++) {
                Medida m = e.porQuincena().get(i);
                if (m != null && m.diasLeidos() > 0) {
                    double dia = porDia(m);
                    serie.add(dia);
                    puntos.add(new Punto(h.quincenas().get(i).etiquetaCorta(), Math.round(dia)));
                }
            }
            if (!e.activa() && serie.isEmpty()) {
                continue;
            }
            String nombre = e.ruleta() ? e.nombre() : e.clave() + (e.nombre().isEmpty() ? "" : " · " + e.nombre());
            equipos.add(pronosticar(e.clave(), nombre, serie, puntos, siguiente));
        }
        return new ResultadoPronosticos(total, equipos);
    }

    /**
     * Prueba el promedio de las últimas {@link #VENTANA_PROMEDIO} quincenas y la recta de tendencia en las
     * últimas {@link #VALIDACION} quincenas conocidas (cada una pronosticada solo con las anteriores) y usa
     * el de menor error absoluto medio; a igualdad, el promedio.
     */
    static Pronostico pronosticar(String clave, String nombre, List<Double> serie, List<Punto> historia,
            Periodo siguiente) {
        int n = serie.size();
        if (n < MINIMO_PRONOSTICO) {
            return new Pronostico(clave, nombre, false, n, siguiente, "", Double.NaN, Double.NaN, Double.NaN,
                    Double.NaN, Double.NaN, historia);
        }
        double[] v = serie.stream().mapToDouble(Double::doubleValue).toArray();
        double[] errProm = new double[VALIDACION];
        double[] errTend = new double[VALIDACION];
        for (int k = 0; k < VALIDACION; k++) {
            int corte = n - VALIDACION + k;
            double[] antes = java.util.Arrays.copyOf(v, corte);
            errProm[k] = v[corte] - promedioMovil(antes);
            errTend[k] = v[corte] - tendencia(antes);
        }
        double maeProm = mediaAbsoluta(errProm);
        double maeTend = mediaAbsoluta(errTend);
        boolean usaTendencia = maeTend < maeProm;
        double[] errores = usaTendencia ? errTend : errProm;
        double valor = usaTendencia ? tendencia(v) : promedioMovil(v);
        double min = java.util.Arrays.stream(errores).min().orElse(0);
        double max = java.util.Arrays.stream(errores).max().orElse(0);
        return new Pronostico(clave, nombre, true, n, siguiente,
                usaTendencia ? "Tendencia en línea recta" : "Promedio de las últimas " + VENTANA_PROMEDIO + " quincenas",
                valor, valor + Math.min(0, min), valor + Math.max(0, max), maeProm, maeTend, historia);
    }

    static double promedioMovil(double[] v) {
        int desde = Math.max(0, v.length - VENTANA_PROMEDIO);
        return EstadisticaBi.promedio(java.util.Arrays.copyOfRange(v, desde, v.length));
    }

    /** La recta de mínimos cuadrados sobre la posición de cada quincena, evaluada en la siguiente. */
    static double tendencia(double[] v) {
        double[] x = new double[v.length];
        for (int i = 0; i < v.length; i++) {
            x[i] = i;
        }
        double[] ab = EstadisticaBi.recta(x, v);
        return Double.isNaN(ab[0]) ? EstadisticaBi.promedio(v) : ab[0] + ab[1] * v.length;
    }

    private static double mediaAbsoluta(double[] e) {
        double s = 0;
        for (double d : e) {
            s += Math.abs(d);
        }
        return s / e.length;
    }

    static Periodo siguiente(Periodo quincena) {
        return quincena.quincena() == 1 ? Periodo.quincena(quincena.mes(), 2)
                : Periodo.quincena(quincena.mes().plusMonths(1), 1);
    }

    static int dias(Periodo p) {
        return (int) ChronoUnit.DAYS.between(p.desde(), p.hasta()) + 1;
    }

    private static double porDia(Medida m) {
        return m.utilidad().doubleValue() / m.diasLeidos();
    }

    private static String pesos(double valor) {
        return EstadisticasService.pesos(Math.round(valor));
    }

    private static String pesos(BigDecimal valor) {
        return EstadisticasService.pesos(valor.setScale(0, RoundingMode.HALF_UP).longValue());
    }
}
