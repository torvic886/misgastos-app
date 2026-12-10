package com.misgastos.diagnostico;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.pattern.ClassicConverter;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.IThrowableProxy;
import ch.qos.logback.classic.spi.ThrowableProxy;

/**
 * {@code %codigo} en logback-spring.xml: a cada ERROR con excepción le antepone su código
 * («[E-7F3A2] »), el mismo que {@link CodigoError#texto} muestra al usuario. Así cualquier
 * {@code log.error("...", e)} que ya exista queda con código sin tocarlo.
 */
public class ConvertidorCodigo extends ClassicConverter {

    @Override
    public String convert(ILoggingEvent evento) {
        if (!evento.getLevel().isGreaterOrEqual(Level.ERROR)) {
            return "";
        }
        IThrowableProxy proxy = evento.getThrowableProxy();
        if (!(proxy instanceof ThrowableProxy)) {
            return "";
        }
        Throwable error = ((ThrowableProxy) proxy).getThrowable();
        CodigoError.marcarRegistrado(error);
        return "[" + CodigoError.codigo(error) + "] ";
    }
}
