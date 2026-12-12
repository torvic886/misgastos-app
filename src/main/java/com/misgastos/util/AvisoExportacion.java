package com.misgastos.util;

import java.awt.Desktop;
import java.io.File;
import java.util.Optional;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.SVGPath;
import javafx.stage.StageStyle;
import javafx.stage.Window;
import lombok.extern.slf4j.Slf4j;
import java.util.Locale;

/**
 * Aviso común al terminar una exportación (DEC-023): «Informe exportado», qué se exportó,
 * el nombre del archivo, la carpeta y el tamaño, con «Abrir archivo», «Abrir carpeta» y «Cerrar».
 * Reemplaza el mensaje «Éxito» con la ruta completa cortada.
 */
@Slf4j
public final class AvisoExportacion {

    private static final String ICONO_CHECK =
        "M12 2C6.48 2 2 6.48 2 12s4.48 10 10 10 10-4.48 10-10S17.52 2 12 2zm-2 15-5-5 1.41-1.41L10 14.17l7.59-7.59L19 8l-9 9z";
    private static final String ICONO_EXCEL =
        "M14 2H6c-1.1 0-2 .9-2 2v16c0 1.1.9 2 2 2h12c1.1 0 2-.9 2-2V8l-6-6zm-1.5 15-1.5-2.4L9.5 17H8l2.25-3.5L8 10h1.5l1.5 2.4 1.5-2.4H14l-2.25 3.5L14 17h-1.5zM13 9V3.5L18.5 9H13z";
    private static final String ICONO_PDF =
        "M14 2H6c-1.1 0-2 .9-2 2v16c0 1.1.9 2 2 2h12c1.1 0 2-.9 2-2V8l-6-6zm2 16H8v-2h8v2zm0-4H8v-2h8v2zm-3-5V3.5L18.5 9H13z";

    private static final String ICONO_CARPETA =
        "M10 4H4c-1.1 0-2 .9-2 2v12c0 1.1.9 2 2 2h16c1.1 0 2-.9 2-2V8c0-1.1-.9-2-2-2h-8l-2-2z";

    private AvisoExportacion() {
    }

    /**
     * @param ventana dueña del aviso (puede ser null)
     * @param titulo  por ejemplo «Informe exportado» o «Calendario exportado»
     * @param detalle qué se exportó, por ejemplo «Consolidado por cliente · Excel · noviembre 2026»
     * @param archivo el archivo ya guardado
     */
    public static void mostrar(Window ventana, String titulo, String detalle, File archivo) {
        Alert aviso = new Alert(Alert.AlertType.NONE);
        aviso.setTitle(titulo);
        aviso.setHeaderText(null);
        aviso.setGraphic(null);
        VBox contenido = contenido(titulo, detalle, archivo);
        mostrarEn(aviso, ventana, contenido, archivo);
    }

    /**
     * Check verde, título, detalle y la ficha del archivo, sin botones: para mostrar el mismo aviso
     * dentro de una ventana que ya está abierta (sin abrir otra encima).
     */
    public static VBox contenido(String titulo, String detalle, File archivo) {
        HBox cabecera = cabecera(titulo, detalle);
        // Ficha del archivo: ícono, nombre y "carpeta · tamaño"
        boolean excel = archivo.getName().toLowerCase().endsWith(".xlsx");
        SVGPath icono = new SVGPath();
        icono.setContent(excel ? ICONO_EXCEL : ICONO_PDF);
        icono.getStyleClass().add(excel ? "export-icono-excel" : "export-icono-pdf");
        StackPane cuadro = new StackPane(icono);
        cuadro.getStyleClass().add(excel ? "export-cuadro-excel" : "export-cuadro-pdf");
        cuadro.setMinSize(36, 36);
        cuadro.setMaxSize(36, 36);

        Label lblNombre = new Label(archivo.getName());
        lblNombre.getStyleClass().add("export-nombre");
        lblNombre.setMaxWidth(330);
        File carpeta = archivo.getAbsoluteFile().getParentFile();
        Label lblCarpeta = new Label((carpeta != null ? nombreCarpeta(carpeta) : "") + "  ·  " + tamano(archivo));
        lblCarpeta.getStyleClass().add("export-carpeta");
        lblCarpeta.setMaxWidth(330);
        VBox datos = new VBox(1, lblNombre, lblCarpeta);
        Tooltip.install(datos, new Tooltip(archivo.getAbsolutePath()));
        datos.setAlignment(Pos.CENTER_LEFT);
        HBox ficha = new HBox(10, cuadro, datos);
        ficha.setAlignment(Pos.CENTER_LEFT);
        ficha.getStyleClass().add("export-ficha");

        VBox contenido = new VBox(14, cabecera, ficha);
        contenido.setPadding(new Insets(6, 10, 2, 6));
        return contenido;
    }

    /** Círculo verde con el check, título y detalle. */
    private static HBox cabecera(String titulo, String detalle) {
        SVGPath check = new SVGPath();
        check.setContent(ICONO_CHECK);
        check.getStyleClass().add("export-ok-icono");
        StackPane circulo = new StackPane(check);
        circulo.getStyleClass().add("export-ok-circulo");
        circulo.setMinSize(48, 48);
        circulo.setMaxSize(48, 48);

        Label lblTitulo = new Label(titulo);
        lblTitulo.getStyleClass().add("export-titulo");
        Label lblDetalle = new Label(detalle == null ? "" : detalle);
        lblDetalle.getStyleClass().add("export-detalle");
        lblDetalle.setWrapText(true);
        VBox textos = new VBox(2, lblTitulo, lblDetalle);
        textos.setAlignment(Pos.CENTER_LEFT);
        HBox cabecera = new HBox(14, circulo, textos);
        cabecera.setAlignment(Pos.CENTER_LEFT);
        return cabecera;
    }

    /**
     * Aviso al guardar varios archivos en una carpeta (por ejemplo los recibos): la ficha es la carpeta,
     * con «Abrir carpeta» y «Cerrar». Usar una ventana principal como dueña: dentro de otra ventana modal
     * el aviso puede quedar detrás.
     */
    public static void mostrarCarpeta(Window ventana, String titulo, String detalle, File carpeta, int archivos) {
        Alert aviso = new Alert(Alert.AlertType.NONE);
        aviso.setTitle(titulo);
        aviso.setHeaderText(null);
        aviso.setGraphic(null);
        VBox contenido = contenidoCarpeta(titulo, detalle, carpeta, archivos);

        ButtonType abrirCarpeta = new ButtonType("Abrir carpeta", ButtonBar.ButtonData.OK_DONE);
        ButtonType cerrar = new ButtonType("Cerrar", ButtonBar.ButtonData.CANCEL_CLOSE);
        aviso.getButtonTypes().setAll(cerrar, abrirCarpeta);
        preparar(aviso, ventana, contenido, cerrar);
        Optional<ButtonType> respuesta = aviso.showAndWait();
        if (respuesta.isPresent() && respuesta.get() == abrirCarpeta) {
            abrirLaCarpeta(carpeta, ventana);
        }
    }

    /** Check, título, detalle y la ficha de la carpeta, sin botones: para mostrarlo dentro de otra ventana. */
    public static VBox contenidoCarpeta(String titulo, String detalle, File carpeta, int archivos) {
        SVGPath icono = new SVGPath();
        icono.setContent(ICONO_CARPETA);
        icono.getStyleClass().add("export-icono-pdf");
        StackPane cuadro = new StackPane(icono);
        cuadro.getStyleClass().add("export-cuadro-pdf");
        cuadro.setMinSize(36, 36);
        cuadro.setMaxSize(36, 36);
        Label lblNombre = new Label(nombreCarpeta(carpeta));
        lblNombre.getStyleClass().add("export-nombre");
        lblNombre.setMaxWidth(330);
        Label lblCantidad = new Label(archivos + (archivos == 1 ? " archivo PDF" : " archivos PDF"));
        lblCantidad.getStyleClass().add("export-carpeta");
        VBox datos = new VBox(1, lblNombre, lblCantidad);
        Tooltip.install(datos, new Tooltip(carpeta.getAbsolutePath()));
        datos.setAlignment(Pos.CENTER_LEFT);
        HBox ficha = new HBox(10, cuadro, datos);
        ficha.setAlignment(Pos.CENTER_LEFT);
        ficha.getStyleClass().add("export-ficha");
        VBox contenido = new VBox(14, cabecera(titulo, detalle), ficha);
        contenido.setPadding(new Insets(6, 10, 2, 6));
        return contenido;
    }

    /** Abre el Explorador en la carpeta (no en un archivo). */
    public static void abrirLaCarpeta(File carpeta, Window ventana) {
        try {
            new ProcessBuilder("explorer.exe", carpeta.getAbsolutePath()).start();
        } catch (Exception e) {
            log.warn("No se pudo abrir la carpeta exportada", e);
            noSePudo(ventana, "No se pudo abrir la carpeta.");
        }
    }

    private static void mostrarEn(Alert aviso, Window ventana, VBox contenido, File archivo) {

        ButtonType abrir = new ButtonType("Abrir archivo", ButtonBar.ButtonData.OK_DONE);
        ButtonType abrirCarpeta = new ButtonType("Abrir carpeta", ButtonBar.ButtonData.OTHER);
        ButtonType cerrar = new ButtonType("Cerrar", ButtonBar.ButtonData.CANCEL_CLOSE);
        aviso.getButtonTypes().setAll(abrirCarpeta, cerrar, abrir);
        preparar(aviso, ventana, contenido, cerrar);

        Optional<ButtonType> respuesta = aviso.showAndWait();
        if (respuesta.isPresent() && respuesta.get() == abrir) {
            abrirArchivo(archivo, ventana);
        } else if (respuesta.isPresent() && respuesta.get() == abrirCarpeta) {
            abrirCarpeta(archivo, ventana);
        }
    }

    /** Estilo de tarjeta sin barra de Windows, Esc cierra y la ventana dueña. */
    private static void preparar(Alert aviso, Window ventana, VBox contenido, ButtonType cerrar) {

        DialogPane panel = aviso.getDialogPane();
        panel.getStylesheets().add(AvisoExportacion.class.getResource("/css/styles.css").toExternalForm());
        panel.getStyleClass().addAll("auth-dialog", "export-dialog");
        panel.setContent(contenido);
        panel.setPrefWidth(470);

        // Tarjeta sin la barra de Windows, como el resto de los avisos; Esc cierra
        aviso.initStyle(StageStyle.TRANSPARENT);
        panel.getScene().setFill(Color.TRANSPARENT);
        panel.addEventHandler(KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() == KeyCode.ESCAPE) {
                aviso.setResult(cerrar);
                aviso.close();
            }
        });
        if (ventana != null) {
            aviso.initOwner(ventana);
        }
    }

    /** Abre el archivo con el programa predeterminado (Excel, lector de PDF), sin congelar la pantalla. */
    public static void abrirArchivo(File archivo, Window ventana) {
        Thread hilo = new Thread(() -> {
            try {
                if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.OPEN)) {
                    Desktop.getDesktop().open(archivo);
                } else {
                    new ProcessBuilder("cmd", "/c", "start", "\"\"", archivo.getAbsolutePath()).start();
                }
            } catch (Exception e) {
                log.warn("No se pudo abrir el archivo exportado", e);
                Platform.runLater(() -> noSePudo(ventana, "No se pudo abrir el archivo. Ábrelo desde su carpeta."));
            }
        }, "abrir-exportacion");
        hilo.setDaemon(true);
        hilo.start();
    }

    /** Abre el Explorador de Windows con el archivo ya seleccionado. */
    public static void abrirCarpeta(File archivo, Window ventana) {
        try {
            new ProcessBuilder("explorer.exe", "/select,", archivo.getAbsolutePath()).start();
        } catch (Exception e) {
            log.warn("No se pudo abrir la carpeta del archivo exportado", e);
            noSePudo(ventana, "No se pudo abrir la carpeta.");
        }
    }

    private static void noSePudo(Window ventana, String mensaje) {
        Alert alerta = new Alert(Alert.AlertType.WARNING, mensaje);
        alerta.setHeaderText(null);
        if (ventana != null) {
            alerta.initOwner(ventana);
        }
        alerta.show();
    }

    /** «Escritorio», «Documentos» o el nombre de la carpeta. */
    private static String nombreCarpeta(File carpeta) {
        String nombre = carpeta.getName();
        if ("Desktop".equalsIgnoreCase(nombre)) {
            return "Escritorio";
        }
        if ("Documents".equalsIgnoreCase(nombre)) {
            return "Documentos";
        }
        if ("Downloads".equalsIgnoreCase(nombre)) {
            return "Descargas";
        }
        return nombre.isEmpty() ? carpeta.getAbsolutePath() : nombre;
    }

    static String tamano(File archivo) {
        long bytes = archivo.length();
        if (bytes < 1024) {
            return bytes + " B";
        }
        if (bytes < 1024 * 1024) {
            return Math.round(bytes / 1024.0) + " KB";
        }
        return String.format(Locale.forLanguageTag("es-CO"), "%.1f MB", bytes / (1024.0 * 1024.0));
    }
}
