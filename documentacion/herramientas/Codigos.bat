@echo off
rem Abre la ventana de codigos de ExpenseFlow: licencias, renovaciones y soporte (DEC-079).
rem Pon este archivo en la misma carpeta que GeneradorLicencias.java y clave_privada.txt.
cd /d "%~dp0"
where java >nul 2>nul
if errorlevel 1 (
  echo No encuentro Java en este computador.
  pause
  exit /b 1
)
echo Abriendo la ventana de codigos. No cierres esta ventana negra mientras la uses.
java -Dfile.encoding=UTF-8 GeneradorLicencias.java ventana
if errorlevel 1 pause
