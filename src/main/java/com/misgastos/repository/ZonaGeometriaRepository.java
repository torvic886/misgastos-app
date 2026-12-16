package com.misgastos.repository;

import com.misgastos.model.ZonaGeometria;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ZonaGeometriaRepository extends JpaRepository<ZonaGeometria, Long> {

    List<ZonaGeometria> findByPlanoVersionIdOrderByIdAsc(Long planoVersionId);
}
