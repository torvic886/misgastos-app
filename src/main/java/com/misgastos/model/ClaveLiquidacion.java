package com.misgastos.model;

/** Valores con los que se calcula la liquidación mensual de máquinas (DEC-114), en el orden del informe. */
public enum ClaveLiquidacion {

    PORCENTAJE("Porcentaje sobre la utilidad", true,
        "A cada máquina; si perdió en el mes, queda en $0."),
    COLJUEGOS("Coljuegos administración", true, "Sobre el resultado del porcentaje anterior."),
    IVA("IVA por máquina", false, "Por cada máquina que hay al cerrar el mes."),
    ONLINE("Online", false, "Un solo valor para todo el mes."),
    GASTOS_ADMINISTRATIVOS("Gastos administrativos", false, "Un solo valor para todo el mes."),
    RETENCION("Retención de ventas", true, "Sobre la utilidad total del mes.");

    private final String etiqueta;
    private final boolean porcentaje;
    private final String uso;

    ClaveLiquidacion(String etiqueta, boolean porcentaje, String uso) {
        this.etiqueta = etiqueta;
        this.porcentaje = porcentaje;
        this.uso = uso;
    }

    public String getEtiqueta() {
        return etiqueta;
    }

    public boolean esPorcentaje() {
        return porcentaje;
    }

    public String getUso() {
        return uso;
    }
}
