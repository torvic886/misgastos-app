package com.misgastos.controller;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** DEC-078: cuántos eventos se ven completos en un día antes de «+N más». */
class CeldaDiaTest {

    @Test
    void siCabenTodosNoSeReservaLugarParaElResumen() {
        assertThat(CeldaDia.caben(new double[] {18, 18}, 40, 16)).isEqualTo(2);
    }

    @Test
    void siNoCabenDejaLugarParaMas() {
        assertThat(CeldaDia.caben(new double[] {18, 18, 18}, 45, 16)).isEqualTo(1);
        assertThat(CeldaDia.caben(new double[] {18, 18, 18}, 58, 16)).isEqualTo(2);
    }

    @Test
    void elPrimeroSiempreSeVe() {
        assertThat(CeldaDia.caben(new double[] {60, 18}, 40, 16)).isEqualTo(1);
        assertThat(CeldaDia.caben(new double[0], 40, 16)).isZero();
    }
}
