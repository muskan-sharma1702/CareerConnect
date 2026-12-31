@echo off
setlocal
powershell.exe -NoProfile -ExecutionPolicy RemoteSigned -File "%~dp0scripts\desktop-launcher.ps1" -Action Start %*
set "result=%ERRORLEVEL%"
if not "%result%"=="0" pause
exit /b %result%
