package com.misgastos.util;

import javafx.animation.AnimationTimer;
import javafx.animation.FadeTransition;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.ParallelTransition;
import javafx.animation.PauseTransition;
import javafx.animation.RotateTransition;
import javafx.animation.ScaleTransition;
import javafx.animation.Timeline;
import javafx.animation.TranslateTransition;
import javafx.application.Platform;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.geometry.Point2D;
import javafx.geometry.Pos;
import javafx.scene.Group;
import javafx.scene.Node;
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
import javafx.scene.shape.StrokeType;
import javafx.scene.transform.Rotate;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import javafx.util.Duration;

/**
 * Pantalla de carga del arranque (DEC-023, solo aspecto).
 *
 * <p>La barra sigue el progreso real de Spring ({@link #etapa}). Un cursor dibujado entra,
 * agarra el borde de la barra y la va jalando mientras avanza. Cuando el programa está listo
 * ({@link #cerrar}) da el último jalón al 100 %, suelta, hace clic en el anillo, aparece el ✓
 * y la ventana se encoge y desaparece.
 *
 * <p>Todo corre en el hilo de JavaFX, salvo {@link #etapa}, que llega desde el hilo de Spring.
 */
public final class PantallaCarga {

    private enum Fase { ENTRANDO, ARRASTRANDO, JALON, YENDO_AL_ANILLO, TERMINADA }

    private static final double ANCHO_BARRA = 300;
    private static final double ALTO_BARRA = 20;
    private static final double ANCHO_MINIMO_RELLENO = 14;
    private static final double RADIO_ANILLO = 44;
    private static final double LADO_ANILLO = RADIO_ANILLO * 2 + 12;

    private static final double MS_ENTRADA = 550;
    private static final double MS_JALON = 220;
    private static final double MS_AL_ANILLO = 280;

    private static final Color FONDO_TARJETA = Color.web("#1a2236");
    private static final Color FONDO_BARRA = Color.web("#dfe6e9");
    private static final Color RELLENO = Color.web("#818cf8");
    private static final Color CIAN = Color.web("#22d3ee");
    private static final Color VERDE = Color.web("#2ed573");
    private static final Color ARO = Color.web("#e2e8f0");
    private static final Color CURSOR = Color.WHITE;
    private static final Color CONTORNO_CURSOR = Color.web("#0f172a");

    /** Curva con rebote al final, como el cubic-bezier(0.175, 0.885, 0.32, 1.275) del diseño original. */
    private static final Interpolator REBOTE = new Interpolator() {
        @Override
        protected double curve(double t) {
            double s = 1.70158;
            double u = t - 1;
            return u * u * ((s + 1) * u + s) + 1;
        }
    };

    // Lo escribe el hilo de Spring y lo lee el de JavaFX
    private static volatile double meta = 0.15;
    private static volatile String mensaje = "Iniciando...";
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
    private final Pane capaCursor;
    private final Rectangle relleno;
    private final Label lblEstado;
    private final Label lblPorcentaje;
    private final Label lblCargando;
    private final Label lblCompleto;
    private final Group cursor;
    private final SVGPath flecha;
    private final SVGPath flechaDoble;
    private final Circle aro;
    private final Arc arco;
    private final SVGPath check;
    private final ImageView logo;
    private final Timeline giro;
    private final AnimationTimer reloj;

    private Fase fase = Fase.ENTRANDO;
    private long inicioFase;
    private long ultimoCuadro;
    private double progreso;
    private double progresoAntesDelJalon;
    private double desdeX;
    private double desdeY;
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
     * El programa ya está listo: último jalón, ✓ y cierre animado. {@code alTerminar} se ejecuta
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
        // ----- Anillo con el logo en el centro -----
        double c = LADO_ANILLO / 2;
        aro = new Circle(c, c, RADIO_ANILLO, Color.TRANSPARENT);
        aro.setStroke(ARO);
        aro.setStrokeWidth(5);

        arco = new Arc(c, c, RADIO_ANILLO, RADIO_ANILLO, 90, 90);
        arco.setType(ArcType.OPEN);
        arco.setFill(null);
        arco.setStroke(RELLENO);
        arco.setStrokeWidth(5);
        arco.setStrokeLineCap(StrokeLineCap.ROUND);
        Rotate rotacion = new Rotate(0, c, c);
        arco.getTransforms().add(rotacion);
        giro = new Timeline(
                new KeyFrame(Duration.ZERO, new KeyValue(rotacion.angleProperty(), 0)),
                new KeyFrame(Duration.millis(1100), new KeyValue(rotacion.angleProperty(), 360, Interpolator.LINEAR)));
        giro.setCycleCount(Timeline.INDEFINITE);

        check = new SVGPath();
        check.setContent("M-15,1 L-5,11 L15,-10");
        check.setFill(null);
        check.setStroke(VERDE);
        check.setStrokeWidth(6);
        check.setStrokeLineCap(StrokeLineCap.ROUND);
        check.setStrokeLineJoin(StrokeLineJoin.ROUND);
        check.setLayoutX(c);
        check.setLayoutY(c);
        check.setOpacity(0);
        check.setRotate(180);

        Pane anillo = new Pane(aro, arco);
        if (icono != null) {
            logo = new ImageView(icono);
            logo.setFitWidth(54);
            logo.setFitHeight(54);
            logo.setPreserveRatio(true);
            logo.setSmooth(true);
            logo.relocate(c - 27, c - 27);
            anillo.getChildren().add(logo);
        } else {
            logo = null;
        }
        anillo.getChildren().add(check);
        anillo.setPrefSize(LADO_ANILLO, LADO_ANILLO);
        anillo.setMinSize(LADO_ANILLO, LADO_ANILLO);
        anillo.setMaxSize(LADO_ANILLO, LADO_ANILLO);

        // ----- Textos -----
        Label titulo = new Label("ExpenseFlow");
        titulo.setStyle("-fx-font-size: 28px; -fx-font-weight: bold; -fx-text-fill: white;");

        lblEstado = new Label(mensaje);
        lblEstado.setStyle("-fx-font-size: 13px; -fx-text-fill: #cbd5e1;");

        // ----- Barra -----
        Rectangle fondoBarra = new Rectangle(ANCHO_BARRA, ALTO_BARRA, FONDO_BARRA);
        fondoBarra.setArcWidth(10);
        fondoBarra.setArcHeight(10);
        relleno = new Rectangle(ANCHO_MINIMO_RELLENO, ALTO_BARRA, RELLENO);
        relleno.setArcWidth(10);
        relleno.setArcHeight(10);
        relleno.setStrokeType(StrokeType.INSIDE);
        relleno.setStrokeWidth(3);
        Pane barra = new Pane(fondoBarra, relleno);
        barra.setPrefSize(ANCHO_BARRA, ALTO_BARRA);
        barra.setMaxSize(ANCHO_BARRA, ALTO_BARRA);

        // ----- CARGANDO / COMPLETO y porcentaje -----
        String estiloEstado = "-fx-font-size: 12px; -fx-font-weight: bold; -fx-text-fill: #e2e8f0;";
        lblCargando = new Label("CARGANDO");
        lblCargando.setStyle(estiloEstado);
        lblCompleto = new Label("COMPLETO");
        lblCompleto.setStyle(estiloEstado);
        lblCompleto.setOpacity(0);
        lblCompleto.setTranslateX(24);
        StackPane estado = new StackPane(lblCargando, lblCompleto);
        estado.setAlignment(Pos.CENTER_LEFT);

        lblPorcentaje = new Label("0 %");
        lblPorcentaje.setStyle("-fx-font-size: 13px; -fx-font-weight: bold; -fx-text-fill: #93c5fd;");

        Region espacio = new Region();
        HBox.setHgrow(espacio, Priority.ALWAYS);
        HBox fila = new HBox(estado, espacio, lblPorcentaje);
        fila.setAlignment(Pos.CENTER_LEFT);
        fila.setMaxWidth(ANCHO_BARRA);

        VBox tarjeta = new VBox(10, anillo, titulo, lblEstado, barra, fila);
        tarjeta.setAlignment(Pos.CENTER);
        tarjeta.setPadding(new Insets(26, 40, 26, 40));
        tarjeta.setStyle("-fx-background-color: " + hex(FONDO_TARJETA) + "; -fx-background-radius: 14;"
                + " -fx-border-color: #4f46e5; -fx-border-width: 2; -fx-border-radius: 14;");
        tarjeta.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        VBox.setMargin(barra, new Insets(4, 0, 0, 0));

        // ----- Cursor dibujado -----
        flecha = new SVGPath();
        flecha.setContent("M0,0 L0,18 L4.6,13.8 L7.6,20.6 L10.4,19.4 L7.4,12.8 L13,12.8 Z");
        estiloCursor(flecha);
        flechaDoble = new SVGPath();
        flechaDoble.setContent("M-12,0 L-5,-7 L-5,-2.5 L5,-2.5 L5,-7 L12,0 L5,7 L5,2.5 L-5,2.5 L-5,7 Z");
        estiloCursor(flechaDoble);
        flechaDoble.setVisible(false);
        cursor = new Group(flecha, flechaDoble);
        cursor.setEffect(new DropShadow(8, Color.rgb(0, 0, 0, 0.45)));
        cursor.setManaged(false);
        cursor.setOpacity(0);

        capaCursor = new Pane(cursor);
        capaCursor.setMouseTransparent(true);
        capaCursor.setPickOnBounds(false);

        contenido = new StackPane(tarjeta, capaCursor);
        contenido.setPadding(new Insets(24));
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

    private static void estiloCursor(SVGPath forma) {
        forma.setFill(CURSOR);
        forma.setStroke(CONTORNO_CURSOR);
        forma.setStrokeWidth(1.3);
        forma.setStrokeLineJoin(StrokeLineJoin.ROUND);
    }

    private void abrir() {
        ventana.centerOnScreen();
        ventana.show();
        pintarProgreso();
        giro.play();
        reloj.start();
    }

    private void detener() {
        reloj.stop();
        giro.stop();
    }

    // ==================== CUADRO A CUADRO ====================

    private void cuadro(long ahora) {
        if (inicioFase == 0) {
            // Primer cuadro: el cursor parte de abajo a la derecha, como en el diseño original
            inicioFase = ahora;
            ultimoCuadro = ahora;
            Point2D borde = bordeBarra();
            desdeX = capaCursor.getWidth() * 0.82;
            desdeY = borde.getY() + 70;
            ubicarCursor(desdeX, desdeY);
            aparecer(cursor, 150);
        }
        double dt = (ahora - ultimoCuadro) / 1e6;
        double t = (ahora - inicioFase) / 1e6;
        ultimoCuadro = ahora;

        switch (fase) {
            case ENTRANDO -> {
                avanzarProgreso(dt);
                Point2D borde = bordeBarra();
                double k = suavizar(Math.min(1, t / MS_ENTRADA));
                ubicarCursor(mezclar(desdeX, borde.getX(), k), mezclar(desdeY, borde.getY(), k));
                if (t >= MS_ENTRADA) {
                    agarrar(borde);
                    cambiarFase(Fase.ARRASTRANDO, ahora);
                }
            }
            case ARRASTRANDO -> {
                avanzarProgreso(dt);
                ubicarCursor(bordeBarra());
                if (terminar) {
                    progresoAntesDelJalon = progreso;
                    cambiarFase(Fase.JALON, ahora);
                }
            }
            case JALON -> {
                double k = suavizar(Math.min(1, t / MS_JALON));
                progreso = mezclar(progresoAntesDelJalon, 1.0, k);
                pintarProgreso();
                ubicarCursor(bordeBarra());
                if (t >= MS_JALON) {
                    soltar();
                    desdeX = cursor.getLayoutX();
                    desdeY = cursor.getLayoutY();
                    cambiarFase(Fase.YENDO_AL_ANILLO, ahora);
                }
            }
            case YENDO_AL_ANILLO -> {
                Point2D centro = centroAnillo();
                double k = suavizar(Math.min(1, t / MS_AL_ANILLO));
                ubicarCursor(mezclar(desdeX, centro.getX(), k), mezclar(desdeY, centro.getY(), k));
                if (t >= MS_AL_ANILLO) {
                    clic(centro);
                    completar();
                    cambiarFase(Fase.TERMINADA, ahora);
                    reloj.stop();
                }
            }
            case TERMINADA -> reloj.stop();
        }
    }

    private void cambiarFase(Fase nueva, long ahora) {
        fase = nueva;
        inicioFase = ahora;
    }

    /** Acerca la barra al techo de la etapa actual, medido por tiempo para no depender de los cuadros por segundo. */
    private void avanzarProgreso(double dtMs) {
        double segundosEnEtapa = (System.nanoTime() - inicioEtapa) / 1e9;
        double techo = Math.min(TECHO_MAXIMO, meta + HOLGURA * (1 - Math.exp(-segundosEnEtapa / 4)));
        double factor = 1 - Math.pow(0.90, dtMs / 100);
        progreso = Math.max(progreso, progreso + (techo - progreso) * factor);
        pintarProgreso();
        lblEstado.setText(mensaje);
    }

    private void pintarProgreso() {
        relleno.setWidth(Math.max(ANCHO_MINIMO_RELLENO, progreso * ANCHO_BARRA));
        lblPorcentaje.setText(Math.round(progreso * 100) + " %");
    }

    // ==================== GESTOS DEL CURSOR ====================

    /** Clic en el borde: cambia a la flecha doble y la barra se marca como agarrada. */
    private void agarrar(Point2D borde) {
        clic(borde);
        flecha.setVisible(false);
        flechaDoble.setVisible(true);
        relleno.setStroke(CIAN);
    }

    /** Suelta la barra: vuelve la flecha normal y CARGANDO da paso a COMPLETO. */
    private void soltar() {
        flechaDoble.setVisible(false);
        flecha.setVisible(true);
        relleno.setStroke(null);
        lblEstado.setText("Listo");
        lblPorcentaje.setText("100 %");

        TranslateTransition saleIzq = new TranslateTransition(Duration.millis(250), lblCargando);
        saleIzq.setToX(-24);
        FadeTransition saleFade = new FadeTransition(Duration.millis(250), lblCargando);
        saleFade.setToValue(0);
        TranslateTransition entra = new TranslateTransition(Duration.millis(250), lblCompleto);
        entra.setToX(0);
        FadeTransition entraFade = new FadeTransition(Duration.millis(250), lblCompleto);
        entraFade.setToValue(1);
        new ParallelTransition(saleIzq, saleFade, entra, entraFade).play();
    }

    /** Onda que se expande y el cursor que se achica un instante. */
    private void clic(Point2D punto) {
        Circle onda = new Circle(22, Color.TRANSPARENT);
        onda.setStroke(CIAN);
        onda.setStrokeWidth(2);
        onda.setManaged(false);
        onda.setCenterX(punto.getX());
        onda.setCenterY(punto.getY());
        onda.setScaleX(0);
        onda.setScaleY(0);
        capaCursor.getChildren().add(0, onda);

        ScaleTransition crece = new ScaleTransition(Duration.millis(250), onda);
        crece.setToX(1);
        crece.setToY(1);
        FadeTransition apaga = new FadeTransition(Duration.millis(250), onda);
        apaga.setFromValue(1);
        apaga.setToValue(0);
        ParallelTransition ondaAnim = new ParallelTransition(crece, apaga);
        ondaAnim.setOnFinished(e -> capaCursor.getChildren().remove(onda));
        ondaAnim.play();

        ScaleTransition pulso = new ScaleTransition(Duration.millis(80), cursor);
        pulso.setToX(0.75);
        pulso.setToY(0.75);
        pulso.setAutoReverse(true);
        pulso.setCycleCount(2);
        pulso.play();
    }

    /** El anillo pasa a verde, el logo se va y entra el ✓ girando; luego se cierra la ventana. */
    private void completar() {
        giro.stop();
        arco.setVisible(false);
        aro.setStroke(VERDE);

        // El cursor se aparta y se desvanece para no tapar el ✓
        TranslateTransition aparta = new TranslateTransition(Duration.millis(220), cursor);
        aparta.setByX(26);
        aparta.setByY(22);
        FadeTransition seVa = new FadeTransition(Duration.millis(220), cursor);
        seVa.setDelay(Duration.millis(60));
        seVa.setToValue(0);
        new ParallelTransition(aparta, seVa).play();

        ParallelTransition cambio = new ParallelTransition();
        if (logo != null) {
            ScaleTransition achica = new ScaleTransition(Duration.millis(150), logo);
            achica.setToX(0);
            achica.setToY(0);
            FadeTransition apaga = new FadeTransition(Duration.millis(150), logo);
            apaga.setToValue(0);
            cambio.getChildren().addAll(achica, apaga);
        }
        RotateTransition gira = new RotateTransition(Duration.millis(320), check);
        gira.setFromAngle(180);
        gira.setToAngle(0);
        gira.setInterpolator(REBOTE);
        FadeTransition aparece = new FadeTransition(Duration.millis(200), check);
        aparece.setFromValue(0);
        aparece.setToValue(1);
        check.setScaleX(0.4);
        check.setScaleY(0.4);
        ScaleTransition crece = new ScaleTransition(Duration.millis(320), check);
        crece.setToX(1);
        crece.setToY(1);
        crece.setInterpolator(REBOTE);
        cambio.getChildren().addAll(gira, aparece, crece);

        PauseTransition pausa = new PauseTransition(Duration.millis(100));

        ScaleTransition encoge = new ScaleTransition(Duration.millis(200), contenido);
        encoge.setToX(0);
        encoge.setToY(0);
        encoge.setInterpolator(Interpolator.EASE_IN);
        FadeTransition desvanece = new FadeTransition(Duration.millis(200), contenido);
        desvanece.setToValue(0);
        ParallelTransition salida = new ParallelTransition(encoge, desvanece);
        salida.setOnFinished(e -> finalizar());

        cambio.setOnFinished(e -> pausa.play());
        pausa.setOnFinished(e -> salida.play());
        cambio.play();
    }

    // ==================== GEOMETRÍA ====================

    /** Punto medio del borde derecho del relleno, en coordenadas de la capa del cursor. */
    private Point2D bordeBarra() {
        Bounds b = capaCursor.sceneToLocal(relleno.localToScene(relleno.getBoundsInLocal()));
        return new Point2D(b.getMaxX(), b.getMinY() + b.getHeight() / 2);
    }

    private Point2D centroAnillo() {
        Bounds b = capaCursor.sceneToLocal(aro.localToScene(aro.getBoundsInLocal()));
        return new Point2D(b.getMinX() + b.getWidth() / 2, b.getMinY() + b.getHeight() / 2);
    }

    private void ubicarCursor(Point2D p) {
        ubicarCursor(p.getX(), p.getY());
    }

    private void ubicarCursor(double x, double y) {
        cursor.setLayoutX(x);
        cursor.setLayoutY(y);
    }

    private static void aparecer(Node nodo, double ms) {
        FadeTransition f = new FadeTransition(Duration.millis(ms), nodo);
        f.setToValue(1);
        f.play();
    }

    private static double mezclar(double a, double b, double k) {
        return a + (b - a) * k;
    }

    /** Arranca y frena suave (como el ease del CSS). */
    private static double suavizar(double t) {
        return t < 0.5 ? 2 * t * t : 1 - Math.pow(-2 * t + 2, 2) / 2;
    }

    private static String hex(Color color) {
        return String.format("#%02x%02x%02x",
                (int) Math.round(color.getRed() * 255),
                (int) Math.round(color.getGreen() * 255),
                (int) Math.round(color.getBlue() * 255));
    }
}
