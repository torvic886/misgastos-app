package com.misgastos.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import com.misgastos.MigracionesBase;
import com.misgastos.model.Categoria;
import com.misgastos.model.Gasto;
import com.misgastos.model.LocalDateConverter;
import com.misgastos.model.LocalDateTimeConverter;
import com.misgastos.model.LocalTimeConverter;
import com.misgastos.model.Maquina;
import com.misgastos.model.Subcategoria;
import com.misgastos.model.Usuario;
import com.misgastos.repository.GastoRepository;
import jakarta.persistence.EntityManager;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import org.hibernate.SessionFactory;
import org.hibernate.cfg.Configuration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.data.jpa.repository.support.JpaRepositoryFactory;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * Papelera de gastos (GAS-005) con el SQL nativo real: lista, restaura, borra y vacía gastos con y sin
 * máquina (V25). Base SQLite temporal (plantilla + migraciones) y datos sintéticos; nunca la base real.
 */
class PapeleraGastosTest {

    @TempDir
    Path carpeta;

    private SessionFactory fabrica;
    private EntityManager em;
    private GastoRepository gastos;
    private GastoService servicio;
    private Usuario usuario;
    private Categoria categoria;
    private Subcategoria subcategoria;
    private Long sinMaquina;
    private Long conMaquina;
    private Long activo;

    @BeforeEach
    void preparar() throws Exception {
        Path db = carpeta.resolve("papelera.db");
        try (InputStream plantilla = getClass().getResourceAsStream("/plantilla/misgastos.db")) {
            Files.copy(plantilla, db);
        }
        MigracionesBase.aplicar(db);
        fabrica = new Configuration().addAnnotatedClass(Usuario.class).addAnnotatedClass(Categoria.class)
                .addAnnotatedClass(Subcategoria.class).addAnnotatedClass(Maquina.class)
                .addAnnotatedClass(Gasto.class)
                .addAttributeConverter(LocalDateConverter.class).addAttributeConverter(LocalDateTimeConverter.class)
                .addAttributeConverter(LocalTimeConverter.class)
                .setProperty("hibernate.connection.url",
                        "jdbc:sqlite:" + db.toString().replace('\\', '/') + "?foreign_keys=on")
                .setProperty("hibernate.dialect", "org.hibernate.community.dialect.SQLiteDialect")
                .setProperty("hibernate.physical_naming_strategy",
                        "org.hibernate.boot.model.naming.CamelCaseToUnderscoresNamingStrategy")
                .setProperty("hibernate.implicit_naming_strategy",
                        "org.springframework.boot.hibernate.SpringImplicitNamingStrategy")
                .setProperty("hibernate.hbm2ddl.auto", "none")
                .buildSessionFactory();
        em = fabrica.createEntityManager();
        gastos = new JpaRepositoryFactory(em).getRepository(GastoRepository.class);
        servicio = new GastoService();
        ReflectionTestUtils.setField(servicio, "gastoRepository", gastos);
        ReflectionTestUtils.setField(servicio, "auditoriaService", mock(AuditoriaService.class));
        enTransaccion(this::crearDatos);
    }

    @AfterEach
    void cerrar() {
        em.close();
        fabrica.close();
    }

    @Test
    void listaLosEliminadosConYSinMaquinaDelMasRecienteAlMasViejo() {
        assertThat(servicio.listarEliminados()).extracting(Gasto::getId).containsExactly(conMaquina, sinMaquina);
        assertThat(servicio.listarEliminados().get(0).getMaquina().getCodigo()).isEqualTo(990001L);
        assertThat(servicio.listarEliminados().get(1).getMaquina()).isNull();
        assertThat(servicio.listarEliminados().get(1).getCategoria().getNombre()).isEqualTo("Categoría sintética");
    }

    @Test
    void restaurarDevuelveElGastoConSuMaquina() {
        enTransaccion(() -> servicio.restaurarGasto(conMaquina));

        assertThat(servicio.listarEliminados()).extracting(Gasto::getId).containsExactly(sinMaquina);
        assertThat(gastos.findById(conMaquina).orElseThrow().getMaquina().getCodigo()).isEqualTo(990001L);
    }

    @Test
    void eliminarDefinitivamenteBorraTambienElEnlaceConLaMaquina() {
        enTransaccion(() -> servicio.eliminarDefinitivamente(conMaquina));

        assertThat(servicio.listarEliminados()).extracting(Gasto::getId).containsExactly(sinMaquina);
        assertThat(contar("SELECT COUNT(*) FROM gasto_maquina")).isZero();
    }

    @Test
    void vaciarSoloBorraLoQueEstaEnLaPapelera() {
        enTransaccion(() -> assertThat(servicio.vaciarPapelera()).isEqualTo(2));

        assertThat(servicio.listarEliminados()).isEmpty();
        assertThat(gastos.findById(activo)).isPresent();
    }

    private void crearDatos() {
        usuario = new Usuario();
        usuario.setUsername("papelera_sintetica");
        usuario.setPassword("x");
        usuario.setRol("USUARIO");
        em.persist(usuario);
        categoria = new Categoria();
        categoria.setNombre("Categoría sintética");
        em.persist(categoria);
        subcategoria = new Subcategoria();
        subcategoria.setNombre("Subcategoría sintética");
        subcategoria.setCategoria(categoria);
        em.persist(subcategoria);
        Maquina maquina = new Maquina();
        maquina.setCodigo(990001L);
        maquina.setDenominacion(BigDecimal.ONE);
        maquina.setFechaAlta(LocalDate.of(2026, 1, 1));
        em.persist(maquina);

        sinMaquina = gasto(null, LocalDateTime.of(2026, 12, 20, 10, 0));
        conMaquina = gasto(maquina, LocalDateTime.of(2026, 12, 21, 10, 0));
        activo = gasto(null, null);
    }

    private Long gasto(Maquina maquina, LocalDateTime eliminado) {
        Gasto g = new Gasto();
        g.setFecha(LocalDate.of(2026, 12, 19));
        g.setHora(LocalTime.of(9, 30));
        g.setUsuario(usuario);
        g.setCategoria(categoria);
        g.setSubcategoria(subcategoria);
        g.setProducto("Producto sintético");
        g.setMaquina(maquina);
        g.setCantidad(1);
        g.setValorUnitario(BigDecimal.valueOf(1000));
        g.setValorTotal(BigDecimal.valueOf(1000));
        g.setFechaEliminacion(eliminado);
        em.persist(g);
        return g.getId();
    }

    private void enTransaccion(Runnable accion) {
        em.getTransaction().begin();
        accion.run();
        em.getTransaction().commit();
        em.clear();
    }

    private long contar(String sql) {
        return ((Number) em.createNativeQuery(sql).getSingleResult()).longValue();
    }
}
