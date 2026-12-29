package com.misgastos.service;

import com.misgastos.model.Ventana;
import com.misgastos.model.Empleado;
import com.misgastos.model.Turno;
import com.misgastos.service.ProgramacionService.DiaProgramado;
import com.misgastos.model.Programacion;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.slf4j.Logger;
import com.misgastos.service.ProgramacionService.Asignacion;
import org.springframework.transaction.annotation.Transactional;
import java.util.LinkedHashMap;
import java.util.TreeMap;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.text.Normalizer;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;

/**
 * Importa turnos desde el Excel que genera TurnosExportService. Este paso solo
 * LEE y ANALIZA: no escribe nada en la base. Lee la primera hoja (fila 1 =
 * encabezados, columna A = fecha, columnas B en adelante = empleados) y
 * clasifica cada celda en nueva, cambia, igual o rechazada. «DT» es el doble turno del 24 y
 * el 31 de diciembre (DEC-048).
 */
@Service
public class TurnosImportService {

	private static final Logger log = LoggerFactory.getLogger(TurnosImportService.class);

	public enum Estado {
		NUEVA, CAMBIA, IGUAL, RECHAZADA
	}

	/**
	 * Lo leído del archivo, sin interpretar. codigos[i] corresponde al encabezado i
	 * (null = celda vacía).
	 */
	public record FilaLectura(int numeroFila, LocalDate fecha, List<String> codigos) {
	}

	public record Lectura(List<String> encabezados, List<FilaLectura> filas, List<String> notas) {
	}

	public record CeldaImport(LocalDate fecha, Long empleadoId, String empleado, String antes, String despues,
			Estado estado, String motivo, boolean semanaGuardada) {

		public String clave() {
			return TurnosExportService.clave(fecha, empleadoId);
		}
	}

	public record Analisis(YearMonth mes, List<CeldaImport> celdas, List<String> sinResolver, List<String> notas) {

		public long contar(Estado estado) {
			return celdas.stream().filter(c -> c.estado() == estado).count();
		}
	}

	@Autowired
	private ProgramacionService programacionService;
	@Autowired
	private EmpleadoService empleadoService;
	@Autowired
	private TurnoService turnoService;

	@Autowired
	private AuditoriaService auditoriaService;

	/** Más de esto en una sola importación pide confirmar de nuevo (opción H). */
	public static final int UMBRAL_AVISO = 30;

	public record Resultado(int semanas, int celdasAplicadas, int celdasProtegidas, int cambios) {
	}

	// ------------------------------------------------------------------ lectura
	// del archivo

	public Lectura leer(File archivo) throws IOException {
		try (InputStream in = Files.newInputStream(archivo.toPath())) {
			return leer(in);
		}
	}

	/**
	 * Lee solo la primera hoja. Una fila sin fecha válida en la columna A se
	 * informa y se salta.
	 */
	public Lectura leer(InputStream in) throws IOException {
		DataFormatter formato = new DataFormatter();
		List<String> encabezados = new ArrayList<>();
		List<FilaLectura> filas = new ArrayList<>();
		List<String> notas = new ArrayList<>();
		try (Workbook libro = WorkbookFactory.create(in)) {
			Sheet hoja = libro.getSheetAt(0);
			Row enc = hoja.getRow(0);
			if (enc == null) {
				throw new RuntimeException("La primera hoja no tiene encabezados en la fila 1");
			}
			int ultimaCol = enc.getLastCellNum();
			for (int c = 1; c < ultimaCol; c++) {
				Cell ce = enc.getCell(c);
				String t = ce == null ? "" : formato.formatCellValue(ce).trim();
				encabezados.add(t);
			}
			for (int r = 1; r <= hoja.getLastRowNum(); r++) {
				Row fila = hoja.getRow(r);
				if (fila == null) {
					continue;
				}
				Cell cf = fila.getCell(0);
				if (cf == null || cf.getCellType() == CellType.BLANK) {
					continue;
				}
				LocalDate fecha = null;
				if (cf.getCellType() == CellType.NUMERIC && DateUtil.isCellDateFormatted(cf)) {
					fecha = cf.getLocalDateTimeCellValue().toLocalDate();
				} else if (cf.getCellType() == CellType.STRING) {
					fecha = fechaDeTexto(cf.getStringCellValue());
				}

				if (fecha == null) {
					notas.add("Fila " + (r + 1) + ": la columna A no tiene una fecha válida; se ignoró");
					continue;
				}
				List<String> codigos = new ArrayList<>();
				for (int c = 1; c <= encabezados.size(); c++) {
					Cell ce = fila.getCell(c);
					String t = ce == null ? "" : formato.formatCellValue(ce).trim();
					codigos.add(t.isEmpty() ? null : t);
				}
				filas.add(new FilaLectura(r + 1, fecha, codigos));
			}
		}
		log.debug("Excel de turnos leído: {} encabezados, {} filas", encabezados.size(), filas.size());
		return new Lectura(encabezados, filas, notas);
	}

	/**
	 * Acepta "01/11/2026", "1/11/2026" y "2026-11-01"; otro texto devuelve null.
	 */
	static LocalDate fechaDeTexto(String texto) {
		String s = texto == null ? "" : texto.trim();
		for (String patron : new String[] { "d/M/yyyy", "yyyy-MM-dd" }) {
			try {
				return LocalDate.parse(s, DateTimeFormatter.ofPattern(patron));
			} catch (DateTimeParseException e) {
				// prueba el siguiente formato
			}
		}
		return null;
	}

	// ------------------------------------------------------------------ análisis
	// (lee la base, no escribe)

	/**
	 * @param manual encabezado del Excel -> id de empleado, para las columnas que
	 *               el usuario resolvió a mano
	 */
	public Analisis analizar(File archivo, Map<String, Long> manual) throws IOException {
		Lectura lectura = leer(archivo);
		List<Empleado> empleados = empleadoService.listarTodos();
		List<Turno> turnos = turnoService.listarTodos();

		Map<String, Long> turnoPorCodigo = new HashMap<>();
		Set<Long> inactivos = new HashSet<>();
		for (Turno t : turnos) { // primero los inactivos, para que un activo con el mismo código gane
			if (!t.isActivo()) {
				turnoPorCodigo.put(TurnosExportService.codigoDeEtiqueta(t.getEtiqueta()), t.getId());
				inactivos.add(t.getId());
			}
		}
		for (Turno t : turnos) {
			if (t.isActivo()) {
				turnoPorCodigo.put(TurnosExportService.codigoDeEtiqueta(t.getEtiqueta()), t.getId());
			}
		}

		Map<String, String> antes = new HashMap<>();
		Set<LocalDate> semanasGuardadas = new HashSet<>();
		YearMonth mes = mesDe(lectura);
		if (mes != null) {
			Set<String> dobles = programacionService.clavesDobleTurno(mes.atDay(1), mes.atEndOfMonth());
			for (DiaProgramado d : programacionService.leerRango(mes.atDay(1), mes.atEndOfMonth())) {
				for (Programacion p : d.trabajan()) {
					String clave = TurnosExportService.clave(d.fecha(), p.getEmpleado().getId());
					antes.put(clave, dobles != null && dobles.contains(clave) ? TurnosExportService.COD_DOBLE
							: TurnosExportService.codigoDeEtiqueta(p.getTurno().getEtiqueta()));
				}
				for (Empleado e : d.descansan()) {
					antes.put(TurnosExportService.clave(d.fecha(), e.getId()), TurnosExportService.COD_DESCANSO);
				}
				if (!d.trabajan().isEmpty() || !d.descansan().isEmpty()) {
					semanasGuardadas.add(ProgramacionService.lunesDe(d.fecha()));
				}
			}
		}
		Analisis a = analizarPuro(lectura, empleados, manual, antes, semanasGuardadas, turnoPorCodigo, inactivos);
		log.info(
				"Importar turnos analizado: {} nuevas, {} cambian, {} iguales, {} rechazadas, {} columnas sin resolver",
				a.contar(Estado.NUEVA), a.contar(Estado.CAMBIA), a.contar(Estado.IGUAL), a.contar(Estado.RECHAZADA),
				a.sinResolver().size());
		return a;
	}

	private static YearMonth mesDe(Lectura l) {
		return l.filas().isEmpty() ? null : YearMonth.from(l.filas().get(0).fecha());
	}

	/**
	 * Función pura (sin base de datos): se prueba con JUnit. El mes es el de la
	 * primera fila con fecha; las fechas de otro mes se rechazan. Una celda vacía
	 * se ignora; "?" u otro código se rechaza.
	 *
	 * @param antes            clave "fecha|idEmpleado" -> código guardado (T1, T2,
	 *                         MT o D)
	 * @param semanasGuardadas lunes de las semanas que ya tienen algo guardado
	 * @param turnoPorCodigo   T1/T2/MT -> id del turno
	 */
	public static Analisis analizarPuro(Lectura lectura, List<Empleado> empleados, Map<String, Long> manual,
			Map<String, String> antes, Set<LocalDate> semanasGuardadas, Map<String, Long> turnoPorCodigo,
			Set<Long> turnosInactivos) {
		List<String> notas = new ArrayList<>(lectura.notas());
		List<String> sinResolver = new ArrayList<>();
		YearMonth mes = mesDe(lectura);

		// 1) Resolver columnas -> empleado
		Map<String, Long> manualNorm = new HashMap<>();
		if (manual != null) {
			manual.forEach((k, v) -> manualNorm.put(normalizar(k), v));
		}
		Map<Long, Empleado> porId = new HashMap<>();
		empleados.forEach(e -> porId.put(e.getId(), e));
		Long[] columna = new Long[lectura.encabezados().size()];
		Set<Long> yaUsados = new HashSet<>();
		for (int i = 0; i < columna.length; i++) {
			String enc = lectura.encabezados().get(i);
			if (enc.isBlank()) {
				continue;
			}
			Long id = resolver(enc, empleados, manualNorm);
			if (id == null) {
				sinResolver.add(enc);
			} else if (!yaUsados.add(id)) {
				sinResolver.add(enc);
				notas.add("La columna \"" + enc + "\" apunta a un empleado que ya tiene otra columna");
			} else {
				columna[i] = id;
			}
		}

		// 2) Clasificar celdas
		List<CeldaImport> celdas = new ArrayList<>();
		Set<LocalDate> fechasVistas = new HashSet<>();
		for (FilaLectura fila : lectura.filas()) {
			boolean repetida = !fechasVistas.add(fila.fecha());
			boolean fueraDeMes = mes != null && !YearMonth.from(fila.fecha()).equals(mes);
			boolean guardada = semanasGuardadas.contains(ProgramacionService.lunesDe(fila.fecha()));
			for (int i = 0; i < columna.length; i++) {
				String crudo = fila.codigos().get(i);
				if (columna[i] == null || crudo == null) {
					continue; // columna sin resolver o celda vacía: no cambia nada
				}
				Long id = columna[i];
				String nombre = porId.get(id).getNombre();
				String codigo = crudo.trim().toUpperCase(Locale.ROOT);
				String previo = antes.get(TurnosExportService.clave(fila.fecha(), id));
				String rechazo = null;
				if (repetida) {
					rechazo = "Fecha repetida en el archivo";
				} else if (fueraDeMes) {
					rechazo = "Fuera del mes " + mes;
				} else if (codigo.equals("?")) {
					rechazo = "Pendiente de confirmar (?)";
				} else if (codigo.equals(TurnosExportService.COD_DOBLE)) {
					if (!ProgramacionService.esFechaDobleTurno(fila.fecha())) {
						rechazo = "DT (doble turno) solo el 24 y el 31 de diciembre";
					} else if (!turnoPorCodigo.containsKey(TurnosExportService.COD_T1)) {
						rechazo = "Para DT hace falta el Turno 1 activo";
					}
				} else if (!codigo.equals(TurnosExportService.COD_DESCANSO)) {
					Long turnoId = turnoPorCodigo.get(codigo);
					if (turnoId == null) {
						rechazo = "Código no válido: " + crudo;
					} else if (turnosInactivos.contains(turnoId) && !codigo.equals(previo)) {
						rechazo = "El turno " + codigo + " está inactivo";
					}
				}
				Estado estado;
				if (rechazo != null) {
					estado = Estado.RECHAZADA;
				} else if (previo == null) {
					estado = Estado.NUEVA;
				} else if (previo.equals(codigo)) {
					estado = Estado.IGUAL;
				} else {
					estado = Estado.CAMBIA;
				}
				celdas.add(new CeldaImport(fila.fecha(), id, nombre, previo, rechazo == null ? codigo : crudo, estado,
						rechazo, guardada));
			}
		}
		return new Analisis(mes, celdas, sinResolver, notas);
	}

	/**
	 * Exacto sin tildes ni mayúsculas; si no, un único empleado cuyo nombre empieza
	 * por el encabezado.
	 */
	static Long resolver(String encabezado, List<Empleado> empleados, Map<String, Long> manualNorm) {
		String n = normalizar(encabezado);
		Long man = manualNorm.get(n);
		if (man != null) {
			return man;
		}
		for (Empleado e : empleados) {
			if (normalizar(e.getNombre()).equals(n)) {
				return e.getId();
			}
		}
		List<Empleado> prefijo = empleados.stream().filter(e -> normalizar(e.getNombre()).startsWith(n)).toList();
		return prefijo.size() == 1 ? prefijo.get(0).getId() : null;
	}

	static String normalizar(String s) {
		if (s == null) {
			return "";
		}
		String sinTildes = Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
		return sinTildes.trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
	}

	/**
	 * Celdas que se aplicarían: nuevas o que cambian, marcadas, y (si protege)
	 * fuera de semanas guardadas.
	 */
	public static List<CeldaImport> aplicables(Analisis analisis, Set<String> marcadas, boolean protegerGuardadas) {
		return analisis.celdas().stream().filter(c -> c.estado() == Estado.NUEVA || c.estado() == Estado.CAMBIA)
				.filter(c -> marcadas == null || marcadas.contains(c.clave()))
				.filter(c -> !(protegerGuardadas && c.semanaGuardada())).toList();
	}

	/**
	 * Función pura: lo guardado en la semana, con las celdas del Excel encima.
	 * Nadie más se toca.
	 */
	static List<Asignacion> mezclar(List<Asignacion> actuales, List<CeldaImport> nuevas,
			Map<String, Long> turnoPorCodigo) {
		Map<String, Asignacion> mapa = new LinkedHashMap<>();
		for (Asignacion a : actuales) {
			mapa.put(TurnosExportService.clave(a.fecha(), a.empleadoId()), a);
		}
		for (CeldaImport c : nuevas) {
			Long turnoId = TurnosExportService.COD_DESCANSO.equals(c.despues()) ? null
					: turnoPorCodigo.get(c.despues());
			mapa.put(c.clave(), new Asignacion(c.fecha(), c.empleadoId(), turnoId));
		}
		return new ArrayList<>(mapa.values());
	}

	/**
	 * Aplica en UNA sola transacción. Por cada semana toca: lee lo guardado, pone
	 * encima solo las celdas aplicables, conserva las encargadas y llama a
	 * guardarSemana (que conserva horas si el turno no cambia y deja su propio
	 * registro de cambios). Si algo falla, no queda nada a medias.
	 */
	@Transactional
	@RequierePermiso(Ventana.TURNOS)
	public Resultado aplicar(Analisis analisis, Set<String> marcadas, boolean protegerGuardadas) {
		List<CeldaImport> aplicar = aplicables(analisis, marcadas, protegerGuardadas);
		long protegidas = analisis.celdas().stream()
				.filter(c -> (c.estado() == Estado.NUEVA || c.estado() == Estado.CAMBIA) && c.semanaGuardada()
						&& protegerGuardadas && (marcadas == null || marcadas.contains(c.clave())))
				.count();

		Map<String, Long> turnoPorCodigo = new HashMap<>();
		for (Turno t : turnoService.listarTodos()) {
			if (t.isActivo()) {
				turnoPorCodigo.put(TurnosExportService.codigoDeEtiqueta(t.getEtiqueta()), t.getId());
			}
		}
		// Un turno inactivo que ya estaba en la celda no se ofrece arriba;
		// guardarSemana lo acepta si no cambia.
		for (Turno t : turnoService.listarTodos()) {
			turnoPorCodigo.putIfAbsent(TurnosExportService.codigoDeEtiqueta(t.getEtiqueta()), t.getId());
		}
		// DT se guarda en el primer turno completo; el horario del doble se pone después de guardar la semana
		List<Turno> dos = programacionService.turnosDelDoble();
		if (!dos.isEmpty()) {
			turnoPorCodigo.put(TurnosExportService.COD_DOBLE, dos.get(0).getId());
		}

		Map<LocalDate, List<CeldaImport>> porSemana = new TreeMap<>();
		for (CeldaImport c : aplicar) {
			porSemana.computeIfAbsent(ProgramacionService.lunesDe(c.fecha()), k -> new ArrayList<>()).add(c);
		}

		int cambios = 0;
		for (Map.Entry<LocalDate, List<CeldaImport>> e : porSemana.entrySet()) {
			LocalDate lunes = e.getKey();
			List<Asignacion> actuales = new ArrayList<>();
			for (DiaProgramado d : programacionService.leerSemana(lunes)) {
				for (Programacion p : d.trabajan()) {
					actuales.add(new Asignacion(d.fecha(), p.getEmpleado().getId(), p.getTurno().getId()));
				}
				for (Empleado emp : d.descansan()) {
					actuales.add(new Asignacion(d.fecha(), emp.getId(), null));
				}
			}
			Map<Long, Long> encargadas = new HashMap<>();
			programacionService.encargadasDeSemana(lunes)
					.forEach((turnoId, emp) -> encargadas.put(turnoId, emp.getId()));

			cambios += programacionService.guardarSemana(lunes, mezclar(actuales, e.getValue(), turnoPorCodigo),
					encargadas);
			// Doble turno (DEC-048): DT lo pone; otro código sobre un doble guardado lo quita
			for (CeldaImport c : e.getValue()) {
				boolean quiere = TurnosExportService.COD_DOBLE.equals(c.despues());
				boolean era = TurnosExportService.COD_DOBLE.equals(c.antes());
				if ((quiere || era) && !TurnosExportService.COD_DESCANSO.equals(c.despues())
						&& programacionService.ajustarDoble(c.fecha(), c.empleadoId(), quiere)) {
					cambios++;
				}
			}
			log.debug("Importar turnos: semana {} con {} celdas", lunes, e.getValue().size());
		}

		Resultado r = new Resultado(porSemana.size(), aplicar.size(), (int) protegidas, cambios);
		if (!aplicar.isEmpty()) {
			auditoriaService.registrarCambio("IMPORTAR_TURNOS",
					"Importar turnos " + analisis.mes() + ": " + r.celdasAplicadas() + " celdas en " + r.semanas()
							+ " semana(s), " + r.cambios() + " cambios, " + r.celdasProtegidas() + " protegidas");
		}
		log.info("Importar turnos aplicado: {} semanas, {} celdas, {} cambios, {} protegidas", r.semanas(),
				r.celdasAplicadas(), r.cambios(), r.celdasProtegidas());
		return r;
	}

	/**
	 * Empleados del sistema, para que el usuario elija a quién corresponde una
	 * columna.
	 */
	public List<Empleado> empleados() {
		return empleadoService.listarTodos();
	}
}