package com.misgastos.controller;

import com.misgastos.diagnostico.CodigoError;
import com.misgastos.service.MaestrosExcelService;
import com.misgastos.util.AvisoExportacion;
import com.misgastos.util.Avisos;
import com.misgastos.util.NombreArchivo;
import java.io.File;
import java.time.LocalDate;
import java.util.function.Function;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.scene.control.*;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.stage.Window;
import lombok.extern.slf4j.Slf4j;

/** Ventanas de exportar e importar empleados y horarios. */
@Slf4j
final class MaestrosExcelDialogo {

    private MaestrosExcelDialogo() {
    }

    static void exportar(Window ventana, String hoja, MaestrosExcelService servicio) {
        File archivo = NombreArchivo.elegir(ventana, "Exportar " + hoja,
                NombreArchivo.armar(hoja, LocalDate.now().toString()), "xlsx");
        if (archivo == null) {
            return;
        }
        try {
            int n = servicio.exportar(hoja, archivo);
            AvisoExportacion.mostrar(ventana, hoja + " exportados", n + " registros  \u00b7  Excel", archivo);
        } catch (Exception e) {
            log.error("No se pudo exportar", e);
            Avisos.mostrar(Alert.AlertType.ERROR, "No se pudo exportar", CodigoError.texto(e));
        }
    }

    static void importar(Window ventana, String hoja, MaestrosExcelService servicio, Runnable recargar) {
        FileChooser selector = new FileChooser();
        selector.setTitle("Importar " + hoja);
        selector.getExtensionFilters().add(new FileChooser.ExtensionFilter("Libro de Excel (*.xlsx)", "*.xlsx"));
        File archivo = selector.showOpenDialog(ventana);
        if (archivo == null) {
            return;
        }
        try {
            var revision = servicio.revisar(hoja, archivo);
            if (!revision.errores().isEmpty()) {
                Avisos.mostrar(Alert.AlertType.ERROR, "No se import\u00f3 nada",
                        String.join("\n", revision.errores().stream().limit(10).toList()));
                return;
            }
            long nuevos = revision.filas().stream().filter(f -> f.resultado().equals("Nuevo")).count();
            long distintos = revision.filas().stream().filter(f -> f.resultado().equals("Distinto")).count();

            TableView<MaestrosExcelService.Fila> tabla = new TableView<>(
                    FXCollections.observableArrayList(revision.filas()));
            columna(tabla, "Nombre", 200, MaestrosExcelService.Fila::nombre);
            columna(tabla, "Resultado", 90, MaestrosExcelService.Fila::resultado);
            columna(tabla, "Qu\u00e9 cambia", 380, MaestrosExcelService.Fila::cambios);
            tabla.setPrefSize(690, 320);

            Dialog<ButtonType> dialogo = new Dialog<>();
            dialogo.setTitle("Revisar antes de importar");
            dialogo.initOwner(ventana);
            dialogo.getDialogPane().getStylesheets().add(
                    MaestrosExcelDialogo.class.getResource("/css/styles.css").toExternalForm());
            dialogo.getDialogPane().setContent(new VBox(10, new Label(nuevos + " nuevos  \u00b7  " + distintos
                    + " distintos  \u00b7  " + (revision.filas().size() - nuevos - distintos) + " iguales"), tabla));
            ButtonType cancelar = new ButtonType("Cancelar", ButtonBar.ButtonData.CANCEL_CLOSE);
            ButtonType todo = new ButtonType("Importar y reemplazar", ButtonBar.ButtonData.OTHER);
            ButtonType soloNuevos = new ButtonType("Importar solo nuevos", ButtonBar.ButtonData.OTHER);
            dialogo.getDialogPane().getButtonTypes().add(cancelar);
            if (distintos > 0) {
                dialogo.getDialogPane().getButtonTypes().add(todo);
            }
            if (nuevos > 0) {
                dialogo.getDialogPane().getButtonTypes().add(soloNuevos);
            }
            ButtonType respuesta = dialogo.showAndWait().orElse(cancelar);
            if (respuesta != todo && respuesta != soloNuevos) {
                return;
            }
            int n = servicio.importar(revision.filas(), respuesta == todo);
            recargar.run();
            Avisos.mostrar(Alert.AlertType.INFORMATION, "Importaci\u00f3n terminada", n + " registros guardados");
        } catch (Exception e) {
            log.error("No se pudo importar", e);
            Avisos.mostrar(Alert.AlertType.ERROR, "No se import\u00f3 nada", CodigoError.texto(e));
        }
    }

    private static <T> void columna(TableView<T> tabla, String titulo, double ancho, Function<T, String> valor) {
        TableColumn<T, String> c = new TableColumn<>(titulo);
        c.setPrefWidth(ancho);
        c.setCellValueFactory(d -> new SimpleStringProperty(valor.apply(d.getValue())));
        tabla.getColumns().add(c);
    }
}