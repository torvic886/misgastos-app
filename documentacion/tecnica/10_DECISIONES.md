# Registro de decisiones

DEC-009 y DEC-011 están aprobadas. Las demás están **pendientes de aprobación**. La descripción actual es evidencia del código, no una aceptación funcional ni jurídica.

### Empaquetado de Windows · Interfaz WPF

Autorización explícita del propietario del 2026-12-09. .NET 10 LTS se usa en compilación para publicar la interfaz WPF autónoma. JDK 17 y WiX 3.14 generan el MSI y Windows Installer lo ejecuta. La aceptación de distribución depende de las comprobaciones en Windows Sandbox. [Proceso y componentes](16_INSTALADOR_WINDOWS.md).

### DEC-001 · Recargo nocturno y HEN
Actual: RN incluye los minutos HEN al ensamblar el recibo pese al comentario. Decidir si RN se liquida solo sobre minutos ordinarios nocturnos o si el recargo adicional de HEN es deliberado. Aportar casos de cálculo y PDF. NOM-006, DT-004.

### DEC-002 · Jornada semanal
Actual: clave configurable disponible y tope fijo por lunes en el algoritmo. Decidir autoridad, vigencia y tratamiento de semanas que contienen cambios. NOM-002/008, DT-006.

### DEC-003 · Extras dominicales y festivas
Actual: HDF/HFN domina la clasificación. Decidir si se requiere una clase adicional, otro porcentaje o mantener la prioridad. Revisar acumulación de excesos y presentación. NOM-003/006, DT-006.

### DEC-004 · Novedades y días liquidados
**Pregunta 1 aprobada por el propietario el 2026-12-09 (opción A):** si el mismo día hay turno y una novedad que impide trabajar (incapacidad, permiso, vacaciones o falta), la novedad prevalece: ese turno no suma horas, recargos ni tope semanal. El calendario no cambia; para que quien cubre cobre, debe quedar en el calendario. [HorasQuincenaService](../../src/main/java/com/misgastos/service/HorasQuincenaService.java). **Pregunta 2 resuelta en DEC-019:** incapacidad y vacaciones se pagan aparte; permiso y falta siguen sin pagarse. NOM-004, DT-006.

### DEC-005 · Ingresos y retiros
Actual: vigencia afecta inclusión en el período, con base de 15 días. Decidir prorrateo, límites inclusivos y tratamiento de períodos parciales. NOM-001/004, DT-006.

### DEC-006 · Tarifas dentro del período
Actual: importes usan fecha de cierre y la franja nocturna se resuelve por día. Decidir si se segmenta por vigencia y cuándo se redondea. NOM-006–008, DT-006.

### DEC-007 · Conservación histórica
Actual: folio permanente e importes recalculables. Decidir instantánea, versionado de correcciones, reimpresión y momento de registro. NOM-009/010, DT-005.

### DEC-008 · Autoridad del esquema
Actual: baseline implícita y DDL concurrente de migraciones e Hibernate. Propuesta a evaluar: esquema versionado completo y retirada escalonada de update. Exigir prueba de instalaciones limpias, actualizaciones y rollback. DT-002/003/007.
**Aprobación parcial del propietario (2026-12-08): solo pasos 1 y 2.** (1) Una migración aditiva declara las columnas que solo creaba Hibernate. (2) Una prueba compara la instalación limpia (plantilla + migraciones) con las entidades. La corrección de la plantilla (añadir `gastos.fecha_eliminacion` y `gastos.nombre_persona`) se aprobó el mismo día (ver [DT-002](09_DEUDA_TECNICA.md#dt-002)).

**Aprobación del propietario (2026-12-10): pasos 3a y 4, solo informes.** Al arrancar, [RevisionBase](../../src/main/java/com/misgastos/diagnostico/RevisionBase.java) revisa en un hilo aparte una copia temporal tomada justo después de las migraciones y antes de Hibernate, la borra al terminar y escribe en el registro: (3a) las tablas y columnas que esperan las entidades y faltan en la base (las que hoy completa `update`); (4) por cada relación de las entidades y por cada llave que declara la base, cuántas filas apuntan a un registro que no existe. Solo lee: no cambia el esquema ni borra datos. Una línea INFO si todo está bien y una WARN por cada problema, visibles en Diagnóstico y en el paquete de diagnóstico. `ddl-auto=update` no cambia.

**Pendiente (3b): retirar `update`.** Requiere nueva aprobación y informes limpios de las instalaciones. **Hallazgo 2026-12-10:** `ddl-auto=validate` de Hibernate 7 rechaza incluso una instalación limpia, porque las migraciones crean los `id` como `integer` (necesario en SQLite para el autoincremento) y las entidades esperan `bigint`. Para 3b no sirve `validate` tal cual: la opción es `ddl-auto=none` con esta revisión propia como control, o ajustar el mapeo de tipos; se decidirá entonces.

### DEC-009 · Respaldo y restauración
**Aprobada por el propietario el 2026-12-08.** (1) Una copia es válida si la genera SQLite (`VACUUM INTO`, incluye el `-wal`), abre sin errores (`PRAGMA quick_check`) y contiene la tabla `usuarios`; si no, se borra y se informa el fallo, sin copia directa del archivo como alternativa. Ampliación aprobada el mismo día: una copia a restaurar se rechaza si su versión de esquema (`schema_migraciones`) es mayor que la última migración incluida en el programa; las copias de igual o menor versión se aceptan. (2) Antes de restaurar se guarda siempre una copia verificada de la base actual en `respaldos`, se conservan las 10 últimas y el original no se elimina hasta que la base nueva haya arrancado. (3) Si la restauración se interrumpe o la base nueva no arranca, se vuelve automáticamente a la anterior y se avisa. Fase 1 implementada con [TASK-003](11_PLAN_MEJORAS.md#task-003); fases 2 y 3 en [TASK-004](11_PLAN_MEJORAS.md#task-004) y [TASK-005](11_PLAN_MEJORAS.md#task-005). DT-001.

### DEC-010 · Precisión del reporte de billeteros
Actual: se truncan fracciones antes de sumar billeteros y después de agregar gastos. Decidir escala, etapa de redondeo y coherencia entre vista, Excel y PDF. Mantener el comportamiento durante la caracterización. [DT-023](09_DEUDA_TECNICA.md#dt-023).

La aprobación de DEC-001–008 y DEC-010 sigue pendiente. Las políticas operativas de autorización, revocación y límites de importación se precisan en los criterios de DT-015–019. Cualquier cambio de contrato se registra antes de implementarlo.

### DEC-039 · «Editar lectura» se guarda completo o no se guarda
**Aprobado por el propietario el 2026-12-11** (fase 5 del plan de calidad). El diálogo «Editar lectura» de Contadores guarda contadores, fecha, periodo y denominación con un solo método (`LecturaService.editarConDenominacion`) en una sola transacción. Si falla el cambio de denominación, tampoco quedan guardados los contadores, la copia del periodo 3 ni sus entradas del registro de cambios. Antes, los contadores quedaban guardados y la denominación no. Se conservan el orden (primero `editar`, después `editarDenominacion`), las validaciones, la copia del periodo 3 y las dos entradas de auditoría. La denominación solo se cambia si es distinta de la que mostraba la fila, igual que antes. Las ediciones de una sola celda en la tabla no cambian. CON-003/004 · [DT-021](09_DEUDA_TECNICA.md#dt-021) · [TASK-017](11_PLAN_MEJORAS.md#task-017) · [Pruebas](08_PRUEBAS.md).

### DEC-038 · Lecturas de todas las máquinas en una sola consulta
**Aprobado por el propietario el 2026-12-10.** Cuando se piden las lecturas de todas las máquinas (pantalla Contadores, historial de todas las máquinas, informe de contadores) y en el informe Casino, las lecturas válidas salen de una sola consulta (`validasDeTodasLasMaquinas`, con su máquina y ordenadas por máquina, fecha e ID) y se reparten por máquina en memoria, en vez de una consulta por máquina. La consulta de una sola máquina no cambia. El cálculo de Diferencia, Total y utilidad (CON-004) es el mismo método, con las mismas lecturas en el mismo orden; el propietario pidió expresamente no cambiar la lógica. Con 7 máquinas sintéticas: 2 consultas en vez de 14. No cambia la base de datos: usa el índice existente `idx_lecturas_maquina_fecha`. DT-010 · TASK-029 (avance) · [LecturaService](../../src/main/java/com/misgastos/service/LecturaService.java) · [LecturaRepository](../../src/main/java/com/misgastos/repository/LecturaRepository.java) · [ContadoresInformeService.generarCasino](../../src/main/java/com/misgastos/service/ContadoresInformeService.java) · [LecturaServiceEquivalenciaTest](../../src/test/java/com/misgastos/service/LecturaServiceEquivalenciaTest.java).

### DEC-037 · El historial de gastos muestra solo el periodo Desde–Hasta
**Aprobado por el propietario el 2026-12-10.** La tabla del historial de gastos deja de cargar toda la historia: muestra solo los gastos entre «Desde» y «Hasta», que al abrir van del día 1 del mes actual a hoy. Al cambiar una fecha la tabla se recarga y conserva la búsqueda y los filtros de columna. Si falta una fecha o «Desde» es posterior a «Hasta», se avisa y la tabla queda como estaba. El total, el buscador y el Excel usan el mismo periodo; para buscar en toda la historia sigue «Buscar y Editar». El orden sigue siendo por ID. Motivo: rendimiento, la pantalla era la única que crecía sin límite con los años. No cambia cálculos ni la base de datos. GAS-002 · DT-010 · [ListaGastosController](../../src/main/java/com/misgastos/controller/ListaGastosController.java) · [ListaGastosPeriodoTest](../../src/test/java/com/misgastos/controller/ListaGastosPeriodoTest.java).

### DEC-036 · Anterior/Siguiente por meses y vista previa de gestión con desglose
**Aprobado por el propietario el 2026-12-10.**
- **Periodo (corrige DEC-032):** un rango que empieza el día 1 se mueve por meses completos aunque termine antes de fin de mes. Antes, el rango con que abre la pantalla (del 1 a hoy) retrocedía su número de días (del 1 al 10 de diciembre → 21 al 30 de noviembre). Los rangos que no empiezan el día 1 siguen moviéndose por días ([PeriodoInforme](../../src/main/java/com/misgastos/util/PeriodoInforme.java)).
- **Vista previa del informe de gestión** ([InformeGestionService.textoVistaPrevia](../../src/main/java/com/misgastos/service/InformeGestionService.java)): muestra el desglose de la hoja Utilidad: utilidad de las máquinas (antes «VENTA (contadores)»), gastos del periodo y cuánto son inversiones, resultado antes de extraordinarios, las 5 categorías con más gasto y Coljuegos; avisa si los gastos no cubren el mes de la venta; líneas de hasta 64 caracteres. La revisión confirmó que la resta era correcta.
- **Sin cambio de cálculo:** las inversiones siguen restándose dentro de los gastos y apareciendo aparte como dato informativo; queda pendiente que el propietario confirme si la utilidad del local debe excluirlas.

### DEC-035 · Nuevo diseño de los informes PDF y Excel (paleta azul noche)
**Aprobado por el propietario el 2026-12-10** a partir de un mockup con tres paletas; eligió la B, azul noche del menú lateral (`#1A2236`) con el índigo de los botones (`#4F46E5`) y fondos `#F1F5F9`.
- **Estructura** inspirada en informes financieros: barra superior delgada con el nombre del informe y «Página N de T», título grande con línea índigo, frase de resumen opcional (`PdfEstilo.resumen`), secciones subrayadas, indicadores en tarjetas planas, tablas con encabezado azul noche, filas de grupo suaves, subtotal (`Fila.SUBTOTAL`) y total, y pie con marca y fecha.
- **Excel:** franja «ExpenseFlow · informe», indicadores con raya índigo, mismos encabezados, grupos y totales; fórmulas, filtros e impresión sin cambios.
- Se aplica a todos los informes desde [Diseno](../../src/main/java/com/misgastos/service/diseno/Diseno.java), [PdfEstilo](../../src/main/java/com/misgastos/service/diseno/PdfEstilo.java), [ExcelEstilo](../../src/main/java/com/misgastos/service/diseno/ExcelEstilo.java) y [HojaExcel](../../src/main/java/com/misgastos/service/diseno/HojaExcel.java). El recibo de nómina y el calendario de turnos conservan su diseño. Reemplaza el encabezado con curva de DEC-023.
- **Frase de resumen** (aprobada el mismo día) en todos los PDF con datos, armada con los mismos valores del informe ([Resumen](../../src/main/java/com/misgastos/service/diseno/Resumen.java)): gastos y categoría con más gasto (general mensual, dashboard, subcategorías, categoría y producto, reporte de gastos), subcategoría con más gasto (por categoría), unidades y rango de precios (producto), subida o bajada (comparación), mes de mayor gasto (anual), bonos y parqueaderos (clientes), lecturas y utilidad (contadores y casino). No nombra clientes ni personas.
- **Subtotales:** en Desglose por subcategorías y Categoría y producto, la fila del grupo solo lleva el nombre y el monto pasa a «Subtotal <grupo>» al final del grupo; en Contadores, el total de cada máquina pasa a «Subtotal» y se agrega un «Total» de todas las máquinas.

### DEC-034 · Licencias por periodos de 4 meses y prueba con clave
**Acordado con el propietario el 2026-12-10.** Forma de trabajo; el programa no cambia.
- **Revisión de `SECRETO`** ([LicenciaService](../../src/main/java/com/misgastos/licencia/LicenciaService.java)): solo firma (HMAC) las copias de control del periodo de prueba automático. Va dentro del programa, así que quien lo extraiga puede alargar esa prueba; también se reinicia borrando las copias y cambiando `schema_migraciones.aplicada_en`. Las claves de licencia no dependen de él: son firmas Ed25519 que solo genera el proveedor. Riesgo aceptado, porque la prueba deja de usarse (abajo).
- **Prueba:** el proveedor instala el programa y pone una clave que vence al terminar la prueba (1 a 3 meses, según el cliente), en lugar de depender de la prueba automática.
- **Licencia:** cobro mensual acordado con el cliente; la clave se renueva cada 4 meses con fechas fijas para todos (vence el 10 de mayo, el 10 de septiembre y el 10 de enero; 10 días de gracia). Si un cliente deja de pagar, sigue hasta el vencimiento y luego pasa a solo consulta sin perder datos.
- **Generador:** `firmar <codigoEquipo> <AAAA-MM-DD> ["cliente"]` anota el cliente como quinta columna de `registro_licencias.csv` (las filas antiguas se siguen leyendo), y `pendientes [días]` lista, por equipo, la clave más reciente que vence en esos días (30 por defecto) o ya venció ([GeneradorLicencias](../herramientas/GeneradorLicencias.java)).
- Pendientes de decisión: acortar la prueba automática (hoy 3 meses) y avisar 30 días antes del vencimiento con un texto que invite a renovar.

### DEC-033 · Estilo común de los avisos y reglas de negocio visibles
**Aprobada por el propietario el 2026-12-10.**
- **Corrección de DEC-024:** [CodigoError](../../src/main/java/com/misgastos/diagnostico/CodigoError.java) ocultaba como «error inesperado» las reglas de negocio escritas como `new RuntimeException("texto")` (171 en los servicios), por ejemplo «El usuario tiene gastos o movimientos registrados…». Ahora se muestran tal cual si la excepción es exactamente `RuntimeException`, sin causa y lanzada desde `com.misgastos`; un error técnico envuelto (con causa) sigue saliendo con código.
- Al eliminar un usuario que ya está inactivo y tiene registros a su nombre, el mensaje lo dice: «Este usuario ya está desactivado y no puede entrar al programa. No se puede eliminar…» ([UsuarioService.eliminarUsuario](../../src/main/java/com/misgastos/service/UsuarioService.java)).
- **Estilo de avisos:** [AvisosConEstilo](../../src/main/java/com/misgastos/util/AvisosConEstilo.java), aplicado por [EstilosVentanas](../../src/main/java/com/misgastos/util/EstilosVentanas.java) a todo `Alert` al mostrarse: franja de color por tipo (rojo error, ámbar advertencia, índigo pregunta, verde información), ícono en círculo suave a la izquierda del título (el encabezado o, si no hay, el título de la ventana), texto completo sin «…» y botones con su texto completo. En las confirmaciones cuyo título, encabezado o texto habla de eliminar o borrar, el botón de aceptar dice «Eliminar» y va en rojo (devuelve el mismo `ButtonType`). Los diálogos con diseño propio (`aviso-instancia`, `auth-dialog`, `export-dialog`) no cambian.
- No se resaltó el código de error dentro del texto (el contenido es un solo texto); queda como mejora posible.

### DEC-032 · Anterior · Este mes · Siguiente en Informes
**Aprobada por el propietario el 2026-12-10** (opción A del mockup).
- Debajo de las fechas, la botonera `segmentado` de Registrar gasto, a todo el ancho del panel; queda dentro de la zona con desplazamiento, así que los filtros de cada informe no empujan los botones de abajo.
- Cálculo en [PeriodoInforme](../../src/main/java/com/misgastos/util/PeriodoInforme.java): uno o varios meses completos se mueven por meses; cualquier otro rango, por su número de días; el informe anual, por años («Año anterior · Este año · Año siguiente»). Sin fechas o invertidas, parte del mes de la fecha que haya.
- Si ya había una vista previa, se vuelve a generar con el nuevo periodo; si no, solo cambian las fechas. Informes y exportaciones sin cambios.

### DEC-031 · Copia antes de actualizar la base y bloqueo de bases más nuevas
**Aprobada por el propietario el 2026-12-10.**
- Al arrancar, si a la base le faltan migraciones de este programa ([MigracionesBase.pendiente](../../src/main/java/com/misgastos/MigracionesBase.java)), el lanzador guarda primero una copia verificada en `MisGastos\respaldos` con el nombre `antes-de-actualizar_<fecha>_V<desde>-a-V<hasta>.db` y después migra ([MisGastosLauncher.actualizarBase](../../src/main/java/com/misgastos/MisGastosLauncher.java)). Se conservan las 10 últimas; la limpieza de las copias diarias no las toca.
- Si la copia no se puede hacer, la base **no** se actualiza y el programa no abre, con un mensaje que lo explica (misma política que la copia previa a importar). Una base nueva, vacía o al día no genera copia.
- Motivo: la copia diaria se omite si ya hubo una ese día, así que podía no reflejar lo registrado justo antes de actualizar.
- **Bloqueo (aprobado el mismo día):** si la versión guardada en la base ([MigracionesBase.versionGuardada](../../src/main/java/com/misgastos/MigracionesBase.java)) es mayor que la última migración que trae el programa, no se migra, no se copia y no arranca Hibernate: el programa muestra «Esta base de datos es de una versión más nueva de ExpenseFlow… Instala la versión más reciente del programa. Tus datos no se modificaron.» y se cierra. Antes un programa más viejo abría la base y Hibernate `update` podía modificarla. Solo protege desde la versión que lo incluye.
- Los errores al preparar la base (bloqueo, copia previa fallida o migración fallida) ahora se muestran en una ventana antes de cerrar (`avisarErrorBase`); antes el programa se cerraba sin explicar el motivo.

### DEC-030 · Errores de hoy en el botón de Diagnóstico
**Aprobada por el propietario el 2026-12-10** (mejora pendiente de DEC-024/025).
- Para administradores con acceso a Diagnóstico, un número rojo sobre el ícono del botón muestra los errores (nivel ERROR) de hoy que todavía no vieron; el tooltip lo explica. Hasta «99+».
- Se cuenta al entrar y cada minuto, fuera del hilo de pantalla, leyendo solo lo nuevo de `misgastos.log` ([ErroresHoy](../../src/main/java/com/misgastos/diagnostico/ErroresHoy.java)); las líneas de la traza no cuentan.
- Al abrir Diagnóstico los errores de hoy quedan como vistos (se recuerda en las preferencias de Windows del usuario, solo fecha y número) y el número desaparece; los errores nuevos vuelven a mostrarlo. Al día siguiente empieza de cero.
- Límite conocido: si el registro pasa de 10 MB el mismo día y el programa se abre después, los errores de la parte ya archivada no se cuentan (siguen visibles en Diagnóstico).

### DEC-029 · Confirmación al copiar y aviso de balance de turnos
**Aprobada por el propietario el 2026-12-10** (pendientes de Turnos del 2026-12-09).
- **Confirmación:** «Copiar semana anterior» pregunta antes de reemplazar una semana que ya tiene al menos una celda (turno o descanso, guardado o pintado): «Reemplazar» / «Cancelar». Si la semana está vacía copia directo, como antes. Sin botones nuevos.
- **Recomendación según historial (H-04):** DEC-013 ya reparte mañana y tarde al copiar (alternancia T1/T2 y domingo rotativo con historial), así que no se agrega «Copiar repartiendo parejo». Se agrega un **aviso** en la fila de control: si una persona estuvo al menos 3 semanas más en un turno principal que en el otro, en las últimas 8 guardadas (con al menos 4 semanas contadas), y esta semana la tienen otra vez en ese turno, aparece «X lleva N de las últimas M semanas en Turno … y esta semana también está ahí». Cada semana cuenta por el turno principal donde estuvo más días; las semanas partidas, el medio turno y los descansos no cuentan. Los turnos principales son los dos con encargada. Solo avisa: no cambia celdas ni bloquea (regla confirmada: la encargada siempre puede editar).

### DEC-028 · Respaldos exportados cifrados con contraseña propuesta
**Aprobada por el propietario el 2026-12-10** (opción A con contraseña propuesta por el programa).
- **Exportar** (pantalla Respaldo) guarda siempre un `.mgbak` cifrado: la base se copia de forma consistente a un temporal en la carpeta de datos, se comprime y se cifra con AES-256-GCM; la clave sale de la contraseña con PBKDF2-HMAC-SHA256 (600 000 iteraciones, sal aleatoria). La cabecera (marca, versión, iteraciones, sal, IV) va autenticada. El temporal se borra siempre.
- **Contraseña:** la elige quien exporta. El programa propone una fuerte y fácil de anotar (cuatro palabras de una lista de 256 y cuatro dígitos, «TIGRE-NUBE-PIEDRA-RIO-4821», unos 45 bits), con «Proponer otra», «Copiar» e «Imprimir»; se puede escribir otra de al menos 8 caracteres. «Exportar» se habilita solo al marcar «Ya anoté o guardé esta contraseña». Aviso explícito: sin la contraseña nadie puede abrir el respaldo, ni soporte. No hay recuperación (la opción C, recuperación por el proveedor, no se aprobó).
- **Importar** acepta `.mgbak` (pide la contraseña; si se escribió en minúsculas la propuesta, también se prueba en mayúsculas) y `.db` de versiones anteriores sin cambios. Lo demás sigue igual: validación, copia previa y aplicación al reiniciar (DEC-009).
- **Sin cambios:** las copias automáticas de la carpeta `respaldos` siguen sin cifrar (están junto a la base; cifrarlas no agrega protección). No hay botón para exportar sin cifrar.
- Exportar usa ahora el nombre y el aviso comunes de las exportaciones (DEC-023): «Respaldo ExpenseFlow - AAAA-MM-DD.mgbak».

### DEC-027 · Código de soporte en lugar de la contraseña universal
**Aprobada por el propietario el 2026-12-10.** Hoy el proveedor da soporte y recupera accesos olvidados con la contraseña de fábrica que comparten `admin` y `owner` en todas las instalaciones (plantilla + V5). Este cambio agrega una vía segura; la contraseña de fábrica **sigue funcionando** hasta que se apruebe e instale el cambio obligatorio (opción 1) y el instalador sin contraseña de fábrica (opción 2), que van después.
- **Flujo:** en el login, «¿Olvidaste tu contraseña o necesitas soporte?» muestra un código de solicitud corto (`S-XXXX-XXXX`, base32 de Crockford sin I/L/O/U, 7 caracteres al azar y un dígito de control). El proveedor ejecuta `GeneradorLicencias soporte <código>`, que firma `SOPORTE|<código>` con su llave privada Ed25519 y devuelve el código de desbloqueo (firma en base32, 103 caracteres en bloques de 4; se envía por WhatsApp o correo). El programa lo verifica con la llave pública de las licencias o las de emergencia.
- **Seguridad:** sin secretos en el programa (solo llaves públicas). Cada solicitud vive en memoria, sirve una sola vez y se descarta al cerrar la ventana. La autorización es un objeto de un solo uso que exigen `UsuarioService.entrarConSoporte` y `restablecerConSoporte`.
- **Acciones:** entrar una vez como Administrador general sin cambiar contraseñas (auditoría `SOPORTE_ACCESO`), o ponerle una contraseña nueva de al menos 8 caracteres, cerrando sus sesiones recordadas (auditoría `SOPORTE_CONTRASENA`). No pide aprobación adicional del dueño (decisión del propietario).
- **Llave de emergencia:** el programa acepta las llaves públicas de `CodigoSoporte.LLAVES_EMERGENCIA`. El proveedor creó la suya el 2026-12-10 y entregó la pública, ya incluida; la privada se guarda fuera de uso. Solo las instalaciones con esta versión o posterior la aceptan. Las licencias siguen aceptando solo la llave principal.
- **Generador:** nueva versión en [documentacion/herramientas](../herramientas/GeneradorLicencias.java) con `soporte`, `comprobar` y `claves-emergencia`; `claves` y `firmar` sin cambios. `Soporte.bat` lo ejecuta pidiendo el código. Cada código de soporte queda en `registro_soporte.csv` (fecha, solicitud, nota, llave).

### DEC-026 · Huella de «Recordarme» y revisión de permisos de la carpeta de datos
**Aprobada por el propietario el 2026-12-10** (opción A de la revisión de DT-008).
- **Huella de la llave:** la tabla `sesiones_recordadas` guarda solo el SHA-256 de la llave de «Recordarme»; la llave queda únicamente en el registro de Windows del usuario. Una copia de la base (respaldos diarios, copias previas, `.db` exportados) ya no trae una llave que sirva para entrar. No cambia el esquema: la huella ocupa la misma columna `token`.
- **Al arrancar** (`RevisionSeguridadArranque`): se borran las sesiones vencidas y las de antes del cambio, que guardaban la llave tal cual. Quien las tenía entra una vez con su contraseña y vuelve a marcar «Recordarme».
- **Permisos:** al arrancar se revisa quién puede leer `%USERPROFILE%\MisGastos` (`PermisosCarpeta`). Si hay cuentas distintas de la propia, el sistema y los administradores, queda un WARN en el registro. El programa no cambia permisos.
- **Sin cambios:** las contraseñas, la cuenta `owner` creada por V5 (TASK-013 sigue abierta) y la duración de 30 días.
- **Hallazgo del 2026-12-10:** la carpeta de datos del equipo de desarrollo tiene un permiso de lectura explícito para `CodexSandboxUsers`, agregado por una herramienta externa, no por ExpenseFlow. Quitarlo queda a decisión del propietario.

### DEC-025 · Ficha de arranque y paquete de diagnóstico
**Aprobada por el propietario el 2026-12-10.**
- **Ficha de arranque:** al abrir el login se escribe una línea INFO «Ficha de arranque: …» con la versión del programa (la que jpackage pone en `jpackage.app-version`, «(desarrollo)» fuera del instalador), Java, Windows, pantalla con su escala, memoria máxima, procesadores, versión del esquema, tamaño de la base, espacio libre y tiempo de arranque (`FichaEquipo`, llamado desde `MisGastosApplication.start`). No lleva rutas completas, nombre del equipo ni usuario de Windows. Si falla, se registra un WARN y el arranque sigue.
- **Paquete de diagnóstico:** el botón «Generar paquete de diagnóstico» de «Diagnóstico y registros» guarda un .zip (`PaqueteDiagnostico`) con `LEEME.txt`, `ficha-equipo.txt` y los archivos `.log` y `.log.gz` de la carpeta de registros modificados en los últimos 7 días. Nunca incluye la base de datos, respaldos ni la licencia: solo entran archivos de registro. Se escribe primero en un temporal y se mueve al final. Usa el nombre, la carpeta recordada y el aviso de las exportaciones (DEC-023).

### DEC-024 · Registro con contexto, códigos de error y datos enmascarados
**Aprobada por el propietario el 2026-12-10** (las tres primeras mejoras de registro propuestas).
- **Contexto:** cada línea de `misgastos.log` lleva «{usuario · pantalla}» después del hilo (`ContextoLog`, `%contexto` en `logback-spring.xml`). El usuario se toma al iniciar sesión y se borra al cerrarla; la pantalla, del botón del menú. Es estático, no por hilo, porque la aplicación tiene un solo usuario a la vez y así lo ven también los hilos de fondo. La pantalla «Diagnóstico y registros» lo muestra en la columna «Usuario · pantalla», lo incluye en la búsqueda y sigue leyendo las líneas viejas sin contexto.
- **Código de error:** cada ERROR con excepción lleva «[E-XXXXX]» delante del mensaje (`%codigo`) y los avisos al usuario muestran el mismo código (`CodigoError.texto` en lugar de `e.getMessage()`, en 35 controladores). Los mensajes que lanza el propio código de la aplicación como validación (por ejemplo, «La fecha de inicio debe ser anterior…») se siguen mostrando tal cual; los errores inesperados muestran «Ocurrió un error inesperado» (o, si es de archivo, «No se pudo leer o escribir el archivo…») y el código, no el texto técnico.
- **Datos personales en el registro (DT-008):** cédulas enmascaradas («*****884», `DatoSensible.cedula`), empleados por su número interno en lugar del nombre y el usuario de un inicio de sesión fallido reducido a la primera letra y el largo, porque puede ser una contraseña escrita en el campo equivocado. Los nombres de cuenta del programa se conservan, porque son el contexto que se necesita.

### DEC-023 · Modernización visual «Enterprise Hybrid»
**Aprobada por el propietario el 2026-12-09**, con implementación integral restringida a CSS y FXML. El menú lateral es azul medianoche (`#0B1120`), con indicador violeta en la opción activa. La barra superior es clara, el área de trabajo es gris muy claro y la marca es índigo (`#4F46E5`). Los colores viven en `css/tokens.css`, que se importa al inicio de `styles.css`. Los botones son planos, sin degradados. Hay estilos globales para controles que no tenían clase: botón, casilla, pestaña, lista, menú contextual, barra de progreso, barra de desplazamiento y calendario. Los textos y los estados semánticos cumplen contraste AA. El nombre visible pasa de «ExpenseFlow» a «MisGastos» solo en los FXML.

El propietario autorizó después ajustar el Java, solo en el aspecto:
- 90 colores fijos de los `setStyle` de 22 clases pasan a los tokens.
- En las ventanas emergentes, que no cargan `styles.css` (lista del login, filtro tipo Excel y pantalla de carga), se usan los mismos valores en HEX.
- La paleta del gráfico de pastel del Inicio queda en HEX porque también la usa `Color.web`.
- El avatar tiene un color plano.
- Los títulos de ventana y la pantalla de carga dicen «MisGastos».

Siguen fuera de alcance:
- `Diseno.APP` y los pies de página de los PDF y Excel, que dicen «ExpenseFlow», porque son exportaciones;
- la paleta propia del calendario de turnos;
- el tema oscuro.

**Segunda fase, aprobada el 2026-12-09 (solo CSS y FXML).**

Paleta refinada:
- Menú `#111827`, con la opción activa en índigo profundo `#312E81`.
- Acentos: violeta, azul informativo y turquesa para gráficos, cada uno con su fondo suave.
- Fondo `#F1F5F9`, bordes `#CBD5E1` y texto secundario `#475569`. El texto terciario usa `-text-subtle` (`#5B6B82`), que cumple AA sobre el fondo.

Correcciones de causa raíz:
- Las casillas y los radios tienen un tamaño fijo de 17 px; antes dependían del tamaño de letra.
- La regla global de alineación de las celdas anulaba el `setAlignment` del Java.
- Las 50 columnas de cifras van a la derecha con la clase `col-numero`.
- Barras de desplazamiento de 8 px, botones de una sola altura y títulos de pantalla de 20 px.
- El avatar del administrador pasa a índigo profundo redefiniendo `-warning` solo en `.user-avatar`.
- El aviso de licencia de la barra superior tiene separación y no se corta.

Luego el propietario autorizó dos ajustes solo de aspecto en el Java:
- la fila de total de Contadores pasa del amarillo a `-total-fondo` (índigo suave);
- el aviso de licencia del login pasa del rojo sólido al ámbar suave, con borde y 10 px de separación del botón.

Ajuste posterior pedido por el propietario: la barra superior usa el mismo azul medianoche del menú, así el marco oscuro es continuo. El aviso de licencia de Respaldo va en su propia fila.

Tercera ronda, aprobada por el propietario (mejoras 1, 2, 3 y 7):
- Jerarquía de botones: un solo botón sólido índigo por zona, los demás con borde y los destructivos con borde rojo.
- Encabezado de pantalla único: `panel-header`, `page-header` e `icon-circle` pasan a ser globales.
- Control segmentado `segmentado`/`seg` para los filtros de fecha.
- Un solo tamaño de campo en Contadores.

Menú y barra superior, aprobados por el propietario:
- Grupos del menú plegables, opciones de 30 px y búsqueda rápida con Ctrl + K, siguiendo el patrón actual de los programas de gestión.
- Reloj, fecha e indicador «Sesión activa» en la barra superior, solo en la presentación.

Login, pedido por el propietario el 2026-12-09:
- Degradado de marca cian `#0ACFFE` → azul `#495AFF` (tokens `-marca-cian` y `-marca-azul`) en el círculo del logo y en la franja superior de los avisos «ya está abierto» y «No se pudo iniciar sesión». El texto blanco sobre el cian no llega a AA, así que no se usa en botones.
- Fondo del login: resplandor radial azul `#1C3383` en el centro que pasa por `#0F1A48` y se apaga a casi negro `#121214` en los bordes (tokens `-login-fondo-1` a `-login-fondo-3`), elegido por el propietario a partir de una referencia. Sustituye los fondos cian → azul y medianoche → acero, que se probaron antes.
- Botón «Iniciar Sesión» en el azul de marca `#495AFF` (texto blanco 5,0:1), con hover `#3445E6` y pulsado `#2836C4`.
- El aviso de usuario o contraseña incorrectos es una tarjeta sin barra de Windows; se cierra con «Aceptar», Enter o Esc.
- El nombre visible del programa es «ExpenseFlow» en todas las pantallas (aprobado por el propietario el 2026-12-09): login, barra superior y bienvenida del Inicio, títulos de ventana, pantalla de carga, aviso «ya está abierto», selector de archivos de Respaldo, mensajes al importar una copia y la consulta en Excel. Sustituye el punto anterior «Los títulos de ventana y la pantalla de carga dicen "MisGastos"».
- Siguen como «MisGastos», a propósito, porque cambiarlos afecta datos o instalaciones existentes: la carpeta de datos `%USERPROFILE%\MisGastos` (y los textos que la nombran), la base `misgastos.db`, el texto usado en el identificador de la licencia (`LicenciaService`), los mensajes del registro interno, el paquete `com.misgastos`, el nombre del proyecto Maven y el instalador.

Pantalla de carga, pedida por el propietario el 2026-12-10 a partir de una animación de referencia en HTML y CSS (opción A, elegida entre dos):
- La barra sigue el progreso real del arranque de Spring, como antes. Un cursor dibujado entra, hace clic en el borde de la barra, cambia a la flecha doble y la va jalando a medida que avanza; la barra agarrada lleva borde cian.
- Cuando el programa está listo, el cursor da el último jalón al 100 %, suelta («CARGANDO» pasa a «COMPLETO»), hace clic en el anillo que gira alrededor del logo, el anillo se pone verde, aparece un ✓ y la ventana se encoge y desaparece. El final dura alrededor de 1 s, con el login ya abierto detrás. El propietario la probó en el programa real el 2026-12-10, le pareció bien y pidió que fuera un poco más rápida, así que todos los tiempos se acortaron (el final pasó de unos 1,9 s a 1,0–1,2 s).
- Se descartó la opción B (el cursor solo al terminar la carga), porque agregaba unos 3 s después de que el programa ya estaba listo.

Exportaciones PDF y Excel, aprobadas por el propietario el 2026-12-10 a partir de un mockup hecho sobre una referencia suya, «con un poco de color»:
- Se aplican en las clases compartidas `PdfEstilo`, `ExcelEstilo`, `HojaExcel` y `Diseno`, así que llegan a todos los informes que las usan (gastos, clientes, contadores, gestión y billeteros). El recibo de nómina y el calendario de turnos conservan su diseño propio, y la paleta anterior de `Diseno` se mantiene para ellos.
- PDF: franja azul medianoche `#0F172A` con logo de barras, «ExpenseFlow», el lema y una curva azul de marca `#495AFF` y cian `#0ACFFE`; píldora con el nombre del informe; título grande con el período marcado en azul; indicadores en tarjetas azul suave (cantidades) o verde suave (dinero) con un ícono «#», «$» o «%»; tabla con encabezado azul profundo `#1E3A8A`, filas alternas azul muy claro, «$0» en gris y totales en azul claro con raya azul profundo; pie con «Generado el…» y «Página N de T».
- Excel: franja «ExpenseFlow + lema» combinada a lo ancho de la tabla con una línea azul debajo; título, período, indicadores en celdas de color, encabezado azul profundo con filtros, filas alternas y totales en azul claro. Los totales siguen siendo fórmulas.
- Columnas e impresión, a pedido del propietario el 2026-12-10 («algunas columnas tienen mucho espacio» y «al imprimir salían mal dimensionados»): en el PDF el ancho de cada columna sale de lo que ocupa su contenido y el espacio sobrante se reparte por igual entre todas; si la tabla no cabe, solo se encogen las columnas de texto largo. Los anchos que pasa cada informe a `PdfEstilo.tabla` dejan de usarse como porcentajes. Todos los Excel se imprimen en papel Carta, como los PDF (antes `HojaExcel` usaba A4), con todo el ancho en una página, márgenes de 1,3 cm a los lados y 1,8 cm arriba y abajo, centrados y con número de página; la lista de gastos, la consulta de totales y el reporte de billeteros no tenían ninguna configuración de impresión.
- Nombre y aviso de las exportaciones, aprobados por el propietario el 2026-12-10: el archivo se propone como «Tipo de informe - filtro - período» (por ejemplo «Consolidado por cliente - noviembre 2026.xlsx»), sin emojis ni caracteres que Windows no acepta, con el período legible (mes, varios meses, año, día o rango con fechas AAAA-MM-DD), sin la hora, con « (2)» si el nombre ya existe en la carpeta y en la última carpeta usada (o el Escritorio). Al terminar se muestra un aviso con el nombre, la carpeta y el tamaño y los botones «Abrir archivo», «Abrir carpeta» y «Cerrar», en vez del mensaje «Éxito» con la ruta cortada. Se aplica en Informes, lista de gastos, consulta de totales, clientes, calendario y turnos, máquinas y reportes de billeteros. `ReportesController` no se tocó porque no se encontró dónde se carga su pantalla.
- Lema: el propietario pidió quitar «Gestión financiera empresarial» y poner algo propio de la app; se usa «Control de gastos y operación» (`Diseno.LEMA`).

Sustituye como dirección visual la recomendación A «Libro mayor» de la [propuesta](14_PROPUESTA_DISENO_UI.md).
- **Orden del arranque (2026-12-10, a pedido del propietario):** primero termina y se cierra la pantalla de carga, después aparece el login y recién entonces corren la licencia y el inicio automático de «Recordarme». Antes el login se mostraba y el inicio automático abría el programa con la pantalla de carga todavía encima. En la etapa larga (base de datos y módulos) la barra ya no se queda quieta en 80 %: sigue avanzando despacio hasta 10 puntos por encima, sin pasar de 97 %.

### DEC-022 · Copia de seguridad antes de cambiar una quincena terminada
**Aprobada por el propietario el 2026-12-09** (opción 3 de las siguientes mejoras). Si quien tiene permiso confirma un cambio de turnos u horas en una quincena que ya terminó (DEC-016–018), antes de guardar se hace una copia verificada de la base en la carpeta de respaldos con el prefijo `antes-de-cambiar-quincena_`, aparte de las copias diarias. Se conservan las 10 últimas. El Registro de cambios (VALOR_NOMINA_CAMBIADO) dice qué copia quedó. Si la copia falla, se pregunta si guardar sin ella y eso queda anotado. Para deshacer un error se importa esa copia desde Respaldo. SEG-007.

### DEC-021 · Periodo de prueba más firme y modo solo consulta
**Aprobada por el propietario el 2026-12-09** (mejoras 1, 2, 3 y 5 del periodo de prueba). Se mantienen los 3 meses, el secreto de firma y las copias existentes, así que los clientes en prueba siguen con su misma fecha. (1) Una cuarta copia firmada va dentro de la base (`control_licencia`, V21); si faltan todas las copias, la prueba cuenta desde la primera migración aplicada de la base, y solo una base nueva es primer arranque. Una copia de la base que no valida se ignora sin bloquear. (2) Franja con la fecha de fin en el login y la barra superior desde 15 días antes, y ventana los días 15, 7, 3, 1 y 0. (3) Al vencer, el diálogo ofrece «Solo consultar»: se ve y exporta todo, pero Hibernate rechaza guardar, salvo registro de cambios, sesiones recordadas y comprobantes de exportación. (5) Respaldo y el diálogo de activación avisan si hay una licencia guardada que no es válida. Límite aceptado: quien restaura en otro equipo una base de una prueba anterior sigue con la fecha original. SEG-006.

### DEC-020 · Tipo de salario por empleado
**Aprobada por el propietario el 2026-12-09.** Las encargadas ganan más que el mínimo y el propietario quiere que el salario se actualice solo cuando cambie el mínimo. Cada empleado tiene un tipo: «Salario fijo» (el valor escrito, comportamiento anterior y valor por defecto de todos), «Salario mínimo» o «Mínimo + adicional» (por ejemplo, mínimo + 100.000). Los tipos basados en el mínimo usan el SALARIO_MINIMO vigente de cada quincena, así que el aumento de enero no cambia los recibos de diciembre. Límite aceptado: el tipo y el adicional no tienen fecha de vigencia propia. Se elige en la ventana del empleado (sección «Datos de nómina»). V20, NOM-012.

### DEC-019 · Pago de incapacidad y vacaciones
**Aprobada por el propietario el 2026-12-09** (pregunta 2 de DEC-004), a confirmar con el contador. Los días de incapacidad y vacaciones se siguen descontando del básico y del auxilio, pero se pagan aparte en el recibo. Incapacidad común: porcentaje del parámetro «Pago de incapacidad de origen común» (6667 = 66,67 %, el valor de ley si no se carga), nunca menos que el salario mínimo diario. Nuevo tipo «Incapacidad laboral»: 100 %. Vacaciones: 100 %. Todos los días de incapacidad se pagan en la nómina; el cobro a la EPS o la ARL queda fuera del programa. Permiso y falta siguen sin pagarse. Sin cambios en la base de datos. NOM-011. [CalculadoraRecibo](../../src/main/java/com/misgastos/service/CalculadoraRecibo.java) · [ReciboService](../../src/main/java/com/misgastos/service/ReciboService.java).

### DEC-018 · Permiso para modificar quincenas terminadas
**Aprobada por el propietario el 2026-12-09.** Nuevo permiso de acción «Modificar quincenas terminadas», que aparece como casilla en Usuarios (grupo PERSONAS). El Administrador general siempre lo tiene. Administrador y Usuario no lo tienen por su rol: solo si el Administrador general lo marca. Sin el permiso, el aviso de quincena terminada muestra el valor antes → después, el cambio no se guarda y el Registro de cambios anota QUINCENA_TERMINADA_SIN_PERMISO. La revisión se hace en la pantalla, como los demás permisos por ventana; los servicios de turnos no la repiten. No cambia la base de datos: se guarda en `usuario.permisos`. [Ventana](../../src/main/java/com/misgastos/model/Ventana.java) · [UsuarioService.puedeModificarQuincenasTerminadas](../../src/main/java/com/misgastos/service/UsuarioService.java) · [AvisoQuincenaCerrada](../../src/main/java/com/misgastos/controller/AvisoQuincenaCerrada.java).

### DEC-017 · Valor de los recibos antes y después al cambiar una quincena terminada
**Aprobada por el propietario el 2026-12-09.** Cuando un cambio de turnos u horas toca una quincena terminada (DEC-016), el aviso muestra el valor neto a pagar de cada persona afectada, antes → después y la diferencia. Para conocer el «después» sin guardar, el cambio se ensaya dentro de una transacción que siempre se deshace. Si se elige guardar, el cambio se guarda de verdad y el Registro de cambios anota VALOR_NOMINA_CAMBIADO con el origen y los valores. No cambia el cálculo del recibo ni la base de datos. Siguiente paso propuesto y no implementado: respaldo automático antes de esos cambios (el permiso se implementó en DEC-018). [ImpactoNominaService](../../src/main/java/com/misgastos/service/ImpactoNominaService.java) · [AvisoQuincenaCerrada](../../src/main/java/com/misgastos/controller/AvisoQuincenaCerrada.java).

### DEC-016 · Aviso al cambiar una quincena que ya terminó
**Aprobada por el propietario el 2026-12-09.** Antes de guardar cambios de turnos u horas (semana, «Editar este día», «Editar horas», «Restablecer» y horario del turno), si algún día cambiado cae en una quincena que ya terminó (la 1 cierra el 15; la 2, el último día del mes), se muestra cuál y se pregunta «Guardar de todas formas» o «No guardar». No bloquea. En la semana solo cuentan los días que cambiaron. El criterio es solo la fecha: el propietario descartó usar la exportación de comprobantes, porque exportar es informativo y no indica pago. La importación desde Excel no pasa por este aviso. Relacionado con DT-005 y DEC-007. [AvisoQuincenaCerrada](../../src/main/java/com/misgastos/controller/AvisoQuincenaCerrada.java) · [ProgramacionService.avisoQuincenasCerradas](../../src/main/java/com/misgastos/service/ProgramacionService.java).

### DEC-015 · Editar un solo día desde el calendario
**Aprobada por el propietario el 2026-12-09.** Clic derecho en un día (o en un nombre) → «Editar este día»: para cada persona se elige turno, Des o vacío solo ese día, con los avisos del día en vivo. Se guarda sobre la semana guardada en ese momento con `guardarSemana` (mismas validaciones, encargada primero, horas reales conservadas en celdas sin cambio, Registro de cambios) y sin cambiar las encargadas de la semana. El propietario decide además que, cuando una encargada pierde su descanso por cubrir una novedad, el domingo se negocia y se ajusta a mano: «Sugerir intercambio» no se cambia. [ModalEditarDiaController](../../src/main/java/com/misgastos/controller/ModalEditarDiaController.java) · [ProgramacionService.guardarDia](../../src/main/java/com/misgastos/service/ProgramacionService.java).

### DEC-014 · Acciones de la semana solo cuando hacen falta
**Aprobada por el propietario el 2026-12-09.** La ventana de la semana deja de mostrar fijos «Recalcular horas», «Aplicar novedades» y «Sugerir intercambio». «Cubrir N ausencias» y «Darle el domingo a la encargada» aparecen solo cuando hay algo que resolver (mismas propuestas de antes). Recalcular pasa a la ventana del turno: al cambiar su horario, ofrece actualizar con vista previa las celdas de ese turno desde esta semana hasta 26 semanas; las semanas pasadas ya no se recalculan desde la aplicación. [ModalSemanaController](../../src/main/java/com/misgastos/controller/ModalSemanaController.java) · [ModalTurnoController](../../src/main/java/com/misgastos/controller/ModalTurnoController.java).

### DEC-013 · Rotación al copiar la semana
**Aprobada por el propietario el 2026-12-09.** Las encargadas alternan Turno 1 y Turno 2 cada semana (se confirma el comportamiento actual). Los rotativos también pasan al turno contrario y conservan sus días de descanso; reemplaza la rotación circular por ID, que no garantizaba la alternancia ([auditoría H-01/H-02](15_AUDITORIA_TURNOS.md)). Los retirados no se copian y un rotativo nuevo entra al turno con menos gente. El domingo libre rota entre todos (encargadas y rotativos): quien lo tiene en la copia lo cede a la persona de su mismo turno que lleva más tiempo sin descansar un domingo según los descansos guardados en la base, y toma el día de descanso de esa persona; los cupos no cambian. Si nadie del turno tiene un único descanso entre semana para cambiar, queda igual. La encargada puede cambiar cualquier celda antes de guardar; la forma de ingreso no cambia. TUR-003 · [copiarDeAnterior](../../src/main/java/com/misgastos/service/ProgramacionService.java#L439) · [ProgramacionServiceRotacionTest](../../src/test/java/com/misgastos/service/ProgramacionServiceRotacionTest.java).

### DEC-012 · Refuerzo de recaudo
**Aprobada por el propietario el 2026-12-08.** Los días 1 y 16 son de recaudo: el turno 1 lleva una persona más, una encargada que hace el recaudo y deja su turno habitual ese día (no es un día extra; ellas eligen quién). Si el día cae domingo pasa al lunes, aunque sea festivo. Se configura por turno con una casilla y no se añaden botones nuevos. Regla [TUR-009](06_REGLAS_NEGOCIO.md). Efecto conocido: el turno que deja la encargada puede mostrar el aviso «Falta gente» ese día.

### DEC-011 · Revocación de sesiones recordadas
**Aprobada por el propietario el 2026-12-08.** Una sesión recordada solo abre la aplicación si la cuenta existe y está activa; en otro caso se elimina y se muestra el login. Desactivar, cambiar la contraseña o eliminar una cuenta revoca sus sesiones recordadas en todos los equipos. Reactivar no restaura sesiones. Cambiar la propia contraseña también revoca la propia sesión recordada. SEG-002, DT-015, [TASK-010](11_PLAN_MEJORAS.md#task-010).
