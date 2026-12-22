package com.misgastos.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import com.misgastos.model.Categoria;
import com.misgastos.model.Gasto;
import com.misgastos.model.Subcategoria;
import com.misgastos.repository.CategoriaRepository;
import com.misgastos.repository.GastoRepository;
import com.misgastos.repository.SubcategoriaRepository;
import com.misgastos.service.GastoService.CambioEnGrupo;

/**
 * Cambio de varios gastos a la vez desde Buscar y Editar (DEC-074): solo cambia lo marcado,
 * la fecha conserva la hora, valida antes de tocar nada y deja cada cambio en auditoría.
 * Repositorios simulados y datos sintéticos.
 */
class GastoCambioEnGrupoTest {

    private static final LocalDate DIA = LocalDate.of(2026, 12, 20);

    private GastoRepository gastos;
    private AuditoriaService auditoria;
    private GastoService servicio;

    private Categoria beneficios;
    private Categoria cafeteria;
    private Subcategoria bingo;
    private Subcategoria bonoBingo;
    private Subcategoria tinto;
    private Gasto g1;
    private Gasto g2;

    @BeforeEach
    void preparar() {
        gastos = mock(GastoRepository.class);
        CategoriaRepository categorias = mock(CategoriaRepository.class);
        SubcategoriaRepository subcategorias = mock(SubcategoriaRepository.class);
        auditoria = mock(AuditoriaService.class);
        servicio = new GastoService();
        ReflectionTestUtils.setField(servicio, "gastoRepository", gastos);
        ReflectionTestUtils.setField(servicio, "categoriaRepository", categorias);
        ReflectionTestUtils.setField(servicio, "subcategoriaRepository", subcategorias);
        ReflectionTestUtils.setField(servicio, "auditoriaService", auditoria);

        beneficios = categoria(1L, "Beneficios Clientes");
        cafeteria = categoria(2L, "Cafeteria");
        bingo = subcategoria(10L, "Bingo", beneficios);
        bonoBingo = subcategoria(11L, "Bono Bingo", beneficios);
        tinto = subcategoria(20L, "Tinto", cafeteria);
        for (Categoria c : List.of(beneficios, cafeteria)) {
            when(categorias.findById(c.getId())).thenReturn(Optional.of(c));
        }
        for (Subcategoria s : List.of(bingo, bonoBingo, tinto)) {
            when(subcategorias.findById(s.getId())).thenReturn(Optional.of(s));
        }
        when(gastos.productosPorFrecuencia()).thenReturn(List.of("Bingos", "Bono bingo"));
        when(gastos.save(any(Gasto.class))).thenAnswer(i -> i.getArgument(0));

        g1 = gasto(100L, "90000001", LocalTime.of(12, 21, 50), 70000);
        g2 = gasto(101L, "90000002", LocalTime.of(12, 24, 59), 50000);
        when(gastos.findAllById(List.of(100L, 101L))).thenReturn(List.of(g1, g2));
    }

    @Test
    void cambiaSoloLaSubcategoriaYConservaLoDemas() {
        int cambiados = servicio.cambiarEnGrupo(List.of(100L, 101L, 100L),
                new CambioEnGrupo(beneficios.getId(), bonoBingo.getId(), null, null));

        assertThat(cambiados).isEqualTo(2);
        for (Gasto g : List.of(g1, g2)) {
            assertThat(g.getSubcategoria()).isSameAs(bonoBingo);
            assertThat(g.getCategoria()).isSameAs(beneficios);
            assertThat(g.getProducto()).isEqualTo("Bingos");
            assertThat(g.getFecha()).isEqualTo(DIA);
            assertThat(g.getCantidad()).isEqualTo(1);
        }
        assertThat(g1.getValorTotal()).isEqualByComparingTo("70000");
        assertThat(g1.getCedula()).isEqualTo("90000001");
        verify(auditoria, times(2)).registrarCambioGasto(eq("EDITAR_GASTO"), anyString());
    }

    @Test
    void laFechaCambiaYCadaGastoConservaSuHora() {
        LocalDate nueva = LocalDate.of(2026, 12, 19);

        servicio.cambiarEnGrupo(List.of(100L, 101L), new CambioEnGrupo(null, null, null, nueva));

        assertThat(g1.getFecha()).isEqualTo(nueva);
        assertThat(g2.getFecha()).isEqualTo(nueva);
        assertThat(g1.getHora()).isEqualTo(LocalTime.of(12, 21, 50));
        assertThat(g2.getHora()).isEqualTo(LocalTime.of(12, 24, 59));
        assertThat(g1.getSubcategoria()).isSameAs(bingo);
    }

    @Test
    void elProductoSeUnificaConLaEscrituraQueYaExiste() {
        servicio.cambiarEnGrupo(List.of(100L, 101L), new CambioEnGrupo(null, null, "  BONO   bingo ", null));

        assertThat(g1.getProducto()).isEqualTo("Bono bingo");
        assertThat(g2.getProducto()).isEqualTo("Bono bingo");
    }

    @Test
    void lasQueYaTienenEsosDatosNoCuentanNiSeAuditan() {
        int cambiados = servicio.cambiarEnGrupo(List.of(100L, 101L),
                new CambioEnGrupo(beneficios.getId(), bingo.getId(), "bingos", DIA));

        assertThat(cambiados).isZero();
        verify(gastos, never()).save(any());
        verify(auditoria, never()).registrarCambioGasto(anyString(), anyString());
    }

    @Test
    void rechazaUnaSubcategoriaDeOtraCategoriaSinTocarNada() {
        assertThatThrownBy(() -> servicio.cambiarEnGrupo(List.of(100L, 101L),
                new CambioEnGrupo(beneficios.getId(), tinto.getId(), null, null)))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("no es de esa categoría");

        assertThat(g1.getSubcategoria()).isSameAs(bingo);
        verify(gastos, never()).save(any());
    }

    @Test
    void siFaltaUnGastoNoCambiaNinguno() {
        when(gastos.findAllById(List.of(100L, 101L))).thenReturn(List.of(g1));

        assertThatThrownBy(() -> servicio.cambiarEnGrupo(List.of(100L, 101L),
                new CambioEnGrupo(beneficios.getId(), bonoBingo.getId(), null, null)))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("ya no existe");

        assertThat(g1.getSubcategoria()).isSameAs(bingo);
        verify(gastos, never()).save(any());
    }

    @Test
    void exigeGastosCampoYCategoriaConSubcategoria() {
        CambioEnGrupo subcategoria = new CambioEnGrupo(beneficios.getId(), bonoBingo.getId(), null, null);
        assertThatThrownBy(() -> servicio.cambiarEnGrupo(List.of(), subcategoria))
            .hasMessageContaining("al menos un gasto");
        assertThatThrownBy(() -> servicio.cambiarEnGrupo(List.of(100L), new CambioEnGrupo(null, null, null, null)))
            .hasMessageContaining("al menos un campo");
        assertThatThrownBy(() -> servicio.cambiarEnGrupo(List.of(100L),
                new CambioEnGrupo(beneficios.getId(), null, null, null)))
            .hasMessageContaining("categoría y la subcategoría");
        assertThatThrownBy(() -> servicio.cambiarEnGrupo(List.of(100L), new CambioEnGrupo(null, null, "   ", null)))
            .hasMessageContaining("producto");
        verify(gastos, never()).save(any());
    }

    private static Categoria categoria(Long id, String nombre) {
        Categoria c = new Categoria();
        c.setId(id);
        c.setNombre(nombre);
        return c;
    }

    private static Subcategoria subcategoria(Long id, String nombre, Categoria categoria) {
        Subcategoria s = new Subcategoria();
        s.setId(id);
        s.setNombre(nombre);
        s.setCategoria(categoria);
        return s;
    }

    private Gasto gasto(Long id, String cedula, LocalTime hora, long valor) {
        Gasto g = new Gasto();
        g.setId(id);
        g.setFecha(DIA);
        g.setHora(hora);
        g.setCategoria(beneficios);
        g.setSubcategoria(bingo);
        g.setProducto("Bingos");
        g.setCantidad(1);
        g.setValorUnitario(BigDecimal.valueOf(valor));
        g.setValorTotal(BigDecimal.valueOf(valor));
        g.setCedula(cedula);
        g.setNombrePersona("Cliente " + cedula);
        return g;
    }
}
