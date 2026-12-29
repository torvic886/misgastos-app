package com.misgastos.service;

import com.misgastos.model.Ventana;
import com.misgastos.model.ComprobanteNomina;
import com.misgastos.model.Empleado;
import com.misgastos.model.ExportacionRecibo;
import com.misgastos.repository.ComprobanteNominaRepository;
import com.misgastos.repository.ExportacionReciboRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.YearMonth;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Consecutivo y historial de los comprobantes de nomina. Guarda quien exporto cada recibo y cuando,
 * nunca montos: el recibo se calcula al consultar con ReciboService.
 */
@Service
@Transactional
public class ComprobanteNominaService {

    private static final Logger log = LoggerFactory.getLogger(ComprobanteNominaService.class);

    private static final int MAX_CARPETA = 300;

    private final ComprobanteNominaRepository comprobanteRepository;
    private final ExportacionReciboRepository exportacionRepository;
    private final AuditoriaService auditoriaService;

    public ComprobanteNominaService(ComprobanteNominaRepository comprobanteRepository,
            ExportacionReciboRepository exportacionRepository, AuditoriaService auditoriaService) {
        this.comprobanteRepository = comprobanteRepository;
        this.exportacionRepository = exportacionRepository;
        this.auditoriaService = auditoriaService;
    }

    /**
     * El comprobante del empleado en esa quincena. Si ya existe se reutiliza (mismo numero siempre);
     * si no, se crea con el siguiente consecutivo del año del periodo.
     */
    public ComprobanteNomina obtenerOCrear(Empleado empleado, YearMonth mes, int quincena) {
        if (empleado == null || empleado.getId() == null) {
            throw new RuntimeException("Indique el empleado del recibo");
        }
        if (mes == null) {
            throw new RuntimeException("Indique el mes del recibo");
        }
        if (quincena != 1 && quincena != 2) {
            throw new RuntimeException("La quincena debe ser 1 o 2");
        }

        Optional<ComprobanteNomina> existente = comprobanteRepository
                .findByEmpleadoIdAndAnioAndMesAndQuincena(empleado.getId(), mes.getYear(), mes.getMonthValue(),
                        quincena);
        if (existente.isPresent()) {
            log.debug("Comprobante existente reutilizado: {}", existente.get().getNumero());
            return existente.get();
        }

        ComprobanteNomina nuevo = new ComprobanteNomina();
        nuevo.setEmpleado(empleado);
        nuevo.setAnio(mes.getYear());
        nuevo.setMes(mes.getMonthValue());
        nuevo.setQuincena(quincena);
        nuevo.setConsecutivo(comprobanteRepository.maxConsecutivo(mes.getYear()) + 1);
        ComprobanteNomina guardado = comprobanteRepository.save(nuevo);
        log.info("Comprobante de nomina creado: {}", guardado.getNumero());
        return guardado;
    }

    /**
     * Anota una exportacion por cada comprobante (quien, cuando y carpeta) y una sola linea en el
     * Registro de cambios con la cantidad y los numeros, sin cedulas ni montos. Devuelve cuantos anoto.
     */
    @RequierePermiso(Ventana.NOMINA)
    public int registrarExportacion(List<ComprobanteNomina> comprobantes, Long usuarioId, String carpeta) {
        if (comprobantes == null || comprobantes.isEmpty()) {
            throw new RuntimeException("No hay recibos para registrar");
        }
        if (usuarioId == null) {
            throw new RuntimeException("No se pudo identificar al usuario que exporta");
        }
        String carpetaGuardada = carpeta == null ? null
                : (carpeta.length() > MAX_CARPETA ? carpeta.substring(0, MAX_CARPETA) : carpeta);

        for (ComprobanteNomina c : comprobantes) {
            ExportacionRecibo e = new ExportacionRecibo();
            e.setComprobante(c);
            e.setUsuarioId(usuarioId);
            e.setCarpeta(carpetaGuardada);
            exportacionRepository.save(e);
        }

        String numeros = comprobantes.stream().map(ComprobanteNomina::getNumero).collect(Collectors.joining(", "));
        auditoriaService.registrarCambio("EXPORTAR_RECIBOS",
                "Recibos exportados: " + comprobantes.size() + " (" + numeros + ")");
        log.info("Recibos exportados: {}", comprobantes.size());
        return comprobantes.size();
    }

    /** Todas las veces que se exporto ese comprobante, la mas reciente primero. */
    @Transactional(readOnly = true)
    public List<ExportacionRecibo> historial(ComprobanteNomina comprobante) {
        if (comprobante == null || comprobante.getId() == null) {
            throw new RuntimeException("Indique el comprobante");
        }
        return exportacionRepository.findByComprobanteIdOrderByExportadoEnDesc(comprobante.getId());
    }
}