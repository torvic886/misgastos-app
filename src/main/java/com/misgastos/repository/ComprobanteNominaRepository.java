package com.misgastos.repository;

import com.misgastos.model.ComprobanteNomina;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface ComprobanteNominaRepository extends JpaRepository<ComprobanteNomina, Long> {

    Optional<ComprobanteNomina> findByEmpleadoIdAndAnioAndMesAndQuincena(Long empleadoId, Integer anio, Integer mes,
            Integer quincena);

    /** Mayor consecutivo ya asignado en el año (0 si todavia no hay ninguno). */
    @Query("select coalesce(max(c.consecutivo), 0) from ComprobanteNomina c where c.anio = :anio")
    Integer maxConsecutivo(@Param("anio") Integer anio);

}