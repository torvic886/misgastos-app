package com.misgastos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Copia antes de actualizar la base a una versión nueva del programa. Solo copias de la plantilla
 * en una carpeta temporal, con un dato sintético; no toca la carpeta MisGastos real.
 */
class MisGastosLauncherActualizacionTest {

    @TempDir
    Path carpeta;

    @Test
    void antesDeActualizarGuardaUnaCopiaConLaVersionAnteriorYLuegoMigra() throws Exception {
        Path db = baseEnVersion(17);
        int ultima = MigracionesBase.ultimaVersion();

        MisGastosLauncher.actualizarBase(carpeta, db);

        List<Path> copias = copiasPrevias();
        assertThat(copias).hasSize(1);
        assertThat(copias.get(0).getFileName().toString()).endsWith("_V17-a-V" + ultima + ".db");
        assertThat(version(copias.get(0))).isEqualTo(17);          // la copia quedó como estaba
        assertThat(cliente(copias.get(0))).isEqualTo("Cliente sintético");
        assertThat(version(db)).isEqualTo(ultima);                  // la base sí se actualizó
        assertThat(cliente(db)).isEqualTo("Cliente sintético");     // con sus datos
    }

    @Test
    void unaBaseAlDiaNoHaceCopia() throws Exception {
        Path db = baseEnVersion(MigracionesBase.ultimaVersion());
        MisGastosLauncher.actualizarBase(carpeta, db);
        assertThat(copiasPrevias()).isEmpty();
    }

    @Test
    void unaBaseNuevaSinTablasNoHaceCopia() throws Exception {
        Path db = carpeta.resolve("misgastos.db");
        Files.createFile(db);
        assertThat(MigracionesBase.pendiente(db)).isNull();
    }

    @Test
    void siLaCopiaFallaNoSeActualizaLaBase() throws Exception {
        Path db = baseEnVersion(17);
        Files.writeString(carpeta.resolve("respaldos"), "un archivo donde debería ir la carpeta");

        assertThatThrownBy(() -> MisGastosLauncher.actualizarBase(carpeta, db))
                .hasMessageContaining("no se actualizó");
        assertThat(version(db)).isEqualTo(17);
        assertThat(cliente(db)).isEqualTo("Cliente sintético");
    }

    @Test
    void unaBaseDeUnaVersionMasNuevaNoSeAbreNiSeToca() throws Exception {
        int ultima = MigracionesBase.ultimaVersion();
        Path db = baseEnVersion(ultima);
        try (Connection c = DriverManager.getConnection(url(db))) {
            c.createStatement().execute("INSERT INTO schema_migraciones (version, descripcion, aplicada_en) "
                    + "VALUES (" + (ultima + 1) + ", 'De un programa más nuevo', '2027-01-01T00:00')");
        }
        long tamanoAntes = Files.size(db);
        long fechaAntes = Files.getLastModifiedTime(db).toMillis();

        assertThatThrownBy(() -> MisGastosLauncher.actualizarBase(carpeta, db))
                .hasMessageContaining("versión más nueva")
                .hasMessageContaining("Tus datos no se modificaron");

        assertThat(version(db)).isEqualTo(ultima + 1);
        assertThat(Files.size(db)).isEqualTo(tamanoAntes);
        assertThat(Files.getLastModifiedTime(db).toMillis()).isEqualTo(fechaAntes);
        assertThat(copiasPrevias()).isEmpty();
    }

    // ==================== AUXILIARES ====================

    /** Plantilla migrada hasta el final y luego marcada como si estuviera en esa versión. */
    private Path baseEnVersion(int version) throws Exception {
        Path db = carpeta.resolve("misgastos.db");
        try (InputStream plantilla = getClass().getResourceAsStream("/plantilla/misgastos.db")) {
            Files.copy(plantilla, db);
        }
        MigracionesBase.aplicar(db);
        try (Connection c = DriverManager.getConnection(url(db))) {
            c.createStatement().execute("INSERT INTO clientes (cedula, nombre, telefono, etiqueta) "
                    + "VALUES ('0000000001', 'Cliente sintético', '3000000000', 'Tipo 1')");
            c.createStatement().execute("DELETE FROM schema_migraciones WHERE version > " + version);
        }
        return db;
    }

    private List<Path> copiasPrevias() throws Exception {
        Path respaldos = carpeta.resolve("respaldos");
        if (!Files.isDirectory(respaldos)) {
            return List.of();
        }
        try (Stream<Path> archivos = Files.list(respaldos)) {
            return archivos.filter(p -> p.getFileName().toString().startsWith(MisGastosLauncher.PREFIJO_ACTUALIZAR))
                    .toList();
        }
    }

    private static int version(Path db) throws Exception {
        try (Connection c = DriverManager.getConnection(url(db));
             ResultSet rs = c.createStatement().executeQuery("SELECT MAX(version) FROM schema_migraciones")) {
            return rs.getInt(1);
        }
    }

    private static String cliente(Path db) throws Exception {
        try (Connection c = DriverManager.getConnection(url(db));
             ResultSet rs = c.createStatement().executeQuery("SELECT nombre FROM clientes")) {
            return rs.next() ? rs.getString(1) : null;
        }
    }

    private static String url(Path db) {
        return "jdbc:sqlite:" + db.toString().replace('\\', '/');
    }
}
