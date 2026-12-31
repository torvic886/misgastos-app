package com.misgastos.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import com.misgastos.model.Categoria;
import com.misgastos.model.Gasto;
import com.misgastos.model.Usuario;
import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.collections.ObservableList;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.util.ReflectionTestUtils;

/** DEC-090: cambia cómo se ven las columnas de Mis Gastos, no los valores que se copian y se filtran. */
class ColumnasMisGastosTest {

    private RegistroGastoController controlador;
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
            FXMLLoader fxml = new FXMLLoader(getClass().getResource("/fxml/registro-gasto.fxml"));
            fxml.setControllerFactory(t -> controlador);
            ventana = new Stage();
            ventana.setX(-4000);
            ventana.setScene(new Scene(fxml.load(), 1078, 590));
            ventana.getScene().getStylesheets().add(getClass().getResource("/css/styles.css").toExternalForm());
            ventana.show();
            ObservableList<Gasto> gastos = campo("gastosMaestro");
            gastos.setAll(gasto("Bono inventado", "10000"), gasto("Producto con centavos", "2500.50"));
            ReflectionTestUtils.invokeMethod(controlador, "aplicarFiltros");
            return null;
        });
        Thread.sleep(500);
    }

    @AfterEach
    void cerrar() throws Exception {
        enPantalla(() -> {
            ventana.close();
            return null;
        });
    }

    @Test
    void elTotalQuedaALaVistaDespuesDelValor() {
        TableView<Gasto> tabla = campo("tblUltimosGastos");
        assertThat(tabla.getColumns()).containsExactly(columna("colFecha"), columna("colHora"),
                columna("colProducto"), columna("colCategoria"), columna("colCantidad"), columna("colValorUnitario"),
                columna("colTotal"), columna("colUsuario"), columna("colBeneficiario"));
        double hastaTotal = tabla.getColumns().subList(0, 7).stream().mapToDouble(TableColumn::getWidth).sum();
        assertThat(hastaTotal).isLessThan(tabla.getWidth() - 20);
    }

    @Test
    void seVeDistintoPeroElValorDeLaCeldaEsElMismo() throws Exception {
        assertThat(visible("colFecha", 0)).isEqualTo("28/12/2026");
        assertThat(visible("colHora", 0)).isEqualTo("12:39");
        assertThat(visible("colValorUnitario", 0).replace('\u00a0', ' ')).isEqualTo("$ 10.000");
        assertThat(visible("colTotal", 1).replace('\u00a0', ' ')).isEqualTo("$ 2.500,50");
        assertThat(columna("colFecha").getCellData(0)).isEqualTo(LocalDate.of(2026, 12, 28));
        assertThat(columna("colHora").getCellData(0)).isEqualTo("12:39:51");
        assertThat(columna("colTotal").getCellData(0)).isEqualTo(new BigDecimal("10000"));
    }

    @Test
    void losFiltrosEscribenLaFechaYElValorComoLaTabla() {
        assertThat(etiqueta("colFecha", "2026-12-28")).isEqualTo("28/12/2026");
        assertThat(etiqueta("colTotal", "$ 10.000,00")).isEqualTo("$ 10.000");
        assertThat(etiqueta("colTotal", "$ 2.500,50")).isEqualTo("$ 2.500,50");
        assertThat(etiqueta("colProducto", "Bono inventado")).isEqualTo("Bono inventado");
        assertThat(etiqueta("colBeneficiario", "")).isEqualTo("(vacío)");
    }

    private String etiqueta(String columna, String valor) {
        return ReflectionTestUtils.invokeMethod(controlador, "etiquetaFiltro", columna(columna), valor);
    }

    private String visible(String columna, int fila) throws Exception {
        return enPantalla(() -> this.<TableView<Gasto>>campo("tblUltimosGastos").lookupAll(".table-cell").stream()
                .filter(TableCell.class::isInstance).map(n -> (TableCell<?, ?>) n)
                .filter(c -> c.getTableColumn() == columna(columna) && c.getIndex() == fila && !c.isEmpty())
                .findFirst().orElseThrow().getText());
    }

    private TableColumn<Gasto, ?> columna(String nombre) {
        return campo(nombre);
    }

    private static Gasto gasto(String producto, String valor) {
        Categoria categoria = new Categoria();
        categoria.setNombre("Categoría inventada");
        Usuario usuario = new Usuario();
        usuario.setUsername("usuario1");
        Gasto g = new Gasto();
        g.setFecha(LocalDate.of(2026, 12, 28));
        g.setHora(LocalTime.of(12, 39, 51));
        g.setCategoria(categoria);
        g.setUsuario(usuario);
        g.setProducto(producto);
        g.setCantidad(1);
        g.setValorUnitario(new BigDecimal(valor));
        g.setValorTotal(new BigDecimal(valor));
        return g;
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
