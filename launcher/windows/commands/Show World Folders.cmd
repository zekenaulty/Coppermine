@echo off
setlocal
title Coppermine World Folders
py -3 "%~dp0tools\coppermine.py" worlds
set "result=%errorlevel%"
echo.
pause
exit /b %result%
