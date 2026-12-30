package com.misgastos.service;

import com.misgastos.model.Lectura;
import com.misgastos.model.Ventana;
import com.misgastos.model.Maquina;
import com.misgastos.model.PlanoElemento;
import com.misgastos.model.PlanoVersion;
import com.misgastos.model.Rol;
import com.misgastos.model.UbicacionMaquina;
import com.misgastos.model.Zona;
import com.misgastos.model.ZonaGeometria;
import com.misgastos.repository.MaquinaRepository;
import com.misgastos.repository.PlanoElementoRepository;
import com.misgastos.repository.PlanoVersionRepository;
import com.misgastos.repository.TrasladoMaquinaRepository;
import com.misgastos.model.TrasladoMaquina;
import com.misgastos.repository.UbicacionMaquinaRepository;
import com.misgastos.repository.UsuarioRepository;
import com.misgastos.repository.ZonaGeometriaRepository;
import com.misgastos.repository.ZonaRepository;
import com.misgastos.service.GeometriaPlano.Vertice;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Plano del casino, parte 3a (DEC-053): plano vigente con sus elementos fijos, zonas y ubicación de
 * las máquinas reales. En esta parte el plano está «en armado»: guardar reemplaza la ubicación de la
 * versión vigente sin registrar traslados (eso llega en la 3b). La ruleta es un elemento fijo ligado a
 * sus puestos (misgastos.bi.ruleta.codigos); sus puestos no se ubican uno por uno.
 */
@Service
public class PlanoService {

    private static final Logger log = LoggerFactory.getLogger(PlanoService.class);
    private static final Pattern COLOR = Pattern.compile("#[0-9A-Fa-f]{6}");

    /** Tipos de elemento fijo con su nombre para la pantalla. */
    public static final Map<String, String> TIPOS = Map.ofEntries(
            Map.entry("CONTORNO", "Contorno"), Map.entry("OFICINA", "Oficina"), Map.entry("BANO", "Baño"),
            Map.entry("COCINA", "Cocina"), Map.entry("CAJA", "Caja"), Map.entry("BANO_HOMBRES", "Baño hombres"),
            Map.entry("BANO_MUJERES", "Baño mujeres"), Map.entry("PASILLO", "Pasillo"),
            Map.entry("COLUMNA", "Columna"), Map.entry("ENTRADA", "Entrada"), Map.entry("RULETA", "Ruleta"),
            Map.entry("PARED", "Pared"), Map.entry("RESTRINGIDA", "Área restringida"));

    /** Área donde no se pueden poner máquinas (DEC-053, pedido del propietario). */
    public static final String RESTRINGIDA = "RESTRINGIDA";

    public static final double ANCHO_MAQUINA = 44;
    public static final double ALTO_MAQUINA = 30;

    public record ElementoPlano(String tipo, String etiqueta, List<Vertice> vertices) {
    }

    public record ZonaPlano(String codigo, String nombre, String color, Integer capacidad, List<Vertice> vertices) {
    }

    /**
     * x, y = centro de la máquina; zona = código de la zona que la contiene, o vacío; ubicadaDesde = desde
     * cuándo está en ese lugar (null si se acaba de poner en el editor).
     */
    /** puestoRuleta = puesto de la ruleta: va sobre el borde de la rueda y solo se mueve alrededor de ella (DEC-066). */
    public record MaquinaPlano(Long maquinaId, long codigo, String nombre, String juego, double x, double y,
            double rotacion, double ancho, double alto, String zona, LocalDate ubicadaDesde, boolean puestoRuleta) {

        public MaquinaPlano(Long maquinaId, long codigo, String nombre, String juego, double x, double y,
                double rotacion, double ancho, double alto, String zona, LocalDate ubicadaDesde) {
            this(maquinaId, codigo, nombre, juego, x, y, rotacion, ancho, alto, zona, ubicadaDesde, false);
        }
    }

    // ==================== PUESTOS DE LA RULETA (DEC-066) ====================

    /** Tamaño de cada puesto dibujado alrededor de la rueda. */
    public static final double PUESTO_ANCHO = 34;
    public static final double PUESTO_ALTO = 24;
    /** Distancia del borde de la rueda al centro de cada puesto. */
    static final double PUESTO_SEPARACION = 16;
    /** Margen al validar que un puesto guardado sigue sobre la rueda (por redondeo o un radio cambiado). */
    static final double PUESTO_TOLERANCIA = 30;

    /** Centro y radio de la ruleta del plano ({cx, cy, radio}), o null si no hay ruleta. */
    public static double[] ruleta(List<ElementoPlano> els) {
        for (ElementoPlano e : els) {
            if ("RULETA".equals(e.tipo()) && e.vertices().size() >= 3) {
                Vertice c = GeometriaPlano.centro(e.vertices());
                double r = 0;
                for (Vertice v : e.vertices()) {
                    r = Math.max(r, Math.hypot(v.x() - c.x(), v.y() - c.y()));
                }
                return new double[] { c.x(), c.y(), r };
            }
        }
        return null;
    }

    /**
     * Lugar de un puesto en el ángulo dado (grados, 0 = derecha, 90 = abajo): {x, y, rotación}. Queda
     * tangente a la rueda y la rotación nunca deja el número de cabeza.
     */
    public static double[] lugarEnRuleta(double[] ruleta, double angulo) {
        double a = Math.toRadians(angulo);
        double d = ruleta[2] + PUESTO_SEPARACION;
        double rot = ((angulo + 90) % 360 + 360) % 360; // 0 a 360
        if (rot > 270) {
            rot -= 360;
        }
        if (rot > 90) {
            rot -= 180; // así el número nunca queda de cabeza
        }
        return new double[] { ruleta[0] + d * Math.cos(a), ruleta[1] + d * Math.sin(a), rot };
    }

    /** Ángulo (grados) de un punto visto desde el centro de la ruleta. */
    public static double anguloEnRuleta(double[] ruleta, double x, double y) {
        return Math.toDegrees(Math.atan2(y - ruleta[1], x - ruleta[0]));
    }

    /** Ángulo del puesto número i de n, repartidos desde arriba en el sentido del reloj. */
    public static double anguloInicial(int i, int n) {
        return -90 + 360.0 * i / Math.max(1, n);
    }

    static boolean sobreLaRuleta(double[] ruleta, double x, double y) {
        double d = Math.hypot(x - ruleta[0], y - ruleta[1]);
        return d >= ruleta[2] - PUESTO_TOLERANCIA && d <= ruleta[2] + PUESTO_SEPARACION + PUESTO_TOLERANCIA;
    }

    /**
     * Traslado pedido al guardar (fase 3b, DEC-054): fecha, motivo y, si se toma, la lectura de ese
     * momento (IN, OUT y PREM; los tres vacíos = sin lectura nueva).
     */
    public record TrasladoPedido(Long maquinaId, LocalDate fecha, String motivo, Long in, Long out, Long prem) {
    }

    /** Un traslado registrado, para la historia de la máquina. */
    public record EventoTraslado(LocalDate fecha, String zonaAntes, String zonaDespues, String motivo,
            String usuario, boolean conLectura) {
    }

    public record ItemInventario(Long maquinaId, long codigo, String nombre, String juego) {
    }

    /** soloConsulta = plano de una fecha pasada, que no se edita. */
    public record EstadoPlano(Long versionId, String nombre, LocalDate vigenteDesde, List<ElementoPlano> elementos,
            List<ZonaPlano> zonas, List<MaquinaPlano> maquinas, List<ItemInventario> sinUbicar, int puestosRuleta,
            boolean puedeEditarEstructura, boolean soloConsulta) {
    }

    private final PlanoVersionRepository versiones;
    private final PlanoElementoRepository elementos;
    private final ZonaRepository zonas;
    private final ZonaGeometriaRepository geometrias;
    private final UbicacionMaquinaRepository ubicaciones;
    private final MaquinaRepository maquinas;
    private final UsuarioRepository usuarios;
    private final SesionActual sesion;
    private final TableroBiService tableroBiService;
    private final AuditoriaService auditoria;
    private final TrasladoMaquinaRepository traslados;
    private final LecturaService lecturaService;

    public PlanoService(PlanoVersionRepository versiones, PlanoElementoRepository elementos, ZonaRepository zonas,
            ZonaGeometriaRepository geometrias, UbicacionMaquinaRepository ubicaciones, MaquinaRepository maquinas,
            UsuarioRepository usuarios, SesionActual sesion, TableroBiService tableroBiService,
            AuditoriaService auditoria, TrasladoMaquinaRepository traslados, LecturaService lecturaService) {
        this.traslados = traslados;
        this.lecturaService = lecturaService;
        this.versiones = versiones;
        this.elementos = elementos;
        this.zonas = zonas;
        this.geometrias = geometrias;
        this.ubicaciones = ubicaciones;
        this.maquinas = maquinas;
        this.usuarios = usuarios;
        this.sesion = sesion;
        this.tableroBiService = tableroBiService;
        this.auditoria = auditoria;
    }

    /** Solo el Administrador general cambia paredes, baños, caja, columnas y ruleta (modo estructural). */
    public boolean puedeEditarEstructura() {
        String usuario = sesion == null ? null : sesion.getUsername();
        return usuario != null && usuarios.findByUsername(usuario)
                .map(u -> Rol.ADMIN_GENERAL.name().equals(u.getRol())).orElse(false);
    }

    // ==================== CARGAR ====================

    /**
     * Marca del plano de referencia vigente, guardada en la nota de la versión. Si se corrige el plano de
     * referencia, se cambia esta marca para que los planos sin máquinas ubicadas se actualicen una vez.
     */
    static final String MARCA_REFERENCIA = "[referencia 2026-12-16]";

    /**
     * El plano vigente, listo para mostrar (pedido del propietario: que abra con el plano de referencia,
     * sin botones). Si no existe, se crea con el plano de referencia. Si existe, todavía no tiene máquinas
     * ubicadas y no lleva la marca de la referencia vigente, se actualiza una vez a la referencia; con
     * máquinas ubicadas no se toca.
     */
    @Transactional
    public Optional<EstadoPlano> cargar() {
        Optional<PlanoVersion> vigente = versiones.findFirstByEstadoAndVigenteHastaIsNullOrderByIdDesc(
                PlanoVersion.OFICIAL);
        if (vigente.isEmpty()) {
            return Optional.of(crearPlanoInicial());
        }
        PlanoVersion v = vigente.get();
        if (!texto(v.getNota()).contains(MARCA_REFERENCIA)
                && ubicaciones.findByPlanoVersionIdAndVigenteHastaIsNullOrderByIdAsc(v.getId()).isEmpty()) {
            actualizarAReferencia(v);
        }
        return Optional.of(estado(v));
    }

    /** Reemplaza elementos fijos y zonas por los de referencia (solo se llama sin máquinas ubicadas). */
    private void actualizarAReferencia(PlanoVersion v) {
        elementos.deleteAll(elementos.findByPlanoVersionIdOrderByIdAsc(v.getId()));
        elementos.flush();
        for (ElementoPlano e : elementosIniciales()) {
            guardarElemento(v.getId(), e);
        }
        Set<String> codigos = new HashSet<>();
        for (ZonaPlano z : zonasIniciales()) {
            codigos.add(z.codigo());
            guardarZona(v.getId(), z);
        }
        for (ZonaGeometria g : geometrias.findByPlanoVersionIdOrderByIdAsc(v.getId())) {
            zonas.findById(g.getZonaId()).filter(z -> !codigos.contains(z.getCodigo())).ifPresent(z -> {
                geometrias.delete(g);
                z.setActiva(false);
                zonas.save(z);
            });
        }
        v.setNota(NOTA_REFERENCIA);
        versiones.save(v);
        auditoria.registrarCambio("PLANO_ACTUALIZADO",
                "Plano del casino actualizado al plano de referencia (no tenía máquinas ubicadas)");
        log.info("Plano del casino: versión {} actualizada al plano de referencia", v.getId());
    }

    private static final String NOTA_REFERENCIA = "Plano de referencia del propietario; máquinas sin ubicar "
            + MARCA_REFERENCIA;

    private EstadoPlano estado(PlanoVersion v) {
        return estado(v, null);
    }

    /** fecha = null: el plano vigente, editable; si no, cómo estaba ese día (solo consulta). */
    private EstadoPlano estado(PlanoVersion v, LocalDate fecha) {
        List<ElementoPlano> els = new ArrayList<>();
        for (PlanoElemento e : elementos.findByPlanoVersionIdOrderByIdAsc(v.getId())) {
            els.add(new ElementoPlano(e.getTipo(), e.getEtiqueta(), GeometriaPlano.desdeTexto(e.getVertices())));
        }
        Map<Long, Zona> porId = new HashMap<>();
        zonas.findAll().forEach(z -> porId.put(z.getId(), z));
        List<ZonaPlano> zs = new ArrayList<>();
        Map<Long, String> codigoZona = new HashMap<>();
        for (ZonaGeometria g : geometrias.findByPlanoVersionIdOrderByIdAsc(v.getId())) {
            Zona z = porId.get(g.getZonaId());
            zs.add(new ZonaPlano(z.getCodigo(), z.getNombre(), z.getColor(), g.getCapacidad(),
                    GeometriaPlano.desdeTexto(g.getVertices())));
            codigoZona.put(z.getId(), z.getCodigo());
        }
        zs.sort(Comparator.comparing(ZonaPlano::codigo));

        Map<Long, Maquina> todas = new HashMap<>();
        maquinas.findAll().forEach(m -> todas.put(m.getId(), m));
        List<MaquinaPlano> ms = new ArrayList<>();
        Set<Long> ubicadas = new HashSet<>();
        List<UbicacionMaquina> lugares = fecha == null
                ? ubicaciones.findByPlanoVersionIdAndVigenteHastaIsNullOrderByIdAsc(v.getId())
                : ubicaciones.findByPlanoVersionIdOrderByIdAsc(v.getId()).stream()
                        .filter(u -> !u.getVigenteDesde().isAfter(fecha)
                                && (u.getVigenteHasta() == null || !u.getVigenteHasta().isBefore(fecha)))
                        .toList();
        for (UbicacionMaquina u : lugares) {
            Maquina m = todas.get(u.getMaquinaId());
            if (m == null || !ubicadas.add(m.getId())) {
                continue;
            }
            ms.add(new MaquinaPlano(m.getId(), m.getCodigo(), texto(m.getNombre()), texto(m.getJuego()), u.getX(),
                    u.getY(), u.getRotacion(), u.getAncho(), u.getAlto(),
                    u.getZonaId() == null ? "" : codigoZona.getOrDefault(u.getZonaId(), ""), u.getVigenteDesde(),
                    tableroBiService.esRuleta(m)));
        }
        List<ItemInventario> sinUbicar = new ArrayList<>();
        List<Maquina> puestosSinLugar = new ArrayList<>();
        int puestos = 0;
        for (Maquina m : maquinas.findByActivaTrueOrderByCodigoAsc()) {
            if (tableroBiService.esRuleta(m)) {
                puestos++;
                if (!ubicadas.contains(m.getId())) {
                    puestosSinLugar.add(m);
                }
            } else if (fecha == null && !ubicadas.contains(m.getId())) {
                sinUbicar.add(new ItemInventario(m.getId(), m.getCodigo(), texto(m.getNombre()), texto(m.getJuego())));
            }
        }
        ms.addAll(puestosAlrededor(els, puestosSinLugar, puestos, v.getVigenteDesde()));
        return new EstadoPlano(v.getId(), v.getNombre(), v.getVigenteDesde(), els, zs, ms, sinUbicar, puestos,
                fecha == null && puedeEditarEstructura(), fecha != null);
    }

    /**
     * Los puestos que todavía no tienen lugar guardado se dibujan alrededor de la rueda, repartidos desde
     * arriba en orden de código; quedan guardados al guardar el plano. Sin ruleta en el plano, no se dibujan.
     */
    static List<MaquinaPlano> puestosAlrededor(List<ElementoPlano> els, List<Maquina> sinLugar, int total,
            LocalDate desde) {
        double[] r = ruleta(els);
        if (r == null || sinLugar.isEmpty()) {
            return List.of();
        }
        List<MaquinaPlano> lista = new ArrayList<>();
        int n = Math.max(total, sinLugar.size());
        int i = n - sinLugar.size();
        for (Maquina m : sinLugar) {
            double[] l = lugarEnRuleta(r, anguloInicial(i++, n));
            lista.add(new MaquinaPlano(m.getId(), m.getCodigo(), texto(m.getNombre()), texto(m.getJuego()), l[0], l[1],
                    l[2], PUESTO_ANCHO, PUESTO_ALTO, "", desde, true));
        }
        return lista;
    }

    // ==================== HISTORIA ====================

    /**
     * Cómo estaba el casino un día pasado: la versión del plano vigente ese día y las máquinas que estaban
     * ubicadas ese día (DEC-054). Vacío si ese día todavía no había plano.
     */
    @Transactional(readOnly = true)
    public Optional<EstadoPlano> cargarEn(LocalDate fecha) {
        return versiones.findAll().stream()
                .filter(v -> PlanoVersion.OFICIAL.equals(v.getEstado()) && !v.getVigenteDesde().isAfter(fecha)
                        && (v.getVigenteHasta() == null || !v.getVigenteHasta().isBefore(fecha)))
                .max(Comparator.comparing(PlanoVersion::getId)).map(v -> estado(v, fecha));
    }

    /** Traslados de una máquina, del más antiguo al más reciente. */
    @Transactional(readOnly = true)
    public List<EventoTraslado> historial(Long maquinaId) {
        Map<Long, String> codigos = new HashMap<>();
        zonas.findAll().forEach(z -> codigos.put(z.getId(), z.getCodigo()));
        return traslados.findByMaquinaIdOrderByFechaAscIdAsc(maquinaId).stream()
                .map(t -> new EventoTraslado(t.getFecha(), zonaTexto(codigos, t.getZonaAntesId()),
                        zonaTexto(codigos, t.getZonaDespuesId()), t.getMotivo(), texto(t.getUsuario()),
                        t.getLecturaId() != null))
                .toList();
    }

    private static String zonaTexto(Map<Long, String> codigos, Long zonaId) {
        return zonaId == null ? "Sin zona" : "Zona " + codigos.getOrDefault(zonaId, "?");
    }

    // ==================== PLANO INICIAL ====================

    /**
     * Crea el plano inicial con los elementos fijos y las zonas A–F de la imagen de referencia, sin
     * máquinas ubicadas: no se inventa dónde está cada una; se arrastran desde «Sin ubicar». Solo si no
     * existe ninguno.
     */
    @Transactional
    public EstadoPlano crearPlanoInicial() {
        if (versiones.findFirstByEstadoAndVigenteHastaIsNullOrderByIdDesc(PlanoVersion.OFICIAL).isPresent()) {
            throw new IllegalStateException("Ya existe un plano vigente");
        }
        PlanoVersion v = new PlanoVersion();
        v.setNombre("Plano inicial");
        v.setEstado(PlanoVersion.OFICIAL);
        v.setVigenteDesde(LocalDate.now());
        v.setCreadoPor(sesion == null ? null : sesion.getUsername());
        v.setNota(NOTA_REFERENCIA);
        v = versiones.save(v);
        for (ElementoPlano e : elementosIniciales()) {
            guardarElemento(v.getId(), e);
        }
        for (ZonaPlano z : zonasIniciales()) {
            guardarZona(v.getId(), z);
        }
        auditoria.registrarCambio("PLANO_CREADO", "Plano inicial del casino con zonas A–F, sin máquinas ubicadas");
        log.info("Plano del casino: plano inicial creado (versión {})", v.getId());
        return estado(v);
    }

    /**
     * Plano de referencia: el corregido por el propietario el 2026-12-16 sobre sus imágenes (DEC-053); el
     * contorno termina en la pared de la entrada y deja fuera la esquina inferior derecha. Se usa
     * al crear el plano y en «Usar plano de referencia».
     */
    public static List<ElementoPlano> elementosIniciales() {
        return List.of(
                new ElementoPlano("CONTORNO", "",
                        GeometriaPlano.puntos(10, 10, 780, 10, 990, 230, 990, 575, 580, 575, 580, 740, 10, 740)),
                new ElementoPlano("OFICINA", "OFICINA", GeometriaPlano.rectangulo(10, 10, 390, 65)),
                new ElementoPlano("BANO", "BAÑO", GeometriaPlano.rectangulo(10, 75, 320, 45)),
                new ElementoPlano("COCINA", "COCINA", GeometriaPlano.rectangulo(10, 120, 320, 45)),
                new ElementoPlano("CAJA", "CAJA", GeometriaPlano.rectangulo(395, 150, 165, 45)),
                new ElementoPlano("BANO_HOMBRES", "BAÑO HOMBRES", GeometriaPlano.rectangulo(10, 165, 250, 135)),
                new ElementoPlano("BANO_MUJERES", "BAÑO MUJERES", GeometriaPlano.rectangulo(10, 300, 250, 140)),
                new ElementoPlano("PASILLO", "PASILLO", GeometriaPlano.rectangulo(260, 165, 70, 275)),
                new ElementoPlano(RESTRINGIDA, "NO TOCAR", GeometriaPlano.rectangulo(400, 10, 160, 140)),
                new ElementoPlano("COLUMNA", "", GeometriaPlano.rectangulo(505, 335, 40, 40)),
                new ElementoPlano("COLUMNA", "", GeometriaPlano.rectangulo(540, 470, 40, 40)),
                new ElementoPlano("ENTRADA", "ENTRADA", GeometriaPlano.rectangulo(585, 558, 100, 32)),
                new ElementoPlano("RULETA", "RULETA", GeometriaPlano.circulo(235, 525, 75, 36)));
    }

    public static List<ZonaPlano> zonasIniciales() {
        return List.of(
                new ZonaPlano("A", "Zona A", "#6366F1", 3,
                        GeometriaPlano.puntos(565, 25, 740, 25, 775, 60, 720, 135, 620, 135, 620, 90, 565, 90)),
                new ZonaPlano("B", "Zona B", "#06B6D4", 4, GeometriaPlano.puntos(800, 46, 960, 214, 960, 274, 800, 106)),
                new ZonaPlano("C", "Zona C", "#10B981", 8,
                        GeometriaPlano.puntos(920, 272, 980, 272, 980, 562, 700, 562, 700, 505, 920, 505)),
                new ZonaPlano("D", "Zona D", "#64748B", 8, GeometriaPlano.rectangulo(17, 640, 561, 95)),
                new ZonaPlano("E", "Zona E", "#8B5CF6", 3, GeometriaPlano.rectangulo(480, 260, 160, 125)),
                new ZonaPlano("F", "Zona F", "#F97316", 4, GeometriaPlano.rectangulo(335, 120, 60, 320)));
    }

    // ==================== GUARDAR ====================

    /**
     * Guarda el plano editado en la versión vigente, todo o nada. Rechaza formas inválidas, códigos de
     * zona repetidos, máquinas repetidas, inexistentes, de baja o de la ruleta, y cambios de elementos
     * fijos de quien no es Administrador general.
     */
    @Transactional
    @RequierePermiso(Ventana.BI_TABLERO)
    public EstadoPlano guardar(Long versionId, List<ElementoPlano> nuevosElementos, List<ZonaPlano> nuevasZonas,
            List<MaquinaPlano> nuevasMaquinas) {
        return guardar(versionId, nuevosElementos, nuevasZonas, nuevasMaquinas, List.of());
    }

    /**
     * Guarda el plano todo o nada (fase 3b, DEC-054). Una máquina ya ubicada que cambia de zona necesita
     * su traslado (fecha y motivo; la lectura es opcional y sin ella el tramo queda sin ubicación
     * asignada), salvo el mismo día en que se ubicó, que es corrección. Si cambian la estructura o las
     * zonas y el plano es de un día anterior, se crea una versión nueva desde hoy y la anterior queda en
     * la historia.
     */
    @Transactional
    @RequierePermiso(Ventana.BI_TABLERO)
    public EstadoPlano guardar(Long versionId, List<ElementoPlano> nuevosElementos, List<ZonaPlano> nuevasZonas,
            List<MaquinaPlano> nuevasMaquinas, List<TrasladoPedido> pedidos) {
        PlanoVersion v = versiones.findById(versionId)
                .filter(x -> x.getVigenteHasta() == null && PlanoVersion.OFICIAL.equals(x.getEstado()))
                .orElseThrow(() -> new IllegalStateException("El plano ya no es el vigente: vuelva a abrirlo"));

        List<PlanoElemento> actuales = elementos.findByPlanoVersionIdOrderByIdAsc(v.getId());
        boolean cambiaEstructura = !mismosElementos(actuales, nuevosElementos);
        if (cambiaEstructura && !puedeEditarEstructura()) {
            throw new IllegalStateException(
                    "Solo el Administrador general puede cambiar paredes, baños, caja, columnas o la ruleta");
        }
        for (String unico : List.of("CONTORNO", "RULETA")) {
            if (nuevosElementos.stream().filter(e -> unico.equals(e.tipo())).count() != 1) {
                throw new IllegalArgumentException("El plano necesita un solo " + TIPOS.get(unico).toLowerCase());
            }
        }
        for (ElementoPlano e : nuevosElementos) {
            exigirForma(e.vertices(), TIPOS.getOrDefault(e.tipo(), e.tipo()));
            if (!TIPOS.containsKey(e.tipo())) {
                throw new IllegalArgumentException("Tipo de elemento desconocido: " + e.tipo());
            }
        }
        Set<String> codigos = new HashSet<>();
        for (ZonaPlano z : nuevasZonas) {
            if (z.codigo() == null || z.codigo().isBlank() || z.codigo().length() > 10) {
                throw new IllegalArgumentException("Cada zona necesita un código corto");
            }
            if (!codigos.add(z.codigo().trim().toUpperCase())) {
                throw new IllegalArgumentException("Hay dos zonas con el código " + z.codigo());
            }
            if (z.nombre() == null || z.nombre().isBlank()) {
                throw new IllegalArgumentException("La zona " + z.codigo() + " necesita un nombre");
            }
            if (z.color() == null || !COLOR.matcher(z.color()).matches()) {
                throw new IllegalArgumentException("Color no válido en la zona " + z.codigo());
            }
            if (z.capacidad() != null && z.capacidad() < 0) {
                throw new IllegalArgumentException("La capacidad de la zona " + z.codigo() + " no puede ser negativa");
            }
            exigirForma(z.vertices(), "la zona " + z.codigo());
        }
        Set<Long> vistas = new HashSet<>();
        for (MaquinaPlano m : nuevasMaquinas) {
            if (!vistas.add(m.maquinaId())) {
                throw new IllegalArgumentException("La máquina " + m.codigo() + " está dos veces en el plano");
            }
            Maquina real = maquinas.findById(m.maquinaId())
                    .orElseThrow(() -> new IllegalArgumentException("La máquina " + m.codigo() + " no existe"));
            if (!real.isActiva()) {
                throw new IllegalArgumentException("La máquina " + real.getCodigo() + " está dada de baja");
            }
            if (tableroBiService.esRuleta(real)) {
                double[] r = ruleta(nuevosElementos);
                if (r == null || !sobreLaRuleta(r, m.x(), m.y())) {
                    throw new IllegalArgumentException("El puesto " + real.getCodigo()
                            + " de la ruleta tiene que quedar alrededor de la rueda");
                }
                continue;
            }
            if (m.x() < 0 || m.y() < 0 || m.x() > GeometriaPlano.ANCHO || m.y() > GeometriaPlano.ALTO) {
                throw new IllegalArgumentException("La máquina " + real.getCodigo() + " quedó fuera del plano");
            }
            if (m.ancho() < 10 || m.ancho() > 200 || m.alto() < 10 || m.alto() > 200) {
                throw new IllegalArgumentException("Tamaño no válido para la máquina " + real.getCodigo());
            }
            if (enAreaRestringida(nuevosElementos, m.x(), m.y())) {
                throw new IllegalArgumentException("La máquina " + real.getCodigo()
                        + " quedó en un área restringida, donde no se ponen máquinas");
            }
        }

        LocalDate hoy = LocalDate.now();
        boolean cambiaZonas = !mismasZonas(v.getId(), nuevasZonas);
        PlanoVersion destino = v;
        if ((cambiaEstructura || cambiaZonas) && v.getVigenteDesde().isBefore(hoy)) {
            // Historia por fecha: la versión anterior se cierra ayer y la nueva rige desde hoy
            v.setVigenteHasta(hoy.minusDays(1));
            versiones.saveAndFlush(v);
            destino = new PlanoVersion();
            destino.setNombre("Plano desde " + String.format("%02d/%02d/%d", hoy.getDayOfMonth(),
                    hoy.getMonthValue(), hoy.getYear()));
            destino.setEstado(PlanoVersion.OFICIAL);
            destino.setVigenteDesde(hoy);
            destino.setBasadaEnId(v.getId());
            destino.setCreadoPor(sesion == null ? null : sesion.getUsername());
            destino.setNota(v.getNota());
            destino = versiones.save(destino);
            for (ElementoPlano e : nuevosElementos) {
                guardarElemento(destino.getId(), e);
            }
        } else if (cambiaEstructura) {
            elementos.deleteAll(actuales);
            elementos.flush();
            for (ElementoPlano e : nuevosElementos) {
                guardarElemento(v.getId(), e);
            }
        }
        boolean versionNueva = destino != v;

        // Zonas: se guardan las de la lista; las que salen dejan de tener forma (y quedan inactivas)
        Map<String, Long> idZona = new HashMap<>();
        Set<Long> conservadas = new HashSet<>();
        Set<Long> zonasNuevas = new HashSet<>();
        for (ZonaPlano z : nuevasZonas) {
            ZonaGeometria g = guardarZona(destino.getId(), z);
            idZona.put(z.codigo().trim().toUpperCase(), g.getZonaId());
            conservadas.add(g.getId());
            zonasNuevas.add(g.getZonaId());
        }
        for (ZonaGeometria g : geometrias.findByPlanoVersionIdOrderByIdAsc(v.getId())) {
            boolean sale = versionNueva ? !zonasNuevas.contains(g.getZonaId()) : !conservadas.contains(g.getId());
            if (sale) {
                if (!versionNueva) {
                    geometrias.delete(g);
                }
                zonas.findById(g.getZonaId()).ifPresent(z -> {
                    z.setActiva(false);
                    zonas.save(z);
                });
            }
        }

        Map<Long, TrasladoPedido> porMaquina = new HashMap<>();
        for (TrasladoPedido p : pedidos) {
            porMaquina.put(p.maquinaId(), p);
        }
        Map<Long, UbicacionMaquina> previas = new HashMap<>();
        for (UbicacionMaquina u : ubicaciones.findByPlanoVersionIdAndVigenteHastaIsNullOrderByIdAsc(v.getId())) {
            previas.put(u.getMaquinaId(), u);
        }
        int trasladadas = 0;
        double[] rueda = ruleta(nuevosElementos);
        for (MaquinaPlano m : nuevasMaquinas) {
            UbicacionMaquina previa = previas.remove(m.maquinaId());
            boolean puesto = esPuesto(m.maquinaId());
            // Un puesto de la ruleta es de la zona donde está la rueda y nunca pide traslado (DEC-066)
            Long zonaNueva = puesto ? zonaQueContiene(nuevasZonas, idZona, rueda[0], rueda[1])
                    : zonaQueContiene(nuevasZonas, idZona, m.x(), m.y());
            if (previa == null) {
                guardarUbicacion(nuevaUbicacion(m.maquinaId(), destino.getId(), hoy), m, zonaNueva);
                continue;
            }
            boolean cambiaDeZona = !Objects.equals(previa.getZonaId(), zonaNueva);
            boolean correccion = !previa.getVigenteDesde().isBefore(hoy);
            if (cambiaDeZona && !correccion && !puesto) {
                TrasladoPedido p = porMaquina.get(m.maquinaId());
                if (p == null) {
                    throw new IllegalArgumentException("Falta la fecha y el motivo del traslado de la máquina "
                            + m.codigo());
                }
                trasladar(previa, m, zonaNueva, destino.getId(), p);
                trasladadas++;
            } else if (!versionNueva) {
                guardarUbicacion(previa, m, zonaNueva);
            } else {
                // Sin moverse de zona: sigue en su lugar desde la misma fecha, ahora en la versión nueva
                previa.setVigenteHasta(hoy.minusDays(1));
                ubicaciones.saveAndFlush(previa);
                guardarUbicacion(nuevaUbicacion(m.maquinaId(), destino.getId(), previa.getVigenteDesde()), m,
                        zonaNueva);
            }
        }
        // Las que salen del plano vuelven a «Sin ubicar»; si llevaban días, su ubicación queda en la historia
        for (UbicacionMaquina u : previas.values()) {
            if (!u.getVigenteDesde().isBefore(hoy)) {
                ubicaciones.delete(u);
            } else {
                u.setVigenteHasta(hoy.minusDays(1));
                ubicaciones.save(u);
            }
        }

        auditoria.registrarCambio("PLANO_GUARDADO", "Plano del casino: " + nuevasZonas.size() + " zonas, "
                + nuevasMaquinas.size() + " máquinas ubicadas" + (trasladadas > 0 ? ", " + trasladadas
                        + " traslados" : "") + (cambiaEstructura ? ", estructura cambiada" : "")
                + (versionNueva ? ", versión nueva desde hoy" : ""));
        log.info("Plano del casino guardado: {} zonas, {} máquinas, {} traslados, estructura {}, versión {}",
                nuevasZonas.size(), nuevasMaquinas.size(), trasladadas, cambiaEstructura ? "cambiada" : "igual",
                versionNueva ? "nueva" : "la misma");
        return estado(destino);
    }

    private boolean esPuesto(Long maquinaId) {
        return maquinas.findById(maquinaId).map(tableroBiService::esRuleta).orElse(false);
    }

    private UbicacionMaquina nuevaUbicacion(Long maquinaId, Long versionId, LocalDate desde) {
        UbicacionMaquina u = new UbicacionMaquina();
        u.setMaquinaId(maquinaId);
        u.setPlanoVersionId(versionId);
        u.setVigenteDesde(desde);
        return u;
    }

    private void guardarUbicacion(UbicacionMaquina u, MaquinaPlano m, Long zonaId) {
        u.setX(m.x());
        u.setY(m.y());
        u.setRotacion(normalizarAngulo(m.rotacion()));
        u.setAncho(m.ancho());
        u.setAlto(m.alto());
        u.setZonaId(zonaId);
        ubicaciones.save(u);
    }

    /**
     * Cierra la ubicación anterior en la fecha del traslado, abre la nueva y deja el registro. Con IN, OUT
     * y PREM toma una lectura intermedia (no cambia el periodo, CON-002); sin ellos liga la lectura que ya
     * tenga la máquina ese día, y si no hay, el tramo queda sin ubicación asignada (REP-007).
     */
    private void trasladar(UbicacionMaquina previa, MaquinaPlano m, Long zonaNueva, Long versionId,
            TrasladoPedido p) {
        LocalDate hoy = LocalDate.now();
        if (p.fecha() == null || p.fecha().isAfter(hoy) || p.fecha().isBefore(previa.getVigenteDesde())) {
            throw new IllegalArgumentException("La fecha del traslado de la máquina " + m.codigo()
                    + " debe estar entre el " + previa.getVigenteDesde() + " y hoy");
        }
        String motivo = p.motivo() == null ? "" : p.motivo().trim();
        if (motivo.isEmpty() || motivo.length() > 200) {
            throw new IllegalArgumentException("Escriba el motivo del traslado de la máquina " + m.codigo()
                    + " (hasta 200 letras)");
        }
        Long lecturaId = null;
        boolean algunContador = p.in() != null || p.out() != null || p.prem() != null;
        if (algunContador) {
            if (p.in() == null || p.out() == null || p.prem() == null) {
                throw new IllegalArgumentException("Para la lectura de la máquina " + m.codigo()
                        + " escriba IN, OUT y PREM, o deje los tres vacíos");
            }
            try {
                lecturaId = lecturaService.registrar(m.maquinaId(), p.fecha(), p.in(), p.out(), p.prem(), false,
                        null, true).getId();
            } catch (IllegalArgumentException | IllegalStateException e) {
                throw e;
            } catch (RuntimeException e) {
                throw new IllegalArgumentException("Lectura de la máquina " + m.codigo() + ": " + e.getMessage());
            }
        } else {
            lecturaId = lecturaService.historial(m.maquinaId()).stream()
                    .filter(l -> p.fecha().equals(l.getFecha()) && !l.isAnulada()
                            && !Lectura.COPIA.equals(l.getTipo()))
                    .map(Lectura::getId).reduce((a, b) -> b).orElse(null);
        }

        TrasladoMaquina t = new TrasladoMaquina();
        t.setMaquinaId(m.maquinaId());
        t.setFecha(p.fecha());
        t.setUsuario(sesion == null ? null : sesion.getUsername());
        t.setMotivo(motivo);
        t.setZonaAntesId(previa.getZonaId());
        t.setZonaDespuesId(zonaNueva);
        t.setXAntes(previa.getX());
        t.setYAntes(previa.getY());
        t.setXDespues(m.x());
        t.setYDespues(m.y());
        t.setLecturaId(lecturaId);
        traslados.save(t);

        previa.setVigenteHasta(p.fecha());
        ubicaciones.saveAndFlush(previa);
        guardarUbicacion(nuevaUbicacion(m.maquinaId(), versionId, p.fecha()), m, zonaNueva);
        auditoria.registrarCambio("MAQUINA_TRASLADADA", "Máquina " + m.codigo() + " trasladada el " + p.fecha()
                + (lecturaId == null ? " sin lectura (tramo sin ubicación asignada)" : " con lectura"));
    }

    /** true si las zonas (código, forma y capacidad) son las mismas que tiene la versión guardada. */
    private boolean mismasZonas(Long versionId, List<ZonaPlano> nuevas) {
        Map<Long, String> codigos = new HashMap<>();
        zonas.findAll().forEach(z -> codigos.put(z.getId(), z.getCodigo()));
        List<String> antes = geometrias.findByPlanoVersionIdOrderByIdAsc(versionId).stream()
                .map(g -> codigos.get(g.getZonaId()) + "|" + g.getVertices() + "|" + g.getCapacidad()).sorted()
                .toList();
        List<String> despues = nuevas.stream().map(z -> z.codigo().trim().toUpperCase() + "|"
                + GeometriaPlano.aTexto(z.vertices()) + "|" + z.capacidad()).sorted().toList();
        return antes.equals(despues);
    }

    /** La primera zona (por código) que contiene el punto, o null. */
    static Long zonaQueContiene(List<ZonaPlano> zs, Map<String, Long> ids, double x, double y) {
        return zs.stream().sorted(Comparator.comparing(ZonaPlano::codigo))
                .filter(z -> GeometriaPlano.contiene(z.vertices(), x, y))
                .map(z -> ids.get(z.codigo().trim().toUpperCase())).findFirst().orElse(null);
    }

    /** true si el punto cae dentro de un área restringida del plano. */
    public static boolean enAreaRestringida(List<ElementoPlano> els, double x, double y) {
        return els.stream().anyMatch(e -> RESTRINGIDA.equals(e.tipo()) && GeometriaPlano.contiene(e.vertices(), x, y));
    }

    static double normalizarAngulo(double grados) {
        double a = grados % 360;
        return a < 0 ? a + 360 : a;
    }

    private static boolean mismosElementos(List<PlanoElemento> actuales, List<ElementoPlano> nuevos) {
        if (actuales.size() != nuevos.size()) {
            return false;
        }
        for (int i = 0; i < actuales.size(); i++) {
            PlanoElemento a = actuales.get(i);
            ElementoPlano n = nuevos.get(i);
            if (!a.getTipo().equals(n.tipo()) || !texto(a.getEtiqueta()).equals(texto(n.etiqueta()))
                    || !a.getVertices().equals(GeometriaPlano.aTexto(n.vertices()))) {
                return false;
            }
        }
        return true;
    }

    private static void exigirForma(List<Vertice> vertices, String que) {
        String problema = GeometriaPlano.problema(vertices);
        if (problema != null) {
            throw new IllegalArgumentException(problema + " (" + que + ")");
        }
    }

    private void guardarElemento(Long versionId, ElementoPlano e) {
        PlanoElemento pe = new PlanoElemento();
        pe.setPlanoVersionId(versionId);
        pe.setTipo(e.tipo());
        pe.setEtiqueta(e.etiqueta());
        pe.setVertices(GeometriaPlano.aTexto(e.vertices()));
        pe.setBloqueado(true);
        elementos.save(pe);
    }

    private ZonaGeometria guardarZona(Long versionId, ZonaPlano z) {
        String codigo = z.codigo().trim().toUpperCase();
        Zona zona = zonas.findByCodigo(codigo).orElseGet(Zona::new);
        zona.setCodigo(codigo);
        zona.setNombre(z.nombre().trim());
        zona.setColor(z.color().toUpperCase());
        zona.setActiva(true);
        zona = zonas.save(zona);
        Long zonaId = zona.getId();
        ZonaGeometria g = geometrias.findByPlanoVersionIdOrderByIdAsc(versionId).stream()
                .filter(x -> x.getZonaId().equals(zonaId)).findFirst().orElseGet(ZonaGeometria::new);
        g.setZonaId(zonaId);
        g.setPlanoVersionId(versionId);
        g.setVertices(GeometriaPlano.aTexto(z.vertices()));
        g.setCapacidad(z.capacidad());
        return geometrias.save(g);
    }

    private static String texto(String s) {
        return s == null ? "" : s;
    }
}
