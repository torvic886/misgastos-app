package com.misgastos.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.misgastos.model.Empleado;
import com.misgastos.model.Novedad;
import com.misgastos.model.TipoNovedad;
import com.misgastos.model.Usuario;
import com.misgastos.service.NovedadService;
import java.lang.reflect.Field;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TabPane;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.layout.HBox;
import javafx.scene.text.Text;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.util.ReflectionTestUtils;

/** DEC-112: pestaña Novedades de Turnos. Servicios simulados, datos inventados. */
class NovedadesPantallaTest {

    private static final LocalDate HOY = LocalDate.now();

    private final Map<Class<?>, Object> servicios = new HashMap<>();
    private final Map<Class<?>, Object> controladores = new HashMap<>();
    private final NovedadService novedades = servicio(NovedadService.class);
    private Stage ventana;

    @BeforeEach
    void preparar() {
        try {
            Platform.startup(() -> { });
        } catch (IllegalStateException e) {
            // JavaFX ya estaba encendido por otra prueba
        }
        Platform.setImplicitExit(false);
        when(novedades.listarEntre(any(), any())).thenReturn(List.of(
                novedad(1, "Elio Muestra", "HOMBRE", TipoNovedad.FALTA, -28, -28, null, null),
                novedad(2, "Dora Ejemplo", null, TipoNovedad.CAMBIO_TURNO, -23, -23, "Elio Muestra", "Diligencia personal"),
                novedad(3, "Katherine Ejemplo Prueba", "MUJER", TipoNovedad.INCAPACIDAD_LABORAL, -21, -18, null, "x".repeat(20) + " " + "motivo largo ".repeat(20)),
                novedad(4, "Beto Muestra", "HOMBRE", TipoNovedad.VACACIONES, -17, -6, null, "Vacaciones del año"),
                novedad(5, "Elio Muestra", "HOMBRE", TipoNovedad.INCAPACIDAD, -3, 2, null, "Gripa")));
    }

    @AfterEach
    void cerrar() throws Exception {
        enPantalla(() -> {
            if (ventana != null) {
                ventana.close();
            }
            return null;
        });
    }

    @Test
    void conservaColumnasOrdenYValores() throws Exception {
        abrir(1077);
        assertThat(enPantalla(() -> tabla().getColumns().stream().map(TableColumn::getText).toList())).containsExactly(
                "Empleado", "Tipo", "Desde", "Hasta", "Días", "Segunda persona", "Motivo", "Registrado por", "Acciones");
        assertThat(tabla().getItems()).extracting(Novedad::getId).containsExactly(1L, 2L, 3L, 4L, 5L);
        List<Object> segunda = enPantalla(() -> tabla().getColumns().stream().map(c -> (Object) c.getCellData(1)).toList());
        assertThat(segunda).contains("Dora Ejemplo", "Cambio de turno", "1", "Elio Muestra", "Diligencia personal", "admin");
    }

    @Test
    void cadaTipoDiceSuEfectoEnLaNomina() throws Exception {
        assertThat(GestionTurnosController.efecto(TipoNovedad.VACACIONES)).isEqualTo("se paga aparte");
        assertThat(GestionTurnosController.efecto(TipoNovedad.INCAPACIDAD)).isEqualTo("se paga aparte");
        assertThat(GestionTurnosController.efecto(TipoNovedad.INCAPACIDAD_LABORAL)).isEqualTo("se paga aparte");
        assertThat(GestionTurnosController.efecto(TipoNovedad.PERMISO)).isEqualTo("descuenta el día");
        assertThat(GestionTurnosController.efecto(TipoNovedad.FALTA)).isEqualTo("descuenta el día");
        assertThat(GestionTurnosController.efecto(TipoNovedad.CAMBIO_TURNO)).isEqualTo("no descuenta");
        assertThat(GestionTurnosController.efecto(TipoNovedad.NOTA)).isEqualTo("no descuenta");
        abrir(1077);
        assertThat(textos(0)).contains("Falta", "descuenta el día");
        assertThat(textos(1)).contains("DE", "no descuenta");
    }

    @Test
    void lasTarjetasSumanTodasLasNovedades() throws Exception {
        abrir(1077);
        assertThat(List.of(texto("lblNovTotal"), texto("lblNovPersonas"), texto("lblNovPagadas"),
                texto("lblNovDescuentan"), texto("lblNovOtras"))).containsExactly("5", "4 personas", "3", "1", "1");
    }

    @Test
    void soloLaVigenteDiceEnCurso() throws Exception {
        abrir(1077);
        assertThat(textos(4)).contains("en curso hoy");
        assertThat(textos(3)).doesNotContain("en curso hoy");
    }

    @Test
    void losTresPuntosAbrenElMismoMenu() throws Exception {
        abrir(1077);
        List<String> menu = enPantalla(() -> {
            ((Button) fila(0).lookup(".boton-puntos")).fire();
            ContextMenu m = Window.getWindows().stream().filter(ContextMenu.class::isInstance)
                    .map(ContextMenu.class::cast).findFirst().orElseThrow();
            List<String> opciones = m.getItems().stream().map(MenuItem::getText).toList();
            m.hide();
            return opciones;
        });
        assertThat(menu).containsExactly("Editar", "Eliminar");
    }

    @Test
    void sinNovedadesExplicaParaQueSirve() throws Exception {
        when(novedades.listarEntre(any(), any())).thenReturn(List.of());
        abrir(1077);
        assertThat(this.<HBox>campo("cajaNovResumen").isVisible()).isFalse();
        assertThat(texto("lblNovVacio")).startsWith("No hay novedades en ").endsWith(String.valueOf(HOY.getYear()));
        long botones = enPantalla(() -> tabla().lookupAll(".toolbar-blue").size());
        assertThat(botones).isEqualTo(1);
    }

    @Test
    void esteMesSeMarcaSoloEnElMesActual() throws Exception {
        abrir(1077);
        assertThat(this.<Button>campo("btnNovEsteMes").getStyleClass()).contains("nov-mes-actual");
        enPantalla(() -> {
            ReflectionTestUtils.invokeMethod(controladores.get(GestionTurnosController.class), "handleNovAnterior");
            return null;
        });
        assertThat(this.<Button>campo("btnNovEsteMes").getStyleClass()).doesNotContain("nov-mes-actual");
        YearMonth anterior = YearMonth.now().minusMonths(1);
        verify(novedades).listarEntre(anterior.atDay(1), anterior.atEndOfMonth());
    }

    @Test
    void ordenaPorFechaYPorDias() throws Exception {
        abrir(1077);
        ordenar(4);
        assertThat(tabla().getItems()).extracting(NovedadService::dias).containsExactly(1L, 1L, 4L, 6L, 12L);
        ordenar(2);
        assertThat(tabla().getItems()).extracting(Novedad::getFechaDesde).isSorted();
    }

    @Test
    void nadaSeCortaEnUnaVentanaAngosta() throws Exception {
        abrir(1000);
        List<String> cortados = enPantalla(() -> List.of((Node) tabla(), this.<Node>campo("cajaNovResumen")).stream()
                .flatMap(n -> n.lookupAll(".text").stream()).filter(Text.class::isInstance).map(n -> ((Text) n).getText())
                .filter(x -> x.endsWith("...") || x.endsWith("…")).toList());
        assertThat(cortados).isEmpty();
        double columnas = enPantalla(() -> tabla().getColumns().stream().mapToDouble(TableColumn::getWidth).sum());
        assertThat(columnas).as("todas las columnas caben").isLessThanOrEqualTo(tabla().getWidth());
    }

    private static Novedad novedad(long id, String persona, String avatar, TipoNovedad tipo, int desde, int hasta,
            String segunda, String motivo) {
        Novedad n = new Novedad();
        n.setId(id);
        n.setEmpleado(empleado(persona, avatar));
        n.setTipo(tipo.name());
        n.setFechaDesde(HOY.plusDays(desde));
        n.setFechaHasta(HOY.plusDays(hasta));
        n.setEmpleado2(segunda == null ? null : empleado(segunda, null));
        n.setMotivo(motivo);
        Usuario u = new Usuario();
        u.setUsername("admin");
        n.setRegistradoPor(u);
        n.setRegistradaEn(HOY.plusDays(desde).atTime(8, 15));
        return n;
    }

    private static Empleado empleado(String nombre, String avatar) {
        Empleado e = new Empleado();
        e.setId((long) nombre.hashCode());
        e.setNombre(nombre);
        e.setAvatar(avatar);
        return e;
    }

    private String texto(String etiqueta) {
        return this.<Label>campo(etiqueta).getText();
    }

    private void ordenar(int columna) throws Exception {
        enPantalla(() -> {
            tabla().getSortOrder().setAll(List.of(tabla().getColumns().get(columna)));
            return null;
        });
    }

    private void abrir(double ancho) throws Exception {
        controladores.clear();
        enPantalla(() -> {
            if (ventana != null) {
                ventana.close();
            }
            FXMLLoader f = new FXMLLoader(getClass().getResource("/fxml/gestion-turnos.fxml"));
            f.setControllerFactory(this::controlador);
            Parent raiz = f.load();
            Scene escena = new Scene(raiz, ancho, 590);
            escena.getStylesheets().add(getClass().getResource("/css/styles.css").toExternalForm());
            ventana = new Stage();
            ventana.setScene(escena);
            ventana.setOpacity(0);
            ventana.show();
            ((TabPane) escena.lookup(".tab-pane")).getSelectionModel().select(6);
            return null;
        });
        acomodar();
        acomodar();
    }

    private void acomodar() throws Exception {
        enPantalla(() -> {
            ventana.getScene().getRoot().applyCss();
            ventana.getScene().getRoot().layout();
            return null;
        });
    }

    /** Controlador real con todos sus servicios simulados. */
    private Object controlador(Class<?> tipo) {
        try {
            Object c = tipo.getDeclaredConstructor().newInstance();
            for (Field campo : tipo.getDeclaredFields()) {
                if (campo.isAnnotationPresent(Autowired.class)) {
                    ReflectionTestUtils.setField(c, campo.getName(), servicio(campo.getType()));
                }
            }
            controladores.put(tipo, c);
            return c;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    @SuppressWarnings("unchecked")
    private <T> T servicio(Class<T> tipo) {
        return (T) servicios.computeIfAbsent(tipo, t -> mock(t));
    }

    @SuppressWarnings("unchecked")
    private <T> T campo(String nombre) {
        return (T) ReflectionTestUtils.getField(controladores.get(GestionTurnosController.class), nombre);
    }

    private TableView<Novedad> tabla() {
        return campo("tablaNovedades");
    }

    private TableRow<?> fila(int n) {
        return tabla().lookupAll(".table-row-cell").stream().map(TableRow.class::cast)
                .filter(f -> f.getIndex() == n).findFirst().orElseThrow();
    }

    private List<String> textos(int n) throws Exception {
        return enPantalla(() -> fila(n).lookupAll(".label").stream().filter(Label.class::isInstance)
                .map(l -> ((Label) l).getText()).toList());
    }

    private static <T> T enPantalla(Callable<T> accion) throws Exception {
        FutureTask<T> t = new FutureTask<>(accion);
        Platform.runLater(t);
        return t.get(20, TimeUnit.SECONDS);
    }
}
