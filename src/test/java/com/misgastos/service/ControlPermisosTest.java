package com.misgastos.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.misgastos.model.Usuario;
import com.misgastos.model.Ventana;
import com.misgastos.repository.UsuarioRepository;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** DEC-075: quién puede hacer cada operación. Usuarios sintéticos, sin base de datos. */
class ControlPermisosTest {

    private static final String VERBOS = "^(eliminar|borrar|anular|importar|aplicar|vaciar|restaurar|corregir|cambiar|"
            + "guardar|crear|actualizar|editar|fijar|quitar|retirar|reactivar|desactivar|darDeBaja|registrar|mover|"
            + "recalcular|restablecer|ajustar|asignar).*";

    /** Las usa solo el primer arranque, antes de que haya sesión. */
    private static final Set<String> SIN_SESION = Set.of("CategoriaService.crearCategoria",
            "CategoriaService.crearSubcategoria");

    private UsuarioRepository repo;
    private AuditoriaService auditoria;
    private SesionActual sesion;
    private ControlPermisos control;

    @BeforeEach
    void preparar() {
        repo = mock(UsuarioRepository.class);
        auditoria = mock(AuditoriaService.class);
        sesion = new SesionActual();
        control = new ControlPermisos(repo, sesion, auditoria);
    }

    @Test
    void elUsuarioNormalRegistraPeroNoAdministra() {
        entrar("USUARIO", null, true);
        assertThat(control.puede(false, Ventana.GASTOS)).isTrue();
        assertThat(control.puedeAdministrar(Ventana.GASTOS)).isFalse();
        assertThat(control.puede(false, Ventana.MAQUINAS)).isFalse();
    }

    @Test
    void elAdministradorNecesitaElPermisoDeLaPantalla() {
        entrar("ADMINISTRADOR", "GASTOS", true);
        assertThat(control.puedeAdministrar(Ventana.GASTOS)).isTrue();
        assertThat(control.puedeAdministrar(Ventana.CLIENTES)).isFalse();
        assertThat(control.puede(false, Ventana.USUARIOS)).isFalse();
    }

    @Test
    void elGeneralPuedeTodo() {
        entrar("ADMIN_GENERAL", "INICIO", true);
        for (Ventana v : Ventana.values()) {
            assertThat(control.puedeAdministrar(v)).as(v.name()).isTrue();
        }
    }

    @Test
    void sinSesionOInactivoNoPuedeNada() {
        assertThat(control.puede(false, Ventana.GASTOS)).isFalse();
        entrar("ADMIN_GENERAL", null, false);
        assertThat(control.puede(false, Ventana.GASTOS)).isFalse();
    }

    @Test
    void siFallaLaLecturaNoPuede() {
        sesion.iniciar(1L, "sintetico");
        when(repo.findById(1L)).thenThrow(new RuntimeException("base ocupada"));
        assertThat(control.puede(false, Ventana.GASTOS)).isFalse();
    }

    @Test
    void elIntentoNegadoQuedaAnotado() {
        entrar("USUARIO", null, true);
        assertThatThrownBy(() -> control.exigir("Gasto.eliminarGasto", true, Ventana.GASTOS))
                .isInstanceOf(PermisoDenegadoException.class).hasMessage(ControlPermisos.MENSAJE);
        verify(auditoria).registrarCambio(eq("ACCESO_DENEGADO"), contains("Gasto.eliminarGasto"));
    }

    @Test
    void loPermitidoNoDejaRegistroDeDenegado() {
        entrar("USUARIO", null, true);
        control.exigir("Gasto.registrarGasto", false, Ventana.GASTOS);
        verify(auditoria, never()).registrarCambio(anyString(), anyString());
    }

    @Test
    void corregirDatosEsSoloDeAdministradores() {
        assertThat(Ventana.efectivas("USUARIO", "INICIO,CORREGIR_DATOS,NOMINA"))
                .contains(Ventana.NOMINA).doesNotContain(Ventana.CORREGIR_DATOS);
        assertThat(Ventana.efectivas("ADMINISTRADOR", "INICIO,CORREGIR_DATOS")).contains(Ventana.CORREGIR_DATOS);
    }

    /** Si alguien agrega una operación que cambia datos y olvida el permiso, esta prueba lo dice. */
    @Test
    void todaOperacionQueCambiaDatosDeclaraSuPermiso() {
        List<Class<?>> servicios = List.of(GastoService.class, ClienteService.class, ClienteImportService.class,
                CategoriaService.class, BilleteroService.class, BilleterosImportService.class, MaquinaService.class,
                MaquinaImportService.class, FueraServicioService.class, LecturaService.class,
                LecturasBorradoService.class, ContadoresImportService.class, CorreccionDatosService.class,
                PresupuestoService.class, EmpleadoService.class, TurnoService.class, FestivoService.class,
                NovedadService.class, ProgramacionService.class, TurnosBorradoService.class,
                TurnosImportService.class, PreferenciaService.class, HorarioEspecialService.class,
                MaestrosExcelService.class, ParametroNominaService.class, ParametroNominaExcelService.class,
                ComprobanteNominaService.class);
        List<String> faltan = new ArrayList<>();
        for (Class<?> s : servicios) {
            for (Method m : s.getDeclaredMethods()) {
                String nombre = s.getSimpleName() + "." + m.getName();
                if (Modifier.isPublic(m.getModifiers()) && !m.isSynthetic() && m.getName().matches(VERBOS)
                        && !SIN_SESION.contains(nombre) && !m.isAnnotationPresent(RequierePermiso.class)) {
                    faltan.add(nombre);
                }
            }
        }
        assertThat(faltan).isEmpty();
    }

    private void entrar(String rol, String permisos, boolean activo) {
        Usuario u = new Usuario();
        u.setId(1L);
        u.setRol(rol);
        u.setPermisos(permisos);
        u.setActivo(activo);
        when(repo.findById(1L)).thenReturn(Optional.of(u));
        sesion.iniciar(1L, "sintetico");
    }
}
