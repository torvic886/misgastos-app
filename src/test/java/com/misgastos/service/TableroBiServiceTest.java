package com.misgastos.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.misgastos.MigracionesBase;
import com.misgastos.model.Gasto;
import com.misgastos.model.Lectura;
import com.misgastos.model.LocalDateConverter;
import com.misgastos.model.Maquina;
import com.misgastos.repository.LecturaRepository;
import com.misgastos.repository.MaquinaRepository;
import com.misgastos.service.TableroBiService.FilaEquipo;
import com.misgastos.service.TableroBiService.Periodo;
import com.misgastos.service.TableroBiService.SerieEquipo;
import com.misgastos.service.TableroBiService.Tablero;
import com.misgastos.service.TableroBiService.Tendencias;
import jakarta.persistence.EntityManager;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.hibernate.SessionFactory;
import org.hibernate.cfg.Configuration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.data.jpa.repository.support.JpaRepositoryFactory;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * Inteligencia de negocios, fase 1. Base SQLite temporal (plantilla + migraciones) con máquinas y
 * lecturas inventadas; nunca la base real. La utilidad del tablero debe ser idéntica a la del Informe
 * Casino y a LecturaService.utilidad para cada máquina y periodo.
 */
class TableroBiServiceTest {

    @TempDir
    Path carpeta;

    private SessionFactory fabrica;
    private EntityManager em;
    private LecturaService lecturaService;
    private MaquinaService maquinaService;
    private ContadoresInformeService casino;
    private TableroBiService tablero;
    private final List<Gasto> gastos = new ArrayList<>();

    @BeforeEach
    void preparar() throws Exception {
        Path db = carpeta.resolve("bi.db");
        try (InputStream plantilla = getClass().getResourceAsStream("/plantilla/misgastos.db")) {
            Files.copy(plantilla, db);
        }
        MigracionesBase.aplicar(db);
        fabrica = new Configuration()
                .addAnnotatedClass(Maquina.class)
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
        LecturaRepository lecturas = repos.getRepository(LecturaRepository.class);
        MaquinaRepository maquinas = repos.getRepository(MaquinaRepository.class);

        lecturaService = new LecturaService();
        ReflectionTestUtils.setField(lecturaService, "lecturaRepository", lecturas);
        ReflectionTestUtils.setField(lecturaService, "maquinaRepository", maquinas);
        maquinaService = new MaquinaService();
        ReflectionTestUtils.setField(maquinaService, "maquinaRepository", maquinas);
        casino = new ContadoresInformeService();
        ReflectionTestUtils.setField(casino, "lecturaService", lecturaService);
        ReflectionTestUtils.setField(casino, "maquinaService", maquinaService);

        GastoService gastoService = mock(GastoService.class);
        when(gastoService.listarPorPeriodo(any(), any())).thenAnswer(inv -> {
            LocalDate desde = inv.getArgument(0);
            LocalDate hasta = inv.getArgument(1);
            return gastos.stream().filter(g -> !g.getFecha().isBefore(desde) && !g.getFecha().isAfter(hasta)).toList();
        });

        tablero = new TableroBiService(lecturaService, maquinaService, gastoService, " 9052, 9053 ,x");
        cargarDatos();
        em.clear();
    }

    @AfterEach
    void cerrar() {
        em.close();
        fabrica.close();
    }

    /**
     * 101 gana 2.000 por tramo, 102 gana 40 (con un reinicio el 20 de abril), 103 activa sin lecturas,
     * 104 pierde 500 por tramo y se da de baja el 10 de marzo, y la ruleta: 9052 gana 300 por tramo
     * todo el semestre y 9053 empieza en abril sin ganancia. Una lectura anulada en 101.
     */
    private void cargarDatos() {
        em.getTransaction().begin();
        Maquina m101 = maquina(101, "10", LocalDate.of(2026, 1, 1), null);
        Maquina m102 = maquina(102, "1", LocalDate.of(2026, 1, 1), null);
        maquina(103, "1", LocalDate.of(2026, 1, 1), null);
        Maquina m104 = maquina(104, "10", LocalDate.of(2026, 1, 1), LocalDate.of(2026, 3, 10));
        Maquina r1 = maquina(9052, "1", LocalDate.of(2026, 1, 1), null);
        Maquina r2 = maquina(9053, "1", LocalDate.of(2026, 4, 1), null);

        serie(m101, YearMonth.of(2026, 1), YearMonth.of(2026, 6), 300, 100, 0);
        lectura(m101, LocalDate.of(2026, 3, 16), 99_999, 0, 0, Lectura.NORMAL, true); // anulada: no cuenta
        serie(m104, YearMonth.of(2026, 1), YearMonth.of(2026, 2), 100, 150, 0);
        serie(r1, YearMonth.of(2026, 1), YearMonth.of(2026, 6), 1000, 700, 0);
        serie(r2, YearMonth.of(2026, 4), YearMonth.of(2026, 6), 800, 800, 0);

        // 102 con reinicio el 20 de abril
        long in = 1000, out = 500, prem = 0;
        lectura(m102, LocalDate.of(2025, 12, 31), in, out, prem, Lectura.INICIAL, false);
        for (YearMonth ym = YearMonth.of(2026, 1); !ym.isAfter(YearMonth.of(2026, 6)); ym = ym.plusMonths(1)) {
            for (LocalDate f : List.of(ym.atDay(16), ym.atEndOfMonth())) {
                if (f.equals(LocalDate.of(2026, 4, 30))) {
                    lectura(m102, LocalDate.of(2026, 4, 20), 10, 5, 0, Lectura.REINICIO, false);
                    in = 10;
                    out = 5;
                    prem = 0;
                }
                in += 500;
                out += 450;
                prem += 10;
                lectura(m102, f, in, out, prem, Lectura.NORMAL, false);
            }
        }
        em.getTransaction().commit();

        gastos.add(gasto(LocalDate.of(2026, 3, 5), 400_000));
        gastos.add(gasto(LocalDate.of(2026, 3, 20), 600_000));
        gastos.add(gasto(LocalDate.of(2026, 4, 2), 77_777));
    }

    private Maquina maquina(long codigo, String den, LocalDate alta, LocalDate baja) {
        Maquina m = new Maquina();
        m.setCodigo(codigo);
        m.setDenominacion(new BigDecimal(den));
        m.setNombre("Sintética " + codigo);
        m.setJuego("Juego " + (codigo % 2));
        m.setFechaAlta(alta);
        m.setActiva(baja == null);
        m.setFechaBaja(baja);
        em.persist(m);
        return m;
    }

    /** INICIAL el último día del mes anterior a «desde» y lecturas normales el 16 y el fin de cada mes. */
    private void serie(Maquina m, YearMonth desde, YearMonth hasta, long sumaIn, long sumaOut, long sumaPrem) {
        long in = 1000, out = 500, prem = 0;
        lectura(m, desde.atDay(1).minusDays(1), in, out, prem, Lectura.INICIAL, false);
        for (YearMonth ym = desde; !ym.isAfter(hasta); ym = ym.plusMonths(1)) {
            for (LocalDate f : List.of(ym.atDay(16), ym.atEndOfMonth())) {
                in += sumaIn;
                out += sumaOut;
                prem += sumaPrem;
                lectura(m, f, in, out, prem, Lectura.NORMAL, false);
            }
        }
    }

    private void lectura(Maquina m, LocalDate fecha, long in, long out, long prem, String tipo, boolean anulada) {
        Lectura l = new Lectura();
        l.setMaquina(m);
        l.setFecha(fecha);
        l.setPeriodo(1);
        l.setContadorIn(in);
        l.setContadorOut(out);
        l.setContadorPrem(prem);
        l.setDenominacion(m.getDenominacion());
        l.setTipo(tipo);
        l.setAnulada(anulada);
        em.persist(l);
    }

    private static Gasto gasto(LocalDate fecha, long valor) {
        Gasto g = new Gasto();
        g.setFecha(fecha);
        g.setValorTotal(BigDecimal.valueOf(valor));
        return g;
    }

    private static List<Periodo> periodos() {
        List<Periodo> lista = new ArrayList<>();
        for (int mes = 1; mes <= 7; mes++) {
            YearMonth ym = YearMonth.of(2026, mes);
            lista.add(Periodo.mes(ym));
            lista.add(Periodo.quincena(ym, 1));
            lista.add(Periodo.quincena(ym, 2));
        }
        return lista;
    }

    private static FilaEquipo fila(Tablero t, String clave) {
        return t.tragamonedas().stream().filter(f -> f.clave().equals(clave)).findFirst().orElse(null);
    }

    // ==================== CIFRAS IGUALES A CONTADORES ====================

    @Test
    void laUtilidadEsIgualAlInformeCasinoYALecturaServiceEnCadaPeriodo() {
        for (Periodo p : periodos()) {
            Tablero t = tablero.tablero(p);
            BigDecimal esperado = casino.generarCasino(p.desde(), p.hasta()).total();
            assertEquals(0, esperado.compareTo(t.utilidadTotal()), "total " + p.etiqueta());
            assertEquals(0, t.utilidadTotal().compareTo(t.utilidadTragamonedas().add(t.utilidadRuleta())),
                    "partes " + p.etiqueta());
            for (Maquina m : maquinaService.listarActivas()) {
                if (tablero.esRuleta(m)) {
                    continue;
                }
                FilaEquipo f = fila(t, String.valueOf(m.getCodigo()));
                assertNotNull(f, m.getCodigo() + " " + p.etiqueta());
                assertEquals(0, lecturaService.utilidad(m, p.desde(), p.hasta()).compareTo(f.utilidad()),
                        m.getCodigo() + " " + p.etiqueta());
            }
            BigDecimal anterior = casino.generarCasino(p.anterior().desde(), p.anterior().hasta()).total();
            assertEquals(0, anterior.compareTo(t.utilidadAnterior()), "anterior " + p.etiqueta());
        }
    }

    // ==================== RULETA ====================

    /** DEC-063: cada puesto es una máquina más; «Ruleta (total)» solo resume y no se suma otra vez. */
    @Test
    void losPuestosDeLaRuletaVanComoMaquinasYLaRuletaEsResumen() {
        Tablero t = tablero.tablero(Periodo.mes(YearMonth.of(2026, 5)));
        assertNotNull(fila(t, "9052"));
        assertNotNull(fila(t, "9053"));
        assertTrue(t.tragamonedas().stream().noneMatch(FilaEquipo::ruleta));
        assertNotNull(t.ruleta());
        assertTrue(t.ruleta().ruleta());
        assertEquals(2, t.puestosRuleta().size());
        // 9052 gana 300 por tramo (2 tramos en mayo); 9053 gana 0
        assertEquals(0, new BigDecimal("600").compareTo(t.utilidadRuleta()));
        assertEquals(0, t.ruleta().utilidad().compareTo(fila(t, "9052").utilidad().add(fila(t, "9053").utilidad())));
        assertEquals(31, t.ruleta().diasLeidos());
        // El total es la suma de las máquinas (puestos incluidos), sin sumar la ruleta dos veces
        BigDecimal suma = t.tragamonedas().stream().map(FilaEquipo::utilidad).reduce(BigDecimal.ZERO, BigDecimal::add);
        assertEquals(0, suma.compareTo(t.utilidadTotal()));
        assertEquals(0, t.utilidadTragamonedas().add(t.utilidadRuleta()).compareTo(t.utilidadTotal()));
    }

    @Test
    void sinCodigosDeRuletaNoHayLineaDeRuleta() {
        TableroBiService sin = new TableroBiService(lecturaService, maquinaService, mock(GastoService.class), "");
        Tablero t = sin.tablero(Periodo.mes(YearMonth.of(2026, 5)));
        assertNull(t.ruleta());
        assertNotNull(fila(t, "9052"));
        assertEquals(0, BigDecimal.ZERO.compareTo(t.utilidadRuleta()));
    }

    // ==================== DÍAS DE OPERACIÓN ====================

    @Test
    void laUtilidadPorDiaUsaLosDiasEntreLecturas() {
        Tablero q1 = tablero.tablero(Periodo.quincena(YearMonth.of(2026, 2), 1));
        FilaEquipo f = fila(q1, "101");
        assertEquals(16, f.diasLeidos()); // del 31 de enero al 16 de febrero
        assertEquals(0, new BigDecimal("2000").compareTo(f.utilidad()));
        assertEquals(0, new BigDecimal("125").compareTo(f.utilidadDia()));

        Tablero mes = tablero.tablero(Periodo.mes(YearMonth.of(2026, 2)));
        FilaEquipo m = fila(mes, "101");
        assertEquals(28, m.diasLeidos());
        assertEquals(0, new BigDecimal("143").compareTo(m.utilidadDia())); // 4.000 / 28 redondeado

        // 102: tras el reinicio del 20 de abril el tramo del 30 cuenta 10 días; el reinicio no lleva total
        FilaEquipo r = fila(tablero.tablero(Periodo.quincena(YearMonth.of(2026, 4), 2)), "102");
        assertEquals(10, r.diasLeidos());
        assertEquals(0, new BigDecimal("40").compareTo(r.utilidad()));
    }

    @Test
    void ordenaPorUtilidadPorDiaYDejaAlFinalLasSinLecturas() {
        Tablero t = tablero.tablero(Periodo.mes(YearMonth.of(2026, 2)));
        List<String> orden = t.tragamonedas().stream().map(FilaEquipo::clave).toList();
        // El puesto 9052 entra en el ranking (600 / 28 = 21 por día); 9053 aún no tenía lecturas (DEC-063)
        assertEquals(List.of("101", "9052", "102", "104", "103", "9053"), orden);
        FilaEquipo sin = fila(t, "103");
        assertFalse(sin.conLecturas());
        assertNull(sin.utilidadDia());
        assertEquals(2, t.tragamonedasSinLecturas());
        // Mediana de 143, 21 (9052), 3 (102: 80 / 28) y -36 (104: -1.000 / 28): (21 + 3) / 2
        assertEquals(0, new BigDecimal("12").compareTo(t.medianaDia()));
    }

    // ==================== REPARTO ESTIMADO DE GASTOS ====================

    @Test
    void losGastosSeRepartenPorDiaActivoYLaRuletaEsUnEquipo() {
        Tablero t = tablero.tablero(Periodo.mes(YearMonth.of(2026, 3)));
        assertEquals(0, new BigDecimal("1000000").compareTo(t.gastos()));
        BigDecimal suma = t.tragamonedas().stream().map(FilaEquipo::gastoEstimado).reduce(BigDecimal.ZERO,
                BigDecimal::add);
        assertEquals(0, t.gastos().compareTo(suma), "el reparto suma exacto");
        assertEquals(0, t.ruleta().gastoEstimado().compareTo(fila(t, "9052").gastoEstimado()
                .add(fila(t, "9053").gastoEstimado())), "la ruleta resume el gasto de sus puestos");
        // Días: 101, 102, 103 y el puesto 9052 31 cada uno; 104 diez (baja el 10 de marzo); 9053 ninguno (alta en
        // abril). Total 134: cada puesto recibe su parte como una máquina (DEC-063)
        assertEquals(10, fila(t, "104").diasActivo());
        assertEquals(31, fila(t, "9052").diasActivo());
        assertEquals(0, fila(t, "9053").diasActivo());
        // Mismos días que 101: la misma parte (el último con días recibe el ajuste del redondeo, a lo sumo 1 peso)
        assertTrue(fila(t, "101").gastoEstimado().subtract(fila(t, "9052").gastoEstimado()).abs()
                .compareTo(BigDecimal.ONE) <= 0);
        assertEquals(0, new BigDecimal("231343").compareTo(fila(t, "101").gastoEstimado()));
        assertEquals(0, new BigDecimal("74627").compareTo(fila(t, "104").gastoEstimado()));
        assertEquals(0, fila(t, "101").utilidad().subtract(fila(t, "101").gastoEstimado())
                .compareTo(fila(t, "101").resultadoEstimado()));
        assertEquals(0, t.utilidadTotal().subtract(t.gastos()).compareTo(t.resultadoEstimado()));
    }

    /**
     * Fase 6 (DEC-058): un gasto cargado a 101 va entero a ella y 102 estuvo 11 días fuera de servicio en marzo; el
     * resto de los gastos se reparte por día en servicio y la suma sigue siendo exacta.
     */
    @Test
    void elGastoCargadoVaALaMaquinaYLosDiasFueraNoCuentan() {
        MaquinaRepository repo = (MaquinaRepository) ReflectionTestUtils.getField(maquinaService, "maquinaRepository");
        Maquina m101 = repo.findByCodigo(101L).orElseThrow();
        Maquina m102 = repo.findByCodigo(102L).orElseThrow();
        Gasto arreglo = gasto(LocalDate.of(2026, 3, 12), 200_000);
        arreglo.setMaquina(m101);
        gastos.add(arreglo);
        FueraServicioService fuera = mock(FueraServicioService.class);
        when(fuera.diasFuera(any(), any(), any())).thenReturn(Map.of(m102.getId(), 11));
        tablero.setFueraServicio(fuera);

        Tablero t = tablero.tablero(Periodo.mes(YearMonth.of(2026, 3)));
        assertEquals(0, new BigDecimal("1200000").compareTo(t.gastos()));
        BigDecimal suma = t.tragamonedas().stream().map(FilaEquipo::gastoEstimado).reduce(BigDecimal.ZERO,
                BigDecimal::add);
        assertEquals(0, t.gastos().compareTo(suma), "el reparto suma exacto");
        assertEquals(0, t.ruleta().gastoEstimado().compareTo(fila(t, "9052").gastoEstimado()
                .add(fila(t, "9053").gastoEstimado())), "la ruleta resume el gasto de sus puestos");
        // General 1.000.000 entre 31 + 20 + 31 + 10 + 31 = 123 días en servicio
        assertEquals(0, new BigDecimal("200000").compareTo(fila(t, "101").gastoDirecto()));
        assertEquals(0, new BigDecimal("452033").compareTo(fila(t, "101").gastoEstimado()));
        assertEquals(0, new BigDecimal("162602").compareTo(fila(t, "102").gastoEstimado()));
        assertEquals(31, fila(t, "102").diasActivo());
        assertEquals(11, fila(t, "102").diasFuera());
        assertEquals(20.0 / 31 * 100, fila(t, "102").disponibilidad(), 0.001);
        assertEquals(100.0, fila(t, "101").disponibilidad(), 0.001);
        assertTrue(tablero.fueraDeServicio(Periodo.mes(YearMonth.of(2026, 3))).contains("102"));
    }

    @Test
    void repartirSumaExactoYSinDiasNoReparte() {
        List<BigDecimal> partes = TableroBiService.repartir(new BigDecimal("100"), List.of(1, 1, 1));
        assertEquals(0, new BigDecimal("100").compareTo(partes.stream().reduce(BigDecimal.ZERO, BigDecimal::add)));
        List<BigDecimal> ceros = TableroBiService.repartir(new BigDecimal("100"), List.of(0, 0));
        assertTrue(ceros.stream().allMatch(b -> b.signum() == 0));
    }

    // ==================== PERIODOS, TENDENCIAS Y MEDIANA ====================

    @Test
    void periodosQuincenaDel1Al16YDel17AlFin() {
        Periodo q1 = Periodo.quincena(YearMonth.of(2026, 2), 1);
        assertEquals(LocalDate.of(2026, 2, 1), q1.desde());
        assertEquals(LocalDate.of(2026, 2, 16), q1.hasta());
        Periodo q2 = Periodo.quincena(YearMonth.of(2026, 2), 2);
        assertEquals(LocalDate.of(2026, 2, 17), q2.desde());
        assertEquals(LocalDate.of(2026, 2, 28), q2.hasta());
        assertEquals(Periodo.quincena(YearMonth.of(2025, 12), 2), Periodo.quincena(YearMonth.of(2026, 1), 1).anterior());
        assertEquals(Periodo.mes(YearMonth.of(2025, 12)), Periodo.mes(YearMonth.of(2026, 1)).anterior());
        assertEquals(q1, Periodo.quincenaDe(LocalDate.of(2026, 2, 16)));
        assertEquals(q2, Periodo.quincenaDe(LocalDate.of(2026, 2, 17)));
    }

    @Test
    void laTendenciaPideUnosTresMesesDeLecturas() {
        Tendencias td = tablero.tendencias(Periodo.mes(YearMonth.of(2026, 6)));
        assertEquals(TableroBiService.QUINCENAS_TENDENCIA, td.casino().size());
        SerieEquipo s101 = td.equipos().stream().filter(s -> s.clave().equals("101")).findFirst().orElseThrow();
        assertTrue(s101.suficiente());
        assertEquals(12, s101.quincenasConDatos());
        SerieEquipo s104 = td.equipos().stream().filter(s -> s.clave().equals("104")).findFirst().orElseThrow();
        assertFalse(s104.suficiente());
        assertEquals(4, s104.quincenasConDatos());
        assertEquals("Ruleta", td.equipos().get(0).clave());
        assertTrue(td.equipos().stream().noneMatch(s -> s.clave().equals("103") && s.suficiente()));
        // El punto del casino de cada quincena es la utilidad de esa quincena
        long esperado = casino.generarCasino(LocalDate.of(2026, 6, 17), LocalDate.of(2026, 6, 30)).total().longValue();
        assertEquals(esperado, td.casino().get(11).valor());
    }

    @Test
    void laHistoriaPorQuincenasSumaLoMismoQueElInformeCasino() {
        TableroBiService.Historia h = tablero.historia(Periodo.quincena(YearMonth.of(2026, 7), 1), 16);
        assertEquals(16, h.quincenas().size());
        // Cada puesto es una máquina; no hay línea de ruleta sumada que se cuente dos veces (DEC-063)
        assertTrue(h.equipos().stream().noneMatch(TableroBiService.HistoriaEquipo::ruleta));
        assertTrue(h.equipos().stream().anyMatch(e -> e.clave().equals("9052")));
        for (int i = 0; i < h.quincenas().size(); i++) {
            Periodo q = h.quincenas().get(i);
            BigDecimal suma = BigDecimal.ZERO;
            for (TableroBiService.HistoriaEquipo e : h.equipos()) {
                TableroBiService.Medida m = e.porQuincena().get(i);
                if (m != null) {
                    suma = suma.add(m.utilidad());
                }
            }
            assertEquals(0, casino.generarCasino(q.desde(), q.hasta()).total().compareTo(suma), q.etiqueta());
        }
        // 103 activa sin lecturas: sale, pero sin medidas; 104 de baja sale porque tuvo lecturas
        TableroBiService.HistoriaEquipo e103 = h.equipos().stream().filter(e -> e.clave().equals("103")).findFirst()
                .orElseThrow();
        assertTrue(e103.porQuincena().stream().allMatch(Objects::isNull));
        assertTrue(h.equipos().stream().anyMatch(e -> e.clave().equals("104") && !e.activa()));
    }

    @Test
    void medianaDeListasParesEImpares() {
        assertEquals(0, new BigDecimal("2").compareTo(TableroBiService.mediana(
                List.of(new BigDecimal("3"), new BigDecimal("1"), new BigDecimal("2")))));
        assertEquals(0, new BigDecimal("3").compareTo(TableroBiService.mediana(
                List.of(new BigDecimal("1"), new BigDecimal("2"), new BigDecimal("4"), new BigDecimal("10")))));
        assertNull(TableroBiService.mediana(List.of()));
    }
}
