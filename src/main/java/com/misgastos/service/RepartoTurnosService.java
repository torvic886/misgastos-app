package com.misgastos.service;

import com.misgastos.model.Descanso;
import com.misgastos.model.Empleado;
import com.misgastos.model.Programacion;
import com.misgastos.repository.DescansoRepository;
import com.misgastos.repository.NovedadRepository;
import com.misgastos.repository.ProgramacionRepository;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Indicador de reparto parejo (mejora 8): cuántas veces le tocó a cada persona cada turno, cuántos
 * domingos trabajó o descansó, cuántos festivos trabajó y sus horas programadas en un periodo.
 * Solo lectura: no cambia turnos ni nómina. Los días con una novedad que impide trabajar no
 * cuentan como trabajados (DEC-004).
 */
@Service
@Transactional(readOnly = true)
public class RepartoTurnosService {

    private static final Logger log = LoggerFactory.getLogger(RepartoTurnosService.class);

    /** Hasta dónde se busca el último domingo libre de cada persona. */
    static final int DIAS_HISTORIAL_DOMINGO = 366;

    /**
     * Una persona en el periodo. {@code porTurno}: veces por id de turno. {@code ultimoDomingoLibre}:
     * el más reciente hasta el fin del periodo, buscando hasta un año atrás; null si no hay.
     */
    public record FilaReparto(Empleado empleado, Map<Long, Integer> porTurno, int domingosTrabajados,
            int domingosLibres, int festivosTrabajados, int minutos, LocalDate ultimoDomingoLibre) {

        public int turnos(Long turnoId) {
            return porTurno.getOrDefault(turnoId, 0);
        }
    }

    private final ProgramacionRepository programacionRepository;
    private final DescansoRepository descansoRepository;
    private final NovedadRepository novedadRepository;
    private final FestivoService festivoService;
    private final EmpleadoService empleadoService;

    public RepartoTurnosService(ProgramacionRepository programacionRepository, DescansoRepository descansoRepository,
            NovedadRepository novedadRepository, FestivoService festivoService, EmpleadoService empleadoService) {
        this.programacionRepository = programacionRepository;
        this.descansoRepository = descansoRepository;
        this.novedadRepository = novedadRepository;
        this.festivoService = festivoService;
        this.empleadoService = empleadoService;
    }

    /** Reparto de las personas vigentes en el periodo, primero quien lleva más tiempo sin domingo libre. */
    public List<FilaReparto> calcular(LocalDate desde, LocalDate hasta) {
        if (desde == null || hasta == null || desde.isAfter(hasta)) {
            throw new RuntimeException("El periodo no es válido");
        }
        List<Programacion> filas = programacionRepository.findByFechaBetweenOrderByFechaAscTurnoOrdenAscPosicionAsc(
                desde, hasta);
        List<Descanso> descansos = descansoRepository.findByFechaBetweenOrderByFechaAsc(
                hasta.minusDays(DIAS_HISTORIAL_DOMINGO), hasta);
        Map<Long, Set<LocalDate>> sinTrabajo = NovedadesQuincena.diasSinTrabajo(novedadRepository
                .findByFechaDesdeLessThanEqualAndFechaHastaGreaterThanEqualOrderByFechaDesdeAsc(hasta, desde),
                desde, hasta);
        List<FilaReparto> resultado = calcular(vigentes(empleadoService.listarTodos(), desde, hasta), filas,
                descansos, festivoService.fechasEntre(desde, hasta), sinTrabajo, desde, hasta);
        log.debug("Reparto calculado del {} al {}: {} personas", desde, hasta, resultado.size());
        return resultado;
    }

    /** El cálculo sin base de datos. {@code descansos} puede traer fechas anteriores a {@code desde}. */
    static List<FilaReparto> calcular(List<Empleado> empleados, List<Programacion> filas, List<Descanso> descansos,
            Set<LocalDate> festivos, Map<Long, Set<LocalDate>> sinTrabajo, LocalDate desde, LocalDate hasta) {
        Map<Long, Acumulado> porPersona = new LinkedHashMap<>();
        for (Empleado e : empleados) {
            porPersona.put(e.getId(), new Acumulado(e));
        }
        for (Programacion p : filas) {
            Acumulado a = porPersona.get(p.getEmpleado().getId());
            if (a == null || p.getFecha().isBefore(desde) || p.getFecha().isAfter(hasta)
                    || sinTrabajo.getOrDefault(a.empleado.getId(), Set.of()).contains(p.getFecha())) {
                continue;
            }
            a.porTurno.merge(p.getTurno().getId(), 1, Integer::sum);
            a.minutos += ProgramacionService.minutosTrabajados(p.getHoraEntrada(), p.getHoraSalida());
            if (p.getFecha().getDayOfWeek() == DayOfWeek.SUNDAY) {
                a.domingosTrabajados++;
            } else if (festivos.contains(p.getFecha())) {
                a.festivosTrabajados++;
            }
        }
        for (Descanso d : descansos) {
            Acumulado a = porPersona.get(d.getEmpleado().getId());
            if (a == null || d.getFecha().getDayOfWeek() != DayOfWeek.SUNDAY || d.getFecha().isAfter(hasta)) {
                continue;
            }
            if (!d.getFecha().isBefore(desde)) {
                a.domingosLibres++;
            }
            if (a.ultimoDomingoLibre == null || d.getFecha().isAfter(a.ultimoDomingoLibre)) {
                a.ultimoDomingoLibre = d.getFecha();
            }
        }
        List<FilaReparto> lista = new ArrayList<>();
        for (Acumulado a : porPersona.values()) {
            lista.add(new FilaReparto(a.empleado, Map.copyOf(a.porTurno), a.domingosTrabajados, a.domingosLibres,
                    a.festivosTrabajados, a.minutos, a.ultimoDomingoLibre));
        }
        lista.sort(Comparator.comparing(FilaReparto::ultimoDomingoLibre, Comparator.nullsFirst(Comparator.naturalOrder()))
                .thenComparing(f -> f.empleado().getNombre(), String.CASE_INSENSITIVE_ORDER));
        return lista;
    }

    private static List<Empleado> vigentes(Collection<Empleado> todos, LocalDate desde, LocalDate hasta) {
        List<Empleado> lista = new ArrayList<>();
        for (Empleado e : todos) {
            boolean ingreso = e.getFechaIngreso() != null && !e.getFechaIngreso().isAfter(hasta);
            boolean noRetirado = e.getFechaRetiro() == null || !e.getFechaRetiro().isBefore(desde);
            if (ingreso && noRetirado) {
                lista.add(e);
            }
        }
        return lista;
    }

    private static final class Acumulado {
        private final Empleado empleado;
        private final Map<Long, Integer> porTurno = new HashMap<>();
        private int domingosTrabajados;
        private int domingosLibres;
        private int festivosTrabajados;
        private int minutos;
        private LocalDate ultimoDomingoLibre;

        private Acumulado(Empleado empleado) {
            this.empleado = empleado;
        }
    }
}
