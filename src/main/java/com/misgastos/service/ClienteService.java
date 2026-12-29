package com.misgastos.service;

import com.misgastos.model.Ventana;
import com.misgastos.diagnostico.DatoSensible;
import com.misgastos.model.Cliente;
import com.misgastos.repository.ClienteRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.slf4j.Logger;
import java.time.LocalDate;
import java.util.List;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Alta y edición manual de clientes. Usa las mismas reglas que la importación
 * desde Excel (ClienteImportService): cédula solo con números (hasta 20) y
 * nombre obligatorio (hasta 100 letras, espacios normalizados).
 *
 * Al editar, opcionalmente corrige el nombre en los gastos ya registrados del
 * cliente (cada gasto guarda su propia copia del nombre) y lo deja anotado en
 * la auditoría.
 *
 * Los mensajes de IllegalArgumentException están pensados para mostrarse
 * tal cual al usuario.
 */
@Service
public class ClienteService {

    private static final Logger log = LoggerFactory.getLogger(ClienteService.class);

    private final ClienteRepository clienteRepository;

    private final AuditoriaService auditoriaService;

    @PersistenceContext
    private EntityManager entityManager;

    @Autowired
    private ControlPermisos controlPermisos;

    public ClienteService(ClienteRepository clienteRepository, AuditoriaService auditoriaService) {
        this.clienteRepository = clienteRepository;
        this.auditoriaService = auditoriaService;
    }

    /** Resultado de editar: el cliente guardado y cuántos gastos se corrigieron. */
    public record ResultadoEdicion(Cliente cliente, int gastosCorregidos) {
    }

    /** Todos los clientes, para la lista de la pantalla Clientes. */
    public List<Cliente> listarTodos() {
        return clienteRepository.findAll();
    }

    /**
     * Elimina los clientes indicados de la lista. Los gastos ya registrados con esas cédulas no
     * se tocan. Es lo mismo que hacía la pantalla llamando al repositorio directamente (DT-009).
     */
    @RequierePermiso(value = Ventana.CLIENTES, soloAdministrador = true)
    public void eliminar(List<Cliente> clientes) {
        clienteRepository.deleteAll(clientes);
    }

    /**
     * «Deshacer» de {@link #eliminar}: vuelve a guardar las fichas tal como estaban. Si mientras tanto se creó
     * otra con la misma cédula, se respeta la nueva.
     *
     * @return cuántas fichas volvieron
     */
    @Transactional
    @RequierePermiso(value = Ventana.CLIENTES, soloAdministrador = true)
    public int restaurarEliminados(List<Cliente> clientes) {
        List<Cliente> faltantes = clientes.stream()
            .filter(c -> !clienteRepository.existsById(c.getCedula())).toList();
        clienteRepository.saveAll(faltantes);
        log.info("Eliminación de clientes deshecha: {}", faltantes.size());
        return faltantes.size();
    }

    /** Crea un cliente nuevo. Falla si la cédula ya existe. */
    @Transactional
    @RequierePermiso(Ventana.CLIENTES)
    public Cliente crear(String cedulaTexto, String nombreTexto) {
        String cedula = normalizarCedula(cedulaTexto);
        String nombre = normalizarNombre(nombreTexto);

        if (clienteRepository.existsById(cedula)) {
            log.warn("No se creó el cliente: la cédula ya existe");
            log.debug("Cédula duplicada al crear cliente: {}", DatoSensible.cedula(cedula));
            throw new IllegalArgumentException("Ya existe un cliente con la cédula " + cedula
                + ". Búscalo en la lista y usa «Editar cliente».");
        }

        Cliente cliente = new Cliente();
        cliente.setCedula(cedula);
        cliente.setNombre(nombre);
        Cliente guardado = clienteRepository.save(cliente);
        log.info("Cliente creado manualmente");
        log.debug("Cliente creado: cédula {}", DatoSensible.cedula(cedula));
        return guardado;
    }

    /**
     * Cambia el nombre de un cliente existente (la cédula, que es la llave, no se cambia).
     * Si corregirGastos es true, también pone ese nombre en todos los gastos de esa cédula,
     * incluidos los de la papelera, aunque el nombre del cliente ya estuviera bien.
     * Todo ocurre en una sola transacción: si algo falla, no se guarda nada.
     */
    @Transactional
    @RequierePermiso(Ventana.CLIENTES)
    public ResultadoEdicion actualizarNombre(String cedula, String nombreTexto, boolean corregirGastos) {
        String nombre = normalizarNombre(nombreTexto);

        Cliente cliente = clienteRepository.findById(cedula).orElseThrow(() -> {
            log.warn("No se pudo editar el cliente: ya no existe");
            log.debug("Cliente inexistente al editar: cédula {}", DatoSensible.cedula(cedula));
            return new IllegalArgumentException("El cliente ya no existe. Cierra esta ventana y actualiza la lista.");
        });

        String nombreAnterior = cliente.getNombre();
        boolean cambioNombre = !nombreAnterior.equals(nombre);
        if (cambioNombre) {
            cliente.setNombre(nombre);
            cliente = clienteRepository.save(cliente);
            log.info("Nombre de cliente actualizado");
            log.debug("Cliente actualizado: cédula {}", DatoSensible.cedula(cedula));
        }

        int corregidos = 0;
        if (corregirGastos) {
            // Cambia gastos ya registrados: reservado a administradores (DEC-075)
            controlPermisos.exigir("Cliente.corregirGastos", true, Ventana.CLIENTES);
            corregidos = corregirNombreEnGastos(cedula, nombre);
            if (corregidos > 0) {
                String detalle = cambioNombre
                    ? "Cliente " + cedula + ": nombre '" + nombreAnterior + "' → '" + nombre
                        + "'; corregido en " + corregidos + " gasto(s)"
                    : "Cliente " + cedula + ": nombre '" + nombre + "' corregido en " + corregidos
                        + " gasto(s) ya registrados";
                auditoriaService.registrarCambioGasto("CORREGIR_NOMBRE_CLIENTE", detalle);
            }
        }

        if (!cambioNombre && corregidos == 0) {
            log.debug("Edición de cliente sin cambios (cédula {})", DatoSensible.cedula(cedula));
        }
        return new ResultadoEdicion(cliente, corregidos);
    }

    /**
     * Pone el nombre en los gastos de esa cédula cuyo nombre es distinto.
     * Va por SQL directo para incluir también los gastos de la papelera
     * (así, al restaurar uno no vuelve el nombre mal escrito).
     */
    private int corregirNombreEnGastos(String cedula, String nombre) {
        int filas = entityManager.createNativeQuery(
                "UPDATE gastos SET nombre_persona = :nombre WHERE TRIM(cedula) = :cedula "
                + "AND (nombre_persona IS NULL OR nombre_persona <> :nombre)")
            .setParameter("nombre", nombre)
            .setParameter("cedula", cedula)
            .executeUpdate();
        log.info("Nombre corregido en {} gasto(s) ya registrados", filas);
        log.debug("Corrección de nombre en gastos: cédula {}, {} fila(s)", DatoSensible.cedula(cedula), filas);
        return filas;
    }
    
    /**
     * Cuenta los gastos (incluida la papelera) que cambiarían de nombre si se
     * pone este nombre a la cédula. Misma condición que corregirNombreEnGastos.
     */
    @Transactional(readOnly = true)
    public int contarGastosPorCorregir(String cedula, String nombreTexto) {
        String nombre = normalizarNombre(nombreTexto);
        Number n = (Number) entityManager.createNativeQuery(
                "SELECT COUNT(*) FROM gastos WHERE TRIM(cedula) = :cedula "
                + "AND (nombre_persona IS NULL OR nombre_persona <> :nombre)")
            .setParameter("nombre", nombre)
            .setParameter("cedula", cedula)
            .getSingleResult();
        return n.intValue();
    }

    /** Solo dígitos; quita espacios, puntos y comas como hace el importador. */
    private String normalizarCedula(String texto) {
        String cedula = texto == null ? "" : texto.trim().replaceAll("[\\s.,]", "");
        if (cedula.isEmpty()) {
            throw new IllegalArgumentException("Escribe la cédula.");
        }
        if (!cedula.matches("\\d+")) {
            throw new IllegalArgumentException("La cédula debe tener solo números.");
        }
        if (cedula.length() > 20) {
            throw new IllegalArgumentException("La cédula es demasiado larga (máximo 20 dígitos).");
        }
        return cedula;
    }

    private String normalizarNombre(String texto) {
        String nombre = texto == null ? "" : texto.replaceAll("\\s+", " ").trim();
        if (nombre.isEmpty()) {
            throw new IllegalArgumentException("Escribe el nombre.");
        }
        if (nombre.length() > 100) {
            throw new IllegalArgumentException("El nombre no puede pasar de 100 letras.");
        }
        return nombre;
    }
    
    /** Crea un cliente con teléfono, etiqueta y cumpleaños (los tres son opcionales). */
    @Transactional
    @RequierePermiso(Ventana.CLIENTES)
    public Cliente crear(String cedulaTexto, String nombreTexto, String telefonoTexto,
                         String etiquetaTexto, LocalDate cumpleanos) {
        String telefono = normalizarTelefono(telefonoTexto);
        String etiqueta = normalizarEtiqueta(etiquetaTexto);
        Cliente cliente = crear(cedulaTexto, nombreTexto);
        cliente.setTelefono(telefono);
        cliente.setEtiqueta(etiqueta);
        cliente.setCumpleanos(cumpleanos);
        return clienteRepository.save(cliente);
    }

    /** Edita nombre, teléfono, etiqueta y cumpleaños en una sola transacción. */
    @Transactional
    @RequierePermiso(Ventana.CLIENTES)
    public ResultadoEdicion actualizar(String cedula, String nombreTexto, String telefonoTexto,
                                       String etiquetaTexto, LocalDate cumpleanos, boolean corregirGastos) {
        String telefono = normalizarTelefono(telefonoTexto);
        String etiqueta = normalizarEtiqueta(etiquetaTexto);
        ResultadoEdicion resultado = actualizarNombre(cedula, nombreTexto, corregirGastos);
        Cliente cliente = resultado.cliente();
        cliente.setTelefono(telefono);
        cliente.setEtiqueta(etiqueta);
        cliente.setCumpleanos(cumpleanos);
        cliente = clienteRepository.save(cliente);
        return new ResultadoEdicion(cliente, resultado.gastosCorregidos());
    }

    private String normalizarTelefono(String texto) {
        String t = texto == null ? "" : texto.replaceAll("[\\s-]", "");
        if (t.isEmpty()) {
            return null;
        }
        if (!t.matches("\\d+")) {
            throw new IllegalArgumentException("El teléfono solo puede tener números.");
        }
        if (t.length() > 15) {
            throw new IllegalArgumentException("El teléfono no puede tener más de 15 números.");
        }
        return t;
    }

    private String normalizarEtiqueta(String texto) {
        if (texto == null || texto.isBlank()) {
            return null;
        }
        String e = texto.trim();
        if (!List.of("Tipo 1", "Tipo 2", "Tipo 3").contains(e)) {
            throw new IllegalArgumentException("La etiqueta debe ser Tipo 1, Tipo 2 o Tipo 3.");
        }
        return e;
    }
}