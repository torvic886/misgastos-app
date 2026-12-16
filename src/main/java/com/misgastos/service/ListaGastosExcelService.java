package com.misgastos.service;

import com.misgastos.model.Gasto;
import com.misgastos.service.diseno.ExcelEstilo;
import com.misgastos.service.diseno.ExcelEstilo.Rol;
import com.misgastos.service.diseno.HojaExcel;
import com.misgastos.util.Formatos;
import org.apache.poi.ss.usermodel.HorizontalAlignment;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Excel de «Historial de Gastos» con el diseño común de la app (DEC-023): franja de marca, título,
 * resumen, encabezado índigo, filas alternas, total con fórmula, filtros y panel congelado.
 * Solo escribe el archivo; los gastos (periodo y filtro) los elige quien llama.
 */
@Service
public class ListaGastosExcelService {

    private static final Logger log = LoggerFactory.getLogger(ListaGastosExcelService.class);

    static final String[] COLUMNAS = { "ID", "Fecha", "Hora", "Categoría", "Producto", "Cédula", "Nombre",
            "Cantidad", "Valor unitario", "Valor total" };

    private static final HorizontalAlignment[] ALINEACION = { HorizontalAlignment.CENTER,
            HorizontalAlignment.CENTER, HorizontalAlignment.CENTER, HorizontalAlignment.LEFT,
            HorizontalAlignment.LEFT, HorizontalAlignment.LEFT, HorizontalAlignment.LEFT,
            HorizontalAlignment.RIGHT, HorizontalAlignment.RIGHT, HorizontalAlignment.RIGHT };

    public void guardar(List<Gasto> gastos, LocalDate inicio, LocalDate fin, String filtro, String ruta)
            throws Exception {
        ExcelEstilo estilos = new ExcelEstilo();
        HojaExcel hoja = new HojaExcel(estilos, "Gastos", COLUMNAS.length, true);

        String subtitulo = "Del " + inicio.format(Formatos.FECHA) + " al " + fin.format(Formatos.FECHA)
                + (filtro == null || filtro.isBlank() ? "" : "  ·  Filtro: «" + filtro.trim() + "»");
        hoja.titulo("Historial de Gastos", subtitulo);

        BigDecimal total = gastos.stream().map(Gasto::getValorTotal).reduce(BigDecimal.ZERO, BigDecimal::add);
        hoja.indicadorEntero("Gastos", gastos.size());
        hoja.indicadorMoneda("Total", total);
        hoja.espacio();

        hoja.encabezado(COLUMNAS, ALINEACION);
        int primera = hoja.siguienteFila();
        for (Gasto g : gastos) {
            hoja.fila(Rol.DATO)
                    .id(g.getId())
                    .fecha(g.getFecha())
                    .hora(g.getHora())
                    .texto(g.getCategoria() == null ? "" : g.getCategoria().getNombre())
                    .texto(g.getProducto())
                    .texto(g.getCedula())
                    .texto(g.getNombrePersona())
                    .entero(g.getCantidad())
                    .moneda(g.getValorUnitario())
                    .moneda(g.getValorTotal());
        }
        int ultima = hoja.siguienteFila() - 1;

        HojaExcel.FilaExcel fila = hoja.fila(Rol.TOTAL).texto("TOTAL");
        for (int i = 1; i < COLUMNAS.length - 1; i++) {
            fila.vacio();
        }
        if (gastos.isEmpty()) {
            fila.moneda(BigDecimal.ZERO);
        } else {
            int col = COLUMNAS.length - 1;
            fila.formulaMoneda("SUM(" + HojaExcel.ref(col, primera) + ":" + HojaExcel.ref(col, ultima) + ")");
        }

        hoja.terminar(true, true);
        estilos.guardar(ruta);
        log.info("Excel de gastos exportado: {} gastos", gastos.size());
    }
}
