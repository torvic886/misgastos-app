package com.misgastos.service;

import com.misgastos.model.Tarea;
import com.misgastos.model.Tarea.Prioridad;
import com.misgastos.model.Usuario;
import com.misgastos.repository.TareaRepository;
import com.misgastos.repository.UsuarioRepository;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Tareas del negocio con avisos (fase 1, DEC-067). Reglas TAR-001 a TAR-009: todos ven todas; cualquiera crea
 * y asigna; editar o borrar solo quien la creó o un administrador; cerrar o reabrir también el responsable;
 * el aviso cae siempre de lunes a jueves.
 */
@Service
public class TareaService {

    private static final Logger log = LoggerFactory.getLogger(TareaService.class);

    public static final int MAX_TITULO = 120;
    public static final List<Integer> DIAS_AVISO = List.of(0, 1, 3, 7);

    /** Lo que se escribe en la ficha de una tarea. */
    public record Datos(String titulo, String detalle, Long responsableId, LocalDate fechaLimite, LocalTime hora,
            Prioridad prioridad, int avisoDias) {
    }

    public enum Situacion {
        VENCIDA, HOY, PRONTO, MAS_ADELANTE, HECHA
    }

    /** Una tarea que avisa a un usuario; propia = es el responsable. */
    public record Aviso(Tarea tarea, Situacion situacion, boolean propia) {
    }

    /** Lo que muestran el número del menú, Inicio y la ventana al entrar. */
    public record Avisos(List<Aviso> lista) {
        public long vencidas() {
            return lista.stream().filter(a -> a.situacion() == Situacion.VENCIDA).count();
        }

        public long proximas() {
            return lista.size() - vencidas();
        }

        public long deHoy() {
            return lista.stream().filter(a -> a.situacion() == Situacion.HOY).count();
        }

        public boolean vacio() {
            return lista.isEmpty();
        }
    }

    /** Color del círculo del menú: lo más urgente que tenga el usuario. */
    public enum Nivel {
        VENCIDA, AVISO, AL_DIA
    }

    /**
     * Círculo sobre «Calendario» en el menú (TAR-010): cuántas tareas tiene pendientes el usuario (las suyas, más
     * las que le avisan aunque no sean suyas) y el color según la más urgente. total = 0: no se muestra.
     */
    public record Insignia(int total, Nivel nivel, Avisos avisos) {
    }

    private final TareaRepository tareas;
    private final UsuarioRepository usuarios;
    private final SesionActual sesion;
    private final AuditoriaService auditoria;

    public TareaService(TareaRepository tareas, UsuarioRepository usuarios, SesionActual sesion,
            AuditoriaService auditoria) {
        this.tareas = tareas;
        this.usuarios = usuarios;
        this.sesion = sesion;
        this.auditoria = auditoria;
    }

    // ==================== FECHAS (TAR-001, TAR-002, TAR-007) ====================

    /**
     * Fecha desde la que avisa: la fecha límite menos los días de aviso; si cae viernes (día de pagos),
     * sábado o domingo, se corre al jueves anterior (TAR-007). Si ya pasó, avisa desde ya.
     */
    public static LocalDate fechaAviso(LocalDate limite, int diasAviso) {
        LocalDate d = limite.minusDays(Math.max(0, diasAviso));
        DayOfWeek dia = d.getDayOfWeek();
        if (dia == DayOfWeek.FRIDAY) {
            return d.minusDays(1);
        }
        if (dia == DayOfWeek.SATURDAY) {
            return d.minusDays(2);
        }
        if (dia == DayOfWeek.SUNDAY) {
            return d.minusDays(3);
        }
        return d;
    }

    /** Vence al pasar su hora; sin hora, al terminar el día (TAR-001). */
    public static boolean vencida(Tarea t, LocalDateTime ahora) {
        if (!t.esPendiente()) {
            return false;
        }
        LocalDateTime limite = t.getHoraLimite() == null ? t.getFechaLimite().plusDays(1).atStartOfDay()
                : t.getFechaLimite().atTime(t.getHoraLimite());
        return !ahora.isBefore(limite);
    }

    public static Situacion situacion(Tarea t, LocalDateTime ahora) {
        if (!t.esPendiente()) {
            return Situacion.HECHA;
        }
        if (vencida(t, ahora)) {
            return Situacion.VENCIDA;
        }
        LocalDate hoy = ahora.toLocalDate();
        if (t.getFechaLimite().equals(hoy)) {
            return Situacion.HOY;
        }
        return fechaAviso(t.getFechaLimite(), t.getAvisoDias()).isAfter(hoy) ? Situacion.MAS_ADELANTE
                : Situacion.PRONTO;
    }

    // ==================== CONSULTAS ====================

    /** Todas las tareas, de todos (TAR-004): pendientes primero, por fecha límite. */
    @Transactional(readOnly = true)
    public List<Tarea> todas() {
        List<Tarea> lista = new ArrayList<>(tareas.findAllByOrderByFechaLimiteAscIdAsc());
        lista.sort(Comparator.comparing((Tarea t) -> !t.esPendiente()).thenComparing(
                t -> t.esPendiente() ? t.getFechaLimite() : LocalDate.MAX)
                .thenComparing(Comparator.comparing(
                        (Tarea t) -> t.getHechaEn() == null ? LocalDateTime.MIN : t.getHechaEn()).reversed()));
        return lista;
    }

    /** Usuarios activos que pueden ser responsables, por nombre. */
    @Transactional(readOnly = true)
    public List<Usuario> responsablesPosibles() {
        return usuarios.findAll().stream().filter(u -> Boolean.TRUE.equals(u.getActivo()))
                .sorted(Comparator.comparing(u -> u.getUsername().toLowerCase())).toList();
    }

    /**
     * Avisos de un usuario (TAR-008): sus tareas en fecha de aviso o vencidas, las de prioridad Alta de los
     * demás en aviso o vencidas y, para el Administrador general, las vencidas de todos.
     */
    @Transactional(readOnly = true)
    public Avisos avisos(Long usuarioId, LocalDateTime ahora) {
        if (usuarioId == null) {
            return new Avisos(List.of());
        }
        boolean general = usuarios.findById(usuarioId).map(u -> "ADMIN_GENERAL".equals(u.getRol())).orElse(false);
        List<Aviso> lista = new ArrayList<>();
        for (Tarea t : tareas.findByEstadoOrderByFechaLimiteAscIdAsc(Tarea.PENDIENTE)) {
            Situacion s = situacion(t, ahora);
            if (s == Situacion.MAS_ADELANTE) {
                continue;
            }
            boolean propia = Objects.equals(t.getResponsable().getId(), usuarioId);
            boolean alta = t.getPrioridad() == Prioridad.ALTA;
            if (propia || alta || (general && s == Situacion.VENCIDA)) {
                lista.add(new Aviso(t, s, propia));
            }
        }
        lista.sort(Comparator.comparing((Aviso a) -> a.situacion().ordinal())
                .thenComparing(a -> a.tarea().getFechaLimite())
                .thenComparing(a -> a.tarea().getHoraLimite() == null ? LocalTime.MAX : a.tarea().getHoraLimite()));
        return new Avisos(lista);
    }

    @Transactional(readOnly = true)
    public Insignia insignia(Long usuarioId, LocalDateTime ahora) {
        Avisos a = avisos(usuarioId, ahora);
        Set<Long> ids = new HashSet<>();
        a.lista().forEach(x -> ids.add(x.tarea().getId()));
        if (usuarioId != null) {
            for (Tarea t : tareas.findByEstadoOrderByFechaLimiteAscIdAsc(Tarea.PENDIENTE)) {
                if (Objects.equals(t.getResponsable().getId(), usuarioId)) {
                    ids.add(t.getId());
                }
            }
        }
        Nivel nivel = a.vencidas() > 0 ? Nivel.VENCIDA : a.vacio() ? Nivel.AL_DIA : Nivel.AVISO;
        return new Insignia(ids.size(), nivel, a);
    }

    // ==================== PERMISOS (TAR-005) ====================

    public boolean puedeEditar(Tarea t) {
        Usuario u = actual();
        return u != null && (esAdministrador(u) || Objects.equals(t.getCreadaPor().getId(), u.getId()));
    }

    public boolean puedeCerrar(Tarea t) {
        Usuario u = actual();
        return u != null && (puedeEditar(t) || Objects.equals(t.getResponsable().getId(), u.getId()));
    }

    public static boolean esAdministrador(Usuario u) {
        return "ADMINISTRADOR".equals(u.getRol()) || "ADMIN".equals(u.getRol()) || "ADMIN_GENERAL".equals(u.getRol());
    }

    private Usuario actual() {
        return sesion == null || sesion.getUsuarioId() == null ? null
                : usuarios.findById(sesion.getUsuarioId()).orElse(null);
    }

    private Usuario exigirUsuario() {
        Usuario u = actual();
        if (u == null) {
            throw new IllegalStateException("No hay una sesión iniciada");
        }
        return u;
    }

    // ==================== CAMBIOS ====================

    /** TAR-001 y TAR-003: crea la tarea; sin responsable queda a nombre de quien la crea. */
    @Transactional
    public Tarea crear(Datos d) {
        Usuario yo = exigirUsuario();
        Tarea t = new Tarea();
        t.setCreadaPor(yo);
        t.setCreadaEn(LocalDateTime.now());
        llenar(t, d, yo);
        t = tareas.save(t);
        auditoria.registrarCambio("TAREA_CREADA", "Tarea «" + t.getTitulo() + "» para "
                + t.getResponsable().getUsername() + ", vence " + t.getFechaLimite());
        log.info("Tarea {} creada por {}", t.getId(), yo.getUsername());
        return t;
    }

    @Transactional
    public Tarea editar(Long id, Datos d) {
        Tarea t = buscar(id);
        if (!puedeEditar(t)) {
            throw new IllegalStateException("Solo quien creó la tarea o un administrador puede editarla");
        }
        if (!t.esPendiente()) {
            throw new IllegalStateException("La tarea ya está hecha: reábrala antes de editarla");
        }
        llenar(t, d, exigirUsuario());
        t = tareas.save(t);
        auditoria.registrarCambio("TAREA_EDITADA", "Tarea «" + t.getTitulo() + "» editada");
        return t;
    }

    /** TAR-006: guarda quién la hizo y cuándo. */
    @Transactional
    public Tarea marcarHecha(Long id) {
        Tarea t = buscar(id);
        if (!puedeCerrar(t)) {
            throw new IllegalStateException("Solo el responsable, quien la creó o un administrador puede cerrarla");
        }
        if (!t.esPendiente()) {
            return t;
        }
        t.setEstado(Tarea.HECHA);
        t.setHechaPor(exigirUsuario());
        t.setHechaEn(LocalDateTime.now());
        t = tareas.save(t);
        auditoria.registrarCambio("TAREA_HECHA", "Tarea «" + t.getTitulo() + "» marcada como hecha");
        return t;
    }

    @Transactional
    public Tarea reabrir(Long id) {
        Tarea t = buscar(id);
        if (!puedeCerrar(t)) {
            throw new IllegalStateException("Solo el responsable, quien la creó o un administrador puede reabrirla");
        }
        if (t.esPendiente()) {
            return t;
        }
        t.setEstado(Tarea.PENDIENTE);
        t.setHechaPor(null);
        t.setHechaEn(null);
        t = tareas.save(t);
        auditoria.registrarCambio("TAREA_REABIERTA", "Tarea «" + t.getTitulo() + "» reabierta");
        return t;
    }

    /** TAR-005 y TAR-006: solo pendientes, y solo quien la creó o un administrador. */
    @Transactional
    public void borrar(Long id) {
        Tarea t = buscar(id);
        if (!puedeEditar(t)) {
            throw new IllegalStateException("Solo quien creó la tarea o un administrador puede borrarla");
        }
        if (!t.esPendiente()) {
            throw new IllegalStateException("Una tarea hecha no se borra: queda como historia");
        }
        tareas.delete(t);
        auditoria.registrarCambio("TAREA_BORRADA", "Tarea «" + t.getTitulo() + "» borrada");
    }

    private Tarea buscar(Long id) {
        return tareas.findById(id).orElseThrow(() -> new IllegalArgumentException("La tarea ya no existe"));
    }

    private void llenar(Tarea t, Datos d, Usuario yo) {
        String titulo = d.titulo() == null ? "" : d.titulo().trim();
        if (titulo.isEmpty()) {
            throw new IllegalArgumentException("La tarea necesita un título");
        }
        if (titulo.length() > MAX_TITULO) {
            throw new IllegalArgumentException("El título puede tener hasta " + MAX_TITULO + " caracteres");
        }
        if (d.fechaLimite() == null) {
            throw new IllegalArgumentException("La tarea necesita una fecha límite");
        }
        if (!DIAS_AVISO.contains(d.avisoDias())) {
            throw new IllegalArgumentException("El aviso previo debe ser de 0, 1, 3 o 7 días");
        }
        Usuario responsable = d.responsableId() == null ? yo
                : usuarios.findById(d.responsableId()).filter(u -> Boolean.TRUE.equals(u.getActivo()))
                        .orElseThrow(() -> new IllegalArgumentException("El responsable no existe o está inactivo"));
        String detalle = d.detalle() == null ? null : d.detalle().trim();
        t.setTitulo(titulo);
        t.setDetalle(detalle == null || detalle.isEmpty() ? null : detalle);
        t.setResponsable(responsable);
        t.setFechaLimite(d.fechaLimite());
        t.setHoraLimite(d.hora());
        t.setPrioridad(d.prioridad() == null ? Prioridad.NORMAL : d.prioridad());
        t.setAvisoDias(d.avisoDias());
    }
}
