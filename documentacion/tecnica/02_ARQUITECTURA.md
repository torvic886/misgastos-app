# Arquitectura

Monolito de escritorio por capas con MVC en presentación. `controller` recibe eventos y muestra resultados. `service` aplica reglas y transacciones. `repository` accede mediante Spring Data JPA. `model` contiene entidades y objetos auxiliares. `service.diseno` centraliza piezas de Excel y PDF.

**Convención de controladores ([DEC-059](10_DECISIONES.md)):** `initialize()` solo llama métodos con nombre (por ejemplo `configurarTabla(); escucharCambios(); cargarDatos();`), en el orden en que deben ocurrir; listeners, combos, celdas y cálculos van en esos métodos privados.

```mermaid
flowchart LR
  FXML --> Controlador --> Servicio --> Repositorio --> Hibernate --> SQLite
  Spring --> Controlador
  Launcher --> Migraciones --> SQLite
  Controlador -. Respaldo .-> SQLite
```

1. `MisGastosLauncher.main` inicia el registro, prepara el archivo local, aplica migraciones y lanza JavaFX.
2. `MisGastosApplication.init` abre Spring y muestra la pantalla de carga (`PantallaCarga`), que avanza con cada etapa del arranque y se cierra con su animación cuando el login ya está abierto. `DataInitializer` siembra categorías si el catálogo está vacío.
3. `start` carga login. `FXMLLoader.setControllerFactory(springContext::getBean)` vincula FXML y Spring. `SceneManager` reproduce el mecanismo al navegar.
4. `stop` cierra el contexto. El `main` alternativo invoca JavaFX directamente y prescinde de la preparación del launcher.

La persistencia habitual opera por `DataSource`. Migraciones y validación de restauraciones abren JDBC por separado. Hay transacciones de servicio, consultas de solo lectura y operaciones JDBC con límites propios. La gestión de errores combina capturas y alertas de UI, manejadores de tareas, logging rotativo y captura global de fallos no manejados.

Referencias: [Launcher](../../src/main/java/com/misgastos/MisGastosLauncher.java#L43), [Application](../../src/main/java/com/misgastos/MisGastosApplication.java#L59), [SceneManager](../../src/main/java/com/misgastos/util/SceneManager.java#L27), [RegistroLog](../../src/main/java/com/misgastos/RegistroLog.java#L79), [mapa de clases](03_INDICE_CLASES.md) y [deuda](09_DEUDA_TECNICA.md).
