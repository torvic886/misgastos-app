package com.misgastos.service;

import com.misgastos.model.SeguimientoBi;
import com.misgastos.repository.SeguimientoBiRepository;
import com.misgastos.repository.ZonaRepository;
import com.misgastos.service.MapaCalorService.CeldaMaquina;
import com.misgastos.service.MapaCalorService.CeldaZona;
import com.misgastos.service.MapaCalorService.MapaCalor;
import com.misgastos.service.PlanoService.EstadoPlano;
import com.misgastos.service.PlanoService.MaquinaPlano;
import com.misgastos.service.PlanoService.ZonaPlano;
import com.misgastos.service.TableroBiService.Periodo;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Diagnóstico por reglas con seguimiento (fase 5 de BI, DEC-056, REP-009): máquina baja sostenida, zona
 * baja sostenida y zona sobre su capacidad. Cada recomendación se guarda una vez por equipo o zona y
 * quincena evaluada, y conserva lo que decidió el administrador.
 */
@Service
public class DiagnosticoBiService {

    public static final String MAQUINA_BAJA = "MAQUINA_BAJA";
    public static final String ZONA_BAJA = "ZONA_BAJA";
    public static final String SOBRE_CAPACIDAD = "SOBRE_CAPACIDAD";
    /** Quincenas seguidas que exige una regla sostenida. */
    public static final int QUINCENAS = 3;
    /** Mínimo de máquinas con lecturas por quincena para hablar del 20 % más bajo. */
    public static final int MINIMO_MAQUINAS = 10;
    /** Mínimo de zonas con datos por quincena para comparar contra su mediana. */
    public static final int MINIMO_ZONAS = 3;

    public record Recomendacion(Long id, String regla, String titulo, String texto, LocalDate detectada,
            String periodo, String decision, String nota, String usuario, Long valor, Long valorActual) {
    }

    public record Diagnostico(Periodo ultima, List<String> avisos, List<Recomendacion> recomendaciones) {
    }

    private final MapaCalorService mapaCalorService;
    private final PlanoService planoService;
    private final SeguimientoBiRepository seguimientos;
    private final ZonaRepository zonas;
    private final SesionActual sesion;
    private final AuditoriaService auditoria;

    public DiagnosticoBiService(MapaCalorService mapaCalorService, PlanoService planoService,
            SeguimientoBiRepository seguimientos, ZonaRepository zonas, SesionActual sesion,
            AuditoriaService auditoria) {
        this.mapaCalorService = mapaCalorService;
        this.planoService = planoService;
        this.seguimientos = seguimientos;
        this.zonas = zonas;
        this.sesion = sesion;
        this.auditoria = auditoria;
    }

    /** La quincena terminada que se evalúa: la elegida (un mes = su segunda), o la última terminada. */
    static Periodo quincenaEvaluada(Periodo elegido, LocalDate hoy) {
        Periodo q = elegido.tipo() == TableroBiService.TipoPeriodo.QUINCENA ? elegido
                : Periodo.quincena(elegido.mes(), 2);
        while (!q.hasta().isBefore(hoy)) {
            q = q.anterior();
        }
        return q;
    }

    static String clavePeriodo(Periodo q) {
        return q.mes() + "-" + q.quincena();
    }

    /** Percentil por rango más cercano (p entre 0 y 1) de valores ya ordenados. */
    static BigDecimal percentil(List<BigDecimal> ordenados, double p) {
        int k = (int) Math.ceil(p * ordenados.size()) - 1;
        return ordenados.get(Math.max(0, Math.min(ordenados.size() - 1, k)));
    }

    /**
     * Evalúa las reglas en las tres últimas quincenas terminadas hasta la elegida, guarda las
     * recomendaciones nuevas y devuelve todas las guardadas (pendientes primero).
     */
    @Transactional
    public Diagnostico evaluar(Periodo elegido) {
        LocalDate hoy = LocalDate.now();
        Periodo ultima = quincenaEvaluada(elegido, hoy);
        List<Periodo> tres = List.of(ultima.anterior().anterior(), ultima.anterior(), ultima);
        List<MapaCalor> mapas = tres.stream().map(mapaCalorService::mapa).toList();
        List<String> avisos = new ArrayList<>();
        String clave = clavePeriodo(ultima);
        String quincenas = tres.get(0).etiquetaCorta() + ", " + tres.get(1).etiquetaCorta() + " y "
                + tres.get(2).etiquetaCorta();

        // Regla 1: máquina en el 20 % más bajo por día en las 3 quincenas
        Map<Long, Integer> vecesBaja = new HashMap<>();
        Map<Long, CeldaMaquina> ultimaCelda = new HashMap<>();
        boolean suficientes = true;
        for (MapaCalor m : mapas) {
            List<CeldaMaquina> conDatos = m.maquinas().stream().filter(c -> c.porDia() != null).toList();
            if (conDatos.size() < MINIMO_MAQUINAS) {
                suficientes = false;
                break;
            }
            List<BigDecimal> ordenados = conDatos.stream().map(CeldaMaquina::porDia).sorted().toList();
            BigDecimal corte = percentil(ordenados, 0.2);
            for (CeldaMaquina c : conDatos) {
                if (c.porDia().compareTo(corte) <= 0) {
                    vecesBaja.merge(c.maquinaId(), 1, Integer::sum);
                }
            }
        }
        if (!suficientes) {
            avisos.add("Máquina baja sostenida: alguna de las 3 quincenas tiene menos de " + MINIMO_MAQUINAS
                    + " máquinas con lecturas; no se evalúa.");
        } else {
            mapas.get(2).maquinas().forEach(c -> ultimaCelda.put(c.maquinaId(), c));
            for (Map.Entry<Long, Integer> e : vecesBaja.entrySet()) {
                if (e.getValue() == QUINCENAS) {
                    CeldaMaquina c = ultimaCelda.get(e.getKey());
                    registrar(MAQUINA_BAJA, "MAQ:" + e.getKey(), clave, e.getKey(), null,
                            "La máquina " + c.codigo() + " estuvo en el 20 % más bajo del casino por utilidad por "
                                    + "día en " + quincenas + ". Revisar su estado o trasladarla.",
                            valor(c.porDia()), hoy);
                }
            }
        }

        // Regla 2: zona por debajo de la mediana de zonas en las 3 quincenas
        Map<String, Integer> vecesZona = new HashMap<>();
        boolean zonasSuficientes = true;
        for (MapaCalor m : mapas) {
            List<CeldaZona> conDatos = m.zonas().stream().filter(z -> z.porDia() != null).toList();
            if (conDatos.size() < MINIMO_ZONAS) {
                zonasSuficientes = false;
                break;
            }
            BigDecimal mediana = TableroBiService.mediana(conDatos.stream().map(CeldaZona::porDia).toList());
            for (CeldaZona z : conDatos) {
                if (z.porDia().compareTo(mediana) < 0) {
                    vecesZona.merge(z.codigo(), 1, Integer::sum);
                }
            }
        }
        Map<String, Long> idZona = new HashMap<>();
        zonas.findAll().forEach(z -> idZona.put(z.getCodigo(), z.getId()));
        if (!zonasSuficientes) {
            avisos.add("Zona baja sostenida: alguna de las 3 quincenas tiene menos de " + MINIMO_ZONAS
                    + " zonas con datos; no se evalúa.");
        } else {
            for (Map.Entry<String, Integer> e : vecesZona.entrySet()) {
                if (e.getValue() == QUINCENAS) {
                    CeldaZona z = mapas.get(2).zonas().stream().filter(x -> x.codigo().equals(e.getKey()))
                            .findFirst().orElseThrow();
                    registrar(ZONA_BAJA, "ZONA:" + e.getKey(), clave, null, idZona.get(e.getKey()),
                            z.nombre() + " estuvo por debajo de la mediana de las zonas por día-máquina en "
                                    + quincenas + ". Reorganizar la zona (cambiar máquinas de lugar o de juego).",
                            valor(z.porDia()), hoy);
                }
            }
        }
        if (mapas.stream().anyMatch(MapaCalor::hayEstimado)) {
            avisos.add("Parte de la utilidad de esas quincenas es estimada (antes del plano se supone la primera "
                    + "ubicación).");
        }

        // Regla 3: zona con más máquinas que su capacidad en el plano de hoy
        Map<String, Integer> ocupacion = new HashMap<>();
        EstadoPlano plano = planoService.cargarEn(hoy).orElse(null);
        if (plano != null) {
            String hoyClave = clavePeriodo(Periodo.quincenaDe(hoy));
            for (MaquinaPlano mp : plano.maquinas()) {
                if (!mp.zona().isEmpty()) {
                    ocupacion.merge(mp.zona(), 1, Integer::sum);
                }
            }
            for (ZonaPlano z : plano.zonas()) {
                int n = ocupacion.getOrDefault(z.codigo(), 0);
                if (z.capacidad() != null && n > z.capacidad()) {
                    registrar(SOBRE_CAPACIDAD, "CAP:" + z.codigo(), hoyClave, null, idZona.get(z.codigo()),
                            z.nombre() + " tiene " + n + " máquinas y su capacidad es " + z.capacidad()
                                    + ". Redistribuir las máquinas.",
                            (long) n, hoy);
                }
            }
        }

        // Valor de hoy para el seguimiento
        Map<String, Long> actual = new HashMap<>();
        mapas.get(2).maquinas().forEach(c -> actual.put("MAQ:" + c.maquinaId(), valor(c.porDia())));
        mapas.get(2).zonas().forEach(z -> actual.put("ZONA:" + z.codigo(), valor(z.porDia())));
        ocupacion.forEach((k, v) -> actual.put("CAP:" + k, (long) v));

        List<Recomendacion> lista = seguimientos.findAll().stream()
                .sorted(Comparator.comparing((SeguimientoBi s) -> !SeguimientoBi.PENDIENTE.equals(s.getDecision()))
                        .thenComparing(SeguimientoBi::getDetectadaEn, Comparator.reverseOrder())
                        .thenComparing(SeguimientoBi::getId, Comparator.reverseOrder()))
                .map(s -> new Recomendacion(s.getId(), s.getRegla(), titulo(s.getRegla()), s.getRecomendacion(),
                        s.getDetectadaEn(), s.getPeriodo(), s.getDecision(), s.getNota(), s.getUsuario(),
                        s.getValor(), actual.get(s.getClave())))
                .toList();
        return new Diagnostico(ultima, avisos, lista);
    }

    private void registrar(String regla, String clave, String periodo, Long maquinaId, Long zonaId, String texto,
            Long valor, LocalDate hoy) {
        if (seguimientos.findByReglaAndClaveAndPeriodo(regla, clave, periodo).isPresent()) {
            return;
        }
        SeguimientoBi s = new SeguimientoBi();
        s.setRegla(regla);
        s.setClave(clave);
        s.setPeriodo(periodo);
        s.setMaquinaId(maquinaId);
        s.setZonaId(zonaId);
        s.setDetectadaEn(hoy);
        s.setRecomendacion(texto.length() > 400 ? texto.substring(0, 400) : texto);
        s.setValor(valor);
        seguimientos.save(s);
    }

    /** Guarda lo que decidió el administrador sobre una recomendación. */
    @Transactional
    public void decidir(Long id, String decision, String nota) {
        Set<String> validas = new HashSet<>(List.of(SeguimientoBi.ACEPTADA, SeguimientoBi.DESCARTADA,
                SeguimientoBi.PENDIENTE));
        if (!validas.contains(decision)) {
            throw new IllegalArgumentException("Decisión no válida");
        }
        String texto = nota == null ? "" : nota.trim();
        if (texto.length() > 300) {
            throw new IllegalArgumentException("La nota puede tener hasta 300 letras");
        }
        SeguimientoBi s = seguimientos.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("La recomendación ya no existe"));
        s.setDecision(decision);
        s.setNota(texto.isEmpty() ? null : texto);
        s.setUsuario(sesion == null ? null : sesion.getUsername());
        s.setRevisadaEn(LocalDateTime.now());
        seguimientos.save(s);
        auditoria.registrarCambio("BI_DECISION", titulo(s.getRegla()) + " (" + s.getClave() + "): " + decision);
    }

    static String titulo(String regla) {
        return switch (regla) {
            case MAQUINA_BAJA -> "Máquina baja sostenida";
            case ZONA_BAJA -> "Zona baja sostenida";
            case SOBRE_CAPACIDAD -> "Zona sobre su capacidad";
            default -> regla;
        };
    }

    private static Long valor(BigDecimal v) {
        return v == null ? null : v.longValue();
    }
}
