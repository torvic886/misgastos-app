package com.misgastos.service;

import com.misgastos.model.SesionRecordada;
import com.misgastos.repository.SesionRecordadaRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;
import java.util.prefs.Preferences;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

@Slf4j
@Service
public class SesionRecordadaService {
    
    @Autowired
    private SesionRecordadaRepository sesionRepository;
    
    private static final String PREF_TOKEN_KEY = "session_token";
    /** SHA-256 en hexadecimal. */
    public static final int LARGO_HUELLA = 64;
    private static final int DIAS_EXPIRACION = 30; // Token válido por 30 días
    
    /**
     * Crea una sesión "Recordarme" y la guarda en BD y en la PC
     */
    @Transactional
    public void crearSesionRecordada(Long usuarioId) {
        // 1. Generar token único
        String token = UUID.randomUUID().toString();
        
        // 2. Calcular fecha de expiración (30 días desde ahora)
        LocalDateTime fechaExpiracion = LocalDateTime.now().plusDays(DIAS_EXPIRACION);
        
        // 3. Eliminar sesión anterior si existe
        sesionRepository.deleteByUsuarioId(usuarioId);
        
        // 4. Crear nueva sesión en BD: solo la huella de la llave (DT-008). Así una copia de la base
        //    (respaldos, .db exportados) no trae una llave que sirva para entrar.
        SesionRecordada sesion = new SesionRecordada(usuarioId, huella(token), fechaExpiracion);
        sesionRepository.save(sesion);
        
        // 5. Guardar token en PC del usuario
        guardarTokenLocal(token);
        
        log.info("Sesión recordada creada para usuario {}", usuarioId);
    }
    
    /**
     * Valida si existe un token guardado localmente y si es válido en BD
     */
    public Optional<Long> validarSesionLocal() {
        // 1. Leer token de la PC
        String tokenLocal = leerTokenLocal();
        
        if (tokenLocal == null) {
            return Optional.empty();
        }
        
        // 2. Buscar la huella del token en BD
        Optional<SesionRecordada> sesionOpt = sesionRepository.findByToken(huella(tokenLocal));
        
        if (sesionOpt.isEmpty()) {
            log.debug("Token local sin sesión en BD; se borra el token local");
            borrarTokenLocal(); // Token no existe en BD
            return Optional.empty();
        }
        
        SesionRecordada sesion = sesionOpt.get();
        
        // 3. Verificar si expiró
        if (sesion.getFechaExpiracion().isBefore(LocalDateTime.now())) {
            log.debug("Sesión recordada expirada para usuario {}", sesion.getUsuarioId());
            eliminarSesion(sesion.getUsuarioId());
            return Optional.empty();
        }
        
        // 4. Token válido, retornar usuario_id
        log.debug("Sesión recordada válida para usuario {}", sesion.getUsuarioId());
        return Optional.of(sesion.getUsuarioId());
    }
    
    /**
     * Elimina la sesión de BD y PC
     */
    @Transactional
    public void eliminarSesion(Long usuarioId) {
        sesionRepository.deleteByUsuarioId(usuarioId);
        borrarTokenLocal();
        log.info("Sesión recordada eliminada para usuario {}", usuarioId);
    }
    
    /**
     * Revoca las sesiones recordadas de un usuario solo en BD (TASK-010).
     * No borra el token local: este PC puede ser el de quien hace el cambio.
     * Un token local huérfano se descarta al validarlo en el siguiente arranque.
     */
    @Transactional
    public void revocarSesiones(Long usuarioId) {
        sesionRepository.deleteByUsuarioId(usuarioId);
        log.info("Sesiones recordadas revocadas para usuario {}", usuarioId);
    }

    /**
     * Limpia tokens expirados de la BD (ejecutar periódicamente)
     */
    @Transactional
    public void limpiarSesionesExpiradas() {
        sesionRepository.deleteByFechaExpiracionBefore(LocalDateTime.now());
    }

    /**
     * Al arrancar (DT-008): borra las sesiones vencidas y las de antes del cambio, que guardaban
     * la llave tal cual. Quien las tenía entra una vez con su contraseña y vuelve a marcar «Recordarme».
     */
    @Transactional
    public void limpiarAlArrancar() {
        sesionRepository.deleteByFechaExpiracionBefore(LocalDateTime.now());
        int antiguas = sesionRepository.borrarSinHuella();
        if (antiguas > 0) {
            log.info("Sesiones recordadas antiguas descartadas: {} (guardaban la llave sin proteger)", antiguas);
        }
    }

    /** SHA-256 de la llave, en hexadecimal. La llave es aleatoria (UUID), así que no hace falta sal. */
    static String huella(String token) {
        try {
            byte[] h = MessageDigest.getInstance("SHA-256")
                    .digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(h);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 no disponible", e);
        }
    }
    
    // ========== LLAVE LOCAL (registro de Windows del usuario) ==========

    /** Dónde queda la llave en este equipo. Las pruebas usan uno en memoria para no tocar el real. */
    interface AlmacenLocal {
        String leer();
        void guardar(String token);
        void borrar();
    }

    private AlmacenLocal almacen = new AlmacenLocal() {
        private Preferences prefs() {
            return Preferences.userNodeForPackage(SesionRecordadaService.class);
        }
        @Override public String leer() { return prefs().get(PREF_TOKEN_KEY, null); }
        @Override public void guardar(String token) { prefs().put(PREF_TOKEN_KEY, token); }
        @Override public void borrar() { prefs().remove(PREF_TOKEN_KEY); }
    };

    void usarAlmacen(AlmacenLocal otro) {
        this.almacen = otro;
    }

    private void guardarTokenLocal(String token) {
        almacen.guardar(token);
    }

    private String leerTokenLocal() {
        return almacen.leer();
    }

    private void borrarTokenLocal() {
        almacen.borrar();
    }
}