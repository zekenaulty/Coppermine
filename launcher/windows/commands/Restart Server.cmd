@echo off
setlocal
title Restart Coppermine Server
py -3 "%~dp0tools\coppermine.py" restart
set "result=%errorlevel%"
if not "%result%"=="0" pause
exit /b %result%
