package com.misgastos;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.InputStream;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import org.hibernate.mapping.Column;
import org.hibernate.mapping.Table;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * Actualización de bases viejas (DEC-008: «actualizaciones representativas»). Para cada versión de
 * partida, de V1 a la penúltima, fabrica en una carpeta temporal una base como la de un cliente que se
 * quedó en esa versión (plantilla + migraciones hasta ahí), le mete datos inventados en todas sus
 * tablas, toma una foto de todas las filas y la sube con {@link MigracionesBase#aplicar}, la misma
 * rutina del lanzador. Después comprueba que:
 * <ul>
 * <li>la base quedó en la última versión;</li>
 * <li>cada fila de la foto sigue ahí con los mismos valores (se permiten filas nuevas, como el owner de V5);</li>
 * <li>están todas las tablas y columnas que esperan las entidades;</li>
 * <li>no hay referencias rotas ({@code PRAGMA foreign_key_check}) y la base está íntegra.</li>
 * </ul>
 * Las migraciones nuevas (V23...) quedan cubiertas solas: los datos se generan según las columnas que
 * tenga cada tabla. Nunca abre MisGastos\misgastos.db ni el misgastos.db del proyecto: todo vive en
 * {@link TempDir}. No cambia el programa: usa por reflexión los métodos internos de MigracionesBase para
 * dejar una base a medio camino.
 */
class MigracionesActualizacionTest {

    /** Todas las filas inventadas usan este id, y toda columna *_id apunta a él: así las referencias existen. */
    private static final int ID = 501;
    private static final Set<String> TABLAS_DEL_SISTEMA = Set.of("schema_migraciones", "sqlite_sequence");

    /** Tablas que esperan las entidades: se calculan una sola vez (armarlas tarda). */
    private static List<Table> esperadas;

    @TempDir
    Path carpeta;

    static Stream<Integer> versionesDePartida() {
        return IntStream.range(1, MigracionesBase.ultimaVersion()).boxed();
    }

    /** Base que avanzó migración por migración hasta la versión N. */
    @ParameterizedTest(name = "desde V{0}")
    @MethodSource("versionesDePartida")
    void unaBaseViejaSubeHastaLaUltimaVersionSinPerderDatos(int version) throws Exception {
        Path db = baseEnVersion(version, "v" + version + ".db");
        try (Connection c = conectar(db)) {
            sembrar(c);
        }
        comprobarActualizacion(db);
    }

    /**
     * Base en la que Hibernate (ddl-auto=update) se adelantó: ya tiene las tablas y columnas que crean las
     * migraciones posteriores. Las migraciones deben saltarlas sin fallar y sin tocar sus datos.
     */
    @ParameterizedTest(name = "desde V{0} con tablas y columnas ya creadas")
    @MethodSource("versionesDePartida")
    void conTablasYColumnasAdelantadasPorHibernateTambienSube(int version) throws Exception {
        Path db = baseEnVersion(version, "adelantada-v" + version + ".db");
        try (Connection c = conectar(db)) {
            adelantarTablasYColumnas(c, version);
            sembrar(c);
        }
        comprobarActualizacion(db);
    }

    /** Base de antes de las migraciones: tiene tablas pero no historial. Se marca como V1 y sube. */
    @Test
    void unaBaseSinHistorialSeMarcaComoV1YSube() throws Exception {
        Path db = copiarPlantilla("sin-historial.db");
        try (Connection c = conectar(db)) {
            assertThat(existeTabla(c, "schema_migraciones")).isFalse();
            sembrar(c);
        }
        comprobarActualizacion(db);
        try (Connection c = conectar(db); Statement st = c.createStatement();
             ResultSet rs = st.executeQuery("SELECT MIN(version) FROM schema_migraciones")) {
            assertThat(rs.next()).isTrue();
            assertThat(rs.getInt(1)).isEqualTo(1);
        }
    }

    /**
     * V8 reconstruye subcategorías y gastos: cada gasto viejo debe seguir apuntando a la misma categoría y
     * subcategoría por nombre, también los de la papelera.
     */
    @Test
    void v8ConservaLaCategoriaYSubcategoriaDeCadaGasto() throws Exception {
        Path db = baseEnVersion(7, "v7.db");
        String consulta = "SELECT g.id, c.nombre, s.nombre, g.fecha_eliminacion FROM gastos g "
                + "JOIN categorias c ON c.id = g.categoria_id JOIN subcategorias s ON s.id = g.subcategoria_id "
                + "ORDER BY g.id";
        List<Map<String, String>> antes;
        try (Connection c = conectar(db)) {
            sembrar(c);
            antes = filas(c, consulta);
        }
        assertThat(antes).hasSize(3);

        MigracionesBase.aplicar(db);

        try (Connection c = conectar(db)) {
            assertThat(filas(c, consulta)).isEqualTo(antes);
        }
    }

    /** V30 copia los días de pago (V28 y V29) como notas del día, con el mismo texto (DEC-072). */
    @Test
    void v30ConvierteLosDiasDePagoEnNotas() throws Exception {
        Path db = baseEnVersion(29, "v29.db");
        try (Connection c = conectar(db); Statement st = c.createStatement()) {
            st.execute("INSERT INTO calendario_pago (texto, dias) VALUES ('Nomina', '1,16')");
            st.execute("INSERT INTO calendario_pago_fecha (fecha) VALUES ('2026-12-20')");
        }
        MigracionesBase.aplicar(db);
        try (Connection c = conectar(db)) {
            assertThat(filas(c, "SELECT texto, fecha, repeticion FROM nota_calendario ORDER BY fecha"))
                    .extracting(f -> f.values().stream().toList())
                    .containsExactly(List.of("Nomina", "2026-01-01", "MES"), List.of("Nomina", "2026-01-16", "MES"),
                            List.of("Nomina", "2026-12-20", "UNA"));
        }
    }

    /** Sin días de pago guardados, V30 deja los de siempre: «Día de pagos» el 1 y el 16 de cada mes. */
    @Test
    void v30SinDiasGuardadosDejaElUnoYElDieciseis() throws Exception {
        Path db = baseEnVersion(29, "v29-vacia.db");
        MigracionesBase.aplicar(db);
        try (Connection c = conectar(db)) {
            assertThat(filas(c, "SELECT texto, fecha, repeticion FROM nota_calendario ORDER BY fecha"))
                    .extracting(f -> f.values().stream().toList())
                    .containsExactly(List.of("Día de pagos", "2026-01-01", "MES"),
                            List.of("Día de pagos", "2026-01-16", "MES"));
        }
    }

    // ==================== Comprobación común ====================

    private void comprobarActualizacion(Path db) throws Exception {
        Map<String, List<Map<String, String>>> foto;
        try (Connection c = conectar(db)) {
            foto = foto(c);
        }
        assertThat(foto.values().stream().mapToInt(List::size).sum()).as("filas sembradas").isPositive();

        MigracionesBase.aplicar(db);

        assertThat(MigracionesBase.versionGuardada(db)).isEqualTo(MigracionesBase.ultimaVersion());
        try (Connection c = conectar(db)) {
            List<String> perdidas = new ArrayList<>();
            for (Map.Entry<String, List<Map<String, String>>> tabla : foto.entrySet()) {
                List<Map<String, String>> ahora = existeTabla(c, tabla.getKey())
                        ? filas(c, "SELECT * FROM \"" + tabla.getKey() + "\"")
                        : List.of();
                for (Map<String, String> fila : tabla.getValue()) {
                    Map<String, String> esperada = cambioEsperado(tabla.getKey(), fila);
                    boolean sigue = ahora.stream().anyMatch(nueva -> contiene(nueva, esperada));
                    if (!sigue) {
                        perdidas.add(tabla.getKey() + " " + fila);
                    }
                }
            }
            assertThat(perdidas).as("filas que se perdieron o cambiaron al actualizar").isEmpty();
            assertThat(faltantesDelEsquema(c)).as("tablas o columnas que faltan después de actualizar").isEmpty();
            assertThat(filas(c, "PRAGMA foreign_key_check")).as("referencias rotas").isEmpty();
            assertThat(filas(c, "PRAGMA integrity_check")).extracting(f -> f.values().iterator().next())
                    .containsExactly("ok");
        }
    }

    /**
     * Cambios de datos que una migración hace a propósito. Único caso: V4 da a los administradores los
     * permisos del menú Sistema cuando su columna permisos está vacía (pasa si Hibernate creó la columna antes).
     * Para comparar, se quita esa columna de la fila vieja; todo lo demás debe seguir igual.
     */
    private static Map<String, String> cambioEsperado(String tabla, Map<String, String> fila) {
        boolean adminSinPermisos = tabla.equals("usuarios") && fila.containsKey("permisos")
                && fila.get("permisos") == null
                && ("ADMINISTRADOR".equals(fila.get("rol")) || "ADMIN".equals(fila.get("rol")));
        if (!adminSinPermisos) {
            return fila;
        }
        Map<String, String> sinPermisos = new LinkedHashMap<>(fila);
        sinPermisos.remove("permisos");
        return sinPermisos;
    }

    /** Todas las columnas de la fila vieja están en la nueva con el mismo valor (la nueva puede tener más). */
    private static boolean contiene(Map<String, String> nueva, Map<String, String> vieja) {
        for (Map.Entry<String, String> e : vieja.entrySet()) {
            if (!nueva.containsKey(e.getKey()) || !Objects.equals(nueva.get(e.getKey()), e.getValue())) {
                return false;
            }
        }
        return true;
    }

    private static List<String> faltantesDelEsquema(Connection c) throws Exception {
        List<String> faltantes = new ArrayList<>();
        if (esperadas == null) {
            esperadas = EsquemaMigracionesTest.tablasEsperadas();
        }
        for (Table tabla : esperadas) {
            Set<String> columnas = EsquemaMigracionesTest.columnasDe(c, tabla.getName());
            if (columnas.isEmpty()) {
                faltantes.add("tabla " + tabla.getName());
                continue;
            }
            for (Column columna : tabla.getColumns()) {
                if (!columnas.contains(columna.getName().toLowerCase(Locale.ROOT))) {
                    faltantes.add("columna " + tabla.getName() + "." + columna.getName());
                }
            }
        }
        return faltantes;
    }

    // ==================== Fabricar bases viejas ====================

    private Path copiarPlantilla(String nombre) throws Exception {
        Path db = carpeta.resolve(nombre);
        // Candado: solo bases dentro de la carpeta temporal de la prueba
        assertThat(db.toAbsolutePath().normalize().startsWith(carpeta.toAbsolutePath().normalize()))
                .as("la base de prueba está dentro de la carpeta temporal").isTrue();
        try (InputStream plantilla = getClass().getResourceAsStream("/plantilla/misgastos.db")) {
            assertThat(plantilla).as("plantilla incluida").isNotNull();
            Files.copy(plantilla, db);
        }
        return db;
    }

    /** Plantilla (V1) con las migraciones V2..N aplicadas una por una, como la base de un cliente que quedó en N. */
    private Path baseEnVersion(int version, String nombre) throws Exception {
        Path db = copiarPlantilla(nombre);
        try (Connection c = conectar(db); Statement st = c.createStatement()) {
            st.execute("CREATE TABLE schema_migraciones (version INTEGER PRIMARY KEY, "
                    + "descripcion TEXT NOT NULL, aplicada_en TEXT NOT NULL)");
            st.execute("INSERT INTO schema_migraciones VALUES (1, 'Esquema inicial (estado existente)', '2025-01-01')");
            for (int v = 2; v <= version; v++) {
                invocar("aplicarMigracion", new Class<?>[] { Connection.class, int.class, String.class },
                        c, v, script(v));
            }
        }
        assertThat(MigracionesBase.versionGuardada(db)).isEqualTo(version);
        return db;
    }

    /** Lo que habría creado Hibernate antes de tiempo: las tablas y columnas nuevas de las migraciones posteriores. */
    private static void adelantarTablasYColumnas(Connection c, int version) throws Exception {
        for (int v = version + 1; v <= MigracionesBase.ultimaVersion(); v++) {
            @SuppressWarnings("unchecked")
            List<String> sentencias = (List<String>) invocar("dividir", new Class<?>[] { String.class }, script(v));
            for (String s : sentencias) {
                String normal = s.replaceAll("\\s+", " ").toUpperCase(Locale.ROOT);
                boolean creaTabla = normal.startsWith("CREATE TABLE IF NOT EXISTS");
                boolean agregaColumna = normal.startsWith("ALTER TABLE") && normal.contains(" ADD COLUMN ");
                if (!creaTabla && !agregaColumna) {
                    continue;
                }
                try (Statement st = c.createStatement()) {
                    st.execute(s);
                } catch (SQLException e) {
                    String msg = e.getMessage() == null ? "" : e.getMessage();
                    // La tabla aún no existe en esta versión o la columna ya estaba: Hibernate tampoco la tendría
                    if (!msg.contains("no such table") && !msg.contains("duplicate column name")) {
                        throw e;
                    }
                }
            }
        }
    }

    // ==================== Datos inventados ====================

    /** Una fila inventada en cada tabla, más gastos con casos raros (vacíos, papelera, tildes, texto largo). */
    private static void sembrar(Connection c) throws Exception {
        for (String tabla : tablas(c)) {
            sembrarFila(c, tabla);
        }
        String sql = "INSERT INTO gastos (id, cantidad, fecha, hora, notas, producto, valor_total, valor_unitario, "
                + "categoria_id, subcategoria_id, usuario_id, cedula, nombre_persona, fecha_eliminacion) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            // Gasto con todos los opcionales vacíos
            ps.setInt(1, ID + 1);
            ps.setInt(2, 3);
            ps.setString(3, "2025-03-31");
            ps.setString(4, "23:59");
            ps.setNull(5, Types.VARCHAR);
            ps.setString(6, "Producto sin notas");
            ps.setDouble(7, 4500.75);
            ps.setDouble(8, 1500.25);
            ps.setInt(9, ID);
            ps.setInt(10, ID);
            ps.setInt(11, ID);
            ps.setNull(12, Types.VARCHAR);
            ps.setNull(13, Types.VARCHAR);
            ps.setNull(14, Types.VARCHAR);
            ps.executeUpdate();
            // Gasto en la papelera, con tildes, comillas y notas de 500 caracteres
            ps.setInt(1, ID + 2);
            ps.setInt(2, 1);
            ps.setString(3, "2025-02-28");
            ps.setString(4, "00:00");
            ps.setString(5, "ñ".repeat(500));
            ps.setString(6, "Café «especial» – niño's");
            ps.setDouble(7, 99999999.99);
            ps.setDouble(8, 99999999.99);
            ps.setInt(9, ID);
            ps.setInt(10, ID);
            ps.setInt(11, ID);
            ps.setString(12, "0000000002");
            ps.setString(13, "Persona Ñáéíóú");
            ps.setString(14, "2025-03-01 09:15:00");
            ps.executeUpdate();
        }
    }

    private static void sembrarFila(Connection c, String tabla) throws Exception {
        List<String> nombres = new ArrayList<>();
        List<Object> valores = new ArrayList<>();
        for (Map<String, String> col : filas(c, "PRAGMA table_info(\"" + tabla + "\")")) {
            String nombre = col.get("name");
            nombres.add("\"" + nombre + "\"");
            valores.add(valorInventado(nombre.toLowerCase(Locale.ROOT), col.get("type").toUpperCase(Locale.ROOT)));
        }
        String sql = "INSERT INTO \"" + tabla + "\" (" + String.join(", ", nombres) + ") VALUES ("
                + String.join(", ", Collections.nCopies(nombres.size(), "?")) + ")";
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            for (int i = 0; i < valores.size(); i++) {
                ps.setObject(i + 1, valores.get(i));
            }
            ps.executeUpdate();
        }
    }

    private static Object valorInventado(String nombre, String tipo) {
        if (nombre.equals("id") || nombre.endsWith("_id")) {
            return ID;
        }
        if (tipo.contains("INT") || tipo.contains("BOOL")) {
            return 1;
        }
        if (tipo.contains("NUMERIC") || tipo.contains("DECIMAL") || tipo.contains("REAL") || tipo.contains("DOUBLE")) {
            return 1234.5;
        }
        if (nombre.contains("fecha") || nombre.endsWith("_en") || nombre.endsWith("_at")) {
            return "2025-01-15 10:30:00";
        }
        if (nombre.startsWith("hora")) {
            return "08:30";
        }
        return "Dato ñandú «" + nombre + "»";
    }

    // ==================== Utilidades ====================

    private static Connection conectar(Path db) throws SQLException {
        return DriverManager.getConnection("jdbc:sqlite:" + db.toString().replace('\\', '/'));
    }

    private static String script(int version) throws Exception {
        String s = (String) invocar("leerScript", new Class<?>[] { int.class }, version);
        assertThat(s).as("V" + version + ".sql").isNotNull();
        return s;
    }

    private static Object invocar(String metodo, Class<?>[] tipos, Object... args) throws Exception {
        Method m = MigracionesBase.class.getDeclaredMethod(metodo, tipos);
        m.setAccessible(true);
        try {
            return m.invoke(null, args);
        } catch (InvocationTargetException e) {
            throw e.getCause() instanceof Exception ex ? ex : e;
        }
    }

    private static List<String> tablas(Connection c) throws Exception {
        List<String> tablas = new ArrayList<>();
        for (Map<String, String> f : filas(c, "SELECT name FROM sqlite_master WHERE type = 'table' ORDER BY name")) {
            if (!TABLAS_DEL_SISTEMA.contains(f.get("name"))) {
                tablas.add(f.get("name"));
            }
        }
        return tablas;
    }

    private static boolean existeTabla(Connection c, String tabla) throws Exception {
        try (PreparedStatement ps = c.prepareStatement(
                "SELECT COUNT(*) FROM sqlite_master WHERE type = 'table' AND name = ?")) {
            ps.setString(1, tabla);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() && rs.getInt(1) > 0;
            }
        }
    }

    private static Map<String, List<Map<String, String>>> foto(Connection c) throws Exception {
        Map<String, List<Map<String, String>>> foto = new LinkedHashMap<>();
        for (String tabla : tablas(c)) {
            foto.put(tabla, filas(c, "SELECT * FROM \"" + tabla + "\""));
        }
        return foto;
    }

    private static List<Map<String, String>> filas(Connection c, String sql) throws Exception {
        List<Map<String, String>> filas = new ArrayList<>();
        try (Statement st = c.createStatement(); ResultSet rs = st.executeQuery(sql)) {
            ResultSetMetaData md = rs.getMetaData();
            while (rs.next()) {
                Map<String, String> fila = new LinkedHashMap<>();
                for (int i = 1; i <= md.getColumnCount(); i++) {
                    fila.put(md.getColumnLabel(i).toLowerCase(Locale.ROOT), rs.getString(i));
                }
                filas.add(fila);
            }
        }
        return filas;
    }
}
