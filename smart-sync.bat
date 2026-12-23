@echo off
setlocal EnableExtensions
cd /d "%~dp0"
chcp 65001 >nul

where powershell.exe >nul 2>&1
if errorlevel 1 (
    echo PowerShell is required to run this tool.
    pause
    exit /b 1
)

rem MaMa-AI(스마트앱) 공유 저장소 동기화 도구
rem 저장소: https://github.com/mamanim123/test123.git
rem 실제 작업은 같은 폴더의 git-sync.ps1 이 수행한다.
rem 비상 롤백: smart-sync.bat -rollback   또는   smart-sync.bat -rollback 2
powershell.exe -NoLogo -NoProfile -ExecutionPolicy Bypass -File "%~dp0git-sync.ps1" %*
set "SYNC_EXIT_CODE=%ERRORLEVEL%"
endlocal & exit /b %SYNC_EXIT_CODE%
