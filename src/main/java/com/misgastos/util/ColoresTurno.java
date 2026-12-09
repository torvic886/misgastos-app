package com.misgastos.util;

import com.misgastos.model.Turno;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Colores de los turnos en el calendario y en «Programar semana» (UI-03). Los valores viven en
 * styles.css como colores con nombre ({@code -turno-1-fondo}, {@code -turno-1-texto}...); aquí solo
 * se decide qué turno lleva cuál. Cada par es {fondo, texto}, listo para un estilo en línea.
 */
public final class ColoresTurno {

    public static final String[] AZUL = { "-turno-1-fondo", "-turno-1-texto" };
    public static final String[] VERDE = { "-turno-2-fondo", "-turno-2-texto" };
    public static final String[] NARANJA = { "-turno-medio-fondo", "-turno-medio-texto" };
    public static final String[] MORADO = { "-turno-otro-fondo", "-turno-otro-texto" };
    public static final String[] GRIS = { "-turno-descanso-fondo", "-turno-descanso-texto" };

    private ColoresTurno() {
    }

    /** Turno completo 1 = azul, el 2 = verde, otros = morado; el medio turno ({@code etiquetaMedio}) = naranja. */
    public static Map<Long, String[]> porTurno(List<Turno> turnos, String etiquetaMedio) {
        Map<Long, String[]> colores = new HashMap<>();
        int indice = 0;
        for (Turno t : turnos) {
            if (etiquetaMedio.equals(t.getEtiqueta())) {
                colores.put(t.getId(), NARANJA);
            } else {
                colores.put(t.getId(), indice == 0 ? AZUL : indice == 1 ? VERDE : MORADO);
                indice++;
            }
        }
        return colores;
    }
}
