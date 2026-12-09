package com.misgastos.service;

import com.misgastos.model.ComprobanteNomina;
import com.misgastos.model.Empleado;
import com.misgastos.service.HorasQuincenaService.Quincena;
import com.misgastos.service.ReciboService.Recibo;
import com.misgastos.service.diseno.Diseno;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.text.Normalizer;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

/**
 * Datos de los recibos que se exportan a PDF: junta el calculo de ReciboService con el comprobante
 * (consecutivo) de cada empleado y quincena. No guarda montos: el recibo se calcula al consultar.
 */
@Service
@Transactional
public class ReciboExportacionService {

    private static final Logger log = LoggerFactory.getLogger(ReciboExportacionService.class);

    /** Maximo de meses que abarca un rango (protege contra rangos por error). */
    private static final int MAX_MESES = 12;

    /** Una quincena: quincena 1 = del 1 al 15, quincena 2 = del 16 al fin de mes. */
    public record Periodo(YearMonth mes, int quincena) {

        public Quincena fechas() {
            return HorasQuincenaService.quincena(mes, quincena);
        }

        /** Texto para mostrar, por ejemplo "1 al 15 de Diciembre 2026". */
        public String etiqueta() {
            Quincena q = fechas();
            return q.desde().getDayOfMonth() + " al " + q.hasta().getDayOfMonth() + " de "
                    + Diseno.nombreMes(mes.getMonthValue()) + " " + mes.getYear();
        }
    }

    /** Un recibo listo para el PDF: el calculo, su periodo y su comprobante con numero. */
    public record ReciboExportable(Recibo recibo, Periodo periodo, ComprobanteNomina comprobante) {

        /** Nombre completo como en la nomina en papel; si no esta cargado, el nombre corto. */
        public String nombreEmpleado() {
            Empleado e = recibo.empleado();
            return vacio(e.getNombreCompleto()) ? e.getNombre() : e.getNombreCompleto().trim();
        }

        public String cedula() {
            String c = recibo.empleado().getCedula();
            return vacio(c) ? "" : c.trim();
        }

        public String cargo() {
            String c = recibo.empleado().getCargo();
            return vacio(c) ? "" : c.trim();
        }

        /** Sin cuenta bancaria se paga en efectivo; con cuenta, por transferencia. */
        public String medioPago() {
            return vacio(recibo.empleado().getCuentaBancaria()) ? "Efectivo" : "Transferencia bancaria";
        }

        /** Por ejemplo Recibo_2026-12_Q1_Cristian_Angarita.pdf (sin tildes ni caracteres raros). */
        public String nombreArchivo() {
            String limpio = Normalizer.normalize(recibo.empleado().getNombre(), Normalizer.Form.NFD)
                    .replaceAll("\\p{M}", "").replaceAll("[^A-Za-z0-9]+", "_").replaceAll("^_+|_+$", "");
            return "Recibo_" + periodo.mes() + "_Q" + periodo.quincena() + "_" + limpio + ".pdf";
        }

        private static boolean vacio(String texto) {
            return texto == null || texto.isBlank();
        }
    }

    private final ReciboService reciboService;
    private final ComprobanteNominaService comprobanteService;

    public ReciboExportacionService(ReciboService reciboService, ComprobanteNominaService comprobanteService) {
        this.reciboService = reciboService;
        this.comprobanteService = comprobanteService;
    }

    /**
     * Todas las quincenas que toca el rango (ambos extremos incluidos). Una quincena, un mes completo y
     * un rango libre se piden igual: con sus fechas de inicio y fin. No lee la base ni guarda nada.
     */
    @Transactional(readOnly = true)
    public List<Periodo> periodos(LocalDate desde, LocalDate hasta) {
        if (desde == null || hasta == null) {
            throw new RuntimeException("Indique las fechas del periodo");
        }
        if (hasta.isBefore(desde)) {
            throw new RuntimeException("La fecha final no puede ser anterior a la inicial");
        }
        YearMonth primero = YearMonth.from(desde);
        YearMonth ultimo = YearMonth.from(hasta);
        if (primero.until(ultimo, ChronoUnit.MONTHS) >= MAX_MESES) {
            throw new RuntimeException("El rango es demasiado grande: el maximo es de 12 meses");
        }
        List<Periodo> lista = new ArrayList<>();
        for (YearMonth mes = primero; !mes.isAfter(ultimo); mes = mes.plusMonths(1)) {
            for (int numero = 1; numero <= 2; numero++) {
                Quincena q = HorasQuincenaService.quincena(mes, numero);
                if (!q.desde().isAfter(hasta) && !q.hasta().isBefore(desde)) {
                    lista.add(new Periodo(mes, numero));
                }
            }
        }
        log.debug("Rango {} a {}: {} quincenas", desde, hasta, lista.size());
        return lista;
    }

    /**
     * Calcula los recibos de esas quincenas (de todos los empleados o de uno) y les asigna su comprobante.
     * Primero se calcula todo, y solo despues se crean comprobantes: si falta un salario o un parametro,
     * no se crea ningun consecutivo.
     */
    public List<ReciboExportable> prepararRecibos(List<Periodo> periodos, Long empleadoId) {
        if (periodos == null || periodos.isEmpty()) {
            throw new RuntimeException("Indique el periodo de los recibos");
        }

        List<Recibo> calculados = new ArrayList<>();
        List<Periodo> deCadaRecibo = new ArrayList<>();
        for (Periodo p : periodos) {
            for (Recibo r : reciboService.calcular(p.mes(), p.quincena(), empleadoId)) {
                calculados.add(r);
                deCadaRecibo.add(p);
            }
        }
        if (calculados.isEmpty()) {
            throw new RuntimeException("No hay recibos para el periodo y el empleado elegidos");
        }

        List<ReciboExportable> resultado = new ArrayList<>();
        for (int i = 0; i < calculados.size(); i++) {
            Periodo p = deCadaRecibo.get(i);
            Recibo r = calculados.get(i);
            ComprobanteNomina c = comprobanteService.obtenerOCrear(r.empleado(), p.mes(), p.quincena());
            resultado.add(new ReciboExportable(r, p, c));
        }
        log.info("Recibos preparados para exportar: {}", resultado.size());
        return resultado;
    }
}