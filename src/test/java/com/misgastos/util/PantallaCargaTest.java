package com.misgastos.util;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** DEC-084: cada etapa real del arranque marca su paso. */
class PantallaCargaTest {

    @Test
    void cadaEtapaDelArranqueMarcaSuPaso() {
        assertEquals(0, PantallaCarga.pasoDe(0.15));
        assertEquals(0, PantallaCarga.pasoDe(0.30));
        assertEquals(1, PantallaCarga.pasoDe(PantallaCarga.META_DATOS));
        assertEquals(2, PantallaCarga.pasoDe(PantallaCarga.META_SESION));
        assertEquals(2, PantallaCarga.pasoDe(0.95));
    }
}
