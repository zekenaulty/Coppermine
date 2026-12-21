@echo off
setlocal
title Preview Coppermine Dungeon Reset
py -3 "%~dp0tools\coppermine.py" reset-dungeon --preview
set "result=%errorlevel%"
echo.
pause
exit /b %result%
