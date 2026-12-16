package com.misgastos.model;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** Inteligencia de negocios (2026-12-16): solo el Administrador general y quien él marque. */
class PermisoBiTest {

    @Test
    void vieneDesmarcadoEnLosDemasRoles() {
        assertThat(Ventana.porDefecto("ADMINISTRADOR")).doesNotContain(Ventana.BI_TABLERO);
        assertThat(Ventana.porDefecto("USUARIO")).doesNotContain(Ventana.BI_TABLERO);
        assertThat(Ventana.efectivas("ADMINISTRADOR", null)).doesNotContain(Ventana.BI_TABLERO);
    }

    @Test
    void marcadoSeRespeta() {
        assertThat(Ventana.efectivas("ADMINISTRADOR", "INICIO,BI_TABLERO")).contains(Ventana.BI_TABLERO);
        assertThat(Ventana.efectivas("USUARIO", "INICIO,BI_TABLERO")).contains(Ventana.BI_TABLERO);
        assertThat(Ventana.efectivas("ADMINISTRADOR", "INICIO,CONTADORES")).doesNotContain(Ventana.BI_TABLERO);
    }

    @Test
    void elAdministradorGeneralSiempreLoTiene() {
        assertThat(Ventana.efectivas("ADMIN_GENERAL", "INICIO")).contains(Ventana.BI_TABLERO);
    }

    @Test
    void esUnaPantallaDelGrupoBi() {
        assertThat(Ventana.BI_TABLERO.esPantalla()).isTrue();
        assertThat(Ventana.BI_TABLERO.getGrupo()).isEqualTo("BI");
        assertThat(Ventana.deRuta("/fxml/bi-tablero.fxml")).isEqualTo(Ventana.BI_TABLERO);
        // «Análisis» (fase 2, DEC-052) usa el mismo permiso
        assertThat(Ventana.deRuta("/fxml/bi-analisis.fxml")).isEqualTo(Ventana.BI_TABLERO);
        // «Plano del casino» (fase 3, DEC-053) también
        assertThat(Ventana.deRuta("/fxml/bi-plano.fxml")).isEqualTo(Ventana.BI_TABLERO);
    }
}
