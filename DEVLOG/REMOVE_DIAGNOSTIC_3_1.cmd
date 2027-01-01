@echo off
cd /d "%~dp0"
powershell.exe -NoProfile -ExecutionPolicy Bypass -File "%~dp0tools\apply_diagnostic31.ps1" -Remove
echo.
pause
