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
import com.itextpdf.layout.element.AreaBreak;
import com.itextpdf.layout.element.Cell;
import com.itextpdf.layout.element.IElement;
import com.itextpdf.layout.element.Paragraph;
import com.itextpdf.layout.element.Table;
import com.itextpdf.layout.element.Text;
import com.itextpdf.layout.properties.AreaBreakType;
import com.itextpdf.layout.properties.TextAlignment;
import com.itextpdf.layout.properties.UnitValue;
import com.itextpdf.layout.properties.VerticalAlignment;

import java.io.IOException;
import java.io.InputStream;
import java.util.IdentityHashMap;
import java.util.List;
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
    public enum Fila { DATO, ZEBRA, GRUPO, SUBTOTAL, TOTAL, DESTACADA }

    private static final float MARGEN = 40f;
    /** Alto de la barra superior (nombre del informe y «Página N de T»), DEC-035. */
    private static final float ALTO_FRANJA = 24f;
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
    private float rellenoLado = 6f;
    private TemaPdf tema = TemaPdf.AZUL_NOCHE;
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
        doc.setMargins(ALTO_FRANJA + 24 + extra, margen, 44 + extra, margen);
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

    /** Colores del informe; se elige antes de agregar contenido. */
    public void tema(TemaPdf tema) {
        this.tema = tema;
    }

    /**
     * Reduce la letra y el relleno de la tabla solo si no cabe entre los márgenes, para que al
     * imprimir no se pierdan las últimas columnas. Se llama antes de crear las celdas.
     *
     * @param filas textos de la tabla, con el encabezado incluido
     */
    public void ajustarTablaAlAncho(List<String[]> filas) {
        medirPorRenglon = true;
        while (anchoNatural(filas) > anchoUtil() && tamTabla > LETRA_MINIMA) {
            tamTabla -= 0.25f;
            rellenoLado = 3f;
        }
    }

    private float anchoNatural(List<String[]> filas) {
        float suma = 0;
        for (int col = 0; col < filas.get(0).length; col++) {
            float mayor = 0;
            for (String[] fila : filas) {
                mayor = Math.max(mayor, negrita.getWidth(fila[col], tamTabla));
            }
            suma += mayor + aireLateral();
        }
        return suma;
    }

    private float anchoUtil() {
        return pdf.getDefaultPageSize().getWidth() - 2 * margen - 1;
    }

    /** Relleno de los dos lados de la celda y un poco de aire. */
    private float aireLateral() {
        return 2 * rellenoLado + 4;
    }

    public void sinEncabezado() {
        this.conEncabezado = false;
        doc.setTopMargin(54 + extra);
    }

    // ==================== BLOQUES DE CONTENIDO ====================

    /** Lo que sigue empieza en otra página. */
    public void nuevaPagina() {
        doc.add(new AreaBreak(AreaBreakType.NEXT_PAGE));
    }

    /** Título grande, periodo debajo y una línea índigo a todo el ancho (DEC-035). */
    public void titulo(String titulo, String subtitulo) {
        doc.add(new Paragraph(titulo)
            .setFont(negrita).setFontSize(18).setFontColor(c(tema.fuerte()))
            .setMarginTop(0).setMarginBottom(subtitulo == null || subtitulo.isEmpty() ? 4 : 1));
        Paragraph debajo = new Paragraph(subtitulo == null ? "" : subtitulo)
            .setFontSize(9).setFontColor(c(tema.suave()))
            .setMarginTop(0).setMarginBottom(10).setPaddingBottom(7)
            .setBorderBottom(tema.sobrio() ? new SolidBorder(c(tema.linea()), 1f)
                : new SolidBorder(c(Diseno.MARCA), 1.5f));
        doc.add(debajo);
    }

    /** Frase destacada con lo más importante del informe, en un recuadro suave con borde índigo. */
    public void resumen(String texto) {
        if (texto == null || texto.isBlank()) {
            return;
        }
        if (tema.sobrio()) {
            doc.add(new Paragraph(texto).setFontSize(11).setMultipliedLeading(1.25f)
                .setMarginTop(0).setMarginBottom(10));
            return;
        }
        doc.add(new Paragraph(texto)
            .setFontSize(9).setFontColor(c(Diseno.MEDIANOCHE))
            .setBackgroundColor(c(Diseno.FONDO_SUAVE))
            .setBorderLeft(new SolidBorder(c(Diseno.MARCA), 3f))
            .setPaddingTop(6).setPaddingBottom(6).setPaddingLeft(9).setPaddingRight(8)
            .setMarginTop(0).setMarginBottom(10));
    }

    /** Título de sección en mayúsculas, subrayado en índigo solo bajo el texto. */
    public void seccion(String texto) {
        String mayus = texto.toUpperCase(ES);
        float ancho = negrita.getWidth(mayus, 8.5f) + 2;
        if (tema.sobrio()) {
            doc.add(new Paragraph(mayus)
                .setFont(negrita).setFontSize(8.5f).setFontColor(c(tema.fuerte()))
                .setCharacterSpacing(0.3f).setMarginTop(14).setMarginBottom(5).setKeepWithNext(true));
            return;
        }
        doc.add(new Paragraph(mayus)
            .setFont(negrita).setFontSize(8.5f).setFontColor(c(Diseno.MEDIANOCHE))
            .setCharacterSpacing(0.3f)
            .setWidth(UnitValue.createPointValue(ancho + mayus.length() * 0.3f))
            .setMarginTop(14).setMarginBottom(5).setPaddingBottom(2)
            .setBorderBottom(new SolidBorder(c(Diseno.MARCA), 1.5f))
            .setKeepWithNext(true));
    }

    public void nota(String texto) {
        doc.add(new Paragraph(texto)
            .setFontSize(8.5f).setFontColor(c(tema.suave()))
            .setMarginTop(4).setMarginBottom(4));
    }

    /** Línea "Etiqueta: valor" con la etiqueta en gris. */
    public void propiedad(String etiqueta, String valor) {
        doc.add(parrafoPropiedad(etiqueta, valor));
    }

    public Paragraph parrafoPropiedad(String etiqueta, String valor) {
        Paragraph p = new Paragraph().setMarginTop(0).setMarginBottom(2).setFontSize(9);
        p.add(new Text(etiqueta + ": ").setFont(normal).setFontColor(c(tema.suave())));
        p.add(new Text(valor).setFont(negrita).setFontColor(c(Diseno.TINTA)));
        return p;
    }

    /** Solo la etiqueta (gris) o solo el valor (negrita), para fichas alineadas. */
    public Paragraph parrafoDato(String texto, boolean esValor) {
        return new Paragraph(texto)
            .setFont(esValor ? negrita : normal).setFontSize(9)
            .setFontColor(c(esValor ? Diseno.TINTA : tema.suave())).setMargin(0);
    }

    /**
     * Fila de indicadores en tarjetas planas: borde fino y una raya índigo a la izquierda,
     * etiqueta gris arriba y el valor grande debajo (DEC-035). Cada elemento es {etiqueta, valor}.
     */
    public void indicadores(String[]... items) {
        Table t = new Table(UnitValue.createPercentArray(items.length)).useAllAvailableWidth();
        t.setMarginTop(2).setMarginBottom(8);
        for (int i = 0; i < items.length; i++) {
            Cell tarjeta = new Cell()
                .setBackgroundColor(c(tema.tarjeta()))
                .setBorder(tema.sobrio() ? Border.NO_BORDER : new SolidBorder(c(Diseno.BORDE), 0.6f))
                .setBorderLeft(tema.sobrio() ? Border.NO_BORDER : new SolidBorder(c(Diseno.MARCA), 3f))
                .setPaddingTop(6).setPaddingBottom(6).setPaddingLeft(8).setPaddingRight(6)
                .setKeepTogether(true);
            tarjeta.add(new Paragraph(items[i][0])
                .setFont(normal).setFontSize(7.5f).setFontColor(c(tema.sobrio() ? tema.suave() : Diseno.TEXTO_INDICADOR)).setMargin(0));
            tarjeta.add(new Paragraph(items[i][1])
                .setFont(negrita).setFontSize(12.5f).setFontColor(c(tema.fuerte()))
                .setMargin(0).setMarginTop(2));
            Table envoltura = new Table(1).useAllAvailableWidth().setBorder(Border.NO_BORDER);
            envoltura.addCell(tarjeta);
            t.addCell(new Cell().add(envoltura).setBorder(Border.NO_BORDER).setPadding(0)
                .setPaddingRight(i < items.length - 1 ? 4 : 0).setPaddingLeft(i > 0 ? 4 : 0)
                .setKeepTogether(true));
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

        float disponible = anchoUtil();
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

    private boolean medirPorRenglon;

    /** Tamaño de letra más pequeño al que se reduce una tabla para que quepa. */
    private static final float LETRA_MINIMA = 5.5f;

    /** Ancho mínimo de una columna de texto largo cuando la tabla no cabe. */
    private static final float ANCHO_MINIMO_TEXTO = 50f;

    /** Ancho de una columna a partir del cual se considera de texto largo y recibe el espacio sobrante. */
    private static final float ANCHO_TEXTO_LARGO = 80f;

    /** En las tablas que se ajustan al ancho, un título de dos renglones ocupa lo que su renglón más largo. */
    private float anchoDe(String texto) {
        if (!medirPorRenglon) {
            return negrita.getWidth(texto, tamTabla);
        }
        return (float) texto.lines().mapToDouble(r -> negrita.getWidth(r, tamTabla)).max().orElse(0);
    }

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
                            ancho += anchoDe(((Text) parte).getText());
                        }
                    }
                }
            }
            natural[c] = Math.max(natural[c], ancho + aireLateral());
        }
    }

    private Cell celdaEncabezado(String texto, TextAlignment alineacion) {
        Paragraph p = new Paragraph(texto)
            .setFont(negrita).setFontSize(tamTabla)
            .setFontColor(c(Diseno.BLANCO)).setMargin(0);
        return new Cell().add(p)
            .setTextAlignment(alineacion)
            .setVerticalAlignment(VerticalAlignment.MIDDLE)
            .setBackgroundColor(c(tema.encabezado()))
            .setBorder(Border.NO_BORDER)
            .setPaddingTop(5).setPaddingBottom(5).setPaddingLeft(rellenoLado).setPaddingRight(rellenoLado);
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
        boolean fuerte = esFuerte(tipo);
        int[] color;
        if (colorTexto != null) {
            color = colorTexto;
        } else if (fuerte) {
            color = tema.fuerte();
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

    /**
     * Celda que ocupa varias columnas (por ejemplo «Descanso» a lo ancho de la fila), con el mismo
     * formato que {@link #celda(String, TextAlignment, Fila, int[], float)}.
     */
    public Cell celdaUnida(String texto, TextAlignment alineacion, Fila tipo, int[] colorTexto, int columnas) {
        boolean fuerte = esFuerte(tipo);
        int[] color = colorTexto != null ? colorTexto : fuerte ? tema.fuerte() : Diseno.TINTA;
        Paragraph p = new Paragraph(texto == null ? "" : texto)
            .setFont(fuerte ? negrita : normal).setFontSize(tamTabla)
            .setFontColor(c(color)).setMargin(0).setMultipliedLeading(1.1f);
        return formatear(new Cell(1, columnas).add(p), alineacion, tipo, 0);
    }

    private static boolean esFuerte(Fila tipo) {
        return tipo != Fila.DATO && tipo != Fila.ZEBRA;
    }

    /** Encabezado de tabla con el relleno de las filas: para tablas compactas que no pasan por {@link #agregar}. */
    public Cell celdaEncabezadoCompacta(String texto, TextAlignment alineacion) {
        return celdaEncabezado(texto, alineacion)
            .setPaddingTop(rellenoFila + 0.5f).setPaddingBottom(rellenoFila + 0.5f)
            .setPaddingLeft(3).setPaddingRight(3);
    }

    /** Párrafo en negrita (títulos dentro de columnas). */
    public Paragraph parrafoNegrita(String texto, float tamano, int[] color) {
        return new Paragraph(texto).setFont(negrita).setFontSize(tamano).setFontColor(c(color)).setMargin(0);
    }

    /** Párrafo normal (subtítulos y notas dentro de columnas). */
    public Paragraph parrafoNormal(String texto, float tamano, int[] color) {
        return new Paragraph(texto).setFont(normal).setFontSize(tamano).setFontColor(c(color)).setMargin(0);
    }

    /** Celda con una barra horizontal proporcional (0 a 1). */
    public Cell celdaBarra(double proporcion, PdfFont fuenteBloques, Fila tipo) {
        int n = (int) Math.round(Math.max(0, Math.min(1, proporcion)) * 24);
        String barras = (fuenteBloques == null || n == 0) ? "" : "\u2588".repeat(n);
        Paragraph p = new Paragraph(barras).setFontSize(6)
            .setFontColor(c(tema.sobrio() ? tema.encabezado() : Diseno.MARCA)).setMargin(0);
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
            .setPaddingLeft(rellenoLado + sangria).setPaddingRight(rellenoLado)
            .setKeepTogether(true);
        switch (tipo) {
            case ZEBRA:
                if (!tema.sobrio()) {
                    cell.setBackgroundColor(c(Diseno.FONDO_ALTERNO));
                }
                cell.setBorderBottom(new SolidBorder(c(tema.linea()), 0.4f));
                break;
            case DESTACADA:
                cell.setBackgroundColor(c(tema.destacado()));
                cell.setBorderBottom(new SolidBorder(c(tema.linea()), 0.4f));
                break;
            case GRUPO:
                cell.setBackgroundColor(c(tema.sobrio() ? tema.tarjeta() : Diseno.FONDO_SUAVE));
                cell.setBorderBottom(new SolidBorder(c(tema.sobrio() ? tema.linea() : Diseno.BORDE), 0.4f));
                break;
            case SUBTOTAL:
                cell.setBorderTop(new SolidBorder(c(tema.sobrio() ? tema.encabezado() : Diseno.MARCA), 0.8f));
                cell.setBorderBottom(new SolidBorder(c(tema.linea()), 0.4f));
                break;
            case TOTAL:
                if (tema.sobrio()) {
                    cell.setBorderTop(new SolidBorder(c(tema.fuerte()), 1.2f));
                    cell.setBorderBottom(new SolidBorder(c(tema.fuerte()), 1.2f));
                    break;
                }
                cell.setBackgroundColor(c(Diseno.FONDO_TOTAL));
                cell.setBorderTop(new SolidBorder(c(Diseno.MEDIANOCHE), 1.2f));
                break;
            default:
                cell.setBorderBottom(new SolidBorder(c(tema.linea()), 0.4f));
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
                encabezado(canvas, tam, numero, total);
            }
            pie(canvas, tam, numero, total);
            canvas.release();
        }
    }

    /** Barra azul noche a todo el ancho: nombre del informe a la izquierda y «Página N de T» a la derecha. */
    private void encabezado(PdfCanvas canvas, Rectangle tam, int numero, int total) {
        float an = tam.getWidth();
        float abajo = tam.getHeight() - ALTO_FRANJA;
        canvas.saveState();
        canvas.setFillColor(c(tema.fuerte())).rectangle(0, abajo, an, ALTO_FRANJA).fill();
        canvas.restoreState();
        float yTexto = abajo + 8.5f;
        texto(canvas, negrita, 8.5f, Diseno.BLANCO, Diseno.APP + "  \u00b7  " + nombreInforme, margen, yTexto, false);
        texto(canvas, negrita, 8.5f, Diseno.BLANCO, "P\u00e1gina " + numero + " de " + total,
            an - margen, yTexto, true);
    }

    /** Pie discreto: marca y lema a la izquierda, fecha de generación a la derecha (sin encabezado, también la página). */
    private void pie(PdfCanvas canvas, Rectangle tam, int numero, int total) {
        float izq = margen;
        float der = tam.getWidth() - margen;
        float yPie = 22 + extra;
        canvas.saveState();
        canvas.setStrokeColor(c(tema.linea())).setLineWidth(0.6f)
            .moveTo(izq, yPie + 11).lineTo(der, yPie + 11).stroke();
        canvas.restoreState();
        texto(canvas, normal, 7.5f, tema.suave(), Diseno.APP + " \u00b7 " + Diseno.LEMA, izq, yPie, false);
        String derecha = "Generado el " + Diseno.fechaHoraActual()
            + (conEncabezado ? "" : "   \u00b7   P\u00e1gina " + numero + " de " + total);
        texto(canvas, normal, 7.5f, tema.suave(), derecha, der, yPie, true);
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
