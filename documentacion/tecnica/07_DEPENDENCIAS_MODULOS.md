# Dependencias funcionales

| Productor → consumidor | Datos compartidos | Invariante e impacto |
|---|---|---|
| Gastos/categorías → presupuesto, clientes, reportes y billeteros | Fecha, valor, clasificación, estado | Conservar total y alcance de papelera; una reclasificación cambia agregados |
| Clientes → gastos e informes | Identificación textual, nombre e histórico | Mantener el vínculo lógico y preservar gastos al quitar la ficha |
| Empleados/turnos/festivos → nómina | Vigencia, horas reales, descanso y día especial | Conservar horas si no cambia turno y distinguir fecha inicio de calendario |
| Novedades → turnos y nómina | Rango y tipo | Cobertura y descuento son decisiones separadas; solapamientos descuentan un día único |
| Parámetros/ficha → horas, cálculo y PDF | Vigencias, salario, tasas | La franja nocturna cambia por día; los importes usan corte quincenal |
| Máquinas/lecturas → contadores, casino, gestión y acumulados | Deltas, denominación y tipos | Mantener base válida anterior; inicial, reinicio y copia no facturan |
| Billeteros/gastos → resumen operativo | Diferencias e IDs de rubros | No mezclar billeteros registrados con acumulado derivado de lecturas |
| Seguridad/auditoría/respaldos → administración | Actor, permiso y copia | Conservar control de acceso, trazabilidad y consistencia al recuperar |

Componentes compartidos: GastoService, AuditoriaService, UsuarioService, SesionActual, Ventana, ProductoNormalizador, SelectorFecha, SceneManager y utilidades de diseño. Las rutas concretas están en [clases](03_INDICE_CLASES.md) y los contratos en [reglas](06_REGLAS_NEGOCIO.md).
