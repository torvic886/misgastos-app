package com.misgastos.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.misgastos.service.ArchivoPlano.Contenido;
import com.misgastos.service.ArchivoPlano.MaquinaArchivo;
import com.misgastos.service.PlanoService.ZonaPlano;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Archivo del plano (DEC-061): exportar y volver a leer deja el mismo plano; un archivo ajeno se rechaza. */
class ArchivoPlanoTest {

    private static Contenido ejemplo() {
        List<ZonaPlano> zonas = List.of(
                new ZonaPlano("A", "Zona A", "#6366F1", 3, GeometriaPlano.rectangulo(10, 10, 100, 50)),
                new ZonaPlano("Z", "Zona\tcon tab", "#10B981", null, GeometriaPlano.puntos(0, 0, 50.5, 0, 25, 40)));
        List<MaquinaArchivo> maquinas = List.of(new MaquinaArchivo(1001, 40, 30.5, 90, 44, 30),
                new MaquinaArchivo(1002, 120, 60, 0, 44, 30));
        return new Contenido(PlanoService.elementosIniciales(), zonas, maquinas);
    }

    @Test
    void exportarYLeerDevuelveElMismoPlano() {
        Contenido leido = ArchivoPlano.leer(ArchivoPlano.escribir(ejemplo()));

        // Los puntos se redondean a un decimal, igual que al guardarlos en la base (GeometriaPlano.aTexto)
        assertThat(leido.elementos()).isEqualTo(PlanoService.elementosIniciales().stream()
                .map(e -> new PlanoService.ElementoPlano(e.tipo(), e.etiqueta(),
                        GeometriaPlano.desdeTexto(GeometriaPlano.aTexto(e.vertices()))))
                .toList());
        assertThat(leido.maquinas()).isEqualTo(ejemplo().maquinas());
        assertThat(leido.zonas()).hasSize(2);
        assertThat(leido.zonas().get(0)).isEqualTo(ejemplo().zonas().get(0));
        ZonaPlano z = leido.zonas().get(1);
        assertThat(z.nombre()).isEqualTo("Zona con tab");
        assertThat(z.capacidad()).isNull();
        assertThat(z.vertices()).isEqualTo(ejemplo().zonas().get(1).vertices());
    }

    @Test
    void aceptaSaltosDeLineaDeWindowsYMarcaUtf8() {
        String texto = "﻿" + ArchivoPlano.escribir(ejemplo()).replace("\n", "\r\n");
        assertThat(ArchivoPlano.leer(texto).maquinas()).hasSize(2);
    }

    @Test
    void rechazaUnArchivoQueNoEsUnPlano() {
        assertThatThrownBy(() -> ArchivoPlano.leer("codigo;nombre\n1001;Maquina"))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("no es un plano");
    }

    @Test
    void indicaLaLineaQueFalla() {
        String texto = ArchivoPlano.CABECERA + "\nELEMENTO\tCONTORNO\t\t0,0;10,0;10,10\nMAQUINA\t1001\tx\t1\t0\t44\t30\n";
        assertThatThrownBy(() -> ArchivoPlano.leer(texto)).hasMessageContaining("Línea 3");
    }

    @Test
    void rechazaMaquinaRepetidaYPlanoSinContorno() {
        String repetida = ArchivoPlano.CABECERA + "\nELEMENTO\tCONTORNO\t\t0,0;10,0;10,10\n"
                + "MAQUINA\t1001\t1\t1\t0\t44\t30\nMAQUINA\t1001\t2\t2\t0\t44\t30\n";
        assertThatThrownBy(() -> ArchivoPlano.leer(repetida)).hasMessageContaining("dos veces");
        assertThatThrownBy(() -> ArchivoPlano.leer(ArchivoPlano.CABECERA + "\n"))
                .hasMessageContaining("contorno");
    }
}
