# Instalador de Windows

## Generación

Ejecuta `build-installer.bat` desde cualquier carpeta o con doble clic. El resultado se publica como `target/installer-modern/MisGastos-<versión>.exe` tras verificar que la salida contiene un único EXE con la versión esperada. El script imprime su SHA-256 y devuelve un código distinto de cero si una etapa falla. Las compilaciones fallidas dejan intacto cualquier candidato anterior.

En el equipo de compilación se requieren Maven, JDK 17, WiX 3.14 y el SDK estable .NET 10. El script detecta el SDK en `.installer-tools/dotnet`, la ubicación habitual de Windows, `DOTNET_ROOT` o `PATH`. Configura el entorno en el proceso de compilación y usa las cachés normales de Maven y NuGet. La primera restauración puede requerir Internet. El SDK portable y la configuración local de la CLI se conservan en `.installer-tools`, fuera de `target`. Si hay varios JDK en `PATH` (por ejemplo, un JDK 21 instalado después), el script antepone `JAVA_HOME/bin` y toma solo la primera coincidencia de `jpackage`, `mvn`, `candle` y `light`; luego exige que `jpackage` sea del JDK 17. Antes tomaba todas las coincidencias y fallaba con las dos rutas pegadas (2026-12-22). La compilación normal no requiere elevar permisos. El EXE resultante contiene tanto .NET Desktop como el MSI con Java y funciona sin red durante la instalación.

Para una nueva versión, actualiza `instalador/version.txt`, el registro de versión comercial de Windows. El proceso aplica el mismo valor al nombre del EXE, los metadatos WPF y `ProductVersion` del MSI. La versión Maven conserva su ciclo propio. Se puede repetir el proceso con un directorio de compilación limpio. Los identificadores de paquete y los metadatos que genera WiX pueden variar entre compilaciones, así que el hash identifica cada binario individual.

## Componentes

| Ruta | Responsabilidad |
|---|---|
| `build-installer.bat` | Entrada del proceso y propagación de su código de salida. |
| `instalador/Construir.ps1` | Detección de herramientas, compilación limpia en staging, generación del MSI, publicación WPF y verificación del EXE. |
| `instalador/Asistente.xaml[.cs]` | Vista en español, navegación, selector de ubicación, progreso y resultado. |
| `instalador/MotorMsi.cs` | Extracción temporal del MSI, detección de instalaciones relacionadas, llamadas a Windows Installer y recepción de sus mensajes. |
| `app-icon.ico` y `documentacion/referencias/captura.png` | Icono del producto y referencia visual del asistente. |

El MSI conserva el ámbito por usuario, `UpgradeCode` y los argumentos de jpackage para accesos directos. El asistente propone la carpeta registrada de una instalación relacionada y usa la carpeta predeterminada por usuario en instalaciones limpias. Windows Installer controla la ejecución, la reversión que admite el MSI y la desinstalación. Si Windows necesita consentimiento de administrador, muestra su aviso nativo. Los avisos propios de Windows, como el selector de carpetas, usan el idioma configurado en el equipo. Si la instalación requiere reiniciar, el asistente informa al usuario y devuelve el código del MSI. La aplicación usa una ruta SQLite relativa a su directorio de trabajo. Para comprobar persistencia, prueba las actualizaciones en la misma ubicación con un perfil sintético y abre la aplicación desde el acceso directo.

El Java que empaqueta jpackage incluye `jdk.localedata` limitado a español e inglés (`--jlink-options ... --include-locales=es,en`, 2026-12-11). Sin ese módulo, el programa instalado mostraba la fecha de la barra como «Fri, 11 de Dec de 2026», los montos `es-CO` como «COP 1,234,567.50» y los meses en inglés, aunque desde STS (JDK completo) se veían bien. El tamaño del Java empaquetado no cambia (68 MB). Si se añade otro idioma a la interfaz, hay que incluirlo en `--include-locales`.

## Validación y reversión

Con el candidato ya generado, ejecuta `powershell.exe -NoProfile -ExecutionPolicy Bypass -File instalador/pruebas/PrepararSandbox.ps1` y abre el archivo `.wsb` que imprime. La prueba usa red deshabilitada, expone el candidato en modo de lectura y escribe capturas y resultados en la carpeta de evidencia contigua. El parámetro opcional `-MsiAnterior` admite un MSI de una versión anterior para una prueba de actualización con datos sintéticos. Conserva la evidencia antes de limpiar `target`. Para ejercicios manuales, abre el candidato dentro de Sandbox, prueba la carpeta por defecto y el selector, cancela durante el progreso y comprueba que el sistema no registre un producto instalado tras una cancelación limpia.

El respaldo consta del EXE original, el script que lo generó y su [manifiesto SHA-256](../../respaldo-instalador-original/SHA256SUMS.txt). Para volver a distribuir el instalador anterior, utiliza directamente el EXE respaldado tras verificar el hash. Para revertir el proceso de compilación, restaura desde el respaldo el `build-installer.bat` original. Conserva la carpeta de respaldo fuera de `target`.

Consulta el [registro de pruebas](08_PRUEBAS.md#ejecuciones-registradas) para conocer las comprobaciones ejecutadas. Mantén la versión comercial, el diseño y la validación del MSI en este módulo de empaquetado.
