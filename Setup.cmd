@echo off
setlocal
rem This checkout supplies the launcher only. The sibling source clone supplies the game.
for %%I in ("%~dp0.") do if /i not "%%~nxI"==".launcher" (
    echo Clone the launcher into .launcher in an empty folder first.
    exit /b 1
)
if not exist "%~dp0.git\" (
    echo Run this command from a .launcher Git clone. See launcher/windows/README.md.
    exit /b 1
)
git -C "%~dp0." sparse-checkout set launcher/windows
if errorlevel 1 exit /b 1
python "%~dp0launcher\windows\install.py" "%~dp0.." %*
exit /b %errorlevel%
