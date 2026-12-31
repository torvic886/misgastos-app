package com.misgastos.service.diseno;

import org.apache.poi.ss.usermodel.BorderStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.HorizontalAlignment;
import org.apache.poi.ss.usermodel.VerticalAlignment;
import org.apache.poi.xssf.usermodel.XSSFCellStyle;
import org.apache.poi.xssf.usermodel.XSSFColor;
import org.apache.poi.xssf.usermodel.XSSFDataFormat;
import org.apache.poi.xssf.usermodel.XSSFFont;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import java.io.FileOutputStream;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

/**
 * Estilos de los libros de Excel: misma paleta y jerarquía que los PDF.
 * Los estilos se crean una sola vez y se reutilizan.
 */
public class ExcelEstilo {

    /** Papel de una fila dentro de la tabla. */
    public enum Rol { DATO, GRUPO, TOTAL, INDICADOR, INDICADOR_DINERO }

    /** Formato de una celda. */
    public enum Fmt { TEXTO, CENTRO, FECHA, HORA, ID, ENTERO, MONEDA, SIGNO, PCT, PCT_SIGNO }

    private static final String FUENTE = "Calibri";

    private final XSSFWorkbook libro = new XSSFWorkbook();
    private final XSSFDataFormat formato = libro.createDataFormat();
    private final Map<String, XSSFCellStyle> estilos = new HashMap<>();
    private final Map<String, XSSFFont> fuentes = new HashMap<>();
    private final TemaPdf tema;

    public ExcelEstilo() {
        this(TemaPdf.AZUL_NOCHE);
    }

    /** Solo cambia los colores; formatos, fórmulas y anchos son los mismos en todos los temas (DEC-094). */
    public ExcelEstilo(TemaPdf tema) {
        this.tema = tema;
    }

    /** El color de siempre, o el del tema si el informe pidió otro. */
    private int[] segun(int[] deSiempre, int[] delTema) {
        return tema == TemaPdf.AZUL_NOCHE ? deSiempre : delTema;
    }

    public XSSFWorkbook libro() {
        return libro;
    }

    // ==================== ESTILOS ESPECIALES ====================

    public XSSFCellStyle titulo() {
        return especial("titulo", fuente(true, false, 16, tema.fuerte()), null, null, HorizontalAlignment.LEFT);
    }

    /** Franja oscura de la marca, arriba de cada hoja. */
    public XSSFCellStyle banda() {
        return especial("banda", fuente(true, false, 14, Diseno.BLANCO), tema.fuerte(), null, HorizontalAlignment.LEFT);
    }

    /** Letra del lema dentro de la franja (texto enriquecido). */
    public XSSFFont fuenteLema() {
        return fuente(false, false, 10, segun(Diseno.TEXTO_LEMA, tema.linea()));
    }

    /** Línea azul de marca bajo la franja. */
    public XSSFCellStyle lineaMarca() {
        int[] marca = segun(Diseno.MARCA, tema.encabezado());
        return especial("lineaMarca", fuente(false, false, 2, marca), marca, null, HorizontalAlignment.LEFT);
    }

    public XSSFCellStyle subtitulo() {
        return especial("subtitulo", fuente(false, false, 10, tema.suave()), null, null, HorizontalAlignment.LEFT);
    }

    public XSSFCellStyle seccion() {
        return especial("seccion", fuente(true, false, 11, tema.fuerte()), null,
                segun(Diseno.MARCA, tema.encabezado()), HorizontalAlignment.LEFT);
    }

    public XSSFCellStyle nota() {
        return especial("nota", fuente(false, true, 9, tema.suave()), null, null, HorizontalAlignment.LEFT);
    }

    public XSSFCellStyle encabezado(HorizontalAlignment alineacion) {
        String clave = "encabezado" + alineacion;
        XSSFCellStyle existente = estilos.get(clave);
        if (existente != null) {
            return existente;
        }
        XSSFCellStyle s = libro.createCellStyle();
        s.setFont(fuente(true, false, 10, Diseno.BLANCO));
        s.setAlignment(alineacion);
        s.setVerticalAlignment(VerticalAlignment.CENTER);
        rellenar(s, tema.encabezado());
        bordes(s, tema.encabezado());
        estilos.put(clave, s);
        return s;
    }

    private XSSFCellStyle especial(String clave, XSSFFont fuente, int[] relleno, int[] bordeInferior,
                                   HorizontalAlignment alineacion) {
        XSSFCellStyle existente = estilos.get(clave);
        if (existente != null) {
            return existente;
        }
        XSSFCellStyle s = libro.createCellStyle();
        s.setFont(fuente);
        s.setAlignment(alineacion);
        s.setVerticalAlignment(VerticalAlignment.CENTER);
        if (relleno != null) {
            rellenar(s, relleno);
        }
        if (bordeInferior != null) {
            s.setBorderBottom(BorderStyle.THIN);
            s.setBottomBorderColor(color(bordeInferior));
        }
        estilos.put(clave, s);
        return s;
    }

    // ==================== ESTILOS DE DATOS ====================

    public XSSFCellStyle estilo(Rol rol, boolean zebra, Fmt fmt) {
        String clave = rol + "|" + zebra + "|" + fmt;
        XSSFCellStyle existente = estilos.get(clave);
        if (existente != null) {
            return existente;
        }
        XSSFCellStyle s = libro.createCellStyle();
        int[] colorTexto;
        switch (rol) {
            case GRUPO:
            case TOTAL:
                colorTexto = tema.fuerte();
                break;
            case INDICADOR:
                colorTexto = segun(Diseno.VALOR_INDICADOR, tema.fuerte());
                break;
            case INDICADOR_DINERO:
                colorTexto = segun(Diseno.VALOR_DINERO, tema.fuerte());
                break;
            default:
                colorTexto = Diseno.TINTA;
                break;
        }
        s.setFont(fuente(rol != Rol.DATO, false, rol == Rol.INDICADOR || rol == Rol.INDICADOR_DINERO ? 11 : 10,
                colorTexto));
        s.setAlignment(alineacion(fmt));
        s.setVerticalAlignment(VerticalAlignment.CENTER);
        s.setDataFormat(formato.getFormat(patron(fmt)));

        int[] borde = segun(Diseno.BORDE, tema.linea());
        switch (rol) {
            case GRUPO:
                rellenar(s, segun(Diseno.FONDO_SUAVE, tema.tarjeta()));
                bordes(s, borde);
                break;
            case TOTAL:
                rellenar(s, segun(Diseno.FONDO_TOTAL, tema.destacado()));
                bordes(s, borde);
                s.setBorderTop(BorderStyle.MEDIUM);
                s.setTopBorderColor(color(tema.fuerte()));
                break;
            case INDICADOR:
            case INDICADOR_DINERO:
                // Tarjeta plana: fondo suave, borde fino y raya índigo a la izquierda de la etiqueta (DEC-035)
                s.setWrapText(fmt == Fmt.TEXTO);   // etiqueta larga en dos líneas
                rellenar(s, tema.tarjeta());
                bordes(s, borde);
                if (fmt == Fmt.TEXTO) {
                    s.setBorderLeft(BorderStyle.THICK);
                    s.setLeftBorderColor(color(segun(Diseno.MARCA, tema.encabezado())));
                }
                break;
            default:
                if (zebra) {
                    rellenar(s, segun(Diseno.FONDO_ALTERNO, tema.tarjeta()));
                }
                bordes(s, borde);
                break;
        }
        estilos.put(clave, s);
        return s;
    }
    
    private void bordes(XSSFCellStyle s, int[] rgb) {
        XSSFColor c = color(rgb);
        s.setBorderTop(BorderStyle.THIN);
        s.setTopBorderColor(c);
        s.setBorderBottom(BorderStyle.THIN);
        s.setBottomBorderColor(c);
        s.setBorderLeft(BorderStyle.THIN);
        s.setLeftBorderColor(c);
        s.setBorderRight(BorderStyle.THIN);
        s.setRightBorderColor(c);
    }

    private HorizontalAlignment alineacion(Fmt fmt) {
        switch (fmt) {
            case TEXTO:
                return HorizontalAlignment.LEFT;
            case CENTRO:
            case FECHA:
            case HORA:
            case ID:
                return HorizontalAlignment.CENTER;
            default:
                return HorizontalAlignment.RIGHT;
        }
    }

    private String patron(Fmt fmt) {
        switch (fmt) {
            case FECHA:
                return "dd/mm/yyyy";
            case HORA:
                return "hh:mm:ss";
            case ID:
                return "0";
            case ENTERO:
                return "#,##0";
            case MONEDA:
                return "\"$\"#,##0";
            case SIGNO:
                return "+\"$\"#,##0;-\"$\"#,##0;\"$\"0";
            case PCT:
                return "0.0%";
            case PCT_SIGNO:
                return "+0.0%;-0.0%;0.0%";
            default:
                return "General";
        }
    }

    // ==================== UTILIDADES ====================

    private void rellenar(XSSFCellStyle s, int[] rgb) {
        s.setFillForegroundColor(color(rgb));
        s.setFillPattern(FillPatternType.SOLID_FOREGROUND);
    }

    private XSSFFont fuente(boolean negrita, boolean cursiva, double tamano, int[] rgb) {
        String clave = negrita + "|" + cursiva + "|" + tamano + "|" + rgb[0] + "," + rgb[1] + "," + rgb[2];
        XSSFFont existente = fuentes.get(clave);
        if (existente != null) {
            return existente;
        }
        XSSFFont f = libro.createFont();
        f.setFontName(FUENTE);
        f.setFontHeightInPoints((short) Math.round(tamano));
        f.setBold(negrita);
        f.setItalic(cursiva);
        f.setColor(color(rgb));
        fuentes.put(clave, f);
        return f;
    }

    public static XSSFColor color(int[] rgb) {
        return new XSSFColor(new byte[]{(byte) rgb[0], (byte) rgb[1], (byte) rgb[2]}, null);
    }

    /** Calcula las fórmulas, guarda el archivo y cierra el libro. */
    public void guardar(String ruta) throws IOException {
        try (XSSFWorkbook cerrar = libro) {
            libro.getCreationHelper().createFormulaEvaluator().evaluateAll();
            try (FileOutputStream salida = new FileOutputStream(ruta)) {
                libro.write(salida);
            }
        }
    }
}
