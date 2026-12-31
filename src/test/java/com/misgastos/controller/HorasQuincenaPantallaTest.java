package com.misgastos.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.misgastos.model.Empleado;
import com.misgastos.model.Novedad;
import com.misgastos.service.HorasQuincenaService;
import com.misgastos.service.HorasQuincenaService.FilaHoras;
import com.misgastos.service.NovedadService;
import com.misgastos.service.ProgramacionService;
import java.lang.reflect.Field;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.TabPane;
import javafx.scene.layout.HBox;
import javafx.scene.text.Text;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.util.ReflectionTestUtils;

/** DEC-108: pestaña Horas por quincena de Nómina. Servicios simulados y horas inventadas. */
class HorasQuincenaPantallaTest {

    private static final YearMonth MES = YearMonth.now().minusMonths(2);
    private final Map<Class<?>, Object> servicios = new HashMap<>();
    private final Map<Class<?>, Object> controladores = new HashMap<>();
    private final HorasQuincenaService horas = servicio(HorasQuincenaService.class);
    private Stage ventana;

    @BeforeEach
    void preparar() {
        try {
            Platform.startup(() -> { });
        } catch (IllegalStateException e) {
            // JavaFX ya estaba encendido por otra prueba
        }
        Platform.setImplicitExit(false);
        when(horas.calcular(any(), any())).thenReturn(List.of(
                fila(1, "Ana Ejemplo", "MUJER", 25, 14, 0, 13, 3, 4, 3),
                fila(2, "Beto Muestra", "HOMBRE", 26, 5, 2, 14, 2, 3, 4),
                fila(3, "Carla Prueba", "MUJER", 20, 12, 2, 10, 3, 4, 2),
                fila(4, "Dora Ejemplo", null, 23, 12, 2, 13, 1, 2, 3)));
        Novedad incapacidad = new Novedad();
        incapacidad.setEmpleado(empleado(3, "Carla Prueba", "MUJER"));
        incapacidad.setTipo("INCAPACIDAD");
        incapacidad.setFechaDesde(MES.atDay(17));
        incapacidad.setFechaHasta(MES.atDay(19));
        when(servicio(NovedadService.class).listarEntre(any(), any())).thenReturn(List.of(incapacidad));
        when(servicio(ProgramacionService.class).doblesTurnoEntre(any(), any()))
                .thenReturn(Map.of(2L, List.of(MES.atDay(24)), 3L, List.of(MES.atDay(26))));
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
    void cadaFilaTraeLasMismasHorasDelPapel() throws Exception {
        abrir(1077);
        assertThat(valores(0)).containsExactly("Ana Ejemplo", "15", "28", "4", "3", "14", "0", "");
        assertThat(valores(1)).containsExactly("Beto Muestra", "15", "30", "3", "4", "5", "2",
                String.format("Doble turno 24/%02d", MES.getMonthValue()));
        assertThat(valores(2)).startsWith("Carla Prueba", "12", "22").last().asString()
                .contains("Incapacidad 3 días").contains("; Doble turno 26/");
        assertThat(textos(0)).contains("Ana Ejemplo", "13 turnos · 3 descansos");
        assertThat(textos(3)).contains("DE", "13 turnos · 1 descanso");
    }

    @Test
    void losTotalesQuedanDebajoDeSuColumna() throws Exception {
        abrir(1077);
        assertThat(List.of(texto("lblTotRN"), texto("lblTotHED"), texto("lblTotHEN"), texto("lblTotHDF"),
                texto("lblTotHFN"))).containsExactly("106 h", "13 h", "12 h", "43 h", "6 h");
        for (String clase : List.of("RN", "HED", "HEN", "HDF", "HFN")) {
            TableColumn<?, ?> columna = campo("col" + clase);
            Label total = campo("lblTot" + clase);
            double centroColumna = enPantalla(() -> centro(columna.getGraphic()));
            assertThat(enPantalla(() -> centro(total))).as(clase).isCloseTo(centroColumna, within(3.0));
        }
    }

    @Test
    void lasFlechasPasanDeQuincenaYCalculanUnaSolaVez() throws Exception {
        abrir(1077);
        clearInvocations(horas);
        pulsar("btnSiguiente");
        assertThat(this.<ComboBox<YearMonth>>campo("cmbMes").getValue()).isEqualTo(MES.plusMonths(1));
        assertThat(this.<ComboBox<String>>campo("cmbQuincena").getSelectionModel().getSelectedIndex()).isZero();
        verify(horas, times(1)).calcular(MES.plusMonths(1).atDay(1), MES.plusMonths(1).atDay(15));
        pulsar("btnAnterior");
        verify(horas, times(1)).calcular(MES.atDay(16), MES.atEndOfMonth());
        verify(horas, times(2)).calcular(any(), any());
        assertThat(texto("lblPeriodo")).startsWith("Segunda quincena de ");
    }

    @Test
    void lasFlechasSeApaganEnLosExtremos() throws Exception {
        abrir(1077);
        enPantalla(() -> {
            this.<ComboBox<YearMonth>>campo("cmbMes").getSelectionModel().selectFirst();
            this.<ComboBox<String>>campo("cmbQuincena").getSelectionModel().selectFirst();
            return null;
        });
        assertThat(this.<Button>campo("btnAnterior").isDisabled()).isTrue();
        enPantalla(() -> {
            this.<ComboBox<YearMonth>>campo("cmbMes").getSelectionModel().selectLast();
            this.<ComboBox<String>>campo("cmbQuincena").getSelectionModel().selectLast();
            return null;
        });
        assertThat(this.<Button>campo("btnSiguiente").isDisabled()).isTrue();
        assertThat(this.<Button>campo("btnAnterior").isDisabled()).isFalse();
    }

    @Test
    void losTresPuntosAbrenElMenuDelClicDerecho() throws Exception {
        abrir(1077);
        List<String> menu = enPantalla(() -> {
            ((Button) fila(1).lookup(".boton-puntos")).fire();
            ContextMenu abierto = Window.getWindows().stream().filter(ContextMenu.class::isInstance)
                    .map(ContextMenu.class::cast).findFirst().orElseThrow();
            List<String> textos = abierto.getItems().stream().map(MenuItem::getText).toList();
            abierto.hide();
            return textos;
        });
        assertThat(menu).contains("Ver horas día por día", "Exportar horas a PDF…");
        assertThat(textosBotones(1)).contains("Ver días");
    }

    @Test
    void alPulsarElTituloOrdenaPorNumero() throws Exception {
        abrir(1077);
        enPantalla(() -> {
            tabla().getSortOrder().setAll(List.of(this.<TableColumn<FilaHoras, String>>campo("colHDF")));
            return null;
        });
        assertThat(tabla().getItems()).extracting(FilaHoras::minHDF).containsExactly(300, 720, 720, 840);
    }

    @Test
    void siFallaElCalculoSeAvisaYNoQuedanTotales() throws Exception {
        when(horas.calcular(any(), any())).thenThrow(new IllegalStateException("falla de prueba"));
        abrir(1077);
        assertThat(this.<HBox>campo("barraTotales").isVisible()).isFalse();
        assertThat(this.<Label>campo("lblAviso").isVisible()).isTrue();
    }

    @Test
    void nadaSeCortaEnUnaVentanaAngosta() throws Exception {
        abrir(1000);
        List<String> cortados = enPantalla(() -> tabla().lookupAll(".text").stream().map(Text.class::cast)
                .map(Text::getText).filter(t -> t.endsWith("...") || t.endsWith("…")).toList());
        assertThat(cortados).isEmpty();
        List<String> apretadas = enPantalla(() -> tabla().lookupAll(".insignia").stream().map(Label.class::cast)
                .filter(l -> l.getHeight() < l.prefHeight(-1) - 0.5
                        || l.localToScene(0, l.getHeight()).getY() > filaDe(l).localToScene(0, filaDe(l).getHeight()).getY())
                .map(l -> l.getText() + " " + l.getHeight() + "/" + l.prefHeight(-1)).toList());
        assertThat(apretadas).isEmpty();
        double columnas = enPantalla(() -> tabla().getColumns().stream().mapToDouble(TableColumn::getWidth).sum());
        assertThat(columnas).as("todas las columnas caben").isLessThanOrEqualTo(tabla().getWidth());
    }

    @Test
    void colorDeCadaObservacion() {
        assertThat(HorasQuincenaController.claseObservacion("Doble turno 24/12")).isEqualTo("hq-doble");
        assertThat(HorasQuincenaController.claseObservacion("Vacaciones 2 días")).isEqualTo("hq-descuenta");
        assertThat(HorasQuincenaController.claseObservacion("Cambio de turno")).isEqualTo("hq-nota");
    }

    @Test
    void lasObservacionesLargasVanEnDosRenglones() {
        assertThat(HorasQuincenaController.enRenglones("Doble turno 24/12")).isEqualTo("Doble turno 24/12");
        assertThat(HorasQuincenaController.enRenglones("Incapacidad 3 días (17 al 19/12)"))
                .isEqualTo("Incapacidad\n3 días (17 al 19/12)");
    }

    /** Horas enteras: ordinarias de noche, dominical de día y de noche, turnos, descansos y extras. */
    private static FilaHoras fila(long id, String nombre, String avatar, int rn, int hdf, int hfn, int turnos,
            int descansos, int hed, int hen) {
        List<LocalDate> dias = new ArrayList<>();
        for (int i = 0; i < descansos; i++) {
            dias.add(MES.atDay(18 + i * 4));
        }
        return new FilaHoras(empleado(id, nombre, avatar), 2400, rn * 60, hdf * 60, hfn * 60, turnos, dias, hed * 60,
                hen * 60);
    }

    private static Empleado empleado(long id, String nombre, String avatar) {
        Empleado e = new Empleado();
        e.setId(id);
        e.setNombre(nombre);
        e.setAvatar(avatar);
        return e;
    }

    private void abrir(double ancho) throws Exception {
        enPantalla(() -> {
            FXMLLoader f = new FXMLLoader(getClass().getResource("/fxml/nomina.fxml"));
            f.setControllerFactory(this::controlador);
            Parent raiz = f.load();
            Scene escena = new Scene(raiz, ancho, 590);
            escena.getStylesheets().add(getClass().getResource("/css/styles.css").toExternalForm());
            ventana = new Stage();
            ventana.setScene(escena);
            ventana.setOpacity(0);
            ventana.show();
            raiz.applyCss();
            ((TabPane) raiz.lookup(".tab-pane")).getSelectionModel().select(1);
            this.<ComboBox<YearMonth>>campo("cmbMes").setValue(MES);
            this.<ComboBox<String>>campo("cmbQuincena").getSelectionModel().select(1);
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
        return (T) ReflectionTestUtils.getField(controladores.get(HorasQuincenaController.class), nombre);
    }

    private String texto(String etiqueta) {
        return this.<Label>campo(etiqueta).getText();
    }

    private void pulsar(String boton) throws Exception {
        enPantalla(() -> {
            this.<Button>campo(boton).fire();
            return null;
        });
    }

    private TableView<FilaHoras> tabla() {
        return campo("tablaHoras");
    }

    private List<String> valores(int n) throws Exception {
        return enPantalla(() -> tabla().getColumns().stream().limit(8).map(c -> (String) c.getCellData(n)).toList());
    }

    private TableRow<?> fila(int n) {
        return tabla().lookupAll(".table-row-cell").stream().map(TableRow.class::cast)
                .filter(f -> f.getIndex() == n).findFirst().orElseThrow();
    }

    private List<String> textos(int n) throws Exception {
        return enPantalla(() -> fila(n).lookupAll(".label").stream().filter(Label.class::isInstance)
                .map(l -> ((Label) l).getText()).toList());
    }

    private List<String> textosBotones(int n) throws Exception {
        return enPantalla(() -> fila(n).lookupAll(".button").stream().map(b -> ((Button) b).getText()).toList());
    }

    private static TableRow<?> filaDe(Node nodo) {
        Node actual = nodo;
        while (!(actual instanceof TableRow<?>)) {
            actual = actual.getParent();
        }
        return (TableRow<?>) actual;
    }

    private static double centro(Node nodo) {
        Bounds b = nodo.localToScene(nodo.getBoundsInLocal());
        return b.getCenterX();
    }

    private static <T> T enPantalla(Callable<T> accion) throws Exception {
        FutureTask<T> t = new FutureTask<>(accion);
        Platform.runLater(t);
        return t.get(20, TimeUnit.SECONDS);
    }
}
