package com.misgastos.service;

import com.misgastos.model.Empleado;
import com.misgastos.model.Novedad;
import com.misgastos.model.Programacion;
import com.misgastos.model.Turno;
import com.misgastos.service.CalculadoraRecibo.Resultado;
import com.misgastos.service.HorasQuincenaService.FilaHoras;
import com.misgastos.service.HorasQuincenaService.Quincena;
import com.misgastos.service.ProgramacionService.Asignacion;
import com.misgastos.service.ProgramacionService.Aviso;
import com.misgastos.service.ProgramacionService.DiaProgramado;
import com.misgastos.service.ReciboService.Recibo;
import com.misgastos.service.RepartoTurnosService.FilaReparto;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.DoubleFunction;
import java.util.function.ToDoubleFunction;
import java.util.function.ToLongFunction;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Pestañas «Estadísticas» de Nómina y Turnos (DEC-045): indicadores con su variación frente al periodo
 * anterior, tendencia, composición, rankings, mapa de turnos y una frase de conclusión. Solo lee: usa los
 * mismos cálculos que Recibos ({@link ReciboService}), Horas por quincena ({@link HorasQuincenaService}),
 * Reparto ({@link RepartoTurnosService}) y los avisos del calendario ({@link ProgramacionService#avisos}).
 */
@Service
@Transactional(readOnly = true)
public class EstadisticasService {

    private static final Logger log = LoggerFactory.getLogger(EstadisticasService.class);
    private static final Locale ES = new Locale("es", "CO");
    /** Quincenas que muestra la tendencia del devengado. */
    static final int QUINCENAS_TENDENCIA = 6;

    /** SUBE y BAJA se pintan rojo y verde cuando subir es malo (costos); NEUTRO, gris. */
    public enum Tono { SUBE, BAJA, NEUTRO }

    public record Indicador(String etiqueta, String valor, String detalle, Tono tono) {
    }

    public record Punto(String etiqueta, long valor) {
    }

    public record Parte(String etiqueta, long valor) {
    }

    /** Un puesto de un ranking: el valor ordena y el texto es lo que se muestra. */
    public record Puesto(String nombre, double valor, String texto) {
    }

    /** Minutos de RN (sin HEN), HED, HEN, HDF y HFN de una persona. */
    public record Recargos(String nombre, int[] minutos) {
        public int total() {
            int t = 0;
            for (int m : minutos) {
                t += m;
            }
            return t;
        }
    }

    public record TableroNomina(String periodo, List<Indicador> indicadores, List<Punto> tendencia,
            List<Parte> composicion, List<Puesto> rankingNeto, List<Recargos> recargos, String conclusion) {
    }

    /** Una persona en la barra de días: un código por día (etiqueta del turno, «×2», «D» descanso, «I» novedad o vacío). */
    public record FilaMapa(String nombre, List<String> codigos) {
    }

    public record TableroTurnos(String periodo, List<Indicador> indicadores, List<LocalDate> dias,
            List<FilaMapa> mapa, List<Puesto> rankingHoras, List<Puesto> rankingNoches,
            List<Puesto> rankingDomingos, List<Puesto> rankingSeguidos, String conclusion) {
    }

    public static final String DESCANSO = "D";
    public static final String NOVEDAD = "I";
    public static final String DOBLE = "×2";

    private final ReciboService reciboService;
    private final HorasQuincenaService horasService;
    private final RepartoTurnosService repartoService;
    private final ProgramacionService programacionService;
    private final NovedadService novedadService;
    private final EmpleadoService empleadoService;

    public EstadisticasService(ReciboService reciboService, HorasQuincenaService horasService,
            RepartoTurnosService repartoService, ProgramacionService programacionService,
            NovedadService novedadService, EmpleadoService empleadoService) {
        this.reciboService = reciboService;
        this.horasService = horasService;
        this.repartoService = repartoService;
        this.programacionService = programacionService;
        this.novedadService = novedadService;
        this.empleadoService = empleadoService;
    }

    // ==================== NÓMINA ====================

    public TableroNomina nomina(YearMonth mes, int quincena) {
        Quincena q = HorasQuincenaService.quincena(mes, quincena);
        List<Recibo> recibos = reciboService.calcular(mes, quincena);
        YearMonth mesAnterior = quincena == 1 ? mes.minusMonths(1) : mes;
        int qAnterior = quincena == 1 ? 2 : 1;
        List<Recibo> anteriores = recibosSinFallar(mesAnterior, qAnterior);
        String etiquetaAnterior = etiquetaQuincena(mesAnterior, qAnterior);

        long devengado = suma(recibos, Resultado::totalDevengado);
        long extras = suma(recibos, EstadisticasService::extras);
        long neto = suma(recibos, Resultado::neto);
        int minutos = horasService.calcular(q.desde(), q.hasta()).stream().mapToInt(FilaHoras::minTotal).sum();
        long costoHora = minutos == 0 ? 0 : Math.round(devengado / (minutos / 60.0));

        long devAnt = suma(anteriores, Resultado::totalDevengado);
        long extAnt = suma(anteriores, EstadisticasService::extras);
        long netoAnt = suma(anteriores, Resultado::neto);
        long costoAnt = 0;
        if (!anteriores.isEmpty()) {
            Quincena qa = HorasQuincenaService.quincena(mesAnterior, qAnterior);
            int minAnt = horasService.calcular(qa.desde(), qa.hasta()).stream().mapToInt(FilaHoras::minTotal).sum();
            costoAnt = minAnt == 0 ? 0 : Math.round(devAnt / (minAnt / 60.0));
        }
        List<Indicador> indicadores = List.of(
                new Indicador("Total devengado", pesos(devengado), variacion(devengado, devAnt, etiquetaAnterior),
                        tono(devengado, devAnt)),
                new Indicador("Extras y recargos", pesos(extras), variacion(extras, extAnt, etiquetaAnterior),
                        tono(extras, extAnt)),
                new Indicador("Neto a pagar", pesos(neto), variacion(neto, netoAnt, etiquetaAnterior), tono(neto, netoAnt)),
                new Indicador("Costo por hora trabajada", pesos(costoHora),
                        variacion(costoHora, costoAnt, etiquetaAnterior), tono(costoHora, costoAnt)));

        List<Punto> tendencia = tendencia(mes, quincena);

        long salarios = suma(recibos, r -> r.salario() + r.incapacidad() + r.vacaciones());
        long auxilio = suma(recibos, Resultado::auxilioTransporte);
        long nocheDominical = suma(recibos,
                r -> r.recargoNocturno() + r.recargoDominicalDiurno() + r.recargoDominicalNocturno());
        long horasExtra = suma(recibos, r -> r.horasExtraDiurnas() + r.horasExtraNocturnas());
        List<Parte> composicion = List.of(new Parte("Salarios", salarios), new Parte("Auxilio de transporte", auxilio),
                new Parte("Recargos de noche y dominicales", nocheDominical), new Parte("Horas extra", horasExtra));

        List<Puesto> rankingNeto = recibos.stream()
                .map(r -> new Puesto(primerNombre(r.empleado().getNombre()), r.resultado().neto(), pesos(r.resultado().neto())))
                .sorted(Comparator.comparingDouble(Puesto::valor).reversed()).toList();

        List<Recargos> recargos = horasService.calcular(q.desde(), q.hasta()).stream()
                .map(f -> new Recargos(primerNombre(f.empleado().getNombre()),
                        new int[] { f.minRN(), f.minHED(), f.minHEN(), f.minHDF(), f.minHFN() }))
                .filter(r -> r.total() > 0)
                .sorted(Comparator.comparingInt(Recargos::total).reversed()).toList();

        String conclusion = conclusionNomina(recibos, recargos, extras, extAnt, etiquetaAnterior);
        log.debug("Estadísticas de nómina: {} quincena {}, {} recibos", mes, quincena, recibos.size());
        return new TableroNomina(etiquetaQuincena(mes, quincena), indicadores, tendencia, composicion, rankingNeto,
                recargos, conclusion);
    }

    /** Devengado de las últimas quincenas hasta la elegida; las que no se pueden calcular se omiten. */
    private List<Punto> tendencia(YearMonth mes, int quincena) {
        List<Punto> puntos = new ArrayList<>();
        YearMonth m = mes;
        int q = quincena;
        for (int i = 0; i < QUINCENAS_TENDENCIA; i++) {
            List<Recibo> rs = recibosSinFallar(m, q);
            if (!rs.isEmpty()) {
                puntos.add(0, new Punto(etiquetaCorta(m, q), suma(rs, Resultado::totalDevengado)));
            }
            if (q == 2) {
                q = 1;
            } else {
                q = 2;
                m = m.minusMonths(1);
            }
        }
        return puntos;
    }

    private String conclusionNomina(List<Recibo> recibos, List<Recargos> recargos, long extras, long extAnt,
            String etiquetaAnterior) {
        if (recibos.isEmpty()) {
            return "No hay recibos para esta quincena.";
        }
        Recibo mayor = recibos.stream().max(Comparator.comparingLong(r -> extras(r.resultado()))).orElseThrow();
        StringBuilder sb = new StringBuilder();
        if (extAnt > 0) {
            long pct = Math.round((extras - extAnt) * 100.0 / extAnt);
            sb.append("Las extras y recargos ").append(pct > 0 ? "subieron " + pct + " %" : pct < 0
                    ? "bajaron " + (-pct) + " %" : "se mantuvieron iguales").append(" frente a la ")
                    .append(etiquetaAnterior).append(". ");
        }
        sb.append("Quien más recibe por extras y recargos es ").append(primerNombre(mayor.empleado().getNombre())).append(" (")
                .append(pesos(extras(mayor.resultado()))).append(")");
        recargos.stream().filter(r -> r.nombre().equals(primerNombre(mayor.empleado().getNombre()))).findFirst()
                .ifPresent(r -> sb.append(", con ").append(horas(r.minutos()[0] + r.minutos()[2]))
                        .append(" h de noche"));
        return sb.append('.').toString();
    }

    private List<Recibo> recibosSinFallar(YearMonth mes, int quincena) {
        try {
            return reciboService.calcular(mes, quincena);
        } catch (Exception e) {
            // Quincenas sin parámetros o sin datos: no rompen el tablero
            log.debug("Sin recibos para {} quincena {}: {}", mes, quincena, e.getMessage());
            return List.of();
        }
    }

    // ==================== TURNOS ====================

    /** {@code quincena}: 1, 2 o 0 para el mes completo. */
    public TableroTurnos turnos(YearMonth mes, int quincena) {
        LocalDate desde = quincena == 2 ? mes.atDay(16) : mes.atDay(1);
        LocalDate hasta = quincena == 1 ? mes.atDay(15) : mes.atEndOfMonth();
        // Periodo anterior del mismo largo, para la variación
        LocalDate antDesde = quincena == 0 ? mes.minusMonths(1).atDay(1)
                : quincena == 1 ? mes.minusMonths(1).atDay(16) : mes.atDay(1);
        LocalDate antHasta = quincena == 0 ? mes.minusMonths(1).atEndOfMonth()
                : quincena == 1 ? mes.minusMonths(1).atEndOfMonth() : mes.atDay(15);

        List<FilaReparto> reparto = repartoService.calcular(desde, hasta);
        List<FilaReparto> repartoAnt = repartoService.calcular(antDesde, antHasta);
        List<Turno> dos = programacionService.turnosDelDoble();
        Long turnoNoche = dos.size() == 2 ? dos.get(1).getId() : null;

        // Semanas completas para los avisos de cupos, como el calendario
        List<DiaProgramado> semanas = programacionService.leerRango(ProgramacionService.lunesDe(desde),
                ProgramacionService.lunesDe(hasta).plusDays(6));
        List<DiaProgramado> dias = semanas.stream()
                .filter(d -> !d.fecha().isBefore(desde) && !d.fecha().isAfter(hasta)).toList();
        Set<LocalDate> faltaGente = diasConFaltaDeGente(semanas, desde, hasta);
        long diasConDatos = dias.stream().filter(d -> !d.trabajan().isEmpty() || !d.descansan().isEmpty()).count();

        int turnos = (int) dias.stream().mapToLong(d -> d.trabajan().size()).sum();
        int turnosAnt = repartoAnt.stream().mapToInt(f -> f.porTurno().values().stream().mapToInt(i -> i).sum()).sum();
        int minutos = reparto.stream().mapToInt(FilaReparto::minutos).sum();
        int minutosAnt = repartoAnt.stream().mapToInt(FilaReparto::minutos).sum();
        List<Novedad> novedades = novedadService.listarEntre(desde, hasta);
        Map<Long, Set<LocalDate>> sinTrabajo = NovedadesQuincena.diasSinTrabajo(novedades, desde, hasta);
        int diasNovedad = sinTrabajo.values().stream().mapToInt(Set::size).sum();
        long cobertura = diasConDatos == 0 ? 0 : Math.round((diasConDatos - faltaGente.size()) * 100.0 / diasConDatos);
        String anterior = quincena == 0 ? "el mes anterior" : "la quincena anterior";

        List<Indicador> indicadores = List.of(
                new Indicador("Turnos programados", String.valueOf(turnos),
                        variacionNeutra(turnos, turnosAnt, anterior), Tono.NEUTRO),
                new Indicador("Cobertura completa", diasConDatos == 0 ? "—" : cobertura + " %",
                        faltaGente.isEmpty() ? "Todos los días con la gente completa"
                                : faltaGente.size() + (faltaGente.size() == 1 ? " día" : " días") + " con falta de gente",
                        faltaGente.isEmpty() ? Tono.BAJA : Tono.SUBE),
                new Indicador("Horas trabajadas", horas(minutos) + " h", variacionNeutra(minutos, minutosAnt, anterior),
                        Tono.NEUTRO),
                new Indicador("Novedades", String.valueOf(novedades.size()),
                        diasNovedad == 0 ? "Sin días perdidos"
                                : diasNovedad + (diasNovedad == 1 ? " día" : " días") + " sin trabajar",
                        diasNovedad == 0 ? Tono.NEUTRO : Tono.SUBE));

        List<LocalDate> fechas = new ArrayList<>();
        for (LocalDate f = desde; !f.isAfter(hasta); f = f.plusDays(1)) {
            fechas.add(f);
        }
        List<FilaMapa> mapa = mapa(dias, fechas, sinTrabajo, desde, hasta);

        List<Puesto> rankingHoras = ranking(reparto, f -> f.minutos() / 60.0, v -> horasTexto(v) + " h");
        List<Puesto> rankingNoches = turnoNoche == null ? List.of()
                : ranking(reparto, f -> f.turnos(turnoNoche), v -> (int) v + ((int) v == 1 ? " noche" : " noches"));
        List<Puesto> rankingDomingos = ranking(reparto, f -> f.domingosTrabajados() + f.festivosTrabajados(),
                v -> (int) v + ((int) v == 1 ? " día" : " días"));

        List<Puesto> rankingSeguidos = diasSeguidos(mapa, fechas);

        String conclusion = conclusionTurnos(rankingNoches, faltaGente);
        log.debug("Estadísticas de turnos del {} al {}: {} turnos, {} días con falta de gente", desde, hasta, turnos,
                faltaGente.size());
        String periodo = quincena == 0 ? nombreMes(mes) : etiquetaQuincena(mes, quincena);
        return new TableroTurnos(periodo, indicadores, fechas, mapa, rankingHoras, rankingNoches,
                rankingDomingos, rankingSeguidos, conclusion);
    }

    /**
     * Racha más larga de días trabajados sin descanso dentro del periodo (cada quincena o mes se mira solo).
     * Un descanso, una novedad o un día sin turno corta la racha. El texto dice entre qué días fue.
     */
    static List<Puesto> diasSeguidos(List<FilaMapa> filas, List<LocalDate> fechas) {
        List<Puesto> puestos = new ArrayList<>();
        for (FilaMapa f : filas) {
            int mejor = 0;
            int fin = -1;
            int actual = 0;
            for (int i = 0; i < f.codigos().size(); i++) {
                String c = f.codigos().get(i);
                boolean trabajo = !c.isEmpty() && !DESCANSO.equals(c) && !NOVEDAD.equals(c);
                actual = trabajo ? actual + 1 : 0;
                if (actual > mejor) {
                    mejor = actual;
                    fin = i;
                }
            }
            if (mejor > 0) {
                int desde = fechas.get(fin - mejor + 1).getDayOfMonth();
                int hasta = fechas.get(fin).getDayOfMonth();
                String texto = mejor + (mejor == 1 ? " día" : " días") + " (" + (mejor == 1 ? "el " + desde
                        : "del " + desde + " al " + hasta) + ")";
                puestos.add(new Puesto(f.nombre(), mejor, texto));
            }
        }
        puestos.sort(Comparator.comparingDouble(Puesto::valor).reversed());
        return puestos;
    }

    private Set<LocalDate> diasConFaltaDeGente(List<DiaProgramado> semanas, LocalDate desde, LocalDate hasta) {
        Set<LocalDate> falta = new HashSet<>();
        for (int i = 0; i + 7 <= semanas.size(); i += 7) {
            List<DiaProgramado> semana = semanas.subList(i, i + 7);
            if (semana.stream().allMatch(d -> d.trabajan().isEmpty() && d.descansan().isEmpty())) {
                continue;
            }
            List<Asignacion> celdas = new ArrayList<>();
            for (DiaProgramado d : semana) {
                d.trabajan().forEach(p -> celdas.add(new Asignacion(d.fecha(), p.getEmpleado().getId(), p.getTurno().getId())));
                d.descansan().forEach(e -> celdas.add(new Asignacion(d.fecha(), e.getId(), null)));
            }
            Set<String> dobles = programacionService.clavesDobleTurno(semana.get(0).fecha(), semana.get(6).fecha());
            for (Aviso a : programacionService.avisos(semana.get(0).fecha(), celdas, dobles)) {
                if (a.mensaje().startsWith("Falta gente") && !a.fecha().isBefore(desde) && !a.fecha().isAfter(hasta)) {
                    falta.add(a.fecha());
                }
            }
        }
        return falta;
    }

    private List<FilaMapa> mapa(List<DiaProgramado> dias, List<LocalDate> fechas, Map<Long, Set<LocalDate>> sinTrabajo,
            LocalDate desde, LocalDate hasta) {
        Map<Long, Empleado> personas = new LinkedHashMap<>();
        empleadoService.listarTodos().stream().sorted(Empleado.ORDEN_NOMINA)
                .filter(e -> e.vigenteEn(desde) || e.vigenteEn(hasta)).forEach(e -> personas.put(e.getId(), e));
        Map<String, String> codigo = new HashMap<>();
        Set<String> dobles = programacionService.clavesDobleTurno(desde, hasta);
        for (DiaProgramado d : dias) {
            for (Programacion p : d.trabajan()) {
                personas.putIfAbsent(p.getEmpleado().getId(), p.getEmpleado());
                String clave = d.fecha() + "|" + p.getEmpleado().getId();
                codigo.put(clave, dobles.contains(clave) ? DOBLE : p.getTurno().getEtiqueta());
            }
            for (Empleado e : d.descansan()) {
                codigo.put(d.fecha() + "|" + e.getId(), DESCANSO);
            }
        }
        List<FilaMapa> filas = new ArrayList<>();
        for (Empleado e : personas.values()) {
            List<String> codigos = new ArrayList<>();
            Set<LocalDate> novedad = sinTrabajo.getOrDefault(e.getId(), Set.of());
            for (LocalDate f : fechas) {
                codigos.add(novedad.contains(f) ? NOVEDAD : codigo.getOrDefault(f + "|" + e.getId(), ""));
            }
            if (codigos.stream().anyMatch(c -> !c.isEmpty())) {
                filas.add(new FilaMapa(primerNombre(e.getNombre()), codigos));
            }
        }
        return filas;
    }

    private String conclusionTurnos(List<Puesto> noches, Set<LocalDate> faltaGente) {
        StringBuilder sb = new StringBuilder();
        if (noches.size() >= 2) {
            Puesto mas = noches.get(0);
            Puesto menos = noches.get(noches.size() - 1);
            if (mas.valor() - menos.valor() >= 2) {
                sb.append(menos.nombre()).append(" hizo ").append(menos.texto()).append(" y ").append(mas.nombre())
                        .append(' ').append(mas.texto()).append(": conviene equilibrar las noches. ");
            } else {
                sb.append("Las noches están repartidas de forma pareja. ");
            }
        }
        if (faltaGente.isEmpty()) {
            sb.append("Todos los días tuvieron la gente completa.");
        } else {
            List<Integer> dias = faltaGente.stream().sorted().map(LocalDate::getDayOfMonth).toList();
            sb.append(dias.size() == 1 ? "El día " + dias.get(0) + " faltó gente."
                    : "Los días " + unir(dias) + " faltó gente.");
        }
        return sb.toString().trim();
    }

    private static List<Puesto> ranking(List<FilaReparto> filas, ToDoubleFunction<FilaReparto> valor,
            DoubleFunction<String> texto) {
        return filas.stream().map(f -> new Puesto(primerNombre(f.empleado().getNombre()), valor.applyAsDouble(f),
                texto.apply(valor.applyAsDouble(f)))).filter(p -> p.valor() > 0)
                .sorted(Comparator.comparingDouble(Puesto::valor).reversed()).toList();
    }

    // ==================== TEXTOS ====================

    static long extras(Resultado r) {
        return r.horasExtraDiurnas() + r.horasExtraNocturnas() + r.recargoNocturno() + r.recargoDominicalDiurno()
                + r.recargoDominicalNocturno();
    }

    private static long suma(List<Recibo> recibos, ToLongFunction<Resultado> campo) {
        return recibos.stream().mapToLong(r -> campo.applyAsLong(r.resultado())).sum();
    }

    /** «▲ 6,1 % frente a la 2.ª quincena de noviembre». */
    static String variacion(long actual, long anterior, String etiquetaAnterior) {
        if (anterior <= 0) {
            return "Sin datos de la " + etiquetaAnterior;
        }
        double pct = (actual - anterior) * 100.0 / anterior;
        if (Math.abs(pct) < 0.05) {
            return "= igual que la " + etiquetaAnterior;
        }
        return (pct > 0 ? "▲ " : "▼ ") + decimal(Math.abs(pct)) + " % frente a la " + etiquetaAnterior;
    }

    private static String variacionNeutra(long actual, long anterior, String anteriorTexto) {
        if (anterior <= 0) {
            return "Sin datos de " + anteriorTexto;
        }
        double pct = (actual - anterior) * 100.0 / anterior;
        if (Math.abs(pct) < 0.05) {
            return "= igual que " + anteriorTexto;
        }
        return (pct > 0 ? "▲ " : "▼ ") + decimal(Math.abs(pct)) + " % frente a " + anteriorTexto;
    }

    /** Para costos: subir es rojo y bajar verde. */
    static Tono tono(long actual, long anterior) {
        if (anterior <= 0 || actual == anterior) {
            return Tono.NEUTRO;
        }
        return actual > anterior ? Tono.SUBE : Tono.BAJA;
    }

    /** «2.ª quincena de noviembre». */
    static String etiquetaQuincena(YearMonth mes, int quincena) {
        return (quincena == 1 ? "1.ª" : "2.ª") + " quincena de " + mes.getMonth().getDisplayName(TextStyle.FULL, ES);
    }

    /** «1.ª dic». */
    static String etiquetaCorta(YearMonth mes, int quincena) {
        return (quincena == 1 ? "1.ª " : "2.ª ")
                + mes.getMonth().getDisplayName(TextStyle.SHORT, ES).replace(".", "");
    }

    private static String nombreMes(YearMonth mes) {
        String n = mes.getMonth().getDisplayName(TextStyle.FULL, ES);
        return Character.toUpperCase(n.charAt(0)) + n.substring(1) + " " + mes.getYear();
    }

    public static String pesos(long valor) {
        return "$ " + new DecimalFormat("#,##0", DecimalFormatSymbols.getInstance(ES)).format(valor);
    }

    private static String decimal(double v) {
        return new DecimalFormat("0.#", DecimalFormatSymbols.getInstance(ES)).format(v);
    }

    private static String horas(int minutos) {
        return horasTexto(minutos / 60.0);
    }

    private static String horasTexto(double h) {
        return new DecimalFormat("#,##0.#", DecimalFormatSymbols.getInstance(ES)).format(h);
    }

    private static String unir(List<Integer> dias) {
        if (dias.size() == 1) {
            return String.valueOf(dias.get(0));
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < dias.size(); i++) {
            if (i > 0) {
                sb.append(i == dias.size() - 1 ? " y " : ", ");
            }
            sb.append(dias.get(i));
        }
        return sb.toString();
    }

    private static String primerNombre(String nombre) {
        String limpio = nombre == null ? "" : nombre.trim();
        if (limpio.isEmpty()) {
            return "?";
        }
        String p = limpio.split("\\s+")[0];
        return p.substring(0, 1).toUpperCase(ES) + p.substring(1).toLowerCase(ES);
    }
}
