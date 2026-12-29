package com.misgastos.controller;

import java.util.ArrayList;
import java.util.List;
import javafx.scene.AccessibleRole;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;

/**
 * Barras verticales de Inicio (DEC-081): grupos de una o más barras sobre una misma línea base, con el valor escrito
 * encima. Un valor negativo baja de la línea. Los colores salen de las clases CSS de cada barra.
 */
public class GraficoBarras extends Pane {

    private static final double SEPARACION = 2;
    private static final double ANCHO_MAXIMO = 44;
    private static final double PARTE_DEL_GRUPO = 0.66;

    /** Una barra: clase CSS de su color, valor, texto que lleva encima (null = ninguno) y ayuda con el mouse. */
    public record Barra(String estilo, double valor, String texto, String ayuda) {
    }

    /** Barras que van juntas sobre una etiqueta. */
    public record Grupo(String etiqueta, List<Barra> barras) {
    }

    private record Dibujo(double valor, Region barra, Label texto) {
    }

    private record DibujoGrupo(Label etiqueta, List<Dibujo> barras) {
    }

    private final List<DibujoGrupo> grupos = new ArrayList<>();
    private final Region base = new Region();

    public GraficoBarras() {
        base.getStyleClass().add("barra-base");
        setMinSize(0, 0);
        setAccessibleRole(AccessibleRole.IMAGE_VIEW);
    }

    public void poner(List<Grupo> datos, String descripcion) {
        grupos.clear();
        getChildren().clear();
        List<Label> textos = new ArrayList<>();
        for (Grupo g : datos) {
            Label etiqueta = etiqueta(g.etiqueta(), "barra-etiqueta");
            textos.add(etiqueta);
            List<Dibujo> dibujos = new ArrayList<>();
            for (Barra b : g.barras()) {
                Region r = new Region();
                r.getStyleClass().addAll("barra", b.estilo());
                if (b.valor() < 0) {
                    r.getStyleClass().add("barra-hacia-abajo");
                }
                Tooltip.install(r, new Tooltip(b.ayuda()));
                getChildren().add(r);
                Label texto = null;
                if (b.texto() != null) {
                    texto = etiqueta(b.texto(), "barra-valor");
                    textos.add(texto);
                }
                dibujos.add(new Dibujo(b.valor(), r, texto));
            }
            grupos.add(new DibujoGrupo(etiqueta, dibujos));
        }
        getChildren().add(base);
        getChildren().addAll(textos);
        setAccessibleText(descripcion);
        requestLayout();
    }

    private static Label etiqueta(String texto, String estilo) {
        Label l = new Label(texto);
        l.getStyleClass().add(estilo);
        l.setMouseTransparent(true);
        return l;
    }

    @Override
    protected void layoutChildren() {
        if (grupos.isEmpty()) {
            return;
        }
        double altoEtiqueta = 0;
        double altoTexto = 0;
        double max = 0;
        double min = 0;
        for (DibujoGrupo g : grupos) {
            altoEtiqueta = Math.max(altoEtiqueta, g.etiqueta().prefHeight(-1));
            for (Dibujo d : g.barras()) {
                max = Math.max(max, d.valor());
                min = Math.min(min, d.valor());
                if (d.texto() != null) {
                    altoTexto = Math.max(altoTexto, d.texto().prefHeight(-1));
                }
            }
        }
        double abajo = min < 0 ? altoTexto : 0;
        double alto = Math.max(0, getHeight() - altoEtiqueta - altoTexto - abajo - 3);
        double escala = max - min <= 0 ? 0 : alto / (max - min);
        double cero = Math.round(altoTexto + (max - min <= 0 ? alto : max * escala));
        double anchoGrupo = getWidth() / grupos.size();
        for (int i = 0; i < grupos.size(); i++) {
            DibujoGrupo g = grupos.get(i);
            double centro = anchoGrupo * (i + 0.5);
            int n = Math.max(1, g.barras().size());
            double ancho = Math.min(ANCHO_MAXIMO, (anchoGrupo * PARTE_DEL_GRUPO - SEPARACION * (n - 1)) / n);
            double x = centro - (ancho * n + SEPARACION * (n - 1)) / 2;
            for (Dibujo d : g.barras()) {
                double largo = d.valor() == 0 ? 0 : Math.max(2, Math.abs(d.valor()) * escala);
                double y = d.valor() < 0 ? cero : cero - largo;
                d.barra().resizeRelocate(x, y, Math.max(0, ancho), largo);
                if (d.texto() != null) {
                    // Con varias barras el texto termina donde termina la suya, para no tapar la siguiente
                    double centroTexto = n == 1 ? x + ancho / 2 : x + ancho - d.texto().prefWidth(-1) / 2;
                    centrar(d.texto(), centroTexto, d.valor() < 0 ? y + largo : y - altoTexto);
                }
                x += ancho + SEPARACION;
            }
            centrar(g.etiqueta(), centro, getHeight() - altoEtiqueta);
        }
        base.resizeRelocate(0, cero, getWidth(), 1);
    }

    /** Centra el texto en x sin que se salga del gráfico. */
    private void centrar(Label l, double x, double y) {
        double w = l.prefWidth(-1);
        l.resizeRelocate(Math.max(0, Math.min(getWidth() - w, x - w / 2)), y, w, l.prefHeight(-1));
    }
}
