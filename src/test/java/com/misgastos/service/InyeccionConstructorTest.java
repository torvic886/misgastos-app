package com.misgastos.service;

import com.misgastos.repository.ClienteRepository;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.GenericApplicationContext;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

/**
 * Fase 4 del plan de calidad: Spring crea por constructor los servicios que dejaron la inyección
 * por campo, con las mismas dependencias de antes. Contexto mínimo con dobles, sin base ni JavaFX
 * (la prueba de arranque completo no corre sin JavaFX).
 */
class InyeccionConstructorTest {

    @Test
    void springCreaLosServiciosConSusDependencias() {
        GastoService gastos = mock(GastoService.class);
        ClienteRepository clientes = mock(ClienteRepository.class);
        AuditoriaService auditoria = mock(AuditoriaService.class);

        try (GenericApplicationContext contexto = new GenericApplicationContext()) {
            contexto.registerBean(GastoService.class, () -> gastos);
            contexto.registerBean(ClienteRepository.class, () -> clientes);
            contexto.registerBean(AuditoriaService.class, () -> auditoria);
            contexto.registerBean(InformeService.class);
            contexto.registerBean(ClienteService.class);
            contexto.refresh();

            InformeService informe = contexto.getBean(InformeService.class);
            ClienteService cliente = contexto.getBean(ClienteService.class);
            assertThat(ReflectionTestUtils.getField(informe, "gastoService")).isSameAs(gastos);
            assertThat(ReflectionTestUtils.getField(cliente, "clienteRepository")).isSameAs(clientes);
            assertThat(ReflectionTestUtils.getField(cliente, "auditoriaService")).isSameAs(auditoria);
        }
    }
}
