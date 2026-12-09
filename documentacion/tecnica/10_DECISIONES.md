# Registro de decisiones

DEC-009 y DEC-011 están aprobadas. Las demás están **pendientes de aprobación**. La descripción actual es evidencia del código, no una aceptación funcional ni jurídica.

### DEC-001 · Recargo nocturno y HEN
Actual: RN incluye los minutos HEN al ensamblar el recibo pese al comentario. Decidir si RN se liquida solo sobre minutos ordinarios nocturnos o si el recargo adicional de HEN es deliberado. Aportar casos de cálculo y PDF. NOM-006, DT-004.

### DEC-002 · Jornada semanal
Actual: clave configurable disponible y tope fijo por lunes en el algoritmo. Decidir autoridad, vigencia y tratamiento de semanas que contienen cambios. NOM-002/008, DT-006.

### DEC-003 · Extras dominicales y festivas
Actual: HDF/HFN domina la clasificación. Decidir si se requiere una clase adicional, otro porcentaje o mantener la prioridad. Revisar acumulación de excesos y presentación. NOM-003/006, DT-006.

### DEC-004 · Novedades y días liquidados
Actual: cuatro tipos descuentan días únicos y las horas siguen la grilla. Decidir elegibilidad, efecto sobre básico/auxilio y qué hacer con turnos solapados. NOM-004, DT-006.

### DEC-005 · Ingresos y retiros
Actual: vigencia afecta inclusión en el período, con base de 15 días. Decidir prorrateo, límites inclusivos y tratamiento de períodos parciales. NOM-001/004, DT-006.

### DEC-006 · Tarifas dentro del período
Actual: importes usan fecha de cierre y la franja nocturna se resuelve por día. Decidir si se segmenta por vigencia y cuándo se redondea. NOM-006–008, DT-006.

### DEC-007 · Conservación histórica
Actual: folio permanente e importes recalculables. Decidir instantánea, versionado de correcciones, reimpresión y momento de registro. NOM-009/010, DT-005.

### DEC-008 · Autoridad del esquema
Actual: baseline implícita y DDL concurrente de migraciones e Hibernate. Propuesta a evaluar: esquema versionado completo y retirada escalonada de update. Exigir prueba de instalaciones limpias, actualizaciones y rollback. DT-002/003/007.
**Aprobación parcial del propietario (2026-12-08): solo pasos 1 y 2.** (1) Una migración aditiva declara las columnas que solo creaba Hibernate. (2) Una prueba compara la instalación limpia (plantilla + migraciones) con las entidades. Siguen **pendientes de aprobación**: (3) pasar `ddl-auto` de `update` a `validate`, y (4) informar huérfanos tras migrar. La corrección de la plantilla (añadir `gastos.fecha_eliminacion` y `gastos.nombre_persona`) se aprobó el mismo día (ver [DT-002](09_DEUDA_TECNICA.md#dt-002)). `ddl-auto=update` no cambia.

### DEC-009 · Respaldo y restauración
**Aprobada por el propietario el 2026-12-08.** (1) Una copia es válida si la genera SQLite (`VACUUM INTO`, incluye el `-wal`), abre sin errores (`PRAGMA quick_check`) y contiene la tabla `usuarios`; si no, se borra y se informa el fallo, sin copia directa del archivo como alternativa. Ampliación aprobada el mismo día: una copia a restaurar se rechaza si su versión de esquema (`schema_migraciones`) es mayor que la última migración incluida en el programa; las copias de igual o menor versión se aceptan. (2) Antes de restaurar se guarda siempre una copia verificada de la base actual en `respaldos`, se conservan las 10 últimas y el original no se elimina hasta que la base nueva haya arrancado. (3) Si la restauración se interrumpe o la base nueva no arranca, se vuelve automáticamente a la anterior y se avisa. Fase 1 implementada con [TASK-003](11_PLAN_MEJORAS.md#task-003); fases 2 y 3 en [TASK-004](11_PLAN_MEJORAS.md#task-004) y [TASK-005](11_PLAN_MEJORAS.md#task-005). DT-001.

### DEC-010 · Precisión del reporte de billeteros
Actual: se truncan fracciones antes de sumar billeteros y después de agregar gastos. Decidir escala, etapa de redondeo y coherencia entre vista, Excel y PDF. Mantener el comportamiento durante la caracterización. [DT-023](09_DEUDA_TECNICA.md#dt-023).

La aprobación de DEC-001–008 y DEC-010 sigue pendiente. Las políticas operativas de autorización, revocación y límites de importación se precisan en los criterios de DT-015–019. Cualquier cambio de contrato se registra antes de implementarlo.

### DEC-012 · Refuerzo de recaudo
**Aprobada por el propietario el 2026-12-08.** Los días 1 y 16 son de recaudo: el turno 1 lleva una persona más, una encargada que hace el recaudo y deja su turno habitual ese día (no es un día extra; ellas eligen quién). Si el día cae domingo pasa al lunes, aunque sea festivo. Se configura por turno con una casilla y no se añaden botones nuevos. Regla [TUR-009](06_REGLAS_NEGOCIO.md). Efecto conocido: el turno que deja la encargada puede mostrar el aviso «Falta gente» ese día.

### DEC-011 · Revocación de sesiones recordadas
**Aprobada por el propietario el 2026-12-08.** Una sesión recordada solo abre la aplicación si la cuenta existe y está activa; en otro caso se elimina y se muestra el login. Desactivar, cambiar la contraseña o eliminar una cuenta revoca sus sesiones recordadas en todos los equipos. Reactivar no restaura sesiones. Cambiar la propia contraseña también revoca la propia sesión recordada. SEG-002, DT-015, [TASK-010](11_PLAN_MEJORAS.md#task-010).
