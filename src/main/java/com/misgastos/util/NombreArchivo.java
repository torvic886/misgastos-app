package com.misgastos.util;

import java.io.File;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.TextStyle;
import java.util.Locale;
import java.util.prefs.Preferences;
import javafx.stage.FileChooser;
import javafx.stage.Window;
import lombok.extern.slf4j.Slf4j;

/**
 * Nombres de archivo de las exportaciones (DEC-023): «Tipo - período - filtro.ext», sin emojis
 * ni caracteres que Windows no acepta, y el selector de archivo común, que recuerda la última
 * carpeta usada y no propone un nombre que ya existe.
 *
 * Ejemplos: «Consolidado por cliente - noviembre 2026.xlsx»,
 * «Informe por categoría - Cafetería - 2026-11-01 a 2026-11-15.pdf».
 */
@Slf4j
public final class NombreArchivo {

    private static final Locale ES = new Locale("es");
    private static final int LARGO_MAXIMO = 120;
    private static final String CLAVE_CARPETA = "carpetaExportaciones";

    private NombreArchivo() {
    }

    // ==================== NOMBRE ====================

    /** Une las partes con " - ", sin las vacías, limpias y sin pasar de 120 caracteres. */
    public static String armar(String... partes) {
        StringBuilder sb = new StringBuilder();
        for (String parte : partes) {
            String limpia = limpiar(parte);
            if (limpia.isEmpty()) {
                continue;
            }
            if (sb.length() > 0) {
                sb.append(" - ");
            }
            sb.append(limpia);
        }
        String nombre = sb.length() == 0 ? "Exportación" : sb.toString();
        return nombre.length() > LARGO_MAXIMO ? nombre.substring(0, LARGO_MAXIMO).trim() : nombre;
    }

    /**
     * Deja letras (con tildes), números, espacios y - _ . , ( ) & + ' ; quita emojis y
     * caracteres que Windows no permite (/ \ : * ? " &lt; &gt; |) y junta los espacios.
     */
    public static String limpiar(String texto) {
        if (texto == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        texto.codePoints().forEach(cp -> {
            if (Character.isLetterOrDigit(cp) || " -_.,()&+'".indexOf(cp) >= 0) {
                sb.appendCodePoint(cp);
            } else if (cp == '/' || cp == '\\' || cp == ':' || cp == '|') {
                sb.append('-');
            } else {
                sb.append(' ');
            }
        });
        String limpio = sb.toString().replaceAll("\\s+", " ").trim();
        // Windows no acepta nombres que terminan en punto
        while (limpio.endsWith(".")) {
            limpio = limpio.substring(0, limpio.length() - 1).trim();
        }
        return limpio;
    }

    /**
     * Período legible:
     * mes completo «noviembre 2026», año completo «2026», varios meses completos
     * «octubre a diciembre 2026», un día «2026-11-01» y cualquier otro rango
     * «2026-11-01 a 2026-11-15» (así se ordenan bien en la carpeta).
     */
    public static String periodo(LocalDate inicio, LocalDate fin) {
        if (inicio == null && fin == null) {
            return "";
        }
        if (inicio == null || fin == null || inicio.equals(fin)) {
            return String.valueOf(inicio != null ? inicio : fin);
        }
        boolean desdePrimero = inicio.getDayOfMonth() == 1;
        boolean hastaUltimo = fin.equals(YearMonth.from(fin).atEndOfMonth());
        if (desdePrimero && hastaUltimo) {
            YearMonth mesInicio = YearMonth.from(inicio);
            YearMonth mesFin = YearMonth.from(fin);
            if (mesInicio.equals(mesFin)) {
                return mes(mesInicio) + " " + mesInicio.getYear();
            }
            if (mesInicio.getMonthValue() == 1 && mesFin.getMonthValue() == 12
                    && mesInicio.getYear() == mesFin.getYear()) {
                return String.valueOf(mesInicio.getYear());
            }
            if (mesInicio.getYear() == mesFin.getYear()) {
                return mes(mesInicio) + " a " + mes(mesFin) + " " + mesFin.getYear();
            }
            return mes(mesInicio) + " " + mesInicio.getYear() + " a " + mes(mesFin) + " " + mesFin.getYear();
        }
        return inicio + " a " + fin;
    }

    /** «noviembre 2026» */
    public static String mesAnio(YearMonth mes) {
        return mes(mes) + " " + mes.getYear();
    }

    private static String mes(YearMonth mes) {
        return mes.getMonth().getDisplayName(TextStyle.FULL, ES);
    }

    // ==================== SELECTOR ====================

    /**
     * Abre «Guardar como» con el nombre propuesto, en la última carpeta usada (o el Escritorio).
     * Si ya hay un archivo con ese nombre propone «nombre (2)». Devuelve null si se cancela.
     */
    public static File elegir(Window ventana, String titulo, String nombre, String extension) {
        FileChooser selector = new FileChooser();
        selector.setTitle(titulo);
        File carpeta = carpetaInicial();
        if (carpeta != null) {
            selector.setInitialDirectory(carpeta);
        }
        selector.setInitialFileName(nombreLibre(carpeta, nombre, extension));
        String descripcion = "xlsx".equalsIgnoreCase(extension) ? "Libro de Excel (*.xlsx)"
                : ("pdf".equalsIgnoreCase(extension) ? "Documento PDF (*.pdf)" : "*." + extension);
        selector.getExtensionFilters().add(new FileChooser.ExtensionFilter(descripcion, "*." + extension));

        File elegido = selector.showSaveDialog(ventana);
        if (elegido != null && !elegido.getName().toLowerCase().endsWith("." + extension.toLowerCase())) {
            elegido = new File(elegido.getParentFile(), elegido.getName() + "." + extension);
        }
        if (elegido != null && elegido.getParentFile() != null) {
            recordarCarpeta(elegido.getParentFile());
        }
        return elegido;
    }

    /** «nombre.ext» o, si ya existe en la carpeta, «nombre (2).ext», «nombre (3).ext»... */
    static String nombreLibre(File carpeta, String nombre, String extension) {
        String base = armar(nombre);
        String candidato = base + "." + extension;
        if (carpeta == null) {
            return candidato;
        }
        int n = 2;
        while (new File(carpeta, candidato).exists() && n < 100) {
            candidato = base + " (" + n++ + ")." + extension;
        }
        return candidato;
    }

    private static File carpetaInicial() {
        try {
            String guardada = Preferences.userNodeForPackage(NombreArchivo.class).get(CLAVE_CARPETA, null);
            if (guardada != null && new File(guardada).isDirectory()) {
                return new File(guardada);
            }
        } catch (Exception e) {
            log.debug("No se pudo leer la última carpeta de exportación", e);
        }
        File escritorio = new File(System.getProperty("user.home"), "Desktop");
        if (escritorio.isDirectory()) {
            return escritorio;
        }
        File casa = new File(System.getProperty("user.home"));
        return casa.isDirectory() ? casa : null;
    }

    /**
     * Carpeta recordada para un uso concreto (por ejemplo los recibos); si no hay o ya no existe, la
     * última carpeta de exportación o el Escritorio.
     */
    public static File carpetaRecordada(String clave) {
        try {
            String guardada = Preferences.userNodeForPackage(NombreArchivo.class).get(clave, null);
            if (guardada != null && new File(guardada).isDirectory()) {
                return new File(guardada);
            }
        } catch (Exception e) {
            log.debug("No se pudo leer la carpeta recordada {}", clave, e);
        }
        return carpetaInicial();
    }

    /** Recuerda la carpeta para ese uso (y como última carpeta de exportación). */
    public static void recordarCarpeta(String clave, File carpeta) {
        if (carpeta == null) {
            return;
        }
        try {
            Preferences.userNodeForPackage(NombreArchivo.class).put(clave, carpeta.getAbsolutePath());
        } catch (Exception e) {
            log.debug("No se pudo recordar la carpeta {}", clave, e);
        }
        recordarCarpeta(carpeta);
    }

    /** «Escritorio», «Documentos», «Descargas» o el nombre de la carpeta. */
    public static String nombreCarpeta(File carpeta) {
        String nombre = carpeta.getName();
        if ("Desktop".equalsIgnoreCase(nombre) || "Escritorio".equalsIgnoreCase(nombre)) {
            return "Escritorio";
        }
        if ("Documents".equalsIgnoreCase(nombre)) {
            return "Documentos";
        }
        if ("Downloads".equalsIgnoreCase(nombre)) {
            return "Descargas";
        }
        return nombre.isEmpty() ? carpeta.getAbsolutePath() : nombre;
    }

    private static void recordarCarpeta(File carpeta) {
        try {
            Preferences.userNodeForPackage(NombreArchivo.class).put(CLAVE_CARPETA, carpeta.getAbsolutePath());
        } catch (Exception e) {
            log.debug("No se pudo recordar la carpeta de exportación", e);
        }
    }
}
