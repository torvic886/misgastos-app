package com.misgastos.util;

import static org.assertj.core.api.Assertions.assertThat;

import com.misgastos.util.PeriodoInforme.Periodo;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

/** Anterior · Este mes · Siguiente de Informes, con fechas fijas. */
class PeriodoInformeTest {

    private static final LocalDate HOY = LocalDate.of(2026, 12, 10);

    @Test
    void esteMesYEsteAnio() {
        assertThat(PeriodoInforme.actual(false, HOY)).isEqualTo(p("2026-12-01", "2026-12-31"));
        assertThat(PeriodoInforme.actual(true, HOY)).isEqualTo(p("2026-01-01", "2026-12-31"));
    }

    @Test
    void unMesCompletoPasaAlMesAnteriorOSiguienteCompleto() {
        assertThat(mover("2026-12-01", "2026-12-31", -1)).isEqualTo(p("2026-11-01", "2026-11-30"));
        assertThat(mover("2026-12-01", "2026-12-31", 1)).isEqualTo(p("2027-01-01", "2027-01-31"));
        assertThat(mover("2026-03-01", "2026-03-31", -1)).isEqualTo(p("2026-02-01", "2026-02-28"));
    }

    @Test
    void variosMesesCompletosSaltanEnBloquesDelMismoTamano() {
        assertThat(mover("2026-10-01", "2026-12-31", -1)).isEqualTo(p("2026-07-01", "2026-09-30"));
        assertThat(mover("2026-10-01", "2026-12-31", 1)).isEqualTo(p("2027-01-01", "2027-03-31"));
    }

    @Test
    void unRangoQueEmpiezaElDiaUnoPasaAlMesCompleto() {
        // Mes en curso hasta hoy (como abre la pantalla): Anterior da noviembre completo
        assertThat(mover("2026-12-01", "2026-12-10", -1)).isEqualTo(p("2026-11-01", "2026-11-30"));
        assertThat(mover("2026-11-01", "2026-11-15", 1)).isEqualTo(p("2026-12-01", "2026-12-31"));
    }

    @Test
    void unRangoCualquieraSaltaSuMismoNumeroDeDias() {
        assertThat(mover("2026-12-05", "2026-12-14", -1)).isEqualTo(p("2026-11-25", "2026-12-04"));
        assertThat(mover("2026-11-16", "2026-11-30", 1)).isEqualTo(p("2026-12-01", "2026-12-15"));
    }

    @Test
    void elInformeAnualSeMuevePorAnios() {
        assertThat(PeriodoInforme.mover(d("2026-03-05"), d("2026-08-20"), -1, true, HOY))
                .isEqualTo(p("2025-01-01", "2025-12-31"));
        assertThat(PeriodoInforme.mover(d("2026-01-01"), d("2026-12-31"), 1, true, HOY))
                .isEqualTo(p("2027-01-01", "2027-12-31"));
    }

    @Test
    void sinFechasOInvertidasPartedelMesDeLaFechaQueHaya() {
        assertThat(PeriodoInforme.mover(null, null, -1, false, HOY)).isEqualTo(p("2026-11-01", "2026-11-30"));
        assertThat(PeriodoInforme.mover(d("2026-05-20"), d("2026-05-01"), 1, false, HOY))
                .isEqualTo(p("2026-06-01", "2026-06-30"));
    }

    private static Periodo mover(String inicio, String fin, int direccion) {
        return PeriodoInforme.mover(d(inicio), d(fin), direccion, false, HOY);
    }

    private static Periodo p(String inicio, String fin) {
        return new Periodo(d(inicio), d(fin));
    }

    private static LocalDate d(String texto) {
        return LocalDate.parse(texto);
    }
}
