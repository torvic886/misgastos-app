package com.misgastos.service;

import com.misgastos.model.AuditoriaLog;
import com.misgastos.model.Programacion;
import com.misgastos.repository.NovedadRepository;
import com.misgastos.repository.ProgramacionRepository;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.misgastos.util.Formatos;

/**
 * Reporte de horas cambiadas (mejora 7): los días de una quincena en que las horas guardadas no son
 * las del horario del turno para ese día, cuánto cambian y, si se editaron a mano, quién, cuándo y
 * por qué (tomado del Registro de cambios). Solo lectura. Los días con una novedad que impide
 * trabajar no se listan porque no se pagan (DEC-004).
 */
@Service
@Transactional(readOnly = true)
public class HorasCambiadasService {

    private static final Logger log = LoggerFactory.getLogger(HorasCambiadasService.class);
    private static final DateTimeFormatter DIA = Formatos.FECHA;
    private static final String MARCA_MOTIVO = ". Motivo: ";

    /**
     * Un día con horas distintas al horario del turno. {@code diferenciaMin}: minutos reales menos
     * los del horario (positivo = más horas). Usuario, fecha del cambio y motivo son null si no hay
     * registro de la edición (por ejemplo, horas importadas desde Excel).
     */
    public record HoraCambiada(LocalDate fecha, String persona, String turno, LocalTime horarioInicio,
            LocalTime horarioFin, LocalTime realEntrada, LocalTime realSalida, int diferenciaMin, String usuario,
            LocalDateTime cambiadoEn, String motivo) {
    }

    /** Lo que se necesita de una edición registrada, sin depender de la entidad. */
    record Edicion(String detalle, String usuario, LocalDateTime fecha) {
    }

    private final ProgramacionRepository programacionRepository;
    private final NovedadRepository novedadRepository;
    private final HorarioEspecialService horarioEspecialService;
    private final FestivoService festivoService;
    private final AuditoriaService auditoriaService;

    public HorasCambiadasService(ProgramacionRepository programacionRepository, NovedadRepository novedadRepository,
            HorarioEspecialService horarioEspecialService, FestivoService festivoService,
            AuditoriaService auditoriaService) {
        this.programacionRepository = programacionRepository;
        this.novedadRepository = novedadRepository;
        this.horarioEspecialService = horarioEspecialService;
        this.festivoService = festivoService;
        this.auditoriaService = auditoriaService;
    }

    public List<HoraCambiada> calcular(YearMonth mes, int numeroQuincena) {
        HorasQuincenaService.Quincena q = HorasQuincenaService.quincena(mes, numeroQuincena);
        List<Programacion> filas = programacionRepository.findByFechaBetweenOrderByFechaAscTurnoOrdenAscPosicionAsc(
                q.desde(), q.hasta());
        Set<LocalDate> festivos = festivoService.fechasEntre(q.desde(), q.hasta());
        Map<Long, Set<LocalDate>> sinTrabajo = NovedadesQuincena.diasSinTrabajo(novedadRepository
                .findByFechaDesdeLessThanEqualAndFechaHastaGreaterThanEqualOrderByFechaDesdeAsc(q.hasta(), q.desde()),
                q.desde(), q.hasta());
        List<Edicion> ediciones = new ArrayList<>();
        // Las ediciones pueden hacerse días después: se buscan desde el inicio de la quincena
        for (AuditoriaLog a : auditoriaService.buscar(null, "EDITAR_HORAS_DIA", q.desde(), null)) {
            ediciones.add(new Edicion(a.getDetalles(), a.getUsuario() == null ? null : a.getUsuario().getUsername(),
                    a.getFecha()));
        }

        List<HoraCambiada> lista = new ArrayList<>();
        for (Programacion p : filas) {
            if (sinTrabajo.getOrDefault(p.getEmpleado().getId(), Set.of()).contains(p.getFecha())) {
                continue;
            }
            HorarioEspecialService.Horario h = horarioEspecialService.horarioDelDia(p.getTurno(), p.getFecha(),
                    festivos.contains(p.getFecha()));
            if (h.inicio().equals(p.getHoraEntrada()) && h.fin().equals(p.getHoraSalida())) {
                continue;
            }
            int diferencia = ProgramacionService.minutosTrabajados(p.getHoraEntrada(), p.getHoraSalida())
                    - ProgramacionService.minutosTrabajados(h.inicio(), h.fin());
            Edicion e = ultimaEdicion(ediciones, p);
            lista.add(new HoraCambiada(p.getFecha(), p.getEmpleado().getNombre(), p.getTurno().getNombre(), h.inicio(),
                    h.fin(), p.getHoraEntrada(), p.getHoraSalida(), diferencia, e == null ? null : e.usuario(),
                    e == null ? null : e.fecha(), e == null ? null : motivo(e.detalle())));
        }
        lista.sort(Comparator.comparing(HoraCambiada::persona, String.CASE_INSENSITIVE_ORDER)
                .thenComparing(HoraCambiada::fecha));
        log.debug("Horas cambiadas en {}: {} días", q, lista.size());
        return lista;
    }

    /**
     * La edición más reciente de esa fila que dejó las horas que tiene hoy. El Registro de cambios
     * la anota como "dd/MM/yyyy Nombre (Turno): antes → entrada-salida[. Motivo: ...]".
     */
    static Edicion ultimaEdicion(List<Edicion> ediciones, Programacion p) {
        String prefijo = p.getFecha().format(DIA) + " " + p.getEmpleado().getNombre() + " (" + p.getTurno().getNombre()
                + "): ";
        String horas = "→ " + p.getHoraEntrada() + "-" + p.getHoraSalida();
        Edicion ultima = null;
        for (Edicion e : ediciones) {
            if (e.detalle() != null && e.detalle().startsWith(prefijo) && e.detalle().contains(horas)
                    && (ultima == null || e.fecha().isAfter(ultima.fecha()))) {
                ultima = e;
            }
        }
        return ultima;
    }

    /** El motivo escrito al editar, o "" si no se escribió. */
    static String motivo(String detalle) {
        if (detalle == null) {
            return "";
        }
        int i = detalle.indexOf(MARCA_MOTIVO);
        return i < 0 ? "" : detalle.substring(i + MARCA_MOTIVO.length()).trim();
    }
}
