package com.misgastos.util;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

/** Reglas del estilo de avisos (DEC-033), sin abrir ventanas. */
class AvisosConEstiloTest {

    @Test
    void elTipoSaleDeLaClaseQueJavaFxPoneEnCadaAviso() {
        assertThat(AvisosConEstilo.tipo(List.of("dialog-pane", "alert", "error"))).isEqualTo(AvisosConEstilo.Tipo.ERROR);
        assertThat(AvisosConEstilo.tipo(List.of("alert", "warning"))).isEqualTo(AvisosConEstilo.Tipo.ADVERTENCIA);
        assertThat(AvisosConEstilo.tipo(List.of("alert", "confirmation"))).isEqualTo(AvisosConEstilo.Tipo.PREGUNTA);
        assertThat(AvisosConEstilo.tipo(List.of("alert", "information"))).isEqualTo(AvisosConEstilo.Tipo.INFORMACION);
    }

    @Test
    void reconoceLasConfirmacionesDeEliminarConOSinTildes() {
        assertThat(AvisosConEstilo.esDeEliminar("Confirmar Eliminación", null, null)).isTrue();
        assertThat(AvisosConEstilo.esDeEliminar(null, "¿Está seguro de eliminar este usuario?", null)).isTrue();
        assertThat(AvisosConEstilo.esDeEliminar("Confirmar", null, "¿Borrar los 3 gastos seleccionados?")).isTrue();
        assertThat(AvisosConEstilo.esDeEliminar("ELIMINACION", null, null)).isTrue();
    }

    @Test
    void lasDemasConfirmacionesConservanSuBoton() {
        assertThat(AvisosConEstilo.esDeEliminar("Cambios sin guardar", null, "Hay cambios sin guardar. ¿Descartarlos?"))
                .isFalse();
        assertThat(AvisosConEstilo.esDeEliminar("Copiar semana anterior", null,
                "Esta semana ya tiene turnos. ¿Quieres reemplazarlos?")).isFalse();
        assertThat(AvisosConEstilo.esDeEliminar(null, null, null)).isFalse();
    }

    @Test
    void unaNotaQueMencionaBorrarNoVuelveRojaUnaConfirmacionDeAgregar() {
        assertThat(AvisosConEstilo.esDeEliminar("Generar festivos", null,
                "Se van a agregar 18 festivos de 2026:\n\n01/01/2026  Jueves  -  Año Nuevo\n\n"
                        + "Son los que da la ley. Después puede editar o borrar cualquiera.")).isFalse();
        assertThat(AvisosConEstilo.esDeEliminar(null, null,
                "Mañana ya tiene días programados, así que no se puede eliminar.\n¿Desactivarlo?")).isFalse();
    }

    @Test
    void laPreguntaDelTextoSigueContando() {
        assertThat(AvisosConEstilo.esDeEliminar("Confirmación", null,
                "¿Eliminar a Ana?\nSolo se puede si no tiene turnos.")).isTrue();
        assertThat(AvisosConEstilo.esDeEliminar("Borrar rango", null, "Se borrarán 3 turno(s). ¿Continuar?"))
                .isTrue();
    }
}
