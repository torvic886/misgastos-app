package com.misgastos.service;

import com.misgastos.diagnostico.PermisosCarpeta;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Al terminar de arrancar (DT-008): limpia las sesiones de «Recordarme» vencidas o sin proteger y
 * avisa en el registro si la carpeta de datos la puede leer alguna cuenta ajena.
 * Nunca impide el arranque.
 */
@Slf4j
@Component
public class RevisionSeguridadArranque {

    private final SesionRecordadaService sesiones;

    public RevisionSeguridadArranque(SesionRecordadaService sesiones) {
        this.sesiones = sesiones;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void revisar() {
        try {
            sesiones.limpiarAlArrancar();
        } catch (Exception e) {
            log.warn("No se pudieron limpiar las sesiones recordadas", e);
        }
        revisarPermisos(Paths.get(System.getProperty("user.home"), "MisGastos"));
    }

    void revisarPermisos(Path carpeta) {
        try {
            List<String> ajenas = PermisosCarpeta.cuentasAjenas(carpeta);
            if (ajenas.isEmpty()) {
                log.debug("Permisos de la carpeta de datos: solo la cuenta propia, el sistema y los administradores");
            } else {
                log.warn("La carpeta de datos (base, respaldos y licencia) la pueden leer otras cuentas: {}. "
                        + "Revisa sus permisos en Propiedades > Seguridad (DT-008)", String.join(", ", ajenas));
            }
        } catch (Exception e) {
            log.debug("No se pudieron leer los permisos de la carpeta de datos", e);
        }
    }
}
