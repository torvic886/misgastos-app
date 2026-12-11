package com.misgastos;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;

import static org.assertj.core.api.Assertions.assertThat;
import com.misgastos.service.CopiaBaseDatos;

/**
 * DEC-009 fase 2 / TASK-004: aplicar una copia importada al arrancar. Solo bases sintéticas
 * en una carpeta temporal; no toca la carpeta MisGastos real.
 */
class MisGastosLauncherImportacionTest {

    @TempDir
    Path carpeta;

    private static String url(Path p) {
        return "jdbc:sqlite:" + p.toString().replace('\\', '/');
    }

    private static void crearBase(Path base, String usuario) throws Exception {
        try (Connection c = DriverManager.getConnection(url(base)); Statement st = c.createStatement()) {
            st.execute("CREATE TABLE usuarios (id INTEGER PRIMARY KEY, username TEXT)");
            st.execute("INSERT INTO usuarios (username) VALUES ('" + usuario + "')");
        }
    }

    private static String primerUsuario(Path base) throws Exception {
        try (Connection c = DriverManager.getConnection(url(base));
             Statement st = c.createStatement();
             ResultSet rs = st.executeQuery("SELECT username FROM usuarios ORDER BY id")) {
            return rs.next() ? rs.getString(1) : null;
        }
    }

    @Test
    void aplicaUnaCopiaValidaYNoDejaAuxiliaresDeLaAnterior() throws Exception {
        Path db = carpeta.resolve("misgastos.db");
        crearBase(db, "usuario_actual");
        crearBase(carpeta.resolve(MisGastosLauncher.ARCHIVO_IMPORTACION), "usuario_importado");

        MisGastosLauncher.aplicarImportacionPendiente(carpeta, db, null);

        assertThat(primerUsuario(db)).isEqualTo("usuario_importado");
        assertThat(Files.exists(carpeta.resolve(MisGastosLauncher.ARCHIVO_IMPORTACION))).isFalse();
        assertThat(Files.exists(carpeta.resolve("misgastos.db-wal"))).isFalse();
    }

    @Test
    void unaCopiaQueYaNoSirveNoSeAplicaYSeAparta() throws Exception {
        Path db = carpeta.resolve("misgastos.db");
        crearBase(db, "usuario_actual");
        Files.writeString(carpeta.resolve(MisGastosLauncher.ARCHIVO_IMPORTACION), "archivo dañado");

        MisGastosLauncher.aplicarImportacionPendiente(carpeta, db, null);

        assertThat(primerUsuario(db)).isEqualTo("usuario_actual");
        assertThat(Files.exists(carpeta.resolve(MisGastosLauncher.ARCHIVO_IMPORTACION))).isFalse();
        assertThat(Files.exists(carpeta.resolve(MisGastosLauncher.ARCHIVO_RECHAZADO))).isTrue();
    }

    @Test
    void unaCopiaDeUnProgramaMasNuevoNoSeAplica() throws Exception {
        Path db = carpeta.resolve("misgastos.db");
        crearBase(db, "usuario_actual");
        Path pendiente = carpeta.resolve(MisGastosLauncher.ARCHIVO_IMPORTACION);
        crearBase(pendiente, "usuario_importado");
        try (Connection c = DriverManager.getConnection(url(pendiente)); Statement st = c.createStatement()) {
            st.execute("CREATE TABLE schema_migraciones (version INTEGER PRIMARY KEY, "
                    + "descripcion TEXT NOT NULL, aplicada_en TEXT NOT NULL)");
            st.execute("INSERT INTO schema_migraciones VALUES ("
                    + (MigracionesBase.ultimaVersion() + 1) + ", 'del futuro', '2026-12-08')");
        }

        MisGastosLauncher.aplicarImportacionPendiente(carpeta, db, null);

        assertThat(primerUsuario(db)).isEqualTo("usuario_actual");
        assertThat(Files.exists(carpeta.resolve(MisGastosLauncher.ARCHIVO_RECHAZADO))).isTrue();
    }

    @Test
    void laUltimaVersionEsLaDelUltimoScriptIncluido() {
        int ultima = MigracionesBase.ultimaVersion();
        assertThat(MigracionesBase.class.getResource("/db/migraciones/V" + ultima + ".sql")).isNotNull();
        assertThat(MigracionesBase.class.getResource("/db/migraciones/V" + (ultima + 1) + ".sql")).isNull();
    }

    @Test
    void losCambiosDelWalPasanALaBaseAntesDeReemplazar() throws Exception {
        Path db = carpeta.resolve("misgastos.db");
        crearBase(db, "usuario_actual");
        // Un cambio que queda solo en el -wal, como tras un cierre inesperado
        try (Connection c = DriverManager.getConnection(url(db)); Statement st = c.createStatement()) {
            st.execute("PRAGMA journal_mode=WAL");
            st.execute("PRAGMA wal_autocheckpoint=0");
            st.execute("INSERT INTO usuarios (username) VALUES ('cambio_reciente')");

            // Mientras esa conexión sigue abierta se consolida desde otra, como hace el arranque
            CopiaBaseDatos.consolidarWal(db);
            Path wal = carpeta.resolve("misgastos.db-wal");
            assertThat(!Files.exists(wal) || Files.size(wal) == 0).isTrue();
        }
        // El archivo principal ya contiene el cambio: una copia directa lo incluye
        Path copiaDirecta = carpeta.resolve("copia-directa.db");
        Files.copy(db, copiaDirecta);
        try (Connection c = DriverManager.getConnection(url(copiaDirecta));
             Statement st = c.createStatement();
             ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM usuarios WHERE username = 'cambio_reciente'")) {
            rs.next();
            assertThat(rs.getInt(1)).isEqualTo(1);
        }
    }

    @Test
    void unaCopiaVaciaSeDescartaSinTocarLaBase() throws Exception {
        Path db = carpeta.resolve("misgastos.db");
        crearBase(db, "usuario_actual");
        Files.createFile(carpeta.resolve(MisGastosLauncher.ARCHIVO_IMPORTACION));

        MisGastosLauncher.aplicarImportacionPendiente(carpeta, db, null);

        assertThat(primerUsuario(db)).isEqualTo("usuario_actual");
        assertThat(Files.exists(carpeta.resolve(MisGastosLauncher.ARCHIVO_IMPORTACION))).isFalse();
    }

    // ==================== FASE 3: VOLVER A LA BASE ANTERIOR ====================

    /** Simula un arranque que aplicó una copia: base actual, copia previa y marca. */
    private Path restauracionSinConfirmar() throws Exception {
        MisGastosLauncher.tomarAvisoUsuario(); // limpia avisos de otras pruebas
        Path db = carpeta.resolve("misgastos.db");
        crearBase(db, "usuario_actual");
        Path previa = carpeta.resolve("antes-de-importar_sintetica.db");
        crearBase(previa, "usuario_anterior");
        crearBase(carpeta.resolve(MisGastosLauncher.ARCHIVO_IMPORTACION), "usuario_importado");

        MisGastosLauncher.aplicarImportacionPendiente(carpeta, db, previa);
        return db;
    }

    @Test
    void aplicarConCopiaPreviaDejaLaMarcaHastaConfirmar() throws Exception {
        Path db = restauracionSinConfirmar();

        assertThat(primerUsuario(db)).isEqualTo("usuario_importado");
        Path marca = carpeta.resolve(MisGastosLauncher.ARCHIVO_MARCA);
        assertThat(Files.readString(marca)).endsWith("antes-de-importar_sintetica.db");
    }

    @Test
    void sinConfirmarSeVuelveALaBaseAnteriorYSeAvisa() throws Exception {
        Path db = restauracionSinConfirmar();

        boolean volvio = MisGastosLauncher.revertirRestauracionSinConfirmar(carpeta, db, "Motivo sintético.");

        assertThat(volvio).isTrue();
        assertThat(primerUsuario(db)).isEqualTo("usuario_anterior");
        assertThat(primerUsuario(carpeta.resolve(MisGastosLauncher.ARCHIVO_FALLIDO))).isEqualTo("usuario_importado");
        assertThat(Files.exists(carpeta.resolve(MisGastosLauncher.ARCHIVO_MARCA))).isFalse();
        assertThat(MisGastosLauncher.tomarAvisoUsuario())
                .startsWith("Motivo sintético.")
                .contains("se volvió automáticamente a tus datos anteriores");
        assertThat(MisGastosLauncher.tomarAvisoUsuario()).isNull(); // se muestra una sola vez
    }

    @Test
    void sinMarcaNoSeTocaNada() throws Exception {
        MisGastosLauncher.tomarAvisoUsuario();
        Path db = carpeta.resolve("misgastos.db");
        crearBase(db, "usuario_actual");

        assertThat(MisGastosLauncher.revertirRestauracionSinConfirmar(carpeta, db, "Motivo sintético.")).isFalse();
        assertThat(primerUsuario(db)).isEqualTo("usuario_actual");
        assertThat(MisGastosLauncher.tomarAvisoUsuario()).isNull();
    }

    @Test
    void siLaCopiaPreviaNoExisteNoSeTocaLaBaseYSeAvisa() throws Exception {
        Path db = restauracionSinConfirmar();
        Files.delete(carpeta.resolve("antes-de-importar_sintetica.db"));

        boolean volvio = MisGastosLauncher.revertirRestauracionSinConfirmar(carpeta, db, "Motivo sintético.");

        assertThat(volvio).isFalse();
        assertThat(primerUsuario(db)).isEqualTo("usuario_importado");
        assertThat(Files.exists(carpeta.resolve(MisGastosLauncher.ARCHIVO_MARCA))).isFalse(); // no se reintenta
        assertThat(MisGastosLauncher.tomarAvisoUsuario()).contains("No se pudo volver automáticamente");
    }

    @Test
    void unaCopiaRechazadaAlArrancarDejaAvisoParaElUsuario() throws Exception {
        MisGastosLauncher.tomarAvisoUsuario();
        Path db = carpeta.resolve("misgastos.db");
        crearBase(db, "usuario_actual");
        Files.writeString(carpeta.resolve(MisGastosLauncher.ARCHIVO_IMPORTACION), "archivo dañado");

        MisGastosLauncher.aplicarImportacionPendiente(carpeta, db, null);

        assertThat(MisGastosLauncher.tomarAvisoUsuario())
                .startsWith("No se aplicó la copia que importaste")
                .contains("Tus datos actuales no se tocaron");
    }
}
