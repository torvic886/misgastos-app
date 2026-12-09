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
    void extrasSonLoQuePasaDeSieteHorasConTopeSemanal() {
        assertThat(HorasQuincenaService.limiteDiarioMin(42 * 60)).isEqualTo(420);
        assertThat(HorasQuincenaService.minutosExtra(450, 420, 5000)).isEqualTo(30);
        assertThat(HorasQuincenaService.minutosExtra(420, 420, 5000)).isZero();
        assertThat(HorasQuincenaService.minutosExtra(510, 420, 5000)).isEqualTo(90);
        assertThat(HorasQuincenaService.minutosExtra(450, 420, 10)).isEqualTo(10);
        assertThat(HorasQuincenaService.minutosExtra(450, 420, 0)).isZero();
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