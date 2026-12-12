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
import com.misgastos.model.Empleado;
import com.misgastos.model.Novedad;
import com.misgastos.model.TipoNovedad;
import com.misgastos.service.HorasQuincenaService.Detalle;
import com.misgastos.service.HorasQuincenaService.DiaHoras;
import com.misgastos.service.NovedadesQuincena.Resumen;
import com.misgastos.service.diseno.Diseno;
import com.misgastos.service.diseno.PdfEstilo;
import com.misgastos.service.diseno.PdfEstilo.Fila;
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

    /** Letra y relleno de las filas: una quincena (dos personas lado a lado) y el mes (dos quincenas apiladas). */
    private static final float TAM_QUINCENA = 8f;
    private static final float RELLENO_QUINCENA = 2.6f;
    private static final float TAM_MES = 6f;
    private static final float RELLENO_MES = 0.9f;
    private static final float[] ANCHOS = { 17, 9, 10, 10, 9, 9, 9, 9, 9, 9 };
    private static final int[] FONDO_DOMINGO = { 253, 242, 248 };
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
            pdf.tamTabla(TAM_QUINCENA);
            pdf.rellenoFila(RELLENO_QUINCENA);
            for (int i = 0; i < elegidas.size(); i += 2) {
                if (i > 0) {
                    pdf.documento().add(new AreaBreak(AreaBreakType.NEXT_PAGE));
                }
                Div der = i + 1 < elegidas.size() ? columnaQuincena(pdf, elegidas.get(i + 1)) : null;
                pdf.documento().add(dosColumnas(columnaQuincena(pdf, elegidas.get(i)), der));
                pdf.documento().add(pdf.parrafoNormal(PIE, 6.5f, Diseno.TEXTO_SUAVE).setMarginTop(8));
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
                pdf.documento().add(pdf.parrafoNormal(PIE, 5.5f, Diseno.TEXTO_SUAVE).setMarginTop(3));
            }
        }
        log.info("PDF de horas por día del mes exportado");
        log.debug("PDF de horas por día del mes {}: {} personas", mes, elegidas.size());
        return true;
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
            der.add(derecha).setBorderLeft(new DashedBorder(PdfEstilo.c(Diseno.BORDE), 0.8f));
        }
        t.addCell(der);
        return t;
    }

    private Div columnaQuincena(PdfEstilo pdf, Tarjeta t) {
        Div d = new Div();
        d.add(pdf.parrafoNegrita(t.empleado().getNombre(), 12, Diseno.MEDIANOCHE));
        d.add(pdf.parrafoNormal(quincenaTexto(t.desde(), t.hasta()), 7.5f, Diseno.TEXTO_SUAVE)
                .setPaddingBottom(3).setMarginBottom(4)
                .setBorderBottom(new SolidBorder(PdfEstilo.c(Diseno.MARCA), 1.2f)));
        d.add(pdf.parrafoNormal(indicadores(t), 7.5f, Diseno.TEXTO_INDICADOR).setMarginBottom(4));
        d.add(tablaDias(pdf, t, "Total"));
        return d;
    }

    private Div columnaMes(PdfEstilo pdf, Empleado e, HorasQuincenaService.Quincena q1,
            HorasQuincenaService.Quincena q2, Tarjeta primera, Tarjeta segunda) {
        Div d = new Div();
        d.add(pdf.parrafoNegrita(e.getNombre(), 10.5f, Diseno.MEDIANOCHE));
        d.add(pdf.parrafoNormal("Mes completo · del " + FECHA.format(q1.desde()) + " al " + FECHA.format(q2.hasta()),
                6.5f, Diseno.TEXTO_SUAVE).setPaddingBottom(2).setMarginBottom(3)
                .setBorderBottom(new SolidBorder(PdfEstilo.c(Diseno.MARCA), 1.2f)));
        bloqueQuincena(pdf, d, "Primera quincena · 1 al 15", primera, "Total 1.ª quincena");
        bloqueQuincena(pdf, d, "Segunda quincena · 16 al " + q2.hasta().getDayOfMonth(), segunda,
                "Total 2.ª quincena");
        d.add(pdf.parrafoNegrita("RESUMEN DEL MES", 6.5f, Diseno.MEDIANOCHE).setMarginTop(5).setMarginBottom(1));
        d.add(resumenMes(pdf, primera, segunda));
        return d;
    }

    private void bloqueQuincena(PdfEstilo pdf, Div d, String titulo, Tarjeta t, String etiquetaTotal) {
        String extra = t == null ? "" : "   Turnos " + t.turnos() + " · Descansos " + descansos(t);
        d.add(pdf.parrafoNegrita(titulo + extra, 6.5f, Diseno.ACENTO).setMarginTop(3).setMarginBottom(1));
        if (t == null) {
            d.add(pdf.parrafoNormal("Sin datos en esta quincena", 6.5f, Diseno.TEXTO_SUAVE));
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
                fila.add(pdf.celdaUnida(f.turno(), izq, tipo, Diseno.TEXTO_SUAVE, 9));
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
        String[] columnas = { "Quincena", "Días trab.", "Turnos", "Horas", "RN", "HED", "HEN", "HDF 175%",
                "HFN 210%" };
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
