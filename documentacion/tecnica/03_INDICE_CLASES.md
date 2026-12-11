# Índice de clases y mapa FXML

**173 fuentes de producción.** Cada enlace resuelve la ruta relativa a la clase. Se incluye el tipo de nivel superior por archivo. Las dependencias indicadas son referencias directas seleccionadas para navegación. Los repositorios inferidos a través de servicios se muestran aparte. Para cambios, confirma la ruta del caso de uso en el código.


## (raíz)

| Componente | Módulo | Responsabilidad | Referencias internas |
|---|---|---|---|
| [MigracionesBase](../../src/main/java/com/misgastos/MigracionesBase.java) | Persistencia | Aplica y registra scripts por versión; informa la última versión incluida | —; versión guardada y pendiente de una base sin modificarla (`versionGuardada`, `pendiente`, DEC-031) |
| [MisGastosApplication](../../src/main/java/com/misgastos/MisGastosApplication.java) | Infra | Coordina JavaFX, Spring y login; pasa las etapas del arranque a la pantalla de carga; arma el login oculto y lo muestra al cerrarse la carga (`mostrarInicio`); confirma la restauración y muestra su aviso | SceneManager, PantallaCarga, Ventana, MisGastosLauncher |
| [MisGastosLauncher](../../src/main/java/com/misgastos/MisGastosLauncher.java) | Infra | Impide una segunda instancia, prepara base, aplica y revierte restauraciones, y lanza JavaFX | MisGastosApplication, RegistroLog, MigracionesBase, CopiaBaseDatos; copia antes de actualizar la base, bloqueo de bases más nuevas y ventana de error de arranque (`actualizarBase`, `avisarErrorBase`, DEC-031) |
| [RegistroLog](../../src/main/java/com/misgastos/RegistroLog.java) | Infra | Captura eventos y fallos tempranos | — |

## config

| Componente | Módulo | Responsabilidad | Referencias internas |
|---|---|---|---|
| [DataInitializer](../../src/main/java/com/misgastos/config/DataInitializer.java) | Persistencia | Siembra categorías y subcategorías | CategoriaService |
| [SQLiteConfig](../../src/main/java/com/misgastos/config/SQLiteConfig.java) | Persistencia | Configura claves foráneas en JDBC | — |

## controller

| Componente | Módulo | Responsabilidad | Referencias internas |
|---|---|---|---|
| [BuscarEditarGastosController](../../src/main/java/com/misgastos/controller/BuscarEditarGastosController.java) | Gastos | Busca y edita gastos | Categoria, Gasto, Subcategoria, CategoriaService, GastoService, FiltroExcel, SelectorFecha |
| [CalendarioTurnosController](../../src/main/java/com/misgastos/controller/CalendarioTurnosController.java) | Turnos | Gestiona el calendario semanal; exporta a Excel o a PDF (estilo del comprobante) y marca los días de recaudo; clic derecho en un día abre «Editar este día» | Empleado, Programacion, Turno, CalendarioExportService, EmpleadoService, ProgramacionService, TurnoService, TurnosBorradoService, TurnosImportService |
| [ClaveRespaldo](../../src/main/java/com/misgastos/controller/ClaveRespaldo.java) | Respaldos | Presenta comprobación de acceso administrativo | — |
| [ClientesController](../../src/main/java/com/misgastos/controller/ClientesController.java) | Clientes | Mantiene fichas y movimientos; lista y elimina por `ClienteService` desde 2026-12-11 (DT-009) | ClienteExcelService, ClienteMovimientoService, CopiarTabla, SelectorFecha, Cliente, ClienteImportService, ClienteService |
| [ConsultaTotalesController](../../src/main/java/com/misgastos/controller/ConsultaTotalesController.java) | Reportes | Filtra y desglosa gastos | Categoria, Gasto, Subcategoria, Usuario, ConsultaTotalesService, SelectorFecha, ConsultaExcelService |
| [ContadoresController](../../src/main/java/com/misgastos/controller/ContadoresController.java) | Lecturas | Captura y muestra lecturas | FilaContador, Lectura, SelectorFecha, Maquina, LecturaService, MaquinaService, CopiarTabla |
| [CorregirDatosController](../../src/main/java/com/misgastos/controller/CorregirDatosController.java) | Clientes | Previsualiza y aplica correcciones | CorreccionDatosService |
| [DashboardController](../../src/main/java/com/misgastos/controller/DashboardController.java) | Infra | Enruta pantallas y aplica permisos; los permisos de acción no tienen botón ni mantienen visible un grupo del menú. Presentación: grupos del menú plegables (`configurarGruposPlegables`, `actualizarGrupos`; los botones ocultos por rol siguen ocultos), búsqueda rápida Ctrl + K (`abrirBusquedaRapida`, que usa `fire()` del botón del menú) y barra superior con reloj de un solo `Timeline` (`iniciarReloj` / `detenerReloj`) e indicador «Sesión activa» (`actualizarIndicadorSesion`, usuario existente y activo) | SesionRecordadaService, UsuarioService, Usuario, Ventana; número de errores de hoy sobre el botón de Diagnóstico para administradores (`iniciarAvisoErrores`, DEC-030). |
| [DiagnosticoController](../../src/main/java/com/misgastos/controller/DiagnosticoController.java) | Infra | Explora registros de diagnóstico, con la columna «Usuario · pantalla», y genera el paquete de diagnóstico | FichaEquipo, PaqueteDiagnostico, NombreArchivo, AvisoExportacion, ArchivoLog, EntradaLog, FiltroLogs, LectorLogs, PaginaLogs, SelectorFecha |
| [GestionBilleterosController](../../src/main/java/com/misgastos/controller/GestionBilleterosController.java) | Maquinas | Mantiene e importa billeteros | Billetero, BilleteroService, CopiarTabla, SelectorFecha, BilleterosImportService |
| [GestionMaquinasController](../../src/main/java/com/misgastos/controller/GestionMaquinasController.java) | Maquinas | Mantiene e intercambia máquinas | Lectura, Maquina, LecturaService, MaquinaService, CopiarTabla, SelectorFecha, MaquinaImportService, MaquinaExportService |
| [GestionTurnosController](../../src/main/java/com/misgastos/controller/GestionTurnosController.java) | Turnos | Mantiene catálogos de programación; pestaña «Reparto», que se recalcula al elegirla | Empleado, EmpleadoService, Turno, TurnoService, Festivo, Novedad, TipoNovedad, NovedadService |
| [RepartoTurnosController](../../src/main/java/com/misgastos/controller/RepartoTurnosController.java) | Turnos | Pestaña «Reparto»: tabla de solo lectura con turnos por tipo, domingos trabajados y libres, festivos, horas y último domingo libre de cada persona en el periodo elegido; destaca a quien lleva más tiempo sin domingo libre | RepartoTurnosService, TurnoService |
| [GestionUsuariosController](../../src/main/java/com/misgastos/controller/GestionUsuariosController.java) | Seguridad | Administra cuentas y permisos | Usuario, Rol, Ventana, UsuarioService |
| [HorasQuincenaController](../../src/main/java/com/misgastos/controller/HorasQuincenaController.java) | Nomina | Muestra horas y novedades | Empleado, HorasQuincenaService, NovedadService, NovedadesQuincena |
| [HorasCambiadasController](../../src/main/java/com/misgastos/controller/HorasCambiadasController.java) | Nomina | Pestaña «Horas cambiadas» (solo consulta): por mes y quincena, días con horas distintas al horario del turno, diferencia, quién y cuándo las cambió y el motivo | HorasCambiadasService |
| [ImportarTurnosDialogo](../../src/main/java/com/misgastos/controller/ImportarTurnosDialogo.java) | Turnos | Previsualiza y confirma importación de turnos | TurnosImportService |
| [InformesController](../../src/main/java/com/misgastos/controller/InformesController.java) | Reportes | Previsualiza y exporta informes | Categoria, Gasto, CategoriaService, ClienteInformeService, GastoService, InformeService, Diseno, SelectorFecha; botonera Anterior · Este mes · Siguiente que regenera la vista previa (`handlePeriodoAnterior`, `handlePeriodoActual`, `handlePeriodoSiguiente`, DEC-032) |
| [InicioController](../../src/main/java/com/misgastos/controller/InicioController.java) | Infra | Muestra resumen inicial | GastoService, PresupuestoService |
| [ListaGastosController](../../src/main/java/com/misgastos/controller/ListaGastosController.java) | Gastos | Lista, filtra y exporta los gastos del periodo Desde–Hasta; `errorPeriodo` valida el periodo (DEC-037) | Gasto, GastoService, FiltroExcel, GastoDialogos, SelectorFecha |
| [DialogoSoporte](../../src/main/java/com/misgastos/controller/DialogoSoporte.java) | Seguridad | Ventana «¿Olvidaste tu contraseña o necesitas soporte?»: solicitud, verificación y entrar o restablecer (DEC-027) | CodigoSoporte, UsuarioService |
| [LoginController](../../src/main/java/com/misgastos/controller/LoginController.java) | Seguridad | Autentica y abre la sesión; enlace de soporte (`handleSoporte`); al arrancar, la licencia y el inicio automático esperan el fin de la carga (`esperarPantallaCarga`, `continuarTrasCarga`) | Usuario, SesionRecordadaService, UsuarioService, SesionActual, LicenciaService |
| [ModalBilleteroController](../../src/main/java/com/misgastos/controller/ModalBilleteroController.java) | Maquinas | Edita un billetero | Billetero, BilleteroService, SelectorFecha |
| [ModalDiaController](../../src/main/java/com/misgastos/controller/ModalDiaController.java) | Turnos | Edita horas reales; avisa si el día cae en una quincena que ya terminó | Programacion, ProgramacionService |
| [AvisoQuincenaCerrada](../../src/main/java/com/misgastos/controller/AvisoQuincenaCerrada.java) | Turnos | Guarda cambios de turnos u horas; si tocan una quincena terminada muestra el valor de cada recibo antes → después, pregunta y lo anota en el Registro de cambios (no bloquea); usado por la semana, editar día, editar horas, restablecer y el horario del turno; sin el permiso «Modificar quincenas terminadas» solo informa y no guarda (DEC-018); tras confirmar hace una copia de la base (si falla, pregunta si guardar sin copia) (DEC-022) | ImpactoNominaService |
| [ModalEditarDiaController](../../src/main/java/com/misgastos/controller/ModalEditarDiaController.java) | Turnos | «Editar este día»: turno, descanso o vacío de cada persona en un solo día, con avisos en vivo; guarda con `guardarDia` | Empleado, Novedad, TipoNovedad, Turno, EmpleadoService, ProgramacionService, TurnoService |
| [ModalEmpleadoController](../../src/main/java/com/misgastos/controller/ModalEmpleadoController.java) | Empleados | Edita ficha y preferencias | DiaSemanaEs, Empleado, EmpleadoService, PreferenciaService, SelectorFecha |
| [ModalExportarRecibosController](../../src/main/java/com/misgastos/controller/ModalExportarRecibosController.java) | Nomina | Selecciona y exporta PDF | ComprobanteNomina, Empleado, ComprobanteNominaService, EmpleadoService, HorasQuincenaService, ReciboExportacionService, SesionActual, ReciboPdf |
| [ModalFestivoController](../../src/main/java/com/misgastos/controller/ModalFestivoController.java) | Turnos | Edita fechas festivas | Festivo, FestivoService, SelectorFecha |
| [ModalMaquinaController](../../src/main/java/com/misgastos/controller/ModalMaquinaController.java) | Maquinas | Edita ficha de máquina | Maquina, MaquinaService, SelectorFecha |
| [ModalNovedadController](../../src/main/java/com/misgastos/controller/ModalNovedadController.java) | Nomina | Edita novedades del personal | Empleado, Novedad, TipoNovedad, EmpleadoService, NovedadService, SelectorFecha |
| [ModalParametroNominaController](../../src/main/java/com/misgastos/controller/ModalParametroNominaController.java) | Nomina | Edita parámetros vigentes | ClaveParametro, ParametroNomina, ParametroNominaService, SelectorFecha |
| [ModalSemanaController](../../src/main/java/com/misgastos/controller/ModalSemanaController.java) | Turnos | Edita la grilla y sus responsables; confirma antes de reemplazar al copiar y muestra el aviso de balance (DEC-029); muestra «Cubrir ausencias» y «Darle el domingo a la encargada» solo cuando hacen falta (`refrescarAcciones`) | Empleado, Turno, EmpleadoService, ProgramacionService, TurnoService, Novedad, NovedadService |
| [ModalTurnoController](../../src/main/java/com/misgastos/controller/ModalTurnoController.java) | Turnos | Edita horarios, cupos y refuerzo de recaudo; al cambiar el horario ofrece actualizar las celdas programadas desde esta semana (`ofrecerActualizarSemanas`) | HorarioEspecial, TipoDiaHorario, Turno, HorarioEspecialService, TurnoService |
| [NominaController](../../src/main/java/com/misgastos/controller/NominaController.java) | Nomina | Coordina horas, recibos y parámetros; pestaña «Horas cambiadas», que se recalcula al elegirla | ClaveParametro, ParametroNomina, ParametroNominaService, RecibosQuincenaController, HorasQuincenaController |
| [PapeleraController](../../src/main/java/com/misgastos/controller/PapeleraController.java) | Gastos | Consulta y restaura eliminados | Gasto, GastoService, Diseno |
| [PresupuestosController](../../src/main/java/com/misgastos/controller/PresupuestosController.java) | Presupuestos | Edita topes por categoría | PresupuestoService |
| [ProductoNuevoController](../../src/main/java/com/misgastos/controller/ProductoNuevoController.java) | Gastos | Selecciona la clasificación del producto | Categoria, Subcategoria, CategoriaService, SeleccionProductoNueva |
| [RecibosQuincenaController](../../src/main/java/com/misgastos/controller/RecibosQuincenaController.java) | Nomina | Presenta liquidaciones; columna «Incap. y vac.» (DEC-019) | CalculadoraRecibo, ReciboService |
| [RegistroCambiosController](../../src/main/java/com/misgastos/controller/RegistroCambiosController.java) | Auditoria | Filtra la auditoría | AuditoriaLog, Usuario, AuditoriaService, UsuarioService, SelectorFecha |
| [RegistroGastoController](../../src/main/java/com/misgastos/controller/RegistroGastoController.java) | Gastos | Captura y guarda un gasto | SelectorFecha, Categoria, Cliente, Gasto, Subcategoria, CategoriaService, GastoService, UsuarioService |
| [ReportesBilleterosController](../../src/main/java/com/misgastos/controller/ReportesBilleterosController.java) | Reportes | Presenta resultados operativos | ReporteBilleteroService, CopiarTabla, SelectorFecha |
| [ReportesController](../../src/main/java/com/misgastos/controller/ReportesController.java) | Reportes | Exporta listados de gastos | ReporteService, SelectorFecha |
| [DialogosRespaldoCifrado](../../src/main/java/com/misgastos/controller/DialogosRespaldoCifrado.java) | Respaldos | Contraseña propuesta al exportar (proponer otra, copiar, imprimir, confirmar que se anotó) y contraseña al importar (DEC-028) | RespaldoCifrado |
| [RespaldoController](../../src/main/java/com/misgastos/controller/RespaldoController.java) | Respaldos | Exporta respaldos cifrados `.mgbak` y prepara restauraciones desde `.mgbak` o `.db` (DEC-028) | MisGastosLauncher, LicenciaService, ContadoresExportService, ContadoresImportService, LecturasBorradoService, CopiaBaseDatos |

## diagnostico

| Componente | Módulo | Responsabilidad | Referencias internas |
|---|---|---|---|
| [ArchivoLog](../../src/main/java/com/misgastos/diagnostico/ArchivoLog.java) · record | Infra | Describe un archivo de registro | — |
| [EntradaLog](../../src/main/java/com/misgastos/diagnostico/EntradaLog.java) · record | Infra | Representa una entrada de registro, con `contexto` (usuario · pantalla) | — |
| [FiltroLogs](../../src/main/java/com/misgastos/diagnostico/FiltroLogs.java) · record | Infra | Define criterios de diagnóstico | — |
| [LectorLogs](../../src/main/java/com/misgastos/diagnostico/LectorLogs.java) | Infra | Lee, filtra y pagina registros; separa «{usuario · pantalla}» de cada línea (opcional, para leer también las viejas) y lo incluye en la búsqueda (DEC-024) | ArchivoLog, PaginaLogs, FiltroLogs, EntradaLog |
| [ContextoLog](../../src/main/java/com/misgastos/diagnostico/ContextoLog.java) | Infra | Usuario y pantalla actuales para el registro; lo fijan SesionActual, DashboardController.establecerBotonActivo y el cierre de sesión (DEC-024) | — |
| [ConvertidorContexto](../../src/main/java/com/misgastos/diagnostico/ConvertidorContexto.java) | Infra | `%contexto` de Logback: escribe «{usuario · pantalla} » | ContextoLog |
| [ConvertidorCodigo](../../src/main/java/com/misgastos/diagnostico/ConvertidorCodigo.java) | Infra | `%codigo` de Logback: antepone «[E-XXXXX] » a cada ERROR con excepción | CodigoError |
| [CodigoError](../../src/main/java/com/misgastos/diagnostico/CodigoError.java) | Infra | Texto para el usuario cuando algo falla: el mensaje de validación de la app tal cual o un texto claro con el código del registro; registra el error si nadie lo había hecho (DEC-024) | ModoSoloConsulta; las reglas de negocio `RuntimeException` sin causa se muestran tal cual (DEC-033) |
| [DatoSensible](../../src/main/java/com/misgastos/diagnostico/DatoSensible.java) | Infra | Enmascara cédulas y textos que podrían ser claves antes de escribirlos en el registro (DT-008) | — |
| [FichaEquipo](../../src/main/java/com/misgastos/diagnostico/FichaEquipo.java) | Infra | Ficha técnica del equipo (versión, Java, Windows, pantalla, esquema, base, arranque) para el registro y el paquete de diagnóstico (DEC-025) | DataSource |
| [ErroresHoy](../../src/main/java/com/misgastos/diagnostico/ErroresHoy.java) | Infra | Cuenta los errores de hoy de `misgastos.log` leyendo solo lo nuevo (`sinVer`) y recuerda los ya vistos al abrir Diagnóstico (`marcarVistos`), para el número del botón (DEC-030). |
| [RevisionBase](../../src/main/java/com/misgastos/diagnostico/RevisionBase.java) | Infra | Revisión de la base al arrancar (DEC-008 3a y 4): copia tras migrar (`tomarFoto`), revisión en un hilo aparte (`revisarEnSegundoPlano`) de tablas y columnas faltantes y de registros huérfanos; solo lee e informa en el registro. |
| [PaqueteDiagnostico](../../src/main/java/com/misgastos/diagnostico/PaqueteDiagnostico.java) | Infra | Genera el .zip de soporte con la ficha y los registros de los últimos 7 días, sin la base (DEC-025) | — |
| [PermisosCarpeta](../../src/main/java/com/misgastos/diagnostico/PermisosCarpeta.java) | Infra | Lista las cuentas ajenas con permiso de lectura sobre la carpeta de datos; solo informa (DEC-026) | — |
| [PaginaLogs](../../src/main/java/com/misgastos/diagnostico/PaginaLogs.java) · record | Infra | Agrupa resultados paginados | EntradaLog |

## licencia

| Componente | Módulo | Responsabilidad | Referencias internas |
|---|---|---|---|
| [CodigoSoporte](../../src/main/java/com/misgastos/licencia/CodigoSoporte.java) | Licencia | Código de soporte: solicitud corta con dígito de control, verificación Ed25519 del código de desbloqueo con la llave de licencias o de emergencia, un solo uso; `Autorizacion` gastable (DEC-027) | LicenciaService |
| [LicenciaService](../../src/main/java/com/misgastos/licencia/LicenciaService.java) | Licencia | Evalúa prueba y licencia; `Resultado` trae fecha de fin (`vence`) y si hay una licencia guardada no válida; guarda la copia de la prueba también en `control_licencia` (V21) y, sin copias, cuenta desde la primera migración aplicada (DEC-021) | — |
| [ModoSoloConsulta](../../src/main/java/com/misgastos/licencia/ModoSoloConsulta.java) | Licencia | `StatementInspector` de Hibernate: con la prueba vencida y «Solo consultar» rechaza INSERT/UPDATE/DELETE salvo `auditoria_logs`, `sesiones_recordadas`, `comprobante_nomina`, `exportacion_recibo` (DEC-021) | application.properties |
| [AvisoSoloConsulta](../../src/main/java/com/misgastos/licencia/AvisoSoloConsulta.java) | Licencia | Muestra el aviso cuando una pantalla intenta guardar en solo consulta y no atrapa el error | MisGastosApplication |

## model

| Componente | Módulo | Responsabilidad | Referencias internas |
|---|---|---|---|
| [AuditoriaLog](../../src/main/java/com/misgastos/model/AuditoriaLog.java) | Auditoria | Persiste una acción auditada | Usuario, LocalDateTimeConverter |
| [Billetero](../../src/main/java/com/misgastos/model/Billetero.java) | Maquinas | Persiste monto, premios y diferencia | — |
| [Categoria](../../src/main/java/com/misgastos/model/Categoria.java) | Categorias | Clasifica conceptos de gasto | Subcategoria |
| [ClaveParametro](../../src/main/java/com/misgastos/model/ClaveParametro.java) · enum | Nomina | Enumera claves y límites de nómina; PCT_INCAPACIDAD_COMUN en centésimas de % (DEC-019) | — |
| [Cliente](../../src/main/java/com/misgastos/model/Cliente.java) | Clientes | Persiste la ficha y su clave textual | — |
| [ComprobanteNomina](../../src/main/java/com/misgastos/model/ComprobanteNomina.java) | Nomina | Persiste folio de empleado y quincena | Empleado |
| [Descanso](../../src/main/java/com/misgastos/model/Descanso.java) | Turnos | Persiste un descanso por día | Empleado |
| [DiaSemanaEs](../../src/main/java/com/misgastos/model/DiaSemanaEs.java) · enum | Turnos | Enumera días de la semana | — |
| [Empleado](../../src/main/java/com/misgastos/model/Empleado.java) | Empleados | Persiste la ficha y vigencia laboral; tipo de salario y adicional (V20) | — |
| [EncargadaSemana](../../src/main/java/com/misgastos/model/EncargadaSemana.java) | Turnos | Vincula responsable, semana y turno | EncargadaSemanaId, Turno, Empleado |
| [EncargadaSemanaId](../../src/main/java/com/misgastos/model/EncargadaSemanaId.java) | Turnos | Define la clave compuesta semanal | EncargadaSemana |
| [ExportacionRecibo](../../src/main/java/com/misgastos/model/ExportacionRecibo.java) | Nomina | Persiste el evento de exportación | ComprobanteNomina, LocalDateTimeConverter |
| [Festivo](../../src/main/java/com/misgastos/model/Festivo.java) | Turnos | Persiste una fecha festiva | — |
| [FilaContador](../../src/main/java/com/misgastos/model/FilaContador.java) · record | Lecturas | Proyecta lectura, diferencia y total | Lectura |
| [Gasto](../../src/main/java/com/misgastos/model/Gasto.java) | Gastos | Persiste importe, clasificación y estado | Usuario, Categoria, Subcategoria |
| [HoraCortaConverter](../../src/main/java/com/misgastos/model/HoraCortaConverter.java) | Persistencia | Convierte horas HH:mm | — |
| [HorarioEspecial](../../src/main/java/com/misgastos/model/HorarioEspecial.java) | Turnos | Mantiene horas por turno y tipo de día | TipoDiaHorario, HoraCortaConverter |
| [Lectura](../../src/main/java/com/misgastos/model/Lectura.java) | Lecturas | Persiste fecha, período y contadores | Maquina |
| [LocalDateConverter](../../src/main/java/com/misgastos/model/LocalDateConverter.java) | Persistencia | Convierte fechas ISO | — |
| [LocalDateTimeConverter](../../src/main/java/com/misgastos/model/LocalDateTimeConverter.java) | Persistencia | Convierte fecha y hora con milisegundos | — |
| [LocalTimeConverter](../../src/main/java/com/misgastos/model/LocalTimeConverter.java) | Persistencia | Convierte horas con segundos | — |
| [Maquina](../../src/main/java/com/misgastos/model/Maquina.java) | Maquinas | Persiste código, denominación y vigencia | — |
| [Novedad](../../src/main/java/com/misgastos/model/Novedad.java) | Nomina | Persiste una incidencia de personal | Empleado, Usuario, LocalDateTimeConverter |
| [ParametroNomina](../../src/main/java/com/misgastos/model/ParametroNomina.java) | Nomina | Persiste clave, valor y vigencia | ClaveParametro |
| [PreferenciaEmpleado](../../src/main/java/com/misgastos/model/PreferenciaEmpleado.java) | Turnos | Persiste un día preferido por empleado | DiaSemanaEs |
| [PresupuestoCategoria](../../src/main/java/com/misgastos/model/PresupuestoCategoria.java) | Presupuestos | Persiste el tope por categoría | — |
| [Programacion](../../src/main/java/com/misgastos/model/Programacion.java) | Turnos | Vincula empleado, turno, fecha y horas reales | Turno, Empleado, HoraCortaConverter |
| [Rol](../../src/main/java/com/misgastos/model/Rol.java) · enum | Seguridad | Enumera perfiles de acceso | Usuario |
| [SesionRecordada](../../src/main/java/com/misgastos/model/SesionRecordada.java) | Seguridad | Persiste la vigencia de sesión | — |
| [Subcategoria](../../src/main/java/com/misgastos/model/Subcategoria.java) | Categorias | Detalla una categoría | Categoria |
| [TipoDiaHorario](../../src/main/java/com/misgastos/model/TipoDiaHorario.java) · enum | Turnos | Clasifica día normal, sábado o dominical/festivo | — |
| [TipoNovedad](../../src/main/java/com/misgastos/model/TipoNovedad.java) · enum | Nomina | Enumera novedades del personal; INCAPACIDAD_LABORAL y `impideTrabajar` (DEC-019) | — |
| [TipoSalario](../../src/main/java/com/misgastos/model/TipoSalario.java) | Nomina | Enum FIJO, MINIMO y MINIMO_MAS_ADICIONAL con su texto para la pantalla (DEC-020) | — |
| [Turno](../../src/main/java/com/misgastos/model/Turno.java) | Turnos | Persiste horario base y cupos | HoraCortaConverter |
| [Usuario](../../src/main/java/com/misgastos/model/Usuario.java) | Seguridad | Persiste una cuenta y sus permisos | — |
| [Ventana](../../src/main/java/com/misgastos/model/Ventana.java) · enum | Infra | Enumera pantallas, rutas y permisos; incluye el permiso de acción MODIFICAR_QUINCENAS, sin pantalla (`esPantalla`) | — |

## repository

| Componente | Módulo | Responsabilidad | Referencias internas |
|---|---|---|---|
| [AuditoriaLogRepository](../../src/main/java/com/misgastos/repository/AuditoriaLogRepository.java) · interfaz | Auditoria | Consulta y persiste AuditoriaLog | AuditoriaLog |
| [BilleteroRepository](../../src/main/java/com/misgastos/repository/BilleteroRepository.java) · interfaz | Maquinas | Consulta y persiste Billetero | Billetero |
| [CategoriaRepository](../../src/main/java/com/misgastos/repository/CategoriaRepository.java) · interfaz | Categorias | Consulta y persiste Categoria | Categoria |
| [ClienteRepository](../../src/main/java/com/misgastos/repository/ClienteRepository.java) · interfaz | Clientes | Consulta y persiste Cliente | Cliente |
| [ComprobanteNominaRepository](../../src/main/java/com/misgastos/repository/ComprobanteNominaRepository.java) · interfaz | Nomina | Consulta y persiste ComprobanteNomina | ComprobanteNomina |
| [DescansoRepository](../../src/main/java/com/misgastos/repository/DescansoRepository.java) · interfaz | Turnos | Consulta y persiste Descanso | Descanso |
| [EmpleadoRepository](../../src/main/java/com/misgastos/repository/EmpleadoRepository.java) · interfaz | Empleados | Consulta y persiste Empleado | Empleado |
| [EncargadaSemanaRepository](../../src/main/java/com/misgastos/repository/EncargadaSemanaRepository.java) · interfaz | Turnos | Consulta y persiste EncargadaSemana | EncargadaSemana, EncargadaSemanaId |
| [ExportacionReciboRepository](../../src/main/java/com/misgastos/repository/ExportacionReciboRepository.java) · interfaz | Nomina | Consulta y persiste ExportacionRecibo | ExportacionRecibo |
| [FestivoRepository](../../src/main/java/com/misgastos/repository/FestivoRepository.java) · interfaz | Turnos | Consulta y persiste Festivo | Festivo |
| [GastoRepository](../../src/main/java/com/misgastos/repository/GastoRepository.java) · interfaz | Gastos | Consulta y persiste Gasto | Gasto |
| [HorarioEspecialRepository](../../src/main/java/com/misgastos/repository/HorarioEspecialRepository.java) · interfaz | Turnos | Consulta y persiste HorarioEspecial | HorarioEspecial |
| [LecturaRepository](../../src/main/java/com/misgastos/repository/LecturaRepository.java) · interfaz | Lecturas | Consulta y persiste Lectura; `validasDeTodasLasMaquinas` trae las válidas de todas las máquinas en una consulta (DEC-038) | Lectura |
| [MaquinaRepository](../../src/main/java/com/misgastos/repository/MaquinaRepository.java) · interfaz | Maquinas | Consulta y persiste Maquina | Maquina |
| [NovedadRepository](../../src/main/java/com/misgastos/repository/NovedadRepository.java) · interfaz | Nomina | Consulta y persiste Novedad | Novedad |
| [ParametroNominaRepository](../../src/main/java/com/misgastos/repository/ParametroNominaRepository.java) · interfaz | Nomina | Consulta y persiste ParametroNomina | ParametroNomina |
| [PreferenciaEmpleadoRepository](../../src/main/java/com/misgastos/repository/PreferenciaEmpleadoRepository.java) · interfaz | Turnos | Consulta y persiste PreferenciaEmpleado | PreferenciaEmpleado |
| [PresupuestoCategoriaRepository](../../src/main/java/com/misgastos/repository/PresupuestoCategoriaRepository.java) · interfaz | Presupuestos | Consulta y persiste PresupuestoCategoria | PresupuestoCategoria |
| [ProgramacionRepository](../../src/main/java/com/misgastos/repository/ProgramacionRepository.java) · interfaz | Turnos | Consulta y persiste Programacion | Programacion |
| [SesionRecordadaRepository](../../src/main/java/com/misgastos/repository/SesionRecordadaRepository.java) · interfaz | Seguridad | Consulta y persiste SesionRecordada; `borrarSinHuella` descarta las sesiones anteriores a DEC-026 | SesionRecordada |
| [SubcategoriaRepository](../../src/main/java/com/misgastos/repository/SubcategoriaRepository.java) · interfaz | Categorias | Consulta y persiste Subcategoria | Subcategoria |
| [TurnoRepository](../../src/main/java/com/misgastos/repository/TurnoRepository.java) · interfaz | Turnos | Consulta y persiste Turno | Turno |
| [UsuarioRepository](../../src/main/java/com/misgastos/repository/UsuarioRepository.java) · interfaz | Seguridad | Consulta y persiste Usuario | Usuario |

## service

| Componente | Módulo | Responsabilidad | Referencias internas |
|---|---|---|---|
| [AuditoriaService](../../src/main/java/com/misgastos/service/AuditoriaService.java) | Auditoria | Registra y consulta cambios | AuditoriaLog, Usuario, AuditoriaLogRepository, UsuarioRepository |
| [BilleteroService](../../src/main/java/com/misgastos/service/BilleteroService.java) | Maquinas | Administra billeteros y sus acumulados | Billetero, BilleteroRepository |
| [BilleterosImportService](../../src/main/java/com/misgastos/service/BilleterosImportService.java) | Maquinas | Previsualiza y aplica importación de billeteros | Billetero, BilleteroRepository, Diseno, AuditoriaService |
| [CalculadoraRecibo](../../src/main/java/com/misgastos/service/CalculadoraRecibo.java) | Nomina | Liquida devengados, deducciones y neto; paga aparte incapacidad (común al porcentaje con piso del mínimo diario, laboral al 100 %) y vacaciones al 100 % (`valorIncapacidad`, DEC-019) | — |
| [CategoriaService](../../src/main/java/com/misgastos/service/CategoriaService.java) | Categorias | Mantiene categorías y subcategorías | Categoria, Subcategoria, CategoriaRepository, SubcategoriaRepository |
| [ClienteExcelService](../../src/main/java/com/misgastos/service/ClienteExcelService.java) | Clientes | Genera Excel de fichas de clientes | ExcelEstilo, HojaExcel |
| [ClienteImportService](../../src/main/java/com/misgastos/service/ClienteImportService.java) | Clientes | Previsualiza y aplica importación de clientes | Cliente, ClienteRepository |
| [ClienteInformeService](../../src/main/java/com/misgastos/service/ClienteInformeService.java) | Clientes | Agrega importes de beneficios por cliente | Cliente, Gasto, ClienteRepository, Diseno, ExcelEstilo, HojaExcel, PdfEstilo, GastoService |
| [ClienteMovimientoService](../../src/main/java/com/misgastos/service/ClienteMovimientoService.java) | Clientes | Cuenta movimientos por cliente | Gasto, GastoService |
| [ClienteService](../../src/main/java/com/misgastos/service/ClienteService.java) | Clientes | Mantiene fichas y propaga correcciones; `listarTodos` y `eliminar` para la pantalla Clientes; dependencias por constructor desde 2026-12-11 (`EntityManager` sigue por `@PersistenceContext`) | Cliente, ClienteRepository, AuditoriaService |
| [ComprobanteNominaService](../../src/main/java/com/misgastos/service/ComprobanteNominaService.java) | Nomina | Asigna consecutivos y audita exportaciones | ComprobanteNomina, Empleado, ExportacionRecibo, ComprobanteNominaRepository, ExportacionReciboRepository, AuditoriaService |
| [ImpactoNominaService](../../src/main/java/com/misgastos/service/ImpactoNominaService.java) | Nomina | Valor neto de los recibos antes y después de un cambio en una quincena terminada: ensaya el cambio en una transacción que siempre se deshace (`simular`) y anota el resultado (`registrar`, acción VALOR_NOMINA_CAMBIADO); consulta el permiso (`puedeGuardar`) y anota los intentos sin permiso (`registrarBloqueo`, QUINCENA_TERMINADA_SIN_PERMISO); `copiarAntesDeGuardar` y `registrar(…, copia)` anotan la copia previa (DEC-022) | ReciboService, AuditoriaService, PlatformTransactionManager, EntityManager |
| [CopiaBaseDatos](../../src/main/java/com/misgastos/service/CopiaBaseDatos.java) | Respaldos | Copia la base con SQLite y la verifica; valida copias a importar, incluida su versión de esquema; consolida el `-wal` antes de reemplazar (DEC-009) | — |
| [CopiaAntesDeCambioService](../../src/main/java/com/misgastos/service/CopiaAntesDeCambioService.java) | Respaldos | Copia verificada de la base en `respaldos/antes-de-cambiar-quincena_<fecha_hora>.db` antes de guardar en una quincena terminada; conserva las 10 últimas (DEC-022) | CopiaBaseDatos, DataSource |
| [ConsultaExcelService](../../src/main/java/com/misgastos/service/ConsultaExcelService.java) | Reportes | Exporta el detalle de totales | Gasto, ConsultaTotalesService |
| [ConsultaTotalesService](../../src/main/java/com/misgastos/service/ConsultaTotalesService.java) | Reportes | Calcula totales y desgloses sobre el mismo detalle | Categoria, Gasto, Subcategoria, Usuario, ProductoNormalizador |
| [ContadoresExportService](../../src/main/java/com/misgastos/service/ContadoresExportService.java) | Lecturas | Exporta lecturas a Excel | Lectura, Maquina, ExcelEstilo, MaquinaService, LecturaService |
| [ContadoresImportService](../../src/main/java/com/misgastos/service/ContadoresImportService.java) | Lecturas | Valida secuencias y aplica lecturas | Lectura, Maquina, MaquinaRepository, LecturaService, AuditoriaService |
| [ContadoresInformeService](../../src/main/java/com/misgastos/service/ContadoresInformeService.java) | Lecturas | Agrega lecturas y utilidad por máquina; Casino usa `utilidadesPorMaquina` (DEC-038) | FilaContador, Lectura, Maquina, Diseno, ExcelEstilo, HojaExcel, PdfEstilo, LecturaService |
| [CorreccionDatosService](../../src/main/java/com/misgastos/service/CorreccionDatosService.java) | Clientes | Corrige datos históricos por lotes | AuditoriaService |
| [EmpleadoService](../../src/main/java/com/misgastos/service/EmpleadoService.java) | Empleados | Gestiona fichas, vigencias e historial; `actualizarDatosNomina` guarda y valida tipo de salario y adicional (la firma anterior no los cambia) | Empleado, DescansoRepository, EmpleadoRepository, EncargadaSemanaRepository, NovedadRepository, ProgramacionRepository, AuditoriaService |
| [EmpresaDatos](../../src/main/java/com/misgastos/service/EmpresaDatos.java) | Reportes | Proporciona cabecera documental | — |
| [FestivoService](../../src/main/java/com/misgastos/service/FestivoService.java) | Turnos | Mantiene el calendario festivo | Festivo, FestivoRepository, AuditoriaService |
| [GastoService](../../src/main/java/com/misgastos/service/GastoService.java) | Gastos | Registra, valoriza y restaura gastos | Gasto, Usuario, Categoria, Subcategoria, GastoRepository, UsuarioRepository, CategoriaRepository, SubcategoriaRepository |
| [HorarioEspecialService](../../src/main/java/com/misgastos/service/HorarioEspecialService.java) | Turnos | Resuelve el horario especial o base | HorarioEspecial, TipoDiaHorario, Turno, HorarioEspecialRepository, TurnoService, AuditoriaService |
| [HorasQuincenaService](../../src/main/java/com/misgastos/service/HorasQuincenaService.java) | Nomina | Clasifica minutos y extras por empleado; no cuenta los turnos de días con incapacidad, permiso, vacaciones o falta (`sinDiasConNovedad`, DEC-004 A) | ClaveParametro, Descanso, Empleado, Programacion, DescansoRepository, ProgramacionRepository, FestivoService, EmpleadoService |
| [HorasCambiadasService](../../src/main/java/com/misgastos/service/HorasCambiadasService.java) | Nomina | Reporte de horas cambiadas (solo lectura): compara cada fila con `horarioDelDia` y toma quién, cuándo y el motivo de la última edición EDITAR_HORAS_DIA que dejó esas horas; los días con novedad que impide trabajar no salen | ProgramacionRepository, NovedadRepository, HorarioEspecialService, FestivoService, AuditoriaService |
| [InformeGestionService](../../src/main/java/com/misgastos/service/InformeGestionService.java) | Reportes | Concilia operación y gastos | Gasto, Maquina, ContadoresInformeService, PromedioService, Diseno, ExcelEstilo, HojaExcel, GastoService |
| [InformeService](../../src/main/java/com/misgastos/service/InformeService.java) | Reportes | Agrega gastos y genera informes; `GastoService` por constructor desde 2026-12-11 | Gasto, ExcelEstilo, HojaExcel, Diseno, PdfEstilo, GastoService |
| [LecturaService](../../src/main/java/com/misgastos/service/LecturaService.java) | Lecturas | Valida lecturas, ciclos y deltas; `filas(null, …)` y `utilidadesPorMaquina` leen todas las máquinas con una consulta (DEC-038); `editarConDenominacion` guarda el diálogo «Editar lectura» en una sola transacción (DEC-039) | FilaContador, Lectura, Maquina, LecturaRepository, MaquinaRepository, AuditoriaService |
| [LecturasBorradoService](../../src/main/java/com/misgastos/service/LecturasBorradoService.java) | Lecturas | Elimina lecturas seleccionadas por lotes | Lectura, LecturaRepository, AuditoriaService |
| [MaquinaExportService](../../src/main/java/com/misgastos/service/MaquinaExportService.java) | Maquinas | Exporta máquinas y lecturas | Lectura, Maquina, ExcelEstilo, LecturaService |
| [MaquinaImportService](../../src/main/java/com/misgastos/service/MaquinaImportService.java) | Maquinas | Analiza y aplica importación de máquinas | MaquinaRepository, MaquinaService |
| [MaquinaService](../../src/main/java/com/misgastos/service/MaquinaService.java) | Maquinas | Mantiene el inventario de máquinas | Maquina, MaquinaRepository, LecturaService, AuditoriaService |
| [NovedadService](../../src/main/java/com/misgastos/service/NovedadService.java) | Nomina | Administra novedades por rango | Empleado, Novedad, TipoNovedad, Usuario, EmpleadoRepository, NovedadRepository, UsuarioRepository, AuditoriaService |
| [NovedadesQuincena](../../src/main/java/com/misgastos/service/NovedadesQuincena.java) | Nomina | Deduplica días descontados y produce observaciones; días sin trabajo por persona (`diasSinTrabajo`) | Novedad, TipoNovedad |
| [ParametroNominaService](../../src/main/java/com/misgastos/service/ParametroNominaService.java) | Nomina | Mantiene parámetros por vigencia; valor vigente con valor por defecto (`valorVigenteODefecto`) | ClaveParametro, ParametroNomina, ParametroNominaRepository, AuditoriaService |
| [PreferenciaService](../../src/main/java/com/misgastos/service/PreferenciaService.java) | Turnos | Mantiene preferencias de descanso | DiaSemanaEs, Empleado, PreferenciaEmpleado, EmpleadoRepository, PreferenciaEmpleadoRepository, AuditoriaService |
| [PresupuestoService](../../src/main/java/com/misgastos/service/PresupuestoService.java) | Presupuestos | Calcula consumo, límites y alertas | Categoria, Gasto, PresupuestoCategoria, CategoriaRepository, PresupuestoCategoriaRepository, GastoService, AuditoriaService |
| [ProgramacionService](../../src/main/java/com/misgastos/service/ProgramacionService.java) | Turnos | Propone, valida y guarda semanas; historial y aviso de balance T1/T2 (`historialTurnos`, `avisosDesbalance`, DEC-029); al copiar, encargadas y rotativos alternan turno y se excluyen retiros y el domingo libre rota según el historial; actualiza el horario de un turno en un rango; edita un solo día sobre la semana guardada (`semanaConDia`, `guardarDia`); arma el aviso de quincenas ya terminadas (`avisoQuincenasCerradas`, `finesQuincenasCerradas`, `nombreQuincena`) (`previsualizarRecalculoTurno`, `recalcularHorasTurno`) (`copiarDeAnterior`, `agregarRotativosNuevos`, `rotarDomingo`); regla de días de recaudo (`esDiaRecaudo`) | Descanso, DiaSemanaEs, Empleado, EncargadaSemana, Festivo, Programacion, Turno, DescansoRepository |
| [PromedioService](../../src/main/java/com/misgastos/service/PromedioService.java) | Lecturas | Consolida acumulados por mes | FilaContador, Lectura, LecturaService |
| [ReciboExportacionService](../../src/main/java/com/misgastos/service/ReciboExportacionService.java) | Nomina | Selecciona quincenas y prepara recibos | ComprobanteNomina, Empleado, HorasQuincenaService, ReciboService, Diseno, ComprobanteNominaService |
| [ReciboService](../../src/main/java/com/misgastos/service/ReciboService.java) | Nomina | Ensambla entradas y liquida la quincena; días de incapacidad y vacaciones pagados aparte, máximo 15 por quincena (`diasPagadosAparte`); `salarioMensual` aplica el tipo de salario con el mínimo vigente de la quincena (NOM-012) | ClaveParametro, Empleado, CalculadoraRecibo, HorasQuincenaService, NovedadesQuincena, NovedadService, ParametroNominaService |
| [RepartoTurnosService](../../src/main/java/com/misgastos/service/RepartoTurnosService.java) | Turnos | Indicador de reparto parejo (solo lectura): cuenta por persona turnos, domingos, festivos, horas y último domingo libre (hasta un año atrás); los días con novedad que impide trabajar no cuentan | ProgramacionRepository, DescansoRepository, NovedadRepository, FestivoService, EmpleadoService |
| [ReporteBilleteroService](../../src/main/java/com/misgastos/service/ReporteBilleteroService.java) | Reportes | Agrega diferencias, gastos y utilidad | Billetero, BilleteroRepository, GastoRepository |
| [ReporteService](../../src/main/java/com/misgastos/service/ReporteService.java) | Reportes | Exporta listados de gastos | Gasto, Diseno, ExcelEstilo, HojaExcel, PdfEstilo, GastoService |
| [SesionActual](../../src/main/java/com/misgastos/service/SesionActual.java) | Seguridad | Conserva el usuario de la sesión y lo pasa al registro (ContextoLog) | ContextoLog |
| [RespaldoCifrado](../../src/main/java/com/misgastos/service/RespaldoCifrado.java) | Respaldos | Cifra y descifra el respaldo exportado (AES-256-GCM, PBKDF2 600 000, gzip) y propone contraseñas de cuatro palabras y cuatro dígitos (DEC-028) | — |
| [RevisionSeguridadArranque](../../src/main/java/com/misgastos/service/RevisionSeguridadArranque.java) | Seguridad | Al terminar el arranque limpia sesiones recordadas y avisa si la carpeta de datos la leen cuentas ajenas (DEC-026) | SesionRecordadaService, PermisosCarpeta |
| [SesionRecordadaService](../../src/main/java/com/misgastos/service/SesionRecordadaService.java) | Seguridad | Gestiona el recuerdo, la caducidad y la revocación de sesión; guarda en la base solo la huella de la llave y limpia al arrancar (`limpiarAlArrancar`, DEC-026) | SesionRecordada, SesionRecordadaRepository |
| [TurnoService](../../src/main/java/com/misgastos/service/TurnoService.java) | Turnos | Mantiene turnos, cupos, refuerzo de recaudo y vigencia | Turno, EncargadaSemanaRepository, ProgramacionRepository, TurnoRepository, AuditoriaService |
| [TurnosBorradoService](../../src/main/java/com/misgastos/service/TurnosBorradoService.java) | Turnos | Borra programación del período | Descanso, EncargadaSemana, Programacion, DescansoRepository, EncargadaSemanaRepository, ProgramacionRepository, AuditoriaService |
| [TurnosExportService](../../src/main/java/com/misgastos/service/TurnosExportService.java) | Turnos | Exporta la grilla a Excel | Empleado, Programacion, ProgramacionService, ExcelEstilo |
| [CalendarioExportService](../../src/main/java/com/misgastos/service/CalendarioExportService.java) | Turnos | Arma el calendario del mes como lo muestra la pantalla y lo guarda en PDF; no escribe si el mes está vacío | CalendarioPdf, EmpleadoService, ProgramacionService, TurnoService |
| [TurnosImportService](../../src/main/java/com/misgastos/service/TurnosImportService.java) | Turnos | Previsualiza y aplica celdas Excel | Empleado, Turno, ProgramacionService, Programacion, EmpleadoService, TurnoService, AuditoriaService |
| [TurnosRespaldoService](../../src/main/java/com/misgastos/service/TurnosRespaldoService.java) | Turnos | Respalda la programación | TurnosExportService |
| [UsuarioService](../../src/main/java/com/misgastos/service/UsuarioService.java) | Seguridad | Autentica y administra cuentas; acceso y restablecimiento con código de soporte (`entrarConSoporte`, `restablecerConSoporte`, DEC-027); revoca sesiones recordadas al desactivar, cambiar contraseña o eliminar; revisa si la sesión puede modificar quincenas terminadas (`puedeModificarQuincenasTerminadas`) | Usuario, Rol, UsuarioRepository, Ventana, AuditoriaService, SesionRecordadaService |

## service.diseno

| Componente | Módulo | Responsabilidad | Referencias internas |
|---|---|---|---|
| [Diseno](../../src/main/java/com/misgastos/service/diseno/Diseno.java) | Reportes | Concentra formatos compartidos, la paleta de los informes y la de marca de las exportaciones (`MEDIANOCHE`, `MARCA`, `CIAN`, `AZUL_PROFUNDO`…), el lema `LEMA` y `esDinero` | — |
| [ExcelEstilo](../../src/main/java/com/misgastos/service/diseno/ExcelEstilo.java) | Reportes | Define estilos de celdas: franja de marca azul noche (`banda`, `fuenteLema`, `lineaMarca` índigo), encabezado azul noche, filas alternas, totales e indicadores en celdas suaves con raya índigo a la izquierda de la etiqueta (`Rol.INDICADOR`, `Rol.INDICADOR_DINERO`, DEC-035) | — |
| [HojaExcel](../../src/main/java/com/misgastos/service/diseno/HojaExcel.java) | Reportes | Construye hojas y tablas; `titulo` pone primero la franja «ExpenseFlow · nombre del informe» combinada a lo ancho de la tabla, y los `indicador*` usan celdas de color sin pintar el resto de la fila (la etiqueta no ensancha la columna más de 14 caracteres; pasa a dos líneas); `configurarImpresion` deja cualquier hoja en Carta, ajustada al ancho, con márgenes y pie | ExcelEstilo |
| [InformeGastosPdf](../../src/main/java/com/misgastos/service/diseno/InformeGastosPdf.java) | Reportes | Genera un PDF específico de gastos | Gasto |
| [Resumen](../../src/main/java/com/misgastos/service/diseno/Resumen.java) | Reportes | Arma la frase de resumen de los PDF: `gastos` (registros, total y grupo con más gasto), `mayor` y `cantidad` (singular o plural), DEC-035 | Diseno |
| [PdfEstilo](../../src/main/java/com/misgastos/service/diseno/PdfEstilo.java) | Reportes | Define elementos visuales PDF (DEC-035): barra azul noche con «ExpenseFlow · informe» y «Página N de T»; título con línea índigo; `resumen` (frase destacada); secciones subrayadas; indicadores en tarjetas planas con raya índigo; tabla con encabezado azul noche y filas `GRUPO`, `SUBTOTAL` y `TOTAL`; pie con marca, lema y fecha (se dibujan al cerrar, `dibujarEncabezadosYPies`); `repartirColumnas` calcula el ancho de cada columna según su contenido al `agregar` la tabla | — |
| [CalendarioPdf](../../src/main/java/com/misgastos/service/diseno/CalendarioPdf.java) | Turnos | Dibuja el calendario del mes en blanco y negro con el estilo del comprobante: encabezado, resumen, cuadrícula lunes–domingo y leyenda, en carta horizontal | Diseno, PdfEstilo |
| [ReciboPdf](../../src/main/java/com/misgastos/service/diseno/ReciboPdf.java) | Reportes | Maqueta y emite recibos; líneas Incapacidad y Vacaciones | CalculadoraRecibo, EmpresaDatos, HorasQuincenaService, ReciboExportacionService, ReciboService |

## util

| Componente | Módulo | Responsabilidad | Referencias internas |
|---|---|---|---|
| [Avisos](../../src/main/java/com/misgastos/util/Avisos.java) | Infra | Aviso simple (tipo, título, sin cabecera, mensaje) y confirmación Aceptar/Cancelar; lo usan 16 helpers de 14 controladores que antes repetían ese código | — |
| [CopiarTabla](../../src/main/java/com/misgastos/util/CopiarTabla.java) | Infra | Copia tablas al portapapeles | — |
| [FestivosColombia](../../src/main/java/com/misgastos/util/FestivosColombia.java) | Turnos | Calcula festivos utilizados por turnos | — |
| [FiltroExcel](../../src/main/java/com/misgastos/util/FiltroExcel.java) | Infra | Filtra tablas al estilo Excel | — |
| [Formatos](../../src/main/java/com/misgastos/util/Formatos.java) | Infra | Formatos comunes de fecha y hora (`FECHA` dd/MM/yyyy, `HORA` HH:mm, `FECHA_HORA`) que antes se repetían en 35 clases; mismo resultado | — |
| [GastoDialogos](../../src/main/java/com/misgastos/util/GastoDialogos.java) | Gastos | Comparte diálogos de edición | Categoria, Gasto, Subcategoria, CategoriaService, GastoService |
| [ProductoNormalizador](../../src/main/java/com/misgastos/util/ProductoNormalizador.java) | Gastos | Construye claves equivalentes de producto | — |
| [ProductoNuevoResult](../../src/main/java/com/misgastos/util/ProductoNuevoResult.java) | Gastos | Transporta un resultado de alta | Categoria, Subcategoria |
| [SceneManager](../../src/main/java/com/misgastos/util/SceneManager.java) | Infra | Carga escenas FXML y aplica estilos | — |
| [NombreArchivo](../../src/main/java/com/misgastos/util/NombreArchivo.java) | Infra | Nombre de las exportaciones «Tipo - filtro - período» sin emojis ni caracteres prohibidos (`armar`, `limpiar`, `periodo`, `mesAnio`); `elegir` abre «Guardar como» en la última carpeta usada (o el Escritorio) y propone «nombre (2)» si ya existe. DEC-023 | InformesController, ListaGastosController, ConsultaTotalesController, ClientesController, CalendarioTurnosController, GestionMaquinasController, ReportesBilleterosController |
| [PeriodoInforme](../../src/main/java/com/misgastos/util/PeriodoInforme.java) | Reportes | Periodo anterior, actual y siguiente para la botonera de Informes: rangos que empiezan el día 1 por meses completos, otros rangos por días, anual por años (`mover`, `actual`, `empiezaElDiaUno`, DEC-032, DEC-036). |
| [AvisosConEstilo](../../src/main/java/com/misgastos/util/AvisosConEstilo.java) | UI | Estilo común de los avisos `Alert`: franja y círculo por tipo, título, texto completo y botón «Eliminar» en rojo en confirmaciones de borrar (`preparar`, DEC-033). |
| [AvisoExportacion](../../src/main/java/com/misgastos/util/AvisoExportacion.java) | Infra | Aviso común al terminar una exportación: qué se exportó, nombre, carpeta y tamaño del archivo, con «Abrir archivo», «Abrir carpeta» y «Cerrar». DEC-023 | Los mismos controladores |
| [PantallaCarga](../../src/main/java/com/misgastos/util/PantallaCarga.java) | Infra | Pantalla de carga del arranque (DEC-023): barra con el progreso real (`etapa`), cursor dibujado que la jala y cierre animado con ✓ (`cerrar(alTerminar)`, que avisa cuando la ventana ya se cerró, con cierre de seguridad a los 4 s); en etapas largas la barra sigue avanzando despacio; `cerrarYa` cierra sin animación si el arranque falla. Solo aspecto | MisGastosApplication |
| [tokens.css](../../src/main/resources/css/tokens.css) | Infra | Colores del sistema de diseño (looked-up colors en `.root`): marca, estados, superficies, menú, texto y turnos. `styles.css` lo importa al inicio (DEC-023). Solo aspecto | — |
| [EstilosVentanas](../../src/main/java/com/misgastos/util/EstilosVentanas.java) | Infra | Al arrancar escucha `Window.getWindows()` y añade `styles.css` y el icono a cada ventana nueva (avisos, diálogos y modales) que no los tenga. Solo aspecto | —; aplica `AvisosConEstilo` a cada aviso al mostrarse (DEC-033) |
| [Iconos](../../src/main/java/com/misgastos/util/Iconos.java) | Infra | Crea iconos dibujados con las clases CSS `icono-*` (en lugar de emoji) y botones con icono; `botonSoloIcono` añade texto de ayuda; los botones no se encogen por debajo de su texto | — |
| [ColoresTurno](../../src/main/java/com/misgastos/util/ColoresTurno.java) | Turnos | Asigna a cada turno su par de colores (fondo, texto) como colores con nombre de styles.css (`-turno-1-fondo`…); lo usan el calendario y Programar semana | Turno |
| [CampoPesos](../../src/main/java/com/misgastos/util/CampoPesos.java) | Infra | Formato de pesos con punto de miles mientras se escribe (salario y adicional del empleado) mediante `TextFormatter`: conserva el cursor y borra el dígito junto al punto | — |
| [SeleccionProductoNueva](../../src/main/java/com/misgastos/util/SeleccionProductoNueva.java) | Gastos | Transporta la clasificación elegida | Categoria, Subcategoria |
| [SelectorFecha](../../src/main/java/com/misgastos/util/SelectorFecha.java) | Infra | Unifica controles de fecha | — |

## FXML → controlador → servicio → datos

| FXML | Controlador | Servicios y rutas auxiliares directas | Repositorios directos o alcanzados mediante servicios |
|---|---|---|---|
| [buscar-editar-gastos.fxml](../../src/main/resources/fxml/buscar-editar-gastos.fxml#L10) | BuscarEditarGastosController | CategoriaService, GastoService | CategoriaRepository, SubcategoriaRepository, GastoRepository, UsuarioRepository, ClienteRepository, AuditoriaLogRepository |
| [calendario-turnos.fxml](../../src/main/resources/fxml/calendario-turnos.fxml#L8) | CalendarioTurnosController | EmpleadoService, ProgramacionService, TurnoService, TurnosBorradoService, TurnosImportService, TurnosRespaldoService, NovedadService, TurnosExportService | DescansoRepository, EmpleadoRepository, EncargadaSemanaRepository, NovedadRepository, ProgramacionRepository, AuditoriaLogRepository, UsuarioRepository, FestivoRepository, TurnoRepository, HorarioEspecialRepository, PreferenciaEmpleadoRepository |
| [clientes.fxml](../../src/main/resources/fxml/clientes.fxml#L10) | ClientesController | ClienteExcelService, ClienteMovimientoService, ClienteImportService, ClienteService | ClienteRepository (directo), GastoRepository, UsuarioRepository, CategoriaRepository, SubcategoriaRepository, AuditoriaLogRepository |
| [consulta-totales.fxml](../../src/main/resources/fxml/consulta-totales.fxml#L10) | ConsultaTotalesController | ConsultaTotalesService, ConsultaExcelService, EntityManager → Gasto, Categoria, Subcategoria, Usuario | — |
| [contadores.fxml](../../src/main/resources/fxml/contadores.fxml#L10) | ContadoresController | LecturaService, MaquinaService | LecturaRepository, MaquinaRepository, AuditoriaLogRepository, UsuarioRepository |
| [corregir-datos.fxml](../../src/main/resources/fxml/corregir-datos.fxml#L9) | CorregirDatosController | CorreccionDatosService, EntityManager → gastos y clientes | AuditoriaLogRepository, UsuarioRepository |
| [dashboard.fxml](../../src/main/resources/fxml/dashboard.fxml#L16) | DashboardController | SesionRecordadaService, UsuarioService | SesionRecordadaRepository, UsuarioRepository, AuditoriaLogRepository |
| [diagnostico.fxml](../../src/main/resources/fxml/diagnostico.fxml#L10) | DiagnosticoController | LectorLogs → archivos | — |
| [gestion-billeteros.fxml](../../src/main/resources/fxml/gestion-billeteros.fxml#L10) | GestionBilleterosController | BilleteroService, BilleterosImportService | BilleteroRepository, AuditoriaLogRepository, UsuarioRepository |
| [gestion-maquinas.fxml](../../src/main/resources/fxml/gestion-maquinas.fxml#L10) | GestionMaquinasController | LecturaService, MaquinaService, MaquinaImportService, MaquinaExportService | LecturaRepository, MaquinaRepository, AuditoriaLogRepository, UsuarioRepository |
| [gestion-turnos.fxml](../../src/main/resources/fxml/gestion-turnos.fxml#L10) | GestionTurnosController | EmpleadoService, TurnoService, NovedadService, FestivoService, HorarioEspecialService | DescansoRepository, EmpleadoRepository, EncargadaSemanaRepository, NovedadRepository, ProgramacionRepository, AuditoriaLogRepository, UsuarioRepository, TurnoRepository, FestivoRepository, HorarioEspecialRepository |
| [gestion-usuarios.fxml](../../src/main/resources/fxml/gestion-usuarios.fxml#L9) | GestionUsuariosController | UsuarioService | UsuarioRepository, AuditoriaLogRepository |
| [horas-quincena.fxml](../../src/main/resources/fxml/horas-quincena.fxml#L9) | HorasQuincenaController | HorasQuincenaService, NovedadService | DescansoRepository, ProgramacionRepository, FestivoRepository, EmpleadoRepository, EncargadaSemanaRepository, NovedadRepository, ParametroNominaRepository, UsuarioRepository, AuditoriaLogRepository |
| [informes.fxml](../../src/main/resources/fxml/informes.fxml#L10) | InformesController | CategoriaService, ClienteInformeService, GastoService, InformeService, ContadoresInformeService, InformeGestionService | CategoriaRepository, SubcategoriaRepository, ClienteRepository, GastoRepository, UsuarioRepository, AuditoriaLogRepository, LecturaRepository, MaquinaRepository |
| [inicio.fxml](../../src/main/resources/fxml/inicio.fxml#L25) | InicioController | GastoService, PresupuestoService | GastoRepository, UsuarioRepository, CategoriaRepository, SubcategoriaRepository, ClienteRepository, AuditoriaLogRepository, PresupuestoCategoriaRepository |
| [lista-gastos.fxml](../../src/main/resources/fxml/lista-gastos.fxml#L9) | ListaGastosController | GastoService | GastoRepository, UsuarioRepository, CategoriaRepository, SubcategoriaRepository, ClienteRepository, AuditoriaLogRepository |
| [login.fxml](../../src/main/resources/fxml/login.fxml#L12) | LoginController | SesionRecordadaService, UsuarioService, LicenciaService | SesionRecordadaRepository, UsuarioRepository, AuditoriaLogRepository |
| [modal-billetero.fxml](../../src/main/resources/fxml/modal-billetero.fxml#L9) | ModalBilleteroController | BilleteroService | BilleteroRepository |
| [modal-dia.fxml](../../src/main/resources/fxml/modal-dia.fxml#L9) | ModalDiaController | ProgramacionService | DescansoRepository, EncargadaSemanaRepository, ProgramacionRepository, FestivoRepository, EmpleadoRepository, NovedadRepository, TurnoRepository, AuditoriaLogRepository, UsuarioRepository, HorarioEspecialRepository, PreferenciaEmpleadoRepository |
| [modal-empleado.fxml](../../src/main/resources/fxml/modal-empleado.fxml#L9) | ModalEmpleadoController | EmpleadoService, PreferenciaService | DescansoRepository, EmpleadoRepository, EncargadaSemanaRepository, NovedadRepository, ProgramacionRepository, AuditoriaLogRepository, UsuarioRepository, PreferenciaEmpleadoRepository |
| [modal-exportar-recibos.fxml](../../src/main/resources/fxml/modal-exportar-recibos.fxml#L8) | ModalExportarRecibosController | ComprobanteNominaService, EmpleadoService, HorasQuincenaService, ReciboExportacionService | ComprobanteNominaRepository, ExportacionReciboRepository, AuditoriaLogRepository, UsuarioRepository, DescansoRepository, EmpleadoRepository, EncargadaSemanaRepository, NovedadRepository, ProgramacionRepository, FestivoRepository, ParametroNominaRepository |
| [modal-festivo.fxml](../../src/main/resources/fxml/modal-festivo.fxml#L9) | ModalFestivoController | FestivoService | FestivoRepository, AuditoriaLogRepository, UsuarioRepository |
| [modal-maquina.fxml](../../src/main/resources/fxml/modal-maquina.fxml#L9) | ModalMaquinaController | MaquinaService | MaquinaRepository, LecturaRepository, AuditoriaLogRepository, UsuarioRepository |
| [modal-novedad.fxml](../../src/main/resources/fxml/modal-novedad.fxml#L9) | ModalNovedadController | EmpleadoService, NovedadService | DescansoRepository, EmpleadoRepository, EncargadaSemanaRepository, NovedadRepository, ProgramacionRepository, AuditoriaLogRepository, UsuarioRepository |
| [modal-parametro-nomina.fxml](../../src/main/resources/fxml/modal-parametro-nomina.fxml#L9) | ModalParametroNominaController | ParametroNominaService | ParametroNominaRepository, AuditoriaLogRepository, UsuarioRepository |
| [modal-semana.fxml](../../src/main/resources/fxml/modal-semana.fxml#L9) | ModalSemanaController | EmpleadoService, ProgramacionService, TurnoService, NovedadService | DescansoRepository, EmpleadoRepository, EncargadaSemanaRepository, NovedadRepository, ProgramacionRepository, AuditoriaLogRepository, UsuarioRepository, FestivoRepository, TurnoRepository, HorarioEspecialRepository, PreferenciaEmpleadoRepository |
| [modal-turno.fxml](../../src/main/resources/fxml/modal-turno.fxml#L9) | ModalTurnoController | HorarioEspecialService, TurnoService | HorarioEspecialRepository, EncargadaSemanaRepository, ProgramacionRepository, TurnoRepository, AuditoriaLogRepository, UsuarioRepository |
| [nomina.fxml](../../src/main/resources/fxml/nomina.fxml#L10) | NominaController | ParametroNominaService, HorasQuincenaController y RecibosQuincenaController | ParametroNominaRepository, AuditoriaLogRepository, UsuarioRepository |
| [papelera.fxml](../../src/main/resources/fxml/papelera.fxml#L10) | PapeleraController | GastoService | GastoRepository, UsuarioRepository, CategoriaRepository, SubcategoriaRepository, ClienteRepository, AuditoriaLogRepository |
| [presupuestos.fxml](../../src/main/resources/fxml/presupuestos.fxml#L9) | PresupuestosController | PresupuestoService | CategoriaRepository, PresupuestoCategoriaRepository, GastoRepository, UsuarioRepository, SubcategoriaRepository, ClienteRepository, AuditoriaLogRepository |
| [producto-nuevo.fxml](../../src/main/resources/fxml/producto-nuevo.fxml#L3) | ProductoNuevoController | CategoriaService | CategoriaRepository, SubcategoriaRepository |
| [recibos-quincena.fxml](../../src/main/resources/fxml/recibos-quincena.fxml#L8) | RecibosQuincenaController | ReciboService | DescansoRepository, ProgramacionRepository, EmpleadoRepository, NovedadRepository, UsuarioRepository, ParametroNominaRepository |
| [registro-cambios.fxml](../../src/main/resources/fxml/registro-cambios.fxml#L9) | RegistroCambiosController | AuditoriaService, UsuarioService | AuditoriaLogRepository, UsuarioRepository |
| [registro-gasto.fxml](../../src/main/resources/fxml/registro-gasto.fxml#L11) | RegistroGastoController | CategoriaService, GastoService, UsuarioService, PresupuestoService | CategoriaRepository, SubcategoriaRepository, GastoRepository, UsuarioRepository, ClienteRepository, AuditoriaLogRepository, PresupuestoCategoriaRepository |
| [reportes-billeteros.fxml](../../src/main/resources/fxml/reportes-billeteros.fxml#L10) | ReportesBilleterosController | ReporteBilleteroService | BilleteroRepository, GastoRepository |
| [reportes.fxml](../../src/main/resources/fxml/reportes.fxml#L11) | ReportesController | ReporteService | GastoRepository, UsuarioRepository, CategoriaRepository, SubcategoriaRepository, ClienteRepository |
| [respaldo.fxml](../../src/main/resources/fxml/respaldo.fxml#L9) | RespaldoController | LicenciaService, ContadoresExportService, ContadoresImportService, LecturasBorradoService, JDBC directo para copia y validación | MaquinaRepository, LecturaRepository, AuditoriaLogRepository, UsuarioRepository |

`ImportarTurnosDialogo` y `ClaveRespaldo` construyen diálogos Java. La relación entidad–repositorio usa `<Entidad>Repository` en las 23 entidades de la [base de datos](04_BASE_DATOS.md). Las vistas `producto-nuevo.fxml` y `reportes.fxml` declaran controlador. Su ruta efectiva de carga está pendiente de confirmar.

## Tamaño de clases en fase 3

Líneas físicas: InformeService 2398, RegistroGastoController 1597, ProgramacionService 1352, ContadoresController 1273, ClientesController 985, DashboardController 939, InformesController 908, RespaldoController 905, ModalSemanaController 897, GestionTurnosController 847, CalendarioTurnosController 790, GestionMaquinasController 778, LoginController 700, ReporteBilleteroService 682 y ConsultaTotalesController 602. El tamaño orienta la lectura. La deuda de cohesión se valida por responsabilidad.
