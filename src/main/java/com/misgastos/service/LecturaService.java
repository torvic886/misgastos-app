package com.misgastos.service;

import com.misgastos.model.Ventana;
import com.misgastos.model.FilaContador;
import com.misgastos.model.Lectura;
import com.misgastos.model.Maquina;
import com.misgastos.repository.LecturaRepository;
import com.misgastos.repository.MaquinaRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@Transactional
public class LecturaService {

	private static final Logger log = LoggerFactory.getLogger(LecturaService.class);

	@Autowired
	private LecturaRepository lecturaRepository;

	@Autowired
	private MaquinaRepository maquinaRepository;

	@Autowired
	private AuditoriaService auditoriaService;

	// ==================== REGISTRAR ====================

	/** Periodo que le toca a la próxima lectura de la máquina (1, 2 o 3). */
	public int siguientePeriodo(Long maquinaId) {
		Lectura ultima = ultimaValida(maquinaId);
		return ultima == null ? 1 : ultima.getPeriodo() % 3 + 1;
	}

	/**
	 * true si algún contador es menor que el de la última lectura válida (posible
	 * reinicio).
	 */
	public boolean contadorMenor(Long maquinaId, long in, long out, long prem) {
		Lectura ant = ultimaValida(maquinaId);
		return ant != null && (in < ant.getContadorIn() || out < ant.getContadorOut() || prem < ant.getContadorPrem());
	}

	@RequierePermiso(Ventana.CONTADORES)
	public Lectura registrar(Long maquinaId, LocalDate fecha, Long in, Long out, Long prem, boolean reinicio,
			Integer periodoInicial) {
		return registrar(maquinaId, fecha, in, out, prem, reinicio, periodoInicial, false);
	}

	@RequierePermiso(Ventana.CONTADORES)
	public Lectura registrar(Long maquinaId, LocalDate fecha, Long in, Long out, Long prem, boolean reinicio,
			Integer periodoInicial, boolean intermedia) {
		Maquina m = maquinaRepository.findById(maquinaId)
				.orElseThrow(() -> new RuntimeException("Máquina no encontrada"));
		if (!m.isActiva()) {
			throw new RuntimeException("La máquina " + m.getCodigo() + " está de baja");
		}
		validar(fecha, in, out, prem);

		Lectura ant = ultimaValida(maquinaId);
		if (ant != null && fecha.isBefore(ant.getFecha())) {
			throw new RuntimeException("La fecha no puede ser anterior a la última lectura (" + ant.getFecha() + ")");
		}
		if (ant != null && !reinicio && contadorMenor(maquinaId, in, out, prem)) {
			throw new RuntimeException("Un contador es menor que el de la lectura anterior. "
					+ "Si la máquina se reinició, registra un reinicio.");
		}

		if (ant != null && !reinicio && !intermedia && fecha.equals(ant.getFecha()) && in.equals(ant.getContadorIn())
				&& out.equals(ant.getContadorOut()) && prem.equals(ant.getContadorPrem())) {
			throw new RuntimeException("Esta lectura es igual a la anterior (misma fecha y contadores). "
					+ "Si es un daño o un reinicio, márcalo como tal.");
		}

		int periodo = ant != null ? (intermedia ? ant.getPeriodo() : ant.getPeriodo() % 3 + 1)
				: (periodoInicial != null ? periodoInicial : 1);
		if (periodo < 1 || periodo > 3) {
			throw new RuntimeException("El periodo debe ser 1, 2 o 3");
		}

		Lectura l = nueva(m, fecha, in, out, prem);
		l.setPeriodo(periodo);
		// La primera lectura es normal: se compara contra la base de la máquina
		l.setTipo(ant != null && reinicio ? Lectura.REINICIO : Lectura.NORMAL);
		lecturaRepository.save(l);

		// Al cerrar el periodo 3 comienza un ciclo nuevo: el periodo 1 copia los
		// contadores del 3
		if (l.getPeriodo() == 3 && !intermedia) {
			Lectura copia = nueva(m, fecha, in, out, prem);
			copia.setPeriodo(1);
			copia.setTipo(Lectura.COPIA);
			lecturaRepository.save(copia);
			log.debug("Ciclo cerrado en la máquina {}: periodo 1 creado como copia", m.getCodigo());
		}

		log.info("Lectura registrada");
		log.debug("Lectura registrada: máquina {}, periodo {}, tipo {}", m.getCodigo(), l.getPeriodo(), l.getTipo());
		auditoriaService.registrarCambio("REGISTRAR_LECTURA",
				"Máquina " + m.getCodigo() + ", periodo " + l.getPeriodo() + " (" + l.getTipo() + "), fecha " + fecha);
		return l;
	}

	// ==================== EDITAR Y ANULAR ====================

	@RequierePermiso(Ventana.CONTADORES)
	public Lectura editar(Long id, LocalDate fecha, Long in, Long out, Long prem) {
		return editar(id, fecha, in, out, prem, null);
	}

	@RequierePermiso(Ventana.CONTADORES)
	public Lectura editar(Long id, LocalDate fecha, Long in, Long out, Long prem, Integer nuevoPeriodo) {
		Lectura l = obtener(id);
		if (l.isAnulada()) {
			throw new RuntimeException("La lectura está anulada y no se puede editar");
		}
		validar(fecha, in, out, prem);

		int periodoAntes = l.getPeriodo();
		int periodoNuevo = nuevoPeriodo != null ? nuevoPeriodo : periodoAntes;
		if (periodoNuevo < 1 || periodoNuevo > 3) {
			throw new RuntimeException("El periodo debe ser 1, 2 o 3");
		}
		if (periodoNuevo != periodoAntes && Lectura.COPIA.equals(l.getTipo())) {
			throw new RuntimeException("La fila base (copia) no admite cambio de periodo");
		}

		List<Lectura> validas = validas(l.getMaquina().getId());
		int pos = indiceDe(validas, id);
		Lectura previa = pos > 0 ? validas.get(pos - 1) : null;
		Lectura sig = pos >= 0 && pos < validas.size() - 1 ? validas.get(pos + 1) : null;

		// La copia del periodo 3 acompaña a su lectura: se edita junto con ella
		Lectura copia = (periodoAntes == 3 && sig != null && Lectura.COPIA.equals(sig.getTipo())) ? sig : null;
		Lectura despues = copia != null ? (pos + 2 < validas.size() ? validas.get(pos + 2) : null) : sig;

		if (previa != null && fecha.isBefore(previa.getFecha())) {
			throw new RuntimeException(
					"La fecha no puede ser anterior a la lectura previa (" + previa.getFecha() + ")");
		}
		if (despues != null && fecha.isAfter(despues.getFecha())) {
			throw new RuntimeException(
					"La fecha no puede ser posterior a la lectura siguiente (" + despues.getFecha() + ")");
		}
		
        // Los contadores no pueden quedar menores que los de la lectura previa, ni mayores que los de
        // la siguiente. El REINICIO queda fuera: sus ceros son a propósito.
        if (!Lectura.REINICIO.equals(l.getTipo())) {
                if (previa != null && (in < previa.getContadorIn() || out < previa.getContadorOut()
                                || prem < previa.getContadorPrem())) {
                        throw new RuntimeException("Un contador queda menor que el de la lectura previa ("
                                        + previa.getFecha() + "). Si la máquina se reinició, registra un reinicio.");
                }
                if (despues != null && !Lectura.REINICIO.equals(despues.getTipo())
                                && (in > despues.getContadorIn() || out > despues.getContadorOut()
                                                || prem > despues.getContadorPrem())) {
                        throw new RuntimeException("Un contador queda mayor que el de la lectura siguente ("
                                        + despues.getFecha() + "). Corrige primero la lectura siguiente.");
                }
        }

		String antes = descripcion(l);
		l.setFecha(fecha);
		l.setContadorIn(in);
		l.setContadorOut(out);
		l.setContadorPrem(prem);
		l.setPeriodo(periodoNuevo);
		if (Lectura.COPIA.equals(l.getTipo())) {
			l.setTipo(Lectura.NORMAL);
		}
		lecturaRepository.save(l);

		if (copia != null) {
			if (periodoNuevo == 3) {
				copia.setFecha(fecha);
				copia.setContadorIn(in);
				copia.setContadorOut(out);
				copia.setContadorPrem(prem);
				lecturaRepository.save(copia);
			} else {
				marcarAnulada(copia, "Copia de la lectura cuyo periodo cambió de 3 a " + periodoNuevo);
			}
		} else if (periodoNuevo == 3 && periodoAntes != 3) {
			Lectura nuevaCopia = nueva(l.getMaquina(), fecha, in, out, prem);
			nuevaCopia.setDenominacion(l.getDenominacion());
			nuevaCopia.setPeriodo(1);
			nuevaCopia.setTipo(Lectura.COPIA);
			lecturaRepository.save(nuevaCopia);
		}

		String cambioPeriodo = periodoAntes != periodoNuevo ? " [periodo " + periodoAntes + " → " + periodoNuevo + "]"
				: "";
		log.info("Lectura editada");
		log.debug("Lectura editada: id {}", id);
		auditoriaService.registrarCambio("EDITAR_LECTURA", "Máquina " + l.getMaquina().getCodigo() + ", periodo "
				+ l.getPeriodo() + ": " + antes + " → " + descripcion(l) + cambioPeriodo);
		return l;
	}

	@RequierePermiso(value = Ventana.CONTADORES, soloAdministrador = true)
	public void anular(Long id, String motivo) {
		if (motivo == null || motivo.isBlank()) {
			throw new RuntimeException("El motivo de la anulación es obligatorio");
		}
		Lectura l = obtener(id);
		if (l.isAnulada()) {
			throw new RuntimeException("La lectura ya está anulada");
		}

		List<Lectura> validas = validas(l.getMaquina().getId());
		int pos = indiceDe(validas, id);
		Lectura sig = pos >= 0 && pos < validas.size() - 1 ? validas.get(pos + 1) : null;

		marcarAnulada(l, motivo.trim());
		if (l.getPeriodo() == 3 && sig != null && Lectura.COPIA.equals(sig.getTipo())) {
			marcarAnulada(sig, "Copia de la lectura anulada");
		}

		log.info("Lectura anulada");
		log.debug("Lectura anulada: id {}", id);
		auditoriaService.registrarCambio("ANULAR_LECTURA", "Máquina " + l.getMaquina().getCodigo() + ", periodo "
				+ l.getPeriodo() + ", fecha " + l.getFecha() + ": " + motivo.trim());
	}

	// ==================== CONSULTAS Y CÁLCULO ====================

	/**
	 * Lecturas del rango con sus valores en pesos. maquinaId = null: todas las
	 * máquinas.
	 */
	@Transactional(readOnly = true)
	public List<FilaContador> filas(Long maquinaId, LocalDate desde, LocalDate hasta) {
		// Todas las máquinas: las lecturas válidas salen de una sola consulta en vez de
		// una por máquina; el cálculo de cada máquina es el mismo (DEC-038)
		Map<Long, List<Lectura>> porMaquina = maquinaId == null ? validasPorMaquina() : null;
		List<FilaContador> resultado = new ArrayList<>();
		for (Maquina m : maquinas(maquinaId)) {
			List<Lectura> validas = porMaquina == null ? validas(m.getId())
					: porMaquina.getOrDefault(m.getId(), List.of());
			for (FilaContador f : calcular(validas)) {
				if (dentro(f.lectura().getFecha(), desde, hasta)) {
					resultado.add(f);
				}
			}
		}
		return resultado;
	}

	/**
	 * Utilidad de una máquina en el rango: suma de los totales. Puede ser negativa.
	 */
	@Transactional(readOnly = true)
	public BigDecimal utilidad(Maquina m, LocalDate desde, LocalDate hasta) {
		return utilidad(validas(m.getId()), desde, hasta);
	}

	/** true si la máquina tiene al menos una lectura válida en el rango. */
	@Transactional(readOnly = true)
	public boolean tieneLecturas(Maquina m, LocalDate desde, LocalDate hasta) {
		return tieneLecturas(validas(m.getId()), desde, hasta);
	}

	/** Lo que el informe Casino necesita de cada máquina en el rango. */
	public record UtilidadMaquina(boolean tieneLecturas, BigDecimal utilidad) {
	}

	private static final UtilidadMaquina SIN_LECTURAS = new UtilidadMaquina(false, BigDecimal.ZERO);

	/**
	 * Igual que {@link #tieneLecturas} y {@link #utilidad} para cada máquina, pero con
	 * una sola consulta para todas (DEC-038). Una máquina sin lecturas válidas no tiene
	 * entrada: usar {@link #utilidadDe}.
	 */
	@Transactional(readOnly = true)
	public Map<Long, UtilidadMaquina> utilidadesPorMaquina(LocalDate desde, LocalDate hasta) {
		Map<Long, UtilidadMaquina> resultado = new HashMap<>();
		validasPorMaquina().forEach((id, validas) -> resultado.put(id,
				new UtilidadMaquina(tieneLecturas(validas, desde, hasta), utilidad(validas, desde, hasta))));
		return resultado;
	}

	/** La utilidad de la máquina en el mapa de {@link #utilidadesPorMaquina}; sin lecturas: cero. */
	public static UtilidadMaquina utilidadDe(Map<Long, UtilidadMaquina> utilidades, Maquina m) {
		return utilidades.getOrDefault(m.getId(), SIN_LECTURAS);
	}

	private BigDecimal utilidad(List<Lectura> validas, LocalDate desde, LocalDate hasta) {
		BigDecimal suma = BigDecimal.ZERO;
		for (FilaContador f : calcular(validas)) {
			if (f.total() != null && dentro(f.lectura().getFecha(), desde, hasta)) {
				suma = suma.add(f.total());
			}
		}
		return suma;
	}

	private boolean tieneLecturas(List<Lectura> validas, LocalDate desde, LocalDate hasta) {
		return validas.stream().anyMatch(l -> dentro(l.getFecha(), desde, hasta));
	}

	@Transactional(readOnly = true)
	public List<Lectura> historial(Long maquinaId) {
		return lecturaRepository.findByMaquinaIdOrderByFechaAscIdAsc(maquinaId);
	}

	/** validas: las lecturas válidas de una máquina, por fecha y luego por ID. */
	private List<FilaContador> calcular(List<Lectura> validas) {
		List<FilaContador> filas = new ArrayList<>();
		Lectura ant = null;
		for (Lectura l : validas) {
			BigDecimal dif = pesos(l.getContadorIn() - l.getContadorOut() - l.getContadorPrem(), l);
			BigDecimal total = null;
			// La primera lectura es solo el punto de partida: no lleva Total.
			// Las demás: su Diferencia menos la Diferencia de la lectura anterior.
			if (ant != null && Lectura.NORMAL.equals(l.getTipo())) {
				long delta = (l.getContadorIn() - ant.getContadorIn()) - (l.getContadorOut() - ant.getContadorOut())
						- (l.getContadorPrem() - ant.getContadorPrem());
				total = pesos(delta, l);
			}
			filas.add(new FilaContador(l, dif, total));
			ant = l;
		}
		return filas;
	}

	@Transactional(readOnly = true)
	public boolean existenLecturas(Long maquinaId) {
		return lecturaRepository.existsByMaquinaId(maquinaId);
	}

	/**
	 * Corrige los contadores de la lectura INICIAL (la primera válida de la
	 * máquina).
	 */
	@RequierePermiso(Ventana.MAQUINAS)
	public void corregirInicial(Long maquinaId, BigDecimal denominacion, long in, long out, long prem) {
		List<Lectura> validas = validas(maquinaId);
		if (validas.isEmpty() || !Lectura.INICIAL.equals(validas.get(0).getTipo())) {
			return;
		}
		Lectura l = validas.get(0);
		l.setContadorIn(in);
		l.setContadorOut(out);
		l.setContadorPrem(prem);
		// La denominación solo se corrige si es la única lectura; si hay más, cada una
		// conserva la suya

		lecturaRepository.save(l);
	}

	@Transactional(readOnly = true)
	public long contarLecturas(Long maquinaId) {
		return lecturaRepository.countByMaquinaId(maquinaId);
	}

	@RequierePermiso(value = Ventana.MAQUINAS, soloAdministrador = true)
	public void eliminarLecturasDe(Long maquinaId) {
		lecturaRepository.deleteByMaquinaId(maquinaId);
	}

	/**
	 * Cambia la denominación de las lecturas válidas de una máquina. desde = null:
	 * todo el historial.
	 */
	@RequierePermiso(Ventana.MAQUINAS)
	public int actualizarDenominacion(Long maquinaId, BigDecimal nueva, LocalDate desde) {
		int afectadas = 0;
		for (Lectura l : validas(maquinaId)) {
			if (desde != null && l.getFecha().isBefore(desde))
				continue;
			if (l.getDenominacion().compareTo(nueva) != 0) {
				l.setDenominacion(nueva);
				lecturaRepository.save(l);
				afectadas++;
			}
		}
		return afectadas;
	}

	/**
	 * Lo que guarda el diálogo «Editar lectura»: primero contadores, fecha y periodo con
	 * {@link #editar}, y después, si {@code nuevaDenominacion} no es null, la denominación con
	 * {@link #editarDenominacion}. Mismo orden y mismas reglas que llamarlos por separado, pero en
	 * una sola transacción: si el segundo paso falla, el primero tampoco queda guardado (DT-021).
	 */
	@RequierePermiso(Ventana.CONTADORES)
	public Lectura editarConDenominacion(Long id, LocalDate fecha, Long in, Long out, Long prem,
			Integer nuevoPeriodo, BigDecimal nuevaDenominacion) {
		Lectura l = editar(id, fecha, in, out, prem, nuevoPeriodo);
		if (nuevaDenominacion != null) {
			l = editarDenominacion(id, nuevaDenominacion);
		}
		return l;
	}

	/** Edita la denominación de una sola lectura del historial. */
	@RequierePermiso(Ventana.CONTADORES)
	public Lectura editarDenominacion(Long id, BigDecimal nueva) {
		if (nueva == null || nueva.compareTo(BigDecimal.ZERO) <= 0) {
			throw new RuntimeException("La denominación debe ser mayor que cero");
		}
		Lectura l = obtener(id);
		if (l.isAnulada()) {
			throw new RuntimeException("La lectura está anulada y no se puede editar");
		}
		BigDecimal antes = l.getDenominacion();
		l.setDenominacion(nueva);
		lecturaRepository.save(l);

		// La copia del periodo 3 acompaña a su lectura
		List<Lectura> validas = validas(l.getMaquina().getId());
		int pos = indiceDe(validas, id);
		Lectura sig = pos >= 0 && pos < validas.size() - 1 ? validas.get(pos + 1) : null;
		if (l.getPeriodo() == 3 && sig != null && Lectura.COPIA.equals(sig.getTipo())) {
			sig.setDenominacion(nueva);
			lecturaRepository.save(sig);
		}

		auditoriaService.registrarCambio("EDITAR_DENOMINACION_LECTURA", "Máquina " + l.getMaquina().getCodigo()
				+ ", periodo " + l.getPeriodo() + ", fecha " + l.getFecha() + ": " + antes + " → " + nueva);
		return l;
	}

	// ==================== UTILIDADES ====================

	private List<Maquina> maquinas(Long maquinaId) {
		if (maquinaId != null) {
			return maquinaRepository.findById(maquinaId).map(List::of).orElse(List.of());
		}
		List<Maquina> todas = new ArrayList<>(maquinaRepository.findAll());
		todas.sort(Comparator.comparing(Maquina::getCodigo));
		return todas;
	}

	private List<Lectura> validas(Long maquinaId) {
		return lecturaRepository.findByMaquinaIdAndAnuladaFalseOrderByFechaAscIdAsc(maquinaId);
	}

	/**
	 * Las mismas listas que {@link #validas} para cada máquina, con una sola consulta:
	 * la consulta viene ordenada por máquina, fecha e ID, así que cada lista conserva
	 * el orden por fecha y luego por ID.
	 */
	private Map<Long, List<Lectura>> validasPorMaquina() {
		Map<Long, List<Lectura>> porMaquina = new HashMap<>();
		for (Lectura l : lecturaRepository.validasDeTodasLasMaquinas()) {
			porMaquina.computeIfAbsent(l.getMaquina().getId(), id -> new ArrayList<>()).add(l);
		}
		return porMaquina;
	}

	private Lectura ultimaValida(Long maquinaId) {
		List<Lectura> validas = validas(maquinaId);
		return validas.isEmpty() ? null : validas.get(validas.size() - 1);
	}

	@Transactional(readOnly = true)
	public Lectura ultimaLectura(Long maquinaId) {
		return ultimaValida(maquinaId);
	}

	private int indiceDe(List<Lectura> lista, Long id) {
		for (int i = 0; i < lista.size(); i++) {
			if (lista.get(i).getId().equals(id)) {
				return i;
			}
		}
		return -1;
	}

	private Lectura obtener(Long id) {
		return lecturaRepository.findById(id).orElseThrow(() -> new RuntimeException("Lectura no encontrada"));
	}

	private Lectura nueva(Maquina m, LocalDate fecha, long in, long out, long prem) {
		Lectura l = new Lectura();
		l.setMaquina(m);
		l.setFecha(fecha);
		l.setContadorIn(in);
		l.setContadorOut(out);
		l.setContadorPrem(prem);
		l.setDenominacion(m.getDenominacion());
		return l;
	}

	/**
	 * Lectura inicial de una máquina recién creada: fecha de alta, sus contadores y
	 * periodo según el día.
	 */
	@RequierePermiso(Ventana.MAQUINAS)
	public Lectura registrarInicial(Maquina m) {
		LocalDate fecha = m.getFechaAlta();
		int dia = fecha.getDayOfMonth();
		int periodo = dia <= 8 ? 1 : dia <= 23 ? 2 : 3;

		Lectura l = nueva(m, fecha, m.getContadorIn(), m.getContadorOut(), m.getContadorPrem());
		l.setPeriodo(periodo);
		l.setTipo(Lectura.INICIAL);
		lecturaRepository.save(l);

		if (periodo == 3) {
			Lectura copia = nueva(m, fecha, m.getContadorIn(), m.getContadorOut(), m.getContadorPrem());
			copia.setPeriodo(1);
			copia.setTipo(Lectura.COPIA);
			lecturaRepository.save(copia);
		}

		log.debug("Lectura inicial: máquina {}, periodo {}", m.getCodigo(), periodo);
		auditoriaService.registrarCambio("REGISTRAR_LECTURA",
				"Máquina " + m.getCodigo() + ", periodo " + periodo + " (INICIAL), fecha " + fecha);
		return l;
	}
	
    /**
     * Mueve la lectura INICIAL (y su copia) a una nueva fecha de alta, recalculando el periodo.
     * Solo si la máquina no tiene más lecturas que la inicial y su copia.
     */
    @RequierePermiso(Ventana.MAQUINAS)
    public void moverInicial(Maquina m, LocalDate nuevaFecha) {
            List<Lectura> validas = validas(m.getId());
            if (validas.isEmpty() || !Lectura.INICIAL.equals(validas.get(0).getTipo())) {
                    throw new RuntimeException("La máquina " + m.getCodigo() + " no tiene lectura inicial");
            }
            Lectura ini = validas.get(0);
            Lectura copia = (validas.size() > 1 && Lectura.COPIA.equals(validas.get(1).getTipo()))
                            ? validas.get(1) : null;
            int posteriores = validas.size() - 1 - (copia != null ? 1 : 0);
            if (posteriores > 0) {
                    throw new RuntimeException("La máquina " + m.getCodigo() + " ya tiene " + posteriores
                                    + " lectura(s) después de la inicial; no se puede mover su fecha de alta");
            }

            int dia = nuevaFecha.getDayOfMonth();
            int periodo = dia <= 8 ? 1 : dia <= 23 ? 2 : 3;

            ini.setFecha(nuevaFecha);
            ini.setPeriodo(periodo);
            lecturaRepository.save(ini);

            if (periodo == 3) {
                    if (copia != null) {
                            copia.setFecha(nuevaFecha);
                            lecturaRepository.save(copia);
                    } else {
                            Lectura nueva = nueva(m, nuevaFecha, ini.getContadorIn(), ini.getContadorOut(),
                                            ini.getContadorPrem());
                            nueva.setDenominacion(ini.getDenominacion());
                            nueva.setPeriodo(1);
                            nueva.setTipo(Lectura.COPIA);
                            lecturaRepository.save(nueva);
                    }
            } else if (copia != null) {
                    marcarAnulada(copia, "Copia de la lectura inicial: la fecha de alta cambió y ya no es periodo 3");
            }
            log.debug("Lectura inicial movida: máquina {}, fecha {}, periodo {}", m.getCodigo(), nuevaFecha, periodo);
    }

	private void marcarAnulada(Lectura l, String motivo) {
		l.setAnulada(true);
		l.setMotivoAnulacion(motivo);
		lecturaRepository.save(l);
	}

	private BigDecimal pesos(long valor, Lectura l) {
		return l.getDenominacion().multiply(BigDecimal.valueOf(valor));
	}

	private boolean dentro(LocalDate fecha, LocalDate desde, LocalDate hasta) {
		return (desde == null || !fecha.isBefore(desde)) && (hasta == null || !fecha.isAfter(hasta));
	}

	private String descripcion(Lectura l) {
		return l.getFecha() + " In " + l.getContadorIn() + " Out " + l.getContadorOut() + " Prem "
				+ l.getContadorPrem();
	}

	private void validar(LocalDate fecha, Long in, Long out, Long prem) {
		if (fecha == null) {
			throw new RuntimeException("La fecha es obligatoria");
		}
		if (in == null || in < 0) {
			throw new RuntimeException("El contador In no puede estar vacío ni ser negativo");
		}
		if (out == null || out < 0) {
			throw new RuntimeException("El contador Out no puede estar vacío ni ser negativo");
		}
		if (prem == null || prem < 0) {
			throw new RuntimeException("El contador Prem no puede estar vacío ni ser negativo");
		}
	}
}