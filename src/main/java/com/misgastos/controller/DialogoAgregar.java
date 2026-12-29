package com.misgastos.controller;

import com.misgastos.diagnostico.CodigoError;
import com.misgastos.model.Categoria;
import com.misgastos.model.NotaCalendario;
import com.misgastos.model.Subcategoria;
import com.misgastos.model.Tarea.Prioridad;
import com.misgastos.model.TareaFija.Frecuencia;
import com.misgastos.model.Usuario;
import com.misgastos.service.CalendarioService;
import com.misgastos.service.TareaFijaService;
import com.misgastos.service.TareaService;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.time.format.TextStyle;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Function;
import javafx.application.Platform;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.event.ActionEvent;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Dialog;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Screen;
import javafx.stage.Window;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Ventana única «Agregar al calendario» (DEC-085, TAR-036): una tarea, una tarea que se repite (tarea fija) o
 * una nota. Muestra lo básico y deja lo demás en «Más opciones». El día en que se repite sale de la fecha.
 * No guarda: entrega un {@link Pedido} y quien la abre usa los servicios de siempre.
 */
final class DialogoAgregar {

    private static final Logger log = LoggerFactory.getLogger(DialogoAgregar.class);
    private static final Locale CO = Locale.forLanguageTag("es-CO");

    enum Tipo {
        TAREA, NOTA
    }

    enum Repite {
        NO("No", null, NotaCalendario.Repeticion.UNA),
        SEMANA("Semanal", Frecuencia.SEMANA, null),
        QUINCENA("Quincenal", Frecuencia.QUINCENA, null),
        MES("Mensual", Frecuencia.MES, NotaCalendario.Repeticion.MES),
        ANIO("Anual", Frecuencia.ANIO, NotaCalendario.Repeticion.ANIO);

        final String texto;
        final Frecuencia frecuencia;
        /** null: las notas no se repiten así. */
        final NotaCalendario.Repeticion nota;

        Repite(String texto, Frecuencia frecuencia, NotaCalendario.Repeticion nota) {
            this.texto = texto;
            this.frecuencia = frecuencia;
            this.nota = nota;
        }
    }

    record DatosNota(String texto, LocalDate fecha, NotaCalendario.Repeticion repeticion,
            NotaCalendario.Color color) {
    }

    /** Lo que se va a crear: solo uno de los tres viene lleno. */
    record Pedido(TareaService.Datos tarea, TareaFijaService.Datos fija, DatosNota nota) {
    }

    final ObjectProperty<Tipo> tipo = new SimpleObjectProperty<>(Tipo.TAREA);
    final ObjectProperty<Repite> repite = new SimpleObjectProperty<>(Repite.NO);
    final TextField texto = new TextField();
    final DatePicker fecha;
    final ComboBox<Usuario> responsable = new ComboBox<>();
    final CheckBox esPago = new CheckBox("Es un pago (al hacerla, ofrece registrar el gasto)");
    final ComboBox<Categoria> categoria = new ComboBox<>();
    final ComboBox<Subcategoria> subcategoria = new ComboBox<>();
    final TextField hora = new TextField();
    final ComboBox<Prioridad> prioridad = new ComboBox<>();
    final ComboBox<Integer> aviso = new ComboBox<>();
    final TextArea detalle = new TextArea();
    final Hyperlink masOpciones = new Hyperlink("Más opciones");
    final Label confirma = new Label();
    final VBox contenido = new VBox(10);

    private final ToggleGroup colores = new ToggleGroup();
    private final Label explica = new Label();
    private final Label etiquetaTexto = etiqueta("");
    private final Label error = new Label();
    private final HBox filaRepite = new HBox();
    private final HBox filaColor = new HBox(6);
    private final VBox cajaResponsable = new VBox(4);
    private final VBox cajaColor = new VBox(4);
    private final GridPane cajaPago = new GridPane();
    private final GridPane cajaMas = new GridPane();
    private final Label etiquetaHora = etiqueta("Hora");
    private boolean verMas;

    DialogoAgregar(List<Usuario> responsables, Long usuarioActual, List<Categoria> categorias,
            Function<Long, List<Subcategoria>> subcategoriasDe, LocalDate dia, Repite inicial) {
        fecha = new DatePicker(dia);
        fecha.setMaxWidth(Double.MAX_VALUE);
        configurarCampos(responsables, usuarioActual, categorias, subcategoriasDe);
        armar();
        repite.set(inicial);
        tipo.addListener((o, a, b) -> {
            if (b == Tipo.NOTA && repite.get().nota == null) {
                repite.set(Repite.NO);
            }
            error.setText("");
            actualizar();
        });
        repite.addListener((o, a, b) -> actualizar());
        esPago.selectedProperty().addListener((o, a, b) -> actualizar());
        fecha.valueProperty().addListener((o, a, b) -> actualizar());
        aviso.valueProperty().addListener((o, a, b) -> actualizar());
        texto.textProperty().addListener((o, a, b) -> error.setText(""));
        error.managedProperty().bind(error.textProperty().isNotEmpty());
        actualizar();
    }

    // ==================== CAMPOS ====================

    private void configurarCampos(List<Usuario> responsables, Long usuarioActual, List<Categoria> categorias,
            Function<Long, List<Subcategoria>> subcategoriasDe) {
        responsable.getItems().setAll(responsables);
        responsable.setConverter(DialogoTareaFija.convertidor(Usuario::getUsername));
        responsables.stream().filter(u -> Objects.equals(u.getId(), usuarioActual)).findFirst()
                .ifPresent(responsable::setValue);
        responsable.setMaxWidth(Double.MAX_VALUE);

        categoria.getItems().setAll(categorias);
        categoria.setConverter(DialogoTareaFija.convertidor(Categoria::getNombre));
        categoria.setMaxWidth(Double.MAX_VALUE);
        subcategoria.setConverter(DialogoTareaFija.convertidor(Subcategoria::getNombre));
        subcategoria.setMaxWidth(Double.MAX_VALUE);
        categoria.valueProperty().addListener((o, a, b) -> {
            subcategoria.getItems().setAll(b == null ? List.of() : subcategoriasDe.apply(b.getId()));
            subcategoria.setValue(subcategoria.getItems().isEmpty() ? null : subcategoria.getItems().get(0));
        });
        // Sugerencia: la categoría de servicios públicos, si existe
        categorias.stream().filter(c -> c.getNombre() != null && c.getNombre().toLowerCase(CO).contains("servicio"))
                .findFirst().ifPresent(categoria::setValue);

        hora.setPromptText("Sin hora (HH:mm)");
        hora.setPrefColumnCount(10);
        hora.setMaxWidth(Region.USE_PREF_SIZE);
        prioridad.getItems().setAll(Prioridad.values());
        prioridad.setValue(Prioridad.NORMAL);
        aviso.getItems().setAll(TareaService.DIAS_AVISO);
        aviso.setConverter(DialogoTareaFija.convertidor(
                d -> d == 0 ? "El mismo día" : d == 1 ? "1 día antes" : d + " días antes"));
        aviso.setValue(3);
        detalle.setPromptText("Opcional");
        detalle.setPrefRowCount(2);
        detalle.setPrefColumnCount(26);
        detalle.setWrapText(true);
        for (NotaCalendario.Color c : NotaCalendario.Color.values()) {
            ToggleButton b = new ToggleButton();
            b.setUserData(c);
            b.setToggleGroup(colores);
            b.getStyleClass().addAll("cal-color", "cal-nota-" + c.name().toLowerCase(Locale.ROOT));
            b.setPrefSize(28, 28);
            String nombre = c.name().charAt(0) + c.name().substring(1).toLowerCase(CO);
            b.setTooltip(new Tooltip(nombre));
            b.setAccessibleText(nombre);
            b.setSelected(c == NotaCalendario.Color.NARANJA);
            filaColor.getChildren().add(b);
        }
    }

    private void armar() {
        HBox filaTipo = new HBox();
        filaTipo.getStyleClass().add("segmentado");
        segmentos(filaTipo, List.of(Tipo.values()), t -> t == Tipo.TAREA ? "Tarea" : "Nota", tipo);
        filaRepite.getStyleClass().add("segmentado");

        for (Label l : List.of(explica, confirma, error)) {
            l.setWrapText(true);
            l.setMinHeight(Region.USE_PREF_SIZE);
            l.setMaxWidth(Double.MAX_VALUE);
        }
        explica.getStyleClass().add("agregar-explica");
        confirma.getStyleClass().add("agregar-confirma");
        error.getStyleClass().add("agregar-error");

        VBox cajaFecha = new VBox(4, etiqueta("Fecha"), fecha);
        cajaResponsable.getChildren().setAll(etiqueta("Responsable"), responsable);
        cajaColor.getChildren().setAll(etiqueta("Color"), filaColor);
        cajaFecha.setPrefWidth(215);
        cajaResponsable.setPrefWidth(215);
        HBox fila = new HBox(12, cajaFecha, cajaResponsable, cajaColor);

        for (GridPane g : List.of(cajaPago, cajaMas)) {
            g.setHgap(10);
            g.setVgap(8);
        }
        cajaPago.addRow(0, etiqueta("Categoría del gasto"), etiqueta("Subcategoría"));
        cajaPago.addRow(1, categoria, subcategoria);
        cajaPago.setVgap(4);
        categoria.setPrefWidth(215);
        subcategoria.setPrefWidth(215);
        HBox prioridadYAviso = new HBox(10, prioridad, etiqueta("Avisar"), aviso);
        prioridadYAviso.setAlignment(Pos.CENTER_LEFT);
        cajaMas.addRow(0, etiqueta("Prioridad"), prioridadYAviso);
        cajaMas.addRow(1, etiquetaHora, hora);
        cajaMas.addRow(2, etiqueta("Detalle"), detalle);
        masOpciones.setOnAction(e -> {
            verMas = !verMas;
            masOpciones.setVisited(false);
            actualizar();
        });
        contenido.setPrefWidth(480);
        contenido.getChildren().setAll(new VBox(6, filaTipo, explica), new VBox(4, etiquetaTexto, texto), fila,
                new VBox(4, etiqueta("¿Se repite?"), filaRepite), confirma, esPago, cajaPago, masOpciones, cajaMas,
                error);
    }

    /** Botones unidos, como los de Mes y Semana; el elegido queda marcado. */
    private static <T> void segmentos(HBox fila, List<T> valores, Function<T, String> texto,
            ObjectProperty<T> elegido) {
        fila.getChildren().clear();
        for (int i = 0; i < valores.size(); i++) {
            T v = valores.get(i);
            Button b = new Button(texto.apply(v));
            b.getStyleClass().add("seg");
            if (i == 0) {
                b.getStyleClass().add("seg-primero");
            }
            if (i == valores.size() - 1) {
                b.getStyleClass().add("seg-ultimo");
            }
            if (v.equals(elegido.get())) {
                b.getStyleClass().add("seg-activo");
            }
            b.setMinWidth(Region.USE_PREF_SIZE);
            b.setUserData(v);
            b.setOnAction(e -> {
                elegido.set(v);
                marcar(fila, v);
            });
            fila.getChildren().add(b);
        }
    }

    private static void marcar(HBox fila, Object elegido) {
        for (Node n : fila.getChildren()) {
            n.getStyleClass().remove("seg-activo");
            if (elegido.equals(n.getUserData())) {
                n.getStyleClass().add("seg-activo");
            }
        }
    }

    // ==================== QUÉ SE VE ====================

    private void actualizar() {
        boolean nota = tipo.get() == Tipo.NOTA;
        boolean seRepite = repite.get() != Repite.NO;
        List<Repite> posibles = List.of(Repite.values()).stream().filter(r -> !nota || r.nota != null).toList();
        if (filaRepite.getChildren().size() != posibles.size()) {
            segmentos(filaRepite, posibles, r -> r.texto, repite);
        }
        marcar(filaRepite, repite.get());

        explica.setText(nota ? "Solo para recordar: se ve en el día y no hay que marcarla."
                : "Algo por hacer: tiene responsable, avisa y se marca como hecha.");
        etiquetaTexto.setText(nota ? "¿Qué quieres recordar?" : "¿Qué hay que hacer?");
        texto.setPromptText(nota ? "Viene el técnico, cumpleaños de Ana…" : "Pagar arriendo");
        ver(cajaResponsable, !nota);
        ver(cajaColor, nota);
        ver(esPago, !nota && seRepite);
        ver(cajaPago, !nota && seRepite && esPago.isSelected());
        ver(masOpciones, !nota);
        ver(cajaMas, !nota && verMas);
        // La hora es solo de las tareas de una vez: una tarea fija no la guarda
        ver(etiquetaHora, !seRepite);
        ver(hora, !seRepite);
        masOpciones.setText(verMas ? "Menos opciones" : "Más opciones");
        confirma.setText(frase(LocalDate.now()));
        ajustarVentana();
    }

    private static void ver(Node n, boolean si) {
        n.setVisible(si);
        n.setManaged(si);
    }

    private void ajustarVentana() {
        if (contenido.getScene() != null && contenido.getScene().getWindow() != null) {
            Window w = contenido.getScene().getWindow();
            w.sizeToScene();
            // Al crecer hacia abajo no debe pasar del borde de la pantalla
            Screen.getScreensForRectangle(w.getX(), w.getY(), Math.max(1, w.getWidth()), Math.max(1, w.getHeight()))
                    .stream().findFirst().map(Screen::getVisualBounds).ifPresent(b -> {
                        if (w.getY() + w.getHeight() > b.getMaxY()) {
                            w.setY(Math.max(b.getMinY(), b.getMaxY() - w.getHeight()));
                        }
                    });
        }
    }

    /** Lo que va a pasar, en una frase. */
    String frase(LocalDate hoy) {
        LocalDate f = fecha.getValue();
        if (f == null) {
            return "Elige la fecha.";
        }
        String diaMes = f.getDayOfMonth() + " de " + f.getMonth().getDisplayName(TextStyle.FULL, CO);
        if (tipo.get() == Tipo.NOTA) {
            return switch (repite.get()) {
                case MES -> "Se ve cada mes, el día " + f.getDayOfMonth() + ".";
                case ANIO -> "Se ve cada año, el " + diaMes + ".";
                default -> "Se ve solo el " + DialogoTarea.diaYFecha(f) + ".";
            };
        }
        Frecuencia fr = repite.get().frecuencia;
        LocalDate vence = fr == null ? f : primera(fr, f, hoy);
        return (fr == null ? "Vence el " : TareaFijaService.cuando(fr, dia(fr, f), f.getMonthValue())
                + ". La primera vence el ") + DialogoTarea.diaYFecha(vence) + " y avisa desde el "
                + DialogoTarea.diaYFecha(TareaService.fechaAviso(vence, aviso.getValue())) + ".";
    }

    /** Día de la tarea fija según la fecha: 1–7 en la semana, 1–15 en la quincena o el día del mes. */
    static int dia(Frecuencia f, LocalDate fecha) {
        return switch (f) {
            case SEMANA -> fecha.getDayOfWeek().getValue();
            case QUINCENA -> {
                int d = fecha.getDayOfMonth();
                yield d <= 15 ? d : Math.min(15, d - 15);
            }
            case MES, ANIO -> fecha.getDayOfMonth();
        };
    }

    /** La primera vez que vencerá, con las reglas de TAR-013: la de este periodo, o la siguiente si ya pasó. */
    static LocalDate primera(Frecuencia f, LocalDate fecha, LocalDate hoy) {
        TareaFijaService.Periodo p = TareaFijaService.periodo(f, hoy);
        LocalDate limite = TareaFijaService.fechaLimite(f, dia(f, fecha), fecha.getMonthValue(), p);
        if (limite.isBefore(hoy)) {
            p = TareaFijaService.periodo(f, p.hasta().plusDays(1));
            limite = TareaFijaService.fechaLimite(f, dia(f, fecha), fecha.getMonthValue(), p);
        }
        return limite;
    }

    // ==================== LEER ====================

    /** Los datos escritos; IllegalArgumentException con el motivo si falta algo. */
    Pedido leer() {
        boolean nota = tipo.get() == Tipo.NOTA;
        String t = texto.getText() == null ? "" : texto.getText().trim();
        int maximo = nota ? CalendarioService.MAX_TEXTO_NOTA : TareaService.MAX_TITULO;
        exigir(!t.isEmpty(), nota ? "Escribe lo que quieres recordar." : "Escribe qué hay que hacer.");
        exigir(t.length() <= maximo, "El texto puede tener hasta " + maximo + " caracteres.");
        LocalDate f = fecha.getValue();
        exigir(f != null, "Elige la fecha.");
        if (nota) {
            return new Pedido(null, null, new DatosNota(t, f, repite.get().nota,
                    colores.getSelectedToggle() == null ? NotaCalendario.Color.NARANJA
                            : (NotaCalendario.Color) colores.getSelectedToggle().getUserData()));
        }
        exigir(responsable.getValue() != null, "Elige el responsable.");
        Long quien = responsable.getValue().getId();
        Frecuencia fr = repite.get().frecuencia;
        if (fr == null) {
            return new Pedido(new TareaService.Datos(t, detalle.getText(), quien, f, leerHora(), prioridad.getValue(),
                    aviso.getValue()), null, null);
        }
        boolean pago = esPago.isSelected();
        exigir(!pago || (categoria.getValue() != null && subcategoria.getValue() != null),
                "Elige la categoría y la subcategoría del gasto, o quita «Es un pago».");
        return new Pedido(null, new TareaFijaService.Datos(t, detalle.getText(), fr, dia(fr, f),
                fr == Frecuencia.ANIO ? f.getMonthValue() : null, quien, prioridad.getValue(), aviso.getValue(),
                pago ? categoria.getValue().getId() : null, pago ? subcategoria.getValue().getId() : null), null);
    }

    private LocalTime leerHora() {
        String h = hora.getText() == null ? "" : hora.getText().trim();
        if (h.isEmpty()) {
            return null;
        }
        try {
            return LocalTime.parse(h.length() == 4 ? "0" + h : h);
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("Escribe la hora como 18:00, o déjala vacía.");
        }
    }

    private static void exigir(boolean bien, String mensaje) {
        if (!bien) {
            throw new IllegalArgumentException(mensaje);
        }
    }

    // ==================== VENTANA ====================

    /** Muestra la ventana. guardar crea lo pedido; si falla, el motivo sale aquí y no se pierde lo escrito. */
    boolean mostrar(Window dueno, List<String> hojasDeEstilo, Consumer<Pedido> guardar) {
        Dialog<ButtonType> d = new Dialog<>();
        d.setTitle("Agregar al calendario");
        ButtonType ok = new ButtonType("Guardar", ButtonBar.ButtonData.OK_DONE);
        d.getDialogPane().getButtonTypes().addAll(ok, ButtonType.CANCEL);
        d.getDialogPane().setContent(contenido);
        d.getDialogPane().getStylesheets().addAll(hojasDeEstilo);
        if (dueno != null) {
            d.initOwner(dueno);
        }
        d.getDialogPane().lookupButton(ok).addEventFilter(ActionEvent.ACTION, e -> {
            try {
                guardar.accept(leer());
            } catch (IllegalArgumentException | IllegalStateException ex) {
                error.setText(ex.getMessage());
                e.consume();
            } catch (Exception ex) {
                log.error("No se pudo agregar al calendario", ex);
                error.setText(CodigoError.texto(ex));
                e.consume();
            }
            ajustarVentana();
        });
        Platform.runLater(texto::requestFocus);
        return d.showAndWait().filter(b -> b == ok).isPresent();
    }

    private static Label etiqueta(String texto) {
        Label l = new Label(texto);
        l.getStyleClass().add("form-label");
        l.setMinWidth(Region.USE_PREF_SIZE);
        return l;
    }
}
