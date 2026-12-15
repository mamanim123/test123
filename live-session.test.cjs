const test=require('node:test'),a=require('node:assert/strict'),L=require('./live.js');

// 실제 WebSocket 없이 계약만 검증하는 가짜 소켓.
const sockets=[];
class Fake{
 constructor(url){this.url=url;this.sent=[];this.readyState=0;sockets.push(this)}
 send(d){this.sent.push(JSON.parse(d))}
 close(){this.readyState=3}
 open(){this.readyState=1;this.onopen?.({})}
 msg(o){this.onmessage?.({data:JSON.stringify(o)})}
 last(){return this.sent.at(-1)}
}
const factory=u=>new Fake(u);
const tick=()=>new Promise(r=>setTimeout(r,15));

async function ready(over={}){
 sockets.length=0;
 const s=L.createSession({model:'gemini-2.5-flash',key:'k',socket:factory,...over});
 const p=s.connect(),cur=sockets.at(-1);
 cur.open();cur.msg({setupComplete:{}});
 await p;
 return {s,cur};
}

test('connect: setup 전송 후 ready',async()=>{
 const {s,cur}=await ready();
 const setup=cur.sent[0].setup;
 a.equal(setup.model,'models/gemini-2.5-flash');
 a.deepEqual(setup.generationConfig.responseModalities,['AUDIO']);
 a.equal(setup.tools[0].functionDeclarations.length,4);
 a.equal(s.state(),'ready');
 a.ok(!cur.url.includes('k')||cur.url.includes('key='));
});

test('ready 전 전송은 거부',async()=>{
 sockets.length=0;
 const s=L.createSession({model:'m',key:'k',socket:factory});
 const p=s.connect(),cur=sockets.at(-1);
 cur.open();
 a.throws(()=>s.sendAudio(new Float32Array([0])),/준비되지/);
 cur.msg({setupComplete:{}});await p;
 a.equal(s.state(),'ready');
});

test('오디오는 PCM16 16kHz base64로 전송',async()=>{
 const {s,cur}=await ready();
 s.sendAudio(new Float32Array([0,1]));
 const audio=cur.last().realtimeInput.audio;
 a.equal(audio.mimeType,'audio/pcm;rate=16000');
 a.equal(Buffer.from(audio.data,'base64').length,4);
});

test('영상은 1fps 게이트를 지킨다',async()=>{
 const {s,cur}=await ready();
 a.equal(s.sendVideo('data:image/jpeg;base64,AAAA',1000),true);
 a.equal(s.sendVideo('data:image/jpeg;base64,AAAA',1600),false);
 a.equal(s.sendVideo('data:image/jpeg;base64,AAAA',2000),true);
 const chunk=cur.last().realtimeInput.mediaChunks[0];
 a.equal(chunk.mimeType,'image/jpeg');a.equal(chunk.data,'AAAA');
 a.throws(()=>s.sendVideo({},3000),/JPEG/);
});

test('텍스트 턴 전송',async()=>{
 const {s,cur}=await ready();
 s.sendText('안녕');
 a.deepEqual(cur.last().clientContent.turns[0].parts,[{text:'안녕'}]);
 a.equal(cur.last().clientContent.turnComplete,true);
});

test('툴 호출은 onTool 결과로 응답',async()=>{
 const seen=[];
 const {s,cur}=await ready({onTool:async c=>{seen.push(c.name);return {ok:true,value:1}}});
 cur.msg({toolCall:{functionCalls:[{id:'1',name:'traduzir',args:{texto:'hi'}}]}});
 await tick();
 a.deepEqual(seen,['traduzir']);
 a.deepEqual(cur.last().toolResponse.functionResponses[0],{id:'1',name:'traduzir',response:{ok:true,value:1}});
});

test('툴 예외는 error 응답으로 회수',async()=>{
 const {cur}=await ready({onTool:async()=>{throw Error('boom')}});
 cur.msg({toolCall:{functionCalls:[{id:'2',name:'capturar_visao',args:{}}]}});
 await tick();
 a.equal(cur.last().toolResponse.functionResponses[0].response.error,'boom');
});

test('비정상 종료는 재연결, 정상 종료는 안 함',async()=>{
 const events=[];
 const {cur}=await ready({retryDelay:0,onEvent:e=>events.push(e.type)});
 cur.onclose({code:1006});
 await tick();
 a.equal(sockets.length,2);
 a.ok(events.includes('reconnect'));

 sockets.length=0;
 const b=await ready({retryDelay:0});
 b.s.close();
 await tick();
 a.equal(sockets.length,1);
 a.equal(b.s.state(),'closed');
});

test('재시도 한도를 넘으면 더 연결하지 않는다',async()=>{
 const {cur}=await ready({retryDelay:0,maxRetries:1});
 cur.onclose({code:1006});await tick();
 a.equal(sockets.length,2);
 sockets.at(-1).onclose({code:1006});await tick();
 a.equal(sockets.length,2);
});
