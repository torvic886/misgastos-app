package com.misgastos.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.data.Offset.offset;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.misgastos.model.HorarioEspecial;
import com.misgastos.model.Turno;
import com.misgastos.service.HorarioEspecialService;
import com.misgastos.service.TurnoService;
import java.lang.reflect.Field;
import java.time.LocalTime;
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
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TabPane;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.text.Text;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.util.ReflectionTestUtils;

/** DEC-105: pestaña Horarios y «Así queda el día». Servicios simulados, datos inventados. */
class HorariosPantallaTest {

    private final Map<Class<?>, Object> servicios = new HashMap<>();
    private final Map<Class<?>, Object> controladores = new HashMap<>();
    private final TurnoService turnos = servicio(TurnoService.class);
    private final HorarioEspecialService especiales = servicio(HorarioEspecialService.class);
    private Stage ventana;

    @BeforeEach
    void preparar() {
        try {
            Platform.startup(() -> { });
        } catch (IllegalStateException e) {
            // JavaFX ya estaba encendido por otra prueba
        }
        Platform.setImplicitExit(false);
        Turno uno = turno(1, "Turno 1", "1", "08:30", "16:00", 2);
        uno.setRefuerzoRecaudo(true);
        when(turnos.listarTodos()).thenReturn(List.of(uno, turno(2, "Turno 2", "2", "16:00", "23:30", 2),
                turno(3, "Medio turno", "½", "15:00", "22:00", 1)));
        when(especiales.listarTodos()).thenReturn(List.of(especial(1, "SABADO", "08:30", "17:00"),
                especial(2, "SABADO", "17:00", "00:30"), especial(1, "DOMINGO_FESTIVO", "08:30", "15:30"),
                especial(2, "DOMINGO_FESTIVO", "15:30", "22:30")));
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
    void laTablaExplicaDuracionRecaudoYMismoHorario() throws Exception {
        abrir(1077);
        assertThat(textos(0)).contains("Turno 1", "Turno completo", "08:30 – 16:00", "7 h 30 min", "08:30 – 17:00",
                "8 h 30 min", "2 personas", "Día de recaudo: 3", "Activo");
        assertThat(textos(1)).contains("17:00 – 00:30", "7 h 30 min · al otro día")
                .noneMatch(t -> t.startsWith("Día de recaudo"));
        assertThat(textos(2)).contains("Medio turno", "15:00 – 22:00", "Mismo horario", "1 persona");
        assertThat(this.<Label>campo("lblTurResumen").getText()).isEqualTo("3 horarios activos");
    }

    @Test
    void elDibujoCambiaSegunElDia() throws Exception {
        abrir(1077);
        assertThat(barras()).containsExactly("08:30 – 16:00 · 2 personas", "16:00 – 23:30 · 2 personas",
                "15:00 – 22:00 · 1 persona · viernes y sábados");
        pulsar("btnDiaSabado");
        assertThat(barras()).startsWith("08:30 – 17:00 · 2 personas", "17:00 – 00:30 · 2 personas");
        pulsar("btnDiaDomingo");
        assertThat(barras()).startsWith("08:30 – 15:30 · 2 personas", "15:30 – 22:30 · 2 personas");
    }

    @Test
    void lasBarrasEmpiezanYDuranSegunSuHora() throws Exception {
        abrir(1077);
        pulsar("btnDiaSabado");
        enPantalla(() -> {
            List<Label> b = etiquetas();
            double hora = b.get(0).getWidth() / 8.5;
            assertThat(b.get(1).getWidth()).isCloseTo(hora * 7.5, offset(1.5));
            assertThat(b.get(1).getLayoutX() - b.get(0).getLayoutX())
                    .isCloseTo(hora * 8.5, offset(1.5));
            return null;
        });
    }

    @Test
    void unTurnoInactivoNoSaleEnElDibujo() throws Exception {
        Turno viejo = turno(4, "Turno viejo", "3", "06:00", "12:00", 1);
        viejo.setActivo(false);
        when(turnos.listarTodos()).thenReturn(List.of(turno(1, "Turno 1", "1", "08:30", "16:00", 2), viejo));
        abrir(1077);
        assertThat(barras()).containsExactly("08:30 – 16:00 · 2 personas");
        assertThat(textos(1)).contains("Turno viejo", "Inactivo");
        assertThat(this.<Label>campo("lblTurResumen").getText()).isEqualTo("1 horario activo · 1 inactivo");
        assertThat(menuDe(1)).containsExactly("Editar", "Reactivar", "Eliminar");
    }

    @Test
    void losTresPuntosMuestranElMenuYDesactivarUsaEseTurno() throws Exception {
        abrir(1077);
        assertThat(menuDe(1)).containsExactly("Editar", "Desactivar", "Eliminar");
        verify(turnos, never()).desactivar(any());
        enPantalla(() -> {
            fila(1).getContextMenu().getItems().get(1).fire();
            return null;
        });
        verify(turnos).desactivar(2L);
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
        assertThat(enPantalla(() -> tabla().lookupAll(".scroll-bar").stream().noneMatch(b -> b.isVisible()))).isTrue();
    }

    @Test
    void sinTurnosElDibujoLoDice() throws Exception {
        when(turnos.listarTodos()).thenReturn(List.of());
        abrir(1077);
        assertThat(barras()).isEmpty();
        assertThat(this.<Label>campo("lblTurResumen").getText()).isEqualTo("0 horarios activos");
    }

    private static Turno turno(long id, String nombre, String etiqueta, String inicio, String fin, int cupos) {
        Turno t = new Turno();
        t.setId(id);
        t.setNombre(nombre);
        t.setEtiqueta(etiqueta);
        t.setHoraInicio(LocalTime.parse(inicio));
        t.setHoraFin(LocalTime.parse(fin));
        t.setCupos(cupos);
        t.setOrden((int) id);
        return t;
    }

    private static HorarioEspecial especial(long turno, String tipo, String inicio, String fin) {
        HorarioEspecial h = new HorarioEspecial();
        h.setTurnoId(turno);
        h.setTipoDia(tipo);
        h.setHoraInicio(LocalTime.parse(inicio));
        h.setHoraFin(LocalTime.parse(fin));
        return h;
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
            ((TabPane) escena.lookup(".tab-pane")).getSelectionModel().select(2);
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

    private TableView<Turno> tabla() {
        return campo("tablaTurnos");
    }

    private TableRow<?> fila(int n) {
        return tabla().lookupAll(".table-row-cell").stream().map(TableRow.class::cast)
                .filter(f -> f.getIndex() == n).findFirst().orElseThrow();
    }

    private List<String> textos(int n) throws Exception {
        return enPantalla(() -> fila(n).lookupAll(".label").stream().filter(Label.class::isInstance)
                .map(l -> ((Label) l).getText()).toList());
    }

    private List<Label> etiquetas() {
        return this.<DiaTurnosVista>campo("vistaDia").lookupAll(".dia-barra").stream().map(Label.class::cast).toList();
    }

    private List<String> barras() throws Exception {
        return enPantalla(() -> etiquetas().stream().map(Label::getText).toList());
    }

    private void pulsar(String boton) throws Exception {
        enPantalla(() -> {
            this.<Button>campo(boton).fire();
            return null;
        });
        acomodar();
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
