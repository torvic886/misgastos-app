package com.misgastos.licencia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.SecureRandom;
import java.security.Signature;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

/** Código de soporte (DEC-027) con llaves inventadas para la prueba; nunca la llave real del proveedor. */
public class CodigoSoporteTest {

    private final KeyPair principal = par();
    private final KeyPair emergencia = par();
    private final KeyPair ajena = par();
    private final CodigoSoporte codigo = new CodigoSoporte(List.of(publica(principal), publica(emergencia)));

    @Test
    void laSolicitudEsCortaLegibleYConDigitoDeControl() {
        String s = codigo.nuevaSolicitud();
        assertThat(s).matches("S-[0-9A-HJKMNP-TV-Z]{4}-[0-9A-HJKMNP-TV-Z]{4}");
        String datos = s.substring(2).replace("-", "");
        assertThat(CodigoSoporte.control(datos.substring(0, 7))).isEqualTo(datos.charAt(7));
    }

    @Test
    void unCodigoValidoSirveUnaSolaVez() {
        String s = codigo.nuevaSolicitud();
        String desbloqueo = firmar(principal, s);

        assertThat(codigo.verificar(desbloqueo)).isPresent();
        assertThat(codigo.verificar(desbloqueo)).isEmpty();
    }

    @Test
    void aceptaElCodigoPegadoConEspaciosSaltosYMinusculas() {
        String s = codigo.nuevaSolicitud();
        String sucio = " " + firmar(principal, s).toLowerCase(Locale.ROOT).replace("-", " ").replaceFirst(" ", "\n") + "\n";
        assertThat(codigo.verificar(sucio)).isPresent();
    }

    @Test
    void laLlaveDeEmergenciaTambienSirve() {
        String s = codigo.nuevaSolicitud();
        assertThat(codigo.verificar(firmar(emergencia, s))).isPresent();
    }

    @Test
    void rechazaOtraLlaveOtraSolicitudOVentanaCerrada() {
        String s = codigo.nuevaSolicitud();
        assertThat(codigo.verificar(firmar(ajena, s))).isEmpty();          // no es del proveedor

        String vieja = s;
        codigo.nuevaSolicitud();                                          // la anterior deja de servir
        assertThat(codigo.verificar(firmar(principal, vieja))).isEmpty();

        String otra = codigo.nuevaSolicitud();
        codigo.cerrar();                                                  // se cerró la ventana
        assertThat(codigo.verificar(firmar(principal, otra))).isEmpty();

        codigo.nuevaSolicitud();
        assertThat(codigo.verificar("ABCD-EFGH")).isEmpty();              // incompleto
        assertThat(codigo.verificar(null)).isEmpty();
    }

    @Test
    void elCodigoDeUsuarioYElDelGeneralNoSeMezclan() {
        String u = codigo.nuevaSolicitudUsuario("cajero_ficticio");
        assertThat(u).matches("U-[0-9A-HJKMNP-TV-Z]{4}-[0-9A-HJKMNP-TV-Z]{4}");
        assertThat(codigo.verificar(firmar(principal, u))).isEmpty();        // firmado como «S-»
        CodigoSoporte.Autorizacion a = codigo.verificar(firmarUsuario(principal, u)).orElseThrow();
        assertThat(a.cuenta()).contains("cajero_ficticio");
        assertThatThrownBy(a::gastarComoGeneral).hasMessageContaining("solo sirve");

        String s = codigo.nuevaSolicitud();
        assertThat(codigo.verificar(firmarUsuario(principal, s))).isEmpty(); // firmado como «U-»
        assertThat(codigo.verificar(firmar(principal, s)).orElseThrow().cuenta()).isEmpty();
    }

    @Test
    void laAutorizacionSeGastaAlUsarla() {
        String s = codigo.nuevaSolicitud();
        CodigoSoporte.Autorizacion a = codigo.verificar(firmar(principal, s)).orElseThrow();
        assertThat(a.solicitud()).isEqualTo(s);
        a.gastar();
        assertThatThrownBy(a::gastar).isInstanceOf(IllegalStateException.class).hasMessageContaining("ya se usó");
    }

    @Test
    void base32IdaYVuelta() {
        byte[] datos = new byte[64];
        new SecureRandom().nextBytes(datos);
        String texto = CodigoSoporte.codificar(datos);
        assertThat(texto).matches("([0-9A-HJKMNP-TV-Z]{1,4}-?)+");
        assertThat(CodigoSoporte.decodificar(CodigoSoporte.normalizar(texto), 64)).isEqualTo(datos);
    }

    @Test
    void lasLlavesRealesDelProgramaCargan() {
        // La de licencias es válida: con ella el código de soporte se puede verificar en producción
        CodigoSoporte real = CodigoSoporte.conLlavesDelPrograma();
        // Principal (licencias) + emergencia: las dos son llaves públicas Ed25519 válidas
        assertThat(CodigoSoporte.LLAVES_EMERGENCIA).hasSize(1);
        assertThat(((List<?>) ReflectionTestUtils.getField(real, "llaves")))
            .hasSize(2);
        real.nuevaSolicitud();
        assertThat(real.verificar(firmar(ajena, "S-0000-0000"))).isEmpty();
    }

    // ==================== AUXILIARES (hacen lo mismo que GeneradorLicencias soporte) ====================

    static String firmar(KeyPair par, String solicitudMostrada) {
        return firmar(par, solicitudMostrada, "SOPORTE|");
    }

    static String firmarUsuario(KeyPair par, String solicitudMostrada) {
        return firmar(par, solicitudMostrada, "USUARIO|");
    }

    private static String firmar(KeyPair par, String solicitudMostrada, String prefijo) {
        try {
            String datos = solicitudMostrada.substring(2).replace("-", "");
            Signature s = Signature.getInstance("Ed25519");
            s.initSign(par.getPrivate());
            s.update((prefijo + datos).getBytes(StandardCharsets.UTF_8));
            return CodigoSoporte.codificar(s.sign());
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    static KeyPair par() {
        try {
            return KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    static String publica(KeyPair par) {
        return Base64.getEncoder().encodeToString(par.getPublic().getEncoded());
    }

    public static CodigoSoporte.Autorizacion autorizacionDeUsuario(String username) {
        KeyPair p = par();
        CodigoSoporte c = new CodigoSoporte(List.of(publica(p)));
        return c.verificar(firmarUsuario(p, c.nuevaSolicitudUsuario(username))).orElseThrow();
    }

    /** Una autorización válida para las pruebas de los servicios. */
    public static CodigoSoporte.Autorizacion autorizacionDePrueba() {
        KeyPair p = par();
        CodigoSoporte c = new CodigoSoporte(List.of(publica(p)));
        return c.verificar(firmar(p, c.nuevaSolicitud())).orElseThrow();
    }
}
