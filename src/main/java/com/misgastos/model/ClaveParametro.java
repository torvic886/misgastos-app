package com.misgastos.model;

/**
 * Claves de los parametros de nomina. El nombre del enum es lo que se guarda en la columna clave.
 * Cada clave trae su etiqueta, su unidad y el rango de valores que acepta (para atrapar errores de digitacion).
 * Las horas se guardan en formato 24 h (7 p.m. = 19).
 */
public enum ClaveParametro {
    RECARGO_DOMINICAL_FESTIVO("Recargo dominical y festivo", "%", 0, 300),
    RECARGO_NOCTURNO("Recargo nocturno", "%", 0, 300),
    EXTRA_DIURNA("Hora extra diurna", "%", 0, 300),
    EXTRA_NOCTURNA("Hora extra nocturna", "%", 0, 300),
    INICIO_JORNADA_NOCTURNA("Inicio de la jornada nocturna", "hora 0-23", 0, 23),
    FIN_JORNADA_NOCTURNA("Fin de la jornada nocturna", "hora 0-23", 0, 23),
    /**
     * Minutos desde la medianoche (20:30 = 1230); en Parámetros se escribe y se ve como 20:30.
     * Si no hay valor vigente, la noche dominical empieza a las 20:30 o a la de entre semana si es más tarde (DEC-047).
     */
    INICIO_NOCHE_DOMINICAL_FESTIVA("Inicio de la noche en domingos y festivos", "hora:minutos, ej. 20:30", 0, 1439),
    JORNADA_SEMANAL_HORAS("Jornada máxima semanal", "horas", 1, 60),
    SALARIO_MINIMO("Salario mínimo mensual", "$", 1, 20000000),
    AUXILIO_TRANSPORTE("Auxilio de transporte mensual", "$", 0, 5000000),
    PCT_SALUD_TRABAJADOR("Salud del trabajador", "%", 0, 100),
    PCT_PENSION_TRABAJADOR("Pensión del trabajador", "%", 0, 100),
    DIVISOR_HORA("Divisor de la hora ordinaria", "horas/mes", 1, 300),
    /** Centésimas de %: 6667 = 66,67 %. Si no hay valor vigente se usa 6667 (DEC-019). */
    PCT_INCAPACIDAD_COMUN("Pago de incapacidad de origen común (6667 = 66,67 %)", "% × 100", 0, 10000);

    private final String etiqueta;
    private final String unidad;
    private final int minimo;
    private final int maximo;

    ClaveParametro(String etiqueta, String unidad, int minimo, int maximo) {
        this.etiqueta = etiqueta;
        this.unidad = unidad;
        this.minimo = minimo;
        this.maximo = maximo;
    }

    public String getEtiqueta() { return etiqueta; }
    public String getUnidad() { return unidad; }
    public int getMinimo() { return minimo; }
    public int getMaximo() { return maximo; }

    /** Busca la clave por el nombre guardado en la base. Devuelve null si no existe. */
    public static ClaveParametro deNombre(String nombre) {
        for (ClaveParametro c : values()) {
            if (c.name().equals(nombre)) {
                return c;
            }
        }
        return null;
    }

    @Override
    public String toString() {
        return etiqueta;
    }
}