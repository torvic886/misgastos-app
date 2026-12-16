package com.misgastos.service;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Estadística propia del módulo BI (DEC-052) contra valores de referencia publicados. */
class EstadisticaBiTest {

    // Cuarteto de Anscombe, conjunto I: r = 0,81642 y p = 0,00217 (n = 11)
    private static final double[] X = { 10, 8, 13, 9, 11, 14, 6, 4, 12, 7, 5 };
    private static final double[] Y = { 8.04, 6.95, 7.58, 8.81, 8.33, 9.96, 7.24, 4.26, 10.84, 4.82, 5.68 };

    @Test
    void pearsonYValorPDelCuartetoDeAnscombe() {
        double r = EstadisticaBi.pearson(X, Y);
        assertEquals(0.816421, r, 1e-6);
        assertEquals(0.002170, EstadisticaBi.valorP(r, X.length), 1e-5);
    }

    @Test
    void spearmanConEmpatesUsaElRangoPromedio() {
        double[] x = { 1, 2, 3, 4, 5 };
        double[] y = { 5, 6, 7, 8, 7 };
        assertArrayEquals(new double[] { 1, 2, 3.5, 5, 3.5 }, EstadisticaBi.rangos(y), 1e-12);
        assertEquals(8 / Math.sqrt(95), EstadisticaBi.spearman(x, y), 1e-12);
        // Relación monótona no lineal: Spearman 1, Pearson menor
        double[] cubo = { 1, 8, 27, 64, 125 };
        assertEquals(1.0, EstadisticaBi.spearman(x, cubo), 1e-12);
        assertTrue(EstadisticaBi.pearson(x, cubo) < 1);
    }

    @Test
    void distribucionTYBetaIncompleta() {
        assertEquals(0.6875, EstadisticaBi.betaIncompletaRegularizada(0.5, 2, 3), 1e-12);
        assertEquals(0.05, EstadisticaBi.pDosColasT(2.228139, 10), 1e-6);
        assertEquals(0.01, EstadisticaBi.pDosColasT(2.763262, 28), 1e-6);
        assertEquals(1.0, EstadisticaBi.pDosColasT(0, 5), 1e-12);
        assertEquals(Math.log(24), EstadisticaBi.lnGamma(5), 1e-10);
        assertEquals(Math.log(Math.sqrt(Math.PI)), EstadisticaBi.lnGamma(0.5), 1e-10);
    }

    @Test
    void sinVariacionNoHayCorrelacion() {
        double[] x = { 1, 2, 3, 4 };
        double[] fijo = { 7, 7, 7, 7 };
        assertTrue(Double.isNaN(EstadisticaBi.pearson(x, fijo)));
        assertTrue(Double.isNaN(EstadisticaBi.valorP(Double.NaN, 20)));
        assertTrue(Double.isNaN(EstadisticaBi.valorP(0.5, 2)));
        assertEquals(0, EstadisticaBi.valorP(1, 12), 0);
    }

    @Test
    void medianaDesviacionRobustaYRecta() {
        assertEquals(3, EstadisticaBi.mediana(new double[] { 5, 1, 3 }), 0);
        assertEquals(2.5, EstadisticaBi.mediana(new double[] { 4, 1, 3, 2 }), 0);
        // Un valor extremo no mueve la desviación robusta: |dif| = 2,1,0,1,97 → mediana 1
        assertEquals(1.4826, EstadisticaBi.desviacionRobusta(new double[] { 1, 2, 3, 4, 100 }), 1e-12);
        double[] ab = EstadisticaBi.recta(new double[] { 0, 1, 2, 3 }, new double[] { 2, 5, 8, 11 });
        assertEquals(2, ab[0], 1e-12);
        assertEquals(3, ab[1], 1e-12);
        assertEquals("débil", EstadisticaBi.fuerza(-0.2));
        assertEquals("moderada", EstadisticaBi.fuerza(0.45));
        assertEquals("fuerte", EstadisticaBi.fuerza(-0.8));
    }
}
