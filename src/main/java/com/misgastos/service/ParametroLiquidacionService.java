package com.misgastos.service;

import com.misgastos.model.ClaveLiquidacion;
import com.misgastos.model.ParametroLiquidacion;
import com.misgastos.model.Ventana;
import com.misgastos.repository.ParametroLiquidacionRepository;
import com.misgastos.service.diseno.Diseno;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Valores de la liquidación mensual con vigencia por mes (DEC-114). Solo los cambia un administrador. */
@Service
@Transactional
public class ParametroLiquidacionService {

    private static final Logger log = LoggerFactory.getLogger(ParametroLiquidacionService.class);
    private static final BigDecimal CIEN = BigDecimal.valueOf(100);
    private static final BigDecimal MAXIMO_PESOS = BigDecimal.valueOf(9_999_999_999L);

    @Autowired
    private ParametroLiquidacionRepository repositorio;
    @Autowired
    private AuditoriaService auditoriaService;

    /** Todo el historial, del más reciente al más antiguo. */
    @Transactional(readOnly = true)
    public List<ParametroLiquidacion> listar() {
        return repositorio.findAllByOrderByDesdeDesc();
    }

    /** Lo que vale cada concepto en ese mes; el que no tenga valor no sale en el mapa. */
    @Transactional(readOnly = true)
    public Map<ClaveLiquidacion, ParametroLiquidacion> vigentes(YearMonth mes) {
        return vigentes(repositorio.findAllByOrderByDesdeDesc(), mes);
    }

    public static Map<ClaveLiquidacion, ParametroLiquidacion> vigentes(List<ParametroLiquidacion> delMasReciente,
                                                                       YearMonth mes) {
        Map<ClaveLiquidacion, ParametroLiquidacion> vigentes = new EnumMap<>(ClaveLiquidacion.class);
        delMasReciente.stream().filter(p -> !p.getDesde().isAfter(mes.atDay(1)))
            .forEach(p -> vigentes.putIfAbsent(p.getClave(), p));
        return vigentes;
    }

    @RequierePermiso(value = Ventana.MAQUINAS, soloAdministrador = true)
    public ParametroLiquidacion crear(ClaveLiquidacion clave, BigDecimal valor, YearMonth desde) {
        validar(clave, valor, desde);
        rechazarRepetido(clave, desde.atDay(1));
        ParametroLiquidacion p = new ParametroLiquidacion();
        p.setClave(clave);
        poner(p, valor, desde);
        ParametroLiquidacion guardado = repositorio.save(p);
        registrar("CREAR_PARAMETRO_LIQUIDACION", clave, texto(guardado));
        return guardado;
    }

    /** Corrige un valor ya escrito; el concepto no cambia. */
    @RequierePermiso(value = Ventana.MAQUINAS, soloAdministrador = true)
    public ParametroLiquidacion actualizar(Long id, BigDecimal valor, YearMonth desde) {
        ParametroLiquidacion p = obtener(id);
        validar(p.getClave(), valor, desde);
        boolean otraFecha = !desde.atDay(1).equals(p.getDesde());
        if (!otraFecha && valor.compareTo(p.getValor()) == 0) {
            return p;
        }
        if (otraFecha) {
            rechazarRepetido(p.getClave(), desde.atDay(1));
        }
        String antes = texto(p);
        poner(p, valor, desde);
        ParametroLiquidacion guardado = repositorio.save(p);
        registrar("EDITAR_PARAMETRO_LIQUIDACION", p.getClave(), antes + " → " + texto(guardado));
        return guardado;
    }

    @RequierePermiso(value = Ventana.MAQUINAS, soloAdministrador = true)
    public void eliminar(Long id) {
        ParametroLiquidacion p = obtener(id);
        repositorio.delete(p);
        registrar("ELIMINAR_PARAMETRO_LIQUIDACION", p.getClave(), texto(p) + " eliminado");
    }

    /** "12 %" o "$189.236". */
    public static String mostrar(ClaveLiquidacion clave, BigDecimal valor) {
        return clave.esPorcentaje() ? numero(valor) + " %" : Diseno.moneda(valor);
    }

    /** "12" o "12,5". */
    public static String numero(BigDecimal valor) {
        return valor.stripTrailingZeros().toPlainString().replace('.', ',');
    }

    private static void poner(ParametroLiquidacion p, BigDecimal valor, YearMonth desde) {
        p.setValor(valor.setScale(2, RoundingMode.HALF_UP));
        p.setDesde(desde.atDay(1));
    }

    private void validar(ClaveLiquidacion clave, BigDecimal valor, YearMonth desde) {
        if (clave == null || valor == null || desde == null) {
            throw new RuntimeException("Escribe el valor y elige desde qué mes sirve");
        }
        BigDecimal maximo = clave.esPorcentaje() ? CIEN : MAXIMO_PESOS;
        if (valor.signum() < 0 || valor.compareTo(maximo) > 0) {
            throw new RuntimeException(clave.esPorcentaje() ? "El porcentaje debe estar entre 0 y 100"
                : "El valor debe estar entre $0 y " + Diseno.moneda(MAXIMO_PESOS));
        }
    }

    private void rechazarRepetido(ClaveLiquidacion clave, LocalDate desde) {
        if (repositorio.existsByClaveAndDesde(clave, desde)) {
            throw new RuntimeException("Ya hay un valor de «" + clave.getEtiqueta()
                + "» desde ese mes. Para corregirlo, usa Editar.");
        }
    }

    private ParametroLiquidacion obtener(Long id) {
        return repositorio.findById(id).orElseThrow(() -> new RuntimeException("Ese valor ya no existe"));
    }

    private void registrar(String accion, ClaveLiquidacion clave, String detalle) {
        log.info("Parámetro de liquidación: {}", accion);
        auditoriaService.registrarCambio(accion, clave.getEtiqueta() + ": " + detalle);
    }

    private static String texto(ParametroLiquidacion p) {
        return mostrar(p.getClave(), p.getValor()) + " desde " + YearMonth.from(p.getDesde());
    }
}
