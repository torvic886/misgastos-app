package com.misgastos.service;

import com.misgastos.model.Ventana;
import com.misgastos.model.Categoria;
import com.misgastos.model.Gasto;
import com.misgastos.model.Subcategoria;
import com.misgastos.model.Tarea;
import com.misgastos.model.Tarea.Prioridad;
import com.misgastos.model.TareaFija;
import com.misgastos.model.TareaFija.Frecuencia;
import com.misgastos.model.Usuario;
import com.misgastos.repository.CategoriaRepository;
import com.misgastos.repository.GastoRepository;
import com.misgastos.repository.SubcategoriaRepository;
import com.misgastos.repository.TareaFijaRepository;
import com.misgastos.repository.TareaRepository;
import com.misgastos.repository.UsuarioRepository;
import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.Month;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.time.temporal.IsoFields;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Tareas fijas (fase 2 de Tareas, DEC-068, TAR-011 a TAR-018): lo que se repite cada semana, quincena, mes o
 * año. Cada periodo se crea solo como una tarea normal; al hacerla se puede registrar el gasto.
 */
@Service
public class TareaFijaService {

    private static final Logger log = LoggerFactory.getLogger(TareaFijaService.class);
    private static final Locale CO = Locale.forLanguageTag("es-CO");
    private static final DateTimeFormatter DDMM = DateTimeFormatter.ofPattern("dd/MM");

    /** Lo que se escribe en la ficha de una tarea fija. categoriaId y subcategoriaId: ambos o ninguno. */
    public record Datos(String nombre, String detalle, Frecuencia frecuencia, int dia, Integer mes,
            Long responsableId, Prioridad prioridad, int avisoDias, Long categoriaId, Long subcategoriaId) {
    }

    /** Un periodo: clave guardada en la tarea, fechas y cómo se nombra. */
    public record Periodo(String clave, LocalDate desde, LocalDate hasta, String etiqueta) {
    }

    /** El gasto que se registra al hacerla (TAR-015). */
    public record GastoPedido(BigDecimal valor, Long categoriaId, Long subcategoriaId, LocalDate fecha) {
    }

    public enum Punto {
        A_TIEMPO, TARDE, PENDIENTE
    }

    /** Una fila de la vista «Se repiten»: la tarea fija, la tarea del periodo actual y los últimos periodos. */
    public record Fila(TareaFija fija, Tarea actual, List<Punto> historial) {
    }

    private final TareaFijaRepository fijas;
    private final TareaRepository tareas;
    private final UsuarioRepository usuarios;
    private final CategoriaRepository categorias;
    private final SubcategoriaRepository subcategorias;
    private final GastoRepository gastos;
    private final GastoService gastoService;
    private final TareaService tareaService;
    private final SesionActual sesion;
    private final AuditoriaService auditoria;

    public TareaFijaService(TareaFijaRepository fijas, TareaRepository tareas, UsuarioRepository usuarios,
            CategoriaRepository categorias, SubcategoriaRepository subcategorias, GastoRepository gastos,
            GastoService gastoService, TareaService tareaService, SesionActual sesion, AuditoriaService auditoria) {
        this.fijas = fijas;
        this.tareas = tareas;
        this.usuarios = usuarios;
        this.categorias = categorias;
        this.subcategorias = subcategorias;
        this.gastos = gastos;
        this.gastoService = gastoService;
        this.tareaService = tareaService;
        this.sesion = sesion;
        this.auditoria = auditoria;
    }

    // ==================== PERIODOS Y FECHAS ====================

    /** El periodo que contiene la fecha: semana lunes–domingo, quincena 1–15 / 16–fin, mes o año. */
    public static Periodo periodo(Frecuencia f, LocalDate fecha) {
        return switch (f) {
            case SEMANA -> {
                LocalDate lunes = fecha.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
                int semana = lunes.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR);
                int anio = lunes.get(IsoFields.WEEK_BASED_YEAR);
                yield new Periodo(String.format("%d-W%02d", anio, semana), lunes, lunes.plusDays(6),
                        "semana del " + lunes.format(DDMM));
            }
            case QUINCENA -> {
                boolean primera = fecha.getDayOfMonth() <= 15;
                LocalDate desde = fecha.withDayOfMonth(primera ? 1 : 16);
                LocalDate hasta = primera ? fecha.withDayOfMonth(15) : fecha.with(TemporalAdjusters.lastDayOfMonth());
                yield new Periodo(String.format("%d-%02d-Q%d", fecha.getYear(), fecha.getMonthValue(), primera ? 1 : 2),
                        desde, hasta, (primera ? "1ª" : "2ª") + " quincena de " + mes(fecha));
            }
            case MES -> new Periodo(String.format("%d-%02d", fecha.getYear(), fecha.getMonthValue()),
                    fecha.withDayOfMonth(1), fecha.with(TemporalAdjusters.lastDayOfMonth()), mes(fecha));
            case ANIO -> new Periodo(String.valueOf(fecha.getYear()), fecha.withDayOfYear(1),
                    fecha.with(TemporalAdjusters.lastDayOfYear()), String.valueOf(fecha.getYear()));
        };
    }

    private static String mes(LocalDate f) {
        return f.getMonth().getDisplayName(TextStyle.FULL, CO) + " " + f.getYear();
    }

    /** Fecha límite dentro del periodo; un día que no existe pasa al último del mes (o de la quincena). */
    public static LocalDate fechaLimite(Frecuencia f, int dia, Integer mes, Periodo p) {
        return switch (f) {
            case SEMANA -> p.desde().plusDays(Math.max(1, Math.min(7, dia)) - 1L);
            case QUINCENA -> {
                LocalDate d = p.desde().plusDays(Math.max(1, dia) - 1L);
                yield d.isAfter(p.hasta()) ? p.hasta() : d;
            }
            case MES -> p.desde().withDayOfMonth(Math.min(Math.max(1, dia), p.desde().lengthOfMonth()));
            case ANIO -> {
                LocalDate primero = LocalDate.of(p.desde().getYear(), mes == null ? 1 : mes, 1);
                yield primero.withDayOfMonth(Math.min(Math.max(1, dia), primero.lengthOfMonth()));
            }
        };
    }

    public static LocalDate fechaLimite(TareaFija t, Periodo p) {
        return fechaLimite(t.getFrecuencia(), t.getDia(), t.getMes(), p);
    }

    /** «Cada mes, día 5», «Cada semana, viernes», «Cada año, 30 de abril». */
    public static String cuando(Frecuencia f, int dia, Integer mes) {
        return switch (f) {
            case SEMANA -> "Cada semana, " + DayOfWeek.of(Math.max(1, Math.min(7, dia))).getDisplayName(TextStyle.FULL, CO);
            case QUINCENA -> "Cada quincena, días " + dia + " y " + (dia + 15);
            case MES -> "Cada mes, día " + dia;
            case ANIO -> "Cada año, " + dia + " de "
                    + Month.of(mes == null ? 1 : mes).getDisplayName(TextStyle.FULL, CO);
        };
    }

    // ==================== CREACIÓN AUTOMÁTICA (TAR-013, TAR-014) ====================

    /**
     * Crea la tarea del periodo actual de cada tarea fija activa que aún no la tenga. Nunca dos veces el mismo
     * periodo; tras varios periodos cerrado, solo el actual. Si la tarea fija se creó cuando la fecha límite de
     * este periodo ya había pasado, empieza en el siguiente. Devuelve cuántas creó.
     */
    @Transactional
    public synchronized int crearPeriodosPendientes(LocalDate hoy) {
        int creadas = 0;
        for (TareaFija f : fijas.findByActivaTrue()) {
            Periodo p = periodo(f.getFrecuencia(), hoy);
            LocalDate limite = fechaLimite(f, p);
            if (f.getCreadaEn() != null && limite.isBefore(f.getCreadaEn().toLocalDate())) {
                continue;
            }
            if (tareas.existsByTareaFijaIdAndPeriodo(f.getId(), p.clave())) {
                continue;
            }
            Tarea t = new Tarea();
            String titulo = f.getNombre() + " · " + p.etiqueta();
            t.setTitulo(titulo.length() > TareaService.MAX_TITULO ? titulo.substring(0, TareaService.MAX_TITULO) : titulo);
            t.setDetalle(f.getDetalle());
            t.setResponsable(f.getResponsable());
            t.setCreadaPor(f.getCreadaPor());
            t.setFechaLimite(limite);
            t.setPrioridad(f.getPrioridad());
            t.setAvisoDias(f.getAvisoDias());
            t.setCreadaEn(LocalDateTime.now());
            t.setTareaFijaId(f.getId());
            t.setPeriodo(p.clave());
            tareas.save(t);
            creadas++;
        }
        if (creadas > 0) {
            log.info("Tareas fijas: {} tareas del periodo creadas", creadas);
        }
        return creadas;
    }

    // ==================== CONSULTAS ====================

    /** Las tareas fijas con la tarea del periodo actual y sus últimos periodos (TAR-017). */
    @Transactional(readOnly = true)
    public List<Fila> filas(LocalDate hoy, int puntos) {
        List<Fila> lista = new ArrayList<>();
        for (TareaFija f : fijas.findAllByOrderByNombreAsc()) {
            String clave = periodo(f.getFrecuencia(), hoy).clave();
            List<Tarea> deEsta = tareas.findByTareaFijaIdOrderByFechaLimiteDesc(f.getId());
            Tarea actual = deEsta.stream().filter(t -> clave.equals(t.getPeriodo())).findFirst().orElse(null);
            List<Punto> historial = new ArrayList<>();
            for (Tarea t : deEsta) {
                if (historial.size() >= puntos) {
                    break;
                }
                historial.add(0, punto(t, hoy));
            }
            lista.add(new Fila(f, actual, historial));
        }
        return lista;
    }

    /** Verde: hecha hasta su fecha límite. Rojo: hecha tarde o vencida sin hacer. Gris: aún a tiempo. */
    static Punto punto(Tarea t, LocalDate hoy) {
        if (!t.esPendiente()) {
            return t.getHechaEn() != null && !t.getHechaEn().toLocalDate().isAfter(t.getFechaLimite()) ? Punto.A_TIEMPO
                    : Punto.TARDE;
        }
        return t.getFechaLimite().isBefore(hoy) ? Punto.TARDE : Punto.PENDIENTE;
    }

    @Transactional(readOnly = true)
    public Optional<TareaFija> buscar(Long id) {
        return id == null ? Optional.empty() : fijas.findById(id);
    }

    /** El valor del último gasto registrado con esta tarea fija, para proponerlo (solo como guía). */
    @Transactional(readOnly = true)
    public Optional<BigDecimal> valorAnterior(Long fijaId) {
        for (Tarea t : tareas.findByTareaFijaIdOrderByFechaLimiteDesc(fijaId)) {
            if (t.getGastoId() != null) {
                Optional<BigDecimal> v = gastos.findById(t.getGastoId()).map(Gasto::getValorTotal);
                if (v.isPresent()) {
                    return v;
                }
            }
        }
        return Optional.empty();
    }

    // ==================== PERMISOS (TAR-012) ====================

    public boolean puedeEditar(TareaFija f) {
        Usuario u = actual();
        return u != null && (TareaService.esAdministrador(u) || Objects.equals(f.getCreadaPor().getId(), u.getId()));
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

    // ==================== CAMBIOS (TAR-011, TAR-016) ====================

    @Transactional
    public TareaFija crear(Datos d) {
        Usuario yo = exigirUsuario();
        TareaFija f = new TareaFija();
        f.setCreadaPor(yo);
        f.setCreadaEn(LocalDateTime.now());
        llenar(f, d, yo);
        f = fijas.save(f);
        auditoria.registrarCambio("TAREA_FIJA_CREADA", "Tarea fija «" + f.getNombre() + "», "
                + cuando(f.getFrecuencia(), f.getDia(), f.getMes()).toLowerCase(CO));
        return f;
    }

    /** Cambia solo los periodos que aún no se han creado; lo ya creado y el historial no cambian. */
    @Transactional
    public TareaFija editar(Long id, Datos d) {
        TareaFija f = fijas.findById(id).orElseThrow(() -> new IllegalArgumentException("La tarea fija ya no existe"));
        if (!puedeEditar(f)) {
            throw new IllegalStateException("Solo quien creó la tarea fija o un administrador puede editarla");
        }
        llenar(f, d, exigirUsuario());
        f = fijas.save(f);
        auditoria.registrarCambio("TAREA_FIJA_EDITADA", "Tarea fija «" + f.getNombre() + "» editada (desde el "
                + "siguiente periodo)");
        return f;
    }

    @Transactional
    public TareaFija pausar(Long id, boolean pausada) {
        TareaFija f = fijas.findById(id).orElseThrow(() -> new IllegalArgumentException("La tarea fija ya no existe"));
        if (!puedeEditar(f)) {
            throw new IllegalStateException("Solo quien creó la tarea fija o un administrador puede pausarla");
        }
        f.setActiva(!pausada);
        f = fijas.save(f);
        auditoria.registrarCambio(pausada ? "TAREA_FIJA_PAUSADA" : "TAREA_FIJA_REACTIVADA",
                "Tarea fija «" + f.getNombre() + "» " + (pausada ? "pausada" : "reactivada"));
        return f;
    }

    /** Sin periodos creados se borra; con historial solo se pausa. true = se borró. */
    @Transactional
    public boolean borrar(Long id) {
        TareaFija f = fijas.findById(id).orElseThrow(() -> new IllegalArgumentException("La tarea fija ya no existe"));
        if (!puedeEditar(f)) {
            throw new IllegalStateException("Solo quien creó la tarea fija o un administrador puede borrarla");
        }
        if (tareas.countByTareaFijaId(id) > 0) {
            f.setActiva(false);
            fijas.save(f);
            auditoria.registrarCambio("TAREA_FIJA_PAUSADA", "Tarea fija «" + f.getNombre()
                    + "» pausada al borrarla: tiene historial");
            return false;
        }
        fijas.delete(f);
        auditoria.registrarCambio("TAREA_FIJA_BORRADA", "Tarea fija «" + f.getNombre() + "» borrada");
        return true;
    }

    private void llenar(TareaFija f, Datos d, Usuario yo) {
        String nombre = d.nombre() == null ? "" : d.nombre().trim();
        if (nombre.isEmpty()) {
            throw new IllegalArgumentException("La tarea fija necesita un nombre");
        }
        if (nombre.length() > TareaService.MAX_TITULO) {
            throw new IllegalArgumentException("El nombre puede tener hasta " + TareaService.MAX_TITULO + " caracteres");
        }
        if (d.frecuencia() == null) {
            throw new IllegalArgumentException("Elija cada cuánto se repite");
        }
        int maximo = switch (d.frecuencia()) {
            case SEMANA -> 7;
            case QUINCENA -> 15;
            case MES, ANIO -> 31;
        };
        if (d.dia() < 1 || d.dia() > maximo) {
            throw new IllegalArgumentException("El día debe estar entre 1 y " + maximo);
        }
        if (d.frecuencia() == Frecuencia.ANIO && (d.mes() == null || d.mes() < 1 || d.mes() > 12)) {
            throw new IllegalArgumentException("Elija el mes");
        }
        if (!TareaService.DIAS_AVISO.contains(d.avisoDias())) {
            throw new IllegalArgumentException("El aviso previo debe ser de 0, 1, 3 o 7 días");
        }
        if ((d.categoriaId() == null) != (d.subcategoriaId() == null)) {
            throw new IllegalArgumentException("Para registrar el gasto elija categoría y subcategoría");
        }
        Categoria cat = null;
        Subcategoria sub = null;
        if (d.categoriaId() != null) {
            cat = categorias.findById(d.categoriaId())
                    .orElseThrow(() -> new IllegalArgumentException("La categoría no existe"));
            sub = subcategorias.findById(d.subcategoriaId())
                    .orElseThrow(() -> new IllegalArgumentException("La subcategoría no existe"));
            if (!Objects.equals(sub.getCategoria().getId(), cat.getId())) {
                throw new IllegalArgumentException("La subcategoría no es de esa categoría");
            }
        }
        Usuario responsable = d.responsableId() == null ? yo
                : usuarios.findById(d.responsableId()).filter(u -> Boolean.TRUE.equals(u.getActivo()))
                        .orElseThrow(() -> new IllegalArgumentException("El responsable no existe o está inactivo"));
        String detalle = d.detalle() == null ? null : d.detalle().trim();
        f.setNombre(nombre);
        f.setDetalle(detalle == null || detalle.isEmpty() ? null : detalle);
        f.setFrecuencia(d.frecuencia());
        f.setDia(d.dia());
        f.setMes(d.frecuencia() == Frecuencia.ANIO ? d.mes() : null);
        f.setResponsable(responsable);
        f.setPrioridad(d.prioridad() == null ? Prioridad.NORMAL : d.prioridad());
        f.setAvisoDias(d.avisoDias());
        f.setCategoria(cat);
        f.setSubcategoria(sub);
    }

    // ==================== EXPORTAR E IMPORTAR (TAR-018) ====================

    /** Lo que dejó la importación: cuántas se crearon y qué no se pudo cargar tal cual. */
    public record ResultadoImportar(int fijasNuevas, int fijasExistentes, int tareasNuevas, int tareasExistentes,
            List<String> avisos) {
    }

    /** Tareas fijas (activas y pausadas) y tareas pendientes; sin historial de hechas ni gastos. */
    @Transactional(readOnly = true)
    public ArchivoTareas.Contenido exportar() {
        List<ArchivoTareas.FijaArchivo> lf = new ArrayList<>();
        Map<Long, String> nombres = new HashMap<>();
        for (TareaFija f : fijas.findAllByOrderByNombreAsc()) {
            nombres.put(f.getId(), f.getNombre());
            lf.add(new ArchivoTareas.FijaArchivo(f.getNombre(), f.getDetalle(), f.getFrecuencia(), f.getDia(), f.getMes(),
                    f.getResponsable().getUsername(), f.getPrioridad(), f.getAvisoDias(),
                    f.getCategoria() == null ? null : f.getCategoria().getNombre(),
                    f.getSubcategoria() == null ? null : f.getSubcategoria().getNombre(), Boolean.TRUE.equals(f.getActiva())));
        }
        List<ArchivoTareas.TareaArchivo> lt = new ArrayList<>();
        for (Tarea t : tareas.findByEstadoOrderByFechaLimiteAscIdAsc(Tarea.PENDIENTE)) {
            String fija = t.getTareaFijaId() == null ? null : nombres.get(t.getTareaFijaId());
            lt.add(new ArchivoTareas.TareaArchivo(t.getTitulo(), t.getDetalle(), t.getResponsable().getUsername(),
                    t.getFechaLimite(), t.getHoraLimite(), t.getPrioridad(), t.getAvisoDias(), fija,
                    fija == null ? null : t.getPeriodo()));
        }
        return new ArchivoTareas.Contenido(lf, lt);
    }

    /**
     * Carga el archivo sin duplicar: una tarea fija con el mismo nombre y frecuencia ya existente se reutiliza;
     * una tarea pendiente igual (título, fecha y responsable) o el mismo periodo de una fija no se repite.
     * Responsable inexistente o inactivo: queda a nombre de quien importa. Categoría inexistente: la fija queda
     * sin registro de gasto. Todo o nada.
     */
    @Transactional
    public ResultadoImportar importar(ArchivoTareas.Contenido c) {
        Usuario yo = exigirUsuario();
        List<String> avisos = new ArrayList<>();
        Map<String, TareaFija> porNombre = new HashMap<>();
        for (TareaFija f : fijas.findAll()) {
            porNombre.putIfAbsent(f.getNombre().toLowerCase(CO), f);
        }
        int fijasNuevas = 0;
        int fijasExistentes = 0;
        for (ArchivoTareas.FijaArchivo a : c.fijas()) {
            TareaFija ya = porNombre.get(a.nombre().toLowerCase(CO));
            if (ya != null && ya.getFrecuencia() == a.frecuencia()) {
                fijasExistentes++;
                continue;
            }
            TareaFija f = new TareaFija();
            f.setNombre(a.nombre());
            f.setDetalle(a.detalle());
            f.setFrecuencia(a.frecuencia());
            f.setDia(a.dia());
            f.setMes(a.frecuencia() == Frecuencia.ANIO ? a.mes() : null);
            f.setResponsable(usuarioOYo(a.responsable(), yo, "la tarea fija «" + a.nombre() + "»", avisos));
            f.setCreadaPor(yo);
            f.setCreadaEn(LocalDateTime.now());
            f.setPrioridad(a.prioridad());
            f.setAvisoDias(a.avisoDias());
            f.setActiva(a.activa());
            if (a.categoria() != null) {
                Optional<Categoria> cat = categorias.findByNombreIgnoreCase(a.categoria());
                Optional<Subcategoria> sub = cat.flatMap(x -> a.subcategoria() == null ? Optional.empty()
                        : subcategorias.findByCategoriaIdAndNombreIgnoreCase(x.getId(), a.subcategoria()));
                if (cat.isPresent() && sub.isPresent()) {
                    f.setCategoria(cat.get());
                    f.setSubcategoria(sub.get());
                } else {
                    avisos.add("«" + a.nombre() + "»: no existe la categoría «" + a.categoria() + " › "
                            + a.subcategoria() + "»; quedó sin registro de gasto");
                }
            }
            f = fijas.save(f);
            porNombre.put(f.getNombre().toLowerCase(CO), f);
            fijasNuevas++;
        }
        List<Tarea> pendientes = tareas.findByEstadoOrderByFechaLimiteAscIdAsc(Tarea.PENDIENTE);
        int tareasNuevas = 0;
        int tareasExistentes = 0;
        for (ArchivoTareas.TareaArchivo a : c.tareas()) {
            TareaFija fija = a.fija() == null ? null : porNombre.get(a.fija().toLowerCase(CO));
            Usuario responsable = usuarioOYo(a.responsable(), yo, "la tarea «" + a.titulo() + "»", avisos);
            boolean repetida = fija != null && a.periodo() != null
                    ? tareas.existsByTareaFijaIdAndPeriodo(fija.getId(), a.periodo())
                    : pendientes.stream().anyMatch(t -> t.getTitulo().equalsIgnoreCase(a.titulo())
                            && t.getFechaLimite().equals(a.fecha())
                            && Objects.equals(t.getResponsable().getId(), responsable.getId()));
            if (repetida) {
                tareasExistentes++;
                continue;
            }
            Tarea t = new Tarea();
            t.setTitulo(a.titulo());
            t.setDetalle(a.detalle());
            t.setResponsable(responsable);
            t.setCreadaPor(yo);
            t.setFechaLimite(a.fecha());
            t.setHoraLimite(a.hora());
            t.setPrioridad(a.prioridad());
            t.setAvisoDias(a.avisoDias());
            t.setCreadaEn(LocalDateTime.now());
            if (fija != null && a.periodo() != null) {
                t.setTareaFijaId(fija.getId());
                t.setPeriodo(a.periodo());
            }
            tareas.save(t);
            tareasNuevas++;
        }
        auditoria.registrarCambio("TAREAS_IMPORTADAS", "Importadas " + fijasNuevas + " tareas fijas y " + tareasNuevas
                + " tareas pendientes desde archivo");
        return new ResultadoImportar(fijasNuevas, fijasExistentes, tareasNuevas, tareasExistentes, avisos);
    }

    private Usuario usuarioOYo(String username, Usuario yo, String que, List<String> avisos) {
        Optional<Usuario> u = username == null ? Optional.empty()
                : usuarios.findByUsername(username).filter(x -> Boolean.TRUE.equals(x.getActivo()));
        if (u.isPresent()) {
            return u.get();
        }
        avisos.add("No existe el usuario «" + username + "»: " + que + " quedó a nombre de " + yo.getUsername());
        return yo;
    }

    // ==================== HACERLA (TAR-015) ====================

    /**
     * «Ya lo hice»: con gasto, lo registra con las reglas de Mis Gastos y lo liga a la tarea; si el gasto falla,
     * la tarea sigue pendiente (todo o nada).
     */
    @Transactional
    @RequierePermiso(Ventana.TAREAS)
    public Tarea hacer(Long tareaId, GastoPedido gasto) {
        Tarea t = tareas.findById(tareaId).orElseThrow(() -> new IllegalArgumentException("La tarea ya no existe"));
        if (!tareaService.puedeCerrar(t)) {
            throw new IllegalStateException("Solo el responsable, quien la creó o un administrador puede cerrarla");
        }
        if (!t.esPendiente()) {
            return t;
        }
        if (gasto != null) {
            if (gasto.valor() == null || gasto.valor().signum() <= 0) {
                throw new IllegalArgumentException("Escriba el valor del pago");
            }
            if (gasto.categoriaId() == null || gasto.subcategoriaId() == null) {
                throw new IllegalArgumentException("Elija la categoría y la subcategoría del gasto");
            }
            Usuario yo = exigirUsuario();
            String producto = t.getTareaFijaId() == null ? t.getTitulo()
                    : fijas.findById(t.getTareaFijaId()).map(TareaFija::getNombre).orElse(t.getTitulo());
            Gasto g = gastoService.registrarGasto(yo.getId(), gasto.categoriaId(), gasto.subcategoriaId(), producto, 1,
                    gasto.valor(), "Tarea: " + t.getTitulo(), null, null, gasto.fecha());
            t.setGastoId(g.getId());
            tareas.save(t);
            auditoria.registrarCambio("TAREA_GASTO", "Gasto de " + gasto.valor().toPlainString() + " registrado al "
                    + "hacer «" + t.getTitulo() + "»");
        }
        return tareaService.marcarHecha(tareaId);
    }
}
