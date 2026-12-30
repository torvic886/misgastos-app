package com.misgastos.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.misgastos.model.Empleado;
import com.misgastos.service.TurnosImportService.Analisis;
import com.misgastos.service.TurnosImportService.CeldaImport;
import com.misgastos.service.TurnosImportService.Estado;
import com.misgastos.service.TurnosImportService.FilaLectura;
import com.misgastos.service.TurnosImportService.Lectura;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.sql.Date;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import java.time.YearMonth;

class TurnosImportServiceTest {

    private static final LocalDate LUN = LocalDate.of(2026, 11, 2);
    private static final LocalDate MAR = LocalDate.of(2026, 11, 3);

    private static final Map<String, Long> TURNOS = Map.of("T1", 1L, "T2", 2L, "MT", 3L);

    private static Empleado emp(long id, String nombre) {
        Empleado e = new Empleado();
        e.setId(id);
        e.setNombre(nombre);
        return e;
    }

    private final List<Empleado> empleados = List.of(emp(1, "Katherine López"), emp(5, "Cristina Arévalo"),
            emp(8, "Marisella Grajales"));

    private static Lectura lectura(List<String> encabezados, FilaLectura... filas) {
        return new Lectura(encabezados, List.of(filas), List.of());
    }

    private static FilaLectura fila(LocalDate f, String... codigos) {
        return new FilaLectura(2, f, Arrays.asList(codigos));
    }

    private Analisis analizar(Lectura l, Map<String, Long> manual, Map<String, String> antes, Set<LocalDate> guardadas,
            Set<Long> inactivos) {
        return TurnosImportService.analizarPuro(l, empleados, manual, antes, guardadas, TURNOS, inactivos);
    }

    @Test
    void dobleTurnoDtSoloEl24YEl31DeDiciembre() {
        LocalDate dia24 = LocalDate.of(2026, 12, 24);
        LocalDate dia23 = LocalDate.of(2026, 12, 23);
        Lectura l = lectura(List.of("Katherine López"), fila(dia23, "DT"), fila(dia24, "dt"));

        Analisis a = analizar(l, Map.of(), Map.of(), Set.of(), Set.of());

        assertThat(a.celdas()).extracting(CeldaImport::estado).containsExactly(Estado.RECHAZADA, Estado.NUEVA);
        assertThat(a.celdas().get(0).motivo()).contains("24 y el 31");
    }

    @Test
    void dobleTurnoDtEnDiciembreSeAceptaYCambiaContraT1() {
        LocalDate dia24 = LocalDate.of(2026, 12, 24);
        LocalDate dia31 = LocalDate.of(2026, 12, 31);
        Lectura l = lectura(List.of("Katherine López", "Cristina Arévalo"), fila(dia24, "DT", "T1"),
                fila(dia31, "DT", "T2"));
        Map<String, String> antes = Map.of("2026-12-24|1", "DT", "2026-12-24|5", "DT", "2026-12-31|1", "T1");

        Analisis a = analizar(l, Map.of(), antes, Set.of(), Set.of());

        assertThat(a.celdas()).extracting(CeldaImport::estado).containsExactly(Estado.IGUAL, Estado.CAMBIA,
                Estado.CAMBIA, Estado.NUEVA);
        assertThat(a.celdas().get(2).despues()).isEqualTo("DT");
    }

    @Test
    void resuelveEncabezadosSinTildesNiMayusculasYPorPrefijo() {
        Lectura l = lectura(List.of("katherine lopez", "CRISTINA", "Mary"), fila(LUN, "T1", "T2", "D"));

        Analisis a = analizar(l, Map.of(), Map.of(), Set.of(), Set.of());

        assertThat(a.sinResolver()).containsExactly("Mary");
        assertThat(a.celdas()).extracting(CeldaImport::empleadoId).containsExactly(1L, 5L);
    }

    @Test
    void columnaResueltaAManoSeAnaliza() {
        Lectura l = lectura(List.of("Mary"), fila(LUN, "MT"));

        Analisis a = analizar(l, Map.of("Mary", 8L), Map.of(), Set.of(), Set.of());

        assertThat(a.sinResolver()).isEmpty();
        assertThat(a.celdas()).hasSize(1);
        assertThat(a.celdas().get(0).empleado()).isEqualTo("Marisella Grajales");
    }

    @Test
    void clasificaNuevaCambiaEIgual() {
        Lectura l = lectura(List.of("Katherine López", "Cristina Arévalo", "Marisella Grajales"),
                fila(LUN, "T1", "T2", "D"));
        Map<String, String> antes = new HashMap<>();
        antes.put(TurnosExportService.clave(LUN, 1L), "T1"); // igual
        antes.put(TurnosExportService.clave(LUN, 5L), "T1"); // cambia
        // Marisella no tenía nada -> nueva

        Analisis a = analizar(l, Map.of(), antes, Set.of(), Set.of());

        assertThat(a.celdas()).extracting(CeldaImport::estado).containsExactly(Estado.IGUAL, Estado.CAMBIA,
                Estado.NUEVA);
    }

    @Test
    void rechazaInterrogacionCodigoRaroYFueraDelMes_ignoraVacias() {
        Lectura l = lectura(List.of("Katherine López", "Cristina Arévalo"), fila(LUN, "?", null),
                fila(MAR, "X9", "T1"), fila(LocalDate.of(2026, 12, 1), "T1", "T2"));

        Analisis a = analizar(l, Map.of(), Map.of(), Set.of(), Set.of());

        assertThat(a.celdas()).hasSize(5); // la celda vacía no cuenta
        assertThat(a.contar(Estado.RECHAZADA)).isEqualTo(4);
        assertThat(a.contar(Estado.NUEVA)).isEqualTo(1);
        assertThat(a.celdas().get(0).motivo()).contains("?");
    }

    @Test
    void turnoInactivoSeRechazaSalvoQueYaLoTuviera() {
        Lectura l = lectura(List.of("Katherine López", "Cristina Arévalo"), fila(LUN, "T2", "T2"));
        Map<String, String> antes = Map.of(TurnosExportService.clave(LUN, 5L), "T2");

        Analisis a = analizar(l, Map.of(), antes, Set.of(), new HashSet<>(Set.of(2L)));

        assertThat(a.celdas().get(0).estado()).isEqualTo(Estado.RECHAZADA);
        assertThat(a.celdas().get(1).estado()).isEqualTo(Estado.IGUAL);
    }

    @Test
    void marcaLasCeldasDeSemanasYaGuardadas() {
        Lectura l = lectura(List.of("Katherine López"), fila(LUN, "T1"), fila(LocalDate.of(2026, 11, 10), "T1"));

        Analisis a = analizar(l, Map.of(), Map.of(), Set.of(LUN), Set.of());

        assertThat(a.celdas().get(0).semanaGuardada()).isTrue();
        assertThat(a.celdas().get(1).semanaGuardada()).isFalse();
    }

    @Test
    void leeUnExcelRealEnMemoria() throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (XSSFWorkbook libro = new XSSFWorkbook()) {
            Sheet hoja = libro.createSheet("Turnos");
            Row enc = hoja.createRow(0);
            enc.createCell(0).setCellValue("Fecha");
            enc.createCell(1).setCellValue("Kathe");
            var estiloFecha = libro.createCellStyle();
            estiloFecha.setDataFormat(libro.getCreationHelper().createDataFormat().getFormat("dd/mm/yyyy"));
            Row r = hoja.createRow(1);
            var cf = r.createCell(0);
            cf.setCellValue(Date.valueOf(LUN));
            cf.setCellStyle(estiloFecha);
            r.createCell(1).setCellValue("t1");
            Row r2 = hoja.createRow(2);
            r2.createCell(0).setCellValue("no es fecha");
            libro.write(out);
        }

        Lectura l = new TurnosImportService().leer(new ByteArrayInputStream(out.toByteArray()));

        assertThat(l.encabezados()).containsExactly("Kathe");
        assertThat(l.filas()).hasSize(1);
        assertThat(l.filas().get(0).fecha()).isEqualTo(LUN);
        assertThat(l.filas().get(0).codigos()).containsExactly("t1");
        assertThat(l.notas()).hasSize(1);
    }
    @Test
    void mezclarConservaALosQueNoVienenEnElArchivo() {
        var actuales = List.of(new ProgramacionService.Asignacion(LUN, 1L, 1L),
                new ProgramacionService.Asignacion(LUN, 5L, 2L));
        var nuevas = List.of(new CeldaImport(LUN, 5L, "Cristina Arévalo", "T2", "D", Estado.CAMBIA, null, true),
                new CeldaImport(MAR, 8L, "Marisella Grajales", null, "MT", Estado.NUEVA, null, false));

        var r = TurnosImportService.mezclar(actuales, nuevas, TURNOS);

        assertThat(r).hasSize(3);
        assertThat(r).contains(new ProgramacionService.Asignacion(LUN, 1L, 1L),
                new ProgramacionService.Asignacion(LUN, 5L, null),
                new ProgramacionService.Asignacion(MAR, 8L, 3L));
    }

    @Test
    void aplicablesRespetaMarcasYProteccion() {
        var guardada = new CeldaImport(LUN, 1L, "K", "T1", "T2", Estado.CAMBIA, null, true);
        var libre = new CeldaImport(MAR, 1L, "K", null, "T1", Estado.NUEVA, null, false);
        var igual = new CeldaImport(MAR, 5L, "C", "T1", "T1", Estado.IGUAL, null, false);
        var rechazada = new CeldaImport(MAR, 8L, "M", null, "?", Estado.RECHAZADA, "?", false);
        var analisis = new Analisis(YearMonth.of(2026, 11), List.of(guardada, libre, igual, rechazada),
                List.of(), List.of());

        assertThat(TurnosImportService.aplicables(analisis, null, true)).containsExactly(libre);
        assertThat(TurnosImportService.aplicables(analisis, null, false)).containsExactly(guardada, libre);
        assertThat(TurnosImportService.aplicables(analisis, Set.of(guardada.clave()), false))
                .containsExactly(guardada);
    }
    
    
}