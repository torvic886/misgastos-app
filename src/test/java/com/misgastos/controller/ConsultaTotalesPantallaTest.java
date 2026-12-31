package com.misgastos.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.misgastos.model.Categoria;
import com.misgastos.model.Gasto;
import com.misgastos.model.Subcategoria;
import com.misgastos.model.Usuario;
import com.misgastos.service.ConsultaExcelService;
import com.misgastos.service.ConsultaTotalesService;
import com.misgastos.service.ConsultaTotalesService.Fila;
import com.misgastos.service.ConsultaTotalesService.Resultado;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.Region;
import javafx.scene.text.Text;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

/** DEC-091: el diseño nuevo muestra lo que entrega el servicio y «Ver todas» deshace el doble clic. */
class ConsultaTotalesPantallaTest {

    private final ConsultaTotalesService servicio = mock(ConsultaTotalesService.class);
    private final Categoria personal = categoria(1L, "Talento Humano");
    private final Subcategoria nomina = subcategoria(11L, "Nómina inventada");
    private ConsultaTotalesController controlador;
    private Stage ventana;

    @BeforeEach
    void abrir() throws Exception {
        try {
            Platform.startup(() -> { });
        } catch (IllegalStateException e) {
            // JavaFX ya estaba encendido por otra prueba
        }
        Platform.setImplicitExit(false);
        when(servicio.categorias()).thenReturn(List.of(personal, categoria(2L, "Arrendamiento")));
        when(servicio.subcategorias(any())).thenReturn(List.of(nomina));
        when(servicio.usuarios()).thenReturn(List.of());
        when(servicio.consultar(any(), any())).thenReturn(resultado());
        enPantalla(() -> {
            controlador = new ConsultaTotalesController();
            ReflectionTestUtils.setField(controlador, "servicio", servicio);
            ReflectionTestUtils.setField(controlador, "excelService", mock(ConsultaExcelService.class));
            FXMLLoader fxml = new FXMLLoader(getClass().getResource("/fxml/consulta-totales.fxml"));
            fxml.setControllerFactory(t -> controlador);
            Parent raiz = fxml.load();
            ventana = new Stage();
            ventana.setX(-4000);
            ventana.setScene(new Scene(raiz, 1190, 570));
            ventana.getScene().getStylesheets().add(getClass().getResource("/css/styles.css").toExternalForm());
            ventana.show();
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
    void laFranjaMuestraLosValoresDelServicio() {
        assertThat(this.<Label>campo("lblTotal").getText().replace('\u00a0', ' ')).isEqualTo("$ 4.000.000");
        assertThat(this.<Label>campo("lblCantidad").getText()).isEqualTo("8");
        assertThat(this.<Label>campo("lblPromedio").getText().replace('\u00a0', ' ')).isEqualTo("$ 500.000");
    }

    @Test
    void laBarraVaEnProporcionALaFilaMayor() throws Exception {
        List<Double> anchos = enPantalla(() -> ventana.getScene().getRoot().lookupAll(".consulta-barra").stream()
                .map(n -> ((Region) n).getWidth()).sorted((a, b) -> Double.compare(b, a)).toList());
        assertThat(anchos).hasSize(5);
        assertThat(anchos.get(1) / anchos.get(0)).isBetween(0.48, 0.52);
    }

    @Test
    void lasFechasSeLeenCompletasEnElPanelAngosto() throws Exception {
        for (String nombre : List.of("dpDesde", "dpHasta")) {
            TextField editor = this.<DatePicker>campo(nombre).getEditor();
            double texto = enPantalla(() -> {
                Text medida = new Text("28/12/2026");
                medida.setFont(editor.getFont());
                return medida.getLayoutBounds().getWidth();
            });
            assertThat(editor.getWidth() - editor.getInsets().getLeft() - editor.getInsets().getRight())
                    .isGreaterThanOrEqualTo(texto);
        }
    }

    @Test
    void personaCabeEnElDetalle() {
        TableView<Gasto> tabla = campo("tblDetalle");
        double hastaPersona = tabla.getColumns().subList(0, 3).stream().mapToDouble(TableColumn::getWidth).sum();
        assertThat(tabla.getColumns().get(2)).isSameAs(campo("colPersona"));
        assertThat(hastaPersona).isLessThan(tabla.getWidth());
    }

    @Test
    void verTodasDeshaceVariosDoblesClicsSinTocarLosDemasFiltros() throws Exception {
        enPantalla(() -> {
            this.<TextField>campo("txtPersona").setText("Persona Uno");
            entrar(ConsultaTotalesService.AGRUPAR_CATEGORIA, fila("Talento Humano", 1, 1L, null, null));
            return null;
        });
        assertThat(this.<ComboBox<Categoria>>campo("cmbCategoria").getValue()).isSameAs(personal);
        enPantalla(() -> {
            entrar(ConsultaTotalesService.AGRUPAR_SUBCATEGORIA, fila("Nómina inventada", 1, 1L, 11L, null));
            entrar(ConsultaTotalesService.AGRUPAR_PRODUCTO, fila("Quincena", 1, null, null, "Quincena"));
            return null;
        });
        assertThat(this.<ComboBox<Subcategoria>>campo("cmbSubcategoria").getValue()).isSameAs(nomina);
        assertThat(this.<CheckBox>campo("chkExacto").isSelected()).isTrue();
        assertThat(this.<Button>campo("btnVerTodas").isVisible()).isTrue();

        enPantalla(() -> {
            controlador.handleVerTodas();
            return null;
        });
        assertThat(this.<ComboBox<Categoria>>campo("cmbCategoria").getValue().getId()).isNull();
        assertThat(this.<ComboBox<Subcategoria>>campo("cmbSubcategoria").getValue().getId()).isNull();
        assertThat(this.<TextField>campo("txtProducto").getText()).isEmpty();
        assertThat(this.<CheckBox>campo("chkExacto").isSelected()).isFalse();
        assertThat(this.<TextField>campo("txtPersona").getText()).isEqualTo("Persona Uno");
        assertThat(this.<Button>campo("btnVerTodas").isVisible()).isFalse();
    }

    @Test
    void cambiarLaCategoriaAManoQuitaVerTodasYPorMesNoSeEntra() throws Exception {
        enPantalla(() -> {
            entrar(ConsultaTotalesService.AGRUPAR_CATEGORIA, fila("Talento Humano", 1, 1L, null, null));
            ComboBox<Categoria> categorias = campo("cmbCategoria");
            categorias.setValue(categorias.getItems().get(2));
            return null;
        });
        assertThat(this.<Button>campo("btnVerTodas").isVisible()).isFalse();
        enPantalla(() -> {
            entrar(ConsultaTotalesService.AGRUPAR_MES, fila("Diciembre", 1, null, null, null));
            return null;
        });
        assertThat(this.<Button>campo("btnVerTodas").isVisible()).isFalse();
    }

    private void entrar(String agrupado, Fila fila) {
        ReflectionTestUtils.setField(controlador, "agrupadoActual", agrupado);
        ReflectionTestUtils.invokeMethod(controlador, "profundizar", fila);
    }

    private Resultado resultado() {
        List<Gasto> gastos = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            Usuario usuario = new Usuario();
            usuario.setUsername("usuario1");
            Gasto g = new Gasto();
            g.setFecha(LocalDate.of(2026, 12, 28 - i));
            g.setCategoria(categoria(3L, "Mantenimiento Activos"));
            g.setSubcategoria(nomina);
            g.setUsuario(usuario);
            g.setProducto("Arreglo inventado");
            g.setNombrePersona(i % 2 == 0 ? "Persona Uno Inventada" : null);
            g.setCantidad(1);
            g.setValorUnitario(new BigDecimal("500000"));
            g.setValorTotal(new BigDecimal("500000"));
            gastos.add(g);
        }
        return new Resultado(gastos, new BigDecimal("4000000"), 8, new BigDecimal("500000.00"), List.of(
                fila("Talento Humano", 40, 1L, null, null), fila("Arrendamiento", 20, 2L, null, null),
                fila("Beneficios Clientes", 18, 3L, null, null), fila("Insumos Operacion", 12, 4L, null, null),
                fila("Mantenimiento Activos", 10, 5L, null, null)), ConsultaTotalesService.AGRUPAR_CATEGORIA);
    }

    private static Fila fila(String nombre, double parte, Long categoria, Long subcategoria, String producto) {
        return new Fila(nombre, BigDecimal.valueOf((long) (parte * 40000)), 2, parte, categoria, subcategoria, producto);
    }

    private static Categoria categoria(Long id, String nombre) {
        Categoria c = new Categoria();
        c.setId(id);
        c.setNombre(nombre);
        return c;
    }

    private static Subcategoria subcategoria(Long id, String nombre) {
        Subcategoria s = new Subcategoria();
        s.setId(id);
        s.setNombre(nombre);
        return s;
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
