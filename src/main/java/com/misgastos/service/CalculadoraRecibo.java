package com.misgastos.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Calculo del recibo de pago de una quincena. Funciones puras: no leen la base ni parametros.
 * Quien la llame entrega los valores ya vigentes (salario, auxilio, divisor, porcentajes) y los minutos.
 * Redondeo: al peso por concepto (HALF_UP), una sola vez por concepto, para que el recibo sume lo que muestra.
 */
public final class CalculadoraRecibo {

    private static final Logger log = LoggerFactory.getLogger(CalculadoraRecibo.class);

    /** Base del sueldo y del auxilio proporcional: mes comercial de 30 dias. */
    public static final int DIAS_MES = 30;

    private static final int MIN_POR_HORA = 60;

    /** Hora completa = 100 %; a las horas festivas se les suma el recargo encima. */
    private static final int PCT_HORA_BASE = 100;
    
    private CalculadoraRecibo() {
    }

    /**
     * Datos de entrada. Montos en pesos; porcentajes como enteros (35 = 35 %).
     * minRN son los minutos de recargo nocturno SIN las horas extra nocturnas (FilaHoras.minRN() directo).
     * El recargo de la hora dominical/festiva nocturna es pctRecargoDominical + pctRecargoNocturno.
     */
    public record Entrada(
            long salarioMensual,
            int diasLiquidados,
            long auxilioMensual,
            int divisorHora,
            int minHED,
            int minHEN,
            int minRN,
            int minHDF,
            int minHFN,
            int pctRecargoNocturno,
            int pctHED,
            int pctHEN,
            int pctRecargoDominical,
            int pctSalud,
            int pctPension,
            long prestamos,
            long otrasDeducciones,
            int diasIncapacidadComun,
            int diasIncapacidadLaboral,
            int diasVacaciones,
            int pctIncapacidadComunCentesimas,
            long salarioMinimoMensual) {

        /** Sin incapacidades ni vacaciones pagadas: el recibo de siempre. */
        public Entrada(long salarioMensual, int diasLiquidados, long auxilioMensual, int divisorHora, int minHED,
                int minHEN, int minRN, int minHDF, int minHFN, int pctRecargoNocturno, int pctHED, int pctHEN,
                int pctRecargoDominical, int pctSalud, int pctPension, long prestamos, long otrasDeducciones) {
            this(salarioMensual, diasLiquidados, auxilioMensual, divisorHora, minHED, minHEN, minRN, minHDF, minHFN,
                    pctRecargoNocturno, pctHED, pctHEN, pctRecargoDominical, pctSalud, pctPension, prestamos,
                    otrasDeducciones, 0, 0, 0, 0, 0);
        }
    }

    public record Resultado(
            long salario,
            long auxilioTransporte,
            long horasExtraDiurnas,
            long horasExtraNocturnas,
            long recargoNocturno,
            long recargoDominicalDiurno,
            long recargoDominicalNocturno,
            long totalDevengado,
            long baseSaludPension,
            long salud,
            long pension,
            long prestamos,
            long otrasDeducciones,
            long totalDeducciones,
            long neto,
            long incapacidad,
            long vacaciones) {

        public Resultado(long salario, long auxilioTransporte, long horasExtraDiurnas, long horasExtraNocturnas,
                long recargoNocturno, long recargoDominicalDiurno, long recargoDominicalNocturno, long totalDevengado,
                long baseSaludPension, long salud, long pension, long prestamos, long otrasDeducciones,
                long totalDeducciones, long neto) {
            this(salario, auxilioTransporte, horasExtraDiurnas, horasExtraNocturnas, recargoNocturno,
                    recargoDominicalDiurno, recargoDominicalNocturno, totalDevengado, baseSaludPension, salud, pension,
                    prestamos, otrasDeducciones, totalDeducciones, neto, 0, 0);
        }
    }

    public static Resultado calcular(Entrada e) {
        validar(e);

        long salario = proporcional(e.salarioMensual(), e.diasLiquidados());
        long auxilio = proporcional(e.auxilioMensual(), e.diasLiquidados());

        // HED y HEN: pct es el valor total de la hora (125 % = 1,25 veces la hora).
        long hed = valorHoras(e.salarioMensual(), e.divisorHora(), e.pctHED(), e.minHED());
        long hen = valorHoras(e.salarioMensual(), e.divisorHora(), e.pctHEN(), e.minHEN());
        // RN: solo el recargo. HDF y HFN: hora completa (100 %) mas recargos, como la nomina en papel.
        long rn = valorHoras(e.salarioMensual(), e.divisorHora(), e.pctRecargoNocturno(), e.minRN());
        long hdf = valorHoras(e.salarioMensual(), e.divisorHora(),
                PCT_HORA_BASE + e.pctRecargoDominical(), e.minHDF());
        long hfn = valorHoras(e.salarioMensual(), e.divisorHora(),
                PCT_HORA_BASE + e.pctRecargoDominical() + e.pctRecargoNocturno(), e.minHFN());

        // DEC-019: días de incapacidad y vacaciones se pagan aparte; el auxilio no (va con diasLiquidados).
        long incapacidad = valorIncapacidad(e);
        long vacaciones = proporcional(e.salarioMensual(), e.diasVacaciones());

        long totalDevengado = salario + auxilio + hed + hen + rn + hdf + hfn + incapacidad + vacaciones;

        // Salud y pension: sobre sueldo + extras + recargos + incapacidad + vacaciones, SIN auxilio.
        long base = salario + hed + hen + rn + hdf + hfn + incapacidad + vacaciones;
        long salud = porcentajeCentena(base, e.pctSalud());
        long pension = porcentajeCentena(base, e.pctPension());

        long totalDeducciones = salud + pension + e.prestamos() + e.otrasDeducciones();
        long neto = totalDevengado - totalDeducciones;

        log.debug("Recibo calculado: {} dias liquidados, divisor {}", e.diasLiquidados(), e.divisorHora());
        return new Resultado(salario, auxilio, hed, hen, rn, hdf, hfn, totalDevengado,
                base, salud, pension, e.prestamos(), e.otrasDeducciones(), totalDeducciones, neto,
                incapacidad, vacaciones);
    }

    /**
     * Incapacidad laboral al 100 %. Común: salario diario × porcentaje (centésimas), redondeado al
     * peso, y nunca menos que el salario mínimo diario de esos días (DEC-019).
     */
    static long valorIncapacidad(Entrada e) {
        long laboral = proporcional(e.salarioMensual(), e.diasIncapacidadLaboral());
        if (e.diasIncapacidadComun() == 0) {
            return laboral;
        }
        long comun = BigDecimal.valueOf(e.salarioMensual()).multiply(BigDecimal.valueOf(e.diasIncapacidadComun()))
                .multiply(BigDecimal.valueOf(e.pctIncapacidadComunCentesimas()))
                .divide(BigDecimal.valueOf(DIAS_MES * 10_000L), 0, RoundingMode.HALF_UP).longValueExact();
        long piso = proporcional(e.salarioMinimoMensual(), e.diasIncapacidadComun());
        return laboral + Math.max(comun, piso);
    }

    /** monto mensual * dias / 30, redondeado al peso. */
    static long proporcional(long mensual, int dias) {
        return BigDecimal.valueOf(mensual).multiply(BigDecimal.valueOf(dias))
                .divide(BigDecimal.valueOf(DIAS_MES), 0, RoundingMode.HALF_UP).longValueExact();
    }

    /** (salario / divisor, a 2 decimales) * pct * minutos / (60 * 100), redondeado al peso, como la nomina en papel. */
    static long valorHoras(long salarioMensual, int divisor, int pct, int minutos) {
        BigDecimal valorHora = BigDecimal.valueOf(salarioMensual)
                .divide(BigDecimal.valueOf(divisor), 2, RoundingMode.HALF_UP);
        return valorHora.multiply(BigDecimal.valueOf(pct))
                .multiply(BigDecimal.valueOf(minutos))
                .divide(BigDecimal.valueOf(MIN_POR_HORA * 100L), 0, RoundingMode.HALF_UP).longValueExact();
    }

    /** base * pct / 100, redondeado al peso. */
    static long porcentaje(long base, int pct) {
        return BigDecimal.valueOf(base).multiply(BigDecimal.valueOf(pct))
                .divide(BigDecimal.valueOf(100), 0, RoundingMode.HALF_UP).longValueExact();
    }
    
    /** base * pct / 100, redondeado hacia arriba a la centena (como la nomina en papel). */
    static long porcentajeCentena(long base, int pct) {
        return BigDecimal.valueOf(base).multiply(BigDecimal.valueOf(pct))
                .divide(BigDecimal.valueOf(10_000), 0, RoundingMode.UP)
                .multiply(BigDecimal.valueOf(100)).longValueExact();
    }

    private static void validar(Entrada e) {
        if (e == null) {
            throw new IllegalArgumentException("Faltan los datos del recibo");
        }
        if (e.divisorHora() <= 0) {
            throw new IllegalArgumentException("El divisor de la hora debe ser mayor que cero");
        }
        if (e.diasLiquidados() < 0 || e.diasLiquidados() > DIAS_MES) {
            throw new IllegalArgumentException("Los dias liquidados deben estar entre 0 y " + DIAS_MES);
        }
        if (e.salarioMensual() < 0 || e.auxilioMensual() < 0 || e.prestamos() < 0 || e.otrasDeducciones() < 0) {
            throw new IllegalArgumentException("Los montos no pueden ser negativos");
        }
        if (e.minHED() < 0 || e.minHEN() < 0 || e.minRN() < 0 || e.minHDF() < 0 || e.minHFN() < 0) {
            throw new IllegalArgumentException("Los minutos no pueden ser negativos");
        }
        if (e.diasIncapacidadComun() < 0 || e.diasIncapacidadLaboral() < 0 || e.diasVacaciones() < 0
                || e.diasLiquidados() + e.diasIncapacidadComun() + e.diasIncapacidadLaboral()
                        + e.diasVacaciones() > DIAS_MES) {
            throw new IllegalArgumentException("Los días de incapacidad y vacaciones no cuadran con la quincena");
        }
    }
}