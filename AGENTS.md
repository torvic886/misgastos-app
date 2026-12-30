# MisGastos

Aplicación de escritorio JavaFX con Spring Boot, Spring Data JPA, Hibernate y SQLite. Java 17 y Maven Wrapper. El monolito está organizado por capas bajo `src/main/java/com/misgastos`. El arranque oficial es `MisGastosLauncher.main`.

## Navegación selectiva

Consulta el [índice técnico](documentacion/tecnica/00_INDICE.md) y abre solo los documentos pertinentes. El código fuente determina el comportamiento implementado. Una propuesta, hipótesis o prueba existente no equivale a un requisito aprobado.

| Tarea | Abre primero |
|---|---|
| Gasto o presupuesto | [Gastos](documentacion/tecnica/modulos/GASTOS.md) o [Presupuestos](documentacion/tecnica/modulos/PRESUPUESTOS.md) |
| Personal, calendario o recibos | [Turnos](documentacion/tecnica/modulos/TURNOS.md) o [Nómina](documentacion/tecnica/modulos/NOMINA.md) |
| Operación o clientes | [Contadores](documentacion/tecnica/modulos/CONTADORES.md) o [Clientes](documentacion/tecnica/modulos/CLIENTES.md) |
| Exportación o acceso | [Reportes](documentacion/tecnica/modulos/REPORTES.md) o [Seguridad](documentacion/tecnica/modulos/SEGURIDAD.md) |
| Tareas y avisos | [Tareas](documentacion/tecnica/modulos/TAREAS.md) |
| Arranque, UI o dependencias | [Arquitectura](documentacion/tecnica/02_ARQUITECTURA.md) y [clases](documentacion/tecnica/03_INDICE_CLASES.md) |
| Persistencia, integridad o esquema | [Base de datos](documentacion/tecnica/04_BASE_DATOS.md) y [migraciones](documentacion/tecnica/05_MIGRACIONES.md) |
| Pruebas, riesgos o cambio de política | [Pruebas](documentacion/tecnica/08_PRUEBAS.md), [deuda](documentacion/tecnica/09_DEUDA_TECNICA.md) y [decisiones](documentacion/tecnica/10_DECISIONES.md) |

## Protocolo

1. Identifica la funcionalidad solicitada y el módulo afectado.
2. Consulta únicamente la documentación pertinente.
3. Localiza las clases, los métodos y los recursos afectados.
4. Identifica las reglas de negocio y los hallazgos relacionados.
5. Verifica las decisiones pendientes de aprobación. Conserva las reglas afectadas hasta que se apruebe su cambio.
6. Analiza dependencias, impacto y compatibilidad con datos existentes.
7. Implementa únicamente los cambios autorizados y conserva el trabajo ajeno.
8. Ejecuta las pruebas apropiadas cuando estén autorizadas, en un entorno seguro con datos sintéticos. La base de producción queda fuera de las pruebas.
9. Cumple el cierre documental obligatorio para los cambios realizados.
10. Resume cambios, resultados reales, riesgos pendientes y rutas de los Markdown actualizados.

## Cierre documental obligatorio

Toda implementación, corrección o refactorización autorizada incluye estos pasos dentro del alcance autorizado:

- Identifica al inicio los documentos afectados y consulta solo sus secciones pertinentes. Si ninguna ficha técnica cambia, registra el motivo en el historial.
- Actualiza clases, métodos y responsabilidades en el [índice de clases](documentacion/tecnica/03_INDICE_CLASES.md) y las fichas afectadas cuando corresponda. Si cambia la persistencia, actualiza migraciones, entidades y relaciones en sus documentos correspondientes.
- Incorpora las reglas nuevas aprobadas al [catálogo](documentacion/tecnica/06_REGLAS_NEGOCIO.md) y registra las decisiones funcionales aprobadas, con su referencia, en [decisiones](documentacion/tecnica/10_DECISIONES.md).
- Registra en [pruebas](documentacion/tecnica/08_PRUEBAS.md) lo que se ejecutó y sus resultados reales. Indica las verificaciones pendientes y por qué quedaron pendientes.
- Actualiza las tareas del [plan](documentacion/tecnica/11_PLAN_MEJORAS.md) y los hallazgos de [deuda](documentacion/tecnica/09_DEUDA_TECNICA.md) que correspondan. Marca una tarea como completada solo si sus criterios de aceptación tienen evidencia suficiente. Si falta evidencia, registra lo pendiente y conserva un estado abierto.
- Añade una entrada al [historial de cambios](documentacion/tecnica/13_HISTORIAL_CAMBIOS.md) con enlaces a las fuentes de detalle. Si el alcance impide una actualización obligatoria, indícalo en el resumen y deja constancia del paso pendiente.

## Convenciones y límites

- Conserva las convenciones Java y Maven del proyecto. Usa nombres descriptivos y cambios pequeños. Reutiliza lógica y entradas existentes.
- Declara las clases con `import` y usa su nombre corto en el código. Evita escribir el paquete completo dentro de campos, métodos o parámetros, por ejemplo `javafx.scene.control.TextField`. Única excepción: dos clases con el mismo nombre en un archivo; importa la más usada y escribe completa la otra.
- Mantén la UI en controladores, los casos de uso y sus transacciones en servicios y el acceso JPA en repositorios. Si el código vigente se aparta de ese patrón, considera el alcance autorizado y registra el impacto antes de mover responsabilidades.
- Trata gastos, nómina, clientes, sesiones, licencias y respaldos como datos sensibles. Usa datos sintéticos en pruebas. Mantén bases y respaldos reales fuera de diagnósticos y salidas. Omite credenciales, identificadores personales, tokens y detalles sensibles de activación.
- Revisa el [historial de migraciones](documentacion/tecnica/05_MIGRACIONES.md) antes de cambiar persistencia. Conserva migraciones distribuidas y usa la siguiente versión para evoluciones autorizadas. La autoridad única del esquema y la retirada de Hibernate DDL requieren decisión aprobada y verificación de una instalación limpia y de actualizaciones representativas.
- Usa pruebas focalizadas para preservar fórmulas, límites, autorizaciones y compatibilidad. Aísla la persistencia de prueba. Si el alcance excluye una ejecución, registra la comprobación estática y la validación pendiente.
- Conserva identificadores GAS, PRE, TUR, NOM, CON, CLI, REP, SEG, TAR y DT. Distingue implementación actual, requisito aprobado, propuesta e hipótesis. Enlaza evidencia al método y registra divergencias en [decisiones](documentacion/tecnica/10_DECISIONES.md).
