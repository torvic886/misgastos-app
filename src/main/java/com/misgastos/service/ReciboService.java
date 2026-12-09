package com.misgastos.service;

import com.misgastos.model.ClaveParametro;
import com.misgastos.model.Empleado;
import com.misgastos.service.CalculadoraRecibo.Entrada;
import com.misgastos.service.CalculadoraRecibo.Resultado;
import com.misgastos.service.HorasQuincenaService.FilaHoras;
import com.misgastos.service.HorasQuincenaService.Quincena;
import com.misgastos.service.NovedadesQuincena.Resumen;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Arma los recibos de una quincena: junta horas, novedades, salarios y parametros vigentes. */
@Service
@Transactional(readOnly = true)
public class ReciboService {

    private static final Logger log = LoggerFactory.getLogger(ReciboService.class);

    /** Dias de cada quincena, como la tabla en papel. Las novedades los descuentan. */
    static final int DIAS_QUINCENA = 15;

    public record Recibo(Empleado empleado, int diasLiquidados, Entrada entrada, Resultado resultado) {
    }

    @Autowired
    private HorasQuincenaService horasService;
    @Autowired
    private NovedadService novedadService;
    @Autowired
    private ParametroNominaService parametros;

    public List<Recibo> calcular(YearMonth mes, int numeroQuincena) {
        return calcular(mes, numeroQuincena, null);
    }

    /** Igual que calcular(mes, quincena), pero solo para un empleado (empleadoId null = todos). */
    public List<Recibo> calcular(YearMonth mes, int numeroQuincena, Long empleadoId) {
        Quincena q = HorasQuincenaService.quincena(mes, numeroQuincena);
        LocalDate dia = q.hasta();

        int salarioMinimo = parametros.valorVigente(ClaveParametro.SALARIO_MINIMO, dia);
        int auxilio = parametros.valorVigente(ClaveParametro.AUXILIO_TRANSPORTE, dia);
        int divisor = parametros.valorVigente(ClaveParametro.DIVISOR_HORA, dia);
        int pctNocturno = parametros.valorVigente(ClaveParametro.RECARGO_NOCTURNO, dia);
        int pctHED = parametros.valorVigente(ClaveParametro.EXTRA_DIURNA, dia);
        int pctHEN = parametros.valorVigente(ClaveParametro.EXTRA_NOCTURNA, dia);
        int pctDominical = parametros.valorVigente(ClaveParametro.RECARGO_DOMINICAL_FESTIVO, dia);
        int pctSalud = parametros.valorVigente(ClaveParametro.PCT_SALUD_TRABAJADOR, dia);
        int pctPension = parametros.valorVigente(ClaveParametro.PCT_PENSION_TRABAJADOR, dia);

        Map<Long, Resumen> resumenes = NovedadesQuincena.resumir(
                novedadService.listarEntre(q.desde(), q.hasta()), q.desde(), q.hasta());

        List<Recibo> recibos = new ArrayList<>();
        for (FilaHoras f : horasService.calcular(q.desde(), q.hasta())) {
            Empleado e = f.empleado();
            if (empleadoId != null && !empleadoId.equals(e.getId())) {
                continue;
            }
            Long salario = e.getSalarioMensual();
            if (salario == null || salario <= 0) {
                throw new RuntimeException("Falta el salario mensual de " + e.getNombre());
            }
            int descontados = resumenes.getOrDefault(e.getId(), Resumen.VACIO).diasDescontados();
            int dias = Math.max(0, DIAS_QUINCENA - descontados);

            // minRN va SIN las HEN: la calculadora paga las HEN aparte
            Entrada entrada = new Entrada(salario, dias, auxilioMensual(salario, salarioMinimo, auxilio),
            		divisor, f.minHED(), f.minHEN(), f.minRN() + f.minHEN(), f.minHDF(), f.minHFN(),
                    pctNocturno, pctHED, pctHEN, pctDominical, pctSalud, pctPension, 0, 0);
            recibos.add(new Recibo(e, dias, entrada, CalculadoraRecibo.calcular(entrada)));
        }
        log.debug("Recibos calculados: {} empleados, {}", recibos.size(), q);
        return recibos;
    }

    /** El auxilio solo aplica a quien gana hasta 2 salarios minimos (igual a 2 si recibe). */
    static long auxilioMensual(long salarioMensual, int salarioMinimo, int auxilio) {
        return salarioMensual > 2L * salarioMinimo ? 0 : auxilio;
    }
}