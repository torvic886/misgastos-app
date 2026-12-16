package com.misgastos.repository;

import com.misgastos.model.EscenarioBi;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EscenarioBiRepository extends JpaRepository<EscenarioBi, Long> {

    List<EscenarioBi> findAllByOrderByCreadoEnDesc();
}
