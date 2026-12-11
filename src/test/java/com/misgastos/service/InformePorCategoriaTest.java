package com.misgastos.service;

import com.misgastos.model.Categoria;
import com.misgastos.model.Gasto;
import com.misgastos.model.Subcategoria;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Caracterización del informe de texto por categoría (fase 1 del plan de calidad), antes de dividir
 * {@link InformeService}. Fija filtro, totales, promedio, porcentajes, conteos, orden del top 5 y
 * columnas tal como salen hoy. El formato de montos depende del idioma del equipo, así que la prueba
 * fija es-CO y lo restaura al terminar. Datos sintéticos, sin base de datos.
 */
class InformePorCategoriaTest {

    private static final LocalDate INICIO = LocalDate.of(2026, 12, 1);
    private static final LocalDate FIN = LocalDate.of(2026, 12, 31);
    private static final String PRODUCTO_LARGO = "Producto sintético con un nombre muy largo para cortar";

    private Locale idiomaAnterior;

    @BeforeEach
    void fijarIdioma() {
        idiomaAnterior = Locale.getDefault();
        Locale.setDefault(Locale.forLanguageTag("es-CO"));
    }

    @AfterEach
    void restaurarIdioma() {
        Locale.setDefault(idiomaAnterior);
    }

    @Test
    void resumenGeneralConTotalComprasYPromedio() {
        String informe = informe("SERVICIOS");

        assertThat(informe).contains("INFORME POR CATEGORÍA: SERVICIOS");
        assertThat(informe).contains("01/12/2026 - 31/12/2026");
        assertThat(informe).contains("   Total gastado: " + pesos("1000") + "\n");
        assertThat(informe).contains("   Número de compras: 4\n");
        assertThat(informe).contains("   Promedio por compra: " + pesos("250.00") + "\n");
    }

    @Test
    void elFiltroDeCategoriaIgnoraMayusculasYExcluyeLasDemas() {
        String informe = informe("servicios");

        assertThat(informe).contains("   Número de compras: 4\n");
        assertThat(informe).doesNotContain("Jabón");
        assertThat(informe).doesNotContain("Insumos");
    }

    @Test
    void cadaSubcategoriaConMontoComprasYPorcentaje() {
        String informe = informe("Servicios");

        assertThat(informe).contains(filaSubcategoria("Energía", "750", 2, 75.0));
        assertThat(informe).contains(filaSubcategoria("Internet", "200", 1, 20.0));
        assertThat(informe).contains(filaSubcategoria("Agua", "50", 1, 5.0));
    }

    @Test
    void topDeProductosOrdenadoPorMontoConVecesYNombreCortado() {
        String informe = informe("Servicios");

        String primero = String.format("   %d. %-45s %-12s %s\n", 1, "Luz", "(2 veces)", pesos("750"));
        String segundo = String.format("   %d. %-45s %-12s %s\n", 2, "Plan", "(1 vez)", pesos("200"));
        String cortado = PRODUCTO_LARGO.substring(0, 42) + "...";
        String tercero = String.format("   %d. %-45s %-12s %s\n", 3, cortado, "(1 vez)", pesos("50"));
        assertThat(informe).contains(primero, segundo, tercero);
        assertThat(informe.indexOf(primero)).isLessThan(informe.indexOf(segundo));
        assertThat(informe.indexOf(segundo)).isLessThan(informe.indexOf(tercero));
    }

    @Test
    void sinGastosDeLaCategoriaMuestraElAviso() {
        String informe = informe("Transporte");

        assertThat(informe).contains("No se encontraron gastos para esta categoría en el período seleccionado.");
        assertThat(informe).doesNotContain("RESUMEN GENERAL");
    }

    // ---------- apoyo ----------

    private String informe(String categoria) {
        GastoService gastoService = mock(GastoService.class);
        when(gastoService.listarPorPeriodo(INICIO, FIN)).thenReturn(List.of(
                gasto("Servicios", "Energía", "Luz", "500"),
                gasto("Servicios", "Energía", "Luz", "250"),
                gasto("Servicios", "Internet", "Plan", "200"),
                gasto("Servicios", "Agua", PRODUCTO_LARGO, "50"),
                gasto("Aseo", "Insumos", "Jabón", "300")));
        return new InformeService(gastoService).generarInformePorCategoria(categoria, INICIO, FIN);
    }

    /** Misma forma de escribir pesos que usa hoy el informe. */
    private static String pesos(String valor) {
        return String.format("$%,.2f", new BigDecimal(valor));
    }

    private static String filaSubcategoria(String nombre, String monto, long compras, double porcentaje) {
        return String.format("%-32s", nombre)
                + String.format("│ %16s ", pesos(monto))
                + String.format("│ %8d ", compras)
                + String.format("│ %9.1f%%", porcentaje)
                + "\n";
    }

    private static Gasto gasto(String categoria, String subcategoria, String producto, String valor) {
        Categoria c = new Categoria();
        c.setNombre(categoria);
        Subcategoria s = new Subcategoria();
        s.setNombre(subcategoria);
        s.setCategoria(c);
        Gasto g = new Gasto();
        g.setFecha(LocalDate.of(2026, 12, 5));
        g.setHora(LocalTime.NOON);
        g.setCategoria(c);
        g.setSubcategoria(s);
        g.setProducto(producto);
        g.setCantidad(1);
        g.setValorUnitario(new BigDecimal(valor));
        g.setValorTotal(new BigDecimal(valor));
        return g;
    }
}
