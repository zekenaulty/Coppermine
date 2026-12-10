@echo off
setlocal
pushd "%~dp0" || exit /b 1
if exist "%ProgramFiles%\Java\jdk-21\bin\java.exe" set "JAVA_HOME=%ProgramFiles%\Java\jdk-21"
call "%~dp0gradlew.bat" runClient -Pdemo --console=plain
set "result=%errorlevel%"
popd
if not "%result%"=="0" pause
exit /b %result%
