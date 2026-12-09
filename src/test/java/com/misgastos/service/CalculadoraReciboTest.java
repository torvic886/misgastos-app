package com.misgastos.service;

import com.misgastos.service.CalculadoraRecibo.Entrada;
import com.misgastos.service.CalculadoraRecibo.Resultado;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CalculadoraReciboTest {

    private static final long SALARIO = 2_000_000;
    private static final long AUXILIO_MES = 249_095;

    /** Ejemplo del recibo: 15 dias, HED 4 h, HEN 2 h, RN 12 h, dominical 14 h, divisor 210. */
    private static Entrada ejemplo(int dias, int minHED, int minHEN, int minRN, int minHDF, int minHFN,
                                   long prestamos, long otras) {
        return new Entrada(SALARIO, dias, AUXILIO_MES, 210,
                minHED, minHEN, minRN, minHDF, minHFN,
                35, 125, 175, 90,
                4, 4, prestamos, otras);
    }

    @Test
    void reproduceElEjemploConDivisor210() {
        Resultado r = CalculadoraRecibo.calcular(ejemplo(15, 240, 120, 720, 840, 0, 0, 0));

        assertThat(r.salario()).isEqualTo(1_000_000);
        assertThat(r.auxilioTransporte()).isEqualTo(124_548);   // 124.547,5 sube
        assertThat(r.horasExtraDiurnas()).isEqualTo(47_619);
        assertThat(r.horasExtraNocturnas()).isEqualTo(33_333);
        assertThat(r.recargoNocturno()).isEqualTo(40_000);
        assertThat(r.recargoDominicalDiurno()).isEqualTo(253_333);
        assertThat(r.totalDevengado()).isEqualTo(1_498_833);
        assertThat(r.baseSaludPension()).isEqualTo(1_374_285);
        assertThat(r.salud()).isEqualTo(55_000);
        assertThat(r.pension()).isEqualTo(55_000);
        assertThat(r.totalDeducciones()).isEqualTo(110_000);
        assertThat(r.neto()).isEqualTo(1_388_833);
    }

    @Test
    void saludYPensionNoIncluyenElAuxilio() {
        Resultado r = CalculadoraRecibo.calcular(ejemplo(15, 0, 0, 0, 0, 0, 0, 0));

        assertThat(r.baseSaludPension()).isEqualTo(1_000_000);
        assertThat(r.salud()).isEqualTo(40_000);
        assertThat(r.totalDevengado()).isEqualTo(1_124_548);
    }

    @Test
    void conMenosDiasProporcionaSueldoYAuxilio() {
        Resultado r = CalculadoraRecibo.calcular(ejemplo(12, 0, 0, 0, 0, 0, 0, 0));

        assertThat(r.salario()).isEqualTo(800_000);
        assertThat(r.auxilioTransporte()).isEqualTo(99_638);
    }

    @Test
    void dominicalNocturnoUsaRecargoDominicalMasNocturno() {
    	// 2 h * 9.523,81 * 225 % = 42.857,14 -> 42.857
        Resultado r = CalculadoraRecibo.calcular(ejemplo(15, 0, 0, 0, 0, 120, 0, 0));

        assertThat(r.recargoDominicalNocturno()).isEqualTo(42_857);
        assertThat(r.recargoDominicalDiurno()).isZero();
    }

    @Test
    void prestamosYOtrasDeduccionesRestanDelNeto() {
        Resultado r = CalculadoraRecibo.calcular(ejemplo(15, 240, 120, 720, 840, 0, 50_000, 10_000));

        assertThat(r.totalDeducciones()).isEqualTo(170_000);
        assertThat(r.neto()).isEqualTo(1_328_833);
    }

    @Test
    void rechazaDivisorCeroYDiasFueraDeRango() {
        assertThatThrownBy(() -> CalculadoraRecibo.calcular(
                new Entrada(SALARIO, 15, AUXILIO_MES, 0, 0, 0, 0, 0, 0, 35, 125, 175, 90, 4, 4, 0, 0)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> CalculadoraRecibo.calcular(ejemplo(31, 0, 0, 0, 0, 0, 0, 0)))
                .isInstanceOf(IllegalArgumentException.class);
    }
    
    @Test
    void saludYPensionSubenALaCentenaComoElPapel() {
        assertThat(CalculadoraRecibo.porcentajeCentena(1_475_346, 4)).isEqualTo(59_100);
        assertThat(CalculadoraRecibo.porcentajeCentena(1_000_000, 4)).isEqualTo(40_000);
    }
    
    /** 1 al 15 de noviembre de 2026: debe dar lo mismo que la nomina en papel (RN = columna completa, con las HEN). */
    @Test
    void reproduceLaNominaEnPapelDeNoviembre() {
        Resultado cristian = CalculadoraRecibo.calcular(papel(1140, 210, 120, 1560, 120));
        assertThat(cristian.totalDevengado()).isEqualTo(1_570_503);
        assertThat(cristian.totalDeducciones()).isEqualTo(115_800);
        assertThat(cristian.neto()).isEqualTo(1_454_703);

        Resultado ivan = CalculadoraRecibo.calcular(papel(1860, 60, 180, 1440, 240));
        assertThat(ivan.totalDevengado()).isEqualTo(1_599_894);
        assertThat(ivan.totalDeducciones()).isEqualTo(118_200);
        assertThat(ivan.neto()).isEqualTo(1_481_694);

        Resultado marisella = CalculadoraRecibo.calcular(papel(630, 240, 30, 900, 360));
        assertThat(marisella.totalDevengado()).isEqualTo(1_429_806);
        assertThat(marisella.totalDeducciones()).isEqualTo(104_600);
        assertThat(marisella.neto()).isEqualTo(1_325_206);
    }

    /** Salario minimo 2026, 15 dias, parametros vigentes; los minutos van en el orden de la hoja: RN, HED, HEN, HDF, HFN. */
    private static Entrada papel(int minRN, int minHED, int minHEN, int minHDF, int minHFN) {
        return new Entrada(1_750_905, 15, 249_095, 210, minHED, minHEN, minRN, minHDF, minHFN,
                35, 125, 175, 90, 4, 4, 0, 0);
    }
    
}