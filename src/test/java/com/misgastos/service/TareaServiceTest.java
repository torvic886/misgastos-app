package com.misgastos.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

import com.misgastos.MigracionesBase;
import com.misgastos.model.LocalDateConverter;
import com.misgastos.model.LocalDateTimeConverter;
import com.misgastos.model.Tarea;
import com.misgastos.model.Tarea.Prioridad;
import com.misgastos.model.Usuario;
import com.misgastos.repository.TareaRepository;
import com.misgastos.repository.UsuarioRepository;
import com.misgastos.service.TareaService.Datos;
import com.misgastos.service.TareaService.Situacion;
import jakarta.persistence.EntityManager;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.function.Supplier;
import org.hibernate.SessionFactory;
import org.hibernate.cfg.Configuration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.data.jpa.repository.support.JpaRepositoryFactory;

/**
 * Tareas con avisos (DEC-067, TAR-001 a TAR-009). Base SQLite temporal (plantilla + migraciones hasta V26)
 * con usuarios inventados; nunca la base real.
 */
class TareaServiceTest {

    @TempDir
    Path carpeta;

    private SessionFactory fabrica;
    private EntityManager em;
    private SesionActual sesion;
    private TareaService servicio;
    private Long general;
    private Long admin;
    private Long ana;
    private Long beto;

    @BeforeEach
    void preparar() throws Exception {
        Path db = carpeta.resolve("tareas.db");
        try (InputStream plantilla = getClass().getResourceAsStream("/plantilla/misgastos.db")) {
            Files.copy(plantilla, db);
        }
        MigracionesBase.aplicar(db);
        fabrica = new Configuration().addAnnotatedClass(Usuario.class).addAnnotatedClass(Tarea.class)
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
        general = usuario("tar_sintetico_general", "ADMIN_GENERAL");
        admin = usuario("tar_sintetico_admin", "ADMINISTRADOR");
        ana = usuario("tar_sintetica_ana", "USUARIO");
        beto = usuario("tar_sintetico_beto", "USUARIO");
        em.getTransaction().commit();
        sesion = new SesionActual();
        servicio = new TareaService(repos.getRepository(TareaRepository.class),
                repos.getRepository(UsuarioRepository.class), sesion, mock(AuditoriaService.class));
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

    private void como(Long id) {
        sesion.iniciar(id, "x");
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

    private Tarea crear(String titulo, Long responsable, LocalDate limite, LocalTime hora, Prioridad p, int aviso) {
        return enTransaccion(() -> servicio.crear(new Datos(titulo, null, responsable, limite, hora, p, aviso)));
    }

    // ==================== TAR-007 ====================

    @Test
    void elAvisoCaeSiempreDeLunesAJueves() {
        // Diciembre de 2026: lunes 21 a domingo 27
        assertEquals(LocalDate.of(2026, 12, 17), TareaService.fechaAviso(LocalDate.of(2026, 12, 21), 3), "vie → jue");
        assertEquals(LocalDate.of(2026, 12, 17), TareaService.fechaAviso(LocalDate.of(2026, 12, 22), 3), "sáb → jue");
        assertEquals(LocalDate.of(2026, 12, 17), TareaService.fechaAviso(LocalDate.of(2026, 12, 23), 3), "dom → jue");
        assertEquals(LocalDate.of(2026, 12, 21), TareaService.fechaAviso(LocalDate.of(2026, 12, 24), 3));
        assertEquals(LocalDate.of(2026, 12, 22), TareaService.fechaAviso(LocalDate.of(2026, 12, 25), 3));
        assertEquals(LocalDate.of(2026, 12, 24), TareaService.fechaAviso(LocalDate.of(2026, 12, 27), 3));
        assertEquals(LocalDate.of(2026, 12, 24), TareaService.fechaAviso(LocalDate.of(2026, 12, 26), 0),
                "vence sábado sin días de aviso: avisa el jueves");
        for (int dia = 1; dia <= 31; dia++) {
            for (int aviso : TareaService.DIAS_AVISO) {
                int semana = TareaService.fechaAviso(LocalDate.of(2026, 12, dia), aviso).getDayOfWeek().getValue();
                assertTrue(semana <= 4, "día " + dia + ", aviso " + aviso);
            }
        }
    }

    // ==================== TAR-001, TAR-002 ====================

    @Test
    void venceAlPasarSuHoraOAlTerminarElDia() {
        LocalDate hoy = LocalDate.of(2026, 12, 21);
        Tarea sinHora = new Tarea();
        sinHora.setFechaLimite(hoy);
        sinHora.setAvisoDias(3);
        assertFalse(TareaService.vencida(sinHora, hoy.atTime(23, 59)));
        assertTrue(TareaService.vencida(sinHora, hoy.plusDays(1).atStartOfDay()));
        assertEquals(Situacion.HOY, TareaService.situacion(sinHora, hoy.atTime(10, 0)));

        Tarea conHora = new Tarea();
        conHora.setFechaLimite(hoy);
        conHora.setHoraLimite(LocalTime.of(18, 0));
        conHora.setAvisoDias(3);
        assertFalse(TareaService.vencida(conHora, hoy.atTime(17, 59)));
        assertTrue(TareaService.vencida(conHora, hoy.atTime(18, 0)));
        conHora.setEstado(Tarea.HECHA);
        assertFalse(TareaService.vencida(conHora, hoy.atTime(20, 0)), "una hecha nunca está vencida");
    }

    @Test
    void creaConLoObligatorioYQuedaANombreDeQuienLaCrea() {
        como(ana);
        LocalDate fecha = LocalDate.now().plusDays(10);
        assertThrows(IllegalArgumentException.class, () -> crear("  ", null, fecha, null, null, 3));
        assertThrows(IllegalArgumentException.class, () -> crear("Pagar", null, null, null, null, 3));
        assertThrows(IllegalArgumentException.class, () -> crear("x".repeat(121), null, fecha, null, null, 3));
        assertThrows(IllegalArgumentException.class, () -> crear("Pagar", null, fecha, null, null, 2));

        Tarea t = crear("  Pagar arriendo ", null, fecha, null, null, 3);
        assertEquals("Pagar arriendo", t.getTitulo());
        assertEquals(ana, t.getResponsable().getId(), "sin responsable queda a su nombre");
        assertEquals(ana, t.getCreadaPor().getId());
        assertEquals(Prioridad.NORMAL, t.getPrioridad());
        assertEquals(Tarea.PENDIENTE, t.getEstado());

        Tarea asignada = crear("Lectura de contadores", beto, fecha, LocalTime.of(18, 0), Prioridad.MEDIA, 1);
        assertEquals(beto, asignada.getResponsable().getId(), "puede asignarla a otro usuario");
        assertEquals(2, enTransaccion(servicio::todas).size(), "todos ven todas");
    }

    // ==================== TAR-005, TAR-006 ====================

    @Test
    void soloElCreadorOUnAdministradorEditaYBorraYElResponsableTambienCierra() {
        como(ana);
        Tarea t = crear("Revisar caja", beto, LocalDate.now().plusDays(5), null, null, 3);
        Datos cambio = new Datos("Revisar caja fuerte", null, beto, LocalDate.now().plusDays(6), null, null, 3);

        como(beto);
        assertThrows(IllegalStateException.class, () -> enTransaccion(() -> servicio.editar(t.getId(), cambio)),
                "el responsable no la edita");
        assertThrows(IllegalStateException.class, () -> enTransaccion(() -> {
            servicio.borrar(t.getId());
            return null;
        }));
        Tarea hecha = enTransaccion(() -> servicio.marcarHecha(t.getId()));
        assertEquals(Tarea.HECHA, hecha.getEstado(), "el responsable sí la cierra");
        assertEquals(beto, hecha.getHechaPor().getId());
        assertNotNull(hecha.getHechaEn());

        como(general);
        assertThrows(IllegalStateException.class, () -> enTransaccion(() -> {
            servicio.borrar(t.getId());
            return null;
        }), "una hecha no se borra");
        Tarea reabierta = enTransaccion(() -> servicio.reabrir(t.getId()));
        assertEquals(Tarea.PENDIENTE, reabierta.getEstado());
        assertNull(reabierta.getHechaPor());

        como(admin);
        assertEquals("Revisar caja fuerte", enTransaccion(() -> servicio.editar(t.getId(), cambio)).getTitulo());
        como(ana);
        enTransaccion(() -> {
            servicio.borrar(t.getId());
            return null;
        });
        assertTrue(enTransaccion(servicio::todas).isEmpty(), "quien la creó la borra");
    }

    // ==================== TAR-008 ====================

    @Test
    void avisaLasPropiasLasAltaDeLosDemasYAlGeneralLasVencidasDeTodos() {
        LocalDate hoy = LocalDate.now();
        LocalDateTime ahora = hoy.atTime(12, 0);
        como(ana);
        crear("De Ana, hoy", ana, hoy, null, null, 3);
        crear("De Ana, dentro de un mes", ana, hoy.plusDays(30), null, null, 3);
        crear("De Beto, normal, hoy", beto, hoy, null, null, 3);
        crear("De Beto, alta, hoy", beto, hoy, null, Prioridad.ALTA, 3);
        crear("De Beto, vencida ayer", beto, hoy.minusDays(1), null, null, 3);

        var deAna = enTransaccion(() -> servicio.avisos(ana, ahora));
        assertEquals(2, deAna.lista().size(), "la suya de hoy y la Alta de Beto");
        assertEquals(0, deAna.vencidas());

        var deBeto = enTransaccion(() -> servicio.avisos(beto, ahora));
        assertEquals(3, deBeto.lista().size());
        assertEquals(1, deBeto.vencidas());
        assertEquals(Situacion.VENCIDA, deBeto.lista().get(0).situacion(), "las vencidas primero");

        var delGeneral = enTransaccion(() -> servicio.avisos(general, ahora));
        assertEquals(2, delGeneral.lista().size(), "la Alta de Beto y la vencida de Beto");
        assertEquals(1, delGeneral.vencidas());
        assertFalse(delGeneral.lista().stream().anyMatch(TareaService.Aviso::propia));
    }

    // ==================== TAR-010 ====================

    @Test
    void elCirculoCuentaSiempreLasPendientesYTomaElColorDeLaMasUrgente() {
        LocalDate hoy = LocalDate.now();
        LocalDateTime ahora = hoy.atTime(12, 0);
        como(ana);
        crear("De Ana, dentro de un mes", ana, hoy.plusDays(30), null, null, 3);
        crear("De Ana, dentro de dos meses", ana, hoy.plusDays(60), null, null, 3);
        var i = enTransaccion(() -> servicio.insignia(ana, ahora));
        assertEquals(2, i.total(), "aunque ninguna esté en aviso");
        assertEquals(TareaService.Nivel.AL_DIA, i.nivel());

        crear("De Beto, alta, hoy", beto, hoy, null, Prioridad.ALTA, 3);
        i = enTransaccion(() -> servicio.insignia(ana, ahora));
        assertEquals(3, i.total(), "suma la Alta de Beto que le avisa");
        assertEquals(TareaService.Nivel.AVISO, i.nivel());

        crear("De Ana, vencida", ana, hoy.minusDays(2), null, null, 3);
        i = enTransaccion(() -> servicio.insignia(ana, ahora));
        assertEquals(4, i.total());
        assertEquals(TareaService.Nivel.VENCIDA, i.nivel());

        assertEquals(0, enTransaccion(() -> servicio.insignia(general, ahora.minusDays(10))).total(),
                "sin pendientes propias ni avisos no hay círculo");
    }
}
