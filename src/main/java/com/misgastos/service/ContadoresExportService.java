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
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Exporta las lecturas de un mes en el mismo formato que lee "Importar Excel" de contadores:
 * Fecha (fecha_1, fecha_2, fecha_3), COD, DEN, Contador_In, Contador_Out y Prem(Jackpot).
 * Solo lee; no cambia ningún dato.
 */
@Service
public class ContadoresExportService {

    private static final Logger log = LoggerFactory.getLogger(ContadoresExportService.class);

    private static final String[] COLUMNAS = {"Fecha", "COD", "DEN", "Contador_In", "Contador_Out", "Prem(Jackpot)"};
    private static final int[] ANCHOS = {12, 10, 10, 18, 18, 16};

    public record Fila(long codigo, int periodo, double den, long in, long out, long prem) { }

    @Autowired
    private MaquinaService maquinaService;

    @Autowired
    private LecturaService lecturaService;

    /** Lecturas del mes de las máquinas activas, ordenadas por código y periodo. Vacío si no hay ninguna. */
    public List<Fila> filas(int anio, int mes) {
        LocalDate[] fechas = new LocalDate[4];
        for (int p = 1; p <= 3; p++) {
            fechas[p] = ContadoresImportService.fechaPeriodo(p, anio, mes);
        }

        List<Maquina> activas = new ArrayList<>(maquinaService.listarActivas());
        activas.sort(Comparator.comparingLong(Maquina::getCodigo));

        List<Fila> filas = new ArrayList<>();
        for (Maquina m : activas) {
            List<Lectura> historial = lecturaService.historial(m.getId()).stream()
                    .filter(l -> !l.isAnulada()).toList();
            for (int p = 1; p <= 3; p++) {
                final int periodo = p;
                final LocalDate fecha = fechas[p];
                historial.stream()
                        .filter(l -> l.getPeriodo() == periodo && l.getFecha().equals(fecha))
                        .findFirst()
                        .ifPresent(l -> filas.add(new Fila(m.getCodigo(), periodo,
                                l.getDenominacion().doubleValue(),
                                l.getContadorIn(), l.getContadorOut(), l.getContadorPrem())));
            }
        }
        log.debug("Contadores a exportar de {}-{}: {} lecturas", anio, mes, filas.size());
        return filas;
    }

    public void guardar(List<Fila> filas, File archivo) throws IOException {
        ExcelEstilo estilo = new ExcelEstilo();
        Sheet hoja = estilo.libro().createSheet("Contadores");

        Row encabezado = hoja.createRow(0);
        encabezado.setHeightInPoints(22);
        for (int i = 0; i < COLUMNAS.length; i++) {
            Cell c = encabezado.createCell(i);
            c.setCellValue(COLUMNAS[i]);
            c.setCellStyle(estilo.encabezado(HorizontalAlignment.CENTER));
            hoja.setColumnWidth(i, ANCHOS[i] * 256);
        }
        hoja.createFreezePane(0, 1);
        hoja.setAutoFilter(new CellRangeAddress(0, 0, 0, COLUMNAS.length - 1));

        int fila = 1;
        for (Fila f : filas) {
            Row r = hoja.createRow(fila);
            boolean zebra = fila % 2 == 0;
            texto(r, 0, "fecha_" + f.periodo(), estilo.estilo(Rol.DATO, zebra, Fmt.CENTRO));
            numero(r, 1, f.codigo(), estilo.estilo(Rol.DATO, zebra, Fmt.ID));
            numero(r, 2, f.den(), estilo.estilo(Rol.DATO, zebra, Fmt.CENTRO));
            numero(r, 3, f.in(), estilo.estilo(Rol.DATO, zebra, Fmt.ENTERO));
            numero(r, 4, f.out(), estilo.estilo(Rol.DATO, zebra, Fmt.ENTERO));
            numero(r, 5, f.prem(), estilo.estilo(Rol.DATO, zebra, Fmt.ENTERO));
            fila++;
        }

        estilo.guardar(archivo.getAbsolutePath());
        log.info("Contadores exportados a Excel: {} lecturas", filas.size());
    }

    private void texto(Row fila, int col, String valor, XSSFCellStyle estilo) {
        Cell c = fila.createCell(col);
        c.setCellStyle(estilo);
        c.setCellValue(valor);
    }

    private void numero(Row fila, int col, double valor, XSSFCellStyle estilo) {
        Cell c = fila.createCell(col);
        c.setCellStyle(estilo);
        c.setCellValue(valor);
    }
}