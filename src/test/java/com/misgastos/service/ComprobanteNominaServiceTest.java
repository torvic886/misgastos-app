package com.misgastos.service;

import com.misgastos.model.ComprobanteNomina;
import com.misgastos.model.Empleado;
import com.misgastos.model.ExportacionRecibo;
import com.misgastos.repository.ComprobanteNominaRepository;
import com.misgastos.repository.ExportacionReciboRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.YearMonth;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Pruebas del consecutivo y del historial de comprobantes. Todo con mocks: no usa la base real. */
class ComprobanteNominaServiceTest {

    private ComprobanteNominaRepository comprobantes;
    private ExportacionReciboRepository exportaciones;
    private AuditoriaService auditoria;
    private ComprobanteNominaService servicio;

    @BeforeEach
    void preparar() {
        comprobantes = mock(ComprobanteNominaRepository.class);
        exportaciones = mock(ExportacionReciboRepository.class);
        auditoria = mock(AuditoriaService.class);
        servicio = new ComprobanteNominaService(comprobantes, exportaciones, auditoria);
        when(comprobantes.save(any(ComprobanteNomina.class))).thenAnswer(i -> i.getArgument(0));
    }

    private static Empleado empleado(Long id) {
        Empleado e = new Empleado();
        e.setId(id);
        e.setNombre("Empleado " + id);
        return e;
    }

    private static ComprobanteNomina comprobante(Long id, int anio, int consecutivo) {
        ComprobanteNomina c = new ComprobanteNomina();
        c.setId(id);
        c.setAnio(anio);
        c.setMes(12);
        c.setQuincena(1);
        c.setConsecutivo(consecutivo);
        return c;
    }

    @Test
    void elPrimerComprobanteDelAnioEsElUno() {
        when(comprobantes.findByEmpleadoIdAndAnioAndMesAndQuincena(5L, 2026, 12, 1)).thenReturn(Optional.empty());
        when(comprobantes.maxConsecutivo(2026)).thenReturn(0);

        ComprobanteNomina c = servicio.obtenerOCrear(empleado(5L), YearMonth.of(2026, 12), 1);

        assertThat(c.getConsecutivo()).isEqualTo(1);
        assertThat(c.getNumero()).isEqualTo("NOM-2026-00001");
        assertThat(c.getAnio()).isEqualTo(2026);
        assertThat(c.getMes()).isEqualTo(12);
        assertThat(c.getQuincena()).isEqualTo(1);
    }

    @Test
    void elSiguienteComprobanteSumaUnoAlMayorDelAnio() {
        when(comprobantes.findByEmpleadoIdAndAnioAndMesAndQuincena(6L, 2026, 12, 2)).thenReturn(Optional.empty());
        when(comprobantes.maxConsecutivo(2026)).thenReturn(7);

        ComprobanteNomina c = servicio.obtenerOCrear(empleado(6L), YearMonth.of(2026, 12), 2);

        assertThat(c.getConsecutivo()).isEqualTo(8);
        assertThat(c.getNumero()).isEqualTo("NOM-2026-00008");
        assertThat(c.getQuincena()).isEqualTo(2);
    }

    @Test
    void siYaExisteSeReutilizaSinCrearOtro() {
        ComprobanteNomina previo = comprobante(9L, 2026, 3);
        when(comprobantes.findByEmpleadoIdAndAnioAndMesAndQuincena(5L, 2026, 12, 1))
                .thenReturn(Optional.of(previo));

        ComprobanteNomina c = servicio.obtenerOCrear(empleado(5L), YearMonth.of(2026, 12), 1);

        assertThat(c).isSameAs(previo);
        verify(comprobantes, never()).save(any(ComprobanteNomina.class));
        verify(comprobantes, never()).maxConsecutivo(any());
    }

    @Test
    void laQuincenaDebeSerUnoODos() {
        assertThatThrownBy(() -> servicio.obtenerOCrear(empleado(5L), YearMonth.of(2026, 12), 3))
                .isInstanceOf(RuntimeException.class).hasMessageContaining("quincena");
        verify(comprobantes, never()).save(any(ComprobanteNomina.class));
    }

    @Test
    void elEmpleadoEsObligatorio() {
        assertThatThrownBy(() -> servicio.obtenerOCrear(null, YearMonth.of(2026, 12), 1))
                .isInstanceOf(RuntimeException.class).hasMessageContaining("empleado");
    }

    @Test
    void registrarExportacionGuardaUnaFilaPorComprobanteYAuditaUnaVez() {
        List<ComprobanteNomina> lista = List.of(comprobante(1L, 2026, 1), comprobante(2L, 2026, 2));

        int n = servicio.registrarExportacion(lista, 4L, "C:\\recibos");

        assertThat(n).isEqualTo(2);
        ArgumentCaptor<ExportacionRecibo> captura = ArgumentCaptor.forClass(ExportacionRecibo.class);
        verify(exportaciones, times(2)).save(captura.capture());
        assertThat(captura.getAllValues()).allSatisfy(e -> {
            assertThat(e.getUsuarioId()).isEqualTo(4L);
            assertThat(e.getCarpeta()).isEqualTo("C:\\recibos");
        });
        verify(auditoria, times(1)).registrarCambio(eq("EXPORTAR_RECIBOS"), contains("NOM-2026-00001"));
    }

    @Test
    void laCarpetaMuyLargaSeRecortaA300() {
        String larga = "x".repeat(400);

        servicio.registrarExportacion(List.of(comprobante(1L, 2026, 1)), 4L, larga);

        ArgumentCaptor<ExportacionRecibo> captura = ArgumentCaptor.forClass(ExportacionRecibo.class);
        verify(exportaciones).save(captura.capture());
        assertThat(captura.getValue().getCarpeta()).hasSize(300);
    }

    @Test
    void registrarExportacionSinRecibosFalla() {
        assertThatThrownBy(() -> servicio.registrarExportacion(List.of(), 4L, "C:\\recibos"))
                .isInstanceOf(RuntimeException.class).hasMessageContaining("No hay recibos");
        verify(exportaciones, never()).save(any(ExportacionRecibo.class));
    }

    @Test
    void registrarExportacionSinUsuarioFalla() {
        assertThatThrownBy(() -> servicio.registrarExportacion(List.of(comprobante(1L, 2026, 1)), null, "C:\\recibos"))
                .isInstanceOf(RuntimeException.class).hasMessageContaining("usuario");
        verify(exportaciones, never()).save(any(ExportacionRecibo.class));
    }

    @Test
    void elHistorialPideLasExportacionesDeEseComprobante() {
        ExportacionRecibo e = new ExportacionRecibo();
        when(exportaciones.findByComprobanteIdOrderByExportadoEnDesc(9L)).thenReturn(List.of(e));

        List<ExportacionRecibo> historial = servicio.historial(comprobante(9L, 2026, 3));

        assertThat(historial).containsExactly(e);
    }
}