package com.misgastos.controller;

import com.misgastos.model.Tarea;
import com.misgastos.service.TareaService.Aviso;
import com.misgastos.service.TareaService.Avisos;
import com.misgastos.service.TareaService.Situacion;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Window;

/**
 * Ventana al iniciar sesión con las tareas vencidas o en aviso (DEC-067, TAR-008). «Recordarme en 1 hora» la
 * vuelve a mostrar mientras la sesión siga abierta (TAR-009).
 */
final class AvisoTareas {

    enum Respuesta {
        VER, RECORDAR, CERRAR
    }

    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM");
    private static final int MAXIMO = 8;

    private AvisoTareas() {
    }

    static Respuesta mostrar(Window dueno, List<String> estilos, String usuario, Avisos avisos) {
        Dialog<ButtonType> d = new Dialog<>();
        d.setTitle("Tareas");
        d.setHeaderText(saludo(usuario));
        VBox lista = new VBox(2);
        Label resumen = new Label(resumen(avisos));
        resumen.setWrapText(true);
        resumen.setStyle("-fx-text-fill: -text-subtle;");
        lista.getChildren().add(resumen);
        avisos.lista().stream().limit(MAXIMO).forEach(a -> lista.getChildren().add(fila(a)));
        if (avisos.lista().size() > MAXIMO) {
            Label mas = new Label("y " + (avisos.lista().size() - MAXIMO) + " más en la lista del Calendario.");
            mas.setStyle("-fx-text-fill: -text-subtle; -fx-font-size: 12px;");
            lista.getChildren().add(mas);
        }
        lista.setPrefWidth(460);
        ButtonType ver = new ButtonType("Ver tareas", ButtonBar.ButtonData.OK_DONE);
        ButtonType recordar = new ButtonType("Recordarme en 1 hora", ButtonBar.ButtonData.OTHER);
        ButtonType cerrar = new ButtonType("Cerrar", ButtonBar.ButtonData.CANCEL_CLOSE);
        d.getDialogPane().getButtonTypes().addAll(cerrar, recordar, ver);
        d.getDialogPane().setContent(lista);
        d.getDialogPane().getStylesheets().addAll(estilos);
        for (ButtonType b : d.getDialogPane().getButtonTypes()) {
            Node n = d.getDialogPane().lookupButton(b);
            if (n instanceof Button boton) {
                boton.setMinWidth(Region.USE_PREF_SIZE);
            }
        }
        if (dueno != null) {
            d.initOwner(dueno);
        }
        ButtonType r = d.showAndWait().orElse(cerrar);
        return r == ver ? Respuesta.VER : r == recordar ? Respuesta.RECORDAR : Respuesta.CERRAR;
    }

    static String saludo(String usuario) {
        int hora = LocalTime.now().getHour();
        return (hora < 12 ? "Buenos días" : hora < 19 ? "Buenas tardes" : "Buenas noches") + ", " + usuario;
    }

    /**
     * «Tienes 2 tareas que vencen pronto.» o «Tienes 3 tareas: 1 vencida, 1 que vence hoy y 1 que vence
     * pronto.» Siempre dice «tarea» o «tareas».
     */
    static String resumen(Avisos a) {
        long total = a.lista().size();
        long vencidas = a.vencidas();
        long hoy = a.deHoy();
        long pronto = total - vencidas - hoy;
        List<long[]> partes = new ArrayList<>();
        if (vencidas > 0) {
            partes.add(new long[] { 0, vencidas });
        }
        if (hoy > 0) {
            partes.add(new long[] { 1, hoy });
        }
        if (pronto > 0) {
            partes.add(new long[] { 2, pronto });
        }
        String inicio = "Tienes " + total + (total == 1 ? " tarea" : " tareas");
        if (partes.size() == 1) {
            return inicio + " " + parte(partes.get(0)[0], total) + ".";
        }
        StringBuilder sb = new StringBuilder(inicio).append(": ");
        for (int i = 0; i < partes.size(); i++) {
            sb.append(i == 0 ? "" : i == partes.size() - 1 ? " y " : ", ").append(partes.get(i)[1]).append(' ')
                    .append(parte(partes.get(i)[0], partes.get(i)[1]));
        }
        return sb.append('.').toString();
    }

    private static String parte(long tipo, long n) {
        boolean una = n == 1;
        if (tipo == 0) {
            return una ? "vencida" : "vencidas";
        }
        return (una ? "que vence " : "que vencen ") + (tipo == 1 ? "hoy" : "pronto");
    }

    private static HBox fila(Aviso a) {
        Tarea t = a.tarea();
        Label chip = new Label(TareasController.textoSituacion(a.situacion()));
        chip.getStyleClass().addAll("tarea-chip", TareasController.claseSituacion(a.situacion()));
        chip.setMinWidth(Region.USE_PREF_SIZE);
        Label titulo = new Label(t.getTitulo() + (a.propia() ? "" : " · de " + t.getResponsable().getUsername()));
        titulo.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(titulo, Priority.ALWAYS);
        Label cuando = new Label(cuando(t, a.situacion()));
        cuando.setMinWidth(Region.USE_PREF_SIZE);
        cuando.setStyle("-fx-font-size: 12px; -fx-text-fill: "
                + (a.situacion() == Situacion.VENCIDA ? "#B91C1C" : "-text-subtle") + ";");
        HBox fila = new HBox(10, chip, titulo, cuando);
        fila.setAlignment(Pos.CENTER_LEFT);
        fila.setStyle("-fx-padding: 6 0; -fx-border-color: transparent transparent #e2e8f0 transparent;");
        return fila;
    }

    static String cuando(Tarea t, Situacion s) {
        LocalDate hoy = LocalDate.now();
        String hora = t.getHoraLimite() == null ? "" : " " + t.getHoraLimite();
        if (t.getFechaLimite().equals(hoy)) {
            return "hoy" + hora;
        }
        if (t.getFechaLimite().equals(hoy.minusDays(1))) {
            return "ayer" + hora;
        }
        if (t.getFechaLimite().equals(hoy.plusDays(1))) {
            return "mañana" + hora;
        }
        return t.getFechaLimite().format(FECHA) + hora;
    }
}
