@echo off
rem One-click build: bypasses the PowerShell execution policy for this script only.
rem Output: dist\MangaShelf-v<version>.apk
setlocal
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0scripts\build.ps1" %*
if errorlevel 1 (
  echo.
  echo BUILD FAILED
  exit /b 1
)
echo.
echo BUILD OK
endlocal
