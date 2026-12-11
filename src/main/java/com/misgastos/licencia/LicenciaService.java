package com.misgastos.licencia;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.KeyFactory;
import java.security.MessageDigest;
import java.security.Signature;
import java.security.spec.X509EncodedKeySpec;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.prefs.Preferences;
import java.util.LinkedHashSet;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;

/**
 * Prueba de 3 meses + activación con clave firmada (Ed25519) atada al equipo.
 * Sin Spring: se puede usar directamente con new LicenciaService().
 *
 * Sobre los logs: nunca se registra la clave de licencia, el secreto, el código
 * del equipo ni las rutas de los archivos de control (están escondidas a
 * propósito).
 */
public final class LicenciaService {

	private static final Logger log = LoggerFactory.getLogger(LicenciaService.class);

	public enum Estado {
		LICENCIADA, PRUEBA, VENCIDA
	}

	/**
	 * {@code vence}: último día de la prueba o de la licencia (null si está vencida).
	 * {@code licenciaGuardadaNoValida}: hay una clave guardada en el equipo que no sirve (otro equipo,
	 * vencida o dañada); la pantalla lo avisa para que el cliente pida una nueva.
	 */
	public record Resultado(Estado estado, long diasRestantes, String motivo, LocalDate vence,
			boolean licenciaGuardadaNoValida) {
		public Resultado(Estado estado, long diasRestantes, String motivo) {
			this(estado, diasRestantes, motivo, null, false);
		}
	}

	private record Datos(LocalDate inicio, LocalDate uso) {
	}

	// Clave PÚBLICA (solo sirve para verificar, no para crear claves)
	private static final String CLAVE_PUBLICA = "MCowBQYDK2VwAyEAnpncKEKqgc7VxkMONRpqkfs+S8M6NR6jd32Hdp/GHlM=";

	// NO CAMBIAR en versiones ya entregadas. Con ella se firman las copias de control de la prueba.
	// Si cambia, esas copias dejan de validar y los clientes que aún están en prueba quedan bloqueados.
	private static final String SECRETO = "Kq7vR2mX9pLw4Zt8NfB1sYd6HcJ3uEa5";

	private static final int MESES_PRUEBA = 3;
	private static final String K_DATOS = "d";
	private static final String K_LICENCIA = "l";

	private static final String K_BASE_DATOS = "prueba";

	private final Preferences prefs;
	private final List<Path> archivosDatos;
	private final List<Path> archivosLicencia;
	/** Base del cliente: guarda una copia más de la prueba y la fecha en que se creó en este equipo. */
	private final Path baseDatos;
	/** Se marca al evaluar si hay una clave guardada que no sirve. */
	private boolean licenciaGuardadaNoValida;

	public LicenciaService() {
		this(Preferences.userNodeForPackage(LicenciaService.class),
				Paths.get(System.getProperty("user.home"), "MisGastos"),
				Paths.get(System.getenv().getOrDefault("APPDATA", System.getProperty("user.home")), "MisGastos"));
	}

	/** Para pruebas: carpetas y preferencias aparte, nunca las del equipo. */
	LicenciaService(Preferences prefs, Path carpeta, Path appData) {
		this.prefs = prefs;
		this.archivosDatos = List.of(carpeta.resolve(".ini"), appData.resolve(".cfg"));
		this.archivosLicencia = List.of(carpeta.resolve("licencia.lic"), appData.resolve("licencia.lic"));
		this.baseDatos = carpeta.resolve("misgastos.db");
	}

	// ==================== API PÚBLICA ====================

	public Resultado evaluar() {
		return evaluar(LocalDate.now());
	}

	Resultado evaluar(LocalDate hoy) {
		log.debug("Evaluando la licencia");
		licenciaGuardadaNoValida = false;

		// 1. Leer fecha de inicio y último uso (3 copias firmadas)
		List<String> crudos = new ArrayList<>();
		crudos.add(prefs.get(K_DATOS, null));
		for (Path p : archivosDatos)
			crudos.add(leerArchivo(p));

		List<Datos> validos = new ArrayList<>();
		boolean alterado = false;
		for (String c : crudos) {
			if (c == null)
				continue;
			Datos d = parsear(c);
			if (d == null)
				alterado = true;
			else
				validos.add(d);
		}
		// Copia dentro de la base: viaja con los datos (respaldos, otro equipo). Si no valida se ignora en
		// vez de bloquear, para no castigar una base restaurada o dañada.
		String deBase = leerDeBase();
		if (deBase != null) {
			Datos d = parsear(deBase);
			if (d != null)
				validos.add(d);
			else
				log.warn("La copia de la prueba guardada en la base no es válida; se ignora");
		}
		log.debug("Copias de datos de la prueba: {} válida(s), alterada(s): {}", validos.size(), alterado);

		Datos datos;
		if (!validos.isEmpty()) {
			LocalDate ini = validos.stream().map(Datos::inicio).min(LocalDate::compareTo).get();
			LocalDate uso = validos.stream().map(Datos::uso).max(LocalDate::compareTo).get();
			datos = new Datos(ini, uso);
		} else if (alterado) {
			Optional<Resultado> conLicencia = licenciaVigente(hoy);
			if (conLicencia.isPresent()) {
				log.warn("Datos de la prueba alterados, pero hay una licencia válida");
				return conLicencia.get();
			}
			log.warn("Licencia vencida: los datos de la prueba fueron alterados");
			return new Resultado(Estado.VENCIDA, 0, "Los datos de la prueba fueron alterados");
		} else {
			// Sin ninguna copia: si la base ya existía en este equipo, la prueba cuenta desde que se creó
			// (borrar las copias no la reinicia). Solo una base nueva es un primer arranque de verdad.
			LocalDate creada = primerUsoBase().filter(f -> f.isBefore(hoy)).orElse(hoy);
			if (creada.isBefore(hoy)) {
				log.warn("No hay copias de la prueba, pero la base existe desde antes: la prueba cuenta desde entonces");
			} else {
				log.info("Primer arranque: se inicia el periodo de prueba");
			}
			datos = new Datos(creada, hoy);
		}

		// 2. Reloj atrasado
		if (hoy.isBefore(datos.uso().minusDays(1))) {
			// Con licencia válida no se bloquea; el vencimiento se mide con la fecha más
			// reciente conocida
			Optional<Resultado> conLicencia = licenciaVigente(datos.uso());
			if (conLicencia.isPresent()) {
				log.warn("La fecha del equipo es anterior al último uso, pero hay una licencia válida");
				return conLicencia.get();
			}
			log.warn("Licencia vencida: la fecha del equipo es anterior al último uso registrado");
			return new Resultado(Estado.VENCIDA, 0, "La fecha del equipo es anterior al último uso. Corrígela.");
		}
		datos = new Datos(datos.inicio(), hoy.isAfter(datos.uso()) ? hoy : datos.uso());
		guardarDatos(datos);

		// 3. ¿Hay licencia válida?
		Optional<Resultado> conLicencia = licenciaVigente(hoy);
		if (conLicencia.isPresent()) {
			return conLicencia.get();
		}

		// 4. Periodo de prueba
		LocalDate fin = datos.inicio().plusMonths(MESES_PRUEBA);
		long dias = ChronoUnit.DAYS.between(hoy, fin);
		if (dias >= 0) {
			log.debug("Periodo de prueba: quedan {} día(s)", dias);
			return new Resultado(Estado.PRUEBA, dias, "", fin, licenciaGuardadaNoValida);
		}
		log.warn("Licencia vencida: el periodo de prueba terminó");
		return new Resultado(Estado.VENCIDA, 0, "El periodo de prueba terminó", null, licenciaGuardadaNoValida);
	}

	/**
	 * Devuelve true y guarda la clave si es válida para ESTE equipo y no ha
	 * vencido.
	 */
	public boolean activar(String clave) {
		if (clave == null) {
			log.debug("Activación sin clave");
			return false;
		}
		clave = clave.trim();
		if (validarClave(clave).isEmpty()) {
			log.warn("Activación rechazada: la clave no es válida para este equipo");
			return false;
		}
		prefs.put(K_LICENCIA, clave);
		for (Path p : archivosLicencia)
			escribirArchivo(p, clave);
		log.info("Licencia activada correctamente");
		return true;
	}

	/** Código que el cliente te envía para que generes su clave. */
	public String codigoEquipo() {
		String hex = HexFormat.of().withUpperCase()
				.formatHex(sha256(("MisGastos|" + idMaquina()).getBytes(StandardCharsets.UTF_8))).substring(0, 12);
		return hex.substring(0, 4) + "-" + hex.substring(4, 8) + "-" + hex.substring(8, 12);
	}

	/**
	 * LICENCIADA si alguna de las copias guardadas de la clave (preferencias o
	 * archivos) es válida para este equipo en la fecha indicada; vacío si no hay
	 * clave o ninguna sirve.
	 */
	private Optional<Resultado> licenciaVigente(LocalDate hoy) {
		// Set: si las tres copias son iguales se valida una sola vez
		Set<String> copias = new LinkedHashSet<>();
		String dePrefs = prefs.get(K_LICENCIA, null);
		if (dePrefs != null)
			copias.add(dePrefs.trim());
		for (Path p : archivosLicencia) {
			String c = leerArchivo(p);
			if (c != null)
				copias.add(c);
		}
		if (copias.isEmpty()) {
			log.debug("No hay licencia guardada");
			return Optional.empty();
		}

		LocalDate masLejana = null;
		for (String c : copias) {
			Optional<LocalDate> vence = validarClave(c, hoy);
			if (vence.isPresent() && (masLejana == null || vence.get().isAfter(masLejana))) {
				masLejana = vence.get();
			}
		}
		if (masLejana == null) {
			log.warn("Hay una licencia guardada pero no es válida (otro equipo, vencida o dañada)");
			licenciaGuardadaNoValida = true;
			return Optional.empty();
		}
		long diasLicencia = ChronoUnit.DAYS.between(hoy, masLejana);
		log.info("Licencia válida; días restantes: {}", diasLicencia);
		return Optional.of(new Resultado(Estado.LICENCIADA, diasLicencia, "", masLejana, false));
	}

	// ==================== LICENCIA ====================

	/** La misma llave pública verifica los códigos de soporte (CodigoSoporte, DEC-027). */
	static String clavePublica() {
		return CLAVE_PUBLICA;
	}

	private Optional<LocalDate> validarClave(String clave) {
		return validarClave(clave, LocalDate.now());
	}

	/** Valida la clave midiendo el vencimiento contra la fecha indicada. */
	private Optional<LocalDate> validarClave(String clave, LocalDate hoy) {
		try {
			String[] p = clave.trim().split("\\.");
			if (p.length != 2) {
				log.debug("Clave de licencia con formato incorrecto");
				return Optional.empty();
			}
			Base64.Decoder dec = Base64.getUrlDecoder();
			byte[] payload = dec.decode(p[0]);
			byte[] firma = dec.decode(p[1]);

			Signature s = Signature.getInstance("Ed25519");
			s.initVerify(KeyFactory.getInstance("Ed25519")
					.generatePublic(new X509EncodedKeySpec(Base64.getDecoder().decode(CLAVE_PUBLICA))));
			s.update(payload);
			if (!s.verify(firma)) {
				log.debug("Clave de licencia con firma no válida");
				return Optional.empty();
			}

			String[] d = new String(payload, StandardCharsets.UTF_8).split("\\|");
			if (d.length != 2 || !d[0].equals(codigoEquipo())) {
				log.debug("Clave de licencia de otro equipo o con contenido incorrecto");
				return Optional.empty();
			}

			LocalDate vence = LocalDate.parse(d[1]);
			if (vence.isBefore(hoy)) {
				log.debug("Clave de licencia vencida el {}", vence);
				return Optional.empty();
			}
			return Optional.of(vence);
		} catch (Exception e) {
			// Sin stacktrace completo: puede venir de una clave mal escrita por el usuario
			log.warn("No se pudo validar la clave de licencia ({})", e.getClass().getSimpleName());
			return Optional.empty();
		}
	}

	// ==================== DATOS DE LA PRUEBA ====================

	private void guardarDatos(Datos d) {
		String base = d.inicio() + "|" + d.uso();
		String valor = base + "|" + hmac(base);
		prefs.put(K_DATOS, valor);
		for (Path p : archivosDatos)
			escribirArchivo(p, valor);
		escribirEnBase(valor);
	}

	// ==================== COPIA EN LA BASE ====================

	private String urlBase() {
		return "jdbc:sqlite:" + baseDatos.toString().replace('\\', '/');
	}

	/** Copia firmada guardada en control_licencia (V21); null si no hay base, tabla o copia. */
	private String leerDeBase() {
		if (!Files.exists(baseDatos))
			return null;
		try (Connection c = DriverManager.getConnection(urlBase());
				PreparedStatement ps = c.prepareStatement("SELECT valor FROM control_licencia WHERE clave = ?")) {
			ps.setString(1, K_BASE_DATOS);
			try (ResultSet rs = ps.executeQuery()) {
				return rs.next() ? rs.getString(1) : null;
			}
		} catch (Exception e) {
			log.debug("No se pudo leer la copia de la prueba en la base ({})", e.getClass().getSimpleName());
			return null;
		}
	}

	private void escribirEnBase(String valor) {
		if (!Files.exists(baseDatos))
			return;
		try (Connection c = DriverManager.getConnection(urlBase())) {
			try (Statement st = c.createStatement()) {
				st.execute("PRAGMA busy_timeout = 3000");
			}
			try (PreparedStatement ps = c.prepareStatement(
					"INSERT OR REPLACE INTO control_licencia (clave, valor) VALUES (?, ?)")) {
				ps.setString(1, K_BASE_DATOS);
				ps.setString(2, valor);
				ps.executeUpdate();
			}
		} catch (Exception e) {
			// No impide usar el programa: quedan las otras tres copias
			log.warn("No se pudo guardar la copia de la prueba en la base ({})", e.getClass().getSimpleName());
		}
	}

	/** Día en que el programa creó o adoptó esta base en el equipo (primera migración aplicada). */
	private Optional<LocalDate> primerUsoBase() {
		if (!Files.exists(baseDatos))
			return Optional.empty();
		try (Connection c = DriverManager.getConnection(urlBase());
				Statement st = c.createStatement();
				ResultSet rs = st.executeQuery("SELECT MIN(aplicada_en) FROM schema_migraciones")) {
			String texto = rs.next() ? rs.getString(1) : null;
			return texto == null || texto.length() < 10 ? Optional.empty()
					: Optional.of(LocalDate.parse(texto.substring(0, 10)));
		} catch (Exception e) {
			log.debug("No se pudo leer la fecha de creación de la base ({})", e.getClass().getSimpleName());
			return Optional.empty();
		}
	}

	private Datos parsear(String raw) {
		try {
			String[] p = raw.trim().split("\\|");
			if (p.length != 3) {
				log.warn("Una copia de los datos de la prueba tiene formato incorrecto");
				return null;
			}
			if (!hmac(p[0] + "|" + p[1]).equals(p[2])) {
				log.warn("Una copia de los datos de la prueba no pasó la verificación de firma");
				return null;
			}
			return new Datos(LocalDate.parse(p[0]), LocalDate.parse(p[1]));
		} catch (Exception e) {
			log.warn("Una copia de los datos de la prueba no se pudo leer ({})", e.getClass().getSimpleName());
			return null;
		}
	}

	// ==================== UTILIDADES ====================

	private String hmac(String texto) {
		try {
			Mac mac = Mac.getInstance("HmacSHA256");
			mac.init(new SecretKeySpec(SECRETO.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
			return HexFormat.of().formatHex(mac.doFinal(texto.getBytes(StandardCharsets.UTF_8)));
		} catch (Exception e) {
			log.error("No se pudo calcular la firma de los datos de la licencia", e);
			throw new IllegalStateException(e);
		}
	}

	private byte[] sha256(byte[] datos) {
		try {
			return MessageDigest.getInstance("SHA-256").digest(datos);
		} catch (Exception e) {
			log.error("No se pudo calcular el SHA-256 del código del equipo", e);
			throw new IllegalStateException(e);
		}
	}

	private String idMaquina() {
		try {
			Process proc = new ProcessBuilder("reg", "query", "HKLM\\SOFTWARE\\Microsoft\\Cryptography", "/v",
					"MachineGuid").redirectErrorStream(true).start();
			String salida = new String(proc.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
			proc.waitFor();
			for (String linea : salida.split("\\R")) {
				if (linea.contains("MachineGuid")) {
					String[] t = linea.trim().split("\\s+");
					return t[t.length - 1];
				}
			}
			log.warn("No se encontró el identificador de la máquina en el registro; se usa el nombre del equipo");
		} catch (Exception ignored) {
			// Si cae al plan B, el código del equipo cambia: conviene que quede anotado
			log.warn("No se pudo leer el identificador de la máquina ({}); se usa el nombre del equipo",
					ignored.getClass().getSimpleName());
		}
		return System.getenv().getOrDefault("COMPUTERNAME", "?") + "|" + System.getProperty("user.name");
	}

	private String leerArchivo(Path p) {
		try {
			return Files.exists(p) ? Files.readString(p).trim() : null;
		} catch (Exception e) {
			// No se escribe la ruta: los archivos de control están escondidos a propósito
			log.warn("No se pudo leer un archivo de control de la licencia ({})", e.getClass().getSimpleName());
			return null;
		}
	}

	private void escribirArchivo(Path p, String contenido) {
		try {
			Files.createDirectories(p.getParent());
			Files.writeString(p, contenido);
		} catch (Exception ignored) {
			log.warn("No se pudo escribir un archivo de control de la licencia ({})",
					ignored.getClass().getSimpleName());
		}
	}
}