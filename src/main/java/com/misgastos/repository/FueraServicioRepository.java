package com.misgastos.repository;

import com.misgastos.model.FueraServicio;
import java.time.LocalDate;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface FueraServicioRepository extends JpaRepository<FueraServicio, Long> {

    List<FueraServicio> findByMaquinaIdOrderByDesdeDesc(Long maquinaId);

    /** Periodos que se cruzan con el rango [desde, hasta]. */
    @Query("select f from FueraServicio f where f.desde <= :hasta and (f.hasta is null or f.hasta >= :desde)")
    List<FueraServicio> enRango(@Param("desde") LocalDate desde, @Param("hasta") LocalDate hasta);
}
