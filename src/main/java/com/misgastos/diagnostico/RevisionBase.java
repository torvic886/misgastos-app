package com.misgastos.diagnostico;

import jakarta.persistence.Entity;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.hibernate.boot.Metadata;
import org.hibernate.boot.MetadataSources;
import org.hibernate.boot.registry.StandardServiceRegistry;
import org.hibernate.boot.registry.StandardServiceRegistryBuilder;
import org.hibernate.mapping.Column;
import org.hibernate.mapping.ForeignKey;
import org.hibernate.mapping.Table;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.type.filter.AnnotationTypeFilter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Revisión de la base al arrancar (DEC-008, pasos 3a y 4). Solo lee y solo informa: nunca cambia
 * el esquema ni borra datos.
 *
 * - Esquema (3a): qué tablas y columnas que espera el programa faltan en la base. Se revisa una
 *   copia tomada justo después de las migraciones y antes de que arranque Hibernate, porque
 *   {@code update} completa lo que falte y después ya no se vería. No se usa {@code ddl-auto=validate}
 *   de Hibernate: con SQLite rechaza hasta una instalación limpia (los id son «integer» y espera
 *   «bigint»), así que no sirve como criterio (ver DEC-008).
 * - Huérfanos (4): filas que apuntan a un registro que no existe, por cada relación de las entidades
 *   (aunque la tabla no declare la llave foránea) y por las llaves que sí declara la base.
 */
public final class RevisionBase {

    /** Copia temporal en la carpeta de datos; se borra al terminar la revisión. */
    public static final String FOTO = "revision-esquema.tmp";

    private RevisionBase() {
    }

    /** Lo que encontró la revisión. */
    public record Informe(List<String> faltantes, Map<String, Integer> huerfanos) {

        public boolean esquemaCoincide() {
            return faltantes.isEmpty();
        }
    }

    private static final Logger log = LoggerFactory.getLogger(RevisionBase.class);
    private static volatile Path foto;

    /** Copia la base recién migrada para revisarla después sin frenar el arranque. */
    public static void tomarFoto(Path db) {
        try {
            Path destino = db.resolveSibling(FOTO);
            Files.copy(db, destino, StandardCopyOption.REPLACE_EXISTING);
            foto = destino;
        } catch (Exception e) {
            log.warn("No se pudo copiar la base para revisarla; esta vez no hay revisión de esquema", e);
        }
    }

    /**
     * Revisa la copia en un hilo aparte (no frena la pantalla), escribe el resultado en el registro
     * y borra la copia. Las diferencias y los huérfanos quedan como WARN, visibles en Diagnóstico.
     */
    public static void revisarEnSegundoPlano() {
        Path copia = foto;
        foto = null;
        if (copia == null) {
            return;
        }
        Thread hilo = new Thread(() -> {
            try {
                registrar(revisar(copia));
            } catch (Exception e) {
                log.warn("No se pudo revisar la base al arrancar", e);
            } finally {
                try {
                    Files.deleteIfExists(copia);
                } catch (Exception e) {
                    log.debug("No se pudo borrar la copia de revisión", e);
                }
            }
        }, "revision-base");
        hilo.setDaemon(true);
        hilo.start();
    }

    /** Una línea INFO si todo está bien; una WARN por cada problema. Sin datos de las filas. */
    static void registrar(Informe informe) {
        if (informe.esquemaCoincide() && informe.huerfanos().isEmpty()) {
            log.info("Revisión de la base: el esquema coincide con el programa y no hay registros huérfanos");
            return;
        }
        if (!informe.esquemaCoincide()) {
            log.warn("Revisión de la base: {} diferencia(s) de esquema que hoy completa Hibernate: {}",
                    informe.faltantes().size(), String.join(", ", informe.faltantes()));
        } else {
            log.info("Revisión de la base: el esquema coincide con el programa");
        }
        informe.huerfanos().forEach((relacion, n) ->
                log.warn("Revisión de la base: {} registro(s) huérfano(s) en {} (no se borró nada)", n, relacion));
    }

    public static Informe revisar(Path db) throws Exception {
        String url = "jdbc:sqlite:" + db.toString().replace('\\', '/');
        List<Table> tablas = tablasEsperadas();
        try (Connection c = DriverManager.getConnection(url)) {
            return new Informe(faltantes(c, tablas), huerfanos(c, tablas));
        }
    }

    // ==================== ESQUEMA ESPERADO ====================

    /** Tablas y columnas que Hibernate deriva de las entidades, con los nombres que usa Spring Boot. */
    public static List<Table> tablasEsperadas() throws Exception {
        StandardServiceRegistry registro = new StandardServiceRegistryBuilder()
                .applySetting("hibernate.dialect", "org.hibernate.community.dialect.SQLiteDialect")
                .applySetting("hibernate.boot.allow_jdbc_metadata_access", "false")
                .applySetting("hibernate.physical_naming_strategy",
                        "org.hibernate.boot.model.naming.CamelCaseToUnderscoresNamingStrategy")
                .applySetting("hibernate.implicit_naming_strategy",
                        "org.springframework.boot.hibernate.SpringImplicitNamingStrategy")
                .build();
        try {
            return tablas(metadata(registro));
        } finally {
            StandardServiceRegistryBuilder.destroy(registro);
        }
    }

    private static Metadata metadata(StandardServiceRegistry registro) throws ClassNotFoundException {
        MetadataSources fuentes = new MetadataSources(registro);
        ClassPathScanningCandidateComponentProvider escaner = new ClassPathScanningCandidateComponentProvider(false);
        escaner.addIncludeFilter(new AnnotationTypeFilter(Entity.class));
        for (BeanDefinition bd : escaner.findCandidateComponents("com.misgastos")) {
            fuentes.addAnnotatedClass(Class.forName(bd.getBeanClassName()));
        }
        return fuentes.buildMetadata();
    }

    private static List<Table> tablas(Metadata metadata) {
        List<Table> tablas = new ArrayList<>();
        for (Table t : metadata.collectTableMappings()) {
            if (t.isPhysicalTable()) {
                tablas.add(t);
            }
        }
        return tablas;
    }

    static List<String> faltantes(Connection c, List<Table> tablas) throws Exception {
        List<String> faltantes = new ArrayList<>();
        for (Table tabla : tablas) {
            Set<String> columnas = columnasDe(c, tabla.getName());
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

    // ==================== HUÉRFANOS ====================

    /** «tabla.columna → tabla_padre» : filas cuyo valor no existe en la tabla padre. Solo cuenta. */
    static Map<String, Integer> huerfanos(Connection c, List<Table> tablas) throws Exception {
        Map<String, Integer> resultado = new LinkedHashMap<>();
        Set<String> revisadas = new HashSet<>();
        // 1. Relaciones de las entidades (cubre las tablas viejas que no declaran la llave)
        for (Table tabla : tablas) {
            for (ForeignKey fk : tabla.getForeignKeyCollection()) {
                if (fk.getColumnSpan() != 1 || fk.getReferencedTable() == null) {
                    continue;
                }
                String hija = tabla.getName();
                String columna = fk.getColumn(0).getName();
                Table padre = fk.getReferencedTable();
                List<Column> clave = fk.getReferencedColumns().isEmpty()
                        ? padre.getPrimaryKey() == null ? List.of() : padre.getPrimaryKey().getColumns()
                        : fk.getReferencedColumns();
                if (clave.size() != 1 || columnasDe(c, hija).isEmpty() || columnasDe(c, padre.getName()).isEmpty()
                        || !columnasDe(c, hija).contains(columna.toLowerCase(Locale.ROOT))) {
                    continue;
                }
                String llave = hija + "." + columna + " → " + padre.getName();
                revisadas.add(llave);
                int n = contar(c, "SELECT COUNT(*) FROM \"" + hija + "\" h WHERE h.\"" + columna + "\" IS NOT NULL "
                        + "AND NOT EXISTS (SELECT 1 FROM \"" + padre.getName() + "\" p WHERE p.\""
                        + clave.get(0).getName() + "\" = h.\"" + columna + "\")");
                if (n > 0) {
                    resultado.put(llave, n);
                }
            }
        }
        // 2. Llaves que declara la base y no están en las entidades
        Map<String, Integer> pragma = new LinkedHashMap<>();
        try (Statement st = c.createStatement(); ResultSet rs = st.executeQuery("PRAGMA foreign_key_check")) {
            while (rs.next()) {
                String hija = rs.getString(1);
                String padre = rs.getString(3);
                int idFk = rs.getInt(4);
                String columna = columnaDeLlave(c, hija, idFk);
                String llave = hija + "." + columna + " → " + padre;
                if (!revisadas.contains(llave)) {
                    pragma.merge(llave, 1, Integer::sum);
                }
            }
        }
        pragma.forEach(resultado::putIfAbsent);
        return resultado;
    }

    private static String columnaDeLlave(Connection c, String tabla, int id) throws Exception {
        try (Statement st = c.createStatement();
             ResultSet rs = st.executeQuery("PRAGMA foreign_key_list(\"" + tabla + "\")")) {
            while (rs.next()) {
                if (rs.getInt("id") == id) {
                    return rs.getString("from");
                }
            }
        }
        return "?";
    }

    private static int contar(Connection c, String sql) throws Exception {
        try (Statement st = c.createStatement(); ResultSet rs = st.executeQuery(sql)) {
            return rs.next() ? rs.getInt(1) : 0;
        }
    }

    static Set<String> columnasDe(Connection c, String tabla) throws Exception {
        Set<String> columnas = new HashSet<>();
        try (Statement st = c.createStatement();
             ResultSet rs = st.executeQuery("PRAGMA table_info(\"" + tabla + "\")")) {
            while (rs.next()) {
                columnas.add(rs.getString("name").toLowerCase(Locale.ROOT));
            }
        }
        return columnas;
    }
}
