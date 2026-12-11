package com.misgastos.service;

import com.misgastos.MigracionesBase;
import com.misgastos.model.FilaContador;
import com.misgastos.model.Lectura;
import com.misgastos.model.LocalDateConverter;
import com.misgastos.model.Maquina;
import com.misgastos.repository.LecturaRepository;
import com.misgastos.repository.MaquinaRepository;
import jakarta.persistence.EntityManager;
import org.hibernate.SessionFactory;
import org.hibernate.cfg.Configuration;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.data.jpa.repository.support.JpaRepositoryFactory;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * DEC-038: las lecturas de todas las máquinas salen de una sola consulta. Esta prueba compara,
 * sobre una base SQLite temporal con datos sintéticos, el camino nuevo con el de siempre
 * (una consulta por máquina): mismas filas, mismo orden, misma Diferencia, mismo Total y
 * misma utilidad. Usa la plantilla del programa con sus migraciones en una carpeta temporal,
 * nunca la base real.
 */
class LecturaServiceEquivalenciaTest {

    private static final LocalDate INICIO = LocalDate.of(2026, 1, 1);

    @TempDir
    Path carpeta;

    private SessionFactory fabrica;
    private EntityManager em;
    private LecturaRepository lecturas;
    private LecturaService servicio;
    private List<Maquina> maquinas;

    @BeforeEach
    void preparar() throws Exception {
        // Base de una instalación limpia: plantilla del programa + migraciones, en una carpeta temporal
        Path db = carpeta.resolve("equivalencia.db");
        try (InputStream plantilla = getClass().getResourceAsStream("/plantilla/misgastos.db")) {
            Files.copy(plantilla, db);
        }
        MigracionesBase.aplicar(db);

        fabrica = new Configuration()
                .addAnnotatedClass(Maquina.class)
                .addAnnotatedClass(Lectura.class)
                .addAttributeConverter(LocalDateConverter.class) // fechas como texto, igual que el programa
                .setProperty("hibernate.connection.url",
                        "jdbc:sqlite:" + db.toString().replace('\\', '/'))
                .setProperty("hibernate.dialect", "org.hibernate.community.dialect.SQLiteDialect")
                .setProperty("hibernate.physical_naming_strategy",
                        "org.hibernate.boot.model.naming.CamelCaseToUnderscoresNamingStrategy")
                .setProperty("hibernate.implicit_naming_strategy",
                        "org.springframework.boot.hibernate.SpringImplicitNamingStrategy")
                .setProperty("hibernate.hbm2ddl.auto", "none")
                .setProperty("hibernate.generate_statistics", "true")
                .buildSessionFactory();
        em = fabrica.createEntityManager();

        JpaRepositoryFactory repos = new JpaRepositoryFactory(em);
        lecturas = repos.getRepository(LecturaRepository.class);
        MaquinaRepository maquinaRepo = repos.getRepository(MaquinaRepository.class);

        servicio = new LecturaService();
        ReflectionTestUtils.setField(servicio, "lecturaRepository", lecturas);
        ReflectionTestUtils.setField(servicio, "maquinaRepository", maquinaRepo);

        cargarDatosSinteticos();
        em.clear();
        maquinas = new ArrayList<>(maquinaRepo.findAll());
        maquinas.sort(Comparator.comparing(Maquina::getCodigo));
    }

    @AfterEach
    void cerrar() {
        em.close();
        fabrica.close();
    }

    /**
     * 7 máquinas (códigos fuera de orden), lecturas guardadas intercaladas entre máquinas para
     * que el ID no siga a la fecha: INICIAL con su COPIA, NORMAL, REINICIO, anuladas, varias
     * lecturas el mismo día, una máquina sin lecturas, otra solo con anuladas y una de baja.
     */
    private void cargarDatosSinteticos() {
        Random azar = new Random(20261210L);
        long[] codigos = {305, 12, 7, 120, 44, 9, 801};
        em.getTransaction().begin();
        List<Maquina> creadas = new ArrayList<>();
        for (int i = 0; i < codigos.length; i++) {
            Maquina m = new Maquina();
            m.setCodigo(codigos[i]);
            m.setDenominacion(i % 2 == 0 ? new BigDecimal("10") : new BigDecimal("0.50"));
            m.setFechaAlta(INICIO);
            m.setActiva(i != 4);
            em.persist(m);
            creadas.add(m);
        }

        List<Lectura> pendientes = new ArrayList<>();
        for (int i = 0; i < creadas.size(); i++) {
            Maquina m = creadas.get(i);
            if (i == 6) {
                continue; // sin lecturas
            }
            long in = 1000L * (i + 1), out = 500L * (i + 1), prem = 0;
            LocalDate fecha = INICIO.plusDays(i);
            pendientes.add(lectura(m, fecha, in, out, prem, Lectura.INICIAL, i == 5));
            pendientes.add(lectura(m, fecha, in, out, prem, Lectura.COPIA, i == 5));
            for (int n = 0; n < 40; n++) {
                fecha = fecha.plusDays(azar.nextInt(3)); // a veces el mismo día
                in += azar.nextInt(900);
                out += azar.nextInt(600);
                prem += azar.nextInt(50);
                String tipo = Lectura.NORMAL;
                if (n == 20) {
                    tipo = Lectura.REINICIO;
                    in = azar.nextInt(100);
                    out = azar.nextInt(100);
                    prem = 0;
                }
                boolean anulada = i == 5 || azar.nextInt(8) == 0;
                pendientes.add(lectura(m, fecha, in, out, prem, tipo, anulada));
            }
        }
        // Guardadas en desorden: los ID no siguen a las fechas ni a las máquinas
        Collections.shuffle(pendientes, azar);
        pendientes.forEach(em::persist);
        em.getTransaction().commit();
    }

    private static Lectura lectura(Maquina m, LocalDate fecha, long in, long out, long prem, String tipo,
            boolean anulada) {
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
        return l;
    }

    private static List<LocalDate[]> rangos() {
        return List.of(
                new LocalDate[] {null, null},
                new LocalDate[] {INICIO.plusDays(10), INICIO.plusDays(40)},
                new LocalDate[] {INICIO.plusDays(25), INICIO.plusDays(25)},
                new LocalDate[] {INICIO.plusYears(3), INICIO.plusYears(4)});
    }

    @Test
    void laConsultaUnicaDaPorMaquinaLasMismasLecturasEnElMismoOrden() {
        List<Lectura> todas = lecturas.validasDeTodasLasMaquinas();
        for (Maquina m : maquinas) {
            List<Long> antes = lecturas.findByMaquinaIdAndAnuladaFalseOrderByFechaAscIdAsc(m.getId())
                    .stream().map(Lectura::getId).toList();
            List<Long> ahora = todas.stream().filter(l -> l.getMaquina().getId().equals(m.getId()))
                    .map(Lectura::getId).toList();
            assertEquals(antes, ahora, "máquina " + m.getCodigo());
        }
    }

    @Test
    void filasDeTodasLasMaquinasIgualQueMaquinaPorMaquina() {
        int comparadas = 0;
        for (LocalDate[] r : rangos()) {
            List<FilaContador> antes = new ArrayList<>();
            for (Maquina m : maquinas) {
                antes.addAll(servicio.filas(m.getId(), r[0], r[1]));
            }
            em.clear();
            List<FilaContador> ahora = servicio.filas(null, r[0], r[1]);

            assertEquals(antes.size(), ahora.size(), "cantidad de filas en " + r[0] + " – " + r[1]);
            for (int i = 0; i < antes.size(); i++) {
                FilaContador a = antes.get(i);
                FilaContador b = ahora.get(i);
                String donde = "fila " + i + " del rango " + r[0] + " – " + r[1];
                assertEquals(a.lectura().getId(), b.lectura().getId(), donde);
                assertEquals(a.diferencia(), b.diferencia(), donde);
                assertEquals(a.total(), b.total(), donde);
            }
            comparadas += antes.size();
        }
        assertTrue(comparadas > 200, "la prueba debe comparar muchas filas, comparó " + comparadas);
    }

    @Test
    void utilidadesDelCasinoIgualQueMaquinaPorMaquina() {
        for (LocalDate[] r : rangos()) {
            Map<Long, LecturaService.UtilidadMaquina> ahora = servicio.utilidadesPorMaquina(r[0], r[1]);
            for (Maquina m : maquinas) {
                LecturaService.UtilidadMaquina u = LecturaService.utilidadDe(ahora, m);
                String donde = "máquina " + m.getCodigo() + ", rango " + r[0] + " – " + r[1];
                assertEquals(servicio.tieneLecturas(m, r[0], r[1]), u.tieneLecturas(), donde);
                assertEquals(servicio.utilidad(m, r[0], r[1]), u.utilidad(), donde);
            }
        }
    }

    @Test
    void todasLasMaquinasSeLeenConDosConsultasEnVezDeUnaPorMaquina() {
        Statistics estadisticas = fabrica.getStatistics();

        em.clear();
        estadisticas.clear();
        for (Maquina m : maquinas) {
            servicio.filas(m.getId(), null, null);
        }
        long antes = estadisticas.getPrepareStatementCount();

        em.clear();
        estadisticas.clear();
        servicio.filas(null, null, null);
        long ahora = estadisticas.getPrepareStatementCount();

        assertEquals(2, ahora, "máquinas + lecturas");
        assertTrue(antes >= maquinas.size(), "el camino de siempre hace al menos una consulta por máquina: " + antes);
    }
}
