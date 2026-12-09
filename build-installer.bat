@echo off
setlocal
powershell.exe -NoProfile -ExecutionPolicy Bypass -File "%~dp0instalador\Construir.ps1"
exit /b %ERRORLEVEL%
