package com.misgastos.service;

import com.misgastos.diagnostico.DatoSensible;
import com.misgastos.model.Usuario;
import com.misgastos.model.Rol;
import com.misgastos.repository.UsuarioRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import com.misgastos.model.Ventana;
import java.util.EnumSet;
import java.util.Objects;
import java.util.Set;
import java.util.StringJoiner;
import com.misgastos.licencia.CodigoSoporte;
import org.springframework.dao.DataAccessException;

@Service
@Transactional
public class UsuarioService {

    private static final Logger log = LoggerFactory.getLogger(UsuarioService.class);

    @Autowired
    private UsuarioRepository usuarioRepository;
    
    @Autowired
    private AuditoriaService auditoriaService;

    @Autowired
    private SesionRecordadaService sesionRecordadaService;

    @Autowired
    private SesionActual sesionActual;
    
    private BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
    
    // ==================== REGLA: SOLO EL ADMINISTRADOR GENERAL ====================
    private void exigirAdministradorGeneral(String username) {
        boolean permitido = username != null && usuarioRepository.findByUsername(username)
            .map(u -> Rol.ADMIN_GENERAL.name().equals(u.getRol()))
            .orElse(false);
        if (!permitido) {
            log.warn("Gestión de usuarios rechazada: quien la pidió no es Administrador general");
            log.debug("Gestión de usuarios rechazada para '{}'", username);
            throw new RuntimeException("Solo el Administrador general puede gestionar usuarios");
        }
    }
    
    // ==================== CREAR USUARIO ====================
    @RequierePermiso(Ventana.USUARIOS)
    public Usuario crearUsuario(String username, String password, String rol, String usuarioCreador) {
        return crearUsuario(username, password, rol, usuarioCreador, null);
    }

    // Misma creación, con avatar opcional ("HOMBRE" o "MUJER")
    @RequierePermiso(Ventana.USUARIOS)
    public Usuario crearUsuario(String username, String password, String rol, String usuarioCreador, String avatar) {
        exigirAdministradorGeneral(usuarioCreador);
        if (Rol.ADMIN_GENERAL.name().equals(rol)) {
            log.warn("No se creó el usuario: no se puede asignar el rol Administrador general");
            throw new RuntimeException("El rol Administrador general no se puede asignar");
        }
    	
    	if (usuarioRepository.existsByUsername(username)) {
            log.warn("No se creó el usuario: el nombre ya existe");
            log.debug("Nombre de usuario duplicado al crear: '{}'", username);
            throw new RuntimeException("El usuario ya existe");
        }
        
        Usuario usuario = new Usuario();
        usuario.setUsername(username);
        usuario.setPassword(passwordEncoder.encode(password));
        usuario.setRol(rol);
        usuario.setActivo(true);
        usuario.setFechaCreacion(LocalDateTime.now());
        usuario.setAvatar(avatar);
        
        Usuario saved = usuarioRepository.save(usuario);
        log.info("Usuario creado");
        log.debug("Usuario creado: id {}, nombre '{}', rol {}", saved.getId(), username, rol);
        
        // ✅ Auditoría: obtener ID del usuario creador
        Optional<Usuario> creador = usuarioRepository.findByUsername(usuarioCreador);
        if (creador.isPresent()) {
            auditoriaService.registrarAccion(
                creador.get().getId(),
                "CREAR_USUARIO",
                "Usuario creado: " + username + " con rol: " + rol
            );
        }
        
        return saved;
    }
    
    // ==================== ACTUALIZAR USUARIO ====================
    @RequierePermiso(Ventana.USUARIOS)
    public Usuario actualizarUsuario(Long id, String username, String rol, Boolean activo, String usuarioModificador) {
        return actualizarUsuario(id, username, rol, activo, usuarioModificador, null);
    }

    // Misma actualización, con avatar opcional (si es null, el avatar no cambia)
    @RequierePermiso(Ventana.USUARIOS)
    public Usuario actualizarUsuario(Long id, String username, String rol, Boolean activo, String usuarioModificador, String avatar) {
        Usuario usuario = usuarioRepository.findById(id)
            .orElseThrow(() -> new RuntimeException("Usuario no encontrado"));
        
        exigirAdministradorGeneral(usuarioModificador);
        boolean destinoEsGeneral = Rol.ADMIN_GENERAL.name().equals(usuario.getRol());
        if (Rol.ADMIN_GENERAL.name().equals(rol) && !destinoEsGeneral) {
            throw new RuntimeException("El rol Administrador general no se puede asignar");
        }
        if (destinoEsGeneral && !Rol.ADMIN_GENERAL.name().equals(rol)) {
            throw new RuntimeException("No se puede quitar el rol Administrador general desde la pantalla");
        }
        if (destinoEsGeneral && !Boolean.TRUE.equals(activo)) {
            throw new RuntimeException("No se puede desactivar al Administrador general");
        }
        
        String cambios = "";
        
        if (!usuario.getUsername().equals(username)) {
            cambios += "Username: " + usuario.getUsername() + " → " + username + "; ";
            usuario.setUsername(username);
        }
        
        if (!usuario.getRol().equals(rol)) {
            cambios += "Rol: " + usuario.getRol() + " → " + rol + "; ";
            usuario.setRol(rol);
        }
        
        if (!usuario.getActivo().equals(activo)) {
            cambios += "Activo: " + usuario.getActivo() + " → " + activo + "; ";
            usuario.setActivo(activo);
            if (!Boolean.TRUE.equals(activo)) {
                sesionRecordadaService.revocarSesiones(id); // TASK-010: desactivado no entra con "Recordarme"
            }
        }
        
        if (avatar != null && !avatar.equals(usuario.getAvatar())) {
            cambios += "Avatar: " + usuario.getAvatar() + " → " + avatar + "; ";
            usuario.setAvatar(avatar);
        }

        Usuario updated = usuarioRepository.save(usuario);
        
        if (!cambios.isEmpty()) {
            log.info("Usuario actualizado");
            log.debug("Usuario actualizado: id {}, cambios: {}", id, cambios);
            Optional<Usuario> modificador = usuarioRepository.findByUsername(usuarioModificador);
            if (modificador.isPresent()) {
                auditoriaService.registrarAccion(
                    modificador.get().getId(),
                    "ACTUALIZAR_USUARIO",
                    "Usuario modificado: " + username + " - Cambios: " + cambios
                );
            }
        } else {
            log.debug("Actualización de usuario sin cambios: id {}", id);
        }
        
        return updated;
    }
    
    // ==================== CAMBIAR CONTRASEÑA ====================
    @RequierePermiso(Ventana.USUARIOS)
    public void cambiarPassword(Long id, String nuevaPassword, String usuarioModificador) {
        exigirAdministradorGeneral(usuarioModificador);
    	Usuario usuario = usuarioRepository.findById(id)
            .orElseThrow(() -> new RuntimeException("Usuario no encontrado"));
        
        usuario.setPassword(passwordEncoder.encode(nuevaPassword));
        usuarioRepository.save(usuario);
        sesionRecordadaService.revocarSesiones(id); // TASK-010: la sesión anterior deja de valer
        log.info("Contraseña de un usuario cambiada");
        log.debug("Contraseña cambiada: usuario id {}", id);
        
        Optional<Usuario> modificador = usuarioRepository.findByUsername(usuarioModificador);
        if (modificador.isPresent()) {
            auditoriaService.registrarAccion(
                modificador.get().getId(),
                "CAMBIAR_PASSWORD",
                "Contraseña cambiada para usuario: " + usuario.getUsername()
            );
        }
    }
    
    // ==================== CÓDIGO DE SOPORTE (DEC-027) ====================

    /** Largo mínimo de una contraseña puesta con código de soporte. */
    public static final int LARGO_MINIMO_SOPORTE = 8;

    /** El Administrador general activo (la cuenta que se recupera con un código de soporte). */
    public Optional<Usuario> buscarAdministradorGeneral() {
        return usuarioRepository.findAll().stream()
            .filter(u -> Rol.ADMIN_GENERAL.name().equals(u.getRol()) && Boolean.TRUE.equals(u.getActivo()))
            .findFirst();
    }

    /** Entrada única como Administrador general, sin cambiar contraseñas. Queda en la auditoría. */
    @Transactional
    public Usuario entrarConSoporte(CodigoSoporte.Autorizacion autorizacion) {
        Usuario general = buscarAdministradorGeneral()
            .orElseThrow(() -> new IllegalStateException("No hay un Administrador general activo"));
        autorizacion.gastarComoGeneral();
        auditoriaService.registrarAccion(general.getId(), "SOPORTE_ACCESO",
            "Acceso con código de soporte (solicitud " + autorizacion.solicitud() + ")");
        log.info("Acceso de soporte como Administrador general (solicitud {})", autorizacion.solicitud());
        return general;
    }

    /** Nueva contraseña para el Administrador general con un código de soporte. Cierra sus sesiones recordadas. */
    @Transactional
    public Usuario restablecerConSoporte(CodigoSoporte.Autorizacion autorizacion,
                                         String nuevaPassword) {
        if (nuevaPassword == null || nuevaPassword.length() < LARGO_MINIMO_SOPORTE) {
            throw new IllegalArgumentException("La contraseña debe tener al menos " + LARGO_MINIMO_SOPORTE + " caracteres");
        }
        Usuario general = buscarAdministradorGeneral()
            .orElseThrow(() -> new IllegalStateException("No hay un Administrador general activo"));
        autorizacion.gastarComoGeneral();
        general.setPassword(passwordEncoder.encode(nuevaPassword));
        usuarioRepository.save(general);
        sesionRecordadaService.revocarSesiones(general.getId());
        auditoriaService.registrarAccion(general.getId(), "SOPORTE_CONTRASENA",
            "Contraseña restablecida con código de soporte (solicitud " + autorizacion.solicitud() + ")");
        log.info("Contraseña del Administrador general restablecida con código de soporte (solicitud {})",
            autorizacion.solicitud());
        return general;
    }

    /** La cuenta activa que puede restablecer su contraseña con un código «U-»; nunca el Administrador general. */
    public Optional<Usuario> buscarParaRestablecer(String username) {
        return usuarioRepository.findByUsername(username)
            .filter(u -> Boolean.TRUE.equals(u.getActivo()) && !Rol.ADMIN_GENERAL.name().equals(u.getRol()));
    }

    /** Contraseña nueva solo para la cuenta que pidió el código (DEC-080). Cierra sus sesiones recordadas. */
    @Transactional
    public Usuario restablecerUsuarioConSoporte(CodigoSoporte.Autorizacion autorizacion, String nuevaPassword) {
        if (nuevaPassword == null || nuevaPassword.length() < LARGO_MINIMO_SOPORTE) {
            throw new IllegalArgumentException("La contraseña debe tener al menos " + LARGO_MINIMO_SOPORTE + " caracteres");
        }
        Usuario usuario = autorizacion.cuenta().flatMap(this::buscarParaRestablecer)
            .orElseThrow(() -> new IllegalStateException("Este código no sirve para esa cuenta"));
        autorizacion.gastar();
        usuario.setPassword(passwordEncoder.encode(nuevaPassword));
        usuarioRepository.save(usuario);
        sesionRecordadaService.revocarSesiones(usuario.getId());
        auditoriaService.registrarAccion(usuario.getId(), "SOPORTE_USUARIO",
            "Restableció su propia contraseña con código de soporte (solicitud " + autorizacion.solicitud() + ")");
        log.info("Contraseña de un usuario restablecida con código de soporte (solicitud {})", autorizacion.solicitud());
        return usuario;
    }

    /** Gasta el código de soporte para poner una clave nueva a Respaldo de datos (DEC-079). Queda en la auditoría. */
    @RequierePermiso({Ventana.RESPALDO, Ventana.DIAGNOSTICO})
    public void autorizarClaveRespaldo(CodigoSoporte.Autorizacion autorizacion) {
        autorizacion.gastarComoGeneral();
        auditoriaService.registrarCambio("SOPORTE_CLAVE_RESPALDO",
            "Clave de Respaldo de datos restablecida con código de soporte (solicitud " + autorizacion.solicitud() + ")");
        log.info("Clave de Respaldo restablecida con código de soporte (solicitud {})", autorizacion.solicitud());
    }

    // ==================== ELIMINAR USUARIO ====================
    @RequierePermiso(Ventana.USUARIOS)
    public void eliminarUsuario(Long id, String usuarioEliminador) {
        Usuario usuario = usuarioRepository.findById(id)
            .orElseThrow(() -> new RuntimeException("Usuario no encontrado"));
        
        exigirAdministradorGeneral(usuarioEliminador);
        if (Rol.ADMIN_GENERAL.name().equals(usuario.getRol())) {
            throw new RuntimeException("No se puede eliminar al Administrador general");
        }
        
        String username = usuario.getUsername();
        try {
            // TASK-010: primero sus sesiones, para no dejarlas huérfanas. Si el borrado
            // falla, la excepción revierte la transacción y las sesiones se conservan.
            sesionRecordadaService.revocarSesiones(id);
            usuarioRepository.delete(usuario);
            usuarioRepository.flush();
        } catch (DataAccessException e) {
            // Sus gastos, novedades o movimientos del Registro de cambios lo nombran: no se borra
            if (Boolean.FALSE.equals(usuario.getActivo())) {
                throw new RuntimeException("Este usuario ya está desactivado y no puede entrar al programa. "
                        + "No se puede eliminar porque tiene gastos o movimientos registrados a su nombre.");
            }
            throw new RuntimeException("El usuario tiene gastos o movimientos registrados. "
                    + "Desactívalo en lugar de eliminarlo.");
        }
        log.info("Usuario eliminado");
        log.debug("Usuario eliminado: id {}, nombre '{}'", id, username);
        
        Optional<Usuario> eliminador = usuarioRepository.findByUsername(usuarioEliminador);
        if (eliminador.isPresent()) {
            auditoriaService.registrarAccion(
                eliminador.get().getId(),
                "ELIMINAR_USUARIO",
                "Usuario eliminado: " + username
            );
        }
    }
    
    // ==================== PERMISOS POR VENTANA ====================
    /** Guarda las ventanas permitidas de un usuario. ventanas = null: vuelve a los permisos de su rol. */
    @RequierePermiso(Ventana.USUARIOS)
    public Usuario guardarPermisos(Long id, Set<Ventana> ventanas, String usuarioModificador) {
        exigirAdministradorGeneral(usuarioModificador);
        Usuario usuario = usuarioRepository.findById(id)
            .orElseThrow(() -> new RuntimeException("Usuario no encontrado"));

        String textoAntes = usuario.getPermisos();
        Set<Ventana> antes = Ventana.efectivas(usuario.getRol(), textoAntes);

        String textoNuevo = null;
        Set<Ventana> despues = Ventana.porDefecto(usuario.getRol());
        if (ventanas != null) {
            Set<Ventana> limpio = EnumSet.noneOf(Ventana.class);
            limpio.addAll(ventanas);
            // efectivas() aplica la regla de Usuarios: solo el Administrador general la tiene (Nómina sí se puede dar, DEC-046)
            despues = Ventana.efectivas(usuario.getRol(), Ventana.aTexto(limpio));
            textoNuevo = Ventana.aTexto(despues);
        }

        if (Objects.equals(textoAntes, textoNuevo)) {
            log.debug("Permisos sin cambios: usuario id {}", id);
            return usuario;
        }

        usuario.setPermisos(textoNuevo);
        Usuario guardado = usuarioRepository.save(usuario);

        String detalle = "Permisos de " + usuario.getUsername() + ": "
            + (textoNuevo == null ? "vuelven a los de su rol" : diferenciaPermisos(antes, despues));
        if (detalle.length() > 500) {
            detalle = detalle.substring(0, 497) + "...";
        }
        log.info("Permisos de un usuario actualizados");
        log.debug("Permisos actualizados: usuario id {}, {}", id, detalle);

        final String detalleFinal = detalle;
        usuarioRepository.findByUsername(usuarioModificador).ifPresent(m ->
            auditoriaService.registrarAccion(m.getId(), "PERMISOS_USUARIO", detalleFinal));

        return guardado;
    }

    private String diferenciaPermisos(Set<Ventana> antes, Set<Ventana> despues) {
        StringJoiner agregadas = new StringJoiner(", ");
        StringJoiner quitadas = new StringJoiner(", ");
        for (Ventana v : Ventana.values()) {
            if (despues.contains(v) && !antes.contains(v)) {
                agregadas.add(v.getEtiqueta());
            } else if (!despues.contains(v) && antes.contains(v)) {
                quitadas.add(v.getEtiqueta());
            }
        }
        StringBuilder sb = new StringBuilder();
        if (agregadas.length() > 0) {
            sb.append("Agregó: ").append(agregadas).append(". ");
        }
        if (quitadas.length() > 0) {
            sb.append("Quitó: ").append(quitadas).append(". ");
        }
        if (sb.length() == 0) {
            sb.append("Quedan como permisos personalizados, sin cambios de ventanas.");
        }
        return sb.toString().trim();
    }
    
    // ==================== AUTENTICACIÓN ====================
    public boolean autenticar(String username, String password) {
        Optional<Usuario> usuario = usuarioRepository.findByUsername(username);
        if (usuario.isPresent() && usuario.get().getActivo()) {
            boolean autenticado = passwordEncoder.matches(password, usuario.get().getPassword());
            
            if (autenticado) {
                log.info("Inicio de sesión exitoso");
                log.debug("Inicio de sesión exitoso: usuario '{}'", username);
                auditoriaService.registrarAccion(
                    usuario.get().getId(),
                    "LOGIN",
                    "Inicio de sesión exitoso"
                );
            } else {
                log.warn("Inicio de sesión fallido: contraseña incorrecta");
                log.debug("Contraseña incorrecta para el usuario '{}'", username);
            }
            
            return autenticado;
        }
        
        if (usuario.isEmpty()) {
            log.warn("Inicio de sesión fallido: el usuario no existe");
            // Puede ser una contraseña escrita en el campo de usuario: no se guarda completo (DT-008)
            log.debug("Usuario inexistente al iniciar sesión: '{}'", DatoSensible.texto(username));
        } else {
            log.warn("Inicio de sesión fallido: el usuario está inactivo");
            log.debug("Usuario inactivo al iniciar sesión: '{}'", username);
        }
        return false;
    }
    
    // ==================== CONSULTAS ====================
    /**
     * true si el usuario con la sesión abierta puede guardar cambios en quincenas terminadas
     * (DEC-018): el Administrador general siempre; los demás solo si se les marcó el permiso.
     * Sin sesión o si algo falla, false.
     */
    @Transactional(readOnly = true)
    public boolean puedeModificarQuincenasTerminadas() {
        try {
            if (!sesionActual.hayUsuario()) {
                return false;
            }
            return usuarioRepository.findById(sesionActual.getUsuarioId())
                    .map(u -> Ventana.efectivas(u.getRol(), u.getPermisos()).contains(Ventana.MODIFICAR_QUINCENAS))
                    .orElse(false);
        } catch (RuntimeException e) {
            log.warn("No se pudo revisar el permiso de quincenas terminadas: {}", e.getMessage());
            return false;
        }
    }

    public Optional<Usuario> buscarPorUsername(String username) {
        return usuarioRepository.findByUsername(username);
    }
    
    public Optional<Usuario> buscarPorId(Long id) {
        return usuarioRepository.findById(id);
    }
    
    public List<Usuario> listarTodos() {
        return usuarioRepository.findAll();
    }
    
    public List<Usuario> listarActivos() {
        return usuarioRepository.findAll().stream()
            .filter(Usuario::getActivo)
            .toList();
    }
    
    public boolean esAdministrador(String username) {
        return buscarPorUsername(username)
                .map(u -> Rol.ADMINISTRADOR.name().equals(u.getRol())
                        || Rol.ADMIN_GENERAL.name().equals(u.getRol()))
            .orElse(false);
    }
    
    public boolean existenUsuarios() {
        return usuarioRepository.count() > 0;
    }
}