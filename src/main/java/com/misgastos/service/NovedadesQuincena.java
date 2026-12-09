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

    public record Resumen(int diasDescontados, String observaciones) {
        public static final Resumen VACIO = new Resumen(0, "");
    }

    private static final DateTimeFormatter DIA_MES = DateTimeFormatter.ofPattern("d/M");

    private NovedadesQuincena() {
    }

    /** Las que impiden trabajar descuentan días; cambio de turno y nota no. */
    static boolean descuenta(TipoNovedad tipo) {
        return tipo == TipoNovedad.INCAPACIDAD || tipo == TipoNovedad.VACACIONES || tipo == TipoNovedad.PERMISO
                || tipo == TipoNovedad.FALTA;
    }

    public static Map<Long, Resumen> resumir(List<Novedad> novedades, LocalDate desde, LocalDate hasta) {
        Map<Long, Set<LocalDate>> diasPorEmpleado = new HashMap<>();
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
            Set<LocalDate> dias = diasPorEmpleado.computeIfAbsent(id, k -> new TreeSet<>());
            for (LocalDate d = ini; !d.isAfter(fin); d = d.plusDays(1)) {
                dias.add(d);
            }
            long cuenta = ChronoUnit.DAYS.between(ini, fin) + 1;
            textos.computeIfAbsent(id, k -> new ArrayList<>()).add(tipo.getEtiqueta() + " " + cuenta
                    + (cuenta == 1 ? " día (" : " días (") + rango(ini, fin) + ")");
        }
        Map<Long, Resumen> resultado = new HashMap<>();
        diasPorEmpleado.forEach((id, dias) -> resultado.put(id,
                new Resumen(dias.size(), String.join("; ", textos.get(id)))));
        return resultado;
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