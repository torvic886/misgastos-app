# Presupuestos

## Alcance y navegación

Definir topes por categoría, consultar consumo mensual y emitir alertas tras guardar gastos.

**Entradas UI y FXML.** dashboard → presupuestos; registro-gasto muestra aviso posterior. [dashboard](../../../src/main/resources/fxml/dashboard.fxml) · [presupuestos](../../../src/main/resources/fxml/presupuestos.fxml) · [registro-gasto](../../../src/main/resources/fxml/registro-gasto.fxml)

**Controladores.** [PresupuestosController](../../../src/main/java/com/misgastos/controller/PresupuestosController.java), [RegistroGastoController](../../../src/main/java/com/misgastos/controller/RegistroGastoController.java).

**Servicios y componentes.** [PresupuestoService](../../../src/main/java/com/misgastos/service/PresupuestoService.java), [GastoService](../../../src/main/java/com/misgastos/service/GastoService.java), [CategoriaService](../../../src/main/java/com/misgastos/service/CategoriaService.java).

**Repositorios.** [PresupuestoCategoriaRepository](../../../src/main/java/com/misgastos/repository/PresupuestoCategoriaRepository.java), [CategoriaRepository](../../../src/main/java/com/misgastos/repository/CategoriaRepository.java), [GastoRepository](../../../src/main/java/com/misgastos/repository/GastoRepository.java). El acceso directo y los recorridos por servicio figuran en el [mapa FXML](../03_INDICE_CLASES.md#fxml--controlador--servicio--datos).

**Entidades y tablas.** [PresupuestoCategoria](../../../src/main/java/com/misgastos/model/PresupuestoCategoria.java) → `presupuestos_categoria`, [Categoria](../../../src/main/java/com/misgastos/model/Categoria.java) → `categorias`, [Gasto](../../../src/main/java/com/misgastos/model/Gasto.java) → `gastos`. [Esquema y relaciones](../04_BASE_DATOS.md).

## Reglas, fórmulas y dependencias

PRE-001–002 en el [catálogo implementado](../06_REGLAS_NEGOCIO.md). Saldo = tope − gasto activo mensual. Ejecución = 100 × consumo/tope. Umbrales 80 % y 100 %.

Dependencias principales: Gastos, Reportes. [Matriz de impacto](../07_DEPENDENCIAS_MODULOS.md).

## Pruebas y hallazgos

`PresupuestosPantallaTest` cubre la pantalla (DEC-097); el servicio sigue sin pruebas directas localizadas. [Inventario de pruebas](../08_PRUEBAS.md).

Validar cruce exacto de umbrales, gasto fechado en mes anterior y gasto restaurado. [Deuda](../09_DEUDA_TECNICA.md) · [Decisiones pendientes](../10_DECISIONES.md).

## Ruta para cambios frecuentes

PresupuestoService.estadoDelMes (63), fijarTope (79), avisoTrasGasto (118). Usa los enlaces anteriores para abrir el archivo y confirmar el método antes de cambiar la regla.
