package com.misgastos.service;

import com.misgastos.model.Lectura;
import com.misgastos.model.Maquina;
import com.misgastos.service.diseno.ExcelEstilo;
import com.misgastos.service.diseno.ExcelEstilo.Fmt;
import com.misgastos.service.diseno.ExcelEstilo.Rol;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.HorizontalAlignment;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFCellStyle;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.io.File;
import java.io.IOException;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Date;
import java.util.List;

/**
 * Exporta las máquinas a Excel: hoja "Activas" (primera, con los mismos títulos que lee
 * "Importar Excel", y la ficha de BI: marca, modelo, fabricante, fecha y valor de compra) y hoja "Bajas".
 * Solo lee; no cambia ningún dato.
 */
@Service
public class MaquinaExportService {

    private static final Logger log = LoggerFactory.getLogger(MaquinaExportService.class);

    private static final String[] COLUMNAS_ACTIVAS = {"Código", "Nombre", "Serial", "Juego", "Denominación",
            "Contador_In", "Contador_Out", "Prem(Jackpot)", "Fecha de alta",
            "Marca", "Modelo", "Fabricante", "Fecha de compra", "Valor de compra"};
    private static final int[] ANCHOS_ACTIVAS = {10, 22, 16, 28, 14, 18, 18, 16, 14, 18, 18, 22, 16, 18};

    private static final String[] COLUMNAS_BAJAS = {"Código", "Nombre", "Juego", "Denominación",
            "Fecha de baja", "Contador_In", "Contador_Out", "Prem(Jackpot)", "Motivo"};
    private static final int[] ANCHOS_BAJAS = {10, 22, 28, 14, 14, 18, 18, 16, 36};

    @Autowired
    private LecturaService lecturaService;

    public void exportar(List<Maquina> activas, List<Maquina> bajas, File archivo) throws IOException {
        log.debug("Exportando a Excel {} máquinas activas y {} de baja", activas.size(), bajas.size());
        ExcelEstilo estilo = new ExcelEstilo();

        // La hoja de activas va primero: "Importar Excel" solo lee la primera hoja
        Sheet hojaActivas = crearHoja(estilo, "Activas", COLUMNAS_ACTIVAS, ANCHOS_ACTIVAS);
        int fila = 1;
        for (Maquina m : activas) {
            Row r = hojaActivas.createRow(fila);
            boolean zebra = fila % 2 == 0;
            Lectura u = lecturaService.ultimaLectura(m.getId());
            numero(r, 0, (double) m.getCodigo(), estilo.estilo(Rol.DATO, zebra, Fmt.ID));
            texto(r, 1, m.getNombre(), estilo.estilo(Rol.DATO, zebra, Fmt.TEXTO));
            texto(r, 2, m.getSerial(), estilo.estilo(Rol.DATO, zebra, Fmt.TEXTO));
            texto(r, 3, m.getJuego(), estilo.estilo(Rol.DATO, zebra, Fmt.TEXTO));
            numero(r, 4, denominacion(m), estilo.estilo(Rol.DATO, zebra, Fmt.MONEDA));
            numero(r, 5, contador(u, 0), estilo.estilo(Rol.DATO, zebra, Fmt.MONEDA));
            numero(r, 6, contador(u, 1), estilo.estilo(Rol.DATO, zebra, Fmt.MONEDA));
            numero(r, 7, contador(u, 2), estilo.estilo(Rol.DATO, zebra, Fmt.MONEDA));
            fecha(r, 8, m.getFechaAlta(), estilo.estilo(Rol.DATO, zebra, Fmt.FECHA));
            // Ficha de BI (DEC-058): se puede llenar aquí y volver a importar
            texto(r, 9, m.getMarca(), estilo.estilo(Rol.DATO, zebra, Fmt.TEXTO));
            texto(r, 10, m.getModelo(), estilo.estilo(Rol.DATO, zebra, Fmt.TEXTO));
            texto(r, 11, m.getFabricante(), estilo.estilo(Rol.DATO, zebra, Fmt.TEXTO));
            fecha(r, 12, m.getFechaCompra(), estilo.estilo(Rol.DATO, zebra, Fmt.FECHA));
            numero(r, 13, m.getValorCompra() == null ? null : m.getValorCompra().doubleValue(),
                    estilo.estilo(Rol.DATO, zebra, Fmt.MONEDA));
            fila++;
        }

        Sheet hojaBajas = crearHoja(estilo, "Bajas", COLUMNAS_BAJAS, ANCHOS_BAJAS);
        fila = 1;
        for (Maquina m : bajas) {
            Row r = hojaBajas.createRow(fila);
            boolean zebra = fila % 2 == 0;
            Lectura u = lecturaService.ultimaLectura(m.getId());
            numero(r, 0, (double) m.getCodigo(), estilo.estilo(Rol.DATO, zebra, Fmt.ID));
            texto(r, 1, m.getNombre(), estilo.estilo(Rol.DATO, zebra, Fmt.TEXTO));
            texto(r, 2, m.getJuego(), estilo.estilo(Rol.DATO, zebra, Fmt.TEXTO));
            numero(r, 3, denominacion(m), estilo.estilo(Rol.DATO, zebra, Fmt.MONEDA));
            fecha(r, 4, m.getFechaBaja(), estilo.estilo(Rol.DATO, zebra, Fmt.FECHA));
            numero(r, 5, contador(u, 0), estilo.estilo(Rol.DATO, zebra, Fmt.MONEDA));
            numero(r, 6, contador(u, 1), estilo.estilo(Rol.DATO, zebra, Fmt.MONEDA));
            numero(r, 7, contador(u, 2), estilo.estilo(Rol.DATO, zebra, Fmt.MONEDA));
            texto(r, 8, m.getMotivoBaja(), estilo.estilo(Rol.DATO, zebra, Fmt.TEXTO));
            fila++;
        }

        estilo.guardar(archivo.getAbsolutePath());
        log.info("Máquinas exportadas a Excel: {} activas y {} de baja", activas.size(), bajas.size());
    }

    private Sheet crearHoja(ExcelEstilo estilo, String nombre, String[] columnas, int[] anchos) {
        Sheet hoja = estilo.libro().createSheet(nombre);
        Row encabezado = hoja.createRow(0);
        encabezado.setHeightInPoints(22);
        for (int i = 0; i < columnas.length; i++) {
            Cell c = encabezado.createCell(i);
            c.setCellValue(columnas[i]);
            c.setCellStyle(estilo.encabezado(HorizontalAlignment.CENTER));
            hoja.setColumnWidth(i, anchos[i] * 256);
        }
        hoja.createFreezePane(0, 1);
        hoja.setAutoFilter(new CellRangeAddress(0, 0, 0, columnas.length - 1));
        return hoja;
    }

    /** Último contador de la máquina (0 = In, 1 = Out, 2 = Prem); null si no tiene lecturas. */
    private Double contador(Lectura u, int cual) {
        if (u == null) {
            return null;
        }
        long valor = cual == 0 ? u.getContadorIn() : cual == 1 ? u.getContadorOut() : u.getContadorPrem();
        return (double) valor;
    }

    private Double denominacion(Maquina m) {
        return m.getDenominacion() == null ? null : m.getDenominacion().doubleValue();
    }

    private void texto(Row fila, int col, String valor, XSSFCellStyle estilo) {
        Cell c = fila.createCell(col);
        c.setCellStyle(estilo);
        c.setCellValue(valor == null ? "" : valor);
    }

    private void numero(Row fila, int col, Double valor, XSSFCellStyle estilo) {
        Cell c = fila.createCell(col);
        c.setCellStyle(estilo);
        if (valor != null) {
            c.setCellValue(valor);
        }
    }

    private void fecha(Row fila, int col, LocalDate valor, XSSFCellStyle estilo) {
        Cell c = fila.createCell(col);
        c.setCellStyle(estilo);
        if (valor != null) {
            c.setCellValue(Date.from(valor.atStartOfDay(ZoneId.systemDefault()).toInstant()));
        }
    }
}