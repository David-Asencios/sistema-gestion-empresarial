param([switch]$PrimerInicio)

$ErrorActionPreference = 'Stop'
$raiz = Split-Path -Parent $PSScriptRoot
$archivo = Join-Path $raiz '.env'
if (-not (Test-Path -LiteralPath $archivo -PathType Leaf)) {
    throw 'Copia .env.example a .env y completa el usuario y la contraseña de MySQL.'
}

$variables = @{}
Get-Content -LiteralPath $archivo | ForEach-Object {
    if ($_ -match '^\s*(APP_DB_HOST|APP_DB_PORT|APP_DB_NAME|APP_DB_USERNAME|APP_DB_PASSWORD|APP_ADMIN_USERNAME)\s*=(.*)$') {
        $variables[$Matches[1]] = $Matches[2]
    }
}
if ([string]::IsNullOrWhiteSpace($variables['APP_DB_USERNAME']) -or
    [string]::IsNullOrWhiteSpace($variables['APP_DB_PASSWORD'])) {
    throw 'Completa APP_DB_USERNAME y APP_DB_PASSWORD en .env.'
}

if ($PrimerInicio) {
    $segura = Read-Host 'Contraseña temporal del administrador (12 caracteres o más)' -AsSecureString
    $variables['APP_ADMIN_PASSWORD'] = [Net.NetworkCredential]::new('', $segura).Password
}

$previas = @{}
Push-Location (Join-Path $raiz 'backend')
try {
    foreach ($nombre in $variables.Keys) {
        $previas[$nombre] = [Environment]::GetEnvironmentVariable($nombre, 'Process')
        [Environment]::SetEnvironmentVariable($nombre, $variables[$nombre], 'Process')
    }
    & .\mvnw.cmd spring-boot:run
    if ($LASTEXITCODE -ne 0) { throw "El backend terminó con código $LASTEXITCODE." }
}
finally {
    foreach ($nombre in $previas.Keys) {
        [Environment]::SetEnvironmentVariable($nombre, $previas[$nombre], 'Process')
    }
    Pop-Location
}
