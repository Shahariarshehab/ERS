<#
.SYNOPSIS
Restores a SQL backup file into the target database (defaults to ers_control_center).
#>
param(
    [Parameter(Mandatory = $true)]
    [string]$BackupFile,
    [string]$DbHost = $(if ($env:ERS_DB_HOST) { $env:ERS_DB_HOST } else { "127.0.0.1" }),
    [int]$DbPort = $(if ($env:ERS_DB_PORT) { [int]$env:ERS_DB_PORT } else { 3306 }),
    [string]$DbUser = $(if ($env:ERS_DB_USER) { $env:ERS_DB_USER } else { "root" }),
    [string]$DbPassword = $env:ERS_DB_PASSWORD,
    [string]$MysqlExe = $(if (Get-Command mysql -ErrorAction SilentlyContinue) { (Get-Command mysql).Source } else { "C:\xampp\mysql\bin\mysql.exe" })
)

$ErrorActionPreference = "Stop"

if (-not (Test-Path $BackupFile)) {
    throw "Backup file not found: '$BackupFile'"
}
if (-not (Test-Path $MysqlExe)) {
    throw "mysql client executable not found at '$MysqlExe'. Set -MysqlExe explicitly."
}

$argsList = @(
    "--host=$DbHost",
    "--port=$DbPort",
    "--user=$DbUser"
)

if (-not [string]::IsNullOrEmpty($DbPassword)) {
    $env:MYSQL_PWD = $DbPassword
}

try {
    Get-Content -Path $BackupFile -Raw -Encoding UTF8 | & $MysqlExe @argsList
    if ($LASTEXITCODE -ne 0) {
        throw "mysql restore exited with code $LASTEXITCODE"
    }
    Write-Output "Restore completed successfully from: $BackupFile"
} finally {
    Remove-Item Env:MYSQL_PWD -ErrorAction SilentlyContinue
}
