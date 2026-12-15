const test=require('node:test'),assert=require('node:assert/strict'),g=require('./glasses-core.js');
test('호출과 후속 질문',()=>{assert.equal(g.parse('마마','안녕'),null);assert.equal(g.parse('마마','마마 야!').question,'');assert.equal(g.parse('별','별아 사진 설명').question,'사진설명');assert.equal(g.mode(g.parse('별','사진 설명',true).question),1);assert.equal(g.valid('<a>'),false)});
test('음성 종료 전에 촬영 금지 및 중복 거절',async()=>{const run=g.createTurn(),log=[];let release;const result=run({profile:g.adapters.mock,finishSpeech:()=>new Promise(r=>release=r),photo:()=>log.push('photo'),reply:x=>log.push(x.speech)});assert.deepEqual(log,[]);await assert.rejects(run({}));release('last word');await result;assert.deepEqual(log,['photo','last word'])});
for(const i of [1,2])test('실패·미지원 음성 보존 '+i,async()=>{let calls=0;const r=await g.createTurn()({profile:i===1?g.adapters.mock:g.adapters.standard,finishSpeech:()=>42,photo:()=>{calls++;throw Error()},reply:x=>x});assert.ok(r.reason);assert.equal(r.speech,42);assert.equal(calls,i===1?1:0)});
test('AI 없이 시각과 날짜만 로컬에서 응답한다',()=>{
 const now=new Date(2026,11,14,15,20);
 assert.match(g.localReply('지금 몇 시야?',now),/3:20/);
 assert.match(g.localReply('오늘 며칠이야',now),/12월 14일/);
 assert.equal(g.localReply('내일 몇 시에 비 와?',now),'');
});
test('로컬 음성 인식의 띄어쓰기와 날짜 조사 처리',()=>{
 const input=g.parse('마마','마마 야 오늘 이 며칠 이 야');
 assert.match(g.localReply(input.question),/^오늘은/);
 assert.match(g.localReply('오늘은 무슨 요일이야'),/^오늘은/);
});

test('등록되지 않은 기기의 촬영 요청은 표준 어댑터에서 차단',async()=>{
 assert.deepEqual(Object.keys(g.adapters),['standard','mock']);
 let shot=false;
 await g.createTurn()({profile:{adapter:'other',photo:true},finishSpeech:()=>1,photo:()=>{shot=true},reply:x=>x});
 assert.equal(shot,false);
});
