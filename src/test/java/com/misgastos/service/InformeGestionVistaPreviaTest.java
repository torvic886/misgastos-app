package com.misgastos.service;

import com.misgastos.model.Categoria;
import com.misgastos.model.Gasto;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Vista previa del informe de gestión con el desglose de la hoja Utilidad (DEC-036). Datos sintéticos. */
class InformeGestionVistaPreviaTest {

    private static final LocalDate INICIO = LocalDate.of(2026, 11, 1);
    private static final LocalDate FIN = LocalDate.of(2026, 11, 30);

    @Test
    void muestraElDesgloseYLasCategoriasConMasGasto() {
        InformeGestionService servicio = servicio(INICIO, FIN);
        var r = new InformeGestionService.Resumen(new BigDecimal("1000000"), new BigDecimal("1300000"), 3, 3);

        String texto = servicio.textoVistaPrevia(2026, 11, r, INICIO, FIN);

        assertTrue(texto.contains("Utilidad de las máquinas (contadores)"), texto);
        assertTrue(texto.contains("de los cuales, inversiones"), texto);
        assertTrue(texto.contains("Resultado antes de extraordinarios"), texto);
        assertTrue(texto.contains("CATEGORÍAS CON MÁS GASTO"), texto);
        assertTrue(texto.indexOf("Inversiones") < texto.indexOf("Servicios"), "de mayor a menor: " + texto);
        assertTrue(texto.contains("Coljuegos (informativo)"), texto);
        assertFalse(texto.contains("¡Ojo!"), texto);
        for (String linea : texto.split("\n")) {
            assertTrue(linea.length() <= 64, "línea demasiado larga: " + linea);
        }
    }

    @Test
    void avisaSiLosGastosNoCubrenElMesDeLaVenta() {
        LocalDate desde = LocalDate.of(2026, 11, 21);
        InformeGestionService servicio = servicio(desde, FIN);
        var r = new InformeGestionService.Resumen(new BigDecimal("1000000"), new BigDecimal("1300000"), 3, 3);

        String texto = servicio.textoVistaPrevia(2026, 11, r, desde, FIN);

        assertTrue(texto.contains("¡Ojo! Los gastos no cubren el mes completo"), texto);
    }

    private static InformeGestionService servicio(LocalDate desde, LocalDate hasta) {
        GastoService gastoService = mock(GastoService.class);
        when(gastoService.listarPorPeriodo(desde, hasta)).thenReturn(List.of(
            gasto("Inversiones", "Máquina nueva", "800000"),
            gasto("Servicios", "Energía", "300000"),
            gasto("Impuestos", "Coljuegos", "200000")));
        InformeGestionService servicio = new InformeGestionService();
        ReflectionTestUtils.setField(servicio, "gastoService", gastoService);
        return servicio;
    }

    private static Gasto gasto(String categoria, String producto, String valor) {
        Categoria c = new Categoria();
        c.setNombre(categoria);
        Gasto g = new Gasto();
        g.setFecha(LocalDate.of(2026, 11, 25));
        g.setCategoria(c);
        g.setProducto(producto);
        g.setValorTotal(new BigDecimal(valor));
        return g;
    }
}
