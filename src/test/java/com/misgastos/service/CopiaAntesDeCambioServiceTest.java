package com.misgastos.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.PlatformTransactionManager;
import java.time.LocalDate;

/**
 * DEC-022: copia de seguridad antes de guardar en una quincena terminada. Base SQLite temporal con
 * datos sintéticos; nunca toca la carpeta MisGastos real.
 */
class CopiaAntesDeCambioServiceTest {

    @TempDir
    Path tmp;
    private Path respaldos;
    private DriverManagerDataSource ds;

    @BeforeEach
    void preparar() throws Exception {
        respaldos = tmp.resolve("respaldos");
        ds = new DriverManagerDataSource("jdbc:sqlite:" + tmp.resolve("base.db"));
        ds.setDriverClassName("org.sqlite.JDBC");
        try (Connection c = ds.getConnection(); Statement st = c.createStatement()) {
            st.execute("CREATE TABLE usuarios (id INTEGER PRIMARY KEY)"); // la verificación de la copia la exige
            st.execute("CREATE TABLE turno_sintetico (id INTEGER PRIMARY KEY, nombre TEXT)");
            st.execute("INSERT INTO turno_sintetico (nombre) VALUES ('Persona A'), ('Persona B')");
        }
    }

    private List<Path> copias() throws Exception {
        try (Stream<Path> s = Files.list(respaldos)) {
            return s.sorted().toList();
        }
    }

    @Test
    void creaUnaCopiaConLosDatosEnLaCarpetaDeRespaldos() throws Exception {
        Path copia = new CopiaAntesDeCambioService(ds, respaldos).crear();

        assertThat(copia.getParent()).isEqualTo(respaldos);
        assertThat(copia.getFileName().toString()).startsWith("antes-de-cambiar-quincena_").endsWith(".db");
        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + copia);
                Statement st = c.createStatement();
                ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM turno_sintetico")) {
            assertThat(rs.getInt(1)).isEqualTo(2);
        }
    }

    @Test
    void conservaSoloLasUltimasDiezYNoTocaLasDiarias() throws Exception {
        Files.createDirectories(respaldos);
        Path diaria = Files.writeString(respaldos.resolve("misgastos_2026-01-01_08-00-00.db"), "x");
        for (int i = 0; i < 11; i++) { // copias viejas sintéticas
            Files.writeString(respaldos.resolve(String.format("antes-de-cambiar-quincena_2026-01-%02d_10-00-00.db", i + 1)),
                    "x");
        }
        Path nueva = new CopiaAntesDeCambioService(ds, respaldos).crear();

        List<Path> previas = copias().stream()
                .filter(p -> p.getFileName().toString().startsWith("antes-de-cambiar-quincena_")).toList();
        assertThat(previas).hasSize(10).contains(nueva);
        assertThat(previas.get(0).getFileName().toString()).contains("2026-01-03");
        assertThat(diaria).exists();
    }

    @Test
    void dosCopiasSeguidasNoSePisan() throws Exception {
        CopiaAntesDeCambioService servicio = new CopiaAntesDeCambioService(ds, respaldos);
        Path a = servicio.crear();
        Path b = servicio.crear();
        assertThat(a).isNotEqualTo(b);
        assertThat(a).exists();
        assertThat(b).exists();
    }

    @Test
    void siNoSePuedeCopiarLanzaElError() throws Exception {
        Path archivoEnLugarDeCarpeta = Files.writeString(tmp.resolve("no-es-carpeta"), "x");
        assertThatThrownBy(() -> new CopiaAntesDeCambioService(ds, archivoEnLugarDeCarpeta).crear())
                .isInstanceOf(Exception.class);
    }

    @Test
    void elRegistroDeCambiosDiceQueCopiaQuedo() throws Exception {
        AuditoriaService auditoria = mock(AuditoriaService.class);
        ImpactoNominaService impacto = new ImpactoNominaService(mock(ReciboService.class), auditoria,
                mock(UsuarioService.class), mock(PlatformTransactionManager.class));
        assertThat(impacto.copiarAntesDeGuardar()).isNull(); // sin servicio de copias no hace nada

        impacto.setCopiaAntesDeCambio(new CopiaAntesDeCambioService(ds, respaldos));
        String nombre = impacto.copiarAntesDeGuardar();
        assertThat(respaldos.resolve(nombre)).exists();

        ImpactoNominaService.Impacto i = new ImpactoNominaService.Impacto(
                List.of(LocalDate.of(2026, 11, 30)), List.of(), null);
        impacto.registrar(i, "semana sintética", nombre);
        ArgumentCaptor<String> detalle = ArgumentCaptor.forClass(String.class);
        verify(auditoria).registrarCambio(eq("VALOR_NOMINA_CAMBIADO"), detalle.capture());
        assertThat(detalle.getValue()).endsWith("Copia previa: " + nombre);
    }
}
