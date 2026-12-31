package com.misgastos.util;

import static org.assertj.core.api.Assertions.assertThat;

import com.misgastos.util.TextoSospechoso.Sugerencia;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** DEC-117: qué textos se señalan para revisar y a cuál se parecen. */
class TextoSospechosoTest {

    private static Map<String, Sugerencia> revisar(Map<String, Long> usos) {
        return TextoSospechoso.revisar(List.copyOf(usos.entrySet()), Map.Entry::getKey, Map.Entry::getValue);
    }

    @Test
    void senalaElMenosUsadoYDiceACualSeParece() {
        Map<String, Sugerencia> r = revisar(Map.of("arrendo", 1L, "Arriendo", 2L, "Café", 9L, "cafe", 5L));
        assertThat(r).containsOnlyKeys("arrendo", "cafe");
        assertThat(r.get("arrendo").etiqueta()).isEqualTo("Parecido a «Arriendo»");
        assertThat(r.get("cafe").parecido()).isEqualTo("Café");
    }

    @Test
    void enEmpateSoloSenalaUno() {
        assertThat(revisar(Map.of("Bingos", 3L, "bingos", 3L))).containsOnlyKeys("bingos");
    }

    @Test
    void espaciosDeMasYSoloNumeros() {
        Map<String, Sugerencia> r = revisar(Map.of("Agua ", 1L, "1000000001", 1L, "Aseo", 4L));
        assertThat(r.get("Agua ").etiqueta()).isEqualTo("Espacios de más");
        assertThat(r.get("1000000001").etiqueta()).isEqualTo("Solo números");
        assertThat(r).doesNotContainKey("Aseo");
    }

    @Test
    void noSenalaPalabrasCortasNiNumerosDistintos() {
        assertThat(revisar(Map.of("casa", 1L, "caja", 2L, "Ruleta 1", 1L, "Ruleta 2", 5L, "Arreglos", 3L,
            "Arreglos filtro", 1L))).isEmpty();
    }
}
