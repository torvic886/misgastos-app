package com.misgastos.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.misgastos.model.Maquina;
import com.misgastos.repository.MaquinaRepository;
import com.misgastos.service.MaquinaImportService.FichaExistente;
import com.misgastos.service.MaquinaImportService.VistaPrevia;
import java.io.File;
import java.io.FileOutputStream;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.test.util.ReflectionTestUtils;

/** Ficha de BI (DEC-058) en el Excel de máquinas: se exporta y se vuelve a importar. Datos inventados. */
class MaquinaFichaExcelTest {

    @TempDir
    Path carpeta;

    private static Maquina existente() {
        Maquina m = new Maquina();
        m.setId(7L);
        m.setCodigo(9001L);
        m.setDenominacion(BigDecimal.ONE);
        m.setNombre("Sintética");
        m.setSerial("1");
        m.setJuego("Juego");
        m.setFechaAlta(LocalDate.of(2025, 1, 1));
        m.setModelo("Modelo viejo");
        m.setValorCompra(BigDecimal.valueOf(10_000_000));
        return m;
    }

    @Test
    void laFichaSeExportaYSeVuelveAImportarSinBorrarLoQueYaTiene() throws Exception {
        Maquina m = existente();
        m.setMarca("Aristocrat");
        m.setFechaCompra(LocalDate.of(2024, 12, 20));
        MaquinaExportService export = new MaquinaExportService();
        ReflectionTestUtils.setField(export, "lecturaService", mock(LecturaService.class));
        File archivo = carpeta.resolve("maquinas.xlsx").toFile();
        export.exportar(List.of(m), List.of(), archivo);

        MaquinaRepository repo = mock(MaquinaRepository.class);
        MaquinaService maquinas = mock(MaquinaService.class);
        when(repo.existsByCodigo(9001L)).thenReturn(true);
        when(repo.findByCodigo(9001L)).thenReturn(Optional.of(existente()));
        MaquinaImportService importar = new MaquinaImportService();
        ReflectionTestUtils.setField(importar, "maquinaRepository", repo);
        ReflectionTestUtils.setField(importar, "maquinaService", maquinas);

        VistaPrevia v = importar.analizar(archivo);
        assertTrue(v.nuevas().isEmpty());
        assertEquals(List.of(9001L), v.yaExisten());
        assertEquals(1, v.fichas().size());
        FichaExistente f = v.fichas().get(0);
        assertEquals("Aristocrat", f.ficha().marca());
        assertEquals(LocalDate.of(2024, 12, 20), f.ficha().fechaCompra());
        assertNull(f.ficha().fabricante());

        MaquinaImportService.Resultado r = importar.aplicar(v, LocalDate.now());
        assertEquals(1, r.fichas());
        // Fabricante vacío en el Excel: se conserva el que tenía (ninguno); el modelo y el valor salen del archivo
        verify(maquinas).guardarFicha(eq(7L), eq("Aristocrat"), eq("Modelo viejo"), eq(null),
                eq(LocalDate.of(2024, 12, 20)), eq(BigDecimal.valueOf(10_000_000)));
    }

    @Test
    void unaMaquinaNuevaGuardaSuFichaYUnaFechaMalEscritaEsUnProblema() throws Exception {
        File archivo = carpeta.resolve("nuevas.xlsx").toFile();
        try (XSSFWorkbook libro = new XSSFWorkbook()) {
            Sheet h = libro.createSheet("Activas");
            String[] titulos = { "COD", "DEN", "NOMBRE", "SERIAL", "JUEGO", "Marca", "Fecha de compra", "Valor de compra" };
            Row t = h.createRow(0);
            for (int i = 0; i < titulos.length; i++) {
                t.createCell(i).setCellValue(titulos[i]);
            }
            Object[][] filas = { { "9100", "1", "Nueva", "S1", "J", "IGT", "15/03/2026", "$ 25.000.000" },
                    { "9101", "1", "Otra", "S2", "J", "IGT", "31/02/2026", "" },
                    { "9102", "1", "Tercera", "S3", "J", "", "", "" } };
            for (int r = 0; r < filas.length; r++) {
                Row row = h.createRow(r + 1);
                for (int c = 0; c < filas[r].length; c++) {
                    row.createCell(c).setCellValue((String) filas[r][c]);
                }
            }
            try (FileOutputStream out = new FileOutputStream(archivo)) {
                libro.write(out);
            }
        }
        MaquinaRepository repo = mock(MaquinaRepository.class);
        MaquinaService maquinas = mock(MaquinaService.class);
        Maquina creada = existente();
        creada.setModelo(null);
        creada.setValorCompra(null);
        when(maquinas.crear(anyLong(), any(), any(), any(), any(), any(), any(), any(), any())).thenReturn(creada);
        MaquinaImportService importar = new MaquinaImportService();
        ReflectionTestUtils.setField(importar, "maquinaRepository", repo);
        ReflectionTestUtils.setField(importar, "maquinaService", maquinas);

        VistaPrevia v = importar.analizar(archivo);
        assertEquals(2, v.nuevas().size(), "9100 y 9102");
        assertEquals(1, v.problemas().size());
        assertTrue(v.problemas().get(0).contains("fecha de compra inválida"), v.problemas().get(0));
        MaquinaImportService.Resultado r = importar.aplicar(v, LocalDate.of(2026, 12, 1));
        assertEquals(2, r.creadas());
        assertEquals(1, r.fichas(), "9102 no trae ficha");
        verify(maquinas).guardarFicha(eq(7L), eq("IGT"), eq(null), eq(null), eq(LocalDate.of(2026, 3, 15)),
                eq(BigDecimal.valueOf(25_000_000)));
    }
}
