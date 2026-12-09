package com.misgastos.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import javax.sql.DataSource;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.Connection;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;

/**
 * Copia de seguridad previa a importar turnos: la base (.db) y el mes actual en Excel (para deshacer
 * reimportando ese archivo). Si algo falla lanza excepción y el que llama no debe aplicar nada.
 */
@Service
public class TurnosRespaldoService {

    private static final Logger log = LoggerFactory.getLogger(TurnosRespaldoService.class);
    private static final DateTimeFormatter SELLO = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss");

    /** excel es null si el mes no tenía turnos guardados. */
    public record Copia(Path base, Path excel) {
    }

    @Autowired
    private DataSource dataSource;
    @Autowired
    private TurnosExportService turnosExportService;

    public Copia crear(YearMonth mes) throws Exception {
        Path home = Paths.get(System.getProperty("user.home"), "MisGastos");
        Path carpeta = home.resolve("respaldos");
        Files.createDirectories(carpeta);
        String sello = LocalDateTime.now().format(SELLO);

        Path db = carpeta.resolve("antes-importar-turnos_" + sello + ".db");
        // DEC-009: copia hecha por SQLite y verificada. Si falla, se lanza la excepción y la
        // importación no se aplica; ya no se copia el archivo directamente con el programa abierto.
        try (Connection c = dataSource.getConnection()) {
            CopiaBaseDatos.copiar(c, db);
        }
        log.debug("Copia de la base previa a importar turnos: {}", db);

        Path xlsx = null;
        TurnosExportService.Tabla tabla = turnosExportService.tabla(mes);
        if (!tabla.vacia()) {
            xlsx = carpeta.resolve("turnos_" + mes + "_antes-de-importar_" + sello + ".xlsx");
            turnosExportService.guardar(tabla, xlsx.toFile());
            log.debug("Excel previo a importar turnos: {}", xlsx);
        }
        log.info("Respaldo previo a importar turnos listo");
        return new Copia(db, xlsx);
    }
}