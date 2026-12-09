package com.misgastos;

import jakarta.persistence.Entity;
import org.hibernate.boot.Metadata;
import org.hibernate.boot.MetadataSources;
import org.hibernate.boot.registry.StandardServiceRegistry;
import org.hibernate.boot.registry.StandardServiceRegistryBuilder;
import org.hibernate.mapping.Column;
import org.hibernate.mapping.Table;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.type.filter.AnnotationTypeFilter;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * DEC-008 paso 2: una instalación limpia (plantilla + migraciones V2..Vn, sin Hibernate)
 * debe tener todas las tablas y columnas que esperan las clases @Entity.
 * Si falla, el mensaje dice qué falta y hace falta una migración nueva.
 * Usa una copia de la plantilla en una carpeta temporal.
 */
class EsquemaMigracionesTest {

    @TempDir
    Path carpeta;

    @Test
    void lasMigracionesCreanTodoLoQueEsperanLasEntidades() throws Exception {
        Path db = carpeta.resolve("misgastos.db");
        try (InputStream plantilla = getClass().getResourceAsStream("/plantilla/misgastos.db")) {
            assertThat(plantilla).as("plantilla incluida").isNotNull();
            Files.copy(plantilla, db);
        }

        MigracionesBase.aplicar(db);

        List<String> faltantes = new ArrayList<>();
        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + db.toString().replace('\\', '/'))) {
            for (Table tabla : tablasEsperadas()) {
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
        }

        assertThat(faltantes)
                .as("Falta en las migraciones (lo crearía Hibernate con ddl-auto=update)")
                .isEmpty();
    }

    /**
     * Instalación existente: Hibernate ya había creado las columnas de V18. Aplicar V18 no debe
     * fallar ni tocar los datos (el migrador omite la columna duplicada).
     */
    @Test
    void v18SobreUnaBaseQueYaTieneLasColumnasNoFallaNiTocaDatos() throws Exception {
        Path db = carpeta.resolve("existente.db");
        try (InputStream plantilla = getClass().getResourceAsStream("/plantilla/misgastos.db")) {
            Files.copy(plantilla, db);
        }
        String url = "jdbc:sqlite:" + db;
        MigracionesBase.aplicar(db);

        // Se simula una base en V17 (con las columnas ya creadas por Hibernate) y un dato sintético
        try (Connection c = DriverManager.getConnection(url)) {
            c.createStatement().execute("DELETE FROM schema_migraciones WHERE version >= 18");
            c.createStatement().execute("INSERT INTO clientes (cedula, nombre, telefono, etiqueta) "
                    + "VALUES ('0000000001', 'Cliente sintético', '3000000000', 'Tipo 1')");
        }

        MigracionesBase.aplicar(db);

        try (Connection c = DriverManager.getConnection(url);
             ResultSet rs = c.createStatement().executeQuery(
                     "SELECT telefono, etiqueta, (SELECT MAX(version) FROM schema_migraciones) FROM clientes")) {
            assertThat(rs.next()).isTrue();
            assertThat(rs.getString(1)).isEqualTo("3000000000");
            assertThat(rs.getString(2)).isEqualTo("Tipo 1");
            assertThat(rs.getInt(3)).isEqualTo(MigracionesBase.ultimaVersion());
        }
    }

    /** Tablas y columnas que Hibernate deriva de las entidades, con los mismos nombres que usa Spring Boot. */
    private static List<Table> tablasEsperadas() throws Exception {
        StandardServiceRegistry registro = new StandardServiceRegistryBuilder()
                .applySetting("hibernate.dialect", "org.hibernate.community.dialect.SQLiteDialect")
                .applySetting("hibernate.boot.allow_jdbc_metadata_access", "false")
                .applySetting("hibernate.physical_naming_strategy",
                        "org.hibernate.boot.model.naming.CamelCaseToUnderscoresNamingStrategy")
                .applySetting("hibernate.implicit_naming_strategy",
                        "org.springframework.boot.hibernate.SpringImplicitNamingStrategy")
                .build();
        try {
            MetadataSources fuentes = new MetadataSources(registro);
            ClassPathScanningCandidateComponentProvider escaner = new ClassPathScanningCandidateComponentProvider(false);
            escaner.addIncludeFilter(new AnnotationTypeFilter(Entity.class));
            for (BeanDefinition bd : escaner.findCandidateComponents("com.misgastos")) {
                fuentes.addAnnotatedClass(Class.forName(bd.getBeanClassName()));
            }
            Metadata metadata = fuentes.buildMetadata();
            List<Table> tablas = new ArrayList<>();
            for (Table t : metadata.collectTableMappings()) {
                if (t.isPhysicalTable()) {
                    tablas.add(t);
                }
            }
            assertThat(tablas).as("entidades encontradas").isNotEmpty();
            return tablas;
        } finally {
            StandardServiceRegistryBuilder.destroy(registro);
        }
    }

    private static Set<String> columnasDe(Connection c, String tabla) throws Exception {
        Set<String> columnas = new HashSet<>();
        try (ResultSet rs = c.createStatement().executeQuery("PRAGMA table_info(\"" + tabla + "\")")) {
            while (rs.next()) {
                columnas.add(rs.getString("name").toLowerCase(Locale.ROOT));
            }
        }
        return columnas;
    }
}
