package com.misgastos.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.misgastos.licencia.CodigoSoporte;
import com.misgastos.licencia.CodigoSoporteTest;
import com.misgastos.model.Rol;
import com.misgastos.model.Usuario;
import com.misgastos.repository.UsuarioRepository;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import java.util.Optional;

/** DEC-027: lo que permite un código de soporte, con mocks y cuentas ficticias. */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class UsuarioServiceSoporteTest {

    @Mock private UsuarioRepository usuarioRepository;
    @Mock private AuditoriaService auditoriaService;
    @Mock private SesionRecordadaService sesionRecordadaService;
    @InjectMocks private UsuarioService service;

    private Usuario general;

    @BeforeEach
    void preparar() {
        general = new Usuario();
        general.setId(1L);
        general.setUsername("general_ficticio");
        general.setRol(Rol.ADMIN_GENERAL.name());
        general.setActivo(true);
        general.setPassword("hash-anterior-ficticio");
        Usuario cajero = new Usuario();
        cajero.setId(2L);
        cajero.setUsername("cajero_ficticio");
        cajero.setRol(Rol.USUARIO.name());
        cajero.setActivo(true);
        when(usuarioRepository.findAll()).thenReturn(List.of(cajero, general));
        when(usuarioRepository.findById(1L)).thenReturn(Optional.of(general));
        when(usuarioRepository.save(any(Usuario.class))).thenAnswer(i -> i.getArgument(0));
    }

    @Test
    void entrarConSoporteDevuelveAlGeneralYQuedaEnAuditoria() {
        CodigoSoporte.Autorizacion a = CodigoSoporteTest.autorizacionDePrueba();

        assertThat(service.entrarConSoporte(a)).isSameAs(general);
        assertThat(general.getPassword()).isEqualTo("hash-anterior-ficticio");   // no cambia la contraseña
        verify(auditoriaService).registrarAccion(eq(1L), eq("SOPORTE_ACCESO"), startsWith("Acceso con código de soporte"));
        assertThatThrownBy(() -> service.entrarConSoporte(a)).hasMessageContaining("ya se usó");
    }

    @Test
    void elCodigoDeUsuarioSoloRestableceSuPropiaContrasena() {
        Usuario cajero = usuarioRepository.findAll().get(0);
        when(usuarioRepository.findByUsername("cajero_ficticio")).thenReturn(Optional.of(cajero));
        when(usuarioRepository.findByUsername("general_ficticio")).thenReturn(Optional.of(general));
        CodigoSoporte.Autorizacion a = CodigoSoporteTest.autorizacionDeUsuario("cajero_ficticio");

        assertThatThrownBy(() -> service.entrarConSoporte(a)).hasMessageContaining("solo sirve");
        assertThatThrownBy(() -> service.restablecerConSoporte(a, "nueva-clave-ficticia")).hasMessageContaining("solo sirve");
        assertThatThrownBy(() -> service.autorizarClaveRespaldo(a)).hasMessageContaining("solo sirve");
        assertThatThrownBy(() -> service.restablecerUsuarioConSoporte(a, "corta")).hasMessageContaining("al menos");
        assertThat(general.getPassword()).isEqualTo("hash-anterior-ficticio");

        assertThat(service.restablecerUsuarioConSoporte(a, "nueva-clave-ficticia")).isSameAs(cajero);
        assertThat(new BCryptPasswordEncoder().matches("nueva-clave-ficticia", cajero.getPassword())).isTrue();
        assertThat(cajero.getRol()).isEqualTo(Rol.USUARIO.name());
        verify(sesionRecordadaService).revocarSesiones(2L);
        verify(auditoriaService).registrarAccion(eq(2L), eq("SOPORTE_USUARIO"), startsWith("Restableció su propia"));
        assertThatThrownBy(() -> service.restablecerUsuarioConSoporte(a, "otra-clave-ficticia")).hasMessageContaining("ya se usó");
    }

    @Test
    void elCodigoDeUsuarioNoSirveParaElGeneralNiParaInactivos() {
        when(usuarioRepository.findByUsername("general_ficticio")).thenReturn(Optional.of(general));
        Usuario cajero = usuarioRepository.findAll().get(0);
        cajero.setActivo(false);
        when(usuarioRepository.findByUsername("cajero_ficticio")).thenReturn(Optional.of(cajero));

        for (String cuenta : List.of("general_ficticio", "cajero_ficticio")) {
            assertThatThrownBy(() -> service.restablecerUsuarioConSoporte(
                CodigoSoporteTest.autorizacionDeUsuario(cuenta), "nueva-clave-ficticia")).hasMessageContaining("no sirve");
        }
        verify(usuarioRepository, never()).save(any(Usuario.class));
    }

    @Test
    void laClaveDeRespaldoGastaElCodigoYAuditaSinTocarContrasenas() {
        CodigoSoporte.Autorizacion a = CodigoSoporteTest.autorizacionDePrueba();

        service.autorizarClaveRespaldo(a);

        verify(auditoriaService).registrarCambio(eq("SOPORTE_CLAVE_RESPALDO"), startsWith("Clave de Respaldo"));
        verify(usuarioRepository, never()).save(any(Usuario.class));
        assertThatThrownBy(() -> service.autorizarClaveRespaldo(a)).hasMessageContaining("ya se usó");
    }

    @Test
    void restablecerCambiaLaContrasenaCierraSesionesYAudita() {
        CodigoSoporte.Autorizacion a = CodigoSoporteTest.autorizacionDePrueba();

        service.restablecerConSoporte(a, "nueva-clave-ficticia");

        assertThat(new BCryptPasswordEncoder().matches("nueva-clave-ficticia", general.getPassword())).isTrue();
        verify(sesionRecordadaService).revocarSesiones(1L);
        verify(auditoriaService).registrarAccion(eq(1L), eq("SOPORTE_CONTRASENA"), startsWith("Contraseña restablecida"));
    }

    @Test
    void contrasenaCortaNoGastaElCodigo() {
        CodigoSoporte.Autorizacion a = CodigoSoporteTest.autorizacionDePrueba();

        assertThatThrownBy(() -> service.restablecerConSoporte(a, "corta"))
            .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("al menos 8");
        verify(sesionRecordadaService, never()).revocarSesiones(any());

        service.restablecerConSoporte(a, "ahora-si-larga");   // el código sigue sirviendo para el reintento
        verify(sesionRecordadaService).revocarSesiones(1L);
    }
}
