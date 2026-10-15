# Script de execução do Job Hunter (PowerShell)
# Carrega o .env e inicia o backend. Com DB_URL no .env usa PostgreSQL; sem, usa o H2 local (backend\data).
#
#   .\run.ps1                       # inicia normalmente
#   .\run.ps1 -MigrateFromH2        # (uma vez) copia os dados do H2 para o PostgreSQL e inicia
#   .\run.ps1 -MigrateFromH2 -Overwrite   # idem, apagando antes o que já existir no PostgreSQL

param(
    [switch]$MigrateFromH2,
    [switch]$Overwrite
)

$ErrorActionPreference = "Stop"
$root = $PSScriptRoot

# Acentos corretos no log (o Java escreve em UTF-8; o console do Windows usa outra página de código)
[Console]::OutputEncoding = [Text.Encoding]::UTF8
$env:JAVA_TOOL_OPTIONS = (("$env:JAVA_TOOL_OPTIONS -Dstdout.encoding=UTF-8 -Dstderr.encoding=UTF-8").Trim())

# Carrega variáveis do .env
$envFile = Join-Path $root ".env"
if (Test-Path $envFile) {
    Get-Content $envFile -Encoding UTF8 | ForEach-Object {
        if ($_ -match '^\s*([^#][^=]*)=(.*)$') {
            [Environment]::SetEnvironmentVariable($Matches[1].Trim(), $Matches[2].Trim(), "Process")
            Write-Host "Variável carregada: $($Matches[1].Trim())"
        }
    }
} else {
    Write-Warning ".env não encontrado. Copie .env.example para .env e configure o Telegram."
}

# Banco: PostgreSQL quando DB_URL estiver definido (veja scripts\setup-postgres.ps1)
if ($env:DB_URL) {
    if (-not $env:SPRING_PROFILES_ACTIVE) { $env:SPRING_PROFILES_ACTIVE = "postgres" }
    Write-Host "Banco: PostgreSQL ($env:DB_URL)"
} else {
    Write-Host "Banco: H2 local (backend\data\jobhunter.mv.db)"
}

if ($MigrateFromH2) {
    if (-not $env:DB_URL) { throw "Defina DB_URL no .env antes (rode .\scripts\setup-postgres.ps1)." }
    $h2 = Join-Path $root "backend\data\jobhunter.mv.db"
    if (-not (Test-Path $h2)) { throw "Banco H2 não encontrado em $h2" }
    # Importa de uma cópia: o arquivo original fica intacto e serve de backup.
    $backupDir = Join-Path $root "backend\data\backup"
    New-Item -ItemType Directory -Force $backupDir | Out-Null
    $copy = Join-Path $backupDir ("jobhunter-" + (Get-Date -Format "yyyyMMdd-HHmmss") + ".mv.db")
    Copy-Item $h2 $copy
    Write-Host "Cópia do H2 para importação: $copy"
    $env:MIGRATE_FROM_H2 = $copy
    if ($Overwrite) { $env:MIGRATE_OVERWRITE = "true" }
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