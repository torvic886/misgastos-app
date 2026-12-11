package com.misgastos.controller;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** Periodo Desde–Hasta del historial de gastos (DEC-037). Fechas sintéticas. */
class ListaGastosPeriodoTest {

    private static final LocalDate DIA_1 = LocalDate.of(2026, 12, 1);
    private static final LocalDate DIA_10 = LocalDate.of(2026, 12, 10);

    @Test
    void unPeriodoNormalEsValido() {
        assertNull(ListaGastosController.errorPeriodo(DIA_1, DIA_10));
    }

    @Test
    void unSoloDiaEsValido() {
        assertNull(ListaGastosController.errorPeriodo(DIA_10, DIA_10));
    }

    @Test
    void faltaUnaFecha() {
        assertEquals("Por favor seleccione ambas fechas", ListaGastosController.errorPeriodo(null, DIA_10));
        assertEquals("Por favor seleccione ambas fechas", ListaGastosController.errorPeriodo(DIA_1, null));
    }

    @Test
    void desdeDespuesDeHastaNoEsValido() {
        assertEquals("La fecha de inicio debe ser anterior a la fecha fin",
                ListaGastosController.errorPeriodo(DIA_10, DIA_1));
    }
}
