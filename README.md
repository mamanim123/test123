# MaMa-AI

스마트안경(`SKY AI Glasses A1`) 촬영과 블루투스 이어폰 음성 질의응답(Gemini Live / GPT Realtime + 로컬 Vosk 한국어 호출어)을 결합한 핸즈프리 AI 음성 비서 프로젝트입니다.

- **Android 앱 (`glasses-android/`)**: `app.glasses.voice` (Debug) / `app.glasses.voice.fieldtest` (Live 실기용)
- **공용 대시보드 (`dashboard.html`, `dashboard.js`, `dashboard.css` 외)**: PC 브라우저와 Android WebView가 동일 화면·기기 프로필을 공유
- **PC 로컬 브리지 (`bt_bridge.py`)**: 포트 `8778` (`http://127.0.0.1:8778/dashboard.html`) BLE 스캔·기기 프로필·업데이트 서버
- **기기 프로필 (`devices/*.json`)**: 제품별 식별 정보 및 지원 기능 정의

## 실행 및 빌드

### PC 브리지 실행
```cmd
start-glasses.cmd
```
브라우저에서 `http://127.0.0.1:8778/dashboard.html`로 접속합니다.

### Android APK 빌드 및 실기 설치
- 일반/Live 동시 빌드: `build-mama.bat`
- PC에서 빠른 빌드/설치: `glasses-android\build-pc.cmd [debug|both|live|update]`
- **새 PC 준비물(Git 제외 파일)**:
  - `vosk-model-small-ko-0.22.zip` (Gradle `speechAssets`가 APK에 포함)
  - `vosk-model-small-ko-0.22/` (`build-pc.cmd update voice` 시 사용)
  - 공용 서명 키를 쓰려면 `glasses-android/keystore.properties.example`을 참고해 `glasses-android/keystore.properties`와 키스토어(`.jks`)를 배치

## 테스트 실행

```powershell
# 1. Node.js 단위 테스트 (루트 *.test.cjs)
node --test

# 2. Python 단위 테스트
py -3 bt_bridge_test.py
py -3 -m unittest discover -s tests -t .

# 3. Java 단위 테스트 (tests/*.java)
# JDK 17 + org.json 필요 (Gradle 캐시 또는 Android SDK 활용)
```

## 문서 구조

- [AGENTS.md](AGENTS.md) — AI 에이전트 작업 지침 및 아키텍처 지도
- [CHANGELOG.md](CHANGELOG.md) — V6.35 이하 전체 회차별 변경·검증 이력
- [DEVELOPMENT.md](DEVELOPMENT.md) · [GLASSES-ROADMAP.md](GLASSES-ROADMAP.md) · [GLASSES-VIDEO-ANALYSIS.md](GLASSES-VIDEO-ANALYSIS.md)
- `docs/` — 과거 인수인계·점검·로드맵 문서 모음

---

## V6.55 Live (295) · 대화창 하단 입력·카톡·기록 바 가로 한 줄 정렬 · 2026-12-27

브랜치 `master` (`app.glasses.voice.fieldtest` V6.55 · `versionCode 295`).

- **대화창 하단 바 한 줄 정렬 (`dashboard.js`, `dashboard.css`)**: `#ask`의 `flex-wrap: wrap` 및 `min-width: 140px`를 제거하고 `flex-wrap: nowrap; gap: 5px`, 입력창 `min-width: 56px` 및 버튼 패딩을 조정해 `질문 입력` · `말하기` · `음성 시작` · `💬` · `기록`이 가로 한 줄로 깔끔하게 표시되도록 수정했다.
- **검증 결과**:
  - 단위 테스트: `node --test` **93건 통과**(3건 USB 스킵), Python `bt_bridge_test.py` **56건** + `tests/test_*.py` **20건** 통과.
  - 메인폰(`R3CXA0PPGAK`, `SM-S926N`)과 테스트폰(`R3CM708PY1E`, `SM-G977N`) 양쪽 모두 공용 서명(`mama-shared.jks`) V6.55(`295`) 설치(`Success`)·실행 확인 완료 및 대화 탭 하단 한 줄 정렬 스크린샷 검증 완료.

## V6.54 Live (294) · 동시통역 노란 카톡 버튼·언어 드롭다운·선택 삭제 및 대화창 하단 바/선택 카톡·삭제 추가 · 2026-12-27

브랜치 `master` (`app.glasses.voice.fieldtest` V6.54 · `versionCode 294`).

- **동시통역 창 (`interpreter.js`, `dashboard.css`)**:
  - 상단 `💬` 카톡 공유 버튼에 카카오톡 노란색(`#fee500`)을 적용해 시인성을 높였다.
  - 상단 외국어 버튼 나열을 **`자동 감지` + `<select>` 외국어 드롭다운** 1줄로 압축했다.
  - `🗑` 버튼을 누르면 즉시 전체 삭제 대신 **선택 모드**로 진입해 체크박스로 개별 대화를 골라 **`선택 카톡` / `선택 삭제` / `전체 삭제`** 할 수 있게 했다.
- **대화 창 (`dashboard.js`, `live-talk.js`, `dashboard.css`)**:
  - 하단 `#ask` 바(`말하기` / `음성 시작`)에 노란색 **`💬` 카톡 버튼**과 **`기록`(선택 모드)** 버튼을 추가했다.
  - `기록` 버튼으로 선택 모드를 켜면 각 대화 옆 체크박스로 골라 **`💬 선택 카톡` / `선택 삭제` / `전체 삭제`** 할 수 있다(전역 토글 스위치 CSS가 체크박스에 적용되지 않도록 분리).
- **검증 결과**:
  - `node --test` **93건 통과**(3건 USB 스킵), Python `56 + 20건` 통과.
  - 메인폰(`SM-S926N`)에 V6.54(`294`) 설치(`Success`), 동시통역 노란 `💬`·언어 드롭다운·대화창 하단 바 및 선택 모드 UI 동작을 실기 스크린샷으로 확인했다.

## V6.52 Live (292) · 기본 대화·동시통역 분리 저장 및 기록 탭 카톡 보내기 UI 추가 · 2026-12-27

브랜치 `master` (`app.glasses.voice.fieldtest` V6.52 · `versionCode 292`).

- **기본 대화 vs 동시통역 분리 (`live-talk.js`, `interpreter.js`)**:
  - `Interpreter.isOpen()`을 추가하고, `LiveTalk.nativeTurn()`에서 동시통역 화면이 열려 있을 때는 `Interpreter.onTurn()`에만, 닫혀 있을 때는 `LiveTalk`에만 기록되도록 분리해 두 대화 내용이 서로 섞이지 않게 수정했다.
- **카카오톡 보내기 보강 (`live-talk.js`, `dashboard.js`, `AndroidManifest.xml`)**:
  - `LiveTalk.exportText()`를 추가해 `shareTalkToKakao()`가 실제 실시간 음성 대화(`LiveTalk`) 목록을 읽어 `나 / AI` 형식으로 전송하도록 수정했다.
  - `기록` 탭 상단에 **`💬 기본 대화 카톡 보내기`** · **`🌐 동시통역 카톡 보내기`** 버튼을 추가했다.
  - `AndroidManifest.xml` `<queries>`에 `com.kakao.talk` 패키지를 추가했다.
- **검증 결과**:
  - 단위 테스트 `node --test` **93건 통과**(3건 USB 스킵), Python `56 + 20건` 통과.
  - 메인폰(`SM-S926N`)에 V6.52(`292`) 설치(`Success`) 후 일반 대화/동시통역 분리 저장(`normalOnlyInTalk=true`, `interpOnlyInInterp=true`) 및 `기록` 탭 카톡 보내기 버튼 2종 표시를 스크린샷으로 확인했다.

## V6.51 Live (291) · 양방향 동시통역 상대방용 폰 스피커 자동 분리 출력 · 2026-12-27

브랜치 `master` (`app.glasses.voice.fieldtest` V6.51 · `versionCode 291`).

- **양방향 동시통역 출력 분리 (`Realtime.java`)**:
  - `1:1 양방향 통역`(`bidi`) 모드에서 직전 사용자 전사(`inputAudioTranscription`)에 한글이 포함되면(= 내가 한국어로 말한 뒤 외국어 번역이 나올 차례) `AudioTrack` 출력을 **휴대폰 내장 스피커(`TYPE_BUILTIN_SPEAKER`)**로 자동 전환해 상대방이 직접 들을 수 있게 했다.
  - 반대로 외국어 발화 후 한국어 번역이 나올 때는 기존 통화/음성 장치(**이어폰/안경**)로 자동 복귀하며, 분리 출력 중에는 `outputMismatch` 복구 오탐이 개입하지 않도록 보호했다.
- **검증 결과**:
  - 단위 테스트 `node --test` **93건 통과**(3건 USB 스킵), Python `56 + 20건` 통과.
  - 메인폰(`SM-S926N`, Android 17)에 V6.51(`291`) 데이터 유지 덮어쓰기 설치(`Success`) 후 실제 한국어·영어 음성을 들려주어 `양방향 통역 · 상대방용 폰 스피커 출력` ↔ `양방향 통역 · 내 이어폰/안경 출력` 자동 전환을 logcat으로 확인했다.

## V6.50 Live (290) · 동시통역 상대방 화면 방향 선택 버튼 추가 및 상단 모드 버튼 줄바꿈 개선 · 2026-12-27

브랜치 `master` (`app.glasses.voice.fieldtest` V6.50 · `versionCode 290`).

- **상대방 화면 방향 선택 UI (`interpreter.js`, `dashboard.css`)**:
  - `1:1 양방향` 분할 화면의 `상대방 화면 · 외국어` 카드 헤더에 **`⇅ 마주보기` / `⇅ 내 방향`** 전환 버튼을 추가해(상단 `⇅`와 동일 상태 공유, `localStorage` 저장), 사용자가 화면을 보면서 즉시 180도 회전 여부를 선택할 수 있게 했다.
  - 상단 `1:1 양방향` / `듣기 전용` 버튼에 `white-space: nowrap`을 적용해 두 줄 줄바꿈을 한 줄로 정리했다.
- **단위 테스트 및 실기(`R3CM708PY1E`, SM-G977N) 검증**:
  - `node --test` **93건 통과**(3건 USB 스킵), `py -3 bt_bridge_test.py` 56건 + `tests/test_*.py` 20건 통과.
  - 실기에서 `V6.50(290)` 설치(`Success`), 영어/한국어 실제 음성 동시통역 왕복 번역 및 `⇅ 내 방향` → `⇅ 마주보기`(180도 회전) 전환·상단 1줄 정렬 화면을 스크린샷으로 직접 확인했다.

## V6.49 Live (289) · 공용 서명 키스토어 실기 검증 및 5.40 브랜치 정리 · 2026-12-27

브랜치 `master` (`app.glasses.voice.fieldtest` V6.49 · `versionCode 289`).

- **공용 서명 키스토어 생성·적용 (Git 제외)**: 현재 실기 설치본과 동일한 인증서로 `glasses-android/mama-shared.jks`와 `glasses-android/keystore.properties`를 구성했다(집·사무실 PC 간 이 두 파일만 복사하면 데이터 유지 덮어쓰기 설치 가능).
- **로컬 브랜치 정리**: 통합 완료된 구 `5.40` 로컬 브랜치를 삭제해 `master` 단일 작업 브랜치로 정리했다.
- **실기(`R3CM708PY1E`, SM-G977N) 검증**: `signingConfigs.shared`로 빌드한 V6.49(289) APK가 v2 서명 검증 및 덮어쓰기 설치(`Success`)를 통과했고, 크래시 없이 실행 및 `SKY AI Glasses A1` 연결(`SDK 준비 완료 · ready=true`)이 정상 동작했다.

## V6.48 Live (288) · master 통합·A1 프로필·공용 서명/보안·문서 분리·RealtimeSchema 분리·예외 로깅·테스트 보강 · 2026-12-27

브랜치 `master` (`app.glasses.voice.fieldtest` V6.48 · `versionCode 288`).

### 구현 내용

- **`master` 단일 브랜치 통합**: `5.40` (V6.47) 정본을 기준으로 `origin/master`(~V6.33) 이력을 통합해 `master` 및 `v5.39` 태그를 원격에 반영했다.
- **SKY AI Glasses A1 프로필 반영 (`devices/heycyan.json`)**: 실기(`78:17:D1:4A:5D:C7`) 검증 근거를 바탕으로 `audio`·`battery`·`photo`·`button` 상태를 `confirmed`로 승격하고 `evidence` 및 `namePattern: "SKY AI"`를 기록했다.
- **공용 서명 및 네트워크 보안 설정 (`glasses-android/app/build.gradle`, `keystore.properties.example`, `network_security_config.xml`, `AndroidManifest.xml`)**:
  - `keystore.properties`가 존재하면 공용 서명(`signingConfigs.shared`)을 적용하고, 없으면 기존처럼 PC 기본 debug 서명으로 동작하도록 구성했다.
  - `@xml/network_security_config`를 연결해 안경 Wi-Fi P2P/로컬 브리지 통신 및 시스템 인증서 신뢰 정책을 명시했다.
- **문서 구조 정리 (`README.md`, `CHANGELOG.md`, `docs/`)**:
  - `README.md` 상단에 프로젝트 개요·실행·빌드·테스트 가이드를 배치하고, V6.35 이하 전체 이력(3,090줄)은 `CHANGELOG.md`로 분리했다.
  - 루트의 과거 인수인계/감사/계획 문서(`MaMa-AI-V5.89-NEXT.md`, `MaMa-AI-audit-2026-12-22.md`, `MaMa-AI-regression.md`, `MAMA-AI-VIDEO-GITHUB-PLAN.md`)를 `docs/`로 이동했다.
- **코드 구조 및 진단 개선 (`RealtimeSchema.java`, `Realtime.java`, `Main.java`, `HeyCyanSdk.java`)**:
  - `Realtime.java`의 거대한 `systemInstruction`과 `functionDeclarations` 조립 로직을 `RealtimeSchema.java`로 분리했다.
  - `Main.java` 및 `HeyCyanSdk.java`의 주요 빈 `catch` 블록에 `Log.w("MaMaDiag", ...)` 진단 로그를 보강했다.
- **단위 테스트 보강 (`interpreter.test.cjs`, `glasses-custom.test.cjs`, `regression.test.cjs`)**:
  - `interpreter.js`(4건)와 `glasses-custom.js`(2건) 단위 테스트를 추가하고, `regression.test.cjs`가 `RealtimeSchema.java`를 함께 검사하도록 갱신했다.

### 검증 결과 (V6.48)

- **단위 테스트**: `node --test` **93건 통과**(3건 USB 스킵, 실패 0건), Python `bt_bridge_test.py` **56건 통과** + `tests/test_*.py` **20건 통과**.
- **실기(`R3CM708PY1E`, SM-G977N) 검증**: `build-pc.cmd update`로 V6.48(288) v2 서명 검증 및 덮어쓰기 설치(`Success`), 크래시 없이 실행 및 `SKY AI Glasses A1` 연결 로그 3줄·BLE 알림 수신 정상 확인.

## V6.47 Live (287) · 저장소 정리(누락 소스 커밋·줄바꿈 정규화·AGENTS 최신화) · 2026-12-27

브랜치 `5.40` (`app.glasses.voice.fieldtest` V6.47 · `versionCode 287`). 기능 변경 없이 저장소와 문서를 실제 상태에 맞게 정리했다.

### 구현 내용

- **누락 소스 커밋**: V6.35 동기화 때 들어왔지만 Git에 올라가지 않았던 `ReminderManager.java`, `GlassesCustom.java`, `interpreter.js`, `glasses-custom.js`, `tests/__init__.py`, 그리고 내용이 바뀐 18개 파일(`Main.java`, `HeyCyanSdk.java`, `Listen.java`, `Commands.java`, `Notebook.java` 등)을 커밋했다. 커밋된 `Realtime.java`가 `ReminderManager`를 참조하고 있어, 그동안은 clone하면 빌드가 실패하는 상태였다.
- **줄바꿈 정규화**: `.gitattributes`에 `* text=auto`(저장소는 LF)를 적용하고 `.bat/.cmd/.ps1`은 CRLF로 고정했다. 줄바꿈만 다르던 파일 약 52개가 변경 목록에서 사라졌다. 이 작업은 내용 변경 없이 별도 커밋으로 분리했다.
- **루트 정리**: `settings_card_modal_1.html`은 `.design/design_iterations/`로, 영상 자막 txt는 `test/`로 옮겼다. `.gitignore`에 `/backup_v*/`, `/tmp_*`를 추가했다.
- **AGENTS.md 최신화**: 버전 계산 규칙, `fieldTest` 빌드타입, Java 44개 클래스 지도, JS 모듈, 시험 건수(Node 87 / Python 56·20), 실기 `R3CM708PY1E`, 브랜치 상태, 새 PC 빌드 준비물을 실제 상태에 맞게 고쳤다.
- **로컬 태그 `v5.39`**(`83dd0fc`)를 만들었다.

### 검증 결과 (V6.47)

- **단위 테스트**: `node --test` 87건 통과(3건 USB 스킵, 실패 0), `py -3 bt_bridge_test.py` 56건 통과, `py -3 -m unittest discover -s tests -t .` 20건 통과.
- **clone 빌드 검증**: `git worktree`로 HEAD만 꺼낸 깨끗한 사본에서 `build-pc.cmd`가 `BUILD SUCCESSFUL`, v2 서명 검증까지 통과했다.
- **실기(`R3CM708PY1E`)**: `build-pc.cmd update`로 V6.47(287) 덮어쓰기 설치 `Success`(데이터 유지), crash 없음, `SKY AI Glasses A1` 연결 로그 3줄 및 BLE 알림 수신 정상.

## V6.46 Live (286) · 카드형 UI 개편·대중교통 길찾기/화면 읽기·음악 양보/로컬 중지어 오탐 개선 · 2026-12-27

브랜치 `5.40` (`app.glasses.voice.fieldtest` V6.46 · `versionCode 286`). `H:\test\스마트앱`의 V6.35 정본을 `F:\test\스마트앱`으로 동기화한 뒤, UI·대중교통 길찾기·Live 안정성을 실기(`R3CM708PY1E`, `SKY AI Glasses A1`)에서 단계별로 검증하며 개선했다.

### 구현 내용

- **토글 UI 및 기기·설정 탭 카드형 개편 (`dashboard.css`, `dashboard.js`, `android-ui.js`, `camera.js`, `toolbox.js`, V6.36~V6.40)**:
  - 원클릭 `ON`/`OFF` 배지 토글 스위치 적용 및 기기 탭 `마이크·스피커 자동 전환` 글자 겹침 제거, 음성 대기 중(`audio.active`) 토글 잠금 해제.
  - 기기 탭 상단을 `👓 내 스마트안경 · 기기` 히어로 카드 + 3열 액션 바로 통합하고 세부 항목·연동·진단을 아코디언(`.dev-fold`)으로 정리, `내 기기`(`myDevices()`) 표시 동기화.
  - 설정 탭을 2열 카드 버튼 그리드(`#set-home`) → 클릭 시 전용 패널(`.set-sheet`) 열기 → `‹ 뒤로` 복귀 구조로 개편(`document.onclick` `render()` 충돌 및 `.set-grid[hidden]` 보완).
  - `Live 연결 시험` 소요 시간(`ms`) 표시, `생활 도우미`에 `표지판·메뉴판 핵심` 프리셋 및 `Toolbox.rememberPhoto()` 추가.
- **대중교통(버스/지하철) 길찾기 및 화면 읽기 보완 (`MapPlan.java`, `PhoneTools.java`, `Realtime.java`, V6.41~V6.44)**:
  - `MapPlan.transit()` 추가 및 `PhoneTools.showMap()`에 네이버 지도 `nmap://route/public`, 카카오맵 `PUBLICTRANSIT`, 구글 지도 `mode=r` 대중교통 분기 구현.
  - 네이버 지도 `route/public` · `route/walk` 실행 시 현재 위치(`slat`, `slng`, `sname=현재위치`)를 함께 전달해 도착지 입력 누락 없이 즉시 경로가 계산되도록 보완.
  - `Realtime.java` 지침에 `map_read` 안내를 추가하고, 지도 실행(`lastMapLaunchAt`) 직후 `map_read` 호출 시 2.8초 로딩 대기 후 화면을 읽도록 개선.
- **음질 보호 유지 및 Live 오작동/중지어 오탐 차단 (`MusicGate.java`, `Realtime.java`, V6.45~V6.46)**:
  - `MusicGate(startDelay, stopDelay)` 및 `canYield(..., minQuiet)` 오버로드를 추가해 로컬 대기는 `1.5초` 빠른 음질 보호를 유지하고, Live 중에는 `5초` 이상 연속 음악 재생 + `8초` 이상 대화 없음일 때만 양보하도록 조정.
  - `Realtime.stopWord()`에서 로컬 Vosk 즉시 끊기는 `라이브`/`마마`/`비서`/호출 이름이 앞에 붙은 2어절 이상 명시적 명령만 허용해 일반 대화(`"자동차로는"` → `"스톱"` 오탐 등) 중 세션이 끊기는 문제를 차단(`"들어가"` 등은 서버 `end_live()`가 정상 처리).

### 검증 결과 (V6.36 ~ V6.46)

- **단위 테스트**: `node --test` 87건 통과(3건 USB 스킵, 실패 0건), Python `bt_bridge_test.py` 56건 + `tests/test_*.py` 20건 통과, Java `MapPlanTest` · `MusicGateTest` 등 통과.
- **실기(`R3CM708PY1E`) 검증**:
  - `SKY AI Glasses A1` 연결·배터리(`99%`)·시험 촬영(8초 이내 수신)·Live 연결 시험(`895ms~1115ms`)·설정 카드 전 패널 전환 정상 동작 확인.
  - `MapControl` 접근성 활성화 후 네이버 지도 대중교통 경로에서 실제 정류장·버스 번호·환승·소요시간 읽기 성공(`"흥남사거리에서 85번 버스를 타고 비응항에서 99번으로 환승해 선유도까지 총 1시간 33분 걸립니다."`).
  - V6.46(`build-pc.cmd update`) 빌드·v2 서명 검증·데이터 유지 실기 설치(`Success`) 완료.
