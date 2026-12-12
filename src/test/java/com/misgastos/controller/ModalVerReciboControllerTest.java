package com.misgastos.controller;

import static org.assertj.core.api.Assertions.assertThat;

import com.misgastos.service.CalculadoraRecibo.Entrada;
import org.junit.jupiter.api.Test;

/** DEC-044: el porcentaje que «Ver recibo» muestra en cada recargo es el que usa CalculadoraRecibo. */
class ModalVerReciboControllerTest {

    /** Parámetros sintéticos: RN 35, HED 125, HEN 175, dominical 75. */
    private final Entrada entrada = new Entrada(1_750_905, 15, 249_095, 210, 0, 0, 0, 0, 0, 35, 125, 175, 75, 4, 4,
            0, 0);

    @Test
    void porcentajesDeCadaRecargo() {
        assertThat(ModalVerReciboController.porcentaje("Horas extras diurnas", entrada)).isEqualTo("125 %");
        assertThat(ModalVerReciboController.porcentaje("Horas extras nocturnas", entrada)).isEqualTo("175 %");
        assertThat(ModalVerReciboController.porcentaje("Recargo nocturno", entrada)).isEqualTo("35 %");
        assertThat(ModalVerReciboController.porcentaje("Dominical o festivo diurno", entrada)).isEqualTo("175 %");
        assertThat(ModalVerReciboController.porcentaje("Dominical o festivo nocturno", entrada)).isEqualTo("210 %");
    }

    @Test
    void sinPorcentajeEnLoQueNoEsRecargo() {
        assertThat(ModalVerReciboController.porcentaje("Salario básico", entrada)).isEmpty();
        assertThat(ModalVerReciboController.porcentaje("Auxilio de transporte", entrada)).isEmpty();
    }
}
