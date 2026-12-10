# Auditoría funcional y técnica de Turnos y Calendario

> **Estado: diagnóstico. Fecha: 2026-12-09.** Solo se hicieron análisis y pruebas no destructivas. No se modificó código, configuración ni bases de datos, y ninguna corrección se aplica sin aprobación. Esta auditoría complementa la [ficha de Turnos](modulos/TURNOS.md), la [ficha de Nómina](modulos/NOMINA.md), las reglas TUR-001–009 y NOM-001–010 del [catálogo](06_REGLAS_NEGOCIO.md), DT-004–006 y DT-024 de [deuda](09_DEUDA_TECNICA.md) y DEC-001–007 de [decisiones](10_DECISIONES.md). Lo que ya está registrado allí se enlaza y no se repite.

**Estados usados:** ✅ Correcto · 🟡 Parcial · ❌ Defectuoso · ⬜ No implementado.

## 1. Evidencia reunida

| Fuente | Resultado |
|---|---|
| Pruebas existentes de Turnos y Nómina (17 clases) | **141 ejecutadas, 141 correctas.** Comando: `mvnw -o test -Dtest=Programacion*,Calendario*,Turnos*,Horas*,Novedades*,Recibo*,CalculadoraRecibo*,ParametroNomina*,ComprobanteNomina*`. |
| Sonda de rotación (fuera del repositorio, en carpeta temporal) | Ejecuta `ProgramacionService.copiarDeAnterior` con datos sintéticos en memoria (Mockito, sin base de datos) en 6 escenarios. Resultados en el §3. |
| Lectura de código | Entidades, migración [V12](../../src/main/resources/db/migraciones/V12.sql), [ProgramacionService](../../src/main/java/com/misgastos/service/ProgramacionService.java), [HorasQuincenaService](../../src/main/java/com/misgastos/service/HorasQuincenaService.java) y [ModalSemanaController](../../src/main/java/com/misgastos/controller/ModalSemanaController.java). |

No se ejecutó la aplicación con la base real, para no tocar los datos de producción.

## 2. Mapa de cumplimiento

| # | Requisito | Estado | Evidencia breve |
|---|---|---|---|
| 1 | Turno 1, Turno 2, medio turno y turnos especiales | ✅ | Catálogo `turno` con cupos, orden y activo; horario especial por tipo de día (TUR-002). Aviso si el medio turno cae fuera de viernes o sábado ([avisos](../../src/main/java/com/misgastos/service/ProgramacionService.java#L539)). |
| 2 | Dos por turno y una tercera persona como excepción | ✅ | Los cupos solo generan aviso («Sobra gente»), nunca bloquean. El refuerzo de recaudo no genera aviso (TUR-009). |
| 3 | Encargadas alternan T1 ↔ T2 cada semana (confirmado por el usuario el 2026-12-09) | ✅ | `encargada_semana` guarda una por turno y semana, pero al copiar **se intercambian cada semana** (TUR-003). Ver H-03. |
| 4 | Rotativos alternan T1 ↔ T2 cada semana | ✅ corregido (DEC-013) | Solo se cumple si los rotativos están intercalados por ID. Ver H-01. |
| 5 | Descansos entre semana y domingos rotativos y equitativos | 🟡 | «Sugerir intercambio» prioriza a quien lleva más tiempo sin descansar domingo (TUR-006), pero el usuario debe pedirlo semana a semana. No hay indicador de equidad. |
| 6 | Continuidad entre semanas, meses y años | 🟡 | Copia lunes − 7 días, sin importar el cambio de mes o de año ✅. Si la semana anterior está vacía, la propuesta sale vacía y no busca más atrás (H-05). |
| 7 | Sin duplicados ni superposición | ✅ | `UNIQUE(fecha, empleado_id)` en `programacion` y en `descanso`, más la validación de `guardarSemana`: una celda por persona y día. La base no impide que la misma persona tenga turno y descanso el mismo día; la aplicación sí lo impide (H-09). |
| 8 | Modificación manual | ✅ | Pincel por celda, edición de horas del día con motivo y restablecimiento (TUR-004). |
| 9 | Calendario: crear, consultar, modificar y eliminar | 🟡 | Crear, consultar y modificar ✅. Para eliminar hay que dejar celdas vacías y guardar; no existe «borrar semana» explícito. |
| 10 | Encargadas primero, luego rotativos | ✅ | La posición 1 es la encargada al guardar (TUR-004). El PDF y la tarjeta respetan el orden. |
| 11 | Calendario igual a la base | ✅ | El calendario y el PDF leen `leerRango` directamente de las tablas. Las pruebas `CalendarioExportServiceTest` lo confirman con datos sintéticos. |
| 12 | Recomendaciones según historial | ✅ DEC-013 + DEC-029 (2026-12-10) | La copia alterna T1/T2 y rota el domingo con el historial (DEC-013); un aviso señala a quien lleva 3 o más semanas de más en un turno en las últimas 8 y repite esta semana (DEC-029). Las preferencias y la carga siguen solo como avisos. |
| 13 | Aceptar o rechazar sugerencias antes de guardar | ✅ | Nada se guarda hasta pulsar «Guardar semana». La cobertura y el intercambio piden confirmación. |
| 14 | Horas por quincena 1–15 / 16–fin | ✅ | NOM-001. 19 pruebas de `HorasQuincenaServiceTest` correctas. |
| 15 | Clasificación HOD, RN, HED, HEN, HDF, HFN | 🟡 | Implementada (NOM-002/003). Sigue abierta la decisión sobre extras dominicales y festivas como clase aparte (DEC-003) y sobre RN+HEN (DEC-001). |
| 16 | Programado contra trabajado | 🟡 | Cada fila guarda la hora real editable, y «Restablecer» vuelve al horario del turno. No hay comparación ni reporte de diferencias (H-07). |
| 17 | Novedades no liquidadas como trabajadas | ✅ DEC-004 A (2026-12-09) | Las horas siguen la grilla aunque exista una incapacidad, un permiso o una falta (NOM-004, DEC-004). Solo hay un aviso en la semana. Ver H-06. |
| 18 | Descanso remunerado y compensatorio | ⬜ | El descanso solo se lista; no existe concepto compensatorio (NOM-004). |
| 19 | Empleados inactivos conservan historial | ✅ | Las llaves foráneas usan `on delete restrict`, y la vigencia por `fecha_ingreso`/`fecha_retiro` (TUR-001). |
| 20 | Horario histórico al cambiar un turno | ✅ | Cada fila guarda `hora_entrada`/`hora_salida`. «Recalcular horas» es manual, con vista previa. |
| 21 | Control de cambios (quién, cuándo, por qué) | 🟡 | `GUARDAR_SEMANA` queda en auditoría con el detalle de celdas, usuario y fecha. El «por qué» solo se pide al editar las horas de un día. |
| 22 | Bloqueo de quincenas liquidadas | 🟡 aviso por fecha antes de guardar (DEC-016), sin bloqueo | Se puede modificar una semana cuyo comprobante ya se emitió, y la reimpresión cambia el valor (DT-005). Ver H-08. |

## 3. Resultado de la sonda de rotación

Escenario base: Ana es encargada del T1 y Bea del T2 la semana anterior, y se pide «Copiar semana anterior».

| Escenario | Resultado de la propuesta | Esperado |
|---|---|---|
| S1 · 2 rotativos (C en T1, D en T2) | C→T2, D→T1 | ✅ |
| S2 · 4 rotativos con IDs seguidos en el mismo turno (C, D en T1; E, F en T2) | C→T2, **D→T1**, E→T1, **F→T2** | ❌ D y F no alternan |
| S3 · 4 rotativos intercalados (C, E en T1; D, F en T2) | Todos alternan | ✅ |
| S4 · 3 rotativos (C, E en T1; D en T2) | **C→T1**, D→T1, E→T2. El T1 queda con 3 personas y el T2 con 2. | ❌ |
| S5 · rotativo retirado al terminar la semana | La retirada **queda programada** en T1 | ❌ (solo aviso de vigencia) |
| S6 · rotativo nuevo esa semana | El nuevo toma un turno, pero **C queda sin celda** | ❌ (aviso «Sin turno ni descanso») |

Las encargadas siempre intercambian turno (Ana→T2, Bea→T1).

## 4. Hallazgos

### H-01 · La rotación de rotativos no garantiza la alternancia T1 ↔ T2 ✅ corregido el 2026-12-09 (DEC-013)

- **Funcionalidad:** propuesta de la semana siguiente.
- **Esperado:** cada rotativo pasa al turno contrario al de la semana anterior.
- **Actual:** cada rotativo recibe **la fila completa del siguiente por ID**, en forma circular. La alternancia solo ocurre si los turnos de la semana anterior están intercalados en el orden de los ID.
- **Evidencia:** [rotacionRotativos:516](../../src/main/java/com/misgastos/service/ProgramacionService.java#L516) y [copiarDeAnterior:437](../../src/main/java/com/misgastos/service/ProgramacionService.java#L439); sonda S2 y S4.
- **Impacto:** turnos repetidos dos semanas seguidas, desbalance de personas por turno y descansos que pasan a otra persona sin control.
- **Propuesta:** para cada rotativo, tomar su propia fila y cambiar el turno al opuesto (T1↔T2), conservando sus días de descanso. El circular por ID quedaría solo como alternativa. Es un **cambio de regla TUR-003**, que requiere tu decisión.
- **Complejidad:** media. **Riesgo:** medio. **Prioridad:** **Alta**.
- **Pruebas:** S1–S6 como pruebas unitarias, más cambio de mes, cambio de año y número impar de rotativos.

### H-02 · Altas y retiros rompen la copia ✅ corregido el 2026-12-09 (DEC-013)

- **Actual:** la retirada conserva su fila (S5) y el nuevo empleado deja a otra persona sin celda (S6). Solo aparecen avisos.
- **Evidencia:** `rotacion.getOrDefault(empleado, empleado)` en [copiarDeAnterior:494](../../src/main/java/com/misgastos/service/ProgramacionService.java#L494).
- **Propuesta:** excluir de la copia a quien no está vigente y dar al nuevo una fila con el turno de menor cobertura. Se resuelve junto con H-01.
- **Complejidad:** baja. **Riesgo:** bajo. **Prioridad:** **Alta**.

### H-03 · Intercambio semanal de encargadas ✅

- **Resuelto 2026-12-09:** el usuario confirmó que las encargadas alternan Turno 1 y Turno 2 cada semana. El comportamiento actual (TUR-003) es correcto.

### H-04 · Las recomendaciones no usan el historial ✅ resuelto el 2026-12-10 (DEC-013 + aviso de balance de DEC-029)

- **Actual:** no se consideran el último turno de cada persona, el balance mañana/tarde, las preferencias guardadas (`preferencia_empleado` solo genera avisos, en [avisosDescanso:137](../../src/main/java/com/misgastos/service/ProgramacionService.java#L137)), la carga ni la equidad.
- **Propuesta:** es la mejora que ya está en espera («Copiar repartiendo turnos parejo» sobre las últimas 8 semanas). Conviene hacerla **después** de H-01, que da la base correcta.
- **Complejidad:** media-alta. **Riesgo:** bajo, porque no guarda nada. **Prioridad:** Media.

### H-05 · Una semana vacía corta la continuidad ⏸ descartado por el propietario el 2026-12-09: se deja como está (las semanas vacías son raras; se llenan a mano)

- **Actual:** si la semana anterior no tiene datos, la propuesta sale vacía ([copiarDeAnterior:443](../../src/main/java/com/misgastos/service/ProgramacionService.java#L443)).
- **Propuesta:** buscar la última semana guardada, hasta 4 atrás, e informarlo en pantalla.
- **Complejidad:** baja. **Riesgo:** bajo. **Prioridad:** Media.

### H-06 · Una novedad no quita horas de la liquidación ✅ resuelto el 2026-12-09 con DEC-004 opción A (la novedad prevalece)

- **Actual:** si la grilla mantiene el turno de alguien incapacitado, se pagan sus recargos (RN, HDF…) y, además, se descuentan sus días.
- **Evidencia:** `HorasQuincenaService` no lee novedades (NOM-004).
- **Propuesta:** al aprobar DEC-004, excluir de las horas los días con novedad que quita turno, o bloquear el guardado hasta que se aplique la cobertura.
- **Riesgo:** alto, porque afecta la nómina. **Prioridad:** **Alta**, pendiente de decisión.

### H-07 · No hay comparación entre lo programado y lo trabajado ✅ pestaña «Horas cambiadas» en Nómina (2026-12-09)

- **Propuesta:** un reporte por quincena con las filas cuya hora real difiere del horario del turno y su motivo. Solo lectura.
- **Complejidad:** baja. **Riesgo:** bajo. **Prioridad:** Media.

### H-08 · Se pueden modificar quincenas ya liquidadas 🟡 aviso por fecha implementado el 2026-12-09 (DEC-016); el valor al reimprimir sigue siendo recalculado (DT-005)

- **Propuesta:** advertir, o pedir confirmación con motivo, al guardar o editar una semana que cae en una quincena con comprobante emitido.
- **Complejidad:** media. **Riesgo:** medio. **Prioridad:** **Alta**.

### H-09 · La base no impide tener turno y descanso el mismo día 🟡

- **Actual:** las tablas `programacion` y `descanso` son independientes. Solo `guardarSemana` lo evita, así que el importador de Excel y cualquier escritura directa dependen de esa validación.
- **Propuesta:** dejarlo así y cubrirlo con una prueba de integridad, o crear un trigger en una nueva migración. Esto último requiere aprobación.
- **Prioridad:** Baja.

### H-10 · Faltan pruebas de rotación completa e integración ✅ rotación cubierta por ProgramacionServiceRotacionTest (13 pruebas); falta integración con base

- **Actual:** ya figura en la ficha de Turnos. La sonda confirma que esa falta de pruebas escondía H-01 y H-02.
- **Propuesta:** convertir S1–S6 en pruebas del proyecto y agregar pruebas de cambio de mes y de año, y de quincena con novedad.
- **Prioridad:** **Alta**, junto con H-01.

## 5. Mejoras propuestas: evaluación

| Mejora | Estado hoy | Recomendación |
|---|---|---|
| Generación automática del mes | ⬜ | Después de H-01 y H-04: semana a semana con vista previa. |
| Recomendaciones inteligentes | 🟡 | H-04. |
| Indicador de equidad | ✅ pestaña «Reparto» (2026-12-09) | Panel de solo lectura: turnos T1/T2, domingos y horas por persona en N semanas. Riesgo bajo. |
| Alertas de conflictos | ✅ | Ya existen los avisos. |
| Alertas de personal insuficiente | ✅ | Ya existen («Falta gente», «Falta el refuerzo»). |
| Vista previa de la programación | ✅ | La grilla no se guarda hasta confirmar. |
| Explicación de recomendaciones | 🟡 | El intercambio explica el porqué. Extenderlo a H-04. |
| Control de cambios | 🟡 | Pedir un motivo opcional al guardar la semana. |
| Estados borrador, aprobado y cerrado | ⬜ | Cubrir primero con H-08. |
| Bloqueo de quincenas | ⬜ | H-08. |
| Simulación de nómina | 🟡 | La pantalla Horas de quincena ya calcula sin emitir. |
| Programado contra trabajado | 🟡 | H-07. |
| Panel de estadísticas | ⬜ | Unirlo con el indicador de equidad. |
| Reglas de rotación configurables | ⬜ | Después de H-01 y H-03. |
| Validación de continuidad mensual | 🟡 | H-05, más pruebas de cambio de mes y de año. |

## 6. Orden de atención sugerido

1. **Decisiones tuyas:** H-03 (¿las encargadas son fijas o intercambian?) y la regla de alternancia de H-01.
2. **Corrección:** H-01, H-02 y H-10, con pruebas S1–S6.
3. **Protección de nómina:** H-08, y luego H-06 cuando se decida DEC-004.
4. **Apoyo:** H-05, H-07 y el indicador de equidad.
5. **Recomendaciones:** H-04, que hoy está en espera.
