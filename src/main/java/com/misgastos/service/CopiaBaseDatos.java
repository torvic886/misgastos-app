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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Copias de la base hechas por SQLite y verificadas (DEC-009, fase 1).
 *
 * VACUUM INTO genera una copia completa y consistente que incluye los cambios que aún
 * están en el archivo -wal. Una copia directa del archivo .db puede dejarlos fuera.
 * Sin dependencias de Spring: el launcher la usa antes de que Spring arranque.
 */
public final class CopiaBaseDatos {

    private static final Logger log = LoggerFactory.getLogger(CopiaBaseDatos.class);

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
     * Pasa al archivo principal los cambios que todavía están en el -wal (DEC-009, fase 2).
     * Después de esto el -wal queda vacío o desaparece, así que borrarlo no pierde datos.
     * Si la base está en uso o quedan cambios sin pasar, lanza una excepción: quien llama
     * no debe reemplazar ni borrar nada.
     */
    public static void consolidarWal(Path base) throws IOException, SQLException {
        Path wal = Path.of(base + "-wal");
        if (!Files.exists(wal)) {
            return; // no hay cambios pendientes
        }
        try (Connection c = DriverManager.getConnection(url(base));
             Statement st = c.createStatement();
             ResultSet rs = st.executeQuery("PRAGMA wal_checkpoint(TRUNCATE)")) {
            if (rs.next() && rs.getInt(1) != 0) {
                throw new IOException("La base está en uso; no se pudieron guardar los cambios pendientes.");
            }
        }
        if (Files.exists(wal) && Files.size(wal) > 0) {
            throw new IOException("Quedaron cambios pendientes sin guardar en la base.");
        }
    }

    /**
     * Revisa que el archivo sea una base de MisGastos sana. Devuelve null si está
     * bien, o el motivo en palabras sencillas si no.
     */
    public static String validar(Path archivo) {
        try (InputStream in = Files.newInputStream(archivo)) {
            if (!Arrays.equals(in.readNBytes(16), CABECERA_SQLITE)) {
                return "El archivo no es una base de datos de ExpenseFlow.";
            }
        } catch (Exception e) {
            log.error("No se pudo leer la copia", e);
            return "No se pudo leer el archivo. Revisa que exista y que no esté abierto en otro programa.";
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
                    return "El archivo es una base de datos, pero no es de ExpenseFlow.";
                }
            }
        } catch (Exception e) {
            log.error("No se pudo revisar la copia", e);
            return "No se pudo revisar el archivo: puede estar dañado.";
        }
        return null;
    }

    /**
     * Revisión de una copia que se va a restaurar: la de {@link #validar(Path)} y, además,
     * que no venga de un programa más nuevo que este (DEC-009). Una copia más vieja sí se
     * acepta: al arrancar se le aplican las migraciones que le falten.
     *
     * @param versionPrograma última versión de base que conoce este programa
     */
    public static String validarParaRestaurar(Path archivo, int versionPrograma) {
        String problema = validar(archivo);
        if (problema != null) {
            return problema;
        }
        try {
            if (versionEsquema(archivo) > versionPrograma) {
                return "Esta copia es de una versión más nueva del programa. "
                        + "Actualiza el programa antes de importarla.";
            }
        } catch (Exception e) {
            log.error("No se pudo revisar la versión de la copia", e);
            return "No se pudo revisar la versión de la copia.";
        }
        return null;
    }

    /** Versión de base registrada en la copia (0 si nunca se le aplicaron migraciones). */
    public static int versionEsquema(Path archivo) throws SQLException {
        try (Connection c = DriverManager.getConnection(url(archivo)); Statement st = c.createStatement()) {
            try (ResultSet rs = st.executeQuery(
                    "SELECT COUNT(*) FROM sqlite_master WHERE type = 'table' AND name = 'schema_migraciones'")) {
                if (!rs.next() || rs.getInt(1) == 0) {
                    return 0;
                }
            }
            try (ResultSet rs = st.executeQuery("SELECT COALESCE(MAX(version), 0) FROM schema_migraciones")) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        }
    }

    private static String url(Path archivo) {
        return "jdbc:sqlite:" + archivo.toString().replace('\\', '/');
    }
}
