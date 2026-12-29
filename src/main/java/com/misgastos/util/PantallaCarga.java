package com.misgastos.util;

import java.util.ArrayList;
import java.util.List;
import javafx.animation.AnimationTimer;
import javafx.animation.FadeTransition;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.PauseTransition;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.effect.DropShadow;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Arc;
import javafx.scene.shape.ArcType;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Rectangle;
import javafx.scene.shape.SVGPath;
import javafx.scene.shape.StrokeLineCap;
import javafx.scene.shape.StrokeLineJoin;
import javafx.scene.transform.Rotate;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import javafx.util.Duration;

/**
 * Pantalla de carga del arranque (DEC-084, solo aspecto): logo, barra delgada y tres pasos.
 *
 * <p>La barra y los pasos siguen el progreso real de Spring ({@link #etapa}). Cuando el programa está
 * listo ({@link #cerrar}) la barra llega al 100 %, los tres pasos quedan en verde y la ventana se desvanece.
 *
 * <p>Todo corre en el hilo de JavaFX, salvo {@link #etapa}, que llega desde el hilo de Spring.
 */
public final class PantallaCarga {

    /** Etapas de {@code MisGastosApplication} en que empieza cada paso después del primero. */
    public static final double META_DATOS = 0.80;
    public static final double META_SESION = 0.92;

    private static final String[] PASOS = { "Preparar", "Abrir tus datos", "Iniciar sesión" };

    private static final double ANCHO_BARRA = 340;
    private static final double ALTO_BARRA = 6;
    private static final double LADO_ICONO = 22;

    private static final double MS_FINAL = 220;
    private static final double MS_LISTO = 350;
    private static final double MS_SALIDA = 200;

    private static final Color FONDO_BARRA = Color.web("#e5e7eb");
    private static final Color MORADO = Color.web("#4f46e5");
    private static final Color VERDE = Color.web("#15803d");
    private static final Color PENDIENTE = Color.web("#94a3b8");

    // Lo escribe el hilo de Spring y lo lee el de JavaFX
    private static volatile double meta = 0.15;
    private static volatile String mensaje = "Preparando el programa...";
    private static volatile long inicioEtapa = System.nanoTime();

    /**
     * Dentro de una etapa larga (la base de datos y los módulos) la barra no se detiene: sigue
     * avanzando despacio hasta HOLGURA por encima del techo, sin llegar a la etapa siguiente.
     */
    private static final double HOLGURA = 0.10;
    private static final double TECHO_MAXIMO = 0.97;
    /** Si la animación final no termina (algo raro), se cierra igual y se abre el programa. */
    private static final double MS_SEGURIDAD = 4000;

    private static PantallaCarga actual;

    private final Stage ventana;
    private final StackPane contenido;
    private final Rectangle relleno;
    private final Label lblEstado;
    private final Label lblPorcentaje;
    private final List<Paso> pasos = new ArrayList<>();
    private final Timeline giro;
    private final AnimationTimer reloj;

    private long ultimoCuadro;
    private double progreso;
    private double progresoAlTerminar;
    /** Instante en que empezó el tramo final; 0 mientras el programa sigue cargando. */
    private long inicioFinal;
    private boolean terminar;
    private Runnable alTerminar;
    private boolean entregado;

    // ==================== API ====================

    /** Abre la pantalla de carga. Se puede llamar desde cualquier hilo. */
    public static void mostrar(Image icono) {
        Platform.runLater(() -> {
            if (actual == null) {
                actual = new PantallaCarga(icono);
                actual.abrir();
            }
        });
    }

    /** Una etapa real del arranque sube el techo de la barra y cambia el mensaje. */
    public static void etapa(double nuevaMeta, String nuevoMensaje) {
        meta = nuevaMeta;
        mensaje = nuevoMensaje;
        inicioEtapa = System.nanoTime();
    }

    /**
     * El programa ya está listo: la barra llega al 100 %, los tres pasos quedan en verde y la ventana se desvanece. {@code alTerminar} se ejecuta
     * en el hilo de JavaFX cuando la ventana de carga ya se cerró (o enseguida si no estaba abierta).
     */
    public static void cerrar(Runnable alTerminar) {
        Platform.runLater(() -> {
            if (actual == null) {
                if (alTerminar != null) {
                    alTerminar.run();
                }
                return;
            }
            PantallaCarga p = actual;
            p.alTerminar = alTerminar;
            p.terminar = true;
            PauseTransition seguridad = new PauseTransition(Duration.millis(MS_SEGURIDAD));
            seguridad.setOnFinished(e -> p.finalizar());
            seguridad.play();
        });
    }

    /** Cierra la ventana (una sola vez) y entrega el control a quien esperaba el fin de la carga. */
    private void finalizar() {
        if (entregado) {
            return;
        }
        entregado = true;
        detener();
        ventana.close();
        if (actual == this) {
            actual = null;
        }
        if (alTerminar != null) {
            alTerminar.run();
        }
    }

    /** Cierra sin animación, para cuando el arranque falla. */
    public static void cerrarYa() {
        Platform.runLater(() -> {
            if (actual != null) {
                actual.detener();
                actual.ventana.close();
                actual = null;
            }
        });
    }

    // ==================== CONSTRUCCIÓN ====================

    private PantallaCarga(Image icono) {
        Label titulo = new Label("ExpenseFlow");
        titulo.setStyle("-fx-font-size: 24px; -fx-font-weight: bold; -fx-text-fill: #1a2236;");
        Label lema = new Label("Control de gastos y del negocio");
        lema.setStyle("-fx-font-size: 13px; -fx-text-fill: #64748b;");

        // ----- Barra, mensaje y porcentaje -----
        Rectangle fondoBarra = redondeado(new Rectangle(ANCHO_BARRA, ALTO_BARRA, FONDO_BARRA));
        relleno = redondeado(new Rectangle(ALTO_BARRA, ALTO_BARRA, MORADO));
        Pane barra = new Pane(fondoBarra, relleno);
        barra.setPrefSize(ANCHO_BARRA, ALTO_BARRA);
        barra.setMaxSize(ANCHO_BARRA, ALTO_BARRA);

        String estiloEstado = "-fx-font-size: 13px; -fx-text-fill: #475569;";
        lblEstado = new Label(mensaje);
        lblEstado.setStyle(estiloEstado);
        lblPorcentaje = new Label("0 %");
        lblPorcentaje.setStyle(estiloEstado);
        Region espacio = new Region();
        HBox.setHgrow(espacio, Priority.ALWAYS);
        HBox fila = new HBox(lblEstado, espacio, lblPorcentaje);
        fila.setMaxWidth(ANCHO_BARRA);

        // ----- Pasos -----
        Rotate rotacion = new Rotate(0, LADO_ICONO / 2, LADO_ICONO / 2);
        giro = new Timeline(
                new KeyFrame(Duration.ZERO, new KeyValue(rotacion.angleProperty(), 0)),
                new KeyFrame(Duration.millis(1100), new KeyValue(rotacion.angleProperty(), 360, Interpolator.LINEAR)));
        giro.setCycleCount(Timeline.INDEFINITE);
        HBox filaPasos = new HBox();
        filaPasos.setMaxWidth(ANCHO_BARRA);
        filaPasos.setPadding(new Insets(16, 0, 0, 0));
        filaPasos.setStyle("-fx-border-color: #eef0f6 transparent transparent transparent;");
        for (String nombre : PASOS) {
            Paso paso = new Paso(nombre, rotacion);
            pasos.add(paso);
            filaPasos.getChildren().add(paso.caja);
        }

        VBox tarjeta = new VBox(titulo, lema, barra, fila, filaPasos);
        if (icono != null) {
            ImageView logo = new ImageView(icono);
            logo.setFitWidth(64);
            logo.setFitHeight(64);
            logo.setPreserveRatio(true);
            logo.setSmooth(true);
            tarjeta.getChildren().add(0, logo);
        }
        tarjeta.setAlignment(Pos.CENTER);
        tarjeta.setPadding(new Insets(26, 36, 22, 36));
        tarjeta.setStyle("-fx-background-color: white; -fx-background-radius: 14;"
                + " -fx-border-color: #e5e7eb; -fx-border-radius: 14;");
        tarjeta.setEffect(new DropShadow(20, 0, 4, Color.rgb(15, 23, 42, 0.28)));
        tarjeta.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        VBox.setMargin(titulo, new Insets(6, 0, 0, 0));
        VBox.setMargin(barra, new Insets(22, 0, 8, 0));
        VBox.setMargin(filaPasos, new Insets(18, 0, 0, 0));

        contenido = new StackPane(tarjeta);
        contenido.setPadding(new Insets(28));
        contenido.setStyle("-fx-background-color: transparent;");

        ventana = new Stage(StageStyle.TRANSPARENT);
        if (icono != null) {
            ventana.getIcons().add(icono);
        }
        ventana.setTitle("ExpenseFlow");
        Scene escena = new Scene(contenido);
        escena.setFill(Color.TRANSPARENT);
        ventana.setScene(escena);
        ventana.setAlwaysOnTop(true);

        reloj = new AnimationTimer() {
            @Override
            public void handle(long ahora) {
                cuadro(ahora);
            }
        };
    }

    private static Rectangle redondeado(Rectangle r) {
        r.setArcWidth(ALTO_BARRA);
        r.setArcHeight(ALTO_BARRA);
        return r;
    }

    /** Un paso: círculo gris (pendiente), arco morado que gira (en curso) o ✓ verde (hecho). */
    private static final class Paso {
        private final VBox caja;
        private final Label nombre;
        private final Circle circulo;
        private final Arc arco;
        private final SVGPath check;

        Paso(String texto, Rotate rotacion) {
            double c = LADO_ICONO / 2;
            circulo = new Circle(c, c, c - 2, Color.TRANSPARENT);
            circulo.setStrokeWidth(2);
            arco = new Arc(c, c, c - 2, c - 2, 90, 100);
            arco.setType(ArcType.OPEN);
            arco.setFill(null);
            arco.setStroke(MORADO);
            arco.setStrokeWidth(2);
            arco.setStrokeLineCap(StrokeLineCap.ROUND);
            arco.getTransforms().add(rotacion);
            check = new SVGPath();
            check.setContent("M7,11.5 L10,14.5 L15.5,8");
            check.setFill(null);
            check.setStroke(Color.WHITE);
            check.setStrokeWidth(2);
            check.setStrokeLineCap(StrokeLineCap.ROUND);
            check.setStrokeLineJoin(StrokeLineJoin.ROUND);
            Pane icono = new Pane(circulo, arco, check);
            icono.setMinSize(LADO_ICONO, LADO_ICONO);
            icono.setPrefSize(LADO_ICONO, LADO_ICONO);
            icono.setMaxSize(LADO_ICONO, LADO_ICONO);
            nombre = new Label(texto);
            caja = new VBox(5, icono, nombre);
            caja.setAlignment(Pos.CENTER);
            caja.setPrefWidth(ANCHO_BARRA / PASOS.length);
            HBox.setHgrow(caja, Priority.ALWAYS);
        }

        void pintar(boolean hecho, boolean enCurso) {
            circulo.setFill(hecho ? VERDE : Color.TRANSPARENT);
            circulo.setStroke(hecho ? VERDE : enCurso ? FONDO_BARRA : PENDIENTE);
            arco.setVisible(enCurso);
            check.setVisible(hecho);
            nombre.setStyle("-fx-font-size: 12px; -fx-text-fill: " + (hecho || enCurso ? "#1a2236;" : "#64748b;"));
        }
    }

    private void abrir() {
        pintarPasos(pasoDe(meta));
        pintarProgreso();
        ventana.centerOnScreen();
        ventana.show();
        giro.play();
        reloj.start();
    }

    private void detener() {
        reloj.stop();
        giro.stop();
    }

    // ==================== CUADRO A CUADRO ====================

    private void cuadro(long ahora) {
        double dt = ultimoCuadro == 0 ? 0 : (ahora - ultimoCuadro) / 1e6;
        ultimoCuadro = ahora;
        if (!terminar) {
            avanzarProgreso(dt);
            return;
        }
        if (inicioFinal == 0) {
            inicioFinal = ahora;
            progresoAlTerminar = progreso;
        }
        double k = Math.min(1, (ahora - inicioFinal) / 1e6 / MS_FINAL);
        progreso = progresoAlTerminar + (1 - progresoAlTerminar) * k;
        pintarProgreso();
        if (k >= 1) {
            completar();
        }
    }

    /** Acerca la barra al techo de la etapa actual, medido por tiempo para no depender de los cuadros por segundo. */
    private void avanzarProgreso(double dtMs) {
        double segundosEnEtapa = (System.nanoTime() - inicioEtapa) / 1e9;
        double techo = Math.min(TECHO_MAXIMO, meta + HOLGURA * (1 - Math.exp(-segundosEnEtapa / 4)));
        double factor = 1 - Math.pow(0.90, dtMs / 100);
        progreso = Math.max(progreso, progreso + (techo - progreso) * factor);
        pintarProgreso();
        lblEstado.setText(mensaje);
        pintarPasos(pasoDe(meta));
    }

    private void pintarProgreso() {
        relleno.setWidth(Math.max(ALTO_BARRA, progreso * ANCHO_BARRA));
        lblPorcentaje.setText(Math.round(progreso * 100) + " %");
    }

    /** Paso en curso (0 a 2) según la etapa real del arranque. */
    static int pasoDe(double meta) {
        return meta >= META_SESION ? 2 : meta >= META_DATOS ? 1 : 0;
    }

    /** Los anteriores a {@code enCurso} quedan hechos; con {@code PASOS.length}, todos. */
    private void pintarPasos(int enCurso) {
        for (int i = 0; i < pasos.size(); i++) {
            pasos.get(i).pintar(i < enCurso, i == enCurso);
        }
    }

    /** Todo en verde un instante y la ventana se desvanece. */
    private void completar() {
        detener();
        lblEstado.setText("Listo");
        pintarPasos(PASOS.length);
        FadeTransition salida = new FadeTransition(Duration.millis(MS_SALIDA), contenido);
        salida.setToValue(0);
        salida.setOnFinished(e -> finalizar());
        PauseTransition pausa = new PauseTransition(Duration.millis(MS_LISTO));
        pausa.setOnFinished(e -> salida.play());
        pausa.play();
    }
}
