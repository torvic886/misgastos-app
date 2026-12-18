# Propuesta · Tareas fijas (fase 2 de Tareas)

**Estado:** aprobada por el propietario el 2026-12-18 ([DEC-068](../10_DECISIONES.md)) e implementada (V27, [TASK-050](../11_PLAN_MEJORAS.md)). Las dos confirmaciones pendientes de la sección 10 quedaron aprobadas tal como están.
**Módulo:** Tareas ([DEC-067](../10_DECISIONES.md)). Reglas nuevas propuestas: **TAR-011 a TAR-018**.

## 1. Objetivo

Anotar una sola vez lo que se repite (arriendo, energía, internet, lectura de contadores, impuestos) y que el programa lo vuelva a poner como pendiente en cada periodo. Al hacerlo se pulsa «Ya lo hice» y, si es un pago, se registra el gasto en el mismo paso.

## 2. Cómo funciona

1. **Crear la tarea fija** (botón «Nueva fija»):
   - nombre, por ejemplo «Recibo de energía»;
   - frecuencia;
   - día en que vence;
   - responsable, prioridad y días de aviso (como las tareas normales);
   - si es un pago, su categoría y subcategoría de gasto, por ejemplo *Servicios públicos › Energía*.
2. **Cada periodo** el programa crea sola la tarea de ese periodo («Recibo de energía · enero 2027»). Desde ahí funciona como cualquier tarea: el círculo del menú, Inicio, la ventana al entrar y el aviso de lunes a jueves.
3. **«Ya lo hice»:**
   - si la tarea fija tiene categoría, pregunta si se registra el gasto;
   - el valor se escribe cada vez; se propone el del periodo anterior solo como guía, porque los recibos cambian;
   - la fecha propuesta es hoy;
   - «Hecho y registrar gasto» deja la tarea hecha y el gasto en Mis Gastos;
   - «Solo marcar hecho» no registra nada.
4. **Si el periodo termina sin hacerla,** la tarea queda **vencida**: no desaparece hasta que alguien la marque.
5. **Cambios** (por ejemplo, el arriendo pasa al día 10): aplican desde el periodo siguiente. Lo que ya se creó y el historial no cambian.

## 3. Frecuencias (las escoge quien crea la tarea fija)

| Frecuencia | Qué se elige | Periodo | Se crea | Ejemplo |
|---|---|---|---|---|
| Cada semana | Día de la semana | Lunes a domingo | El lunes | Revisar caja fuerte, viernes |
| Cada quincena | Día dentro de la quincena (1 a 15) | 1–15 y 16–fin | Los días 1 y 16 | Lectura de contadores, día 1 de cada quincena |
| Cada mes | Día del mes (1 a 31) | Mes | El día 1 | Arriendo, día 5 |
| Cada año | Día y mes | Año | El 1 de enero | Impuesto predial, 30 de abril |

- Un día que no existe en ese mes (el 31 en febrero) pasa al último día del mes.
- En quincena, el día cuenta desde el 1 o el 16. Por ejemplo, día 5 = el 5 y el 20.

## 4. Reglas propuestas

| Id | Regla |
|---|---|
| TAR-011 | Una tarea fija necesita nombre, frecuencia, día y responsable. Si es un pago, lleva categoría y subcategoría de gasto existentes. |
| TAR-012 | **Quién:** cualquier usuario crea tareas fijas. Editarlas, pausarlas o borrarlas solo lo puede hacer quien la creó o un administrador, como TAR-005. |
| TAR-013 | **Creación automática:** al abrir el programa, al iniciar sesión y al abrir Tareas se crea la tarea del periodo actual de cada tarea fija activa, si no existe. Nunca se crea dos veces para el mismo periodo (índice único). Si el programa estuvo cerrado varios periodos, solo se crea la del periodo actual. |
| TAR-014 | La tarea del periodo copia de la tarea fija el nombre con el periodo, el responsable, la prioridad, los días de aviso y la fecha límite calculada. Después es una tarea normal (TAR-001 a TAR-010). |
| TAR-015 | **«Ya lo hice» con gasto:** registra el gasto con las reglas de Mis Gastos (GAS-001): producto = nombre de la tarea fija, cantidad 1, valor escrito, categoría y subcategoría de la tarea fija (se pueden cambiar ese día), fecha escrita. La tarea guarda qué gasto se registró. Si el gasto falla, la tarea no se marca como hecha. |
| TAR-016 | **Cambios:** editar una tarea fija cambia solo los periodos que aún no se han creado. Se puede **pausar** (deja de crear periodos) y reactivar. Borrar una tarea fija con periodos creados solo la pausa: el historial se conserva. |
| TAR-017 | **Historial:** cada tarea fija muestra sus últimos periodos en verde (hecha a tiempo) o rojo (hecha tarde o sin hacer). |
| TAR-018 | **Exportar e importar** las tareas fijas y las tareas pendientes a un archivo `.tareas` (sección 6). |

## 5. Datos (migración V27)

**Tabla nueva `tarea_fija`:**

| Columna | Tipo | Nota |
|---|---|---|
| id | INTEGER PK | |
| nombre | TEXT NOT NULL | máx. 120 |
| detalle | TEXT | |
| frecuencia | TEXT NOT NULL | SEMANA, QUINCENA, MES, AÑO |
| dia | INTEGER NOT NULL | día de la semana (1–7), de la quincena (1–15) o del mes (1–31) |
| mes | INTEGER | solo para AÑO (1–12) |
| responsable_id, creada_por_id | INTEGER NOT NULL | referencia a `usuarios` |
| prioridad, aviso_dias | | como en `tarea` |
| categoria_id, subcategoria_id | INTEGER | opcionales: si hay, al hacerla ofrece registrar el gasto |
| activa | BOOLEAN NOT NULL | pausada = 0 |
| creada_en | TIMESTAMP NOT NULL | |

**Columnas nuevas en `tarea`** (vacías en las tareas existentes):

- `tarea_fija_id`: de qué tarea fija viene;
- `periodo`: por ejemplo «2027-01» o «2027-01-Q1»;
- `gasto_id`: el gasto que se registró al hacerla.

Lleva un índice único (`tarea_fija_id`, `periodo`) para que nunca se dupliquen.

Así cada periodo **es una tarea normal guardada en la base**: los avisos, el círculo, Inicio y los permisos ya funcionan con ella, y el historial queda guardado.

## 6. Exportar e importar (para actualizar el programa)

- **Al actualizar el programa la base se conserva:** tareas, tareas fijas e historial siguen ahí, porque viven en la base de datos. El respaldo de la base (pantalla Respaldo) también los incluye.
- **Además**, para pasar las tareas a otra instalación o tener una copia aparte, en Tareas habrá un botón **«Exportar o importar»**, como en el plano:
  - **Exportar:** guarda en un archivo `.tareas` las tareas fijas (activas y pausadas) y las tareas pendientes.
  - **Importar:** las carga después de una confirmación, «¿Importar N tareas fijas y M pendientes?»:
    - los usuarios se buscan por nombre de usuario, y si no existe el responsable, la tarea queda a nombre de quien importa;
    - las categorías se buscan por nombre;
    - una tarea fija con el mismo nombre y frecuencia que otra ya existente no se duplica;
    - al terminar, un aviso dice qué se cargó y qué no.
  - **No viaja en el archivo:** el historial de tareas hechas ni los gastos (esos van en el respaldo de la base).

## 7. Pantalla

En **Tareas** quedan dos pestañas:

- **«Tareas»:** la pantalla de ahora. Las que vienen de una tarea fija llevan el ícono 🔁.
- **«Fijas»:**
  - lista de tareas fijas con buscador y filtro por frecuencia;
  - el estado del periodo actual («Hecha el 03/12» o «Ya lo hice»);
  - los puntos del historial;
  - botones Nueva fija, Editar, Pausar o Reactivar y Borrar.

## 8. Clases previstas

- **Modelo y acceso:** `TareaFija` (entidad), `TareaFijaRepository`, y en `Tarea` las columnas nuevas.
- **`TareaFijaService`:**
  - crear, editar, pausar y borrar (TAR-011, TAR-012, TAR-016);
  - `fechaLimite(fija, periodo)` y `periodoActual(frecuencia, hoy)`;
  - `crearPeriodosPendientes()` (TAR-013, TAR-014);
  - `hacer(tareaId, gasto opcional)` (TAR-015);
  - `historial` (TAR-017).
- **`ArchivoTareas`:** escribir y leer el `.tareas` (TAR-018).
- **Pantalla:** pestaña «Fijas» en `tareas.fxml` y `TareasController`; `DialogoTareaFija`; `DialogoHecho` para el valor del gasto.
- **Cambios en otras clases:** `DashboardController` llama a `crearPeriodosPendientes` al iniciar sesión; `GastoService.registrarGasto` se reutiliza sin cambios.

## 9. Pruebas previstas (datos inventados)

- **Fechas límite por frecuencia:**
  - día 31 en febrero y en meses de 30 días;
  - quincena con día 5 (el 5 y el 20);
  - semana;
  - año en año bisiesto.
- **Creación automática:**
  - una sola vez por periodo, aunque se llame varias veces;
  - tras varios periodos cerrado, solo el actual;
  - una tarea fija pausada no crea periodos.
- **Hecha con gasto:**
  - el gasto queda con categoría, valor y fecha;
  - si el gasto falla, la tarea sigue pendiente.
- **Cambios:**
  - editar no toca los periodos ya creados;
  - borrar con historial solo pausa.
- **Exportar e importar:**
  - ida y vuelta da lo mismo;
  - usuario o categoría inexistente;
  - sin duplicar tareas fijas.
- **Migración:** `MigracionesActualizacionTest` con V27 sobre bases anteriores.

## 10. Decisiones del propietario (2026-12-18)

1. **Frecuencias:** las cuatro (semana, quincena, mes y año), a elección de quien crea la tarea fija.
2. **Quién crea:** cualquier usuario.
3. **Registrar el gasto al hacerla:** sí. El valor se escribe cada vez y se propone el anterior. La categoría se elige en la tarea fija, por ejemplo *Servicios públicos*.
4. **Cambios:** desde el periodo siguiente, sin tocar el historial.
5. **Todo se guarda en la base de datos,** y hay exportar e importar para actualizar el programa.

**Pendiente de confirmar:**

- que el archivo exportado lleve las tareas fijas y las tareas pendientes, pero no el historial de hechas (ese queda en el respaldo de la base);
- que borrar una tarea fija con historial solo la pause.
