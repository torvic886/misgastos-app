package com.misgastos.service;

import com.misgastos.model.Ventana;
import com.misgastos.model.ClaveParametro;
import com.misgastos.model.ParametroNomina;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.apache.poi.ss.usermodel.BorderStyle;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.HorizontalAlignment;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.VerticalAlignment;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFCellStyle;
import org.apache.poi.xssf.usermodel.XSSFColor;
import org.apache.poi.xssf.usermodel.XSSFFont;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Exporta e importa en Excel todo el historial de parametros de nomina. */
@Service
@Transactional
public class ParametroNominaExcelService {

    private static final String HOJA = "Parametros";
    private static final int ENCABEZADO = 3;
    private static final String[] COLUMNAS = {"Clave", "Concepto", "Valor", "Vigente desde", "Estado", "Nota"};

    /** estado: Nuevo, Igual o Distinto. */
    public record Fila(ParametroNomina dato, ParametroNomina actual, String estado) { }

    public record Revision(List<Fila> filas, List<String> errores) { }

    private final ParametroNominaService parametros;

    public ParametroNominaExcelService(ParametroNominaService parametros) {
        this.parametros = parametros;
    }

    public int exportar(File archivo) throws IOException {
        List<ParametroNomina> lista = parametros.listar();
        LocalDate hoy = LocalDate.now();
        Map<String, LocalDate> vigentes = new HashMap<>();
        for (ParametroNomina p : lista) {
            if (!p.getFechaDesde().isAfter(hoy)) {
                vigentes.merge(p.getClave(), p.getFechaDesde(), (a, b) -> a.isAfter(b) ? a : b);
            }
        }
        try (XSSFWorkbook libro = new XSSFWorkbook(); OutputStream salida = new FileOutputStream(archivo)) {
            Sheet hoja = libro.createSheet(HOJA);
            hoja.setDisplayGridlines(false);
            Map<String, XSSFCellStyle> estilos = new HashMap<>();

            Row titulo = hoja.createRow(0);
            titulo.setHeightInPoints(28);
            poner(titulo, 1, estilo(libro, estilos, 16, true, "312E81", null, null, false))
                    .setCellValue("ExpenseFlow \u00b7 Par\u00e1metros de n\u00f3mina");
            poner(hoja.createRow(1), 1, estilo(libro, estilos, 10, false, "5B6B82", null, null, false))
                    .setCellValue("Todo el historial \u00b7 generado el "
                            + hoy.format(DateTimeFormatter.ofPattern("dd/MM/yyyy")));

            Row cabecera = hoja.createRow(ENCABEZADO);
            cabecera.setHeightInPoints(24);
            for (int i = 0; i < COLUMNAS.length; i++) {
                poner(cabecera, i, estilo(libro, estilos, 11, true, "312E81", "EEF2FF", null, i > 1 && i < 5))
                        .setCellValue(COLUMNAS[i]);
            }

            int n = ENCABEZADO + 1;
            for (ParametroNomina p : lista) {
                ClaveParametro c = ClaveParametro.deNombre(p.getClave());
                String fondo = n % 2 == 0 ? "FFFFFF" : "F8FAFC";
                String estado = p.getFechaDesde().isAfter(hoy) ? "Futuro"
                        : p.getFechaDesde().equals(vigentes.get(p.getClave())) ? "Vigente hoy" : "Anterior";
                Row r = hoja.createRow(n++);
                r.setHeightInPoints(21);
                XSSFCellStyle normal = estilo(libro, estilos, 11, false, "1E293B", fondo, null, false);
                poner(r, 0, normal).setCellValue(p.getClave());
                poner(r, 1, normal).setCellValue(c == null ? p.getClave() : c.getEtiqueta());
                poner(r, 2, estilo(libro, estilos, 11, false, "1E293B", fondo, formato(c), true))
                        .setCellValue(p.getValor() / factor(c));
                poner(r, 3, estilo(libro, estilos, 11, false, "1E293B", fondo, "dd/mm/yyyy", true))
                        .setCellValue(p.getFechaDesde());
                XSSFCellStyle color = estado.equals("Vigente hoy")
                        ? estilo(libro, estilos, 11, true, "047857", "ECFDF5", null, true)
                        : estado.equals("Futuro") ? estilo(libro, estilos, 11, true, "4338CA", "EEF2FF", null, true)
                        : estilo(libro, estilos, 11, false, "5B6B82", fondo, null, true);
                poner(r, 4, color).setCellValue(estado);
                poner(r, 5, normal).setCellValue(p.getNota() == null ? "" : p.getNota());
            }

            int[] anchos = {34, 58, 18, 18, 16, 50};
            for (int i = 0; i < anchos.length; i++) {
                hoja.setColumnWidth(i, anchos[i] * 256);
            }
            hoja.setColumnHidden(0, true);
            hoja.createFreezePane(0, ENCABEZADO + 1);
            hoja.setAutoFilter(new CellRangeAddress(ENCABEZADO, Math.max(ENCABEZADO, n - 1), 0, 5));
            hoja.getPrintSetup().setLandscape(true);
            hoja.setFitToPage(true);
            hoja.getPrintSetup().setFitWidth((short) 1);
            hoja.getPrintSetup().setFitHeight((short) 0);
            libro.write(salida);
        }
        return lista.size();
    }

    private static Cell poner(Row r, int columna, XSSFCellStyle estilo) {
        Cell c = r.createCell(columna);
        c.setCellStyle(estilo);
        return c;
    }

    private static XSSFColor color(String hex) {
        int v = Integer.parseInt(hex, 16);
        return new XSSFColor(new byte[] {(byte) (v >> 16), (byte) (v >> 8), (byte) v}, null);
    }

    private static XSSFCellStyle estilo(XSSFWorkbook libro, Map<String, XSSFCellStyle> cache, int tam,
            boolean negrita, String texto, String fondo, String formato, boolean centro) {
        String llave = tam + "|" + negrita + texto + fondo + formato + centro;
        return cache.computeIfAbsent(llave, k -> {
            XSSFFont letra = libro.createFont();
            letra.setFontName("Segoe UI");
            letra.setFontHeightInPoints((short) tam);
            letra.setBold(negrita);
            letra.setColor(color(texto));
            XSSFCellStyle e = libro.createCellStyle();
            e.setFont(letra);
            e.setVerticalAlignment(VerticalAlignment.CENTER);
            e.setAlignment(centro ? HorizontalAlignment.CENTER : HorizontalAlignment.LEFT);
            if (fondo != null) {
                e.setFillForegroundColor(color(fondo));
                e.setFillPattern(FillPatternType.SOLID_FOREGROUND);
                e.setBorderBottom(BorderStyle.THIN);
                e.setBottomBorderColor(color("E2E8F0"));
            }
            if (formato != null) {
                e.setDataFormat(libro.createDataFormat().getFormat(formato));
            }
            return e;
        });
    }

    /** Cuantas unidades guardadas hay en 1 de la celda de Excel. */
    private static double factor(ClaveParametro c) {
        if (c == null) {
            return 1;
        }
        return switch (c) {
            case INICIO_JORNADA_NOCTURNA, FIN_JORNADA_NOCTURNA -> 24;
            case INICIO_NOCHE_DOMINICAL_FESTIVA -> 1440;
            case PCT_INCAPACIDAD_COMUN -> 100;
            default -> 1;
        };
    }

    private static String formato(ClaveParametro c) {
        if (c == null) {
            return "0";
        }
        return switch (c) {
            case INICIO_JORNADA_NOCTURNA, FIN_JORNADA_NOCTURNA, INICIO_NOCHE_DOMINICAL_FESTIVA -> "hh:mm";
            case SALARIO_MINIMO, AUXILIO_TRANSPORTE -> "\"$\" #,##0";
            case DIVISOR_HORA -> "0\" h/mes\"";
            case JORNADA_SEMANAL_HORAS -> "0\" h\"";
            case PCT_INCAPACIDAD_COMUN -> "0.00\" %\"";
            default -> "0\" %\"";
        };
    }

    /** Lee y compara con la base. No guarda nada. */
    public Revision revisar(File archivo) throws IOException {
        Map<String, ParametroNomina> actuales = new HashMap<>();
        parametros.listar().forEach(p -> actuales.put(p.getClave() + "|" + p.getFechaDesde(), p));
        List<Fila> filas = new ArrayList<>();
        List<String> errores = new ArrayList<>();
        Set<String> vistas = new HashSet<>();
        try (InputStream entrada = new FileInputStream(archivo); Workbook libro = WorkbookFactory.create(entrada)) {
            Sheet hoja = libro.getSheet(HOJA);
            if (hoja == null || hoja.getRow(ENCABEZADO) == null) {
                throw new RuntimeException("El archivo no es una exportaci\u00f3n de par\u00e1metros. Exp\u00f3rtelo de nuevo");
            }
            for (int i = 0; i < COLUMNAS.length; i++) {
                if (!COLUMNAS[i].equals(texto(hoja.getRow(ENCABEZADO), i))) {
                    throw new RuntimeException("Falta la columna " + COLUMNAS[i]);
                }
            }
            for (int n = ENCABEZADO + 1; n <= hoja.getLastRowNum(); n++) {
                Row r = hoja.getRow(n);
                if (r == null || (texto(r, 0).isEmpty() && texto(r, 2).isEmpty() && texto(r, 3).isEmpty())) {
                    continue;
                }
                try {
                    ParametroNomina p = leer(r);
                    String llave = p.getClave() + "|" + p.getFechaDesde();
                    if (!vistas.add(llave)) {
                        throw new RuntimeException("repetido en el archivo");
                    }
                    ParametroNomina a = actuales.get(llave);
                    String estado = a == null ? "Nuevo"
                            : a.getValor().equals(p.getValor()) && Objects.equals(a.getNota(), p.getNota())
                                    ? "Igual" : "Distinto";
                    filas.add(new Fila(p, a, estado));
                } catch (Exception e) {
                    errores.add("Fila " + (n + 1) + ": " + e.getMessage());
                }
            }
        }
        if (filas.isEmpty() && errores.isEmpty()) {
            errores.add("El archivo no tiene datos");
        }
        return new Revision(filas, errores);
    }

    /** Todo o nada: si una fila falla, no queda nada guardado. */
    @RequierePermiso(value = Ventana.NOMINA, soloAdministrador = true)
    public int importar(List<Fila> filas, boolean reemplazar) {
        int cambios = 0;
        for (Fila f : filas) {
            ParametroNomina p = f.dato();
            if ("Nuevo".equals(f.estado())) {
                parametros.crear(ClaveParametro.deNombre(p.getClave()), p.getValor(), p.getFechaDesde(), p.getNota());
                cambios++;
            } else if (reemplazar && "Distinto".equals(f.estado())) {
                parametros.actualizar(f.actual().getId(), p.getValor(), p.getFechaDesde(), p.getNota());
                cambios++;
            }
        }
        return cambios;
    }

    private ParametroNomina leer(Row r) {
        ClaveParametro c = ClaveParametro.deNombre(texto(r, 0));
        if (c == null) {
            throw new RuntimeException("clave desconocida " + texto(r, 0));
        }
        Cell celdaValor = r.getCell(2);
        if (celdaValor == null || celdaValor.getCellType() != CellType.NUMERIC) {
            throw new RuntimeException("el valor de " + c.getEtiqueta() + " debe ser un n\u00famero u hora");
        }
        double exacto = celdaValor.getNumericCellValue() * factor(c);
        long redondo = Math.round(exacto);
        if (Math.abs(exacto - redondo) > 0.000001) {
            throw new RuntimeException("el valor de " + c.getEtiqueta() + " tiene decimales no permitidos");
        }
        if (redondo < c.getMinimo() || redondo > c.getMaximo()) {
            throw new RuntimeException("valor fuera de rango para " + c.getEtiqueta());
        }
        LocalDate desde;
        try {
            Cell celda = r.getCell(3);
            desde = celda != null && celda.getCellType() == CellType.NUMERIC && DateUtil.isCellDateFormatted(celda)
                    ? celda.getLocalDateTimeCellValue().toLocalDate()
                    : LocalDate.parse(texto(r, 3), DateTimeFormatter.ofPattern("d/M/yyyy"));
        } catch (Exception e) {
            throw new RuntimeException("fecha no v\u00e1lida, use d\u00eda/mes/a\u00f1o");
        }
        String nota = texto(r, 5).replaceAll("\\s+", " ");
        if (nota.length() > 200) {
            throw new RuntimeException("la nota pasa de 200 caracteres");
        }
        ParametroNomina p = new ParametroNomina();
        p.setClave(c.name());
        p.setValor((int) redondo);
        p.setFechaDesde(desde);
        p.setNota(nota.isEmpty() ? null : nota);
        return p;
    }

    private static String texto(Row r, int i) {
        Cell c = r.getCell(i);
        return c == null ? "" : new DataFormatter().formatCellValue(c).trim();
    }
}