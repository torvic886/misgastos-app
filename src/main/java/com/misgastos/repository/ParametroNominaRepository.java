package com.misgastos.repository;

import com.misgastos.model.ParametroNomina;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface ParametroNominaRepository extends JpaRepository<ParametroNomina, Long> {

    List<ParametroNomina> findAllByOrderByClaveAscFechaDesdeDesc();

    /** El valor vigente de un parametro en un dia: la fila mas reciente que no pase de ese dia. */
    Optional<ParametroNomina> findFirstByClaveAndFechaDesdeLessThanEqualOrderByFechaDesdeDesc(String clave, LocalDate dia);

    boolean existsByClaveAndFechaDesde(String clave, LocalDate fechaDesde);

}