package com.misgastos.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.itextpdf.kernel.geom.Vector;
import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.kernel.pdf.PdfPage;
import com.itextpdf.kernel.pdf.PdfReader;
import com.itextpdf.kernel.pdf.canvas.parser.EventType;
import com.itextpdf.kernel.pdf.canvas.parser.PdfCanvasProcessor;
import com.itextpdf.kernel.pdf.canvas.parser.PdfTextExtractor;
import com.itextpdf.kernel.pdf.canvas.parser.data.IEventData;
import com.itextpdf.kernel.pdf.canvas.parser.data.TextRenderInfo;
import com.itextpdf.kernel.pdf.canvas.parser.listener.IEventListener;
import com.misgastos.model.Categoria;
import com.misgastos.model.Gasto;
import com.misgastos.service.diseno.InformeHoja;
import com.misgastos.service.diseno.InformeHoja.Bloque;
import com.misgastos.service.diseno.PdfEstilo.Fila;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** DEC-092: el PDF general cambia de colores, no de contenido, y todo queda dentro de los márgenes. */
class InformeGeneralPdfTest {

    private static final float MARGEN = 40f;
    private static final LocalDate INICIO = LocalDate.of(2026, 1, 1);
    private static final LocalDate FIN = LocalDate.of(2026, 12, 31);

    @TempDir
    Path carpeta;

    @ParameterizedTest
    @ValueSource(ints = {1, 4, 5, 12})
    void nadaSeSaleDeLosMargenesAlImprimir(int meses) throws Exception {
        try (PdfDocument pdf = exportar(gastos(meses))) {
            for (int n = 1; n <= pdf.getNumberOfPages(); n++) {
                PdfPage pagina = pdf.getPage(n);
                float ancho = pagina.getPageSize().getWidth();
                for (float[] x : extremos(pagina)) {
                    assertThat(x[0]).isGreaterThanOrEqualTo(MARGEN - 0.5f);
                    assertThat(x[1]).isLessThanOrEqualTo(ancho - MARGEN + 0.5f);
                }
            }
        }
    }

    @Test
    void elPdfTraeTodosLosTextosDelInforme() throws Exception {
        List<Gasto> gastos = gastos(3);
        InformeHoja informe = servicio(gastos).datosInformeGeneral(INICIO, FIN);
        Bloque tabla = informe.bloques().get(0);
        String texto;
        try (PdfDocument pdf = exportar(gastos)) {
            texto = PdfTextExtractor.getTextFromPage(pdf.getPage(1));
        }
        assertThat(tabla.columnas()).containsExactly("Categoría", "Ene 26", "Feb 26", "Mar 26", "Total", "% del total");
        assertThat(texto).contains("Informe general mensual", "01/01/2026 al 31/12/2026");
        tabla.filas().forEach(fila -> assertThat(texto).contains(String.join(" ", fila.textos())));
        informe.indicadores().forEach(par -> assertThat(texto).contains(par[0]).contains(par[1]));
    }

    @Test
    void laFilaDestacadaEsLaQueNombraLaFrase() {
        InformeHoja informe = servicio(gastos(2)).datosInformeGeneral(INICIO, FIN);
        assertThat(informe.bloques().get(0).filas()).filteredOn(fila -> fila.tipo() == Fila.DESTACADA)
            .singleElement().satisfies(fila -> assertThat(fila.textos().get(0)).isEqualTo("Talento Humano"));
        assertThat(informe.resumen()).contains("fue Talento Humano");
    }

    @Test
    void sinGastosNoHayTabla() throws Exception {
        assertThat(servicio(List.of()).datosInformeGeneral(INICIO, FIN).bloques()).isEmpty();
        try (PdfDocument pdf = exportar(List.of())) {
            assertThat(PdfTextExtractor.getTextFromPage(pdf.getPage(1))).contains("No hay gastos registrados");
        }
    }

    private PdfDocument exportar(List<Gasto> gastos) throws Exception {
        String ruta = carpeta.resolve("general.pdf").toString();
        servicio(gastos).exportarInformeGeneralPDF(INICIO, FIN, ruta);
        return new PdfDocument(new PdfReader(ruta));
    }

    private static InformeService servicio(List<Gasto> gastos) {
        GastoService origen = mock(GastoService.class);
        when(origen.listarPorPeriodo(any(), any())).thenReturn(gastos);
        return new InformeService(origen);
    }

    private static List<Gasto> gastos(int meses) {
        String[] nombres = {"Beneficios Clientes", "Gastos Administrativos", "Honorarios Profesionales", "Talento Humano"};
        long[] valores = {4_284_000, 874_900, 57_600, 11_201_316};
        List<Gasto> gastos = new ArrayList<>();
        for (int mes = 1; mes <= meses; mes++) {
            for (int i = 0; i < nombres.length; i++) {
                Categoria categoria = new Categoria();
                categoria.setNombre(nombres[i]);
                Gasto gasto = new Gasto();
                gasto.setFecha(LocalDate.of(2026, mes, 5));
                gasto.setCategoria(categoria);
                gasto.setValorTotal(BigDecimal.valueOf(valores[i]));
                gastos.add(gasto);
            }
        }
        return gastos;
    }

    private static List<float[]> extremos(PdfPage pagina) {
        List<float[]> extremos = new ArrayList<>();
        new PdfCanvasProcessor(new IEventListener() {
            @Override
            public void eventOccurred(IEventData dato, EventType tipo) {
                if (dato instanceof TextRenderInfo texto && !texto.getText().isBlank()) {
                    extremos.add(new float[] {texto.getBaseline().getStartPoint().get(Vector.I1),
                        texto.getBaseline().getEndPoint().get(Vector.I1)});
                }
            }

            @Override
            public Set<EventType> getSupportedEvents() {
                return Set.of(EventType.RENDER_TEXT);
            }
        }).processPageContent(pagina);
        return extremos;
    }
}
