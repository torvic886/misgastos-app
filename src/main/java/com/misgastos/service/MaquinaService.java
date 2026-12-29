package com.misgastos.service;

import com.misgastos.model.Ventana;
import com.misgastos.model.Maquina;
import com.misgastos.repository.MaquinaRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Service
@Transactional
public class MaquinaService {

    private static final Logger log = LoggerFactory.getLogger(MaquinaService.class);

    @Autowired
    private MaquinaRepository maquinaRepository;

    @Autowired
    private LecturaService lecturaService;

    @Autowired
    private AuditoriaService auditoriaService;

    /**
     * Revisa la ficha (V25, DEC-058) antes de guardar nada: todo es opcional, textos de hasta 60 caracteres,
     * compra no posterior a hoy y valor no negativo.
     */
    public static void validarFicha(String marca, String modelo, String fabricante, LocalDate fechaCompra,
            BigDecimal valorCompra, LocalDate hoy) {
        for (String[] t : new String[][] { { "La marca", marca }, { "El modelo", modelo },
                { "El fabricante", fabricante } }) {
            if (t[1] != null && t[1].trim().length() > 60) {
                throw new IllegalArgumentException(t[0] + " admite hasta 60 caracteres.");
            }
        }
        if (fechaCompra != null && fechaCompra.isAfter(hoy)) {
            throw new IllegalArgumentException("La fecha de compra no puede ser posterior a hoy.");
        }
        if (valorCompra != null && valorCompra.signum() < 0) {
            throw new IllegalArgumentException("El valor de compra no puede ser negativo.");
        }
    }

    /** Guarda la ficha de la máquina: marca, modelo, fabricante, fecha y valor de compra (DEC-058). */
    @RequierePermiso(Ventana.MAQUINAS)
    public Maquina guardarFicha(Long id, String marca, String modelo, String fabricante, LocalDate fechaCompra,
            BigDecimal valorCompra) {
        validarFicha(marca, modelo, fabricante, fechaCompra, valorCompra, LocalDate.now());
        Maquina m = obtener(id);
        boolean cambia = !java.util.Objects.equals(m.getMarca(), vacioANulo(marca))
                || !java.util.Objects.equals(m.getModelo(), vacioANulo(modelo))
                || !java.util.Objects.equals(m.getFabricante(), vacioANulo(fabricante))
                || !java.util.Objects.equals(m.getFechaCompra(), fechaCompra)
                || (m.getValorCompra() == null ? valorCompra != null
                        : valorCompra == null || m.getValorCompra().compareTo(valorCompra) != 0);
        if (!cambia) {
            return m;
        }
        m.setMarca(vacioANulo(marca));
        m.setModelo(vacioANulo(modelo));
        m.setFabricante(vacioANulo(fabricante));
        m.setFechaCompra(fechaCompra);
        m.setValorCompra(valorCompra);
        Maquina guardada = maquinaRepository.save(m);
        auditoriaService.registrarCambio("MAQUINA_FICHA", "Máquina " + m.getCodigo() + ": ficha actualizada");
        return guardada;
    }

    private static String vacioANulo(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    @RequierePermiso(Ventana.MAQUINAS)
    public Maquina crear(Long codigo, BigDecimal denominacion, String nombre, String serial, String juego,
                         Long contadorIn, Long contadorOut, Long contadorPrem, LocalDate fechaAlta) {
        validarDatos(codigo, denominacion, nombre, serial, juego);
        
        if (maquinaRepository.existsByCodigo(codigo)) {
            log.warn("No se creó la máquina: el código ya existe");
            log.debug("Código duplicado al crear máquina: {}", codigo);
            throw new RuntimeException("Ya existe una máquina con el código " + codigo);
        }

        Maquina m = new Maquina();
        m.setCodigo(codigo);
        m.setDenominacion(denominacion);
        m.setNombre(nombre.trim());
        m.setSerial(serial.trim());
        m.setJuego(juego.trim());
        m.setContadorIn(contadorIn == null ? 0L : contadorIn);
        m.setContadorOut(contadorOut == null ? 0L : contadorOut);
        m.setContadorPrem(contadorPrem == null ? 0L : contadorPrem);
        m.setFechaAlta(fechaAlta != null ? fechaAlta : LocalDate.now());
        m.setActiva(true);

        Maquina guardada = maquinaRepository.save(m);

        // SQLite reutiliza el id de una máquina borrada. Si quedaron lecturas con ese id
        // (borrado fuera de la app), no se deben mezclar con la máquina nueva.
        long huerfanas = lecturaService.contarLecturas(guardada.getId());
        if (huerfanas > 0) {
            log.warn("No se creó la máquina: hay lecturas huérfanas con el mismo id interno");
            log.debug("Lecturas huérfanas para el id {}: {}", guardada.getId(), huerfanas);
            throw new RuntimeException("No se pudo crear la máquina: la base tiene " + huerfanas
                    + " lectura(s) huérfana(s) con el mismo id interno (quedaron de una máquina "
                    + "borrada fuera de la aplicación). Hay que limpiarlas antes de crear la máquina.");
        }

        lecturaService.registrarInicial(guardada);

        log.info("Máquina creada");
        log.debug("Máquina creada: id {}, código {}", guardada.getId(), codigo);
        auditoriaService.registrarCambio("CREAR_MAQUINA",
                "Máquina " + codigo + " (" + nombre.trim() + ") creada");
        return guardada;
    }

    @RequierePermiso(Ventana.MAQUINAS)
    public Maquina actualizar(Long id, Long codigo, BigDecimal denominacion, String nombre, String serial,
            String juego, Long contadorIn, Long contadorOut, Long contadorPrem) {
return actualizar(id, codigo, denominacion, nombre, serial, juego,
contadorIn, contadorOut, contadorPrem, null);
}

/** denominacionDesde = null: corrige todo el historial; con fecha: solo las lecturas desde esa fecha. */
@RequierePermiso(Ventana.MAQUINAS)
public Maquina actualizar(Long id, Long codigo, BigDecimal denominacion, String nombre, String serial,
            String juego, Long contadorIn, Long contadorOut, Long contadorPrem,
            LocalDate denominacionDesde) {
validarDatos(codigo, denominacion, nombre, serial, juego);
Maquina m = obtener(id);
BigDecimal denominacionAnterior = m.getDenominacion();

Optional<Maquina> otra = maquinaRepository.findByCodigo(codigo);
if (otra.isPresent() && !otra.get().getId().equals(id)) {
log.warn("No se actualizó la máquina: el código ya existe en otra máquina");
log.debug("Código duplicado al actualizar máquina id {}: {}", id, codigo);
throw new RuntimeException("Ya existe otra máquina con el código " + codigo);
}

m.setCodigo(codigo);
m.setDenominacion(denominacion);
m.setNombre(nombre.trim());
m.setSerial(serial.trim());
m.setJuego(juego.trim());

validarContadores(contadorIn, contadorOut, contadorPrem);
m.setContadorIn(contadorIn);
m.setContadorOut(contadorOut);
m.setContadorPrem(contadorPrem);
// Si ya tiene lecturas, se corrige también la lectura INICIAL para que el historial coincida
if (lecturaService.existenLecturas(id)) {
lecturaService.corregirInicial(id, denominacion, contadorIn, contadorOut, contadorPrem);
}

// Si cambió la denominación, se actualizan las lecturas (todas, o desde la fecha elegida)
if (denominacionAnterior.compareTo(denominacion) != 0) {
int n = lecturaService.actualizarDenominacion(id, denominacion, denominacionDesde);
auditoriaService.registrarCambio("CAMBIO_DENOMINACION",
  "Máquina " + codigo + ": " + denominacionAnterior + " → " + denominacion
  + (denominacionDesde == null ? " (todo el historial)" : " (desde " + denominacionDesde + ")")
  + ", lecturas actualizadas: " + n);
}

Maquina guardada = maquinaRepository.save(m);
log.info("Máquina actualizada");
log.debug("Máquina actualizada: id {}, código {}", id, codigo);
auditoriaService.registrarCambio("ACTUALIZAR_MAQUINA", "Máquina " + codigo + " actualizada");
return guardada;
}

    @RequierePermiso(Ventana.MAQUINAS)
    public Maquina darDeBaja(Long id, LocalDate fechaBaja, String motivo) {
        Maquina m = obtener(id);
        if (!m.isActiva()) {
            throw new RuntimeException("La máquina ya está de baja");
        }
        if (fechaBaja == null) {
            throw new RuntimeException("La fecha de baja es obligatoria");
        }
        if (motivo == null || motivo.isBlank()) {
            throw new RuntimeException("El motivo de baja es obligatorio");
        }

        m.setActiva(false);
        m.setFechaBaja(fechaBaja);
        m.setMotivoBaja(motivo.trim());
        Maquina guardada = maquinaRepository.save(m);
        log.info("Máquina dada de baja");
        log.debug("Máquina de baja: id {}, código {}, fecha {}", id, m.getCodigo(), fechaBaja);
        auditoriaService.registrarCambio("BAJA_MAQUINA", "Máquina " + m.getCodigo()
                + " dada de baja el " + fechaBaja + ": " + motivo.trim());
        return guardada;
    }

    @RequierePermiso(Ventana.MAQUINAS)
    public Maquina reactivar(Long id) {
        Maquina m = obtener(id);
        if (m.isActiva()) {
            throw new RuntimeException("La máquina ya está activa");
        }

        m.setActiva(true);
        m.setFechaBaja(null);
        m.setMotivoBaja(null);
        Maquina guardada = maquinaRepository.save(m);
        log.info("Máquina reactivada");
        log.debug("Máquina reactivada: id {}, código {}", id, m.getCodigo());
        auditoriaService.registrarCambio("REACTIVAR_MAQUINA", "Máquina " + m.getCodigo() + " reactivada");
        return guardada;
    }
    
    /** Cambia la fecha de alta de varias máquinas y mueve su lectura inicial. Todo o nada. */
    @RequierePermiso(Ventana.MAQUINAS)
    public int cambiarFechaAlta(List<Long> ids, LocalDate nuevaFecha) {
        if (nuevaFecha == null) {
            throw new RuntimeException("La fecha de alta es obligatoria");
        }
        if (nuevaFecha.isAfter(LocalDate.now())) {
            throw new RuntimeException("La fecha de alta no puede ser futura");
        }
        int cambiadas = 0;
        for (Long id : ids) {
            Maquina m = obtener(id);
            if (!m.isActiva()) {
                throw new RuntimeException("La máquina " + m.getCodigo() + " está de baja");
            }
            LocalDate anterior = m.getFechaAlta();
            if (nuevaFecha.equals(anterior)) {
                continue;
            }
            lecturaService.moverInicial(m, nuevaFecha);
            m.setFechaAlta(nuevaFecha);
            maquinaRepository.save(m);
            auditoriaService.registrarCambio("CAMBIAR_FECHA_ALTA",
                    "Máquina " + m.getCodigo() + ": " + anterior + " → " + nuevaFecha);
            cambiadas++;
        }
        log.info("Fecha de alta cambiada en {} máquina(s)", cambiadas);
        return cambiadas;
    }

    /** Borra para siempre una máquina de baja, junto con sus lecturas. */
    @RequierePermiso(value = Ventana.MAQUINAS, soloAdministrador = true)
    public void eliminarDefinitivamente(Long id) {
        Maquina m = obtener(id);
        if (m.isActiva()) {
            throw new RuntimeException("Solo se pueden eliminar máquinas que están de baja");
        }

        long lecturas = lecturaService.contarLecturas(id);
        lecturaService.eliminarLecturasDe(id);
        maquinaRepository.delete(m);

        log.info("Máquina eliminada definitivamente");
        log.debug("Máquina eliminada: id {}, código {}, lecturas borradas {}", id, m.getCodigo(), lecturas);
        auditoriaService.registrarCambio("ELIMINAR_MAQUINA", "Máquina " + m.getCodigo()
                + " eliminada con " + lecturas + " lectura(s)");
    }

    public long contarLecturas(Long id) {
        return lecturaService.contarLecturas(id);
    }
    

    public List<Maquina> listarActivas() {
        return maquinaRepository.findByActivaTrueOrderByCodigoAsc();
    }

    public List<Maquina> listarBajas() {
        return maquinaRepository.findByActivaFalseOrderByFechaBajaDesc();
    }

    public Optional<Maquina> buscarPorId(Long id) {
        return maquinaRepository.findById(id);
    }

    private Maquina obtener(Long id) {
        return maquinaRepository.findById(id).orElseThrow(() -> {
            log.warn("Máquina no encontrada");
            log.debug("Máquina inexistente: id {}", id);
            return new RuntimeException("Máquina no encontrada");
        });
    }

    private void validarDatos(Long codigo, BigDecimal denominacion, String nombre, String serial, String juego) {
        if (codigo == null || codigo <= 0) {
            throw new RuntimeException("El código debe ser un número mayor que cero");
        }
        if (denominacion == null || denominacion.compareTo(BigDecimal.ZERO) <= 0) {
            throw new RuntimeException("La denominación debe ser mayor que cero");
        }
        if (nombre == null || nombre.isBlank()) {
            throw new RuntimeException("El nombre es obligatorio");
        }
        if (serial == null || serial.isBlank()) {
            throw new RuntimeException("El serial es obligatorio");
        }
        if (juego == null || juego.isBlank()) {
            throw new RuntimeException("El juego es obligatorio");
        }
    }

    private void validarContadores(Long contadorIn, Long contadorOut, Long contadorPrem) {
        if (contadorIn == null || contadorIn < 0) {
            throw new RuntimeException("El contador In no puede estar vacío ni ser negativo");
        }
        if (contadorOut == null || contadorOut < 0) {
            throw new RuntimeException("El contador Out no puede estar vacío ni ser negativo");
        }
        if (contadorPrem == null || contadorPrem < 0) {
            throw new RuntimeException("El contador Prem no puede estar vacío ni ser negativo");
        }
    }
}