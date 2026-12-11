package com.misgastos.licencia;

import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.hibernate.resource.jdbc.spi.StatementInspector;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import jakarta.persistence.PersistenceException;

/**
 * Modo solo consulta: cuando la prueba terminó y el cliente elige «Solo consultar», el programa deja ver y
 * exportar todo, pero no guardar cambios. El bloqueo es uno solo y central: Hibernate pasa aquí cada
 * sentencia SQL antes de ejecutarla y se rechazan INSERT, UPDATE, DELETE y REPLACE, salvo en las tablas
 * que hacen falta para entrar y exportar (registro de cambios, sesiones recordadas y comprobantes).
 */
public final class ModoSoloConsulta implements StatementInspector {

    /**
	 * 
	 */
	private static final long serialVersionUID = 1L;

	private static final Logger log = LoggerFactory.getLogger(ModoSoloConsulta.class);

    public static final String MENSAJE = "El periodo de prueba terminó: el programa está en modo solo consulta. "
            + "Puedes ver y exportar tus datos; para guardar cambios activa tu licencia en Respaldo → «Activar / renovar».";

    /** Tablas que se pueden escribir aun en solo consulta. */
    static final Set<String> PERMITIDAS = Set.of("auditoria_logs", "sesiones_recordadas", "comprobante_nomina",
            "exportacion_recibo");

    private static final Pattern ESCRITURA = Pattern.compile(
            "^\\s*(?:/\\*.*?\\*/\\s*)*(insert(?:\\s+or\\s+\\w+)?\\s+into|replace\\s+into|update(?:\\s+or\\s+\\w+)?|delete\\s+from)\\s+[\"`\\[]?(\\w+)",
            Pattern.CASE_INSENSITIVE | Pattern.DOTALL);

    private static volatile boolean activo;

    public static boolean activo() {
        return activo;
    }

    public static void activar() {
        if (!activo) {
            log.warn("Modo solo consulta activado: la prueba terminó y no hay licencia");
        }
        activo = true;
    }

    public static void desactivar() {
        if (activo) {
            log.info("Modo solo consulta desactivado");
        }
        activo = false;
    }

    @Override
    public String inspect(String sql) {
        if (activo && bloquea(sql)) {
            log.warn("Escritura rechazada en modo solo consulta");
            throw new SoloConsultaException();
        }
        return sql;
    }

    /** true si la sentencia escribe en una tabla que no está entre las permitidas. */
    static boolean bloquea(String sql) {
        if (sql == null) {
            return false;
        }
        Matcher m = ESCRITURA.matcher(sql);
        if (!m.find()) {
            return false;
        }
        return !PERMITIDAS.contains(m.group(2).toLowerCase(Locale.ROOT));
    }

    /** Lo que ve el usuario al intentar guardar. */
    /**
     * Es PersistenceException para que Spring la traduzca conservando el mensaje, también cuando el
     * rechazo ocurre al confirmar la transacción.
     */
    public static final class SoloConsultaException extends PersistenceException {
        private static final long serialVersionUID = 1L;

        public SoloConsultaException() {
            super(MENSAJE);
        }
    }
}
