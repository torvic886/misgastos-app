package com.misgastos.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import com.misgastos.model.Categoria;
import com.misgastos.model.Gasto;
import com.misgastos.model.Subcategoria;
import com.misgastos.repository.ClienteRepository;
import com.misgastos.service.ClienteInformeService.FilaCliente;
import com.misgastos.service.ClienteInformeService.Orden;
import com.misgastos.service.ClienteInformeService.Resultado;
import com.misgastos.service.ClienteInformeService.Tipo;

/**
 * Clasificación del informe «Consolidado por cliente» (DEC-073): «Bingo» y «Bono Bingo» suman como
 * bono, parqueo como parqueadero, y lo que no tiene cédula o es de otra subcategoría queda fuera.
 * Sin base de datos: el servicio recibe los gastos ya filtrados por fecha. Datos sintéticos.
 */
class ClienteInformeServiceTest {

    private static final LocalDate DIA = LocalDate.of(2026, 12, 20);

    private GastoService gastos;
    private ClienteInformeService servicio;

    @BeforeEach
    void preparar() {
        gastos = mock(GastoService.class);
        ClienteRepository clientes = mock(ClienteRepository.class);
        when(clientes.findAll()).thenReturn(List.of());
        servicio = new ClienteInformeService();
        ReflectionTestUtils.setField(servicio, "gastoService", gastos);
        ReflectionTestUtils.setField(servicio, "clienteRepository", clientes);
    }

    @Test
    void bingoSumaComoBonoEnUnSoloDia() {
        when(gastos.listarPorPeriodo(DIA, DIA)).thenReturn(List.of(
            gasto("Beneficios Clientes", "Bingo", "90000001", 50000),
            gasto("Beneficios Clientes", "Bono Bingo", "90000001", 20000),
            gasto("Beneficios Clientes", "Bonos Parqueos", "90000002", 8000)));

        Resultado r = servicio.generar(DIA, DIA, Tipo.BONOS, "", Orden.CEDULA);

        assertThat(r.filas()).extracting(FilaCliente::cedula).containsExactly("90000001", "90000002");
        assertThat(r.filas().get(0).bonos()).isEqualByComparingTo("70000");
        assertThat(r.totalBonos()).isEqualByComparingTo("78000");
        assertThat(r.totalParqueaderos()).isEqualByComparingTo("0");
    }

    @Test
    void parqueoSigueComoParqueaderoYBingoNoEntraEnSoloParqueaderos() {
        when(gastos.listarPorPeriodo(DIA, DIA)).thenReturn(List.of(
            gasto("Beneficios Clientes", "Parqueo", "90000001", 5000),
            gasto("Beneficios Clientes", "Bingo", "90000001", 30000)));

        Resultado todos = servicio.generar(DIA, DIA, Tipo.TODOS, "", Orden.NOMBRE);
        assertThat(todos.totalBonos()).isEqualByComparingTo("30000");
        assertThat(todos.totalParqueaderos()).isEqualByComparingTo("5000");

        Resultado parqueaderos = servicio.generar(DIA, DIA, Tipo.PARQUEADEROS, "", Orden.NOMBRE);
        assertThat(parqueaderos.totalBonos()).isEqualByComparingTo("0");
        assertThat(parqueaderos.totalParqueaderos()).isEqualByComparingTo("5000");
    }

    @Test
    void sinCedulaUOtraSubcategoriaQuedanFuera() {
        when(gastos.listarPorPeriodo(DIA, DIA)).thenReturn(List.of(
            gasto("Beneficios Clientes", "Bingo", "  ", 1000),
            gasto("Beneficios Clientes", "Efectivo", "90000001", 2000),
            gasto("Cafeteria", "Bingo", "90000001", 3000)));

        Resultado r = servicio.generar(DIA, DIA, Tipo.TODOS, "", Orden.NOMBRE);

        assertThat(r.filas()).isEmpty();
        assertThat(r.total()).isEqualByComparingTo("0");
    }

    private static Gasto gasto(String categoria, String subcategoria, String cedula, long valor) {
        Categoria c = new Categoria();
        c.setNombre(categoria);
        Subcategoria s = new Subcategoria();
        s.setNombre(subcategoria);
        s.setCategoria(c);
        Gasto g = new Gasto();
        g.setFecha(DIA);
        g.setCategoria(c);
        g.setSubcategoria(s);
        g.setCedula(cedula);
        g.setNombrePersona("Cliente " + cedula.trim());
        g.setCantidad(1);
        g.setValorTotal(BigDecimal.valueOf(valor));
        return g;
    }
}
