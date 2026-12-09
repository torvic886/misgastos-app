# Registro de decisiones

DEC-001 a DEC-010 están **pendientes de aprobación**. DEC-011 está aprobada. La descripción actual es evidencia del código, no una aceptación funcional ni jurídica.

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

### DEC-009 · Respaldo y restauración
Actual: copia diaria, respaldo manual y reemplazo pendiente antes de Spring. Evaluar una instantánea consistente, validación, confirmación persistida y recuperación del original ante interrupción. DT-001. Acordar cuándo una copia queda confirmada, cómo se verifica la compatibilidad y cuándo se puede retirar el original.

### DEC-010 · Precisión del reporte de billeteros
Actual: se truncan fracciones antes de sumar billeteros y después de agregar gastos. Decidir escala, etapa de redondeo y coherencia entre vista, Excel y PDF. Mantener el comportamiento durante la caracterización. [DT-023](09_DEUDA_TECNICA.md#dt-023).

La aprobación de DEC-001–010 sigue pendiente. Las políticas operativas de autorización, revocación y límites de importación se precisan en los criterios de DT-015–019. Cualquier cambio de contrato se registra antes de implementarlo.

### DEC-011 · Revocación de sesiones recordadas
**Aprobada por el propietario el 2026-12-08.** Una sesión recordada solo abre la aplicación si la cuenta existe y está activa; en otro caso se elimina y se muestra el login. Desactivar, cambiar la contraseña o eliminar una cuenta revoca sus sesiones recordadas en todos los equipos. Reactivar no restaura sesiones. Cambiar la propia contraseña también revoca la propia sesión recordada. SEG-002, DT-015, [TASK-010](11_PLAN_MEJORAS.md#task-010).
