const test=require('node:test'),a=require('node:assert/strict'),L=require('./live.js');
test('엔드포인트와 모델 검증',()=>{
 a.match(L.url('gemini-2.5-flash'),/^wss:\/\/generativelanguage\.googleapis\.com\//);
 a.throws(()=>L.url('../x'));a.throws(()=>L.url(''))});
test('setup 메시지: 오디오 응답 + 툴 4개',()=>{
 const s=L.setup({model:'gemini-2.5-flash',system:'한국어 비서',language:'ko-KR'}).setup;
 a.equal(s.model,'models/gemini-2.5-flash');
 a.deepEqual(s.generationConfig.responseModalities,['AUDIO']);
 a.equal(s.generationConfig.speechConfig.languageCode,'ko-KR');
 a.equal(s.systemInstruction.parts[0].text,'한국어 비서');
 const decl=s.tools[0].functionDeclarations;
 a.equal(decl.length,4);
 a.deepEqual(decl.map(d=>d.name),['capturar_visao','traduzir','resumo_reuniao','estado_dispositivo']);
 for(const d of decl)a.match(d.name,/^[a-z_]+$/);
 a.equal(L.setup({model:'m'}).setup.systemInstruction.parts[0].text,L.DEFAULT_SYSTEM)});
test('오디오 상주 + 비전 온디맨드 예산',()=>{
 a.ok(L.VISION_SEC*1000<L.VIDEO_CAP_MS);
 const gate=L.frameGate(1000);
 a.equal(gate(0),true);a.equal(gate(500),false);a.equal(gate(999),false);
 a.equal(gate(1000),true);a.equal(gate(1999),false);a.equal(gate(2001),true)});
test('서버 프레임 해석',()=>{
 a.equal(L.parse('{"setupComplete":{}}').type,'setupComplete');
 const audio=L.parse(JSON.stringify({serverContent:{modelTurn:{parts:[{inlineData:{mimeType:'audio/pcm;rate=24000',data:'AAA'}}]}}}));
 a.equal(audio.type,'audio');a.equal(audio.audio.mimeType,'audio/pcm;rate=24000');a.equal(audio.audio.data,'AAA');
 a.equal(L.parse(JSON.stringify({serverContent:{outputTranscription:{text:'네'}}})).text,'네');
 a.equal(L.parse(JSON.stringify({serverContent:{inputTranscription:{text:'뭐야'}}})).userText,'뭐야');
 a.equal(L.parse(JSON.stringify({serverContent:{turnComplete:true}})).type,'turnComplete');
 const call=L.parse(JSON.stringify({toolCall:{functionCalls:[{id:'1',name:'traduzir',args:{text:'hi'}}]}}));
 a.equal(call.type,'toolCall');a.equal(call.calls[0].name,'traduzir');
 a.equal(L.parse(JSON.stringify({goAway:{timeLeft:'5s'}})).type,'goAway');
 a.equal(L.parse(new TextEncoder().encode(JSON.stringify({setupComplete:{}}))).type,'setupComplete');
 a.equal(L.parse('not json').type,'unknown')});
test('툴 응답과 재연결 판단',()=>{
 const r=L.toolResponse({id:'1',name:'traduzir'},{ok:true});
 a.deepEqual(r.toolResponse.functionResponses[0],{id:'1',name:'traduzir',response:{ok:true}});
 a.equal(L.shouldReconnect(1000),false);a.equal(L.shouldReconnect(1006),true);a.equal(L.shouldReconnect(1011),true)});
test('PCM16 변환과 길이',()=>{
 const pcm=new Float32Array([0,0.5,-0.5,1]);
 const out=L.toPcm16(pcm);
 a.equal(out.byteLength,8);a.equal(out.getInt16(0,true),0);a.equal(out.getInt16(2,true),16383);a.equal(out.getInt16(4,true),-16384);a.equal(out.getInt16(6,true),32767)});
