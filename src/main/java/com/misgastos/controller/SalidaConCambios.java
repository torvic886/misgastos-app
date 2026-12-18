package com.misgastos.controller;

/**
 * Pantalla que puede tener cambios sin guardar (DEC-062). Antes de cambiar a otra pantalla del menú o
 * de cerrar sesión, DashboardController le pregunta si se puede salir; la pantalla decide si avisa
 * (guardar, descartar o cancelar).
 */
public interface SalidaConCambios {

    /** true = se puede salir; false = el usuario canceló o no se pudo guardar, se queda en la pantalla. */
    boolean confirmarSalida();
}
