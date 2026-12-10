package com.misgastos.diagnostico;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Ficha del equipo y paquete de diagnóstico (DEC-025). Archivos sintéticos en carpetas temporales. */
class PaqueteDiagnosticoTest {

    @Test
    void laFichaTieneLosDatosTecnicosSinRutasNiUsuarioDeWindows() {
        String ficha = FichaEquipo.texto(null, "1920 x 1080 al 150 %");

        assertThat(ficha)
            .contains("Programa:", "ExpenseFlow", "Java:", System.getProperty("java.version"),
                      "Sistema:", "Pantalla:", "1920 x 1080 al 150 %", "Esquema:", "no disponible",
                      "Memoria máxima:", "Arranque:")
            .doesNotContain(System.getProperty("user.home"))
            .doesNotContain(System.getProperty("user.name"));
        assertThat(FichaEquipo.megas(5L * 1024 * 1024)).isEqualTo("5,0 MB");
        assertThat(FichaEquipo.megas(3L * 1024 * 1024 * 1024)).isEqualTo("3,0 GB");
    }

    @Test
    void elPaqueteLlevaLaFichaYLosRegistrosRecientesNuncaLaBase(@TempDir Path dir) throws Exception {
        Path logs = Files.createDirectories(dir.resolve("logs"));
        escribir(logs.resolve("misgastos.log"), "linea actual", 0);
        escribir(logs.resolve("misgastos.2026-12-08.0.log.gz"), "comprimido", 2);
        escribir(logs.resolve("consola-2026-12-09.log"), "consola", 1);
        escribir(logs.resolve("misgastos.2026-11-01.0.log.gz"), "viejo", 30);   // fuera de los 7 días
        escribir(logs.resolve("misgastos.db"), "BASE REAL", 0);                // nunca
        escribir(logs.resolve("licencia.dat"), "LICENCIA", 0);                 // nunca

        Path destino = dir.resolve("Diagnóstico ExpenseFlow - 2026-12-10.zip");
        PaqueteDiagnostico.Resultado r = PaqueteDiagnostico.generar(destino, logs, "Programa: ExpenseFlow (prueba)\n");

        List<String> entradas = new ArrayList<>();
        String ficha = null;
        try (ZipInputStream zip = new ZipInputStream(Files.newInputStream(destino), StandardCharsets.UTF_8)) {
            for (ZipEntry e; (e = zip.getNextEntry()) != null; ) {
                entradas.add(e.getName());
                if (e.getName().equals("ficha-equipo.txt")) {
                    ficha = new String(zip.readAllBytes(), StandardCharsets.UTF_8);
                }
            }
        }
        assertThat(entradas).containsExactlyInAnyOrder("LEEME.txt", "ficha-equipo.txt",
            "logs/misgastos.log", "logs/misgastos.2026-12-08.0.log.gz", "logs/consola-2026-12-09.log");
        assertThat(ficha).contains("ExpenseFlow (prueba)");
        assertThat(r.archivos()).isEqualTo(3);
        assertThat(Files.exists(dir.resolve(destino.getFileName() + ".tmp"))).isFalse();
    }

    @Test
    void sinCarpetaDeLogsGeneraSoloLaFicha(@TempDir Path dir) throws Exception {
        Path destino = dir.resolve("paquete.zip");
        PaqueteDiagnostico.Resultado r = PaqueteDiagnostico.generar(destino, dir.resolve("no-existe"), "ficha");
        assertThat(r.archivos()).isZero();
        assertThat(Files.size(destino)).isPositive();
    }

    private static void escribir(Path p, String texto, int diasAtras) throws Exception {
        Files.writeString(p, texto, StandardCharsets.UTF_8);
        Files.setLastModifiedTime(p, FileTime.from(Instant.now().minus(diasAtras, ChronoUnit.DAYS)));
    }
}
