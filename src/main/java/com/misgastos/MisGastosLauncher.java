package com.misgastos;

import com.misgastos.diagnostico.CodigoError;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.scene.control.Alert;
import javafx.scene.control.DialogPane;
import javafx.scene.image.Image;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;

import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.channels.OverlappingFileLockException;
import java.nio.file.StandardOpenOption;
import java.util.concurrent.CountDownLatch;

import com.misgastos.service.CopiaBaseDatos;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import com.misgastos.diagnostico.RevisionBase;
import java.io.IOException;
import org.slf4j.Logger;

/**
 * Punto de entrada real de la aplicación.
 * No extiende Application (necesario para ejecutar desde el fat jar y el instalador).
 * Prepara la carpeta y la base de datos ANTES de que Spring intente conectarse.
 */
public class MisGastosLauncher {

    private static final String PLANTILLA = "/plantilla/misgastos.db";

    // Respaldo automático: una copia por día (la de la primera apertura) y se conservan 30.
    // Antes de aplicar una importación se guarda una copia aparte y se conservan 10.
    private static final String CARPETA_RESPALDOS = "respaldos";
    private static final String PREFIJO_DIARIO = "misgastos_";
    private static final String PREFIJO_PREVIO = "antes-de-importar_";
    private static final int RESPALDOS_A_CONSERVAR = 30;
    private static final int PREVIOS_A_CONSERVAR = 10;
    /** Copia que se hace justo antes de actualizar la base a una versión nueva del programa. */
    static final String PREFIJO_ACTUALIZAR = "antes-de-actualizar_";
    private static final int ACTUALIZACIONES_A_CONSERVAR = 10;

    /** Archivo que deja la pantalla "Respaldo de datos" al importar; se aplica en el siguiente arranque. */
    public static final String ARCHIVO_IMPORTACION = "importacion-pendiente.db";
    /** Copia importada que no pasó la revisión al arrancar: se aparta aquí y no se aplica (DEC-009). */
    static final String ARCHIVO_RECHAZADO = "importacion-rechazada.db";
    /**
     * Marca de una restauración aplicada que todavía no llegó a abrir el programa (DEC-009, fase 3).
     * Guarda la ruta de la copia previa. Se borra cuando la ventana de login ya se mostró.
     */
    static final String ARCHIVO_MARCA = "restauracion-sin-confirmar.txt";
    /** Base restaurada que no arrancó: se aparta aquí al volver a la anterior. */
    static final String ARCHIVO_FALLIDO = "restauracion-fallida.db";

    /** Carpeta de datos del arranque actual (null en pruebas). */
    private static volatile Path carpetaDatos;
    /** Mensaje para mostrar al usuario en pantalla cuando el programa ya abrió (o null). */
    private static volatile String avisoUsuario;

    // Avisos del arranque: Logback todavía no existe cuando ocurren, así que se guardan
    // aquí y MisGastosApplication los pasa a misgastos.log cuando Spring ya arrancó.
    private static final List<String[]> AVISOS = new ArrayList<>();
    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm:ss");

    public static void main(String[] args) {
        RegistroLog.iniciar();

        // dev al ejecutar desde Maven/IDE; producción en el programa instalado (jpackage)
        if (System.getProperty("spring.profiles.active") == null
                && System.getProperty("jpackage.app-path") == null) {
            System.setProperty("spring.profiles.active", "dev");
        }

        // DT-001 / TASK-005: una sola ventana a la vez. Si ya hay otra abierta, no se toca la base
        // (ni respaldo, ni restauración, ni migraciones): se avisa y se sale.
        Path carpeta = Paths.get(System.getProperty("user.home"), "MisGastos");
        if (tomarBloqueo(carpeta) == Bloqueo.YA_ABIERTO) {
            avisarYaAbierto();
            System.exit(0);
            return;
        }

        try {
            prepararBaseDeDatos();
        } catch (RuntimeException e) {
            // Sin base lista no se abre el programa: se explica el motivo en una ventana y se sale
            avisarErrorBase(e);
            System.exit(1);
            return;
        }
        Application.launch(MisGastosApplication.class, args);
    }

    // ==================== UNA SOLA INSTANCIA ====================

    /** Archivo de bloqueo: lo retiene el programa abierto; el sistema lo libera al cerrarse. */
    static final String ARCHIVO_BLOQUEO = "misgastos.lock";

    enum Bloqueo { TOMADO, YA_ABIERTO, SIN_COMPROBAR }

    /** Se guarda en un campo para que el bloqueo dure mientras el programa esté abierto. */
    private static volatile FileLock bloqueoInstancia;

    /**
     * Intenta tomar el bloqueo exclusivo de la carpeta de datos.
     *
     * @return TOMADO si este programa es el único abierto; YA_ABIERTO si otro ya lo tiene;
     *         SIN_COMPROBAR si el archivo de bloqueo no se pudo usar (se sigue como antes)
     */
    static Bloqueo tomarBloqueo(Path carpeta) {
        FileChannel canal = null;
        try {
            Files.createDirectories(carpeta);
            canal = FileChannel.open(carpeta.resolve(ARCHIVO_BLOQUEO),
                    StandardOpenOption.CREATE, StandardOpenOption.WRITE);
            FileLock bloqueo = canal.tryLock();
            if (bloqueo != null) {
                bloqueoInstancia = bloqueo;
                return Bloqueo.TOMADO;
            }
        } catch (OverlappingFileLockException yaTomado) {
            // este mismo proceso ya lo tiene
        } catch (Exception e) {
            // Si el bloqueo no se puede usar (p. ej. carpeta sin permisos), no se impide abrir
            // el programa: se sigue como antes y se deja constancia.
            warn("no se pudo comprobar si MisGastos ya estaba abierto: " + e.getMessage());
            cerrar(canal);
            return Bloqueo.SIN_COMPROBAR;
        }
        cerrar(canal);
        return Bloqueo.YA_ABIERTO;
    }

    /** Suelta el bloqueo (solo para pruebas; el programa lo retiene hasta cerrarse). */
    static void soltarBloqueo() {
        FileLock bloqueo = bloqueoInstancia;
        bloqueoInstancia = null;
        if (bloqueo != null) {
            try {
                bloqueo.release();
            } catch (Exception ignorada) {
                // nada más que hacer
            }
            cerrar(bloqueo.channel());
        }
    }

    private static void cerrar(FileChannel canal) {
        if (canal != null) {
            try {
                canal.close();
            } catch (Exception ignorada) {
                // nada más que hacer
            }
        }
    }

    /** Muestra "ExpenseFlow ya está abierto" con JavaFX, antes de que arranque el programa. */
    /** La base no se pudo preparar (versión más nueva, copia previa o migración fallida). */
    private static void avisarErrorBase(RuntimeException e) {
        Throwable causa = e.getCause() != null ? e.getCause() : e;
        String motivo = CodigoError.textoArranque(causa);
        System.err.println("[" + CodigoError.codigo(causa) + "] No se pudo preparar la base de datos:");
        causa.printStackTrace();
        try {
            CountDownLatch cerrado = new CountDownLatch(1);
            Platform.startup(() -> {
                Alert aviso = new Alert(Alert.AlertType.ERROR);
                aviso.setTitle("ExpenseFlow");
                aviso.setHeaderText("ExpenseFlow no puede abrir la base de datos");
                aviso.setContentText(motivo);
                aviso.getDialogPane().setMinWidth(520);
                darEstiloAviso(aviso);
                aviso.setOnHidden(ev -> cerrado.countDown());
                aviso.show();
            });
            cerrado.await();
            Platform.exit();
        } catch (Exception ex) {
            // Sin ventana: el motivo ya quedó en la consola y en el registro
        }
    }

    private static void avisarYaAbierto() {
        warn("MisGastos ya está abierto; no se abre una segunda ventana.");
        try {
            CountDownLatch cerrado = new CountDownLatch(1);
            Platform.startup(() -> {
                Alert aviso = new Alert(Alert.AlertType.INFORMATION);
                aviso.setTitle("ExpenseFlow");
                aviso.setHeaderText("ExpenseFlow ya está abierto");
                aviso.setContentText("Ya hay una ventana del programa abierta en este computador. "
                        + "Búscala en la barra de tareas.");
                darEstiloAviso(aviso);
                aviso.setOnHidden(e -> cerrado.countDown());
                aviso.show();
            });
            cerrado.await();
            Platform.exit();
        } catch (Exception e) {
            System.err.println("MisGastos ya está abierto.");
        }
    }

    /**
     * El aviso sale antes de que arranque el programa, cuando EstilosVentanas todavía no está
     * instalado: se le pone aquí la hoja de estilos, el icono del programa y un icono propio.
     * Solo aspecto; si algo falla, el aviso se muestra igual con el estilo de JavaFX.
     */
    private static void darEstiloAviso(Alert aviso) {
        DialogPane panel = aviso.getDialogPane();
        try {
            panel.getStylesheets().add(
                    MisGastosLauncher.class.getResource("/css/styles.css").toExternalForm());
        } catch (Exception ignorada) {
            // sin hoja de estilos: aspecto por defecto
        }
        panel.getStyleClass().add("aviso-instancia");
        panel.setPrefWidth(440);
        panel.setMinHeight(Region.USE_PREF_SIZE); // el texto completo, sin "..."

        Region simbolo = new Region();
        simbolo.getStyleClass().addAll("icono", "icono-info", "icono-lg");
        StackPane circulo = new StackPane(simbolo);
        circulo.getStyleClass().add("aviso-icono");
        aviso.setGraphic(circulo);

        try (InputStream in = MisGastosLauncher.class.getResourceAsStream("/images/app-icon.png")) {
            if (in != null && panel.getScene().getWindow() instanceof Stage ventana) {
                ventana.getIcons().add(new Image(in, 64, 64, true, true));
            }
        } catch (Exception ignorada) {
            // sin icono: el de Java
        }
    }

    // ==================== AVISOS (consola + registro) ====================

    private static void info(String mensaje) {
        System.out.println(mensaje);
        anotar("INFO", mensaje);
    }

    private static void warn(String mensaje) {
        System.err.println("ADVERTENCIA: " + mensaje);
        anotar("WARN", mensaje);
    }

    private static void error(String mensaje) {
        System.err.println("ERROR: " + mensaje);
        anotar("ERROR", mensaje);
    }

    private static synchronized void anotar(String nivel, String mensaje) {
        try {
            AVISOS.add(new String[]{nivel, LocalTime.now().format(HORA), mensaje});
        } catch (Exception ignorada) {
            // nunca debe impedir que el programa abra
        }
    }

    /**
     * Pasa los avisos del arranque al registro principal (misgastos.log).
     * Se llama una sola vez, cuando Spring y Logback ya arrancaron.
     * La hora real del hecho va dentro del mensaje.
     */
    public static synchronized void volcarAvisos(Logger log) {
        try {
            for (String[] a : AVISOS) {
                switch (a[0]) {
                    case "ERROR" -> log.error("[arranque {}] {}", a[1], a[2]);
                    case "WARN" -> log.warn("[arranque {}] {}", a[1], a[2]);
                    default -> log.info("[arranque {}] {}", a[1], a[2]);
                }
            }
        } catch (Exception ignorada) {
            // el programa sigue igual
        } finally {
            AVISOS.clear();
        }
    }

    // ==================== PREPARAR BASE ====================

    private static void prepararBaseDeDatos() {
        try {
            Path carpeta = Paths.get(System.getProperty("user.home"), "MisGastos");
            Files.createDirectories(carpeta);

            Path db = carpeta.resolve("misgastos.db");
            carpetaDatos = carpeta;

            // DEC-009 fase 3: si la última restauración no llegó a abrir el programa, se vuelve
            // a la base anterior antes de hacer cualquier otra cosa
            revertirRestauracionSinConfirmar(carpeta, db,
                    "La copia que importaste no llegó a abrir el programa la última vez.");

            // Primer arranque: si no hay base (o está vacía), copiar la plantilla
            if (!Files.exists(db) || Files.size(db) == 0) {
                try (InputStream in = MisGastosLauncher.class.getResourceAsStream(PLANTILLA)) {
                    if (in != null) {
                        Files.copy(in, db, StandardCopyOption.REPLACE_EXISTING);
                        info("Base inicial creada desde la plantilla: " + db);
                    } else {
                        warn("no se encontró la plantilla " + PLANTILLA);
                    }
                }
            }

            // Copia diaria ANTES de que Spring abra la base. Si falla, solo se avisa:
            // nunca impide abrir el programa.
            respaldarBaseDeDatos(carpeta, db);

            // Si hay una importación en espera, primero se guarda una copia aparte de lo actual.
            // Si esa copia falla, NO se aplica la importación (para no perder datos sin copia).
            if (Files.exists(carpeta.resolve(ARCHIVO_IMPORTACION))) {
                Path previa = null;
                boolean copiaHecha;
                try {
                    previa = respaldarAntesDeImportar(carpeta, db);
                    copiaHecha = true;
                } catch (Exception e) {
                    warn("no se pudo crear la copia previa a la importación: " + e.getMessage());
                    copiaHecha = false;
                }
                if (copiaHecha) {
                    aplicarImportacionPendiente(carpeta, db, previa);
                } else {
                    warn("no se pudo guardar la copia previa, así que NO se aplica "
                            + "la importación pendiente. Se intentará en el próximo arranque.");
                    avisar("No se aplicó la copia que importaste porque no se pudo guardar antes una copia "
                            + "de tus datos actuales. Se intentará de nuevo la próxima vez que abras el programa.");
                }
            }

            // DEC-009 fase 3: si las migraciones fallan sobre una base recién restaurada,
            // se vuelve a la anterior y se migra esa
            try {
                actualizarBase(carpeta, db);
            } catch (RuntimeException e) {
                if (!revertirRestauracionSinConfirmar(carpeta, db,
                        "La copia que importaste no se pudo actualizar a esta versión del programa.")) {
                    throw e;
                }
                actualizarBase(carpeta, db);
            }
            // DEC-008 3a/4: copia de la base recién migrada, antes de que Hibernate la complete
            RevisionBase.tomarFoto(db);

            String dbPath = db.toString().replace('\\', '/');
            System.setProperty("spring.datasource.url", "jdbc:sqlite:" + dbPath + "?foreign_keys=on");
        } catch (Exception e) {
            throw new IllegalStateException("No se pudo preparar la base de datos", e);
        }
    }

    /**
     * Guarda una copia de la base en MisGastos\respaldos: una por día (la de la primera
     * apertura del día) y conserva las últimas 30. Se hace al arrancar, cuando la base
     * todavía no está en uso, así que el archivo está completo y consistente.
     *
     * @return true si la copia quedó hecha (o ya existía la de hoy, o no había nada que respaldar);
     *         false si no se pudo crear la copia.
     */
    private static boolean respaldarBaseDeDatos(Path carpeta, Path db) {
        Path carpetaRespaldos = carpeta.resolve(CARPETA_RESPALDOS);
        try {
            if (!Files.exists(db) || Files.size(db) == 0) {
                return true; // nada que respaldar
            }

            Files.createDirectories(carpetaRespaldos);

            if (yaHayCopiaDeHoy(carpetaRespaldos)) {
                info("Ya existe la copia de hoy, no se crea otra.");
            } else {
                String marca = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss"));
                Path copia = carpetaRespaldos.resolve(PREFIJO_DIARIO + marca + ".db");
                // DEC-009: copia hecha por SQLite (incluye el -wal) y verificada
                CopiaBaseDatos.copiar(db, copia);
                info("Respaldo creado y verificado: " + copia);
            }
        } catch (Exception e) {
            warn("no se pudo crear el respaldo automático: " + e.getMessage());
            return false;
        }

        // La copia ya existe: si la limpieza falla, no cambia el resultado
        try {
            limpiarRespaldosAntiguos(carpetaRespaldos, PREFIJO_DIARIO, RESPALDOS_A_CONSERVAR);
        } catch (Exception e) {
            warn("no se pudieron limpiar los respaldos antiguos: " + e.getMessage());
        }
        return true;
    }

    /**
     * Si a la base le faltan migraciones de este programa, primero guarda una copia verificada
     * («antes-de-actualizar_fecha_V15-a-V21.db») y después migra. Si la copia no se puede hacer, no se
     * actualiza la base y el programa no abre: los datos quedan como estaban.
     */
    static void actualizarBase(Path carpeta, Path db) {
        // DEC-031: una base de una versión más nueva no se abre ni se toca con un programa más viejo
        int guardada;
        int conocida = MigracionesBase.ultimaVersion();
        try {
            guardada = MigracionesBase.versionGuardada(db);
        } catch (Exception e) {
            throw new IllegalStateException("No se pudo leer la versión de la base de datos.", e);
        }
        if (guardada > conocida) {
            throw new IllegalStateException("Esta base de datos es de una versión más nueva de ExpenseFlow "
                    + "(base versión " + guardada + ") y este programa solo llega a la versión " + conocida + ". "
                    + "Instala la versión más reciente del programa. Tus datos no se modificaron.");
        }
        int[] pendiente;
        try {
            pendiente = MigracionesBase.pendiente(db);
        } catch (Exception e) {
            throw new IllegalStateException("No se pudo leer la versión de la base de datos.", e);
        }
        if (pendiente != null) {
            try {
                Path copia = respaldarAntesDeActualizar(carpeta, db, pendiente[0], pendiente[1]);
                info("Copia antes de actualizar la base de V" + pendiente[0] + " a V" + pendiente[1] + ": " + copia);
            } catch (Exception e) {
                throw new IllegalStateException("No se pudo guardar la copia de seguridad antes de actualizar la "
                        + "base de datos, así que no se actualizó y tus datos quedan como estaban. Revisa que haya "
                        + "espacio libre en el disco y vuelve a abrir el programa.", e);
            }
        }
        MigracionesBase.aplicar(db);
    }

    static Path respaldarAntesDeActualizar(Path carpeta, Path db, int desde, int hasta) throws Exception {
        Path carpetaRespaldos = carpeta.resolve(CARPETA_RESPALDOS);
        Files.createDirectories(carpetaRespaldos);
        String marca = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss"));
        Path copia = carpetaRespaldos.resolve(PREFIJO_ACTUALIZAR + marca + "_V" + desde + "-a-V" + hasta + ".db");
        // Copia hecha por SQLite (incluye el -wal) y verificada, como las demás (DEC-009)
        CopiaBaseDatos.copiar(db, copia);
        try {
            limpiarRespaldosAntiguos(carpetaRespaldos, PREFIJO_ACTUALIZAR, ACTUALIZACIONES_A_CONSERVAR);
        } catch (Exception e) {
            warn("no se pudieron limpiar las copias antiguas previas a actualizar: " + e.getMessage());
        }
        return copia;
    }

    /** true si en la carpeta de respaldos ya hay una copia diaria con la fecha de hoy. */
    private static boolean yaHayCopiaDeHoy(Path carpetaRespaldos) throws IOException {
        String prefijoHoy = PREFIJO_DIARIO + LocalDate.now() + "_";
        try (Stream<Path> archivos = Files.list(carpetaRespaldos)) {
            return archivos.anyMatch(p -> {
                String n = p.getFileName().toString();
                return n.startsWith(prefijoHoy) && n.endsWith(".db");
            });
        }
    }

    /**
     * Guarda una copia aparte de lo actual justo antes de aplicar una importación.
     *
     * @return la copia creada y verificada, o null si no había nada que respaldar
     * @throws Exception si no se pudo crear la copia (entonces no se debe aplicar la importación)
     */
    private static Path respaldarAntesDeImportar(Path carpeta, Path db) throws Exception {
        Path carpetaRespaldos = carpeta.resolve(CARPETA_RESPALDOS);
        if (!Files.exists(db) || Files.size(db) == 0) {
            return null; // nada que respaldar
        }

        Files.createDirectories(carpetaRespaldos);

        String marca = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss"));
        Path copia = carpetaRespaldos.resolve(PREFIJO_PREVIO + marca + ".db");
        // DEC-009: copia hecha por SQLite (incluye el -wal) y verificada
        CopiaBaseDatos.copiar(db, copia);
        info("Copia previa a la importación creada: " + copia);

        // La copia ya existe: si la limpieza falla, no cambia el resultado
        try {
            limpiarRespaldosAntiguos(carpetaRespaldos, PREFIJO_PREVIO, PREVIOS_A_CONSERVAR);
        } catch (Exception e) {
            warn("no se pudieron limpiar las copias previas antiguas: " + e.getMessage());
        }
        return copia;
    }

    /** Borra los respaldos más viejos con ese prefijo; el nombre lleva la fecha, así que ordenar por nombre basta. */
    private static void limpiarRespaldosAntiguos(Path carpetaRespaldos, String prefijo, int conservar)
            throws IOException {
        List<Path> respaldos;
        try (Stream<Path> archivos = Files.list(carpetaRespaldos)) {
            respaldos = archivos
                    .filter(p -> {
                        String n = p.getFileName().toString();
                        return n.startsWith(prefijo) && n.endsWith(".db");
                    })
                    .sorted()
                    .toList();
        }

        int sobrantes = respaldos.size() - conservar;
        for (int i = 0; i < sobrantes; i++) {
            try {
                Files.deleteIfExists(respaldos.get(i));
            } catch (Exception e) {
                warn("no se pudo borrar el respaldo antiguo " + respaldos.get(i) + ": " + e.getMessage());
            }
        }
    }

    /**
     * Si el usuario importó una copia, la reemplaza ahora, antes de que Spring abra la base.
     * Ya se guardó una copia previa de la base anterior justo arriba (respaldarAntesDeImportar).
     *
     * DEC-009, fase 2: la copia se revisa otra vez; los cambios del -wal pasan a la base actual
     * antes de tocar nada; y el reemplazo se hace en un solo paso. Si algo falla antes del
     * reemplazo, la base actual queda exactamente como estaba.
     */
    static void aplicarImportacionPendiente(Path carpeta, Path db, Path previa) {
        Path pendiente = carpeta.resolve(ARCHIVO_IMPORTACION);
        Path marca = carpeta.resolve(ARCHIVO_MARCA);
        try {
            if (!Files.exists(pendiente)) {
                return;
            }
            if (Files.size(pendiente) == 0) {
                Files.deleteIfExists(pendiente);
                return;
            }

            // 1. La copia se revisa justo antes de aplicarla (pudo cambiar o dañarse desde que se eligió)
            String problema = CopiaBaseDatos.validarParaRestaurar(pendiente, MigracionesBase.ultimaVersion());
            if (problema != null) {
                Path rechazada = carpeta.resolve(ARCHIVO_RECHAZADO);
                Files.move(pendiente, rechazada, StandardCopyOption.REPLACE_EXISTING);
                error("la copia importada NO se aplicó porque no pasó la revisión: " + problema
                        + " Tus datos actuales no se tocaron. El archivo quedó en " + rechazada);
                avisar("No se aplicó la copia que importaste: " + problema
                        + "\n\nTus datos actuales no se tocaron.");
                return;
            }

            // 2. Los cambios recientes que estén en el -wal pasan a la base actual. Si no se puede,
            //    no se reemplaza nada y se intentará en el próximo arranque.
            CopiaBaseDatos.consolidarWal(db);

            // 3. Los auxiliares ya no guardan datos: se quitan para que no se mezclen con la base nueva
            Files.deleteIfExists(Path.of(db + "-wal"));
            Files.deleteIfExists(Path.of(db + "-shm"));
            Files.deleteIfExists(Path.of(db + "-journal"));

            // 4. Fase 3: marca con la copia previa, para volver a ella si la base nueva no llega a abrir
            if (previa != null) {
                Files.writeString(marca, previa.toAbsolutePath().toString(), StandardCharsets.UTF_8);
            }

            // 5. Reemplazo en un solo paso: o queda la base nueva o sigue la anterior, nunca a medias
            Files.move(pendiente, db, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            info("Copia importada y aplicada: " + db);
        } catch (Exception e) {
            try {
                Files.deleteIfExists(marca); // la base no se reemplazó: no hay nada que confirmar
            } catch (Exception ignorada) {
                // si quedara, al volver a la copia previa no se pierde nada
            }
            error("[" + CodigoError.codigo(e) + "] no se pudo aplicar la copia importada; la base actual no se modificó: "
                    + e.getMessage());
            avisar("No se pudo aplicar la copia que importaste. Tus datos actuales no se modificaron "
                    + "y se intentará de nuevo la próxima vez que abras el programa.\n\nCódigo: " + CodigoError.codigo(e));
        }
    }

    /**
     * DEC-009 fase 3: si hay una restauración sin confirmar, vuelve a la copia previa que
     * guarda la marca. La base restaurada se aparta como restauracion-fallida.db.
     *
     * @return true si se volvió a la base anterior; false si no había nada que revertir o no se pudo
     */
    static boolean revertirRestauracionSinConfirmar(Path carpeta, Path db, String motivo) {
        Path marca = carpeta.resolve(ARCHIVO_MARCA);
        if (!Files.exists(marca)) {
            return false;
        }
        try {
            Path previa = Path.of(Files.readString(marca, StandardCharsets.UTF_8).trim());
            String problema = Files.exists(previa) ? CopiaBaseDatos.validar(previa)
                    : "no se encontró la copia previa " + previa;
            if (problema != null) {
                Files.deleteIfExists(marca); // no hay a dónde volver: no se reintenta en cada arranque
                error("no se pudo volver a la base anterior a la restauración: " + problema);
                avisar(motivo + "\n\nNo se pudo volver automáticamente a tus datos anteriores (" + problema
                        + "). Tus copias están en la carpeta MisGastos\\respaldos.");
                return false;
            }

            // La base restaurada se aparta por si se quiere revisar; si no se puede copiar, se sigue
            try {
                Files.copy(db, carpeta.resolve(ARCHIVO_FALLIDO), StandardCopyOption.REPLACE_EXISTING);
            } catch (Exception e) {
                warn("no se pudo apartar la base restaurada que falló: " + e.getMessage());
            }
            Files.deleteIfExists(Path.of(db + "-wal"));
            Files.deleteIfExists(Path.of(db + "-shm"));
            Files.deleteIfExists(Path.of(db + "-journal"));

            // La copia previa se prepara al lado y entra en un solo paso
            Path temporal = carpeta.resolve("misgastos.db.recuperando");
            Files.copy(previa, temporal, StandardCopyOption.REPLACE_EXISTING);
            Files.move(temporal, db, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            Files.deleteIfExists(marca);

            warn("se volvió a la base anterior a la restauración (" + previa + "). Motivo: " + motivo);
            avisar(motivo + "\n\nPor seguridad se volvió automáticamente a tus datos anteriores. "
                    + "La copia importada quedó en MisGastos\\" + ARCHIVO_FALLIDO + ".");
            return true;
        } catch (Exception e) {
            error("[" + CodigoError.codigo(e) + "] no se pudo volver a la base anterior a la restauración: " + e.getMessage());
            avisar(motivo + "\n\nNo se pudo volver automáticamente a tus datos anteriores. "
                    + "Se intentará de nuevo la próxima vez que abras el programa.\n\nCódigo: " + CodigoError.codigo(e));
            return false;
        }
    }

    /**
     * La ventana principal ya se mostró: la restauración aplicada en este arranque queda confirmada
     * (DEC-009 fase 3). Lo llama MisGastosApplication.
     */
    public static void confirmarRestauracion() {
        Path carpeta = carpetaDatos;
        if (carpeta == null) {
            return;
        }
        try {
            if (Files.deleteIfExists(carpeta.resolve(ARCHIVO_MARCA))) {
                info("Restauración confirmada: el programa abrió con la copia importada.");
            }
        } catch (Exception e) {
            warn("no se pudo confirmar la restauración: " + e.getMessage());
        }
    }

    /** Devuelve el aviso pendiente para el usuario (o null) y lo borra, para mostrarlo una sola vez. */
    public static String tomarAvisoUsuario() {
        String aviso = avisoUsuario;
        avisoUsuario = null;
        return aviso;
    }

    private static void avisar(String mensaje) {
        String anterior = avisoUsuario;
        avisoUsuario = anterior == null ? mensaje : anterior + "\n\n" + mensaje;
    }
}