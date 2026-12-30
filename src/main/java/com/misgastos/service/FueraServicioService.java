package com.misgastos.service;

import com.misgastos.model.Ventana;
import com.misgastos.model.FueraServicio;
import com.misgastos.model.Maquina;
import com.misgastos.repository.FueraServicioRepository;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Periodos en que una máquina estuvo fuera de servicio (V25, DEC-058, REP-011). Esos días no cuentan como
 * activos en el reparto de gastos ni disparan la alerta «sin lecturas». Cada cambio se audita.
 */
@Service
public class FueraServicioService {

    private final FueraServicioRepository repositorio;
    private final AuditoriaService auditoria;
    private final SesionActual sesion;

    public FueraServicioService(FueraServicioRepository repositorio, AuditoriaService auditoria, SesionActual sesion) {
        this.repositorio = repositorio;
        this.auditoria = auditoria;
        this.sesion = sesion;
    }

    @Transactional(readOnly = true)
    public List<FueraServicio> listar(Long maquinaId) {
        return repositorio.findByMaquinaIdOrderByDesdeDesc(maquinaId);
    }

    /** Registra un periodo nuevo. {@code hasta} vacío = sigue fuera de servicio. */
    @Transactional
    @RequierePermiso(Ventana.MAQUINAS)
    public FueraServicio registrar(Maquina maquina, LocalDate desde, LocalDate hasta, String motivo, LocalDate hoy) {
        validar(maquina, null, desde, hasta, motivo, hoy);
        FueraServicio f = new FueraServicio();
        f.setMaquina(maquina);
        f.setDesde(desde);
        f.setHasta(hasta);
        f.setMotivo(motivo.trim());
        f.setRegistradoPor(sesion == null ? null : sesion.getUsername());
        f.setRegistradoEn(LocalDateTime.now());
        FueraServicio guardado = repositorio.save(f);
        auditar("MAQUINA_FUERA_SERVICIO", maquina, desde, hasta, f.getMotivo());
        return guardado;
    }

    /** Cambia fechas o motivo de un periodo, por ejemplo para cerrarlo cuando la máquina vuelve a funcionar. */
    @Transactional
    @RequierePermiso(Ventana.MAQUINAS)
    public FueraServicio actualizar(Long id, LocalDate desde, LocalDate hasta, String motivo, LocalDate hoy) {
        FueraServicio f = repositorio.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("El periodo ya no existe."));
        validar(f.getMaquina(), id, desde, hasta, motivo, hoy);
        f.setDesde(desde);
        f.setHasta(hasta);
        f.setMotivo(motivo.trim());
        auditar("MAQUINA_FUERA_SERVICIO_EDITADO", f.getMaquina(), desde, hasta, f.getMotivo());
        return repositorio.save(f);
    }

    @Transactional
    @RequierePermiso(Ventana.MAQUINAS)
    public void eliminar(Long id) {
        repositorio.findById(id).ifPresent(f -> {
            repositorio.delete(f);
            auditar("MAQUINA_FUERA_SERVICIO_ELIMINADO", f.getMaquina(), f.getDesde(), f.getHasta(), f.getMotivo());
        });
    }

    /**
     * Días fuera de servicio de cada máquina entre {@code desde} y {@code hasta} (ambos incluidos). Un periodo
     * abierto llega hasta {@code hoy}.
     */
    @Transactional(readOnly = true)
    public Map<Long, Integer> diasFuera(LocalDate desde, LocalDate hasta, LocalDate hoy) {
        return contar(repositorio.enRango(desde, hasta), desde, hasta, hoy);
    }

    static Map<Long, Integer> contar(List<FueraServicio> periodos, LocalDate desde, LocalDate hasta, LocalDate hoy) {
        Map<Long, Set<LocalDate>> dias = new HashMap<>();
        for (FueraServicio f : periodos) {
            LocalDate fin = f.getHasta() != null ? f.getHasta() : hoy;
            LocalDate a = f.getDesde().isAfter(desde) ? f.getDesde() : desde;
            LocalDate b = fin.isBefore(hasta) ? fin : hasta;
            for (LocalDate d = a; !d.isAfter(b); d = d.plusDays(1)) {
                dias.computeIfAbsent(f.getMaquina().getId(), k -> new HashSet<>()).add(d);
            }
        }
        Map<Long, Integer> r = new HashMap<>();
        dias.forEach((id, s) -> r.put(id, s.size()));
        return r;
    }

    private void validar(Maquina maquina, Long propio, LocalDate desde, LocalDate hasta, String motivo,
            LocalDate hoy) {
        if (maquina == null) {
            throw new IllegalArgumentException("Elija la máquina.");
        }
        if (desde == null) {
            throw new IllegalArgumentException("Escriba desde qué día está fuera de servicio.");
        }
        if (motivo == null || motivo.isBlank()) {
            throw new IllegalArgumentException("Escriba el motivo (por ejemplo: dañada, en arreglo).");
        }
        if (motivo.trim().length() > 200) {
            throw new IllegalArgumentException("El motivo admite hasta 200 caracteres.");
        }
        if (desde.isAfter(hoy)) {
            throw new IllegalArgumentException("La fecha «desde» no puede ser posterior a hoy.");
        }
        if (hasta != null && hasta.isBefore(desde)) {
            throw new IllegalArgumentException("La fecha «hasta» no puede ser anterior a «desde».");
        }
        if (maquina.getFechaAlta() != null && desde.isBefore(maquina.getFechaAlta())) {
            throw new IllegalArgumentException("La máquina se dio de alta el " + maquina.getFechaAlta()
                    + "; el periodo no puede empezar antes.");
        }
        LocalDate fin = hasta != null ? hasta : LocalDate.MAX;
        for (FueraServicio otro : repositorio.findByMaquinaIdOrderByDesdeDesc(maquina.getId())) {
            if (otro.getId().equals(propio)) {
                continue;
            }
            LocalDate otroFin = otro.getHasta() != null ? otro.getHasta() : LocalDate.MAX;
            if (!desde.isAfter(otroFin) && !otro.getDesde().isAfter(fin)) {
                throw new IllegalArgumentException("Se cruza con otro periodo fuera de servicio que empieza el "
                        + otro.getDesde() + ".");
            }
        }
    }

    private void auditar(String accion, Maquina m, LocalDate desde, LocalDate hasta, String motivo) {
        if (auditoria != null) {
            auditoria.registrarCambio(accion, "Máquina " + m.getCodigo() + ": " + desde + " a "
                    + (hasta == null ? "sigue" : hasta) + " (" + motivo + ")");
        }
    }

    /** Días entre dos fechas, ambas incluidas. */
    static int dias(LocalDate a, LocalDate b) {
        return b.isBefore(a) ? 0 : (int) ChronoUnit.DAYS.between(a, b) + 1;
    }
}
