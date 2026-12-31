package com.misgastos.service.diseno;

import com.misgastos.service.diseno.PdfEstilo.Fila;
import java.util.List;

/**
 * Contenido de un informe, ya escrito como se muestra. El PDF ({@link PdfHoja}) y la vista «Hoja»
 * de Informes salen de aquí, para que siempre digan lo mismo (DEC-092, DEC-093).
 *
 * @param nombre      nombre corto, en la franja superior
 * @param periodo     debajo del título; null si no lleva
 * @param datos       líneas {etiqueta, valor} debajo del título
 * @param resumen     frase de lo más importante; vacía si no hay
 * @param indicadores tarjetas {etiqueta, valor}
 * @param bloques     tablas, en orden
 * @param nota        texto final, o el único texto cuando no hay nada que mostrar; vacía si no hay
 */
public record InformeHoja(String nombre, String titulo, String periodo, List<String[]> datos, String resumen,
        List<String[]> indicadores, List<Bloque> bloques, String nota) {

    public enum Lado { IZQUIERDA, CENTRO, DERECHA }

    /** Una tabla. Sin columnas no lleva encabezado; sin sección no lleva título. */
    public record Bloque(String seccion, List<String> columnas, List<Lado> lados, List<FilaHoja> filas) {
    }

    /** @param negativa la última celda es un valor negativo y va en rojo */
    public record FilaHoja(Fila tipo, boolean negativa, List<String> textos) {

        public static FilaHoja de(Fila tipo, String... textos) {
            return new FilaHoja(tipo, false, List.of(textos));
        }

        /** El rótulo del total va a la izquierda aunque su columna vaya centrada. */
        public Lado lado(int columna, List<Lado> lados) {
            return tipo == Fila.TOTAL && columna == 0 ? Lado.IZQUIERDA : lados.get(columna);
        }
    }

    /** Informe sin nada que mostrar: solo el título y el aviso. */
    public static InformeHoja vacio(String nombre, String titulo, String periodo, List<String[]> datos, String aviso) {
        return new InformeHoja(nombre, titulo, periodo, datos, "", List.of(), List.of(), aviso);
    }
}
