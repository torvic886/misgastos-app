package com.misgastos.service;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.misgastos.model.ClaveLiquidacion;
import com.misgastos.model.Lectura;
import com.misgastos.model.Maquina;
import com.misgastos.model.ParametroLiquidacion;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import org.springframework.test.util.ReflectionTestUtils;

/** Máquinas inventadas para la liquidación mensual, con los valores de diciembre de 2026. */
public final class LiquidacionMensualDatos {

    private static final String[] VALORES = {"12", "1", "189236", "910188", "1339000", "3"};

    private LiquidacionMensualDatos() {
    }

    /**
     * 36 máquinas al cerrar el mes: la 1001 gana 10.000.000, la 1002 pierde 1.000.000, la 1036 se dio de baja al mes
     * siguiente y las demás no tienen lecturas. La 1040 se dio de baja en el mes, pero ganó 2.000.000; la 1041 ya no
     * estaba y la 1042 aún no había llegado.
     */
    public static LiquidacionMensualService servicio(YearMonth mes) {
        UtilidadMensualDatos datos = new UtilidadMensualDatos();
        for (int i = 1; i <= 36; i++) {
            datos.maquina(1000 + i, "Modelo " + i, i != 36).setFechaAlta(mes.atDay(1).minusYears(1));
        }
        List<Maquina> todas = new ArrayList<>(datos.maquinas.listarActivas());
        datos.maquinas.listarBajas().get(0).setFechaBaja(mes.plusMonths(1).atDay(1));
        conUtilidad(datos, todas.get(0), mes, 10_000_000);
        conUtilidad(datos, todas.get(1), mes, -1_000_000);
        conUtilidad(datos, baja(datos, 1040, mes.atDay(20)), mes, 2_000_000);
        baja(datos, 1041, mes.atDay(1).minusDays(1));
        datos.maquina(1042, "Máquina que llega después", true).setFechaAlta(mes.plusMonths(1).atDay(1));

        LiquidacionMensualService servicio = new LiquidacionMensualService();
        ReflectionTestUtils.setField(servicio, "lecturaService", datos.lecturas);
        ReflectionTestUtils.setField(servicio, "maquinaService", datos.maquinas);
        ReflectionTestUtils.setField(servicio, "parametros", parametros(mes));
        return servicio;
    }

    private static ParametroLiquidacionService parametros(YearMonth mes) {
        List<ParametroLiquidacion> lista = new ArrayList<>();
        for (ClaveLiquidacion clave : ClaveLiquidacion.values()) {
            ParametroLiquidacion p = new ParametroLiquidacion();
            p.setClave(clave);
            p.setValor(new BigDecimal(VALORES[clave.ordinal()]));
            p.setDesde(mes.atDay(1));
            lista.add(p);
        }
        ParametroLiquidacionService parametros = mock(ParametroLiquidacionService.class);
        when(parametros.vigentes(any())).thenAnswer(i -> ParametroLiquidacionService.vigentes(lista, i.getArgument(0)));
        return parametros;
    }

    private static Maquina baja(UtilidadMensualDatos datos, long codigo, LocalDate fecha) {
        Maquina m = datos.maquina(codigo, "Máquina de baja", false);
        m.setFechaAlta(fecha.minusYears(1));
        m.setFechaBaja(fecha);
        return m;
    }

    private static void conUtilidad(UtilidadMensualDatos datos, Maquina m, YearMonth mes, long utilidad) {
        datos.lectura(m, mes.atDay(1).minusDays(1), Lectura.INICIAL, 0);
        datos.lectura(m, mes.atDay(15), Lectura.NORMAL, utilidad);
    }
}
