package com.misgastos.diagnostico;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.util.Locale;

/**
 * Un .zip para enviar a soporte (DEC-025): la ficha del equipo y los registros de los últimos días.
 *
 * Solo entra lo que hay en la carpeta de logs con extensión .log o .log.gz; nunca la base de datos,
 * respaldos ni la licencia. Los registros ya no llevan cédulas ni nombres de empleados (DEC-024).
 */
public final class PaqueteDiagnostico {

    public static final int DIAS = 7;

    private PaqueteDiagnostico() {
    }

    /** Lo que quedó dentro del paquete. */
    public record Resultado(int archivos, long bytes) {
    }

    public static Resultado generar(Path destino, Path carpetaLogs, String ficha) throws IOException {
        List<Path> registros = registrosRecientes(carpetaLogs, Instant.now().minus(DIAS, ChronoUnit.DAYS), destino);
        Path temporal = destino.resolveSibling(destino.getFileName() + ".tmp");
        try {
            try (OutputStream salida = Files.newOutputStream(temporal);
                 ZipOutputStream zip = new ZipOutputStream(salida, StandardCharsets.UTF_8)) {
                agregar(zip, "LEEME.txt", leeme(registros.size()).getBytes(StandardCharsets.UTF_8));
                agregar(zip, "ficha-equipo.txt", ficha.getBytes(StandardCharsets.UTF_8));
                for (Path p : registros) {
                    zip.putNextEntry(new ZipEntry("logs/" + p.getFileName()));
                    // El archivo activo se está escribiendo: se copia lo que tenga en este momento
                    Files.copy(p, zip);
                    zip.closeEntry();
                }
            }
            Files.move(temporal, destino, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temporal);
        }
        return new Resultado(registros.size(), Files.size(destino));
    }

    /** Registros de la carpeta modificados desde {@code desde}, del más nuevo al más viejo. */
    static List<Path> registrosRecientes(Path carpeta, Instant desde, Path excluir) throws IOException {
        List<Path> lista = new ArrayList<>();
        if (!Files.isDirectory(carpeta)) {
            return lista;
        }
        try (Stream<Path> s = Files.list(carpeta)) {
            s.filter(Files::isRegularFile)
             .filter(p -> esRegistro(p.getFileName().toString()))
             .filter(p -> excluir == null || !p.toAbsolutePath().equals(excluir.toAbsolutePath()))
             .filter(p -> modificado(p).toInstant().isAfter(desde))
             .sorted(Comparator.comparing(PaqueteDiagnostico::modificado).reversed())
             .forEach(lista::add);
        }
        return lista;
    }

    static boolean esRegistro(String nombre) {
        String n = nombre.toLowerCase(Locale.ROOT);
        return n.endsWith(".log") || n.endsWith(".log.gz");
    }

    private static FileTime modificado(Path p) {
        try {
            return Files.getLastModifiedTime(p);
        } catch (IOException e) {
            return FileTime.fromMillis(0);
        }
    }

    private static void agregar(ZipOutputStream zip, String nombre, byte[] contenido) throws IOException {
        zip.putNextEntry(new ZipEntry(nombre));
        zip.write(contenido);
        zip.closeEntry();
    }

    private static String leeme(int archivos) {
        return "Paquete de diagnóstico de ExpenseFlow\r\n"
                + "Generado: " + LocalDateTime.now().withNano(0).toString().replace('T', ' ') + "\r\n\r\n"
                + "ficha-equipo.txt  Versión del programa, Java, Windows, pantalla y base de datos (solo tamaño).\r\n"
                + "logs/             " + archivos + " archivo(s) de registro de los últimos " + DIAS + " días.\r\n\r\n"
                + "No incluye la base de datos, respaldos ni la licencia.\r\n"
                + "Los archivos .gz se abren con el Explorador de Windows o con 7-Zip.\r\n";
    }
}
