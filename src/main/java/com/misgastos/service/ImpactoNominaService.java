package com.misgastos.service;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.SortedSet;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * Valor de los recibos antes y después de un cambio de turnos u horas en una quincena que ya
 * terminó (DEC-017). El "después" se obtiene con un ensayo: el cambio se aplica dentro de una
 * transacción que siempre se deshace, así que nada queda guardado. No cambia el cálculo del recibo.
 */
@Service
public class ImpactoNominaService {

    private static final Logger log = LoggerFactory.getLogger(ImpactoNominaService.class);

    /** Neto a pagar de una persona en una quincena, antes y después del cambio. */
    public record Diferencia(LocalDate finQuincena, String nombre, long antes, long despues) {
        public long diferencia() {
            return despues - antes;
        }
    }

    /**
     * Resultado del ensayo. {@code quincenas}: último día de cada quincena terminada tocada.
     * {@code diferencias}: solo quien cambia de valor. {@code error}: si no se pudo calcular.
     */
    public record Impacto(List<LocalDate> quincenas, List<Diferencia> diferencias, String error) {

        /** Texto para la ventana de aviso, una quincena por bloque. */
        public String texto() {
            if (error != null) {
                return "No se pudo calcular el valor de los recibos: " + error;
            }
            StringBuilder sb = new StringBuilder();
            for (LocalDate fin : quincenas) {
                if (sb.length() > 0) {
                    sb.append("\n");
                }
                sb.append(ProgramacionService.nombreQuincena(fin)).append(":");
                List<Diferencia> deEsta = deQuincena(fin);
                if (deEsta.isEmpty()) {
                    sb.append("\n   El valor de los recibos no cambia.");
                }
                for (Diferencia d : deEsta) {
                    sb.append("\n   ").append(linea(d));
                }
            }
            return sb.toString();
        }

        /** Una sola línea para el Registro de cambios. */
        public String resumen() {
            if (error != null) {
                return "Valor no calculado: " + error;
            }
            List<String> partes = new ArrayList<>();
            for (LocalDate fin : quincenas) {
                List<Diferencia> deEsta = deQuincena(fin);
                List<String> personas = new ArrayList<>();
                for (Diferencia d : deEsta) {
                    personas.add(linea(d));
                }
                partes.add(ProgramacionService.nombreQuincena(fin) + ": "
                        + (personas.isEmpty() ? "valor sin cambio" : String.join("; ", personas)));
            }
            return String.join(" | ", partes);
        }

        private List<Diferencia> deQuincena(LocalDate fin) {
            return diferencias.stream().filter(d -> d.finQuincena().equals(fin)).toList();
        }
    }

    private final ReciboService reciboService;
    private final AuditoriaService auditoriaService;
    private final UsuarioService usuarioService;
    private final TransactionTemplate ensayo;
    /** Copia antes de guardar (DEC-022); opcional para que las pruebas no la necesiten. */
    private CopiaAntesDeCambioService copiaAntesDeCambio;

    @Autowired(required = false)
    void setCopiaAntesDeCambio(CopiaAntesDeCambioService copiaAntesDeCambio) {
        this.copiaAntesDeCambio = copiaAntesDeCambio;
    }

    /**
     * Copia de seguridad de la base antes de guardar en una quincena terminada (DEC-022).
     * Devuelve el nombre del archivo, o null si no hay servicio de copias. Lanza el error si falla.
     */
    public String copiarAntesDeGuardar() throws Exception {
        if (copiaAntesDeCambio == null) {
            return null;
        }
        return copiaAntesDeCambio.crear().getFileName().toString();
    }

    @PersistenceContext
    private EntityManager entityManager;

    public ImpactoNominaService(ReciboService reciboService, AuditoriaService auditoriaService,
            UsuarioService usuarioService, PlatformTransactionManager transactionManager) {
        this.reciboService = reciboService;
        this.auditoriaService = auditoriaService;
        this.usuarioService = usuarioService;
        this.ensayo = new TransactionTemplate(transactionManager);
    }

    /**
     * Calcula el neto de cada persona en las quincenas terminadas que tocan esas fechas, aplica
     * {@code cambio} en un ensayo, vuelve a calcular y deshace todo. Devuelve null si ninguna fecha
     * cae en una quincena terminada. Si el cálculo o el cambio fallan, devuelve el error en el
     * Impacto (el guardado real mostrará su propio mensaje).
     */
    public Impacto simular(Collection<LocalDate> fechas, LocalDate hoy, Runnable cambio) {
        SortedSet<LocalDate> fines = ProgramacionService.finesQuincenasCerradas(fechas, hoy);
        if (fines.isEmpty()) {
            return null;
        }
        List<LocalDate> quincenas = List.copyOf(fines);
        try {
            return ensayo.execute(status -> {
                status.setRollbackOnly(); // ensayo: nunca se guarda
                Map<LocalDate, Map<Long, Neto>> antes = netos(quincenas);
                cambio.run();
                entityManager.flush();
                entityManager.clear();
                Map<LocalDate, Map<Long, Neto>> despues = netos(quincenas);
                return new Impacto(quincenas, comparar(quincenas, antes, despues), null);
            });
        } catch (RuntimeException e) {
            log.warn("No se pudo calcular el valor de la nómina antes de guardar: {}", e.getMessage());
            return new Impacto(quincenas, List.of(), e.getMessage() == null ? "error inesperado" : e.getMessage());
        }
    }

    /** true si quien tiene la sesión abierta puede guardar en quincenas terminadas (DEC-018). */
    public boolean puedeGuardar() {
        return usuarioService.puedeModificarQuincenasTerminadas();
    }

    /** Anota que alguien sin permiso intentó guardar en una quincena terminada y no se guardó. */
    public void registrarBloqueo(Impacto impacto, String origen) {
        if (impacto == null) {
            return;
        }
        auditoriaService.registrarCambio("QUINCENA_TERMINADA_SIN_PERMISO",
                "No se guardó (" + origen + "): sin permiso para modificar quincenas terminadas. " + impacto.resumen());
    }

    /** Anota en el Registro de cambios que se guardó un cambio en una quincena terminada y su valor. */
    public void registrar(Impacto impacto, String origen) {
        registrar(impacto, origen, null);
    }

    /**
     * Igual, y dice qué copia previa quedó (DEC-022). {@code copia}: nombre del archivo, o un texto
     * que empieza por «sin copia» si no se pudo hacer; null si no aplica.
     */
    public void registrar(Impacto impacto, String origen, String copia) {
        if (impacto == null) {
            return;
        }
        String detalle = "Cambio en quincena terminada (" + origen + "), guardado tras el aviso. " + impacto.resumen();
        if (copia != null) {
            detalle += copia.startsWith("sin copia") ? " (" + copia + ")" : " Copia previa: " + copia;
        }
        auditoriaService.registrarCambio("VALOR_NOMINA_CAMBIADO", detalle);
    }

    record Neto(String nombre, long valor) {
    }

    private Map<LocalDate, Map<Long, Neto>> netos(List<LocalDate> quincenas) {
        Map<LocalDate, Map<Long, Neto>> porQuincena = new LinkedHashMap<>();
        for (LocalDate fin : quincenas) {
            Map<Long, Neto> netos = new LinkedHashMap<>();
            for (ReciboService.Recibo r : reciboService.calcular(YearMonth.from(fin), fin.getDayOfMonth() == 15 ? 1 : 2)) {
                netos.put(r.empleado().getId(), new Neto(r.empleado().getNombre(), r.resultado().neto()));
            }
            porQuincena.put(fin, netos);
        }
        return porQuincena;
    }

    /** Solo quien cambia de valor; quien aparece o desaparece cuenta como 0 del otro lado. */
    static List<Diferencia> comparar(List<LocalDate> quincenas, Map<LocalDate, Map<Long, Neto>> antes,
            Map<LocalDate, Map<Long, Neto>> despues) {
        List<Diferencia> lista = new ArrayList<>();
        for (LocalDate fin : quincenas) {
            Map<Long, Neto> a = antes.getOrDefault(fin, Map.of());
            Map<Long, Neto> d = despues.getOrDefault(fin, Map.of());
            Map<Long, String> personas = new LinkedHashMap<>();
            a.forEach((id, n) -> personas.put(id, n.nombre()));
            d.forEach((id, n) -> personas.putIfAbsent(id, n.nombre()));
            for (Map.Entry<Long, String> p : personas.entrySet()) {
                long va = a.containsKey(p.getKey()) ? a.get(p.getKey()).valor() : 0;
                long vd = d.containsKey(p.getKey()) ? d.get(p.getKey()).valor() : 0;
                if (va != vd) {
                    lista.add(new Diferencia(fin, p.getValue(), va, vd));
                }
            }
        }
        return lista;
    }

    /** "Iván: 612.000 → 580.000 (−32.000)" */
    static String linea(Diferencia d) {
        long dif = d.diferencia();
        return d.nombre() + ": " + pesos(d.antes()) + " → " + pesos(d.despues()) + " ("
                + (dif > 0 ? "+" : "−") + pesos(Math.abs(dif)) + ")";
    }

    private static String pesos(long valor) {
        NumberFormat f = NumberFormat.getIntegerInstance(new Locale("es", "CO"));
        f.setGroupingUsed(true);
        return f.format(valor);
    }
}
