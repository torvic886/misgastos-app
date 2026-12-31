package com.misgastos.service.diseno;

import com.itextpdf.io.font.constants.StandardFonts;
import com.itextpdf.kernel.font.PdfFont;
import com.itextpdf.kernel.font.PdfFontFactory;
import com.itextpdf.kernel.geom.PageSize;
import com.itextpdf.kernel.geom.Rectangle;
import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.kernel.pdf.PdfWriter;
import com.itextpdf.kernel.pdf.canvas.PdfCanvas;
import com.itextpdf.kernel.pdf.xobject.PdfFormXObject;
import com.itextpdf.layout.Document;
import com.itextpdf.layout.borders.Border;
import com.itextpdf.layout.borders.SolidBorder;
import com.itextpdf.layout.element.Cell;
import com.itextpdf.layout.element.Div;
import com.itextpdf.layout.element.Image;
import com.itextpdf.layout.element.Paragraph;
import com.itextpdf.layout.element.Table;
import com.itextpdf.layout.properties.BorderRadius;
import com.itextpdf.layout.properties.TextAlignment;
import com.itextpdf.layout.properties.UnitValue;
import com.itextpdf.layout.properties.VerticalAlignment;
import com.misgastos.service.CalculadoraRecibo.Entrada;
import com.misgastos.service.CalculadoraRecibo.Resultado;
import com.misgastos.service.EmpresaDatos;
import com.misgastos.service.HorasQuincenaService.Quincena;
import com.misgastos.service.ReciboExportacionService.ReciboExportable;
import com.misgastos.service.ReciboService.Recibo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * PDF del comprobante de nomina (carta horizontal, en el verde de los informes). Usa los valores que ya calculo
 * ReciboService: aqui no se calcula nada, solo se presenta.
 */
public final class ReciboPdf {

    private static final Logger log = LoggerFactory.getLogger(ReciboPdf.class);

    private static final int[] NEGRO = { 20, 20, 20 };
    /** Mismo verde de los informes (DEC-109); solo colores, la maqueta no cambia. */
    private static final int[] FUERTE = TemaPdf.VERDE.fuerte();
    private static final int[] ENCABEZADO = TemaPdf.VERDE.encabezado();
    private static final int[] SUAVE = TemaPdf.VERDE.suave();
    private static final int[] FONDO = { 229, 240, 233 };
    private static final int[] LINEA = { 150, 178, 164 };
    private static final int[] BLANCO = { 255, 255, 255 };
    private static final int FILAS_MINIMAS = 7;

    /** Un renglon del recibo: concepto, cantidad (dias, horas o porcentaje) y valor en pesos. */
    public record Linea(String concepto, String cantidad, long valor) {
    }

    private record Fuentes(PdfFont normal, PdfFont negrita, PdfFont cursiva) {
    }

    private ReciboPdf() {
    }

    public static void generar(String ruta, ReciboExportable x) throws IOException {
        generar(ruta, x, null);
    }

    /** Dibuja el recibo en la ruta indicada (un PDF de una sola pagina). */
    public static void generar(String ruta, ReciboExportable x, EmpresaDatos empresa) throws IOException {
        Recibo r = x.recibo();
        Resultado res = r.resultado();
        Quincena q = x.periodo().fechas();
        String numero = x.comprobante().getNumero();

        PdfDocument pdf = new PdfDocument(new PdfWriter(ruta));
        pdf.getDocumentInfo().setTitle("Comprobante de nómina " + numero);
        pdf.getDocumentInfo().setCreator(Diseno.APP);
        PageSize hoja = PageSize.LETTER.rotate();

        try (Document doc = new Document(pdf, hoja)) {
            doc.setMargins(34, 38, 30, 38);
            Fuentes f = new Fuentes(PdfFontFactory.createFont(StandardFonts.HELVETICA),
                    PdfFontFactory.createFont(StandardFonts.HELVETICA_BOLD),
                    PdfFontFactory.createFont(StandardFonts.HELVETICA_OBLIQUE));

            doc.add(encabezado(f, numero, Diseno.fecha(q.desde()) + " al " + Diseno.fecha(q.hasta())));

            Table datos = columnas(30f, 2f, 68f);
            datos.setMarginTop(12).setMarginBottom(14);
            datos.addCell(vacia().add(bloqueEmpresa(pdf, f, empresa))
                    .setBorderRight(new SolidBorder(PdfEstilo.c(LINEA), 0.8f))
                    .setVerticalAlignment(VerticalAlignment.MIDDLE));
            datos.addCell(vacia());
            datos.addCell(vacia().add(tablaEmpleado(f, x, empresa, Diseno.fecha(q.hasta())))
                    .setVerticalAlignment(VerticalAlignment.MIDDLE));
            doc.add(datos);

            List<Linea> dev = devengados(r);
            List<Linea> ded = deducciones(r);
            int filas = Math.max(FILAS_MINIMAS, Math.max(dev.size(), ded.size()));

            Table lados = columnas(49f, 2f, 49f);
            lados.addCell(vacia().add(bloque(f, "DEVENGADOS", "Cantidad", dev, filas, "Total devengado",
                    res.totalDevengado())));
            lados.addCell(vacia());
            lados.addCell(vacia().add(bloque(f, "DEDUCCIONES", "Porcentaje", ded, filas, "Total deducciones",
                    res.totalDeducciones())));
            doc.add(lados);

            Table totales = columnas(31f, 3.5f, 31f, 3.5f, 31f);
            totales.setMarginTop(14);
            totales.addCell(vacia().add(caja(f, "TOTAL DEVENGADO", res.totalDevengado())));
            totales.addCell(vacia());
            totales.addCell(vacia().add(caja(f, "TOTAL DEDUCCIONES", res.totalDeducciones())));
            totales.addCell(vacia());
            totales.addCell(vacia().add(cajaNeto(f, res.neto())));
            doc.add(totales);

            doc.add(texto(f.cursiva(), "Salud y pensión se calculan sobre el devengado sin el auxilio de transporte.",
                    8.5f, NEGRO).setMarginTop(8));

            doc.add(firmas(f));

            // Marco alrededor de la hoja
            PdfCanvas marco = new PdfCanvas(pdf.getFirstPage());
            marco.setStrokeColor(PdfEstilo.c(FUERTE)).setLineWidth(1.2f)
                    .roundRectangle(20, 18, hoja.getWidth() - 40, hoja.getHeight() - 36, 6).stroke();
        }
        log.debug("PDF de recibo generado: {}", numero);
    }

    // ==================== LINEAS (se prueban sin abrir el PDF) ====================

    /** Lo que se devenga: salario, auxilio y cada extra o recargo que tenga horas. Suman el total devengado. */
    public static List<Linea> devengados(Recibo r) {
        Entrada en = r.entrada();
        Resultado res = r.resultado();
        List<Linea> lineas = new ArrayList<>();
        lineas.add(new Linea("Salario básico", r.diasLiquidados() + " días", res.salario()));
        if (res.auxilioTransporte() > 0) {
            lineas.add(new Linea("Auxilio de transporte", r.diasLiquidados() + " días", res.auxilioTransporte()));
        }
        // DEC-019: días pagados aparte del básico
        int diasIncapacidad = en.diasIncapacidadComun() + en.diasIncapacidadLaboral();
        if (res.incapacidad() > 0) {
            lineas.add(new Linea("Incapacidad", diasIncapacidad + (diasIncapacidad == 1 ? " día" : " días"),
                    res.incapacidad()));
        }
        if (res.vacaciones() > 0) {
            lineas.add(new Linea("Vacaciones", en.diasVacaciones() + (en.diasVacaciones() == 1 ? " día" : " días"),
                    res.vacaciones()));
        }
        conHoras(lineas, "Horas extras diurnas", en.minHED(), res.horasExtraDiurnas());
        conHoras(lineas, "Horas extras nocturnas", en.minHEN(), res.horasExtraNocturnas());
        conHoras(lineas, "Recargo nocturno", en.minRN(), res.recargoNocturno());
        conHoras(lineas, "Dominical o festivo diurno", en.minHDF(), res.recargoDominicalDiurno());
        conHoras(lineas, "Dominical o festivo nocturno", en.minHFN(), res.recargoDominicalNocturno());
        return lineas;
    }

    /** Lo que se descuenta: salud y pension siempre; prestamos y otras solo si hay. */
    public static List<Linea> deducciones(Recibo r) {
        Entrada en = r.entrada();
        Resultado res = r.resultado();
        List<Linea> lineas = new ArrayList<>();
        lineas.add(new Linea("Salud", en.pctSalud() + " %", res.salud()));
        lineas.add(new Linea("Pensión", en.pctPension() + " %", res.pension()));
        if (res.prestamos() > 0) {
            lineas.add(new Linea("Préstamos", "", res.prestamos()));
        }
        if (res.otrasDeducciones() > 0) {
            lineas.add(new Linea("Otras deducciones", "", res.otrasDeducciones()));
        }
        return lineas;
    }

    private static void conHoras(List<Linea> lineas, String concepto, int minutos, long valor) {
        if (minutos > 0) {
            lineas.add(new Linea(concepto, horas(minutos), valor));
        }
    }

    /** 210 minutos = "3 h 30 min", 120 = "2 h", 30 = "30 min". */
    public static String horas(int minutos) {
        int h = minutos / 60;
        int m = minutos % 60;
        if (m == 0) {
            return h + " h";
        }
        return h == 0 ? m + " min" : h + " h " + m + " min";
    }

    // ==================== DIBUJO ====================

    private static Div encabezado(Fuentes f, String numero, String periodo) {
        Table t = columnas(27f, 46f, 27f);
        t.addCell(vacia().add(centrado(f.negrita(), Diseno.APP, 21, FUERTE))
                .setBorderRight(new SolidBorder(PdfEstilo.c(LINEA), 0.8f))
                .setVerticalAlignment(VerticalAlignment.MIDDLE));
        t.addCell(vacia().add(centrado(f.negrita(), "Comprobante de Nómina", 22, FUERTE))
                .add(centrado(f.normal(), "N.º " + numero, 12, SUAVE))
                .setVerticalAlignment(VerticalAlignment.MIDDLE));
        Div caja = new Div()
                .add(centrado(f.normal(), "Período de Pago", 10, NEGRO))
                .add(centrado(f.negrita(), periodo, 10, NEGRO))
                .setBackgroundColor(PdfEstilo.c(FONDO)).setBorderRadius(new BorderRadius(4))
                .setPadding(6).setMarginLeft(14);
        t.addCell(vacia().add(caja).setVerticalAlignment(VerticalAlignment.MIDDLE));
        return new Div().add(t).setPaddingBottom(8)
                .setBorderBottom(new SolidBorder(PdfEstilo.c(FUERTE), 1f));
    }

    private static Table bloqueEmpresa(PdfDocument pdf, Fuentes f, EmpresaDatos empresa) {
        Table t = columnas(24f, 76f);
        t.addCell(vacia().add(iconoEdificio(pdf)).setVerticalAlignment(VerticalAlignment.MIDDLE));
        Cell info = vacia().setPaddingLeft(6);
        if (empresa != null) {
            info.add(texto(f.negrita(), empresa.getRazonSocial(), 15, NEGRO));
            info.add(texto(f.normal(), "NIT: " + empresa.getNit(), 10, NEGRO));
            info.add(texto(f.normal(), empresa.getCiudad(), 10, NEGRO));
        }
        t.addCell(info.setVerticalAlignment(VerticalAlignment.MIDDLE));
        return t;
    }

    private static Image iconoEdificio(PdfDocument pdf) {
        PdfFormXObject forma = new PdfFormXObject(new Rectangle(0, 0, 40, 40));
        PdfCanvas c = new PdfCanvas(forma, pdf);
        c.setFillColor(PdfEstilo.c(ENCABEZADO));
        c.rectangle(0, 0, 40, 2.5).rectangle(11, 2, 18, 37).rectangle(3, 2, 8, 23).rectangle(29, 2, 8, 23).fill();
        c.setFillColor(PdfEstilo.c(BLANCO));
        for (int fila = 0; fila < 3; fila++) {
            c.rectangle(15, 31 - fila * 8, 4, 4).rectangle(21, 31 - fila * 8, 4, 4);
        }
        c.rectangle(5, 17, 3, 4).rectangle(5, 9, 3, 4).rectangle(32, 17, 3, 4).rectangle(32, 9, 3, 4);
        c.rectangle(17.5, 2.5, 5, 7).fill();
        return new Image(forma);
    }

    private static Table tablaEmpleado(Fuentes f, ReciboExportable x, EmpresaDatos empresa, String fechaPago) {
        String[][] pares = {
                { "Empleado:", x.nombreEmpleado(), "Sede:", empresa == null ? "" : empresa.getSede() },
                { "Identificación:", x.cedula(), "Medio de pago:", x.medioPago() },
                { "Cargo:", x.cargo(), "Fecha de pago:", fechaPago },
                { "Salario básico mensual:", pesos(x.recibo().entrada().salarioMensual()), "Días liquidados:",
                        x.recibo().diasLiquidados() + " días" } };
        Table t = columnas(25f, 29f, 21f, 25f);
        for (String[] p : pares) {
            for (int i = 0; i < 4; i++) {
                boolean etiqueta = i % 2 == 0;
                String valor = p[i] == null || p[i].isBlank() ? "—" : p[i];
                t.addCell(celdaGrilla(texto(etiqueta ? f.negrita() : f.normal(), valor, 9, NEGRO),
                        etiqueta ? FONDO : BLANCO, TextAlignment.LEFT).setPaddingTop(3).setPaddingBottom(3));
            }
        }
        return t;
    }

    private static Div bloque(Fuentes f, String titulo, String segunda, List<Linea> lineas, int filas,
            String textoTotal, long total) {
        Div cabeza = new Div().add(centrado(f.negrita(), titulo, 12, BLANCO))
                .setBackgroundColor(PdfEstilo.c(ENCABEZADO))
                .setBorderTopLeftRadius(new BorderRadius(4)).setBorderTopRightRadius(new BorderRadius(4))
                .setPadding(4);

        Table t = columnas(48f, 24f, 28f);
        for (String encabezado : new String[] { "Concepto", segunda, "Valor" }) {
            t.addCell(celdaGrilla(texto(f.negrita(), encabezado, 9.5f, NEGRO), FONDO, TextAlignment.CENTER));
        }
        for (int i = 0; i < filas; i++) {
            Linea l = i < lineas.size() ? lineas.get(i) : null;
            String[] valores = l == null ? new String[] { "\u00a0", "\u00a0", "\u00a0" }
                    : new String[] { l.concepto(), l.cantidad().isEmpty() ? "\u00a0" : l.cantidad(), pesos(l.valor()) };
            for (int c = 0; c < 3; c++) {
                t.addCell(celdaGrilla(texto(f.normal(), valores[c], 9, NEGRO), BLANCO,
                        c == 0 ? TextAlignment.LEFT : TextAlignment.RIGHT));
            }
        }
        t.addCell(new Cell(1, 2).add(texto(f.negrita(), textoTotal, 11, NEGRO))
                .setBackgroundColor(PdfEstilo.c(FONDO)).setBorder(new SolidBorder(PdfEstilo.c(LINEA), 0.6f))
                .setPadding(4).setPaddingLeft(8));
        t.addCell(celdaGrilla(texto(f.negrita(), pesos(total), 11, NEGRO), FONDO, TextAlignment.RIGHT));
        return new Div().add(cabeza).add(t);
    }

    private static Div caja(Fuentes f, String titulo, long valor) {
        Div cabeza = new Div().add(centrado(f.negrita(), titulo, 10, NEGRO))
                .setBackgroundColor(PdfEstilo.c(FONDO)).setPadding(3);
        return new Div().add(cabeza)
                .add(new Div().add(centrado(f.negrita(), pesos(valor), 17, FUERTE)).setPadding(5))
                .setBorder(new SolidBorder(PdfEstilo.c(LINEA), 0.8f));
    }

    private static Div cajaNeto(Fuentes f, long valor) {
        Div monto = new Div().add(centrado(f.negrita(), pesos(valor), 19, FUERTE))
                .setBackgroundColor(PdfEstilo.c(BLANCO)).setBorderRadius(new BorderRadius(4)).setPadding(3);
        return new Div().add(centrado(f.negrita(), "NETO A PAGAR", 11, BLANCO).setMarginBottom(3)).add(monto)
                .setBackgroundColor(PdfEstilo.c(FUERTE)).setBorderRadius(new BorderRadius(5)).setPadding(4);
    }

    private static Table firmas(Fuentes f) {
        Table t = columnas(8f, 34f, 8f, 8f, 34f, 8f);
        t.setMarginTop(14);
        // Fila 1: espacio para firmar, con la linea divisoria al centro
        for (int i = 0; i < 6; i++) {
            Cell c = vacia().setHeight(30);
            if (i == 2) {
                c.setBorderRight(new SolidBorder(PdfEstilo.c(LINEA), 0.8f));
            }
            t.addCell(c);
        }
        String[] textos = { "", "Firma del empleador", "", "", "Firma del empleado", "" };
        for (int i = 0; i < 6; i++) {
            Cell c = vacia();
            if (!textos[i].isEmpty()) {
                c.add(centrado(f.normal(), textos[i], 9.5f, NEGRO))
                        .setBorderTop(new SolidBorder(PdfEstilo.c(NEGRO), 0.8f)).setPaddingTop(3);
            }
            if (i == 2) {
                c.setBorderRight(new SolidBorder(PdfEstilo.c(LINEA), 0.8f));
            }
            t.addCell(c);
        }
        return t;
    }

    private static Table columnas(float... anchos) {
        return new Table(UnitValue.createPercentArray(anchos)).useAllAvailableWidth();
    }

    private static Paragraph texto(PdfFont fuente, String contenido, float tamano, int[] color) {
        return new Paragraph(contenido == null ? "" : contenido).setFont(fuente).setFontSize(tamano)
                .setFontColor(PdfEstilo.c(color)).setMargin(0).setMultipliedLeading(1.15f);
    }

    private static Paragraph centrado(PdfFont fuente, String contenido, float tamano, int[] color) {
        return texto(fuente, contenido, tamano, color).setTextAlignment(TextAlignment.CENTER);
    }

    private static Cell vacia() {
        return new Cell().setBorder(Border.NO_BORDER).setPadding(0);
    }

    private static Cell celdaGrilla(Paragraph p, int[] fondo, TextAlignment alineacion) {
        return new Cell().add(p.setTextAlignment(alineacion))
                .setBorder(new SolidBorder(PdfEstilo.c(LINEA), 0.6f))
                .setBackgroundColor(PdfEstilo.c(fondo))
                .setPaddingTop(2).setPaddingBottom(2).setPaddingLeft(7).setPaddingRight(7)
                .setVerticalAlignment(VerticalAlignment.MIDDLE);
    }

    private static String pesos(long valor) {
        return Diseno.moneda(BigDecimal.valueOf(valor));
    }
}