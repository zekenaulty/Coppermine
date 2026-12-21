@echo off
setlocal
py -3 "%~dp0tools\coppermine.py" stop
set "result=%errorlevel%"
if not "%result%"=="0" pause
exit /b %result%
