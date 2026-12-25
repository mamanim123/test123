@echo off
setlocal
cd /d "%~dp0"
if not defined ANDROID_HOME set "ANDROID_HOME=%LOCALAPPDATA%\Android\Sdk"
if not exist "%JAVA_HOME%\bin\java.exe" for /d %%J in ("%USERPROFILE%\.gradle\jdks\*17*") do if exist "%%J\bin\java.exe" set "JAVA_HOME=%%J"
set "BUILDER=gradle.bat"
for /d %%G in ("%USERPROFILE%\.gradle\wrapper\dists\gradle-8.13-bin\*") do if exist "%%G\gradle-8.13\bin\gradle.bat" set "BUILDER=%%G\gradle-8.13\bin\gradle.bat"
set "TASKS=:app:assembleDebug"
if /i "%~1"=="both" set "TASKS=:app:assembleDebug :app:assembleFieldTest"
if /i "%~1"=="live" set "TASKS=:app:assembleFieldTest"
if /i "%~1"=="update" set "TASKS=:app:assembleFieldTest"
call "%BUILDER%" %TASKS% --console plain
if errorlevel 1 exit /b 1
if /i "%~1"=="live" goto verifyLive
if /i "%~1"=="update" goto verifyLive
set "APK=app\build\outputs\apk\debug\app-debug.apk"
call "%ANDROID_HOME%\build-tools\35.0.0\apksigner.bat" verify --verbose "%APK%"
if errorlevel 1 exit /b 1
:verifyLive
if /i not "%~1"=="both" if /i not "%~1"=="live" if /i not "%~1"=="update" exit /b 0
set "APK=app\build\outputs\apk\fieldTest\app-fieldTest.apk"
call "%ANDROID_HOME%\build-tools\35.0.0\apksigner.bat" verify --verbose "%APK%"
if errorlevel 1 exit /b 1
if /i not "%~1"=="update" exit /b 0
"%ANDROID_HOME%\platform-tools\adb.exe" install -r -g "%APK%"
if errorlevel 1 exit /b 1
"%ANDROID_HOME%\platform-tools\adb.exe" shell dumpsys deviceidle whitelist +app.glasses.voice.fieldtest >nul 2>&1
if /i not "%~2"=="voice" exit /b 0
"%ANDROID_HOME%\platform-tools\adb.exe" shell mkdir -p /sdcard/Android/data/app.glasses.voice.fieldtest/files/ko
if errorlevel 1 exit /b 1
"%ANDROID_HOME%\platform-tools\adb.exe" push "..\vosk-model-small-ko-0.22\." /sdcard/Android/data/app.glasses.voice.fieldtest/files/ko/
