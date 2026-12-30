package com.misgastos.service;

import com.misgastos.model.Ventana;
import com.misgastos.diagnostico.DatoSensible;
import com.misgastos.model.Gasto;
import com.misgastos.model.Usuario;
import com.misgastos.model.Categoria;
import com.misgastos.model.Subcategoria;
import com.misgastos.repository.GastoRepository;
import com.misgastos.repository.UsuarioRepository;
import com.misgastos.repository.CategoriaRepository;
import com.misgastos.repository.SubcategoriaRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
//import com.misgastos.repository.SubcategoriaRepository;
import com.misgastos.model.Cliente;
import com.misgastos.repository.ClienteRepository;
import com.misgastos.repository.MaquinaRepository;

import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;
import com.misgastos.util.ProductoNormalizador;
import java.util.LinkedHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;


@Service
@Transactional
public class GastoService {

    private static final Logger log = LoggerFactory.getLogger(GastoService.class);
	
    private static final String FLECHA = " → ";

    @Autowired
    private GastoRepository gastoRepository;

    @Autowired
    private MaquinaRepository maquinaRepository;

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private CategoriaRepository categoriaRepository;

    @Autowired
    private SubcategoriaRepository subcategoriaRepository;

    @Autowired
    private AuditoriaService auditoriaService;


    @Autowired
    private ClienteRepository clienteRepository;
    
    /** Igual que antes: el gasto queda con la fecha de hoy. */
    @RequierePermiso(Ventana.GASTOS)
    public Gasto registrarGasto(Long usuarioId, Long categoriaId, Long subcategoriaId, String producto,
            Integer cantidad, BigDecimal valorUnitario, String notas, String cedula, String nombrePersona) {
        return registrarGasto(usuarioId, categoriaId, subcategoriaId, producto, cantidad, valorUnitario,
                notas, cedula, nombrePersona, null);
    }

    /**
     * Igual que el registro normal, y carga el gasto a una máquina (DEC-058); maquinaId null = gasto general.
     */
    @RequierePermiso(Ventana.GASTOS)
    public Gasto registrarGasto(Long usuarioId, Long categoriaId, Long subcategoriaId, String producto,
            Integer cantidad, BigDecimal valorUnitario, String notas, String cedula, String nombrePersona,
            LocalDate fecha, Long maquinaId) {
        Gasto gasto = registrarGasto(usuarioId, categoriaId, subcategoriaId, producto, cantidad, valorUnitario,
                notas, cedula, nombrePersona, fecha);
        if (maquinaId != null) {
            gasto.setMaquina(maquinaRepository.findById(maquinaId)
                    .orElseThrow(() -> new IllegalArgumentException("La máquina ya no existe.")));
            gasto = gastoRepository.save(gasto);
        }
        return gasto;
    }

    /** Carga el gasto a una máquina o lo deja como gasto general (maquinaId null), DEC-058. */
    @RequierePermiso(value = Ventana.GASTOS, soloAdministrador = true)
    public Gasto asignarMaquina(Long gastoId, Long maquinaId) {
        Gasto gasto = gastoRepository.findById(gastoId)
                .orElseThrow(() -> new IllegalArgumentException("El gasto ya no existe."));
        Long actual = gasto.getMaquina() == null ? null : gasto.getMaquina().getId();
        if (Objects.equals(actual, maquinaId)) {
            return gasto;
        }
        gasto.setMaquina(maquinaId == null ? null : maquinaRepository.findById(maquinaId)
                .orElseThrow(() -> new IllegalArgumentException("La máquina ya no existe.")));
        Gasto guardado = gastoRepository.save(gasto);
        auditoriaService.registrarCambioGasto("GASTO_MAQUINA", "Gasto " + gastoId + ": "
                + (maquinaId == null ? "gasto general" : "cargado a la máquina " + guardado.getMaquina().getCodigo()));
        return guardado;
    }

    /** Si fecha es null se usa hoy; si no, el gasto queda con esa fecha (la hora sigue siendo la real). */
    @RequierePermiso(Ventana.GASTOS)
    public Gasto registrarGasto(Long usuarioId, Long categoriaId, Long subcategoriaId, String producto,
            Integer cantidad, BigDecimal valorUnitario, String notas, String cedula, String nombrePersona,
            LocalDate fecha) {

        Usuario usuario = usuarioRepository.findById(usuarioId)
                .orElseThrow(() -> new RuntimeException("Usuario no encontrado"));

        Categoria categoria = categoriaRepository.findById(categoriaId)
                .orElseThrow(() -> new RuntimeException("Categoría no encontrada"));

        Subcategoria subcategoria = subcategoriaRepository.findById(subcategoriaId)
                .orElseThrow(() -> new RuntimeException("Subcategoría no encontrada"));

        Gasto gasto = new Gasto();
        gasto.setFecha(fecha != null ? fecha : LocalDate.now());
        gasto.setHora(LocalTime.now());
        gasto.setUsuario(usuario);
        gasto.setCategoria(categoria);
        gasto.setSubcategoria(subcategoria);
        gasto.setProducto(producto);
        gasto.setCantidad(cantidad);
        gasto.setValorUnitario(valorUnitario);
        gasto.setValorTotal(valorUnitario.multiply(BigDecimal.valueOf(cantidad)));
        gasto.setNotas(notas);
        gasto.setCedula(cedula);
        gasto.setNombrePersona(nombrePersona);

        guardarClienteSiNoExiste(cedula, nombrePersona);

        guardarClienteSiNoExiste(cedula, nombrePersona);

        Gasto guardado = gastoRepository.save(gasto);
        log.info("Gasto registrado");
        log.debug("Gasto registrado: id {}, usuario id {}, categoría id {}, subcategoría id {}",
                guardado.getId(), usuarioId, categoriaId, subcategoriaId);
        return guardado;
    }

    public List<Gasto> listarTodos() {
        return gastoRepository.findAll();
    }

    public List<Gasto> listarPorUsuario(Long usuarioId) {
        return gastoRepository.findByUsuarioId(usuarioId);
    }

    public List<Gasto> listarPorPeriodo(LocalDate inicio, LocalDate fin) {
        return gastoRepository.findByFechaBetween(inicio, fin);
    }

    public BigDecimal calcularTotalPorPeriodo(LocalDate inicio, LocalDate fin) {
        BigDecimal total = gastoRepository.sumarGastosPorPeriodo(inicio, fin);
        return total != null ? total : BigDecimal.ZERO;
    }

    public List<String> buscarProductos(String texto) {
        String t = ProductoNormalizador.clave(texto);
        if (t.isEmpty())
            return List.of();
        Map<String, String> unicos = new LinkedHashMap<>();
        for (String p : gastoRepository.productosActivos()) {
            String c = ProductoNormalizador.clave(p);
            if (c.contains(t))
                unicos.putIfAbsent(c, p);
        }
        return unicos.values().stream().sorted(String.CASE_INSENSITIVE_ORDER).collect(Collectors.toList());
    }


    
    /** Todos los productos de gastos activos, sin repetir (sin importar mayúsculas, tildes ni espacios), en orden alfabético. */
    public List<String> listarProductos() {
        Map<String, String> unicos = new LinkedHashMap<>();
        for (String p : gastoRepository.productosActivos()) {
            String c = ProductoNormalizador.clave(p);
            if (!c.isEmpty()) {
                unicos.putIfAbsent(c, p);
            }
        }
        return unicos.values().stream().sorted(String.CASE_INSENSITIVE_ORDER).collect(Collectors.toList());
    }
    
    public List<Map<String, Object>> obtenerTopProductos(int limite) {
    	List<Object[]> resultados = gastoRepository.topProductosLimitado(PageRequest.of(0, limite));
        return resultados.stream().limit(limite).map(obj -> {
            Map<String, Object> item = new HashMap<>();
            item.put("producto", obj[0]);
            item.put("total", obj[1]);
            return item;
        }).collect(Collectors.toList());
    }

    // Borrado lógico: el gasto va a la papelera
    @RequierePermiso(value = Ventana.GASTOS, soloAdministrador = true)
    public void eliminarGasto(Long id) {
        Gasto gasto = gastoRepository.findById(id).orElseThrow(() -> new RuntimeException("Gasto no encontrado"));
        String etiqueta = etiqueta(gasto);
        String resumen = resumen(gasto);

        gasto.setFechaEliminacion(LocalDateTime.now());
        gastoRepository.save(gasto);

        auditoriaService.registrarCambioGasto("BORRAR_GASTO",
                "Borrado a la papelera del " + etiqueta + ": " + resumen);
        log.info("Gasto enviado a la papelera");
        log.debug("Gasto enviado a la papelera: id {}", id);
    }

    public Optional<Gasto> buscarUltimoGastoPorProducto(String producto) {
        String clave = ProductoNormalizador.clave(producto);
        if (clave.isEmpty())
            return Optional.empty();
        List<String> escrituras = gastoRepository.productosActivos().stream()
                .filter(p -> ProductoNormalizador.clave(p).equals(clave))
                .toList();
        if (escrituras.isEmpty())
            return Optional.empty();
        List<Gasto> lista = gastoRepository.findByProductoInOrderByFechaDescHoraDesc(escrituras);
        return lista.isEmpty() ? Optional.empty() : Optional.of(lista.get(0));
    }

    public List<Gasto> obtenerUltimosGastos(Long usuarioId, int limite) {
        return gastoRepository.findUltimosPorUsuario(usuarioId, limite);
    }

    public List<Gasto> obtenerUltimosGastosGeneral(int limite) {
        return gastoRepository.findUltimos(limite);
    }

    public boolean existeProducto(String producto) {
        String clave = ProductoNormalizador.clave(producto);
        if (clave.isEmpty())
            return false;
        return gastoRepository.productosActivos().stream()
                .anyMatch(p -> ProductoNormalizador.clave(p).equals(clave));
    }

    public List<Gasto> buscarTodosPorPeriodo(LocalDate inicio, LocalDate fin) {
        return gastoRepository.findByFechaBetweenOrderByFechaDescHoraDesc(inicio, fin);
    }

    public List<Gasto> buscarPorFecha(LocalDate fecha) {
        return gastoRepository.findByFechaExacta(fecha);
    }

    public List<Gasto> buscarPorUsuarioYPeriodo(Long usuarioId, LocalDate inicio, LocalDate fin) {
        return gastoRepository.findByUsuarioAndFechaBetween(usuarioId, inicio, fin);
    }

    @RequierePermiso(value = Ventana.GASTOS, soloAdministrador = true)
    public Gasto actualizarGasto(Long id, Long categoriaId, Long subcategoriaId, String producto, Integer cantidad,
            BigDecimal valorUnitario, String notas, LocalDate fecha, LocalTime hora) {

        Gasto gasto = gastoRepository.findById(id).orElseThrow(() -> new RuntimeException("Gasto no encontrado"));

        Categoria categoria = categoriaRepository.findById(categoriaId)
                .orElseThrow(() -> new RuntimeException("Categoría no encontrada"));

        Subcategoria subcategoria = subcategoriaRepository.findById(subcategoriaId)
                .orElseThrow(() -> new RuntimeException("Subcategoría no encontrada"));

        producto = unificarProducto(producto);
        
        // Antes de modificar: anotar qué va a cambiar (comparando por id, no por entidad)
        String etiqueta = etiqueta(gasto);
        List<String> cambios = new ArrayList<>();

        if (!Objects.equals(gasto.getCategoria().getId(), categoria.getId()))
            cambios.add("categoría " + gasto.getCategoria().getNombre() + FLECHA + categoria.getNombre());
        if (!Objects.equals(gasto.getSubcategoria().getId(), subcategoria.getId()))
            cambios.add("subcategoría " + gasto.getSubcategoria().getNombre() + FLECHA + subcategoria.getNombre());
        if (!Objects.equals(gasto.getProducto(), producto))
            cambios.add("producto " + gasto.getProducto() + FLECHA + producto);
        if (!Objects.equals(gasto.getCantidad(), cantidad))
            cambios.add("cantidad " + gasto.getCantidad() + FLECHA + cantidad);
        if (gasto.getValorUnitario().compareTo(valorUnitario) != 0)
            cambios.add("valor unitario " + dinero(gasto.getValorUnitario()) + FLECHA + dinero(valorUnitario));
        if (!textoOVacio(gasto.getNotas()).equals(textoOVacio(notas)))
            cambios.add("notas \"" + textoOVacio(gasto.getNotas()) + "\"" + FLECHA + "\"" + textoOVacio(notas) + "\"");
        if (!Objects.equals(gasto.getFecha(), fecha))
            cambios.add("fecha " + gasto.getFecha() + FLECHA + fecha);
        if (!mismaHora(gasto.getHora(), hora))
            cambios.add("hora " + horaCorta(gasto.getHora()) + FLECHA + horaCorta(hora));

        gasto.setCategoria(categoria);
        gasto.setSubcategoria(subcategoria);
        gasto.setProducto(producto);
        gasto.setCantidad(cantidad);
        gasto.setValorUnitario(valorUnitario);
        gasto.setValorTotal(valorUnitario.multiply(BigDecimal.valueOf(cantidad)));
        gasto.setNotas(notas);
        gasto.setFecha(fecha);
        gasto.setHora(hora);

        Gasto guardado = gastoRepository.save(gasto);

        if (!cambios.isEmpty()) {
            auditoriaService.registrarCambioGasto("EDITAR_GASTO",
                    "Edición del " + etiqueta + ": " + String.join(", ", cambios));
            log.info("Gasto editado");
            log.debug("Gasto editado: id {}, {} cambio(s)", id, cambios.size());
        } else {
            log.debug("Edición sin cambios en el gasto id {}", id);
        }

        return guardado;
    }
    
    /** Cambia solo la fecha de un gasto y lo deja anotado en el control de cambios. */
    @Transactional
    @RequierePermiso(value = Ventana.GASTOS, soloAdministrador = true)
    public Gasto actualizarFecha(Long id, LocalDate nuevaFecha) {
        if (nuevaFecha == null) {
            throw new IllegalArgumentException("Escribe una fecha válida.");
        }
        Gasto gasto = gastoRepository.findById(id).orElseThrow(() -> new RuntimeException("Gasto no encontrado"));
        LocalDate anterior = gasto.getFecha();
        if (Objects.equals(anterior, nuevaFecha)) {
            return gasto;
        }
        String etiqueta = etiqueta(gasto);
        gasto.setFecha(nuevaFecha);
        Gasto guardado = gastoRepository.save(gasto);
        auditoriaService.registrarCambioGasto("EDITAR_GASTO",
                "Edición del " + etiqueta + ": fecha " + anterior + FLECHA + nuevaFecha);
        log.info("Fecha de gasto editada");
        log.debug("Fecha de gasto editada: id {}", id);
        return guardado;
    }

    /**
     * Lo que se cambia a varios gastos a la vez (DEC-074). Un campo en null no se toca.
     * La categoría va siempre con su subcategoría; la fecha conserva la hora de cada gasto.
     */
    public record CambioEnGrupo(Long categoriaId, Long subcategoriaId, String producto, LocalDate fecha) {
        public boolean vacio() {
            return categoriaId == null && subcategoriaId == null && producto == null && fecha == null;
        }
    }

    /**
     * Cambia los campos indicados en todos los gastos de la lista, en una sola transacción:
     * primero valida todo y, si algo falla, no cambia ninguno. Valor, cantidad, cédula, nombre,
     * notas y hora no se tocan. Cada gasto que cambia queda en el control de cambios.
     *
     * @return cuántos gastos cambiaron de verdad (los que ya tenían esos datos no cuentan)
     */
    @Transactional
    @RequierePermiso(value = Ventana.GASTOS, soloAdministrador = true)
    public int cambiarEnGrupo(List<Long> ids, CambioEnGrupo cambio) {
        List<Long> unicos = ids == null ? List.of() : ids.stream().filter(Objects::nonNull).distinct().toList();
        if (unicos.isEmpty()) {
            throw new IllegalArgumentException("Marca al menos un gasto.");
        }
        if (cambio == null || cambio.vacio()) {
            throw new IllegalArgumentException("Marca al menos un campo para cambiar.");
        }
        if ((cambio.categoriaId() == null) != (cambio.subcategoriaId() == null)) {
            throw new IllegalArgumentException("Elige la categoría y la subcategoría.");
        }

        Categoria categoria = null;
        Subcategoria subcategoria = null;
        if (cambio.categoriaId() != null) {
            categoria = categoriaRepository.findById(cambio.categoriaId())
                    .orElseThrow(() -> new IllegalArgumentException("La categoría ya no existe."));
            subcategoria = subcategoriaRepository.findById(cambio.subcategoriaId())
                    .orElseThrow(() -> new IllegalArgumentException("La subcategoría ya no existe."));
            if (subcategoria.getCategoria() == null
                    || !Objects.equals(subcategoria.getCategoria().getId(), categoria.getId())) {
                throw new IllegalArgumentException("La subcategoría elegida no es de esa categoría.");
            }
        }

        String producto = null;
        if (cambio.producto() != null) {
            if (ProductoNormalizador.limpiar(cambio.producto()).isEmpty()) {
                throw new IllegalArgumentException("Escribe o elige el producto.");
            }
            producto = unificarProducto(cambio.producto());
            if (producto.length() > 100) {
                throw new IllegalArgumentException("El producto no puede pasar de 100 letras.");
            }
        }

        // Todos o ninguno: si alguno ya no está (borrado por otra persona), no se cambia nada
        List<Gasto> gastos = gastoRepository.findAllById(unicos);
        if (gastos.size() != unicos.size()) {
            throw new IllegalArgumentException(
                    "Alguno de los gastos marcados ya no existe (pudo ir a la papelera). Vuelve a buscar.");
        }

        int cambiados = 0;
        for (Gasto gasto : gastos) {
            String etiqueta = etiqueta(gasto);
            List<String> cambios = new ArrayList<>();
            if (categoria != null) {
                if (!Objects.equals(gasto.getCategoria().getId(), categoria.getId())) {
                    cambios.add("categoría " + gasto.getCategoria().getNombre() + FLECHA + categoria.getNombre());
                }
                if (!Objects.equals(gasto.getSubcategoria().getId(), subcategoria.getId())) {
                    cambios.add("subcategoría " + gasto.getSubcategoria().getNombre() + FLECHA + subcategoria.getNombre());
                }
                gasto.setCategoria(categoria);
                gasto.setSubcategoria(subcategoria);
            }
            if (producto != null && !Objects.equals(gasto.getProducto(), producto)) {
                cambios.add("producto " + gasto.getProducto() + FLECHA + producto);
                gasto.setProducto(producto);
            }
            if (cambio.fecha() != null && !Objects.equals(gasto.getFecha(), cambio.fecha())) {
                cambios.add("fecha " + gasto.getFecha() + FLECHA + cambio.fecha());
                gasto.setFecha(cambio.fecha());
            }
            if (!cambios.isEmpty()) {
                gastoRepository.save(gasto);
                auditoriaService.registrarCambioGasto("EDITAR_GASTO", "Cambio en grupo (" + unicos.size()
                        + " gastos) del " + etiqueta + ": " + String.join(", ", cambios));
                cambiados++;
            }
        }
        log.info("Cambio en grupo: {} de {} gasto(s) cambiados", cambiados, unicos.size());
        return cambiados;
    }

    public Optional<Gasto> buscarPorId(Long id) {
        return gastoRepository.findById(id);
    }

    @RequierePermiso(Ventana.GASTOS)
    public Gasto registrarGasto(Long usuarioId, Long categoriaId, Long subcategoriaId, String producto,
            Integer cantidad, BigDecimal valorUnitario, String notas, String cedula) {
        return registrarGasto(usuarioId, categoriaId, subcategoriaId, producto, cantidad, valorUnitario, notas, cedula,
                null);
    }

    public Optional<String> buscarNombrePorCedula(String cedula) {
        if (cedula == null || cedula.isBlank())
            return Optional.empty();
        String ced = cedula.trim();
        // Primero la tabla de clientes; si no está, el historial de bonos como antes
        Optional<String> deClientes = clienteRepository.findById(ced).map(Cliente::getNombre);
        if (deClientes.isPresent())
            return deClientes;
        return gastoRepository.ultimoNombrePorCedula(ced);
    }
    
    public List<Cliente> buscarClientesPorCedula(String prefijo) {
        if (prefijo == null || prefijo.isBlank()) {
            return List.of();
        }
        return clienteRepository.findTop8ByCedulaStartingWithOrderByCedulaAsc(prefijo.trim());
    }

    /** Crea el cliente solo si no existe; nunca pisa el nombre de uno que ya está. */
    private void guardarClienteSiNoExiste(String cedula, String nombre) {
        if (cedula == null || cedula.isBlank() || nombre == null || nombre.isBlank())
            return;
        String ced = cedula.trim();
        if (!clienteRepository.existsById(ced)) {
            Cliente c = new Cliente();
            c.setCedula(ced);
            c.setNombre(nombre.trim());
            clienteRepository.save(c);
            log.info("Cliente creado automáticamente al registrar un gasto");
            log.debug("Cliente creado automáticamente: cédula {}", DatoSensible.cedula(ced));
        }
    }

    public List<Gasto> listarEliminados() {
        return gastoRepository.findEliminados();
    }

    @RequierePermiso(value = Ventana.GASTOS, soloAdministrador = true)
    public void restaurarGasto(Long id) {
        Optional<Gasto> antes = buscarEnPapelera(id);
        if (antes.isEmpty()) {
            log.warn("Restaurar gasto: no se encontró en la papelera");
            log.debug("Restaurar gasto: id {} no está en la papelera", id);
        }
        gastoRepository.restaurar(id);
        antes.ifPresent(g -> {
            auditoriaService.registrarCambioGasto("RESTAURAR_GASTO",
                    "Restauración del " + etiqueta(g) + ": " + resumen(g));
            log.info("Gasto restaurado desde la papelera");
            log.debug("Gasto restaurado: id {}", id);
        });
    }

    @RequierePermiso(value = Ventana.GASTOS, soloAdministrador = true)
    public void eliminarDefinitivamente(Long id) {
        Optional<Gasto> antes = buscarEnPapelera(id);
        if (antes.isEmpty()) {
            log.warn("Eliminar definitivamente: el gasto no se encontró en la papelera");
            log.debug("Eliminar definitivamente: id {} no está en la papelera", id);
        }
        gastoRepository.borrarDefinitivo(id);
        antes.ifPresent(g -> {
            auditoriaService.registrarCambioGasto("ELIMINAR_DEFINITIVO",
                    "Eliminación definitiva del " + etiqueta(g) + ": " + resumen(g));
            log.info("Gasto eliminado definitivamente");
            log.debug("Gasto eliminado definitivamente: id {}", id);
        });
    }

    @RequierePermiso(value = Ventana.GASTOS, soloAdministrador = true)
    public int vaciarPapelera() {
        List<Gasto> antes = new ArrayList<>(gastoRepository.findEliminados());
        int eliminados = gastoRepository.vaciarPapelera();

        for (Gasto g : antes) {
            auditoriaService.registrarCambioGasto("ELIMINAR_DEFINITIVO",
                    "Eliminación definitiva del " + etiqueta(g) + " (al vaciar la papelera): " + resumen(g));
        }
        if (eliminados > 0) {
            auditoriaService.registrarCambioGasto("VACIAR_PAPELERA",
                    "Papelera vaciada: " + eliminados + " gasto(s) eliminados definitivamente");
        }
        log.info("Papelera vaciada: {} gasto(s) eliminados definitivamente", eliminados);
        return eliminados;
    }

    // ==================== AUXILIARES DE AUDITORÍA ====================

    // findById no ve los gastos de la papelera (@SQLRestriction), por eso se busca en esta lista
    private Optional<Gasto> buscarEnPapelera(Long id) {
        return gastoRepository.findEliminados().stream()
                .filter(g -> g.getId().equals(id))
                .findFirst();
    }

    private String etiqueta(Gasto g) {
        return "gasto " + g.getId() + " (" + g.getProducto() + ")";
    }

    private String resumen(Gasto g) {
        return g.getCantidad() + " x " + dinero(g.getValorUnitario()) + " = " + dinero(g.getValorTotal())
                + ", " + g.getCategoria().getNombre() + " / " + g.getSubcategoria().getNombre()
                + ", fecha " + g.getFecha();
    }

    // Formato colombiano: $10.000 (con decimales solo si los hay)
    private String dinero(BigDecimal v) {
        if (v == null)
            return "-";
        DecimalFormatSymbols s = new DecimalFormatSymbols(Locale.forLanguageTag("es-CO"));
        s.setGroupingSeparator('.');
        s.setDecimalSeparator(',');
        boolean entero = v.stripTrailingZeros().scale() <= 0;
        return "$" + new DecimalFormat(entero ? "#,##0" : "#,##0.00", s).format(v);
    }

    private String textoOVacio(String s) {
        return s == null ? "" : s.trim();
    }

    // La hora se compara al minuto para no registrar cambios por segundos o nanosegundos
    private boolean mismaHora(LocalTime a, LocalTime b) {
        if (a == null || b == null)
            return a == b;
        return a.truncatedTo(ChronoUnit.MINUTES).equals(b.truncatedTo(ChronoUnit.MINUTES));
    }

    private String horaCorta(LocalTime h) {
        return h == null ? "-" : h.truncatedTo(ChronoUnit.MINUTES).toString();
    }
    
    /**
     * Escritura oficial del producto: si ya existe uno igual (sin importar mayúsculas, tildes o
     * espacios) usa la que más se repite, incluida la papelera; si no, el texto limpio como se escribió.
     */
    private String unificarProducto(String producto) {
        String limpio = ProductoNormalizador.limpiar(producto);
        String clave = ProductoNormalizador.clave(limpio);
        for (String existente : gastoRepository.productosPorFrecuencia()) {
        	if (ProductoNormalizador.clave(existente).equals(clave)) {
                if (!existente.equals(limpio)) {
                    log.debug("Producto unificado con la escritura que ya existe");
                }
                return existente;
            }
        }
        return limpio;
    }
    
    public Map<LocalDate, BigDecimal> totalesPorDia(LocalDate inicio, LocalDate fin) {
        Map<LocalDate, BigDecimal> mapa = new HashMap<>();
        for (Object[] o : gastoRepository.sumarPorDia(inicio, fin)) {
            mapa.put((LocalDate) o[0], (BigDecimal) o[1]);
        }
        return mapa;
    }

    public Map<Long, BigDecimal> gastadoPorCategoriaEnPeriodo(LocalDate inicio, LocalDate fin) {
        Map<Long, BigDecimal> mapa = new HashMap<>();
        for (Object[] o : gastoRepository.sumarPorCategoriaEnPeriodo(inicio, fin)) {
            mapa.put((Long) o[0], (BigDecimal) o[1]);
        }
        return mapa;
    }
}