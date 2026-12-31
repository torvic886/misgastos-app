package com.misgastos.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.misgastos.model.NotaCalendario;
import com.misgastos.model.Tarea;
import com.misgastos.service.CalendarioService;
import com.misgastos.service.CalendarioService.Evento;
import com.misgastos.service.CalendarioService.Pendientes;
import com.misgastos.service.CalendarioService.Tipo;
import com.misgastos.service.CategoriaService;
import com.misgastos.service.SesionActual;
import com.misgastos.service.TareaFijaService;
import com.misgastos.service.TareaService;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.prefs.Preferences;
import javafx.application.Platform;
import javafx.css.PseudoClass;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

/** DEC-103: domingos y festivos, «+» del día, tres puntos y días que faltan. Servicios simulados, datos inventados. */
class CalendarioPantallaTest {

    private static final Preferences PREFERENCIAS = Preferences.userNodeForPackage(CalendarioController.class);

    private final CalendarioService calendario = mock(CalendarioService.class);
    private final TareaService tareas = mock(TareaService.class);
    private final TareaFijaService fijas = mock(TareaFijaService.class);
    private final CategoriaService categorias = mock(CategoriaService.class);
    private final SesionActual sesion = mock(SesionActual.class);
    private final LocalDate hoy = LocalDate.now();
    private final LocalDate festivo = unLunesQueNoEsHoy();
    private String mostrarAntes;
    private String panelAntes;
    private CalendarioController controlador;
    private Stage ventana;

    @BeforeEach
    void preparar() {
        try {
            Platform.startup(() -> { });
        } catch (IllegalStateException e) {
            // JavaFX ya estaba encendido por otra prueba
        }
        Platform.setImplicitExit(false);
        mostrarAntes = PREFERENCIAS.get(CalendarioController.CLAVE_MOSTRAR, null);
        panelAntes = PREFERENCIAS.get(CalendarioController.CLAVE_PANEL, null);
        PREFERENCIAS.remove(CalendarioController.CLAVE_MOSTRAR);
        PREFERENCIAS.remove(CalendarioController.CLAVE_PANEL);
        Evento deHoy = new Evento(hoy, Tipo.TAREA, "Tarea de prueba", tarea(1L, hoy), null);
        Evento proxima = new Evento(hoy.plusDays(11), Tipo.TAREA, "Otra de prueba", tarea(2L, hoy.plusDays(11)), null);
        when(calendario.eventos(any(), any(), any(), anyBoolean(), any())).thenReturn(List.of(deHoy, nota(),
                new Evento(festivo, Tipo.FESTIVO, "Festivo de prueba", null, null)));
        when(calendario.pendientes(any())).thenReturn(new Pendientes(List.of(), List.of(deHoy), List.of(proxima)));
        when(calendario.puedeEditar(any())).thenReturn(true);
        when(tareas.puedeCerrar(any())).thenReturn(true);
        when(tareas.puedeEditar(any())).thenReturn(true);
    }

    @AfterEach
    void cerrar() throws Exception {
        enPantalla(() -> {
            if (ventana != null) {
                ventana.close();
            }
            return null;
        });
        devolver(CalendarioController.CLAVE_MOSTRAR, mostrarAntes);
        devolver(CalendarioController.CLAVE_PANEL, panelAntes);
    }

    @Test
    void domingosYFestivosSeMarcanYSiguenLaCasilla() throws Exception {
        abrir();
        assertThat(dia(domingo()).getStyleClass()).contains("cal-descanso");
        assertThat(dia(festivo).getStyleClass()).contains("cal-descanso");
        assertThat(dia(festivo.plusDays(1)).getStyleClass()).doesNotContain("cal-descanso");
        enPantalla(() -> {
            this.<CheckBox>campo("chkFestivos").setSelected(false);
            return null;
        });
        assertThat(dia(festivo).getStyleClass()).doesNotContain("cal-descanso");
        assertThat(dia(domingo()).getStyleClass()).contains("cal-descanso");
    }

    @Test
    void cadaDiaTieneSuMas() throws Exception {
        abrir();
        GridPane cuadricula = campo("cuadricula");
        assertThat(cuadricula.getChildren()).isNotEmpty()
                .allSatisfy(c -> assertThat(c.lookup(".cal-agregar-dia")).isInstanceOf(Button.class));
        Node celda = dia(festivo);
        Node mas = celda.lookup(".cal-agregar-dia");
        assertThat(mas.getOpacity()).isZero();
        enPantalla(() -> {
            celda.pseudoClassStateChanged(PseudoClass.getPseudoClass("hover"), true);
            celda.applyCss();
            return null;
        });
        assertThat(mas.getOpacity()).isEqualTo(1);
    }

    @Test
    void losTresPuntosAbrenElMenuDeSiempreSinCambiarDeDia() throws Exception {
        abrir();
        assertThat(menuDe("listaDia", 0)).containsExactly("Ya lo hice", "Editar tarea", "Borrar tarea");
        assertThat(menuDe("listaDia", 1)).containsExactly("Editar nota…", "Borrar nota");
        assertThat(menuDe("listaPendientes", 0)).containsExactly("Ya lo hice", "Editar tarea", "Borrar tarea");
        assertThat(this.<Label>campo("lblDia").getText()).endsWith("· hoy");
        verify(tareas, never()).borrar(anyLong());
        verify(calendario, never()).borrarNota(anyLong());
    }

    @Test
    void sinPermisoElMenuLoDice() throws Exception {
        when(tareas.puedeCerrar(any())).thenReturn(false);
        when(tareas.puedeEditar(any())).thenReturn(false);
        abrir();
        assertThat(menuDe("listaDia", 0)).singleElement().asString().startsWith("Solo quien la creó");
    }

    @Test
    void diceCuantosDiasFaltan() {
        assertThat(cuando(0)).isEqualTo("Hoy");
        assertThat(cuando(1)).isEqualTo("Mañana");
        assertThat(cuando(-1)).isEqualTo("Ayer");
        assertThat(cuando(11)).endsWith(" · en 11 días");
        assertThat(cuando(-2)).endsWith(" · hace 2 días");
    }

    private String cuando(int dias) {
        return CalendarioController.cuando(new Evento(hoy.plusDays(dias), Tipo.FIJA_FUTURA, "Prueba", null, null), hoy);
    }

    private Tarea tarea(Long id, LocalDate limite) {
        Tarea t = new Tarea();
        t.setId(id);
        t.setTitulo("Tarea " + id);
        t.setFechaLimite(limite);
        return t;
    }

    private Evento nota() {
        NotaCalendario n = new NotaCalendario();
        n.setId(1L);
        n.setTexto("Nota de prueba");
        n.setFecha(hoy);
        n.setRepeticion(NotaCalendario.Repeticion.UNA);
        n.setColor(NotaCalendario.Color.NARANJA);
        return new Evento(hoy, Tipo.NOTA, n.getTexto(), null, null, n);
    }

    private LocalDate unLunesQueNoEsHoy() {
        LocalDate d = hoy.withDayOfMonth(8);
        while (d.getDayOfWeek() != DayOfWeek.MONDAY || d.equals(hoy)) {
            d = d.plusDays(1);
        }
        return d;
    }

    private LocalDate domingo() {
        return festivo.minusDays(1);
    }

    private List<String> menuDe(String lista, int n) throws Exception {
        return enPantalla(() -> {
            List<Node> botones = new ArrayList<>(this.<VBox>campo(lista).lookupAll(".cal-puntos"));
            ((Button) botones.get(n)).fire();
            ContextMenu menu = Window.getWindows().stream().filter(ContextMenu.class::isInstance)
                    .map(ContextMenu.class::cast).findFirst().orElseThrow();
            List<String> textos = menu.getItems().stream().map(MenuItem::getText).toList();
            menu.hide();
            return textos;
        });
    }

    private Node dia(LocalDate d) throws Exception {
        LocalDate lunes = controlador.rango()[0];
        return enPantalla(() -> this.<GridPane>campo("cuadricula").getChildren()
                .get((int) (d.toEpochDay() - lunes.toEpochDay())));
    }

    private void abrir() throws Exception {
        controlador = new CalendarioController();
        TareasController lista = new TareasController();
        for (Object c : List.of(controlador, lista)) {
            ReflectionTestUtils.setField(c, "tareaService", tareas);
            ReflectionTestUtils.setField(c, "fijaService", fijas);
            ReflectionTestUtils.setField(c, "categoriaService", categorias);
            ReflectionTestUtils.setField(c, "sesion", sesion);
        }
        ReflectionTestUtils.setField(controlador, "calendarioService", calendario);
        enPantalla(() -> {
            FXMLLoader f = new FXMLLoader(getClass().getResource("/fxml/calendario.fxml"));
            f.setControllerFactory(tipo -> tipo == TareasController.class ? lista : controlador);
            Parent raiz = f.load();
            Scene escena = new Scene(raiz, 1250, 720);
            escena.getStylesheets().add(getClass().getResource("/css/styles.css").toExternalForm());
            ventana = new Stage();
            ventana.setScene(escena);
            ventana.setOpacity(0);
            ventana.show();
            raiz.applyCss();
            raiz.layout();
            return null;
        });
    }

    @SuppressWarnings("unchecked")
    private <T> T campo(String nombre) {
        return (T) ReflectionTestUtils.getField(controlador, nombre);
    }

    private static void devolver(String clave, String valor) {
        if (valor == null) {
            PREFERENCIAS.remove(clave);
        } else {
            PREFERENCIAS.put(clave, valor);
        }
    }

    private static <T> T enPantalla(Callable<T> accion) throws Exception {
        FutureTask<T> t = new FutureTask<>(accion);
        Platform.runLater(t);
        return t.get(20, TimeUnit.SECONDS);
    }
}
