package com.misgastos.diagnostico;

import java.nio.file.Path;
import java.time.LocalDateTime;

/** Un registro del log: la línea de cabecera y, si existe, la excepción con su traza. */
/**
 * Una línea del registro. {@code contexto} es «usuario · pantalla» (vacío en líneas
 * anteriores a que existiera o antes de iniciar sesión).
 */
public record EntradaLog(LocalDateTime fecha, String nivel, String hilo, String contexto, String clase,
                         String mensaje, String detalle, Path archivo) {

    public boolean tieneDetalle() {
        return detalle != null && !detalle.isBlank();
    }
}