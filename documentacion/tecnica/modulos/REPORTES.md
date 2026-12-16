# Reportes

## Alcance y navegación

Consultar totales y emitir listados, informes gerenciales, operativos y de clientes en texto, Excel o PDF.

**Entradas UI y FXML.** informes, consulta-totales y reportes-billeteros. reportes.fxml declara controlador; carga por confirmar. lista-gastos exporta por ruta propia. [informes](../../../src/main/resources/fxml/informes.fxml) · [consulta-totales](../../../src/main/resources/fxml/consulta-totales.fxml) · [reportes-billeteros](../../../src/main/resources/fxml/reportes-billeteros.fxml) · [lista-gastos](../../../src/main/resources/fxml/lista-gastos.fxml)

**Controladores.** [InformesController](../../../src/main/java/com/misgastos/controller/InformesController.java), [ConsultaTotalesController](../../../src/main/java/com/misgastos/controller/ConsultaTotalesController.java), [ReportesController](../../../src/main/java/com/misgastos/controller/ReportesController.java), [ReportesBilleterosController](../../../src/main/java/com/misgastos/controller/ReportesBilleterosController.java), [ListaGastosController](../../../src/main/java/com/misgastos/controller/ListaGastosController.java).

**Servicios y componentes.** [ConsultaTotalesService](../../../src/main/java/com/misgastos/service/ConsultaTotalesService.java), [ConsultaExcelService](../../../src/main/java/com/misgastos/service/ConsultaExcelService.java), [InformeService](../../../src/main/java/com/misgastos/service/InformeService.java), [InformeGestionService](../../../src/main/java/com/misgastos/service/InformeGestionService.java), [ReporteService](../../../src/main/java/com/misgastos/service/ReporteService.java), [ReporteBilleteroService](../../../src/main/java/com/misgastos/service/ReporteBilleteroService.java), [ClienteInformeService](../../../src/main/java/com/misgastos/service/ClienteInformeService.java), [ContadoresInformeService](../../../src/main/java/com/misgastos/service/ContadoresInformeService.java), [HojaExcel](../../../src/main/java/com/misgastos/service/diseno/HojaExcel.java), [ExcelEstilo](../../../src/main/java/com/misgastos/service/diseno/ExcelEstilo.java), [PdfEstilo](../../../src/main/java/com/misgastos/service/diseno/PdfEstilo.java), [Diseno](../../../src/main/java/com/misgastos/service/diseno/Diseno.java).

**Repositorios.** [GastoRepository](../../../src/main/java/com/misgastos/repository/GastoRepository.java), [CategoriaRepository](../../../src/main/java/com/misgastos/repository/CategoriaRepository.java), [SubcategoriaRepository](../../../src/main/java/com/misgastos/repository/SubcategoriaRepository.java), [UsuarioRepository](../../../src/main/java/com/misgastos/repository/UsuarioRepository.java), [BilleteroRepository](../../../src/main/java/com/misgastos/repository/BilleteroRepository.java), [LecturaRepository](../../../src/main/java/com/misgastos/repository/LecturaRepository.java), [MaquinaRepository](../../../src/main/java/com/misgastos/repository/MaquinaRepository.java), [ClienteRepository](../../../src/main/java/com/misgastos/repository/ClienteRepository.java). El acceso directo y los recorridos por servicio figuran en el [mapa FXML](../03_INDICE_CLASES.md#fxml--controlador--servicio--datos).

**Entidades y tablas.** [Gasto](../../../src/main/java/com/misgastos/model/Gasto.java) → `gastos`, [Categoria](../../../src/main/java/com/misgastos/model/Categoria.java) → `categorias`, [Subcategoria](../../../src/main/java/com/misgastos/model/Subcategoria.java) → `subcategorias`, [Usuario](../../../src/main/java/com/misgastos/model/Usuario.java) → `usuarios`, [Billetero](../../../src/main/java/com/misgastos/model/Billetero.java) → `billeteros`, [Lectura](../../../src/main/java/com/misgastos/model/Lectura.java) → `lecturas`, [Maquina](../../../src/main/java/com/misgastos/model/Maquina.java) → `maquinas`, [Cliente](../../../src/main/java/com/misgastos/model/Cliente.java) → `clientes`. [Esquema y relaciones](../04_BASE_DATOS.md).

## Reglas, fórmulas y dependencias

REP-001–004, CON-004/006/007 en el [catálogo implementado](../06_REGLAS_NEGOCIO.md). Promedio=total/número de filas; participación=100×subtotal/total. Gestión compara venta operativa contra gastos; reportes acumulados usan último saldo.

Dependencias principales: Gastos, Clientes, Contadores, Nómina. [Matriz de impacto](../07_DEPENDENCIAS_MODULOS.md).

**Inteligencia de negocios (fase 1, [DEC-051](../10_DECISIONES.md)).** [bi-tablero.fxml](../../../src/main/resources/fxml/bi-tablero.fxml) → [BiTableroController](../../../src/main/java/com/misgastos/controller/BiTableroController.java) → [TableroBiService](../../../src/main/java/com/misgastos/service/TableroBiService.java). Solo consulta; regla REP-005. La utilidad sale de `LecturaService.filas` y coincide con el Informe Casino. Puestos de la ruleta en `misgastos.bi.ruleta.codigos` (application.properties). Permiso `BI_TABLERO` ([Seguridad](SEGURIDAD.md)). **Fase 2 ([DEC-052](../10_DECISIONES.md)):** [bi-analisis.fxml](../../../src/main/resources/fxml/bi-analisis.fxml) → [BiAnalisisController](../../../src/main/java/com/misgastos/controller/BiAnalisisController.java) → [AnalisisBiService](../../../src/main/java/com/misgastos/service/AnalisisBiService.java) y [EstadisticaBi](../../../src/main/java/com/misgastos/service/EstadisticaBi.java): alertas, correlación y pronósticos (REP-006), mismo permiso. **Fase 3a ([DEC-053](../10_DECISIONES.md)):** [bi-plano.fxml](../../../src/main/resources/fxml/bi-plano.fxml) → [BiPlanoController](../../../src/main/java/com/misgastos/controller/BiPlanoController.java) → [PlanoService](../../../src/main/java/com/misgastos/service/PlanoService.java) y [GeometriaPlano](../../../src/main/java/com/misgastos/service/GeometriaPlano.java): plano del casino con zonas y ubicación de máquinas (REP-007), tablas de [V23](../../../src/main/resources/db/migraciones/V23.sql), mismo permiso.

## Pruebas y hallazgos

Sin prueba directa de conciliación general; PDF de nómina se cubre en su ficha. [Inventario de pruebas](../08_PRUEBAS.md).

DT-009, DT-010, DT-012, DT-014. Comparar formatos, consultas y rubros antes de consolidar. [Deuda](../09_DEUDA_TECNICA.md) · [Decisiones pendientes](../10_DECISIONES.md).

DT-020 documenta exportación de un resultado previo tras consulta inválida o fallida (corregida y verificada manualmente: [TASK-025](../11_PLAN_MEJORAS.md#task-025)). DT-022 cubre cierre tras excepción (corrección parcial, [TASK-026](../11_PLAN_MEJORAS.md#task-026)) y DT-023 registra el truncamiento de billeteros, pendiente de DEC-010. DT-009/010 amplían repetición de consultas y agregaciones; verificar equivalencia entre vista, Excel y PDF. [Registro consolidado](../09_DEUDA_TECNICA.md).

## Ruta para cambios frecuentes

ConsultaTotalesService.consultar (113); InformeService.generarInformeGeneralMensual (49); InformeGestionService.resumen (102). Usa los enlaces anteriores para abrir el archivo y confirmar el método antes de cambiar la regla.
