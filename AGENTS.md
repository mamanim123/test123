스마트안경 촬영과 이어폰 음성 질의응답(Gemini Live / GPT Realtime)을 결합해 PC(Windows)와 Android(`app.glasses.voice`)에서 동작하는 MaMa-AI 대시보드·블루투스 브리지·모바일 앱 프로젝트.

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

- **프론트엔드 / 대시보드**: 순수 HTML/CSS/Vanilla JS (`dashboard.html`, `dashboard.css`, `dashboard.js`) — PC 브리지와 Android WebView APK가 동일한 대시보드 및 기기 프로필을 공유
- **로컬 백엔드 / 브리지**: Python (`bt_bridge.py`, `bt_audio.py`, `device_profiles.py`, `phone_update.py`)
  - **기본 포트**: `8778` (`http://127.0.0.1:8778/dashboard.html`)
- **JS 런타임 / 테스트**: Node.js 내장 테스트 러너 (`node --test` 기반 `*.test.cjs`)
- **모바일 앱**: Android 12 이상 (`app.glasses.voice`, `glasses-android/` Gradle 빌드, `build-mama.bat`, `glasses-android/build-pc.cmd`)
- **로컬 한국어 호출어 모델**: Vosk 경량 한국어 모델 (`vosk-model-small-ko-0.22/`, 14개 파일, `vosk-model-small-ko-0.22.zip`)

---

## 2. 주요 실행 및 관리 명령

- **npm scripts (`package.json`)**: 없음 (`package.json` 파일이 존재하지 않음)
- **PC 브리지 실행**: `start-glasses.cmd`
- **APK 빌드 및 PC 업데이트 스크립트**: `build-mama.bat`, `glasses-android/build-pc.cmd`
- **Node.js 테스트 실행**:
  - `node --test` (루트의 `ai.test.cjs`, `glasses.test.cjs`, `glasses-scan.test.cjs`, `live.test.cjs`, `live-mobile.test.cjs`, `live-session.test.cjs`, `mock-glasses.test.cjs` 검증)
- **Python 단위 시험 실행**:
  - `bt_bridge_test.py` 및 `tests/test_ai_bridge.py`, `tests/test_bt_audio.py`, `tests/test_phone_update.py`, `tests/test_profiles.py`, `tests/test_saved_ai.py` 실행 (기존 Python 56건 + 6건 통과 유지)
- **Android 실기 로그 확인**:
  - `adb devices` (연결 확인)
  - `adb logcat -d -s VoiceService` (음성 서비스 단계별 오류 진단)

---

## 3. 핵심 아키텍처 지도 (Architecture Map)

### 대시보드 UI 및 기능 모듈 (루트 `*.js`, `*.html`, `*.css`)
- `dashboard.html`, `dashboard.css`, `dashboard.js`: PC와 Android APK가 공통으로 사용하는 메인 대시보드(홈·대화·기기·기록·설정·기능 모음) 화면 및 상태 제어
- `android-ui.js`: Android 환경 전용 UI 연동 및 모바일 화면 상태 처리
- `ai.js`: 일반 Gemini / GPT 텍스트·사진 질문 호출 및 응답 처리
- `live.js`, `live-talk.js`: Gemini Live / GPT Realtime 양방향 실시간 음성·시각 대화 세션 제어
- `camera.js`, `capture-ko.js`: 촬영/사진 입력 처리 및 한국어 캡처 흐름
- `wake.js`: 호출어 대기 및 로컬 한국어 모델 기반 호출 인식 연계
- `toolbox.js`: 기능 모음(내 기억 저장·검색·삭제, 사진/문서 질문, 번역·회의 도구) 제어

### 기기 프로필·스캔·어댑터 계층
- `glasses-core.js`: 기기 어댑터 공통 인터페이스(`createTurn` 계약) 및 어댑터 등록표(`standard`, `mock`만 등록) 관리
- `glasses-scan.js`: BLE/블루투스 기기 스캔, 브리지(`8778` 포트) 통신 및 `serviceUuids` → `manufacturerId` → `namePattern` 순 기기 판정
- `mock-glasses.js`: 실기 없이 UI·턴 계약을 검증하기 위한 모의 안경 어댑터
- `devices/*.json` (`eyevue.json`, `heycyan.json`, `m88.json`, `memomind.json`, `moyoung.json`, `myvu.json`, `protocols.json`, `tunebuds.json`): 제품별 식별자·기능 상태(`confirmed` / `unknown` / `unsupported`)를 정의하는 정적 기기 프로필

### Python 브리지 및 블루투스 진단 (`*.py`)
- `bt_bridge.py`: 포트 `8778` 로컬 HTTP 브리지 서버 (`GET /profiles`, `GET /services`, `POST /profiles/save` 등 제공 및 Host/Origin 검사 수행)
- `bt_audio.py`: Windows 블루투스 통화/미디어 오디오 경로 및 장치 상태 제어
- `device_profiles.py`: `devices/` 기본 프로필과 `devices/user/` 사용자 저장 프로필 병합·검증 로직
- `phone_update.py`: PC 소스 빌드 후 Android 앱으로 업데이트를 전달하는 업데이트 서버/모듈
- `bt_aep_probe.py`, `bt_name_probe.py`, `bt_probe.py`, `bt_radio_probe.py`, `_probe_box.py`, `_probe_scan.py`: 블루투스 장치·라디오·이름·AEP 진단용 프로브 스크립트

### Android 빌드 및 음성 모델
- `glasses-android/`: Android 앱(`app.glasses.voice`) Gradle 설정(`app/build.gradle`, `gradle.properties`, `settings.gradle`, `version-code.txt`) 및 PC 빌드 스크립트(`build-pc.cmd`)
- `vosk-model-small-ko-0.22/`, `vosk-model-small-ko-0.22.zip`: Android/PC에서 사용하는 한국어 호출어 인식 모델(14개 구성 파일 CRC/크기 검사 및 복원 대상)

### 테스트 및 참고 자료
- `*.test.cjs`: AI, 기기 판정, 스캔, Live 세션, 모의 어댑터 등 JS 핵심 모듈 단위 테스트
- `tests/`: Python 브리지·오디오·프로필·업데이트 단위 테스트(`test_*.py`), 브라우저/음성 E2E 스크립트(`*_browser.py`, `auto_wake.py`, `voice_once.py`), Java 테스트(`SceneQuestionTest.java`)
- `vendor/m88-suite/vectors.js`: M88 관련 테스트 벡터 및 라이선스
- `reference/`, `archive/`: 외부 SDK 참고 문서 및 과거 덤프(`dump.txt`~`dump7.txt`)

---

## 4. 에이전트 작업 절대 준수 규칙 (Hard Guardrails)

### 기기 프로필 및 어댑터 규칙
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

### 브리지 보안 및 API 규칙
- **기본 포트 고정**: `glasses-scan.js`와 `bt_bridge.py`의 브리지 기본 포트는 `8778`로 유지한다.
- **Host / Origin 검사**: `bt_bridge.py`의 `do_GET`과 `POST /profiles/save` 등 모든 요청에 Host(및 POST Origin) 검사를 유지한다.
- **사용자 프로필 저장 제약**: `POST /profiles/save`는 `devices/user/<id>.json`에만 쓰며, `id`는 `[a-z0-9-]`만 허용한다. 기기 탭의 `"이 기기를 프로필로 저장"`은 `/services` 결과로 초안을 만들고 모든 `features`를 `unknown`으로 시작한다.

### 수정 주의 및 검증 수칙
- **인코딩**: 모든 소스·JSON·문서 파일은 UTF-8 인코딩을 유지한다.
- **레퍼런스/백업/아카이브 보존**: `reference/`, `archive/`, `AGENTS.md.bak-map*` 파일은 참고/보존용이므로 임의로 수정하거나 삭제하지 않는다.
- **작업 후 필수 검증**: 코드 변경 후 `node --test`와 Python 단위 시험(`bt_bridge_test.py`, `tests/test_*.py`)을 모두 실행하여 기존 통과 건수(Node 45건, Python 56건·6건 등)가 깨지지 않았는지 확인한다.
