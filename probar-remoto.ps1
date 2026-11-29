[CmdletBinding()]
param(
    [string]$Servidor = 'db83761.public.databaseasp.net',
    [string]$Base = 'db83761',
    [string]$Usuario = 'db83761',
    [ValidateRange(1024,65535)][int]$Puerto = 8081
)
$ErrorActionPreference = 'Stop'
if ($Servidor -notmatch '^[a-zA-Z0-9.-]+$' -or $Base -notmatch '^[a-zA-Z0-9_]+$') {
    throw 'El servidor o el nombre de base no tiene un formato valido.'
}
$jarPath = Join-Path $PSScriptRoot 'target\inventario-0.0.1-SNAPSHOT.jar'
if (!(Test-Path -LiteralPath $jarPath)) { throw 'Primero genere el paquete con preparar-entrega.ps1.' }
if (!(Get-Command java -ErrorAction SilentlyContinue)) { throw 'No se encontro Java. Instale Java 21 o superior.' }
$passwordInput = Read-Host "Contrasena SQL de $Usuario en MonsterASP.NET (no la del aplicativo)" -AsSecureString
if ($passwordInput.Length -eq 0) { $passwordInput.Dispose(); throw 'Debe ingresar la contrasena de la base remota.' }
$previousPassword = [Environment]::GetEnvironmentVariable('SPRING_DATASOURCE_PASSWORD','Process')
Push-Location -LiteralPath $PSScriptRoot
try {
    $env:SPRING_DATASOURCE_PASSWORD = [System.Net.NetworkCredential]::new('', $passwordInput).Password
    $jdbcUrl = "jdbc:sqlserver://${Servidor}:1433;databaseName=$Base;encrypt=true;trustServerCertificate=false;loginTimeout=30"
    Write-Host "Base remota: $Base en $Servidor"
    Write-Host "Cuando termine el arranque, abra http://localhost:$Puerto"
    Write-Host 'Use las credenciales habituales del aplicativo. Detenga esta prueba con Ctrl+C.'
    $javaArguments = @('-jar', $jarPath,
        '--spring.profiles.active=remoto',
        '--spring.config.location=classpath:/application.properties',
        "--spring.datasource.url=$jdbcUrl",
        "--spring.datasource.username=$Usuario",
        '--spring.jpa.hibernate.ddl-auto=validate',
        '--spring.datasource.hikari.maximum-pool-size=3',
        '--spring.datasource.hikari.minimum-idle=0',
        '--server.address=127.0.0.1',
        "--server.port=$Puerto",
        '--app.jwt.secure-cookie=false')
    & java @javaArguments
    if ($LASTEXITCODE -ne 0) { throw 'El aplicativo no pudo iniciar. Revise el error anterior sin compartir contrasenas.' }
} finally {
    [Environment]::SetEnvironmentVariable('SPRING_DATASOURCE_PASSWORD',$previousPassword,'Process')
    $passwordInput.Dispose()
    Pop-Location
}