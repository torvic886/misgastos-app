package com.misgastos.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.misgastos.model.Tarea;
import com.misgastos.service.TareaService.Aviso;
import com.misgastos.service.TareaService.Avisos;
import com.misgastos.service.TareaService.Situacion;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** El resumen de la ventana al entrar siempre dice «tarea» o «tareas» (DEC-067). */
class AvisoTareasTest {

    private static Avisos de(Situacion... s) {
        List<Aviso> l = new ArrayList<>();
        for (Situacion x : s) {
            l.add(new Aviso(new Tarea(), x, true));
        }
        return new Avisos(l);
    }

    @Test
    void elResumenNombraLasTareas() {
        assertEquals("Tienes 2 tareas que vencen pronto.", AvisoTareas.resumen(de(Situacion.PRONTO, Situacion.PRONTO)));
        assertEquals("Tienes 1 tarea que vence hoy.", AvisoTareas.resumen(de(Situacion.HOY)));
        assertEquals("Tienes 1 tarea vencida.", AvisoTareas.resumen(de(Situacion.VENCIDA)));
        assertEquals("Tienes 3 tareas: 1 vencida, 1 que vence hoy y 1 que vence pronto.",
                AvisoTareas.resumen(de(Situacion.VENCIDA, Situacion.HOY, Situacion.PRONTO)));
        assertEquals("Tienes 3 tareas: 2 vencidas y 1 que vence pronto.",
                AvisoTareas.resumen(de(Situacion.VENCIDA, Situacion.VENCIDA, Situacion.PRONTO)));
    }
}
