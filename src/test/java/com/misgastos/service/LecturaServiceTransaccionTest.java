package com.misgastos.service;

import com.misgastos.MigracionesBase;
import com.misgastos.model.Lectura;
import com.misgastos.model.LocalDateConverter;
import com.misgastos.model.Maquina;
import com.misgastos.repository.LecturaRepository;
import com.misgastos.repository.MaquinaRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.data.jpa.repository.support.JpaRepositoryFactory;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.orm.jpa.EntityManagerFactoryUtils;
import org.springframework.orm.jpa.JpaTransactionManager;
import org.springframework.orm.jpa.LocalContainerEntityManagerFactoryBean;
import org.springframework.orm.jpa.SharedEntityManagerCreator;
import org.springframework.orm.jpa.persistenceunit.PersistenceManagedTypes;
import org.springframework.orm.jpa.vendor.HibernateJpaVendorAdapter;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.TransactionManager;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/**
 * DT-021 (fase 5 del plan de calidad): «Editar lectura» guarda contadores y denominación en una sola
 * transacción. Usa transacciones reales de Spring (el mismo {@code @Transactional} de la clase) sobre
 * una copia temporal de la plantilla con sus migraciones, nunca la base real. El fallo del segundo
 * paso se provoca haciendo fallar el registro de cambios de la denominación. Datos sintéticos.
 */
class LecturaServiceTransaccionTest {

    private static final LocalDate DIA = LocalDate.of(2026, 3, 1);

    @TempDir
    Path carpeta;

    private LocalContainerEntityManagerFactoryBean fabrica;
    private EntityManagerFactory emf;
    private TransactionTemplate tx;
    private AuditoriaService auditoria;
    private LecturaService servicio;   // con transacciones, como lo usa el programa
    private Long idPeriodo3;
    private Long idCopia;

    @BeforeEach
    void preparar() throws Exception {
        Path db = carpeta.resolve("transaccion.db");
        try (InputStream plantilla = getClass().getResourceAsStream("/plantilla/misgastos.db")) {
            Files.copy(plantilla, db);
        }
        MigracionesBase.aplicar(db);

        DriverManagerDataSource ds = new DriverManagerDataSource("jdbc:sqlite:" + db.toString().replace('\\', '/'));
        ds.setDriverClassName("org.sqlite.JDBC");
        fabrica = new LocalContainerEntityManagerFactoryBean();
        fabrica.setDataSource(ds);
        fabrica.setJpaVendorAdapter(new HibernateJpaVendorAdapter());
        fabrica.setManagedTypes(PersistenceManagedTypes.of(
                Maquina.class.getName(), Lectura.class.getName(), LocalDateConverter.class.getName()));
        fabrica.setJpaPropertyMap(Map.of(
                "hibernate.dialect", "org.hibernate.community.dialect.SQLiteDialect",
                "hibernate.hbm2ddl.auto", "none",
                "hibernate.physical_naming_strategy",
                "org.hibernate.boot.model.naming.CamelCaseToUnderscoresNamingStrategy",
                "hibernate.implicit_naming_strategy",
                "org.springframework.boot.hibernate.SpringImplicitNamingStrategy"));
        fabrica.afterPropertiesSet();
        emf = fabrica.getObject();
        JpaTransactionManager transacciones = new JpaTransactionManager(emf);
        tx = new TransactionTemplate(transacciones);

        EntityManager compartido = SharedEntityManagerCreator.createSharedEntityManager(emf);
        JpaRepositoryFactory repos = new JpaRepositoryFactory(compartido);
        auditoria = mock(AuditoriaService.class);
        LecturaService destino = new LecturaService();
        ReflectionTestUtils.setField(destino, "lecturaRepository", repos.getRepository(LecturaRepository.class));
        ReflectionTestUtils.setField(destino, "maquinaRepository", repos.getRepository(MaquinaRepository.class));
        ReflectionTestUtils.setField(destino, "auditoriaService", auditoria);
        ProxyFactory proxy = new ProxyFactory(destino);
        proxy.setProxyTargetClass(true);
        TransactionManager gestor = transacciones; // constructor vigente (el de PlatformTransactionManager está obsoleto)
        proxy.addAdvice(new TransactionInterceptor(gestor, new AnnotationTransactionAttributeSource()));
        servicio = (LecturaService) proxy.getProxy();

        tx.executeWithoutResult(s -> {
            Maquina m = new Maquina();
            m.setCodigo(101L);
            m.setDenominacion(new BigDecimal("10"));
            m.setFechaAlta(DIA);
            m.setActiva(true);
            em().persist(m);
            em().persist(lectura(m, DIA, 1000, 500, 10, 1, Lectura.NORMAL));
            Lectura p3 = lectura(m, DIA.plusDays(4), 2000, 900, 20, 3, Lectura.NORMAL);
            em().persist(p3);
            Lectura copia = lectura(m, DIA.plusDays(4), 2000, 900, 20, 1, Lectura.COPIA);
            em().persist(copia);
            em().flush();
            idPeriodo3 = p3.getId();
            idCopia = copia.getId();
        });
    }

    @AfterEach
    void cerrar() {
        fabrica.destroy();
    }

    @Test
    void guardaContadoresYDenominacionJuntos() {
        servicio.editarConDenominacion(idPeriodo3, DIA.plusDays(5), 2100L, 950L, 25L, null, new BigDecimal("0.50"));

        Lectura p3 = leer(idPeriodo3);
        Lectura copia = leer(idCopia);
        assertThat(p3.getContadorIn()).isEqualTo(2100);
        assertThat(p3.getDenominacion()).isEqualByComparingTo("0.50");
        assertThat(copia.getContadorIn()).isEqualTo(2100);
        assertThat(copia.getDenominacion()).isEqualByComparingTo("0.50");
        verify(auditoria).registrarCambio(eq("EDITAR_LECTURA"), anyString());
        verify(auditoria).registrarCambio(eq("EDITAR_DENOMINACION_LECTURA"), anyString());
    }

    @Test
    void sinDenominacionNuevaSoloEditaLosContadores() {
        servicio.editarConDenominacion(idPeriodo3, DIA.plusDays(4), 2100L, 950L, 25L, null, null);

        assertThat(leer(idPeriodo3).getContadorIn()).isEqualTo(2100);
        assertThat(leer(idPeriodo3).getDenominacion()).isEqualByComparingTo("10");
        verify(auditoria, never()).registrarCambio(eq("EDITAR_DENOMINACION_LECTURA"), anyString());
    }

    @Test
    void siFallaLaDenominacionNoQuedaNadaGuardado() {
        doThrow(new IllegalStateException("fallo sintético"))
                .when(auditoria).registrarCambio(eq("EDITAR_DENOMINACION_LECTURA"), anyString());

        assertThatThrownBy(() -> servicio.editarConDenominacion(
                idPeriodo3, DIA.plusDays(5), 2100L, 950L, 25L, null, new BigDecimal("0.50")))
                .hasMessage("fallo sintético");

        Lectura p3 = leer(idPeriodo3);
        assertThat(p3.getContadorIn()).isEqualTo(2000);
        assertThat(p3.getFecha()).isEqualTo(DIA.plusDays(4));
        assertThat(p3.getDenominacion()).isEqualByComparingTo("10");
        assertThat(leer(idCopia).getContadorIn()).isEqualTo(2000);
    }

    @Test
    void conLasDosLlamadasDeAntesElFalloDejabaLosContadoresGuardados() {
        // Evidencia del hallazgo: así guardaba el diálogo hasta la fase 5
        doThrow(new IllegalStateException("fallo sintético"))
                .when(auditoria).registrarCambio(eq("EDITAR_DENOMINACION_LECTURA"), anyString());

        servicio.editar(idPeriodo3, DIA.plusDays(5), 2100L, 950L, 25L, null);
        assertThatThrownBy(() -> servicio.editarDenominacion(idPeriodo3, new BigDecimal("0.50")))
                .hasMessage("fallo sintético");

        Lectura p3 = leer(idPeriodo3);
        assertThat(p3.getContadorIn()).isEqualTo(2100);
        assertThat(p3.getDenominacion()).isEqualByComparingTo("10");
    }

    // ---------- apoyo ----------

    private EntityManager em() {
        return EntityManagerFactoryUtils.getTransactionalEntityManager(emf);
    }

    private Lectura leer(Long id) {
        return tx.execute(s -> em().find(Lectura.class, id));
    }

    private static Lectura lectura(Maquina m, LocalDate fecha, long in, long out, long prem, int periodo,
            String tipo) {
        Lectura l = new Lectura();
        l.setMaquina(m);
        l.setFecha(fecha);
        l.setContadorIn(in);
        l.setContadorOut(out);
        l.setContadorPrem(prem);
        l.setPeriodo(periodo);
        l.setTipo(tipo);
        l.setDenominacion(m.getDenominacion());
        return l;
    }
}
