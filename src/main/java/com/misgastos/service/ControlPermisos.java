package com.misgastos.service;

import com.misgastos.model.Usuario;
import com.misgastos.model.Ventana;
import com.misgastos.repository.UsuarioRepository;
import java.util.Arrays;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * Decide si el usuario de la sesión puede hacer una operación (DEC-075, DT-016). Lee al usuario de la
 * base en cada consulta: si lo desactivan o le quitan un permiso, deja de poder guardar de inmediato.
 * Sin sesión, con la cuenta inactiva o si algo falla al leer, la respuesta es no.
 */
@Slf4j
@Service
public class ControlPermisos {

    static final String MENSAJE = "No tienes permiso para esta acción. Pídelo al administrador.";

    private final UsuarioRepository usuarios;
    private final SesionActual sesion;
    private final AuditoriaService auditoria;

    public ControlPermisos(UsuarioRepository usuarios, SesionActual sesion, AuditoriaService auditoria) {
        this.usuarios = usuarios;
        this.sesion = sesion;
        this.auditoria = auditoria;
    }

    /** true si tiene alguna de las ventanas y, cuando se exige, el rol de administrador. */
    public boolean puede(boolean soloAdministrador, Ventana... ventanas) {
        return usuarioActivo()
                .filter(u -> !soloAdministrador || Ventana.esRolAdministrador(u.getRol()))
                .map(u -> Ventana.efectivas(u.getRol(), u.getPermisos()))
                .map(suyas -> Arrays.stream(ventanas).anyMatch(suyas::contains))
                .orElse(false);
    }

    /** Para mostrar u ocultar lo reservado a administradores en una pantalla. */
    public boolean puedeAdministrar(Ventana ventana) {
        return puede(true, ventana);
    }

    /** Si no puede, lo anota en el Registro de cambios y lanza {@link PermisoDenegadoException}. */
    public void exigir(String operacion, boolean soloAdministrador, Ventana... ventanas) {
        if (puede(soloAdministrador, ventanas)) {
            return;
        }
        log.warn("Operación sin permiso: {}", operacion);
        String faltante = Set.of(ventanas).stream().map(Ventana::getEtiqueta).sorted()
                .collect(Collectors.joining(" o "));
        auditoria.registrarCambio("ACCESO_DENEGADO", "Intentó " + operacion + " sin permiso. Requiere: " + faltante
                + (soloAdministrador ? ", con rol de administrador" : ""));
        throw new PermisoDenegadoException(MENSAJE);
    }

    private Optional<Usuario> usuarioActivo() {
        Long id = sesion.getUsuarioId();
        if (id == null) {
            return Optional.empty();
        }
        try {
            return usuarios.findById(id).filter(u -> Boolean.TRUE.equals(u.getActivo()));
        } catch (RuntimeException e) {
            log.error("No se pudo revisar el permiso del usuario de la sesión", e);
            return Optional.empty();
        }
    }
}
