# 작업 규칙

* 제품명, 제품별 UUID, 제품별 명령을 소스에 직접 쓰지 않는다. devices/\*.json 프로필에만 둔다.
* 기기 판정은 광고 서비스 UUID, 제조사 ID 순으로 하고 이름은 보조로만 쓴다.
* 프로필에 없는 기기는 표준 기능(통화 오디오, 표준 배터리, 기기 정보)만 켠다.
* 기능 상태는 confirmed, unknown, unsupported 중 하나이며 confirmed에는 실기 근거를 적는다.
* 카메라와 버튼은 어댑터로 구현한다. 어댑터는 glasses-core.js의 createTurn 계약을 따른다.
* 실기에서 확인하지 않은 제품의 어댑터는 만들지 않는다.
* PC와 Android는 같은 프로필 JSON을 읽는다.
* 브리지 기본 포트는 8778이다.
* 변경 후 node --test와 Python 단위 시험을 모두 통과시킨다.



AGENTS.md 규칙을 따른다. 새 제품 어댑터(M88, HeyCyan)는 만들지 않는다.



1\. glasses-core.js의 profiles 배열을 제거하고 devices/\*.json으로 옮긴다.

&#x20;  형식: id, label, adapter, match{serviceUuids, manufacturerId, namePattern},

&#x20;  features{audio, battery, photo, button, video}, evidence, note.

&#x20;  features 값은 confirmed / unknown / unsupported만 허용한다.

2\. bt\_bridge.py에 GET /profiles (devices/와 devices/user/ 병합)와

&#x20;  GET /services (현재 BLE 연결의 서비스·특성 UUID와 속성 목록)를 추가한다.

3\. POST /profiles/save는 기존 POST와 같은 Host·Origin 검사를 거쳐

&#x20;  devices/user/<id>.json에만 쓴다. id는 \[a-z0-9-]만 허용한다.

4\. 기기 탭에 "이 기기를 프로필로 저장"을 추가한다. /services 결과로 초안을 만들고

&#x20;  모든 기능은 unknown으로 시작한다.

5\. 기기 판정은 serviceUuids, manufacturerId, namePattern 순서다.

&#x20;  일치하는 프로필이 없으면 표준 기능만 켜고 "카메라 미확인"으로 표시한다.

6\. 어댑터 등록표를 만들고 standard와 mock만 등록한다. createTurn 계약은 유지한다.

7\. glasses-scan.js와 bt\_bridge.py의 기본 포트 8777을 8778로 맞춘다.

8\. do\_GET에도 Host 검사를 넣는다.

9\. 프로필 불러오기, 판정 순서, 잘못된 id 거부, 미등록 기기 처리를 시험으로 추가하고

&#x20;  기존 node 45건, Python 56건과 6건이 모두 통과하는지 확인한다.



