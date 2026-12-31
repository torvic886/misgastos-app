package com.misgastos.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.itextpdf.kernel.geom.Rectangle;
import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.kernel.pdf.PdfReader;
import com.itextpdf.kernel.pdf.canvas.parser.PdfTextExtractor;
import com.misgastos.model.Lectura;
import com.misgastos.model.Maquina;
import com.misgastos.service.UtilidadMensualService.FilaMeses;
import com.misgastos.service.UtilidadMensualService.ResultadoMeses;
import com.misgastos.service.diseno.InformeHoja;
import java.io.File;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** DEC-113: la misma utilidad de Casino Victory, repartida por meses, con total y promedio. */
class UtilidadMensualServiceTest {

    private static final LocalDate ENERO = LocalDate.of(2026, 1, 1);
    private static final LocalDate DICIEMBRE = LocalDate.of(2026, 12, 31);

    @TempDir
    Path carpeta;

    private final UtilidadMensualDatos datos = new UtilidadMensualDatos();
    private final UtilidadMensualService informe = datos.informe();

    @BeforeEach
    void lecturas() {
        Maquina completa = datos.maquina(101, "Completa", true);
        datos.lectura(completa, LocalDate.of(2025, 12, 31), Lectura.INICIAL, 0);
        for (int mes = 1; mes <= 12; mes++) {
            datos.lectura(completa, LocalDate.of(2026, mes, 16), Lectura.NORMAL, 700_000);
            datos.lectura(completa, LocalDate.of(2026, mes, 28), Lectura.NORMAL, mes == 5 ? -900_000 : 300_000);
            datos.lectura(completa, LocalDate.of(2026, mes, 28), Lectura.COPIA, 0);
        }
        // Entra en junio con su lectura inicial: el promedio cuenta desde julio
        Maquina nueva = datos.maquina(102, "Nueva", true);
        datos.lectura(nueva, LocalDate.of(2026, 6, 20), Lectura.INICIAL, 9_000_000);
        for (int mes = 7; mes <= 12; mes++) {
            datos.lectura(nueva, LocalDate.of(2026, mes, 16), Lectura.NORMAL, mes == 7 ? 330_002 : 3_000_000);
        }
        Maquina baja = datos.maquina(103, "Retirada", false);
        datos.lectura(baja, LocalDate.of(2025, 12, 31), Lectura.INICIAL, 0);
        datos.lectura(baja, LocalDate.of(2026, 2, 16), Lectura.NORMAL, 500_000);
        datos.maquina(104, "Sin lecturas", true);
        datos.maquina(105, "Baja sin lecturas", false);
    }

    @Test
    void cuadraConCasinoVictoryEnCualquierRango() {
        for (LocalDate[] rango : List.of(new LocalDate[] {ENERO, DICIEMBRE},
            new LocalDate[] {LocalDate.of(2026, 7, 1), DICIEMBRE},
            new LocalDate[] {LocalDate.of(2026, 4, 20), LocalDate.of(2026, 6, 25)},
            new LocalDate[] {LocalDate.of(2025, 11, 5), LocalDate.of(2027, 2, 3)})) {
            ResultadoMeses r = informe.generar(rango[0], rango[1]);
            var casino = datos.casino().generarCasino(rango[0], rango[1]);
            assertThat(r.filas()).extracting(FilaMeses::codigoTexto)
                .isEqualTo(casino.filas().stream().map(ContadoresInformeService.FilaCasino::codigoTexto).toList());
            assertThat(r.filas()).extracting(FilaMeses::total)
                .isEqualTo(casino.filas().stream().map(ContadoresInformeService.FilaCasino::utilidad).toList());
            assertThat(r.total()).isEqualByComparingTo(casino.total());
            for (int mes = 0; mes < r.meses().size(); mes++) {
                LocalDate desde = mes == 0 ? rango[0] : r.meses().get(mes).atDay(1);
                LocalDate hasta = mes == r.meses().size() - 1 ? rango[1] : r.meses().get(mes).atEndOfMonth();
                BigDecimal total = r.totales().get(mes);
                assertThat(total == null ? BigDecimal.ZERO : total)
                    .isEqualByComparingTo(datos.casino().generarCasino(desde, hasta).total());
            }
        }
    }

    @Test
    void elPromedioDivideSoloEntreLosMesesConUtilidad() {
        ResultadoMeses r = informe.generar(ENERO, DICIEMBRE);
        FilaMeses nueva = r.filas().get(1);
        assertThat(nueva.meses().subList(0, 6)).containsOnlyNulls();
        assertThat(nueva.total()).isEqualByComparingTo("15330002");
        assertThat(nueva.promedio()).isEqualByComparingTo("2555000"); // 15.330.002 / 6
        assertThat(r.filas().get(2).promedio()).isEqualByComparingTo("500000");
        FilaMeses sinLecturas = r.filas().get(3);
        assertThat(sinLecturas.total()).isZero();
        assertThat(sinLecturas.promedio()).isNull();
    }

    @Test
    void losMesesQueNoHanLlegadoNoBajanElPromedioDelTotal() {
        ResultadoMeses r = informe.generar(LocalDate.of(2026, 12, 1), LocalDate.of(2027, 11, 30));
        assertThat(r.meses()).hasSize(12);
        assertThat(r.promedio()).isEqualByComparingTo(r.total());
    }

    @Test
    void elExcelDaLoMismoConFormulas() throws Exception {
        File archivo = carpeta.resolve("u.xlsx").toFile();
        informe.exportarExcel(ENERO, DICIEMBRE, archivo.getPath());
        ResultadoMeses r = informe.generar(ENERO, DICIEMBRE);
        try (XSSFWorkbook libro = new XSSFWorkbook(archivo)) {
            XSSFSheet hoja = libro.getSheetAt(0);
            int encabezado = 0;
            while (hoja.getRow(encabezado) == null || hoja.getRow(encabezado).getCell(0) == null
                || !"Código".equals(hoja.getRow(encabezado).getCell(0).toString())) {
                encabezado++;
            }
            assertThat(hoja.getRow(encabezado).getCell(5).toString()).isEqualTo("Ene 2026");
            assertThat(hoja.getRow(encabezado).getCell(16).toString()).isEqualTo("Dic 2026");
            for (int i = 0; i < r.filas().size(); i++) {
                comparar(hoja.getRow(encabezado + 1 + i), r.filas().get(i).total(), r.filas().get(i).promedio());
            }
            Row total = hoja.getRow(encabezado + 1 + r.filas().size());
            comparar(total, r.total(), r.promedio());
            for (int mes = 0; mes < 12; mes++) {
                assertThat(total.getCell(5 + mes).getNumericCellValue())
                    .isEqualTo(r.totales().get(mes).doubleValue());
            }
        }
    }

    private static void comparar(Row fila, BigDecimal total, BigDecimal promedio) {
        assertThat(fila.getCell(17).getCellType()).isEqualTo(CellType.FORMULA);
        assertThat(fila.getCell(17).getNumericCellValue()).isEqualTo(total.doubleValue());
        if (promedio == null) {
            assertThat(fila.getCell(18).toString()).isEqualTo("—");
        } else {
            assertThat(Math.round(fila.getCell(18).getNumericCellValue())).isEqualTo(promedio.longValue());
        }
    }

    @Test
    void elPdfVaEnCartaAcostadaConLosMismosTextosDeLaHoja() throws Exception {
        String ruta = carpeta.resolve("u.pdf").toString();
        informe.exportarPDF(ENERO, DICIEMBRE, ruta);
        InformeHoja hoja = informe.hoja(informe.generar(ENERO, DICIEMBRE), ENERO, DICIEMBRE);
        try (PdfDocument pdf = new PdfDocument(new PdfReader(ruta))) {
            Rectangle papel = pdf.getPage(1).getPageSize();
            assertThat(papel.getWidth()).isEqualTo(792);
            assertThat(papel.getHeight()).isEqualTo(612);
            assertThat(pdf.getNumberOfPages()).isEqualTo(1);
            String texto = PdfTextExtractor.getTextFromPage(pdf.getPage(1));
            hoja.bloques().get(0).filas().forEach(f -> f.textos().forEach(t -> assertThat(texto).contains(t)));
            assertThat(texto).contains("Ene 2026", "Dic 2026", "Total utilidad", "Promedio mes");
        }
    }

    @Test
    void conMasDeDoceMesesElTotalSaleUnaSolaVez() {
        LocalDate fin = LocalDate.of(2027, 6, 30);
        InformeHoja hoja = informe.hoja(informe.generar(ENERO, fin), ENERO, fin);
        assertThat(hoja.bloques()).hasSize(2);
        assertThat(hoja.bloques().get(0).seccion()).isEqualTo("Ene 2026 a Dic 2026");
        assertThat(hoja.bloques().get(0).columnas()).doesNotContain("Total utilidad");
        assertThat(hoja.bloques().get(1).columnas()).contains("Jun 2027", "Total utilidad", "Promedio mes");
    }

    @Test
    void losValoresNegativosVanEnRojoYElTextoTraeTodo() {
        ResultadoMeses r = informe.generar(ENERO, DICIEMBRE);
        var fila = informe.hoja(r, ENERO, DICIEMBRE).bloques().get(0).filas().get(0);
        assertThat(fila.textos().get(6)).isEqualTo("-$200.000");
        assertThat(fila.roja(6)).isTrue();
        assertThat(fila.roja(7)).isFalse();
        assertThat(informe.texto(r, ENERO, DICIEMBRE)).contains("ENE 2026", "-$200.000", "103 (baja)", "TOTAL");
    }
}
