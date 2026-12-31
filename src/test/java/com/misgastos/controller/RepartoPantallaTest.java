package com.misgastos.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.misgastos.model.Empleado;
import com.misgastos.model.Turno;
import com.misgastos.service.ProgramacionService;
import com.misgastos.service.RepartoTurnosService;
import com.misgastos.service.RepartoTurnosService.FilaReparto;
import com.misgastos.service.TurnoService;
import java.lang.reflect.Field;
import java.time.LocalDate;
import java.time.LocalTime;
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
import javafx.scene.control.Label;
import javafx.scene.control.TabPane;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.scene.text.Text;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.util.ReflectionTestUtils;

/** DEC-111: pestaña Reparto de Turnos. Servicios simulados, datos inventados. */
class RepartoPantallaTest {

    private final Map<Class<?>, Object> servicios = new HashMap<>();
    private final Map<Class<?>, Object> controladores = new HashMap<>();
    private final TurnoService turnos = servicio(TurnoService.class);
    private final RepartoTurnosService reparto = servicio(RepartoTurnosService.class);
    private static final LocalDate FIN = ProgramacionService.lunesDe(LocalDate.now()).plusDays(6);
    private Stage ventana;

    @BeforeEach
    void preparar() {
        try {
            Platform.startup(() -> { });
        } catch (IllegalStateException e) {
            // JavaFX ya estaba encendido por otra prueba
        }
        Platform.setImplicitExit(false);
        when(turnos.listarTodos()).thenReturn(List.of(turno(1, "Turno 1"), turno(2, "Turno 2"), turno(3, "Medio turno")));
        when(reparto.calcular(any(), any())).thenReturn(List.of(
                fila(1, "Ana Ejemplo", "MUJER", true, 19, 23, 4, 7, 1, 1, 20250, 5),
                fila(2, "Beto Muestra", "HOMBRE", false, 24, 15, 5, 6, 1, 3, 19710, 4),
                fila(3, "Katherine Ejemplo Prueba", "MUJER", false, 20, 24, 0, 5, 2, 2, 19800, 3),
                fila(4, "Dora Ejemplo", null, true, 22, 21, 2, 6, 1, 2, 20130, 1),
                fila(5, "Elio Muestra", "HOMBRE", false, 18, 20, 4, 5, 2, 2, 19920, 0)));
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
    void lasColumnasSiguenIgualYConSusValores() throws Exception {
        abrir(1077);
        List<String> titulos = enPantalla(() -> tabla().getColumns().stream().skip(1)
                .map(c -> String.join(" ", ((VBox) c.getGraphic()).getChildren().stream().map(l -> ((Label) l).getText()).toList()))
                .toList());
        assertThat(titulos).containsExactly("Turno 1 veces", "Turno 2 veces", "Medio turno veces", "Domingos trabajados",
                "Domingos libres", "Festivos trabajados", "Horas programadas", "Último domingo libre");
        assertThat(textos(0)).contains("Encargada", "19", "23", "4", "7", "1", "337 h 30 min",
                "hace 5 semanas");
        assertThat(textos(3)).contains("DE", "hace 1 semana");
        assertThat(textos(4)).contains("Rotativo", "esta semana");
    }

    @Test
    void lasTarjetasDicenQuienEsperaYQueTanParejoVa() throws Exception {
        abrir(1077);
        assertThat(texto("lblDestacado")).isEqualTo("Ana Ejemplo");
        assertThat(texto("lblDestacadoDetalle")).endsWith(", hace 5 semanas");
        assertThat(this.<VBox>campo("tarjetaDomingo").getStyleClass()).contains("cam-tarjeta-aviso");
        assertThat(List.of(texto("lblDomingos"), texto("lblDomingosDetalle"), texto("lblHoras"), texto("lblHorasDetalle")))
                .containsExactly("Entre 5 y 7", "diferencia de 2", "Entre 328 h 30 min y 337 h 30 min", "diferencia de 9 h");
    }

    @Test
    void naranjaSoloConMasDeCuatroSemanasONinguno() {
        assertThat(RepartoTurnosController.atrasado(FIN.minusWeeks(5), FIN)).isTrue();
        assertThat(RepartoTurnosController.atrasado(FIN.minusWeeks(4), FIN)).isFalse();
        assertThat(RepartoTurnosController.atrasado(null, FIN)).isTrue();
        assertThat(RepartoTurnosController.hace(null, FIN)).isEqualTo("en el último año");
    }

    @Test
    void resaltaElMayorDeCadaColumnaSalvoQueSeanIguales() throws Exception {
        abrir(1077);
        assertThat(mayores(1)).containsExactly("24", "5", "3");
        when(reparto.calcular(any(), any())).thenReturn(List.of(
                fila(1, "Ana Ejemplo", "MUJER", true, 9, 9, 0, 3, 1, 1, 9000, 2),
                fila(2, "Beto Muestra", "HOMBRE", false, 9, 9, 0, 3, 1, 1, 9000, 2)));
        abrir(1077);
        assertThat(mayores(0)).isEmpty();
        assertThat(texto("lblDomingos")).isEqualTo("3");
        assertThat(texto("lblHorasDetalle")).isEqualTo("igual para todos");
    }

    @Test
    void elPromedioQuedaDebajoDeSuColumna() throws Exception {
        abrir(1077);
        List<Label> promedios = enPantalla(() -> this.<HBox>campo("barraPromedio").getChildren().stream()
                .map(Label.class::cast).toList());
        assertThat(promedios).extracting(Label::getText).containsExactly("Promedio por persona", "20,6", "20,6", "3",
                "5,8", "1,4", "2", "332 h 42 min");
        for (int i = 1; i < promedios.size(); i++) {
            int n = i;
            double columna = enPantalla(() -> centro(tabla().getColumns().get(n).getGraphic()));
            assertThat(enPantalla(() -> centro(promedios.get(n)))).as("columna " + i).isCloseTo(columna, within(3.0));
        }
    }

    @Test
    void ordenaPorNumeroYPorTiempo() throws Exception {
        abrir(1077);
        ordenar(3);
        assertThat(tabla().getItems()).extracting(f -> f.turnos(3L)).containsExactly(0, 2, 4, 4, 5);
        ordenar(7);
        assertThat(tabla().getItems()).extracting(FilaReparto::minutos).isSorted();
        for (int minutos : new int[] { 0, 60, 450, 20250 }) {
            assertThat(RepartoTurnosController.minutos(RepartoTurnosController.horas(minutos))).isEqualTo(minutos);
        }
    }

    @Test
    void sinDatosOConErrorNoQuedanTarjetasNiPromedio() throws Exception {
        when(reparto.calcular(any(), any())).thenReturn(List.of());
        abrir(1077);
        assertThat(this.<HBox>campo("cajaResumen").isVisible()).isFalse();
        assertThat(this.<Label>campo("lblAviso").isVisible()).isFalse();
        when(reparto.calcular(any(), any())).thenThrow(new IllegalStateException("falla de prueba"));
        abrir(1077);
        assertThat(this.<HBox>campo("barraPromedio").isVisible()).isFalse();
        assertThat(texto("lblAviso")).contains("No se pudo calcular el reparto");
    }

    @Test
    void nadaSeCortaEnUnaVentanaAngosta() throws Exception {
        abrir(1000);
        List<String> cortados = enPantalla(() -> List.of((Node) tabla(), this.<Node>campo("cajaResumen"),
                this.<Node>campo("barraPromedio")).stream().flatMap(n -> n.lookupAll(".text").stream())
                .filter(Text.class::isInstance).map(n -> ((Text) n).getText())
                .filter(x -> x.endsWith("...") || x.endsWith("…")).toList());
        assertThat(cortados).isEmpty();
        boolean caben = enPantalla(() -> tabla().lookupAll(".rep-nombre").stream().allMatch(n -> n.getParent().getParent()
                .getLayoutBounds().getHeight() <= n.getParent().getParent().getParent().getLayoutBounds().getHeight()));
        assertThat(caben).as("el nombre largo cabe en su fila").isTrue();
        double columnas = enPantalla(() -> tabla().getColumns().stream().mapToDouble(TableColumn::getWidth).sum());
        assertThat(columnas).as("todas las columnas caben").isLessThanOrEqualTo(tabla().getWidth());
    }

    private static FilaReparto fila(long id, String nombre, String avatar, boolean encargada, int t1, int t2, int medio,
            int domingos, int libres, int festivos, int minutos, int semanas) {
        Empleado e = new Empleado();
        e.setId(id);
        e.setNombre(nombre);
        e.setAvatar(avatar);
        e.setEsEncargada(encargada);
        return new FilaReparto(e, Map.of(1L, t1, 2L, t2, 3L, medio), domingos, libres, festivos, minutos,
                FIN.minusWeeks(semanas));
    }

    private static Turno turno(long id, String nombre) {
        Turno t = new Turno();
        t.setId(id);
        t.setNombre(nombre);
        t.setOrden((int) id);
        t.setEtiqueta(String.valueOf(id));
        t.setHoraInicio(LocalTime.of(8, 30));
        t.setHoraFin(LocalTime.of(16, 0));
        t.setCupos(2);
        return t;
    }

    private String texto(String etiqueta) {
        return this.<Label>campo(etiqueta).getText();
    }

    private List<String> mayores(int n) throws Exception {
        return enPantalla(() -> fila(n).lookupAll(".rep-mayor").stream().map(l -> ((Label) l).getText()).toList());
    }

    private void ordenar(int columna) throws Exception {
        enPantalla(() -> {
            tabla().getSortOrder().setAll(List.of(tabla().getColumns().get(columna)));
            return null;
        });
    }

    private static double centro(Node nodo) {
        return nodo.localToScene(nodo.getBoundsInLocal()).getCenterX();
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
            ((TabPane) escena.lookup(".tab-pane")).getSelectionModel().select(4);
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
        return (T) ReflectionTestUtils.getField(controladores.get(RepartoTurnosController.class), nombre);
    }

    private TableView<FilaReparto> tabla() {
        return campo("tablaReparto");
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
