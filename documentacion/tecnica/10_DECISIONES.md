# Registro de decisiones

DEC-009 y DEC-011 están aprobadas. Las demás están **pendientes de aprobación**. La descripción actual es evidencia del código, no una aceptación funcional ni jurídica.

### Empaquetado de Windows · Interfaz WPF

Autorización explícita del propietario del 2026-12-09. .NET 10 LTS se usa en compilación para publicar la interfaz WPF autónoma. JDK 17 y WiX 3.14 generan el MSI y Windows Installer lo ejecuta. La aceptación de distribución depende de las comprobaciones en Windows Sandbox. [Proceso y componentes](16_INSTALADOR_WINDOWS.md).

### DEC-001 · Recargo nocturno y HEN
Actual: RN incluye los minutos HEN al ensamblar el recibo pese al comentario. Decidir si RN se liquida solo sobre minutos ordinarios nocturnos o si el recargo adicional de HEN es deliberado. Aportar casos de cálculo y PDF. NOM-006, DT-004.

### DEC-002 · Jornada semanal
Actual: clave configurable disponible y jornada fija por fecha en el algoritmo. **Extras resueltas en DEC-040** (lo que pase de 7 h por turno, sin tope semanal). Sigue pendiente si la jornada sale del parámetro `JORNADA_SEMANAL_HORAS` en vez de las fechas fijas. NOM-002/008, DT-006.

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

### DEC-117 · Diseño nuevo de Corregir datos y total corregido
**Aprobado por el propietario el 2026-12-31** sobre un mockup («Como el mockup»).
- Se marca con un clic o con la barra espaciadora, sin Ctrl. Lo elegido se ve a la derecha y se conserva al buscar o filtrar.
- Etiquetas «Parecido a», «Espacios de más» y «Solo números», y filtro «Por revisar». Solo sugieren: no corrigen nada.
- Si el elegido se parece a otro más usado, ese otro es el texto que se propone.
- **Error corregido:** el total de un valor salía negativo al pasar de 2.147.483.647, porque el tipo de la columna se tomaba de la primera fila. Solo afectaba lo que se mostraba.
- Sin cambios en la corrección, la confirmación, la auditoría ni los permisos.
- [CorregirDatosController](../../src/main/java/com/misgastos/controller/CorregirDatosController.java) · [TextoSospechoso](../../src/main/java/com/misgastos/util/TextoSospechoso.java) · [CorreccionDatosService](../../src/main/java/com/misgastos/service/CorreccionDatosService.java)

### DEC-116 · Vista previa de Informes a pantalla completa
**Pedido por el propietario el 2026-12-31.** Solo aspecto.
- Botón junto a Hoja y Texto: pasa la misma vista previa a una ventana maximizada. Vuelve con el botón, con Esc o con la X.
- Es el mismo contenido, no una copia: no se vuelve a generar el informe ni cambian filtros o fechas.
- [VistaAmpliada](../../src/main/java/com/misgastos/util/VistaAmpliada.java) · [InformesController](../../src/main/java/com/misgastos/controller/InformesController.java)

### DEC-115 · Orden propio de la lista de Informes
**Aprobado por el propietario el 2026-12-31** sobre un dibujo («A. Ventana»). Complementa DEC-092, cuyo orden queda como el original.
- Botón ⇅ junto a la lista: ventana para arrastrar o mover con flechas, con «Volver al orden original».
- Se guarda en las preferencias de este equipo, no en la base. Un informe nuevo queda al final.
- El primero es el que se abre al entrar y al pulsar Limpiar. Al reordenar, el informe que se está viendo no cambia ni se vuelve a generar.
- [OrdenInformes](../../src/main/java/com/misgastos/util/OrdenInformes.java) · [DialogoOrdenInformes](../../src/main/java/com/misgastos/controller/DialogoOrdenInformes.java)

### DEC-114 · Informe «Liquidación mensual de máquinas» y sus parámetros
**Aprobado por el propietario el 2026-12-31** sobre dos dibujos («hagámosla mientras tanto así… comiénzalo a hacer»). El nombre es provisional: el propietario no lo ha definido.
- Informe aparte, de un solo mes y al final de la lista. Los demás informes quedan igual. Regla REP-016.
- La fórmula se dedujo de la hoja de cálculo del propietario y coincide con sus totales por columna. IVA por las máquinas que se tienen; «Total a pagar» incluye la retención. **Por confirmar** por el propietario con quien hace la hoja: esa retención, y por qué su utilidad total supera en $7.704.218 la suma de las máquinas visibles.
- **Ajuste aprobado el mismo día («A. Repartir»):** cada máquina muestra su IVA, su parte igual de Online y Gastos administrativos, su retención y su «Total a pagar». El total del mes no cambia. Repartir Online y gastos por igual es propuesta nuestra; la hoja del propietario los trae solo en el total.
- Los seis valores cambian por mes en la pestaña nueva «Parámetros» de Máquinas. Los ve quien entra a Máquinas y solo los cambia un administrador; queda en el Registro de cambios.
- V32 siembra los valores de diciembre de 2026. Los de Online y Gastos administrativos se leyeron de una foto y falta confirmarlos. Si a un mes le falta un valor, el informe lo dice y no calcula.
- [LiquidacionMensualService](../../src/main/java/com/misgastos/service/LiquidacionMensualService.java) · [ParametroLiquidacionService](../../src/main/java/com/misgastos/service/ParametroLiquidacionService.java)

### DEC-113 · Informe «Utilidad por meses»
**Aprobado por el propietario el 2026-12-31** sobre tres dibujos («opción A, como el dibujo pero sin dañar la lógica y estructura de lo demás»).
- Informe aparte, al final de la lista para no mover el orden de DEC-092. Casino Victory queda igual.
- Mismas máquinas y misma utilidad de Casino Victory (CON-004), una columna por mes («Ene 2026»), «Total utilidad», «Promedio mes» y fila Total. Regla REP-015.
- El promedio divide solo entre los meses con utilidad registrada; la lectura inicial sola no cuenta el mes. La fila Total usa el mismo criterio, así los meses que no han llegado no la bajan.
- Periodo por Año, Semestre, Trimestre o Mis fechas, hasta 60 meses. Al salir del informe, los demás recuperan sus fechas.
- PDF carta horizontal: con más de 12 meses la tabla sigue en otra parte y el total va en la última. Excel con fórmulas y todas las columnas de Casino.
- `InformeHoja` admite varias columnas en rojo y columnas finales con fondo; los informes anteriores no las usan.
- [UtilidadMensualService](../../src/main/java/com/misgastos/service/UtilidadMensualService.java) · [PeriodoInforme](../../src/main/java/com/misgastos/util/PeriodoInforme.java)

### DEC-112 · Diseño de Novedades en Turnos
**Aprobado por el propietario el 2026-12-31** sobre un mockup («Como el mockup… no toco nómina ni datos»).
- Mismas columnas, botones y orden. Se agregan tarjetas, etiqueta de tipo con su efecto en la nómina, caritas, «en curso hoy», fecha de registro y una pantalla vacía que explica para qué sirve.
- Los textos de efecto solo explican lo vigente: incapacidad y vacaciones se pagan aparte (NOM-011); permiso y falta descuentan (NOM-004); cambio de turno y nota no descuentan.
- Las tarjetas cuentan novedades, no días; una que pasa de mes sale en los dos.
- Eliminar pasa a los tres puntos con la misma confirmación. Desde, Hasta y Días ordenan por valor. Si la carga falla, la tabla queda vacía en lugar de mostrar el mes anterior.
- Sin cambios en `NovedadService`, la ventana de edición, la nómina ni el calendario.
- [GestionTurnosController](../../src/main/java/com/misgastos/controller/GestionTurnosController.java)

### DEC-111 · Diseño de Reparto en Turnos
**Aprobado por el propietario el 2026-12-31** sobre un mockup («Como el mockup… no toco cálculos ni columnas»).
- Mismas columnas y orden. Se agregan tarjetas (quién lleva más tiempo sin domingo libre y rango de domingos y horas), caritas, el valor más alto de cada columna resaltado y una fila con el promedio por persona.
- «Encargada» o «Rotativo» reemplaza la estrella. El promedio es solo informativo e incluye a quien estuvo parte del periodo.
- El naranja de más de 4 semanas sin domingo libre ahora cuenta hasta el domingo en que termina el periodo, como la frase destacada; antes contaba hasta hoy y podían no coincidir.
- Las columnas numéricas y Horas ordenan por valor, no por texto.
- Solo consulta; `RepartoTurnosService` no cambia.
- [RepartoTurnosController](../../src/main/java/com/misgastos/controller/RepartoTurnosController.java)

### DEC-110 · Diseño de Horas cambiadas
**Aprobado por el propietario el 2026-12-31** sobre un mockup («Como el mockup… no toco cálculos ni columnas»).
- Mismas ocho columnas y orden. Se agregan tarjetas de resumen (de más y de menos por separado), flechas de quincena, caritas, la hora distinta en negrita y etiquetas de diferencia.
- La raya se separa en dos casos: «Sin registro» (nadie editó las horas a mano) y «Falta el motivo» (se editaron sin escribirlo). El conteo «Sin motivo» suma los dos, como antes.
- Día y Diferencia ordenan por fecha y por tiempo, no por texto. El motivo largo pasa a otro renglón.
- Sigue siendo solo de consulta. Sin cambios en `HorasCambiadasService`; las caritas se leen de `EmpleadoService.listarTodos`.
- [HorasCambiadasController](../../src/main/java/com/misgastos/controller/HorasCambiadasController.java)

### DEC-109 · Diseño de Recibos y comprobante en verde
**Aprobado por el propietario el 2026-12-31** sobre un mockup y una muestra del PDF («Pantalla y PDF verde… no toco cálculos ni comprobantes»).
- Pantalla: resumen «Devengado − Deducciones = Neto a pagar», carita y días bajo el nombre (en rojo si son menos de 15), neto resaltado, totales debajo de su columna, «Ver recibo», tres puntos y flechas de quincena. La columna «Días» pasa debajo del nombre. Siguen el doble clic, el clic derecho y Exportar. Los títulos ordenan por valor y no por texto.
- El comprobante en PDF usa los verdes de `TemaPdf.VERDE`; mismo texto, casillas, hoja y márgenes. Recibos no tiene Excel.
- Sin cambios en `ReciboService`, `CalculadoraRecibo`, comprobantes, historial ni permisos.
- [RecibosQuincenaController](../../src/main/java/com/misgastos/controller/RecibosQuincenaController.java) · [ReciboPdf](../../src/main/java/com/misgastos/service/diseno/ReciboPdf.java)

### DEC-108 · Diseño de Horas por quincena y PDF de horas en verde
**Aprobado por el propietario el 2026-12-31** sobre un mockup y muestras de los PDF («opción A aprobada, pero recuerda no dañar su lógica y estructura»).
- Pantalla: cada sigla con su significado, carita, turnos y descansos, observaciones en etiquetas, total del equipo debajo de cada columna, «Ver días», tres puntos y flechas para cambiar de quincena. Siguen el doble clic, el clic derecho y las tres opciones de Exportar. Al pulsar un título, las horas ordenan por número y no por texto.
- Los cuatro PDF de horas usan `TemaPdf.VERDE`, como los informes (DEC-094), con las mismas cifras, orden, notas, hoja y márgenes. En el mes completo, «Total del mes» no se parte entre páginas.
- «HDF 175%» y «HFN 210%» pasan a «HDF» y «HFN» en la tabla y en los PDF: eran textos fijos y el recargo real está en Parámetros. La ventana «Horas día por día» conserva esos títulos.
- Sin cambios en `HorasQuincenaService`, recibos, reglas ni permisos.
- [HorasQuincenaController](../../src/main/java/com/misgastos/controller/HorasQuincenaController.java) · [HorasDiaService](../../src/main/java/com/misgastos/service/HorasDiaService.java)

### DEC-107 · Diseño de Parámetros (Nómina), historial y aviso del año nuevo
**Aprobado por el propietario el 2026-12-31** sobre un mockup («opción A, sin dañar su lógica»).
- Lista por tema con filtros Vigentes hoy (al abrir), Futuros, Anteriores y Todos; el filtro por concepto se conserva. Editar a la vista; Eliminar en los tres puntos y el clic derecho, con la misma pregunta.
- Panel con el valor elegido, para qué se usa y su historial. Explica que «Jornada máxima semanal» solo informa (NOM-008).
- «Poner un valor nuevo» abre la ventana de siempre con el concepto elegido y crea una fila nueva; no edita la anterior.
- Aviso si el salario mínimo o el auxilio no tienen valor desde el 1 de enero; desde diciembre revisa el año siguiente. Solo informa.
- El encabezado de Nómina queda compacto, como en Turnos. Sin cambios en servicios, valores guardados, cálculos ni permisos.

### DEC-106 · Diseño de Festivos (Turnos) y aviso de los que faltan
**Aprobado por el propietario el 2026-12-31** sobre un mockup («Programo la lista, el resumen por mes y el aviso; no toco los festivos guardados»).
- Lista con cuadro de fecha, «Fin de semana largo» (lunes o viernes) y cuándo es. Editar a la vista; Eliminar en los tres puntos y el clic derecho, con la misma pregunta.
- «Mes a mes» con los festivos de los doce meses, total y próximo festivo.
- Aviso si al año elegido le faltan festivos de ley (`FestivosColombia`); resalta «Generar festivos del año», que sigue pidiendo confirmación. Si se quita uno a propósito, el aviso lo sigue contando.
- Sin cambios en festivos guardados, turnos, nómina ni permisos.

### DEC-105 · Diseño de Horarios (Turnos) y «Así queda el día»
**Aprobado por el propietario el 2026-12-31** sobre un mockup («Programo la tabla mejorada y el dibujo del día; no toco los horarios»).
- Tabla: etiqueta de color junto al nombre, horas que dura, «al otro día» si pasa de la medianoche, «Mismo horario» en lugar de «—» y personas en día de recaudo si el turno lo tiene marcado.
- Editar a la vista; Editar, Desactivar o Reactivar y Eliminar en los tres puntos y el clic derecho, con las mismas preguntas.
- «Así queda el día»: una barra por turno activo, entre semana, sábado o domingo y festivo. Muestra el horario definido, no quién trabaja. El medio turno dice «viernes y sábados», los días en que `ProgramacionService` lo espera.
- Sin cambios en horarios, cupos, calendario, nómina, Excel ni permisos.

### DEC-104 · Diseño de Empleados (Turnos) y carita
**Aprobado por el propietario el 2026-12-31** sobre un mockup («Programo el mockup y agrego a la base un campo para guardar la carita elegida», «sin dañar su lógica»).
- Carita junto al nombre, elegida al crear o editar: Mujer, Hombre o Iniciales. Todos empiezan con iniciales; no se deduce del nombre. Se guarda en `empleado.avatar` (V31) y solo adorna.
- Etiquetas de Rol y Estado, retirados en gris y filtros Todos, Activos y Retirados. Retirado = tiene fecha de retiro, como antes.
- Tiempo que lleva, o que trabajó hasta su retiro: solo informativo, la nómina no lo usa.
- Editar a la vista; Eliminar en los tres puntos y el clic derecho, con la misma pregunta y el mismo permiso.
- Ingreso y Retiro se ordenan por fecha; antes se comparaban como texto.
- **Corrección autorizada el 2026-12-31:** si al crear un empleado falla otro dato, la ventana avisa que ya quedó creado y pasa a editarlo; el segundo Guardar ya no intenta crearlo otra vez.
- Margen en toda la pantalla Turnos, tomado del relleno de las pestañas para no quitarle alto al calendario.
- Exportar saca a todos los empleados, aunque haya un filtro. Sin cambios en turnos, nómina, recibos, Excel ni permisos.

### DEC-103 · Mejoras de aspecto del Calendario
**Aprobado por el propietario el 2026-12-31** sobre un mockup («las seis mejoras, sin tocar tareas, notas, avisos ni festivos»).
- Punto de color junto a cada casilla. El de Notas es naranja, el color de fábrica; cada nota conserva el suyo.
- Domingos y festivos con número rojo y fondo suave. Los festivos lo pierden si se quita la casilla Festivos.
- Texto del día de 12 px, con una raya de color a la izquierda. Un día lleno puede mostrar antes «+N más».
- «+» en cada día al pasar el ratón: abre la misma ventana del doble clic.
- Tres puntos en las tareas y notas del panel, con el mismo menú y los mismos permisos del clic derecho.
- Próximas: además de la fecha, «en N días» desde el segundo día.
- Sin cambios en servicios, tareas, notas, avisos, festivos ni permisos.

### DEC-102 · Diseño de Gestión de Máquinas
**Aprobado por el propietario el 2026-12-31** sobre un mockup («opción A, recuerda no dañar su lógica, ya que funciona»).
- Activas: Editar, Cambiar fecha de alta, Fuera de servicio y Dar de baja. Bajas: Reactivar y Eliminar (este, solo administradores).
- Se encienden según lo elegido. Cambiar fecha de alta queda siempre activo porque también sirve para todas.
- Casillas y tres puntos en cada fila, con el mismo menú del clic derecho. Al buscar o filtrar se quita lo elegido.
- Etiqueta «Fuera» y resumen con las máquinas que hoy están fuera de servicio, leídas de `FueraServicioService.diasFuera`. Si esa consulta falla, la lista se muestra sin etiquetas.
- Dar de baja, reactivar y eliminar una máquina avisan con un toast, sin Deshacer: la baja se revierte con Reactivar y eliminar borra las lecturas.
- Títulos cortos en la tabla: «Denomin.» y «PREM»; también salen así al copiar con Ctrl + C.
- Sin cambios en servicios, contadores, lecturas, confirmaciones, permisos ni Excel.

### DEC-101 · Diseño de Clientes y Deshacer al editar
**Aprobado por el propietario el 2026-12-31** sobre un mockup, con «Eliminar y editar: Deshacer al eliminar, al editar en la ventana y con doble clic; no al agregar».
- Los cinco botones conservan nombre y lugar. Editar se enciende con un cliente elegido; Eliminar, con uno o más.
- El buscador acepta la cédula con puntos y el nombre sin tildes. Filtros Todos, Con movimientos y Sin movimientos, según las fechas.
- Casillas para elegir varios y tres puntos con el menú del clic derecho. Lo elegido que un filtro oculta se quita de la selección.
- Deshacer devuelve nombre, teléfono, etiqueta y cumpleaños, solo si el cliente sigue como quedó con esa edición.
- Si la edición también corrigió gastos ya registrados, no se ofrece Deshacer: esos nombres podían estar escritos de varias formas.
- Sin cambios en `ClienteService`, conteos, permisos, importación, exportación ni datos.

### DEC-100 · Diseño del inicio de sesión
**Aprobado por el propietario el 2026-12-30** sobre una muestra («2. Aro dibujado. Lo programo con el aro propio, nítido y sin derechos de otra persona»).
- Izquierda: arte y la frase «Todo bajo control». Derecha: formulario. Con menos de 760 px queda solo el formulario.
- `login-aro.png` y `login-fondo.png` se generaron por código para el programa; no son imágenes de terceros.
- El ojo muestra lo que se está escribiendo; se apaga al cerrar sesión. Al entrar se sigue leyendo `txtPassword`.
- Datos faltantes o incorrectos se avisan debajo de la contraseña, sin ventana aparte. El mensaje no dice cuál de los dos falló, como antes.
- La franja de licencia conserva sus textos y condiciones; ahora va con letra normal y alineada con los campos.
- La autenticación, la sesión recordada, los usuarios recientes, la recuperación y la licencia no cambiaron. No hay límite de intentos ni reglas de contraseña (rechazados antes).
- [LoginController](../../src/main/java/com/misgastos/controller/LoginController.java) · [login.fxml](../../src/main/resources/fxml/login.fxml)

### DEC-099 · Diseño de la pantalla Respaldo de datos
**Aprobado por el propietario el 2026-12-30** sobre un dibujo («Lo programo como el dibujo, sin tocar las copias, la licencia ni las lecturas»).
- Arriba, un panel con el estado: copia de hoy hecha, falta la de hoy o importación lista para aplicar, con Cancelar importación. Debajo, última copia, cuántas hay y tamaño de los datos.
- Izquierda: exportar, importar y lecturas de contadores. Derecha: datos y licencia; con menos de 760 px pasa debajo. Se conservan las nueve acciones.
- «Copia de hoy» se decide por la fecha del nombre `misgastos_AAAA-MM-DD_…`, la misma señal que usa `MisGastosLauncher`. Solo indica que hay copia en este equipo.
- Las copias, el cifrado, la importación, las confirmaciones, los permisos, la licencia y las lecturas no cambiaron.
- [RespaldoController](../../src/main/java/com/misgastos/controller/RespaldoController.java) · [respaldo.fxml](../../src/main/resources/fxml/respaldo.fxml)

### DEC-098 · Diseño de la pantalla Registro de cambios
**Aprobado por el propietario el 2026-12-30** sobre un dibujo («A. Tabla y detalle. Tabla sobria como la de hoy, con el detalle completo a la derecha»).
- El detalle va en un panel a la derecha: acción, quién, cuándo (con segundos) y texto completo. Solo las acciones que borran o anulan van en rojo.
- Los filtros se aplican solos. Fechas: Hoy, Últimos 30 días (al entrar, como antes) o Elegir fechas. Quitar filtros sale solo si hay alguno.
- El buscador mira usuario, acción y detalle, sin distinguir tildes ni mayúsculas, en todo lo encontrado; se muestran hasta 1.000 filas, como antes.
- La columna Fecha ordena por fecha y no por texto.
- `AuditoriaService`, lo que se registra, los permisos y los datos no cambiaron. La pantalla sigue siendo de solo lectura.
- [RegistroCambiosController](../../src/main/java/com/misgastos/controller/RegistroCambiosController.java) · [registro-cambios.fxml](../../src/main/resources/fxml/registro-cambios.fxml)

### DEC-097 · Diseño de la pantalla Presupuestos
**Aprobado por el propietario el 2026-12-30** sobre un dibujo («Como el dibujo. Resumen, barras de uso y tope en la misma fila; no toco los cálculos»).
- Resumen: categorías con tope, gastado de lo presupuestado (solo categorías con tope), cerca del tope y pasadas. Usa los límites de PRE-002: 80 % y 100 %.
- Filas: primero las que tienen tope, de la más usada a la menos usada; después las demás. Se agrega Queda = tope − gastado.
- El tope se escribe, cambia o quita en la misma fila (Enter guarda, Esc cancela), con lo gastado el mes pasado como referencia.
- El porcentaje se redondea, pero no dice 80 ni 100 mientras no se llegue a ese límite.
- `PresupuestoService`, los avisos al registrar gastos, los permisos, la auditoría y los datos no cambiaron.
- [PresupuestosController](../../src/main/java/com/misgastos/controller/PresupuestosController.java) · [presupuestos.fxml](../../src/main/resources/fxml/presupuestos.fxml)

### DEC-096 · Diseño de la pantalla Usuarios
**Aprobado por el propietario el 2026-12-30** sobre un mockup («Lo programo como el mockup, sin tocar usuarios, contraseñas, roles ni permisos», «sin dañar su lógica, ni su seguridad»). Conserva la distribución: formulario a la izquierda, lista arriba y permisos abajo.
- El botón morado es el que corresponde: Crear usuario sin nadie elegido, Guardar cambios al editar. Los que no aplican quedan apagados; crear mientras se edita exige pulsar antes Limpiar formulario.
- Con el Administrador general se apagan Eliminar, el rol y el estado, y no salen la plantilla ni los botones de permisos. `UsuarioService` ya impedía esos cambios y sigue siendo quien los valida.
- La contraseña va oculta; el ojo la muestra solo mientras se escribe y se cierra al vaciar el campo, guardar o cambiar de persona. Las contraseñas guardadas nunca se muestran.
- Actualizar relee la lista sin borrar lo que se está escribiendo. Se quitó el cuadro «Información».
- `UsuarioService`, los valores que recibe y los datos no cambiaron.
- [GestionUsuariosController](../../src/main/java/com/misgastos/controller/GestionUsuariosController.java) · [gestion-usuarios.fxml](../../src/main/resources/fxml/gestion-usuarios.fxml)

### DEC-095 · PDF del Informe Mensual de Gestión
**Aprobado por el propietario el 2026-12-30** sobre un dibujo («Como el dibujo. Las cuatro partes en el orden del Excel, cada una en su propia página»). Reemplaza la limitación de DEC-093 y DEC-094 de exportarlo solo a Excel.
- Partes: Contadores, Categoría y producto, Utilidad y Promedio, con las columnas y reglas del Excel (venta - gastos + extraordinarios que suman - los que restan; Inversiones y Coljuegos son los primeros que encuentra).
- PDF y Excel piden los mismos extraordinarios en la misma ventana. En el PDF los valores quedan fijos. El Excel no cambió.
- [InformeGestionService](../../src/main/java/com/misgastos/service/InformeGestionService.java) (`exportarPDF`, `partesPDF`) · [PdfHoja](../../src/main/java/com/misgastos/service/diseno/PdfHoja.java) (`exportarPartes`)

### DEC-094 · PDF y Excel en verde en todos los informes
**Pedido por el propietario el 2026-12-30** («no tomó el color verde. ¿Puedes revisar también en los otros también?», «al pdf también»). Extiende DEC-092 y DEC-093 a los PDF y Excel de los doce informes de la pantalla Informes.
- Solo cambian los colores y el estilo visual: `ExcelEstilo` recibe un `TemaPdf`, y `PdfEstilo` usa el tema también en barras, notas y etiquetas. Datos, fórmulas, columnas, formatos y márgenes son los mismos.
- El Informe Mensual de Gestión se exportaba solo a Excel; su PDF llegó con DEC-095.
- Los demás archivos del programa (Consulta de totales, turnos, horas —hasta DEC-108—, máquinas, BI, billeteros y listas) conservan sus colores.
- [ExcelEstilo](../../src/main/java/com/misgastos/service/diseno/ExcelEstilo.java) · [TemaPdf](../../src/main/java/com/misgastos/service/diseno/TemaPdf.java)

### DEC-093 · Hoja y PDF verde en los informes principales
**Aprobado por el propietario el 2026-12-30** («informe mensual de gestión y los 4 informes…, sin dañar su lógica y estructura porque ellos lo pidieron así»). Extiende DEC-092.
- Gastos por categoría y producto, Consolidado por cliente y Casino tienen vista Hoja y PDF verde, con los mismos textos, columnas, orden, sumas, tamaño de hoja y márgenes.
- El Informe Mensual de Gestión tiene vista Hoja con lo mismo que su texto (en DEC-095 se agregó su PDF). Va de quinto en la lista.
- El PDF y la hoja salen del mismo `InformeHoja`. En pantalla se dibujan hasta 400 filas por tabla y se avisa; PDF, Excel y Texto las traen todas.
- Los otros siete informes siguen en Texto (su PDF pasó a verde en DEC-094).
- [InformeHoja](../../src/main/java/com/misgastos/service/diseno/InformeHoja.java) · [PdfHoja](../../src/main/java/com/misgastos/service/diseno/PdfHoja.java) · [HojaInforme](../../src/main/java/com/misgastos/controller/HojaInforme.java)

### DEC-092 · Informes: hoja, texto y PDF en verde
**Aprobado por el propietario el 2026-12-30** sobre un dibujo («aprobado pero no dañes la lógica y estructura de los informes, en pdf y Excel, cuida sus márgenes a la hora de imprimir»).
- La vista previa del General mensual se ve como **Hoja** (mismo contenido y orden que su PDF) o como **Texto** (la de siempre); se recuerda la última en el equipo. Los otros once informes se ven solo en Texto hasta que el propietario apruebe pasarlos (cuatro ya pasaron en DEC-093).
- El PDF del General mensual usa `TemaPdf.VERDE` y resalta la categoría con más gasto. Conserva título, período, frase, indicadores, columnas, orden, sumas, tamaño de hoja y márgenes. Los demás PDF y los Excel cambiaron de color después, en DEC-093 y DEC-094.
- Corrección: con muchos meses la tabla se salía de la hoja por la derecha; ahora reduce la letra solo lo necesario (`ajustarTablaAlAncho`).
- La vista previa se actualiza sola al cambiar tipo, fechas o filtros; se quitan «Generar Vista Previa», «Actualizar» y el cuadro de información. Los tipos van en el orden que marcó el propietario (General, Gastos por categoría y producto, Consolidado por cliente, Casino, Mensual de Gestión y después los demás como estaban), con una frase que explica el elegido, y los totales de abajo llevan el nombre correcto en cada informe.
- [InformesController](../../src/main/java/com/misgastos/controller/InformesController.java) · [HojaInforme](../../src/main/java/com/misgastos/controller/HojaInforme.java) · [InformeHoja](../../src/main/java/com/misgastos/service/diseno/InformeHoja.java) · [TemaPdf](../../src/main/java/com/misgastos/service/diseno/TemaPdf.java)

### DEC-091 · Pantalla Consulta de totales
**Aprobado por el propietario el 2026-12-30** sobre un dibujo («Como el dibujo»). Es un cambio de diseño: `ConsultaTotalesService`, `ConsultaExcelService` y REP-001 no cambian.
- Total, número de gastos y promedio van en una franja, junto a Exportar Excel.
- El panel de filtros se angosta unos 2 cm (de 330 a 255) a pedido del propietario; ese ancho pasa a las tablas.
- El desglose muestra cinco filas y una barra por fila, en proporción a la que más suma. «Agrupar por» pasa de los filtros a esa tabla, con las mismas opciones.
- **Ver todas** aparece tras un doble clic en el desglose y devuelve la categoría, la subcategoría, el producto y la agrupación que había antes; las fechas, la persona y quién registró se conservan. Si se cambia a mano la clasificación, desaparece.
- En el detalle, Persona va junto a Producto. Si las columnas no caben sale la barra horizontal, y un texto recortado se lee completo con el mouse encima.
- [ConsultaTotalesController](../../src/main/java/com/misgastos/controller/ConsultaTotalesController.java)

### DEC-090 · Columnas de Mis Gastos
**Aprobado por el propietario el 2026-12-30** («solo las columnas sin dañar su lógica»). El formulario, los calendarios, Anterior / Este mes / Siguiente y la casilla del último día del mes anterior se conservan como estaban, por decisión del propietario.
- Orden: Fecha, Hora, Producto, Categoría, Cant, V. Unit, Total, Registrado por y Beneficiario; así el Total se ve sin desplazarse.
- La fecha se muestra dd/MM/yyyy, la hora sin segundos y los valores sin decimales, salvo que tengan centavos. La lista de los filtros escribe la fecha y los valores igual que la tabla.
- Los valores de las celdas, los que se copian y los que compara el filtro no cambian. Al copiar, las columnas salen en el orden nuevo.
- [RegistroGastoController](../../src/main/java/com/misgastos/controller/RegistroGastoController.java)

### DEC-089 · Pantalla de Reportes de Billeteros
**Aprobado por el propietario el 2026-12-30** sobre un dibujo («como el dibujo, sin dañar y cambiar su lógica»). Es un cambio de diseño: `ReporteBilleteroService`, REP-004 y el contenido del Excel y el PDF siguen iguales.
- Un solo filtro **Por mes / Por día**; cada vista conserva sus fechas. El reporte carga al entrar y al cambiar una fecha; se quitan Vista previa y Limpiar.
- Cuatro totales que se leen como una cuenta (Billetero − Premios − Gastos = Utilidad), fila de total al final y menú **Exportar** para la vista elegida.
- Los textos aclaran que Por mes muestra lo de cada mes y Por día acumula. El mes lleva el año. Los valores se ven sin decimales.
- **Pendiente de decisión:** en Por mes, los billeteros se toman entre las fechas elegidas y los gastos, del mes completo. No se corrigió; la pantalla avisa cuando el rango corta un mes.
- [ReportesBilleterosController](../../src/main/java/com/misgastos/controller/ReportesBilleterosController.java)

### DEC-088 · Pantalla de Billeteros
**Aprobado por el propietario el 2026-12-30** sobre un dibujo («Como el dibujo»). Es un cambio de diseño: no cambian la diferencia, el acumulado, el promedio, la importación, los permisos (DEC-075) ni la confirmación al eliminar.
- Totales arriba; filtro por **Mes** o por **Rango**; menú de tres puntos en cada registro (también con clic derecho) y en el encabezado (Importar Excel, Actualizar); etiqueta «En contra» si la diferencia es negativa.
- Nuevo y Editar se abren en un panel inferior que no tapa la tabla. Al guardar sale el aviso que desaparece solo (DEC-077). Si hay datos sin guardar, pregunta antes de abrir otro registro.
- **Actualizar** conserva el mes, el rango y la búsqueda; el botón **Todo** muestra el historial completo. Se quitan Buscar y Limpiar, porque la pantalla busca al cambiar las fechas, y la paginación, que nunca funcionó.
- **Ctrl + N** abre Nuevo mientras la pantalla está a la vista (aprobado el mismo día, en lugar del botón flotante). Si Nuevo ya está abierto, conserva lo escrito.
- Sin botón flotante ni pantalla de carga simulada. Eliminar no tiene Deshacer: el registro se borra de verdad.
- [GestionBilleterosController](../../src/main/java/com/misgastos/controller/GestionBilleterosController.java) · [ModalBilleteroController](../../src/main/java/com/misgastos/controller/ModalBilleteroController.java)

### DEC-087 · Teclado del campo Producto
**Aprobado por el propietario el 2026-12-30.** Con la lista de sugerencias abierta, el espacio y las flechas elegían un producto sin pedirlo, porque la lista recibe las teclas antes que el texto.
- Al escribir, la primera sugerencia sale marcada (el nombre exacto va de primero). El espacio y las flechas no eligen ni cambian lo escrito; solo Enter o un clic eligen y llenan categoría, subcategoría y último valor (GAS-007).
- La última fila, «+ Usar «…» como nuevo», conserva lo escrito como producto nuevo. No sale si el nombre ya existe.
- **Ajuste aprobado el mismo día (opción A, «Primera marcada»):** reemplaza la regla inicial de que Enter sin marcar avanzaba con lo escrito, porque dejaba pasar palabras a medias como «arre».
- Enter antes de que se vea la lista la abre y espera otro Enter; solo elige de una vez si el nombre ya existe o nada se le parece. Tab pasa al campo siguiente con lo escrito.
- Después de un clic la lista ya no se vuelve a abrir. No cambian la búsqueda, el guardado ni los productos nuevos.
- [RegistroGastoController](../../src/main/java/com/misgastos/controller/RegistroGastoController.java)

### DEC-086 · «En qué se gasta» como Pareto
**Aprobado por el propietario el 2026-12-30** sobre un dibujo (Pareto acostado). Amplía DEC-081; no cambian los gastos, los topes ni los colores de DEC-082.
- Cada categoría muestra su valor y lo que se va sumando, de mayor a menor, en porcentaje sin decimales. «Otras» va siempre de última, con 100 %.
- Una línea punteada debajo de la categoría con la que se llega al 80 %, con el porcentaje real («Hasta aquí, el 82 % del gasto»). Se compara el porcentaje redondeado, para que la línea y el número coincidan. No sale si las categorías visibles no llegan al 80 % o si hacen falta todas.
- La frase bajo el título lo resume («4 de 12 categorías suman el 82 % del gasto»).
- La fila de barras de Inicio pasa de 205 a 222 de alto para que quepan seis categorías y la línea.
- [ParetoGastos](../../src/main/java/com/misgastos/controller/ParetoGastos.java) · [InicioController](../../src/main/java/com/misgastos/controller/InicioController.java)

### DEC-085 · Tareas dentro de Calendario y una sola ventana para agregar
**Aprobado por el propietario el 2026-12-28** sobre un dibujo («Todo en Calendario»), porque los menús Tareas y Calendario repetían acciones. Cambia la ubicación definida en DEC-067, DEC-068, DEC-069 y DEC-078; las reglas, permisos, avisos y datos siguen iguales.
- **Un solo menú:** se quita «Tareas». Calendario tiene cuatro vistas: Mes, Semana, Lista (buscar, filtrar, reabrir, exportar e importar) y Se repiten (las tareas fijas) (TAR-035).
- **Avisos:** el número de pendientes pasa al menú Calendario; la ventana al entrar y «Para hoy» de Inicio abren la Lista. El permiso interno `Ventana.TAREAS` se conserva.
- **Una sola ventana, «Agregar al calendario»** (TAR-036): Tarea o Nota, lo básico a la vista y «Más opciones» para hora, prioridad, aviso y detalle. Reemplaza las de nueva tarea, nueva tarea fija y nueva nota. Para editar siguen las fichas de siempre.
- Sin cambios de esquema. [CalendarioController](../../src/main/java/com/misgastos/controller/CalendarioController.java) · [DialogoAgregar](../../src/main/java/com/misgastos/controller/DialogoAgregar.java) · [TareasController](../../src/main/java/com/misgastos/controller/TareasController.java)

### DEC-084 · Pantalla de carga clara con pasos
**Aprobado por el propietario el 2026-12-28** sobre un dibujo («Aprobado»). Reemplaza el diseño con cursor de DEC-023; el orden del arranque (carga, login y después licencia e inicio automático) no cambia.
- Tarjeta blanca con el logo, el nombre, una barra delgada morada, un mensaje corto y el porcentaje. Se quitan el cursor dibujado, el anillo y «CARGANDO».
- Tres pasos en fila, marcados por las etapas reales del arranque: Preparar, Abrir tus datos (`META_DATOS`) e Iniciar sesión (`META_SESION`). En curso, morado; hecho, ✓ verde.
- Al terminar: barra al 100 %, «Listo» y los tres en verde; la ventana se desvanece en unos 0,8 s. Se conserva el cierre de seguridad a los 4 s.

### DEC-083 · «¿Qué máquinas responden?» en lugar de Correlación
**Aprobado por el propietario el 2026-12-28** sobre un dibujo («Como el dibujo»), porque la tabla de correlación no se entendía ni decía qué hacer. Cambia la parte de correlación de DEC-052; alertas, pronósticos y diagnóstico siguen igual.
- **Grupos:** cada máquina con lecturas en el periodo y en el anterior se compara, por utilidad por día, con la máquina del medio (mediana) de cada periodo. «Arriba» es igual o más; «abajo», menos. Quedan Siguen arriba, Bajaron, Subieron y Siguen abajo, siempre con los dos valores. Los puestos de la ruleta cuentan como máquinas (DEC-063).
- **Mínimo:** 10 máquinas comparables; con menos se dice que faltan datos. Las que no tienen lecturas en alguno de los dos periodos se nombran aparte.
- **Conclusión:** según cuántas de las que estaban arriba siguen arriba: 80 % o más «casi siempre las mismas», 60 % o más «en general las mismas», menos «cambiaron bastante».
- **Juegos:** barras con la mediana por juego, el mismo cálculo de antes.
- **Textos:** una explicación en palabras sencillas; dice dónde mirar, no la causa.
- El informe PDF y Excel trae lo mismo en lugar de la correlación. Las funciones de Pearson, Spearman y valor p siguen en `EstadisticaBi`, probadas, pero ninguna pantalla las usa.

### DEC-082 · Colores del Inicio
**Aprobado por el propietario el 2026-12-28** sobre un dibujo («Salmón intenso») y ajustada por él el mismo día: tras probar `#ff5f66` y `#ffa600`, eligió la paleta «Ocean + Turquesa + Coral». Un color por significado en toda la pantalla, definidos en `.pantalla-inicio` de `styles.css`: utilidad azul `#1d4ed8`, gastos coral `#fb7185`, lo que queda turquesa `#06b6d4`, mes anterior también turquesa (el propietario no quiso el gris en «Gasto por semana»), «Otras» gris `#b8c2cf`, y «Falta» y topes superados rojo oscuro `#b91c1c` para no confundirse con el coral. En «En qué se gasta» cada categoría visible lleva un tono distinto de esa misma paleta (azul, turquesa, coral y sus variantes); no cambia por subir o bajar de puesto, pero sí puede cambiar si cambian las categorías visibles. «Gasto por semana»: este mes en coral y el anterior en turquesa. La barra de cada tope toma el color de su porcentaje (verde, naranja desde 80 %, rojo desde 100 %); antes salía siempre morada porque la hoja de estilos no leía el color indicado. Solo presentación.

### DEC-081 · Inicio con barras del mes, gasto por semana y «Para hoy»
**Aprobado por el propietario el 2026-12-28** sobre un dibujo, con la indicación de conservar los topes de presupuesto en la parte superior. Cambia la presentación de DEC-060 y DEC-067; los cálculos de utilidad, gastos y resultado son los mismos.
- **Este mes** (con permiso de negocios): barras de utilidad, gastos y lo que queda; si los gastos superan la utilidad, «Falta» baja en rojo. Reemplaza las tarjetas y su porcentaje «vs. anterior», que comparaba un mes en curso con uno completo.
- **Gasto por semana:** días 1–7, 8–14, 15–21, 22–28 y 29 al final, junto a los mismos días del mes anterior.
- **En qué se gasta:** las cinco categorías con más gasto **del mes** y «Otras». Reemplaza la torta y la pestaña «Categorías», que sumaban todo lo registrado sin límite de fecha.
- **Para hoy:** una franja con tareas, pendientes y alertas, primero lo urgente. Reemplaza «Tareas de hoy», «Pendientes de hoy» y «Alertas».
- **Topes:** el panel «Presupuesto del mes» sigue igual, debajo del encabezado, y la ayuda de cada categoría dice cuánto lleva de su tope.
- **Sin permiso de negocios:** no se ven utilidad ni resultado; en el lugar de «Este mes» quedan los gastos de los últimos 7 días.

### DEC-080 · Código de soporte que solo restablece la contraseña de un usuario
**Pedido por el propietario el 2026-12-28** («que pueda restablecer su propia contraseña»), al ver que un código de DEC-027 daba acceso como Administrador general a quien lo pidiera.
- **Login:** el enlace dice solo «¿Olvidaste tu contraseña?» y pregunta primero la cuenta. Un usuario activo que no sea el Administrador general recibe una solicitud `U-XXXX-XXXX`; el Administrador general, o la palabra «soporte» si no se conoce su nombre, recibe la `S-XXXX-XXXX` de siempre. Un solo botón: el propietario encontró redundante uno aparte.
- **Límite:** la clase va en la firma (`USUARIO|` o `SOPORTE|`) y la cuenta queda fija en la solicitud. Un código `U-` solo pone una contraseña nueva (mínimo 8) a esa cuenta: no entra como general ni cambia la clave de Respaldo. Cierra sus sesiones recordadas y se audita como `SOPORTE_USUARIO`.
- **Generador:** opción «Contraseña de un usuario»; rechaza un código que no corresponde a la opción y pide confirmar los `S-`. En soporte se copia solo el código, sin mensaje; en licencias se conserva el mensaje. El propietario eligió el diseño «A. Lista»: tema oscuro, estados en color, resumen de vencidas, por vencer y al día, y renovar varios.
- **Queda a cargo del proveedor:** confirmar quién pide el código; el programa no puede saber si escribió el usuario de otra persona.
- **Compatibilidad:** los códigos `S-` no cambian. Los `U-` necesitan esta versión y el generador nuevo. Sin cambios de esquema.

### DEC-079 · Ventana de códigos del proveedor y recuperación de la clave de Respaldo
**Aprobado por el propietario el 2026-12-28** sobre un dibujo («Todo en una ventana»).
- **Ventana (`ventana` en [GeneradorLicencias](../herramientas/GeneradorLicencias.java), se abre con `Codigos.bat`):** renovar uno o varios equipos, equipo nuevo y soporte. Propone las fechas fijas de DEC-034 y copia el mensaje para el cliente. Programa aparte: no va dentro de ExpenseFlow.
- **Compatibilidad:** misma llave, mismos códigos y mismos registros; los comandos anteriores siguen. `registro_soporte.csv` recibe el motivo como quinta columna y `clientes.csv` (nuevo) guarda nombre y oculto por equipo.
- **Clave de Respaldo olvidada:** «¿Olvidaste la clave?» (Respaldo y Diagnóstico) pide un código de soporte de DEC-027 y deja crear una clave nueva. Se audita como `SOPORTE_CLAVE_RESPALDO`. Si la autorización falla, la clave no cambia.
- **Corrección:** cerrar la ventana de soporte devolvía un resultado que no era un código ni una cuenta y causaba una falla; ahora no devuelve nada.
- No cambia contraseñas, licencias ni esquema. La contraseña de un respaldo exportado (DEC-028) sigue sin recuperación.

### DEC-078 · Calendario: el mes completo a la vista y los pendientes al lado
**Aprobado por el propietario el 2026-12-28** sobre un dibujo («aprobado pero que se vea completo la tarea pendiente»).
- El mes ajusta la altura de sus semanas para verse entero; si la ventana es pequeña, aparece la barra. Cada día muestra lo que cabe, con las tareas sin hacer primero, y «+N más».
- El panel muestra el día elegido con «Tarea» y «Nota» arriba y, debajo, los pendientes (TAR-033) con su texto completo. Al pulsar uno, el calendario va a su día. Se quitó «Nueva tarea» de la esquina, que hacía lo mismo.
- El panel se puede ocultar y volver a mostrar, a pedido del propietario el 2026-12-28 (TAR-034).
- Con hoy elegido no se repite el grupo «Hoy»: ya está arriba con su detalle.
- No cambia datos, permisos ni esquema. [CalendarioController](../../src/main/java/com/misgastos/controller/CalendarioController.java) · [CeldaDia](../../src/main/java/com/misgastos/controller/CeldaDia.java)

### DEC-077 · Avisos de éxito que desaparecen solos, con Deshacer al eliminar un gasto
**Aprobado por el propietario el 2026-12-28**, sobre una muestra («Como la muestra»).
- Salen abajo a la derecha de la ventana principal, no interrumpen y hay uno a la vez. Duran 4 segundos (8 si el detalle es largo) y esperan mientras el mouse está encima.
- **Gastos:** registrar, editar y eliminar. Al eliminar dura 8 segundos y trae «Deshacer», que usa la restauración de la Papelera, con su permiso y su registro. Se quita al pasar a otra pantalla; el gasto sigue en la Papelera.
- **Papelera:** avisa al restaurar, eliminar definitivamente y vaciar. Restaurar trae «Deshacer», que devuelve el gasto a la Papelera con la fecha de ese momento; por eso restaurar **un solo** gasto ya no pregunta (cambia DEC-049; varios sí preguntan). Eliminar definitivamente y vaciar siguen con confirmación y sin «Deshacer». Clic derecho: Restaurar y Eliminar definitivamente, sobre la fila o las seleccionadas. Aprobado el 2026-12-28 («Clic derecho y Deshacer»).
- **Presupuesto:** si el gasto alcanza el 80 % o supera el tope, el aviso se queda hasta cerrarlo. Antes era una ventana. El cálculo no cambia.
- **Clientes:** avisa al agregar, editar y eliminar. Eliminar sigue con confirmación y trae «Deshacer», que devuelve las fichas como estaban sin pisar una nueva con la misma cédula. Clic derecho en toda la fila: Editar cliente y, para administradores, Eliminar. Barra inferior con los clientes a la vista y sus bonos, parqueaderos y bingos del periodo. Pedido por el propietario el 2026-12-28 («lo que hicimos en la papelera pero con esta pantalla»).
- **Billeteros:** eliminar. **Usuarios:** crear, editar, eliminar, permisos y contraseña.
- Siguen como ventana los errores, advertencias, confirmaciones, importaciones, copias y exportaciones.
- [Toast](../../src/main/java/com/misgastos/util/Toast.java) · [AvisosGasto](../../src/main/java/com/misgastos/util/AvisosGasto.java)

### DEC-076 · Avisos cuando algo falla, con código y sin detalles técnicos
**Aprobado por el propietario el 2026-12-28.** Origen: la Papelera no abría y el programa no decía nada.
- Si una pantalla del menú o de Mis Gastos no abre, sale «No se pudo abrir «X»» con su código (E-XXXXX), el mismo del registro. También avisan la carga de gastos, la categoría de un producto nuevo, las tareas fijas y los totales de Informes y Billeteros, que antes solo se registraban.
- Una falla que ninguna pantalla atrapa en el hilo de la interfaz avisa «Algo falló», como mucho una vez por minuto. Las internas de JavaFX, sin código nuestro, solo se registran. Sale un aviso a la vez.
- Editar o eliminar un gasto, abrir el programa y restaurar una copia ya no muestran el detalle técnico: dan el código, y el detalle queda en `MisGastos\logs`.
- Sin aviso todavía: las fallas en tareas de fondo y los cálculos auxiliares de la ventana de la semana (quedan en Diagnóstico). No hay avisos fuera del programa.
- No cambia reglas ni datos. [AvisoError](../../src/main/java/com/misgastos/util/AvisoError.java) · [CodigoError](../../src/main/java/com/misgastos/diagnostico/CodigoError.java)

### DEC-075 · Permisos por operación, comprobados al guardar
**Aprobado por el propietario el 2026-12-28** (opción «Solo registrar»): borrar y corregir gastos queda para administradores. Resuelve la matriz pendiente de [DT-016](09_DEUDA_TECNICA.md#dt-016).
- **Para cambiar algo se necesita el permiso de su pantalla**, comprobado también en el servicio. **Borrar y corregir en masa** exige además rol de administrador. El Administrador general puede todo.
- **Solo administradores con permiso:** editar, borrar, restaurar y vaciar gastos; borrar e importar clientes y billeteros; anular o borrar lecturas; borrar máquinas y empleados; borrar un rango de turnos; Corregir datos; cambiar parámetros de nómina.
- **Usuario normal con permiso:** registrar gastos, crear y editar clientes y billeteros, registrar y editar lecturas, guardar turnos, editar máquinas, empleados y presupuestos.
- **Al aplicarla:** un usuario normal que cambia el nombre de un cliente no lo cambia en los gastos ya registrados, porque eso es corregir gastos. «Corregir datos» no se le puede marcar. Las lecturas se importan y se borran desde Respaldo, así que piden ese permiso. Lo que la tabla no nombra (importar máquinas, turnos, empleados, horarios y lecturas; eliminar novedades, festivos, horarios y periodos fuera de servicio) sigue pidiendo solo el permiso de la pantalla.
- Una operación dentro de otra ya autorizada no pide otro permiso: «Ya lo hice» registra su gasto y el plano del casino su lectura.
- El usuario se lee de la base en cada operación: desactivarlo o quitarle un permiso rige de inmediato. Sin sesión se niega. Un intento negado no cambia nada y queda en Registro de cambios como «Intento sin permiso».
- [RequierePermiso](../../src/main/java/com/misgastos/service/RequierePermiso.java) declara el permiso en cada método y [PermisosConfig](../../src/main/java/com/misgastos/config/PermisosConfig.java) lo revisa antes de abrir la transacción con [ControlPermisos](../../src/main/java/com/misgastos/service/ControlPermisos.java). Sin migración ni dependencias nuevas.

### DEC-074 · Cambiar varios gastos a la vez en Buscar y Editar
**Aprobado por el propietario el 2026-12-22**, a partir del caso de DEC-073 (34 gastos con la subcategoría equivocada que había que corregir uno por uno). Eligió casillas en la tabla y una ventana donde se marca qué cambiar, sobre los bocetos revisados ese día.
- Cada fila tiene una casilla; la del encabezado marca o desmarca todos los que se ven. Arriba se ve «N seleccionados · $total». Solo cuentan los marcados visibles: lo que oculta el filtro de columna no se cambia. Cada búsqueda nueva desmarca todo.
- «Cambiar seleccionados» abre «Cambiar N gastos» con tres casillas: **categoría y subcategoría** (van juntas; la subcategoría debe ser de esa categoría), **producto** (se escribe o se elige de la lista de productos existentes, filtrada sin importar mayúsculas ni tildes; uno nuevo se avisa) y **fecha**. Lo no marcado queda igual. Muestra lo que tienen hoy («hoy: Bingo (4)» o «varios») y un resumen con el total y los marcados sin cédula.
- **Fecha:** el propietario pidió que exista aunque no piensa usarla por ahora; **cada gasto conserva su hora**.
- Valor, cantidad, cédula, nombre, notas y hora no se cambian en grupo (para eso sigue «Editar»). Hay confirmación final; se valida todo antes y se cambian todos o ninguno ([GastoService.cambiarEnGrupo](../../src/main/java/com/misgastos/service/GastoService.java#L365)). Cada gasto que cambia queda en «Registro de cambios» como «Editar gasto», con el texto «Cambio en grupo (N gastos) del gasto …».
- **Permiso:** lo usa quien hoy puede usar «Editar» en esa pantalla; no se añadió restricción a administradores.
- Sin migración ni cambios de esquema. El filtro por subcategoría ya existía en el encabezado de la columna (FiltroExcel), así que no se añadió otro.

### DEC-073 · «Bingo» cuenta como bono en el consolidado por cliente
**Aprobado por el propietario el 2026-12-22.** El 20/12/2026 se registraron 34 bonos con la subcategoría «Bingo» en lugar de «Bono Bingo», y el informe «Consolidado por cliente» con «Solo bonos» salió vacío: solo contaba subcategorías que contienen «bono». Revisado en una copia de producción, en solo lectura y sin datos de clientes.
- En [ClienteInformeService.generar](../../src/main/java/com/misgastos/service/ClienteInformeService.java#L80), una subcategoría de «Beneficios Clientes» con «bono» **o «bingo»** suma en BONOS (vista previa, PDF y Excel). Parqueo y parqueadero siguen en PARQUEADEROS; sin cédula u otra subcategoría siguen fuera.
- **Solo el informe.** La pantalla Clientes y su Excel ([ClienteMovimientoService](../../src/main/java/com/misgastos/service/ClienteMovimientoService.java#L37)) siguen con su columna «Bingos» aparte (por cantidad); el registro ya pedía la cédula para «Bingo» (GAS-004). Divergencia aceptada: «Bingo» es bono en el informe y bingo en Clientes.
- No cambia ningún dato. En la copia de producción solo cambia el 20/12/2026 (34 gastos, 28 clientes); el «Bingo» del 27/10/2026 no tiene cédula y sigue fuera. Un informe de ese día exportado antes sale distinto al regenerarlo.
- Queda propuesto, sin aprobar: que el informe avise cuántos beneficios dejó fuera y por qué.

### DEC-072 · Notas del día en lugar de días de pago
**Aprobado por el propietario el 2026-12-18.** Le pareció pérdida de tiempo una funcionalidad aparte para el texto de los pagos: lo que quería era escribir cualquier texto en un día. Eligió la opción B: **las notas reemplazan los días de pago**.
- Clic derecho en un día o botón «Agregar nota» en el panel: texto libre (hasta 120 caracteres), si se ve **solo ese día, cada mes o cada año**, y un color (naranja, azul, verde, rosa o gris).
- Cualquier usuario escribe notas y todos las ven; editar o borrar: quien la escribió o un administrador. Las que vienen de los días de pago no tienen autor: solo un administrador las cambia.
- En cada mes, un día que no existe pasa al último; en cada año, el 29 de febrero pasa al 28 si no es bisiesto. Borrar una nota que se repite la quita de todos los meses o años.
- **Conversión (V30):** los días de pago de V28 y V29 se copian como notas con el mismo texto (la «Nomina» del 1 y el 16 queda como dos notas de cada mes); sin nada guardado, quedan «Día de pagos» el 1 y el 16. Las tablas `calendario_pago` y `calendario_pago_fecha` quedan sin uso y sin clases.
- Se quitan «Marcar como día de pago», «Quitar día de pago», «Cambiar el texto de los pagos…» y la casilla «Días de pago» (ahora «Notas»). Los nombres largos del mes ya no se cortan.

Reglas TAR-030 a TAR-032; TAR-020, TAR-026 y TAR-028 quedan reemplazadas. DEC-070 y DEC-071 quedan reemplazadas en lo de los días de pago; siguen vigentes los festivos de Colombia (TAR-027) y el clic derecho (TAR-029).

### DEC-071 · Editar desde el día: clic derecho y pagos de un solo día
**Aprobado por el propietario el 2026-12-18.** Dijo que «Editar pagos» arriba no se entendía y que lo que se edita debe ser del día, también con clic derecho. Eligió la recomendación:
- **Clic derecho en un día:** «Nueva tarea este día» y, para administradores, «Marcar como día de pago…» o «Quitar día de pago» y «Cambiar el texto de los pagos…».
- **Clic derecho en una tarea** (en el mes, la semana o el detalle): «Ya lo hice», «Editar tarea» y «Borrar tarea», según los permisos de Tareas.
- **Panel del día:** botón «Marcar como día de pago» o «Quitar día de pago» para administradores.
- **Al marcar, el programa pregunta:** cada mes ese día (como el 1 y el 16) o solo esa fecha (por ejemplo, una prima). Las fechas sueltas se guardan en `calendario_pago_fecha` (V29). Se pueden quitar todos los días de cada mes.
- Se quitó el botón «Editar pagos» de la barra. En el mes, los nombres largos ocupan hasta dos líneas.

Reglas TAR-028 y TAR-029; TAR-026 sigue para el texto y los días de cada mes.

### DEC-070 · Días de pago editables y festivos de Colombia en el Calendario
**Aprobado por el propietario el 2026-12-18.** Dijo que «Día de pagos» se lee feo y eligió poder **editar el texto y los días**: botón «Editar pagos» en el Calendario, solo para administradores, guardado en la base (tabla `calendario_pago`, V28) para que valga para todos y viaje en el respaldo. Sin cambios sigue «Día de pagos» el 1 y el 16; un día que no existe en el mes pasa al último. Sobre los festivos pidió **solo verlos** (no editarlos desde el Calendario), porque no veía el 25 de diciembre: el Calendario solo mostraba la lista guardada de festivos. Ahora muestra también los festivos de Colombia calculados (`FestivosColombia`) que no estén en la lista, con la aclaración de que no cuentan para la nómina hasta cargarlos en Turnos. Reglas TAR-026 y TAR-027; TAR-020 queda reemplazada por TAR-026.

### DEC-069 · Calendario del negocio (fase 3 de Tareas)
**Aprobado por el propietario el 2026-12-18**, sobre la [propuesta](propuestas/PROPUESTA_CALENDARIO.md). Reglas TAR-019 a TAR-025:
- Ventana «Calendario» de todos los usuarios, con vista de mes y de semana y el detalle del día elegido.
- Muestra tareas, tareas fijas (también sus periodos futuros sin crear, hasta 12 meses), días de pago, festivos y, solo para el Administrador general, la renovación de la licencia.
- **Turnos y nómina no van:** el propietario indicó que ya tienen su propio calendario.
- **Días de pago:** el propietario indicó que los pagos se hacen **el 1 y el 16 de cada mes**; se marcan esos días.
- Desde el detalle: «Ya lo hice» (con el gasto si es un pago) y «Nueva tarea este día», con los mismos permisos de Tareas. Sin migración: solo lee.
- **Divergencia abierta:** TAR-007 corre el aviso al jueves cuando cae viernes porque «el viernes son los pagos» (DEC-067). Con los pagos el 1 y el 16, esa regla queda igual hasta que el propietario decida si cambiarla.

[CalendarioService](../../src/main/java/com/misgastos/service/CalendarioService.java), [CalendarioController](../../src/main/java/com/misgastos/controller/CalendarioController.java), `Ventana.CALENDARIO`.

### DEC-068 · Tareas fijas (fase 2 de Tareas)
**Aprobado por el propietario el 2026-12-18**, sobre la [propuesta](propuestas/PROPUESTA_TAREAS_FIJAS.md). Reglas TAR-011 a TAR-018:
- Una tarea fija se anota una vez (por ejemplo «Pagar arriendo», cada mes, día 5) y el programa crea sola la tarea de cada periodo, que después es una tarea normal con sus avisos.
- Frecuencias, a elección de quien la crea: cada semana, cada quincena (1–15 y 16–fin), cada mes y cada año. Un día que no existe pasa al último del mes.
- Cualquier usuario crea tareas fijas; editar, pausar o borrar: quien la creó o un administrador.
- «Ya lo hice» de una tarea que es un pago pregunta si registrar el gasto. El valor se escribe cada vez (los recibos cambian) y se propone el anterior solo como guía; la categoría se elige en la tarea fija, por ejemplo *Servicios públicos*. Si el gasto falla, la tarea no queda hecha.
- Si el periodo termina sin hacerla, queda vencida. Los cambios valen desde el periodo que aún no se ha creado, sin tocar el historial. Borrar una tarea fija con historial solo la pausa.
- Todo se guarda en la base (V27). Además, «Exportar o importar» pasa las tareas fijas y las pendientes a un archivo `.tareas`; el historial de hechas queda en la base y su respaldo.

[TareaFijaService](../../src/main/java/com/misgastos/service/TareaFijaService.java), [ArchivoTareas](../../src/main/java/com/misgastos/service/ArchivoTareas.java), [DialogoTareaFija](../../src/main/java/com/misgastos/controller/DialogoTareaFija.java), [DialogoHecho](../../src/main/java/com/misgastos/controller/DialogoHecho.java), pestaña «Fijas» de [TareasController](../../src/main/java/com/misgastos/controller/TareasController.java).

### DEC-067 · Tareas con avisos (fase 1)
**Aprobado por el propietario el 2026-12-18**, sobre la [propuesta](propuestas/PROPUESTA_TAREAS_FASE1.md). Módulo nuevo Tareas (reglas TAR-001 a TAR-009):
- Todos los usuarios usan Tareas y ven las tareas de todos. Es una ventana de todos: no lleva casilla en los permisos y se suma también a los usuarios con permisos guardados de antes.
- Cualquiera crea tareas y las asigna. Por defecto quedan a nombre de quien las crea. Las tareas se ligan a la persona responsable, no a máquinas.
- Editar o borrar: solo quien la creó o un administrador. Marcar como hecha o reabrir: además el responsable.
- Una tarea hecha no se borra.
- El aviso llega 3 días antes por defecto (0, 1, 3 o 7). Si cae viernes (día de pagos), sábado o domingo, se corre al jueves anterior.
- Avisos: número en el menú (rojo con vencidas, naranja con las que están en aviso), tarjeta «Tareas de hoy» en Inicio y ventana al iniciar sesión con «Recordarme en 1 hora». Incluyen las tareas propias, las de prioridad Alta de los demás y, para el Administrador general, las vencidas de todos.
- **Ajuste del 2026-12-18 (TAR-010):** el círculo del menú muestra siempre cuántas tareas pendientes tiene el usuario, no solo las que avisan: rojo si alguna está vencida, naranja si alguna está en aviso, azul si todas son para más adelante. Lo eligió el propietario entre esta opción y dejarlo solo con avisos pero más grande.
- Queda para fases siguientes: el aviso de Windows y las tareas automáticas. Las repetidas se hicieron en [DEC-068](#dec-068--tareas-fijas-fase-2-de-tareas) y el calendario en [DEC-069](#dec-069--calendario-del-negocio-fase-3-de-tareas).

Tabla nueva `tarea` (V26). [TareaService](../../src/main/java/com/misgastos/service/TareaService.java), [TareasController](../../src/main/java/com/misgastos/controller/TareasController.java), [DialogoTarea](../../src/main/java/com/misgastos/controller/DialogoTarea.java), [AvisoTareas](../../src/main/java/com/misgastos/controller/AvisoTareas.java).

### DEC-066 · Puestos de la ruleta dibujados alrededor de la rueda
**Aprobado por el propietario el 2026-12-18.** Cambia la parte de plano de DEC-063 («dentro de la ruleta», sin dibujarlos). Pidió que cada puesto se vea en el mapa con su número, que se pueda acomodar y que muestre su color, y precisó que **solo se muevan en la ruleta**. Así queda: cada puesto se dibuja sobre el borde de la rueda (tamaño 34 × 24, tangente, el número nunca de cabeza); al arrastrarlo se desliza solo alrededor de ella; si la ruleta se mueve o cambia de radio, sus puestos la siguen. Los que no tienen lugar guardado aparecen repartidos desde arriba en orden de código y se guardan al guardar el plano; las Propiedades de la ruleta traen «Repartir puestos alrededor». No están en «Sin ubicar», no se quitan ni se giran a mano, no se mueven en la simulación, no ocupan capacidad de la zona y nunca piden traslado: su zona es la de la rueda, y en el mapa de calor siguen contando donde está la ruleta. En modo análisis y en el PDF cada puesto toma su color. Al guardar se rechaza un puesto lejos de la rueda. Exportar e importar llevan sus lugares. [PlanoService](../../src/main/java/com/misgastos/service/PlanoService.java) (`ruleta`, `lugarEnRuleta`, `anguloEnRuleta`, `anguloInicial`, `puestosAlrededor`), `BiPlanoController.nodoPuesto`, `acomodarPuestos`, `repartirPuestos`.

### DEC-065 · Colores del mapa de calor escogidos por el usuario
**Aprobado por el propietario el 2026-12-18.** Pidió escoger él mismo los colores de baja, media y alta en una paleta. En el plano, modo análisis, el botón «Colores» de la leyenda abre una ventana con tres selectores (Baja, Media (mediana), Alta), vista previa de la mezcla y los botones Guardar, Restablecer (vuelve a la paleta de DEC-064 sin cerrar) y Cancelar. Lo puede usar cualquiera con acceso al plano, porque solo cambia cómo se ve. **Se guardan en este equipo** (registro de Windows del usuario, como los usuarios recordados del login), no en la base: sin migración y se conservan al actualizar el programa; en otro equipo hay que escogerlos de nuevo (se le ofreció guardarlos en la base con V26 y prefirió el equipo). Valen para el plano, su leyenda y el plano del informe PDF. Un valor guardado dañado vuelve a la paleta predeterminada. [PaletaMapaCalor](../../src/main/java/com/misgastos/service/PaletaMapaCalor.java), `BiPlanoController.escogerColores`.

### DEC-064 · Colores del mapa de calor: rojo, amarillo en la mediana y verde
**Aprobado por el propietario el 2026-12-17.** Pidió que lo bajo sea rojo, lo medio amarillo y lo alto verde. Se le mostraron dos opciones (rojo-amarillo-verde y rojo-amarillo-azul, esta apta para daltonismo rojo-verde) y eligió la A con un verde «bonito» y un amarillo distinto del casi blanco. **Colores finales, dados por el propietario el 2026-12-18:** baja `#9333EA` (morado), media `#3B82F6` (azul) y alta `#10B981` (verde esmeralda), mezclados poco a poco entre ellos. Reemplazan, el mismo día, los de rojo `#FF3333` → `#FFC000` → `#33FF33`, y antes la primera propuesta `#DC3545` → `#F4C542` → `#16A05D`. Con esta paleta ya no hay rojo ni verde enfrentados, así que vuelve a distinguirse con daltonismo rojo-verde y no se confunde con el rojo de pérdida. Eligió también que **el amarillo marque la mediana** de la utilidad por día de las máquinas (no la mitad entre el mínimo y el máximo): rojo = rinde menos que una máquina típica, verde = más. Reemplaza la paleta térmica de DEC-055, que se había escogido distinta del rojo y verde de ganancia y pérdida; quedó dicho al propietario que el rojo y el verde se confunden con daltonismo rojo-verde. El gris sigue siendo «sin datos». Aplica al plano en modo análisis, su leyenda y el plano del informe PDF. [MapaCalorService](../../src/main/java/com/misgastos/service/MapaCalorService.java) (`COLORES`, `escala`, `posicion`, `color`, `textoOscuro`).

### DEC-063 · Puestos de la ruleta como máquinas independientes en inteligencia de negocios
**Aprobado por el propietario el 2026-12-17** («quiero que se aplique en todo lo que tiene que ver con inteligencia de negocios como si fueran máquinas independientes»). Reemplaza la decisión A de DEC-051 (la ruleta como un solo equipo, fuera del ranking). Eligió las opciones recomendadas: (1) **gastos: una parte por puesto**, como cualquier tragamonedas (la ruleta en conjunto carga tantas partes como puestos); (2) **plano: los puestos siguen dentro de la ruleta**, que sigue siendo un elemento fijo; no se arrastran uno por uno y su utilidad cuenta en la zona donde está dibujada la ruleta; (3) **se conserva «Ruleta (total)» como resumen** (suma de sus puestos), sin volver a sumarla en los totales. Criterios de implementación, no del propietario: la zona de la ruleta es la del plano mostrado para el periodo (no hay historia de dónde estuvo); la capacidad de las zonas sigue contando solo las máquinas ubicadas a mano. En el plano de referencia la ruleta no está dentro de ninguna zona, así que sus puestos quedan en «Fuera de las zonas» hasta que se dibuje una zona que la contenga. Regla [REP-014](06_REGLAS_NEGOCIO.md); tarea [TASK-048](11_PLAN_MEJORAS.md#task-048).

### DEC-062 · Importar guarda de una vez y aviso al salir con cambios sin guardar
**Aprobado por el propietario el 2026-12-17** («haz las dos»), después de importar un plano, cambiar de opción del menú y encontrarlo sin importar (quedaba como cambio sin guardar y se perdía sin aviso). (1) **Importar** muestra lo que trae el archivo y pregunta «¿Guardar el plano importado?»; con «Guardar» lo pone en el editor y lo guarda en ese momento con las validaciones y traslados de siempre; con «Cancelar» no cambia nada; si al guardar falta algo, el plano importado queda en pantalla sin guardar, con el motivo. Cambia lo dicho en DEC-061 («nada queda en la base hasta "Guardar plano"»). (2) **Al salir del plano** con cambios sin guardar, por el menú o «Cerrar sesión», pregunta Guardar, Descartar cambios o Cancelar; Cancelar deja la pantalla y el menú como estaban. Cerrar la ventana con la X no está cubierto. Mecanismo general (`SalidaConCambios`) que por ahora solo usa el plano. Regla [REP-013](06_REGLAS_NEGOCIO.md); tarea [TASK-047](11_PLAN_MEJORAS.md#task-047).

### DEC-061 · Exportar e importar el plano del casino
**Aprobado por el propietario el 2026-12-17.** Pidió un solo botón «Exportar o importar» en «Plano del casino», para poder sacar el plano y volver a cargarlo cuando actualice el programa. El archivo (`.plano`, texto UTF-8) lleva el contorno y los elementos fijos, las zonas con forma, color y capacidad, y la ubicación de cada máquina por su **código**, para que sirva en otra base. Importar lo hace solo el Administrador general (cambia la estructura); carga el archivo en el editor como cambio sin guardar y nada queda en la base hasta «Guardar plano», que valida como siempre (REP-007) y pide los traslados que correspondan. Las máquinas del archivo que no están activas aquí (o son de la ruleta) se informan y no se ponen; las ubicadas que el archivo no trae vuelven a «Sin ubicar». Exportar e importar piden guardar o descartar antes y no se usan en el plano de un día pasado ni en los modos análisis o simulación. No se exporta la historia (versiones anteriores, traslados): solo el plano de hoy. Regla [REP-013](06_REGLAS_NEGOCIO.md); tarea [TASK-047](11_PLAN_MEJORAS.md#task-047).

### DEC-060 · Inicio con el negocio de un vistazo y pendientes de hoy
**Aprobado por el propietario el 2026-12-16** («A y B juntas», conservando los gráficos de abajo). Con el permiso de negocios, la fila de arriba muestra utilidad de las máquinas, gastos del mes (con hoy, semana y año en letra pequeña), resultado y alertas; «Pendientes de hoy» reemplaza «Gastos últimos 7 días»; la tendencia mensual suma una línea punteada con la utilidad y las listas suman «Top máquinas». Sin el permiso, Inicio queda como antes. No se mostraron respaldo ni licencia en pendientes: la copia diaria es automática y la licencia ya avisa en el encabezado. Regla [REP-012](06_REGLAS_NEGOCIO.md); tarea [TASK-046](11_PLAN_MEJORAS.md#task-046).

### DEC-059 · `initialize()` de los controladores solo con llamadas
**Aprobado por el propietario el 2026-12-16.** En los controladores JavaFX, `initialize()` contiene solo llamadas a métodos (y, si hace falta, la línea de registro); el código va en métodos privados con nombre que dicen qué hacen (`configurarPeriodo`, `escucharCambiosDePeriodo`, `configurarListaZonas`…). Se aplica a todo controlador nuevo y a los que se mejoren. Primera aplicación: BiTableroController, BiAnalisisController, BiPlanoController, ModalExportarHorasDiaController y ModalExportarRecibosController, sin cambiar el orden ni el comportamiento; los otros 40 ya cumplían. Ver [02_ARQUITECTURA](02_ARQUITECTURA.md) y [08](08_PRUEBAS.md).

### DEC-058 · Inteligencia de negocios, fase 6 (ficha, gastos por máquina y fuera de servicio)
**Aprobado por el propietario el 2026-12-16.** Eligió seguir con la fase 6 y: (1) **ficha de la máquina** con marca, modelo y fabricante, y fecha y valor de compra (no eligió dueño propia/arrendada); (2) **gastos de una máquina en el mismo registro de gastos**, con una casilla opcional «Máquina»: ese gasto va entero a esa máquina y el resto se sigue repartiendo; el total de gastos del casino no cambia; (3) **fuera de servicio: registrar y descontar**: desde, hasta (vacío = sigue) y motivo; esos días no cuentan como activos en el reparto y no disparan la alerta «sin lecturas»; el tablero muestra los días en servicio; (4) **los datos se llenan en Gestión de Máquinas** (ficha en «Editar máquina», periodos con el botón «Fuera de servicio»), con los permisos que ya tiene esa pantalla. Migración [V25](05_MIGRACIONES.md); el enlace gasto–máquina va en una tabla aparte para no tocar `gastos`. Cambia la regla de reparto de REP-005 (antes todo se repartía por día activo). Regla [REP-011](06_REGLAS_NEGOCIO.md); tarea [TASK-045](11_PLAN_MEJORAS.md#task-045). **Ampliación del mismo día:** el propietario eligió que «Exportar Excel» e «Importar Excel» de Gestión de Máquinas lleven la ficha, para llenarla de una vez; en las máquinas que ya existen la importación solo actualiza la ficha y una celda vacía conserva lo que ya tienen.

### DEC-057 · Informe de negocios en PDF y Excel
**Aprobado por el propietario el 2026-12-16.** Pidió seguir con el PDF y Excel de BI y eligió: (1) **un informe completo**: botón «Exportar» (PDF o Excel) en Tablero, Análisis y Plano (en modo análisis), que siempre arma el mismo «Informe de negocios» del mes o quincena elegido; (2) **todas las secciones**: resumen y máquinas (con la ruleta), comparativo y tendencia, plano coloreado y zonas con el efecto de los traslados, alertas, recomendaciones con su decisión, correlación y pronóstico; (3) **Excel con una hoja por sección**, cifras reales y totales con fórmula; el plano va como tabla de zonas, sin dibujo. Sin cambios de base ni de cifras: usa los mismos cálculos de las pantallas (REP-005 a REP-009). Como la pestaña Diagnóstico, exportar evalúa las reglas y guarda una vez las recomendaciones nuevas del periodo. Regla [REP-010](06_REGLAS_NEGOCIO.md); tarea [TASK-044](11_PLAN_MEJORAS.md#task-044).

### DEC-056 · Inteligencia de negocios, fase 5 (simulación y diagnóstico con seguimiento)
**Aprobado por el propietario el 2026-12-16.** Eligió: (1) **migración V24** con dos tablas nuevas y vacías, `bi_seguimiento` y `escenario`; (2) **estimación de la simulación**: utilidad por día de la máquina en el periodo base × (zona nueva / zona vieja por día-máquina), con el ajuste limitado a ±50 %; (3) **reglas del diagnóstico**: máquina baja sostenida (20 % más bajo 3 quincenas seguidas), zona baja sostenida (bajo la mediana de zonas 3 quincenas seguidas) y zona sobre su capacidad. **No eligió** «traslado que empeoró», que queda fuera; (4) **informe gerencial y pruebas espaciales (Moran, Gi\*, diferencias en diferencias) después**, con los informes de BI y cuando haya historia. Criterios de implementación, no del propietario: mínimos de 10 máquinas y 3 zonas con datos por quincena; la quincena evaluada es la elegida o, si no ha terminado, la última terminada; una recomendación por regla, equipo o zona y quincena; la simulación se hace en «Plano del casino» con un «Modo simulación» y el diagnóstico en una pestaña nueva de «Análisis». Nada simulado cambia el plano oficial. Regla [REP-009](06_REGLAS_NEGOCIO.md). [DiagnosticoBiService](../../src/main/java/com/misgastos/service/DiagnosticoBiService.java) · [SimulacionBiService](../../src/main/java/com/misgastos/service/SimulacionBiService.java) · [V24](../../src/main/resources/db/migraciones/V24.sql).

### DEC-055 · Inteligencia de negocios, fase 4 (mapa de calor, zonas y efecto de traslados)
**Aprobado por el propietario el 2026-12-16.** Eligió: (1) **modo Análisis en el plano**: un interruptor en «Plano del casino» con periodo mes o quincena (como el Tablero); el plano se colorea y no se edita; al lado la tabla de zonas; (2) **color por utilidad por día** (máquina: utilidad entre días leídos; zona: suma de su utilidad entre días-máquina), paleta térmica azul oscuro → amarillo y gris sin datos; (3) **efecto de un traslado con los mismos días a cada lado**, hasta 30, con «pocos datos» si hay menos de 7 días leídos después, y el cambio del casino en esos mismos días como referencia; (4) **PDF después**, con los informes de BI; (5) **antes del plano se supone la primera ubicación**, marcada como estimado (borde punteado y «≈»). La utilidad de cada tramo entre lecturas va a la zona donde estaba la máquina; un traslado sin lectura deja su tramo «sin ubicación asignada» (DEC-053); la suma de zonas, fuera de zonas, sin ubicación y ruleta es igual al Informe Casino. Asociación, no causa. Regla [REP-008](06_REGLAS_NEGOCIO.md). [MapaCalorService](../../src/main/java/com/misgastos/service/MapaCalorService.java) · [BiPlanoController](../../src/main/java/com/misgastos/controller/BiPlanoController.java).

### DEC-054 · Plano del casino, fase 3b (traslados e historia por fecha)
**Aprobado por el propietario el 2026-12-16.** Eligió: (1) **pedir motivo y fecha** cuando una máquina ya ubicada cambia de zona; moverla dentro de su zona solo ajusta la posición, sin registro; (2) **ofrecer la lectura** al trasladar: si escribe IN, OUT y PREM se guarda como lectura intermedia (no cambia el periodo, CON-002) y queda ligada; si no, se liga la lectura que la máquina ya tenga ese día, y si no hay, el tramo queda «sin ubicación asignada» (DEC-053); (3) **historia por fecha**: si cambian la estructura o las zonas en un día posterior al del plano, se crea una versión nueva desde hoy y la anterior se cierra ayer; se puede ver cómo estaba el casino cualquier día pasado, solo para consultar; sin borradores ni simulaciones (la simulación es de la fase 5); (4) **dividir y unir zonas, después**. Criterios de implementación: mover una máquina el mismo día en que se ubicó es corrección y no pide traslado; una máquina que sale del plano deja su ubicación cerrada en la historia; el traslado se audita («MAQUINA_TRASLADADA»). Sin migración: usa las tablas de V23. [PlanoService.guardar](../../src/main/java/com/misgastos/service/PlanoService.java) · [cargarEn](../../src/main/java/com/misgastos/service/PlanoService.java) · [historial](../../src/main/java/com/misgastos/service/PlanoService.java) · [DialogoTraslados](../../src/main/java/com/misgastos/controller/DialogoTraslados.java).

### DEC-053 · Plano del casino, fase 3a (V23, zonas y ubicación de máquinas)
**Aprobado por el propietario el 2026-12-16.** Pidió seguir con la fase 3 y eligió: (1) **aprobar la migración V23**, seis tablas nuevas y vacías (versiones del plano, elementos fijos, zonas, formas de zona por versión, ubicación de cada máquina y registro de traslados) sin tocar tablas ni datos existentes; (2) **traslado sin lectura: a ninguna ubicación**, el tramo queda «sin ubicación asignada» y al trasladar se ofrece tomar la lectura (se implementa en la 3b); (3) **permisos: mover con BI, estructura con el general**: quien tenga «Inteligencia de negocios» ve el plano, dibuja zonas y ubica máquinas; paredes, baños, caja, columnas, entrada y ruleta (modo estructural) solo el Administrador general, comprobado también en el servicio; (4) **entrega en dos partes**: 3a con el plano, los elementos fijos, las zonas A–F, el editor de zonas (mover, vértices, duplicar, zoom, cuadrícula, deshacer) y la ubicación de las máquinas reales; 3b con traslados, versiones e historia por fecha. Al revisarlo el mismo día, el propietario marcó sobre su imagen lo que faltaba: una segunda columna (junto a la zona E) y un área «no tocar» entre la oficina y la zona A, encima de la caja. Se agregaron al plano inicial; en el área restringida no se pueden poner máquinas y solo el Administrador general la cambia. La zona A y la zona E se movieron para quedar como en su imagen. En una segunda revisión, ya con el plano creado en su app, marcó la entrada real, una segunda área «no tocar» en la esquina inferior derecha y una ruleta más grande: el plano inicial se actualizó así y, como su plano ya existía, el modo estructural ganó «Agregar elemento», «Eliminar elemento» y el radio de la ruleta en Propiedades, para que él lo ajuste sin tocar su base. Después pidió que la pestaña abra con su plano corregido: el plano de referencia se igualó a su imagen (caja, baño y cocina más cortos, zona F hasta arriba, zona D hasta el borde inferior, entrada, áreas «NO TOCAR» y ruleta de radio 75) y el modo estructural tiene «Usar plano de referencia», que lo aplica a un plano ya creado conservando las máquinas (las que queden en un área restringida vuelven a «Sin ubicar»); se guarda con «Guardar plano» y se puede deshacer. Por último dio una imagen de ejemplo del contorno: el casino termina en la pared de la entrada y la esquina inferior derecha queda fuera, por lo que esa área «no tocar» se retiró (no es del casino) y la zona C volvió a la forma de L dentro del contorno; la ruleta se dibuja como rueda (solo dibujo). Como el propietario no quiere usar un botón para ver el plano corregido, al abrir la pestaña el plano se crea solo con la referencia y, si el plano guardado aún no tiene máquinas ubicadas ni la marca de la referencia vigente (en la nota de la versión), se actualiza una vez a la referencia y se audita «PLANO_ACTUALIZADO»; con máquinas ubicadas no se toca. Se agregaron «Maximizar plano» (oculta el menú y el encabezado de la app) y zoom con la rueda del mouse. En la implementación, el plano inicial se crea con un botón y sin máquinas ubicadas, para no inventar dónde está cada una: se arrastran desde «Sin ubicar» (criterio de implementación, no decisión del propietario). Ningún cálculo de utilidad cambia. Regla [REP-007](06_REGLAS_NEGOCIO.md). [PlanoService](../../src/main/java/com/misgastos/service/PlanoService.java) · [GeometriaPlano](../../src/main/java/com/misgastos/service/GeometriaPlano.java) · [BiPlanoController](../../src/main/java/com/misgastos/controller/BiPlanoController.java) · [V23](../../src/main/resources/db/migraciones/V23.sql).

### DEC-052 · Inteligencia de negocios, fase 2 (alertas, correlación y pronósticos)
**Aprobado por el propietario el 2026-12-16.** Pidió seguir con la fase 2 y eligió: (1) **estadística propia (A)**, sin `commons-math3`, después de ver que la librería sumaba unos 2 MB (cerca del 2 % del programa) y que no recibe arreglos desde 2016; mínimos de 10 máquinas para calcular y aviso de muestra pequeña por debajo de 30; (2) **entrada «Análisis»** en el grupo INTELIGENCIA DE NEGOCIOS con pestañas Alertas · Correlación · Pronósticos y el mismo permiso del tablero; (3) **alerta de caída fuera de lo normal**: mediana menos 3 desviaciones robustas de sus últimas quincenas, con 6 quincenas previas, más las alertas de sin lecturas y dos quincenas seguidas en negativo; (4) **pronóstico con el método que mejor acierte** entre promedio de 6 quincenas y tendencia en línea recta, probado en las últimas 4 quincenas, con rango según esos errores, para el casino y cada equipo con 12 quincenas o más. Correlación no es causalidad y las alertas no dan causas: la pantalla lo dice. El seguimiento de las decisiones del administrador queda para la fase de diagnóstico (necesita tabla nueva). Regla [REP-006](06_REGLAS_NEGOCIO.md). [AnalisisBiService](../../src/main/java/com/misgastos/service/AnalisisBiService.java) · [EstadisticaBi](../../src/main/java/com/misgastos/service/EstadisticaBi.java) · [BiAnalisisController](../../src/main/java/com/misgastos/controller/BiAnalisisController.java).

### DEC-051 · Inteligencia de negocios, fase 1 (tableros sin cambiar la base)
**Aprobado por el propietario el 2026-12-16.** Sus palabras: «ruleta A, inventario con las 36 reales, costos C y comparación entre máquinas en el mismo periodo». En la misma fecha eligió: grupo propio en el menú, permiso solo para quien él marque y reparto en partes iguales por día. (1) **Ruleta A:** los 8 puestos 9052–9059 son una sola línea «Ruleta», con su ficha por puesto, fuera del ranking de tragamonedas; se configuran en `misgastos.bi.ruleta.codigos` sin tocar la base. (2) **Inventario:** las 36 máquinas activas reales (28 tragamonedas y 8 puestos de ruleta); no se inventa ninguna. (3) **Costos C:** gastos del periodo repartidos como estimado, siempre marcado, en partes iguales por día activo; la ruleta cuenta como un equipo. Cuando un gasto traiga máquina (cambio de base aparte) se asignará directo. (4) **Comparación:** máquinas en el mismo periodo (mes o quincena) por utilidad por día de operación; tendencia de una máquina desde 6 quincenas con lecturas (unos 3 meses), antes «pocos datos para tendencia». (5) **Menú:** grupo «INTELIGENCIA DE NEGOCIOS» con «Tablero de negocios» y pestañas Ejecutivo · Máquinas · Comparativo · Tendencias. (6) **Permiso:** `BI_TABLERO`, desmarcado para todos salvo el Administrador general. Siguen pendientes: estadística propia o `commons-math3`, regla de traslados, umbrales de alertas y la migración V23 del plano. Regla [REP-005](06_REGLAS_NEGOCIO.md). [TableroBiService](../../src/main/java/com/misgastos/service/TableroBiService.java) · [BiTableroController](../../src/main/java/com/misgastos/controller/BiTableroController.java) · [Ventana](../../src/main/java/com/misgastos/model/Ventana.java).

### DEC-050 · Barra de título de Windows con el color de la app y título por pantalla
**Aprobado por el propietario el 2026-12-15** (opciones A + D de cuatro: A pintar la barra de Windows, B barra propia sin la de Windows, C pantalla completa, D solo el texto). La barra de título sigue siendo la de Windows, pero se le pide el color del encabezado (#111827, texto #e2e8f0) con `DwmSetWindowAttribute` mediante JNA (dependencia nueva `jna-platform` 5.17.0). Se aplica a todas las ventanas al mostrarse (login, programa, avisos y modales). Windows 11 toma el color exacto; Windows 10 queda en modo oscuro; si falla, la barra queda normal sin aviso. Se conservan arrastrar, maximizar, acomodar a un lado y los botones del sistema (por eso se descartó B). El título pasa de «ExpenseFlow - Dashboard/Login» a «ExpenseFlow · <pantalla actual>» y «ExpenseFlow · Iniciar sesión». Solo aspecto. [BarraTituloWindows](../../src/main/java/com/misgastos/util/BarraTituloWindows.java) · [EstilosVentanas](../../src/main/java/com/misgastos/util/EstilosVentanas.java) · [DashboardController.tituloVentana](../../src/main/java/com/misgastos/controller/DashboardController.java).

### DEC-049 · Confirmar antes de restaurar gastos de la papelera
**Aprobado por el propietario el 2026-12-15** (pedido directo). «Restaurar» en la Papelera de gastos pide confirmación, igual que «Eliminar definitivamente» y «Vaciar papelera». El aviso dice qué vuelve (con un gasto: producto, fecha y valor; con varios: cuántos y el total) y que vuelve a contar en Mis Gastos, totales, consultas e informes. Con «Cancelar» no se restaura nada. La restauración en sí no cambia. GAS-005 · [PapeleraController.mensajeRestaurar](../../src/main/java/com/misgastos/controller/PapeleraController.java) · [PapeleraRestaurarAvisoTest](../../src/test/java/com/misgastos/controller/PapeleraRestaurarAvisoTest.java).

### DEC-048 · El doble turno se paga como dos turnos y pasa por el Excel como «DT»
**Aprobado por el propietario el 2026-12-15.** Quien dobla el 24 y el 31 de diciembre lo hace para que los demás descansen en los festivos y descansa otros días a cambio. Por eso el doble no se paga como un turno largo (DEC-042: 7 h ordinarias y unas 8 h extra) sino como dos turnos aparte: para la nómina la fila del doble se parte en el primer turno y el segundo, cada uno con su horario de ese día, y el tope de 7 h de NOM-002 se aplica a cada uno (con turnos de 7,5 h queda 0,5 h extra en cada uno). Si los horarios se pisan, el segundo empieza donde acaba el primero; un hueco entre los dos no se paga. La base, el calendario («×2») y la fila guardada no cambian. Además, la exportación de turnos a Excel escribe «DT» para quien dobla y la importación lo acepta solo el 24 y el 31: guarda a la persona en el primer turno y le pone el horario del doble; otro código sobre un doble guardado lo quita. Antes el Excel decía «T1» y al importarlo se perdía el doble ([DT-025](09_DEUDA_TECNICA.md#dt-025)). Reemplaza la parte de nómina de DEC-042. TUR-010 · NOM-002 · [ProgramacionService.partirDoblesParaNomina](../../src/main/java/com/misgastos/service/ProgramacionService.java) · [ajustarDoble](../../src/main/java/com/misgastos/service/ProgramacionService.java) · [DobleTurnoTest](../../src/test/java/com/misgastos/service/DobleTurnoTest.java) · [TurnosImportDobleTest](../../src/test/java/com/misgastos/service/TurnosImportDobleTest.java).

### DEC-047 · Inicio de la noche dominical en Parámetros
**Aprobado por el propietario el 2026-12-13.** Se sigue el criterio de la contadora (regla de papel): entre semana la noche empieza en el parámetro «Inicio de la jornada nocturna» (hoy 19:00) y en domingos y festivos más tarde. Ese inicio dominical, antes fijo en 20:30 en el código, pasa al parámetro nuevo «Inicio de la noche en domingos y festivos» (`INICIO_NOCHE_DOMINICAL_FESTIVA`), con fecha de vigencia como los demás. Se escribe y se muestra como hora:minutos (20:30) y se guarda en minutos desde la medianoche (1230). Es opcional: sin valor vigente se usa 20:30 o el inicio de entre semana si es más tarde, igual que antes, así que nada cambia hasta que se cargue un valor; por eso no aparece en el aviso «Falta valor vigente hoy». Con valor, se usa tal cual (19:00 deja el domingo igual que la ley); para cuadrar con el papel se carga 20:30, no 21:00, porque la contadora suma 30 min de descanso. El fin (6:00) es el mismo para todos los días. Solo aplica con la regla de papel (la que usa la app). No cambian los PDF ya emitidos. Sigue pendiente aparte si el 35 % va sobre RN con o sin HEN (DEC-001). NOM-003 · [HorasQuincenaService.leerJornadaNocturna](../../src/main/java/com/misgastos/service/HorasQuincenaService.java) · [NocheDominicalParametroTest](../../src/test/java/com/misgastos/service/NocheDominicalParametroTest.java).

### DEC-046 · Permiso de Nómina para otros usuarios
**Aprobado por el propietario el 2026-12-12.** Antes, Nómina era exclusiva del Administrador general: la casilla salía bloqueada en Usuarios → Permisos y `Ventana.efectivas` la quitaba a cualquier otro usuario. Ahora es un permiso más: viene desmarcado por defecto en todos los roles (`Ventana.porDefecto`), solo el Administrador general lo puede marcar (`UsuarioService.guardarPermisos` exige su rol) y el cambio queda en la auditoría como los demás permisos. Usuarios sigue siendo solo del Administrador general. Riesgo: quien tenga el permiso ve salarios, recibos y parámetros de nómina; «Modificar quincenas terminadas» sigue siendo un permiso aparte (DEC-018). Evidencia: [Ventana](../../src/main/java/com/misgastos/model/Ventana.java), [GestionUsuariosController.marcarCasillas](../../src/main/java/com/misgastos/controller/GestionUsuariosController.java), [PermisoNominaTest](../../src/test/java/com/misgastos/model/PermisoNominaTest.java).

### DEC-045 · Pestañas «Estadísticas» en Nómina y Turnos
**Aprobado por el propietario el 2026-12-11** tras ver el mockup de dashboard profesional. Nómina → Estadísticas (mes y quincena): cuatro indicadores con variación frente a la quincena anterior (total devengado, extras y recargos, neto a pagar, costo por hora trabajada; subir en rojo, bajar en verde), tendencia del devengado de las últimas 6 quincenas, dona de composición (salarios, auxilio, recargos de noche y dominicales, horas extra), ranking del neto y horas de recargo por persona (RN, HED, HEN, HDF, HFN). Turnos → Estadísticas (mes y primera, segunda quincena o mes completo): turnos programados, cobertura completa (días sin aviso «Falta gente»), horas trabajadas y novedades; barra de días por persona (turno 1, turno 2, medio, doble, descanso y novedad; reemplaza el mapa persona × día, que no convenció); rankings «¿Quién trabaja más?», «¿Quién trasnocha más?» (turno 2), «¿Quién trabaja más días seguidos?» (racha más larga sin descanso dentro del periodo, con sus fechas; un descanso, una novedad o un día sin turno la corta; reemplaza «¿A quién le cambian más el turno?», que no gustó) y domingos y festivos. Cada tablero termina con una frase de conclusión. Solo lectura: reutiliza `ReciboService.calcular`, `HorasQuincenaService.calcular`, `RepartoTurnosService.calcular` y `ProgramacionService.avisos`, así que los números coinciden con Recibos, Horas por quincena, Reparto y el calendario. Las quincenas que no se pueden calcular se omiten de la tendencia. Evidencia: [EstadisticasService](../../src/main/java/com/misgastos/service/EstadisticasService.java), [EstadisticasServiceTest](../../src/test/java/com/misgastos/service/EstadisticasServiceTest.java).

### DEC-044 · Ver recibo y menú de clic derecho en Recibos
**Aprobado por el propietario el 2026-12-11** tras ver el mockup (opción B). En Nómina → Recibos, clic derecho sobre una persona ofrece «Ver recibo», «Ver horas día por día» y «Exportar el recibo de esta persona…» (la ventana de exportar con esa persona y la quincena ya elegidas); doble clic abre «Ver recibo». «Ver recibo» muestra los mismos conceptos que el PDF (`ReciboPdf.devengados` y `ReciboPdf.deducciones`) con el porcentaje de cada recargo tal como lo usa `CalculadoraRecibo`, el valor de la hora, los subtotales «Extras y recargos» y «Total devengado», las deducciones y el neto. Solo lectura: no crea comprobantes. Sin cambios de fórmulas ni de base. NOM-015 · [ModalVerReciboControllerTest](../../src/test/java/com/misgastos/controller/ModalVerReciboControllerTest.java).

### DEC-043 · Horas día por día y aviso al cambiar de quincena
**Aprobado por el propietario el 2026-12-11** tras ver el mockup. En Horas por quincena se añade la tarjeta de horas día por día de cada persona (clic derecho o doble clic) con exportación a PDF eligiendo una o varias personas (una hoja por persona). Para que la tarjeta nunca difiera de la tabla, `HorasQuincenaService.calcular` pasa a ser `detalle(...)` reducido a la fila: un solo recorrido calcula ambas cosas. Además, al cambiar mes o quincena la tabla reaparece con un desvanecido breve y el periodo se muestra resaltado («Mostrando: primera quincena de… · actualizado a las…»), porque el cambio ya se calculaba solo pero no se notaba y se pulsaba «Actualizar» por desconfianza. Diseño del PDF aprobado con mockups: dos personas por hoja carta acostada, lado a lado; con «Las 2 quincenas» cada persona lleva la primera quincena arriba, la segunda abajo y el resumen del mes. Para que quepa se abrevian horas («8:30a»), festivos («fest.») y el doble turno va como «×2» junto al turno; la columna «Nota» y otras novedades informativas no salen en el PDF. El aviso de exportado («Abrir archivo», «Abrir carpeta», «Cerrar») se muestra dentro de la misma ventana de elegir empleados: un aviso aparte quedaba detrás de las ventanas modales de Nómina y bloqueaba el programa sin verse. Sin cambios de fórmulas ni de base. NOM-014 · [HorasDiaServiceTest](../../src/test/java/com/misgastos/service/HorasDiaServiceTest.java).

### DEC-042 · Doble turno el 24 y el 31 de diciembre
**Aprobado por el propietario el 2026-12-11.** Esos dos días de cada año descansan dos personas y una dobla los dos turnos. La base admite un solo turno por persona y día (`UNIQUE (fecha, empleado_id)`), así que se eligió la marca «×2» en «Editar este día» (opción 1 de las propuestas): el doble se guarda como una sola fila en el primer turno con el horario de los dos y se anota solo en Observaciones de Horas por quincena. Se descartaron una nota manual o automática (podía quedar desincronizada) y permitir dos turnos por día (cambio de esquema y, con DEC-040, dos turnos separados pagarían 1 h extra en vez de 8). El botón solo aparece esas fechas y el servicio rechaza el doble en otras. Nómina sin regla nueva: el turno largo sigue DEC-040. La parte de nómina fue reemplazada por DEC-048 (2026-12-15): el doble se paga como dos turnos. TUR-010 · NOM-002 · [DobleTurnoTest](../../src/test/java/com/misgastos/service/DobleTurnoTest.java).

### DEC-041 · Orden en nómina por empleado
**Aprobado por el propietario el 2026-12-11.** El propietario pidió ver Horas por quincena en el orden de la tabla en papel, que no sale de ningún dato existente (ni nombre, ni ingreso, ni encargada). Se eligió un campo «Orden en nómina» en la ventana del empleado (sección Datos de nómina), en vez de nombres fijos en el código o «encargadas primero». Columna nueva `empleado.orden_nomina` (V22), vacía en todos al instalar: nada cambia hasta llenarla. Ordena Horas por quincena, Recibos, los PDF exportados y la lista de empleados de la exportación; las demás pantallas no cambian. No cambia ningún cálculo. **Ampliación aprobada el mismo día:** la tabla Turnos → Empleados muestra la columna «Orden en nómina» (ordenable por número, vacíos al final), y en Nómina, al elegir una fila de cualquier pestaña, el subtítulo del encabezado («Parámetros de nómina con fecha de vigencia») muestra un resumen de esa fila; sin fila elegida vuelve el texto de siempre. NOM-013 · [V22](../../src/main/resources/db/migraciones/V22.sql) · [OrdenNominaTest](../../src/test/java/com/misgastos/service/OrdenNominaTest.java).

### DEC-040 · Horas extra: lo que pase de 7 h en cada turno
**Aprobado por el propietario el 2026-12-11**, tras consultar a la contadora. Es extra (HED o HEN) todo lo que pase de 7 h en cada turno (42 h semanales / 6 días), aunque la semana no llegue a 42 h. Antes el turno solo daba extra si además la semana de lunes a domingo pasaba del tope, y para eso se leían días de la semana que caían en el mes vecino: en septiembre de 2026, sin turnos de agosto ni de octubre en la base, la pantalla daba menos extras que la tabla en papel. Ahora cada quincena (1–15 y 16–fin de mes) se calcula sola; solo se lee el día anterior por los turnos que pasan la medianoche. No cambian RN, HDF, HFN, la noche dominical (desde las 20:30, que equivale a las 21:00 más los 30 minutos de descanso que suma la contadora) ni el sábado T2 completo en sábado, que la contadora confirmó. Cambia el valor de HED y HEN, y por tanto de los recibos, de quincenas con semanas cortas o partidas por el mes; los PDF ya emitidos no cambian. **Pendiente aparte:** la contadora indicó que la media hora extra de noche se paga como HEN; falta confirmar si el recargo nocturno del 35 % se liquida sobre el RN de la hoja (que incluye la HEN) o sin ella (DEC-001); el recibo no se cambió. NOM-002 · DT-006 · [HorasQuincenaService.minutosExtra](../../src/main/java/com/misgastos/service/HorasQuincenaService.java#L93) · [HorasPapelReglaTest](../../src/test/java/com/misgastos/service/HorasPapelReglaTest.java) · [HorasExtraReglaTest](../../src/test/java/com/misgastos/service/HorasExtraReglaTest.java).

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
- **Estilo de avisos:** [AvisosConEstilo](../../src/main/java/com/misgastos/util/AvisosConEstilo.java), aplicado por [EstilosVentanas](../../src/main/java/com/misgastos/util/EstilosVentanas.java) a todo `Alert` al mostrarse: franja de color por tipo (rojo error, ámbar advertencia, índigo pregunta, verde información), ícono en círculo suave a la izquierda del título (el encabezado o, si no hay, el título de la ventana), texto completo sin «…» y botones con su texto completo. En las confirmaciones cuyo título, encabezado o pregunta del texto (lo que va entre «¿» y «?») habla de eliminar o borrar, el botón de aceptar dice «Eliminar» y va en rojo (devuelve el mismo `ButtonType`). Los diálogos con diseño propio (`aviso-instancia`, `auth-dialog`, `export-dialog`) no cambian. Ajuste del 2026-12-16: antes contaba todo el texto, y la nota «Después puede editar o borrar cualquiera» volvía «Eliminar» el botón de aceptar de Generar festivos; las notas del texto ya no cuentan.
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


**Ampliación 2026-12-11 (aprobada por el propietario).** Revisión de todas las exportaciones: «Exportar contadores» (Respaldos) pasa al «Guardar como» común (`NombreArchivo.elegir`) y al aviso común; «Exportar recibos» (Nómina) usa el nuevo `AvisoExportacion.mostrarCarpeta` («Abrir carpeta» y «Cerrar», porque guarda varios PDF) dentro de la misma ventana de exportar (`AvisoExportacion.contenidoCarpeta`): abierto como ventana aparte, al cerrarse la ventana de exportar el aviso quedaba escondido y bloqueaba el programa (verificado en la app el 2026-12-11: el recibo se guardó y el aviso no se vio). En «Exportar recibos» la caja «Carpeta» vacía se reemplaza por una ficha con la última carpeta usada para recibos (o el Escritorio) y «Cambiar…» (opción B aprobada). `ReportesController` conserva el mensaje antiguo porque ningún menú abre esa pantalla.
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
