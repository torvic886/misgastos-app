package com.misgastos.util;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;

/**
 * Anterior · Este mes · Siguiente de la pantalla de Informes. Mueve el periodo elegido en bloques
 * de su mismo tamaño: meses completos por meses, años completos por años y cualquier otro rango por
 * su número de días. Sin pantalla, para poder probarlo.
 */
public final class PeriodoInforme {

    private PeriodoInforme() {
    }

    /** Fechas de inicio y fin de un periodo. */
    public record Periodo(LocalDate inicio, LocalDate fin) {
    }

    /** Periodos que se eligen con un botón en «Utilidad por meses» (DEC-113). */
    public enum Tramo {
        ANIO(12), SEMESTRE(6), TRIMESTRE(3);

        private final int meses;

        Tramo(int meses) {
            this.meses = meses;
        }

        /** El año, semestre o trimestre completo en el que cae la fecha. */
        public Periodo de(LocalDate fecha) {
            int primero = (fecha.getMonthValue() - 1) / meses * meses + 1;
            YearMonth desde = YearMonth.of(fecha.getYear(), primero);
            return new Periodo(desde.atDay(1), desde.plusMonths(meses - 1).atEndOfMonth());
        }

        /** El tramo que coincide justo con esas fechas; null si no es ninguno. */
        public static Tramo de(LocalDate inicio, LocalDate fin) {
            Periodo periodo = new Periodo(inicio, fin);
            return inicio == null ? null
                : Arrays.stream(values()).filter(t -> t.de(inicio).equals(periodo)).findFirst().orElse(null);
        }

        /** «Año 2026», «2.º semestre de 2026», «4.º trimestre de 2026». */
        public String nombre(LocalDate fecha) {
            if (this == ANIO) {
                return "Año " + fecha.getYear();
            }
            int numero = (fecha.getMonthValue() - 1) / meses + 1;
            return numero + ".º " + (this == SEMESTRE ? "semestre" : "trimestre") + " de " + fecha.getYear();
        }
    }

    /** Este mes completo, o este año completo para el informe anual. */
    public static Periodo actual(boolean anual, LocalDate hoy) {
        if (anual) {
            return new Periodo(hoy.withDayOfYear(1), hoy.withDayOfYear(hoy.lengthOfYear()));
        }
        YearMonth mes = YearMonth.from(hoy);
        return new Periodo(mes.atDay(1), mes.atEndOfMonth());
    }

    /**
     * El periodo anterior (direccion -1) o siguiente (+1) del mismo tamaño. Si falta una fecha o están
     * invertidas, parte del mes (o año) de la fecha que haya, o del actual.
     */
    public static Periodo mover(LocalDate inicio, LocalDate fin, int direccion, boolean anual, LocalDate hoy) {
        int paso = direccion < 0 ? -1 : 1;
        if (inicio == null || fin == null || fin.isBefore(inicio)) {
            LocalDate base = inicio != null ? inicio : fin != null ? fin : hoy;
            Periodo p = actual(anual, base);
            return mover(p.inicio(), p.fin(), paso, anual, hoy);
        }
        if (anual) {
            int anio = inicio.getYear() + paso;
            return new Periodo(LocalDate.of(anio, 1, 1), LocalDate.of(anio, 12, 31));
        }
        if (empiezaElDiaUno(inicio)) {
            long meses = ChronoUnit.MONTHS.between(YearMonth.from(inicio), YearMonth.from(fin)) + 1;
            YearMonth desde = YearMonth.from(inicio).plusMonths(paso * meses);
            return new Periodo(desde.atDay(1), desde.plusMonths(meses - 1).atEndOfMonth());
        }
        long dias = ChronoUnit.DAYS.between(inicio, fin) + 1;
        return new Periodo(inicio.plusDays(paso * dias), fin.plusDays(paso * dias));
    }

    /**
     * Un periodo que empieza el día 1 se mueve por meses completos, aunque termine antes del fin de
     * mes: «del 1 al 10 de diciembre» (el mes en curso hasta hoy) pasa a noviembre completo, no a los
     * 10 días anteriores.
     */
    static boolean empiezaElDiaUno(LocalDate inicio) {
        return inicio.getDayOfMonth() == 1;
    }
}
