@echo off
setlocal
pushd "%~dp0" || exit /b 1
if not defined COPPERLINE_CLIENT set "COPPERLINE_CLIENT=D:\Copperline\client"
python "%~dp0scripts\block_textures.py" scan --client "%COPPERLINE_CLIENT%"
set "result=%errorlevel%"
if "%result%"=="0" start "" "%~dp0.local\copperline-64x\index.html"
popd
if not "%result%"=="0" pause
exit /b %result%
