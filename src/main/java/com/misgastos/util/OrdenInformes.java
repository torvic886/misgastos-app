package com.misgastos.util;

import java.util.ArrayList;
import java.util.List;
import java.util.prefs.Preferences;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** El orden de la lista de informes que eligió el usuario, guardado en este equipo (DEC-115). */
public final class OrdenInformes {

    public static final String CLAVE = "ordenInformes";
    private static final Logger log = LoggerFactory.getLogger(OrdenInformes.class);

    private OrdenInformes() {
    }

    /** La lista en el orden guardado. Un informe nuevo queda al final y uno que ya no existe se ignora. */
    public static List<String> aplicar(List<String> originales, List<String> guardados) {
        List<String> quedan = new ArrayList<>(originales);
        List<String> orden = new ArrayList<>();
        for (String nombre : guardados) {
            quedan.stream().filter(t -> NombreArchivo.limpiar(t).equals(nombre)).findFirst().ifPresent(t -> {
                orden.add(t);
                quedan.remove(t);
            });
        }
        orden.addAll(quedan);
        return orden;
    }

    public static List<String> leer(List<String> originales) {
        try {
            return aplicar(originales, preferencias().get(CLAVE, "").lines().toList());
        } catch (RuntimeException e) {
            log.warn("No se pudo leer el orden de los informes", e);
            return originales;
        }
    }

    /** Con el orden original no se guarda nada: así un cambio futuro de ese orden también se ve. */
    public static void guardar(List<String> orden, List<String> originales) {
        if (orden.equals(originales)) {
            preferencias().remove(CLAVE);
        } else {
            preferencias().put(CLAVE, orden.stream().map(NombreArchivo::limpiar).collect(Collectors.joining("\n")));
        }
    }

    private static Preferences preferencias() {
        return Preferences.userNodeForPackage(OrdenInformes.class);
    }
}
