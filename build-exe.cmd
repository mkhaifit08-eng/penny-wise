@echo off
rem Double-click to build dist\PennyWise\PennyWise.exe (needs JDK 25).
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0packaging\windows\build-exe.ps1" %*
echo.
pause
