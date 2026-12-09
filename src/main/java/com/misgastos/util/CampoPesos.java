package com.misgastos.util;

import javafx.scene.control.TextField;
import javafx.scene.control.TextFormatter;

/**
 * Formato de pesos mientras se escribe: "100000" se ve "100.000". Solo deja dígitos y conserva la
 * posición del cursor. Quien lee el campo debe quitar los puntos (por ejemplo con replaceAll("[^0-9]", "")).
 */
public final class CampoPesos {

    private static final int MAX_DIGITOS = 12;

    private CampoPesos() {
    }

    public static void aplicar(TextField campo) {
        // TextFormatter recibe el texto y el cursor ya con la tecla aplicada, así el cursor queda bien
        campo.setTextFormatter(new TextFormatter<String>(CampoPesos::filtrar));
    }

    /** Reemplaza todo el texto por su versión con puntos y deja el cursor tras el mismo dígito. */
    static TextFormatter.Change filtrar(TextFormatter.Change cambio) {
        if (!cambio.isContentChange()) {
            return cambio;
        }
        quitarDigitoJuntoAlPunto(cambio);
        String nuevo = cambio.getControlNewText();
        String digitos = nuevo.replaceAll("[^0-9]", "");
        if (digitos.length() > MAX_DIGITOS) {
            return null; // no deja escribir más
        }
        int digitosAntes = nuevo.substring(0, Math.min(cambio.getCaretPosition(), nuevo.length()))
                .replaceAll("[^0-9]", "").length();
        String formateado = formatear(digitos);
        // Ceros a la izquierda eliminados: el cursor no puede pasar de los dígitos que quedan
        digitosAntes = Math.min(digitosAntes, formateado.replace(".", "").length());
        int posicion = posicionTrasDigitos(formateado, digitosAntes);
        cambio.setRange(0, cambio.getControlText().length());
        cambio.setText(formateado);
        cambio.selectRange(posicion, posicion);
        return cambio;
    }

    /**
     * Borrar solo un punto no cambiaría nada (vuelve a aparecer): con Retroceso se borra también el dígito
     * de la izquierda y con Suprimir el de la derecha.
     */
    private static void quitarDigitoJuntoAlPunto(TextFormatter.Change cambio) {
        if (!cambio.isDeleted() || cambio.isAdded()) {
            return;
        }
        String texto = cambio.getControlText();
        int inicio = cambio.getRangeStart();
        int fin = cambio.getRangeEnd();
        if (texto.substring(inicio, fin).replaceAll("[^0-9]", "").length() > 0) {
            return;
        }
        boolean retroceso = cambio.getControlCaretPosition() == fin;
        if (retroceso && inicio > 0) {
            cambio.setRange(inicio - 1, fin);
        } else if (!retroceso && fin < texto.length()) {
            cambio.setRange(inicio, fin + 1);
        }
    }

    /** "1966494" → "1.966.494"; sin ceros a la izquierda; "" queda "". */
    public static String formatear(String digitos) {
        String limpio = digitos == null ? "" : digitos.replaceAll("[^0-9]", "").replaceFirst("^0+(?=[0-9])", "");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < limpio.length(); i++) {
            if (i > 0 && (limpio.length() - i) % 3 == 0) {
                sb.append('.');
            }
            sb.append(limpio.charAt(i));
        }
        return sb.toString();
    }

    static int posicionTrasDigitos(String texto, int digitos) {
        if (digitos <= 0) {
            return 0;
        }
        int vistos = 0;
        for (int i = 0; i < texto.length(); i++) {
            if (Character.isDigit(texto.charAt(i)) && ++vistos == digitos) {
                return i + 1;
            }
        }
        return texto.length();
    }
}
