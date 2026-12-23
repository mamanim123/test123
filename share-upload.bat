@echo off
chcp 65001 >nul
setlocal
cd /d "%~dp0"

set "REPO=https://github.com/mamanim123/test123.git"
set "RBRANCH=main"

echo ============================================================
echo   MaMa-AI  ·  GitHub 공유폴더  「올리기(업로드)」
echo ------------------------------------------------------------
echo   올릴 폴더 : %CD%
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

rem ── 1) origin 원격 확인/등록 ────────────────────────────────
git remote get-url origin >nul 2>nul
if errorlevel 1 (
  git remote add origin "%REPO%"
  echo [1] origin 새로 등록했습니다.
) else (
  git remote set-url origin "%REPO%"
  echo [1] origin 주소를 확인했습니다.
)

rem ── 2) 인증 도우미 (없을 때만) ──────────────────────────────
git config --global credential.helper >nul 2>nul
if errorlevel 1 (
  git config --global credential.helper manager
  echo [2] 인증 도우미를 등록했습니다. 처음 올릴 때 GitHub 로그인 창이 한 번 뜹니다.
) else (
  echo [2] 인증 도우미가 이미 설정되어 있습니다.
)

rem ── 3) 원격 저장소 통째 백업 (처음 한 번, archive 폴더) ──────
if not exist "archive\backups" mkdir "archive\backups"
if not exist "archive\backups\test123-mirror.git" (
  echo [3] 원격 저장소를 백업하는 중... ^(처음 한 번만, 잠시 기다리세요^)
  git clone --mirror "%REPO%" "archive\backups\test123-mirror.git" >nul 2>nul
)
if exist "archive\backups\test123-mirror.git" (
  echo [3] 원격 백업 확인: archive\backups\test123-mirror.git
) else (
  echo [3] 원격 백업 건너뜀 ^(이미 있거나 접속 불가^)
)

rem ── 4) 변경 파일 모두 담기 ─────────────────────────────────
echo [4] 변경된 파일을 모으는 중...
git add -A
if errorlevel 1 (
  echo [중지] 파일을 모으지 못했습니다.
  pause
  exit /b 1
)

rem ── 5) 90MB 초과 파일 차단 (GitHub는 100MB 넘으면 거부) ─────
powershell -NoProfile -ExecutionPolicy Bypass -Command ^
 "$bad=@(); foreach($f in (git diff --cached --name-only)){ if(Test-Path -LiteralPath $f){ $s=(Get-Item -LiteralPath $f).Length; if($s -gt 90MB){ $bad+=('{0:N1} MB  {1}' -f ($s/1MB),$f) } } }; if($bad.Count -gt 0){ Write-Host ''; Write-Host '[STOP] These files are over 90MB and GitHub will reject them:'; $bad | ForEach-Object { Write-Host '   ' $_ }; Write-Host '   Add them to .gitignore and run again.'; exit 1 }"
if errorlevel 1 (
  echo.
  echo [중지] 위 파일을 .gitignore 에 추가한 뒤 다시 실행하세요.
  pause
  exit /b 1
)
echo [5] 큰 파일 검사 통과.

rem ── 6) 커밋 ────────────────────────────────────────────────
git commit -m "share upload" >nul 2>nul
if errorlevel 1 (
  echo [6] 새로 커밋할 변경은 없습니다. 지금 상태 그대로 올립니다.
) else (
  echo [6] 커밋 완료.
)

rem ── 7) 강제 푸시 (GitHub 쪽 기존 파일은 모두 지워지고 이 폴더 내용으로 교체) ──
echo [7] GitHub로 올리는 중... ^(원격의 기존 파일은 이 내용으로 교체됩니다^)
git push -f origin "HEAD:refs/heads/%RBRANCH%"
if errorlevel 1 (
  echo.
  echo [실패] 올리지 못했습니다. 확인할 것:
  echo    - GitHub 로그인 창에서 로그인/승인을 했는지
  echo    - 인터넷 연결
  echo    - 토큰을 쓴다면 만료되지 않았는지 ^(repo 권한 필요^)
  pause
  exit /b 1
)
echo [7] 올리기 완료.
echo.

rem ── 8) 결과 확인 ───────────────────────────────────────────
echo [8] 방금 올린 커밋:
git log --oneline -1
echo.
echo     GitHub 브랜치 목록:
git ls-remote --heads origin
echo.

rem ── 9) 옛 브랜치 정리 여부 ─────────────────────────────────
echo     master / TEST 브랜치에는 예전 파일이 남아 있습니다.
choice /c YN /n /m "     이 두 브랜치도 지울까요? (Y=지움 / N=그대로) "
if errorlevel 2 goto done
git push origin --delete master >nul 2>nul
git push origin --delete TEST >nul 2>nul
echo     옛 브랜치를 정리했습니다. ^(실패해도 올리기에는 영향 없음^)

:done
echo.
echo ============================================================
echo   완료. 이제 집에서 share-download.bat 을 실행하면 받아집니다.
echo ============================================================
pause
