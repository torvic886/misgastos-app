package com.misgastos.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.misgastos.service.PresupuestoService;
import com.misgastos.service.PresupuestoService.EstadoPresupuesto;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Labeled;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

/** DEC-097: el diseño nuevo muestra lo que entrega el servicio y guarda igual. Datos inventados. */
class PresupuestosPantallaTest {

    private final PresupuestoService servicio = mock(PresupuestoService.class);
    private PresupuestosController controlador;
    private Stage ventana;

    @BeforeEach
    void abrir() throws Exception {
        try {
            Platform.startup(() -> { });
        } catch (IllegalStateException e) {
            // JavaFX ya estaba encendido por otra prueba
        }
        Platform.setImplicitExit(false);
        LocalDate pasado = LocalDate.now().minusMonths(1);
        when(servicio.estadoDelMes(any())).thenAnswer(i ->
            i.<LocalDate>getArgument(0).getMonth() == pasado.getMonth()
                ? List.of(estado(1, "Ahorro", null, "700000"))
                : List.of(estado(1, "Ahorro", null, "4127520"), estado(2, "Arriendo", "1000000", "1000000"),
                    estado(3, "Beneficios", "1000000", "1200000"), estado(4, "Cafetería", "1000000", "799900"),
                    estado(5, "Dulces", "1000000", "800000"), estado(6, "Equipos", null, "0")));
        enPantalla(() -> {
            controlador = new PresupuestosController();
            ReflectionTestUtils.setField(controlador, "presupuestoService", servicio);
            FXMLLoader fxml = new FXMLLoader(getClass().getResource("/fxml/presupuestos.fxml"));
            fxml.setControllerFactory(t -> controlador);
            Parent raiz = fxml.load();
            ventana = new Stage();
            ventana.setX(-4000);
            ventana.setScene(new Scene(raiz, 1080, 590));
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
    void elResumenUsaLosMismosLimitesDelAviso() {
        assertThat(texto("lblConTope")).isEqualTo("4 de 6");
        assertThat(texto("lblUsoTotal")).isEqualTo("95 %");
        assertThat(texto("lblCerca")).isEqualTo("1");
        assertThat(texto("lblPasadas")).isEqualTo("2");
    }

    @Test
    void primeroLasMasUsadasYDespuesLasQueNoTienenTope() {
        assertThat(textos(".pre-nombre")).containsExactly(
            "Beneficios", "Arriendo", "Dulces", "Cafetería", "Ahorro", "Equipos");
        // 79,99 % todavía no llega al aviso: no debe decir 80
        assertThat(textos(".pre-uso")).containsExactly("120 % · Pasado", "100 % · Pasado",
            "80 % · Cerca del tope", "79 % · Bien");
        assertThat(textos(".pre-fila .label")).contains("-$ 200.000", "$ 4.127.520", "$ 200.100");
    }

    @Test
    void fijarUnTopeLoGuardaEnLaMismaFila() throws Exception {
        pulsar("Fijar tope", 0);
        assertThat(textos(".pre-edicion .label")).contains("Ahorro", "Mes pasado: $ 700.000");
        pulsar("Guardar", 0);
        assertThat(textos(".pre-edicion .label")).contains("Escribe un valor mayor que cero");
        verify(servicio, never()).fijarTope(any(), any());
        escribir("4500000");
        assertThat(campoTope().getText()).isEqualTo("4.500.000");
        pulsar("Guardar", 0);
        verify(servicio).fijarTope(1L, new BigDecimal("4500000"));
        assertThat(nodos(".pre-edicion")).isEmpty();
    }

    @Test
    void cambiarQuitarYCancelar() throws Exception {
        pulsar("Cambiar", 0);
        assertThat(campoTope().getText()).isEqualTo("1.000.000");
        pulsar("Cancelar", 0);
        assertThat(nodos(".pre-edicion")).isEmpty();
        verify(servicio, never()).quitarTope(any());
        pulsar("Cambiar", 1);
        pulsar("Quitar tope", 0);
        verify(servicio).quitarTope(2L);
        verify(servicio, never()).fijarTope(any(), any());
    }

    @Test
    void losFiltrosMuestranSoloSuGrupo() throws Exception {
        elegir("tglConTope");
        assertThat(textos(".pre-nombre")).hasSize(4).doesNotContain("Ahorro");
        elegir("tglSinTope");
        assertThat(textos(".pre-nombre")).containsExactly("Ahorro", "Equipos");
        elegir("tglSinTope");
        assertThat(this.<ToggleButton>campo("tglSinTope").isSelected()).isTrue();
    }

    private static EstadoPresupuesto estado(long id, String nombre, String tope, String gastado) {
        return new EstadoPresupuesto(id, nombre, tope == null ? null : new BigDecimal(tope), new BigDecimal(gastado));
    }

    private TextField campoTope() {
        return campo("campoTope");
    }

    private void escribir(String valor) throws Exception {
        enPantalla(() -> {
            campoTope().setText(valor);
            return null;
        });
    }

    private void elegir(String filtro) throws Exception {
        enPantalla(() -> {
            this.<ToggleButton>campo(filtro).fire();
            return null;
        });
    }

    private void pulsar(String boton, int cual) throws Exception {
        enPantalla(() -> {
            nodos(".button").stream().map(Button.class::cast).filter(b -> boton.equals(b.getText()))
                .skip(cual).findFirst().orElseThrow().fire();
            return null;
        });
    }

    private List<Node> nodos(String selector) {
        return List.copyOf(ventana.getScene().getRoot().lookupAll(selector));
    }

    private List<String> textos(String selector) {
        return nodos(selector).stream().map(n -> ((Labeled) n).getText()).toList();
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
        return tarea.get(20, TimeUnit.SECONDS);
    }
}
