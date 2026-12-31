@echo off
cd /d "%~dp0"
where py >nul 2>nul
if errorlevel 1 (
    python tools\apply_diagnostic31.py
) else (
    py -3 tools\apply_diagnostic31.py
)
echo.
pause
