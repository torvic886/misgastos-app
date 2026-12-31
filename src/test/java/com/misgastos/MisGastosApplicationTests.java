package com.misgastos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.misgastos.model.AuditoriaLog;
import com.misgastos.model.Gasto;
import com.misgastos.model.Tarea;
import com.misgastos.model.Usuario;
import com.misgastos.model.Ventana;
import com.misgastos.repository.AuditoriaLogRepository;
import com.misgastos.repository.GastoRepository;
import com.misgastos.repository.UsuarioRepository;
import com.misgastos.service.CategoriaService;
import com.misgastos.service.ClienteService;
import com.misgastos.service.CorreccionDatosService;
import com.misgastos.service.GastoService;
import com.misgastos.service.MaquinaService;
import com.misgastos.service.PermisoDenegadoException;
import com.misgastos.service.SesionActual;
import com.misgastos.service.TareaFijaService;
import com.misgastos.service.TareaService;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.control.MenuItem;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * Arranque completo del programa como en una instalación nueva, sin tocar ninguna base real:
 * enciende JavaFX (como el lanzador), copia la plantilla a una carpeta temporal, le aplica las
 * migraciones hasta la última versión y arranca Spring sobre esa copia. Nunca abre
 * MisGastos\misgastos.db ni el misgastos.db del proyecto.
 */
@SpringBootTest
class MisGastosApplicationTests {

    private static final Path CARPETA;
    private static final Path BASE;

    static {
        try {
            CARPETA = Files.createTempDirectory("misgastos-contexto-");
            BASE = CARPETA.resolve("misgastos.db");
            try (InputStream in = MisGastosApplicationTests.class.getResourceAsStream("/plantilla/misgastos.db")) {
                if (in == null) {
                    throw new IllegalStateException("No se encontró la plantilla /plantilla/misgastos.db");
                }
                Files.copy(in, BASE, StandardCopyOption.REPLACE_EXISTING);
            }
            MigracionesBase.aplicar(BASE);
            Runtime.getRuntime().addShutdownHook(new Thread(MisGastosApplicationTests::borrarCarpeta));
        } catch (Exception e) {
            throw new IllegalStateException("No se pudo preparar la base temporal de la prueba", e);
        }
        encenderJavaFx();
    }

    /** Los controladores crean controles de JavaFX al construirse; el lanzador enciende JavaFX antes de Spring. */
    private static void encenderJavaFx() {
        try {
            Platform.startup(() -> { });
        } catch (IllegalStateException yaEncendido) {
            // Otra prueba ya lo encendió en esta misma ejecución
        }
    }

    @DynamicPropertySource
    static void baseTemporal(DynamicPropertyRegistry registro) {
        // Candado: solo una base dentro de la carpeta temporal de esta prueba
        assertThat(BASE.toAbsolutePath().normalize()).startsWith(CARPETA.toAbsolutePath().normalize());
        registro.add("spring.datasource.url",
                () -> "jdbc:sqlite:" + BASE.toString().replace('\\', '/') + "?foreign_keys=on");
    }

    private static void borrarCarpeta() {
        try (Stream<Path> archivos = Files.walk(CARPETA)) {
            archivos.sorted(Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
        } catch (Exception e) {
            // Es una carpeta temporal: si Windows la tiene abierta, se limpia luego
        }
    }

    @Test
    void contextLoads() {
        assertThat(MigracionesBase.ultimaVersion()).isGreaterThanOrEqualTo(22);
    }

    // ==================== PERMISOS POR OPERACIÓN (DEC-075) ====================

    @Autowired private ApplicationContext contexto;
    @Autowired private SesionActual sesion;
    @Autowired private UsuarioRepository usuarios;
    @Autowired private AuditoriaLogRepository auditoria;
    @Autowired private GastoRepository gastos;
    @Autowired private GastoService gastoService;
    @Autowired private ClienteService clienteService;
    @Autowired private CategoriaService categoriaService;
    @Autowired private MaquinaService maquinaService;
    @Autowired private TareaService tareaService;
    @Autowired private TareaFijaService tareaFijaService;
    @Autowired private CorreccionDatosService correccionDatosService;

    @AfterEach
    void cerrarSesion() {
        sesion.cerrar();
    }

    @Test
    void elUsuarioNormalRegistraPeroNoBorraNiCorrigeGastos() {
        Long normal = entrar("USUARIO", null);
        Gasto g = registrar(normal);

        assertThatThrownBy(() -> gastoService.eliminarGasto(g.getId())).isInstanceOf(PermisoDenegadoException.class);
        assertThatThrownBy(() -> gastoService.actualizarFecha(g.getId(), LocalDate.now().minusDays(1)))
                .isInstanceOf(PermisoDenegadoException.class);
        assertThat(gastos.findById(g.getId()).orElseThrow().getFecha()).isEqualTo(g.getFecha());
        assertThat(auditoria.findByUsuarioId(normal)).extracting(AuditoriaLog::getAccion)
                .containsOnly("ACCESO_DENEGADO").hasSize(2);

        entrar("ADMINISTRADOR", null);
        gastoService.eliminarGasto(g.getId());
        assertThat(gastoService.listarEliminados()).extracting(Gasto::getId).contains(g.getId());
    }

    @Test
    void quitarElPermisoODesactivarRigeDeInmediato() {
        Long id = entrar("USUARIO", null);
        registrar(id);
        long antes = gastos.count();
        Usuario u = usuarios.findById(id).orElseThrow();
        u.setPermisos("INICIO");
        usuarios.save(u);
        assertThatThrownBy(() -> registrar(id)).isInstanceOf(PermisoDenegadoException.class);
        u.setPermisos(null);
        u.setActivo(false);
        usuarios.save(u);
        assertThatThrownBy(() -> registrar(id)).isInstanceOf(PermisoDenegadoException.class);
        sesion.cerrar();
        assertThatThrownBy(() -> registrar(id)).isInstanceOf(PermisoDenegadoException.class);
        assertThat(gastos.count()).isEqualTo(antes);
    }

    @Test
    void elUsuarioNormalEditaClientesSinCambiarGastosNiBorrarlos() {
        entrar("USUARIO", null);
        var cliente = clienteService.crear("900100200", "Cliente Sintetico");
        clienteService.actualizar("900100200", "Cliente Editado", null, null, null, false);
        assertThatThrownBy(() -> clienteService.actualizar("900100200", "Otro", null, null, null, true))
                .isInstanceOf(PermisoDenegadoException.class);
        assertThatThrownBy(() -> clienteService.eliminar(List.of(cliente)))
                .isInstanceOf(PermisoDenegadoException.class);
        assertThat(clienteService.listarTodos()).extracting(c -> c.getNombre()).contains("Cliente Editado");
    }

    /** Crear una máquina guarda además su lectura inicial: vale el permiso de Máquinas, sin el de Contadores. */
    @Test
    void lasOperacionesInternasNoPidenOtroPermiso() {
        entrar("USUARIO", "INICIO,MAQUINAS");
        var m = maquinaService.crear(990001L, new BigDecimal("1"), "Sintetica", "S-990001", "Juego", 0L, 0L, 0L,
                LocalDate.now());
        assertThatThrownBy(() -> maquinaService.eliminarDefinitivamente(m.getId()))
                .isInstanceOf(PermisoDenegadoException.class);
    }

    @Test
    void yaLoHiceGuardaElGastoSinElPermisoDeMisGastos() {
        Long id = entrar("USUARIO", "INICIO");
        assertThatThrownBy(() -> registrar(id)).isInstanceOf(PermisoDenegadoException.class);
        var tarea = tareaService.crear(new TareaService.Datos("Tarea sintetica", null, id, LocalDate.now(), null,
                Tarea.Prioridad.MEDIA, 0));
        var cat = categoriaService.crearCategoria("Cat tarea", "x", "#000000");
        var sub = categoriaService.crearSubcategoria("Sub tarea", cat.getId());
        tareaFijaService.hacer(tarea.getId(), new TareaFijaService.GastoPedido(new BigDecimal("1000"),
                cat.getId(), sub.getId(), LocalDate.now()));
        assertThat(gastos.findAll()).anyMatch(g -> "Tarea sintetica".equalsIgnoreCase(g.getProducto()));
    }

    /** DEC-117: con una primera fila pequeña, la suma grande salía negativa. */
    @Test
    void corregirDatosSumaBienLosTotalesGrandes() {
        Long id = entrar("ADMINISTRADOR", null);
        var cat = categoriaService.crearCategoria("Cat suma", "x", "#000000");
        var sub = categoriaService.crearSubcategoria("Sub", cat.getId());
        for (String[] g : new String[][] {{"0001", "8000"}, {"Suma sintetica", "2000000000"},
                {"Suma sintetica", "1506330000"}}) {
            gastoService.registrarGasto(id, cat.getId(), sub.getId(), g[0], 1, new BigDecimal(g[1]), null, null, null,
                    LocalDate.now());
        }
        var valores = correccionDatosService.listar(CorreccionDatosService.Campo.PRODUCTO);
        assertThat(valores.get(0).total()).isEqualTo(8000);
        assertThat(valores).anySatisfy(v -> {
            assertThat(v.valor()).isEqualTo("Suma sintetica");
            assertThat(v.cantidad()).isEqualTo(2);
            assertThat(v.total()).isEqualTo(3_506_330_000d);
        });
    }

    @Test
    void lasPantallasOcultanLoReservadoAAdministradores() throws Exception {
        String todas = Stream.of(Ventana.values()).map(Enum::name).collect(Collectors.joining(","));
        for (String rol : List.of("USUARIO", "ADMINISTRADOR")) {
            entrar(rol, todas);
            boolean admin = rol.equals("ADMINISTRADOR");
            for (String[] caso : new String[][] {{"clientes", "btnEliminar"}, {"clientes", "btnImportar"},
                    {"gestion-billeteros", "opImportarExcel"}, {"gestion-turnos", "btnBorrarRango"},
                    {"nomina", "btnNuevoParametro"}, {"respaldo", "btnBorrarLecturas"}}) {
                assertThat(visible(caso[0], caso[1])).as(rol + " " + caso[0] + " " + caso[1]).isEqualTo(admin);
            }
            visible("gestion-maquinas", null);
            visible("contadores", null);
            assertThat(visible("lista-gastos", "btnEliminar")).isFalse(); // el dashboard lo muestra al administrador
        }
    }

    private boolean visible(String pantalla, String control) throws Exception {
        var tarea = new FutureTask<Boolean>(() -> {
            FXMLLoader cargador = new FXMLLoader(getClass().getResource("/fxml/" + pantalla + ".fxml"));
            cargador.setControllerFactory(contexto::getBean);
            cargador.load();
            Object elemento = control == null ? null : cargador.getNamespace().get(control);
            return elemento instanceof MenuItem opcion ? opcion.isVisible()
                    : elemento != null && ((Node) elemento).isVisible();
        });
        Platform.runLater(tarea);
        return tarea.get(60, TimeUnit.SECONDS);
    }

    private Long entrar(String rol, String permisos) {
        Usuario u = new Usuario();
        u.setUsername("sintetico-" + System.nanoTime());
        u.setPassword("sin-uso");
        u.setRol(rol);
        u.setPermisos(permisos);
        u.setActivo(true);
        Long id = usuarios.save(u).getId();
        sesion.iniciar(id, u.getUsername());
        return id;
    }

    private Gasto registrar(Long usuario) {
        var cat = categoriaService.crearCategoria("Cat " + System.nanoTime(), "x", "#000000");
        var sub = categoriaService.crearSubcategoria("Sub", cat.getId());
        return gastoService.registrarGasto(usuario, cat.getId(), sub.getId(), "Producto sintetico", 1,
                new BigDecimal("1000"), null, null, null, LocalDate.now());
    }

}
