@echo off
setlocal
title Reset Coppermine Server World
py -3 "%~dp0tools\coppermine.py" reset
set "result=%errorlevel%"
echo.
pause
exit /b %result%
