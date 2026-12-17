@echo off
setlocal EnableExtensions
cd /d "%~dp0"
set "APK=%~dp0restore-4.10\MaMa-AI.apk"
set "ADB=%LOCALAPPDATA%\Android\Sdk\platform-tools\adb.exe"
powershell -NoProfile -Command "if ((Get-FileHash -LiteralPath $env:APK -ErrorAction Stop).Hash -ne 'E0AD345BFF8B6397A6813FDCAADC12634B86AC11E7F1DC5D42FCC0217492D4AF'){exit 1}"
if errorlevel 1 exit /b 1
echo Recovery APK verified.
if /i "%~1"=="check" exit /b 0
if not exist "%ADB%" exit /b 2
"%ADB%" get-serialno || exit /b 3
"%ADB%" shell dumpsys package app.glasses.voice | findstr /C:"versionName=4.11" >nul || exit /b 4
"%ADB%" shell dumpsys package app.glasses.voice | findstr /C:"versionCode=51 " >nul || exit /b 5
echo Replace MaMa-AI 4.11 with 4.10-restore? This does not restore old data.
choice /C YN /N /M "Press Y to restore or N to cancel: "
if not "%errorlevel%"=="1" exit /b 6
"%ADB%" install -r "%APK%" || exit /b 7
"%ADB%" shell dumpsys package app.glasses.voice | findstr /C:"versionName=4.10-restore"
