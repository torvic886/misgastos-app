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
}
