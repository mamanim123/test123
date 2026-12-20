'use strict';
// image: data URL 문자열 또는 {mimeType,data}. 없으면 기존 텍스트 본문 그대로.
function imagePart(image){
 if(!image)return null;
 let mimeType,data;
 if(typeof image==='string'){
  const m=/^data:(image\/[a-z0-9.+-]+);base64,([A-Za-z0-9+/=]+)$/i.exec(image.trim());
  if(!m)throw Error('이미지는 data:image/...;base64,... 형식이어야 합니다.');
  mimeType=m[1].toLowerCase();data=m[2];
 }else if(typeof image==='object'){mimeType=image.mimeType;data=image.data}
 else throw Error('이미지 형식을 확인하세요.');
 if(typeof mimeType!=='string'||!/^image\/[a-z0-9.+-]+$/i.test(mimeType)||typeof data!=='string'||!/^[A-Za-z0-9+/=]+$/.test(data))throw Error('이미지 형식을 확인하세요.');
 return {mimeType:mimeType.toLowerCase(),data};
}
// API 키 정규화: 앞뒤 공백, 줄바꿈, 탭, 제로폭 문자를 모두 제거한다.
// 붙여넣기로 키 중간에 개행/공백이 섞이면 Gemini가 401 ACCESS_TOKEN_TYPE_UNSUPPORTED를 돌려준다.
const cleanKey=value=>String(value??'').replace(/[\s\u200B-\u200D\uFEFF]/g,'');
if(typeof window!=='undefined')window.cleanKey=cleanKey;
function requestFor(id,model,key,text,image){
 model=String(model??'').trim();key=cleanKey(key);
 if(!/^[A-Za-z0-9._-]+$/.test(model)||!key)throw Error('모델 ID와 API 키를 확인하세요.');
 const img=imagePart(image);
 const headers={'Content-Type':'application/json'};
 let url,body;
 if(id===0){url=`https://generativelanguage.googleapis.com/v1beta/models/${model}:generateContent`;headers['x-goog-api-key']=key;
  body={contents:[{parts:img?[{text},{inlineData:{mimeType:img.mimeType,data:img.data}}]:[{text}]}]}}
 else if(id===1){url='https://api.openai.com/v1/responses';headers.Authorization='Bearer '+key;
  const input=img?[{role:'user',content:[{type:'input_text',text},{type:'input_image',image_url:`data:${img.mimeType};base64,${img.data}`}]}]:text;
  body={model,input,store:false}}
 else if(id===2){
  if(img)throw Error('뮤즈 연결은 현재 텍스트 질문만 지원합니다.');
  url='https://api.meta.ai/v1/chat/completions';headers.Authorization='Bearer '+key;
  body={model,messages:[{role:'user',content:text}]};
 }else throw Error('알 수 없는 제공사');
 return {url,options:{method:'POST',headers,redirect:'error',credentials:'omit',body:JSON.stringify(body)}}
}
function extractAI(id,json){
 if(id===2){
  const answer=json.choices?.[0]?.message?.content;
  if(typeof answer!=='string'||!answer.trim())throw Error('뮤즈 텍스트 답변이 없습니다.');
  return answer.trim();
 }
 const result=(id===0?json.candidates?.[0]?.content?.parts:json.output?.flatMap(x=>x.content||[]))?.filter(x=>!x.thought&&x.text).map(x=>x.text).join('\n');if(!result)throw Error('텍스트 답변이 없습니다.');return result}
if(typeof module!=='undefined')module.exports={requestFor,extractAI,imagePart,cleanKey};
else (()=>{
 if(window.MyAI)return;
const providers=[
 {id:'gemini',model:'gemini-3.6-flash',keys:'https://aistudio.google.com/apikey',label:'Google AI Studio'},
 {id:'gpt',model:'gpt-6.1-terra',keys:'https://platform.openai.com/api-keys',label:'OpenAI API'},
 {id:'muse',model:'muse-spark-1.3',keys:'https://dev.meta.ai/docs/authentication',label:'Meta Model API'}
];
const sessions=new Map(),failures=new Map();
let task=null;
let vaultError='';
async function vault(action,id){
 const headers={'Content-Type':'application/json'};
 if(id!=null)headers['X-Provider']=providers[id].id;
 const response=await fetch('/ai/'+action,{method:'POST',headers,redirect:'error',credentials:'omit'});
 const body=await response.json();
 if(!response.ok||!body.ok)throw Error(body.error||'저장 실패');
 return body;
}
window.aiReady=id=>sessions.has(id);
async function restoreAI(){
 try{
  const {saved}=await vault('saved');
  providers.forEach(({id},index)=>{
   const entry=saved[id];
   if(entry&&!sessions.has(index))sessions.set(index,{id:index,model:entry.model,saved:true,tested:entry.checked,restored:true});
  });
  if(sessions.has(picker.selectedIndex)&&!task){
   window.chooseAIEngine?.();
   if(page===3&&!$('#auth input[type=password]')?.value)window.mountAI();
  }
 }catch{vaultError='저장소 확인 실패 · 8778번 최신 브리지에서 열어 주세요.'}
 refreshStatus();
}
function audioBase64(samples){
 const bytes=new Uint8Array(44+samples.byteLength),view=new DataView(bytes.buffer);
 const label=(offset,text)=>{for(let i=0;i<text.length;i++)bytes[offset+i]=text.charCodeAt(i)};
 label(0,'RIFF');view.setUint32(4,bytes.length-8,true);label(8,'WAVEfmt ');
 view.setUint32(16,16,true);view.setUint16(20,1,true);view.setUint16(22,1,true);
 view.setUint32(24,16000,true);view.setUint32(28,32000,true);view.setUint16(32,2,true);
 view.setUint16(34,16,true);label(36,'data');view.setUint32(40,samples.byteLength,true);
 bytes.set(new Uint8Array(samples.buffer,samples.byteOffset,samples.byteLength),44);
 let data='';
 for(let i=0;i<bytes.length;i+=8192)data+=String.fromCharCode(...bytes.subarray(i,i+8192));
 return btoa(data);
}

function refreshStatus(){
 const active=picker.selectedIndex;
 const overview=$('#ai-overview');
 if(overview)overview.replaceChildren();
 providers.forEach((provider,id)=>{
  const current=id===active,session=sessions.get(id),pending=task?.id===id;
  const failed=failures.get(id);
  const kind=pending?'busy':failed?'error':session?.restored?'saved':session?'ready':'off';
  const status=pending?(task.test?'연결 확인 중':'답변 생성 중'):
   failed?(session?'응답 오류':'연결 실패'):session?.restored?'키 저장됨':session?(current?'연결됨 · 사용 중':'연결됨'):'미연결';
  const name=Glasses.providers[id];
  if(current){
   const badge=$('#ai-badge');
   badge.dataset.kind=kind;
   badge.textContent=name+' · '+status;
   $('#subtitle').textContent=session?session.model:pending?task.model:'설정에서 API 키로 연결';
   badge.title=failed||'AI 설정 열기';
   const route=$('#ai-route');
   if(route){
    const local=$('#engine')?.value==='local';
    route.textContent=local?'음성은 로컬 시간·날짜만 처리합니다.':
     session?'음성 질문 → '+name+' · '+session.model:'AI 음성 질문을 하려면 '+name+' 연결이 필요합니다.';
   }
  }
  if(overview){
   overview.insertAdjacentHTML('beforeend',aiChip(id,name,status,kind,current));
   const button=overview.lastElementChild;
   button.onclick=()=>{if(!current){picker.selectedIndex=id;picker.onchange()}};

  }
 });
}
window.refreshAIStatus=refreshStatus;
function cancel(){
 task?.abort();task=null;window.speechSynthesis?.cancel();refreshStatus();
}
window.cancelAIRequest=cancel;
window.disconnectAI=async id=>{
 cancel();
 if(sessions.get(id)?.saved)await vault('forget',id);
 sessions.delete(id);failures.delete(id);refreshStatus();
};
function apiError(code){
 const errors={400:'모델과 요청 형식 또는 키',401:'API 키',403:'프로젝트와 모델 접근 권한',
  404:'모델 ID와 사용 권한',429:'요청 한도와 결제 상태'};
 return 'API '+code+' · '+(errors[code]||'제공사 응답 상태')+'를 확인하세요.';
}
async function call(s,text,output,image,test=false){
 cancel();
 const ctrl=task=new AbortController(),timer=setTimeout(()=>ctrl.abort(),45000);
 Object.assign(ctrl,{id:s.id,model:s.model,test});
 refreshStatus();
 output.textContent=test?'실제 응답 확인 중…':'요청 중…';
 try{
  if(location.protocol!=='http:'||!['localhost','127.0.0.1'].includes(location.hostname))
   throw Error('start-glasses.cmd로 대시보드를 열어 주세요.');
  const req=requestFor(s.id,s.model,s.key||'saved',text,image instanceof Int16Array?null:image);
  if(image instanceof Int16Array){
   if(s.id!==0)throw Error('Gemini를 먼저 선택하세요.');
   const payload=JSON.parse(req.options.body);
   payload.contents[0].parts.push({inlineData:{mimeType:'audio/wav',data:audioBase64(image)}});
   payload.contents[0].role='user';payload.contents.unshift(...voiceHistory());
   req.options.body=JSON.stringify(payload);
  }
  const response=await fetch('/ai',{method:'POST',redirect:'error',credentials:'omit',signal:ctrl.signal,
   headers:{'Content-Type':'application/json','X-Provider':providers[s.id].id,'X-Model':s.model,'X-Connection-Test':test?'1':'0',...(s.key?{'X-API-Key':s.key}:{})},
   body:req.options.body});
  const body=await response.json();
  if(task!==ctrl)return;
  if(!response.ok||!body.ok){
   if(response.status===404)throw Error('최신 브리지를 열어 주세요. 127.0.0.1:8778');
   if([401,403].includes(body.status)&&!sessions.get(s.id)?.saved&&sessions.get(s.id)?.key===s.key)sessions.delete(s.id);
   throw Error(body.error||apiError(body.status||response.status));
  }
  let result=extractAI(s.id,body.data);
  const voice=image instanceof Int16Array?voiceSplit(result):null;if(voice)result=voice.answer;
  if(task!==ctrl)return;
  if(!result.trim())throw Error('빈 답변을 받았습니다.');
  s.restored=false;
  if(test){
   s.saved=!!body.saved;
   if(s.saved)delete s.key;
  }
  s.checked=new Date().toLocaleTimeString('ko-KR');
  failures.delete(s.id);
  if(voice&&voice.heard)voiceKeep(voice);
  output.textContent=result;return result;
 }catch(e){
  if(task===ctrl){
   output.textContent=ctrl.signal.aborted?'시간 초과':e instanceof TypeError?'로컬 브리지와 API 키 형식을 확인하세요.':e.message;
   if(!test||!sessions.has(s.id)||sessions.get(s.id).key===s.key)failures.set(s.id,output.textContent);
  }
 }finally{clearTimeout(timer);if(task===ctrl){task=null;refreshStatus()}}
}
// 음성 대화 문맥: 최근 3회 문답을 이 탭의 메모리에만 둔다. 10분이 지나면 버린다.
const voiceTurns=[];let lastHeard='';
function voiceHistory(){
 const now=Date.now();
 while(voiceTurns.length&&now-voiceTurns[0].at>600000)voiceTurns.shift();
 return voiceTurns.flatMap(t=>[{role:'user',parts:[{text:t.heard}]},{role:'model',parts:[{text:t.answer}]}]);
}
function voiceSplit(raw){
 const lines=String(raw).split(/\r?\n/).map(x=>x.trim()).filter(Boolean);
 let heard='';
 if(lines.length&&/^들은\s*말\s*[::]/.test(lines[0]))heard=lines.shift().replace(/^들은\s*말\s*[::]\s*/,'');
 return {heard,answer:lines.join(' ')||'잘 못 들었어요. 다시 한 번 말씀해 주세요.'};
}
function voiceKeep(turn){lastHeard=turn.heard||'';voiceTurns.push({...turn,at:Date.now()});while(voiceTurns.length>3)voiceTurns.shift()}
window.clearVoiceTurns=()=>{voiceTurns.length=0};
window.askGeminiAudio=pcm=>{
 if(picker.selectedIndex!==0||!sessions.has(0))throw Error('Gemini 연결이 필요합니다.');
 return window.askAI('당신은 사용자가 이어폰으로 부르는 개인 비서입니다. 친한 사람과 이야기하듯 자연스러운 한국어 구어체(해요체)로 답하세요. 보통 한두 문장으로 말하고, 목록, 기호, 이모지, 마크다운은 쓰지 마세요. 앞선 대화가 있으면 이어서 답하고, 질문이 모호하면 짧게 되물으세요. 형식: 첫 줄에 "들은말: " 뒤에 사용자가 방금 한 말을 그대로 적고, 둘째 줄부터 답변만 적으세요. 답변에서 호출어나 질문을 되풀이하지 마세요. 알아듣지 못했으면 들은말을 비워 두고 다시 말해 달라고만 하세요. 현재 시각은 '+new Date().toLocaleString('ko-KR')+'입니다.',pcm);
};
window.askAI=async(text,image)=>{
 const el=$('#answer p');if(!el)return;const spoken=image instanceof Int16Array;window.LiveTalk?.next?.(spoken?'':text);
 const session=sessions.get(picker.selectedIndex);
 $('#answer').dataset.live='1';$('#answer small').textContent=picker.value+' · '+(session?.model||'미연결');
 $('#msg').textContent='';el.textContent='설정에서 '+picker.value+' 연결을 먼저 확인하세요.';
 el.scrollIntoView({block:'nearest'});if(!session)return;
 const result=await call(session,text,el,image);
 if(result&&el.isConnected){window.LiveTalk?.reply?.(spoken?lastHeard:'',result);lastHeard='';
  if(image instanceof Int16Array)$('#answer small').textContent='Gemini · 음성 직접 처리';
  el.scrollIntoView({block:'nearest'});
  if(window.speechSynthesis){
   const a=new SpeechSynthesisUtterance(result);a.lang='ko-KR';a.onend=a.onerror=()=>window.onAssistantSpeechEnd?.();speechSynthesis.speak(a);
  }
 }
 return result;
};
document.addEventListener('click',e=>{
 if(e.target.closest('[data-tool="2"]')){if(task&&$('#answer p'))$('#answer p').textContent='중지됨';cancel()}
},true);
window.mountAI=()=>{
 if(page===3)cancel();
 const id=picker.selectedIndex,provider=providers[id],session=sessions.get(id);
 refreshStatus();
 if(page===0)return;
 if(page!==3)return;
 const box=$('#auth');
 const museLinks=id===2?`<section id="muse-login">
  <b>뮤즈 웹 계정</b>
  <a href="https://muse.ai/" target="_blank" rel="noopener noreferrer">뮤즈 로그인 열기 ↗</a>
  <small>새 탭에서 뮤즈를 사용할 수 있습니다. 이 앱에서 음성 질문에 답하려면 아래 API 키로 별도 연결하세요.</small>
  <a href="https://dev.meta.ai/" target="_blank" rel="noopener noreferrer">Meta 개발자 로그인 · 키 발급 ↗</a>
 </section>`:'';
 box.innerHTML=`<div id="ai-details"></div><div id="ai-proof" hidden></div>${museLinks}<b>${provider.label}</b>
  <p><a target="_blank" rel="noopener noreferrer" href="${provider.keys}">API 키 발급 안내 ↗</a></p>
  <p><small>연결 시험은 수도를 묻는 실제 질문을 보냅니다. API 요금이 발생할 수 있습니다. 성공한 키는 이 PC의 Windows 계정에 암호화 저장됩니다. 질문은 선택한 AI 한 곳에만 전송합니다.</small></p>
  ${keyFields()}
  <p><small>홈에서 ‘${alias}야’로 질문하세요. Gemini는 음성 직접 질문을 지원하며, 음성 전송 전에 동의를 받습니다. 입력한 질문은 음성 인식 없이도 보낼 수 있습니다.</small></p>`;
 const [model,key]=box.querySelectorAll('input'),connect=$('#ai-connect'),off=$('#ai-off'),status=box.querySelector('[role=status]');
 model.value=session?.model||provider.model;
 const name=Glasses.providers[id];
 $('#ai-details').textContent=name+' · '+(failures.has(id)?(session?'응답 오류':'연결 실패'):session?.restored?'키 저장됨':session?'연결됨 · 사용 중':'미연결')+(session?' · '+session.model:'');
 status.textContent=failures.get(id)||vaultError||'';
 if(session){
  const proof=$('#ai-proof');
  proof.hidden=false;
  proof.textContent=(session.saved?'Windows 키 저장됨':'이 탭에서만 연결됨 · 저장 실패')+' · '+session.tested+
    (session.sample?'\n대한민국의 수도는? '+session.sample:'\n마지막 시험 기준 · 질문하면 연결을 확인합니다.');
  connect.textContent='응답 재시험';
  key.placeholder='기존 키로 재시험 가능';
 }
 off.disabled=!session;
 off.onclick=async()=>{
  off.disabled=connect.disabled=true;
  try{await disconnectAI(id);if(box.isConnected)render()}
  catch{status.textContent='삭제 실패 · 브리지를 확인하세요.';off.disabled=connect.disabled=false}
 };
 connect.onclick=async()=>{
  const s={id,model:model.value.trim(),key:cleanKey(key.value)||sessions.get(id)?.key};
  if(!s.key&&!sessions.get(id)?.saved){status.textContent='API 키를 입력하세요.';return}
  key.value='';connect.disabled=off.disabled=true;
  const result=await call(s,'대한민국의 수도는 어디인가요? 한국어로 도시 이름만 답하세요.',status,null,true);
  if(!box.isConnected)return;
  connect.disabled=false;
  if(result){
   s.sample=result;s.tested=s.checked;
   sessions.set(id,s);
   window.chooseAIEngine?.();
   render();
  }else{
   const active=sessions.get(id);
   off.disabled=!active;
   $('#ai-details').textContent=name+' · '+(active?(failures.has(id)?'응답 오류':'기존 연결 유지'):'연결 실패');
   if(!active){connect.textContent='다시 연결';key.placeholder='이 제공사의 API 키';$('#ai-proof').hidden=true}
  }
 };
};
window.mountAI();
restoreAI();
})();
