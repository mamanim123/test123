@echo off
setlocal
cd /d "%~dp0glasses-android"
if not exist "%JAVA_HOME%\bin\java.exe" for /d %%J in ("%USERPROFILE%\.gradle\jdks\*17*") do if exist "%%J\bin\java.exe" set "JAVA_HOME=%%J"
call build-pc.cmd both
if errorlevel 1 goto failed
if not defined ANDROID_HOME set "ANDROID_HOME=%LOCALAPPDATA%\Android\Sdk"
set /p CODE=<version-code.txt
set /a MAJOR=CODE/10, MINOR=CODE%%10
if %CODE% GEQ 40 set /a "MAJOR=4+(CODE-40)/100, MINOR=(CODE-40)%%100"
set "OUT=%~dp0dist\V%MAJOR%.%MINOR%"
if not exist "%OUT%" mkdir "%OUT%"
call "%ANDROID_HOME%\build-tools\35.0.0\apksigner.bat" verify "app\build\outputs\apk\fieldTest\app-fieldTest.apk"
if errorlevel 1 goto failed
copy /y "app\build\outputs\apk\debug\app-debug.apk" "%OUT%\MaMa-AI.apk" >nul || goto failed
copy /y "app\build\outputs\apk\fieldTest\app-fieldTest.apk" "%OUT%\MaMa-AI-Live.apk" >nul || goto failed
echo Built MaMa-AI V %MAJOR%.%MINOR% in "%OUT%"
if /i not "%~1"=="quiet" pause
exit /b 0
:failed
echo Build failed. Check the error above.
if /i not "%~1"=="quiet" pause
exit /b 1
