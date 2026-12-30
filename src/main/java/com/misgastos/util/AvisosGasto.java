package com.misgastos.util;

import com.misgastos.diagnostico.CodigoError;
import com.misgastos.model.Gasto;
import com.misgastos.service.GastoService;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import javafx.scene.control.Alert;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * Avisos que no interrumpen al registrar, editar y eliminar gastos (DEC-077). «Deshacer» usa la misma
 * restauración de la Papelera, con su permiso y su registro de cambios.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AvisosGasto {

    private final GastoService gastoService;

    /** @param avisoPresupuesto texto del presupuesto, o null si no hay nada que avisar */
    public void registrado(Gasto gasto, String avisoPresupuesto) {
        if (avisoPresupuesto == null) {
            Toast.exito("Gasto registrado", detalle(gasto));
        } else {
            Toast.fijo("Gasto registrado", sinSimbolo(avisoPresupuesto));
        }
    }

    public void actualizado() {
        Toast.exito("Gasto actualizado", null);
    }

    /** @param recargar vuelve a leer la tabla después de deshacer */
    public void eliminados(List<Gasto> gastos, Runnable recargar) {
        boolean uno = gastos.size() == 1;
        Toast.conAccion(uno ? "Gasto enviado a la papelera" : gastos.size() + " gastos enviados a la papelera",
                uno ? detalle(gastos.get(0)) : null, "Deshacer", () -> deshacer(gastos, gastoService::restaurarGasto, recargar,
                        "Gasto restaurado", "gastos restaurados"));
    }

    /** Desde la Papelera: «Deshacer» los vuelve a eliminar, con la fecha de ese momento. */
    public void restaurados(List<Gasto> gastos, Runnable recargar) {
        boolean uno = gastos.size() == 1;
        Toast.conAccion(uno ? "Gasto restaurado" : gastos.size() + " gastos restaurados",
                uno ? detalle(gastos.get(0)) : null, "Deshacer",
                () -> deshacer(gastos, gastoService::eliminarGasto, recargar,
                        "Gasto devuelto a la papelera", "gastos devueltos a la papelera"));
    }

    private void deshacer(List<Gasto> gastos, Consumer<Long> revertir, Runnable recargar,
                          String uno, String varios) {
        Exception falla = null;
        int revertidos = 0;
        for (Gasto g : gastos) {
            try {
                revertir.accept(g.getId());
                revertidos++;
            } catch (Exception e) {
                log.error("No se pudo deshacer el cambio del gasto id={}", g.getId(), e);
                falla = e;
            }
        }
        if (recargar != null) {
            recargar.run();
        }
        if (falla != null) {
            Avisos.mostrar(Alert.AlertType.ERROR, "No se pudo deshacer",
                    "Se deshicieron " + revertidos + " de " + gastos.size() + ". Los demás quedaron como estaban.\n\n"
                            + CodigoError.texto(falla));
            return;
        }
        exito(gastos, uno, varios);
    }

    public void eliminadosDefinitivamente(List<Gasto> gastos) {
        exito(gastos, "Gasto eliminado definitivamente", "gastos eliminados definitivamente");
    }

    public void papeleraVaciada(int eliminados) {
        Toast.exito("Papelera vaciada", eliminados + " gasto(s) eliminados definitivamente");
    }

    private static void exito(List<Gasto> gastos, String uno, String varios) {
        boolean soloUno = gastos.size() == 1;
        Toast.exito(soloUno ? uno : gastos.size() + " " + varios, soloUno ? detalle(gastos.get(0)) : null);
    }

    static String detalle(Gasto g) {
        NumberFormat pesos = NumberFormat.getCurrencyInstance(new Locale("es", "CO"));
        pesos.setMaximumFractionDigits(0);
        BigDecimal total = g.getValorTotal() == null ? BigDecimal.ZERO : g.getValorTotal();
        return g.getProducto() + " · " + pesos.format(total);
    }

    /** El toast ya trae su símbolo: se quita el emoji con que empieza el aviso de presupuesto. */
    static String sinSimbolo(String aviso) {
        return aviso.replaceFirst("^[^\\p{L}\\p{N}]+", "");
    }
}
