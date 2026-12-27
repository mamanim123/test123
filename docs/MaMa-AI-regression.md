# MaMa-AI 기능 의존성과 다음 작업 확인표

2026-12-22 · 5.40 브랜치 · V5.82 Live (222) · SM-G977N Android 12

## USB 실기 재시험

### GitHub 구현 대조와 전송모드 정정 · 2026-12-22

홍삼원 시험은 BLE로 384×288 JPEG를 받았다. Wi-Fi를 통한 원본 파일 다운로드는 성공하지 않았다. Wi-Fi 영상에서 이미 받은 한 장을 사용하는 경우에만 새 BLE 사진 전송이 생략됐다. 아래 두 작업은 독립적으로 검증한다.

1. **대화 속도** — [CyanBridge Live 영상 처리](https://github.com/FerSaiyan/Alternative-HeyCyan-App-and-SDK/blob/89b745cf987a29fe38a4ec37e40816254ee7b50f/android/CyanBridge/app/src/main/java/com/fersaiyan/cyanbridge/ai/live/GeminiLiveVisionController.kt#L263-L298)는 최근 프레임을 선별해 Live에 직접 전달하고 같은 장면 재전송을 줄인다. [같은 구현의 제한값](https://github.com/FerSaiyan/Alternative-HeyCyan-App-and-SDK/blob/89b745cf987a29fe38a4ec37e40816254ee7b50f/android/CyanBridge/app/src/main/java/com/fersaiyan/cyanbridge/ai/live/GeminiLiveVisionController.kt#L523-L526)은 긴 변 768px, 허용 나이 3초다. MaMa의 Realtime.java는 sendFrame으로 영상도 보내지만 안경에서는 streaming 분기에서 제외하고 take_photo가 별도 vision.ask를 기다린다. 실측 11.51초 중 10.745초가 이 분석이다. 단순 장면 질문은 최신 영상으로 Live가 바로 답하게 하고, 읽기·번역·정밀 확인은 별도 분석하는 방식의 비교 시험이 필요하다. 오래된 사진이나 화면이 없는 상태에서 추측하지 않도록 한다.
2. **원본 파일** — [CyanBridge의 전송모드 선택](https://github.com/FerSaiyan/Alternative-HeyCyan-App-and-SDK/blob/89b745cf987a29fe38a4ec37e40816254ee7b50f/android/CyanBridge/app/src/main/java/com/fersaiyan/cyanbridge/media/sync/GlassesMediaSyncCoordinator.kt#L245-L250)과 [SDK 호출](https://github.com/FerSaiyan/Alternative-HeyCyan-App-and-SDK/blob/89b745cf987a29fe38a4ec37e40816254ee7b50f/android/CyanBridge/app/src/main/java/com/fersaiyan/cyanbridge/media/sync/GlassesMediaSyncCoordinator.kt#L850-L860)을 대조했다. 프로젝트의 glasses_sdk_20250723_v01.aar에서 LargeDataHandler.syncHeartBeat(4)는 명령 0x45에 04 01을 넣는다. glassesControl은 명령 0x41을 쓴다. V5.82의 GlassesLink.transferFrame은 transfer.wire가 있으면 heartbeat를 우선한다. 기존 문서의 전송 시작 해석은 잘못됐다. 프로필의 transfer.command를 SDK 제어로 전달하고 P2P 피어 연결, 안경 IP, 파일 목록, 새 원본 저장을 차례로 확인해야 한다. 영상용 heartbeat는 유지한다.

[M02S 측정 사례](https://gist.github.com/vortex1024/2a9e0bada7692900a3bb4285362d8a2a)는 첫 영상 패킷까지 8.7~13.7초가 걸렸다. [M02 안드로이드 사례](https://github.com/jacob-kruger-work/heycyan_live_stream)는 초당 최대 한 장을 추출한다. 두 사례 모두 이 안경에서의 AI 응답 시간 보장은 아니다. 다음 비교는 같은 장면과 질문으로 영상 미연결·연결 완료를 나눠 명령 시작부터 첫 음성까지 측정한다.

12월 22일 20:41~20:54 KST. Live 앱에 첫 질문을 자동 입력했다. Gemini Live 연결 확인과 일반 사진 분석 시험을 먼저 진행했고, 이후 세 번의 Live 대화에서는 별도 photoAsk를 호출하지 않았다. 일반 사진 시험은 PhotoQuestion의 음성 읽기를 사용한다. 초기의 짧은 답변 두 번과 상세 답변 한 번은 이 시험 기록이다. 실제 마이크 발화를 글로 바꾸는 단계는 검증하지 않았다.

| Live 장면 | 분석용 JPEG | 이미지 확보 | 분석 | 도구 요청부터 첫 음성 | 결과 |
|---|---|---:|---:|---:|---|
| 용기와 파란 상자, BLE | 384×288, 19,648B | 22.748초 | 8.194초 | 31.64초 | 검은 발 그림·파란 상자 일치 |
| 동일 질문, 연결된 Wi-Fi 영상 | 800×600, 61,972B | 0.003초 | 10.745초 | 11.51초 | 흰색·남색 용기와 발 그림·상자 일치 |
| 장면 교체, BLE | 384×288, 16,733B | 19.172초 | 13.458초 | 33.28초 | 빨간 홍삼원 상자 판독. 주변 약틀은 사진으로 확인 불가 |

- 새 장면은 20:52:56.603 촬영 도구 호출 → 20:53:15.783 수신 완료 17/17 → 20:53:29.242 분석 완료 → 20:53:29.881 음성 시작 → 20:53:44.242 음성 종료. 촬영 요청과 음성 시작이 각각 한 번이었다. 갤러리 파일과 WebView 대화 이미지의 SHA-256이 일치했다. 원격 서버 내부의 해시를 확인한 것은 아니다.
- 일반 BLE 촬영 5건에서 셔터 명령 후 썸네일 수신까지 3.97~5.48초였다. 안경 통화 오디오가 작동한 Live의 20패킷 사례에서 순서 불일치 로그가 54개, 교체 장면의 17패킷에서 44개였다. 오디오와 BLE 전송의 상호 영향은 같은 장면에서 출력·입력 경로를 바꿔 추가로 비교해야 한다.
- 영상 세 차례 모두 1600×1200 첫 프레임을 받았다. 첫 시험에서 WebView 전달 160회가 약 49초간 관찰됐다. 영상 중 일반 촬영은 중지 안내로 차단됐고 중지 후 촬영은 성공했다. Live는 Realtime에서 약 891ms 전에 들어온 영상을 분석했다. 영상 시작부터 첫 프레임까지 10~12초는 위 도구 실행 시간에 포함되지 않는다.
- BLE 파일 연결은 성공했다. 전송 단일 요청은 15초 후 시간 초과, 2.4초 간격으로 재요청했을 때는 마지막 요청 15초 후 한 번 시간 초과했다. 목록은 IP 없음으로 실패했다. 영상 세션에서 동일 기기의 파일 목록 HTTP 연결도 거부됐다. 파일 연결에서 SDK로 재연결한 뒤 약 4.23초 만에 촬영이 완료됐다.
- 임시 Android 계측 앱으로 설치된 V5.82의 Commands.handle과 PhoneTools를 실행했다. 현 위치 2회, 현재 날씨, 군산시 삼학동과 서울특별시 지정 날씨, USD 환산, 군산시청 후보 1건과 휴대폰 배터리 반환을 확인했다. 네트워크 위치 제공자는 비활성 상태였다. 값의 독립적인 정확도와 음성 인식, 길안내 완료까지 검증한 시험은 아니다. 계측 앱은 제거했다.
- 재시작 후 안경 자동 재연결과 Main 화면 1개를 확인했다. 시험 종료 시 Live·마이크·영상은 꺼졌고 안경 카메라는 선택된 상태였다. 안경 분리 후 이어폰 자동 전환, 실제 호출어와 사용자가 보고한 이중 음성의 재현, Wi-Fi 원본 저장은 남아 있다.

## 현재 설치와 권한

- 실기 패키지는 `app.glasses.voice.fieldtest`다. 실행 컴포넌트는 `app.glasses.voice.fieldtest/app.glasses.voice.Main`이다. 일반 APK는 병행 빌드만 했다. 두 패키지는 설정과 데이터를 공유하지 않는다.
- 설치본과 Live APK의 SHA-256은 `a8b0f7e286d2ed3ceec5ff240bd2c6a7a258a304f5de926ef05711662a4859b0`이다. PC가 바뀌면 인증서 지문부터 비교한다. 다른 서명으로 업데이트할 수 없는 경우 자동 삭제하지 않는다.
- Windows에서 `glasses-android\build-pc.cmd both`는 두 APK를 빌드하고 서명을 확인한다. `live`는 Live만 빌드한다. `update`는 새 Live 빌드와 USB 설치까지 진행한다. 빌드마다 버전이 올라간다. 기존 APK만 설치할 때는 프로젝트 루트에서 `adb install -r -g "빌드 파일\V5.82\MaMa-AI-Live.apk"`를 사용한다.
- 개발용 USB 설치는 앱이 요청하고 기기가 부여할 수 있는 실행 권한을 모두 허용한다. Android 12에서 카메라·마이크·연락처·전화 발신·전화 받기·정밀 위치·대략 위치·블루투스 검색·연결을 확인했다. Android 13 이상 알림·주변 Wi-Fi 권한은 실기 미확인이다.
- 수동 APK 설치는 Android 승인창을 사용한다. 거절한 권한은 기기 탭의 전체 권한 확인에서 다시 요청할 수 있다. 지도 자동 조작은 설정 → 접근성 → 설치된 앱 → MaMa-AI 지도 조작에서 별도로 켠다. 기기 전체 위치 설정과 접근성은 USB 권한 부여로 바뀌지 않는다.

## 변경 시 같이 검사할 기능

| 변경 영역 | 직접 의존하는 기능 | 완료 확인 |
|---|---|---|
| 패키지·서명·업데이트 | PC 브리지, 앱 데이터, Vosk 경로, WebView | 설치 패키지 하나, 버전·해시 일치, 업데이트 전후 설정 유지 |
| BLE 연결·해제 | 배터리, 재연결, 촬영, 영상 시작 | SDK 로그 3줄, 재실행 시 중복 연결 없음, 해제 후 재연결 |
| 파일 전송 | 프로필, PhotoPackets, GATT 쓰기, P2P 검색, 영상 세션 | CRC·길이, 중복 시작 및 종료 후 송신 취소, IP → 목록 → 새 파일 검증 |
| 사진·영상 | 셔터, 패킷 순서, JPEG 검사, RTSP, Live | 사진 → 영상 → 질문 → 영상 중지 → 재촬영, 저장 시각·해상도 확인 |
| 음성·장치 | 호출어, Live, 음악, HFP, 오디오 복구 | 이어폰 분리·재연결, 중지 후 로컬 마이크 복귀, 중복 명령 없음 |
| 위치·날씨 | 권한, Fused/GPS, 지오코딩, 지도 | 현 위치와 지정 지역을 구분해 Live·로컬 각각 시험, 위치 꺼짐과 권한 거부 구분 |
| 지도·전화 | 장소 후보, 길안내, 접근성, 연락처 | 후보 선택과 취소, 접근성 비활성 상태의 대체 안내, 실제 발신 없이 확인 |
| 기록·도구 | WebView 저장소, 사진, 대화, 기억, 번역, 환율 | 재실행 후 기록, 질문과 답변 연결, 오류 안내 및 재시도 확인 |

## 반복 가능한 점검

1. 변경 전후 `git status -sb`에서 미추적 Java·XML·시험도 확인한다. 이 회차의 전체 작업 트리는 커밋되지 않았다. 기존 삭제 상태였던 freeze.test.cjs의 동결 검사 3개는 regression.test.cjs에 포함했고 호출어 검사는 wake-diagnostics.test.cjs에 있다.
2. 루트에서 `node --test`, `python3 -B -m unittest bt_bridge_test`, `python3 -B -m unittest discover -s tests -p "test_*.py"`를 실행한다. Node 22에서는 `node --test --experimental-test-isolation=none *.test.cjs`로 루트 개별 시험 수를 확인했다. USB 촬영·파일 전송은 자동 실행하지 않는다.
3. JDK 17에서 tests의 각 *Test.java와 같은 이름에서 Test를 뺀 앱 소스를 함께 컴파일하고 `java -ea`로 실행한다. 이번에 AudioChoice, AudioPairs, GlassesFrames, H264Rtp, LiveFrames, MapPlan, MusicGate, PhotoPackets, SceneQuestion, StopWord, VoiceRequest가 통과했다.
4. `adb shell pidof app.glasses.voice.fieldtest`의 결과로 `adb forward tcp:9223 localabstract:webview_devtools_remote_<PID>`를 설정한다. 새 프로세스가 뜨면 다시 연결한다. live-cdp.cjs는 기기, 버전 코드, PID, 대시보드 개수를 대조한다. 촬영 스크립트는 카메라를 실제 조작하므로 수동 실행한다.
5. 원본 덤프 분석에는 `node snoop/apk/snoop/cmd-summary.cjs <CFA경로>`와 `node snoop/apk/snoop/analyze-shot-fail.cjs <CFA경로>`를 사용한다. 12월 22일 old.cfa에서 49,384개 레코드와 BC 후보 1,157개, 촬영 10회를 재현했다. 덤프의 절대 시각과 폰 시각은 대조 전까지 동일하다고 가정하지 않는다.

## 남아 있는 작업 순서

1. 새 설치에 사용자가 설정을 다시 넣은 뒤 안경 연결과 촬영·영상 왕복을 먼저 확인한다. 과거 평균 26.28초와 비교할 때 촬영·수신 시간과 AI 분석 시간을 나눠 잰다.
2. 안경 앱에서 대기, 영상, 앨범, 원본 저장을 분리 캡처한다. 기존 덤프의 IP 알림 4건은 모두 영상 시작 후였다. 다운로드한 파일이 같은 시점의 새 사진인지 확인한다.
3. SDK 송신·콜백·수신 번호를 대조해 중복 원인을 구분한다. 동결된 촬영 상수와 JPEG 조건은 그대로 둔다.
4. 실내외 위치·날씨, 지도 전환 직후 위치, 종료 직후 도구 취소, 장치별 오디오를 검증한다. 버튼과 설정 변경은 독립된 반복 실측을 확보한 다음 프로필에 반영한다.

[교체 전 로그·대화와 스누핑 정밀 분석](MaMa-AI-audit-2026-12-22.md)
