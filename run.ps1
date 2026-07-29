# Script de execução do Job Hunter (PowerShell)
# Carrega o .env e inicia o backend

$ErrorActionPreference = "Stop"
$root = $PSScriptRoot

# Carrega variáveis do .env
$envFile = Join-Path $root ".env"
if (Test-Path $envFile) {
    Get-Content $envFile | ForEach-Object {
        if ($_ -match '^\s*([^#][^=]*)=(.*)$') {
            [Environment]::SetEnvironmentVariable($Matches[1].Trim(), $Matches[2].Trim(), "Process")
            Write-Host "Variável carregada: $($Matches[1].Trim())"
        }
    }
} else {
    Write-Warning ".env não encontrado. Copie .env.example para .env e configure o Telegram."
}

$mvn = Join-Path $root ".tools\apache-maven-3.9.9\bin\mvn.cmd"
if (-not (Test-Path $mvn)) { $mvn = "mvn" }

Push-Location (Join-Path $root "backend")
try {
    & $mvn spring-boot:run
} finally {
    Pop-Location
}

