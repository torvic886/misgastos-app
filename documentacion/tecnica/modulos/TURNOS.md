# Turnos

## Alcance y navegación

Mantener empleados, turnos, festivos y novedades. Proponer, guardar, cubrir, editar e importar semanas.

**Entradas UI y FXML.** gestion-turnos → calendario-turnos; modal-empleado, modal-turno, modal-festivo, modal-novedad, modal-semana y modal-dia. Importación mediante diálogo Java. [gestion-turnos](../../../src/main/resources/fxml/gestion-turnos.fxml) · [calendario-turnos](../../../src/main/resources/fxml/calendario-turnos.fxml) · [modal-empleado](../../../src/main/resources/fxml/modal-empleado.fxml) · [modal-turno](../../../src/main/resources/fxml/modal-turno.fxml) · [modal-festivo](../../../src/main/resources/fxml/modal-festivo.fxml) · [modal-novedad](../../../src/main/resources/fxml/modal-novedad.fxml) · [modal-semana](../../../src/main/resources/fxml/modal-semana.fxml) · [modal-dia](../../../src/main/resources/fxml/modal-dia.fxml)

**Controladores.** [GestionTurnosController](../../../src/main/java/com/misgastos/controller/GestionTurnosController.java), [CalendarioTurnosController](../../../src/main/java/com/misgastos/controller/CalendarioTurnosController.java), [ModalEmpleadoController](../../../src/main/java/com/misgastos/controller/ModalEmpleadoController.java), [ModalTurnoController](../../../src/main/java/com/misgastos/controller/ModalTurnoController.java), [ModalFestivoController](../../../src/main/java/com/misgastos/controller/ModalFestivoController.java), [ModalNovedadController](../../../src/main/java/com/misgastos/controller/ModalNovedadController.java), [ModalSemanaController](../../../src/main/java/com/misgastos/controller/ModalSemanaController.java), [ModalDiaController](../../../src/main/java/com/misgastos/controller/ModalDiaController.java), [ImportarTurnosDialogo](../../../src/main/java/com/misgastos/controller/ImportarTurnosDialogo.java).

**Servicios y componentes.** [EmpleadoService](../../../src/main/java/com/misgastos/service/EmpleadoService.java), [TurnoService](../../../src/main/java/com/misgastos/service/TurnoService.java), [ProgramacionService](../../../src/main/java/com/misgastos/service/ProgramacionService.java), [FestivoService](../../../src/main/java/com/misgastos/service/FestivoService.java), [HorarioEspecialService](../../../src/main/java/com/misgastos/service/HorarioEspecialService.java), [PreferenciaService](../../../src/main/java/com/misgastos/service/PreferenciaService.java), [NovedadService](../../../src/main/java/com/misgastos/service/NovedadService.java), [TurnosImportService](../../../src/main/java/com/misgastos/service/TurnosImportService.java), [TurnosExportService](../../../src/main/java/com/misgastos/service/TurnosExportService.java), [TurnosBorradoService](../../../src/main/java/com/misgastos/service/TurnosBorradoService.java), [TurnosRespaldoService](../../../src/main/java/com/misgastos/service/TurnosRespaldoService.java).

**Repositorios.** [EmpleadoRepository](../../../src/main/java/com/misgastos/repository/EmpleadoRepository.java), [TurnoRepository](../../../src/main/java/com/misgastos/repository/TurnoRepository.java), [ProgramacionRepository](../../../src/main/java/com/misgastos/repository/ProgramacionRepository.java), [DescansoRepository](../../../src/main/java/com/misgastos/repository/DescansoRepository.java), [EncargadaSemanaRepository](../../../src/main/java/com/misgastos/repository/EncargadaSemanaRepository.java), [NovedadRepository](../../../src/main/java/com/misgastos/repository/NovedadRepository.java), [FestivoRepository](../../../src/main/java/com/misgastos/repository/FestivoRepository.java), [HorarioEspecialRepository](../../../src/main/java/com/misgastos/repository/HorarioEspecialRepository.java), [PreferenciaEmpleadoRepository](../../../src/main/java/com/misgastos/repository/PreferenciaEmpleadoRepository.java). El acceso directo y los recorridos por servicio figuran en el [mapa FXML](../03_INDICE_CLASES.md#fxml--controlador--servicio--datos).

**Entidades y tablas.** [Empleado](../../../src/main/java/com/misgastos/model/Empleado.java) → `empleado`, [Turno](../../../src/main/java/com/misgastos/model/Turno.java) → `turno`, [Programacion](../../../src/main/java/com/misgastos/model/Programacion.java) → `programacion`, [Descanso](../../../src/main/java/com/misgastos/model/Descanso.java) → `descanso`, [EncargadaSemana](../../../src/main/java/com/misgastos/model/EncargadaSemana.java) → `encargada_semana`, [Novedad](../../../src/main/java/com/misgastos/model/Novedad.java) → `novedad`, [Festivo](../../../src/main/java/com/misgastos/model/Festivo.java) → `festivo`, [HorarioEspecial](../../../src/main/java/com/misgastos/model/HorarioEspecial.java) → `turno_horario_especial`, [PreferenciaEmpleado](../../../src/main/java/com/misgastos/model/PreferenciaEmpleado.java) → `preferencia_empleado`. [Esquema y relaciones](../04_BASE_DATOS.md).

## Reglas, fórmulas y dependencias

TUR-001–009 en el [catálogo implementado](../06_REGLAS_NEGOCIO.md). TUR-009: refuerzo de recaudo los días 1 y 16 (domingo → lunes) en el turno marcado. El botón Exportar del calendario pregunta Excel o PDF; el PDF se dibuja en blanco y negro con el estilo del comprobante de nómina, con los nombres completos ([CalendarioExportService](../../../src/main/java/com/misgastos/service/CalendarioExportService.java) → [CalendarioPdf](../../../src/main/java/com/misgastos/service/diseno/CalendarioPdf.java)). Rotación por ID circular. Semana anterior + 7 días. Duración cruza medianoche sumando 1440 minutos si la diferencia es no positiva.

Dependencias principales: Nómina, Seguridad. [Matriz de impacto](../07_DEPENDENCIAS_MODULOS.md).

## Pruebas y hallazgos

ProgramacionServiceEditarDiaTest, ProgramacionServiceIntercambioTest, ProgramacionServiceRecaudoTest, CalendarioPdfTest, CalendarioExportServiceTest, TurnosImportServiceTest, TurnosExportServiceTest. [Inventario de pruebas](../08_PRUEBAS.md).

Faltan pruebas de rotación completa, cobertura y persistencia integrada. [Deuda](../09_DEUDA_TECNICA.md) · [Decisiones pendientes](../10_DECISIONES.md).

DT-024 registra que un cambio recrea las filas de la semana, aunque se conserven horas reales de turnos intactos. DT-010 identifica la doble lectura de la semana y la recarga de catálogos para avisos. Caracterizar antes de cambiar persistencia o reutilizar resultados. [Registro consolidado](../09_DEUDA_TECNICA.md).

## Ruta para cambios frecuentes

ProgramacionService.proponerSemana (406), proponerIntercambio (818), guardarSemana (967), editarHorasDia (1232). Usa los enlaces anteriores para abrir el archivo y confirmar el método antes de cambiar la regla.
