package com.misgastos.controller;

import static org.assertj.core.api.Assertions.assertThat;

import com.misgastos.model.Gasto;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Texto del aviso antes de restaurar gastos de la papelera. Datos sintéticos. */
class PapeleraRestaurarAvisoTest {

    @Test
    void variosGastosMuestranCantidadYTotal() {
        String m = PapeleraController.mensajeRestaurar(List.of(gasto("A", 20000), gasto("B", 30000)));
        assertThat(m).contains("2 gastos", "50.000", "Mis Gastos", "¿Desea continuar?");
    }

    private static Gasto gasto(String producto, long total) {
        Gasto g = new Gasto();
        g.setProducto(producto);
        g.setFecha(LocalDate.of(2026, 11, 28));
        g.setValorTotal(BigDecimal.valueOf(total));
        return g;
    }
}
