package com.misgastos.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.when;

import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.kernel.pdf.PdfReader;
import com.itextpdf.kernel.pdf.canvas.parser.PdfTextExtractor;
import com.misgastos.model.Categoria;
import com.misgastos.model.Gasto;
import com.misgastos.model.Maquina;
import com.misgastos.service.ContadoresInformeService.FilaCasino;
import com.misgastos.service.ContadoresInformeService.ResultadoCasino;
import com.misgastos.service.InformeGestionService.Extra;
import com.misgastos.service.InformeGestionService.Tipo;
import com.misgastos.service.PromedioService.FilaPromedio;
import com.misgastos.service.diseno.Diseno;
import com.misgastos.service.diseno.InformeHoja;
import com.misgastos.service.diseno.InformeHoja.FilaHoja;
import java.io.FileInputStream;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.test.util.ReflectionTestUtils;

/** DEC-095: el PDF de gestión trae las cuatro partes del Excel y los mismos valores. Datos sintéticos. */
class InformeGestionPdfTest {

    private static final LocalDate INICIO = LocalDate.of(2026, 12, 1);
    private static final LocalDate FIN = LocalDate.of(2026, 12, 30);
    private static final String[] HOJAS = {"Contadores", "Categoría y producto", "Utilidad", "Promedio"};
    private static final List<Extra> EXTRAS = List.of(
        new Extra("Ingreso de plata por retenciones", new BigDecimal("200000"), Tipo.SUMA),
        new Extra("Otro descuento", new BigDecimal("50000"), Tipo.RESTA),
        new Extra("Nequi", new BigDecimal("150000"), Tipo.INFORMATIVO));

    @TempDir
    Path carpeta;

    @Test
    void cadaValorEsElMismoDelExcel() throws Exception {
        comparar(servicio(4, 3), EXTRAS);
    }

    @Test
    void tambienCuandoLaUtilidadEsNegativaONoHayExtras() throws Exception {
        comparar(servicio(0, 3), null);
        comparar(servicio(4, 0), EXTRAS);
    }

    @Test
    void cadaParteEmpiezaEnSuPaginaYNadaSePierde() throws Exception {
        InformeGestionService servicio = servicio(90, 90);
        String ruta = carpeta.resolve("largo.pdf").toString();
        servicio.exportarPDF(2026, 12, INICIO, FIN, EXTRAS, ruta);
        List<String> paginas = new ArrayList<>();
        try (PdfDocument pdf = new PdfDocument(new PdfReader(ruta))) {
            for (int i = 1; i <= pdf.getNumberOfPages(); i++) {
                paginas.add(PdfTextExtractor.getTextFromPage(pdf.getPage(i)));
            }
        }
        for (InformeHoja parte : servicio.partesPDF(2026, 12, INICIO, FIN, EXTRAS)) {
            assertThat(paginas.stream().filter(p -> p.lines().skip(1).findFirst().orElse("").equals(parte.titulo())))
                .as(parte.titulo()).hasSize(1);
        }
        String todo = String.join("\n", paginas);
        for (int i = 0; i < 90; i++) {
            assertThat(todo).contains("Máquina " + i, "Producto " + i);
        }
        assertThat(paginas.get(1)).contains("Código");
    }

    private void comparar(InformeGestionService servicio, List<Extra> extras) throws Exception {
        String ruta = carpeta.resolve("gestion.xlsx").toString();
        servicio.exportarExcel(2026, 12, INICIO, FIN, extras, ruta);
        List<InformeHoja> partes = servicio.partesPDF(2026, 12, INICIO, FIN, extras);
        assertThat(partes).hasSize(HOJAS.length);
        try (InputStream entrada = new FileInputStream(ruta); XSSFWorkbook libro = new XSSFWorkbook(entrada)) {
            for (int i = 0; i < HOJAS.length; i++) {
                List<String> excel = new ArrayList<>();
                for (Row fila : libro.getSheet(HOJAS[i])) {
                    for (Cell celda : fila) {
                        excel.add(texto(celda));
                    }
                }
                List<String> pdf = partes.get(i).bloques().stream().flatMap(b -> b.filas().stream())
                    .map(FilaHoja::textos).flatMap(List::stream).map(String::toUpperCase).toList();
                List<String> tabla = excel.stream().map(String::toUpperCase).toList();
                List<String> sinVacios = pdf.stream().filter(t -> !t.isBlank()).toList();
                List<String> tablaSinVacios = tabla.stream().filter(t -> !t.isBlank()).toList();
                if (sinVacios.isEmpty()) {
                    assertThat(partes.get(i).nota()).as(HOJAS[i]).isNotBlank();
                    assertThat(tablaSinVacios).as(HOJAS[i]).contains(partes.get(i).nota().toUpperCase());
                } else {
                    assertThat(tablaSinVacios).as(HOJAS[i]).containsSubsequence(sinVacios);
                }
                long dinero = tablaSinVacios.stream().filter(t -> t.contains("$")).count();
                assertThat(sinVacios.stream().filter(t -> t.contains("$")).count()).as(HOJAS[i]).isEqualTo(dinero);
            }
        }
    }

    private static String texto(Cell celda) {
        CellType tipo = celda.getCellType() == CellType.FORMULA ? celda.getCachedFormulaResultType()
            : celda.getCellType();
        if (tipo != CellType.NUMERIC) {
            return celda.toString();
        }
        BigDecimal valor = BigDecimal.valueOf(celda.getNumericCellValue());
        return celda.getCellStyle().getDataFormatString().contains("$") ? Diseno.moneda(valor)
            : valor.stripTrailingZeros().toPlainString();
    }

    private static InformeGestionService servicio(int maquinas, int productos) {
        List<FilaCasino> filas = new ArrayList<>();
        BigDecimal total = BigDecimal.ZERO;
        for (int i = 0; i < maquinas; i++) {
            Maquina maquina = new Maquina();
            maquina.setCodigo(101L + i);
            maquina.setNombre("Máquina " + i);
            maquina.setSerial("S-" + i);
            maquina.setJuego("Juego " + i);
            maquina.setDenominacion(BigDecimal.ONE);
            BigDecimal utilidad = BigDecimal.valueOf(i % 3 == 1 ? -480_000 : 2_100_000);
            filas.add(new FilaCasino(maquina, utilidad, false));
            total = total.add(utilidad);
        }
        ContadoresInformeService contadores = spy(new ContadoresInformeService());
        doReturn(new ResultadoCasino(filas, total)).when(contadores).generarCasino(any(), any());

        List<Gasto> gastos = new ArrayList<>();
        for (int i = 0; i < productos; i++) {
            gastos.add(gasto(i % 2 == 0 ? "Servicios" : "Inversiones", "Producto " + i, 700_000 - i * 1_000L));
        }
        if (productos > 0) {
            gastos.add(gasto("Gastos Administrativos", "Coljuegos", 600_000));
        }
        GastoService gastoService = mock(GastoService.class);
        when(gastoService.listarPorPeriodo(any(), any())).thenReturn(gastos);
        PromedioService promedio = mock(PromedioService.class);
        when(promedio.generar(anyInt(), anyInt())).thenReturn(List.of(
            new FilaPromedio(11, new BigDecimal("42000000"), new BigDecimal("30500000"), false),
            new FilaPromedio(12, new BigDecimal("20000000"), new BigDecimal("32500000"), true)));

        InformeGestionService servicio = new InformeGestionService();
        ReflectionTestUtils.setField(servicio, "gastoService", gastoService);
        ReflectionTestUtils.setField(servicio, "contadoresInformeService", contadores);
        ReflectionTestUtils.setField(servicio, "promedioService", promedio);
        return servicio;
    }

    private static Gasto gasto(String categoria, String producto, long valor) {
        Categoria c = new Categoria();
        c.setNombre(categoria);
        Gasto gasto = new Gasto();
        gasto.setFecha(INICIO);
        gasto.setCategoria(c);
        gasto.setProducto(producto);
        gasto.setValorTotal(BigDecimal.valueOf(valor));
        return gasto;
    }
}
