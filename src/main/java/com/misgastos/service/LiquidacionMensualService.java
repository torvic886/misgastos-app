package com.misgastos.service;

import com.misgastos.model.ClaveLiquidacion;
import com.misgastos.model.Maquina;
import com.misgastos.model.ParametroLiquidacion;
import com.misgastos.service.LecturaService.UtilidadMaquina;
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
import com.misgastos.service.diseno.TemaPdf;
import com.misgastos.util.SelectorMes;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.apache.poi.ss.usermodel.HorizontalAlignment;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * Informe «Liquidación mensual de máquinas» (DEC-114): la utilidad del mes (la misma de Casino Victory) y lo
 * que se paga por ella, con los valores de {@link ParametroLiquidacionService}. Solo lectura.
 */
@Service
public class LiquidacionMensualService {

    public static final String NOMBRE = "Liquidación mensual de máquinas";
    private static final List<Lado> LADOS = List.of(Lado.CENTRO, Lado.CENTRO, Lado.IZQUIERDA, Lado.IZQUIERDA,
        Lado.IZQUIERDA, Lado.DERECHA, Lado.DERECHA, Lado.DERECHA, Lado.DERECHA, Lado.DERECHA, Lado.DERECHA,
        Lado.DERECHA, Lado.DERECHA);
    private static final int UTILIDAD = 5;
    private static final int RETENCION = 11;
    private static final int TOTAL = 12;

    /**
     * Lo que le toca a una máquina. Online y gastos se reparten por igual entre las del mes.
     *
     * @param delMes se tenía al cerrar el mes: lleva IVA, Online y gastos (si no, van en cero)
     */
    public record FilaLiquidacion(Maquina maquina, BigDecimal utilidad, BigDecimal porcentaje, BigDecimal coljuegos,
                                  boolean delMes, BigDecimal iva, BigDecimal online, BigDecimal gastos,
                                  BigDecimal retencion) {
        public BigDecimal total() {
            return porcentaje.add(coljuegos).add(iva).add(online).add(gastos).add(retencion);
        }

        String codigoTexto() {
            return maquina.getCodigo() + (maquina.isActiva() ? "" : " (baja)");
        }
    }

    /** Los importes van sin redondear; se redondean solo al mostrarlos. */
    public record Liquidacion(YearMonth mes, Map<ClaveLiquidacion, BigDecimal> valores, List<FilaLiquidacion> filas,
                              long maquinasIva, BigDecimal utilidad, BigDecimal porcentaje, BigDecimal coljuegos,
                              BigDecimal iva, BigDecimal online, BigDecimal gastos, BigDecimal retencion) {

        public BigDecimal sinRetencion() {
            return porcentaje.add(coljuegos).add(iva).add(online).add(gastos);
        }

        public BigDecimal total() {
            return sinRetencion().add(retencion);
        }
    }

    @Autowired
    private LecturaService lecturaService;
    @Autowired
    private MaquinaService maquinaService;
    @Autowired
    private ParametroLiquidacionService parametros;

    // ==================== DATOS ====================

    /** Qué valores faltan para ese mes, con dónde ponerlos; null si están todos. */
    public String faltantes(YearMonth mes) {
        Set<ClaveLiquidacion> hay = parametros.vigentes(mes).keySet();
        String faltan = Arrays.stream(ClaveLiquidacion.values()).filter(c -> !hay.contains(c))
            .map(ClaveLiquidacion::getEtiqueta).collect(Collectors.joining(", "));
        return faltan.isEmpty() ? null : "Para " + SelectorMes.nombre(mes).toLowerCase() + " falta el valor de: "
            + faltan + ".\nPonlo en Máquinas › Parámetros.";
    }

    public Liquidacion generar(YearMonth mes) {
        String faltan = faltantes(mes);
        if (faltan != null) {
            throw new IllegalStateException(faltan);
        }
        Map<ClaveLiquidacion, BigDecimal> valores = new EnumMap<>(ClaveLiquidacion.class);
        for (ParametroLiquidacion p : parametros.vigentes(mes).values()) {
            valores.put(p.getClave(), p.getValor());
        }
        List<FilaLiquidacion> filas = filas(mes, valores);
        BigDecimal utilidad = BigDecimal.ZERO;
        BigDecimal porcentaje = BigDecimal.ZERO;
        BigDecimal coljuegos = BigDecimal.ZERO;
        for (FilaLiquidacion f : filas) {
            utilidad = utilidad.add(f.utilidad());
            porcentaje = porcentaje.add(f.porcentaje());
            coljuegos = coljuegos.add(f.coljuegos());
        }
        long maquinasIva = filas.stream().filter(FilaLiquidacion::delMes).count();
        return new Liquidacion(mes, valores, filas, maquinasIva, utilidad, porcentaje, coljuegos,
            valores.get(ClaveLiquidacion.IVA).multiply(BigDecimal.valueOf(maquinasIva)),
            valores.get(ClaveLiquidacion.ONLINE), valores.get(ClaveLiquidacion.GASTOS_ADMINISTRATIVOS),
            parte(utilidad.max(BigDecimal.ZERO), valores.get(ClaveLiquidacion.RETENCION)));
    }

    private record MaquinaDelMes(Maquina maquina, BigDecimal utilidad, boolean delMes) {
    }

    /** Las máquinas que se tenían al cerrar el mes y las que, sin tenerse ya, tuvieron lecturas en él. */
    private List<FilaLiquidacion> filas(YearMonth mes, Map<ClaveLiquidacion, BigDecimal> valores) {
        LocalDate fin = mes.atEndOfMonth();
        Map<Long, UtilidadMaquina> utilidades = lecturaService.utilidadesPorMaquina(mes.atDay(1), fin);
        List<Maquina> todas = new ArrayList<>(maquinaService.listarActivas());
        todas.addAll(maquinaService.listarBajas());
        todas.sort(Comparator.comparing(Maquina::getCodigo));
        List<MaquinaDelMes> visibles = new ArrayList<>();
        for (Maquina m : todas) {
            UtilidadMaquina u = LecturaService.utilidadDe(utilidades, m);
            boolean delMes = seTenia(m, fin);
            if (delMes || u.tieneLecturas()) {
                visibles.add(new MaquinaDelMes(m, u.utilidad(), delMes));
            }
        }
        return repartir(visibles, valores);
    }

    private static List<FilaLiquidacion> repartir(List<MaquinaDelMes> visibles,
                                                  Map<ClaveLiquidacion, BigDecimal> valores) {
        long delMes = visibles.stream().filter(MaquinaDelMes::delMes).count();
        boolean hayRetencion = visibles.stream().map(MaquinaDelMes::utilidad)
            .reduce(BigDecimal.ZERO, BigDecimal::add).signum() > 0;
        BigDecimal online = entre(valores.get(ClaveLiquidacion.ONLINE), delMes);
        BigDecimal gastos = entre(valores.get(ClaveLiquidacion.GASTOS_ADMINISTRATIVOS), delMes);
        List<FilaLiquidacion> filas = new ArrayList<>();
        for (MaquinaDelMes v : visibles) {
            BigDecimal porcentaje = parte(v.utilidad().max(BigDecimal.ZERO), valores.get(ClaveLiquidacion.PORCENTAJE));
            filas.add(new FilaLiquidacion(v.maquina(), v.utilidad(), porcentaje,
                parte(porcentaje, valores.get(ClaveLiquidacion.COLJUEGOS)), v.delMes(),
                v.delMes() ? valores.get(ClaveLiquidacion.IVA) : BigDecimal.ZERO,
                v.delMes() ? online : BigDecimal.ZERO, v.delMes() ? gastos : BigDecimal.ZERO,
                hayRetencion ? parte(v.utilidad(), valores.get(ClaveLiquidacion.RETENCION)) : BigDecimal.ZERO));
        }
        return filas;
    }

    private static BigDecimal entre(BigDecimal valor, long maquinas) {
        return maquinas == 0 ? BigDecimal.ZERO : valor.divide(BigDecimal.valueOf(maquinas), 10, RoundingMode.HALF_UP);
    }

    private static boolean seTenia(Maquina m, LocalDate dia) {
        boolean yaEstaba = m.getFechaAlta() == null || !m.getFechaAlta().isAfter(dia);
        return yaEstaba && (m.isActiva() || m.getFechaBaja() != null && m.getFechaBaja().isAfter(dia));
    }

    private static BigDecimal parte(BigDecimal valor, BigDecimal porcentaje) {
        return valor.multiply(porcentaje).movePointLeft(2);
    }

    // ==================== HOJA Y PDF ====================

    public InformeHoja hoja(Liquidacion r) {
        String mes = SelectorMes.nombre(r.mes());
        if (r.filas().isEmpty()) {
            return InformeHoja.vacio(NOMBRE, NOMBRE, mes, List.of(), "No hay máquinas para mostrar en este mes.");
        }
        List<FilaHoja> filas = new ArrayList<>();
        for (FilaLiquidacion f : r.filas()) {
            Maquina m = f.maquina();
            filas.add(new FilaHoja(Fila.DATO, false, List.of(f.codigoTexto(), den(m.getDenominacion()),
                vacio(m.getNombre()), vacio(m.getSerial()), vacio(m.getJuego()), Diseno.moneda(f.utilidad()),
                Diseno.moneda(f.porcentaje()), Diseno.moneda(f.coljuegos()), Diseno.moneda(f.iva()),
                Diseno.moneda(f.online()), Diseno.moneda(f.gastos()), Diseno.moneda(f.retencion()),
                Diseno.moneda(f.total())), rojas(f.utilidad(), f.retencion(), f.total())));
        }
        filas.add(new FilaHoja(Fila.TOTAL, false, List.of("Total", "", "", "", "", Diseno.moneda(r.utilidad()),
            Diseno.moneda(r.porcentaje()), Diseno.moneda(r.coljuegos()), Diseno.moneda(r.iva()),
            Diseno.moneda(r.online()), Diseno.moneda(r.gastos()), Diseno.moneda(r.retencion()),
            Diseno.moneda(r.total())), rojas(r.utilidad(), r.retencion(), r.total())));
        List<FilaHoja> totales = List.of(
            FilaHoja.de(Fila.DATO, "Total sin retención", Diseno.moneda(r.sinRetencion())),
            FilaHoja.de(Fila.DESTACADA, "Total a pagar", Diseno.moneda(r.total())));
        return new InformeHoja(NOMBRE, NOMBRE, mes, List.of(), "",
            List.of(new String[] {"Máquinas que pagan IVA", Diseno.entero(r.maquinasIva())},
                new String[] {"Utilidad del mes", Diseno.moneda(r.utilidad())},
                new String[] {"Total sin retención", Diseno.moneda(r.sinRetencion())},
                new String[] {"Total a pagar", Diseno.moneda(r.total())}),
            List.of(new Bloque("", columnas(r), LADOS, filas, 1),
                new Bloque("", List.of(), List.of(Lado.IZQUIERDA, Lado.DERECHA), totales)),
            nota(r));
    }

    private static Set<Integer> rojas(BigDecimal utilidad, BigDecimal retencion, BigDecimal total) {
        Set<Integer> rojas = new HashSet<>();
        if (utilidad.signum() < 0) {
            rojas.add(UTILIDAD);
        }
        if (retencion.signum() < 0) {
            rojas.add(RETENCION);
        }
        if (total.signum() < 0) {
            rojas.add(TOTAL);
        }
        return rojas;
    }

    private static List<String> columnas(Liquidacion r) {
        return List.of("Código", "Den.", "Nombre", "Serial", "Juego", "Utilidad",
            "Porcentaje\n" + valor(r, ClaveLiquidacion.PORCENTAJE),
            "Coljuegos\nadmon. " + valor(r, ClaveLiquidacion.COLJUEGOS), "IVA\n" + valor(r, ClaveLiquidacion.IVA),
            "Online", "Gastos\nadmin.", "Retención\nventas " + valor(r, ClaveLiquidacion.RETENCION), "Total\na pagar");
    }

    private static String valor(Liquidacion r, ClaveLiquidacion clave) {
        return ParametroLiquidacionService.mostrar(clave, r.valores().get(clave));
    }

    private static String nota(Liquidacion r) {
        return "El porcentaje no se cobra a las máquinas con utilidad negativa. Coljuegos se calcula sobre el porcentaje. "
            + "IVA: " + valor(r, ClaveLiquidacion.IVA) + " por " + Diseno.entero(r.maquinasIva())
            + " máquinas que hay al cerrar el mes; Online y los gastos se reparten por igual entre ellas. "
            + "La retención de una máquina que perdió resta del total. Cada valor se muestra sin centavos.";
    }

    public void exportarPDF(YearMonth mes, String ruta) throws Exception {
        PdfHoja.exportar(hoja(generar(mes)), ruta, true, 8.5f, true);
    }

    // ==================== TEXTO ====================

    public String texto(Liquidacion r) {
        String fmt = "%-12s %-5s %-18s %-14s %-20s %15s %14s %12s %11s %11s %11s %12s %14s%n";
        String raya = "-".repeat(182) + "\n";
        StringBuilder sb = new StringBuilder(NOMBRE.toUpperCase()).append("\n")
            .append(SelectorMes.nombre(r.mes())).append("\n").append(raya.replace('-', '='))
            .append(String.format(fmt, "CODIGO", "DEN", "NOMBRE", "SERIAL", "JUEGO", "UTILIDAD",
                valor(r, ClaveLiquidacion.PORCENTAJE), "COLJ. " + valor(r, ClaveLiquidacion.COLJUEGOS), "IVA", "ONLINE",
                "GASTOS AD.", "RETENC. " + valor(r, ClaveLiquidacion.RETENCION), "TOTAL A PAGAR")).append(raya);
        for (FilaLiquidacion f : r.filas()) {
            Maquina m = f.maquina();
            sb.append(String.format(fmt, f.codigoTexto(), den(m.getDenominacion()), corto(m.getNombre(), 18),
                corto(m.getSerial(), 14), corto(m.getJuego(), 20), Diseno.moneda(f.utilidad()),
                Diseno.moneda(f.porcentaje()), Diseno.moneda(f.coljuegos()), Diseno.moneda(f.iva()),
                Diseno.moneda(f.online()), Diseno.moneda(f.gastos()), Diseno.moneda(f.retencion()),
                Diseno.moneda(f.total())));
        }
        sb.append(raya);
        linea(sb, "Utilidad del mes", r.utilidad());
        sb.append("\n");
        linea(sb, "Porcentaje " + valor(r, ClaveLiquidacion.PORCENTAJE), r.porcentaje());
        linea(sb, "Coljuegos administración " + valor(r, ClaveLiquidacion.COLJUEGOS), r.coljuegos());
        linea(sb, "IVA (" + valor(r, ClaveLiquidacion.IVA) + " x " + r.maquinasIva() + " máquinas)", r.iva());
        linea(sb, "Online", r.online());
        linea(sb, "Gastos administrativos", r.gastos());
        linea(sb, "TOTAL SIN RETENCIÓN", r.sinRetencion());
        linea(sb, "Retención de ventas " + valor(r, ClaveLiquidacion.RETENCION), r.retencion());
        linea(sb, "TOTAL A PAGAR", r.total());
        return sb.append("\n").append(nota(r)).append("\n").toString();
    }

    private static void linea(StringBuilder sb, String nombre, BigDecimal valor) {
        sb.append(String.format("%-45s %18s%n", nombre, Diseno.moneda(valor)));
    }

    // ==================== EXCEL ====================

    public void exportarExcel(YearMonth mes, String ruta) throws Exception {
        Liquidacion r = generar(mes);
        ExcelEstilo estilos = new ExcelEstilo(TemaPdf.VERDE);
        HojaExcel hoja = new HojaExcel(estilos, "Liquidación mensual", 13, true).congelarColumnas(3);
        hoja.titulo(NOMBRE, SelectorMes.nombre(mes));
        if (r.filas().isEmpty()) {
            hoja.nota("No hay máquinas para mostrar en este mes.");
            hoja.terminar(false, false);
            estilos.guardar(ruta);
            return;
        }
        hoja.encabezado(columnas(r).stream().map(c -> c.replace('\n', ' ')).toArray(String[]::new),
            LADOS.stream().map(LiquidacionMensualService::alineacion).toArray(HorizontalAlignment[]::new));
        int primera = hoja.siguienteFila();
        for (FilaLiquidacion f : r.filas()) {
            int numero = hoja.siguienteFila();
            Maquina m = f.maquina();
            HojaExcel.FilaExcel fila = hoja.fila(Rol.DATO);
            if (m.isActiva()) {
                fila.id(m.getCodigo());
            } else {
                fila.centro(f.codigoTexto());
            }
            fila.centro(den(m.getDenominacion())).texto(m.getNombre()).texto(m.getSerial()).texto(m.getJuego())
                .moneda(f.utilidad())
                .formulaMoneda("MAX(" + HojaExcel.ref(5, numero) + ",0)*" + factor(r, ClaveLiquidacion.PORCENTAJE))
                .formulaMoneda(HojaExcel.ref(6, numero) + "*" + factor(r, ClaveLiquidacion.COLJUEGOS))
                .moneda(f.iva());
            if (f.delMes()) {
                fila.formulaMoneda(r.online().toPlainString() + "/" + r.maquinasIva())
                    .formulaMoneda(r.gastos().toPlainString() + "/" + r.maquinasIva());
            } else {
                fila.moneda(f.online()).moneda(f.gastos());
            }
            if (r.utilidad().signum() > 0) {
                fila.formulaMoneda(HojaExcel.ref(5, numero) + "*" + factor(r, ClaveLiquidacion.RETENCION));
            } else {
                fila.moneda(f.retencion());
            }
            fila.formulaMoneda(sumaDeLaFila(numero, RETENCION));
        }
        int ultima = hoja.siguienteFila() - 1;
        int numero = hoja.siguienteFila();
        HojaExcel.FilaExcel total = hoja.fila(Rol.TOTAL).texto("Total").vacio().vacio().vacio().vacio();
        for (int columna = UTILIDAD; columna <= 7; columna++) {
            total.formulaMoneda("SUM(" + HojaExcel.ref(columna, primera) + ":" + HojaExcel.ref(columna, ultima) + ")");
        }
        total.formulaMoneda(r.valores().get(ClaveLiquidacion.IVA).toPlainString() + "*" + r.maquinasIva())
            .moneda(r.online()).moneda(r.gastos())
            .formulaMoneda("MAX(" + HojaExcel.ref(5, numero) + ",0)*" + factor(r, ClaveLiquidacion.RETENCION))
            .formulaMoneda(sumaDeLaFila(numero, RETENCION));
        hoja.espacio();
        filaTotal(hoja, Rol.GRUPO, "Total sin retención", numero, RETENCION - 1);
        filaTotal(hoja, Rol.TOTAL, "Total a pagar", numero, RETENCION);
        hoja.nota(nota(r));
        hoja.terminar(false, true);
        estilos.guardar(ruta);
    }

    /** Suma la fila Total desde el porcentaje hasta esa columna. */
    private static void filaTotal(HojaExcel hoja, Rol rol, String nombre, int filaTotal, int hasta) {
        HojaExcel.FilaExcel fila = hoja.fila(rol).texto(nombre);
        for (int i = 1; i < TOTAL; i++) {
            fila.vacio();
        }
        fila.formulaMoneda(sumaDeLaFila(filaTotal, hasta));
    }

    /** Desde el porcentaje hasta esa columna. */
    private static String sumaDeLaFila(int fila, int hasta) {
        return "SUM(" + HojaExcel.ref(6, fila) + ":" + HojaExcel.ref(hasta, fila) + ")";
    }

    /** El porcentaje dentro de una fórmula: "12.00/100". */
    private static String factor(Liquidacion r, ClaveLiquidacion clave) {
        return r.valores().get(clave).toPlainString() + "/100";
    }

    private static HorizontalAlignment alineacion(Lado lado) {
        return switch (lado) {
            case IZQUIERDA -> HorizontalAlignment.LEFT;
            case CENTRO -> HorizontalAlignment.CENTER;
            case DERECHA -> HorizontalAlignment.RIGHT;
        };
    }

    // ==================== AUXILIARES ====================

    private static String den(BigDecimal valor) {
        return valor == null ? "" : valor.stripTrailingZeros().toPlainString();
    }

    private static String vacio(String texto) {
        return texto == null ? "" : texto;
    }

    private static String corto(String texto, int maximo) {
        String t = vacio(texto);
        return t.length() <= maximo ? t : t.substring(0, maximo - 1) + "…";
    }
}
