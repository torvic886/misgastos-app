package com.misgastos.repository;

import com.misgastos.model.PlanoVersion;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PlanoVersionRepository extends JpaRepository<PlanoVersion, Long> {

    /** La versión oficial vigente (sin fecha de fin); si hubiera varias, la más reciente. */
    Optional<PlanoVersion> findFirstByEstadoAndVigenteHastaIsNullOrderByIdDesc(String estado);
}
