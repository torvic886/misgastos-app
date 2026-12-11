package com.misgastos.util;

import javafx.scene.control.Button;
import javafx.scene.layout.Region;
import javafx.scene.control.Tooltip;

/**
 * Iconos dibujados con CSS (clases {@code icono-*} de styles.css) en lugar de emoji, que en Windows se
 * ven en blanco y negro o desalineados (UI-07). Solo aspecto.
 */
public final class Iconos {

    private Iconos() {
    }

    /** Un icono de 14 px; {@code nombre} es el sufijo de la clase, por ejemplo "editar" o "eliminar". */
    public static Region de(String nombre) {
        Region icono = new Region();
        icono.getStyleClass().addAll("icono", "icono-" + nombre);
        return icono;
    }

    /** Botón con icono y texto; si el texto es vacío, solo icono. */
    public static Button boton(String nombre, String texto) {
        Button b = new Button(texto, de(nombre));
        b.setGraphicTextGap(6);
        // Nunca más angosto que su texto: en columnas estrechas se veía "…" en vez de "Editar"
        b.setMinWidth(Region.USE_PREF_SIZE);
        return b;
    }

    /** Botón solo con icono; {@code ayuda} se muestra al pasar el ratón. */
    public static Button botonSoloIcono(String nombre, String ayuda) {
        Button b = new Button(null, de(nombre));
        b.setTooltip(new Tooltip(ayuda));
        b.setAccessibleText(ayuda);
        b.setMinWidth(Region.USE_PREF_SIZE);
        return b;
    }
}
