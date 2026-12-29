import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.*;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import javax.swing.*;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.DefaultTableCellRenderer;

/**
 * Generador de licencias y códigos de soporte de ExpenseFlow.
 *
 * Los comandos «claves» y «firmar» funcionan exactamente igual que antes. Nuevos (DEC-027):
 * «soporte», «comprobar» y «claves-emergencia». La llave privada nunca se muestra ni se copia.
 * «ventana» (DEC-079) reúne licencias, renovaciones y soporte; se abre con doble clic en Codigos.bat.
 */
public class GeneradorLicencias {

    /** Base32 de Crockford, igual que CodigoSoporte en ExpenseFlow. No cambiar. */
    static final String ALFABETO = "0123456789ABCDEFGHJKMNPQRSTVWXYZ";
    static final String PREFIJO_SOPORTE = "SOPORTE|";
    /** Códigos «U-»: solo la contraseña de un usuario (DEC-080). Igual que en CodigoSoporte. */
    static final String PREFIJO_USUARIO = "USUARIO|";
    static final int CORRIMIENTO_USUARIO = 11;

    static final String LICENCIAS = "registro_licencias.csv";
    static final String SOPORTES = "registro_soporte.csv";
    /** Solo de la ventana: equipo;nombre;oculto. No cambia el registro de licencias. */
    static final String CLIENTES = "clientes.csv";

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
            } else if (a.length == 1 && a[0].equals("ventana")) {
                abrirVentana();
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
        System.out.println("  java GeneradorLicencias.java ventana");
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
        String clave = crearClave(leerPrivada(PRIVADA), equipo, vence);
        System.out.println("CLAVE DE ACTIVACION:");
        System.out.println(clave);
        anotarLicencia(equipo, vence, clave, cliente);
    }

    /** La clave de activación de un equipo hasta una fecha. El formato lo valida ExpenseFlow: no cambiar. */
    static String crearClave(PrivateKey pk, String equipo, String vence) throws Exception {
        String payload = equipo + "|" + vence;
        Signature s = Signature.getInstance("Ed25519");
        s.initSign(pk);
        s.update(payload.getBytes(StandardCharsets.UTF_8));
        Base64.Encoder enc = Base64.getUrlEncoder().withoutPadding();
        return enc.encodeToString(payload.getBytes(StandardCharsets.UTF_8)) + "." + enc.encodeToString(s.sign());
    }

    static void anotarLicencia(String equipo, String vence, String clave, String cliente) throws Exception {
        // El cliente va al final (columna nueva): las filas antiguas, sin ella, se siguen leyendo
        String nota = limpio(cliente);
        agregarLinea(LICENCIAS, LocalDate.now() + ";" + equipo + ";" + vence + ";" + clave
            + (nota.isEmpty() ? "" : ";" + nota));
    }

    /** Texto de una columna: sin punto y coma ni saltos de línea, que partirían la fila. */
    static String limpio(String texto) {
        return texto == null ? "" : texto.replace(';', ',').replace('\n', ' ').replace('\r', ' ').trim();
    }

    /** Agrega una fila al final; si el archivo quedó sin salto de línea (editado a mano), lo pone antes. */
    static void agregarLinea(String archivo, String linea) throws Exception {
        Path p = Paths.get(archivo);
        String antes = "";
        if (Files.exists(p) && Files.size(p) > 0) {
            byte[] b = Files.readAllBytes(p);
            antes = b[b.length - 1] == '\n' ? "" : System.lineSeparator();
        }
        try {
            Files.writeString(p, antes + linea + System.lineSeparator(),
                StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (java.io.IOException e) {
            throw new Problema("No pude escribir en " + archivo + ". Si lo tienes abierto en Excel, ciérralo e "
                + "inténtalo de nuevo.");
        }
    }

    /** Las filas del archivo. Se mira una por una: si Excel lo guardó, unas quedan con la codificación de Windows. */
    static List<String> leerLineas(Path p) throws Exception {
        List<String> filas = new ArrayList<>();
        for (String cruda : Files.readAllLines(p, StandardCharsets.ISO_8859_1)) {
            byte[] b = cruda.getBytes(StandardCharsets.ISO_8859_1);
            String fila;
            try {
                fila = StandardCharsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(b)).toString();
            } catch (java.nio.charset.CharacterCodingException e) {
                fila = new String(b, java.nio.charset.Charset.forName("windows-1252"));
            }
            filas.add(fila.startsWith("\uFEFF") ? fila.substring(1) : fila);
        }
        return filas;
    }

    // ==================== LICENCIAS POR VENCER ====================

    /**
     * Lista los equipos cuya clave más reciente vence en los próximos {@code dias} días o ya venció,
     * según registro_licencias.csv. Solo lee el registro: no necesita la llave privada.
     */
    static void pendientes(int dias, LocalDate hoy) throws Exception {
        Path registro = Paths.get(LICENCIAS);
        if (!Files.exists(registro)) {
            throw new Problema("No encuentro registro_licencias.csv en esta carpeta. Ejecútalo donde usas «firmar».");
        }
        // Por equipo: el vencimiento más lejano y el último nombre de cliente anotado
        java.util.Map<String, LocalDate> vence = new java.util.LinkedHashMap<>();
        java.util.Map<String, String> cliente = new java.util.HashMap<>();
        for (String linea : leerLineas(registro)) {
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
        String codigo = validarSolicitud(solicitud);
        String desbloqueo = crearDesbloqueo(leerPrivada(emergencia ? PRIVADA_EMERGENCIA : PRIVADA), codigo);

        System.out.println("Solicitud: " + mostrarSolicitud(codigo)
            + (emergencia ? "   (firmado con la llave de EMERGENCIA)" : ""));
        System.out.println();
        System.out.println("CODIGO DE DESBLOQUEO (envialo por WhatsApp o correo, completo):");
        System.out.println(desbloqueo);
        System.out.println();
        if (copiar(desbloqueo)) {
            System.out.println("Ya quedo copiado: pegalo directamente en WhatsApp.");
        }
        System.out.println("Sirve una sola vez y solo mientras el cliente tenga abierta la ventana de soporte.");
        anotarSoporte(codigo, nota, emergencia, "");
    }

    /**
     * Los 8 caracteres de la solicitud, con una U delante si es la contraseña de un usuario (DEC-080), o un
     * problema explicado si está incompleta o mal copiada. La U no existe en el alfabeto de los códigos.
     */
    static String validarSolicitud(String solicitud) throws Problema {
        boolean usuario = solicitud.strip().toUpperCase(Locale.ROOT).startsWith("U");
        String codigo = normalizar(solicitud);
        if (!usuario && codigo.startsWith("S") && codigo.length() == 9) {
            codigo = codigo.substring(1);   // el prefijo «S-» que muestra el programa
        }
        if (codigo.length() != 8) {
            throw new Problema("El código de solicitud debe tener 8 letras o números (por ejemplo S-7KQ2-M9XA). "
                + "Recibí " + codigo.length() + ".");
        }
        int esperado = (ALFABETO.indexOf(control(codigo.substring(0, 7))) + (usuario ? CORRIMIENTO_USUARIO : 0)) % 31;
        if (ALFABETO.charAt(esperado) != codigo.charAt(7)) {
            throw new Problema("Ese código de solicitud está mal copiado o mal dictado. Pídele al cliente que lo "
                + "lea de nuevo, letra por letra, con la primera (S o U).");
        }
        return usuario ? "U" + codigo : codigo;
    }

    static boolean esDeUsuario(String codigo) {
        return codigo.length() == 9;
    }

    static String mostrarSolicitud(String codigo) {
        String c = esDeUsuario(codigo) ? codigo.substring(1) : codigo;
        return (esDeUsuario(codigo) ? "U-" : "S-") + c.substring(0, 4) + "-" + c.substring(4);
    }

    static String crearDesbloqueo(PrivateKey pk, String codigo) throws Exception {
        Signature s = Signature.getInstance("Ed25519");
        s.initSign(pk);
        s.update((esDeUsuario(codigo) ? PREFIJO_USUARIO + codigo.substring(1) : PREFIJO_SOPORTE + codigo)
            .getBytes(StandardCharsets.UTF_8));
        return codificar(s.sign());
    }

    /** El motivo va al final (columna nueva); el comando «soporte» no lo pide. */
    static void anotarSoporte(String codigo, String nota, boolean emergencia, String motivo) throws Exception {
        agregarLinea(SOPORTES, LocalDateTime.now().withNano(0) + ";" + mostrarSolicitud(codigo) + ";" + limpio(nota)
            + ";" + (emergencia ? "emergencia" : "principal") + (motivo.isEmpty() ? "" : ";" + limpio(motivo)));
    }

    /** Comprueba que la llave privada sirve y corresponde a la pública, sin mostrar ninguna de las dos. */
    static void comprobar(String privada, String publica) throws Exception {
        PrivateKey pk = leerPrivada(privada);
        if (!Files.exists(Paths.get(publica))) {
            throw new Problema("No encuentro " + publica + " para comparar con " + privada + ".");
        }
        System.out.println(coinciden(pk, publica)
            ? "OK: " + privada + " coincide con " + publica + "."
            : "NO COINCIDE: " + privada + " no corresponde a " + publica + ". No la uses.");
    }

    static boolean coinciden(PrivateKey pk, String publica) throws Exception {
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
        return v.verify(firma);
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

    // ==================== VENTANA (DEC-079) ====================

    static final DateTimeFormatter LARGA = DateTimeFormatter.ofPattern("d 'de' MMMM 'de' yyyy", Locale.forLanguageTag("es-CO"));
    static final int DIAS_AVISO = 30;

    static void abrirVentana() {
        SwingUtilities.invokeLater(() -> {
            apariencia();
            JFrame f = new JFrame("Códigos de ExpenseFlow");
            f.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
            f.setContentPane(new PanelCodigos(LocalDate.now()));
            f.setSize(880, 760);
            f.setMinimumSize(new Dimension(760, 620));
            f.setLocationRelativeTo(null);
            f.setVisible(true);
        });
    }

    /** Colores de los avisos y menús, que Java dibuja aparte del panel. */
    static void apariencia() {
        try {
            UIManager.put("swing.boldMetal", Boolean.FALSE);
            UIManager.setLookAndFeel(new javax.swing.plaf.metal.MetalLookAndFeel());
        } catch (Exception e) {
            // con la apariencia por defecto funciona igual
        }
        UIManager.put("Panel.background", PanelCodigos.FONDO);
        UIManager.put("OptionPane.background", PanelCodigos.FONDO);
        UIManager.put("OptionPane.messageForeground", PanelCodigos.TEXTO);
        UIManager.put("OptionPane.messageFont", PanelCodigos.NORMAL);
        UIManager.put("OptionPane.buttonFont", PanelCodigos.NORMAL);
        UIManager.put("Button.disabledText", new Color(0x8A8A85));
        UIManager.put("ComboBox.background", PanelCodigos.FONDO);
        UIManager.put("ComboBox.foreground", PanelCodigos.TEXTO);
    }

    /** Un equipo del registro con su vencimiento más lejano. */
    static final class Cliente {
        final String equipo;
        String nombre;
        LocalDate vence;
        boolean oculto;
        boolean marcado;

        Cliente(String equipo, String nombre, LocalDate vence) {
            this.equipo = equipo;
            this.nombre = nombre;
            this.vence = vence;
        }

        String titulo() {
            return nombre.isBlank() ? "(sin nombre)" : nombre;
        }
    }

    /** Los equipos del registro, con el nombre y lo oculto de clientes.csv; primero los que vencen antes. */
    static List<Cliente> leerClientes(LocalDate hoy) throws Exception {
        Map<String, Cliente> todos = new LinkedHashMap<>();
        Path registro = Paths.get(LICENCIAS);
        if (Files.exists(registro)) {
            for (String linea : leerLineas(registro)) {
                String[] c = linea.split(";", -1);
                LocalDate fecha;
                try {
                    fecha = LocalDate.parse(c[2].trim());
                } catch (RuntimeException e) {
                    continue;   // encabezado o fila dañada
                }
                Cliente x = todos.computeIfAbsent(c[1].trim(), k -> new Cliente(k, "", fecha));
                x.vence = fecha.isAfter(x.vence) ? fecha : x.vence;
                if (c.length >= 5 && !c[4].isBlank()) {
                    x.nombre = c[4].trim();
                }
            }
        }
        Path datos = Paths.get(CLIENTES);
        if (Files.exists(datos)) {
            for (String linea : leerLineas(datos)) {
                String[] c = linea.split(";", -1);
                Cliente x = todos.get(c[0].trim());
                if (x != null && c.length >= 3) {
                    x.nombre = c[1].isBlank() ? x.nombre : c[1].trim();
                    x.oculto = c[2].trim().equals("oculto");
                }
            }
        }
        List<Cliente> lista = new ArrayList<>(todos.values());
        lista.sort(Comparator.comparing((Cliente x) -> x.vence).thenComparing(Cliente::titulo));
        for (Cliente x : lista) {
            x.marcado = !x.oculto && !x.vence.isAfter(hoy.plusDays(DIAS_AVISO));
        }
        return lista;
    }

    /** La última fila de cada equipo manda: cambiar un nombre u ocultar solo agrega una fila. */
    static void guardarCliente(Cliente x) throws Exception {
        agregarLinea(CLIENTES, x.equipo + ";" + limpio(x.nombre) + ";" + (x.oculto ? "oculto" : ""));
    }

    /** «a1b2 c3d4 e5f6» → «A1B2-C3D4-E5F6», como lo compara ExpenseFlow. */
    static String validarEquipo(String texto) throws Problema {
        String c = texto.toUpperCase(Locale.ROOT).replaceAll("[\\s\\-]", "");
        if (!c.matches("[0-9A-F]{12}")) {
            throw new Problema("El código del equipo tiene 12 caracteres: números y letras de la A a la F "
                + "(por ejemplo A1B2-C3D4-E5F6).");
        }
        return c.substring(0, 4) + "-" + c.substring(4, 8) + "-" + c.substring(8);
    }

    /** Las próximas fechas fijas (10 de enero, mayo y septiembre) que quedan a más de 30 días. */
    static List<LocalDate> fechasFijas(LocalDate hoy) {
        List<LocalDate> fechas = new ArrayList<>();
        for (int anio = hoy.getYear(); fechas.size() < 3; anio++) {
            for (int mes : new int[] {1, 5, 9}) {
                LocalDate f = LocalDate.of(anio, mes, 10);
                if (f.isAfter(hoy.plusDays(DIAS_AVISO)) && fechas.size() < 3) {
                    fechas.add(f);
                }
            }
        }
        return fechas;
    }

    static String mensajeLicencia(String cliente, LocalDate vence, String clave) {
        return "Hola" + (cliente.isBlank() ? "" : ", " + cliente) + ". Esta es tu clave de ExpenseFlow, válida hasta el "
            + vence.format(LARGA) + ".\n\nEntra a «Respaldo de datos», pulsa «Activar / renovar», pégala y pulsa "
            + "«Activar». Si el programa te la pide al iniciar sesión, pégala ahí.\n\n" + clave;
    }

    record Opcion(String texto, LocalDate fecha) {
        @Override
        public String toString() {
            return texto;
        }
    }

    /** {@code texto} es lo que copia el botón: en soporte, solo el código. */
    record Listo(String titulo, String texto, String boton) {
    }

    /** Un paso que puede fallar con un problema explicado. */
    interface Paso {
        void hacer() throws Exception;
    }

    /** El contenido de la ventana: Renovar, Equipo nuevo y Soporte, con los resultados abajo. */
    static final class PanelCodigos extends JPanel {
        static final Color FONDO = new Color(0x1F1F1E);
        static final Color LINEA = new Color(0x4A4A47);
        static final Color TEXTO = new Color(0xF5F5F3);
        static final Color GRIS = new Color(0xB4B4AE);
        static final Color ACENTO = new Color(0x8FC1FF);
        static final Color SUAVE = new Color(0x2E2E2C);
        static final Color VERDE = new Color(0x74CC55);
        static final Color ROJO = new Color(0xF59A98);
        static final Color AMBAR = new Color(0xE8AB3F);
        static final Color FONDO_VERDE = new Color(0x1C3218);
        static final Color FONDO_ROJO = new Color(0x4B2020);
        static final Color FONDO_AMBAR = new Color(0x35290F);
        static final DateTimeFormatter CORTA = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.forLanguageTag("es-CO"));
        static final Font NORMAL = new Font("Segoe UI", Font.PLAIN, 14);
        static final Font CODIGO = new Font("Consolas", Font.PLAIN, 14);

        static final String DE_USUARIO = "Contraseña de un usuario";

        final LocalDate hoy;
        PrivateKey llave;
        List<Cliente> clientes = new ArrayList<>();
        final List<Cliente> visibles = new ArrayList<>();
        final CardLayout tarjetas = new CardLayout();
        final JPanel centro = new JPanel(tarjetas);
        final JLabel estadoLlave = etiqueta("", GRIS);
        final JLabel aviso = etiqueta(" ", ROJO);
        final JPanel resultados = new JPanel();
        final JLabel resumen = etiqueta(" ", GRIS);
        final JCheckBox verOcultos = new JCheckBox("Ver ocultos", new Marca());
        final JComboBox<Opcion> nuevaFecha = new JComboBox<>();
        final JButton renovar = boton("Renovar");
        final JButton ocultar = boton("Ocultar");
        final JTextField cliente = campo(NORMAL);
        final JTextField equipo = campo(CODIGO);
        final JComboBox<Opcion> hasta = new JComboBox<>();
        final JTextField solicitud = campo(CODIGO);
        final JTextField paraQuien = campo(NORMAL);
        final JComboBox<String> motivo = new JComboBox<>(new String[] {DE_USUARIO, "Contraseña del Administrador general",
            "Clave de Respaldo de datos", "Entrar a dar soporte"});
        final ModeloClientes modelo = new ModeloClientes();
        final JTable tabla = new JTable(modelo);
        final Map<String, JToggleButton> pestanas = new LinkedHashMap<>();

        PanelCodigos(LocalDate hoy) {
            super(new BorderLayout(0, 12));
            this.hoy = hoy;
            setBackground(FONDO);
            setBorder(BorderFactory.createCompoundBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12),
                BorderFactory.createCompoundBorder(new Redondo(LINEA, 22), BorderFactory.createEmptyBorder(16, 18, 16, 18))));
            for (LocalDate f : fechasFijas(hoy)) {
                nuevaFecha.addItem(new Opcion(f.format(LARGA), f));
                hasta.addItem(new Opcion(f.format(LARGA), f));
            }
            for (int m = 1; m <= 3; m++) {
                LocalDate f = hoy.plusMonths(m);
                hasta.addItem(new Opcion("Prueba de " + m + (m == 1 ? " mes" : " meses") + ": " + f.format(LARGA), f));
            }
            add(encabezado(), BorderLayout.NORTH);
            centro.setOpaque(false);
            centro.add(panelRenovar(), "Renovar");
            centro.add(panelNuevo(), "Equipo nuevo");
            centro.add(panelSoporte(), "Soporte");
            add(centro, BorderLayout.CENTER);
            add(pie(), BorderLayout.SOUTH);
            fuentes(this);
            cargarLlave();
            intentar(this::recargar);
            elegir("Renovar");
        }

        // ---------- partes ----------

        JPanel encabezado() {
            JLabel titulo = new JLabel("Códigos de ExpenseFlow");
            titulo.setForeground(TEXTO);
            titulo.setFont(new Font("Segoe UI Semibold", Font.PLAIN, 20));
            JPanel arriba = transparente(new BorderLayout());
            arriba.add(titulo, BorderLayout.WEST);
            arriba.add(estadoLlave, BorderLayout.EAST);
            JPanel botones = transparente(new FlowLayout(FlowLayout.LEFT, 0, 0));
            ButtonGroup grupo = new ButtonGroup();
            for (String n : new String[] {"Renovar", "Equipo nuevo", "Soporte"}) {
                JToggleButton b = new JToggleButton(n) {
                    @Override
                    protected void paintComponent(java.awt.Graphics g) {
                        fondoBoton(this, g);
                        super.paintComponent(g);
                    }
                };
                vestir(b);
                b.addActionListener(e -> elegir(n));
                grupo.add(b);
                pestanas.put(n, b);
                botones.add(b);
                botones.add(Box.createHorizontalStrut(8));
            }
            JPanel p = transparente(new BorderLayout(0, 12));
            p.add(arriba, BorderLayout.NORTH);
            p.add(botones, BorderLayout.SOUTH);
            return p;
        }

        JPanel panelRenovar() {
            tabla.setRowHeight(46);
            tabla.setShowVerticalLines(false);
            tabla.setGridColor(LINEA);
            tabla.setIntercellSpacing(new Dimension(0, 1));
            tabla.setFillsViewportHeight(true);
            tabla.setBackground(FONDO);
            tabla.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
            tabla.getTableHeader().setReorderingAllowed(false);
            tabla.getTableHeader().setBackground(FONDO);
            tabla.getTableHeader().setPreferredSize(new Dimension(10, 34));
            tabla.getTableHeader().setDefaultRenderer(new Celda(GRIS));
            tabla.putClientProperty("terminateEditOnFocusLost", Boolean.TRUE);
            int[] anchos = {44, 260, 190, 140, 150};
            for (int i = 0; i < anchos.length; i++) {
                tabla.getColumnModel().getColumn(i).setPreferredWidth(anchos[i]);
                tabla.getColumnModel().getColumn(i).setCellRenderer(i == 0 ? new CeldaMarca() : i == 4 ? new Estado()
                    : new Celda(TEXTO));
            }
            tabla.getColumnModel().getColumn(0).setMaxWidth(44);
            JCheckBox marca = new JCheckBox(new Marca());
            marca.setBackground(SUAVE);
            marca.setHorizontalAlignment(SwingConstants.CENTER);
            tabla.getColumnModel().getColumn(0).setCellEditor(new DefaultCellEditor(marca));
            tabla.getColumnModel().getColumn(1).setCellEditor(new DefaultCellEditor(campo(NORMAL)));
            tabla.getSelectionModel().addListSelectionListener(e -> actualizarBotones());
            JScrollPane scroll = new JScrollPane(tabla);
            scroll.setBorder(BorderFactory.createEmptyBorder());
            scroll.getViewport().setBackground(FONDO);
            scroll.setColumnHeaderView(tabla.getTableHeader());
            barra(scroll);

            renovar.addActionListener(e -> intentar(this::renovarMarcados));
            ocultar.addActionListener(e -> intentar(this::ocultarElegido));
            verOcultos.setOpaque(false);
            verOcultos.setForeground(GRIS);
            verOcultos.addActionListener(e -> filtrar());
            JPanel derecha = transparente(new FlowLayout(FlowLayout.RIGHT, 8, 0));
            derecha.add(verOcultos);
            derecha.add(ocultar);
            JPanel acciones = transparente(new BorderLayout());
            acciones.add(renovar, BorderLayout.WEST);
            acciones.add(derecha, BorderLayout.EAST);
            combo(nuevaFecha);
            JPanel abajo = transparente(new BorderLayout(0, 8));
            abajo.add(etiqueta("Nueva fecha", GRIS), BorderLayout.NORTH);
            abajo.add(nuevaFecha, BorderLayout.CENTER);
            abajo.add(acciones, BorderLayout.SOUTH);
            JPanel arriba = transparente(new BorderLayout());
            arriba.add(resumen, BorderLayout.WEST);
            arriba.add(etiqueta("Doble clic en el nombre para cambiarlo", GRIS), BorderLayout.EAST);

            JPanel p = transparente(new BorderLayout(0, 10));
            p.add(arriba, BorderLayout.NORTH);
            p.add(scroll, BorderLayout.CENTER);
            p.add(abajo, BorderLayout.SOUTH);
            return p;
        }

        JPanel panelNuevo() {
            JButton crear = boton("Crear clave");
            crear.addActionListener(e -> intentar(this::crearNueva));
            return formulario(new String[] {"Cliente", "Código del equipo", "Vence"},
                new JComponent[] {cliente, equipo, hasta}, crear);
        }

        JPanel panelSoporte() {
            JButton crear = boton("Crear código de desbloqueo");
            crear.addActionListener(e -> intentar(this::crearSoporte));
            return formulario(new String[] {"Código de solicitud (U-XXXX-XXXX o S-XXXX-XXXX)", "Para qué es", "Para quién (opcional)"},
                new JComponent[] {solicitud, motivo, paraQuien}, crear);
        }

        JPanel pie() {
            resultados.setLayout(new BoxLayout(resultados, BoxLayout.Y_AXIS));
            resultados.setBackground(FONDO);
            JScrollPane s = new JScrollPane(resultados);
            s.setBorder(BorderFactory.createMatteBorder(1, 0, 0, 0, LINEA));
            s.getViewport().setBackground(FONDO);
            barra(s);
            s.setPreferredSize(new Dimension(10, 150));
            JPanel p = transparente(new BorderLayout(0, 8));
            p.add(aviso, BorderLayout.NORTH);
            p.add(s, BorderLayout.CENTER);
            return p;
        }

        // ---------- acciones ----------

        /** Sin llave correcta no se crea nada; se dice por qué. */
        void cargarLlave() {
            try {
                PrivateKey pk = leerPrivada(PRIVADA);
                if (!Files.exists(Paths.get(PUBLICA))) {
                    estado("Llave encontrada, sin comprobar (falta " + PUBLICA + ")", AMBAR);
                } else if (coinciden(pk, PUBLICA)) {
                    estado("Llave encontrada y correcta", VERDE);
                } else {
                    estado("La llave privada no corresponde a la pública", ROJO);
                    return;
                }
                llave = pk;
            } catch (Exception e) {
                estado("Sin llave", ROJO);
                aviso(e instanceof Problema ? e.getMessage() : "No pude leer la llave de esta carpeta.", ROJO);
            }
        }

        PrivateKey llave() throws Problema {
            if (llave == null) {
                throw new Problema("No hay una llave privada correcta en esta carpeta; no se creó ningún código.");
            }
            return llave;
        }

        void recargar() throws Exception {
            clientes = leerClientes(hoy);
            filtrar();
        }

        void filtrar() {
            visibles.clear();
            for (Cliente x : clientes) {
                if (!x.oculto || verOcultos.isSelected()) {
                    visibles.add(x);
                }
            }
            modelo.fireTableDataChanged();
            long vencidas = clientes.stream().filter(x -> !x.oculto && x.vence.isBefore(hoy)).count();
            long cerca = clientes.stream().filter(x -> !x.oculto && !x.vence.isBefore(hoy)
                && !x.vence.isAfter(hoy.plusDays(DIAS_AVISO))).count();
            long bien = clientes.stream().filter(x -> !x.oculto && x.vence.isAfter(hoy.plusDays(DIAS_AVISO))).count();
            resumen.setText(clientes.isEmpty() ? "Todavía no hay equipos en el registro" : "<html>"
                + tono(vencidas + (vencidas == 1 ? " vencida" : " vencidas"), ROJO) + " · "
                + tono(cerca + " por vencer", AMBAR) + " · " + tono(bien + " al día", VERDE) + "</html>");
            actualizarBotones();
        }

        void renovarMarcados() throws Exception {
            PrivateKey pk = llave();
            LocalDate vence = ((Opcion) nuevaFecha.getSelectedItem()).fecha();
            List<Listo> listos = new ArrayList<>();
            List<String> omitidos = new ArrayList<>();
            try {
                for (Cliente x : visibles) {
                    if (!x.marcado) {
                        continue;
                    }
                    if (!x.vence.isBefore(vence)) {
                        omitidos.add(x.titulo() + " ya vence el " + x.vence.format(LARGA));
                        continue;
                    }
                    String codigo;
                    try {
                        codigo = validarEquipo(x.equipo);
                    } catch (Problema p) {
                        omitidos.add(x.titulo() + " tiene un código de equipo que no es válido");
                        continue;
                    }
                    listos.add(licencia(pk, codigo, x.nombre, vence));
                }
            } finally {
                // Si algo falla a mitad de camino, lo que ya se creó queda a la vista
                mostrar(listos);
                recargar();
            }
            aviso((listos.size() == 1 ? "1 clave lista" : listos.size() + " claves listas") + " hasta el "
                + vence.format(LARGA) + "." + (omitidos.isEmpty() ? "" : " Sin renovar: " + String.join("; ", omitidos)
                + "."), listos.isEmpty() ? ROJO : omitidos.isEmpty() ? VERDE : AMBAR);
        }

        void crearNueva() throws Exception {
            PrivateKey pk = llave();
            if (cliente.getText().isBlank()) {
                throw new Problema("Escribe el nombre del cliente.");
            }
            String codigo = validarEquipo(equipo.getText());
            LocalDate vence = ((Opcion) hasta.getSelectedItem()).fecha();
            for (Cliente x : clientes) {
                if (x.equipo.equals(codigo) && !x.vence.isBefore(vence)) {
                    throw new Problema("Ese equipo ya tiene una clave de " + x.titulo() + " hasta el "
                        + x.vence.format(LARGA) + ".");
                }
            }
            Listo l = licencia(pk, codigo, limpio(cliente.getText()), vence);
            // El nombre recién escrito manda sobre uno anterior, y un equipo oculto vuelve a la lista
            for (Cliente x : clientes) {
                if (x.equipo.equals(codigo)) {
                    x.nombre = limpio(cliente.getText());
                    x.oculto = false;
                    guardarCliente(x);
                }
            }
            mostrar(List.of(l));
            recargar();
            aviso("Clave lista hasta el " + vence.format(LARGA) + ".", VERDE);
        }

        /** Primero se anota y luego se muestra: ninguna clave sale sin quedar en el registro. */
        Listo licencia(PrivateKey pk, String codigo, String nombre, LocalDate vence) throws Exception {
            String clave = crearClave(pk, codigo, vence.toString());
            anotarLicencia(codigo, vence.toString(), clave, nombre);
            return new Listo(nombre.isBlank() ? codigo : nombre, mensajeLicencia(nombre, vence, clave), "Copiar mensaje");
        }

        void crearSoporte() throws Exception {
            PrivateKey pk = llave();
            String codigo = validarSolicitud(solicitud.getText());
            boolean deUsuario = esDeUsuario(codigo);
            if (deUsuario != DE_USUARIO.equals(motivo.getSelectedItem())) {
                throw new Problema(deUsuario
                    ? "Ese código empieza por U: es para la contraseña de un usuario. Elige esa opción."
                    : "Ese código empieza por S: no es de un usuario, da acceso como Administrador general. Pídele que "
                        + "escriba su usuario y te envíe el código que empieza por U.");
            }
            if (!deUsuario && !confirmarAccesoTotal()) {
                aviso("No se creó el código.", GRIS);
                return;
            }
            String desbloqueo = crearDesbloqueo(pk, codigo);
            anotarSoporte(codigo, paraQuien.getText(), false, (String) motivo.getSelectedItem());
            String quien = limpio(paraQuien.getText());
            mostrar(List.of(new Listo(mostrarSolicitud(codigo) + (quien.isEmpty() ? "" : " · " + quien),
                desbloqueo, "Copiar código")));
            aviso("Código listo. Sirve una sola vez, mientras el cliente no cierre su ventana.", VERDE);
        }

        /** Un código «S-» abre la cuenta del Administrador general: hay que saber a quién se le envía. */
        boolean confirmarAccesoTotal() {
            Object[] botones = {"Sí, es el dueño o encargado", "Cancelar"};
            return JOptionPane.showOptionDialog(this, "Este código puede dar acceso como Administrador general.\n"
                + "Envíalo solo al dueño o encargado. ¿Confirmaste quién lo pide?", "Acceso total",
                JOptionPane.DEFAULT_OPTION, JOptionPane.WARNING_MESSAGE, null, botones, botones[1]) == 0;
        }

        void ocultarElegido() throws Exception {
            Cliente x = visibles.get(tabla.getSelectedRow());
            x.oculto = !x.oculto;
            x.marcado = false;
            guardarCliente(x);
            filtrar();
        }

        // ---------- auxiliares ----------

        void elegir(String nombre) {
            pestanas.get(nombre).setSelected(true);
            tarjetas.show(centro, nombre);
            mostrar(List.of());
            if (llave != null) {
                aviso(" ", GRIS);
            }
        }

        void intentar(Paso paso) {
            if (tabla.isEditing()) {
                tabla.getCellEditor().stopCellEditing();
            }
            try {
                paso.hacer();
            } catch (Problema p) {
                aviso(p.getMessage(), ROJO);
            } catch (Exception e) {
                aviso("No se pudo completar (" + e.getClass().getSimpleName() + ").", ROJO);
            }
        }

        void actualizarBotones() {
            long n = visibles.stream().filter(x -> x.marcado).count();
            renovar.setText(n == 1 ? "Renovar 1 seleccionado" : "Renovar " + n + " seleccionados");
            renovar.setEnabled(n > 0);
            int fila = tabla.getSelectedRow();
            boolean hay = fila >= 0 && fila < visibles.size();
            ocultar.setEnabled(hay);
            ocultar.setText(hay && visibles.get(fila).oculto ? "Volver a mostrar" : "Ocultar");
        }

        void mostrar(List<Listo> listos) {
            resultados.removeAll();
            for (Listo l : listos) {
                JPanel fila = transparente(new BorderLayout(10, 0));
                fila.setBorder(BorderFactory.createEmptyBorder(6, 2, 6, 2));
                fila.setMaximumSize(new Dimension(Integer.MAX_VALUE, 52));
                fila.setAlignmentX(LEFT_ALIGNMENT);
                fila.add(etiqueta(l.titulo(), TEXTO), BorderLayout.CENTER);
                JButton b = boton(l.boton());
                b.addActionListener(e -> b.setText(copiar(l.texto()) ? "Copiado" : "No se pudo copiar"));
                fila.add(b, BorderLayout.EAST);
                fuentes(fila);
                resultados.add(fila);
            }
            resultados.revalidate();
            resultados.repaint();
        }

        void estado(String texto, Color color) {
            estadoLlave.setText(texto);
            estadoLlave.setForeground(color);
        }

        /** En HTML para que un texto largo baje de línea; se escapa porque puede traer el nombre de un cliente. */
        void aviso(String texto, Color color) {
            aviso.setText("<html>" + texto.replace("&", "&amp;").replace("<", "&lt;") + "</html>");
            aviso.setForeground(color);
        }

        static JPanel formulario(String[] nombres, JComponent[] campos, JButton accion) {
            JPanel p = transparente(null);
            p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
            for (int i = 0; i < campos.length; i++) {
                JLabel l = etiqueta(nombres[i], GRIS);
                l.setLabelFor(campos[i]);
                l.setAlignmentX(LEFT_ALIGNMENT);
                campos[i].setAlignmentX(LEFT_ALIGNMENT);
                if (campos[i] instanceof JComboBox<?> c) {
                    combo(c);
                }
                campos[i].setMaximumSize(new Dimension(Integer.MAX_VALUE, 40));
                campos[i].setPreferredSize(new Dimension(440, 40));
                p.add(l);
                p.add(Box.createVerticalStrut(4));
                p.add(campos[i]);
                p.add(Box.createVerticalStrut(12));
            }
            accion.setAlignmentX(LEFT_ALIGNMENT);
            p.add(accion);
            return p;
        }

        static JPanel transparente(java.awt.LayoutManager orden) {
            JPanel p = new JPanel(orden);
            p.setOpaque(false);
            return p;
        }

        static JLabel etiqueta(String texto, Color color) {
            JLabel l = new JLabel(texto);
            l.setForeground(color);
            return l;
        }

        static JTextField campo(Font fuente) {
            JTextField t = new JTextField();
            t.setFont(fuente);
            t.setBackground(FONDO);
            t.setForeground(TEXTO);
            t.setCaretColor(TEXTO);
            t.setSelectionColor(ACENTO);
            t.setSelectedTextColor(FONDO);
            t.setBorder(BorderFactory.createCompoundBorder(new Redondo(LINEA, 12),
                BorderFactory.createEmptyBorder(4, 10, 4, 10)));
            return t;
        }

        static JButton boton(String texto) {
            JButton b = new JButton(texto) {
                @Override
                protected void paintComponent(java.awt.Graphics g) {
                    fondoBoton(this, g);
                    super.paintComponent(g);
                }
            };
            vestir(b);
            return b;
        }

        // ---------- aspecto ----------

        static void vestir(AbstractButton b) {
            b.setFocusPainted(false);
            b.setContentAreaFilled(false);
            b.setOpaque(false);
            b.setForeground(TEXTO);
            b.setBorder(BorderFactory.createEmptyBorder(9, 18, 9, 18));
        }

        /** Borde redondeado; claro al pasar el mouse y de color si está elegido o tiene el teclado. */
        static void fondoBoton(AbstractButton b, java.awt.Graphics g) {
            java.awt.Graphics2D d = suave(g);
            boolean elegido = b.isSelected();
            if (elegido || b.isEnabled() && b.getModel().isRollover()) {
                d.setColor(SUAVE);
                d.fillRoundRect(0, 0, b.getWidth() - 1, b.getHeight() - 1, 14, 14);
            }
            d.setColor(elegido || b.isFocusOwner() ? ACENTO : LINEA);
            d.drawRoundRect(0, 0, b.getWidth() - 1, b.getHeight() - 1, 14, 14);
            d.dispose();
        }

        static java.awt.Graphics2D suave(java.awt.Graphics g) {
            java.awt.Graphics2D d = (java.awt.Graphics2D) g.create();
            d.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
            return d;
        }

        static String tono(String texto, Color c) {
            return String.format("<font color='#%06X'>%s</font>", c.getRGB() & 0xFFFFFF, texto);
        }

        static void combo(JComboBox<?> c) {
            c.setUI(new javax.swing.plaf.basic.BasicComboBoxUI() {
                @Override
                protected JButton createArrowButton() {
                    JButton b = new JButton() {
                        @Override
                        public void paintComponent(java.awt.Graphics g) {
                            java.awt.Graphics2D d = suave(g);
                            d.setColor(TEXTO);
                            d.setStroke(new java.awt.BasicStroke(1.8f));
                            int x = getWidth() / 2;
                            int y = getHeight() / 2;
                            d.drawPolyline(new int[] {x - 5, x, x + 5}, new int[] {y - 2, y + 3, y - 2}, 3);
                            d.dispose();
                        }
                    };
                    b.setBorder(BorderFactory.createEmptyBorder());
                    b.setContentAreaFilled(false);
                    b.setFocusable(false);
                    return b;
                }

                @Override
                public void paintCurrentValueBackground(java.awt.Graphics g, java.awt.Rectangle r, boolean foco) {
                    g.setColor(FONDO);
                    g.fillRect(r.x, r.y, r.width, r.height);
                }
            });
            c.setBackground(FONDO);
            c.setForeground(TEXTO);
            c.setPreferredSize(new Dimension(10, 40));
            c.setBorder(BorderFactory.createCompoundBorder(new Redondo(LINEA, 12),
                BorderFactory.createEmptyBorder(3, 6, 3, 6)));
            c.setRenderer(new DefaultListCellRenderer() {
                @Override
                public Component getListCellRendererComponent(JList<?> l, Object v, int i, boolean s, boolean f) {
                    super.getListCellRendererComponent(l, v, i, s, false);
                    setBackground(i >= 0 && s ? LINEA : FONDO);
                    setForeground(TEXTO);
                    setBorder(BorderFactory.createEmptyBorder(6, 6, 6, 6));
                    return this;
                }
            });
        }

        static void barra(JScrollPane s) {
            JPanel esquina = new JPanel();
            esquina.setBackground(FONDO);
            s.setCorner(ScrollPaneConstants.UPPER_RIGHT_CORNER, esquina);
            s.setBackground(FONDO);
            s.getVerticalScrollBar().setUI(new javax.swing.plaf.basic.BasicScrollBarUI() {
                @Override
                protected void configureScrollBarColors() {
                    thumbColor = LINEA;
                    trackColor = FONDO;
                    thumbHighlightColor = thumbDarkShadowColor = thumbLightShadowColor = LINEA;
                }

                @Override
                protected JButton createDecreaseButton(int o) {
                    return createIncreaseButton(o);
                }

                @Override
                protected JButton createIncreaseButton(int o) {
                    JButton b = new JButton();
                    b.setPreferredSize(new Dimension(0, 0));
                    return b;
                }
            });
            s.getVerticalScrollBar().setPreferredSize(new Dimension(10, 10));
            s.getVerticalScrollBar().setBorder(BorderFactory.createEmptyBorder());
        }

        static final class Redondo extends javax.swing.border.AbstractBorder {
            final Color color;
            final int arco;

            Redondo(Color color, int arco) {
                this.color = color;
                this.arco = arco;
            }

            @Override
            public void paintBorder(Component c, java.awt.Graphics g, int x, int y, int w, int h) {
                java.awt.Graphics2D d = suave(g);
                d.setColor(c instanceof JTextField && c.isFocusOwner() ? ACENTO : color);
                d.drawRoundRect(x, y, w - 1, h - 1, arco, arco);
                d.dispose();
            }

            @Override
            public java.awt.Insets getBorderInsets(Component c, java.awt.Insets i) {
                i.set(1, 1, 1, 1);
                return i;
            }
        }

        /** Casilla redondeada: azul con el visto cuando está marcada. */
        static final class Marca implements Icon {
            @Override public int getIconWidth() { return 18; }
            @Override public int getIconHeight() { return 18; }

            @Override
            public void paintIcon(Component c, java.awt.Graphics g, int x, int y) {
                java.awt.Graphics2D d = suave(g);
                boolean si = ((AbstractButton) c).isSelected();
                d.setColor(si ? ACENTO : SUAVE);
                d.fillRoundRect(x, y, 17, 17, 6, 6);
                d.setColor(si || c.isFocusOwner() ? ACENTO : GRIS);
                d.drawRoundRect(x, y, 17, 17, 6, 6);
                if (si) {
                    d.setColor(FONDO);
                    d.setStroke(new java.awt.BasicStroke(2.2f));
                    d.drawPolyline(new int[] {x + 4, x + 8, x + 14}, new int[] {y + 9, y + 13, y + 5}, 3);
                }
                d.dispose();
            }
        }

        static class Celda extends DefaultTableCellRenderer {
            final Color color;

            Celda(Color color) {
                this.color = color;
            }

            @Override
            public Component getTableCellRendererComponent(JTable t, Object v, boolean s, boolean f, int r, int c) {
                super.getTableCellRendererComponent(t, v, s, false, r, c);
                setBackground(s ? SUAVE : FONDO);
                setForeground(color);
                setFont(r >= 0 && c == 2 ? CODIGO : NORMAL);
                setBorder(r < 0 ? BorderFactory.createMatteBorder(0, 0, 1, 0, LINEA)
                    : BorderFactory.createEmptyBorder());
                return this;
            }
        }

        static final class CeldaMarca extends JCheckBox implements javax.swing.table.TableCellRenderer {
            CeldaMarca() {
                super(new Marca());
                setHorizontalAlignment(SwingConstants.CENTER);
            }

            @Override
            public Component getTableCellRendererComponent(JTable t, Object v, boolean s, boolean f, int r, int c) {
                setSelected(Boolean.TRUE.equals(v));
                setBackground(s ? SUAVE : FONDO);
                return this;
            }
        }

        /** El estado como una placa de color: roja vencida, ámbar por vencer, verde al día. */
        final class Estado extends Celda {
            Color placa = FONDO;

            Estado() {
                super(TEXTO);
                setHorizontalAlignment(SwingConstants.CENTER);
            }

            @Override
            public Component getTableCellRendererComponent(JTable t, Object v, boolean s, boolean f, int r, int c) {
                super.getTableCellRendererComponent(t, v, s, f, r, c);
                long dias = ChronoUnit.DAYS.between(hoy, visibles.get(r).vence);
                setForeground(dias < 0 ? ROJO : dias <= DIAS_AVISO ? AMBAR : VERDE);
                placa = dias < 0 ? FONDO_ROJO : dias <= DIAS_AVISO ? FONDO_AMBAR : FONDO_VERDE;
                setOpaque(false);
                return this;
            }

            @Override
            protected void paintComponent(java.awt.Graphics g) {
                java.awt.Graphics2D d = suave(g);
                d.setColor(getBackground());
                d.fillRect(0, 0, getWidth(), getHeight());
                d.setColor(placa);
                d.fillRoundRect(8, 8, getWidth() - 16, getHeight() - 16, 12, 12);
                d.dispose();
                super.paintComponent(g);
            }
        }

        /** La misma letra en todo, salvo el título y los códigos. */
        static void fuentes(Component c) {
            if (!(c.getFont() != null && (c.getFont().getSize() == 20 || c.getFont().equals(CODIGO)))) {
                c.setFont(NORMAL);
            }
            if (c instanceof java.awt.Container x) {
                for (Component h : x.getComponents()) {
                    fuentes(h);
                }
            }
        }

        final class ModeloClientes extends AbstractTableModel {
            final String[] columnas = {"", "Cliente", "Equipo", "Vence", ""};

            @Override public int getRowCount() { return visibles.size(); }
            @Override public int getColumnCount() { return columnas.length; }
            @Override public String getColumnName(int c) { return columnas[c]; }
            @Override public Class<?> getColumnClass(int c) { return c == 0 ? Boolean.class : String.class; }
            @Override public boolean isCellEditable(int f, int c) { return c <= 1; }

            @Override
            public Object getValueAt(int f, int c) {
                Cliente x = visibles.get(f);
                long dias = ChronoUnit.DAYS.between(hoy, x.vence);
                return switch (c) {
                    case 0 -> x.marcado;
                    case 1 -> x.titulo();
                    case 2 -> x.equipo;
                    case 3 -> x.vence.format(CORTA).replace(".", "");
                    default -> dias < 0 ? "Vencida" : dias == 0 ? "Vence hoy" : dias == 1 ? "Vence mañana"
                        : dias <= DIAS_AVISO ? "En " + dias + " días" : "Al día";
                };
            }

            @Override
            public void setValueAt(Object v, int f, int c) {
                Cliente x = visibles.get(f);
                if (c == 0) {
                    x.marcado = (Boolean) v;
                } else if (!limpio((String) v).isEmpty() && !v.equals(x.titulo())) {
                    x.nombre = limpio((String) v);
                    intentar(() -> guardarCliente(x));
                }
                fireTableRowsUpdated(f, f);
                actualizarBotones();
            }
        }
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
