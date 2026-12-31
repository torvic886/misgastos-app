# Gastos

## Alcance y navegación

Registrar, clasificar, consultar, editar y retirar gastos; administrar productos y categorías vinculadas.

**Entradas UI y FXML.** dashboard → registro-gasto, lista-gastos, buscar-editar-gastos, papelera; producto-nuevo declara controlador, carga pendiente. [dashboard](../../../src/main/resources/fxml/dashboard.fxml) · [registro-gasto](../../../src/main/resources/fxml/registro-gasto.fxml) · [lista-gastos](../../../src/main/resources/fxml/lista-gastos.fxml) · [buscar-editar-gastos](../../../src/main/resources/fxml/buscar-editar-gastos.fxml) · [producto-nuevo](../../../src/main/resources/fxml/producto-nuevo.fxml)

**Tabla de Mis Gastos.** Orden y formato de columnas en [DEC-090](../10_DECISIONES.md); el formato es solo visual.

**Controladores.** [RegistroGastoController](../../../src/main/java/com/misgastos/controller/RegistroGastoController.java), [ListaGastosController](../../../src/main/java/com/misgastos/controller/ListaGastosController.java) (su Excel: [ListaGastosExcelService](../../../src/main/java/com/misgastos/service/ListaGastosExcelService.java)), [BuscarEditarGastosController](../../../src/main/java/com/misgastos/controller/BuscarEditarGastosController.java), [PapeleraController](../../../src/main/java/com/misgastos/controller/PapeleraController.java), [ProductoNuevoController](../../../src/main/java/com/misgastos/controller/ProductoNuevoController.java).

**Gasto de una máquina (DEC-058).** Registro y edición tienen una casilla opcional «Máquina»; el enlace se guarda en `gasto_maquina` (V25), sin tocar la tabla `gastos`. El total de gastos no cambia; en Inteligencia de negocios ese gasto va entero a su máquina (REP-011).

**Cambio en grupo (DEC-074).** En Buscar y Editar, casillas por fila (y en el encabezado para todos los visibles), contador «N seleccionados · $total» y botón «Cambiar seleccionados», que abre [CambioGrupoGastosDialogo](../../../src/main/java/com/misgastos/controller/CambioGrupoGastosDialogo.java): se marca qué cambiar (categoría y subcategoría, producto, fecha) y lo demás queda igual. [GAS-006](../06_REGLAS_NEGOCIO.md).

**Servicios y componentes.** [GastoService](../../../src/main/java/com/misgastos/service/GastoService.java), [CategoriaService](../../../src/main/java/com/misgastos/service/CategoriaService.java).

**Repositorios.** [GastoRepository](../../../src/main/java/com/misgastos/repository/GastoRepository.java), [CategoriaRepository](../../../src/main/java/com/misgastos/repository/CategoriaRepository.java), [SubcategoriaRepository](../../../src/main/java/com/misgastos/repository/SubcategoriaRepository.java), [UsuarioRepository](../../../src/main/java/com/misgastos/repository/UsuarioRepository.java), [ClienteRepository](../../../src/main/java/com/misgastos/repository/ClienteRepository.java). El acceso directo y los recorridos por servicio figuran en el [mapa FXML](../03_INDICE_CLASES.md#fxml--controlador--servicio--datos).

**Entidades y tablas.** [Gasto](../../../src/main/java/com/misgastos/model/Gasto.java) → `gastos`, [Categoria](../../../src/main/java/com/misgastos/model/Categoria.java) → `categorias`, [Subcategoria](../../../src/main/java/com/misgastos/model/Subcategoria.java) → `subcategorias`, [Usuario](../../../src/main/java/com/misgastos/model/Usuario.java) → `usuarios`, [Cliente](../../../src/main/java/com/misgastos/model/Cliente.java) → `clientes`. [Esquema y relaciones](../04_BASE_DATOS.md).

## Reglas, fórmulas y dependencias

GAS-001–007 en el [catálogo implementado](../06_REGLAS_NEGOCIO.md). Total = cantidad × unitario. Totales ordinarios = suma de activos en el período.

Dependencias principales: Presupuestos, Clientes, Reportes, Seguridad. [Matriz de impacto](../07_DEPENDENCIAS_MODULOS.md).

## Pruebas y hallazgos

Prueba directa: [ListaGastosPeriodoTest](../../../src/test/java/com/misgastos/controller/ListaGastosPeriodoTest.java) (periodo del historial, DEC-037). [Inventario de pruebas](../08_PRUEBAS.md).

DT-011, DT-012. Confirmar clasificación entre catálogo y UI, importe ingresado y alcance de papelera. [Deuda](../09_DEUDA_TECNICA.md) · [Decisiones pendientes](../10_DECISIONES.md).

DT-010 verifica consulta de catálogo por cambio de texto. DT-011 mantiene pendiente el alcance de la papelera en SQL nativo. DT-016 añade la necesidad de autorización en el servicio para operaciones destructivas; la confirmación de UI cubre solo esa ruta. [Registro consolidado](../09_DEUDA_TECNICA.md).

## Ruta para cambios frecuentes

RegistroGastoController.handleGuardar (350) → GastoService.registrarGasto (75); actualizarGasto (232); papelera (354). Usa los enlaces anteriores para abrir el archivo y confirmar el método antes de cambiar la regla.
