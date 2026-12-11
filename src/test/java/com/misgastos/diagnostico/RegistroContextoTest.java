package com.misgastos.diagnostico;

import static org.assertj.core.api.Assertions.assertThat;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.LoggerContext;
import ch.qos.logback.classic.spi.LoggingEvent;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.sql.SQLException;
import java.time.DateTimeException;
import java.time.LocalDate;

/** Contexto (usuario · pantalla), códigos de error y datos enmascarados del registro. Datos sintéticos. */
class RegistroContextoTest {

    @AfterEach
    void limpiar() {
        ContextoLog.cerrarSesion();
    }

    // ==================== CONTEXTO ====================

    @Test
    void contextoConUsuarioYPantalla() {
        assertThat(ContextoLog.texto()).isEmpty();
        assertThat(new ConvertidorContexto().convert(evento(Level.INFO, null))).isEmpty();

        ContextoLog.iniciarSesion("usuario.prueba");
        assertThat(ContextoLog.texto()).isEqualTo("usuario.prueba");

        ContextoLog.pantalla("Informes");
        assertThat(ContextoLog.texto()).isEqualTo("usuario.prueba · Informes");
        assertThat(new ConvertidorContexto().convert(evento(Level.INFO, null)))
            .isEqualTo("{usuario.prueba · Informes} ");

        // Las llaves romperían la lectura en Diagnóstico
        ContextoLog.pantalla("Pantalla {rara}\n");
        assertThat(ContextoLog.texto()).isEqualTo("usuario.prueba · Pantalla (rara)");

        ContextoLog.cerrarSesion();
        assertThat(ContextoLog.texto()).isEmpty();
    }

    // ==================== CÓDIGO DE ERROR ====================

    @Test
    void elCodigoDelRegistroEsElMismoQueVeElUsuario() {
        // Un error técnico envuelto lleva su causa: sale con código, no con su texto
        RuntimeException error = new RuntimeException("SQLITE_BUSY: database is locked",
            new SQLException("database is locked"));
        String enRegistro = new ConvertidorCodigo().convert(evento(Level.ERROR, error));
        String codigo = CodigoError.codigo(error);

        assertThat(codigo).matches("E-[0-9A-F]{5}");
        assertThat(enRegistro).isEqualTo("[" + codigo + "] ");
        assertThat(CodigoError.texto(error))
            .startsWith("Ocurrió un error inesperado.")
            .contains("Código: " + codigo)
            .doesNotContain("SQLITE_BUSY");
    }

    @Test
    void sinCodigoSiNoEsErrorConExcepcion() {
        assertThat(new ConvertidorCodigo().convert(evento(Level.ERROR, null))).isEmpty();
        assertThat(new ConvertidorCodigo().convert(evento(Level.WARN, new RuntimeException("x")))).isEmpty();
    }

    @Test
    void losMensajesDeValidacionDeLaAppSeMuestranTalCual() {
        IllegalArgumentException validacion = lanzarValidacion();
        assertThat(CodigoError.texto(validacion)).isEqualTo("La fecha de inicio debe ser anterior a la fecha fin");

        // La misma clase lanzada por Java (no por la app) es un error inesperado
        IllegalArgumentException deJava;
        try {
            LocalDate.of(2026, 13, 1);
            throw new AssertionError("no lanzó");
        } catch (DateTimeException e) {
            deJava = new IllegalArgumentException(e.getMessage());
            deJava.setStackTrace(e.getStackTrace());
        }
        assertThat(CodigoError.texto(deJava)).contains("Código: E-");
    }

    @Test
    void lasReglasDeNegocioEscritasComoRuntimeExceptionSeMuestranTalCual() {
        RuntimeException regla = new RuntimeException(
            "El usuario tiene gastos o movimientos registrados. Desactívalo en lugar de eliminarlo.");
        assertThat(CodigoError.texto(regla)).isEqualTo(regla.getMessage());

        // La misma clase lanzada por Java (no por la app) sigue siendo un error inesperado
        RuntimeException deJava = new RuntimeException("Fallo interno");
        deJava.setStackTrace(new StackTraceElement[] {
            new StackTraceElement("java.util.concurrent.FutureTask", "run", "FutureTask.java", 1)});
        assertThat(CodigoError.texto(deJava)).contains("Código: E-");
    }

    @Test
    void losErroresDeArchivoDicenQueRevisesSiEstaAbierto() {
        UncheckedIOException error = new UncheckedIOException(new IOException("El proceso no tiene acceso al archivo"));
        assertThat(CodigoError.texto(error))
            .startsWith("No se pudo leer o escribir el archivo.")
            .contains("Código: " + CodigoError.codigo(error));
    }

    // ==================== DATOS SENSIBLES ====================

    @Test
    void enmascaraCedulasYTextosQuePuedenSerClaves() {
        assertThat(DatoSensible.cedula("10000884")).isEqualTo("*****884");
        assertThat(DatoSensible.cedula(" 12 ")).isEqualTo("**");
        assertThat(DatoSensible.cedula(null)).isEqualTo("(sin dato)");
        assertThat(DatoSensible.texto("clave123")).isEqualTo("c*** (8)").doesNotContain("clave123");
        assertThat(DatoSensible.texto("")).isEqualTo("(vacío)");
    }

    // ==================== LECTURA EN DIAGNÓSTICO ====================

    @Test
    void diagnosticoLeeLineasNuevasYViejas(@TempDir Path carpeta) throws Exception {
        Path archivo = carpeta.resolve("misgastos.log");
        Files.write(archivo, List.of(
            "2026-12-09 10:00:00.000 INFO  [main] c.m.service.GastoService - Línea vieja sin contexto",
            "2026-12-10 11:14:29.512 INFO  [JavaFX Application Thread] {usuario.prueba · Informes} c.m.c.InformesController - Informe generado",
            "2026-12-10 11:14:30.001 ERROR [JavaFX Application Thread] {usuario.prueba · Informes} c.m.c.InformesController - [E-7F3A2] No se pudo exportar el informe a PDF",
            "java.io.IOException: El proceso no tiene acceso al archivo",
            "\tat com.misgastos.service.InformeService.exportar(InformeService.java:10)"),
            StandardCharsets.UTF_8);

        ArchivoLog unico = new ArchivoLog(archivo, null, 0, false, Files.size(archivo));
        PaginaLogs pagina = new LectorLogs().leer(new FiltroLogs(null, null, null, null), unico, 0, -1, () -> false);

        assertThat(pagina.entradas()).hasSize(3);
        EntradaLog vieja = pagina.entradas().stream().filter(e -> e.mensaje().startsWith("Línea vieja")).findFirst().orElseThrow();
        assertThat(vieja.contexto()).isEmpty();
        assertThat(vieja.clase()).isEqualTo("c.m.service.GastoService");

        EntradaLog error = pagina.entradas().stream().filter(e -> "ERROR".equals(e.nivel())).findFirst().orElseThrow();
        assertThat(error.contexto()).isEqualTo("usuario.prueba · Informes");
        assertThat(error.clase()).isEqualTo("c.m.c.InformesController");
        assertThat(error.mensaje()).startsWith("[E-7F3A2] ");
        assertThat(error.detalle()).contains("IOException");

        // Buscar el código o el usuario en Diagnóstico encuentra la línea
        assertThat(new LectorLogs().leer(new FiltroLogs(null, "E-7F3A2", null, null), unico, 0, -1, () -> false)
            .entradas()).hasSize(1);
        assertThat(new LectorLogs().leer(new FiltroLogs(null, "usuario.prueba", null, null), unico, 0, -1, () -> false)
            .entradas()).hasSize(2);
    }

    // ==================== AUXILIARES ====================

    private static IllegalArgumentException lanzarValidacion() {
        try {
            throw new IllegalArgumentException("La fecha de inicio debe ser anterior a la fecha fin");
        } catch (IllegalArgumentException e) {
            return e;   // la lanzó com.misgastos (esta prueba), como lo haría un servicio
        }
    }

    private static LoggingEvent evento(Level nivel, Throwable error) {
        LoggerContext contexto = new LoggerContext();
        Logger logger = contexto.getLogger("prueba");
        return new LoggingEvent(Logger.class.getName(), logger, nivel, "mensaje", error, null);
    }
}
