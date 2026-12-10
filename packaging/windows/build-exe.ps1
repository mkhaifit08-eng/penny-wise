# Builds a portable Windows version of Penny Wise: dist\PennyWise\PennyWise.exe
# (plus dist\PennyWise-windows.zip to share it).
#
# Needs only JDK 25 (it includes jpackage). Maven is not required: the
# Maven wrapper (mvnw.cmd) is used. No application code is changed; this
# reuses the jpackage input that pom.xml already prepares (PKG-05.1).
#
# Usage (from the project root):  .\build-exe.cmd
#   or: powershell -ExecutionPolicy Bypass -File packaging\windows\build-exe.ps1 [-SkipZip] [-Dest <folder>]
#
# If the project sits inside OneDrive, the app is built to %USERPROFILE%\PennyWise-app
# instead of .\dist: OneDrive turns freshly built runtime DLLs into cloud
# placeholders while it syncs them, and the launcher then fails with
# "Failed to launch JVM".

param([switch]$SkipZip, [string]$Dest)
$ErrorActionPreference = "Stop"
$root = Resolve-Path (Join-Path $PSScriptRoot "..\..")
Set-Location $root

# 1. Find jpackage (JAVA_HOME first, then PATH).
$jpackage = $null
if ($env:JAVA_HOME -and (Test-Path "$env:JAVA_HOME\bin\jpackage.exe")) { $jpackage = "$env:JAVA_HOME\bin\jpackage.exe" }
if (-not $jpackage) { $cmd = Get-Command jpackage.exe -ErrorAction SilentlyContinue; if ($cmd) { $jpackage = $cmd.Source } }
if (-not $jpackage) { throw "jpackage not found. Install JDK 25 (e.g. Eclipse Temurin 25) and set JAVA_HOME." }
if (-not $env:JAVA_HOME) { $env:JAVA_HOME = Split-Path (Split-Path $jpackage) }
Write-Host "Using $jpackage"

# 2. Build the app jar + JavaFX runtime jars into target\jpackage-input.
Write-Host "`n[1/3] Building with Maven wrapper..."
& .\mvnw.cmd -B -q "-DskipTests" "-Dpkg.javafx.classifier=win" package
if ($LASTEXITCODE -ne 0) { throw "Maven build failed." }
$jar = Get-ChildItem "target\SmartStudentBudgetTracker-*.jar" | Select-Object -First 1
Copy-Item $jar.FullName "target\jpackage-input\" -Force

# 3. Create the app image (a folder with PennyWise.exe and its own Java runtime).
Write-Host "[2/3] Packaging PennyWise.exe..."
$dist = Join-Path $root "dist"
$inOneDrive = @($env:OneDrive, $env:OneDriveConsumer, $env:OneDriveCommercial) | Where-Object { $_ -and "$root".StartsWith($_, [StringComparison]::OrdinalIgnoreCase) }
if ($Dest) { $dist = $Dest }
elseif ($inOneDrive) {
  $dist = Join-Path $env:USERPROFILE "PennyWise-app"
  Write-Host "Project is inside OneDrive; building to $dist so OneDrive sync cannot break the app."
}
if (Test-Path "$dist\PennyWise") { Remove-Item -Recurse -Force "$dist\PennyWise" }
New-Item -ItemType Directory -Force $dist | Out-Null
& $jpackage --type app-image `
  --input target\jpackage-input `
  --main-jar $jar.Name `
  --main-class com.errorocc8.smartstudentbudgettracker.SmartStudentBudgetTracker `
  --name PennyWise `
  --app-version 1.0.0 `
  --vendor "Penny Wise (by ERROR)" `
  --description "Penny Wise - student budget tracker" `
  --icon packaging\windows\PennyWise.ico `
  --java-options "--enable-native-access=ALL-UNNAMED" `
  --jlink-options "--strip-debug --no-man-pages --no-header-files" `
  --dest $dist
if ($LASTEXITCODE -ne 0) { throw "jpackage failed." }
# --enable-native-access is required: on JDK 25 JavaFX's native-library load
# prints a "restricted method" warning, and with no console attached (a
# double-clicked .exe) the launcher then aborts with "Failed to launch JVM".

# 4. Zip it for sharing, and keep a copy in release\ (tracked in git).
if (-not $SkipZip) {
  Write-Host "[3/3] Zipping..."
  $zip = "$dist\PennyWise-windows.zip"
  if (Test-Path $zip) { Remove-Item $zip -Force }
  Compress-Archive -Path "$dist\PennyWise" -DestinationPath $zip
  New-Item -ItemType Directory -Force "$root\release" | Out-Null
  Copy-Item $zip "$root\release\PennyWise-windows.zip" -Force
}

# 5. Desktop shortcut so the app can be opened like any other program.
$desktop = [Environment]::GetFolderPath("Desktop")
$lnk = (New-Object -ComObject WScript.Shell).CreateShortcut((Join-Path $desktop "Penny Wise.lnk"))
$lnk.TargetPath = "$dist\PennyWise\PennyWise.exe"
$lnk.WorkingDirectory = "$dist\PennyWise"
$lnk.IconLocation = "$dist\PennyWise\PennyWise.exe,0"
$lnk.Save()

Write-Host "`nDone. Launch: $dist\PennyWise\PennyWise.exe  (or the 'Penny Wise' shortcut on your Desktop)"
Write-Host "Your data and config live in: $env:LOCALAPPDATA\PennyWise"
Write-Host "For the AI Advisor, put config.txt (see config\config.txt.example) in $env:LOCALAPPDATA\PennyWise\config\"
