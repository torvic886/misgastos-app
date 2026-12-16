package com.misgastos.util;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;
import javafx.geometry.Pos;

/**
 * Aspecto común de los avisos (Alert) de toda la aplicación: franja de color según el tipo, ícono
 * en círculo suave en lugar de los íconos de JavaFX y título en negrita con el texto debajo. En las
 * confirmaciones de eliminar, el botón de aceptar dice «Eliminar» y va en rojo. Lo aplica
 * {@link EstilosVentanas} al mostrarse cada aviso; los diálogos propios (con su clase de estilo) no
 * cambian. Solo aspecto: el texto, los botones y lo que devuelve el aviso son los mismos.
 */
public final class AvisosConEstilo {

    /** Diálogos que ya tienen su propio diseño. */
    private static final List<String> PROPIOS = List.of("aviso", "aviso-instancia", "auth-dialog", "export-dialog");

    enum Tipo {
        ERROR("aviso-error", "icono-alerta"),
        ADVERTENCIA("aviso-advertencia", "icono-alerta"),
        PREGUNTA("aviso-pregunta", "icono-pregunta"),
        INFORMACION("aviso-informacion", "icono-check");

        final String clase;
        final String icono;

        Tipo(String clase, String icono) {
            this.clase = clase;
            this.icono = icono;
        }
    }

    private AvisosConEstilo() {
    }

    /** Aplica el estilo si la ventana es un aviso. Devuelve true si cambió algo. */
    static boolean preparar(Stage ventana) {
        Scene escena = ventana.getScene();
        if (escena == null || escena.getRoot() == null) {
            return false;
        }
        DialogPane panel = escena.getRoot() instanceof DialogPane d ? d
                : escena.getRoot().lookup(".dialog-pane") instanceof DialogPane d2 ? d2 : null;
        if (panel == null || !panel.getStyleClass().contains("alert")
                || panel.getStyleClass().stream().anyMatch(PROPIOS::contains)) {
            return false;
        }
        Tipo tipo = tipo(panel.getStyleClass());
        boolean eliminar = tipo == Tipo.PREGUNTA
                && esDeEliminar(ventana.getTitle(), panel.getHeaderText(), panel.getContentText());
        String claseColor = eliminar ? "aviso-eliminar" : tipo.clase;
        panel.getStyleClass().addAll("aviso", claseColor);

        // Título: el encabezado del aviso o, si no tiene, el título de la ventana
        String titulo = vacio(panel.getHeaderText()) ? ventana.getTitle() : panel.getHeaderText();
        Region simbolo = new Region();
        simbolo.getStyleClass().addAll("icono", "icono-lg", eliminar ? "icono-eliminar" : tipo.icono);
        StackPane circulo = new StackPane(simbolo);
        circulo.getStyleClass().addAll("aviso-icono", "aviso-icono-" + claseColor.substring("aviso-".length()));
        Label etiqueta = new Label(vacio(titulo) ? "" : titulo);
        etiqueta.getStyleClass().add("aviso-titulo");
        etiqueta.setWrapText(true);
        etiqueta.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(etiqueta, Priority.ALWAYS);
        HBox cabecera = new HBox(14, circulo, etiqueta);
        cabecera.getStyleClass().add("aviso-cabecera");
        cabecera.setAlignment(Pos.CENTER_LEFT);
        panel.setGraphic(null);
        panel.setHeader(cabecera);
        // El texto completo, sin cortarse con «…»
        if (panel.lookup(".content") instanceof Region contenido) {
            contenido.setMinHeight(Region.USE_PREF_SIZE);
        }
        panel.setMinHeight(Region.USE_PREF_SIZE);
        // Botones con su texto completo (sin «Acept…»)
        for (ButtonType t : panel.getButtonTypes()) {
            if (panel.lookupButton(t) instanceof Button b) {
                b.setMinWidth(Region.USE_PREF_SIZE);
            }
        }

        if (eliminar) {
            Button aceptar = boton(panel, ButtonType.OK, ButtonType.YES);
            if (aceptar != null) {
                aceptar.setText("Eliminar");
                aceptar.getStyleClass().add("boton-peligro");
            }
        }
        return true;
    }

    static Tipo tipo(List<String> clases) {
        if (clases.contains("error")) {
            return Tipo.ERROR;
        }
        if (clases.contains("warning")) {
            return Tipo.ADVERTENCIA;
        }
        if (clases.contains("confirmation")) {
            return Tipo.PREGUNTA;
        }
        return Tipo.INFORMACION;
    }

    /**
     * Confirmación de borrar algo: lo dice el título, el encabezado o la pregunta (lo que va entre
     * «¿» y «?» en el texto). Las notas del texto no cuentan: «Después puede borrar cualquiera» en
     * una confirmación de agregar no la convierte en una de eliminar.
     */
    static boolean esDeEliminar(String titulo, String encabezado, String contenido) {
        if (mencionaEliminar(titulo) || mencionaEliminar(encabezado)) {
            return true;
        }
        if (contenido != null) {
            Matcher pregunta = PREGUNTA.matcher(contenido);
            while (pregunta.find()) {
                if (mencionaEliminar(pregunta.group())) {
                    return true;
                }
            }
        }
        return false;
    }

    private static final Pattern PREGUNTA = Pattern.compile("¿[^?]*\\?");

    private static boolean mencionaEliminar(String texto) {
        if (texto == null) {
            return false;
        }
        String limpio = Normalizer.normalize(texto, Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT);
        return limpio.contains("elimin") || limpio.contains("borrar");
    }

    private static Button boton(DialogPane panel, ButtonType... tipos) {
        for (ButtonType t : tipos) {
            Node n = panel.lookupButton(t);
            if (n instanceof Button b) {
                return b;
            }
        }
        return null;
    }

    private static boolean vacio(String texto) {
        return texto == null || texto.isBlank();
    }
}
