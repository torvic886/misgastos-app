package com.misgastos.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.misgastos.service.GeometriaPlano.Vertice;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Geometría del plano (DEC-053): formas libres L, U, C y diagonales; lados que se cruzan. */
class GeometriaPlanoTest {

    private static final List<Vertice> L = GeometriaPlano.puntos(0, 0, 100, 0, 100, 40, 40, 40, 40, 100, 0, 100);
    private static final List<Vertice> U = GeometriaPlano.puntos(0, 0, 30, 0, 30, 70, 70, 70, 70, 0, 100, 0, 100,
            100, 0, 100);
    private static final List<Vertice> C = GeometriaPlano.puntos(0, 0, 100, 0, 100, 30, 30, 30, 30, 70, 100, 70,
            100, 100, 0, 100);
    private static final List<Vertice> MONO = GeometriaPlano.puntos(0, 0, 100, 100, 100, 0, 0, 100);

    @Test
    void textoIdaYVuelta() {
        List<Vertice> p = GeometriaPlano.puntos(10, 20.5, 30.25, 40, 0, 7);
        String t = GeometriaPlano.aTexto(p);
        assertEquals("10,20.5;30.3,40;0,7", t);
        assertEquals(GeometriaPlano.puntos(10, 20.5, 30.3, 40, 0, 7), GeometriaPlano.desdeTexto(t));
        assertTrue(GeometriaPlano.desdeTexto("").isEmpty());
        assertThrows(IllegalArgumentException.class, () -> GeometriaPlano.desdeTexto("1,2;3"));
    }

    @Test
    void formasConcavasSonValidasYElMonoNo() {
        assertNull(GeometriaPlano.problema(L));
        assertNull(GeometriaPlano.problema(U));
        assertNull(GeometriaPlano.problema(C));
        assertNull(GeometriaPlano.problema(GeometriaPlano.puntos(800, 46, 960, 214, 960, 274, 800, 106)));
        assertEquals("Los lados de la forma se cruzan", GeometriaPlano.problema(MONO));
        assertEquals("Una forma necesita al menos 3 puntos", GeometriaPlano.problema(GeometriaPlano.puntos(0, 0, 5, 5)));
        assertEquals("La forma no tiene área", GeometriaPlano.problema(GeometriaPlano.puntos(0, 0, 5, 5, 10, 10)));
        assertEquals("La forma se sale del plano",
                GeometriaPlano.problema(GeometriaPlano.puntos(990, 0, 1010, 0, 1000, 20)));
        // Un vértice que toca otro lado también cuenta como cruce
        assertTrue(GeometriaPlano.seCruza(GeometriaPlano.puntos(0, 0, 100, 0, 100, 100, 50, 0, 0, 100)));
    }

    @Test
    void puntoDentroDeFormasConcavas() {
        assertTrue(GeometriaPlano.contiene(L, 20, 80));
        assertFalse(GeometriaPlano.contiene(L, 80, 80), "el hueco de la L");
        assertTrue(GeometriaPlano.contiene(U, 15, 50));
        assertFalse(GeometriaPlano.contiene(U, 50, 30), "dentro de la U abierta");
        assertTrue(GeometriaPlano.contiene(C, 15, 50));
        assertFalse(GeometriaPlano.contiene(C, 60, 50), "la boca de la C");
    }

    @Test
    void areaCentroYCirculo() {
        assertEquals(6400, Math.abs(GeometriaPlano.areaConSigno(L)), 1e-9);
        Vertice c = GeometriaPlano.centro(GeometriaPlano.rectangulo(0, 0, 10, 20));
        assertEquals(5, c.x(), 1e-9);
        assertEquals(10, c.y(), 1e-9);
        List<Vertice> ruleta = GeometriaPlano.circulo(150, 560, 55, 24);
        assertEquals(24, ruleta.size());
        assertNull(GeometriaPlano.problema(ruleta));
        assertTrue(GeometriaPlano.contiene(ruleta, 150, 560));
    }
}
