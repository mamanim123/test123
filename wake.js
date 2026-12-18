(()=>{
 if(window.MyAI)return;
let mic=null,until=0;
const run=Glasses.createTurn();
let selected='',source=null,opening=false,version=0;
let audio=null,meterTimer=0,latest='',lastSignal=0;
// 자동 대기 동의는 호출 이름과 선택한 마이크에만 적용한다.
const AUTO_KEY='glasses.autoWake.v1';
let automatic=false,waitTimer=0,ignoreUntil=0;
try{
 const pref=JSON.parse(localStorage.getItem(AUTO_KEY));
 if(pref?.name===alias&&typeof pref.input==='string'){
  selected=pref.input;automatic=true;
 }
}catch{}
// 선택한 마이크는 자동 대기와 별개로 이 브라우저에 기억한다.
const MIC_KEY='glasses.mic.v1';
let micLabel='';
try{
 const saved=JSON.parse(localStorage.getItem(MIC_KEY));
 if(typeof saved?.id==='string'){if(!selected)selected=saved.id;if(saved.id===selected)micLabel=saved.label||''}
}catch{}
function rememberMic(id,label){
 micLabel=id?label||'':'';
 try{if(id)localStorage.setItem(MIC_KEY,JSON.stringify({id,label:micLabel}));else localStorage.removeItem(MIC_KEY)}catch{}
}
function showMic(text){const el=$('#wake-mic');if(el)el.textContent=text}
function micLine(){showMic('선택한 마이크 · '+(selected?micLabel||'이름 확인 전':'브라우저 기본 마이크'))}
// 탭이 여러 개여도 한 탭만 마이크를 쓴다. 두 탭이 동시에 답하는 것을 막는다.
let tabHold=null,tabRelease=null;
function holdTab(){
 if(!navigator.locks)return Promise.resolve(true);
 if(!tabHold)tabHold=new Promise(done=>{
  navigator.locks.request('glasses-voice',{ifAvailable:true},lock=>{
   if(!lock){tabHold=null;done(false);return}
   return new Promise(release=>{tabRelease=release;done(true)});
  }).catch(()=>{tabHold=null;done(true)});
 });
 return tabHold;
}
function freeTab(){if(tabRelease){tabRelease();tabRelease=null;tabHold=null}}
function setAuto(enabled){
 automatic=enabled;
 try{
  if(enabled)localStorage.setItem(AUTO_KEY,JSON.stringify({name:alias,input:selected}));
  else localStorage.removeItem(AUTO_KEY);
 }catch{}
 const toggle=$('#auto-wake');
 if(toggle)toggle.checked=automatic;
}
function resumeAuto(){
 if(!automatic||document.hidden||mic||opening||engine!=='gemini'||
    picker.selectedIndex!==0||!window.aiReady?.(0))return;
 listen(false,true);
}
function toggleAuto(enabled){
 if(!enabled){setAuto(false);stop();return}
 if(!window.aiReady?.(0)){setAuto(false);state('Gemini를 먼저 연결하세요.');return}
 if(!confirm('홈·기기 화면에서 이 마이크로 호출어를 다른 창으로 넘어가도 계속 감지하고 다음 방문에도 자동 시작합니다. 호출로 감지한 발화와 12초 안의 후속 음성은 Gemini로 전송됩니다. 오인식과 요금이 발생할 수 있습니다. 켤까요?')){
  setAuto(false);return;
 }
 stop();
 setAuto(true);
 resumeAuto();
}
function waitForQuestion(){
 until=Date.now()+12000;
 state('질문 대기 중 · 12초 안에 말씀하세요.');
 clearTimeout(waitTimer);
 waitTimer=setTimeout(()=>{
  if(mic&&Date.now()>=until)state('호출 대기 중 · '+alias+'야');
 },12020);
}
function playing(){
 return window.speechSynthesis?.speaking||window.speechSynthesis?.pending||performance.now()<ignoreUntil;
}
window.onAssistantSpeechEnd=()=>{ignoreUntil=performance.now()+450};
function monitor(stream){
 if(!window.AudioContext)return;
 try{
  audio=new AudioContext(engine!=='browser'?{sampleRate:engine==='gpt'?24000:16000}:{});
  audio.resume().catch(()=>{});
  const analyser=audio.createAnalyser();
  audio.createMediaStreamSource(stream).connect(analyser);
  const data=new Float32Array(analyser.fftSize);
  meterTimer=setInterval(()=>{
   const bar=$('#wake-meter'),label=$('#wake-level');
   if(!bar||!label)return;
   analyser.getFloatTimeDomainData(data);
   const rms=Math.sqrt(data.reduce((sum,x)=>sum+x*x,0)/data.length);
   const db=Math.round(20*Math.log10(Math.max(1e-6,rms)));
   if(db>-45)lastSignal=Date.now();
   bar.hidden=false;bar.value=Math.max(0,db+70);
   const muted=stream.getAudioTracks()[0]?.muted;
   label.textContent=muted?'마이크 신호 중단':audio.state!=='running'?'레벨 확인 불가':db<=-70?'입력 거의 없음':'입력 '+db+' dBFS';
  },120);
 }catch{audio?.close().catch(()=>{});audio=null}
}
function noText(){
 if(latest)return;
 state(lastSignal&&Date.now()-lastSignal<5000?'소리는 감지됐지만 문장이 인식되지 않았습니다.':'인식된 말이 없습니다. 말할 때 입력 막대가 움직이는지 확인하세요.');
}

// 상태가 빨리 바뀌어도 나중에 볼 수 있게 최근 12개를 남긴다.
const stateLog=[];
function paintLog(){const el=$('#wake-log-body');if(el)el.textContent=stateLog.map(x=>x.t+' '+x.m).join('\n')}
function logState(m){
 if(!m||stateLog[0]?.m===m)return;
 stateLog.unshift({t:new Date().toLocaleTimeString('ko-KR',{hour12:false}),m});
 if(stateLog.length>60)stateLog.length=60;
 paintLog();
}
window.clearStateLog=()=>{stateLog.length=0;paintLog()};
function state(message){
 const b=$('#listen'),status=$('#wake-status');
 if(b)b.textContent=mic||opening?'음성 중지':'음성 시작';
 if(status)status.textContent=message;logState(message);window.Usage?.mic(!!mic);{const hs=$('#home-state');if(hs)hs.textContent=message}
}
function stop(message='음성 꺼짐 · 음성 시작을 누르세요.'){
 version++;opening=false;clearTimeout(waitTimer);
 freeTab();
 window.LiveTalk?.stop();
 clearInterval(meterTimer);audio?.close().catch(()=>{});audio=null;
 if($('#wake-meter'))$('#wake-meter').hidden=true;
 if($('#wake-level'))$('#wake-level').textContent='';
 const old=mic;mic=null;until=0;
 source?.getTracks().forEach(t=>t.stop());source=null;
 old?.abort();
 state(message);
 micLine();
}
function selectInput(id){
 if(id!==selected&&automatic)setAuto(false);
 if(id!==selected&&(opening||mic))stop('마이크 변경 · 음성을 다시 시작하세요.');
 selected=id;
 const opt=[$('#wake-input'),$('#audio-in'),$('#role-mic')].flatMap(el=>el?Array.from(el.options):[]).find(o=>id&&o.value===id);
 rememberMic(id,opt?.textContent||'');micLine();
 for(const el of [$('#wake-input'),$('#audio-in'),$('#role-mic')]){
  if(el&&Array.from(el.options).some(o=>o.value===id))el.value=id;
 }
}
window.selectWakeInput=selectInput;
window.stopForAudioChange=()=>{
 stop('기기 변경 · 음성 시작을 다시 누르세요.');
 micLine();
 window.cancelAIRequest?.();
 window.speechSynthesis?.cancel();
};
navigator.mediaDevices?.addEventListener('devicechange',()=>inputs());
async function inputs(request=false){
 const box=$('#wake-input');
 if(!box)return;
 try{
  if(request){
   stop('마이크 목록 확인 중…');
   const grant=await navigator.mediaDevices.getUserMedia({audio:true});
   grant.getTracks().forEach(t=>t.stop());
  }
  const devices=await navigator.mediaDevices.enumerateDevices();
  if(!box.isConnected)return;
  const list=devices.filter(d=>d.kind==='audioinput'&&d.deviceId&&d.label&& !['default','communications'].includes(d.deviceId));
  const def=devices.find(d=>d.kind==='audioinput'&&d.deviceId==='default');
  box.replaceChildren(new Option(def?.label||'브라우저 기본 마이크',''));
  for(const d of list)box.add(new Option(d.label,d.deviceId));
  if(selected&&!list.some(d=>d.deviceId===selected))box.add(new Option('선택한 마이크 없음 · 다시 선택',selected));
  box.value=selected;
  const found=list.find(d=>d.deviceId===selected);
  if(found&&found.label!==micLabel)rememberMic(selected,found.label);
  if(!mic&&!opening)micLine();
  if(request&&!mic&&!opening)state(list.length?'마이크를 선택하고 음성 시작을 누르세요.':'마이크를 찾지 못했습니다.');
 }catch{if(request)state('마이크 권한과 Windows 입력 설정을 확인하세요.')}
}
const failures={
 'not-allowed':'사이트의 마이크 권한을 허용하세요.',
 'service-not-allowed':'브라우저가 음성 인식 서비스를 허용하지 않습니다.',
 'audio-capture':'마이크를 열지 못했습니다. 장치 연결을 확인하세요.',
 'no-speech':'말소리가 감지되지 않았습니다. 마이크를 확인하고 다시 시작하세요.',
 network:'음성 인식 서비스 연결 실패 · 인터넷과 브라우저를 확인하세요.',
 'language-not-supported':'이 브라우저에서 한국어 인식을 사용할 수 없습니다.'
};
let engine='local';
window.chooseAIEngine=()=>{
 if(mic||opening)return;
 engine=window.aiReady?.(picker.selectedIndex)?(picker.selectedIndex===0?'gemini':'browser'):'local';
 const select=$('#engine');
 if(select)select.value=engine;
 updateDirect();
 resumeAuto();
};
function updateDirect(){
 const button=$('#voice-once');
 if(button)button.hidden=engine!=='gemini';
 const toggle=$('#auto-wake');
 if(toggle){
  toggle.parentElement.hidden=engine!=='gemini';
  toggle.checked=automatic;
 }
}
async function localListen(token,once){
 if(!audio?.audioWorklet||audio.sampleRate!==(engine==='gpt'?24000:16000)||!['localhost','127.0.0.1'].includes(location.hostname)){
  stop('로컬 대시보드를 Chrome에서 열어 주세요.');return;
 }
 const ctx=audio;
 await ctx.audioWorklet.addModule('/capture-ko.js');
 if(token!==version)return;
 if(token!==version)return;
 const node=new AudioWorkletNode(ctx,'capture-ko');
 const input=ctx.createMediaStreamSource(source);
 const ctrl=new AbortController();
 const direct=engine==='gemini';
 if(ctx.state==='suspended'){
  const resume=()=>{if(token===version)ctx.resume().catch(()=>{})};
  document.addEventListener('pointerdown',resume,{once:true,signal:ctrl.signal});
  ctx.onstatechange=()=>{if(token===version&&ctx.state==='running')state(waiting)};
 }
 let onceTimer;
 mic={abort(){clearTimeout(onceTimer);if(direct)window.cancelAIRequest?.();ctrl.abort();node.port.close();node.disconnect();input.disconnect()}};
 opening=false;
 if(engine==='gpt'){
  state('GPT Realtime 연결 중…');
  node.port.onmessage=({data})=>{if(token===version)window.LiveTalk.feed(data)};
  input.connect(node);node.connect(ctx.destination);
  try{
   await window.LiveTalk.start({gpt:true,onState:m=>{if(token===version)state(m)},
    onEnd:m=>{if(token===version)stop(m||'GPT 대화 종료')}});
  }catch(e){if(token===version)stop(e.message)}
  return;
 }
 let frames=[],active=false,quiet=0,voiced=0,busy=false;
 const reset=()=>{frames=[];active=false;quiet=voiced=0};
 const waiting=once?'지금 질문하세요 · 한 문장 전송':direct?'호출 대기 중 · '+alias+'야 또는 한 번 질문':'로컬 대기 중 · '+alias+'야 지금 몇 시야';
 if(once)onceTimer=setTimeout(()=>{if(token===version)stop('발화 대기 시간 초과')},15000);
 state(ctx.state==='suspended'?'호출 대기를 위해 화면을 한 번 누르세요.':waiting);
 async function sendAudio(pcm){
  if(!once&&window.LiveTalk?.enabled()){
   state('Live 연결 중…');
   try{
    await window.LiveTalk.start({pcm,
     onState:m=>{if(token===version)state(m)},
     onEnd:m=>{until=0;if(token===version)state(m?m+' · '+waiting:waiting)}});
   }catch(e){if(token===version)state('Live 연결 실패 · '+e.message)}
   return;
  }
  clearTimeout(onceTimer);
  if(once){
   source.getTracks().forEach(track=>track.stop());
   node.port.close();node.disconnect();input.disconnect();
  }
  state('Gemini가 음성을 확인하고 있습니다…');
  const result=await window.askGeminiAudio(pcm);
  if(token!==version)return;
  const message=result?'Gemini 음성 답변 수신':'Gemini 요청 실패 · 답변 영역을 확인하세요.';
  if(once){mic=null;stop(message)}
  else{
   state(result?'답변 수신 · 후속 질문 대기':message);
   if(result){
    until=Date.now()+12000;
    clearTimeout(waitTimer);
    waitTimer=setTimeout(()=>{if(token===version&&Date.now()>=until)state(waiting)},12020);
   }
  }
 }
 node.port.onmessage=async({data})=>{
  if(token!==version)return;
  if(window.LiveTalk?.active()){window.LiveTalk.feed(data);return}
  if(busy)return;
  if(playing()){reset();return}
  const rms=Math.sqrt(data.reduce((s,x)=>s+x*x,0)/data.length)/32768;
  frames.push(data);
  if(rms>0.006){
   voiced++;quiet=0;
   if(!active){active=true;state('듣는 중 · 말씀을 마치고 잠시 기다려 주세요.')}
  }else quiet++;
  if(!active){if(frames.length>6)frames.shift();return}
  if(quiet<14&&frames.length<160)return;
  if(voiced<4){reset();state(waiting);return}
  const pcm=new Int16Array(frames.length*800);
  frames.forEach((f,i)=>pcm.set(f,i*800));
  reset();busy=true;state('노트북에서 인식 중…');
  try{
   if(direct&&(once||Date.now()<until)){
    if(!once)until=Date.now()+12000;
    await sendAudio(pcm);return;
   }
   const response=await fetch('/voice/command',{method:'POST',body:pcm,signal:ctrl.signal,
    headers:{'Content-Type':'application/octet-stream','X-Wake-Name':encodeURIComponent(alias)}});
   const out=await response.json();
   if(token!==version)return;
   if(!out.ok){stop(out.error||'브리지를 다시 실행하세요.');return}
   const text=out.text.trim();
   if(!text){latest='';if(direct)state(waiting);else noText();return}
   latest=text;if(!direct)state('로컬 인식 · '+text);
   const hit=Glasses.parse(alias,text,Date.now()<until);
   if(!hit){if(direct)state(waiting);else show(alias+'야를 먼저 말해 주세요.');return}
   if(direct){
    if(!hit.question){if(window.LiveTalk?.enabled()){await sendAudio(pcm);return}waitForQuestion();return}
    until=Date.now()+12000;
    await sendAudio(pcm);return;
   }
   const q=hit.question.replace(/\s/g,'').replace(/(며칠|요일)야$/,'$1이야');
   if(q&&!Glasses.localReply(q)){show('로컬 모드에서는 시간과 날짜를 물어보세요.');return}
   handle((hit.called?alias+'야':'')+q);
  }catch{if(token===version)stop('로컬 인식 요청 실패 · 브리지 상태를 확인하세요.')}
  finally{busy=false}
 };
 input.connect(node);node.connect(ctx.destination);
}
async function listen(once=false,auto=false){
 if(mic||opening){if(auto)return;setAuto(false);stop();window.speechSynthesis?.cancel();return}
 const R=window.SpeechRecognition||window.webkitSpeechRecognition;
 const local=engine!=='browser';
 if(engine==='gpt'){
  if(picker.selectedIndex!==1||!window.aiReady?.(1)){state('설정에서 GPT를 연결하세요.');return}
  if(!confirm('GPT Realtime으로 호출어 없이 주변 음성을 전송합니다. 무음 20초 또는 최대 5분 후 종료합니다. 요금이 발생할 수 있습니다. 시작할까요?'))return;
 }
 if(engine==='gemini'){
  if(picker.selectedIndex!==0||!window.aiReady?.(0)){state('설정에서 Gemini를 연결하세요.');return}
  const message=once?'지금부터 한 문장(최대 8초)을 Gemini로 보냅니다.':'로컬에서 호출어를 감지하면 해당 발화와 12초 안의 후속 발화를 Gemini에 보냅니다. 오인식도 가능합니다.';
  if(!auto&&!confirm(message+' 음성 처리 비용이 발생할 수 있습니다. 시작할까요?'))return;
 }
 if(!local&&!R){state('음성 인식 미지원 · Chrome에서 열어 주세요.');return}
 if(!local&&!confirm('브라우저가 호출 전 음성도 외부 인식 서비스로 보낼 수 있습니다. 음성 인식을 시작할까요?'))return;
 if($('#earbuds')){$('#earbuds').open=false;$('#audio-stop').click()}
 const token=++version;
 opening=true;latest='';lastSignal=0;
 if($('#msg'))$('#msg').textContent='';
 state('마이크 연결 중…');
 try{
  if(!await holdTab()){if(token===version)stop('다른 탭에서 음성을 사용 중입니다 · 그 탭을 닫고 음성 시작을 누르세요.');return}
  if(token!==version)return;
  const r=local?{}:new R();r.lang='ko-KR';r.continuous=true;r.interimResults=true;
  let track;
  if(navigator.mediaDevices?.getUserMedia){
   const constraints={autoGainControl:true};
   if(selected)constraints.deviceId={exact:selected};
   const s=await navigator.mediaDevices.getUserMedia({audio:constraints});
   if(token!==version){s.getTracks().forEach(t=>t.stop());return}
   source=s;track=s.getAudioTracks()[0];
   if(!track||(selected&&track.getSettings().deviceId!==selected))throw Error('마이크 확인 실패');
   monitor(s);
   showMic('사용 중인 마이크 · '+(track.label||'이름 없음'));
   if(selected&&track.label&&track.label!==micLabel)rememberMic(selected,track.label);
   track.onended=()=>{if(token===version)stop('마이크가 끊겼습니다. 다시 선택하세요.')};
  }
  if(local){await localListen(token,once);return}
  mic=r;opening=false;
  r.onstart=()=>{if(mic===r)state('호출 대기 중 · '+alias+'야 지금 몇 시야')};
  r.onnomatch=()=>{if(mic===r)noText()};
  r.onresult=e=>{
   if(r!==mic||playing())return;
   const final=[],partial=[];
   for(let i=e.resultIndex;i<e.results.length;i++){
    const part=e.results[i],text=part[0]?.transcript?.trim();
    if(text)(part.isFinal?final:partial).push(text);
   }
   if(final.length){
    latest=final.join(' ');
    state('들린 말 · '+latest);
    handle(latest);
   }else if(partial.length){
    state('인식 중 · '+partial.join(' '));
   }else if(latest){
    state('마지막 인식 · '+latest);
   }else noText();
  };
  r.onerror=e=>{if(mic===r)stop(failures[e.error]||'음성 인식 오류 · '+e.error)};
  r.onend=()=>{if(mic===r)stop('음성 인식 종료 · 다시 시작하세요.')};
  state('음성 인식 연결 중…');
  if(track)r.start(track);else r.start();
 }catch(e){
  if(token===version)stop(e.name==='NotAllowedError'?failures['not-allowed']:'마이크 시작 실패 · 장치를 다시 선택하거나 기본 마이크를 사용하세요.');
 }
}
function show(text,speak=false){const line=$('#msg');if(!line)return;line.textContent=text;line.scrollIntoView({block:'nearest'});if(speak&&window.speechSynthesis){const u=new SpeechSynthesisUtterance(text);u.lang='ko-KR';speechSynthesis.cancel();speechSynthesis.speak(u)}}
function answer(i){current=i;$('#answer p').textContent=answers[i];$('#answer small').textContent=modes[i]+' · 예시';show(answers[i],true);$('#msg').textContent=picker.value+' · 예시 응답';$('#answer').scrollIntoView({block:'nearest'})}
window.photoDemo=async (q='사진 설명')=>{
 const target=$('#answer');try{await run({profile:Glasses.adapters.mock,finishSpeech:async()=>q,photo:async()=>true,reply:({reason})=>{if(target!==$('#answer'))return;if(reason)show(reason+' · 음성 질문만 가능해요.');else answer(1)}})}catch(e){show(e.message)}
};
function handle(text){const hit=Glasses.parse(alias,text,Date.now()<until);if(!hit){show('이름을 먼저 불러 주세요.');return}until=Date.now()+12000;
 if(!hit.question){if(mic)waitForQuestion();else show('12초 안에 질문을 입력하세요.');return}
 const raw=text.trim().replace(new RegExp('^'+alias+'\\s*[야아][,.!? ]*','i'),'').trim();
 const local=Toolbox.memoryCommand(raw)||Glasses.localReply(hit.question);
 if(local){
  window.cancelAIRequest?.();
  $('#answer').dataset.live='1';$('#answer small').textContent='기기에서 처리';
  window.LiveTalk?.next?.(hit.question);window.LiveTalk?.reply?.('',local);$('#answer p').textContent=local;show(local,true);return;
 }
 window.askAI(hit.called?text.trim().replace(new RegExp('^'+alias.replace(/ /g,'')+'\\s*[야아][,.!? ]*','i'),'').trim()||hit.question:hit.question)
}
document.addEventListener('click',e=>{if((mic||opening)&&e.target.closest('#earbuds button')){stop();show('음성 인식 중지')}},true);
let wired=false;
window.startVoice=()=>{if(!mic&&!opening)listen()};
window.mountWake=()=>{
 const ask=$('#ask');
 if(ask&&!wired){
  wired=true;
  const box=ask.querySelector('input');
  ask.onsubmit=e=>{e.preventDefault();const t=box.value.trim();box.value='';if(t)handle(Glasses.parse(alias,t,false)?t:alias+'야 '+t)};
  $('#listen').onclick=()=>listen();
  // PC에서는 브라우저 음성 인식이 입력칸에 글자를 채운다(휴대폰은 Phone.dictated가 처리).
  const dict=$('#dictate');if(dict)dict.onclick=()=>listen();
 }
 const status=$('#wake-status');
 if(status&&!status.textContent)state('음성 꺼짐 · 음성 시작을 누르세요.');
 if(page!==3){paintLog();
  const mirror=$('#home-state');if(mirror)mirror.textContent=status?.textContent||'';
  resumeAuto();return;
 }
 const form=$('#name-form');
 const input=form.querySelector('input');input.value=alias;
 form.onsubmit=e=>{e.preventDefault();const n=input.value.trim();if(!Glasses.valid(n))return alert('한글, 영문, 숫자로 입력하세요.');if(alias!==n)setAuto(false);alias=n;try{localStorage.setItem('glasses.name',alias)}catch{alert('이번 세션에만 적용합니다.')}page=0;render()};
 const controls=$('#wake-controls');
 $('#home-state').textContent=status?.textContent||'';
 window.Cam?.mount(controls.querySelector('.more-body'));
 window.MamaGlasses?.mount(controls.querySelector('.more-body'));
 
 $('#engine').querySelector('[value="gpt"]').disabled=picker.selectedIndex!==1;
 $('#live-row').hidden=picker.selectedIndex!==0;
 $('#engine').querySelector('[value="gemini"]').disabled=picker.selectedIndex!==0;
 $('#auto-wake').onchange=e=>toggleAuto(e.target.checked);
 $('#live-talk').checked=!!window.LiveTalk?.enabled();
 $('#live-talk').onchange=e=>{
  if(e.target.checked&&!confirm('호출 뒤 Gemini Live와 실시간 음성으로 대화합니다. 20초 동안 조용하면 끊고 최대 5분입니다. 일반 음성 질문보다 요금이 높습니다. 켤까요?')){e.target.checked=false;return}
  window.LiveTalk?.setEnabled(e.target.checked);stop();resumeAuto();
 };
 $('#engine').value=engine;
 updateDirect();
 $('#voice-once').onclick=()=>{setAuto(false);stop();window.speechSynthesis?.cancel();listen(true)};
 $('#engine').onchange=e=>{setAuto(false);stop();engine=e.target.value;updateDirect();window.refreshAIStatus?.()};
 $('#wake-list').onclick=async()=>{await inputs(true);resumeAuto()};
 $('#wake-input').onchange=e=>selectInput(e.target.value);
 inputs();
 if(mic&&source)showMic('사용 중인 마이크 · '+(source.getAudioTracks()[0]?.label||'이름 없음'));else micLine();
 resumeAuto();
};
document.addEventListener('visibilitychange',()=>{if(document.hidden){if(automatic&&mic)return;stop();window.speechSynthesis?.cancel();show('음성 중지')}else resumeAuto()});
window.addEventListener('pagehide',()=>stop());
window.addEventListener('pageshow',resumeAuto);
window.mountWake();
})();