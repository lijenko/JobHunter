# Cria o banco e o usuário do Job Hunter no PostgreSQL local e grava DB_URL/DB_USERNAME/DB_PASSWORD no .env.
# A senha do superusuário (postgres) é pedida pelo próprio psql e não fica salva em lugar nenhum.
# Pode rodar de novo: não recria o que já existe (só gera uma nova senha para o usuário da aplicação).
#
#   .\scripts\setup-postgres.ps1
#   .\scripts\setup-postgres.ps1 -Port 5433 -SuperUser postgres -Database jobhunter -AppUser jobhunter

param(
    [string]$PgHost = "localhost",
    [int]$Port = 5432,
    [string]$SuperUser = "postgres",
    [string]$Database = "jobhunter",
    [string]$AppUser = "jobhunter"
)

$ErrorActionPreference = "Stop"
$root = Split-Path $PSScriptRoot -Parent

if ($Database -notmatch '^[a-z_][a-z0-9_]*$' -or $AppUser -notmatch '^[a-z_][a-z0-9_]*$') {
    throw "Use só letras minúsculas, números e _ no nome do banco e do usuário."
}

$psql = (Get-Command psql.exe -ErrorAction SilentlyContinue).Source
if (-not $psql) {
    $psql = Get-ChildItem "C:\Program Files\PostgreSQL\*\bin\psql.exe" -ErrorAction SilentlyContinue |
        Sort-Object FullName -Descending | Select-Object -First 1 -ExpandProperty FullName
}
if (-not $psql) { throw "psql.exe não encontrado. Instale o PostgreSQL ou coloque a pasta bin no PATH." }

# Senha aleatória para o usuário da aplicação (só letras e números: sem escape no SQL nem no .env)
$chars = [char[]]'ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789'
$bytes = New-Object byte[] 32
[Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($bytes)
$appPassword = -join ($bytes | ForEach-Object { $chars[$_ % $chars.Length] })

$sql = @"
SELECT 'CREATE ROLE $AppUser LOGIN' WHERE NOT EXISTS (SELECT FROM pg_roles WHERE rolname = '$AppUser')\gexec
ALTER ROLE $AppUser LOGIN PASSWORD '$appPassword';
SELECT 'CREATE DATABASE $Database OWNER $AppUser ENCODING ''UTF8''' WHERE NOT EXISTS (SELECT FROM pg_database WHERE datname = '$Database')\gexec
"@
$sqlFile = Join-Path $env:TEMP "jobhunter-setup-$([guid]::NewGuid()).sql"
[IO.File]::WriteAllText($sqlFile, $sql, (New-Object Text.UTF8Encoding($false)))
try {
    Write-Host "Conectando em ${PgHost}:$Port como $SuperUser (o psql vai pedir a senha)..."
    & $psql -h $PgHost -p $Port -U $SuperUser -d postgres -v ON_ERROR_STOP=1 -q -f $sqlFile
    if ($LASTEXITCODE -ne 0) { throw "psql falhou (código $LASTEXITCODE)." }
} finally {
    Remove-Item $sqlFile -Force -ErrorAction SilentlyContinue
}

# Grava/atualiza as variáveis no .env (sem mexer nas outras linhas)
$envFile = Join-Path $root ".env"
$lines = New-Object 'System.Collections.Generic.List[string]'
if (Test-Path $envFile) { foreach ($l in [IO.File]::ReadAllLines($envFile)) { $lines.Add($l) } }
$values = [ordered]@{
    DB_URL      = "jdbc:postgresql://${PgHost}:$Port/$Database"
    DB_USERNAME = $AppUser
    DB_PASSWORD = $appPassword
}
foreach ($key in $values.Keys) {
    $index = -1
    for ($i = 0; $i -lt $lines.Count; $i++) { if ($lines[$i] -match "^\s*$key\s*=") { $index = $i } }
    if ($index -ge 0) { $lines[$index] = "$key=$($values[$key])" } else { $lines.Add("$key=$($values[$key])") }
}
[IO.File]::WriteAllLines($envFile, $lines, (New-Object Text.UTF8Encoding($false)))

Write-Host ""
Write-Host "Banco '$Database' e usuário '$AppUser' prontos. DB_URL, DB_USERNAME e DB_PASSWORD gravados no .env."
Write-Host "Próximo passo (uma vez): .\run.ps1 -MigrateFromH2   # copia os dados do H2 para o PostgreSQL"
