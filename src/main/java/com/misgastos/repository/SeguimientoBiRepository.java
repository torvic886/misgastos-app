package com.misgastos.repository;

import com.misgastos.model.SeguimientoBi;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SeguimientoBiRepository extends JpaRepository<SeguimientoBi, Long> {

    Optional<SeguimientoBi> findByReglaAndClaveAndPeriodo(String regla, String clave, String periodo);
}
