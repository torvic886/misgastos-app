package com.misgastos.service;

import com.itextpdf.layout.borders.Border;
import com.itextpdf.layout.borders.DashedBorder;
import com.itextpdf.layout.borders.SolidBorder;
import com.itextpdf.layout.element.Cell;
import com.itextpdf.layout.element.Div;
import com.itextpdf.layout.properties.UnitValue;
import java.time.YearMonth;
import java.util.LinkedHashMap;
import com.itextpdf.layout.element.AreaBreak;
import com.itextpdf.layout.element.Table;
import com.itextpdf.layout.properties.AreaBreakType;
import com.itextpdf.layout.properties.TextAlignment;
import com.itextpdf.layout.properties.VerticalAlignment;
import com.misgastos.model.Empleado;
import com.misgastos.model.Novedad;
import com.misgastos.model.TipoNovedad;
import com.misgastos.service.HorasQuincenaService.Detalle;
import com.misgastos.service.HorasQuincenaService.DiaHoras;
import com.misgastos.service.NovedadesQuincena.Resumen;
import com.misgastos.service.diseno.Diseno;
import com.misgastos.service.diseno.PdfEstilo;
import com.misgastos.service.diseno.PdfEstilo.Fila;
import com.misgastos.service.diseno.TemaPdf;
import java.io.File;
import java.io.IOException;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * «Horas día por día» de Nómina (DEC-043): la tarjeta de cada persona en la quincena, como la de papel,
 * y su PDF. Los números salen de {@link HorasQuincenaService#detalle}, así que la suma de los días es la
 * fila de Horas por quincena. Solo lee; el PDF se escribe en el archivo que se elija.
 */
@Service
@Transactional(readOnly = true)
public class HorasDiaService {

    private static final Logger log = LoggerFactory.getLogger(HorasDiaService.class);
    /** Días de cada quincena, aunque haya descansos (como Horas por quincena). */
    private static final int DIAS_QUINCENA = 15;
    private static final String[] DIAS = { "Lun", "Mar", "Mié", "Jue", "Vie", "Sáb", "Dom" };
    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("h:mm a", Locale.US);
    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    /**
     * Una fila de la tarjeta. {@code tipo}: TURNO, DESCANSO, NOVEDAD (incapacidad, permiso... ese día no
     * se paga el turno) o SIN_TURNO. RN incluye la noche de las extra (HEN), como la tabla en papel.
     */
    public record FilaDia(LocalDate fecha, String dia, boolean domingoOFestivo, String tipo, String turno,
            String etiqueta, String entrada, String salida, int minTotal, int minRN, int minHED, int minHEN,
            int minHDF, int minHFN, String nota) {
    }

    public record Tarjeta(Empleado empleado, LocalDate desde, LocalDate hasta, int diasTrabajados, int turnos,
            List<LocalDate> descansos, List<FilaDia> filas, int minTotal, int minRN, int minHED, int minHEN,
            int minHDF, int minHFN) {
    }

    private final HorasQuincenaService horasService;
    private final FestivoService festivoService;
    private final NovedadService novedadService;
    private final ProgramacionService programacionService;

    public HorasDiaService(HorasQuincenaService horasService, FestivoService festivoService,
            NovedadService novedadService, ProgramacionService programacionService) {
        this.horasService = horasService;
        this.festivoService = festivoService;
        this.novedadService = novedadService;
        this.programacionService = programacionService;
    }

    /** Las tarjetas de todos, en el orden de la nómina. */
    public List<Tarjeta> tarjetas(LocalDate desde, LocalDate hasta) {
        Set<LocalDate> festivos = festivoService.fechasEntre(desde, hasta);
        List<Novedad> novedades = novedadService.listarEntre(desde, hasta);
        Map<Long, Resumen> resumenes = NovedadesQuincena.resumir(novedades, desde, hasta);
        Map<Long, List<LocalDate>> dobles = programacionService.doblesTurnoEntre(desde, hasta);
        List<Tarjeta> tarjetas = new ArrayList<>();
        for (Detalle d : horasService.detalle(desde, hasta)) {
            Long id = d.fila().empleado().getId();
            tarjetas.add(armar(d, desde, hasta, festivos, novedadesDe(novedades, id),
                    resumenes.getOrDefault(id, Resumen.VACIO), dobles.getOrDefault(id, List.of())));
        }
        log.debug("Tarjetas de horas del {} al {}: {}", desde, hasta, tarjetas.size());
        return tarjetas;
    }

    static Tarjeta armar(Detalle d, LocalDate desde, LocalDate hasta, Set<LocalDate> festivos,
            List<Novedad> novedades, Resumen resumen, List<LocalDate> dobles) {
        List<FilaDia> filas = new ArrayList<>();
        Set<LocalDate> descansos = Set.copyOf(d.fila().descansos());
        int[] t = new int[7];
        // Un turno del día anterior que pasa la medianoche (regla de la ley) va primero
        for (DiaHoras h : d.dias()) {
            if (h.fecha().isBefore(desde)) {
                filas.add(filaTurno(h, festivos, novedades, dobles, t));
            }
        }
        for (LocalDate f = desde; !f.isAfter(hasta); f = f.plusDays(1)) {
            final LocalDate dia = f;
            List<DiaHoras> delDia = d.dias().stream().filter(h -> h.fecha().equals(dia)).toList();
            if (!delDia.isEmpty()) {
                delDia.forEach(h -> filas.add(filaTurno(h, festivos, novedades, dobles, t)));
                continue;
            }
            boolean especial = esEspecial(dia, festivos);
            String novedad = novedadQueImpide(novedades, dia);
            if (novedad != null) {
                filas.add(sinHoras(dia, especial, "NOVEDAD", novedad));
            } else if (descansos.contains(dia)) {
                filas.add(sinHoras(dia, especial, "DESCANSO", "Descanso"));
            } else {
                filas.add(sinHoras(dia, especial, "SIN_TURNO", "Sin turno"));
            }
        }
        int diasTrabajados = Math.max(0, DIAS_QUINCENA - resumen.diasDescontados());
        return new Tarjeta(d.fila().empleado(), desde, hasta, diasTrabajados, d.fila().diasConTurno(),
                new ArrayList<>(d.fila().descansos()), filas, t[0], t[1], t[2], t[3], t[4], t[5]);
    }

    private static FilaDia filaTurno(DiaHoras h, Set<LocalDate> festivos, List<Novedad> novedades,
            List<LocalDate> dobles, int[] t) {
        int rn = h.minRN() + h.minHEN();
        t[0] += h.minTotal();
        t[1] += rn;
        t[2] += h.minHED();
        t[3] += h.minHEN();
        t[4] += h.minHDF();
        t[5] += h.minHFN();
        List<String> notas = new ArrayList<>();
        if (dobles.contains(h.fecha())) {
            notas.add(ProgramacionService.MOTIVO_DOBLE);
        }
        String otras = novedadesSinImpedir(novedades, h.fecha());
        if (!otras.isEmpty()) {
            notas.add(otras);
        }
        return new FilaDia(h.fecha(), etiquetaDia(h.fecha(), festivos), esEspecial(h.fecha(), festivos), "TURNO",
                h.turno(), h.etiqueta(), hora(h.entrada()), hora(h.salida()), h.minTotal(), rn, h.minHED(),
                h.minHEN(), h.minHDF(), h.minHFN(), String.join(" · ", notas));
    }

    private static FilaDia sinHoras(LocalDate dia, boolean especial, String tipo, String texto) {
        return new FilaDia(dia, etiquetaDia(dia, Set.of()) + (especial && dia.getDayOfWeek().getValue() != 7
                ? " · festivo" : ""), especial, tipo, texto, "", "", "", 0, 0, 0, 0, 0, 0, "");
    }

    private static boolean esEspecial(LocalDate dia, Set<LocalDate> festivos) {
        return dia.getDayOfWeek().getValue() == 7 || festivos.contains(dia);
    }

    /** "Dom 1", "Lun 2 · festivo". */
    static String etiquetaDia(LocalDate dia, Set<LocalDate> festivos) {
        return DIAS[dia.getDayOfWeek().getValue() - 1] + " " + dia.getDayOfMonth()
                + (festivos.contains(dia) ? " · festivo" : "");
    }

    /** "8:30 am", "12:30 am". */
    static String hora(LocalTime hora) {
        return hora == null ? "" : HORA.format(hora).toLowerCase(Locale.ROOT);
    }

    private static List<Novedad> novedadesDe(List<Novedad> novedades, Long empleadoId) {
        return novedades.stream().filter(n -> n.getEmpleado() != null && empleadoId.equals(n.getEmpleado().getId()))
                .toList();
    }

    private static String novedadQueImpide(List<Novedad> novedades, LocalDate dia) {
        for (Novedad n : novedades) {
            TipoNovedad tipo = TipoNovedad.deNombre(n.getTipo());
            if (tipo != null && tipo.impideTrabajar() && cubre(n, dia)) {
                return tipo.getEtiqueta();
            }
        }
        return null;
    }

    private static String novedadesSinImpedir(List<Novedad> novedades, LocalDate dia) {
        return novedades.stream().filter(n -> cubre(n, dia)).map(n -> TipoNovedad.deNombre(n.getTipo()))
                .filter(t -> t != null && !t.impideTrabajar()).map(TipoNovedad::getEtiqueta).distinct()
                .collect(Collectors.joining(", "));
    }

    private static boolean cubre(Novedad n, LocalDate dia) {
        return !dia.isBefore(n.getFechaDesde()) && !dia.isAfter(n.getFechaHasta());
    }

    // ==================== PDF ====================

    /** Los PDF de horas usan el mismo verde de los informes (DEC-108). */
    private static final TemaPdf TEMA = TemaPdf.VERDE;

    /** Letra y relleno de las filas: una quincena (dos personas lado a lado) y el mes (dos quincenas apiladas). */
    private static final float TAM_QUINCENA = 8f;
    private static final float RELLENO_QUINCENA = 2.6f;
    private static final float TAM_MES = 6f;
    private static final float RELLENO_MES = 0.9f;
    private static final float[] ANCHOS = { 17, 9, 10, 10, 9, 9, 9, 9, 9, 9 };
    private static final int[] FONDO_DOMINGO = { 253, 244, 243 };
    private static final String PIE = "Rojo = domingo o festivo · RN incluye la noche de las horas extra (HEN) · "
            + "Horas en decimales (0,5 = 30 min) · ×2 = doble turno";

    /**
     * Una quincena: hoja carta acostada con dos personas lado a lado, en el orden de la nómina (DEC-043).
     * False si no hay a quién exportar.
     */
    public boolean exportarPdf(LocalDate desde, LocalDate hasta, Collection<Long> empleados, File archivo)
            throws IOException {
        List<Tarjeta> elegidas = tarjetas(desde, hasta).stream()
                .filter(t -> empleados.contains(t.empleado().getId())).toList();
        if (elegidas.isEmpty()) {
            return false;
        }
        try (PdfEstilo pdf = new PdfEstilo(archivo.getAbsolutePath(),
                "Horas por día · " + quincenaTexto(desde, hasta), true)) {
            pdf.tema(TEMA);
            pdf.tamTabla(TAM_QUINCENA);
            pdf.rellenoFila(RELLENO_QUINCENA);
            for (int i = 0; i < elegidas.size(); i += 2) {
                if (i > 0) {
                    pdf.documento().add(new AreaBreak(AreaBreakType.NEXT_PAGE));
                }
                Div der = i + 1 < elegidas.size() ? columnaQuincena(pdf, elegidas.get(i + 1)) : null;
                pdf.documento().add(dosColumnas(columnaQuincena(pdf, elegidas.get(i)), der));
                pdf.documento().add(pdf.parrafoNormal(PIE, 6.5f, TEMA.suave()).setMarginTop(8));
            }
        }
        log.info("PDF de horas por día exportado");
        log.debug("PDF de horas por día: {} personas, del {} al {}", elegidas.size(), desde, hasta);
        return true;
    }

    /**
     * El mes completo: hoja carta acostada con dos personas lado a lado; cada una con la primera quincena
     * arriba, la segunda abajo y el resumen del mes al final (DEC-043). False si no hay a quién exportar.
     */
    public boolean exportarPdfMes(YearMonth mes, Collection<Long> empleados, File archivo) throws IOException {
        HorasQuincenaService.Quincena q1 = HorasQuincenaService.quincena(mes, 1);
        HorasQuincenaService.Quincena q2 = HorasQuincenaService.quincena(mes, 2);
        Map<Long, Tarjeta> primera = porEmpleado(tarjetas(q1.desde(), q1.hasta()));
        Map<Long, Tarjeta> segunda = porEmpleado(tarjetas(q2.desde(), q2.hasta()));
        // En el orden de la nómina: los de la primera quincena y después los que solo están en la segunda
        List<Empleado> personas = new ArrayList<>();
        primera.values().forEach(t -> personas.add(t.empleado()));
        segunda.values().stream().filter(t -> !primera.containsKey(t.empleado().getId()))
                .forEach(t -> personas.add(t.empleado()));
        List<Empleado> elegidas = personas.stream().filter(e -> empleados.contains(e.getId())).toList();
        if (elegidas.isEmpty()) {
            return false;
        }
        try (PdfEstilo pdf = new PdfEstilo(archivo.getAbsolutePath(),
                "Horas por día · " + Diseno.nombreMes(mes.getMonthValue()).toLowerCase(Locale.ROOT) + " " + mes.getYear() + " · mes completo", true)) {
            pdf.tema(TEMA);
            pdf.tamTabla(TAM_MES);
            pdf.rellenoFila(RELLENO_MES);
            for (int i = 0; i < elegidas.size(); i += 2) {
                if (i > 0) {
                    pdf.documento().add(new AreaBreak(AreaBreakType.NEXT_PAGE));
                }
                Empleado a = elegidas.get(i);
                Div izq = columnaMes(pdf, a, q1, q2, primera.get(a.getId()), segunda.get(a.getId()));
                Div der = null;
                if (i + 1 < elegidas.size()) {
                    Empleado b = elegidas.get(i + 1);
                    der = columnaMes(pdf, b, q1, q2, primera.get(b.getId()), segunda.get(b.getId()));
                }
                pdf.documento().add(dosColumnas(izq, der));
                pdf.documento().add(pdf.parrafoNormal(PIE, 5.5f, TEMA.suave()).setMarginTop(3));
            }
        }
        log.info("PDF de horas por día del mes exportado");
        log.debug("PDF de horas por día del mes {}: {} personas", mes, elegidas.size());
        return true;
    }

    // ==================== RESUMEN COMO LA TABLA (DEC-048) ====================

    /** Una fila de la tabla «Horas por quincena»: RN con HEN incluida, como el papel. */
    public record FilaResumen(Empleado empleado, int diasTrabajados, int minRN, int minHED, int minHEN, int minHDF,
            int minHFN, String observaciones, int turnos, int descansos) {
    }

    /** Las filas de la tabla de Horas por quincena, en el orden de la nómina. */
    public List<FilaResumen> resumen(LocalDate desde, LocalDate hasta) {
        Map<Long, Resumen> resumenes = NovedadesQuincena.resumir(novedadService.listarEntre(desde, hasta), desde, hasta);
        Map<Long, List<LocalDate>> dobles = programacionService.doblesTurnoEntre(desde, hasta);
        List<FilaResumen> filas = new ArrayList<>();
        for (Tarjeta t : tarjetas(desde, hasta)) {
            Long id = t.empleado().getId();
            filas.add(new FilaResumen(t.empleado(), t.diasTrabajados(), t.minRN(), t.minHED(), t.minHEN(), t.minHDF(),
                    t.minHFN(), observaciones(resumenes.getOrDefault(id, Resumen.VACIO).observaciones(),
                            dobles.getOrDefault(id, List.of())), t.turnos(), t.descansos().size()));
        }
        return filas;
    }

    /** «13 turnos · 1 descanso». */
    public static String turnosYDescansos(int turnos, int descansos) {
        return turnos + (turnos == 1 ? " turno · " : " turnos · ") + descansos
                + (descansos == 1 ? " descanso" : " descansos");
    }

    /** Las novedades de la quincena y, si dobló, «Doble turno 24/12, 31/12». */
    public static String observaciones(String novedades, List<LocalDate> dobles) {
        String doble = dobles.isEmpty() ? "" : "Doble turno " + dobles.stream()
                .map(d -> String.format("%02d/%02d", d.getDayOfMonth(), d.getMonthValue()))
                .collect(Collectors.joining(", "));
        if (novedades == null || novedades.isBlank()) {
            return doble;
        }
        return doble.isEmpty() ? novedades : novedades + "; " + doble;
    }

    /**
     * La tabla de Horas por quincena en PDF (DEC-048). {@code quincena} 1 o 2; 0 = el mes completo, con las
     * dos quincenas (cada una con sus fechas) y el total del mes. False si no hay a quién exportar.
     */
    public boolean exportarResumenPdf(YearMonth mes, int quincena, Collection<Long> empleados, File archivo)
            throws IOException {
        HorasQuincenaService.Quincena q1 = HorasQuincenaService.quincena(mes, 1);
        HorasQuincenaService.Quincena q2 = HorasQuincenaService.quincena(mes, 2);
        String nombreMes = Diseno.nombreMes(mes.getMonthValue()).toLowerCase(Locale.ROOT) + " " + mes.getYear();
        List<List<FilaResumen>> bloques = new ArrayList<>();
        List<String> titulos = new ArrayList<>();
        if (quincena != 2) {
            bloques.add(elegidas(resumen(q1.desde(), q1.hasta()), empleados));
            titulos.add("Primera quincena · del " + FECHA.format(q1.desde()) + " al " + FECHA.format(q1.hasta()));
        }
        if (quincena != 1) {
            bloques.add(elegidas(resumen(q2.desde(), q2.hasta()), empleados));
            titulos.add("Segunda quincena · del " + FECHA.format(q2.desde()) + " al " + FECHA.format(q2.hasta()));
        }
        if (bloques.stream().allMatch(List::isEmpty)) {
            return false;
        }
        String subtitulo = quincena == 0
                ? "Mes completo de " + nombreMes + " · del " + FECHA.format(q1.desde()) + " al " + FECHA.format(q2.hasta())
                : titulos.get(0).replace(" quincena · ", " quincena de " + nombreMes + " · ");
        try (PdfEstilo pdf = new PdfEstilo(archivo.getAbsolutePath(), "Horas por quincena · " + nombreMes, true)) {
            pdf.tema(TEMA);
            pdf.titulo("Horas por quincena", subtitulo);
            for (int i = 0; i < bloques.size(); i++) {
                pdf.seccion(titulos.get(i));
                if (bloques.get(i).isEmpty()) {
                    pdf.nota("Sin datos en esta quincena");
                } else {
                    pdf.documento().add(tablaResumen(pdf, bloques.get(i), "Total del equipo", quincena != 0));
                }
            }
            if (quincena == 0) {
                pdf.seccion("Total del mes · del " + FECHA.format(q1.desde()) + " al " + FECHA.format(q2.hasta()));
                // Completa en una página: si no cabe debajo de las quincenas, pasa entera a la siguiente
                pdf.documento().add(tablaResumen(pdf, sumarMes(bloques.get(0), bloques.get(1)), "Total del mes", false)
                        .setKeepTogether(true));
            }
            pdf.nota("«Días trabajados» = 15 menos los días de incapacidad, vacaciones, permiso o falta. "
                    + "RN incluye la noche de las horas extra (HEN). HED y HEN son las horas que pasan de 7 en cada "
                    + "turno; los domingos y festivos quedan en HDF y HFN. Horas en decimales (0,5 = 30 min).");
        }
        log.info("PDF de horas por quincena exportado");
        log.debug("PDF de horas por quincena: {} quincena {}, {} personas", mes, quincena, empleados.size());
        return true;
    }

    private static List<FilaResumen> elegidas(List<FilaResumen> filas, Collection<Long> empleados) {
        return filas.stream().filter(f -> empleados.contains(f.empleado().getId())).toList();
    }

    /** Suma por persona las dos quincenas, en el orden de la nómina; las observaciones se unen con su quincena. */
    static List<FilaResumen> sumarMes(List<FilaResumen> primera, List<FilaResumen> segunda) {
        Map<Long, FilaResumen> suma = new LinkedHashMap<>();
        for (FilaResumen f : primera) {
            suma.put(f.empleado().getId(), conQuincena(f, "1.ª"));
        }
        for (FilaResumen f : segunda) {
            FilaResumen g = conQuincena(f, "2.ª");
            suma.merge(f.empleado().getId(), g, (a, b) -> new FilaResumen(a.empleado(),
                    a.diasTrabajados() + b.diasTrabajados(), a.minRN() + b.minRN(), a.minHED() + b.minHED(),
                    a.minHEN() + b.minHEN(), a.minHDF() + b.minHDF(), a.minHFN() + b.minHFN(),
                    a.observaciones().isEmpty() ? b.observaciones()
                            : b.observaciones().isEmpty() ? a.observaciones()
                                    : a.observaciones() + " · " + b.observaciones(),
                    a.turnos() + b.turnos(), a.descansos() + b.descansos()));
        }
        return new ArrayList<>(suma.values());
    }

    private static FilaResumen conQuincena(FilaResumen f, String quincena) {
        String obs = f.observaciones() == null || f.observaciones().isBlank() ? ""
                : quincena + ": " + f.observaciones();
        return new FilaResumen(f.empleado(), f.diasTrabajados(), f.minRN(), f.minHED(), f.minHEN(), f.minHDF(),
                f.minHFN(), obs, f.turnos(), f.descansos());
    }

    /** {@code conTurnos}: turnos y descansos debajo del nombre; en el mes completo no, para que quepan las quincenas. */
    private Table tablaResumen(PdfEstilo pdf, List<FilaResumen> filas, String etiquetaTotal, boolean conTurnos) {
        TextAlignment izq = TextAlignment.LEFT;
        TextAlignment cen = TextAlignment.CENTER;
        Table tabla = new Table(UnitValue.createPercentArray(new float[] { 21, 10, 8, 9, 10, 10, 11, 21 }))
                .useAllAvailableWidth().setMarginBottom(4);
        String[] columnas = { "Empleado", "Días trabajados", "RN", "HED", "HEN", "HDF", "HFN", "Observaciones" };
        String[] significado = { "", "", "Noche", "Extra de día", "Extra de noche", "Festivo de día",
                "Festivo de noche", "" };
        for (int i = 0; i < columnas.length; i++) {
            Cell encabezado = pdf.celdaEncabezadoCompacta(columnas[i], i == 0 || i == 7 ? izq : cen);
            if (!significado[i].isEmpty()) {
                encabezado.add(pdf.parrafoNormal(significado[i], 6.5f, TEMA.destacado()));
            }
            tabla.addHeaderCell(encabezado.setVerticalAlignment(VerticalAlignment.MIDDLE));
        }
        int[] total = new int[6];
        boolean zebra = false;
        for (FilaResumen f : filas) {
            Fila tipo = zebra ? Fila.ZEBRA : Fila.DATO;
            int[] v = { f.diasTrabajados(), f.minRN(), f.minHED(), f.minHEN(), f.minHDF(), f.minHFN() };
            Cell nombre = pdf.celda(f.empleado().getNombre(), izq, tipo);
            if (conTurnos) {
                nombre.add(pdf.parrafoNormal(turnosYDescansos(f.turnos(), f.descansos()), 6.5f, TEMA.suave()));
            }
            tabla.addCell(nombre);
            tabla.addCell(pdf.celda(String.valueOf(v[0]), cen, tipo));
            for (int k = 1; k < 6; k++) {
                tabla.addCell(pdf.celda(horas(v[k]), cen, tipo));
            }
            tabla.addCell(pdf.celda(f.observaciones() == null ? "" : f.observaciones(), izq, tipo, TEMA.suave()));
            for (int k = 0; k < 6; k++) {
                total[k] += v[k];
            }
            zebra = !zebra;
        }
        tabla.addCell(pdf.celdaUnida(etiquetaTotal, izq, Fila.TOTAL, null, 2));
        for (int k = 1; k < 6; k++) {
            tabla.addCell(pdf.celda(horas(total[k]), cen, Fila.TOTAL));
        }
        tabla.addCell(pdf.celda("", izq, Fila.TOTAL));
        return tabla;
    }

    private static Map<Long, Tarjeta> porEmpleado(List<Tarjeta> tarjetas) {
        Map<Long, Tarjeta> mapa = new LinkedHashMap<>();
        tarjetas.forEach(t -> mapa.put(t.empleado().getId(), t));
        return mapa;
    }

    /** Dos columnas separadas por una línea punteada; la derecha puede ir vacía. */
    private static Table dosColumnas(Div izquierda, Div derecha) {
        Table t = new Table(UnitValue.createPercentArray(new float[] { 50, 50 })).useAllAvailableWidth();
        t.addCell(new Cell().add(izquierda).setBorder(Border.NO_BORDER).setPadding(0).setPaddingRight(10));
        Cell der = new Cell().setBorder(Border.NO_BORDER).setPadding(0).setPaddingLeft(10);
        if (derecha != null) {
            der.add(derecha).setBorderLeft(new DashedBorder(PdfEstilo.c(TEMA.linea()), 0.8f));
        }
        t.addCell(der);
        return t;
    }

    private Div columnaQuincena(PdfEstilo pdf, Tarjeta t) {
        Div d = new Div();
        d.add(pdf.parrafoNegrita(t.empleado().getNombre(), 12, TEMA.fuerte()));
        d.add(pdf.parrafoNormal(quincenaTexto(t.desde(), t.hasta()), 7.5f, TEMA.suave())
                .setPaddingBottom(3).setMarginBottom(4)
                .setBorderBottom(new SolidBorder(PdfEstilo.c(TEMA.encabezado()), 1.2f)));
        d.add(pdf.parrafoNormal(indicadores(t), 7.5f, TEMA.suave()).setMarginBottom(4));
        d.add(tablaDias(pdf, t, "Total"));
        return d;
    }

    private Div columnaMes(PdfEstilo pdf, Empleado e, HorasQuincenaService.Quincena q1,
            HorasQuincenaService.Quincena q2, Tarjeta primera, Tarjeta segunda) {
        Div d = new Div();
        d.add(pdf.parrafoNegrita(e.getNombre(), 10.5f, TEMA.fuerte()));
        d.add(pdf.parrafoNormal("Mes completo · del " + FECHA.format(q1.desde()) + " al " + FECHA.format(q2.hasta()),
                6.5f, TEMA.suave()).setPaddingBottom(2).setMarginBottom(3)
                .setBorderBottom(new SolidBorder(PdfEstilo.c(TEMA.encabezado()), 1.2f)));
        bloqueQuincena(pdf, d, "Primera quincena · 1 al 15", primera, "Total 1.ª quincena");
        bloqueQuincena(pdf, d, "Segunda quincena · 16 al " + q2.hasta().getDayOfMonth(), segunda,
                "Total 2.ª quincena");
        d.add(pdf.parrafoNegrita("RESUMEN DEL MES", 6.5f, TEMA.fuerte()).setMarginTop(5).setMarginBottom(1));
        d.add(resumenMes(pdf, primera, segunda));
        return d;
    }

    private void bloqueQuincena(PdfEstilo pdf, Div d, String titulo, Tarjeta t, String etiquetaTotal) {
        String extra = t == null ? "" : "   Turnos " + t.turnos() + " · Descansos " + descansos(t);
        d.add(pdf.parrafoNegrita(titulo + extra, 6.5f, TEMA.encabezado()).setMarginTop(3).setMarginBottom(1));
        if (t == null) {
            d.add(pdf.parrafoNormal("Sin datos en esta quincena", 6.5f, TEMA.suave()));
            return;
        }
        d.add(tablaDias(pdf, t, etiquetaTotal));
    }

    /** Día, turno, entrada, salida y horas por clase; descansos y novedades a lo ancho; fila de total. */
    private Table tablaDias(PdfEstilo pdf, Tarjeta t, String etiquetaTotal) {
        TextAlignment izq = TextAlignment.LEFT;
        TextAlignment cen = TextAlignment.CENTER;
        Table tabla = new Table(UnitValue.createPercentArray(ANCHOS)).useAllAvailableWidth();
        String[] columnas = { "Día", "Turno", "Entrada", "Salida", "Horas", "RN", "HED", "HEN", "HDF", "HFN" };
        for (int i = 0; i < columnas.length; i++) {
            tabla.addHeaderCell(pdf.celdaEncabezadoCompacta(columnas[i], i == 0 ? izq : cen));
        }
        boolean zebra = false;
        for (FilaDia f : t.filas()) {
            Fila tipo = zebra ? Fila.ZEBRA : Fila.DATO;
            List<Cell> fila = new ArrayList<>();
            fila.add(pdf.celda(diaCorto(f.dia()), izq, tipo, f.domingoOFestivo() ? Diseno.NEGATIVO : Diseno.TINTA));
            if (!"TURNO".equals(f.tipo())) {
                fila.add(pdf.celdaUnida(f.turno(), izq, tipo, TEMA.suave(), 9));
            } else {
                fila.add(pdf.celda(turnoCorto(f), cen, tipo));
                fila.add(pdf.celda(horaCorta(f.entrada()), cen, tipo));
                fila.add(pdf.celda(horaCorta(f.salida()), cen, tipo));
                for (int m : new int[] { f.minTotal(), f.minRN(), f.minHED(), f.minHEN(), f.minHDF(), f.minHFN() }) {
                    fila.add(pdf.celda(m == 0 ? "–" : horas(m), cen, tipo, m == 0 ? Diseno.CERO : Diseno.TINTA));
                }
            }
            for (Cell c : fila) {
                if (f.domingoOFestivo()) {
                    c.setBackgroundColor(PdfEstilo.c(FONDO_DOMINGO));
                }
                tabla.addCell(c);
            }
            zebra = !zebra;
        }
        tabla.addCell(pdf.celdaUnida(etiquetaTotal, izq, Fila.TOTAL, null, 4));
        for (int m : new int[] { t.minTotal(), t.minRN(), t.minHED(), t.minHEN(), t.minHDF(), t.minHFN() }) {
            tabla.addCell(pdf.celda(horas(m), cen, Fila.TOTAL));
        }
        return tabla;
    }

    /** 1.ª quincena, 2.ª quincena y total del mes. */
    private Table resumenMes(PdfEstilo pdf, Tarjeta primera, Tarjeta segunda) {
        TextAlignment izq = TextAlignment.LEFT;
        TextAlignment cen = TextAlignment.CENTER;
        Table tabla = new Table(UnitValue.createPercentArray(new float[] { 20, 10, 9, 10, 9, 9, 9, 12, 12 }))
                .useAllAvailableWidth();
        String[] columnas = { "Quincena", "Días trab.", "Turnos", "Horas", "RN", "HED", "HEN", "HDF", "HFN" };
        for (int i = 0; i < columnas.length; i++) {
            tabla.addHeaderCell(pdf.celdaEncabezadoCompacta(columnas[i], i == 0 ? izq : cen));
        }
        int[] total = new int[8];
        filaResumen(pdf, tabla, "1.ª (1 al 15)", primera, total, Fila.DATO);
        filaResumen(pdf, tabla, "2.ª (16 al fin)", segunda, total, Fila.ZEBRA);
        tabla.addCell(pdf.celda("Total del mes", izq, Fila.TOTAL));
        tabla.addCell(pdf.celda(String.valueOf(total[0]), cen, Fila.TOTAL));
        tabla.addCell(pdf.celda(String.valueOf(total[1]), cen, Fila.TOTAL));
        for (int k = 2; k < 8; k++) {
            tabla.addCell(pdf.celda(horas(total[k]), cen, Fila.TOTAL));
        }
        return tabla;
    }

    private void filaResumen(PdfEstilo pdf, Table tabla, String etiqueta, Tarjeta t, int[] total, Fila tipo) {
        TextAlignment cen = TextAlignment.CENTER;
        int[] v = t == null ? new int[8] : new int[] { t.diasTrabajados(), t.turnos(), t.minTotal(), t.minRN(),
                t.minHED(), t.minHEN(), t.minHDF(), t.minHFN() };
        tabla.addCell(pdf.celda(etiqueta, TextAlignment.LEFT, tipo));
        tabla.addCell(pdf.celda(String.valueOf(v[0]), cen, tipo));
        tabla.addCell(pdf.celda(String.valueOf(v[1]), cen, tipo));
        for (int k = 2; k < 8; k++) {
            tabla.addCell(pdf.celda(horas(v[k]), cen, tipo));
        }
        for (int k = 0; k < 8; k++) {
            total[k] += v[k];
        }
    }

    private static String indicadores(Tarjeta t) {
        return "Días trabajados " + t.diasTrabajados() + "  ·  Turnos " + t.turnos() + "  ·  Descansos "
                + descansos(t) + "  ·  Horas " + horas(t.minTotal());
    }

    private static String descansos(Tarjeta t) {
        List<String> dias = t.descansos().stream().map(d -> String.valueOf(d.getDayOfMonth())).toList();
        if (dias.isEmpty()) {
            return "—";
        }
        return dias.size() == 1 ? dias.get(0)
                : String.join(", ", dias.subList(0, dias.size() - 1)) + " y " + dias.get(dias.size() - 1);
    }

    /** "Lun 2 · festivo" → "Lun 2 · fest." para que quepa en la columna. */
    static String diaCorto(String dia) {
        return dia.replace(" · festivo", " · fest.");
    }

    /** "8:30 am" → "8:30a". */
    static String horaCorta(String hora) {
        return hora == null ? "" : hora.replace(" am", "a").replace(" pm", "p");
    }

    /** "T1", "T2", "½"; con «×2» si ese día fue doble turno. */
    static String turnoCorto(FilaDia f) {
        String e = f.etiqueta() == null ? "" : f.etiqueta();
        String texto = e.matches("\\d+") ? "T" + e : e;
        return f.nota() != null && f.nota().contains(ProgramacionService.MOTIVO_DOBLE) ? texto + " ×2" : texto;
    }

    /** "Primera quincena · del 01/11/2026 al 15/11/2026". */
    public static String quincenaTexto(LocalDate desde, LocalDate hasta) {
        String nombre = desde.getDayOfMonth() == 1 ? "Primera quincena" : "Segunda quincena";
        return nombre + " · del " + FECHA.format(desde) + " al " + FECHA.format(hasta);
    }

    /** Minutos a horas con coma: 450 → "7,5". */
    public static String horas(int minutos) {
        double h = minutos / 60.0;
        String texto = h == Math.rint(h) ? String.valueOf((long) h)
                : String.valueOf(Math.round(h * 100) / 100.0).replace('.', ',');
        return texto.endsWith(",0") ? texto.substring(0, texto.length() - 2) : texto;
    }
}
