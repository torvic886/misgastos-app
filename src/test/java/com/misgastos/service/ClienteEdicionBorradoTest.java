package com.misgastos.service;

import com.misgastos.MigracionesBase;
import com.misgastos.model.Cliente;
import com.misgastos.model.LocalDateConverter;
import com.misgastos.repository.ClienteRepository;
import jakarta.persistence.EntityManager;
import org.hibernate.SessionFactory;
import org.hibernate.cfg.Configuration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.data.jpa.repository.support.JpaRepositoryFactory;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import java.util.function.Supplier;

/**
 * Caracterización de la edición y el borrado de clientes (fase 1 del plan de calidad), antes de
 * pasar el acceso al repositorio de {@code ClientesController} a {@link ClienteService} (DT-009).
 * Fija lo que hoy pasa: borrar clientes no toca sus gastos, y corregir el nombre llega también a la
 * papelera y solo a la cédula indicada. Base SQLite temporal (plantilla + migraciones), nunca la
 * real. Datos sintéticos.
 */
class ClienteEdicionBorradoTest {

    private static final String CEDULA = "90000001";
    private static final String OTRA = "90000002";

    @TempDir
    Path carpeta;

    private SessionFactory fabrica;
    private EntityManager em;
    private ClienteRepository clientes;
    private AuditoriaService auditoria;
    private ClienteService servicio;

    @BeforeEach
    void preparar() throws Exception {
        Path db = carpeta.resolve("clientes.db");
        try (InputStream plantilla = getClass().getResourceAsStream("/plantilla/misgastos.db")) {
            Files.copy(plantilla, db);
        }
        MigracionesBase.aplicar(db);

        fabrica = new Configuration()
                .addAnnotatedClass(Cliente.class)
                .addAttributeConverter(LocalDateConverter.class)
                .setProperty("hibernate.connection.url", "jdbc:sqlite:" + db.toString().replace('\\', '/'))
                .setProperty("hibernate.dialect", "org.hibernate.community.dialect.SQLiteDialect")
                .setProperty("hibernate.physical_naming_strategy",
                        "org.hibernate.boot.model.naming.CamelCaseToUnderscoresNamingStrategy")
                .setProperty("hibernate.implicit_naming_strategy",
                        "org.springframework.boot.hibernate.SpringImplicitNamingStrategy")
                .setProperty("hibernate.hbm2ddl.auto", "none")
                .buildSessionFactory();
        em = fabrica.createEntityManager();
        clientes = new JpaRepositoryFactory(em).getRepository(ClienteRepository.class);

        auditoria = mock(AuditoriaService.class);
        servicio = new ClienteService(clientes, auditoria);
        ReflectionTestUtils.setField(servicio, "entityManager", em);
        ReflectionTestUtils.setField(servicio, "controlPermisos", mock(ControlPermisos.class));

        enTransaccion(() -> {
            clientes.save(cliente(CEDULA, "Cliente Sintético"));
            clientes.save(cliente(OTRA, "Otro Sintético"));
            gasto(1, CEDULA, "Cliente Sintetico", false);   // nombre mal escrito
            gasto(2, CEDULA, "Cliente Sintético", false);   // ya bien
            gasto(3, CEDULA, null, true);                    // en la papelera, sin nombre
            gasto(4, OTRA, "Otro Sintético", false);
        });
        em.clear();
    }

    @AfterEach
    void cerrar() {
        em.close();
        fabrica.close();
    }

    // ---------- borrar (ClientesController.handleEliminar, por ClienteService desde la fase 5) ----------

    @Test
    void borrarClientesNoTocaSusGastos() {
        List<Cliente> seleccion = List.of(clientes.findById(CEDULA).orElseThrow());
        enTransaccion(() -> servicio.eliminar(seleccion));
        em.clear();

        assertThat(clientes.findById(CEDULA)).isEmpty();
        assertThat(clientes.findById(OTRA)).isPresent();
        assertThat(contar("SELECT COUNT(*) FROM gastos")).isEqualTo(4);
        assertThat(nombreDelGasto(1)).isEqualTo("Cliente Sintetico");
        assertThat(contar("SELECT COUNT(*) FROM gastos WHERE cedula = '" + CEDULA + "'")).isEqualTo(3);
    }

    @Test
    void deshacerElBorradoDevuelveLaFichaCompletaSinPisarUnaNueva() {
        enTransaccion(() -> servicio.actualizar(CEDULA, "Cliente Sintético", "3000000000", "Tipo 2",
                LocalDate.of(1990, 5, 4), false));
        em.clear();
        List<Cliente> seleccion = List.copyOf(clientes.findAll());
        em.clear();
        enTransaccion(() -> servicio.eliminar(seleccion));
        enTransaccion(() -> servicio.crear(OTRA, "Creado Después"));
        em.clear();

        int restaurados = enTransaccion(() -> servicio.restaurarEliminados(seleccion));
        em.clear();

        assertThat(restaurados).isEqualTo(1);
        Cliente vuelto = clientes.findById(CEDULA).orElseThrow();
        assertThat(vuelto.getTelefono()).isEqualTo("3000000000");
        assertThat(vuelto.getEtiqueta()).isEqualTo("Tipo 2");
        assertThat(vuelto.getCumpleanos()).isEqualTo(LocalDate.of(1990, 5, 4));
        assertThat(clientes.findById(OTRA).orElseThrow().getNombre()).isEqualTo("Creado Después");
        assertThat(contar("SELECT COUNT(*) FROM gastos")).isEqualTo(4);
    }

    @Test
    void cargarLaListaDevuelveTodosLosClientes() {
        assertThat(servicio.listarTodos()).extracting(Cliente::getCedula).containsExactlyInAnyOrder(CEDULA, OTRA);
    }

    // ---------- editar nombre ----------

    @Test
    void corregirElNombreLlegaALaPapeleraYSoloAEsaCedula() {
        assertThat(servicio.contarGastosPorCorregir(CEDULA, "Cliente Sintético")).isEqualTo(2);

        ClienteService.ResultadoEdicion r = enTransaccion(
                () -> servicio.actualizarNombre(CEDULA, "  Cliente   Sintético ", true));
        em.clear();

        assertThat(r.gastosCorregidos()).isEqualTo(2);
        assertThat(nombreDelGasto(1)).isEqualTo("Cliente Sintético");
        assertThat(nombreDelGasto(3)).isEqualTo("Cliente Sintético");
        assertThat(nombreDelGasto(4)).isEqualTo("Otro Sintético");
        verify(auditoria).registrarCambioGasto(eq("CORREGIR_NOMBRE_CLIENTE"), anyString());
    }

    @Test
    void cambiarElNombreSinCorregirGastosDejaLosGastosIgual() {
        ClienteService.ResultadoEdicion r = enTransaccion(
                () -> servicio.actualizarNombre(CEDULA, "Nombre Nuevo", false));
        em.clear();

        assertThat(r.gastosCorregidos()).isZero();
        assertThat(clientes.findById(CEDULA).orElseThrow().getNombre()).isEqualTo("Nombre Nuevo");
        assertThat(nombreDelGasto(1)).isEqualTo("Cliente Sintetico");
        verify(auditoria, never()).registrarCambioGasto(anyString(), anyString());
    }

    @Test
    void editarUnClienteQueYaNoExisteAvisa() {
        assertThatThrownBy(() -> servicio.actualizarNombre("90000099", "Alguien", false))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("El cliente ya no existe. Cierra esta ventana y actualiza la lista.");
    }

    @Test
    void crearConCedulaRepetidaSeRechaza() {
        assertThatThrownBy(() -> servicio.crear("90.000.001", "Repetido"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageStartingWith("Ya existe un cliente con la cédula " + CEDULA);
    }

    // ---------- apoyo ----------

    private void enTransaccion(Runnable accion) {
        enTransaccion(() -> {
            accion.run();
            return null;
        });
    }

    private <T> T enTransaccion(Supplier<T> accion) {
        em.getTransaction().begin();
        try {
            T r = accion.get();
            em.getTransaction().commit();
            return r;
        } catch (RuntimeException e) {
            em.getTransaction().rollback();
            throw e;
        }
    }

    private static Cliente cliente(String cedula, String nombre) {
        Cliente c = new Cliente();
        c.setCedula(cedula);
        c.setNombre(nombre);
        return c;
    }

    private void gasto(long id, String cedula, String nombre, boolean enPapelera) {
        em.createNativeQuery("INSERT INTO gastos (id, cantidad, fecha, hora, producto, valor_total, valor_unitario,"
                        + " categoria_id, subcategoria_id, usuario_id, cedula, nombre_persona, fecha_eliminacion)"
                        + " VALUES (:id, 1, '2026-12-05', '12:00', 'Producto', 1000, 1000, 1, 1, 1, :cedula, :nombre, :papelera)")
                .setParameter("id", id)
                .setParameter("cedula", cedula)
                .setParameter("nombre", nombre)
                .setParameter("papelera", enPapelera ? "2026-12-06 10:00:00" : null)
                .executeUpdate();
    }

    private String nombreDelGasto(long id) {
        return (String) em.createNativeQuery("SELECT nombre_persona FROM gastos WHERE id = :id")
                .setParameter("id", id).getSingleResult();
    }

    private long contar(String sql) {
        return ((Number) em.createNativeQuery(sql).getSingleResult()).longValue();
    }
}
