'use strict';
// Gemini Live WebSocket 프로토콜 어댑터. 네트워크 없이 순수 함수만 담는다.
// 설계: 오디오는 상주, 영상은 온디맨드(VISION_SEC) → Live 영상 한도 회피.
const Live = (() => {
 const HOST='wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent';
 const DEFAULT_SYSTEM='너는 안경을 쓴 사용자의 비서다. 짧게 한국어로 답한다. 보이는 것만 말하고 모르면 모른다고 한다.';
 const VISION_SEC=20;            // 비전 온디맨드 최대 초
 const VIDEO_CAP_MS=120000;      // Live 영상 전송 한도(공식 문서 미확인, GemGlasses 기준)
 const TOOLS=[{functionDeclarations:[
  {name:'capturar_visao',description:'안경 카메라를 잠깐 켜서 지금 보이는 것을 본다.',parameters:{type:'OBJECT',properties:{pergunta:{type:'STRING'}},required:['pergunta']}},
  {name:'traduzir',description:'보이는 글자나 들린 말을 의역으로 번역한다.',parameters:{type:'OBJECT',properties:{texto:{type:'STRING'},idioma:{type:'STRING'}},required:['texto']}},
  {name:'resumo_reuniao',description:'지금까지의 대화를 요약해 기록으로 남긴다.',parameters:{type:'OBJECT',properties:{titulo:{type:'STRING'}}}},
  {name:'estado_dispositivo',description:'안경 배터리와 연결 상태를 알려준다.',parameters:{type:'OBJECT',properties:{}}}
 ]}];
 function url(model,key){
  if(typeof model!=='string'||!/^[A-Za-z0-9._-]+$/.test(model))throw Error('모델 ID를 확인하세요.');
  return key?`${HOST}?key=${encodeURIComponent(key)}`:HOST;
 }
 function setup({model,system,language='ko-KR'}={}){
  if(typeof model!=='string'||!model.trim())throw Error('모델 ID를 확인하세요.');
  const generationConfig={responseModalities:['AUDIO']};
  if(language)generationConfig.speechConfig={languageCode:language};
  return {setup:{
   model:'models/'+model.replace(/^models\//,''),
   generationConfig,
   systemInstruction:{parts:[{text:system||DEFAULT_SYSTEM}]},
   tools:TOOLS
  }};
 }
 // 1fps 게이트: 마지막 전송 시각 이후 interval이 지나야 통과.
 function frameGate(intervalMs=1000){let last=null;return now=>{
  if(last!==null&&now-last<intervalMs)return false;
  last=now;return true}}
 function parse(data){
  let text=data;
  if(data instanceof Uint8Array)text=new TextDecoder().decode(data);
  else if(data instanceof ArrayBuffer)text=new TextDecoder().decode(new Uint8Array(data));
  let m;try{m=JSON.parse(text)}catch{return {type:'unknown',raw:text}}
  if(m.setupComplete)return {type:'setupComplete',raw:m};
  if(m.goAway)return {type:'goAway',raw:m};
  if(m.toolCall)return {type:'toolCall',calls:m.toolCall.functionCalls||[],raw:m};
  const c=m.serverContent;
  if(c){
   for(const p of c.modelTurn?.parts||[]){
    if(p.inlineData?.data)return {type:'audio',audio:p.inlineData,raw:m};
    if(p.text)return {type:'text',text:p.text,raw:m};
   }
   if(c.outputTranscription?.text)return {type:'text',text:c.outputTranscription.text,raw:m};
   if(c.inputTranscription?.text)return {type:'userText',userText:c.inputTranscription.text,raw:m};
   if(c.turnComplete)return {type:'turnComplete',raw:m};
   if(c.interrupted)return {type:'interrupted',raw:m};
  }
  return {type:'other',raw:m};
 }
 function toolResponse(call,response){return {toolResponse:{functionResponses:[{id:call.id,name:call.name,response}]}}}
 function shouldReconnect(code){return code===1006||code===1011||code===1012||code===1013||code===1001}
 // Float32(-1..1) → PCM16 LE
 function toPcm16(samples){
  const out=new DataView(new ArrayBuffer(samples.length*2));
  for(let i=0;i<samples.length;i++){
   const s=Math.max(-1,Math.min(1,samples[i]));
   out.setInt16(i*2,s<0?s*0x8000:s*0x7fff,true);
  }
  return out;
 }
 function toBase64(data){
  const bytes=ArrayBuffer.isView(data)?new Uint8Array(data.buffer,data.byteOffset,data.byteLength):new Uint8Array(data);
  if(typeof Buffer!=='undefined')return Buffer.from(bytes).toString('base64');
  let bin='';for(const b of bytes)bin+=String.fromCharCode(b);
  return btoa(bin);
 }
 // 실시간 세션: setup → ready → 오디오/영상/텍스트/툴. 소켓은 주입 가능(테스트용).
 function createSession({model,key,system,language='ko-KR',socket,onAudio,onText,onUserText,onTool,onEvent,retryDelay=500,maxRetries=2}={}){
  if(typeof socket!=='function')throw Error('WebSocket 생성자를 확인하세요.');
  let ws=null,state='idle',retries=0,timer=null;
  const gate=frameGate(1000);
  function emit(type,extra){try{onEvent?.({type,...extra})}catch{}}
  function send(obj){
   if(state!=='ready')throw Error('세션이 준비되지 않았습니다.');
   ws.send(JSON.stringify(obj));
  }
  function handle(message){
   for(const ev of [parse(message)]){
    if(ev.type==='audio'){onAudio?.(ev.audio);emit('audio')}
    else if(ev.type==='text'){onText?.(ev.text);emit('text',{text:ev.text})}
    else if(ev.type==='userText'){onUserText?.(ev.userText);emit('userText')}
    else if(ev.type==='turnComplete'){emit('turnComplete')}
    else if(ev.type==='interrupted'){emit('interrupted')}
    else if(ev.type==='goAway'){emit('goAway');ws?.close(1000,'goAway')}
    else if(ev.type==='toolCall'){
     for(const call of ev.calls){
      Promise.resolve()
       .then(()=>onTool?onTool(call):{})
       .then(r=>{if(state==='ready')send(toolResponse(call,r??{}))})
       .catch(e=>{if(state==='ready')send(toolResponse(call,{error:String(e?.message||e)}))});
     }
    }
   }
  }
  const session={
   state:()=>state,
   connect(){
    state='connecting';retries=0;clearTimeout(timer);
    return new Promise((resolve,reject)=>{
     const sock=ws=socket(url(model,key));
     let settled=false;
     sock.onopen=()=>{sock.send(JSON.stringify(setup({model,system,language})))}
     sock.onmessage=e=>{
      const raw=e?.data;
      if(typeof raw==='string'){try{if(JSON.parse(raw).setupComplete){state='ready';emit('ready');if(!settled){settled=true;resolve(session)}}}catch{} }
      if(state==='ready'||state==='connecting')handle(raw);
     };
     sock.onerror=()=>{if(!settled){settled=true;reject(Error('WebSocket 오류'))}}
     sock.onclose=e=>{
      const code=e?.code||1006;state='closed';ws=null;emit('close',{code});
      if(!settled){settled=true;reject(Error('연결 종료 '+code));return}
      if(shouldReconnect(code)&&retries<maxRetries){retries++;emit('reconnect',{code,retries});timer=setTimeout(()=>session.connect().catch(()=>{}),retryDelay)}
     };
    });
   },
   sendAudio(samples){
    if(!(samples instanceof Float32Array))throw Error('Float32Array 오디오를 넘겨주세요.');
    send({realtimeInput:{audio:{mimeType:'audio/pcm;rate=16000',data:toBase64(toPcm16(samples))}}});
   },
   sendVideo(image,now=Date.now()){
    const part=imagePartLike(image);
    if(!gate(now))return false;
    send({realtimeInput:{mediaChunks:[{mimeType:part.mimeType,data:part.data}]}});
    return true;
   },
   sendText(text){send({clientContent:{turns:[{role:'user',parts:[{text:String(text)}]}],turnComplete:true}})},
   close(){state='closed';clearTimeout(timer);ws?.close(1000,'client')}
  };
  return session;
 }
 function imagePartLike(image){
  let mimeType,data;
  if(typeof image==='string'){const m=/^data:(image\/[a-z0-9.+-]+);base64,([A-Za-z0-9+/=]+)$/i.exec(image.trim());if(!m)throw Error('JPEG data URL을 확인하세요.');mimeType=m[1];data=m[2]}
  else if(image&&typeof image==='object'){mimeType=image.mimeType;data=image.data}
  if(!/^image\//i.test(String(mimeType))||typeof data!=='string'||!data)throw Error('JPEG 이미지를 확인하세요.');
  return {mimeType,data};
 }
 return {HOST,DEFAULT_SYSTEM,VISION_SEC,VIDEO_CAP_MS,TOOLS,url,setup,frameGate,parse,toolResponse,shouldReconnect,toPcm16,toBase64,createSession};
})();
if(typeof module!=='undefined')module.exports=Live;
else if(typeof window!=='undefined')window.Live=Live;
