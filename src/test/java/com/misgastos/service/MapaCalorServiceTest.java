package com.misgastos.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.misgastos.model.FilaContador;
import com.misgastos.model.Lectura;
import com.misgastos.model.Maquina;
import com.misgastos.model.PlanoVersion;
import com.misgastos.model.TrasladoMaquina;
import com.misgastos.model.UbicacionMaquina;
import com.misgastos.model.Zona;
import com.misgastos.repository.MaquinaRepository;
import com.misgastos.repository.PlanoVersionRepository;
import com.misgastos.repository.TrasladoMaquinaRepository;
import com.misgastos.repository.UbicacionMaquinaRepository;
import com.misgastos.repository.ZonaRepository;
import com.misgastos.service.MapaCalorService.Atribucion;
import com.misgastos.service.MapaCalorService.CeldaMaquina;
import com.misgastos.service.MapaCalorService.CeldaZona;
import com.misgastos.service.MapaCalorService.Destino;
import com.misgastos.service.MapaCalorService.EfectoTraslado;
import com.misgastos.service.MapaCalorService.MapaCalor;
import com.misgastos.service.PlanoService.EstadoPlano;
import com.misgastos.service.TableroBiService.Periodo;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Mapa de calor y efecto de traslados (fase 4, DEC-055), con máquinas y lecturas inventadas. */
class MapaCalorServiceTest {

    private static final LocalDate D1 = LocalDate.of(2026, 10, 1);

    private LecturaService lecturas;
    private PlanoService plano;
    private MaquinaRepository maquinas;
    private UbicacionMaquinaRepository ubicaciones;
    private TrasladoMaquinaRepository traslados;
    private ZonaRepository zonas;
    private PlanoVersionRepository versiones;
    private MapaCalorService servicio;
    private final List<Maquina> lista = new ArrayList<>();
    private final List<FilaContador> filas = new ArrayList<>();
    private long siguienteLectura = 1;

    @BeforeEach
    void preparar() {
        lecturas = mock(LecturaService.class);
        plano = mock(PlanoService.class);
        maquinas = mock(MaquinaRepository.class);
        ubicaciones = mock(UbicacionMaquinaRepository.class);
        traslados = mock(TrasladoMaquinaRepository.class);
        zonas = mock(ZonaRepository.class);
        versiones = mock(PlanoVersionRepository.class);
        servicio = new MapaCalorService(lecturas, plano, new TableroBiService(null, null, null, "9052"), maquinas,
                ubicaciones, traslados, zonas, versiones);
        when(maquinas.findAll()).thenReturn(lista);
        when(lecturas.filas(any(), any(), any())).thenReturn(filas);
        when(zonas.findAll()).thenReturn(List.of(zona(1L, "A"), zona(2L, "B")));
        when(plano.cargarEn(any())).thenReturn(Optional.of(new EstadoPlano(1L, "Plano", D1, List.of(),
                List.of(new PlanoService.ZonaPlano("A", "Zona A", "#6366F1", 3, GeometriaPlano.rectangulo(0, 0, 10, 10)),
                        new PlanoService.ZonaPlano("B", "Zona B", "#06B6D4", 3, GeometriaPlano.rectangulo(20, 0, 10, 10))),
                List.of(), List.of(), 1, false, true)));
        when(versiones.findAll()).thenReturn(List.of());
    }

    private static EstadoPlano planoConRuleta(List<GeometriaPlano.Vertice> ruleta) {
        return new EstadoPlano(1L, "Plano", D1, List.of(new PlanoService.ElementoPlano("RULETA", "RULETA", ruleta)),
                List.of(new PlanoService.ZonaPlano("A", "Zona A", "#6366F1", 3, GeometriaPlano.rectangulo(0, 0, 10, 10)),
                        new PlanoService.ZonaPlano("B", "Zona B", "#06B6D4", 3, GeometriaPlano.rectangulo(20, 0, 10, 10))),
                List.of(), List.of(), 1, false, true);
    }

    /** DEC-063: ruleta fuera de toda zona → «fuera de las zonas»; sin ruleta en el plano → sin ubicación. */
    @Test
    void losPuestosVanDondeEstaLaRuleta() {
        java.util.Map<String, Long> ids = java.util.Map.of("A", 1L, "B", 2L);
        assertEquals(2L, MapaCalorService.lugarDeLaRuleta(planoConRuleta(GeometriaPlano.circulo(25, 5, 3, 12)), ids,
                false).zonaId());
        assertEquals(Destino.FUERA_DE_ZONAS, MapaCalorService.lugarDeLaRuleta(
                planoConRuleta(GeometriaPlano.circulo(60, 60, 3, 12)), ids, false).destino());
        assertNull(MapaCalorService.zonaDeLaRuleta(planoConRuleta(GeometriaPlano.circulo(60, 60, 3, 12))));
        assertEquals(Destino.SIN_UBICACION, MapaCalorService.lugarDeLaRuleta(null, ids, false).destino());
    }

    /** DEC-064: los colores del propietario: morado #9333EA lo más bajo, azul #3B82F6 la mediana y verde #10B981 lo más alto. */
    @Test
    void laEscalaPoneElColorDelMedioEnLaMedianaDeLasMaquinas() {
        // Por día: 10, 20, 30 y 200 → mediana 25 (no la mitad entre 10 y 200)
        List<CeldaMaquina> ms = List.of(new CeldaMaquina(1L, 9001, BigDecimal.ONE, 1, new BigDecimal("10"), false),
                new CeldaMaquina(2L, 9002, BigDecimal.ONE, 1, new BigDecimal("20"), false),
                new CeldaMaquina(3L, 9003, BigDecimal.ONE, 1, new BigDecimal("30"), false),
                new CeldaMaquina(4L, 9004, BigDecimal.ONE, 1, new BigDecimal("200"), false),
                new CeldaMaquina(5L, 9005, BigDecimal.ONE, 1, null, false));
        MapaCalor m = new MapaCalor(Periodo.mes(YearMonth.of(2026, 10)), null, false, ms,
                List.of(new CeldaZona("A", "Zona A", "#6366F1", 2, BigDecimal.TEN, 2, new BigDecimal("-5"), false)),
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, null, BigDecimal.ZERO, false);
        double[] e = MapaCalorService.escala(m);
        assertEquals(-5, e[0], 1e-9, "el mínimo incluye las zonas");
        assertEquals(25, e[1], 1e-9, "la mediana es de las máquinas");
        assertEquals(200, e[2], 1e-9);
        assertEquals(0.5, MapaCalorService.posicion(25, e), 1e-9);
        assertEquals(0.0, MapaCalorService.posicion(-5, e), 1e-9);
        assertEquals(1.0, MapaCalorService.posicion(200, e), 1e-9);
        assertTrue(MapaCalorService.posicion(20, e) < 0.5 && MapaCalorService.posicion(30, e) > 0.5);

        assertEquals(List.of(0x93, 0x33, 0xEA), java.util.Arrays.stream(MapaCalorService.color(0, PaletaMapaCalor.PREDETERMINADA)).boxed().toList(),
                "bajo = morado");
        assertEquals(List.of(0x3B, 0x82, 0xF6), java.util.Arrays.stream(MapaCalorService.color(0.5, PaletaMapaCalor.PREDETERMINADA)).boxed().toList(),
                "mediana = azul");
        assertEquals(List.of(0x10, 0xB9, 0x81), java.util.Arrays.stream(MapaCalorService.color(1, PaletaMapaCalor.PREDETERMINADA)).boxed().toList(),
                "alto = verde esmeralda");
        assertFalse(MapaCalorService.textoOscuro(MapaCalorService.color(0.5, PaletaMapaCalor.PREDETERMINADA)), "sobre azul, texto blanco");
        assertFalse(MapaCalorService.textoOscuro(MapaCalorService.color(0, PaletaMapaCalor.PREDETERMINADA)), "sobre morado, texto blanco");
        assertFalse(MapaCalorService.textoOscuro(MapaCalorService.color(1, PaletaMapaCalor.PREDETERMINADA)), "sobre verde, texto blanco");
    }

    private static Zona zona(Long id, String codigo) {
        Zona z = new Zona();
        z.setId(id);
        z.setCodigo(codigo);
        z.setNombre("Zona " + codigo);
        z.setColor("#000000");
        return z;
    }

    private Maquina maquina(long id, long codigo) {
        Maquina m = new Maquina();
        m.setId(id);
        m.setCodigo(codigo);
        m.setActiva(true);
        lista.add(m);
        return m;
    }

    /** Lectura con su total (null = primera, sin total). */
    private Long lectura(Maquina m, LocalDate fecha, Integer total) {
        Lectura l = new Lectura();
        l.setId(siguienteLectura++);
        l.setMaquina(m);
        l.setFecha(fecha);
        filas.add(new FilaContador(l, BigDecimal.ZERO, total == null ? null : BigDecimal.valueOf(total)));
        return l.getId();
    }

    private static UbicacionMaquina lugar(long id, Long maquinaId, Long zonaId, LocalDate desde, LocalDate hasta) {
        UbicacionMaquina u = new UbicacionMaquina();
        u.setId(id);
        u.setMaquinaId(maquinaId);
        u.setZonaId(zonaId);
        u.setVigenteDesde(desde);
        u.setVigenteHasta(hasta);
        return u;
    }

    private static TrasladoMaquina traslado(long id, Long maquinaId, LocalDate fecha, Long antes, Long despues,
            Long lecturaId) {
        TrasladoMaquina t = new TrasladoMaquina();
        t.setId(id);
        t.setMaquinaId(maquinaId);
        t.setFecha(fecha);
        t.setZonaAntesId(antes);
        t.setZonaDespuesId(despues);
        t.setLecturaId(lecturaId);
        t.setMotivo("prueba");
        return t;
    }

    // ==================== ATRIBUCIÓN ====================

    @Test
    void atribucionDeCadaTramo() {
        LocalDate ubicada = D1.plusDays(20);
        List<UbicacionMaquina> lugares = List.of(lugar(1, 7L, 1L, ubicada, null));
        // Sin estar en el plano nunca: sin ubicación
        assertEquals(Destino.SIN_UBICACION,
                MapaCalorService.atribuir(List.of(), List.of(), Set.of(), D1, D1.plusDays(15), 9L).destino());
        // Antes de ubicarla: su primera ubicación, estimado
        Atribucion antes = MapaCalorService.atribuir(lugares, List.of(), Set.of(), D1, D1.plusDays(15), 9L);
        assertEquals(Destino.ZONA, antes.destino());
        assertEquals(1L, antes.zonaId());
        assertTrue(antes.estimado());
        // Tramo que empieza antes y termina después de ubicarla: también estimado
        assertTrue(MapaCalorService.atribuir(lugares, List.of(), Set.of(), D1.plusDays(15), D1.plusDays(30), 9L)
                .estimado());
        // Ya ubicada todo el tramo: real
        Atribucion real = MapaCalorService.atribuir(lugares, List.of(), Set.of(), ubicada, ubicada.plusDays(15), 9L);
        assertFalse(real.estimado());
        // Ubicada fuera de toda zona
        assertEquals(Destino.FUERA_DE_ZONAS, MapaCalorService.atribuir(List.of(lugar(1, 7L, null, D1, null)),
                List.of(), Set.of(), D1, D1.plusDays(5), 9L).destino());
        // Sacada del plano: después ya no tiene ubicación
        assertEquals(Destino.SIN_UBICACION, MapaCalorService.atribuir(List.of(lugar(1, 7L, 1L, D1, D1.plusDays(5))),
                List.of(), Set.of(), D1.plusDays(10), D1.plusDays(20), 9L).destino());
    }

    @Test
    void unTrasladoSinLecturaDejaSuTramoSinUbicacionYUnoConLecturaParteExacto() {
        LocalDate t = D1.plusDays(10);
        List<UbicacionMaquina> lugares = List.of(lugar(1, 7L, 1L, D1, t), lugar(2, 7L, 2L, t, null));
        List<TrasladoMaquina> sinLectura = List.of(traslado(1, 7L, t, 1L, 2L, null));
        assertEquals(Destino.SIN_UBICACION,
                MapaCalorService.atribuir(lugares, sinLectura, Set.of(), D1.plusDays(5), D1.plusDays(15), 9L).destino());
        assertEquals(1L, MapaCalorService.atribuir(lugares, sinLectura, Set.of(), D1, D1.plusDays(5), 9L).zonaId());
        assertEquals(2L, MapaCalorService.atribuir(lugares, sinLectura, Set.of(), D1.plusDays(15), D1.plusDays(20), 9L)
                .zonaId());

        // Con la lectura 50 tomada al trasladar: el tramo que termina en ella es de la zona vieja, el siguiente de la nueva
        List<TrasladoMaquina> conLectura = List.of(traslado(1, 7L, t, 1L, 2L, 50L));
        assertEquals(1L, MapaCalorService.atribuir(lugares, conLectura, Set.of(50L), D1.plusDays(5), t, 50L).zonaId());
        assertEquals(2L, MapaCalorService.atribuir(lugares, conLectura, Set.of(50L), t, D1.plusDays(15), 51L).zonaId());
        // Si esa lectura se anuló, el traslado vuelve a contar como sin lectura
        assertEquals(Destino.SIN_UBICACION,
                MapaCalorService.atribuir(lugares, conLectura, Set.of(), D1.plusDays(5), t, 50L).destino());
    }

    // ==================== MAPA ====================

    @Test
    void elMapaSumaIgualQueElInformeCasinoYCalculaPorDia() {
        Maquina a = maquina(1, 9001);
        Maquina b = maquina(2, 9002);
        Maquina c = maquina(3, 9003); // nunca ubicada
        Maquina r = maquina(4, 9052); // puesto de la ruleta, dibujada dentro de la Zona B
        when(plano.cargarEn(any())).thenReturn(Optional.of(planoConRuleta(GeometriaPlano.circulo(25, 5, 3, 12))));
        for (Maquina m : List.of(a, b, c, r)) {
            lectura(m, D1.minusDays(1), null);
        }
        lectura(a, D1.plusDays(9), 1000); // 10 días
        lectura(b, D1.plusDays(4), 500); // 5 días
        lectura(c, D1.plusDays(9), 300);
        lectura(r, D1.plusDays(9), 700);
        lectura(a, D1.plusDays(39), 9999); // fuera del periodo (noviembre)
        when(ubicaciones.findAll()).thenReturn(List.of(lugar(1, 1L, 1L, D1.minusDays(30), null),
                lugar(2, 2L, 1L, D1.minusDays(30), null)));
        when(traslados.findAll()).thenReturn(List.of());

        MapaCalor m = servicio.mapa(Periodo.mes(YearMonth.of(2026, 10)));
        assertEquals(new BigDecimal("2500"), m.total());
        CeldaZona zA = m.zonas().stream().filter(z -> z.codigo().equals("A")).findFirst().orElseThrow();
        assertEquals(new BigDecimal("1500"), zA.utilidad());
        assertEquals(15, zA.diasMaquina());
        assertEquals(new BigDecimal("100"), zA.porDia());
        assertEquals(2, zA.maquinas());
        // DEC-063: el puesto de la ruleta es una máquina de la zona donde está la ruleta
        CeldaZona zB = m.zonas().stream().filter(z -> z.codigo().equals("B")).findFirst().orElseThrow();
        assertEquals(new BigDecimal("700"), zB.utilidad());
        assertEquals(1, zB.maquinas());
        assertEquals("B", MapaCalorService.zonaDeLaRuleta(m.plano()));
        assertEquals(new BigDecimal("300"), m.sinUbicacion());
        assertEquals(new BigDecimal("700"), m.ruleta(), "resumen de la ruleta");
        BigDecimal suma = m.zonas().stream().map(CeldaZona::utilidad).reduce(BigDecimal.ZERO, BigDecimal::add)
                .add(m.fueraDeZonas()).add(m.sinUbicacion());
        assertEquals(m.total(), suma, "la ruleta ya está en su zona: no se suma aparte");
        assertEquals(4, m.maquinas().size(), "el puesto de la ruleta cuenta como máquina");
        assertEquals(new BigDecimal("100"), m.maquinas().stream().filter(x -> x.codigo() == 9002).findFirst()
                .orElseThrow().porDia());
        assertFalse(m.hayEstimado());
    }

    @Test
    void sinPlanoEseDiaUsaLaPrimeraVersionYLoMarcaEstimado() {
        Maquina a = maquina(1, 9001);
        lectura(a, D1.minusDays(1), null);
        lectura(a, D1.plusDays(9), 1000);
        when(ubicaciones.findAll()).thenReturn(List.of(lugar(1, 1L, 1L, LocalDate.of(2026, 12, 16), null)));
        when(traslados.findAll()).thenReturn(List.of());
        PlanoVersion v = new PlanoVersion();
        v.setVigenteDesde(LocalDate.of(2026, 12, 16));
        when(versiones.findAll()).thenReturn(List.of(v));
        EstadoPlano actual = plano.cargarEn(D1).orElseThrow();
        when(plano.cargarEn(any())).thenAnswer(i -> LocalDate.of(2026, 12, 16).equals(i.getArgument(0))
                ? Optional.of(actual) : Optional.empty());

        MapaCalor m = servicio.mapa(Periodo.mes(YearMonth.of(2026, 10)));
        assertTrue(m.planoSupuesto());
        assertTrue(m.hayEstimado());
        assertEquals(new BigDecimal("1000"), m.zonas().get(0).utilidad());
        assertTrue(m.zonas().get(0).estimado());
    }

    // ==================== EFECTO DE TRASLADOS ====================

    @Test
    void efectoDeUnTrasladoConLosMismosDiasYElCasinoComoReferencia() {
        LocalDate hoy = LocalDate.now();
        LocalDate t = hoy.minusDays(20);
        Maquina a = maquina(1, 9001);
        Maquina b = maquina(2, 9002);
        lectura(a, t.minusDays(20), null);
        Long enTraslado = lectura(a, t, 2000); // 20 días antes: 100/día
        lectura(a, t.plusDays(10), 1500); // 10 días después: 150/día
        lectura(b, t.minusDays(20), null);
        lectura(b, t, 1000);
        lectura(b, t.plusDays(10), 500);
        when(traslados.findAll()).thenReturn(List.of(traslado(1, 1L, t, 1L, 2L, enTraslado),
                traslado(2, 2L, hoy.minusDays(3), 1L, 2L, null)));

        List<EfectoTraslado> efectos = servicio.efectos();
        assertEquals(2, efectos.size());
        EfectoTraslado reciente = efectos.get(0);
        assertEquals(9002, reciente.codigo());
        assertEquals("POCOS_DATOS", reciente.estado());
        EfectoTraslado e = efectos.get(1);
        assertEquals("CALCULADO", e.estado());
        assertEquals(20, e.dias());
        assertEquals(new BigDecimal("100"), e.antesPorDia());
        assertEquals(new BigDecimal("150"), e.despuesPorDia());
        assertEquals(new BigDecimal("75"), e.casinoAntesPorDia()); // (2000 + 1000) / 40
        assertEquals(new BigDecimal("100"), e.casinoDespuesPorDia()); // (1500 + 500) / 20
        assertEquals("Zona A", e.zonaAntes());
        assertEquals("Zona B", e.zonaDespues());
        assertTrue(e.conLectura());
    }
}
