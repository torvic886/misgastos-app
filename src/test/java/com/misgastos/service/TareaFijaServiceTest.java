package com.misgastos.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.misgastos.MigracionesBase;
import com.misgastos.model.Categoria;
import com.misgastos.model.Gasto;
import com.misgastos.model.LocalDateConverter;
import com.misgastos.model.LocalDateTimeConverter;
import com.misgastos.model.Subcategoria;
import com.misgastos.model.Tarea;
import com.misgastos.model.TareaFija;
import com.misgastos.model.TareaFija.Frecuencia;
import com.misgastos.model.Usuario;
import com.misgastos.repository.CategoriaRepository;
import com.misgastos.repository.GastoRepository;
import com.misgastos.repository.SubcategoriaRepository;
import com.misgastos.repository.TareaFijaRepository;
import com.misgastos.repository.TareaRepository;
import com.misgastos.repository.UsuarioRepository;
import com.misgastos.service.TareaFijaService.Datos;
import com.misgastos.service.TareaFijaService.GastoPedido;
import com.misgastos.service.TareaFijaService.Periodo;
import jakarta.persistence.EntityManager;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;
import org.hibernate.SessionFactory;
import org.hibernate.cfg.Configuration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.data.jpa.repository.support.JpaRepositoryFactory;

/**
 * Tareas fijas (DEC-068, TAR-011 a TAR-017). Base SQLite temporal (plantilla + migraciones hasta V27) con
 * usuarios y categorías inventados; el registro del gasto se simula. Nunca la base real.
 */
class TareaFijaServiceTest {

    @TempDir
    Path carpeta;

    private SessionFactory fabrica;
    private EntityManager em;
    private SesionActual sesion;
    private TareaFijaService servicio;
    private TareaService tareas;
    private GastoService gastoService;
    private GastoRepository gastos;
    private Long ana;
    private Long beto;
    private Long servicios;
    private Long energia;

    @BeforeEach
    void preparar() throws Exception {
        Path db = carpeta.resolve("fijas.db");
        try (InputStream plantilla = getClass().getResourceAsStream("/plantilla/misgastos.db")) {
            Files.copy(plantilla, db);
        }
        MigracionesBase.aplicar(db);
        fabrica = new Configuration().addAnnotatedClass(Usuario.class).addAnnotatedClass(Tarea.class)
                .addAnnotatedClass(TareaFija.class).addAnnotatedClass(Categoria.class)
                .addAnnotatedClass(Subcategoria.class)
                .addAttributeConverter(LocalDateConverter.class).addAttributeConverter(LocalDateTimeConverter.class)
                .setProperty("hibernate.connection.url", "jdbc:sqlite:" + db.toString().replace('\\', '/'))
                .setProperty("hibernate.dialect", "org.hibernate.community.dialect.SQLiteDialect")
                .setProperty("hibernate.physical_naming_strategy",
                        "org.hibernate.boot.model.naming.CamelCaseToUnderscoresNamingStrategy")
                .setProperty("hibernate.implicit_naming_strategy",
                        "org.springframework.boot.hibernate.SpringImplicitNamingStrategy")
                .setProperty("hibernate.hbm2ddl.auto", "none")
                .buildSessionFactory();
        em = fabrica.createEntityManager();
        JpaRepositoryFactory repos = new JpaRepositoryFactory(em);
        em.getTransaction().begin();
        ana = usuario("fija_sintetica_ana", "USUARIO");
        beto = usuario("fija_sintetico_beto", "USUARIO");
        Categoria c = new Categoria();
        c.setNombre("Servicios sintéticos");
        em.persist(c);
        Subcategoria s = new Subcategoria();
        s.setNombre("Energía sintética");
        s.setCategoria(c);
        em.persist(s);
        servicios = c.getId();
        energia = s.getId();
        em.getTransaction().commit();
        sesion = new SesionActual();
        sesion.iniciar(ana, "x");
        AuditoriaService auditoria = mock(AuditoriaService.class);
        tareas = new TareaService(repos.getRepository(TareaRepository.class),
                repos.getRepository(UsuarioRepository.class), sesion, auditoria);
        gastoService = mock(GastoService.class);
        gastos = mock(GastoRepository.class);
        servicio = new TareaFijaService(repos.getRepository(TareaFijaRepository.class),
                repos.getRepository(TareaRepository.class), repos.getRepository(UsuarioRepository.class),
                repos.getRepository(CategoriaRepository.class), repos.getRepository(SubcategoriaRepository.class),
                gastos, gastoService, tareas, sesion, auditoria);
    }

    @AfterEach
    void cerrar() {
        em.close();
        fabrica.close();
    }

    private Long usuario(String nombre, String rol) {
        Usuario u = new Usuario();
        u.setUsername(nombre);
        u.setPassword("x");
        u.setRol(rol);
        em.persist(u);
        return u.getId();
    }

    private <T> T enTransaccion(Supplier<T> accion) {
        em.getTransaction().begin();
        try {
            T r = accion.get();
            em.getTransaction().commit();
            em.clear();
            return r;
        } catch (RuntimeException e) {
            em.getTransaction().rollback();
            em.clear();
            throw e;
        }
    }

    private TareaFija fija(String nombre, Frecuencia f, int dia, Integer mes, boolean pago) {
        return enTransaccion(() -> servicio.crear(new Datos(nombre, null, f, dia, mes, null, null, 3,
                pago ? servicios : null, pago ? energia : null)));
    }

    /** Cambia la fecha de creación para simular que la tarea fija ya existía antes. */
    private void creadaEl(TareaFija f, LocalDate fecha) {
        enTransaccion(() -> {
            em.find(TareaFija.class, f.getId()).setCreadaEn(fecha.atStartOfDay());
            return null;
        });
    }

    private List<Tarea> deLaFija(TareaFija f) {
        return enTransaccion(tareas::todas).stream().filter(t -> f.getId().equals(t.getTareaFijaId())).toList();
    }

    // ==================== FECHAS ====================

    @Test
    void laFechaLimiteDeCadaFrecuenciaYLosDiasQueNoExisten() {
        Periodo feb = TareaFijaService.periodo(Frecuencia.MES, LocalDate.of(2027, 2, 10));
        assertEquals("2027-02", feb.clave());
        assertEquals(LocalDate.of(2027, 2, 28), TareaFijaService.fechaLimite(Frecuencia.MES, 31, null, feb));
        Periodo abril = TareaFijaService.periodo(Frecuencia.MES, LocalDate.of(2027, 4, 1));
        assertEquals(LocalDate.of(2027, 4, 30), TareaFijaService.fechaLimite(Frecuencia.MES, 31, null, abril));

        Periodo q1 = TareaFijaService.periodo(Frecuencia.QUINCENA, LocalDate.of(2027, 1, 3));
        Periodo q2 = TareaFijaService.periodo(Frecuencia.QUINCENA, LocalDate.of(2027, 1, 20));
        assertEquals("2027-01-Q1", q1.clave());
        assertEquals("2027-01-Q2", q2.clave());
        assertEquals(LocalDate.of(2027, 1, 5), TareaFijaService.fechaLimite(Frecuencia.QUINCENA, 5, null, q1));
        assertEquals(LocalDate.of(2027, 1, 20), TareaFijaService.fechaLimite(Frecuencia.QUINCENA, 5, null, q2));
        Periodo q2feb = TareaFijaService.periodo(Frecuencia.QUINCENA, LocalDate.of(2027, 2, 20));
        assertEquals(LocalDate.of(2027, 2, 28), TareaFijaService.fechaLimite(Frecuencia.QUINCENA, 15, null, q2feb),
                "16 + 14 no existe en febrero: último día");

        Periodo semana = TareaFijaService.periodo(Frecuencia.SEMANA, LocalDate.of(2027, 1, 6)); // miércoles
        assertEquals(LocalDate.of(2027, 1, 4), semana.desde());
        assertEquals(LocalDate.of(2027, 1, 8), TareaFijaService.fechaLimite(Frecuencia.SEMANA, 5, null, semana),
                "viernes");

        Periodo anio = TareaFijaService.periodo(Frecuencia.ANIO, LocalDate.of(2028, 6, 1));
        assertEquals("2028", anio.clave());
        assertEquals(LocalDate.of(2028, 2, 29), TareaFijaService.fechaLimite(Frecuencia.ANIO, 29, 2, anio));
        assertEquals(LocalDate.of(2027, 2, 28), TareaFijaService.fechaLimite(Frecuencia.ANIO, 29, 2,
                TareaFijaService.periodo(Frecuencia.ANIO, LocalDate.of(2027, 1, 1))));
    }

    // ==================== CREACIÓN AUTOMÁTICA ====================

    @Test
    void creaUnaSolaVezPorPeriodoYSoloElActual() {
        TareaFija arriendo = fija("Pagar arriendo", Frecuencia.MES, 5, null, false);
        creadaEl(arriendo, LocalDate.of(2026, 1, 1));
        LocalDate enero = LocalDate.of(2027, 1, 2);
        assertEquals(1, enTransaccion(() -> servicio.crearPeriodosPendientes(enero)));
        assertEquals(0, enTransaccion(() -> servicio.crearPeriodosPendientes(enero)), "no se repite");
        List<Tarea> creadas = deLaFija(arriendo);
        assertEquals(1, creadas.size(), "tras meses cerrado, solo el periodo actual");
        Tarea t = creadas.get(0);
        assertEquals("2027-01", t.getPeriodo());
        assertEquals(LocalDate.of(2027, 1, 5), t.getFechaLimite());
        assertEquals("Pagar arriendo · enero 2027", t.getTitulo());
        assertEquals(ana, t.getResponsable().getId());

        assertEquals(1, enTransaccion(() -> servicio.crearPeriodosPendientes(LocalDate.of(2027, 2, 1))));
        List<Tarea> dos = deLaFija(arriendo);
        assertEquals(2, dos.size());
        assertTrue(dos.stream().allMatch(Tarea::esPendiente), "la de enero sigue pendiente (vencida)");

        enTransaccion(() -> servicio.pausar(arriendo.getId(), true));
        assertEquals(0, enTransaccion(() -> servicio.crearPeriodosPendientes(LocalDate.of(2027, 3, 1))),
                "pausada no crea");
    }

    @Test
    void siSeCreaConElDiaYaPasadoEmpiezaElPeriodoSiguiente() {
        TareaFija f = fija("Pagar internet", Frecuencia.MES, 5, null, false);
        creadaEl(f, LocalDate.of(2027, 1, 18));
        assertEquals(0, enTransaccion(() -> servicio.crearPeriodosPendientes(LocalDate.of(2027, 1, 18))));
        assertEquals(1, enTransaccion(() -> servicio.crearPeriodosPendientes(LocalDate.of(2027, 2, 1))));
    }

    // ==================== CAMBIOS ====================

    @Test
    void editarNoTocaLoYaCreadoYBorrarConHistorialSoloPausa() {
        TareaFija f = fija("Pagar arriendo", Frecuencia.MES, 5, null, false);
        creadaEl(f, LocalDate.of(2026, 1, 1));
        enTransaccion(() -> servicio.crearPeriodosPendientes(LocalDate.of(2027, 1, 2)));
        enTransaccion(() -> servicio.editar(f.getId(), new Datos("Pagar arriendo", null, Frecuencia.MES, 10, null,
                beto, null, 3, null, null)));
        assertEquals(LocalDate.of(2027, 1, 5), deLaFija(f).get(0).getFechaLimite(), "enero no cambia");
        enTransaccion(() -> servicio.crearPeriodosPendientes(LocalDate.of(2027, 2, 1)));
        Tarea febrero = deLaFija(f).stream().filter(t -> "2027-02".equals(t.getPeriodo())).findFirst().orElseThrow();
        assertEquals(LocalDate.of(2027, 2, 10), febrero.getFechaLimite(), "desde el siguiente periodo");
        assertEquals(beto, febrero.getResponsable().getId());

        assertFalse(enTransaccion(() -> servicio.borrar(f.getId())), "con historial solo se pausa");
        assertFalse(enTransaccion(() -> servicio.buscar(f.getId())).orElseThrow().getActiva());

        TareaFija nueva = fija("Sin periodos", Frecuencia.ANIO, 30, 4, false);
        assertTrue(enTransaccion(() -> servicio.borrar(nueva.getId())), "sin periodos se borra");

        sesion.iniciar(beto, "x");
        assertThrows(IllegalStateException.class, () -> enTransaccion(() -> servicio.pausar(f.getId(), false)),
                "beto no la creó ni es administrador");
    }

    @Test
    void validaLoObligatorio() {
        assertThrows(IllegalArgumentException.class, () -> fija(" ", Frecuencia.MES, 5, null, false));
        assertThrows(IllegalArgumentException.class, () -> fija("X", Frecuencia.SEMANA, 8, null, false));
        assertThrows(IllegalArgumentException.class, () -> fija("X", Frecuencia.QUINCENA, 16, null, false));
        assertThrows(IllegalArgumentException.class, () -> fija("X", Frecuencia.ANIO, 1, null, false));
        assertThrows(IllegalArgumentException.class, () -> enTransaccion(() -> servicio.crear(new Datos("X", null,
                Frecuencia.MES, 1, null, null, null, 3, servicios, null))), "categoría sin subcategoría");
    }

    // ==================== HACERLA CON GASTO ====================

    @Test
    void yaLoHiceRegistraElGastoYSiFallaLaTareaSiguePendiente() {
        TareaFija f = fija("Recibo de energía", Frecuencia.MES, 21, null, true);
        creadaEl(f, LocalDate.of(2026, 1, 1));
        enTransaccion(() -> servicio.crearPeriodosPendientes(LocalDate.of(2027, 1, 2)));
        Tarea t = deLaFija(f).get(0);
        GastoPedido pedido = new GastoPedido(new BigDecimal("480000"), servicios, energia, LocalDate.of(2027, 1, 20));

        when(gastoService.registrarGasto(anyLong(), anyLong(), anyLong(), anyString(), anyInt(), any(), anyString(),
                isNull(), isNull(), any(LocalDate.class))).thenThrow(new RuntimeException("falla simulada"));
        assertThrows(RuntimeException.class, () -> enTransaccion(() -> servicio.hacer(t.getId(), pedido)));
        assertTrue(deLaFija(f).get(0).esPendiente(), "sin gasto no queda hecha");

        Gasto g = mock(Gasto.class);
        when(g.getId()).thenReturn(77L);
        when(gastoService.registrarGasto(anyLong(), anyLong(), anyLong(), anyString(), anyInt(), any(), anyString(),
                isNull(), isNull(), any(LocalDate.class))).thenReturn(g);
        Tarea hecha = enTransaccion(() -> servicio.hacer(t.getId(), pedido));
        assertFalse(hecha.esPendiente());
        verify(gastoService, org.mockito.Mockito.atLeastOnce()).registrarGasto(eq(ana), eq(servicios), eq(energia),
                eq("Recibo de energía"), eq(1), eq(new BigDecimal("480000")), anyString(), isNull(), isNull(),
                eq(LocalDate.of(2027, 1, 20)));
        assertEquals(77L, deLaFija(f).get(0).getGastoId());

        when(gastos.findById(77L)).thenReturn(Optional.of(g));
        when(g.getValorTotal()).thenReturn(new BigDecimal("480000"));
        assertEquals(new BigDecimal("480000"), enTransaccion(() -> servicio.valorAnterior(f.getId())).orElseThrow());
    }

    @Test
    void soloMarcarHechoNoRegistraGastoYElHistorialMarcaATiempoOTarde() {
        TareaFija f = fija("Pagar internet", Frecuencia.MES, 28, null, false);
        creadaEl(f, LocalDate.of(2026, 1, 1));
        enTransaccion(() -> servicio.crearPeriodosPendientes(LocalDate.of(2027, 1, 2)));
        Tarea enero = deLaFija(f).get(0);
        enTransaccion(() -> servicio.hacer(enero.getId(), null));
        verify(gastoService, never()).registrarGasto(anyLong(), anyLong(), anyLong(), anyString(), anyInt(), any(),
                anyString(), any(), any(), any(LocalDate.class));
        assertNull(deLaFija(f).get(0).getGastoId());

        enTransaccion(() -> servicio.crearPeriodosPendientes(LocalDate.of(2027, 2, 1)));
        var filas = enTransaccion(() -> servicio.filas(LocalDate.of(2027, 3, 5), 4));
        var fila = filas.stream().filter(x -> x.fija().getId().equals(f.getId())).findFirst().orElseThrow();
        assertEquals(List.of(TareaFijaService.Punto.A_TIEMPO, TareaFijaService.Punto.TARDE), fila.historial(),
                "enero hecha antes de su fecha límite y febrero vencida sin hacer");
        assertNull(fila.actual(), "marzo aún no se ha creado en esta prueba");
    }

    // ==================== EXPORTAR E IMPORTAR (TAR-018) ====================

    @Test
    void elArchivoVaYVuelveIgualYConTextosRaros() {
        var c = new ArchivoTareas.Contenido(
                List.of(new ArchivoTareas.FijaArchivo("Recibo\tde energía", "línea 1\nlínea 2 \\ fin",
                        Frecuencia.ANIO, 30, 4, "fija_sintetica_ana", com.misgastos.model.Tarea.Prioridad.ALTA, 7,
                        "Servicios sintéticos", "Energía sintética", false)),
                List.of(new ArchivoTareas.TareaArchivo("Llamar", null, "fija_sintetico_beto", LocalDate.of(2027, 1, 5),
                        java.time.LocalTime.of(9, 30), com.misgastos.model.Tarea.Prioridad.NORMAL, 3, null, null)));
        assertEquals(c, ArchivoTareas.leer(ArchivoTareas.escribir(c)));
        assertThrows(IllegalArgumentException.class, () -> ArchivoTareas.leer("EXPENSEFLOW-PLANO\t1\n"));
        var e = assertThrows(IllegalArgumentException.class,
                () -> ArchivoTareas.leer(ArchivoTareas.CABECERA + "\nFIJA\tsolo dos\n"));
        assertTrue(e.getMessage().startsWith("Línea 2"));
    }

    @Test
    void importarCargaSinDuplicarYAvisaLoQueNoExiste() {
        TareaFija arriendo = fija("Pagar arriendo", Frecuencia.MES, 5, null, false);
        creadaEl(arriendo, LocalDate.of(2026, 1, 1));
        fija("Recibo de energía", Frecuencia.MES, 21, null, true);
        enTransaccion(() -> servicio.crearPeriodosPendientes(LocalDate.of(2027, 1, 2)));
        enTransaccion(() -> tareas.crear(new TareaService.Datos("Llamar al técnico", null, beto,
                LocalDate.of(2027, 1, 8), null, null, 3)));
        String texto = ArchivoTareas.escribir(enTransaccion(servicio::exportar));
        var leido = ArchivoTareas.leer(texto);
        assertEquals(2, leido.fijas().size());
        assertEquals(3, leido.tareas().size(), "enero del arriendo, enero de la energía y la tarea suelta");

        var otra = enTransaccion(() -> servicio.importar(leido));
        assertEquals(0, otra.fijasNuevas(), "en la misma base no duplica");
        assertEquals(2, otra.fijasExistentes());
        assertEquals(0, otra.tareasNuevas());
        assertEquals(3, otra.tareasExistentes());

        var ajeno = new ArchivoTareas.Contenido(
                List.of(new ArchivoTareas.FijaArchivo("Pagar internet", null, Frecuencia.MES, 28, null, "no_existe",
                        com.misgastos.model.Tarea.Prioridad.NORMAL, 3, "Categoría inexistente", "Nada", true)),
                List.of(new ArchivoTareas.TareaArchivo("Pagar internet · enero 2027", null, "no_existe",
                        LocalDate.of(2027, 1, 28), null, com.misgastos.model.Tarea.Prioridad.NORMAL, 3,
                        "Pagar internet", "2027-01")));
        var r = enTransaccion(() -> servicio.importar(ajeno));
        assertEquals(1, r.fijasNuevas());
        assertEquals(1, r.tareasNuevas());
        assertEquals(3, r.avisos().size(), "dos usuarios inexistentes y una categoría");
        TareaFija internet = enTransaccion(() -> servicio.filas(LocalDate.of(2027, 1, 2), 4)).stream()
                .map(TareaFijaService.Fila::fija).filter(f -> f.getNombre().equals("Pagar internet")).findFirst()
                .orElseThrow();
        assertEquals(ana, internet.getResponsable().getId(), "queda a nombre de quien importa");
        assertFalse(internet.esPago());
        assertEquals(0, enTransaccion(() -> servicio.crearPeriodosPendientes(LocalDate.of(2027, 1, 2))),
                "el periodo importado no se vuelve a crear");
    }
}
