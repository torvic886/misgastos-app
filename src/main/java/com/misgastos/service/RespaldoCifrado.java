package com.misgastos.service;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.List;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;
import javax.crypto.AEADBadTagException;
import javax.crypto.Cipher;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Respaldo exportado cifrado (DEC-028), archivo «.mgbak».
 *
 * Formato: «EFBK» · versión (1 byte) · iteraciones PBKDF2 (int) · sal (16) · IV (12) · datos.
 * Los datos son la base comprimida (gzip) y cifrada con AES-256-GCM; la clave sale de la contraseña
 * con PBKDF2-HMAC-SHA256. La cabecera va como dato autenticado: si alguien la cambia, no abre.
 *
 * Sin la contraseña no hay forma de abrirlo: no hay llave maestra ni recuperación.
 */
public final class RespaldoCifrado {

    public static final String EXTENSION = "mgbak";
    public static final int LARGO_MINIMO = 8;

    private static final byte[] MARCA = "EFBK".getBytes(StandardCharsets.US_ASCII);
    private static final byte VERSION = 1;
    static final int ITERACIONES = 600_000;
    private static final int LARGO_SAL = 16;
    private static final int LARGO_IV = 12;
    private static final int BITS_TAG = 128;
    private static final SecureRandom AZAR = new SecureRandom();

    private RespaldoCifrado() {
    }

    /** La contraseña no abre el respaldo (o el archivo fue modificado). */
    public static final class ClaveIncorrecta extends Exception {
        private static final long serialVersionUID = 1L;

		ClaveIncorrecta() {
            super("La contraseña no corresponde a este respaldo.");
        }
    }

    /** ¿Es un respaldo cifrado? Se mira la marca, no la extensión. */
    public static boolean esCifrado(Path archivo) {
        try (InputStream in = Files.newInputStream(archivo)) {
            return Arrays.equals(in.readNBytes(MARCA.length), MARCA);
        } catch (IOException e) {
            return false;
        }
    }

    /** Cifra la base {@code origen} en {@code destino} (se escribe en un temporal y se mueve al final). */
    public static void cifrar(Path origen, Path destino, char[] clave) throws IOException, GeneralSecurityException {
        validarClave(clave);
        byte[] sal = aleatorio(LARGO_SAL);
        byte[] iv = aleatorio(LARGO_IV);
        byte[] cabecera = cabecera(ITERACIONES, sal, iv);

        ByteArrayOutputStream comprimido = new ByteArrayOutputStream();
        try (OutputStream gz = new GZIPOutputStream(comprimido)) {
            Files.copy(origen, gz);
        }
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.ENCRYPT_MODE, llave(clave, sal, ITERACIONES), new GCMParameterSpec(BITS_TAG, iv));
        c.updateAAD(cabecera);
        byte[] cifrado = c.doFinal(comprimido.toByteArray());

        Path temporal = destino.resolveSibling(destino.getFileName() + ".tmp");
        try {
            try (OutputStream out = Files.newOutputStream(temporal)) {
                out.write(cabecera);
                out.write(cifrado);
            }
            Files.move(temporal, destino, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temporal);
        }
    }

    /** Descifra {@code origen} y deja la base en {@code destino}. */
    public static void descifrar(Path origen, Path destino, char[] clave)
            throws IOException, GeneralSecurityException, ClaveIncorrecta {
        byte[] todo = Files.readAllBytes(origen);
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(todo));
        byte[] marca = in.readNBytes(MARCA.length);
        if (!Arrays.equals(marca, MARCA)) {
            throw new IOException("El archivo no es un respaldo cifrado de ExpenseFlow.");
        }
        byte version = in.readByte();
        if (version != VERSION) {
            throw new IOException("Este respaldo es de una versión más nueva del programa. Actualiza ExpenseFlow.");
        }
        int iteraciones = in.readInt();
        if (iteraciones < 10_000 || iteraciones > 10_000_000) {
            throw new IOException("El respaldo está dañado.");
        }
        byte[] sal = in.readNBytes(LARGO_SAL);
        byte[] iv = in.readNBytes(LARGO_IV);
        int largoCabecera = MARCA.length + 1 + 4 + LARGO_SAL + LARGO_IV;
        byte[] cabecera = Arrays.copyOf(todo, largoCabecera);

        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.DECRYPT_MODE, llave(clave, sal, iteraciones), new GCMParameterSpec(BITS_TAG, iv));
        c.updateAAD(cabecera);
        byte[] comprimido;
        try {
            comprimido = c.doFinal(todo, largoCabecera, todo.length - largoCabecera);
        } catch (AEADBadTagException e) {
            throw new ClaveIncorrecta();
        }
        try (InputStream gz = new GZIPInputStream(new ByteArrayInputStream(comprimido))) {
            Files.copy(gz, destino, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    public static void validarClave(char[] clave) {
        if (clave == null || clave.length < LARGO_MINIMO) {
            throw new IllegalArgumentException("La contraseña debe tener al menos " + LARGO_MINIMO + " caracteres.");
        }
    }

    // ==================== CONTRASEÑA PROPUESTA ====================

    /**
     * Contraseña fuerte y fácil de anotar: cuatro palabras y cuatro dígitos, «TIGRE-NUBE-PIEDRA-RIO-4821»
     * (unos 45 bits al azar; con 600 000 iteraciones de PBKDF2, probar todas lleva años).
     */
    public static String proponerClave() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 4; i++) {
            sb.append(PALABRAS.get(AZAR.nextInt(PALABRAS.size()))).append('-');
        }
        sb.append(String.format("%04d", AZAR.nextInt(10_000)));
        return sb.toString();
    }

    /** 256 palabras cortas, sin tildes ni eñes, fáciles de escribir y de leer en voz alta. */
    static final List<String> PALABRAS = List.of(
        "ABEJA", "ACERO", "AGUILA", "AJEDREZ", "ALBA", "ALCE", "ALGA", "ALMENDRA", "ANCLA", "ANGEL",
        "ANILLO", "ARCO", "ARENA", "ARPA", "ARROZ", "ASTRO", "ATLAS", "AVENA", "AZUL", "BAHIA",
        "BALSA", "BAMBU", "BANCO", "BARCO", "BARRO", "BATE", "BAUL", "BELLOTA", "BISONTE", "BOSQUE",
        "BOTA", "BRISA", "BRUJULA", "BUHO", "CABRA", "CACAO", "CACTUS", "CAFE", "CAJA", "CALMA",
        "CAMINO", "CAMPO", "CANELA", "CANOA", "CARACOL", "CASTOR", "CEBRA", "CEDRO", "CEREZA", "CIELO",
        "CISNE", "CLAVE", "COBRE", "COCO", "COFRE", "COMETA", "CONDOR", "CORAL", "CORONA", "COYOTE",
        "CRATER", "CUARZO", "CUBO", "CUMBRE", "DADO", "DELFIN", "DESIERTO", "DIAMANTE", "DIQUE", "DUNA",
        "ECO", "ELFO", "ESCUDO", "ESPIGA", "ESTRELLA", "FARO", "FELINO", "FIERRO", "FLAUTA", "FLOR",
        "FOCA", "FRESA", "FUEGO", "FUENTE", "GACELA", "GALAXIA", "GALLO", "GARZA", "GEMA", "GIRASOL",
        "GLACIAR", "GLOBO", "GOLFO", "GORILA", "GRANO", "GRILLO", "GRULLA", "GUITARRA", "HALCON", "HAMACA",
        "HELECHO", "HIELO", "HIERRO", "HOJA", "HONGO", "HORNO", "HUERTO", "HUMO", "IGLU", "IMAN",
        "INDIGO", "ISLA", "JADE", "JAGUAR", "JARDIN", "JARRA", "JAZMIN", "JIRAFA", "JUNCO", "KAYAK",
        "KIWI", "KOALA", "LAGO", "LAPIZ", "LAUREL", "LAVA", "LEMUR", "LEON", "LIBRO", "LIMA",
        "LINCE", "LIRIO", "LLAMA", "LLAVE", "LOBO", "LORO", "LUNA", "MADERA", "MAGMA", "MAIZ",
        "MANGO", "MANTA", "MAPA", "MAR", "MARFIL", "MARMOL", "MELON", "MENTA", "METEORO", "MIEL",
        "MIRLO", "MOLINO", "MONTE", "MORA", "MUSGO", "NARANJA", "NAVE", "NECTAR", "NIEBLA", "NIEVE",
        "NIDO", "NOGAL", "NORTE", "NUBE", "NUEZ", "OASIS", "OCASO", "OCEANO", "OLIVO", "OLMO",
        "ONDA", "OPALO", "ORCA", "ORO", "OSO", "OTONO", "PALMA", "PANDA", "PAPAYA", "PARQUE",
        "PATO", "PERLA", "PIEDRA", "PINO", "PIRATA", "PLANETA", "PLATA", "PLUMA", "POLEN", "PRADO",
        "PUENTE", "PUERTO", "PUMA", "QUESO", "QUETZAL", "RADAR", "RAIZ", "RAMA", "RANA", "RAYO",
        "REMO", "RIO", "ROBLE", "ROCA", "ROSA", "RUBI", "RUEDA", "SABANA", "SALMON", "SALVIA",
        "SAPO", "SAUCE", "SELVA", "SEMILLA", "SIERRA", "SIRENA", "SOL", "SOMBRA", "TAMBOR", "TANGO",
        "TAPIR", "TEJON", "TIGRE", "TIERRA", "TIZA", "TOPACIO", "TORRE", "TRIGO", "TRUENO", "TUCAN",
        "TULIPAN", "TUNEL", "UVA", "VALLE", "VAPOR", "VELA", "VERANO", "VIENTO", "VIOLETA", "VOLCAN",
        "YATE", "YEGUA", "YUCA", "ZAFIRO", "ZORRO", "ZUMO", "ABETO", "ACACIA", "ALAMO", "BRONCE",
        "CANGURO", "CERRO", "CIRUELA", "DUENDE", "ESTANQUE", "MANZANA");

    // ==================== AUXILIARES ====================

    private static byte[] cabecera(int iteraciones, byte[] sal, byte[] iv) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        DataOutputStream d = new DataOutputStream(b);
        d.write(MARCA);
        d.writeByte(VERSION);
        d.writeInt(iteraciones);
        d.write(sal);
        d.write(iv);
        return b.toByteArray();
    }

    private static SecretKeySpec llave(char[] clave, byte[] sal, int iteraciones) throws GeneralSecurityException {
        PBEKeySpec spec = new PBEKeySpec(clave, sal, iteraciones, 256);
        try {
            return new SecretKeySpec(
                    SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded(), "AES");
        } finally {
            spec.clearPassword();
        }
    }

    private static byte[] aleatorio(int largo) {
        byte[] b = new byte[largo];
        AZAR.nextBytes(b);
        return b;
    }
}
