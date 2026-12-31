package com.misgastos.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.misgastos.model.Categoria;
import com.misgastos.model.Gasto;
import com.misgastos.model.Subcategoria;
import com.misgastos.service.CategoriaService;
import com.misgastos.service.GastoService;
import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.event.Event;
import javafx.event.EventType;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.skin.ComboBoxListViewSkin;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.PickResult;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.util.ReflectionTestUtils;

/** GAS-007: con la lista de Producto abierta, la primera sale marcada y solo Enter o un clic eligen. */
class ProductoTecladoTest {

    private RegistroGastoController controlador;
    private ComboBox<String> producto;
    private Stage ventana;

    @BeforeEach
    void abrir() throws Exception {
        try {
            Platform.startup(() -> { });
        } catch (IllegalStateException e) {
            // JavaFX ya estaba encendido por otra prueba
        }
        Platform.setImplicitExit(false);
        enPantalla(() -> {
            controlador = new RegistroGastoController();
            for (Field f : RegistroGastoController.class.getDeclaredFields()) {
                if (f.isAnnotationPresent(Autowired.class)) {
                    ReflectionTestUtils.setField(controlador, f.getName(), mock(f.getType()));
                }
            }
            prepararServicios();
            FXMLLoader fxml = new FXMLLoader(getClass().getResource("/fxml/registro-gasto.fxml"));
            fxml.setControllerFactory(t -> controlador);
            ventana = new Stage();
            ventana.setX(-4000);
            ventana.setScene(new Scene(fxml.load(), 1100, 600));
            ventana.show();
            producto = campo("cmbProducto");
            return null;
        });
    }

    /** Escribe y abre la lista como lo hace la pausa del filtro, sin depender del reloj. */
    private void escribir(String texto) throws Exception {
        enPantalla(() -> {
            ventana.requestFocus();
            producto.requestFocus();
            producto.getEditor().setText(texto);
            ReflectionTestUtils.invokeMethod(controlador, "filtrarProductos", producto.getEditor());
            return null;
        });
    }

    @AfterEach
    void cerrar() throws Exception {
        enPantalla(() -> {
            ventana.close();
            return null;
        });
    }

    private void prepararServicios() {
        Categoria categoria = new Categoria();
        categoria.setId(1L);
        categoria.setNombre("Categoría inventada");
        Subcategoria subcategoria = new Subcategoria();
        subcategoria.setId(1L);
        subcategoria.setNombre("Subcategoría inventada");
        Gasto anterior = new Gasto();
        anterior.setCategoria(categoria);
        anterior.setSubcategoria(subcategoria);
        anterior.setValorUnitario(BigDecimal.TEN);
        GastoService gastos = campo("gastoService");
        when(gastos.buscarUltimoGastoPorProducto(any())).thenReturn(Optional.empty());
        when(gastos.buscarUltimoGastoPorProducto("Arreglos filtro de agua")).thenReturn(Optional.of(anterior));
        when(gastos.buscarProductos(any())).thenAnswer(l -> List.of("Arreglos", "Arreglos filtro de agua", "Arriendo")
                .stream().filter(p -> p.toLowerCase().contains(l.<String>getArgument(0).toLowerCase())).toList());
        CategoriaService categorias = campo("categoriaService");
        when(categorias.listarCategorias()).thenReturn(List.of(categoria));
        when(categorias.listarSubcategoriasPorCategoria(1L)).thenReturn(List.of(subcategoria));
    }

    @Test
    void alEscribirQuedaMarcadaLaPrimeraYLaUltimaFilaEsLoEscrito() throws Exception {
        escribir("arre");
        assertThat(marcado()).isZero();
        assertThat(texto()).isEqualTo("arre");
        assertThat(filas()).containsExactly("Arreglos", "Arreglos filtro de agua", "arre");
    }

    @Test
    void elEspacioNoElige() throws Exception {
        escribir("arr");
        teclas(KeyCode.SPACE);
        assertThat(texto()).isEqualTo("arr");
        assertThat(categoria()).isNull();
    }

    @Test
    void lasFlechasMarcanSinElegir() throws Exception {
        escribir("arre");
        teclas(KeyCode.DOWN, KeyCode.DOWN, KeyCode.DOWN, KeyCode.DOWN);
        assertThat(marcado()).isEqualTo(2);
        teclas(KeyCode.UP);
        assertThat(marcado()).isEqualTo(1);
        assertThat(texto()).isEqualTo("arre");
        assertThat(categoria()).isNull();
    }

    @Test
    void enterEligeLaPrimera() throws Exception {
        escribir("arre");
        teclas(KeyCode.ENTER);
        assertThat(texto()).isEqualTo("Arreglos");
        assertThat(enCantidad()).isTrue();
    }

    @Test
    void enterEligeElMarcadoYLlenaSusDatos() throws Exception {
        escribir("arre");
        teclas(KeyCode.DOWN, KeyCode.ENTER);
        assertThat(texto()).isEqualTo("Arreglos filtro de agua");
        assertThat(categoria()).isNotNull();
        assertThat(enCantidad()).isTrue();
    }

    @Test
    void laUltimaFilaUsaLoEscritoComoNuevo() throws Exception {
        escribir("arre");
        teclas(KeyCode.DOWN, KeyCode.DOWN, KeyCode.ENTER);
        assertThat(texto()).isEqualTo("arre");
        assertThat(categoria()).isNull();
        assertThat(enCantidad()).isTrue();
    }

    @Test
    void elNombreExactoVaPrimeroYNoSeOfreceComoNuevo() throws Exception {
        GastoService gastos = campo("gastoService");
        doReturn(List.of("Abono arriendo", "Arriendo")).when(gastos).buscarProductos(any());
        escribir("arriendo");
        assertThat(filas()).containsExactly("Arriendo", "Abono arriendo");
    }

    @Test
    void enterDePrisaMuestraLaListaEnVezDeAvanzar() throws Exception {
        escribir("a");
        enPantalla(() -> {
            producto.getEditor().setText("arre"); // la pausa del filtro sigue corriendo
            return null;
        });
        teclas(KeyCode.ENTER);
        assertThat(texto()).isEqualTo("arre");
        assertThat(marcado()).isZero();
        assertThat(enCantidad()).isFalse();
        teclas(KeyCode.ENTER);
        assertThat(texto()).isEqualTo("Arreglos");
    }

    @Test
    void enterDePrisaConUnProductoSinParecidosAvanza() throws Exception {
        escribir("a");
        enPantalla(() -> {
            producto.getEditor().setText("Tornillos");
            return null;
        });
        teclas(KeyCode.ENTER);
        assertThat(texto()).isEqualTo("Tornillos");
        assertThat(enCantidad()).isTrue();
    }

    @Test
    void volverYPulsarEnterNoBorraLoYaLlenado() throws Exception {
        escribir("arre");
        teclas(KeyCode.DOWN, KeyCode.ENTER);
        TextField cantidad = campo("txtCantidad");
        enPantalla(() -> {
            cantidad.setText("5");
            producto.requestFocus();
            return null;
        });
        teclas(KeyCode.ENTER);
        String escrita = enPantalla(cantidad::getText);
        assertThat(escrita).isEqualTo("5");
        assertThat(enCantidad()).isTrue();
    }

    @Test
    void elClicEligeYLaListaNoSeVuelveAAbrir() throws Exception {
        escribir("arre");
        Thread.sleep(300); // la lista se dibuja
        enPantalla(() -> {
            ListView<?> lista = (ListView<?>) ((ComboBoxListViewSkin<?>) producto.getSkin()).getPopupContent();
            Node celda = lista.lookupAll(".list-cell").stream()
                    .filter(n -> "Arreglos filtro de agua".equals(((ListCell<?>) n).getText()))
                    .findFirst().orElseThrow();
            Point2D enLista = celda.localToScene(20, 8);
            Point2D enPantalla = celda.localToScreen(20, 8);
            for (EventType<MouseEvent> tipo : List.of(MouseEvent.MOUSE_PRESSED, MouseEvent.MOUSE_RELEASED)) {
                Event.fireEvent(celda, new MouseEvent(tipo, enLista.getX(), enLista.getY(), enPantalla.getX(),
                        enPantalla.getY(), MouseButton.PRIMARY, 1, false, false, false, false,
                        tipo == MouseEvent.MOUSE_PRESSED, false, false, false, false, true,
                        new PickResult(celda, enLista.getX(), enLista.getY())));
            }
            return null;
        });
        Thread.sleep(400); // más que la pausa del filtro
        assertThat(texto()).isEqualTo("Arreglos filtro de agua");
        assertThat(categoria()).isNotNull();
        assertThat(producto.isShowing()).isFalse();
    }

    /** Las teclas llegan a la lista, igual que cuando está abierta. */
    private void teclas(KeyCode... codigos) throws Exception {
        for (KeyCode codigo : codigos) {
            enPantalla(() -> {
                ListView<?> lista = campo("listaProductos");
                Event.fireEvent(lista,
                        new KeyEvent(KeyEvent.KEY_PRESSED, "", "", codigo, false, false, false, false));
                return null;
            });
        }
    }

    private int marcado() throws Exception {
        ListView<?> lista = campo("listaProductos");
        return enPantalla(() -> lista.getFocusModel().getFocusedIndex());
    }

    private List<String> filas() throws Exception {
        return enPantalla(() -> List.copyOf(producto.getItems()));
    }

    private boolean enCantidad() throws Exception {
        TextField cantidad = campo("txtCantidad");
        enPantalla(() -> null); // deja pasar lo que quedó en cola
        return enPantalla(() -> ventana.getScene().getFocusOwner() == cantidad);
    }

    private String texto() throws Exception {
        return enPantalla(() -> producto.getEditor().getText());
    }

    private Object categoria() throws Exception {
        ComboBox<Categoria> combo = campo("cmbCategoria");
        return enPantalla(combo::getValue);
    }

    @SuppressWarnings("unchecked")
    private <T> T campo(String nombre) {
        return (T) ReflectionTestUtils.getField(controlador, nombre);
    }

    private static <T> T enPantalla(Callable<T> accion) throws Exception {
        FutureTask<T> tarea = new FutureTask<>(accion);
        Platform.runLater(tarea);
        return tarea.get(30, TimeUnit.SECONDS);
    }
}
