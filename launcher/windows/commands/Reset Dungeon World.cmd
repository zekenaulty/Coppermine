@echo off
setlocal
title Reset Coppermine Dungeon Only
py -3 "%~dp0tools\coppermine.py" reset-dungeon
set "result=%errorlevel%"
echo.
pause
exit /b %result%
