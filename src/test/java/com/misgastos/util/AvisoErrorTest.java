package com.misgastos.util;

import static org.assertj.core.api.Assertions.assertThat;

import com.misgastos.diagnostico.CodigoError;
import java.sql.SQLException;
import org.junit.jupiter.api.Test;

/** DEC-076: los avisos dan un código y nunca el detalle técnico. No muestra ventanas. */
class AvisoErrorTest {

    private static final String DETALLE = "no such column: 'maquina_id'";

    @Test
    void elAvisoDaElCodigoSinElDetalleTecnico() {
        Exception e = new RuntimeException("envuelto", new SQLException(DETALLE));
        String texto = CodigoError.conCodigo(e, "No se pudo abrir «Papelera».");
        assertThat(texto).startsWith("No se pudo abrir «Papelera».").contains(CodigoError.codigo(e))
                .doesNotContain("maquina_id", "envuelto", "Exception");
    }

    @Test
    void alArrancarConservaElMensajePropioYCambiaElDetallePorElCodigo() {
        var conCausa = new IllegalStateException("No se pudo leer la versión de la base de datos.",
                new SQLException(DETALLE));
        assertThat(CodigoError.textoArranque(conCausa)).startsWith("No se pudo leer la versión")
                .contains(CodigoError.codigo(conCausa)).doesNotContain("maquina_id");

        var propio = new IllegalStateException("Esta base es de una versión más nueva.");
        assertThat(CodigoError.textoArranque(propio)).isEqualTo("Esta base es de una versión más nueva.");
    }

    @Test
    void soloAvisaLasFallasQuePasanPorElPrograma() {
        assertThat(AvisoError.pasaPorElPrograma(new RuntimeException("nuestra"))).isTrue();
        RuntimeException interna = new RuntimeException("de JavaFX");
        interna.setStackTrace(new StackTraceElement[] {
                new StackTraceElement("javafx.scene.Node", "layout", "Node.java", 1)});
        assertThat(AvisoError.pasaPorElPrograma(interna)).isFalse();
    }
}
