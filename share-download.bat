@echo off
chcp 65001 >nul
setlocal
cd /d "%~dp0"

set "REPO=https://github.com/mamanim123/test123.git"
set "RBRANCH=main"

echo ============================================================
echo   MaMa-AI  ·  GitHub 공유폴더  「가져오기(다운로드)」
echo ------------------------------------------------------------
echo   받을 폴더 : %CD%
echo   저장소    : %REPO%
echo   브랜치    : %RBRANCH%
echo ============================================================
echo.

where git >nul 2>nul
if errorlevel 1 (
  echo [중지] Git이 설치되어 있지 않습니다.
  echo        https://git-scm.com/download/win 에서 설치한 뒤 다시 실행하세요.
  pause
  exit /b 1
)

rem ── 아직 저장소가 아니면: 원격을 그대로 받아온다 ────────────
if not exist ".git" (
  echo [1] 이 폴더에 저장소가 없어 GitHub 내용을 통째로 받아옵니다...
  git init -q
  git remote add origin "%REPO%"
  git fetch origin %RBRANCH%
  if errorlevel 1 (
    echo [실패] 받아오지 못했습니다. 인터넷 연결을 확인하세요.
    pause
    exit /b 1
  )
  git checkout -f -B %RBRANCH% origin/%RBRANCH%
  if errorlevel 1 (
    echo [실패] 파일을 펼치지 못했습니다.
    pause
    exit /b 1
  )
  echo [1] 받기 완료.
  goto done
)

rem ── 이미 저장소면: origin 확인 ──────────────────────────────
git remote get-url origin >nul 2>nul
if errorlevel 1 (
  git remote add origin "%REPO%"
) else (
  git remote set-url origin "%REPO%"
)

rem ── 내 로컬 변경은 따로 보관 (집에서 고친 파일이 사라지지 않게) ──
echo [2] 이 PC에서 고친 내용을 보관하는 중...
git add -A >nul 2>nul
git commit -m "local changes before download" >nul 2>nul
if errorlevel 1 echo     (새로 커밋할 로컬 변경은 없습니다^)

rem ── 가져오기 ────────────────────────────────────────────────
echo [3] GitHub에서 가져오는 중...
git fetch origin %RBRANCH%
if errorlevel 1 (
  echo [실패] 가져오지 못했습니다. 인터넷 연결을 확인하세요.
  pause
  exit /b 1
)

git checkout -B %RBRANCH% origin/%RBRANCH%
if errorlevel 1 (
  echo [경고] 자동 전환이 막혔습니다. 아래 내용을 확인하세요:
  git status -sb
  echo.
  echo   해결: 이 PC에서 고친 내용을 남기고 싶으면
  echo         git stash   ^(또는 git checkout . ^) 후 이 배치파일을 다시 실행하세요.
  pause
  exit /b 1
)

echo.
echo [4] 받은 최신 커밋:
git log --oneline -1
echo.
echo     바뀐 파일:
git show --stat --oneline -1
echo.

:done
echo ============================================================
echo   완료. 이제 빌드/실행하시면 됩니다.
echo   - PC 브리지 실행 : start-glasses.cmd
echo   - APK 빌드       : build-mama.bat
echo ============================================================
pause
