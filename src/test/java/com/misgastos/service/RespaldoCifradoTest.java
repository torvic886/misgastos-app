package com.misgastos.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.io.IOException;

/** Respaldo cifrado (DEC-028) con una base SQLite sintética en una carpeta temporal. */
class RespaldoCifradoTest {

    private static final String MARCADOR = "Gasto sintético MARCADOR-7731";

    @TempDir
    Path tmp;

    @Test
    void idaYVueltaDevuelveLaMismaBaseYElArchivoNoSeLeeSinLaClave() throws Exception {
        Path base = baseSintetica();
        Path respaldo = tmp.resolve("Respaldo ExpenseFlow - 2026-12-10.mgbak");
        RespaldoCifrado.cifrar(base, respaldo, "TIGRE-NUBE-PIEDRA-RIO-4821".toCharArray());

        assertThat(RespaldoCifrado.esCifrado(respaldo)).isTrue();
        assertThat(RespaldoCifrado.esCifrado(base)).isFalse();
        String crudo = new String(Files.readAllBytes(respaldo), StandardCharsets.ISO_8859_1);
        assertThat(crudo).doesNotContain("MARCADOR-7731").doesNotContain("SQLite format");

        Path restaurada = tmp.resolve("restaurada.db");
        RespaldoCifrado.descifrar(respaldo, restaurada, "TIGRE-NUBE-PIEDRA-RIO-4821".toCharArray());
        assertThat(Files.readAllBytes(restaurada)).isEqualTo(Files.readAllBytes(base));
        assertThat(leerMarcador(restaurada)).isEqualTo(MARCADOR);
        assertThat(Files.exists(tmp.resolve(respaldo.getFileName() + ".tmp"))).isFalse();
    }

    @Test
    void contrasenaIncorrectaOArchivoAlteradoNoAbren() throws Exception {
        Path respaldo = tmp.resolve("r.mgbak");
        RespaldoCifrado.cifrar(baseSintetica(), respaldo, "clave-correcta".toCharArray());

        assertThatThrownBy(() -> RespaldoCifrado.descifrar(respaldo, tmp.resolve("x.db"), "clave-incorrecta".toCharArray()))
            .isInstanceOf(RespaldoCifrado.ClaveIncorrecta.class);

        byte[] b = Files.readAllBytes(respaldo);
        b[b.length - 40] ^= 1;   // un solo bit cambiado en los datos
        Path alterado = tmp.resolve("alterado.mgbak");
        Files.write(alterado, b);
        assertThatThrownBy(() -> RespaldoCifrado.descifrar(alterado, tmp.resolve("y.db"), "clave-correcta".toCharArray()))
            .isInstanceOf(RespaldoCifrado.ClaveIncorrecta.class);

        byte[] c = Files.readAllBytes(respaldo);
        c[8] ^= 1;               // cabecera alterada (iteraciones)
        Path cabecera = tmp.resolve("cabecera.mgbak");
        Files.write(cabecera, c);
        assertThatThrownBy(() -> RespaldoCifrado.descifrar(cabecera, tmp.resolve("z.db"), "clave-correcta".toCharArray()))
            .isInstanceOfAny(RespaldoCifrado.ClaveIncorrecta.class, IOException.class);
    }

    @Test
    void unaBaseNormalNoSeTomaPorRespaldoCifrado() throws Exception {
        assertThatThrownBy(() -> RespaldoCifrado.descifrar(baseSintetica(), tmp.resolve("w.db"), "cualquier-clave".toCharArray()))
            .isInstanceOf(IOException.class).hasMessageContaining("no es un respaldo cifrado");
    }

    @Test
    void contrasenaCortaNoSeAcepta() {
        assertThatThrownBy(() -> RespaldoCifrado.cifrar(tmp.resolve("a.db"), tmp.resolve("a.mgbak"), "corta".toCharArray()))
            .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("al menos 8");
    }

    @Test
    void laContrasenaPropuestaEsLegibleYVaria() {
        Set<String> vistas = new HashSet<>();
        for (int i = 0; i < 50; i++) {
            String c = RespaldoCifrado.proponerClave();
            assertThat(c).matches("[A-Z]+-[A-Z]+-[A-Z]+-[A-Z]+-\\d{4}");
            for (String palabra : c.substring(0, c.lastIndexOf('-')).split("-")) {
                assertThat(RespaldoCifrado.PALABRAS).contains(palabra);
            }
            vistas.add(c);
        }
        assertThat(vistas).hasSizeGreaterThan(45);
        assertThat(new HashSet<>(RespaldoCifrado.PALABRAS)).hasSize(256);
    }

    // ==================== AUXILIARES ====================

    private Path baseSintetica() throws Exception {
        Path base = tmp.resolve("base-" + System.nanoTime() + ".db");
        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + base);
             Statement st = c.createStatement()) {
            st.execute("CREATE TABLE gastos (id INTEGER PRIMARY KEY, detalle TEXT)");
            st.execute("INSERT INTO gastos (detalle) VALUES ('" + MARCADOR + "')");
            for (int i = 0; i < 200; i++) {
                st.execute("INSERT INTO gastos (detalle) VALUES ('fila sintética " + i + "')");
            }
        }
        return base;
    }

    private static String leerMarcador(Path base) throws Exception {
        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + base);
             Statement st = c.createStatement();
             ResultSet rs = st.executeQuery("SELECT detalle FROM gastos WHERE id = 1")) {
            return rs.next() ? rs.getString(1) : null;
        }
    }
}
