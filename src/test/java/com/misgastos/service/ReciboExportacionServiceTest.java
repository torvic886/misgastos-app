package com.misgastos.service;

import com.misgastos.model.ComprobanteNomina;
import com.misgastos.model.Empleado;
import com.misgastos.service.ReciboExportacionService.Periodo;
import com.misgastos.service.ReciboExportacionService.ReciboExportable;
import com.misgastos.service.ReciboService.Recibo;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import org.mockito.ArgumentMatchers;

/** Pruebas de los periodos y de los datos de los recibos a exportar. Todo con mocks: no usa la base real. */
class ReciboExportacionServiceTest {

    private static final YearMonth DIC = YearMonth.of(2026, 12);

    private ReciboService reciboService;
    private ComprobanteNominaService comprobanteService;
    private ReciboExportacionService servicio;

    @BeforeEach
    void preparar() {
        reciboService = mock(ReciboService.class);
        comprobanteService = mock(ComprobanteNominaService.class);
        servicio = new ReciboExportacionService(reciboService, comprobanteService);
    }

    private static Empleado empleado(Long id, String nombre) {
        Empleado e = new Empleado();
        e.setId(id);
        e.setNombre(nombre);
        return e;
    }

    private static Recibo recibo(Empleado e) {
        return new Recibo(e, 15, null, null);
    }

    private static ComprobanteNomina comprobante(int anio, int consecutivo) {
        ComprobanteNomina c = new ComprobanteNomina();
        c.setAnio(anio);
        c.setConsecutivo(consecutivo);
        return c;
    }

    // ---------- Periodos ----------

    @Test
    void unaQuincenaDaUnSoloPeriodo() {
        assertThat(servicio.periodos(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 15)))
                .containsExactly(new Periodo(DIC, 1));
        assertThat(servicio.periodos(LocalDate.of(2026, 12, 16), LocalDate.of(2026, 12, 31)))
                .containsExactly(new Periodo(DIC, 2));
    }

    @Test
    void unMesCompletoDaLasDosQuincenas() {
        assertThat(servicio.periodos(DIC.atDay(1), DIC.atEndOfMonth()))
                .containsExactly(new Periodo(DIC, 1), new Periodo(DIC, 2));
    }

    @Test
    void unRangoQueTocaDosQuincenasLasIncluyeAmbas() {
        assertThat(servicio.periodos(LocalDate.of(2026, 12, 10), LocalDate.of(2026, 12, 20)))
                .containsExactly(new Periodo(DIC, 1), new Periodo(DIC, 2));
    }

    @Test
    void unRangoQueCruzaDeMesYAnio() {
        assertThat(servicio.periodos(LocalDate.of(2026, 12, 28), LocalDate.of(2027, 1, 3)))
                .containsExactly(new Periodo(DIC, 2), new Periodo(YearMonth.of(2027, 1), 1));
    }

    @Test
    void unSoloDiaTocaSuQuincena() {
        assertThat(servicio.periodos(LocalDate.of(2026, 12, 15), LocalDate.of(2026, 12, 15)))
                .containsExactly(new Periodo(DIC, 1));
        assertThat(servicio.periodos(LocalDate.of(2026, 12, 16), LocalDate.of(2026, 12, 16)))
                .containsExactly(new Periodo(DIC, 2));
    }

    @Test
    void laFechaFinalNoPuedeSerAnteriorALaInicial() {
        assertThatThrownBy(() -> servicio.periodos(LocalDate.of(2026, 12, 20), LocalDate.of(2026, 12, 10)))
                .isInstanceOf(RuntimeException.class).hasMessageContaining("anterior");
    }

    @Test
    void lasFechasSonObligatorias() {
        assertThatThrownBy(() -> servicio.periodos(null, LocalDate.of(2026, 12, 10)))
                .isInstanceOf(RuntimeException.class).hasMessageContaining("fechas");
    }

    @Test
    void unRangoDeMasDeDoceMesesSeRechaza() {
        assertThat(servicio.periodos(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31))).hasSize(24);
        assertThatThrownBy(() -> servicio.periodos(LocalDate.of(2026, 1, 1), LocalDate.of(2027, 1, 31)))
                .isInstanceOf(RuntimeException.class).hasMessageContaining("demasiado grande");
    }

    @Test
    void laEtiquetaMuestraLosDiasYElMes() {
        assertThat(new Periodo(DIC, 1).etiqueta()).isEqualTo("1 al 15 de Diciembre 2026");
        assertThat(new Periodo(DIC, 2).etiqueta()).isEqualTo("16 al 31 de Diciembre 2026");
        assertThat(new Periodo(YearMonth.of(2026, 2), 2).etiqueta()).isEqualTo("16 al 28 de Febrero 2026");
    }

    // ---------- Preparar recibos ----------

    @Test
    void cadaReciboTrae_suComprobanteConSuNumero() {
        Empleado a = empleado(1L, "Cristian Angarita");
        Empleado b = empleado(2L, "Cristina Arevalo");
        when(reciboService.calcular(DIC, 1, null)).thenReturn(List.of(recibo(a), recibo(b)));
        when(comprobanteService.obtenerOCrear(a, DIC, 1)).thenReturn(comprobante(2026, 1));
        when(comprobanteService.obtenerOCrear(b, DIC, 1)).thenReturn(comprobante(2026, 2));

        List<ReciboExportable> r = servicio.prepararRecibos(List.of(new Periodo(DIC, 1)), null);

        assertThat(r).hasSize(2);
        assertThat(r.get(0).comprobante().getNumero()).isEqualTo("NOM-2026-00001");
        assertThat(r.get(1).comprobante().getNumero()).isEqualTo("NOM-2026-00002");
        assertThat(r.get(0).periodo()).isEqualTo(new Periodo(DIC, 1));
    }

    @Test
    void conEmpleadoElegidoSoloSeCalculaEse() {
        Empleado a = empleado(5L, "Ivan Rendon");
        when(reciboService.calcular(DIC, 2, 5L)).thenReturn(List.of(recibo(a)));
        when(comprobanteService.obtenerOCrear(a, DIC, 2)).thenReturn(comprobante(2026, 7));

        List<ReciboExportable> r = servicio.prepararRecibos(List.of(new Periodo(DIC, 2)), 5L);

        assertThat(r).hasSize(1);
        verify(reciboService).calcular(DIC, 2, 5L);
    }

    @Test
    void conVariasQuincenasSeJuntanTodosLosRecibos() {
        Empleado a = empleado(1L, "Cristian Angarita");
        when(reciboService.calcular(DIC, 1, null)).thenReturn(List.of(recibo(a)));
        when(reciboService.calcular(DIC, 2, null)).thenReturn(List.of(recibo(a)));
        when(comprobanteService.obtenerOCrear(a, DIC, 1)).thenReturn(comprobante(2026, 1));
        when(comprobanteService.obtenerOCrear(a, DIC, 2)).thenReturn(comprobante(2026, 2));

        List<ReciboExportable> r = servicio.prepararRecibos(List.of(new Periodo(DIC, 1), new Periodo(DIC, 2)), null);

        assertThat(r).extracting(x -> x.periodo().quincena()).containsExactly(1, 2);
    }

    @Test
    void siNoHayRecibosFallaYNoCreaComprobantes() {
        assertThatThrownBy(() -> servicio.prepararRecibos(List.of(new Periodo(DIC, 1)), null))
                .isInstanceOf(RuntimeException.class).hasMessageContaining("No hay recibos");
        verify(comprobanteService, never()).obtenerOCrear(any(), any(), ArgumentMatchers.anyInt());
    }

    @Test
    void siFallaElCalculoDeUnaQuincenaNoSeCreaNingunComprobante() {
        Empleado a = empleado(1L, "Cristian Angarita");
        when(reciboService.calcular(DIC, 1, null)).thenReturn(List.of(recibo(a)));
        when(reciboService.calcular(DIC, 2, null))
                .thenThrow(new RuntimeException("Falta el salario mensual de Katherine Lopez"));

        assertThatThrownBy(() -> servicio.prepararRecibos(List.of(new Periodo(DIC, 1), new Periodo(DIC, 2)), null))
                .isInstanceOf(RuntimeException.class).hasMessageContaining("Falta el salario");
        verify(comprobanteService, never()).obtenerOCrear(any(), any(), ArgumentMatchers.anyInt());
    }

    @Test
    void sinPeriodosFalla() {
        assertThatThrownBy(() -> servicio.prepararRecibos(List.of(), null))
                .isInstanceOf(RuntimeException.class).hasMessageContaining("periodo");
    }

    // ---------- Campos del recibo ----------

    @Test
    void elNombreDelArchivoNoLlevaTildesNiEspacios() {
        ReciboExportable x = new ReciboExportable(recibo(empleado(1L, "Iván Rendón")), new Periodo(DIC, 1),
                comprobante(2026, 1));
        assertThat(x.nombreArchivo()).isEqualTo("Recibo_2026-12_Q1_Ivan_Rendon.pdf");
    }

    @Test
    void elNombreMostradoEsElCompletoOSinEseElCorto() {
        Empleado e = empleado(1L, "Katherine López");
        ReciboExportable sin = new ReciboExportable(recibo(e), new Periodo(DIC, 1), comprobante(2026, 1));
        assertThat(sin.nombreEmpleado()).isEqualTo("Katherine López");

        e.setNombreCompleto("  Katherine Andrea López Díaz ");
        assertThat(sin.nombreEmpleado()).isEqualTo("Katherine Andrea López Díaz");
    }

    @Test
    void elMedioDePagoDependeDeLaCuenta() {
        Empleado e = empleado(1L, "Marisella Grajales");
        ReciboExportable x = new ReciboExportable(recibo(e), new Periodo(DIC, 1), comprobante(2026, 1));
        assertThat(x.medioPago()).isEqualTo("Efectivo");

        e.setCuentaBancaria("   ");
        assertThat(x.medioPago()).isEqualTo("Efectivo");

        e.setCuentaBancaria("123456789");
        assertThat(x.medioPago()).isEqualTo("Transferencia bancaria");
    }

    @Test
    void cedulaYCargoVaciosSalenComoTextoVacio() {
        Empleado e = empleado(1L, "Cristian Angarita");
        ReciboExportable x = new ReciboExportable(recibo(e), new Periodo(DIC, 1), comprobante(2026, 1));
        assertThat(x.cedula()).isEmpty();
        assertThat(x.cargo()).isEmpty();

        e.setCedula(" 1.094.000.000 ");
        e.setCargo("Operador de casino");
        assertThat(x.cedula()).isEqualTo("1.094.000.000");
        assertThat(x.cargo()).isEqualTo("Operador de casino");
    }
}