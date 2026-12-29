package com.misgastos.service;

import com.misgastos.service.EstadisticasService.Punto;
import com.misgastos.service.TableroBiService.FilaEquipo;
import com.misgastos.service.TableroBiService.Historia;
import com.misgastos.service.TableroBiService.HistoriaEquipo;
import com.misgastos.service.TableroBiService.Medida;
import com.misgastos.service.TableroBiService.Periodo;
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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Inteligencia de negocios, fase 2 (DEC-052): alertas por reglas, qué máquinas responden (DEC-083) y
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
    /** Máquinas con lecturas en los dos periodos que necesita «¿Qué máquinas responden?». */
    public static final int MINIMO_RESPUESTA = 10;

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

    /** En qué grupo queda una máquina al comparar su utilidad por día con la de la máquina del medio en dos periodos. */
    public enum GrupoRespuesta {
        SIGUEN_ARRIBA("Siguen arriba", "Cuídalas: son las que sostienen el negocio."),
        BAJARON("Bajaron", "Revísalas: antes ganaban más que la mayoría y ahora no."),
        SUBIERON("Subieron", "Mira qué cambió en ellas, para repetirlo."),
        SIGUEN_ABAJO("Siguen abajo", "Piensa en moverlas de lugar o cambiarles el juego.");

        private final String titulo;
        private final String consejo;

        GrupoRespuesta(String titulo, String consejo) {
            this.titulo = titulo;
            this.consejo = consejo;
        }

        public String titulo() {
            return titulo;
        }

        public String consejo() {
            return consejo;
        }
    }

    /** antes y ahora = utilidad por día en el periodo anterior y en el elegido. */
    public record MaquinaRespuesta(String clave, String nombre, BigDecimal antes, BigDecimal ahora,
            GrupoRespuesta grupo) {
    }

    public record GrupoJuego(String juego, int n, BigDecimal medianaDia) {
    }

    /**
     * maquinas = las que tienen lecturas en los dos periodos, ya en su grupo; vacía si no llegan a
     * {@link #MINIMO_RESPUESTA}. medioAntes y medioAhora = utilidad por día de la máquina del medio (mediana).
     */
    public record ResultadoRespuesta(Periodo periodo, int comparables, List<MaquinaRespuesta> maquinas,
            BigDecimal medioAntes, BigDecimal medioAhora, List<String> sinComparar, List<GrupoJuego> juegos) {

        public boolean suficiente() {
            return !maquinas.isEmpty();
        }

        public List<MaquinaRespuesta> de(GrupoRespuesta grupo) {
            return maquinas.stream().filter(m -> m.grupo() == grupo).toList();
        }

        /** La conclusión en una frase corta. */
        public String titulo() {
            if (!suficiente()) {
                return "Todavía no hay datos suficientes para comparar";
            }
            int siguen = de(GrupoRespuesta.SIGUEN_ARRIBA).size();
            int antesArriba = siguen + de(GrupoRespuesta.BAJARON).size();
            if (siguen >= 0.8 * antesArriba) {
                return "Casi siempre ganan las mismas máquinas";
            }
            return siguen >= 0.6 * antesArriba ? "En general siguen ganando las mismas máquinas"
                    : "Las máquinas que más ganan cambiaron bastante";
        }

        public String detalle() {
            if (!suficiente()) {
                return "Hay " + comparables + (comparables == 1 ? " máquina" : " máquinas")
                        + " con lecturas en los dos periodos y se necesitan al menos " + MINIMO_RESPUESTA + ".";
            }
            int siguen = de(GrupoRespuesta.SIGUEN_ARRIBA).size();
            int bajaron = de(GrupoRespuesta.BAJARON).size();
            int subieron = de(GrupoRespuesta.SUBIERON).size();
            return "De las " + (siguen + bajaron) + " máquinas que más ganaban, " + siguen
                    + (siguen == 1 ? " sigue" : " siguen") + " arriba y " + bajaron
                    + (bajaron == 1 ? " bajó" : " bajaron") + ". De las que ganaban menos, " + subieron
                    + (subieron == 1 ? " subió." : " subieron.");
        }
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

    // ==================== ¿QUÉ MÁQUINAS RESPONDEN? ====================

    /**
     * Cada máquina (puestos de la ruleta incluidos, DEC-063) contra la del medio, en el periodo y en el anterior:
     * «arriba» es ganar por día lo mismo o más que ella (DEC-083). El juego se compara por grupos, con su mediana.
     */
    public ResultadoRespuesta respuesta(Periodo periodo) {
        List<FilaEquipo> filas = tableroBiService.tablero(periodo).tragamonedas();
        List<FilaEquipo> comparables = filas.stream()
                .filter(f -> f.utilidadDia() != null && f.utilidadDiaAnterior() != null).toList();
        List<String> sinComparar = filas.stream()
                .filter(f -> f.utilidadDia() == null || f.utilidadDiaAnterior() == null)
                .filter(f -> f.activa() || f.utilidadDia() != null).map(FilaEquipo::clave).toList();
        BigDecimal medioAntes = TableroBiService.mediana(comparables.stream().map(FilaEquipo::utilidadDiaAnterior).toList());
        BigDecimal medioAhora = TableroBiService.mediana(comparables.stream().map(FilaEquipo::utilidadDia).toList());
        List<MaquinaRespuesta> maquinas = new ArrayList<>();
        if (comparables.size() >= MINIMO_RESPUESTA) {
            for (FilaEquipo f : comparables) {
                maquinas.add(new MaquinaRespuesta(f.clave(), f.nombre(), f.utilidadDiaAnterior(), f.utilidadDia(),
                        grupo(f.utilidadDiaAnterior().compareTo(medioAntes) >= 0,
                                f.utilidadDia().compareTo(medioAhora) >= 0)));
            }
            maquinas.sort(Comparator.comparing(MaquinaRespuesta::grupo).thenComparing(AnalisisBiService::masNotoriaPrimero));
        }
        return new ResultadoRespuesta(periodo, comparables.size(), List.copyOf(maquinas), medioAntes, medioAhora,
                sinComparar, porJuego(filas));
    }

    private static GrupoRespuesta grupo(boolean antesArriba, boolean ahoraArriba) {
        if (antesArriba) {
            return ahoraArriba ? GrupoRespuesta.SIGUEN_ARRIBA : GrupoRespuesta.BAJARON;
        }
        return ahoraArriba ? GrupoRespuesta.SUBIERON : GrupoRespuesta.SIGUEN_ABAJO;
    }

    /** Dentro de un grupo: la que más gana, la que más cayó, la que más subió o la que menos gana. */
    private static int masNotoriaPrimero(MaquinaRespuesta a, MaquinaRespuesta b) {
        return switch (a.grupo()) {
            case SIGUEN_ARRIBA -> b.ahora().compareTo(a.ahora());
            case BAJARON -> a.ahora().subtract(a.antes()).compareTo(b.ahora().subtract(b.antes()));
            case SUBIERON -> b.ahora().subtract(b.antes()).compareTo(a.ahora().subtract(a.antes()));
            case SIGUEN_ABAJO -> a.ahora().compareTo(b.ahora());
        };
    }

    private static List<GrupoJuego> porJuego(List<FilaEquipo> filas) {
        Map<String, List<BigDecimal>> porJuego = new TreeMap<>();
        for (FilaEquipo f : filas) {
            if (f.utilidadDia() != null) {
                String juego = f.juego() == null || f.juego().isBlank() ? "Sin juego" : f.juego().trim();
                porJuego.computeIfAbsent(juego, k -> new ArrayList<>()).add(f.utilidadDia());
            }
        }
        List<GrupoJuego> juegos = new ArrayList<>();
        porJuego.forEach((juego, valores) -> juegos.add(new GrupoJuego(juego, valores.size(),
                TableroBiService.mediana(valores))));
        juegos.sort(Comparator.comparing(GrupoJuego::medianaDia).reversed());
        return juegos;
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
