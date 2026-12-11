package com.misgastos.service;

import com.misgastos.model.Lectura;
import com.misgastos.model.Maquina;
import com.misgastos.repository.LecturaRepository;
import com.misgastos.repository.MaquinaRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Caracterización de la edición de lecturas (DT-021, fase 1 del plan de calidad). Fija lo que hoy
 * hacen {@code editar} y {@code editarDenominacion} por separado, para que una futura unión en una
 * sola transacción conserve validaciones, copia del periodo 3 y auditoría. No cambia nada del
 * programa. Datos sintéticos en memoria, sin base de datos.
 */
class LecturaServiceEdicionTest {

    private static final LocalDate DIA = LocalDate.of(2026, 3, 1);

    private LecturaRepository repo;
    private AuditoriaService auditoria;
    private LecturaService servicio;

    private Lectura l1;     // periodo 1
    private Lectura l2;     // periodo 3, con su copia
    private Lectura copia;  // copia del periodo 3
    private Lectura l4;     // periodo 1 siguiente

    @BeforeEach
    void preparar() {
        Maquina m = new Maquina();
        m.setId(7L);
        m.setCodigo(101L);
        m.setDenominacion(new BigDecimal("10"));

        l1 = lectura(1L, m, DIA, 1000, 500, 10, 1, Lectura.NORMAL);
        l2 = lectura(2L, m, DIA.plusDays(4), 2000, 900, 20, 3, Lectura.NORMAL);
        copia = lectura(3L, m, DIA.plusDays(4), 2000, 900, 20, 1, Lectura.COPIA);
        l4 = lectura(4L, m, DIA.plusDays(9), 3000, 1500, 30, 1, Lectura.NORMAL);

        repo = mock(LecturaRepository.class);
        for (Lectura l : List.of(l1, l2, copia, l4)) {
            when(repo.findById(l.getId())).thenReturn(Optional.of(l));
        }
        when(repo.findByMaquinaIdAndAnuladaFalseOrderByFechaAscIdAsc(7L))
                .thenAnswer(i -> new ArrayList<>(List.of(l1, l2, copia, l4)));
        when(repo.save(any(Lectura.class))).thenAnswer(i -> i.getArgument(0));

        auditoria = mock(AuditoriaService.class);
        servicio = new LecturaService();
        ReflectionTestUtils.setField(servicio, "lecturaRepository", repo);
        ReflectionTestUtils.setField(servicio, "maquinaRepository", mock(MaquinaRepository.class));
        ReflectionTestUtils.setField(servicio, "auditoriaService", auditoria);
    }

    // ---------- editarDenominacion ----------

    @Test
    void laDenominacionDelPeriodo3PasaASuCopia() {
        servicio.editarDenominacion(2L, new BigDecimal("0.50"));

        assertThat(l2.getDenominacion()).isEqualByComparingTo("0.50");
        assertThat(copia.getDenominacion()).isEqualByComparingTo("0.50");
        assertThat(l1.getDenominacion()).isEqualByComparingTo("10");
        verify(auditoria).registrarCambio(eq("EDITAR_DENOMINACION_LECTURA"), anyString());
    }

    @Test
    void laDenominacionDeOtroPeriodoNoTocaLaSiguiente() {
        servicio.editarDenominacion(1L, new BigDecimal("5"));

        assertThat(l1.getDenominacion()).isEqualByComparingTo("5");
        assertThat(l2.getDenominacion()).isEqualByComparingTo("10");
    }

    @Test
    void denominacionCeroNegativaOVaciaSeRechazaSinGuardar() {
        for (BigDecimal mala : new BigDecimal[] {null, BigDecimal.ZERO, new BigDecimal("-1")}) {
            assertThatThrownBy(() -> servicio.editarDenominacion(2L, mala))
                    .hasMessage("La denominación debe ser mayor que cero");
        }
        verify(repo, never()).save(any());
        verify(auditoria, never()).registrarCambio(anyString(), anyString());
    }

    @Test
    void unaLecturaAnuladaNoCambiaDeDenominacion() {
        l1.setAnulada(true);
        assertThatThrownBy(() -> servicio.editarDenominacion(1L, new BigDecimal("5")))
                .hasMessage("La lectura está anulada y no se puede editar");
        verify(repo, never()).save(any());
    }

    // ---------- editar ----------

    @Test
    void editarElPeriodo3ActualizaTambienSuCopia() {
        servicio.editar(2L, DIA.plusDays(5), 2100L, 950L, 25L);

        assertThat(l2.getContadorIn()).isEqualTo(2100);
        assertThat(copia.getFecha()).isEqualTo(DIA.plusDays(5));
        assertThat(copia.getContadorIn()).isEqualTo(2100);
        assertThat(copia.getContadorOut()).isEqualTo(950);
        assertThat(copia.getContadorPrem()).isEqualTo(25);
        assertThat(copia.isAnulada()).isFalse();
        verify(auditoria).registrarCambio(eq("EDITAR_LECTURA"), anyString());
    }

    @Test
    void pasarDelPeriodo3AOtroAnulaLaCopia() {
        servicio.editar(2L, DIA.plusDays(4), 2000L, 900L, 20L, 2);

        assertThat(l2.getPeriodo()).isEqualTo(2);
        assertThat(copia.isAnulada()).isTrue();
        assertThat(copia.getMotivoAnulacion()).isEqualTo("Copia de la lectura cuyo periodo cambió de 3 a 2");
    }

    @Test
    void unContadorMenorQueElPrevioSeRechazaSinGuardar() {
        assertThatThrownBy(() -> servicio.editar(2L, DIA.plusDays(4), 999L, 900L, 20L))
                .hasMessageStartingWith("Un contador queda menor que el de la lectura previa");
        verify(repo, never()).save(any());
    }

    @Test
    void unaFechaPosteriorALaSiguienteSeRechaza() {
        assertThatThrownBy(() -> servicio.editar(2L, DIA.plusDays(10), 2000L, 900L, 20L))
                .hasMessageStartingWith("La fecha no puede ser posterior a la lectura siguiente");
        verify(repo, never()).save(any());
    }

    @Test
    void periodoFueraDeRangoSeRechaza() {
        assertThatThrownBy(() -> servicio.editar(1L, DIA, 1000L, 500L, 10L, 4))
                .hasMessage("El periodo debe ser 1, 2 o 3");
        verify(repo, never()).save(any());
    }

    private static Lectura lectura(Long id, Maquina m, LocalDate fecha, long in, long out, long prem, int periodo,
            String tipo) {
        Lectura l = new Lectura();
        l.setId(id);
        l.setMaquina(m);
        l.setFecha(fecha);
        l.setContadorIn(in);
        l.setContadorOut(out);
        l.setContadorPrem(prem);
        l.setPeriodo(periodo);
        l.setTipo(tipo);
        l.setDenominacion(m.getDenominacion());
        return l;
    }
}
