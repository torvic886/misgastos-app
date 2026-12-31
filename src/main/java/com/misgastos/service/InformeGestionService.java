package com.misgastos.service;

import java.math.BigDecimal;
import java.text.Normalizer;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.apache.poi.ss.usermodel.HorizontalAlignment;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.misgastos.model.Gasto;
import com.misgastos.model.Maquina;
import com.misgastos.service.ContadoresInformeService.FilaCasino;
import com.misgastos.service.ContadoresInformeService.ResultadoCasino;
import com.misgastos.service.PromedioService.FilaPromedio;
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

/**
 * Informe Mensual de Gestión: un Excel con 4 hojas (Contadores, Categoría y producto,
 * Utilidad y Promedio) y un PDF con las mismas 4 partes (DEC-095). Venta y contadores cubren el mes completo; los gastos usan el rango elegido.
 */
@Service
public class InformeGestionService {

    private static final Logger log = LoggerFactory.getLogger(InformeGestionService.class);

    private static final String[] MESES = {"ENERO", "FEBRERO", "MARZO", "ABRIL", "MAYO", "JUNIO", "JULIO",
        "AGOSTO", "SEPTIEMBRE", "OCTUBRE", "NOVIEMBRE", "DICIEMBRE"};

    private static final String HOJA_CONTADORES = "Contadores";
    private static final String HOJA_CATEGORIAS = "Categoría y producto";
    private static final String HOJA_UTILIDAD = "Utilidad";
    private static final String HOJA_PROMEDIO = "Promedio";

    /** SUMA y RESTA cambian la utilidad; INFORMATIVO solo se muestra. */
    public enum Tipo {
        SUMA, RESTA, INFORMATIVO
    }

    /** Fila extraordinaria de la hoja Utilidad (retenciones, datáfonos, Nequi, otros). */
    public record Extra(String concepto, BigDecimal valor, Tipo tipo) {
    }

    @Autowired
    private GastoService gastoService;

    @Autowired
    private ContadoresInformeService contadoresInformeService;

    @Autowired
    private PromedioService promedioService;

    // ==================== SUGERIDOS ====================

    /**
     * Datáfonos y Nequi del mes, sumados de los gastos cuyo producto o categoría los nombre.
     * El diálogo los muestra para que el usuario los revise antes de generar.
     */
    public List<Extra> sugeridos(int anio, int mes) {
        YearMonth ym = YearMonth.of(anio, mes);
        return sugeridos(anio, mes, ym.atDay(1), ym.atEndOfMonth());
    }

    /** Igual, pero con los gastos del rango elegido (datáfonos y Nequi salen de los gastos). */
    public List<Extra> sugeridos(int anio, int mes, LocalDate gastosDesde, LocalDate gastosHasta) {
        List<Gasto> gastos = gastoService.listarPorPeriodo(gastosDesde, gastosHasta);
        BigDecimal datafonos = BigDecimal.ZERO;
        BigDecimal nequi = BigDecimal.ZERO;
        for (Gasto g : gastos) {
            String texto = norm(g.getProducto()) + " " + norm(g.getCategoria().getNombre());
            if (texto.contains("datafono")) {
                datafonos = datafonos.add(g.getValorTotal());
            } else if (texto.contains("nequi")) {
                nequi = nequi.add(g.getValorTotal());
            }
        }
        log.debug("Informe de gestión: sugeridos {}-{} (gastos {} a {}): datáfonos={} nequi={}", anio, mes,
            gastosDesde, gastosHasta, datafonos, nequi);
        List<Extra> lista = new ArrayList<>();
        lista.add(new Extra("Ingreso de plata por retenciones", BigDecimal.ZERO, Tipo.SUMA));
        lista.add(new Extra("Valor total datáfonos", datafonos, Tipo.SUMA));
        lista.add(new Extra("Nequi", nequi, Tipo.SUMA));
        return lista;
    }
    
    public record Resumen(BigDecimal venta, BigDecimal gastos, int transacciones, int categorias) {
    }

    /** Cifras del mes con la misma lista de gastos que usa la hoja Categoría y producto. */
    public Resumen resumen(int anio, int mes) {
        YearMonth ym = YearMonth.of(anio, mes);
        return resumen(anio, mes, ym.atDay(1), ym.atEndOfMonth());
    }

    /** Venta del mes completo; gastos del rango elegido. */
    public Resumen resumen(int anio, int mes, LocalDate gastosDesde, LocalDate gastosHasta) {
        YearMonth ym = YearMonth.of(anio, mes);
        BigDecimal venta = contadoresInformeService.generarCasino(ym.atDay(1), ym.atEndOfMonth()).total();
        List<Gasto> gastos = gastoService.listarPorPeriodo(gastosDesde, gastosHasta);
        BigDecimal total = BigDecimal.ZERO;
        for (Gasto g : gastos) {
            if (g.getValorTotal() != null) {
                total = total.add(g.getValorTotal());
            }
        }
        int categorias = (int) gastos.stream().map(g -> g.getCategoria().getNombre()).distinct().count();
        log.debug("Informe de gestión: resumen {}-{} venta={} gastos={} ({} a {}) transacciones={}", anio, mes,
            venta, total, gastosDesde, gastosHasta, gastos.size());
        return new Resumen(venta, total, gastos.size(), categorias);
    }

    /** Texto de la vista previa: resumen del mes, sin generar el Excel. */
    public String textoVistaPrevia(int anio, int mes, Resumen r) {
        YearMonth ym = YearMonth.of(anio, mes);
        return textoVistaPrevia(anio, mes, r, ym.atDay(1), ym.atEndOfMonth());
    }

    /** Categorías que se muestran en la vista previa, de mayor a menor gasto. */
    private static final int CATEGORIAS_VISTA_PREVIA = 5;

    /**
     * Vista previa con el mismo desglose que la hoja Utilidad del Excel (DEC-036): utilidad de las
     * máquinas, gastos del rango (y cuánto son inversiones), resultado antes de extraordinarios,
     * categorías con más gasto y Coljuegos. Avisa si los gastos no cubren el mismo mes que la venta.
     * Líneas de hasta 64 caracteres para que no se corten en la pantalla.
     */
    public String textoVistaPrevia(int anio, int mes, Resumen r, LocalDate gastosDesde, LocalDate gastosHasta) {
        YearMonth ym = YearMonth.of(anio, mes);
        List<Gasto> gastos = gastoService.listarPorPeriodo(gastosDesde, gastosHasta);
        Desglose desglose = desglosar(gastos);
        BigDecimal inversiones = desglose.inversiones();
        BigDecimal coljuegos = desglose.coljuegos();
        BigDecimal resultado = r.venta().subtract(r.gastos());

        StringBuilder sb = new StringBuilder();
        sb.append("INFORME MENSUAL DE GESTIÓN · ").append(MESES[mes - 1].toUpperCase(Locale.ROOT))
            .append(" ").append(anio).append("\n");
        sb.append("Venta y contadores: ").append(Diseno.fecha(ym.atDay(1))).append(" al ")
            .append(Diseno.fecha(ym.atEndOfMonth())).append("\n");
        sb.append("Gastos:             ").append(Diseno.fecha(gastosDesde)).append(" al ")
            .append(Diseno.fecha(gastosHasta)).append("\n");
        if (!gastosDesde.equals(ym.atDay(1)) || !gastosHasta.equals(ym.atEndOfMonth())) {
            sb.append("\n¡Ojo! Los gastos no cubren el mes completo de la venta:\n")
                .append("el resultado compara periodos distintos.\n");
        }
        sb.append("-".repeat(64)).append("\n");
        sb.append(linea("Utilidad de las máquinas (contadores)", Diseno.moneda(r.venta())));
        sb.append(linea("Gastos del periodo", "- " + Diseno.moneda(r.gastos())));
        if (inversiones.signum() != 0) {
            sb.append(linea("   de los cuales, inversiones", Diseno.moneda(inversiones)));
        }
        sb.append("-".repeat(64)).append("\n");
        sb.append(linea("Resultado antes de extraordinarios", Diseno.monedaConSigno(resultado)));
        sb.append("\nAl exportar se suman o restan los extraordinarios que\n")
            .append("indiques (retenciones, datáfonos, Nequi u otros) y se\n")
            .append("calcula la Utilidad del local.\n");

        List<Map.Entry<String, BigDecimal>> orden = desglose.categorias();
        if (!orden.isEmpty()) {
            sb.append("\nCATEGORÍAS CON MÁS GASTO\n");
            for (int i = 0; i < Math.min(CATEGORIAS_VISTA_PREVIA, orden.size()); i++) {
                Map.Entry<String, BigDecimal> e = orden.get(i);
                double pct = r.gastos().signum() == 0 ? 0
                    : e.getValue().doubleValue() / r.gastos().doubleValue() * 100;
                sb.append(String.format("   %-30s %18s %7s\n", recortar(e.getKey(), 30),
                    Diseno.moneda(e.getValue()), Diseno.porcentaje(pct)));
            }
            if (orden.size() > CATEGORIAS_VISTA_PREVIA) {
                sb.append("   y ").append(orden.size() - CATEGORIAS_VISTA_PREVIA).append(" categoría(s) más\n");
            }
        }
        if (coljuegos.signum() != 0) {
            sb.append("\n").append(linea("Coljuegos (informativo)", Diseno.moneda(coljuegos)));
        }
        sb.append("\nSe exporta a PDF o Excel: Contadores, Categoría y producto,\n")
            .append("Utilidad y Promedio.\n");
        return sb.toString();
    }

    /** Categorías de mayor a menor gasto, y lo que fue inversión y Coljuegos. */
    private record Desglose(List<Map.Entry<String, BigDecimal>> categorias, BigDecimal inversiones,
            BigDecimal coljuegos) {
    }

    private static Desglose desglosar(List<Gasto> gastos) {
        Map<String, BigDecimal> porCategoria = new HashMap<>();
        BigDecimal inversiones = BigDecimal.ZERO;
        BigDecimal coljuegos = BigDecimal.ZERO;
        for (Gasto g : gastos) {
            if (g.getValorTotal() == null || g.getCategoria() == null) {
                continue;
            }
            String categoria = g.getCategoria().getNombre();
            porCategoria.merge(categoria, g.getValorTotal(), BigDecimal::add);
            if (norm(categoria).contains("inversion")) {
                inversiones = inversiones.add(g.getValorTotal());
            }
            if (norm(g.getProducto()).equals("coljuegos")) {
                coljuegos = coljuegos.add(g.getValorTotal());
            }
        }
        List<Map.Entry<String, BigDecimal>> orden = new ArrayList<>(porCategoria.entrySet());
        orden.sort(Map.Entry.<String, BigDecimal>comparingByValue().reversed());
        return new Desglose(orden, inversiones, coljuegos);
    }

    /** Vista «Hoja» de la pantalla: el mismo resumen que {@link #textoVistaPrevia} (DEC-093). */
    public InformeHoja hoja(int anio, int mes, Resumen r, LocalDate gastosDesde, LocalDate gastosHasta) {
        YearMonth ym = YearMonth.of(anio, mes);
        Desglose desglose = desglosar(gastoService.listarPorPeriodo(gastosDesde, gastosHasta));
        BigDecimal resultado = r.venta().subtract(r.gastos());
        boolean mesCompleto = gastosDesde.equals(ym.atDay(1)) && gastosHasta.equals(ym.atEndOfMonth());

        List<FilaHoja> cuentas = new ArrayList<>();
        cuentas.add(new FilaHoja(Fila.DATO, r.venta().signum() < 0,
            List.of("Utilidad de las máquinas (contadores)", Diseno.moneda(r.venta()))));
        cuentas.add(FilaHoja.de(Fila.DATO, "Gastos del periodo", "- " + Diseno.moneda(r.gastos())));
        if (desglose.inversiones().signum() != 0) {
            cuentas.add(FilaHoja.de(Fila.DATO, "   de los cuales, inversiones", Diseno.moneda(desglose.inversiones())));
        }
        cuentas.add(new FilaHoja(Fila.TOTAL, resultado.signum() < 0,
            List.of("Resultado antes de extraordinarios", Diseno.monedaConSigno(resultado))));

        List<Bloque> bloques = new ArrayList<>();
        bloques.add(new Bloque("Resultado del mes", List.of(), List.of(Lado.IZQUIERDA, Lado.DERECHA), cuentas));
        List<Map.Entry<String, BigDecimal>> orden = desglose.categorias();
        if (!orden.isEmpty()) {
            List<FilaHoja> filas = new ArrayList<>();
            for (Map.Entry<String, BigDecimal> e : orden.subList(0, Math.min(CATEGORIAS_VISTA_PREVIA, orden.size()))) {
                double pct = r.gastos().signum() == 0 ? 0
                    : e.getValue().doubleValue() / r.gastos().doubleValue() * 100;
                filas.add(FilaHoja.de(filas.isEmpty() ? Fila.DESTACADA : Fila.DATO, e.getKey(),
                    Diseno.moneda(e.getValue()), Diseno.porcentaje(pct)));
            }
            if (orden.size() > CATEGORIAS_VISTA_PREVIA) {
                filas.add(FilaHoja.de(Fila.DATO,
                    "y " + (orden.size() - CATEGORIAS_VISTA_PREVIA) + " categoría(s) más", "", ""));
            }
            bloques.add(new Bloque("Categorías con más gasto", List.of("Categoría", "Gasto", "% del gasto"),
                List.of(Lado.IZQUIERDA, Lado.DERECHA, Lado.DERECHA), filas));
        }
        if (desglose.coljuegos().signum() != 0) {
            bloques.add(new Bloque("", List.of(), List.of(Lado.IZQUIERDA, Lado.DERECHA),
                List.of(FilaHoja.de(Fila.DATO, "Coljuegos (informativo)", Diseno.moneda(desglose.coljuegos())))));
        }

        String nombreMes = Diseno.nombreMes(mes) + " " + anio;
        return new InformeHoja("Informe mensual de gestión", "Informe mensual de gestión", nombreMes,
            List.of(
                new String[] {"Venta y contadores", Diseno.fecha(ym.atDay(1)) + " al " + Diseno.fecha(ym.atEndOfMonth())},
                new String[] {"Gastos", Diseno.fecha(gastosDesde) + " al " + Diseno.fecha(gastosHasta)}),
            mesCompleto ? "" : "¡Ojo! Los gastos no cubren el mes completo de la venta: el resultado compara "
                + "periodos distintos.",
            List.of(), bloques,
            "Al exportar se suman o restan los extraordinarios que indiques (retenciones, datáfonos, Nequi u otros) "
                + "y se calcula la Utilidad del local. Se exporta a PDF o Excel: Contadores, Categoría y "
                + "producto, Utilidad y Promedio.");
    }

    /** "Concepto ............ valor" en 64 caracteres. */
    private static String linea(String concepto, String valor) {
        return String.format("%-44s %19s", concepto, valor) + "\n";
    }

    private static String recortar(String texto, int largo) {
        return texto.length() <= largo ? texto : texto.substring(0, largo - 1) + "…";
    }

    // ==================== EXCEL ====================

    public void exportarExcel(int anio, int mes, List<Extra> extras, String ruta) throws Exception {
        YearMonth ym = YearMonth.of(anio, mes);
        exportarExcel(anio, mes, ym.atDay(1), ym.atEndOfMonth(), extras, ruta);
    }

    /** Venta y contadores del mes completo; la hoja de gastos usa su propio rango. */
    public void exportarExcel(int anio, int mes, LocalDate gastosDesde, LocalDate gastosHasta,
            List<Extra> extras, String ruta) throws Exception {
        YearMonth ym = YearMonth.of(anio, mes);
        LocalDate desde = ym.atDay(1);
        LocalDate hasta = ym.atEndOfMonth();
        String periodoGastos = "Del " + Diseno.fecha(gastosDesde) + " al " + Diseno.fecha(gastosHasta);
        log.debug("Informe de gestión: generando {} (gastos {} a {}, {} extras)", ym, gastosDesde, gastosHasta,
            extras == null ? 0 : extras.size());

        ExcelEstilo estilos = new ExcelEstilo(TemaPdf.VERDE);

        // 1) Contadores: fila del total (columna F) para la Venta
        int filaVenta = hojaContadores(estilos, desde, hasta);

        // 2) Categoría y producto: solo los gastos del rango elegido
        int[] filasGastos = hojaCategorias(estilos, gastosDesde, gastosHasta, periodoGastos);

        // 3) Utilidad
        hojaUtilidad(estilos, ym, extras, filaVenta, filasGastos);

        // 4) Promedio
        hojaPromedio(estilos, anio, mes);

        estilos.guardar(ruta);
        log.info("Informe mensual de gestión exportado ({})", ym);
    }

    // ---------- Hoja 1: Contadores ----------

    /** Devuelve la fila de Excel del total (para referenciarla), o -1 si no hay máquinas. */
    private int hojaContadores(ExcelEstilo estilos, LocalDate desde, LocalDate hasta) {
        ResultadoCasino r = contadoresInformeService.generarCasino(desde, hasta);
        String periodo = "Fecha inicio: " + Diseno.fecha(desde) + "   |   Fecha fin: " + Diseno.fecha(hasta);
        HojaExcel hoja = new HojaExcel(estilos, HOJA_CONTADORES, 6, false);
        hoja.titulo("Informe Casino Victory Armenia", periodo);

        if (r.filas().isEmpty()) {
            log.warn("Informe de gestión: no hay máquinas ni lecturas en el mes");
            hoja.nota("No hay máquinas para mostrar en este rango de fechas.");
            hoja.terminar(false, false);
            return -1;
        }

        HorizontalAlignment izq = HorizontalAlignment.LEFT;
        HorizontalAlignment cen = HorizontalAlignment.CENTER;
        HorizontalAlignment der = HorizontalAlignment.RIGHT;
        hoja.encabezado(
            new String[] {"Código", "Denominación", "Nombre", "Serial", "Juego", "Utilidad"},
            new HorizontalAlignment[] {cen, cen, izq, izq, izq, der});

        int primera = hoja.siguienteFila();
        for (FilaCasino f : r.filas()) {
            Maquina m = f.maquina();
            HojaExcel.FilaExcel fila = hoja.fila(Rol.DATO);
            // Código: número, salvo en las máquinas de baja que llevan el texto "(baja)"
            if (f.baja()) {
                fila.centro(f.codigoTexto());
            } else {
                fila.id(m.getCodigo());
            }
            // Denominación: número cuando es entera (1, 5, 10...); texto si tiene decimales
            BigDecimal den = m.getDenominacion() == null ? null : m.getDenominacion().stripTrailingZeros();
            if (den == null) {
                fila.centro("");
            } else if (den.scale() <= 0) {
                fila.id(den.toBigInteger());
            } else {
                fila.centro(den.toPlainString());
            }
            fila.texto(m.getNombre())
                .texto(m.getSerial())
                .texto(m.getJuego())
                .moneda(f.utilidad());
        }
        int ultima = hoja.siguienteFila() - 1;

        int filaTotal = hoja.siguienteFila();
        HojaExcel.FilaExcel total = hoja.fila(Rol.TOTAL).texto("Total");
        for (int i = 0; i < 4; i++) {
            total.vacio();
        }
        total.formulaMoneda("SUBTOTAL(109," + HojaExcel.ref(5, primera) + ":" + HojaExcel.ref(5, ultima) + ")");

        hoja.terminar(true, true);
        log.debug("Informe de gestión: hoja Contadores con {} máquinas, total en fila {}", r.filas().size(), filaTotal);
        return filaTotal;
    }

    // ---------- Hoja 2: Categoría y producto ----------

    /** Devuelve {filaTotalGeneral, filaInversiones, filaColjuegos}; -1 donde no exista. */
    private int[] hojaCategorias(ExcelEstilo estilos, LocalDate desde, LocalDate hasta, String periodo) {
        int[] filas = {-1, -1, -1};
        List<Gasto> gastos = gastoService.listarPorPeriodo(desde, hasta);
        String titulo = "Informe de gastos por categoría y producto";
        HojaExcel hoja = new HojaExcel(estilos, HOJA_CATEGORIAS, 4, false);
        hoja.titulo(titulo, periodo);

        if (gastos.isEmpty()) {
            log.warn("Informe de gestión: no hay gastos en el mes");
            hoja.nota("No hay gastos registrados en este período.");
            hoja.terminar(false, false);
            return filas;
        }

        Map<String, Map<String, BigDecimal>> datos = agrupar(gastos);
        HorizontalAlignment izq = HorizontalAlignment.LEFT;
        HorizontalAlignment der = HorizontalAlignment.RIGHT;
        hoja.espacio();
        hoja.encabezado(
            new String[] {"Categoría", "Producto", "Valor", "Total"},
            new HorizontalAlignment[] {izq, izq, der, der});

        int primeraDatos = hoja.siguienteFila();
        for (Map.Entry<String, Map<String, BigDecimal>> cat : datos.entrySet()) {
            int filaGrupo = hoja.siguienteFila();
            int primeraProd = filaGrupo + 1;
            int ultimaProd = filaGrupo + cat.getValue().size();
            if (filas[1] < 0 && norm(cat.getKey()).contains("inversion")) {
                filas[1] = filaGrupo;
            }

            HojaExcel.FilaExcel grupo = hoja.fila(Rol.GRUPO);
            grupo.texto(cat.getKey());
            grupo.vacio();
            grupo.vacio();
            grupo.formulaMoneda("SUM(" + HojaExcel.ref(2, primeraProd) + ":" + HojaExcel.ref(2, ultimaProd) + ")");

            for (Map.Entry<String, BigDecimal> prod : cat.getValue().entrySet()) {
                if (filas[2] < 0 && norm(prod.getKey()).equals("coljuegos")) {
                    filas[2] = hoja.siguienteFila();
                }
                HojaExcel.FilaExcel fila = hoja.fila(Rol.DATO);
                fila.vacio();
                fila.texto(prod.getKey());
                fila.moneda(prod.getValue());
                fila.vacio();
            }
        }
        int ultimaDatos = hoja.siguienteFila() - 1;

        filas[0] = hoja.siguienteFila();
        HojaExcel.FilaExcel total = hoja.fila(Rol.TOTAL);
        total.texto("Total general");
        total.vacio();
        total.vacio();
        total.formulaMoneda("SUM(" + HojaExcel.ref(2, primeraDatos) + ":" + HojaExcel.ref(2, ultimaDatos) + ")");

        hoja.terminar(false, false);
        if (filas[1] < 0) {
            log.warn("Informe de gestión: no se encontró la categoría de inversiones");
        }
        if (filas[2] < 0) {
            log.warn("Informe de gestión: no se encontró el producto coljuegos");
        }
        log.debug("Informe de gestión: hoja categorías con {} categorías, filas {}", datos.size(), filas);
        return filas;
    }

    // ---------- Hoja 3: Utilidad ----------

    private void hojaUtilidad(ExcelEstilo estilos, YearMonth ym, List<Extra> extras, int filaVenta,
            int[] filasGastos) {
        HojaExcel hoja = new HojaExcel(estilos, HOJA_UTILIDAD, 2, false);
        hoja.titulo("Utilidad del local", MESES[ym.getMonthValue() - 1] + " " + ym.getYear());
        hoja.espacio();
        hoja.encabezado(new String[] {"Concepto", "Valor"},
            new HorizontalAlignment[] {HorizontalAlignment.LEFT, HorizontalAlignment.RIGHT});

        int rVenta = hoja.siguienteFila();
        formulaOCero(hoja.fila(Rol.DATO).texto("VENTA"), HOJA_CONTADORES, 5, filaVenta);

        int rGastos = hoja.siguienteFila();
        formulaOCero(hoja.fila(Rol.DATO).texto("GASTOS"), HOJA_CATEGORIAS, 3, filasGastos[0]);

        StringBuilder formula = new StringBuilder(HojaExcel.ref(1, rVenta) + "-" + HojaExcel.ref(1, rGastos));
        if (extras != null) {
            for (Extra e : extras) {
                if (e == null || e.valor() == null) {
                    continue;
                }
                int r = hoja.siguienteFila();
                String nombre = e.concepto().toUpperCase(Locale.ROOT);
                if (e.tipo() == Tipo.INFORMATIVO) {
                    nombre += " (INFORMATIVO)";
                }
                hoja.fila(Rol.DATO).texto(nombre).moneda(e.valor());
                if (e.tipo() == Tipo.SUMA) {
                    formula.append("+").append(HojaExcel.ref(1, r));
                } else if (e.tipo() == Tipo.RESTA) {
                    formula.append("-").append(HojaExcel.ref(1, r));
                }
            }
        }

        formulaOCero(hoja.fila(Rol.DATO).texto("INVERSIONES"), HOJA_CATEGORIAS, 3, filasGastos[1]);

        hoja.fila(Rol.TOTAL).texto("UTILIDAD DEL LOCAL").formulaMoneda(formula.toString());

        formulaOCero(hoja.fila(Rol.DATO).texto("COLJUEGOS"), HOJA_CATEGORIAS, 2, filasGastos[2]);

        hoja.terminar(false, false);
        log.debug("Informe de gestión: hoja Utilidad con fórmula {}", formula);
    }

    /** Pone una referencia a otra hoja, o cero si esa fila no existe. */
    private void formulaOCero(HojaExcel.FilaExcel fila, String hoja, int columna, int filaExcel) {
        if (filaExcel < 0) {
            fila.moneda(BigDecimal.ZERO);
        } else {
            fila.formulaMoneda("'" + hoja + "'!" + HojaExcel.ref(columna, filaExcel));
        }
    }

    // ---------- Hoja 4: Promedio ----------

    private void hojaPromedio(ExcelEstilo estilos, int anio, int mes) {
        List<FilaPromedio> filas = promedioService.generar(anio, mes);
        HojaExcel hoja = new HojaExcel(estilos, HOJA_PROMEDIO, 4, false);
        hoja.titulo("Promedio " + anio, "Acumulado de billetes y premios por mes");
        hoja.espacio();
        HorizontalAlignment izq = HorizontalAlignment.LEFT;
        HorizontalAlignment der = HorizontalAlignment.RIGHT;
        hoja.encabezado(
            new String[] {"Mes", "Acumulado Bill", "Acumulado Premios", "Diferencia"},
            new HorizontalAlignment[] {izq, der, der, der});

        for (FilaPromedio f : filas) {
            int r = hoja.siguienteFila();
            hoja.fila(Rol.DATO)
                .texto(MESES[f.mes() - 1])
                .moneda(f.bill())
                .moneda(f.premios())
                .formulaMoneda(HojaExcel.ref(1, r) + "-" + HojaExcel.ref(2, r));
        }
        hoja.terminar(false, false);
        log.debug("Informe de gestión: hoja Promedio {} hasta el mes {}", anio, mes);
    }

    // ==================== PDF ====================

    /** Las mismas cuatro partes, reglas y orden que {@link #exportarExcel}, cada una en su página (DEC-095). */
    public void exportarPDF(int anio, int mes, LocalDate gastosDesde, LocalDate gastosHasta,
            List<Extra> extras, String ruta) throws Exception {
        PdfHoja.exportarPartes("Informe mensual de gestión",
            partesPDF(anio, mes, gastosDesde, gastosHasta, extras), ruta, 8f);
        log.info("Informe mensual de gestión exportado a PDF ({}-{})", anio, mes);
    }

    List<InformeHoja> partesPDF(int anio, int mes, LocalDate gastosDesde, LocalDate gastosHasta,
            List<Extra> extras) {
        YearMonth ym = YearMonth.of(anio, mes);
        ResultadoCasino contadores = contadoresInformeService.generarCasino(ym.atDay(1), ym.atEndOfMonth());
        Map<String, Map<String, BigDecimal>> gastos = agrupar(gastoService.listarPorPeriodo(gastosDesde, gastosHasta));
        return List.of(
            parteContadores(contadores, ym.atDay(1), ym.atEndOfMonth()),
            parteCategorias(gastos, "Del " + Diseno.fecha(gastosDesde) + " al " + Diseno.fecha(gastosHasta)),
            parteUtilidad(ym, contadores.total(), gastos, extras),
            partePromedio(anio, mes));
    }

    private InformeHoja parteContadores(ResultadoCasino r, LocalDate desde, LocalDate hasta) {
        InformeHoja casino = contadoresInformeService.hojaCasino(r, desde, hasta);
        return parte(casino.titulo(),
            "Fecha inicio: " + Diseno.fecha(desde) + "   |   Fecha fin: " + Diseno.fecha(hasta),
            casino.bloques(), casino.nota());
    }

    private InformeHoja parteCategorias(Map<String, Map<String, BigDecimal>> gastos, String periodo) {
        String titulo = "Informe de gastos por categoría y producto";
        if (gastos.isEmpty()) {
            return parte(titulo, periodo, List.of(), "No hay gastos registrados en este período.");
        }
        List<FilaHoja> filas = new ArrayList<>();
        gastos.forEach((categoria, productos) -> {
            filas.add(FilaHoja.de(Fila.GRUPO, categoria, "", "", Diseno.moneda(suma(productos))));
            productos.forEach((producto, valor) ->
                filas.add(FilaHoja.de(Fila.DATO, "", producto, Diseno.moneda(valor), "")));
        });
        filas.add(FilaHoja.de(Fila.TOTAL, "Total general", "", "", Diseno.moneda(sumaTotal(gastos))));
        return parte(titulo, periodo, List.of(new Bloque("", List.of("Categoría", "Producto", "Valor", "Total"),
            List.of(Lado.IZQUIERDA, Lado.IZQUIERDA, Lado.DERECHA, Lado.DERECHA), filas)), "");
    }

    /** Igual que la hoja Utilidad: venta - gastos + extraordinarios que suman - los que restan. */
    private InformeHoja parteUtilidad(YearMonth ym, BigDecimal venta, Map<String, Map<String, BigDecimal>> gastos,
            List<Extra> extras) {
        BigDecimal totalGastos = sumaTotal(gastos);
        BigDecimal utilidad = venta.subtract(totalGastos);
        List<FilaHoja> filas = new ArrayList<>();
        filas.add(filaValor(Fila.DATO, "Venta", venta));
        filas.add(filaValor(Fila.DATO, "Gastos", totalGastos));
        if (extras != null) {
            for (Extra e : extras) {
                if (e == null || e.valor() == null) {
                    continue;
                }
                filas.add(filaValor(Fila.DATO,
                    e.concepto() + (e.tipo() == Tipo.INFORMATIVO ? " (informativo)" : ""), e.valor()));
                if (e.tipo() == Tipo.SUMA) {
                    utilidad = utilidad.add(e.valor());
                } else if (e.tipo() == Tipo.RESTA) {
                    utilidad = utilidad.subtract(e.valor());
                }
            }
        }
        // Como en el Excel: la primera categoría de inversiones y el primer producto Coljuegos
        BigDecimal inversiones = gastos.entrySet().stream()
            .filter(c -> norm(c.getKey()).contains("inversion"))
            .map(c -> suma(c.getValue())).findFirst().orElse(BigDecimal.ZERO);
        BigDecimal coljuegos = gastos.values().stream().flatMap(productos -> productos.entrySet().stream())
            .filter(p -> norm(p.getKey()).equals("coljuegos"))
            .map(Map.Entry::getValue).findFirst().orElse(BigDecimal.ZERO);
        filas.add(filaValor(Fila.DATO, "Inversiones", inversiones));
        filas.add(filaValor(Fila.TOTAL, "Utilidad del local", utilidad));
        filas.add(filaValor(Fila.DATO, "Coljuegos", coljuegos));
        return parte("Utilidad del local", Diseno.nombreMes(ym.getMonthValue()) + " " + ym.getYear(),
            List.of(new Bloque("", List.of("Concepto", "Valor"), List.of(Lado.IZQUIERDA, Lado.DERECHA), filas)), "");
    }

    private InformeHoja partePromedio(int anio, int mes) {
        List<FilaHoja> filas = new ArrayList<>();
        for (FilaPromedio f : promedioService.generar(anio, mes)) {
            filas.add(new FilaHoja(Fila.DATO, f.diferencia().signum() < 0, List.of(Diseno.nombreMes(f.mes()),
                Diseno.moneda(f.bill()), Diseno.moneda(f.premios()), Diseno.moneda(f.diferencia()))));
        }
        return parte("Promedio " + anio, "Acumulado de billetes y premios por mes",
            List.of(new Bloque("", List.of("Mes", "Acumulado Bill", "Acumulado Premios", "Diferencia"),
                List.of(Lado.IZQUIERDA, Lado.DERECHA, Lado.DERECHA, Lado.DERECHA), filas)), "");
    }

    private static InformeHoja parte(String titulo, String periodo, List<Bloque> bloques, String nota) {
        return new InformeHoja(titulo, titulo, periodo, List.of(), "", List.of(), bloques, nota);
    }

    private static FilaHoja filaValor(Fila tipo, String concepto, BigDecimal valor) {
        return new FilaHoja(tipo, valor.signum() < 0, List.of(concepto, Diseno.moneda(valor)));
    }

    private BigDecimal sumaTotal(Map<String, Map<String, BigDecimal>> gastos) {
        return gastos.values().stream().map(this::suma).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    // ==================== AUXILIARES ====================

    /** Categoría > producto (suma por nombre normalizado), de mayor a menor, igual que el informe de categorías. */
    private Map<String, Map<String, BigDecimal>> agrupar(List<Gasto> gastos) {
        Map<String, Map<String, BigDecimal>> porCategoria = new HashMap<>();
        Map<String, Map<String, String>> nombres = new HashMap<>();

        for (Gasto g : gastos) {
            String categoria = g.getCategoria().getNombre();
            String producto = g.getProducto() != null && !g.getProducto().trim().isEmpty()
                ? g.getProducto().trim() : "Producto no especificado";
            String clave = InformeService.normalizarProducto(producto);
            String nombre = nombres.computeIfAbsent(categoria, k -> new HashMap<>())
                .computeIfAbsent(clave, k -> producto);
            porCategoria.computeIfAbsent(categoria, k -> new HashMap<>())
                .merge(nombre, g.getValorTotal(), BigDecimal::add);
        }

        Map<String, Map<String, BigDecimal>> ordenado = new LinkedHashMap<>();
        porCategoria.entrySet().stream()
            .sorted((a, b) -> suma(b.getValue()).compareTo(suma(a.getValue())))
            .forEach(e -> {
                Map<String, BigDecimal> productos = new LinkedHashMap<>();
                e.getValue().entrySet().stream()
                    .sorted(Map.Entry.<String, BigDecimal>comparingByValue().reversed())
                    .forEach(p -> productos.put(p.getKey(), p.getValue()));
                ordenado.put(e.getKey(), productos);
            });
        return ordenado;
    }

    private BigDecimal suma(Map<String, BigDecimal> mapa) {
        return mapa.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /** Minúsculas y sin tildes, para comparar nombres. */
    private static String norm(String texto) {
        if (texto == null) {
            return "";
        }
        return Normalizer.normalize(texto, Normalizer.Form.NFD)
            .replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT).trim();
    }
}