package com.misgastos;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

/** DT-001 / TASK-005: una sola instancia del programa. Usa una carpeta temporal. */
class MisGastosLauncherBloqueoTest {

    @TempDir
    Path carpeta;

    @AfterEach
    void soltar() {
        MisGastosLauncher.soltarBloqueo();
    }

    @Test
    void laPrimeraInstanciaTomaElBloqueo() {
        assertThat(MisGastosLauncher.tomarBloqueo(carpeta)).isEqualTo(MisGastosLauncher.Bloqueo.TOMADO);
        assertThat(Files.exists(carpeta.resolve(MisGastosLauncher.ARCHIVO_BLOQUEO))).isTrue();
    }

    @Test
    void unaSegundaInstanciaVeQueYaEstaAbierto() {
        assertThat(MisGastosLauncher.tomarBloqueo(carpeta)).isEqualTo(MisGastosLauncher.Bloqueo.TOMADO);
        assertThat(MisGastosLauncher.tomarBloqueo(carpeta)).isEqualTo(MisGastosLauncher.Bloqueo.YA_ABIERTO);
    }

    @Test
    void alCerrarseSePuedeVolverAAbrir() {
        assertThat(MisGastosLauncher.tomarBloqueo(carpeta)).isEqualTo(MisGastosLauncher.Bloqueo.TOMADO);
        MisGastosLauncher.soltarBloqueo();
        assertThat(MisGastosLauncher.tomarBloqueo(carpeta)).isEqualTo(MisGastosLauncher.Bloqueo.TOMADO);
    }

    @Test
    void siElBloqueoNoSePuedeUsarNoImpideAbrir() throws Exception {
        // La "carpeta" es en realidad un archivo: no se puede crear el bloqueo dentro
        Path noEsCarpeta = Files.writeString(carpeta.resolve("archivo"), "x");
        assertThat(MisGastosLauncher.tomarBloqueo(noEsCarpeta)).isEqualTo(MisGastosLauncher.Bloqueo.SIN_COMPROBAR);
    }
}
