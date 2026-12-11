package com.misgastos.service;

import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.kernel.pdf.PdfReader;
import com.itextpdf.kernel.pdf.canvas.parser.PdfTextExtractor;
import com.misgastos.model.Categoria;
import com.misgastos.model.Gasto;
import com.misgastos.model.Subcategoria;
import com.misgastos.service.diseno.Resumen;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Frase de resumen y subtotales de los informes PDF (DEC-035). Datos sintéticos. */
class InformeResumenTest {

    private static final LocalDate INICIO = LocalDate.of(2026, 12, 1);
    private static final LocalDate FIN = LocalDate.of(2026, 12, 31);

    @TempDir
    Path carpeta;

    @Test
    void laFraseNombraElTotalYLaCategoriaMayor() {
        String frase = Resumen.gastos(3, new BigDecimal("1000"),
            Map.of("Servicios", new BigDecimal("700"), "Aseo", new BigDecimal("300")), "categoría");
        assertTrue(frase.startsWith("Se registraron 3 gastos por $"), frase);
        assertTrue(frase.contains("La categoría con más gasto fue Servicios"), frase);
        assertTrue(frase.contains("70,0%"), frase);
    }

    @Test
    void sinMontosSoloQuedaLaPrimeraFrase() {
        String frase = Resumen.gastos(1, BigDecimal.ZERO, Map.of(), "categoría");
        assertTrue(frase.startsWith("Se registró 1 gasto por"), frase);
        assertEquals(-1, frase.indexOf("con más gasto"), frase);
    }

    @Test
    void elDesglosePorSubcategoriasTieneResumenYSubtotales() throws Exception {
        InformeService servicio = servicioCon(gastosDePrueba());
        Path pdf = carpeta.resolve("subcategorias.pdf");
        servicio.exportarSubCategoriasPDF(INICIO, FIN, pdf.toString());

        String texto = texto(pdf);
        assertTrue(texto.contains("Se registraron 3 gastos"), texto);
        assertTrue(texto.contains("Subtotal Servicios"), texto);
        assertTrue(texto.contains("Subtotal Aseo"), texto);
        assertTrue(texto.contains("Total general"), texto);
    }

    @Test
    void elInformePorCategoriaYProductoTieneSubtotales() throws Exception {
        InformeService servicio = servicioCon(gastosDePrueba());
        Path pdf = carpeta.resolve("categoria-producto.pdf");
        servicio.exportarCategoriaProductoPDF(INICIO, FIN, pdf.toString());

        String texto = texto(pdf);
        assertTrue(texto.contains("La categoría con más gasto fue Servicios"), texto);
        assertTrue(texto.contains("Subtotal Servicios"), texto);
        assertTrue(texto.contains("Subtotal Aseo"), texto);
    }

    private InformeService servicioCon(List<Gasto> gastos) {
        GastoService gastoService = mock(GastoService.class);
        when(gastoService.listarPorPeriodo(INICIO, FIN)).thenReturn(gastos);
        InformeService servicio = new InformeService();
        ReflectionTestUtils.setField(servicio, "gastoService", gastoService);
        return servicio;
    }

    private static List<Gasto> gastosDePrueba() {
        return List.of(
            gasto("Servicios", "Energía", "Luz", "500"),
            gasto("Servicios", "Internet", "Plan", "200"),
            gasto("Aseo", "Insumos", "Jabón", "300"));
    }

    private static Gasto gasto(String categoria, String subcategoria, String producto, String valor) {
        Categoria c = new Categoria();
        c.setNombre(categoria);
        Subcategoria s = new Subcategoria();
        s.setNombre(subcategoria);
        s.setCategoria(c);
        Gasto g = new Gasto();
        g.setFecha(LocalDate.of(2026, 12, 5));
        g.setHora(LocalTime.NOON);
        g.setCategoria(c);
        g.setSubcategoria(s);
        g.setProducto(producto);
        g.setCantidad(1);
        g.setValorUnitario(new BigDecimal(valor));
        g.setValorTotal(new BigDecimal(valor));
        return g;
    }

    private static String texto(Path pdf) throws Exception {
        StringBuilder sb = new StringBuilder();
        try (PdfDocument doc = new PdfDocument(new PdfReader(pdf.toString()))) {
            for (int i = 1; i <= doc.getNumberOfPages(); i++) {
                sb.append(PdfTextExtractor.getTextFromPage(doc.getPage(i))).append('\n');
            }
        }
        return sb.toString();
    }
}
