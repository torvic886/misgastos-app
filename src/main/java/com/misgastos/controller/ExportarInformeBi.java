package com.misgastos.controller;

import com.misgastos.diagnostico.CodigoError;
import com.misgastos.service.InformeBiService;
import com.misgastos.service.TableroBiService.Periodo;
import com.misgastos.util.AvisoExportacion;
import com.misgastos.util.Avisos;
import com.misgastos.util.NombreArchivo;
import java.io.File;
import java.util.function.Supplier;
import javafx.concurrent.Task;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.stage.Window;
import lombok.extern.slf4j.Slf4j;

/**
 * Botón «Exportar» de las pantallas de inteligencia de negocios (DEC-057): el mismo informe completo del mes o
 * quincena elegido, en PDF o Excel. Pregunta dónde guardarlo y lo arma fuera del hilo de la pantalla.
 */
@Slf4j
final class ExportarInformeBi {

    private ExportarInformeBi() {
    }

    /** Llena el menú del botón con «PDF» y «Excel». */
    static void configurar(MenuButton boton, InformeBiService servicio, Supplier<Periodo> periodo) {
        MenuItem pdf = new MenuItem("Informe completo en PDF");
        MenuItem excel = new MenuItem("Informe completo en Excel");
        pdf.setOnAction(e -> exportar(boton, servicio, periodo.get(), true));
        excel.setOnAction(e -> exportar(boton, servicio, periodo.get(), false));
        boton.getItems().setAll(pdf, excel);
    }

    static void exportar(Node dueno, InformeBiService servicio, Periodo periodo, boolean pdf) {
        if (periodo == null) {
            Avisos.mostrar(Alert.AlertType.INFORMATION, "Exportar informe", "Elija primero el mes o la quincena.");
            return;
        }
        Window ventana = dueno.getScene() == null ? null : dueno.getScene().getWindow();
        String extension = pdf ? "pdf" : "xlsx";
        File archivo = NombreArchivo.elegir(ventana, "Exportar informe de negocios a " + (pdf ? "PDF" : "Excel"),
                NombreArchivo.armar(InformeBiService.TITULO, periodo.etiqueta()), extension);
        if (archivo == null) {
            return;
        }
        dueno.setDisable(true);
        Task<Void> tarea = new Task<>() {
            @Override
            protected Void call() throws Exception {
                if (pdf) {
                    servicio.exportarPdf(periodo, archivo.getPath());
                } else {
                    servicio.exportarExcel(periodo, archivo.getPath());
                }
                return null;
            }
        };
        tarea.setOnSucceeded(e -> {
            dueno.setDisable(false);
            AvisoExportacion.mostrar(ventana, "Informe exportado",
                    InformeBiService.TITULO + "  ·  " + (pdf ? "PDF" : "Excel") + "  ·  " + periodo.etiqueta(), archivo);
        });
        tarea.setOnFailed(e -> {
            dueno.setDisable(false);
            log.error("No se pudo exportar el informe de negocios", tarea.getException());
            Avisos.mostrar(Alert.AlertType.ERROR, "No se pudo exportar",
                    "Revise que el archivo no esté abierto en otro programa.\n\n"
                            + CodigoError.texto(tarea.getException()));
        });
        Thread hilo = new Thread(tarea, "informe-bi");
        hilo.setDaemon(true);
        hilo.start();
    }
}
