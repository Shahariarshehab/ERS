# Builds a standalone Windows desktop app ("999 Dhaka Command.exe") with embedded Java runtime
# and creates Desktop + Start Menu shortcuts sharing d:\ERS\data\mariadb.
$ErrorActionPreference = 'Stop'

$projectRoot = Split-Path -Parent $MyInvocation.MyCommand.Path
Set-Location $projectRoot

Write-Host '[1/4] Building JAR and collecting runtime dependencies...' -ForegroundColor Cyan
$appInput = Join-Path $projectRoot 'target\app-input'
if (Test-Path $appInput) { Remove-Item -Path $appInput -Recurse -Force }
New-Item -ItemType Directory -Path $appInput -Force | Out-Null

& cmd /c "`"$projectRoot\mvnw.cmd`" -DskipTests package dependency:copy-dependencies -DincludeScope=runtime `"-DoutputDirectory=$appInput`""
if ($LASTEXITCODE -ne 0) { throw "Maven package failed with exit code $LASTEXITCODE" }

$mainJar = Join-Path $projectRoot 'target\emergency-response-system-1.0.0.jar'
if (-not (Test-Path $mainJar)) { throw "Built JAR not found: $mainJar" }
Copy-Item -Path $mainJar -Destination $appInput -Force

Write-Host '[2/4] Packaging standalone desktop application with jpackage...' -ForegroundColor Cyan
$distDir = Join-Path $projectRoot 'dist'
$appOutDir = Join-Path $distDir '999 Dhaka Command'
if (Test-Path $appOutDir) { Remove-Item -Path $appOutDir -Recurse -Force }
New-Item -ItemType Directory -Path $distDir -Force | Out-Null

$jpackageExe = 'jpackage'
if ($env:JAVA_HOME -and (Test-Path "$env:JAVA_HOME\bin\jpackage.exe")) {
    $jpackageExe = "$env:JAVA_HOME\bin\jpackage.exe"
}

$icoPath = Join-Path $projectRoot 'frontend\resources\images\app-icon.ico'
& $jpackageExe `
    --type app-image `
    --name '999 Dhaka Command' `
    --app-version '1.0.0' `
    --vendor 'Dhaka Control Center' `
    --description '999 Emergency Response & Ambulance Dispatch Management System' `
    --input $appInput `
    --main-jar 'emergency-response-system-1.0.0.jar' `
    --main-class 'com.emergency.Main' `
    --icon $icoPath `
    --dest $distDir `
    --java-options '-Dfile.encoding=UTF-8' `
    --java-options '--enable-native-access=ALL-UNNAMED'
if ($LASTEXITCODE -ne 0) { throw "jpackage failed with exit code $LASTEXITCODE" }

$exePath = Join-Path $appOutDir '999 Dhaka Command.exe'
if (-not (Test-Path $exePath)) { throw "Packaged executable not found: $exePath" }

Write-Host '[3/4] Creating Desktop and Start Menu shortcuts...' -ForegroundColor Cyan
$shell = New-Object -ComObject WScript.Shell

$desktopLink = Join-Path ([Environment]::GetFolderPath('Desktop')) '999 Dhaka Command.lnk'
$scDesktop = $shell.CreateShortcut($desktopLink)
$scDesktop.TargetPath = $exePath
$scDesktop.WorkingDirectory = $projectRoot
$scDesktop.IconLocation = "$exePath,0"
$scDesktop.Description = '999 Emergency Response & Ambulance Dispatch Management System'
$scDesktop.Save()

$startMenuDir = Join-Path ([Environment]::GetFolderPath('Programs')) ''
$startMenuLink = Join-Path $startMenuDir '999 Dhaka Command.lnk'
$scStart = $shell.CreateShortcut($startMenuLink)
$scStart.TargetPath = $exePath
$scStart.WorkingDirectory = $projectRoot
$scStart.IconLocation = "$exePath,0"
$scStart.Description = '999 Emergency Response & Ambulance Dispatch Management System'
$scStart.Save()

Write-Host '[4/4] Done!' -ForegroundColor Green
Write-Host "  App EXE    : $exePath"
Write-Host "  Desktop    : $desktopLink"
Write-Host "  Start Menu : $startMenuLink"
