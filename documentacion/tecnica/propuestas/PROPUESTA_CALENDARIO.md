# Propuesta · Calendario del negocio (fase 3 de Tareas)

**Estado:** aprobada el 2026-12-18 con cambios ([DEC-069](../10_DECISIONES.md)) e implementada ([TASK-051](../11_PLAN_MEJORAS.md)). Cambios del propietario: **sin turnos ni nómina** (tienen su propio calendario) y **días de pago el 1 y el 16**. Las reglas quedaron como TAR-019 a TAR-025 en el catálogo; las de este documento son la versión previa.
**Módulo:** Tareas ([DEC-067](../10_DECISIONES.md), DEC-068). Reglas nuevas propuestas: **TAR-019 a TAR-024**.

## 1. Objetivo

Ver en un solo lugar lo que pasa en el negocio día por día: las tareas, las tareas fijas y sus pagos, los turnos del personal, las fechas de nómina y los festivos. Desde el calendario se puede crear una tarea en un día y marcar lo hecho.

## 2. Qué muestra

Cada tipo lleva un color, y una casilla en la parte de arriba deja ocultarlo.

| Tipo | De dónde sale | Ejemplo en el día | Quién lo ve |
|---|---|---|---|
| Tareas | `tarea` (sin tarea fija) | «Llamar técnico» | Todos (como en Tareas) |
| Fijas y pagos | `tarea` que viene de una tarea fija | «Recibo energía» | Todos |
| Vencidas | tareas pendientes con fecha pasada | en rojo, en su día | Todos |
| Turnos | programación de turnos (`programacion`) | «3 en turno»; en el detalle, quién está en cada turno | Quien tiene permiso de Turnos |
| Nómina | quincenas (1–15 y 16–fin) | «Cierre 1ª quincena» el 15 y el último día | Quien tiene permiso de Nómina |
| Festivos | festivos de Nómina (`festivo`) | «Navidad» | Todos |

- **Futuro:** las tareas fijas muestran también los periodos que aún no se han creado, en gris claro, para ver lo que viene (por ejemplo, el arriendo de los próximos meses). Esos días no se pueden marcar hechos hasta que llegue su periodo.
- **Nada nuevo se guarda:** el calendario solo lee lo que ya existe. **No hay migración.**

## 3. Cómo se usa

1. **Menú «Calendario»**, debajo de «Tareas», para todos los usuarios, como Tareas.
2. **Vista de mes** (la de entrada) y **vista de semana**, con más detalle por día. Flechas para el mes anterior o siguiente y botón «Hoy».
3. **Clic en un día:** a la derecha aparece el detalle del día: tareas con su estado, turnos con nombres y la nómina o festivo.
4. **Desde el detalle:**
   - «Ya lo hice» de una tarea (con el registro del gasto si es un pago, igual que en Tareas);
   - «Nueva tarea este día» abre la ficha de tarea con esa fecha;
   - doble clic en una tarea la abre para editarla (con los mismos permisos).
5. **Si un día tiene muchas cosas,** se ven las primeras y «+3 más»; el detalle las muestra todas.

## 4. Reglas propuestas

| Id | Regla |
|---|---|
| TAR-019 | La ventana Calendario es de todos los usuarios, sin casilla de permiso, como Tareas. |
| TAR-020 | Turnos y nómina se ven en el calendario solo si el usuario tiene permiso de Turnos o de Nómina. Tareas, fijas y festivos los ven todos. |
| TAR-021 | Una tarea va en el día de su fecha límite. Si está pendiente y la fecha ya pasó, se pinta como vencida en ese día (no se mueve a hoy). |
| TAR-022 | Las tareas fijas muestran también sus periodos futuros sin crear, en gris claro, hasta 12 meses adelante, calculados con las mismas fechas de TAR-014. No se guardan. |
| TAR-023 | Las acciones desde el calendario («Ya lo hice», nueva tarea, editar) usan los mismos servicios y permisos de Tareas (TAR-005, TAR-015). |
| TAR-024 | Las casillas de qué mostrar se recuerdan en el equipo, como los colores del plano. |

## 5. Clases previstas

- **`CalendarioService`** (servicio nuevo):
  - `eventos(desde, hasta, usuario)` junta tareas, periodos futuros de las fijas, programación, quincenas y festivos en una lista de eventos (fecha, tipo, texto, tarea opcional);
  - aplica TAR-020 a TAR-022;
  - reutiliza `TareaService`, `TareaFijaService`, `ProgramacionRepository` y `FestivoService`.
- **`CalendarioController` y `calendario.fxml`:**
  - vistas de mes y de semana dibujadas con una cuadrícula;
  - panel de detalle del día;
  - reutiliza `DialogoTarea` y `DialogoHecho`.
- **Cambios en otras clases:** `Ventana.CALENDARIO` (de todos) y botón en el menú del `DashboardController`.

## 6. Pruebas previstas (datos inventados)

- **Eventos del mes:** tareas en su día, vencidas marcadas y periodos futuros de fijas sin duplicar los ya creados.
- **Permisos:** sin permiso de Turnos o de Nómina no aparecen esos eventos.
- **Quincenas:** el cierre cae el 15 y el último día, también en febrero y en año bisiesto.
- **Festivos:** salen con su nombre.
- **Pantalla:** dibujar el mes en memoria y revisarlo.

## 7. Queda fuera (para después)

- Arrastrar una tarea a otro día para cambiar su fecha.
- Exportar el calendario a PDF o imprimirlo.
- Aviso de Windows (fase siguiente).

## 8. Decisiones que necesito del propietario

1. **Turnos y nómina solo para quien tiene esos permisos** (recomendado), o que todos los vean.
2. **Día de pago:** dijiste que los viernes son de pagos. ¿Marco en el calendario cada viernes como «Día de pagos», o solo el cierre de cada quincena?
3. **Periodos futuros de las tareas fijas** en gris claro, hasta 12 meses (recomendado), o solo el periodo actual.
4. **Renovación de la licencia:** ¿se muestra en el calendario solo al Administrador general? Recomiendo que sí, para que no lo tome por sorpresa.
