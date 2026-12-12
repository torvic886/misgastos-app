package com.misgastos.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.misgastos.service.HorasQuincenaService.ClaseHora;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class HorasExtraReglaTest {

    @Test
    void topeSemanalSegunLaFecha() {
        assertThat(HorasQuincenaService.limiteSemanalMin(LocalDate.of(2026, 11, 2))).isEqualTo(42 * 60);
        assertThat(HorasQuincenaService.limiteSemanalMin(LocalDate.of(2026, 7, 14))).isEqualTo(44 * 60);
        assertThat(HorasQuincenaService.limiteSemanalMin(LocalDate.of(2025, 1, 1))).isEqualTo(46 * 60);
    }

    @Test
    void extrasSonLoQuePasaDeSieteHorasEnCadaTurno() {
        assertThat(HorasQuincenaService.limiteDiarioMin(42 * 60)).isEqualTo(420);
        assertThat(HorasQuincenaService.minutosExtra(450, 420)).isEqualTo(30);  // T1 o T2: 7,5 h
        assertThat(HorasQuincenaService.minutosExtra(420, 420)).isZero();       // medio turno: 7 h
        assertThat(HorasQuincenaService.minutosExtra(510, 420)).isEqualTo(90);  // sábado T1: 8,5 h
        assertThat(HorasQuincenaService.minutosExtra(300, 420)).isZero();
    }

    @Test
    void claseDeLaHora() {
        assertThat(ClaseHora.de(false, false, true)).isEqualTo(ClaseHora.HED);
        assertThat(ClaseHora.de(false, true, true)).isEqualTo(ClaseHora.HEN);
        assertThat(ClaseHora.de(true, false, true)).isEqualTo(ClaseHora.HDF);
        assertThat(ClaseHora.de(true, true, true)).isEqualTo(ClaseHora.HFN);
        assertThat(ClaseHora.de(false, true)).isEqualTo(ClaseHora.RN);
    }
}