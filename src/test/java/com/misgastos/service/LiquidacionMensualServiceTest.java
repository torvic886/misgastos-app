package com.misgastos.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.kernel.pdf.PdfReader;
import com.itextpdf.kernel.pdf.canvas.parser.PdfTextExtractor;
import com.misgastos.service.LiquidacionMensualService.FilaLiquidacion;
import com.misgastos.service.LiquidacionMensualService.Liquidacion;
import com.misgastos.service.diseno.InformeHoja;
import java.io.File;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.YearMonth;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Liquidación mensual (DEC-114): cifras calculadas a mano con los valores de la foto del propietario. */
class LiquidacionMensualServiceTest {

    private static final YearMonth DICIEMBRE = YearMonth.of(2026, 12);

    private static final int UTILIDAD_EN_ADELANTE = 5;

    @TempDir
    Path carpeta;

    private final LiquidacionMensualService informe = LiquidacionMensualDatos.servicio(DICIEMBRE);

    @Test
    void calculaCadaColumnaComoLaHojaDelPropietario() {
        Liquidacion r = informe.generar(DICIEMBRE);
        assertThat(r.utilidad()).isEqualByComparingTo("11000000"); // 10 - 1 + 2 millones
        assertThat(r.porcentaje()).isEqualByComparingTo("1440000"); // 12 % de 12 millones: la negativa no cuenta
        assertThat(r.coljuegos()).isEqualByComparingTo("14400"); // 1 % de 1.440.000
        assertThat(r.maquinasIva()).isEqualTo(36);
        assertThat(r.iva()).isEqualByComparingTo("6812496"); // el de la foto: 189.236 x 36
        assertThat(r.retencion()).isEqualByComparingTo("330000"); // 3 % de 11 millones
        assertThat(r.sinRetencion()).isEqualByComparingTo("10516084");
        assertThat(r.total()).isEqualByComparingTo("10846084");
    }

    @Test
    void laDeBajaConLecturasSaleSinPagarIva() {
        Liquidacion r = informe.generar(DICIEMBRE);
        assertThat(r.filas()).hasSize(37);
        assertThat(r.filas()).extracting(f -> f.maquina().getCodigo()).contains(1036L, 1040L)
            .doesNotContain(1041L, 1042L);
        assertThat(r.filas()).filteredOn(f -> !f.delMes()).extracting(f -> f.maquina().getCodigo())
            .containsExactly(1040L);
        FilaLiquidacion negativa = r.filas().get(1);
        assertThat(negativa.utilidad()).isEqualByComparingTo("-1000000");
        assertThat(negativa.porcentaje()).isZero();
        assertThat(negativa.coljuegos()).isZero();
    }

    @Test
    void lasPartesDeCadaMaquinaSumanElTotalDelMes() {
        Liquidacion r = informe.generar(DICIEMBRE);
        BigDecimal suma = r.filas().stream().map(FilaLiquidacion::total).reduce(BigDecimal.ZERO, BigDecimal::add);
        assertThat(suma).isCloseTo(r.total(), within(new BigDecimal("0.01")));
        assertThat(r.filas()).noneMatch(f -> f.delMes() && f.iva().signum() == 0);
        assertThat(informe.hoja(r).bloques().get(0).filas().get(0).textos().subList(8, 13))
            .containsExactly("$189.236", "$25.283", "$37.194", "$300.000", "$1.763.713");
        assertThat(r.filas().get(1).retencion()).isEqualByComparingTo("-30000");
        FilaLiquidacion baja = r.filas().get(36); // 240.000 + 2.400 + 60.000
        assertThat(baja.iva().add(baja.online()).add(baja.gastos())).isZero();
        assertThat(baja.total()).isEqualByComparingTo("302400");
        assertThat(informe.hoja(r).bloques().get(0).filas()).allSatisfy(f ->
            assertThat(f.textos().subList(UTILIDAD_EN_ADELANTE, 13)).doesNotContain(""));
    }

    @Test
    void siFaltanValoresLoDiceYNoInventa() {
        YearMonth antes = DICIEMBRE.minusMonths(1);
        assertThat(informe.faltantes(DICIEMBRE)).isNull();
        assertThat(informe.faltantes(antes)).contains("noviembre 2026", "IVA por máquina", "Máquinas › Parámetros");
        assertThatThrownBy(() -> informe.generar(antes)).hasMessageContaining("falta el valor");
    }

    @Test
    void laHojaYElTextoMuestranLosTotales() {
        Liquidacion r = informe.generar(DICIEMBRE);
        InformeHoja hoja = informe.hoja(r);
        var filas = hoja.bloques().get(0).filas();
        assertThat(filas.get(1).roja(5)).isTrue();
        assertThat(filas.get(filas.size() - 1).textos()).containsExactly("Total", "", "", "", "", "$11.000.000",
            "$1.440.000", "$14.400", "$6.812.496", "$910.188", "$1.339.000", "$330.000", "$10.846.084");
        assertThat(informe.texto(r)).contains("Diciembre 2026", "TOTAL SIN RETENCIÓN", "$10.516.084", "$10.846.084");
    }

    @Test
    void elPdfTraeLosMismosDatos() throws Exception {
        String ruta = carpeta.resolve("l.pdf").toString();
        informe.exportarPDF(DICIEMBRE, ruta);
        StringBuilder texto = new StringBuilder();
        try (PdfDocument pdf = new PdfDocument(new PdfReader(ruta))) {
            assertThat(pdf.getPage(1).getPageSize().getWidth()).isEqualTo(792);
            for (int i = 1; i <= pdf.getNumberOfPages(); i++) {
                texto.append(PdfTextExtractor.getTextFromPage(pdf.getPage(i)));
            }
        }
        InformeHoja hoja = informe.hoja(informe.generar(DICIEMBRE));
        hoja.bloques().forEach(b -> b.filas().forEach(f -> f.textos().forEach(t ->
            assertThat(texto.toString()).contains(t.split(" ")))));
    }

    @Test
    void elExcelDaLoMismoConFormulas() throws Exception {
        File archivo = carpeta.resolve("l.xlsx").toFile();
        informe.exportarExcel(DICIEMBRE, archivo.getPath());
        Liquidacion r = informe.generar(DICIEMBRE);
        try (XSSFWorkbook libro = new XSSFWorkbook(archivo)) {
            XSSFSheet hoja = libro.getSheetAt(0);
            Row total = buscar(hoja, "Total");
            double[] esperados = {11_000_000, 1_440_000, 14_400, 6_812_496, 910_188, 1_339_000, 330_000};
            for (int i = 0; i < esperados.length; i++) {
                assertThat(total.getCell(5 + i).getNumericCellValue()).as("columna " + (5 + i)).isEqualTo(esperados[i]);
            }
            for (int i = 0; i < r.filas().size(); i++) {
                FilaLiquidacion f = r.filas().get(i);
                Row fila = hoja.getRow(total.getRowNum() - r.filas().size() + i);
                assertThat(fila.getCell(8).getNumericCellValue()).isEqualTo(f.iva().doubleValue());
                assertThat(fila.getCell(9).getNumericCellValue()).isCloseTo(f.online().doubleValue(), within(0.01));
                assertThat(fila.getCell(11).getNumericCellValue()).isEqualTo(f.retencion().doubleValue());
                assertThat(fila.getCell(12).getNumericCellValue()).isCloseTo(f.total().doubleValue(), within(0.01));
            }
            assertThat(total.getCell(12).getNumericCellValue()).isEqualTo(r.total().doubleValue());
            assertThat(total.getCell(6).getCellType()).isEqualTo(CellType.FORMULA);
            assertThat(buscar(hoja, "Total sin retención").getCell(12).getNumericCellValue())
                .isEqualTo(r.sinRetencion().doubleValue());
            assertThat(buscar(hoja, "Total a pagar").getCell(12).getNumericCellValue())
                .isEqualTo(r.total().doubleValue());
        }
    }

    private static Row buscar(XSSFSheet hoja, String texto) {
        for (Row fila : hoja) {
            if (fila.getCell(0) != null && texto.equals(fila.getCell(0).toString())) {
                return fila;
            }
        }
        throw new AssertionError("No está la fila " + texto);
    }
}
