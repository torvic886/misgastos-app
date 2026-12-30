package com.misgastos.service;

import com.misgastos.model.Ventana;
import com.misgastos.model.Maquina;
import com.misgastos.repository.MaquinaRepository;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.io.File;
import java.math.BigDecimal;
import java.text.Normalizer;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.apache.poi.ss.usermodel.DateUtil;

/**
 * Importa máquinas desde un Excel. Primera fila con títulos:
 * COD, DEN, NOMBRE, SERIAL, JUEGO y, opcionales, CONTADOR_IN, CONTADOR_OUT, PREM(Jackpot) y la ficha de BI
 * (MARCA, MODELO, FABRICANTE, FECHA DE COMPRA, VALOR DE COMPRA; DEC-058).
 * Paso 1: analizar() solo lee y clasifica, no guarda nada.
 * Paso 2: aplicar() crea cada máquina con MaquinaService.crear (que crea su lectura INICIAL) y guarda su ficha.
 * En las máquinas que ya existen solo se actualiza la ficha; una celda vacía no borra lo que ya tiene.
 */
@Service
public class MaquinaImportService {

    private static final Logger log = LoggerFactory.getLogger(MaquinaImportService.class);

    @Autowired
    private MaquinaRepository maquinaRepository;

    @Autowired
    private MaquinaService maquinaService;

    /** Ficha leída de una fila; null en un campo = celda vacía (no cambia lo que ya tiene). */
    public record Ficha(String marca, String modelo, String fabricante, LocalDate fechaCompra,
                        BigDecimal valorCompra) {
        boolean vacia() {
            return marca == null && modelo == null && fabricante == null && fechaCompra == null && valorCompra == null;
        }
    }

    public record FilaMaquina(int fila, Long codigo, BigDecimal denominacion, String nombre,
                              String serial, String juego, Long contadorIn, Long contadorOut,
                              Long contadorPrem, Ficha ficha) {
        public FilaMaquina(int fila, Long codigo, BigDecimal denominacion, String nombre, String serial,
                String juego, Long contadorIn, Long contadorOut, Long contadorPrem) {
            this(fila, codigo, denominacion, nombre, serial, juego, contadorIn, contadorOut, contadorPrem, null);
        }
    }

    /** Ficha para una máquina que ya existe. */
    public record FichaExistente(int fila, Long codigo, Ficha ficha) { }

    public record VistaPrevia(List<FilaMaquina> nuevas, List<Long> yaExisten,
                              List<String> problemas, boolean traeContadores, List<FichaExistente> fichas) {
        public VistaPrevia(List<FilaMaquina> nuevas, List<Long> yaExisten, List<String> problemas,
                boolean traeContadores) {
            this(nuevas, yaExisten, problemas, traeContadores, List.of());
        }
    }

    public record Resultado(int creadas, List<String> errores, int fichas) {
        public Resultado(int creadas, List<String> errores) {
            this(creadas, errores, 0);
        }
    }

    public VistaPrevia analizar(File archivo) throws Exception {
        List<FilaMaquina> nuevas = new ArrayList<>();
        List<Long> yaExisten = new ArrayList<>();
        List<String> problemas = new ArrayList<>();
        List<FichaExistente> fichas = new ArrayList<>();
        Set<Long> vistos = new HashSet<>();
        boolean traeContadores = false;
        DataFormatter fmt = new DataFormatter();

        try (Workbook libro = WorkbookFactory.create(archivo, null, true)) {
            Sheet hoja = libro.getSheetAt(0);
            int primera = hoja.getFirstRowNum();
            Row encabezado = hoja.getRow(primera);

            int cCod = -1, cDen = -1, cNom = -1, cSer = -1, cJue = -1, cIn = -1, cOut = -1, cPrem = -1;
            int cMar = -1, cMod = -1, cFab = -1, cFCom = -1, cVCom = -1;
            if (encabezado != null) {
                for (Cell c : encabezado) {
                    String k = clave(fmt.formatCellValue(c));
                    int idx = c.getColumnIndex();
                    if (cCod < 0 && (k.equals("COD") || k.equals("CODIGO"))) cCod = idx;
                    else if (cDen < 0 && k.startsWith("DEN")) cDen = idx;
                    else if (cNom < 0 && k.startsWith("NOM")) cNom = idx;
                    else if (cSer < 0 && k.startsWith("SER")) cSer = idx;
                    else if (cJue < 0 && k.startsWith("JUEG")) cJue = idx;
                    else if (cIn < 0 && (k.equals("IN") || k.equals("CONTADORIN"))) cIn = idx;
                    else if (cOut < 0 && (k.equals("OUT") || k.equals("CONTADOROUT"))) cOut = idx;
                    else if (cPrem < 0 && (k.startsWith("PREM") || k.equals("CONTADORPREM"))) cPrem = idx;
                    else if (cMar < 0 && k.equals("MARCA")) cMar = idx;
                    else if (cMod < 0 && k.equals("MODELO")) cMod = idx;
                    else if (cFab < 0 && k.equals("FABRICANTE")) cFab = idx;
                    else if (cFCom < 0 && (k.equals("FECHADECOMPRA") || k.equals("FECHACOMPRA"))) cFCom = idx;
                    else if (cVCom < 0 && (k.equals("VALORDECOMPRA") || k.equals("VALORCOMPRA"))) cVCom = idx;
                }
            }
            if (cCod < 0 || cDen < 0 || cNom < 0 || cSer < 0 || cJue < 0) {
                throw new Exception("La primera fila debe tener los títulos: COD, DEN, NOMBRE, SERIAL y JUEGO "
                        + "(y, si hay contadores: CONTADOR_IN, CONTADOR_OUT, PREM(Jackpot)).");
            }

            for (int i = primera + 1; i <= hoja.getLastRowNum(); i++) {
                Row fila = hoja.getRow(i);
                if (fila == null) continue;
                int numero = i + 1;

                String tCod = texto(fila, cCod, fmt);
                String tDen = texto(fila, cDen, fmt);
                String nombre = texto(fila, cNom, fmt);
                String serial = texto(fila, cSer, fmt);
                String juego = texto(fila, cJue, fmt);
                String tIn = texto(fila, cIn, fmt);
                String tOut = texto(fila, cOut, fmt);
                String tPrem = texto(fila, cPrem, fmt);

                if (tCod.isEmpty() && tDen.isEmpty() && nombre.isEmpty() && serial.isEmpty()
                        && juego.isEmpty()) continue; // fila en blanco

                Long codigo = aLong(tCod);
                if (codigo == null || codigo <= 0) {
                    problemas.add("Fila " + numero + ": código vacío o inválido ('" + tCod + "')");
                    continue;
                }
                if (!vistos.add(codigo)) {
                    problemas.add("Fila " + numero + ": código repetido en el archivo (" + codigo + ")");
                    continue;
                }
                Ficha ficha;
                try {
                    ficha = leerFicha(fila, fmt, cMar, cMod, cFab, cFCom, cVCom);
                } catch (IllegalArgumentException ex) {
                    problemas.add("Fila " + numero + ": " + ex.getMessage() + " (código " + codigo + ")");
                    continue;
                }
                if (maquinaRepository.existsByCodigo(codigo)) {
                    yaExisten.add(codigo);
                    if (ficha != null && !ficha.vacia()) {
                        fichas.add(new FichaExistente(numero, codigo, ficha));
                    }
                    continue;
                }

                BigDecimal den = null;
                try {
                    den = new BigDecimal(tDen.replace(',', '.'));
                } catch (Exception e) {
                    den = null;
                }
                if (den == null || den.signum() <= 0) {
                    problemas.add("Fila " + numero + ": denominación inválida (código " + codigo + ", '" + tDen + "')");
                    continue;
                }
                if (nombre.isEmpty()) {
                    problemas.add("Fila " + numero + ": falta el nombre (código " + codigo + ")");
                    continue;
                }
                if (serial.isEmpty()) {
                    problemas.add("Fila " + numero + ": falta el serial (código " + codigo + ")");
                    continue;
                }
                if (juego.isEmpty()) {
                    problemas.add("Fila " + numero + ": falta el juego (código " + codigo + ")");
                    continue;
                }
                if (nombre.length() > 100 || serial.length() > 100 || juego.length() > 100) {
                    problemas.add("Fila " + numero + ": nombre, serial o juego de más de 100 letras (código " + codigo + ")");
                    continue;
                }

                Long in = aContador(tIn);
                Long out = aContador(tOut);
                Long prem = aContador(tPrem);
                if (in == null || out == null || prem == null) {
                    problemas.add("Fila " + numero + ": contador inválido (código " + codigo + ")");
                    continue;
                }
                if (!tIn.isEmpty() || !tOut.isEmpty() || !tPrem.isEmpty()) traeContadores = true;

                nuevas.add(new FilaMaquina(numero, codigo, den, nombre, serial, juego, in, out, prem, ficha));
            }
        }
        return new VistaPrevia(nuevas, yaExisten, problemas, traeContadores, fichas);
    }

    /** Lee la ficha de BI de la fila; null si el archivo no trae esas columnas. */
    private static Ficha leerFicha(Row fila, DataFormatter fmt, int cMar, int cMod, int cFab, int cFCom, int cVCom) {
        if (cMar < 0 && cMod < 0 && cFab < 0 && cFCom < 0 && cVCom < 0) {
            return null;
        }
        String marca = vacioANulo(texto(fila, cMar, fmt));
        String modelo = vacioANulo(texto(fila, cMod, fmt));
        String fabricante = vacioANulo(texto(fila, cFab, fmt));
        LocalDate fecha = leerFecha(fila, cFCom, fmt);
        String tValor = texto(fila, cVCom, fmt);
        BigDecimal valor = null;
        if (!tValor.isEmpty()) {
            Long v = aLong(tValor.replaceAll("[$\\s]", "").replaceAll("[.,]\\d{1,2}$", ""));
            if (v == null) {
                throw new IllegalArgumentException("valor de compra inválido ('" + tValor + "')");
            }
            valor = BigDecimal.valueOf(v);
        }
        MaquinaService.validarFicha(marca, modelo, fabricante, fecha, valor, LocalDate.now());
        return new Ficha(marca, modelo, fabricante, fecha, valor);
    }

    private static LocalDate leerFecha(Row fila, int col, DataFormatter fmt) {
        if (col < 0) return null;
        Cell c = fila.getCell(col);
        if (c == null) return null;
        if (c.getCellType() == CellType.NUMERIC && DateUtil.isCellDateFormatted(c)) {
            return c.getLocalDateTimeCellValue().toLocalDate();
        }
        String t = fmt.formatCellValue(c).trim();
        if (t.isEmpty()) return null;
        // Estricto: una fecha que no existe (31/02) es un error, no se corrige sola
        for (String patron : new String[] { "d/M/uuuu", "uuuu-M-d", "d-M-uuuu" }) {
            try {
                return LocalDate.parse(t, DateTimeFormatter.ofPattern(patron)
                        .withResolverStyle(ResolverStyle.STRICT));
            } catch (DateTimeParseException ignorada) {
                // se prueba el siguiente formato
            }
        }
        throw new IllegalArgumentException("fecha de compra inválida ('" + t + "'), use día/mes/año");
    }

    private static String vacioANulo(String s) {
        return s == null || s.isBlank() ? null : s;
    }

    /** No es @Transactional a propósito: cada máquina se guarda sola y un error en una no frena las demás. */
    @RequierePermiso(Ventana.MAQUINAS)
    public Resultado aplicar(VistaPrevia vista, LocalDate fechaAlta) {
        LocalDate fecha = fechaAlta != null ? fechaAlta : LocalDate.now();
        int creadas = 0;
        List<String> errores = new ArrayList<>();
        int fichas = 0;
        for (FilaMaquina f : vista.nuevas()) {
            try {
                Maquina m = maquinaService.crear(f.codigo(), f.denominacion(), f.nombre(), f.serial(), f.juego(),
                        f.contadorIn(), f.contadorOut(), f.contadorPrem(), fecha);
                creadas++;
                if (f.ficha() != null && !f.ficha().vacia() && m != null) {
                    guardarFicha(m, f.ficha());
                    fichas++;
                }
            } catch (Exception e) {
                log.warn("No se pudo importar una máquina: {}", e.getMessage());
                errores.add("Código " + f.codigo() + ": " + e.getMessage());
            }
        }
        for (FichaExistente f : vista.fichas()) {
            try {
                Maquina m = maquinaRepository.findByCodigo(f.codigo())
                        .orElseThrow(() -> new IllegalArgumentException("la máquina ya no existe"));
                guardarFicha(m, f.ficha());
                fichas++;
            } catch (Exception e) {
                log.warn("No se pudo actualizar la ficha de una máquina: {}", e.getMessage());
                errores.add("Código " + f.codigo() + " (ficha): " + e.getMessage());
            }
        }
        log.info("Importación de máquinas: {} creadas, {} fichas, {} con error", creadas, fichas, errores.size());
        return new Resultado(creadas, errores, fichas);
    }

    /** Una celda vacía conserva lo que la máquina ya tenía. */
    private void guardarFicha(Maquina m, Ficha f) {
        maquinaService.guardarFicha(m.getId(),
                f.marca() != null ? f.marca() : m.getMarca(),
                f.modelo() != null ? f.modelo() : m.getModelo(),
                f.fabricante() != null ? f.fabricante() : m.getFabricante(),
                f.fechaCompra() != null ? f.fechaCompra() : m.getFechaCompra(),
                f.valorCompra() != null ? f.valorCompra() : m.getValorCompra());
    }

    // ---------------- ayudas ----------------

    private static String clave(String t) {
        String s = Normalizer.normalize(t == null ? "" : t, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return s.toUpperCase().replaceAll("[^A-Z0-9]", "");
    }

    private static String texto(Row fila, int col, DataFormatter fmt) {
        if (col < 0) return "";
        Cell c = fila.getCell(col);
        if (c == null) return "";
        String t;
        if (c.getCellType() == CellType.NUMERIC) {
            // Sin notación científica ni decimales de más (seriales como 603715)
            t = BigDecimal.valueOf(c.getNumericCellValue()).stripTrailingZeros().toPlainString();
        } else {
            t = fmt.formatCellValue(c);
        }
        return t.replaceAll("\\s+", " ").trim();
    }

    /** Solo dígitos (acepta puntos, comas o espacios como separador de miles); null si no es válido. */
    private static Long aLong(String t) {
        String s = t == null ? "" : t.replaceAll("[.,\\s]", "");
        if (!s.matches("\\d{1,15}")) return null;
        return Long.parseLong(s);
    }

    /** Vacío = 0; null si no se puede leer. */
    private static Long aContador(String t) {
        if (t == null || t.isEmpty()) return 0L;
        return aLong(t);
    }
}