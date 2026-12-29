package com.misgastos.service;

import com.misgastos.model.Ventana;
import com.misgastos.model.Descanso;
import com.misgastos.model.EncargadaSemana;
import com.misgastos.model.Programacion;
import com.misgastos.repository.DescansoRepository;
import com.misgastos.repository.EncargadaSemanaRepository;
import com.misgastos.repository.ProgramacionRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import com.misgastos.util.Formatos;

/** Borra la programación de un rango de fechas (ambas incluidas). No toca las novedades. */
@Slf4j
@Service
@Transactional
public class TurnosBorradoService {

    private static final DateTimeFormatter FORMATO = Formatos.FECHA;

    private final ProgramacionRepository programacionRepository;
    private final DescansoRepository descansoRepository;
    private final EncargadaSemanaRepository encargadaSemanaRepository;
    private final AuditoriaService auditoriaService;

    public TurnosBorradoService(ProgramacionRepository programacionRepository,
                                DescansoRepository descansoRepository,
                                EncargadaSemanaRepository encargadaSemanaRepository,
                                AuditoriaService auditoriaService) {
        this.programacionRepository = programacionRepository;
        this.descansoRepository = descansoRepository;
        this.encargadaSemanaRepository = encargadaSemanaRepository;
        this.auditoriaService = auditoriaService;
    }

    public record Conteo(int turnos, int descansos) {
        public boolean vacio() {
            return turnos == 0 && descansos == 0;
        }
    }

    /** Cuenta lo que se borraría, sin cambiar nada. turnoId null = todos. */
    @Transactional(readOnly = true)
    public Conteo contar(LocalDate desde, LocalDate hasta, Long turnoId) {
        validar(desde, hasta);
        return new Conteo(filas(desde, hasta, turnoId).size(), descansos(desde, hasta, turnoId).size());
    }

    @RequierePermiso(value = Ventana.TURNOS, soloAdministrador = true)
    public Conteo borrar(LocalDate desde, LocalDate hasta, Long turnoId, String nombreTurno) {
        validar(desde, hasta);
        List<Programacion> filas = filas(desde, hasta, turnoId);
        List<Descanso> libres = descansos(desde, hasta, turnoId);
        if (filas.isEmpty() && libres.isEmpty()) {
            return new Conteo(0, 0);
        }

        // La encargada es por semana: solo se quita si la semana completa está dentro del rango
        List<EncargadaSemana> encargadas = new ArrayList<>();
        for (LocalDate lunes = ProgramacionService.lunesDe(desde); !lunes.isAfter(hasta); lunes = lunes.plusDays(7)) {
            if (lunes.isBefore(desde) || lunes.plusDays(6).isAfter(hasta)) {
                continue;
            }
            for (EncargadaSemana es : encargadaSemanaRepository.deSemana(lunes)) {
                if (turnoId == null || es.getTurno().getId().equals(turnoId)) {
                    encargadas.add(es);
                }
            }
        }

        programacionRepository.deleteAll(filas);
        descansoRepository.deleteAll(libres);
        encargadaSemanaRepository.deleteAll(encargadas);

        auditoriaService.registrarCambio("BORRAR_RANGO_TURNOS",
                "Del " + desde.format(FORMATO) + " al " + hasta.format(FORMATO) + ", " + nombreTurno + ": "
                        + filas.size() + " turno(s) y " + libres.size() + " descanso(s) borrados");
        log.info("Rango borrado: {} turnos y {} descansos", filas.size(), libres.size());
        return new Conteo(filas.size(), libres.size());
    }

    private List<Programacion> filas(LocalDate desde, LocalDate hasta, Long turnoId) {
        return programacionRepository.findByFechaBetweenOrderByFechaAscTurnoOrdenAscPosicionAsc(desde, hasta)
                .stream()
                .filter(p -> turnoId == null || p.getTurno().getId().equals(turnoId))
                .toList();
    }

    /** Los descansos no pertenecen a un turno: solo se borran al elegir "Todos". */
    private List<Descanso> descansos(LocalDate desde, LocalDate hasta, Long turnoId) {
        return turnoId == null
                ? descansoRepository.findByFechaBetweenOrderByFechaAsc(desde, hasta)
                : List.of();
    }

    private void validar(LocalDate desde, LocalDate hasta) {
        if (desde == null || hasta == null || hasta.isBefore(desde)) {
            throw new RuntimeException("El rango de fechas no es válido");
        }
        if (ChronoUnit.DAYS.between(desde, hasta) >= 400) {
            throw new RuntimeException("El rango de fechas es demasiado grande");
        }
    }
}