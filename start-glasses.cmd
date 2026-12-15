@echo off
setlocal
cd /d "%~dp0"
set "URL=http://127.0.0.1:8778"
curl.exe -fsS --max-time 2 "%URL%/health" 2>nul | findstr /i "bleak" >nul
if not errorlevel 1 goto open
set "PY=%~dp0..\myai\runtime\python\python.exe"
if exist "%PY%" (
  start "MyAI Bluetooth" /min "%PY%" -B -X utf8 bt_bridge.py 8778
) else (
  start "MyAI Bluetooth" /min py -3 -B -X utf8 bt_bridge.py 8778
)
for /l %%i in (1,1,10) do (
  timeout /t 1 /nobreak >nul
  curl.exe -fsS --max-time 2 "%URL%/health" 2>nul | findstr /i "bleak" >nul
  if not errorlevel 1 goto open
)
echo Bridge unavailable. Check Windows Python, bleak and port 8778.
pause
exit /b 1
:open
curl.exe -fsS --max-time 2 "%URL%/android-ui.js" >nul 2>nul
if errorlevel 1 (
  echo Older bridge on port 8778. Close the MyAI Bluetooth console and run this file again.
  pause
  exit /b 1
)
start "" "%URL%/dashboard.html"
