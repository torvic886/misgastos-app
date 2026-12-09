package com.misgastos.licencia;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.UUID;
import java.util.prefs.Preferences;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Periodo de prueba con copia en la base. Usa carpetas temporales y un nodo de preferencias propio que
 * se borra al terminar: nunca toca los archivos ni el registro reales del equipo.
 */
class LicenciaPruebaTest {

    private static final LocalDate HOY = LocalDate.of(2026, 12, 9);

    @TempDir
    Path tmp;
    private Path carpeta;
    private Path appData;
    private Preferences prefs;

    @BeforeEach
    void preparar() throws Exception {
        carpeta = Files.createDirectories(tmp.resolve("MisGastos"));
        appData = Files.createDirectories(tmp.resolve("Roaming/MisGastos"));
        prefs = Preferences.userRoot().node("misgastos-pruebas/" + UUID.randomUUID());
    }

    @AfterEach
    void limpiar() throws Exception {
        prefs.removeNode();
    }

    private LicenciaService servicio() {
        return new LicenciaService(prefs, carpeta, appData);
    }

    private void crearBase(LocalDate creada) throws Exception {
        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + carpeta.resolve("misgastos.db"));
                Statement st = c.createStatement()) {
            st.execute("CREATE TABLE schema_migraciones (version INTEGER PRIMARY KEY, descripcion TEXT NOT NULL, "
                    + "aplicada_en TEXT NOT NULL)");
            st.execute("INSERT INTO schema_migraciones VALUES (1, 'base', '" + creada + "T10:00:00')");
            st.execute("CREATE TABLE control_licencia (clave varchar(20) primary key, valor varchar(200) not null)");
        }
    }

    private String copiaEnBase() throws Exception {
        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + carpeta.resolve("misgastos.db"));
                Statement st = c.createStatement();
                ResultSet rs = st.executeQuery("SELECT valor FROM control_licencia")) {
            return rs.next() ? rs.getString(1) : null;
        }
    }

    private void borrarCopiasFueraDeLaBase() throws Exception {
        Files.deleteIfExists(carpeta.resolve(".ini"));
        Files.deleteIfExists(appData.resolve(".cfg"));
        prefs.clear();
    }

    @Test
    void primerArranqueDaTresMesesYDiceLaFechaDeVencimiento() {
        LicenciaService.Resultado r = servicio().evaluar(HOY);
        assertThat(r.estado()).isEqualTo(LicenciaService.Estado.PRUEBA);
        assertThat(r.vence()).isEqualTo(HOY.plusMonths(3));
        assertThat(r.licenciaGuardadaNoValida()).isFalse();
    }

    @Test
    void guardaUnaCopiaEnLaBaseYConEllaNoSeReiniciaAlBorrarLasDemas() throws Exception {
        crearBase(HOY.minusDays(50));
        servicio().evaluar(HOY.minusDays(50)); // empieza la prueba
        assertThat(copiaEnBase()).isNotNull();

        borrarCopiasFueraDeLaBase();
        LicenciaService.Resultado r = servicio().evaluar(HOY);
        assertThat(r.estado()).isEqualTo(LicenciaService.Estado.PRUEBA);
        assertThat(r.vence()).isEqualTo(HOY.minusDays(50).plusMonths(3));
    }

    @Test
    void sinNingunaCopiaCuentaDesdeQueSeCreoLaBase() throws Exception {
        crearBase(HOY.minusDays(60));
        LicenciaService.Resultado r = servicio().evaluar(HOY);
        assertThat(r.vence()).isEqualTo(HOY.minusDays(60).plusMonths(3));

        LicenciaService.Resultado viejo = new LicenciaService(prefs, carpeta, appData).evaluar(HOY.plusMonths(2));
        assertThat(viejo.estado()).isEqualTo(LicenciaService.Estado.VENCIDA);
    }

    @Test
    void unaBaseNuevaEsPrimerArranque() throws Exception {
        crearBase(HOY);
        assertThat(servicio().evaluar(HOY).vence()).isEqualTo(HOY.plusMonths(3));
    }

    @Test
    void unaCopiaDanadaEnLaBaseSeIgnoraSinBloquear() throws Exception {
        crearBase(HOY);
        servicio().evaluar(HOY);
        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + carpeta.resolve("misgastos.db"));
                Statement st = c.createStatement()) {
            st.execute("UPDATE control_licencia SET valor = '2020-01-01|2020-01-01|firma-falsa'");
        }
        LicenciaService.Resultado r = servicio().evaluar(HOY.plusDays(1));
        assertThat(r.estado()).isEqualTo(LicenciaService.Estado.PRUEBA);
        assertThat(r.vence()).isEqualTo(HOY.plusMonths(3));
    }

    @Test
    void avisaCuandoHayUnaLicenciaGuardadaQueNoSirve() throws Exception {
        Files.writeString(carpeta.resolve("licencia.lic"), "clave-sintetica-que-no-es-valida");
        LicenciaService.Resultado r = servicio().evaluar(HOY);
        assertThat(r.estado()).isEqualTo(LicenciaService.Estado.PRUEBA);
        assertThat(r.licenciaGuardadaNoValida()).isTrue();
    }
}
