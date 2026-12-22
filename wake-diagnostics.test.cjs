const test=require('node:test'),assert=require('node:assert/strict'),fs=require('node:fs');
const read=p=>fs.readFileSync(p,'utf8');
const listen='glasses-android/app/src/main/java/app/glasses/voice/Listen.java';

// 호출어 대기 상태를 로그만으로 구분할 수 있어야 한다(승인/후보무시/텍스트없음/비호출어).
test('호출어 대기 진단 카운터가 남는다',()=>{
 const s=read(listen);
 assert.match(s,/호출어 대기 상태 · 승인/);
 assert.match(s,/wakeEmpty\+\+/);
 assert.match(s,/wakeOther\+\+/);
 assert.match(s,/wakeBlip\+\+/);
});
