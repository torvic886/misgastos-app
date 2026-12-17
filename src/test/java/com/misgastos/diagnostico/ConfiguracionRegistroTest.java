package com.misgastos.diagnostico;

import static org.assertj.core.api.Assertions.assertThat;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.LoggerContext;
import ch.qos.logback.classic.joran.JoranConfigurator;
import ch.qos.logback.core.status.Status;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * logback-spring.xml se carga sin avisos (sin atributos en desuso como converterClass) y cada línea sigue llevando
 * el usuario y la pantalla y el código de error. Escribe en una carpeta temporal, nunca en los registros reales.
 */
class ConfiguracionRegistroTest {

    @TempDir
    Path carpeta;

    @AfterEach
    void limpiar() {
        ContextoLog.cerrarSesion();
    }

    @Test
    void laConfiguracionCargaSinAvisosYConservaContextoYCodigo() throws Exception {
        String xml;
        try (InputStream in = getClass().getResourceAsStream("/logback-spring.xml")) {
            xml = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        // Sin los perfiles de Spring (Joran solo no los conoce) y con la carpeta de registros en un temporal
        xml = xml.replaceAll("(?s)<springProfile name=\"!dev\">.*?</springProfile>", "")
                .replaceAll("(?s)<springProfile name=\"dev\">.*?</springProfile>",
                        "<root level=\"INFO\"><appender-ref ref=\"ARCHIVO\"/></root>")
                .replace("${user.home}/MisGastos/logs", carpeta.toString().replace('\\', '/'));
        assertThat(xml).doesNotContain("MisGastos/logs");

        LoggerContext contexto = new LoggerContext();
        contexto.setMDCAdapter(new ch.qos.logback.classic.util.LogbackMDCAdapter());
        JoranConfigurator configurador = new JoranConfigurator();
        configurador.setContext(contexto);
        configurador.doConfigure(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));

        List<Status> avisos = contexto.getStatusManager().getCopyOfStatusList().stream()
                .filter(s -> s.getEffectiveLevel() >= Status.WARN).toList();
        assertThat(avisos).as("avisos al cargar la configuración").isEmpty();

        ContextoLog.iniciarSesion("usuario.prueba");
        ContextoLog.pantalla("Informes");
        Logger log = contexto.getLogger("com.misgastos.Prueba");
        log.info("linea de prueba");
        log.error("fallo de prueba", new IllegalStateException("sintético"));
        contexto.stop();
        assertThat(contexto.getStatusManager().getCopyOfStatusList().stream()
                .filter(s -> s.getEffectiveLevel() >= Status.WARN).toList()).as("avisos al escribir").isEmpty();

        String texto = Files.readString(carpeta.resolve("misgastos.log"), StandardCharsets.UTF_8);
        assertThat(texto).contains("{usuario.prueba · Informes} com.misgastos.Prueba - linea de prueba");
        assertThat(texto).containsPattern("\\{usuario\\.prueba · Informes\\} com\\.misgastos\\.Prueba - \\[E-[0-9A-F]+\\] fallo de prueba");
    }
}
