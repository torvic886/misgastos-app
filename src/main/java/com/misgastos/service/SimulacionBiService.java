package com.misgastos.service;

import com.misgastos.model.EscenarioBi;
import com.misgastos.repository.EscenarioBiRepository;
import com.misgastos.service.MapaCalorService.CeldaMaquina;
import com.misgastos.service.MapaCalorService.CeldaZona;
import com.misgastos.service.MapaCalorService.MapaCalor;
import com.misgastos.service.PlanoService.EstadoPlano;
import com.misgastos.service.PlanoService.MaquinaPlano;
import com.misgastos.service.PlanoService.ZonaPlano;
import com.misgastos.service.TableroBiService.Periodo;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Simulación de traslados (fase 5 de BI, DEC-056, REP-009). Nada de lo simulado cambia el plano oficial:
 * este servicio solo lee el plano y el mapa de calor, y guarda escenarios en su propia tabla. Estimación:
 * utilidad por día de la máquina en el periodo base × (zona nueva / zona vieja por día-máquina), con el
 * ajuste limitado a ±50 %.
 */
@Service
public class SimulacionBiService {

    public static final BigDecimal FACTOR_MINIMO = new BigDecimal("0.5");
    public static final BigDecimal FACTOR_MAXIMO = new BigDecimal("1.5");
    /** Días de una quincena para expresar el cambio por quincena. */
    public static final int DIAS_QUINCENA = 15;

    public record Movimiento(Long maquinaId, double x, double y) {
    }

    /** estimado null = no se puede estimar (la nota dice por qué). */
    public record FilaSimulacion(Long maquinaId, long codigo, String zonaAntes, String zonaDespues,
            BigDecimal porDiaActual, BigDecimal porDiaEstimado, BigDecimal factor, String nota) {
    }

    public record ResultadoSimulacion(Periodo base, List<FilaSimulacion> filas, BigDecimal cambioPorDia,
            BigDecimal cambioQuincena, List<String> zonasSobreCapacidad, List<String> avisos) {
    }

    public record ResumenEscenario(Long id, String nombre, LocalDateTime creadoEn, String creadoPor, int maquinas) {
    }

    private final MapaCalorService mapaCalorService;
    private final PlanoService planoService;
    private final EscenarioBiRepository escenarios;
    private final SesionActual sesion;

    public SimulacionBiService(MapaCalorService mapaCalorService, PlanoService planoService,
            EscenarioBiRepository escenarios, SesionActual sesion) {
        this.mapaCalorService = mapaCalorService;
        this.planoService = planoService;
        this.escenarios = escenarios;
        this.sesion = sesion;
    }

    @Transactional(readOnly = true)
    public ResultadoSimulacion simular(Periodo base, List<Movimiento> movimientos) {
        EstadoPlano plano = planoService.cargarEn(LocalDate.now())
                .orElseThrow(() -> new IllegalStateException("Todavía no hay plano del casino"));
        MapaCalor mapa = mapaCalorService.mapa(base);
        Map<String, BigDecimal> porDiaZona = new HashMap<>();
        for (CeldaZona z : mapa.zonas()) {
            if (z.porDia() != null) {
                porDiaZona.put(z.codigo(), z.porDia());
            }
        }
        Map<Long, CeldaMaquina> celdas = new HashMap<>();
        mapa.maquinas().forEach(c -> celdas.put(c.maquinaId(), c));
        Map<Long, MaquinaPlano> enPlano = new HashMap<>();
        plano.maquinas().forEach(m -> enPlano.put(m.maquinaId(), m));
        Map<Long, Movimiento> porMaquina = new HashMap<>();
        movimientos.forEach(m -> porMaquina.put(m.maquinaId(), m));

        List<FilaSimulacion> filas = new ArrayList<>();
        BigDecimal cambio = BigDecimal.ZERO;
        for (Movimiento mov : movimientos) {
            MaquinaPlano mp = enPlano.get(mov.maquinaId());
            if (mp == null) {
                continue;
            }
            String antes = mp.zona();
            String despues = zonaDe(plano.zonas(), mov.x(), mov.y());
            CeldaMaquina c = celdas.get(mov.maquinaId());
            BigDecimal actual = c == null ? null : c.porDia();
            if (PlanoService.enAreaRestringida(plano.elementos(), mov.x(), mov.y())) {
                filas.add(new FilaSimulacion(mp.maquinaId(), mp.codigo(), antes, despues, actual, null, null,
                        "Área «NO TOCAR»: ahí no se ponen máquinas"));
                continue;
            }
            if (antes.equals(despues)) {
                filas.add(new FilaSimulacion(mp.maquinaId(), mp.codigo(), antes, despues, actual, actual,
                        BigDecimal.ONE, "Misma zona: sin cambio estimado"));
                continue;
            }
            if (actual == null) {
                filas.add(new FilaSimulacion(mp.maquinaId(), mp.codigo(), antes, despues, null, null, null,
                        "Sin lecturas en el periodo base"));
                continue;
            }
            BigDecimal zA = porDiaZona.get(antes);
            BigDecimal zD = porDiaZona.get(despues);
            if (antes.isEmpty() || despues.isEmpty() || zA == null || zD == null || zA.signum() <= 0) {
                filas.add(new FilaSimulacion(mp.maquinaId(), mp.codigo(), antes, despues, actual, null, null,
                        "Alguna de las dos zonas no tiene datos para comparar"));
                continue;
            }
            BigDecimal crudo = zD.divide(zA, 4, RoundingMode.HALF_UP);
            BigDecimal factor = crudo.max(FACTOR_MINIMO).min(FACTOR_MAXIMO);
            BigDecimal estimado = actual.multiply(factor).setScale(0, RoundingMode.HALF_UP);
            cambio = cambio.add(estimado.subtract(actual));
            filas.add(new FilaSimulacion(mp.maquinaId(), mp.codigo(), antes, despues, actual, estimado, factor,
                    crudo.compareTo(factor) != 0 ? "Ajuste limitado a ±50 %" : ""));
        }

        // Ocupación de las zonas con las máquinas movidas
        Map<String, Integer> ocupacion = new HashMap<>();
        for (MaquinaPlano mp : plano.maquinas()) {
            if (mp.puestoRuleta()) {
                continue; // los puestos de la ruleta no ocupan capacidad de la zona (DEC-066)
            }
            Movimiento mov = porMaquina.get(mp.maquinaId());
            String zona = mov == null ? mp.zona() : zonaDe(plano.zonas(), mov.x(), mov.y());
            if (!zona.isEmpty()) {
                ocupacion.merge(zona, 1, Integer::sum);
            }
        }
        List<String> sobre = new ArrayList<>();
        for (ZonaPlano z : plano.zonas()) {
            int n = ocupacion.getOrDefault(z.codigo(), 0);
            if (z.capacidad() != null && n > z.capacidad()) {
                sobre.add(z.nombre() + ": " + n + " máquinas, capacidad " + z.capacidad());
            }
        }
        List<String> avisos = new ArrayList<>();
        avisos.add("Es una estimación con supuestos, no una predicción: supone que la máquina rinde lo que rindió, "
                + "ajustado por la diferencia entre las zonas en " + base.etiqueta() + ".");
        if (mapa.hayEstimado()) {
            avisos.add("Parte de la utilidad del periodo base es estimada (antes del plano se supone la primera "
                    + "ubicación).");
        }
        return new ResultadoSimulacion(base, filas, cambio, cambio.multiply(BigDecimal.valueOf(DIAS_QUINCENA)),
                sobre, avisos);
    }

    static String zonaDe(List<ZonaPlano> zs, double x, double y) {
        return zs.stream().sorted(Comparator.comparing(ZonaPlano::codigo))
                .filter(z -> GeometriaPlano.contiene(z.vertices(), x, y)).map(ZonaPlano::codigo).findFirst()
                .orElse("");
    }

    // ==================== ESCENARIOS ====================

    @Transactional
    public ResumenEscenario guardar(String nombre, Long planoVersionId, List<Movimiento> movimientos) {
        String n = nombre == null ? "" : nombre.trim();
        if (n.isEmpty() || n.length() > 100) {
            throw new IllegalArgumentException("Escriba un nombre para el escenario (hasta 100 letras)");
        }
        if (movimientos.isEmpty()) {
            throw new IllegalArgumentException("El escenario no tiene máquinas movidas");
        }
        String cambios = aTexto(movimientos);
        if (cambios.length() > 4000) {
            throw new IllegalArgumentException("El escenario tiene demasiados cambios");
        }
        EscenarioBi e = new EscenarioBi();
        e.setNombre(n);
        e.setPlanoVersionId(planoVersionId);
        e.setCambios(cambios);
        e.setCreadoPor(sesion == null ? null : sesion.getUsername());
        e = escenarios.save(e);
        return resumen(e);
    }

    @Transactional(readOnly = true)
    public List<ResumenEscenario> listar() {
        return escenarios.findAllByOrderByCreadoEnDesc().stream().map(SimulacionBiService::resumen).toList();
    }

    @Transactional(readOnly = true)
    public List<Movimiento> abrir(Long id) {
        return escenarios.findById(id).map(e -> desdeTexto(e.getCambios()))
                .orElseThrow(() -> new IllegalArgumentException("El escenario ya no existe"));
    }

    @Transactional
    public void eliminar(Long id) {
        escenarios.deleteById(id);
    }

    private static ResumenEscenario resumen(EscenarioBi e) {
        return new ResumenEscenario(e.getId(), e.getNombre(), e.getCreadoEn(), e.getCreadoPor(),
                desdeTexto(e.getCambios()).size());
    }

    static String aTexto(List<Movimiento> movimientos) {
        StringBuilder sb = new StringBuilder();
        for (Movimiento m : movimientos) {
            if (sb.length() > 0) {
                sb.append(';');
            }
            sb.append(m.maquinaId()).append(',').append(String.format(Locale.ROOT, "%.1f", m.x())).append(',')
                    .append(String.format(Locale.ROOT, "%.1f", m.y()));
        }
        return sb.toString();
    }

    static List<Movimiento> desdeTexto(String texto) {
        List<Movimiento> r = new ArrayList<>();
        if (texto == null || texto.isBlank()) {
            return r;
        }
        for (String parte : texto.split(";")) {
            String[] v = parte.split(",");
            r.add(new Movimiento(Long.parseLong(v[0].trim()), Double.parseDouble(v[1].trim()),
                    Double.parseDouble(v[2].trim())));
        }
        return r;
    }
}
