package com.misgastos.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.misgastos.service.CorreccionDatosService;
import com.misgastos.service.CorreccionDatosService.Campo;
import com.misgastos.service.CorreccionDatosService.ValorConteo;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.event.Event;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

/** DEC-117: elegir con un clic, etiquetas, filtros y resultado en Corregir datos. Servicio simulado. */
class CorregirDatosPantallaTest {

    private final CorreccionDatosService servicio = mock(CorreccionDatosService.class);
    private CorregirDatosController controlador;
    private Stage ventana;

    @BeforeEach
    void abrir() throws Exception {
        try {
            Platform.startup(() -> { });
        } catch (IllegalStateException e) {
            // JavaFX ya estaba encendido por otra prueba
        }
        Platform.setImplicitExit(false);
        when(servicio.listar(Campo.PRODUCTO)).thenReturn(List.of(new ValorConteo("1000000001", 1, 8000),
            new ValorConteo("Agua", 2, 509_200), new ValorConteo("arrendo", 1, 8_639_400),
            new ValorConteo("Arriendo", 2, 17_278_800), new ValorConteo("Bono sintético", 135, 3_506_330_000d),
            new ValorConteo("Bonos  varios", 9, 1_350_000)));
        when(servicio.listar(Campo.NOMBRE_PERSONA)).thenReturn(List.of(new ValorConteo("Ana Ejemplo", 3, 90_000)));
        when(servicio.contarAfectados(any(), anyList(), any())).thenReturn(1L);
        when(servicio.contarCedulas(anyList())).thenReturn(2);
        enPantalla(() -> {
            controlador = new CorregirDatosController();
            ReflectionTestUtils.setField(controlador, "servicio", servicio);
            FXMLLoader fxml = new FXMLLoader(getClass().getResource("/fxml/corregir-datos.fxml"));
            fxml.setControllerFactory(t -> controlador);
            Parent raiz = fxml.load();
            ventana = new Stage();
            ventana.setX(-4000);
            ventana.setScene(new Scene(raiz, 1085, 590));
            ventana.getScene().getStylesheets().add(getClass().getResource("/css/styles.css").toExternalForm());
            ventana.show();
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

    @Test
    void unClicMarcaVariosYElResultadoSeVeAntesDeAplicar() throws Exception {
        assertThat(this.<Node>campo("cajaPasos").isVisible()).isTrue();
        assertThat(this.<Button>campo("btnAplicar").isDisable()).isTrue();
        clic("arrendo");
        assertThat(this.<TextField>campo("txtCorrecto").getText()).isEqualTo("Arriendo");
        clic("Arriendo");
        assertThat(this.<VBox>campo("listaElegidos").getChildren()).hasSize(2);
        assertThat(texto("lblCuantos")).isEqualTo("2 elegidos");
        assertThat(texto("lblAviso")).startsWith("Se cambiará 1 gasto a «Arriendo»");
        verify(servicio).contarAfectados(Campo.PRODUCTO, List.of("arrendo", "Arriendo"), "Arriendo");
        assertThat(this.<Button>campo("btnAplicar").isDisable()).isFalse();

        enPantalla(() -> {
            ((Button) this.<VBox>campo("listaElegidos").getChildren().get(0).lookup(".cor-quitar")).fire();
            return null;
        });
        assertThat(texto("lblElegidos")).isEqualTo("Elegidos (1)");
        clic("Arriendo");
        assertThat(this.<Button>campo("btnAplicar").isDisable()).isTrue();
        verify(servicio, never()).corregir(any(), anyList(), any(), anyBoolean());
    }

    @Test
    void loElegidoSeConservaAlBuscarYFiltrar() throws Exception {
        clic("Agua");
        pulsar("btnRevisar");
        assertThat(this.<TableView<ValorConteo>>campo("tablaValores").getItems()).extracting(ValorConteo::valor)
            .containsExactly("1000000001", "arrendo", "Bonos  varios");
        assertThat(texto("lblResumen")).isEqualTo("3 de 6 productos");
        assertThat(texto("lblCuantos")).isEqualTo("1 elegido");
        clic("arrendo");
        assertThat(texto("lblCuantos")).isEqualTo("2 elegidos");
        pulsar("btnTodos");
        enPantalla(() -> {
            controlador.handleLimpiar();
            return null;
        });
        assertThat(texto("lblCuantos")).isEqualTo("Ninguno elegido");
        assertThat(this.<Node>campo("cajaPasos").isVisible()).isTrue();
    }

    @Test
    void enPersonaSigueLaListaDeClientesYElAvisoDeCedulas() throws Exception {
        assertThat(this.<CheckBox>campo("chkClientes").isVisible()).isFalse();
        clic("Agua");
        pulsar("btnPersona");
        assertThat(texto("lblCuantos")).isEqualTo("Ninguno elegido");
        assertThat(this.<CheckBox>campo("chkClientes").isVisible()).isTrue();
        assertThat(this.<CheckBox>campo("chkClientes").isSelected()).isTrue();
        clic("Ana Ejemplo");
        assertThat(texto("lblAviso")).contains("Revisa que sea la misma persona");
        verify(servicio, atLeastOnce()).contarCedulas(List.of("Ana Ejemplo"));
    }

    private void clic(String valor) throws Exception {
        enPantalla(() -> {
            ventana.getScene().getRoot().layout();
            TableRow<?> fila = ventana.getScene().getRoot().lookupAll(".table-row-cell").stream()
                .map(n -> (TableRow<?>) n)
                .filter(f -> f.getItem() instanceof ValorConteo v && v.valor().equals(valor)).findFirst().orElseThrow();
            Event.fireEvent(fila, new MouseEvent(MouseEvent.MOUSE_CLICKED, 5, 5, 5, 5, MouseButton.PRIMARY, 1,
                false, false, false, false, false, false, false, false, false, false, null));
            return null;
        });
    }

    private void pulsar(String boton) throws Exception {
        enPantalla(() -> {
            this.<Button>campo(boton).fire();
            return null;
        });
    }

    private String texto(String etiqueta) {
        return this.<Label>campo(etiqueta).getText();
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
