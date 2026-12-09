package com.misgastos.service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.Connection;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.stream.Stream;
import javax.sql.DataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * Copia de seguridad de la base justo antes de guardar un cambio en una quincena que ya terminó
 * (DEC-022). Va a MisGastos\respaldos con su propio prefijo, para restaurarla desde Respaldo →
 * Importar si el cambio fue un error. Se conservan las últimas {@value #COPIAS_A_CONSERVAR}.
 */
@Service
public class CopiaAntesDeCambioService {

    private static final Logger log = LoggerFactory.getLogger(CopiaAntesDeCambioService.class);

    static final String PREFIJO = "antes-de-cambiar-quincena_";
    static final int COPIAS_A_CONSERVAR = 10;
    private static final DateTimeFormatter MARCA = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss");

    private final DataSource dataSource;
    private final Path carpeta;

    @Autowired
    public CopiaAntesDeCambioService(DataSource dataSource) {
        this(dataSource, Paths.get(System.getProperty("user.home"), "MisGastos", "respaldos"));
    }

    /** Para pruebas: carpeta temporal. */
    CopiaAntesDeCambioService(DataSource dataSource, Path carpeta) {
        this.dataSource = dataSource;
        this.carpeta = carpeta;
    }

    /**
     * Crea y verifica la copia con el programa abierto (VACUUM INTO, igual que la copia manual de
     * Respaldo). Devuelve el archivo creado; lanza la excepción si no se pudo.
     */
    public Path crear() throws Exception {
        Files.createDirectories(carpeta);
        Path destino = carpeta.resolve(PREFIJO + LocalDateTime.now().format(MARCA) + ".db");
        int n = 2;
        while (Files.exists(destino)) { // dos cambios en el mismo segundo
            destino = carpeta.resolve(PREFIJO + LocalDateTime.now().format(MARCA) + "_" + n++ + ".db");
        }
        try (Connection c = dataSource.getConnection()) {
            CopiaBaseDatos.copiar(c, destino);
        }
        log.info("Copia previa al cambio de una quincena terminada: {}", destino.getFileName());
        try {
            limpiarAntiguas();
        } catch (Exception e) {
            // La copia ya existe: si la limpieza falla, no cambia el resultado
            log.warn("No se pudieron borrar las copias previas antiguas ({})", e.getClass().getSimpleName());
        }
        return destino;
    }

    private void limpiarAntiguas() throws IOException {
        List<Path> copias;
        try (Stream<Path> archivos = Files.list(carpeta)) {
            // El nombre lleva la fecha y la hora: ordenar por nombre es ordenar por antigüedad
            copias = archivos.filter(p -> {
                String nombre = p.getFileName().toString();
                return nombre.startsWith(PREFIJO) && nombre.endsWith(".db");
            }).sorted().toList();
        }
        for (int i = 0; i < copias.size() - COPIAS_A_CONSERVAR; i++) {
            Files.deleteIfExists(copias.get(i));
        }
    }
}
