<#
.SYNOPSIS
Creates a timestamped logical SQL backup of the ers_control_center database.
#>
param(
    [string]$DbHost = $(if ($env:ERS_DB_HOST) { $env:ERS_DB_HOST } else { "127.0.0.1" }),
    [int]$DbPort = $(if ($env:ERS_DB_PORT) { [int]$env:ERS_DB_PORT } else { 3306 }),
    [string]$DbName = $(if ($env:ERS_DB_NAME) { $env:ERS_DB_NAME } else { "ers_control_center" }),
    [string]$DbUser = $(if ($env:ERS_DB_USER) { $env:ERS_DB_USER } else { "root" }),
    [string]$DbPassword = $env:ERS_DB_PASSWORD,
    [string]$DumpExe = $(if (Get-Command mysqldump -ErrorAction SilentlyContinue) { (Get-Command mysqldump).Source } else { "C:\xampp\mysql\bin\mysqldump.exe" }),
    [string]$OutputDir = (Join-Path (Split-Path $PSScriptRoot -Parent) "backups")
)

$ErrorActionPreference = "Stop"

if (-not (Test-Path $DumpExe)) {
    throw "mysqldump executable not found at '$DumpExe'. Set -DumpExe explicitly."
}

New-Item -ItemType Directory -Force -Path $OutputDir | Out-Null
$timestamp = Get-Date -Format "yyyyMMdd_HHmmss"
$backupFile = Join-Path $OutputDir "${DbName}_${timestamp}.sql"

$argsList = @(
    "--host=$DbHost",
    "--port=$DbPort",
    "--user=$DbUser",
    "--single-transaction",
    "--routines",
    "--triggers",
    "--databases", $DbName,
    "--result-file=$backupFile"
)

if (-not [string]::IsNullOrEmpty($DbPassword)) {
    $env:MYSQL_PWD = $DbPassword
}

try {
    & $DumpExe @argsList
    if ($LASTEXITCODE -ne 0) {
        throw "mysqldump exited with code $LASTEXITCODE"
    }
    Write-Output "Backup created successfully: $backupFile"
} finally {
    Remove-Item Env:MYSQL_PWD -ErrorAction SilentlyContinue
}
