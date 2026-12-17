package com.misgastos.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.misgastos.model.FilaContador;
import com.misgastos.model.FueraServicio;
import com.misgastos.model.Gasto;
import com.misgastos.model.Lectura;
import com.misgastos.model.Maquina;
import com.misgastos.service.RentabilidadBiService.GrupoMarca;
import com.misgastos.service.RentabilidadBiService.Recuperacion;
import com.misgastos.service.TableroBiService.FilaEquipo;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Fase 6 de BI (DEC-058) con datos inventados: marcas, recuperación de la compra y días fuera de servicio. */
class RentabilidadBiServiceTest {

    private static BigDecimal b(long v) {
        return BigDecimal.valueOf(v);
    }

    private static Maquina maquina(long id, String marca, LocalDate compra, Long valor) {
        Maquina m = new Maquina();
        m.setId(id);
        m.setCodigo(9000 + id);
        m.setNombre("Sintética " + id);
        m.setMarca(marca);
        m.setFechaAlta(LocalDate.of(2026, 1, 1));
        m.setFechaCompra(compra);
        m.setValorCompra(valor == null ? null : b(valor));
        return m;
    }

    private static FilaContador fila(Maquina m, LocalDate fecha, long total) {
        Lectura l = new Lectura();
        l.setMaquina(m);
        l.setFecha(fecha);
        return new FilaContador(l, b(total), b(total));
    }

    private static Gasto gasto(Maquina m, LocalDate fecha, long valor) {
        Gasto g = new Gasto();
        g.setFecha(fecha);
        g.setValorTotal(b(valor));
        g.setMaquina(m);
        return g;
    }

    private static FilaEquipo equipo(String clave, Long dia, int activo, int fuera) {
        BigDecimal d = dia == null ? null : b(dia);
        return new FilaEquipo(clave, "", "", BigDecimal.ONE, false, true, dia != null,
                d == null ? BigDecimal.ZERO : d.multiply(b(10)), dia == null ? 0 : 10, d, activo, BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO, null, fuera, b(1000));
    }

    @Test
    void agrupaPorMarcaConMedianaYDisponibilidad() {
        List<FilaEquipo> filas = List.of(equipo("1", 100L, 30, 0), equipo("2", 300L, 30, 15), equipo("3", 200L, 30, 0),
                equipo("4", 900L, 30, 0), equipo("5", null, 30, 30));
        Map<String, String> marcas = RentabilidadBiService.mapa("1", "Alfa", "2", "alfa ", "3", "Alfa", "4", "Beta");
        List<GrupoMarca> g = RentabilidadBiService.agrupar(filas, marcas::get);
        assertEquals(List.of("Beta", "Alfa", RentabilidadBiService.SIN_MARCA), g.stream().map(GrupoMarca::marca).toList());
        GrupoMarca alfa = g.get(1);
        assertEquals(3, alfa.maquinas());
        assertEquals(0, b(200).compareTo(alfa.medianaDia()));
        assertEquals(75.0 / 90 * 100, alfa.disponibilidad(), 0.001, "15 días fuera de 90");
        assertEquals(0, b(3000).compareTo(alfa.gastoDirecto()));
        GrupoMarca sin = g.get(2);
        assertNull(sin.medianaDia());
        assertEquals(0.0, sin.disponibilidad(), 0.001);
    }

    @Test
    void recuperaLaCompraElDiaQueElNetoLlegaAlValor() {
        Maquina m = maquina(1, "Alfa", LocalDate.of(2026, 1, 10), 1_000_000L);
        Maquina otra = maquina(2, "Beta", null, null);
        List<FilaContador> filas = new ArrayList<>();
        filas.add(fila(m, LocalDate.of(2026, 1, 5), 999_999)); // antes de la compra: no cuenta
        filas.add(fila(m, LocalDate.of(2026, 1, 31), 400_000));
        filas.add(fila(m, LocalDate.of(2026, 2, 28), 400_000));
        filas.add(fila(m, LocalDate.of(2026, 3, 31), 400_000));
        filas.add(fila(otra, LocalDate.of(2026, 3, 31), 5_000_000)); // otra máquina
        List<Gasto> gastos = List.of(gasto(m, LocalDate.of(2026, 2, 15), 100_000), gasto(null, LocalDate.of(2026, 2, 1), 9_999));
        Recuperacion r = RentabilidadBiService.calcular(m, filas, gastos, LocalDate.of(2026, 4, 15));
        assertEquals(0, b(1_200_000).compareTo(r.utilidad()));
        assertEquals(0, b(100_000).compareTo(r.gastoDirecto()));
        assertEquals(0, b(1_100_000).compareTo(r.neto()));
        assertEquals(110.0, r.porcentaje(), 0.001);
        // 400 + 400 − 100 = 700 al 28/02; + 400 = 1.100 el 31/03
        assertEquals(LocalDate.of(2026, 3, 31), r.fechaRecuperada());
        assertEquals(2L, r.mesesParaRecuperar());
        assertNull(r.mesesRestantes());
    }

    @Test
    void sinRecuperarProyectaLosMesesQueFaltanOAvisaPerdida() {
        Maquina m = maquina(1, null, LocalDate.of(2026, 1, 1), 3_000_000L);
        List<FilaContador> filas = List.of(fila(m, LocalDate.of(2026, 1, 31), 600_000));
        Recuperacion r = RentabilidadBiService.calcular(m, filas, List.of(), LocalDate.of(2026, 1, 31));
        assertNull(r.fechaRecuperada());
        assertNotNull(r.mesesRestantes());
        // 600.000 en 31 días: faltan 2.400.000 a 19.355 por día, unos 4 meses
        assertEquals(2_400_000 / (600_000 / 31.0) / RentabilidadBiService.DIAS_MES, r.mesesRestantes(), 0.001);
        assertEquals(RentabilidadBiService.SIN_MARCA, r.marca());

        Recuperacion perdida = RentabilidadBiService.calcular(m, List.of(fila(m, LocalDate.of(2026, 1, 31), -50_000)),
                List.of(), LocalDate.of(2026, 1, 31));
        assertNull(perdida.mesesRestantes());
        assertTrue(perdida.neto().signum() < 0);
    }

    @Test
    void cuentaLosDiasFueraDeServicioDentroDelRangoSinRepetir() {
        Maquina m = maquina(1, null, null, null);
        FueraServicio a = periodo(m, LocalDate.of(2026, 2, 25), LocalDate.of(2026, 3, 5));
        FueraServicio abierto = periodo(m, LocalDate.of(2026, 3, 28), null);
        Map<Long, Integer> dias = FueraServicioService.contar(List.of(a, abierto), LocalDate.of(2026, 3, 1),
                LocalDate.of(2026, 3, 31), LocalDate.of(2026, 3, 31));
        assertEquals(5 + 4, dias.get(1L), "1 al 5 de marzo y 28 al 31 (abierto hasta el fin del rango)");
    }

    @Test
    void laFichaRechazaCompraFuturaValorNegativoYTextosLargos() {
        LocalDate hoy = LocalDate.of(2026, 12, 16);
        MaquinaService.validarFicha("Alfa", null, "", LocalDate.of(2026, 12, 16), b(0), hoy);
        assertThrows(IllegalArgumentException.class,
                () -> MaquinaService.validarFicha(null, null, null, LocalDate.of(2026, 12, 17), null, hoy));
        assertThrows(IllegalArgumentException.class,
                () -> MaquinaService.validarFicha(null, null, null, null, b(-1), hoy));
        assertThrows(IllegalArgumentException.class,
                () -> MaquinaService.validarFicha("x".repeat(61), null, null, null, null, hoy));
    }

    private static FueraServicio periodo(Maquina m, LocalDate desde, LocalDate hasta) {
        FueraServicio f = new FueraServicio();
        f.setMaquina(m);
        f.setDesde(desde);
        f.setHasta(hasta);
        f.setMotivo("Dañada");
        return f;
    }
}
