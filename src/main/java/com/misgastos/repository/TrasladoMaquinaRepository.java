package com.misgastos.repository;

import com.misgastos.model.TrasladoMaquina;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TrasladoMaquinaRepository extends JpaRepository<TrasladoMaquina, Long> {

    List<TrasladoMaquina> findByMaquinaIdOrderByFechaAscIdAsc(Long maquinaId);
}
