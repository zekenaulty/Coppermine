@echo off
setlocal
title Update Coppermine QA
py -3 "%~dp0tools\coppermine.py" update
set "result=%errorlevel%"
echo.
pause
exit /b %result%
