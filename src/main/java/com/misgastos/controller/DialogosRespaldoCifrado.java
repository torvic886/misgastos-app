package com.misgastos.controller;

import com.misgastos.service.RespaldoCifrado;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Optional;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.print.PrinterJob;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.Window;

/**
 * Ventanas de la contraseña de los respaldos cifrados (DEC-028): al exportar se propone una fuerte y
 * fácil de anotar; al importar se pide la que se usó.
 */
final class DialogosRespaldoCifrado {

    private static final String AVISO_PERDIDA = "Si pierdes esta contraseña, nadie podrá abrir este respaldo, "
            + "ni siquiera soporte. Anótala o imprímela y guárdala aparte del respaldo.";

    private DialogosRespaldoCifrado() {
    }

    // ==================== EXPORTAR ====================

    /** Devuelve la contraseña elegida, o vacío si se canceló. */
    static Optional<String> claveParaExportar(Window dueno, String nombreArchivo) {
        Dialog<String> d = dialogo(dueno, "Contraseña del respaldo");
        ButtonType exportar = new ButtonType("Exportar", ButtonBar.ButtonData.OK_DONE);
        d.getDialogPane().getButtonTypes().addAll(new ButtonType("Cancelar", ButtonBar.ButtonData.CANCEL_CLOSE), exportar);
        botonesCompletos(d);

        Label titulo = titulo("Contraseña del respaldo");
        Label explicacion = texto("El respaldo se guardará cifrado. Para importarlo vas a necesitar esta contraseña. "
                + "Te proponemos una fuerte y fácil de anotar; puedes escribir otra si prefieres (mínimo "
                + RespaldoCifrado.LARGO_MINIMO + " caracteres).");

        TextField clave = new TextField(RespaldoCifrado.proponerClave());
        clave.setStyle("-fx-font-family: 'Consolas', monospace; -fx-font-size: 16px; -fx-font-weight: bold;");
        clave.setPrefColumnCount(30);

        Button otra = new Button("Proponer otra");
        Button copiar = new Button("Copiar");
        Button imprimir = new Button("Imprimir");
        for (Button b : new Button[] {otra, copiar, imprimir}) {
            b.getStyleClass().add("search-button");
        }
        otra.setOnAction(e -> {
            clave.setText(RespaldoCifrado.proponerClave());
            copiar.setText("Copiar");
        });
        copiar.setOnAction(e -> {
            ClipboardContent c = new ClipboardContent();
            c.putString(clave.getText());
            Clipboard.getSystemClipboard().setContent(c);
            copiar.setText("Copiada");
        });
        imprimir.setOnAction(e -> imprimir(dueno, nombreArchivo, clave.getText()));
        HBox botones = new HBox(8, otra, copiar, imprimir);

        Label aviso = texto(AVISO_PERDIDA);
        aviso.setStyle("-fx-text-fill: #b45309; -fx-font-weight: bold;");
        CheckBox anotada = new CheckBox("Ya anoté o guardé esta contraseña");
        Label error = error();

        Node botonExportar = d.getDialogPane().lookupButton(exportar);
        Runnable revisar = () -> {
            boolean larga = clave.getText().trim().length() >= RespaldoCifrado.LARGO_MINIMO;
            error.setText(larga ? "" : "La contraseña debe tener al menos " + RespaldoCifrado.LARGO_MINIMO + " caracteres.");
            botonExportar.setDisable(!larga || !anotada.isSelected());
        };
        clave.textProperty().addListener((o, a, n) -> {
            anotada.setSelected(false);   // si cambia, hay que volver a anotarla
            revisar.run();
        });
        anotada.selectedProperty().addListener((o, a, n) -> revisar.run());
        revisar.run();

        VBox caja = new VBox(12, titulo, explicacion, clave, botones, aviso, anotada, error);
        caja.setPadding(new Insets(16));
        d.getDialogPane().setContent(caja);
        d.setResultConverter(b -> b == exportar ? clave.getText().trim() : null);
        return d.showAndWait();
    }

    private static void imprimir(Window dueno, String nombreArchivo, String clave) {
        PrinterJob trabajo = PrinterJob.createPrinterJob();
        if (trabajo == null || !trabajo.showPrintDialog(dueno)) {
            return;
        }
        Label t = new Label("ExpenseFlow · Contraseña de respaldo");
        t.setStyle("-fx-font-size: 18px; -fx-font-weight: bold;");
        Label archivo = new Label("Archivo: " + nombreArchivo);
        Label fecha = new Label("Fecha: " + LocalDateTime.now().format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")));
        Label c = new Label(clave);
        c.setStyle("-fx-font-family: 'Consolas', monospace; -fx-font-size: 22px; -fx-font-weight: bold;");
        Label nota = new Label("Guarda esta hoja aparte del respaldo. Sin esta contraseña el respaldo no se puede abrir.");
        nota.setWrapText(true);
        nota.setMaxWidth(420);
        VBox hoja = new VBox(12, t, archivo, fecha, c, nota);
        hoja.setPadding(new Insets(30));
        if (trabajo.printPage(hoja)) {
            trabajo.endJob();
        }
    }

    // ==================== IMPORTAR ====================

    /** Pide la contraseña de un respaldo cifrado; {@code error} se muestra si el intento anterior falló. */
    static Optional<String> claveParaImportar(Window dueno, String nombreArchivo, String error) {
        Dialog<String> d = dialogo(dueno, "Respaldo cifrado");
        ButtonType abrir = new ButtonType("Abrir respaldo", ButtonBar.ButtonData.OK_DONE);
        d.getDialogPane().getButtonTypes().addAll(new ButtonType("Cancelar", ButtonBar.ButtonData.CANCEL_CLOSE), abrir);
        botonesCompletos(d);

        PasswordField clave = new PasswordField();
        clave.setPromptText("Contraseña del respaldo");
        TextField visible = new TextField();
        visible.setManaged(false);
        visible.setVisible(false);
        visible.textProperty().bindBidirectional(clave.textProperty());
        CheckBox mostrar = new CheckBox("Mostrar contraseña");
        mostrar.selectedProperty().addListener((o, a, n) -> {
            visible.setVisible(n);
            visible.setManaged(n);
            clave.setVisible(!n);
            clave.setManaged(!n);
        });

        Label lblError = error();
        lblError.setText(error == null ? "" : error);
        VBox caja = new VBox(12, titulo("Respaldo cifrado"),
                texto("«" + nombreArchivo + "» está protegido. Escribe la contraseña que se usó al exportarlo."),
                clave, visible, mostrar, lblError);
        caja.setPadding(new Insets(16));
        d.getDialogPane().setContent(caja);
        d.setOnShown(e -> clave.requestFocus());
        d.setResultConverter(b -> b == abrir ? clave.getText().trim() : null);
        return d.showAndWait().filter(s -> !s.isEmpty());
    }

    // ==================== AUXILIARES ====================

    private static Dialog<String> dialogo(Window dueno, String titulo) {
        Dialog<String> d = new Dialog<>();
        if (dueno != null) {
            d.initOwner(dueno);
        }
        d.setTitle(titulo);
        d.setHeaderText(null);
        d.getDialogPane().setPrefWidth(520);
        return d;
    }

    /** Que los botones de abajo muestren su texto completo («Exportar», no «Exp...»). */
    private static void botonesCompletos(Dialog<?> d) {
        for (ButtonType t : d.getDialogPane().getButtonTypes()) {
            Node b = d.getDialogPane().lookupButton(t);
            if (b instanceof javafx.scene.control.Button boton) {
                boton.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
            }
        }
    }

    private static Label titulo(String texto) {
        Label l = new Label(texto);
        l.setStyle("-fx-font-size: 17px; -fx-font-weight: bold;");
        return l;
    }

    private static Label texto(String texto) {
        Label l = new Label(texto);
        l.setWrapText(true);
        l.setMaxWidth(480);
        l.setAlignment(Pos.TOP_LEFT);
        return l;
    }

    private static Label error() {
        Label l = new Label();
        l.setWrapText(true);
        l.setMaxWidth(480);
        l.setStyle("-fx-text-fill: #b91c1c;");
        return l;
    }
}
