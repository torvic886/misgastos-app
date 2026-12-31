package com.misgastos.service;

import com.misgastos.model.Maquina;
import com.misgastos.model.FilaContador;
import com.misgastos.service.diseno.Diseno;
import com.misgastos.service.diseno.ExcelEstilo;
import com.misgastos.service.diseno.ExcelEstilo.Rol;
import com.misgastos.service.diseno.HojaExcel;
import com.misgastos.service.diseno.InformeHoja;
import com.misgastos.service.diseno.InformeHoja.Bloque;
import com.misgastos.service.diseno.InformeHoja.FilaHoja;
import com.misgastos.service.diseno.InformeHoja.Lado;
import com.misgastos.service.diseno.PdfEstilo.Fila;
import com.misgastos.service.diseno.PdfHoja;
import com.misgastos.service.diseno.Resumen;
import com.misgastos.service.diseno.TemaPdf;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.apache.poi.ss.usermodel.HorizontalAlignment;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * Informe «Utilidad por meses» (DEC-113): las mismas máquinas y la misma utilidad del informe Casino
 * Victory, con una columna por mes, el total y el promedio. Solo lectura.
 */
@Service
public class UtilidadMensualService {

    public static final String NOMBRE = "Utilidad por meses";
    public static final String TITULO = "Utilidad por meses · Casino Victory Armenia";
    static final String SIN_DATO = "—";
    static final String NOTA = SIN_DATO + " : la máquina no tuvo utilidad registrada ese mes. "
        + "El promedio divide solo entre los meses que sí la tuvieron.";
    /** Meses que caben a lo ancho de una hoja; con más, la tabla sigue en otra parte. */
    private static final int MESES_POR_TABLA = 12;
    private static final String[] MESES = {"Ene", "Feb", "Mar", "Abr", "May", "Jun", "Jul", "Ago", "Sep", "Oct",
        "Nov", "Dic"};
    private static final DateTimeFormatter LARGA = DateTimeFormatter.ofPattern("dd-MMM-yyyy", new Locale("es"));

    /** Una máquina. En {@code meses}, null = ese mes no tuvo lecturas con total. */
    public record FilaMeses(Maquina maquina, List<BigDecimal> meses, BigDecimal total, BigDecimal promedio) {
        String codigoTexto() {
            return maquina.getCodigo() + (maquina.isActiva() ? "" : " (baja)");
        }
    }

    /** {@code totales}, {@code total} y {@code promedio} son la fila Total; null igual que en las máquinas. */
    public record ResultadoMeses(List<YearMonth> meses, List<FilaMeses> filas, List<BigDecimal> totales,
                                 BigDecimal total, BigDecimal promedio) {
    }

    @Autowired
    private LecturaService lecturaService;
    @Autowired
    private MaquinaService maquinaService;

    // ==================== DATOS ====================

    public ResultadoMeses generar(LocalDate desde, LocalDate hasta) {
        List<YearMonth> meses = new ArrayList<>();
        for (YearMonth mes = YearMonth.from(desde); !mes.isAfter(YearMonth.from(hasta)); mes = mes.plusMonths(1)) {
            meses.add(mes);
        }
        Map<Long, BigDecimal[]> porMaquina = new HashMap<>();
        BigDecimal[] totales = new BigDecimal[meses.size()];
        // Una sola consulta para todas las máquinas y todos los meses
        for (FilaContador f : lecturaService.filas(null, desde, hasta)) {
            BigDecimal[] fila = porMaquina.computeIfAbsent(f.lectura().getMaquina().getId(),
                id -> new BigDecimal[meses.size()]);
            // La inicial, la copia y el reinicio no llevan total: ese mes no cuenta para el promedio
            if (f.total() != null) {
                int mes = meses.indexOf(YearMonth.from(f.lectura().getFecha()));
                fila[mes] = sumar(fila[mes], f.total());
                totales[mes] = sumar(totales[mes], f.total());
            }
        }
        List<Maquina> maquinas = new ArrayList<>(maquinaService.listarActivas());
        // Igual que Casino Victory: las de baja solo salen si tuvieron lecturas en el rango
        maquinaService.listarBajas().stream().filter(m -> porMaquina.containsKey(m.getId())).forEach(maquinas::add);
        maquinas.sort(Comparator.comparing(Maquina::getCodigo));
        List<FilaMeses> filas = new ArrayList<>();
        for (Maquina m : maquinas) {
            BigDecimal[] valores = porMaquina.getOrDefault(m.getId(), new BigDecimal[meses.size()]);
            filas.add(new FilaMeses(m, fija(valores), total(valores), promedio(valores)));
        }
        return new ResultadoMeses(meses, filas, fija(totales), total(totales), promedio(totales));
    }

    private static BigDecimal sumar(BigDecimal acumulado, BigDecimal valor) {
        return acumulado == null ? valor : acumulado.add(valor);
    }

    private static List<BigDecimal> fija(BigDecimal[] valores) {
        return Collections.unmodifiableList(Arrays.asList(valores));
    }

    private static BigDecimal total(BigDecimal[] valores) {
        return Arrays.stream(valores).filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /** Total entre los meses con utilidad registrada, a peso; null si no hay ninguno. */
    private static BigDecimal promedio(BigDecimal[] valores) {
        long conDato = Arrays.stream(valores).filter(Objects::nonNull).count();
        return conDato == 0 ? null : total(valores).divide(BigDecimal.valueOf(conDato), 0, RoundingMode.HALF_UP);
    }

    // ==================== HOJA Y PDF ====================

    /** El contenido del PDF y de la vista «Hoja». */
    public InformeHoja hoja(ResultadoMeses r, LocalDate desde, LocalDate hasta) {
        String periodo = periodo(desde, hasta);
        if (r.filas().isEmpty()) {
            return InformeHoja.vacio(NOMBRE, TITULO, periodo, List.of(),
                "No hay máquinas para mostrar en este rango de fechas.");
        }
        List<String[]> indicadores = new ArrayList<>();
        indicadores.add(new String[] {"Máquinas", Diseno.entero(r.filas().size())});
        indicadores.add(new String[] {"Utilidad total", Diseno.moneda(r.total())});
        indicadores.add(new String[] {"Promedio por mes", valor(r.promedio())});
        indicadores.add(new String[] {"Mejor mes", mejorMes(r)});
        List<Bloque> bloques = new ArrayList<>();
        int cantidad = r.meses().size();
        for (int i = 0; i < cantidad; i += MESES_POR_TABLA) {
            bloques.add(bloque(r, i, Math.min(i + MESES_POR_TABLA, cantidad)));
        }
        return new InformeHoja(NOMBRE, TITULO, periodo, List.of(), "", indicadores, bloques, NOTA);
    }

    /** Tabla con los meses {@code desde}..{@code hasta}; el total y el promedio van solo en la última. */
    private static Bloque bloque(ResultadoMeses r, int desde, int hasta) {
        boolean varias = r.meses().size() > MESES_POR_TABLA;
        boolean ultima = hasta == r.meses().size();
        boolean conJuego = r.meses().size() <= MESES_POR_TABLA / 2;
        List<String> columnas = new ArrayList<>(List.of("Código", "Nombre"));
        List<Lado> lados = new ArrayList<>(List.of(Lado.CENTRO, Lado.IZQUIERDA));
        if (conJuego) {
            columnas.add("Juego");
            lados.add(Lado.IZQUIERDA);
        }
        r.meses().subList(desde, hasta).forEach(mes -> columnas.add(nombre(mes)));
        if (ultima) {
            columnas.addAll(List.of("Total utilidad", "Promedio mes"));
        }
        while (lados.size() < columnas.size()) {
            lados.add(Lado.DERECHA);
        }
        List<FilaHoja> filas = new ArrayList<>();
        for (FilaMeses f : r.filas()) {
            List<String> textos = new ArrayList<>(List.of(f.codigoTexto(), vacioSiNulo(f.maquina().getNombre())));
            if (conJuego) {
                textos.add(vacioSiNulo(f.maquina().getJuego()));
            }
            filas.add(fila(Fila.DATO, textos, f.meses().subList(desde, hasta), ultima, f.total(), f.promedio()));
        }
        List<String> total = new ArrayList<>(List.of("Total", ""));
        if (conJuego) {
            total.add("");
        }
        filas.add(fila(Fila.TOTAL, total, r.totales().subList(desde, hasta), ultima, r.total(), r.promedio()));
        String seccion = varias ? nombre(r.meses().get(desde)) + " a " + nombre(r.meses().get(hasta - 1)) : "";
        return new Bloque(seccion, columnas, lados, filas, ultima ? 2 : 0);
    }

    private static FilaHoja fila(Fila tipo, List<String> textos, List<BigDecimal> meses, boolean conTotal,
                                 BigDecimal total, BigDecimal promedio) {
        List<BigDecimal> valores = new ArrayList<>(meses);
        if (conTotal) {
            valores.add(total);
            valores.add(promedio);
        }
        Set<Integer> rojas = new HashSet<>();
        for (BigDecimal valor : valores) {
            if (valor != null && valor.signum() < 0) {
                rojas.add(textos.size());
            }
            textos.add(valor(valor));
        }
        return new FilaHoja(tipo, false, textos, rojas);
    }

    private static String mejorMes(ResultadoMeses r) {
        int mejor = -1;
        for (int i = 0; i < r.totales().size(); i++) {
            BigDecimal valor = r.totales().get(i);
            if (valor != null && (mejor < 0 || valor.compareTo(r.totales().get(mejor)) > 0)) {
                mejor = i;
            }
        }
        return mejor < 0 ? SIN_DATO : nombre(r.meses().get(mejor)) + " · " + Diseno.moneda(r.totales().get(mejor));
    }

    public void exportarPDF(LocalDate desde, LocalDate hasta, String ruta) throws Exception {
        PdfHoja.exportar(hoja(generar(desde, hasta), desde, hasta), ruta, true, 8.5f, true);
    }

    // ==================== TEXTO ====================

    public String texto(ResultadoMeses r, LocalDate desde, LocalDate hasta) {
        StringBuilder sb = new StringBuilder(TITULO.toUpperCase()).append("\n").append(periodo(desde, hasta))
            .append("\n");
        if (r.filas().isEmpty()) {
            return sb.append("No hay máquinas para mostrar.\n").toString();
        }
        String raya = "=".repeat(36 + 15 * r.meses().size() + 32) + "\n";
        sb.append(raya).append(String.format("%-12s %-22s ", "CODIGO", "NOMBRE"));
        r.meses().forEach(mes -> sb.append(String.format("%15s", nombre(mes).toUpperCase())));
        sb.append(String.format("%16s%16s%n", "TOTAL", "PROMEDIO MES")).append(raya.replace('=', '-'));
        for (FilaMeses f : r.filas()) {
            linea(sb, f.codigoTexto(), f.maquina().getNombre(), f.meses(), f.total(), f.promedio());
        }
        sb.append(raya);
        linea(sb, "TOTAL", "", r.totales(), r.total(), r.promedio());
        return sb.append("\n").append(NOTA).append("\n").toString();
    }

    private static void linea(StringBuilder sb, String codigo, String nombre, List<BigDecimal> meses,
                              BigDecimal total, BigDecimal promedio) {
        String corto = vacioSiNulo(nombre);
        corto = corto.length() <= 22 ? corto : corto.substring(0, 21) + "…";
        sb.append(String.format("%-12s %-22s ", codigo, corto));
        meses.forEach(mes -> sb.append(String.format("%15s", valor(mes))));
        sb.append(String.format("%16s%16s%n", valor(total), valor(promedio)));
    }

    // ==================== EXCEL ====================

    public void exportarExcel(LocalDate desde, LocalDate hasta, String ruta) throws Exception {
        ResultadoMeses r = generar(desde, hasta);
        int primerMes = 5;
        int ultimoMes = primerMes + r.meses().size() - 1;
        ExcelEstilo estilos = new ExcelEstilo(TemaPdf.VERDE);
        HojaExcel hoja = new HojaExcel(estilos, NOMBRE, ultimoMes + 3, true).congelarColumnas(3);
        hoja.titulo(TITULO, periodo(desde, hasta));
        if (r.filas().isEmpty()) {
            hoja.nota("No hay máquinas para mostrar en este rango de fechas.");
            hoja.terminar(false, false);
            estilos.guardar(ruta);
            return;
        }
        List<String> titulos = new ArrayList<>(List.of("Código", "Denominación", "Nombre", "Serial", "Juego"));
        HorizontalAlignment cen = HorizontalAlignment.CENTER;
        HorizontalAlignment izq = HorizontalAlignment.LEFT;
        List<HorizontalAlignment> lados = new ArrayList<>(List.of(cen, cen, izq, izq, izq));
        r.meses().forEach(mes -> titulos.add(nombre(mes)));
        titulos.addAll(List.of("Total utilidad", "Promedio mes"));
        while (lados.size() < titulos.size()) {
            lados.add(HorizontalAlignment.RIGHT);
        }
        hoja.encabezado(titulos.toArray(String[]::new), lados.toArray(HorizontalAlignment[]::new));
        int primera = hoja.siguienteFila();
        for (FilaMeses f : r.filas()) {
            int numero = hoja.siguienteFila();
            Maquina m = f.maquina();
            HojaExcel.FilaExcel fila = hoja.fila(Rol.DATO);
            if (m.isActiva()) {
                fila.id(m.getCodigo());
            } else {
                fila.centro(f.codigoTexto());
            }
            denominacion(fila, m.getDenominacion());
            fila.texto(m.getNombre()).texto(m.getSerial()).texto(m.getJuego());
            for (BigDecimal mes : f.meses()) {
                if (mes == null) {
                    fila.centro(SIN_DATO);
                } else {
                    fila.moneda(mes);
                }
            }
            totalYPromedio(fila.rol(Rol.GRUPO), primerMes, ultimoMes, numero, f.promedio() != null);
        }
        int ultima = hoja.siguienteFila() - 1;
        int numero = hoja.siguienteFila();
        HojaExcel.FilaExcel total = hoja.fila(Rol.TOTAL).texto("Total").vacio().vacio().vacio().vacio();
        for (int i = 0; i < r.meses().size(); i++) {
            if (r.totales().get(i) == null) {
                total.centro(SIN_DATO);
            } else {
                // SUBTOTAL: al filtrar en Excel, suma solo las filas visibles
                total.formulaMoneda("SUBTOTAL(109," + HojaExcel.ref(primerMes + i, primera) + ":"
                    + HojaExcel.ref(primerMes + i, ultima) + ")");
            }
        }
        totalYPromedio(total, primerMes, ultimoMes, numero, r.promedio() != null);
        hoja.nota(NOTA);
        hoja.terminar(true, true);
        estilos.guardar(ruta);
    }

    /** AVERAGE pasa por alto los meses con raya, igual que el promedio del informe. */
    private static void totalYPromedio(HojaExcel.FilaExcel fila, int primerMes, int ultimoMes, int numero,
                                       boolean conDatos) {
        String rango = "(" + HojaExcel.ref(primerMes, numero) + ":" + HojaExcel.ref(ultimoMes, numero) + ")";
        fila.formulaMoneda("SUM" + rango);
        if (conDatos) {
            fila.formulaMoneda("AVERAGE" + rango);
        } else {
            fila.centro(SIN_DATO);
        }
    }

    private static void denominacion(HojaExcel.FilaExcel fila, BigDecimal valor) {
        BigDecimal corta = valor == null ? null : valor.stripTrailingZeros();
        if (corta != null && corta.scale() <= 0) {
            fila.id(corta.longValue());
        } else {
            fila.centro(corta == null ? "" : corta.toPlainString());
        }
    }

    // ==================== AUXILIARES ====================

    /** "Ene 2026" */
    static String nombre(YearMonth mes) {
        return MESES[mes.getMonthValue() - 1] + " " + mes.getYear();
    }

    private static String periodo(LocalDate desde, LocalDate hasta) {
        return "Del " + fecha(desde) + " al " + fecha(hasta);
    }

    private static String fecha(LocalDate fecha) {
        return fecha.format(LARGA).replace(".", "");
    }

    private static String valor(BigDecimal valor) {
        return valor == null ? SIN_DATO : Diseno.moneda(valor);
    }

    private static String vacioSiNulo(String texto) {
        return texto == null ? "" : texto;
    }
}
