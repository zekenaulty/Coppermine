@echo off
setlocal
title Coppermine Game Source Branch
py -3 "%~dp0tools\coppermine.py" edit-branch
set "result=%errorlevel%"
pause
exit /b %result%
