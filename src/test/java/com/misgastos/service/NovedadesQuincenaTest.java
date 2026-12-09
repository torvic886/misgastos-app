package com.misgastos.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.misgastos.model.Empleado;
import com.misgastos.model.Novedad;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class NovedadesQuincenaTest {

    private static final LocalDate DESDE = LocalDate.of(2026, 11, 1);
    private static final LocalDate HASTA = LocalDate.of(2026, 11, 15);

    private static Novedad nov(long empId, String tipo, int diaDesde, int diaHasta) {
        Empleado e = new Empleado();
        e.setId(empId);
        Novedad n = new Novedad();
        n.setEmpleado(e);
        n.setTipo(tipo);
        n.setFechaDesde(LocalDate.of(2026, 11, diaDesde));
        n.setFechaHasta(LocalDate.of(2026, 11, diaHasta));
        return n;
    }

    @Test
    void incapacidadDescuentaDiasYSeEscribe() {
        Map<Long, NovedadesQuincena.Resumen> r = NovedadesQuincena.resumir(List.of(nov(1, "INCAPACIDAD", 5, 7)),
                DESDE, HASTA);

        assertThat(r.get(1L).diasDescontados()).isEqualTo(3);
        assertThat(r.get(1L).observaciones()).isEqualTo("Incapacidad 3 días (5 al 7/11)");
    }

    @Test
    void recortaLaNovedadALaQuincena() {
        Map<Long, NovedadesQuincena.Resumen> r = NovedadesQuincena.resumir(List.of(nov(1, "VACACIONES", 12, 20)),
                DESDE, HASTA);

        assertThat(r.get(1L).diasDescontados()).isEqualTo(4);
        assertThat(r.get(1L).observaciones()).isEqualTo("Vacaciones 4 días (12 al 15/11)");
    }

    @Test
    void cambioDeTurnoYNotaNoDescuentan() {
        Map<Long, NovedadesQuincena.Resumen> r = NovedadesQuincena
                .resumir(List.of(nov(1, "CAMBIO_TURNO", 5, 5), nov(1, "NOTA", 6, 6)), DESDE, HASTA);

        assertThat(r).isEmpty();
    }

    @Test
    void diasSolapadosNoSeCuentanDosVeces() {
        Map<Long, NovedadesQuincena.Resumen> r = NovedadesQuincena
                .resumir(List.of(nov(1, "INCAPACIDAD", 5, 7), nov(1, "PERMISO", 7, 8)), DESDE, HASTA);

        assertThat(r.get(1L).diasDescontados()).isEqualTo(4);
        assertThat(r.get(1L).observaciones()).contains("Incapacidad 3 días").contains("Permiso 2 días");
    }
}