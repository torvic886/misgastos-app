package com.misgastos.repository;

import com.misgastos.model.UbicacionMaquina;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UbicacionMaquinaRepository extends JpaRepository<UbicacionMaquina, Long> {

    List<UbicacionMaquina> findByPlanoVersionIdAndVigenteHastaIsNullOrderByIdAsc(Long planoVersionId);

    List<UbicacionMaquina> findByPlanoVersionIdOrderByIdAsc(Long planoVersionId);
}
