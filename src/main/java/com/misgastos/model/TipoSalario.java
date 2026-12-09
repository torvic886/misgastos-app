package com.misgastos.model;

/** Cómo se obtiene el salario mensual de un empleado en cada quincena (V20). */
public enum TipoSalario {
    /** El valor escrito en el empleado. */
    FIJO("Salario fijo"),
    /** El salario mínimo vigente en la quincena (Nómina → Parámetros). */
    MINIMO("Salario mínimo"),
    /** El mínimo vigente más un adicional fijo, por ejemplo el de las encargadas. */
    MINIMO_MAS_ADICIONAL("Mínimo + adicional");

    private final String texto;

    TipoSalario(String texto) {
        this.texto = texto;
    }

    public String getTexto() {
        return texto;
    }

    @Override
    public String toString() {
        return texto;
    }
}
