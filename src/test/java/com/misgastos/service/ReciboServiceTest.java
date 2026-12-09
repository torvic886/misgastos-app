package com.misgastos.service;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ReciboServiceTest {

    private static final int SMMLV = 1_750_905;
    private static final int AUXILIO = 249_095;

    @Test
    void conSalarioMinimoRecibeAuxilio() {
        assertThat(ReciboService.auxilioMensual(SMMLV, SMMLV, AUXILIO)).isEqualTo(AUXILIO);
    }

    @Test
    void conExactamenteDosSalariosMinimosTodaviaRecibe() {
        assertThat(ReciboService.auxilioMensual(2L * SMMLV, SMMLV, AUXILIO)).isEqualTo(AUXILIO);
    }

    @Test
    void conMasDeDosSalariosMinimosNoRecibe() {
        assertThat(ReciboService.auxilioMensual(2L * SMMLV + 1, SMMLV, AUXILIO)).isZero();
    }
}