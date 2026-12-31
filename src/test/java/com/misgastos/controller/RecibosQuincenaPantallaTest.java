package com.misgastos.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.misgastos.model.Empleado;
import com.misgastos.service.CalculadoraRecibo;
import com.misgastos.service.CalculadoraRecibo.Entrada;
import com.misgastos.service.ReciboService;
import com.misgastos.service.ReciboService.Recibo;
import java.lang.reflect.Field;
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

/** DEC-109: pestaña Recibos de Nómina. Servicios simulados y valores inventados. */
class RecibosQuincenaPantallaTest {

    private static final YearMonth MES = YearMonth.now().minusMonths(2);
    private static final List<String> COLUMNAS =
            List.of("Salario", "Auxilio", "IncapVac", "Extras", "Devengado", "Salud", "Pension", "Neto");
    private final Map<Class<?>, Object> servicios = new HashMap<>();
    private final Map<Class<?>, Object> controladores = new HashMap<>();
    private final ReciboService recibos = servicio(ReciboService.class);
    private final List<Recibo> datos = List.of(recibo(1, "Ana Ejemplo", "MUJER", 15, 1_800_000L, 840),
            recibo(2, "Beto Muestra", "HOMBRE", 15, 1_800_000L, 300), recibo(3, "Carla Prueba", "MUJER", 12, 1_800_000L, 720),
            recibo(4, "Dora Ejemplo", null, 15, 6_900_000L, 720), recibo(5, "Elio Muestra", "HOMBRE", 15, 1_800_000L, 0));
    private Stage ventana;

    @BeforeEach
    void preparar() {
        try {
            Platform.startup(() -> { });
        } catch (IllegalStateException e) {
            // JavaFX ya estaba encendido por otra prueba
        }
        Platform.setImplicitExit(false);
        when(recibos.calcular(any(), anyInt())).thenReturn(datos);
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
    void cadaFilaMuestraLosValoresDelRecibo() throws Exception {
        abrir(1077);
        for (int i = 0; i < datos.size(); i++) {
            CalculadoraRecibo.Resultado r = datos.get(i).resultado();
            int fila = i;
            List<Long> valores = enPantalla(() -> COLUMNAS.stream()
                    .map(c -> numero((String) this.<TableColumn<Recibo, String>>campo("col" + c).getCellData(fila))).toList());
            assertThat(valores).containsExactly(r.salario(), r.auxilioTransporte(), r.incapacidad() + r.vacaciones(),
                    r.horasExtraDiurnas() + r.horasExtraNocturnas() + r.recargoNocturno() + r.recargoDominicalDiurno()
                            + r.recargoDominicalNocturno(),
                    r.totalDevengado(), r.salud(), r.pension(), r.neto());
        }
        assertThat(textos(0)).contains("Ana Ejemplo", "15 días");
        boolean rojo = enPantalla(() -> fila(2).lookup(".rec-menos") != null && fila(1).lookup(".rec-menos") == null);
        assertThat(rojo).isTrue();
    }

    @Test
    void losTotalesSumanYQuedanDebajoDeSuColumna() throws Exception {
        abrir(1077);
        long devengado = datos.stream().mapToLong(r -> r.resultado().totalDevengado()).sum();
        long deducciones = datos.stream().mapToLong(r -> r.resultado().totalDeducciones()).sum();
        assertThat(numero(texto("lblDevengado"))).isEqualTo(devengado);
        assertThat(numero(texto("lblDeducciones"))).isEqualTo(deducciones);
        assertThat(numero(texto("lblNeto"))).isEqualTo(devengado - deducciones);
        assertThat(texto("lblFechas")).endsWith("5 personas");
        for (String nombre : COLUMNAS) {
            TableColumn<Recibo, String> columna = campo("col" + nombre);
            Label total = campo("lblTot" + nombre);
            long suma = enPantalla(() -> tabla().getItems().stream().mapToLong(r -> numero(columna.getCellData(r))).sum());
            assertThat(numero(total.getText())).as(nombre).isEqualTo(suma);
            double borde = enPantalla(() -> derecha(columna.getGraphic()));
            assertThat(enPantalla(() -> derecha(total) - 8)).as(nombre).isCloseTo(borde, within(3.0));
        }
    }

    @Test
    void lasFlechasPasanDeQuincenaYCalculanUnaSolaVez() throws Exception {
        abrir(1077);
        clearInvocations(recibos);
        pulsar("btnSiguiente");
        verify(recibos, times(1)).calcular(MES.plusMonths(1), 1);
        pulsar("btnAnterior");
        verify(recibos, times(1)).calcular(MES, 2);
        verify(recibos, times(2)).calcular(any(), anyInt());
        assertThat(texto("lblPeriodo")).startsWith("Segunda quincena de ");
    }

    @Test
    void lasFlechasSeApaganEnLosExtremos() throws Exception {
        abrir(1077);
        elegir(0, 0);
        assertThat(this.<Button>campo("btnAnterior").isDisabled()).isTrue();
        elegir(this.<ComboBox<YearMonth>>campo("cmbMes").getItems().size() - 1, 1);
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
        assertThat(menu).contains("Ver recibo", "Ver horas día por día", "Exportar el recibo de esta persona…");
        assertThat(textosBotones(1)).contains("Ver recibo");
        assertThat(tabla().getSelectionModel().getSelectedItem()).isSameAs(datos.get(1));
    }

    @Test
    void alPulsarElTituloOrdenaPorValor() throws Exception {
        abrir(1077);
        enPantalla(() -> {
            tabla().getSortOrder().setAll(List.of(this.<TableColumn<Recibo, String>>campo("colNeto")));
            return null;
        });
        assertThat(tabla().getItems()).extracting(r -> r.resultado().neto()).isSorted();
    }

    @Test
    void siFaltaUnParametroSeAvisaYNoQuedanTotales() throws Exception {
        when(recibos.calcular(any(), anyInt())).thenThrow(new IllegalStateException("falla de prueba"));
        abrir(1077);
        assertThat(this.<HBox>campo("barraTotales").isVisible()).isFalse();
        assertThat(this.<HBox>campo("cajaResumen").isVisible()).isFalse();
        assertThat(this.<Label>campo("lblAviso").isVisible()).isTrue();
    }

    @Test
    void ningunValorSeCortaEnUnaVentanaAngosta() throws Exception {
        abrir(1000);
        List<String> cortados = enPantalla(() -> List.of(tabla(), this.<HBox>campo("barraTotales")).stream()
                .flatMap(n -> n.lookupAll(".text").stream()).filter(Text.class::isInstance).map(n -> ((Text) n).getText())
                .filter(t -> t.endsWith("...") || t.endsWith("…")).toList());
        assertThat(cortados).isEmpty();
        double columnas = enPantalla(() -> tabla().getColumns().stream().mapToDouble(TableColumn::getWidth).sum());
        assertThat(columnas).as("todas las columnas caben").isLessThanOrEqualTo(tabla().getWidth());
    }

    private static Recibo recibo(long id, String nombre, String avatar, int dias, long salario, int minHDF) {
        Empleado e = new Empleado();
        e.setId(id);
        e.setNombre(nombre);
        e.setAvatar(avatar);
        Entrada en = new Entrada(salario, dias, 240_000L, 210, 180, 240, 1800, minHDF, 120, 35, 125, 175, 75, 4, 4, 0, 0);
        return new Recibo(e, dias, en, CalculadoraRecibo.calcular(en));
    }

    private static long numero(String pesos) {
        return Long.parseLong(pesos.replaceAll("[^0-9-]", ""));
    }

    private void elegir(int mes, int quincena) throws Exception {
        enPantalla(() -> {
            this.<ComboBox<YearMonth>>campo("cmbMes").getSelectionModel().select(mes);
            this.<ComboBox<String>>campo("cmbQuincena").getSelectionModel().select(quincena);
            return null;
        });
    }

    private static double derecha(Node nodo) {
        return nodo.localToScene(nodo.getBoundsInLocal()).getMaxX();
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
            ((TabPane) raiz.lookup(".tab-pane")).getSelectionModel().select(2);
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
        return (T) ReflectionTestUtils.getField(controladores.get(RecibosQuincenaController.class), nombre);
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

    private TableView<Recibo> tabla() {
        return campo("tablaRecibos");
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

    private static <T> T enPantalla(Callable<T> accion) throws Exception {
        FutureTask<T> t = new FutureTask<>(accion);
        Platform.runLater(t);
        return t.get(20, TimeUnit.SECONDS);
    }
}
