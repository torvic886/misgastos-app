package com.misgastos.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.misgastos.controller.ReportesBilleterosController.ReporteRow;
import com.misgastos.service.ReporteBilleteroService;
import com.misgastos.service.ReporteBilleteroService.FilaVista;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Orientation;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollBar;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

/** DEC-089: el diseño nuevo muestra los mismos valores que entrega el servicio. */
class ReportesBilleterosPantallaTest {

    private static final LocalDate HOY = LocalDate.now();

    private final ReporteBilleteroService servicio = mock(ReporteBilleteroService.class);
    private ReportesBilleterosController controlador;
    private Stage ventana;

    @BeforeEach
    void abrir() throws Exception {
        try {
            Platform.startup(() -> { });
        } catch (IllegalStateException e) {
            // JavaFX ya estaba encendido por otra prueba
        }
        Platform.setImplicitExit(false);
        when(servicio.vistaPreviaMensual(any(), any())).thenReturn(List.of(
                fila("ENERO", 190_000_000, 150_000_000, 18_000_000, 6_000_000, 3_000_000),
                fila("FEBRERO", 90_000_000, 95_000_000, 17_000_000, 5_000_000, 2_000_000)));
        when(servicio.vistaPreviaDiario(any(), any())).thenReturn(List.of(
                fila("01/12/2026", 20_000_000, 15_000_000, 1_000_000, 0, 0),
                fila("02/12/2026", 38_000_000, 34_000_000, 2_000_000, 500_000, 0)));
        enPantalla(() -> {
            controlador = new ReportesBilleterosController();
            ReflectionTestUtils.setField(controlador, "reporteService", servicio);
            FXMLLoader fxml = new FXMLLoader(getClass().getResource("/fxml/reportes-billeteros.fxml"));
            fxml.setControllerFactory(t -> controlador);
            Parent raiz = fxml.load();
            ventana = new Stage();
            ventana.setX(-4000);
            ventana.setScene(new Scene(raiz, 1070, 590));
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
    void abreConElAnioPorMesYSumaLasFilas() {
        verify(servicio).vistaPreviaMensual(HOY.withDayOfYear(1), HOY);
        assertThat(filas()).extracting(ReporteRow::getPeriodo).containsExactly(
                "Enero " + HOY.getYear(), "Febrero " + HOY.getYear(), "Total");
        assertThat(texto("lblCantidad")).isEqualTo("2 meses");
        assertThat(cifras("lblTotalBilletero")).isEqualTo(280_000_000);
        assertThat(cifras("lblTotalPremios")).isEqualTo(245_000_000);
        assertThat(cifras("lblTotalGastos")).isEqualTo(51_000_000);
        assertThat(cifras("lblUtilidadTotal")).isEqualTo(-16_000_000);
        assertThat(filas().get(2).getValores().diferencia()).isEqualTo(35_000_000);
    }

    @Test
    void porDiaElTotalEsLaUltimaFilaPorqueYaVieneAcumulada() throws Exception {
        llamar("handlePorDia");
        verify(servicio).vistaPreviaDiario(HOY.withDayOfMonth(1), HOY);
        assertThat(filas()).extracting(ReporteRow::getPeriodo)
                .containsExactly("01/12/2026", "02/12/2026", "Total al 02/12/2026");
        assertThat(cifras("lblTotalBilletero")).isEqualTo(38_000_000);
        assertThat(cifras("lblUtilidadTotal")).isEqualTo(1_500_000);
    }

    @Test
    void cambiarUnaFechaVuelveACargarYCadaVistaRecuerdaLasSuyas() throws Exception {
        LocalDate desde = HOY.withDayOfYear(1).minusYears(1);
        poner("dpMensualInicio", desde);
        verify(servicio).vistaPreviaMensual(desde, HOY);
        llamar("handlePorDia");
        llamar("handlePorMes");
        assertThat(this.<DatePicker>campo("dpMensualInicio").getValue()).isEqualTo(desde);
        llamar("handlePeriodoActual");
        assertThat(this.<DatePicker>campo("dpMensualInicio").getValue()).isEqualTo(HOY.withDayOfYear(1));
    }

    @Test
    void avisaConFechasAlRevesOConUnMesAMedias() throws Exception {
        assertThat(aviso()).isNull();
        poner("dpMensualInicio", HOY.withDayOfYear(1).minusYears(1).plusDays(9));
        assertThat(aviso()).contains("mes a medias");
        poner("dpMensualInicio", HOY.plusDays(1));
        assertThat(aviso()).contains("posterior");
        assertThat(filas()).isEmpty();
        assertThat(cifras("lblTotalBilletero")).isZero();
        poner("dpMensualInicio", null);
        assertThat(aviso()).contains("dos fechas");
    }

    @Test
    void alOrdenarElTotalSigueAlFinalYSePuedeVolver() throws Exception {
        TableView<ReporteRow> tabla = campo("tblVistaPrevia");
        TableColumn<ReporteRow, String> billetero = campo("colBilletero");
        enPantalla(() -> {
            tabla.getSortOrder().setAll(List.of(billetero));
            return null;
        });
        assertThat(filas()).extracting(ReporteRow::getOrden).containsExactly(1, 0, 2);
        enPantalla(() -> {
            tabla.getSortOrder().clear();
            return null;
        });
        assertThat(filas()).extracting(ReporteRow::getOrden).containsExactly(0, 1, 2);
    }

    @Test
    void enVentanaAngostaSePuedeDesplazarHastaLaUtilidad() throws Exception {
        assertThat(barraHorizontal()).isFalse();
        enPantalla(() -> {
            ventana.setWidth(900);
            return null;
        });
        Thread.sleep(400);
        assertThat(barraHorizontal()).isTrue();
        enPantalla(() -> {
            ventana.setWidth(1200);
            return null;
        });
        Thread.sleep(400);
        assertThat(barraHorizontal()).isFalse();
    }

    private boolean barraHorizontal() throws Exception {
        return enPantalla(() -> this.<TableView<ReporteRow>>campo("tblVistaPrevia").lookupAll(".scroll-bar").stream()
                .map(ScrollBar.class::cast)
                .anyMatch(b -> b.getOrientation() == Orientation.HORIZONTAL && b.isVisible()));
    }

    private static FilaVista fila(String periodo, long bill, long premios, long local, long manuel, long inversion) {
        long gastos = local + manuel + inversion;
        return new FilaVista(periodo, bill, premios, bill - premios, local, manuel, inversion, gastos,
                bill - premios - gastos);
    }

    private List<ReporteRow> filas() {
        return List.copyOf(this.<TableView<ReporteRow>>campo("tblVistaPrevia").getItems());
    }

    private String aviso() {
        Label aviso = campo("lblAviso");
        return aviso.isVisible() ? aviso.getText() : null;
    }

    private String texto(String etiqueta) {
        return this.<Label>campo(etiqueta).getText();
    }

    private long cifras(String etiqueta) {
        return Long.parseLong(texto(etiqueta).replaceAll("[^0-9-]", ""));
    }

    private void poner(String selector, LocalDate fecha) throws Exception {
        enPantalla(() -> {
            this.<DatePicker>campo(selector).setValue(fecha);
            return null;
        });
    }

    private void llamar(String metodo) throws Exception {
        enPantalla(() -> ReflectionTestUtils.invokeMethod(controlador, metodo));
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
