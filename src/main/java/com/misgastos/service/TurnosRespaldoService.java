package com.misgastos.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import javax.sql.DataSource;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.sql.Connection;
import java.sql.Statement;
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
        try (Connection c = dataSource.getConnection(); Statement st = c.createStatement()) {
            st.execute("VACUUM INTO '" + db.toString().replace("'", "''") + "'");
        } catch (Exception e) {
            log.warn("VACUUM INTO no disponible, se copia el archivo: {}", e.getMessage());
            Files.copy(home.resolve("misgastos.db"), db, StandardCopyOption.REPLACE_EXISTING);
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