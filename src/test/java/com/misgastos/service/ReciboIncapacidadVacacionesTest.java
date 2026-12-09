package com.misgastos.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.misgastos.model.Empleado;
import com.misgastos.model.Novedad;
import com.misgastos.model.TipoNovedad;
import com.misgastos.service.diseno.ReciboPdf;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * DEC-019: los días de incapacidad y vacaciones se pagan aparte del básico. Común al porcentaje del
 * parámetro con piso del mínimo diario; laboral y vacaciones al 100 %; sin auxilio esos días; sí
 * entran en la base de salud y pensión. Valores sintéticos.
 */
class ReciboIncapacidadVacacionesTest {

    private static final long MINIMO = 1_500_000;
    private static final int PCT_COMUN = 6667;

    /** 15 días de quincena: dias básicos + los pagados aparte. Sin horas. */
    private static CalculadoraRecibo.Resultado recibo(long salario, int dias, int comun, int laboral, int vac) {
        return CalculadoraRecibo.calcular(entrada(salario, dias, comun, laboral, vac));
    }

    private static CalculadoraRecibo.Entrada entrada(long salario, int dias, int comun, int laboral, int vac) {
        return new CalculadoraRecibo.Entrada(salario, dias, 200_000, 220, 0, 0, 0, 0, 0, 35, 125, 175, 80, 4, 4, 0, 0,
                comun, laboral, vac, PCT_COMUN, MINIMO);
    }

    @Test
    void sinNovedadesElReciboNoCambia() {
        CalculadoraRecibo.Resultado nuevo = recibo(MINIMO, 15, 0, 0, 0);
        CalculadoraRecibo.Resultado deSiempre = CalculadoraRecibo.calcular(new CalculadoraRecibo.Entrada(MINIMO, 15,
                200_000, 220, 0, 0, 0, 0, 0, 35, 125, 175, 80, 4, 4, 0, 0));
        assertThat(nuevo).isEqualTo(deSiempre);
        assertThat(nuevo.incapacidad()).isZero();
        assertThat(nuevo.vacaciones()).isZero();
    }

    @Test
    void conSalarioMinimoLaIncapacidadComunSePagaAlMinimoDiario() {
        // 66,67 % de 50.000 diarios = 33.335; el piso es el mínimo diario: 50.000
        CalculadoraRecibo.Resultado r = recibo(MINIMO, 14, 1, 0, 0);
        assertThat(r.incapacidad()).isEqualTo(50_000);
        assertThat(r.salario()).isEqualTo(700_000); // 14 días
        assertThat(r.auxilioTransporte()).as("sin auxilio el día incapacitado").isEqualTo(93_333);
    }

    @Test
    void conSalarioAltoLaIncapacidadComunSePagaAlPorcentaje() {
        // 3.000.000 → 100.000 diarios × 2 días × 66,67 % = 133.340 (más que el piso de 100.000)
        assertThat(recibo(3_000_000, 13, 2, 0, 0).incapacidad()).isEqualTo(133_340);
    }

    @Test
    void laIncapacidadLaboralYLasVacacionesSePaganAl100() {
        CalculadoraRecibo.Resultado r = recibo(3_000_000, 10, 0, 2, 3);
        assertThat(r.incapacidad()).isEqualTo(200_000);
        assertThat(r.vacaciones()).isEqualTo(300_000);
    }

    @Test
    void entranEnElDevengadoYEnLaBaseDeSaludYPension() {
        CalculadoraRecibo.Resultado r = recibo(3_000_000, 10, 0, 2, 3);
        assertThat(r.totalDevengado()).isEqualTo(r.salario() + r.auxilioTransporte() + 200_000 + 300_000);
        assertThat(r.baseSaludPension()).isEqualTo(r.salario() + 200_000 + 300_000);
    }

    @Test
    void noAceptaMasDiasQueElMes() {
        assertThatThrownBy(() -> recibo(MINIMO, 20, 11, 0, 0)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void elResumenCuentaCadaTipoYUnDiaConDosNovedadesVaUnaVez() {
        Empleado e = new Empleado();
        e.setId(1L);
        e.setNombre("Ana Sintética");
        List<Novedad> nov = List.of(
                novedad(e, TipoNovedad.VACACIONES, 1, 5),
                novedad(e, TipoNovedad.INCAPACIDAD, 5, 6), // el 5 gana la incapacidad
                novedad(e, TipoNovedad.INCAPACIDAD_LABORAL, 8, 8),
                novedad(e, TipoNovedad.FALTA, 10, 10));
        NovedadesQuincena.Resumen r = NovedadesQuincena
                .resumir(nov, LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 15)).get(1L);
        assertThat(r.diasDescontados()).isEqualTo(8);
        assertThat(r.diasVacaciones()).isEqualTo(4);
        assertThat(r.diasIncapacidadComun()).isEqualTo(2);
        assertThat(r.diasIncapacidadLaboral()).isEqualTo(1);
    }

    @Test
    void enUnMesDe31NoSePaganMasDe15Dias() {
        // 16 días de incapacidad (16 al 31): el básico queda en 0 y se pagan 15, no 16
        NovedadesQuincena.Resumen r = new NovedadesQuincena.Resumen(16, "", 16, 0, 0);
        assertThat(ReciboService.diasPagadosAparte(r, 15)).containsExactly(15, 0, 0);
        // Si sobran, se recorta primero vacaciones
        NovedadesQuincena.Resumen mezcla = new NovedadesQuincena.Resumen(16, "", 6, 2, 8);
        assertThat(ReciboService.diasPagadosAparte(mezcla, 15)).containsExactly(6, 2, 7);
    }

    @Test
    void elPdfMuestraIncapacidadYVacaciones() {
        Empleado e = new Empleado();
        e.setNombre("Ana Sintética");
        CalculadoraRecibo.Entrada en = entrada(3_000_000, 10, 1, 1, 3);
        ReciboService.Recibo r = new ReciboService.Recibo(e, 10, en, CalculadoraRecibo.calcular(en));
        List<ReciboPdf.Linea> lineas = ReciboPdf.devengados(r);
        assertThat(lineas).extracting(ReciboPdf.Linea::concepto).contains("Incapacidad", "Vacaciones");
        assertThat(lineas).filteredOn(l -> l.concepto().equals("Incapacidad")).extracting(ReciboPdf.Linea::cantidad)
                .containsExactly("2 días");
    }

    private static Novedad novedad(Empleado e, TipoNovedad tipo, int desde, int hasta) {
        Novedad n = new Novedad();
        n.setEmpleado(e);
        n.setTipo(tipo.name());
        n.setFechaDesde(LocalDate.of(2026, 12, desde));
        n.setFechaHasta(LocalDate.of(2026, 12, hasta));
        return n;
    }
}
