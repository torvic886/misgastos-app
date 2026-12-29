package com.misgastos.service;

import com.misgastos.model.Festivo;
import com.misgastos.model.NotaCalendario;
import com.misgastos.model.NotaCalendario.Repeticion;
import com.misgastos.model.Tarea;
import com.misgastos.model.TareaFija;
import com.misgastos.model.Usuario;
import com.misgastos.repository.NotaCalendarioRepository;
import com.misgastos.repository.TareaFijaRepository;
import com.misgastos.repository.UsuarioRepository;
import com.misgastos.util.FestivosColombia;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Calendario del negocio (fase 3 de Tareas, DEC-069, TAR-019 a TAR-025): junta en eventos por día las tareas,
 * las tareas fijas (también sus periodos futuros sin crear), las notas del día (DEC-072), los festivos y, para el
 * Administrador general, la renovación de la licencia. Solo guarda las notas.
 */
@Service
public class CalendarioService {

    /** Hasta cuántos meses adelante se muestran los periodos futuros de las tareas fijas (TAR-022). */
    public static final int MESES_FUTUROS = 12;

    /** Hasta cuántos días adelante llega «Próximas» (TAR-033). */
    public static final int DIAS_PROXIMOS = 14;

    public static final int MAX_TEXTO_NOTA = 120;

    /** FESTIVO: guardado en la lista de festivos (cuenta en la nómina); FESTIVO_CALCULADO: de Colombia, sin cargar. */
    public enum Tipo {
        TAREA, FIJA, FIJA_FUTURA, NOTA, FESTIVO, FESTIVO_CALCULADO, LICENCIA
    }

    /**
     * Algo que pasa un día. tarea: la tarea guardada (TAREA y FIJA); fija: la tarea fija (FIJA y FIJA_FUTURA);
     * nota: la nota (NOTA).
     */
    public record Evento(LocalDate fecha, Tipo tipo, String texto, Tarea tarea, TareaFija fija, NotaCalendario nota) {

        public Evento(LocalDate fecha, Tipo tipo, String texto, Tarea tarea, TareaFija fija) {
            this(fecha, tipo, texto, tarea, fija, null);
        }
    }

    private final TareaService tareaService;
    private final TareaFijaRepository fijas;
    private final FestivoService festivos;
    private final NotaCalendarioRepository notas;
    private final UsuarioRepository usuarios;
    private final SesionActual sesion;
    private final AuditoriaService auditoria;

    public CalendarioService(TareaService tareaService, TareaFijaRepository fijas, FestivoService festivos,
            NotaCalendarioRepository notas, UsuarioRepository usuarios, SesionActual sesion,
            AuditoriaService auditoria) {
        this.tareaService = tareaService;
        this.fijas = fijas;
        this.festivos = festivos;
        this.notas = notas;
        this.usuarios = usuarios;
        this.sesion = sesion;
        this.auditoria = auditoria;
    }

    /**
     * Los eventos entre dos fechas, ordenados por día: primero notas, festivos y licencia; luego las tareas por
     * prioridad; al final los periodos futuros. venceLicencia solo se muestra si adminGeneral (TAR-025).
     */
    @Transactional(readOnly = true)
    public List<Evento> eventos(LocalDate desde, LocalDate hasta, LocalDate hoy, boolean adminGeneral,
            LocalDate venceLicencia) {
        List<Evento> lista = new ArrayList<>();
        Set<String> creados = new HashSet<>();
        for (Tarea t : tareaService.todas()) {
            if (t.getTareaFijaId() != null && t.getPeriodo() != null) {
                creados.add(t.getTareaFijaId() + "|" + t.getPeriodo());
            }
            LocalDate f = t.getFechaLimite();
            if (f != null && !f.isBefore(desde) && !f.isAfter(hasta)) {
                lista.add(new Evento(f, t.getTareaFijaId() == null ? Tipo.TAREA : Tipo.FIJA, t.getTitulo(), t, null));
            }
        }
        lista.addAll(futuras(desde, hasta, hoy, creados));
        List<NotaCalendario> todasLasNotas = notas.findAll();
        for (LocalDate d = desde; !d.isAfter(hasta); d = d.plusDays(1)) {
            for (NotaCalendario n : todasLasNotas) {
                if (ocurre(n, d)) {
                    lista.add(new Evento(d, Tipo.NOTA, n.getTexto(), null, null, n));
                }
            }
        }
        Set<LocalDate> guardados = new HashSet<>();
        for (Festivo fe : festivos.listarEntre(desde, hasta)) {
            guardados.add(fe.getFecha());
            lista.add(new Evento(fe.getFecha(), Tipo.FESTIVO, fe.getNombre(), null, null));
        }
        for (int anio = desde.getYear(); anio <= hasta.getYear(); anio++) {
            for (FestivosColombia.FestivoCalculado fc : FestivosColombia.deAnio(anio)) {
                if (!fc.fecha().isBefore(desde) && !fc.fecha().isAfter(hasta) && !guardados.contains(fc.fecha())) {
                    lista.add(new Evento(fc.fecha(), Tipo.FESTIVO_CALCULADO, fc.nombre(), null, null));
                }
            }
        }
        if (adminGeneral && venceLicencia != null && !venceLicencia.isBefore(desde) && !venceLicencia.isAfter(hasta)) {
            lista.add(new Evento(venceLicencia, Tipo.LICENCIA, "Renovación de la licencia", null, null));
        }
        lista.sort(Comparator.comparing(Evento::fecha).thenComparing(CalendarioService::orden));
        return lista;
    }

    /** Lo que falta por hacer (TAR-033). */
    public record Pendientes(List<Evento> vencidas, List<Evento> hoy, List<Evento> proximas) {
    }

    /**
     * TAR-033: tareas vencidas sin hacer, de cualquier fecha; lo de hoy, y lo de los próximos días. Cuentan las
     * tareas pendientes, las fijas que vienen y las notas que se repiten (como «Día de pagos»). Las notas de un
     * solo día y los festivos se ven en el calendario, pero no son algo por hacer.
     */
    @Transactional(readOnly = true)
    public Pendientes pendientes(LocalDateTime ahora) {
        LocalDate hoy = ahora.toLocalDate();
        List<Evento> vencidas = tareaService.todas().stream()
                .filter(t -> t.esPendiente() && TareaService.vencida(t, ahora))
                .sorted(Comparator.comparing(Tarea::getFechaLimite))
                .map(t -> new Evento(t.getFechaLimite(), t.getTareaFijaId() == null ? Tipo.TAREA : Tipo.FIJA,
                        t.getTitulo(), t, null))
                .toList();
        List<Evento> porHacer = eventos(hoy, hoy.plusDays(DIAS_PROXIMOS), hoy, false, null).stream()
                .filter(e -> switch (e.tipo()) {
                    case TAREA, FIJA -> e.tarea().esPendiente() && !TareaService.vencida(e.tarea(), ahora);
                    case FIJA_FUTURA -> true;
                    case NOTA -> e.nota().getRepeticion() != Repeticion.UNA;
                    default -> false;
                }).toList();
        return new Pendientes(vencidas, porHacer.stream().filter(e -> e.fecha().equals(hoy)).toList(),
                porHacer.stream().filter(e -> e.fecha().isAfter(hoy)).toList());
    }

    // ==================== NOTAS DEL DÍA (TAR-030 a TAR-032) ====================

    /**
     * Si la nota cae ese día: la de solo ese día en su fecha; la de cada mes el mismo día de cada mes (si el mes
     * no lo tiene, el último); la de cada año el mismo día y mes (29 de febrero → 28 en años no bisiestos).
     */
    public static boolean ocurre(NotaCalendario n, LocalDate d) {
        LocalDate base = n.getFecha();
        return switch (n.getRepeticion()) {
            case UNA -> base.equals(d);
            case MES -> Math.min(base.getDayOfMonth(), d.lengthOfMonth()) == d.getDayOfMonth();
            case ANIO -> base.getMonthValue() == d.getMonthValue()
                    && Math.min(base.getDayOfMonth(), d.lengthOfMonth()) == d.getDayOfMonth();
        };
    }

    /** TAR-031: quien la escribió o un administrador; las que vienen de los días de pago, solo administradores. */
    public boolean puedeEditar(NotaCalendario n) {
        Usuario yo = actual();
        return yo != null && (TareaService.esAdministrador(yo)
                || (n.getCreadaPor() != null && Objects.equals(n.getCreadaPor().getId(), yo.getId())));
    }

    /** TAR-030: cualquier usuario escribe notas. */
    @Transactional
    public NotaCalendario crearNota(String texto, LocalDate fecha, Repeticion repeticion, NotaCalendario.Color color) {
        Usuario yo = actual();
        if (yo == null) {
            throw new IllegalStateException("No hay una sesión iniciada");
        }
        if (fecha == null) {
            throw new IllegalArgumentException("Elija el día");
        }
        NotaCalendario n = new NotaCalendario();
        n.setFecha(fecha);
        n.setCreadaPor(yo);
        n.setCreadaEn(LocalDateTime.now());
        llenar(n, texto, repeticion, color);
        n = notas.save(n);
        auditoria.registrarCambio("NOTA_CALENDARIO", "Nota «" + n.getTexto() + "» el " + fecha + " (" + n.getRepeticion()
                + ")");
        return n;
    }

    /** Cambia texto, repetición y color; el día sigue siendo el mismo. */
    @Transactional
    public NotaCalendario editarNota(Long id, String texto, Repeticion repeticion, NotaCalendario.Color color) {
        NotaCalendario n = notas.findById(id).orElseThrow(() -> new IllegalArgumentException("La nota ya no existe"));
        if (!puedeEditar(n)) {
            throw new IllegalStateException("Solo quien escribió la nota o un administrador puede cambiarla");
        }
        String antes = n.getTexto();
        llenar(n, texto, repeticion, color);
        n = notas.save(n);
        auditoria.registrarCambio("NOTA_CALENDARIO", "Nota «" + antes + "» → «" + n.getTexto() + "» (" + n.getRepeticion()
                + ")");
        return n;
    }

    /** Borra la nota; si se repite, deja de verse en todos los meses o años. */
    @Transactional
    public void borrarNota(Long id) {
        NotaCalendario n = notas.findById(id).orElseThrow(() -> new IllegalArgumentException("La nota ya no existe"));
        if (!puedeEditar(n)) {
            throw new IllegalStateException("Solo quien escribió la nota o un administrador puede borrarla");
        }
        notas.delete(n);
        auditoria.registrarCambio("NOTA_CALENDARIO", "Nota «" + n.getTexto() + "» borrada");
    }

    private static void llenar(NotaCalendario n, String texto, Repeticion repeticion, NotaCalendario.Color color) {
        String limpio = texto == null ? "" : texto.trim();
        if (limpio.isEmpty()) {
            throw new IllegalArgumentException("Escriba la nota");
        }
        if (limpio.length() > MAX_TEXTO_NOTA) {
            throw new IllegalArgumentException("La nota puede tener hasta " + MAX_TEXTO_NOTA + " caracteres");
        }
        n.setTexto(limpio);
        n.setRepeticion(repeticion == null ? Repeticion.UNA : repeticion);
        n.setColor(color == null ? NotaCalendario.Color.NARANJA : color);
    }

    private Usuario actual() {
        Long id = sesion == null ? null : sesion.getUsuarioId();
        return id == null ? null : usuarios.findById(id).orElse(null);
    }

    /** TAR-022: periodos de las tareas fijas activas que aún no se crearon, desde hoy y hasta 12 meses. */
    private List<Evento> futuras(LocalDate desde, LocalDate hasta, LocalDate hoy, Set<String> creados) {
        List<Evento> lista = new ArrayList<>();
        LocalDate limiteFuturo = hoy.plusMonths(MESES_FUTUROS);
        LocalDate fin = hasta.isBefore(limiteFuturo) ? hasta : limiteFuturo;
        LocalDate inicio = desde.isAfter(hoy) ? desde : hoy;
        if (inicio.isAfter(fin)) {
            return lista;
        }
        for (TareaFija f : fijas.findByActivaTrue()) {
            TareaFijaService.Periodo p = TareaFijaService.periodo(f.getFrecuencia(), inicio);
            while (!p.desde().isAfter(fin)) {
                LocalDate limite = TareaFijaService.fechaLimite(f, p);
                boolean antesDeCrearla = f.getCreadaEn() != null && limite.isBefore(f.getCreadaEn().toLocalDate());
                if (!limite.isBefore(inicio) && !limite.isAfter(fin) && !antesDeCrearla
                        && !creados.contains(f.getId() + "|" + p.clave())) {
                    lista.add(new Evento(limite, Tipo.FIJA_FUTURA, f.getNombre(), null, f));
                }
                p = TareaFijaService.periodo(f.getFrecuencia(), p.hasta().plusDays(1));
            }
        }
        return lista;
    }

    private static int orden(Evento e) {
        return switch (e.tipo()) {
            case NOTA -> 0;
            case FESTIVO, FESTIVO_CALCULADO -> 1;
            case LICENCIA -> 2;
            case TAREA, FIJA -> 10 - (e.tarea().getPrioridad() == null ? 0 : 2 - e.tarea().getPrioridad().ordinal());
            case FIJA_FUTURA -> 20;
        };
    }
}
