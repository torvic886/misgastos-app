package com.misgastos.service;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.misgastos.model.Lectura;
import com.misgastos.model.Maquina;
import com.misgastos.repository.LecturaRepository;
import com.misgastos.repository.MaquinaRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.springframework.test.util.ReflectionTestUtils;

/** Máquinas y lecturas inventadas para «Utilidad por meses», con los servicios de verdad. */
public final class UtilidadMensualDatos {

    final LecturaService lecturas = new LecturaService();
    final MaquinaService maquinas = new MaquinaService();
    private final List<Maquina> todas = new ArrayList<>();
    private final List<Lectura> validas = new ArrayList<>();

    UtilidadMensualDatos() {
        LecturaRepository repositorio = mock(LecturaRepository.class);
        when(repositorio.validasDeTodasLasMaquinas()).thenAnswer(i -> validas);
        MaquinaRepository repositorioMaquinas = mock(MaquinaRepository.class);
        when(repositorioMaquinas.findAll()).thenAnswer(i -> todas);
        when(repositorioMaquinas.findByActivaTrueOrderByCodigoAsc())
            .thenAnswer(i -> todas.stream().filter(Maquina::isActiva).toList());
        when(repositorioMaquinas.findByActivaFalseOrderByFechaBajaDesc())
            .thenAnswer(i -> todas.stream().filter(m -> !m.isActiva()).toList());
        ReflectionTestUtils.setField(lecturas, "lecturaRepository", repositorio);
        ReflectionTestUtils.setField(lecturas, "maquinaRepository", repositorioMaquinas);
        ReflectionTestUtils.setField(maquinas, "maquinaRepository", repositorioMaquinas);
    }

    /** Listo para la pantalla: tres máquinas con lecturas en los dos últimos años. */
    public static UtilidadMensualService servicio() {
        UtilidadMensualDatos datos = new UtilidadMensualDatos();
        LocalDate inicio = LocalDate.now().withDayOfYear(1).minusYears(1);
        for (int i = 0; i < 3; i++) {
            Maquina m = datos.maquina(101 + i, "Máquina inventada " + i, true);
            datos.lectura(m, inicio.minusDays(1), Lectura.INICIAL, 0);
            for (int mes = 0; mes < 24; mes++) {
                datos.lectura(m, inicio.plusMonths(mes).plusDays(15), Lectura.NORMAL, 1_000_000 + mes * 10_000L);
            }
        }
        return datos.informe();
    }

    UtilidadMensualService informe() {
        UtilidadMensualService informe = new UtilidadMensualService();
        ReflectionTestUtils.setField(informe, "lecturaService", lecturas);
        ReflectionTestUtils.setField(informe, "maquinaService", maquinas);
        return informe;
    }

    ContadoresInformeService casino() {
        ContadoresInformeService casino = new ContadoresInformeService();
        ReflectionTestUtils.setField(casino, "lecturaService", lecturas);
        ReflectionTestUtils.setField(casino, "maquinaService", maquinas);
        return casino;
    }

    Maquina maquina(long codigo, String nombre, boolean activa) {
        Maquina m = new Maquina();
        m.setId(codigo);
        m.setCodigo(codigo);
        m.setNombre(nombre);
        m.setSerial("SER-" + codigo);
        m.setJuego("Juego " + codigo % 5);
        m.setDenominacion(BigDecimal.ONE);
        m.setActiva(activa);
        todas.add(m);
        return m;
    }

    /** Agrega una lectura que deja esa utilidad frente a la anterior de la misma máquina. */
    void lectura(Maquina m, LocalDate fecha, String tipo, long utilidad) {
        Lectura anterior = validas.stream().filter(l -> l.getMaquina() == m).reduce((a, b) -> b).orElse(null);
        Lectura l = new Lectura();
        l.setId(validas.size() + 1L);
        l.setMaquina(m);
        l.setFecha(fecha);
        l.setPeriodo(1);
        l.setTipo(tipo);
        l.setDenominacion(BigDecimal.ONE);
        l.setContadorIn((anterior == null ? 0 : anterior.getContadorIn()) + 5_000_000 + utilidad);
        l.setContadorOut((anterior == null ? 0 : anterior.getContadorOut()) + 5_000_000);
        validas.add(l);
    }
}
