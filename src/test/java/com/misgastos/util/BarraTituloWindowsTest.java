package com.misgastos.util;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** Colores que se le piden a Windows para la barra de título (DEC-050). */
class BarraTituloWindowsTest {

    @Test
    void colorrefVaEnOrdenAzulVerdeRojo() {
        assertThat(BarraTituloWindows.colorref(0x11, 0x18, 0x27)).isEqualTo(0x00271811);
        assertThat(BarraTituloWindows.COLOR_BARRA).isEqualTo(0x00271811);   // #111827, el del encabezado
        assertThat(BarraTituloWindows.COLOR_TEXTO).isEqualTo(0x00F0E8E2);   // #e2e8f0
    }

    @Test
    void sinVentanaNoHaceNada() {
        BarraTituloWindows.aplicar(null);
    }
}
