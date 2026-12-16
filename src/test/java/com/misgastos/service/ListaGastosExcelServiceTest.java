package com.misgastos.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.misgastos.model.Categoria;
import com.misgastos.model.Gasto;
import java.io.File;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Excel de Historial de Gastos con el diseño común. Datos sintéticos en una carpeta temporal. */
class ListaGastosExcelServiceTest {

    @TempDir
    Path carpeta;

    @Test
    void escribeTituloEncabezadoFilasYTotalConFormula() throws Exception {
        File archivo = carpeta.resolve("gastos.xlsx").toFile();
        List<Gasto> gastos = List.of(gasto(1L, "Papelería", "Hojas", 2, 5000),
                gasto(2L, "Aseo", "Jabón", 1, 12000));

        new ListaGastosExcelService().guardar(gastos, LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 15), "ho",
                archivo.getAbsolutePath());

        try (XSSFWorkbook libro = new XSSFWorkbook(archivo)) {
            XSSFSheet hoja = libro.getSheet("Gastos");
            assertThat(hoja).isNotNull();
            assertThat(texto(hoja)).contains("ExpenseFlow", "Historial de Gastos", "Del 01/12/2026 al 15/12/2026",
                    "Filtro: «ho»", "Producto", "Hojas", "Jabón", "TOTAL");
            Row encabezado = filaCon(hoja, "Producto");
            assertThat(encabezado.getCell(0).getCellStyle().getFillForegroundColorColor()).isNotNull();
            Row total = filaCon(hoja, "TOTAL");
            Cell suma = total.getCell(9);
            assertThat(suma.getCellFormula()).startsWith("SUM(J");
            libro.getCreationHelper().createFormulaEvaluator().evaluateFormulaCell(suma);
            assertThat(suma.getNumericCellValue()).isEqualTo(22000.0);
            assertThat(hoja.getPaneInformation()).isNotNull();
            assertThat(hoja.isDisplayGridlines()).isFalse();
        }
    }

    @Test
    void sinGastosElTotalEsCero() throws Exception {
        File archivo = carpeta.resolve("vacio.xlsx").toFile();

        new ListaGastosExcelService().guardar(List.of(), LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31), "",
                archivo.getAbsolutePath());

        try (XSSFWorkbook libro = new XSSFWorkbook(archivo)) {
            Row total = filaCon(libro.getSheet("Gastos"), "TOTAL");
            assertThat(total.getCell(9).getNumericCellValue()).isZero();
        }
    }

    private static Gasto gasto(Long id, String categoria, String producto, int cantidad, int unitario) {
        Categoria c = new Categoria();
        c.setNombre(categoria);
        Gasto g = new Gasto();
        g.setId(id);
        g.setFecha(LocalDate.of(2026, 12, 2));
        g.setHora(LocalTime.of(10, 30));
        g.setCategoria(c);
        g.setProducto(producto);
        g.setCantidad(cantidad);
        g.setValorUnitario(BigDecimal.valueOf(unitario));
        g.setValorTotal(BigDecimal.valueOf((long) unitario * cantidad));
        return g;
    }

    private static String texto(XSSFSheet hoja) {
        StringBuilder sb = new StringBuilder();
        hoja.forEach(r -> r.forEach(c -> sb.append(c.toString()).append('|')));
        return sb.toString();
    }

    private static Row filaCon(XSSFSheet hoja, String valor) {
        for (Row r : hoja) {
            for (Cell c : r) {
                if (valor.equals(c.toString())) {
                    return r;
                }
            }
        }
        throw new AssertionError("No está: " + valor);
    }
}
