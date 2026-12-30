package com.misgastos.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.kernel.pdf.PdfReader;
import com.itextpdf.kernel.pdf.canvas.parser.PdfTextExtractor;
import com.misgastos.service.AnalisisBiService.Alerta;
import com.misgastos.service.AnalisisBiService.GrupoRespuesta;
import com.misgastos.service.AnalisisBiService.MaquinaRespuesta;
import com.misgastos.service.AnalisisBiService.Pronostico;
import com.misgastos.service.AnalisisBiService.ResultadoAlertas;
import com.misgastos.service.AnalisisBiService.ResultadoRespuesta;
import com.misgastos.service.AnalisisBiService.ResultadoPronosticos;
import com.misgastos.service.AnalisisBiService.TipoAlerta;
import com.misgastos.service.DiagnosticoBiService.Diagnostico;
import com.misgastos.service.DiagnosticoBiService.Recomendacion;
import com.misgastos.service.EstadisticasService.Punto;
import com.misgastos.service.InformeBiService.Datos;
import com.misgastos.service.MapaCalorService.CeldaMaquina;
import com.misgastos.service.MapaCalorService.CeldaZona;
import com.misgastos.service.MapaCalorService.EfectoTraslado;
import com.misgastos.service.MapaCalorService.MapaCalor;
import com.misgastos.service.PlanoService.EstadoPlano;
import com.misgastos.service.PlanoService.MaquinaPlano;
import com.misgastos.service.TableroBiService.FilaEquipo;
import com.misgastos.service.TableroBiService.Periodo;
import com.misgastos.service.TableroBiService.PuestoRuleta;
import com.misgastos.service.TableroBiService.Tablero;
import com.misgastos.service.TableroBiService.Tendencias;
import java.io.File;
import java.io.FileInputStream;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Informe de negocios en PDF y Excel (DEC-057) con datos inventados; no toca la base. */
class InformeBiServiceTest {

    private static final Periodo P = Periodo.quincena(YearMonth.of(2026, 11), 2);

    @TempDir
    Path carpeta;

    private static BigDecimal b(long v) {
        return BigDecimal.valueOf(v);
    }

    static Datos datos() {
        List<FilaEquipo> maquinas = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            long dia = 90000 - i * 15000L;
            maquinas.add(new FilaEquipo(String.valueOf(9001 + i), "Sintética " + i, "Juego " + (i % 3), BigDecimal.ONE,
                    false, true, true, b(dia * 14), 14, b(dia), 14, b(400000), b(dia * 14 - 400000), b(dia * 13),
                    b(dia - 5000), i == 5 ? 3 : 0, i == 0 ? b(150000) : BigDecimal.ZERO));
        }
        maquinas.add(new FilaEquipo("9007", "Sintética sin lecturas", "Juego 1", BigDecimal.ONE, false, true, false,
                BigDecimal.ZERO, 0, null, 14, b(400000), b(-400000), null, null, 0, BigDecimal.ZERO));
        FilaEquipo ruleta = new FilaEquipo("Ruleta", "Ruleta", "", null, true, true, true, b(1400000), 14, b(100000), 14,
                b(400000), b(1000000), null, null, 0, BigDecimal.ZERO);
        List<PuestoRuleta> puestos = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            puestos.add(new PuestoRuleta(9052 + i, "Puesto " + (i + 1), true, b(175000), 14));
        }
        Tablero t = new Tablero(P, b(6650000), b(6000000), b(5250000), b(1400000), b(2800000), b(3850000), maquinas,
                ruleta, puestos, 1, b(52500), "La utilidad de la quincena fue $6.650.000. Datos inventados.");
        List<Punto> serie = new ArrayList<>();
        for (int i = 0; i < 12; i++) {
            serie.add(new Punto("Q" + (i % 2 + 1) + " " + (i / 2 + 6), 5000000 + (i % 4) * 400000L));
        }
        List<MaquinaPlano> enPlano = List.of(
                new MaquinaPlano(1L, 9001, "", "", 600, 55, 0, 44, 30, "A", LocalDate.of(2026, 12, 16)),
                new MaquinaPlano(2L, 9002, "", "", 950, 400, 90, 44, 30, "C", LocalDate.of(2026, 12, 16)),
                new MaquinaPlano(3L, 9003, "", "", 120, 675, 0, 44, 30, "D", LocalDate.of(2026, 12, 16)));
        EstadoPlano plano = new EstadoPlano(1L, "Plano", LocalDate.of(2026, 12, 16), PlanoService.elementosIniciales(),
                PlanoService.zonasIniciales(), enPlano, List.of(), 8, true, true);
        MapaCalor mapa = new MapaCalor(P, plano, true,
                List.of(new CeldaMaquina(1L, 9001, b(1260000), 14, b(90000), true),
                        new CeldaMaquina(2L, 9002, b(1050000), 14, b(75000), true),
                        new CeldaMaquina(3L, 9003, b(840000), 14, b(60000), true)),
                List.of(new CeldaZona("A", "Zona A", "#6366F1", 1, b(1260000), 14, b(90000), true),
                        new CeldaZona("C", "Zona C", "#10B981", 1, b(1050000), 14, b(75000), true),
                        new CeldaZona("D", "Zona D", "#64748B", 1, b(840000), 14, b(60000), true),
                        new CeldaZona("F", "Zona F", "#F97316", 0, BigDecimal.ZERO, 0, null, false)),
                // La ruleta del plano de referencia queda fuera de las zonas: sus puestos (1.400.000) van en «fuera
                // de las zonas» y la ruleta es solo resumen (DEC-063)
                b(1400000), b(2100000), b(1400000), b(100000), b(6650000), true);
        List<EfectoTraslado> efectos = List.of(new EfectoTraslado(9002, LocalDate.of(2026, 11, 20), "Zona D", "Zona C",
                10, b(60000), b(75000), b(50000), b(52000), true, "CALCULADO"));
        ResultadoAlertas alertas = new ResultadoAlertas(P, true, List.of(new Alerta(TipoAlerta.CAIDA, "9006",
                "Sintética 5", "$15.000 por día; lo usual es $60.000")), 7, List.of());
        ResultadoRespuesta resp = new ResultadoRespuesta(P, 2, List.of(
                new MaquinaRespuesta("9001", "Sintética 0", b(85000), b(90000), GrupoRespuesta.SIGUEN_ARRIBA),
                new MaquinaRespuesta("9006", "Sintética 5", b(60000), b(15000), GrupoRespuesta.BAJARON)), b(60000),
                b(52500), List.of("9007"), List.of());
        Pronostico casino = new Pronostico("Casino", "Casino completo", true, 24, Periodo.quincena(YearMonth.of(2026, 12), 1), "Promedio de las últimas 6 quincenas",
                400000, 360000, 440000, 30000, 35000, serie);
        ResultadoPronosticos pron = new ResultadoPronosticos(casino, List.of());
        Diagnostico diag = new Diagnostico(P, List.of("Parte de la utilidad es estimada."), List.of(
                new Recomendacion(1L, DiagnosticoBiService.MAQUINA_BAJA, "Máquina baja sostenida",
                        "La máquina 9006 estuvo en el 20 % más bajo 3 quincenas seguidas.", LocalDate.of(2026, 12, 16),
                        "2026-11-2", "PENDIENTE", null, null, 15000L, 15000L)));
        List<RentabilidadBiService.GrupoMarca> marcas = RentabilidadBiService.agrupar(maquinas,
                clave -> Integer.parseInt(clave) % 2 == 0 ? "Marca Par" : "Marca Impar");
        List<RentabilidadBiService.Recuperacion> compras = List.of(new RentabilidadBiService.Recuperacion("9001",
                "Sintética 0", "Marca Impar", LocalDate.of(2026, 1, 10), b(20000000), b(24000000), b(1000000),
                b(23000000), 115.0, LocalDate.of(2026, 9, 2), 7L, null));
        return new Datos(P, t, new Tendencias(serie, List.of()), mapa, efectos, alertas, resp, pron, diag, marcas,
                compras);
    }

    @Test
    void elPdfTraeTodasLasSecciones() throws Exception {
        File pdf = carpeta.resolve("informe.pdf").toFile();
        new InformeBiService(null, null, null, null).escribirPdf(datos(), pdf.getPath());
        copiarSiSePide(pdf);
        StringBuilder texto = new StringBuilder();
        int paginas;
        try (PdfDocument doc = new PdfDocument(new PdfReader(pdf))) {
            paginas = doc.getNumberOfPages();
            for (int i = 1; i <= paginas; i++) {
                texto.append(PdfTextExtractor.getTextFromPage(doc.getPage(i))).append('\n');
            }
        }
        String t = texto.toString();
        assertTrue(paginas >= 3, "páginas: " + paginas);
        for (String s : List.of("Informe de negocios", "MÁQUINAS POR UTILIDAD POR DÍA", "RULETA", "FRENTE AL PERIODO ANTERIOR",
                "TENDENCIA DEL CASINO", "UTILIDAD POR ZONA", "EFECTO DE LOS TRASLADOS", "RECOMENDACIONES Y SEGUIMIENTO",
                "¿QUÉ MÁQUINAS RESPONDEN?", "Siguen arriba", "PRONÓSTICO DE LA PRÓXIMA QUINCENA", "$6.650.000", "Zona A", "9006",
                "RENTABILIDAD POR MARCA", "Marca Impar", "RECUPERACIÓN DE LA COMPRA", "Recuperada el")) {
            assertTrue(t.contains(s), "falta en el PDF: " + s);
        }
    }

    @Test
    void elExcelTraeUnaHojaPorSeccionYElTotalDeZonasCuadra() throws Exception {
        File xlsx = carpeta.resolve("informe.xlsx").toFile();
        new InformeBiService(null, null, null, null).escribirExcel(datos(), xlsx.getPath());
        copiarSiSePide(xlsx);
        try (XSSFWorkbook libro = new XSSFWorkbook(new FileInputStream(xlsx))) {
            List<String> hojas = new ArrayList<>();
            for (int i = 0; i < libro.getNumberOfSheets(); i++) {
                hojas.add(libro.getSheetName(i));
            }
            assertEquals(List.of("Resumen", "Máquinas", "Ruleta", "Comparativo", "Tendencia", "Por marca",
                    "Recuperación", "Zonas", "Traslados",
                    "Alertas", "Recomendaciones", "Qué máquinas responden", "Pronósticos"), hojas);
            libro.getCreationHelper().createFormulaEvaluator().evaluateAll();
            Sheet zonas = libro.getSheet("Zonas");
            double total = Double.NaN;
            for (Row r : zonas) {
                Cell c0 = r.getCell(0);
                if (c0 != null && "Total".equals(c0.toString())) {
                    total = libro.getCreationHelper().createFormulaEvaluator().evaluate(r.getCell(2)).getNumberValue();
                }
            }
            assertEquals(6650000, total, 0.5, "el total de zonas debe ser el del Informe Casino");
            assertEquals(8, contarFilasConNumero(libro.getSheet("Ruleta"), 0));
        }
    }

    private static int contarFilasConNumero(Sheet hoja, int columna) {
        int n = 0;
        for (Row r : hoja) {
            Cell c = r.getCell(columna);
            if (c != null && c.getCellType() == CellType.NUMERIC) {
                n++;
            }
        }
        return n;
    }

    private static void copiarSiSePide(File f) throws Exception {
        String dir = System.getProperty("informe.dir");
        if (dir != null) {
            Files.copy(f.toPath(), Path.of(dir, f.getName()), StandardCopyOption.REPLACE_EXISTING);
        }
    }
}
