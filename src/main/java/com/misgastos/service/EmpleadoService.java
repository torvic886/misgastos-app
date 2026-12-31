package com.misgastos.service;

import com.misgastos.model.Ventana;
import com.misgastos.model.TipoSalario;
import com.misgastos.model.Empleado;
import com.misgastos.repository.DescansoRepository;
import com.misgastos.repository.EmpleadoRepository;
import com.misgastos.repository.EncargadaSemanaRepository;
import com.misgastos.repository.NovedadRepository;
import com.misgastos.repository.ProgramacionRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Locale;

/** Empleados del módulo de turnos (separados de los usuarios de la app). Nunca se borra a quien tenga historial. */
@Service
@Transactional
public class EmpleadoService {

    private static final Logger log = LoggerFactory.getLogger(EmpleadoService.class);
    private static final int MAX_NOMBRE = 100;

    @Autowired
    private EmpleadoRepository empleadoRepository;

    @Autowired
    private ProgramacionRepository programacionRepository;

    @Autowired
    private DescansoRepository descansoRepository;

    @Autowired
    private NovedadRepository novedadRepository;

    @Autowired
    private EncargadaSemanaRepository encargadaSemanaRepository;

    @Autowired
    private AuditoriaService auditoriaService;

    @RequierePermiso(Ventana.TURNOS)
    public Empleado crear(String nombre, LocalDate fechaIngreso, boolean esEncargada) {
        validar(nombre, fechaIngreso, null);
        String limpio = limpiarNombre(nombre);
        validarDuplicado(limpio, null);

        Empleado e = new Empleado();
        e.setNombre(limpio);
        e.setFechaIngreso(fechaIngreso);
        e.setEsEncargada(esEncargada);

        Empleado guardado = empleadoRepository.save(e);
        log.info("Empleado creado");
        log.debug("Empleado creado: id {}, encargada {}, ingreso {}", guardado.getId(), esEncargada, fechaIngreso);
        auditoriaService.registrarCambio("CREAR_EMPLEADO", "Empleado " + limpio + " creado"
                + (esEncargada ? " (encargada)" : "") + ", ingreso " + fechaIngreso);
        return guardado;
    }

    @RequierePermiso(Ventana.TURNOS)
    public Empleado actualizar(Long id, String nombre, LocalDate fechaIngreso, boolean esEncargada,
                               LocalDate fechaRetiro) {
        validar(nombre, fechaIngreso, fechaRetiro);
        Empleado e = obtener(id);
        String limpio = limpiarNombre(nombre);
        validarDuplicado(limpio, id);

        StringBuilder cambios = new StringBuilder();
        if (!e.getNombre().equals(limpio)) {
            cambios.append("nombre ").append(e.getNombre()).append(" → ").append(limpio).append("; ");
        }
        if (!Objects.equals(e.getFechaIngreso(), fechaIngreso)) {
            cambios.append("ingreso ").append(e.getFechaIngreso()).append(" → ").append(fechaIngreso).append("; ");
        }
        if (e.isEsEncargada() != esEncargada) {
            cambios.append("encargada ").append(e.isEsEncargada() ? "sí" : "no")
                    .append(" → ").append(esEncargada ? "sí" : "no").append("; ");
        }
        if (!Objects.equals(e.getFechaRetiro(), fechaRetiro)) {
            cambios.append("retiro ").append(e.getFechaRetiro() == null ? "ninguno" : e.getFechaRetiro())
                    .append(" → ").append(fechaRetiro == null ? "ninguno" : fechaRetiro).append("; ");
        }
        if (cambios.length() == 0) {
            log.debug("Empleado id {}: sin cambios, no se guarda", id);
            return e;
        }

        String anterior = e.getNombre();
        e.setNombre(limpio);
        e.setFechaIngreso(fechaIngreso);
        e.setEsEncargada(esEncargada);
        e.setFechaRetiro(fechaRetiro);

        Empleado guardado = empleadoRepository.save(e);
        log.info("Empleado actualizado");
        log.debug("Empleado actualizado: id {}", id);
        auditoriaService.registrarCambio("EDITAR_EMPLEADO", "Empleado " + anterior + ": " + cambios);
        return guardado;
    }
    
    /** Datos para el comprobante de nomina. Metodo aparte: no toca nombre, fechas ni encargada. Salario null = no cambiar. */
    @RequierePermiso(Ventana.TURNOS)
    public Empleado actualizarDatosNomina(Long id, String nombreCompleto, String cedula, String cargo,
                                          Long salarioMensual, String cuentaBancaria) {
        return actualizarDatosNomina(id, nombreCompleto, cedula, cargo, salarioMensual, cuentaBancaria, null, null);
    }

    /**
     * Igual, con el tipo de salario (V20). {@code tipo} null = no cambiar; {@code adicional} null = no cambiar.
     * Con MINIMO_MAS_ADICIONAL el adicional debe ser mayor que cero; con FIJO hace falta un salario.
     */
    @RequierePermiso(Ventana.TURNOS)
    public Empleado actualizarDatosNomina(Long id, String nombreCompleto, String cedula, String cargo,
                                          Long salarioMensual, String cuentaBancaria, TipoSalario tipo,
                                          Long adicional) {
        Empleado e = obtener(id);
        TipoSalario tipoFinal = tipo != null ? tipo : e.getTipoSalario();
        long adicionalFinal = adicional != null ? adicional : e.getAdicionalSalario();
        if (adicional != null && (adicional < 0 || adicional > 100_000_000L)) {
            throw new RuntimeException("El adicional no es valido");
        }
        if (tipoFinal == TipoSalario.MINIMO_MAS_ADICIONAL && adicionalFinal <= 0) {
            throw new RuntimeException("Escribe el adicional que se suma al salario minimo");
        }
        if (tipoFinal == TipoSalario.FIJO && salarioMensual == null && e.getSalarioMensual() == null && tipo != null) {
            throw new RuntimeException("Escribe el salario mensual");
        }
        String completo = textoOpcional(nombreCompleto);
        String cargoLimpio = textoOpcional(cargo);
        String cuenta = textoOpcional(cuentaBancaria);
        String ced = textoOpcional(cedula);

        if (completo != null && completo.length() > 120) {
            throw new RuntimeException("El nombre completo no puede pasar de 120 caracteres");
        }
        if (cargoLimpio != null && cargoLimpio.length() > 60) {
            throw new RuntimeException("El cargo no puede pasar de 60 caracteres");
        }
        if (cuenta != null && !cuenta.matches("[0-9\\- ]{1,30}")) {
            throw new RuntimeException("La cuenta solo puede tener numeros, espacios o guiones (maximo 30)");
        }
        if (ced != null) {
            ced = ced.replaceAll("[\\.\\s]", "");
            if (!ced.matches("\\d{5,15}")) {
                throw new RuntimeException("La cedula debe tener entre 5 y 15 digitos");
            }
            final String buscada = ced;
            boolean repetida = empleadoRepository.findAllByOrderByNombreAsc().stream()
                    .anyMatch(o -> !o.getId().equals(id) && buscada.equals(o.getCedula()));
            if (repetida) {
                throw new RuntimeException("Ya hay otro empleado con esa cedula");
            }
        }
        if (salarioMensual != null && (salarioMensual <= 0 || salarioMensual > 100_000_000L)) {
            throw new RuntimeException("El salario mensual no es valido");
        }

        List<String> cambios = new ArrayList<>();
        if (!Objects.equals(e.getNombreCompleto(), completo)) {
            cambios.add("nombre completo");
            e.setNombreCompleto(completo);
        }
        if (!Objects.equals(e.getCedula(), ced)) {
            cambios.add("cedula");
            e.setCedula(ced);
        }
        if (!Objects.equals(e.getCargo(), cargoLimpio)) {
            cambios.add("cargo");
            e.setCargo(cargoLimpio);
        }
        if (salarioMensual != null && !Objects.equals(e.getSalarioMensual(), salarioMensual)) {
            cambios.add("salario " + e.getSalarioMensual() + " -> " + salarioMensual);
            e.setSalarioMensual(salarioMensual);
        }
        if (tipoFinal != e.getTipoSalario()) {
            cambios.add("tipo de salario " + e.getTipoSalario().getTexto() + " -> " + tipoFinal.getTexto());
            e.setTipoSalario(tipoFinal);
        }
        if (adicionalFinal != e.getAdicionalSalario()) {
            cambios.add("adicional " + e.getAdicionalSalario() + " -> " + adicionalFinal);
            e.setAdicionalSalario(adicionalFinal);
        }
        if (!Objects.equals(e.getCuentaBancaria(), cuenta)) {
            cambios.add("cuenta bancaria");
            e.setCuentaBancaria(cuenta);
        }
        if (cambios.isEmpty()) {
            log.debug("Empleado id {}: datos de nomina sin cambios", id);
            return e;
        }

        Empleado guardado = empleadoRepository.save(e);
        log.info("Datos de nomina del empleado actualizados");
        log.debug("Datos de nomina actualizados: id {}, {}", id, cambios);
        auditoriaService.registrarCambio("EDITAR_DATOS_NOMINA",
                "Empleado " + e.getNombre() + ": " + String.join("; ", cambios));
        return guardado;
    }

    /**
     * Cambia la posición del empleado en Horas por quincena y Recibos (DEC-041). {@code orden} null = sin
     * posición (va al final, por nombre). Se permiten números repetidos: desempata el nombre.
     */
    @RequierePermiso(Ventana.TURNOS)
    public Empleado actualizarOrdenNomina(Long id, Integer orden) {
        Empleado e = obtener(id);
        if (orden != null && (orden < 1 || orden > 999)) {
            throw new RuntimeException("El orden en nómina debe ser un número entre 1 y 999");
        }
        if (Objects.equals(e.getOrdenNomina(), orden)) {
            return e;
        }
        String antes = e.getOrdenNomina() == null ? "sin orden" : String.valueOf(e.getOrdenNomina());
        String despues = orden == null ? "sin orden" : String.valueOf(orden);
        e.setOrdenNomina(orden);
        Empleado guardado = empleadoRepository.save(e);
        log.info("Orden en nomina actualizado");
        auditoriaService.registrarCambio("EDITAR_DATOS_NOMINA",
                "Empleado " + e.getNombre() + ": orden en nomina " + antes + " -> " + despues);
        return guardado;
    }

    /** Carita de la lista (DEC-104): HOMBRE, MUJER o null para ver las iniciales. Solo adorna. */
    @RequierePermiso(Ventana.TURNOS)
    public Empleado actualizarAvatar(Long id, String avatar) {
        if (avatar != null && !List.of("HOMBRE", "MUJER").contains(avatar)) {
            throw new RuntimeException("La carita no es válida");
        }
        Empleado e = obtener(id);
        if (Objects.equals(e.getAvatar(), avatar)) {
            return e;
        }
        e.setAvatar(avatar);
        Empleado guardado = empleadoRepository.save(e);
        log.info("Carita del empleado actualizada");
        auditoriaService.registrarCambio("EDITAR_EMPLEADO", "Empleado " + e.getNombre() + ": carita "
                + (avatar == null ? "con iniciales" : avatar.toLowerCase(Locale.ROOT)));
        return guardado;
    }

    private String textoOpcional(String texto) {
        if (texto == null) {
            return null;
        }
        String limpio = texto.trim().replaceAll("\\s+", " ");
        return limpio.isEmpty() ? null : limpio;
    }

    @RequierePermiso(Ventana.TURNOS)
    public Empleado retirar(Long id, LocalDate fechaRetiro) {
        Empleado e = obtener(id);
        if (e.getFechaRetiro() != null) {
            throw new RuntimeException("El empleado ya está retirado");
        }
        if (fechaRetiro == null) {
            throw new RuntimeException("La fecha de retiro es obligatoria");
        }
        if (e.getFechaIngreso() != null && fechaRetiro.isBefore(e.getFechaIngreso())) {
            throw new RuntimeException("La fecha de retiro no puede ser anterior a la de ingreso");
        }

        e.setFechaRetiro(fechaRetiro);
        Empleado guardado = empleadoRepository.save(e);
        log.info("Empleado retirado");
        log.debug("Empleado retirado: id {}, fecha {}", id, fechaRetiro);
        auditoriaService.registrarCambio("RETIRAR_EMPLEADO", "Empleado " + e.getNombre()
                + " retirado el " + fechaRetiro);
        return guardado;
    }

    @RequierePermiso(Ventana.TURNOS)
    public Empleado reactivar(Long id) {
        Empleado e = obtener(id);
        if (e.getFechaRetiro() == null) {
            throw new RuntimeException("El empleado ya está activo");
        }

        e.setFechaRetiro(null);
        Empleado guardado = empleadoRepository.save(e);
        log.info("Empleado reactivado");
        log.debug("Empleado reactivado: id {}", id);
        auditoriaService.registrarCambio("REACTIVAR_EMPLEADO", "Empleado " + e.getNombre() + " reactivado");
        return guardado;
    }

    /** Borra de verdad solo si no tiene historial. Sirve para corregir un empleado creado por error. */
    @RequierePermiso(value = Ventana.TURNOS, soloAdministrador = true)
    public void eliminar(Long id) {
        Empleado e = obtener(id);
        if (tieneHistorial(id)) {
            log.warn("No se eliminó el empleado: tiene historial");
            log.debug("Empleado id {} con historial: no se elimina", id);
            throw new RuntimeException("No se puede eliminar a " + e.getNombre()
                    + " porque tiene turnos, descansos o novedades. Retírelo en su lugar.");
        }

        empleadoRepository.delete(e);
        log.info("Empleado eliminado");
        log.debug("Empleado eliminado: id {}", id);
        auditoriaService.registrarCambio("ELIMINAR_EMPLEADO", "Empleado " + e.getNombre() + " eliminado");
    }

    public boolean tieneHistorial(Long id) {
        return programacionRepository.existsByEmpleadoId(id)
                || descansoRepository.existsByEmpleadoId(id)
                || novedadRepository.existsByEmpleadoIdOrEmpleado2Id(id, id)
                || encargadaSemanaRepository.findAll().stream()
                        .anyMatch(es -> es.getEmpleado() != null && id.equals(es.getEmpleado().getId()));
    }

    public List<Empleado> listarTodos() {
        return empleadoRepository.findAllByOrderByNombreAsc();
    }

    /** Los que trabajaban ese día, según sus fechas de ingreso y retiro. */
    public List<Empleado> listarVigentes(LocalDate dia) {
        return empleadoRepository.findAllByOrderByNombreAsc().stream()
                .filter(e -> e.vigenteEn(dia))
                .toList();
    }

    public Optional<Empleado> buscarPorId(Long id) {
        return empleadoRepository.findById(id);
    }

    private Empleado obtener(Long id) {
        return empleadoRepository.findById(id).orElseThrow(() -> {
            log.warn("Empleado no encontrado");
            log.debug("Empleado inexistente: id {}", id);
            return new RuntimeException("Empleado no encontrado");
        });
    }

    private String limpiarNombre(String nombre) {
        return nombre.trim().replaceAll("\\s+", " ");
    }

    private void validar(String nombre, LocalDate fechaIngreso, LocalDate fechaRetiro) {
        if (nombre == null || nombre.isBlank()) {
            throw new RuntimeException("El nombre es obligatorio");
        }
        if (limpiarNombre(nombre).length() > MAX_NOMBRE) {
            throw new RuntimeException("El nombre no puede pasar de " + MAX_NOMBRE + " caracteres");
        }
        if (fechaIngreso == null) {
            throw new RuntimeException("La fecha de ingreso es obligatoria");
        }
        if (fechaRetiro != null && fechaRetiro.isBefore(fechaIngreso)) {
            throw new RuntimeException("La fecha de retiro no puede ser anterior a la de ingreso");
        }
    }

    private void validarDuplicado(String nombreLimpio, Long idExcluir) {
        String buscado = normalizar(nombreLimpio);
        boolean duplicado = empleadoRepository.findAllByOrderByNombreAsc().stream()
                .anyMatch(o -> (idExcluir == null || !o.getId().equals(idExcluir))
                        && normalizar(o.getNombre()).equals(buscado));
        if (duplicado) {
            log.warn("No se guardó el empleado: el nombre ya existe");
            throw new RuntimeException("Ya existe un empleado con el nombre " + nombreLimpio
                    + " (se comparan sin tildes ni mayúsculas)");
        }
    }

    /** Minúsculas y sin tildes, para comparar nombres: "López" y "lopez" son el mismo. */
    private String normalizar(String texto) {
        return Normalizer.normalize(texto, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT);
    }
}