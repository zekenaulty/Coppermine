@echo off
setlocal
pushd "%~dp0" || exit /b 1
if not defined COPPERMINE_CLIENT if defined COPPERLINE_CLIENT set "COPPERMINE_CLIENT=%COPPERLINE_CLIENT%"
if not defined COPPERMINE_CLIENT if exist "D:\Coppermine\client\" set "COPPERMINE_CLIENT=D:\Coppermine\client"
if not defined COPPERMINE_CLIENT set "COPPERMINE_CLIENT=D:\Copperline\client"
python "%~dp0scripts\block_textures.py" scan --client "%COPPERMINE_CLIENT%"
set "result=%errorlevel%"
if "%result%"=="0" start "" "%~dp0.local\copperline-64x\index.html"
popd
if not "%result%"=="0" pause
exit /b %result%
