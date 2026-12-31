# Tareas

**Decisiones:** [DEC-067](../10_DECISIONES.md) a DEC-072 · **Reglas:** TAR-001 a TAR-032 en el [catálogo](../06_REGLAS_NEGOCIO.md) · **Migraciones:** [V26 a V30](../05_MIGRACIONES.md) · **Propuestas:** [fase 1](../propuestas/PROPUESTA_TAREAS_FASE1.md) y [tareas fijas](../propuestas/PROPUESTA_TAREAS_FIJAS.md)

## Qué hace

Anota las tareas del negocio con responsable, fecha límite, prioridad y aviso previo, y avisa a tiempo. Todos los usuarios ven las tareas de todos.

## Dónde está (DEC-085)

No hay menú «Tareas»: todo está en **Calendario**, en las vistas Mes, Semana, Lista (antes la pantalla Tareas) y Se repiten (antes la pestaña «Fijas»). Las tareas, las que se repiten y las notas se agregan con una sola ventana (TAR-036). Donde esta ficha diga «Nueva tarea», «Nueva fija» o «Agregar nota», es el botón «Agregar».

## Flujo

1. **Crear:** «Tareas» → «Nueva tarea». La ficha ([DialogoTarea](../../../src/main/java/com/misgastos/controller/DialogoTarea.java)) muestra desde qué día avisará. Sin otro responsable, la tarea queda a nombre de quien la crea.
2. **Guardar:** [TareaService](../../../src/main/java/com/misgastos/service/TareaService.java) valida (TAR-001), guarda en `tarea` y deja el registro de cambios.
3. **Avisos** (`TareaService.avisos`, TAR-008):
   - círculo sobre el ícono de «Tareas» en el menú con todas las pendientes del usuario (TAR-010): rojo con vencidas, naranja con avisos, azul si todo va al día; revisado al cambiar de pantalla y cada 5 minutos;
   - franja «Para hoy» en Inicio (DEC-081) (`InicioController.mostrarTareas`);
   - ventana al iniciar sesión ([AvisoTareas](../../../src/main/java/com/misgastos/controller/AvisoTareas.java)) con «Recordarme en 1 hora» (TAR-009).
4. **Cerrar:** «Marcar como hecha» guarda quién y cuándo. «Reabrir» la devuelve a pendiente (TAR-005, TAR-006).

## Tareas fijas (DEC-068)

1. **Anotar:** pestaña «Fijas» → «Nueva fija» ([DialogoTareaFija](../../../src/main/java/com/misgastos/controller/DialogoTareaFija.java)): frecuencia (semana, quincena, mes o año), día, responsable, aviso y, si es un pago, la categoría del gasto.
2. **Cada periodo:** [TareaFijaService.crearPeriodosPendientes](../../../src/main/java/com/misgastos/service/TareaFijaService.java) crea la tarea del periodo al iniciar sesión, cada 5 minutos y al abrir Tareas; nunca dos veces (TAR-013, TAR-014). En la lista lleva un ícono de repetición.
3. **Ya lo hice:** si es un pago, [DialogoHecho](../../../src/main/java/com/misgastos/controller/DialogoHecho.java) pide valor, categoría y fecha y registra el gasto en Mis Gastos; si falla, la tarea sigue pendiente (TAR-015).
4. **Historial:** puntos verdes y rojos de los últimos periodos (TAR-017). Pausar, editar desde el periodo siguiente y borrar (con historial solo pausa) (TAR-016).
5. **Exportar o importar:** archivo `.tareas` con las tareas fijas y las pendientes ([ArchivoTareas](../../../src/main/java/com/misgastos/service/ArchivoTareas.java), TAR-018). El historial queda en la base y su respaldo.

## Calendario (DEC-069)

Desde DEC-078 el mes se ve completo y el panel muestra el día elegido y los pendientes (TAR-033); se puede ocultar (TAR-034). Desde DEC-103 marca domingos y festivos, cada día tiene un «+» y las tareas y notas del panel, tres puntos con el menú del clic derecho.

Menú «Calendario» ([CalendarioController](../../../src/main/java/com/misgastos/controller/CalendarioController.java), [CalendarioService](../../../src/main/java/com/misgastos/service/CalendarioService.java)): vistas de mes y semana con tareas, tareas fijas y sus periodos futuros (12 meses), notas del día con texto libre, color y repetición (solo ese día, cada mes o cada año; TAR-030 a TAR-032), que reemplazan los días de pago, festivos (guardados y, si faltan, los de Colombia calculados, TAR-027) y, para el Administrador general, la renovación de la licencia. Al elegir un día: su detalle con «Ya lo hice» y «Nueva tarea este día». Clic derecho en un día, una tarea o una nota para sus acciones (TAR-029); «Agregar nota» en el panel. Turnos y nómina no van: tienen su propio calendario. Solo lee, salvo las notas (`nota_calendario`, V30; las tablas de días de pago de V28 y V29 quedan sin uso).

## Fecha de aviso (TAR-007)

Es la fecha límite menos los días de aviso (0, 1, 3 o 7; 3 por defecto). Si cae viernes (día de pagos), sábado o domingo, se corre al jueves anterior. Así el aviso llega siempre de lunes a jueves.

## Permisos

- La ventana `TAREAS` es de todos los usuarios (`Ventana.esDeTodos`). No lleva casilla en Usuarios y se suma también a los usuarios con permisos guardados de antes.
- Editar o borrar: quien la creó o un administrador. Cerrar o reabrir: además el responsable.

## Pruebas

`TareaServiceTest`, `TareaFijaServiceTest`, `CalendarioServiceTest`, `CalendarioPantallaTest`, `AvisoTareasTest`, `VentanaTareasTest` y `MigracionesActualizacionTest` (V26, V27). Ver [pruebas](../08_PRUEBAS.md).

## Pendiente

- Verlo en la app.
- Fases siguientes sin aprobar: el aviso de Windows y las tareas automáticas.
- Decidir si TAR-007 cambia ahora que los pagos son el 1 y el 16.
