package com.misgastos.util;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Nombres de archivo de las exportaciones (DEC-023). */
class NombreArchivoTest {

    @Test
    void quitaEmojisYCaracteresQueWindowsNoAcepta() {
        assertThat(NombreArchivo.limpiar("👥 Consolidado por cliente")).isEqualTo("Consolidado por cliente");
        assertThat(NombreArchivo.limpiar("⚖️ Informe Comparativo")).isEqualTo("Informe Comparativo");
        assertThat(NombreArchivo.limpiar("Café/Té: \"especial\"?*")).isEqualTo("Café-Té- especial");
        assertThat(NombreArchivo.limpiar("Arreglos...")).isEqualTo("Arreglos");
        assertThat(NombreArchivo.limpiar(null)).isEmpty();
    }

    @Test
    void uneLasPartesSinLasVacias() {
        assertThat(NombreArchivo.armar("📂 Informe por Categoría", "Cafetería", "noviembre 2026"))
            .isEqualTo("Informe por Categoría - Cafetería - noviembre 2026");
        assertThat(NombreArchivo.armar("Gastos", "", "  ", "2026")).isEqualTo("Gastos - 2026");
        assertThat(NombreArchivo.armar("🎯")).isEqualTo("Exportación");
        assertThat(NombreArchivo.armar("x".repeat(200))).hasSize(120);
    }

    @Test
    void periodoLegible() {
        assertThat(NombreArchivo.periodo(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30)))
            .isEqualTo("noviembre 2026");
        assertThat(NombreArchivo.periodo(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31)))
            .isEqualTo("2026");
        assertThat(NombreArchivo.periodo(LocalDate.of(2026, 10, 1), LocalDate.of(2026, 12, 31)))
            .isEqualTo("octubre a diciembre 2026");
        assertThat(NombreArchivo.periodo(LocalDate.of(2025, 11, 1), LocalDate.of(2026, 1, 31)))
            .isEqualTo("noviembre 2025 a enero 2026");
        assertThat(NombreArchivo.periodo(LocalDate.of(2026, 2, 1), LocalDate.of(2026, 2, 28)))
            .isEqualTo("febrero 2026");
        assertThat(NombreArchivo.periodo(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 15)))
            .isEqualTo("2026-11-01 a 2026-11-15");
        assertThat(NombreArchivo.periodo(LocalDate.of(2026, 11, 7), LocalDate.of(2026, 11, 7)))
            .isEqualTo("2026-11-07");
        assertThat(NombreArchivo.periodo(null, null)).isEmpty();
    }

    @Test
    void noProponeUnNombreQueYaExiste(@TempDir Path carpeta) throws Exception {
        File dir = carpeta.toFile();
        assertThat(NombreArchivo.nombreLibre(dir, "Gastos - noviembre 2026", "xlsx"))
            .isEqualTo("Gastos - noviembre 2026.xlsx");

        Files.createFile(carpeta.resolve("Gastos - noviembre 2026.xlsx"));
        assertThat(NombreArchivo.nombreLibre(dir, "Gastos - noviembre 2026", "xlsx"))
            .isEqualTo("Gastos - noviembre 2026 (2).xlsx");

        Files.createFile(carpeta.resolve("Gastos - noviembre 2026 (2).xlsx"));
        assertThat(NombreArchivo.nombreLibre(dir, "Gastos - noviembre 2026", "xlsx"))
            .isEqualTo("Gastos - noviembre 2026 (3).xlsx");
    }
}
