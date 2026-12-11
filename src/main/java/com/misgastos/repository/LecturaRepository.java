package com.misgastos.repository;

import com.misgastos.model.Lectura;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

public interface LecturaRepository extends JpaRepository<Lectura, Long> {

    List<Lectura> findByMaquinaIdOrderByFechaAscIdAsc(Long maquinaId);

    List<Lectura> findByMaquinaIdAndAnuladaFalseOrderByFechaAscIdAsc(Long maquinaId);

    /**
     * Las lecturas válidas de todas las máquinas en una consulta, con su máquina, ordenadas
     * por máquina, fecha e ID (DEC-038). Por cada máquina da lo mismo que
     * findByMaquinaIdAndAnuladaFalseOrderByFechaAscIdAsc.
     */
    @Query("SELECT l FROM Lectura l JOIN FETCH l.maquina m WHERE l.anulada = false ORDER BY m.id, l.fecha, l.id")
    List<Lectura> validasDeTodasLasMaquinas();

    boolean existsByMaquinaId(Long maquinaId);

    long countByMaquinaId(Long maquinaId);

    @Transactional
    void deleteByMaquinaId(Long maquinaId);
}