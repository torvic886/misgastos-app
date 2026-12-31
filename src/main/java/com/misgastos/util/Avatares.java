package com.misgastos.util;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import javafx.scene.control.Label;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;

/** Caritas de Usuarios y Empleados: la imagen elegida (HOMBRE o MUJER) o, si no hay, un texto corto. */
public final class Avatares {

    public static final String HOMBRE = "HOMBRE";
    public static final String MUJER = "MUJER";

    private static final Map<String, Image> IMAGENES = new HashMap<>();

    private Avatares() {
    }

    /** Dibujo cuadrado de ese tamaño. {@code claseTexto} es el estilo del círculo cuando va el texto. */
    public static Label dibujo(String avatar, String texto, double tamano, String claseTexto) {
        Label dibujo = new Label();
        dibujo.setMinSize(tamano, tamano);
        dibujo.setPrefSize(tamano, tamano);
        String archivo = HOMBRE.equals(avatar) ? "avatar-hombre" : MUJER.equals(avatar) ? "avatar-mujer" : null;
        if (archivo == null) {
            dibujo.setText(texto);
            dibujo.getStyleClass().add(claseTexto);
        } else {
            ImageView vista = new ImageView(IMAGENES.computeIfAbsent(archivo, a -> new Image(
                    Avatares.class.getResource("/images/" + a + ".png").toExternalForm(), 120, 120, true, true)));
            vista.setFitWidth(tamano);
            vista.setFitHeight(tamano);
            dibujo.setGraphic(vista);
        }
        return dibujo;
    }

    /** Iniciales de las dos primeras palabras: «Ana Ejemplo» → «AE»; sin nombre, «?». */
    public static String iniciales(String nombre) {
        if (nombre == null || nombre.isBlank()) {
            return "?";
        }
        String[] palabras = nombre.trim().split("\\s+");
        String letras = palabras[0].substring(0, 1) + (palabras.length > 1 ? palabras[1].substring(0, 1) : "");
        return letras.toUpperCase(Locale.ROOT);
    }
}
