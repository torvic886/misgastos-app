package com.misgastos.service;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** DEC-065: colores del mapa de calor escogidos por el usuario, guardados en el equipo (aquí, en memoria). */
class PaletaMapaCalorTest {

    private final String[] guardado = new String[1];

    @BeforeEach
    void enMemoria() {
        guardado[0] = null;
        PaletaMapaCalor.usarAlmacen(new PaletaMapaCalor.Almacen() {
            @Override
            public String leer() {
                return guardado[0];
            }

            @Override
            public void guardar(String valor) {
                guardado[0] = valor;
            }

            @Override
            public void borrar() {
                guardado[0] = null;
            }
        });
    }

    @AfterEach
    void limpiar() {
        guardado[0] = null;
        PaletaMapaCalor.usarAlmacen(new PaletaMapaCalor.Almacen() {
            @Override
            public String leer() {
                return null;
            }

            @Override
            public void guardar(String valor) {
            }

            @Override
            public void borrar() {
            }
        });
    }

    @Test
    void sinNadaGuardadoUsaLaPredeterminada() {
        assertArrayEquals(new String[] { "#9333EA", "#3B82F6", "#10B981" }, PaletaMapaCalor.actual());
        assertTrue(PaletaMapaCalor.esPredeterminada());
    }

    @Test
    void guardarCambiaLosColoresDelMapaYRestablecerLosDevuelve() {
        PaletaMapaCalor.guardar("#ff0000", "#FFFF00", "#00ff00");
        assertEquals("#FF0000,#FFFF00,#00FF00", guardado[0]);
        assertArrayEquals(new String[] { "#FF0000", "#FFFF00", "#00FF00" }, PaletaMapaCalor.actual());
        assertArrayEquals(new int[] { 255, 0, 0 }, MapaCalorService.color(0));
        assertArrayEquals(new int[] { 255, 255, 0 }, MapaCalorService.color(0.5));
        assertArrayEquals(new int[] { 0, 255, 0 }, MapaCalorService.color(1));

        PaletaMapaCalor.restablecer();
        assertNull(guardado[0]);
        assertArrayEquals(PaletaMapaCalor.PREDETERMINADA, PaletaMapaCalor.actual());
    }

    @Test
    void unValorDanadoVuelveALaPredeterminadaYUnColorMalEscritoSeRechaza() {
        assertArrayEquals(PaletaMapaCalor.PREDETERMINADA, PaletaMapaCalor.leer("#FF0000,azul,#00FF00"));
        assertArrayEquals(PaletaMapaCalor.PREDETERMINADA, PaletaMapaCalor.leer("#FF0000,#00FF00"));
        assertThrows(IllegalArgumentException.class, () -> PaletaMapaCalor.guardar("#FF0000", "rojo", "#00FF00"));
        assertNull(guardado[0], "si un color es inválido no se guarda nada");
    }
}
