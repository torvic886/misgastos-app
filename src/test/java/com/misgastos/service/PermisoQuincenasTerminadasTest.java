package com.misgastos.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.misgastos.model.Usuario;
import com.misgastos.model.Ventana;
import com.misgastos.repository.UsuarioRepository;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

/** DEC-018: permiso «Modificar quincenas terminadas». Usuarios sintéticos, sin base de datos. */
class PermisoQuincenasTerminadasTest {

    private UsuarioRepository repo;
    private SesionActual sesion;
    private UsuarioService servicio;

    @BeforeEach
    void preparar() {
        repo = mock(UsuarioRepository.class);
        sesion = new SesionActual();
        servicio = new UsuarioService();
        ReflectionTestUtils.setField(servicio, "usuarioRepository", repo);
        ReflectionTestUtils.setField(servicio, "sesionActual", sesion);
    }

    @Test
    void elAdministradorGeneralSiempreLoTiene() {
        assertThat(Ventana.efectivas("ADMIN_GENERAL", "INICIO")).contains(Ventana.MODIFICAR_QUINCENAS);
        assertThat(puede("ADMIN_GENERAL", null)).isTrue();
    }

    @Test
    void losDemasNoLoTienenDeEntrada() {
        assertThat(Ventana.porDefecto("ADMINISTRADOR")).doesNotContain(Ventana.MODIFICAR_QUINCENAS)
                .contains(Ventana.TURNOS);
        assertThat(Ventana.porDefecto("USUARIO")).doesNotContain(Ventana.MODIFICAR_QUINCENAS);
        assertThat(puede("ADMINISTRADOR", null)).isFalse();
        assertThat(puede("ADMINISTRADOR", "INICIO,TURNOS")).isFalse();
    }

    @Test
    void siSeLeMarcaLoTiene() {
        assertThat(puede("ADMINISTRADOR", "INICIO,TURNOS,MODIFICAR_QUINCENAS")).isTrue();
        assertThat(puede("USUARIO", "INICIO,MODIFICAR_QUINCENAS")).isTrue();
    }

    @Test
    void sinSesionNoLoTiene() {
        assertThat(servicio.puedeModificarQuincenasTerminadas()).isFalse();
    }

    @Test
    void esUnPermisoSinPantallaYNoCambiaLasVentanas() {
        assertThat(Ventana.MODIFICAR_QUINCENAS.esPantalla()).isFalse();
        assertThat(Ventana.TURNOS.esPantalla()).isTrue();
        assertThat(Ventana.MODIFICAR_QUINCENAS.getGrupo()).isEqualTo("PERSONAS");
        // Los permisos guardados antes siguen leyéndose igual
        assertThat(Ventana.desdeTexto("INICIO,TURNOS")).containsExactlyInAnyOrder(Ventana.INICIO, Ventana.TURNOS);
    }

    private boolean puede(String rol, String permisos) {
        Usuario u = new Usuario();
        u.setId(7L);
        u.setUsername("sintetico");
        u.setRol(rol);
        u.setPermisos(permisos);
        when(repo.findById(7L)).thenReturn(Optional.of(u));
        sesion.iniciar(7L, "sintetico");
        return servicio.puedeModificarQuincenasTerminadas();
    }
}
