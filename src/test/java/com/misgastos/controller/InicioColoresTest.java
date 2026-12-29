package com.misgastos.controller;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** DEC-082: colores de «En qué se gasta». */
class InicioColoresTest {

    @Test
    void cadaCategoriaVisibleTieneUnColorDistinto() {
        Map<Long, Integer> colores = InicioController.coloresPorCategoria(List.of(7L, 1L, 13L, 19L, 2L, 25L));
        assertThat(colores).hasSize(6);
        assertThat(colores.values()).doesNotHaveDuplicates()
                .allMatch(c -> c >= 0 && c < InicioController.COLORES_CATEGORIA);
    }

    @Test
    void cambiarDePuestoNoCambiaElColor() {
        assertThat(InicioController.coloresPorCategoria(List.of(3L, 9L, 4L, 11L, 8L)))
                .isEqualTo(InicioController.coloresPorCategoria(List.of(8L, 4L, 11L, 3L, 9L)));
    }
}
