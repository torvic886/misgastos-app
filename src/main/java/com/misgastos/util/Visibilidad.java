package com.misgastos.util;

import javafx.scene.Node;

/** Muestra u oculta un control sin dejar su hueco en la pantalla. */
public final class Visibilidad {

    private Visibilidad() {
    }

    public static void mostrar(Node nodo, boolean visible) {
        nodo.setVisible(visible);
        nodo.setManaged(visible);
    }
}
