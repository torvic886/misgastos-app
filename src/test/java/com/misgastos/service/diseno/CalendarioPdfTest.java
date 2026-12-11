package com.misgastos.service.diseno;

import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.kernel.pdf.PdfReader;
import com.itextpdf.kernel.pdf.canvas.parser.PdfTextExtractor;
import com.misgastos.service.diseno.CalendarioPdf.Calendario;
import com.misgastos.service.diseno.CalendarioPdf.Dato;
import com.misgastos.service.diseno.CalendarioPdf.Dia;
import com.misgastos.service.diseno.CalendarioPdf.Franja;
import com.misgastos.service.diseno.CalendarioPdf.Persona;
import com.misgastos.service.diseno.CalendarioPdf.TurnoLeyenda;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import org.junit.jupiter.api.io.TempDir;

/**
 * PDF del calendario con un mes sintético completo (todos los días con dos turnos,
 * medio turno viernes y sábado y descansos). Deja una muestra en target/ para revisarla.
 */
class CalendarioPdfTest {

    private static final YearMonth MES = YearMonth.of(2026, 12);

    @Test
    void unMesCompletoCabeEnUnaHojaHorizontalConLosTextosCompletos() throws Exception {
        Path destino = Path.of("target", "calendario-muestra.pdf");
        Files.createDirectories(destino.getParent());
        File archivo = destino.toFile();

        CalendarioPdf.generar(mesSintetico(), archivo);

        try (PdfDocument pdf = new PdfDocument(new PdfReader(archivo))) {
            assertThat(pdf.getNumberOfPages()).isEqualTo(1);
            var tamano = pdf.getPage(1).getPageSize();
            assertThat(tamano.getWidth()).isGreaterThan(tamano.getHeight());
            String texto = PdfTextExtractor.getTextFromPage(pdf.getPage(1));
            assertThat(texto).contains("Calendario de Turnos", "Diciembre 2026", "01/12/2026 al 31/12/2026",
                    "MEDIOS TURNOS AL MES", "MIÉRCOLES", "Turno Mañana Sintético", "Medio turno",
                    "Alejandra", "Bernardita", "RECAUDO", "Navidad", "= encargada");
        }
    }

    @Test
    void unMesDeSeisSemanasTambienCabeEnUnaHoja() throws Exception {
        // Agosto de 2026 empieza en sábado y ocupa 6 semanas
        Path destino = Path.of("target", "calendario-muestra-6-semanas.pdf");
        Files.createDirectories(destino.getParent());

        CalendarioPdf.generar(mesSintetico(YearMonth.of(2026, 8)), destino.toFile());

        try (PdfDocument pdf = new PdfDocument(new PdfReader(destino.toFile()))) {
            assertThat(pdf.getNumberOfPages()).isEqualTo(1);
        }
    }

    @Test
    void sinCalendarioNoSeCreaElArchivo(@TempDir Path carpeta) {
        File archivo = carpeta.resolve("vacio.pdf").toFile();
        assertThatThrownBy(() -> CalendarioPdf.generar(null, archivo))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(archivo).doesNotExist();
    }

    @Test
    void unMesSinTurnosNiDescansosEstaVacio() {
        List<Dia> dias = new ArrayList<>();
        for (int d = 1; d <= MES.lengthOfMonth(); d++) {
            dias.add(new Dia(MES.atDay(d), false, null, false, List.of(), List.of()));
        }
        assertThat(new Calendario(MES, dias, List.of(), List.of(), false).vacio()).isTrue();
        assertThat(mesSintetico().vacio()).isFalse();
    }

    /** Diciembre 2026 con nombres largos a propósito, para comprobar que no se recortan. */
    static Calendario mesSintetico() {
        return mesSintetico(MES);
    }

    static Calendario mesSintetico(YearMonth mes) {
        List<Dia> dias = new ArrayList<>();
        for (int d = 1; d <= mes.lengthOfMonth(); d++) {
            LocalDate f = mes.atDay(d);
            boolean par = d % 2 == 0;
            List<Franja> franjas = new ArrayList<>();
            franjas.add(new Franja("T1", List.of(new Persona(par ? "Alejandra" : "Bernardita", true),
                    new Persona("Maximiliano", false))));
            franjas.add(new Franja("T2", List.of(new Persona(par ? "Bernardita" : "Alejandra", true),
                    new Persona("Esperanza", false))));
            DayOfWeek dia = f.getDayOfWeek();
            if (dia == DayOfWeek.FRIDAY || dia == DayOfWeek.SATURDAY) {
                franjas.add(new Franja("½", List.of(new Persona("Guillermina", false))));
            }
            boolean festivo = d == 8 || d == 25;
            dias.add(new Dia(f, dia == DayOfWeek.SUNDAY || festivo,
                    d == 25 ? "Navidad" : d == 8 ? "Inmaculada Concepción" : null,
                    d == 1 || d == 16, franjas, List.of("Guillermina")));
        }
        return new Calendario(mes, dias,
                List.of(new Dato("Empleados", "5"), new Dato("Turnos por día", "2"),
                        new Dato("Medios turnos al mes", "8")),
                List.of(new TurnoLeyenda("T1", "Turno Mañana Sintético", "08:30 – 16:00"),
                        new TurnoLeyenda("T2", "Turno Tarde Sintético", "16:00 – 23:30"),
                        new TurnoLeyenda("½", "Medio turno", "15:00 – 22:00")),
                true);
    }
}
