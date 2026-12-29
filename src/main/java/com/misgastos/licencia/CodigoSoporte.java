package com.misgastos.licencia;

import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.SecureRandom;
import java.security.Signature;
import java.security.spec.X509EncodedKeySpec;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Código de soporte (DEC-027): reemplaza la contraseña universal para dar soporte o recuperar el
 * acceso del Administrador general.
 *
 * 1. El programa muestra un código de solicitud corto, al azar, con dígito de control: «S-7KQ2-M9XA».
 * 2. El proveedor lo firma con su llave privada (GeneradorLicencias soporte S-7KQ2-M9XA) y devuelve
 *    el código de desbloqueo: la firma Ed25519 en base32 legible, en bloques de 4.
 * 3. El programa la verifica con la llave pública (la de las licencias o la de emergencia).
 *
 * Cada solicitud sirve una sola vez y solo mientras esté abierta: vive en memoria y se descarta al
 * cerrar la ventana. No hay secretos dentro del programa: solo llaves públicas.
 *
 * Hay dos clases (DEC-080): «S-» da acceso al Administrador general; «U-» solo deja que un usuario
 * restablezca su propia contraseña. La clase va en la firma: un código de una no sirve para la otra.
 */
public final class CodigoSoporte {

    private static final Logger log = LoggerFactory.getLogger(CodigoSoporte.class);

    /** Base32 de Crockford: sin I, L, O ni U, para que no se confundan al dictar. */
    static final String ALFABETO = "0123456789ABCDEFGHJKMNPQRSTVWXYZ";
    static final String PREFIJO_FIRMA = "SOPORTE|";
    static final String PREFIJO_FIRMA_USUARIO = "USUARIO|";
    /** Corre el dígito de control de «U-»: si se dicta sin la U, se nota. Igual en GeneradorLicencias. */
    static final int CORRIMIENTO_USUARIO = 11;
    private static final int LARGO_AZAR = 7;
    private static final SecureRandom AZAR = new SecureRandom();

    /**
     * Llaves públicas de emergencia (DEC-027): la del par que el proveedor guarda fuera de uso por si
     * pierde o le roban la principal. Se agregan aquí al crearla con «GeneradorLicencias claves-emergencia».
     */
    static final List<String> LLAVES_EMERGENCIA = List.of(
            // Creada por el proveedor el 2026-12-10; su llave privada se guarda fuera de uso
            "MCowBQYDK2VwAyEArHX9eF4GemiRzpBoOGQAxcysHX0I/fFJ2PSXc0YpkRs=");

    private final List<PublicKey> llaves;
    private Solicitud abierta;

    /** Con las llaves reales: la de las licencias y las de emergencia. */
    public static CodigoSoporte conLlavesDelPrograma() {
        List<String> base64 = new ArrayList<>();
        base64.add(LicenciaService.clavePublica());
        base64.addAll(LLAVES_EMERGENCIA);
        return new CodigoSoporte(base64);
    }

    CodigoSoporte(List<String> llavesPublicasBase64) {
        List<PublicKey> l = new ArrayList<>();
        for (String b : llavesPublicasBase64) {
            try {
                l.add(KeyFactory.getInstance("Ed25519")
                        .generatePublic(new X509EncodedKeySpec(Base64.getDecoder().decode(b.trim()))));
            } catch (Exception e) {
                log.warn("Llave pública de soporte no válida; se ignora ({})", e.getClass().getSimpleName());
            }
        }
        this.llaves = List.copyOf(l);
    }

    // ==================== SOLICITUD ====================

    /** Una solicitud nueva; la anterior deja de servir. Devuelve el código para mostrar: «S-7KQ2-M9XA». */
    public String nuevaSolicitud() {
        return abrir(null);
    }

    /** Solicitud «U-7KQ2-M9XA» para que {@code username} restablezca solo su propia contraseña (DEC-080). */
    public String nuevaSolicitudUsuario(String username) {
        if (username == null || username.isBlank()) {
            throw new IllegalArgumentException("Escribe el usuario");
        }
        return abrir(username);
    }

    private String abrir(String cuenta) {
        StringBuilder sb = new StringBuilder(LARGO_AZAR + 1);
        for (int i = 0; i < LARGO_AZAR; i++) {
            sb.append(ALFABETO.charAt(AZAR.nextInt(32)));
        }
        sb.append(cuenta == null ? control(sb) : controlUsuario(sb));
        abierta = new Solicitud(sb.toString(), cuenta);
        return abierta.mostrar();
    }

    /** Dígito de control: detecta una letra mal dictada o dos letras cambiadas de lugar. */
    static char control(CharSequence datos) {
        int suma = 0;
        for (int i = 0; i < datos.length(); i++) {
            suma += (i + 1) * ALFABETO.indexOf(datos.charAt(i));
        }
        return ALFABETO.charAt(suma % 31);
    }

    static char controlUsuario(CharSequence datos) {
        return ALFABETO.charAt((ALFABETO.indexOf(control(datos)) + CORRIMIENTO_USUARIO) % 31);
    }

    /** Descarta la solicitud abierta (al cerrar la ventana). */
    public void cerrar() {
        abierta = null;
    }

    // ==================== VERIFICACIÓN ====================

    /**
     * Comprueba el código de desbloqueo contra la solicitud abierta. Si es válido, la solicitud se
     * gasta y se devuelve la autorización para usar una sola vez.
     */
    public Optional<Autorizacion> verificar(String codigoDesbloqueo) {
        Solicitud s = abierta;
        if (s == null || codigoDesbloqueo == null) {
            return Optional.empty();
        }
        byte[] firma = decodificar(normalizar(codigoDesbloqueo), 64);
        if (firma == null) {
            log.info("Código de soporte rechazado: formato incorrecto");
            return Optional.empty();
        }
        byte[] contenido = ((s.cuenta == null ? PREFIJO_FIRMA : PREFIJO_FIRMA_USUARIO) + s.codigo).getBytes(StandardCharsets.UTF_8);
        for (PublicKey llave : llaves) {
            try {
                Signature v = Signature.getInstance("Ed25519");
                v.initVerify(llave);
                v.update(contenido);
                if (v.verify(firma)) {
                    abierta = null;   // un solo uso
                    log.info("Código de soporte aceptado para la solicitud {}", s.mostrar());
                    return Optional.of(new Autorizacion(s.mostrar(), s.cuenta));
                }
            } catch (Exception e) {
                log.debug("No se pudo verificar con una de las llaves ({})", e.getClass().getSimpleName());
            }
        }
        log.info("Código de soporte rechazado: la firma no corresponde a la solicitud {}", s.mostrar());
        return Optional.empty();
    }

    /** Mayúsculas, sin espacios, guiones ni saltos de línea; O→0 e I/L→1 como en Crockford. */
    static String normalizar(String texto) {
        StringBuilder sb = new StringBuilder();
        for (char c : texto.toUpperCase(Locale.ROOT).toCharArray()) {
            if (c == 'O') {
                c = '0';
            } else if (c == 'I' || c == 'L') {
                c = '1';
            }
            if (ALFABETO.indexOf(c) >= 0) {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    /** Base32 de Crockford a bytes; null si no tiene exactamente los caracteres de {@code bytes} bytes. */
    static byte[] decodificar(String texto, int bytes) {
        int caracteres = (bytes * 8 + 4) / 5;
        if (texto.length() != caracteres) {
            return null;
        }
        byte[] salida = new byte[bytes];
        long acumulado = 0;
        int bits = 0;
        int pos = 0;
        for (int i = 0; i < texto.length(); i++) {
            acumulado = (acumulado << 5) | ALFABETO.indexOf(texto.charAt(i));
            bits += 5;
            if (bits >= 8) {
                bits -= 8;
                if (pos < bytes) {
                    salida[pos++] = (byte) (acumulado >> bits);
                }
                acumulado &= (1L << bits) - 1;
            }
        }
        return salida;
    }

    /** Bytes a base32 de Crockford en bloques de 4 separados por guiones (lo usa el generador). */
    static String codificar(byte[] datos) {
        StringBuilder sb = new StringBuilder();
        long acumulado = 0;
        int bits = 0;
        for (byte b : datos) {
            acumulado = (acumulado << 8) | (b & 0xFF);
            bits += 8;
            while (bits >= 5) {
                bits -= 5;
                sb.append(ALFABETO.charAt((int) (acumulado >> bits) & 31));
            }
            acumulado &= (1L << bits) - 1;
        }
        if (bits > 0) {
            sb.append(ALFABETO.charAt((int) (acumulado << (5 - bits)) & 31));
        }
        StringBuilder bloques = new StringBuilder();
        for (int i = 0; i < sb.length(); i += 4) {
            if (i > 0) {
                bloques.append('-');
            }
            bloques.append(sb, i, Math.min(sb.length(), i + 4));
        }
        return bloques.toString();
    }

    /** {@code cuenta}: el usuario que restablece su contraseña, o null si es del Administrador general. */
    private record Solicitud(String codigo, String cuenta) {
        String mostrar() {
            return (cuenta == null ? "S-" : "U-") + codigo.substring(0, 4) + "-" + codigo.substring(4);
        }
    }

    /**
     * Permiso de un solo uso que da un código de soporte válido. Los servicios lo exigen para entrar
     * como Administrador general o restablecer su contraseña, y lo gastan al usarlo.
     */
    public static final class Autorizacion {
        private final String solicitud;
        private boolean usada;

        private final String cuenta;

        private Autorizacion(String solicitud, String cuenta) {
            this.solicitud = solicitud;
            this.cuenta = cuenta;
        }

        /** El único usuario que puede restablecer su contraseña con ella; vacío si es del Administrador general. */
        public Optional<String> cuenta() {
            return Optional.ofNullable(cuenta);
        }

        /** Gasta la autorización para algo del Administrador general; una de usuario no sirve. */
        public void gastarComoGeneral() {
            if (cuenta != null) {
                throw new IllegalStateException("Este código solo sirve para restablecer la contraseña de un usuario.");
            }
            gastar();
        }

        public String solicitud() {
            return solicitud;
        }

        /** Gasta la autorización; falla si ya se usó. */
        public synchronized void gastar() {
            if (usada) {
                throw new IllegalStateException("Este código de soporte ya se usó. Pide uno nuevo.");
            }
            usada = true;
        }
    }
}
