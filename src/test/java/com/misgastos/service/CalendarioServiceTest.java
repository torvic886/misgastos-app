package com.misgastos.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.misgastos.model.Festivo;
import com.misgastos.model.Tarea;
import com.misgastos.model.TareaFija;
import com.misgastos.model.TareaFija.Frecuencia;
import com.misgastos.model.NotaCalendario;
import com.misgastos.model.Usuario;
import com.misgastos.repository.NotaCalendarioRepository;
import com.misgastos.repository.TareaFijaRepository;
import com.misgastos.repository.UsuarioRepository;
import com.misgastos.service.CalendarioService.Evento;
import com.misgastos.service.CalendarioService.Tipo;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentMatchers;
import org.mockito.Mockito;

/** Calendario del negocio (DEC-069, TAR-019 a TAR-025), con tareas y festivos inventados. */
class CalendarioServiceTest {

    private static final LocalDate HOY = LocalDate.of(2026, 12, 18);

    private TareaService tareas;
    private TareaFijaRepository fijas;
    private FestivoService festivos;
    private NotaCalendarioRepository notas;
    private UsuarioRepository usuarios;
    private SesionActual sesion;
    private CalendarioService servicio;

    @BeforeEach
    void preparar() {
        tareas = mock(TareaService.class);
        fijas = mock(TareaFijaRepository.class);
        festivos = mock(FestivoService.class);
        notas = mock(NotaCalendarioRepository.class);
        usuarios = mock(UsuarioRepository.class);
        sesion = new SesionActual();
        servicio = new CalendarioService(tareas, fijas, festivos, notas, usuarios, sesion,
                mock(AuditoriaService.class));
        when(notas.findAll()).thenReturn(List.of());
        when(festivos.listarEntre(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31)))
                .thenReturn(List.of(festivo(LocalDate.of(2026, 12, 25), "Navidad")));
    }

    private static Festivo festivo(LocalDate f, String nombre) {
        Festivo x = new Festivo();
        x.setFecha(f);
        x.setNombre(nombre);
        return x;
    }

    private static Tarea tarea(String titulo, LocalDate vence, Tarea.Prioridad prioridad, Long fijaId, String periodo) {
        Tarea t = new Tarea();
        t.setTitulo(titulo);
        t.setFechaLimite(vence);
        t.setPrioridad(prioridad);
        t.setEstado(Tarea.PENDIENTE);
        t.setTareaFijaId(fijaId);
        t.setPeriodo(periodo);
        return t;
    }

    private static TareaFija fija(long id, String nombre, Frecuencia f, int dia) {
        TareaFija x = new TareaFija();
        x.setId(id);
        x.setNombre(nombre);
        x.setFrecuencia(f);
        x.setDia(dia);
        x.setActiva(true);
        x.setCreadaEn(LocalDate.of(2026, 1, 1).atStartOfDay());
        return x;
    }

    private List<Evento> diciembre(boolean admin, LocalDate licencia) {
        return servicio.eventos(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31), HOY, admin, licencia);
    }

    private static List<Evento> del(List<Evento> l, int dia) {
        return l.stream().filter(e -> e.fecha().getDayOfMonth() == dia).toList();
    }

    @Test
    void lasTareasVanEnSuDiaYLasAltasPrimero() {
        when(tareas.todas()).thenReturn(List.of(
                tarea("Normal del 21", LocalDate.of(2026, 12, 21), Tarea.Prioridad.NORMAL, null, null),
                tarea("Alta del 21", LocalDate.of(2026, 12, 21), Tarea.Prioridad.ALTA, null, null),
                tarea("Vencida del 10", LocalDate.of(2026, 12, 10), Tarea.Prioridad.NORMAL, null, null),
                tarea("De enero", LocalDate.of(2027, 1, 4), Tarea.Prioridad.NORMAL, null, null)));
        when(fijas.findByActivaTrue()).thenReturn(List.of());
        List<Evento> l = diciembre(false, null);
        assertEquals(List.of("Alta del 21", "Normal del 21"), del(l, 21).stream().map(Evento::texto).toList());
        assertEquals("Vencida del 10", del(l, 10).get(0).texto(), "la vencida queda en su día, no se mueve a hoy");
        assertTrue(l.stream().noneMatch(e -> "De enero".equals(e.texto())), "fuera del rango no sale");
    }

    @Test
    void pendientesJuntaVencidasHoyYProximasSinHechasNiNotasSueltas() {
        Tarea hecha = tarea("Ya hecha", LocalDate.of(2026, 12, 2), Tarea.Prioridad.NORMAL, null, null);
        hecha.setEstado(Tarea.HECHA);
        Tarea dePrimeraHora = tarea("De hoy a las 8", HOY, Tarea.Prioridad.NORMAL, null, null);
        dePrimeraHora.setHoraLimite(LocalTime.of(8, 0));
        when(tareas.todas()).thenReturn(List.of(hecha, dePrimeraHora,
                tarea("Vencida de octubre", LocalDate.of(2026, 10, 5), Tarea.Prioridad.NORMAL, null, null),
                tarea("De hoy", HOY, Tarea.Prioridad.NORMAL, null, null),
                tarea("En 14 días", HOY.plusDays(14), Tarea.Prioridad.NORMAL, null, null),
                tarea("En 15 días", HOY.plusDays(15), Tarea.Prioridad.NORMAL, null, null)));
        when(fijas.findByActivaTrue()).thenReturn(List.of(fija(7, "Pagar arriendo", Frecuencia.MES, 28)));
        when(notas.findAll()).thenReturn(List.of(
                nota("Día de pagos", LocalDate.of(2026, 1, 1), NotaCalendario.Repeticion.MES),
                nota("Viene el técnico", LocalDate.of(2026, 12, 20), NotaCalendario.Repeticion.UNA)));

        CalendarioService.Pendientes p = servicio.pendientes(HOY.atTime(10, 0));

        assertEquals(List.of("Vencida de octubre", "De hoy a las 8"), p.vencidas().stream().map(Evento::texto).toList());
        assertEquals(List.of("De hoy"), p.hoy().stream().map(Evento::texto).toList());
        assertEquals(List.of("Pagar arriendo", "Día de pagos", "En 14 días"),
                p.proximas().stream().map(Evento::texto).toList());
    }

    @Test
    void notasFestivosYLicenciaSoloParaElAdministradorGeneral() {
        when(tareas.todas()).thenReturn(List.of());
        when(fijas.findByActivaTrue()).thenReturn(List.of());
        when(notas.findAll()).thenReturn(List.of(nota("Nomina", LocalDate.of(2026, 1, 16), NotaCalendario.Repeticion.MES),
                nota("Viene el técnico", LocalDate.of(2026, 12, 3), NotaCalendario.Repeticion.UNA)));
        List<Evento> l = diciembre(false, LocalDate.of(2026, 12, 30));
        assertEquals(Tipo.NOTA, del(l, 16).get(0).tipo());
        assertEquals("Nomina", del(l, 16).get(0).texto());
        assertEquals("Viene el técnico", del(l, 3).get(0).texto());
        assertEquals(2, l.stream().filter(e -> e.tipo() == Tipo.NOTA).count());
        assertEquals("Navidad", del(l, 25).get(0).texto());
        assertEquals(Tipo.FESTIVO, del(l, 25).get(0).tipo(), "la guardada no se repite como calculada");
        assertEquals(1, del(l, 25).size());
        assertEquals(Tipo.FESTIVO_CALCULADO, del(l, 8).get(0).tipo(), "Inmaculada Concepción, sin cargar");
        assertTrue(l.stream().noneMatch(e -> e.tipo() == Tipo.LICENCIA), "no es Administrador general");
        assertEquals(Tipo.LICENCIA, del(diciembre(true, LocalDate.of(2026, 12, 30)), 30).get(0).tipo());
    }

    @Test
    void lasFijasMuestranLosPeriodosFuturosSinRepetirLosCreados() {
        TareaFija arriendo = fija(1, "Pagar arriendo", Frecuencia.MES, 5);
        TareaFija energia = fija(2, "Recibo de energía", Frecuencia.MES, 21);
        when(fijas.findByActivaTrue()).thenReturn(List.of(arriendo, energia));
        when(tareas.todas()).thenReturn(List.of(
                tarea("Recibo de energía · diciembre 2026", LocalDate.of(2026, 12, 21), Tarea.Prioridad.NORMAL, 2L,
                        "2026-12")));
        when(festivos.listarEntre(LocalDate.of(2026, 12, 1), LocalDate.of(2027, 3, 31))).thenReturn(List.of());
        List<Evento> l = servicio.eventos(LocalDate.of(2026, 12, 1), LocalDate.of(2027, 3, 31), HOY, false, null);
        List<Evento> energiaEventos = l.stream().filter(e -> e.texto().startsWith("Recibo de energía")).toList();
        assertEquals(4, energiaEventos.size(), "diciembre creada y enero a marzo futuras");
        assertEquals(Tipo.FIJA, energiaEventos.get(0).tipo());
        assertEquals(Tipo.FIJA_FUTURA, energiaEventos.get(1).tipo());
        List<LocalDate> arriendos = l.stream().filter(e -> e.texto().equals("Pagar arriendo")).map(Evento::fecha)
                .toList();
        assertEquals(List.of(LocalDate.of(2027, 1, 5), LocalDate.of(2027, 2, 5), LocalDate.of(2027, 3, 5)), arriendos,
                "el 5 de diciembre ya pasó: no se pinta como futura");

        List<Evento> lejos = servicio.eventos(LocalDate.of(2028, 1, 1), LocalDate.of(2028, 1, 31), HOY, false, null);
        assertTrue(lejos.stream().noneMatch(e -> e.tipo() == Tipo.FIJA_FUTURA), "más de 12 meses adelante no");
    }

    @Test
    void sinFestivosCargadosSaleNavidadDeColombia() {
        when(tareas.todas()).thenReturn(List.of());
        when(fijas.findByActivaTrue()).thenReturn(List.of());
        when(festivos.listarEntre(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31))).thenReturn(List.of());
        List<Evento> l = diciembre(false, null);
        assertEquals("Navidad", del(l, 25).get(0).texto());
        assertEquals(Tipo.FESTIVO_CALCULADO, del(l, 25).get(0).tipo());
    }

    private static NotaCalendario nota(String texto, LocalDate fecha, NotaCalendario.Repeticion r) {
        NotaCalendario n = new NotaCalendario();
        n.setTexto(texto);
        n.setFecha(fecha);
        n.setRepeticion(r);
        return n;
    }

    @Test
    void lasNotasQueSeRepitenCaenSuDiaAunqueElMesSeaCorto() {
        NotaCalendario mes31 = nota("Pago", LocalDate.of(2026, 1, 31), NotaCalendario.Repeticion.MES);
        NotaCalendario bisiesto = nota("Aniversario", LocalDate.of(2028, 2, 29), NotaCalendario.Repeticion.ANIO);
        NotaCalendario una = nota("Visita", LocalDate.of(2026, 12, 3), NotaCalendario.Repeticion.UNA);
        assertTrue(CalendarioService.ocurre(mes31, LocalDate.of(2027, 2, 28)), "31 en febrero cae el 28");
        assertTrue(CalendarioService.ocurre(mes31, LocalDate.of(2027, 4, 30)));
        assertTrue(!CalendarioService.ocurre(mes31, LocalDate.of(2027, 3, 30)));
        assertTrue(CalendarioService.ocurre(bisiesto, LocalDate.of(2027, 2, 28)), "29 de febrero cae el 28 si no es bisiesto");
        assertTrue(CalendarioService.ocurre(bisiesto, LocalDate.of(2032, 2, 29)));
        assertTrue(!CalendarioService.ocurre(bisiesto, LocalDate.of(2027, 3, 29)));
        assertTrue(CalendarioService.ocurre(una, LocalDate.of(2026, 12, 3)));
        assertTrue(!CalendarioService.ocurre(una, LocalDate.of(2027, 1, 3)));
    }

    @Test
    void cualquieraEscribeNotasYSoloQuienLaEscribioOUnAdministradorLaCambia() {
        Usuario ana = new Usuario();
        ana.setId(2L);
        ana.setRol("USUARIO");
        Usuario beto = new Usuario();
        beto.setId(3L);
        beto.setRol("USUARIO");
        Usuario admin = new Usuario();
        admin.setId(1L);
        admin.setRol("ADMIN");
        when(usuarios.findById(1L)).thenReturn(Optional.of(admin));
        when(usuarios.findById(2L)).thenReturn(Optional.of(ana));
        when(usuarios.findById(3L)).thenReturn(Optional.of(beto));
        when(notas.save(ArgumentMatchers.any())).thenAnswer(i -> i.getArgument(0));
        sesion.iniciar(2L, "x");
        NotaCalendario n = servicio.crearNota("  Viene el técnico ", LocalDate.of(2026, 12, 21),
                NotaCalendario.Repeticion.UNA, NotaCalendario.Color.AZUL);
        assertEquals("Viene el técnico", n.getTexto());
        assertEquals(ana, n.getCreadaPor());
        assertThrows(IllegalArgumentException.class, () -> servicio.crearNota(" ", LocalDate.of(2026, 12, 21),
                NotaCalendario.Repeticion.UNA, null));
        assertThrows(IllegalArgumentException.class, () -> servicio.crearNota("x".repeat(121),
                LocalDate.of(2026, 12, 21), NotaCalendario.Repeticion.UNA, null));
        n.setId(9L);
        when(notas.findById(9L)).thenReturn(Optional.of(n));
        assertTrue(servicio.puedeEditar(n));
        sesion.iniciar(3L, "x");
        assertTrue(!servicio.puedeEditar(n));
        assertThrows(IllegalStateException.class, () -> servicio.borrarNota(9L));
        sesion.iniciar(1L, "x");
        servicio.editarNota(9L, "Viene el técnico a las 3", NotaCalendario.Repeticion.MES, NotaCalendario.Color.VERDE);
        assertEquals(NotaCalendario.Repeticion.MES, n.getRepeticion());
        assertEquals(LocalDate.of(2026, 12, 21), n.getFecha(), "el día no cambia al editar");
        NotaCalendario deLosPagos = nota("Nomina", LocalDate.of(2026, 1, 1), NotaCalendario.Repeticion.MES);
        assertTrue(servicio.puedeEditar(deLosPagos), "la que vino de los días de pago la cambia un administrador");
        sesion.iniciar(2L, "x");
        assertTrue(!servicio.puedeEditar(deLosPagos));
        sesion.iniciar(1L, "x");
        servicio.borrarNota(9L);
        Mockito.verify(notas).delete(n);
    }
}
