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

// 호출어 대기 상태를 로그만으로 구분할 수 있어야 한다(승인/후보무시/텍스트없음/비호출어).
test('호출어 대기 진단 카운터가 남는다',()=>{
 const s=read(listen);
 assert.match(s,/호출어 대기 상태 · 승인/);
 assert.match(s,/wakeEmpty\+\+/);
 assert.match(s,/wakeOther\+\+/);
 assert.match(s,/wakeBlip\+\+/);
});
