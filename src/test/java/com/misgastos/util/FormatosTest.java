package com.misgastos.util;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Los formatos comunes escriben y leen igual que los patrones que reemplazan, con cualquier idioma
 * del equipo. Fechas sintéticas.
 */
class FormatosTest {

    private static final LocalDateTime MOMENTO = LocalDateTime.of(2026, 3, 5, 7, 9);

    @Test
    void escribenIgualQueLosPatronesDeAntes() {
        assertThat(MOMENTO.toLocalDate().format(Formatos.FECHA)).isEqualTo("05/03/2026");
        assertThat(MOMENTO.toLocalTime().format(Formatos.HORA)).isEqualTo("07:09");
        assertThat(MOMENTO.format(Formatos.FECHA_HORA)).isEqualTo("05/03/2026 07:09");

        assertThat(MOMENTO.format(Formatos.FECHA)).isEqualTo(MOMENTO.format(DateTimeFormatter.ofPattern("dd/MM/yyyy")));
        assertThat(MOMENTO.format(Formatos.HORA)).isEqualTo(MOMENTO.format(DateTimeFormatter.ofPattern("HH:mm")));
    }

    @Test
    void leenFechaYHora() {
        assertThat(LocalDate.parse("31/12/2026", Formatos.FECHA)).isEqualTo(LocalDate.of(2026, 12, 31));
        assertThat(LocalTime.parse("23:59", Formatos.HORA)).isEqualTo(LocalTime.of(23, 59));
        assertThat(LocalDateTime.parse("01/01/2027 00:00", Formatos.FECHA_HORA))
                .isEqualTo(LocalDateTime.of(2027, 1, 1, 0, 0));
    }

    @Test
    void noDependenDelIdiomaDelEquipo() {
        Locale anterior = Locale.getDefault();
        try {
            for (String idioma : new String[] {"es-CO", "en-US", "ar-SA", "hi-IN"}) {
                Locale.setDefault(Locale.forLanguageTag(idioma));
                assertThat(MOMENTO.format(Formatos.FECHA_HORA)).as(idioma).isEqualTo("05/03/2026 07:09");
            }
        } finally {
            Locale.setDefault(anterior);
        }
    }
}
