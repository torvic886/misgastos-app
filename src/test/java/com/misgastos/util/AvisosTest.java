package com.misgastos.util;

import javafx.application.Platform;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * El aviso común queda igual que el que armaba cada pantalla: mismo tipo, título, sin cabecera,
 * mismo texto y los botones de siempre según el tipo. No se muestra en pantalla. Si el equipo no
 * puede iniciar JavaFX (sin pantalla), la prueba se omite.
 */
class AvisosTest {

    private static boolean javafx;

    @BeforeAll
    static void iniciarJavaFx() {
        try {
            Platform.startup(() -> { });
            javafx = true;
        } catch (IllegalStateException yaIniciado) {
            javafx = true;
        } catch (UnsupportedOperationException | Error sinPantalla) {
            javafx = false;
        }
    }

    @Test
    void armaElAvisoComoLoHacianLasPantallas() throws Exception {
        Alert a = enJavaFx(() -> Avisos.crear(Alert.AlertType.ERROR, "Error al guardar", "Texto sintético"));

        assertThat(a.getAlertType()).isEqualTo(Alert.AlertType.ERROR);
        assertThat(a.getTitle()).isEqualTo("Error al guardar");
        assertThat(a.getHeaderText()).isNull();
        assertThat(a.getContentText()).isEqualTo("Texto sintético");
        assertThat(a.getButtonTypes()).containsExactly(ButtonType.OK);
    }

    @Test
    void laConfirmacionTraeAceptarYCancelar() throws Exception {
        Alert a = enJavaFx(() -> Avisos.crear(Alert.AlertType.CONFIRMATION, "Vaciar papelera", "¿Seguro?"));

        assertThat(a.getButtonTypes()).containsExactly(ButtonType.OK, ButtonType.CANCEL);
    }

    @Test
    void esIgualAlArmadoDeAntes() throws Exception {
        for (Alert.AlertType tipo : new Alert.AlertType[] {
                Alert.AlertType.INFORMATION, Alert.AlertType.WARNING, Alert.AlertType.ERROR}) {
            Alert nuevo = enJavaFx(() -> Avisos.crear(tipo, "Título", "Mensaje"));
            Alert antes = enJavaFx(() -> {
                Alert alert = new Alert(tipo);
                alert.setTitle("Título");
                alert.setHeaderText(null);
                alert.setContentText("Mensaje");
                return alert;
            });
            assertThat(nuevo.getTitle()).isEqualTo(antes.getTitle());
            assertThat(nuevo.getHeaderText()).isEqualTo(antes.getHeaderText());
            assertThat(nuevo.getContentText()).isEqualTo(antes.getContentText());
            assertThat(nuevo.getButtonTypes()).isEqualTo(antes.getButtonTypes());
            assertThat(nuevo.getGraphic() == null).isEqualTo(antes.getGraphic() == null);
        }
    }

    private static <T> T enJavaFx(Supplier<T> accion) throws Exception {
        assumeTrue(javafx, "JavaFX no disponible en este equipo");
        CompletableFuture<T> resultado = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                resultado.complete(accion.get());
            } catch (Throwable t) {
                resultado.completeExceptionally(t);
            }
        });
        return resultado.get(10, TimeUnit.SECONDS);
    }
}
