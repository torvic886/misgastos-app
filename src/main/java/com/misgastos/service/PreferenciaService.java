package com.misgastos.service;

import com.misgastos.model.Ventana;
import com.misgastos.model.DiaSemanaEs;
import com.misgastos.model.Empleado;
import com.misgastos.model.PreferenciaEmpleado;
import com.misgastos.repository.EmpleadoRepository;
import com.misgastos.repository.PreferenciaEmpleadoRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Días de la semana en que una persona normalmente descansa. Solo sugieren y avisan:
 * nunca bloquean la programación. Los carga quien administra, desde el modal de Empleado.
 */
@Service
@Transactional
public class PreferenciaService {

    private static final Logger log = LoggerFactory.getLogger(PreferenciaService.class);
    private static final String TIPO = PreferenciaEmpleado.DESCANSO_PREFERIDO;

    @Autowired
    private PreferenciaEmpleadoRepository preferenciaRepository;

    @Autowired
    private EmpleadoRepository empleadoRepository;

    @Autowired
    private AuditoriaService auditoriaService;

    /** Días preferidos de una persona (nombres del enum DiaSemanaEs), de lunes a domingo. */
    @Transactional(readOnly = true)
    public Set<String> diasDeDescanso(Long empleadoId) {
        if (empleadoId == null) {
            return new LinkedHashSet<>();
        }
        List<String> dias = new ArrayList<>();
        for (PreferenciaEmpleado p : preferenciaRepository.findByEmpleadoId(empleadoId)) {
            if (TIPO.equals(p.getTipo())) {
                dias.add(p.getDiaSemana());
            }
        }
        return ordenar(dias);
    }

    /** Días preferidos de todas las personas que tienen alguno. Para los avisos del Ingreso rápido. */
    @Transactional(readOnly = true)
    public Map<Long, Set<String>> diasDeTodos() {
        Map<Long, List<String>> crudo = new HashMap<>();
        for (PreferenciaEmpleado p : preferenciaRepository.findByTipo(TIPO)) {
            crudo.computeIfAbsent(p.getEmpleadoId(), k -> new ArrayList<>()).add(p.getDiaSemana());
        }
        Map<Long, Set<String>> resultado = new HashMap<>();
        crudo.forEach((id, dias) -> resultado.put(id, ordenar(dias)));
        log.debug("Días preferidos cargados para {} personas", resultado.size());
        return resultado;
    }

    /**
     * Deja exactamente esos días como preferidos de la persona: agrega los nuevos y quita los
     * desmarcados. Devuelve true si algo cambió. Lista vacía = sin días preferidos.
     */
    @RequierePermiso(Ventana.TURNOS)
    public boolean guardarDias(Long empleadoId, Collection<String> dias) {
        Empleado e = empleadoRepository.findById(empleadoId)
                .orElseThrow(() -> new RuntimeException("El empleado no existe"));

        Set<String> nuevos = new LinkedHashSet<>();
        if (dias != null) {
            for (String d : dias) {
                try {
                    nuevos.add(DiaSemanaEs.valueOf(d).name());
                } catch (IllegalArgumentException | NullPointerException ex) {
                    throw new RuntimeException("Día de la semana no válido: " + d);
                }
            }
        }

        List<PreferenciaEmpleado> actuales = new ArrayList<>();
        for (PreferenciaEmpleado p : preferenciaRepository.findByEmpleadoId(empleadoId)) {
            if (TIPO.equals(p.getTipo())) {
                actuales.add(p);
            }
        }
        Set<String> antes = ordenar(actuales.stream().map(PreferenciaEmpleado::getDiaSemana)
                .collect(Collectors.toList()));
        Set<String> despues = ordenar(nuevos);

        if (antes.equals(despues)) {
            log.debug("Días preferidos sin cambios para el empleado {}", empleadoId);
            return false;
        }

        for (PreferenciaEmpleado p : actuales) {
            if (!despues.contains(p.getDiaSemana())) {
                preferenciaRepository.delete(p);
            }
        }
        for (String dia : despues) {
            if (!antes.contains(dia)) {
                PreferenciaEmpleado p = new PreferenciaEmpleado();
                p.setEmpleadoId(empleadoId);
                p.setDiaSemana(dia);
                p.setTipo(TIPO);
                preferenciaRepository.save(p);
            }
        }

        log.info("Días preferidos de descanso actualizados");
        log.debug("Empleado {}: {} -> {}", empleadoId, antes, despues);
        auditoriaService.registrarCambio("EDITAR_DIAS_DESCANSO",
                "Empleado " + e.getNombre() + ": días preferidos de descanso " + texto(antes)
                        + " → " + texto(despues));
        return true;
    }

    private static Set<String> ordenar(Collection<String> dias) {
        return dias.stream()
                .sorted(Comparator.comparingInt((String d) -> DiaSemanaEs.valueOf(d).ordinal()))
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    private static String texto(Set<String> dias) {
        return dias.isEmpty() ? "ninguno" : String.join(", ", dias);
    }
}