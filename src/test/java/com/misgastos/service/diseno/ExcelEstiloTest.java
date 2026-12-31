package com.misgastos.service.diseno;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

import com.misgastos.service.diseno.ExcelEstilo.Fmt;
import com.misgastos.service.diseno.ExcelEstilo.Rol;
import org.apache.poi.ss.usermodel.HorizontalAlignment;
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

    /** DEC-094: el tema cambia los colores, no los formatos. */
    @Test
    void elTemaVerdeSoloCambiaLosColores() {
        ExcelEstilo azul = new ExcelEstilo();
        ExcelEstilo verde = new ExcelEstilo(TemaPdf.VERDE);
        for (Rol rol : Rol.values()) {
            for (Fmt fmt : Fmt.values()) {
                assertEquals(azul.estilo(rol, false, fmt).getDataFormatString(),
                    verde.estilo(rol, false, fmt).getDataFormatString());
                assertEquals(azul.estilo(rol, false, fmt).getAlignment(), verde.estilo(rol, false, fmt).getAlignment());
            }
        }
        assertEquals("FF1A2236", azul.encabezado(HorizontalAlignment.LEFT).getFillForegroundXSSFColor().getARGBHex());
        assertEquals("FF1F6F54", verde.encabezado(HorizontalAlignment.LEFT).getFillForegroundXSSFColor().getARGBHex());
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
