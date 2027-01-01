@echo off
powershell.exe -NoLogo -NoProfile -ExecutionPolicy Bypass -File "%~dp0tools\delete40\apply.ps1" -Remove
set "PATCH_RC=%ERRORLEVEL%"
pause
exit /b %PATCH_RC%
