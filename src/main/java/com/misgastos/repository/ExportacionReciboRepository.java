package com.misgastos.repository;

import com.misgastos.model.ExportacionRecibo;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ExportacionReciboRepository extends JpaRepository<ExportacionRecibo, Long> {

    List<ExportacionRecibo> findByComprobanteIdOrderByExportadoEnDesc(Long comprobanteId);

}