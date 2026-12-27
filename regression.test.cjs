const test=require('node:test'),assert=require('node:assert/strict'),fs=require('node:fs');
const read=p=>fs.readFileSync(p,'utf8');
const sdk='glasses-android/app/src/main/java/app/glasses/voice/HeyCyanSdk.java';
const listen='glasses-android/app/src/main/java/app/glasses/voice/Listen.java';

// V5.39 동결 기준선 · 촬영→썸네일 상수와 isJpeg 규칙이 흔들리지 않았는지 검사한다.
test('V5.39 동결: 촬영 상수 유지',()=>{
 const s=read(sdk);
 assert.match(s,/PHOTO_TIMEOUT_MS\s*=\s*10000/);
 assert.match(s,/PHOTO_MAX_TRIES\s*=\s*1/);
 assert.match(s,/PHOTO_SETTLE_MS\s*=\s*250/);
});

test('V5.39 동결: isJpeg 매직바이트·끝마커 유지',()=>{
 const s=read(sdk);
 const i=s.indexOf('private static boolean isJpeg');
 assert.ok(i>0,'isJpeg 가 있어야 한다');
 const body=s.slice(i,i+400);
 assert.match(body,/0xFF/);
 assert.match(body,/0xD8/);
 assert.match(body,/0xD9/);
});

test('V5.39 동결: SDK 연결 로그 3줄 문구 유지',()=>{
 const s=read(sdk);
 assert.match(s,/SDK 연결 시작/);
 assert.match(s,/SDK 블루투스 연결됨/);
 assert.match(s,/SDK 준비 완료 · ready=true/);
});

test('지역 날씨와 현재 위치를 로컬 및 Live 모두 지원한다',()=>{
 const java=name=>read(sdk.replace('HeyCyanSdk',name));
 assert.match(java('Commands'),/PhoneTools.weather\(service,VoiceRequest.weatherPlace\(raw\)\)/);
 assert.match(java('Realtime'),/PhoneTools.weather\(appContext,.*optString\("area"\)/);
 assert.match(java('RealtimeSchema'),/"area",\s*prop\("STRING"/);
 assert.match(java('PhoneTools'),/LocationManager.FUSED_PROVIDER/);
});
test('원본 파일 전송과 영상의 프로필 경로를 분리한다',()=>{
 const profiles=JSON.parse(read('devices/protocols.json'));
 const wired=profiles.filter(p=>p.info?.transfer?.wire);
 assert.ok(wired.length);
 for(const p of wired){
  assert.equal(p.info.frame.crc,'CRC-16/MODBUS');
  assert.ok(p.info.transfer.frame.ipLen>0);
  assert.ok(p.livePreview.start.length && p.livePreview.stop.length);
  assert.equal(p.info.transfer.wire.header,'control');
  assert.ok(Number.isInteger(p.info.snapshot.control));
  assert.ok(p.info.transfer.command.length);
  assert.equal(p.info.transfer.wire.payload,undefined);
 }
});
test('USB 업데이트는 Live 빌드에 실행 권한을 부여한다',()=>{
 const build=read('glasses-android/build-pc.cmd');
 assert.match(build,/"update" set "TASKS=:app:assembleFieldTest"/);
 assert.match(build,/install -r -g "%APK%"/);
 const main=read(sdk.replace('HeyCyanSdk','Main'));
 for(const p of ['ACCESS_FINE_LOCATION','ACCESS_COARSE_LOCATION','READ_CONTACTS','CALL_PHONE','ANSWER_PHONE_CALLS'])
  assert.ok(main.includes('list.add('+p+')'),p);
});
test('실기 시험은 대시보드가 여러 개면 중단한다',()=>{
 const {livePage}=require('./live-cdp.cjs');
 const page={type:'page',url:'https://appassets.androidplatform.net/dashboard.html',webSocketDebuggerUrl:'ws://localhost'};
 assert.equal(livePage([page]),page);
 assert.throws(()=>livePage([page,page]));
 assert.throws(()=>livePage([]));
});
test('스누핑 시각 하위 32비트가 순환해도 5초 간격을 유지한다',()=>{
 const time=require('./snoop/apk/snoop/snoop-time.cjs');
 const b=Buffer.alloc(16);
 const before=0x00e00000ffffffffn;
 b.writeBigUInt64BE(before,0);
 b.writeBigUInt64BE(before+5000000n,8);
 assert.equal(time(b,8)-time(b,0),5);
});
