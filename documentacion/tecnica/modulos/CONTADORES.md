# Contadores

## Alcance y navegación

Gestionar máquinas, lecturas y billeteros. Importar Excel y calcular utilidad, acumulados y promedios.

**Entradas UI y FXML.** contadores, gestion-maquinas, modal-maquina, gestion-billeteros, modal-billetero, reportes-billeteros; respaldo incluye importación/exportación. [contadores](../../../src/main/resources/fxml/contadores.fxml) · [gestion-maquinas](../../../src/main/resources/fxml/gestion-maquinas.fxml) · [modal-maquina](../../../src/main/resources/fxml/modal-maquina.fxml) · [gestion-billeteros](../../../src/main/resources/fxml/gestion-billeteros.fxml) · [modal-billetero](../../../src/main/resources/fxml/modal-billetero.fxml) · [reportes-billeteros](../../../src/main/resources/fxml/reportes-billeteros.fxml) · [respaldo](../../../src/main/resources/fxml/respaldo.fxml)

**Billeteros.** La pantalla abre en el mes actual; `modal-billetero` ya no es una ventana, sino el panel inferior de la misma pantalla ([DEC-088](../10_DECISIONES.md)).

**Controladores.** [ContadoresController](../../../src/main/java/com/misgastos/controller/ContadoresController.java), [GestionMaquinasController](../../../src/main/java/com/misgastos/controller/GestionMaquinasController.java), [ModalMaquinaController](../../../src/main/java/com/misgastos/controller/ModalMaquinaController.java), [GestionBilleterosController](../../../src/main/java/com/misgastos/controller/GestionBilleterosController.java), [ModalBilleteroController](../../../src/main/java/com/misgastos/controller/ModalBilleteroController.java), [ReportesBilleterosController](../../../src/main/java/com/misgastos/controller/ReportesBilleterosController.java), [RespaldoController](../../../src/main/java/com/misgastos/controller/RespaldoController.java).

**Parámetros de la liquidación ([DEC-114](../10_DECISIONES.md)).** Tercera pestaña de Máquinas, [ParametrosLiquidacionController](../../../src/main/java/com/misgastos/controller/ParametrosLiquidacionController.java): seis valores con vigencia por mes e historial. Solo los cambia un administrador.

**Servicios y componentes.** [MaquinaService](../../../src/main/java/com/misgastos/service/MaquinaService.java), [MaquinaImportService](../../../src/main/java/com/misgastos/service/MaquinaImportService.java), [MaquinaExportService](../../../src/main/java/com/misgastos/service/MaquinaExportService.java), [LecturaService](../../../src/main/java/com/misgastos/service/LecturaService.java), [LecturasBorradoService](../../../src/main/java/com/misgastos/service/LecturasBorradoService.java), [ContadoresImportService](../../../src/main/java/com/misgastos/service/ContadoresImportService.java), [ContadoresExportService](../../../src/main/java/com/misgastos/service/ContadoresExportService.java), [ContadoresInformeService](../../../src/main/java/com/misgastos/service/ContadoresInformeService.java), [PromedioService](../../../src/main/java/com/misgastos/service/PromedioService.java), [BilleteroService](../../../src/main/java/com/misgastos/service/BilleteroService.java), [BilleterosImportService](../../../src/main/java/com/misgastos/service/BilleterosImportService.java), [ReporteBilleteroService](../../../src/main/java/com/misgastos/service/ReporteBilleteroService.java).

**Repositorios.** [MaquinaRepository](../../../src/main/java/com/misgastos/repository/MaquinaRepository.java), [LecturaRepository](../../../src/main/java/com/misgastos/repository/LecturaRepository.java), [BilleteroRepository](../../../src/main/java/com/misgastos/repository/BilleteroRepository.java). El acceso directo y los recorridos por servicio figuran en el [mapa FXML](../03_INDICE_CLASES.md#fxml--controlador--servicio--datos).

**Inteligencia de negocios (DEC-058).** «Editar máquina» guarda la ficha (marca, modelo, fabricante, fecha y valor de compra) y el botón «Fuera de servicio» de Gestión de Máquinas abre [DialogoFueraServicio](../../../src/main/java/com/misgastos/controller/DialogoFueraServicio.java) → [FueraServicioService](../../../src/main/java/com/misgastos/service/FueraServicioService.java) (`maquina_fuera_servicio`, V25). Lo usan el reparto y la rentabilidad de [Reportes](REPORTES.md) (REP-011). «Exportar Excel» e «Importar Excel» llevan la ficha; importar actualiza la ficha de las máquinas que ya existen sin borrar datos con celdas vacías.

**Entidades y tablas.** [Maquina](../../../src/main/java/com/misgastos/model/Maquina.java) → `maquinas`, [Lectura](../../../src/main/java/com/misgastos/model/Lectura.java) → `lecturas`, [Billetero](../../../src/main/java/com/misgastos/model/Billetero.java) → `billeteros`. [Esquema y relaciones](../04_BASE_DATOS.md).

## Reglas, fórmulas y dependencias

CON-001–007, REP-003–004 en el [catálogo implementado](../06_REGLAS_NEGOCIO.md). Total normal=den actual×(ΔIN−ΔOUT−ΔPREM). Bill=Σ(den×ΔIN); premios=Σ(den×(ΔOUT+ΔPREM)). Billetero registrado usa bill−premios, promedio diario divide por día del mes.

Dependencias principales: Reportes, Gastos, Seguridad. [Matriz de impacto](../07_DEPENDENCIAS_MODULOS.md).

## Pruebas y hallazgos

LecturaServiceUtilidadTest cubre utilidad normal y negativa. [LecturaServiceEquivalenciaTest](../../../src/test/java/com/misgastos/service/LecturaServiceEquivalenciaTest.java) comprueba que leer todas las máquinas con una consulta da las mismas filas, totales y utilidades que máquina por máquina (DEC-038). [Inventario de pruebas](../08_PRUEBAS.md).

Faltan ciclo cierre/copia, anulación, reinicio, importación parcial y precedencia de acumulados. [Deuda](../09_DEUDA_TECNICA.md) · [Decisiones pendientes](../10_DECISIONES.md).

DT-021 corregido el 2026-12-11 ([DEC-039](../10_DECISIONES.md)): el diálogo «Editar lectura» guarda con `LecturaService.editarConDenominacion` en una sola transacción ([LecturaServiceTransaccionTest](../../../src/test/java/com/misgastos/service/LecturaServiceTransaccionTest.java)). DT-010 amplía la evidencia de historiales completos y última lectura por máquina. Medir y conservar la lectura base anterior al rango. DT-017/018 cubren límites y dependencia de Excel; DT-023 se aplica a precisión de billeteros. [Registro consolidado](../09_DEUDA_TECNICA.md).

## Ruta para cambios frecuentes

LecturaService.registrar (57), anular (204), calcular (272). ContadoresImportService.fechaPeriodo (70) y aplicar (244). Usa promedio_mensual vía JDBC. Usa los enlaces anteriores para abrir el archivo y confirmar el método antes de cambiar la regla.
