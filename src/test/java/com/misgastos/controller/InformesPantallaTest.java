package com.misgastos.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.when;

import com.misgastos.model.Categoria;
import com.misgastos.model.Gasto;
import com.misgastos.model.Maquina;
import com.misgastos.repository.ClienteRepository;
import com.misgastos.service.CategoriaService;
import com.misgastos.service.ClienteInformeService;
import com.misgastos.service.ContadoresInformeService;
import com.misgastos.service.GastoService;
import com.misgastos.service.InformeGestionService;
import com.misgastos.service.InformeService;
import com.misgastos.service.LiquidacionMensualDatos;
import com.misgastos.service.LiquidacionMensualService;
import com.misgastos.service.UtilidadMensualDatos;
import com.misgastos.service.UtilidadMensualService;
import com.misgastos.service.diseno.InformeHoja;
import com.misgastos.util.OrdenInformes;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.prefs.Preferences;
import javafx.application.Platform;
import javafx.event.Event;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextArea;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.BorderPane;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

/** DEC-092 y DEC-093: Informes se actualiza solo y cinco informes se ven como hoja o como texto. */
class InformesPantallaTest {

    private static final Preferences PREFERENCIAS = Preferences.userNodeForPackage(InformesController.class);

    private static final Preferences ORDEN = Preferences.userNodeForPackage(OrdenInformes.class);

    private final GastoService gastos = mock(GastoService.class);
    private final ContadoresInformeService contadores = spy(new ContadoresInformeService());
    private InformesController controlador;
    private Stage ventana;
    private String preferenciaAnterior;
    private String ordenAnterior;

    @BeforeEach
    void abrir() throws Exception {
        try {
            Platform.startup(() -> { });
        } catch (IllegalStateException e) {
            // JavaFX ya estaba encendido por otra prueba
        }
        Platform.setImplicitExit(false);
        preferenciaAnterior = PREFERENCIAS.get("vistaHoja", null);
        PREFERENCIAS.putBoolean("vistaHoja", true);
        ordenAnterior = ORDEN.get(OrdenInformes.CLAVE, null);
        ORDEN.remove(OrdenInformes.CLAVE);
        when(gastos.listarPorPeriodo(any(), any())).thenReturn(datos(1));
        doReturn(new ContadoresInformeService.ResultadoCasino(maquinas(), BigDecimal.valueOf(5_100_000)))
            .when(contadores).generarCasino(any(), any());
        ClienteInformeService clientes = new ClienteInformeService();
        ReflectionTestUtils.setField(clientes, "gastoService", gastos);
        ReflectionTestUtils.setField(clientes, "clienteRepository", mock(ClienteRepository.class));
        InformeGestionService gestion = new InformeGestionService();
        ReflectionTestUtils.setField(gestion, "gastoService", gastos);
        ReflectionTestUtils.setField(gestion, "contadoresInformeService", contadores);
        CategoriaService categorias = mock(CategoriaService.class);
        when(categorias.listarCategorias()).thenReturn(List.of(categoria(1)));
        enPantalla(() -> {
            controlador = new InformesController();
            ReflectionTestUtils.setField(controlador, "gastoService", gastos);
            ReflectionTestUtils.setField(controlador, "categoriaService", categorias);
            ReflectionTestUtils.setField(controlador, "informeService", new InformeService(gastos));
            ReflectionTestUtils.setField(controlador, "clienteInformeService", clientes);
            ReflectionTestUtils.setField(controlador, "contadoresInformeService", contadores);
            ReflectionTestUtils.setField(controlador, "informeGestionService", gestion);
            ReflectionTestUtils.setField(controlador, "utilidadMensualService", UtilidadMensualDatos.servicio());
            ReflectionTestUtils.setField(controlador, "liquidacionMensualService",
                LiquidacionMensualDatos.servicio(YearMonth.now()));
            FXMLLoader fxml = new FXMLLoader(getClass().getResource("/fxml/informes.fxml"));
            fxml.setControllerFactory(t -> controlador);
            Parent raiz = fxml.load();
            ventana = new Stage();
            ventana.setX(-4000);
            ventana.setScene(new Scene(raiz, 1185, 565));
            ventana.getScene().getStylesheets().add(getClass().getResource("/css/styles.css").toExternalForm());
            ventana.show();
            return null;
        });
        esperar();
    }

    @AfterEach
    void cerrar() throws Exception {
        if (ordenAnterior == null) {
            ORDEN.remove(OrdenInformes.CLAVE);
        } else {
            ORDEN.put(OrdenInformes.CLAVE, ordenAnterior);
        }
        if (preferenciaAnterior == null) {
            PREFERENCIAS.remove("vistaHoja");
        } else {
            PREFERENCIAS.put("vistaHoja", preferenciaAnterior);
        }
        enPantalla(() -> {
            ventana.close();
            return null;
        });
    }

    @Test
    void abreConLaHojaDelGeneralSinPulsarNada() throws Exception {
        LocalDate hoy = LocalDate.now();
        InformeHoja informe = new InformeService(gastos).datosInformeGeneral(hoy.withDayOfMonth(1), hoy);
        assertThat(this.<Node>campo("scrollHoja").isVisible()).isTrue();
        assertThat(this.<Node>campo("txtPreview").isVisible()).isFalse();
        List<String> textos = textosDeLaHoja();
        assertThat(textos).contains(informe.titulo(), informe.periodo(), informe.resumen());
        informe.bloques().get(0).filas().forEach(fila -> assertThat(textos).containsAll(fila.textos()));
    }

    @Test
    void textoMuestraElInformeDeSiempreYSeRecuerda() throws Exception {
        enPantalla(() -> {
            this.<Button>campo("btnTexto").fire();
            return null;
        });
        assertThat(this.<Node>campo("txtPreview").isVisible()).isTrue();
        assertThat(this.<Node>campo("barraTotales").isVisible()).isTrue();
        LocalDate hoy = LocalDate.now();
        assertThat(this.<TextArea>campo("txtPreview").getText())
            .isEqualTo(new InformeService(gastos).generarInformeGeneralMensual(hoy.withDayOfMonth(1), hoy));
        assertThat(PREFERENCIAS.getBoolean("vistaHoja", true)).isFalse();
    }

    @Test
    void losOtrosInformesSeVenEnTextoYAlVolverSigueLaHoja() throws Exception {
        elegirTipo("Dashboard");
        assertThat(this.<Button>campo("btnHoja").isDisabled()).isTrue();
        assertThat(this.<TextArea>campo("txtPreview").isVisible()).isTrue();
        assertThat(this.<TextArea>campo("txtPreview").getText()).contains("DASHBOARD");
        elegirTipo("General Mensual");
        assertThat(this.<Node>campo("scrollHoja").isVisible()).isTrue();
    }

    @Test
    void siFaltaUnFiltroOLasFechasEstanMalLoDiceSinDejarUnInformeViejo() throws Exception {
        elegirTipo("por Categoría");
        assertThat(this.<TextArea>campo("txtPreview").getText()).contains("Elige una categoría");
        assertThat(this.<String>campo("informeActual")).isEmpty();
        elegirTipo("General Mensual");
        enPantalla(() -> {
            this.<DatePicker>campo("dpFechaInicio").setValue(LocalDate.now().plusDays(3));
            return null;
        });
        esperar();
        assertThat(this.<String>campo("informeActual")).isEmpty();
        assertThat(textosDeLaHoja().toString() + this.<TextArea>campo("txtPreview").getText()).contains("fecha de inicio");
    }

    @Test
    void cadaTotalLlevaSuNombre() throws Exception {
        elegirTipo("Casino");
        assertThat(this.<Label>campo("lblTituloGastos").getText()).isEqualTo("Máquinas");
        assertThat(this.<Node>campo("cajaCategorias").isVisible()).isFalse();
        elegirTipo("Comparativo");
        assertThat(this.<Label>campo("lblTituloGastos").getText()).isEqualTo("Gastos");
        assertThat(this.<Node>campo("cajaCategorias").isVisible()).isTrue();
    }

    @Test
    void losInformesVanEnElOrdenDelPropietario() {
        List<String> tipos = this.<ComboBox<String>>campo("cmbTipoInforme").getItems();
        assertThat(tipos).hasSize(14);
        assertThat(tipos.get(13)).contains(LiquidacionMensualService.NOMBRE);
        assertThat(tipos.get(0)).contains("General Mensual");
        assertThat(tipos.get(1)).contains("Gastos por categoría y producto");
        assertThat(tipos.get(2)).contains("Consolidado por cliente");
        assertThat(tipos.get(3)).contains("Casino Victory");
        assertThat(tipos.get(4)).contains("Mensual de Gestión");
    }

    @Test
    void losCincoInformesPrincipalesTienenHoja() throws Exception {
        comprobarHoja("Gastos por categoría y producto", "Subtotal Ahorro", "Total general");
        comprobarHoja("Consolidado por cliente", ClienteInformeService.TITULO, "Parqueaderos", "TOTAL");
        comprobarHoja("Casino", "Fecha inicio:", "Máquina inventada 1", "$5.100.000");
        comprobarHoja("Mensual de Gestión", "Resultado antes de extraordinarios", "RESULTADO DEL MES",
            "CATEGORÍAS CON MÁS GASTO");
    }

    private void comprobarHoja(String tipo, String... textos) throws Exception {
        elegirTipo(tipo);
        assertThat(this.<Button>campo("btnHoja").isDisabled()).as(tipo).isFalse();
        assertThat(this.<Node>campo("scrollHoja").isVisible()).as(tipo).isTrue();
        assertThat(textosDeLaHoja()).as(tipo).contains(textos);
        assertThat(this.<TextArea>campo("txtPreview").getText()).as(tipo).isNotBlank();
    }

    @Test
    void elAnualCabeEnElPanel() throws Exception {
        elegirTipo("Anual");
        assertThat(this.<Button>campo("btnPeriodoActual").getText()).isEqualTo("Este año");
        double derecha = enPantalla(() -> {
            Button siguiente = campo("btnPeriodoSiguiente");
            return siguiente.localToScene(siguiente.getBoundsInLocal()).getMaxX();
        });
        assertThat(derecha).isLessThan(310);
    }

    @Test
    void utilidadPorMesesSeEligePorTramosYDevuelveLasFechasAlSalir() throws Exception {
        LocalDate hoy = LocalDate.now();
        elegirTipo("Utilidad por meses");
        assertThat(this.<Node>campo("cajaTramos").isVisible()).isTrue();
        assertThat(this.<Label>campo("lblTramo").getText()).isEqualTo("Año " + hoy.getYear());
        assertThat(textosDeLaHoja()).contains(UtilidadMensualService.TITULO, "Ene " + hoy.getYear(),
            "Dic " + hoy.getYear(), "Total utilidad", "Promedio mes");

        pulsar("btnTrimestre");
        LocalDate inicio = this.<DatePicker>campo("dpFechaInicio").getValue();
        assertThat(inicio).isEqualTo(hoy.withDayOfMonth(1).withMonth((hoy.getMonthValue() - 1) / 3 * 3 + 1));
        assertThat(this.<Button>campo("btnTrimestre").getStyleClass()).contains("seg-activo");
        pulsar("btnPeriodoAnterior");
        assertThat(this.<DatePicker>campo("dpFechaInicio").getValue()).isEqualTo(inicio.minusMonths(3));
        assertThat(this.<DatePicker>campo("dpFechaFin").getValue()).isEqualTo(inicio.minusDays(1));
        pulsar("btnPeriodoActual");
        assertThat(this.<DatePicker>campo("dpFechaInicio").getValue()).isEqualTo(inicio);

        enPantalla(() -> {
            this.<DatePicker>campo("dpFechaInicio").setValue(inicio.plusDays(4));
            return null;
        });
        assertThat(this.<Button>campo("btnMisFechas").getStyleClass()).contains("seg-activo");

        elegirTipo("General Mensual");
        assertThat(this.<Node>campo("cajaTramos").isVisible()).isFalse();
        assertThat(this.<DatePicker>campo("dpFechaInicio").getValue()).isEqualTo(hoy.withDayOfMonth(1));
        assertThat(this.<DatePicker>campo("dpFechaFin").getValue()).isEqualTo(hoy);
        assertThat(this.<Button>campo("btnPeriodoActual").getText()).isEqualTo("Este mes");
    }

    @Test
    void laLiquidacionSeEligePorMesYAvisaSiFaltanValores() throws Exception {
        LocalDate hoy = LocalDate.now();
        YearMonth mes = YearMonth.from(hoy);
        elegirTipo(LiquidacionMensualService.NOMBRE);
        assertThat(this.<Node>campo("cajaMes").isVisible()).isTrue();
        assertThat(this.<Node>campo("cajaFechas").isVisible()).isFalse();
        assertThat(this.<ComboBox<YearMonth>>campo("cmbMes").getValue()).isEqualTo(mes);
        assertThat(this.<DatePicker>campo("dpFechaFin").getValue()).isEqualTo(mes.atEndOfMonth());
        assertThat(this.<Label>campo("lblMontoTotal").getText()).isEqualTo("$10.846.084");
        assertThat(textosDeLaHoja()).contains("Total sin retención", "Total a pagar", "$6.812.496");

        pulsar("btnPeriodoAnterior");
        assertThat(this.<ComboBox<YearMonth>>campo("cmbMes").getValue()).isEqualTo(mes.minusMonths(1));
        assertThat(this.<TextArea>campo("txtPreview").getText()).contains("Máquinas › Parámetros");
        assertThat(this.<String>campo("informeActual")).isEmpty();
        enPantalla(() -> {
            this.<ComboBox<YearMonth>>campo("cmbMes").setValue(mes);
            return null;
        });
        esperar();
        assertThat(this.<Label>campo("lblMontoTotal").getText()).isEqualTo("$10.846.084");

        elegirTipo("Utilidad por meses");
        assertThat(this.<Node>campo("cajaMes").isVisible()).isFalse();
        assertThat(this.<Label>campo("lblTramo").getText()).isEqualTo("Año " + hoy.getYear());
        elegirTipo("General Mensual");
        assertThat(this.<Node>campo("cajaFechas").isVisible()).isTrue();
        assertThat(this.<DatePicker>campo("dpFechaInicio").getValue()).isEqualTo(hoy.withDayOfMonth(1));
        assertThat(this.<DatePicker>campo("dpFechaFin").getValue()).isEqualTo(hoy);
    }

    /** DEC-116: ampliar pasa la misma vista a otra ventana; con el botón o con Esc vuelve, sin regenerar. */
    @Test
    void laVistaPreviaSeAmpliaYVuelve() throws Exception {
        BorderPane pantalla = campo("raiz");
        Node vista = pantalla.getCenter();
        this.<TextArea>campo("txtPreview").setText("sin regenerar");
        for (boolean conEsc : new boolean[] {false, true}) {
            pulsar("btnAmpliar");
            enPantalla(() -> {
                assertThat(pantalla.getCenter()).isNull();
                assertThat(vista.getScene().getWindow()).isNotSameAs(ventana);
                assertThat(((Stage) vista.getScene().getWindow()).isMaximized()).isTrue();
                assertThat(this.<Button>campo("btnAmpliar").getAccessibleText()).startsWith("Volver");
                return null;
            });
            if (conEsc) {
                enPantalla(() -> {
                    Event.fireEvent(vista, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ESCAPE,
                        false, false, false, false));
                    return null;
                });
            } else {
                pulsar("btnAmpliar");
            }
            enPantalla(() -> {
                assertThat(pantalla.getCenter()).isSameAs(vista);
                assertThat(vista.getScene().getWindow()).isSameAs(ventana);
                assertThat(this.<Button>campo("btnAmpliar").getAccessibleText()).startsWith("Ver en toda");
                return null;
            });
        }
        esperar();
        assertThat(this.<TextArea>campo("txtPreview").getText()).isEqualTo("sin regenerar");
    }

    /** DEC-115: subir un informe y guardar no cambia el que se está viendo ni lo vuelve a generar. */
    @Test
    void elUsuarioOrdenaLaLista() throws Exception {
        elegirTipo("Utilidad por meses");
        pulsar("btnTrimestre");
        LocalDate desde = this.<DatePicker>campo("dpFechaInicio").getValue();
        ComboBox<String> tipos = campo("cmbTipoInforme");
        String viendo = tipos.getValue();
        this.<TextArea>campo("txtPreview").setText("sin regenerar");
        ordenar("Guardar", 1);
        assertThat(tipos.getItems()).hasSize(14);
        assertThat(tipos.getItems().get(0)).contains("Gastos por categoría y producto");
        assertThat(tipos.getItems().get(1)).contains("General Mensual");
        assertThat(tipos.getValue()).isEqualTo(viendo);
        assertThat(tipos.getSelectionModel().getSelectedIndex()).isEqualTo(tipos.getItems().indexOf(viendo));
        esperar();
        assertThat(this.<TextArea>campo("txtPreview").getText()).isEqualTo("sin regenerar");
        assertThat(this.<DatePicker>campo("dpFechaInicio").getValue()).isEqualTo(desde);
        assertThat(this.<Node>campo("cajaTramos").isVisible()).isTrue();
        assertThat(OrdenInformes.leer(List.copyOf(tipos.getItems()))).isEqualTo(tipos.getItems());

        ordenar("Cancelar", 1);
        assertThat(tipos.getItems().get(0)).contains("Gastos por categoría y producto");
        ordenar("Volver al orden original", -1);
        assertThat(tipos.getItems().get(0)).contains("General Mensual");
        assertThat(ORDEN.get(OrdenInformes.CLAVE, null)).isNull();
        elegirTipo("Casino");
        assertThat(tipos.getSelectionModel().getSelectedIndex()).isEqualTo(3);
    }

    /** Abre la ventana, sube la fila indicada (si no es -1), pulsa ese botón y, si sigue abierta, guarda. */
    private void ordenar(String boton, int subir) throws Exception {
        Platform.runLater(() -> this.<Button>campo("btnOrdenar").fire());
        Thread.sleep(700);
        enPantalla(() -> {
            if (subir >= 0) {
                dialogo().lookupAll(".list-cell").stream().map(n -> (ListCell<?>) n)
                    .filter(c -> c.getIndex() == subir).findFirst().map(c -> (Button) c.lookup(".orden-flecha"))
                    .orElseThrow().fire();
            }
            boton(boton).fire();
            return null;
        });
        enPantalla(() -> {
            if (Window.getWindows().size() > 1 && boton.startsWith("Volver")) {
                boton("Guardar").fire();
            }
            return null;
        });
        Thread.sleep(300);
    }

    private Parent dialogo() {
        return Window.getWindows().stream().filter(w -> w != ventana && w.getScene().getRoot() instanceof DialogPane)
            .findFirst().orElseThrow().getScene().getRoot();
    }

    private Button boton(String texto) {
        return dialogo().lookupAll(".button").stream().filter(Button.class::isInstance).map(Button.class::cast)
            .filter(b -> texto.equals(b.getText())).findFirst().orElseThrow();
    }

    private void pulsar(String boton) throws Exception {
        enPantalla(() -> {
            this.<Button>campo(boton).fire();
            return null;
        });
        esperar();
    }

    private List<String> textosDeLaHoja() throws Exception {
        return enPantalla(() -> this.<ScrollPane>campo("scrollHoja").getContent().lookupAll(".label").stream()
            .map(n -> ((Label) n).getText()).toList());
    }

    private void elegirTipo(String parte) throws Exception {
        enPantalla(() -> {
            ComboBox<String> tipos = campo("cmbTipoInforme");
            tipos.setValue(tipos.getItems().stream().filter(t -> t.contains(parte)).findFirst().orElseThrow());
            return null;
        });
        esperar();
    }

    private static void esperar() throws InterruptedException {
        Thread.sleep(900);
    }

    private static Categoria categoria(int i) {
        String[] nombres = {"Ahorro", "Arrendamiento", "Beneficios Clientes", "Gastos Administrativos",
            "Honorarios Profesionales", "Insumos Operacion", "Mantenimiento Activos", "Servicios Contratados",
            "Servicios Generales", "Servicios Publicos", "Talento Humano", "Transporte Empleados"};
        Categoria categoria = new Categoria();
        categoria.setId((long) i);
        categoria.setNombre(nombres[i]);
        return categoria;
    }

    private static List<ContadoresInformeService.FilaCasino> maquinas() {
        List<ContadoresInformeService.FilaCasino> filas = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            Maquina maquina = new Maquina();
            maquina.setCodigo(101L + i);
            maquina.setNombre("Máquina inventada " + i);
            maquina.setSerial("SERIAL-" + i);
            maquina.setJuego("Juego " + i);
            maquina.setDenominacion(BigDecimal.ONE);
            filas.add(new ContadoresInformeService.FilaCasino(maquina,
                BigDecimal.valueOf(i == 1 ? -900_000 : 2_000_000), false));
        }
        return filas;
    }

    private static List<Gasto> datos(int meses) {
        List<Gasto> lista = new ArrayList<>();
        for (int mes = 0; mes < meses; mes++) {
            for (int i = 0; i < 12; i++) {
                Gasto gasto = new Gasto();
                gasto.setFecha(LocalDate.of(2026, 12 - mes, i + 1));
                gasto.setCategoria(categoria(i));
                gasto.setProducto("Producto " + i);
                gasto.setValorTotal(BigDecimal.valueOf(i == 10 ? 11_200_000 : 500_000 + i * 90_000L));
                lista.add(gasto);
            }
        }
        return lista;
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
