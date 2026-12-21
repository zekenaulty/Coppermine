@echo off
setlocal
pushd "%~dp0" || exit /b 1
if exist "%ProgramFiles%\Java\jdk-21\bin\java.exe" set "JAVA_HOME=%ProgramFiles%\Java\jdk-21"
py -3 "%~dp0scripts\play_client.py"
set "result=%errorlevel%"
popd
if not "%result%"=="0" pause
exit /b %result%
