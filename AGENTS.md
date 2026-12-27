# 스마트앱 (MaMa-AI) — AGENTS.md

스마트안경 촬영과 이어폰 음성 질의응답(Gemini Live / GPT Realtime)을 결합해 PC(Windows) 대시보드·블루투스 브리지·Android 앱(`app.glasses.voice`)으로 동작하는 MaMa-AI 프로젝트이며, 이 문서는 AI 에이전트가 구조와 제약을 즉시 파악하고 실수 없이 작업하기 위한 단일 지침서다.

## 0. 최우선 작업 규칙

### 0.1. 파일 읽기 전략(전체 통독 금지)
- `fd`/`rg`로 위치를 먼저 찾고 확인된 20~50행만 읽는다.
- 같은 구간을 재독하지 않으며, 같은 파일은 최대 3회까지만 읽는다.
- `cat`, `type`, `Get-Content` 등 셸 읽기 명령 사용을 금지한다.

### 0.2. 검증 명령 규칙
- 전체 `npm run typecheck`(`tsc --noEmit`)는 기존 타입 오류 때문에 항상 실패하므로 검증으로 쓰지 말고 `npm run build`를 표준 검증으로 사용한다.
- 단, 본 프로젝트는 `package.json`이 없는 Node.js(CJS/ESM) + Python + Gradle 혼합 프로젝트이므로 실제 검증은 `node --test`와 Python 단위 시험을 모두 통과시키는 것으로 수행한다.

---

## 1. 기술 스택 및 실행 환경

- **프론트엔드 / 대시보드**: 순수 HTML/CSS/Vanilla JS (`dashboard.html`, `dashboard.css`, `dashboard.js`, `android-ui.js`) — PC 브리지와 Android WebView APK가 동일한 대시보드 및 기기 프로필을 공유
- **로컬 백엔드 / 브리지**: Python (`bt_bridge.py`, `bt_audio.py`, `device_profiles.py`, `phone_update.py`, 각종 `*_probe.py`)
  - **기본 포트**: `8778` (`http://127.0.0.1:8778/dashboard.html`)
- **JS 런타임 / 테스트**: Node.js 내장 테스트 러너 (`node --test` 기반 루트 `*.test.cjs`) — `package.json` 없음
- **모바일 앱**: Android 12 이상(minSdk 31 · targetSdk 35), 패키지 `app.glasses.voice`(`debug` → `MaMa-AI.apk`) / `app.glasses.voice.fieldtest`(`fieldTest` 빌드타입 → `MaMa-AI-Live.apk`, 현재 실기 설치본), 소스 루트 `glasses-android/` (Gradle 빌드, `build-mama.bat`, `glasses-android/build-pc.cmd [debug|both|live|update]`)
  - 음성 계층 핵심: `glasses-android/app/src/main/java/app/glasses/voice/` 아래 Java 44개. 상세는 3.4 참고
  - 안경 연결: 제조사 SDK `glasses-android/app/libs/glasses_sdk_20250723_v01.aar` (`HeyCyanSdk.java`), 실기 안경 `SKY AI Glasses A1`
  - 버전 기준 파일: `glasses-android/version-code.txt` — 빌드 성공 시 +1 자동 증가, `versionName = 4 + (code-40)/100 . (code-40)%100` (예: 286 → V6.46). 최신 값은 README 최상단 회차를 기준으로 확인
- **로컬 한국어 호출어 모델**: Vosk 경량 한국어 모델 (`vosk-model-small-ko-0.22/`, 14개 파일, `vosk-model-small-ko-0.22.zip`)
- **빌드 산출물 보관**: 루트 `빌드 파일/V<버전>/` 에 `MaMa-AI.apk`·`MaMa-AI-Live.apk` 자동 복사 (V4.63 ~ 최신, Git 제외)
- **기기 확인 환경**: USB 디버깅 연결 Galaxy 실기 `R3CM708PY1E`(SM-G977N, Android 12) — `app.glasses.voice.fieldtest` 설치·검증 기준 (과거 기록: SM-S926N)
- **새 PC 빌드 준비물(Git 제외 파일)**: `vosk-model-small-ko-0.22.zip`(Gradle `speechAssets` 가 APK에 포함), `vosk-model-small-ko-0.22/`(`build-pc.cmd update voice` 푸시용). 서명은 PC별 debug 키이므로 PC가 바뀌면 `INSTALL_FAILED_UPDATE_INCOMPATIBLE` 가 날 수 있다(데이터 보존을 위해 임의 삭제 설치 금지)

---

## 2. 주요 실행 및 관리 명령

- **npm scripts (`package.json`)**: 없음 (`package.json` 파일이 존재하지 않음 → npm 스크립트·`npm run build` 사용 불가, 0.2의 실제 검증은 아래 Node/Python 시험으로 수행)
- **PC 브리지 실행**: `start-glasses.cmd`
- **APK 빌드 및 PC 업데이트 스크립트**: `build-mama.bat`, `glasses-android/build-pc.cmd` (Android Gradle 설정은 `glasses-android/settings.gradle`, `glasses-android/app/build.gradle`, `glasses-android/gradle.properties`)
- **Node.js 테스트 실행**:
  - `node --test` — 루트의 `ai.test.cjs`, `camera-ble.test.cjs`, `camera-source.test.cjs`, `glasses.test.cjs`, `glasses-scan.test.cjs`, `live.test.cjs`, `live-mobile.test.cjs`, `live-session.test.cjs`, `mock-glasses.test.cjs`, `travel.test.cjs` 검증
- **Python 단위 시험 실행**:
  - `bt_bridge_test.py` 및 `tests/test_ai_bridge.py`, `tests/test_bt_audio.py`, `tests/test_phone_update.py`, `tests/test_profiles.py`, `tests/test_saved_ai.py` (Python `py -3 bt_bridge_test.py` 56건 + `py -3 -m unittest discover -s tests -t .` 20건 통과 유지 — `bt_bridge_test` 는 모듈명 실행 시 import 실패하므로 파일 경로로 실행, 기본 `python` 은 WindowsApps 스텁일 수 있어 `py -3` 권장)
- **보조 검증 스크립트(수동 실행용)**:
  - 브라우저/음성 E2E: `tests/ai_browser.py`, `tests/apk_dashboard.py`, `tests/earbuds_browser.py`, `tests/auto_wake.py`, `tests/voice_once.py`, `tests/toolbox_browser.py`, `tests/live_translate_audio.py`
  - Vosk 문법·인식 점검: `tests/vosk_grammar_check.py`, `tests/vosk_grammar_final.py`, `tests/vosk_app_grammar_check.py`, `tests/vosk_conf_check.py`, `tests/vosk_local_check.py`, `tests/vosk_stop_grammar.py`, `tests/vosk_vocab_check.py`
  - Java 테스트 소스: `tests/AudioChoiceTest.java`, `tests/GlassesFramesTest.java`, `tests/H264RtpTest.java`, `tests/PhotoPacketsTest.java`, `tests/SceneQuestionTest.java`, `tests/StopWordTest.java`
- **Android 실기 확인·로그**:
  - `adb devices` (연결 확인)
  - `adb install -r <apk>` (실기 설치, README 검증 절차)
  - `adb logcat -d -s VoiceService` (음성 서비스 단계별 오류 진단)
  - `adb logcat -s MaMaDiag MaMaCmd LiveTools` (로컬 명령 / Live 도구 처리 경로 추적)
  - `pm grant` 로 위치 권한(FINE/COARSE) 부여 후 `get_location` 검증

---

## 3. 핵심 아키텍처 지도 (Architecture Map)

### 3.1. 대시보드 UI 및 기능 모듈 (루트 `*.js`, `*.html`, `*.css`)
- `dashboard.html`, `dashboard.css`, `dashboard.js`: PC와 Android APK가 공통으로 사용하는 메인 대시보드(홈·대화·기기·기록·설정·기능 모음) 화면 및 상태 제어
- `android-ui.js`: Android 환경 전용 UI 연동 및 모바일 화면 상태 처리
- `ai.js`: 일반 Gemini / GPT 텍스트·사진 질문 호출 및 응답 처리
- `live.js`, `live-talk.js`: Gemini Live / GPT Realtime 양방향 실시간 음성·시각 대화 세션 제어(도구 선언·세션 수명 관리 포함)
- `camera.js`, `capture-ko.js`: 촬영/사진 입력 처리 및 한국어 캡처 흐름
- `wake.js`: 호출어 대기 및 로컬 한국어 모델 기반 호출 인식 연계
- `toolbox.js`: 기능 모음(내 기억 저장·검색·삭제, 사진/문서 질문, 번역·회의 도구) 제어
- `interpreter.js`: 양방향 동시통역 화면(대면 분할·180도 반전·실시간 자막·대화 타임라인)
- `glasses-custom.js`: 안경 커스터마이징 화면(물리 버튼·카메라·소리·LED 설정 + 접이식 BLE 스누퍼, 네이티브 `GlassesCustom.java`)
- `glasses-link.js`: 안경 연결 — BLE 탐색 후 Wi-Fi 로 파일 목록을 받아 폰 갤러리로 내려받기(네이티브 `GlassesLink.java` 가 `devices/protocols.json` 으로 판단)

### 3.2. 기기 프로필·스캔·어댑터 계층
- `glasses-core.js`: 기기 어댑터 공통 인터페이스(`createTurn` 계약) 및 어댑터 등록표(`standard`, `mock`만 등록) 관리
- `glasses-scan.js`: BLE/블루투스 기기 스캔, 브리지(`8778` 포트) 통신 및 `serviceUuids` → `manufacturerId` → `namePattern` 순 기기 판정
- `mock-glasses.js`: 실기 없이 UI·턴 계약을 검증하기 위한 모의 안경 어댑터
- `devices/*.json` (`eyevue.json`, `heycyan.json`, `m88.json`, `memomind.json`, `moyoung.json`, `myvu.json`, `protocols.json`, `tunebuds.json`): 제품별 식별자·기능 상태(`confirmed` / `unknown` / `unsupported`)를 정의하는 정적 기기 프로필
- `device_profiles.py`: `devices/` 기본 프로필과 `devices/user/` 사용자 저장 프로필 병합·검증 로직
- `vendor/m88-suite/vectors.js`: M88 관련 테스트 벡터 및 라이선스 근거 자료

### 3.3. Python 브리지 및 블루투스 진단 (`*.py`)
- `bt_bridge.py`: 포트 `8778` 로컬 HTTP 브리지 서버 (`GET /profiles`, `GET /services`, `POST /profiles/save` 등 제공 및 Host/Origin 검사 수행)
- `bt_audio.py`: Windows 블루투스 통화/미디어 오디오 경로 및 장치 상태 제어
- `phone_update.py`: PC 소스 빌드 후 Android 앱으로 업데이트를 전달하는 업데이트 서버/모듈
- `bt_aep_probe.py`, `bt_name_probe.py`, `bt_probe.py`, `bt_radio_probe.py`, `bt_bridge_test.py`, `_probe_box.py`, `_probe_scan.py`: 블루투스 장치·라디오·이름·AEP 진단용 프로브 및 브리지 자체 점검 스크립트

### 3.4. Android 음성 계층 (`glasses-android/app/src/main/java/app/glasses/voice/`)
- `PhoneTools.java`: 위치·날씨·환율 등 폰 측 실행 도구 구현. `location(service)`, `weather(service)`, `convertCurrency(service, amount, code)` 제공, 2분 내 최근 좌표 캐시 후 5초 단일 측위, 실패 시에도 위도·경도만이라도 응답, `Geocoder` 주소 변환은 실패 허용
- `Realtime.java`: Live 세션 측 도구 계층. `functionDeclarations`에 도구(`get_location`, `convert_currency`, `get_weather`, 및 찾아줘·내비·음악 도구) 등록, `systemInstruction`에 "현재 위치·주소는 `get_location`, 외화 원화 환산은 `convert_currency`, 지금 날씨·기온은 `get_weather`를 반드시 사용하세요" 류 지시문 유지
- `Commands.java`: Live 세션 없이도 동작하는 로컬 명령 분기. 날씨(날씨·기온·더워·추워·춥), 현재 위치(현재위치·내위치·지금위치·여기어디·지금어디·어디야 — 장소 검색을 가로채지 않도록 `^(여기|지금|현재|내가)?어디(야|…)` 형태로 범위 축소), 환율(환율·환전·원화로 + 달러·엔·위안·유로·텡게·바트·동·파운드 + 금액). 한국어 금액 파서 `koreanAmount()`로 "만 오천 텡게", "삼만", "1만5천" 해석
- `VoiceService`: 음성 서비스 본체(로그 태그 `VoiceService`로 단계별 오류 진단)
- 그 밖의 주요 클래스(크기순): `Main.java`(WebView 액티비티·JS 브리지, 최대 파일) · `Listen.java`(포그라운드 음성 서비스·호출어 대기) · `HeyCyanSdk.java`(제조사 SDK 연결·촬영) · `GlassesLink.java`(안경 BLE 연결) · `AutoPhoto.java` · `GlassesVideo.java`/`RtspVideo.java`(영상) · `BatteryMonitor.java` · `Notebook.java`(기억) · `GlassesPhoto.java`/`PhotoQuestion.java` · `StopWord.java`(로컬 중지어) · `MapPlan.java`/`MapControl.java`(지도·길찾기·화면 읽기 접근성 서비스) · `LocalTimer.java`/`ReminderManager.java`(타이머·리마인더) · `MusicGate.java`(음악 양보) · `Keys.java`(AndroidKeyStore API 키 암호화)
- 표준 로그 태그: `MaMaDiag`, `MaMaCmd`, `LiveTools`, `VoiceService` — 변경 시 기존 확인 절차(`adb logcat -s …`)가 깨지므로 임의 제거 금지
- 외부 API 의존: `open.er-api.com/v6/latest/USD`(환율), `open-meteo.com`(현재 기온·체감·WMO 코드 → 한글 하늘상태)

### 3.5. Android 빌드 설정 및 산출물
- `glasses-android/app/build.gradle`, `glasses-android/build.gradle`, `glasses-android/settings.gradle`, `glasses-android/gradle.properties`: 앱 모듈·서명(v2)·빌드 설정
- `glasses-android/version-code.txt`: `versionCode` 원본(빌드 시 자동 증가, README 최상단 회차와 일치시킬 것)
- `glasses-android/build-pc.cmd`, `build-mama.bat`: PC에서 APK 빌드·서명 검증·실기 업데이트까지 수행하는 스크립트
- `빌드 파일/V4.63` … 최신: 회차별 `MaMa-AI.apk` / `MaMa-AI-Live.apk` 보관 — 과거 산출물 임의 덮어쓰기·삭제 금지

### 3.6. 테스트 및 참고 자료
- 루트 `*.test.cjs`: `ai.test.cjs`, `camera-ble.test.cjs`, `camera-source.test.cjs`, `glasses.test.cjs`, `glasses-scan.test.cjs`, `live.test.cjs`, `live-mobile.test.cjs`, `live-session.test.cjs`, `mock-glasses.test.cjs`, `travel.test.cjs` — JS 핵심 모듈 단위 테스트
- `tests/`: Python 브리지·오디오·프로필·업데이트 단위 테스트(`test_*.py`), 브라우저/음성 E2E(`*_browser.py`, `auto_wake.py`, `voice_once.py`), Vosk 점검, Java 테스트 소스
- `vosk-model-small-ko-0.22/`: 호출어 인식 모델 14개 구성 파일(무결성·CRC·크기 검사 대상), `vosk-model-small-ko-0.22.zip`은 복원용 원본
- `reference/`, `archive/`: 외부 SDK/영상 참고 문서(`reference/Alternative-HeyCyan-App-and-SDK-main/`, `reference/cookbook-main/`, `reference/HeyCyanSmartGlassesSDK-main/`, `reference/m88-suite-main/` 등) 및 과거 덤프(`archive/dump.txt`~`dump9.txt`)
- 문서: `README.md`(회차별 변경·검증 기록), `DEVELOPMENT.md`, `GLASSES-ROADMAP.md`, `GLASSES-VIDEO-ANALYSIS.md`, `추가할작업.txt`

---

## 4. 에이전트 작업 절대 준수 규칙 (Hard Guardrails)

### 4.1. 기기 프로필 및 어댑터 규칙
- **하드코딩 금지**: 제품명, 제품별 UUID, 제품별 명령을 소스 코드에 직접 쓰지 않는다. 반드시 `devices/*.json` 프로필에만 둔다.
- **기기 판정 우선순위**: 기기 판정은 광고 `serviceUuids` → `manufacturerId` 순으로 하고, 이름(`namePattern`)은 보조로만 사용한다.
- **미등록 기기 기본 동작**: 프로필에 없는 기기는 표준 기능(통화 오디오, 표준 배터리, 기기 정보)만 켜고 `"카메라 미확인"`으로 표시한다.
- **프로필 스키마 및 상태 값**:
  - 형식: `id`, `label`, `adapter`, `match{serviceUuids, manufacturerId, namePattern}`, `features{audio, battery, photo, button, video}`, `evidence`, `note`
  - `features` 값은 `confirmed`, `unknown`, `unsupported`만 허용하며, `confirmed`에는 반드시 실기 근거(`evidence`)를 적는다.
- **어댑터 제한**:
  - 카메라와 버튼은 어댑터로 구현하며 `glasses-core.js`의 `createTurn` 계약을 따른다.
  - 어댑터 등록표에는 `standard`와 `mock`만 등록한다.
  - **실기에서 확인하지 않은 제품의 어댑터(M88, HeyCyan 등 새 제품 어댑터)는 절대 만들지 않는다.**
- **프로필 공유**: PC와 Android는 같은 `devices/*.json` 프로필을 읽는다.

### 4.2. 브리지 보안 및 API 규칙
- **기본 포트 고정**: `glasses-scan.js`와 `bt_bridge.py`의 브리지 기본 포트는 `8778`로 유지한다.
- **Host / Origin 검사**: `bt_bridge.py`의 `do_GET`과 `POST /profiles/save` 등 모든 요청에 Host(및 POST Origin) 검사를 유지한다.
- **사용자 프로필 저장 제약**: `POST /profiles/save`는 `devices/user/<id>.json`에만 쓰며, `id`는 `[a-z0-9-]`만 허용한다. 기기 탭의 `"이 기기를 프로필로 저장"`은 `/services` 결과로 초안을 만들고 모든 `features`를 `unknown`으로 시작한다.

### 4.3. 음성 도구 이중 경로(Live / 로컬) 규칙
- 음성 기능을 추가·수정할 때는 **Live 경로(`Realtime.java`의 `functionDeclarations` + `systemInstruction`)와 로컬 경로(`Commands.java` + `PhoneTools.java`)를 반드시 함께** 갱신한다. 한쪽만 구현하면 "말은 되는데 실행이 안 되는" 회귀가 발생한다(V4.57~V4.64 구간의 실제 장애 원인).
- 로컬 명령 분기는 기존 사용자 발화를 가로채지 않도록 정규식 범위를 좁게 유지한다(예: 위치 명령이 "군산시청 어디 있어" 같은 장소 검색을 가로채지 않도록 제한).
- 진단 로그 태그(`MaMaDiag`, `MaMaCmd`, `LiveTools`, `VoiceService`)와 로그 문구 형식(`LiveTools: location -> …`, `LiveTools: weather -> …`, `LiveTools: convert_currency -> …`, `MaMaCmd: local weather / local location / local convert_currency -> <금액> <통화>`)을 임의로 바꾸지 않는다.
- 실기 음성 입력으로 검증하지 못한 항목(예: 실제 발화 호출, `Geocoder` 주소 변환)은 README의 "아직 확인 못 한 것"에 사실대로 남긴다. 검증하지 않은 것을 통과로 쓰지 않는다.

### 4.4. 수정 주의 및 검증 수칙
- **인코딩**: 모든 소스·JSON·문서 파일은 UTF-8 인코딩을 유지한다.
- **레퍼런스/백업/아카이브 보존**: `reference/`, `archive/`, `AGENTS.md.bak-map*` 파일은 참고/보존용이므로 임의로 수정하거나 삭제하지 않는다.
- **작업 후 필수 검증**: 코드 변경 후 `node --test`와 Python 단위 시험(`bt_bridge_test.py`, `tests/test_*.py`)을 모두 실행하여 기존 통과 건수(2026-12-27 기준 Node 87건 통과·3건 USB 스킵, Python 56건·20건)가 깨지지 않았는지 확인한다.
- **문서 최신성**: `README.md`는 최신 회차 기록이 최상단에 오는 누적형 문서이므로, 새 회차 작업 시 기존 회차 기록을 삭제하지 말고 상단에 추가한다.
- **버전 관리**: APK 버전을 올릴 때는 `glasses-android/version-code.txt`와 README의 버전 표기를 함께 맞춘다.
- **금지 사항**: 존재하지 않는 파일·스크립트·npm 명령을 새로 지어내지 않는다(`package.json` 없음). 빌드 산출물(`빌드 파일/`)과 `vosk-model-small-ko-0.22/` 구성 파일을 임의로 삭제·변조하지 않는다.

### 4.5. V5.39 기준선 · 브랜치 규칙 (2026-12-27 실제 상태 반영)
- **기준선**: `app.glasses.voice` **V5.39 (`versionCode` 179)** — 태그 **`v5.39`** (커밋 `83dd0fc`, 로컬 태그).
- **브랜치 실제 상태(2026-12-27)**: 이 작업 폴더(`F:\test\스마트앱`)는 **`5.40`** 브랜치에서 V6.36~V6.46 을 진행했다. `origin/master` 는 H: 사본에서 진행된 커밋(~V6.33)을 따로 갖고 있어 서로 갈라져 있다. `master` 단일 브랜치 통합은 **사용자 결정 후** 병합으로 진행하며, 그 전까지는 현재 브랜치에서 작업하고 임의로 push·강제 병합하지 않는다.
- **기준선 유지 항목(동결 해제 후에도 회귀 감시)**: V5.39 에서 확정된 **연결 로그 3줄**(`SDK 연결 시작` / `SDK 블루투스 연결됨` / `SDK 준비 완료 · ready=true`) · **촬영→썸네일 경로**(`PHOTO_TIMEOUT_MS` 10000 · `PHOTO_MAX_TRIES` 1 · `PHOTO_SETTLE_MS` 250 · `isJpeg` `FF D8 FF` + `FF D9` 끝마커). 이 값들은 `regression.test.cjs` 3건이 자동 검사한다.
- **스트리밍 동결 해제**: 사용자 지시에 따라 Wi-Fi Direct P2P 스트리밍은 수정 가능하다.
- **동결 해제(2026-12-24)**: V5.39 동결 규칙을 해제한다. 위 항목도 이제 수정할 수 있으며, 수정 시 **이유·근거·실기 결과를 README 최상단 새 회차에 기록**한다. `regression.test.cjs` 3건은 삭제하지 않고 회귀 감시용으로 유지하고, 값을 바꿨다면 해당 테스트도 함께 갱신한다.
- **버전 표기**: 빌드가 `version-code.txt` 를 자동 증가시키므로 커밋 전 실제 값과 README 표기를 맞춘다.
- **분기**: 통합 완료 후 **`master`** 단일 브랜치를 목표로 하며, V5.39 로 되돌아가야 하면 태그 **`v5.39`** (커밋 `83dd0fc`)를 기준으로 한다.
- **줄바꿈**: `.gitattributes`(`* text=auto`, `.bat/.cmd/.ps1` CRLF)로 저장소는 LF 정규화한다. 줄바꿈만 바뀐 파일을 내용 변경과 섞어 커밋하지 않는다.
- **V5.39 잔여 과제(동결 대상 아님, 5.40 에서 진행)**: 패킷 index/total 검증(`0xFD` 핸들러 직접 설치) · 분석 6.2초(`vision.ask()`) 단축 · 통화 오디오 HFP 거부(`InvocationTargetException`) · `get_location` 실패 · `err=1` 응답 코드 해독.
