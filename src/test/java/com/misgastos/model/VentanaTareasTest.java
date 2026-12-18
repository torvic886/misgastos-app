package com.misgastos.model;

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** DEC-067: Tareas es de todos los usuarios, también de los que tienen permisos guardados de antes. */
class VentanaTareasTest {

    @Test
    void tareasLaTienenTodosLosRolesYNoSeQuita() {
        assertTrue(Ventana.porDefecto("USUARIO").contains(Ventana.TAREAS));
        assertTrue(Ventana.porDefecto("ADMINISTRADOR").contains(Ventana.TAREAS));
        assertTrue(Ventana.efectivas("ADMIN_GENERAL", null).contains(Ventana.TAREAS));
        assertTrue(Ventana.efectivas("USUARIO", "INICIO,GASTOS").contains(Ventana.TAREAS),
                "permisos guardados antes de existir Tareas");
        assertTrue(Ventana.efectivas("ADMINISTRADOR", "").contains(Ventana.TAREAS));
        assertTrue(Ventana.TAREAS.esDeTodos());
    }
}
