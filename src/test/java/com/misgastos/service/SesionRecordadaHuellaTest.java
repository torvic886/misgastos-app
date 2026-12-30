package com.misgastos.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.misgastos.diagnostico.PermisosCarpeta;
import com.misgastos.model.SesionRecordada;
import com.misgastos.repository.SesionRecordadaRepository;
import jakarta.persistence.EntityManagerFactory;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.data.jpa.repository.support.JpaRepositoryFactory;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.orm.jpa.JpaTransactionManager;
import org.springframework.orm.jpa.LocalContainerEntityManagerFactoryBean;
import org.springframework.orm.jpa.SharedEntityManagerCreator;
import org.springframework.orm.jpa.vendor.HibernateJpaVendorAdapter;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionTemplate;
import java.util.Optional;
import org.springframework.orm.jpa.persistenceunit.PersistenceManagedTypes;

/**
 * DT-008: «Recordarme» guarda en la base solo la huella de la llave. Base SQLite temporal, usuarios
 * ficticios y la llave local en memoria (no toca el registro de Windows ni misgastos.db).
 */
class SesionRecordadaHuellaTest {

    @TempDir
    Path tmp;
    private LocalContainerEntityManagerFactoryBean fabrica;
    private TransactionTemplate tx;
    private SesionRecordadaRepository repo;
    private SesionRecordadaService service;
    private final String[] llaveLocal = {null};

    @BeforeEach
    void preparar() {
        DriverManagerDataSource ds = new DriverManagerDataSource("jdbc:sqlite:" + tmp.resolve("prueba.db"));
        ds.setDriverClassName("org.sqlite.JDBC");
        fabrica = new LocalContainerEntityManagerFactoryBean();
        fabrica.setDataSource(ds);
        fabrica.setJpaVendorAdapter(new HibernateJpaVendorAdapter());
        fabrica.setManagedTypes(PersistenceManagedTypes
                .of(SesionRecordada.class.getName()));
        fabrica.setJpaPropertyMap(Map.of("hibernate.dialect", "org.hibernate.community.dialect.SQLiteDialect",
                "hibernate.hbm2ddl.auto", "create"));
        fabrica.afterPropertiesSet();
        EntityManagerFactory emf = fabrica.getObject();
        tx = new TransactionTemplate(new JpaTransactionManager(emf));
        repo = new JpaRepositoryFactory(SharedEntityManagerCreator.createSharedEntityManager(emf))
                .getRepository(SesionRecordadaRepository.class);

        service = new SesionRecordadaService();
        ReflectionTestUtils.setField(service, "sesionRepository", repo);
        service.usarAlmacen(new SesionRecordadaService.AlmacenLocal() {
            @Override public String leer() { return llaveLocal[0]; }
            @Override public void guardar(String token) { llaveLocal[0] = token; }
            @Override public void borrar() { llaveLocal[0] = null; }
        });
    }

    private Optional<Long> validar() {
        return tx.execute(s -> service.validarSesionLocal());
    }

    private List<SesionRecordada> todas() {
        return tx.execute(s -> repo.findAll());
    }

    @AfterEach
    void cerrar() {
        fabrica.destroy();
    }

    @Test
    void laBaseGuardaLaHuellaYLaLlaveLocalSigueSirviendo() {
        tx.executeWithoutResult(s -> service.crearSesionRecordada(7L));

        String enBase = tx.execute(s -> repo.findByUsuarioId(7L).orElseThrow().getToken());
        assertThat(llaveLocal[0]).isNotNull();
        assertThat(enBase).hasSize(SesionRecordadaService.LARGO_HUELLA)
                .isNotEqualTo(llaveLocal[0])
                .isEqualTo(SesionRecordadaService.huella(llaveLocal[0]));
        assertThat(validar()).contains(7L);
    }

    @Test
    void loQueTraeUnaCopiaDeLaBaseNoSirveComoLlave() {
        tx.executeWithoutResult(s -> service.crearSesionRecordada(7L));
        String copiadoDeUnRespaldo = tx.execute(s -> repo.findByUsuarioId(7L).orElseThrow().getToken());

        llaveLocal[0] = copiadoDeUnRespaldo;   // alguien pone en su equipo lo que vio en un respaldo
        assertThat(validar()).isEmpty();
        assertThat(llaveLocal[0]).isNull();     // y la llave inválida se descarta
    }

    @Test
    void alArrancarSeBorranLasVencidasYLasAntiguasSinHuella() {
        tx.executeWithoutResult(s -> service.crearSesionRecordada(1L));   // vigente y con huella: se queda
        tx.executeWithoutResult(s -> {
            repo.save(new SesionRecordada(2L, UUID.randomUUID().toString(), LocalDateTime.now().plusDays(5)));
            repo.save(new SesionRecordada(3L, SesionRecordadaService.huella("vencida"), LocalDateTime.now().minusDays(1)));
        });

        tx.executeWithoutResult(s -> service.limpiarAlArrancar());

        assertThat(todas()).extracting(SesionRecordada::getUsuarioId).containsExactly(1L);
        assertThat(validar()).contains(1L);
    }

    @Test
    void permisosPropiosYAjenos() {
        String yo = System.getProperty("user.name");
        assertThat(PermisosCarpetaAcceso.esPropia("EQUIPO\\" + yo, "EQUIPO\\otro")).isTrue();
        assertThat(PermisosCarpetaAcceso.esPropia("NT AUTHORITY\\SYSTEM", "EQUIPO\\" + yo)).isTrue();
        assertThat(PermisosCarpetaAcceso.esPropia("BUILTIN\\Administradores", "EQUIPO\\" + yo)).isTrue();
        assertThat(PermisosCarpetaAcceso.esPropia("BUILTIN\\Administrators", "EQUIPO\\" + yo)).isTrue();
        assertThat(PermisosCarpetaAcceso.esPropia("EQUIPO\\GrupoAjenoFicticio", "EQUIPO\\" + yo)).isFalse();
        assertThat(PermisosCarpetaAcceso.esPropia("BUILTIN\\Usuarios", "EQUIPO\\" + yo)).isFalse();
    }

    /** Acceso al método de paquete de PermisosCarpeta desde este paquete de pruebas. */
    private static final class PermisosCarpetaAcceso {
        static boolean esPropia(String cuenta, String dueno) {
            return (boolean) ReflectionTestUtils.invokeMethod(PermisosCarpeta.class, "esPropia", cuenta, dueno);
        }
    }
}
