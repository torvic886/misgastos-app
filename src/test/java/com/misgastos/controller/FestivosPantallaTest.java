package com.misgastos.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.misgastos.model.Festivo;
import com.misgastos.service.FestivoService;
import com.misgastos.util.FestivosColombia;
import java.lang.reflect.Field;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TabPane;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.scene.text.Text;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.util.ReflectionTestUtils;

/** DEC-106: pestaña Festivos. Servicios simulados; los festivos salen del cálculo de ley. */
class FestivosPantallaTest {

    private final Map<Class<?>, Object> servicios = new HashMap<>();
    private final Map<Class<?>, Object> controladores = new HashMap<>();
    private static final int ANIO = LocalDate.now().getYear();
    private final FestivoService festivos = servicio(FestivoService.class);
    private Stage ventana;

    @BeforeEach
    void preparar() {
        try {
            Platform.startup(() -> { });
        } catch (IllegalStateException e) {
            // JavaFX ya estaba encendido por otra prueba
        }
        Platform.setImplicitExit(false);
        when(festivos.listarPorAnio(ANIO)).thenReturn(deLey(ANIO));
        when(festivos.listarPorAnio(ANIO + 1)).thenReturn(List.of());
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
    void conTodosLosFestivosNoAvisaYMuestraCadaMes() throws Exception {
        abrir(1077);
        assertThat(this.<HBox>campo("boxFaltanFestivos").isVisible()).isFalse();
        assertThat(this.<Button>campo("btnNuevoFestivo").getStyleClass()).contains("toolbar-blue");
        assertThat(this.<Label>campo("lblFesResumen").getText()).isEqualTo(deLey(ANIO).size() + " festivos");
        assertThat(this.<VBox>campo("boxFesMeses").getChildren()).hasSize(12);
        assertThat(enPantalla(() -> this.<VBox>campo("boxFesMeses").lookupAll(".fes-dia").size()))
                .isEqualTo(deLey(ANIO).size());
        assertThat(textos(0)).contains("1", "ENE", "Año Nuevo", "01/01/" + ANIO);
    }

    @Test
    void unAnioSinFestivosAvisaYResaltaGenerar() throws Exception {
        abrir(1077);
        enPantalla(() -> {
            this.<ComboBox<Integer>>campo("cmbAnioFestivos").setValue(ANIO + 1);
            return null;
        });
        assertThat(this.<HBox>campo("boxFaltanFestivos").isVisible()).isTrue();
        assertThat(this.<Label>campo("lblFaltanFestivos").getText())
                .isEqualTo("Faltan " + deLey(ANIO + 1).size() + " festivos de " + (ANIO + 1) + ".");
        assertThat(this.<Button>campo("btnGenerarFestivos").getStyleClass()).contains("toolbar-blue")
                .doesNotContain("toolbar-neutral");
        assertThat(this.<Button>campo("btnNuevoFestivo").getStyleClass()).doesNotContain("toolbar-blue");
        verify(festivos, never()).crear(any(), any());
    }

    @Test
    void siFaltaUnoLoDiceEnSingular() throws Exception {
        when(festivos.listarPorAnio(ANIO)).thenReturn(deLey(ANIO).subList(1, deLey(ANIO).size()));
        abrir(1077);
        assertThat(this.<Label>campo("lblFaltanFestivos").getText()).isEqualTo("Falta 1 festivo de " + ANIO + ".");
    }

    @Test
    void cuandoYFinDeSemanaLargo() {
        LocalDate hoy = LocalDate.of(2026, 12, 31);
        assertThat(GestionTurnosController.cuando(hoy.minusDays(1), hoy)).isEqualTo("Ya pasó");
        assertThat(GestionTurnosController.cuando(hoy, hoy)).isEqualTo("Hoy");
        assertThat(GestionTurnosController.cuando(hoy.plusDays(1), hoy)).isEqualTo("Mañana");
        assertThat(GestionTurnosController.cuando(hoy.plusDays(11), hoy)).isEqualTo("En 11 días");
        assertThat(GestionTurnosController.haceFinDeSemanaLargo(LocalDate.of(2027, 1, 11))).isTrue();
        assertThat(GestionTurnosController.haceFinDeSemanaLargo(LocalDate.of(2027, 1, 1))).isTrue();
        assertThat(GestionTurnosController.haceFinDeSemanaLargo(LocalDate.of(2027, 3, 25))).isFalse();
    }

    @Test
    void losTresPuntosAbrenElMenuSinBorrarNada() throws Exception {
        abrir(1077);
        assertThat(menuDe(1)).containsExactly("Editar", "Eliminar");
        assertThat(tabla().getSelectionModel().getSelectedIndex()).isEqualTo(1);
        verify(festivos, never()).eliminar(any());
    }

    @Test
    void nadaSeCortaEnUnaVentanaAngosta() throws Exception {
        abrir(1000);
        List<String> cortados = enPantalla(() -> tabla().lookupAll(".table-row-cell").stream()
                .flatMap(f -> f.lookupAll(".text").stream()).map(Text.class::cast).map(Text::getText)
                .filter(t -> t.endsWith("...") || t.endsWith("…")).toList());
        assertThat(cortados).isEmpty();
        double columnas = enPantalla(() -> tabla().getColumns().stream().mapToDouble(c -> c.getWidth()).sum());
        assertThat(columnas).as("todas las columnas caben").isLessThanOrEqualTo(tabla().getWidth());
    }

    private static List<Festivo> deLey(int anio) {
        return FestivosColombia.deAnio(anio).stream().map(c -> {
            Festivo f = new Festivo();
            f.setFecha(c.fecha());
            f.setNombre(c.nombre());
            return f;
        }).sorted(Comparator.comparing(Festivo::getFecha)).toList();
    }

    private void abrir(double ancho) throws Exception {
        controladores.clear();
        enPantalla(() -> {
            FXMLLoader f = new FXMLLoader(getClass().getResource("/fxml/gestion-turnos.fxml"));
            f.setControllerFactory(this::controlador);
            Parent raiz = f.load();
            Scene escena = new Scene(raiz, ancho, 590);
            escena.getStylesheets().add(getClass().getResource("/css/styles.css").toExternalForm());
            ventana = new Stage();
            ventana.setScene(escena);
            ventana.setOpacity(0);
            ventana.show();
            ((TabPane) escena.lookup(".tab-pane")).getSelectionModel().select(3);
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

    private TableView<Festivo> tabla() {
        return campo("tablaFestivos");
    }

    private TableRow<?> fila(int n) {
        return tabla().lookupAll(".table-row-cell").stream().map(TableRow.class::cast)
                .filter(f -> f.getIndex() == n).findFirst().orElseThrow();
    }

    private List<String> textos(int n) throws Exception {
        return enPantalla(() -> fila(n).lookupAll(".label").stream().filter(Label.class::isInstance)
                .map(l -> ((Label) l).getText()).toList());
    }

    private List<String> menuDe(int n) throws Exception {
        return enPantalla(() -> {
            ((Button) fila(n).lookup(".boton-puntos")).fire();
            ContextMenu menu = Window.getWindows().stream().filter(ContextMenu.class::isInstance)
                    .map(ContextMenu.class::cast).findFirst().orElseThrow();
            List<String> textos = menu.getItems().stream().map(MenuItem::getText).toList();
            menu.hide();
            return textos;
        });
    }

    private static <T> T enPantalla(Callable<T> accion) throws Exception {
        FutureTask<T> t = new FutureTask<>(accion);
        Platform.runLater(t);
        return t.get(20, TimeUnit.SECONDS);
    }
}
