package com.misgastos.repository;

import com.misgastos.model.Zona;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ZonaRepository extends JpaRepository<Zona, Long> {

    Optional<Zona> findByCodigo(String codigo);
}
