@echo off
setlocal
title Coppermine QA Branch
echo Enter a game branch such as main. The launcher stays installed. Save the file and run Update Coppermine.cmd.
notepad.exe "%~dp0Branch.txt"
