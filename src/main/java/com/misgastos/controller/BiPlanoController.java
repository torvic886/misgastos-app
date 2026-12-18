package com.misgastos.controller;

import com.misgastos.diagnostico.CodigoError;
import com.misgastos.service.ArchivoPlano;
import com.misgastos.service.GeometriaPlano;
import com.misgastos.service.GeometriaPlano.Vertice;
import com.misgastos.service.PlanoService;
import com.misgastos.service.TableroBiService;
import com.misgastos.service.PlanoService.ElementoPlano;
import com.misgastos.service.PlanoService.EstadoPlano;
import com.misgastos.service.PlanoService.ItemInventario;
import com.misgastos.service.PlanoService.MaquinaPlano;
import com.misgastos.service.PlanoService.ZonaPlano;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Callable;
import java.util.function.Consumer;
import javafx.collections.FXCollections;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.geometry.Point2D;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.KeyCode;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Line;
import javafx.scene.shape.Polygon;
import javafx.scene.shape.Rectangle;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.Text;
import javafx.scene.transform.Rotate;
import javafx.scene.transform.Scale;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * Editor del plano del casino, parte 3a (DEC-053). Plano esquemático de 1000 × 750 unidades que se escala
 * a la ventana (independiente de la resolución). Zonas de forma libre con vértices editables, máquinas
 * reales arrastradas desde «Sin ubicar», elementos fijos bloqueados salvo en modo estructural (solo el
 * Administrador general), cuadrícula, zoom, deshacer y rehacer. Todo se edita en memoria; «Guardar plano»
 * lo guarda de una vez fuera del hilo de la pantalla.
 */
@Slf4j
@Component
// Una instancia nueva cada vez que se abre la pantalla: el plano, el zoom y los modos no pasan de una vez a otra
@org.springframework.context.annotation.Scope("prototype")
public class BiPlanoController implements SalidaConCambios {

    private static final double REJILLA = 25;
    private static final double PASO_AJUSTE = 5;
    private static final double RADIO_VERTICE = 6;
    private static final String SIN_ZONA = "#475569";
    /** Elementos fijos que el Administrador general puede agregar (contorno y ruleta son únicos). */
    private static final List<String> TIPOS_AGREGABLES = List.of(PlanoService.RESTRINGIDA, "ENTRADA", "COLUMNA",
            "PARED", "CAJA", "OFICINA", "BANO", "COCINA", "BANO_HOMBRES", "BANO_MUJERES", "PASILLO");
    private static final String[] COLORES_NUEVOS = { "#0EA5E9", "#EC4899", "#84CC16", "#EAB308", "#14B8A6",
            "#A855F7", "#EF4444", "#F59E0B" };

    @FXML private VBox raiz;
    @FXML private Label lblSubtitulo;
    @FXML private Label lblCambios;
    @FXML private Button btnGuardar;
    @FXML private Button btnDescartar;
    @FXML private FlowPane barra;
    @FXML private ToggleButton tglSeleccionar;
    @FXML private ToggleButton tglVertices;
    @FXML private ToggleButton tglEstructural;
    @FXML private HBox boxEstructura;
    @FXML private ScrollPane panelDerecho;
    @FXML private ToggleButton tglMaximizar;
    @FXML private javafx.scene.control.DatePicker dpFecha;
    @FXML private ToggleButton tglAnalisis;
    @FXML private ToggleButton tglSimulacion;

    @Autowired
    private com.misgastos.service.SimulacionBiService simulacionService;
    private boolean simulando;
    private String firmaSimulacion;
    private int consultaSimulacion;
    @FXML private HBox boxFecha;
    @FXML private javafx.scene.layout.FlowPane barraAnalisis;
    @FXML private HBox boxLeyenda;
    @FXML private javafx.scene.control.ComboBox<String> cmbTipo;
    @FXML private javafx.scene.control.ComboBox<java.time.YearMonth> cmbMes;
    @FXML private Label lblQuincena;
    @FXML private javafx.scene.control.ComboBox<String> cmbQuincena;
    @FXML private ScrollPane panelAnalisis;
    @FXML private VBox boxAnalisis;

    @Autowired
    private com.misgastos.service.MapaCalorService mapaCalorService;
    @FXML private MenuButton mnuAgregarElemento;
    @FXML private CheckBox chkCuadricula;
    @FXML private CheckBox chkAjustar;
    @FXML private Button btnDeshacer;
    @FXML private Button btnRehacer;
    @FXML private Label lblMensaje;
    @FXML private HBox boxEditor;
    @FXML private VBox boxVacio;
    @FXML private ScrollPane scrollPlano;
    @FXML private ListView<EZona> lstZonas;
    @FXML private Label lblPropiedades;
    @FXML private VBox boxPropiedades;
    @FXML private Label lblSinUbicar;
    @FXML private ListView<ItemInventario> lstSinUbicar;

    @Autowired
    private PlanoService planoService;

    // ==================== MODELO EN EDICIÓN ====================

    static final class EZona {
        String codigo;
        String nombre;
        String color;
        Integer capacidad;
        List<double[]> pts;

        EZona copia() {
            EZona z = new EZona();
            z.codigo = codigo;
            z.nombre = nombre;
            z.color = color;
            z.capacidad = capacidad;
            z.pts = copiar(pts);
            return z;
        }
    }

    static final class EElem {
        String tipo;
        String etiqueta;
        List<double[]> pts;

        EElem copia() {
            EElem e = new EElem();
            e.tipo = tipo;
            e.etiqueta = etiqueta;
            e.pts = copiar(pts);
            return e;
        }
    }

    static final class EMaq {
        Long id;
        long codigo;
        String nombre;
        String juego;
        double x;
        double y;
        double rot;
        double ancho;
        double alto;
        /** Desde cuándo está en su lugar y en qué zona estaba al abrir (para saber si es un traslado). */
        java.time.LocalDate desde;
        String zonaGuardada = "";
        /** Zona a la que pasó, solo para la ventana de traslados. */
        String zonaNueva;
        /** Puesto de la ruleta: va sobre la rueda, en este ángulo (grados), y solo se mueve alrededor (DEC-066). */
        boolean puesto;
        double angulo;

        EMaq copia() {
            EMaq m = new EMaq();
            m.puesto = puesto;
            m.angulo = angulo;
            m.desde = desde;
            m.zonaGuardada = zonaGuardada;
            m.id = id;
            m.codigo = codigo;
            m.nombre = nombre;
            m.juego = juego;
            m.x = x;
            m.y = y;
            m.rot = rot;
            m.ancho = ancho;
            m.alto = alto;
            return m;
        }
    }

    private record Foto(List<EZona> zonas, List<EElem> elems, List<EMaq> maqs, List<ItemInventario> sinUbicar) {
    }

    private EstadoPlano base;
    private List<EZona> zonas = new ArrayList<>();
    private List<EElem> elems = new ArrayList<>();
    private List<EMaq> maqs = new ArrayList<>();
    private List<ItemInventario> sinUbicar = new ArrayList<>();
    private final Deque<Foto> pilaDeshacer = new ArrayDeque<>();
    private final Deque<Foto> pilaRehacer = new ArrayDeque<>();
    private boolean hayCambios;
    private Object seleccion;

    private final Pane plano = new Pane();
    private final Scale escala = new Scale(1, 1, 0, 0);
    private double zoom = 1;
    private boolean actualizandoLista;

    // Arrastre en curso
    private Point2D inicioArrastre;
    private Foto fotoAntesDeArrastrar;
    private boolean movido;

    // ==================== INICIO ====================

    @FXML
    public void initialize() {
        configurarExportar();
        configurarModos();
        configurarLienzo();
        configurarZoomConRueda();
        configurarMaximizar();
        configurarAnalisis();
        fijarAnchoDeBotones();
        configurarFecha();
        configurarCentrado();
        ajustarAlCambiarTamano();
        configurarListaZonas();
        configurarListaSinUbicar();
        configurarAtajos();
        cargarPlano();
    }

    /** Seleccionar o Vértices (siempre uno activo), modo estructural con su menú «Agregar elemento» y cuadrícula. */
    private void configurarModos() {
        ToggleGroup modos = new ToggleGroup();
        tglSeleccionar.setToggleGroup(modos);
        tglVertices.setToggleGroup(modos);
        modos.selectedToggleProperty().addListener((o, a, b) -> {
            if (b == null) {
                a.setSelected(true);
            }
            dibujar();
        });
        boxEstructura.visibleProperty().bind(tglEstructural.selectedProperty());
        boxEstructura.managedProperty().bind(tglEstructural.selectedProperty());
        for (String tipo : TIPOS_AGREGABLES) {
            MenuItem item = new MenuItem(PlanoService.TIPOS.get(tipo));
            item.setOnAction(e -> agregarElemento(tipo));
            mnuAgregarElemento.getItems().add(item);
        }
        tglEstructural.selectedProperty().addListener((o, a, b) -> {
            if (!b && seleccion instanceof EElem) {
                seleccion = null;
            }
            mensaje(b ? "Modo estructural: puede agregar, mover, cambiar o eliminar paredes, baños, caja, columnas, "
                    + "entradas y áreas «NO TOCAR»; el tamaño de la ruleta se cambia en sus Propiedades."
                    : null, false);
            dibujar();
        });
        chkCuadricula.selectedProperty().addListener((o, a, b) -> dibujar());
    }

    /** Tamaño fijo del lienzo, escala de zoom, clic en el fondo y soltar máquinas desde «Sin ubicar». */
    private void configurarLienzo() {
        plano.setPrefSize(GeometriaPlano.ANCHO, GeometriaPlano.ALTO);
        plano.setMinSize(GeometriaPlano.ANCHO, GeometriaPlano.ALTO);
        plano.setMaxSize(GeometriaPlano.ANCHO, GeometriaPlano.ALTO);
        // setAll y no add: si la misma instancia se volviera a usar, el zoom no se aplicaría dos veces
        plano.getTransforms().setAll(escala);
        plano.setOnMousePressed(e -> {
            if (e.getTarget() == plano || e.getTarget() instanceof Line) {
                seleccionar(null);
            }
        });
        plano.setOnDragOver(e -> {
            if (e.getDragboard().hasString()) {
                e.acceptTransferModes(TransferMode.MOVE);
            }
            e.consume();
        });
        plano.setOnDragDropped(e -> {
            boolean hecho = false;
            if (e.getDragboard().hasString()) {
                Point2D p = plano.sceneToLocal(e.getSceneX(), e.getSceneY());
                hecho = ubicar(Long.parseLong(e.getDragboard().getString()), p.getX(), p.getY());
            }
            e.setDropCompleted(hecho);
            e.consume();
        });
    }

    /** Rueda del mouse = zoom, manteniendo fijo el punto bajo el cursor. */
    private void configurarZoomConRueda() {
        scrollPlano.addEventFilter(javafx.scene.input.ScrollEvent.SCROLL, e -> {
            if (e.getDeltaY() == 0 || boxEditor == null || !boxEditor.isVisible()) {
                return;
            }
            zoomEnPunto(e.getDeltaY() > 0 ? 1.15 : 1 / 1.15, e.getSceneX(), e.getSceneY());
            e.consume();
        });
    }

    /** «Maximizar plano», que se apaga solo al salir de la pantalla. */
    private void configurarMaximizar() {
        tglMaximizar.selectedProperty().addListener((o, a, b) -> maximizar(b));
        raiz.sceneProperty().addListener((o, a, b) -> {
            if (b == null && tglMaximizar.isSelected()) {
                tglMaximizar.setSelected(false);
            }
        });
    }

    /** Los botones del encabezado no se encogen hasta cortar su texto. */
    private void fijarAnchoDeBotones() {
        for (Node n : List.of(tglAnalisis, tglSimulacion, mnuArchivoPlano, tglMaximizar, btnDescartar, btnGuardar)) {
            ((Region) n).setMinWidth(Region.USE_PREF_SIZE);
        }
    }

    /** Fecha para ver el plano de un día pasado. */
    private void configurarFecha() {
        dpFecha.setPromptText("Plano de hoy");
        dpFecha.valueProperty().addListener((o, a, b) -> verFecha(b));
    }

    private void configurarCentrado() {
        // El margen que centra el plano se calcula al ajustar, no se ata al área visible: atarlo hacía
        // aparecer y desaparecer las barras de desplazamiento sin fin con la escala de Windows al 125 %.
        centrado = new StackPane(new Group(plano));
        centrado.setAlignment(Pos.TOP_LEFT);
        centrado.setPadding(new javafx.geometry.Insets(10));
        scrollPlano.setContent(centrado);
    }

    private void ajustarAlCambiarTamano() {
        // Mientras el usuario no haga zoom a mano, el plano se ajusta solo cuando cambia el tamaño de la ventana
        // Se mira el tamaño del recuadro (no el área visible, que cambia al aparecer las barras de
        // desplazamiento): así el ajuste no se dispara a sí mismo.
        javafx.beans.value.ChangeListener<Number> alCambiarTamano = (o, a, b) -> {
            if (zoomManual || ajustePendiente) {
                return;
            }
            if (Math.abs(scrollPlano.getWidth() - anchoAjustado) < 20
                    && Math.abs(scrollPlano.getHeight() - altoAjustado) < 20) {
                return;
            }
            ajustePendiente = true;
            javafx.application.Platform.runLater(() -> {
                ajustePendiente = false;
                ajustarAlContenido();
            });
        };
        scrollPlano.widthProperty().addListener(alCambiarTamano);
        scrollPlano.heightProperty().addListener(alCambiarTamano);
    }

    /** Cada zona con su color y «máquinas / capacidad», en rojo si se pasa. */
    private void configurarListaZonas() {
        lstZonas.setCellFactory(l -> new ListCell<>() {
            @Override
            protected void updateItem(EZona z, boolean vacio) {
                super.updateItem(z, vacio);
                if (vacio || z == null) {
                    setText(null);
                    setGraphic(null);
                    return;
                }
                Rectangle muestra = new Rectangle(14, 14, Color.web(z.color));
                muestra.setArcWidth(4);
                muestra.setArcHeight(4);
                int n = maquinasEn(z);
                Label texto = new Label(z.nombre + "  ·  " + n + (z.capacidad == null ? "" : " / " + z.capacidad)
                        + " máquinas");
                if (z.capacidad != null && n > z.capacidad) {
                    texto.setStyle("-fx-text-fill: #B91C1C;");
                }
                HBox fila = new HBox(8, muestra, texto);
                fila.setAlignment(Pos.CENTER_LEFT);
                setText(null);
                setGraphic(fila);
            }
        });
        lstZonas.getSelectionModel().selectedItemProperty().addListener((o, a, z) -> {
            if (!actualizandoLista && z != null && seleccion != z) {
                seleccionar(z);
            }
        });
    }

    /** Máquinas sin ubicar, que se arrastran al plano. */
    private void configurarListaSinUbicar() {
        lstSinUbicar.setCellFactory(l -> {
            ListCell<ItemInventario> celda = new ListCell<>() {
                @Override
                protected void updateItem(ItemInventario i, boolean vacio) {
                    super.updateItem(i, vacio);
                    setText(vacio || i == null ? null
                            : i.codigo() + (i.nombre().isEmpty() ? "" : " · " + i.nombre())
                                    + (i.juego().isEmpty() ? "" : " · " + i.juego()));
                }
            };
            celda.setOnDragDetected(e -> {
                if (celda.getItem() == null) {
                    return;
                }
                var db = celda.startDragAndDrop(TransferMode.MOVE);
                ClipboardContent c = new ClipboardContent();
                c.putString(String.valueOf(celda.getItem().maquinaId()));
                db.setContent(c);
                e.consume();
            });
            return celda;
        });
    }

    /** Ctrl+Z, Ctrl+Y, Supr y R (rotar; con Mayús al revés). */
    private void configurarAtajos() {
        raiz.setOnKeyPressed(e -> {
            if (e.getTarget() instanceof TextField) {
                return;
            }
            if (e.isShortcutDown() && e.getCode() == KeyCode.Z) {
                handleDeshacer();
            } else if (e.isShortcutDown() && e.getCode() == KeyCode.Y) {
                handleRehacer();
            } else if (simulando) {
                return;
            } else if (e.getCode() == KeyCode.DELETE && seleccion instanceof EMaq) {
                handleQuitar();
            } else if (e.getCode() == KeyCode.R && seleccion instanceof EMaq) {
                rotar(e.isShiftDown() ? -15 : 15);
            }
        });
    }

    /** Abre el plano guardado en un hilo aparte; sin plano, muestra el aviso. */
    private void cargarPlano() {
        mostrar(false, false);
        enSegundoPlano(() -> planoService.cargar().orElse(null), estado -> {
            if (estado == null) {
                mostrar(false, true);
            } else {
                cargarEstado(estado);
            }
        }, "No se pudo abrir el plano");
    }

    private void mostrar(boolean editor, boolean vacio) {
        boxEditor.setVisible(editor);
        boxEditor.setManaged(editor);
        barra.setDisable(!editor);
        btnGuardar.setDisable(!editor);
        btnDescartar.setDisable(!editor);
        boxVacio.setVisible(vacio);
        boxVacio.setManaged(vacio);
    }

    private void cargarEstado(EstadoPlano e) {
        base = e;
        zonas = new ArrayList<>();
        for (ZonaPlano z : e.zonas()) {
            EZona ez = new EZona();
            ez.codigo = z.codigo();
            ez.nombre = z.nombre();
            ez.color = z.color();
            ez.capacidad = z.capacidad();
            ez.pts = aPuntos(z.vertices());
            zonas.add(ez);
        }
        elems = new ArrayList<>();
        for (ElementoPlano el : e.elementos()) {
            EElem ee = new EElem();
            ee.tipo = el.tipo();
            ee.etiqueta = el.etiqueta();
            ee.pts = aPuntos(el.vertices());
            elems.add(ee);
        }
        maqs = new ArrayList<>();
        for (MaquinaPlano m : e.maquinas()) {
            EMaq em = new EMaq();
            em.id = m.maquinaId();
            em.codigo = m.codigo();
            em.nombre = m.nombre();
            em.juego = m.juego();
            em.x = m.x();
            em.y = m.y();
            em.rot = m.rotacion();
            em.ancho = m.ancho();
            em.alto = m.alto();
            em.desde = m.ubicadaDesde();
            em.zonaGuardada = m.zona();
            em.puesto = m.puestoRuleta();
            maqs.add(em);
        }
        tomarAngulosDePuestos();
        sinUbicar = new ArrayList<>(e.sinUbicar());
        pilaDeshacer.clear();
        pilaRehacer.clear();
        hayCambios = false;
        seleccion = null;
        tglEstructural.setVisible(e.puedeEditarEstructura());
        tglEstructural.setManaged(e.puedeEditarEstructura());
        tglEstructural.setSelected(false);
        lblSubtitulo.setText(e.nombre() + " · vigente desde " + Periodo.fecha(e.vigenteDesde()) + " · ruleta con "
                + e.puestosRuleta() + " puestos"
                + (e.soloConsulta() ? " · SOLO CONSULTA: así estaba el " + Periodo.fecha(dpFecha.getValue()) : ""));
        mostrar(true, false);
        boolean consulta = e.soloConsulta();
        barra.setDisable(consulta);
        btnGuardar.setDisable(consulta);
        btnDescartar.setDisable(consulta);
        plano.setMouseTransparent(consulta);
        lstSinUbicar.setDisable(consulta);
        if (consulta) {
            tglEstructural.setVisible(false);
            tglEstructural.setManaged(false);
        }
        refrescar();
        // Al guardar, descartar o cambiar de fecha se respeta el zoom que el usuario puso a mano
        javafx.application.Platform.runLater(() -> {
            if (!zoomManual) {
                ajustarAlContenido();
            }
        });
    }

    /** Fechas «16/12/2026» en el subtítulo. */
    private static final class Periodo {
        static String fecha(java.time.LocalDate f) {
            return f == null ? "" : String.format("%02d/%02d/%d", f.getDayOfMonth(), f.getMonthValue(), f.getYear());
        }
    }

    // ==================== DIBUJO ====================

    private void refrescar() {
        dibujar();
        if (simulando) {
            recalcularSimulacion();
        }
        actualizandoLista = true;
        lstZonas.setItems(FXCollections.observableArrayList(zonas));
        if (seleccion instanceof EZona z) {
            lstZonas.getSelectionModel().select(z);
        } else {
            lstZonas.getSelectionModel().clearSelection();
        }
        lstZonas.refresh();
        actualizandoLista = false;
        sinUbicar.sort(Comparator.comparingLong(ItemInventario::codigo));
        lstSinUbicar.setItems(FXCollections.observableArrayList(sinUbicar));
        lblSinUbicar.setText("Sin ubicar (" + sinUbicar.size() + ")");
        btnDeshacer.setDisable(pilaDeshacer.isEmpty());
        btnRehacer.setDisable(pilaRehacer.isEmpty());
        lblCambios.setText(hayCambios ? "Cambios sin guardar" : "");
        propiedades();
    }

    private void dibujar() {
        if (tglAnalisis != null && tglAnalisis.isSelected()) {
            if (mapaActual != null) {
                dibujarAnalisis(mapaActual);
            }
            return;
        }
        acomodarPuestos();
        List<Node> nodos = new ArrayList<>();
        Rectangle fondo = new Rectangle(GeometriaPlano.ANCHO, GeometriaPlano.ALTO, Color.WHITE);
        fondo.setMouseTransparent(true);
        nodos.add(fondo);
        if (chkCuadricula.isSelected()) {
            for (double x = REJILLA; x < GeometriaPlano.ANCHO; x += REJILLA) {
                nodos.add(linea(x, 0, x, GeometriaPlano.ALTO));
            }
            for (double y = REJILLA; y < GeometriaPlano.ALTO; y += REJILLA) {
                nodos.add(linea(0, y, GeometriaPlano.ANCHO, y));
            }
        }
        for (EElem e : elems) {
            nodos.add(nodoElemento(e));
        }
        for (EZona z : zonas) {
            nodos.add(nodoZona(z));
        }
        for (EMaq m : maqs) {
            nodos.add(nodoMaquina(m));
        }
        // Los nombres de las zonas van encima de las máquinas para que siempre se lean
        for (EZona z : zonas) {
            nodos.add(etiquetaZona(z));
        }
        boolean vertices = tglVertices.isSelected();
        if (vertices && seleccion instanceof EZona z) {
            nodos.addAll(manijas(z.pts, Color.web(z.color)));
        } else if (vertices && seleccion instanceof EElem e && tglEstructural.isSelected()) {
            nodos.addAll(manijas(e.pts, Color.web("#374151")));
        }
        plano.getChildren().setAll(nodos);
    }

    private static Line linea(double x1, double y1, double x2, double y2) {
        Line l = new Line(x1, y1, x2, y2);
        l.setStroke(Color.web("#EEF0F3"));
        l.setMouseTransparent(true);
        return l;
    }

    private Node nodoElemento(EElem e) {
        Polygon p = poligono(e.pts);
        boolean contorno = "CONTORNO".equals(e.tipo);
        boolean estructural = tglEstructural.isSelected();
        boolean restringida = PlanoService.RESTRINGIDA.equals(e.tipo);
        p.setFill(contorno ? null : "RULETA".equals(e.tipo) ? Color.WHITE
                : "ENTRADA".equals(e.tipo) ? Color.web("#FEF3C7")
                : restringida ? Color.web("#FEE2E2", 0.85) : Color.web("#E5E7EB"));
        p.setStroke(Color.web(restringida ? "#DC2626" : "#374151"));
        p.setStrokeWidth(contorno ? 4 : 2.5);
        if (restringida) {
            p.getStrokeDashArray().setAll(10.0, 6.0);
        }
        if (seleccion == e) {
            p.setStroke(Color.web("#F59E0B"));
        }
        Group g = new Group(p);
        if ("RULETA".equals(e.tipo)) {
            g.getChildren().addAll(ruedaRuleta(e.pts));
        }
        if ("RULETA".equals(e.tipo) && e.etiqueta != null && !e.etiqueta.isBlank()) {
            Vertice centro = GeometriaPlano.centro(aVertices(e.pts));
            double radio = Math.hypot(e.pts.get(0)[0] - centro.x(), e.pts.get(0)[1] - centro.y());
            Text t = textoCentrado(e.etiqueta + (base == null ? "" : " · " + base.puestosRuleta() + " puestos"),
                    new Vertice(centro.x(), centro.y() + radio + PlanoService.PUESTO_ALTO + 18), 13, FontWeight.BOLD,
                    "#374151");
            t.setMouseTransparent(true);
            g.getChildren().add(t);
        } else if (e.etiqueta != null && !e.etiqueta.isBlank()) {
            String texto = e.etiqueta;
            Text t = textoCentrado(texto, GeometriaPlano.centro(aVertices(e.pts)), 14,
                    restringida ? FontWeight.BOLD : FontWeight.NORMAL, restringida ? "#DC2626" : "#374151");
            if ("PASILLO".equals(e.tipo)) {
                t.setRotate(-90);
            }
            g.getChildren().add(t);
        }
        if (contorno) {
            // El contorno no tapa los clics del interior: solo su borde se puede tomar
            p.setPickOnBounds(false);
            g.setPickOnBounds(false);
            p.setMouseTransparent(!estructural);
        }
        g.setCursor(estructural ? Cursor.MOVE : Cursor.DEFAULT);
        g.setOnMousePressed(ev -> {
            if (!estructural) {
                if (!contorno) {
                    mensaje("Elemento fijo: para moverlo, el Administrador general usa el modo estructural.", false);
                }
                return;
            }
            if (seleccion != e) {
                // Solo se vuelve a dibujar al cambiar de elegido: así el doble clic llega a este mismo nodo
                seleccionar(e);
            }
            empezarArrastre(ev);
            ev.consume();
        });
        // Doble clic en el borde con «Vértices»: agrega un punto, igual que en las zonas
        g.setOnMouseClicked(ev -> {
            if (ev.getClickCount() != 2 || ev.getButton() != MouseButton.PRIMARY || !estructural
                    || seleccion != e || !tglVertices.isSelected()) {
                return;
            }
            if ("RULETA".equals(e.tipo)) {
                mensaje("La ruleta es redonda: su tamaño se cambia con «Radio» en Propiedades.", false);
            } else {
                Point2D q = plano.sceneToLocal(ev.getSceneX(), ev.getSceneY());
                agregarVertice(e.pts, q, "el elemento");
            }
            ev.consume();
        });
        g.setOnMouseDragged(ev -> {
            if (estructural && seleccion == e && !tglVertices.isSelected()) {
                arrastrarNodo(g, ev);
            }
        });
        g.setOnMouseReleased(ev -> {
            if (estructural && seleccion == e && !tglVertices.isSelected()) {
                soltarForma(g, e.pts, "el elemento");
            }
        });
        return g;
    }

    private Node nodoZona(EZona z) {
        Polygon p = poligono(z.pts);
        Color c = Color.web(z.color);
        p.setFill(c.deriveColor(0, 1, 1, 0.14));
        p.setStroke(c);
        p.setStrokeWidth(seleccion == z ? 3.5 : 2);
        if (seleccion == z) {
            p.getStrokeDashArray().setAll(10.0, 6.0);
        }
        Group g = new Group(p);
        g.setCursor(Cursor.HAND);
        g.setOnMousePressed(ev -> {
            if (ev.getButton() != MouseButton.PRIMARY) {
                return;
            }
            if (seleccion != z) {
                seleccionar(z);
            }
            empezarArrastre(ev);
            ev.consume();
        });
        g.setOnMouseClicked(ev -> {
            if (ev.getClickCount() == 2 && tglVertices.isSelected() && seleccion == z) {
                Point2D q = plano.sceneToLocal(ev.getSceneX(), ev.getSceneY());
                agregarVertice(z.pts, q, "la zona " + z.codigo);
                ev.consume();
            }
        });
        g.setOnMouseDragged(ev -> {
            if (seleccion == z && !tglVertices.isSelected() && !simulando) {
                arrastrarNodo(g, ev);
            }
        });
        g.setOnMouseReleased(ev -> {
            if (seleccion == z && !tglVertices.isSelected() && !simulando) {
                soltarForma(g, z.pts, "la zona " + z.codigo);
            }
        });
        return g;
    }

    /** Rueda de ruleta dentro del círculo: aro oscuro, casillas rojas y negras y centro. Solo dibujo. */
    private static List<Node> ruedaRuleta(List<double[]> pts) {
        Vertice c = GeometriaPlano.centro(aVertices(pts));
        double r = Math.hypot(pts.get(0)[0] - c.x(), pts.get(0)[1] - c.y());
        List<Node> partes = new ArrayList<>();
        Circle aro = new Circle(c.x(), c.y(), r * 0.92, Color.web("#1F2937"));
        partes.add(aro);
        int casillas = 18;
        for (int i = 0; i < casillas; i++) {
            javafx.scene.shape.Arc a = new javafx.scene.shape.Arc(c.x(), c.y(), r * 0.8, r * 0.8,
                    i * 360.0 / casillas, 360.0 / casillas);
            a.setType(javafx.scene.shape.ArcType.ROUND);
            a.setFill(Color.web(i % 2 == 0 ? "#DC2626" : "#111827"));
            a.setStroke(Color.web("#E5E7EB"));
            a.setStrokeWidth(0.6);
            partes.add(a);
        }
        partes.add(new Circle(c.x(), c.y(), r * 0.5, Color.web("#F3F4F6")));
        partes.add(new Circle(c.x(), c.y(), r * 0.3, Color.web("#6366F1")));
        partes.add(new Circle(c.x(), c.y(), r * 0.1, Color.web("#E0E7FF")));
        partes.forEach(n -> n.setMouseTransparent(true));
        return partes;
    }

    /** Nombre y ocupación de la zona en una placa blanca junto a su primer punto, sin tapar los clics. */
    private Node etiquetaZona(EZona z) {
        int n = maquinasEn(z);
        boolean excedida = z.capacidad != null && n > z.capacidad;
        String texto = z.nombre + " · " + n + (z.capacidad == null ? "" : "/" + z.capacidad);
        Text t = new Text(texto);
        t.setFont(Font.font("Segoe UI", FontWeight.BOLD, 12));
        t.setFill(Color.web(excedida ? "#B91C1C" : z.color));
        double w = t.getLayoutBounds().getWidth();
        double h = t.getLayoutBounds().getHeight();
        // Junto al primer punto de la zona, metida dentro del plano
        double x = z.pts.get(0)[0];
        double y = z.pts.get(0)[1];
        x = Math.max(2, Math.min(GeometriaPlano.ANCHO - w - 10, x + 4));
        y = Math.max(2, Math.min(GeometriaPlano.ALTO - h - 6, y - h - 4 < 2 ? y + 4 : y - h - 4));
        Rectangle fondo = new Rectangle(x, y, w + 10, h + 4);
        fondo.setFill(Color.web("#FFFFFF", 0.9));
        fondo.setArcWidth(8);
        fondo.setArcHeight(8);
        fondo.setStroke(Color.web(z.color));
        fondo.setStrokeWidth(1);
        t.setX(x + 5);
        t.setY(y + h - 1);
        Group g = new Group(fondo, t);
        g.setMouseTransparent(true);
        return g;
    }

    private Node nodoMaquina(EMaq m) {
        if (m.puesto) {
            return nodoPuesto(m);
        }
        Rectangle r = new Rectangle(m.x - m.ancho / 2, m.y - m.alto / 2, m.ancho, m.alto);
        r.setArcWidth(8);
        r.setArcHeight(8);
        EZona z = zonaDe(m);
        r.setFill(Color.web(z == null ? SIN_ZONA : z.color));
        if (seleccion == m) {
            r.setStroke(Color.web("#F59E0B"));
            r.setStrokeWidth(3);
        }
        Text t = textoCentrado(String.valueOf(m.codigo), new Vertice(m.x, m.y), 11, FontWeight.BOLD, "#FFFFFF");
        t.setMouseTransparent(true);
        Group g = new Group(r, t);
        g.getTransforms().add(new Rotate(m.rot, m.x, m.y));
        g.setCursor(Cursor.MOVE);
        javafx.scene.control.Tooltip.install(g, new javafx.scene.control.Tooltip(m.codigo
                + (m.nombre.isEmpty() ? "" : " · " + m.nombre) + (m.juego.isEmpty() ? "" : " · " + m.juego)
                + "\n" + (z == null ? "Sin zona" : z.nombre)));
        g.setOnMousePressed(ev -> {
            seleccionar(m);
            empezarArrastre(ev);
            ev.consume();
        });
        g.setOnMouseDragged(ev -> arrastrarNodo(g, ev));
        g.setOnMouseReleased(ev -> {
            if (!movido) {
                terminarArrastre();
                return;
            }
            double nx = ajustar(m.x + g.getTranslateX());
            double ny = ajustar(m.y + g.getTranslateY());
            if (nx < 0 || ny < 0 || nx > GeometriaPlano.ANCHO || ny > GeometriaPlano.ALTO) {
                mensaje("La máquina no puede quedar fuera del plano.", true);
            } else if (enRestringida(nx, ny)) {
                mensaje("Ahí es un área restringida: no se ponen máquinas. Vuelve a su lugar.", true);
            } else {
                registrar(fotoAntesDeArrastrar);
                m.x = nx;
                m.y = ny;
            }
            terminarArrastre();
            refrescar();
        });
        return g;
    }

    // ==================== PUESTOS DE LA RULETA (DEC-066) ====================

    /** Centro y radio de la ruleta que está en el editor, o null. */
    private double[] ruletaEditor() {
        List<ElementoPlano> lista = new ArrayList<>();
        for (EElem e : elems) {
            if ("RULETA".equals(e.tipo)) {
                lista.add(new ElementoPlano(e.tipo, e.etiqueta, aVertices(e.pts)));
            }
        }
        return PlanoService.ruleta(lista);
    }

    /** Al abrir o importar: el ángulo de cada puesto según dónde está respecto a la rueda. */
    private void tomarAngulosDePuestos() {
        double[] r = ruletaEditor();
        if (r == null) {
            return;
        }
        for (EMaq m : maqs) {
            if (m.puesto) {
                m.angulo = PlanoService.anguloEnRuleta(r, m.x, m.y);
            }
        }
    }

    /** Pone cada puesto sobre la rueda en su ángulo: si la ruleta se mueve o cambia de radio, la siguen. */
    private void acomodarPuestos() {
        double[] r = ruletaEditor();
        if (r == null) {
            return;
        }
        for (EMaq m : maqs) {
            if (m.puesto) {
                double[] l = PlanoService.lugarEnRuleta(r, m.angulo);
                m.x = l[0];
                m.y = l[1];
                m.rot = l[2];
                m.ancho = PlanoService.PUESTO_ANCHO;
                m.alto = PlanoService.PUESTO_ALTO;
            }
        }
    }

    /** Reparte los puestos alrededor de la rueda, en orden de código y desde arriba. */
    private void repartirPuestos() {
        List<EMaq> puestos = maqs.stream().filter(m -> m.puesto).sorted(Comparator.comparingLong(m -> m.codigo))
                .toList();
        if (puestos.isEmpty()) {
            mensaje("No hay puestos de la ruleta para repartir.", true);
            return;
        }
        registrar(foto());
        for (int i = 0; i < puestos.size(); i++) {
            puestos.get(i).angulo = PlanoService.anguloInicial(i, puestos.size());
        }
        refrescar();
        mensaje("Puestos repartidos alrededor de la ruleta.", false);
    }

    /** Un puesto: color de ruleta y su número; al arrastrarlo se desliza solo alrededor de la rueda. */
    private Node nodoPuesto(EMaq m) {
        Rectangle r = new Rectangle(m.x - m.ancho / 2, m.y - m.alto / 2, m.ancho, m.alto);
        r.setArcWidth(6);
        r.setArcHeight(6);
        r.setFill(Color.web(COLOR_PUESTO));
        r.setStroke(seleccion == m ? Color.web("#F59E0B") : Color.web("#111827"));
        r.setStrokeWidth(seleccion == m ? 3 : 1);
        Text t = textoCentrado(String.valueOf(m.codigo), new Vertice(m.x, m.y), 10, FontWeight.BOLD, "#FFFFFF");
        t.setMouseTransparent(true);
        Group g = new Group(r, t);
        Rotate giro = new Rotate(m.rot, m.x, m.y);
        g.getTransforms().add(giro);
        javafx.scene.control.Tooltip.install(g, new javafx.scene.control.Tooltip(m.codigo
                + (m.nombre.isEmpty() ? "" : " · " + m.nombre) + "\nPuesto de la ruleta: se mueve alrededor de la rueda"));
        if (simulando) {
            g.setOnMousePressed(ev -> {
                seleccionar(m);
                mensaje("Los puestos de la ruleta no se mueven en la simulación.", false);
                ev.consume();
            });
            return g;
        }
        g.setCursor(Cursor.HAND);
        double[] angulo = { m.angulo };
        g.setOnMousePressed(ev -> {
            seleccionar(m);
            empezarArrastre(ev);
            ev.consume();
        });
        g.setOnMouseDragged(ev -> {
            double[] rueda = ruletaEditor();
            if (inicioArrastre == null || rueda == null) {
                return;
            }
            Point2D q = plano.sceneToLocal(ev.getSceneX(), ev.getSceneY());
            angulo[0] = PlanoService.anguloEnRuleta(rueda, q.getX(), q.getY());
            double[] l = PlanoService.lugarEnRuleta(rueda, angulo[0]);
            g.setTranslateX(l[0] - m.x);
            g.setTranslateY(l[1] - m.y);
            giro.setAngle(l[2]);
            movido = true;
            ev.consume();
        });
        g.setOnMouseReleased(ev -> {
            if (movido) {
                registrar(fotoAntesDeArrastrar);
                m.angulo = angulo[0];
            }
            terminarArrastre();
            refrescar();
        });
        return g;
    }

    private static final String COLOR_PUESTO = "#7F1D1D";

    private List<Node> manijas(List<double[]> pts, Color color) {
        List<Node> lista = new ArrayList<>();
        for (int i = 0; i < pts.size(); i++) {
            int indice = i;
            double[] pt = pts.get(i);
            Circle c = new Circle(pt[0], pt[1], RADIO_VERTICE, Color.WHITE);
            c.setStroke(color);
            c.setStrokeWidth(2.5);
            c.setCursor(Cursor.CROSSHAIR);
            javafx.scene.control.Tooltip.install(c, new javafx.scene.control.Tooltip(
                    "Arrastre para mover el punto · clic derecho para quitarlo"));
            c.setOnMousePressed(ev -> {
                if (ev.getButton() == MouseButton.SECONDARY) {
                    quitarVertice(pts, indice);
                } else {
                    empezarArrastre(ev);
                }
                ev.consume();
            });
            c.setOnMouseDragged(ev -> {
                if (ev.getButton() != MouseButton.PRIMARY) {
                    return;
                }
                Point2D q = plano.sceneToLocal(ev.getSceneX(), ev.getSceneY());
                c.setCenterX(q.getX());
                c.setCenterY(q.getY());
                movido = true;
                ev.consume();
            });
            c.setOnMouseReleased(ev -> {
                if (!movido) {
                    terminarArrastre();
                    return;
                }
                List<double[]> prueba = copiar(pts);
                prueba.set(indice, new double[] { ajustar(c.getCenterX()), ajustar(c.getCenterY()) });
                String problema = GeometriaPlano.problema(aVertices(prueba));
                if (problema != null) {
                    mensaje(problema + ": el punto vuelve a su lugar.", true);
                } else {
                    registrar(fotoAntesDeArrastrar);
                    pts.set(indice, prueba.get(indice));
                    mensaje(null, false);
                }
                terminarArrastre();
                refrescar();
                ev.consume();
            });
            lista.add(c);
        }
        return lista;
    }

    // ==================== ARRASTRE ====================

    private void empezarArrastre(MouseEvent ev) {
        inicioArrastre = plano.sceneToLocal(ev.getSceneX(), ev.getSceneY());
        fotoAntesDeArrastrar = foto();
        movido = false;
        raiz.requestFocus();
    }

    private void arrastrarNodo(Node n, MouseEvent ev) {
        if (inicioArrastre == null) {
            return;
        }
        Point2D q = plano.sceneToLocal(ev.getSceneX(), ev.getSceneY());
        n.setTranslateX(q.getX() - inicioArrastre.getX());
        n.setTranslateY(q.getY() - inicioArrastre.getY());
        movido = true;
        ev.consume();
    }

    /** Al soltar una zona o un elemento: mueve todos sus puntos si la forma sigue dentro del plano. */
    private void soltarForma(Node n, List<double[]> pts, String que) {
        if (!movido) {
            terminarArrastre();
            return;
        }
        double dx = ajustar(n.getTranslateX());
        double dy = ajustar(n.getTranslateY());
        List<double[]> prueba = new ArrayList<>();
        for (double[] p : pts) {
            prueba.add(new double[] { p[0] + dx, p[1] + dy });
        }
        String problema = GeometriaPlano.problema(aVertices(prueba));
        if (problema != null) {
            mensaje(problema + " (" + que + "): vuelve a su lugar.", true);
        } else {
            registrar(fotoAntesDeArrastrar);
            pts.clear();
            pts.addAll(prueba);
        }
        terminarArrastre();
        refrescar();
    }

    private void terminarArrastre() {
        inicioArrastre = null;
        fotoAntesDeArrastrar = null;
        movido = false;
    }

    private double ajustar(double v) {
        return chkAjustar.isSelected() ? Math.round(v / PASO_AJUSTE) * PASO_AJUSTE : Math.round(v * 10) / 10.0;
    }

    private void agregarVertice(List<double[]> pts, Point2D q, String que) {
        int mejor = 0;
        double menor = Double.MAX_VALUE;
        for (int i = 0; i < pts.size(); i++) {
            double[] a = pts.get(i);
            double[] b = pts.get((i + 1) % pts.size());
            double d = distanciaASegmento(q.getX(), q.getY(), a, b);
            if (d < menor) {
                menor = d;
                mejor = i;
            }
        }
        List<double[]> prueba = copiar(pts);
        prueba.add(mejor + 1, new double[] { ajustar(q.getX()), ajustar(q.getY()) });
        String problema = GeometriaPlano.problema(aVertices(prueba));
        if (problema != null) {
            mensaje(problema + " (" + que + ").", true);
            return;
        }
        registrar(foto());
        pts.clear();
        pts.addAll(prueba);
        refrescar();
    }

    private void quitarVertice(List<double[]> pts, int indice) {
        if (pts.size() <= 3) {
            mensaje("Una forma necesita al menos 3 puntos.", true);
            return;
        }
        List<double[]> prueba = copiar(pts);
        prueba.remove(indice);
        String problema = GeometriaPlano.problema(aVertices(prueba));
        if (problema != null) {
            mensaje(problema + ": no se quitó el punto.", true);
            return;
        }
        registrar(foto());
        pts.remove(indice);
        refrescar();
    }

    static double distanciaASegmento(double x, double y, double[] a, double[] b) {
        double dx = b[0] - a[0];
        double dy = b[1] - a[1];
        double largo = dx * dx + dy * dy;
        double t = largo == 0 ? 0 : Math.max(0, Math.min(1, ((x - a[0]) * dx + (y - a[1]) * dy) / largo));
        double px = a[0] + t * dx;
        double py = a[1] + t * dy;
        return Math.hypot(x - px, y - py);
    }

    // ==================== SELECCIÓN Y PROPIEDADES ====================

    private void seleccionar(Object o) {
        seleccion = o;
        refrescar();
    }

    private void propiedades() {
        boxPropiedades.getChildren().clear();
        GridPane g = new GridPane();
        g.setHgap(8);
        g.setVgap(6);
        if (seleccion instanceof EZona z) {
            lblPropiedades.setText("Propiedades de " + z.nombre);
            TextField nombre = new TextField(z.nombre);
            javafx.scene.control.ComboBox<String> color = selectorColor(z.color);
            TextField capacidad = new TextField(z.capacidad == null ? "" : String.valueOf(z.capacidad));
            capacidad.setPromptText("Sin límite");
            g.addRow(0, etiqueta("Código"), new Label(z.codigo));
            g.addRow(1, etiqueta("Nombre"), nombre);
            g.addRow(2, etiqueta("Color"), color);
            g.addRow(3, etiqueta("Capacidad"), capacidad);
            g.addRow(4, etiqueta("Máquinas"), new Label(String.valueOf(maquinasEn(z))));
            Button aplicar = new Button("Aplicar");
            aplicar.getStyleClass().addAll("toolbar-button", "toolbar-neutral");
            aplicar.setOnAction(e -> {
                Integer cap;
                try {
                    cap = capacidad.getText().isBlank() ? null : Integer.parseInt(capacidad.getText().trim());
                } catch (NumberFormatException ex) {
                    mensaje("La capacidad debe ser un número entero.", true);
                    return;
                }
                if (nombre.getText().isBlank() || (cap != null && cap < 0)) {
                    mensaje("La zona necesita nombre y una capacidad de 0 o más.", true);
                    return;
                }
                registrar(foto());
                z.nombre = nombre.getText().trim();
                z.color = color.getValue();
                z.capacidad = cap;
                refrescar();
            });
            boxPropiedades.getChildren().addAll(g, aplicar);
        } else if (seleccion instanceof EMaq m && m.puesto) {
            lblPropiedades.setText("Puesto " + m.codigo + " de la ruleta");
            g.addRow(0, etiqueta("Nombre"), new Label(m.nombre));
            g.addRow(1, etiqueta("Juego"), new Label(m.juego));
            Label ayuda = gris("Va sobre la rueda: arrástrelo alrededor de ella para cambiar su lugar. Si la ruleta "
                    + "se mueve o cambia de radio, sus puestos la siguen.");
            ayuda.setWrapText(true);
            boxPropiedades.getChildren().addAll(g, ayuda);
        } else if (seleccion instanceof EMaq m) {
            lblPropiedades.setText("Máquina " + m.codigo);
            EZona z = zonaDe(m);
            TextField ancho = new TextField(numero(m.ancho));
            TextField alto = new TextField(numero(m.alto));
            TextField rot = new TextField(numero(m.rot));
            g.addRow(0, etiqueta("Nombre"), new Label(m.nombre));
            g.addRow(1, etiqueta("Juego"), new Label(m.juego));
            g.addRow(2, etiqueta("Zona"), new Label(z == null ? "Sin zona" : z.nombre));
            g.addRow(3, etiqueta("Ancho"), ancho);
            g.addRow(4, etiqueta("Alto"), alto);
            g.addRow(5, etiqueta("Rotación (°)"), rot);
            g.addRow(6, etiqueta("En su lugar desde"), new Label(m.desde == null ? "Recién ubicada"
                    : Periodo.fecha(m.desde)));
            VBox historia = new VBox(3);
            Label tituloHistoria = new Label("Traslados");
            tituloHistoria.setStyle("-fx-font-weight: bold; -fx-padding: 6 0 0 0;");
            historia.getChildren().add(new Label("Cargando…"));
            Long idMaquina = m.id;
            enSegundoPlano(() -> planoService.historial(idMaquina), eventos -> {
                historia.getChildren().clear();
                if (eventos.isEmpty()) {
                    historia.getChildren().add(gris("Sin traslados registrados."));
                }
                for (PlanoService.EventoTraslado t : eventos) {
                    Label l = new Label(Periodo.fecha(t.fecha()) + ": " + t.zonaAntes() + " → " + t.zonaDespues()
                            + "\n" + t.motivo() + (t.conLectura() ? " · con lectura"
                                    : " · sin lectura: tramo sin ubicación asignada"));
                    l.setWrapText(true);
                    l.setMinHeight(Region.USE_PREF_SIZE);
                    l.setStyle("-fx-font-size: 11.5px;");
                    historia.getChildren().add(l);
                }
            }, "No se pudo leer la historia");
            if (base != null && base.soloConsulta()) {
                boxPropiedades.getChildren().addAll(g, tituloHistoria, historia);
                return;
            }
            Button aplicar = new Button("Aplicar");
            aplicar.getStyleClass().addAll("toolbar-button", "toolbar-neutral");
            aplicar.setOnAction(e -> {
                try {
                    double a = Double.parseDouble(ancho.getText().trim().replace(',', '.'));
                    double h = Double.parseDouble(alto.getText().trim().replace(',', '.'));
                    double r = Double.parseDouble(rot.getText().trim().replace(',', '.'));
                    if (a < 10 || a > 200 || h < 10 || h > 200) {
                        mensaje("Ancho y alto deben estar entre 10 y 200.", true);
                        return;
                    }
                    registrar(foto());
                    m.ancho = a;
                    m.alto = h;
                    m.rot = ((r % 360) + 360) % 360;
                    refrescar();
                } catch (NumberFormatException ex) {
                    mensaje("Escriba números en ancho, alto y rotación.", true);
                }
            });
            boxPropiedades.getChildren().addAll(g, aplicar, tituloHistoria, historia);
        } else if (seleccion instanceof EElem el) {
            lblPropiedades.setText(PlanoService.TIPOS.getOrDefault(el.tipo, el.tipo));
            TextField etiqueta = new TextField(el.etiqueta == null ? "" : el.etiqueta);
            g.addRow(0, etiqueta("Texto"), etiqueta);
            boolean ruleta = "RULETA".equals(el.tipo);
            Vertice centro = GeometriaPlano.centro(aVertices(el.pts));
            TextField radio = new TextField(numero(Math.round(Math.hypot(el.pts.get(0)[0] - centro.x(),
                    el.pts.get(0)[1] - centro.y()))));
            if (ruleta) {
                g.addRow(1, etiqueta("Radio"), radio);
            }
            Button aplicar = new Button("Aplicar");
            aplicar.getStyleClass().addAll("toolbar-button", "toolbar-neutral");
            aplicar.setOnAction(e -> {
                List<double[]> forma = el.pts;
                if (ruleta) {
                    double r;
                    try {
                        r = Double.parseDouble(radio.getText().trim().replace(',', '.'));
                    } catch (NumberFormatException ex) {
                        mensaje("El radio debe ser un número.", true);
                        return;
                    }
                    forma = aPuntos(GeometriaPlano.circulo(centro.x(), centro.y(), r, LADOS_RULETA));
                    String problema = r < 20 ? "El radio debe ser de 20 o más" : GeometriaPlano.problema(aVertices(forma));
                    if (problema != null) {
                        mensaje(problema + " (ruleta).", true);
                        return;
                    }
                }
                registrar(foto());
                el.etiqueta = etiqueta.getText().trim();
                el.pts = forma;
                refrescar();
            });
            boxPropiedades.getChildren().addAll(g, aplicar);
            if (ruleta && !(base != null && base.soloConsulta())) {
                Button repartir = new Button("Repartir puestos alrededor");
                repartir.getStyleClass().addAll("toolbar-button", "toolbar-neutral");
                repartir.setOnAction(e -> repartirPuestos());
                Label ayuda = gris("Pone los puestos en orden de código, a la misma distancia, desde arriba. Cada "
                        + "puesto se puede mover después arrastrándolo alrededor de la rueda.");
                ayuda.setWrapText(true);
                boxPropiedades.getChildren().addAll(repartir, ayuda);
            }
        } else {
            lblPropiedades.setText("Propiedades");
            Label ayuda = new Label("Elija una zona o una máquina en el plano. Con «Vértices», arrastre los "
                    + "puntos de la zona elegida, doble clic sobre su borde para agregar uno y clic derecho sobre "
                    + "un punto para quitarlo. Teclas: R rota, Supr quita del plano, Ctrl+Z deshace.");
            ayuda.setWrapText(true);
            ayuda.setStyle("-fx-text-fill: #64748B; -fx-font-size: 11.5px;");
            boxPropiedades.getChildren().add(ayuda);
        }
    }

    private static Label gris(String texto) {
        Label l = new Label(texto);
        l.setWrapText(true);
        l.setStyle("-fx-text-fill: #64748B; -fx-font-size: 11.5px;");
        return l;
    }

    private String nombreZona(String codigo) {
        return zonas.stream().filter(z -> z.codigo.equals(codigo)).map(z -> z.nombre).findFirst()
                .orElse(codigo == null || codigo.isEmpty() ? "Sin zona" : "Zona " + codigo);
    }

    // ==================== VER EN UNA FECHA ====================

    private boolean cambiandoFecha;

    private void verFecha(java.time.LocalDate fecha) {
        if (cambiandoFecha) {
            return;
        }
        if (hayCambios) {
            cambiandoFecha = true;
            dpFecha.setValue(null);
            cambiandoFecha = false;
            mensaje("Guarde o descarte los cambios antes de ver otro día.", true);
            return;
        }
        java.time.LocalDate hoy = java.time.LocalDate.now();
        if (fecha == null || !fecha.isBefore(hoy)) {
            cambiandoFecha = true;
            dpFecha.setValue(null);
            cambiandoFecha = false;
            enSegundoPlano(() -> planoService.cargar().orElse(null), this::cargarEstado, "No se pudo abrir el plano");
            mensaje(null, false);
            return;
        }
        enSegundoPlano(() -> planoService.cargarEn(fecha).orElse(null), estado -> {
            if (estado == null) {
                mensaje("El " + Periodo.fecha(fecha) + " todavía no había plano guardado.", true);
                return;
            }
            cargarEstado(estado);
            mensaje("Así estaba el casino el " + Periodo.fecha(fecha) + ". Para editar, pulse «Hoy».", false);
        }, "No se pudo abrir el plano de esa fecha");
    }

    @FXML
    private void handleHoy() {
        verFecha(null);
    }

    private static Label etiqueta(String texto) {
        Label l = new Label(texto);
        l.setStyle("-fx-text-fill: #64748B;");
        l.setMinWidth(Region.USE_PREF_SIZE);
        return l;
    }

    // ==================== ACCIONES ====================

    @FXML
    private void handleAgregarZona() {
        registrar(foto());
        EZona z = new EZona();
        z.codigo = siguienteCodigo();
        z.nombre = "Zona " + z.codigo;
        z.color = COLORES_NUEVOS[zonas.size() % COLORES_NUEVOS.length];
        z.capacidad = null;
        z.pts = aPuntos(GeometriaPlano.rectangulo(440, 330, 120, 80));
        zonas.add(z);
        seleccion = z;
        mensaje("Zona " + z.codigo + " agregada en el centro: muévala y use «Vértices» para darle forma.", false);
        refrescar();
    }

    @FXML
    private void handleDuplicarZona() {
        if (!(seleccion instanceof EZona origen)) {
            mensaje("Elija primero la zona que quiere duplicar.", true);
            return;
        }
        List<double[]> pts = new ArrayList<>();
        for (double[] p : origen.pts) {
            pts.add(new double[] { p[0] + 30, p[1] + 30 });
        }
        if (GeometriaPlano.problema(aVertices(pts)) != null) {
            pts = copiar(origen.pts);
            for (double[] p : pts) {
                p[0] -= 30;
                p[1] -= 30;
            }
        }
        if (GeometriaPlano.problema(aVertices(pts)) != null) {
            mensaje("No hay espacio para la copia dentro del plano.", true);
            return;
        }
        registrar(foto());
        EZona z = origen.copia();
        z.codigo = siguienteCodigo();
        z.nombre = "Zona " + z.codigo;
        z.pts = pts;
        zonas.add(z);
        seleccion = z;
        refrescar();
    }

    private static final int LADOS_RULETA = 36;

    /** Agrega un elemento fijo en el centro del plano (solo en modo estructural). */
    private void agregarElemento(String tipo) {
        if (!tglEstructural.isSelected()) {
            return;
        }
        double ancho = switch (tipo) {
            case "COLUMNA" -> 40;
            case "ENTRADA" -> 100;
            case "PARED" -> 150;
            default -> 140;
        };
        double alto = switch (tipo) {
            case "COLUMNA" -> 40;
            case "ENTRADA" -> 30;
            case "PARED" -> 8;
            default -> 90;
        };
        EElem e = new EElem();
        e.tipo = tipo;
        e.etiqueta = switch (tipo) {
            case "COLUMNA", "PARED" -> "";
            case PlanoService.RESTRINGIDA -> "NO TOCAR";
            default -> PlanoService.TIPOS.get(tipo).toUpperCase(Locale.ROOT);
        };
        e.pts = aPuntos(GeometriaPlano.rectangulo(ajustar(500 - ancho / 2), ajustar(375 - alto / 2), ancho, alto));
        registrar(foto());
        elems.add(e);
        seleccion = e;
        mensaje(PlanoService.TIPOS.get(tipo) + " agregado en el centro: arrástrelo a su lugar y use «Vértices» "
                + "para darle forma.", false);
        refrescar();
    }

    /**
     * Reemplaza en el editor los elementos fijos y las zonas por el plano de referencia corregido; las
     * máquinas se conservan (las que queden en un área restringida vuelven a «Sin ubicar»). Se puede
     * deshacer y no se guarda hasta «Guardar plano».
     */
    @FXML
    private void handleUsarReferencia() {
        if (!tglEstructural.isSelected()) {
            return;
        }
        registrar(foto());
        elems = new ArrayList<>();
        for (ElementoPlano el : PlanoService.elementosIniciales()) {
            EElem e = new EElem();
            e.tipo = el.tipo();
            e.etiqueta = el.etiqueta();
            e.pts = aPuntos(el.vertices());
            elems.add(e);
        }
        zonas = new ArrayList<>();
        for (ZonaPlano z : PlanoService.zonasIniciales()) {
            EZona ez = new EZona();
            ez.codigo = z.codigo();
            ez.nombre = z.nombre();
            ez.color = z.color();
            ez.capacidad = z.capacidad();
            ez.pts = aPuntos(z.vertices());
            zonas.add(ez);
        }
        int devueltas = 0;
        for (EMaq m : new ArrayList<>(maqs)) {
            if (!m.puesto && enRestringida(m.x, m.y)) {
                maqs.remove(m);
                sinUbicar.add(new ItemInventario(m.id, m.codigo, m.nombre, m.juego));
                devueltas++;
            }
        }
        seleccion = null;
        mensaje("Plano de referencia aplicado" + (devueltas > 0 ? "; " + devueltas
                + " máquinas quedaban en un área «NO TOCAR» y volvieron a «Sin ubicar»" : "")
                + ". Revise y pulse «Guardar plano» (o «Deshacer»).", false);
        refrescar();
    }

    @FXML
    private void handleEliminarElemento() {
        if (!tglEstructural.isSelected() || !(seleccion instanceof EElem e)) {
            mensaje("En modo estructural, elija primero el elemento que quiere eliminar.", true);
            return;
        }
        if ("CONTORNO".equals(e.tipo) || "RULETA".equals(e.tipo)) {
            mensaje("El contorno y la ruleta no se eliminan; se pueden mover o cambiar de forma.", true);
            return;
        }
        registrar(foto());
        elems.remove(e);
        seleccion = null;
        mensaje(PlanoService.TIPOS.getOrDefault(e.tipo, e.tipo) + " eliminado. Puede deshacerlo.", false);
        refrescar();
    }

    @FXML
    private void handleEliminarZona() {
        if (!(seleccion instanceof EZona z)) {
            mensaje("Elija primero la zona que quiere eliminar.", true);
            return;
        }
        int n = maquinasEn(z);
        registrar(foto());
        zonas.remove(z);
        seleccion = null;
        mensaje("Zona " + z.codigo + " eliminada" + (n > 0 ? "; sus " + n + " máquinas quedan sin zona" : "")
                + ". Puede deshacerlo.", false);
        refrescar();
    }

    @FXML
    private void handleRotarIzquierda() {
        rotar(-15);
    }

    @FXML
    private void handleRotarDerecha() {
        rotar(15);
    }

    private void rotar(double grados) {
        if (!(seleccion instanceof EMaq m)) {
            mensaje("Elija primero una máquina para rotarla.", true);
            return;
        }
        if (m.puesto) {
            mensaje("Los puestos de la ruleta se giran solos según su lugar en la rueda.", false);
            return;
        }
        registrar(foto());
        m.rot = ((m.rot + grados) % 360 + 360) % 360;
        refrescar();
    }

    @FXML
    private void handleQuitar() {
        if (!(seleccion instanceof EMaq m)) {
            mensaje("Elija primero una máquina para quitarla del plano.", true);
            return;
        }
        if (m.puesto) {
            mensaje("Los puestos de la ruleta no se quitan: van siempre alrededor de la rueda.", true);
            return;
        }
        registrar(foto());
        maqs.remove(m);
        sinUbicar.add(new ItemInventario(m.id, m.codigo, m.nombre, m.juego));
        seleccion = null;
        refrescar();
    }

    @FXML
    private void handleUbicarEnZona() {
        ItemInventario item = lstSinUbicar.getSelectionModel().getSelectedItem();
        EZona z = seleccion instanceof EZona ez ? ez : lstZonas.getSelectionModel().getSelectedItem();
        if (item == null || z == null) {
            mensaje("Elija una máquina de «Sin ubicar» y una zona.", true);
            return;
        }
        Vertice c = GeometriaPlano.centro(aVertices(z.pts));
        ubicar(item.maquinaId(), c.x(), c.y());
    }

    /** Pone en el plano una máquina de «Sin ubicar». Una misma máquina no puede estar dos veces. */
    private boolean ubicar(Long maquinaId, double x, double y) {
        ItemInventario item = sinUbicar.stream().filter(i -> i.maquinaId().equals(maquinaId)).findFirst().orElse(null);
        if (item == null || maqs.stream().anyMatch(m -> m.id.equals(maquinaId))) {
            mensaje("Esa máquina ya está en el plano.", true);
            return false;
        }
        double nx = Math.max(0, Math.min(GeometriaPlano.ANCHO, ajustar(x)));
        double ny = Math.max(0, Math.min(GeometriaPlano.ALTO, ajustar(y)));
        if (enRestringida(nx, ny)) {
            mensaje("Ahí es un área restringida: no se ponen máquinas.", true);
            return false;
        }
        registrar(foto());
        EMaq m = new EMaq();
        m.id = item.maquinaId();
        m.codigo = item.codigo();
        m.nombre = item.nombre();
        m.juego = item.juego();
        m.x = nx;
        m.y = ny;
        m.ancho = PlanoService.ANCHO_MAQUINA;
        m.alto = PlanoService.ALTO_MAQUINA;
        maqs.add(m);
        sinUbicar.remove(item);
        seleccion = m;
        mensaje(null, false);
        refrescar();
        return true;
    }

    @FXML
    private void handleAcercar() {
        zoomManual = true;
        cambiarZoom(zoom * 1.2);
    }

    @FXML
    private void handleAlejar() {
        zoomManual = true;
        cambiarZoom(zoom / 1.2);
    }

    @FXML
    private void handleAjustarVista() {
        zoomManual = false;
        ajustarAlContenido();
    }

    /** true cuando el usuario cambió el zoom; entonces la vista no se reajusta sola. */
    private boolean zoomManual;
    private boolean ajustePendiente;
    private StackPane centrado;
    /** Tamaño del recuadro en el último ajuste. */
    private double anchoAjustado;
    private double altoAjustado;
    /** Cuántas veces se ajustó la vista (la prueba comprueba que el ajuste se detiene). */
    int vecesAjustado;

    double zoomActual() {
        return zoom;
    }

    /** Acerca el plano para que lo dibujado (contorno, zonas y máquinas) llene la ventana, no todo el lienzo. */
    private void ajustarAlContenido() {
        // Tamaño del recuadro menos el lugar de las dos barras de desplazamiento, aparezcan o no
        double vw = scrollPlano.getWidth() - 22;
        double vh = scrollPlano.getHeight() - 22;
        if (vw <= 40 || vh <= 40) {
            return;
        }
        anchoAjustado = scrollPlano.getWidth();
        altoAjustado = scrollPlano.getHeight();
        vecesAjustado++;
        double minX = Double.MAX_VALUE;
        double minY = Double.MAX_VALUE;
        double maxX = -Double.MAX_VALUE;
        double maxY = -Double.MAX_VALUE;
        List<List<double[]>> formas = new ArrayList<>();
        elems.forEach(e -> formas.add(e.pts));
        zonas.forEach(z -> formas.add(z.pts));
        for (List<double[]> pts : formas) {
            for (double[] p : pts) {
                minX = Math.min(minX, p[0]);
                minY = Math.min(minY, p[1]);
                maxX = Math.max(maxX, p[0]);
                maxY = Math.max(maxY, p[1]);
            }
        }
        for (EMaq m : maqs) {
            minX = Math.min(minX, m.x - m.ancho);
            minY = Math.min(minY, m.y - m.ancho);
            maxX = Math.max(maxX, m.x + m.ancho);
            maxY = Math.max(maxY, m.y + m.ancho);
        }
        if (minX > maxX) {
            minX = 0;
            minY = 0;
            maxX = GeometriaPlano.ANCHO;
            maxY = GeometriaPlano.ALTO;
        }
        double margen = 30;
        minX = Math.max(0, minX - margen);
        minY = Math.max(0, minY - margen);
        maxX = Math.min(GeometriaPlano.ANCHO, maxX + margen);
        maxY = Math.min(GeometriaPlano.ALTO, maxY + margen);
        cambiarZoom(Math.min((vw - 24) / (maxX - minX), (vh - 24) / (maxY - minY)));
        // Centra lo dibujado con un margen fijo; si el lienzo completo no cabe, se usan las barras
        double izquierda = Math.max(10, Math.floor((vw - (maxX - minX) * zoom) / 2 - minX * zoom));
        double arriba = Math.max(10, Math.floor((vh - (maxY - minY) * zoom) / 2 - minY * zoom));
        centrado.setPadding(new javafx.geometry.Insets(arriba, 10, 10, izquierda));
        scrollPlano.layout();
        double sobranteX = GeometriaPlano.ANCHO * zoom + izquierda + 10 - scrollPlano.getViewportBounds().getWidth();
        double sobranteY = GeometriaPlano.ALTO * zoom + arriba + 10 - scrollPlano.getViewportBounds().getHeight();
        scrollPlano.setHvalue(sobranteX <= 0 ? 0 : Math.max(0, Math.min(1, (izquierda + minX * zoom - 10) / sobranteX)));
        scrollPlano.setVvalue(sobranteY <= 0 ? 0 : Math.max(0, Math.min(1, (arriba + minY * zoom - 10) / sobranteY)));
    }

    private void zoomEnPunto(double factor, double sceneX, double sceneY) {
        zoomManual = true;
        Point2D enPlano = plano.sceneToLocal(sceneX, sceneY);
        cambiarZoom(zoom * factor);
        scrollPlano.layout();
        Node contenido = scrollPlano.getContent();
        double sobranteX = contenido.getBoundsInLocal().getWidth() - scrollPlano.getViewportBounds().getWidth();
        double sobranteY = contenido.getBoundsInLocal().getHeight() - scrollPlano.getViewportBounds().getHeight();
        Point2D despues = plano.localToScene(enPlano);
        if (sobranteX > 0) {
            double h = scrollPlano.getHvalue() + (despues.getX() - sceneX) / sobranteX;
            scrollPlano.setHvalue(Math.max(0, Math.min(1, h)));
        }
        if (sobranteY > 0) {
            double v = scrollPlano.getVvalue() + (despues.getY() - sceneY) / sobranteY;
            scrollPlano.setVvalue(Math.max(0, Math.min(1, v)));
        }
    }

    // ==================== MAXIMIZAR ====================

    private Node menuOculto;
    private Node encabezadoOculto;
    private boolean ventanaYaMaximizada;

    /** Deja todo el espacio de la ventana al plano: oculta el menú lateral y el encabezado de la app. */
    private void maximizar(boolean si) {
        if (raiz.getScene() == null) {
            return;
        }
        Node principal = raiz.getScene().lookup("#mainBorderPane");
        javafx.stage.Window ventana = raiz.getScene().getWindow();
        if (si) {
            if (principal instanceof javafx.scene.layout.BorderPane bp) {
                menuOculto = bp.getLeft();
                encabezadoOculto = bp.getTop();
                bp.setLeft(null);
                bp.setTop(null);
            }
            if (ventana instanceof javafx.stage.Stage st) {
                ventanaYaMaximizada = st.isMaximized();
                st.setMaximized(true);
            }
            tglMaximizar.setText("Restaurar vista");
        } else {
            if (principal instanceof javafx.scene.layout.BorderPane bp) {
                if (menuOculto != null) {
                    bp.setLeft(menuOculto);
                }
                if (encabezadoOculto != null) {
                    bp.setTop(encabezadoOculto);
                }
            }
            menuOculto = null;
            encabezadoOculto = null;
            if (ventana instanceof javafx.stage.Stage st && !ventanaYaMaximizada) {
                st.setMaximized(false);
            }
            tglMaximizar.setText("Maximizar plano");
        }
        javafx.application.Platform.runLater(this::handleAjustarVista);
    }

    private void cambiarZoom(double nuevo) {
        zoom = Math.max(0.3, Math.min(4, nuevo));
        escala.setX(zoom);
        escala.setY(zoom);
    }

    @FXML
    private void handleDeshacer() {
        if (pilaDeshacer.isEmpty()) {
            return;
        }
        pilaRehacer.push(foto());
        restaurar(pilaDeshacer.pop());
    }

    @FXML
    private void handleRehacer() {
        if (pilaRehacer.isEmpty()) {
            return;
        }
        pilaDeshacer.push(foto());
        restaurar(pilaRehacer.pop());
    }

    @FXML
    private void handleDescartar() {
        if (base != null) {
            cargarEstado(base);
            mensaje("Se descartaron los cambios sin guardar.", false);
        }
    }

    @FXML
    private void handleCrearInicial() {
        enSegundoPlano(planoService::crearPlanoInicial, e -> {
            cargarEstado(e);
            mensaje("Plano inicial creado. Arrastre cada máquina desde «Sin ubicar» a su lugar y guarde.", false);
        }, "No se pudo crear el plano");
    }

    /** Lo que se manda a guardar: el plano del editor y los traslados pedidos. */
    private record Guardado(Long version, List<ElementoPlano> elementos, List<ZonaPlano> zonas,
            List<MaquinaPlano> maquinas, List<PlanoService.TrasladoPedido> pedidos) {
    }

    /**
     * Arma lo que se va a guardar. Las máquinas ya ubicadas (de un día anterior) que cambiaron de zona
     * piden fecha, motivo y lectura; null si el usuario cerró esa ventana.
     */
    private Guardado armarGuardado() {
        List<ElementoPlano> e = new ArrayList<>();
        for (EElem x : elems) {
            e.add(new ElementoPlano(x.tipo, x.etiqueta, aVertices(x.pts)));
        }
        List<ZonaPlano> z = new ArrayList<>();
        for (EZona x : zonas) {
            z.add(new ZonaPlano(x.codigo, x.nombre, x.color, x.capacidad, aVertices(x.pts)));
        }
        List<MaquinaPlano> m = new ArrayList<>();
        for (EMaq x : maqs) {
            m.add(new MaquinaPlano(x.id, x.codigo, x.nombre, x.juego, x.x, x.y, x.rot, x.ancho, x.alto, "", x.desde,
                    x.puesto));
        }
        List<EMaq> movidas = new ArrayList<>();
        java.time.LocalDate hoy = java.time.LocalDate.now();
        for (EMaq x : maqs) {
            if (x.puesto) {
                continue; // un puesto de la ruleta nunca pide traslado (DEC-066)
            }
            EZona ahora = zonaDe(x);
            String codigo = ahora == null ? "" : ahora.codigo;
            if (x.desde != null && x.desde.isBefore(hoy) && !codigo.equals(x.zonaGuardada)) {
                x.zonaNueva = codigo;
                movidas.add(x);
            }
        }
        List<PlanoService.TrasladoPedido> pedidos = new ArrayList<>();
        if (!movidas.isEmpty()) {
            List<PlanoService.TrasladoPedido> respuesta = DialogoTraslados.pedir(raiz, movidas, this::nombreZona);
            if (respuesta == null) {
                mensaje("No se guardó: los traslados necesitan fecha y motivo.", true);
                return null;
            }
            pedidos.addAll(respuesta);
        }
        return new Guardado(base.versionId(), e, z, m, pedidos);
    }

    private String resumenGuardado(EstadoPlano guardado, int traslados) {
        return guardado.maquinas().size() + " máquinas ubicadas, " + guardado.sinUbicar().size() + " sin ubicar"
                + (traslados == 0 ? "" : ", " + traslados + " traslados registrados");
    }

    @FXML
    private void handleGuardar() {
        if (base == null) {
            return;
        }
        Guardado g = armarGuardado();
        if (g == null) {
            return;
        }
        btnGuardar.setDisable(true);
        enSegundoPlano(() -> planoService.guardar(g.version(), g.elementos(), g.zonas(), g.maquinas(), g.pedidos()),
                guardado -> {
                    cargarEstado(guardado);
                    mensaje("Plano guardado: " + resumenGuardado(guardado, g.pedidos().size()) + ".", false);
                }, "No se guardó el plano");
    }

    /**
     * Guarda ya, esperando el resultado (al salir de la pantalla y al importar, DEC-062). Devuelve el
     * plano guardado, o null si no se guardó (el motivo queda en el mensaje y los cambios siguen en el
     * editor).
     */
    private EstadoPlano guardarAhora() {
        if (base == null) {
            return null;
        }
        Guardado g = armarGuardado();
        if (g == null) {
            return null;
        }
        try {
            EstadoPlano guardado = planoService.guardar(g.version(), g.elementos(), g.zonas(), g.maquinas(),
                    g.pedidos());
            cargarEstado(guardado);
            mensaje("Plano guardado: " + resumenGuardado(guardado, g.pedidos().size()) + ".", false);
            return guardado;
        } catch (RuntimeException error) {
            log.warn("No se guardó el plano: {}", error.getMessage());
            String detalle = error instanceof IllegalArgumentException || error instanceof IllegalStateException
                    ? error.getMessage() : CodigoError.texto(error);
            mensaje("No se guardó el plano: " + detalle, true);
            return null;
        }
    }

    /**
     * Al cambiar de pantalla desde el menú (DEC-062): con cambios sin guardar pregunta Guardar,
     * Descartar o Cancelar. true = se puede salir.
     */
    @Override
    public boolean confirmarSalida() {
        if (!hayCambios || base == null || base.soloConsulta()) {
            return true;
        }
        javafx.scene.control.ButtonType guardar = new javafx.scene.control.ButtonType("Guardar",
                javafx.scene.control.ButtonBar.ButtonData.YES);
        // OTHER y no NO: NO cuenta como «cancelar» y la tecla Esc podía descartar los cambios
        javafx.scene.control.ButtonType descartar = new javafx.scene.control.ButtonType("Descartar cambios",
                javafx.scene.control.ButtonBar.ButtonData.OTHER);
        javafx.scene.control.ButtonType cancelar = new javafx.scene.control.ButtonType("Cancelar",
                javafx.scene.control.ButtonBar.ButtonData.CANCEL_CLOSE);
        javafx.scene.control.Alert aviso = new javafx.scene.control.Alert(
                javafx.scene.control.Alert.AlertType.CONFIRMATION,
                "El plano del casino tiene cambios sin guardar. ¿Quiere guardarlos antes de salir?",
                guardar, descartar, cancelar);
        aviso.setTitle("Cambios sin guardar");
        aviso.setHeaderText(null);
        if (raiz.getScene() != null) {
            aviso.initOwner(raiz.getScene().getWindow());
        }
        javafx.scene.control.ButtonType r = aviso.showAndWait().orElse(cancelar);
        if (r == guardar) {
            return guardarAhora() != null;
        }
        if (r == descartar) {
            hayCambios = false;
            return true;
        }
        return false;
    }

    // ==================== EXPORTAR O IMPORTAR EL PLANO (DEC-061) ====================

    @FXML private MenuButton mnuArchivoPlano;

    /** Exportar o importar se usa sobre el plano de hoy, sin cambios pendientes ni otro modo activo. */
    private boolean puedeUsarArchivo(boolean importar) {
        String motivo = base == null ? "Todavía no hay plano del casino."
                : base.soloConsulta() ? "Vuelva al plano de hoy («Hoy») antes de exportar o importar."
                : hayCambios ? "Guarde o descarte los cambios antes de exportar o importar."
                : importar && !base.puedeEditarEstructura()
                        ? "Solo el Administrador general puede importar un plano: cambia paredes, zonas y ruleta."
                : null;
        if (motivo != null) {
            mensaje(motivo, true);
        }
        return motivo == null;
    }

    private javafx.stage.FileChooser selectorPlano(String titulo) {
        javafx.stage.FileChooser selector = new javafx.stage.FileChooser();
        selector.setTitle(titulo);
        selector.getExtensionFilters().add(new javafx.stage.FileChooser.ExtensionFilter(
                "Plano de ExpenseFlow (*." + ArchivoPlano.EXTENSION + ")", "*." + ArchivoPlano.EXTENSION));
        return selector;
    }

    /** Guarda el plano de hoy (estructura, zonas y máquinas por su código) en un archivo. */
    @FXML
    private void handleExportarPlano() {
        if (!puedeUsarArchivo(false)) {
            return;
        }
        javafx.stage.FileChooser selector = selectorPlano("Exportar plano del casino");
        selector.setInitialFileName("plano-casino-" + java.time.LocalDate.now() + "." + ArchivoPlano.EXTENSION);
        java.io.File destino = selector.showSaveDialog(raiz.getScene().getWindow());
        if (destino == null) {
            return;
        }
        List<ElementoPlano> e = new ArrayList<>();
        for (EElem x : elems) {
            e.add(new ElementoPlano(x.tipo, x.etiqueta, aVertices(x.pts)));
        }
        List<ZonaPlano> z = new ArrayList<>();
        for (EZona x : zonas) {
            z.add(new ZonaPlano(x.codigo, x.nombre, x.color, x.capacidad, aVertices(x.pts)));
        }
        List<ArchivoPlano.MaquinaArchivo> m = new ArrayList<>();
        for (EMaq x : maqs) {
            m.add(new ArchivoPlano.MaquinaArchivo(x.codigo, x.x, x.y, x.rot, x.ancho, x.alto));
        }
        String texto = ArchivoPlano.escribir(new ArchivoPlano.Contenido(e, z, m));
        enSegundoPlano(() -> java.nio.file.Files.writeString(destino.toPath(), texto,
                java.nio.charset.StandardCharsets.UTF_8), ruta -> {
                    log.info("Plano del casino exportado: {} zonas, {} máquinas", z.size(), m.size());
                    mensaje("Plano exportado: " + z.size() + " zonas y " + m.size() + " máquinas ubicadas, en «"
                            + destino.getName() + "».", false);
                }, "No se pudo exportar el plano");
    }

    /**
     * Importa un plano exportado: reemplaza estructura y zonas, y pone cada máquina
     * del archivo donde estaba, emparejada por su código. Las que aquí no están activas (o son de la
     * ruleta) se informan y no se ponen; las ubicadas que el archivo no trae vuelven a «Sin ubicar». Antes
     * pregunta y, con «Guardar», se guarda de una vez con las mismas validaciones de «Guardar plano» (DEC-062).
     */
    @FXML
    private void handleImportarPlano() {
        if (!puedeUsarArchivo(true)) {
            return;
        }
        java.io.File origen = selectorPlano("Importar plano del casino").showOpenDialog(raiz.getScene().getWindow());
        if (origen == null) {
            return;
        }
        enSegundoPlano(() -> ArchivoPlano.leer(java.nio.file.Files.readString(origen.toPath(),
                java.nio.charset.StandardCharsets.UTF_8)), c -> importarYGuardar(c, origen.getName()),
                "No se pudo importar el plano");
    }

    /**
     * Pregunta antes de reemplazar y, con «Guardar», pone el archivo en el editor y lo guarda de una vez
     * (DEC-062). Si al guardar falta algo (traslados sin motivo, una forma no válida), el plano importado
     * queda en el editor sin guardar, con el motivo.
     */
    private void importarYGuardar(ArchivoPlano.Contenido c, String archivo) {
        javafx.scene.control.ButtonType guardar = new javafx.scene.control.ButtonType("Guardar",
                javafx.scene.control.ButtonBar.ButtonData.OK_DONE);
        javafx.scene.control.Alert aviso = new javafx.scene.control.Alert(
                javafx.scene.control.Alert.AlertType.CONFIRMATION,
                "«" + archivo + "» trae " + c.zonas().size() + " zonas, " + c.elementos().size()
                        + " elementos fijos y " + c.maquinas().size() + " máquinas ubicadas. Reemplaza el plano de "
                        + "hoy.\n\n¿Guardar el plano importado?",
                guardar, javafx.scene.control.ButtonType.CANCEL);
        aviso.setTitle("Importar plano del casino");
        aviso.setHeaderText(null);
        aviso.initOwner(raiz.getScene().getWindow());
        if (aviso.showAndWait().orElse(javafx.scene.control.ButtonType.CANCEL) != guardar) {
            mensaje("No se importó el plano.", false);
            return;
        }
        String noPuestas = aplicarArchivo(c);
        EstadoPlano guardado = guardarAhora();
        if (guardado != null) {
            mensaje("Plano importado y guardado: " + resumenGuardado(guardado, 0) + "." + noPuestas,
                    !noPuestas.isEmpty());
        } else {
            lblMensaje.setText(lblMensaje.getText() + " El plano importado sigue en pantalla sin guardar." + noPuestas);
        }
    }

    /** Pone el archivo en el editor. Devuelve el aviso de las máquinas que no se pusieron, o "". */
    private String aplicarArchivo(ArchivoPlano.Contenido c) {
        registrar(foto());
        elems = new ArrayList<>();
        for (ElementoPlano el : c.elementos()) {
            EElem e = new EElem();
            e.tipo = el.tipo();
            e.etiqueta = el.etiqueta();
            e.pts = aPuntos(el.vertices());
            elems.add(e);
        }
        zonas = new ArrayList<>();
        for (ZonaPlano z : c.zonas()) {
            EZona ez = new EZona();
            ez.codigo = z.codigo();
            ez.nombre = z.nombre();
            ez.color = z.color();
            ez.capacidad = z.capacidad();
            ez.pts = aPuntos(z.vertices());
            zonas.add(ez);
        }
        java.util.Map<Long, EMaq> ubicadas = new java.util.HashMap<>();
        maqs.forEach(m -> ubicadas.put(m.codigo, m));
        java.util.Map<Long, ItemInventario> libres = new java.util.HashMap<>();
        sinUbicar.forEach(i -> libres.put(i.codigo(), i));
        List<EMaq> nuevas = new ArrayList<>();
        List<Long> faltan = new ArrayList<>();
        for (ArchivoPlano.MaquinaArchivo a : c.maquinas()) {
            EMaq m = ubicadas.remove(a.codigo());
            if (m == null) {
                ItemInventario i = libres.remove(a.codigo());
                if (i == null) {
                    faltan.add(a.codigo());
                    continue;
                }
                m = new EMaq();
                m.id = i.maquinaId();
                m.codigo = i.codigo();
                m.nombre = i.nombre();
                m.juego = i.juego();
            }
            m.x = a.x();
            m.y = a.y();
            m.rot = a.rotacion();
            m.ancho = a.ancho();
            m.alto = a.alto();
            nuevas.add(m);
        }
        maqs = nuevas;
        sinUbicar = new ArrayList<>(libres.values());
        for (EMaq m : ubicadas.values()) {
            if (m.puesto) {
                maqs.add(m); // los puestos que el archivo no trae siguen alrededor de la rueda
            } else {
                sinUbicar.add(new ItemInventario(m.id, m.codigo, m.nombre, m.juego));
            }
        }
        tomarAngulosDePuestos();
        seleccion = null;
        faltan.sort(null);
        log.info("Plano del casino importado al editor: {} zonas, {} máquinas puestas, {} no encontradas",
                zonas.size(), nuevas.size(), faltan.size());
        refrescar();
        javafx.application.Platform.runLater(this::ajustarAlContenido);
        return faltan.isEmpty() ? "" : " No están activas aquí y no se pusieron: "
                + faltan.stream().map(String::valueOf).collect(java.util.stream.Collectors.joining(", ")) + ".";
    }

    // ==================== MODO ANÁLISIS (fase 4, DEC-055) ====================

    private static final String MES = "Mes completo";
    private static final String QUINCENA = "Quincena";
    private static final String[] QUINCENAS = { "1 al 16", "17 al fin de mes" };
    private static final String SIN_DATOS = "#CBD5E1";

    private com.misgastos.service.MapaCalorService.MapaCalor mapaActual;
    private int consultaAnalisis;

    private void configurarAnalisis() {
        cmbTipo.setItems(FXCollections.observableArrayList(MES, QUINCENA));
        cmbTipo.setValue(QUINCENA);
        SelectorMes.configurar(cmbMes);
        cmbQuincena.setItems(FXCollections.observableArrayList(QUINCENAS));
        java.time.LocalDate hoy = java.time.LocalDate.now();
        if (hoy.getDayOfMonth() <= 16) {
            cmbMes.setValue(java.time.YearMonth.from(hoy).minusMonths(1));
            cmbQuincena.getSelectionModel().select(1);
        } else {
            cmbQuincena.getSelectionModel().select(0);
        }
        mostrarQuincena();
        cmbTipo.valueProperty().addListener((o, a, b) -> {
            mostrarQuincena();
            alCambiarPeriodo();
        });
        cmbMes.valueProperty().addListener((o, a, b) -> alCambiarPeriodo());
        cmbQuincena.valueProperty().addListener((o, a, b) -> alCambiarPeriodo());
        tglAnalisis.selectedProperty().addListener((o, a, b) -> modoAnalisis(b));
        tglSimulacion.selectedProperty().addListener((o, a, b) -> modoSimulacion(b));
    }

    private void mostrarQuincena() {
        boolean q = QUINCENA.equals(cmbTipo.getValue());
        lblQuincena.setVisible(q);
        lblQuincena.setManaged(q);
        cmbQuincena.setVisible(q);
        cmbQuincena.setManaged(q);
    }

    @FXML private javafx.scene.control.MenuButton mnuExportar;
    @Autowired
    private com.misgastos.service.InformeBiService informeBiService;

    /** Botón «Exportar»: el informe de negocios completo del periodo elegido (DEC-057). */
    private void configurarExportar() {
        ExportarInformeBi.configurar(mnuExportar, informeBiService, this::periodoElegido);
    }

    private TableroBiService.Periodo periodoElegido() {
        java.time.YearMonth mes = cmbMes.getValue();
        if (mes == null) {
            return null;
        }
        return QUINCENA.equals(cmbTipo.getValue())
                ? TableroBiService.Periodo.quincena(mes, cmbQuincena.getSelectionModel().getSelectedIndex() <= 0 ? 1 : 2)
                : TableroBiService.Periodo.mes(mes);
    }

    private void modoAnalisis(boolean si) {
        if (si && hayCambios) {
            tglAnalisis.setSelected(false);
            mensaje("Guarde o descarte los cambios antes de pasar al modo análisis.", true);
            return;
        }
        mostrarNodo(barra, !si);
        mostrarNodo(panelDerecho, !si);
        mostrarNodo(boxFecha, !si);
        mostrarNodo(btnGuardar, !si);
        mostrarNodo(mnuArchivoPlano, !si);
        mostrarNodo(btnDescartar, !si);
        mostrarNodo(barraAnalisis, si);
        mostrarNodo(panelAnalisis, si);
        mostrarNodo(tglSimulacion, !si);
        tglAnalisis.setText(si ? "Volver a edición" : "Modo análisis");
        mapaActual = null;
        if (si) {
            seleccion = null;
            mensaje(null, false);
            cargarAnalisis();
        } else {
            mensaje(null, false);
            refrescar();
        }
    }

    private static void mostrarNodo(Node n, boolean visible) {
        n.setVisible(visible);
        n.setManaged(visible);
    }

    private void cargarAnalisis() {
        if (!tglAnalisis.isSelected()) {
            return;
        }
        TableroBiService.Periodo periodo = periodoElegido();
        if (periodo == null) {
            return;
        }
        int esta = ++consultaAnalisis;
        boxAnalisis.getChildren().setAll(gris("Calculando…"));
        enSegundoPlano(() -> new Object[] { mapaCalorService.mapa(periodo), mapaCalorService.efectos() }, r -> {
            if (esta != consultaAnalisis || !tglAnalisis.isSelected()) {
                return;
            }
            @SuppressWarnings("unchecked")
            List<com.misgastos.service.MapaCalorService.EfectoTraslado> efectos =
                    (List<com.misgastos.service.MapaCalorService.EfectoTraslado>) r[1];
            mapaActual = (com.misgastos.service.MapaCalorService.MapaCalor) r[0];
            dibujarAnalisis(mapaActual);
            panelAnalisis(mapaActual, efectos);
        }, "No se pudo calcular el mapa de calor");
    }

    private void alCambiarPeriodo() {
        if (tglAnalisis.isSelected()) {
            cargarAnalisis();
        } else if (simulando) {
            recalcularSimulacion();
        }
    }

    // ==================== MODO SIMULACIÓN (fase 5, DEC-056) ====================

    private void modoSimulacion(boolean si) {
        if (si == simulando) {
            return;
        }
        if (si && (hayCambios || base == null || base.soloConsulta())) {
            tglSimulacion.setSelected(false);
            mensaje(base == null ? "Todavía no hay plano del casino."
                    : base.soloConsulta() ? "Vuelva al plano de hoy («Hoy») antes de simular."
                            : "Guarde o descarte los cambios antes de simular.", true);
            return;
        }
        simulando = si;
        firmaSimulacion = null;
        mostrarNodo(barra, !si);
        mostrarNodo(panelDerecho, !si);
        mostrarNodo(boxFecha, !si);
        mostrarNodo(btnGuardar, !si);
        mostrarNodo(mnuArchivoPlano, !si);
        mostrarNodo(btnDescartar, !si);
        mostrarNodo(tglAnalisis, !si);
        mostrarNodo(barraAnalisis, si);
        mostrarNodo(panelAnalisis, si);
        boxLeyenda.getChildren().clear();
        tglSimulacion.setText(si ? "Salir de simulación" : "Modo simulación");
        tglSeleccionar.setSelected(true);
        tglVertices.setSelected(false);
        tglEstructural.setSelected(false);
        if (si) {
            seleccion = null;
            mensaje("Simulación: arrastre máquinas a otra zona para ver el efecto estimado. Nada de esto cambia el "
                    + "plano oficial.", false);
            refrescar();
        } else {
            cargarEstado(base);
            mensaje("Se salió de la simulación. El plano oficial no cambió.", false);
        }
    }

    /** Máquinas que en la simulación están en otro lugar que en el plano oficial. */
    private List<com.misgastos.service.SimulacionBiService.Movimiento> movimientosSimulados() {
        java.util.Map<Long, MaquinaPlano> oficial = new java.util.HashMap<>();
        base.maquinas().forEach(m -> oficial.put(m.maquinaId(), m));
        List<com.misgastos.service.SimulacionBiService.Movimiento> r = new ArrayList<>();
        for (EMaq m : maqs) {
            MaquinaPlano o = oficial.get(m.id);
            if (o != null && (Math.abs(o.x() - m.x) > 0.5 || Math.abs(o.y() - m.y) > 0.5)) {
                r.add(new com.misgastos.service.SimulacionBiService.Movimiento(m.id, m.x, m.y));
            }
        }
        return r;
    }

    private void recalcularSimulacion() {
        TableroBiService.Periodo periodo = periodoElegido();
        if (periodo == null || base == null) {
            return;
        }
        List<com.misgastos.service.SimulacionBiService.Movimiento> movs = movimientosSimulados();
        String firma = periodo.etiqueta() + "|" + movs;
        if (firma.equals(firmaSimulacion)) {
            return;
        }
        firmaSimulacion = firma;
        int esta = ++consultaSimulacion;
        enSegundoPlano(() -> simulacionService.simular(periodo, movs), r -> {
            if (esta == consultaSimulacion && simulando) {
                panelSimulacion(r);
            }
        }, "No se pudo calcular la simulación");
    }

    private void panelSimulacion(com.misgastos.service.SimulacionBiService.ResultadoSimulacion r) {
        List<Node> partes = new ArrayList<>();
        Label titulo = new Label("Simulación · base " + r.base().etiqueta());
        titulo.setStyle("-fx-font-weight: bold; -fx-font-size: 13px;");
        titulo.setWrapText(true);
        partes.add(titulo);
        for (String a : r.avisos()) {
            partes.add(aviso(a));
        }
        if (r.filas().isEmpty()) {
            partes.add(gris("Arrastre una o más máquinas a otra zona. Aquí verá lo que rendiría cada una y el "
                    + "cambio para el casino."));
        } else {
            GridPane g = new GridPane();
            g.setHgap(8);
            g.setVgap(4);
            g.addRow(0, negrita("Máq."), negrita("Zona"), negrita("Hoy/día"), negrita("Estimado"));
            int fila = 1;
            for (com.misgastos.service.SimulacionBiService.FilaSimulacion f : r.filas()) {
                g.addRow(fila++, new Label(String.valueOf(f.codigo())),
                        new Label((f.zonaAntes().isEmpty() ? "—" : f.zonaAntes()) + " → "
                                + (f.zonaDespues().isEmpty() ? "—" : f.zonaDespues())),
                        new Label(pesos(f.porDiaActual())), new Label(pesos(f.porDiaEstimado())));
                if (f.nota() != null && !f.nota().isEmpty()) {
                    Label n = gris(f.nota());
                    g.add(n, 1, fila++, 3, 1);
                }
            }
            for (Node n : g.getChildren()) {
                if (n instanceof Label l && !l.isWrapText()) {
                    l.setMinWidth(Region.USE_PREF_SIZE);
                }
            }
            partes.add(g);
            Label total = new Label("Cambio estimado: " + signo(r.cambioPorDia()) + " por día · "
                    + signo(r.cambioQuincena()) + " por quincena (" + com.misgastos.service.SimulacionBiService
                            .DIAS_QUINCENA + " días)");
            total.setWrapText(true);
            total.setMinHeight(Region.USE_PREF_SIZE);
            total.setStyle("-fx-font-weight: bold; -fx-text-fill: "
                    + (r.cambioPorDia().signum() < 0 ? "#B91C1C" : "#047857") + ";");
            partes.add(total);
        }
        for (String s : r.zonasSobreCapacidad()) {
            partes.add(aviso("Sobre su capacidad: " + s));
        }
        partes.add(gris("Estimado = lo que la máquina rindió por día × (zona nueva / zona vieja por día-máquina), "
                + "con el ajuste limitado a ±50 %. Los puestos de la ruleta van dentro de ella y no se mueven."));
        Button guardar = new Button("Guardar escenario");
        guardar.getStyleClass().addAll("toolbar-button", "toolbar-blue");
        guardar.setOnAction(e -> guardarEscenario());
        Button abrir = new Button("Abrir escenario");
        abrir.getStyleClass().addAll("toolbar-button", "toolbar-neutral");
        abrir.setOnAction(e -> elegirEscenario(false));
        Button borrar = new Button("Eliminar escenario");
        borrar.getStyleClass().addAll("toolbar-button", "toolbar-neutral");
        borrar.setOnAction(e -> elegirEscenario(true));
        Button reiniciar = new Button("Volver al plano oficial");
        reiniciar.getStyleClass().addAll("toolbar-button", "toolbar-neutral");
        reiniciar.setOnAction(e -> {
            cargarEstado(base);
            mensaje("La simulación volvió a como está el plano oficial.", false);
        });
        javafx.scene.layout.FlowPane botones = new javafx.scene.layout.FlowPane(8, 8, guardar, abrir, borrar,
                reiniciar);
        botones.setStyle("-fx-padding: 8 0 0 0;");
        partes.add(botones);
        boxAnalisis.getChildren().setAll(partes);
    }

    private static String signo(java.math.BigDecimal v) {
        return (v.signum() > 0 ? "+" : "") + pesos(v);
    }

    private void estilo(javafx.scene.control.Dialog<?> d) {
        if (raiz.getScene() != null) {
            d.getDialogPane().getStylesheets().addAll(raiz.getScene().getStylesheets());
            d.initOwner(raiz.getScene().getWindow());
        }
    }

    private void guardarEscenario() {
        List<com.misgastos.service.SimulacionBiService.Movimiento> movs = movimientosSimulados();
        if (movs.isEmpty()) {
            mensaje("Mueva al menos una máquina antes de guardar el escenario.", true);
            return;
        }
        javafx.scene.control.TextInputDialog d = new javafx.scene.control.TextInputDialog();
        d.setTitle("Guardar escenario");
        d.setHeaderText("Nombre del escenario (" + movs.size() + " máquinas movidas)");
        d.setContentText("Nombre:");
        estilo(d);
        d.showAndWait().ifPresent(nombre -> enSegundoPlano(
                () -> simulacionService.guardar(nombre, base.versionId(), movs),
                r -> mensaje("Escenario «" + r.nombre() + "» guardado. El plano oficial no cambió.", false),
                "No se pudo guardar el escenario"));
    }

    private void elegirEscenario(boolean eliminar) {
        enSegundoPlano(simulacionService::listar, lista -> {
            if (lista.isEmpty()) {
                mensaje("Todavía no hay escenarios guardados.", false);
                return;
            }
            java.util.Map<String, Long> ids = new java.util.LinkedHashMap<>();
            for (com.misgastos.service.SimulacionBiService.ResumenEscenario r : lista) {
                ids.put(r.nombre() + " · " + Periodo.fecha(r.creadoEn().toLocalDate()) + " · " + r.maquinas()
                        + " máquinas" + (r.creadoPor() == null ? "" : " · " + r.creadoPor()) + " #" + r.id(), r.id());
            }
            javafx.scene.control.ChoiceDialog<String> d = new javafx.scene.control.ChoiceDialog<>(
                    ids.keySet().iterator().next(), ids.keySet());
            d.setTitle(eliminar ? "Eliminar escenario" : "Abrir escenario");
            d.setHeaderText(eliminar ? "Elija el escenario que quiere eliminar" : "Elija el escenario");
            d.setContentText("Escenario:");
            estilo(d);
            d.showAndWait().ifPresent(texto -> {
                Long id = ids.get(texto);
                if (eliminar) {
                    enSegundoPlano(() -> {
                        simulacionService.eliminar(id);
                        return id;
                    }, x -> mensaje("Escenario eliminado.", false), "No se pudo eliminar el escenario");
                } else {
                    enSegundoPlano(() -> simulacionService.abrir(id), this::aplicarEscenario,
                            "No se pudo abrir el escenario");
                }
            });
        }, "No se pudieron leer los escenarios");
    }

    private void aplicarEscenario(List<com.misgastos.service.SimulacionBiService.Movimiento> movs) {
        cargarEstado(base);
        registrar(foto());
        int omitidas = 0;
        for (com.misgastos.service.SimulacionBiService.Movimiento mov : movs) {
            EMaq m = maqs.stream().filter(x -> x.id.equals(mov.maquinaId())).findFirst().orElse(null);
            if (m == null || enRestringida(mov.x(), mov.y())) {
                omitidas++;
                continue;
            }
            m.x = mov.x();
            m.y = mov.y();
        }
        mensaje("Escenario abierto." + (omitidas > 0 ? " " + omitidas + " máquinas ya no están en el plano o "
                + "caerían en un área restringida y se omitieron." : ""), omitidas > 0);
        refrescar();
    }

    /** Valor entre 0 y 1 → color de la escala (morado, azul en la mediana, verde). */
    static Color termico(double t) {
        int[] c = com.misgastos.service.MapaCalorService.color(t);
        return Color.rgb(c[0], c[1], c[2]);
    }

    /** Escala común de máquinas y zonas (utilidad por día), con el color del medio en la mediana (DEC-064). */
    private record Escala(double min, double mediana, double max) {
        double t(java.math.BigDecimal v) {
            return com.misgastos.service.MapaCalorService.posicion(v.doubleValue(), new double[] { min, mediana, max });
        }
    }

    private static Escala escala(com.misgastos.service.MapaCalorService.MapaCalor m) {
        double[] e = com.misgastos.service.MapaCalorService.escala(m);
        return new Escala(e[0], e[1], e[2]);
    }

    private void dibujarAnalisis(com.misgastos.service.MapaCalorService.MapaCalor m) {
        List<Node> nodos = new ArrayList<>();
        Rectangle fondo = new Rectangle(GeometriaPlano.ANCHO, GeometriaPlano.ALTO, Color.WHITE);
        nodos.add(fondo);
        if (m.plano() == null) {
            plano.getChildren().setAll(nodos);
            return;
        }
        Escala esc = escala(m);
        for (ElementoPlano el : m.plano().elementos()) {
            EElem e = new EElem();
            e.tipo = el.tipo();
            e.etiqueta = el.etiqueta();
            e.pts = aPuntos(el.vertices());
            Node n = nodoElemento(e);
            n.setMouseTransparent(true);
            nodos.add(n);
            if ("RULETA".equals(e.tipo) && m.ruletaPorDia() != null) {
                Vertice c = GeometriaPlano.centro(el.vertices());
                double r = Math.hypot(el.vertices().get(0).x() - c.x(), el.vertices().get(0).y() - c.y());
                Text t = textoCentrado(pesos(m.ruletaPorDia()) + "/día", new Vertice(c.x(), c.y() + r + PlanoService.PUESTO_ALTO + 36), 12,
                        FontWeight.BOLD, "#374151");
                t.setMouseTransparent(true);
                nodos.add(t);
            }
        }
        java.util.Map<String, com.misgastos.service.MapaCalorService.CeldaZona> porCodigo = new java.util.HashMap<>();
        m.zonas().forEach(z -> porCodigo.put(z.codigo(), z));
        List<Node> placas = new ArrayList<>();
        for (ZonaPlano z : m.plano().zonas()) {
            com.misgastos.service.MapaCalorService.CeldaZona c = porCodigo.get(z.codigo());
            Polygon p = poligono(aPuntos(z.vertices()));
            boolean conDatos = c != null && c.porDia() != null;
            p.setFill(conDatos ? termico(esc.t(c.porDia())).deriveColor(0, 1, 1, 0.45)
                    : Color.web(SIN_DATOS, 0.35));
            p.setStroke(Color.web(z.color()));
            p.setStrokeWidth(2);
            if (c != null && c.estimado()) {
                p.getStrokeDashArray().setAll(8.0, 5.0);
            }
            javafx.scene.control.Tooltip.install(p, new javafx.scene.control.Tooltip(z.nombre() + "\n"
                    + (conDatos ? (c.estimado() ? "≈ " : "") + pesos(c.porDia()) + " por día-máquina · "
                            + pesos(c.utilidad()) + " en el periodo · " + c.maquinas() + " máquinas"
                            : "Sin datos en el periodo")));
            nodos.add(p);
            EZona ez = new EZona();
            ez.codigo = z.codigo();
            ez.nombre = z.nombre() + " · " + (conDatos ? (c.estimado() ? "≈" : "") + pesos(c.porDia()) + "/día"
                    : "sin datos");
            ez.color = z.color();
            ez.capacidad = null;
            ez.pts = aPuntos(z.vertices());
            placas.add(etiquetaZonaTexto(ez, ez.nombre));
        }
        java.util.Map<Long, com.misgastos.service.MapaCalorService.CeldaMaquina> celdas = new java.util.HashMap<>();
        m.maquinas().forEach(c -> celdas.put(c.maquinaId(), c));
        for (MaquinaPlano mp : m.plano().maquinas()) {
            com.misgastos.service.MapaCalorService.CeldaMaquina c = celdas.get(mp.maquinaId());
            boolean conDatos = c != null && c.porDia() != null;
            Rectangle r = new Rectangle(mp.x() - mp.ancho() / 2, mp.y() - mp.alto() / 2, mp.ancho(), mp.alto());
            r.setArcWidth(8);
            r.setArcHeight(8);
            double t = conDatos ? esc.t(c.porDia()) : 0;
            r.setFill(conDatos ? termico(t) : Color.web(SIN_DATOS));
            r.setStroke(Color.web("#1F2937"));
            r.setStrokeWidth(1);
            if (c != null && c.estimado()) {
                r.getStrokeDashArray().setAll(4.0, 3.0);
                r.setStrokeWidth(1.5);
            }
            boolean oscuro = conDatos && com.misgastos.service.MapaCalorService.textoOscuro(
                    com.misgastos.service.MapaCalorService.color(t));
            Text tx = textoCentrado(String.valueOf(mp.codigo()), new Vertice(mp.x(), mp.y()), 11, FontWeight.BOLD,
                    oscuro ? "#111827" : (conDatos ? "#FFFFFF" : "#334155"));
            tx.setMouseTransparent(true);
            Group g = new Group(r, tx);
            g.getTransforms().add(new Rotate(mp.rotacion(), mp.x(), mp.y()));
            javafx.scene.control.Tooltip.install(g, new javafx.scene.control.Tooltip(mp.codigo()
                    + (mp.nombre().isEmpty() ? "" : " · " + mp.nombre()) + "\n" + (conDatos
                            ? (c.estimado() ? "≈ estimado · " : "") + pesos(c.porDia()) + " por día · "
                                    + pesos(c.utilidad()) + " en el periodo · " + c.dias() + " días leídos"
                            : "Sin lecturas en el periodo")));
            nodos.add(g);
        }
        nodos.addAll(placas);
        plano.getChildren().setAll(nodos);
        leyenda(esc, m.hayEstimado());
    }

    private Node etiquetaZonaTexto(EZona z, String texto) {
        Text t = new Text(texto);
        t.setFont(Font.font("Segoe UI", FontWeight.BOLD, 12));
        t.setFill(Color.web("#111827"));
        double w = t.getLayoutBounds().getWidth();
        double h = t.getLayoutBounds().getHeight();
        double x = Math.max(2, Math.min(GeometriaPlano.ANCHO - w - 10, z.pts.get(0)[0] + 4));
        double y = z.pts.get(0)[1];
        y = Math.max(2, Math.min(GeometriaPlano.ALTO - h - 6, y - h - 4 < 2 ? y + 4 : y - h - 4));
        Rectangle fondo = new Rectangle(x, y, w + 10, h + 4);
        fondo.setFill(Color.web("#FFFFFF", 0.92));
        fondo.setArcWidth(8);
        fondo.setArcHeight(8);
        fondo.setStroke(Color.web(z.color));
        t.setX(x + 5);
        t.setY(y + h - 1);
        Group g = new Group(fondo, t);
        g.setMouseTransparent(true);
        return g;
    }

    private void leyenda(Escala esc, boolean hayEstimado) {
        Rectangle barraColor = new Rectangle(140, 12);
        List<javafx.scene.paint.Stop> stops = new ArrayList<>();
        String[] colores = com.misgastos.service.PaletaMapaCalor.actual();
        for (int i = 0; i < colores.length; i++) {
            stops.add(new javafx.scene.paint.Stop((double) i / (colores.length - 1), Color.web(colores[i])));
        }
        barraColor.setFill(new javafx.scene.paint.LinearGradient(0, 0, 1, 0, true,
                javafx.scene.paint.CycleMethod.NO_CYCLE, stops));
        barraColor.setArcWidth(4);
        barraColor.setArcHeight(4);
        Rectangle gris = new Rectangle(12, 12, Color.web(SIN_DATOS));
        boxLeyenda.getChildren().setAll(gris("Utilidad por día:"),
                gris(pesos(java.math.BigDecimal.valueOf(Math.round(esc.min())))), barraColor,
                gris(pesos(java.math.BigDecimal.valueOf(Math.round(esc.max())))),
                gris("· color del medio = mediana " + pesos(java.math.BigDecimal.valueOf(Math.round(esc.mediana())))),
                gris, gris("sin datos"));
        if (hayEstimado) {
            boxLeyenda.getChildren().add(gris("· borde punteado y ≈ = estimado"));
        }
        Button colores2 = new Button("Colores");
        colores2.setTooltip(new javafx.scene.control.Tooltip("Escoger los colores de baja, media y alta"));
        colores2.setMinWidth(Region.USE_PREF_SIZE);
        colores2.setOnAction(e -> escogerColores());
        boxLeyenda.getChildren().add(colores2);
        for (Node n : boxLeyenda.getChildren()) {
            if (n instanceof Label l) {
                l.setWrapText(false);
                l.setMinWidth(Region.USE_PREF_SIZE);
            }
        }
    }

    /**
     * Ventana para escoger los colores de baja, media (la mediana) y alta (DEC-065). Se guardan en este equipo;
     * al guardar se vuelve a pintar el plano. Restablecer pone los predeterminados sin cerrar la ventana.
     */
    private void escogerColores() {
        String[] actuales = com.misgastos.service.PaletaMapaCalor.actual();
        String[] nombres = { "Baja", "Media (mediana)", "Alta" };
        javafx.scene.control.ColorPicker[] selectores = new javafx.scene.control.ColorPicker[3];
        Rectangle muestra = new Rectangle(330, 18);
        muestra.setArcWidth(8);
        muestra.setArcHeight(8);
        Runnable pintarMuestra = () -> {
            List<javafx.scene.paint.Stop> stops = new ArrayList<>();
            for (int i = 0; i < 3; i++) {
                stops.add(new javafx.scene.paint.Stop(i / 2.0, selectores[i].getValue()));
            }
            muestra.setFill(new javafx.scene.paint.LinearGradient(0, 0, 1, 0, true,
                    javafx.scene.paint.CycleMethod.NO_CYCLE, stops));
        };
        GridPane grilla = new GridPane();
        grilla.setHgap(12);
        grilla.setVgap(10);
        for (int i = 0; i < 3; i++) {
            selectores[i] = new javafx.scene.control.ColorPicker(Color.web(actuales[i]));
            selectores[i].setPrefWidth(200);
            selectores[i].setOnAction(e -> pintarMuestra.run());
            grilla.addRow(i, new Label(nombres[i] + ":"), selectores[i]);
        }
        pintarMuestra.run();
        Label nota = gris("Entre un color y otro se mezclan poco a poco. Se guardan en este equipo y valen también "
                + "para el informe PDF.");
        nota.setWrapText(true);
        nota.setMaxWidth(330);
        VBox contenido = new VBox(12, grilla, muestra, nota);

        javafx.scene.control.Dialog<ButtonType> d = new javafx.scene.control.Dialog<>();
        d.setTitle("Colores del plano");
        d.setHeaderText("Colores de la utilidad por día");
        ButtonType guardar = new ButtonType("Guardar", ButtonBar.ButtonData.OK_DONE);
        ButtonType restablecer = new ButtonType("Restablecer", ButtonBar.ButtonData.LEFT);
        d.getDialogPane().getButtonTypes().addAll(restablecer, guardar, ButtonType.CANCEL);
        d.getDialogPane().setContent(contenido);
        d.getDialogPane().lookupButton(restablecer).addEventFilter(javafx.event.ActionEvent.ACTION, e -> {
            e.consume();
            for (int i = 0; i < 3; i++) {
                selectores[i].setValue(Color.web(com.misgastos.service.PaletaMapaCalor.PREDETERMINADA[i]));
            }
            pintarMuestra.run();
        });
        estilo(d);
        if (d.showAndWait().orElse(ButtonType.CANCEL) != guardar) {
            return;
        }
        String[] hex = new String[3];
        for (int i = 0; i < 3; i++) {
            hex[i] = aHex(selectores[i].getValue());
        }
        if (java.util.Arrays.equals(hex, com.misgastos.service.PaletaMapaCalor.PREDETERMINADA)) {
            com.misgastos.service.PaletaMapaCalor.restablecer();
        } else {
            com.misgastos.service.PaletaMapaCalor.guardar(hex[0], hex[1], hex[2]);
        }
        if (mapaActual != null) {
            dibujarAnalisis(mapaActual);
        }
        mensaje("Colores guardados en este equipo.", false);
    }

    static String aHex(Color c) {
        return String.format("#%02X%02X%02X", (int) Math.round(c.getRed() * 255), (int) Math.round(c.getGreen() * 255),
                (int) Math.round(c.getBlue() * 255));
    }

    private void panelAnalisis(com.misgastos.service.MapaCalorService.MapaCalor m,
            List<com.misgastos.service.MapaCalorService.EfectoTraslado> efectos) {
        List<Node> partes = new ArrayList<>();
        Label titulo = new Label("Utilidad por zona · " + m.periodo().etiqueta());
        titulo.setStyle("-fx-font-weight: bold; -fx-font-size: 13px;");
        titulo.setWrapText(true);
        partes.add(titulo);
        if (m.plano() == null) {
            partes.add(gris("Todavía no hay plano del casino."));
        }
        if (m.planoSupuesto()) {
            partes.add(aviso("El periodo es anterior al plano: se muestra el primer plano y se supone que cada "
                    + "máquina estaba en su primera ubicación (≈ estimado)."));
        }
        GridPane g = new GridPane();
        g.setHgap(8);
        g.setVgap(5);
        g.addRow(0, new Label(""), negrita("Zona"), negrita("Máq."), negrita("Utilidad"), negrita("Por día"));
        javafx.scene.layout.ColumnConstraints nombreCol = new javafx.scene.layout.ColumnConstraints();
        nombreCol.setHgrow(javafx.scene.layout.Priority.ALWAYS);
        nombreCol.setMinWidth(70);
        g.getColumnConstraints().setAll(new javafx.scene.layout.ColumnConstraints(), nombreCol);
        int fila = 1;
        Escala esc = escala(m);
        for (com.misgastos.service.MapaCalorService.CeldaZona z : m.zonas()) {
            Rectangle muestra = new Rectangle(12, 12, z.porDia() == null ? Color.web(SIN_DATOS)
                    : termico(esc.t(z.porDia())));
            muestra.setStroke(Color.web(z.color()));
            g.addRow(fila++, muestra, new Label(z.nombre()), new Label(String.valueOf(z.maquinas())),
                    new Label(pesos(z.utilidad())), new Label(z.porDia() == null ? "—"
                            : (z.estimado() ? "≈ " : "") + pesos(z.porDia())));
        }
        fila = filaResumen(g, fila, "Fuera de las zonas", m.fueraDeZonas(), null);
        fila = filaResumen(g, fila, "Sin ubicación asignada", m.sinUbicacion(), null);
        Label total = negrita("Total");
        g.addRow(fila, new Label(""), total, new Label(""), negrita(pesos(m.total())), new Label(""));
        // Las cifras no se cortan; el nombre de la zona baja de línea si no cabe
        for (Node n : g.getChildren()) {
            Integer col = GridPane.getColumnIndex(n);
            if (n instanceof Label l) {
                if (col != null && col == 1) {
                    l.setWrapText(true);
                    l.setMinHeight(Region.USE_PREF_SIZE);
                } else {
                    l.setMinWidth(Region.USE_PREF_SIZE);
                }
            }
        }
        partes.add(g);
        partes.add(gris("El total es igual al del Informe Casino. «Sin ubicación asignada» = tramos de un traslado "
                + "sin lectura o de máquinas que no están en el plano. Por día = utilidad entre los días leídos "
                + "de sus máquinas. " + notaRuleta(m)));

        Label tituloEfectos = new Label("Efecto de los traslados");
        tituloEfectos.setStyle("-fx-font-weight: bold; -fx-font-size: 13px; -fx-padding: 8 0 0 0;");
        partes.add(tituloEfectos);
        if (efectos.isEmpty()) {
            partes.add(gris("Todavía no hay traslados registrados."));
        }
        for (com.misgastos.service.MapaCalorService.EfectoTraslado e : efectos) {
            Label cab = new Label(e.codigo() + " · " + Periodo.fecha(e.fecha()) + " · " + e.zonaAntes() + " → "
                    + e.zonaDespues());
            cab.setStyle("-fx-font-weight: bold;");
            partes.add(cab);
            String detalle = switch (e.estado()) {
                case "CALCULADO" -> "Antes " + pesos(e.antesPorDia()) + "/día → después " + pesos(e.despuesPorDia())
                        + "/día (" + cambio(e.antesPorDia(), e.despuesPorDia()) + "), " + e.dias()
                        + " días a cada lado. El casino en esos días: " + pesos(e.casinoAntesPorDia()) + " → "
                        + pesos(e.casinoDespuesPorDia()) + " (" + cambio(e.casinoAntesPorDia(),
                                e.casinoDespuesPorDia()) + ").";
                case "SIN_LECTURAS" -> "Sin lecturas antes del traslado para comparar.";
                default -> "Pocos datos: se necesitan " + com.misgastos.service.MapaCalorService.MINIMO_DIAS_EFECTO
                        + " días leídos después del traslado.";
            };
            partes.add(gris(detalle + (e.conLectura() ? "" : " Sin lectura al trasladar: el tramo del traslado "
                    + "no se atribuye a ninguna zona.")));
        }
        partes.add(gris("Es una asociación, no una causa: la temporada u otros cambios del casino también influyen."));
        boxAnalisis.getChildren().setAll(partes);
    }

    /** Dónde cuenta la ruleta: sus puestos son máquinas de la zona donde está dibujada (DEC-063). */
    static String notaRuleta(com.misgastos.service.MapaCalorService.MapaCalor m) {
        if (m.ruleta() == null || m.ruleta().signum() == 0 && m.ruletaPorDia() == null) {
            return "";
        }
        String zona = com.misgastos.service.MapaCalorService.zonaDeLaRuleta(m.plano());
        return "La ruleta (total " + pesos(m.ruleta()) + ") ya está incluida "
                + (zona == null ? "en «Fuera de las zonas»" : "en la Zona " + zona)
                + ": cada puesto cuenta como una máquina donde está dibujada la ruleta.";
    }

    private int filaResumen(GridPane g, int fila, String nombre, java.math.BigDecimal utilidad,
            java.math.BigDecimal porDia) {
        if (utilidad == null || utilidad.signum() == 0) {
            return fila;
        }
        g.addRow(fila, new Label(""), new Label(nombre), new Label(""), new Label(pesos(utilidad)),
                new Label(porDia == null ? "" : pesos(porDia)));
        return fila + 1;
    }

    private static String cambio(java.math.BigDecimal antes, java.math.BigDecimal despues) {
        if (antes == null || despues == null || antes.signum() == 0) {
            return "—";
        }
        double p = (despues.doubleValue() - antes.doubleValue()) / Math.abs(antes.doubleValue()) * 100;
        return (p >= 0 ? "+" : "") + Math.round(p) + " %";
    }

    private static Label negrita(String texto) {
        Label l = new Label(texto);
        l.setStyle("-fx-font-weight: bold;");
        return l;
    }

    private static Label aviso(String texto) {
        Label l = new Label(texto);
        l.setWrapText(true);
        l.setMinHeight(Region.USE_PREF_SIZE);
        l.setStyle("-fx-text-fill: #92400E; -fx-background-color: #FEF3C7; -fx-padding: 6; -fx-background-radius: 6;"
                + " -fx-font-size: 11.5px;");
        return l;
    }

    private static String pesos(java.math.BigDecimal v) {
        return v == null ? "—" : com.misgastos.service.EstadisticasService.pesos(v.longValue());
    }

    // ==================== DESHACER ====================

    private Foto foto() {
        List<EZona> z = new ArrayList<>();
        zonas.forEach(x -> z.add(x.copia()));
        List<EElem> e = new ArrayList<>();
        elems.forEach(x -> e.add(x.copia()));
        List<EMaq> m = new ArrayList<>();
        maqs.forEach(x -> m.add(x.copia()));
        return new Foto(z, e, m, new ArrayList<>(sinUbicar));
    }

    private void registrar(Foto antes) {
        if (antes == null) {
            return;
        }
        pilaDeshacer.push(antes);
        while (pilaDeshacer.size() > 100) {
            pilaDeshacer.removeLast();
        }
        pilaRehacer.clear();
        hayCambios = true;
    }

    private void restaurar(Foto f) {
        zonas = f.zonas();
        elems = f.elems();
        maqs = f.maqs();
        sinUbicar = new ArrayList<>(f.sinUbicar());
        seleccion = null;
        hayCambios = true;
        refrescar();
    }

    // ==================== AYUDAS ====================

    private boolean enRestringida(double x, double y) {
        return elems.stream().anyMatch(e -> PlanoService.RESTRINGIDA.equals(e.tipo)
                && GeometriaPlano.contiene(aVertices(e.pts), x, y));
    }

    private int maquinasEn(EZona z) {
        int n = 0;
        for (EMaq m : maqs) {
            if (!m.puesto && zonaDe(m) == z) {
                n++;
            }
        }
        return n;
    }

    /** La zona de una máquina: la primera (por código) que contiene su centro, como al guardar. */
    private EZona zonaDe(EMaq m) {
        return zonas.stream().sorted(Comparator.comparing(z -> z.codigo))
                .filter(z -> GeometriaPlano.contiene(aVertices(z.pts), m.x, m.y)).findFirst().orElse(null);
    }

    private String siguienteCodigo() {
        for (char c = 'A'; c <= 'Z'; c++) {
            String codigo = String.valueOf(c);
            if (zonas.stream().noneMatch(z -> z.codigo.equalsIgnoreCase(codigo))) {
                return codigo;
            }
        }
        return "Z" + (zonas.size() + 1);
    }

    private static Polygon poligono(List<double[]> pts) {
        Polygon p = new Polygon();
        for (double[] v : pts) {
            p.getPoints().addAll(v[0], v[1]);
        }
        return p;
    }

    private static Text textoCentrado(String texto, Vertice centro, double tamano, FontWeight peso, String color) {
        Text t = new Text(texto);
        t.setFont(Font.font("Segoe UI", peso, tamano));
        t.setFill(Color.web(color));
        t.setTextAlignment(javafx.scene.text.TextAlignment.CENTER);
        double w = t.getLayoutBounds().getWidth();
        double h = t.getLayoutBounds().getHeight();
        t.setX(centro.x() - w / 2);
        t.setY(centro.y() - h / 2 + tamano);
        return t;
    }

    private static List<double[]> aPuntos(List<Vertice> v) {
        List<double[]> p = new ArrayList<>();
        v.forEach(x -> p.add(new double[] { x.x(), x.y() }));
        return p;
    }

    private static List<Vertice> aVertices(List<double[]> p) {
        List<Vertice> v = new ArrayList<>();
        p.forEach(x -> v.add(new Vertice(x[0], x[1])));
        return v;
    }

    private static List<double[]> copiar(List<double[]> p) {
        List<double[]> c = new ArrayList<>();
        p.forEach(x -> c.add(x.clone()));
        return c;
    }

    /** Colores de zona con nombre (los de las zonas A–F y algunos más). */
    private static final java.util.LinkedHashMap<String, String> COLORES_ZONA = new java.util.LinkedHashMap<>();
    static {
        COLORES_ZONA.put("#6366F1", "Índigo");
        COLORES_ZONA.put("#06B6D4", "Turquesa");
        COLORES_ZONA.put("#10B981", "Verde");
        COLORES_ZONA.put("#64748B", "Gris pizarra");
        COLORES_ZONA.put("#8B5CF6", "Violeta");
        COLORES_ZONA.put("#F97316", "Naranja");
        COLORES_ZONA.put("#0EA5E9", "Azul cielo");
        COLORES_ZONA.put("#EAB308", "Amarillo");
        COLORES_ZONA.put("#EC4899", "Rosa");
        COLORES_ZONA.put("#EF4444", "Rojo");
        COLORES_ZONA.put("#84CC16", "Lima");
        COLORES_ZONA.put("#A16207", "Café");
    }

    private static javafx.scene.control.ComboBox<String> selectorColor(String actual) {
        String hex = actual == null ? "#6366F1" : actual.toUpperCase(java.util.Locale.ROOT);
        List<String> opciones = new ArrayList<>(COLORES_ZONA.keySet());
        if (!opciones.contains(hex)) {
            opciones.add(0, hex);
        }
        javafx.scene.control.ComboBox<String> cb = new javafx.scene.control.ComboBox<>(
                FXCollections.observableArrayList(opciones));
        javafx.util.Callback<javafx.scene.control.ListView<String>, ListCell<String>> celdas = l -> new ListCell<>() {
            @Override
            protected void updateItem(String c, boolean vacio) {
                super.updateItem(c, vacio);
                if (vacio || c == null) {
                    setText(null);
                    setGraphic(null);
                    return;
                }
                Rectangle muestra = new Rectangle(16, 16, Color.web(c));
                muestra.setArcWidth(4);
                muestra.setArcHeight(4);
                setGraphic(muestra);
                setText(COLORES_ZONA.getOrDefault(c, "Personalizado"));
            }
        };
        cb.setCellFactory(celdas);
        cb.setButtonCell(celdas.call(null));
        cb.setValue(hex);
        cb.setMaxWidth(Double.MAX_VALUE);
        return cb;
    }

    private static String numero(double d) {
        return d == Math.rint(d) ? String.valueOf((long) d) : String.format(Locale.ROOT, "%.1f", d);
    }

    private void mensaje(String texto, boolean error) {
        boolean hay = texto != null && !texto.isBlank();
        lblMensaje.setVisible(hay);
        lblMensaje.setManaged(hay);
        lblMensaje.setText(hay ? (error ? "⚠ " : "") + texto : "");
        lblMensaje.setStyle("-fx-font-size: 12px; -fx-text-fill: " + (error ? "#B45309" : "#047857") + ";");
    }

    private <T> void enSegundoPlano(Callable<T> trabajo, Consumer<T> alTerminar, String siFalla) {
        Task<T> tarea = new Task<>() {
            @Override
            protected T call() throws Exception {
                return trabajo.call();
            }
        };
        tarea.setOnSucceeded(e -> alTerminar.accept(tarea.getValue()));
        tarea.setOnFailed(e -> {
            Throwable error = tarea.getException();
            log.warn("{}: {}", siFalla, error == null ? "" : error.getMessage());
            btnGuardar.setDisable(base == null);
            String detalle = error instanceof IllegalArgumentException || error instanceof IllegalStateException
                    ? error.getMessage() : CodigoError.texto(error);
            mensaje(siFalla + ": " + detalle, true);
        });
        Thread hilo = new Thread(tarea, "plano-casino");
        hilo.setDaemon(true);
        hilo.start();
    }
}
