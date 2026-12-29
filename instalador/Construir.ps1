$ErrorActionPreference = 'Stop'
$raiz = Split-Path -Parent $PSScriptRoot
$herramientas = Join-Path $raiz '.installer-tools'
$trabajo = $null
$codigo = 0

function Ejecutar($programa, [string[]] $argumentos) {
    & $programa @argumentos
    if ($LASTEXITCODE -ne 0) { throw "$programa termino con codigo $LASTEXITCODE." }
}

Push-Location $PSScriptRoot
try {
    $dotnetEnPath = @(Get-Command dotnet.exe -CommandType Application -All -ErrorAction SilentlyContinue)
    $rutasDotnet = @(Join-Path $herramientas 'dotnet/dotnet.exe')
    if ($env:ProgramW6432) { $rutasDotnet += Join-Path $env:ProgramW6432 'dotnet/dotnet.exe' }
    if ($env:ProgramFiles) { $rutasDotnet += Join-Path $env:ProgramFiles 'dotnet/dotnet.exe' }
    if ($env:DOTNET_ROOT) { $rutasDotnet += Join-Path $env:DOTNET_ROOT 'dotnet.exe' }
    $rutasDotnet += $dotnetEnPath | ForEach-Object Source
    $env:DOTNET_CLI_HOME = Join-Path $herramientas 'dotnet-home'
    $env:DOTNET_CLI_TELEMETRY_OPTOUT = '1'
    $env:DOTNET_NOLOGO = '1'
    if (-not $env:NUGET_PACKAGES) { $env:NUGET_PACKAGES = Join-Path $env:USERPROFILE '.nuget/packages' }
    $dotnet = $null
    foreach ($ruta in $rutasDotnet | Select-Object -Unique) {
        if (-not (Test-Path -LiteralPath $ruta -PathType Leaf)) { continue }
        $sdk = & $ruta --list-sdks
        if ($LASTEXITCODE -eq 0 -and $sdk -match '^10\.0\.\d+\s') {
            $dotnet = $ruta
            break
        }
    }
    if (-not $dotnet) {
        throw 'Falta el SDK .NET 10 LTS x64. Instala el SDK o coloca el SDK portable en .installer-tools\dotnet.'
    }
    $env:DOTNET_ROOT = Split-Path -Parent $dotnet
    $env:PATH = "$env:DOTNET_ROOT;$env:PATH"
    if ($env:JAVA_HOME -and (Test-Path -LiteralPath (Join-Path $env:JAVA_HOME 'bin/jpackage.exe'))) {
        $env:PATH = "$(Join-Path $env:JAVA_HOME 'bin');$env:PATH"
    }
    if ($env:MAVEN_HOME -and (Test-Path -LiteralPath (Join-Path $env:MAVEN_HOME 'bin/mvn.cmd'))) {
        $env:PATH = "$(Join-Path $env:MAVEN_HOME 'bin');$env:PATH"
    }
    if (-not (Get-Command candle.exe -CommandType Application -ErrorAction SilentlyContinue)) {
        $wixBin = Join-Path ${env:ProgramFiles(x86)} 'WiX Toolset v3.14/bin'
        if ($env:WIX) { $wixBin = Join-Path $env:WIX 'bin' }
        $env:PATH = "$wixBin;$env:PATH"
    }
    # Con varios JDK en PATH se toma el primero (el de JAVA_HOME); la linea siguiente exige que sea el 17
    $jpackage = (Get-Command jpackage.exe -CommandType Application | Select-Object -First 1).Source
    $maven = (Get-Command mvn.cmd -CommandType Application | Select-Object -First 1).Source
    if ((& $jpackage --version) -notmatch '^17(\.|$)') { throw 'Se requiere jpackage de JDK 17.' }
    foreach ($herramienta in 'candle.exe', 'light.exe') {
        $wix = (Get-Command $herramienta -CommandType Application | Select-Object -First 1).Source
        if ((Get-Item -LiteralPath $wix).VersionInfo.FileVersion -notmatch '^3\.14(\.|$)') {
            throw "Se requiere WiX 3.14 en PATH ($herramienta)."
        }
    }

    $version = (Get-Content -LiteralPath (Join-Path $PSScriptRoot 'version.txt') -Raw).Trim()
    if ($version -notmatch '^(0|[1-9]\d*)\.(0|[1-9]\d*)\.(0|[1-9]\d*)$') {
        throw 'instalador/version.txt debe contener una version MSI numerica mayor.menor.parche.'
    }
    $v = [version] $version
    if ($v.Major -gt 255 -or $v.Minor -gt 255 -or $v.Build -gt 65535) {
        throw 'La version excede los limites de Windows Installer.'
    }

    $salida = Join-Path $raiz 'target/installer-modern'
    New-Item -ItemType Directory -Path $salida -Force | Out-Null
    $trabajo = (New-Item -ItemType Directory -Path (Join-Path $salida ([guid]::NewGuid().ToString('N')))).FullName
    $java = Join-Path $trabajo 'java'
    $entrada = Join-Path $trabajo 'entrada'
    $publicado = Join-Path $trabajo 'publish'
    New-Item -ItemType Directory -Path $java, $entrada | Out-Null
    foreach ($elemento in 'pom.xml', 'src', '.mvn') {
        Copy-Item -LiteralPath (Join-Path $raiz $elemento) -Destination $java -Recurse
    }

    Write-Host '[1/4] Compilando MisGastos en un directorio aislado...'
    Push-Location $java
    try { Ejecutar $maven @('-B', 'clean', 'package', '-Dmaven.test.skip=true') }
    finally { Pop-Location }
    $jar = @(Get-ChildItem -LiteralPath (Join-Path $java 'target') -File -Filter 'misgastos-app-*.jar')
    if ($jar.Count -ne 1) { throw 'Se esperaba un unico JAR de MisGastos.' }
    Copy-Item -LiteralPath $jar[0].FullName -Destination $entrada

    Write-Host '[2/4] Generando el MSI por usuario con jpackage y WiX...'
    Ejecutar $jpackage @(
        '--type', 'msi', '--name', 'MisGastos', '--app-version', $version,
        '--vendor', 'MisGastos', '--description', 'Control de gastos personales',
        '--input', $entrada, '--main-jar', $jar[0].Name,
        '--main-class', 'org.springframework.boot.loader.launch.JarLauncher', '--dest', $trabajo,
        '--add-modules', 'java.base,java.desktop,java.sql,java.naming,java.management,java.xml,java.logging,java.instrument,java.prefs,java.rmi,java.scripting,java.security.jgss,java.net.http,java.compiler,jdk.unsupported,jdk.crypto.ec,jdk.httpserver,jdk.localedata',
        # jdk.localedata trae los nombres de dias y meses y los separadores de miles en es-CO.
        # Sin el, la fecha sale como "Fri, 11 de Dec" y los montos como "COP 1,234.50". Solo se incluyen
        # es y en para no aumentar el tamano; las demas opciones son las que jpackage usa por defecto.
        '--jlink-options', '--strip-native-commands --strip-debug --no-man-pages --no-header-files --include-locales=es,en',
        '--java-options', '-Dfile.encoding=UTF-8', '--win-menu', '--win-shortcut',
        '--icon', (Join-Path $raiz 'app-icon.ico'), '--win-dir-chooser', '--win-per-user-install',
        '--win-upgrade-uuid', '3f2b8c1e-7a4d-4e9b-9c55-1d2a6b7e8f90'
    )
    $msi = Join-Path $trabajo "MisGastos-$version.msi"
    if (-not (Test-Path -LiteralPath $msi -PathType Leaf)) { throw 'jpackage no produjo el MSI esperado.' }

    Write-Host '[3/4] Publicando el EXE WPF autonomo con el MSI incorporado...'
    # Compila una copia aislada para que MSBuild mantenga rutas relativas aun si la
    # carpeta del repositorio contiene espacios o caracteres especiales.
    $wpf = Join-Path $trabajo 'wpf'
    New-Item -ItemType Directory -Path $wpf | Out-Null
    foreach ($archivo in Get-ChildItem -LiteralPath $PSScriptRoot -File) {
        Copy-Item -LiteralPath $archivo.FullName -Destination $wpf
    }
    Copy-Item -LiteralPath $msi -Destination (Join-Path $wpf 'MisGastos.msi')
    Copy-Item -LiteralPath (Join-Path $raiz 'app-icon.ico') -Destination $wpf
    Push-Location $wpf
    try {
        Ejecutar $dotnet @('publish', 'MisGastos.Instalador.csproj', '-c', 'Release',
            '-o', $publicado, "-p:Version=$version")
    }
    finally { Pop-Location }

    Write-Host '[4/4] Verificando y publicando el candidato...'
    $archivos = @(Get-ChildItem -LiteralPath $publicado -File -Recurse)
    if ($archivos.Count -ne 1 -or $archivos[0].Name -ne 'MisGastos.Instalador.exe' -or
        $archivos[0].Length -le (Get-Item -LiteralPath $msi).Length -or
        $archivos[0].VersionInfo.ProductVersion -notmatch "^$([regex]::Escape($version))(\+|$)") {
        throw 'La publicacion no contiene un unico EXE autonomo con el MSI incorporado.'
    }
    $destino = Join-Path $salida "MisGastos-$version.exe"
    $hash = (Get-FileHash -LiteralPath $archivos[0].FullName -Algorithm SHA256).Hash
    if (Test-Path -LiteralPath $destino) {
        [IO.File]::Replace($archivos[0].FullName, $destino, (Join-Path $trabajo 'candidato-anterior.exe'))
    } else {
        [IO.File]::Move($archivos[0].FullName, $destino)
    }
    Write-Host "Listo: $destino"
    Write-Host "SHA-256: $hash"
}
catch {
    [Console]::Error.WriteLine("ERROR: $($_.Exception.Message)")
    $codigo = 1
}
finally {
    Pop-Location
    if ($trabajo -and (Test-Path -LiteralPath $trabajo)) {
        $rutaReal = (Resolve-Path -LiteralPath $trabajo).ProviderPath
        if ([IO.Path]::GetDirectoryName($rutaReal) -eq (Resolve-Path -LiteralPath $salida).ProviderPath -and
            [IO.Path]::GetFileName($rutaReal) -match '^[a-f0-9]{32}$') {
            Remove-Item -LiteralPath $rutaReal -Recurse -Force -ErrorAction Continue
        }
    }
}
# El Explorador abre un CMD temporal al hacer doble clic. Mantener el resultado
# visible en ese caso sin bloquear llamadas desde una consola o automatizacion.
try {
    $consola = Get-CimInstance Win32_Process -Filter "ProcessId=$PID"
    $padre = Get-CimInstance Win32_Process -Filter "ProcessId=$($consola.ParentProcessId)"
    $origen = Get-CimInstance Win32_Process -Filter "ProcessId=$($padre.ParentProcessId)"
    if ($padre.Name -eq 'cmd.exe' -and $origen.Name -eq 'explorer.exe') {
        Read-Host 'Presiona Entrar para cerrar'
    }
} catch {
    # La deteccion de la consola es opcional y no cambia el resultado del build.
}
exit $codigo
