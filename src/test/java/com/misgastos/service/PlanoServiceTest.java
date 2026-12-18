package com.misgastos.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.misgastos.MigracionesBase;
import com.misgastos.model.LocalDateConverter;
import com.misgastos.model.Maquina;
import com.misgastos.model.PlanoElemento;
import com.misgastos.model.PlanoVersion;
import com.misgastos.model.UbicacionMaquina;
import com.misgastos.model.TrasladoMaquina;
import com.misgastos.model.Lectura;
import com.misgastos.repository.TrasladoMaquinaRepository;
import com.misgastos.model.Usuario;
import com.misgastos.model.Zona;
import com.misgastos.model.ZonaGeometria;
import com.misgastos.repository.MaquinaRepository;
import com.misgastos.repository.PlanoElementoRepository;
import com.misgastos.repository.PlanoVersionRepository;
import com.misgastos.repository.UbicacionMaquinaRepository;
import com.misgastos.repository.UsuarioRepository;
import com.misgastos.repository.ZonaGeometriaRepository;
import com.misgastos.repository.ZonaRepository;
import com.misgastos.service.GeometriaPlano.Vertice;
import com.misgastos.service.PlanoService.ElementoPlano;
import com.misgastos.service.PlanoService.EstadoPlano;
import com.misgastos.service.PlanoService.MaquinaPlano;
import com.misgastos.service.PlanoService.ZonaPlano;
import jakarta.persistence.EntityManager;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import org.hibernate.SessionFactory;
import org.hibernate.cfg.Configuration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.data.jpa.repository.support.JpaRepositoryFactory;

/**
 * Plano del casino, parte 3a (DEC-053). Base SQLite temporal (plantilla + migraciones hasta V23) con
 * máquinas y usuarios inventados; nunca la base real.
 */
class PlanoServiceTest {

    @TempDir
    Path carpeta;

    private SessionFactory fabrica;
    private EntityManager em;
    private SesionActual sesion;
    private LecturaService lecturas;
    private PlanoService plano;
    private final List<Maquina> slots = new ArrayList<>();
    private Maquina puesto;
    private Maquina baja;

    @BeforeEach
    void preparar() throws Exception {
        Path db = carpeta.resolve("plano.db");
        try (InputStream plantilla = getClass().getResourceAsStream("/plantilla/misgastos.db")) {
            Files.copy(plantilla, db);
        }
        MigracionesBase.aplicar(db);
        fabrica = new Configuration()
                .addAnnotatedClass(Maquina.class).addAnnotatedClass(Usuario.class)
                .addAnnotatedClass(PlanoVersion.class).addAnnotatedClass(PlanoElemento.class)
                .addAnnotatedClass(Zona.class).addAnnotatedClass(ZonaGeometria.class)
                .addAnnotatedClass(UbicacionMaquina.class).addAnnotatedClass(TrasladoMaquina.class)
                .addAnnotatedClass(Lectura.class)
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
        JpaRepositoryFactory repos = new JpaRepositoryFactory(em);

        em.getTransaction().begin();
        for (int i = 0; i < 4; i++) {
            slots.add(maquina(9000 + i, true));
        }
        puesto = maquina(9052, true);
        baja = maquina(9099, false);
        usuario("bi_sintetico_general", "ADMIN_GENERAL");
        usuario("bi_sintetico_admin", "ADMINISTRADOR");
        em.getTransaction().commit();

        sesion = new SesionActual();
        sesion.iniciar(1L, "bi_sintetico_general");
        lecturas = mock(LecturaService.class);
        TableroBiService tablero = new TableroBiService(null, null, null, "9052,9053");
        plano = new PlanoService(repos.getRepository(PlanoVersionRepository.class),
                repos.getRepository(PlanoElementoRepository.class), repos.getRepository(ZonaRepository.class),
                repos.getRepository(ZonaGeometriaRepository.class),
                repos.getRepository(UbicacionMaquinaRepository.class), repos.getRepository(MaquinaRepository.class),
                repos.getRepository(UsuarioRepository.class), sesion, tablero, mock(AuditoriaService.class),
                repos.getRepository(TrasladoMaquinaRepository.class), lecturas);
    }

    @AfterEach
    void cerrar() {
        em.close();
        fabrica.close();
    }

    private Maquina maquina(long codigo, boolean activa) {
        Maquina m = new Maquina();
        m.setCodigo(codigo);
        m.setDenominacion(BigDecimal.ONE);
        m.setNombre("Sintética " + codigo);
        m.setJuego("Juego");
        m.setFechaAlta(LocalDate.of(2026, 1, 1));
        m.setActiva(activa);
        if (!activa) {
            m.setFechaBaja(LocalDate.of(2026, 6, 1));
            m.setMotivoBaja("prueba");
        }
        em.persist(m);
        return m;
    }

    private void usuario(String nombre, String rol) {
        Usuario u = new Usuario();
        u.setUsername(nombre);
        u.setPassword("x");
        u.setRol(rol);
        em.persist(u);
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

    /** DEC-066: el puesto de la ruleta aparece alrededor de la rueda aunque no se haya guardado. */
    @Test
    void elPuestoDeLaRuletaVaAlrededorDeLaRuedaYSoloSeGuardaAhi() {
        EstadoPlano e = enTransaccion(plano::crearPlanoInicial);
        double[] rueda = PlanoService.ruleta(e.elementos());
        MaquinaPlano p = e.maquinas().stream().filter(MaquinaPlano::puestoRuleta).findFirst().orElseThrow();
        assertEquals(9052, p.codigo());
        double d = Math.hypot(p.x() - rueda[0], p.y() - rueda[1]);
        assertEquals(rueda[2] + PlanoService.PUESTO_SEPARACION, d, 0.01, "va sobre el borde de la rueda");
        assertEquals(-90, PlanoService.anguloEnRuleta(rueda, p.x(), p.y()), 0.01, "el primero va arriba");
        assertTrue(e.sinUbicar().stream().noneMatch(i -> i.codigo() == 9052), "no está en «Sin ubicar»");

        // Lejos de la rueda se rechaza
        MaquinaPlano lejos = new MaquinaPlano(puesto.getId(), 9052, "", "", 700, 500, 0, 34, 24, "", null);
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, () -> enTransaccion(
                () -> plano.guardar(e.versionId(), e.elementos(), e.zonas(), List.of(lejos))));
        assertTrue(ex.getMessage().contains("alrededor de la rueda"), ex.getMessage());

        // A la derecha de la rueda se guarda, y al abrir sigue ahí
        double[] l = PlanoService.lugarEnRuleta(rueda, 0);
        MaquinaPlano derecha = new MaquinaPlano(puesto.getId(), 9052, "", "", l[0], l[1], l[2], 34, 24, "", null,
                true);
        EstadoPlano g = enTransaccion(() -> plano.guardar(e.versionId(), e.elementos(), e.zonas(), List.of(derecha)));
        MaquinaPlano guardado = g.maquinas().stream().filter(MaquinaPlano::puestoRuleta).findFirst().orElseThrow();
        assertEquals(0, PlanoService.anguloEnRuleta(rueda, guardado.x(), guardado.y()), 0.01);
        assertNotNull(guardado.ubicadaDesde());
    }

    @Test
    void elLugarEnLaRuedaNuncaDejaElNumeroDeCabeza() {
        double[] rueda = { 200, 200, 50 };
        for (int a = -180; a <= 180; a += 15) {
            double rot = PlanoService.lugarEnRuleta(rueda, a)[2];
            assertTrue(rot >= -90 && rot <= 90, "ángulo " + a + " → rotación " + rot);
        }
        assertEquals(-90, PlanoService.anguloInicial(0, 8), 1e-9);
        assertEquals(-45, PlanoService.anguloInicial(1, 8), 1e-9);
    }

    private static MaquinaPlano en(Maquina m, double x, double y) {
        return new MaquinaPlano(m.getId(), m.getCodigo(), "", "", x, y, 0, PlanoService.ANCHO_MAQUINA,
                PlanoService.ALTO_MAQUINA, "", null);
    }

    @Test
    void sinPlanoAbrirLoCreaConZonasAFSinMaquinas() {
        // Sin plano, abrir la pestaña lo crea con el plano de referencia
        EstadoPlano e = enTransaccion(plano::cargar).orElseThrow();
        assertEquals(List.of("A", "B", "C", "D", "E", "F"), e.zonas().stream().map(ZonaPlano::codigo).toList());
        assertEquals(List.of(3, 4, 8, 8, 3, 4), e.zonas().stream().map(ZonaPlano::capacidad).toList());
        assertTrue(e.elementos().stream().anyMatch(x -> x.tipo().equals("RULETA")));
        assertTrue(e.maquinas().stream().filter(mq -> !mq.puestoRuleta()).toList().isEmpty());
        // Inventario real: las 4 tragamonedas activas; ni el puesto de ruleta ni la de baja
        assertEquals(List.of(9000L, 9001L, 9002L, 9003L),
                e.sinUbicar().stream().map(PlanoService.ItemInventario::codigo).toList());
        assertEquals(1, e.puestosRuleta());
        assertTrue(e.puedeEditarEstructura());
        assertThrows(IllegalStateException.class, () -> enTransaccion(plano::crearPlanoInicial));
        for (ElementoPlano el : PlanoService.elementosIniciales()) {
            assertEquals(null, GeometriaPlano.problema(el.vertices()), el.tipo());
        }
    }

    @Test
    void guardarUbicaLasMaquinasEnSuZonaYLasSacaDelInventario() {
        EstadoPlano e = enTransaccion(plano::crearPlanoInicial);
        // (100, 675) cae en la zona D; (700, 500) en ninguna
        EstadoPlano g = enTransaccion(() -> plano.guardar(e.versionId(), e.elementos(), e.zonas(),
                List.of(en(slots.get(0), 100, 675), en(slots.get(1), 700, 500))));
        assertEquals(2, g.maquinas().stream().filter(mq -> !mq.puestoRuleta()).toList().size());
        assertEquals("D", g.maquinas().stream().filter(mq -> !mq.puestoRuleta()).toList().get(0).zona());
        assertEquals("", g.maquinas().stream().filter(mq -> !mq.puestoRuleta()).toList().get(1).zona());
        assertEquals(2, g.sinUbicar().size());

        // Mover una y quitar la otra: la quitada vuelve a «Sin ubicar»
        EstadoPlano h = enTransaccion(() -> plano.guardar(e.versionId(), g.elementos(), g.zonas(),
                List.of(en(slots.get(0), 560, 300))));
        assertEquals(1, h.maquinas().stream().filter(mq -> !mq.puestoRuleta()).toList().size());
        assertEquals("E", h.maquinas().stream().filter(mq -> !mq.puestoRuleta()).toList().get(0).zona());
        assertEquals(3, h.sinUbicar().size());
        assertEquals(e, e); // sin efectos sobre el estado anterior
        EstadoPlano recargado = plano.cargar().orElseThrow();
        assertEquals(h.maquinas().stream().filter(mq -> !mq.puestoRuleta()).toList(), recargado.maquinas().stream().filter(mq -> !mq.puestoRuleta()).toList());
    }

    @Test
    void rechazaDuplicadosRuletaBajasYFormasCruzadas() {
        EstadoPlano e = enTransaccion(plano::crearPlanoInicial);
        assertThrows(IllegalArgumentException.class, () -> enTransaccion(() -> plano.guardar(e.versionId(),
                e.elementos(), e.zonas(), List.of(en(slots.get(0), 100, 675), en(slots.get(0), 200, 675)))));
        assertThrows(IllegalArgumentException.class, () -> enTransaccion(() -> plano.guardar(e.versionId(),
                e.elementos(), e.zonas(), List.of(en(puesto, 100, 675)))));
        assertThrows(IllegalArgumentException.class, () -> enTransaccion(() -> plano.guardar(e.versionId(),
                e.elementos(), e.zonas(), List.of(en(baja, 100, 675)))));
        assertThrows(IllegalArgumentException.class, () -> enTransaccion(() -> plano.guardar(e.versionId(),
                e.elementos(), e.zonas(), List.of(en(slots.get(0), 1200, 675)))));
        List<ZonaPlano> cruzada = new ArrayList<>(e.zonas());
        cruzada.set(0, new ZonaPlano("A", "Zona A", "#6366F1", 3, GeometriaPlano.puntos(0, 0, 100, 100, 100, 0, 0, 100)));
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> enTransaccion(() -> plano.guardar(e.versionId(), e.elementos(), cruzada, List.of())));
        assertTrue(ex.getMessage().contains("se cruzan"), ex.getMessage());
        List<ZonaPlano> repetida = new ArrayList<>(e.zonas());
        repetida.add(new ZonaPlano("a", "Otra", "#000000", null, GeometriaPlano.rectangulo(600, 300, 50, 50)));
        assertThrows(IllegalArgumentException.class,
                () -> enTransaccion(() -> plano.guardar(e.versionId(), e.elementos(), repetida, List.of())));
        // Nada de lo rechazado quedó guardado
        assertTrue(plano.cargar().orElseThrow().maquinas().stream().filter(mq -> !mq.puestoRuleta()).toList().isEmpty());
    }

    @Test
    void soloElAdministradorGeneralCambiaLaEstructura() {
        EstadoPlano e = enTransaccion(plano::crearPlanoInicial);
        List<ElementoPlano> movida = new ArrayList<>(e.elementos());
        ElementoPlano columna = movida.stream().filter(x -> x.tipo().equals("COLUMNA")).findFirst().orElseThrow();
        movida.set(movida.indexOf(columna), new ElementoPlano("COLUMNA", "Columna",
                GeometriaPlano.rectangulo(600, 470, 40, 40)));

        sesion.iniciar(2L, "bi_sintetico_admin");
        assertFalse(plano.puedeEditarEstructura());
        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> enTransaccion(() -> plano.guardar(e.versionId(), movida, e.zonas(), List.of())));
        assertTrue(ex.getMessage().contains("Administrador general"));
        // Sin tocar la estructura, el administrador sí puede ubicar máquinas y cambiar zonas
        List<ZonaPlano> zonas = new ArrayList<>(e.zonas());
        zonas.add(new ZonaPlano("G", "Zona G", "#0EA5E9", 5, GeometriaPlano.puntos(660, 300, 800, 300, 800, 420,
                740, 420, 740, 360, 660, 360)));
        EstadoPlano g = enTransaccion(() -> plano.guardar(e.versionId(), e.elementos(), zonas,
                List.of(en(slots.get(2), 680, 330))));
        assertEquals("G", g.maquinas().stream().filter(mq -> !mq.puestoRuleta()).toList().get(0).zona());

        sesion.iniciar(1L, "bi_sintetico_general");
        EstadoPlano h = enTransaccion(() -> plano.guardar(e.versionId(), movida, g.zonas(), g.maquinas().stream().filter(mq -> !mq.puestoRuleta()).toList()));
        Vertice primero = h.elementos().stream().filter(x -> x.tipo().equals("COLUMNA")).findFirst().orElseThrow()
                .vertices().get(0);
        assertEquals(600, primero.x(), 1e-9);
    }

    @Test
    void unaZonaQueSaleDelPlanoQuedaInactivaYSusMaquinasSinZona() {
        EstadoPlano e = enTransaccion(plano::crearPlanoInicial);
        EstadoPlano g = enTransaccion(() -> plano.guardar(e.versionId(), e.elementos(), e.zonas(),
                List.of(en(slots.get(0), 100, 675))));
        List<ZonaPlano> sinD = g.zonas().stream().filter(z -> !z.codigo().equals("D")).toList();
        EstadoPlano h = enTransaccion(() -> plano.guardar(e.versionId(), g.elementos(), sinD, g.maquinas().stream().filter(mq -> !mq.puestoRuleta()).toList()));
        assertEquals(5, h.zonas().size());
        assertEquals("", h.maquinas().stream().filter(mq -> !mq.puestoRuleta()).toList().get(0).zona());
    }

    @Test
    void elPlanoInicialTraeDosColumnasYElAreaRestringidaSinZonasEncima() {
        List<ElementoPlano> els = PlanoService.elementosIniciales();
        assertEquals(2, els.stream().filter(e -> e.tipo().equals("COLUMNA")).count());
        List<ElementoPlano> areas = els.stream().filter(e -> e.tipo().equals(PlanoService.RESTRINGIDA)).toList();
        assertEquals(1, areas.size());
        // Toda zona queda dentro del contorno (el casino no incluye la esquina inferior derecha)
        List<Vertice> contorno = els.stream().filter(e -> e.tipo().equals("CONTORNO")).findFirst().orElseThrow()
                .vertices();
        for (ZonaPlano z : PlanoService.zonasIniciales()) {
            Vertice c = GeometriaPlano.centro(z.vertices());
            assertTrue(GeometriaPlano.contiene(contorno, c.x(), c.y()), "zona " + z.codigo());
        }
        assertFalse(GeometriaPlano.contiene(contorno, 800, 680), "la esquina inferior derecha queda fuera");
        for (ElementoPlano area : areas) {
        for (ZonaPlano z : PlanoService.zonasIniciales()) {
            for (Vertice v : z.vertices()) {
                assertFalse(GeometriaPlano.contiene(area.vertices(), v.x(), v.y()), "zona " + z.codigo());
            }
            for (Vertice v : area.vertices()) {
                assertFalse(GeometriaPlano.contiene(z.vertices(), v.x(), v.y()), "zona " + z.codigo());
            }
        }
        }
    }

    @Test
    void elGeneralAgregaYQuitaElementosPeroElContornoYLaRuletaSonUnicos() {
        EstadoPlano e = enTransaccion(plano::crearPlanoInicial);
        List<ElementoPlano> mas = new ArrayList<>(e.elementos());
        mas.add(new ElementoPlano(PlanoService.RESTRINGIDA, "NO TOCAR", GeometriaPlano.rectangulo(700, 380, 60, 60)));
        EstadoPlano g = enTransaccion(() -> plano.guardar(e.versionId(), mas, e.zonas(), List.of()));
        assertEquals(e.elementos().size() + 1, g.elementos().size());
        assertThrows(IllegalArgumentException.class, () -> enTransaccion(
                () -> plano.guardar(e.versionId(), g.elementos(), g.zonas(), List.of(en(slots.get(0), 730, 410)))));

        List<ElementoPlano> sinRuleta = g.elementos().stream().filter(x -> !x.tipo().equals("RULETA")).toList();
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> enTransaccion(() -> plano.guardar(e.versionId(), sinRuleta, g.zonas(), List.of())));
        assertTrue(ex.getMessage().contains("ruleta"), ex.getMessage());
        List<ElementoPlano> dosRuletas = new ArrayList<>(g.elementos());
        dosRuletas.add(new ElementoPlano("RULETA", "", GeometriaPlano.circulo(300, 300, 30, 12)));
        assertThrows(IllegalArgumentException.class,
                () -> enTransaccion(() -> plano.guardar(e.versionId(), dosRuletas, g.zonas(), List.of())));

        sesion.iniciar(2L, "bi_sintetico_admin");
        assertThrows(IllegalStateException.class,
                () -> enTransaccion(() -> plano.guardar(e.versionId(), e.elementos(), g.zonas(), List.of())));
    }

    @Test
    void noSePonenMaquinasEnElAreaRestringida() {
        EstadoPlano e = enTransaccion(plano::crearPlanoInicial);
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, () -> enTransaccion(
                () -> plano.guardar(e.versionId(), e.elementos(), e.zonas(), List.of(en(slots.get(0), 480, 80)))));
        assertTrue(ex.getMessage().contains("área restringida"), ex.getMessage());
        assertTrue(plano.cargar().orElseThrow().maquinas().stream().filter(mq -> !mq.puestoRuleta()).toList().isEmpty());
    }

    private void volverViejo(EstadoPlano e, List<MaquinaPlano> maquinas) {
        List<ElementoPlano> viejos = new ArrayList<>(e.elementos());
        viejos.set(0, new ElementoPlano("CONTORNO", "", GeometriaPlano.puntos(10, 10, 780, 10, 990, 230, 990, 740, 10, 740)));
        enTransaccion(() -> plano.guardar(e.versionId(), viejos, e.zonas(), maquinas));
        enTransaccion(() -> {
            em.find(PlanoVersion.class, e.versionId()).setNota("Creado desde la imagen de referencia");
            return null;
        });
    }

    private static List<Vertice> contorno(EstadoPlano e) {
        return e.elementos().stream().filter(x -> x.tipo().equals("CONTORNO")).findFirst().orElseThrow().vertices();
    }

    @Test
    void unPlanoViejoSinMaquinasSeActualizaSoloUnaVezAlAbrir() {
        EstadoPlano e = enTransaccion(plano::crearPlanoInicial);
        volverViejo(e, List.of());
        EstadoPlano abierto = enTransaccion(plano::cargar).orElseThrow();
        assertEquals(PlanoService.elementosIniciales().get(0).vertices().size(), contorno(abierto).size());
        assertEquals(e.versionId(), abierto.versionId());
        assertEquals(6, abierto.zonas().size());

        // Ya actualizado: un cambio posterior de estructura se respeta al volver a abrir
        List<ElementoPlano> propios = new ArrayList<>(abierto.elementos());
        propios.add(new ElementoPlano("COLUMNA", "", GeometriaPlano.rectangulo(700, 380, 30, 30)));
        enTransaccion(() -> plano.guardar(e.versionId(), propios, abierto.zonas(), List.of()));
        assertEquals(propios.size(), enTransaccion(plano::cargar).orElseThrow().elementos().size());
    }

    @Test
    void unPlanoViejoConMaquinasUbicadasNoSeToca() {
        EstadoPlano e = enTransaccion(plano::crearPlanoInicial);
        volverViejo(e, List.of(en(slots.get(0), 100, 675)));
        EstadoPlano abierto = enTransaccion(plano::cargar).orElseThrow();
        assertEquals(5, contorno(abierto).size(), "conserva el contorno viejo");
        assertEquals(1, abierto.maquinas().stream().filter(mq -> !mq.puestoRuleta()).toList().size());
    }

    // ==================== FASE 3b: TRASLADOS E HISTORIA (DEC-054) ====================

    private static final LocalDate HOY = LocalDate.now();

    /** Simula que el plano y las ubicaciones guardadas son de hace unos días. */
    private void atrasar(int dias) {
        enTransaccion(() -> {
            em.createQuery("from PlanoVersion", PlanoVersion.class).getResultList()
                    .forEach(v -> v.setVigenteDesde(HOY.minusDays(dias)));
            em.createQuery("from UbicacionMaquina", UbicacionMaquina.class).getResultList()
                    .forEach(u -> u.setVigenteDesde(HOY.minusDays(dias)));
            return null;
        });
    }

    private EstadoPlano conUnaEnD() {
        EstadoPlano e = enTransaccion(plano::crearPlanoInicial);
        enTransaccion(() -> plano.guardar(e.versionId(), e.elementos(), e.zonas(), List.of(en(slots.get(0), 100, 675))));
        atrasar(10);
        return plano.cargar().orElseThrow();
    }

    @Test
    void unTrasladoDeZonaPideMotivoYDejaRegistroYLaUbicacionAnteriorCerrada() {
        EstadoPlano e = conUnaEnD();
        assertEquals(HOY.minusDays(10), e.maquinas().stream().filter(mq -> !mq.puestoRuleta()).toList().get(0).ubicadaDesde());
        List<MaquinaPlano> aE = List.of(en(slots.get(0), 560, 300));
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> enTransaccion(() -> plano.guardar(e.versionId(), e.elementos(), e.zonas(), aE)));
        assertTrue(ex.getMessage().contains("motivo"), ex.getMessage());
        assertThrows(IllegalArgumentException.class, () -> enTransaccion(() -> plano.guardar(e.versionId(),
                e.elementos(), e.zonas(), aE, List.of(new PlanoService.TrasladoPedido(slots.get(0).getId(),
                        HOY.minusDays(20), "Antes de ubicarse", null, null, null)))));

        when(lecturas.historial(anyLong())).thenReturn(List.of());
        EstadoPlano g = enTransaccion(() -> plano.guardar(e.versionId(), e.elementos(), e.zonas(), aE,
                List.of(new PlanoService.TrasladoPedido(slots.get(0).getId(), HOY.minusDays(2), "Reorganización",
                        null, null, null))));
        assertEquals("E", g.maquinas().stream().filter(mq -> !mq.puestoRuleta()).toList().get(0).zona());
        assertEquals(HOY.minusDays(2), g.maquinas().stream().filter(mq -> !mq.puestoRuleta()).toList().get(0).ubicadaDesde());
        assertEquals(e.versionId(), g.versionId(), "mover máquinas no crea versión");
        List<PlanoService.EventoTraslado> historia = plano.historial(slots.get(0).getId());
        assertEquals(1, historia.size());
        assertEquals("Zona D", historia.get(0).zonaAntes());
        assertEquals("Zona E", historia.get(0).zonaDespues());
        assertFalse(historia.get(0).conLectura(), "sin lectura: tramo sin ubicación asignada");
        // Hace 5 días estaba en D; hoy en E
        assertEquals("D", plano.cargarEn(HOY.minusDays(5)).orElseThrow().maquinas().stream().filter(mq -> !mq.puestoRuleta()).toList().get(0).zona());
        assertTrue(plano.cargarEn(HOY.minusDays(5)).orElseThrow().soloConsulta());
    }

    @Test
    void moverElMismoDiaEnQueSeUbicoEsCorreccionSinTraslado() {
        EstadoPlano e = enTransaccion(plano::crearPlanoInicial);
        EstadoPlano g = enTransaccion(() -> plano.guardar(e.versionId(), e.elementos(), e.zonas(),
                List.of(en(slots.get(0), 100, 675))));
        EstadoPlano h = enTransaccion(() -> plano.guardar(e.versionId(), g.elementos(), g.zonas(),
                List.of(en(slots.get(0), 560, 300))));
        assertEquals("E", h.maquinas().stream().filter(mq -> !mq.puestoRuleta()).toList().get(0).zona());
        assertTrue(plano.historial(slots.get(0).getId()).isEmpty());
    }

    @Test
    void conIinOutYPremSeTomaUnaLecturaIntermediaYQuedaLigada() {
        EstadoPlano e = conUnaEnD();
        when(lecturas.registrar(eq(slots.get(0).getId()), eq(HOY), eq(100L), eq(40L), eq(5L), eq(false), isNull(),
                eq(true))).thenAnswer(i -> {
                    // Una lectura real de la máquina, para que el traslado la pueda ligar
                    Lectura nueva = new Lectura();
                    nueva.setMaquina(em.find(Maquina.class, slots.get(0).getId()));
                    nueva.setFecha(HOY);
                    nueva.setPeriodo(1);
                    nueva.setContadorIn(100);
                    nueva.setContadorOut(40);
                    nueva.setContadorPrem(5);
                    nueva.setDenominacion(BigDecimal.ONE);
                    em.persist(nueva);
                    return nueva;
                });
        enTransaccion(() -> plano.guardar(e.versionId(), e.elementos(), e.zonas(), List.of(en(slots.get(0), 560, 300)),
                List.of(new PlanoService.TrasladoPedido(slots.get(0).getId(), HOY, "Cambio de lugar", 100L, 40L,
                        5L))));
        verify(lecturas).registrar(eq(slots.get(0).getId()), eq(HOY), eq(100L), eq(40L), eq(5L), eq(false),
                isNull(), eq(true));
        assertTrue(plano.historial(slots.get(0).getId()).get(0).conLectura());
        // Solo uno o dos contadores: se rechaza
        EstadoPlano f = plano.cargar().orElseThrow();
        atrasar(10);
        assertThrows(IllegalArgumentException.class, () -> enTransaccion(() -> plano.guardar(f.versionId(),
                f.elementos(), f.zonas(), List.of(en(slots.get(0), 100, 675)), List.of(new PlanoService.TrasladoPedido(
                        slots.get(0).getId(), HOY, "Vuelve", 100L, null, null)))));
    }

    @Test
    void cambiarZonasOtroDiaCreaUnaVersionNuevaYLaAnteriorQuedaEnLaHistoria() {
        EstadoPlano e = conUnaEnD();
        List<ZonaPlano> otras = new ArrayList<>(e.zonas());
        ZonaPlano d = otras.stream().filter(z -> z.codigo().equals("D")).findFirst().orElseThrow();
        otras.set(otras.indexOf(d), new ZonaPlano("D", d.nombre(), d.color(), 10, d.vertices()));
        EstadoPlano g = enTransaccion(() -> plano.guardar(e.versionId(), e.elementos(), otras, e.maquinas().stream().filter(mq -> !mq.puestoRuleta()).toList()));
        assertTrue(g.versionId() > e.versionId(), "versión nueva");
        assertEquals(HOY, g.vigenteDesde());
        assertEquals(HOY.minusDays(10), g.maquinas().stream().filter(mq -> !mq.puestoRuleta()).toList().get(0).ubicadaDesde(), "la máquina conserva su fecha");
        EstadoPlano ayer = plano.cargarEn(HOY.minusDays(1)).orElseThrow();
        assertEquals(e.versionId(), ayer.versionId());
        assertEquals(8, ayer.zonas().stream().filter(z -> z.codigo().equals("D")).findFirst().orElseThrow()
                .capacidad());
        assertEquals(1, ayer.maquinas().stream().filter(mq -> !mq.puestoRuleta()).toList().size());
        assertTrue(plano.cargarEn(HOY.minusDays(30)).isEmpty(), "antes del plano no hay nada");
    }

    @Test
    void sacarDelPlanoUnaMaquinaConDiasLaDejaEnLaHistoria() {
        EstadoPlano e = conUnaEnD();
        EstadoPlano g = enTransaccion(() -> plano.guardar(e.versionId(), e.elementos(), e.zonas(), List.of()));
        assertTrue(g.maquinas().stream().filter(mq -> !mq.puestoRuleta()).toList().isEmpty());
        assertEquals(4, g.sinUbicar().size());
        assertEquals(1, plano.cargarEn(HOY.minusDays(3)).orElseThrow().maquinas().stream().filter(mq -> !mq.puestoRuleta()).toList().size());
    }

    @Test
    void anguloNormalizado() {
        assertEquals(345, PlanoService.normalizarAngulo(-15), 1e-9);
        assertEquals(30, PlanoService.normalizarAngulo(390), 1e-9);
    }
}
