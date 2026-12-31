package com.misgastos.repository;

import com.misgastos.model.ClaveLiquidacion;
import com.misgastos.model.ParametroLiquidacion;
import java.time.LocalDate;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ParametroLiquidacionRepository extends JpaRepository<ParametroLiquidacion, Long> {

    List<ParametroLiquidacion> findAllByOrderByDesdeDesc();

    boolean existsByClaveAndDesde(ClaveLiquidacion clave, LocalDate desde);
}
