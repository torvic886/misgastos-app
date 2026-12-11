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
        lblDetalle.setText(String.join(" · ", detalle));
        Map<String, List<Novedad>> novedades = programacionService.novedadesDeSemana(lunes);

        List<Turno> activos = turnoService.listarActivos().stream()
                .sorted(Comparator.comparing(Turno::getOrden)).toList();
        Map<Long, Turno> todosLosTurnos = new HashMap<>();
        turnoService.listarTodos().forEach(t -> todosLosTurnos.put(t.getId(), t));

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
            nombre.getStyleClass().add("form-label");
            String novedad = textoNovedad(novedades.get(dia + "|" + e.getId()));
            Label marca = new Label(novedad);
            marca.getStyleClass().add("card-hint");

            ToggleGroup grupo = new ToggleGroup();
            HBox opciones = new HBox(4);
            List<Turno> deEstaFila = new ArrayList<>(activos);
            // Un turno inactivo que la persona ya tenía se conserva como opción
            if (!valor.equals(VACIO) && !valor.equals(DESCANSO)) {
                Turno suyo = todosLosTurnos.get(Long.valueOf(valor));
                if (suyo != null && !deEstaFila.contains(suyo)) {
                    deEstaFila.add(suyo);
                }
            }
            for (Turno t : deEstaFila) {
                opciones.getChildren().add(opcion(t.getEtiqueta(), String.valueOf(t.getId()), t.getNombre(), grupo));
            }
            opciones.getChildren().add(opcion("Des", DESCANSO, "Descanso", grupo));
            opciones.getChildren().add(opcion("—", VACIO, "Sin asignar ese día", grupo));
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

    private ToggleButton opcion(String texto, String valor, String ayuda, ToggleGroup grupo) {
        ToggleButton b = new ToggleButton(texto);
        b.setUserData(valor);
        b.setToggleGroup(grupo);
        b.setMinWidth(42);
        b.setTooltip(new Tooltip(ayuda));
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
            celdas.add(new Asignacion(fecha, en.getKey(), v.equals(DESCANSO) ? null : Long.valueOf(v)));
        }
        return celdas;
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
            for (Aviso a : programacionService.avisos(lunes, programacionService.semanaConDia(fecha, celdasDelDia()))) {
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
            int[] cambios = { 0 };
            if (!AvisoQuincenaCerrada.guardar(impactoNominaService, List.of(fecha), "editar el día " + fecha,
                    () -> cambios[0] = programacionService.guardarDia(fecha, delDia))) {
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
