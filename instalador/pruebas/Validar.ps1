# Ejecutar exclusivamente dentro de Windows Sandbox.
param([string] $Entrada = 'C:\MisGastosEntrada', [string] $Evidencia = 'C:\MisGastosEvidencia')
$ErrorActionPreference = 'Stop'
if ($env:USERNAME -ne 'WDAGUtilityAccount') { throw 'Esta prueba requiere Windows Sandbox.' }

Add-Type -AssemblyName UIAutomationClient, UIAutomationTypes, System.Drawing, System.Windows.Forms
$resultado = Join-Path $Evidencia 'resultados.txt'
$ruta = Join-Path $env:LOCALAPPDATA 'MisGastos-Prueba'

function Registrar($mensaje) {
    Add-Content -LiteralPath $resultado -Encoding UTF8 -Value "$(Get-Date -Format HH:mm:ss) $mensaje"
}

function Pantalla($nombre) {
    $area = [Windows.Forms.Screen]::PrimaryScreen.Bounds
    $imagen = New-Object Drawing.Bitmap($area.Width, $area.Height)
    $dibujo = [Drawing.Graphics]::FromImage($imagen)
    try {
        $dibujo.CopyFromScreen($area.Location, [Drawing.Point]::Empty, $area.Size)
        $imagen.Save((Join-Path $Evidencia "$nombre.png"), [Drawing.Imaging.ImageFormat]::Png)
    } finally {
        $dibujo.Dispose()
        $imagen.Dispose()
    }
}

function Control($ventana, $id, $segundos = 15) {
    $condicion = New-Object Windows.Automation.PropertyCondition(
        [Windows.Automation.AutomationElement]::AutomationIdProperty, $id
    )
    $limite = (Get-Date).AddSeconds($segundos)
    do {
        $encontrado = $ventana.FindFirst([Windows.Automation.TreeScope]::Descendants, $condicion)
        if ($encontrado -and -not $encontrado.Current.IsOffscreen) { return $encontrado }
        Start-Sleep -Milliseconds 150
    } while ((Get-Date) -lt $limite)
    throw "No se encontro el control visible $id."
}

function Pulsar($ventana, $id) {
    (Control $ventana $id).GetCurrentPattern([Windows.Automation.InvokePattern]::Pattern).Invoke()
}

function IniciarAsistente($archivo) {
    $proceso = Start-Process -FilePath $archivo -PassThru
    $limite = (Get-Date).AddSeconds(60)
    do {
        Start-Sleep -Milliseconds 200
        $proceso.Refresh()
        if ($proceso.HasExited) { throw "El candidato se cerro con codigo $($proceso.ExitCode)." }
    } while ($proceso.MainWindowHandle -eq 0 -and (Get-Date) -lt $limite)
    if ($proceso.MainWindowHandle -eq 0) { throw 'No aparecio la ventana WPF.' }
    return $proceso
}

function ProductosInstalados {
    Get-ItemProperty 'HKCU:\Software\Microsoft\Windows\CurrentVersion\Uninstall\*' -ErrorAction SilentlyContinue |
        Where-Object { $_.DisplayName -eq 'MisGastos' }
}

function Confirmar($proceso) {
    $raizUI = [Windows.Automation.AutomationElement]::RootElement
    $filtro = New-Object Windows.Automation.PropertyCondition(
        [Windows.Automation.AutomationElement]::ProcessIdProperty, $proceso.Id
    )
    $limite = (Get-Date).AddSeconds(15)
    do {
        foreach ($ventana in $raizUI.FindAll([Windows.Automation.TreeScope]::Children, $filtro)) {
            try { $si = Control $ventana '6' 0 } catch { continue }
            $si.GetCurrentPattern([Windows.Automation.InvokePattern]::Pattern).Invoke()
            return
        }
        Start-Sleep -Milliseconds 150
    } while ((Get-Date) -lt $limite)
    throw 'No aparecio una confirmacion con el boton Si.'
}

try {
    Set-Content -LiteralPath $resultado -Encoding UTF8 -Value 'Validacion automatica en Windows Sandbox'
    $archivo = @(Get-ChildItem -LiteralPath $Entrada -File -Filter 'MisGastos-*.exe')
    if ($archivo.Count -ne 1) { throw 'La entrada debe contener exactamente un EXE candidato.' }
    Registrar "SHA-256 $((Get-FileHash -LiteralPath $archivo[0].FullName).Hash)"
    $proceso = IniciarAsistente $archivo[0].FullName
    $ventana = [Windows.Automation.AutomationElement]::FromHandle($proceso.MainWindowHandle)
    $null = Control $ventana Continuar
    Pantalla '01-bienvenida'
    Pulsar $ventana Continuar
    $null = Control $ventana Ruta
    Pulsar $ventana Atras
    $null = Control $ventana Continuar
    Pulsar $ventana Continuar
    (Control $ventana Ruta).GetCurrentPattern([Windows.Automation.ValuePattern]::Pattern).SetValue($ruta)
    Pantalla '02-configuracion'
    Registrar 'Navegacion hacia adelante y atras, y edicion de la ruta verificadas.'
    Pulsar $ventana Continuar
    try {
        $null = Control $ventana Progreso 8
        Pantalla '03-instalacion'
        Registrar 'Pantalla de progreso visible.'
    } catch {
        Registrar "Progreso sin evidencia: $($_.Exception.Message)"
    }
    $null = Control $ventana Continuar 240
    Pantalla '04-finalizacion'
    Pulsar $ventana Continuar
    if (-not $proceso.WaitForExit(15000)) { throw 'El asistente no se cerro.' }
    if ($proceso.ExitCode -ne 0 -or -not (Test-Path -LiteralPath (Join-Path $ruta 'MisGastos.exe'))) {
        throw "La instalacion limpia no produjo el ejecutable esperado (codigo $($proceso.ExitCode))."
    }
    Registrar 'Instalacion limpia y ruta personalizada verificadas.'

    $accesos = @(foreach ($ubicacion in 'DesktopDirectory', 'Programs') {
        Get-ChildItem -LiteralPath ([Environment]::GetFolderPath($ubicacion)) -Filter 'MisGastos.lnk' -File -Recurse
    })
    $shell = New-Object -ComObject WScript.Shell
    $enlaces = @($accesos | ForEach-Object { $shell.CreateShortcut($_.FullName) } |
        Where-Object { $_.TargetPath -eq (Join-Path $ruta 'MisGastos.exe') })
    if ($enlaces.Count -ge 2) { Registrar 'Accesos directos de escritorio y menu Inicio verificados.' }
    else { Registrar "Accesos directos hacia MisGastos.exe encontrados: $($enlaces.Count)." }
    $directorioApp = if ($enlaces.Count -gt 0 -and $enlaces[0].WorkingDirectory) {
        $enlaces[0].WorkingDirectory
    } else { $ruta }
    $app = Start-Process -FilePath (Join-Path $ruta 'MisGastos.exe') -WorkingDirectory $directorioApp -PassThru
    $limiteApp = (Get-Date).AddSeconds(60)
    do {
        Start-Sleep -Milliseconds 300
        $app.Refresh()
    } while (-not $app.HasExited -and $app.MainWindowHandle -eq 0 -and (Get-Date) -lt $limiteApp)
    if ($app.HasExited -or $app.MainWindowHandle -eq 0) {
        Registrar 'Arranque de MisGastos: no se observo una ventana principal en 60 segundos.'
        if (-not $app.HasExited) { Stop-Process -Id $app.Id }
    } else {
        Registrar "Arranque de MisGastos: ventana visible ($($app.MainWindowTitle))."
        Pantalla '05-aplicacion'
        $null = $app.CloseMainWindow()
        if (-not $app.WaitForExit(15000)) { Stop-Process -Id $app.Id }
    }

    $basePrueba = Join-Path $directorioApp 'misgastos.db'
    $hashBase = if (Test-Path -LiteralPath $basePrueba) { (Get-FileHash -LiteralPath $basePrueba).Hash }
    $registro = @(ProductosInstalados | Where-Object { ([string]$_.InstallLocation).TrimEnd('\') -eq $ruta })
    if ($registro.Count -ne 1 -or $registro[0].PSChildName -notmatch '^\{[a-fA-F0-9-]{36}\}$') {
        throw 'No se encontro una entrada MSI unica en Aplicaciones instaladas.'
    }
    $retiro = Start-Process -FilePath msiexec.exe -ArgumentList '/x', $registro[0].PSChildName, '/qn', 'REBOOT=ReallySuppress' -Wait -PassThru
    if ($retiro.ExitCode -ne 0 -or (Test-Path -LiteralPath (Join-Path $ruta 'MisGastos.exe'))) {
        throw "Desinstalacion no verificada (codigo $($retiro.ExitCode))."
    }
    Registrar 'Desinstalacion con Windows Installer verificada.'
    if ($hashBase) {
        if (-not (Test-Path -LiteralPath $basePrueba) -or (Get-FileHash -LiteralPath $basePrueba).Hash -ne $hashBase) {
            throw 'El archivo SQLite sintetico cambio durante la desinstalacion.'
        }
        Registrar 'SQLite sintetica conservada byte a byte durante la desinstalacion.'
    } else {
        Registrar 'Persistencia tras desinstalar: no se genero un archivo SQLite sintetico en la carpeta de prueba.'
    }

    $rutaCancelada = Join-Path $env:LOCALAPPDATA 'MisGastos-Cancelar'
    $proceso = IniciarAsistente $archivo[0].FullName
    $ventana = [Windows.Automation.AutomationElement]::FromHandle($proceso.MainWindowHandle)
    Pulsar $ventana Continuar
    (Control $ventana Ruta).GetCurrentPattern([Windows.Automation.ValuePattern]::Pattern).SetValue($rutaCancelada)
    Pulsar $ventana Continuar
    $null = Control $ventana Progreso 15
    Pulsar $ventana Cancelar
    Confirmar $proceso
    $null = Control $ventana Continuar 120
    Pantalla '06-cancelacion'
    Pulsar $ventana Continuar
    if (-not $proceso.WaitForExit(15000) -or $proceso.ExitCode -ne 1602 -or
        @(ProductosInstalados).Count -ne 0 -or (Test-Path -LiteralPath (Join-Path $rutaCancelada 'MisGastos.exe'))) {
        throw 'La cancelacion no dejo la maquina en estado limpio.'
    }
    Registrar 'Cancelacion durante la instalacion confirmada sin producto registrado.'

    $anterior = Join-Path $Entrada 'anterior.msi'
    if (Test-Path -LiteralPath $anterior -PathType Leaf) {
        $previo = Start-Process -FilePath msiexec.exe -ArgumentList '/i', $anterior, '/qn', 'REBOOT=ReallySuppress' -Wait -PassThru
        $viejo = @(ProductosInstalados)
        if ($previo.ExitCode -ne 0 -or $viejo.Count -ne 1 -or -not $viejo[0].InstallLocation) {
            throw "No se pudo preparar la version anterior (codigo $($previo.ExitCode))."
        }
        $rutaVieja = ([string]$viejo[0].InstallLocation).TrimEnd('\')
        $dbAnterior = Join-Path $rutaVieja 'misgastos.db'
        if ($hashBase) { Copy-Item -LiteralPath $basePrueba -Destination $dbAnterior }
        Registrar "Version anterior $($viejo[0].DisplayVersion) preparada."
        $proceso = IniciarAsistente $archivo[0].FullName
        $ventana = [Windows.Automation.AutomationElement]::FromHandle($proceso.MainWindowHandle)
        Pulsar $ventana Continuar
        $rutaPropuesta = (Control $ventana Ruta).GetCurrentPattern([Windows.Automation.ValuePattern]::Pattern).Current.Value
        if ($rutaPropuesta.TrimEnd('\') -ne $rutaVieja) { throw 'No se conservo la ruta registrada.' }
        Pulsar $ventana Continuar
        Confirmar $proceso
        $null = Control $ventana Progreso 10
        $null = Control $ventana Continuar 240
        Pantalla '07-actualizacion'
        Pulsar $ventana Continuar
        $nuevo = @(ProductosInstalados)
        if (-not $proceso.WaitForExit(15000) -or $proceso.ExitCode -ne 0 -or $nuevo.Count -ne 1 -or
            [version]$nuevo[0].DisplayVersion -le [version]$viejo[0].DisplayVersion) {
            throw 'La actualizacion no produjo un unico registro de una version superior.'
        }
        Registrar "Actualizacion verificada a $($nuevo[0].DisplayVersion) en la misma ruta."
        if ($hashBase) {
            if (-not (Test-Path -LiteralPath $dbAnterior) -or (Get-FileHash -LiteralPath $dbAnterior).Hash -ne $hashBase) {
                throw 'El archivo SQLite sintetico cambio durante la actualizacion.'
            }
            Registrar 'SQLite sintetica conservada byte a byte durante la actualizacion.'
        }
    }
} catch {
    Registrar "ERROR (linea $($_.InvocationInfo.ScriptLineNumber)): $($_.Exception.Message)"
    try { Pantalla 'error' } catch { Registrar 'No se pudo capturar el escritorio.' }
    Get-ChildItem -LiteralPath $env:TEMP -File -Filter 'MisGastos-*.log' |
        Sort-Object LastWriteTime -Descending | Select-Object -First 1 |
        Copy-Item -Destination $Evidencia
    throw
}
