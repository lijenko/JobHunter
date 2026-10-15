# Redefine a senha do usuário "postgres" quando ela foi esquecida. RODE COMO ADMINISTRADOR.
#
#   powershell -ExecutionPolicy Bypass -File .\scripts\reset-postgres-password.ps1
#
# Como funciona: libera por alguns segundos o acesso sem senha SOMENTE a partir desta máquina (127.0.0.1/::1),
# define a nova senha e restaura a configuração original (sempre, mesmo se algo falhar).

param(
    [string]$Service = "postgresql-x64-17",
    [string]$DataDir = "C:\Program Files\PostgreSQL\17\data",
    [string]$Bin = "C:\Program Files\PostgreSQL\17\bin",
    [string]$User = "postgres"
)

$ErrorActionPreference = "Stop"

$isAdmin = ([Security.Principal.WindowsPrincipal][Security.Principal.WindowsIdentity]::GetCurrent()).IsInRole(
    [Security.Principal.WindowsBuiltInRole]::Administrator)
if (-not $isAdmin) {
    throw "Abra o PowerShell como Administrador (botão direito > Executar como administrador) e rode de novo."
}

$hba = Join-Path $DataDir "pg_hba.conf"
$psql = Join-Path $Bin "psql.exe"
if (-not (Test-Path $hba)) { throw "Não achei $hba. Informe -DataDir." }
if (-not (Test-Path $psql)) { throw "Não achei $psql. Informe -Bin." }

$p1 = Read-Host "Nova senha para o usuario $User" -AsSecureString
$p2 = Read-Host "Repita a nova senha" -AsSecureString
$plain1 = [Runtime.InteropServices.Marshal]::PtrToStringAuto([Runtime.InteropServices.Marshal]::SecureStringToBSTR($p1))
$plain2 = [Runtime.InteropServices.Marshal]::PtrToStringAuto([Runtime.InteropServices.Marshal]::SecureStringToBSTR($p2))
if ($plain1 -ne $plain2) { throw "As senhas não conferem." }
if ($plain1.Length -lt 8) { throw "Use pelo menos 8 caracteres." }

$backup = "$hba.bak-" + (Get-Date -Format "yyyyMMddHHmmss")
Copy-Item $hba $backup
Write-Host "Backup da configuração: $backup"

try {
    $lines = Get-Content $hba
    $changed = $lines | ForEach-Object {
        if ($_ -match '^\s*host\s+all\s+all\s+(127\.0\.0\.1/32|::1/128)\s+\S+') {
            $_ -replace '\S+\s*$', 'trust'
        } else { $_ }
    }
    Set-Content -Path $hba -Value $changed -Encoding ASCII
    Restart-Service $Service
    Start-Sleep -Seconds 3

    $escaped = $plain1.Replace("'", "''")
    "ALTER USER $User WITH PASSWORD '$escaped';" | & $psql -h 127.0.0.1 -U $User -d postgres -v ON_ERROR_STOP=1 -q -f -
    if ($LASTEXITCODE -ne 0) { throw "psql falhou (código $LASTEXITCODE)." }
    Write-Host "Senha do usuário $User redefinida."
}
finally {
    Copy-Item $backup $hba -Force
    Restart-Service $Service
    Write-Host "Configuração original restaurada e serviço reiniciado."
    $plain1 = $null; $plain2 = $null
}

Write-Host ""
Write-Host "Agora rode (sem precisar de administrador):"
Write-Host "  powershell -ExecutionPolicy Bypass -File .\scripts\setup-postgres.ps1"