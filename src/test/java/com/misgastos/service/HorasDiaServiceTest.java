package com.misgastos.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.kernel.pdf.PdfReader;
import com.itextpdf.kernel.pdf.canvas.parser.PdfTextExtractor;
import com.misgastos.model.ClaveParametro;
import com.misgastos.model.Descanso;
import com.misgastos.model.Empleado;
import com.misgastos.model.Novedad;
import com.misgastos.model.Programacion;
import com.misgastos.model.Turno;
import com.misgastos.repository.DescansoRepository;
import com.misgastos.repository.NovedadRepository;
import com.misgastos.repository.ProgramacionRepository;
import com.misgastos.service.HorasDiaService.FilaDia;
import com.misgastos.service.HorasDiaService.Tarjeta;
import com.misgastos.service.HorasQuincenaService.Detalle;
import com.misgastos.service.HorasQuincenaService.DiaHoras;
import com.misgastos.service.HorasQuincenaService.FilaHoras;
import java.io.File;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.ToIntFunction;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * DEC-043: «Horas día por día». Los días suman exactamente la fila de Horas por quincena, y el PDF lleva
 * una hoja por persona elegida. Datos sintéticos, sin base de datos.
 */
class HorasDiaServiceTest {

    /** Primera quincena de noviembre de 2026: el 1 es domingo. */
    private static final LocalDate DESDE = LocalDate.of(2026, 11, 1);
    private static final LocalDate HASTA = LocalDate.of(2026, 11, 15);

    private final Turno t1 = turno(1L, "1");
    private final Turno t2 = turno(2L, "2");
    private final Empleado ana = empleado(1L, "Ana Sintética");
    private final Empleado beto = empleado(2L, "Beto Sintético");

    private final List<Programacion> programacion = new ArrayList<>();
    private final List<Descanso> descansos = new ArrayList<>();
    private final List<Novedad> novedades = new ArrayList<>();
    private HorasQuincenaService horas;
    private HorasDiaService servicio;

    @BeforeEach
    void preparar() {
        // Ana: domingo 1 T1, martes 3 T2, sábado 7 T1, sábado 14 T2, descanso el 8
        programacion.add(fila(LocalDate.of(2026, 11, 1), t1, ana, 8, 30, 15, 30));
        programacion.add(fila(LocalDate.of(2026, 11, 3), t2, ana, 16, 0, 23, 30));
        programacion.add(fila(LocalDate.of(2026, 11, 7), t1, ana, 8, 30, 17, 0));
        programacion.add(fila(LocalDate.of(2026, 11, 14), t2, ana, 17, 0, 0, 30));
        descansos.add(descanso(LocalDate.of(2026, 11, 8), ana));
        // Beto: lunes 2 T1 y una incapacidad el 5
        programacion.add(fila(LocalDate.of(2026, 11, 2), t1, beto, 8, 30, 16, 0));
        Novedad inc = new Novedad();
        inc.setEmpleado(beto);
        inc.setTipo("INCAPACIDAD");
        inc.setFechaDesde(LocalDate.of(2026, 11, 5));
        inc.setFechaHasta(LocalDate.of(2026, 11, 5));
        novedades.add(inc);

        ProgramacionRepository progRepo = mock(ProgramacionRepository.class);
        when(progRepo.findByFechaBetweenOrderByFechaAscTurnoOrdenAscPosicionAsc(any(), any())).thenReturn(programacion);
        DescansoRepository descRepo = mock(DescansoRepository.class);
        when(descRepo.findByFechaBetweenOrderByFechaAsc(any(), any())).thenReturn(descansos);
        NovedadRepository novRepo = mock(NovedadRepository.class);
        when(novRepo.findByFechaDesdeLessThanEqualAndFechaHastaGreaterThanEqualOrderByFechaDesdeAsc(any(), any()))
                .thenReturn(novedades);
        FestivoService festivos = mock(FestivoService.class);
        when(festivos.fechasEntre(any(), any())).thenReturn(Set.of());
        EmpleadoService empleados = mock(EmpleadoService.class);
        when(empleados.listarTodos()).thenReturn(List.of(ana, beto));
        ParametroNominaService parametros = mock(ParametroNominaService.class);
        when(parametros.valorVigente(eq(ClaveParametro.INICIO_JORNADA_NOCTURNA), any())).thenReturn(19);
        when(parametros.valorVigente(eq(ClaveParametro.FIN_JORNADA_NOCTURNA), any())).thenReturn(6);
        horas = new HorasQuincenaService(progRepo, descRepo, festivos, empleados, parametros, novRepo);
        horas.setReglaPapel(true);

        NovedadService novedadService = mock(NovedadService.class);
        when(novedadService.listarEntre(any(), any())).thenReturn(novedades);
        servicio = new HorasDiaService(horas, festivos, novedadService, mock(ProgramacionService.class));
    }

    @Test
    void losDiasSumanExactamenteLaFilaDeLaQuincena() {
        for (Detalle d : horas.detalle(DESDE, HASTA)) {
            FilaHoras f = d.fila();
            assertThat(suma(d, DiaHoras::minOrdinariaDiurna)).isEqualTo(f.minOrdinariaDiurna());
            assertThat(suma(d, DiaHoras::minRN)).isEqualTo(f.minRN());
            assertThat(suma(d, DiaHoras::minHED)).isEqualTo(f.minHED());
            assertThat(suma(d, DiaHoras::minHEN)).isEqualTo(f.minHEN());
            assertThat(suma(d, DiaHoras::minHDF)).isEqualTo(f.minHDF());
            assertThat(suma(d, DiaHoras::minHFN)).isEqualTo(f.minHFN());
            assertThat(suma(d, DiaHoras::minTotal)).isEqualTo(f.minTotal());
        }
        assertThat(horas.calcular(DESDE, HASTA)).isEqualTo(horas.detalle(DESDE, HASTA).stream().map(Detalle::fila).toList());
    }

    @Test
    void laTarjetaTieneUnaFilaPorDiaYLosTotalesDeLaTabla() {
        Tarjeta t = tarjeta(ana);
        assertThat(t.filas()).hasSize(15);
        assertThat(t.turnos()).isEqualTo(4);
        assertThat(t.descansos()).containsExactly(LocalDate.of(2026, 11, 8));

        FilaDia domingo = t.filas().get(0);
        assertThat(domingo.dia()).isEqualTo("Dom 1");
        assertThat(domingo.domingoOFestivo()).isTrue();
        assertThat(domingo.minHDF()).isEqualTo(420);

        FilaDia martes = dia(t, 3);
        assertThat(martes.entrada()).isEqualTo("4:00 pm");
        assertThat(martes.salida()).isEqualTo("11:30 pm");
        assertThat(martes.minRN()).as("RN incluye la HEN, como la tabla").isEqualTo(270);
        assertThat(martes.minHEN()).isEqualTo(30);

        FilaDia sabadoNoche = dia(t, 14);
        assertThat(sabadoNoche.salida()).isEqualTo("12:30 am");
        assertThat(sabadoNoche.minRN()).isEqualTo(330);

        assertThat(dia(t, 8).tipo()).isEqualTo("DESCANSO");
        assertThat(dia(t, 9).tipo()).isEqualTo("SIN_TURNO");

        // Totales = RN 4,5 + 5,5 = 10 · HED 1,5 · HEN 1 · HDF 7
        assertThat(t.minRN()).isEqualTo(600);
        assertThat(t.minHED()).isEqualTo(90);
        assertThat(t.minHEN()).isEqualTo(60);
        assertThat(t.minHDF()).isEqualTo(420);
        assertThat(t.minHFN()).isZero();
    }

    @Test
    void laNovedadQueImpideTrabajarSeMuestraEnSuDia() {
        Tarjeta t = tarjeta(beto);
        assertThat(dia(t, 5).tipo()).isEqualTo("NOVEDAD");
        assertThat(dia(t, 5).turno()).isEqualTo("Incapacidad");
        assertThat(t.diasTrabajados()).isEqualTo(14);
        assertThat(dia(t, 2).minHED()).isEqualTo(30);
    }

    @Test
    void elPdfDeLaQuincenaLlevaDosPersonasPorHoja(@TempDir Path carpeta) throws Exception {
        File uno = destino(carpeta, "quincena-uno.pdf");
        File dos = destino(carpeta, "quincena-dos.pdf");
        assertThat(servicio.exportarPdf(DESDE, HASTA, List.of(ana.getId()), uno)).isTrue();
        assertThat(servicio.exportarPdf(DESDE, HASTA, List.of(ana.getId(), beto.getId()), dos)).isTrue();
        assertThat(paginas(uno)).isEqualTo(1);
        assertThat(paginas(dos)).as("dos personas lado a lado en una hoja").isEqualTo(1);
        assertThat(servicio.exportarPdf(DESDE, HASTA, List.of(99L), carpeta.resolve("nadie.pdf").toFile())).isFalse();
    }

    @Test
    void elPdfDelMesCabeConDosPersonasYSusDosQuincenasEnUnaHoja(@TempDir Path carpeta) throws Exception {
        // Ana con un turno cada día del mes: la columna más larga posible (15 + 15 filas)
        for (int d = 16; d <= 30; d++) {
            programacion.add(fila(LocalDate.of(2026, 11, d), d % 2 == 0 ? t1 : t2, ana, d % 2 == 0 ? 8 : 16,
                    d % 2 == 0 ? 30 : 0, d % 2 == 0 ? 16 : 23, d % 2 == 0 ? 0 : 30));
        }
        File mes = destino(carpeta, "mes.pdf");
        assertThat(servicio.exportarPdfMes(YearMonth.of(2026, 11), List.of(ana.getId(), beto.getId()), mes))
                .isTrue();
        assertThat(paginas(mes)).isEqualTo(1);
        assertThat(servicio.exportarPdfMes(YearMonth.of(2026, 11), List.of(99L),
                carpeta.resolve("nadie.pdf").toFile())).isFalse();
    }

    @Test
    void textosCortosDelPdf() {
        assertThat(HorasDiaService.diaCorto("Lun 2 · festivo")).isEqualTo("Lun 2 · fest.");
        assertThat(HorasDiaService.horaCorta("12:30 am")).isEqualTo("12:30a");
        FilaDia doble = new FilaDia(DESDE, "Dom 1", true, "TURNO", "Turno 1", "1", "8:30 am", "10:30 pm", 0, 0, 0, 0,
                0, 0, "Doble turno");
        assertThat(HorasDiaService.turnoCorto(doble)).isEqualTo("T1 ×2");
    }

    /** Con -Dmuestra.horasdia=true deja el PDF en target/muestra-horas-dia para mirarlo. */
    private static File destino(Path carpeta, String nombre) {
        if (Boolean.getBoolean("muestra.horasdia")) {
            File dir = new File("target/muestra-horas-dia");
            dir.mkdirs();
            return new File(dir, nombre);
        }
        return carpeta.resolve(nombre).toFile();
    }

    /** DEC-108: la tabla explica cada sigla y no fija porcentajes, que dependen de Parámetros. */
    @Test
    void laTablaEnPdfExplicaLasSiglasYConservaLosTotales(@TempDir Path carpeta) throws Exception {
        File quincena = carpeta.resolve("tabla.pdf").toFile();
        assertThat(servicio.exportarResumenPdf(YearMonth.of(2026, 11), 1, List.of(1L, 2L), quincena)).isTrue();
        String texto = texto(quincena);
        assertThat(texto).contains("Festivo de noche", "Total del equipo", "4 turnos · 1 descanso")
                .doesNotContain("175%", "210%");
        int hdf = servicio.resumen(DESDE, HASTA).stream().mapToInt(HorasDiaService.FilaResumen::minHDF).sum();
        assertThat(hdf).isEqualTo(horas.calcular(DESDE, HASTA).stream().mapToInt(FilaHoras::minHDF).sum());

        File mes = carpeta.resolve("tabla-mes.pdf").toFile();
        assertThat(servicio.exportarResumenPdf(YearMonth.of(2026, 11), 0, List.of(1L, 2L), mes)).isTrue();
        assertThat(texto(mes)).contains("Total del mes").doesNotContain("4 turnos");
    }

    private static String texto(File pdf) throws Exception {
        try (PdfDocument doc = new PdfDocument(new PdfReader(pdf))) {
            StringBuilder texto = new StringBuilder();
            for (int i = 1; i <= doc.getNumberOfPages(); i++) {
                texto.append(PdfTextExtractor.getTextFromPage(doc.getPage(i))).append('\n');
            }
            return texto.toString();
        }
    }

    @Test
    void formatos() {
        assertThat(HorasDiaService.horas(450)).isEqualTo("7,5");
        assertThat(HorasDiaService.horas(420)).isEqualTo("7");
        assertThat(HorasDiaService.horas(0)).isEqualTo("0");
        assertThat(HorasDiaService.hora(LocalTime.of(0, 30))).isEqualTo("12:30 am");
        assertThat(HorasDiaService.quincenaTexto(DESDE, HASTA))
                .isEqualTo("Primera quincena · del 01/11/2026 al 15/11/2026");
        assertThat(HorasDiaService.quincenaTexto(LocalDate.of(2026, 11, 16), LocalDate.of(2026, 11, 30)))
                .startsWith("Segunda quincena");
    }

    private Tarjeta tarjeta(Empleado e) {
        return servicio.tarjetas(DESDE, HASTA).stream().filter(t -> t.empleado().getId().equals(e.getId()))
                .findFirst().orElseThrow();
    }

    private static FilaDia dia(Tarjeta t, int diaDelMes) {
        return t.filas().stream().filter(f -> f.fecha().getDayOfMonth() == diaDelMes).findFirst().orElseThrow();
    }

    private static int suma(Detalle d, ToIntFunction<DiaHoras> campo) {
        return d.dias().stream().mapToInt(campo).sum();
    }

    private static int paginas(File pdf) throws Exception {
        try (PdfDocument doc = new PdfDocument(new PdfReader(pdf))) {
            return doc.getNumberOfPages();
        }
    }

    private static Programacion fila(LocalDate fecha, Turno t, Empleado e, int hIn, int mIn, int hOut, int mOut) {
        Programacion p = new Programacion();
        p.setFecha(fecha);
        p.setTurno(t);
        p.setEmpleado(e);
        p.setPosicion(1);
        p.setHoraEntrada(LocalTime.of(hIn, mIn));
        p.setHoraSalida(LocalTime.of(hOut, mOut));
        return p;
    }

    private static Descanso descanso(LocalDate fecha, Empleado e) {
        Descanso d = new Descanso();
        d.setFecha(fecha);
        d.setEmpleado(e);
        return d;
    }

    private static Turno turno(Long id, String etiqueta) {
        Turno t = new Turno();
        t.setId(id);
        t.setNombre("Turno " + id);
        t.setEtiqueta(etiqueta);
        t.setOrden(id.intValue());
        t.setActivo(true);
        return t;
    }

    private static Empleado empleado(Long id, String nombre) {
        Empleado e = new Empleado();
        e.setId(id);
        e.setNombre(nombre);
        e.setFechaIngreso(LocalDate.of(2020, 1, 1));
        return e;
    }
}
