package com.misgastos.service;



import com.misgastos.model.Descanso;
import com.misgastos.model.Empleado;
import com.misgastos.repository.DescansoRepository;
import com.misgastos.repository.EncargadaSemanaRepository;
import com.misgastos.repository.ProgramacionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Pruebas del aviso E y del intercambio de descansos, con la semana del 30/11
 * al 6/12. Todo en memoria: no usa la base de datos real.
 * Notación de cada fila (lunes a domingo): D = descanso, 1 = Turno 1,
 * 2 = Turno 2, M = medio turno, - = celda vacía.
 */
class ProgramacionServiceIntercambioTest {

    private static final LocalDate LUNES = LocalDate.of(2026, 11, 30);
    private static final Long KATHERINE = 1L;
    private static final Long CRISTINA = 2L;
    private static final Long CRISTIAN = 3L;
    private static final Long IVAN = 4L;
    private static final Long MARISELLA = 5L;

    private DescansoRepository descansoRepository;
    private ProgramacionService servicio;

    @BeforeEach
    void preparar() {
        descansoRepository = mock(DescansoRepository.class);
        EmpleadoService empleadoService = mock(EmpleadoService.class);
        when(empleadoService.listarTodos()).thenReturn(List.of(
                empleado(KATHERINE, "Katherine López", true),
                empleado(CRISTINA, "Cristina Arévalo", true),
                empleado(CRISTIAN, "Cristian Angarita", false),
                empleado(IVAN, "Iván Rendón", false),
                empleado(MARISELLA, "Marisella Grajales", false)));
        servicio = new ProgramacionService(mock(ProgramacionRepository.class), descansoRepository,
                mock(EncargadaSemanaRepository.class), mock(FestivoService.class), empleadoService,
                mock(TurnoService.class), mock(AuditoriaService.class), mock(HorarioEspecialService.class),
                mock(NovedadService.class), mock(PreferenciaService.class));
    }

    // ---------- Ayudas ----------

    private static Empleado empleado(Long id, String nombre, boolean encargada) {
        Empleado e = new Empleado();
        e.setId(id);
        e.setNombre(nombre);
        e.setEsEncargada(encargada);
        e.setFechaIngreso(LocalDate.of(2026, 1, 1));
        return e;
    }

    /** La semana del 30/11 tal como está guardada hoy. */
    private static Map<Long, String> semanaBase() {
        Map<Long, String> f = new LinkedHashMap<>();
        f.put(KATHERINE, "D 1 1 1 1 1 1");
        f.put(CRISTINA, "2 D 2 2 2 2 2");
        f.put(CRISTIAN, "1 1 D 1 1 1 1");
        f.put(IVAN, "1 2 2 D 2 2 2");
        f.put(MARISELLA, "2 2 1 2 M M D");
        return f;
    }

    private static List<ProgramacionService.Asignacion> celdas(Map<Long, String> filas) {
        List<ProgramacionService.Asignacion> r = new ArrayList<>();
        for (Map.Entry<Long, String> en : filas.entrySet()) {
            String[] partes = en.getValue().split(" ");
            for (int d = 0; d < 7; d++) {
                String p = partes[d];
                if (p.equals("-")) {
                    continue;
                }
                Long turno = switch (p) {
                case "D" -> null;
                case "1" -> 1L;
                case "2" -> 2L;
                default -> 3L;
                };
                r.add(new ProgramacionService.Asignacion(LUNES.plusDays(d), en.getKey(), turno));
            }
        }
        return r;
    }

    private ProgramacionService.ResultadoIntercambio intercambio(Map<Long, String> filas) {
        return servicio.proponerIntercambio(LUNES, celdas(filas));
    }

    private List<String> avisosDelDomingo(Map<Long, String> filas) {
        return servicio.avisos(LUNES, celdas(filas)).stream()
                .filter(a -> a.fecha().equals(LUNES.plusDays(6))).map(ProgramacionService.Aviso::mensaje).toList();
    }

    // ---------- Intercambio ----------

    @Test
    void semanaBaseNoProponeNada() {
        var r = intercambio(semanaBase());
        assertThat(r.propuesta()).isNull();
        assertThat(r.mensaje()).contains("Ninguna encargada");
    }

    @Test
    void katherineTrabajaElLunesIntercambiaConMarisella() {
        Map<Long, String> f = semanaBase();
        f.put(KATHERINE, "1 1 1 1 1 1 1");
        var p = intercambio(f).propuesta();
        assertThat(p).isNotNull();
        assertThat(p.encargadaId()).isEqualTo(KATHERINE);
        assertThat(p.rotativoId()).isEqualTo(MARISELLA);
        assertThat(p.diaSobrante()).isEqualTo(LUNES);
        assertThat(p.domingo()).isEqualTo(LUNES.plusDays(6));
        // Los otros tres del lunes: Cristina 2, Cristian 1, Iván 1 -> Katherine pasa al turno 2 (2+2)
        assertThat(p.turnoEncargadaSobrante()).isEqualTo(2L);
        // Marisella toma el turno que Katherine tenía el domingo (turno 1)
        assertThat(p.turnoRotativoDomingo()).isEqualTo(1L);
    }

    @Test
    void cristianEnDomingoSeProponeConCristian() {
        Map<Long, String> f = semanaBase();
        f.put(KATHERINE, "1 1 1 1 1 1 1");
        f.put(CRISTIAN, "1 1 D 1 1 1 D");
        f.put(MARISELLA, "2 2 1 2 M M 2");
        var p = intercambio(f).propuesta();
        assertThat(p).isNotNull();
        assertThat(p.rotativoId()).isEqualTo(CRISTIAN);
    }

    @Test
    void dosPersonasEnDomingoNoProponeNada() {
        Map<Long, String> f = semanaBase();
        f.put(KATHERINE, "1 1 1 1 1 1 1");
        f.put(CRISTIAN, "1 1 D 1 1 1 D");
        var r = intercambio(f);
        assertThat(r.propuesta()).isNull();
        assertThat(r.mensaje()).contains("descansan 2 personas");
    }

    @Test
    void semanaIncompletaNoProponeNada() {
        Map<Long, String> f = semanaBase();
        f.put(KATHERINE, "- 1 1 1 1 1 1");
        var r = intercambio(f);
        assertThat(r.propuesta()).isNull();
        assertThat(r.mensaje()).contains("incompleta");
    }

    @Test
    void siLaOtraEncargadaTieneElDomingoNoProponeNada() {
        Map<Long, String> f = semanaBase();
        f.put(KATHERINE, "1 1 1 1 1 1 1");
        f.put(CRISTINA, "2 D 2 2 2 2 D");
        f.put(MARISELLA, "2 2 1 2 M M 1");
        var r = intercambio(f);
        assertThat(r.propuesta()).isNull();
        assertThat(r.mensaje()).contains("ya lo tiene");
    }

    @Test
    void dosEncargadasSinDescansoEmpataSeEligeElIdMenor() {
        Map<Long, String> f = semanaBase();
        f.put(KATHERINE, "1 1 1 1 1 1 1");
        f.put(CRISTINA, "2 2 2 2 2 2 2");
        var p = intercambio(f).propuesta();
        assertThat(p).isNotNull();
        assertThat(p.encargadaId()).isEqualTo(KATHERINE);

        List<String> avisos = avisosDelDomingo(f).stream().filter(m -> m.contains("según el historial")).toList();
        assertThat(avisos).hasSize(1);
        assertThat(avisos.get(0)).contains("le toca a Katherine").contains("empate");
    }

    @Test
    void dosEncargadasSinDescansoDecideElHistorialYElAvisoCoincideConElBoton() {
        // Katherine ya descansó el domingo 22/11; Cristina nunca: le toca a Cristina
        Descanso previo = new Descanso();
        previo.setFecha(LocalDate.of(2026, 11, 22));
        previo.setEmpleado(empleado(KATHERINE, "Katherine López", true));
        when(descansoRepository.findAll()).thenReturn(List.of(previo));

        Map<Long, String> f = semanaBase();
        f.put(KATHERINE, "1 1 1 1 1 1 1");
        f.put(CRISTINA, "2 2 2 2 2 2 2");

        var p = intercambio(f).propuesta();
        assertThat(p).isNotNull();
        assertThat(p.encargadaId()).isEqualTo(CRISTINA);

        List<String> avisos = avisosDelDomingo(f).stream().filter(m -> m.contains("según el historial")).toList();
        assertThat(avisos).hasSize(1);
        assertThat(avisos.get(0)).contains("le toca a Cristina").doesNotContain("empate");
    }

    // ---------- Aviso E ----------

    @Test
    void avisoESimpleCuandoLaOtraEncargadaDescansaEntreSemana() {
        Map<Long, String> f = semanaBase();
        f.put(KATHERINE, "1 1 1 1 1 1 1");
        List<String> avisos = avisosDelDomingo(f);
        assertThat(avisos).anyMatch(m -> m.contains("Katherine") && m.contains("le toca descansar el domingo"));
        assertThat(avisos).noneMatch(m -> m.contains("según el historial"));
    }

    @Test
    void semanaBaseNoDaAvisoE() {
        assertThat(avisosDelDomingo(semanaBase())).noneMatch(m -> m.contains("le toca"));
    }
}