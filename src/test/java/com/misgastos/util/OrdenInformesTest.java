package com.misgastos.util;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

/** DEC-115: orden guardado frente a informes nuevos, retirados o repetidos. Sin tocar las preferencias. */
class OrdenInformesTest {

    private static final List<String> ORIGINALES = List.of("📊 General", "📦 Producto", "📅 Anual");

    @Test
    void sinNadaGuardadoQuedaElOriginal() {
        assertThat(OrdenInformes.aplicar(ORIGINALES, List.of())).isEqualTo(ORIGINALES);
    }

    @Test
    void respetaElOrdenGuardado() {
        assertThat(OrdenInformes.aplicar(ORIGINALES, List.of("Anual", "General", "Producto")))
            .containsExactly("📅 Anual", "📊 General", "📦 Producto");
    }

    @Test
    void elNuevoVaAlFinalYElRetiradoORepetidoSeIgnora() {
        assertThat(OrdenInformes.aplicar(ORIGINALES, List.of("Producto", "Ya no existe", "Producto", "General")))
            .containsExactly("📦 Producto", "📊 General", "📅 Anual");
    }
}
