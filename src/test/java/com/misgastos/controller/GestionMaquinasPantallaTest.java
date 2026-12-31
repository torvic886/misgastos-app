package com.misgastos.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.misgastos.model.Lectura;
import com.misgastos.model.ClaveLiquidacion;
import com.misgastos.model.Maquina;
import com.misgastos.model.ParametroLiquidacion;
import com.misgastos.model.Ventana;
import com.misgastos.service.ControlPermisos;
import com.misgastos.service.FueraServicioService;
import com.misgastos.service.LecturaService;
import com.misgastos.service.MaquinaService;
import com.misgastos.service.ParametroLiquidacionService;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.stream.LongStream;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TabPane;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

/** DEC-102: botones, casillas, tres puntos, buscador y «Fuera» en Máquinas. Servicios simulados, datos inventados. */
class GestionMaquinasPantallaTest {

    private final MaquinaService maquinas = mock(MaquinaService.class);
    private final LecturaService lecturas = mock(LecturaService.class);
    private final FueraServicioService fuera = mock(FueraServicioService.class);
    private final ControlPermisos permisos = mock(ControlPermisos.class);
    private final ParametroLiquidacionService valores = mock(ParametroLiquidacionService.class);
    private GestionMaquinasController controlador;
    private Stage ventana;

    @BeforeEach
    void preparar() {
        try {
            Platform.startup(() -> { });
        } catch (IllegalStateException e) {
            // JavaFX ya estaba encendido por otra prueba
        }
        Platform.setImplicitExit(false);
        when(maquinas.listarActivas()).thenReturn(LongStream.rangeClosed(1, 14).mapToObj(i -> maquina(i, true)).toList());
        when(maquinas.listarBajas()).thenReturn(List.of(maquina(21, false), maquina(22, false)));
        when(lecturas.ultimaLectura(anyLong())).thenAnswer(i -> lectura(i.getArgument(0)));
        when(fuera.diasFuera(any(), any(), any())).thenReturn(Map.of(5L, 1));
        when(permisos.puedeAdministrar(Ventana.MAQUINAS)).thenReturn(true);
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
    void losBotonesSeEnciendenSegunLoElegido() throws Exception {
        abrir();
        assertThat(apagados("btnEditar", "btnFueraServicio", "btnDarDeBaja")).containsOnly(true);
        casilla("tablaActivas", 0);
        assertThat(apagados("btnEditar", "btnFueraServicio", "btnDarDeBaja")).containsOnly(false);
        casilla("tablaActivas", 2);
        assertThat(apagados("btnEditar", "btnFueraServicio")).containsOnly(true);
        assertThat(apagados("btnDarDeBaja")).containsOnly(false);
        assertThat(texto("lblResumenActivas")).isEqualTo("14 de 14 máquina(s)  ·  2 elegida(s)");
        enPantalla(() -> {
            this.<TabPane>campo("tabPane").getSelectionModel().select(1);
            return null;
        });
        assertThat(apagados("btnReactivar", "btnEliminar")).containsOnly(true);
        casilla("tablaBajas", 0);
        assertThat(apagados("btnReactivar", "btnEliminar")).containsOnly(false);
    }

    @Test
    void alBuscarSeQuitaLoElegidoYLasDosPestanasComparten() throws Exception {
        abrir();
        casilla("tablaActivas", 0);
        enPantalla(() -> {
            this.<TextField>campo("txtBuscar").setText("serie1005");
            return null;
        });
        TableView<Maquina> tabla = campo("tablaActivas");
        assertThat(tabla.getItems()).extracting(Maquina::getCodigo).containsExactly(1005L);
        assertThat(tabla.getSelectionModel().getSelectedItems()).isEmpty();
        assertThat(apagados("btnDarDeBaja")).containsOnly(true);
        assertThat(this.<TextField>campo("txtBuscarBajas").getText()).isEqualTo("serie1005");
        assertThat(texto("lblResumenActivas")).isEqualTo("1 de 14 máquina(s)");
    }

    @Test
    void lasQueEstanFueraHoyLlevanEtiqueta() throws Exception {
        abrir();
        assertThat(texto("lblFueraHoy")).isEqualTo("1 fuera de servicio hoy");
        assertThat(enPantalla(() -> fila("tablaActivas", 4).lookup(".maq-fuera"))).isNotNull();
        assertThat(enPantalla(() -> fila("tablaActivas", 3).lookup(".maq-fuera"))).isNull();
    }

    @Test
    void siFallaLaConsultaDeFueraLaListaSeVeIgual() throws Exception {
        when(fuera.diasFuera(any(), any(), any())).thenThrow(new IllegalStateException("prueba"));
        abrir();
        assertThat(this.<TableView<Maquina>>campo("tablaActivas").getItems()).hasSize(14);
        assertThat(texto("lblFueraHoy")).isEmpty();
    }

    /** Con otras máquinas marcadas, el menú de una fila sin marcar actúa solo sobre esa fila. */
    @Test
    void losTresPuntosActuanSobreSuFila() throws Exception {
        abrir();
        casilla("tablaActivas", 0);
        casilla("tablaActivas", 1);
        List<String> opciones = enPantalla(() -> {
            TableRow<?> f = fila("tablaActivas", 3);
            ((Button) f.lookup(".boton-puntos")).fire();
            ContextMenu menu = f.getContextMenu();
            List<String> textos = menu.getItems().stream().map(MenuItem::getText).filter(t -> t != null).toList();
            menu.hide();
            return textos;
        });
        assertThat(this.<TableView<Maquina>>campo("tablaActivas").getSelectionModel().getSelectedItems())
            .extracting(Maquina::getCodigo).containsExactly(1004L);
        assertThat(opciones).containsExactly("Editar", "Fuera de servicio", "Dar de baja");
    }

    @Test
    void sinPermisoNoSeVeEliminar() throws Exception {
        when(permisos.puedeAdministrar(Ventana.MAQUINAS)).thenReturn(false);
        abrir();
        assertThat(this.<Button>campo("btnEliminar").isVisible()).isFalse();
    }

    private static Maquina maquina(long i, boolean activa) {
        Maquina m = new Maquina();
        m.setId(i);
        m.setCodigo(1000 + i);
        m.setNombre("Marca " + i % 3);
        m.setSerial("SERIE" + (1000 + i));
        m.setJuego("Multijuego Ejemplo 25");
        m.setDenominacion(BigDecimal.ONE);
        m.setFechaAlta(LocalDate.of(2026, 9, 30));
        m.setActiva(activa);
        if (!activa) {
            m.setFechaBaja(LocalDate.of(2026, 12, 3));
            m.setMotivoBaja("Se devolvió al proveedor");
        }
        return m;
    }

    private static Lectura lectura(long i) {
        Lectura l = new Lectura();
        l.setContadorIn(110_205_000L + i * 40_000_000L);
        l.setContadorOut(84_118_540L + i * 30_000_000L);
        l.setContadorPrem(0L);
        return l;
    }

    private List<Boolean> apagados(String... botones) {
        return List.of(botones).stream().map(b -> this.<Button>campo(b).isDisabled()).toList();
    }

    private String texto(String etiqueta) {
        return this.<Label>campo(etiqueta).getText();
    }

    private void casilla(String tabla, int indice) throws Exception {
        enPantalla(() -> {
            ((CheckBox) fila(tabla, indice).lookup(".check-box")).fire();
            return null;
        });
    }

    /** DEC-114: los seis valores del mes, su historial y sin botones de cambio para quien no administra. */
    @Test
    void laPestanaParametrosMuestraElValorDelMesYSuHistorial() throws Exception {
        LocalDate mes = YearMonth.now().atDay(1);
        when(valores.listar()).thenReturn(List.of(valor(200_000, mes.plusMonths(1)), valor(189_236, mes)));
        abrirParametros();
        ParametrosLiquidacionController p = campo("parametrosLiquidacionController");
        TableView<ClaveLiquidacion> tabla = de(p, "tabla");
        assertThat(tabla.getItems()).containsExactly(ClaveLiquidacion.values());
        enPantalla(() -> {
            tabla.getSelectionModel().select(ClaveLiquidacion.IVA);
            return null;
        });
        assertThat(((Label) de(p, "lblValor")).getText()).isEqualTo("$189.236");
        assertThat(((VBox) de(p, "cajaHistorial")).getChildren().size()).isEqualTo(2);
        enPantalla(() -> {
            tabla.getSelectionModel().select(ClaveLiquidacion.ONLINE);
            return null;
        });
        assertThat(((Label) de(p, "lblValor")).getText()).isEqualTo("Falta");
        assertThat(((Button) de(p, "btnNuevo")).isVisible()).isTrue();
    }

    @Test
    void sinPermisoLosParametrosSoloSeConsultan() throws Exception {
        when(permisos.puedeAdministrar(Ventana.MAQUINAS)).thenReturn(false);
        abrirParametros();
        ParametrosLiquidacionController p = campo("parametrosLiquidacionController");
        assertThat(((Button) de(p, "btnNuevo")).isVisible()).isFalse();
        assertThat(((TableColumn<?, ?>) de(p, "colAcciones")).isVisible()).isFalse();
    }

    @Test
    void elPuntoSeparaMilesEnPesosYDecimalesEnPorcentajes() {
        assertThat(ParametrosLiquidacionController.leer(ClaveLiquidacion.IVA, "$ 189.236")).isEqualByComparingTo("189236");
        assertThat(ParametrosLiquidacionController.leer(ClaveLiquidacion.PORCENTAJE, "12,5 %")).isEqualByComparingTo("12.5");
        for (String malo : List.of("18923.6", "", "abc", "-5")) {
            assertThatThrownBy(() -> ParametrosLiquidacionController.leer(ClaveLiquidacion.IVA, malo))
                .hasMessageContaining("sin centavos");
        }
    }

    private void abrirParametros() throws Exception {
        abrir();
        enPantalla(() -> {
            this.<TabPane>campo("tabPane").getSelectionModel().select(2);
            return null;
        });
    }

    private static ParametroLiquidacion valor(long valor, LocalDate desde) {
        ParametroLiquidacion p = new ParametroLiquidacion();
        p.setClave(ClaveLiquidacion.IVA);
        p.setValor(BigDecimal.valueOf(valor));
        p.setDesde(desde);
        return p;
    }

    @SuppressWarnings("unchecked")
    private static <T> T de(Object objeto, String nombre) {
        return (T) ReflectionTestUtils.getField(objeto, nombre);
    }

    private TableRow<?> fila(String tabla, int indice) {
        ventana.getScene().getRoot().applyCss();
        ventana.getScene().getRoot().layout();
        return this.<TableView<Maquina>>campo(tabla).lookupAll(".table-row-cell").stream()
            .map(n -> (TableRow<?>) n).filter(f -> f.getIndex() == indice).findFirst().orElseThrow();
    }

    private void abrir() throws Exception {
        enPantalla(() -> {
            controlador = new GestionMaquinasController();
            ReflectionTestUtils.setField(controlador, "maquinaService", maquinas);
            ReflectionTestUtils.setField(controlador, "lecturaService", lecturas);
            ReflectionTestUtils.setField(controlador, "fueraServicioService", fuera);
            ReflectionTestUtils.setField(controlador, "controlPermisos", permisos);
            FXMLLoader fxml = new FXMLLoader(getClass().getResource("/fxml/gestion-maquinas.fxml"));
            ParametrosLiquidacionController parametros = new ParametrosLiquidacionController();
            ReflectionTestUtils.setField(parametros, "servicio", valores);
            ReflectionTestUtils.setField(parametros, "controlPermisos", permisos);
            fxml.setControllerFactory(t -> t == ParametrosLiquidacionController.class ? parametros : controlador);
            Parent raiz = fxml.load();
            ventana = new Stage();
            ventana.setOpacity(0);
            ventana.setScene(new Scene(raiz, 1080, 590));
            ventana.getScene().getStylesheets().add(getClass().getResource("/css/styles.css").toExternalForm());
            ventana.show();
            return null;
        });
        enPantalla(() -> null);
    }

    @SuppressWarnings("unchecked")
    private <T> T campo(String nombre) {
        return (T) ReflectionTestUtils.getField(controlador, nombre);
    }

    private static <T> T enPantalla(Callable<T> accion) throws Exception {
        FutureTask<T> tarea = new FutureTask<>(accion);
        Platform.runLater(tarea);
        return tarea.get(20, TimeUnit.SECONDS);
    }
}
