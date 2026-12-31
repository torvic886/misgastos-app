package com.misgastos.service.diseno;

import java.math.BigDecimal;
import java.util.Map;

/**
 * Frases de resumen de los informes PDF (DEC-035): lo más importante del informe en una línea,
 * escrita a partir de los mismos datos que ya muestra el informe.
 */
public final class Resumen {

    private Resumen() {
    }

    /** "1 gasto" / "128 gastos". */
    public static String cantidad(long n, String singular, String plural) {
        return Diseno.entero(n) + " " + (n == 1 ? singular : plural);
    }

    /**
     * "Se registraron 128 gastos por $18.450.000. La categoría con más gasto fue Nómina,
     * con $7.750.000 (42,0 %)." La segunda frase solo aparece si hay montos por grupo.
     *
     * @param grupo nombre del grupo en singular, por ejemplo "categoría" o "subcategoría"
     */
    public static String gastos(long registros, BigDecimal total, Map<String, BigDecimal> porGrupo, String grupo) {
        String frase = (registros == 1 ? "Se registró " : "Se registraron ")
            + cantidad(registros, "gasto", "gastos") + " por " + Diseno.moneda(total) + ".";
        return frase + mayor(porGrupo, total, grupo);
    }

    /** El grupo con más gasto, el mismo que nombra la frase; null si no hay grupos. */
    public static Map.Entry<String, BigDecimal> grupoMayor(Map<String, BigDecimal> porGrupo) {
        return porGrupo.entrySet().stream().max(Map.Entry.comparingByValue()).orElse(null);
    }

    /** " La categoría con más gasto fue X, con $Y (Z %)." o vacío si no hay datos. */
    public static String mayor(Map<String, BigDecimal> porGrupo, BigDecimal total, String grupo) {
        if (porGrupo == null || porGrupo.isEmpty() || total == null || total.signum() <= 0) {
            return "";
        }
        Map.Entry<String, BigDecimal> mayor = grupoMayor(porGrupo);
        if (mayor == null || mayor.getValue() == null || mayor.getValue().signum() <= 0) {
            return "";
        }
        double pct = mayor.getValue().doubleValue() / total.doubleValue() * 100;
        return " La " + grupo + " con más gasto fue " + mayor.getKey() + ", con "
            + Diseno.moneda(mayor.getValue()) + " (" + Diseno.porcentaje(pct) + ").";
    }
}
