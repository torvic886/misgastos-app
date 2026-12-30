package com.misgastos.service;

import com.misgastos.model.Empleado;
import com.misgastos.model.Programacion;
import com.misgastos.service.ProgramacionService.DiaProgramado;
import com.misgastos.service.diseno.ExcelEstilo;
import com.misgastos.service.diseno.ExcelEstilo.Fmt;
import com.misgastos.service.diseno.ExcelEstilo.Rol;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.HorizontalAlignment;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFCellStyle;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.io.File;
import java.io.IOException;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Exporta a Excel los turnos de un mes: hoja "Turnos" (una fila por día, una columna por empleado,
 * con los códigos T1, T2, MT y D) y hoja "Configuracion" (referencia). Solo lee; no cambia ningún dato.
 * La hoja "Turnos" va primero porque el importador solo lee la primera hoja.
 */
@Service
public class TurnosExportService {

    private static final Logger log = LoggerFactory.getLogger(TurnosExportService.class);

    public static final String COD_T1 = "T1";
    public static final String COD_T2 = "T2";
    public static final String COD_MEDIO = "MT";
    public static final String COD_DESCANSO = "D";
    /** Doble turno (solo 24 y 31 de diciembre, DEC-042/DEC-048): Turno 1 y Turno 2 seguidos. */
    public static final String COD_DOBLE = "DT";

    /** Etiqueta del medio turno (½), la misma que usa el modal de turnos. */
    private static final String ETIQUETA_MEDIO = "\u00BD";

    @Autowired
    private ProgramacionService programacionService;

    
    
    /**
     * Datos listos para escribir. celdas: clave "fecha|idEmpleado" -> código. Una celda sin clave
     * es una persona sin dato ese día (semana sin guardar, vacaciones, etc.) y sale vacía.
     */
    public record Tabla(YearMonth mes, List<Empleado> empleados, List<LocalDate> fechas, Map<String, String> celdas) {

        public String codigo(LocalDate fecha, Empleado empleado) {
            return celdas.get(clave(fecha, empleado.getId()));
        }

        public boolean vacia() {
            return celdas.isEmpty();
        }
    }

    static String clave(LocalDate fecha, Long empleadoId) {
        return fecha + "|" + empleadoId;
    }

    /** Código del Excel para la etiqueta de un turno: 1 -> T1, 2 -> T2, ½ (o M) -> MT; otra -> "T" + etiqueta. */
    public static String codigoDeEtiqueta(String etiqueta) {
        String e = etiqueta == null ? "" : etiqueta.trim();
        if (e.equals("1")) {
            return COD_T1;
        }
        if (e.equals("2")) {
            return COD_T2;
        }
        if (e.equals(ETIQUETA_MEDIO) || e.equalsIgnoreCase("M")) {
            return COD_MEDIO;
        }
        return "T" + e;
    }

    /** Lee lo guardado del mes (solo lectura). Las columnas son quienes tienen algún dato ese mes, por id. */
    public Tabla tabla(YearMonth mes) {
        if (mes == null) {
            throw new RuntimeException("Indique el mes que desea exportar");
        }
        List<DiaProgramado> dias = programacionService.leerRango(mes.atDay(1), mes.atEndOfMonth());
        Map<String, String> celdas = new HashMap<>();
        Map<Long, Empleado> conDatos = new TreeMap<>();
        List<LocalDate> fechas = new ArrayList<>();
        // Quien dobla sale con DT; si no, el Excel diría solo T1 y al importarlo se perdería el doble
        Set<String> dobles = programacionService.clavesDobleTurno(mes.atDay(1), mes.atEndOfMonth());
        for (DiaProgramado d : dias) {
            fechas.add(d.fecha());
            for (Programacion p : d.trabajan()) {
                Empleado e = p.getEmpleado();
                conDatos.put(e.getId(), e);
                String clave = clave(d.fecha(), e.getId());
                celdas.put(clave, dobles != null && dobles.contains(clave) ? COD_DOBLE
                        : codigoDeEtiqueta(p.getTurno().getEtiqueta()));
            }
            for (Empleado e : d.descansan()) {
                conDatos.put(e.getId(), e);
                celdas.put(clave(d.fecha(), e.getId()), COD_DESCANSO);
            }
        }
        log.debug("Turnos leídos para exportar: {} días, {} empleados, {} celdas", fechas.size(), conDatos.size(),
                celdas.size());
        return new Tabla(mes, new ArrayList<>(conDatos.values()), fechas, celdas);
    }

    public void guardar(Tabla tabla, File archivo) throws IOException {
        ExcelEstilo estilo = new ExcelEstilo();
        Map<String, XSSFCellStyle> estilosCodigo = new HashMap<>();

        // Hoja 1: Turnos
        Sheet hoja = estilo.libro().createSheet("Turnos");
        Row encabezado = hoja.createRow(0);
        encabezado.setHeightInPoints(22);
        celdaEncabezado(estilo, encabezado, 0, "Fecha");
        hoja.setColumnWidth(0, 14 * 256);
        int col = 1;
        for (Empleado e : tabla.empleados()) {
            celdaEncabezado(estilo, encabezado, col, e.getNombre());
            hoja.setColumnWidth(col, 20 * 256);
            col++;
        }

        int fila = 1;
        for (LocalDate fecha : tabla.fechas()) {
            Row r = hoja.createRow(fila);
            boolean zebra = fila % 2 == 0;
            Cell cf = r.createCell(0);
            cf.setCellStyle(estilo.estilo(Rol.DATO, zebra, Fmt.FECHA));
            cf.setCellValue(Date.from(fecha.atStartOfDay(ZoneId.systemDefault()).toInstant()));
            col = 1;
            for (Empleado e : tabla.empleados()) {
                String codigo = tabla.codigo(fecha, e);
                Cell c = r.createCell(col++);
                if (codigo == null) {
                    c.setCellStyle(estilo.estilo(Rol.DATO, zebra, Fmt.CENTRO));
                } else {
                    c.setCellStyle(estiloCodigo(estilo, estilosCodigo, codigo));
                    c.setCellValue(codigo);
                }
            }
            fila++;
        }
        hoja.createFreezePane(1, 1);

        // Hoja 2: Configuracion (solo referencia; el importador no la lee)
        Sheet cfg = estilo.libro().createSheet("Configuracion");
        cfg.setColumnWidth(0, 18 * 256);
        cfg.setColumnWidth(1, 80 * 256);
        escribirBloque(estilo, cfg, 0, new String[][] { { "Codigo", "Descripcion" }, { COD_T1, "Turno 1" },
                { COD_T2, "Turno 2" }, { COD_MEDIO, "Medio turno" }, { COD_DESCANSO, "Descanso" },
                { COD_DOBLE, "Doble turno (Turno 1 y Turno 2 seguidos); solo el 24 y el 31 de diciembre" },
                { "?", "Pendiente de confirmar; no se importa" } });
        escribirBloque(estilo, cfg, 8, new String[][] { { "Regla", "Detalle" },
                { "Hoja de entrada", "Turnos; encabezados en la fila 1" },
                { "Fecha", "Fecha real de Excel; una fila por día; un solo mes por archivo" },
                { "Empleados", "Columnas B en adelante; el encabezado es el nombre del empleado en el sistema" },
                { "Importación", "Acepta T1, T2, MT, D y DT; una celda vacía no cambia nada" } });

        estilo.guardar(archivo.getAbsolutePath());
        log.info("Turnos exportados a Excel: {} días y {} empleados", tabla.fechas().size(), tabla.empleados().size());
    }

    private void celdaEncabezado(ExcelEstilo estilo, Row fila, int col, String texto) {
        Cell c = fila.createCell(col);
        c.setCellValue(texto);
        c.setCellStyle(estilo.encabezado(HorizontalAlignment.CENTER));
    }

    /** Escribe un bloque de texto: la primera fila del arreglo es el encabezado. */
    private void escribirBloque(ExcelEstilo estilo, Sheet hoja, int filaInicial, String[][] filas) {
        for (int i = 0; i < filas.length; i++) {
            Row r = hoja.createRow(filaInicial + i);
            for (int j = 0; j < filas[i].length; j++) {
                Cell c = r.createCell(j);
                c.setCellValue(filas[i][j]);
                c.setCellStyle(i == 0 ? estilo.encabezado(HorizontalAlignment.CENTER)
                        : estilo.estilo(Rol.DATO, false, Fmt.TEXTO));
            }
        }
    }

    /** Estilo centrado con un color suave por código (un solo estilo por código en todo el libro). */
    private XSSFCellStyle estiloCodigo(ExcelEstilo estilo, Map<String, XSSFCellStyle> cache, String codigo) {
        return cache.computeIfAbsent(codigo, c -> {
            XSSFCellStyle s = estilo.libro().createCellStyle();
            s.cloneStyleFrom(estilo.estilo(Rol.DATO, false, Fmt.CENTRO));
            IndexedColors color = switch (c) {
            case COD_T1 -> IndexedColors.PALE_BLUE;
            case COD_T2 -> IndexedColors.LIGHT_GREEN;
            case COD_MEDIO -> IndexedColors.LIGHT_ORANGE;
            case COD_DESCANSO -> IndexedColors.GREY_25_PERCENT;
            case COD_DOBLE -> IndexedColors.LAVENDER;
            default -> null;
            };
            if (color != null) {
                s.setFillForegroundColor(color.getIndex());
                s.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            }
            return s;
        });
    }
}