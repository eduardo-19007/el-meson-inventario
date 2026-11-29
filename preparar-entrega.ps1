$ErrorActionPreference = 'Stop'
function Invoke-Checked {
    param([string]$Executable, [string[]]$TaskArguments)
    & $Executable @TaskArguments
    if ($LASTEXITCODE -ne 0) { throw "El paso $Executable terminó con código $LASTEXITCODE" }
}
Push-Location -LiteralPath $PSScriptRoot
try {
    Push-Location -LiteralPath (Join-Path $PSScriptRoot 'frontend')
    try {
        Invoke-Checked 'npm.cmd' @('ci')
        Invoke-Checked 'npm.cmd' @('test','--','--watch=false')
        Invoke-Checked 'npm.cmd' @('run','build')
    } finally { Pop-Location }
    Invoke-Checked '.\mvnw.cmd' @('-Pweb','clean','verify')
    Write-Host 'Aplicativo empaquetado en target/inventario-0.0.1-SNAPSHOT.jar'
    Write-Host 'La publicación se realiza manualmente. No se inició ningún despliegue.'
} finally { Pop-Location }
