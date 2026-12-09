param([string] $MsiAnterior)
$ErrorActionPreference = 'Stop'
$raiz = (Resolve-Path -LiteralPath (Join-Path $PSScriptRoot '../..')).ProviderPath
$version = (Get-Content -LiteralPath (Join-Path $raiz 'instalador/version.txt') -Raw).Trim()
$prueba = Join-Path $raiz ('target/sandbox-instalador/' + [guid]::NewGuid().ToString('N'))
$entrada = Join-Path $prueba 'entrada'
$evidencia = Join-Path $prueba 'evidencia'
New-Item -ItemType Directory -Path $entrada, $evidencia -Force | Out-Null
Copy-Item -LiteralPath (Join-Path $raiz "target/installer-modern/MisGastos-$version.exe") -Destination $entrada
Copy-Item -LiteralPath (Join-Path $PSScriptRoot 'Validar.ps1') -Destination $entrada
if ($MsiAnterior) {
    Copy-Item -LiteralPath (Resolve-Path -LiteralPath $MsiAnterior).ProviderPath -Destination (Join-Path $entrada 'anterior.msi')
}
$origenSeguro = [Security.SecurityElement]::Escape($entrada)
$evidenciaSegura = [Security.SecurityElement]::Escape($evidencia)
$configuracion = Join-Path $prueba 'Validar.wsb'
@"
<Configuration>
  <Networking>Disable</Networking>
  <MappedFolders>
    <MappedFolder><HostFolder>$origenSeguro</HostFolder><SandboxFolder>C:\MisGastosEntrada</SandboxFolder><ReadOnly>true</ReadOnly></MappedFolder>
    <MappedFolder><HostFolder>$evidenciaSegura</HostFolder><SandboxFolder>C:\MisGastosEvidencia</SandboxFolder><ReadOnly>false</ReadOnly></MappedFolder>
  </MappedFolders>
  <LogonCommand><Command>powershell.exe -NoProfile -ExecutionPolicy Bypass -File C:\MisGastosEntrada\Validar.ps1</Command></LogonCommand>
</Configuration>
"@ | Set-Content -LiteralPath $configuracion -Encoding UTF8
Write-Output $configuracion
