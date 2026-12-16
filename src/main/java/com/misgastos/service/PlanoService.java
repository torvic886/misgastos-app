package com.misgastos.service;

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

    /** x, y = centro de la máquina; zona = código de la zona que la contiene, o vacío. */
    public record MaquinaPlano(Long maquinaId, long codigo, String nombre, String juego, double x, double y,
            double rotacion, double ancho, double alto, String zona) {
    }

    public record ItemInventario(Long maquinaId, long codigo, String nombre, String juego) {
    }

    public record EstadoPlano(Long versionId, String nombre, LocalDate vigenteDesde, List<ElementoPlano> elementos,
            List<ZonaPlano> zonas, List<MaquinaPlano> maquinas, List<ItemInventario> sinUbicar, int puestosRuleta,
            boolean puedeEditarEstructura) {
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

    public PlanoService(PlanoVersionRepository versiones, PlanoElementoRepository elementos, ZonaRepository zonas,
            ZonaGeometriaRepository geometrias, UbicacionMaquinaRepository ubicaciones, MaquinaRepository maquinas,
            UsuarioRepository usuarios, SesionActual sesion, TableroBiService tableroBiService,
            AuditoriaService auditoria) {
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
        for (UbicacionMaquina u : ubicaciones.findByPlanoVersionIdAndVigenteHastaIsNullOrderByIdAsc(v.getId())) {
            Maquina m = todas.get(u.getMaquinaId());
            if (m == null) {
                continue;
            }
            ubicadas.add(m.getId());
            ms.add(new MaquinaPlano(m.getId(), m.getCodigo(), texto(m.getNombre()), texto(m.getJuego()), u.getX(),
                    u.getY(), u.getRotacion(), u.getAncho(), u.getAlto(),
                    u.getZonaId() == null ? "" : codigoZona.getOrDefault(u.getZonaId(), "")));
        }
        List<ItemInventario> sinUbicar = new ArrayList<>();
        int puestos = 0;
        for (Maquina m : maquinas.findByActivaTrueOrderByCodigoAsc()) {
            if (tableroBiService.esRuleta(m)) {
                puestos++;
            } else if (!ubicadas.contains(m.getId())) {
                sinUbicar.add(new ItemInventario(m.getId(), m.getCodigo(), texto(m.getNombre()), texto(m.getJuego())));
            }
        }
        return new EstadoPlano(v.getId(), v.getNombre(), v.getVigenteDesde(), els, zs, ms, sinUbicar, puestos,
                puedeEditarEstructura());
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
    public EstadoPlano guardar(Long versionId, List<ElementoPlano> nuevosElementos, List<ZonaPlano> nuevasZonas,
            List<MaquinaPlano> nuevasMaquinas) {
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
                throw new IllegalArgumentException("Los puestos de la ruleta van en el elemento Ruleta, no uno por uno");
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

        if (cambiaEstructura) {
            elementos.deleteAll(actuales);
            elementos.flush();
            for (ElementoPlano e : nuevosElementos) {
                guardarElemento(v.getId(), e);
            }
        }

        // Zonas: se guardan las de la lista; las que salen dejan de tener forma en esta versión
        Map<String, Long> idZona = new HashMap<>();
        Set<Long> conservadas = new HashSet<>();
        for (ZonaPlano z : nuevasZonas) {
            ZonaGeometria g = guardarZona(v.getId(), z);
            idZona.put(z.codigo().trim().toUpperCase(), g.getZonaId());
            conservadas.add(g.getId());
        }
        for (ZonaGeometria g : geometrias.findByPlanoVersionIdOrderByIdAsc(v.getId())) {
            if (!conservadas.contains(g.getId())) {
                geometrias.delete(g);
                zonas.findById(g.getZonaId()).ifPresent(z -> {
                    z.setActiva(false);
                    zonas.save(z);
                });
            }
        }

        // Máquinas: en armado se actualiza la ubicación vigente; las que salen del plano vuelven a «Sin ubicar»
        Map<Long, UbicacionMaquina> previas = new HashMap<>();
        for (UbicacionMaquina u : ubicaciones.findByPlanoVersionIdAndVigenteHastaIsNullOrderByIdAsc(v.getId())) {
            previas.put(u.getMaquinaId(), u);
        }
        for (MaquinaPlano m : nuevasMaquinas) {
            UbicacionMaquina u = previas.remove(m.maquinaId());
            if (u == null) {
                u = new UbicacionMaquina();
                u.setMaquinaId(m.maquinaId());
                u.setPlanoVersionId(v.getId());
                u.setVigenteDesde(LocalDate.now());
            }
            u.setX(m.x());
            u.setY(m.y());
            u.setRotacion(normalizarAngulo(m.rotacion()));
            u.setAncho(m.ancho());
            u.setAlto(m.alto());
            u.setZonaId(zonaQueContiene(nuevasZonas, idZona, m.x(), m.y()));
            ubicaciones.save(u);
        }
        ubicaciones.deleteAll(previas.values());

        auditoria.registrarCambio("PLANO_GUARDADO", "Plano del casino: " + nuevasZonas.size() + " zonas, "
                + nuevasMaquinas.size() + " máquinas ubicadas" + (cambiaEstructura ? ", estructura cambiada" : ""));
        log.info("Plano del casino guardado: {} zonas, {} máquinas, estructura {}", nuevasZonas.size(),
                nuevasMaquinas.size(), cambiaEstructura ? "cambiada" : "igual");
        return estado(v);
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
