package com.misgastos.service;

import com.misgastos.model.Ventana;
import com.misgastos.model.ClaveParametro;
import com.misgastos.model.ParametroNomina;
import com.misgastos.repository.ParametroNominaRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Parametros de nomina con fecha de vigencia. El valor de un dia es el de la fila con la
 * fecha_desde mas reciente que no pase de ese dia. Si falta, el calculo se detiene: nunca se supone.
 */
@Service
@Transactional
public class ParametroNominaService {

    private static final Logger log = LoggerFactory.getLogger(ParametroNominaService.class);
    private static final int MAX_NOTA = 200;

    @Autowired
    private ParametroNominaRepository parametroRepository;

    @Autowired
    private AuditoriaService auditoriaService;

    @RequierePermiso(value = Ventana.NOMINA, soloAdministrador = true)
    public ParametroNomina crear(ClaveParametro clave, Integer valor, LocalDate fechaDesde, String nota) {
        validar(clave, valor, fechaDesde, nota);
        if (parametroRepository.existsByClaveAndFechaDesde(clave.name(), fechaDesde)) {
            throw duplicado(clave.name(), fechaDesde);
        }

        ParametroNomina p = new ParametroNomina();
        p.setClave(clave.name());
        p.setValor(valor);
        p.setFechaDesde(fechaDesde);
        p.setNota(limpiarNota(nota));

        ParametroNomina guardado = parametroRepository.save(p);
        log.info("Parámetro de nómina creado");
        log.debug("Parámetro de nómina creado: id {}, clave {}, desde {}", guardado.getId(), clave.name(), fechaDesde);
        auditoriaService.registrarCambio("CREAR_PARAMETRO_NOMINA",
                "Parámetro " + clave.getEtiqueta() + ": " + valor + " desde " + fechaDesde);
        return guardado;
    }

    /** La clave no se cambia: solo valor, fecha de vigencia y nota. */
    @RequierePermiso(value = Ventana.NOMINA, soloAdministrador = true)
    public ParametroNomina actualizar(Long id, Integer valor, LocalDate fechaDesde, String nota) {
        ParametroNomina p = obtener(id);
        ClaveParametro clave = ClaveParametro.deNombre(p.getClave());
        if (clave == null) {
            log.warn("Parámetro de nómina con clave desconocida");
            log.debug("Clave desconocida en parametro_nomina: id {}, clave {}", id, p.getClave());
            throw new RuntimeException("El parámetro tiene una clave desconocida: " + p.getClave());
        }
        validar(clave, valor, fechaDesde, nota);

        String notaLimpia = limpiarNota(nota);
        boolean cambiaFecha = !fechaDesde.equals(p.getFechaDesde());
        if (!cambiaFecha && valor.equals(p.getValor()) && Objects.equals(notaLimpia, p.getNota())) {
            log.debug("Parámetro de nómina id {}: sin cambios, no se guarda", id);
            return p;
        }
        if (cambiaFecha && parametroRepository.existsByClaveAndFechaDesde(clave.name(), fechaDesde)) {
            throw duplicado(clave.name(), fechaDesde);
        }

        String antes = p.getValor() + " desde " + p.getFechaDesde();
        p.setValor(valor);
        p.setFechaDesde(fechaDesde);
        p.setNota(notaLimpia);

        ParametroNomina guardado = parametroRepository.save(p);
        log.info("Parámetro de nómina actualizado");
        log.debug("Parámetro de nómina actualizado: id {}, clave {}", id, clave.name());
        auditoriaService.registrarCambio("EDITAR_PARAMETRO_NOMINA",
                "Parámetro " + clave.getEtiqueta() + ": " + antes + " → " + valor + " desde " + fechaDesde);
        return guardado;
    }

    @RequierePermiso(value = Ventana.NOMINA, soloAdministrador = true)
    public void eliminar(Long id) {
        ParametroNomina p = obtener(id);
        parametroRepository.delete(p);
        log.info("Parámetro de nómina eliminado");
        log.debug("Parámetro de nómina eliminado: id {}, clave {}, desde {}", id, p.getClave(), p.getFechaDesde());
        auditoriaService.registrarCambio("ELIMINAR_PARAMETRO_NOMINA",
                "Parámetro " + etiquetaDe(p.getClave()) + ": " + p.getValor() + " desde " + p.getFechaDesde() + " eliminado");
    }

    public List<ParametroNomina> listar() {
        return parametroRepository.findAllByOrderByClaveAscFechaDesdeDesc();
    }

    /** Como valorVigente, pero si no hay valor vigente devuelve {@code defecto} en vez de detenerse. */
    @Transactional(readOnly = true)
    public int valorVigenteODefecto(ClaveParametro clave, LocalDate dia, int defecto) {
        return parametroRepository.findFirstByClaveAndFechaDesdeLessThanEqualOrderByFechaDesdeDesc(clave.name(), dia)
                .map(ParametroNomina::getValor).orElse(defecto);
    }

    /** Valor vigente de un parametro en un dia, o vacío si no hay ninguno (para claves opcionales). */
    @Transactional(readOnly = true)
    public Optional<Integer> valorVigenteOpcional(ClaveParametro clave, LocalDate dia) {
        return parametroRepository.findFirstByClaveAndFechaDesdeLessThanEqualOrderByFechaDesdeDesc(clave.name(), dia)
                .map(ParametroNomina::getValor);
    }

    /** Valor vigente de un parametro en un dia. Si no hay ninguno, se detiene con un mensaje claro. */
    @Transactional(readOnly = true)
    public int valorVigente(ClaveParametro clave, LocalDate dia) {
        if (clave == null) {
            throw new RuntimeException("La clave del parámetro es obligatoria");
        }
        if (dia == null) {
            throw new RuntimeException("La fecha es obligatoria para consultar el parámetro");
        }
        ParametroNomina p = parametroRepository
                .findFirstByClaveAndFechaDesdeLessThanEqualOrderByFechaDesdeDesc(clave.name(), dia)
                .orElseThrow(() -> {
                    log.warn("Falta un parámetro de nómina vigente");
                    log.debug("Sin parámetro vigente: clave {}, dia {}", clave.name(), dia);
                    return new RuntimeException("Falta el parámetro '" + clave.getEtiqueta()
                            + "' vigente el " + dia + ". Cárgalo en la ventana Nómina.");
                });
        return p.getValor();
    }

    private ParametroNomina obtener(Long id) {
        return parametroRepository.findById(id).orElseThrow(() -> {
            log.warn("Parámetro de nómina no encontrado");
            log.debug("Parámetro de nómina inexistente: id {}", id);
            return new RuntimeException("Parámetro de nómina no encontrado");
        });
    }

    private String etiquetaDe(String nombreClave) {
        ClaveParametro c = ClaveParametro.deNombre(nombreClave);
        return c != null ? c.getEtiqueta() : nombreClave;
    }

    private RuntimeException duplicado(String nombreClave, LocalDate fechaDesde) {
        log.warn("No se guardó el parámetro de nómina: ya existe para esa fecha");
        log.debug("Parámetro duplicado: clave {}, desde {}", nombreClave, fechaDesde);
        return new RuntimeException("Ya hay un valor de '" + etiquetaDe(nombreClave) + "' desde el " + fechaDesde);
    }

    private String limpiarNota(String nota) {
        if (nota == null) {
            return null;
        }
        String limpia = nota.trim().replaceAll("\\s+", " ");
        return limpia.isEmpty() ? null : limpia;
    }

    private void validar(ClaveParametro clave, Integer valor, LocalDate fechaDesde, String nota) {
        if (clave == null) {
            throw new RuntimeException("La clave es obligatoria");
        }
        if (valor == null) {
            throw new RuntimeException("El valor es obligatorio");
        }
        if (fechaDesde == null) {
            throw new RuntimeException("La fecha de vigencia es obligatoria");
        }
        if (valor < clave.getMinimo() || valor > clave.getMaximo()) {
            throw new RuntimeException("El valor de '" + clave.getEtiqueta() + "' debe estar entre "
                    + clave.getMinimo() + " y " + clave.getMaximo() + " (" + clave.getUnidad() + ")");
        }
        String limpia = limpiarNota(nota);
        if (limpia != null && limpia.length() > MAX_NOTA) {
            throw new RuntimeException("La nota no puede pasar de " + MAX_NOTA + " caracteres");
        }
    }
}