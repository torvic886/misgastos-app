package com.misgastos.service;

import com.misgastos.model.ClaveParametro;
import com.misgastos.model.ParametroNomina;
import com.misgastos.repository.ParametroNominaRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** Pruebas con mocks y datos en memoria: no tocan misgastos.db. */
@ExtendWith(MockitoExtension.class)
class ParametroNominaServiceTest {

    private static final LocalDate DESDE = LocalDate.of(2026, 7, 1);

    @Mock
    private ParametroNominaRepository repo;

    @Mock
    private AuditoriaService auditoria;

    @InjectMocks
    private ParametroNominaService service;

    private ParametroNomina fila(Long id, ClaveParametro clave, int valor, LocalDate desde, String nota) {
        ParametroNomina p = new ParametroNomina();
        p.setId(id);
        p.setClave(clave.name());
        p.setValor(valor);
        p.setFechaDesde(desde);
        p.setNota(nota);
        return p;
    }

    @Test
    void crear_guardaYAudita() {
        when(repo.save(any(ParametroNomina.class))).thenAnswer(i -> i.getArgument(0));

        ParametroNomina r = service.crear(ClaveParametro.RECARGO_NOCTURNO, 35, DESDE, "  Ley   2466  ");

        assertThat(r.getClave()).isEqualTo("RECARGO_NOCTURNO");
        assertThat(r.getValor()).isEqualTo(35);
        assertThat(r.getFechaDesde()).isEqualTo(DESDE);
        assertThat(r.getNota()).isEqualTo("Ley 2466");
        verify(auditoria).registrarCambio(eq("CREAR_PARAMETRO_NOMINA"), anyString());
    }

    @Test
    void crear_valorFueraDeRango() {
        assertThatThrownBy(() -> service.crear(ClaveParametro.RECARGO_NOCTURNO, 301, DESDE, null))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("entre 0 y 300");
        verify(repo, never()).save(any());
        verifyNoInteractions(auditoria);
    }

    @Test
    void crear_horaFueraDeRango() {
        assertThatThrownBy(() -> service.crear(ClaveParametro.INICIO_JORNADA_NOCTURNA, 24, DESDE, null))
                .hasMessageContaining("entre 0 y 23");
        verify(repo, never()).save(any());
    }

    @Test
    void crear_jornadaSemanalCero() {
        assertThatThrownBy(() -> service.crear(ClaveParametro.JORNADA_SEMANAL_HORAS, 0, DESDE, null))
                .hasMessageContaining("entre 1 y 60");
        verify(repo, never()).save(any());
    }

    @Test
    void crear_sinDatosObligatorios() {
        assertThatThrownBy(() -> service.crear(null, 35, DESDE, null))
                .hasMessageContaining("La clave es obligatoria");
        assertThatThrownBy(() -> service.crear(ClaveParametro.EXTRA_DIURNA, null, DESDE, null))
                .hasMessageContaining("El valor es obligatorio");
        assertThatThrownBy(() -> service.crear(ClaveParametro.EXTRA_DIURNA, 25, null, null))
                .hasMessageContaining("La fecha de vigencia es obligatoria");
        verify(repo, never()).save(any());
    }

    @Test
    void crear_notaMuyLarga() {
        String larga = "x".repeat(201);
        assertThatThrownBy(() -> service.crear(ClaveParametro.EXTRA_DIURNA, 25, DESDE, larga))
                .hasMessageContaining("200");
        verify(repo, never()).save(any());
    }

    @Test
    void crear_duplicado() {
        when(repo.existsByClaveAndFechaDesde("EXTRA_DIURNA", DESDE)).thenReturn(true);

        assertThatThrownBy(() -> service.crear(ClaveParametro.EXTRA_DIURNA, 25, DESDE, null))
                .hasMessageContaining("Ya hay un valor");
        verify(repo, never()).save(any());
        verifyNoInteractions(auditoria);
    }

    @Test
    void actualizar_sinCambios_noGuarda() {
        ParametroNomina p = fila(1L, ClaveParametro.RECARGO_NOCTURNO, 35, DESDE, "n");
        when(repo.findById(1L)).thenReturn(Optional.of(p));

        service.actualizar(1L, 35, DESDE, "n");

        verify(repo, never()).save(any());
        verifyNoInteractions(auditoria);
    }

    @Test
    void actualizar_cambiaValor_yAudita() {
        ParametroNomina p = fila(1L, ClaveParametro.RECARGO_NOCTURNO, 35, DESDE, null);
        when(repo.findById(1L)).thenReturn(Optional.of(p));
        when(repo.save(any(ParametroNomina.class))).thenAnswer(i -> i.getArgument(0));

        ParametroNomina r = service.actualizar(1L, 40, DESDE, null);

        assertThat(r.getValor()).isEqualTo(40);
        assertThat(r.getClave()).isEqualTo("RECARGO_NOCTURNO");
        verify(auditoria).registrarCambio(eq("EDITAR_PARAMETRO_NOMINA"), anyString());
    }

    @Test
    void actualizar_fechaYaOcupada() {
        LocalDate otra = LocalDate.of(2027, 7, 1);
        ParametroNomina p = fila(1L, ClaveParametro.RECARGO_NOCTURNO, 35, DESDE, null);
        when(repo.findById(1L)).thenReturn(Optional.of(p));
        when(repo.existsByClaveAndFechaDesde("RECARGO_NOCTURNO", otra)).thenReturn(true);

        assertThatThrownBy(() -> service.actualizar(1L, 35, otra, null))
                .hasMessageContaining("Ya hay un valor");
        verify(repo, never()).save(any());
    }

    @Test
    void actualizar_noExiste() {
        when(repo.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.actualizar(99L, 35, DESDE, null))
                .hasMessageContaining("no encontrado");
    }

    @Test
    void eliminar_borraYAudita() {
        ParametroNomina p = fila(1L, ClaveParametro.EXTRA_NOCTURNA, 75, DESDE, null);
        when(repo.findById(1L)).thenReturn(Optional.of(p));

        service.eliminar(1L);

        verify(repo).delete(p);
        verify(auditoria).registrarCambio(eq("ELIMINAR_PARAMETRO_NOMINA"), anyString());
    }

    @Test
    void valorVigente_devuelveElValor() {
        LocalDate dia = LocalDate.of(2026, 11, 5);
        when(repo.findFirstByClaveAndFechaDesdeLessThanEqualOrderByFechaDesdeDesc("RECARGO_DOMINICAL_FESTIVO", dia))
                .thenReturn(Optional.of(fila(1L, ClaveParametro.RECARGO_DOMINICAL_FESTIVO, 90, DESDE, null)));

        assertThat(service.valorVigente(ClaveParametro.RECARGO_DOMINICAL_FESTIVO, dia)).isEqualTo(90);
    }

    @Test
    void valorVigente_sinFilaVigente_seDetiene() {
        LocalDate dia = LocalDate.of(2026, 11, 5);
        when(repo.findFirstByClaveAndFechaDesdeLessThanEqualOrderByFechaDesdeDesc("RECARGO_NOCTURNO", dia))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.valorVigente(ClaveParametro.RECARGO_NOCTURNO, dia))
                .hasMessageContaining("Falta el parámetro")
                .hasMessageContaining("Recargo nocturno");
    }

    @Test
    void valorVigente_sinFecha() {
        assertThatThrownBy(() -> service.valorVigente(ClaveParametro.RECARGO_NOCTURNO, null))
                .hasMessageContaining("fecha");
        verifyNoInteractions(repo);
    }
}