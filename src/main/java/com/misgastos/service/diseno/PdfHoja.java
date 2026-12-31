package com.misgastos.service.diseno;

import com.itextpdf.layout.element.Cell;
import com.itextpdf.layout.element.Table;
import com.itextpdf.layout.properties.TextAlignment;
import com.misgastos.service.diseno.InformeHoja.Bloque;
import com.misgastos.service.diseno.InformeHoja.FilaHoja;
import com.misgastos.service.diseno.InformeHoja.Lado;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Escribe un {@link InformeHoja} en PDF con los colores verdes (DEC-093). No calcula nada. */
public final class PdfHoja {

    private PdfHoja() {
    }

    /**
     * @param letra   tamaño de letra de las tablas
     * @param ajustar true = reduce la letra si las columnas no caben entre los márgenes
     */
    public static void exportar(InformeHoja informe, String ruta, boolean horizontal, float letra, boolean ajustar)
            throws IOException {
        try (PdfEstilo pdf = new PdfEstilo(ruta, informe.nombre(), horizontal)) {
            pdf.tema(TemaPdf.VERDE);
            pdf.tamTabla(letra);
            escribir(pdf, informe, ajustar);
        }
    }

    /** Varias partes en un solo PDF, cada una desde una página nueva (DEC-095). */
    public static void exportarPartes(String nombre, List<InformeHoja> partes, String ruta, float letra)
            throws IOException {
        try (PdfEstilo pdf = new PdfEstilo(ruta, nombre, false)) {
            pdf.tema(TemaPdf.VERDE);
            pdf.tamTabla(letra);
            for (int i = 0; i < partes.size(); i++) {
                if (i > 0) {
                    pdf.nuevaPagina();
                }
                escribir(pdf, partes.get(i), false);
            }
        }
    }

    private static void escribir(PdfEstilo pdf, InformeHoja informe, boolean ajustar) {
        pdf.titulo(informe.titulo(), informe.periodo());
        informe.datos().forEach(dato -> pdf.propiedad(dato[0], dato[1]));
        pdf.resumen(informe.resumen());
        if (!informe.indicadores().isEmpty()) {
            pdf.indicadores(informe.indicadores().toArray(String[][]::new));
        }
        for (Bloque bloque : informe.bloques()) {
            escribir(pdf, bloque, ajustar);
        }
        if (!informe.nota().isBlank()) {
            pdf.nota(informe.nota());
        }
    }

    private static void escribir(PdfEstilo pdf, Bloque bloque, boolean ajustar) {
        if (!bloque.seccion().isBlank()) {
            pdf.seccion(bloque.seccion());
        }
        if (ajustar) {
            pdf.ajustarTablaAlAncho(textos(bloque));
        }
        TextAlignment[] lados = bloque.lados().stream().map(PdfHoja::alineacion).toArray(TextAlignment[]::new);
        Table tabla = pdf.tabla(new float[lados.length]);
        if (!bloque.columnas().isEmpty()) {
            pdf.encabezado(tabla, bloque.columnas().toArray(String[]::new), lados);
            for (int i = lados.length - bloque.destacadas(); i < lados.length; i++) {
                tabla.getHeader().getCell(0, i).setBackgroundColor(PdfEstilo.c(TemaPdf.VERDE.fuerte()));
            }
        }
        for (FilaHoja fila : bloque.filas()) {
            for (int i = 0; i < lados.length; i++) {
                Cell celda = pdf.celda(fila.textos().get(i), alineacion(fila.lado(i, bloque.lados())), fila.tipo(),
                    fila.roja(i) ? Diseno.NEGATIVO : null);
                if (bloque.destacada(i)) {
                    celda.setBackgroundColor(PdfEstilo.c(TemaPdf.VERDE.tarjeta()));
                }
                tabla.addCell(celda);
            }
        }
        pdf.agregar(tabla);
    }

    private static List<String[]> textos(Bloque bloque) {
        List<String[]> todos = new ArrayList<>();
        // Sin encabezado no hay título que medir; en uno de dos renglones cuenta el más largo
        if (!bloque.columnas().isEmpty()) {
            todos.add(bloque.columnas().stream().map(PdfHoja::renglonMasLargo).toArray(String[]::new));
        }
        bloque.filas().forEach(fila -> todos.add(fila.textos().toArray(String[]::new)));
        return todos;
    }

    private static String renglonMasLargo(String titulo) {
        return titulo.lines().max(Comparator.comparingInt(String::length)).orElse("");
    }

    private static TextAlignment alineacion(Lado lado) {
        return switch (lado) {
            case IZQUIERDA -> TextAlignment.LEFT;
            case CENTRO -> TextAlignment.CENTER;
            case DERECHA -> TextAlignment.RIGHT;
        };
    }
}
