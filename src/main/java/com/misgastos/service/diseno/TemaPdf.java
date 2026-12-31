package com.misgastos.service.diseno;

/**
 * Colores de un informe en PDF y Excel (RGB). Solo cambia la apariencia: los datos, los textos, el tamaño
 * de la hoja y los márgenes los deciden {@link PdfEstilo} y
 * {@link ExcelEstilo}, y son iguales en todos los temas.
 *
 * @param fuerte     franja superior, títulos y textos en negrita
 * @param encabezado fondo del encabezado de las tablas
 * @param linea      separadores finos
 * @param suave      etiquetas y textos secundarios
 * @param tarjeta    fondo de los indicadores
 * @param destacado  fondo de la fila destacada
 * @param sobrio     true = sin recuadros, bordes ni filas alternas (DEC-092)
 */
public record TemaPdf(int[] fuerte, int[] encabezado, int[] linea, int[] suave, int[] tarjeta,
                      int[] destacado, boolean sobrio) {

    /** Azul noche e índigo (DEC-035): el de todos los informes que no piden otro. */
    public static final TemaPdf AZUL_NOCHE = new TemaPdf(Diseno.MEDIANOCHE, Diseno.AZUL_PROFUNDO,
        Diseno.LINEA, Diseno.TEXTO_SUAVE, Diseno.FONDO_INDICADOR, Diseno.FONDO_SUAVE, false);

    /** Verde financiero (DEC-092). */
    public static final TemaPdf VERDE = new TemaPdf(new int[] {14, 59, 46}, new int[] {31, 111, 84},
        new int[] {215, 231, 221}, new int[] {91, 111, 104}, new int[] {241, 248, 244},
        new int[] {215, 231, 221}, true);
}
