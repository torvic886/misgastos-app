package com.misgastos.service;

import com.misgastos.model.Ventana;
import com.misgastos.model.DiaSemanaEs;
import com.misgastos.model.Empleado;
import com.misgastos.model.HorarioEspecial;
import com.misgastos.model.TipoDiaHorario;
import com.misgastos.model.TipoSalario;
import com.misgastos.model.Turno;
import java.io.*;
import java.math.BigDecimal;
import java.text.Normalizer;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Excel de empleados y horarios: exportar, revisar e importar. */
@Service
@Transactional
public class MaestrosExcelService {

    public static final String EMPLEADOS = "Empleados";
    public static final String HORARIOS = "Horarios";
    private static final int CABECERA = 3;
    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter LEER_FECHA = DateTimeFormatter.ofPattern("d/M/yyyy");
    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter LEER_HORA = DateTimeFormatter.ofPattern("H:mm");
    private static final String[] DIAS = {"Lunes", "Martes", "Mi\u00e9rcoles", "Jueves", "Viernes",
            "S\u00e1bado", "Domingo"};

    public record Fila(String nombre, String resultado, String cambios, Runnable aplicar) { }

    public record Revision(List<Fila> filas, List<String> errores) { }

    private final EmpleadoService empleados;
    private final PreferenciaService preferencias;
    private final TurnoService turnos;
    private final HorarioEspecialService especiales;

    public MaestrosExcelService(EmpleadoService empleados, PreferenciaService preferencias, TurnoService turnos,
            HorarioEspecialService especiales) {
        this.empleados = empleados;
        this.preferencias = preferencias;
        this.turnos = turnos;
        this.especiales = especiales;
    }

    // ---------------- datos ----------------

    private Map<String, Object> datos(Empleado e) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("Nombre", e.getNombre());
        m.put("Nombre completo", e.getNombreCompleto());
        m.put("C\u00e9dula", e.getCedula());
        m.put("Cargo", e.getCargo());
        m.put("Encargada", siNo(e.isEsEncargada()));
        m.put("Ingreso", e.getFechaIngreso());
        m.put("Retiro", e.getFechaRetiro());
        m.put("Estado", e.getFechaRetiro() == null ? "Activo" : "Retirado");
        m.put("Tipo de salario", e.getTipoSalario().getTexto());
        m.put("Salario mensual", e.getSalarioMensual());
        m.put("Adicional", e.getAdicionalSalario());
        m.put("Cuenta bancaria", e.getCuentaBancaria());
        m.put("Orden en n\u00f3mina", e.getOrdenNomina());
        Set<String> marcados = preferencias.diasDeDescanso(e.getId());
        List<String> dias = new ArrayList<>();
        for (int i = 0; i < DIAS.length; i++) {
            if (marcados.contains(DiaSemanaEs.values()[i].name())) {
                dias.add(DIAS[i]);
            }
        }
        m.put("D\u00edas de descanso", String.join(", ", dias));
        return m;
    }

    private Map<String, Object> datos(Turno t) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("Orden", t.getOrden());
        m.put("Nombre", t.getNombre());
        m.put("Etiqueta", t.getEtiqueta());
        m.put("Inicio", t.getHoraInicio().format(HORA));
        m.put("Fin", t.getHoraFin().format(HORA));
        especial(m, "S\u00e1bado", t, TipoDiaHorario.SABADO);
        especial(m, "Dom. o festivo", t, TipoDiaHorario.DOMINGO_FESTIVO);
        m.put("Cupos", t.getCupos());
        m.put("Refuerzo recaudo", siNo(t.isRefuerzoRecaudo()));
        m.put("Estado", t.isActivo() ? "Activo" : "Inactivo");
        return m;
    }

    private void especial(Map<String, Object> m, String titulo, Turno t, TipoDiaHorario tipo) {
        Optional<HorarioEspecial> h = especiales.buscar(t.getId(), tipo);
        m.put(titulo + " inicio", h.map(x -> x.getHoraInicio().format(HORA)).orElse(""));
        m.put(titulo + " fin", h.map(x -> x.getHoraFin().format(HORA)).orElse(""));
    }

    // ---------------- exportar ----------------

    public int exportar(String hojaNombre, File archivo) throws IOException {
        List<Map<String, Object>> filas = new ArrayList<>();
        if (EMPLEADOS.equals(hojaNombre)) {
            empleados.listarTodos().stream().sorted(Empleado.ORDEN_NOMINA).forEach(e -> filas.add(datos(e)));
        } else {
            turnos.listarTodos().forEach(t -> filas.add(datos(t)));
        }
        if (filas.isEmpty()) {
            throw new RuntimeException("No hay datos para exportar");
        }
        List<String> columnas = new ArrayList<>(filas.get(0).keySet());
        try (XSSFWorkbook libro = new XSSFWorkbook(); OutputStream salida = new FileOutputStream(archivo)) {
            Sheet hoja = libro.createSheet(hojaNombre);
            hoja.setDisplayGridlines(false);
            Map<String, XSSFCellStyle> cache = new HashMap<>();
            Row titulo = hoja.createRow(0);
            titulo.setHeightInPoints(28);
            poner(titulo, 0, estilo(libro, cache, 16, true, "312E81", null, null))
                    .setCellValue("ExpenseFlow \u00b7 " + hojaNombre);
            poner(hoja.createRow(1), 0, estilo(libro, cache, 10, false, "5B6B82", null, null))
                    .setCellValue("Generado el " + LocalDate.now().format(FECHA));
            Row cabecera = hoja.createRow(CABECERA);
            cabecera.setHeightInPoints(24);
            for (int i = 0; i < columnas.size(); i++) {
                poner(cabecera, i, estilo(libro, cache, 11, true, "312E81", "EEF2FF", null))
                        .setCellValue(columnas.get(i));
                hoja.setColumnWidth(i, (columnas.get(i).startsWith("Nombre") ? 32 : 22) * 256);
            }
            int n = CABECERA + 1;
            for (Map<String, Object> datos : filas) {
                String fondo = n % 2 == 0 ? "FFFFFF" : "F8FAFC";
                Row r = hoja.createRow(n++);
                r.setHeightInPoints(21);
                for (int i = 0; i < columnas.size(); i++) {
                    String columna = columnas.get(i);
                    Object v = datos.get(columna);
                    String formato = v instanceof LocalDate ? "dd/mm/yyyy"
                            : columna.equals("Salario mensual") || columna.equals("Adicional") ? "\"$\" #,##0"
                            : v instanceof Number ? "0" : "@";
                    boolean activo = "Activo".equals(v);
                    Cell c = poner(r, i, estilo(libro, cache, 11, activo, activo ? "047857" : "1E293B",
                            activo ? "ECFDF5" : fondo, formato));
                    if (v instanceof LocalDate f) {
                        c.setCellValue(f);
                    } else if (v instanceof Number num) {
                        c.setCellValue(num.doubleValue());
                    } else if (v != null) {
                        c.setCellValue(v.toString());
                    }
                }
            }
            hoja.createFreezePane(0, CABECERA + 1);
            hoja.setAutoFilter(new CellRangeAddress(CABECERA, n - 1, 0, columnas.size() - 1));
            hoja.getPrintSetup().setLandscape(true);
            hoja.setFitToPage(true);
            hoja.getPrintSetup().setFitHeight((short) 0);
            libro.write(salida);
        }
        return filas.size();
    }

    private static Cell poner(Row r, int i, XSSFCellStyle estilo) {
        Cell c = r.createCell(i);
        c.setCellStyle(estilo);
        return c;
    }

    private static XSSFColor color(String hex) {
        int v = Integer.parseInt(hex, 16);
        return new XSSFColor(new byte[] {(byte) (v >> 16), (byte) (v >> 8), (byte) v}, null);
    }

    private static XSSFCellStyle estilo(XSSFWorkbook libro, Map<String, XSSFCellStyle> cache, int tam,
            boolean negrita, String texto, String fondo, String formato) {
        return cache.computeIfAbsent(tam + "|" + negrita + texto + fondo + formato, k -> {
            XSSFFont letra = libro.createFont();
            letra.setFontName("Segoe UI");
            letra.setFontHeightInPoints((short) tam);
            letra.setBold(negrita);
            letra.setColor(color(texto));
            XSSFCellStyle e = libro.createCellStyle();
            e.setFont(letra);
            e.setVerticalAlignment(VerticalAlignment.CENTER);
            if (fondo != null) {
                e.setFillForegroundColor(color(fondo));
                e.setFillPattern(FillPatternType.SOLID_FOREGROUND);
                e.setBorderBottom(BorderStyle.THIN);
                e.setBottomBorderColor(color("E2E8F0"));
            }
            if (formato != null) {
                e.setDataFormat(libro.createDataFormat().getFormat(formato));
            }
            return e;
        });
    }

    // ---------------- revisar ----------------

    /** Lee y compara. No guarda nada. */
    public Revision revisar(String hojaNombre, File archivo) throws IOException {
        boolean deEmpleados = EMPLEADOS.equals(hojaNombre);
        List<Empleado> listaE = deEmpleados ? empleados.listarTodos() : List.of();
        List<Turno> listaT = deEmpleados ? List.of() : turnos.listarTodos();
        List<Fila> filas = new ArrayList<>();
        List<String> errores = new ArrayList<>();
        Set<String> nombres = new HashSet<>();
        Set<Long> usados = new HashSet<>();
        try (InputStream in = new FileInputStream(archivo); Workbook libro = WorkbookFactory.create(in)) {
            Sheet hoja = libro.getSheet(hojaNombre);
            if (hoja == null || hoja.getRow(CABECERA) == null) {
                throw new RuntimeException("El archivo no es una exportaci\u00f3n de " + hojaNombre);
            }
            List<String> columnas = new ArrayList<>();
            hoja.getRow(CABECERA).forEach(c -> columnas.add(leer(c)));
            List<String> esperadas = deEmpleados
                    ? List.of("Nombre", "Nombre completo", "C\u00e9dula", "Cargo", "Encargada", "Ingreso", "Retiro",
                            "Tipo de salario", "Salario mensual", "Adicional", "Cuenta bancaria",
                            "Orden en n\u00f3mina", "D\u00edas de descanso")
                    : List.of("Orden", "Nombre", "Etiqueta", "Inicio", "Fin", "S\u00e1bado inicio", "S\u00e1bado fin",
                            "Dom. o festivo inicio", "Dom. o festivo fin", "Cupos", "Refuerzo recaudo", "Estado");
            if (!columnas.containsAll(esperadas)) {
                throw new RuntimeException("Faltan columnas en el archivo");
            }
            for (int n = CABECERA + 1; n <= hoja.getLastRowNum(); n++) {
                Row r = hoja.getRow(n);
                if (r == null) {
                    continue;
                }
                Map<String, String> v = new HashMap<>();
                for (int i = 0; i < columnas.size(); i++) {
                    v.put(columnas.get(i), leer(r.getCell(i)));
                }
                if (v.values().stream().allMatch(String::isEmpty)) {
                    continue;
                }
                try {
                    if (v.get("Nombre").isEmpty()) {
                        throw new RuntimeException("falta el nombre");
                    }
                    if (!nombres.add(normal(v.get("Nombre")))) {
                        throw new RuntimeException("nombre repetido en el archivo");
                    }
                    filas.add(deEmpleados ? filaEmpleado(v, listaE, usados) : filaTurno(v, listaT, usados));
                } catch (Exception e) {
                    errores.add("Fila " + (n + 1) + ": " + e.getMessage());
                }
            }
        }
        if (filas.isEmpty() && errores.isEmpty()) {
            errores.add("El archivo no tiene datos");
        }
        return new Revision(filas, errores);
    }

    private static Fila fila(Map<String, String> v, Map<String, Object> actual, Runnable aplicar) {
        if (actual == null) {
            return new Fila(v.get("Nombre"), "Nuevo", "", aplicar);
        }
        List<String> cambios = new ArrayList<>();
        actual.forEach((columna, valor) -> {
            String nuevo = v.getOrDefault(columna, "");
            boolean salarioVacio = columna.equals("Salario mensual") && nuevo.isEmpty();
            boolean informativo = columna.equals("Estado") && actual.containsKey("Ingreso");
            if (!salarioVacio && !informativo && !nuevo.equals(limpio(texto(valor)))) {
                cambios.add(columna);
            }
        });
        return new Fila(v.get("Nombre"), cambios.isEmpty() ? "Igual" : "Distinto", String.join(", ", cambios),
                aplicar);
    }

    private Fila filaEmpleado(Map<String, String> v, List<Empleado> lista, Set<Long> usados) {
        String cedula = v.get("C\u00e9dula");
        Empleado actual = lista.stream().filter(e -> !cedula.isEmpty() && cedula.equals(e.getCedula())).findFirst()
                .or(() -> lista.stream().filter(e -> normal(e.getNombre()).equals(normal(v.get("Nombre"))))
                        .findFirst())
                .orElse(null);
        if (actual != null && !usados.add(actual.getId())) {
            throw new RuntimeException("dos filas corresponden al mismo empleado");
        }
        LocalDate ingreso = fecha(v.get("Ingreso"));
        LocalDate retiro = fecha(v.get("Retiro"));
        if (ingreso == null) {
            throw new RuntimeException("falta la fecha de ingreso");
        }
        boolean encargada = booleano(v.get("Encargada"));
        TipoSalario tipo = Arrays.stream(TipoSalario.values())
                .filter(t -> t.getTexto().equalsIgnoreCase(v.get("Tipo de salario"))).findFirst()
                .orElseThrow(() -> new RuntimeException("tipo de salario no v\u00e1lido"));
        Long salario = numero(v.get("Salario mensual"));
        Long adicional = numero(v.get("Adicional"));
        Long orden = numero(v.get("Orden en n\u00f3mina"));
        List<String> dias = new ArrayList<>();
        for (String d : v.get("D\u00edas de descanso").split(",")) {
            if (d.isBlank()) {
                continue;
            }
            int i = 0;
            while (i < DIAS.length && !DIAS[i].equalsIgnoreCase(d.trim())) {
                i++;
            }
            if (i == DIAS.length) {
                throw new RuntimeException("d\u00eda de descanso no v\u00e1lido: " + d.trim());
            }
            dias.add(DiaSemanaEs.values()[i].name());
        }
        Runnable aplicar = () -> {
            Empleado e = actual != null ? actual : empleados.crear(v.get("Nombre"), ingreso, encargada);
            empleados.actualizar(e.getId(), v.get("Nombre"), ingreso, encargada, retiro);
            empleados.actualizarDatosNomina(e.getId(), v.get("Nombre completo"), cedula, v.get("Cargo"), salario,
                    v.get("Cuenta bancaria"), tipo == e.getTipoSalario() ? null : tipo,
                    adicional == null ? 0L : adicional);
            empleados.actualizarOrdenNomina(e.getId(), orden == null ? null : Math.toIntExact(orden));
            preferencias.guardarDias(e.getId(), dias);
        };
        return fila(v, actual == null ? null : datos(actual), aplicar);
    }

    private Fila filaTurno(Map<String, String> v, List<Turno> lista, Set<Long> usados) {
        Turno actual = lista.stream().filter(t -> t.getNombre().equalsIgnoreCase(v.get("Nombre"))).findFirst()
                .or(() -> lista.stream().filter(t -> t.getEtiqueta().equalsIgnoreCase(v.get("Etiqueta")))
                        .findFirst())
                .orElse(null);
        if (actual != null && !usados.add(actual.getId())) {
            throw new RuntimeException("dos filas corresponden al mismo turno");
        }
        LocalTime inicio = hora(v.get("Inicio"));
        LocalTime fin = hora(v.get("Fin"));
        if (inicio == null || fin == null) {
            throw new RuntimeException("faltan las horas");
        }
        LocalTime[] sabado = par(v, "S\u00e1bado");
        LocalTime[] domingo = par(v, "Dom. o festivo");
        Long orden = numero(v.get("Orden"));
        Long cupos = numero(v.get("Cupos"));
        if (orden == null || cupos == null) {
            throw new RuntimeException("faltan el orden o los cupos");
        }
        boolean refuerzo = booleano(v.get("Refuerzo recaudo"));
        String estado = v.get("Estado");
        if (!estado.equals("Activo") && !estado.equals("Inactivo")) {
            throw new RuntimeException("el estado debe ser Activo o Inactivo");
        }
        boolean activo = estado.equals("Activo");
        Runnable aplicar = () -> {
            Turno t = actual != null
                    ? turnos.actualizar(actual.getId(), v.get("Nombre"), v.get("Etiqueta"), inicio, fin,
                            Math.toIntExact(cupos), Math.toIntExact(orden))
                    : turnos.crear(v.get("Nombre"), v.get("Etiqueta"), inicio, fin, Math.toIntExact(cupos),
                            Math.toIntExact(orden));
            if (t.isActivo() != activo) {
                if (activo) {
                    turnos.reactivar(t.getId());
                } else {
                    turnos.desactivar(t.getId());
                }
            }
            turnos.cambiarRefuerzoRecaudo(t.getId(), refuerzo);
            guardarEspecial(t.getId(), TipoDiaHorario.SABADO, sabado);
            guardarEspecial(t.getId(), TipoDiaHorario.DOMINGO_FESTIVO, domingo);
        };
        return fila(v, actual == null ? null : datos(actual), aplicar);
    }

    private void guardarEspecial(Long id, TipoDiaHorario tipo, LocalTime[] h) {
        if (h == null) {
            especiales.quitar(id, tipo);
        } else {
            especiales.guardar(id, tipo, h[0], h[1]);
        }
    }

    /** Todo o nada: si una fila falla, no queda nada guardado. */
    @RequierePermiso(Ventana.TURNOS)
    public int importar(List<Fila> filas, boolean reemplazar) {
        int n = 0;
        for (Fila f : filas) {
            if (f.resultado().equals("Nuevo") || (reemplazar && f.resultado().equals("Distinto"))) {
                try {
                    f.aplicar().run();
                } catch (RuntimeException e) {
                    throw new RuntimeException(f.nombre() + ": " + e.getMessage(), e);
                }
                n++;
            }
        }
        return n;
    }

    // ---------------- conversiones ----------------

    private static String leer(Cell c) {
        if (c == null) {
            return "";
        }
        if (c.getCellType() == CellType.NUMERIC) {
            if (DateUtil.isCellDateFormatted(c)) {
                return c.getLocalDateTimeCellValue().format(c.getNumericCellValue() < 1 ? HORA : FECHA);
            }
            return BigDecimal.valueOf(c.getNumericCellValue()).stripTrailingZeros().toPlainString();
        }
        return limpio(new DataFormatter().formatCellValue(c));
    }

    private static String limpio(String s) {
        return s.trim().replaceAll("\\s+", " ");
    }

    private static String texto(Object v) {
        return v == null ? "" : v instanceof LocalDate f ? f.format(FECHA) : v.toString();
    }

    private static String normal(String s) {
        return Normalizer.normalize(limpio(s), Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT);
    }

    private static String siNo(boolean b) {
        return b ? "S\u00ed" : "No";
    }

    private static boolean booleano(String s) {
        if (s.equalsIgnoreCase("S\u00ed") || s.equalsIgnoreCase("Si")) {
            return true;
        }
        if (s.equalsIgnoreCase("No")) {
            return false;
        }
        throw new RuntimeException("escriba S\u00ed o No");
    }

    private static LocalDate fecha(String s) {
        return s.isEmpty() ? null : LocalDate.parse(s, LEER_FECHA);
    }

    private static LocalTime hora(String s) {
        return s.isEmpty() ? null : LocalTime.parse(s, LEER_HORA);
    }

    private static Long numero(String s) {
        return s.isEmpty() ? null : new BigDecimal(s).longValueExact();
    }

    private static LocalTime[] par(Map<String, String> v, String titulo) {
        LocalTime a = hora(v.get(titulo + " inicio"));
        LocalTime b = hora(v.get(titulo + " fin"));
        if ((a == null) != (b == null)) {
            throw new RuntimeException("horario de " + titulo + " incompleto");
        }
        return a == null ? null : new LocalTime[] {a, b};
    }
}