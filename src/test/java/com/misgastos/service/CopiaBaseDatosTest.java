package com.misgastos.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * DEC-009 fase 1 / DT-001: la copia la hace SQLite, incluye lo que está en el -wal y
 * se verifica. Solo bases sintéticas en una carpeta temporal: no toca misgastos.db.
 */
class CopiaBaseDatosTest {

    @TempDir
    Path carpeta;

    private static String url(Path p) {
        return "jdbc:sqlite:" + p.toString().replace('\\', '/');
    }

    private static int contarUsuarios(Path base) throws Exception {
        try (Connection c = DriverManager.getConnection(url(base));
             Statement st = c.createStatement();
             ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM usuarios")) {
            rs.next();
            return rs.getInt(1);
        }
    }

    /** Base sintética en modo WAL con un usuario que queda solo en el -wal mientras la conexión siga abierta. */
    private Connection baseConCambiosEnWal(Path base) throws Exception {
        Connection c = DriverManager.getConnection(url(base));
        try (Statement st = c.createStatement()) {
            st.execute("PRAGMA journal_mode=WAL");
            st.execute("PRAGMA wal_autocheckpoint=0");
            st.execute("CREATE TABLE usuarios (id INTEGER PRIMARY KEY, username TEXT)");
            st.execute("INSERT INTO usuarios (username) VALUES ('usuario_ficticio')");
        }
        return c;
    }

    @Test
    void laCopiaIncluyeLoQueSoloEstaEnElWal() throws Exception {
        Path base = carpeta.resolve("base.db");
        try (Connection abierta = baseConCambiosEnWal(base)) {
            assertThat(Files.exists(carpeta.resolve("base.db-wal"))).isTrue();

            // Lo que hacía antes el respaldo: copiar solo el archivo principal
            Path copiaDirecta = carpeta.resolve("copia-directa.db");
            Files.copy(base, copiaDirecta, StandardCopyOption.REPLACE_EXISTING);
            assertThat(CopiaBaseDatos.validar(copiaDirecta)).isNotNull(); // le falta la tabla y el usuario

            // Lo que hace ahora
            Path copia = carpeta.resolve("copia.db");
            CopiaBaseDatos.copiar(base, copia);
            assertThat(CopiaBaseDatos.validar(copia)).isNull();
            assertThat(contarUsuarios(copia)).isEqualTo(1);
        }
    }

    @Test
    void copiaDesdeUnaConexionAbierta() throws Exception {
        Path base = carpeta.resolve("base.db");
        try (Connection abierta = baseConCambiosEnWal(base)) {
            Path copia = carpeta.resolve("exportada.db");
            CopiaBaseDatos.copiar(abierta, copia);
            assertThat(contarUsuarios(copia)).isEqualTo(1);
        }
    }

    @Test
    void reemplazaUnDestinoQueYaExiste() throws Exception {
        Path base = carpeta.resolve("base.db");
        try (Connection abierta = baseConCambiosEnWal(base)) {
            Path copia = Files.writeString(carpeta.resolve("copia.db"), "contenido viejo");
            CopiaBaseDatos.copiar(base, copia);
            assertThat(CopiaBaseDatos.validar(copia)).isNull();
        }
    }

    @Test
    void unaBaseQueNoEsDeMisGastosNoDejaCopia() throws Exception {
        Path ajena = carpeta.resolve("ajena.db");
        try (Connection c = DriverManager.getConnection(url(ajena)); Statement st = c.createStatement()) {
            st.execute("CREATE TABLE otra (id INTEGER)");
        }
        Path copia = carpeta.resolve("copia.db");

        assertThatThrownBy(() -> CopiaBaseDatos.copiar(ajena, copia))
                .hasMessageContaining("no es de MisGastos");
        assertThat(Files.exists(copia)).isFalse();
    }

    @Test
    void unDestinoImposibleFallaSinDejarArchivo() throws Exception {
        Path base = carpeta.resolve("base.db");
        try (Connection abierta = baseConCambiosEnWal(base)) {
            Path copia = carpeta.resolve("no-existe").resolve("copia.db");
            assertThatThrownBy(() -> CopiaBaseDatos.copiar(base, copia)).isInstanceOf(Exception.class);
            assertThat(Files.exists(copia)).isFalse();
        }
    }

    @Test
    void validarRechazaArchivosQueNoSonBases() throws Exception {
        Path texto = Files.writeString(carpeta.resolve("texto.db"), "esto no es una base de datos");
        assertThat(CopiaBaseDatos.validar(texto)).isEqualTo("El archivo no es una base de datos de MisGastos.");
        assertThat(CopiaBaseDatos.validar(carpeta.resolve("no-existe.db"))).startsWith("No se pudo leer el archivo");
    }
}
