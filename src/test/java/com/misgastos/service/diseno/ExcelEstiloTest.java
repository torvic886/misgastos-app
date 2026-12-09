package com.misgastos.service.diseno;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** DT-022 / TASK-026: el libro se guarda bien y un destino inválido no deja el archivo bloqueado. */
class ExcelEstiloTest {

    @TempDir
    Path carpeta;

    @Test
    void guardaUnLibroLegible() throws IOException {
        Path destino = carpeta.resolve("prueba.xlsx");
        ExcelEstilo estilos = new ExcelEstilo();
        estilos.libro().createSheet("Hoja").createRow(0).createCell(0).setCellValue("dato sintético");

        estilos.guardar(destino.toString());

        try (InputStream in = Files.newInputStream(destino); XSSFWorkbook leido = new XSSFWorkbook(in)) {
            assertEquals("dato sintético", leido.getSheet("Hoja").getRow(0).getCell(0).getStringCellValue());
        }
    }

    @Test
    void unDestinoInvalidoFallaYElReintentoFunciona() throws IOException {
        Path destinoInvalido = Files.createDirectory(carpeta.resolve("es-una-carpeta.xlsx"));
        ExcelEstilo fallido = new ExcelEstilo();
        fallido.libro().createSheet("Hoja");

        assertThrows(IOException.class, () -> fallido.guardar(destinoInvalido.toString()));

        Path destino = carpeta.resolve("reintento.xlsx");
        ExcelEstilo reintento = new ExcelEstilo();
        reintento.libro().createSheet("Hoja");
        reintento.guardar(destino.toString());
        Files.delete(destino); // si quedara bloqueado, Windows impediría borrarlo
    }
}
