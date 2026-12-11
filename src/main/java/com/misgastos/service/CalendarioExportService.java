package com.misgastos.service;

import com.misgastos.model.Programacion;
import com.misgastos.model.Turno;
import com.misgastos.service.ProgramacionService.DiaProgramado;
import com.misgastos.service.diseno.CalendarioPdf;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.File;
import java.io.IOException;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import com.misgastos.util.Formatos;

/**
 * Arma el calendario del mes para el PDF (lo mismo que muestra la pantalla) y lo guarda.
 * Solo lee: no cambia ningún dato.
 */
@Slf4j
@Service
@Transactional(readOnly = true)
public class CalendarioExportService {

    private static final String ETIQUETA_MEDIO = "½";
    private static final Locale ES = new Locale("es", "CO");
    private static final DateTimeFormatter HORA = Formatos.HORA;

    private final ProgramacionService programacionService;
    private final TurnoService turnoService;
    private final EmpleadoService empleadoService;

    public CalendarioExportService(ProgramacionService programacionService, TurnoService turnoService,
            EmpleadoService empleadoService) {
        this.programacionService = programacionService;
        this.turnoService = turnoService;
        this.empleadoService = empleadoService;
    }

    /** Guarda el PDF del mes. Devuelve false (sin crear el archivo) si el mes no tiene nada guardado. */
    public boolean exportarPdf(YearMonth mes, File archivo) throws IOException {
        CalendarioPdf.Calendario cal = armar(mes);
        if (cal.vacio()) {
            log.info("Calendario PDF: el mes no tiene turnos guardados");
            return false;
        }
        CalendarioPdf.generar(cal, archivo);
        log.info("Calendario exportado a PDF");
        return true;
    }

    /** Los datos del mes tal como los muestra el calendario. */
    public CalendarioPdf.Calendario armar(YearMonth mes) {
        LocalDate primero = mes.atDay(1);
        LocalDate ultimo = mes.atEndOfMonth();
        List<Turno> turnos = turnoService.listarTodos();
        boolean hayRecaudo = turnos.stream().anyMatch(t -> t.isActivo() && t.isRefuerzoRecaudo());

        List<CalendarioPdf.Dia> dias = new ArrayList<>();
        long medios = 0;
        for (DiaProgramado d : programacionService.leerRango(primero, ultimo)) {
            // Turnos completos en su orden y el medio turno al final
            Map<Long, List<Programacion>> porTurno = new LinkedHashMap<>();
            d.trabajan().stream()
                    .sorted(Comparator.comparing((Programacion p) -> esMedio(p.getTurno())))
                    .forEach(p -> porTurno.computeIfAbsent(p.getTurno().getId(), k -> new ArrayList<>()).add(p));
            List<CalendarioPdf.Franja> franjas = new ArrayList<>();
            for (List<Programacion> grupo : porTurno.values()) {
                Turno t = grupo.get(0).getTurno();
                if (esMedio(t)) {
                    medios += grupo.size();
                }
                franjas.add(new CalendarioPdf.Franja(etiqueta(t), grupo.stream()
                        .map(p -> new CalendarioPdf.Persona(primerNombre(p.getEmpleado().getNombre()),
                                p.getEmpleado().isEsEncargada()))
                        .toList()));
            }
            List<String> descansan = d.descansan().stream().map(e -> primerNombre(e.getNombre())).toList();
            dias.add(new CalendarioPdf.Dia(d.fecha(), d.esDomingoOFestivo(), d.nombreFestivo(),
                    hayRecaudo && ProgramacionService.esDiaRecaudo(d.fecha()), franjas, descansan));
        }

        LocalDate hoy = LocalDate.now();
        long vigentes = empleadoService.listarTodos().stream().filter(e -> e.vigenteEn(hoy)).count();
        long completos = turnos.stream().filter(t -> t.isActivo() && !esMedio(t)).count();
        List<CalendarioPdf.Dato> resumen = List.of(
                new CalendarioPdf.Dato("Empleados", String.valueOf(vigentes)),
                new CalendarioPdf.Dato("Turnos por día", String.valueOf(completos)),
                new CalendarioPdf.Dato("Medios turnos al mes", String.valueOf(medios)));

        List<CalendarioPdf.TurnoLeyenda> leyenda = turnos.stream()
                .filter(Turno::isActivo)
                .sorted(Comparator.comparing(this::esMedio).thenComparingInt(Turno::getOrden))
                .map(t -> new CalendarioPdf.TurnoLeyenda(etiqueta(t), t.getNombre(),
                        hora(t.getHoraInicio()) + " – " + hora(t.getHoraFin())))
                .toList();

        return new CalendarioPdf.Calendario(mes, dias, resumen, leyenda, hayRecaudo);
    }

    private boolean esMedio(Turno t) {
        return ETIQUETA_MEDIO.equals(t.getEtiqueta());
    }

    /** "T1", "T2"... y "½" para el medio turno. */
    private String etiqueta(Turno t) {
        return esMedio(t) ? ETIQUETA_MEDIO : "T" + t.getEtiqueta();
    }

    private static String hora(LocalTime h) {
        return h == null ? "" : h.format(HORA);
    }

    /** Solo el primer nombre con la primera letra en mayúscula, como en la pantalla. */
    static String primerNombre(String nombre) {
        String limpio = nombre == null ? "" : nombre.trim();
        if (limpio.isEmpty()) {
            return "?";
        }
        String primero = limpio.split("\\s+")[0];
        return primero.substring(0, 1).toUpperCase(ES) + primero.substring(1).toLowerCase(ES);
    }
}
