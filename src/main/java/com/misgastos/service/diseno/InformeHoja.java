package com.misgastos.service.diseno;

import com.misgastos.service.diseno.PdfEstilo.Fila;
import java.util.List;
import java.util.Set;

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

    /**
     * Una tabla. Sin columnas no lleva encabezado; sin sección no lleva título.
     *
     * @param destacadas cuántas de las últimas columnas llevan fondo, como el total y el promedio (DEC-113)
     */
    public record Bloque(String seccion, List<String> columnas, List<Lado> lados, List<FilaHoja> filas,
            int destacadas) {

        public Bloque(String seccion, List<String> columnas, List<Lado> lados, List<FilaHoja> filas) {
            this(seccion, columnas, lados, filas, 0);
        }

        public boolean destacada(int columna) {
            return columna >= lados.size() - destacadas;
        }
    }

    /**
     * @param negativa la última celda es un valor negativo y va en rojo
     * @param rojas    otras columnas con valor negativo, cuando la fila tiene varios valores (DEC-113)
     */
    public record FilaHoja(Fila tipo, boolean negativa, List<String> textos, Set<Integer> rojas) {

        public FilaHoja(Fila tipo, boolean negativa, List<String> textos) {
            this(tipo, negativa, textos, Set.of());
        }

        public boolean roja(int columna) {
            return negativa && columna == textos.size() - 1 || rojas.contains(columna);
        }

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
