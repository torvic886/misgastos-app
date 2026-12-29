package com.misgastos.util;

import javafx.animation.PauseTransition;
import javafx.beans.value.ChangeListener;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.Popup;
import javafx.stage.Stage;
import javafx.stage.Window;
import javafx.util.Duration;

/**
 * Aviso de que algo salió bien: sale abajo a la derecha de la ventana principal, no interrumpe y se va
 * solo (DEC-077). Los errores, las advertencias y las confirmaciones siguen en {@link Avisos}.
 * Hay uno a la vez: el nuevo reemplaza al anterior. Se llama desde el hilo de JavaFX.
 */
public final class Toast {

    static final Duration CORTO = Duration.seconds(4);
    static final Duration LARGO = Duration.seconds(8);
    /** Desde este largo el detalle necesita más tiempo para leerse. */
    private static final int TEXTO_LARGO = 50;
    private static final double MARGEN = 24;

    private static Toast actual;

    private final Popup popup = new Popup();
    private final PauseTransition reloj;
    private final boolean conAccion;
    private Stage ventana;
    /** También sigue el tamaño del propio aviso, que cambia al aplicarle los estilos. */
    private final ChangeListener<Number> mover = (o, a, b) -> ubicar();

    private Toast(String estilo, String icono, String titulo, String detalle, Duration duracion,
                  String textoAccion, Runnable accion) {
        conAccion = accion != null;
        reloj = duracion == null ? null : new PauseTransition(duracion);

        Label simbolo = new Label(icono);
        simbolo.getStyleClass().add("toast-icono");
        Label lblTitulo = new Label(titulo);
        lblTitulo.getStyleClass().add("toast-titulo");
        VBox textos = new VBox(2, lblTitulo);
        if (detalle != null && !detalle.isBlank()) {
            Label lblDetalle = new Label(detalle);
            lblDetalle.setWrapText(true);
            lblDetalle.getStyleClass().add("toast-detalle");
            textos.getChildren().add(lblDetalle);
        }
        HBox.setHgrow(textos, Priority.ALWAYS);

        HBox caja = new HBox(12, simbolo, textos);
        if (conAccion) {
            caja.getChildren().add(boton(textoAccion, "toast-accion", accion));
        }
        Button cerrar = boton("✕", "toast-cerrar", null);
        cerrar.setAccessibleText("Cerrar aviso");
        caja.getChildren().add(cerrar);
        caja.setAlignment(Pos.CENTER_LEFT);
        caja.getStyleClass().addAll("toast", estilo);

        // El toast no debe quitarle a la ventana ni el foco ni la tecla Escape
        popup.setAutoFix(false);
        popup.setHideOnEscape(false);
        popup.getContent().add(caja);
        popup.getScene().getRoot().setStyle("-fx-background-color: transparent;"); // sin esquinas grises

        if (reloj != null) {
            reloj.setOnFinished(e -> popup.hide());
            caja.setOnMouseEntered(e -> reloj.pause());
            caja.setOnMouseExited(e -> reloj.play());
        }
    }

    public static void exito(String titulo, String detalle) {
        boolean largo = detalle != null && detalle.length() > TEXTO_LARGO;
        mostrar(new Toast("toast-exito", "✓", titulo, detalle, largo ? LARGO : CORTO, null, null));
    }

    /** Éxito que se puede revertir: dura más y trae un botón con la acción. */
    public static void conAccion(String titulo, String detalle, String textoAccion, Runnable accion) {
        mostrar(new Toast("toast-exito", "✓", titulo, detalle, LARGO, textoAccion, accion));
    }

    /** Salió bien, pero hay algo que saber: se queda hasta que se cierre. */
    public static void fijo(String titulo, String detalle) {
        mostrar(new Toast("toast-atencion", "!", titulo, detalle, null, null, null));
    }

    /** Al pasar a otra pantalla se quita el que trae acción: lo que actualiza ya no está a la vista. */
    public static void alCambiarPantalla() {
        if (actual != null && actual.conAccion) {
            actual.popup.hide();
        }
    }

    private Button boton(String texto, String estilo, Runnable accion) {
        Button b = new Button(texto);
        b.getStyleClass().setAll("button", estilo);
        // Sin foco: así Enter o Espacio en el formulario nunca pulsan un botón del toast
        b.setFocusTraversable(false);
        b.setMinWidth(Button.USE_PREF_SIZE);
        b.setOnAction(e -> {
            popup.hide();
            if (accion != null) {
                accion.run();
            }
        });
        return b;
    }

    private static void mostrar(Toast nuevo) {
        if (actual != null) {
            actual.popup.hide();
        }
        Stage ventana = ventanaPrincipal();
        if (ventana == null) {
            return;
        }
        actual = nuevo;
        nuevo.abrir(ventana);
    }

    private void abrir(Stage destino) {
        ventana = destino;
        ventana.xProperty().addListener(mover);
        ventana.yProperty().addListener(mover);
        ventana.widthProperty().addListener(mover);
        ventana.heightProperty().addListener(mover);
        popup.widthProperty().addListener(mover);
        popup.heightProperty().addListener(mover);
        popup.setOnHidden(e -> alCerrar());
        popup.show(ventana);
        // Después de mostrarlo: al abrir, JavaFX le copia las hojas de estilo de la ventana
        EstilosVentanas.aplicar(popup.getScene(), Toast.class.getResource("/css/styles.css").toExternalForm());
        popup.getScene().getRoot().applyCss();
        popup.sizeToScene();
        ubicar();
        if (reloj != null) {
            reloj.play();
        }
    }

    private void alCerrar() {
        if (reloj != null) {
            reloj.stop();
        }
        ventana.xProperty().removeListener(mover);
        ventana.yProperty().removeListener(mover);
        ventana.widthProperty().removeListener(mover);
        ventana.heightProperty().removeListener(mover);
        popup.widthProperty().removeListener(mover);
        popup.heightProperty().removeListener(mover);
        if (actual == this) {
            actual = null;
        }
    }

    private void ubicar() {
        var escena = ventana.getScene();
        popup.setX(ventana.getX() + escena.getX() + escena.getWidth() - popup.getWidth() - MARGEN);
        popup.setY(ventana.getY() + escena.getY() + escena.getHeight() - popup.getHeight() - MARGEN);
    }

    private static Stage ventanaPrincipal() {
        for (Window w : Window.getWindows()) {
            if (w instanceof Stage s && s.isShowing() && s.getOwner() == null) {
                return s;
            }
        }
        return null;
    }
}
