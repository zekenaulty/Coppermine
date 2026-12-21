@echo off
setlocal
title Coppermine Server Port
py -3 "%~dp0tools\coppermine.py" edit-port
set "result=%errorlevel%"
pause
exit /b %result%
