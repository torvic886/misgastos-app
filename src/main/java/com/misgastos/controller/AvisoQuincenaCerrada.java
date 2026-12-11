package com.misgastos.controller;

import com.misgastos.diagnostico.CodigoError;
import com.misgastos.service.ImpactoNominaService;
import java.time.LocalDate;
import java.util.Collection;
import java.util.Optional;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.TextArea;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Guarda un cambio de turnos u horas. Si toca una quincena que ya terminó (DEC-016), antes
 * muestra el valor de los recibos antes y después (DEC-017) y pregunta; al guardar lo deja en
 * el Registro de cambios. Sin el permiso «Modificar quincenas terminadas» (DEC-018) solo
 * informa y no guarda.
 */
final class AvisoQuincenaCerrada {

    private static final Logger log = LoggerFactory.getLogger(AvisoQuincenaCerrada.class);

    private AvisoQuincenaCerrada() {
    }

    /**
     * Ejecuta {@code guardar} si ninguna fecha cae en una quincena terminada o si la persona
     * confirma. Devuelve false si eligió no guardar. Los errores de {@code guardar} se propagan.
     */
    static boolean guardar(ImpactoNominaService impactoNomina, Collection<LocalDate> fechas, String origen,
            Runnable guardar) {
        ImpactoNominaService.Impacto impacto = impactoNomina.simular(fechas, LocalDate.now(), guardar);
        if (impacto == null) {
            guardar.run();
            return true;
        }
        if (!impactoNomina.puedeGuardar()) {
            impactoNomina.registrarBloqueo(impacto, origen);
            informarSinPermiso(impacto);
            return false;
        }
        if (!confirmar(impacto)) {
            return false;
        }
        // DEC-022: copia de seguridad antes de cambiar algo ya terminado
        String copia;
        try {
            copia = impactoNomina.copiarAntesDeGuardar();
        } catch (Exception e) {
            log.warn("No se pudo hacer la copia previa al cambio de una quincena terminada ({})",
                    e.getClass().getSimpleName());
            if (!guardarSinCopia(e)) {
                return false;
            }
            copia = "sin copia previa: no se pudo crear";
        }
        guardar.run();
        impactoNomina.registrar(impacto, origen, copia);
        return true;
    }

    /** Si la copia falla, se pregunta antes de guardar sin ella. */
    private static boolean guardarSinCopia(Exception error) {
        ButtonType guardar = new ButtonType("Guardar sin copia", ButtonBar.ButtonData.OK_DONE);
        ButtonType volver = new ButtonType("No guardar", ButtonBar.ButtonData.CANCEL_CLOSE);
        Alert alerta = new Alert(Alert.AlertType.WARNING, null, guardar, volver);
        alerta.setTitle("Copia de seguridad");
        alerta.setHeaderText("No se pudo hacer la copia de seguridad antes del cambio");
        alerta.setContentText("Motivo: " + CodigoError.texto(error)
                + "\n\nPuedes no guardar y revisar el espacio del disco, o guardar sin copia.");
        Optional<ButtonType> r = alerta.showAndWait();
        return r.isPresent() && r.get() == guardar;
    }

    private static void informarSinPermiso(ImpactoNominaService.Impacto impacto) {
        Alert alerta = new Alert(Alert.AlertType.INFORMATION, null, ButtonType.CLOSE);
        alerta.setTitle("Quincena terminada");
        alerta.setHeaderText("No tienes permiso para cambiar quincenas terminadas");
        TextArea detalle = new TextArea("El cambio no se guardó. Pídeselo al administrador general.\n\n"
                + "Valor a pagar de cada persona (antes → después) si se hiciera:\n\n" + impacto.texto());
        detalle.setEditable(false);
        detalle.setWrapText(true);
        detalle.setPrefRowCount(10);
        detalle.setPrefColumnCount(48);
        alerta.getDialogPane().setContent(detalle);
        alerta.setResizable(true);
        alerta.showAndWait();
    }

    private static boolean confirmar(ImpactoNominaService.Impacto impacto) {
        ButtonType guardar = new ButtonType("Guardar de todas formas", ButtonBar.ButtonData.OK_DONE);
        ButtonType volver = new ButtonType("No guardar", ButtonBar.ButtonData.CANCEL_CLOSE);
        Alert alerta = new Alert(Alert.AlertType.WARNING, null, guardar, volver);
        alerta.setHeaderText("Este cambio toca una quincena que ya terminó");
        TextArea detalle = new TextArea("Valor a pagar de cada persona (antes → después):\n\n" + impacto.texto()
                + "\n\nSi ya se liquidó o se pagó, la diferencia habrá que ajustarla aparte."
                + "\nSi guardas, este valor queda anotado en el Registro de cambios y antes se hace"
                + " una copia de seguridad en la carpeta de respaldos.");
        detalle.setEditable(false);
        detalle.setWrapText(true);
        detalle.setPrefRowCount(10);
        detalle.setPrefColumnCount(48);
        alerta.getDialogPane().setContent(detalle);
        alerta.setResizable(true);
        Optional<ButtonType> r = alerta.showAndWait();
        return r.isPresent() && r.get() == guardar;
    }
}
