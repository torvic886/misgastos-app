package com.misgastos.diagnostico;

import ch.qos.logback.classic.pattern.ClassicConverter;
import ch.qos.logback.classic.spi.ILoggingEvent;

/**
 * {@code %contexto} en logback-spring.xml: escribe «{usuario · pantalla} » antes de la clase,
 * o nada si todavía no hay sesión. LectorLogs lo separa al leer.
 */
public class ConvertidorContexto extends ClassicConverter {

    @Override
    public String convert(ILoggingEvent evento) {
        String texto = ContextoLog.texto();
        return texto.isEmpty() ? "" : "{" + texto + "} ";
    }
}
