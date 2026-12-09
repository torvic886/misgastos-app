package com.misgastos.service;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Arrays;

/**
 * Copias de la base hechas por SQLite y verificadas (DEC-009, fase 1).
 *
 * VACUUM INTO genera una copia completa y consistente que incluye los cambios que aún
 * están en el archivo -wal. Una copia directa del archivo .db puede dejarlos fuera.
 * Sin dependencias de Spring: el launcher la usa antes de que Spring arranque.
 */
public final class CopiaBaseDatos {

    private static final byte[] CABECERA_SQLITE = "SQLite format 3\0".getBytes(StandardCharsets.ISO_8859_1);

    private CopiaBaseDatos() {
    }

    /** Copia la base del archivo indicado abriendo su propia conexión, y verifica el resultado. */
    public static void copiar(Path base, Path destino) throws IOException, SQLException {
        try (Connection c = DriverManager.getConnection(url(base))) {
            copiar(c, destino);
        }
    }

    /**
     * Copia la base de una conexión abierta y verifica el resultado. Si la copia no se
     * puede hacer o no pasa la verificación, se borra y se lanza una excepción: nunca
     * queda una copia dudosa con apariencia de buena.
     */
    public static void copiar(Connection origen, Path destino) throws IOException, SQLException {
        Files.deleteIfExists(destino); // VACUUM INTO exige que el destino no exista
        try (Statement st = origen.createStatement()) {
            st.execute("VACUUM INTO '" + destino.toString().replace("'", "''") + "'");
        } catch (SQLException e) {
            Files.deleteIfExists(destino);
            throw e;
        }
        String problema = validar(destino);
        if (problema != null) {
            Files.deleteIfExists(destino);
            throw new IOException("La copia no pasó la verificación: " + problema);
        }
    }

    /**
     * Revisa que el archivo sea una base de MisGastos sana. Devuelve null si está
     * bien, o el motivo en palabras sencillas si no.
     */
    public static String validar(Path archivo) {
        try (InputStream in = Files.newInputStream(archivo)) {
            if (!Arrays.equals(in.readNBytes(16), CABECERA_SQLITE)) {
                return "El archivo no es una base de datos de MisGastos.";
            }
        } catch (Exception e) {
            return "No se pudo leer el archivo: " + e.getMessage();
        }

        try (Connection c = DriverManager.getConnection(url(archivo)); Statement st = c.createStatement()) {
            try (ResultSet rs = st.executeQuery("PRAGMA quick_check")) {
                if (!rs.next() || !"ok".equalsIgnoreCase(rs.getString(1))) {
                    return "El archivo está dañado, no se puede importar.";
                }
            }
            try (ResultSet rs = st
                    .executeQuery("SELECT COUNT(*) FROM sqlite_master WHERE type = 'table' AND name = 'usuarios'")) {
                if (!rs.next() || rs.getInt(1) == 0) {
                    return "El archivo es una base de datos, pero no es de MisGastos.";
                }
            }
        } catch (Exception e) {
            return "No se pudo revisar el archivo: " + e.getMessage();
        }
        return null;
    }

    private static String url(Path archivo) {
        return "jdbc:sqlite:" + archivo.toString().replace('\\', '/');
    }
}
