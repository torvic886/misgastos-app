package com.misgastos.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.misgastos.MisGastosLauncher;
import com.misgastos.licencia.LicenciaService;
import com.misgastos.service.ControlPermisos;
import java.nio.file.Files;
import java.nio.file.Path;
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
import javafx.scene.layout.GridPane;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.test.util.ReflectionTestUtils;

/** DEC-099: la pantalla nueva conserva las nueve acciones. Usa una carpeta temporal y una licencia simulada. */
class RespaldoPantallaTest {

    @TempDir
    Path usuario;

    private final ControlPermisos permisos = mock(ControlPermisos.class);
    private final LicenciaService licencia = mock(LicenciaService.class);
    private final String carpetaReal = System.getProperty("user.home");
    private Path datos;
    private RespaldoController controlador;
    private Stage ventana;

    @BeforeEach
    void preparar() throws Exception {
        try {
            Platform.startup(() -> { });
        } catch (IllegalStateException e) {
            // JavaFX ya estaba encendido por otra prueba
        }
        Platform.setImplicitExit(false);
        // JavaFX extrae sus librerías en la carpeta del usuario: que lo haga antes de cambiarla por la temporal
        enPantalla(() -> {
            Stage primera = new Stage();
            primera.setX(-4000);
            primera.setScene(new Scene(new Label("a"), 50, 50));
            primera.show();
            primera.getScene().getRoot().snapshot(null, null);
            primera.close();
            return null;
        });
        System.setProperty("user.home", usuario.toString());
        datos = usuario.resolve("MisGastos");
        Files.createDirectories(datos.resolve("respaldos"));
        Files.write(datos.resolve("misgastos.db"), new byte[524288]);
        when(permisos.puedeAdministrar(any())).thenReturn(true);
        licencia(false);
    }

    @AfterEach
    void cerrar() throws Exception {
        System.setProperty("user.home", carpetaReal);
        if (ventana != null) {
            enPantalla(() -> {
                ventana.close();
                return null;
            });
        }
    }

    @Test
    void conservaLasNueveAcciones() throws Exception {
        abrir(1000);
        List<String> botones = ventana.getScene().getRoot().lookupAll(".button").stream()
            .map(n -> ((Button) n).getText()).toList();
        assertThat(botones).containsExactlyInAnyOrder("Cancelar importación", "Exportar copia", "Importar copia…",
            "Importar Excel", "Exportar Excel", "Borrar lecturas…", "Abrir carpeta de datos",
            "Abrir carpeta de respaldos", "Activar / renovar");
    }

    @Test
    void elEstadoDistingueSiLaCopiaDeHoyEstaHecha() throws Exception {
        abrir(1000);
        assertThat(texto("lblEstado")).startsWith("Falta la copia");
        assertThat(texto("lblRespaldos")).isEqualTo("Ninguna");
        copia(LocalDate.now().minusDays(1));
        actualizar();
        assertThat(texto("lblEstado")).startsWith("Falta la copia");
        copia(LocalDate.now());
        Files.createFile(datos.resolve("respaldos/antes-de-importar_" + LocalDate.now() + "_08-00-00.db"));
        actualizar();
        assertThat(texto("lblEstado")).isEqualTo("La copia de hoy está hecha");
        assertThat(texto("lblRespaldos")).isEqualTo("2");
        assertThat(texto("lblTamano")).isEqualTo("0,50 MB");
        assertThat(visible("btnCancelarPendiente")).isFalse();
    }

    @Test
    void laImportacionPendienteSaleArribaYSePuedeCancelar() throws Exception {
        copia(LocalDate.now());
        Path pendiente = Files.createFile(datos.resolve(MisGastosLauncher.ARCHIVO_IMPORTACION));
        abrir(1000);
        assertThat(texto("lblEstado")).isEqualTo("Hay una copia lista para aplicar");
        assertThat(visible("btnCancelarPendiente")).isTrue();
        enPantalla(() -> {
            controlador.handleCancelarPendiente();
            return null;
        });
        assertThat(pendiente).doesNotExist();
        assertThat(texto("lblEstado")).isEqualTo("La copia de hoy está hecha");
    }

    @Test
    void sinPermisoNoSaleBorrarLecturas() throws Exception {
        when(permisos.puedeAdministrar(any())).thenReturn(false);
        abrir(1000);
        assertThat(visible("btnBorrarLecturas")).isFalse();
        assertThat(visible("filaBorrarLecturas")).isFalse();
    }

    @Test
    void laLicenciaMuestraElPlazoYSoloAvisaSiLaGuardadaNoSirve() throws Exception {
        abrir(1000);
        assertThat(texto("lblLicencia")).contains("te quedan 19 día(s)", "18/01/2027");
        assertThat(visible("lblLicenciaAviso")).isFalse();
        licencia(true);
        enPantalla(() -> {
            ReflectionTestUtils.invokeMethod(controlador, "actualizarLicencia");
            return null;
        });
        assertThat(visible("lblLicenciaAviso")).isTrue();
    }

    @Test
    void conLaVentanaAngostaLaInformacionPasaDebajo() throws Exception {
        abrir(1000);
        assertThat(GridPane.getColumnIndex(this.<Node>campo("boxInformacion"))).isEqualTo(1);
        enPantalla(() -> {
            ventana.setWidth(700);
            return null;
        });
        Thread.sleep(200);
        assertThat(enPantalla(() -> GridPane.getRowIndex(this.<Node>campo("boxInformacion")))).isEqualTo(1);
    }

    private void licencia(boolean guardadaNoSirve) {
        when(licencia.evaluar()).thenReturn(new LicenciaService.Resultado(LicenciaService.Estado.PRUEBA, 19, "",
            LocalDate.of(2027, 1, 18), guardadaNoSirve));
    }

    private void copia(LocalDate dia) throws Exception {
        Files.createFile(datos.resolve("respaldos/misgastos_" + dia + "_08-00-00.db"));
    }

    private void actualizar() throws Exception {
        enPantalla(() -> {
            ReflectionTestUtils.invokeMethod(controlador, "actualizarResumen");
            return null;
        });
    }

    private void abrir(double ancho) throws Exception {
        enPantalla(() -> {
            controlador = new RespaldoController();
            ReflectionTestUtils.setField(controlador, "controlPermisos", permisos);
            ReflectionTestUtils.setField(controlador, "licenciaService", licencia);
            FXMLLoader fxml = new FXMLLoader(getClass().getResource("/fxml/respaldo.fxml"));
            fxml.setControllerFactory(t -> controlador);
            Parent raiz = fxml.load();
            ventana = new Stage();
            ventana.setX(-4000);
            ventana.setScene(new Scene(raiz, ancho, 590));
            ventana.getScene().getStylesheets().add(getClass().getResource("/css/styles.css").toExternalForm());
            ventana.show();
            return null;
        });
    }

    private boolean visible(String nombre) {
        return this.<Node>campo(nombre).isVisible();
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
