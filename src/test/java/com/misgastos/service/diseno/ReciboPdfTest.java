package com.misgastos.service.diseno;

import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.kernel.pdf.PdfReader;
import com.itextpdf.kernel.pdf.canvas.parser.PdfTextExtractor;
import com.misgastos.model.ComprobanteNomina;
import com.misgastos.model.Empleado;
import com.misgastos.service.CalculadoraRecibo;
import com.misgastos.service.CalculadoraRecibo.Entrada;
import com.misgastos.service.ReciboExportacionService.Periodo;
import com.misgastos.service.ReciboExportacionService.ReciboExportable;
import com.misgastos.service.ReciboService.Recibo;
import com.misgastos.service.diseno.ReciboPdf.Linea;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.YearMonth;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Pruebas del contenido del recibo en PDF. Todo en memoria o en una carpeta temporal: no usa la base real. */
class ReciboPdfTest {

    private static Empleado empleado() {
        Empleado e = new Empleado();
        e.setId(1L);
        e.setNombre("Cristian Angarita");
        e.setNombreCompleto("Cristian Rodriguez Angarita");
        e.setCedula("1094000000");
        e.setCargo("Operador de casino");
        return e;
    }

    private static Recibo recibo(long auxilio, int minHED, int minHEN, int minRN, int minHDF, int minHFN,
            long prestamos, long otras) {
        Entrada en = new Entrada(1_750_905L, 15, auxilio, 210, minHED, minHEN, minRN, minHDF, minHFN, 35, 125, 175,
                90, 4, 4, prestamos, otras);
        return new Recibo(empleado(), 15, en, CalculadoraRecibo.calcular(en));
    }

    private static long suma(List<Linea> lineas) {
        return lineas.stream().mapToLong(Linea::valor).sum();
    }

    @Test
    void losDevengadosSumanElTotalDevengado() {
        Recibo r = recibo(249_095L, 210, 150, 300, 1140, 120, 0, 0);

        List<Linea> lineas = ReciboPdf.devengados(r);

        assertThat(lineas).hasSize(7);
        assertThat(suma(lineas)).isEqualTo(r.resultado().totalDevengado());
        assertThat(lineas.get(0).concepto()).isEqualTo("Salario básico");
        assertThat(lineas.get(0).cantidad()).isEqualTo("15 días");
        assertThat(lineas.get(2).cantidad()).isEqualTo("3 h 30 min");
    }

    @Test
    void soloAparecenLosConceptosConHoras() {
        Recibo r = recibo(249_095L, 0, 0, 0, 0, 0, 0, 0);

        List<Linea> lineas = ReciboPdf.devengados(r);

        assertThat(lineas).extracting(Linea::concepto).containsExactly("Salario básico", "Auxilio de transporte");
        assertThat(suma(lineas)).isEqualTo(r.resultado().totalDevengado());
    }

    @Test
    void sinAuxilioNoHayLineaDeAuxilio() {
        Recibo r = recibo(0, 0, 0, 0, 0, 0, 0, 0);

        List<Linea> lineas = ReciboPdf.devengados(r);

        assertThat(lineas).extracting(Linea::concepto).containsExactly("Salario básico");
    }

    @Test
    void lasDeduccionesSumanElTotalDeDeducciones() {
        Recibo r = recibo(249_095L, 210, 150, 300, 1140, 120, 0, 0);

        List<Linea> lineas = ReciboPdf.deducciones(r);

        assertThat(lineas).extracting(Linea::concepto).containsExactly("Salud", "Pensión");
        assertThat(lineas.get(0).cantidad()).isEqualTo("4 %");
        assertThat(suma(lineas)).isEqualTo(r.resultado().totalDeducciones());
    }

    @Test
    void prestamosYOtrasDeduccionesSoloSiHay() {
        Recibo r = recibo(249_095L, 0, 0, 0, 0, 0, 50_000L, 20_000L);

        List<Linea> lineas = ReciboPdf.deducciones(r);

        assertThat(lineas).extracting(Linea::concepto)
                .containsExactly("Salud", "Pensión", "Préstamos", "Otras deducciones");
        assertThat(suma(lineas)).isEqualTo(r.resultado().totalDeducciones());
    }

    @Test
    void elTextoDeLasHoras() {
        assertThat(ReciboPdf.horas(120)).isEqualTo("2 h");
        assertThat(ReciboPdf.horas(210)).isEqualTo("3 h 30 min");
        assertThat(ReciboPdf.horas(30)).isEqualTo("30 min");
    }

    @Test
    void elPdfSeGeneraDeUnaPaginaConLosDatos(@TempDir Path carpeta) throws Exception {
        Recibo r = recibo(249_095L, 210, 150, 300, 1140, 120, 0, 0);
        ComprobanteNomina c = new ComprobanteNomina();
        c.setAnio(2026);
        c.setMes(12);
        c.setQuincena(1);
        c.setConsecutivo(1);
        ReciboExportable x = new ReciboExportable(r, new Periodo(YearMonth.of(2026, 12), 1), c);
        Path ruta = carpeta.resolve("recibo.pdf");

        ReciboPdf.generar(ruta.toString(), x);

        assertThat(ruta).exists();
        try (PdfDocument pdf = new PdfDocument(new PdfReader(ruta.toString()))) {
            assertThat(pdf.getNumberOfPages()).isEqualTo(1);
            String texto = PdfTextExtractor.getTextFromPage(pdf.getPage(1));
            assertThat(texto).contains("NOM-2026-00001").contains("Cristian Rodriguez Angarita")
                    .containsIgnoringCase("neto a pagar")
                    .contains(Diseno.moneda(BigDecimal.valueOf(r.resultado().neto())));
        }
    }
}