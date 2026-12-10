import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.*;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.Locale;

/**
 * Generador de licencias y códigos de soporte de ExpenseFlow.
 *
 * Los comandos «claves» y «firmar» funcionan exactamente igual que antes. Nuevos (DEC-027):
 * «soporte», «comprobar» y «claves-emergencia». La llave privada nunca se muestra ni se copia.
 */
public class GeneradorLicencias {

    /** Base32 de Crockford, igual que CodigoSoporte en ExpenseFlow. No cambiar. */
    static final String ALFABETO = "0123456789ABCDEFGHJKMNPQRSTVWXYZ";
    static final String PREFIJO_SOPORTE = "SOPORTE|";

    static final String PRIVADA = "clave_privada.txt";
    static final String PUBLICA = "clave_publica.txt";
    static final String PRIVADA_EMERGENCIA = "clave_privada_emergencia.txt";
    static final String PUBLICA_EMERGENCIA = "clave_publica_emergencia.txt";

    public static void main(String[] a) throws Exception {
        try {
            if (a.length == 1 && a[0].equals("claves")) {
                claves();
            } else if ((a.length == 3 || a.length == 4) && a[0].equals("firmar")) {
                firmar(a[1], a[2], a.length == 4 ? a[3] : "");
            } else if ((a.length == 1 || a.length == 2) && a[0].equals("pendientes")) {
                pendientes(a.length == 2 ? leerDias(a[1]) : 30, LocalDate.now());
            } else if (a.length >= 2 && a[0].equals("soporte")) {
                boolean emergencia = a.length >= 3 && a[a.length - 1].equals("--emergencia");
                String nota = a.length >= 3 && !a[2].equals("--emergencia") ? a[2] : "";
                soporte(a[1], nota, emergencia);
            } else if (a.length == 1 && a[0].equals("comprobar")) {
                comprobar(PRIVADA, PUBLICA);
                if (Files.exists(Paths.get(PRIVADA_EMERGENCIA))) {
                    comprobar(PRIVADA_EMERGENCIA, PUBLICA_EMERGENCIA);
                }
            } else if (a.length == 1 && a[0].equals("claves-emergencia")) {
                clavesEmergencia();
            } else {
                uso();
            }
        } catch (Problema p) {
            System.out.println();
            System.out.println("ERROR: " + p.getMessage());
            System.exit(1);
        }
    }

    static void uso() {
        System.out.println("Uso:");
        System.out.println("  java GeneradorLicencias.java claves");
        System.out.println("  java GeneradorLicencias.java firmar <codigoEquipo> <AAAA-MM-DD> [\"cliente\"]");
        System.out.println("  java GeneradorLicencias.java pendientes [dias]   (por defecto 30)");
        System.out.println("  java GeneradorLicencias.java soporte <codigoSolicitud> [\"nota\"] [--emergencia]");
        System.out.println("  java GeneradorLicencias.java comprobar");
        System.out.println("  java GeneradorLicencias.java claves-emergencia");
    }

    // ==================== LICENCIAS (sin cambios) ====================

    static void claves() throws Exception {
        Path priv = Paths.get(PRIVADA);
        if (Files.exists(priv)) {
            System.out.println("Ya existe clave_privada.txt. No se sobrescribe.");
            return;
        }
        KeyPair kp = KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
        Files.writeString(priv, Base64.getEncoder().encodeToString(kp.getPrivate().getEncoded()));
        String pub = Base64.getEncoder().encodeToString(kp.getPublic().getEncoded());
        Files.writeString(Paths.get(PUBLICA), pub);
        System.out.println("Claves creadas. Clave PUBLICA (va dentro de la app):");
        System.out.println(pub);
    }

    static void firmar(String equipo, String vence, String cliente) throws Exception {
        LocalDate.parse(vence); // valida el formato
        PrivateKey pk = leerPrivada(PRIVADA);
        String payload = equipo + "|" + vence;
        Signature s = Signature.getInstance("Ed25519");
        s.initSign(pk);
        s.update(payload.getBytes(StandardCharsets.UTF_8));
        Base64.Encoder enc = Base64.getUrlEncoder().withoutPadding();
        String clave = enc.encodeToString(payload.getBytes(StandardCharsets.UTF_8)) + "." + enc.encodeToString(s.sign());
        System.out.println("CLAVE DE ACTIVACION:");
        System.out.println(clave);
        // El cliente va al final (columna nueva): las filas antiguas, sin ella, se siguen leyendo
        String nota = cliente == null ? "" : cliente.replace(';', ',').replace('\n', ' ').replace('\r', ' ').trim();
        Files.writeString(Paths.get("registro_licencias.csv"),
            LocalDate.now() + ";" + equipo + ";" + vence + ";" + clave + (nota.isEmpty() ? "" : ";" + nota)
                + System.lineSeparator(),
            StandardOpenOption.CREATE, StandardOpenOption.APPEND);
    }

    // ==================== LICENCIAS POR VENCER ====================

    /**
     * Lista los equipos cuya clave más reciente vence en los próximos {@code dias} días o ya venció,
     * según registro_licencias.csv. Solo lee el registro: no necesita la llave privada.
     */
    static void pendientes(int dias, LocalDate hoy) throws Exception {
        Path registro = Paths.get("registro_licencias.csv");
        if (!Files.exists(registro)) {
            throw new Problema("No encuentro registro_licencias.csv en esta carpeta. Ejecútalo donde usas «firmar».");
        }
        // Por equipo: el vencimiento más lejano y el último nombre de cliente anotado
        java.util.Map<String, LocalDate> vence = new java.util.LinkedHashMap<>();
        java.util.Map<String, String> cliente = new java.util.HashMap<>();
        for (String linea : Files.readAllLines(registro, StandardCharsets.UTF_8)) {
            String[] c = linea.split(";", -1);
            if (c.length < 3) {
                continue;
            }
            LocalDate fecha;
            try {
                fecha = LocalDate.parse(c[2].trim());
            } catch (Exception e) {
                continue;   // fila dañada o encabezado
            }
            String equipo = c[1].trim();
            vence.merge(equipo, fecha, (x, y) -> y.isAfter(x) ? y : x);
            if (c.length >= 5 && !c[4].isBlank()) {
                cliente.put(equipo, c[4].trim());
            }
        }
        LocalDate limite = hoy.plusDays(dias);
        java.util.List<java.util.Map.Entry<String, LocalDate>> lista = vence.entrySet().stream()
            .filter(e -> !e.getValue().isAfter(limite))
            .sorted(java.util.Map.Entry.comparingByValue())
            .toList();
        System.out.println("Licencias que vencen en los próximos " + dias + " días o ya vencieron (hoy " + hoy + "):");
        System.out.println();
        if (lista.isEmpty()) {
            System.out.println("  Ninguna. Todos los equipos están al día.");
            return;
        }
        for (var e : lista) {
            long faltan = java.time.temporal.ChronoUnit.DAYS.between(hoy, e.getValue());
            String estado = faltan < 0 ? "VENCIDA hace " + (-faltan) + " día(s)"
                : faltan == 0 ? "vence HOY" : "vence en " + faltan + " día(s)";
            System.out.printf("  %-14s  %-26s  %s  (%s)%n", e.getKey(),
                cliente.getOrDefault(e.getKey(), "(sin nombre)"), e.getValue(), estado);
        }
        System.out.println();
        System.out.println("Para renovar: java GeneradorLicencias.java firmar <codigoEquipo> <AAAA-MM-DD> \"cliente\"");
    }

    static int leerDias(String texto) throws Problema {
        try {
            int n = Integer.parseInt(texto.trim());
            if (n >= 0) {
                return n;
            }
        } catch (NumberFormatException e) {
            // abajo
        }
        throw new Problema("Los días deben ser un número, por ejemplo: pendientes 45");
    }

    // ==================== CÓDIGO DE SOPORTE (DEC-027) ====================

    /** Firma el código de solicitud que muestra ExpenseFlow y devuelve el código de desbloqueo. */
    static void soporte(String solicitud, String nota, boolean emergencia) throws Exception {
        String codigo = normalizar(solicitud);
        if (codigo.startsWith("S") && codigo.length() == 9) {
            codigo = codigo.substring(1);   // el prefijo «S-» que muestra el programa
        }
        if (codigo.length() != 8) {
            throw new Problema("El código de solicitud debe tener 8 letras o números (por ejemplo S-7KQ2-M9XA). "
                + "Recibí " + codigo.length() + ".");
        }
        if (control(codigo.substring(0, 7)) != codigo.charAt(7)) {
            throw new Problema("Ese código de solicitud está mal copiado o mal dictado. Pídele al cliente que lo "
                + "lea de nuevo, letra por letra.");
        }
        PrivateKey pk = leerPrivada(emergencia ? PRIVADA_EMERGENCIA : PRIVADA);
        Signature s = Signature.getInstance("Ed25519");
        s.initSign(pk);
        s.update((PREFIJO_SOPORTE + codigo).getBytes(StandardCharsets.UTF_8));
        String desbloqueo = codificar(s.sign());

        System.out.println("Solicitud: S-" + codigo.substring(0, 4) + "-" + codigo.substring(4)
            + (emergencia ? "   (firmado con la llave de EMERGENCIA)" : ""));
        System.out.println();
        System.out.println("CODIGO DE DESBLOQUEO (envialo por WhatsApp o correo, completo):");
        System.out.println(desbloqueo);
        System.out.println();
        if (copiar(desbloqueo)) {
            System.out.println("Ya quedo copiado: pegalo directamente en WhatsApp.");
        }
        System.out.println("Sirve una sola vez y solo mientras el cliente tenga abierta la ventana de soporte.");
        Files.writeString(Paths.get("registro_soporte.csv"),
            LocalDateTime.now().withNano(0) + ";S-" + codigo.substring(0, 4) + "-" + codigo.substring(4) + ";"
                + nota.replace(';', ',') + ";" + (emergencia ? "emergencia" : "principal") + System.lineSeparator(),
            StandardOpenOption.CREATE, StandardOpenOption.APPEND);
    }

    /** Comprueba que la llave privada sirve y corresponde a la pública, sin mostrar ninguna de las dos. */
    static void comprobar(String privada, String publica) throws Exception {
        PrivateKey pk = leerPrivada(privada);
        if (!Files.exists(Paths.get(publica))) {
            throw new Problema("No encuentro " + publica + " para comparar con " + privada + ".");
        }
        PublicKey pub = KeyFactory.getInstance("Ed25519").generatePublic(
            new X509EncodedKeySpec(Base64.getDecoder().decode(Files.readString(Paths.get(publica)).trim())));
        byte[] prueba = ("comprobar " + System.nanoTime()).getBytes(StandardCharsets.UTF_8);
        Signature s = Signature.getInstance("Ed25519");
        s.initSign(pk);
        s.update(prueba);
        byte[] firma = s.sign();
        Signature v = Signature.getInstance("Ed25519");
        v.initVerify(pub);
        v.update(prueba);
        System.out.println(v.verify(firma)
            ? "OK: " + privada + " coincide con " + publica + "."
            : "NO COINCIDE: " + privada + " no corresponde a " + publica + ". No la uses.");
    }

    /** Crea el par de emergencia. Su llave privada se guarda fuera de uso (USB en lugar seguro y papel). */
    static void clavesEmergencia() throws Exception {
        Path priv = Paths.get(PRIVADA_EMERGENCIA);
        if (Files.exists(priv)) {
            System.out.println("Ya existe " + PRIVADA_EMERGENCIA + ". No se sobrescribe.");
            return;
        }
        KeyPair kp = KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
        Files.writeString(priv, Base64.getEncoder().encodeToString(kp.getPrivate().getEncoded()));
        String pub = Base64.getEncoder().encodeToString(kp.getPublic().getEncoded());
        Files.writeString(Paths.get(PUBLICA_EMERGENCIA), pub);
        System.out.println("Llaves de emergencia creadas.");
        System.out.println();
        System.out.println("Llave PUBLICA de emergencia (va dentro de ExpenseFlow, no es secreta):");
        System.out.println(pub);
        System.out.println();
        System.out.println("Ahora:");
        System.out.println(" 1. Copia " + PRIVADA_EMERGENCIA + " a una USB que guardes en un lugar seguro e imprimela.");
        System.out.println(" 2. Borrala de este computador cuando tengas las copias (no se usa en el dia a dia).");
        System.out.println(" 3. Pasa la llave PUBLICA de arriba para agregarla a ExpenseFlow.");
    }

    // ==================== AUXILIARES ====================

    static PrivateKey leerPrivada(String archivo) throws Exception {
        Path p = Paths.get(archivo);
        if (!Files.exists(p)) {
            throw new Problema("No encuentro " + archivo + " en esta carpeta (" + Paths.get("").toAbsolutePath()
                + "). Ejecuta el generador desde la carpeta donde guardas tus llaves.");
        }
        try {
            byte[] pkcs8 = Base64.getDecoder().decode(Files.readString(p).trim());
            return KeyFactory.getInstance("Ed25519").generatePrivate(new PKCS8EncodedKeySpec(pkcs8));
        } catch (IllegalArgumentException | java.security.spec.InvalidKeySpecException e) {
            throw new Problema(archivo + " está dañado o incompleto. Usa una de tus copias de respaldo.");
        }
    }

    static String normalizar(String texto) {
        StringBuilder sb = new StringBuilder();
        for (char c : texto.toUpperCase(Locale.ROOT).toCharArray()) {
            if (c == 'O') c = '0';
            else if (c == 'I' || c == 'L') c = '1';
            if (ALFABETO.indexOf(c) >= 0) sb.append(c);
        }
        return sb.toString();
    }

    static char control(CharSequence datos) {
        int suma = 0;
        for (int i = 0; i < datos.length(); i++) {
            suma += (i + 1) * ALFABETO.indexOf(datos.charAt(i));
        }
        return ALFABETO.charAt(suma % 31);
    }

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
            if (i > 0) bloques.append('-');
            bloques.append(sb, i, Math.min(sb.length(), i + 4));
        }
        return bloques.toString();
    }

    static boolean copiar(String texto) {
        try {
            Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(texto), null);
            return true;
        } catch (Throwable e) {
            return false;   // sin escritorio (por ejemplo, una consola remota): solo se imprime
        }
    }

    /** Un error explicado en palabras, sin la traza de Java. */
    static final class Problema extends Exception {
        Problema(String mensaje) {
            super(mensaje);
        }
    }
}
