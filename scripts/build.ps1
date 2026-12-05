# Builds both editions (offline / online) and copies the APKs into dist/.
#
#   build.cmd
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
if (-not (Test-Path $gradle)) { throw 'Gradle 缺失，请先运行: python scripts/download_toolchain.py' }
if (-not (Test-Path (Join-Path $root 'local.properties'))) { throw 'local.properties 缺失（sdk.dir）' }

# -g keeps the Gradle cache inside the repo instead of %USERPROFILE%\.gradle.
[string[]]$arguments = @(
    '-p', $root,
    '-g', (Join-Path $root '.gradle-home'),
    '--console=plain'
)
if ($Clean) { $arguments += 'clean' }
$arguments += 'assembleOfflineRelease'
$arguments += 'assembleOnlineRelease'

& $gradle @arguments
if ($LASTEXITCODE -ne 0) { throw "Gradle build failed with exit code $LASTEXITCODE" }

$version = (Select-String -Path (Join-Path $root 'app\build.gradle.kts') -Pattern 'versionName = "([^"]+)"').Matches[0].Groups[1].Value
$dist = Join-Path $root 'dist'
New-Item -ItemType Directory -Force -Path $dist | Out-Null

foreach ($edition in @('offline', 'online')) {
    $apk = Join-Path $root "app\build\outputs\apk\$edition\release\app-$edition-release.apk"
    if (-not (Test-Path $apk)) { throw "APK not found: $apk" }
    $target = Join-Path $dist "MangaShelf-v$version-$edition.apk"
    Copy-Item $apk $target -Force
    $size = [math]::Round((Get-Item $target).Length / 1MB, 1)
    Write-Host "APK -> $target ($size MB)"
}
