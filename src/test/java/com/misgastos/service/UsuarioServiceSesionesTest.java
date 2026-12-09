package com.misgastos.service;

import com.misgastos.model.Rol;
import com.misgastos.model.Usuario;
import com.misgastos.repository.UsuarioRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * TASK-010 / DT-015: desactivar, cambiar contraseña o eliminar revoca las sesiones recordadas.
 * Pruebas con mocks y usuarios ficticios: no tocan misgastos.db.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class UsuarioServiceSesionesTest {

    private static final String ADMIN = "admin_ficticio";
    private static final Long ID = 7L;

    @Mock
    private UsuarioRepository usuarioRepository;

    @Mock
    private AuditoriaService auditoriaService;

    @Mock
    private SesionRecordadaService sesionRecordadaService;

    @InjectMocks
    private UsuarioService service;

    private Usuario objetivo;

    private static Usuario usuario(Long id, String nombre, Rol rol, boolean activo) {
        Usuario u = new Usuario();
        u.setId(id);
        u.setUsername(nombre);
        u.setRol(rol.name());
        u.setActivo(activo);
        return u;
    }

    @BeforeEach
    void preparar() {
        objetivo = usuario(ID, "cajero_ficticio", Rol.USUARIO, true);
        when(usuarioRepository.findByUsername(ADMIN))
                .thenReturn(Optional.of(usuario(1L, ADMIN, Rol.ADMIN_GENERAL, true)));
        when(usuarioRepository.findById(ID)).thenReturn(Optional.of(objetivo));
        when(usuarioRepository.save(any(Usuario.class))).thenAnswer(i -> i.getArgument(0));
    }

    @Test
    void desactivarRevocaSusSesiones() {
        service.actualizarUsuario(ID, "cajero_ficticio", Rol.USUARIO.name(), false, ADMIN);
        verify(sesionRecordadaService).revocarSesiones(ID);
    }

    @Test
    void editarSinDesactivarConservaSusSesiones() {
        service.actualizarUsuario(ID, "cajero_renombrado", Rol.USUARIO.name(), true, ADMIN);
        verify(sesionRecordadaService, never()).revocarSesiones(any());
    }

    @Test
    void reactivarNoRevocaNiRestauraSesiones() {
        objetivo.setActivo(false);
        service.actualizarUsuario(ID, "cajero_ficticio", Rol.USUARIO.name(), true, ADMIN);
        verify(sesionRecordadaService, never()).revocarSesiones(any());
    }

    @Test
    void cambiarContrasenaRevocaSusSesiones() {
        service.cambiarPassword(ID, "clave-ficticia-nueva", ADMIN);
        verify(sesionRecordadaService).revocarSesiones(ID);
    }

    @Test
    void eliminarRevocaSusSesiones() {
        service.eliminarUsuario(ID, ADMIN);
        verify(sesionRecordadaService).revocarSesiones(ID);
        verify(usuarioRepository).delete(objetivo);
    }

    @Test
    void sinPermisoNoSeRevocaNada() {
        when(usuarioRepository.findByUsername("sin_permiso"))
                .thenReturn(Optional.of(usuario(2L, "sin_permiso", Rol.ADMINISTRADOR, true)));

        assertThatThrownBy(() -> service.cambiarPassword(ID, "otra-clave", "sin_permiso"))
                .hasMessageContaining("Administrador general");
        verify(sesionRecordadaService, never()).revocarSesiones(any());
    }
}
