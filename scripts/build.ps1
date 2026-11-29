# Builds the signed release APK and copies it into dist/.
#
#   build.cmd                 (recommended, bypasses the PS execution policy)
#   powershell -ExecutionPolicy Bypass -File scripts\build.ps1
#   powershell -ExecutionPolicy Bypass -File scripts\build.ps1 -Clean
#
[CmdletBinding()]
param([switch]$Clean)

$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot

if (-not $env:JAVA_HOME) {
    $java = Get-Command java -ErrorAction SilentlyContinue
    if ($java) { $env:JAVA_HOME = Split-Path -Parent (Split-Path -Parent $java.Source) }
}

$gradle = Join-Path $root '.toolchain\gradle-8.9\bin\gradle.bat'
if (-not (Test-Path $gradle)) { throw 'Gradle missing - run: python scripts/download_toolchain.py' }
if (-not (Test-Path (Join-Path $root 'local.properties'))) { throw 'local.properties missing (sdk.dir)' }

# -g keeps the Gradle cache inside the repo instead of %USERPROFILE%\.gradle.
# It is passed on the command line (not via env) so a reused daemon can't hold a
# stale value.
[string[]]$arguments = @(
    '-p', $root,
    '-g', (Join-Path $root '.gradle-home'),
    '--console=plain'
)
if ($Clean) { $arguments += 'clean' }
$arguments += 'assembleRelease'

& $gradle @arguments
if ($LASTEXITCODE -ne 0) { throw "Gradle build failed with exit code $LASTEXITCODE" }

$apk = Join-Path $root 'app\build\outputs\apk\release\app-release.apk'
if (-not (Test-Path $apk)) { throw "APK not found: $apk" }

$version = (Select-String -Path (Join-Path $root 'app\build.gradle.kts') -Pattern 'versionName = "([^"]+)"').Matches[0].Groups[1].Value
$dist = Join-Path $root 'dist'
New-Item -ItemType Directory -Force -Path $dist | Out-Null
$target = Join-Path $dist "MangaShelf-v$version.apk"
Copy-Item $apk $target -Force

$size = [math]::Round((Get-Item $target).Length / 1MB, 1)
Write-Host "APK -> $target ($size MB)"
