package com.misgastos.diagnostico;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDate;
import java.util.UUID;
import java.util.prefs.Preferences;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Contador de errores de hoy para el botón de Diagnóstico, sobre un registro sintético en una
 * carpeta temporal y un nodo de preferencias de prueba que se borra al terminar.
 */
class ErroresHoyTest {

    private static final LocalDate HOY = LocalDate.of(2026, 12, 10);

    @TempDir
    Path carpeta;

    private Path registro;
    private Preferences preferencias;
    private ErroresHoy errores;

    @BeforeEach
    void preparar() {
        registro = carpeta.resolve("misgastos.log");
        preferencias = Preferences.userRoot().node("misgastos-prueba-" + UUID.randomUUID());
        errores = new ErroresHoy(registro, preferencias);
    }

    @AfterEach
    void limpiar() throws Exception {
        preferencias.removeNode();
    }

    @Test
    void cuentaSoloLosErroresDeHoyYNoLasLineasDeLaTraza() throws Exception {
        escribir("2026-12-09 23:59:58.100 ERROR [main] {owner · Informes} c.m.X - [E-11111] Error de ayer\n"
                + "2026-12-10 08:00:00.000 INFO  [main] c.m.X - Arranque\n"
                + "2026-12-10 09:15:00.000 ERROR [main] {owner · Informes} c.m.X - [E-22222] No se pudo exportar\n"
                + "java.io.IOException: El proceso no tiene acceso al archivo\n"
                + "\tat com.misgastos.X.exportar(X.java:10)\n"
                + "2026-12-10 09:16:00.000 WARN  [main] c.m.X - Aviso con la palabra ERROR en el texto\n"
                + "2026-12-10 10:00:00.000 ERROR [main] c.m.X - Error sin excepción\n");
        assertThat(errores.sinVer(HOY)).isEqualTo(2);
    }

    @Test
    void leeSoloLoNuevoYEsperaLaLineaCompleta() throws Exception {
        escribir("2026-12-10 09:00:00.000 ERROR [main] c.m.X - Uno\n");
        assertThat(errores.sinVer(HOY)).isEqualTo(1);

        escribir("2026-12-10 09:05:00.000 ERROR [main] c.m.X - Dos a medio escri");
        assertThat(errores.sinVer(HOY)).isEqualTo(1);   // línea incompleta: todavía no

        escribir("bir\n2026-12-10 09:06:00.000 ERROR [main] c.m.X - Tres\n");
        assertThat(errores.sinVer(HOY)).isEqualTo(3);
    }

    @Test
    void alAbrirDiagnosticoQuedanVistosYSoloCuentanLosNuevos() throws Exception {
        escribir("2026-12-10 09:00:00.000 ERROR [main] c.m.X - Uno\n"
                + "2026-12-10 09:01:00.000 ERROR [main] c.m.X - Dos\n");
        assertThat(errores.sinVer(HOY)).isEqualTo(2);

        errores.marcarVistos(HOY);
        assertThat(errores.sinVer(HOY)).isZero();

        escribir("2026-12-10 11:00:00.000 ERROR [main] c.m.X - Tres\n");
        assertThat(errores.sinVer(HOY)).isEqualTo(1);

        // Un programa abierto de nuevo el mismo día recuerda lo visto
        assertThat(new ErroresHoy(registro, preferencias).sinVer(HOY)).isEqualTo(1);
        // Al día siguiente empieza de cero
        assertThat(errores.sinVer(HOY.plusDays(1))).isZero();
    }

    @Test
    void siElRegistroSeArchivaConservaLoContado() throws Exception {
        escribir("2026-12-10 09:00:00.000 ERROR [main] c.m.X - Uno\n"
                + "2026-12-10 09:00:01.000 INFO  [main] c.m.X - relleno relleno relleno\n");
        assertThat(errores.sinVer(HOY)).isEqualTo(1);

        Files.writeString(registro, "2026-12-10 12:00:00.000 ERROR [main] c.m.X - Dos\n", StandardCharsets.UTF_8);
        assertThat(errores.sinVer(HOY)).isEqualTo(2);
    }

    @Test
    void sinRegistroNoHayErrores() {
        assertThat(errores.sinVer(HOY)).isZero();
    }

    private void escribir(String texto) throws Exception {
        Files.writeString(registro, texto, StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
    }
}
