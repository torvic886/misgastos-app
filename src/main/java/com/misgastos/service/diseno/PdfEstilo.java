package com.misgastos.service.diseno;

import com.itextpdf.io.font.PdfEncodings;
import com.itextpdf.io.font.constants.StandardFonts;
import com.itextpdf.kernel.colors.Color;
import com.itextpdf.kernel.colors.DeviceRgb;
import com.itextpdf.kernel.font.PdfFont;
import com.itextpdf.kernel.font.PdfFontFactory;
import com.itextpdf.kernel.geom.PageSize;
import com.itextpdf.kernel.geom.Rectangle;
import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.kernel.pdf.PdfPage;
import com.itextpdf.kernel.pdf.PdfWriter;
import com.itextpdf.kernel.pdf.canvas.PdfCanvas;
import com.itextpdf.layout.Document;
import com.itextpdf.layout.borders.Border;
import com.itextpdf.layout.borders.SolidBorder;
import com.itextpdf.layout.properties.BorderRadius;
import com.itextpdf.layout.element.Cell;
import com.itextpdf.layout.element.IElement;
import com.itextpdf.layout.element.Paragraph;
import com.itextpdf.layout.element.Table;
import com.itextpdf.layout.element.Text;
import com.itextpdf.layout.properties.TextAlignment;
import com.itextpdf.layout.properties.UnitValue;
import com.itextpdf.layout.properties.VerticalAlignment;

import java.io.IOException;
import java.io.InputStream;
import java.util.IdentityHashMap;
import java.util.Locale;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Estilo único de los informes PDF: márgenes, encabezado y pie de página,
 * títulos, indicadores y tablas. La lógica de cada informe solo decide qué datos mostrar.
 */
public class PdfEstilo implements AutoCloseable {

    private static final Logger log = LoggerFactory.getLogger(PdfEstilo.class);

    /** Tipos de fila de una tabla. */
    public enum Fila { DATO, ZEBRA, GRUPO, TOTAL }

    private static final float MARGEN = 40f;
    /** Alto de la franja oscura del encabezado (más la línea azul de 3 pt debajo). */
    private static final float ALTO_FRANJA = 50f;
    private static final Locale ES = new Locale("es");

    private final PdfDocument pdf;
    private final Document doc;
    private final PdfFont normal;
    private final PdfFont negrita;
    private final String nombreInforme;
    private final float margen;
    private final float extra;
    private float tamTabla = 8f;
    private float rellenoFila = 3.5f;
    private boolean conEncabezado = true;
    private final Map<Table, TextAlignment[]> alineacionesPorTabla = new IdentityHashMap<>();

    public PdfEstilo(String ruta, String nombreInforme, boolean horizontal) throws IOException {
        this(ruta, nombreInforme, horizontal, MARGEN, 0f);
    }

    /** margen = lados; extra = espacio adicional arriba y abajo. */
    public PdfEstilo(String ruta, String nombreInforme, boolean horizontal, float margen, float extra)
            throws IOException {
        this.nombreInforme = nombreInforme;
        this.margen = margen;
        this.extra = extra;
        PageSize tamano = horizontal ? PageSize.LETTER.rotate() : PageSize.LETTER;

        pdf = new PdfDocument(new PdfWriter(ruta));
        pdf.setDefaultPageSize(tamano);
        pdf.getDocumentInfo().setTitle(nombreInforme);
        pdf.getDocumentInfo().setCreator(Diseno.APP);

        normal = PdfFontFactory.createFont(StandardFonts.HELVETICA);
        negrita = PdfFontFactory.createFont(StandardFonts.HELVETICA_BOLD);

        // Sin volcado inmediato: el encabezado y el pie se dibujan al cerrar,
        // cuando ya se sabe el total de páginas ("Página 1 de 5").
        doc = new Document(pdf, tamano, false);
        doc.setMargins(ALTO_FRANJA + 22 + extra, margen, 46 + extra, margen);
        doc.setFont(normal);
        doc.setFontSize(9);
        doc.setFontColor(c(Diseno.TINTA));
    }

    public static Color c(int[] rgb) {
        return new DeviceRgb(rgb[0], rgb[1], rgb[2]);
    }

    public Document documento() {
        return doc;
    }

    public void tamTabla(float tamano) {
        this.tamTabla = tamano;
    }

    public void rellenoFila(float relleno) {
        this.rellenoFila = relleno;
    }

    public void sinEncabezado() {
        this.conEncabezado = false;
        doc.setTopMargin(54 + extra);
    }

    // ==================== BLOQUES DE CONTENIDO ====================

    public void titulo(String titulo, String subtitulo) {
        doc.add(new Paragraph(titulo)
            .setFont(negrita).setFontSize(17).setFontColor(c(Diseno.MEDIANOCHE))
            .setMarginTop(0).setMarginBottom(2));
        if (subtitulo != null && !subtitulo.isEmpty()) {
            // Raya azul a la izquierda del período (Helvetica no trae íconos)
            doc.add(new Paragraph(subtitulo)
                .setFontSize(9.5f).setFontColor(c(Diseno.TEXTO_SUAVE))
                .setBorderLeft(new SolidBorder(c(Diseno.MARCA), 2.5f)).setPaddingLeft(6)
                .setMarginTop(0).setMarginBottom(10));
        }
    }

    public void seccion(String texto) {
        doc.add(new Paragraph(texto.toUpperCase(ES))
            .setFont(negrita).setFontSize(8).setFontColor(c(Diseno.AZUL_PROFUNDO))
            .setMarginTop(14).setMarginBottom(4).setPaddingBottom(2)
            .setBorderBottom(new SolidBorder(c(Diseno.MARCA), 0.8f))
            .setKeepWithNext(true));
    }

    public void nota(String texto) {
        doc.add(new Paragraph(texto)
            .setFontSize(8.5f).setFontColor(c(Diseno.TEXTO_SUAVE))
            .setMarginTop(4).setMarginBottom(4));
    }

    /** Línea "Etiqueta: valor" con la etiqueta en gris. */
    public void propiedad(String etiqueta, String valor) {
        doc.add(parrafoPropiedad(etiqueta, valor));
    }

    public Paragraph parrafoPropiedad(String etiqueta, String valor) {
        Paragraph p = new Paragraph().setMarginTop(0).setMarginBottom(2).setFontSize(9);
        p.add(new Text(etiqueta + ": ").setFont(normal).setFontColor(c(Diseno.TEXTO_SUAVE)));
        p.add(new Text(valor).setFont(negrita).setFontColor(c(Diseno.TINTA)));
        return p;
    }

    /** Solo la etiqueta (gris) o solo el valor (negrita), para fichas alineadas. */
    public Paragraph parrafoDato(String texto, boolean esValor) {
        return new Paragraph(texto)
            .setFont(esValor ? negrita : normal).setFontSize(9)
            .setFontColor(c(esValor ? Diseno.TINTA : Diseno.TEXTO_SUAVE)).setMargin(0);
    }

    /** Fila de indicadores compactos. Cada elemento es {etiqueta, valor}. */
    public void indicadores(String[]... items) {
        Table t = new Table(UnitValue.createPercentArray(items.length)).useAllAvailableWidth();
        t.setMarginTop(4).setMarginBottom(6);
        for (int i = 0; i < items.length; i++) {
            String valor = items[i][1];
            boolean dinero = Diseno.esDinero(valor);
            String simbolo = dinero ? "$" : (valor != null && valor.trim().endsWith("%") ? "%" : "#");

            // Tarjeta de color suave: azul para cantidades, verde para dinero
            Table tarjeta = new Table(new UnitValue[]{UnitValue.createPointValue(34), UnitValue.createPercentValue(100)})
                .useAllAvailableWidth()
                .setBackgroundColor(c(dinero ? Diseno.FONDO_DINERO : Diseno.FONDO_INDICADOR))
                .setBorderRadius(new BorderRadius(6))
                .setBorder(Border.NO_BORDER);
            Paragraph icono = new Paragraph(simbolo)
                .setFont(negrita).setFontSize(10).setFontColor(c(Diseno.BLANCO))
                .setTextAlignment(TextAlignment.CENTER)
                .setWidth(20).setHeight(20).setPaddingTop(3.5f)
                .setBorderRadius(new BorderRadius(10))
                .setBackgroundColor(c(dinero ? Diseno.VERDE_DINERO : Diseno.MARCA))
                .setMargin(0);
            tarjeta.addCell(new Cell().add(icono).setBorder(Border.NO_BORDER)
                .setVerticalAlignment(VerticalAlignment.MIDDLE)
                .setPaddingLeft(7).setPaddingRight(0).setPaddingTop(6).setPaddingBottom(6));
            Cell textos = new Cell().setBorder(Border.NO_BORDER)
                .setVerticalAlignment(VerticalAlignment.MIDDLE)
                .setPaddingLeft(7).setPaddingRight(6).setPaddingTop(5).setPaddingBottom(5);
            textos.add(new Paragraph(items[i][0])
                .setFont(normal).setFontSize(7.5f)
                .setFontColor(c(dinero ? Diseno.TEXTO_DINERO : Diseno.TEXTO_INDICADOR)).setMargin(0));
            textos.add(new Paragraph(valor)
                .setFont(negrita).setFontSize(11.5f)
                .setFontColor(c(dinero ? Diseno.VALOR_DINERO : Diseno.VALOR_INDICADOR))
                .setMargin(0).setMarginTop(1));
            tarjeta.addCell(textos);

            Cell cell = new Cell().add(tarjeta).setBorder(Border.NO_BORDER)
                .setPadding(0).setPaddingRight(i < items.length - 1 ? 4 : 0)
                .setPaddingLeft(i > 0 ? 4 : 0).setKeepTogether(true);
            t.addCell(cell);
        }
        doc.add(t);
    }

    // ==================== TABLAS ====================

    /** Crea una tabla a todo el ancho; los anchos son proporciones relativas. */
    /**
     * Crea una tabla a todo el ancho. Los anchos que pide cada informe solo dicen cuántas
     * columnas hay: el reparto real se calcula al agregarla ({@link #agregar}), según lo que
     * ocupa el contenido de cada columna.
     */
    public Table tabla(float... anchos) {
        Table t = new Table(anchos.length).useAllAvailableWidth();
        t.setMarginTop(2).setMarginBottom(6);
        return t;
    }

    public void encabezado(Table t, String[] columnas, TextAlignment[] alineaciones) {
        for (int i = 0; i < columnas.length; i++) {
            t.addHeaderCell(celdaEncabezado(columnas[i], alineaciones[i]));
        }
        alineacionesPorTabla.put(t, alineaciones);
    }

    public void agregar(Table t) {
        repartirColumnas(t);
        doc.add(t);
    }

    /**
     * Reparto de columnas según lo que ocupa el contenido de cada una:
     * - Si sobra espacio, se reparte por igual entre todas, para que todas tengan el mismo aire
     *   (antes cada informe usaba porcentajes fijos y algunas columnas quedaban casi vacías).
     * - Si no cabe, las cifras, fechas y códigos conservan su ancho y solo se encogen
     *   (pasando a dos líneas) las columnas de texto largo: nombre, producto, notas.
     */
    private void repartirColumnas(Table t) {
        Table encabezado = t.getHeader();
        int columnas = t.getNumberOfColumns();
        if (encabezado == null || encabezado.getNumberOfRows() == 0) {
            return; // sin encabezado se deja el reparto automático de iText
        }
        TextAlignment[] alineaciones = alineacionesPorTabla.get(t);
        float[] natural = new float[columnas];
        medirFila(encabezado, 0, natural);
        for (int r = 0; r < t.getNumberOfRows(); r++) {
            medirFila(t, r, natural);
        }

        float disponible = pdf.getDefaultPageSize().getWidth() - 2 * margen - 1;
        float suma = 0;
        float sumaLargas = 0;
        boolean[] larga = new boolean[columnas];
        for (int c = 0; c < columnas; c++) {
            suma += natural[c];
            boolean texto = alineaciones == null || alineaciones[c] == TextAlignment.LEFT;
            larga[c] = texto && natural[c] >= ANCHO_TEXTO_LARGO;
            if (larga[c]) {
                sumaLargas += natural[c];
            }
        }

        float[] ancho = new float[columnas];
        if (suma <= disponible) {
            float aire = (disponible - suma) / columnas;
            for (int c = 0; c < columnas; c++) {
                ancho[c] = natural[c] + aire;
            }
        } else {
            float paraLargas = disponible - (suma - sumaLargas);
            for (int c = 0; c < columnas; c++) {
                ancho[c] = larga[c] && sumaLargas > 0
                    ? Math.max(ANCHO_MINIMO_TEXTO, paraLargas * natural[c] / sumaLargas)
                    : natural[c];
            }
        }
        for (int c = 0; c < columnas; c++) {
            Cell celda = encabezado.getCell(0, c);
            if (celda != null) {
                celda.setWidth(UnitValue.createPointValue(ancho[c]));
            }
        }
    }

    /** Ancho mínimo de una columna de texto largo cuando la tabla no cabe. */
    private static final float ANCHO_MINIMO_TEXTO = 50f;

    /** Ancho de una columna a partir del cual se considera de texto largo y recibe el espacio sobrante. */
    private static final float ANCHO_TEXTO_LARGO = 80f;

    private void medirFila(Table t, int fila, float[] natural) {
        for (int c = 0; c < natural.length; c++) {
            Cell celda = t.getCell(fila, c);
            if (celda == null || celda.getColspan() > 1) {
                continue;
            }
            float ancho = 0;
            for (IElement hijo : celda.getChildren()) {
                if (hijo instanceof Paragraph) {
                    for (IElement parte : ((Paragraph) hijo).getChildren()) {
                        if (parte instanceof Text) {
                            ancho += negrita.getWidth(((Text) parte).getText(), tamTabla);
                        }
                    }
                }
            }
            // relleno de la celda (6 + 6) y un poco de aire
            natural[c] = Math.max(natural[c], ancho + 16);
        }
    }

    private Cell celdaEncabezado(String texto, TextAlignment alineacion) {
        Paragraph p = new Paragraph(texto)
            .setFont(negrita).setFontSize(tamTabla)
            .setFontColor(c(Diseno.BLANCO)).setMargin(0);
        return new Cell().add(p)
            .setTextAlignment(alineacion)
            .setVerticalAlignment(VerticalAlignment.MIDDLE)
            .setBackgroundColor(c(Diseno.AZUL_PROFUNDO))
            .setBorder(Border.NO_BORDER)
            .setPaddingTop(5).setPaddingBottom(5).setPaddingLeft(6).setPaddingRight(6);
    }

    public Cell celda(String texto, TextAlignment alineacion, Fila tipo) {
        return celda(texto, alineacion, tipo, null, 0);
    }

    public Cell celda(String texto, TextAlignment alineacion, Fila tipo, int[] colorTexto) {
        return celda(texto, alineacion, tipo, colorTexto, 0);
    }

    /**
     * @param colorTexto color del texto (null = el de la fila)
     * @param sangria    sangría izquierda adicional, en puntos
     */
    public Cell celda(String texto, TextAlignment alineacion, Fila tipo, int[] colorTexto, float sangria) {
        boolean fuerte = tipo == Fila.GRUPO || tipo == Fila.TOTAL;
        int[] color;
        if (colorTexto != null) {
            color = colorTexto;
        } else if (tipo == Fila.GRUPO || tipo == Fila.TOTAL) {
            color = Diseno.AZUL_PROFUNDO;
        } else if ("$0".equals(texto)) {
            color = Diseno.CERO;   // los ceros no distraen
        } else {
            color = Diseno.TINTA;
        }
        Paragraph p = new Paragraph(texto == null ? "" : texto)
            .setFont(fuerte ? negrita : normal).setFontSize(tamTabla)
            .setFontColor(c(color)).setMargin(0).setMultipliedLeading(1.1f);
        return formatear(new Cell().add(p), alineacion, tipo, sangria);
    }

    /** Celda con una barra horizontal proporcional (0 a 1). */
    public Cell celdaBarra(double proporcion, PdfFont fuenteBloques, Fila tipo) {
        int n = (int) Math.round(Math.max(0, Math.min(1, proporcion)) * 24);
        String barras = (fuenteBloques == null || n == 0) ? "" : "\u2588".repeat(n);
        Paragraph p = new Paragraph(barras).setFontSize(6).setFontColor(c(Diseno.MARCA)).setMargin(0);
        if (fuenteBloques != null) {
            p.setFont(fuenteBloques);
        }
        return formatear(new Cell().add(p), TextAlignment.LEFT, tipo, 0);
    }

    private Cell formatear(Cell cell, TextAlignment alineacion, Fila tipo, float sangria) {
        cell.setTextAlignment(alineacion)
            .setVerticalAlignment(VerticalAlignment.MIDDLE)
            .setBorder(Border.NO_BORDER)
            .setPaddingTop(rellenoFila).setPaddingBottom(rellenoFila)
            .setPaddingLeft(6 + sangria).setPaddingRight(6)
            .setKeepTogether(true);
        switch (tipo) {
            case ZEBRA:
                cell.setBackgroundColor(c(Diseno.FONDO_ALTERNO));
                cell.setBorderBottom(new SolidBorder(c(Diseno.LINEA), 0.4f));
                break;
            case GRUPO:
                cell.setBackgroundColor(c(Diseno.ACENTO_SUAVE));
                cell.setBorderBottom(new SolidBorder(c(Diseno.LINEA), 0.4f));
                break;
            case TOTAL:
                cell.setBackgroundColor(c(Diseno.FONDO_TOTAL));
                cell.setBorderTop(new SolidBorder(c(Diseno.AZUL_PROFUNDO), 1.2f));
                break;
            default:
                cell.setBorderBottom(new SolidBorder(c(Diseno.LINEA), 0.4f));
                break;
        }
        return cell;
    }

    /**
     * Fuente con bloques (para las barras del informe anual), cargada desde el classpath
     * (/fonts/DejaVuSans.ttf). Devuelve null si no está disponible.
     */
    public PdfFont fuenteBloques() {
        try (InputStream in = PdfEstilo.class.getResourceAsStream("/fonts/DejaVuSans.ttf")) {
            if (in == null) {
                log.warn("No se encontró la fuente de bloques /fonts/DejaVuSans.ttf; el informe saldrá sin barras");
                return null;
            }
            return PdfFontFactory.createFont(in.readAllBytes(), PdfEncodings.IDENTITY_H);
        } catch (Exception e) {
            log.warn("No se pudo cargar la fuente de bloques; el informe saldrá sin barras", e);
            return null;
        }
    }

    @Override
    public void close() {
        dibujarEncabezadosYPies();
        doc.close();
    }

    // ==================== ENCABEZADO Y PIE DE PÁGINA ====================

    /** Se dibujan al final, sobre cada página, para poder escribir "Página N de T". */
    private void dibujarEncabezadosYPies() {
        int total = pdf.getNumberOfPages();
        for (int numero = 1; numero <= total; numero++) {
            PdfPage pagina = pdf.getPage(numero);
            Rectangle tam = pagina.getPageSize();
            PdfCanvas canvas = new PdfCanvas(pagina.newContentStreamAfter(), pagina.getResources(), pdf);
            if (conEncabezado) {
                encabezado(canvas, tam);
            }
            pie(canvas, tam, numero, total);
            canvas.release();
        }
    }

    /** Franja medianoche con logo, nombre, lema, curva azul y cian, y el nombre del informe. */
    private void encabezado(PdfCanvas canvas, Rectangle tam) {
        float an = tam.getWidth();
        float arriba = tam.getHeight();
        float abajo = arriba - ALTO_FRANJA;

        canvas.saveState();
        canvas.setFillColor(c(Diseno.MEDIANOCHE)).rectangle(0, abajo, an, ALTO_FRANJA).fill();

        // Curvas de la derecha, recortadas a la franja
        canvas.rectangle(0, abajo, an, ALTO_FRANJA).clip().endPath();
        canvas.setFillColor(c(Diseno.MARCA))
            .moveTo(an * 0.50, arriba)
            .curveTo(an * 0.60, arriba - 22, an * 0.64, abajo, an * 0.74, abajo)
            .lineTo(an, abajo).lineTo(an, arriba).closePath().fill();
        canvas.setFillColor(c(Diseno.CIAN))
            .moveTo(an * 0.68, arriba)
            .curveTo(an * 0.76, arriba - 24, an * 0.80, abajo, an * 0.90, abajo)
            .lineTo(an, abajo).lineTo(an, arriba).closePath().fill();
        canvas.restoreState();

        // Línea azul bajo la franja
        canvas.saveState();
        canvas.setFillColor(c(Diseno.MARCA)).rectangle(0, abajo - 3, an, 3).fill();

        // Logo: cuadro azul con tres barras blancas
        float x = margen;
        float yLogo = abajo + 9;
        canvas.setFillColor(c(Diseno.MARCA)).roundRectangle(x, yLogo, 32, 32, 6).fill();
        canvas.setFillColor(c(Diseno.BLANCO));
        canvas.roundRectangle(x + 7.5, yLogo + 7, 4.5, 8, 1).fill();
        canvas.roundRectangle(x + 13.75, yLogo + 7, 4.5, 13, 1).fill();
        canvas.roundRectangle(x + 20, yLogo + 7, 4.5, 18, 1).fill();
        canvas.restoreState();

        texto(canvas, negrita, 15, Diseno.BLANCO, Diseno.APP, x + 42, abajo + 26, false);
        texto(canvas, normal, 8.5f, Diseno.TEXTO_LEMA, Diseno.LEMA, x + 42, abajo + 13, false);

        // Píldora con el nombre del informe
        float anchoTexto = negrita.getWidth(nombreInforme, 9);
        float anchoPildora = anchoTexto + 24;
        float xPildora = an - margen - anchoPildora;
        float yPildora = abajo + 15;
        canvas.saveState();
        canvas.setFillColor(c(Diseno.MEDIANOCHE)).setStrokeColor(c(Diseno.BLANCO)).setLineWidth(0.8f)
            .roundRectangle(xPildora, yPildora, anchoPildora, 20, 6).fillStroke();
        canvas.restoreState();
        texto(canvas, negrita, 9, Diseno.BLANCO, nombreInforme, xPildora + 12, yPildora + 6.5f, false);
    }

    private void pie(PdfCanvas canvas, Rectangle tam, int numero, int total) {
        float izq = margen;
        float der = tam.getWidth() - margen;
        float yPie = 24 + extra;
        canvas.saveState();
        canvas.setStrokeColor(c(Diseno.LINEA)).setLineWidth(0.6f)
            .moveTo(izq, yPie + 12).lineTo(der, yPie + 12).stroke();
        // Circulito de información
        canvas.setFillColor(c(Diseno.MARCA)).circle(izq + 4.5, yPie + 2.6, 4.5).fill();
        canvas.restoreState();
        texto(canvas, negrita, 6.5f, Diseno.BLANCO, "i", izq + 3.4f, yPie + 0.4f, false);
        texto(canvas, normal, 7.5f, Diseno.TEXTO_SUAVE, "Generado el " + Diseno.fechaHoraActual(),
            izq + 13, yPie, false);
        texto(canvas, normal, 7.5f, Diseno.TEXTO_SUAVE, "P\u00e1gina " + numero + " de " + total, der, yPie, true);
    }

    private void texto(PdfCanvas canvas, PdfFont fuente, float tamano, int[] color, String texto,
                       float x, float y, boolean alinearDerecha) {
        float posicion = alinearDerecha ? x - fuente.getWidth(texto, tamano) : x;
        canvas.beginText()
            .setFontAndSize(fuente, tamano)
            .setColor(c(color), true)
            .moveText(posicion, y)
            .showText(texto)
            .endText();
    }
}
