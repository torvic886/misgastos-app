package com.misgastos.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.misgastos.MigracionesBase;
import com.misgastos.model.ClaveLiquidacion;
import com.misgastos.model.LocalDateConverter;
import com.misgastos.model.ParametroLiquidacion;
import com.misgastos.repository.ParametroLiquidacionRepository;
import jakarta.persistence.EntityManager;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.YearMonth;
import java.util.Map;
import org.hibernate.SessionFactory;
import org.hibernate.cfg.Configuration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.data.jpa.repository.support.JpaRepositoryFactory;
import org.springframework.test.util.ReflectionTestUtils;

/** Valores de la liquidación (DEC-114) sobre la tabla real de V32, en una base temporal. */
class ParametroLiquidacionServiceTest {

    private static final YearMonth DICIEMBRE = YearMonth.of(2026, 12);

    @TempDir
    Path carpeta;

    private final AuditoriaService auditoria = mock(AuditoriaService.class);
    private SessionFactory fabrica;
    private EntityManager em;
    private ParametroLiquidacionService servicio;

    @BeforeEach
    void preparar() throws Exception {
        Path db = carpeta.resolve("liquidacion.db");
        try (InputStream plantilla = getClass().getResourceAsStream("/plantilla/misgastos.db")) {
            Files.copy(plantilla, db);
        }
        MigracionesBase.aplicar(db);
        fabrica = new Configuration().addAnnotatedClass(ParametroLiquidacion.class)
            .addAttributeConverter(LocalDateConverter.class)
            .setProperty("hibernate.connection.url", "jdbc:sqlite:" + db.toString().replace('\\', '/'))
            .setProperty("hibernate.dialect", "org.hibernate.community.dialect.SQLiteDialect")
            .setProperty("hibernate.hbm2ddl.auto", "none").buildSessionFactory();
        em = fabrica.createEntityManager();
        servicio = new ParametroLiquidacionService();
        ReflectionTestUtils.setField(servicio, "repositorio",
            new JpaRepositoryFactory(em).getRepository(ParametroLiquidacionRepository.class));
        ReflectionTestUtils.setField(servicio, "auditoriaService", auditoria);
    }

    @AfterEach
    void cerrar() {
        em.close();
        fabrica.close();
    }

    @Test
    void laBaseEmpiezaConLosSeisValoresDeDiciembre() {
        Map<ClaveLiquidacion, ParametroLiquidacion> v = servicio.vigentes(DICIEMBRE);
        assertThat(v).hasSize(6);
        assertThat(texto(v, ClaveLiquidacion.PORCENTAJE)).isEqualTo("12 %");
        assertThat(texto(v, ClaveLiquidacion.COLJUEGOS)).isEqualTo("1 %");
        assertThat(texto(v, ClaveLiquidacion.IVA)).isEqualTo("$189.236");
        assertThat(texto(v, ClaveLiquidacion.ONLINE)).isEqualTo("$910.188");
        assertThat(texto(v, ClaveLiquidacion.GASTOS_ADMINISTRATIVOS)).isEqualTo("$1.339.000");
        assertThat(texto(v, ClaveLiquidacion.RETENCION)).isEqualTo("3 %");
        assertThat(servicio.vigentes(YearMonth.of(2026, 11))).doesNotContainKey(ClaveLiquidacion.IVA);
    }

    @Test
    void unValorNuevoNoCambiaLosMesesAnteriores() {
        enTransaccion(() -> servicio.crear(ClaveLiquidacion.IVA, new BigDecimal("200000"), YearMonth.of(2027, 1)));
        enTransaccion(() -> servicio.crear(ClaveLiquidacion.PORCENTAJE, new BigDecimal("12.5"), YearMonth.of(2027, 1)));
        assertThat(texto(servicio.vigentes(DICIEMBRE), ClaveLiquidacion.IVA)).isEqualTo("$189.236");
        assertThat(texto(servicio.vigentes(YearMonth.of(2027, 5)), ClaveLiquidacion.IVA)).isEqualTo("$200.000");
        assertThat(texto(servicio.vigentes(YearMonth.of(2027, 1)), ClaveLiquidacion.PORCENTAJE)).isEqualTo("12,5 %");
        verify(auditoria).registrarCambio(eq("CREAR_PARAMETRO_LIQUIDACION"), contains("$200.000 desde 2027-01"));
    }

    @Test
    void editarYEliminarQuedanRegistrados() {
        Long id = servicio.vigentes(DICIEMBRE).get(ClaveLiquidacion.ONLINE).getId();
        enTransaccion(() -> servicio.actualizar(id, new BigDecimal("950000"), DICIEMBRE));
        assertThat(texto(servicio.vigentes(DICIEMBRE), ClaveLiquidacion.ONLINE)).isEqualTo("$950.000");
        verify(auditoria).registrarCambio(eq("EDITAR_PARAMETRO_LIQUIDACION"), contains("$910.188"));
        enTransaccion(() -> servicio.eliminar(id));
        assertThat(servicio.vigentes(DICIEMBRE)).doesNotContainKey(ClaveLiquidacion.ONLINE);
        verify(auditoria).registrarCambio(eq("ELIMINAR_PARAMETRO_LIQUIDACION"), contains("Online"));
    }

    @Test
    void rechazaRepetidosYValoresImposibles() {
        assertThatThrownBy(() -> servicio.crear(ClaveLiquidacion.IVA, BigDecimal.TEN, DICIEMBRE))
            .hasMessageContaining("Ya hay un valor");
        assertThatThrownBy(() -> servicio.crear(ClaveLiquidacion.PORCENTAJE, new BigDecimal("101"), DICIEMBRE))
            .hasMessageContaining("entre 0 y 100");
        assertThatThrownBy(() -> servicio.crear(ClaveLiquidacion.ONLINE, new BigDecimal("-1"), DICIEMBRE))
            .hasMessageContaining("entre $0");
        assertThatThrownBy(() -> servicio.crear(ClaveLiquidacion.IVA, null, DICIEMBRE)).hasMessageContaining("Escribe");
    }

    private static String texto(Map<ClaveLiquidacion, ParametroLiquidacion> v, ClaveLiquidacion clave) {
        return ParametroLiquidacionService.mostrar(clave, v.get(clave).getValor());
    }

    private void enTransaccion(Runnable accion) {
        em.getTransaction().begin();
        accion.run();
        em.getTransaction().commit();
    }
}
