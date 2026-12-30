package com.misgastos.service;

import com.misgastos.model.ClaveParametro;
import com.misgastos.model.Descanso;
import com.misgastos.model.Empleado;
import com.misgastos.model.Programacion;
import com.misgastos.repository.DescansoRepository;
import com.misgastos.repository.NovedadRepository;
import com.misgastos.repository.ProgramacionRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * Horas de cada empleado en un rango de fechas (una quincena), clasificadas por
 * el DÍA CALENDARIO en que cae cada minuto: la media hora después de la
 * medianoche de un sábado cuenta como domingo. Solo lee: no guarda nada. La
 * jornada nocturna sale de parametro_nomina (con su vigencia por día); si
 * falta, se detiene sin suponer. Horas extra (HED y HEN): lo que pase del tope
 * diario en cada turno (42 h / 6 = 7 h), sin sumar la semana, como la tabla en
 * papel y la contadora (DEC-040). Cada quincena se calcula sola. Los domingos y
 * festivos no se separan: quedan en HDF y HFN.
 */
@Service
@Transactional(readOnly = true)
public class HorasQuincenaService {

	private static final Logger log = LoggerFactory.getLogger(HorasQuincenaService.class);
	private static final int MINUTOS_DIA = 24 * 60;
	private static final long MAX_DIAS_RANGO = 62;
    /**
     * Desde esta hora (20:30) el papel cuenta la noche en domingos y festivos: el T2 de 15:30 a 22:30 da 5 h de día y
     * 2 h de noche. Se usa solo si no hay un valor vigente de INICIO_NOCHE_DOMINICAL_FESTIVA en Parámetros (DEC-047).
     */
    static final int INICIO_NOCHE_DOMINICAL_PAPEL_MIN = 20 * 60 + 30;

    /**
     * true = reglas de la tabla en papel: el turno cuenta completo en el día en que empieza y la noche
     * dominical empieza a las 20:30. false = reglas de la ley: cada minuto en su día calendario y noche desde las 19:00.
     * En la app sale true. Para usar la ley: nomina.regla-papel=false en application.properties.
     */
    @Value("${nomina.regla-papel:true}")
    private boolean reglaPapel = false;

    void setReglaPapel(boolean valor) {
        this.reglaPapel = valor;
    }

    /** Parte el doble turno del 24 y el 31 en sus dos turnos (DEC-048). Sin él, las filas se usan tal cual. */
    private ProgramacionService programacionService;

    @Autowired(required = false)
    void setProgramacionService(ProgramacionService programacionService) {
        this.programacionService = programacionService;
    }
	
	/**
	 * Jornada máxima semanal vigente ese día (Ley 2101 de 2021, reducción gradual),
	 * en minutos.
	 */
	static int limiteSemanalMin(LocalDate dia) {
		int horas;
		if (!dia.isBefore(LocalDate.of(2026, 7, 15))) {
			horas = 42;
		} else if (!dia.isBefore(LocalDate.of(2025, 7, 15))) {
			horas = 44;
		} else if (!dia.isBefore(LocalDate.of(2024, 7, 15))) {
			horas = 46;
		} else if (!dia.isBefore(LocalDate.of(2023, 7, 15))) {
			horas = 47;
		} else {
			horas = 48;
		}
		return horas * 60;
	}

	/**
	 * Tope diario: la jornada semanal repartida en 6 días (42 h = 7 h por día),
	 * como en la tabla en papel.
	 */
	static int limiteDiarioMin(int limiteSemanalMin) {
		return limiteSemanalMin / 6;
	}

	/**
	 * Minutos extra de un turno: lo que pase del tope diario. No depende del resto
	 * de la semana (DEC-040).
	 */
	static int minutosExtra(int totalTurno, int limiteDiarioMin) {
		return Math.max(0, totalTurno - limiteDiarioMin);
	}

	public enum ClaseHora {
		ORDINARIA_DIURNA("Ordinaria diurna"), RN("Recargo nocturno"), HED("Extra diurna"), HEN("Extra nocturna"),
		HDF("Dominical o festiva diurna"), HFN("Dominical o festiva nocturna");

		private final String etiqueta;

		ClaseHora(String etiqueta) {
			this.etiqueta = etiqueta;
		}

		public String getEtiqueta() {
			return etiqueta;
		}

		public static ClaseHora de(boolean domingoOFestivo, boolean nocturna) {
			return de(domingoOFestivo, nocturna, false);
		}

		public static ClaseHora de(boolean domingoOFestivo, boolean nocturna, boolean extra) {
			if (domingoOFestivo) {
				return nocturna ? HFN : HDF;
			}
			if (extra) {
				return nocturna ? HEN : HED;
			}
			return nocturna ? RN : ORDINARIA_DIURNA;
		}
	}

	public record Quincena(LocalDate desde, LocalDate hasta) {
	}

	public record FilaHoras(Empleado empleado, int minOrdinariaDiurna, int minRN, int minHDF, int minHFN,
			int diasConTurno, List<LocalDate> descansos, int minHED, int minHEN) {

		/** Sin extras (mantiene compatibles las pruebas anteriores). */
		public FilaHoras(Empleado empleado, int minOrdinariaDiurna, int minRN, int minHDF, int minHFN, int diasConTurno,
				List<LocalDate> descansos) {
			this(empleado, minOrdinariaDiurna, minRN, minHDF, minHFN, diasConTurno, descansos, 0, 0);
		}

		public int minTotal() {
			return minOrdinariaDiurna + minRN + minHDF + minHFN + minHED + minHEN;
		}
	}

	/**
	 * Un turno con sus minutos por clase, tal como entran en la fila de la quincena (la suma de los
	 * días es la fila). {@code turno} es el nombre del turno; {@code etiqueta}, su marca corta.
	 */
	public record DiaHoras(LocalDate fecha, String turno, String etiqueta, LocalTime entrada,
			LocalTime salida, int minTotal, int minOrdinariaDiurna, int minRN, int minHED, int minHEN,
			int minHDF, int minHFN) {
	}

	/** La fila de la quincena de una persona y los turnos que la forman, día por día. */
	public record Detalle(FilaHoras fila, List<DiaHoras> dias) {
	}

	private static final class Acumulado {
		private final Empleado empleado;
		private final int[] minutos = new int[ClaseHora.values().length];
		private final Set<LocalDate> dias = new TreeSet<>();
		private final Set<LocalDate> descansos = new TreeSet<>();
		private final List<DiaHoras> detalle = new ArrayList<>();

		private Acumulado(Empleado empleado) {
			this.empleado = empleado;
		}
	}

	private final ProgramacionRepository programacionRepository;
	private final DescansoRepository descansoRepository;
	private final FestivoService festivoService;
	private final EmpleadoService empleadoService;
	private final ParametroNominaService parametroService;
	private final NovedadRepository novedadRepository;

	public HorasQuincenaService(ProgramacionRepository programacionRepository, DescansoRepository descansoRepository,
			FestivoService festivoService, EmpleadoService empleadoService, ParametroNominaService parametroService,
			NovedadRepository novedadRepository) {
		this.programacionRepository = programacionRepository;
		this.descansoRepository = descansoRepository;
		this.festivoService = festivoService;
		this.empleadoService = empleadoService;
		this.parametroService = parametroService;
		this.novedadRepository = novedadRepository;
	}

	/** Quincena 1 = del 1 al 15; quincena 2 = del 16 al último día del mes. */
	public static Quincena quincena(YearMonth mes, int numero) {
		if (mes == null) {
			throw new RuntimeException("El mes es obligatorio");
		}
		if (numero == 1) {
			return new Quincena(mes.atDay(1), mes.atDay(15));
		}
		if (numero == 2) {
			return new Quincena(mes.atDay(16), mes.atEndOfMonth());
		}
		throw new RuntimeException("La quincena debe ser 1 o 2");
	}

	public static double aHoras(int minutos) {
		return minutos / 60.0;
	}

	/**
	 * ¿Este minuto del día (0 a 1439) cae en la jornada nocturna? El inicio es
	 * mayor que el fin si cruza la medianoche.
	 */
	static boolean esNocturna(int minutoDelDia, int inicioMin, int finMin) {
		if (inicioMin > finMin) {
			return minutoDelDia >= inicioMin || minutoDelDia < finMin;
		}
		return minutoDelDia >= inicioMin && minutoDelDia < finMin;
	}

	/**
	 * Horas de todos los empleados vigentes en el rango (también los que no tienen
	 * turnos: salen en cero).
	 */
	public List<FilaHoras> calcular(LocalDate desde, LocalDate hasta) {
		return detalle(desde, hasta).stream().map(Detalle::fila).toList();
	}

	/**
	 * Lo mismo que {@link #calcular}, con los turnos de cada persona día por día (ventana «Horas día
	 * por día» y su PDF). Las sumas de los días son exactamente la fila.
	 */
	public List<Detalle> detalle(LocalDate desde, LocalDate hasta) {
		validarRango(desde, hasta);
		log.debug("Calculando horas del {} al {}", desde, hasta);

		Set<LocalDate> festivos = festivoService.fechasEntre(desde, hasta);
		// Un día antes: un turno del día anterior que termina después de medianoche
		// aporta minutos al primer día
		LocalDate primerDia = desde.minusDays(1);
		LocalDate ultimoDia = hasta;
		List<Programacion> filas = sinDiasConNovedad(
				programacionRepository.findByFechaBetweenOrderByFechaAscTurnoOrdenAscPosicionAsc(primerDia, ultimoDia),
				primerDia, ultimoDia);
		// El doble turno se paga como dos turnos aparte, cada uno con su tope de 7 h (DEC-048)
		if (programacionService != null) {
			filas = programacionService.partirDoblesParaNomina(filas);
		}
		List<Descanso> descansos = descansoRepository.findByFechaBetweenOrderByFechaAsc(desde, hasta);

		Map<Long, Acumulado> porEmpleado = new LinkedHashMap<>();
		for (Empleado e : empleadoService.listarTodos()) {
			if (vigenteEnRango(e, desde, hasta)) {
				porEmpleado.put(e.getId(), new Acumulado(e));
			}
		}

		Map<LocalDate, int[]> jornadaPorDia = new HashMap<>();
		for (Programacion p : filas) {
			Long empId = p.getEmpleado().getId();
			// Un turno fuera del rango no crea filas nuevas
			boolean fuera = p.getFecha().isBefore(desde.minusDays(1)) || p.getFecha().isAfter(hasta);
			Acumulado a = fuera ? porEmpleado.get(empId)
					: porEmpleado.computeIfAbsent(empId, id -> new Acumulado(p.getEmpleado()));
			int total = ProgramacionService.minutosTrabajados(p.getHoraEntrada(), p.getHoraSalida());
			int extra = minutosExtra(total, limiteDiarioMin(limiteSemanalMin(p.getFecha())));
			if (a != null) {
				acumular(p, a, desde, hasta, festivos, jornadaPorDia, total - extra);
			}
		}

		for (

		Descanso d : descansos) {
			Acumulado a = porEmpleado.get(d.getEmpleado().getId());
			if (a != null) {
				a.descansos.add(d.getFecha());
			}
		}

		List<Detalle> resultado = new ArrayList<>();
		porEmpleado.values().stream()
				.sorted(Comparator.comparing((Acumulado a) -> a.empleado, Empleado.ORDEN_NOMINA))
				.forEach(a -> resultado.add(new Detalle(new FilaHoras(a.empleado,
						a.minutos[ClaseHora.ORDINARIA_DIURNA.ordinal()], a.minutos[ClaseHora.RN.ordinal()],
						a.minutos[ClaseHora.HDF.ordinal()], a.minutos[ClaseHora.HFN.ordinal()], a.dias.size(),
						new ArrayList<>(a.descansos), a.minutos[ClaseHora.HED.ordinal()],
						a.minutos[ClaseHora.HEN.ordinal()]), List.copyOf(a.detalle))));

		log.info("Horas de la quincena calculadas");
		log.debug("Horas calculadas del {} al {}: {} empleados, {} filas de programación", desde, hasta,
				resultado.size(), filas.size());
		return resultado;
	}

	/**
	 * Quita los turnos de los días en que la persona tiene incapacidad, permiso, vacaciones o
	 * falta: la novedad prevalece y esas horas no se pagan ni cuentan para el tope semanal
	 * (DEC-004, opción A). El calendario no cambia.
	 */
	private List<Programacion> sinDiasConNovedad(List<Programacion> filas, LocalDate desde, LocalDate hasta) {
		Map<Long, Set<LocalDate>> sinTrabajo = NovedadesQuincena.diasSinTrabajo(novedadRepository
				.findByFechaDesdeLessThanEqualAndFechaHastaGreaterThanEqualOrderByFechaDesdeAsc(hasta, desde), desde,
				hasta);
		if (sinTrabajo.isEmpty()) {
			return filas;
		}
		List<Programacion> quedan = new ArrayList<>();
		int quitadas = 0;
		for (Programacion p : filas) {
			if (sinTrabajo.getOrDefault(p.getEmpleado().getId(), Set.of()).contains(p.getFecha())) {
				quitadas++;
			} else {
				quedan.add(p);
			}
		}
		if (quitadas > 0) {
			log.debug("Turnos no pagados por novedad: {}", quitadas);
		}
		return quedan;
	}

    private void acumular(Programacion p, Acumulado a, LocalDate desde, LocalDate hasta, Set<LocalDate> festivos,
            Map<LocalDate, int[]> jornadaPorDia, int minutosOrdinarios) {
if (!p.getFecha().isBefore(desde) && !p.getFecha().isAfter(hasta)) {
a.dias.add(p.getFecha());
}
int inicio = p.getHoraEntrada().toSecondOfDay() / 60;
int total = ProgramacionService.minutosTrabajados(p.getHoraEntrada(), p.getHoraSalida());
int[] delTurno = new int[ClaseHora.values().length];
for (int k = 0; k < total; k++) {
int minuto = inicio + k;
// Papel: todo el turno cuenta en el día en que empieza. Ley: cada minuto en su día calendario
LocalDate dia = reglaPapel ? p.getFecha() : p.getFecha().plusDays(minuto / MINUTOS_DIA);
if (dia.isBefore(desde) || dia.isAfter(hasta)) {
  continue;
}
int[] jornada = jornadaPorDia.computeIfAbsent(dia, this::leerJornadaNocturna);
boolean domingoOFestivo = dia.getDayOfWeek() == DayOfWeek.SUNDAY || festivos.contains(dia);
int inicioNoche = reglaPapel && domingoOFestivo ? jornada[2] : jornada[0];
boolean nocturna = esNocturna(minuto % MINUTOS_DIA, inicioNoche, jornada[1]);
int clase = ClaseHora.de(domingoOFestivo, nocturna, k >= minutosOrdinarios).ordinal();
a.minutos[clase]++;
delTurno[clase]++;
}
int contados = Arrays.stream(delTurno).sum();
if (contados > 0) {
a.detalle.add(new DiaHoras(p.getFecha(), p.getTurno() == null ? "" : p.getTurno().getNombre(),
        p.getTurno() == null ? "" : p.getTurno().getEtiqueta(), p.getHoraEntrada(), p.getHoraSalida(), contados,
        delTurno[ClaseHora.ORDINARIA_DIURNA.ordinal()], delTurno[ClaseHora.RN.ordinal()],
        delTurno[ClaseHora.HED.ordinal()], delTurno[ClaseHora.HEN.ordinal()], delTurno[ClaseHora.HDF.ordinal()],
        delTurno[ClaseHora.HFN.ordinal()]));
}
}

	/**
	 * Inicio y fin de la jornada nocturna de ese día y, en la posición 2, el inicio
	 * de la noche en domingos y festivos (regla de papel), en minutos. Si falta el
	 * inicio o el fin, se detiene. Si falta el dominical, se usa 20:30 o el inicio
	 * de entre semana si es más tarde, como antes de DEC-047.
	 */
	private int[] leerJornadaNocturna(LocalDate dia) {
		int inicio = parametroService.valorVigente(ClaveParametro.INICIO_JORNADA_NOCTURNA, dia);
		int fin = parametroService.valorVigente(ClaveParametro.FIN_JORNADA_NOCTURNA, dia);
		if (inicio == fin) {
			log.warn("Jornada nocturna mal configurada: inicio y fin iguales");
			log.debug("Jornada nocturna con inicio y fin iguales ({}) el {}", inicio, dia);
			throw new RuntimeException("El inicio y el fin de la jornada nocturna no pueden ser iguales (vigentes el "
					+ dia + "). Corrígelos en la ventana Nómina.");
		}
		int inicioDominical = parametroService
				.valorVigenteOpcional(ClaveParametro.INICIO_NOCHE_DOMINICAL_FESTIVA, dia)
				.orElse(Math.max(inicio * 60, INICIO_NOCHE_DOMINICAL_PAPEL_MIN));
		if (inicioDominical == fin * 60) {
			log.warn("Noche dominical mal configurada: inicio igual al fin de la jornada nocturna");
			log.debug("Noche dominical que empieza a la hora del fin ({}) el {}", fin, dia);
			throw new RuntimeException("El inicio de la noche en domingos y festivos no puede ser igual al fin de la "
					+ "jornada nocturna (vigentes el " + dia + "). Corrígelos en la ventana Nómina.");
		}
		return new int[] { inicio * 60, fin * 60, inicioDominical };
	}

	private boolean vigenteEnRango(Empleado e, LocalDate desde, LocalDate hasta) {
		if (e.getFechaIngreso() == null || e.getFechaIngreso().isAfter(hasta)) {
			return false;
		}
		return e.getFechaRetiro() == null || !e.getFechaRetiro().isBefore(desde);
	}

	private void validarRango(LocalDate desde, LocalDate hasta) {
		if (desde == null || hasta == null) {
			throw new RuntimeException("El rango de fechas es obligatorio");
		}
		if (desde.isAfter(hasta)) {
			throw new RuntimeException("La fecha inicial no puede ser posterior a la final");
		}
		if (ChronoUnit.DAYS.between(desde, hasta) + 1 > MAX_DIAS_RANGO) {
			throw new RuntimeException("El rango no puede pasar de " + MAX_DIAS_RANGO + " días");
		}
	}
}