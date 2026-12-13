package com.misgastos.model;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** DEC-046: Nómina se puede dar a otros usuarios; Usuarios sigue siendo solo del Administrador general. */
class PermisoNominaTest {

    @Test
    void nominaVieneDesmarcadaEnLosDemasRoles() {
        assertThat(Ventana.porDefecto("ADMINISTRADOR")).doesNotContain(Ventana.NOMINA, Ventana.USUARIOS);
        assertThat(Ventana.porDefecto("USUARIO")).doesNotContain(Ventana.NOMINA);
        assertThat(Ventana.efectivas("ADMINISTRADOR", null)).doesNotContain(Ventana.NOMINA);
    }

    @Test
    void nominaMarcadaSeRespetaYUsuariosNo() {
        assertThat(Ventana.efectivas("ADMINISTRADOR", "INICIO,NOMINA,USUARIOS"))
                .contains(Ventana.NOMINA).doesNotContain(Ventana.USUARIOS);
        assertThat(Ventana.efectivas("USUARIO", "INICIO,NOMINA")).contains(Ventana.NOMINA);
        assertThat(Ventana.efectivas("ADMINISTRADOR", "INICIO,TURNOS")).doesNotContain(Ventana.NOMINA);
    }

    @Test
    void elAdministradorGeneralSiempreTieneNomina() {
        assertThat(Ventana.efectivas("ADMIN_GENERAL", "INICIO")).contains(Ventana.NOMINA, Ventana.USUARIOS);
    }
}
