# Nómina

## Alcance y navegación

Calcular horas y recibos, administrar parámetros, generar comprobantes y exportar PDF con historial.

**Entradas UI y FXML.** nomina → horas-quincena, recibos-quincena, horas-cambiadas (solo consulta), modal-parametro-nomina, modal-exportar-recibos; modal-novedad se abre desde turnos. [nomina](../../../src/main/resources/fxml/nomina.fxml) · [horas-quincena](../../../src/main/resources/fxml/horas-quincena.fxml) · [recibos-quincena](../../../src/main/resources/fxml/recibos-quincena.fxml) · [modal-parametro-nomina](../../../src/main/resources/fxml/modal-parametro-nomina.fxml) · [modal-exportar-recibos](../../../src/main/resources/fxml/modal-exportar-recibos.fxml) · [modal-novedad](../../../src/main/resources/fxml/modal-novedad.fxml)

**Controladores.** [NominaController](../../../src/main/java/com/misgastos/controller/NominaController.java), [HorasQuincenaController](../../../src/main/java/com/misgastos/controller/HorasQuincenaController.java), [RecibosQuincenaController](../../../src/main/java/com/misgastos/controller/RecibosQuincenaController.java), [ModalParametroNominaController](../../../src/main/java/com/misgastos/controller/ModalParametroNominaController.java), [ModalExportarRecibosController](../../../src/main/java/com/misgastos/controller/ModalExportarRecibosController.java), [ModalNovedadController](../../../src/main/java/com/misgastos/controller/ModalNovedadController.java).

**Servicios y componentes.** [HorasQuincenaService](../../../src/main/java/com/misgastos/service/HorasQuincenaService.java), [ReciboService](../../../src/main/java/com/misgastos/service/ReciboService.java), [CalculadoraRecibo](../../../src/main/java/com/misgastos/service/CalculadoraRecibo.java), [NovedadesQuincena](../../../src/main/java/com/misgastos/service/NovedadesQuincena.java), [ParametroNominaService](../../../src/main/java/com/misgastos/service/ParametroNominaService.java), [ComprobanteNominaService](../../../src/main/java/com/misgastos/service/ComprobanteNominaService.java), [ReciboExportacionService](../../../src/main/java/com/misgastos/service/ReciboExportacionService.java), [ReciboPdf](../../../src/main/java/com/misgastos/service/diseno/ReciboPdf.java).

**Repositorios.** [ParametroNominaRepository](../../../src/main/java/com/misgastos/repository/ParametroNominaRepository.java), [ComprobanteNominaRepository](../../../src/main/java/com/misgastos/repository/ComprobanteNominaRepository.java), [ExportacionReciboRepository](../../../src/main/java/com/misgastos/repository/ExportacionReciboRepository.java), [EmpleadoRepository](../../../src/main/java/com/misgastos/repository/EmpleadoRepository.java), [ProgramacionRepository](../../../src/main/java/com/misgastos/repository/ProgramacionRepository.java), [DescansoRepository](../../../src/main/java/com/misgastos/repository/DescansoRepository.java), [NovedadRepository](../../../src/main/java/com/misgastos/repository/NovedadRepository.java), [FestivoRepository](../../../src/main/java/com/misgastos/repository/FestivoRepository.java). El acceso directo y los recorridos por servicio figuran en el [mapa FXML](../03_INDICE_CLASES.md#fxml--controlador--servicio--datos).

**Entidades y tablas.** [ParametroNomina](../../../src/main/java/com/misgastos/model/ParametroNomina.java) → `parametro_nomina`, [ComprobanteNomina](../../../src/main/java/com/misgastos/model/ComprobanteNomina.java) → `comprobante_nomina`, [ExportacionRecibo](../../../src/main/java/com/misgastos/model/ExportacionRecibo.java) → `exportacion_recibo`, [Empleado](../../../src/main/java/com/misgastos/model/Empleado.java) → `empleado`, [Programacion](../../../src/main/java/com/misgastos/model/Programacion.java) → `programacion`, [Descanso](../../../src/main/java/com/misgastos/model/Descanso.java) → `descanso`, [Novedad](../../../src/main/java/com/misgastos/model/Novedad.java) → `novedad`, [Festivo](../../../src/main/java/com/misgastos/model/Festivo.java) → `festivo`. [Esquema y relaciones](../04_BASE_DATOS.md).

- **Horas cambiadas (DEC-110):** tarjetas de resumen, flechas, hora distinta en negrita, «Sin registro» y «Falta el motivo»; solo consulta. Pruebas: `HorasCambiadasPantallaTest`, `HorasCambiadasServiceTest`.
- **Recibos (DEC-109):** resumen arriba, neto resaltado, totales bajo su columna, flechas, «Ver recibo» y tres puntos; el comprobante en PDF va en verde. Pruebas: `RecibosQuincenaPantallaTest`, `ReciboPdfTest`.
- **Horas por quincena (DEC-108):** siglas explicadas, totales bajo su columna, flechas de quincena, «Ver días» y tres puntos; los PDF de horas van en verde. Pruebas: `HorasQuincenaPantallaTest`, `HorasDiaServiceTest`.
- **Parámetros (DEC-107):** filtros por estado, detalle con historial, «Poner un valor nuevo» y aviso si faltan el salario mínimo o el auxilio del año. Pruebas: `ParametrosPantallaTest`.
- **Estadísticas (DEC-045):** pestaña de solo lectura con indicadores, tendencia, composición, ranking del neto y recargos por persona; [EstadisticasService](../../../src/main/java/com/misgastos/service/EstadisticasService.java).

## Reglas, fórmulas y dependencias

NOM-001–013 en el [catálogo implementado](../06_REGLAS_NEGOCIO.md). Orden de las filas: «Orden en nómina» del empleado y después nombre (NOM-013, DEC-041). Al elegir una fila, el subtítulo del encabezado muestra su resumen. d=max(0,15−días de novedad únicos); básico=redondear(salario×d/30); neto=devengado−deducciones. Ver detalle de recargos, vigencias y redondeos en el catálogo.

**Tipo de salario (DEC-020, V20).** Cada empleado es «Salario fijo» (valor escrito), «Salario mínimo» o «Mínimo + adicional»; los dos últimos usan el mínimo vigente de cada quincena. Se elige en la ventana del empleado, sección «Datos de nómina». [ReciboService.salarioMensual](../../../src/main/java/com/misgastos/service/ReciboService.java).

Dependencias principales: Turnos, Reportes, Seguridad. [Matriz de impacto](../07_DEPENDENCIAS_MODULOS.md).

## Pruebas y hallazgos

HorasQuincenaServiceTest, HorasExtraReglaTest, HorasPapelReglaTest, NovedadesQuincenaTest, ReciboServiceTest, CalculadoraReciboTest, ParametroNominaServiceTest, ComprobanteNominaServiceTest, ReciboExportacionServiceTest y ReciboPdfTest. [Inventario de pruebas](../08_PRUEBAS.md).

DT-004–006, DEC-001–007: RN/HEN, tope semanal, extras festivas, novedades, vigencia, cambios parciales y reimpresión. [Deuda](../09_DEUDA_TECNICA.md) · [Decisiones pendientes](../10_DECISIONES.md).

DT-008 amplía el hallazgo de logs con el identificador interno y las horas de turno emitidas a INFO. DT-024 afecta posibles referencias a filas de programación y requiere preservar las horas usadas por nómina. DT-004–006 y DEC-001–007 siguen abiertos. [Registro consolidado](../09_DEUDA_TECNICA.md).

## Ruta para cambios frecuentes

HorasQuincenaService.calcular (208) → ReciboService.calcular (47) → CalculadoraRecibo.calcular (72); ReciboExportacionService.prepararRecibos (127). Usa los enlaces anteriores para abrir el archivo y confirmar el método antes de cambiar la regla.

**Horas día por día (DEC-043, NOM-014).** Clic derecho o doble clic en Horas por quincena abre la tarjeta de la persona; «Exportar PDF» elige una o varias personas (una hoja cada una). Las sumas son la fila porque ambas salen de `HorasQuincenaService.detalle`. Al cambiar de quincena la tabla reaparece con un desvanecido y el periodo se resalta. [HorasDiaService](../../../src/main/java/com/misgastos/service/HorasDiaService.java).

**Ver recibo (DEC-044, NOM-015).** Clic derecho o doble clic en Recibos: recibo en pantalla con los conceptos del PDF y el porcentaje de cada recargo; también «Ver horas día por día» y «Exportar el recibo de esta persona…». [ModalVerReciboController](../../../src/main/java/com/misgastos/controller/ModalVerReciboController.java).
