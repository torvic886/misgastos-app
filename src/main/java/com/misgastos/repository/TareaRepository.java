package com.misgastos.repository;

import com.misgastos.model.Tarea;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TareaRepository extends JpaRepository<Tarea, Long> {

    List<Tarea> findByEstadoOrderByFechaLimiteAscIdAsc(String estado);

    List<Tarea> findAllByOrderByFechaLimiteAscIdAsc();

    boolean existsByTareaFijaIdAndPeriodo(Long tareaFijaId, String periodo);

    List<Tarea> findByTareaFijaIdOrderByFechaLimiteDesc(Long tareaFijaId);

    long countByTareaFijaId(Long tareaFijaId);
}
