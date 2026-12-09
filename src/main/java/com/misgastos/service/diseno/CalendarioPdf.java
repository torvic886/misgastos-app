package com.misgastos.service.diseno;

import com.itextpdf.io.font.constants.StandardFonts;
import com.itextpdf.kernel.font.PdfFont;
import com.itextpdf.kernel.font.PdfFontFactory;
import com.itextpdf.kernel.geom.PageSize;
import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.kernel.pdf.PdfWriter;
import com.itextpdf.kernel.pdf.canvas.PdfCanvas;
import com.itextpdf.layout.Document;
import com.itextpdf.layout.borders.Border;
import com.itextpdf.layout.borders.SolidBorder;
import com.itextpdf.layout.element.Cell;
import com.itextpdf.layout.element.Div;
import com.itextpdf.layout.element.Paragraph;
import com.itextpdf.layout.element.Table;
import com.itextpdf.layout.element.Text;
import com.itextpdf.layout.properties.BorderRadius;
import com.itextpdf.layout.properties.TextAlignment;
import com.itextpdf.layout.properties.UnitValue;
import com.itextpdf.layout.properties.VerticalAlignment;

import java.io.File;
import java.io.IOException;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.TextStyle;
import java.util.List;
import java.util.Locale;

/**
 * PDF del calendario de turnos del mes, en blanco y negro y con el mismo estilo del
 * comprobante de nómina: encabezado, resumen, cuadrícula de lunes a domingo y leyenda.
 * Solo presenta: los datos llegan ya armados (CalendarioExportService).
 */
public final class CalendarioPdf {

    private static final int[] NEGRO = { 20, 20, 20 };
    private static final int[] GRIS = { 233, 233, 233 };
    private static final int[] GRIS_CLARO = { 246, 246, 246 };
    private static final int[] LINEA = { 140, 140, 140 };
    private static final int[] SUAVE = { 95, 95, 95 };
    private static final int[] BLANCO = { 255, 255, 255 };
    private static final Locale ES = new Locale("es", "CO");
    private static final String[] DIAS = { "LUNES", "MARTES", "MIÉRCOLES", "JUEVES", "VIERNES", "SÁBADO",
            "DOMINGO" };

    /** Una persona en una franja; la encargada va en negrita. */
    public record Persona(String nombre, boolean encargada) {
    }

    /** Quienes trabajan un turno ese día. etiqueta: "T1", "T2" o "½". */
    public record Franja(String etiqueta, List<Persona> personas) {
    }

    /** Un día del mes. nota: nombre del festivo, o null. */
    public record Dia(LocalDate fecha, boolean domingoOFestivo, String nota, boolean recaudo,
            List<Franja> franjas, List<String> descansan) {
    }

    /** Un turno de la leyenda: "T1", "Turno 1", "08:30 – 16:00". */
    public record TurnoLeyenda(String etiqueta, String nombre, String horario) {
    }

    /** Un dato del resumen: "Empleados", "5". */
    public record Dato(String titulo, String valor) {
    }

    /** Todo lo que se dibuja. dias: solo los del mes, en orden. */
    public record Calendario(YearMonth mes, List<Dia> dias, List<Dato> resumen, List<TurnoLeyenda> turnos,
            boolean hayRecaudo) {

        /** True si ningún día del mes tiene turnos ni descansos guardados. */
        public boolean vacio() {
            return dias.stream().allMatch(d -> d.franjas().isEmpty() && d.descansan().isEmpty());
        }
    }

    private record Fuentes(PdfFont normal, PdfFont negrita, PdfFont cursiva) {
    }

    private CalendarioPdf() {
    }

    /** Dibuja el calendario en una hoja carta horizontal (sigue en otra hoja si no cabe). */
    public static void generar(Calendario cal, File archivo) throws IOException {
        if (cal == null || cal.mes() == null) {
            throw new IllegalArgumentException("No hay calendario para exportar");
        }
        PageSize hoja = PageSize.LETTER.rotate();
        PdfDocument pdf = new PdfDocument(new PdfWriter(archivo));
        pdf.getDocumentInfo().setTitle("Calendario de turnos " + nombreMes(cal.mes()));
        pdf.getDocumentInfo().setCreator(Diseno.APP);
        try (Document doc = new Document(pdf, hoja)) {
            doc.setMargins(32, 36, 28, 36);
            Fuentes f = new Fuentes(PdfFontFactory.createFont(StandardFonts.HELVETICA),
                    PdfFontFactory.createFont(StandardFonts.HELVETICA_BOLD),
                    PdfFontFactory.createFont(StandardFonts.HELVETICA_OBLIQUE));

            LocalDate primero = cal.mes().atDay(1);
            LocalDate ultimo = cal.mes().atEndOfMonth();
            doc.add(encabezado(f, nombreMes(cal.mes()),
                    Diseno.fecha(primero) + " al " + Diseno.fecha(ultimo)));
            doc.add(resumen(f, cal.resumen()).setMarginTop(8).setMarginBottom(8));
            doc.add(cuadricula(f, cal));
            doc.add(leyenda(f, cal).setMarginTop(6));

            // Marco alrededor de cada hoja, como el comprobante
            for (int i = 1; i <= pdf.getNumberOfPages(); i++) {
                new PdfCanvas(pdf.getPage(i)).setStrokeColor(PdfEstilo.c(NEGRO)).setLineWidth(1.2f)
                        .roundRectangle(18, 16, hoja.getWidth() - 36, hoja.getHeight() - 32, 6).stroke();
            }
        }
    }

    // ==================== PARTES ====================

    private static Div encabezado(Fuentes f, String mes, String periodo) {
        Table t = columnas(27f, 46f, 27f);
        t.addCell(vacia().add(centrado(f.negrita(), Diseno.APP, 20, NEGRO))
                .setBorderRight(new SolidBorder(PdfEstilo.c(LINEA), 0.8f))
                .setVerticalAlignment(VerticalAlignment.MIDDLE));
        t.addCell(vacia().add(centrado(f.negrita(), "Calendario de Turnos", 21, NEGRO))
                .add(centrado(f.normal(), mes, 12, SUAVE))
                .setVerticalAlignment(VerticalAlignment.MIDDLE));
        Div caja = new Div()
                .add(centrado(f.normal(), "Período", 10, NEGRO))
                .add(centrado(f.negrita(), periodo, 10, NEGRO))
                .setBackgroundColor(PdfEstilo.c(GRIS)).setBorderRadius(new BorderRadius(4))
                .setPadding(6).setMarginLeft(14);
        t.addCell(vacia().add(caja).setVerticalAlignment(VerticalAlignment.MIDDLE));
        return new Div().add(t).setPaddingBottom(6)
                .setBorderBottom(new SolidBorder(PdfEstilo.c(NEGRO), 1f));
    }

    private static Table resumen(Fuentes f, List<Dato> datos) {
        int n = Math.max(1, datos.size());
        float[] anchos = new float[n * 2 - 1];
        for (int i = 0; i < anchos.length; i++) {
            anchos[i] = i % 2 == 0 ? 30f : 3f;
        }
        Table t = columnas(anchos);
        for (int i = 0; i < datos.size(); i++) {
            if (i > 0) {
                t.addCell(vacia());
            }
            Dato d = datos.get(i);
            Div caja = new Div()
                    .add(new Div().add(centrado(f.negrita(), d.titulo().toUpperCase(ES), 8.5f, NEGRO))
                            .setBackgroundColor(PdfEstilo.c(GRIS)).setPadding(2))
                    .add(centrado(f.negrita(), d.valor(), 13, NEGRO).setPaddingTop(1).setPaddingBottom(2))
                    .setBorder(new SolidBorder(PdfEstilo.c(LINEA), 0.8f));
            t.addCell(vacia().add(caja));
        }
        return t;
    }

    private static Table cuadricula(Fuentes f, Calendario cal) {
        Table t = columnas(1, 1, 1, 1, 1, 1, 1);
        for (String dia : DIAS) {
            t.addHeaderCell(new Cell().add(centrado(f.negrita(), dia, 9, BLANCO))
                    .setBackgroundColor(PdfEstilo.c(NEGRO))
                    .setBorder(new SolidBorder(PdfEstilo.c(NEGRO), 0.6f))
                    .setPaddingTop(3).setPaddingBottom(3));
        }
        if (cal.dias().isEmpty()) {
            return t;
        }
        // Huecos antes del día 1 (la semana empieza el lunes)
        int antes = cal.dias().get(0).fecha().getDayOfWeek().getValue() - 1;
        int despues = 7 - cal.dias().get(cal.dias().size() - 1).fecha().getDayOfWeek().getValue();
        // Filas más altas cuando el mes ocupa 5 semanas o menos, para llenar la hoja
        int semanas = (antes + cal.dias().size() + despues) / 7;
        float alto = semanas <= 5 ? 72f : 56f;
        float letra = semanas <= 5 ? 7.6f : 7.2f;
        for (int i = 0; i < antes; i++) {
            t.addCell(celdaFuera(alto));
        }
        for (Dia d : cal.dias()) {
            t.addCell(celdaDia(f, d, alto, letra));
        }
        for (int i = 0; i < despues; i++) {
            t.addCell(celdaFuera(alto));
        }
        return t;
    }

    private static Cell celdaDia(Fuentes f, Dia d, float alto, float letra) {
        Cell c = new Cell().setBorder(new SolidBorder(PdfEstilo.c(LINEA), 0.6f))
                .setBackgroundColor(PdfEstilo.c(d.domingoOFestivo() ? GRIS_CLARO : BLANCO))
                .setPadding(3).setPaddingLeft(4).setPaddingRight(4).setMinHeight(alto).setKeepTogether(true);

        Paragraph numero = new Paragraph().setMargin(0).setMultipliedLeading(1.1f);
        numero.add(new Text(String.valueOf(d.fecha().getDayOfMonth())).setFont(f.negrita()).setFontSize(10));
        if (d.recaudo()) {
            numero.add(new Text("  RECAUDO").setFont(f.negrita()).setFontSize(6.5f));
        }
        // Descansos en la línea del número, como en la pantalla
        if (!d.descansan().isEmpty()) {
            numero.add(new Text("  Des. " + String.join(", ", d.descansan())).setFont(f.cursiva())
                    .setFontSize(letra - 0.5f).setFontColor(PdfEstilo.c(SUAVE)));
        }
        c.add(numero.setFontColor(PdfEstilo.c(NEGRO)));
        if (d.nota() != null && !d.nota().isBlank()) {
            c.add(texto(f.cursiva(), d.nota(), 6.5f, SUAVE));
        }

        for (Franja fr : d.franjas()) {
            Paragraph p = new Paragraph().setMargin(0).setMarginTop(1).setMultipliedLeading(1.1f)
                    .setFontColor(PdfEstilo.c(NEGRO)).setFontSize(letra);
            p.add(new Text(fr.etiqueta() + "  ").setFont(f.negrita()));
            for (int i = 0; i < fr.personas().size(); i++) {
                if (i > 0) {
                    p.add(new Text(" · ").setFont(f.normal()));
                }
                Persona pe = fr.personas().get(i);
                p.add(new Text(pe.nombre()).setFont(pe.encargada() ? f.negrita() : f.normal()));
            }
            c.add(p);
        }
        return c;
    }

    private static Cell celdaFuera(float alto) {
        return new Cell().setBorder(new SolidBorder(PdfEstilo.c(LINEA), 0.6f))
                .setBackgroundColor(PdfEstilo.c(GRIS)).setMinHeight(alto);
    }

    private static Paragraph leyenda(Fuentes f, Calendario cal) {
        Paragraph p = new Paragraph().setMargin(0).setFontSize(7.5f).setFontColor(PdfEstilo.c(NEGRO))
                .setMultipliedLeading(1.3f);
        boolean primero = true;
        for (TurnoLeyenda t : cal.turnos()) {
            if (!primero) {
                p.add(new Text("     "));
            }
            primero = false;
            p.add(new Text(t.etiqueta() + " ").setFont(f.negrita()));
            p.add(new Text(t.nombre() + (t.horario() == null || t.horario().isBlank() ? "" : " (" + t.horario() + ")"))
                    .setFont(f.normal()));
        }
        p.add(new Text("\n"));
        p.add(new Text("Negrita").setFont(f.negrita()));
        p.add(new Text(" = encargada     Fondo gris = domingo o festivo     Des. = descanso").setFont(f.normal()));
        if (cal.hayRecaudo()) {
            p.add(new Text("     RECAUDO").setFont(f.negrita()));
            p.add(new Text(" = día de recaudo (una encargada más)").setFont(f.normal()));
        }
        p.add(new Text("     Generado el " + Diseno.fechaHoraActual()).setFont(f.cursiva())
                .setFontColor(PdfEstilo.c(SUAVE)));
        return p;
    }

    // ==================== AYUDAS ====================

    /** "Diciembre 2026". */
    public static String nombreMes(YearMonth mes) {
        String nombre = mes.getMonth().getDisplayName(TextStyle.FULL, ES);
        return nombre.substring(0, 1).toUpperCase(ES) + nombre.substring(1) + " " + mes.getYear();
    }

    private static Table columnas(float... anchos) {
        return new Table(UnitValue.createPercentArray(anchos)).useAllAvailableWidth();
    }

    private static Paragraph texto(PdfFont fuente, String contenido, float tamano, int[] color) {
        return new Paragraph(contenido == null ? "" : contenido).setFont(fuente).setFontSize(tamano)
                .setFontColor(PdfEstilo.c(color)).setMargin(0).setMultipliedLeading(1.1f);
    }

    private static Paragraph centrado(PdfFont fuente, String contenido, float tamano, int[] color) {
        return texto(fuente, contenido, tamano, color).setTextAlignment(TextAlignment.CENTER);
    }

    private static Cell vacia() {
        return new Cell().setBorder(Border.NO_BORDER).setPadding(0);
    }
}
