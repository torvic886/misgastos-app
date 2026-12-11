package com.misgastos.diagnostico;

import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import javax.sql.DataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import javafx.stage.Screen;

/**
 * Ficha del equipo: con qué versión, Java, Windows y pantalla está corriendo el programa.
 * Se escribe una vez en el registro al arrancar y va en el paquete de diagnóstico (DEC-025).
 *
 * No lleva rutas completas, nombre del equipo ni del usuario de Windows: solo datos técnicos.
 */
public final class FichaEquipo {

    private static final Logger log = LoggerFactory.getLogger(FichaEquipo.class);

    /** Base de datos: misma ruta relativa que spring.datasource.url. */
    private static final Path BASE = Paths.get("misgastos.db");

    private static volatile String tiempoArranque = "—";

    private FichaEquipo() {
    }

    /**
     * Al terminar de abrir el login: guarda cuánto tardó el arranque y escribe la ficha en una línea.
     *
     * @param pantalla lo que devuelve {@link #pantalla()}, leído en el hilo de JavaFX
     */
    public static void registrarArranque(DataSource datos, String pantalla) {
        long ms = ManagementFactory.getRuntimeMXBean().getUptime();
        tiempoArranque = String.format(Locale.ROOT, "%.1f s", ms / 1000.0).replace('.', ',');
        StringBuilder linea = new StringBuilder();
        datos(datos, pantalla).forEach((clave, valor) -> {
            if (linea.length() > 0) {
                linea.append(" · ");
            }
            linea.append(clave).append(": ").append(valor);
        });
        log.info("Ficha de arranque: {}", linea);
    }

    /** La ficha en varias líneas, para el paquete de diagnóstico. */
    public static String texto(DataSource datos, String pantalla) {
        StringBuilder sb = new StringBuilder();
        datos(datos, pantalla).forEach((clave, valor) -> sb.append(String.format("%-20s %s%n", clave + ":", valor)));
        return sb.toString();
    }

    /** «1920 x 1080 al 150 %». Llamar en el hilo de JavaFX. */
    public static String pantalla() {
        try {
            Screen s = Screen.getPrimary();
            return String.format(Locale.ROOT, "%.0f x %.0f al %.0f %%", s.getBounds().getWidth() * s.getOutputScaleX(),
                    s.getBounds().getHeight() * s.getOutputScaleY(), s.getOutputScaleX() * 100);
        } catch (Throwable e) {
            return "no disponible";
        }
    }

    static Map<String, String> datos(DataSource datos, String pantalla) {
        Runtime rt = Runtime.getRuntime();
        Map<String, String> d = new LinkedHashMap<>();
        d.put("Programa", "ExpenseFlow " + version());
        d.put("Java", System.getProperty("java.version") + " (" + System.getProperty("java.vendor") + ")");
        d.put("Sistema", System.getProperty("os.name") + " " + System.getProperty("os.version")
                + " " + System.getProperty("os.arch"));
        d.put("Pantalla", pantalla == null ? "no disponible" : pantalla);
        d.put("Memoria máxima", megas(rt.maxMemory()));
        d.put("Procesadores", String.valueOf(rt.availableProcessors()));
        d.put("Esquema", esquema(datos));
        d.put("Base de datos", tamanoBase());
        d.put("Espacio libre", espacioLibre());
        d.put("Arranque", tiempoArranque);
        return d;
    }

    /** jpackage pone la versión del instalador (instalador/version.txt) en esta propiedad. */
    static String version() {
        String v = System.getProperty("jpackage.app-version");
        return v == null || v.isBlank() ? "(desarrollo)" : v;
    }

    private static String esquema(DataSource datos) {
        if (datos == null) {
            return "no disponible";
        }
        try (Connection c = datos.getConnection();
             Statement st = c.createStatement();
             ResultSet rs = st.executeQuery("SELECT COALESCE(MAX(version), 0) FROM schema_migraciones")) {
            return rs.next() ? "V" + rs.getInt(1) : "sin migraciones";
        } catch (Exception e) {
            log.debug("No se pudo leer la versión del esquema", e);
            return "no disponible";
        }
    }

    private static String tamanoBase() {
        try {
            return Files.exists(BASE) ? megas(Files.size(BASE)) : "no encontrada";
        } catch (Exception e) {
            return "no disponible";
        }
    }

    private static String espacioLibre() {
        try {
            return megas(Files.getFileStore(BASE.toAbsolutePath().getParent()).getUsableSpace());
        } catch (Exception e) {
            return "no disponible";
        }
    }

    static String megas(long bytes) {
        double mb = bytes / (1024.0 * 1024.0);
        return mb >= 1024
                ? String.format(Locale.ROOT, "%.1f GB", mb / 1024).replace('.', ',')
                : String.format(Locale.ROOT, "%.1f MB", mb).replace('.', ',');
    }
}
