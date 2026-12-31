# Seguridad

## Alcance y navegación

Administrar acceso, usuarios y permisos. Consultar auditoría, licencia, diagnósticos y recuperación.

**Entradas UI y FXML.** login → dashboard; gestion-usuarios, registro-cambios, respaldo y diagnostico. [login](../../../src/main/resources/fxml/login.fxml) · [dashboard](../../../src/main/resources/fxml/dashboard.fxml) · [gestion-usuarios](../../../src/main/resources/fxml/gestion-usuarios.fxml) · [registro-cambios](../../../src/main/resources/fxml/registro-cambios.fxml) · [respaldo](../../../src/main/resources/fxml/respaldo.fxml) · [diagnostico](../../../src/main/resources/fxml/diagnostico.fxml)

**Controladores.** [LoginController](../../../src/main/java/com/misgastos/controller/LoginController.java), [DashboardController](../../../src/main/java/com/misgastos/controller/DashboardController.java), [GestionUsuariosController](../../../src/main/java/com/misgastos/controller/GestionUsuariosController.java), [RegistroCambiosController](../../../src/main/java/com/misgastos/controller/RegistroCambiosController.java), [RespaldoController](../../../src/main/java/com/misgastos/controller/RespaldoController.java), [DiagnosticoController](../../../src/main/java/com/misgastos/controller/DiagnosticoController.java), [ClaveRespaldo](../../../src/main/java/com/misgastos/controller/ClaveRespaldo.java).

**Servicios y componentes.** [UsuarioService](../../../src/main/java/com/misgastos/service/UsuarioService.java), [SesionActual](../../../src/main/java/com/misgastos/service/SesionActual.java), [SesionRecordadaService](../../../src/main/java/com/misgastos/service/SesionRecordadaService.java), [AuditoriaService](../../../src/main/java/com/misgastos/service/AuditoriaService.java), [LicenciaService](../../../src/main/java/com/misgastos/licencia/LicenciaService.java), [LectorLogs](../../../src/main/java/com/misgastos/diagnostico/LectorLogs.java).

**Repositorios.** [UsuarioRepository](../../../src/main/java/com/misgastos/repository/UsuarioRepository.java), [SesionRecordadaRepository](../../../src/main/java/com/misgastos/repository/SesionRecordadaRepository.java), [AuditoriaLogRepository](../../../src/main/java/com/misgastos/repository/AuditoriaLogRepository.java). El acceso directo y los recorridos por servicio figuran en el [mapa FXML](../03_INDICE_CLASES.md#fxml--controlador--servicio--datos).

**Entidades y tablas.** [Usuario](../../../src/main/java/com/misgastos/model/Usuario.java) → `usuarios`, [SesionRecordada](../../../src/main/java/com/misgastos/model/SesionRecordada.java) → `sesiones_recordadas`, [AuditoriaLog](../../../src/main/java/com/misgastos/model/AuditoriaLog.java) → `auditoria_logs`. [Esquema y relaciones](../04_BASE_DATOS.md).

## Reglas, fórmulas y dependencias

SEG-001–010 en el [catálogo implementado](../06_REGLAS_NEGOCIO.md). Recuerdo de sesión: 30 días. Permisos efectivos según rol, configuración y exclusiones del catálogo. «Inteligencia de negocios» (Tablero, Análisis y Plano del casino) solo para el Administrador general y quien él marque ([DEC-051](../10_DECISIONES.md), [DEC-052](../10_DECISIONES.md), [DEC-053](../10_DECISIONES.md)); en el plano, el modo estructural además exige Administrador general, también en el servicio. Restauración diferida al reinicio con copia previa.

Dependencias principales: Todos los módulos administrativos, Persistencia. [Matriz de impacto](../07_DEPENDENCIAS_MODULOS.md).

## Pruebas y hallazgos

Periodo de prueba y modo solo consulta: LicenciaPruebaTest y ModoSoloConsultaTest (DEC-021, SEG-006). Sin otras pruebas funcionales directas; contextLoads solo prueba arranque de Spring. [Inventario de pruebas](../08_PRUEBAS.md).

DT-001 (copias consistentes, reemplazo seguro y recuperación automática con [TASK-003](../11_PLAN_MEJORAS.md#task-003)–[TASK-005](../11_PLAN_MEJORAS.md#task-005); acceso exclusivo por instancia única; verificación manual pendiente), DT-008, DT-013. Validar autorización por operación y recuperación sin datos reales. [Deuda](../09_DEUDA_TECNICA.md) · [Decisiones pendientes](../10_DECISIONES.md).

DT-015 confirmaba que la sesión recordada podía abrir una cuenta inactiva; corregido en código con [TASK-010](../11_PLAN_MEJORAS.md#task-010) y [DEC-011](../10_DECISIONES.md#dec-011--revocación-de-sesiones-recordadas), verificado manualmente. DT-016 separa navegación de autorización por operación. Priorizar revocación, autorización efectiva y reducción de datos en logs; DEC-009 controla el cambio de restauración. Consultar DT-017–019 para límites de importación, POI e intentos repetidos. [Registro consolidado](../09_DEUDA_TECNICA.md).

## Ruta para cambios frecuentes

UsuarioService.autenticar (275); Ventana.efectivas (113); RespaldoController.handleImportar (341); MisGastosLauncher (123). Usa los enlaces anteriores para abrir el archivo y confirmar el método antes de cambiar la regla.

**Clave de Respaldo olvidada (DEC-079).** «¿Olvidaste la clave?» usa el código de soporte (SEG-008) y lo audita como `SOPORTE_CLAVE_RESPALDO`.

**Inicio de sesión (DEC-100).** Los errores salen debajo de la contraseña, sin indicar cuál dato falló; el ojo solo muestra lo que se está escribiendo.

**Respaldo (DEC-099).** El panel de estado indica si existe la copia automática de hoy en este equipo o si hay una importación por aplicar.

**Registro de cambios (DEC-098).** Solo lectura. El buscador filtra en memoria lo que devolvió `AuditoriaService.buscar`.

**Pantalla Usuarios (DEC-096).** Apaga los botones que no aplican, pero la autorización sigue en `UsuarioService`. El ojo solo muestra lo que se está escribiendo.

**Contraseña olvidada de un usuario (DEC-080).** El código «U-» solo cambia la contraseña de la cuenta que lo pidió y se audita como `SOPORTE_USUARIO`; el «S-» sigue siendo el del Administrador general.
