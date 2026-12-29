# Plan definitivo de intervención — fase 9

El plan contiene **37 tareas** que cubren DT-001 a DT-024. El cierre de la fase 9 corresponde a planificación. Los cambios de producto y las pruebas siguen pendientes de autorización. Referencias de trabajo: [deuda](09_DEUDA_TECNICA.md), [reglas](06_REGLAS_NEGOCIO.md), [decisiones](10_DECISIONES.md), [pruebas](08_PRUEBAS.md) y [clases](03_INDICE_CLASES.md).

## Orden de intervención

P0 protege datos y recuperación; P1 cubre seguridad y exactitud; P2 aborda consistencia y escala; P3 concentra evolución técnica. El esfuerzo y riesgo del cambio se estiman por alcance, sin asignar duraciones ni mejoras numéricas.

| Bloque | P0 | P1 | P2 | P3 | Total | Razón del orden |
|---|---:|---:|---:|---:|---:|---:|---|
| 0 · Preparación y entorno seguro de pruebas | 2 | 0 | 0 | 0 | 2 | Habilita todas las verificaciones con datos sintéticos. |
| 1 · Respaldos, restauración, migraciones e integridad referencial | 7 | 0 | 0 | 0 | 7 | Protege el original y hace reproducible el esquema antes de tocar datos. |
| 2 · Autenticación, autorización, sesiones y protección de información | 0 | 4 | 3 | 0 | 7 | Cierra acceso residual, protege trazas y limita exposición por archivos. |
| 3 · Exactitud funcional de nómina, contadores y cálculos monetarios | 0 | 6 | 2 | 0 | 8 | Fija entradas, precisión, vigencia y atomicidad antes de alterar cálculos. |
| 4 · Mejoras rápidas de bajo riesgo | 0 | 0 | 2 | 1 | 3 | Reduce fallos acotados después de priorizar seguridad e integridad. |
| 5 · Rendimiento, consultas y gestión de recursos | 0 | 0 | 3 | 0 | 3 | Usa medición y regresión para elegir cambios de consulta, memoria y UI. |
| 6 · Refactorización y separación de responsabilidades | 0 | 0 | 5 | 0 | 5 | Reduce acoplamiento una vez conocidos los contratos y límites transaccionales. |
| 7 · Preparación para arquitectura web con PostgreSQL | 0 | 0 | 0 | 2 | 2 | Evalúa compatibilidad futura a partir de contratos estables. |

Los controles de identidad y privacidad pueden avanzar en paralelo al bloque 1 después del aislamiento aplicable. La precedencia la marcan las dependencias de cada tarea. El orden no exige esperar una decisión de nómina para preparar pruebas de respaldo.

## Decisiones y bloqueos

| Decisión | Tareas bloqueadas en su alcance de implementación | Evidencia previa |
|---|---|---|
| DEC-001 · RN/HEN | [TASK-018](#task-018) y emisión histórica [TASK-022](#task-022) | Caso con minutos simultáneos, importes y PDF. |
| DEC-002 · Jornada semanal | [TASK-019](#task-019) y consumo histórico [TASK-022](#task-022) | Tope, lunes de referencia y cambio de vigencia. |
| DEC-003 · Extras festivas | [TASK-019](#task-019) y consumo histórico [TASK-022](#task-022) | Clasificación y pago de un turno que cruza medianoche. |
| DEC-004 · Novedades | [TASK-020](#task-020) y consumo histórico [TASK-022](#task-022) | Ausencias solapadas y turno que permanece en la grilla. |
| DEC-005 · Ingresos/retiros | [TASK-020](#task-020) y consumo histórico [TASK-022](#task-022) | Quincenas parciales y límites inclusivos. |
| DEC-006 · Tarifas intraquincena | [TASK-021](#task-021) y consumo histórico [TASK-022](#task-022) | Corte de tasa y orden del redondeo. |
| DEC-007 · Conservación histórica | [TASK-022](#task-022) | Reimpresión y revisión trazables. |
| DEC-008 · Autoridad de esquema | [TASK-006](#task-006), [TASK-007](#task-007), [TASK-008](#task-008), [TASK-009](#task-009), y DDL de [TASK-022](#task-022) | Línea base y transacciones validadas. Condicional en [TASK-013](#task-013) si requiere DDL. |
| DEC-009 · Respaldo y restauración | [TASK-003](#task-003), [TASK-004](#task-004), [TASK-005](#task-005) | Instantánea, confirmación, sustitución y recuperación aprobadas. |
| DEC-010 · Precisión de billeteros | [TASK-023](#task-023); alcance monetario de [TASK-029](#task-029) y [TASK-035](#task-035) | Conciliación diario/mensual, fracciones y negativos. |

- **Sin decisión funcional adicional:** preflight y fixtures; revocación bajo contrato vigente; corrección de POI, estado exportable, cierre de recursos y limpieza verificada. Sus dependencias y autorización de cambios siguen vigentes.
- **Aprobación funcional u operativa:** las DEC del cuadro y las políticas indicadas por tarea de autorización, revocación, retención, importación, papelera o histórico. La caracterización puede preceder a la decisión. Cualquier ajuste de reglas espera aprobación.
- **Validación jurídica independiente:** [TASK-018](#task-018)–[TASK-022](#task-022) cuando se aprueben criterios de nómina con efectos legales, incluidos tratamiento horario, extras, días y tarifas. Este plan no establece cumplimiento.
- **Medición previa:** [TASK-028](#task-028)–[TASK-030](#task-030), [TASK-032](#task-032) y [TASK-033](#task-033). Comparar contra la misma carga sintética y conservar resultados de referencia.
- **Correcciones previas:** sustitución recuperable [TASK-005](#task-005) antes de cambios irreversibles de esquema; autorización [TASK-011](#task-011) antes de mutaciones masivas; aislamiento [TASK-001](#task-001) antes de toda ejecución. Desde 2026-12-08 el propietario sustituye este requisito por el uso exclusivo de bases de prueba en las rutas indicadas en TASK-001.

## Backlog

Los ID son estables. Las dependencias son precedencias de ejecución. Las secciones indicadas en **Documentación** son actualizaciones futuras asociadas a la implementación; esta fase solo modifica los dos Markdown autorizados.

## Bloque 0 — Preparación y entorno seguro de pruebas

### TASK-001

**Sellar el entorno de pruebas.** P0 · esfuerzo medio · riesgo bajo con preflight obligatorio · **Despriorizada por decisión del propietario (2026-12-08).** Abierta, sin implementar.

- **Despriorización:** el propietario trabaja solo con bases de prueba y decidió no priorizar el preflight. Rutas vigentes verificadas en el código: la aplicación abre `%USERPROFILE%\MisGastos\misgastos.db` ([MisGastosLauncher:106](../../src/main/java/com/misgastos/MisGastosLauncher.java#L106)); las pruebas de Spring usan `misgastos.db` en la raíz del proyecto ([application.properties:1](../../src/main/resources/application.properties#L1)). Condición: ambas rutas deben contener solo datos de prueba. Si alguna recibe datos reales, se reactiva la prioridad P0. DT-001–003 siguen abiertos.

- **Objetivo y cambio:** Resolver raíz, URL JDBC, plantilla, respaldos y destinos a un directorio temporal exclusivo; verificar rutas canónicas y rechazar cualquier acceso fuera del aislamiento antes de inicializar Spring o JDBC.
- **Deuda y módulos:** [DT-001](09_DEUDA_TECNICA.md#dt-001), [DT-002](09_DEUDA_TECNICA.md#dt-002), [DT-003](09_DEUDA_TECNICA.md#dt-003). Infraestructura y persistencia.
- **Archivos y métodos:** [MisGastosLauncher:104](../../src/main/java/com/misgastos/MisGastosLauncher.java#L104) · [MisGastosApplication:54](../../src/main/java/com/misgastos/MisGastosApplication.java#L54) · [SQLiteConfig:17](../../src/main/java/com/misgastos/config/SQLiteConfig.java#L17).
- **Reglas a conservar:** SEG-005. **Decisiones:** sin decisión adicional identificada. **Precedencias:** Ninguna.
- **Aceptación:** Todas las rutas efectivas quedan dentro del sandbox sintético y los intentos de usar valores reales, ambiguos o redirigidos fallan antes de abrir una conexión.
- **Pruebas:** Preflight positivo y negativos de omisión, enlace/ruta externa, pendiente y configuración heredada.
- **Rollback:** Retirar solo los cambios de harness autorizados; bajo fallo conservar pruebas deshabilitadas.
- **Documentación:** [08](08_PRUEBAS.md), [04](04_BASE_DATOS.md), [05](05_MIGRACIONES.md).

### TASK-002

**Registrar línea base y fixtures sintéticos.** P0 · esfuerzo medio · riesgo bajo · Pendiente de dependencias y autorización.

- **Objetivo y cambio:** Registrar HEAD, cambios preexistentes y mapa de fixtures. Diseñar SQLite sintética vacía, V1, versiones intermedias, WAL, FK inválida y volúmenes controlados. Registrar salidas actuales relevantes sin convertirlas en requisitos.
- **Deuda y módulos:** [DT-001](09_DEUDA_TECNICA.md#dt-001), [DT-002](09_DEUDA_TECNICA.md#dt-002), [DT-003](09_DEUDA_TECNICA.md#dt-003), [DT-010](09_DEUDA_TECNICA.md#dt-010). Infraestructura y pruebas.
- **Archivos y métodos:** [MisGastosLauncher:104](../../src/main/java/com/misgastos/MisGastosLauncher.java#L104) · [MigracionesBase:35](../../src/main/java/com/misgastos/MigracionesBase.java#L35).
- **Reglas a conservar:** SEG-005, NOM-006, CON-004. **Decisiones:** sin decisión adicional identificada. **Precedencias:** [TASK-001](#task-001).
- **Aceptación:** Fixture identificable, repetible, sin datos reales, y evidencia asociada a HEAD más estado local; ejecutar captura solo con autorización y preflight aprobado.
- **Pruebas:** Creación repetible y control de origen; revisar que cada fixture es desechable.
- **Rollback:** Restaurar los artefactos de línea base del trabajo, sin tocar cambios ajenos.
- **Documentación:** [08](08_PRUEBAS.md), [12](12_ESTADO_AUDITORIA.md).

## Bloque 1 — Respaldos, restauración, migraciones e integridad referencial

### TASK-003

**Obtener instantáneas consistentes.** P0 · esfuerzo medio · riesgo alto · **Implementada (2026-12-08), pendiente de verificación manual.** DEC-009 aprobada; fase 1.

- **Avance:** nueva utilidad [CopiaBaseDatos](../../src/main/java/com/misgastos/service/CopiaBaseDatos.java) (`VACUUM INTO` + `quick_check` + tabla `usuarios`; borra la copia y lanza excepción si falla). La usan el respaldo diario y el previo a importar de `MisGastosLauncher`, «Exportar copia» de `RespaldoController` y `TurnosRespaldoService`. Se retiró la copia directa del archivo como alternativa en las dos rutas que la tenían. La validación de «Importar copia» delega en la misma utilidad, con los mismos mensajes. [CopiaBaseDatosTest](../../src/test/java/com/misgastos/service/CopiaBaseDatosTest.java) 6/6 con bases sintéticas en WAL; demuestra que la copia directa anterior omitía lo pendiente en el `-wal`. Sin fixture de TASK-002 (TASK-001 despriorizada). Pendiente: verificación manual de arranque, exportación e importación de turnos; retención sin cambios.

- **Objetivo y cambio:** Unificar la generación de instantáneas consistentes y retirar el fallback a copia cruda en las rutas con posible WAL. Informar fallos y diferenciar éxito de archivo parcial.
- **Deuda y módulos:** [DT-001](09_DEUDA_TECNICA.md#dt-001). Respaldos y turnos.
- **Archivos y métodos:** [RespaldoController:329](../../src/main/java/com/misgastos/controller/RespaldoController.java#L329) · [TurnosRespaldoService:44](../../src/main/java/com/misgastos/service/TurnosRespaldoService.java#L44) · [MisGastosLauncher:154](../../src/main/java/com/misgastos/MisGastosLauncher.java#L154) · [MisGastosLauncher:202](../../src/main/java/com/misgastos/MisGastosLauncher.java#L202).
- **Reglas a conservar:** SEG-005. **Decisiones:** DEC-009. **Precedencias:** [TASK-002](#task-002).
- **Aceptación:** Una copia publicada supera validación de integridad y conserva las transacciones confirmadas del fixture; si falla no se anuncia éxito.
- **Pruebas:** WAL con cambios confirmados, destino inaccesible, excepción y retención.
- **Rollback:** Replegar el cambio de código sin activar la ruta insegura; conservar y verificar copia anterior.
- **Documentación:** [04](04_BASE_DATOS.md), [05](05_MIGRACIONES.md), [08](08_PRUEBAS.md), [modulos/SEGURIDAD](modulos/SEGURIDAD.md).

### TASK-004

**Preparar y confirmar restauraciones.** P0 · esfuerzo medio · riesgo medio · **En progreso (2026-12-08).** DEC-009 fase 2.

- **Avance:** `MisGastosLauncher.aplicarImportacionPendiente` vuelve a validar la copia con `CopiaBaseDatos.validar` justo antes de aplicarla; si falla, la aparta como `importacion-rechazada.db` y no toca la base. La separación entre candidato (`importacion-pendiente.db`) y operación aplicada ya existía. La versión del esquema se valida con `CopiaBaseDatos.validarParaRestaurar` frente a `MigracionesBase.ultimaVersion` al elegir la copia y al aplicarla; una copia de un programa más nuevo se rechaza (ampliación de DEC-009 aprobada). Pendiente: validación de FK (riesgo de rechazar bases con huérfanos, DT-008) y verificación manual. Pruebas en [MisGastosLauncherImportacionTest](../../src/test/java/com/misgastos/MisGastosLauncherImportacionTest.java).

- **Objetivo y cambio:** Separar candidato temporal de operación confirmada. Validar identidad del esquema, versión, integridad y FK; volver a comprobar el candidato antes de usarlo.
- **Deuda y módulos:** [DT-001](09_DEUDA_TECNICA.md#dt-001), [DT-007](09_DEUDA_TECNICA.md#dt-007). Respaldos y persistencia.
- **Archivos y métodos:** [RespaldoController:341](../../src/main/java/com/misgastos/controller/RespaldoController.java#L341) · [RespaldoController:431](../../src/main/java/com/misgastos/controller/RespaldoController.java#L431) · [MisGastosLauncher:257](../../src/main/java/com/misgastos/MisGastosLauncher.java#L257).
- **Reglas a conservar:** SEG-005. **Decisiones:** DEC-009. **Precedencias:** [TASK-002](#task-002).
- **Aceptación:** Cancelar o interrumpir antes de confirmar deja cero restauraciones activables. Una copia incompatible queda rechazada sin modificar la base destino.
- **Pruebas:** Interrupción en preparación; versión futura, archivo incompleto y FK inválidas.
- **Rollback:** Desactivar activación de pendientes nuevos; conservar original y candidatos para diagnóstico autorizado.
- **Documentación:** [04](04_BASE_DATOS.md), [05](05_MIGRACIONES.md), [08](08_PRUEBAS.md), [modulos/SEGURIDAD](modulos/SEGURIDAD.md).

### TASK-005

**Activar y recuperar una restauración.** P0 · esfuerzo alto · riesgo alto · **Implementada (2026-12-08), pendiente de verificación manual.** DEC-009 fases 2 y 3.

- **Avance:** antes de reemplazar, `CopiaBaseDatos.consolidarWal` pasa el `-wal` a la base actual (`wal_checkpoint(TRUNCATE)`) y aborta si la base está en uso o quedan cambios; solo entonces se quitan los auxiliares y se reemplaza con `ATOMIC_MOVE`. Un fallo antes del reemplazo deja la base actual intacta y la importación pendiente para el siguiente arranque. Fase 3: antes del reemplazo se escribe `restauracion-sin-confirmar.txt` con la ruta de la copia previa; `MisGastosApplication` la borra (`confirmarRestauracion`) cuando la ventana de login ya se mostró. Si al arrancar sigue la marca, o si las migraciones fallan sobre la base recién restaurada, `revertirRestauracionSinConfirmar` valida la copia previa, aparta la base restaurada como `restauracion-fallida.db` y vuelve a la anterior con `ATOMIC_MOVE`. Los rechazos, fallos y reversiones dejan un aviso que se muestra en pantalla una sola vez. Acceso exclusivo: antes de preparar la base, `MisGastosLauncher.tomarBloqueo` toma un bloqueo de archivo sobre `MisGastos\misgastos.lock`; si otra instancia lo tiene, se muestra «MisGastos ya está abierto» y se sale sin tocar la base. Si el bloqueo no se puede usar, se sigue como antes y se registra. Pruebas en [MisGastosLauncherBloqueoTest](../../src/test/java/com/misgastos/MisGastosLauncherBloqueoTest.java). Pendiente: verificación manual y prueba de interrupción real. Ejecutar desde `MisGastosApplication.main` (IDE) omite el launcher y el bloqueo.

- **Objetivo y cambio:** Garantizar acceso exclusivo, preparar sustitución recuperable, preservar original y archivos auxiliares hasta validar activación y migración; definir qué hacer si no se puede asegurar sustitución atómica.
- **Deuda y módulos:** [DT-001](09_DEUDA_TECNICA.md#dt-001), [DT-002](09_DEUDA_TECNICA.md#dt-002), [DT-003](09_DEUDA_TECNICA.md#dt-003). Respaldos y persistencia.
- **Archivos y métodos:** [MisGastosLauncher:202](../../src/main/java/com/misgastos/MisGastosLauncher.java#L202) · [MisGastosLauncher:257](../../src/main/java/com/misgastos/MisGastosLauncher.java#L257).
- **Reglas a conservar:** SEG-005. **Decisiones:** DEC-009. **Precedencias:** [TASK-003](#task-003), [TASK-004](#task-004).
- **Aceptación:** En cada fallo inyectado se puede reabrir el original intacto o la copia validada; nunca se publica éxito antes de verificar.
- **Pruebas:** Interrupciones en cada transición, fallo de movimiento, WAL/SHM y migración posterior fallida.
- **Rollback:** Volver mediante el protocolo a la instantánea original validada; no ejecutar un downgrade sobre una base ya migrada.
- **Documentación:** [04](04_BASE_DATOS.md), [05](05_MIGRACIONES.md), [08](08_PRUEBAS.md), [modulos/SEGURIDAD](modulos/SEGURIDAD.md).

### TASK-006

**Verificar historial y ejecución de migraciones.** P0 · esfuerzo alto · riesgo alto · Pendiente de dependencias y aprobación aplicable.

- **Objetivo y cambio:** Validar versiones esperadas, huella de scripts y esquema de adopción. Reemplazar división frágil o delimitar un formato verificable; validar columnas existentes en vez de confiar en el mensaje del driver.
- **Deuda y módulos:** [DT-002](09_DEUDA_TECNICA.md#dt-002), [DT-007](09_DEUDA_TECNICA.md#dt-007). Persistencia.
- **Archivos y métodos:** [MigracionesBase:35](../../src/main/java/com/misgastos/MigracionesBase.java#L35) · [MigracionesBase:75](../../src/main/java/com/misgastos/MigracionesBase.java#L75) · [MigracionesBase:106](../../src/main/java/com/misgastos/MigracionesBase.java#L106) · [MigracionesBase:161](../../src/main/java/com/misgastos/MigracionesBase.java#L161).
- **Reglas a conservar:** SEG-005. **Decisiones:** DEC-008. **Precedencias:** [TASK-002](#task-002).
- **Aceptación:** Historial inválido o futuro se rechaza con diagnóstico; un fallo no deja DDL ni versión parcialmente confirmados. Scripts distribuidos se conservan.
- **Pruebas:** Hueco, hash distinto, columna incompatible, literal con separador, fallo intermedio y reintento.
- **Rollback:** Si falla una migración aplicada, preservar evidencia y volver por instantánea validada, sin editar scripts históricos.
- **Documentación:** [04](04_BASE_DATOS.md), [05](05_MIGRACIONES.md), [08](08_PRUEBAS.md).

### TASK-007

**Construir una línea base explícita.** P0 · esfuerzo alto · riesgo alto · **En progreso (2026-12-08).** DEC-008 pasos 1 y 2.

Hecho: [V18](../../src/main/resources/db/migraciones/V18.sql) con seis columnas que solo creaba Hibernate y [EsquemaMigracionesTest](../../src/test/java/com/misgastos/EsquemaMigracionesTest.java), que compara plantilla + migraciones con las entidades y comprueba V18 sobre una base que ya tenía las columnas. La plantilla se corrigió con `gastos.fecha_eliminacion` y `gastos.nombre_persona` (una instalación limpia fallaba en V7). Pendiente: comparar restricciones e índices, probar actualizaciones desde bases antiguas reales (copias) y la aprobación de `validate`.

- **Objetivo y cambio:** Definir esquema versionado de instalación y actualizaciones aditivas para las brechas entre JPA y SQL. Comparar catálogos, columnas, restricciones e índices sin depender de ddl-auto para suplirlos.
- **Deuda y módulos:** [DT-002](09_DEUDA_TECNICA.md#dt-002). Persistencia.
- **Archivos y métodos:** [MigracionesBase:49](../../src/main/java/com/misgastos/MigracionesBase.java#L49) · [Cliente:23](../../src/main/java/com/misgastos/model/Cliente.java#L23) · [Empleado:38](../../src/main/java/com/misgastos/model/Empleado.java#L38).
- **Reglas a conservar:** SEG-005, CLI-001, TUR-001. **Decisiones:** DEC-008. **Precedencias:** [TASK-005](#task-005), [TASK-006](#task-006).
- **Aceptación:** Instalación limpia y actualización desde fixtures antiguos llegan al mismo contrato esperado; se preservan filas e IDs.
- **Pruebas:** Comparación de metadatos, V1 parcial, ejecución repetida, nulos y columnas nuevas.
- **Rollback:** Retener instalador y snapshot anterior; restauración verificable o migración correctiva aprobada.
- **Documentación:** [04](04_BASE_DATOS.md), [05](05_MIGRACIONES.md), [08](08_PRUEBAS.md).

### TASK-008

**Verificar FK en todas las rutas.** P0 · esfuerzo medio · riesgo alto · Pendiente de dependencias y aprobación aplicable.

- **Objetivo y cambio:** Definir política para cada conexión y reconstrucción, revisar orden V6/V8, validar integridad antes de confirmar y reportar huérfanos sin borrado automático.
- **Deuda y módulos:** [DT-003](09_DEUDA_TECNICA.md#dt-003), [DT-002](09_DEUDA_TECNICA.md#dt-002). Persistencia.
- **Archivos y métodos:** [SQLiteConfig:17](../../src/main/java/com/misgastos/config/SQLiteConfig.java#L17) · [MigracionesBase:35](../../src/main/java/com/misgastos/MigracionesBase.java#L35) · [MisGastosLauncher:137](../../src/main/java/com/misgastos/MisGastosLauncher.java#L137).
- **Reglas a conservar:** SEG-005, CON-001, TUR-004. **Decisiones:** DEC-008. **Precedencias:** [TASK-005](#task-005), [TASK-006](#task-006).
- **Aceptación:** FK comprobables en las rutas de operación y migración, y anomalías bloquean según política aprobada sin pérdida de filas.
- **Pruebas:** Conexión del pool, conexión auxiliar, huérfanos, reconstrucción y rollback.
- **Rollback:** Restaurar fixture o snapshot previo si la verificación aborta; sin relajación silenciosa de restricciones.
- **Documentación:** [04](04_BASE_DATOS.md), [05](05_MIGRACIONES.md), [08](08_PRUEBAS.md).

### TASK-009

**Retirar la generación paralela del esquema.** P0 · esfuerzo medio · riesgo alto · Pendiente de dependencias y aprobación aplicable.

- **Objetivo y cambio:** Conservar un escritor versionado. Pasar Hibernate a validación si se demuestra compatible con SQLite, o desactivar DDL según decisión; alinear SQL init con ese contrato. Mantener la siembra como caso separado.
- **Deuda y módulos:** [DT-002](09_DEUDA_TECNICA.md#dt-002), [DT-003](09_DEUDA_TECNICA.md#dt-003). Persistencia y arranque.
- **Archivos y métodos:** [MigracionesBase:49](../../src/main/java/com/misgastos/MigracionesBase.java#L49) · [DataInitializer:20](../../src/main/java/com/misgastos/config/DataInitializer.java#L20) · [MisGastosLauncher:137](../../src/main/java/com/misgastos/MisGastosLauncher.java#L137).
- **Reglas a conservar:** SEG-005. **Decisiones:** DEC-008. **Precedencias:** [TASK-007](#task-007), [TASK-008](#task-008).
- **Aceptación:** Toda instalación representativa arranca y valida sin escrituras DDL ajenas al mecanismo aprobado.
- **Pruebas:** Instalación limpia, actualización, base incompatible y ausencia de plantilla. Avance 2026-12-13: instalación limpia ([EsquemaMigracionesTest](../../src/test/java/com/misgastos/EsquemaMigracionesTest.java) y `contextLoads`) y actualización desde cada versión ([MigracionesActualizacionTest](../../src/test/java/com/misgastos/MigracionesActualizacionTest.java)) cubiertas; la tarea sigue abierta (falta retirar el DDL de Hibernate, DEC-008 3b).
- **Rollback:** Revertir el cambio de despliegue antes de abrir datos incompatibles; restaurar snapshot respaldado ante fallo.
- **Documentación:** [04](04_BASE_DATOS.md), [05](05_MIGRACIONES.md), [08](08_PRUEBAS.md).

## Bloque 2 — Autenticación, autorización, sesiones y protección de información

### TASK-010

**Revalidar y revocar sesiones recordadas.** P1 · esfuerzo medio · riesgo medio · **Completada (2026-12-08).** Verificada manualmente por el propietario. Política aprobada ([DEC-011](10_DECISIONES.md#dec-011--revocación-de-sesiones-recordadas)).

- **Avance:** `LoginController.verificarSesionGuardada` exige cuenta existente y activa; si no, elimina la sesión y muestra el login. `SesionRecordadaService.revocarSesiones` borra las sesiones del usuario solo en BD. `UsuarioService` revoca al desactivar, al cambiar contraseña y antes de eliminar (una eliminación fallida revierte la revocación). Pruebas: [UsuarioServiceSesionesTest](../../src/test/java/com/misgastos/service/UsuarioServiceSesionesTest.java), 6/6. Sin prueba automática del arranque de `LoginController` (requiere JavaFX); el propietario confirmó en la aplicación que una sesión recordada revocada vuelve a pedir el login.

- **Objetivo y cambio:** Comprobar cuenta activa en recuperación, revocar al desactivar o cambiar credencial y limpiar estado local según resultado.
- **Deuda y módulos:** [DT-015](09_DEUDA_TECNICA.md#dt-015), [DT-008](09_DEUDA_TECNICA.md#dt-008). Seguridad.
- **Archivos y métodos:** [LoginController:483](../../src/main/java/com/misgastos/controller/LoginController.java#L483) · [SesionRecordadaService:51](../../src/main/java/com/misgastos/service/SesionRecordadaService.java#L51) · [UsuarioService:157](../../src/main/java/com/misgastos/service/UsuarioService.java#L157).
- **Reglas a conservar:** SEG-002. **Decisiones:** sin decisión adicional identificada. **Precedencias:** [TASK-001](#task-001).
- **Aceptación:** Una sesión anterior no abre la UI tras desactivación, borrado, caducidad o cambio de contraseña; sesión válida continúa.
- **Pruebas:** Matriz de cuentas y sesiones sintéticas, reactivación y cierre.
- **Rollback:** Revertir implementación con expiración de sesiones emitidas en el cambio si es necesario; mantener las cuentas.
- **Documentación:** [06](06_REGLAS_NEGOCIO.md), [08](08_PRUEBAS.md), [modulos/SEGURIDAD](modulos/SEGURIDAD.md).

### TASK-011

**Autorizar las operaciones sensibles en servicio.** P1 · esfuerzo alto · riesgo alto · En curso: hecho en código el 2026-12-28 ([DEC-075](10_DECISIONES.md)), con pruebas por rol, sin sesión y cuenta inactiva. Falta la revisión del propietario en la app.

- **Objetivo y cambio:** Derivar el actor de la sesión activa; aplicar denegación en el servicio y encapsular borrado masivo de clientes con auditoría.
- **Deuda y módulos:** [DT-016](09_DEUDA_TECNICA.md#dt-016), [DT-009](09_DEUDA_TECNICA.md#dt-009). Seguridad, clientes, gastos, turnos y contadores.
- **Archivos y métodos:** [UsuarioService:37](../../src/main/java/com/misgastos/service/UsuarioService.java#L37) · [ClientesController:961](../../src/main/java/com/misgastos/controller/ClientesController.java#L961) · [GastoService:388](../../src/main/java/com/misgastos/service/GastoService.java#L388) · [LecturasBorradoService:82](../../src/main/java/com/misgastos/service/LecturasBorradoService.java#L82) · [TurnosBorradoService:76](../../src/main/java/com/misgastos/service/TurnosBorradoService.java#L76).
- **Reglas a conservar:** SEG-001–003, GAS-005, CLI-003. **Decisiones:** Matriz operativa si difiere de los permisos vigentes. **Precedencias:** [TASK-010](#task-010).
- **Aceptación:** Invocaciones sin actor válido o permiso no mutan estado. Las permitidas respetan alcance y se auditan.
- **Pruebas:** Invocar UI y servicios para los roles previstos, cuenta desactivada y cancelaciones.
- **Rollback:** Revertir adaptadores manteniendo denegación segura; recuperar cambios de prueba desde fixtures.
- **Documentación:** [06](06_REGLAS_NEGOCIO.md), [08](08_PRUEBAS.md), [modulos/SEGURIDAD](modulos/SEGURIDAD.md), [modulos/CLIENTES](modulos/CLIENTES.md).

### TASK-012

**Minimizar datos sensibles en registros y archivos.** P1 · esfuerzo medio · riesgo medio · En curso: registros ([DEC-024](10_DECISIONES.md)), recuerdo de sesión y revisión de permisos ([DEC-026](10_DECISIONES.md)) hechos el 2026-12-10. Falta verificar en el programa real con dos cuentas de Windows; los permisos solo se informan, no se corrigen.

- **Objetivo y cambio:** Redactar logs en origen, revisar perfiles y destinos locales, permisos de archivos y almacenamiento del recuerdo de sesión.
- **Deuda y módulos:** [DT-008](09_DEUDA_TECNICA.md#dt-008). Seguridad, gastos y nómina.
- **Archivos y métodos:** [HorasQuincenaService:247](../../src/main/java/com/misgastos/service/HorasQuincenaService.java#L247) · [GastoService:350](../../src/main/java/com/misgastos/service/GastoService.java#L350) · [SesionRecordadaService:102](../../src/main/java/com/misgastos/service/SesionRecordadaService.java#L102).
- **Reglas a conservar:** SEG-002/003, NOM-010. **Decisiones:** Política operativa de retención y ACL. **Precedencias:** [TASK-001](#task-001).
- **Aceptación:** Logs normales/dev y errores omiten los datos sensibles sintéticos; usuario local no autorizado no abre artefactos protegidos.
- **Pruebas:** Captura con marcadores sintéticos en ambos perfiles y verificación de ACL.
- **Rollback:** Replegar cambios de presentación de logs sin reintroducir campos sensibles; preservar ACL verificadas.
- **Documentación:** [08](08_PRUEBAS.md), [modulos/SEGURIDAD](modulos/SEGURIDAD.md), [modulos/NOMINA](modulos/NOMINA.md).

### TASK-013

**Corregir el aprovisionamiento privilegiado heredado.** P1 · esfuerzo medio · riesgo alto · Pendiente de dependencias y aprobación aplicable.

- **Objetivo y cambio:** Definir y probar una ruta de alta o rotación independiente. Aplicar cambios mediante operación actual o migración nueva autorizada, conservando V5 distribuida.
- **Deuda y módulos:** [DT-008](09_DEUDA_TECNICA.md#dt-008). Seguridad y persistencia.
- **Archivos y métodos:** [MigracionesBase:35](../../src/main/java/com/misgastos/MigracionesBase.java#L35) · [UsuarioService:54](../../src/main/java/com/misgastos/service/UsuarioService.java#L54).
- **Reglas a conservar:** SEG-001/002. **Decisiones:** Procedimiento de alta y recuperación privilegiada; DEC-008 si requiere nueva migración. **Precedencias:** [TASK-006](#task-006), [TASK-010](#task-010).
- **Aceptación:** Cuenta privilegiada operable con credencial independiente y sesiones antiguas revocadas según política; conserva trazabilidad.
- **Pruebas:** Instalación de ensayo antigua y nueva, expiración y recuperación ante error.
- **Rollback:** Revertir despliegue mediante cuenta de recuperación autorizada y snapshot verificado; evitar reactivar credenciales compartidas.
- **Documentación:** [05](05_MIGRACIONES.md), [08](08_PRUEBAS.md), [modulos/SEGURIDAD](modulos/SEGURIDAD.md).

### TASK-014

**Limitar intentos de autenticación.** P2 · esfuerzo medio · riesgo medio · Pendiente de dependencias y aprobación aplicable.

- **Objetivo y cambio:** Aplicar espera o límite moderado al flujo común con mensajes coherentes y recuperación documentada.
- **Deuda y módulos:** [DT-019](09_DEUDA_TECNICA.md#dt-019). Seguridad.
- **Archivos y métodos:** [LoginController:499](../../src/main/java/com/misgastos/controller/LoginController.java#L499) · [UsuarioService:275](../../src/main/java/com/misgastos/service/UsuarioService.java#L275).
- **Reglas a conservar:** SEG-002. **Decisiones:** Umbral y recuperación operativa. **Precedencias:** [TASK-010](#task-010).
- **Aceptación:** Fallos consecutivos activan la política; una cuenta legítima se recupera conforme al límite acordado.
- **Pruebas:** Cuentas sintéticas existentes e inexistentes, intentos repetidos y recuperación.
- **Rollback:** Volver a la política anterior en una ventana acordada manteniendo cuenta activa y revocación.
- **Documentación:** [08](08_PRUEBAS.md), [modulos/SEGURIDAD](modulos/SEGURIDAD.md).

### TASK-015

**Validar la dependencia efectiva de Excel.** P2 · esfuerzo medio · riesgo medio · **Implementada y verificada manualmente (2026-12-08); abierta.** Versión elegida por el propietario.

- **Avance:** `poi-ooxml` pasa de 5.2.5 a 6.0.0 (corrige CVE-2025-31672 desde 5.4.0). Árbol efectivo verificado con `dependency:tree`: poi, poi-ooxml y poi-ooxml-lite 6.0.0 alineados; xmlbeans 5.4.1, commons-compress 1.28.0, commons-io 2.22.0 y log4j-api 2.25.5. Compila sin errores ni avisos de obsolescencia; las pruebas de Excel (`TurnosImportServiceTest`, `TurnosExportServiceTest`, `ExcelEstiloTest`) pasan. El propietario verificó manualmente importaciones y exportaciones de Excel en la aplicación. Pendiente: fixture sintético con entradas ZIP duplicadas para demostrar el rechazo y regenerar el paquete distribuido.

- **Objetivo y cambio:** Verificar artefacto efectivo y transitivas; proponer versión POI mantenida y corregida, probando compatibilidad antes de distribuir.
- **Deuda y módulos:** [DT-018](09_DEUDA_TECNICA.md#dt-018). Importaciones y construcción.
- **Archivos y métodos:** [pom.xml:77](../../pom.xml#L77) · [ClienteImportService:56](../../src/main/java/com/misgastos/service/ClienteImportService.java#L56).
- **Reglas a conservar:** CLI-004, TUR-008, CON-005. **Decisiones:** sin decisión adicional identificada. **Precedencias:** [TASK-001](#task-001).
- **Aceptación:** Paquete de prueba usa módulos POI alineados; rechaza archivo ambiguo antes de persistir y acepta libros válidos.
- **Pruebas:** Fixtures sintéticos de rechazo y regresión en cada importador.
- **Rollback:** Retirar candidato de distribución; si se retorna a paquete afectado mantener bloqueada la importación externa según política.
- **Documentación:** [01](01_CONTEXTO_PROYECTO.md), [08](08_PRUEBAS.md), [modulos/SEGURIDAD](modulos/SEGURIDAD.md).

### TASK-016

**Acotar importaciones de archivos.** P2 · esfuerzo medio · riesgo medio · Pendiente de dependencias y aprobación aplicable.

- **Objetivo y cambio:** Validar formato y tamaño, limitar filas/tiempo de análisis y distinguir previsualización de aplicación. Conservar semántica de parcialidad de cada importador.
- **Deuda y módulos:** [DT-017](09_DEUDA_TECNICA.md#dt-017). Clientes, contadores, turnos y máquinas.
- **Archivos y métodos:** [ClienteImportService:54](../../src/main/java/com/misgastos/service/ClienteImportService.java#L54) · [ContadoresImportService:79](../../src/main/java/com/misgastos/service/ContadoresImportService.java#L79) · [TurnosImportService:111](../../src/main/java/com/misgastos/service/TurnosImportService.java#L111) · [MaquinaImportService:59](../../src/main/java/com/misgastos/service/MaquinaImportService.java#L59).
- **Reglas a conservar:** CLI-004, TUR-008, CON-005. **Decisiones:** Límites y parcialidad operativa si cambian contratos. **Precedencias:** [TASK-015](#task-015).
- **Aceptación:** Archivo inválido o fuera de límites no escribe; el resultado parcial permite localizar qué filas se aplicaron.
- **Pruebas:** Libros válidos, truncados, sobredimensionados y fallo simulado en una fila.
- **Rollback:** Retirar configuración nueva con autorización y conservar bloqueo ante archivos ambiguos; restaurar datos solo mediante mecanismo aprobado.
- **Documentación:** [08](08_PRUEBAS.md), [modulos/CLIENTES](modulos/CLIENTES.md), [modulos/CONTADORES](modulos/CONTADORES.md), [modulos/TURNOS](modulos/TURNOS.md).

## Bloque 3 — Exactitud funcional de nómina, contadores y cálculos monetarios

### TASK-017

**Hacer atómica la edición de lectura y denominación.** P1 · esfuerzo medio · riesgo medio · **Implementada 2026-12-11 ([DEC-039](10_DECISIONES.md)); abierta hasta la verificación en el programa.** Evidencia: `LecturaServiceTransaccionTest` (4) y `LecturaServiceEdicionTest` (9). El registro de cambios coherente se verificó solo por revisión estática.

- **Objetivo y cambio:** Unificar la edición compuesta en una transacción de servicio. Conservar criterios de sincronización de copia y validaciones de vecinas.
- **Deuda y módulos:** [DT-021](09_DEUDA_TECNICA.md#dt-021). Contadores.
- **Archivos y métodos:** [ContadoresController:785](../../src/main/java/com/misgastos/controller/ContadoresController.java#L785) · [LecturaService:21](../../src/main/java/com/misgastos/service/LecturaService.java#L21) · [LecturaService:343](../../src/main/java/com/misgastos/service/LecturaService.java#L343).
- **Reglas a conservar:** CON-003/004, SEG-003. **Decisiones:** Confirmar contrato de edición y auditoría. **Precedencias:** [TASK-001](#task-001).
- **Aceptación:** Fallo en la segunda operación revierte ambas y conserva copia e historial coherentes.
- **Pruebas:** Fallo inyectado, copia de cierre y delta posterior.
- **Rollback:** Revertir solo el caso de uso y preservar el snapshot de la base de ensayo.
- **Documentación:** [08](08_PRUEBAS.md), [modulos/CONTADORES](modulos/CONTADORES.md).

### TASK-018

**Alinear minutos e importes RN/HEN.** P1 · esfuerzo bajo · riesgo alto · Pendiente de dependencias y aprobación aplicable.

- **Objetivo y cambio:** Capturar el comportamiento actual. Aplicar la política aprobada al ensamblaje y reflejarla en el PDF sin mover el redondeo por concepto salvo decisión explícita.
- **Deuda y módulos:** [DT-004](09_DEUDA_TECNICA.md#dt-004). Nómina.
- **Archivos y métodos:** [ReciboService:77](../../src/main/java/com/misgastos/service/ReciboService.java#L77) · [CalculadoraRecibo:72](../../src/main/java/com/misgastos/service/CalculadoraRecibo.java#L72) · [ReciboPdf:134](../../src/main/java/com/misgastos/service/diseno/ReciboPdf.java#L134).
- **Reglas a conservar:** NOM-003/006/007/010. **Decisiones:** DEC-001. **Precedencias:** [TASK-002](#task-002).
- **Aceptación:** Minutos, devengado, deducciones y PDF coinciden con ejemplos aprobados de RN/HEN.
- **Pruebas:** Regresión integrada con RN y HEN, más caso sin HEN.
- **Rollback:** Revertir cambio específico y conservar salidas emitidas e historial.
- **Documentación:** [06](06_REGLAS_NEGOCIO.md), [08](08_PRUEBAS.md), [modulos/NOMINA](modulos/NOMINA.md).

### TASK-019

**Resolver tope semanal y extras festivas.** P1 · esfuerzo medio · riesgo alto · Pendiente de dependencias y aprobación aplicable.

- **Objetivo y cambio:** Caracterizar límites y exceso pendiente, resolver fuente de jornada y clasificación festiva según vigencia y política aprobadas.
- **Deuda y módulos:** [DT-006](09_DEUDA_TECNICA.md#dt-006). Nómina y turnos.
- **Archivos y métodos:** [HorasQuincenaService:63](../../src/main/java/com/misgastos/service/HorasQuincenaService.java#L63) · [HorasQuincenaService:121](../../src/main/java/com/misgastos/service/HorasQuincenaService.java#L121) · [HorasQuincenaService:226](../../src/main/java/com/misgastos/service/HorasQuincenaService.java#L226).
- **Reglas a conservar:** NOM-002/003/008. **Decisiones:** DEC-002, DEC-003. **Precedencias:** [TASK-002](#task-002).
- **Aceptación:** Cada minuto queda clasificado según casos de corte y el parámetro tiene el efecto acordado.
- **Pruebas:** Cambio en mitad de semana, turno nocturno festivo y exceso no asignable por tope diario.
- **Avance 2026-12-11:** el tope semanal se retiró por DEC-040 (extra = lo que pase de 7 h por turno); `semanaCortaTambienPagaExtrasPorTurno` y `laQuincenaNoLeeLaSemanaDeOtroMes`. Sigue abierta: fuente de la jornada y clasificación festiva.
- **Rollback:** Conservar el clasificador anterior como referencia y revertir implementación sin modificar programaciones históricas.
- **Documentación:** [06](06_REGLAS_NEGOCIO.md), [08](08_PRUEBAS.md), [modulos/NOMINA](modulos/NOMINA.md).

### TASK-020

**Alinear novedades, ingreso y retiro con días liquidados.** P1 · esfuerzo medio · riesgo alto · Pendiente de dependencias y aprobación aplicable.

- **Objetivo y cambio:** Separar el cálculo de elegibilidad y deduplicación por día, aplicar la política aprobada para altas, retiros y turnos solapados.
- **Deuda y módulos:** [DT-006](09_DEUDA_TECNICA.md#dt-006). Nómina y empleados.
- **Archivos y métodos:** [ReciboService:61](../../src/main/java/com/misgastos/service/ReciboService.java#L61) · [ReciboService:74](../../src/main/java/com/misgastos/service/ReciboService.java#L74) · [NovedadesQuincena:29](../../src/main/java/com/misgastos/service/NovedadesQuincena.java#L29).
- **Reglas a conservar:** NOM-001/004/005, TUR-007. **Decisiones:** DEC-004, DEC-005. **Precedencias:** [TASK-002](#task-002).
- **Aceptación:** Días, minutos y rubros responden de forma consistente a casos de quincenas parciales y ausencias.
- **Pruebas:** Ingreso, retiro, novedades solapadas y novedad con turno asignado.
- **Rollback:** Revertir la regla implementada sin reescribir recibos ya emitidos.
- **Documentación:** [06](06_REGLAS_NEGOCIO.md), [08](08_PRUEBAS.md), [modulos/NOMINA](modulos/NOMINA.md).

### TASK-021

**Aplicar la política de vigencia dentro del período.** P1 · esfuerzo medio · riesgo alto · Pendiente de dependencias y aprobación aplicable.

- **Objetivo y cambio:** Caracterizar tasas de cierre y franjas por fecha. Implementar segmentación o mantener cierre según aprobación, documentando el orden de redondeo.
- **Deuda y módulos:** [DT-006](09_DEUDA_TECNICA.md#dt-006), [DT-005](09_DEUDA_TECNICA.md#dt-005). Nómina.
- **Archivos y métodos:** [ReciboService:47](../../src/main/java/com/misgastos/service/ReciboService.java#L47) · [HorasQuincenaService:305](../../src/main/java/com/misgastos/service/HorasQuincenaService.java#L305) · [ParametroNominaService:101](../../src/main/java/com/misgastos/service/ParametroNominaService.java#L101).
- **Reglas a conservar:** NOM-003/005–008. **Decisiones:** DEC-006. **Precedencias:** [TASK-002](#task-002).
- **Aceptación:** Caso que cruza una vigencia reproduce el resultado aprobado, incluyendo redondeo y neto.
- **Pruebas:** Tasa y horario que cambian entre fechas, más período con tasa única.
- **Rollback:** Replegar el cálculo nuevo sin tocar parámetros históricos.
- **Documentación:** [06](06_REGLAS_NEGOCIO.md), [08](08_PRUEBAS.md), [modulos/NOMINA](modulos/NOMINA.md).

### TASK-022

**Preservar evidencia de la liquidación y la reimpresión.** P1 · esfuerzo alto · riesgo alto · Pendiente de dependencias y aprobación aplicable.

- **Objetivo y cambio:** Diseñar reimpresión o revisión auditable según contrato. Si se aprueba instantánea, evolucionar el esquema mediante nueva versión y separar folio, emisión y resultado.
- **Deuda y módulos:** [DT-005](09_DEUDA_TECNICA.md#dt-005), [DT-006](09_DEUDA_TECNICA.md#dt-006), [DT-004](09_DEUDA_TECNICA.md#dt-004). Nómina, reportes y persistencia.
- **Archivos y métodos:** [ComprobanteNominaService:42](../../src/main/java/com/misgastos/service/ComprobanteNominaService.java#L42) · [ReciboExportacionService:127](../../src/main/java/com/misgastos/service/ReciboExportacionService.java#L127) · [ModalExportarRecibosController:166](../../src/main/java/com/misgastos/controller/ModalExportarRecibosController.java#L166).
- **Reglas a conservar:** NOM-009/010. **Decisiones:** 007; 008 si hay DDL. **Precedencias:** [TASK-005](#task-005), [TASK-009](#task-009), [TASK-018](#task-018), [TASK-019](#task-019), [TASK-020](#task-020), [TASK-021](#task-021).
- **Aceptación:** El mismo comprobante permite recuperar la emisión original o identificar su revisión de acuerdo con la política aprobada.
- **Pruebas:** Reimprimir con parámetros/ficha cambiados, concurrencia en folio y fallo entre archivo e historial.
- **Rollback:** Restaurar datos y esquema con snapshot validado o migración correctiva; conservar evidencia de emisiones.
- **Documentación:** [04](04_BASE_DATOS.md), [05](05_MIGRACIONES.md), [06](06_REGLAS_NEGOCIO.md), [08](08_PRUEBAS.md), [modulos/NOMINA](modulos/NOMINA.md).

### TASK-023

**Conciliar precisión del reporte de billeteros.** P2 · esfuerzo medio · riesgo alto · Pendiente de dependencias y aprobación aplicable.

- **Objetivo y cambio:** Caracterizar truncamientos, aplicar el contrato aprobado y compartir suma y representación entre vista, Excel y PDF.
- **Deuda y módulos:** [DT-023](09_DEUDA_TECNICA.md#dt-023), [DT-014](09_DEUDA_TECNICA.md#dt-014). Billeteros y reportes.
- **Archivos y métodos:** [ReporteBilleteroService:71](../../src/main/java/com/misgastos/service/ReporteBilleteroService.java#L71) · [ReporteBilleteroService:198](../../src/main/java/com/misgastos/service/ReporteBilleteroService.java#L198).
- **Reglas a conservar:** REP-004, CON-007. **Decisiones:** DEC-010. **Precedencias:** [TASK-002](#task-002).
- **Aceptación:** Fracciones y negativos concilian diario/mensual y pie de página conforme a la etapa de redondeo acordada.
- **Pruebas:** Casos BigDecimal, acumulado, fila con fracción y totales por formato.
- **Rollback:** Revertir el cálculo sin rectificar automáticamente exportaciones históricas.
- **Documentación:** [06](06_REGLAS_NEGOCIO.md), [08](08_PRUEBAS.md), [modulos/REPORTES](modulos/REPORTES.md), [modulos/CONTADORES](modulos/CONTADORES.md).

### TASK-024

**Alinear validaciones y alcance de correcciones históricas.** P2 · esfuerzo medio · riesgo medio · Pendiente de dependencias y aprobación aplicable.

- **Objetivo y cambio:** Conservar lista cerrada y parámetros; hacer que previsualización y aplicación consulten el mismo conjunto aprobado. Caracterizar alta directa, Excel y alta desde gastos.
- **Deuda y módulos:** [DT-011](09_DEUDA_TECNICA.md#dt-011). Gastos y clientes.
- **Archivos y métodos:** [CorreccionDatosService:139](../../src/main/java/com/misgastos/service/CorreccionDatosService.java#L139) · [ClienteService:117](../../src/main/java/com/misgastos/service/ClienteService.java#L117) · [GastoService:340](../../src/main/java/com/misgastos/service/GastoService.java#L340) · [GastoRepository:142](../../src/main/java/com/misgastos/repository/GastoRepository.java#L142).
- **Reglas a conservar:** GAS-001–005, CLI-001–004. **Decisiones:** Política de papelera, normalización y alcance histórico si cambia. **Precedencias:** [TASK-011](#task-011).
- **Aceptación:** Cambian exclusivamente las filas previsualizadas y autorizadas; claves y estados históricos no derivan.
- **Pruebas:** Activos y eliminados, variantes textuales, identificaciones y fallo por lote.
- **Rollback:** Revertir código y restaurar snapshot si hubo mutación incorrecta de ensayo.
- **Documentación:** [06](06_REGLAS_NEGOCIO.md), [08](08_PRUEBAS.md), [modulos/GASTOS](modulos/GASTOS.md), [modulos/CLIENTES](modulos/CLIENTES.md).

## Bloque 4 — Mejoras rápidas de bajo riesgo

### TASK-025

**Invalidar la exportación obsoleta de totales.** P2 · esfuerzo bajo · riesgo bajo · **Completada (2026-12-08).** Cambio aprobado y verificado manualmente por el propietario.

- **Avance:** `ConsultaTotalesController.consultar` anula `ultimoResultado` ante fechas invertidas o error. `handleExportarExcel` ejecuta la consulta pendiente del temporizador antes de exportar y, sin resultado vigente, avisa «Corrige los filtros y vuelve a consultar antes de exportar». Las tablas visibles, los totales y el contenido del Excel no cambian. Sin prueba automática: el controlador requiere JavaFX. Verificación manual del propietario (2026-12-08): éxito, fechas invertidas con exportación bloqueada, corrección con exportación habilitada y cambio de filtro seguido de exportación inmediata. El fallo de consulta no se puede provocar desde la interfaz; su rama usa el mismo mecanismo y se verificó por revisión estática.

- **Objetivo y cambio:** Vincular exportación a filtros vigentes; invalidar ante cambio, error o rango inválido. Si se retiene una tabla anterior, identificarla como anterior.
- **Deuda y módulos:** [DT-020](09_DEUDA_TECNICA.md#dt-020). Reportes.
- **Archivos y métodos:** [ConsultaTotalesController:303](../../src/main/java/com/misgastos/controller/ConsultaTotalesController.java#L303) · [ConsultaTotalesController:512](../../src/main/java/com/misgastos/controller/ConsultaTotalesController.java#L512).
- **Reglas a conservar:** REP-001. **Decisiones:** sin decisión adicional identificada. **Precedencias:** [TASK-001](#task-001).
- **Aceptación:** No se exporta una consulta anterior con filtros inválidos o fallidos; una nueva consulta válida vuelve a habilitar.
- **Pruebas:** Secuencia éxito–filtro inválido–error–éxito y exportación cancelada.
- **Rollback:** Revertir cambio de estado UI sin tocar resultados persistidos.
- **Documentación:** [08](08_PRUEBAS.md), [modulos/REPORTES](modulos/REPORTES.md).

### TASK-026

**Garantizar cierre de recursos de exportación.** P2 · esfuerzo bajo · riesgo bajo · **En progreso (2026-12-08).** Implementado en las cinco rutas; aceptación parcial.

- **Avance:** try-with-resources en `InformeService.exportarInformeCategoriaExcel` y `exportarInformeProductoExcel`, en `ReporteBilleteroService.exportarExcel` y `exportarPDF`, y cierre garantizado en `ExcelEstilo.guardar`. No cambia el contenido de salida. Prueba automática solo para `ExcelEstilo` ([ExcelEstiloTest](../../src/test/java/com/misgastos/service/diseno/ExcelEstiloTest.java)). Pendiente: prueba de fallo en los servicios de informes y billeteros, y el libro de `ExcelEstilo` si falla la construcción antes de `guardar` (requiere que la clase sea cerrable y cambiar sus usos). Ver [pruebas](08_PRUEBAS.md#ejecuciones-registradas).

- **Objetivo y cambio:** Usar propiedad explícita y try-with-resources siguiendo el precedente existente. Revisar fallo durante construcción y escritura.
- **Deuda y módulos:** [DT-022](09_DEUDA_TECNICA.md#dt-022). Reportes Excel y PDF.
- **Archivos y métodos:** [InformeService:1597](../../src/main/java/com/misgastos/service/InformeService.java#L1597) · [ReporteBilleteroService:436](../../src/main/java/com/misgastos/service/ReporteBilleteroService.java#L436) · [ReporteBilleteroService:582](../../src/main/java/com/misgastos/service/ReporteBilleteroService.java#L582) · [ExcelEstilo:203](../../src/main/java/com/misgastos/service/diseno/ExcelEstilo.java#L203) · [ConsultaExcelService:55](../../src/main/java/com/misgastos/service/ConsultaExcelService.java#L55).
- **Reglas a conservar:** REP-002/004, NOM-010. **Decisiones:** sin decisión adicional identificada. **Precedencias:** [TASK-001](#task-001).
- **Aceptación:** Libro, documento y stream se cierran con éxito y ante fallo; reintento puede usar el destino.
- **Pruebas:** Destino bloqueado, fallo de escritura y lectura del archivo válido.
- **Rollback:** Revertir propietarios de recursos sin cambiar destino ni contenido.
- **Documentación:** [08](08_PRUEBAS.md), [modulos/REPORTES](modulos/REPORTES.md).

### TASK-027

**Retirar residuos de alcance comprobado.** P3 · esfuerzo bajo · riesgo bajo para comentarios; medio para candidatos activos · Pendiente de dependencias y autorización.

- **Objetivo y cambio:** Limpiar primero el bloque comentado y consolidar duplicado exacto tras comprobar consumidores. Mantener candidatos FXML/Spring hasta validar navegación.
- **Deuda y módulos:** [DT-012](09_DEUDA_TECNICA.md#dt-012). Reportes e interfaz.
- **Archivos y métodos:** [InformeService:1403](../../src/main/java/com/misgastos/service/InformeService.java#L1403) · [GastoRepository:36](../../src/main/java/com/misgastos/repository/GastoRepository.java#L36) · [GastoRepository:153](../../src/main/java/com/misgastos/repository/GastoRepository.java#L153).
- **Reglas a conservar:** REP-002. **Decisiones:** sin decisión adicional identificada. **Precedencias:** [TASK-002](#task-002).
- **Aceptación:** La revisión estática y pruebas demuestran que se conserva cada ruta activa y salida.
- **Pruebas:** Búsqueda cruzada de referencias y regresión de reportes/navegación cuando se autorice.
- **Rollback:** Reponer fragmento o archivo puntual desde baseline; preservar cambios ajenos.
- **Documentación:** [03](03_INDICE_CLASES.md), [08](08_PRUEBAS.md), [modulos/REPORTES](modulos/REPORTES.md).

## Bloque 5 — Rendimiento, consultas y gestión de recursos

### TASK-028

**Medir y reducir lecturas repetidas de catálogo.** P2 · esfuerzo medio · riesgo medio · Pendiente de dependencias y autorización.

- **Objetivo y cambio:** Medir por recorrido. Acotar sugerencias sin perder equivalencias, resolver última lectura por máquina en conjunto y evitar recarga total de cliente cuando la fila guardada basta.
- **Deuda y módulos:** [DT-010](09_DEUDA_TECNICA.md#dt-010). Gastos, máquinas y clientes.
- **Archivos y métodos:** [GastoService:139](../../src/main/java/com/misgastos/service/GastoService.java#L139) · [RegistroGastoController:211](../../src/main/java/com/misgastos/controller/RegistroGastoController.java#L211) · [GestionMaquinasController:175](../../src/main/java/com/misgastos/controller/GestionMaquinasController.java#L175) · [LecturaService:380](../../src/main/java/com/misgastos/service/LecturaService.java#L380) · [ClientesController:849](../../src/main/java/com/misgastos/controller/ClientesController.java#L849).
- **Reglas a conservar:** GAS-003, CON-004, CLI-003. **Decisiones:** sin decisión adicional identificada. **Precedencias:** [TASK-002](#task-002).
- **Aceptación:** Equivalencia de selección, normalización y último valor; comparación evidencia menos consultas o filas materializadas.
- **Pruebas:** Tildes/ñ, misma fecha con varios IDs, ficha editada y filtros.
- **Rollback:** Revertir cada optimización de manera independiente.
- **Documentación:** [08](08_PRUEBAS.md), [modulos/GASTOS](modulos/GASTOS.md), [modulos/CONTADORES](modulos/CONTADORES.md), [modulos/CLIENTES](modulos/CLIENTES.md).

### TASK-029

**Acotar rangos y agrupar consultas de reportes.** P2 · esfuerzo alto · riesgo medio · Pendiente de dependencias y aprobación aplicable.

- **Avance 2026-12-10:** agrupada la carga de lecturas de todas las máquinas y del informe Casino en una consulta, con equivalencia probada ([DEC-038](10_DECISIONES.md)). Sigue abierta: falta acotar el rango (hoy se leen todas las lecturas válidas para conservar la lectura previa) y revisar ReporteBilleteroService y ConsultaTotalesService.

- **Objetivo y cambio:** Medir SQL y planes; cargar rango y lectura válida previa, agrupar importes por fecha y preservar semántica activa y orden de acumulación.
- **Deuda y módulos:** [DT-010](09_DEUDA_TECNICA.md#dt-010). Contadores y reportes.
- **Archivos y métodos:** [LecturaService:235](../../src/main/java/com/misgastos/service/LecturaService.java#L235) · [LecturaService:272](../../src/main/java/com/misgastos/service/LecturaService.java#L272) · [ReporteBilleteroService:195](../../src/main/java/com/misgastos/service/ReporteBilleteroService.java#L195) · [ConsultaTotalesService:113](../../src/main/java/com/misgastos/service/ConsultaTotalesService.java#L113).
- **Reglas a conservar:** CON-004/006, REP-001/003/004. **Decisiones:** Coordinar DEC-010 cuando toque precisión. **Precedencias:** [TASK-002](#task-002).
- **Aceptación:** Resultados coinciden con referencia y se demuestra reducción de trabajo sobre la misma carga sintética.
- **Pruebas:** Rango que empieza tras base, reinicio, anuladas y días sin gastos.
- **Rollback:** Recuperar consultas anteriores con revisión focalizada del diff.
- **Documentación:** [04](04_BASE_DATOS.md), [08](08_PRUEBAS.md), [modulos/CONTADORES](modulos/CONTADORES.md), [modulos/REPORTES](modulos/REPORTES.md).

### TASK-030

**Separar tareas largas del hilo JavaFX.** P2 · esfuerzo alto · riesgo medio · Pendiente de dependencias y autorización.

- **Objetivo y cambio:** Medir latencia y memoria. Mover recorridos costosos confirmados a tareas cancelables con datos copiados de UI, transacciones en servicio y devolución segura a JavaFX. Evaluar escritura Excel por flujo solo si el volumen lo justifica.
- **Deuda y módulos:** [DT-010](09_DEUDA_TECNICA.md#dt-010), [DT-017](09_DEUDA_TECNICA.md#dt-017). Importación, consultas y reportes.
- **Archivos y métodos:** [InformesController:653](../../src/main/java/com/misgastos/controller/InformesController.java#L653) · [ConsultaTotalesController:323](../../src/main/java/com/misgastos/controller/ConsultaTotalesController.java#L323) · [ContadoresController:347](../../src/main/java/com/misgastos/controller/ContadoresController.java#L347) · [DiagnosticoController:207](../../src/main/java/com/misgastos/controller/DiagnosticoController.java#L207).
- **Reglas a conservar:** REP-001–003, CON-005. **Decisiones:** sin decisión adicional identificada. **Precedencias:** [TASK-016](#task-016), [TASK-025](#task-025), [TASK-026](#task-026), [TASK-028](#task-028), [TASK-029](#task-029).
- **Aceptación:** El recorrido elegido mantiene UI utilizable en prueba comparativa y cambios de filtro o cancelación no publican resultados obsoletos.
- **Pruebas:** Orden de finalización, cancelación, error de escritura y medición de heap/hilo UI.
- **Rollback:** Desactivar ruta asíncrona por recorrido y conservar límites de importación.
- **Documentación:** [02](02_ARQUITECTURA.md), [08](08_PRUEBAS.md), [modulos/REPORTES](modulos/REPORTES.md).

## Bloque 6 — Refactorización y separación de responsabilidades

### TASK-031

**Compartir el resultado de un informe entre formatos.** P2 · esfuerzo medio · riesgo medio · Pendiente de dependencias y aprobación aplicable.

- **Objetivo y cambio:** Extraer resultado de comparativo con filas y totales, preservando renderizadores de texto, PDF y Excel. Centralizar validación de período donde comparta contrato.
- **Deuda y módulos:** [DT-009](09_DEUDA_TECNICA.md#dt-009), [DT-012](09_DEUDA_TECNICA.md#dt-012). Reportes.
- **Archivos y métodos:** [InformeService:368](../../src/main/java/com/misgastos/service/InformeService.java#L368) · [InformeService:1100](../../src/main/java/com/misgastos/service/InformeService.java#L1100) · [InformeService:1697](../../src/main/java/com/misgastos/service/InformeService.java#L1697) · [InformesController:619](../../src/main/java/com/misgastos/controller/InformesController.java#L619).
- **Reglas a conservar:** REP-001/002. **Decisiones:** Acordar instantánea frente a recálculo si cambia la salida. **Precedencias:** [TASK-002](#task-002), [TASK-026](#task-026).
- **Aceptación:** Formato, filtros y orden preservados. El cálculo de un informe equivalente queda en una sola ruta.
- **Pruebas:** Comparativo por formatos, sin datos y cambio de filtros.
- **Rollback:** Reponer renderizadores anteriores por separado.
- **Documentación:** [02](02_ARQUITECTURA.md), [03](03_INDICE_CLASES.md), [08](08_PRUEBAS.md), [modulos/REPORTES](modulos/REPORTES.md).

### TASK-032

**Reutilizar contexto semanal y de avisos.** P2 · esfuerzo medio · riesgo medio · Pendiente de dependencias y autorización.

- **Objetivo y cambio:** Cargar la semana una vez por apertura y compartir catálogos del rango para avisos, sin variar cuándo se refresca información editada.
- **Deuda y módulos:** [DT-009](09_DEUDA_TECNICA.md#dt-009), [DT-010](09_DEUDA_TECNICA.md#dt-010), [DT-013](09_DEUDA_TECNICA.md#dt-013). Turnos.
- **Archivos y métodos:** [ModalSemanaController:185](../../src/main/java/com/misgastos/controller/ModalSemanaController.java#L185) · [ProgramacionService:406](../../src/main/java/com/misgastos/service/ProgramacionService.java#L406) · [ProgramacionService:501](../../src/main/java/com/misgastos/service/ProgramacionService.java#L501) · [CalendarioTurnosController:433](../../src/main/java/com/misgastos/controller/CalendarioTurnosController.java#L433).
- **Reglas a conservar:** TUR-003/005/006. **Decisiones:** sin decisión adicional identificada. **Precedencias:** [TASK-002](#task-002).
- **Aceptación:** Resultados y prioridades de avisos iguales sobre fixtures; menos lecturas repetidas medibles.
- **Pruebas:** Abrir/editar/reabrir, cambio de mes, intercambio y aviso.
- **Rollback:** Retirar reutilización por vista sin cambiar reglas o persistencia.
- **Documentación:** [03](03_INDICE_CLASES.md), [08](08_PRUEBAS.md), [modulos/TURNOS](modulos/TURNOS.md).

### TASK-033

**Evaluar y aplicar persistencia semanal diferencial.** P2 · esfuerzo alto · riesgo alto · Pendiente de dependencias y aprobación aplicable.

- **Objetivo y cambio:** Extraer cálculo de diferencias, caracterizar consumidores y sustituir recreación solo si la evidencia justifica el riesgo. Mantener transacción y horas reales.
- **Deuda y módulos:** [DT-024](09_DEUDA_TECNICA.md#dt-024). Turnos, contadores de actividad y nómina.
- **Archivos y métodos:** [ProgramacionService:1033](../../src/main/java/com/misgastos/service/ProgramacionService.java#L1033) · [ProgramacionService:1076](../../src/main/java/com/misgastos/service/ProgramacionService.java#L1076) · [ProgramacionService:1100](../../src/main/java/com/misgastos/service/ProgramacionService.java#L1100).
- **Reglas a conservar:** TUR-004/008, NOM-001–003. **Decisiones:** Confirmar estabilidad de IDs para consumidores. **Precedencias:** [TASK-008](#task-008), [TASK-019](#task-019), [TASK-032](#task-032).
- **Aceptación:** Filas intactas conservan identidad si se adopta el cambio; hora real, asignación, avisos y rollback se mantienen.
- **Pruebas:** Semana sin cambios, cambio de una celda, intercambio, importación y rollback; contar escrituras.
- **Rollback:** Replegar algoritmo a la ruta validada anterior; recuperar snapshot si se escribió estado incorrecto.
- **Documentación:** [04](04_BASE_DATOS.md), [06](06_REGLAS_NEGOCIO.md), [08](08_PRUEBAS.md), [modulos/TURNOS](modulos/TURNOS.md).

### TASK-034

**Separar navegación y estado de sesión de pantallas.** P2 · esfuerzo medio · riesgo medio · Pendiente de dependencias y autorización.

- **Objetivo y cambio:** Reusar carga FXML y separar datos por apertura. Mantener punto de entrada oficial y conservar guardas de autorización de los servicios.
- **Deuda y módulos:** [DT-013](09_DEUDA_TECNICA.md#dt-013), [DT-009](09_DEUDA_TECNICA.md#dt-009). Interfaz y seguridad.
- **Archivos y métodos:** [LoginController:526](../../src/main/java/com/misgastos/controller/LoginController.java#L526) · [DashboardController:786](../../src/main/java/com/misgastos/controller/DashboardController.java#L786) · [SceneManager:27](../../src/main/java/com/misgastos/util/SceneManager.java#L27) · [ModalSemanaController:185](../../src/main/java/com/misgastos/controller/ModalSemanaController.java#L185).
- **Reglas a conservar:** SEG-001/002, TUR-003. **Decisiones:** sin decisión adicional identificada. **Precedencias:** [TASK-010](#task-010), [TASK-011](#task-011).
- **Aceptación:** Reabrir pantalla o iniciar otra sesión no arrastra estado previo; FXML, permisos y cierre siguen operativos.
- **Pruebas:** Abrir/editar/cerrar/reabrir, cambio de rol y logout.
- **Rollback:** Revertir un adaptador de navegación por vez sin retirar validaciones de acceso.
- **Documentación:** [02](02_ARQUITECTURA.md), [03](03_INDICE_CLASES.md), [08](08_PRUEBAS.md), [modulos/SEGURIDAD](modulos/SEGURIDAD.md).

### TASK-035

**Desacoplar clasificación operativa de etiquetas e IDs.** P2 · esfuerzo medio · riesgo alto · Pendiente de dependencias y aprobación aplicable.

- **Objetivo y cambio:** Inventariar equivalencias y sustituir referencias fijas únicamente tras conciliación y mapeo explícito de históricos. Si requiere DDL, agregar dependencia de TASK-009.
- **Deuda y módulos:** [DT-014](09_DEUDA_TECNICA.md#dt-014), [DT-011](09_DEUDA_TECNICA.md#dt-011). Clientes, gastos y reportes.
- **Archivos y métodos:** [ClienteMovimientoService:24](../../src/main/java/com/misgastos/service/ClienteMovimientoService.java#L24) · [ReporteBilleteroService:208](../../src/main/java/com/misgastos/service/ReporteBilleteroService.java#L208).
- **Reglas a conservar:** CLI-002, REP-004. **Decisiones:** Aprobar claves funcionales y tratamiento histórico; coordinar DEC-010. **Precedencias:** [TASK-023](#task-023), [TASK-024](#task-024), [TASK-031](#task-031).
- **Aceptación:** Renombrar o reasignar categorías de ensayo conserva rubros aprobados y totales.
- **Pruebas:** Recreación de catálogo, históricos y reporte comparativo.
- **Rollback:** Retornar a mapeo previo y restaurar snapshot si cambian datos.
- **Documentación:** [04](04_BASE_DATOS.md), [06](06_REGLAS_NEGOCIO.md), [08](08_PRUEBAS.md), [modulos/CLIENTES](modulos/CLIENTES.md), [modulos/REPORTES](modulos/REPORTES.md).

## Bloque 7 — Preparación para arquitectura web con PostgreSQL

### TASK-036

**Definir fronteras para futura interfaz web.** P3 · esfuerzo medio · riesgo medio · Pendiente de dependencias y aprobación aplicable.

- **Objetivo y cambio:** Inventariar casos de uso que requieren DTO, identidad por petición y exportación a destino abstracto. Proponer un piloto sin migrar pantallas ni crear capas genéricas.
- **Deuda y módulos:** [DT-009](09_DEUDA_TECNICA.md#dt-009), [DT-013](09_DEUDA_TECNICA.md#dt-013), [DT-016](09_DEUDA_TECNICA.md#dt-016). Arquitectura, seguridad y reportes.
- **Archivos y métodos:** [DashboardController:850](../../src/main/java/com/misgastos/controller/DashboardController.java#L850) · [ConsultaTotalesService:113](../../src/main/java/com/misgastos/service/ConsultaTotalesService.java#L113) · [UsuarioService:37](../../src/main/java/com/misgastos/service/UsuarioService.java#L37).
- **Reglas a conservar:** SEG-001–003, REP-001. **Decisiones:** Definir alcance y exposición web en fase futura. **Precedencias:** [TASK-011](#task-011), [TASK-031](#task-031), [TASK-034](#task-034).
- **Aceptación:** Mapa vincula UI, servicio y persistencia para un caso piloto con criterios equivalentes; ningún cambio de alcance entra implícitamente.
- **Pruebas:** Contrato del caso de uso desde JavaFX y adaptador de ensayo si se autoriza.
- **Rollback:** Retirar piloto o propuesta sin editar comportamiento de escritorio.
- **Documentación:** [02](02_ARQUITECTURA.md), [07](07_DEPENDENCIAS_MODULOS.md), [08](08_PRUEBAS.md).

### TASK-037

**Preparar evaluación aislada de PostgreSQL.** P3 · esfuerzo alto · riesgo medio para la evaluación; alto para una migración futura · Pendiente de dependencias y aprobación aplicable.

- **Objetivo y cambio:** Inventariar SQL específico, identidad, booleanos, temporalidad, precisión y copia/recuperación. Diseñar ensayo con datos sintéticos y comparación de resultados. La migración efectiva queda fuera de esta tarea.
- **Deuda y módulos:** [DT-002](09_DEUDA_TECNICA.md#dt-002), [DT-003](09_DEUDA_TECNICA.md#dt-003), [DT-007](09_DEUDA_TECNICA.md#dt-007), [DT-010](09_DEUDA_TECNICA.md#dt-010), [DT-023](09_DEUDA_TECNICA.md#dt-023). Persistencia y reportes.
- **Archivos y métodos:** [MigracionesBase:35](../../src/main/java/com/misgastos/MigracionesBase.java#L35) · [SQLiteConfig:17](../../src/main/java/com/misgastos/config/SQLiteConfig.java#L17) · [CorreccionDatosService:79](../../src/main/java/com/misgastos/service/CorreccionDatosService.java#L79) · [ReporteBilleteroService:71](../../src/main/java/com/misgastos/service/ReporteBilleteroService.java#L71).
- **Reglas a conservar:** SEG-005, REP-004, CON-004. **Decisiones:** 008 y 010; aprobación futura de migración. **Precedencias:** [TASK-009](#task-009), [TASK-023](#task-023), [TASK-029](#task-029), [TASK-036](#task-036).
- **Aceptación:** Matriz de compatibilidad, criterios de paridad y estrategia de retorno verificables antes de cualquier transferencia.
- **Pruebas:** Diseño de ensayos de esquema, agregados, concurrencia, exportación y recuperación.
- **Rollback:** Descartar entorno piloto y conservar SQLite como fuente productiva.
- **Documentación:** [02](02_ARQUITECTURA.md), [04](04_BASE_DATOS.md), [05](05_MIGRACIONES.md), [08](08_PRUEBAS.md).

### TASK-038

**Herramienta en el celular para generar códigos.** P3 · esfuerzo medio · riesgo medio · Propuesta del propietario del 2026-12-10, para más adelante (no aprobada para implementar).

- **Objetivo y cambio:** Generar desde el celular los códigos que hoy da `GeneradorLicencias` en el PC: licencia al vencer, código de soporte ([DEC-027](10_DECISIONES.md)) y otros que se agreguen.
- **Reglas a conservar:** SEG-004, SEG-008; mismo formato de códigos y llaves Ed25519.
- **Aceptación:** La llave privada queda cifrada con frase en el celular y nunca pasa por un servidor público; los códigos generados en el celular validan igual que los del PC.
- **Documentación:** [10](10_DECISIONES.md), [modulos/SEGURIDAD](modulos/SEGURIDAD.md).

### TASK-039

**Inteligencia de negocios, fase 1: tableros.** P2 · esfuerzo medio · riesgo bajo · Aprobada el 2026-12-16 ([DEC-051](10_DECISIONES.md)) · En progreso: implementada, falta verificación en la app.

- **Objetivo y cambio:** Menú «Inteligencia de negocios» con tablero ejecutivo, por máquina (con ficha de la ruleta), comparativo y tendencias, sin cambiar la base.
- **Archivos y métodos:** [TableroBiService](../../src/main/java/com/misgastos/service/TableroBiService.java) · [BiTableroController](../../src/main/java/com/misgastos/controller/BiTableroController.java) · [bi-tablero.fxml](../../src/main/resources/fxml/bi-tablero.fxml) · [Ventana](../../src/main/java/com/misgastos/model/Ventana.java) · [DashboardController.handleBiTablero](../../src/main/java/com/misgastos/controller/DashboardController.java).
- **Reglas a conservar:** CON-004, REP-003; nueva REP-005.
- **Aceptación:** (a) utilidad idéntica al Informe Casino en cada mes y quincena — cumplido con datos sintéticos (`TableroBiServiceTest`); (b) ruleta en una línea fuera del ranking — cumplido en prueba; (c) reparto exacto y marcado como estimado — cumplido en prueba; (d) permiso solo marcado — cumplido (`PermisoBiTest`); (e) verlo en la app con datos reales y comparar contra Contadores — **pendiente**.
- **Siguientes fases:** análisis en [TASK-040](#task-040); plano del casino en [TASK-041](#task-041); exportar a PDF y Excel en [TASK-044](#task-044).
- **Documentación:** [03](03_INDICE_CLASES.md), [06](06_REGLAS_NEGOCIO.md), [08](08_PRUEBAS.md), [10](10_DECISIONES.md), [modulos/REPORTES](modulos/REPORTES.md).

### TASK-040

**Inteligencia de negocios, fase 2: alertas, correlación y pronósticos.** P2 · esfuerzo medio · riesgo bajo · Aprobada el 2026-12-16 ([DEC-052](10_DECISIONES.md)) · En progreso: implementada, falta verificación en la app.

- **Objetivo y cambio:** Entrada «Análisis» con alertas por reglas, correlación entre máquinas y pronóstico de la quincena siguiente, sin cambiar la base ni dependencias.
- **Archivos y métodos:** [AnalisisBiService](../../src/main/java/com/misgastos/service/AnalisisBiService.java) · [EstadisticaBi](../../src/main/java/com/misgastos/service/EstadisticaBi.java) · [TableroBiService.historia](../../src/main/java/com/misgastos/service/TableroBiService.java) · [BiAnalisisController](../../src/main/java/com/misgastos/controller/BiAnalisisController.java) · [bi-analisis.fxml](../../src/main/resources/fxml/bi-analisis.fxml).
- **Reglas a conservar:** CON-004, REP-005; nueva REP-006.
- **Aceptación:** (a) estadística igual a valores publicados (Anscombe r 0,8164 y p 0,0022; t de Student) — cumplido (`EstadisticaBiTest`); (b) alertas, mínimos y estados de correlación, elección del método y rango — cumplido con datos inventados (`AnalisisBiServiceTest`); (c) la historia por quincenas suma igual que el Informe Casino — cumplido (`TableroBiServiceTest`); (d) verlo en la app con datos reales — **pendiente**.
- **Documentación:** [03](03_INDICE_CLASES.md), [06](06_REGLAS_NEGOCIO.md), [08](08_PRUEBAS.md), [10](10_DECISIONES.md), [modulos/REPORTES](modulos/REPORTES.md).

### TASK-041

**Inteligencia de negocios, fase 3: plano del casino.** P2 · esfuerzo alto · riesgo medio (migración) · Aprobada el 2026-12-16 ([DEC-053](10_DECISIONES.md)) · En progreso: 3a implementada, falta verla en la app; 3b sin empezar.

- **Objetivo y cambio:** Entrada «Plano del casino» con plano esquemático, zonas de forma libre y la ubicación de las máquinas reales; después traslados, versiones e historia por fecha.
- **Archivos y métodos (3a):** [V23](../../src/main/resources/db/migraciones/V23.sql) · [PlanoService](../../src/main/java/com/misgastos/service/PlanoService.java) · [GeometriaPlano](../../src/main/java/com/misgastos/service/GeometriaPlano.java) · [BiPlanoController](../../src/main/java/com/misgastos/controller/BiPlanoController.java) · [bi-plano.fxml](../../src/main/resources/fxml/bi-plano.fxml) · entidades y repositorios de V23 · [DashboardController.handleBiPlano](../../src/main/java/com/misgastos/controller/DashboardController.java).
- **Reglas a conservar:** CON-004, REP-005, SEG-001; nueva REP-007.
- **Aceptación 3a:** (a) V23 coincide con las entidades y se aplica sobre bases anteriores — cumplido (`EsquemaMigracionesTest`, `MigracionesActualizacionTest`); (b) formas cóncavas válidas y lados cruzados rechazados — cumplido (`GeometriaPlanoTest`); (c) plano inicial con A–F, contorno que deja fuera la esquina inferior derecha, zonas dentro del contorno, dos columnas, entrada y el área «NO TOCAR» sin zonas encima, un solo contorno y una sola ruleta, ninguna máquina en el área restringida, inventario real sin ruleta ni bajas, zona por punto dentro, todo o nada, estructura solo el general — cumplido con datos inventados (`PlanoServiceTest`); (d) editor revisado en captura con máquinas inventadas — cumplido; al abrir se crea el plano o se actualiza una vez un plano viejo sin máquinas, y uno con máquinas no se toca — cumplido en prueba; (e) crear el plano y ubicar las 28 tragamonedas en la app real — **pendiente**.
- **3b ([DEC-054](10_DECISIONES.md)):** traslados con motivo, fecha y lectura opcional; «sin ubicación asignada» sin lectura; historia por fecha con versión nueva al cambiar estructura o zonas otro día; plano de un día pasado y traslados de cada máquina. Aceptación: (f) traslado sin motivo o con fecha fuera de rango rechazado, ubicación anterior cerrada y registro — cumplido; (g) mismo día = corrección — cumplido; (h) lectura intermedia ligada — cumplido; (i) versión nueva y plano de ayer intactos — cumplido; (j) máquina retirada queda en la historia — cumplido (`PlanoServiceTest`, datos inventados); (k) probarlo en la app real — **pendiente**. Para después: dividir y unir zonas.
- **Documentación:** [03](03_INDICE_CLASES.md), [04](04_BASE_DATOS.md), [05](05_MIGRACIONES.md), [06](06_REGLAS_NEGOCIO.md), [08](08_PRUEBAS.md), [10](10_DECISIONES.md), [modulos/REPORTES](modulos/REPORTES.md), [modulos/SEGURIDAD](modulos/SEGURIDAD.md).

### TASK-042

**Inteligencia de negocios, fase 4: mapa de calor, zonas y efecto de traslados.** P2 · esfuerzo medio · riesgo bajo · Aprobada el 2026-12-16 ([DEC-055](10_DECISIONES.md)) · En progreso: implementada, falta verificación en la app.

- **Objetivo y cambio:** Modo análisis en «Plano del casino» con el plano coloreado por utilidad por día, la tabla de zonas y el efecto de cada traslado; sin cambiar la base.
- **Archivos y métodos:** [MapaCalorService](../../src/main/java/com/misgastos/service/MapaCalorService.java) · [BiPlanoController](../../src/main/java/com/misgastos/controller/BiPlanoController.java) (`modoAnalisis`, `dibujarAnalisis`, `panelAnalisis`) · [bi-plano.fxml](../../src/main/resources/fxml/bi-plano.fxml).
- **Reglas a conservar:** CON-004, REP-005, REP-007; nueva REP-008.
- **Aceptación:** (a) atribución de cada tramo (antes del plano estimado, traslado sin lectura, ligado a la lectura, fuera de zonas, retirada) — cumplido (`MapaCalorServiceTest`); (b) la suma es igual al total del periodo y la ruleta va aparte — cumplido; (c) primera versión del plano para periodos anteriores, marcada — cumplido; (d) efecto con los mismos días y referencia del casino, «pocos datos» — cumplido; (e) captura del modo análisis revisada — cumplido; (f) verlo en la app con datos reales — **pendiente**. Pendiente aparte: PDF del plano con los informes de BI.
- **Documentación:** [03](03_INDICE_CLASES.md), [06](06_REGLAS_NEGOCIO.md), [08](08_PRUEBAS.md), [10](10_DECISIONES.md), [modulos/REPORTES](modulos/REPORTES.md).

### TASK-043

**Inteligencia de negocios, fase 5: simulación y diagnóstico con seguimiento.** P2 · esfuerzo medio · riesgo bajo · Aprobada el 2026-12-16 ([DEC-056](10_DECISIONES.md)) · En progreso: implementada, falta verificación en la app.

- **Objetivo y cambio:** Modo simulación en «Plano del casino» con estimación y escenarios guardados aparte; pestaña Diagnóstico en «Análisis» con recomendaciones y decisiones. Migración V24.
- **Archivos y métodos:** [SimulacionBiService](../../src/main/java/com/misgastos/service/SimulacionBiService.java) · [DiagnosticoBiService](../../src/main/java/com/misgastos/service/DiagnosticoBiService.java) · [BiPlanoController](../../src/main/java/com/misgastos/controller/BiPlanoController.java) (`modoSimulacion`) · [BiAnalisisController](../../src/main/java/com/misgastos/controller/BiAnalisisController.java) (`diagnostico`) · [V24](../../src/main/resources/db/migraciones/V24.sql).
- **Reglas a conservar:** REP-007, REP-008; nueva REP-009.
- **Aceptación:** (a) estimación con factor limitado, casos sin estimado y misma zona — cumplido (`SimulacionBiServiceTest`); (b) la simulación no llama a guardar el plano — cumplido; (c) escenarios se guardan y se leen igual — cumplido; (d) las tres reglas, sin duplicados, con decisión conservada y pendientes primero — cumplido (`DiagnosticoBiServiceTest`); (e) datos insuficientes avisados — cumplido; (f) V24 en instalación limpia y actualizaciones — cumplido (`EsquemaMigracionesTest`, `MigracionesActualizacionTest`); (g) capturas revisadas — cumplido; (h) verlo en la app con datos reales — **pendiente**. Pendiente aparte: informe gerencial y pruebas espaciales.
- **Documentación:** [03](03_INDICE_CLASES.md), [04](04_BASE_DATOS.md), [05](05_MIGRACIONES.md), [06](06_REGLAS_NEGOCIO.md), [08](08_PRUEBAS.md), [10](10_DECISIONES.md), [modulos/REPORTES](modulos/REPORTES.md).

### TASK-044

**Informe de negocios en PDF y Excel.** P2 · esfuerzo medio · riesgo bajo · Aprobada el 2026-12-16 ([DEC-057](10_DECISIONES.md)) · En progreso: implementada, falta verificación en la app.

- **Objetivo y cambio:** Botón «Exportar» en Tablero, Análisis y Plano (modo análisis) con el informe completo del periodo en PDF o Excel; sin cambiar la base.
- **Archivos y métodos:** [InformeBiService](../../src/main/java/com/misgastos/service/InformeBiService.java) (`reunir`, `escribirPdf`, `escribirExcel`, `grafico`, `plano`) · [ExportarInformeBi](../../src/main/java/com/misgastos/controller/ExportarInformeBi.java) · `configurarExportar` en [BiTableroController](../../src/main/java/com/misgastos/controller/BiTableroController.java), [BiAnalisisController](../../src/main/java/com/misgastos/controller/BiAnalisisController.java) y [BiPlanoController](../../src/main/java/com/misgastos/controller/BiPlanoController.java) · `bi-tablero.fxml`, `bi-analisis.fxml`, `bi-plano.fxml` · `styles.css` (texto blanco del botón con menú azul).
- **Reglas a conservar:** REP-005 a REP-009; nueva REP-010.
- **Aceptación:** (a) el PDF trae todas las secciones y las cifras — cumplido con datos inventados (`InformeBiServiceTest`); (b) el Excel trae una hoja por sección y el total de zonas por fórmula es igual al Informe Casino — cumplido; (c) revisión visual del PDF (tablas, gráfico de tendencia y plano coloreado) y del botón a escala 150 % — cumplido con capturas; (d) exportar desde la app con datos reales — pendiente.
- **Documentación:** [03](03_INDICE_CLASES.md), [06](06_REGLAS_NEGOCIO.md), [08](08_PRUEBAS.md), [10](10_DECISIONES.md), [modulos/REPORTES](modulos/REPORTES.md).

### TASK-045

**Inteligencia de negocios, fase 6: ficha, gastos por máquina y fuera de servicio.** P2 · esfuerzo medio · riesgo medio (migración y reparto) · Aprobada el 2026-12-16 ([DEC-058](10_DECISIONES.md)) · En progreso: implementada, falta verificación en la app.

- **Objetivo y cambio:** Ficha de la máquina (marca, modelo, fabricante, fecha y valor de compra), gastos cargados a una máquina y periodos fuera de servicio; reparto con gasto directo y días en servicio; pestaña «Rentabilidad» del Tablero (por marca y recuperación de la compra) y en el informe de negocios. Migración V25.
- **Archivos y métodos:** [V25](../../src/main/resources/db/migraciones/V25.sql) · [Maquina](../../src/main/java/com/misgastos/model/Maquina.java) · [Gasto](../../src/main/java/com/misgastos/model/Gasto.java) (`maquina`) · [FueraServicio](../../src/main/java/com/misgastos/model/FueraServicio.java) · [FueraServicioRepository](../../src/main/java/com/misgastos/repository/FueraServicioRepository.java) · [FueraServicioService](../../src/main/java/com/misgastos/service/FueraServicioService.java) · [RentabilidadBiService](../../src/main/java/com/misgastos/service/RentabilidadBiService.java) · [TableroBiService](../../src/main/java/com/misgastos/service/TableroBiService.java) (`tablero`, `gastosDirectos`, `diasFuera`, `fueraDeServicio`) · [AnalisisBiService.alertas](../../src/main/java/com/misgastos/service/AnalisisBiService.java) · [MaquinaService](../../src/main/java/com/misgastos/service/MaquinaService.java) (`validarFicha`, `guardarFicha`) · [GastoService](../../src/main/java/com/misgastos/service/GastoService.java) (`registrarGasto` con máquina, `asignarMaquina`) · [InformeBiService](../../src/main/java/com/misgastos/service/InformeBiService.java) · pantallas: `modal-maquina.fxml` y [ModalMaquinaController](../../src/main/java/com/misgastos/controller/ModalMaquinaController.java), `gestion-maquinas.fxml` y [DialogoFueraServicio](../../src/main/java/com/misgastos/controller/DialogoFueraServicio.java), `registro-gasto.fxml`, [BuscarEditarGastosController](../../src/main/java/com/misgastos/controller/BuscarEditarGastosController.java), `bi-tablero.fxml` y [BiTableroController](../../src/main/java/com/misgastos/controller/BiTableroController.java).
- **Reglas a conservar:** CON-004, REP-005 (total de gastos y suma exacta del reparto), REP-006, REP-010; nueva REP-011.
- **Aceptación:** (a) V25 coincide con las entidades y sube desde cada versión sin perder filas — cumplido (`EsquemaMigracionesTest`, `MigracionesActualizacionTest` 50/50); (b) gasto directo entero a su máquina, días fuera fuera del reparto y suma exacta — cumplido (`TableroBiServiceTest`); (c) sin alerta «sin lecturas» con fuera de servicio — cumplido (`AnalisisBiServiceTest`); (d) por marca, recuperación (fecha, meses, proyección, pérdida), conteo de días sin repetir y validación de la ficha — cumplido (`RentabilidadBiServiceTest`); (e) informe con las secciones nuevas — cumplido (`InformeBiServiceTest`); (f) capturas a escala 150 % de Rentabilidad, Máquinas, ficha y fuera de servicio — cumplido; (g) llenar fichas, cargar un gasto y registrar un periodo en la app con datos reales — pendiente.
- **Ampliación:** la exportación e importación Excel de máquinas llevan la ficha ([MaquinaExportService](../../src/main/java/com/misgastos/service/MaquinaExportService.java), [MaquinaImportService](../../src/main/java/com/misgastos/service/MaquinaImportService.java)); (h) ida y vuelta, celda vacía que conserva y fecha imposible rechazada — cumplido (`MaquinaFichaExcelTest`).
- **Fuera de alcance:** el dueño propia/arrendada no se aprobó.
- **Documentación:** [03](03_INDICE_CLASES.md), [04](04_BASE_DATOS.md), [05](05_MIGRACIONES.md), [06](06_REGLAS_NEGOCIO.md), [08](08_PRUEBAS.md), [10](10_DECISIONES.md), [modulos/REPORTES](modulos/REPORTES.md), [modulos/CONTADORES](modulos/CONTADORES.md), [modulos/GASTOS](modulos/GASTOS.md).

### TASK-046

**Inicio con el negocio de un vistazo y pendientes de hoy.** P2 · esfuerzo medio · riesgo bajo (solo lectura) · Aprobada el 2026-12-16 ([DEC-060](10_DECISIONES.md)) · **Implementada; falta verla en la app.**

- **Objetivo y cambio:** que Inicio diga cómo va el negocio y qué hay que atender hoy, sin quitar los gráficos que se usan.
- **Archivos y métodos:** [ResumenInicioService](../../src/main/java/com/misgastos/service/ResumenInicioService.java) (`negocio`, `pendientes`) · [InicioController](../../src/main/java/com/misgastos/controller/InicioController.java) (`mostrarNegocio`) · [DashboardController](../../src/main/java/com/misgastos/controller/DashboardController.java) · [inicio.fxml](../../src/main/resources/fxml/inicio.fxml) · `styles.css`.
- **Reglas a conservar:** REP-005, REP-006 y REP-011 (las cifras salen del Tablero y del Análisis sin cambiarlos); nueva REP-012.
- **Aceptación:** (a) utilidad, gastos y resultado iguales a los del Tablero del mes — cumplido con datos inventados (`ResumenInicioServiceTest`); (b) alertas de la última quincena cerrada, separadas por tipo — cumplido; (c) utilidad de 12 meses por suma de quincenas — cumplido; (d) pendientes con presupuestos ≥ 80 % y nómina a 2 días o menos, con sus quincenas 1–15/16–fin — cumplido; (e) sin permiso de negocios Inicio no cambia — cumplido en captura; (f) verlo en la app con datos reales — pendiente.
- **Documentación:** [03](03_INDICE_CLASES.md), [06](06_REGLAS_NEGOCIO.md), [08](08_PRUEBAS.md), [10](10_DECISIONES.md), [13](13_HISTORIAL_CAMBIOS.md), [modulos/REPORTES](modulos/REPORTES.md).

### TASK-047

**Exportar e importar el plano del casino.** P2 · esfuerzo bajo · riesgo bajo (importar no guarda nada por sí solo) · Aprobada el 2026-12-17 ([DEC-061](10_DECISIONES.md)) · **Implementada; falta verla en la app.**

- **Objetivo y cambio:** sacar el plano a un archivo y volver a cargarlo, por ejemplo al actualizar el programa.
- **Archivos y métodos:** [ArchivoPlano](../../src/main/java/com/misgastos/service/ArchivoPlano.java) (`escribir`, `leer`) · [BiPlanoController](../../src/main/java/com/misgastos/controller/BiPlanoController.java) (`handleExportarPlano`, `handleImportarPlano`, `aplicarArchivo`, `puedeUsarArchivo`) · [bi-plano.fxml](../../src/main/resources/fxml/bi-plano.fxml) (botón «Exportar o importar»).
- **Reglas a conservar:** REP-007 (al guardar se valida todo igual); nueva REP-013.
- **Ampliación ([DEC-062](10_DECISIONES.md)):** importar pregunta y guarda de una vez (`importarYGuardar`, `guardarAhora`); aviso al salir con cambios sin guardar ([SalidaConCambios](../../src/main/java/com/misgastos/controller/SalidaConCambios.java), `BiPlanoController.confirmarSalida`, `DashboardController.puedeDejarVistaActual` en `cargarVista`, `cargarVistaConSubMenu`, `cargarVistaConRegreso` y `handleCerrarSesion`). (d) sin cambios se sale sin preguntar — cumplido (`BiPlanoVistaTest.sinCambiosSeSaleSinPreguntar`); (e) importar y guardar, y el aviso con sus tres botones, en la app — pendiente.
- **Aceptación:** (a) exportar y leer de vuelta da el mismo plano, con saltos de línea de Windows y nombres con tabulador — cumplido (`ArchivoPlanoTest`); (b) archivo ajeno, línea mal escrita, máquina repetida y plano sin contorno se rechazan con mensaje — cumplido (`ArchivoPlanoTest`); (c) exportar desde la app, importar en otra base con las mismas máquinas y guardar — pendiente.
- **Documentación:** [03](03_INDICE_CLASES.md), [06](06_REGLAS_NEGOCIO.md), [08](08_PRUEBAS.md), [10](10_DECISIONES.md), [13](13_HISTORIAL_CAMBIOS.md), [modulos/REPORTES](modulos/REPORTES.md).

### TASK-048

**Puestos de la ruleta como máquinas en inteligencia de negocios.** P2 · esfuerzo medio · riesgo medio (cambian cifras estimadas: reparto de gastos, mediana, zonas) · Aprobada el 2026-12-17 ([DEC-063](10_DECISIONES.md)) · **Implementada; falta verla en la app.**

- **Objetivo y cambio:** cada puesto de la ruleta cuenta como una máquina en Tablero, Análisis, Plano (modo análisis), Inicio, Rentabilidad e Informe de negocios; «Ruleta (total)» queda como resumen.
- **Archivos y métodos:** [TableroBiService](../../src/main/java/com/misgastos/service/TableroBiService.java) (`tablero`, `tendencias`, `historia`, `fueraDeServicio`, `conclusion`) · [MapaCalorService](../../src/main/java/com/misgastos/service/MapaCalorService.java) (`mapa`, `zonaDeLaRuleta`, `lugarDeLaRuleta`, `casinoPorDia`) · [ResumenInicioService.negocio](../../src/main/java/com/misgastos/service/ResumenInicioService.java) · [RentabilidadBiService.recuperacion](../../src/main/java/com/misgastos/service/RentabilidadBiService.java) · [InformeBiService](../../src/main/java/com/misgastos/service/InformeBiService.java) (`notaRuleta`) · textos de [BiTableroController](../../src/main/java/com/misgastos/controller/BiTableroController.java), [BiAnalisisController](../../src/main/java/com/misgastos/controller/BiAnalisisController.java), [BiPlanoController](../../src/main/java/com/misgastos/controller/BiPlanoController.java) (`notaRuleta`).
- **Reglas a conservar:** CON-004 (utilidad igual al Informe Casino), suma exacta del reparto (REP-011); nueva REP-014.
- **Aceptación:** (a) puestos en la lista, total sin doble conteo y «Ruleta (total)» = suma de puestos — cumplido (`TableroBiServiceTest.losPuestosDeLaRuletaVanComoMaquinasYLaRuletaEsResumen`); (b) mediana y orden con los puestos — cumplido; (c) cada puesto con su parte de gastos y suma exacta — cumplido; (d) historia sin línea de ruleta sumada y suma igual al Informe Casino — cumplido; (e) zona de la ruleta, fuera de zonas y sin ruleta — cumplido (`MapaCalorServiceTest`); (f) Inicio sin la fila de ruleta en el top e informe con zonas que cuadran — cumplido; (g) verlo en la app con datos reales — pendiente.
- **Documentación:** [03](03_INDICE_CLASES.md), [06](06_REGLAS_NEGOCIO.md), [08](08_PRUEBAS.md), [10](10_DECISIONES.md), [13](13_HISTORIAL_CAMBIOS.md), [modulos/REPORTES](modulos/REPORTES.md).

### TASK-049

**Tareas con avisos, fase 1.** P2 · esfuerzo medio · riesgo bajo (módulo nuevo, tabla nueva, no cambia cifras) · Aprobada el 2026-12-18 ([DEC-067](10_DECISIONES.md)) · **Implementada; falta verla en la app.**

- **Objetivo y cambio:** anotar tareas del negocio con responsable y fecha, y avisar a tiempo.
- **Archivos y métodos:** [V26](../../src/main/resources/db/migraciones/V26.sql) · [Tarea](../../src/main/java/com/misgastos/model/Tarea.java) · [TareaService](../../src/main/java/com/misgastos/service/TareaService.java) · [TareasController](../../src/main/java/com/misgastos/controller/TareasController.java) + [tareas.fxml](../../src/main/resources/fxml/tareas.fxml) · [DialogoTarea](../../src/main/java/com/misgastos/controller/DialogoTarea.java) · [AvisoTareas](../../src/main/java/com/misgastos/controller/AvisoTareas.java) · `DashboardController` (`handleTareas`, `iniciarAvisoTareas`, `revisarTareas`, `mostrarVentanaTareas`) · `InicioController.mostrarTareas` · `Ventana.TAREAS`.
- **Reglas:** nuevas TAR-001 a TAR-009.
- **Aceptación:** (a) aviso de lunes a jueves — cumplido (`TareaServiceTest.elAvisoCaeSiempreDeLunesAJueves`); (b) obligatorios y responsable por defecto — cumplido; (c) permisos de editar, borrar, cerrar y reabrir — cumplido; (d) avisos propios, Alta de otros y vencidas para el Administrador general — cumplido; (e) Tareas para todos, también con permisos guardados — cumplido (`VentanaTareasTest`); (f) V26 sobre bases anteriores — cumplido (`MigracionesActualizacionTest`); (g) usar la pantalla, el número del menú, Inicio y la ventana al entrar en la app — pendiente.
- **Siguientes fases:** las tareas repetidas se hicieron en [TASK-050](#task-050) y el calendario en [TASK-051](#task-051); el aviso de Windows y las automáticas siguen sin aprobar.
- **Documentación:** [03](03_INDICE_CLASES.md), [04](04_BASE_DATOS.md), [05](05_MIGRACIONES.md), [06](06_REGLAS_NEGOCIO.md), [08](08_PRUEBAS.md), [10](10_DECISIONES.md), [13](13_HISTORIAL_CAMBIOS.md), [modulos/TAREAS](modulos/TAREAS.md).

### TASK-050

**Tareas fijas, fase 2 de Tareas.** P2 · esfuerzo medio · riesgo bajo (tabla y columnas nuevas; registra gastos solo cuando el usuario lo pide) · Aprobada el 2026-12-18 ([DEC-068](10_DECISIONES.md)) · **Implementada; falta verla en la app.**

- **Objetivo y cambio:** anotar una vez lo que se repite y que el programa lo vuelva a poner pendiente cada periodo; «Ya lo hice» puede registrar el gasto; exportar e importar para actualizar el programa.
- **Archivos y métodos:** [V27](../../src/main/resources/db/migraciones/V27.sql) · [TareaFija](../../src/main/java/com/misgastos/model/TareaFija.java) · [TareaFijaService](../../src/main/java/com/misgastos/service/TareaFijaService.java) · [ArchivoTareas](../../src/main/java/com/misgastos/service/ArchivoTareas.java) · [DialogoTareaFija](../../src/main/java/com/misgastos/controller/DialogoTareaFija.java) · [DialogoHecho](../../src/main/java/com/misgastos/controller/DialogoHecho.java) · pestaña «Fijas» y «Exportar o importar» en [TareasController](../../src/main/java/com/misgastos/controller/TareasController.java) · `DashboardController.crearPeriodosFijos`.
- **Reglas:** nuevas TAR-011 a TAR-018.
- **Aceptación:** (a) fechas por frecuencia con días que no existen y bisiesto — cumplido (`TareaFijaServiceTest.laFechaLimiteDeCadaFrecuenciaYLosDiasQueNoExisten`); (b) un periodo una sola vez, solo el actual, pausada no crea — cumplido; (c) gasto registrado y, si falla, la tarea sigue pendiente — cumplido; (d) editar no toca lo creado y borrar con historial pausa — cumplido; (e) archivo ida y vuelta e importación sin duplicar, con usuario y categoría inexistentes — cumplido; (f) V27 sobre bases anteriores — cumplido (`MigracionesActualizacionTest`); (g) usar la pestaña, «Ya lo hice» con gasto real en Mis Gastos y exportar o importar en la app — pendiente.
- **Documentación:** [03](03_INDICE_CLASES.md), [04](04_BASE_DATOS.md), [05](05_MIGRACIONES.md), [06](06_REGLAS_NEGOCIO.md), [08](08_PRUEBAS.md), [10](10_DECISIONES.md), [13](13_HISTORIAL_CAMBIOS.md), [modulos/TAREAS](modulos/TAREAS.md).

### TASK-051

**Calendario del negocio, fase 3 de Tareas.** P2 · esfuerzo medio · riesgo bajo (solo lee; sin migración) · Aprobada el 2026-12-18 ([DEC-069](10_DECISIONES.md)) · **Implementada; falta verla en la app.**

- **Objetivo y cambio:** ver día por día las tareas, las fijas y sus pagos, los días de pago y los festivos, y actuar desde el día.
- **Archivos y métodos:** [CalendarioService](../../src/main/java/com/misgastos/service/CalendarioService.java) · [CalendarioController](../../src/main/java/com/misgastos/controller/CalendarioController.java) + [calendario.fxml](../../src/main/resources/fxml/calendario.fxml) · `Ventana.CALENDARIO` · `DashboardController.handleCalendario` · `DialogoTarea.pedir` con fecha · `DialogoHecho.preguntar`.
- **Reglas:** nuevas TAR-019 a TAR-025.
- **Aceptación:** (a) tareas en su día, altas primero y vencidas sin moverse — cumplido (`CalendarioServiceTest`); (b) días de pago el 1 y el 16, festivos y licencia solo para el Administrador general — cumplido; (c) periodos futuros sin repetir los creados y sin pasar de 12 meses — cumplido; (d) vistas de mes y semana dibujadas en memoria — revisado; (e) usarlo en la app — pendiente.
- **Ajuste DEC-070:** texto y días de pago editables por administradores (V28) y festivos de Colombia calculados cuando no están cargados — cumplido (`CalendarioServiceTest`, 5/5); verlo en la app — pendiente.
- **Ajuste DEC-071:** clic derecho en días y tareas, pago desde el día (cada mes o solo esa fecha, V29), sin «Editar pagos» y nombres en dos líneas — cumplido (`CalendarioServiceTest`, 6/6, y dibujo en memoria); usar el clic derecho en la app — pendiente.
- **Ajuste DEC-072:** notas del día (solo ese día, cada mes o cada año, con color) en lugar de días de pago; conversión de los pagos guardados (V30); nombres sin cortarse — cumplido (`CalendarioServiceTest` 6/6, pruebas de V30 y dibujo en memoria); escribir, editar y borrar notas en la app — pendiente.
- **Abierto:** decidir si TAR-007 (aviso corrido al jueves por los pagos del viernes) cambia ahora que los pagos son el 1 y el 16.
- **Documentación:** [03](03_INDICE_CLASES.md), [06](06_REGLAS_NEGOCIO.md), [08](08_PRUEBAS.md), [10](10_DECISIONES.md), [13](13_HISTORIAL_CAMBIOS.md), [modulos/TAREAS](modulos/TAREAS.md).

## Estrategia de pruebas y autorización futura

### Aislamiento verificable

1. Asignar una raíz temporal exclusiva por ejecución, fuera de las rutas efectivas de producción. Resolver rutas reales y enlaces o puntos de reanálisis. Exigir que base, plantilla, journals, WAL/SHM, respaldos, pendientes, salidas y diagnósticos estén contenidos en la raíz. Aislar preferencias y almacenamiento de sesión/licencia de usuario. Si falta un valor, no usar defaults de la aplicación.
2. Verificar antes del contexto Spring y de JDBC todos los perfiles y precedencias relevantes: propiedades, variables de entorno, argumentos, rutas de launcher y conexiones auxiliares. Rechazar perfiles ambiguos y cualquier URL que no identifique una base SQLite sintética local dentro de la raíz. Impedir también el acceso real por permisos de proceso o cuenta de ensayo si el entorno lo permite; en caso contrario, exigir una barrera equivalente comprobada antes de lanzar aplicación o integración.
3. Usar fixtures creados desde cero y marcadores ficticios. Nunca usar la base productiva ni copias, plantillas o exportaciones de procedencia sin verificar. Mantener los fixtures y resultados identificados por ejecución, commit base y cambios locales.
4. Autorizar por separado las ejecuciones futuras. Antes de autorizar integrar o abrir SQLite, guardar evidencia del control de rutas y, si se propone un semáforo de arranque, comprobar primero un preflight sin JDBC. Detener ante cualquier ruta fuera del entorno, uso de datos reales, fallback, incertidumbre de precedencia o necesidad de permisos adicionales.

### Capas de verificación

| Tipo | Reutilizar | Añadir y comprobar |
|---|---|---|
| Unitarias y regresión | `CalculadoraReciboTest`, `ReciboServiceTest`, `HorasQuincenaServiceTest`, `HorasExtraReglaTest`, `HorasPapelReglaTest`, `NovedadesQuincenaTest`, `ParametroNominaServiceTest` | Ensamblaje RN/HEN, quincena parcial, tarifas, fracciones, negativos y redondeos. Comparar entradas, conceptos, totales y neto. |
| Integración SQLite | `LecturaServiceUtilidadTest`, pruebas de edición/intercambio de programación como caracterización | Atomicidad de lectura, copia y auditoría; cambio mínimo de semana y rollback; FK por conexión. La prueba `MisGastosApplicationTests` exige revisar aislamiento antes de habilitarla. |
| Migraciones | Historial V1–V17 como referencia | Crear sintéticos vacíos y antiguos, comparar metadatos, probar falta de recurso, historial extraño, huérfanos, error intermedio e instalación sin plantilla. |
| Respaldo y restauración | Contrato de DT-001 y SEG-005 | Fallos en cada transición, WAL, candidato no confirmado, restauración incompatible y original recuperable. |
| Seguridad | Matriz SEG-001–003 | Roles y sesion activa, revocación, rate limit, validación de logs y ACL, denegación destructiva por UI y servicio. |
| Excel y PDF | `TurnosImportServiceTest`, `TurnosExportServiceTest`, `ReciboExportacionServiceTest`, `ComprobanteNominaServiceTest`, `ReciboPdfTest` | Libros externos sintéticos, errores de recurso y reintento, estado de filtros, contenido y totales entre formatos. |
| Rendimiento | Rutas priorizadas por DT-010 | Medir conteo SQL, plan en base sintética, tiempo en hilo JavaFX y latencia de interacción, heap y tamaño de salida. Comparar antes/después con la misma carga, sin imponer objetivos cuantitativos sin línea base. |

## Control de cambios y recuperación

1. Consultar estado, HEAD y diferencias de Git por alcance. Registrar archivos modificados o sin seguimiento por el usuario. No mover, esconder, sobrescribir o revertir trabajo preexistente.
2. Identificar la línea base como **HEAD más estado local**. Guardar evidencia de qué fixtures y cambios pertenecen a la intervención. Si se necesita una línea base versionada o ámbito aislado adicional, acordarlo antes de implementar.
3. Implementar una tarea o un segmento revisable. Registrar resultado esperado, reglas afectadas, decisión, alcance de archivos y rollback antes de editar. Revisar el diff antes de aceptar.
4. Validar en entorno sintético conforme a las dependencias del backlog. Comparar resultados y registrar pruebas ejecutadas, alcance pendiente y cualquier diferencia intencional.
5. Recuperar cambios de código por parche inverso acotado al cambio propio, previa comprobación del diff. Si hay cambios de datos en una futura ejecución, restaurar una instantánea validada con el procedimiento aprobado o aplicar una migración correctiva autorizada. No improvisar un downgrade sobre datos ya migrados.
6. Actualizar documentación del caso de uso, decisión, pruebas y estado. Mantener `AGENTS.md` sincronizado solo si cambian protocolo o puntos de navegación. No registrar como resuelto un hallazgo sin evidencia.

## Quick Wins

- **[TASK-025](#task-025):** invalidar la exportación del resultado anterior ante filtros inválidos o error.
- **[TASK-026](#task-026):** cierre garantizado de recursos de Excel y PDF en las rutas comprobadas.
- **[TASK-027](#task-027):** retirar comentarios obsoletos tras comprobar el equivalente; cualquier retiro de código activo queda sujeto a referencias FXML/Spring y pruebas.

No anteceden a los controles críticos de protección e integridad. Pueden prepararse en paralelo tras el aislamiento si no desplazan el bloque P0.

## Primera intervención — TASK-001

**Objetivo y justificación.** Crear un preflight verificable antes de que se inicialice Spring, JDBC o el launcher de pruebas. Es el prerrequisito de los ensayos que permiten cerrar DT-001, DT-002 y DT-003 sin tocar una instalación real.

**Archivos a revisar.** [MisGastosLauncher.java](../../src/main/java/com/misgastos/MisGastosLauncher.java#L104), [MisGastosApplication.java](../../src/main/java/com/misgastos/MisGastosApplication.java#L54), [SQLiteConfig.java](../../src/main/java/com/misgastos/config/SQLiteConfig.java#L17), [configuración de referencia](../../src/main/resources/application.properties) y puntos de entrada bajo `src/test/java` y recursos de prueba, si existen. Revisar estos archivos de producción solo para identificar rutas y precedencia.

**Cambios que podrán autorizarse después.** Un preflight, fixtures y configuración exclusivamente de pruebas dentro de la raíz acordada y, si se solicita, el ajuste de documentación pertinente. La ubicación exacta y cualquier cambio de arranque de prueba se aprueban como parte de esa intervención.

**Cambios prohibidos.** Abrir, copiar o reutilizar la base real; usar una plantilla de origen no acreditado; cambiar arranque, configuración, esquema, reglas o archivos de producción; habilitar una ejecución que pueda iniciar Spring o JDBC antes de superar la comprobación.

**Aceptación verificable.**

1. El preflight acepta únicamente un destino SQLite sintético en una raíz temporal identificada. Registra rutas efectivas de base, plantilla, WAL/SHM, respaldos, restauración pendiente y exportaciones, junto con el aislamiento de preferencias.
2. Ausencia de configuración, URL ambigua, override heredado, enlace o ruta fuera del directorio y pendiente de procedencia incierta se rechazan **antes de abrir JDBC**, iniciar Spring o copiar archivos.
3. Los casos positivos y negativos del preflight son ejecutables sin una base real. La ejecución integrada queda bloqueada hasta comprobar el aislamiento y recibir autorización específica.
4. Queda evidencia de la raíz y el perfil de prueba elegidos, el HEAD, los cambios preexistentes y la lista de entradas que podrán ejecutarse.

**Cuándo detenerse.** Si hay una ruta no identificada, una preferencia compartida, un fallback al launcher habitual, un fixture de origen incierto, un cambio necesario en producción o falta de autorización para probar. Documentar el punto exacto y conservar cerrada la ejecución.

**Prompt breve para la ejecución posterior.**

> Implementa TASK-001 en la infraestructura de pruebas autorizada. Crea un preflight previo a Spring, JDBC y cualquier copia. Permite solo destinos sintéticos dentro de una raíz aislada, verifica precedencias y rechaza rutas externas o ambiguas. Conserva cambios ajenos y no abras ni uses bases, plantillas o preferencias reales. Ejecuta solo verificaciones expresamente autorizadas y entrega evidencia de aceptación o del bloqueo.
