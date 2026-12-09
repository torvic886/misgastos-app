package com.misgastos.service;

import com.misgastos.model.Novedad;
import com.misgastos.model.TipoNovedad;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/** Días que una novedad le quita a la quincena y el texto de Observaciones. Función pura: sin base de datos. */
public final class NovedadesQuincena {

    /**
     * diasDescontados: días únicos que no se pagan como salario básico. De ellos, los que sí se pagan
     * aparte (DEC-019): incapacidad común, incapacidad laboral y vacaciones. Si un día tiene dos
     * novedades cuenta una sola vez, con la que más paga.
     */
    public record Resumen(int diasDescontados, String observaciones, int diasIncapacidadComun,
            int diasIncapacidadLaboral, int diasVacaciones) {
        public static final Resumen VACIO = new Resumen(0, "");

        public Resumen(int diasDescontados, String observaciones) {
            this(diasDescontados, observaciones, 0, 0, 0);
        }
    }

    /** Si un día tiene dos novedades, gana la que más paga: laboral, común, vacaciones, permiso, falta. */
    private static int prioridad(TipoNovedad t) {
        return switch (t) {
            case INCAPACIDAD_LABORAL -> 5;
            case INCAPACIDAD -> 4;
            case VACACIONES -> 3;
            case PERMISO -> 2;
            case FALTA -> 1;
            default -> 0;
        };
    }

    private static final DateTimeFormatter DIA_MES = DateTimeFormatter.ofPattern("d/M");

    private NovedadesQuincena() {
    }

    /** Las que impiden trabajar descuentan días; cambio de turno y nota no. */
    static boolean descuenta(TipoNovedad tipo) {
        return tipo != null && tipo.impideTrabajar();
    }

    /**
     * Días de cada persona con una novedad que impide trabajar (las que descuentan), dentro del
     * rango. Ese día la novedad prevalece sobre el turno del calendario (DEC-004, opción A).
     */
    public static Map<Long, Set<LocalDate>> diasSinTrabajo(List<Novedad> novedades, LocalDate desde, LocalDate hasta) {
        Map<Long, Set<LocalDate>> dias = new HashMap<>();
        for (Novedad n : novedades) {
            TipoNovedad tipo = TipoNovedad.deNombre(n.getTipo());
            if (tipo == null || !descuenta(tipo) || n.getEmpleado() == null) {
                continue;
            }
            LocalDate ini = n.getFechaDesde().isBefore(desde) ? desde : n.getFechaDesde();
            LocalDate fin = n.getFechaHasta().isAfter(hasta) ? hasta : n.getFechaHasta();
            for (LocalDate d = ini; !d.isAfter(fin); d = d.plusDays(1)) {
                dias.computeIfAbsent(n.getEmpleado().getId(), k -> new TreeSet<>()).add(d);
            }
        }
        return dias;
    }

    public static Map<Long, Resumen> resumir(List<Novedad> novedades, LocalDate desde, LocalDate hasta) {
        Map<Long, Map<LocalDate, TipoNovedad>> diasPorEmpleado = new HashMap<>();
        Map<Long, List<String>> textos = new HashMap<>();
        List<Novedad> ordenadas = novedades.stream().sorted(Comparator.comparing(Novedad::getFechaDesde)).toList();
        for (Novedad n : ordenadas) {
            TipoNovedad tipo = TipoNovedad.deNombre(n.getTipo());
            if (tipo == null || !descuenta(tipo) || n.getEmpleado() == null) {
                continue;
            }
            LocalDate ini = n.getFechaDesde().isBefore(desde) ? desde : n.getFechaDesde();
            LocalDate fin = n.getFechaHasta().isAfter(hasta) ? hasta : n.getFechaHasta();
            if (ini.isAfter(fin)) {
                continue;
            }
            Long id = n.getEmpleado().getId();
            Map<LocalDate, TipoNovedad> dias = diasPorEmpleado.computeIfAbsent(id, k -> new HashMap<>());
            for (LocalDate d = ini; !d.isAfter(fin); d = d.plusDays(1)) {
                dias.merge(d, tipo, (a, b) -> prioridad(b) > prioridad(a) ? b : a);
            }
            long cuenta = ChronoUnit.DAYS.between(ini, fin) + 1;
            textos.computeIfAbsent(id, k -> new ArrayList<>()).add(tipo.getEtiqueta() + " " + cuenta
                    + (cuenta == 1 ? " día (" : " días (") + rango(ini, fin) + ")");
        }
        Map<Long, Resumen> resultado = new HashMap<>();
        diasPorEmpleado.forEach((id, dias) -> resultado.put(id, new Resumen(dias.size(),
                String.join("; ", textos.get(id)), contar(dias, TipoNovedad.INCAPACIDAD),
                contar(dias, TipoNovedad.INCAPACIDAD_LABORAL), contar(dias, TipoNovedad.VACACIONES))));
        return resultado;
    }

    private static int contar(Map<LocalDate, TipoNovedad> dias, TipoNovedad tipo) {
        return (int) dias.values().stream().filter(t -> t == tipo).count();
    }

    static String rango(LocalDate ini, LocalDate fin) {
        if (ini.equals(fin)) {
            return ini.format(DIA_MES);
        }
        if (ini.getMonth() == fin.getMonth() && ini.getYear() == fin.getYear()) {
            return ini.getDayOfMonth() + " al " + fin.format(DIA_MES);
        }
        return ini.format(DIA_MES) + " al " + fin.format(DIA_MES);
    }
}