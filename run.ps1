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

# Frontend React (servido em /app). Sem Node instalado, o painel clássico em / continua funcionando.
$frontend = Join-Path $root "frontend"
if (Get-Command npm.cmd -ErrorAction SilentlyContinue) {
    Push-Location $frontend
    try {
        if (-not (Test-Path "node_modules")) { & npm.cmd install --no-fund --no-audit }
        & npm.cmd run build
        if ($LASTEXITCODE -ne 0) { Write-Warning "Build do frontend falhou; seguindo só com o painel clássico." }
    } finally {
        Pop-Location
    }
} else {
    Write-Warning "Node/npm não encontrado: a tela de Configurações (/app) não será gerada."
}

Push-Location (Join-Path $root "backend")
try {
    & $mvn spring-boot:run
} finally {
    Pop-Location
}

