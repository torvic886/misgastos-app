# Deuda técnica consolidada — fases 1 a 8

24 hallazgos. **Gravedad** describe el impacto. **Prioridad** ordena la intervención. **Esfuerzo** estima el trabajo y **riesgo de intervención** estima cuánto comportamiento puede verse afectado. Los estados se basan en revisión estática. No se registró evidencia de implementación de una solución para estos hallazgos.

- **P0** · Protección e integridad crítica de datos.
- **P1** · Seguridad y exactitud funcional de alto impacto.
- **P2** · Mantenibilidad, consistencia y rendimiento.
- **P3** · Mejoras menores y evolución técnica.

| ID | Módulo | Gravedad | Prioridad | Esfuerzo | Riesgo de intervención |
|---|---|---|---|---|---|
| [DT-001](#dt-001) | Seguridad y persistencia | Crítica | P0 | alto | alto |
| [DT-002](#dt-002) | Persistencia | Alta | P0 | alto | alto |
| [DT-003](#dt-003) | Persistencia | Alta | P0 | medio | alto |
| [DT-004](#dt-004) | Nómina | Alta | P1 | bajo | alto |
| [DT-005](#dt-005) | Nómina | Alta | P1 | alto | alto |
| [DT-006](#dt-006) | Nómina y turnos | Alta | P1 | alto | alto |
| [DT-007](#dt-007) | Persistencia | Media | P2 | medio | alto |
| [DT-008](#dt-008) | Seguridad y privacidad | Alta | P1 | medio | medio |
| [DT-009](#dt-009) | Arquitectura, clientes y reportes | Media | P2 | medio | medio |
| [DT-010](#dt-010) | Gastos, contadores, informes y turnos | Media | P2 | medio | medio |
| [DT-011](#dt-011) | Gastos y clientes | Media | P2 | medio | medio |
| [DT-012](#dt-012) | Reportes e interfaz | Baja | P3 | bajo | bajo |
| [DT-013](#dt-013) | Infraestructura JavaFX | Media | P2 | medio | medio |
| [DT-014](#dt-014) | Clientes y billeteros | Media | P2 | medio | alto |
| [DT-015](#dt-015) | Seguridad y sesiones | Alta | P1 | medio | medio |
| [DT-016](#dt-016) | Seguridad y operaciones destructivas | Alta | P1 | alto | alto |
| [DT-017](#dt-017) | Importaciones | Media | P2 | medio | medio |
| [DT-018](#dt-018) | Dependencias e importaciones | Media | P2 | medio | medio |
| [DT-019](#dt-019) | Seguridad y autenticación | Media | P2 | medio | medio |
| [DT-020](#dt-020) | Reportes y consultas | Media | P2 | bajo | bajo |
| [DT-021](#dt-021) | Contadores | Alta | P1 | medio | medio |
| [DT-022](#dt-022) | Reportes Excel y PDF | Media | P2 | bajo | bajo |
| [DT-023](#dt-023) | Billeteros y reportes | Media | P2 | medio | alto |
| [DT-024](#dt-024) | Turnos y nómina | Media | P2 | alto | alto |
| [DT-025](#dt-025) | Turnos | Alta (resuelto) | P1 | bajo | medio |

### DT-001

**Respaldo y restauración.** Copia previa solo del archivo principal; se eliminan auxiliares antes de reemplazar. Fallback manual a copia en caliente y pendiente visible antes de confirmación. Pérdida posible bajo WAL, interrupción o fallo de reemplazo. [MisGastosLauncher:213](../../src/main/java/com/misgastos/MisGastosLauncher.java#L213) · [MisGastosLauncher:267](../../src/main/java/com/misgastos/MisGastosLauncher.java#L267) · [RespaldoController:329](../../src/main/java/com/misgastos/controller/RespaldoController.java#L329) · [RespaldoController:365](../../src/main/java/com/misgastos/controller/RespaldoController.java#L365) La copia pendiente queda visible antes de confirmar. El reinicio no revalida el esquema completo y quick_check no cubre FK. Respaldo manual y de turnos admiten copia simple ante fallo. [RespaldoController:365](../../src/main/java/com/misgastos/controller/RespaldoController.java#L365) · [RespaldoController:445](../../src/main/java/com/misgastos/controller/RespaldoController.java#L445) · [TurnosRespaldoService:44](../../src/main/java/com/misgastos/service/TurnosRespaldoService.java#L44) · [MisGastosLauncher:257](../../src/main/java/com/misgastos/MisGastosLauncher.java#L257)

- **Verificación:** Orden confirmado; pérdida efectiva pendiente.
- **Impacto:** pérdida o reemplazo no confirmado de la base.
- **Propuesta:** Separar preparación y confirmación, usar instantánea consistente, revalidar y conservar el original recuperable.
- **Aceptación:** Cualquier interrupción conserva un original recuperable o una restauración validada.
- **Pruebas sintéticas:** Interrumpir antes de confirmar y durante copia, reemplazo y migración posterior; incluir WAL activo.
- **Dependencias:** DT-002/003/008.
- **Decisión pendiente:** DEC-009 aprobada 2026-12-08.
- **Implementación:** corrección parcial 2026-12-08 ([TASK-003](11_PLAN_MEJORAS.md#task-003), fase 1): copias consistentes y verificadas sin alternativa de copia directa. Fase 2 (TASK-004, TASK-005): revalidación antes de aplicar, `-wal` consolidado antes de quitar auxiliares y reemplazo atómico. Fase 3: vuelta automática a la copia previa si la base restaurada no abre el programa o sus migraciones fallan, con aviso en pantalla. Acceso exclusivo con bloqueo de instancia única. Pendiente: verificación manual y prueba de interrupción real.

### DT-002

**Autoridad del esquema.** V1 implícita, Hibernate update e inicialización SQL habilitada. Cinco columnas JPA sin migración explícita. Esquemas diferentes y fallo al retirar update. [MigracionesBase:49](../../src/main/java/com/misgastos/MigracionesBase.java#L49) · [Cliente:23](../../src/main/java/com/misgastos/model/Cliente.java#L23) · [Empleado:38](../../src/main/java/com/misgastos/model/Empleado.java#L38) El launcher migra antes de configurar la URL habitual y una V1 parcial puede ser adoptada basándose en usuarios. [MisGastosLauncher:137](../../src/main/java/com/misgastos/MisGastosLauncher.java#L137) · [MigracionesBase:49](../../src/main/java/com/misgastos/MigracionesBase.java#L49)

- **Verificación:** Confirmada por [EsquemaMigracionesTest](../../src/test/java/com/misgastos/EsquemaMigracionesTest.java) (2026-12-08): seis columnas sin migración (ahora en V18) y la plantilla sin `gastos.fecha_eliminacion` ni `gastos.nombre_persona`, por lo que una instalación limpia fallaba en V7. Plantilla corregida: plantilla + V2–V18 cubre todas las entidades.
- **Impacto:** deriva del esquema y fallos al actualizar.
- **Propuesta:** Completar línea base, comprobar instalación y actualización y después retirar Hibernate como escritor de DDL.
- **Aceptación:** Ambas rutas convergen a las mismas tablas, columnas y restricciones.
- **Pruebas sintéticas:** Instalación limpia con y sin plantilla y actualización de una V1 parcial.
- **Dependencias:** DT-001/003/007.
- **Decisión pendiente:** DEC-008 (pasos 1, 2, 3a y 4 aprobados; falta 3b, retirar `update`).
- **Implementación:** parcial. V18, plantilla corregida y prueba de esquema en verde (tablas y columnas). Desde 2026-12-10 cada arranque informa en el registro las tablas y columnas que faltan antes de que Hibernate las complete ([RevisionBase](../../src/main/java/com/misgastos/diagnostico/RevisionBase.java), DEC-008 3a). Restricciones e índices sin comparar; `ddl-auto=update` sigue activo; `validate` rechaza `integer` contra `bigint` incluso en instalación limpia.

### DT-003

**Integridad referencial por conexión.** URL normal habilita FK; migrador abre conexión aparte y no comprueba integridad después. Reconstrucción puede arrastrar huérfanos; activar FK sin revisar orden puede abortar. [MisGastosLauncher:140](../../src/main/java/com/misgastos/MisGastosLauncher.java#L140) · [MigracionesBase:35](../../src/main/java/com/misgastos/MigracionesBase.java#L35) · [SQLiteConfig:17](../../src/main/java/com/misgastos/config/SQLiteConfig.java#L17) SQLiteConfig aplica el ajuste a una conexión prestada y continúa ante fallo. El migrador abre su conexión aparte. [SQLiteConfig:17](../../src/main/java/com/misgastos/config/SQLiteConfig.java#L17) · [MigracionesBase:35](../../src/main/java/com/misgastos/MigracionesBase.java#L35)

- **Verificación:** Configuración por ruta confirmada. Desde 2026-12-10 cada arranque cuenta los huérfanos por relación (entidades y llaves declaradas) y los escribe en el registro sin borrarlos ([RevisionBase](../../src/main/java/com/misgastos/diagnostico/RevisionBase.java), DEC-008 paso 4).
- **Impacto:** huérfanos o reconstrucciones incompatibles.
- **Propuesta:** Definir política por conexión y revisar orden de reconstrucciones V6/V8 antes de exigir FK.
- **Aceptación:** Rutas verificadas y migración rechaza o trata huérfanos conforme al contrato.
- **Pruebas sintéticas:** Reconstrucciones con FK activas, huérfanos y rollback.
- **Dependencias:** DT-001/002/007.
- **Decisión pendiente:** DEC-008 (qué hacer con los huérfanos que aparezcan).
- **Implementación:** parcial: detección e informe; sin tratamiento ni exigencia de FK en el migrador.

### DT-004

**Discrepancia RN/HEN.** Servicio suma HEN a RN; comentario indica exclusión y PDF muestra la suma. Importe y minutos de recargo pueden diferir del acuerdo funcional. [ReciboService:77](../../src/main/java/com/misgastos/service/ReciboService.java#L77) · [ReciboPdf:143](../../src/main/java/com/misgastos/service/diseno/ReciboPdf.java#L143) El clasificador separa RN y HEN; el armado del recibo los suma en RN y el PDF muestra los minutos combinados. [HorasQuincenaService:121](../../src/main/java/com/misgastos/service/HorasQuincenaService.java#L121) · [ReciboService:77](../../src/main/java/com/misgastos/service/ReciboService.java#L77) · [ReciboPdf:143](../../src/main/java/com/misgastos/service/diseno/ReciboPdf.java#L143)

- **Verificación:** Discrepancia confirmada; intención pendiente.
- **Impacto:** diferencias en importes y presentación del recibo.
- **Propuesta:** Aprobar la política RN/HEN antes de tocar cálculo o presentación.
- **Aceptación:** Minutos, importes, base de deducción y PDF concilian con el caso aprobado.
- **Pruebas sintéticas:** Prueba integrada con RN y HEN en una quincena y comparación de líneas de PDF.
- **Dependencias:** DT-005/006.
- **Decisión pendiente:** DEC-001.
- **Implementación:** abierta, sin evidencia de corrección.

### DT-005

**Liquidación histórica mutable.** Comprobante persiste; cálculo usa ficha, programación y vigencias consultadas de nuevo. Reimpresión con mismo número puede cambiar importes. [ReciboService:47](../../src/main/java/com/misgastos/service/ReciboService.java#L47) · [ReciboExportacionService:22](../../src/main/java/com/misgastos/service/ReciboExportacionService.java#L22) El folio persiste y los importes se calculan de nuevo con la ficha, los parámetros y la programación disponibles. [ReciboService:47](../../src/main/java/com/misgastos/service/ReciboService.java#L47) · [ReciboExportacionService:22](../../src/main/java/com/misgastos/service/ReciboExportacionService.java#L22)

- **Verificación:** Recálculo confirmado; diferencia real entre emisiones pendiente.
- **Impacto:** importe histórico mutable con folio estable.
- **Propuesta:** Acordar instantánea, versionado o política de reemisión.
- **Aceptación:** Reimpresión conserva la evidencia de la emisión o identifica la revisión de forma inequívoca, según decisión.
- **Pruebas sintéticas:** Reimprimir tras cambiar salario, horario y tarifa sintéticos.
- **Dependencias:** DT-004/006.
- **Decisión pendiente:** DEC-007.
- **Implementación:** abierta, sin evidencia de corrección.

### DT-006

**Jornada, extras y días de nómina.** Tope fijo pese a parámetro, festivo tiene prioridad, días y minutos se calculan por separado, tarifas al cierre. Resultados inesperados en cortes, ausencias y altas/retiros. [HorasQuincenaService:63](../../src/main/java/com/misgastos/service/HorasQuincenaService.java#L63) · [HorasQuincenaService:121](../../src/main/java/com/misgastos/service/HorasQuincenaService.java#L121) · [ReciboService:74](../../src/main/java/com/misgastos/service/ReciboService.java#L74) Tope fijo pese a clave editable, prioridad festiva, días y minutos separados, tarifas al cierre. El exceso diario elegible puede no agotar el semanal. [HorasQuincenaService:63](../../src/main/java/com/misgastos/service/HorasQuincenaService.java#L63) · [HorasQuincenaService:226](../../src/main/java/com/misgastos/service/HorasQuincenaService.java#L226) · [ReciboService:74](../../src/main/java/com/misgastos/service/ReciboService.java#L74)

- **Verificación:** Reglas divergentes confirmadas; política pendiente.
- **Impacto:** diferencias en quincenas con cortes o novedades.
- **Propuesta:** Resolver las decisiones por separado con ejemplos aprobados.
- **Aceptación:** Casos límite reproducen resultados aprobados por concepto y vigencia.
- **Pruebas sintéticas:** Extra festiva, cambio de jornada y tarifa, novedad con turno y quincena parcial.
- **Dependencias:** DT-004/005/024.
- **Avance 2026-12-09:** novedad con turno resuelta (DEC-004 A): la novedad prevalece y el turno no suma horas. Incapacidad y vacaciones pagadas aparte (DEC-019).
- **Avance 2026-12-11:** extras por turno (DEC-040): lo que pase de 7 h en cada turno, sin tope semanal ni lectura del mes vecino. Queda abierto: jornada desde el parámetro, prioridad festiva, altas/retiros y tarifas.
- **Decisión pendiente:** DEC-002 (solo la fuente de la jornada), DEC-003, DEC-005, DEC-006.
- **Implementación:** abierta, sin evidencia de corrección.

### DT-007

**Historial y parser de migraciones.** MAX(version), corte por archivo faltante, sin checksum, tolera duplicado por mensaje y divide por punto y coma. Versiones omitidas y SQL complejo mal separado. [MigracionesBase:75](../../src/main/java/com/misgastos/MigracionesBase.java#L75) · [MigracionesBase:106](../../src/main/java/com/misgastos/MigracionesBase.java#L106) · [MigracionesBase:161](../../src/main/java/com/misgastos/MigracionesBase.java#L161) MAX(version), parada en el primer hueco, tolerancia por texto y divisor simple. No valida historial ni definición de columna duplicada. [MigracionesBase:75](../../src/main/java/com/misgastos/MigracionesBase.java#L75) · [MigracionesBase:106](../../src/main/java/com/misgastos/MigracionesBase.java#L106) · [MigracionesBase:161](../../src/main/java/com/misgastos/MigracionesBase.java#L161)

- **Verificación:** Limitaciones del ejecutor confirmadas.
- **Impacto:** omisión de versiones o ejecución parcial de SQL complejo.
- **Propuesta:** Validar historial, definiciones y compatibilidad; adoptar un lector de sentencias fiable.
- **Aceptación:** Un historial inválido se rechaza explícitamente y una versión fallida conserva la anterior.
- **Pruebas sintéticas:** Hueco, versión futura, columna incompatible y SQL válido con separadores internos.
- **Dependencias:** DT-002/003.
- **Decisión pendiente:** DEC-008.
- **Implementación:** abierta, sin evidencia de corrección.

### DT-008

**Credenciales, sesiones y logs.** V5 comparte una credencial con una cuenta privilegiada, sesiones persistidas por valor y un DEBUG incluye identificador personal. Exposición local y privilegio vinculado a una credencial previa. [UsuarioService:69](../../src/main/java/com/misgastos/service/UsuarioService.java#L69) · [SesionRecordadaService:27](../../src/main/java/com/misgastos/service/SesionRecordadaService.java#L27) · [GastoService:350](../../src/main/java/com/misgastos/service/GastoService.java#L350) Nómina emite identificador interno, fecha y horas a INFO. Gastos registra identificador en DEBUG. Se mantiene la alerta de V5 y persistencia de sesiones de 6A. [HorasQuincenaService:247](../../src/main/java/com/misgastos/service/HorasQuincenaService.java#L247) · [GastoService:350](../../src/main/java/com/misgastos/service/GastoService.java#L350) · [SesionRecordadaService:102](../../src/main/java/com/misgastos/service/SesionRecordadaService.java#L102)

- **Verificación:** Emisión confirmada; permisos efectivos pendientes.
- **Impacto:** exposición local de información personal o material de sesión.
- **Propuesta:** Redactar al origen, verificar ACL y retención y revisar aprovisionamiento y revocación.
- **Aceptación:** Logs y diagnósticos omiten datos sensibles; copias y exportaciones quedan limitadas a actores autorizados.
- **Pruebas sintéticas:** Datos sintéticos trazables en perfiles ordinario/dev, dos cuentas locales y revocación.
- **Dependencias:** DT-001/015/019.
- **Decisión pendiente:** Sin nuevo acuerdo funcional registrado; coordinar DEC-009.
- **Implementación:** parcial 2026-12-10 ([DEC-024](10_DECISIONES.md), [TASK-012](11_PLAN_MEJORAS.md#task-012)): el registro ya no escribe cédulas completas (`DatoSensible.cedula` en GastoService y ClienteService), ni nombres de empleados (ProgramacionService, ModalSemanaController) ni el usuario completo de un inicio de sesión fallido; prueba sintética en `RegistroContextoTest`. Sesión recordada y permisos: [DEC-026](10_DECISIONES.md) (huella SHA-256 en la base, limpieza al arrancar y aviso de cuentas ajenas en la carpeta de datos; `SesionRecordadaHuellaTest`). Vía segura de soporte y recuperación lista ([DEC-027](10_DECISIONES.md)), previa a retirar la contraseña de fábrica. Siguen abiertos la credencial compartida de V5 ([TASK-013](11_PLAN_MEJORAS.md#task-013): cambio obligatorio y plantilla sin usuarios, pendientes). Respaldos exportados cifrados desde [DEC-028](10_DECISIONES.md). Desde 2026-12-27 `misgastos.db` de la raíz no se versiona; sus versiones anteriores, con gastos y usuarios, siguen en el historial de git (limpieza pendiente de decisión).

### DT-009

**Límites de capa y cohesión.** Clientes invoca repositorio; respaldo mezcla administración, UI y archivos; InformeService compone varios formatos. Coste de cambio y pruebas lentas o acopladas. [ClientesController:243](../../src/main/java/com/misgastos/controller/ClientesController.java#L243) · [RespaldoController:325](../../src/main/java/com/misgastos/controller/RespaldoController.java#L325) · [InformeService:683](../../src/main/java/com/misgastos/service/InformeService.java#L683) Clientes recarga todo el maestro después de editar. Informes vuelve a consultar para estadísticas y repite despacho por formato. Respaldo mezcla interacción y E/S. [ClientesController:849](../../src/main/java/com/misgastos/controller/ClientesController.java#L849) · [InformesController:619](../../src/main/java/com/misgastos/controller/InformesController.java#L619) · [InformeService:368](../../src/main/java/com/misgastos/service/InformeService.java#L368) · [RespaldoController:286](../../src/main/java/com/misgastos/controller/RespaldoController.java#L286)

- **Verificación:** Mezcla de responsabilidades confirmada. Desde 2026-12-11 hay pruebas de caracterización para mover responsabilidades sin cambiar resultados: `ClienteEdicionBorradoTest` (listar, borrar y editar clientes) e `InformePorCategoriaTest` (informe de texto por categoría). Avance 2026-12-11 (fase 5): `ClientesController` lista y elimina por `ClienteService.listarTodos`/`eliminar` y ya ningún controlador usa repositorios. Sin cambio funcional; el borrado sigue sin entrada en el registro de cambios ni comprobación de permisos en el servicio (DT-016), que requieren aprobación aparte. Siguen abiertos respaldo e informes.
- **Impacto:** cambios que atraviesan UI, datos, archivo y pruebas.
- **Propuesta:** Separar casos de uso concretos y consolidar un comparativo antes de generalizar.
- **Aceptación:** Se preservan filtros, orden, totales, permisos y selección de pantalla.
- **Pruebas sintéticas:** Caracterización de comparativo, edición de cliente y fallo de E/S.
- **Dependencias:** DT-001/010/012/016/020/022.
- **Decisión pendiente:** DEC-009 para respaldo.
- **Implementación:** abierta, sin evidencia de corrección.

### DT-010

**Contención, consultas y tamaño.** No se hallaron ajustes explícitos de pool/WAL/espera; MAX+1, consultas síncronas y carga de relaciones. Colisiones, bloqueo de UI o N+1 son riesgos por medir. [ComprobanteNominaService:69](../../src/main/java/com/misgastos/service/ComprobanteNominaService.java#L69) · [RegistroGastoController:232](../../src/main/java/com/misgastos/controller/RegistroGastoController.java#L232) · [ConsultaTotalesService:113](../../src/main/java/com/misgastos/service/ConsultaTotalesService.java#L113) Catálogo de producto por cambio de texto; historial por máquina; tres sumas por fecha; el modal vuelve a leer la semana y los avisos releen catálogos. [RegistroGastoController:211](../../src/main/java/com/misgastos/controller/RegistroGastoController.java#L211) · [LecturaService:235](../../src/main/java/com/misgastos/service/LecturaService.java#L235) · [GestionMaquinasController:175](../../src/main/java/com/misgastos/controller/GestionMaquinasController.java#L175) · [ReporteBilleteroService:195](../../src/main/java/com/misgastos/service/ReporteBilleteroService.java#L195) · [ModalSemanaController:185](../../src/main/java/com/misgastos/controller/ModalSemanaController.java#L185) · [CalendarioTurnosController:433](../../src/main/java/com/misgastos/controller/CalendarioTurnosController.java#L433)

- **Verificación:** Consultas repetidas confirmadas; latencia, memoria y N+1 ORM pendientes.
- **Impacto:** contención, latencia o carga de memoria por medir.
- **Propuesta:** Medir recorridos, reducir lecturas repetidas y agrupar consultas sin perder la lectura base anterior al rango.
- **Aceptación:** Equivalencia funcional y reducción medible en recorridos objetivo sobre la misma carga sintética.
- **Pruebas sintéticas:** Conteo SQL, tiempo de UI y memoria; tildes, misma fecha, primer delta, reinicios y avisos.
- **Dependencias:** DT-003/009/021/023/024.
- **Decisión pendiente:** Sin decisión nueva; DEC-008 si cambia el esquema.
- **Implementación:** abierta, sin evidencia de corrección. Avance 2026-12-10: el historial de gastos ya no carga toda la historia, solo el periodo Desde–Hasta ([DEC-037](10_DECISIONES.md)); sin medición de tiempos todavía. Avance 2026-12-10: las lecturas de todas las máquinas salen de una sola consulta ([DEC-038](10_DECISIONES.md)); N+1 confirmado y corregido en ese recorrido (14 → 2 consultas con 7 máquinas sintéticas), con prueba de equivalencia.

### DT-011

**Normalización, papelera y precisión.** Criterios por canal, nativo de frecuencia/corrección incluye eliminados, SQLite no asegura escala contractual. Agregados divergentes, duplicados lógicos o redondeos distintos. [GastoService:340](../../src/main/java/com/misgastos/service/GastoService.java#L340) · [GastoRepository:142](../../src/main/java/com/misgastos/repository/GastoRepository.java#L142) · [CorreccionDatosService:148](../../src/main/java/com/misgastos/service/CorreccionDatosService.java#L148) Corrección usa columna de enum y valores enlazados. Totales parametriza filtros JPQL; los UPDATE revisados pueden alcanzar gastos de papelera. [CorreccionDatosService:42](../../src/main/java/com/misgastos/service/CorreccionDatosService.java#L42) · [CorreccionDatosService:139](../../src/main/java/com/misgastos/service/CorreccionDatosService.java#L139) · [ConsultaTotalesService:144](../../src/main/java/com/misgastos/service/ConsultaTotalesService.java#L144) · [ClienteService:117](../../src/main/java/com/misgastos/service/ClienteService.java#L117)

- **Verificación:** Alcance nativo confirmado; sin evidencia de inyección en la muestra.
- **Impacto:** modificación involuntaria de históricos o totales inconsistentes.
- **Propuesta:** Conservar parametrización, declarar alcance y unificar validación y previsualización.
- **Aceptación:** Solo cambian las filas autorizadas y previsualizadas, con montos y claves preservados.
- **Pruebas sintéticas:** Entradas con puntuación, activas/eliminadas y alta desde UI/Excel.
- **Dependencias:** DT-014/016/023.
- **Decisión pendiente:** Confirmar política de papelera antes de cambiar conducta.
- **Implementación:** abierta, sin evidencia de corrección.

### DT-012

**Duplicación y código de alcance incierto.** Agregado JPQL repetido y exportaciones de gastos repartidas. ProductoNuevoResult e InformeGastosPdf sin referencias nominales externas halladas; reportes y producto-nuevo sin cargador literal localizado. Mantenimiento duplicado; falso positivo por framework. [GastoRepository:36](../../src/main/java/com/misgastos/repository/GastoRepository.java#L36) · [GastoRepository:153](../../src/main/java/com/misgastos/repository/GastoRepository.java#L153) · [ListaGastosController:424](../../src/main/java/com/misgastos/controller/ListaGastosController.java#L424) · [InformeGastosPdf:57](../../src/main/java/com/misgastos/service/diseno/InformeGastosPdf.java#L57) El bloque PDF comentado es candidato de limpieza. Vistas y clases sin uso literal requieren confirmación por FXML y Spring. [InformeService:1403](../../src/main/java/com/misgastos/service/InformeService.java#L1403) · [GastoRepository:153](../../src/main/java/com/misgastos/repository/GastoRepository.java#L153)

- **Verificación:** Duplicación confirmada; uso residual pendiente.
- **Impacto:** mantenimiento duplicado o retirada de código aún alcanzable.
- **Propuesta:** Caracterizar el equivalente vigente y consolidar solo duplicación con igual contrato.
- **Aceptación:** Salidas y rutas efectivas conservadas; cada retiro respaldado por referencias comprobadas.
- **Pruebas sintéticas:** Comparar salidas y reabrir vistas autorizadas.
- **Dependencias:** DT-009/022.
- **Decisión pendiente:** Sin nuevo acuerdo; confirmar alcance antes de retirar recursos.
- **Implementación:** abierta, sin evidencia de corrección.

### DT-013

**Ciclo de vida JavaFX y arranque alterno.** Controladores singleton con estado y segundo main que omite launcher. Reutilización de estado o ruta de arranque incompleta, por verificar en ejecución. [MisGastosApplication:54](../../src/main/java/com/misgastos/MisGastosApplication.java#L54) · [MisGastosApplication:209](../../src/main/java/com/misgastos/MisGastosApplication.java#L209) · [RegistroGastoController:69](../../src/main/java/com/misgastos/controller/RegistroGastoController.java#L69) Login y dashboard cargan escenas recíprocamente con beans Spring; modal semanal también es componente con estado. No se constató un ciclo de inyección entre servicios revisados. [LoginController:526](../../src/main/java/com/misgastos/controller/LoginController.java#L526) · [DashboardController:786](../../src/main/java/com/misgastos/controller/DashboardController.java#L786) · [ModalSemanaController:57](../../src/main/java/com/misgastos/controller/ModalSemanaController.java#L57)

- **Verificación:** Acoplamiento confirmado; efectos de estado pendientes. Revisión 2026-12-11: el empaquetado usa `MisGastosLauncher` (pom). El `main` de `MisGastosApplication` abre la `misgastos.db` de la carpeta del proyecto, mientras que el launcher siempre usa `~/MisGastos/misgastos.db`, también en modo dev. Redirigirlo haría que un arranque desde el IDE abriera y migrara la base real, así que no se cambió; requiere decidir qué base usa el desarrollo.
- **Impacto:** estado reutilizado o arranque sin preparación.
- **Propuesta:** Reutilizar carga FXML y verificar estado reiniciado al abrir; documentar launcher oficial.
- **Aceptación:** Al reabrir no quedan datos o permisos de una instancia anterior.
- **Pruebas sintéticas:** Arranque, entrar/salir, reabrir y comparar permisos y controles.
- **Dependencias:** DT-010/015/016.
- **Decisión pendiente:** Sin nueva decisión.
- **Implementación:** abierta, sin evidencia de corrección.

### DT-014

**Clasificación operativa por nombres e IDs.** Beneficios usa etiquetas y reportes de billeteros usan IDs 14/10. Renombrar o reinstalar categorías cambia rubros. [ClienteMovimientoService:24](../../src/main/java/com/misgastos/service/ClienteMovimientoService.java#L24) · [ReporteBilleteroService:208](../../src/main/java/com/misgastos/service/ReporteBilleteroService.java#L208) Los rubros fijos y etiquetas también afectan conciliación al reorganizar catálogos. [ClienteMovimientoService:24](../../src/main/java/com/misgastos/service/ClienteMovimientoService.java#L24) · [ReporteBilleteroService:208](../../src/main/java/com/misgastos/service/ReporteBilleteroService.java#L208)

- **Verificación:** Dependencia fija confirmada; impacto instalado pendiente.
- **Impacto:** rubros distintos al renombrar o reconstruir el catálogo.
- **Propuesta:** Acordar claves funcionales estables y reconciliar el histórico.
- **Aceptación:** Renombrar o reinstalar categorías conserva los rubros aprobados.
- **Pruebas sintéticas:** Catálogo sintético renombrado y con IDs reasignados; comparar reportes.
- **Dependencias:** DT-011/023.
- **Decisión pendiente:** Requiere criterio REP-004/CLI-002 si se cambia clasificación.
- **Implementación:** abierta, sin evidencia de corrección.

### DT-015

**Sesión recordada y revocación.** La sesión recordada verifica existencia y caducidad; recuperar usuario por ID abre dashboard por existencia sin estado activo. Cambiar estado o contraseña no revoca allí la sesión. [SesionRecordadaService:51](../../src/main/java/com/misgastos/service/SesionRecordadaService.java#L51) · [LoginController:483](../../src/main/java/com/misgastos/controller/LoginController.java#L483) · [UsuarioService:126](../../src/main/java/com/misgastos/service/UsuarioService.java#L126) · [UsuarioService:157](../../src/main/java/com/misgastos/service/UsuarioService.java#L157)

- **Verificación:** Brecha confirmada en código; ejecución pendiente.
- **Impacto:** acceso residual con cuenta inactiva.
- **Propuesta:** Comprobar cuenta activa al recuperar y revocar en eventos definidos.
- **Aceptación:** Cuenta desactivada, eliminada o con contraseña cambiada no entra con sesión anterior.
- **Pruebas sintéticas:** Matriz con cuentas sintéticas activas/inactivas, eliminadas, caducidad y cambio de contraseña.
- **Dependencias:** DT-008/016, SEG-002.
- **Decisión pendiente:** Política aprobada en [DEC-011](10_DECISIONES.md#dec-011--revocación-de-sesiones-recordadas).
- **Implementación:** corregida 2026-12-08 ([TASK-010](11_PLAN_MEJORAS.md#task-010)). Pruebas automáticas del servicio y verificación manual del arranque por el propietario.

### DT-016

**Autorización en el servicio.** Gestión de usuarios comprueba rol de un nombre de actor recibido. Clientes borra desde UI; papelera, lecturas y turnos carecen de comprobación equivalente en las rutas muestreadas. [UsuarioService:37](../../src/main/java/com/misgastos/service/UsuarioService.java#L37) · [ClientesController:961](../../src/main/java/com/misgastos/controller/ClientesController.java#L961) · [GastoService:388](../../src/main/java/com/misgastos/service/GastoService.java#L388) · [LecturasBorradoService:82](../../src/main/java/com/misgastos/service/LecturasBorradoService.java#L82) · [TurnosBorradoService:76](../../src/main/java/com/misgastos/service/TurnosBorradoService.java#L76)

- **Verificación:** Controles insuficientes confirmados; accesibilidad por otras entradas pendiente.
- **Impacto:** operaciones sensibles fuera del control de navegación.
- **Propuesta:** Derivar actor activo de la sesión y aplicar autorización en cada servicio sensible; trasladar la eliminación masiva de clientes a un caso de uso.
- **Aceptación:** Operación denegada no modifica filas ni registra un éxito; autorizada audita actor y alcance.
- **Pruebas sintéticas:** Invocación por UI y servicio con tres roles, sin sesión y cuenta inactiva.
- **Dependencias:** DT-009/013/015, SEG-001–003.
- **Decisión pendiente:** Definir matriz de permisos por operación si difiere de la navegación.
- **Implementación:** hecha en código el 2026-12-28 ([DEC-075](10_DECISIONES.md)): permiso por operación en 30 servicios, usuario leído de la sesión y de la base, intento negado sin cambios y auditado; pruebas con usuario normal, administrador, sin sesión y cuenta inactiva. Abierta hasta la revisión del propietario en la app. Quien tenga acceso al archivo de la base puede cambiarla por fuera del programa.

### DT-017

**Límites de importación.** Parser abre libro antes de validar filas. El volumen y tiempo no quedan acotados por un presupuesto común en las rutas revisadas. [ClienteImportService:54](../../src/main/java/com/misgastos/service/ClienteImportService.java#L54) · [ContadoresImportService:79](../../src/main/java/com/misgastos/service/ContadoresImportService.java#L79) · [TurnosImportService:111](../../src/main/java/com/misgastos/service/TurnosImportService.java#L111)

- **Verificación:** Límites comunes no localizados; agotamiento de recursos por medir.
- **Impacto:** consumo excesivo de recursos o importación parcial ambigua.
- **Propuesta:** Validar formato y volumen; separar previsualización y aplicación, con resultado por fila.
- **Aceptación:** Archivo inválido o fuera de límite se rechaza antes de escribir; parcialidad se informa según contrato.
- **Pruebas sintéticas:** Libro válido, sobredimensionado, truncado, extensión incoherente y fallo de una fila.
- **Dependencias:** DT-018, CON-005/TUR-008/CLI-004.
- **Decisión pendiente:** Acordar límites y política parcial donde sea necesario.
- **Implementación:** abierta, sin evidencia de corrección.

### DT-018

**Dependencia POI en ruta Excel.** CVE-2025-31672 aplica a poi-ooxml declarado (5.2.5). La ruta Excel abre OOXML con POI. La instalación distribuida y el efecto operativo no se verificaron. [pom.xml:77](../../pom.xml#L77) · [ClienteImportService:56](../../src/main/java/com/misgastos/service/ClienteImportService.java#L56) · [Aviso oficial de Apache POI](https://poi.apache.org/index.html?lang=eng)

- **Verificación:** Aviso aplicable a dependencia declarada y ruta; paquete efectivo pendiente.
- **Impacto:** interpretación inconsistente de un archivo externo.
- **Propuesta:** Elegir versión mantenida y corregida, alinear módulos y revisar paquete y transitivas.
- **Aceptación:** Artefacto final usa versión aprobada y rechaza entradas OOXML ambiguas antes de persistir.
- **Pruebas sintéticas:** Fixtures sintéticos de rechazo y libros válidos por módulo.
- **Dependencias:** DT-017.
- **Decisión pendiente:** Versión 6.0.0 elegida por el propietario (2026-12-08).
- **Implementación:** dependencia actualizada a 6.0.0 ([TASK-015](11_PLAN_MEJORAS.md#task-015)); regresión manual verificada por el propietario; abierta hasta probar el rechazo de un OOXML ambiguo y regenerar el paquete distribuido.

### DT-019

**Protección ante intentos repetidos.** El login ordinario comprueba activo y BCrypt. No se encontró límite o demora en ese recorrido; impacto condicionado al acceso local. [LoginController:499](../../src/main/java/com/misgastos/controller/LoginController.java#L499) · [UsuarioService:275](../../src/main/java/com/misgastos/service/UsuarioService.java#L275)

- **Verificación:** Control de repetición no localizado en la ruta revisada.
- **Impacto:** intentos repetidos desde el escritorio.
- **Propuesta:** Definir límite moderado y recuperación, con mensajes de error uniformes.
- **Aceptación:** Umbral y recuperación funcionan según política sin bloquear indefinidamente al usuario legítimo.
- **Pruebas sintéticas:** Intentos repetidos con cuentas sintéticas, cuenta inexistente y reintento.
- **Dependencias:** DT-008/015.
- **Decisión pendiente:** Acordar tasa y política de recuperación.
- **Implementación:** abierta, sin evidencia de corrección.

### DT-020

**Exportación de totales obsoletos.** Consultar con fecha inválida o fallar conserva ultimoResultado; Excel aún lo acepta. [ConsultaTotalesController:303](../../src/main/java/com/misgastos/controller/ConsultaTotalesController.java#L303) · [ConsultaTotalesController:512](../../src/main/java/com/misgastos/controller/ConsultaTotalesController.java#L512)

- **Verificación:** Estado obsoleto confirmado.
- **Impacto:** Excel desactualizado respecto a filtros visibles.
- **Propuesta:** Invalidar exportación hasta obtener resultado válido con filtros vigentes; marcar tabla previa si se conserva.
- **Aceptación:** No se exporta un resultado previo como actual tras invalidación o fallo.
- **Pruebas sintéticas:** Éxito, filtro inválido, error y nueva consulta válida.
- **Dependencias:** DT-009/010, REP-001.
- **Decisión pendiente:** Sin decisión funcional; preservar filtros y descripción.
- **Implementación:** corregida 2026-12-08 ([TASK-025](11_PLAN_MEJORAS.md#task-025)). Verificación manual del propietario; la rama de error de consulta solo con revisión estática.

### DT-021

**Atomicidad de la edición de lecturas.** El diálogo llama editar y editarDenominacion consecutivamente; una puede confirmar antes de que falle la otra. [ContadoresController:785](../../src/main/java/com/misgastos/controller/ContadoresController.java#L785) · [LecturaService:21](../../src/main/java/com/misgastos/service/LecturaService.java#L21) · [LecturaService:343](../../src/main/java/com/misgastos/service/LecturaService.java#L343)

- **Verificación:** Límite transaccional confirmado; fallo parcial no reproducido. Desde 2026-12-11, `LecturaServiceEdicionTest` fija lo que cada método hace por separado (validaciones, copia del periodo 3 y auditoría), como red antes de unirlos.
- **Impacto:** edición parcial y diferencias de valorización.
- **Propuesta:** Para una edición indivisible, exponer un caso de uso con una transacción.
- **Aceptación:** Fallo en el segundo paso revierte ambos cambios y conserva coherencia de copia y auditoría.
- **Pruebas sintéticas:** Fallo inyectado, edición con copia y valorización posterior.
- **Dependencias:** DT-003/010/016, CON-003/004.
- **Decisión pendiente:** resuelta por [DEC-039](10_DECISIONES.md) (2026-12-11).
- **Implementación:** corregida 2026-12-11 ([TASK-017](11_PLAN_MEJORAS.md#task-017)). `LecturaServiceTransaccionTest` usa transacciones reales de Spring sobre SQLite temporal: un fallo en la denominación no deja guardados ni los contadores ni la copia, y otra prueba reproduce el fallo parcial con las dos llamadas de antes. La reversión del registro de cambios se verificó solo por revisión estática (`AuditoriaService` entra en la misma transacción). Pendiente: editar una lectura en el programa.

### DT-022

**Cierre de recursos de exportación.** InformeService, ReporteBilleteroService y ExcelEstilo cierran recursos principales tras escribir; una excepción puede saltar el cierre. [InformeService:1597](../../src/main/java/com/misgastos/service/InformeService.java#L1597) · [ReporteBilleteroService:436](../../src/main/java/com/misgastos/service/ReporteBilleteroService.java#L436) · [ReporteBilleteroService:582](../../src/main/java/com/misgastos/service/ReporteBilleteroService.java#L582) · [ExcelEstilo:203](../../src/main/java/com/misgastos/service/diseno/ExcelEstilo.java#L203) · [ConsultaExcelService:55](../../src/main/java/com/misgastos/service/ConsultaExcelService.java#L55)

- **Verificación:** Cierre fuera de ruta de error confirmado; fuga por medir.
- **Impacto:** recursos retenidos o archivo bloqueado tras fallo.
- **Propuesta:** Usar try-with-resources con propiedad explícita, siguiendo ConsultaExcelService y PdfEstilo.
- **Aceptación:** Recursos se cierran tanto al escribir como al fallar; el reintento no queda bloqueado.
- **Pruebas sintéticas:** Destino bloqueado, escritura fallida, reintento y salida válida.
- **Dependencias:** DT-009/012.
- **Decisión pendiente:** Sin decisión funcional.
- **Implementación:** abierta, corrección parcial 2026-12-08 ([TASK-026](11_PLAN_MEJORAS.md#task-026)). Las cinco rutas cierran ante fallo; falta prueba de fallo en servicios y cierre de `ExcelEstilo` antes de `guardar`. Revisión 2026-12-11: `guardar` ya cierra el libro aunque falle la escritura (`ExcelEstiloTest`). Si el error ocurre antes de `guardar`, el libro solo ocupa memoria, sin archivo abierto, y lo libera el recolector. Cerrarlo dos veces con POI no está comprobado, así que no se cambió; se propone cerrar este punto sin cambio de código, pendiente de aprobación.

### DT-023

**Precisión del reporte de billeteros.** longValue se aplica a montos individuales antes de sumar y a gastos ya agregados; se pierden fracciones en pasos distintos. [ReporteBilleteroService:71](../../src/main/java/com/misgastos/service/ReporteBilleteroService.java#L71) · [ReporteBilleteroService:103](../../src/main/java/com/misgastos/service/ReporteBilleteroService.java#L103) · [ReporteBilleteroService:198](../../src/main/java/com/misgastos/service/ReporteBilleteroService.java#L198)

- **Verificación:** Truncamiento confirmado; contrato monetario pendiente.
- **Impacto:** diferencias de totales por truncamiento.
- **Propuesta:** Caracterizar comportamiento, conservar BigDecimal hasta el redondeo acordado si se aprueba.
- **Aceptación:** Vista, Excel y PDF coinciden con el mismo contrato de precisión.
- **Pruebas sintéticas:** Fracciones, negativos y reconciliación diario/mensual.
- **Dependencias:** DT-010/014, REP-004 y CON-007.
- **Decisión pendiente:** DEC-010 propuesto.
- **Implementación:** abierta, sin evidencia de corrección.

### DT-024

**Reemplazo semanal de programación.** Cualquier cambio borra y recrea las filas de la semana; mantiene horas de turnos intactos, pero sus IDs cambian. [ProgramacionService:1033](../../src/main/java/com/misgastos/service/ProgramacionService.java#L1033) · [ProgramacionService:1076](../../src/main/java/com/misgastos/service/ProgramacionService.java#L1076) · [ProgramacionService:1100](../../src/main/java/com/misgastos/service/ProgramacionService.java#L1100)

- **Verificación:** Reemplazo semanal confirmado; coste y consumidores de IDs por verificar.
- **Impacto:** más escrituras y recreación de identificadores.
- **Propuesta:** Separar cálculo de diferencias y medir antes de evaluar actualizaciones por celda.
- **Aceptación:** Si se adopta el cambio, filas intactas conservan identidad y se preservan horas, reglas y rollback.
- **Pruebas sintéticas:** Semana igual, edición mínima, intercambio, importación, rollback y medición de escrituras.
- **Dependencias:** DT-003/006/010, TUR-004/008 y NOM-001–003.
- **Decisión pendiente:** Confirmar estabilidad de IDs que requieren los consumidores.
- **Implementación:** abierta, sin evidencia de corrección.

### DT-025

**El Excel de turnos pierde el doble turno.** El 24 y el 31 de diciembre el doble turno se guarda como una sola fila en el Turno 1 con el horario de los dos turnos (DEC-042). La exportación escribe un solo código por persona y día, así que sale «T1» sin marca de doble ([TurnosExportService.tabla](../../src/main/java/com/misgastos/service/TurnosExportService.java#L91)); la importación compara y guarda por persona y día, con el horario normal del turno ([TurnosImportService.analizar](../../src/main/java/com/misgastos/service/TurnosImportService.java#L182) · [mezclar](../../src/main/java/com/misgastos/service/TurnosImportService.java#L361)). Al exportar, cambiar de base e importar, quien doblaba queda solo en el Turno 1 y desaparece de la segunda franja («×2»).

- **Verificación:** Lectura del código (2026-12-15) y lo reportado por el propietario en el calendario de diciembre de 2026 (24 y 31). Sin prueba automática todavía.
- **Impacto:** se pierde el doble turno y sus horas (nómina del 24 y del 31) sin aviso en la vista previa.
- **Propuesta:** código «DT» en el Excel (solo 24 y 31 de diciembre): la exportación lo escribe para quien dobla y la importación lo guarda en el Turno 1 y marca el doble como «Editar este día» (`guardarDia` con dobles). En la hoja Configuracion se explica el código.
- **Aceptación:** exportar e importar un mes con dobles deja los mismos «×2» y las mismas horas; «DT» fuera del 24/31 se rechaza en la vista previa.
- **Pruebas sintéticas:** ida y vuelta con un doble el 24 y otro el 31; DT en otra fecha; T1 sobre un doble guardado cuenta como cambio.
- **Dependencias:** DEC-042, TUR-010.
- **Decisión:** aprobada como [DEC-048](10_DECISIONES.md) el 2026-12-15.
- **Implementación:** resuelta en código y pruebas automáticas (`TurnosExportServiceTest`, `TurnosImportServiceTest`, `TurnosImportDobleTest`, `DobleTurnoTest`); falta la ida y vuelta real en la app con el Excel de diciembre.
