@echo off
setlocal
python "%~dp0save.py" "D:\Copperline Assets"
if errorlevel 1 (
    pause
    exit /b 1
)
start "" "D:\Copperline Assets"
