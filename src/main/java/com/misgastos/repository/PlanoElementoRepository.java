package com.misgastos.repository;

import com.misgastos.model.PlanoElemento;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PlanoElementoRepository extends JpaRepository<PlanoElemento, Long> {

    List<PlanoElemento> findByPlanoVersionIdOrderByIdAsc(Long planoVersionId);
}
