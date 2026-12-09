package com.misgastos.util;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** Formato de pesos de los campos de salario y adicional. */
class CampoPesosTest {

    @Test
    void ponePuntosDeMiles() {
        assertThat(CampoPesos.formatear("100000")).isEqualTo("100.000");
        assertThat(CampoPesos.formatear("1966494")).isEqualTo("1.966.494");
        assertThat(CampoPesos.formatear("950")).isEqualTo("950");
    }

    @Test
    void ignoraLoQueNoEsNumeroYLosCerosALaIzquierda() {
        assertThat(CampoPesos.formatear("$ 1.966.494")).isEqualTo("1.966.494");
        assertThat(CampoPesos.formatear("00100000")).isEqualTo("100.000");
        assertThat(CampoPesos.formatear("0")).isEqualTo("0");
        assertThat(CampoPesos.formatear("")).isEmpty();
    }

    @Test
    void elCursorQuedaDespuesDelMismoDigito() {
        // "100.000": tras el 4.º dígito el cursor va en la posición 5 (después del punto)
        assertThat(CampoPesos.posicionTrasDigitos("100.000", 4)).isEqualTo(5);
        assertThat(CampoPesos.posicionTrasDigitos("100.000", 6)).isEqualTo(7);
        assertThat(CampoPesos.posicionTrasDigitos("100.000", 0)).isZero();
    }
}
