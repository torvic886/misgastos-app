package com.misgastos.diagnostico;

import static org.assertj.core.api.Assertions.assertThat;

import com.misgastos.MigracionesBase;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Revisión de la base (DEC-008 pasos 3a y 4) sobre copias de la plantilla en una carpeta temporal,
 * con datos sintéticos. Solo informa: se comprueba también que no cambia nada.
 */
class RevisionBaseTest {

    @TempDir
    Path carpeta;

    @Test
    void instalacionLimpiaNoTieneFaltantesNiHuerfanos() throws Exception {
        Path db = instalacionLimpia("limpia.db");
        RevisionBase.Informe informe = RevisionBase.revisar(db);
        assertThat(informe.faltantes()).isEmpty();
        assertThat(informe.huerfanos()).isEmpty();
    }

    @Test
    void informaLaColumnaQueFaltaSinAgregarla() throws Exception {
        Path db = instalacionLimpia("sin-columna.db");
        ejecutar(db, "ALTER TABLE clientes DROP COLUMN etiqueta");

        RevisionBase.Informe informe = RevisionBase.revisar(db);

        assertThat(informe.faltantes()).contains("columna clientes.etiqueta");
        assertThat(informe.esquemaCoincide()).isFalse();
        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + db)) {
            assertThat(RevisionBase.columnasDe(c, "clientes")).doesNotContain("etiqueta");   // no la creó
        }
    }

    @Test
    void cuentaHuerfanosSinBorrarlos() throws Exception {
        Path db = instalacionLimpia("huerfanos.db");
        // Turnos y descansos de un empleado que no existe (sin llaves activas, como en bases viejas)
        ejecutar(db, "INSERT INTO turno (id, nombre, etiqueta, hora_inicio, hora_fin, cupos, orden, activo) "
                + "VALUES (900, 'Turno sintético', 'S', '08:00', '16:00', 2, 9, 1)");
        ejecutar(db, "INSERT INTO programacion (fecha, empleado_id, turno_id, posicion, hora_entrada, hora_salida) "
                + "VALUES ('2026-12-07', 9999, 900, 1, '08:00', '16:00')");
        ejecutar(db, "INSERT INTO programacion (fecha, empleado_id, turno_id, posicion, hora_entrada, hora_salida) "
                + "VALUES ('2026-12-08', 9999, 900, 1, '08:00', '16:00')");

        RevisionBase.Informe informe = RevisionBase.revisar(db);

        assertThat(informe.huerfanos()).containsEntry("programacion.empleado_id → empleado", 2);
        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + db);
             var rs = c.createStatement().executeQuery("SELECT COUNT(*) FROM programacion")) {
            assertThat(rs.getInt(1)).isEqualTo(2);   // no borró nada
        }
    }

    @Test
    void laRevisionDeArranqueBorraSuCopiaTemporal() throws Exception {
        Path db = instalacionLimpia("misgastos.db");
        RevisionBase.tomarFoto(db);
        Path copia = carpeta.resolve(RevisionBase.FOTO);
        assertThat(copia).exists();

        RevisionBase.revisarEnSegundoPlano();

        for (int i = 0; i < 100 && Files.exists(copia); i++) {
            Thread.sleep(100);
        }
        assertThat(copia).doesNotExist();
        assertThat(db).exists();   // la base no se toca
    }

    // ==================== AUXILIARES ====================

    private Path instalacionLimpia(String nombre) throws Exception {
        Path db = carpeta.resolve(nombre);
        try (InputStream plantilla = getClass().getResourceAsStream("/plantilla/misgastos.db")) {
            Files.copy(plantilla, db);
        }
        MigracionesBase.aplicar(db);
        return db;
    }

    /** Escribe sin llaves foráneas activas, como pudieron quedar datos viejos. */
    private static void ejecutar(Path db, String sql) throws Exception {
        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + db); Statement st = c.createStatement()) {
            st.execute("PRAGMA foreign_keys = OFF");
            st.execute(sql);
        }
    }
}
