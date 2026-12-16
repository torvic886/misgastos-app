# Migraciones SQLite

V1 es línea base implícita. Los 23 scripts V2–V24 son consecutivos. El launcher copia la plantilla para una base ausente o vacía, intenta respaldo diario, aplica un reemplazo pendiente y ejecuta migraciones antes de Spring. La [base de datos](04_BASE_DATOS.md) registra el esquema esperado.

| Versión | Cambio y dependencias | Riesgo conocido |
|---|---|---|
| V1 | El ejecutor registra el esquema base si existe usuarios | Una base parcial queda marcada como V1; sin usuarios difiere migraciones |
| [V2](../../src/main/resources/db/migraciones/V2.sql) | Crea presupuestos por categoría | FK se añade en V8 |
| [V3](../../src/main/resources/db/migraciones/V3.sql) | Crea clientes con identificación y nombre | Mapeo actual añade tres columnas |
| [V4](../../src/main/resources/db/migraciones/V4.sql) | Añade permisos de usuarios y rellena roles | Reejecución puede actualizar permisos existentes |
| [V5](../../src/main/resources/db/migraciones/V5.sql) | Alta privilegiada condicional desde cuenta existente | Reutiliza credencial de la cuenta fuente |
| [V6](../../src/main/resources/db/migraciones/V6.sql) | Asegura máquinas/lecturas, copia lecturas y añade cascada e índice | Exige columnas compatibles en la tabla anterior |
| [V7](../../src/main/resources/db/migraciones/V7.sql) | Índices en gastos, subcategorías, auditoría y billeteros | Presupone tablas base |
| [V8](../../src/main/resources/db/migraciones/V8.sql) | Reconstruye subcategorías, gastos, presupuestos y auditoría con FK e índices | Riesgo de huérfanos y orden de reconstrucción si se activan FK |
| [V9](../../src/main/resources/db/migraciones/V9.sql) | UQ parcial de lectura inicial activa | Duplicados bloquean la migración |
| [V10](../../src/main/resources/db/migraciones/V10.sql) | Índices parciales de papelera y activos | Beneficio sujeto a predicado y plan |
| [V11](../../src/main/resources/db/migraciones/V11.sql) | Acumulados manuales por año y mes | Sin backfill |
| [V12](../../src/main/resources/db/migraciones/V12.sql) | Crea siete tablas de personal y turnos con FK, CHECK e índices | Conserva tablas ya existentes aunque tengan otra forma |
| [V13](../../src/main/resources/db/migraciones/V13.sql) | Horario especial por turno/tipo | Depende de turno |
| [V14](../../src/main/resources/db/migraciones/V14.sql) | Preferencias de empleado, día y tipo | Depende de empleado |
| [V15](../../src/main/resources/db/migraciones/V15.sql) | Parámetros por fecha de vigencia | Tabla nace vacía |
| [V16](../../src/main/resources/db/migraciones/V16.sql) | Tres campos de nómina en empleado, sin backfill | Sigue faltando DDL explícito para dos campos del mapeo |
| [V17](../../src/main/resources/db/migraciones/V17.sql) | Comprobantes, consecutivos e historial de exportación | Depende de empleado y sus UQ; usuario exportador es lógico |
| [V18](../../src/main/resources/db/migraciones/V18.sql) | Declara seis columnas que solo creaba Hibernate: `clientes.telefono/etiqueta/cumpleanos`, `empleado.nombre_completo/cuenta_bancaria`, `usuarios.avatar` (DEC-008 paso 1) | Donde ya existen se omiten por el mensaje de columna duplicada, sin verificar su definición |
| [V19](../../src/main/resources/db/migraciones/V19.sql) | `turno.refuerzo_recaudo` boolean NOT NULL DEFAULT 0 (DEC-012) | Empieza desmarcado en todos los turnos: no cambia nada hasta marcarlo |
| [V20](../../src/main/resources/db/migraciones/V20.sql) | `empleado.tipo_salario` varchar(25) NOT NULL DEFAULT 'FIJO' y `empleado.adicional_salario` bigint NOT NULL DEFAULT 0 (DEC-020) | Todos quedan como «Salario fijo» con su salario actual: nada cambia hasta elegir otro tipo |
| [V21](../../src/main/resources/db/migraciones/V21.sql) | Tabla `control_licencia` (clave v(20) PK, valor v(200)): copia firmada del periodo de prueba dentro de la base (DEC-021, SEG-006) | Nace vacía; la llena LicenciaService con JDBC directo |
| [V22](../../src/main/resources/db/migraciones/V22.sql) | `empleado.orden_nomina` integer, nulo (DEC-041): posición en Horas por quincena, Recibos y la exportación de recibos | Nace vacía en todos: el orden sigue siendo alfabético hasta llenarla. Aditiva, sin backfill |
| [V23](../../src/main/resources/db/migraciones/V23.sql) | Plano del casino (DEC-053): tablas `plano_version`, `plano_elemento`, `zona`, `zona_geometria`, `ubicacion_maquina` (una vigente por máquina y versión, índice parcial) y `traslado_maquina` | Seis tablas nuevas y vacías; no cambia tablas ni datos existentes. El plano se crea desde la pantalla |
| [V24](../../src/main/resources/db/migraciones/V24.sql) | Inteligencia de negocios, fase 5 (DEC-056): tablas `bi_seguimiento` (recomendación por regla, equipo o zona y quincena, con la decisión del administrador; índice único) y `escenario` (simulaciones guardadas, separadas del plano oficial) | Dos tablas nuevas y vacías; no cambia tablas ni datos existentes |

El historial guarda versión, descripción y fecha. Se lee MAX(version), se recorre hasta el primer recurso ausente y se confirman script e historial en la misma transacción. Un fallo revierte la versión actual; las previas permanecen. Se tolera el mensaje de columna duplicada sin verificar su definición. La línea base se registra fuera de la transacción del script. No hay checksums ni validación de huecos o versión futura. El divisor por punto y coma no reconoce literales, bloques o triggers.

Si V1 no se detecta, Hibernate puede crear tablas en el primer arranque y las migraciones continuar en el siguiente. IF NOT EXISTS conserva tablas creadas sin las restricciones SQL. Spring SQL init está habilitado, pero no se hallaron schema.sql/data.sql de aplicación. DataInitializer siembra categorías y no administra DDL. Retirar ddl-auto=update sin completar la línea base y las columnas ausentes puede romper la instalación. La decisión de autoridad sigue pendiente.

Fuentes: [MigracionesBase.aplicar](../../src/main/java/com/misgastos/MigracionesBase.java#L35), [transacción](../../src/main/java/com/misgastos/MigracionesBase.java#L75), [divisor](../../src/main/java/com/misgastos/MigracionesBase.java#L161), [configuración](../../src/main/resources/application.properties#L5), [DEC-008](10_DECISIONES.md#dec-008--autoridad-del-esquema).

**Copia antes de actualizar (2026-12-10, [DEC-031](10_DECISIONES.md)):** antes de aplicar migraciones pendientes a una base existente, el lanzador guarda `respaldos\antes-de-actualizar_<fecha>_V<desde>-a-V<hasta>.db` (copia SQLite verificada; se conservan 10). Si no puede, no migra y el programa no abre. Si la base tiene una versión mayor que la última que trae el programa, tampoco se abre ni se modifica, y se pide instalar la versión más reciente.

**Actualizaciones representativas (2026-12-13):** [MigracionesActualizacionTest](../../src/test/java/com/misgastos/MigracionesActualizacionTest.java) fabrica en una carpeta temporal una base en cada versión de V1 a la penúltima, con datos inventados en todas sus tablas, y la sube con `MigracionesBase.aplicar`. Comprueba que no se pierda ni cambie ninguna fila, el esquema contra las entidades, las referencias y la integridad. Cubre también bases sin historial y bases con tablas y columnas que Hibernate creó antes que su migración. Único cambio de datos aceptado: V4 llena `usuarios.permisos` de los administradores cuando está vacío. V6 descarta a propósito las lecturas de máquinas que no existen; la prueba siembra solo lecturas con máquina. Al agregar V23 o siguientes, la prueba las incluye sola.

**Revisión de arranque (2026-12-10, DEC-008 3a y 4):** después de migrar, el lanzador copia la base (`revision-esquema.tmp`) antes de que arranque Hibernate; ya abierto el login, [RevisionBase](../../src/main/java/com/misgastos/diagnostico/RevisionBase.java) compara esa copia con las entidades y cuenta huérfanos, lo escribe en el registro y borra la copia. No modifica nada.

**Hallazgo 2026-12-08 ([EsquemaMigracionesTest](../../src/test/java/com/misgastos/EsquemaMigracionesTest.java)):** la plantilla incluida (`plantilla/misgastos.db`) no tiene `gastos.fecha_eliminacion` ni `gastos.nombre_persona`. En una instalación limpia V7 falla (`no such column: fecha_eliminacion`) y el launcher no abre el programa. Las instalaciones antiguas funcionan porque Hibernate añadió esas columnas antes de que existieran V7/V8. **Corregido el mismo día con aprobación del propietario:** se añadieron ambas columnas vacías a la plantilla (solo afecta a instalaciones nuevas). Plantilla + V2–V18 cubre ahora todas las entidades.
