@echo off
setlocal
title Preview Reset Coppermine Server World
py -3 "%~dp0tools\coppermine.py" reset --preview
set "result=%errorlevel%"
echo.
pause
exit /b %result%
