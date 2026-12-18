package com.misgastos.service;

import com.itextpdf.io.font.constants.StandardFonts;
import com.itextpdf.kernel.colors.DeviceRgb;
import com.itextpdf.kernel.font.PdfFont;
import com.itextpdf.kernel.font.PdfFontFactory;
import com.itextpdf.kernel.geom.Rectangle;
import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.kernel.pdf.canvas.PdfCanvas;
import com.itextpdf.kernel.pdf.xobject.PdfFormXObject;
import com.itextpdf.layout.Document;
import com.itextpdf.layout.element.AreaBreak;
import com.itextpdf.layout.element.Image;
import com.itextpdf.layout.element.Table;
import com.itextpdf.layout.properties.AreaBreakType;
import com.itextpdf.layout.properties.TextAlignment;
import com.misgastos.service.AnalisisBiService.Alerta;
import com.misgastos.service.AnalisisBiService.Correlacion;
import com.misgastos.service.AnalisisBiService.EstadoCorrelacion;
import com.misgastos.service.AnalisisBiService.Pronostico;
import com.misgastos.service.AnalisisBiService.ResultadoAlertas;
import com.misgastos.service.AnalisisBiService.ResultadoCorrelacion;
import com.misgastos.service.AnalisisBiService.ResultadoPronosticos;
import com.misgastos.service.DiagnosticoBiService.Diagnostico;
import com.misgastos.service.DiagnosticoBiService.Recomendacion;
import com.misgastos.service.EstadisticasService.Punto;
import com.misgastos.service.GeometriaPlano.Vertice;
import com.misgastos.service.MapaCalorService.CeldaMaquina;
import com.misgastos.service.MapaCalorService.CeldaZona;
import com.misgastos.service.MapaCalorService.EfectoTraslado;
import com.misgastos.service.MapaCalorService.MapaCalor;
import com.misgastos.service.PlanoService.ElementoPlano;
import com.misgastos.service.PlanoService.EstadoPlano;
import com.misgastos.service.PlanoService.MaquinaPlano;
import com.misgastos.service.PlanoService.ZonaPlano;
import com.misgastos.service.RentabilidadBiService.GrupoMarca;
import com.misgastos.service.RentabilidadBiService.Recuperacion;
import com.misgastos.service.TableroBiService.FilaEquipo;
import com.misgastos.service.TableroBiService.Periodo;
import com.misgastos.service.TableroBiService.PuestoRuleta;
import com.misgastos.service.TableroBiService.Tablero;
import com.misgastos.service.TableroBiService.Tendencias;
import com.misgastos.service.diseno.Diseno;
import com.misgastos.service.diseno.ExcelEstilo;
import com.misgastos.service.diseno.ExcelEstilo.Rol;
import com.misgastos.service.diseno.HojaExcel;
import com.misgastos.service.diseno.PdfEstilo;
import com.misgastos.service.diseno.PdfEstilo.Fila;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.apache.poi.ss.usermodel.HorizontalAlignment;
import org.springframework.stereotype.Service;

/**
 * Informe de negocios (BI) en PDF y Excel, DEC-057: un solo informe completo del mes o quincena con resumen,
 * máquinas, ruleta, comparativo, tendencia, plano coloreado y zonas, efecto de traslados, alertas,
 * recomendaciones, correlación y pronóstico. Solo lee: usa los mismos cálculos de las pantallas de BI.
 */
@Service
public class InformeBiService {

    public static final String TITULO = "Informe de negocios";
    /** Paleta térmica del plano, la misma de la pantalla (azul oscuro → amarillo). */
    private static final String[] TERMICO = { "#440154", "#3B528B", "#21918C", "#5EC962", "#FDE725" };
    private static final int[] SIN_DATOS = { 203, 213, 225 };
    private static final String NOTA_COSTOS = "* Los gastos cargados a una máquina van enteros a ella; el resto se "
            + "reparte en partes iguales por día en servicio (los días fuera de servicio no cuentan); cada puesto de la "
            + "ruleta cuenta como una máquina. Esa parte repartida es un estimado.";

    /** Todo lo que lleva el informe, reunido de una vez. */
    public record Datos(Periodo periodo, Tablero tablero, Tendencias tendencias, MapaCalor mapa,
            List<EfectoTraslado> efectos, ResultadoAlertas alertas, ResultadoCorrelacion correlacion,
            ResultadoPronosticos pronosticos, Diagnostico diagnostico, List<GrupoMarca> marcas,
            List<Recuperacion> compras) {
    }

    private final TableroBiService tableroBiService;
    private final AnalisisBiService analisisBiService;
    private final MapaCalorService mapaCalorService;
    private final DiagnosticoBiService diagnosticoBiService;
    private RentabilidadBiService rentabilidadBiService;

    /** Opcional: sin él el informe sale sin la sección de rentabilidad. */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setRentabilidadBiService(RentabilidadBiService rentabilidadBiService) {
        this.rentabilidadBiService = rentabilidadBiService;
    }

    public InformeBiService(TableroBiService tableroBiService, AnalisisBiService analisisBiService,
            MapaCalorService mapaCalorService, DiagnosticoBiService diagnosticoBiService) {
        this.tableroBiService = tableroBiService;
        this.analisisBiService = analisisBiService;
        this.mapaCalorService = mapaCalorService;
        this.diagnosticoBiService = diagnosticoBiService;
    }

    public Datos reunir(Periodo periodo) {
        Tablero t = tableroBiService.tablero(periodo);
        return new Datos(periodo, t, tableroBiService.tendencias(periodo),
                mapaCalorService.mapa(periodo), mapaCalorService.efectos(),
                analisisBiService.alertas(periodo, LocalDate.now()), analisisBiService.correlacion(periodo),
                analisisBiService.pronosticos(periodo), diagnosticoBiService.evaluar(periodo),
                rentabilidadBiService == null ? List.of() : rentabilidadBiService.porMarca(t),
                rentabilidadBiService == null ? List.of() : rentabilidadBiService.recuperacion(LocalDate.now()));
    }

    public void exportarPdf(Periodo periodo, String ruta) throws IOException {
        escribirPdf(reunir(periodo), ruta);
    }

    public void exportarExcel(Periodo periodo, String ruta) throws IOException {
        escribirExcel(reunir(periodo), ruta);
    }

    // ==================== PDF ====================

    void escribirPdf(Datos d, String ruta) throws IOException {
        try (PdfEstilo pdf = new PdfEstilo(ruta, TITULO, true)) {
            Document doc = pdf.documento();
            PdfDocument pdfDoc = doc.getPdfDocument();
            PdfFont normal = PdfFontFactory.createFont(StandardFonts.HELVETICA);
            PdfFont negrita = PdfFontFactory.createFont(StandardFonts.HELVETICA_BOLD);
            Tablero t = d.tablero();

            pdf.titulo(TITULO, d.periodo().etiqueta() + "  ·  generado el " + Diseno.fechaHoraActual());
            pdf.resumen(t.conclusion());
            pdf.indicadores(new String[] { "Utilidad del periodo", Diseno.moneda(t.utilidadTotal()) },
                    new String[] { "Tragamonedas", Diseno.moneda(t.utilidadTragamonedas()) },
                    new String[] { "Ruleta (total)", Diseno.moneda(t.utilidadRuleta()) },
                    new String[] { "Gastos del periodo", Diseno.moneda(t.gastos()) },
                    new String[] { "Resultado", Diseno.moneda(t.resultadoEstimado()) });

            // Máquinas
            pdf.seccion("Máquinas por utilidad por día");
            if (t.tragamonedas().isEmpty()) {
                pdf.nota("No hay máquinas con lecturas en este periodo.");
            } else {
                Table tabla = pdf.tabla(0.5f, 0.9f, 1.8f, 1.4f, 0.8f, 1.3f, 1.2f, 1f, 0.9f, 1.2f, 1.3f);
                pdf.encabezado(tabla, new String[] { "#", "Código", "Nombre", "Juego", "Días leídos", "Utilidad",
                        "Utilidad / día", "vs mediana", "En servicio", "Gasto *", "Resultado *" },
                        alinear("CCLLRRRRRRR"));
                int i = 0;
                for (FilaEquipo f : t.tragamonedas()) {
                    Fila tipo = i % 2 == 0 ? Fila.DATO : Fila.ZEBRA;
                    i++;
                    tabla.addCell(pdf.celda(f.utilidadDia() == null ? "" : String.valueOf(i), TextAlignment.CENTER, tipo));
                    tabla.addCell(pdf.celda(f.clave(), TextAlignment.CENTER, tipo));
                    tabla.addCell(pdf.celda(texto(f.nombre()), TextAlignment.LEFT, tipo));
                    tabla.addCell(pdf.celda(texto(f.juego()), TextAlignment.LEFT, tipo));
                    tabla.addCell(pdf.celda(String.valueOf(f.diasLeidos()), TextAlignment.RIGHT, tipo));
                    tabla.addCell(pdf.celda(f.conLecturas() ? Diseno.moneda(f.utilidad()) : "Sin lecturas",
                            TextAlignment.RIGHT, tipo, signo(f.utilidad())));
                    tabla.addCell(pdf.celda(Diseno.moneda(f.utilidadDia()), TextAlignment.RIGHT, tipo,
                            signo(f.utilidadDia())));
                    tabla.addCell(pdf.celda(textoCambio(cambio(t.medianaDia(), f.utilidadDia())), TextAlignment.RIGHT,
                            tipo));
                    tabla.addCell(pdf.celda(porcentaje(f.disponibilidad()), TextAlignment.RIGHT, tipo));
                    tabla.addCell(pdf.celda(Diseno.moneda(f.gastoEstimado()), TextAlignment.RIGHT, tipo));
                    tabla.addCell(pdf.celda(Diseno.moneda(f.resultadoEstimado()), TextAlignment.RIGHT, tipo,
                            signo(f.resultadoEstimado())));
                }
                pdf.agregar(tabla);
                pdf.nota(NOTA_COSTOS + " Mediana de utilidad por día: " + Diseno.moneda(t.medianaDia()) + ".");
            }

            // Ruleta
            pdf.seccion("Ruleta (total)");
            FilaEquipo r = t.ruleta();
            if (r == null || t.puestosRuleta().isEmpty()) {
                pdf.nota("No hay puestos de ruleta configurados.");
            } else {
                pdf.nota("Resumen de sus " + t.puestosRuleta().size() + " puestos, que ya van cada uno como máquina: "
                        + "utilidad " + Diseno.moneda(r.utilidad()) + ", " + Diseno.moneda(r.utilidadDia())
                        + " por día.");
                Table tabla = pdf.tabla(1f, 2f, 1f, 1.4f);
                pdf.encabezado(tabla, new String[] { "Puesto", "Nombre", "Días leídos", "Utilidad" }, alinear("CLRR"));
                int i = 0;
                for (PuestoRuleta p : t.puestosRuleta()) {
                    Fila tipo = i++ % 2 == 0 ? Fila.DATO : Fila.ZEBRA;
                    tabla.addCell(pdf.celda(String.valueOf(p.codigo()), TextAlignment.CENTER, tipo));
                    tabla.addCell(pdf.celda(texto(p.nombre()), TextAlignment.LEFT, tipo));
                    tabla.addCell(pdf.celda(String.valueOf(p.diasLeidos()), TextAlignment.RIGHT, tipo));
                    tabla.addCell(pdf.celda(p.conLecturas() ? Diseno.moneda(p.utilidad()) : "Sin lecturas",
                            TextAlignment.RIGHT, tipo, signo(p.utilidad())));
                }
                pdf.agregar(tabla);
            }

            // Comparativo
            pdf.seccion("Frente al periodo anterior");
            Periodo anterior = d.periodo().anterior();
            List<FilaEquipo> comparables = t.tragamonedas().stream()
                    .filter(f -> f.utilidadDia() != null || f.utilidadDiaAnterior() != null).toList();
            if (comparables.isEmpty()) {
                pdf.nota("Sin datos para comparar.");
            } else {
                Table tabla = pdf.tabla(1f, 2f, 1.6f, 1.6f, 1f);
                pdf.encabezado(tabla, new String[] { "Código", "Nombre", "Por día · " + anterior.etiquetaCorta(),
                        "Por día · " + d.periodo().etiquetaCorta(), "Cambio" }, alinear("CLRRR"));
                int i = 0;
                for (FilaEquipo f : comparables) {
                    Fila tipo = i++ % 2 == 0 ? Fila.DATO : Fila.ZEBRA;
                    Double c = cambio(f.utilidadDiaAnterior(), f.utilidadDia());
                    tabla.addCell(pdf.celda(f.clave(), TextAlignment.CENTER, tipo));
                    tabla.addCell(pdf.celda(texto(f.nombre()), TextAlignment.LEFT, tipo));
                    tabla.addCell(pdf.celda(Diseno.moneda(f.utilidadDiaAnterior()), TextAlignment.RIGHT, tipo));
                    tabla.addCell(pdf.celda(Diseno.moneda(f.utilidadDia()), TextAlignment.RIGHT, tipo));
                    tabla.addCell(pdf.celda(textoCambio(c), TextAlignment.RIGHT, tipo,
                            c == null ? null : c < 0 ? Diseno.NEGATIVO : Diseno.POSITIVO));
                }
                pdf.agregar(tabla);
            }

            // Tendencia
            pdf.seccion("Tendencia del casino (utilidad por quincena)");
            List<Punto> serie = d.tendencias() == null ? List.of() : d.tendencias().casino();
            if (serie.size() < 2) {
                pdf.nota("Datos insuficientes para la tendencia.");
            } else {
                doc.add(new Image(grafico(pdfDoc, serie, normal)).setAutoScale(false)
                        .scaleToFit(doc.getPdfDocument().getDefaultPageSize().getWidth() - 90, 190));
            }

            // Rentabilidad (fase 6, DEC-058)
            pdf.seccion("Rentabilidad por marca");
            List<GrupoMarca> marcas = d.marcas() == null ? List.of() : d.marcas();
            if (marcas.isEmpty() || marcas.stream().allMatch(g -> RentabilidadBiService.SIN_MARCA.equals(g.marca()))) {
                pdf.nota("Todavía no hay marcas en la ficha de las máquinas.");
            } else {
                Table tm = pdf.tabla(2f, 0.8f, 0.9f, 1.4f, 1.3f, 1f, 1.3f);
                pdf.encabezado(tm, new String[] { "Marca", "Máquinas", "Con lecturas", "Utilidad", "Mediana / día",
                        "En servicio", "Gastos cargados" }, alinear("LRRRRRR"));
                int im = 0;
                for (GrupoMarca g : marcas) {
                    Fila tipo = im++ % 2 == 0 ? Fila.DATO : Fila.ZEBRA;
                    tm.addCell(pdf.celda(g.marca(), TextAlignment.LEFT, tipo));
                    tm.addCell(pdf.celda(String.valueOf(g.maquinas()), TextAlignment.RIGHT, tipo));
                    tm.addCell(pdf.celda(String.valueOf(g.conLecturas()), TextAlignment.RIGHT, tipo));
                    tm.addCell(pdf.celda(Diseno.moneda(g.utilidad()), TextAlignment.RIGHT, tipo, signo(g.utilidad())));
                    tm.addCell(pdf.celda(Diseno.moneda(g.medianaDia()), TextAlignment.RIGHT, tipo));
                    tm.addCell(pdf.celda(porcentaje(g.disponibilidad()), TextAlignment.RIGHT, tipo));
                    tm.addCell(pdf.celda(Diseno.moneda(g.gastoDirecto()), TextAlignment.RIGHT, tipo));
                }
                pdf.agregar(tm);
            }
            pdf.seccion("Recuperación de la compra (hasta hoy)");
            List<Recuperacion> compras = d.compras() == null ? List.of() : d.compras();
            if (compras.isEmpty()) {
                pdf.nota("Todavía no hay valores de compra en la ficha de las máquinas.");
            } else {
                Table tr = pdf.tabla(0.8f, 1.4f, 1f, 1.3f, 1.3f, 1.2f, 0.9f, 2.2f);
                pdf.encabezado(tr, new String[] { "Código", "Marca", "Desde", "Valor de compra", "Utilidad",
                        "Gastos cargados", "Recuperado", "Estado" }, alinear("CLCRRRRL"));
                int ir = 0;
                for (Recuperacion c : compras) {
                    Fila tipo = ir++ % 2 == 0 ? Fila.DATO : Fila.ZEBRA;
                    tr.addCell(pdf.celda(c.clave(), TextAlignment.CENTER, tipo));
                    tr.addCell(pdf.celda(c.marca(), TextAlignment.LEFT, tipo));
                    tr.addCell(pdf.celda(Diseno.fecha(c.desde()), TextAlignment.CENTER, tipo));
                    tr.addCell(pdf.celda(Diseno.moneda(c.valorCompra()), TextAlignment.RIGHT, tipo));
                    tr.addCell(pdf.celda(Diseno.moneda(c.utilidad()), TextAlignment.RIGHT, tipo, signo(c.utilidad())));
                    tr.addCell(pdf.celda(Diseno.moneda(c.gastoDirecto()), TextAlignment.RIGHT, tipo));
                    tr.addCell(pdf.celda(Diseno.porcentaje(c.porcentaje()), TextAlignment.RIGHT, tipo));
                    tr.addCell(pdf.celda(estadoCompra(c), TextAlignment.LEFT, tipo));
                }
                pdf.agregar(tr);
                pdf.nota("Utilidad de sus lecturas desde la compra (o el alta) menos los gastos cargados a ella; no "
                        + "incluye los gastos generales del casino. «Faltan» es una proyección al ritmo actual.");
            }

            // Plano y zonas
            doc.add(new AreaBreak(AreaBreakType.NEXT_PAGE));
            MapaCalor m = d.mapa();
            pdf.seccion("Plano: utilidad por día de cada máquina y zona");
            if (m == null || m.plano() == null) {
                pdf.nota("Todavía no hay plano del casino.");
            } else {
                if (m.planoSupuesto()) {
                    pdf.nota("El periodo es anterior al plano: se muestra el primer plano y se supone que cada máquina "
                            + "estaba en su primera ubicación (estimado).");
                }
                doc.add(new Image(plano(pdfDoc, m, normal, negrita)).scaleToFit(
                        doc.getPdfDocument().getDefaultPageSize().getWidth() - 90, 300));
                double[] esc = escala(m);
                pdf.nota("Color por utilidad por día: de azul oscuro (" + Diseno.moneda(BigDecimal.valueOf(Math.round(esc[0])))
                        + ") a amarillo (" + Diseno.moneda(BigDecimal.valueOf(Math.round(esc[1])))
                        + "); gris = sin datos" + (m.hayEstimado() ? "; borde punteado = estimado" : "") + ".");
            }
            if (m != null) {
                pdf.seccion("Utilidad por zona");
                Table tabla = pdf.tabla(2f, 0.8f, 1.4f, 1.2f, 1.2f);
                pdf.encabezado(tabla, new String[] { "Zona", "Máquinas", "Utilidad", "Días-máquina", "Por día" },
                        alinear("LRRRR"));
                int i = 0;
                for (CeldaZona z : m.zonas()) {
                    Fila tipo = i++ % 2 == 0 ? Fila.DATO : Fila.ZEBRA;
                    tabla.addCell(pdf.celda(z.nombre(), TextAlignment.LEFT, tipo));
                    tabla.addCell(pdf.celda(String.valueOf(z.maquinas()), TextAlignment.RIGHT, tipo));
                    tabla.addCell(pdf.celda(Diseno.moneda(z.utilidad()), TextAlignment.RIGHT, tipo, signo(z.utilidad())));
                    tabla.addCell(pdf.celda(String.valueOf(z.diasMaquina()), TextAlignment.RIGHT, tipo));
                    tabla.addCell(pdf.celda(z.porDia() == null ? "Sin datos"
                            : (z.estimado() ? "~ " : "") + Diseno.moneda(z.porDia()), TextAlignment.RIGHT, tipo));
                }
                filaZona(pdf, tabla, "Fuera de las zonas", m.fueraDeZonas(), null);
                filaZona(pdf, tabla, "Sin ubicación asignada", m.sinUbicacion(), null);
                tabla.addCell(pdf.celda("Total", TextAlignment.LEFT, Fila.TOTAL));
                tabla.addCell(pdf.celda("", TextAlignment.RIGHT, Fila.TOTAL));
                tabla.addCell(pdf.celda(Diseno.moneda(m.total()), TextAlignment.RIGHT, Fila.TOTAL, signo(m.total())));
                tabla.addCell(pdf.celda("", TextAlignment.RIGHT, Fila.TOTAL));
                tabla.addCell(pdf.celda("", TextAlignment.RIGHT, Fila.TOTAL));
                pdf.agregar(tabla);
                pdf.nota("El total es igual al del Informe Casino. «Sin ubicación asignada» = tramos de un traslado sin "
                        + "lectura o de máquinas que no están en el plano. " + notaRuleta(m));
            }

            pdf.seccion("Efecto de los traslados");
            if (d.efectos().isEmpty()) {
                pdf.nota("Todavía no hay traslados registrados.");
            } else {
                Table tabla = pdf.tabla(0.8f, 1f, 1.6f, 0.6f, 1.2f, 1.2f, 0.9f, 1.4f);
                pdf.encabezado(tabla, new String[] { "Máquina", "Fecha", "De > a", "Días", "Antes / día",
                        "Después / día", "Cambio", "Casino en esos días" }, alinear("CCLRRRRR"));
                int i = 0;
                for (EfectoTraslado e : d.efectos()) {
                    Fila tipo = i++ % 2 == 0 ? Fila.DATO : Fila.ZEBRA;
                    boolean calculado = "CALCULADO".equals(e.estado());
                    tabla.addCell(pdf.celda(String.valueOf(e.codigo()), TextAlignment.CENTER, tipo));
                    tabla.addCell(pdf.celda(Diseno.fecha(e.fecha()), TextAlignment.CENTER, tipo));
                    tabla.addCell(pdf.celda(e.zonaAntes() + " > " + e.zonaDespues(), TextAlignment.LEFT, tipo));
                    tabla.addCell(pdf.celda(String.valueOf(e.dias()), TextAlignment.RIGHT, tipo));
                    tabla.addCell(pdf.celda(calculado ? Diseno.moneda(e.antesPorDia()) : "", TextAlignment.RIGHT, tipo));
                    tabla.addCell(pdf.celda(calculado ? Diseno.moneda(e.despuesPorDia()) : "", TextAlignment.RIGHT, tipo));
                    tabla.addCell(pdf.celda(calculado ? textoCambio(cambio(e.antesPorDia(), e.despuesPorDia()))
                            : "SIN_LECTURAS".equals(e.estado()) ? "Sin lecturas" : "Pocos datos", TextAlignment.RIGHT,
                            tipo));
                    tabla.addCell(pdf.celda(calculado ? textoCambio(cambio(e.casinoAntesPorDia(),
                            e.casinoDespuesPorDia())) : "", TextAlignment.RIGHT, tipo));
                }
                pdf.agregar(tabla);
                pdf.nota("Mismos días antes y después del traslado (hasta " + MapaCalorService.VENTANA_EFECTO
                        + "). Es una asociación, no una causa: la temporada u otros cambios del casino también influyen.");
            }

            // Alertas y diagnóstico
            ResultadoAlertas al = d.alertas();
            pdf.seccion("Alertas de " + al.quincena().etiqueta());
            if (al.alertas().isEmpty()) {
                pdf.nota("Sin alertas en esta quincena (" + al.revisados() + " equipos revisados).");
            } else {
                Table tabla = pdf.tabla(1.6f, 0.8f, 1.4f, 4f);
                pdf.encabezado(tabla, new String[] { "Alerta", "Equipo", "Nombre", "Detalle" }, alinear("LCLL"));
                int i = 0;
                for (Alerta a : al.alertas()) {
                    Fila tipo = i++ % 2 == 0 ? Fila.DATO : Fila.ZEBRA;
                    tabla.addCell(pdf.celda(a.tipo().titulo(), TextAlignment.LEFT, tipo));
                    tabla.addCell(pdf.celda(a.clave(), TextAlignment.CENTER, tipo));
                    tabla.addCell(pdf.celda(texto(a.nombre()), TextAlignment.LEFT, tipo));
                    tabla.addCell(pdf.celda(a.detalle(), TextAlignment.LEFT, tipo));
                }
                pdf.agregar(tabla);
            }

            Diagnostico dg = d.diagnostico();
            pdf.seccion("Recomendaciones y seguimiento");
            if (dg.recomendaciones().isEmpty()) {
                pdf.nota("Sin recomendaciones por ahora.");
            } else {
                Table tabla = pdf.tabla(1.4f, 4f, 1f, 1f, 1.8f);
                pdf.encabezado(tabla, new String[] { "Regla", "Recomendación", "Detectada", "Decisión", "Nota" },
                        alinear("LLCCL"));
                int i = 0;
                for (Recomendacion rc : dg.recomendaciones()) {
                    Fila tipo = i++ % 2 == 0 ? Fila.DATO : Fila.ZEBRA;
                    tabla.addCell(pdf.celda(rc.titulo(), TextAlignment.LEFT, tipo));
                    tabla.addCell(pdf.celda(rc.texto(), TextAlignment.LEFT, tipo));
                    tabla.addCell(pdf.celda(Diseno.fecha(rc.detectada()), TextAlignment.CENTER, tipo));
                    tabla.addCell(pdf.celda(decision(rc.decision()), TextAlignment.CENTER, tipo));
                    tabla.addCell(pdf.celda(texto(rc.nota()), TextAlignment.LEFT, tipo));
                }
                pdf.agregar(tabla);
            }
            for (String a : dg.avisos()) {
                pdf.nota(a);
            }

            ResultadoCorrelacion co = d.correlacion();
            pdf.seccion("Correlación entre máquinas");
            Table tc = pdf.tabla(3f, 0.6f, 1f, 1f, 1f, 1f, 2f);
            pdf.encabezado(tc, new String[] { "Variables", "n", "Pearson r", "p", "Spearman", "p", "Lectura" },
                    alinear("LRRRRRL"));
            int ic = 0;
            for (Correlacion c : co.pares()) {
                Fila tipo = ic++ % 2 == 0 ? Fila.DATO : Fila.ZEBRA;
                boolean hay = c.estado() == EstadoCorrelacion.CALCULADA || c.estado() == EstadoCorrelacion.MUESTRA_PEQUENA;
                tc.addCell(pdf.celda(c.variableA() + " · " + c.variableB(), TextAlignment.LEFT, tipo));
                tc.addCell(pdf.celda(String.valueOf(c.n()), TextAlignment.RIGHT, tipo));
                tc.addCell(pdf.celda(hay ? decimal(c.pearson()) : "—", TextAlignment.RIGHT, tipo));
                tc.addCell(pdf.celda(hay ? valorP(c.pPearson()) : "—", TextAlignment.RIGHT, tipo));
                tc.addCell(pdf.celda(hay ? decimal(c.spearman()) : "—", TextAlignment.RIGHT, tipo));
                tc.addCell(pdf.celda(hay ? valorP(c.pSpearman()) : "—", TextAlignment.RIGHT, tipo));
                tc.addCell(pdf.celda(lecturaCorrelacion(c), TextAlignment.LEFT, tipo));
            }
            pdf.agregar(tc);
            pdf.nota("Correlación no es causalidad: que dos cosas se muevan juntas no dice que una cause la otra.");

            ResultadoPronosticos pr = d.pronosticos();
            pdf.seccion("Pronóstico de la próxima quincena");
            Pronostico casino = pr.casino();
            if (casino == null || !casino.suficiente()) {
                pdf.nota("Datos insuficientes para pronosticar el casino (se necesitan "
                        + AnalisisBiService.MINIMO_PRONOSTICO + " quincenas con lecturas).");
            } else {
                pdf.indicadores(
                        new String[] { "Utilidad por día estimada", pesos(casino.porDia()) },
                        new String[] { "Rango probable por día", pesos(casino.rangoMin()) + " a " + pesos(casino.rangoMax()) },
                        new String[] { "Quincena " + casino.siguiente().etiquetaCorta(), pesos(casino.totalQuincena()) });
                pdf.nota("Método: " + casino.metodo() + ". Es una estimación, no una promesa.");
            }
            List<Pronostico> equipos = pr.equipos().stream().filter(Pronostico::suficiente).toList();
            if (!equipos.isEmpty()) {
                Table tp = pdf.tabla(0.9f, 2f, 1.4f, 2.2f, 1.4f);
                pdf.encabezado(tp, new String[] { "Equipo", "Nombre", "Por día", "Rango probable", "Método" },
                        alinear("CLRRL"));
                int ip = 0;
                for (Pronostico p : equipos) {
                    Fila tipo = ip++ % 2 == 0 ? Fila.DATO : Fila.ZEBRA;
                    tp.addCell(pdf.celda(p.clave(), TextAlignment.CENTER, tipo));
                    tp.addCell(pdf.celda(texto(p.nombre()), TextAlignment.LEFT, tipo));
                    tp.addCell(pdf.celda(pesos(p.porDia()), TextAlignment.RIGHT, tipo));
                    tp.addCell(pdf.celda(pesos(p.rangoMin()) + " a " + pesos(p.rangoMax()), TextAlignment.RIGHT, tipo));
                    tp.addCell(pdf.celda(p.metodo(), TextAlignment.LEFT, tipo));
                }
                pdf.agregar(tp);
            }
        }
    }

    private static void filaZona(PdfEstilo pdf, Table t, String nombre, BigDecimal utilidad, BigDecimal porDia) {
        if (utilidad == null || utilidad.signum() == 0) {
            return;
        }
        t.addCell(pdf.celda(nombre, TextAlignment.LEFT, Fila.SUBTOTAL));
        t.addCell(pdf.celda("", TextAlignment.RIGHT, Fila.SUBTOTAL));
        t.addCell(pdf.celda(Diseno.moneda(utilidad), TextAlignment.RIGHT, Fila.SUBTOTAL, signo(utilidad)));
        t.addCell(pdf.celda("", TextAlignment.RIGHT, Fila.SUBTOTAL));
        t.addCell(pdf.celda(porDia == null ? "" : Diseno.moneda(porDia), TextAlignment.RIGHT, Fila.SUBTOTAL));
    }

    // ==================== DIBUJOS DEL PDF ====================

    /** Gráfico de líneas de la utilidad del casino por quincena. */
    static PdfFormXObject grafico(PdfDocument pdfDoc, List<Punto> serie, PdfFont fuente) {
        float ancho = 760;
        float alto = 200;
        float izq = 70;
        float abajo = 28;
        float arriba = 10;
        PdfFormXObject x = new PdfFormXObject(new Rectangle(ancho, alto));
        PdfCanvas cv = new PdfCanvas(x, pdfDoc);
        long min = serie.stream().mapToLong(Punto::valor).min().orElse(0);
        long max = serie.stream().mapToLong(Punto::valor).max().orElse(1);
        if (min > 0) {
            min = 0;
        }
        if (max == min) {
            max = min + 1;
        }
        float altoUtil = alto - abajo - arriba;
        float anchoUtil = ancho - izq - 10;
        // Rejilla con 4 divisiones
        for (int i = 0; i <= 4; i++) {
            double valor = min + (max - min) * i / 4.0;
            float y = abajo + altoUtil * i / 4f;
            cv.setStrokeColor(color(Diseno.LINEA)).setLineWidth(0.5f).moveTo(izq, y).lineTo(ancho - 10, y).stroke();
            texto(cv, fuente, 7, Diseno.moneda(BigDecimal.valueOf(Math.round(valor))), izq - 6, y - 2.5f, true,
                    Diseno.TEXTO_SUAVE);
        }
        long minimo = min;
        long maximo = max;
        java.util.function.IntFunction<float[]> punto = i -> new float[] {
                izq + (serie.size() == 1 ? anchoUtil / 2 : anchoUtil * i / (serie.size() - 1f)),
                abajo + (float) (altoUtil * (serie.get(i).valor() - minimo) / (double) (maximo - minimo)) };
        cv.setStrokeColor(color(Diseno.MARCA)).setLineWidth(1.6f);
        for (int i = 0; i < serie.size(); i++) {
            float[] p = punto.apply(i);
            if (i == 0) {
                cv.moveTo(p[0], p[1]);
            } else {
                cv.lineTo(p[0], p[1]);
            }
        }
        cv.stroke();
        cv.setFillColor(color(Diseno.MARCA));
        for (int i = 0; i < serie.size(); i++) {
            float[] p = punto.apply(i);
            cv.circle(p[0], p[1], 2.2f).fill();
            texto(cv, fuente, 6.5f, serie.get(i).etiqueta(), p[0], 10, false, Diseno.TEXTO_SUAVE, true);
        }
        cv.release();
        return x;
    }

    /** Valores mínimo y máximo de la escala de color (por día de máquinas y zonas). */
    static double[] escala(MapaCalor m) {
        double min = Double.MAX_VALUE;
        double max = -Double.MAX_VALUE;
        for (CeldaMaquina c : m.maquinas()) {
            if (c.porDia() != null) {
                min = Math.min(min, c.porDia().doubleValue());
                max = Math.max(max, c.porDia().doubleValue());
            }
        }
        for (CeldaZona z : m.zonas()) {
            if (z.porDia() != null) {
                min = Math.min(min, z.porDia().doubleValue());
                max = Math.max(max, z.porDia().doubleValue());
            }
        }
        return min > max ? new double[] { 0, 0 } : new double[] { min, max };
    }

    /** Color térmico para t entre 0 y 1, el mismo de la pantalla. */
    static int[] termico(double t) {
        double x = Math.max(0, Math.min(1, t)) * (TERMICO.length - 1);
        int i = Math.min(TERMICO.length - 2, (int) Math.floor(x));
        double f = x - i;
        int[] a = rgb(TERMICO[i]);
        int[] b = rgb(TERMICO[i + 1]);
        return new int[] { (int) Math.round(a[0] + (b[0] - a[0]) * f), (int) Math.round(a[1] + (b[1] - a[1]) * f),
                (int) Math.round(a[2] + (b[2] - a[2]) * f) };
    }

    /** El plano coloreado, dibujado con las mismas formas de la pantalla (lienzo de 1000 × 750). */
    static PdfFormXObject plano(PdfDocument pdfDoc, MapaCalor m, PdfFont normal, PdfFont negrita) {
        float w = (float) GeometriaPlano.ANCHO;
        float h = (float) GeometriaPlano.ALTO;
        PdfFormXObject x = new PdfFormXObject(new Rectangle(w, h));
        PdfCanvas cv = new PdfCanvas(x, pdfDoc);
        EstadoPlano e = m.plano();
        double[] esc = escala(m);
        java.util.function.DoubleUnaryOperator t = v -> esc[1] <= esc[0] ? 0.5 : (v - esc[0]) / (esc[1] - esc[0]);

        for (ElementoPlano el : e.elementos()) {
            boolean contorno = "CONTORNO".equals(el.tipo());
            boolean restringida = PlanoService.RESTRINGIDA.equals(el.tipo());
            poligono(cv, el.vertices(), h);
            if (contorno) {
                cv.setStrokeColor(color(new int[] { 55, 65, 81 })).setLineWidth(4).stroke();
            } else {
                int[] fondo = "RULETA".equals(el.tipo()) ? new int[] { 255, 255, 255 }
                        : "ENTRADA".equals(el.tipo()) ? new int[] { 254, 243, 199 }
                        : restringida ? new int[] { 254, 226, 226 } : new int[] { 229, 231, 235 };
                cv.setFillColor(color(fondo)).setStrokeColor(color(restringida ? new int[] { 220, 38, 38 }
                        : new int[] { 55, 65, 81 })).setLineWidth(2);
                if (restringida) {
                    cv.setLineDash(10, 6);
                }
                cv.fillStroke();
                cv.setLineDash(new float[0], 0);
            }
            if (el.etiqueta() != null && !el.etiqueta().isBlank()) {
                Vertice c = GeometriaPlano.centro(el.vertices());
                texto(cv, restringida ? negrita : normal, 12, el.etiqueta(), (float) c.x(), h - (float) c.y() - 4,
                        false, restringida ? new int[] { 220, 38, 38 } : new int[] { 55, 65, 81 }, true);
            }
        }
        Map<String, CeldaZona> porZona = new HashMap<>();
        m.zonas().forEach(z -> porZona.put(z.codigo(), z));
        for (ZonaPlano z : e.zonas()) {
            CeldaZona c = porZona.get(z.codigo());
            boolean datos = c != null && c.porDia() != null;
            int[] fondo = datos ? termico(t.applyAsDouble(c.porDia().doubleValue())) : SIN_DATOS;
            poligono(cv, z.vertices(), h);
            cv.saveState();
            cv.setExtGState(new com.itextpdf.kernel.pdf.extgstate.PdfExtGState().setFillOpacity(0.4f));
            cv.setFillColor(color(fondo)).fill();
            cv.restoreState();
            poligono(cv, z.vertices(), h);
            cv.setStrokeColor(color(rgb(z.color()))).setLineWidth(2);
            if (c != null && c.estimado()) {
                cv.setLineDash(8, 5);
            }
            cv.stroke();
            cv.setLineDash(new float[0], 0);
            Vertice p0 = z.vertices().get(0);
            String etiqueta = z.nombre() + " · " + (datos ? (c.estimado() ? "~" : "") + Diseno.moneda(c.porDia()) + "/día"
                    : "sin datos");
            texto(cv, negrita, 11, etiqueta, (float) p0.x() + 4, h - (float) p0.y() + 4, false,
                    new int[] { 17, 24, 39 });
        }
        Map<Long, CeldaMaquina> celdas = new HashMap<>();
        m.maquinas().forEach(c -> celdas.put(c.maquinaId(), c));
        for (MaquinaPlano mp : e.maquinas()) {
            CeldaMaquina c = celdas.get(mp.maquinaId());
            boolean datos = c != null && c.porDia() != null;
            double tt = datos ? t.applyAsDouble(c.porDia().doubleValue()) : 0;
            cv.saveState();
            double a = Math.toRadians(-mp.rotacion());
            cv.concatMatrix(Math.cos(a), Math.sin(a), -Math.sin(a), Math.cos(a), mp.x(), h - mp.y());
            cv.roundRectangle(-mp.ancho() / 2, -mp.alto() / 2, mp.ancho(), mp.alto(), 4);
            cv.setFillColor(color(datos ? termico(tt) : SIN_DATOS)).setStrokeColor(color(new int[] { 31, 41, 55 }))
                    .setLineWidth(1);
            if (c != null && c.estimado()) {
                cv.setLineDash(4, 3);
            }
            cv.fillStroke();
            cv.setLineDash(new float[0], 0);
            texto(cv, negrita, 10, String.valueOf(mp.codigo()), 0, -3.5f, false,
                    datos && tt <= 0.55 ? new int[] { 255, 255, 255 } : new int[] { 17, 24, 39 }, true);
            cv.restoreState();
        }
        cv.release();
        return x;
    }

    private static void poligono(PdfCanvas cv, List<Vertice> v, float h) {
        for (int i = 0; i < v.size(); i++) {
            if (i == 0) {
                cv.moveTo(v.get(i).x(), h - v.get(i).y());
            } else {
                cv.lineTo(v.get(i).x(), h - v.get(i).y());
            }
        }
        cv.closePath();
    }

    private static void texto(PdfCanvas cv, PdfFont f, float tam, String s, float x, float y, boolean derecha,
            int[] rgb) {
        texto(cv, f, tam, s, x, y, derecha, rgb, false);
    }

    private static void texto(PdfCanvas cv, PdfFont f, float tam, String s, float x, float y, boolean derecha,
            int[] rgb, boolean centrado) {
        float ancho = f.getWidth(s, tam);
        float x0 = derecha ? x - ancho : centrado ? x - ancho / 2 : x;
        cv.beginText().setFontAndSize(f, tam).setFillColor(color(rgb)).moveText(x0, y).showText(s).endText();
    }

    private static DeviceRgb color(int[] rgb) {
        return new DeviceRgb(rgb[0], rgb[1], rgb[2]);
    }

    private static int[] rgb(String hex) {
        String h = hex.startsWith("#") ? hex.substring(1) : hex;
        return new int[] { Integer.parseInt(h.substring(0, 2), 16), Integer.parseInt(h.substring(2, 4), 16),
                Integer.parseInt(h.substring(4, 6), 16) };
    }

    // ==================== EXCEL ====================

    void escribirExcel(Datos d, String ruta) throws IOException {
        ExcelEstilo estilos = new ExcelEstilo();
        Tablero t = d.tablero();
        String sub = d.periodo().etiqueta() + "  ·  generado el " + Diseno.fechaHoraActual();
        HorizontalAlignment izq = HorizontalAlignment.LEFT;
        HorizontalAlignment cen = HorizontalAlignment.CENTER;
        HorizontalAlignment der = HorizontalAlignment.RIGHT;

        HojaExcel resumen = new HojaExcel(estilos, "Resumen", 2, false);
        resumen.titulo(TITULO, sub);
        if (t.conclusion() != null) {
            resumen.nota(t.conclusion());
        }
        resumen.indicadorMoneda("Utilidad del periodo", t.utilidadTotal());
        resumen.indicadorMoneda("Tragamonedas", t.utilidadTragamonedas());
        resumen.indicadorMoneda("Ruleta (total)", t.utilidadRuleta());
        resumen.indicadorMoneda("Gastos del periodo", t.gastos());
        resumen.indicadorMoneda("Resultado", t.resultadoEstimado());
        resumen.indicadorEntero("Máquinas sin lecturas", t.tragamonedasSinLecturas());
        resumen.terminar(false, false);

        HojaExcel maq = new HojaExcel(estilos, "Máquinas", 13, true);
        maq.titulo("Máquinas por utilidad por día", sub);
        maq.encabezado(new String[] { "#", "Código", "Nombre", "Juego", "Días leídos", "Utilidad", "Utilidad por día",
                "vs mediana", "Días activa", "Días fuera de servicio", "Gasto cargado", "Gasto *", "Resultado *" },
                new HorizontalAlignment[] { cen, cen, izq, izq, der, der, der, der, der, der, der, der, der });
        int i = 0;
        for (FilaEquipo f : t.tragamonedas()) {
            i++;
            HojaExcel.FilaExcel fila = maq.fila(Rol.DATO);
            if (f.utilidadDia() == null) {
                fila.vacio();
            } else {
                fila.entero(i);
            }
            fila.centro(f.clave()).texto(texto(f.nombre())).texto(texto(f.juego())).entero(f.diasLeidos());
            monedaOVacio(fila, f.conLecturas() ? f.utilidad() : null);
            monedaOVacio(fila, f.utilidadDia());
            fila.pctSigno(cambio(t.medianaDia(), f.utilidadDia()) == null ? null
                    : cambio(t.medianaDia(), f.utilidadDia()) / 100);
            fila.entero(f.diasActivo()).entero(f.diasFuera());
            monedaOVacio(fila, f.gastoDirecto());
            monedaOVacio(fila, f.gastoEstimado());
            monedaOVacio(fila, f.resultadoEstimado());
        }
        maq.nota(NOTA_COSTOS);
        maq.terminar(true, true);

        HojaExcel rul = new HojaExcel(estilos, "Ruleta", 4, false);
        rul.titulo("Ruleta (total): sus puestos, que también van en Máquinas", sub);
        rul.encabezado(new String[] { "Puesto", "Nombre", "Días leídos", "Utilidad" },
                new HorizontalAlignment[] { cen, izq, der, der });
        int primera = rul.siguienteFila();
        for (PuestoRuleta p : t.puestosRuleta()) {
            HojaExcel.FilaExcel fila = rul.fila(Rol.DATO).id(p.codigo()).texto(texto(p.nombre())).entero(p.diasLeidos());
            monedaOVacio(fila, p.conLecturas() ? p.utilidad() : null);
        }
        if (!t.puestosRuleta().isEmpty()) {
            int ultima = rul.siguienteFila() - 1;
            rul.fila(Rol.TOTAL).vacio().texto("Total").vacio()
                    .formulaMoneda("SUM(" + HojaExcel.ref(3, primera) + ":" + HojaExcel.ref(3, ultima) + ")");
        }
        rul.terminar(false, true);

        HojaExcel comp = new HojaExcel(estilos, "Comparativo", 5, false);
        comp.titulo("Frente al periodo anterior", sub);
        comp.encabezado(new String[] { "Código", "Nombre", "Por día " + d.periodo().anterior().etiquetaCorta(),
                "Por día " + d.periodo().etiquetaCorta(), "Cambio" }, new HorizontalAlignment[] { cen, izq, der, der, der });
        for (FilaEquipo f : t.tragamonedas()) {
            if (f.utilidadDia() == null && f.utilidadDiaAnterior() == null) {
                continue;
            }
            HojaExcel.FilaExcel fila = comp.fila(Rol.DATO).centro(f.clave()).texto(texto(f.nombre()));
            monedaOVacio(fila, f.utilidadDiaAnterior());
            monedaOVacio(fila, f.utilidadDia());
            Double c = cambio(f.utilidadDiaAnterior(), f.utilidadDia());
            fila.pctSigno(c == null ? null : c / 100);
        }
        comp.terminar(true, true);

        HojaExcel ten = new HojaExcel(estilos, "Tendencia", 2, false);
        ten.titulo("Utilidad del casino por quincena", sub);
        ten.encabezado(new String[] { "Quincena", "Utilidad" }, new HorizontalAlignment[] { izq, der });
        for (Punto p : d.tendencias() == null ? List.<Punto>of() : d.tendencias().casino()) {
            ten.fila(Rol.DATO).texto(p.etiqueta()).moneda(BigDecimal.valueOf(p.valor()));
        }
        ten.terminar(false, true);

        HojaExcel mar = new HojaExcel(estilos, "Por marca", 7, false);
        mar.titulo("Rentabilidad por marca", sub);
        mar.encabezado(new String[] { "Marca", "Máquinas", "Con lecturas", "Utilidad", "Mediana por día", "En servicio",
                "Gastos cargados" }, new HorizontalAlignment[] { izq, der, der, der, der, der, der });
        for (GrupoMarca g : d.marcas() == null ? List.<GrupoMarca>of() : d.marcas()) {
            HojaExcel.FilaExcel fila = mar.fila(Rol.DATO).texto(g.marca()).entero(g.maquinas()).entero(g.conLecturas())
                    .moneda(g.utilidad());
            monedaOVacio(fila, g.medianaDia());
            if (g.disponibilidad() == null) {
                fila.vacio();
            } else {
                fila.pct(g.disponibilidad() / 100);
            }
            fila.moneda(g.gastoDirecto());
        }
        mar.terminar(true, true);

        HojaExcel rec0 = new HojaExcel(estilos, "Recuperación", 10, true);
        rec0.titulo("Recuperación de la compra (hasta hoy)", sub);
        rec0.encabezado(new String[] { "Código", "Nombre", "Marca", "Desde", "Valor de compra", "Utilidad",
                "Gastos cargados", "Neto", "Recuperado", "Estado" },
                new HorizontalAlignment[] { cen, izq, izq, cen, der, der, der, der, der, izq });
        int pr0 = rec0.siguienteFila();
        for (Recuperacion c : d.compras() == null ? List.<Recuperacion>of() : d.compras()) {
            int filaN = rec0.siguienteFila();
            HojaExcel.FilaExcel fila = rec0.fila(Rol.DATO).centro(c.clave()).texto(c.nombre()).texto(c.marca());
            if (c.desde() == null) {
                fila.vacio();
            } else {
                fila.fecha(c.desde());
            }
            fila.moneda(c.valorCompra()).moneda(c.utilidad()).moneda(c.gastoDirecto())
                    .formulaMoneda(HojaExcel.ref(5, filaN) + "-" + HojaExcel.ref(6, filaN))
                    .pct(c.porcentaje() / 100).texto(estadoCompra(c));
        }
        if (rec0.siguienteFila() > pr0) {
            rec0.nota("Neto = utilidad − gastos cargados; no incluye los gastos generales del casino.");
        }
        rec0.terminar(true, true);

        HojaExcel zon = new HojaExcel(estilos, "Zonas", 6, false);
        zon.titulo("Utilidad por zona", sub);
        MapaCalor m = d.mapa();
        zon.encabezado(new String[] { "Zona", "Máquinas", "Utilidad", "Días-máquina", "Por día", "Estimado" },
                new HorizontalAlignment[] { izq, der, der, der, der, cen });
        int pz = zon.siguienteFila();
        if (m != null) {
            for (CeldaZona z : m.zonas()) {
                HojaExcel.FilaExcel fila = zon.fila(Rol.DATO).texto(z.nombre()).entero(z.maquinas()).moneda(z.utilidad())
                        .entero(z.diasMaquina());
                monedaOVacio(fila, z.porDia());
                fila.centro(z.estimado() ? "Sí" : "");
            }
            zon.fila(Rol.DATO).texto("Fuera de las zonas").vacio().moneda(m.fueraDeZonas()).vacio().vacio().vacio();
            zon.fila(Rol.DATO).texto("Sin ubicación asignada").vacio().moneda(m.sinUbicacion()).vacio().vacio().vacio();
            int uz = zon.siguienteFila() - 1;
            zon.fila(Rol.TOTAL).texto("Total").vacio()
                    .formulaMoneda("SUM(" + HojaExcel.ref(2, pz) + ":" + HojaExcel.ref(2, uz) + ")").vacio().vacio()
                    .vacio();
            zon.nota("El total es igual al del Informe Casino. " + notaRuleta(m));
        }
        zon.terminar(false, true);

        HojaExcel tra = new HojaExcel(estilos, "Traslados", 10, true);
        tra.titulo("Efecto de los traslados", sub);
        tra.encabezado(new String[] { "Máquina", "Fecha", "De", "A", "Días", "Antes por día", "Después por día",
                "Casino antes", "Casino después", "Estado" },
                new HorizontalAlignment[] { cen, cen, izq, izq, der, der, der, der, der, izq });
        for (EfectoTraslado e : d.efectos()) {
            HojaExcel.FilaExcel fila = tra.fila(Rol.DATO).id(e.codigo()).fecha(e.fecha()).texto(e.zonaAntes())
                    .texto(e.zonaDespues()).entero(e.dias());
            monedaOVacio(fila, e.antesPorDia());
            monedaOVacio(fila, e.despuesPorDia());
            monedaOVacio(fila, e.casinoAntesPorDia());
            monedaOVacio(fila, e.casinoDespuesPorDia());
            fila.texto(switch (e.estado()) {
                case "CALCULADO" -> "Calculado";
                case "SIN_LECTURAS" -> "Sin lecturas antes";
                default -> "Pocos datos";
            });
        }
        tra.nota("Asociación, no causa.");
        tra.terminar(true, true);

        HojaExcel ale = new HojaExcel(estilos, "Alertas", 4, true);
        ale.titulo("Alertas de " + d.alertas().quincena().etiqueta(), sub);
        ale.encabezado(new String[] { "Alerta", "Equipo", "Nombre", "Detalle" },
                new HorizontalAlignment[] { izq, cen, izq, izq });
        for (Alerta a : d.alertas().alertas()) {
            ale.fila(Rol.DATO).texto(a.tipo().titulo()).centro(a.clave()).texto(texto(a.nombre())).texto(a.detalle());
        }
        ale.terminar(true, true);

        HojaExcel rec = new HojaExcel(estilos, "Recomendaciones", 7, true);
        rec.titulo("Recomendaciones y seguimiento", sub);
        rec.encabezado(new String[] { "Regla", "Recomendación", "Detectada", "Decisión", "Nota", "Usuario",
                "Valor al detectar" }, new HorizontalAlignment[] { izq, izq, cen, cen, izq, izq, der });
        for (Recomendacion r : d.diagnostico().recomendaciones()) {
            HojaExcel.FilaExcel fila = rec.fila(Rol.DATO).texto(r.titulo()).texto(r.texto()).fecha(r.detectada())
                    .centro(decision(r.decision())).texto(texto(r.nota())).texto(texto(r.usuario()));
            if (r.valor() == null) {
                fila.vacio();
            } else if (DiagnosticoBiService.SOBRE_CAPACIDAD.equals(r.regla())) {
                fila.entero(r.valor());
            } else {
                fila.moneda(BigDecimal.valueOf(r.valor()));
            }
        }
        rec.terminar(true, true);

        HojaExcel cor = new HojaExcel(estilos, "Correlación", 7, true);
        cor.titulo("Correlación entre máquinas", sub);
        cor.encabezado(new String[] { "Variables", "n", "Pearson r", "p (Pearson)", "Spearman", "p (Spearman)",
                "Lectura" }, new HorizontalAlignment[] { izq, der, der, der, der, der, izq });
        for (Correlacion c : d.correlacion().pares()) {
            boolean hay = c.estado() == EstadoCorrelacion.CALCULADA || c.estado() == EstadoCorrelacion.MUESTRA_PEQUENA;
            HojaExcel.FilaExcel fila = cor.fila(Rol.DATO).texto(c.variableA() + " · " + c.variableB()).entero(c.n());
            fila.texto(hay ? decimal(c.pearson()) : "—").texto(hay ? valorP(c.pPearson()) : "—")
                    .texto(hay ? decimal(c.spearman()) : "—").texto(hay ? valorP(c.pSpearman()) : "—")
                    .texto(lecturaCorrelacion(c));
        }
        cor.nota("Correlación no es causalidad.");
        cor.terminar(false, true);

        HojaExcel pro = new HojaExcel(estilos, "Pronósticos", 6, true);
        pro.titulo("Pronóstico de la próxima quincena", sub);
        pro.encabezado(new String[] { "Equipo", "Nombre", "Por día", "Mínimo probable", "Máximo probable", "Método" },
                new HorizontalAlignment[] { cen, izq, der, der, der, izq });
        List<Pronostico> todos = new ArrayList<>();
        if (d.pronosticos().casino() != null) {
            todos.add(d.pronosticos().casino());
        }
        todos.addAll(d.pronosticos().equipos());
        for (Pronostico p : todos) {
            HojaExcel.FilaExcel fila = pro.fila(Rol.DATO).centro(p.clave()).texto(texto(p.nombre()));
            if (p.suficiente()) {
                fila.moneda(BigDecimal.valueOf(Math.round(p.porDia())))
                        .moneda(BigDecimal.valueOf(Math.round(p.rangoMin())))
                        .moneda(BigDecimal.valueOf(Math.round(p.rangoMax()))).texto(p.metodo());
            } else {
                fila.vacio().vacio().vacio().texto("Datos insuficientes");
            }
        }
        pro.terminar(true, true);

        estilos.guardar(ruta);
    }

    private static void monedaOVacio(HojaExcel.FilaExcel f, BigDecimal v) {
        if (v == null) {
            f.vacio();
        } else {
            f.moneda(v);
        }
    }

    // ==================== AUXILIARES ====================

    /** Cambio en porcentaje (de 0 a 100) de antes a después; null si no se puede calcular. */
    static Double cambio(BigDecimal antes, BigDecimal despues) {
        if (antes == null || despues == null || antes.signum() == 0) {
            return null;
        }
        return (despues.doubleValue() - antes.doubleValue()) / Math.abs(antes.doubleValue()) * 100;
    }

    /** Dónde cuenta la ruleta en la tabla de zonas: sus puestos son máquinas de su zona (DEC-063). */
    private static String notaRuleta(MapaCalor m) {
        if (m.ruleta() == null || m.ruleta().signum() == 0 && m.ruletaPorDia() == null) {
            return "";
        }
        String zona = MapaCalorService.zonaDeLaRuleta(m.plano());
        return "La ruleta (total " + Diseno.moneda(m.ruleta()) + ") ya está incluida "
                + (zona == null ? "en «Fuera de las zonas»" : "en la Zona " + zona)
                + ": cada puesto cuenta como una máquina donde está dibujada la ruleta.";
    }

    private static String porcentaje(Double v) {
        return v == null ? "—" : String.format(new java.util.Locale("es", "CO"), "%.0f %%", v);
    }

    static String estadoCompra(Recuperacion c) {
        if (c.fechaRecuperada() != null) {
            return "Recuperada el " + Diseno.fecha(c.fechaRecuperada())
                    + (c.mesesParaRecuperar() == null ? "" : " (" + c.mesesParaRecuperar() + " meses)");
        }
        if (c.mesesRestantes() == null) {
            return c.neto().signum() <= 0 ? "Sin recuperar: lleva pérdida" : "Sin datos para proyectar";
        }
        return "Faltan unos " + (long) Math.ceil(c.mesesRestantes()) + " meses";
    }

    private static String textoCambio(Double c) {
        return c == null ? "—" : Diseno.cambio(c);
    }

    private static int[] signo(BigDecimal v) {
        return v != null && v.signum() < 0 ? Diseno.NEGATIVO : null;
    }

    private static String texto(String s) {
        return s == null ? "" : s;
    }

    private static String pesos(double v) {
        return Double.isNaN(v) ? "—" : Diseno.moneda(BigDecimal.valueOf(Math.round(v)));
    }

    private static String decimal(double v) {
        return Double.isNaN(v) ? "—" : String.format(new java.util.Locale("es", "CO"), "%.2f", v);
    }

    private static String valorP(double p) {
        if (Double.isNaN(p)) {
            return "—";
        }
        return p < 0.001 ? "< 0,001" : String.format(new java.util.Locale("es", "CO"), "%.3f", p);
    }

    private static String lecturaCorrelacion(Correlacion c) {
        return switch (c.estado()) {
            case DATOS_INSUFICIENTES -> "Datos insuficientes (menos de 10 máquinas)";
            case SIN_VARIACION -> "No se puede calcular: una de las dos no varía";
            default -> {
                double r = Math.abs(c.spearman());
                String fuerza = r >= 0.7 ? "fuerte" : r >= 0.4 ? "moderada" : "débil";
                String sentido = c.spearman() >= 0 ? "positiva" : "negativa";
                String azar = c.pSpearman() >= 0.05 ? "; podría ser azar" : "";
                yield "Asociación " + fuerza + " " + sentido + azar
                        + (c.estado() == EstadoCorrelacion.MUESTRA_PEQUENA ? " · muestra pequeña" : "");
            }
        };
    }

    private static String decision(String d) {
        return switch (d) {
            case "ACEPTADA" -> "Aceptada";
            case "DESCARTADA" -> "Descartada";
            default -> "Pendiente";
        };
    }

    private static TextAlignment[] alinear(String codigo) {
        TextAlignment[] r = new TextAlignment[codigo.length()];
        for (int i = 0; i < codigo.length(); i++) {
            r[i] = switch (codigo.charAt(i)) {
                case 'C' -> TextAlignment.CENTER;
                case 'R' -> TextAlignment.RIGHT;
                default -> TextAlignment.LEFT;
            };
        }
        return r;
    }
}
