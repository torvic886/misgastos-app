# Inventario de pruebas

16 fuentes y 131 anotaciones identificadas en fase 3. La lectura de aserciones en fase 5 aporta evidencia funcional, sin demostrar ejecución ni cobertura. La consolidación no ejecutó pruebas.

| Fuente | Comportamiento revisado |
|---|---|
| [MisGastosApplicationTests.java](../../src/test/java/com/misgastos/MisGastosApplicationTests.java) | Arranque de Spring |
| [CalculadoraReciboTest.java](../../src/test/java/com/misgastos/service/CalculadoraReciboTest.java) | NOM-005–007 · importes, umbral o redondeo |
| [ComprobanteNominaServiceTest.java](../../src/test/java/com/misgastos/service/ComprobanteNominaServiceTest.java) | NOM-009–010 · períodos, folios o PDF |
| [HorasExtraReglaTest.java](../../src/test/java/com/misgastos/service/HorasExtraReglaTest.java) | NOM-001–004 · rango, franja, extra o festivo |
| [HorasPapelReglaTest.java](../../src/test/java/com/misgastos/service/HorasPapelReglaTest.java) | NOM-001–004 · rango, franja, extra o festivo |
| [HorasQuincenaServiceTest.java](../../src/test/java/com/misgastos/service/HorasQuincenaServiceTest.java) | NOM-001–004 · rango, franja, extra o festivo |
| [LecturaServiceUtilidadTest.java](../../src/test/java/com/misgastos/service/LecturaServiceUtilidadTest.java) | CON-004 · utilidad incluida la negativa |
| [NovedadesQuincenaTest.java](../../src/test/java/com/misgastos/service/NovedadesQuincenaTest.java) | NOM-004 · días y solapamiento |
| [ParametroNominaServiceTest.java](../../src/test/java/com/misgastos/service/ParametroNominaServiceTest.java) | NOM-008 · vigencia y validación |
| [ProgramacionServiceEditarDiaTest.java](../../src/test/java/com/misgastos/service/ProgramacionServiceEditarDiaTest.java) | TUR-004, TUR-006 o TUR-008 · edición, intercambio o Excel |
| [ProgramacionServiceIntercambioTest.java](../../src/test/java/com/misgastos/service/ProgramacionServiceIntercambioTest.java) | TUR-004, TUR-006 o TUR-008 · edición, intercambio o Excel |
| [ProgramacionServiceRecaudoTest.java](../../src/test/java/com/misgastos/service/ProgramacionServiceRecaudoTest.java) | TUR-009 · días 1/16 y domingo → lunes, aviso de refuerzo que falta, sin aviso de gente de más, turno sin refuerzo intacto y copia de semana sin arrastrar el refuerzo |
| [CalendarioPdfTest.java](../../src/test/java/com/misgastos/service/diseno/CalendarioPdfTest.java) | PDF del calendario: mes sintético de 5 y de 6 semanas en una hoja carta horizontal, textos completos extraídos del PDF y mes vacío detectado |
| [ProgramacionServiceRotacionTest.java](../../src/test/java/com/misgastos/service/ProgramacionServiceRotacionTest.java) | TUR-003 / DEC-013 · alternancia T1↔T2 con 2, 3 y 4 rotativos (IDs seguidos e intercalados), descansos conservados, medio turno intacto, cambio de mes y de año, retiro total y a mitad de semana, ingreso nuevo por cobertura, antiguo sin fila no se agrega, domingo libre según el historial (quien nunca lo tuvo, quien lleva más tiempo, encargada incluida, sin candidato queda igual) · 17 pruebas sintéticas con Mockito |
| [ProgramacionServiceHorarioTurnoTest.java](../../src/test/java/com/misgastos/service/ProgramacionServiceHorarioTurnoTest.java) | DEC-014 · al cambiar el horario de un turno solo sus celdas del rango toman el horario nuevo; otros turnos y celdas al día no se tocan; un solo registro de auditoría; fechas invertidas se rechazan · 4 pruebas sintéticas |
| [ProgramacionServiceEditarDiaCalendarioTest.java](../../src/test/java/com/misgastos/service/ProgramacionServiceEditarDiaCalendarioTest.java) | DEC-015 · «Editar este día» solo cambia las celdas del día, quitar a alguien borra su celda de ese día, guarda con `guardarSemana` y las mismas encargadas, rechaza celdas de otro día sin guardar · 4 pruebas sintéticas |
| [ProgramacionServiceQuincenaCerradaTest.java](../../src/test/java/com/misgastos/service/ProgramacionServiceQuincenaCerradaTest.java) | DEC-016 · la quincena en curso no avisa (ni su último día); desde el 16 la primera está cerrada; semana que cruza quincenas solo avisa la terminada; fin de febrero; varias quincenas una vez y en orden; sin fechas no avisa · 6 pruebas |
| [ImpactoNominaServiceTest.java](../../src/test/java/com/misgastos/service/ImpactoNominaServiceTest.java) | DEC-017 · el ensayo muestra antes → después y queda marcado para deshacerse; la quincena en curso no ensaya; sin diferencias lo dice y quien aparece cuenta desde 0; si el cálculo falla devuelve el error sin confirmar la transacción; registrar anota origen y valor · 5 pruebas con dobles, sin base |
| [CalendarioExportServiceTest.java](../../src/test/java/com/misgastos/service/CalendarioExportServiceTest.java) | Armado del calendario: etiquetas T1/½, medio turno al final, nombre corto, encargada en negrita, descansos, recaudo, resumen, leyenda y mes vacío sin archivo |
| [ReciboExportacionServiceTest.java](../../src/test/java/com/misgastos/service/ReciboExportacionServiceTest.java) | NOM-009–010 · períodos, folios o PDF |
| [ReciboServiceTest.java](../../src/test/java/com/misgastos/service/ReciboServiceTest.java) | NOM-005–007 · importes, umbral o redondeo |
| [TurnosExportServiceTest.java](../../src/test/java/com/misgastos/service/TurnosExportServiceTest.java) | TUR-004, TUR-006 o TUR-008 · edición, intercambio o Excel |
| [TurnosImportServiceTest.java](../../src/test/java/com/misgastos/service/TurnosImportServiceTest.java) | TUR-004, TUR-006 o TUR-008 · edición, intercambio o Excel |
| [ReciboPdfTest.java](../../src/test/java/com/misgastos/service/diseno/ReciboPdfTest.java) | NOM-009–010 · períodos, folios o PDF |
| [UsuarioServiceSesionesTest.java](../../src/test/java/com/misgastos/service/UsuarioServiceSesionesTest.java) | SEG-002 · revocación al desactivar, cambiar contraseña o eliminar; sin revocación al editar, reactivar o sin permiso |
| [CopiaBaseDatosTest.java](../../src/test/java/com/misgastos/service/CopiaBaseDatosTest.java) | DT-001 · copia con cambios en WAL, destino existente o imposible, base ajena, validación y versión de esquema al restaurar |
| [MisGastosLauncherImportacionTest.java](../../src/test/java/com/misgastos/MisGastosLauncherImportacionTest.java) | DT-001 · aplicar copia válida, rechazar copia dañada, vacía o de un programa más nuevo, última versión incluida, consolidar el `-wal` antes de reemplazar, marca sin confirmar, vuelta a la base anterior y avisos |
| [EsquemaMigracionesTest.java](../../src/test/java/com/misgastos/EsquemaMigracionesTest.java) | DT-002 · plantilla + migraciones frente a tablas y columnas de las entidades (metadatos Hibernate, sin Spring); V18 sobre una base con las columnas ya creadas conserva datos |
| [MisGastosLauncherBloqueoTest.java](../../src/test/java/com/misgastos/MisGastosLauncherBloqueoTest.java) | DT-001 · instancia única: primera toma el bloqueo, segunda ve «ya abierto», reapertura tras cerrar y bloqueo inutilizable |
| [ExcelEstiloTest.java](../../src/test/java/com/misgastos/service/diseno/ExcelEstiloTest.java) | DT-022 · guardado legible, destino inválido y reintento |

## Vacíos prioritarios

- NOM-006/008: ensamblaje RN/HEN, cambio a mitad de período y parámetro semanal sin efecto. NOM-004: ingreso/retiro y novedad que coincide con un turno. NOM-009/010: concurrencia, reimpresión e interrupción entre archivo e historial.
- TUR-001–005/007: vigencia, rotación completa, preferencias, cobertura y guardado integral. TUR-004 ya tiene pruebas de edición diaria.
- CON-001–003/005–007: inicial, cierre/copia, reinicio, anulación, importación parcial y acumulados. GAS/PRE/CLI/REP/SEG: flujos completos y conciliación entre canales.
- Persistencia: instalación limpia, actualizaciones antiguas, huérfanos, rollback, WAL, copia/confirmación/reemplazo y recuperación. Usar bases sintéticas aisladas cuando haya autorización de ejecución.

En futuros cambios, seleccionar pruebas por reglas afectadas. Registrar qué se ejecutó y qué quedó como revisión estática. [Catálogo](06_REGLAS_NEGOCIO.md) · [Deuda](09_DEUDA_TECNICA.md).

## Escenarios incorporados en fases 6A y 6B

Estas pruebas están pendientes. El registro de cada [hallazgo](09_DEUDA_TECNICA.md) contiene su criterio de aceptación y prueba específica. Usar un entorno aislado con datos sintéticos.

| Grupo | Escenario mínimo |
|---|---|
| DT-001–003/007 | Interrumpir la restauración antes de confirmar y durante la sustitución; incluir WAL. Comparar instalación limpia y antigua con FK, huérfanos, historial incompleto y rollback. |
| DT-008/015/016/019 | Revisar redacción de logs y ACL. Probar cuenta inactiva, caducidad y revocación, matriz de permisos UI/servicio, borrado masivo denegado y fallos de login repetidos. |
| DT-017/018 | Excel sintético válido, truncado, ambiguo o fuera de límites; comprobar rechazo antes de escribir, parcialidad explícita y versión POI en el paquete. |
| DT-020/022/023 | Consulta válida seguida de error o filtro inválido; destino bloqueado y reintento; fracciones y coherencia entre vista, Excel y PDF. |
| DT-021/024 | Fallo entre edición de lectura y denominación; copia, auditoría y rollback. Semana igual, cambio de una celda, intercambio e importación. |
| DT-009/010/012/013/014 | Caracterizar formatos y selección, reabrir pantallas, contar consultas y medir latencia/memoria. Conservar el delta anterior al rango y verificar clasificación con catálogos sintéticos. |

## Ejecuciones registradas

| Fecha | Alcance | Comando | Resultado real |
|---|---|---|---|
| 2026-12-08 | TASK-026 · suite completa | `mvnw -o test` | 133 pruebas: 132 correctas, 1 error. `ExcelEstiloTest` 2/2 correctas. El error es previo y ajeno al cambio: `MisGastosApplicationTests.contextLoads` falla porque `RegistroGastoController` se instancia sin el toolkit de JavaFX (`Toolkit not initialized`). Sin prueba automática de fallo para `InformeService` ni `ReporteBilleteroService`, que requieren repositorios. |
| 2026-12-08 | TASK-025 · suite completa | `mvnw -o test` | Compila. 133 pruebas: 132 correctas y el mismo error previo de `contextLoads`. Sin prueba automática de `ConsultaTotalesController` (requiere JavaFX); verificación manual pendiente según [TASK-025](11_PLAN_MEJORAS.md#task-025). |
| 2026-12-08 | TASK-025 · verificación manual en la aplicación (Gastos → Consultas) | Manual, por el propietario | Correcta: exportación normal, bloqueo con fechas invertidas, exportación tras corregir y exportación inmediata tras cambiar un filtro. Error de consulta no reproducible desde la interfaz; cubierto solo por revisión estática. |
| 2026-12-08 | TASK-010 · suite completa | `mvnw -o test` | 139 pruebas: 138 correctas y el mismo error previo de `contextLoads` (`Toolkit not initialized`). `UsuarioServiceSesionesTest` 6/6 correctas. Arranque con sesión recordada de `LoginController` sin prueba automática (requiere JavaFX); verificación manual pendiente. |
| 2026-12-08 | TASK-010 · verificación manual en la aplicación | Manual, por el propietario | Correcta: tras revocar la sesión recordada, la aplicación vuelve a pedir el login en vez de entrar directo. |
| 2026-12-08 | TASK-015 · POI 6.0.0, suite completa | `mvnw test` (con descarga de dependencias) | Compila. 139 pruebas: 138 correctas y el mismo error previo de `contextLoads`. Pruebas de Excel correctas. Pendiente: rechazo de OOXML con entradas duplicadas y regresión manual de importaciones y exportaciones. |
| 2026-12-08 | TASK-015 · verificación manual de Excel con POI 6.0.0 | Manual, por el propietario | Correcta según el propietario. Rechazo de OOXML con entradas duplicadas sin probar. |
| 2026-12-08 | TASK-003 (DEC-009 fase 1) · suite completa | `mvnw -o test` | 145 pruebas: 144 correctas y el mismo error previo de `contextLoads`. `CopiaBaseDatosTest` 6/6 con bases sintéticas en carpeta temporal. Verificación manual pendiente. |
| 2026-12-08 | TASK-004/005 (DEC-009 fase 2) · suite completa | `mvnw -o test` | 149 pruebas: 148 correctas y el mismo error previo de `contextLoads`. `MisGastosLauncherImportacionTest` 4/4 y `CopiaBaseDatosTest` 6/6 con bases sintéticas. Sin prueba de interrupción real durante el reemplazo ni de base en uso; verificación manual pendiente. |
| 2026-12-08 | TASK-004 · versión de la copia a restaurar, suite completa | `mvnw -o test` | 154 pruebas: 153 correctas y el mismo error previo de `contextLoads`. `CopiaBaseDatosTest` 9/9 y `MisGastosLauncherImportacionTest` 6/6. Verificación manual pendiente. |
| 2026-12-08 | TASK-005 (DEC-009 fase 3) · suite completa | `mvnw -o test` | 159 pruebas: 158 correctas y el mismo error previo de `contextLoads`. `MisGastosLauncherImportacionTest` 11/11 y `CopiaBaseDatosTest` 9/9 con bases sintéticas. Sin prueba automática de `MisGastosApplication` (JavaFX) ni de interrupción real; verificación manual pendiente. |
| 2026-12-08 | TASK-005 · instancia única, suite completa | `mvnw -o test` | 163 pruebas: 162 correctas y el mismo error previo de `contextLoads`. `MisGastosLauncherBloqueoTest` 4/4 dentro de un mismo proceso; dos procesos reales y el aviso JavaFX quedan para verificación manual. |
| 2026-12-08 | TASK-007 (DEC-008 pasos 1 y 2) · suite completa | `mvnw -o test` | 165 pruebas: 163 correctas. Fallan `contextLoads` (previo) y `EsquemaMigracionesTest.lasMigracionesCreanTodoLoQueEsperanLasEntidades`, que detecta que la plantilla no pasa V7. Con las dos columnas de `gastos` añadidas de forma temporal en la copia de prueba, la única brecha era `usuarios.avatar`, incluida luego en V18. El caso V18 sobre base existente pasa. |
| 2026-12-08 | TASK-007 · plantilla corregida, suite completa | `mvnw -o test` | 165 pruebas: 164 correctas y el mismo error previo de `contextLoads`. `EsquemaMigracionesTest` 2/2: la instalación limpia llega a V18 y cubre todas las tablas y columnas de las entidades. Sin prueba manual de instalación nueva. |
| 2026-12-08 | DEC-012 refuerzo de recaudo y PDF del calendario · suite completa | `mvnw -o test` | 174 pruebas: 173 correctas y el mismo error previo de `contextLoads`. `ProgramacionServiceRecaudoTest` 6/6, `CalendarioPdfTest` 3/3 y `EsquemaMigracionesTest` 2/2 con V19 (ajustada para no depender de la última versión). Pendiente verificación manual: casilla del turno, marcas «Recaudo», avisos en pantalla y la imagen del PDF. |
| 2026-12-09 | PDF del calendario con estilo del comprobante · suite completa | `mvnw -o test` | 178 pruebas: 177 correctas y el mismo error previo de `contextLoads`. `CalendarioPdfTest` 4/4 y `CalendarioExportServiceTest` 3/3. Se revisaron visualmente las muestras sintéticas `target/calendario-muestra.pdf` (5 semanas) y `target/calendario-muestra-6-semanas.pdf`: una hoja, sin palabras recortadas. Pendiente verificación manual con los datos de prueba del usuario. |
| 2026-12-09 | Auditoría de Turnos y Nómina · pruebas existentes y sonda de rotación | `mvnw -o test -Dtest=Programacion*,Calendario*,Turnos*,Horas*,Novedades*,Recibo*,CalculadoraRecibo*,ParametroNomina*,ComprobanteNomina*` y sonda temporal fuera del repositorio | 141/141 correctas. La sonda (6 escenarios sintéticos de `copiarDeAnterior`) confirma H-01 y H-02 de la [auditoría](15_AUDITORIA_TURNOS.md). Pendiente: convertir la sonda en pruebas del proyecto (H-10). |
| 2026-12-09 | DEC-013 rotación al copiar la semana · suite completa | `mvnw -o test` | 191 pruebas: 190 correctas y el mismo error previo de `contextLoads` (Toolkit not initialized). `ProgramacionServiceRotacionTest` 13/13; Recaudo, Intercambio y EditarDia sin cambios. Pendiente: verificación manual en la aplicación con datos de prueba. |
| 2026-12-09 | DEC-013 domingo libre según el historial · suite completa | `mvnw -o test` | 195 pruebas: 194 correctas y el mismo error previo de `contextLoads`. `ProgramacionServiceRotacionTest` 17/17. Pendiente: verificación manual en la aplicación con datos de prueba. |
| 2026-12-09 | DEC-014 acciones contextuales en la semana · suite completa | `mvnw -o test` | 199 pruebas: 198 correctas y el mismo error previo de `contextLoads`. `ProgramacionServiceHorarioTurnoTest` 4/4. Pendiente: verificación manual de la ventana de la semana y de la ventana del turno (JavaFX sin pruebas automáticas). |
| 2026-12-09 | DEC-015 editar un día desde el calendario · suite completa | `mvnw -o test` | 203 pruebas: 202 correctas y el mismo error previo de `contextLoads`. `ProgramacionServiceEditarDiaCalendarioTest` 4/4. Pendiente: verificación manual de la ventana (JavaFX sin pruebas automáticas). |
| 2026-12-09 | DEC-016 aviso de quincena terminada (por fecha) · suite completa | `mvnw -o test` | 209 pruebas: 208 correctas y el mismo error previo de `contextLoads`. `ProgramacionServiceQuincenaCerradaTest` 6/6. Se descartó una primera versión que usaba la exportación de comprobantes como señal de pago (el propietario aclaró que exportar es informativo). Pendiente: verificación manual del aviso en la aplicación. |
| 2026-12-09 | DEC-017 valor antes y después en quincena terminada · suite completa | `mvnw -o test` | 214 pruebas: 213 correctas y el mismo error previo de `contextLoads`. `ImpactoNominaServiceTest` 5/5. Pendiente: verificación manual en la aplicación de que el ensayo no deja nada guardado en SQLite (las pruebas usan un gestor de transacciones simulado) y de que el valor coincide con el recibo de Nómina. |
