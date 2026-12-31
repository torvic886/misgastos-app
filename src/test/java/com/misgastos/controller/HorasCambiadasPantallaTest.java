package com.misgastos.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.misgastos.model.Empleado;
import com.misgastos.service.EmpleadoService;
import com.misgastos.service.HorasCambiadasService;
import com.misgastos.service.HorasCambiadasService.HoraCambiada;
import java.lang.reflect.Field;
import java.time.LocalTime;
import java.time.YearMonth;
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
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.TabPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.scene.text.Text;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.util.ReflectionTestUtils;

/** DEC-110: pestaña Horas cambiadas de Nómina. Servicios simulados y datos inventados. */
class HorasCambiadasPantallaTest {

    private static final YearMonth MES = YearMonth.now().minusMonths(2);
    private final Map<Class<?>, Object> servicios = new HashMap<>();
    private final Map<Class<?>, Object> controladores = new HashMap<>();
    private final HorasCambiadasService cambios = servicio(HorasCambiadasService.class);
    private final List<HoraCambiada> datos = List.of(
            fila("Ana Ejemplo", 25, "08:30", "15:30", "08:30", "16:00", 30, null, null),
            fila("Beto Muestra", 24, "08:30", "16:00", "08:30", "23:30", 450, "admin", "Doble turno"),
            fila("Beto Muestra", 30, "08:30", "16:00", "08:30", "23:30", 450, "admin", "Doble turno"),
            fila("Carla Prueba", 19, "16:00", "23:30", "17:00", "23:30", -60, "admin", ""),
            fila("Dora Ejemplo", 21, "16:00", "23:30", "16:00", "00:00", 30, "admin", "Cerró tarde por recaudo"));
    private Stage ventana;

    @BeforeEach
    void preparar() {
        try {
            Platform.startup(() -> { });
        } catch (IllegalStateException e) {
            // JavaFX ya estaba encendido por otra prueba
        }
        Platform.setImplicitExit(false);
        when(cambios.calcular(any(), anyInt())).thenReturn(datos);
        when(servicio(EmpleadoService.class).listarTodos()).thenReturn(List.of(empleado("Ana Ejemplo", "MUJER"),
                empleado("Beto Muestra", "HOMBRE"), empleado("Carla Prueba", "MUJER"), empleado("Dora Ejemplo", null)));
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
    void conservaLasOchoColumnasYSusTextos() throws Exception {
        abrir(1077);
        List<String> titulos = enPantalla(() -> tabla().getColumns().stream().map(TableColumn::getText).toList());
        assertThat(titulos).containsExactly("Persona", "Día", "Turno", "Horario del turno", "Horas guardadas",
                "Diferencia", "Cambiado por", "Motivo");
        List<String> carla = enPantalla(() -> tabla().getColumns().stream().map(c -> (String) c.getCellData(3)).toList());
        assertThat(carla).contains("Carla Prueba", "Turno 2", "16:00 – 23:30", "17:00 – 23:30", "−1 h", "—");
    }

    @Test
    void elResumenSumaPorSeparadoLoDeMasYLoDeMenos() throws Exception {
        abrir(1077);
        assertThat(List.of(texto("lblDias"), texto("lblMas"), texto("lblMenos"), texto("lblSinMotivo")))
                .containsExactly("5 días · 4 personas", "+16 h", "−1 h", "2");
        assertThat(this.<VBox>campo("tarjetaMenos").getStyleClass()).contains("cam-tarjeta-menos");
    }

    @Test
    void distingueSinRegistroDeFaltaElMotivo() throws Exception {
        abrir(1077);
        assertThat(textos(0)).contains("Sin registro", "—").doesNotContain("Falta el motivo");
        assertThat(textos(3)).contains("admin", "Falta el motivo").doesNotContain("Sin registro");
        assertThat(textos(4)).contains("DE");
        String motivo = enPantalla(() -> ((Text) fila(4).lookup(".cam-motivo")).getText());
        assertThat(motivo).isEqualTo("Cerró tarde por recaudo");
    }

    @Test
    void enNegritaSoloLaHoraQueCambio() throws Exception {
        abrir(1077);
        assertThat(distintas(0)).containsExactly("16:00");
        assertThat(distintas(3)).containsExactly("17:00");
    }

    @Test
    void ordenaPorDiaYPorTiempo() throws Exception {
        abrir(1077);
        ordenar("colDiferencia");
        assertThat(tabla().getItems()).extracting(HoraCambiada::diferenciaMin).containsExactly(-60, 30, 30, 450, 450);
        ordenar("colFecha");
        assertThat(tabla().getItems()).extracting(HoraCambiada::fecha).isSorted();
        for (int minutos : new int[] { 0, 30, -60, 450, -95 }) {
            assertThat(HorasCambiadasController.minutos(HorasCambiadasController.diferencia(minutos))).isEqualTo(minutos);
        }
    }

    @Test
    void lasFlechasCalculanUnaSolaVezYSeApaganEnElExtremo() throws Exception {
        abrir(1077);
        clearInvocations(cambios);
        pulsar("btnSiguiente");
        verify(cambios, times(1)).calcular(MES.plusMonths(1), 1);
        pulsar("btnAnterior");
        verify(cambios, times(1)).calcular(MES, 2);
        verify(cambios, times(2)).calcular(any(), anyInt());
        elegir(0, 0);
        assertThat(this.<Button>campo("btnAnterior").isDisabled()).isTrue();
        elegir(this.<ComboBox<YearMonth>>campo("cmbMes").getItems().size() - 1, 1);
        assertThat(this.<Button>campo("btnSiguiente").isDisabled()).isTrue();
    }

    @Test
    void sinCambiosOConErrorNoQuedaResumen() throws Exception {
        when(cambios.calcular(any(), anyInt())).thenReturn(List.of());
        abrir(1077);
        assertThat(this.<HBox>campo("cajaResumen").isVisible()).isFalse();
        assertThat(this.<Label>campo("lblAviso").isVisible()).isFalse();
        when(cambios.calcular(any(), anyInt())).thenThrow(new IllegalStateException("falla de prueba"));
        pulsar("btnAnterior");
        assertThat(this.<HBox>campo("cajaResumen").isVisible()).isFalse();
        assertThat(texto("lblAviso")).contains("No se pudo calcular el reporte");
    }

    @Test
    void nadaSeCortaEnUnaVentanaAngosta() throws Exception {
        abrir(1000);
        List<String> cortados = enPantalla(() -> tabla().lookupAll(".text").stream().filter(Text.class::isInstance)
                .map(n -> ((Text) n).getText()).filter(x -> x.endsWith("...") || x.endsWith("…")).toList());
        assertThat(cortados).isEmpty();
        boolean cabe = enPantalla(() -> tabla().lookupAll(".cam-motivo").stream()
                .allMatch(n -> n.getLayoutBounds().getHeight() <= n.getParent().getLayoutBounds().getHeight()));
        assertThat(cabe).as("el motivo largo cabe en su fila").isTrue();
        double columnas = enPantalla(() -> tabla().getColumns().stream().mapToDouble(TableColumn::getWidth).sum());
        assertThat(columnas).as("todas las columnas caben").isLessThanOrEqualTo(tabla().getWidth());
    }

    private static HoraCambiada fila(String persona, int dia, String inicio, String fin, String entrada, String salida,
            int diferencia, String usuario, String motivo) {
        return new HoraCambiada(MES.atDay(dia), persona, "08:30".equals(inicio) ? "Turno 1" : "Turno 2",
                LocalTime.parse(inicio), LocalTime.parse(fin), LocalTime.parse(entrada), LocalTime.parse(salida), diferencia,
                usuario, usuario == null ? null : MES.atDay(dia).atTime(10, 48), motivo);
    }

    private static Empleado empleado(String nombre, String avatar) {
        Empleado e = new Empleado();
        e.setNombre(nombre);
        e.setAvatar(avatar);
        return e;
    }

    private List<String> distintas(int n) throws Exception {
        return enPantalla(() -> fila(n).lookupAll(".cam-distinta").stream().map(l -> ((Label) l).getText()).toList());
    }

    private void ordenar(String columna) throws Exception {
        enPantalla(() -> {
            tabla().getSortOrder().setAll(List.of(this.<TableColumn<HoraCambiada, String>>campo(columna)));
            return null;
        });
    }

    private void elegir(int mes, int quincena) throws Exception {
        enPantalla(() -> {
            this.<ComboBox<YearMonth>>campo("cmbMes").getSelectionModel().select(mes);
            this.<ComboBox<String>>campo("cmbQuincena").getSelectionModel().select(quincena);
            return null;
        });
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
            ((TabPane) raiz.lookup(".tab-pane")).getSelectionModel().select(3);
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
        return (T) ReflectionTestUtils.getField(controladores.get(HorasCambiadasController.class), nombre);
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

    private TableView<HoraCambiada> tabla() {
        return campo("tabla");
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
