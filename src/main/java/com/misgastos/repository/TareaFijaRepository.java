package com.misgastos.repository;

import com.misgastos.model.TareaFija;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TareaFijaRepository extends JpaRepository<TareaFija, Long> {

    List<TareaFija> findAllByOrderByNombreAsc();

    List<TareaFija> findByActivaTrue();
}
