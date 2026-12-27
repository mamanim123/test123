# MaMa-AI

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

## V6.35 Live (275) · 음성 확인형 전화·시간 리마인더·안경 저배터리/끊김 안내·테스트/API 개선 · 2026-12-26

브랜치 `master` (`app.glasses.voice` / `app.glasses.voice.fieldtest` V6.35 · `versionCode 275`). 전체 점검에서 확인된 문제점 개선과 핵심 핸즈프리 기능 3종을 추가했다.

### 구현 내용

- **음성 확인형 바로 전화 걸기 및 백그라운드 폴백 (`PhoneTools.java`, `Commands.java`, `Realtime.java`)**:
  - `PhoneTools.dial()`이 화면 미표시·잠금·백그라운드 상태에서도 연락처(`READ_CONTACTS`)와 전화 별칭을 조회해 `notifyAction` 알림 폴백과 18초 음성 확인(`PendingCall`)을 제공하도록 개선했다.
  - `Commands.java` 로컬 명령에서도 연락처 이름 조회 및 `"응/걸어/취소"` 음성 확인 응답을 우선 처리하며, 별칭 등록 시 영문·숫자(`1~20자`)를 허용하고 앱 실행 정규식(`APP_VERB_SUFFIX`) 중복을 제거했다.
  - `Realtime.java`의 `dial_phone` 도구에 `confirm` 파라미터를 추가해 Live 대화 중에도 확인 후 즉시 발신할 수 있도록 했다.
- **기억 기반 시간 리마인더·타이머 이중 경로 (`ReminderManager.java`, `LocalTimer.java`, `Commands.java`, `Realtime.java`)**:
  - `LocalTimer.parseReminder()`로 `"30분 뒤에 약 먹으라고 알려줘"` 형태의 시간+내용 발화를 파싱해 `ReminderManager.schedule()`로 고우선순위 알림 및 `Listen.announce()` TTS 음성 안내를 실행한다.
  - Live 경로(`Realtime.java`)에 `set_reminder(seconds, message)` 도구와 지시문을 추가해 로컬·Live 이중 경로를 모두 지원한다.
- **안경 배터리 부족·연결 끊김 음성 안내 (`Listen.java`, `Main.java`, `HeyCyanSdk.java`)**:
  - `Main.glassesBattery()`에서 안경 배터리 15% 이하 감지 시 10분 쿨다운으로 음성 안내를 출력한다.
  - `HeyCyanSdk.disconnectOnce()`에서 연결 완료(`ready=true`) 후 끊김 발생 시 30초 쿨다운으로 `"안경 연결이 끊어졌습니다."` 음성 안내를 출력한다.
- **Android Deprecated API 및 Python 테스트 구조 개선 (`PhoneTools.java`, `tests/__init__.py`)**:
  - `LocationManager.requestSingleUpdate` → `getCurrentLocation`으로 전환하고, `Geocoder` 호출을 API 33+ `GeocodeListener`와 API 31~32 레거시로 분기했다.
  - 주요 빈 `catch` 블록에 `Log.w` 진단을 보강했고, `tests/__init__.py`를 추가해 `unittest discover -s tests -t .`가 정상 실행되도록 했다.

### 검증 결과 (V6.35)

- **단위 테스트**: `node --test` 80건 통과(3건 USB 스킵, 실패 0건), Python `bt_bridge_test.py` 56건 + `tests/test_*.py` 20건 통과.
- **APK 빌드 및 서명**: `build-mama.bat quiet` (`MaMa-AI.apk`, `MaMa-AI-Live.apk` V6.35 `versionCode 275`) 빌드 성공 및 `apksigner` v2 서명 검증 통과.
- **실기 설치**: `R3CM708PY1E`에 기존 설치본과 현재 PC 디버그 서명 키가 달라 `INSTALL_FAILED_UPDATE_INCOMPATIBLE`로 덮어쓰기 설치 보류(기존 데이터 보존을 위해 삭제하지 않음).

## V6.33 Live (273) · 설정 탭 첫 화면 2×2 퀵 카드·세부 설정 접이식 정리 · 2026-12-26

브랜치 `master` (실기 `R3CM708PY1E` / `SM-G977N` · `app.glasses.voice.fieldtest` V6.33 · `versionCode 273`). 설정 탭 첫 화면 전체를 차지하던 기존 `#wake-controls`를 접이식 카드로 정리하고, 기기 탭과 동일한 2×2 퀵 액션 컬러 카드·호출 이름·AI 모델 카드를 전면에 배치했다.

### 구현 내용

- **설정 탭 상단 2×2 퀵 액션 컬러 카드 (`dashboard.js`, `android-ui.js`)**: `🤖 Live 연결 시험`(민트), `⬆️ PC 업데이트`(블루), `🔐 앱 권한 설정`(에메랄드), `📦 다운로드 APK`(퍼플) 4개 카드를 첫 화면에 배치했다.
- **세부 설정 접이식 정리 및 CSS 충돌 해소 (`dashboard.js`, `dashboard.css`)**:
  - 기존 `#wake-controls`(음성과 카메라 세부 항목)를 하단 `🎙️ 음성 · 카메라 세부 설정` 접이식 아코디언(`.dev-fold`)으로 정리하고, 이중 박스 배경/테두리를 제거했다.
  - `#settings #key-guide`의 기존 밑줄 링크 오버라이드를 제거해 `API 키 발급 ↗` 버튼을 `Live 연결 시험`과 동일한 2열 카드 버튼으로 맞췄다.

### 실기 및 단위 검증 결과 (`R3CM708PY1E`, V6.33)

- **실기 화면 확인**: 테스트폰(`SM-G977N`) 설치 후 설정 탭 상·하단 스크린샷 확인 — 첫 화면 2×2 컬러 카드·호출 이름 카드·AI 모델 카드·하단 아코디언 2종(`음성·카메라 세부 설정`, `시스템 진단`) 모두 겹침·깨짐 없음, WebConsole JS 오류 0건.
- **단위 테스트**: `node --test` 80건(3건 USB 스킵, 실패 0건), Python `bt_bridge_test` 56건 + `tests/` 20건 통과.

## V6.32 Live (272) · 역할 카드 및 설정 탭 카드형 심플 UI/UX 통일 · 2026-12-26

브랜치 `master` (실기 `R3CM708PY1E` / `SM-G977N` · `app.glasses.voice.fieldtest` V6.32 · `versionCode 272`). V6.31 기기 탭에 이어 `역할` 영역과 `설정` 탭도 동일한 그라데이션 카드·배지·2열 버튼·접이식 아코디언 스타일로 통일했다.

### 구현 내용

- **장치 역할 카드 (`dashboard.js`, `dashboard.css`)**: `🎛️ 장치 역할` 단일 카드로 통합하고, `＋ 새 기기` 헤더 버튼, `마이크·스피커 자동 전환` 토글 바, `🎤 마이크`·`🔊 스피커`·`📷 카메라`·`🔁 예비 카메라` 셀렉트, `마이크/스피커 테스트` 2열 그리드로 정리했다.
- **설정 탭 카드화 (`dashboard.js`, `android-ui.js`, `dashboard.css`)**:
  - `🗣️ 음성 · 호출 이름` 카드 (`#wake-controls` + Live/로컬 호출 이름 1줄 폼)
  - `🤖 AI 모델 · API 키` 카드 (제공사 칩 + 초록 암호화 배지 + 2열 `응답 재시험`/`키 삭제·해제`, `Live 연결 시험`/`API 키 발급 ↗`)
  - `⬆️ 앱 업데이트 · 권한` 카드 (`PC에서 업데이트` 강조 버튼 + `다운로드 APK`/`앱 권한 설정` 2열)
  - `🛠️ 시스템 진단 · 최근 120건 로그` 하단 접이식 아코디언 카드(`.dev-fold`)로 기본 접힘 처리
  - 기존 DOM ID 및 이벤트 핸들러 100% 유지.

### 실기 및 단위 검증 결과 (`R3CM708PY1E`, V6.32)

- **실기 화면 확인**: 테스트폰(`SM-G977N`) 설치 후 `기기` 탭(역할 카드) 및 `설정` 탭 상·하단 스크린샷 확인 — 겹침·깨짐 없음, WebConsole JS 오류 0건.
- **단위 테스트**: `node --test` 80건(3건 USB 스킵, 실패 0건), Python `bt_bridge_test` 56건 + `tests/` 20건 통과.

## V6.31 Live (271) · 기기 탭 예쁜 카드형 심플 UI/UX 개편 · 2026-12-26

브랜치 `master` (실기 `R3CM708PY1E` / `SM-G977N` · `app.glasses.voice.fieldtest` V6.31 · `versionCode 271`). 텍스트와 버튼이 세로로 길게 나열되던 `기기` 탭을 기존 번역 허브와 통일된 그라데이션 카드·아이콘·배지 중심의 심플한 카드형 UI로 개편했다.

### 구현 내용

- **상단 2×2 퀵 액션 컬러 카드 (`dashboard.js`, `dashboard.css`)**: `⚙️ 안경 커스텀`(민트), `📡 블루투스 설정`(블루), `🔋 배터리 조회`(에메랄드), `🔄 권한 · 새로고침`(퍼플) 4개 핵심 기능을 2열 컬러 카드로 배치했다.
- **연결 기기 상태 카드 & 등록 기기 접힘 (`android-ui.js`, `dashboard.css`)**: 기기별 상태 점(`●`/`○`), `사용 중`·`🔋 배터리` 알약 배지, 우측 바로가기 버튼으로 정리하고, `이전에 등록한 기기`는 기본 접힘 아코디언(`.dev-fold`)으로 스크롤을 줄였다.
- **기능별 카드 그룹화 & 장치 진단 접힘 (`android-ui.js`)**: `🎵 오디오 · 음악 정책`, `🗺️ 네이버 지도 음성 조작`, `🚀 음성 앱 실행 · 📞 전화 권한`(입력+지정 1줄, 연락처/발신 2열)을 독립 카드로 구성하고, `🛠️ 장치 진단`(BLE 검색/안경 판별/사진 정보)은 하단 접이식 카드로 정리했다. 기존 DOM ID와 이벤트 핸들러는 모두 유지했다.

### 실기 및 단위 검증 결과 (`R3CM708PY1E`, V6.31)

- **실기 화면 확인**: 테스트폰(`SM-G977N`) 설치 후 `기기` 탭 상·하단 전체 스크린샷 확인 — 2×2 퀵 카드, 연결 기기 카드, 오디오/지도/앱 실행/전화 권한 카드, 아코디언 모두 겹침·깨짐 없음, WebConsole JS 오류 0건.
- **단위 테스트**: `node --test` 80건(3건 USB 스킵, 실패 0건), Python `bt_bridge_test` 56건 + `tests/` 20건 통과.

## V6.30 Live (270) · 음악 고음질(`MODE_NORMAL`) 자동 전환·내비 종료/홈 이동 보강·무선 끊김 일시중지(재연결 자동복귀) · 2026-12-26

브랜치 `master` (실기 `R3CXA0PPGAK` / `SM-S926N` Android 17 · `app.glasses.voice.fieldtest` V6.30 · `versionCode 270`). Live·호출 대기 중 음악이 통화 음질(저음질)로 나오던 문제, 네이버 지도 전면 상태에서 `go_home`이 동작하지 않던 문제, 무선 기기 끊김 시 폰 스피커로 자동 전환되거나 오디오 경로 실패가 무한 재시도되던 문제를 수정했다.

### 구현 내용

- **음악 고음질(`MODE_NORMAL`) 자동 전환 (`Listen.java`, `Realtime.java`)**:
  - `Listen.java`: 음악 재생 시 통화 모드를 해제(`clearCommunicationDevice()` + `MODE_NORMAL`)하는 `musicBreak` 로직을 블루투스 헤드셋뿐 아니라 휴대폰 내장 스피커/수화기(`TYPE_BUILTIN_SPEAKER`, `TYPE_BUILTIN_EARPIECE`)에도 적용했다.
  - `Realtime.java`: Live 중 `play_music` 재생이 시작되면 짧은 안내 후 2.8초 뒤 Live를 자동 종료(`Live 음악 고음질 전환 · 호출 대기 복귀`)해 호출 대기의 `MODE_NORMAL` 고음질 모드로 즉시 전환되도록 했다.
- **내비 종료 및 백그라운드 홈 이동 보강 (`MapControl.java`, `PhoneTools.java`)**:
  - `MapControl.goHomeOrStopNav()`: 접근성 서비스가 켜져 있고 네이버 지도가 전면에 있으면 `"안내종료"`/`"안내취소"`/`"경로취소"`/`"종료"` 버튼 클릭을 시도한 뒤 `GLOBAL_ACTION_HOME`으로 이동한다.
  - `PhoneTools.home()`: 접근성 미활성 상태에서도 `SYSTEM_ALERT_WINDOW`(`Settings.canDrawOverlays`)가 허용돼 있으면 포커스가 없어도(`hasWindowFocus() == false`) 홈 인텐트를 직접 실행한다.
- **무선 기기 끊김 시 일시 중지(재연결 자동 복귀) 및 경로 실패 폭주 방지 (`AudioRecovery.java`, `Listen.java`)**:
  - `AudioRecovery.wantsWireless()` / `preferredWireless()`: 무선 이어폰·안경을 선택한 상태에서 연결이 끊기면 휴대폰 스피커로 자동 전환하지 않고 `null`을 반환한다(폰 사용은 사용자가 직접 선택).
  - `Listen.java`: 경로 실패(`catch (Lost)`) 시 즉시 `clearCommunicationDevice()` + `MODE_NORMAL`로 통화 모드를 해제한다. 무선 끊김 시 일시 중지 상태로 2.5초마다 원래 무선 기기 재연결만 감지해 자동 복귀하며, 일반 경로 실패는 점진적 백오프(`2s→15s`) 후 5회 연속 실패 시 무한 재시도를 중단한다.

### 실기 검증 결과 (`SM-S926N`, V6.30)

- **홈 이동 (`go_home`)**: `03:58:23` `LiveTools: request go_home` → `topResumedActivity`가 `com.sec.android.app.launcher/.activities.LauncherActivity`로 즉시 이동 확인.
- **음악 고음질 전환 (`play_music`)**: `03:58:35` `play_music -> media active` → `03:58:38` `Live 음악 고음질 전환 · 호출 대기 복귀` → `03:58:44` `음악 음질 우선 · 통화 경로 해제` → `dumpsys audio`에서 **`mAudioModeOwner: mMode=0 (MODE_NORMAL)`** 확인.
- **경로 실패 폭주**: `음성 입력 경로 실패` 반복 0회.
- **단위 테스트**: `node --test` 80건(3건 USB 스킵, 실패 0건), Python `bt_bridge_test` 56건 + `tests/` 20건 통과.

### 아직 확인 못 한 것

- 실제 블루투스 이어폰/안경 연결 상태에서 전원 차단 → 일시 중지 유지 → 재연결 시 자동 복귀 흐름은 실물 블루투스 기기 연결 상태에서 추가 확인이 필요하다.
- 네이버 지도 안내 중 `MapControl` 접근성 서비스를 켠 상태에서의 `"안내 종료"` 버튼 직접 클릭은 메인폰 접근성 활성화 후 확인이 필요하다.

## V6.29 Live (269) · LTE Live 30초 끊김(`pingInterval`) 해소 및 내장 마이크 호출 대기 1분 주기 리셋 방지 · 2026-12-26

브랜치 `master` (실기 `R3CXA0PPGAK` / `SM-S926N` Android 17 · `app.glasses.voice.fieldtest` V6.29 · `versionCode 269`). 메인폰 LTE 환경에서 Live 세션이 정확히 30초(또는 60초)마다 `SocketTimeoutException`으로 끊기던 원인과, 호출어 대기 중 1분마다 마이크·Vosk가 강제 리셋되던 문제를 수정했다.

### 원인 및 구현 내용

- **LTE Live 30초/60초 끊김 해소 (`Realtime.java`)**:
  - 기존 `OkHttpClient`의 `.pingInterval(15, TimeUnit.SECONDS)`가 LTE 환경에서 15초 내 PONG 미수신 시 멀쩡히 통신 중인 세션을 정확히 `30.00초`(`29.995s`, `30.003s`, `30.004s`) 또는 `59.98초`에 `SocketTimeoutException`으로 강제 종료하던 문제를 확인했다.
  - `pingInterval`을 제거하고 `connectTimeout(15s)` / `readTimeout(0)`으로 설정했다.
  - `onFailure` 진단 로그에 `error.getMessage()`(최대 120자)를 함께 남기도록 보강했다.
  - 오디오 업링크 전송을 20ms 단건(~40패킷/초)에서 80ms 묶음(`2560B` / GPT `3840B`, 최대 95ms, ~10~12패킷/초)으로 변경해 모바일 망 패킷 오버헤드를 줄였다.
- **내장 마이크 호출어 대기 1분 주기 강제 리셋 방지 (`Listen.java`)**:
  - Galaxy S24+(Android 17)의 `AudioSource.VOICE_COMMUNICATION` 노이즈 게이트가 조용한 환경에서 PCM을 `0`으로 누를 때 `digitalSilence >= 12초` 조건이 매 1분마다 발동해 `AudioRecord` 재생성 및 Vosk `decoder.reset()`을 반복하던 문제를 확인했다.
  - 내장 스피커/수화기 경로(`TYPE_BUILTIN_SPEAKER`, `TYPE_BUILTIN_EARPIECE`)는 디지털 무음 먹통 재시작 대상에서 제외하고, 블루투스 경로의 무음 임계치도 20초로 완화했다.

### 실기 검증 결과 (`SM-S926N`, V6.29)

- **LTE 연속 대화 (PC 한국어 TTS 입력)**: `03:40:06` ~ `03:41:37` **91초 연속 유지** (기존 30.00초 끊김 → `SocketTimeoutException` **0회**, 수동 종료 시점까지 생존, `get_datetime`·`get_location` 정상).
- **Wi-Fi 연속 대화 (PC 한국어 TTS + 사진 촬영)**: 45초 테스트(`0.19~0.28초` 응답 지연, `get_datetime`·`get_location` 정상) 및 **75초 연속 대화**(`take_photo` 촬영 2172ms + 분석 3705ms + 음성 전송 일시 중단/재개 + 끼어들기 모두 정상, 오류 **0회**).
- **단위 테스트**: `node --test` 80건(3건 USB 스킵, 실패 0건), Python `bt_bridge_test` 56건 + `tests/` 20건 통과.

### 아직 확인 못 한 것

- LTE 환경에서 서버 응답 지연(KT IPv6-only + 464XLAT 경로에서 간헐적 수초~20초대 지연 누적) 자체는 통신망/IPv6 경로 특성으로 남아 있어, 필요 시 IPv4 우선 DNS 옵션 검토가 필요하다.
- 호출어 자동 대기 상태에서 1분 이상 조용히 둔 뒤 `레코더 재생성 0회` 유지 및 사용자 육성 호출어 인식률은 실사용 중 추가 확인이 필요하다.

## V6.28 Live (268) · 기억 기능(Notebook) Live·로컬 전면 수정 및 실기 검증 · 2026-12-25

브랜치 `master` (실기 `R3CM708PY1E` · `app.glasses.voice.fieldtest` V6.28 · `versionCode 268`). 로컬·Live 양쪽에서 기억 저장·검색·목록·삭제가 안정적으로 동작하도록 전면 수정했다.

### 구현 내용

- **로컬 명령 파싱 순서·자연어 보강 (`Notebook.java`)**:
  - 판정 순서를 **`삭제` → `명시적 검색` → `최근 목록` → `저장`** 으로 재정렬해 `"저장된 기억 알려줘"` 등 조회 질문이 저장으로 오인되던 문제를 제거했다.
  - 저장 패턴은 반드시 저장 동사(`해`/`둬`/`놔`)를 요구하고, `"기억좀해줘"`, `"메모해놔"`, `"기억해줘요"` 등 구어체 표현을 지원한다.
- **Live AI 문맥 검색·삭제 추가 (`Notebook.java`, `Realtime.java`, `Main.java`)**:
  - `Notebook.searchForAi()`: 일치 항목 최대 5건을 반환하고, 키워드 불일치 시에도 최근 5건을 함께 내려줘 AI가 문맥(*"내 차 어디 댔지?" → "주차는 지하 2층 B12"*)으로 찾아낼 수 있게 했다.
  - `delete_memory` Live 도구 및 `Notebook.deleteByQuery()`를 추가해 Live에서도 특정 키워드/최근 기억 삭제가 가능하다.
- **호출어 문법 확장 (`StopWord.java`)**: 대기 문법에 `"기억"`, `"기억해"`, `"기억해 줘"`, `"내 기억"`, `"내 기억 알려 줘"`, `"기억 지워 줘"`, `"메모"`, `"메모해 줘"` 추가.

### 실기 검증 결과 (`R3CM708PY1E`, V6.28)

- **8단계 전 경로 실측 통과**: 앞쪽 저장 → 뒤쪽 구어체 저장 → 조회(저장 오탐 0) → 로컬 검색 → Live 문맥 검색(`내 차 어디 댔지?`) → Live 전체 조회 → Live 키워드 삭제 → 로컬 키워드 삭제 모두 통과.
- **단위 테스트**: `node --test` 80건(3건 USB 스킵, 실패 0건), Python `bt_bridge_test` 56건 + `tests/` 20건 통과.

## V6.27 Live (267) · 대화·동시통역 내용 카카오톡 공유(‘나에게 보내기’) · 2026-12-25

브랜치 `master` (실기 `R3CM708PY1E` · `app.glasses.voice.fieldtest` V6.27 · `versionCode 267`). 대화 내용과 동시통역 기록을 카카오톡 ‘나와의 채팅’으로 간편하게 보낼 수 있는 공유 기능을 추가했다.

### 구현 내용

- **Android 카카오톡 직접 공유 (`Main.java`)**: `MyAI.shareToKakao(text)` 및 `shareChatVoice(interp)` 추가. `Intent.ACTION_SEND` + `com.kakao.talk`으로 카카오톡 공유창을 바로 열고(Android 11+ 패키지 가시성 제약 없이 직접 호출), 카카오톡 미설치 기기에서는 시스템 공유 시트(`ChooserActivity`)로 자동 폴백한다.
- **UI 공유 버튼 (`dashboard.js`, `interpreter.js`)**:
  - 대화 탭 상단에 노란 **`카톡`** 버튼 추가 (최근 대화 기록 `Q/A` 정리 전송)
  - 동시통역 화면 상단 툴바에 **`💬`** 버튼 추가 (통역 타임라인 원문+번역문 정리 전송)
- **음성 명령 이중 경로 (`Commands.java`, `Realtime.java`)**: 로컬(*"대화 내용 카톡으로 보내줘"*, *"통역 내용 카카오톡으로 공유해 줘"*) + Live(`share_kakao` 도구 및 `systemInstruction`) 동시 연결.

### 실기 검증 결과 (`R3CM708PY1E`, V6.27)

- 테스트 기기에 카카오톡 미설치 상태에서 `MyAI.shareToKakao(...)` 호출 시 시스템 공유 시트(`ChooserActivity`)가 정상 실행됨을 확인.
- `node --test`: 80건 통과(3건 USB 스킵, 실패 0건), Python `bt_bridge_test` 56건 + `tests/` 20건 통과.

## V6.26 Live (266) · 음성 마이크·스피커 장치 전환 (로컬 + Live 이중 경로) · 2026-12-25

브랜치 `master` (실기 `R3CM708PY1E` · `app.glasses.voice.fieldtest` V6.26 · `versionCode 266`). 시끄러운 환경이나 대면 통역 시 손을 쓰지 않고 음성으로 입력 마이크와 출력 스피커를 휴대폰·안경·이어폰 사이에서 바로 전환할 수 있도록 구현했다.

### 구현 내용

- **음성 오디오 장치 전환 (`Main.java`)**: `setAudioDeviceVoice(role, target)` 및 `audioDeviceStatus()` 추가. 휴대폰(`phone`), 안경(`glasses`), 이어폰(`earbuds`) 중 연결된 장치를 찾아 `device`/`micDevice`에 저장하고 UI를 즉시 갱신한다.
- **로컬 + Live + 호출어 이중 경로 동기화 (`Commands.java`, `Realtime.java`, `StopWord.java`)**:
  - 로컬 명령: *"마이크 폰으로 바꿔줘"*, *"스피커 안경으로 바꿔줘"*, *"이어폰으로 바꿔줘"*, *"지금 마이크 뭐야?"*
  - Live 도구: `set_audio_device(role=mic|speaker|both, target=phone|glasses|earbuds)` 선언 및 `systemInstruction` 추가.
  - 호출어 대기 문법(`StopWord.grammar`): `"마이크"`, `"스피커"`, `"이어폰"`, `"바꿔 줘"` 원샷 구문 추가.

### 실기 검증 결과 (`R3CM708PY1E`, V6.26)

- **7단계 왕복 실측 통과**: `안경/안경` → `마이크 휴대폰` → `스피커 휴대폰` → `둘 다 안경(복구)` 모두 즉시 반영 및 `MaMaCmd` / `MaMaDiag` 로그 확인.
- **단위 테스트**: `node --test` 80건(3건 USB 스킵, 실패 0건), Python `bt_bridge_test` 56건 + `tests/` 20건 통과.

## V6.25 Live (265) · Android 12 길안내 크래시 수정, 충전소/주소 누락 폴백, `zoom_photo` 영역 확대 · 2026-12-25

브랜치 `master` (실기 `R3CM708PY1E` · `app.glasses.voice.fieldtest` V6.25 · `versionCode 265`).

### 구현 내용

- **Android 12 백그라운드 길안내 크래시 수정 (`PhoneTools.java`)**: API 34 전용 `setPendingIntentBackgroundActivityStartMode` 호출 두 곳 모두 `Build.VERSION.SDK_INT >= 34` 분기를 추가했다.
- **맛집·전기차 충전소·시설 주소 보강 (`Realtime.java`, `PhoneTools.java`)**:
  - `search_place`에서 맛집·추천·충전소·주차장·주유소 요청이거나 결과/주소가 누락된 경우, 현재 지역명(꼬리 문자 정리)을 붙여 절약형 `place_info`로 자동 폴백해 **시설명 + 도로명/지번 주소 + 대표메뉴**를 함께 안내한다.
- **영역 확대 재분석 도구 `zoom_photo` 추가 (`Realtime.java`)**:
  - 스트리밍 최신 고해상도 프레임(`1600×1200`) 또는 최근 촬영 사진에서 지정 영역(`center`/`left`/`right`/`top`/`bottom` 등)을 `1.8~4.0배` 크롭 확대해 재분석한다(저해상도 썸네일 `< 400×300`은 안내 메시지 반환).

### 실기 검증 결과 (`R3CM708PY1E`, V6.25)

- **`전북특별자치도 군산시 삼학동 주변 전기차 충전소` 실측**:
  - 4.15초, 실제 3곳(지린성 앞 공영주차장 · 삼학대우아파트 · 삼학동 주민센터)의 **도로명·지번 주소까지 정확히 응답**.
  - **실제 토큰(`LiveTools`)**: `in=148 / out=191 / total=339`
- **단위 테스트**: `node --test` 80건(3건 USB 스킵, 실패 0건), Python `bt_bridge_test` 56건 + `tests/` 20건 통과.

## V6.22 Live (262) · 모든 권한 일괄 부여, 동시통역 AGC, 절약형 장소/대표메뉴 안내(`place_info`) 실측 · 2026-12-25

브랜치 `5.40` (실기 `R3CM708PY1E` · `app.glasses.voice.fieldtest` V6.22 · `versionCode 262`). 모든 런타임 권한 일괄 요청 및 배터리 최적화 제외, 동시통역 작은 외국어 자동 증폭(AGC), 절약형 장소/대표메뉴 웹 안내(`place_info`)를 구현하고 실기에서 실제 토큰 사용량까지 검증했다.

### 구현 내용

- **모든 권한 일괄 요청 & 자동 부여 (`Main.java`, `glasses-android/build-pc.cmd`)**:
  - `Main.requestMissing()`이 `coreMissing()` 대신 `allMissing()`(카메라·마이크·블루투스·위치 FINE/COARSE·전화·연락처·알림·근거리Wi-Fi)을 한 번에 요청하도록 변경했다.
  - `build-pc.cmd update`에 `adb install -r -g`와 함께 `dumpsys deviceidle whitelist +app.glasses.voice.fieldtest`를 추가해 배터리 최적화 제외까지 자동 적용한다.
- **동시통역 마이크 자동 증폭(AGC) (`Realtime.java`)**:
  - 통역 모드(`bidi` / `listen`)에서 답변 재생 중이 아닐 때, 원거리 상대방·TV 등 작은 외국어(피크 `80~2500`)를 목표 피크 `4200`(최대 `5.5배`, `±30000` 클리핑 방지)으로 부드럽게 증폭해 VAD 누락을 줄였다.
- **절약형 장소·대표메뉴 안내 (`PhoneTools.java`, `Realtime.java`, `Main.java`)**:
  - `place_info(name, area)` 도구 추가: `gemini-3.6-flash` + `google_search` + `maxOutputTokens: 220` + `thinkingConfig.thinkingBudget: 0`으로 호출 시에만 1회 실행하며, 사고 파트(`thought`)를 제외하고 2문장 이내로 요약한다.
  - `Realtime.java` 지시문에 현재 장소/가게 질문 시 `get_location` + 화면(스트리밍 또는 `take_photo`)으로 상호 확인 후 `place_info`로 대표메뉴·특징을 함께 안내하도록 연결했다.

### 실기 검증 결과 (`R3CM708PY1E`, V6.22)

- **권한 확인**: `CAMERA`, `RECORD_AUDIO`, `ACCESS_FINE_LOCATION`, `ACCESS_COARSE_LOCATION`, `BLUETOOTH_CONNECT`, `BLUETOOTH_SCAN`, `CALL_PHONE`, `READ_CONTACTS` 8종 `granted=true` + 배터리 최적화 제외(`user,app.glasses.voice.fieldtest`) 확인.
- **`place_info("이성당", "군산")` 실측**:
  - 응답(3.5초): *"군산 이성당의 대표 메뉴는 얇은 쌀가루 피 안에 팥소가 듬뿍 들어간 단팥빵과, 아삭한 양배추와 채소를 볶아 튀기지 않고 오븐에 구워낸 야채빵입니다. 국내에서 가장 오래된 빵집 중 하나로 두 빵 모두 쫄깃하고 담백한 식감과 오랜 전통의 맛으로 전국적인 사랑을 받고 있습니다."*
  - **실제 토큰(`LiveTools`)**: `in=53 / out=133 / total=186` (불필요한 사고 토큰 0)
- **단위 테스트**: `node --test` 80건 통과(3건 USB 스킵, 실패 0건), Python `bt_bridge_test` 56건 + `tests/` 20건 통과.
- **참고**: F 드라이브 여유 공간 부족(약 95MB)으로 `빌드 파일/V6.22/` 사본 복사만 생략하고 빌드된 APK를 실기 설치했다.

## V6.18 Live (258) · Live/로컬 종료 음성 멘트 & 번역 허브 카드형 UI/UX 개편 · 2026-12-25

브랜치 `5.40` (실기 `R3CM708PY1E` · `app.glasses.voice.fieldtest` V6.18 · `versionCode 258`). 화면을 보지 않는 상태에서도 대화 종료 여부를 귀로 바로 알 수 있도록 음성 멘트를 추가하고, `번역` 진입 화면을 카드형 UI/UX로 전면 개편했다.

### 구현 내용

- **Live / 로컬 종료 음성 멘트 (`Listen.java`)**:
  - *"들어가"* / *"라이브 중지"* 등으로 Live가 종료돼 호출 대기로 복귀할 때 `"네, 들어갈게요."`(시간 종료 시 `"대화 시간이 끝나 대기할게요."`, 기타 종료 시 `"대화를 종료하고 대기할게요."`) TTS 멘트를 출력한다.
  - 로컬 명령 대기 중 *"중지"* / *"그만"* / *"들어가"* 로 취소할 때 `"네, 중지할게요."` 멘트를 출력한다.
- **`번역` 허브 카드형 UI/UX 개편 (`toolbox.js`, `interpreter.js`, `dashboard.css`)**:
  - 기존 버튼 나열 UI를 **2열 히어로 카드(`🎧 외국어 실시간 듣기` / `🤝 1:1 양방향 통역`) + `📷 사진·간판·메뉴판 번역` + `✍️ 문장 번역` + 통역 목소리 전환** 카드형 대시보드로 교체했다.
  - `Interpreter.open(mode, view)`가 모드(`listen`/`bidi`)와 뷰(`split`/`chat`)를 받아 즉시 해당 화면으로 진입한다.
  - 원탭 언어 칩을 12개 언어+자동 감지(영어·일본어·중국어·베트남어·태국어·스페인어·프랑스어 + **독일어·러시아어·이탈리아어·인도네시아어·카자흐어**)로 확장했다.

### 검증 결과

- `node --test`: 83건 중 80건 통과(3건 USB 스킵, 실패 0건)
- Python: `bt_bridge_test` 56건 + `unittest discover -s tests` 20건 통과
- `MaMa-AI V 6.18` v2 서명 검증 및 실기(`R3CM708PY1E`) 설치 `Success`
- 실기 스크린샷 검수 완료: `번역과 회의` 허브, `1:1 양방향` 대면 분할 화면, `듣기 전용` 화면 3종 확인
- **아직 확인하지 못한 것**: 실제 음성 발화로 *"들어가"* / *"중지"* 호출 시 종료 멘트 실청취 확인.

## V6.17 Live (257) · 호출어 원샷 문법 확장, 음성 스트리밍·착용감지·안경배터리 이중 경로 동기화, 호출 비프음 · 2026-12-25

브랜치 `5.40` (실기 `R3CM708PY1E` · `app.glasses.voice.fieldtest` V6.17 · `versionCode 257`). 호출어 로직 점검 결과를 반영해 음성 제어 정확도와 피드백을 강화하고, `안경 커스텀` 화면의 스트리밍 직접 제어와 2번 누르기 기본값을 정리했다.

### 구현 내용

- **호출어 원샷 문법 확장 (`StopWord.java`)**: `grammar(name, localName)`에 `"스트리밍"`, `"스트리밍 켜 줘"`, `"스트리밍 꺼 줘"`, `"영상"`, `"화면"`, `"안경 배터리"`, `"착용 감지"`, `"동시통역"` 등 원샷 명령을 추가했다. Live 중지어 전용 문법(`grammarForStop`)은 분리 유지해 중지어 오탐 증가를 방지했다.
- **호출어 승인 비프음 (`Listen.java`)**: `wakeAccepted` 직후 `ToneGenerator(STREAM_NOTIFICATION, 45)`로 80ms 짧은 확인음을 별도 스레드에서 재생해 화면을 보지 않고도 호출 인식 여부를 알 수 있게 했다.
- **음성 제어 결과 검증 및 이중 경로 동기화 (`Main.java`, `Commands.java`, `Realtime.java`)**:
  - `Main.streamVoice(boolean)`가 안경 연결·카메라 선택·현재 실행 상태를 검사해 실제 안내 문구를 반환하도록 변경(`Commands.java` 로컬 경로 및 `Realtime.java` `start_stream`/`stop_stream` Live 경로 동시 반영).
  - `Main.glassesBatteryPercent()`, `Main.wearVoice(boolean)`, `Main.openInterpreterVoice()`를 추가해 로컬(`Commands.java`: 배터리·착용 감지·동시통역 열기)과 Live(`Realtime.java`: `set_wearing_detection`, `get_glasses_battery` 도구 선언 및 `systemInstruction`) 양쪽에서 동일하게 동작하도록 맞췄다.
- **안경 커스텀 UI 정리 (`GlassesCustom.java`, `glasses-custom.js`, `dashboard.css`)**:
  - `2번 누르기` 기본값을 `none`(사용 안 함)으로 정리하고 상단 카드에 `스트리밍 시작 / 중지` 버튼을 추가했다. 토글 스위치 CSS 정렬을 수정했다.

### 검증 결과

- `node --test`: 83건 중 80건 통과(3건 USB 스킵, 실패 0건)
- Python: `bt_bridge_test` 56건 + `unittest discover -s tests` 20건 통과
- 실기(`R3CM708PY1E`, `MaMa-AI V 6.17` v2 서명 설치):
  - `SDK 준비 완료 · ready=true`, 볼륨/착용 감지 조회, `안경 커스텀` UI 스크린샷 및 토글 정렬 확인
  - 스트리밍 시작 → 9.7초 만에 `1600×1200` 첫 프레임 수신 → 스트리밍 중지(`false`) 왕복 검증 완료
- **아직 확인하지 못한 것**: 실제 음성 발화로 호출어 원샷 명령("비서야 스트리밍 켜줘/꺼줘", "비서야 안경 배터리", "비서야 착용 감지 켜줘") 및 호출 비프음 실청취 확인.

## V6.15 Live (255) · 안경 커스텀 쉬운 UI, 착용 감지·음악 볼륨 실측 제어, 2번 누르기 스트리밍 연결 · 2026-12-25

브랜치 `5.40` (실기 `R3CM708PY1E` · `app.glasses.voice.fieldtest` V6.15 · `versionCode 255`). 공식 앱(`com.glasssutdio.wear`) `btsnoop` 풀 원본(`snoop/captures/hci-1798200596782654600.cfa`) 및 벤더 SDK(`glasses_sdk_20250723_v01.aar`) 정적 분석 결과를 바탕으로 실제 동작하는 하드웨어 제어와 쉬운 한국어 UI를 반영했다.

### 확인·구현 내용

- **셔터음/LED 리버스 엔지니어링 결론**:
  - 공식 앱 APK(`snoop/official-1.0.185.apk`), 벤더 SDK, 실제 사진 촬영 3회(`bc 41 02 01 01` → `02 01 01 ff ff` → `bc 73`) 패킷 모두에 안경 본체 셔터음 무음·LED 제어 BLE 명령은 존재하지 않는다(안경 펌웨어 내부 처리).
  - `bc` 프레임 `[4..5]` 2바이트가 `payload`의 **`CRC-16/MODBUS` (LE)** 임을 7/7 샘플로 검증했다.
- **하드웨어 실측 제어 (`HeyCyanSdk.java`, `GlassesCustom.java`, `Main.java`)**:
  - `착용 감지` (`bc 46`, `wearCheck`): 조회 및 ON/OFF 왕복 실측 성공(`true → false → true`).
  - `안경 음악 볼륨` (`bc 51`, `getVolumeControl` / `setVolumeControl`): 조회(`음악 10/16 · 통화 15/16 · 시스템 10/16`) 및 음악 채널 변경 왕복 실측 성공(`10 → 6 → 10`).
  - `GlassesCustom.buildBcFrame(cmd, payload)`(`CRC-16/MODBUS` 자동 계산) 및 `sendBcFrame` 브리지 추가(`0xBC` 시작 프레임은 `cmd=0x41`로 이중 포장하지 않고 GATT 직접 전송).
- **물리 버튼 2번 누르기 연결 (`HeyCyanSdk.java`, `Main.java`)**:
  - 실측 `bc 73 kind=0x01` 페이로드(`[01][사진수][00][영상수][00][녹음수][00][01]`)에서 2번 누르기 시 `영상수`(`data[9]`) 증가를 감지해 설정된 보조 동작(`실시간 스트리밍 켜기/끄기` / `동시통역 열기` / `음성 중지` / `사용 안 함`)을 실행한다.
  - 3번 누르기 전용 BLE 패킷은 안경이 별도로 보내지 않음을 확인했다.
- **쉬운 한국어 UI & 접이식 BLE 스누퍼 (`glasses-custom.js`)**:
  - `촬영 결과 음성 안내` → `AI 설명 소리로 읽어주기 (폰/이어폰)`으로 명칭 명확화, 안경 본체 셔터음·LED 펌웨어 고정 안내 추가.
  - 개발자용 `CRC-16/MODBUS` 프레임 전송기·원시 HEX·BLE 로그는 하단 접이식 `개발자용 BLE 스누퍼 / 역공학 (펼치기)` 안으로 숨김.

### 검증 결과

- `node --test`: 83건 중 80건 통과(3건 USB 스킵, 실패 0건)
- Python: `bt_bridge_test` 56건 + `unittest discover -s tests` 20건 통과
- `MaMa-AI V 6.15` v2 서명 검증 및 실기 설치(`Success`), WebView CDP 실측 11/11 항목 통과

## V6.11 Live (251) · 스트리밍·일반 발화 중 로컬 중지어 오탐 끊김 수정 · 2026-12-25

브랜치 `5.40` (실기 `R3CM708PY1E` · `app.glasses.voice.fieldtest` V6.11 · `versionCode 251`). 스트리밍을 켜고 "내가 있는 곳 날씨 확인해 줘" 등 일반 질문을 말할 때 로컬 Vosk 중지어 인식기가 `"취소"` / `"중지"`로 오인식해 Live 세션을 강제 종료하던 문제를 수정했다.

### 원인 및 수정 내용

- **원인**: `StopWord.grammar()`에 `"[unk]"` 토큰이 없고 `Realtime.stopWord()`가 단어 신뢰도(`conf`)를 검사하지 않아, 문법에 없는 일반 발화가 2음절 중지어(`"취소"`, `"중지"`)로 강제 매핑되며 세션을 즉시 끊고 있었다(`VoiceService: 로컬 중지 명령 감지: 취소`).
- **수정**:
  - `StopWord.java`: `grammarForStop()`에 `"[unk]"` 토큰을 추가하고, Vosk 결과의 단어별 신뢰도(`conf`) 평균이 `0.72` 이상이며 `[unk]`가 포함되지 않은 경우만 허용하는 `confident(JSONObject res)`를 추가했다.
  - `Listen.java`: 중지어 `Recognizer` 생성 시 `stopUse.setWords(true)`를 설정해 단어 신뢰도를 출력하도록 했다.
  - `Realtime.java`: `stopWord()`에서 `StopWord.confident(res)`를 통과한 경우에만 세션을 종료하고, 낮은 신뢰도 오탐은 `로컬 중지 오탐 무시(낮은 신뢰도)` 로그만 남기고 무시한다.
- **검증**: `node --test` 83건 중 80건 통과(3건 USB 스킵, 실패 0건), `glasses-android/build-pc.cmd update`로 `MaMa-AI V 6.11` 실기 설치 완료.

## V6.10 Live (250) · 양방향 동시통역 엔진 및 전용 UI/UX 구현 · 2026-12-25

브랜치 `5.40` (기준 커밋 `f1ded29`, 실기 `R3CM708PY1E` · `app.glasses.voice.fieldtest` V6.10 · `versionCode 250`). 기존 단방향(`targetLanguageCode: "ko"`) 동시통역과 임시 버튼 UI를 전면 개편하여, 어떤 외국어가 들려도 한국어로 말해주고 내가 한국어로 대답하면 상대 외국어로 크게 보여주며 들려주는 양방향 동시통역 시스템과 전용 대면 UI를 구현했다.

### 구현 내용

1. **Android 양방향 통역 엔진 (`Realtime.java`, `Main.java`)**
   - **`bidi` (1:1 양방향 통역) 모드**: `interpreter`가 `bidi:auto` 또는 `bidi:<언어>`일 때 일반 Live 오디오 모델에 통역 전용 `systemInstruction`(`bidiPrompt()`)과 입·출력 전사(`inputAudioTranscription` / `outputAudioTranscription`)만 적용한다(도구·첫 인사 없음). 한국어 발화는 직전 상대 언어(또는 지정 언어)로, 외국어 발화는 자동 감지해 한국어로 즉시 번역·발화한다.
   - **`listen` (듣기·자막 전용) 모드**: 기존 `gemini-4-live-translate` + `translationConfig(targetLanguageCode: "ko")` 경로를 `listenOnlyMode()`로 분리 유지해 강연·영상 청취용 단방향 한국어 연속 통역을 지원한다.
   - **언어별 다시 듣기(TTS)**: `Main.java`에 `speak(String text, String lang)` 및 `Phone.send('speak', { text, lang })`를 추가해 한국어뿐 아니라 영어·일본어·중국어·베트남어·태국어·스페인어·프랑스어 번역문을 해당 언어 억양으로 다시 재생한다.

2. **전용 동시통역 UI/UX (`interpreter.js`, `dashboard.html`, `dashboard.css`, `toolbox.js`, `live-talk.js`, `android-ui.js`)**
   - **대면 분할 뷰 & 180도 반전**: 상단(상대방 화면 · 한국어→외국어 크게 표시, `⇅` 버튼으로 180도 회전 가능)과 하단(내 화면 · 외국어→한국어 표시)으로 분리하고, 최근 발화 쪽 카드에 초록 하이라이트(`.active-pane`)를 표시한다.
   - **대화 기록 뷰 & 컨트롤**: 좌/우 말풍선 타임라인(`💬 기록`), `1:1 양방향` / `듣기 전용` 전환, 원탭 언어 칩(`자동 감지`, `영어`, `일본어`, `중국어`, `베트남어`, `태국어`, `스페인어`, `프랑스어`), 글자 크기 3단계(`Aa`), 목소리(`👨 남성`/`👩 여성`), 다시 듣기(`🔊`) 및 복사 지원.
   - **실시간 상태 동기화**: `live-talk.js` `nativeTurn()`에서 `Interpreter.onTurn()`을, `android-ui.js` `update()`/`changed()`에서 `Interpreter.syncState()`를 호출해 스트리밍 자막·상태 배지·`■ 통역 중지` 버튼을 즉시 반영한다.
   - **APK 패키징 등록**: `glasses-android/app/build.gradle`의 `sharedDashboard` 태스크에 `interpreter.js`를 포함했다.

### 실기 검증 및 로그 확인 (`R3CM708PY1E`, V6.10)

- **화면·UI 검증**: `번역` → `동시통역` 진입, `⇅` 180도 화면 반전, `🎙 통역 시작` → `■ 통역 중지` 전환 및 상태 배지(`● 통화 장치 연결 중 · 한국어 ↔ 자동 감지`) 실시간 반영 확인.
- **실제 양방향 발화 로그 (`MaMaDiag`, `19:35~19:36`)**:
  - `양방향 통역 세션 시작 · 대상 auto · 목소리 Kore` → `Live 연결 완료 · 모델 gemini-live-1`
  - 6회 연속 발화에서 `ACTIVITY_START/END` → `Live 사용자 전사 수신` → `Live 번역문 수신` → `Live 답변 오디오 출력 시작/종료`(응답 출력 지연 약 `130~210ms`) 정상 동작 확인.
  - 마이크 `빈읽기 0`, `재생중 피크 0~24`(에코/하울링 없음), 종료 시 `음성 종료 요청` → `음성 서비스 해제`까지 오류 없이 완료.
- **단위 테스트**: `node --test` 83건 중 80건 통과(3건 USB 스킵, 실패 0건), Python `bt_bridge_test.py` 56건 + `tests/test_*.py` 20건 통과.

### 문제 발생 시 점검 및 수정 가이드

- **동시통역 버튼 클릭 시 전용 화면이 안 열릴 때**:
  - `glasses-android/app/build.gradle`의 `sharedDashboard` `include` 목록에 `'interpreter.js'`가 포함되어 있는지 확인하고, `dashboard.html`에 `<script src="interpreter.js"></script>`가 `toolbox.js`보다 먼저 로드되는지 확인한다.
- **`통역 시작` 클릭 시 "Android 앱에서 동작합니다" 안내창이 뜰 때**:
  - `android-ui.js`가 `const Phone`으로 선언되어 있으므로 `window.Phone`이 아니라 `typeof Phone !== 'undefined' ? Phone : null` (`interpreter.js` `nativePhone()`)로 참조해야 한다.
- **세션이 켜졌는데 버튼(`■ 통역 중지`)이나 상태 배지가 안 바뀔 때**:
  - `android-ui.js`의 `update()`(900ms 폴링) 안에 `window.Interpreter?.syncState?.({ active: !!active, phase: state.status || '', streaming: !!state.streaming })`가 유지되고 있는지 확인한다. (`state.phase`가 아니라 `state.status`가 네이티브 상태 문자열이다.)
- **양방향 통역이 안 되거나 AI가 질문에 대답(잡담)해 버릴 때**:
  - `Realtime.java`의 `bidiInterpretMode()`에서 `interpreter` 값이 `"bidi:..."`로 시작하는지, `bidiPrompt()`의 통역 전용 지시문이 적용되었는지 확인한다. 듣기 전용(`translationConfig`)은 `listenOnlyMode()`에서만 실행되어야 한다.
- **번역 음성이 상대방에게 안 들리거나 너무 작을 때**:
  - 이어폰/안경이 연결돼 있으면 `AudioTrack`(`USAGE_VOICE_COMMUNICATION`)이 이어폰으로만 출력된다. 대면 통역 시 상대에게 들려주려면 기기 탭에서 출력 장치를 폰 스피커로 바꾸거나, 카드의 `🔊 다시 듣기`(`Main.speak(text, lang)`)를 사용한다.
- **실기 로그 확인 명령**:
  - `adb logcat -d -s MaMaDiag LiveTools VoiceService MaMaCmd AndroidRuntime`으로 세션 시작·전사·오디오 출력·종료 로그를 확인한다.

## V5.39 동결 규칙 해제 · 회귀 테스트만 유지 · 2026-12-24

- **해제 사유**: V5.39 동결 대상 4가지(`PHOTO_TIMEOUT_MS` 10000 · `PHOTO_MAX_TRIES` 1 · `PHOTO_SETTLE_MS` 250 · `isJpeg` 매직바이트·끝마커)와 SDK 연결 로그 3줄은 `83dd0fc`→HEAD(`037a3e2`, 45커밋) 동안 한 번도 바뀌지 않았고, 동결이 막고 있던 잔여 과제(패킷 index/total 검증 `0xFD` 핸들러)도 V5.91에서 구현됐다.
- **유지**: `regression.test.cjs` 3건은 삭제하지 않고 회귀 감시용으로 유지한다(값을 바꿀 때 테스트도 함께 갱신). `AGENTS.md` 4.5 문구를 "동결"에서 "기준선 유지·회귀 감시"로 갱신했다.

## V5.91 Live (231) · 물리 셔터 자동 원본 수신·AI 설명 실기 검증 · 2026-12-23

브랜치 `5.40` (기준 커밋 `b663a92` / V5.89 `24dd857`). 실기 `R3CM708PY1E` (`app.glasses.voice.fieldtest` V5.91, `versionCode 231`)에서 안경 물리 셔터 1회 촬영 → 원본 수신·갤러리 저장 → 카메라 SDK 복귀 → AI 한국어 설명·음성 출력 경로를 구현하고 실측했다. V5.39 동결 기준선(SDK 연결 로그 3줄, 수동 촬영→썸네일 상수·`isJpeg`)은 유지했다.

### 구현 내용

- **물리 촬영 후보 관찰 및 새 파일 판별**: `devices/protocols.json`에 `mediaCount`(`BC 73` tag `0x01`) 항목을 추가하고 `HeyCyanSdk.MediaObserver`와 `PhysicalCapture.java`(`sameOrImported` 포함)를 구현했다. `tests/PhysicalCaptureTest.java`로 목록 순서 변경, 개수 동일 교체, 중복 알림, 복수 파일 추가 차단 검증을 통과했다.
- **원본 자동 수신·저장 및 SDK 복귀**: `GlassesLink.FileSession`, `OriginalPhoto.java`, `AutoPhoto.java`를 추가해 새 사진 1건만 검증·갤러리 저장한 뒤 카메라 SDK(`ready=true`)로 복귀하도록 구성했다.
- **홈 화면 토글 및 AI·음성 연결**: `dashboard.html`/`dashboard.js`/`dashboard.css`/`Main.java`에 `안경 버튼 사진 자동 설명 켜기` 토글(기본 꺼짐, 화면 이탈·통화·스트리밍 시 자동 종료)을 추가하고, 검증된 분석용 축소본(2048×1538)으로 `Cloud.ask()` 호출 후 `app.speak()`로 출력한다.

### 실기 검증 결과 (4회 시도 · 3회 성공)

- **1회차 성공**: 감지 `11:49:01.994` (`46 → 47`) → BLE·P2P 약 19.6초(제어 3회 시도, IP `192.168.49.33`) → 원본 다운로드·저장 약 1.7초(원본 `3280×2464` · `857,821`바이트, AI 입력 `2048×1538`, 목록 `47 → 46 · 남음=false`) → SDK 복귀 약 1.6초(`ready=true`) → AI 분석 약 5.9초(**61자** 설명 완료). 총 약 30.7초.
- **2회차 성공**: 감지 `11:53:03.714` (`46 → 47`) → BLE·P2P 약 6.6초(제어 1회 시도) → 원본 다운로드·저장 약 2.2초(원본 `3280×2464` · `954,789`바이트, AI 입력 `2048×1538`, 목록 `47 → 46 · 남음=false`) → SDK 복귀 약 1.6초(`ready=true`) → AI 분석 약 3.9초(**64자** 설명 완료). 총 약 16.3초.
- **3회차 타임아웃 복구**: 감지 `11:54:18.359` (`46 → 47`) → BLE 제어 2회 시도 후 피어 연결 요청했으나 안경 측 Wi-Fi Direct 연결이 성립되지 않아 45초 타임아웃(`11:55:04.983`, `안경 Wi-Fi 연결 시간 초과`)으로 안전 종료, `11:55:06.604` SDK `ready=true` 복귀 확인. 오감지·중복 호출 0건.
- **4회차 성공**: 감지 `12:03:11.849` (`48 → 49`) → BLE·P2P 약 6.1초(제어 1회 시도) → 원본 다운로드·저장 약 1.9초(원본 `3280×2464` · `886,627`바이트, AI 입력 `2048×1538`, 목록 `49 → 48 · 남음=false`) → SDK 복귀 약 1.6초(`ready=true`) → AI 분석 약 4.2초(**86자** 설명 완료). 총 약 15.7초. (이후 배터리 18%로 시험 종료)

### 단위 테스트

- Node (`node --test`): 87건 통과, 0건 실패, 3건 건너뜀(USB 실기 조작) — V5.39 동결 3건 포함
- Python: `bt_bridge_test.py` 56건 통과, `tests/test_*.py` 20건 통과
- Java: `tests/PhysicalCaptureTest.java` 통과 (`PhysicalCapture OK`)

### 아직 확인하지 못한 것

- 3회 연속 무중단 성공(현재 4회 시도 중 3회 성공, 3회차 1회 Wi-Fi Direct 피어 연결 시간 초과 후 복구)
- 수동 촬영 / Live 대화 / 스트리밍 / 취소 회귀 실기 확인 및 이어폰 실청취 결과 기록

## V5.89 Live (229) · 스누핑 검증과 안경 원본 사진 전송 · 2026-12-23

브랜치 `5.40`은 현재 저장소의 `main`에서 만들었다. V5.88 (228) 영상 프레임 진단 변경은 `aef3260`에 보존했다. 실기 SM-G977N Android 12에 `app.glasses.voice.fieldtest` V5.89를 업데이트 설치했다. SDK 연결 로그와 촬영·썸네일 동작은 유지했다.

### 확인한 결과

- 12월 22일 old.cfa 49,384레코드에서 ACL 연결 0x40, ATT 쓰기 0x8E 529건과 알림 0x90 1,954건을 구별했다. 이전 1,157개는 바이트 패턴 후보 수다. 재조립 후 CRC 통과 1,150개 중 269개가 여러 ATT 값에 걸쳐 있었고 미완성 후보 2개를 제외했다.
- 촬영 요청 10회의 순서는 접수 4회, 거부 5회, 접수 1회였다. 동일 페이지 중복 147개를 제외하고 접수된 5개 모두 JPEG 384×288 디코딩에 성공했다. 23일 10시 55분까지의 새 전체 덤프에서도 6개를 복원해 디코딩했다.
- 10시 54분 V5.88 두 차례 모두 전송 제어 응답 뒤 시작 요청이 반복됐다. 그룹 소유자 협상 뒤 약 30초에 그룹 생성이 실패했다. V5.89는 CRC·길이와 요청 내용이 맞는 제어 응답을 받으면 시작 명령 재전송만 중단한다. 그룹과 IP를 모두 확인해야 목록을 요청한다.
- V5.89에서 10시 57분, 58분, 59분에 세 번 연결해 매번 미디어 44개를 조회했다. 두 번째는 첫 GATT 쓰기가 실패한 뒤 5초 후 재시도에서 회복했다. 첫 시험에서 사진 한 장을 폰 갤러리에 저장했다. 841,361바이트, JPEG 3280×2464이며 안경 HTTP 200 응답 본문과 저장 파일의 SHA-256이 일치했다. 세 차례 결과만으로 기존 실패 원인을 단정하지 않는다.
- 시험 후 Wi-Fi Direct 그룹과 임시 CDP 포워딩을 정리하고 SDK ready=true를 확인했다. 스트리밍은 재시작하지 않았다.

### 버튼 입력과 보관 주의

- 10시 59분 50초까지의 전체 HCI 자료 69,330레코드 중 CRC 통과 1,461건을 확인했다. 10시 57분 03.641초에 파일 전송 시작 1회, 07.344초에 제어 응답, 10.504초에 IP 알림을 확인했다.
- 공식 앱 앨범을 열었을 때 44개가 표시됐다. 이후 MaMa-AI로 저장한 사진은 다음 안경 목록에서 빠졌고 다른 파일이 추가됐다. 폰 사본은 확인했으나 안경에서 원본이 삭제됐는지, 가져오기 목록에서만 빠졌는지는 미확인이다. 원본 보존이 중요하면 목록 조회만 사용한다.
- 사용자가 물리 셔터를 한 번 누른 구간에서 10:58:12.547 레코드 68935의 BC 73 페이로드 `01 2b 00 00 00 00 00 01`이 10:58:17.186 레코드 68940에서 `01 2c 00 00 00 00 00 01`로 변했다. 직전 10초 내 같은 연결에서 셔터 요청이 없었다. 43에서 44로 증가한 값은 미디어 개수로 추정한다. 버튼 고유 코드로 확정하지 않았다.

### 재현

`python snoop/export_hci.py`로 USB 연결 폰의 진단 ZIP을 메모리에서 처리해 HCI H4 파일만 `snoop/captures/`에 저장한다. 전체 덤프에는 다른 블루투스 통신과 사진 데이터가 포함될 수 있으므로 저장소에 올리지 않는다. `node snoop/summary.cjs idle`은 순환 요약 전용이다. 이 폰에서 요약에는 실제 안경 전송이 빠졌다. 아래 명령의 FILE은 전체 CFA 경로로 바꾼다.

```text
node snoop/apk/snoop/parse-cfa.cjs FILE --handle 0x40 --att 0x8e
node snoop/apk/snoop/cmd-summary.cjs FILE
node snoop/apk/snoop/analyze-shot-pairs.cjs FILE --decode
node snoop/apk/snoop/timeline.cjs FILE 10:58:17 8
```

핸들은 연결마다 달라질 수 있다. 시간은 덤프에 기록된 숫자를 사용하며 폰 로그와 대조한다. JPEG 디코딩은 Python과 Pillow가 필요하다. `node snoop/wifi-media-test.cjs <안경주소> <프로필서비스UUID> --list-only`는 최신 Live WebView에 연결된 ADB 포워딩이 필요하다. 옵션을 빼면 파일명 정렬상 마지막 사진 한 장을 저장한다. 이전 회차의 인자 없는 실행 안내와 후보 개수는 이 기록을 우선한다.

### 검증과 아직 확인 못 한 것

Node 87개 통과, 실기 자동 조작 3개 건너뜀. Python 브리지 56개와 추가 19개 통과, 1개 건너뜀. Java GlassesFramesTest와 PhotoPacketsTest 통과. FieldTest 빌드와 APK v2 서명 검증 통과. 물리 버튼 재할당, LED·셔터음·음량 제어와 원본 사진의 AI 입력 자동 연결은 확인하지 않았다.

## V5.87 사진 분석 시간 편차 제거 · 같은 조건 3회 실측 · 2026-12-23 10:14~10:17 KST

정본: `main` (공유 저장소`mamanim123/test123`) · 실기 `app.glasses.voice.fieldtest` **V5.87 (227)** · SM-G977N Android 12

### 왜 복불복이었나

`Cloud.ask()` 하나에 두 가지가 함께 있었다.

| 문제 | 수정 전 | 영향 |
|---|---|---|
| 사고(thinking) 차단이 특정 모델명에만 걸려 있음 | `if(model.contains("2.5-flash"))` | 실기 모델은 `gemini-3.6-flash` → **thinkingBudget=0 미적용** → 매번 다른 길이로 사고 |
| 출력 상한·temperature 없음 | 없음 | 답이 길어지면 그만큼 느려지고 회차마다 길이가 달라짐 |

2·3회차는 5초 차이 바로잡고 '다시 해봐'가 필요한 상태였다면, 이제 같은 조건에서 같은 길이로 답한다.

### 수정 내용 (`Cloud.java`)

- `gemini-3.6-flash`·`2.0-flash`·`thinking` 까지 thinkingBudget=0 적용
- 사진 분석 `maxOutputTokens=1024`, 일반 질문 700
- `temperature=0` 고정 (같은 사진 → 같은 길이의 답)
- **진단 로그 추가**: `LiveTools: vision http {ms}ms · {KB}KB · {B}B`

### 실측 (같은 조건 3회 · 스트리밍 중・안경 카메라・사진 보고 답하기 → 안경으로 촬영해 설명 듣기)

| 회차 | 셔터→썸네일 | 서버 응답(`vision http`) | 답변 바이트 | 썸네일 |
|---|---|---|---|---|
| 1 | 5.09초 | **7538ms** | 4962B | 19,406B · 384×288 |
| 2 | 8.41초 | **7688ms** | 5969B | 19,280B · 384×288 |
| 3 | 4.29초 | **6058ms** | 3545B | 19,218B · 384×288 |
| 편차 | 4.12초 | **1630ms** | 2424B | 188B |

- 서버 응답 편차 **1630ms**(6058~7688) — 수정 전 V5.82 기록의 Live 촬영→첫 응답 **31.64초 / 11.51초 / 33.28초**(편차 21.77초)와 직접 비교는 경로가 다르나, 같은 경로에서 서버 응답만 보면 6~8초대로 모였다.
- 병목은 이제 서버가 아니라 **BLE 썸네일 수신**(4~8초, 편차 4.12초)이다. 패킷 수는 19~20개로 같으나 도착 간격이 30~90ms로 흔들리고 같은 index를 2~8번 중복 전송한다(로그 `0xFD 순서 어긋남`).

### 아직 확인 못 한 것

- 사고(thinking) 끄기가 실제로 답변 **품질**을 떨어뜨리는지 비교하지 않았다(같은 사진에 대한 답 내용을 대조하지 않음).
- 3회 모두 **384×288 썸네일**이다. 원본 해상도 경로(Wi-Fi `err=1` 거부)는 그대로 막혀 있다.
- 프롬프트에 "외국어가 보이면 ---KO--- …" 긴 지시가 항상 포함되므로, 단순 사물 질문에도 번역 지시가 함께 나간다. 이 길이가 응답 시간에 미치는 영향은 분리 측정하지 않았다.

## V5.83~V5.86 (223~226) — 기록 누락분 복원

이 회차들은 빌드는 했으나 README 기록이 남지 않았다. 커밋 로그 기준 사실만 정리한다.

| 버전 | versionCode | 커밋 | 내용 |
|---|---|---|---|
| V5.83~85 | 224~225 | (커밋 없음, 중간 빌드) · `9579192` | `FilePeers.java` 신설(97줄) · `GlassesLink`·`LiveFrames`·`Realtime` 수정 — **Live 영상 직접 응답 및 파일 전송 제어** (커밋 메시지에 "실기 미검증" 명시) |
| V5.86 | 226 | `bd781f1` | **Live 모델 `gemini-live-1` 전환**, 서버 종료 이유 기록, `Realtime`/`SceneQuestion`/`Main` 정리 · 대화 실기 확인 |
| V5.87 | 227 | (이번 회차) | 위 사진 분석 시간 편차 제거 |

### 이번 회차 발견 (설치·검증 중)

- 이 PC에서 빌드한 APK는 **다른 debug 키**로 서명되어 실기 V5.86 위에 설치되지 않았다(`INSTALL_FAILED_UPDATE_INCOMPATIBLE`). 삭제 후 재설치로 V5.87 적용 → **앱 데이터(API 키·카메라 설정) 초기화**.
- 재설치 후 `cameraSource`는 `glasses=false`(기본 카메라)로 돌아간다. 사진 분석 시험 전에 기기 탭에서 **안경 카메라**로 바꿔야 BLE 촬영 경로를 탄다.
- 앱 재시작만으로는 안경 SDK 자동 연결이 되지 않아, **안경 검색**을 한 번 눌러 `SDK 준비 완료 · ready=true`를 만든 뒤 시험해야 한다.
- 이번 시험에서는 Wi-Fi Direct 스트리밍이 살아 있었다(`안경 영상 수신 중`). 다만 `captureAndAnalyze`가 프레임을 못 잡아 `currentFrame()`이 null → BLE 썸네일 경로로 폴백됐다.

## V5.82 Live USB 실기 재시험 · 2026-12-22 20:41~20:54 KST

[실측 상세와 미확인 항목](MaMa-AI-regression.md#usb-실기-재시험) · 빌드 변경 없음. SM-G977N에서 Live만 실행해 자동 첫 질문 3건을 시험했다. BLE와 Wi-Fi 영상에서 발 그림이 있는 용기와 배경 상자를 확인했다. 물건을 교체하자 새로 찍은 빨간 홍삼원 상자를 맞혔다. 촬영 도구 요청부터 첫 음성까지 각각 31.64초, 11.51초, 33.28초였다. Wi-Fi 영상은 미리 연결한 상태였다.

위치·날씨·장소 검색은 설치 앱의 실제 도구 호출로 확인했다. 일반 사진, 영상, 영상 종료 후 재촬영도 성공했다. 파일 전송은 IP 수신 시간 초과가 재현됐다. 실제 발화 인식과 로컬·Live 중복 발화는 미확인이다. 아래의 설치 직후 미검증 목록은 이 시험 이전 기록이다.

## Android V5.82 (222) · Live 단일 설치와 권한, 파일 전송 및 회귀 검증 · 2026-12-22

**현재 실기 기준은 `app.glasses.voice.fieldtest` V5.82 Live 한 개다.** [실기 기록과 스누핑 재분석](MaMa-AI-audit-2026-12-22.md) · [기능 의존성과 다음 작업 확인표](MaMa-AI-regression.md)

- V5.21 일반 앱을 제거했다. V5.78 Live와 이 PC의 서명이 달라 덮어쓰기가 거부됐다. 사용자 요청으로 V5.78을 삭제한 뒤 V5.81을 새로 설치하고 V5.82로 데이터 유지 업데이트했다. 이전 앱 전용 설정·대화는 복원하지 않았다.
- V5.80~81에서 파일 전송 프레임의 길이·체크섬을 고치고 기존 PhotoPackets 생성기를 공유했다. 재시작·종료 시 예약 송신을 취소한다. 영상, SDK 촬영·썸네일 동결 경로는 유지했다. Main은 최상단 재실행 시 기존 화면을 사용한다. 위치는 Fused·네트워크·GPS를 조회하며 지역 지정 날씨는 Live와 로컬에서 지오코딩한다.
- V5.82의 USB 업데이트는 `glasses-android\build-pc.cmd update` 또는 PC 업데이트 기능으로 Live에 `install -r -g`를 적용한다. 직접 APK 설치 시 최초 권한 안내와 기기 탭에서 전화 받기까지 요청한다. 접근성은 별도 설정이다.
- **이전 회차 해석 정정** — BC 헤더 4~5바이트는 페이로드 CRC-16/MODBUS다. 0x40은 해당 덤프의 ACL 연결 핸들이다. 명령의 ATT 쓰기 0x8E, 알림 0x90을 확인했다. 64비트 시각과 촬영 ACK 기준 성공 4 → 거부 5 → 성공 1이다. BC 45는 주로 약 5초 간격이며 파일 전송 시작 명령이라는 근거는 아직 부족하다. 아래 V5.79의 순번·핸드셰이크·전송모드 추정은 이 기록으로 정정한다.
- 일반·Live 빌드 성공, 두 APK v2 서명 확인. 설치본 SHA-256이 `빌드 파일/V5.82/MaMa-AI-Live.apk`와 일치했다. SM-G977N Android 12에서 실행 권한 9개 허용, 앱 시작 및 CDP 9223 대시보드 하나를 확인했다. Node 단위 73/73, 전체 러너 16개 파일 실패 0, Java 11/11, Python 74개 통과와 Windows DPAPI 1개 건너뜀. 실기 조작 스크립트 3개는 자동 시험에서 건너뛴다.

### 아직 확인 못 한 것

새 설치 후 실제 호출어·이어폰 전환·사진 질문·영상 중 질의·지역 날씨·지도 조작을 다시 시험하지 않았다. V5.78의 사진·영상 실측은 과거 기준치다. 중복 패킷 원인, 원본 다운로드, 물리 버튼·LED 대응, 지도 접근성 활성화는 미완료다.

## Android V5.79 (219) · Wi-Fi 원본 사진 경로 복구 — 전송모드를 공식 앱처럼 프레임으로 반복 전송 · 2026-12-22

### 왜 흐린 사진이 왔나

- `HeyCyanSdk` 촬영 경로(BLE `0xFD` 썸네일)는 **항상 384×288** 이다. 기록된 모든 수신이 384×288(11,114 ~ 32,464 bytes)이라 AI 가 “흐리다”고 판단할 크기다. 화질 명령(`02 01 06 02 02`)을 바꿔도 썸네일 해상도는 그대로다.
- **원본**은 Wi-Fi 경로에만 있다: BLE 전송모드 → notify `0x08` IP → `http://<IP>/files/media.config` → `http://<IP>/files/<이름>` (`GlassesLink`).

### 이번 실기에서 막힌 지점 (16:02 시험)

| 단계 | 결과 |
|---|---|
| BLE 파일 연결 | ✅ `안경 연결됨 · HeyCyan 계열` |
| 전송모드 | ❌ `전송모드 요청 · 안경 Wi-Fi 주소 대기` → 15초 뒤 `안경 Wi-Fi 주소를 받지 못했습니다` |
| Wi-Fi Direct | ❌ `curState=P2pDisabledState`, `groupFormed: false` |
| IP 알림 | ❌ `kind=0x08` 0건 |

### 원인 (덤프로 확인)

공식 앱은 전송모드를 **프레임으로 약 1초마다 반복** 전송하고, 그 직후 안경이 IP 를 준다.

```
S  bc 45 02 00 <seq> 04 01            ← 전송모드 (seq 증가) · 11263 / 11273 / 29683 …
R  bc 73 05 00 ad a9 08 c0 a8 31 21   ← IP 알림 (kind 0x08, 192.168.49.33) · 11274
```

- 우리 코드는 `transfer.command` 의 `[2,1,4]` **3바이트를 한 번만** 보내고 끝났다(프레임 없음, 재전송 없음).
- 게다가 공식 앱은 **피어 검색을 먼저 시작**한 뒤 명령을 보내는데, 우리 `transferMode()` 에는 검색 시작이 없었다 → `P2pDisabledState` 인 채로 명령만 나갔다.

### 수정 (`GlassesLink.java`, `devices/protocols.json`)

- `transfer.wire` (`magic 188` / `cmd 69` / `payload [4,1]` / `retryMs 2000`) 를 프로토콜 JSON 에 추가 — 바이트를 소스에 하드코딩하지 않는다.
- `transferFrame(transfer, seq)` 로 `bc 45 02 00 <seq> 04 01` 프레임 생성, `sendTransfer()` 가 IP 가 올 때까지 최대 8회(2초 간격) 반복.
- `startPeerDiscovery()` / `stopPeerDiscovery()` 추가 — 전송모드 요청 시 Wi-Fi Direct 피어 검색을 함께 시작하고, IP 수신·종료 시 멈춘다.
- IP 를 받으면 `transferEnd` 콜백과 검색을 정리한다.
- **V5.39 동결 상수·로그 문구는 손대지 않았다**(촬영 상수·SDK 연결 3줄 그대로).

### 빌드

- `build-pc.cmd both` → **BUILD SUCCESSFUL**, v2 서명 검증 통과, `빌드 파일/V5.79/MaMa-AI.apk` · `MaMa-AI-Live.apk` (versionCode 219).
- ⚠️ **실기 설치·재시험은 아직이다** — 빌드 직후 USB 연결이 끊겨 `adb devices` 가 비었다. 폰을 다시 연결한 뒤 아래 순서로 확인한다.

### 확인 순서

1. `adb install -r glasses-android\app\build\outputs\apk\fieldTest\app-fieldTest.apk`
2. `adb forward tcp:9222 localabstract:webview_devtools_remote_<pid>`
3. `node snoop\wifi-media-test.cjs` — 연결 → 전송모드 → IP → 목록 → 최신 사진 저장까지 한 번에 기록한다.
4. 성공 판정: `안경 Wi-Fi 주소 · 192.168.49.x` → `안경 미디어 N개` → `안경 파일 저장 · Pictures/MaMa-AI/<이름>` → 갤러리 파일 크기가 **384×288 썸네일보다 큰지** 확인.

## ★★ 안경 제어 명령 확정 — 삼성 `*#9900#` 덤프 분석 · 2026-12-22

### 어떻게 뽑았나 (재현 절차)

1. 폰 전화 앱에서 `*#9900#` → **Debug Level = MID** → 안경 동작 → **Run dumpstate** → **Copy to sdcard**.
2. `/sdcard/log/bluetooth/btsnoop_hci_*.cfa` 를 `adb pull` 로 받는다(표준 btsnoop 파일, datalink 1002 = HCI H4).
3. `node snoop\apk\snoop\parse-cfa.cjs <파일.cfa> --handle 0x40` — ATT 프레임 추출.
4. `node snoop\apk\snoop\cmd-summary.cjs <파일.cfa>` — `bc XX` 명령별 집계와 드문 명령(버튼·설정 후보) 시간순 출력.

> 이번 분석 원본: `snoop/dumps/bluetooth-20261222/btsnoop_hci_202612221510_old.cfa` (7.3MB · 레코드 49,384 · ATT 3,174). 상세는 `snoop/dumps/bluetooth-20261222/분석결과.md`.

### 확정된 프레임 구조

```
bc | cmd(1) | len(2, LE) | seq(2, LE) | payload(len)
```

- 매직은 **`bc` 하나**다. `ab 55` / `ac 55` 는 이 덤프에 **0건**이었다.
- 안경 제어 ATT 핸들은 **`0x40`**(`devices/protocols.json` 의 `info.frame`), `0x41` 은 GATT 서비스 탐색이다.
- payload 시작 오프셋 6은 기존 `reply.header: 6` 과 일치한다.

### 공식 앱이 실제로 보낸 명령 (전수 집계)

| cmd | payload | 뜻 |
|---|---|---|
| `bc 41` | `02 01 01` | 사진 촬영 — **우리 `HeyCyanSdk.capture()` 와 동일** |
| `bc 41` | `02 01 14 01` | 라이브 시작 (`livePreview.start`) |
| `bc 41` | `02 01 15 01` | 라이브 중지 (`livePreview.stop`) |
| `bc 41` | `02 01 06 02 02` | 화질/프리뷰 설정 |
| `bc 48` | `02 01` · `02 02` · `02 03` | **설정값 읽기/쓰기 (LED·볼륨·버튼 후보)** |
| `bc 45` | `04 01` | 제어 반복 |
| `bc 40` | `26 12 22 15 10 28 …` | 시각 동기(BCD YY MM DD HH MM SS) |
| `bc 73` | `26 00` · `02 00 18 01 00` … | 안경 → 폰 알림 |
| `bc fd` | 페이지 요청 / JPEG | 사진 파일 전송 |

### 촬영 1회의 실제 타임라인 (덤프 그대로)

```
+0.00s  S  bc 41 03 00 10 50 02 01 01        앱: 촬영 명령
+0.20s  R  bc 41 05 00 8d fe 02 01 01 00 06  안경: 접수
+2.32s  R  bc 73 05 00 dc 57 02 00 18 01 00  안경: 촬영 준비 알림(kind 0x02)
+2.56s  S  bc fd 03 00 20 00 01 00 00        앱: 0번 페이지 요청
+2.60s  R  bc fd fa 03 … ff d8 ff e0 00 10   JPEG 시작(JFIF)
```

- 촬영 명령 후 알림까지 **약 2.3초** → `PHOTO_TIMEOUT_MS 10000` 은 충분하다.
- 사진 첫 페이지 6바이트 뒤가 `FF D8 FF E0`(JPEG)다.

### 아직 확정 못 한 것

- **안경 버튼 단독 이벤트**: 덤프의 `bc 73 kind=0x02` 5건은 모두 앱이 `02 01 01` 을 보낸 2.2~2.3초 뒤에 왔다. 앱 명령 없이 오는 버튼 알림은 이번 덤프에서 구분하지 못했다.
- **LED 끄기·볼륨·버튼 재할당·셔터음 제거**의 정확한 바이트: `bc 48` payload `02 01/02 02/02 03` 후보만 확인(값의 뜻은 미확정, `info.settings.status: "unknown"`). 5개 세션 모두 값이 동일해 **읽기 전용 폴링**으로 보인다(값을 바꿔 쓰는 장면이 덤프에 없었다).
- 다음 확인: ① 앱을 `am force-stop` 한 상태에서 버튼만 눌러 같은 덤프를 뜨면 앱 명령 없는 버튼 이벤트가 보인다 ② 공식 앱에서 LED/볼륨을 하나 바꿀 때 `bc 48` payload 변화를 비교한다.

### ★ 촬영이 거부되는 진짜 조건을 찾았다 (촬영 10건 전수 추적)

덤프의 촬영 명령 `02 01 01` **10건 중 5건만 성공**했다. 성공과 실패가 **안경 응답 바이트로 정확히 갈린다**.

| 결과 | 안경 응답(payload) | 알림 kind 0x02 | JPEG |
|---|---|---|---|
| ✅ 성공 5건 | `02 01 06 ff ff` | +2.19~2.32초 | 73~88페이지 |
| ❌ 실패 5건 | **`03`** (1바이트) | 없음 | 없음 |

**원인: 안경 연결 핸드셰이크(`bc 72 / 71 / 43 / 42 / 51`)가 끝나기 전에는 촬영을 거부한다.**

```
+273.35s  실패  응답 03            ← 핸드셰이크 이전
+278.35s  실패  응답 03
+300.23s  실패  응답 03
+305.24s  실패  응답 03
+686.12s  실패  응답 03
+697.87s ~ +698.79s   bc 72 → 71 → 43 → 42 → 51  (핸드셰이크 1초)
+726.75s  성공  응답 02 01 06 ff ff  → +2.32s 알림 → JPEG 73페이지
+799.37s  성공  (이후 4건 모두 성공)
```

- 실패 5건은 전부 핸드셰이크 **이전**(+273~+686초), 성공 5건은 전부 **이후**(+726~+3030초)다. 예외 없음.
- 실패 시 앱은 `02 01 06 02 02`(비전 모드)를 촬영 직전에 보냈고, 안경은 촬영 명령에 **`03`** 만 돌려줬다. `bc 73` 알림도 JPEG 페이지도 하나도 오지 않았다.
- 우리 `HeyCyanSdk.capture()` 는 `vision` → 250ms → `shutter` 순서로 보내는데, 덤프의 성공 사례도 정확히 같은 순서(`02 01 06 02 02` → 250ms → `02 01 01`)다. 즉 **명령 순서는 맞고, 핸드셰이크 완료 시점이 관건**이다.
- 우리 코드의 `if (rsp.getDataType() == 0 && rsp.getErrorCode() == 1) failPhoto("안경이 촬영을 거부했습니다")` 는 이 `err=1` 경우다. README V5.78 절의 "스트리밍과 음성을 끈 뒤 별도 셔터 시험에서도 `err=1` 과 촬영 거부가 기록됐다" 가 **바로 이 상태**로 보인다.
- ⚠️ **미확정**: 핸드셰이크를 누가 시작하는지(공식 앱이 연결 직후 스스로 보내는지, 안경이 요구하는지)는 이 덤프만으로 알 수 없다. `bc 72` 는 268바이트 페어링/키 교환(`02 02 08 01 …`)이고 `bc 71` 은 ASCII 타임스탬프(`179764089772723228`)다. 우리 SDK(`com.oudmon` HeyCyan SDK)가 이 핸드셰이크를 하는지는 **아직 확인하지 못했다**.
- 재현/검증 스크립트: `snoop/apk/snoop/analyze-button2.cjs`(시간정렬·버튼 후보), `analyze-shot-pairs.cjs`(촬영 10건 전수 추적), `analyze-shot-fail.cjs`(성공·실패 조건), `analyze-fail-context.cjs`(실패 순간 원문 문맥).

### 함께 갱신한 파일

- `devices/protocols.json` — `info.frame`(프레임 구조·ATT 핸들), `info.settings`(bc 48 후보), `info.photoTimeline`(촬영 타임라인 + **`ackOk`/`ackFail`/`needsHandshake`/`failEvidence`** 추가). 기존 `snapshot`·`photo` 값은 그대로 두었다.
- `snoop/apk/snoop/cmd-summary.cjs` — `bc XX` 명령 집계 도구 신규.
- `snoop/apk/snoop/analyze-button2.cjs` · `analyze-shot-pairs.cjs` · `analyze-shot-fail.cjs` · `analyze-fail-context.cjs` — 이번 분석 스크립트 4개 신규.
- 검증: `tests/test_profiles.py` **8건 통과**, `devices/protocols.json` 파싱 정상.

### 빌드 상태 (2026-12-22 15시 기준)

- **최신 빌드는 V5.78 (`versionCode` 218)** — 오늘 14:38 산출. `빌드 파일/V5.78/MaMa-AI.apk`(240,092,312 bytes) · `MaMa-AI-Live.apk`(240,092,340 bytes) 존재.
- 실기(SM-G977N) `app.glasses.voice.fieldtest` **versionName 5.78 / versionCode 218**, 설치 시각 14:39:08. 기본 앱 `app.glasses.voice` 는 V5.21(161) 그대로.
- **이번 덤프 분석(15:14) 이후에는 빌드하지 않았다.** 이번 작업은 조사·문서·프로토콜 JSON만 고쳤고 앱 소스(`*.java`)는 손대지 않았다(APK 14:38 이후 수정된 java 파일 0개).


## Android V5.78 (218) · 마이크와 스피커 자동 전환 · 2026-12-22

### 기기 탭과 오디오 선택

- 기본 설정은 **무선이어폰 → 안경 → 휴대폰**이다. 기기 탭에서 음성을 종료하고 ‘마이크와 스피커 자동 전환’을 끄면 기존 수동 입출력, 예비 장치와 음악 설정을 다시 쓴다. 자동 모드에서는 음악 재생 중에도 같은 통화 경로를 유지하므로 음악 음질이 달라질 수 있다.
- `AudioPairs`와 `AudioRecovery`가 Android 통화용 출력과 입력을 한 쌍으로 고른다. 카메라 설정에 저장한 주소와 이름으로 안경을 구분한다. 그 외 통화용 SCO·BLE 헤드셋은 이어폰 후보로 보며 차량 오디오로 식별되는 장치는 제외한다. 안경이 등록되지 않았거나 통화용 이름·주소가 모두 다르면 일반 헤드셋으로 분류될 수 있다. 통화 입력이 없는 미디어 전용 출력은 자동 선택하지 않는다.
- 자동 모드에서는 저장된 개별 마이크 선택과 전체 페어링 장치 재연결 요청을 적용하지 않는다. 운영체제가 통화용으로 제공한 장치만 사용한다. 잔량 15% 이하로 보고된 무선 장치와 최근 연결에 실패한 경로는 일시 제외한다. 새 후보가 1.2초 이상 유지되는지 확인해 복귀한다. 안경의 BLE, 카메라, Wi-Fi Direct와 미디어 페어링은 그대로 둔다.
- `Listen`에서 녹음 중 실제 입력과 통화 출력을 확인한다. 시스템에서 마이크가 무음 처리되면 상태를 표시한다. `Realtime`은 Live 세션 안에서 재생을 잠시 멈추고 출력과 입력을 재선택한다. 전환 중 음성은 일부 누락될 수 있다. 녹음 충돌을 피하려면 기본 앱과 시험판의 음성 서비스를 동시에 실행하지 않는다.
- 작업 브랜치는 `5.40`이다. 작업 전 변경분과 미추적 파일은 프로젝트 밖 `../MaMa-audio-pre-ovspTG/`에 보관했다. 이번 작업에서 수정한 기존 파일은 해당 폴더의 `src/`와 비교할 수 있다. 새 파일은 `AudioPairs.java`와 `tests/AudioPairsTest.java`다. 기존 코드와 사용자 변경분을 함께 되돌리는 전체 초기화는 피한다.

### 실기 확인

- SM-G977N의 기본 앱 V5.21을 보존하고 `app.glasses.voice.fieldtest`만 V5.77에서 V5.78로 업데이트했다. 두 APK의 v2 서명을 확인했다. 기존 안경 출력 652와 폰 마이크 11 조합이 자동 모드에서 안경 출력 652와 안경 마이크 653으로 바뀌었다. 호출 대기와 Gemini Live에서 Android 입력은 Bluetooth SCO였다.
- 안경의 ‘전화’만 껐다 켜서 통화 경로 전환을 시험했다. 호출 대기에서 14시 41분 29.122초 경로 불일치 후 32.520초에 휴대폰 내장 마이크로 녹음을 재개했다. 다시 안경을 선택한 뒤 45.916초에 블루투스 녹음을 재개했다.
- Gemini Live 답변 도중 같은 시험을 진행했다. 경로 변경 감지에서 장치 대체까지 휴대폰으로 1.304초, 안경으로 1.958초가 걸렸다. 서버 재연결 없이 한 세션에서 답변 재생과 마이크 전송이 이어졌다. 최종 실제 출력 991, 입력 992와 화면이 일치했다. 안경 ‘전화’와 ‘오디오’ 설정은 원래대로 복구했다.
- `AudioPairsTest`, `AudioChoiceTest`, `MusicGateTest` 통과. Node 루트 단위 시험 65건 통과. Python 브리지 56건, 모듈 17건 통과, Windows DPAPI 1건 건너뜀.
- WSL에서 `node --test`를 실행했을 때 9222 포트의 WebView에 연결하지 못한 촬영 스크립트 두 개가 실패했다. Windows에서 시험판 WebView로 임시 연결 후 `node --test --test-concurrency=1`로 다시 실행해 74/74 통과했다. 기존 포트 연결은 복원했다.

### 아직 확인 못 한 것과 실기 실패

- **촬영 스크립트 통과만으로 사진 저장을 판정하지 않는다.** 첫 스크립트가 촬영을 요청하고 끝난 직후 다음 스크립트가 스트리밍을 열어 촬영이 겹쳤다. 두 번째 요청은 사진 수신 시간 초과였다. 스트리밍과 음성을 끈 뒤 별도 셔터 시험에서도 `err=1`과 촬영 거부가 기록됐다. SDK 내부 `GlassModelControlResponse.acceptData`의 배열 범위 경고도 관찰했다. SDK 준비 완료만으로 촬영 성공을 보장하지 않는다. 이번 시험에서 사진 저장과 RTSP 첫 프레임은 확인되지 않았다. 같은 조건의 직전 버전 대조가 없어 새 회귀 여부는 미확정이다.
- 무선이어폰이 연결되지 않아 세 장치 동시 사용과 이어폰 우선 복귀는 Java 모의 시험으로만 확인했다. Android가 이어폰을 통화 장치로 제공하지 않으면 우선순위가 적용되지 않는다. 배터리 절감량, 실제 사용자 발화로 호출 및 답변 중 끼어들기, GPT Realtime 실기, 장시간 잠금 시험은 미확인이다. 안경 SDK, 촬영 및 스트리밍 소스는 백업과 일치한다. 음성 서비스와 스트리밍은 시험 후 중지했다.

## ★★ 안경 BLE 스니핑 도구 사용법 (`snoop/`) · 2026-12-22

버튼 재할당·LED 끄기·셔터음 제거 같은 하드웨어 커스터마이징 명령을 찾을 때 쓴다. 폰의 HCI snoop log 설정은 이미 `full` 로 켜져 있다.

### 1-1. 화면 안내형 캡처 (`snoop/capture.cjs`) — 버튼을 몰라도 됨

```powershell
node snoop\capture.cjs shutter "안경으로 사진을 한 장 찍어 주세요" --sec 60
```
- 실행하면 **PC 화면에 안내 팝업**이 뜨고, 그 사이 새로 생긴 **안경 제어 프레임(0xfd/0xfc 핸들)** 을 1초마다 감시해 자동 저장한다.
- 주기 폴링(`0xfdc0`·`0xfdf1`·`0xfd59`)은 제외하고, 처음 잡은 뒤 4초간 더 모은다.
- 결과: `snoop/captures/<이름>-<시각>.txt` (새 프레임 + 전체 ACL) 과 `.bin`(원본 로그).
- 확인용: `node snoop\find-shutter.cjs snoop/captures/<이름>.bin` → `22 30`·`02 01 01` 같은 명령 후보를 세어 보여준다.

**이번 시험 결과(2026-12-22)**: 촬영을 실행하니 `0xfc57 03 0b 00 ff` 가 새로 잡혔다. 다만 촬영 명령 자체(`02 01 01`)는 SDK가 짧은 순간에 보내고 스냅샷 버퍼 밖으로 밀려 **아직 미확정**이다. 다음에는 안내 팝업이 뜼을 때 **안경의 물리 버튼**을 직접 누르거나 기본 앱에서 설정을 바꿔 보면 더 잘 잡힌다.

### 1. 한 줄 사용법

```powershell
node snoop\sniff.cjs snap before     # ① 지금 상태 저장
# ② 폰에서 원하는 동작을 한 번 한다 (촬영 / 설정 앱에서 LED·버튼 변경 등)
node snoop\sniff.cjs snap after      # ③ 동작 뒤 상태 저장
node snoop\sniff.cjs diff before after   # ④ 새로 나타난 프레임만 출력
```

`node snoop\sniff.cjs watch` 로 하면 ①~④를 한 번에 한다(저장 후 Enter 대기).

### 2. 내부 동작 (삼성 포맷)

- `adb shell dumpsys bluetooth_manager` 안의 `BTSNOOP_LOG_SUMMARY` = **base64 → zlib(`78 9C`) → 레코드 배열**
- 레코드 = `[len u16][len u16][meta u32][data…]`, data = `[type u8][handle u16][len u8][payload…]`
- `type>>4 == 2` = ACL(ATT), `type & 1` = 방향(1=R, 0=S). 이벤트(`>>4 == 1`)는 무시
- 파일 직접 접근(`/data/misc/bluetooth/logs/`)은 권한이 없어도 `dumpsys` 만으로 꺼낼 수 있다

### 3. 이번에 확인된 SKY A1 프레임 (핸들 `0xfd57` = 제어/명령)

| 바이트 | 의미 |
|---|---|
| `1b 06 00 <seq> 75 00 02 14 00 00 05 01 00 01 00 00 ff ff ff ff 00 00 ff ff 00 01 00 00` | 설정/상태 프레임(반복, seq만 증가) |
| `12 01 00 <seq> 20 00 11 11 01 80 00 …` | 같은 seq의 응답/확인 |
| `02 00 01` / `03 01 01 <seq>` | 짧은 제어·응답 쌍 |
| `0xfdf1: 06 20 01 0b 00 a0 00` | 주기 폴링(약 2분) |
| `0xfdc0: 06 01 3c 02 0c 32 28` | 주기 상태 조회 |

- **`AB 55` / `AC 55` 는 0건** — 삼성 스누프는 ATT 레벨이라 SDK 명령은 위 `0xfd57` 페이로드로 보인다.
- 촬영(`22 30`)·와이파이(`39 30`)는 각각 1건·4건 보였으나 우연 일치 가능성이 있어 **동작 중 diff 로 재확인 필요**.
- 스냅샷 버퍼는 최근 구간만 유지하므로, 촬영처럼 순식간에 지나가는 명령은 `snap before` 를 **동작 직전에** 찍어야 잡힌다.

### 4. 결과 파일

| 파일 | 내용 |
|---|---|
| `snoop/result-2026-12-22.txt` | 첫 스니핑 보고서(패턴 문맥 + 짧은 ACL 전부) |
| `snoop/btsnoop-decoded-2026-12-22.bin` | 압축 해제 원본(524KB) |
| `snoop/snaps/before.txt` · `after.txt` | 촬영 전/후 스냅샷 |
| `snoop/sniff.cjs` | 위 4단계 도구(계속 사용) |
| `snoop/find-commands.cjs` · `save-contexts.cjs` | 보조 분석 스크립트 |

### 5. 다음에 커스터마이징 명령을 찾는 순서

1. 폰의 기본 안경 앱을 연다
2. `node snoop\sniff.cjs snap before`
3. 앱에서 **LED 끄기 / 버튼 설정 변경 / 볼륨 변경** 중 하나만 한다
4. `node snoop\sniff.cjs snap after` → `diff before after` 로 바뀐 `0xfd57` 페이로드를 찾는다
5. 그 바이트를 `devices/protocols.json` HeyCyan 항목에 추가하고 README에 기록


## ★★ 사진 인식(분석) 작업 방법 · V5.76 확인

### 1. 경로 (건드리면 인식이 깨진다)

| 단계 | 위치 | 확인 |
|---|---|---|
| 촬영·수신 | `HeyCyanSdk.takeSelected()` (BLE `0xFD` 20패킷, JPEG `FF D8 FF`+`FF D9`) | `썸네일 수신 · … 384x288` → `사진 저장 완료` |
| Live 프레임 | `GlassesVideo.image()` → `Realtime.pushGlassesFrame(data, now)` → `LiveFrames.fresh(glasses, now)` (3초 이내만) | `안경 Wi-Fi 프레임 분석 · 수신 후 …ms` |
| Live 분석 | `Realtime.photo()` → `captureAndAnalyze()` → `Cloud.ask(1, visionModel, secret, prompt, jpeg)` | `사진 #N 분석 …ms` |
| 일반 사진 질문 | `PhotoQuestion.ask()` → `Cloud.ask(1, model, key, prompt, base64)` | 대화 화면 답변 |

### 2. 실기 확인 결과 (V5.76, fieldTest)
- 안경 촬영 사진(32,464자 base64, 384×288 JPEG)을 `photoAsk` 경로로 보내면 **정상 설명**: “모니터와 다양한 소품들이 놓여 있는 책상 위 풍경 … 테라(TERRA) 맥주 캔 …”
- 즉 **이미지 자체와 Gemini 비전 분석은 정상**이다.
- 사진 촬영·수신도 `썸네일 수신 · 24140 bytes · 24패킷 · 24/24 · MIME image/jpeg · 384x288` → 저장 완료.

### 3. Live 경로에서 “사진을 인식하지 못한다”가 생기는 지점
1. `analyzedTurn==id` 이면 `photo()`가 **이전 결과를 그대로 돌려준다**(`return analysis`). 그 턴의 촬영이 실패·취소돼 `analysis`가 `{"error":…}`로 남아 있으면, 같은 턴에서 다시 부른 `take_photo`도 **재촬영 없이 같은 오류**를 받는다. → 실패 시 `analyzedTurn`을 초기화하도록 수정.
2. 스트리밍 중에는 `take_photo`가 촬영하지 않고 `streamingNow()&&!Main.glassesSelected(appContext)` 분기로 빠진다. 안경 선택 상태에서는 `currentFrame()`(3초 이내 프레임)을 쓰므로 **스트리밍이 끊겼거나 3초 이상 오래된 프레임이면 `snapshot==null`** → BLE 촬영으로 전환된다.
3. `Realtime.run()`의 첫 질문은 `question`이 있을 때만 `heard/scene.hear`에 들어간다. 음성 전사가 비어 있으면 `scene.waiting()`이 false라 `recoverScene`가 돌지 않는다.
4. `visionModel`은 `Main.java`의 `MODELS`/`visionModel` extra로 들어온다. 값이 비면 `gemini-2.5-flash` 기본값을 쓴다. Cloud가 `연결 오류 N`을 반환하면 `사진 분석 연결 오류 N`으로 실패 처리된다.

### 4. 사진 인식 시험 절차 (USB 디버깅)
```powershell
adb shell am force-stop app.glasses.voice
adb shell am force-stop app.glasses.voice.fieldtest
adb shell monkey -p app.glasses.voice.fieldtest -c android.intent.category.LAUNCHER 1
Start-Sleep -Seconds 22
# WebView CDP 연결 후
node cdp-eval.cjs "(async()=>{const s=await window.Cam.capture(true);window.__shot=s;return 'len='+s.data.length})()"
node cdp-eval.cjs "(MyAI.post(JSON.stringify({action:'photoAsk',prompt:'사진에 보이는 내용을 한국어로 설명하세요.',image:window.__shot.data})),'sent')"
# 15~20초 뒤
node cdp-eval.cjs "document.querySelector('#answer p')?.textContent?.slice(0,200)"
adb logcat -d | Select-String "PhoneSetup|연결 오류|사진 #|LiveTools"
```

## Android V5.76 (216) · RTSP 인터리브 파싱 보강 · 2026-12-22

- `RtspVideo.read()`에서 `$`가 아닌 바이트가 오면 무조건 `response()`로 넘겨 `RTSP/1.0 200`이 아니면 즉시 `IOException`으로 스트림이 죽었다. 이제 `RTSP/`로 시작할 때만 `response()`를 호출하고 나머지 바이트는 건너뛴다.
- 실기: 스트리밍 90초 이상 유지(`MyAI.glassesStreaming()`=true, 종료 로그 없음), 중지 정상, 사진 촬영 24/24 패킷 24,140B 저장 성공.
- 사진 인식: 안경 JPEG을 `photoAsk`로 보내 정상 설명 확인. Live `photo()`의 `analyzedTurn` 실패 시 초기화 추가.

## ★★ 스트리밍 작업 방법 (V5.75 확정 · 건드리면 다른 기능이 깨지므로 순서 준수)

스트리밍은 **Wi-Fi Direct(P2P) → 안경이 BLE `0x08` 로 영상 IP 통보 → RTSP(`:8554/ch0`) 수신 → MediaCodec 디코딩** 순서다. 아래 값을 바꾸면 촬영·호출어·Live 오디오가 같이 깨질 수 있으므로 한 번에 하나씩만 바꾸고 실기 로그로 확인한다.

### 1. 절대 건드리지 말 것 (V5.75에서 스트리밍이 성공한 조합)

| 위치 | 고정 값 | 이유 |
|---|---|---|
| `devices/protocols.json` HeyCyan `livePreview` | `start:[2,1,20,1]`, `stop:[2,1,21,1]`, `port:8554`, `path:"/ch0"` 만 둔다 | V5.69에서 넣은 `ipRequest:[2,3]`·`ipPollMs`·`groupOwnerIntent` 가 들어가면 안경이 `err=1`을 돌려주고 IP 알림이 끊겨 `영상 주소 대기`에서 멈춘다 |
| `GlassesVideo.java` | `config.groupOwnerIntent = 15;` 고정 | 프로필 값(`-1`)으로 바꾸면 폰이 클라이언트로 붙어 IP 통보를 못 받는다 |
| `GlassesVideo.java` | `ipPoll` 러너 없음 (추가 금지) | `02 03` 재조회가 `0x08` 알림과 경합한다 |
| `GlassesVideo.java` | `sdk.startVideo(...)` → `heartbeat` 5초만 예약 | 여기에 다른 예약 작업을 끼워 넣지 않는다 |
| `GlassesVideo.java` | 프레임 전달은 `Realtime.pushGlassesFrame(data, now)` | `pushFrame` 으로 되돌리면 3초 필터가 깨진다 |
| `HeyCyanSdk.java` | `startVideo` / `stopVideo` / `videoHeartbeat` / `notifyFrame` 경로 유지 | 촬영(`0xFD` 썸네일)과 BLE 알림 리스너를 공유한다 |

### 2. 스트리밍 시작 순서 (실제 동작 흐름)

1. `GlassesLink.stream(activity, true)` → `GlassesVideo.report(..., "안경 SDK 준비 확인 중")` → `checkVideo()` 가 250ms 간격으로 `HeyCyanSdk.readyNow()` 확인(제한 25초).
2. 준비되면 `startVideo()` → `GlassesVideo.begin(activity, sdk, live, frame, start, stop)`.
3. `GlassesVideo.open()` → Wi-Fi Direct 채널 초기화 → `discoverPeers()` → `sdk.startVideo(this, start)` 로 `[2,1,20,1]` 전송 → `heartbeat` 5초 예약 → 45초 타임아웃 감시.
4. 피어(`SKY AI Glasses A1_...`) 발견 → `connect()` (`groupOwnerIntent=15`) → 그룹 형성 확인 → `poll()` 1초 간격.
5. BLE 알림 `kind=0x08` 수신 → `GlassesFrames.ipFromNotify()` 가 IP 추출 → `안경 영상 주소 수신`.
6. `play()` → `RtspVideo` 로 `rtsp://<ip>:8554/ch0` 접속 → `영상 디코더 시작 · 1600x1200 · SPS 28B PPS 5B` → `안경 영상 첫 프레임 1600×1200` → `안경 영상 수신 중`.

### 3. 실기 시험 절차 (USB 디버깅)

```powershell
# 0) 두 앱이 동시에 살아 있으면 BLE·통화 오디오를 서로 뺏는다 · 반드시 먼저 정리
adb shell am force-stop app.glasses.voice
adb shell am force-stop app.glasses.voice.fieldtest

# 1) 최신 APK 빌드 (기본 앱은 V5.21 서명과 달라 업데이트 거부됨 → fieldTest 사용)
glasses-android\build-pc.cmd both
adb install -r glasses-android\app\build\outputs\apk\fieldTest\app-fieldTest.apk

# 2) 실행 후 SDK 준비(ready=true)까지 25초 대기
adb logcat -c
adb shell monkey -p app.glasses.voice.fieldtest -c android.intent.category.LAUNCHER 1
Start-Sleep -Seconds 25

# 3) WebView CDP 포트 연결 (pid 확인 후)
adb shell pidof app.glasses.voice.fieldtest
adb forward tcp:9222 localabstract:webview_devtools_remote_<pid>

# 4) 스트리밍 시작 → 45초 뒤 상태 확인
node cdp-eval.cjs "(window.MyAI.glassesStream(true),'on')"
Start-Sleep -Seconds 45
node cdp-eval.cjs "window.MyAI.glassesStreaming()"
adb logcat -d -s MaMaDiag | Select-Object -Last 40

# 5) 중지
node cdp-eval.cjs "(window.MyAI.glassesStream(false),'off')"
```

### 4. 성공 판정 기준 (로그 4줄이 모두 나와야 성공)

- `안경 영상 주소 수신`
- `안경 RTSP 재생 시작`
- `영상 디코더 시작 · 1600x1200 · SPS ..B PPS ..B`
- `안경 영상 첫 프레임 1600×1200`
- 그리고 `MyAI.glassesStreaming()` = `true`

### 5. 실패 지점별 읽는 법

| 로그 | 원인 | 조치 |
|---|---|---|
| `영상 주소 대기` 에서 멈춤 | `ipRequest`/`ipPollMs`/`groupOwnerIntent` 가 프로필에 들어갔거나 `groupOwnerIntent` 를 프로필 값으로 읽음 | 위 1번 표 값으로 되돌린다 |
| `안경 Wi-Fi Direct 기기 미확인` | 피어 이름 매칭 실패 | 로그의 `[이름/주소]` 목록과 안경 이름을 대조 |
| `안경 영상 제어 응답 type=1 err=1` | 안경이 명령을 거부 | 동작에는 영향 없음 · 무시 |
| `사진 대기 취소 후 스트리밍 시작` 이 촬영 중에 찍힘 | 촬영 중 스트리밍 재시작 | 촬영 중에는 스트리밍을 시작하지 않는다 |
| `0xFD 순서 어긋남 · 기대=N 실제=M` 반복 | SDK 자동 체인과 직접 요청(`syncPictureThumbnails`) 중복 | 사진이 20/20 으로 끝나는지 확인 |

### 6. 다른 기능과의 충돌 주의

- **촬영**: `GlassesLink.capture()` 는 스트리밍 중이면 `GlassesVideo.stop()` → 1.2초 뒤 촬영 → `resumeVideo()` 로 되살린다. 사진이 끝나기 전에 `stream(true)` 가 들어오면 `startVideo()` 가 `pending` 사진을 취소한다.
- **호출어/Live**: 안경 통화 오디오(HFP)를 쓰므로 두 앱이 동시에 실행되면 `음성 입력 경로 실패 · 블루투스 입력 확인 실패 또는 연결 끊김` 이 반복되고 Live 진입 전에 폰으로 폴백한다. 시험 전 `force-stop` 필수.
- **버전 표기**: 빌드가 `version-code.txt` 를 자동 증가시킨다. 커밋 전 실제 값과 README 표기를 맞춘다.

## Android V5.75 (215) · V5.21 스트리밍 동작 복원 · 2026-12-22

### 실기 결과 · SM-G977N / SKY AI Glasses A1

- V5.21(`versionCode` 161, 현재 기본 앱 설치본)에서 되던 스트리밍이 최신 버전에서 `영상 주소 대기`에서 멈추던 문제를 확인하기 위해, 스트리밍 경로를 V5.21과 같은 형태로 되돌렸다.
- 변경: `devices/protocols.json` HeyCyan `livePreview`에서 `ipRequest`·`ipPollMs`·`groupOwnerIntent`를 제거(V5.21과 동일), `GlassesVideo.java`의 `ipPoll` 재조회 제거, `groupOwnerIntent`를 `15` 고정으로 복원.
- fieldTest 앱(`app.glasses.voice.fieldtest`) V5.75 설치 후 실기 시험 성공. `안경 영상 연결 중 · 첫 화면 대기` → `안경 RTSP 재생 시작` → `영상 디코더 시작 · 1600x1200 · SPS 28B PPS 5B` → `안경 영상 첫 프레임 1600×1200` → `안경 영상 수신 중`, `MyAI.glassesStreaming()` = `true`. 중지 후 `false`.
- 결론: 스트리밍 장애는 Wi-Fi Direct/RTSP 자체가 아니라 V5.69에서 추가한 `ipRequest(02 03)` 폴링과 `groupOwnerIntent` 프로필 값 변경이 원인이었다.
- 빌드: V5.75 APK v2 서명 검증, fieldTest 설치 Success. `node --test` 74/74 통과, `python bt_bridge_test.py` 56/56 통과.
- 참고: 기본 앱(`app.glasses.voice`, V5.21)은 현재 PC 디버그 인증서와 서명이 달라 `adb install -r` 업데이트가 거부된다(`INSTALL_FAILED_UPDATE_INCOMPATIBLE`). 실기 시험은 fieldTest 앱으로 수행했다.

## Android V5.72 (212) · 통화 장치 자동 전환과 재연결 · 2026-12-22

### SM-G977N 실기 비교

- 기존 `app.glasses.voice` V5.69(209)는 설치 APK와 빌드 폴더 APK의 SHA-256이 일치했다. 호출 대기 중 안경 오디오를 끊으면 폰으로 전환됐지만 다시 연결한 뒤 화면은 안경, 실제 녹음은 폰 마이크로 남았다.
- V5.70(210)부터 현재 PC의 디버그 인증서가 기존 설치본과 달라 업데이트가 거부됐다. 기존 앱과 데이터는 보존했다. 같은 코드의 별도 시험 앱 `app.glasses.voice.fieldtest`(MaMa-AI Live)를 V5.71(211)로 설치하고 V5.72(212)로 업데이트했다. 기본 앱을 업데이트하려면 V5.69와 동일한 서명 키가 필요하다.
- V5.71에서 안경 → 폰 → 안경 전환 2회 확인. 실제 경로가 복구돼도 화면의 선택값이 폰으로 남는 경우를 확인해 V5.72에서 녹음 중 확인된 입출력 번호를 화면에도 반영했다.
- V5.72 시험 앱 설치본과 빌드 APK SHA-256 일치. 로컬 호출 대기에서 안경 출력/입력 520/521 → 폰 3/11 → 재연결된 안경 550/551로 변경됐다. Android 오디오 정책과 앱의 실제 입력·출력 및 표시값이 일치했다. 경로 불일치 10시 28분 31.387초 → 폰 녹음 재개 34.420초. 안경 재선택 10시 29분 21.372초 → 안경 녹음 재개 23.143초. 전체 왕복에는 약 52초가 걸렸으며 블루투스 재연결 대기와 앱 전환 시간을 구분한다. 시험 종료 후 마이크를 중지했다.

### 변경 및 자동 시험

- 로컬 호출 대기와 Live에서 AudioRecovery를 공유한다. 기종명 대신 통화용 Bluetooth SCO·BLE 헤드셋을 대상으로 우선 장치와 예비 장치를 다시 찾고, 다른 통화용 무선 장치 또는 폰으로 전환한다. 사용자가 지정한 폰 출력과 마이크를 고려한다. 기존 잔량 기준(15% 이하)이 보고된 장치와 방금 실패한 경로는 일시적으로 제외한다. 안경 촬영·영상 경로는 변경하지 않았다.
- debug·fieldTest 빌드 및 APK v2 서명 검증 통과. Java AudioChoiceTest와 MusicGateTest 통과. 루트 Node 64/64, 기존 커밋 동결 시험 별도 4/4. 전체 node --test 71/73으로 9222 디버깅 대상이 필요한 촬영 시험 2건 실패. 음성 시험은 별도 WebView 디버깅 포트를 사용했다. Python 브리지 56/56, 모듈 17건 통과·Windows DPAPI 1건 건너뜀.

### 아직 확인 못 한 것

- 이어폰이 없어 안경·이어폰·폰 3대 동시 실기, 실제 방전과 저전력 통지, 잠금 중 장시간 사용, Live 음성 왕복과 답변 중 전환, 실제 발화 인식과 청취 품질은 미확인이다. 새 포트 번호와 예비 장치 우선순위는 Java 모의 시험으로 확인했다. OS가 통화 경로로 제공하지 않는 장치의 강제 연결은 보장하지 않는다.

## Android V5.69 (209) · HeyCyan 영상 IP 재조회 · 2026-12-22

### 변경과 실기 결과 · SM-G977N / SKY AI Glasses A1

- HeyCyan 참고 앱의 `HEYCYAN_LIVE_PREVIEW.md` 흐름에는 영상 시작 `02 01 14 01` 뒤 IP 요청 `02 03` 재시도 단계가 있다. MaMa-AI에는 시작 명령과 heartbeat만 있고 IP 조회가 없어서 BLE `0x08` 주소 응답을 기다리기만 했다.
- HeyCyan `devices/protocols.json`에 `ipRequest=[02,03]`, 3초 조회 간격을 추가했다. 스트리밍 시작 500ms 뒤 조회하고 IP를 받으면 중지한다. 영상 전용 BLE 알림의 첫 12개 원문 바이트는 기기 로그로 제한해 기록한다.
- V5.69 빌드, APK v2 서명 확인, USB 설치를 완료했다. 35초 스트리밍 전용 실기 시험에서 화면은 계속 `영상 주소 대기`였고 첫 프레임을 받지 못했다. 앞선 V5.69 자동 로그에서도 주소 요청 응답이 `err=1`이었으며 `0x08` 주소 알림은 없었다. 따라서 IP 폴링 누락은 수정했지만, 실기 스트리밍 장애는 해결되지 않았다.
- V5.69에서 스트리밍 뒤 바로 사진을 찍는 자동 시험은 셔터 응답까지 받았지만 `20/20` 사진 패킷이 오지 않아 시간 초과했다. 스트리밍을 멈추고 촬영하는 경합 또는 세션 복귀 영향 가능성이 있어 V5.68 단독 촬영 성공과 구분한다. V5.69 사진 성공으로 기록하지 않는다.
- V5.69 촬영 자동 시험은 사진 경로에서 스트리밍을 의도적으로 종료했다. 그 시험과 별개로 수행한 35초 스트림 전용 시험에서는 첫 프레임이 없었다. 밝기는 실제 이미지의 노출과 선명도에 영향을 줄 수 있으나, 이 실패는 영상 프레임 수신 전 단계라 어둠이 원인은 아니다.
- 현재 다음 확인점은 A1 펌웨어에서 `02 03`이 `err=1`을 반환하는 이유와 이 모델이 공식 앱에서 어떤 프리뷰 시작/주소 경로를 쓰는지다. 참고 구현은 HeyCyan 계열 지원 근거지만, 현재 SKY A1 펌웨어의 동작을 보장하지 않는다. 응답 코드를 무시하거나 RTSP 주소를 임의로 추정해 성공 처리하지 않는다.

### 전체 소프트웨어 시험 결과

- Windows `node --test`: 66/66 통과.
- `python3 bt_bridge_test.py`: 56/56 통과.
- Python 모듈 시험: 18건 중 17건 통과, 1건 skip.
- 실기 사진 수신: V5.68에서 20/20 BLE 패킷, JPEG 19,577바이트·384×288 저장 성공.
- 미통과/미확인: 안경 RTSP 영상 프레임과 영상 질문 Live 전달. 실제 마이크·스피커 음성 대화 및 휴대폰 제3자 앱 제어는 이 시험에서 실발화/동작까지 확인하지 않았다.

## Android V5.68 (208) · Wi-Fi Direct 스트리밍 단계 진단 · 2026-12-22

### 실기 확인 요약 · SM-G977N / SKY AI Glasses A1

| 단계 | 관찰 결과 |
|---|---|
| APK 빌드·서명·설치 | `build-pc.cmd update` 성공, APK v2 서명 검증, V5.68 USB 설치 성공 |
| BLE SDK 준비 | V5.67에서 연결 시작 1회, BLE 연결, `ready=true` 확인 |
| Wi-Fi Direct | V5.67에서 안경 피어 `SKY AI Glasses A1_7817D14A5DC7` 발견, 휴대폰을 클라이언트로 연결, `GroupCreated` 및 WPA 그룹 형성 성공 |
| 영상 주소·첫 프레임 | 연결 후 34초 대기해도 BLE 영상 주소 알림이나 RTSP 첫 프레임이 오지 않아 실패. 밝기 문제로 설명되지 않음 |
| BLE 사진 촬영 | V5.68 설치 후 자동 실기 시험에서 20/20 패킷, JPEG 19,577바이트·384×288 저장 성공 |

V5.68 실기 로그에서 스트리밍 중 처음 받은 알림은 `BC 73 02 00 46 8E 0B 17`, `BC 73 02 00 C7 4A 0B 19`, `BC 73 02 00 87 4B 0B 1A`였다. 현재 파서가 영상 IP 응답으로 보는 `kind=0x08`은 관찰되지 않았다. 기본 앱이 활성화된 조건에서 셔터 촬영은 20/20 BLE 패킷, JPEG 19,577바이트·384×288 저장으로 성공했다. 밝기는 수신된 사진/영상 화질에는 영향을 줄 수 있지만, 영상 주소 알림이 없고 첫 프레임도 없는 현상을 설명하지 못한다. 스트림 캡처를 반복할 때 사진 시험이 스트리밍을 의도적으로 중단하는 동작과 자연 끊김을 구분한다.

현재 확인된 실패 구간은 P2P 그룹 생성 다음의 안경 영상 주소/RTSP 단계다. 다음 수정은 V5.68에서 기록되는 실제 BLE 바이트와 기본 안경 앱이 켜진 상태의 RTSP 포트 응답을 대조한 후 수행한다. 주소/프레임 수신을 확인하기 전에는 Wi-Fi Direct만으로 “영상 연결됨”이라고 표시하지 않는다.

### 검증 상태

- Windows Node에서 전체 `node --test`: 66/66 통과. CDP 테스트도 실행됐지만 페이지 상태 선택자는 `n/a`를 반환했으므로 이 두 harness 결과를 영상 프레임 성공으로 세지 않는다.
- `python3 bt_bridge_test.py`: 56건 통과. Python 모듈 시험 18건 통과, 1건 skip.
- V5.68 진단 APK 빌드·v2 서명 검증·실기 설치를 확인했다. 이후 자동 시험에서 사진 저장은 성공했으나, 스트림은 Wi-Fi Direct 연결 완료 전에 사진 시험이 의도적으로 중지했다. V5.67 별도 관찰에서는 그룹이 생성된 뒤에도 영상 주소/프레임이 오지 않았다.
- 실기에서 아직 성공으로 확인하지 못한 기능: 실시간 RTSP 첫 프레임, Live 음성 왕복, 안경 마이크 오디오, 제3자 앱 제어 각 경로의 end-to-end 동작. 기능별 조건과 실기 로그 없이 전체 기능을 통과로 표기하지 않는다.

## CY03 스마트글래스 분석 영상 대조 · 촬영과 파일 가져오기 경로 분리 · 2026-12-21

`F:\test\마마의추출기\_internal\subtitles\4만원 스마트글래스, 폰이랑 무슨 얘기 하나 엿들어 봤더니 차이나는 글래스 4화.txt`와 `test/` 스크린샷 34장을 MaMa-AI 구현과 대조했다. 영상 자료는 CY03의 패킷 캡처 분석이다. 추가로 `reference/Alternative-HeyCyan-App-and-SDK-main`의 EyeVue 구현을 대조했으며, 거기에도 `0x39` Wi-Fi 가져오기와 `0x44` 완료 명령이 있어 영상의 명령 계열과 일치한다. CY03 실물의 서비스 UUID/모델을 확보하지 못했으므로 영상 속 장치가 현재 실기와 같다고 단정하지 않는다.

### 영상에서 확인한 장치 흐름

- 사진 셔터는 폰→안경 BLE 명령 `22 30`, 촬영 완료 알림은 안경→폰 `22 01`이다. 안경 버튼 촬영도 같은 완료 알림을 낸다. 이 응답은 촬영 완료 알림이지 사진 파일 수신 완료가 아니다.
- 별도 Wi-Fi 가져오기 성공 사례는 Wi-Fi 켜기/가져오기 `39 30` → 안경 응답 `39 01` → Wi-Fi 이름 → 전체 파일 요청 `44 31 01` → 파일 목록 수신 순서다. 실패 사례에는 `39 30`, `39 01`, Wi-Fi 이름까지 있지만 `44` 요청이 없어 목록 수신이 진행되지 않았다.
- 영상에서 음악·통화는 클래식 블루투스, 명령과 음성 조각은 BLE, 이미지/영상 파일은 안경 Wi-Fi로 나뉜다. 웨이크워드 알림 `97 01` 뒤 음성 조각 `46`을 보내고, 폰은 촬영 명령을 처리한 다음 `56 00`으로 음성 전송 종료를 알린다.
- 동영상 시작/정지와 사진 촬영도 각각 다른 명령·완료 알림을 쓰므로 사진 성공을 영상 성공의 증거로 삼지 않는다.

### MaMa-AI 현재 구현과 경계

- `HeyCyanSdk.java`의 카메라 촬영은 SDK BLE 셔터와 BLE 썸네일 수신·JPEG 검증 경로다. V5.64 실기에서는 기본 안경 앱이 안경을 연결한 뒤 11/11 썸네일 패킷, JPEG 11,114바이트(384×288) 저장을 확인했다. 이 결과는 Wi-Fi 미디어 가져오기를 검증한 것이 아니다.
- `GlassesLink.java`는 별도 기능으로 안경 전송모드, 사용자가 지정한 Wi-Fi 네트워크 연결, HTTP 미디어 목록 조회 및 개별 다운로드를 제공한다. 촬영 완료/미전송 파일 증가를 감지해 전체 목록 가져오기를 자동 요청하는 연결은 현재 코드에서 확인되지 않는다. 영상과 맞는 `0x39`/`0x44` 흐름은 참고 구현에 있지만, 현재 `devices/protocols.json`의 EyeVue 항목에는 서비스 UUID만 있고 실행에 필요한 명령·특성·Wi-Fi 프로필이 없다. 따라서 해당 안경에서 자동 가져오기를 실행할 앱 경로도 아직 없다.
- `GlassesVideo.java`의 Wi-Fi Direct/RTSP 스트리밍은 위 HTTP 파일 가져오기와 별도다. SDK BLE 준비 완료, 사진 썸네일 성공, HTTP 미디어 연결, RTSP 첫 프레임은 각각 독립된 상태로 기록해야 한다.
- 영상의 웨이크워드/음성 조각 흐름은 MaMa-AI에서 동일하게 동작한다고 검증되지 않았다. 클래식 블루투스 이어폰의 마이크/스피커 연결 또는 폰의 호출어 인식 성공만으로 안경 자체 음성 데이터 경로를 입증할 수 없다.

### 이번 후속 수정

- SDK `ready=true`는 BLE GATT/알림 준비 완료일 뿐 안경 카메라가 촬영을 받아들였다는 뜻은 아니다. 이미 연결된 상태에서 재연결을 건너뛸 때 `안경 카메라 연결됨`이라고 표시하던 문구를 `안경 BLE 준비 완료 · 촬영 응답 대기`로 바꾸고, SDK 준비 완료 메시지도 셔터 응답을 확인하도록 바꿨다. 촬영 거부 응답은 기존처럼 별도 오류로 표시한다.
- V5.39 상수·로그·스트리밍을 고정하던 README 문구와 문자열 고정 테스트를 제거했다. 호출어 대기 진단 테스트는 `wake-diagnostics.test.cjs`로 유지한다.
- V5.68까지 APK 빌드·v2 서명 검증·USB 실기 설치를 수행했다. Wi-Fi Direct 그룹은 만들어지지만 영상 주소/프레임은 확인되지 않아, 해당 스트리밍 경로는 실패 상태로 기록한다.

### 다음 조사·수정 시 검증 순서

1. 기기 모델/펌웨어 및 기본 앱 연결 상태를 고정하고, BLE SDK 연결 완료와 촬영 응답을 별도로 기록한다.
2. 앱 셔터와 안경 물리 버튼을 각각 시험해 촬영 완료 알림, SDK 썸네일 패킷 수, JPEG 유효성, 저장 결과를 비교한다.
3. Wi-Fi 가져오기는 별도 시험으로 전송모드 응답, SSID/IP, HTTP 목록 응답, 파일별 크기와 저장 결과를 기록한다. 제로바이트/오래된 파일이 목록에 있을 때 새 촬영 파일과 구분하고, 목록 요청이 실제 전송됐는지 확인한다.
4. 영상 스트리밍은 Wi-Fi Direct 연결, RTSP 연결, 첫 프레임을 따로 확인한다. BLE SDK ready 로그만으로 스트리밍 연결을 성공 처리하지 않는다.
5. CY03/EyeVue의 `44` 등 명령은 참고 구현과 장치 실기 로그를 함께 근거로 프로필에 추가하고, 파일 전송 완료 응답 및 실패/부분 전송 정리까지 확인한다. HeyCyan SDK 촬영과 EyeVue 파일 가져오기는 서로 다른 어댑터/프로필 경로로 유지한다.

이번 대조에서는 코드와 APK를 바꾸지 않았다. USB 디버깅 실기 재검증은 이 실행 환경에 `adb`가 없어 수행할 수 없었다. V5.64 촬영 성공은 직전 설치 시험 기록이며 이번 영상 분석의 새 실기 결과로 계산하지 않는다.

## Android V5.64 (204) · 안경 카메라 SDK 중복 재연결 방지 · 2026-12-21

### 증상과 원인

- V5.63 실기 로그에서 안경 전원 복귀 후 `SDK 연결 시작`이 0.2초 안에 여러 번 반복됐다. 첫 연결은 GATT가 붙기 전까지 잠깐 `ready=false`인 정상 진행 상태인데, `Main.resumeGlasses()`가 `startingNow()`여도 GATT 미검출을 이전 세션 장애로 판단해 SDK 세션을 닫고 다시 열었다. 결과적으로 BLE 상태 133 해제가 반복됐고, 카메라 SDK 준비와 Wi-Fi Direct 영상 연결이 불안정했다.
- 수정은 `Main.java`의 stale 세션 판정만 바꿨다. SDK 연결 시도 중(`startingNow()`)에는 GATT가 아직 보이지 않아도 기존 세션을 유지한다. 준비가 끝난 뒤 연결이 끊겼거나 20초 연결 제한을 넘긴 stale 세션은 기존처럼 정리하고 재시도한다.
- `HeyCyanSdk.java`의 연결·촬영·패킷 처리와 `GlassesVideo` Wi-Fi Direct 경로는 회차별 실기 로그에 맞춰 수정할 수 있다. 바꿀 때는 BLE 촬영, Wi-Fi 파일 가져오기, RTSP 스트리밍의 상태와 시험 결과를 각각 기록한다.

### 실기 검증 · SM-G977N

| 확인 | 결과 |
|---|---|
| 빌드·서명 | `build-pc.cmd update` 성공, v2 서명 확인, V5.64 설치 성공 |
| SDK 자동 연결 | `SDK 연결 시작` 1회 → `SDK 블루투스 연결됨` → `SDK 준비 완료 · ready=true`; 수정 전 반복되던 상태 133 재연결 없음 |
| 촬영 첫 시도 | 셔터 `err=1` 거부. 이때 기본 안경 앱에서 안경 연결이 활성화되지 않은 상태였음 |
| 기본 앱 연결 후 재시험 | 안경 사진 11/11 패킷, JPEG 11,114바이트·384×288 수신 및 `Pictures/MaMa-AI` 저장 완료 |

### 안경 카메라가 연결되지 않을 때 확인 순서

1. `SDK 연결 시작`이 여러 번 나오거나 상태 133이 반복되는지 본다. 연결 중에는 자동 재시도 코드가 SDK 세션을 닫지 않아야 한다.
2. `SDK 준비 완료 · ready=true`를 확인한다. 이 로그는 SDK BLE 준비를 뜻하며 사진 촬영 허용까지 보장하지 않는다.
3. 촬영 응답이 `err=1`이면 기본 안경 앱에서 안경 연결을 활성화한 뒤 MaMa-AI로 돌아와 다시 촬영한다. 실기 재시험에서는 기본 앱 연결 후 촬영이 성공했다.
4. 사진은 되지만 영상만 안 되면 Wi-Fi Direct 검색 결과를 별도로 확인한다. 주변 검색 결과에 안경이 없으면 BLE SDK 연결 성공만으로 Wi-Fi 영상 연결까지 성공했다고 판단하지 않는다.

## Android V5.63 (203) · 네이버 지도와 음악 재생 중 휴대폰 마이크 대기 · 2026-12-21

수정 전 복구 지점은 `5.40` 브랜치의 `2d4dfa0`(V5.61)이다. V5.62(202)는 중간 빌드다. 이번 회차는 안경 촬영 SDK, Wi-Fi Direct 연결과 사진 수신 상수를 변경하지 않았다. 최종 APK는 `빌드 파일/V5.63/MaMa-AI.apk`다.

### 음악은 이어폰으로 듣고, 호출은 휴대폰으로 받기

SM-G977N의 기존 V5.59에서 재생 세션이 없는 호출 대기 중에도 `mModeOwnerPid`가 MaMa-AI 프로세스(당시 26702)와 같았고 `mScoAudioState: SCO_STATE_ACTIVE_INTERNAL`이었다. `Listen.java`에서 대화와 호출 대기 모두 `MODE_IN_COMMUNICATION`과 통화 장치를 유지했다. 일반 블루투스 이어폰에서는 이 상태가 스테레오 미디어 경로(A2DP)를 방해할 수 있다. 실제 증상이 난 순간의 미디어 출력 장치, 코덱과 소리는 측정하지 못했다.

**기기 → 블루투스 음악 재생 중**에서 음성을 종료한 뒤 설정한다. 기본값은 사용자가 선택한 **음질 우선 · 폰 마이크로 호출**이다. 휴대폰의 미디어 출력은 Android에서 이어폰으로 선택돼 있어야 한다. 앱은 음악을 휴대폰 스피커로 강제 전환하지 않는다.

| 설정 | 재생 중 동작 |
|---|---|
| 음질 우선 · 폰 마이크로 호출 | 이어폰 통화 경로를 풀고 휴대폰 내장 마이크를 지정한다. 실제 입력이 내장 마이크인지 검증한 뒤 호출어를 기다린다. 확인 실패 시 호출을 일시정지한다. |
| 음질 우선 · 호출 일시정지 | 통화 경로를 풀고 호출 녹음도 멈춘다. 곡이 끝나거나 일시정지하면 원래 장치로 복귀한다. |
| 이어폰 마이크 유지 | 음악 중에도 기존 통화 경로를 유지한다. 기기에 따라 음질이 낮아질 수 있다. |

- `MusicGate.java`가 재생 1.5초, 중단 2.5초를 기준으로 알림과 곡 사이 공백을 걸러낸다. 확인 주기는 약 300~400ms다. `AudioManager.isMusicActive()`는 다른 미디어도 감지할 수 있다. 통화용 블루투스 SCO 경로에서만 이 전환을 사용한다.
- `Listen.java`에서는 녹음기를 해제하고 통화 장치 지정을 지운 뒤 일반 모드로 돌아간다. 기기 설정의 원래 마이크와 출력 ID를 폰으로 덮어쓰지 않는다. `음악 음질 우선 · 통화 경로 해제`, `음악 종료 · 선택 장치 호출 대기 복귀`와 실제 마이크 경로를 확인한다. 폰 마이크 대기 중에는 이어폰만 착용한 채 휴대폰에서 멀어지면 호출 감도가 떨어질 수 있다.
- `Realtime.java`는 Live 도중 새로 음악이 시작되면 사진 처리·대기 중인 답변·최근 발화를 확인한 뒤 대화를 끝내고 자동 대기로 돌아간다. 이미 음악이 나오는 중에 사용자가 다시 부른 경우 대화를 바로 끊지 않는다. 실제 대화 중에는 이어폰 통화 경로를 다시 쓰므로 잠시 음질이 달라질 수 있다.
- 음질 문제 재현 시 같은 곡을 앱 음성 종료 → 호출 대기 → 음악 시작 → 마마야 → 라이브 중지 → 음악 일시정지 순서로 비교한다. 각 단계에서 `adb shell dumpsys audio`의 모드 소유 PID, SCO 상태, 활성 재생 장치와 `adb shell dumpsys media_session`의 음악 재생 상태를 대조한다. 통화 경로가 풀렸는데도 왜곡되면 이어폰 미디어 출력, 다른 통화 앱, 플레이어 음향 효과를 별도로 점검한다. 피크가 0이라는 이유로 폰 스피커로 바꾸던 V5.56 분기를 다시 넣지 않는다.

### 장소 검색 → 후보 선택 → 길안내

1. “네이버 지도 앱 열어서 근처 카페 좀 찾아줄래?”라고 요청한다. 기본 지도는 네이버다. 일반 음성 검색의 후보와 거리는 Android Geocoder에서 가져오며 네이버 지도 화면의 실제 목록 순서와 다를 수 있다. 네이버 평점이나 영업 상태는 조회하지 않는다.
2. “가장 가까운 곳”, “두 번째”, “거기로 길찾기 해 줄래?”처럼 이어서 말한다. `MapPlan.java`는 거리순 후보와 마지막 선택을 같은 Live 대화 또는 같은 로컬 서비스 안에서 최대 5분간 유지한다. 새 검색은 이전 목록을 비운다. 위치를 모르면 가장 가깝다고 단정하지 않는다. 없는 번호나 만료된 후보는 목적지를 다시 묻는다.
3. “검색 결과 저장해 줘”는 최근 후보 최대 세 곳의 주소와 네이버 지도 검색 링크를 MaMa-AI **내 기억**에 저장한다. 삼성 노트에 직접 작성하는 기능은 아니다. 저장은 명시적으로 요청했을 때만 수행한다.
4. “구글 지도로 군산시청까지 길안내해 줘”처럼 **이번 명령에 구글 지도를 명시**한 경우만 구글 지도를 선택한다. 다음 명령은 네이버로 돌아간다. 카카오맵도 이름을 지정했을 때만 사용한다. 네이버 앱이 없으면 네이버 지도 웹을 요청하고, 웹 검색을 길안내 시작으로 보고하지 않는다. 여행 도우미의 PC 검색은 네이버 웹, Android 검색과 현재 위치 출발 도보 안내는 앱 우선이다.

**화면 조작은 선택 기능이다.** Android 기기 탭의 ‘접근성 설정 열기’에서 사용자가 직접 ‘MaMa-AI 지도 조작’을 켠 경우에만 동작한다. 네이버 지도 앱이 앞에 있을 때 “목록 내려 줘”, “거리순 눌러 줘”, “도보 눌러 줘”, “뒤로 가 줘”처럼 한 번에 한 동작을 요청한다. `MapControl.java`는 네이버 지도 패키지를 확인하고, 화면에 보이는 조작 대상이 하나일 때만 동작한다. 화면 수집이나 전송, 비밀번호·입력창 조작, 임의 좌표 터치, 다른 앱의 게시·결제는 구현하지 않았다. 서비스가 꺼져 있어도 지도 검색과 길안내 인텐트는 쓸 수 있다. 웹 브라우저 안의 지도에는 접근성 조작을 적용하지 않는다.

### 수정 위치와 검증

- **지도 앱이 의도와 다르면** `Realtime.java`의 실제 사용자 전사 및 도구 분기, `Commands.java`의 앱 별칭·로컬 문장 분리, `MapPlan.provider`, `PhoneTools.showMap` 순서로 확인한다. 모델이 만든 앱 이름만 보고 구글 지도를 선택하지 않는다. `Main.trip`과 `toolbox.js`의 여행 버튼도 함께 확인한다. 좌표가 없을 때는 목적지 이름으로 검색한다.
- **후속 질문이 엉뚱한 곳으로 가면** 후보 목록을 갱신한 시각, 마지막 선택 번호, 위도·경도 유무를 확인한다. 앱에서 버튼이 안 눌리면 접근성 활성화, 실제 화면 패키지, 버튼 이름 일치와 중복 여부를 먼저 확인한다. 앱이 바뀌었다고 다른 앱까지 접근 범위를 넓히지 않는다.
- **음악 설정이 반영되지 않으면** `android-ui.js` → `Main.java`의 설정 저장과 서비스 시작 인텐트 → `Listen.java`의 실제 입력 → `Realtime.java`의 대화 종료 조건을 함께 확인한다. 순수 Java 회귀 시험은 기존 4종에 `MapPlanTest`, `MusicGateTest`를 추가한다. 두 시험은 기기 연결 없이도 실행 가능하다.

```powershell
$src = "glasses-android/app/src/main/java/app/glasses/voice"
javac -encoding UTF-8 -d build/voice-tests "$src/MapPlan.java" "$src/MusicGate.java" tests/MapPlanTest.java tests/MusicGateTest.java
java -cp build/voice-tests app.glasses.voice.MapPlanTest
java -cp build/voice-tests app.glasses.voice.MusicGateTest
```

V5.63 빌드 및 APK v2 서명 검증 성공. Windows Node 69건, Python 56+18건, Java 6종 통과. Node 중 2개 CDP 스크립트는 기존 설치본에서 실행했다. WSL 샌드박스에서 9222 연결이 차단돼 Windows에서 전체 시험을 다시 실행했다.

### 아직 확인 못 한 것

실기 점검 시 설치된 버전은 V5.59였다. 네이버 지도 앱은 설치되지 않았다. V5.63의 실제 이어폰 음악 음질, 폰 마이크 호출과 복귀, 네이버 앱의 검색·도보·내비 실행, 접근성 버튼 조작과 음성 연속 질문은 실기 검증 전이다. 영상에서 시연한 범용 화면 인식, 분할 화면 간 복사, 영상 편집, 게시와 배달 주문은 이번 구현 범위에 들어 있지 않다.

## Android V5.61 (201) · 호출어와 휴대폰 명령 · 2026-12-21

작업 브랜치는 `5.40`이다. V5.60(200)은 중간 빌드다. V5.61은 호출어 오인식 대조 문장과 앱 내부 검색을 추가한 빌드다. 이번 회차는 안경 SDK, Wi-Fi Direct 연결, 사진 수신 상수, 스피커 선택 순서, Live의 중지 전용 문법을 유지했다. 이전 회차의 실기 기록은 아래에 그대로 남겼다.

### 검증 결과와 아직 확인 못 한 것

- `빌드 파일/V5.61/MaMa-AI.apk` 빌드 성공, APK v2 서명 검증 성공, `version-code.txt` 201 확인. 휴대폰에서 마지막으로 확인한 설치 버전은 V5.59(199)다. 현재 호출 대기 중인 실기의 앱은 교체하지 않았다.
- Windows Node 전체 68건 통과. 이 중 2건은 기존 설치본에 연결한 CDP 시험이고, 나머지 66건은 루트 단위 시험이다. WSL 샌드박스에서는 9222 연결이 차단돼 Windows에서 다시 실행했다. Windows Python 56건과 18건, Java StopWord·VoiceRequest·LiveFrames·SceneQuestion 시험 통과.
- 같은 Heami 합성 음성 18문장에 말하기 속도 4가지를 적용해 72건을 비교했다. 호출 문장 40건에서 V5.59 문법과 판정은 23건, V5.61은 37건을 올바른 경로로 분류했다. 일반 문장 32건에서 잘못 호출한 수는 3건에서 0건으로 줄었다. 새 문법을 조정할 때 사용한 동일한 문장으로 재시험한 수치다. 짧게 ‘마마’만 부르거나 ‘마마 아’가 끊기는 발화는 여전히 누락될 수 있다.
- 재현 도구 `tests/wake_samples.ps1`, `tests/wake_replay.py`, `tests/WakeReplay.java`는 로컬 Vosk에 PCM을 넣고 첫 인식 결과와 이름 점수를 검사한다. 실제 안경 마이크, 장치 복구, 배경 소음, 사용자의 발음, 서버 연결 성공률은 포함하지 않는다. 다음 시험에서는 사용자가 실제로 부른 횟수와 승인·응답 횟수를 각각 기록한다.
- SM-G977N의 삼성 뮤직 설치와 재생 인텐트 지원, 위치 권한 두 가지와 시스템 위치 활성화는 확인했다. 새 APK에서 음원이 실제 재생되는지, 현재 주소와 주변 점포가 정확한지, 다른 앱이 검색어를 받는지, 사용자 발화 후 Live가 답하는지는 아직 확인하지 못했다.

### 1. 음성 명령별 동작과 확인 기준

| 말한 내용 | 기대하는 실행 | 성공을 판단할 때 볼 것 |
|---|---|---|
| 마마야 | 자동 대기에서 Gemini Live를 시작한다. 이름 뒤의 질문은 첫 질문으로 한 번 전달한다. | 호출어 승인 → Live 연결 시도 → 연결 완료 → 첫 마이크 프레임 → 답변 오디오 |
| 비서야 몇 시야 | 로컬 명령으로 시간을 읽고 다시 대기한다. | 로컬 승인과 TTS 재생 완료. Live가 새로 시작되면 분기를 조사한다. |
| 마마야 이게 뭐야 | 안경 영상이 신선하면 한 장을 분석하고, 영상이 없으면 해당 안경에 촬영 요청한다. | 프레임 선택 또는 썸네일 완성 → 분석 결과 → 같은 질문의 답변 → 실제 통화 출력 |
| 음악 틀어 줘 | 재생 중인지 확인하고 이어듣기를 요청한다. 재생이 감지되지 않으면 음악 앱에 재생 인텐트를 보낸다. | `play_music` 결과의 `active`, 미디어 세션의 재생 상태, 실제 청취를 구별한다. |
| 음악 멈춰 / 다음 곡 / 이전 곡 | 일시정지는 재생 유지 요청도 해제한다. 다음 곡과 이전 곡은 미디어 키로 요청한다. | 음악 정지 후 Live가 유지되는지, Live를 닫아도 중지한 음악이 다시 나오지 않는지 확인한다. |
| 내가 지금 어디야 / 어디 있는지 확인해 줘 | 대상이 없으면 `get_location`으로 현재 위치를 읽는다. | 주소가 있으면 주소 우선. 역지오코딩이 실패해도 좌표가 있으면 좌표를 반환한다. |
| 군산시청 어디 있어 / 주변 약국 찾아 줘 | `search_place`로 검색 후보를 읽는다. 일반 장소 검색은 지도 화면을 열지 않는다. | 이름과 주소, 현재 좌표가 있으면 직선거리도 확인한다. 후보가 없으면 지역이나 지점명을 묻는다. |
| 카카오맵에서 약국 검색해 줘 / 유튜브에서 고양이 검색해 줘 | 명시한 앱의 검색 화면에 검색어를 넘긴다. | 요청한 앱과 검색어가 모두 맞아야 한다. 해당 앱 화면의 결과를 읽거나 항목을 대신 누르지는 않는다. |
| 군산시청까지 길안내해 줘 | 명시적 경로 요청에만 `navigate`를 쓴다. | 목적지가 보존됐는지 확인한다. 경로 화면 진입과 실제 길안내 시작은 따로 확인한다. |

### 2. 증상별 진단 및 수정 순서

Java 경로는 `glasses-android/app/src/main/java/app/glasses/voice/` 기준이다. 시작 전 APK 버전, 음성 모드, 선택한 카메라, 스트리밍 첫 화면 유무, 입력·출력 장치 이름, 재현 시각을 적는다. 한 번에 한 조건만 바꾸고 같은 문장으로 비교한다. 날짜가 다른 회차의 장치 번호나 처리 시간은 고정값으로 쓰지 않는다.

#### 여러 번 불러도 반응이 없을 때

1. 홈에서 **호출 대기**인지 확인한다. 음성 꺼짐, Live 대화 중, 로컬 질문 1회 대기는 서로 다른 상태다. `Listen.java`의 `waitingWake`는 실제 녹음 프레임이 들어온 뒤 켜진다. Live 중에는 같은 로컬 호출어 검사가 반복되지 않는다.
2. `호출어 대기 상태`의 승인·후보무시·텍스트없음·비호출어·입력0·흔들림·재생성을 두 시점에서 비교한다. V5.61의 PCM 바이트 수와 피크는 직전 보고 구간 값이다. 16kHz 모노 16비트는 1초에 약 32,000바이트다. 대기 1분 내내 녹음했다면 약 192만 바이트가 기준이다. 비차단 읽기에서 입력0 횟수만으로 녹음 장애를 판정하지 않는다.
3. **PCM이 거의 없다**면 마이크 권한, 통화 오디오 연결, `AudioRecord.getRoutedDevice()`, 녹음 상태 순서로 확인한다. 0바이트 8회 연속이면 같은 장치에서 녹음기를 다시 만든다. **바이트는 계속 오는데 전부 0**이면 자동 대기 중 12초 누적, 시스템 마이크 음소거와 미디어 재생 여부, 이전 재시작 이후 60초 조건을 확인한다. 복구 후 입력과 출력이 모두 맞는지 다시 확인한다. 이 복구를 Live 재생 중에 적용하거나 무음만으로 출력 장치를 바꾸지 않는다.
4. **피크가 있는데 텍스트없음·비호출어만 증가**하면 `StopWord.grammar(name,localName)`의 단어가 실제 모델에 존재하는지 확인한다. `이게`와 `이건`은 이 모델에서 한 단어로 등록되지 않아 `이 게`, `이 건`으로 넣었다. `엄마 야`, `마음 이 아파`는 일반 발화를 호출어와 구별하려고 추가했다. 이 단어들을 호출어 별칭으로 승인하면 안 된다.
5. **후보무시가 증가**하면 이름 부분의 신뢰도부터 본다. 평균 0.55 이상 또는 평균 0.40 이상이면서 최고 0.70 이상이거나 3초 안에 같은 이름이 반복된 경우를 승인한다. 명령 뒷부분이 약간 달라도 반복한 이름 기준으로 비교한다. 문장 전체에서 이름을 무조건 찾거나 점수 기준을 일괄로 낮추면 오호출이 늘 수 있다.
6. **승인됐는데 응답이 없다**면 인식기를 바꾸기 전에 `Live 연결 시도`, 서버 준비, 첫 프레임, 도구 호출, 오디오 출력 기록을 차례로 찾는다. 안경 입력에서만 실패하면 같은 문장을 폰 마이크와 비교한다. 배경 소음이 있는 환경과 화면을 끈 상태도 따로 기록한다.

#### 로컬 음성과 Live 음성이 바뀌거나 휴대폰에서 소리가 날 때

- `Listen.java`의 Live 호출과 로컬 호출을 나눠 본다. V5.59에서 `directScene`과 Live 연결 실패 후 15초 동안 사진 질문을 로컬 TTS로 처리하던 분기를 제거했다. 카메라 질문은 `nextQuestion`을 한 번 소비하고 `Realtime.run()`에서 답한다. Live 종료 후 로컬 **대기**로 복귀하는 것과 로컬 **답변**이 재생되는 것은 구별한다.
- V5.56에서는 5초 피크가 두 번 연속 낮으면 휴대폰 스피커를 요청했다. V5.57에서 이 조건을 제거했다. 선택란의 이름과 실제 경로를 비교하려면 `Main.java`의 장치 복원, `Listen.routed()`, `AudioProbe.actual`, Android의 재생 중인 AudioTrack 장치 번호를 순서대로 본다. 실제 연결 해제 시 예비 장치 복구는 유지한다.
- 통화 오디오 연결 거부 로그만으로 출력 실패를 단정하지 않는다. V5.59 실기에서는 해당 로그가 있어도 입력 822와 출력 821이 안경이었다. 재생 시작 전의 장치 번호 0도 실제 출력 증거가 되지 않는다. 음악의 미디어 출력과 Live의 통화 출력은 별도로 확인한다.

#### 안경 질문이 느리거나 사진이 없다고 답할 때

- 먼저 `GlassesVideo.java`의 Wi-Fi 연결과 RTSP 첫 프레임을 확인한다. **스트리밍 시작**을 누르고 실제 영상이 나와야 빠른 경로를 쓴다. V5.59에서 연결 준비 약 10.3초와 준비 후 질문부터 음성 시작까지 약 4.06초를 따로 측정했다. 영상 시작 자체가 매 질문마다 반복되면 세션 종료와 재연결을 조사한다.
- `LiveFrames.java`는 수신 후 3초 미만이며 선택 카메라가 같은 프레임만 허용한다. 스트리밍 종료 시 비운다. `Realtime.java`의 영상 전송 횟수만 늘고 설명이 없으면 V5.58의 실패와 같다. 첫 질문과 후속 도구 호출이 실제로 최신 한 장을 분석하는지, `pendingPhotos`, 턴 번호, 취소 상태와 분석 결과 전달을 확인한다.
- 스트리밍이 없으면 `HeyCyanSdk.takeSelected()`의 BLE 썸네일을 기다린다. V5.59의 비교 시험은 20패킷에 36.141초가 들었다. 셔터 전송, 촬영 알림, 첫 패킷, 마지막 패킷, JPEG 검증, 분석 시작·종료, 첫 답변 시각을 나눠 적는다. 중복 수신은 같은 index를 다시 더하지 않고, 빠진 index를 건너뛰지 않는다. 통화 오디오 동시 사용 때 지연이 관찰됐지만 원인으로 확정하지 않았다.
- 갤러리에 사진은 있는데 실패하면 SDK 시간과 호출 측 대기 시간을 함께 비교한다. 예전 Live 21초와 로컬 23초는 실측 수신 시간보다 짧았다. 현재 사진 대기는 45초, Live 사진 처리 전체는 60초다. 분석 시간까지 고려하고 시간만 연장해 전송 지연이 해결됐다고 판정하지 않는다.
- 연결 로그, 촬영 상수, JPEG 검증, P2P 동작은 회귀 원인과 실기 결과를 기록해 변경한다. 제품별 명령과 UUID는 `devices/*.json` 프로필에 둔다. 연결 오류를 폰 카메라 촬영으로 숨기지 않는다.

#### 음악이 재생되지 않거나 지도가 열리기만 할 때

- `Realtime.java`의 시스템 지시문 → 도구 선언 → `handleTools` 분기 → `PhoneTools.java` 반환값을 함께 확인한다. 로컬은 `Listen.java` → `Commands.handle` → 동일한 실행 메서드를 사용한다. Live 도구를 추가할 때 로컬 명령, 실패 안내, 테스트도 같은 회차에 갱신한다. 이번 도구 변경은 Gemini Live 기준이다.
- 실기 점검 당시 삼성 뮤직은 설치돼 있었지만 `Media button session is null`이었다. 재생 키를 보낸 뒤 상태를 확인하고 세션이 없으면 `MEDIA_PLAY_FROM_SEARCH` 수신 앱에 재생을 요청한다. 앱이 준비되기 전에 재생 키를 한 번만 보내고 끝내지 않는다. `isMusicActive()`는 다른 미디어도 감지할 수 있으므로 요청한 곡의 제목까지 검증하지 못한다.
- `VoiceRequest.java`에서 대상 없는 위치 질문과 장소 이름이 붙은 질문을 분리한다. 명시적인 앱 검색·길안내와 현재 위치 조회를 한 정규식으로 합치지 않는다. 예전 앱 검색과 길안내 정규식은 검색어와 목적지까지 지워 버렸다. 회귀 시험에는 ‘유튜브에서 고양이 검색해 줘’, ‘군산시청까지 길안내해 줘’를 포함한다.
- 위치 권한, 시스템 위치 설정, 최근 2분 이내 좌표를 확인한다. 좌표가 없으면 네트워크와 GPS 중 사용 가능한 제공자에 요청해 최대 5초 기다리고 리스너를 해제한다. 시간 초과 시 오래된 좌표를 현재 위치로 읽지 않는다. 주변 검색은 Android Geocoder가 반환한 후보 중 10km 이내의 주소를 직선거리순으로 최대 두 곳 안내한다. 도보·자동차 이동 거리나 영업 여부는 확인하지 않는다. 검색 서비스가 매장 정보를 제공하지 않으면 동네나 지점명을 다시 묻는다.
- 특정 앱 이름이 있으면 지원하는 딥링크를 먼저 쓰고, 앱이 Android 검색 동작을 지원하면 해당 앱에 검색어를 넘긴다. 외부 앱의 모든 버튼을 대신 누르거나 결과 화면을 읽는 기능은 없다. 앱이 없거나 백그라운드 실행이 제한된 경우와 실제 검색 결과가 없는 경우를 구별한다.

#### 홈 상단에 진단이 쏟아질 때

`Main.java`의 안경 상태 콜백은 진단을 남기되 패킷마다 토스트를 띄우지 않는다. `glasses-link.js`의 `note()`는 홈의 연결 상태가 바뀔 때만 안내를 갱신한다. 검색 결과와 직접 누른 시험 촬영 안내는 남긴다. `dashboard.js` 연결 버튼은 클릭 시점의 준비 상태를 읽는다. 배너를 없애려고 `MaMaDiag`, `MaMaCmd`, `LiveTools`, `VoiceService`를 삭제하지 않는다.

### 3. 변경 후 검증 순서

1. 브랜치와 기존 수정 파일을 확인하고 현재 버전 및 설치 기기를 기록한다. 프로젝트 루트에는 npm 빌드 스크립트가 없다.
2. 루트에서 아래 명령을 실행한다. Windows에서 Python 명령은 설치된 Python 3 실행 경로에 맞춘다. 전체 Node 시험에는 휴대폰의 영상 시작과 갤러리 촬영을 실행하는 CDP 스크립트 두 개가 포함된다. 실기 없이 단위 시험만 돌릴 때는 `node --test *.test.cjs`로 구분한다.

```sh
node --test
python -m unittest discover -s tests -p "test_*.py"
python bt_bridge_test.py
```

3. JDK 17과 한국어 Vosk 모델이 있으면 다음 순서로 확인한다. Windows PowerShell 합성 시험은 Heami 음성과 `build/voice` 또는 Python 환경의 vosk가 필요하다. `JAVA_HOME`은 JDK 경로다. 생성된 WAV는 시험용이며 실기 마이크 녹음이 아니다.

```powershell
./tests/wake_samples.ps1
python tests/wake_replay.py
$src = "glasses-android/app/src/main/java/app/glasses/voice"
javac -encoding UTF-8 -d build/voice-tests "$src/StopWord.java" "$src/VoiceRequest.java" "$src/LiveFrames.java" "$src/SceneQuestion.java" tests/StopWordTest.java tests/VoiceRequestTest.java tests/LiveFramesTest.java tests/SceneQuestionTest.java
foreach ($test in "StopWordTest","VoiceRequestTest","LiveFramesTest","SceneQuestionTest") {
    java -cp build/voice-tests "app.glasses.voice.$test"
}
```

4. `glasses-android\build-pc.cmd`로 빌드하고 APK v2 서명, 자동 증가한 `version-code.txt`, 생성된 버전 폴더를 확인한다. 설치할 때는 이미 검증한 APK에 `adb install -r`을 사용한다. 설치를 위해 다시 빌드하면 버전이 달라질 수 있다. 이전 APK는 보존한다.
5. 실기에서는 아래 항목을 비교한다. 앱 덮어쓰기 후 PID가 바뀌므로 WebView의 9222 포워딩도 새 PID에 맞춘다. 로그에서 위치, 연락처, 음성 전사, 기기 주소와 키를 가리고 공유한다.

```sh
adb devices
adb shell dumpsys package app.glasses.voice
adb shell pidof app.glasses.voice
adb logcat -s MaMaDiag MaMaCmd LiveTools VoiceService
adb shell dumpsys audio
adb shell dumpsys media_session
adb shell cmd package query-activities --brief -a android.media.action.MEDIA_PLAY_FROM_SEARCH
```

| 수정한 기능 | 함께 다시 확인할 기능 |
|---|---|
| 호출어·녹음기 | 마마야 / 비서야 / 엄마야 / 일반 대화 / 1분 무음 / 잠금 화면 / 중지 후 재호출 |
| 음악·미디어 키 | 재생 세션 없는 상태 / 이어듣기 / 일시정지 / 다음 곡 / Live 종료 후 재생 여부 / 안경 통화 경로 |
| 위치·검색 | 현재 위치 / 다른 도시의 지명 / 주변 업종 / 없는 장소 / 권한 거절 / 명시적 지도·앱 검색 / 날씨 |
| 카메라·분석 | 안경 Wi-Fi 켜짐과 꺼짐 / 폰 카메라 / 두 번째 질문 / 이전 사진 질문 / 번역 / 촬영 중 취소 / 앱 복귀 |
| 대시보드 | 상단 배너 없음 / 진단 기록 유지 / 연결 버튼 갱신 / 안경 시험 촬영 / 대화 사진과 답변 일치 |

## Android V5.59 · 안경 Wi-Fi 프레임 분석과 Live 음성 응답 (199)

사용자 승인으로 V5.39 스트리밍의 프레임 전달 부분을 변경했다. 기존 Wi-Fi Direct 연결과 RTSP 수신, BLE 셔터 및 패킷 처리는 유지했다. SM-G977N에서 V5.58(198)은 첫 질문 전에 영상을 보냈어도 카메라가 꺼져 있다는 답을 받았다. V5.59는 사진 질문에 최신 프레임 한 장을 따로 분석하고 결과를 Gemini Live에 전달한다.

- **마마야** 호출과 함께 말한 질문을 첫 Live 질문으로 한 번 전달한다. 안경 질문을 로컬 TTS로 읽던 분기와 Live 연결 실패 직후 15초 동안 로컬로 사진 질문을 받던 분기를 제거했다. **비서야** 명령은 로컬에서 처리한다.
- 스트리밍 중에는 선택한 카메라에서 3초 이내에 받은 프레임을 사용한다. 영상이 없으면 기존 BLE 사진 요청으로 전환한다. 단순 사물 질문은 짧게 분석하고 번역 요청에는 기존 상세 분석을 유지한다.
- **실기 시험**에서 안경 Wi-Fi 연결 요청부터 1600×1200 첫 프레임까지 10.3초가 걸렸다. 스트리밍 상태에서 ‘이게 뭐야?’를 첫 질문으로 전달하자 수신 후 509ms인 프레임을 선택했다. 프레임 확보 2ms, 분석 3.430초, 질문 처리 시작부터 답변 음성 시작까지 4.06초였다. 화면에 테이크아웃 컵 설명이 표시됐고 실제 입력 822와 AudioTrack 출력 821 모두 안경이었다.

- **스트리밍을 끈 비교 시험**에서는 BLE 20/20 패킷 수신에 36.141초, 분석에 3.076초가 걸렸다. 음성 시작까지 39.90초였고 두 시험 모두 컵을 설명했다. 빠른 응답을 원하면 안경 카메라를 선택하고 ‘스트리밍 시작’을 눌러 영상이 나온 뒤 질문한다.
- V5.59 APK v2 서명과 설치 버전 199 확인. Windows Node 68건과 Python 74건, Java LiveFrames·SceneQuestion·StopWord 시험 통과. 스트리밍 직후 별도 촬영 시험은 셔터 재시도 1회 후 저장됐다.

### 아직 확인 못 한 것

두 시험은 Gemini Live 첫 질문을 텍스트로 전달했다. 실제 호출어 발음에 따른 로컬·Live 전환, 청취 음질과 GPT Realtime은 실기로 확인하지 못했다. BLE 중복 패킷과 지연은 남아 있다.

## Android V5.57 · 안경 음성 경로 유지와 사진 분석 대기 (197)

- SM-G977N에서 V5.56 Live가 15시 35분과 36분에 각각 21초 만에 촬영 대기를 종료했다. 실제 안경 JPEG는 요청 후 약 27초와 29초에 저장됐다. Live와 로컬 질문의 대기 상한을 45초로 통일했다. SDK 수신과 스트리밍 동작은 유지했다.
- 마이크 피크가 5초씩 두 번 연속 8 이하이면 휴대폰으로 강제 전환하던 분기를 제거했다. 실기에서 피크 0이 두 번 기록된 직후 앱이 휴대폰 출력을 요청했다. 실제 경로 이탈 시 복구 동작은 유지했다.
- 안경 상태 이벤트의 상단 배너와 반복 토스트를 제거했다. 홈에는 연결 상태 변화와 검색 결과를 표시하고 상세 기록은 진단에 남긴다.

### 실기 검증

- v2 서명 확인 후 SM-G977N에 업데이트 설치. Gemini Live 첫 질문으로 ‘이게 뭐야?’를 텍스트로 전달했다. 안경 JPEG 20/20 패킷 19,249바이트, 촬영 31.115초, 분석 9.357초, 합계 40.473초. 대화 사진이 한 장 늘고 답변 재생 시작과 종료를 확인했다.
- 피크 0이 네 구간 연속으로 기록된 뒤에도 실제 입력 822, Android AudioTrack 출력 821 모두 안경이었다. 홈과 촬영 중 WebView에서 상단 배너가 없음을 확인했다.
- Windows Node 68건, Python 56건과 18건 통과. 스트리밍 직후 촬영은 전체 시험 중 한 번 시간 초과가 났고 단독 재시험은 셔터 재시도 후 19/19 패킷 저장에 성공했다. 스크립트 종료만으로 사진 수신 성공을 판정할 수 없다.

### 아직 확인 못 한 것

- 실제 발화 인식, 안경에서 들리는 음량과 음질, 로컬 호출 촬영 및 휴대폰 카메라 비교는 이번 실기 시험에서 확인하지 않았다. 통화 오디오 연결 거부 로그와 스트리밍 직후 간헐적 촬영 실패는 추가 점검이 필요하다.

## ★ Android V5.56 · 사진 수신 3/3 성공(패킷 수 비례 상한 + 이어받기 + total=0 재시작)

2026-12-21 · 브랜치 `5.40` · `app.glasses.voice` **V5.56** (`versionCode` 196) · 수정 파일 `HeyCyanSdk.java`.

### ① 원인 — 로직이 아니라 시간 예산이 모자랐다
안경은 한 index 를 **중복 포함 4회(약 320ms 간격)** 보내므로 index 하나에 약 960ms, 20패킷이면 **약 19초**가 걸린다.
그런데 상한은 `PHOTO_TIMEOUT_MS = 10000` **고정**이었다 → 13/21 지점에서 `사진 수신 시간 초과`로 잘렸다.
(성공/실패가 갈린 이유는 로직이 아니라 중복 패킷 수에 따른 총 소요 시간이었다)

### ② 수정 4가지
| 항목 | 내용 |
|---|---|
| `photoCap()` | `3000 + 600 × max(photoTotal, 40)` = **27000ms** · 참고 구현(CyanBridge)과 같은 식 · 첫 패킷에서 total 을 알게 될 때 상한 재설정 |
| `PHOTO_RESUME_MAX = 4` | 끊긴 index 부터 **이어받기**(누적 버퍼 유지) · `PHOTO_MAX_TRIES`(1) 소진 뒤에 동작 |
| `total == 0` | "안경 사진 세션 종료" 로 보고 `photoNext/photoPackets/photoBuf` 초기화 후 index 0 재요청 |
| `index > photoNext` | 조용히 수용하지 않고 버리지 않은 채 기다림(끊김 타이머만 재장전) |

당시 비교 시험에서는 `PHOTO_TIMEOUT_MS` 10000 · `PHOTO_MAX_TRIES` 1 · `PHOTO_SETTLE_MS` 250 · `isJpeg`를 변경하지 않았다.

### ③ 실기 검증 — 3/3 연속 성공 (SM-G977N · V5.56 / 196)
| 회차 | 시각 | 결과 |
|---|---|---|
| 1 | 15:17:08 | `썸네일 수신 · 20489 bytes · 21패킷 · 21/21 · MIME image/jpeg · 384x288` → `사진 저장 완료` |
| 2 | 15:17:38 | `20461 bytes · 21패킷 · 21/21` → 저장 완료 |
| 3 | 15:18:08 | `20422 bytes · 21패킷 · 21/21` → 저장 완료 |

`사진 수신 시간 초과` **0건**, `썸네일 이어받기`·`재요청` 도 **0건**(상한 확대로 불필요).
촬영 시작 → 완료 소요: 약 5~9초(셔터 15:18:03.996 → 완료 15:18:08.539 = 4.5초).

### ④ 회귀 시험
| 시험 | 결과 |
|---|---|
| Node `node --test` | **67 통과 / 0 실패** |
| Python `bt_bridge_test.py` | **56 OK** |

### ⑤ 남은 것
- `0xFD 순서 어긋남` 로그가 여전히 시끄럽다(21패킷에 20여 건) — 수신은 정상 완료되지만 안경이 중복 패킷을 보내는 것 자체는 다음 과제.
- `통화 오디오 연결 거부 · SKY AI Glasses A1`(HFP `InvocationTargetException`) 뿌리는 그대로.

## ★ Android V5.55 · 사진 수신 성공(0xFD 중복 패킷 처리) · 끼어들기 실측 확인

2026-12-21 · 브랜치 `5.40` · `app.glasses.voice` **V5.55** (`versionCode` 195) · 수정 파일 `HeyCyanSdk.java`.

### ① 끼어들기 — 정상 동작 확인(로그)
| 항목 | 실측 |
|---|---|
| 끼어들기 신호 | `Live 끼어들기 신호 수신 · serverContent.interrupted` **4건**(14:23:33 / 14:23:39 / 14:23:50 / 14:23:56) |
| 버퍼 비움 | `Live 버퍼 비움 처리 · 서버 끼어들기 · 출력큐/스피커 비움` 4건 — 신호 직후 12~22ms |
| 마이크 | V5.54 무음 전환 패치 이후 피크 1077~11379 유지 |

### ② 사진 수신 실패 — 원인 확정
```
14:20:16.128  0xFD 패킷 · index=0/18 · payload=1013 · 누적=1013 · +0ms
14:20:16.592  0xFD 순서 어긋남 · 기대=1 실제=0 total=18   ← index 0 이 다시 옴
14:20:16.728  패킷 끊김 감지 · 1패킷 / 1013 bytes · 600ms 무응답
14:20:16.748  썸네일 재요청 · 1회 · 누적 1013 bytes · 다음 index 1
```
- 원인: `onThumbPacket` 의 `index < photoNext`(중복 패킷) 분기가 **`requestThumb(photoNext)` 를 다시 호출**했다. 앞 패킷에서 이미 다음 index 를 요청했으므로 같은 index 가 두 번씩 도착 → 중복 패킷은 `packetStall` 타이머를 갱신하지 않아 600ms 뒤 `패킷 끊김` → `PHOTO_MAX_TRIES=1` 이 소진돼 즉시 시간 초과.
- 즉 **패킷이 끊긴 게 아니라 우리가 중복 요청을 만들어 흐름을 스스로 끊었다.**

### ③ 수정 (`HeyCyanSdk.java`)
- `index < photoNext` 분기: `requestThumb(photoNext)` 제거, 대신 `packetStall` 타이머만 600ms 재장전(다음 패킷 대기).
- `PHOTO_STALL_MS` 600 → **1200ms** (정상 패킷 간격 최대 493ms 실측 → 여유 2.4배).
- 당시 기준 상수(`PHOTO_TIMEOUT_MS` 10000 · `PHOTO_MAX_TRIES` 1 · `PHOTO_SETTLE_MS` 250 · `isJpeg` FF D8 FF/FF D9)는 해당 V5.55 회차에서 유지했다.

### ④ 검증 (실기 SM-G977N)
| 항목 | 결과 |
|---|---|
| 빌드 | BUILD SUCCESSFUL, v2 서명 검증, `빌드 파일\V5.55\MaMa-AI.apk` |
| 설치 | Success · `versionName=5.55` `versionCode=195` |
| **사진 수신** | `썸네일 수신 · 19706 bytes · 20패킷 · 20/20 · MIME image/jpeg · 384x288 · 앞 16B FF D8 FF E0 00 10 4A 46 49 46` → **`사진 저장 완료 · Pictures/MaMa-AI/MaMa-AI_glasses_1797831228207.jpg`** |
| 순서 어긋남 | 20패킷 중 30여건 남음(중복 패킷 자체는 안경이 재전송하는 것) — **수신은 정상 완료** |
| Node 시험 | **67 통과 / 0 실패** |
| Python 시험 | `bt_bridge_test.py` **56 OK** · `tests/test_*.py` **18 OK** |

### ⑤ 아직 남은 것
- `통화 오디오 연결 거부 · SKY AI Glasses A1`(HFP `InvocationTargetException`) — 뿌리는 그대로(폰 스피커 폴백으로 동작 중).
- 0xFD `순서 어긋남` 로그가 여전히 시끄러움 — 안경이 중복 패킷을 보내는 것 자체를 줄이는 건 다음 과제.

## ★ Android V5.42 · 401 원인 확정용 진단 로그(에러 본문 + 키 길이)

2026-12-20 · 브랜치 `5.40` · `app.glasses.voice` **V5.42** (`versionCode` 182) · 수정 파일 `Cloud.java`, `Main.java`.

### ① 증상 — 새 API 키(`myai-test` / 무료 등급)를 넣고 연결 시험 시 401
| 항목 | 실측 |
|---|---|
| 로그 | `PhoneSetup: 연결 오류 401` (`Cloud.java` 일반 `generateContent` 시험) |
| 저장 상태 | `shared_prefs/Main.xml` 에 `key.1`·`model.1` **없음** — 시험 성공 시에만 `Keys.save()` 하므로 저장 전 탈락 |
| 요청 구성 | `POST .../v1beta/models/{model}:generateContent` + `x-goog-api-key` — 헤더·경로 정상 |
| 키 정제 | `clean()` 이 공백·줄바꿈·제로폭 문자 제거 — 공백 문제 아님 |

### ② 원인 판정 불가 지점 (수정)
- `Cloud.java` 가 `getResponseCode()!=200` 일 때 **에러 본문을 버리고 코드만 반환** → `API_KEY_INVALID`(키 무효) 인지 `SERVICE_DISABLED`(Generative Language API 미활성) 인지 구분 불가.
- **수정 1**: `Cloud.java` 에서 실패 시 `getErrorStream()` 을 1200자까지 읽어 `Log.w("PhoneSetup", "연결 오류 <코드> · <본문>")` 로 남기고 `lastDetail` 에 보관.
- **수정 2**: `Main.test()` 시작 시 `Log.i("PhoneSetup", "연결 시험 · 제공자 N · 모델 M · (입력 키|저장된 키) K자 · 앞 xxxx…")` — **키 값은 4자만**, 길이로 잘림 여부 판정.

### ③ 검증
| 항목 | 결과 |
|---|---|
| 빌드 | `build-pc.cmd update voice` BUILD SUCCESSFUL, v2 서명 검증 |
| 설치 | `adb install -r` Success · `versionName=5.42` `versionCode=182` |
| 산출물 | `빌드 파일\V5.42\MaMa-AI.apk` |
| 401 원인 확정 | **다음 시험 로그에서 확정** (미검증) |

### ④ 다음에 볼 것
- `adb logcat -s PhoneSetup` 로 `연결 오류 401 · {…}` 본문 확인 → `API_KEY_INVALID` 이면 키 재발급, `SERVICE_DISABLED` 이면 Cloud Console 에서 Generative Language API 활성화.
- `gemini-4-live` 무료 티어: 공식 수치는 **TPM 65,000**(RPM·RPD 공식 표기 없음), 동시 세션 3개(포럼 근거), 세션 15분 캡(압축 없음 — 코드에 compression 설정 0건).



2026-12-20 · 브랜치 `5.40` · `app.glasses.voice` **V5.41** (`versionCode` 181) · 수정 파일 `Realtime.java`.

### ① 증상 — 호출어를 불러도 대꾸가 없음
| 항목 | 실측 로그 |
|---|---|
| 호출어 인식 | `MaMaDiag: 호출어 승인 · Live · 이름 신뢰도 1.00` (인식률 문제 아님) |
| Live 초기화 실패 | `MaMaDiag: Live 오류 · Live 도구 초기화 실패 · ClassCastException` |
| 결과 | 1.3초 만에 세션 종료 → `로컬 호출어 인식기 · 마이크 입력 재개` |

### ② 원인 — V5.40 에서 추가한 도구 스키마의 `obj()` 인자 짝 어긋남
`Realtime.obj(Object... fields)` 는 짝수 인덱스를 키로 캐스팅한다. V5.40 에서 추가한 `volume`·`app_action` 정의는
`properties` 를 `obj(...)` 로 닫아 버려 `level`·`action`·`query` 가 바깥 인자로 새어 나갔고, 키 자리에 `JSONObject` 가 들어가 `ClassCastException` 이 났다.

### ③ 수정
| 변경 | 내용 |
|---|---|
| `obj()` 방어 | 인자 수가 홀수면 `JSONException("obj 인자 짝이 맞지 않음 · N")` 을 던져 조용한 오염 차단 |
| 헬퍼 추가 | `prop(type, description)` · `def(name, description, properties, required)` |
| 도구 3종 재작성 | `volume` · `media_control` · `app_action` 을 `def()` 로 명시 구성 (인자 짝 어긋남 원천 제거) |
| 로그 보강 | setup 실패 시 `Log.getStackTraceString(e)` 를 `LiveTools` 로 남겨 다음부터 정확한 줄 확인 가능 |

### ④ 검증
- `obj(` 호출 63곳 전수 스캔 → 홀수 인자 **0건**
- `glasses-android\build-pc.cmd update voice` → **BUILD SUCCESSFUL**, v2 서명 검증 통과, `MaMa-AI V 5.41`
- `adb install -r` **Success** → `versionName=5.41`, `versionCode=181`, `lastUpdateTime=2026-12-20 20:16:09`
- 아직 미검증: 실기 음성 발화로 호출어 → Live 세션 유지 확인 (다음 확인 항목)

### ⑤ 남은 과제 (이번 회차 미포함)
- 호출어 대기 중 이름이 안 잡힌 발화의 로그 공백(`MaMaDiag: 인식문 · <raw>`) → 인식률 실측 필요
- 통화 오디오 라우팅: 안경 `SKY AI Glasses A1` HFP 연결 거부, 활성 통화 장치가 폰 스피커 → 호출어 입력이 폰 마이크로 잡힘

## ★ Android V5.40 · 음성 볼륨·미디어·앱 제어를 Live 경로에도 추가 (이중 경로 누락 회귀 수정)

2026-12-20 · 브랜치 `5.40` · `app.glasses.voice` **V5.40** · 수정 파일 `PhoneTools.java` · `Realtime.java` · `Commands.java`.

### ① 증상 — "음악 틀어줘"는 되는데 "볼륨 올려"는 안 됨
| 원인 | 근거 |
|---|---|
| 볼륨 코드가 로컬 경로에만 존재 | `Commands.handle()` 는 `Listen.java:515` 에서만 호출됨 |
| Live 도구 목록에 볼륨 없음 | `Realtime.java` `functionDeclarations` 에 `play_music`·`pause_music` 만 있었음 |
| 지시문이 "도구가 없으면 안 된다고 말하라"고 지시 | `Realtime.java:282` 문구가 볼륨까지 포함해 모델이 실행을 포기 |
| 로컬 분기에도 구멍 | "볼륨 몇이야?" → null 반환, 음소거 해제(UNMUTE) 분기 없음, 다음/이전곡은 Live 도구 없음 |

### ② 수정 — 구현은 `PhoneTools` 한 곳, 노출은 두 경로
| 위치 | 내용 |
|---|---|
| `PhoneTools.java` | `volume(ctx, action, level)` · `mediaAction(ctx, action)` · `appAction(ctx, app, action, query)` 신규 |
| `Realtime.java` | 도구 3종(`volume` · `media_control` · `app_action`) 선언 + switch 처리 + 지시문 추가 |
| `Commands.java` | 기존 볼륨 분기(186~193행)를 `PhoneTools.volume()` 호출로 교체, `mediaAction`·`appAction` 로컬 분기 추가 |

- 볼륨은 `setStreamVolume` 사용(시스템 UI 토스트가 안경 화면을 가리지 않도록 `FLAG_SHOW_UI` 제거), 결과를 "볼륨을 N퍼센트로 조절했습니다"로 음성 응답.
- Live 대화 중(`MODE_IN_COMMUNICATION`)에는 `STREAM_MUSIC` 과 `STREAM_VOICE_CALL` 을 함께 조절.
- 로그 문구 유지: `LiveTools: volume -> <0~max>/<max>`, `LiveTools: media -> <action>`, `LiveTools: app_action -> <app> <action>`, `MaMaCmd: local volume / local media_control / local app_action search`.

### ③ 앱별 제어(`app_action`)
유튜브 검색 · 카카오맵 검색 · 네이버 지도 검색 · 구글 지도 검색 · 설정(와이파이·블루투스·소리·접근성·배터리) · 문자 · 전화 · 브라우저.

### ④ 검증
- `node --test` (루트 10개 파일): **61건 통과**
- Python: `bt_bridge_test.py` **56건 OK**, `tests/test_*.py` **18건 OK**
- `glasses-android/build-pc.cmd` → **BUILD SUCCESSFUL**, APK v2 서명 검증 통과 (`빌드 파일/V5.40/MaMa-AI.apk`)
- 실기 음성 검증은 아직: `MODE_IN_COMMUNICATION` 에서 두 스트림 동시 조절이 실제로 먹는지, 삼성 뮤직의 다음곡/이전곡 키 수신 여부.

## ★ Android V5.39 · SDK 연결 로그 직행 + 촬영→썸네일 6.2배 단축 · 과거 작업 기록

2026-12-20 · SM-S926N(메인폰) · `app.glasses.voice` **V5.39 (`versionCode` 179)**.

### ① SDK 연결 로그가 안 보이던 문제 — 이제 확실히 남습니다
| 원인 | 내용 |
|---|---|
| `say()` 가드 | `say()` 는 `if (active == this) listener.status(text)` 라 **세션이 닫히거나 바뀐 뒤 호출하면 조용히 버려짐** |
| 로그 지점 1회뿐 | `SDK 연결 시작` 은 `open()` 에서 **딱 1회** — 이미 붙은 상태로 앱을 다시 열면 찍을 로그가 없음 |
| 로그 버퍼 유실 | 지난 테스트 덤프가 **195줄**뿐이라 연결 시각(16:47 이전)이 버퍼 밖으로 밀림 → 시험 전 `adb logcat -c` 필수 |

**수정**: 연결 단계 3줄을 `say()` 대신 **`Listen.logEvent()` 로 직접** 기록 → `active` 가드와 무관하게 logcat 에 남습니다.

```
17:31:48.511  SDK 연결 시작 · 78:17:D1:4A:5D:C7          ← 신규
17:31:48.525  SDK 상태 0 / 2
17:31:49.030  SDK 블루투스 연결됨
17:31:50.031  SDK 준비 완료 · ready=true · 78:17:D1:4A:5D:C7   ← 신규
17:31:50.044  SDK 알림 리스너 등록
```

### ② 촬영 → 응답이 느리던 원인과 수정 (레퍼런스 구현 값과 1:1 정렬)
근거: `reference/Alternative-HeyCyan-App-and-SDK-main` 의 `HEYCYAN_LIVE_PHOTO_REPAIR.md` · `HeyCyanThumbnailFrames.kt` 실측 규칙.

| 항목 | 이전 | 지금 (V5.39) |
|---|---|---|
| 촬영 알림(0x02) → 썸네일 요청 | 즉시 | **250ms settle** (`PHOTO_SETTLE_MS`) |
| 응답 타임아웃 | `12000` 하드코딩 2곳 | **`PHOTO_TIMEOUT_MS` 10000** |
| 재요청 횟수 | 3회 (`photoTries < 3`) | **1회 (총 2회 시도)** (`PHOTO_MAX_TRIES`) |
| JPEG 판정 | `FF D8 FF` 시작만 | **+ `FF D9` 끝마커** (잘린 JPEG 거부) |
| 실패 로그 | 앞 16B | **앞 16B + 끝 4B** (`tailHex`) |
| 세션 정리 | 조용히 close | **`기존 SDK 세션 정리 후 재연결 · <MAC>`** 로그 |
| `close()` 정리 | — | **`settlePhoto` 콜백 제거** 추가 |

### ③ 실기 결과 — 촬영 알림→썸네일 **9.3초 → 1.50초**
```
17:35:21.079  스트리밍 중지
17:35:22.544  셔터 명령 전송
17:35:29.366  안경 촬영 알림 수신
17:35:30.862  썸네일 수신 · 13313 bytes · 14패킷 · MIME image/jpeg · 384x288
              앞 16B FF D8 FF E0 …              ← JPEG 정상
17:35:30.867  사진 저장 완료
```
| 항목 | 결과 |
|---|---|
| SDK 연결 로그 3줄 | ✅ `SDK 연결 시작` → `SDK 블루투스 연결됨` → `SDK 준비 완료 · ready=true` |
| 촬영 알림 → 썸네일 | ✅ **1.50초** (직전 성공 건 9.3초 → **6.2배 단축**) |
| 총 촬영 구간 | ✅ **9.8초** (직전 11.5초) |
| 썸네일 JPEG | ✅ 13313 bytes · 14패킷 · 384×288 · `FF D8 FF E0` |
| `node --test` | ✅ **61 / 63** (실패 2건은 CDP 서버 없을 때의 `ERR: fetch failed` — 코드 무관) |
| Python 시험 | ✅ `bt_bridge_test.py` **56**, `tests/test_*.py` **18** |
| 빌드·설치 | ✅ `build-pc.cmd` → `apksigner verify` 통과 → `adb install -r` Success |

### 변경 파일 (V5.39)
- `glasses-android/app/src/main/java/app/glasses/voice/HeyCyanSdk.java` — 연결 로그 3줄 · `PHOTO_TIMEOUT_MS`/`PHOTO_MAX_TRIES`/`PHOTO_SETTLE_MS` 상수 · `isJpeg` 끝마커 · `tailHex` · `settlePhoto`
- `glasses-android/version-code.txt` — 176 → **179** (빌드가 자동 증가)

### 테스트 방법 (재현)
1. 앱을 **완전히 종료**하고 다시 실행 → 로그에 `SDK 연결 시작 · <MAC>` → `SDK 블루투스 연결됨` → `SDK 준비 완료 · ready=true` 순서로 보임
2. 스트리밍 중이어도 **촬영** 버튼 → 자동으로 `사진 촬영을 위해 스트리밍 잠시 중지` → 촬영 → `촬영 끝 · 스트리밍 다시 시작`
3. 사진 저장 위치: `Pictures/MaMa-AI/MaMa-AI_glasses_<시각>.jpg`
```powershell
$adb="C:\Users\123\AppData\Local\Android\Sdk\platform-tools\adb.exe"
& $adb -s R3CXA0PPGAK logcat -c          # ★ 시험 전 필수 (버퍼 비우기)
# ... 촬영 후 ...
& $adb -s R3CXA0PPGAK logcat -d -s MaMaDiag | Select-String "SDK |썸네일|사진 저장|촬영 알림"
```

### 당시 남은 과제 (후속 회차에서 일부 변경·검증됨)
1. **패킷 index/total 검증** — SDK `getPictureThumbnails()` 헬퍼가 내부에서 패킷 체인을 처리해 `index` 를 볼 수 없음. `0xFD` 핸들러를 직접 설치하는 방식으로 가야 가능(레퍼런스 규칙: 0번 시작 · 연속 인덱스 · total 불변).
2. **분석 6.2초** (`vision.ask()` 모델 호출) — 이번 수정과 무관하게 남음. 총 응답 약 14초.
3. **통화 오디오 HFP 거부** (`InvocationTargetException`) · `get_location` 실패.
4. `err=1` 응답 코드 해독(성공한 이번에도 남아 있음 → 치명적이지 않음은 확정).

## ★ Android V5.37 · P2P 피어 이름 로그 + 수동 선택 조기화 — **스트리밍 성공**

2026-12-20 · SM-S926N(메인폰) · `app.glasses.voice` **V5.37 (`versionCode` 177)**.

### 이번에 확인한 사실 (V5.34 되돌려 설치 후 실측)
- **폰 Wi-Fi를 켜야 P2P가 됩니다.** Wi-Fi가 꺼져 있으면 `dumpsys wifip2p` 가 `DISCOVER_PEERS processed=P2pDisabledState` 로 남고 피어는 **0건**. Wi-Fi를 켜면 `P2pEnabledState` 로 처리되고 피어가 잡힙니다.
- Wi-Fi를 켠 직후 V5.34 로 시험하니 **`안경 Wi-Fi Direct 기기 미확인 · 주변 기기 1개`** 가 찍혔습니다. 즉 피어는 보이는데 **이름 매칭(`deviceName.endsWith(BLE주소 12자리)`)에서 탈락**하고 있었습니다.
- 그 1개는 안경이 아니라 **`마의 S24+`(다른 폰)** 였습니다 (`dumpsys wifip2p` → `GO: Device: 마의 S24+`). 주변에 다른 P2P 기기가 있으면 앱이 그 이름을 알 수 없어 **영원히 매칭 실패**했습니다.
- 기본앱 `com.glasssutdio.wear` 는 `연결 해제됨` 상태였고, `DeviceBindActivity` 에서 `SKY AI Glasses A1 기기를 등록할까요?` 를 묻는 단계였습니다. 즉 **기본앱 로그인/등록이 아니라 안경 등록(바인딩)이 안 된 상태**였습니다.

### 수정 (`GlassesVideo.java` 2줄)
| 변경 | 내용 |
|---|---|
| `poll()` 피어 로그 | `안경 Wi-Fi Direct 기기 미확인 · 주변 기기 N개 [<이름>/<주소>,…]` — **피어 이름·주소를 로그에 그대로** 남겨 매칭 실패 원인을 눈으로 확인 가능 |
| `poll()` 수동 선택 | 이름 매칭 실패 시 뜨는 "안경의 Wi-Fi Direct 기기만 선택하세요" 다이얼로그를 **12초 → 6초** 로 앞당김 |

### 실기 결과 (V5.37 · SM-S926N)
```
13:25:25.749 안경 영상 요청 · Wi-Fi Direct 기기 검색 중
13:25:29.449 안경 영상 제어 응답 type=1 err=1
13:25:33.803 Wi-Fi Direct 검색 결과 없음 · 재검색 1
13:25:35.817 안경 Wi-Fi 연결 중 · 휴대폰의 연결 요청을 확인하세요   ← 연결 요청이 떴고
13:25:40.594 안경 영상 주소 수신                                  ← 주소를 받았고
13:25:40.824 안경 Wi-Fi 연결됨 · 영상 주소 확인 중
13:25:42.156 안경 영상 첫 프레임 1600×1200                        ← ★ 영상 수신 성공
13:25:42.163 안경 영상 수신 중 · Gemini Live 대화에서 장면을 질문하세요
```
| 항목 | 결과 |
|---|---|
| 스트리밍 | ✅ **성공** — `안경 영상 주소 수신` → `첫 프레임 1600×1200` |
| 피어 이름 로그 | ✅ 새 로그 형식으로 피어 이름·주소가 남음 |
| 수동 선택 다이얼로그 | ✅ 6초 뒤 표시 |
| V5.34 되돌리기 | ✅ `install -r -d` 로 174 설치 → 5.34 확인 (다운그레이드 정상) |

### 테스트 방법 (재현)
1. 폰 **Wi-Fi를 켠다** (LTE만으로는 안 됩니다 — 영상은 Wi-Fi Direct 직결)
2. 안경 전원을 껐다 켜고 **다른 폰(Y30)의 블루투스/앱 종료**
3. 홈 → 카메라 `안경 카메라` → **스트리밍 시작**
4. 6초 안에 **"안경의 Wi-Fi Direct 기기만 선택하세요"** 가 뜨면 안경 항목을 탭
5. 로그 확인
```powershell
$adb="C:\Users\123\AppData\Local\Android\Sdk\platform-tools\adb.exe"
& $adb -s R3CXA0PPGAK logcat -d -s MaMaDiag | Select-String "Wi-Fi Direct|안경 영상" | Select-Object -Last 20
```

### 남은 것
1. **이름 매칭 실패의 근본 수정** — 안경의 P2P `deviceName` 이 BLE 주소로 끝나지 않으면 지금 로직은 매칭을 못 합니다. 이번엔 수동 선택으로 통과했지만, **안경을 자동으로 고르는 규칙**(예: 안경이 알려준 P2P MAC 저장)이 필요합니다.
2. 안경 등록(바인딩) — 기본앱에서 `SKY AI Glasses A1` 등록을 마치면 `err=1` 응답이 사라지는지 확인 필요.
3. `err=1` 응답 코드 해독.

## ★ Android V5.36 · Wi-Fi가 꺼져 있으면 스트리밍이 시작조차 못 하던 문제 수정

2026-12-20 · SM-S926N(메인폰) · `app.glasses.voice` **V5.36 (`versionCode` 176)**.

### 원인
- `GlassesVideo.open()` 이 `WifiManager.isWifiEnabled()` 가 false면 **"휴대폰 Wi-Fi를 켜고 다시 시작하세요"로 즉시 종료**했습니다. Wi-Fi를 켜지도 않고 포기 → P2P 검색이 한 번도 시작되지 않음.
- `setWifiEnabled(true)` 는 **Android 13+ 에서 앱에 허용되지 않습니다** — 실기 로그 `WifiService: setWifiEnabled not allowed for uid=10478`.
- LTE가 켜져 있어도 무관합니다. 안경 영상은 **폰↔안경 직결 Wi-Fi Direct(P2P)** 로만 흐르고 LTE를 쓰지 않습니다.

### 수정 (`GlassesVideo.java`)
| 변경 | 내용 |
|---|---|
| `open()` | Wi-Fi가 꺼져 있으면 **1초 간격으로 다시 확인**하며 스스로 기다림(즉시 포기 안 함). 3초 뒤에도 꺼져 있으면 `Settings.Panel.ACTION_WIFI` 패널을 열어 사용자에게 켜 달라고 요청 |
| `openWifiPanel()` | 패널(실패 시 `ACTION_WIFI_SETTINGS`)을 열고 `휴대폰 Wi-Fi를 켜 주세요 · 켜지면 자동으로 다시 연결합니다` 안내 |
| Wi-Fi 켜짐 감지 | 패널을 열어둔 상태였다면 앱으로 **자동 복귀**(`FLAG_ACTIVITY_REORDER_TO_FRONT`) 후 검색 재개. 최대 90초 대기 후 실패 처리 |

### 실기 결과 (SM-S926N)
| 항목 | 결과 |
|---|---|
| Wi-Fi 꺼진 상태에서 스트리밍 시작 | ✅ 로그 `휴대폰 Wi-Fi를 켜는 중 · Wi-Fi Direct 검색을 준비합니다` → 패널 표시 |
| Wi-Fi 켠 뒤 P2P | ✅ `mDiscoveryStarted true` (P2P 살아남) |
| P2P 검색 결과 | ⚠️ **0건 유지** — `Wi-Fi Direct 검색 결과 없음 · 재검색 N`, `dumpsys wifip2p` 피어 목록 비어 있음 |
| 안경 제어 응답 | ⚠️ 계속 `err=1` (안경이 Wi-Fi Direct 광고를 안 하는 상태로 추정) |

### 남은 것 (다음 회차)
1. **P2P 검색 0건** — Wi-Fi가 켜져 있고 `mDiscoveryStarted true` 인데도 안경이 안 잡힘. 안경이 **다른 폰(Y30)에 물려 있거나** 이전 P2P 그룹이 안 풀린 상태로 의심 → 안경 전원 재시작·다른 폰 연결 해제 후 재시험 필요.
2. `err=1` 응답 코드 해독 로그 추가.
3. 검색 실패 시 STA를 잠깐 끊고 P2P 스캔하는 폴백.
4. **빌드 주의**: F: 드라이브 여유가 0.17GB까지 줄어 `build.gradle` 의 APK 복사 단계가 `not enough space` 로 실패했습니다. `version-code.txt` 는 수동으로 맞췄습니다(175→176).

## ★ Android V5.34 · 안경 카메라 선택 보존(폴백이 선택을 덮어쓰던 문제) + 기기 탭 카메라 목록 통일 (최신)

2026-12-20 · SM-G977N · `app.glasses.voice` **V5.34 (`versionCode` 174)**.
**“안경 카메라를 골랐는데 휴대폰 카메라가 열린다”의 원인을 잡아 저장된 선택을 지키게 했다.**

### ★ 원인 (실측)

| 증상 | 원인 |
|---|---|
| 안경 카메라를 골랐는데 폰 카메라가 열림 | `camera.js` `camFallback()` 이 안경 영상 종료·시간 초과·실패 문구(`streamStatus`)를 받으면 **`pickCam()` 을 불러 저장된 선택을 폰 카메라로 덮어썼다**. `glasses()` 는 `id==='native:glasses'` 만 보므로 한 번 덮이면 앱을 껐다 켜도 폰 카메라로 시작했다 |
| 기기 탭 카메라 목록에 ‘안경 카메라’ 가 없음 | `dashboard.js` `pick()` 이 `mediaList`(=`enumerateDevices()`)만 쓰고 `Cam.cameras()` 의 `native:glasses` 를 몰랐다 → 홈은 정상, 기기 탭만 `안경 카메라 · 지금 연결 안 됨` 으로 거짓 표시 |

### ★ 수정 (2파일)

| 파일 | 변경 |
|---|---|
| `camera.js` | `fbId`(임시 폴백 카메라) 추가. `camFallback()` 은 `pickCam()` 대신 **`fbId` 만 설정**(저장된 `id`·localStorage 보존). `openCam()` 은 `want=fbId||id` 로 열고, `fbId` 일 때는 열린 카메라 id 를 저장하지 않는다. `startPreview()` 는 `glasses()&&!fbId` 일 때만 안경 분기, `stopPreview()`·`pickCam()` 은 `fbId` 초기화 |
| `dashboard.js` | `pick()` 의 `videoinput` 목록에 `native:glasses`(안경 카메라)를 홈과 같은 순서로 추가 |

### ★ 테스트 방식 (실기, CDP)

1. `build-pc.cmd update` → V5.34 설치
2. 홈에서 카메라를 **안경 카메라**로 선택(`localStorage['glasses.cam.v1']` = `native:glasses`)
3. 안경 스트리밍 시작 → 안경 영상 확인
4. CDP로 종료 문구를 흘려 폴백을 유도: `Cam.streamStatus(false,'안경 영상 종료 · 테스트')`
5. `Cam.current()` 가 **`native:glasses` 그대로**인지, `localStorage` 값이 안 바뀌었는지 확인
6. `#cam-live.srcObject` 트랙이 폰 카메라(`camera 1, facing front`)로 열렸는지 확인
7. 기기 탭 → `#role-cam`·`#role-cam2` 에 **안경 카메라**가 들어왔는지 확인

```powershell
node cdp-eval.cjs "(async()=>{Cam.streamStatus(false,'안경 영상 종료 · 테스트');await new Promise(r=>setTimeout(r,2500));const v=document.querySelector('#cam-live');const t=v&&v.srcObject&&v.srcObject.getVideoTracks()[0];return JSON.stringify({cam:Cam.current(),saved:localStorage.getItem('glasses.cam.v1'),phoneTrack:t?t.label:null})})()"
```

### ★ 실기 결과 (V5.34)

| 항목 | 결과 |
|---|---|
| 폴백 후 저장된 선택 | ✅ `{"id":"native:glasses","label":"안경 카메라"}` 유지 |
| 폴백 시 실제 열린 카메라 | ✅ `camera 1, facing front` (폰 카메라, 임시) |
| 폴백 후 문구 | ✅ `스트리밍 중 · 안경 카메라` (선택은 그대로) |
| 기기 탭 카메라 목록 | ✅ `기본 카메라 / 안경 카메라 / 카메라 4개` |
| 기기 탭 예비 카메라 | ✅ `기본 카메라(휴대폰) / 안경 카메라 / 카메라 4개` |
| 안경 배터리 표시 | ✅ `SKY AI Glasses A1 · 57% (BLE 12:37)` |
| Node 회귀 | ✅ 루트 테스트 61 pass / 0 fail |

### ★ 남은 것

- 폴백으로 폰 카메라가 열린 뒤 **안경이 복구되면 자동으로 안경으로 되돌리는 타이머**는 아직 없다(사용자가 다시 스트리밍을 시작해야 한다)
- 실발화 “마마야, 스트리밍 켜줘” 시험은 아직 미실시(정규식·진입점만 검증)
- `BOOT_COMPLETED` 부팅 자동 시작은 미적용

## ★ Android V5.33 · 카메라 목록 자동 채움 + 음성 스트리밍 + 안경 배터리 표시 (최신)

2026-12-20 · SM-G977N · `app.glasses.voice` **V5.33 (`versionCode` 173)**.
**기기 탭의 카메라 목록이 비어 보이던 문제, 음성으로 스트리밍을 못 켜던 문제, 안경 배터리가 안 뜨던 문제를 한 번에 정리했다.**

### ★ 원인 (실측)

| 증상 | 원인 |
|---|---|
| 기기 탭 예비 카메라에 아무것도 없음 | Android WebView 는 캡처를 한 번도 열지 않으면 `enumerateDevices()` 의 `label`·`deviceId` 를 빈 값으로 준다. 첫 진입이 `loadMedia(false)` 라 4개 카메라가 필터(`d.deviceId && d.label`)에서 전부 걸러졌다. “장치 목록 읽기”를 누르면 정상 4개가 나왔다 |
| 예비 카메라 첫 항목이 “사용 안 함” | 실제 `camera.js` 동작은 빈 값 = 폰 기본 카메라인데 라벨만 거짓이었다 |
| 안경 배터리가 “기기 잔량 정보 대기” | `HeyCyanSdk` 0x05 알림으로 값(68%·65%…)은 오는데 `say()` 로그만 찍고 저장하지 않았다. `BatteryMonitor` 는 GATT 0x180F 만 읽고, 클래식으로 잡힌 안경은 조회를 건너뛴다 |
| 음성으로 스트리밍 시작 불가 | 시작 경로가 JS(`MyAI.glassesStream`) 전용이었다 |

### ★ 수정 (5파일)

| 파일 | 내용 |
|---|---|
| `dashboard.js` | `loadMedia(!mediaList.length&&!!Phone)` — 폰에서 목록이 비었을 때만 권한을 열어 label 채움. 예비 카메라 첫 항목 `사용 안 함` → **`기본 카메라(휴대폰)`** |
| `BatteryMonitor.java` | `sdkReport(address,value)` 추가 — SDK 알림 잔량을 `remember()` 로 저장 |
| `HeyCyanSdk.java` | 0x05 수신 시 `Main.glassesBattery(address(), data[7]&0xff)` 호출 |
| `Main.java` | `glassesBattery()`, **`streamVoice(boolean)`** 정적 진입점 추가 (로컬·Live 공용) |
| `Commands.java` | 로컬 음성 분기 — `스트리밍`, `(영상\|안경카메라\|안경화면)+(켜\|틀어\|시작\|보여\|꺼\|끄\|중지\|정지\|종료\|멈춰)`. 로그 `MaMaCmd: local stream -> on/off` |
| `Realtime.java` | 도구 `start_stream` / `stop_stream` 선언 + 디스패치 + systemInstruction 한 문장 |

### ★ 테스트 방식 (실기)

1. `cd glasses-android` → `build-pc.cmd update` (V5.33 설치)
2. 앱 실행 → **기기** 탭 → 첫 진입에서 `카메라`·`예비 카메라`에 **카메라 4개**가 뜨는지 확인 (예비 첫 항목은 `기본 카메라(휴대폰)`)
3. 안경을 BLE 로 붙이고 30~60초 기다림 → 기기 목록의 안경 항목이 `BLE HH:mm` + `battery: 61` 로 바뀌는지 확인
4. 음성: **“마마야, 스트리밍 켜줘”** / **“영상 켜줘”** → `streaming=true`, `안경 영상 첫 프레임`
5. 음성 끄기: **“스트리밍 꺼줘”** / **“영상 멈춰”**
6. 로그: `adb logcat -d -s MaMaDiag | Select-String "안경 배터리"`, `adb logcat -d | Select-String "MaMaCmd.*stream"`

### ★ 실기 결과

| 확인 | 결과 |
|---|---|
| 카메라 목록 (새로고침 후 첫 진입) | ✅ `camera 0~3` 4개 + `안경 카메라` |
| 예비 카메라 | ✅ `기본 카메라(휴대폰)` + 카메라 4개 |
| 마이크 | ✅ `휴대폰 마이크`, `Y30` (중복 없음) |
| 안경 배터리 | ✅ `battery: 61`, `batteryInfo: "BLE 12:18"` (logcat `안경 배터리 62% → 61%`) |
| 스트리밍 | ✅ `streaming=true` · `안경 영상 첫 프레임 1600×1200` · `안경 RTSP 재생 시작` |
| 음성 분기 정규식 | ✅ 12개 문장 검증 (`영상켜줘`=ON, `영상멈춰`=OFF, `날씨`·`사진찍어줘`·`음악틀어줘`=no match) |

### ★ 아직 확인 못 한 것

- **실제 발화로** `스트리밍 켜줘` 를 넣은 시험은 아직이다(정규식·정적 진입점만 확인). 호출어 인식 후 발화 시험 필요
- Live 경로(`start_stream`) 실발화 시험
- Y30 이 통화를 잡고 안경이 미디어를 잡는 조합에서의 배터리·스트리밍 동시 확인

---

## ★ Android V5.32 · HFP 1대 원칙 + 목록 중복 제거 + 백그라운드 재연결

2026-12-20 · SM-G977N · `app.glasses.voice` **V5.32 (`versionCode` 172)**.
**"스피커에 나오면 마이크에 안 나오고, 마이크에 나오면 스피커에 안 나오고"(목록 엇갈림)의 원인을 잡고, Y30 이 계속 끊기던 문제를 고쳤다.**

### ★ 원인 (실측 로그)

```
11:19:18.771 HeadsetService: Reach to max size, disconnect 7817D1_7   ← 안경
11:19:18.771 HeadsetService: disconnect: device=7817D1_7, uid/pid=10320/21347   ← pid 21347 = 우리 앱
11:19:18.880 HeadsetService: Reach to max size, disconnect C434E5_5   ← Y30
```

- **Android 는 HFP(통화) 연결을 한 번에 1대만 유지한다.** (공식 문서: *"Android only supports one connected Bluetooth Headset at a time"*)
- 그런데 `audioConnect()` 가 본딩된 **모든 기기(Staria·Y30·안경)에 매 주기 HFP connect** 를 걸어서, 하나가 붙으면 삼성 `HeadsetService` 가 **"Reach to max size, disconnect" 로 기존 연결을 끊었다.**
  → `Reach to max size` **6건** = 우리 앱의 `disconnect` **6건** (숫자 일치). 연결 자체가 계속 뒤집혔다.
- 목록이 엇갈린 나머지 원인 3가지:
  1. 같은 기기가 **두 번** 나옴 — `getAvailableCommunicationDevices()`(SCO) 와 `GET_DEVICES_OUTPUTS`(A2DP) 를 둘 다 훑어서 Y30 이 `204`, `207` 두 줄, `BUILTIN_MIC` 도 `11`, `13` 두 줄.
  2. 장치 id 가 재연결마다 새로 발급(`198→210→219`) → 화면 선택이 수시로 풀림.
  3. **`onPause()` 에서 `batteries.stop()`** → 앱이 뒤로 가면 재연결을 아예 안 함(로그가 11:20:46 에 멈춰 Y30 이 5분 넘게 안 돌아옴).
- UI 버그 1건: `android-ui.js:172` 의 `#wake-mic` 라벨이 "선택한 마이크"인데 **`state.devices`(스피커 목록)** 를 봤다.

### ★ 수정 (3파일, 최소)

| 파일 | 내용 |
|---|---|
| `BatteryMonitor.java` | **HFP connect 는 한 번에 1대에만.** 1순위 = 사용자가 고른 기기(`preferred`), 2순위 = 통화가 비어 있을 때 오디오가 전혀 안 붙은 기기 1대. A2DP 는 기존대로 모두. `headsetNow`/`a2dpNow` 를 분리해 계산 |
| `Main.java` | ① 스피커 목록 **이름 중복 제거** ② `BUILTIN_MIC` 한 개만 + 마이크 이름 중복 제거 ③ `onPause()` 에서 `batteries.stop()` 제거 → **60초 폴이 백그라운드에서도 계속** |
| `android-ui.js` | `#wake-mic` 라벨이 `state.mics` / `state.micDevice` 를 보게 수정 |

### ★ 테스트 방식 (실기, 이 순서)

1. `cd glasses-android; .\build-pc.cmd update` → `BUILD SUCCESSFUL` + `Verified using v2 scheme: true` + `Streamed Install Success`
2. `adb shell dumpsys package app.glasses.voice | Select-String versionName` 으로 버전 확인
3. **블루투스만** 껐다 켜기 (폰 전원 재부팅 아님):
   ```powershell
   & $adb logcat -c
   & $adb shell svc bluetooth disable ; Start-Sleep 8 ; & $adb shell svc bluetooth enable
   ```
   ⚠️ `cmd bluetooth_manager` 는 이 폰에서 `No shell command implementation.` 로 실패한다 — **`svc bluetooth` 를 쓴다.**
4. 앱 실행: `adb shell monkey -p app.glasses.voice -c android.intent.category.LAUNCHER 1` → 45초 대기
5. `adb logcat -d -s MaMaDiag | Select-String "오디오"` → `통화 오디오 연결 요청 · <이름>` 이 **한 기기에만** 나오는지 확인
6. `adb shell dumpsys bluetooth_manager | Select-String "mActiveDevice"` → Headset·A2dp 활성 장치 확인
7. 앱 목록(CDP): `adb forward tcp:9222 localabstract:webview_devtools_remote_<pid>` 후
   `node cdp-eval.cjs "(function(){var s=JSON.parse(MyAI.snapshot());return s.devices.map(d=>d.id+':'+d.name).join(', ')+' | '+s.mics.map(d=>d.id+':'+d.name).join(', ')})()"`
8. 스트리밍: `node cdp-eval.cjs "MyAI.glassesStream(true),'on'"` → 40초 뒤 `MyAI.glassesStreaming()`
9. 촬영: `node cdp-eval.cjs "MyAI.glassesCapture(),'shot'"` → `adb logcat -d -s MaMaDiag | Select-Object -Last 25`
10. 끊김 재발 확인: `adb logcat -d | Select-String "Reach to max size" | Measure-Object` → **0건**이어야 정상

### ★ 실기 결과 (2026-12-20 11:35~11:41)

| 확인 | 결과 |
|---|---|
| 블루투스 OFF/ON 후 앱 목록 | ✅ `devices: 3:휴대폰 스피커, 252:Y30, 249:SKY AI Glasses A1` / `mics: 11:휴대폰 마이크, 253:Y30` — **중복 0건** |
| Y30 자동 재연결 | ✅ `(Connected) C4:34:E5:F8:DA:45 Y30` · `mActiveDevice` Y30+안경 |
| `Reach to max size` | ✅ **0건** (수정 전 6건) |
| Y30 선택 상태 **스트리밍** | ✅ `streaming=true` · `안경 영상 첫 프레임 1600×1200` · `안경 RTSP 재생 시작` |
| Y30 선택 상태 **촬영** | ✅ `썸네일 수신 · 15699 bytes · 16패킷 · image/jpeg · 384x288` → `Pictures/MaMa-AI/MaMa-AI_glasses_1797734349419.jpg` (실파일 15699B 확인) |
| 백그라운드 재연결 | ✅ 11:40:34 폴 로그 계속 (`미디어 오디오 연결 요청 · Y30`) |
| 연결 유지 | ✅ 2분 이상 Y30·안경 동시 `(Connected)` 유지 |

### ★ 아직 확인 못 한 것

- 이어폰을 **실제로 끄거나 배터리를 소진**시켜 `Listen.failoverRoute` / `Main.lowBattery` 자동 전환이 동작하는지 (코드상 존재, 실기 미시험)
- `BOOT_COMPLETED` 리시버가 없어 **폰 전원 재부팅 후에는 앱을 한 번 열어야** 자동 연결 로직이 돈다
- HFP 활성 장치가 **Y30 ↔ 안경** 사이에서 바뀔 수 있음(1대 원칙 때문에 발생, 끊김은 아님)

---

## ★ Android V5.25~V5.31 · 안경 오디오 자동 연결 + 무선이어폰 목록

2026-12-20 · SM-G977N · `app.glasses.voice` **V5.31 (`versionCode` 171)**.
**"이미 페어링된 안경인데 왜 오디오(HFP/A2DP)가 자동으로 안 붙나" + "무선이어폰이 앱 목록에 안 나온다"를 고쳤고, 무선이어폰 + 안경 카메라 조합을 실기로 확인했다.**

### ★ 원인

- 안경이 BLE(제어·사진)로만 붙고 **클래식 오디오 프로파일(HFP/A2DP)은 아무도 connect()를 걸지 않았다.**
  앱 코드에 `BluetoothHeadset/A2dp.connect()` 호출이 **0건**이었고(`BatteryMonitor`는 `getProfileProxy` 조회만), 안드로이드는 본딩만으로 자동 재연결하지 않는다.
  → 그래서 **블루투스 설정 화면을 열어야만** 설정 앱이 대신 붙여줬다(`HeadsetService connect: uid/pid=1000/28245`).
- 앱의 통화 장치 목록은 `getAvailableCommunicationDevices()`만 읽는다. **A2DP로만 붙은 무선이어폰(Y30 등)은 이 목록에 없어서** 앱 화면에 안 떴다.

### ★ 수정

- `BatteryMonitor.audioConnect()` 추가: **본딩된 기기 중 오디오 프로파일이 안 붙은 모든 기기**에 `BluetoothHeadset.connect()`·`BluetoothA2dp.connect()`를 리플렉션으로 호출(숨김 API라 `getMethod("connect")`).
  **기기 이름·제품을 하드코딩하지 않는다** — 어떤 기기를 연결하든 동작한다. 실패할수록 간격을 늘린다(20초→40초→…→최대 5분).
- `Main.java`: `refresh()`에서 `batteries.audioConnect(bluetooth,picked)` 호출. 사용자가 고른 장치가 끊겼을 때를 대비해 붙어 있는 다른 장치를 **`backupKey`로 기억**.
- `Main.java`: `GET_DEVICES_OUTPUTS`의 **A2DP·BLE 스피커 출력도 장치 목록에 추가**(통화 후보에 없는 이어폰을 고를 수 있게). `case "route"`에서 그런 장치도 `userRouteKey`로 저장.
- 진단 로그 추가(태그 `MaMaDiag`): `통화 오디오 연결 요청/거부 · <이름>`, `미디어 오디오 연결 요청/거부 · <이름>`, `오디오 프로파일 없음 · <통화|미디어>`, `오디오 연결 요청 실패 · <tag> · <예외>`.

### ★ 테스트 방식 (실기 · USB)

1. 빌드·설치: `cd glasses-android; cmd /c "build-pc.cmd update"` → `Verified using v2 scheme: true` + `Performing Streamed Install / Success` 확인.
2. 설치 확인:
   `adb shell dumpsys package app.glasses.voice | Select-String "versionCode|versionName|lastUpdateTime"`
3. 앱 실행: `adb shell monkey -p app.glasses.voice -c android.intent.category.LAUNCHER 1` → 14초 대기.
4. **블루투스만 껐다 켜기**(전원 재부팅 대신):
   `adb shell svc bluetooth disable` → 8초 → `adb shell svc bluetooth enable` → 45초 대기.
   (참고: `cmd bluetooth_manager disable`는 이 폰에서 `No shell command implementation.`으로 실패한다 — `svc bluetooth`를 쓴다.)
5. 결과 확인:
   - `adb logcat -d -s MaMaDiag | Select-String "오디오"` → `통화/미디어 오디오 연결 요청 · <이름>`
   - `adb shell dumpsys bluetooth_manager | Select-String "mActiveDevice"` → HeadsetService·A2dpService 둘 다 대상 주소
   - `adb shell dumpsys bluetooth_manager | Select-String "Bonded devices" -Context 0,5` → `(Connected)` 표시
6. 앱 화면의 장치 목록을 CDP로 확인(USB 포워딩 필요):
   `adb forward tcp:9222 localabstract:webview_devtools_remote_<pid>` →
   `node cdp-capture-test.cjs http://127.0.0.1:9222 eval "(()=>{const s=JSON.parse(MyAI.snapshot());return JSON.stringify({devices:s.devices,mics:s.mics,device:s.device,micDevice:s.micDevice});})()"`
7. 장치 선택: `MyAI.post(JSON.stringify({action:'route',device:<id>,mic:<id>,backup:-1}))`
8. 안경 촬영: `node cdp-capture-test.cjs http://127.0.0.1:9222 capture-only` → `MaMaDiag`에서 `썸네일 수신 · N패킷` / `사진 저장 완료` 확인.

### ★ 이번 실기 결과 (V5.31 · 블루투스만 껐다 켜기)

- **성공**: 무선이어폰 Y30이 앱 목록에 나온다 — `devices: 휴대폰 스피커 · Y30`, `mics: 휴대폰 마이크 · Y30`.
- **성공**: 앱이 스스로 연결을 걸었다 — `통화/미디어 오디오 연결 요청 · Staria / Y30 / SKY AI Glasses A1` → `Bonded devices`에 Y30 `(Connected)`.
- **성공(핵심)**: **Y30을 마이크/스피커로 선택한 상태에서 안경 촬영 성공** — `썸네일 수신 · 15739 bytes · 16패킷` → `사진 저장 완료 · Pictures/MaMa-AI/MaMa-AI_glasses_1797732528718.jpg`. 즉 **무선이어폰(소리) + 안경(카메라)** 조합이 동작한다.
- **미해결**: `mActiveDevice`가 Y30과 안경 사이를 오간다(11:05 Y30 → 11:07 안경). 여러 기기가 HFP 활성 자리를 다투는 현상.
- **미해결**: 앱이 부팅 시 자동으로 뜨지 않는다(`AndroidManifest.xml`에 `BOOT_COMPLETED` 리시버 없음). 전원 재부팅 후에는 앱을 한 번 열어야 자동 연결 로직이 돈다.
- **미확인**: 이어폰 끊김 시 자동 전환(기존 `Listen.failoverRoute` / `Main.lowBattery`)의 실기 동작.

## ★ Android V5.20 · API 키 401 재발 방지

2026-12-19 · SM-G977N · `app.glasses.voice` V5.20 (`versionCode` 160). **"새로 설치하면 키를 못 쓴다"의 원인을 확정하고 재발 방지 코드를 넣었다.**

### ★ 무슨 일이 있었나 (원인)

- 증상: 폰에서 **연결 시험**을 누르면 `401 API key not valid` / `reason: ACCESS_TOKEN_TYPE_UNSUPPORTED`.
- 키·모델·앱 버전은 **모두 정상**이었다. V5.16과 V5.20 dex의 인증 헤더 문자열이 완전히 동일(`x-goog-api-key` 2, `Authorization` 4, `Bearer ` 1)했고, 같은 키로 `x-goog-api-key` 호출 시 200·"서울"이 왔다.
- 진짜 원인은 **폰에 들어간 키 문자열이 깨진 것**. 실험으로 재현 확인: 키 끝 3자를 자르거나 **중간에 공백 1개**를 넣으면 정확히 같은 401 사유가 나온다. 키보드·붙여넣기로 **줄바꿈/공백/제로폭 문자가 키 중간에 섞여** 들어갔다.
- 기존 코드는 `.trim()`만 했다. `trim()`은 **앞뒤** 공백만 지우고 **중간**의 개행·공백·제로폭 문자는 남긴다. → 그래서 폰에서 붙여넣으면 401, 깨끗한 문자열을 주입하면 성공했던 것.
- 성공해야만 `Keys.save()`가 실행되므로, 401이 한 번도 안 뚫리면 폰 `shared_prefs/Main.xml`에 `key.1`이 **저장되지 않는다**(= "키를 못 쓴다"로 보임).

### ★ 재발 방지 수정 (3중 방어)

- `ai.js` — `cleanKey()` 추가: 키에서 공백·줄바꿈·탭·제로폭(`\u200B-\u200D`, `\uFEFF`)을 **전부 제거**하고, `requestFor()`와 PC 연결 시험 경로에서 사용.
- `android-ui.js` — 폰 설정 화면 `#secret` 값도 같은 규칙으로 정규화한 뒤 전송.
- `Main.java` — `clean()` 추가: `test()`에서 `model`·`key`를 받는 즉시 정규화(네이티브 쪽 마지막 방어).
- 회귀 시험 `ai.test.cjs` 추가: `' AQ.abc\u200Bdef\n ghi\tjkl \r\n'` → `AQ.abcdefghijkl` 로 정리되는지, 공백뿐인 키는 거부되는지 검사.

### ★ 이런 일이 또 생기면 이렇게 하라

1. 폰에서 **설정 → AI → 연결 시험**을 누르고 `adb logcat -d -s PhoneSetup` 으로 결과를 본다.
2. `401` + `ACCESS_TOKEN_TYPE_UNSUPPORTED` → **키 문자열이 깨진 것**. 키를 다시 복사해 **한 줄로** 붙여넣고 재시험. (키 종류·모델·앱 버전 문제가 아니다.)
3. `401` + `API_KEY_SERVICE_BLOCKED` → 키를 `Authorization: Bearer`로 보낸 경우. Gemini는 **`x-goog-api-key`** 헤더를 써야 한다.
4. `403` → 키가 비었거나 권한 문제. `404` → 모델 ID 확인. `429` → 한도/빈도.
5. 성공하면 `shared_prefs/Main.xml`에 `key.1`·`model.1`이 생긴다. 없으면 **한 번도 성공하지 못한 것**이다.
6. PC에서 빠른 확인(값 노출 없이): `x-goog-api-key`로 `generativelanguage.googleapis.com/v1beta/models` 호출 → 200이면 키는 정상.
7. 키를 **새로 발급**받았는데도 401이면 AI Studio 키 형식이 `AIza…` → `AQ.`로 바뀐 시기일 수 있다. 둘 다 `x-goog-api-key`에서 동작한다.

### 검증 결과

- 실기(SM-G977N, USB)에서 정상 키 주입 → 연결 시험 **`응답 확인 · 서울 · 키 저장됨`**, `configured:true`, `key.1` 저장 확인.
- **V5.21 빌드·설치 완료**: `BUILD SUCCESSFUL`, v2 서명 검증 통과, `adb install -r` Success, `versionCode` 161 / `versionName` 5.21, 보관 `빌드 파일/V5.21/MaMa-AI.apk`.
- **V5.21에서 일부러 깨진 키(중간에 개행+공백 삽입, 54자)로 재시험 → `응답 확인 · 서울 · 키 저장됨`**. 수정 전이라면 401이 났을 값이다. 키 정규화가 실기에서 동작함을 확인.
- Node `node --test` **61건 통과**(기존 60 + 키 정규화 1), Python `bt_bridge_test.py` 56건·`tests/test_*.py` 18건 통과.
- 업데이트 후에도 `key.1`·`model.1`이 유지되었다(덮어쓰기 설치라 키를 다시 넣지 않아도 된다).

### 아직 확인 못 한 것

- 23:04:19에 401 로그가 한 번 더 찍혔으나 이후 재시험에서 재현되지 않았다. 재발 시 `PhoneSetup` 로그에 키 길이만 남기는 보강이 필요하다.
- 키 정규화 수정은 V5.21로 빌드·설치해 실기 검증까지 마쳤다.

## Android V5.10 · 호출어 대기와 음성 종료 안정화 (최신)

2026-12-19 · SM-G977N · `app.glasses.voice` V5.10 (`versionCode` 150). V5.9(149)에서 서비스와 UI를 먼저 검증하고 V5.10에서 로컬 명령과 Live 종료 문법을 분리했다. 두 APK는 각각 `빌드 파일/V5.9`, `빌드 파일/V5.10`에 보관했다.

### 사용 방법과 바뀐 동작

- 자동 대기는 첫 마이크 입력을 받은 뒤 ‘호출 대기’로 표시한다. 설정한 Live 이름(기본 ‘마마야’)과 로컬 이름(기본 ‘비서야’)을 구분한다. 호출 전에는 로컬 인식기를 사용한다. 자동 대기의 1시간 강제 종료를 해제했으므로 사용을 마치면 화면에서 **음성 종료** 또는 알림의 **중지**를 누른다.
- 이름의 신뢰도만 평가한다. 평균 0.55 이상이면 인정한다. 평균 0.40 이상 0.55 미만이면 이름에 포함된 단어의 최고 점수가 0.70 이상이거나 3초 안에 같은 후보가 반복돼야 한다. 승인 후 반복 기록은 비운다.
- **라이브 종료**는 실시간 대화를 끝내고 로컬 호출 대기로 돌아간다. 단독 ‘들어가’는 Gemini 전사와 도구 경로에서 처리하며 제한 문법의 단독 판정은 음악 오인식을 피하려고 제외한다. **읽기 중지**는 폰과 로컬 비서의 합성 음성을 멈춘다. **음성 종료**는 읽기와 음성 서비스 모두에 중지를 요청한다.
- 음악 정지는 재생 재개 예약을 해제한 뒤 일시정지를 요청한다. 앱 닫기는 홈 이동을 요청하며 앱을 강제 종료하지 않는다. 앱·지도 실행 요청과 실제 완료를 구분하고 백그라운드에서 앱을 열 때는 필요한 경우 알림을 안내한다. Gemini에는 pause_music과 go_home을 등록했다. GPT에는 지원하지 않는 동작의 성공을 주장하지 않도록 지시했다.
- 음성 진단 80건을 일반 진단 120건과 분리해 보관한다. 호출 승인·거절 시 이름 점수를 남기며 추가한 음성 기록에 원음은 저장하지 않는다. 진단 지우기로 함께 삭제된다.
- 안경 카메라 중복 요청을 차단하고 기존 BLE 모의 시험을 실제 Android 브리지 호출 방식으로 갱신했다.

### 검증 결과

- V5.10 빌드·v2 서명 확인·USB 덮어쓰기 설치·앱 시작 성공. 폰과 보관 APK의 SHA-256 일치. Node 67건, Windows Python 56건과 18건, Java StopWordTest 통과.
- 폰에서 V5.10 APK의 Vosk와 StopWord에 16kHz PCM 18개를 직접 입력했다. 호출 후보 9건, 중지 문구 4건, 대화 종료와 구분해야 하는 문구 5건이 예상한 범주로 판정됐다. ‘라이브 중지하지 마’는 ‘라이브 중지 알람’으로 전사됐으나 종료되지 않았다. 이 시험은 마이크와 네트워크를 거치지 않는다.
- V5.9에서 모델 로딩 중 종료와 대기 후 재시작을 확인했다. V5.10에서 폰 마이크 대기 중 streaming=false, 종료 요청 후 서비스 해제와 버튼 복귀를 확인했다. V5.9의 음성 기록은 V5.10 업데이트 뒤에도 남았다.

- V5.10 화면 꺼짐 20초 시험에서 전경 서비스와 대기용 잠금이 유지됐다. 화면 복귀 후에도 호출 대기 중이었고 종료 요청부터 서비스 해제까지 596ms가 걸렸다.

### 아직 확인 못 한 것

- 폰 자체 스피커와 PC 스피커로 각각 재생한 ‘비서야 몇 시야’는 폰 마이크 경로에서 호출 승인 기록이 없었다. 원인은 미확정이다. 실제 사용자 발화, 안경·이어폰 착용 및 소음 환경의 인식률은 별도 확인이 필요하다.
- 안경은 충전 중이었다. 장시간 대기 전력, 1시간 이후 대기, 실시간 서버 왕복, 실제 음악·지도·다른 앱 전환과 합성 음성의 청각적 중지는 미검증이다.

## Android V5.8 · 안경 카메라·실시간 스트리밍·자동 전환

**현재 USB 실기 설치 버전:** `app.glasses.voice` V5.8 (`versionCode` 148)
**확인 기기:** USB 디버깅으로 연결한 Galaxy 기기(SM-G977N)
**빌드·시험:** `BUILD SUCCESSFUL`, v2 서명 검증 통과, `adb install -r` Success

V5.1~V5.8 구간의 작업 기록이다. 방향은 **안경(SKY AI Glasses A1 · HeyCyan 계열) 카메라를 MaMa-AI에 붙여 촬영·실시간 스트리밍·사진 질문까지 동작시키고, 장치가 끊기거나 배터리가 떨어져도 대화가 이어지게 만드는 것**이다.

### 1. 안경 카메라 연결 경로 구축 (`devices/protocols.json`, `HeyCyanSdk.java`, `GlassesLink.java`)

- `devices/protocols.json`의 isky/HeyCyan 항목에 `sdk` 표기를 넣어 카메라 SDK 경로로 진입하게 했다. (프로토콜 표를 고친 시점보다 앱을 먼저 빌드해 설치하면 구버전 표가 들어가므로, 표 수정 후 반드시 재빌드한다.)
- 카메라 SDK 의존성: `glasses-android/app/libs/glasses_sdk_20250723_v01.aar`
- 로그로 확인하는 순서: `안경 연결 중` → `안경 서비스 확인 · 카메라 SDK 연결 중` → `SDK 블루투스 연결됨` → `SDK 알림 리스너 등록`

### 2. 안경 촬영 시퀀스와 썸네일 수신 (`HeyCyanSdk.java`, `PhotoPackets.java`, `GlassesPhoto.java`)

| 항목 | 내용 |
|---|---|
| 촬영 시퀀스 | `비전 모드 설정 전송` → 250ms → `셔터 명령 전송` → `촬영 응답 err=0 work=6` → `안경 촬영 알림 수신` |
| 사진 저장 | `사진 저장 완료 · Pictures/MaMa-AI/MaMa-AI_glasses_<시각>.jpg` |
| 썸네일 재요청 | 타임아웃 18초 → **12초**, 응답이 없으면 `썸네일 재요청 · N회`로 최대 2회까지 다시 요청 (`photoAsked` 잠금 해제) |
| JS 타임아웃 | `camera.js` 자체 타임아웃 22초 → **32초** (재요청 12+12초보다 짧아 먼저 실패하던 문제) |

실기 결과(13:06, 안경 전원 재연결 상태): 촬영 응답 → 알림 → **3초 만에 사진 저장 완료(136,874 bytes)**. 지난 턴의 "재연결 후 썸네일 시간 초과"는 SDK 세션이 2개 겹쳐 있던 상태가 원인이었고, 단일 세션에서는 첫 요청에 바로 들어온다.

### 3. 실시간 스트리밍 (RTSP + MediaCodec) (`RtspVideo.java`, `H264Rtp.java`, `GlassesVideo.java`)

- **원인 확정:** SDP에 `sprop-parameter-sets`가 없어 `csd-0/1`이 비었고, MediaCodec이 `IllegalStateException`(OMX 0x8000100b)로 configure 단계에서 죽었다.
- **수정:** SDP에 파라미터 세트가 없으면 **첫 RTP 프레임에서 SPS/PPS를 뽑아** `csd-0/1`로 디코더를 열고, configure 실패는 `MaMaDiag: 디코더 설정 실패 · <메시지>`로 남긴다.
- **SPS 해상도 파서 버그:** `RtspVideo.Bits` 시작 비트가 `p=1`이어서 NAL 8비트 헤더를 건너뛰지 못했다(로그에 `32x32`로 오독). `p=8`로 고쳐 실제 해상도를 찍는다.

실기 로그(V5.3):

```
안경 영상 주소 수신
SDP에 sprop-parameter-sets 없음 · 첫 영상에서 SPS/PPS를 얻습니다
안경 RTSP 재생 시작
영상 디코더 시작 · 1600x1200 · SPS 28B PPS 5B
안경 영상 첫 프레임 1600×1200
안경 영상 수신 중 · Gemini Live 대화에서 장면을 질문하세요
```

- 화면 상태가 `▶ 스트리밍` → **`⏹ 스트리밍 중지`** 로 바뀌고, `onFlyCompress`가 계속 찍혀 프레임이 실제로 흐르는 것을 확인했다(약 5프레임/초). 중지 버튼도 정상 동작한다.

### 4. 대화창 읽기 중지 버튼과 말하기 버튼 교체 (`dashboard.js`, `dashboard.css`, `android-ui.js`, `Main.java`, `Listen.java`)

- 대화 탭 하단 버튼 줄에서 **`보내기` 숨김**(입력창 Enter로 전송), **`음성 중지`**(`id="speak-stop"`, `data-native="speakStop"`) 추가.
- `Phone.speaking(on)` 함수로 **AI가 말하는 동안 `말하기`·`음성 시작`을 숨기고 `음성 중지`만 보이게**, 발화가 끝나면 원래대로 되돌린다.
- `Main.speak()`의 `UtteranceProgressListener`(`onStart`/`onDone`/`onError`)와 `Listen.say()`가 `Main.speakingUi(true/false)`를 부른다. `stopSpeaking()` 뒤에도 상태를 해제한다.
- **CSS 함정:** `button{display:flex}`가 `hidden` 속성을 덮어써서 숨긴 버튼이 화면에 남았다 → `button[hidden]{display:none}` 추가로 해결.
- 실기 확인: 버튼을 누르면 `MaMaDiag: 읽기 중지 · 사용자 요청` 로그가 찍힌다.

### 5. 안경 전원 재투입 시 카메라 자동 재연결 (`Main.java`)

원인은 두 가지였다.

1. `glassesClose()`가 **`paused=true`** 를 저장해, 한 번 연결 해제를 누르면 이후 자동 재연결이 영영 막혔다.
2. BLE만 붙으면 `ACTION_ACL_CONNECTED`가 오지 않거나, 와도 끊긴 세션(`HeyCyanSdk.active()!=null`)에서 건너뛰었다.

| 수정 | 내용 |
|---|---|
| `paused` 해제 | 물리 연결이 돌아오면 `paused=false`로 풀고 `안경 연결 복귀 · 자동 연결 재개` 로그 |
| 세션 정리 | `active()!=null`이어도 **실제로 붙어 있지 않으면**(`glassesAlreadyConnected` 거짓) 세션을 닫고 재시도 |
| BLE 대응 | `TRANSPORT_LE` 조기 반환 제거, `ACTION_ACL_DISCONNECTED`에서 다른 전송이 붙어 있으면 세션 유지 |
| 15초 감시 | BLE만 붙어 ACL 이벤트가 없어도 15초마다 "연결돼 있는데 SDK 미준비"를 감지해 재연결 |
| 4초 재시도 | 첫 시도 실패 시 4초 뒤 한 번 더 |

실기 시험(폰 블루투스를 껐다 켜는 방식으로 전원 재투입 재현):

```
안경 이전 세션 정리 · 다시 연결 시도
안경 연결 중 → 안경 서비스 확인 · 카메라 SDK 연결 중 → SDK 상태 0 / 2
SDK 알림 리스너 등록          ← 앱 조작 없이 자동 재연결 성공
```

### 6. 장치가 끊기거나 배터리가 떨어질 때 자동 전환

| 대상 | 동작 | 위치 |
|---|---|---|
| 이어폰·마이크(연결 해제) | `onAudioDevicesRemoved` → `AudioChoice.select`(사용자 선택 → 활성 → 이전 → 첫 헤드셋 → 폰 스피커) | `Main.java` |
| 음성 대기 중 끊김 | `failoverRoute()`가 다른 무선 출력으로 1회 전환, **다른 무선이 없으면 폰 스피커**로 최후 폴백 | `Listen.java` |
| 배터리 부족 | `BatteryMonitor`에 `LOW=15` 임계값 추가 — 잔량 ≤15%면 `host.lowBattery()` 호출, 현재 출력이면 다른 무선 장치 또는 폰 스피커로 옮기고 사용자 고정을 해제(`배터리 부족 · <이름> N% → <새 장치>로 전환`) | `BatteryMonitor.java`, `Main.java` |
| 카메라 끊김 | `streamStatus(false, '…종료/초과/실패/끊김')` 또는 폰 카메라 track `ended`이면 `camFallback()` — 다음 카메라(안경 → 폰 카메라)로 `pickCam` + `startPreview`, `카메라 전환 · <이전> → <다음>` 표시 | `camera.js` |

### 7. 검증 결과 (V5.8, versionCode 148)

| 항목 | 결과 |
|---|---|
| APK 빌드·서명 | ✅ `BUILD SUCCESSFUL`, v2 서명 통과 |
| USB 설치 | ✅ `adb install -r` Success |
| 안경 촬영 → 사진 저장 | ✅ 촬영 응답 → 알림 → 3초 만에 저장(136,874 bytes) |
| 안경 사진 AI 설명 | ✅ 첫 답변 표시까지 7.9초, 책상 위 물건을 항목별로 설명 |
| 실시간 스트리밍 | ✅ 첫 프레임 1600×1200 수신, `⏹ 스트리밍 중지` 동작 |
| 읽기 중지 버튼 | ✅ 클릭 시 `MaMaDiag: 읽기 중지 · 사용자 요청` |
| 말하기 ↔ 음성 중지 교체 | ⚠️ 버튼 표시 상태는 확인(CSS 수정 후 말하기 숨김·음성 시작만 표시), **긴 답변 읽는 중 왕복은 실기 재확인 필요** |
| 안경 전원 재투입 자동 재연결 | ✅ 앱 조작 없이 `SDK 알림 리스너 등록`까지 도달 |
| 저배터리 15% 전환 | ⚠️ 코드만 반영, 15% 이하 실기 상황을 만들지 못해 로그 미확인 |
| 카메라 폴백 | ⚠️ 코드만 반영, 스트리밍을 강제로 끊는 시험은 미실시 |

### 8. 아직 확인 못 한 것

- **긴 답변을 읽는 도중** `음성 중지` 버튼이 뜨고, 누르면 실제로 멈추며, 끝나면 `말하기`·`음성 시작`으로 돌아오는지 — 버튼 상태 표시는 확인했으나 발화 중 왕복 시험은 남았다.
- **호출어(마마야/비서야) 음성 인식** 실기 시험(`mama.wav` 사용 예정).
- **배터리 15% 자동 전환** 실기 로그(임계값은 기본 15%, 변경 가능).
- **카메라 폴백** 실기 시험(정상 동작 중에는 끊김이 나지 않아 미실시).
- Wi-Fi 전송모드 폴백(`transferMode → listMedia → download`)은 코드만 있고 **썸네일이 정상 수신되어 보류** 상태다.

### 9. 확인 방법

1. 안경 전원을 껐다 켜면 앱 조작 없이 `adb logcat -s MaMaDiag`에 `안경 연결 복귀 · 자동 연결 재개` → `SDK 알림 리스너 등록`이 찍히는지 본다.
2. 홈 → `안경 시험 촬영` → `Pictures/MaMa-AI/`에 사진이 저장되는지 본다.
3. 홈 → 스트리밍 버튼 → `영상 디코더 시작 · 1600x1200` → `안경 영상 수신 중` → `⏹ 스트리밍 중지`로 끝난다.
4. 대화 탭에서 긴 답변을 읽게 하면 하단이 `음성 중지`만 남고, 끝나면 `말하기`·`음성 시작`으로 돌아온다.
5. 이어폰을 끄면 `오디오 연결 끊김 · 예비 장치로 전환 · <이름>` 또는 폰 스피커 전환 문구가 뜬다.

### 10. 수정 파일

`glasses-android/app/src/main/java/app/glasses/voice/HeyCyanSdk.java` · `GlassesLink.java` · `GlassesVideo.java` · `RtspVideo.java` · `H264Rtp.java` · `PhotoPackets.java` · `GlassesPhoto.java` · `BatteryMonitor.java` · `Main.java` · `Listen.java` · `Realtime.java` · `camera.js` · `dashboard.js` · `dashboard.css` · `android-ui.js` · `devices/protocols.json` · `glasses-android/app/libs/glasses_sdk_20250723_v01.aar` · `glasses-android/version-code.txt`

---

## Android V4.66 · 음성 도구에 현재 위치·환율·날씨 추가

**현재 USB 실기 설치 버전:** `app.glasses.voice` V4.66 (`versionCode` 106)
**확인 기기:** USB 디버깅으로 연결한 Galaxy 기기(SM-S926N)
**빌드·시험:** `BUILD SUCCESSFUL`, v2 서명 검증 통과, `adb install -r` Success

영상에서 쓰인 기능 중 **아직 음성으로 되지 않던 3가지(현재 위치, 외화 환산, 날씨)** 를 Live 도구와 로컬 명령 양쪽에 붙인 기록이다.

### 1. Live 음성 도구 3종 추가 (`Realtime.java`, `PhoneTools.java`)

| 도구 | 동작 | 결과 문장 예 |
|---|---|---|
| `get_location` | 위치 권한 확인 → 2분 내 최근 좌표 재사용, 없으면 5초 단일 측위 → `Geocoder`로 주소 변환 | "위도 35.9676, 경도 126.7367 (전북특별자치도 군산시 …) 입니다" |
| `convert_currency` | `open.er-api.com/v6/latest/USD` 비율로 원화 환산 | "15,000 KZT는 약 43,480원입니다 (1 KZT = 2.90원 · 기준 …)" |
| `get_weather` | `open-meteo.com` 현재 기온·체감온도·WMO 코드를 한글 하늘상태로 변환 | "지금 기온은 5.0도 (체감 -0.1도), 조금 흐림입니다" |

- `functionDeclarations`에 3개를 추가하고 `systemInstruction`에 "현재 위치·주소는 `get_location`, 외화 원화 환산은 `convert_currency`, 지금 날씨·기온은 `get_weather`를 반드시 사용하세요" 문구를 넣었다.
- 로그: `LiveTools: location -> …`, `LiveTools: weather -> …`, `LiveTools: convert_currency -> …`

### 2. 로컬 명령에도 같은 3기능 (`Commands.java`)

Live 세션이 닫혀 있어도 동일하게 동작한다.

| 명령어 | 분기 |
|---|---|
| `날씨`·`기온`·`더워`·`추워`·`춥` | `PhoneTools.weather(service)` |
| `현재위치`·`내위치`·`지금위치`·`여기어디`·`지금어디`·`어디야` | `PhoneTools.location(service)` — "군산시청 어디 있어" 같은 장소 검색을 가로채지 않도록 `^(여기|지금|현재|내가)?어디(야|…)$` 정규식으로 범위를 좁혔다 |
| `환율`·`환전`·`원화로` + 통화명(달러·엔·위안·유로·텡게·바트·동·파운드) + 금액 | `PhoneTools.convertCurrency(service, amount, code)` |

- **한국어 금액 파서 `koreanAmount()` 추가**: "만 오천 텡게", "삼만", "1만5천" 같은 표현을 숫자로 읽는다. 숫자가 없으면 이 파서로 금액을 얻는다.
- 로그: `MaMaCmd: local weather / local location / local convert_currency -> <금액> <통화>`

### 3. 검증 결과 (V4.66, versionCode 106)

| 항목 | 결과 |
|---|---|
| APK 빌드 | ✅ `BUILD SUCCESSFUL` |
| 서명 | ✅ v2 서명 통과 |
| USB 설치 | ✅ `Streamed Install Success` |
| 치명 오류 | ✅ 없음 (`AndroidRuntime:E` 비어 있음) |
| 위치 권한 | ✅ FINE/COARSE 승인 (`pm grant`) |
| 날씨 API 실측 | ✅ 기온 5.0도, 체감 -0.1도, 코드 2(조금 흐림) — 군산 좌표 |
| 환율 API 실측 | ✅ `result=success`, KRW 1342.948 / KZT 463.573 → 1 KZT ≈ 2.90원 |

### 4. 아직 확인 못 한 것

- 실제 음성으로 3기능을 말해 호출해 보지는 못했다(마이크에 말소리를 넣을 수 없어 API 응답·권한·빌드를 검증).
- `Geocoder` 주소 변환은 기기에서 직접 실행해 보지 못했다. 실패해도 위도·경도는 그대로 알려주도록 만들어 두었다.

### 5. 확인 방법

1. 휴대폰에서 MaMa-AI 실행 → **"말로 대화하기"**.
2. "마마야, 지금 어디야?" / "날씨 어때?" / "만 오천 텡게 원화로 바꿔줘" 라고 말한다.
3. PC에서 `adb logcat -s MaMaDiag MaMaCmd LiveTools` 로 어느 경로로 처리됐는지 확인한다.

### 6. 수정 파일

`glasses-android/app/src/main/java/app/glasses/voice/PhoneTools.java` · `Realtime.java` · `Commands.java` · `glasses-android/version-code.txt`

---

## Android V4.64 · 음성 도구(찾아줘·내비·음악) 안정화, 진단 로그, 네이버 지도 우선 내비

**현재 USB 실기 설치 버전:** `app.glasses.voice` V4.64 (`versionCode` 104)
**확인 기기:** USB 디버깅으로 연결한 Galaxy 기기(SM-S926N)
**빌드·시험:** `BUILD SUCCESSFUL`, v2 서명 검증 통과, `adb install -r` Success

V4.57~V4.64 구간의 작업 기록이다. 방향은 **"말로만 하고 실행이 안 되는" 증상을 로그로 잡아내고, 찾아줘·내비·음악 세 가지 음성 명령이 Live 경로와 로컬 경로에서 똑같이 동작하게 만드는 것**이다.

### 1. Live 음성 도구 3종 추가 (`Realtime.java`, `PhoneTools.java`)

V4.56까지 안드로이드 Live 경로에는 지도·음악 도구가 아예 없었다(웹 대시보드 경로에만 있었다).

| 도구 | 동작 |
|---|---|
| `search_place` | "○○ 찾아줘" → Google 지도 검색 화면을 연다 |
| `navigate` | "○○ 네비 실행/길안내" → 지도 앱 길안내를 시작한다 |
| `play_music` | 삼성뮤직 → 유튜브뮤직 → FLO 순으로 재생. 곡명이 없으면 이어듣기 |

`systemInstruction`에도 "'~찾아줘'는 `search_place`, '~로 가줘·네비'는 `navigate`, '음악 틀어줘'는 `play_music`을 부르고 결과만 짧게 말하라"는 문구를 넣었다.

### 2. 진단 로그를 logcat에 남기게 함 (`Listen.java`, `Commands.java`)

증상: `adb logcat`에 앱 로그가 한 줄도 없었다.

- 원인: `Listen.logEvent()`가 SharedPreferences(`diagnostics_v1`)에만 쓰고 `Log.i`를 쓰지 않았다. `LiveTools` 로그는 AI가 도구를 부를 때만 찍혔다.
- 조치: `logEvent()`에 `Log.i("MaMaDiag", …)` 추가, `Commands.handle()`에 `Log.i("MaMaCmd", "local command: …")` 추가.
- 이제 아래 태그로 전 구간을 볼 수 있다: `adb logcat -s MaMaDiag MaMaCmd LiveTools`

### 3. Live 세션이 20초 만에 스스로 꺼지던 문제 (`Realtime.java`)

로그에 `Live 종료 · 무활동 20003ms`가 찍혔다. `now-activity >= (phase.isEmpty()?20000:50000)` 조건 때문에 20초 무발화면 세션이 닫혀, 정작 명령을 말할 때는 AI가 도구를 부를 기회 자체가 없었다. → 무활동 한도를 **120초**로 늘렸다(최대 세션 5분 제한은 유지).

### 4. 호출어 서비스가 예외로 죽던 문제 (`Listen.java`)

- 진단 기록에 `오디오 연결 끊김 · 복구 시도(21/20)`가 남아 있었고 `losses > MAX_LOSSES(20)`이면 `throw lost`로 서비스가 종료됐다.
- 블루투스 통화 장치가 사라지면 `getAvailableCommunicationDevices()`의 `orElseThrow(Lost::new)`가 즉시 실패했다.
- 조치: ⑴ 요청 장치가 없으면 **쓸 수 있는 다른 출력 장치로 자동 전환**(`요청 장치 없음 · 대체 장치로 전환`), ⑵ 한도 초과 시에도 **죽지 않고 호출어 대기를 계속 유지**.

### 5. 로컬 경로를 Live와 같은 실행기로 통일 (`Commands.java`, `PhoneTools.java`)

증상: "군산시청 찾아줘"가 `로컬에서 처리할 수 있는 말이 아니에요`로 끝났다.

- 원인: 로컬 패턴이 `(길|지도|내비)(찾아|열어|안내해)` 뿐이라 "찾아줘" 단독 명령이 매칭되지 않았다.
- 조치: `~(을/를) 찾아/검색해/검색` 분기를 추가해 `PhoneTools.searchPlace()`를 호출. 길안내·음악도 각각 `PhoneTools.navigate()` / `PhoneTools.playMusic()`로 통일했다.
- 로컬 실행 로그: `local navigate -> …`, `local place search -> …`, `local music play (resume) -> …`

### 6. 음악이 듣던 상태가 아니라 처음부터 재생되던 문제 (`PhoneTools.java`)

- 원인: 로컬 "음악 틀어줘"가 삼성뮤직 **`MusicActivity`를 새로 실행**해 재생 목록·이어듣기 상태가 초기화됐다. Live `play_music`도 곡명이 있으면 `MEDIA_PLAY_FROM_SEARCH`로 새로 검색했다.
- 조치: 곡명 없는 "음악 틀어줘"는 **재생키(`KEYCODE_MEDIA_PLAY`)만 전송**하고 1.2초 안에 `isMusicActive`를 확인해 이어듣기. 재생 중인 곡이 없을 때만 삼성뮤직 → 유튜브뮤직 → FLO 순으로 앱을 연다.
- 실기 확인: 일시정지 → 재개 시 position `26550ms → 26553ms`로 **처음으로 돌아가지 않고 이어서 재생**됨.

### 7. "음악 들어가 줘" 오인식으로 Live가 끊기던 문제 (`StopWord.java`, `Listen.java`)

증상: "음악 틀어줘"를 말하면 Live가 종료되고 음악이 PAUSED로 밀렸다.

- 원인: Vosk가 "음악 틀어줘"를 **"음악 들어가 줘"로 오인식**했고, `StopWord`의 중지어 목록에 있던 **`들어가`**에 걸려 `Live 종료 · 로컬 중지어 감지`가 됐다.
- 조치: **`들어가`를 중지어에서 제외**(`라이브 들어가`만 인정). `Listen`이 Live 종료 직후·로컬 답변 후에 `PhoneTools.resumeIfStopped()`로 **멈춘 음악을 재생키로 되살리게** 했다(`music kept playing` 로그). "음악 일시정지" 명령 때는 `forgetMusic()`으로 기억을 해제한다.

### 8. 국내에서 구글 지도 자동차 경로가 계산되지 않던 문제 → 네이버 지도 우선 (`PhoneTools.java`)

기기에서 직접 확인한 결과:

| 시험 | 결과 |
|---|---|
| `google.navigation:q=군산시청` | ❌ 지도는 열리지만 **"경로를 찾을 수 없음"** |
| `google.navigation:q=좌표&mode=d` | ❌ 동일 |
| 같은 URL `travelmode=transit` | ✅ 1시간 19분 · ₩1,650 정상 계산 |
| `nmap://navigation?dlat=..&dlng=..&dname=..` | ✅ **즉시 길안내 시작**(98m · 월명로 · 안내종료 표시) |
| `kakaomap://route?ep=..&by=CAR` | ⚠️ 경로 요약 후 `안내시작` 버튼을 눌러야 함 |
| `tmap://route?goalname=..` | ⚠️ 첫 실행 시 권한 안내·로그인 화면이 먼저 뜸 |

- 원인: 국내 지도 데이터 반출 제한으로 구글 지도가 **자동차·도보 경로를 계산하지 못한다**(대중교통만 가능).
- 조치: `navigate`가 목적지를 `Geocoder`로 좌표로 바꿔 **네이버 지도 즉시 안내** → (실패 시) 카카오맵 → 구글 지도 순으로 시도한다. 좌표를 못 얻어도 이름만으로 네이버 지도가 안내를 시작한다.
- 로그: `navigate -> naver (35.96760,126.73670)` / `navigate -> kakao` / `navigate -> google` / `search_place -> 군산시청`
- 필요한 프로그램은 모두 폰에 있었다: Google 지도 26.49.00, Play 서비스 26.48.32, Google TTS, `location_mode=3`, 지도 위치 권한 FINE/COARSE 승인, LTE 연결.

### 9. GPS 1회 승인 (`AndroidManifest.xml`, `Main.java`)

- 매니페스트에 `ACCESS_FINE_LOCATION` 추가(기존엔 `ACCESS_COARSE_LOCATION`만 있었다).
- `Main.java`의 위치 요청을 **FINE+COARSE 동시 요청**으로 변경 → 한 번 승인하면 앱을 다시 열어도 유지된다.

### 10. 검증 결과

| 항목 | 결과 |
|---|---|
| 빌드 | ✅ V4.64 (`versionCode` 104) |
| 서명 | ✅ v2 서명 통과 |
| 설치 | ✅ `adb install -r` 성공 |
| 실행 | ✅ `app.glasses.voice/.Main` 최상위 |
| 로그 출력 | ✅ `MaMaDiag` 태그로 정상 출력 확인 |
| 지도 검색 인텐트 | ✅ Google Maps `MapsActivity` 열림 |
| 내비 인텐트 | ✅ 네이버 지도에서 즉시 길안내 시작 확인 |
| 삼성뮤직 재생 | ✅ `media_session` `state=PLAYING` |
| 이어듣기 | ✅ 일시정지 26550ms → 재개 26553ms |

**남은 확인:** 실제 음성("마마야 군산시청 네비 실행해줘")으로 `LiveTools: navigate -> naver` 로그를 아직 확인하지 못했다. 말씀하신 뒤 `adb logcat -s MaMaDiag MaMaCmd LiveTools`로 확인한다.

**사용 방법:**
1. 휴대폰에서 MaMa-AI 실행 → **"말로 대화하기"** (권한 창이 뜨면 위치·마이크 허용)
2. "마마야, 군산시청 찾아줘" → 구글 지도 검색
3. "마마야, 군산시청 네비 실행해줘" → 네이버 지도에서 즉시 길안내
4. 길안내 중 "마마야, 음악 틀어줘" → 삼성뮤직 재생, 내비는 계속
5. PC에서 `adb logcat -s MaMaDiag MaMaCmd LiveTools`

**내비 음성이 안 들리면:** 설정 > 일반 > 텍스트 음성 변환에서 기본 엔진을 **Google TTS**로 지정하고 한국어 음성 데이터를 설치한다.

**수정 파일:** `Realtime.java`, `PhoneTools.java`, `Commands.java`, `Listen.java`, `StopWord.java`, `Main.java`, `AndroidManifest.xml`, `version-code.txt`

---

## Android V4.53 · 번역 메뉴 찍기·말하기 우선, 동시통역, 사진 번역 낭독

**현재 USB 실기 설치 확인:** `app.glasses.voice` V4.53 (`versionCode` 상향)  
**확인 기기:** USB 디버깅으로 연결한 Galaxy 기기(SM-S926N)  
**빌드·시험:** `BUILD SUCCESSFUL`, v2 서명 검증 `true`, `adb install -r` Success, `node --test` 51건, Python 74건(56 + 18) 통과

V4.51 이후의 작업 기록이다. 방향은 **번역 메뉴에서 입력을 먼저 요구하지 않게 하는 것**(찍기·말하기 우선), **동시통역을 버튼으로 노출**, 그리고 **사진 번역 결과를 소리로도 읽어 주는 것**이다.

### 1. 번역 메뉴를 "찍기 / 말하기" 우선으로 (`toolbox.js`, `dashboard.js`, `android-ui.js`, `wake.js`)

증상: 홈 → 번역 메뉴의 사진 번역은 앨범 선택만 가능했고, 문장 번역·회의록 정리는 입력칸에 글을 직접 타이핑해야 했다.

| 메뉴 | 이전 | 이후 (V4.52) |
|---|---|---|
| 사진 번역 | `selectPhoto`로 파일 선택기만 | **지금 찍어서 번역**이 기본 버튼(`Cam.capture()`), **앨범에서 고르기**는 보조 버튼 |
| 문장 번역 | 입력칸에 프롬프트만 채움 | `#ask` 폼에 **말하기** 버튼(`id="dictate"`) 추가 |
| 회의록 정리 | 글 입력만 | 기존 유지(녹음 요약은 미구현) |

- **휴대폰**: `말하기` → `Phone.send('dictate')` → Android 음성 인식 결과를 `Phone.dictated(text, error)`로 받아 입력칸에 채우고 `보내기` 안내
- **PC**: `wake.js`가 `#dictate`에서 브라우저 음성 인식을 시작
- 홈 번역 버튼 문구를 `찍어서 번역 · 말해서 번역 · 동시통역`으로 교체

### 2. 동시통역 버튼과 음성 파일 시험 (`toolbox.js`, `Main.java`, `Listen.java`, `tests/live_translate_audio.py`)

V4.51까지 통역은 Android 음성 경로(`Realtime.java`의 `set_interpreter`)에만 있었고 대시보드에는 버튼이 없었다(`준비 중 · 양방향 통역, 실시간 자막, 회의 녹음` 문구만 존재).

- 번역과 회의 메뉴에 **동시통역** 버튼 추가 — 상대 언어를 물은 뒤 `voice` 액션으로 Live 통역을 시작
- `Main.java`에 `photoAsk`(사진 번역)·`dictate`(문장 입력칸 마이크) 액션, `lastQuestion` 필드 추가
- `Listen.java`가 서비스 시작 시 `question` 인텐트를 읽어 Live 첫 발화로 넘김
- `PhotoQuestion.ask(m, prompt, base64)` 신설 — 이미 찍은 사진을 질문과 함께 보내고 결과를 **대화 화면**으로 반환

**음성 파일 시험 결과** (`tests/live_translate_audio.py`, 프랑스어 WAV 2.5초 → Gemini Live `models/gemini-4-live`):

```text
들은말: Bonjour, comment ça va ?
번역: 안녕하세요, 어떻게 지내세요?
번역 오디오 바이트: 99844 · 도구 호출: 없음
LIVE_TRANSLATE OK
```

- 시험 스크립트 문제 2건을 함께 고쳤다: `websockets` 17.x가 `recv()`에서 **바이트**를 돌려주는 처리, 발화 종료 신호(`audioStreamEnd`) 미전송으로 서버가 턴을 닫지 않던 문제

### 3. 사진 번역 결과 낭독(TTS) (`Main.java`, `PhotoQuestion.java`)

증상: **지금 찍어서 번역**을 쓰면 결과가 글자로만 나오고 소리가 나지 않았다.

- 원인: PC 경로는 `ai.js`의 `speechSynthesis.speak()`로 읽지만, 휴대폰은 `Phone.send('photoAsk')` → `PhotoQuestion.ask()` → `m.answer()`가 **말풍선만** 그리고 낭독 호출이 없었다. `PhotoQuestion.java`에는 `speak`/`TextToSpeech` 호출이 한 건도 없었다.
- `Main.java`에 `TextToSpeech` 필드(`speech`, `speechReady`)와 **`speak(String)`** 신설(Locale.KOREAN, 1000자 제한, `QUEUE_FLUSH`), `stopSpeaking()` 추가, `onDestroy()`에서 `stop()/shutdown()` 정리
- `PhotoQuestion.ask()`(지금 찍어서 번역)와 `confirm()`(앨범에서 고르기) 성공 시 `m.speak(answer)` 호출. `"요청 실패…"` 문구는 읽지 않음
- 낭독을 `Listen` 서비스가 아닌 `Main`에 둔 이유: `photoAsk`는 Live·로컬 음성 세션과 무관하게 동작하므로 세션 수명에 묶으면 소리가 나지 않을 수 있다

### 4. 수정 중 발견해 고친 빌드 오류 (`Main.java`)

| 오류 | 조치 |
|---|---|
| `stream` 변수명 불일치 | `start()`의 변수명을 `streaming`으로 통일 |
| `PhotoQuestion.ask`에서 `m.answer()` 호출 불가 | `answer(String)`을 `private` → 패키지 공개로 변경 |

### 5. 검증 결과

| 항목 | 결과 |
|---|---|
| JS 문법 (`dashboard.js`·`android-ui.js`·`toolbox.js`·`wake.js`) | ✅ 이상 없음 |
| Node 자동 시험 | ✅ **51건 통과** |
| `bt_bridge_test.py` | ✅ **56건 통과** |
| `tests/test_*.py` | ✅ **18건 통과** |
| 동시통역 음성 파일 시험 | ✅ `LIVE_TRANSLATE OK` (프랑스어 → 한국어) |
| APK 빌드 | ✅ `BUILD SUCCESSFUL`, V4.52 → V4.53, **v2 서명 검증 `true`** |
| 휴대폰 설치 | ✅ `Success` (R3CXA0PPGAK, `adb install -r`) |
| 앱 실행 | ✅ 프로세스 정상(pid 18841), 실행 직후 `FATAL`/`TextToSpeech` 오류 없음 |
| 실제 소리·발음 | 🟡 실기 확인 필요 |

**실기 진단 일지에서 확인한 사진 번역 성공 기록** (V4.52 빌드 전 세션):

```text
09:57:39  사진 #…750 촬영 요청
09:57:40  Live 사진 처리 · 음성 전송 일시 중단
09:57:42  사진 #…750 촬영 2153ms · 분석 시작
09:57:55  사진 #…750 분석 13263ms · 총 15520ms
09:57:55  Live 사진 처리 · 음성 전송 재개
```

V4.51의 촬영 판정 수정이 실기에서 동작했고, 촬영 중 음성 전송 중단·재개도 정상 작동했다.

**백업:** `archive\backups\20261218-0230\`(`toolbox.js`·`dashboard.js`·`android-ui.js`), `archive\backups\20261218-031524\`(`Main.java`), `archive\backups\20261218-031529\`(`PhotoQuestion.java`)

### 6. 사용 방법 (모바일, V4.53)

1. 홈 → **번역** 버튼
2. **지금 찍어서 번역** → 카메라가 바로 열리고, 촬영 후 번역 결과가 대화 화면에 표시되며 **소리로도 읽힘**
3. **앨범에서 고르기** → 저장된 사진으로 번역(동일하게 낭독)
4. **문장 번역** → 입력칸 옆 **말하기** → 말하면 입력칸에 채워짐 → **보내기**
5. **동시통역** → 상대 언어 입력(예: 일본어) → 휴대폰이면 Live 통역 시작

### 7. 남은 것

- **오디오 연결 끊김 반복** — 10:15:05~10:16:00에 `오디오 연결 끊김 · 복구 시도(1/20 … 21/20)`이 3초 간격으로 기록. 20회를 넘겨서도 재시도해 **복구 루프에 상한이 걸리지 않은 상태**로 보임
- **음성 인식 실패 코드 7** — 10:12:29 / 10:12:37 `음성 인식 실패 · 코드 7 → 오프라인 인식 전환`(기존 문제)
- **로컬 중지어 오인식** — 촬영 직후 일반 발화를 종료 명령으로 잘못 인식해 Live가 끊기는 문제. 원인 미확정
- **오디오 장치 전환 실패** — `Listen.runLoop:237` `Optional.orElseThrow`
- **PC 대시보드 동시통역** — `live-talk.js`에 통역 도구가 없어 PC에서 누르면 아직 알림만 뜬다(휴대폰에서만 실제 시작)
- **통역 중 TTS 겹침 가능성** — 동시통역 중 사진 번역을 하면 모델 음성과 TTS가 겹칠 수 있음(조건 미구현)
- **회의록 정리** — 녹음·요약 자동화는 아직 미구현
- 실제 발화 인식·번역 정확도, TTS 소리 크기·발음, 한글 번역 좌표 정렬은 실기 확인 필요

---

## Android V4.51 · 음성 통역·사진 번역과 촬영 판정 개선

**현재 USB 실기 설치 확인:** `app.glasses.voice` V4.51 (`versionCode=91`)  
**확인 기기:** USB 디버깅으로 연결한 Galaxy 기기(SM-S926N)  
**빌드·시험:** `BUILD SUCCESSFUL`, `adb install -r` Success, `node --test` 51건, Python 74건 통과

V4.36 이후의 작업 기록이다. 방향은 **버튼을 누르지 않고 음성만으로 통역·사진 번역을 쓰는 것**, 그리고 **표현이 조금 달라도 촬영이 빠지지 않게 하는 것**이다.

### 1. 홈 화면에 번역 버튼 추가 (`dashboard.js`)

V4.36까지 번역은 `홈 → 더 많은 기능 → 번역과 회의` 안에만 있어 홈에서 보이지 않았다. `사진 보고 답하기` 바로 아래에 한 줄 너비의 **`번역`** 버튼을 넣고 기존 번역 메뉴로 연결했다.

| 버튼 | 연결 |
|---|---|
| **번역** (사진 번역 · 문장 번역) | `홈 → 더 많은 기능 → 번역과 회의` 의 사진 번역·문장 번역으로 바로 이동 |

실기(SM-S926N)에서 홈에 표시되는 것을 확인했다.

### 2. 음성으로 통역·사진 번역 전환 (`Realtime.java`)

로컬 호출어 대기와 Gemini Live의 기존 구조(설정한 이름으로 호출 → `들어가`로 로컬 복귀)는 그대로 두고, Live 안에서 음성으로 모드를 바꾸는 경로를 연결했다.

| 음성 명령 | 동작 |
|---|---|
| **마마야** (설정한 이름) | Gemini Live 시작 |
| 영어 통역 시작해 / 일본어 통역 시작해 | `set_interpreter(query=상대 언어)` → 한국어 ↔ 해당 언어 연속 통역 |
| 영어 대신 일본어로 바꿔 | `set_interpreter`로 언어 교체 |
| 일반 대화로 돌아와 | `set_interpreter(query=off)` — 통역만 해제, Live 유지 |
| 이거 번역해 줘 / 앞에 있는 글자 번역해 줘 | `take_photo` → 촬영 후 한국어 번역·설명 |
| 이 문장을 영어로 번역해 줘 | 문장 번역(촬영 없음) |
| **들어가** | `end_live` → Live 종료 후 로컬 호출어 대기 |

- 통역 중에는 발화 속 명령(`open_app`, `dial_phone` 등)을 실행하지 않도록 도구 호출을 제한한다. 외국어 발화를 명령으로 오인해 앱이 실행되는 것을 막기 위한 것이다.
- 통역 중에도 **명시적인 사진 요청은 허용**한다(`SceneQuestion.visual(heard)` 또는 `purpose=translate`).

### 3. 촬영 판정을 정규식 "차단"에서 "보조"로 강등 (`SceneQuestion.java`, `Realtime.java`, `PhoneTools.java`)

증상: Live에서 **"화면 앞에 있는 거 한글로 번역해 줘"** 라고 해도 사진을 찍지 않았다. 원인은 두 겹이었다.

- `VISUAL` 패턴이 `글자·간판·안내판…`만 허용하고 `거·것·문구·내용`이 없어 `visual=false`
- 그 결과 `photo()` 첫 줄의 `nonVisualTranslation()`이 **모델이 `take_photo`를 불러도 "촬영하지 마세요" 오류를 반환**하고, 자동 촬영 보조(`scene.waiting()`)도 `needsNew=false`라 함께 막혔다
- 실패 지점이 조용한 `return`이라 로그도 남지 않았다

| 파일 | 변경 |
|---|---|
| `SceneQuestion.java` | 명사·어미 나열 패턴 제거 → **구조 판정**으로 교체. 동작어(`번역·통역·해석·바꿔·읽어·뭐라고·적혀·무슨 뜻`) **그리고** 대상어(`이거·화면·앞·글자·간판·안내문·문구·내용·설명서…`)가 함께 있을 때 시각 요청으로 본다. `noShot()` 신설 — 사용자가 "찍지 마"라고 한 경우만 촬영 거부 |
| `Realtime.java` `photo()` | `nonVisualTranslation()` 조기 반환 제거. **모델이 `take_photo`를 부르면 그대로 촬영**하고 `purpose=sentence` 또는 "찍지 마"일 때만 거부. 거부 시 `촬영 거부 · 문장 번역 요청` 로그 기록 |
| `Realtime.java` 도구 정의·`PHOTO_RULE` | `take_photo`에 **`purpose`(scene / translate / sentence)** 파라미터 추가. 촬영 여부를 문자열 목록이 아니라 모델이 판단 |
| `Realtime.java` 통역 가드 | 통역 중에도 `visual()` **또는** `purpose=translate`면 촬영 허용 |
| `PhoneTools.java` | `take_photo` 스키마에 `purpose` enum 추가 |
| `tests/SceneQuestionTest.java` | 실제 발화 회귀 시험 추가 — "화면 앞에 있는 거 한글로 번역해 줘", "앞에 있는 거 한글로 번역해 달라고", "화면에 있는 문구 좀 바꿔 줘", "저기 있는 내용 해석해 줘", "이 안내문 읽어 줘" |

이전 작업에서 추가한 복구 처리도 함께 들어가 있다.

- 사진 처리 중에는 로컬 종료 판정을 잠시 멈춤(촬영 요청 49ms 뒤 로컬 중지어 감지로 촬영이 `InterruptedException`으로 끊기던 문제)
- 사진 분석 **60초 시간 초과** 시 복구, 실패해도 다음 질문을 받을 수 있게 처리
- Live 종료 후 마이크 해제·호출어 인식기 복귀 로그 추가

### 4. 휴대폰 로그로 확인한 사실 (진단 일지)

`adb logcat` 버퍼가 밀려 있어 앱이 직접 남기는 진단 일지를 읽었다.

```text
/data/data/app.glasses.voice/shared_prefs/diagnostics_v1.xml
```

| 시각 | 기록 | 의미 |
|---|---|---|
| 15:42:47.371 | 사진 촬영 요청 | 촬영 시작 |
| 15:42:47.420 | 로컬 중지 명령 감지 · 라이브 종료 | **0.049초 뒤 종료** |
| 15:42:47.423 | `take_photo InterruptedException` | 촬영 작업 강제 중단 |
| 09:07:58 | Live 종료 · 무활동 20002ms | 20초 무활동 자동 종료 |
| 09:10:12 | Live 마이크 해제 · 로컬 입력 복귀 준비 | 이후 재개 로그 없음 |
| 10:16:00 | 장치 전환 실패 · 새로고침 후 다시 시작하세요 (`Listen.runLoop:237`) | 기존 오류 |

- 진단 일지에는 **인식된 문장(전사)이 저장되지 않아** "무엇을 들었는지"는 로그만으로 확정할 수 없다.
- 촬영 단계까지 가지 못한 세션은 `사진 #… 촬영 요청` 기록이 한 건도 없다.

### 5. GitHub 조사 — 하드코딩을 줄이는 방법

| 프로젝트 | 명령 분류 방식 | 시사점 |
|---|---|---|
| `google-gemini/gemini-live-api-examples` | 전부 **function calling**(`function_call` / `function_result`) | 모델이 도구 선택을 담당하는 것이 표준 |
| `Intent-Lab/VisionClaw` (Meta Ray-Ban + Gemini Live) | 카메라를 ~1fps로 계속 스트리밍, 도구 호출로 스킬 라우팅 | 촬영 트리거를 문자열로 잡지 않음 |
| Rhasspy | `sentences.ini` 문장 템플릿 + 학습 분류기 | 정규식보다 유연하지만 모델 용량 부담 |
| Home Assistant Assist | 문장 트리거 → 실패 시 LLM 폴백, 실패 발화를 모아 규칙 보강 | 못 잡은 발화를 쌓아 규칙화 |

총매니저 권장 순서: **① 정규식을 차단에서 보조로 강등(이번에 적용) → ② 남길 규칙은 구조 기반으로 최소화 → ③ 거부된 발화를 로그에 쌓아 규칙화**. 학습 분류기는 APK 용량·학습 파이프라인 부담이 있어 보류.

### 6. 검증 결과

| 항목 | 결과 |
|---|---|
| `SceneQuestionTest` | ✅ `SceneQuestion OK` |
| Node 자동 시험 | ✅ 51건 통과 |
| Python 자동 시험 | ✅ `bt_bridge_test.py` 56건 + `tests/test_*.py` 18건 통과 |
| APK 빌드 | ✅ `app-debug.apk` 생성, 새 규칙 문자열 DEX 포함 확인 |
| 휴대폰 설치 | ✅ `Success` (`adb install -r`, 데이터 유지) |
| 앱 실행 | ✅ 프로세스 정상 유지, 새 프로세스 오류 로그 없음 |
| 실제 발화 음성 시험 | 🟡 [blocked] 실기 발화 필요 |

### 7. 사용 방법 (모바일, V4.51)

1. **"마마야"** 로 호출 → Gemini Live 시작
2. **"영어 통역 시작해"** → 한국어 ↔ 영어 연속 통역
3. **"일반 대화로 돌아와"** → 통역만 해제(Live 유지)
4. **"화면 앞에 있는 거 한글로 번역해 줘"** → 자동 촬영 → 원본·한글·비교 화면 + 한국어 설명
5. **"들어가"** → Live 종료, 로컬 호출어 대기
6. 홈 화면의 **번역** 버튼 → 사진 번역 / 문장 번역 메뉴

### 8. 남은 것

- **로컬 중지어 오인식** — 촬영 직후 일반 발화를 종료 명령으로 잘못 인식해 Live가 끊기고 재호출이 안 되는 문제. 원인 미확정
- **오디오 장치 전환 실패** — `Listen.runLoop:237` `Optional.orElseThrow`, `AndroidSpeech error=7`(인식 결과 없음). 이번 패치와 무관한 기존 오류로 보이며 별도 확인 필요
- Live 세션의 **입력·출력 장치 이름과 전사 텍스트**를 진단 일지에 남기지 않아 원인 확정이 어렵다
- 20초 무활동 자동 종료(`무활동 20002ms`) 정책 재검토
- 실제 발화 인식과 번역 정확도, 한글 번역 좌표 정렬은 실기 확인 필요

---

## Android V4.36 · 홈 화면 카메라 선택과 종료 호출어

**현재 USB 실기 설치 확인:** `app.glasses.voice` V4.36 (`versionCode=75`)  
**빌드 결과:** `BUILD SUCCESSFUL`, `apksigner verify` 통과, `adb install -r` 성공  
**확인 기기:** USB 디버깅으로 연결한 Galaxy 기기(SM-S926N)

V4.27 이후의 작업 기록이다. 방향은 하나로 모인다. **휴대폰 카메라만으로 스트리밍·녹화를 끝내고, 카메라는 목록에서 고르게 하고, 안경은 선택 사항으로 둔다.**

### 1. 홈 화면에 녹화·스트리밍 버튼 추가 (`dashboard.js`, `dashboard.css`)

V4.27까지 녹화 버튼은 **설정 → 더 보기** 안에만 있어서 홈에서는 보이지 않았다. 홈에 두 버튼을 새로 넣고, 설정 화면 버튼과 **같은 함수(`Cam.toggle`)를 공유**하도록 맞췄다.

| 버튼 | 하는 일 |
|---|---|
| **영상 녹화** | 누르면 바로 녹화 시작 → `⏹ 녹화 중지`. 상태 줄 `녹화 중 00:01` → `녹화 저장 · 0분 3초 · Movies/MaMa-AI/mama-rec-….mp4` |
| **실시간 스트리밍** | 폰 카메라를 바로 열어 홈에서 미리보기. 다시 누르면 중지 |
| **안경 연결 · 파일 받기** | 설정 탭의 안경 검색·Wi-Fi·파일 저장으로 이동 |

- 상태 문구는 홈 전용 `#home-rec-note`에 표시하고, 녹화 버튼 글자는 `[data-cam-rec]`를 한곳에서 함께 맞춘다.
- **스트리밍 중 녹화**는 카메라를 새로 열지 않고 그 스트림을 그대로 쓴다(휴대폰은 카메라를 두 번 열 수 없다). 녹화를 멈춰도 스트리밍은 끊기지 않는다.

### 2. 스와이프 전환을 부드럽게 (`dashboard.css`, `dashboard.js`)

탭을 바꾸면 `render()`가 `main` 내용을 통째로 갈아끼워 화면이 "툭" 바뀌었다(전환 효과 없음).

- `@keyframes pageIn` — `opacity .35 → 1`, `translateX(±26px) → 0`, **0.24초** `cubic-bezier(.22,.61,.36,1)`
- **방향 인식**: 스와이프 왼쪽→`+26px`, 오른쪽→`-26px`. 탭 버튼 클릭도 `tabOrder` 순서로 방향을 계산해 같은 효과를 준다
- `prefers-reduced-motion` 기기에서는 애니메이션을 끈다. 대화 화면(`#talk-screen`)도 같은 전환을 쓴다

### 3. 카메라 목록 자동 표시와 선택 (`camera.js`, `dashboard.js`)

"어떤 카메라를 연결하든 목록이 자동으로 뜨고, 고른 카메라로 바로 스트리밍·녹화"하도록 홈에 **`카메라`** 줄과 드롭다운(`#home-cam`)을 넣었다.

- `Cam.cameras(ask)`가 `enumerateDevices()`로 목록을 만들고, **권한을 한 번 받아** 이름·`deviceId`를 채운다(WebView는 권한 전에는 `deviceId`가 비어 있다)
- `devicechange`를 감지해 USB 웹캠 등 나중에 붙는 카메라도 목록에 자동으로 추가
- 고르면 즉시 그 카메라로 스트리밍 시작, **스트리밍 중에 바꿔도 끊기지 않고 전환**된다. 녹화도 지금 고른 카메라로 된다
- 선택값은 `localStorage`(`glasses.cam.v1`)에 저장되어 앱을 다시 열어도 유지

**한글 이름 (`koLabel`)**: `camera 2, facing back` → `후면 카메라 (2)`, `facing front` → `전면 카메라`, `facing external` → `외부 카메라`. 예전에 영어로 저장된 선택값도 한글 이름으로 바뀐다.

**전면↔후면 토글 (`#home-cam-flip`)**: 드롭다운 오른쪽 버튼 한 번으로 반대쪽 카메라를 고른다. 스트리밍 중에 눌러도 즉시 전환된다.

**중복 정리 (`dedupe`)**: SM-S926N은 전면 2개·후면 2개를 보고한다(`camera 1/3 facing front`, `camera 2/0 facing back`). 실제로 쓸 카메라는 전면 1·후면 1이므로 **방향별로 하나만 남긴다**(지금 고른 카메라가 있으면 그것을 남김). 목록은 `기본 카메라 / 전면 카메라 / 후면 카메라` 3줄이 된다.

### 4. 종료 호출어에 `들어가` 추가 (`StopWord.java`, `live-talk.js`, `Realtime.java`)

종료 판정은 `StopWord.java` 한 곳이 담당하고 `Listen.java`(로컬 비서)와 `Realtime.java`(Live)가 함께 쓴다.

| 위치 | 변경 |
|---|---|
| `StopWord.java` TAIL 정규식 | `…그만\|종료` → `…그만\|종료\|들어가` |
| `StopWord.java` `grammar()` | **`종료`, `들어가`, `라이브 들어가` 추가** — Vosk는 문법에 넣은 단어만 알아듣는다. `종료`는 정규식에만 있고 문법에 없어 단독 인식이 안 됐을 가능성이 있었다 |
| `live-talk.js` STOP 정규식 | `들어가`, `그만`, `종료` 추가(라이브 앞·단독 모두) |
| `live-talk.js` `vocab()`·`END_TOOL`·`talkRule()` | `라이브 들어가`, `종료`, `들어가` 안내 추가 |
| `Realtime.java` 지시문·`end_live` 설명 | `종료`, `들어가` 추가 |

`StopWord` 판정 시험(`StopCheck`)으로 `들어가 / 마마 들어가 / 비서 들어가 / 라이브 들어가 / 이제 들어가 / 종료 / 그만`은 **잡고**, `들어가서 봐 / 저기 들어가는 사람 / 그만큼`은 **잡지 않음**을 확인했다.

### 5. 실기 확인 결과 (SM-S926N, V4.36)

| 확인 | 결과 |
|---|---|
| APK 빌드·설치 | `BUILD SUCCESSFUL`, 서명 검증 통과, `adb install -r` Success, versionName **4.36** |
| 홈 카메라 목록 | `기본 카메라`, `전면 카메라`, `후면 카메라` — **3줄** |
| 전면↔후면 버튼 | 보임(82×42), 누르면 `카메라 선택 · 전면 카메라` → `후면 카메라` |
| 스트리밍 시작 | `스트리밍 중 · 후면 카메라`, **720×1280 재생 중**, 버튼 `⏹ 스트리밍 중지` |
| 스트리밍 중 전환 | `스트리밍 중 · 전면 카메라`, 재생 계속(`paused:false`) |
| 스트리밍 중 녹화 | `녹화 중 00:01` → `녹화 저장 · 0분 2초 · Movies/MaMa-AI/mama-rec-2026-12-17T02-57-40.mp4`, 스트리밍 유지 |
| 스트리밍 중지 | `스트리밍 중지`, 버튼 `● 스트리밍 시작` |
| `StopWord` 판정 | `StopCheck OK` (10개 잡음, 4개 오탐 없음) |
| `javac` — `StopWord.java` | **EXIT=0** |
| `node --test` | **51 pass / 0 fail** |

### 6. 사용 방법 (모바일)

1. MaMa-AI 앱 실행 → **홈**
2. **카메라** 줄에 `전면 카메라`·`후면 카메라`가 나온다(처음 한 번 권한 승인)
3. 오른쪽 **전면↔후면** 버튼으로 한 번에 바꾸거나 드롭다운에서 고른다
4. **실시간 스트리밍** → 고른 카메라 화면이 바로 나온다
5. 그 상태에서 **영상 녹화** → 갤러리 `Movies/MaMa-AI`에 mp4 저장
6. 대화 중에는 **"들어가"**, **"마마 들어가"**, **"비서 종료"**, **"라이브 들어가"** 처럼 말하면 대화가 끝나고 호출 대기로 돌아간다

### 7. 남은 것

- **안경 카메라(RTSP `:8554/ch0`) 스트리밍**은 LibVLC가 필요해 미구현이다. 안경이 도착해 Wi-Fi 경로를 확인한 뒤 카메라 목록에 "안경 카메라"로 붙이는 것이 자연스럽다
- 안경 Wi-Fi SSID·비밀번호 자동 입력은 안경 실기 확인 후 작업
- `devices/*.json`의 `features`는 실기 근거가 없어 여전히 `unknown`
- 녹화는 폰 카메라 기준이다(안경 카메라 아님)

---

## Android V4.27 · 카메라 녹화와 스마트 안경 연결 준비

**현재 USB 실기 설치 확인:** `app.glasses.voice` V4.27 (`versionCode=67`)  
**빌드 결과:** `BUILD SUCCESSFUL`, `apksigner verify` 통과, `adb install -r` 성공  
**확인 기기:** USB 디버깅으로 연결한 Galaxy 기기(SM-S926N)

이 절은 PC 중심 사용에서 **모바일(Android WebView) 단독 사용**으로 방향을 바꾸면서 진행한 작업 기록이다. PC 경로(`<a download>`)는 남아 있지만 기본 대상은 모바일이다.

### 1. 카메라 녹화 기능 추가 (`camera.js`)

휴대폰에서 보던 카메라 화면을 그대로 폰 갤러리에 영상으로 저장하는 기능을 추가했다. 새 기능을 따로 만들 필요 없이, 이미 보고 있는 스트림을 `MediaRecorder`로 녹화하는 방식이다.

- **코덱 선택:** `MediaRecorder.isTypeSupported`로 후보를 순회한다. 앱(WebView)에서는 갤러리 재생 호환을 위해 `video/mp4`를 먼저 고르고, PC 브라우저는 `video/webm`을 유지한다. 지원 코덱이 없으면 오류 대신 안내 문구를 표시한다.
- **녹화 중 촬영(`shoot()` 분리):** 휴대폰은 카메라를 두 번 열 수 없으므로, 녹화 중 `capture()`가 새 스트림을 열지 않고 **녹화 중인 스트림에서 한 장을 뜯어** 사진을 만든다. 녹화 중 사진 질문이 실패하던 문제를 막는다.
- **뷰파인더:** 녹화 중 `#cam-preview` `<video>`로 보던 화면을 계속 표시하고 경과 시간(`00:12`)을 표시한다.
- **마이크 실패 대비:** 오디오 권한·장치 문제가 있으면 영상만이라도 녹화한다.
- **저장:** blob을 128KB씩 base64로 나눠 `saveVideoBegin → saveVideoChunk → saveVideoEnd`로 네이티브에 전달한다.
- **결과 문구:** `녹화 저장 · 0분 3초 · Movies/MaMa-AI/mama-rec-....mp4`

### 2. WebView 영상 저장 경로 (`Main.java` Bridge)

Android WebView에서는 `<a download>`로 blob을 내려받는 방식이 동작하지 않는다. 그래서 Java 브리지에 저장 메서드를 추가했다.

- `saveVideoBegin(name, mime)` / `saveVideoChunk(base64)` / `saveVideoEnd()` — MediaStore `Movies/MaMa-AI`에 `IS_PENDING=1 → 0`으로 저장하고 완료 시 `Listen.logEvent("영상 저장 완료 · ...")`를 남긴다.
- 기존 단일 호출 `saveVideo()`는 하위 호환을 위해 남겨 두었다.
- **실기에서 잡은 문제:** blob을 base64 한 덩어리로 넘겼더니 `저장 실패 · bad base-64`가 발생했다. 긴 문자열이 브리지를 넘어가며 깨진 것이어서 **청크 전송**으로 바꿔 해결했다.

### 3. 스마트 안경(HeyCyan 계열) 연결 준비

구매한 제품은 **스카이 핏 스마트 AI 글라스 A1(AG-A1)** 이며, 전용 앱이 **HeyCyan**이어서 프로젝트의 `devices/heycyan.json`(서비스 UUID `de5bf728-d711-4e47-af26-65e3012a5dc7`) 계열로 판단했다. 참고 앱(`reference/Alternative-HeyCyan-App-and-SDK-main`)의 문서에서 확인한 실제 동작은 **BLE 제어 + Wi-Fi(핫스팟/Wi-Fi Direct) HTTP 전송**의 2단계이며, 블루투스만 연결하면 Wi-Fi가 자동으로 열리는 방식이 아니다.

| 단계 | 명령·경로 |
|---|---|
| 파일 전송 모드 | BLE `02 01 04` → notify `0x08`에 안경 IP |
| 목록 조회 | `http://<안경IP>/files/media.config` |
| 파일 내려받기 | `http://<안경IP>/files/<파일명>` |
| 라이브 프리뷰 | BLE `02 01 14 01` → `rtsp://<안경IP>:8554/ch0` (폴백 `:554/testH264VideoStreamer`), 종료 `02 01 15 01` |

안경 도착 전에 할 수 있는 작업을 먼저 넣어 두었다.

- **Wi-Fi 권한:** `AndroidManifest.xml`에 `ACCESS_WIFI_STATE`, `CHANGE_WIFI_STATE`, `ACCESS_NETWORK_STATE`, Android 13+ `NEARBY_WIFI_DEVICES`(neverForLocation), `usesCleartextTraffic="true"`를 추가했다. 기존에는 Wi-Fi 권한 자체가 없었다. 권한 요청 목록(`Main.java`)에도 `NEARBY_WIFI_DEVICES`를 넣었다.
- **프로토콜 데이터:** `devices/protocols.json`의 heycyan `info`에 `transfer`(명령 `[2,1,4]`, 프레임 태그 위치 `tagAt 6 / tagIp 8 / tagError 9 / ipAt 7`)와 `http`(`/files/media.config`, `/files/`)를 추가했다. **UUID·명령 바이트·HTTP 경로는 소스에 하드코딩하지 않고 이 JSON에서 읽는다.**
- **APK 자산 포함:** `app/build.gradle`의 `sharedProfiles`에서 `protocols.json`을 제외하던 설정을 제거해 앱이 프로토콜 JSON을 읽을 수 있게 했다.
- **`GlassesFrames.java` (신규, 순수 Java):** notify `0x08` → IPv4, `0x09` → 오류, `media.config` 파싱, 확장자별 video/image/audio·MIME 판별.
- **`GlassesLink.java` (신규):** BLE 연결 → characteristic notify 활성화 → 전송모드 명령 → IP 수신 → `media.config` 조회 → HTTP 다운로드 → MediaStore `Movies/MaMa-AI`·`Pictures/MaMa-AI` 저장. 광고에 서비스 UUID가 없어도 연결 후 발견한 서비스로 `protocols.json` 항목을 자동 판별한다. BLE 검색(`scan`/`devices`), Wi-Fi 접속(`joinWifi`/`leaveWifi`)도 포함한다.
- **`Main.java` 브리지:** `glassesConnect(addr, uuid)`, `glassesScan()`, `glassesTransfer()`, `glassesWifi(ssid, password)`, `glassesList()`, `glassesDownload(name)`, `glassesClose()`를 추가하고 `onDestroy`에서 연결을 정리한다.
- **단위 시험:** `tests/GlassesFramesTest.java` — IP 파싱, 오류 프레임, `0.0.0.0`, 짧은 프레임, `media.config` 파싱, MIME 판별.

### 4. 모바일 UI 버튼 (`glasses-link.js`)

설정 → 더 보기 → "음성과 카메라"의 카메라 녹화 버튼 아래에 **안경 연결 블록**을 붙였다.

| 버튼 | 동작 |
|---|---|
| 안경 검색 | BLE 10초 검색 후 발견 목록 표시(프로토콜 확인됨 / 미등록 기기 구분), 기기별 연결 버튼 |
| 안경 파일 목록 | 전송모드 요청 → `media.config` 조회 → 파일별 저장 버튼 |
| 안경 Wi-Fi 이름·비밀번호 + 안경 Wi-Fi 연결 | 안경이 연 핫스팟·Wi-Fi Direct에 폰을 접속 |
| 상태 줄(`#gl-note`) | `안경 검색 중 · 10초`, `발견 26개 · 연결할 기기를 고르세요.` 등 진행 상황 |

`dashboard.html`에 스크립트를 추가하고 `wake.js`·`android-ui.js`에 mount 호출, `dashboard.css`에 스타일을 넣었으며, `app/build.gradle`의 `sharedDashboard` 묶음에 `glasses-link.js`를 포함했다.

### 5. 이번 작업에서 실기로 확인한 것

- APK 빌드 성공 → `adb install -r` 성공 → 앱 정상 실행, 크래시 없음, WebView 스크립트 13개 모두 로드.
- 녹화: 지원 코덱에 `video/mp4` 포함, 녹화 중 `00:02` 표시, 중지 시 `Movies/MaMa-AI/mama-rec-....mp4`(1,780,496바이트) 저장.
- 저장된 파일 헤더 `ftypisom` — 정상 재생 가능한 mp4이며 MediaStore에 등록(duration 1741ms 인식).
- 모바일 버튼: 설정 탭에 버튼이 실제로 표시되고, **안경 검색**을 누르면 `안경 검색 중 · 10초` → `발견 26개` 목록까지 전 경로가 동작.

### 6. 아직 검증하지 못한 것

- **안경 연결 이후 단계**(연결 → 전송모드 → Wi-Fi → 목록 → 저장)는 안경이 아직 도착하지 않아 시험하지 못했다. 현재 검색 결과는 주변 기기(세탁기·이어폰 등)만 잡히고 모두 `미등록 기기`로 판정된다.
- **안경 Wi-Fi SSID·비밀번호**는 미확인이라 사용자가 직접 입력한다. 안경 도착 후 BLE로 알려주는 값이 확인되면 자동 입력으로 바꾸는 것이 좋다.
- **Wi-Fi Direct 접속·프로세스 네트워크 바인딩**(`WifiP2pManager`, `bindProcessToNetwork`)은 실기에서 확인하며 추가해야 한다.
- **라이브 프리뷰(RTSP)** 는 아직 구현하지 않았다. `<video>`+`MediaRecorder`만으로는 RTSP 재생이 안 되므로 LibVLC 같은 디코더가 추가로 필요하다.
- **녹화 영상은 폰 카메라 기준**이다. `devices/*.json`의 `features.photo/video`는 실기 근거가 없어 여전히 `unknown`이며, 안경으로 확인되면 근거와 함께 `confirmed`로 올린다.

### 7. 이번 작업의 검증 결과

| 검증 | 결과 |
|---|---|
| `node --check` (glasses-link.js, wake.js, android-ui.js) | 통과 |
| `node --test` | 51건 통과 / 실패 0 |
| `python bt_bridge_test.py` | 56건 OK |
| `tests/test_*.py` (프로젝트 루트를 `sys.path`에 추가해 실행) | 18건 OK |
| `javac -encoding UTF-8` (android-35 jar) — `GlassesFrames`·`GlassesLink`·테스트 | 오류 0 |
| `GlassesFramesTest` 실행 | `GlassesFrames OK` |
| Android Gradle 빌드(V4.27) + `apksigner verify` | 성공 |

> 참고: `python -m unittest discover -s tests`를 그대로 실행하면 프로젝트 루트가 `sys.path`에 없어 `ModuleNotFoundError: No module named 'bt_bridge'`가 난다. 이는 기존 환경 문제이며, 루트를 `sys.path`에 넣어 실행하면 18건 모두 통과한다. 또한 전체 `tsc --noEmit`은 기존 타입 오류 때문에 항상 실패하므로 검증에 쓰지 않는다.

### 8. 모바일 사용 방법 (V4.27)

1. 폰에서 MaMa-AI 앱 실행 → 아래 **설정** 탭 → **더 보기**.
2. **카메라 녹화:** 카메라 항목의 **● 녹화 시작** → 뷰파인더에 `녹화 중 00:12` → **⏹ 녹화 중지** → 갤러리 `Movies/MaMa-AI`에서 재생.
3. **안경 검색:** **안경 검색** → 10초 뒤 목록에서 프로토콜이 확인된 기기 옆 **연결**.
4. **안경 Wi-Fi 연결:** 안경이 연 네트워크 이름·비밀번호를 입력하고 **안경 Wi-Fi 연결**.
5. **파일 받기:** **안경 파일 목록** → 파일 옆 **저장** → 갤러리 `Movies/MaMa-AI`·`Pictures/MaMa-AI`.

---

## Android V4.15 · 이전 실기 설치 버전

**현재 USB 실기 설치 확인:** `app.glasses.voice` V4.15 (`versionCode=55`)  
**현재 APK 저장 위치:** `빌드 파일/V4.15/MaMa-AI.apk`  
**확인 기기:** USB 디버깅으로 연결한 Android 기기에서 빌드·설치·패키지 버전 확인 완료.

V4.10/V4.11 보관 APK와 현재 빌드 환경의 디버그 인증서가 달라 V4.14를 기존 앱 위에 덮어쓸 수 없었다. 이전 인증서 SHA-256은 `11acd28d26584841bec62ccc48b6d80d1ddc13cd33658b4a0e345647a5990f15`, 현재 인증서는 `1754304750d57ba6ccda7740929f24d83b112309d36d0e52d269e80190b900e1`이다. 당시 접근 가능한 고정 드라이브에서 이전 키를 찾지 못했다. APK에서 공개 인증서는 확인할 수 있지만 개인키를 복구할 수는 없다. V4.10을 제거한 뒤 V4.14를 신규 설치했고, 이후 같은 현재 서명으로 V4.15를 `adb install -r` 업데이트했다.

> 주의: 서명키가 바뀐 APK는 기존 설치본 위에 업데이트할 수 없다. 앱을 삭제하고 새로 설치하면 SharedPreferences, 기억, API 설정 등 앱 내부 데이터가 삭제될 수 있으므로 배포용 서명키는 별도로 안전하게 백업해야 한다.

### V4.14~V4.15 핵심 변경

- **로컬 연속 비서 세션 제거:** 이전에는 `비서야` 등 로컬 호출어를 한 번 통과한 뒤 별도 `while(!stopped)` 루프에서 주변 음성을 계속 질문으로 처리했다. TV 소리나 사람 대화가 계속 인식되면 로컬 비서가 오랫동안 열린 채로 잘못 응답할 수 있었다. 이 연속 세션을 제거했다.
- **12초 후속 발화 허용 제거:** 로컬 처리 뒤 다시 `until = now + 12000`을 열던 흐름을 제거했다. 이제 자동 대기에서는 호출어 없는 주변 발화를 명령으로 처리하지 않는다.
- **호출 1회 = 명령 1회:** 로컬 호출어와 질문을 함께 말하면 한 번 처리하고 즉시 호출 대기로 돌아간다. 호출어만 말하면 `네`라고 짧게 응답한 뒤 질문 한 번만 듣고 처리한다.
- **Live 호출 이름과 로컬 호출 이름 분리:** Live용 호출 이름과 로컬 대기 호출 이름을 별도로 저장한다. 로컬 기본값은 `비서`이며 설정 화면에서 한글 1~12자로 변경할 수 있다.
- **호출어 없는 주변 음성 무시:** 자동 대기에서 Live 호출어 또는 로컬 호출어가 없는 음성은 조용히 폐기한다. 로컬 오류 안내를 반복해서 읽는 현상을 줄였다.
- **기억 저장 실기 확인:** V4.14에서 약 이름이 포함된 음성 메모가 휴대폰에 기록되었고, V4.15 덮어설치 후에도 유지됐다. 개인 메모 원문은 문서에 싣지 않는다.
- **한 글자 기억 검색 개선(V4.15):** 기존 검색 토큰 처리에서 조사 제거 후 한 글자가 된 단어를 버려 `약`, `집`, `차` 같은 핵심어 검색이 실패할 수 있었다. 한 글자 한글/영문/숫자 토큰도 검색에 사용하도록 수정했다.
- **기억 도구 경로 확인:** Live 세션의 `save_memory`, `search_memory` 도구가 `Notebook.save()`와 `Notebook.search()`를 호출하며, 저장은 `commit()` 후 재조회까지 성공해야 저장 완료로 응답한다.

### 현재 권장 사용 흐름

1. Live 호출 이름을 예: `마마`로 설정한다.
2. 로컬 대기 호출 이름을 예: `루나`로 설정한다.
3. `마마야` → Live 연결.
4. `라이브 종료` → 로컬 호출 대기 복귀.
5. 주변 대화만 있는 상태에서는 반응하지 않아야 한다.
6. `루나야 지금 몇 시야` → 로컬 명령 한 번 처리 후 다시 `루나야` 호출 대기.
7. `루나야` → `네` → 질문 한 번 → 답변 후 다시 호출 대기.
8. `테스트용 약 이름은 샘플가라고 기억해 줘` 같은 가상 메모를 저장한 뒤 `기억 검색 약`, `기억 검색 샘플가`로 시험한다. 저장 후 앱을 다시 열어 조회하고, Live와 로컬을 따로 확인한다. V4.15에서 메모 보존은 확인했지만, 이 음성 검색 시나리오 전체를 실기로 재검증하지는 않았다.

### 빌드·설치 방법

프로젝트 루트에서 Windows PowerShell로 실행한다. 준비물은 JDK 17, Gradle 8.13, Android SDK 35 및 Build Tools 35.0.0이다. USB 설치에는 Platform Tools(`adb`)와 디버깅 승인된 Android 12 이상 기기가 필요하다. 앱 실행 후 마이크·주변 기기 권한을 허용하고 통화 장치를 선택한다. Live는 별도로 제공사 연결을 설정한다.

```powershell
.\glasses-android\build-pc.cmd
```

`build-pc.cmd`는 다음 순서로 동작한다.

1. `ANDROID_HOME`이 없으면 `%LOCALAPPDATA%\Android\Sdk`를 사용한다.
2. 현재 `JAVA_HOME`이 잘못되었으면 `%USERPROFILE%\.gradle\jdks\*17*` 아래 JDK 17을 찾는다.
3. `%USERPROFILE%\.gradle\wrapper\dists\gradle-8.13-bin` 아래 Gradle 8.13을 우선 사용한다.
4. 기본으로 `:app:assembleDebug --console plain`을 실행한다.
5. 빌드가 성공하면 `glasses-android/version-code.txt` 기준으로 다음 버전 번호를 계산하고 `빌드 파일/V<버전>/MaMa-AI.apk`에 복사한다.
6. `build-tools/35.0.0/apksigner.bat verify --verbose`로 APK 서명을 확인한다.
7. `update` 인자를 주면 USB 디버깅 기기에 `adb install -r`로 설치한다.
8. `update voice`를 주면 설치 후 Vosk 한국어 모델도 기기로 전송한다.

사용 예:

```powershell
# 빌드만
glasses-android\build-pc.cmd

# 빌드 + USB 연결 기기에 덮어 설치
glasses-android\build-pc.cmd update

# 빌드 + 설치 + 한국어 Vosk 모델 전송
glasses-android\build-pc.cmd update voice
```

설치 전 연결 확인:

```powershell
adb devices
adb -s <SERIAL> get-state
```

설치 버전 확인:

```powershell
adb -s <SERIAL> shell dumpsys package app.glasses.voice | Select-String 'versionCode=|versionName='
```

현재 V4.15 실기에서는 `versionName=4.15`, `versionCode=55`를 확인했다.

### 서명키 관리와 업데이트 주의

Android는 같은 `applicationId`라도 기존 앱과 새 APK의 서명이 다르면 다음 오류로 업데이트를 거부한다.

```text
INSTALL_FAILED_UPDATE_INCOMPATIBLE: Existing package app.glasses.voice signatures do not match newer version
```

개발 중에는 Android Studio/Gradle이 일반적으로 사용자 프로필의 `.android/debug.keystore`를 사용하지만, 이 파일이 재생성되거나 PC/Windows 사용자 계정이 바뀌면 이전 APK와 서명이 달라질 수 있다. 따라서 앞으로는 다음을 권장한다.

- 장기 사용할 **고정 개발/배포 keystore**를 별도로 생성한다.
- keystore 파일, alias, 인증서 SHA-256, 생성일을 README와 별도 보안 기록에 남긴다.
- 개인키 파일 자체는 Git에 커밋하지 않는다.
- 빌드 시 예상 인증서 SHA-256과 실제 APK 인증서를 비교하고 다르면 빌드를 실패시키는 검사를 추가한다.
- 설치 전에 `apksigner verify --print-certs`로 APK 지문을 확인한다.
- 데이터가 중요한 경우 앱 삭제 전 `run-as`, 앱 내 내보내기, Android 백업 가능 여부를 먼저 확인한다.

### 최근 검증 결과

```powershell
node --test
python .\bt_bridge_test.py
python -c "import sys,unittest; from pathlib import Path; sys.path.insert(0,str(Path.cwd())); runner=unittest.TextTestRunner(verbosity=2); result=runner.run(unittest.defaultTestLoader.discover('tests',pattern='test_*.py')); sys.exit(not result.wasSuccessful())"
```

아래 통과 건수는 당시 회귀 시험 기록이다. 이번 README 수정으로 빌드나 실기 시험을 다시 실행하지 않았다. 회귀 시험과 USB 설치 성공은 실제 음성 인식·호출 정확도를 보장하지 않는다.

- Android Gradle V4.14/V4.15 빌드: 성공.
- APK v2 서명 검증: 성공.
- USB 디버깅 ADB 연결: 정상.
- V4.14 신규 설치: 성공.
- V4.15 `adb install -r` 업데이트: 성공.
- Node 회귀 시험: 50건 통과.
- Python 브리지 시험: 56건 통과.
- 추가 Python 단위 시험: 18건 통과.
- 기억 파일 실기 확인: `notes.xml` 저장 내용 확인.
- Live 로그에서 `save_memory`, `search_memory` 요청 확인.

### 작업하면서 확인된 문제점

1. **호출 상태와 대화 상태가 코드에서 섞여 있었다.** 호출어 검출 뒤 별도의 무제한 로컬 루프를 시작하면 상태 머신이 복잡해지고 예상치 못한 주변 발화를 처리한다. 앞으로는 `WAIT_WAKE → WAIT_ONE_UTTERANCE → EXECUTE → WAIT_WAKE`처럼 명시적인 유한 상태 머신으로 분리하는 편이 안전하다.
2. **후속 발화 허용 시간이 여러 경로에 흩어져 있었다.** `until` 같은 전역적 시간창은 Live와 로컬의 의미가 달라지면 오동작하기 쉽다. 후속 대화가 필요하다면 Live 전용 옵션으로 제한하고 로컬 명령에는 적용하지 않는 편이 좋다.
3. **기억 검색이 단순 문자열 휴리스틱에 의존한다.** 조사 제거, 부분 일치, 짧은 단어에서 예상치 못한 누락이 생긴다. 검색어 정규화와 별도 색인을 두고 저장 시 핵심 키워드/종류/시간을 함께 기록하는 구조가 더 안정적이다.
4. **서명키 관리가 빌드 자동화 밖에 있었다.** debug.keystore가 바뀌면서 데이터 유지 업데이트 경로가 끊겼다. 앞으로는 서명 지문 검사를 빌드의 필수 단계로 넣어야 한다.
5. **실기 상태와 README가 쉽게 어긋난다.** V4.11 설명이 README 최상단에 남아 있었지만 실제 설치는 V4.15였다. 빌드 성공 시 현재 버전, APK 경로, 인증서 지문, 테스트 결과를 자동 생성하는 `BUILD-STATUS.md` 같은 파일을 만드는 것이 좋다.
6. **진단 로그는 있었지만 사용자 명령과 도구 결과 연결이 부족하다.** `save_memory 요청 → 저장 ID → 성공 여부`, `search_memory 검색어 → 결과 건수`처럼 하나의 correlation ID로 묶으면 실기 문제를 훨씬 빨리 찾을 수 있다.

### 개선 우선순위

가장 먼저 추천하는 개선은 다음과 같다.

- **고정 서명키 + 자동 인증서 검증:** 업데이트 불가 문제 재발 방지.
- **음성 상태 머신 단순화:** 호출 대기, 질문 1회, Live 세션, 중지 상태를 enum/state class로 분리.
- **기억 구조화:** 단순 문자열 대신 `id`, `text`, `createdAt`, `type`, `keywords`, `source`, `photoId` 형태로 저장하고 검색 점수를 계산.
- **기억 저장 확인 음성:** 저장 성공 시 `트레스탄 약으로 기억했어요`처럼 저장한 핵심 내용을 되읽고, 검색 실패 시 최근 기억 후보를 제안.
- **기억 수정/삭제:** `아까 약 기억을 트레스탄이 아니라 OOO로 바꿔`, `약 기억 지워`처럼 특정 항목을 수정/삭제.
- **설정 내 백업/복원:** 기억·호출 이름·장치 설정을 JSON으로 내보내고 가져오기. API 키는 별도 처리.
- **실기 자동 스모크 테스트:** ADB로 설치 후 버전, 권한, 서비스 시작, 기억 저장/검색, 로그 오류를 자동 확인.

### 추가하면 유용한 기능

- **약/복약 기억 전용 유형:** 약 이름, 제조사, 복용 시각, 메모를 구조화해서 저장하고 `내가 기억시킨 약 뭐였지?`에 정확히 답하도록 한다. 의료 판단은 하지 않고 사용자가 저장한 사실만 되돌려 주는 방식이 안전하다.
- **위치 기억:** `차 지하 2층 B12`, `열쇠 현관 서랍`처럼 물건과 위치를 별도 필드로 저장.
- **사진 기반 기억:** `이 물건 기억해` → 사진 설명 + 시간 + 사용자가 붙인 이름을 저장하고 나중에 사진/텍스트로 찾기.
- **시간 기반 기억:** `오늘 아침에 말한 약`, `어제 저장한 주차 위치`처럼 시간 범위를 검색에 반영.
- **확인 질문:** 기억 대상이 모호하면 바로 저장하지 않고 `약 이름이 트레스탄 맞나요?`처럼 한 번 확인.
- **오프라인 로컬 명령 확장:** 네트워크 없이 앱 실행, 전화 준비, 타이머, 배터리, 시간, 손전등, 최근 기억 검색까지 처리.
- **바지인(barge-in):** AI가 말하는 중 사용자가 말을 시작하면 재생을 즉시 중단하고 새 발화를 우선 처리.
- **비용/데이터 사용 표시:** Live 세션 시간, 사진 분석 횟수, 공급자별 요청량을 앱에서 확인.
- **기기별 프로필 자동 적용:** 안경/이어폰별 마이크, 출력, 예비 장치, 호출 감도 설정을 자동 복원.

### GitHub의 유사 프로젝트 활용 사례

아래는 공개 GitHub 저장소가 소개하는 기능과 활용 예시다. README에서 확인한 내용이며, 실제 사용자별 사용 빈도나 현장 성능을 확인한 것은 아니다. 기기 SDK 호환성과 라이선스를 확인하기 전 코드를 가져오지 않는다.

- **GemGlasses — `lpecom/GemGlasses`**  
  https://github.com/lpecom/GemGlasses  
  Meta Ray-Ban을 Android Gemini Live 비서로 사용하는 프로젝트다. 실시간 speech-to-speech, 필요할 때만 시각 입력, 휴대폰 액션을 결합한다. API 키를 APK에 넣지 않고 Worker에서 짧은 수명의 토큰을 발급하고, 대화 기록은 기기에만 보관하는 구조를 사용한다. README에서는 사용자 지정 wake word와 지속적 cross-session memory를 아직 범위 밖으로 두고 있어, MaMa-AI의 로컬 호출어·기억 기능은 오히려 차별화 요소가 될 수 있다.

- **VisionClaw — `Intent-Lab/VisionClaw`**  
  https://github.com/Intent-Lab/VisionClaw  
  Meta Ray-Ban + Gemini Live + 선택적 OpenClaw 액션을 결합해 `보고 듣고 행동하는` 상시형 AI 에이전트를 지향한다. 음성·시각 입력뿐 아니라 도구 실행까지 연결하며, Android/iOS 양쪽을 지원한다. 공개 저장소에서 큰 관심을 받은 사례로, 안경 AI가 단순 질의응답보다 `실제 행동을 수행하는 에이전트` 방향으로 확장되고 있음을 보여준다.

- **CopilotVision — `mkdev23/CopilotVision`**  
  https://github.com/mkdev23/CopilotVision  
  Azure OpenAI Realtime, Foundry Agents, MCP 도구 서버를 조합해 스마트 안경에서 Microsoft 365나 외부 MCP 도구를 실행한다. 사용자가 말로 기능을 가르치는 learned skills, 원격 MCP 도구 자동 발견, 발화 중 AI 응답을 취소하는 barge-in 등을 구현한다. MaMa-AI에도 `사용자가 가르친 명령`, MCP/플러그인형 도구, barge-in을 단계적으로 적용할 가치가 있다.

- **GitHub smart-glasses 생태계 전반**  
  공개 프로젝트들은 공통적으로 ① 실시간 음성, ② 필요 시 카메라/시각 입력, ③ 휴대폰 액션, ④ 외부 도구/에이전트, ⑤ 개인정보와 API 키 분리, ⑥ 폰만으로도 동작하는 fallback 모드를 중요하게 다룬다. MaMa-AI는 여기에 `로컬 호출어`, `오프라인 명령`, `기억`, `다기종 블루투스 통화 장치`를 묶는 방향이 적합하다.

### 다음 개발 추천 순서

1. 고정 keystore 도입 및 빌드 서명 지문 자동 검사.
2. 로컬/Live 음성 상태를 명시적 상태 머신으로 리팩터링.
3. 기억을 구조화 저장하고 약·위치·사진·시간 검색 테스트 추가.
4. 기억 JSON 내보내기/복원 기능 추가.
5. AI 발화 중 사용자 발화 감지 시 barge-in 구현.
6. 도구 계층을 MCP 또는 플러그인처럼 확장 가능한 인터페이스로 분리.
7. ADB 실기 스모크 테스트 스크립트 작성.
8. 장치별 오디오 프로필과 자동 복원 기능 강화.

### 이전 V4.11 작업 기록

아래 내용은 당시 기록 보존용이다. V4.11 일반판과 V4.10 복구판은 빌드되었으나 실기 설치는 확인하지 않았다. V4.11에서는 상단 음성·Live 상태 표시, 최근 120건 시스템 진단, 저장 확인과 빈 검색 처리, 촬영별 식별 및 이전 촬영 결과 혼입 방지가 추가됐다. 자세한 변경·복구 절차는 [V4.11 작업 기록](빌드/V4.11/MaMa-AI-V4.11.md)을 참고한다. 이 복구판은 현재 V4.15의 복구 수단이 아니다.

### V4.0 이후 작업 이력

| 버전 | 주요 작업 |
|---|---|
| V4.3~4.5 | 이미지 전송 방식을 조정한 뒤 별도 사진 분석 결과를 Live 도구 응답으로 전달하도록 변경. 촬영·분석 시간 측정, 분석 지연 및 오디오 경로 복구 보완 |
| V4.7 | 마이크와 스피커 선택 분리, 기기 식별 정보 저장·재연결 복원, 로컬 음성 인식과 호출 대기 흐름 개선 |
| V4.8 | 제한 문법 인식 결과가 5어절을 초과하면 종료 명령으로 처리하지 않도록 변경 |
| V4.9 | 기기 탭에서 블루투스 설정 연결, 5초 마이크 음량 시험, 스피커 확인음, 실제 입력·통화 출력 표시, 예비 출력 전환 보완. 사용 중 장치 변경은 확인 후 음성을 다시 시작하며 이전 Live 대화가 이어지지 않는다. Android가 통화용으로 제공하지 않는 출력은 제한된다. |
| V4.10 | `빌드 파일/V<버전>/`에 APK 자동 보관. V4.9 다음은 V4.10으로 표기하며 기존 `dist` 저장도 유지 |

### 빌드와 검증

- 프로젝트 루트에서 `glasses-android\build-pc.cmd`를 실행하면 **빌드만** 한다. `update` 인자는 연결 기기에 설치까지 하므로 빌드만 할 때는 붙이지 않는다. 보관된 V4.11을 사용할 때는 재빌드할 필요가 없다.
- V4.11 빌드 당시 Node 50건, Python 56+18건 통과. 원본·신규·복구 APK의 패키지명 `app.glasses.voice`와 서명 인증서 일치, 신규 APK 저장본 일치, 복구 도구의 해시 검사 통과. 실기 동작이나 복구 설치가 검증됐다는 뜻은 아니다.
- 설치 승인 후 확인: `마마야` → 서로 다른 물건 두 번 촬영 → 기억 저장·검색 후 건수 확인 → `라이브 종료` → `비서야`로 로컬 질문 → 시스템 진단에서 기록 보존과 내보내기 확인.

### V4.11에서 V4.10 기능으로 복귀

1. `빌드 파일\V4.11` 폴더 전체를 함께 보관한다. 그 폴더에서 `restore.cmd check`를 실행하면 설치 없이 복구 APK의 SHA-256만 검사한다.
2. 실제 복구는 **V4.11 일반판 설치 후에만** 진행한다. 중요한 기록을 별도 보관하고 USB 디버깅을 승인한 대상 한 대만 연결한다.
3. `restore.cmd`를 실행해 기기 번호를 확인하고 `Y`로 승인하거나 `N`으로 취소한다. 완료 후 `4.10-restore` 표시와 기억·음성·기기 설정을 점검한다.

복구는 같은 내부 번호의 이전 기능 APK로 교체하는 방식이다. 과거 데이터 복원이나 다른 버전의 범용 다운그레이드가 아니다. 실패하면 앱 삭제·초기화 없이 오류를 먼저 확인한다.

### 후속 과제 (V4.11에 포함되지 않음)

통신 장애 자동 재접속, 사진 비교·확대·재분석, 물건 위치 기억, 단기·장기 기억 분리, 기기별 자동 환경, 사용량·비용 관리, 일정·브리핑. 아래는 이전 버전 당시의 기록이다.

## Android V 4.0 · 2026-12-15

최신 실기 설치 버전은 `app.glasses.voice` **V 4.0**(`versionCode=40`)이다.

### 주요 변경 사항 (V 3.1 ~ V 4.0)

1. **호출어 분리 (`Listen.java`)**
   - **`"마마야"`**: 기존과 동일하게 즉시 **Gemini/GPT Live** 연결 (`"그만"`/`"종료"` 시 호출 대기 복귀).
   - **`"비서야"`**: 로컬 비서 연속 세션 진입. Android 내장 한국어 STT(`AndroidSpeech.java`)로 문장을 인식하며, `"그만"`/`"종료"`를 말하거나 2회 연속 무음일 때 호출 대기로 복귀.
2. **백그라운드 Live 및 촬영 안정화 (`Realtime.java`, `Main.java`, `Listen.java`)**
   - 화면을 닫거나 백그라운드로 내려도 Live가 끊기지 않도록 미확정 중간 인식(`partial`) 중지어 오탐 차단.
   - 백그라운드 사진 분석 시 Live 오디오 전용 모델(`native-audio`) 대신 일반 비전 모델(`visionModel`)이 `:generateContent`로 전달되도록 수정.
3. **대화 기록 유지 (`dashboard.js`, `live-talk.js`)**
   - 앱 재실행·새로고침 시에도 `localStorage`에 저장된 이전 대화가 대화 탭(`page===2`)에 복원되도록 `window.LiveTalk?.paint?.()` 호출 추가.
4. **설치된 모든 앱 자연어 실행 및 로컬 기기 제어 (`Commands.java`)**
   - `PackageManager`로 설치된 전체 런처 앱을 조회해 정확 일치·앞글자·포함·편집 거리(Levenshtein) 유사도 및 한글/영문 줄임말 별칭으로 매칭.
   - 앱 닫기(홈 화면 복귀), 배터리 잔량 확인, 볼륨(올려/내려/음소거), 손전등(켜/꺼), 미디어(다음/이전/일시정지/재생), 타이머 지원.
5. **자연어 기억 저장·검색 (`Notebook.java`)**
   - `기억해`/`메모해`/`저장해`/`적어둬` 저장, 최근 기억 읽기·삭제 지원.
   - 다른 로컬 명령에 해당하지 않는 자연어 질문(`"내가 어디 산다고"`, `"주차 어디에 있지"` 등)은 `Notebook.recall()`로 저장된 기억에서 조사 제거·키워드 점수 기반으로 자동 검색.

### 검증 현황
- Node.js 단위 테스트 (`node --test`): 50건 통과 / 0건 실패
- Python 단위 테스트 (`bt_bridge_test.py` + `tests/test_*.py`): 74건 통과 / 0건 실패

### 현재 미해결 이슈 (실기 로그 확인)
- **로컬 비서 2턴째 `장치 전환 실패 · 새로고침 후 다시 시작하세요 (Listen$Lost)`**
  - 1턴(`"지금 몇 시야"`) 답변 후 2턴(`"며칠이야"`)에서 `AndroidSpeech.listen()` 종료 직후 시스템이 블루투스 통신 장치를 재할당하는 동안 `selected(audio, id)`가 `false` 상태로 `Listen.say()`(`Listen.java:47`)에 진입해 `Lost` 예외가 발생하며 서비스가 중단됨.
  - 후속 수정 필요: `say()` 진입 전 통신 장치 재연결(또는 로컬 TTS 시 통신 장치 강제 실패 대신 폴백 출력) 처리.

---

## Android V 2.2 · 2026-12-15

기본 앱은 `app.glasses.voice`이며 검증한 APK는 `dist/V2.2/MaMa-AI.apk`다. [개발 기록](DEVELOPMENT.md)과 [작업 계획](GLASSES-ROADMAP.md)을 참고한다. MaMa-AI Live와 기본 앱, Android 사용자별 프로필은 권한과 API 키를 따로 관리한다.

### 로컬 호출 대기와 Live

1. **기기** 탭에서 통화용 마이크와 스피커를 확인한다. **설정**에서 API 키를 연결하고 Live와 자동 대기를 켠다.
2. **마마야**라고 한 번 부른 뒤 안내가 들리면 질문한다. 로컬에서 호출어를 인식한 뒤 Live 시작 단계에서 또 기다리던 문제를 수정했다.
3. **라이브 중지**, **라이브 정지**, **정지**, **스톱** 중 하나를 말하면 로컬 호출 대기로 돌아간다. 다시 **마마야**라고 부르면 새 Live 세션을 시작한다.
4. 대기 중에도 마이크는 켜져 있다. 완전히 끄려면 화면이나 알림에서 **중지**를 누른다. 음성 서비스의 실행 제한은 1시간이다.

호출 대기 중에는 로컬 Vosk가 호출어를 감지한다. 한국어 모델에서 호출 이름과 ‘야/아’를 분리해 인식한다. Live 중에는 로컬 중지 판정과 Gemini 입력 전사를 함께 확인한다. 중지 확정 전까지 일부 음성은 서버에 전송될 수 있다.

### 블루투스 장치 선택

- **등록된 기기**는 페어링 기록이다. **연결됨**은 Android가 통화·미디어·BLE 등의 연결을 보고한 상태다. **통화 장치 선택됨**은 앱에서 마이크와 스피커에 사용할 경로를 뜻한다. 실제 녹음 경로는 음성 시작 후 확인한다.
- 제품명과 주소를 고정하지 않는다. `AudioChoice.java`는 유효한 수동 선택, Android의 활성 통화용 블루투스 기기, 기존 선택이 유효한 블루투스 기기, 사용 가능한 다른 통화용 블루투스 기기, 휴대폰 순으로 선택한다. 장치 추가·제거와 통화 경로 변경을 감시한다.
- 두 이어폰이 모두 연결돼도 Android가 통화용으로 하나만 제공할 수 있다. 전환하려면 앱에서 음성을 완전히 중지하고 휴대폰 블루투스 설정에서 사용할 통화 장치를 선택한 뒤 **기기 → 새로고침**을 누른다. 마지막 배터리 값은 최대 30분 유지될 수 있으므로 잔량만으로 연결 여부를 판단하지 않는다.

### 검증 결과

V 2.2 설치 후 이어폰 두 대가 동시에 연결된 상황에서 삼성 블루투스 설정과 MaMa-AI의 연결 목록이 일치했고, 앱의 마이크와 스피커는 Android의 활성 통화 장치를 따라갔다. 전원이 꺼진 장치가 연결된 채 남는 현상은 확인되지 않았다.

Node 50건, Windows Python 74건, Java 장치 선택·중지어 시험과 APK 화면 시험이 통과했다. 한국어 합성 음성 15문장 × 3가지 속도에서 호출·중지 여부를 45건 모두 구분했다. 실제 착용자의 반복 호출과 재생 중 중지 성공률은 추가 검증이 필요하다.

이하 이전 버전별 기록은 당시 구현을 설명한다.

## Android 모바일 적용 현황 · v0.7

Android 12 이상에서 사용하는 개인 테스트용 앱이다. 앱 ID는 `app.glasses.voice`다. PC와 APK는 같은 대시보드와 기본 기기 프로필을 사용한다. 화면을 수정하면 다음 APK 빌드에 반영된다. PC와 휴대폰은 각자 키와 기억을 저장한다.

| 화면 | 모바일에서 구현한 내용 |
|---|---|
| 홈 | 연결된 블루투스 기기, 잔량과 수신 시각, 호출 대기, 음성 인식, 실시간 대화와 답변 재생 상태 |
| 대화 | 텍스트 질문, 음성 시작과 중지, Gemini Live와 GPT Realtime, 일반 Gemini·GPT 사진 질문 |
| 기기 | 통화, 미디어, LE 오디오, 보청기, BLE 연결 목록과 새로고침, 통화 장치와 예비 장치, 카메라와 예비 카메라, BLE 서비스 진단 |
| 기록 | 현재 화면 세션의 마이크·실시간 대화 사용 시간, 촬영 수, 잔량 변화와 최근 상태 |
| 설정 | Gemini·GPT·뮤즈 선택, 실제 응답 시험, 휴대폰 암호화 키 저장과 삭제, 호출 이름, 자동 대기, Live, 카메라 시험, 권한과 PC 업데이트 |
| 기능 모음 | 내 기억 저장·검색·삭제, 사진 및 문서 질문, 번역·회의 관련 도구. 저장한 기억은 휴대폰에 평문으로 남으며 Live가 자동 검색하지 않는다. |

### 설치와 첫 시험

1. [v0.7 디버그 APK](dist/MaMa-AI-0.7-debug.apk)를 설치한다. 마이크·카메라·주변 기기·알림 권한은 첫 실행 때 요청한다. 여러 권한 창이 차례로 나타날 수 있다. 화면 캡처를 허용하므로 공유할 때 민감한 내용에 주의한다.
2. 휴대폰 블루투스 설정에서 기기를 연결한다. 앱의 **기기 → 연결된 기기 → 새로고침**에서 표시된 연결 방식을 확인한다. **역할**에서 통화 마이크와 스피커가 함께 전환된다. 미디어나 BLE로만 연결된 장치는 통화 마이크 목록에서 제외된다. 연결 목록은 Android가 앱에 공개한 범위다.
3. **설정 → Gemini → API 키 → 연결 시험**을 누른다. 성공하면 일반 질문과 Live에 같은 키를 사용한다. 연결 시험과 음성·사진 전송에 API 요금이 발생할 수 있다.
4. **자연스러운 대화 · Live**만 켜고 홈의 **말로 대화하기**를 누르면 호출어 인식 없이 실시간 대화를 시험할 수 있다. **자동 대기**까지 켜면 로컬 한국어 모델을 준비한 뒤 호출어를 기다린다. 음성 실행 중 Live 변경은 전환 확인을 거친다.
5. 사진 질문은 휴대폰 촬영 또는 파일 선택으로 시험한다. Gemini Live 시각 질문에는 카메라 사용 동의와 전면 실행이 필요하다. 안경에서 직접 사진을 받는 기능은 별도 실기 확인이 필요하다.

### v0.6 실기 제보와 v0.7 변경

- **한국어 호출 모델 준비 실패**가 표시됐다는 제보가 있었다. v0.6은 호출 마이크 시작 및 입력 실패도 이 문구로 표시했다. v0.7은 모델 파일 14개의 크기와 CRC를 검사하고 누락·손상이 있으면 APK에서 복원한다. 모델과 인식기를 통화 장치 전환 전에 준비하고, 모델·인식기·마이크·실시간 연결 오류를 구분한다. 최초 압축 해제에 약 265MB의 추가 여유 공간이 필요하다.
- **연결된 기기 누락** 제보에 따라 통화 경로와 블루투스 연결 목록을 분리했다. 페어링만 된 장치를 연결된 것으로 표시하지 않는다. 배터리는 표준 BLE 조회 또는 Android에서 수신한 값만 표시한다. 최근 값은 최대 30분 유지한다. **기기 → 배터리 다시 조회**에서도 미확인이면 휴대폰 설정과 비교한다.
- [모의 기기 화면](dist/MaMa-AI-0.7-roles.png)은 UI 확인용이다.

### 2026-12-14 휴대폰 실기 확인

- v0.6에서 한국어 모델 로드 후 앱이 약 22초간 통화용 마이크를 사용했다. 한 세션에서 종료 0.3초 전 블루투스 출력이 수화기로 바뀌었다. 해당 시점의 예외는 이전 버전에 기록되지 않아 정확한 원인은 미확정이다.
- v0.7을 기존 앱 위에 설치했다. 홈에 기기 이름이 표시되고 기기 탭에서 동일한 헤드셋의 통화·미디어 연결과 마이크·스피커 선택을 확인했다. 한국어 모델을 읽은 뒤 마이크 입력이 시작됐고 약 55초 후에도 서비스가 실행 중이었다.
- Android 헤드셋 진단에는 잔량 90%가 기록됐지만 앱에는 잔량 미확인으로 표시됐다. 앱 수신 여부와 실제 호출어 인식, Gemini Live 응답, 통화 경로가 변경될 때의 동작은 추가 확인이 필요하다.

### PC에서 진단 및 업데이트

휴대폰에서 개발자 옵션과 USB 디버깅을 켠다. 데이터 케이블로 본인 PC에 연결해 잠금을 풀고 디버깅 허용을 누른다. PC의 `adb devices`에서 한 대가 `device`로 표시되면 앱 상태와 오류 로그를 확인할 수 있다. v0.7에서 오류를 재현한 뒤 `adb logcat -d -s VoiceService`로 실패 단계를 확인한다.

PC에서 `start-glasses.cmd`로 브리지를 실행하고 http://127.0.0.1:8778/dashboard.html 에서 **설정 → 휴대폰 업데이트 → 업데이트 대기 시작**을 누른다. v0.4 이상 앱에서 **설정 → 앱 업데이트 → PC에서 업데이트**를 누르면 PC 소스를 빌드하고 서명을 확인한 뒤 기존 앱 위에 설치한다. 테스트가 끝나면 업데이트 대기를 끈다. 자세한 확인 항목은 [개발 체크리스트](DEVELOPMENT.md)에 있다.

## 7차 진행 상황 · 2026-12-14

- **장치** — 제품명에 의존하지 않고 Windows 등록 기기, BLE, 주변 블루투스를 병렬로 검색한다. HTC NE35 연결 해제와 Y30 연결·마이크 신호를 확인했다. 안경과 이어폰 동시 사용 및 배터리 절감량은 아직 측정하지 않았다.
- **음성** — 브라우저가 소리를 감지해도 문장을 돌려주지 않는 경우가 있어 **Gemini · 음성 직접 질문**을 추가했다. PC에서 호출어를 감지한 뒤 발화별로 WAV를 전송한다. 12초는 호출어 없이 다음 질문을 할 수 있는 시간이다. 최근 3회 문답을 다음 질문과 함께 보내고 10분 뒤 버린다.
- **AI** — 설정에서 Gemini·GPT·뮤즈의 키 저장 여부와 연결 상태를 확인한다. Windows Chrome 가상 마이크와 실제 Gemini API로 “마마야 오늘 저녁 메뉴 추천해 줘”를 시험해 답변만 한 번 읽도록 요청한 것을 확인했다. 실제 Y30 착용 발화와 GPT·뮤즈의 실응답은 추가 확인이 필요하다.

### 어떤 Gemini 모델을 쓸까

현재 기본값은 `gemini-3.6-flash`다. [subtitle-glasses](https://github.com/sytnikov/subtitle-glasses)도 이 모델을 영상 자막 번역에 쓴다. [Project V](https://github.com/AryanFP/Project-V)와 [CJ](https://github.com/GhanshyamPaunikar/rayban-meta-god-mode)는 실시간 대화에 Gemini Live를 쓴다.

짧은 질문의 비용을 줄이려면 **설정 → Gemini → 모델 ID**에서 `gemini-3.5-flash-lite`를 먼저 비교할 계획이다. [Google 표준 요금](https://ai.google.dev/gemini-api/docs/pricing) 기준으로 현재 3.6 Flash보다 음성 입력 단가는 60%, 텍스트 출력 단가는 약 33% 낮다. 실제 절감액은 토큰 사용량에 따라 달라진다. Live는 양방향 음성 대화용이며 현재 질문 화면에서 모델 ID만 바꿔 사용할 수 없다. [요금표와 시험 순서](GLASSES-ROADMAP.md#gemini-models)

## 노트북 실기 검색 · Windows

1. 프로젝트의 `start-glasses.cmd`를 실행한다. 현재 PC에서는 옆 폴더의 `myai/runtime/python/python.exe`를 사용한다. 다른 PC에서는 Windows Python 3과 bleak, WinRT 장치 열거 및 라디오 모듈이 필요하다. 직접 실행하려면 Windows에서 `python bt_bridge.py 8778` 실행 후 http://127.0.0.1:8778/dashboard.html 을 연다. HTML 파일 직접 열기는 데모용이다.
2. 안경이나 이어폰을 검색 가능한 상태로 만들고 **기기 → 기기 검색**을 누른다. 등록 기기, BLE, 주변 일반 블루투스를 동시에 조회한다. 먼저 도착한 목록부터 표시하며 각 요청은 최대 45초 대기한다. 같은 이름이라도 주소나 연결 방식이 다르면 각각 보여 준다. Windows 등록 목록은 현재 오디오 연결을 보장하지 않는다.
3. **Windows 장치 추가**에서 이어폰을 페어링하고 **소리 설정**에서 이어폰을 입력·출력 장치로 선택한다. Windows 마이크 테스트와 출력 테스트를 각각 진행한다. 앱에서 오디오 경로를 강제로 전환하지 않는다.
4. 안경이 BLE 신호를 보내면 해당 항목의 **BLE 연결**을 누른다. 일반 블루투스 목록에만 보이면 Windows 페어링을 시도할 수 있다. 일반 오디오 연결만으로 카메라와 배터리 정보를 사용할 수 있는지는 알 수 없다. BLE 연결 상태는 기기 탭에서 확인하고 해제한다.
5. 프로젝트의 PC 사진 설명은 여전히 모의 동작이다. 실제 안경 제어는 연결 후 제공하는 서비스와 특성을 확인하고 호환되는 기능만 추가한다. M88의 `desktop/src/m88suite/core/ble_client.py`와 CyanBridge의 `HeyCyanBleMicrophone.kt`는 각각 특정 기기의 구현 사례다. 기기 검색에는 해당 모델명이나 전용 서비스가 필요 없다.

### 이어폰 바꾸기

**기기 → 블루투스 오디오**에서 Windows에 등록된 일반 블루투스 오디오 기기를 확인한다. 주변 검색 없이 약 3.5초마다 갱신한다. **연결 끊기**는 해당 기기의 연결을 종료하며 등록 정보는 유지한다. **새 이어폰 추가**는 Windows 장치 추가 창을 열고, **Windows에서 연결**은 기존 장치의 연결을 관리할 Windows 설정을 연다. 목록에 없는 LE 오디오 기기도 **Windows 연결 관리**에서 확인한다.

기기 변경 시 진행 중인 음성 인식을 멈춘다. 새 기기를 연결한 뒤 **소리 설정**에서 기본 출력을, **호출 마이크**에서 새 입력을 선택하고 음성을 다시 시작한다. 블루투스 연결 상태와 기본 오디오 장치는 다를 수 있다.

### Gemini 자동 호출 대기

홈이나 기기에서 호출 마이크를 선택하고 **Gemini · 음성 직접 질문** → **“마마야” 자동 대기**를 켠다. 동의한 호출 이름과 마이크를 이 브라우저에 기억한다. 마이크 권한이 유지되면 다음 방문에도 다시 듣는다. 브라우저가 오디오 시작을 보류하면 화면을 한 번 누른다.

- “마마야 오늘 저녁 메뉴 추천해 줘”처럼 한 번에 말하거나, “마마야”만 말하고 화면에 **질문 대기 중**이 표시되면 12초 내에 질문한다. 질문 음성을 그대로 읽지 않고 답변만 재생하도록 요청한다.
- 홈·기기 화면에서 마이크를 사용한다. 자동 대기를 켜면 창을 가리거나 최소화해도 계속 듣는다. 설정·기록으로 이동하면 중지하고, 돌아오면 다시 대기한다. **음성 중지**, 마이크 변경, 인식 방식 변경 또는 한 번 질문으로 전환하면 자동 대기가 해제된다.
- 호출어 감지는 노트북에서 처리한다. 호출로 판정한 발화와 후속 음성이 Gemini에 전송될 수 있다. 잘못 감지되면 주변 소리도 전송되거나 API 요금이 발생할 수 있다.

### PC 이어폰 단독 시험

홈 → **이어폰 테스트 · 마이크와 소리** → 마이크 허용 후 장치 확인. 권한 확인 시 기본 마이크를 잠깐 연 뒤 닫는다. 이어폰 입력과 출력을 각각 고른다. **5초 입력 확인** 중 말해서 신호를 확인하고 **시험음 듣기**로 이어폰에서만 들리는지 확인한다. 이 시험은 녹음을 저장하거나 전송하지 않는다. 장치 변경 시 다시 선택한다.

홈 또는 기기 → **마이크 목록** → **호출 마이크**에서 이어폰을 선택 → **음성 시작** → 동의 후 **호출 대기 중**을 확인한다. 홈 시험에서 선택한 입력도 호출 마이크에 반영된다. 입력 트랙 지정을 지원하지 않는 브라우저에서는 Windows와 브라우저 기본 입력을 이어폰으로 설정한다. 시험음 출력 선택은 대화에 적용되지 않는다. 홈 입력칸에서 ‘마마야 지금 몇 시야’, ‘마마야 오늘 며칠이야’를 시험한다. 변경한 호출 이름이 있으면 그 이름을 쓴다. 두 답은 PC 시간으로 계산한다. 기본 **로컬 한국어 · 시간과 날짜**는 음성 시작 후 선택한 마이크의 16 kHz 음성을 짧은 발화 단위로 이 PC의 브리지에 보내 처리한다. 마이크를 켠 동안 호출 전 소리도 처리하며, 음성 파일을 저장하지 않는다. 말한 뒤 약 1초 쉰다. 제한된 명령 사전을 쓰므로 비슷한 소리를 잘못 인식할 수 있다. **브라우저 · AI 자유 질문**을 선택하면 동의 후 외부 음성 인식 서비스에 호출 전 음성도 전송될 수 있다. 음성 합성은 기본 출력으로 나가므로 이어폰 분리 전 중지한다. 실제 AI 질문은 설정에서 연결 시험을 마쳐야 한다.

가상 장치 회귀 시험은 Playwright와 Chromium이 설치된 환경에서 프로젝트 루트의 `python3 tests/earbuds_browser.py`로 실행한다. 음성 인식 결과는 모의 입력한다.

로컬 모델과 라이브러리는 Git에 포함하지 않는다. 다른 Windows PC에서는 브리지에 쓰는 Python으로 프로젝트 루트에서 `python -m pip install --target build/voice vosk==0.3.45`를 실행하고 [Vosk 한국어 모델](https://alphacephei.com/vosk/models) 중 `vosk-model-small-ko-0.22`를 프로젝트 루트에 같은 이름의 폴더로 압축 해제한다. Windows Chrome에서 한국어 합성 음성을 가상 마이크로 넣어 시간·날짜 응답을 확인했다. 실제 이어폰 발화는 별도 확인이 필요하다.

## 1차 — PC에서 모바일 UI 검증
1. GitHub M88 Suite의 기기 정보와 CyanBridge의 기능 구분을 출처와 함께 보관한다. 공개 코드 중 웹에서 단독 검증 가능한 부분만 분리하고 SDK 바이너리는 포함하지 않는다.
2. `dashboard.html`을 브라우저에서 직접 연다. 별도 설치 없이 모바일 폭으로 표시한다. 스타일·동작은 `dashboard.css`, `dashboard.js`에서 수정하고 새로고침한다.
3. 안경 상태 → 그냥 물어보기 → 사진 설명·대화 통역·영상 번역·회의 기록 → 답변·기록 순으로 시연한다. 기능 카드는 예시다. 5차의 연결 시험과 연결 후 텍스트 질문은 외부 요청이다.
4. 확인 기준: 기기 전환, 질문별 답변, 기록 재열람, 설정 변경, 작은 화면 스크롤. 실제 기기 측정과 예시 데이터를 분리한다.

## 2차 — Android 실기 연동 목표 (검증 전)
- 실물 모델·펌웨어·기본 앱을 확인하고 기기별 어댑터를 선택한다. 모델명만으로 칩을 확정하지 않는다.
- Kotlin에서 통화 오디오 입출력, BLE 상태, 사진 1장 수신, Wi-Fi와 인터넷 동시 연결을 순차 검증한다.
- 동의한 입력만 중계 서버로 보내고 비밀키는 서버에만 둔다. 이미지 질의 → 음성 응답 → 실시간 대화 순서로 확장한다.
- 녹음·촬영 표시, 중지 및 삭제, 접근 권한 거부와 연결 끊김 처리 후 배포한다.

## 참고 저장소
- https://github.com/mur1ll0/m88-suite (MIT, 일부 Apache-2.0 유래 구성 포함)
- https://github.com/FerSaiyan/Alternative-HeyCyan-App-and-SDK (원본 Apache-2.0, 외부 SDK 별도 조건)
- https://github.com/ebowwa/HeyCyanSmartGlassesSDK (독점 SDK, 재배포 전 허가 확인)

## 3차 — 내려받은 소스 분석 및 실기 검증 계획

`reference/` 아래 압축 해제본 기준. 빌드·실물·API 호출 미검증. 줄 번호는 현재 사본 기준이다.

| 저장소 | 근거 | 적용 판단 |
|---|---|---|
| m88-suite-main | README.md:3,28,118 / Android DeviceManager.kt:185–210,264–303 | BK7258 사례. 시스템 헤드셋 오디오와 안경 Wi-Fi 소켓을 분리. 첫 시험은 파일 목록과 preview만 사용하고 원본 삭제 금지. MIT 및 Beken 유래 부분 고지 확인. |
| Alternative-HeyCyan-App-and-SDK-main | BluetoothCommunicationRoute.kt:91 / GeminiLiveVisionController.kt:146,197,397 / GeminiLiveClient.kt:316–354,1347 | 통신 장치 선택과 음성·JPEG 전송 분리. HeyCyan BLE 마이크 사용 중 사진 전송에 따른 음성 누락 주의. |
| 같은 저장소 | OpenAiCompatible.kt:34–37,121–122 / LICENSING.md:5–19,41 | Chat Completions 호환 이미지 요청. 실시간 음성 경로와 구별. 원본 Apache-2.0, MoYoung GPL-3.0 등 개별 조건 확인. |
| HeyCyanSmartGlassesSDK-main | android/GlassesSDKSample/app/libs/glasses_sdk_20250723_v01.aar / README.md:195 | Kotlin 예제와 바이너리 SDK 구분. 배포 권리 확인 전 앱에 포함하지 않는다. |
| cookbook-main | quickstarts/Get_started_LiveAPI.py:158,234,302–305 | 음성 재생·프레임 획득·송신 분리 참고. Android 드라이버 아님. |

### 실기 통과 기준 (아직 미실행)
- [ ] 모델명·기본 앱·펌웨어를 기록하고, 기기별로 가능한 기능만 표시한다. 센서와 저장장치 부품 번호는 증거 없으면 미확인으로 둔다.
- [ ] 휴대폰과 안경 마이크를 구별해 녹음 원본 및 안경 재생을 확인한다. 제조사 앱 종료 후 재연결도 비교한다.
- [ ] 사용자 발화 종료 후 사진 한 장을 수신한다. 오래된 사진 재사용 여부, 마지막 단어 누락, 인터넷 유지 여부를 확인한다.
- [ ] 동의 후 사진+질문 한 건을 중계 서버로 전송하고 답변을 안경에서 재생한다. 실패 시 음성만 사용하거나 재촬영을 안내한다.
- [ ] 이후 실시간 전송과 물리 버튼을 별도 검증한다. 기기별 연결 시간·사진 수신 시간·첫 답변 시간을 분리해 기록한다.

## 4차 — 개인 호출과 다기종 지원 (이 절이 기존 데모 설명보다 우선)

목표: 제조사 호출어에 의존하지 않는 한국어 대화, 기기별 최대 기능 활용, Gemini/GPT/뮤즈 선택. 기존 안경 펌웨어 호출어를 덮어쓰는 방식이 아니라 앱이 받을 수 있는 오디오에서 독립 감지한다.

### 현재 PC 데모
- dashboard.html → 설정 → 이름(조사 제외) 저장. AI 선택과 이름은 브라우저 저장소 사용 가능 시 유지한다. 기기·기록은 세션 한정.
- 홈에서 `마마야` 시험 → 12초 안에 `사진 설명` 시험 또는 `마마야 사진 설명` 한 번에 입력. `별아`처럼 아/야 모두 인식. 호출 판정 시험이며 실제 사진은 전송하지 않는다.
- 음성 시작은 선택 사항. 선택한 마이크 또는 브라우저 기본 입력을 사용하며 외부 음성 인식 서비스 전송 가능. 지원·권한 필요. 발화 확정 뒤 판정하고 합성음 재생 중 인식 결과를 무시한다. 홈과 기기 사이에서는 유지한다. 기록·설정으로 전환하거나 창을 숨기거나 인식이 끝나면 다시 시작한다. 기록 재생은 예시 답변 기준.
- 기기 탭의 프로필은 참고값이며 자동 탐지하지 않는다. 사진 요청은 실제 JPEG 대신 모의 응답으로 처리한다. `node --test glasses.test.cjs`로 순서와 실패 분기를 검증한다.

### 이후 개발 순서 / 통과 조건
1. Android 기기 진단: 사용자가 선택한 페어링 기기의 모델·펌웨어·하드웨어 버전, 오디오 입력/출력, 배터리, 버튼, 사진, 영상, 파일 동기화, 설정 기능을 각각 확인. 부품은 근거와 함께 기록. 프로필별 지원/미확인/미지원 구분, 미등록 기기는 표준 오디오부터 검증. 인증·SDK·펌웨어 제한은 호환표에 기재한다.
2. 호출: 사용자 동의, 마이크 표시와 중지 버튼을 갖춘 Android 전경 서비스에서 로컬 호출어 감지 → 즉시 짧은 응답 → 후속 발화 대기 → 시간 만료. 호출 전 음성은 서버로 보내지 않는다. 화면 잠금·재연결·오인식·배터리·응답 지연 및 기존 호출어 충돌을 측정한다. 상시 입력이 없는 기기는 버튼 또는 폰 마이크 선택 제공.
3. HeyCyan: 음성 끝과 마지막 버퍼 확정 → 사진 요청 직렬화 → 수신 제한시간 적용 → 오디오 복구 확인 → 응답. 사진 실패 시 음성 유지·재촬영 안내. 발화 중 사진이 필요한 경우 폰 마이크 전환 동의를 받고 실패 시 순차 모드로 복귀한다. 전송 중 기기가 보내지 않은 음성은 복원할 수 없다. 동일 문장 반복 시험으로 마지막 단어 누락·복구시간·화각 변화 비교.
4. AI 어댑터: 사용자가 고른 공급자에만 동의한 질문/이미지 전송. 서버에서 인증 관리, 취소·오류·비용 안내. Gemini Live와 OpenAI 음성/이미지 경로 각각 시험. 공급자 전환 시 전송 대기 자료를 폐기한다.

## 5차 — 실제 텍스트 API / Android 잠금 호출 (이 절 우선)

PC에서 `start-glasses.cmd` 실행 → 설정 → AI 선택 → API 키 입력 → 연결 시험. 기본 모델은 계정에서 허용된 모델 ID로 바꿀 수 있다. [Gemini](https://aistudio.google.com/apikey), [GPT](https://platform.openai.com/api-keys), [뮤즈](https://dev.meta.ai/docs/authentication)는 각각 해당 제공사의 키를 쓴다. 뮤즈는 Meta Model API의 Muse Spark 텍스트 요청을 지원한다. 개인 뮤즈 앱의 대화 기록은 불러오지 않는다.

[AI 설정 바로 가기](http://127.0.0.1:8778/dashboard.html#ai)에서 세 제공사의 상태를 함께 확인한다. 상단의 ‘연결됨 · 사용 중’은 현재 탭에서 응답 시험을 통과하고 질문 대상으로 선택된 제공사다. ‘답변 생성 중’은 요청을 기다리는 상태다. 설정에 표시된 시험 답변은 지난 시험 시각의 결과이며 **응답 재시험**을 누르면 새 요청을 보낸다. 로컬 시간·날짜 응답은 AI 연결을 검증하지 않는다.

각 연결 시험은 실제 요청이며 과금될 수 있다. 성공한 키는 Windows 사용자 계정의 DPAPI로 암호화해 %LOCALAPPDATA%/MyAI-Glasses에 제공사별로 저장한다. 새로고침 후 ‘키 저장됨’은 마지막 확인 시점의 상태이고 다음 요청이 성공하면 ‘연결됨’으로 바뀐다. **키 삭제·해제**는 선택한 제공사의 로컬 저장본을 삭제한다. 제공사 웹사이트의 키는 폐기하지 않는다. 요청은 로컬 브리지의 `/ai`를 거쳐 선택한 제공사에만 전달된다. 실제 인증과 응답은 키 입력 후 확인한다.

Gemini 연결 후 기본인 **Gemini · 음성 직접 질문**은 Chrome 음성 인식 대신 마이크 신호를 16 kHz WAV로 전송한다. **한 번 질문**은 동의 후 호출어 없이 한 문장만 보내고 마이크를 끈다. **음성 시작**은 로컬에서 호출어를 감지한 발화와 12초 내 후속 발화를 보낸다. 발화는 각각 최대 8초이며 소음에 따른 오인식과 추가 비용이 발생할 수 있다. 홈에서 `마마야 안녕`을 입력하거나 브라우저 모드에서 음성 시작에 동의할 수도 있다. 브라우저 음성 인식 서비스는 호출 전 음성도 처리할 수 있다. 마지막으로 수락한 질문부터 12초 동안 호출어를 생략할 수 있다. 각 AI 요청에는 해당 질문만 포함한다. 사진 카드는 모의 기능이다.

Android는 PC UI와 별개인 실험 앱이다. `glasses-android`를 Android Studio에서 열고 JDK 17, Gradle 8.11.1, SDK 35로 동기화(래퍼 미포함). Android 12+에서 설치 후 한 번 열고, Vosk 한국어 모델을 별도 확보하여 압축 해제한 내용(am, conf 등의 폴더)이 기기의 `Android/data/app.glasses.voice/files/ko/` 바로 아래 오도록 배치한다. 예: 개발 기기에서 `adb push <모델폴더>/. /sdcard/Android/data/app.glasses.voice/files/ko/` . 한국어 TTS도 필요. 모델 파일, 라이선스, 의존성 호환성, 빌드 및 실물은 미검증.

안경을 통화 가능 상태로 페어링 → 앱의 장치 새로고침 및 권한 허용 → 장치와 한글 이름 선택 → 로컬 호출 시험으로 시작 → 알림에서 안경 마이크 대기 확인 후 잠그기 → 이름+야/아 발화 → 응답 후 12초 안에 질문. 알림에서 중지하고 API 모드로 바꿔 재시작한다. 질문 텍스트만 제공사에 전달하며 매 요청은 독립적이다. 잘못 호출하면 주변 대화도 질문으로 전송될 수 있다. 1시간 제한, 연결 손실 시 지정한 예비 장치로 전환을 시도하고 예비 장치가 없거나 반복 실패하면 중단, 부팅 시 자동 실행 안 함. 배터리 소모와 통화 간섭 확인 필요. BLE 전용 압축 음성은 미지원. Android 앱은 OS 통화 장치 선택과 실제 Bluetooth 녹음 경로를 확인하나 장치 주소가 없으면 동일 기기 여부는 별도 검증 필요.

근거: 다운로드한 CyanBridge BluetoothCommunicationRoute.kt 54,84,91,155행. 신규 구현은 Android 12 이상으로 제한하고 구형 SCO 분기 제외. 최신 원격 저장소와 차이 미확인. PC 단위 테스트: `node --test ai.test.cjs glasses.test.cjs` (네트워크 호출 없음).

## 6차 — 음성 장치 전환과 스마트폰 명령

`Main.java`에서 장치와 별칭을 설정하고 `Listen.java`에서 녹음 경로를 확인한다. `Commands.java`가 로컬 명령을 처리한다. Android는 소스 작성 단계이며 빌드·실기 검증 전이다.

| 기능 | 코드에 반영한 동작 | 남은 확인 |
|---|---|---|
| 음성 | 통화용 이어폰·안경 또는 폰 선택. 연결 손실 시 지정한 예비 장치로 전환 시도 | 양방향으로 각각 끄고 새 호출과 입출력 확인. 전환 중 답변 노출 점검 |
| 앱·음악·설정 | 앱 별칭 등록 후 음성 요청 → 알림을 눌러 열기 | 잠금·미설치 처리. 음악 재생 제어는 별도 |
| 전화 | 등록 번호 별칭으로 전화 앱 열기. 직접 확인 후 발신 | 첫 시험은 번호만 확인하고 취소 |
| 긴급 폰 카메라 | 버튼으로 열거나 음성 요청 후 알림으로 기본 카메라 열기 | 셔터는 직접 누름. 자동 촬영·이미지 분석 미구현 |
| 뮤즈 | 웹 로그인 링크, 설치 앱 별칭 실행, 시스템 공유 창으로 질문 전달 시도 | 공유 대상 지원 여부와 공식 답변 수신 경로 확인. 계정 연동 없음 |

## 다음 작업 순서

- [x] Windows 이어폰 검색·전환, 마이크 진단, 제공사별 키 저장·복원, Gemini 직접 음성 질문과 자동 호출 대기
- [ ] Y30 착용 상태에서 답변 1회 재생 확인 → Flash-Lite 비용·한국어 품질 비교 → Live 선택 모드 시험

- [x] PC 미리보기, 호출·사진 순서 모의 처리, Gemini/GPT 텍스트 요청 코드 및 로컬 테스트 6건
- [x] Android 전경 서비스·로컬 호출·장치 전환·스마트폰 명령 소스 작성
- [ ] Android 빌드 → Vosk 설치 → 이어폰 단독 잠금 호출 → 양방향 전환 → 폰 단독 시험
- [ ] Android 명령별 알림·취소·권한 확인, Gemini/GPT 실제 응답과 음성 출력, 뮤즈 공유 시험
- [ ] 배터리 잔량 기반 전환·재연결 복귀·동의 기반 3단계 전환 검토
- [ ] 기종별 진단과 BLE·Wi-Fi 연결, 안경 촬영과 이어폰 동시 사용, HeyCyan 음성 누락 측정
- [ ] 실시간 음성·이미지·영상, 통역·회의 기록, MyAI 개인 비서 연동, 인증·라이선스 점검 후 APK 배포

`reference/`는 별도 다운로드한 분석 자료로 Git에 포함하지 않는다. 미리보기용 `vendor/m88-suite/` 데이터와 라이선스는 함께 관리한다.

### 사진 질문

- "카메라 사용"을 켜면 Live 대화 중 보이는 것을 물을 때 Gemini가 `take_photo`를 호출하고, 앱이 사진 한 장을 찍어 보낸다. 어떤 말에 찍을지는 코드에 적지 않고 모델이 판단한다.
- 카메라는 브라우저가 보는 장치 중에서 고른다(`camera.js`). 노트북 웹캠과 Windows에 연결한 휴대폰 카메라를 쓸 수 있고, 안경 카메라도 같은 `capture()` 계약으로 붙일 예정이다.
- 보낸 사진은 답변 위에 표시하고 저장하지 않는다. 발화별 모드에서는 아직 사진을 보내지 않는다.
- 상태 줄 아래 "최근 상태 기록"에 최근 상태 12개를 시각과 함께 남긴다.

## 2026-12-14 작업 기록 · 사진, 화면, 기기

### 음성 (오전)

- 말투를 해요체로 바꾸고 최근 3회 문답을 10분 동안 이어 보낸다.
- Gemini Live 대화(`live-talk.js`, 모델 `gemini-4-live`). 키는 브리지에만 두고 8779 포트로 중계한다. 20초 조용하면 끊고 최대 5분이다.
- 자동 대기를 켜면 창이 가려져도 호출어를 듣는다. 선택한 마이크는 `glasses.mic.v1`에 기억하고, 여러 탭 중 한 탭만 마이크를 쓴다.
- 홈 카드에 연결된 기기의 배터리를 표시한다(`GET /battery`).
### 사진 질문

- `camera.js` 추가. 브라우저가 보는 카메라 중 하나를 골라 사진 한 장을 찍는다. 휴대폰은 Windows의 "연결된 카메라"로 붙여 시험했다.
- Live 대화 중 보이는 것을 물으면 Gemini가 `take_photo`를 호출해 자동으로 찍는다. 사진이 전달된 뒤에 답하도록 지시했다.
- 찍은 사진과 Live 대화 글자는 대화 탭에 표시한다. 파일로 저장하지 않는다.

### 화면

- 탭을 홈·대화·기기·기록·설정으로 나눴다. 대화 기록(최근 20개)은 대화 탭에만 쌓이고 탭을 옮겨도 남는다.
- 대화 "지우기", 기록 "기록 초기화", "측정 다시 시작" 버튼을 추가했다.
- 기록 탭에 "기기 사용 상태"(마이크 열림 시간, Live 횟수와 시간, 사진 수, 기기별 배터리 변화)와 "최근 상태 기록"(60개)을 둔다.
- 폰트를 Pretendard로 바꾸고 설정을 스위치와 드롭다운으로, 대화를 좌우 말풍선으로 바꿨다.
- 배터리 조회 간격을 4분으로 늘렸다.

### 기기 추가 개편

- BLE 연결은 3회까지 다시 시도한다. 연결한 기기는 "내 기기"(`glasses.devices.v1`)에 저장하고 2분마다 자동 재연결한다(5번 연속 실패하면 중지).
- 연결 직후 이름, 제조사, 모델, 펌웨어·하드웨어·소프트웨어 버전, 일련번호, 제조사·제품 번호를 읽어 `devices/seen/`에 저장한다. 제품명으로 판정하지 않는다.
- 일반 블루투스 오디오의 새 기기는 목록에서 누르면 Windows 창 없이 등록한다(`POST /audio/pair`). HTC NE35로 확인했다. 실패하면 Windows 창을 연다.
- 연결됨은 초록, 등록됨은 파랑, 새 기기는 회색으로 표시한다.

### 확인 상태

- Node 자동 시험 45건 통과. Python 단위 시험은 오전 이후 다시 돌리지 않았다.
- `tests/earbuds_browser.py`, `tests/auto_wake.py`는 화면 개편을 반영하지 않아 실패할 수 있다.
- BLE 연결 뒤 `devices/seen/`에 파일이 생기는지는 아직 실기로 확인하지 못했다.
- 등록됐지만 꺼져 있던 기기는 앱에서 바로 연결하지 못하고 Windows 연결 창을 연다.
- 안경은 아직 도착하지 않았다. 카메라 드라이버 등록표(`CAMERA_DRIVERS`)는 비어 있다.

## 2026-12-15 작업 기록 · Live 전사, 사진, 버전 표시

### 화면 상단 빌드 버전 표시

이전에는 빌드 시각까지 표시했다. 현재 Android에서는 앱 이름 옆에 `V 2.2` 형식의 버전만 표시한다.

### Live 대화가 채팅에 남지 않던 원인과 수정

| # | 증상 | 원인 | 수정 |
|---|---|---|---|
| 1 | 전사문이 JS에 한 번도 안 옴 | `Main.echo`가 `window.Phone`을 확인했는데 `android-ui.js`는 `const Phone`(전역 렉시컬)이라 `window`에 없다 | `Main.java:408` → `typeof Phone!=='undefined'&&Phone.talk` |
| 2 | AI 답변이 화면에서 지워짐 | 입력 전사마다 `Main.echo(heard,"")`로 `said`를 빈 값으로 덮어씀 | `Realtime.java:116,118` — 누적 답변을 함께 전달 |
| 3 | "지금 / 지금 몇 / 지금 몇시"가 여러 줄로 쌓임 | `live-talk.js` `reply()`가 조각마다 새 턴으로 처리 | 조각 병합(이전 조각의 접두사면 교체) |
| 4 | 같은 문답이 두 번 출력 | `Listen.java`에서 echo를 두 번 호출 | 한 번만 호출 |

전사 옵션은 `Realtime.java:76`에서 `inputAudioTranscription`·`outputAudioTranscription`을 켠다. 전사문 수신은 `adb logcat -s LiveText`에서 `내말:` / `AI말:`로 확인한다.

### 사진이 잠깐 보이고 사라지던 원인과 수정

| # | 증상 | 원인 | 수정 |
|---|---|---|---|
| 1 | 찍은 사진이 곧 사라짐 | `live-talk.js`의 `paintTalk()`이 매번 `#cam-shot`을 제거. 답변 전사가 조각조각 올 때마다 실행됐다 | 제거 줄을 없애고 사진은 대화 기록(`cur.shot`)에 넣어 다시 그린다 |
| 2 | 사진이 대화 기록에 안 남음 | `camera.js`는 `#cam-shot` 하나만 관리 | `android-ui.js` `photo()`가 `LiveTalk.shot()`으로 기록에도 전달 |
| 3 | Gemini가 "아무것도 안 보인다"고 답함 | 사진 전송 직후 바로 `toolResponse`를 보내 서버가 디코딩 전에 답을 만든다 | `Realtime.java:53` — PC와 같이 `Thread.sleep(1200)` 후 응답 |

### 카메라·앱 실행·기억 관련 수정

- **카메라 목록 실패** — `Main.java:83`가 `hasWindowFocus()`를 요구해 알림·키보드가 뜨면 `deny()`가 됐다. 포커스 조건을 없애고 카메라·마이크를 각각 포함 여부로 승인한다.
- **촬영 실패** — `Main.java:138` `capture()`도 `hasWindowFocus()`를 요구해 8초 타임아웃 뒤 빈 JPEG를 보냈다. 요청은 포커스와 무관하게 전달한다.
- **실패 사유가 안 보임** — `camera.js`·`android-ui.js`의 `catch{}`가 예외를 버렸다. `catch(e){note('카메라 실패 · '+e.name+' '+e.message)}`로 화면에 표시한다.
- **앱 실행 권한** — `Commands.java`가 앱 별칭 등록 전에는 무조건 실패했다. 별칭이 없으면 설치된 앱을 이름으로 직접 검색(`resolve()`)한다.
- **말로 기억 저장** — `Notebook.java:27`이 `"기억해 "`로 시작해야만 저장했다. `"이거 기억해"`, `"기억해줘"`를 받도록 정규식을 넓혔고, Live 모드에서도 `Listen.java`가 `Notebook.command`를 먼저 거친다.

### 진단 로그

```powershell
adb logcat -s VoiceService      # 호출어 인식과 상태 전이
adb logcat -s LiveText          # Live 전사문 (내말 / AI말)
adb logcat -s WebConsole        # 화면 JS 오류 (onConsoleMessage)
adb logcat -s CAMERA_PHOTO       # 촬영 실패 사유
```

`Main.java:63`에서 `WebView.setWebContentsDebuggingEnabled(true)`를 켰다. PC 크롬에서 `chrome://inspect`로 폰 화면의 DOM을 직접 볼 수 있고, 포트 포워딩으로 `http://127.0.0.1:9222/json`에 붙여 화면 상태를 확인했다.

### 남은 문제

- 폰에서 Pretendard 폰트가 적용되지 않는다. `Main.java`의 CSP(`style-src 'self' 'unsafe-inline'`)가 `cdn.jsdelivr.net`을 막는다. 폰트를 APK에 넣거나 CSP에 주소를 추가해야 한다.

## 빌드와 설치 방법

빌드는 `glasses-android/build-pc.cmd` 하나로 끝난다. Gradle 경로와 JDK를 스크립트가 직접 찾으므로 환경 변수를 미리 잡을 필요가 없다.

```powershell
cd F:\test\스마트앱\glasses-android
.\build-pc.cmd              # 빌드 + 서명 확인만
.\build-pc.cmd update       # 빌드 + USB 연결된 폰에 설치
.\build-pc.cmd update voice # 빌드 + 설치 + 한국어 호출 모델 전송
```

스크립트가 하는 일은 순서대로 다음과 같다.

1. `ANDROID_HOME`이 없으면 `%LOCALAPPDATA%\Android\Sdk`로 잡는다.
2. `%USERPROFILE%\.gradle\jdks\*17*`에서 JDK 17을 찾아 `JAVA_HOME`으로 쓴다.
3. Gradle 8.13(`.gradle\wrapper\dists\gradle-8.13-bin`)을 찾고, 없으면 `gradle.bat`을 쓴다.
4. `:app:assembleDebug --console plain`으로 빌드한다.
5. `build-tools\35.0.0\apksigner.bat verify --verbose`로 서명을 확인한다.
6. `update` 인자가 있으면 `adb install -r app\build\outputs\apk\debug\app-debug.apk`로 덮어 설치한다.
7. `voice` 인자가 있으면 `vosk-model-small-ko-0.22`를 `/sdcard/Android/data/app.glasses.voice/files/ko/`로 보낸다.

빌드 결과물은 `glasses-android/app/build/outputs/apk/debug/app-debug.apk`다.

### 빌드할 때 함께 묶이는 파일

`app/build.gradle`의 `Sync` 작업이 PC 소스를 APK 안으로 복사한다. **PC 화면 파일을 고치면 다음 APK 빌드에 그대로 반영된다.**

| 작업 | 원본 | APK 안 위치 |
|---|---|---|
| `sharedDashboard` | 루트의 `dashboard.html`, `dashboard.css`, `dashboard.js`, `android-ui.js`, `toolbox.js`, `glasses-core.js`, `glasses-scan.js`, `live.js`, `live-talk.js`, `camera.js`, `glasses-link.js`, `mock-glasses.js`, `wake.js`, `ai.js`, `vendor/*/vectors.js` | `assets/web` |
| `sharedProfiles` | `devices/*.json` (`protocols.json` 포함 — 안경 프로토콜 JSON도 APK에 들어가야 해서 제외 설정을 없앴다) | `assets/devices` |
| `speechAssets` | `vosk-model-small-ko-0.22.zip` | `assets` |

`preBuild.dependsOn`으로 묶여 있어 빌드 전에 자동 실행된다. 그래서 **루트의 JS를 고치고 APK만 다시 빌드하면 폰에도 반영된다.** 반대로 폰에서 동작이 그대로면 상단 버전 번호가 바뀌었는지부터 확인한다.

### 버전과 빌드 설정

Android 12 이상을 지원한다. `minSdk 31`, `targetSdk 35`, `compileSdk 35`를 사용한다. 버전은 [Windows에서 APK 빌드](#windows에서-apk-빌드) 절차로 자동 증가한다.

## 참고한 GitHub 프로젝트 (`reference/`, Git 제외)

- **Alternative-HeyCyan-App-and-SDK (CyanBridge)** — 연결 직후 서비스 목록으로 통신 방식을 판별하고 기기 정보를 읽는다(`GattServiceProbe.kt`). HeyCyan 계열은 전용 요청(0x43)으로 블루투스 칩과 Wi-Fi·카메라 칩 버전을 받는다. 안경 질문은 기기 내 AI가 기본이고 Gemini Live는 요청할 때만 시작한다. 통역, 실시간 자막, 회의 요약, 사진 일기, 보행 보조, 목소리 등록 기능이 있다.
- **HeyCyanSmartGlassesSDK** — HeyCyan 안경용 SDK.
- **m88-suite** — 조작은 BLE(0x54 프레임), 영상은 안경 Wi-Fi(UDP 7180 / TCP 7150), 명령은 TCP 7100, 사진은 FTP. 영상 640×480, 초당 5~13장, 약 3m.
- **cookbook** — Gemini Live API 예제.

가져올 것: 서비스 목록 기반 자동 판별(제품명 미사용, 방식 표는 데이터 파일), 통역과 회의 기록, 목소리 등록.
### Windows에서 APK 빌드

프로젝트 루트의 `build-mama.bat`를 더블클릭한다. 기존 빌드 환경의 JDK 17, Gradle 8.13과 Android SDK 35를 쓴다. 자동 실행에는 `build-mama.bat quiet`를 쓴다.
기본 앱과 Live 앱을 한 번에 빌드하고 서명을 검사한다. `dist/V2.2/`처럼 버전별 폴더에 `MaMa-AI.apk`와 `MaMa-AI-Live.apk`를 저장하며 설치는 따로 한다.
Gradle에서 APK 빌드에 성공하면 `glasses-android/version-code.txt` 값이 1 증가한다. 두 앱을 함께 빌드하면 같은 번호를 쓴다. 9 다음은 10이며 화면에는 V 0.9 다음 V 1.0으로 보인다. 후속 서명 검사나 복사에 실패해도 이미 빌드한 번호는 유지된다.
기존 앱을 업데이트하려면 같은 패키지와 같은 서명 키가 필요하다. Live 앱과 기본 앱, Android 사용자별 프로필은 설정과 권한을 따로 관리한다.
