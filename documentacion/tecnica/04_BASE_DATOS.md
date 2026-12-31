# Esquema esperado y persistencia

Reconstrucción estática de **31 tablas**. El esquema real y el de la plantilla quedan pendientes. Los nombres de entidad enlazados tienen un repositorio del mismo nombre seguido de `Repository`. El [inventario](03_INDICE_CLASES.md) contiene las rutas.

**Convención** `i` INTEGER, `b` BIGINT, `v(n)` VARCHAR, `n(p,s)` NUMERIC, `t` TIMESTAMP, `bool` BOOLEAN, `?` nullable, `id*` PK INTEGER AUTOINCREMENT. En filas JPA los tipos son esperados, sujetos al dialecto. UQ indica unicidad.

| Tabla · entidad · fuente | Columnas | Restricciones |
|---|---|---|
| categorias · Categoria · JPA | id b, nombre v(50), icono v(50)?, color v(20)? | PK identidad, UQ nombre |
| subcategorias · Subcategoria · V8 | id*, nombre v(50), categoria_id b | FK categoría RESTRICT. Sin UQ de nombre por categoría en SQL |
| gastos · Gasto · V8 | id*, cantidad i, fecha/hora v(255), notas v(500)?, producto v(100), valor_total/valor_unitario n(10,2), categoria_id/subcategoria_id/usuario_id b, cedula v(20)?, nombre_persona v(100)?, fecha_eliminacion t? | Tres FK RESTRICT. Cliente por vínculo lógico. JPA filtra eliminados |
| presupuestos_categoria · PresupuestoCategoria · V2/V8 | categoria_id i, monto n(14,2) | PK/FK categoría CASCADE |
| clientes · Cliente · V3/JPA | cedula v(20), nombre v(100). JPA exige además telefono v(20)?, etiqueta v(20)?, cumpleanos v(255)? | PK textual. V3 no explicita NOT NULL en PK |
| usuarios · Usuario · JPA/V4 | id b, username v(50), password v(255), rol v(20), activo bool, fecha_creacion t, avatar v(10)?, permisos v(500)? | PK identidad, UQ username por JPA |
| sesiones_recordadas · SesionRecordada · JPA | id b, usuario_id b, token v(255), fecha_creacion t?, fecha_expiracion t | PK identidad, UQ token. Usuario escalar sin FK declarada |
| auditoria_logs · AuditoriaLog · V8 | id*, accion v(100), detalles v(500)?, fecha t, usuario_id b | FK usuario RESTRICT |
| billeteros · Billetero · JPA/V7 | id b, fecha v(255), billetero/premios n(10,2), diferencia n(10,2)? | PK identidad. Diferencia calculada por callback |
| plano_version · PlanoVersion · V23 | id*, nombre v(100), estado v(15) DEFAULT 'OFICIAL', vigente_desde v(255), vigente_hasta v(255)?, basada_en_id i? (FK a sí misma), creado_por v(50)?, creado_en t, nota v(300)? | La vigente es la OFICIAL sin vigente_hasta (DEC-053) |
| plano_elemento · PlanoElemento · V23 | id*, plano_version_id i, tipo v(20), etiqueta v(60)?, vertices v(4000) «x,y;x,y», bloqueado bool DEFAULT 1 | FK versión CASCADE |
| zona · Zona · V23 | id*, codigo v(10), nombre v(60), color v(9), activa bool DEFAULT 1 | UQ codigo |
| zona_geometria · ZonaGeometria · V23 | id*, zona_id i, plano_version_id i, vertices v(4000), capacidad i? | FK zona y versión CASCADE, UQ (zona, versión) |
| ubicacion_maquina · UbicacionMaquina · V23 | id*, maquina_id i, plano_version_id i, zona_id i?, x/y/rotacion/ancho/alto float (centro en unidades del plano 1000 × 750), vigente_desde v(255), vigente_hasta v(255)? | FK máquina y versión CASCADE, zona SET NULL; UQ parcial una vigente por máquina y versión |
| traslado_maquina · TrasladoMaquina · V23 | id*, maquina_id i, fecha v(255), usuario v(50)?, motivo v(200), zona_antes_id/zona_despues_id i?, x/y antes y después float?, lectura_id i?, registrado_en t | FK máquina CASCADE, zonas y lectura SET NULL; se usa desde la fase 3b |
| bi_seguimiento · SeguimientoBi · V24 | id*, regla v(30), clave v(60) «MAQ:id», «ZONA:A», «CAP:A», periodo v(20) «2026-11-2», maquina_id i?, zona_id i?, detectada_en v(255), recomendacion v(400), valor i?, decision v(15) DEFAULT 'PENDIENTE' (ACEPTADA, DESCARTADA), nota v(300)?, usuario v(50)?, revisada_en t? | FK máquina CASCADE, zona SET NULL; UQ (regla, clave, periodo) (DEC-056) |
| gasto_maquina · (Gasto.maquina, @JoinTable) · V25 | gasto_id b* , maquina_id b | PK gasto_id; FK gasto CASCADE, máquina CASCADE; sin fila = gasto general del casino. Tabla aparte para no tocar `gastos`, que V8 reconstruye en bases viejas (DEC-058) |
| maquina_fuera_servicio · FueraServicio · V25 | id*, maquina_id b, desde v(255), hasta v(255)? (vacío = sigue), motivo v(200), registrado_por v(50)?, registrado_en t | FK máquina CASCADE; periodos de una máquina sin cruces (validado en el servicio, DEC-058) |
| tarea · Tarea · V26 | id*, titulo v(120), detalle v(1000)?, responsable_id b, creada_por_id b, fecha_limite v(255), hora_limite v(5)? «HH:mm», prioridad v(10) ALTA/MEDIA/NORMAL, aviso_dias i, estado v(10) PENDIENTE/HECHA, hecha_por_id b?, hecha_en t?, creada_en t | FK usuarios (responsable, creador, quien la hizo); índices (responsable_id, estado, fecha_limite) y (estado, fecha_limite). V27: tarea_fija_id b?, periodo v(12)?, gasto_id b?; índice único (tarea_fija_id, periodo) solo si tarea_fija_id no es nulo. Reglas TAR (DEC-067, DEC-068) |
| nota_calendario · NotaCalendario · V30 | id*, texto v(120), fecha v(255), repeticion v(10) UNA/MES/ANIO, color v(10), creada_por_id b?, creada_en t | FK usuarios (autor; vacío en las que vienen de los días de pago); índice por fecha. Reglas TAR-030 a TAR-032 (DEC-072) |
| calendario_pago_fecha · sin clase · V29 | id*, fecha v(255) única, creado_en t? | **Sin uso desde V30 (DEC-072).** Pagos de un solo día; índice único por fecha. Regla TAR-028 (DEC-071) |
| calendario_pago · sin clase · V28 | id*, texto v(60), dias v(100) «1,16», actualizado_en t? | **Sin uso desde V30 (DEC-072).** Una sola fila; sin fila se usa «Día de pagos» el 1 y el 16. Regla TAR-026 (DEC-070) |
| tarea_fija · TareaFija · V27 | id*, nombre v(120), detalle v(1000)?, frecuencia v(10) SEMANA/QUINCENA/MES/ANIO, dia i, mes i?, responsable_id b, creada_por_id b, prioridad v(10), aviso_dias i, categoria_id b?, subcategoria_id b?, activa bool, creada_en t | FK usuarios, categorias, subcategorias. Cada periodo es una fila de `tarea`. Reglas TAR-011 a TAR-018 (DEC-068) |
| escenario · EscenarioBi · V24 | id*, nombre v(100), plano_version_id i?, cambios v(4000) «máquina,x,y;…», creado_por v(50)?, creado_en t, nota v(300)? | FK versión SET NULL; separada del plano oficial (DEC-056) |
| maquinas · Maquina · V6 | id i, activa bool, codigo b, denominacion n(12,2), fecha_alta v(255), fecha_baja v(255)?, motivo_baja v(200)?, contador_in/contador_out/contador_prem b?, juego/nombre/serial v(100)?; V25: marca/modelo/fabricante v(60)?, fecha_compra v(255)?, valor_compra n(14,2)? (ficha, DEC-058) | PK id, UQ codigo |
| lecturas · Lectura · V6/V9 | id*, anulada bool, contador_in/contador_out/contador_prem b, denominacion n(12,2), fecha v(255), motivo_anulacion v(200)?, periodo i, registrada_en t, tipo v(15), maquina_id b | FK máquina CASCADE, una inicial activa por máquina mediante UQ parcial |
| empleado · Empleado · V12/V16/V18/V20/V22/V31/JPA | id*, nombre v(100), es_encargada bool DEFAULT 0, fecha_ingreso v(255), fecha_retiro v(255)?, cedula v(20)?, cargo v(60)?, salario_mensual i?, tipo_salario v(25) DEFAULT 'FIJO' (FIJO, MINIMO, MINIMO_MAS_ADICIONAL), adicional_salario i DEFAULT 0, orden_nomina i? (V22, DEC-041: posición en nómina; vacío = al final por nombre), avatar v(10)? (V31, DEC-104: HOMBRE o MUJER; vacío = iniciales). JPA añade nombre_completo v(120)?, cuenta_bancaria v(30)? | Sin UQ SQL de identificación |
| control_licencia · sin entidad · V21 | clave v(20), valor v(200) | PK clave. Una fila «prueba» con la copia firmada del periodo de prueba; solo la usa LicenciaService por JDBC (DEC-021) |
| turno · Turno · V12 | id*, nombre v(50), etiqueta v(5), hora_inicio/hora_fin v(5), cupos i DEFAULT 1, orden i DEFAULT 0, activo bool DEFAULT 1, refuerzo_recaudo bool DEFAULT 0 (V19) | UQ nombre, CHECK cupos >= 0 |
| programacion · Programacion · V12 | id*, fecha v(255), turno_id b, posicion i, empleado_id b, hora_entrada/hora_salida v(5) | FK turno/empleado RESTRICT, UQ fecha+empleado, CHECK posición >= 1 |
| descanso · Descanso · V12 | id*, fecha v(255), empleado_id b | FK empleado RESTRICT, UQ fecha+empleado |
| novedad · Novedad · V12 | id*, fecha_desde/fecha_hasta v(255), empleado_id b, tipo v(20), empleado2_id b?, motivo v(300)?, registrado_por b, registrada_en t | FK a ambos empleados y usuario RESTRICT, CHECK fin >= inicio |
| encargada_semana · EncargadaSemana · V12 | semana_inicio v(255), turno_id b, empleado_id b | PK semana+turno mediante IdClass. FK turno y empleado RESTRICT |
| festivo · Festivo · V12 | id*, fecha v(255), nombre v(100) | UQ fecha |
| turno_horario_especial · HorarioEspecial · V13 | id*, turno_id i, tipo_dia v(20), hora_inicio/hora_fin v(5) | FK turno CASCADE, UQ turno+tipo |
| preferencia_empleado · PreferenciaEmpleado · V14 | id*, empleado_id i, dia_semana v(10), tipo v(30), nota v(200)? | FK empleado CASCADE, UQ empleado+día+tipo |
| parametro_nomina · ParametroNomina · V15 | id*, clave v(50), valor i, fecha_desde v(255), nota v(200)? | UQ clave+vigencia |
| parametro_liquidacion · ParametroLiquidacion · V32 | id*, clave v(30), valor NUMERIC(14,2), desde v(255) (día 1 del mes) | UQ clave+desde |
| comprobante_nomina · ComprobanteNomina · V17 | id*, empleado_id i, anio/mes/quincena/consecutivo i | FK empleado, UQ empleado+año+mes+quincena y año+consecutivo |
| exportacion_recibo · ExportacionRecibo · V17 | id*, comprobante_id i, exportado_en v(255), usuario_id i, carpeta v(300)? | FK comprobante, usuario escalar sin FK declarada |
| promedio_mensual · auxiliar JDBC · V11 | anio i, mes i, bill/premios i DEFAULT 0 | PK año+mes, CHECK mes 1–12 |
| schema_migraciones · auxiliar JDBC | version i, descripcion TEXT, aplicada_en TEXT | PK version |

```mermaid
erDiagram
  CATEGORIAS ||--o{ SUBCATEGORIAS : clasifica
  CATEGORIAS ||--o{ GASTOS : agrupa
  SUBCATEGORIAS ||--o{ GASTOS : detalla
  CATEGORIAS ||--o| PRESUPUESTOS_CATEGORIA : limita
  USUARIOS ||--o{ GASTOS : registra
  USUARIOS ||--o{ AUDITORIA_LOGS : origina
  CLIENTES |o..o{ GASTOS : referencia_logica
  USUARIOS |o..o{ SESIONES_RECORDADAS : referencia_logica
  MAQUINAS ||--o{ LECTURAS : mide
  EMPLEADO ||--o{ PROGRAMACION : trabaja
  TURNO ||--o{ PROGRAMACION : organiza
  EMPLEADO ||--o{ DESCANSO : toma
  EMPLEADO ||--o{ NOVEDAD : principal
  EMPLEADO |o--o{ NOVEDAD : secundario
  USUARIOS ||--o{ NOVEDAD : registra
  EMPLEADO ||--o{ ENCARGADA_SEMANA : cubre
  TURNO ||--o{ ENCARGADA_SEMANA : asigna
  TURNO ||--o{ TURNO_HORARIO_ESPECIAL : adapta
  EMPLEADO ||--o{ PREFERENCIA_EMPLEADO : declara
  EMPLEADO ||--o{ COMPROBANTE_NOMINA : recibe
  COMPROBANTE_NOMINA ||--o{ EXPORTACION_RECIBO : registra
  USUARIOS |o..o{ EXPORTACION_RECIBO : referencia_logica
```

## Índices y representaciones

V6: lecturas(máquina, fecha, id). V7/V8: gastos(fecha), gastos(categoría, fecha), gastos(usuario, fecha), gastos(eliminación), subcategorías(categoría), auditoría(fecha), auditoría(usuario), billeteros(fecha). V9: inicial activa única por máquina. V10: reemplaza índice de eliminación por parcial y añade (fecha, hora) parcial para activos. V12: programación(fecha, turno, posición), programación(empleado, fecha), descanso(fecha), novedad(empleado, fecha_desde), novedad(fecha_desde, fecha_hasta). V23: ubicación vigente única por máquina y versión (parcial), traslado(máquina, fecha). V24: seguimiento(regla, clave, periodo) único. V25: gasto_maquina(máquina), fuera_servicio(máquina). PK/UQ aportan sus propios índices. No se observaron declaraciones de vistas ni triggers.

Fechas ISO y horas comunes se almacenan como texto por conversores autoaplicados. Turnos y programación usan HH:mm. Auditoría, novedad y exportación tienen conversor explícito de fecha/hora. V8 y V12 declaran TIMESTAMP en filas cuyo conversor escribe texto. Tipos funcionales y roles se almacenan como texto. SQLite usa afinidad numérica y el DDL NUMERIC por sí solo no garantiza escala monetaria.

## Consultas, conexiones y futuro motor

- Derivadas para búsquedas y rangos, JPQL para agregados y SQL nativo para papelera, correcciones y consultas específicas. `GastoRepository` repite el agregado por producto y su frecuencia nativa incluye papelera. `ConsultaTotalesService` usa JOIN FETCH; otros listados requieren medición de N+1. Borrado masivo en papelera, clientes, turnos y lecturas requiere cobertura de efectos e historial.
- Launcher habilita FK mediante URL; SQLiteConfig aplica PRAGMA a una conexión; el migrador usa JDBC aparte. No se halló configuración explícita de WAL, busy_timeout ni tamaño de pool. Verificar valores efectivos y contención con datos sintéticos.
- **PostgreSQL · alto:** reemplazar launcher SQLite, plantilla, migrador, PRAGMA, sqlite_master, VACUUM INTO y estrategia de respaldo. Definir identidades BIGINT compatibles, booleanos, fechas/horas, precisión monetaria y carga sin huérfanos.
- **PostgreSQL · medio:** revisar SQL nativo, COLLATE NOCASE, parámetros temporales y configuración JDBC/pool. ON CONFLICT del acumulado es compatible en forma general, sujeto a tipos y clave.
- **PostgreSQL · bajo a medio:** repositorios derivados y JPQL conservan la mayor parte de su forma. Validar orden de nulos, comparación de texto, planes y concurrencia de MAX+1.

Evidencia: [scripts](../../src/main/resources/db/migraciones), [entidades](../../src/main/java/com/misgastos/model), [GastoRepository](../../src/main/java/com/misgastos/repository/GastoRepository.java#L121), [SQLiteConfig](../../src/main/java/com/misgastos/config/SQLiteConfig.java#L17), [deuda](09_DEUDA_TECNICA.md).
