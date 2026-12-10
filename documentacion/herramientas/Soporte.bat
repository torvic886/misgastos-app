@echo off
rem Genera un codigo de desbloqueo de soporte de ExpenseFlow (DEC-027).
rem Pon este archivo en la misma carpeta que GeneradorLicencias.java y clave_privada.txt.
cd /d "%~dp0"
chcp 65001 >nul
echo.
set /p SOLICITUD=Codigo de solicitud que te dio el cliente (ej. S-7KQ2-M9XA):
set /p NOTA=Para quien es (opcional, ej. Casino Centro):
echo.
java GeneradorLicencias.java soporte "%SOLICITUD%" "%NOTA%"
echo.
pause
