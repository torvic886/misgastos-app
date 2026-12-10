package com.misgastos.repository;

import com.misgastos.model.SesionRecordada;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.time.LocalDateTime;
import java.util.Optional;

@Repository
public interface SesionRecordadaRepository extends JpaRepository<SesionRecordada, Long> {
    
    Optional<SesionRecordada> findByToken(String token);
    
    Optional<SesionRecordada> findByUsuarioId(Long usuarioId);
    
    void deleteByUsuarioId(Long usuarioId);
    
    void deleteByFechaExpiracionBefore(LocalDateTime fecha);

    /** Sesiones de antes de DT-008: guardaban la llave tal cual, no su huella de 64 caracteres. */
    @org.springframework.data.jpa.repository.Modifying
    @org.springframework.data.jpa.repository.Query(
            "DELETE FROM SesionRecordada s WHERE LENGTH(s.token) <> " + com.misgastos.service.SesionRecordadaService.LARGO_HUELLA)
    int borrarSinHuella();
}