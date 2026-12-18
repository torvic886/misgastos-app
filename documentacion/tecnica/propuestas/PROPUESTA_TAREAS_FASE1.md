# Propuesta · Tareas con avisos (fase 1)

**Estado:** aprobada por el propietario el 2026-12-18 ([DEC-067](../10_DECISIONES.md)) e implementada. Lo implementado está en [modulos/TAREAS](../modulos/TAREAS.md); la ficha se hizo como diálogo (`DialogoTarea`) en lugar de `ModalTareaController` + FXML.
**Fecha:** 2026-12-18.
**Módulo nuevo:** Tareas (identificador de reglas propuesto: **TAR**).

## 1. Objetivo

Anotar en el programa las tareas del negocio, asignarlas a un usuario con fecha límite y avisar a tiempo de las que vencen, para que no dependan de un cuaderno o de WhatsApp. El calendario, las tareas repetidas y las automáticas quedan para las fases 2 a 4.

## 2. Qué incluye

| Pieza | Descripción |
|---|---|
| Pantalla «Tareas» | Lista de **todas** las tareas, de todos los usuarios, con filtros Mis tareas o Todas; Pendientes, Hechas o Todas; y por responsable. Botones Nueva, Editar, Marcar como hecha y Reabrir. |
| Ficha de una tarea | Título (obligatorio, máximo 120 caracteres), detalle (opcional), responsable (por defecto quien la crea; se puede escoger otro usuario activo), fecha límite (obligatoria), hora (opcional), prioridad (Alta, Media o Normal) y aviso previo (0, 1, 3 o 7 días; 3 por defecto). |
| Número en el menú | Junto a «Tareas»: rojo con las vencidas, naranja con las que ya están en su fecha de aviso (TAR-007). Se actualiza al abrir el programa, al cambiar de pantalla y cada 5 minutos. |
| Tarjeta en Inicio | «Tareas de hoy»: pendientes de hoy y vencidas del usuario, con acceso a la pantalla. |
| Ventana al iniciar sesión | Sale una vez por sesión si el usuario tiene tareas vencidas o que vencen hoy. Botones Ver tareas, Recordarme en 1 hora y Cerrar. |

**Queda fuera de la fase 1:** el aviso de Windows (fase 2), el calendario, las tareas repetidas, las tareas automáticas y los avisos al celular.

## 3. Reglas propuestas

| Id | Regla |
|---|---|
| TAR-001 | Una tarea necesita título, responsable y fecha límite. La hora es opcional; sin hora, vence al final del día. |
| TAR-002 | Estado: **Pendiente** o **Hecha**. «Vencida» no es un estado guardado: se calcula cuando una pendiente pasó su fecha y hora. |
| TAR-003 | **Crear:** cualquier usuario con el permiso Tareas. El responsable es por defecto quien la crea, y puede escoger a otro usuario para que la haga. |
| TAR-004 | **Ver:** todos los usuarios con el permiso ven todas las tareas, de todos, para que lo importante que programa uno lo vean los demás. |
| TAR-005 | **Cambiar:** editar o borrar, solo quien la creó o un administrador (Administrador o Administrador general). Marcar como hecha o reabrir: también el responsable. Los demás la ven, pero no la cambian. |
| TAR-006 | Al marcarla como hecha se guardan quién y cuándo. Reabrir queda en el registro de cambios. Una tarea hecha no se borra: queda como historia. Borrar una pendiente pide confirmación. |
| TAR-007 | **Fecha de aviso:** la fecha límite menos los días de aviso (3 por defecto). Si cae en viernes (día de pagos), sábado o domingo, se corre al **jueves anterior**, así el aviso llega siempre de lunes a jueves. Si ese jueves ya pasó al crear la tarea, avisa desde hoy. |
| TAR-008 | **Avisos:** el número del menú y la ventana al iniciar sesión muestran las tareas del usuario (como responsable) que están en su fecha de aviso o vencidas. Además, a todos se les muestran las de **prioridad Alta** de los demás que estén en aviso o vencidas. Al Administrador general se le suman las vencidas de todos. |
| TAR-009 | «Recordarme en 1 hora» vuelve a mostrar la ventana una hora después, solo mientras la sesión siga abierta. |

**Ejemplos de TAR-007** (3 días de aviso):

| Vence | 3 días antes | Avisa |
|---|---|---|
| Lunes 21 | Viernes 18 | Jueves 17 |
| Martes 22 | Sábado 19 | Jueves 17 |
| Miércoles 23 | Domingo 20 | Jueves 17 |
| Jueves 24 | Lunes 21 | Lunes 21 |
| Viernes 25 | Martes 22 | Martes 22 |
| Domingo 27 | Jueves 24 | Jueves 24 |

## 4. Permisos

Una ventana nueva, `TAREAS` («Tareas», grupo SISTEMA), en la lista de permisos de [Ventana](../../../src/main/java/com/misgastos/model/Ventana.java):

- La tienen por defecto todos los roles, para que cada usuario vea sus propias tareas.
- Quien no la tenga no ve ni el menú ni los avisos.

## 5. Datos (migración V26)

Una tabla nueva `tarea`. No cambia tablas ni datos existentes.

| Columna | Tipo | Nota |
|---|---|---|
| id | INTEGER PK | |
| titulo | TEXT NOT NULL | máx. 120 |
| detalle | TEXT | |
| responsable_id | INTEGER NOT NULL | referencia a `usuarios` |
| creada_por_id | INTEGER NOT NULL | referencia a `usuarios` |
| fecha_limite | DATE NOT NULL | |
| hora_limite | TIME | opcional |
| prioridad | TEXT NOT NULL | ALTA, MEDIA o NORMAL |
| aviso_dias | INTEGER NOT NULL | 0 a 7 |
| estado | TEXT NOT NULL | PENDIENTE o HECHA |
| hecha_por_id / hecha_en | INTEGER / TIMESTAMP | al cerrarla |
| creada_en | TIMESTAMP NOT NULL | |

Lleva índices por `(responsable_id, estado, fecha_limite)`. `MigracionesActualizacionTest` la incluye sola.

## 6. Clases

- **Modelo y acceso:** `Tarea` (entidad) y `TareaRepository`.
- **`TareaService`:** crear, editar, cerrar, reabrir y borrar con las reglas TAR; `fechaAviso(tarea)` (TAR-007); `resumenAvisos(usuario)` (propias en aviso o vencidas, Alta de los demás y, para el Administrador general, vencidas de todos); auditoría.
- **`TareasController` + `tareas.fxml`:** la pantalla de lista y filtros. La ficha de crear o editar es un modal, `ModalTareaController` + `modal-tarea.fxml`.
- **`AvisoTareas`:** la ventana al iniciar sesión y el «Recordarme en 1 hora».
- **Cambios en otras clases:**
  - `DashboardController`: el número del menú y el refresco cada 5 minutos.
  - `ResumenInicioService` y `inicio.fxml`: la tarjeta de Inicio.
  - `Ventana`: el permiso nuevo.

## 7. Pruebas previstas (datos inventados)

- **`TareaServiceTest`:**
  - campos obligatorios;
  - vencida calculada con y sin hora;
  - todos ven todas;
  - solo el creador o un administrador edita o borra, y el responsable también cierra;
  - una hecha no se borra;
  - reabrir;
  - fecha de aviso con los 6 ejemplos de TAR-007 y el caso del jueves ya pasado;
  - conteo de avisos: propias, Alta de otros y vencidas de todos para el Administrador general.
- **`MigracionesActualizacionTest`:** V26 sobre bases anteriores sin perder filas.
- **Prueba de vista:** el número del menú y la tarjeta de Inicio con tareas inventadas.

## 8. Decisiones del propietario (2026-12-18)

1. **Quién usa Tareas:** todos los usuarios, y todos ven todas las tareas.
2. **Quién crea:** cualquier usuario. Por defecto queda a su nombre, y puede asignarla a otro usuario.
3. **Quién cambia:** quien la creó y los administradores. El responsable puede, además, marcarla como hecha. *(Esto último es una propuesta mía para que quien hace la tarea pueda cerrarla.)*
4. **Aviso:** 3 días antes; si cae viernes, sábado o domingo, el jueves anterior.
5. **Ligada a:** a la persona (el responsable). No se liga a máquinas por ahora.
6. **Pendiente de confirmar:** que las tareas de prioridad Alta de los demás también salgan en los avisos de todos (TAR-008).

## 9. Documentación al implementar

Ficha nueva `modulos/TAREAS.md`; reglas TAR en el catálogo; la decisión con su número en decisiones; V26 en migraciones y base de datos; clases en el índice; pruebas, plan, historial y la tabla de navegación de `AGENTS.md`.
