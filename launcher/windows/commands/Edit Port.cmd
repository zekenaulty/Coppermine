@echo off
setlocal
title Coppermine Server Port
echo Enter one port number from 1024 to 65535. Save, then restart the server.
start "" /wait notepad.exe "%~dp0Port.txt"
py -3 "%~dp0tools\coppermine.py" address
pause
