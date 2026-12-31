# Clientes

## Alcance y navegación

Mantener fichas, analizar movimientos, importar o exportar y corregir históricos.

**Entradas UI y FXML.** clientes y corregir-datos; registro-gasto vincula beneficios al cliente. [clientes](../../../src/main/resources/fxml/clientes.fxml) · [corregir-datos](../../../src/main/resources/fxml/corregir-datos.fxml) · [registro-gasto](../../../src/main/resources/fxml/registro-gasto.fxml)

**Corregir datos ([DEC-117](../10_DECISIONES.md)).** Se marca con un clic; las etiquetas de «Por revisar» solo sugieren.

**Controladores.** [ClientesController](../../../src/main/java/com/misgastos/controller/ClientesController.java), [CorregirDatosController](../../../src/main/java/com/misgastos/controller/CorregirDatosController.java), [RegistroGastoController](../../../src/main/java/com/misgastos/controller/RegistroGastoController.java).

**Servicios y componentes.** [ClienteService](../../../src/main/java/com/misgastos/service/ClienteService.java), [ClienteMovimientoService](../../../src/main/java/com/misgastos/service/ClienteMovimientoService.java), [ClienteImportService](../../../src/main/java/com/misgastos/service/ClienteImportService.java), [ClienteExcelService](../../../src/main/java/com/misgastos/service/ClienteExcelService.java), [ClienteInformeService](../../../src/main/java/com/misgastos/service/ClienteInformeService.java), [CorreccionDatosService](../../../src/main/java/com/misgastos/service/CorreccionDatosService.java), [GastoService](../../../src/main/java/com/misgastos/service/GastoService.java).

**Repositorios.** [ClienteRepository](../../../src/main/java/com/misgastos/repository/ClienteRepository.java), [GastoRepository](../../../src/main/java/com/misgastos/repository/GastoRepository.java). El acceso directo y los recorridos por servicio figuran en el [mapa FXML](../03_INDICE_CLASES.md#fxml--controlador--servicio--datos).

**Entidades y tablas.** [Cliente](../../../src/main/java/com/misgastos/model/Cliente.java) → `clientes`, [Gasto](../../../src/main/java/com/misgastos/model/Gasto.java) → `gastos`. [Esquema y relaciones](../04_BASE_DATOS.md).

## Reglas, fórmulas y dependencias

CLI-001–004, GAS-004, REP-002 en el [catálogo implementado](../06_REGLAS_NEGOCIO.md). Movimientos=conteo de filas por identificación y tipo. Informe monetario suma importes de bonos y parqueaderos; una subcategoría con «bingo» suma como bono en el informe, no en los movimientos ([DEC-073](../10_DECISIONES.md)).

Eliminar pide confirmación y se puede deshacer durante 8 segundos con `ClienteService.restaurarEliminados`; no hay papelera de clientes ([DEC-077](../10_DECISIONES.md)). Editar en la ventana o con doble clic también se puede deshacer, salvo si se corrigieron gastos ya registrados ([DEC-101](../10_DECISIONES.md)).

Dependencias principales: Gastos, Reportes, Seguridad. [Matriz de impacto](../07_DEPENDENCIAS_MODULOS.md).

## Pruebas y hallazgos

`ClientesPantallaTest` (pantalla) y `ClienteEdicionBorradoTest` (servicio). [Inventario de pruebas](../08_PRUEBAS.md).

DT-011, DT-014. Confirmar normalización entre canales y corrección de filas en papelera. [Deuda](../09_DEUDA_TECNICA.md) · [Decisiones pendientes](../10_DECISIONES.md).

DT-016 registra el borrado masivo directo desde el controlador. DT-009 añade recarga completa tras editar. DT-011 distingue parametrización de alcance histórico y DT-017/018 cubren importación Excel. [Registro consolidado](../09_DEUDA_TECNICA.md).

## Ruta para cambios frecuentes

ClienteService.crear (46), normalización (145); ClienteImportService y CorreccionDatosService.corregir (126). Usa los enlaces anteriores para abrir el archivo y confirmar el método antes de cambiar la regla.
