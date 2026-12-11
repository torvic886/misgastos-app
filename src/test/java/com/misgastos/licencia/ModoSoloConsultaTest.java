package com.misgastos.licencia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import java.nio.file.Path;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.orm.jpa.JpaTransactionManager;
import org.springframework.orm.jpa.LocalContainerEntityManagerFactoryBean;
import org.springframework.orm.jpa.vendor.HibernateJpaVendorAdapter;
import org.springframework.transaction.support.TransactionTemplate;
import sinteticos.EntidadesSinteticas.Log;
import sinteticos.EntidadesSinteticas.Nota;
import org.springframework.orm.jpa.EntityManagerFactoryUtils;
import org.springframework.orm.jpa.persistenceunit.PersistenceManagedTypes;

/**
 * Modo solo consulta con Hibernate y el gestor de transacciones de Spring sobre una base SQLite temporal y
 * entidades sintéticas: comprueba que se rechaza guardar, que el mensaje llega claro y que se puede leer.
 */
class ModoSoloConsultaTest {

    @TempDir
    Path tmp;
    private LocalContainerEntityManagerFactoryBean fabrica;
    private TransactionTemplate tx;
    private EntityManagerFactory emf;

    @BeforeEach
    void preparar() {
        DriverManagerDataSource ds = new DriverManagerDataSource("jdbc:sqlite:" + tmp.resolve("prueba.db"));
        ds.setDriverClassName("org.sqlite.JDBC");
        fabrica = new LocalContainerEntityManagerFactoryBean();
        fabrica.setDataSource(ds);
        fabrica.setJpaVendorAdapter(new HibernateJpaVendorAdapter());
        fabrica.setManagedTypes(PersistenceManagedTypes
                .of(Nota.class.getName(), Log.class.getName()));
        fabrica.setJpaPropertyMap(Map.of("hibernate.dialect", "org.hibernate.community.dialect.SQLiteDialect",
                "hibernate.hbm2ddl.auto", "create", "hibernate.session_factory.statement_inspector",
                ModoSoloConsulta.class.getName()));
        fabrica.afterPropertiesSet();
        emf = fabrica.getObject();
        tx = new TransactionTemplate(new JpaTransactionManager(emf));
    }

    @AfterEach
    void cerrar() {
        ModoSoloConsulta.desactivar();
        fabrica.destroy();
    }

    private EntityManager em() {
        return EntityManagerFactoryUtils.getTransactionalEntityManager(emf);
    }

    private Long crearNota(String texto) {
        return tx.execute(s -> {
            Nota n = new Nota();
            n.texto = texto;
            em().persist(n);
            return n.id;
        });
    }

    @Test
    void sinModoSeGuardaNormal() {
        assertThat(crearNota("uno")).isNotNull();
    }

    @Test
    void enModoNoDejaCrearYElMensajeEsClaro() {
        ModoSoloConsulta.activar();
        assertThatThrownBy(() -> crearNota("dos")).hasMessage(ModoSoloConsulta.MENSAJE);
    }

    @Test
    void enModoNoDejaModificarAlConfirmar() {
        Long id = crearNota("original");
        ModoSoloConsulta.activar();
        assertThatThrownBy(() -> tx.executeWithoutResult(s -> em().find(Nota.class, id).texto = "cambiado"))
                .hasMessage(ModoSoloConsulta.MENSAJE);
        ModoSoloConsulta.desactivar();
        assertThat((String) tx.execute(s -> em().find(Nota.class, id).texto)).isEqualTo("original");
    }

    @Test
    void enModoNoDejaBorrarNiConConsultaNativa() {
        Long id = crearNota("x");
        ModoSoloConsulta.activar();
        assertThatThrownBy(() -> tx.executeWithoutResult(
                s -> em().createNativeQuery("DELETE FROM nota_sintetica WHERE id = " + id).executeUpdate()))
                .hasMessageContaining("modo solo consulta");
    }

    @Test
    void enModoSePuedeLeerYEscribirElRegistroDeCambios() {
        Long id = crearNota("visible");
        ModoSoloConsulta.activar();
        assertThat((String) tx.execute(s -> em().find(Nota.class, id).texto)).isEqualTo("visible");
        tx.executeWithoutResult(s -> {
            Log l = new Log();
            l.detalle = "LOGIN";
            em().persist(l);
        });
    }

    @Test
    void reconoceLasSentenciasDeEscritura() {
        assertThat(ModoSoloConsulta.bloquea("insert into gastos (a) values (?)")).isTrue();
        assertThat(ModoSoloConsulta.bloquea("  UPDATE empleado set x=? where id=?")).isTrue();
        assertThat(ModoSoloConsulta.bloquea("delete from programacion where id=?")).isTrue();
        assertThat(ModoSoloConsulta.bloquea("insert or replace into turno values (?)")).isTrue();
        assertThat(ModoSoloConsulta.bloquea("select * from gastos where texto = 'update x'")).isFalse();
        assertThat(ModoSoloConsulta.bloquea("insert into auditoria_logs (a) values (?)")).isFalse();
        assertThat(ModoSoloConsulta.bloquea("insert into sesiones_recordadas (a) values (?)")).isFalse();
    }
}
