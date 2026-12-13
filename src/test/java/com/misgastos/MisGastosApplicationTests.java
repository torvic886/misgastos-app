package com.misgastos;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Comparator;
import java.util.stream.Stream;

import javafx.application.Platform;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * Arranque completo del programa como en una instalación nueva, sin tocar ninguna base real:
 * enciende JavaFX (como el lanzador), copia la plantilla a una carpeta temporal, le aplica las
 * migraciones hasta la última versión y arranca Spring sobre esa copia. Nunca abre
 * MisGastos\misgastos.db ni el misgastos.db del proyecto.
 */
@SpringBootTest
class MisGastosApplicationTests {

    private static final Path CARPETA;
    private static final Path BASE;

    static {
        try {
            CARPETA = Files.createTempDirectory("misgastos-contexto-");
            BASE = CARPETA.resolve("misgastos.db");
            try (InputStream in = MisGastosApplicationTests.class.getResourceAsStream("/plantilla/misgastos.db")) {
                if (in == null) {
                    throw new IllegalStateException("No se encontró la plantilla /plantilla/misgastos.db");
                }
                Files.copy(in, BASE, StandardCopyOption.REPLACE_EXISTING);
            }
            MigracionesBase.aplicar(BASE);
            Runtime.getRuntime().addShutdownHook(new Thread(MisGastosApplicationTests::borrarCarpeta));
        } catch (Exception e) {
            throw new IllegalStateException("No se pudo preparar la base temporal de la prueba", e);
        }
        encenderJavaFx();
    }

    /** Los controladores crean controles de JavaFX al construirse; el lanzador enciende JavaFX antes de Spring. */
    private static void encenderJavaFx() {
        try {
            Platform.startup(() -> { });
        } catch (IllegalStateException yaEncendido) {
            // Otra prueba ya lo encendió en esta misma ejecución
        }
    }

    @DynamicPropertySource
    static void baseTemporal(DynamicPropertyRegistry registro) {
        // Candado: solo una base dentro de la carpeta temporal de esta prueba
        assertThat(BASE.toAbsolutePath().normalize()).startsWith(CARPETA.toAbsolutePath().normalize());
        registro.add("spring.datasource.url",
                () -> "jdbc:sqlite:" + BASE.toString().replace('\\', '/') + "?foreign_keys=on");
    }

    private static void borrarCarpeta() {
        try (Stream<Path> archivos = Files.walk(CARPETA)) {
            archivos.sorted(Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
        } catch (Exception e) {
            // Es una carpeta temporal: si Windows la tiene abierta, se limpia luego
        }
    }

    @Test
    void contextLoads() {
        assertThat(MigracionesBase.ultimaVersion()).isGreaterThanOrEqualTo(22);
    }

}
