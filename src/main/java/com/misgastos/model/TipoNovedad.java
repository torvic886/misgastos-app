package com.misgastos.model;

/** Tipos de novedad. El nombre del enum es lo que se guarda en la columna tipo. */
public enum TipoNovedad {
    /** Incapacidad de origen común (enfermedad o accidente fuera del trabajo). */
    INCAPACIDAD("Incapacidad"),
    /** Accidente de trabajo o enfermedad laboral: se paga al 100 % (DEC-019). */
    INCAPACIDAD_LABORAL("Incapacidad laboral"),
    PERMISO("Permiso"),
    VACACIONES("Vacaciones"),
    FALTA("Falta"),
    CAMBIO_TURNO("Cambio de turno"),
    NOTA("Nota");

    private final String etiqueta;

    TipoNovedad(String etiqueta) {
        this.etiqueta = etiqueta;
    }

    public String getEtiqueta() { return etiqueta; }

    /** Las que impiden trabajar ese día: descuentan días y el turno no suma horas (DEC-004). */
    public boolean impideTrabajar() {
        return this == INCAPACIDAD || this == INCAPACIDAD_LABORAL || this == VACACIONES || this == PERMISO
                || this == FALTA;
    }

    /** Busca el tipo por el nombre guardado en la base. Devuelve null si no existe. */
    public static TipoNovedad deNombre(String nombre) {
        for (TipoNovedad t : values()) {
            if (t.name().equals(nombre)) {
                return t;
            }
        }
        return null;
    }

    @Override
    public String toString() {
        return etiqueta;
    }
}