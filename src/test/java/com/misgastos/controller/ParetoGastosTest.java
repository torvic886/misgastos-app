package com.misgastos.controller;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;
import java.util.stream.LongStream;
import org.junit.jupiter.api.Test;

/** DEC-086: lo que va sumando cada categoría y dónde se llega al 80 %. */
class ParetoGastosTest {

    private static ParetoGastos pareto(int visibles, long... valores) {
        return ParetoGastos.de(LongStream.of(valores).mapToObj(BigDecimal::valueOf).toList(), visibles);
    }

    @Test
    void laLineaVaEnLaCategoriaConLaQueSeLlegaAl80() {
        ParetoGastos p = pareto(5, 320, 220, 140, 140, 110, 40, 30);
        assertThat(p.sumas()).isEqualTo(List.of(32, 54, 68, 82, 93));
        assertThat(p.corte()).isEqualTo(3);
        assertThat(p.conLinea()).isTrue();
        assertThat(p.frase()).isEqualTo("4 de 7 categorías suman el 82 % del gasto");
    }

    @Test
    void siLasVisiblesNoLlegan_noHayLinea() {
        ParetoGastos p = pareto(5, 10, 10, 10, 10, 10, 10, 10, 10, 10, 10);
        assertThat(p.conLinea()).isFalse();
        assertThat(p.frase()).isEqualTo("Las 5 mayores suman el 50 % del gasto");
    }

    @Test
    void siHacenFaltaTodas_noHayLinea() {
        ParetoGastos p = pareto(3, 10, 10, 10);
        assertThat(p.sumas()).isEqualTo(List.of(33, 67, 100));
        assertThat(p.conLinea()).isFalse();
        assertThat(p.frase()).isEqualTo("El gasto está repartido entre las 3 categorías");
    }

    @Test
    void unaSolaCategoriaPuedeBastar() {
        assertThat(pareto(2, 90, 10).frase()).isEqualTo("1 de 2 categorías suma el 90 % del gasto");
        assertThat(pareto(1, 90).frase()).isEqualTo("Todo el gasto está en una categoría");
        assertThat(pareto(1, 90).conLinea()).isFalse();
    }

    @Test
    void elNumeroYLaLineaCoinciden_yNoDice100SiFaltaAlgo() {
        assertThat(pareto(3, 796, 104, 100).corte()).isZero(); // 79,6 % se ve como 80 %
        assertThat(pareto(2, 9990, 9, 1).sumas()).isEqualTo(List.of(99, 99));
    }
}
