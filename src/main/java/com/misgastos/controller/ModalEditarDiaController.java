package com.misgastos.controller;

import com.misgastos.diagnostico.CodigoError;
import com.misgastos.model.Empleado;
import com.misgastos.model.Novedad;
import com.misgastos.model.TipoNovedad;
import com.misgastos.model.Turno;
import com.misgastos.service.EmpleadoService;
import com.misgastos.service.ProgramacionService;
import com.misgastos.service.ProgramacionService.Asignacion;
import com.misgastos.service.ProgramacionService.Aviso;
import com.misgastos.service.TurnoService;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import javafx.fxml.FXML;
import javafx.scene.control.Label;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.stage.Stage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import com.misgastos.service.ImpactoNominaService;
import javafx.scene.control.Tooltip;
import com.misgastos.util.ColoresTurno;

/**
 * "Editar este día" del calendario: cambia el turno, descanso o vacío de cada
 * persona solo en un día. Muestra los avisos del día mientras se edita y guarda
 * con el mismo guardado de la semana (ProgramacionService.guardarDia).
 */
@Slf4j
@Component
public class ModalEditarDiaController {

    /** Valor de la opción descanso; vacío se guarda como "sin celda". */
    private static final String DESCANSO = "D";
    private static final String VACIO = "";
    private static final String ETIQUETA_MEDIO = "\u00BD";
    /** Valor del botón «×2»: doble turno (solo 24 y 31 de diciembre, DEC-042). */
    private static final String DOBLE = "X2";
    private static final DateTimeFormatter FORMATO = DateTimeFormatter.ofPattern("EEEE d 'de' MMMM 'de' yyyy",
            new Locale("es", "CO"));

    @FXML
    private Label lblTitulo;
    @FXML
    private Label lblDetalle;
    @FXML
    private GridPane gridPersonas;
    @FXML
    private Label lblAvisos;
    @FXML
    private Label lblError;

    @Autowired
    private ProgramacionService programacionService;
    @Autowired
    private EmpleadoService empleadoService;
    @Autowired
    private TurnoService turnoService;
    @Autowired
    private ImpactoNominaService impactoNominaService;

    private LocalDate fecha;
    private Runnable onGuardarCallback;
    /** Persona → grupo de opciones (el userData del botón elegido es el valor). */
    private final Map<Long, ToggleGroup> grupos = new LinkedHashMap<>();
    /** Lo que había guardado al abrir, para saber si hubo cambios. */
    private final Map<Long, String> inicial = new HashMap<>();
    /** Los dos turnos completos (el doble se guarda en el primero); vacío si el día no admite doble. */
    private List<Turno> turnosDoble = List.of();

    public void setOnGuardarCallback(Runnable callback) {
        this.onGuardarCallback = callback;
    }

    /** Prepara la ventana para un día. Se llama cada vez que se abre (el controlador se reutiliza). */
    public void setDia(LocalDate dia) {
        this.fecha = dia;
        grupos.clear();
        inicial.clear();
        gridPersonas.getChildren().clear();
        ocultarError();

        String texto = FORMATO.format(dia);
        lblTitulo.setText("Editar " + texto.substring(0, 1).toUpperCase() + texto.substring(1));
        List<String> detalle = new ArrayList<>();
        if (ProgramacionService.esDiaRecaudo(dia)) {
            detalle.add("Día de recaudo");
        }

        LocalDate lunes = ProgramacionService.lunesDe(dia);
        Map<Long, String> actual = new HashMap<>();
        for (ProgramacionService.DiaProgramado d : programacionService.leerSemana(lunes)) {
            if (!d.fecha().equals(dia)) {
                continue;
            }
            if (d.esFestivo()) {
                detalle.add(0, "Festivo: " + d.nombreFestivo());
            }
            d.trabajan().forEach(p -> actual.put(p.getEmpleado().getId(), String.valueOf(p.getTurno().getId())));
            d.descansan().forEach(e -> actual.put(e.getId(), DESCANSO));
        }
        turnosDoble = ProgramacionService.esFechaDobleTurno(dia) ? programacionService.turnosDelDoble() : List.of();
        if (!turnosDoble.isEmpty()) {
            detalle.add("Se puede marcar doble turno (×2)");
            programacionService.doblesTurnoEntre(dia, dia).keySet().forEach(id -> actual.put(id, DOBLE));
        }
        lblDetalle.setText(String.join(" · ", detalle));
        Map<String, List<Novedad>> novedades = programacionService.novedadesDeSemana(lunes);

        List<Turno> activos = turnoService.listarActivos().stream()
                .sorted(Comparator.comparing(Turno::getOrden)).toList();
        Map<Long, Turno> todosLosTurnos = new HashMap<>();
        List<Turno> listaTurnos = turnoService.listarTodos();
        listaTurnos.forEach(t -> todosLosTurnos.put(t.getId(), t));
        // Los mismos colores que el calendario e «Ingresar semana»
        Map<Long, String[]> colores = ColoresTurno.porTurno(listaTurnos, ETIQUETA_MEDIO);

        // Vigentes ese día y quien ya tenga celda; encargadas primero
        List<Empleado> personas = empleadoService.listarTodos().stream()
                .filter(e -> e.vigenteEn(dia) || actual.containsKey(e.getId()))
                .sorted(Comparator.comparing((Empleado e) -> !e.isEsEncargada())
                        .thenComparing(Empleado::getNombre, String.CASE_INSENSITIVE_ORDER))
                .toList();

        int fila = 0;
        for (Empleado e : personas) {
            String valor = actual.getOrDefault(e.getId(), VACIO);
            inicial.put(e.getId(), valor);

            Label nombre = new Label(e.getNombre() + (e.isEsEncargada() ? " (encargada)" : ""));
            nombre.setStyle("-fx-font-weight: bold; -fx-font-size: 14px; -fx-text-fill: #1F2433;");
            String novedad = textoNovedad(novedades.get(dia + "|" + e.getId()));
            Label marca = new Label(novedad);
            marca.getStyleClass().add("card-hint");

            ToggleGroup grupo = new ToggleGroup();
            HBox opciones = new HBox(6);
            List<Turno> deEstaFila = new ArrayList<>(activos);
            // Un turno inactivo que la persona ya tenía se conserva como opción. Se compara por id: las
            // listas de turnos activos y de todos traen objetos distintos del mismo turno.
            if (!valor.equals(VACIO) && !valor.equals(DESCANSO) && !valor.equals(DOBLE)) {
                Turno suyo = todosLosTurnos.get(Long.valueOf(valor));
                boolean yaEsta = deEstaFila.stream().anyMatch(t -> t.getId().equals(Long.valueOf(valor)));
                if (suyo != null && !yaEsta) {
                    deEstaFila.add(suyo);
                }
            }
            for (Turno t : deEstaFila) {
                opciones.getChildren().add(opcion(t.getEtiqueta(), String.valueOf(t.getId()), t.getNombre(), grupo,
                        colores.getOrDefault(t.getId(), ColoresTurno.AZUL)));
            }
            if (!turnosDoble.isEmpty()) {
                opciones.getChildren().add(opcion("×2", DOBLE, "Doble turno: " + turnosDoble.get(0).getNombre()
                        + " y " + turnosDoble.get(1).getNombre() + " seguidos", grupo, ColoresTurno.MORADO));
            }
            opciones.getChildren().add(opcion("Des", DESCANSO, "Descanso", grupo, ColoresTurno.GRIS));
            opciones.getChildren().add(opcion("—", VACIO, "Sin asignar ese día", grupo, null));
            grupo.getToggles().stream().filter(b -> Objects.equals(b.getUserData(), valor)).findFirst()
                    .ifPresent(b -> b.setSelected(true));
            // Siempre queda una opción elegida
            grupo.selectedToggleProperty().addListener((obs, antes, ahora) -> {
                if (ahora == null && antes != null) {
                    antes.setSelected(true);
                } else {
                    refrescarAvisos();
                }
            });
            grupos.put(e.getId(), grupo);

            gridPersonas.add(nombre, 0, fila);
            gridPersonas.add(opciones, 1, fila);
            gridPersonas.add(marca, 2, fila);
            fila++;
        }
        refrescarAvisos();
        log.debug("Editar día {}: {} personas", dia, personas.size());
    }

    /**
     * Botón con el estilo de las brochas de «Ingresar semana»: color del turno y borde índigo si está
     * elegido. {@code color} null = «sin asignar», con borde punteado como la celda vacía de la semana.
     */
    private ToggleButton opcion(String texto, String valor, String ayuda, ToggleGroup grupo, String[] color) {
        ToggleButton b = new ToggleButton(texto);
        b.setUserData(valor);
        b.setToggleGroup(grupo);
        b.setMinWidth(52);
        b.setPrefHeight(38);
        b.setTooltip(new Tooltip(ayuda));
        String base = color == null
                ? "-fx-background-color: transparent; -fx-text-fill: #6B7280; -fx-border-style: dashed;"
                : "-fx-background-color: " + color[0] + "; -fx-text-fill: " + color[1] + ";";
        Runnable aplicar = () -> b.setStyle(base + " -fx-font-weight: bold; -fx-font-size: 15px; "
                + "-fx-background-radius: 10; -fx-border-radius: 10; -fx-cursor: hand; "
                + (b.isSelected() ? "-fx-border-color: #3730A3; -fx-border-width: 2;"
                        : "-fx-border-color: " + (color == null ? "#C9CEDD" : "transparent") + "; -fx-border-width: 1.5;"));
        b.selectedProperty().addListener((o, a, elegido) -> aplicar.run());
        aplicar.run();
        return b;
    }

    private static String textoNovedad(List<Novedad> delDia) {
        if (delDia == null || delDia.isEmpty()) {
            return "";
        }
        List<String> tipos = new ArrayList<>();
        for (Novedad n : delDia) {
            TipoNovedad t = TipoNovedad.deNombre(n.getTipo());
            tipos.add(t == null ? n.getTipo() : t.getEtiqueta());
        }
        return String.join(", ", tipos);
    }

    /** Las celdas del día tal como están en la ventana (las vacías no van). */
    private List<Asignacion> celdasDelDia() {
        List<Asignacion> celdas = new ArrayList<>();
        for (Map.Entry<Long, ToggleGroup> en : grupos.entrySet()) {
            String v = valor(en.getValue());
            if (v.equals(VACIO)) {
                continue;
            }
            Long turno = v.equals(DESCANSO) ? null : v.equals(DOBLE) ? turnosDoble.get(0).getId() : Long.valueOf(v);
            celdas.add(new Asignacion(fecha, en.getKey(), turno));
        }
        return celdas;
    }

    /** Quiénes tienen «×2» elegido en la ventana. */
    private java.util.Set<Long> doblesDelDia() {
        java.util.Set<Long> dobles = new java.util.HashSet<>();
        grupos.forEach((id, grupo) -> {
            if (DOBLE.equals(valor(grupo))) {
                dobles.add(id);
            }
        });
        return dobles;
    }

    private static String valor(ToggleGroup grupo) {
        return grupo.getSelectedToggle() == null ? VACIO : String.valueOf(grupo.getSelectedToggle().getUserData());
    }

    private boolean hayCambios() {
        for (Map.Entry<Long, ToggleGroup> en : grupos.entrySet()) {
            if (!valor(en.getValue()).equals(inicial.get(en.getKey()))) {
                return true;
            }
        }
        return false;
    }

    /** Avisos del día con lo que hay en la ventana (no guarda nada). */
    private void refrescarAvisos() {
        try {
            LocalDate lunes = ProgramacionService.lunesDe(fecha);
            List<String> delDia = new ArrayList<>();
            // Dobles de la semana: los guardados de otros días y los de la ventana para este día
            java.util.Set<String> dobles = new java.util.HashSet<>();
            for (String clave : programacionService.clavesDobleTurno(lunes, lunes.plusDays(6))) {
                if (!clave.startsWith(fecha + "|")) {
                    dobles.add(clave);
                }
            }
            doblesDelDia().forEach(id -> dobles.add(fecha + "|" + id));
            for (Aviso a : programacionService.avisos(lunes, programacionService.semanaConDia(fecha, celdasDelDia()),
                    dobles)) {
                if (a.fecha().equals(fecha)) {
                    delDia.add("⚠ " + a.mensaje());
                }
            }
            lblAvisos.setText(delDia.isEmpty() ? "Sin avisos para este día." : String.join("\n", delDia));
        } catch (Exception e) {
            log.error("No se pudieron calcular los avisos del día", e);
            lblAvisos.setText("");
        }
    }

    @FXML
    private void handleGuardar() {
        ocultarError();
        if (!hayCambios()) {
            cerrar();
            return;
        }
        try {
            List<ProgramacionService.Asignacion> delDia = celdasDelDia();
            java.util.Set<Long> dobles = doblesDelDia();
            int[] cambios = { 0 };
            if (!AvisoQuincenaCerrada.guardar(impactoNominaService, List.of(fecha), "editar el día " + fecha,
                    () -> cambios[0] = programacionService.guardarDia(fecha, delDia, dobles))) {
                return;
            }
            int n = cambios[0];
            log.info("Día guardado desde el calendario");
            log.debug("Día {} guardado: {} cambios", fecha, n);
            if (onGuardarCallback != null) {
                onGuardarCallback.run();
            }
            cerrar();
        } catch (Exception e) {
            log.error("No se pudo guardar el día", e);
            mostrarError(CodigoError.texto(e));
        }
    }

    @FXML
    private void handleCancelar() {
        cerrar();
    }

    private void mostrarError(String mensaje) {
        lblError.setText(mensaje == null ? "Error inesperado" : mensaje);
        lblError.setVisible(true);
        lblError.setManaged(true);
    }

    private void ocultarError() {
        lblError.setText("");
        lblError.setVisible(false);
        lblError.setManaged(false);
    }

    private void cerrar() {
        ((Stage) gridPersonas.getScene().getWindow()).close();
    }
}
