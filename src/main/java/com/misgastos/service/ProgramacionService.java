package com.misgastos.service;

import com.misgastos.model.Ventana;
import com.misgastos.model.Descanso;
import com.misgastos.model.DiaSemanaEs;
import com.misgastos.model.Empleado;
import com.misgastos.model.EncargadaSemana;
import com.misgastos.model.Festivo;
import com.misgastos.model.Programacion;
import com.misgastos.model.Turno;
import com.misgastos.repository.DescansoRepository;
import com.misgastos.repository.EncargadaSemanaRepository;
import com.misgastos.repository.ProgramacionRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.Comparator;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.Month;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.HashMap;
import java.time.LocalTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import com.misgastos.model.Novedad;
import com.misgastos.model.TipoNovedad;
import com.misgastos.util.Formatos;
import java.time.format.TextStyle;
import java.util.Collection;
import java.util.Locale;
import java.util.SortedSet;
import java.util.TreeSet;

/**
 * Programación de turnos. Lo que hay en programacion y descanso es lo realmente
 * trabajado. Parte 1: consultas. Parte 2: propuesta de semana y avisos (nada de
 * esto guarda datos).
 */
@Slf4j
@Service
@Transactional
public class ProgramacionService {

	/**
	 * Máximo de días que se consultan de una vez (protege contra rangos por error).
	 */
	private static final int MAX_DIAS_RANGO = 400;

	/**
	 * Etiqueta del medio turno (½). Es la misma que usa el modal de turnos para
	 * reconocerlo.
	 */
	private static final String ETIQUETA_MEDIO = "\u00BD";

	private static final DateTimeFormatter FORMATO_DIA = DateTimeFormatter.ofPattern("dd/MM");

	/**
	 * Un día ya armado para mostrar: quién trabaja, quién descansa y si es domingo
	 * o festivo.
	 */
	public record DiaProgramado(LocalDate fecha, boolean domingo, String nombreFestivo, List<Programacion> trabajan,
			List<Empleado> descansan) {

		public boolean esFestivo() {
			return nombreFestivo != null;
		}

		public boolean esDomingoOFestivo() {
			return domingo || esFestivo();
		}
	}

	/**
	 * Una celda de la semana: esa persona, ese día, ese turno. turnoId null =
	 * descanso.
	 */
	public record Asignacion(LocalDate fecha, Long empleadoId, Long turnoId) {

		public boolean esDescanso() {
			return turnoId == null;
		}
	}

	/**
	 * Semana lista para mostrar en el ingreso rápido. Si copiadaDeAnterior es true,
	 * todavía no está guardada. encargadas: id del turno -> id de la encargada de
	 * esa semana.
	 */
	public record PropuestaSemana(LocalDate lunes, boolean copiadaDeAnterior, List<Asignacion> asignaciones,
			Map<Long, Long> encargadas) {
	}

	/** Aviso de un día (no bloquea nada). */
	public record Aviso(LocalDate fecha, String mensaje) {
	}

	private final ProgramacionRepository programacionRepository;
	private final DescansoRepository descansoRepository;
	private final EncargadaSemanaRepository encargadaSemanaRepository;
	private final FestivoService festivoService;
	private final EmpleadoService empleadoService;
	private final TurnoService turnoService;
	private final AuditoriaService auditoriaService;
	private final HorarioEspecialService horarioEspecialService;
	private final NovedadService novedadService;
	private final PreferenciaService preferenciaService;

	public ProgramacionService(ProgramacionRepository programacionRepository, DescansoRepository descansoRepository,
			EncargadaSemanaRepository encargadaSemanaRepository, FestivoService festivoService,
			EmpleadoService empleadoService, TurnoService turnoService, AuditoriaService auditoriaService,
			HorarioEspecialService horarioEspecialService, NovedadService novedadService,
			PreferenciaService preferenciaService) {
		this.programacionRepository = programacionRepository;
		this.descansoRepository = descansoRepository;
		this.encargadaSemanaRepository = encargadaSemanaRepository;
		this.festivoService = festivoService;
		this.empleadoService = empleadoService;
		this.turnoService = turnoService;
		this.auditoriaService = auditoriaService;
		this.horarioEspecialService = horarioEspecialService;
		this.novedadService = novedadService;
		this.preferenciaService = preferenciaService;
	}

	private static final String[] DIAS_ES = { "lunes", "martes", "miércoles", "jueves", "viernes", "sábado",
			"domingo" };

	/**
	 * Avisos suaves de descanso de la semana (lunes a domingo). Nunca bloquean. No
	 * avisa a quien tiene una celda vacía esa semana ni a quien tiene incapacidad,
	 * vacaciones, permiso o falta. A: tiene días preferidos y no descansa ninguno
	 * (salvo que descanse el domingo). B: descansa el domingo y además entre
	 * semana. C: rotativo sin ningún descanso, o con más de uno entre semana.
	 */
	private void avisosDescanso(LocalDate lunes, List<Asignacion> celdas, Map<Long, Empleado> empleados,
			List<Novedad> novedadesSemana, List<Aviso> avisos) {
		Map<Long, Set<String>> preferidos = preferenciaService.diasDeTodos();
		// Quiénes descansaron el domingo de la semana anterior (lo que ya está
		// guardado)
		Set<Long> descansaronDomingoAnterior = new HashSet<>();
		LocalDate domingoAnterior = lunes.minusDays(1);
		for (Descanso ds : descansoRepository.findByFechaBetweenOrderByFechaAsc(domingoAnterior, domingoAnterior)) {
			descansaronDomingoAnterior.add(ds.getEmpleado().getId());
		}
		log.debug("Descansaron el domingo anterior ({}): {} personas", domingoAnterior,
				descansaronDomingoAnterior.size());
		List<Empleado> personas = empleados.values().stream()
				.sorted(Comparator.comparing(Empleado::getNombre, String.CASE_INSENSITIVE_ORDER)).toList();

		for (Empleado e : personas) {
			if (!e.vigenteEn(lunes) || !e.vigenteEn(lunes.plusDays(6))) {
				continue;
			}
			Map<Integer, Asignacion> propias = new HashMap<>();
			for (Asignacion a : celdas) {
				if (a.empleadoId().equals(e.getId())) {
					propias.put((int) (a.fecha().toEpochDay() - lunes.toEpochDay()), a);
				}
			}
			boolean completa = true;
			boolean conNovedad = false;
			List<Integer> descansos = new ArrayList<>();
			for (int d = 0; d < 7; d++) {
				Asignacion a = propias.get(d);
				if (a == null) {
					completa = false;
					break;
				}
				if (a.esDescanso()) {
					descansos.add(d);
				}
				if (tieneNovedadQueQuitaTurno(novedadesSemana, e.getId(), lunes.plusDays(d))) {
					conNovedad = true;
				}
			}
			if (!completa || conNovedad) {
				continue;
			}

			boolean domingoDescansa = descansos.contains(6);
			List<Integer> entreSemana = descansos.stream().filter(d -> d < 6).toList();
			String nombre = e.getNombre();

			// A: días preferidos sin cumplir
			Set<String> deseados = preferidos.getOrDefault(e.getId(), Set.of());
			if (!deseados.isEmpty() && !domingoDescansa) {
				boolean descansaAlguno = false;
				for (int d : entreSemana) {
					if (deseados.contains(DiaSemanaEs.values()[d].name())) {
						descansaAlguno = true;
					}
				}
				if (!descansaAlguno) {
					int primero = DiaSemanaEs.valueOf(deseados.iterator().next()).ordinal();
					String mensaje;
					if (deseados.size() == 1) {
						mensaje = nombre + " prefiere descansar el " + DIAS_ES[primero]
								+ " y no descansa ese día esta semana";
					} else {
						mensaje = nombre + " no descansa ninguno de sus días preferidos (" + deseados.stream()
								.map(x -> DIAS_ES[DiaSemanaEs.valueOf(x).ordinal()]).collect(Collectors.joining(", "))
								+ ") esta semana";
					}
					avisos.add(new Aviso(lunes.plusDays(primero), mensaje));
				}
			}

			// B: descansa el domingo y además entre semana
			if (domingoDescansa && !entreSemana.isEmpty()) {
				avisos.add(new Aviso(lunes.plusDays(6),
						nombre + " descansa el domingo y también " + (entreSemana.size() == 1 ? "el " : "los ")
								+ entreSemana.stream().map(d -> DIAS_ES[d]).collect(Collectors.joining(", "))));
			}

			// D: rotativo que descansa dos domingos seguidos
			if (!e.isEsEncargada() && domingoDescansa && descansaronDomingoAnterior.contains(e.getId())) {
				avisos.add(new Aviso(lunes.plusDays(6),
						nombre + " descansó el domingo anterior y vuelve a descansar este domingo"));
			}

			// C: sin descanso, o con más de uno entre semana (rotativos y encargadas)
			if (descansos.isEmpty()) {
				avisos.add(new Aviso(lunes.plusDays(6), nombre + " no tiene descanso esta semana"));
			} else if (entreSemana.size() > 1) {
				avisos.add(new Aviso(lunes.plusDays(entreSemana.get(1)),
						nombre + " tiene " + entreSemana.size() + " descansos entre semana"));
			}

			// E: encargada sin descanso, sugerir el domingo según el historial
			if (e.isEsEncargada() && descansos.isEmpty()) {
				avisoEncargadaDomingo(lunes, e, personas, celdas, descansaronDomingoAnterior, avisos);
			}
		}
	}

	/**
	 * Aviso E: una encargada sin ningún descanso en la semana. Si la otra encargada
	 * descansa entre semana, a esta le toca el domingo. Si ninguna de las dos
	 * descansa, decide el historial de los últimos 8 domingos. Solo sugiere, nunca
	 * bloquea.
	 */
	private void avisoEncargadaDomingo(LocalDate lunes, Empleado e, List<Empleado> personas, List<Asignacion> celdas,
			Set<Long> descansaronDomingoAnterior, List<Aviso> avisos) {
		Empleado otra = null;
		for (Empleado p : personas) {
			if (p.isEsEncargada() && !p.getId().equals(e.getId())) {
				otra = p;
				break;
			}
		}
		if (otra == null || !otra.vigenteEn(lunes) || !otra.vigenteEn(lunes.plusDays(6))) {
			log.debug("Aviso E omitido para empleado #{}: no hay otra encargada vigente toda la semana", e.getId());
			return;
		}
		Long otraId = otra.getId();
		int vistas = 0;
		boolean otraEntreSemana = false;
		boolean otraDomingo = false;
		for (Asignacion a : celdas) {
			if (a.empleadoId().equals(otraId)) {
				vistas++;
				if (a.esDescanso()) {
					int d = (int) (a.fecha().toEpochDay() - lunes.toEpochDay());
					if (d < 6) {
						otraEntreSemana = true;
					} else {
						otraDomingo = true;
					}
				}
			}
		}
		if (vistas < 7) {
			log.debug("Aviso E omitido para empleado #{}: la semana de #{} está incompleta", e.getId(), otra.getId());
			return;
		}
		LocalDate domingo = lunes.plusDays(6);
		if (otraEntreSemana) {
			avisos.add(new Aviso(domingo, e.getNombre() + " no tiene descanso esta semana y " + otra.getNombre()
					+ " ya descansa entre semana: le toca descansar el domingo"));
			return;
		}
		if (otraDomingo) {
			log.debug("Aviso E omitido para empleado #{}: #{} ya descansa el domingo", e.getId(), otra.getId());
			return;
		}
		// Las dos sin descanso: decide el último domingo descansado (mismo criterio del
		// botón)
		Map<Long, HistorialDomingo> hist = historialDomingos(lunes);
		boolean ella = prioridadDomingo(hist).compare(e.getId(), otraId) < 0;
		HistorialDomingo hMia = hist.getOrDefault(e.getId(), SIN_HISTORIAL);
		HistorialDomingo hOtra = hist.getOrDefault(otraId, SIN_HISTORIAL);
		boolean empate = Objects.equals(hMia.ultimo(), hOtra.ultimo()) && hMia.total() == hOtra.total();
		String motivo = "(último domingo descansado: " + e.getNombre() + " " + textoUltimoDomingo(hMia) + "; "
				+ otra.getNombre() + " " + textoUltimoDomingo(hOtra) + (empate ? "; empate: se sugiere por orden" : "")
				+ ")";
		log.debug("Aviso E empleado #{} vs #{}: sugerida={}", e.getId(), otra.getId(), ella);
		if (ella) {
			avisos.add(new Aviso(domingo,
					"Ninguna encargada descansa esta semana: según el historial le toca a " + e.getNombre()
							+ " el domingo " + motivo + ". " + otra.getNombre()
							+ " necesita su descanso entre semana"));
		}
	}

	/**
	 * Lunes de la semana a la que pertenece la fecha (si ya es lunes, la misma
	 * fecha).
	 */
	/**
	 * Día de recaudo: el 1 y el 16 de cada mes. Si cae domingo pasa al lunes, aunque
	 * ese lunes sea festivo. Ese día los turnos con refuerzo de recaudo llevan una
	 * persona más (una encargada que deja su turno habitual para hacer el recaudo).
	 */
	public static boolean esDiaRecaudo(LocalDate fecha) {
		if (fecha == null || fecha.getDayOfWeek() == DayOfWeek.SUNDAY) {
			return false;
		}
		int dia = fecha.getDayOfMonth();
		if (dia == 1 || dia == 16) {
			return true;
		}
		return fecha.getDayOfWeek() == DayOfWeek.MONDAY && (dia == 2 || dia == 17);
	}

	public static LocalDate lunesDe(LocalDate fecha) {
		return fecha.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
	}

	// ====================== PARTE 1: CONSULTAS ======================

	/** Todos los días del mes, del 1 al último, en orden. */
	@Transactional(readOnly = true)
	public List<DiaProgramado> leerMes(YearMonth mes) {
		if (mes == null) {
			throw new RuntimeException("Indique el mes que desea consultar");
		}
		return leerRango(mes.atDay(1), mes.atEndOfMonth());
	}

	/** Los 7 días de la semana, de lunes a domingo. La fecha debe ser un lunes. */
	@Transactional(readOnly = true)
	public List<DiaProgramado> leerSemana(LocalDate lunes) {
		if (lunes == null || lunes.getDayOfWeek() != DayOfWeek.MONDAY) {
			throw new RuntimeException("La semana debe empezar un lunes");
		}
		return leerRango(lunes, lunes.plusDays(6));
	}

	/**
	 * Cada día del rango (ambos extremos incluidos), con sus turnos y descansos.
	 */
	@Transactional(readOnly = true)
	public List<DiaProgramado> leerRango(LocalDate desde, LocalDate hasta) {
		if (desde == null || hasta == null || hasta.isBefore(desde)) {
			throw new RuntimeException("El rango de fechas no es válido");
		}
		if (ChronoUnit.DAYS.between(desde, hasta) >= MAX_DIAS_RANGO) {
			throw new RuntimeException("El rango de fechas es demasiado grande");
		}

		Map<LocalDate, List<Programacion>> trabajan = new LinkedHashMap<>();
		Map<LocalDate, List<Empleado>> descansan = new HashMap<>();
		for (LocalDate d = desde; !d.isAfter(hasta); d = d.plusDays(1)) {
			trabajan.put(d, new ArrayList<>());
			descansan.put(d, new ArrayList<>());
		}

		// El repositorio ya los entrega ordenados por fecha, orden del turno y posición
		for (Programacion p : programacionRepository.findByFechaBetweenOrderByFechaAscTurnoOrdenAscPosicionAsc(desde,
				hasta)) {
			trabajan.get(p.getFecha()).add(p);
		}
		for (Descanso d : descansoRepository.findByFechaBetweenOrderByFechaAsc(desde, hasta)) {
			descansan.get(d.getFecha()).add(d.getEmpleado());
		}

		Map<LocalDate, String> festivos = new HashMap<>();
		for (Festivo f : festivoService.listarEntre(desde, hasta)) {
			festivos.put(f.getFecha(), f.getNombre());
		}

		List<DiaProgramado> dias = new ArrayList<>();
		for (Map.Entry<LocalDate, List<Programacion>> e : trabajan.entrySet()) {
			LocalDate fecha = e.getKey();
			List<Empleado> quienesDescansan = descansan.get(fecha);
			quienesDescansan.sort(Comparator.comparing(Empleado::getNombre, String.CASE_INSENSITIVE_ORDER));
			dias.add(new DiaProgramado(fecha, fecha.getDayOfWeek() == DayOfWeek.SUNDAY, festivos.get(fecha),
					e.getValue(), quienesDescansan));
		}
		log.debug("Programación leída: {} días, del {} al {}", dias.size(), desde, hasta);
		return dias;
	}

	/**
	 * Encargada de cada turno en la semana que empieza ese lunes. Clave: id del
	 * turno.
	 */
	@Transactional(readOnly = true)
	public Map<Long, Empleado> encargadasDeSemana(LocalDate lunes) {
		if (lunes == null || lunes.getDayOfWeek() != DayOfWeek.MONDAY) {
			throw new RuntimeException("La semana debe empezar un lunes");
		}
		Map<Long, Empleado> resultado = new HashMap<>();
		for (EncargadaSemana es : encargadaSemanaRepository.deSemana(lunes)) {
			resultado.put(es.getTurno().getId(), es.getEmpleado());
		}
		log.debug("Encargadas de la semana del {}: {}", lunes, resultado.size());
		return resultado;
	}

	// ====================== PARTE 2: PROPUESTA Y AVISOS ======================

	/**
	 * Semana para el ingreso rápido, sin guardar nada. Si ya tiene datos, devuelve
	 * esos. Si está vacía, copia la semana anterior intercambiando a las dos
	 * encargadas entre el turno 1 y el 2. Rotativos y descansos quedan como
	 * estaban. Si la anterior también está vacía, sale vacía.
	 */
	@Transactional(readOnly = true)
	public PropuestaSemana proponerSemana(LocalDate lunes) {
		List<DiaProgramado> dias = leerSemana(lunes);
		if (hayDatos(dias)) {
			log.debug("Semana del {} ya guardada: se muestra tal cual", lunes);
			return new PropuestaSemana(lunes, false, aAsignaciones(dias), idsEncargadas(lunes));
		}
		return copiarDeAnterior(lunes);
	}

	/**
	 * Copia la semana anterior, aunque esta semana ya tenga datos. Sirve para el
	 * botón "Copiar semana anterior". No guarda nada. Las dos encargadas y los
	 * rotativos pasan al turno contrario (Turno 1 ↔ Turno 2) y cada uno conserva
	 * sus días de descanso. Quien ya no está vigente no se copia, y un rotativo
	 * nuevo (sin fila la semana anterior) entra cada día al turno con menos gente.
	 */
	@Transactional(readOnly = true)
	public PropuestaSemana copiarDeAnterior(LocalDate lunes) {
		if (lunes == null || lunes.getDayOfWeek() != DayOfWeek.MONDAY) {
			throw new RuntimeException("La semana debe empezar un lunes");
		}
		LocalDate anterior = lunes.minusDays(7);
		List<DiaProgramado> diasAnterior = leerSemana(anterior);
		if (!hayDatos(diasAnterior)) {
			log.debug("Semana del {} vacía y la anterior también: propuesta vacía", lunes);
			return new PropuestaSemana(lunes, false, List.of(), Map.of());
		}

		Map<Long, Long> encargadasAnteriores = idsEncargadas(anterior);
		Map<Long, Long> encargadasNuevas = new HashMap<>(encargadasAnteriores);

		// Intercambio solo si la semana anterior tiene exactamente dos encargadas
		// distintas
		List<Map.Entry<Long, Long>> pares = new ArrayList<>(encargadasAnteriores.entrySet());
		boolean intercambiar = pares.size() == 2 && !pares.get(0).getValue().equals(pares.get(1).getValue());
		Long turno1 = null;
		Long turno2 = null;
		Long encargada1 = null;
		Long encargada2 = null;
		if (intercambiar) {
			turno1 = pares.get(0).getKey();
			encargada1 = pares.get(0).getValue();
			turno2 = pares.get(1).getKey();
			encargada2 = pares.get(1).getValue();
			encargadasNuevas.put(turno1, encargada2);
			encargadasNuevas.put(turno2, encargada1);
		} else {
			log.warn("No se intercambiaron encargadas: la semana anterior no tiene exactamente dos");
		}

		Map<Long, Empleado> empleados = empleadoService.listarTodos().stream()
				.collect(Collectors.toMap(Empleado::getId, e -> e));
		Set<Long> conFilaAnterior = new HashSet<>();
		Set<Long> turnosConRefuerzo = turnoService.listarTodos().stream().filter(Turno::isRefuerzoRecaudo)
				.map(Turno::getId).collect(Collectors.toSet());
		List<Asignacion> copiadas = new ArrayList<>();
		for (Asignacion a : aAsignaciones(diasAnterior)) {
			conFilaAnterior.add(a.empleadoId());
			LocalDate fechaNueva = a.fecha().plusDays(7);
			Empleado persona = empleados.get(a.empleadoId());
			// Quien ya no está vigente ese día (retiro) no se copia
			if (persona == null || !persona.vigenteEn(fechaNueva)) {
				continue;
			}
			Long turno = a.turnoId();
			// El refuerzo de recaudo no se arrastra: la encargada que lo hizo vuelve a su turno
			// habitual de esa semana (si no se sabe cuál, la celda queda vacía)
			if (turno != null && turnosConRefuerzo.contains(turno) && esDiaRecaudo(a.fecha())
					&& encargadasAnteriores.containsValue(a.empleadoId())
					&& !a.empleadoId().equals(encargadasAnteriores.get(turno))) {
				turno = turnoHabitual(encargadasAnteriores, a.empleadoId(), turno);
				if (turno == null) {
					continue;
				}
			}
			boolean esEncargada = a.empleadoId().equals(encargada1) || a.empleadoId().equals(encargada2);
			boolean esRotativo = !persona.isEsEncargada();
			// Encargadas y rotativos pasan al turno contrario; el descanso se queda en su día
			if (intercambiar && turno != null && (esEncargada || esRotativo)) {
				if (turno.equals(turno1)) {
					turno = turno2;
				} else if (turno.equals(turno2)) {
					turno = turno1;
				}
			}
			copiadas.add(new Asignacion(fechaNueva, a.empleadoId(), turno));
		}
		if (intercambiar) {
			agregarRotativosNuevos(lunes, empleados, conFilaAnterior, turno1, turno2, copiadas);
		}
		rotarDomingo(lunes, empleados, copiadas);
		log.debug("Semana del {} propuesta copiando la anterior: {} celdas", lunes, copiadas.size());
		return new PropuestaSemana(lunes, true, copiadas, encargadasNuevas);
	}

	/** Turno del que la encargada es encargada esa semana, distinto del indicado (o null). */
	private static Long turnoHabitual(Map<Long, Long> encargadas, Long empleadoId, Long distintoDe) {
		for (Map.Entry<Long, Long> en : encargadas.entrySet()) {
			if (en.getValue().equals(empleadoId) && !en.getKey().equals(distintoDe)) {
				return en.getKey();
			}
		}
		return null;
	}

	/**
	 * Rotación del domingo libre entre todos (encargadas y rotativos) según el
	 * historial de descansos guardado. Quien descansa el domingo en la copia lo cede
	 * a la persona de su mismo turno que lleva más tiempo sin descansar un domingo
	 * (mismo criterio que "Sugerir intercambio"), y toma a cambio el día de descanso
	 * de esa persona. Los cupos de cada turno no cambian. Si nadie del turno tiene
	 * un descanso entre semana que cambiar, o el que descansa ya es el de mayor
	 * prioridad, se deja igual.
	 */
	private void rotarDomingo(LocalDate lunes, Map<Long, Empleado> empleados, List<Asignacion> copiadas) {
		LocalDate domingo = lunes.plusDays(6);
		Map<Long, HistorialDomingo> hist = historialDomingos(lunes);
		Comparator<Long> prioridad = prioridadDomingo(hist);
		List<Long> descansanDomingo = copiadas.stream().filter(a -> a.fecha().equals(domingo) && a.esDescanso())
				.map(Asignacion::empleadoId).sorted().toList();
		Set<Long> yaCambiados = new HashSet<>();
		for (Long quien : descansanDomingo) {
			Long turno = turnoDeLaSemana(quien, copiadas);
			if (turno == null) {
				continue;
			}
			Long elegido = null;
			LocalDate diaDelElegido = null;
			for (Empleado e : empleados.values()) {
				Long id = e.getId();
				if (id.equals(quien) || yaCambiados.contains(id) || !e.vigenteEn(lunes) || !e.vigenteEn(domingo)
						|| !turno.equals(turnoDeLaSemana(id, copiadas))
						|| !turno.equals(celda(copiadas, id, domingo))) {
					continue;
				}
				// Un solo descanso entre semana, y ese día quien cede el domingo trabaja en el mismo turno
				List<LocalDate> suyos = copiadas.stream().filter(a -> a.empleadoId().equals(id) && a.esDescanso()
						&& !a.fecha().equals(domingo)).map(Asignacion::fecha).toList();
				if (suyos.size() != 1 || !turno.equals(celda(copiadas, quien, suyos.get(0)))) {
					continue;
				}
				if (elegido == null || prioridad.compare(id, elegido) < 0) {
					elegido = id;
					diaDelElegido = suyos.get(0);
				}
			}
			if (elegido == null || prioridad.compare(elegido, quien) >= 0) {
				continue;
			}
			reemplazarCelda(copiadas, quien, domingo, turno);
			reemplazarCelda(copiadas, elegido, domingo, null);
			reemplazarCelda(copiadas, elegido, diaDelElegido, turno);
			reemplazarCelda(copiadas, quien, diaDelElegido, null);
			yaCambiados.add(quien);
			yaCambiados.add(elegido);
			log.debug("Semana del {}: el domingo libre rota según el historial", lunes);
		}
	}

	/** Turno en que más días trabaja la persona en la propuesta (o null si no trabaja). */
	private static Long turnoDeLaSemana(Long empleadoId, List<Asignacion> celdas) {
		Map<Long, Long> dias = celdas.stream().filter(a -> a.empleadoId().equals(empleadoId) && a.turnoId() != null)
				.collect(Collectors.groupingBy(Asignacion::turnoId, Collectors.counting()));
		return dias.entrySet().stream().max(Map.Entry.<Long, Long>comparingByValue()
				.thenComparing(Map.Entry.comparingByKey(Comparator.reverseOrder()))).map(Map.Entry::getKey)
				.orElse(null);
	}

	/** Turno de la celda (null si es descanso o no hay celda). */
	private static Long celda(List<Asignacion> celdas, Long empleadoId, LocalDate fecha) {
		for (Asignacion a : celdas) {
			if (a.empleadoId().equals(empleadoId) && a.fecha().equals(fecha)) {
				return a.turnoId();
			}
		}
		return null;
	}

	private static void reemplazarCelda(List<Asignacion> celdas, Long empleadoId, LocalDate fecha, Long turnoId) {
		celdas.removeIf(a -> a.empleadoId().equals(empleadoId) && a.fecha().equals(fecha));
		celdas.add(new Asignacion(fecha, empleadoId, turnoId));
	}

	/**
	 * Rotativos que ingresaron desde la semana anterior y no tenían fila en ella:
	 * cada día que están vigentes entran al turno (1 o 2) con menos gente en la
	 * propuesta; si empatan, al primero. Sin descanso: lo pone la encargada, y el
	 * aviso de descanso lo recuerda.
	 */
	private void agregarRotativosNuevos(LocalDate lunes, Map<Long, Empleado> empleados, Set<Long> conFilaAnterior,
			Long turno1, Long turno2, List<Asignacion> copiadas) {
		List<Empleado> nuevos = empleados.values().stream()
				.filter(e -> !e.isEsEncargada() && !conFilaAnterior.contains(e.getId())
						&& e.getFechaIngreso() != null && !e.getFechaIngreso().isBefore(lunes.minusDays(7))
						&& (e.vigenteEn(lunes) || e.vigenteEn(lunes.plusDays(6))))
				.sorted(Comparator.comparing(Empleado::getId)).toList();
		for (Empleado e : nuevos) {
			for (int d = 0; d < 7; d++) {
				LocalDate fecha = lunes.plusDays(d);
				if (!e.vigenteEn(fecha)) {
					continue;
				}
				long en1 = copiadas.stream().filter(a -> a.fecha().equals(fecha) && turno1.equals(a.turnoId()))
						.count();
				long en2 = copiadas.stream().filter(a -> a.fecha().equals(fecha) && turno2.equals(a.turnoId()))
						.count();
				copiadas.add(new Asignacion(fecha, e.getId(), en2 < en1 ? turno2 : turno1));
			}
			log.debug("Semana del {}: rotativo nuevo sin semana anterior, repartido por cobertura", lunes);
		}
	}

	/**
	 * Avisos de la semana para las celdas que se muestran (guardadas o todavía en
	 * pantalla). Solo informan: nada bloquea. Revisa cupos de cada turno, el medio
	 * turno fuera de viernes y sábado, personas sin turno ni descanso, y personas
	 * fuera de su vigencia.
	 */
	@Transactional(readOnly = true)
	public List<Aviso> avisos(LocalDate lunes, List<Asignacion> asignaciones) {
		if (lunes == null || lunes.getDayOfWeek() != DayOfWeek.MONDAY) {
			throw new RuntimeException("La semana debe empezar un lunes");
		}
		return avisos(lunes, asignaciones, clavesDobleTurno(lunes, lunes.plusDays(6)));
	}

	/**
	 * Igual, con los dobles turnos indicados (claves "fecha|empleadoId"): quien dobla cuenta en
	 * los cupos de los dos turnos completos, siempre que su celda siga en el primero.
	 */
	@Transactional(readOnly = true)
	public List<Aviso> avisos(LocalDate lunes, List<Asignacion> asignaciones, Set<String> dobles) {
		if (lunes == null || lunes.getDayOfWeek() != DayOfWeek.MONDAY) {
			throw new RuntimeException("La semana debe empezar un lunes");
		}
		List<Asignacion> celdas = asignaciones == null ? List.of() : asignaciones;
		Set<String> conDoble = dobles == null ? Set.of() : dobles;
		List<Turno> turnosDoble = turnosDelDoble();

		Map<Long, Empleado> empleados = empleadoService.listarTodos().stream()
				.collect(Collectors.toMap(Empleado::getId, e -> e));
		List<Turno> turnos = turnoService.listarActivos();

		List<Aviso> avisos = new ArrayList<>();
		List<Novedad> novedadesSemana = novedadService.listarEntre(lunes, lunes.plusDays(6));
		for (int i = 0; i < 7; i++) {
			LocalDate fecha = lunes.plusDays(i);
			List<Asignacion> delDia = celdas.stream().filter(a -> a.fecha().equals(fecha)).toList();
			boolean viernesOSabado = fecha.getDayOfWeek() == DayOfWeek.FRIDAY
					|| fecha.getDayOfWeek() == DayOfWeek.SATURDAY;

			// Cupos por turno
			for (Turno t : turnos) {
				long n = delDia.stream().filter(a -> t.getId().equals(a.turnoId())).count();
				if (turnosDoble.size() == 2 && t.getId().equals(turnosDoble.get(1).getId())) {
					Long primero = turnosDoble.get(0).getId();
					n += delDia.stream().filter(a -> primero.equals(a.turnoId())
							&& conDoble.contains(a.fecha() + "|" + a.empleadoId())).count();
				}
				boolean esMedio = ETIQUETA_MEDIO.equals(t.getEtiqueta());
				boolean refuerzo = !esMedio && t.isRefuerzoRecaudo() && esDiaRecaudo(fecha);
				long esperado = (esMedio && !viernesOSabado) ? 0 : t.getCupos() + (refuerzo ? 1 : 0);
				if (n > esperado) {
					if (esMedio && !viernesOSabado) {
						avisos.add(new Aviso(fecha, t.getNombre() + " asignado fuera de viernes y sábado"));
					} else {
						avisos.add(new Aviso(fecha,
								"Sobra gente en " + t.getNombre() + ": hay " + n + " y los cupos son " + esperado));
					}
				} else if (n < esperado) {
					if (refuerzo && n == esperado - 1) {
						avisos.add(new Aviso(fecha, "Día de recaudo: falta el refuerzo en " + t.getNombre()
								+ " (hay " + n + " de " + esperado + ")"));
					} else if (!(esMedio && empleados.values().stream()
							.anyMatch(e -> tieneNovedadQueQuitaTurno(novedadesSemana, e.getId(), fecha)))) {
						avisos.add(
								new Aviso(fecha, "Falta gente en " + t.getNombre() + ": hay " + n + " de " + esperado));
					}
				}
			}

			// Vigentes ese día sin turno ni descanso
			List<Long> conCelda = delDia.stream().map(Asignacion::empleadoId).toList();
			String sinAsignar = empleados.values().stream()
					.filter(e -> e.vigenteEn(fecha) && !conCelda.contains(e.getId())
							&& !tieneNovedadQueQuitaTurno(novedadesSemana, e.getId(), fecha))
					.map(Empleado::getNombre).sorted(String.CASE_INSENSITIVE_ORDER).collect(Collectors.joining(", "));
			if (!sinAsignar.isEmpty()) {
				avisos.add(new Aviso(fecha, "Sin turno ni descanso: " + sinAsignar));
			}

			// Asignados fuera de su vigencia (antes de ingresar o después de retirarse)
			for (Asignacion a : delDia) {
				Empleado e = empleados.get(a.empleadoId());
				if (e == null) {
					log.warn("Asignación con un empleado que no existe");
					continue;
				}
				if (!e.vigenteEn(fecha)) {
					avisos.add(new Aviso(fecha, e.getNombre() + " no está vigente el " + fecha.format(FORMATO_DIA)
							+ " (revise su ingreso o retiro)"));
				}
			}

			// Incapacidad, vacaciones, permiso o falta de alguien que tiene turno ese día
			for (Asignacion a : delDia) {
				if (a.turnoId() == null) {
					continue;
				}
				for (Novedad n : novedadesSemana) {
					if (!n.getEmpleado().getId().equals(a.empleadoId()) || fecha.isBefore(n.getFechaDesde())
							|| fecha.isAfter(n.getFechaHasta())) {
						continue;
					}
					TipoNovedad tipo = TipoNovedad.deNombre(n.getTipo());
					if (tipo != null && tipo.impideTrabajar()) {
						avisos.add(new Aviso(fecha,
								n.getEmpleado().getNombre() + " tiene " + tipo.getEtiqueta().toLowerCase() + " el "
										+ fecha.format(FORMATO_DIA) + " y está asignado a un turno"));
					}
				}
			}
		}
		avisosDescanso(lunes, celdas, empleados, novedadesSemana, avisos);
		log.debug("Avisos de la semana del {}: {}", lunes, avisos.size());
		return avisos;
	}

	/**
	 * True si la persona tiene incapacidad, vacaciones, permiso o falta ese día (no
	 * trabaja por una razón conocida).
	 */
	private boolean tieneNovedadQueQuitaTurno(List<Novedad> novedades, Long empleadoId, LocalDate fecha) {
		for (Novedad n : novedades) {
			if (!n.getEmpleado().getId().equals(empleadoId) || fecha.isBefore(n.getFechaDesde())
					|| fecha.isAfter(n.getFechaHasta())) {
				continue;
			}
			TipoNovedad tipo = TipoNovedad.deNombre(n.getTipo());
			if (tipo != null && tipo.impideTrabajar()) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Novedades de la semana por persona y día, para marcar celdas en el Ingreso
	 * rápido. Clave: "fecha|empleadoId" (la misma forma que usa guardarSemana). En
	 * un cambio de turno se marcan las dos personas. Solo lee: no guarda nada.
	 */
	@Transactional(readOnly = true)
	public Map<String, List<Novedad>> novedadesDeSemana(LocalDate lunes) {
		if (lunes == null || lunes.getDayOfWeek() != DayOfWeek.MONDAY) {
			throw new RuntimeException("La semana debe empezar un lunes");
		}
		LocalDate domingo = lunes.plusDays(6);
		Map<String, List<Novedad>> resultado = new HashMap<>();
		for (Novedad n : novedadService.listarEntre(lunes, domingo)) {
			LocalDate ini = n.getFechaDesde().isBefore(lunes) ? lunes : n.getFechaDesde();
			LocalDate fin = n.getFechaHasta().isAfter(domingo) ? domingo : n.getFechaHasta();
			for (LocalDate dia = ini; !dia.isAfter(fin); dia = dia.plusDays(1)) {
				resultado.computeIfAbsent(dia + "|" + n.getEmpleado().getId(), k -> new ArrayList<>()).add(n);
				if (n.getEmpleado2() != null) {
					resultado.computeIfAbsent(dia + "|" + n.getEmpleado2().getId(), k -> new ArrayList<>()).add(n);
				}
			}
		}
		log.debug("Novedades de la semana del {}: {} celdas marcadas", lunes, resultado.size());
		return resultado;
	}

	/** Alguien con novedad que afecta el turno ese día, y quién podría cubrirlo. */
	public record CoberturaNovedad(LocalDate fecha, Long empleadoId, String tipo, Long turnoId, List<Long> candidatos,
			Long propuestoId) {
	}

	private static final Set<String> TIPOS_QUE_AFECTAN = Set.of("INCAPACIDAD", "VACACIONES", "PERMISO", "FALTA");

	/**
	 * Tipo de novedad que le quita el turno a esa persona ese día, o null si no
	 * tiene ninguna.
	 */
	private String tipoQueAfecta(Map<String, List<Novedad>> novedades, LocalDate fecha, Long empleadoId) {
		List<Novedad> delDia = novedades.get(fecha + "|" + empleadoId);
		if (delDia == null) {
			return null;
		}
		for (Novedad n : delDia) {
			if (n.getTipo() != null && TIPOS_QUE_AFECTAN.contains(n.getTipo())) {
				return n.getTipo();
			}
		}
		return null;
	}

	/**
	 * Para cada persona asignada a un turno que tenga incapacidad, vacaciones,
	 * permiso o falta ese día, propone quién la cubre: alguien que descansa ese día
	 * (primero rotativos, las encargadas de último). Solo calcula sobre las celdas
	 * recibidas: no guarda nada.
	 */
	@Transactional(readOnly = true)
	public List<CoberturaNovedad> proponerCoberturaNovedades(LocalDate lunes, List<Asignacion> asignaciones) {
		if (lunes == null || lunes.getDayOfWeek() != DayOfWeek.MONDAY) {
			throw new RuntimeException("La semana debe empezar un lunes");
		}
		List<Asignacion> celdas = asignaciones == null ? List.of() : asignaciones;
		Map<String, List<Novedad>> novedades = novedadesDeSemana(lunes);
		Map<Long, Empleado> empleados = empleadoService.listarTodos().stream()
				.collect(Collectors.toMap(Empleado::getId, e -> e));
		List<CoberturaNovedad> resultado = new ArrayList<>();

		Long medioId = turnoService.listarActivos().stream().filter(t -> ETIQUETA_MEDIO.equals(t.getEtiqueta()))
				.map(Turno::getId).findFirst().orElse(null);

		for (int d = 0; d < 7; d++) {
			LocalDate fecha = lunes.plusDays(d);
			List<Long> candidatos = new ArrayList<>();
			for (Asignacion a : celdas) {
				if (a.fecha().equals(fecha) && a.esDescanso() && empleados.containsKey(a.empleadoId())
						&& tipoQueAfecta(novedades, fecha, a.empleadoId()) == null) {
					candidatos.add(a.empleadoId());
				}
			}
			candidatos.sort(Comparator.comparing((Long id) -> empleados.get(id).isEsEncargada())
					.thenComparing(id -> empleados.get(id).getNombre(), String.CASE_INSENSITIVE_ORDER));

			// Viernes y sábado nadie descansa: primero propone a quien está en el medio
			// turno
			if (d == 4 || d == 5) {
				List<Long> delMedio = new ArrayList<>();
				for (Asignacion a : celdas) {
					if (a.fecha().equals(fecha) && medioId != null && medioId.equals(a.turnoId())
							&& empleados.containsKey(a.empleadoId())
							&& tipoQueAfecta(novedades, fecha, a.empleadoId()) == null) {
						delMedio.add(a.empleadoId());
					}
				}
				candidatos.addAll(0, delMedio);
				log.debug("Cobertura del {}: {} candidatos del medio turno", fecha, delMedio.size());
			}

			List<Long> usados = new ArrayList<>();
			for (Asignacion a : celdas) {
				if (!a.fecha().equals(fecha) || a.esDescanso()) {
					continue;
				}
				String tipo = tipoQueAfecta(novedades, fecha, a.empleadoId());
				if (tipo == null) {
					continue;
				}
				Long propuesto = null;
				for (Long c : candidatos) {
					if (!usados.contains(c)) {
						propuesto = c;
						break;
					}
				}
				if (propuesto != null) {
					usados.add(propuesto);
				}
				resultado.add(new CoberturaNovedad(fecha, a.empleadoId(), tipo, a.turnoId(),
						new ArrayList<>(candidatos), propuesto));
			}
		}
		log.debug("Cobertura de novedades de la semana del {}: {} cambios propuestos", lunes, resultado.size());
		return resultado;
	}
	// ====================== INTERCAMBIO DE DESCANSOS ======================

	/**
	 * Intercambio entre una encargada sin descanso y el rotativo que descansa el
	 * domingo. La encargada pasa a Des el domingo y trabaja el día sobrante con
	 * turnoEncargadaSobrante. El rotativo pasa a Des el día sobrante y el domingo
	 * toma turnoRotativoDomingo (el que tenía la encargada).
	 */
	public record IntercambioDescanso(Long encargadaId, Long rotativoId, LocalDate diaSobrante, LocalDate domingo,
			Long turnoEncargadaSobrante, Long turnoRotativoDomingo) {
	}

	/** propuesta null = no hay intercambio; mensaje dice por qué. */
	public record ResultadoIntercambio(IntercambioDescanso propuesta, String mensaje) {
	}

	private record HistorialDomingo(LocalDate ultimo, int total) {
	}

	private static final HistorialDomingo SIN_HISTORIAL = new HistorialDomingo(null, 0);

	private static ResultadoIntercambio sinIntercambio(String mensaje) {
		return new ResultadoIntercambio(null, mensaje);
	}

	/**
	 * Último domingo descansado y total de domingos, por empleado, antes de la
	 * fecha.
	 */
	private Map<Long, HistorialDomingo> historialDomingos(LocalDate antesDe) {
		Map<Long, LocalDate> ultimo = new HashMap<>();
		Map<Long, Integer> total = new HashMap<>();
		for (Descanso ds : descansoRepository.findAll()) {
			if (ds.getFecha().getDayOfWeek() != DayOfWeek.SUNDAY || !ds.getFecha().isBefore(antesDe)) {
				continue;
			}
			Long id = ds.getEmpleado().getId();
			ultimo.merge(id, ds.getFecha(), (a, b) -> a.isAfter(b) ? a : b);
			total.merge(id, 1, Integer::sum);
		}
		Map<Long, HistorialDomingo> resultado = new HashMap<>();
		for (Map.Entry<Long, LocalDate> en : ultimo.entrySet()) {
			resultado.put(en.getKey(), new HistorialDomingo(en.getValue(), total.get(en.getKey())));
		}
		return resultado;
	}

	/**
	 * Orden de prioridad para descansar el domingo: primero quien nunca ha
	 * descansado un domingo, luego quien lleva más tiempo (último domingo más
	 * antiguo), luego quien ha descansado menos domingos y por último el id menor.
	 * Lo usan el aviso E y el botón de intercambio para que nunca se contradigan.
	 */
	private Comparator<Long> prioridadDomingo(Map<Long, HistorialDomingo> hist) {
		return (x, y) -> {
			HistorialDomingo hx = hist.getOrDefault(x, SIN_HISTORIAL);
			HistorialDomingo hy = hist.getOrDefault(y, SIN_HISTORIAL);
			if (hx.ultimo() == null && hy.ultimo() != null) {
				return -1;
			}
			if (hx.ultimo() != null && hy.ultimo() == null) {
				return 1;
			}
			if (hx.ultimo() != null) {
				int c = hx.ultimo().compareTo(hy.ultimo());
				if (c != 0) {
					return c;
				}
			}
			int c = Integer.compare(hx.total(), hy.total());
			return c != 0 ? c : x.compareTo(y);
		};
	}

	/** Texto corto del último domingo descansado, para los avisos. */
	private static String textoUltimoDomingo(HistorialDomingo h) {
		if (h.ultimo() == null) {
			return "nunca ha descansado domingo";
		}
		return String.format("%02d/%02d/%d (%d en total)", h.ultimo().getDayOfMonth(), h.ultimo().getMonthValue(),
				h.ultimo().getYear(), h.total());
	}

	/**
	 * Propone el intercambio de descansos de la semana. Solo calcula sobre las
	 * celdas recibidas: no guarda nada. Si no aplica, devuelve el motivo.
	 */
	@Transactional(readOnly = true)
	public ResultadoIntercambio proponerIntercambio(LocalDate lunes, List<Asignacion> asignaciones) {
		if (lunes == null || lunes.getDayOfWeek() != DayOfWeek.MONDAY) {
			throw new RuntimeException("La semana debe empezar un lunes");
		}
		List<Asignacion> celdas = asignaciones == null ? List.of() : asignaciones;
		Map<String, List<Novedad>> novedades = novedadesDeSemana(lunes);
		List<Empleado> vigentes = empleadoService.listarTodos().stream()
				.filter(e -> e.vigenteEn(lunes) && e.vigenteEn(lunes.plusDays(6)))
				.sorted(Comparator.comparing(Empleado::getId)).toList();

		Map<Long, Asignacion[]> filas = new HashMap<>();
		for (Empleado e : vigentes) {
			filas.put(e.getId(), new Asignacion[7]);
		}
		for (Asignacion a : celdas) {
			Asignacion[] fila = filas.get(a.empleadoId());
			int d = (int) (a.fecha().toEpochDay() - lunes.toEpochDay());
			if (fila != null && d >= 0 && d <= 6) {
				fila[d] = a;
			}
		}
		for (Empleado e : vigentes) {
			for (int d = 0; d < 7; d++) {
				if (filas.get(e.getId())[d] == null) {
					log.debug("Intercambio omitido: celda vacía de empleado #{} el día {}", e.getId(), d);
					return sinIntercambio(
							"La semana está incompleta: complete todas las celdas antes de sugerir el intercambio.");
				}
			}
		}

		// Encargadas sin ningún descanso y sin novedad que quite turno
		List<Empleado> sinDescanso = new ArrayList<>();
		for (Empleado e : vigentes) {
			if (!e.isEsEncargada()) {
				continue;
			}
			boolean descansa = false;
			boolean novedad = false;
			for (int d = 0; d < 7; d++) {
				if (filas.get(e.getId())[d].esDescanso()) {
					descansa = true;
				}
				if (tipoQueAfecta(novedades, lunes.plusDays(d), e.getId()) != null) {
					novedad = true;
				}
			}
			if (!descansa && !novedad) {
				sinDescanso.add(e);
			}
		}
		if (sinDescanso.isEmpty()) {
			return sinIntercambio("Ninguna encargada está sin descanso esta semana: no hay nada que intercambiar.");
		}

		// Días de lunes a jueves en los que nadie descansa
		List<Integer> diasSobrantes = new ArrayList<>();
		for (int d = 0; d < 4; d++) {
			boolean alguien = false;
			for (Empleado e : vigentes) {
				if (filas.get(e.getId())[d].esDescanso()) {
					alguien = true;
				}
			}
			if (!alguien) {
				diasSobrantes.add(d);
			}
		}
		if (diasSobrantes.isEmpty()) {
			return sinIntercambio("No hay un día de lunes a jueves sin descanso: nada que intercambiar.");
		}
		if (diasSobrantes.size() > 1 && sinDescanso.size() == 1) {
			return sinIntercambio("Hay más de un día de lunes a jueves sin descanso: ajústelo a mano.");
		}

		// Quién descansa el domingo
		List<Empleado> enDomingo = new ArrayList<>();
		for (Empleado e : vigentes) {
			if (filas.get(e.getId())[6].esDescanso()) {
				enDomingo.add(e);
			}
		}
		if (enDomingo.size() != 1) {
			return sinIntercambio("El domingo descansan " + enDomingo.size()
					+ " personas: el intercambio solo aplica con una. Ajústelo a mano.");
		}
		Empleado rot = enDomingo.get(0);
		if (rot.isEsEncargada()) {
			return sinIntercambio("El domingo ya lo tiene " + rot.getNombre() + ": no se propone intercambio.");
		}

		// Si las dos encargadas están sin descanso, decide el historial de domingos
		Empleado enc = sinDescanso.get(0);
		if (sinDescanso.size() > 1) {
			Map<Long, HistorialDomingo> hist = historialDomingos(lunes);
			Comparator<Long> prioridad = prioridadDomingo(hist);
			for (Empleado c : sinDescanso) {
				if (prioridad.compare(c.getId(), enc.getId()) < 0) {
					enc = c;
				}
			}
			log.debug("Intercambio: las dos encargadas sin descanso, el historial elige a empleado #{}", enc.getId());
		}

		int x = diasSobrantes.get(0);
		LocalDate diaX = lunes.plusDays(x);
		LocalDate domingo = lunes.plusDays(6);
		if (tipoQueAfecta(novedades, diaX, rot.getId()) != null
				|| tipoQueAfecta(novedades, domingo, rot.getId()) != null) {
			return sinIntercambio(rot.getNombre() + " tiene una novedad que le quita el turno: ajústelo a mano.");
		}

		// Turno de la encargada el día sobrante: el que deje los cupos 2+2
		Long turnoEncX = filas.get(enc.getId())[x].turnoId();
		Long turnoRotX = filas.get(rot.getId())[x].turnoId();
		Long turnoEncDomingo = filas.get(enc.getId())[6].turnoId();
		Long nuevoX = turnoEncX;
		if (turnoEncX != null && turnoRotX != null && !turnoEncX.equals(turnoRotX)) {
			int nEnc = 0;
			int nRot = 0;
			for (Empleado o : vigentes) {
				if (o.getId().equals(enc.getId()) || o.getId().equals(rot.getId())) {
					continue;
				}
				Long t = filas.get(o.getId())[x].turnoId();
				if (turnoEncX.equals(t)) {
					nEnc++;
				} else if (turnoRotX.equals(t)) {
					nRot++;
				}
			}
			if (nRot < nEnc) {
				nuevoX = turnoRotX;
			}
		}
		log.debug("Intercambio propuesto en la semana del {}: empleados #{} y #{}, día sobrante {}", lunes, enc.getId(),
				rot.getId(), diaX);
		return new ResultadoIntercambio(
				new IntercambioDescanso(enc.getId(), rot.getId(), diaX, domingo, nuevoX, turnoEncDomingo), "");
	}

	// ====================== PARTE 3: GUARDAR SEMANA ======================

	/**
	 * Guarda la semana completa en una sola transacción. Borra programacion,
	 * descanso y encargada_semana de esos 7 días y los recrea. Devuelve cuántas
	 * cosas cambiaron (0 = no se tocó nada). Audita un resumen de lo que cambió, no
	 * una línea por celda.
	 */
	@RequierePermiso(Ventana.TURNOS)
	public int guardarSemana(LocalDate lunes, List<Asignacion> asignaciones, Map<Long, Long> encargadas) {
		if (lunes == null || lunes.getDayOfWeek() != DayOfWeek.MONDAY) {
			throw new RuntimeException("La semana debe empezar un lunes");
		}
		List<Asignacion> celdas = asignaciones == null ? List.of() : asignaciones;
		Map<Long, Long> encargadasNuevas = encargadas == null ? Map.of() : encargadas;
		LocalDate domingo = lunes.plusDays(6);
		Set<LocalDate> festivosSemana = festivoService.fechasEntre(lunes, domingo);

		Map<Long, Empleado> empleados = empleadoService.listarTodos().stream()
				.collect(Collectors.toMap(Empleado::getId, e -> e));
		Map<Long, Turno> turnos = turnoService.listarTodos().stream().collect(Collectors.toMap(Turno::getId, t -> t));

		// Lo que hay guardado hoy
		List<Programacion> progAntes = programacionRepository
				.findByFechaBetweenOrderByFechaAscTurnoOrdenAscPosicionAsc(lunes, domingo);
		List<Descanso> descAntes = descansoRepository.findByFechaBetweenOrderByFechaAsc(lunes, domingo);
		List<EncargadaSemana> encAntes = encargadaSemanaRepository.deSemana(lunes);

		// Estado anterior: clave "fecha|empleado" -> id del turno, o "D" si descansaba
		Map<String, String> antes = new HashMap<>();
		Map<String, Programacion> progPorClave = new HashMap<>();
		for (Programacion p : progAntes) {
			String clave = p.getFecha() + "|" + p.getEmpleado().getId();
			antes.put(clave, String.valueOf(p.getTurno().getId()));
			progPorClave.put(clave, p);
		}
		for (Descanso d : descAntes) {
			antes.put(d.getFecha() + "|" + d.getEmpleado().getId(), "D");
		}

		// Validación de lo que llega. Los avisos de cobertura no bloquean, esto sí
		Map<String, String> despues = new HashMap<>();
		for (Asignacion a : celdas) {
			if (a.fecha() == null || a.fecha().isBefore(lunes) || a.fecha().isAfter(domingo)) {
				throw new RuntimeException("Hay una celda con una fecha fuera de la semana");
			}
			Empleado e = empleados.get(a.empleadoId());
			if (e == null) {
				throw new RuntimeException("Hay una celda con un empleado que no existe");
			}
			String clave = a.fecha() + "|" + a.empleadoId();
			if (despues.containsKey(clave)) {
				log.warn("No se guardó la semana: una persona repetida el mismo día");
				throw new RuntimeException(e.getNombre() + " está repetido el " + a.fecha().format(FORMATO_DIA)
						+ ": una persona solo puede tener una celda por día");
			}
			if (a.turnoId() != null) {
				Turno t = turnos.get(a.turnoId());
				if (t == null) {
					throw new RuntimeException("Hay una celda con un turno que no existe");
				}
				// Un turno inactivo no se ofrece de nuevo, pero la celda que ya lo tenía se
				// conserva
				if (!t.isActivo() && !String.valueOf(t.getId()).equals(antes.get(clave))) {
					throw new RuntimeException("El turno " + t.getNombre() + " está inactivo");
				}
			}
			despues.put(clave, a.turnoId() == null ? "D" : String.valueOf(a.turnoId()));
		}
		for (Map.Entry<Long, Long> en : encargadasNuevas.entrySet()) {
			if (!turnos.containsKey(en.getKey()) || !empleados.containsKey(en.getValue())) {
				throw new RuntimeException("La encargada indicada para un turno no es válida");
			}
		}

		// Qué cambió (antes contra después)
		Map<Long, Long> encargadasAntes = new HashMap<>();
		for (EncargadaSemana es : encAntes) {
			encargadasAntes.put(es.getTurno().getId(), es.getEmpleado().getId());
		}
		Set<String> claves = new HashSet<>(antes.keySet());
		claves.addAll(despues.keySet());
		List<String> detalles = new ArrayList<>();
		for (String clave : claves.stream().sorted().toList()) {
			String a = antes.get(clave);
			String d = despues.get(clave);
			if (Objects.equals(a, d)) {
				continue;
			}
			String[] partes = clave.split("\\|");
			LocalDate fecha = LocalDate.parse(partes[0]);
			Empleado e = empleados.get(Long.parseLong(partes[1]));
			String nombre = e == null ? "?" : e.getNombre();
			detalles.add(fecha.format(FORMATO_DIA) + " " + nombre + ": " + etiquetaCelda(a, turnos) + "→"
					+ etiquetaCelda(d, turnos));
		}
		for (Turno t : turnos.values()) {
			Long ea = encargadasAntes.get(t.getId());
			Long en = encargadasNuevas.get(t.getId());
			if (!Objects.equals(ea, en)) {
				detalles.add(
						"Encargada " + t.getNombre() + ": " + nombreDe(ea, empleados) + "→" + nombreDe(en, empleados));
			}
		}
		if (detalles.isEmpty()) {
			log.info("Semana sin cambios: no se guardó nada");
			return 0;
		}

		// Agrupa a quienes trabajan por día y turno, y numera la posición (encargada
		// primero)
		Map<String, List<Asignacion>> porDiaYTurno = new LinkedHashMap<>();
		for (Asignacion a : celdas) {
			if (a.turnoId() != null) {
				porDiaYTurno.computeIfAbsent(a.fecha() + "|" + a.turnoId(), k -> new ArrayList<>()).add(a);
			}
		}

		// Borra lo anterior. El flush va antes de crear: Hibernate hace los INSERT
		// antes que los
		// DELETE, y con UNIQUE (fecha, empleado) chocaría al recrear la misma fila
		programacionRepository.deleteAll(progAntes);
		descansoRepository.deleteAll(descAntes);
		encargadaSemanaRepository.deleteAll(encAntes);
		programacionRepository.flush();
		descansoRepository.flush();
		encargadaSemanaRepository.flush();

		for (List<Asignacion> grupo : porDiaYTurno.values()) {
			Long turnoId = grupo.get(0).turnoId();
			Turno turno = turnos.get(turnoId);
			Long encargadaDelTurno = encargadasNuevas.get(turnoId);
			grupo.sort(Comparator
					.comparingInt((Asignacion a) -> rangoEnTurno(a.empleadoId(), encargadaDelTurno, empleados))
					.thenComparing(a -> empleados.get(a.empleadoId()).getNombre(), String.CASE_INSENSITIVE_ORDER));
			int posicion = 1;
			for (Asignacion a : grupo) {
				Programacion p = new Programacion();
				p.setFecha(a.fecha());
				p.setTurno(turno);
				p.setEmpleado(empleados.get(a.empleadoId()));
				p.setPosicion(posicion++);
				// Si seguía en el mismo turno se conservan sus horas (pudieron ajustarse ese
				// día)
				Programacion previa = progPorClave.get(a.fecha() + "|" + a.empleadoId());
				if (previa != null && previa.getTurno().getId().equals(turnoId)) {
					p.setHoraEntrada(previa.getHoraEntrada());
					p.setHoraSalida(previa.getHoraSalida());
				} else {
					// Horario del turno para ese día: el especial (sábado, domingo o festivo) o el
					// base
					HorarioEspecialService.Horario horario = horarioEspecialService.horarioDelDia(turno, a.fecha(),
							festivosSemana.contains(a.fecha()));
					p.setHoraEntrada(horario.inicio());
					p.setHoraSalida(horario.fin());
				}
				programacionRepository.save(p);
			}
		}
		for (Asignacion a : celdas) {
			if (a.turnoId() == null) {
				Descanso d = new Descanso();
				d.setFecha(a.fecha());
				d.setEmpleado(empleados.get(a.empleadoId()));
				descansoRepository.save(d);
			}
		}
		for (Map.Entry<Long, Long> en : encargadasNuevas.entrySet()) {
			EncargadaSemana es = new EncargadaSemana();
			es.setLunes(lunes);
			es.setTurno(turnos.get(en.getKey()));
			es.setEmpleado(empleados.get(en.getValue()));
			encargadaSemanaRepository.save(es);
		}

		int cambios = detalles.size();
		String resumen = "Semana del " + lunes.format(Formatos.FECHA) + ": " + cambios
				+ (cambios == 1 ? " cambio. " : " cambios. ") + String.join("; ", detalles);
		if (resumen.length() > 500) {
			resumen = resumen.substring(0, 497) + "...";
		}
		auditoriaService.registrarCambio("GUARDAR_SEMANA", resumen);
		log.info("Semana guardada: {} cambios", cambios);
		log.debug("Semana del {} guardada: {} celdas", lunes, celdas.size());
		return cambios;
	}

	/** Una hora guardada que cambiaría al recalcular la semana. */
	public record CambioHora(Long programacionId, LocalDate fecha, String empleado, String turno,
			LocalTime entradaActual, LocalTime salidaActual, LocalTime entradaNueva, LocalTime salidaNueva) {
		public String texto() {
			return fecha.format(DateTimeFormatter.ofPattern("dd/MM")) + " " + empleado + " (" + turno + "): "
					+ entradaActual + "-" + salidaActual + " → " + entradaNueva + "-" + salidaNueva;
		}
	}

	/**
	 * Lista, sin cambiar nada, las filas guardadas de la semana cuyas horas no
	 * coinciden con el horario del día (base, sábado o domingo o festivo). El medio
	 * turno no se revisa.
	 */
	@Transactional(readOnly = true)
	public List<CambioHora> previsualizarRecalculo(LocalDate lunes) {
		if (lunes == null || lunes.getDayOfWeek() != DayOfWeek.MONDAY) {
			throw new RuntimeException("La semana debe empezar un lunes");
		}
		List<CambioHora> cambios = cambiosDeHorario(lunes, lunes.plusDays(6), null);
		log.debug("Vista previa de recálculo de la semana del {}: {} filas cambiarían", lunes, cambios.size());
		return cambios;
	}

	/**
	 * Filas guardadas de un turno, entre dos fechas, cuyo horario ya no es el del
	 * turno (por ejemplo, después de cambiarle el horario). No guarda nada.
	 */
	@Transactional(readOnly = true)
	public List<CambioHora> previsualizarRecalculoTurno(Long turnoId, LocalDate desde, LocalDate hasta) {
		if (turnoId == null || desde == null || hasta == null || hasta.isBefore(desde)) {
			throw new RuntimeException("Turno o fechas no válidos");
		}
		return cambiosDeHorario(desde, hasta, turnoId);
	}

	/**
	 * Pone el horario actual del turno en sus filas guardadas entre dos fechas. Las
	 * filas de otros turnos no se tocan. Deja un solo registro en el Registro de
	 * cambios.
	 */
	@Transactional
	@RequierePermiso(Ventana.TURNOS)
	public int recalcularHorasTurno(Long turnoId, LocalDate desde, LocalDate hasta) {
		List<CambioHora> cambios = previsualizarRecalculoTurno(turnoId, desde, hasta);
		if (cambios.isEmpty()) {
			return 0;
		}
		for (CambioHora c : cambios) {
			Programacion p = programacionRepository.findById(c.programacionId()).orElseThrow(
					() -> new RuntimeException("Una fila ya no existe; intenta de nuevo"));
			p.setHoraEntrada(c.entradaNueva());
			p.setHoraSalida(c.salidaNueva());
			programacionRepository.save(p);
		}
		DateTimeFormatter f = Formatos.FECHA;
		String resumen = cambios.get(0).turno() + " desde el " + desde.format(f) + ": " + cambios.size()
				+ (cambios.size() == 1 ? " horario actualizado. " : " horarios actualizados. ")
				+ cambios.stream().map(CambioHora::texto).collect(Collectors.joining("; "));
		if (resumen.length() > 500) {
			resumen = resumen.substring(0, 497) + "...";
		}
		auditoriaService.registrarCambio("RECALCULAR_HORAS", resumen);
		log.info("Horario del turno actualizado en {} filas", cambios.size());
		return cambios.size();
	}

	private List<CambioHora> cambiosDeHorario(LocalDate desde, LocalDate hasta, Long soloTurnoId) {
		Set<LocalDate> festivosSemana = festivoService.fechasEntre(desde, hasta);
		List<Turno> turnosDoble = turnosDelDoble();
		List<CambioHora> cambios = new ArrayList<>();
		for (Programacion p : programacionRepository.findByFechaBetweenOrderByFechaAscTurnoOrdenAscPosicionAsc(desde,
				hasta)) {
			Turno turno = p.getTurno();
			// El doble turno tiene a propósito el horario de los dos turnos: el recálculo no lo toca
			if (esDobleTurno(p, turnosDoble, festivosSemana.contains(p.getFecha()))) {
				continue;
			}
			if (soloTurnoId != null && !soloTurnoId.equals(turno.getId())) {
				continue;
			}
			if ("½".equals(turno.getEtiqueta())) {
				continue;
			}
			HorarioEspecialService.Horario h = horarioEspecialService.horarioDelDia(turno, p.getFecha(),
					festivosSemana.contains(p.getFecha()));
			if (Objects.equals(h.inicio(), p.getHoraEntrada()) && Objects.equals(h.fin(), p.getHoraSalida())) {
				continue;
			}
			cambios.add(new CambioHora(p.getId(), p.getFecha(), p.getEmpleado().getNombre(), turno.getNombre(),
					p.getHoraEntrada(), p.getHoraSalida(), h.inicio(), h.fin()));
		}
		return cambios;
	}

	/**
	 * Aplica el recálculo a la semana en una sola transacción. Devuelve cuántas
	 * filas cambió.
	 */
	@RequierePermiso(Ventana.TURNOS)
	public int recalcularHoras(LocalDate lunes) {
		List<CambioHora> cambios = previsualizarRecalculo(lunes);
		if (cambios.isEmpty()) {
			log.info("Recálculo de horas: nada que cambiar");
			return 0;
		}
		for (CambioHora c : cambios) {
			Programacion p = programacionRepository.findById(c.programacionId()).orElseThrow(
					() -> new RuntimeException("Una fila de la semana ya no existe; abre la semana de nuevo"));
			p.setHoraEntrada(c.entradaNueva());
			p.setHoraSalida(c.salidaNueva());
			programacionRepository.save(p);
		}
		String resumen = "Semana del " + lunes.format(Formatos.FECHA) + ": " + cambios.size()
				+ (cambios.size() == 1 ? " horario recalculado. " : " horarios recalculados. ")
				+ cambios.stream().map(CambioHora::texto).collect(Collectors.joining("; "));
		if (resumen.length() > 500) {
			resumen = resumen.substring(0, 497) + "...";
		}
		auditoriaService.registrarCambio("RECALCULAR_HORAS", resumen);
		log.info("Horas recalculadas: {} filas", cambios.size());
		log.debug("Recálculo de la semana del {} aplicado", lunes);
		return cambios.size();
	}
	

    // ====================== QUINCENAS CERRADAS (DEC-016) ======================

    /**
     * Aviso para quien va a cambiar turnos u horas en esas fechas: nombra cada quincena que ya
     * terminó antes de {@code hoy} (la 1 termina el 15; la 2, el último día del mes). Devuelve null
     * si ninguna. No mira la base ni la nómina: es solo por fecha y no bloquea.
     */
    public static String avisoQuincenasCerradas(Collection<LocalDate> fechas, LocalDate hoy) {
        SortedSet<LocalDate> finesCerrados = finesQuincenasCerradas(fechas, hoy);
        if (finesCerrados.isEmpty()) {
            return null;
        }
        List<String> lineas = new ArrayList<>();
        for (LocalDate fin : finesCerrados) {
            lineas.add("• " + nombreQuincena(fin));
        }
        log.debug("Cambio en {} quincena(s) ya terminada(s)", lineas.size());
        return String.join("\n", lineas);
    }

    /** Último día de cada quincena tocada por esas fechas que ya terminó antes de hoy, en orden. */
    public static SortedSet<LocalDate> finesQuincenasCerradas(Collection<LocalDate> fechas,
            LocalDate hoy) {
        TreeSet<LocalDate> fines = new TreeSet<>();
        if (fechas == null || hoy == null) {
            return fines;
        }
        for (LocalDate f : fechas) {
            if (f == null) {
                continue;
            }
            LocalDate fin = f.getDayOfMonth() <= 15 ? f.withDayOfMonth(15) : YearMonth.from(f).atEndOfMonth();
            if (fin.isBefore(hoy)) {
                fines.add(fin);
            }
        }
        return fines;
    }

    /** "Quincena del 1 al 15 de diciembre de 2026", a partir del último día de la quincena. */
    public static String nombreQuincena(LocalDate fin) {
        String desde = fin.getDayOfMonth() == 15 ? "1" : "16";
        String mes = fin.getMonth().getDisplayName(TextStyle.FULL, new Locale("es", "CO"));
        return "Quincena del " + desde + " al " + fin.getDayOfMonth() + " de " + mes + " de " + fin.getYear();
    }

    // ====================== EDITAR UN DÍA (horas reales) ======================

    private static final int MAX_MOTIVO = 200;

    /** Más de 12 horas seguidas: la pantalla avisa, pero no bloquea. */
    public static final int MINUTOS_AVISO = 12 * 60;

    /** Minutos entre entrada y salida. Si la salida es menor, termina al día siguiente (17:00 a 00:30 = 7 h 30). */
    public static int minutosTrabajados(LocalTime entrada, LocalTime salida) {
        int minutos = (salida.toSecondOfDay() - entrada.toSecondOfDay()) / 60;
        return minutos <= 0 ? minutos + 24 * 60 : minutos;
    }

    /**
     * Cambia las horas reales de una persona en un día (no cambia el turno). Devuelve false si no había nada
     * que cambiar. El motivo es opcional y solo va al Registro de cambios.
     */
    @RequierePermiso(Ventana.TURNOS)
    public boolean editarHorasDia(Long programacionId, LocalTime entrada, LocalTime salida, String motivo) {
        if (entrada == null || salida == null) {
            throw new RuntimeException("La hora de entrada y la de salida son obligatorias");
        }
        if (entrada.equals(salida)) {
            throw new RuntimeException("La entrada y la salida no pueden ser iguales");
        }
        String motivoLimpio = motivo == null ? "" : motivo.trim().replaceAll("\\s+", " ");
        if (motivoLimpio.length() > MAX_MOTIVO) {
            throw new RuntimeException("El motivo no puede pasar de " + MAX_MOTIVO + " caracteres");
        }
        Programacion p = obtenerFilaDia(programacionId);
        if (Objects.equals(p.getHoraEntrada(), entrada) && Objects.equals(p.getHoraSalida(), salida)) {
            log.debug("Editar día: fila {} sin cambios, no se guarda", programacionId);
            return false;
        }
        String antes = p.getHoraEntrada() + "-" + p.getHoraSalida();
        p.setHoraEntrada(entrada);
        p.setHoraSalida(salida);
        programacionRepository.save(p);

        String detalle = textoDia(p) + ": " + antes + " → " + entrada + "-" + salida
                + (motivoLimpio.isEmpty() ? "" : ". Motivo: " + motivoLimpio);
        auditoriaService.registrarCambio("EDITAR_HORAS_DIA", detalle);
        log.info("Horas de un día editadas");
        log.debug("Horas editadas: fila {}, {}", programacionId, detalle);
        return true;
    }

    /** Devuelve las horas de esa fila al horario del turno para ese día (base, sábado, domingo o festivo). */
    @RequierePermiso(Ventana.TURNOS)
    public boolean restablecerHorasDia(Long programacionId) {
        Programacion p = obtenerFilaDia(programacionId);
        HorarioEspecialService.Horario h = horarioEspecialService.horarioDelDia(p.getTurno(), p.getFecha(),
                festivoService.esFestivo(p.getFecha()));
        if (Objects.equals(h.inicio(), p.getHoraEntrada()) && Objects.equals(h.fin(), p.getHoraSalida())) {
            log.debug("Restablecer día: fila {} ya tiene el horario del turno", programacionId);
            return false;
        }
        String antes = p.getHoraEntrada() + "-" + p.getHoraSalida();
        p.setHoraEntrada(h.inicio());
        p.setHoraSalida(h.fin());
        programacionRepository.save(p);

        String detalle = textoDia(p) + ": " + antes + " → " + h.inicio() + "-" + h.fin() + " (horario del turno)";
        auditoriaService.registrarCambio("RESTABLECER_HORAS_DIA", detalle);
        log.info("Horas de un día restablecidas al horario del turno");
        log.debug("Horas restablecidas: fila {}, {}", programacionId, detalle);
        return true;
    }

    private Programacion obtenerFilaDia(Long programacionId) {
        if (programacionId == null) {
            throw new RuntimeException("Falta indicar el día que se edita");
        }
        return programacionRepository.findById(programacionId).orElseThrow(() -> {
            log.warn("Editar día: la fila ya no existe");
            log.debug("Fila de programacion inexistente: id {}", programacionId);
            return new RuntimeException("Ese día ya no está en la programación; actualiza el calendario");
        });
    }

    private String textoDia(Programacion p) {
        return p.getFecha().format(Formatos.FECHA) + " " + p.getEmpleado().getNombre()
                + " (" + p.getTurno().getNombre() + ")";
    }

	/**
	 * 0 = encargada de la semana en ese turno, 1 = otra encargada, 2 = rotativo.
	 */
	private int rangoEnTurno(Long empleadoId, Long encargadaDelTurno, Map<Long, Empleado> empleados) {
		if (empleadoId.equals(encargadaDelTurno)) {
			return 0;
		}
		Empleado e = empleados.get(empleadoId);
		return (e != null && e.isEsEncargada()) ? 1 : 2;
	}

	private String etiquetaCelda(String codigo, Map<Long, Turno> turnos) {
		if (codigo == null) {
			return "—";
		}
		if ("D".equals(codigo)) {
			return "Des";
		}
		Turno t = turnos.get(Long.parseLong(codigo));
		return t == null ? "?" : t.getEtiqueta();
	}

	private String nombreDe(Long empleadoId, Map<Long, Empleado> empleados) {
		if (empleadoId == null) {
			return "—";
		}
		Empleado e = empleados.get(empleadoId);
		return e == null ? "?" : e.getNombre();
	}

	private boolean hayDatos(List<DiaProgramado> dias) {
		return dias.stream().anyMatch(d -> !d.trabajan().isEmpty() || !d.descansan().isEmpty());
	}

	private List<Asignacion> aAsignaciones(List<DiaProgramado> dias) {
		List<Asignacion> resultado = new ArrayList<>();
		for (DiaProgramado dia : dias) {
			for (Programacion p : dia.trabajan()) {
				resultado.add(new Asignacion(dia.fecha(), p.getEmpleado().getId(), p.getTurno().getId()));
			}
			for (Empleado e : dia.descansan()) {
				resultado.add(new Asignacion(dia.fecha(), e.getId(), null));
			}
		}
		return resultado;
	}

	// ====================== EDITAR UN SOLO DÍA ======================

	/**
	 * La semana guardada de esa fecha con las celdas de ese día reemplazadas por las
	 * indicadas. Sirve para ver los avisos del día antes de guardar. No guarda nada.
	 */
	@Transactional(readOnly = true)
	public List<Asignacion> semanaConDia(LocalDate fecha, List<Asignacion> delDia) {
		if (fecha == null) {
			throw new RuntimeException("Falta la fecha del día");
		}
		List<Asignacion> nuevas = delDia == null ? List.of() : delDia;
		for (Asignacion a : nuevas) {
			if (!fecha.equals(a.fecha())) {
				throw new RuntimeException("Hay una celda de otro día");
			}
		}
		List<Asignacion> semana = new ArrayList<>();
		for (Asignacion a : aAsignaciones(leerSemana(lunesDe(fecha)))) {
			if (!a.fecha().equals(fecha)) {
				semana.add(a);
			}
		}
		semana.addAll(nuevas);
		return semana;
	}

	// ====================== DOBLE TURNO (24 y 31 de diciembre, DEC-042) ======================

	/** Motivo que queda en el Registro de cambios y en Horas cambiadas. */
	public static final String MOTIVO_DOBLE = "Doble turno";

	/** El doble turno solo se usa el 24 y el 31 de diciembre de cada año. */
	public static boolean esFechaDobleTurno(LocalDate fecha) {
		return fecha != null && fecha.getMonth() == Month.DECEMBER
				&& (fecha.getDayOfMonth() == 24 || fecha.getDayOfMonth() == 31);
	}

	/** Los dos turnos completos activos, en su orden (sin el medio turno). Vacío si no hay dos. */
	@Transactional(readOnly = true)
	public List<Turno> turnosDelDoble() {
		List<Turno> completos = turnoService.listarActivos().stream()
				.filter(t -> !ETIQUETA_MEDIO.equals(t.getEtiqueta()))
				.sorted(Comparator.comparingInt(Turno::getOrden)).toList();
		return completos.size() < 2 ? List.of() : List.of(completos.get(0), completos.get(1));
	}

	/** Horario del doble ese día: desde que empieza el primer turno hasta que termina el segundo. */
	public HorarioEspecialService.Horario horarioDoble(LocalDate fecha, List<Turno> dos, boolean festivo) {
		return new HorarioEspecialService.Horario(horarioEspecialService.horarioDelDia(dos.get(0), fecha, festivo).inicio(),
				horarioEspecialService.horarioDelDia(dos.get(1), fecha, festivo).fin());
	}

	/**
	 * True si esa fila es un doble turno: 24 o 31 de diciembre, en el primer turno y con el horario
	 * completo de los dos turnos de ese día. Se guarda como una sola fila (sin cambiar la base).
	 */
	public boolean esDobleTurno(Programacion p, List<Turno> dos, boolean festivo) {
		if (p == null || dos == null || dos.size() != 2 || !esFechaDobleTurno(p.getFecha())
				|| !dos.get(0).getId().equals(p.getTurno().getId())) {
			return false;
		}
		HorarioEspecialService.Horario h = horarioDoble(p.getFecha(), dos, festivo);
		return h.inicio().equals(p.getHoraEntrada()) && h.fin().equals(p.getHoraSalida());
	}

	/** Quién dobla cada día del rango: empleado → fechas. Solo lee. */
	@Transactional(readOnly = true)
	public Map<Long, List<LocalDate>> doblesTurnoEntre(LocalDate desde, LocalDate hasta) {
		Map<Long, List<LocalDate>> dobles = new LinkedHashMap<>();
		List<Turno> dos = turnosDelDoble();
		if (dos.isEmpty() || desde == null || hasta == null) {
			return dobles;
		}
		Set<LocalDate> festivos = festivoService.fechasEntre(desde, hasta);
		for (Programacion p : programacionRepository.findByFechaBetweenOrderByFechaAscTurnoOrdenAscPosicionAsc(desde,
				hasta)) {
			if (esDobleTurno(p, dos, festivos.contains(p.getFecha()))) {
				dobles.computeIfAbsent(p.getEmpleado().getId(), k -> new ArrayList<>()).add(p.getFecha());
			}
		}
		return dobles;
	}

	/**
	 * Para la nómina (DEC-048): cada doble turno sale partido en sus dos turnos, cada uno con su
	 * horario de ese día, como si fueran dos turnos aparte (el tope de 7 h de NOM-002 se aplica a cada
	 * uno). Si los horarios se pisan, el segundo empieza donde termina el primero; si hay un hueco
	 * entre los dos, no se paga. Las demás filas salen igual. Las filas partidas son copias que no se
	 * guardan: la base y el calendario no cambian.
	 */
	@Transactional(readOnly = true)
	public List<Programacion> partirDoblesParaNomina(List<Programacion> filas) {
		List<Turno> dos = turnosDelDoble();
		if (dos.isEmpty() || filas == null || filas.stream().noneMatch(p -> esFechaDobleTurno(p.getFecha()))) {
			return filas;
		}
		List<Programacion> resultado = new ArrayList<>();
		for (Programacion p : filas) {
			boolean festivo = esFechaDobleTurno(p.getFecha()) && festivoService.esFestivo(p.getFecha());
			if (!esDobleTurno(p, dos, festivo)) {
				resultado.add(p);
				continue;
			}
			LocalTime finPrimero = horarioEspecialService.horarioDelDia(dos.get(0), p.getFecha(), festivo).fin();
			LocalTime inicioSegundo = horarioEspecialService.horarioDelDia(dos.get(1), p.getFecha(), festivo).inicio();
			if (inicioSegundo.isBefore(finPrimero)) {
				inicioSegundo = finPrimero;
			}
			resultado.add(copiaParaNomina(p, dos.get(0), p.getHoraEntrada(), finPrimero));
			resultado.add(copiaParaNomina(p, dos.get(1), inicioSegundo, p.getHoraSalida()));
		}
		return resultado;
	}

	private static Programacion copiaParaNomina(Programacion p, Turno turno, LocalTime entrada, LocalTime salida) {
		Programacion copia = new Programacion();
		copia.setFecha(p.getFecha());
		copia.setEmpleado(p.getEmpleado());
		copia.setTurno(turno);
		copia.setPosicion(p.getPosicion());
		copia.setHoraEntrada(entrada);
		copia.setHoraSalida(salida);
		return copia;
	}

	/** Los mismos dobles como claves "fecha|empleadoId" (la forma de los avisos). */
	@Transactional(readOnly = true)
	public Set<String> clavesDobleTurno(LocalDate desde, LocalDate hasta) {
		Set<String> claves = new HashSet<>();
		doblesTurnoEntre(desde, hasta).forEach((id, fechas) -> fechas.forEach(f -> claves.add(f + "|" + id)));
		return claves;
	}

	/**
	 * Guarda el día como {@link #guardarDia(LocalDate, List)} y después marca o quita el doble turno:
	 * quien está en {@code dobles} queda en el primer turno con el horario de los dos (motivo «Doble
	 * turno» en el Registro de cambios); quien dejó de doblar vuelve al horario de su turno.
	 */
	@RequierePermiso(Ventana.TURNOS)
	public int guardarDia(LocalDate fecha, List<Asignacion> delDia, Set<Long> dobles) {
		Set<Long> conDoble = dobles == null ? Set.of() : dobles;
		List<Turno> dos = turnosDelDoble();
		if (!conDoble.isEmpty()) {
			if (!esFechaDobleTurno(fecha)) {
				throw new RuntimeException("El doble turno solo se usa el 24 y el 31 de diciembre");
			}
			if (dos.isEmpty()) {
				throw new RuntimeException("Para el doble turno hacen falta dos turnos completos activos");
			}
			for (Long id : conDoble) {
				boolean enElPrimero = delDia != null && delDia.stream()
						.anyMatch(a -> id.equals(a.empleadoId()) && dos.get(0).getId().equals(a.turnoId()));
				if (!enElPrimero) {
					throw new RuntimeException("El doble turno se guarda en " + dos.get(0).getNombre());
				}
			}
		}
		int cambios = guardarDia(fecha, delDia);
		if (dos.isEmpty()) {
			return cambios;
		}
		boolean festivo = festivoService.esFestivo(fecha);
		for (Programacion p : programacionRepository.findByFechaBetweenOrderByFechaAscTurnoOrdenAscPosicionAsc(fecha,
				fecha)) {
			if (ponerOQuitarDoble(p, conDoble.contains(p.getEmpleado().getId()), dos, festivo)) {
				cambios++;
			}
		}
		return cambios;
	}

	/**
	 * Marca o quita el doble turno de una sola persona ese día, sin tocar a las demás (importar
	 * turnos desde Excel con el código «DT», DEC-048). Para marcarlo la persona ya debe estar guardada
	 * en el primer turno ese día. Devuelve true si cambió algo.
	 */
	@RequierePermiso(Ventana.TURNOS)
	public boolean ajustarDoble(LocalDate fecha, Long empleadoId, boolean quiere) {
		List<Turno> dos = turnosDelDoble();
		if (quiere && (!esFechaDobleTurno(fecha) || dos.isEmpty())) {
			throw new RuntimeException("El doble turno solo se usa el 24 y el 31 de diciembre");
		}
		if (dos.isEmpty()) {
			return false;
		}
		boolean festivo = festivoService.esFestivo(fecha);
		boolean cambio = false;
		for (Programacion p : programacionRepository.findByFechaBetweenOrderByFechaAscTurnoOrdenAscPosicionAsc(fecha,
				fecha)) {
			if (!p.getEmpleado().getId().equals(empleadoId)) {
				continue;
			}
			if (quiere && !dos.get(0).getId().equals(p.getTurno().getId())) {
				throw new RuntimeException("El doble turno se guarda en " + dos.get(0).getNombre());
			}
			cambio |= ponerOQuitarDoble(p, quiere, dos, festivo);
		}
		return cambio;
	}

	/** Deja la fila con el horario del doble (quiere) o con el de su turno (no quiere). */
	private boolean ponerOQuitarDoble(Programacion p, boolean quiere, List<Turno> dos, boolean festivo) {
		boolean es = esDobleTurno(p, dos, festivo);
		if (quiere && !es) {
			HorarioEspecialService.Horario h = horarioDoble(p.getFecha(), dos, festivo);
			return editarHorasDia(p.getId(), h.inicio(), h.fin(), MOTIVO_DOBLE);
		}
		return !quiere && es && restablecerHorasDia(p.getId());
	}

	/**
	 * Guarda solo un día: lee la semana guardada en ese momento, reemplaza las
	 * celdas del día y la guarda con guardarSemana (mismas validaciones, orden con la
	 * encargada primero, horas reales conservadas en las celdas que no cambian y un
	 * registro en el Registro de cambios). Las encargadas de la semana no cambian.
	 * Devuelve cuántas cosas cambiaron (0 = nada).
	 */
	@RequierePermiso(Ventana.TURNOS)
	public int guardarDia(LocalDate fecha, List<Asignacion> delDia) {
		LocalDate lunes = lunesDe(fecha);
		List<Asignacion> semana = semanaConDia(fecha, delDia);
		log.debug("Guardando solo el día {} de la semana del {}", fecha, lunes);
		return guardarSemana(lunes, semana, idsEncargadas(lunes));
	}

	// ====================== BALANCE DE TURNOS (aviso) ======================

	/** Semanas hacia atrás que se miran para el balance de Turno 1 y Turno 2. */
	static final int SEMANAS_BALANCE = 8;
	/** Diferencia de semanas entre un turno y el otro a partir de la cual se avisa. */
	static final int DIFERENCIA_AVISO = 3;
	/** Con menos semanas contadas no se avisa (alguien nuevo todavía no tiene historia). */
	static final int MINIMO_SEMANAS = 4;

	/**
	 * Cuántas semanas pasó cada persona en cada uno de los dos turnos principales (los que
	 * tienen encargada), según lo guardado. semanas: id del empleado -> {semanas en turnoA,
	 * semanas en turnoB}. Si no se saben los dos turnos principales, viene vacío.
	 */
	public record HistorialTurnos(Long turnoA, Long turnoB, Map<Long, int[]> semanas) {

		static HistorialTurnos vacio() {
			return new HistorialTurnos(null, null, Map.of());
		}
	}

	/**
	 * Historial de las {@value #SEMANAS_BALANCE} semanas anteriores a {@code lunes}. Se pide una
	 * vez al abrir la semana: no cambia mientras se edita.
	 */
	@Transactional(readOnly = true)
	public HistorialTurnos historialTurnos(LocalDate lunes) {
		Map<Long, Long> encargadas = idsEncargadas(lunes.minusDays(7));
		if (encargadas.size() != 2) {
			encargadas = idsEncargadas(lunes);
		}
		if (encargadas.size() != 2) {
			log.debug("Balance de turnos sin calcular: no hay dos turnos con encargada");
			return HistorialTurnos.vacio();
		}
		List<Long> principales = new ArrayList<>(encargadas.keySet());
		principales.sort(null);
		LocalDate desde = lunes.minusWeeks(SEMANAS_BALANCE);
		List<Asignacion> historia = aAsignaciones(leerRango(desde, lunes.minusDays(1)));
		return contarSemanas(historia, principales.get(0), principales.get(1));
	}

	/** Por cada semana y persona, el turno principal en que estuvo más días; luego se cuentan las semanas. */
	static HistorialTurnos contarSemanas(List<Asignacion> historia, Long turnoA, Long turnoB) {
		Map<LocalDate, Map<Long, int[]>> porSemana = new HashMap<>();
		for (Asignacion a : historia) {
			if (a.turnoId() == null || (!a.turnoId().equals(turnoA) && !a.turnoId().equals(turnoB))) {
				continue;
			}
			int[] dias = porSemana.computeIfAbsent(lunesDe(a.fecha()), k -> new HashMap<>())
					.computeIfAbsent(a.empleadoId(), k -> new int[2]);
			dias[a.turnoId().equals(turnoA) ? 0 : 1]++;
		}
		Map<Long, int[]> semanas = new HashMap<>();
		for (Map<Long, int[]> semana : porSemana.values()) {
			for (Map.Entry<Long, int[]> e : semana.entrySet()) {
				int[] dias = e.getValue();
				if (dias[0] == dias[1]) {
					continue;   // semana partida: no cuenta para ningún lado
				}
				semanas.computeIfAbsent(e.getKey(), k -> new int[2])[dias[0] > dias[1] ? 0 : 1]++;
			}
		}
		return new HistorialTurnos(turnoA, turnoB, semanas);
	}

	/**
	 * Avisos de desbalance para la semana en pantalla: solo si alguien lleva claramente más
	 * semanas en un turno y esta semana lo tienen otra vez en ese mismo turno. No cambia nada;
	 * la encargada decide.
	 */
	public List<Aviso> avisosDesbalance(HistorialTurnos historial, List<Asignacion> celdas) {
		if (historial == null || historial.turnoA() == null || celdas == null || celdas.isEmpty()) {
			return List.of();
		}
		Map<Long, String> personas = empleadoService.listarTodos().stream()
				.collect(Collectors.toMap(Empleado::getId, Empleado::getNombre));
		Map<Long, String> turnos = turnoService.listarTodos().stream()
				.collect(Collectors.toMap(Turno::getId, Turno::getNombre));
		return desbalance(historial, celdas, personas, turnos);
	}

	static List<Aviso> desbalance(HistorialTurnos h, List<Asignacion> celdas, Map<Long, String> personas,
			Map<Long, String> turnos) {
		// Turno principal de cada persona esta semana y el primer día en que lo tiene
		Map<Long, int[]> diasSemana = new HashMap<>();
		Map<Long, LocalDate[]> primerDia = new HashMap<>();
		for (Asignacion a : celdas) {
			if (a.turnoId() == null || (!a.turnoId().equals(h.turnoA()) && !a.turnoId().equals(h.turnoB()))) {
				continue;
			}
			int i = a.turnoId().equals(h.turnoA()) ? 0 : 1;
			diasSemana.computeIfAbsent(a.empleadoId(), k -> new int[2])[i]++;
			LocalDate[] primero = primerDia.computeIfAbsent(a.empleadoId(), k -> new LocalDate[2]);
			if (primero[i] == null || a.fecha().isBefore(primero[i])) {
				primero[i] = a.fecha();
			}
		}
		List<Aviso> avisos = new ArrayList<>();
		for (Map.Entry<Long, int[]> e : diasSemana.entrySet()) {
			int[] dias = e.getValue();
			if (dias[0] == dias[1]) {
				continue;
			}
			int actual = dias[0] > dias[1] ? 0 : 1;
			int[] semanas = h.semanas().get(e.getKey());
			if (semanas == null || semanas[0] + semanas[1] < MINIMO_SEMANAS
					|| semanas[actual] - semanas[1 - actual] < DIFERENCIA_AVISO) {
				continue;
			}
			Long turno = actual == 0 ? h.turnoA() : h.turnoB();
			String nombre = personas.getOrDefault(e.getKey(), "Empleado #" + e.getKey());
			String nombreTurno = turnos.getOrDefault(turno, "el mismo turno");
			avisos.add(new Aviso(primerDia.get(e.getKey())[actual],
					nombre + " lleva " + semanas[actual] + " de las últimas " + (semanas[0] + semanas[1])
							+ " semanas en " + nombreTurno + " y esta semana también está ahí. "
							+ "Si quieres equilibrar, cámbiale el turno con la brocha."));
		}
		avisos.sort(Comparator.comparing(Aviso::fecha).thenComparing(Aviso::mensaje));
		return avisos;
	}

	private Map<Long, Long> idsEncargadas(LocalDate lunes) {
		Map<Long, Long> ids = new HashMap<>();
		for (Map.Entry<Long, Empleado> e : encargadasDeSemana(lunes).entrySet()) {
			ids.put(e.getKey(), e.getValue().getId());
		}
		return ids;
	}
}