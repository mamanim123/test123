'use strict';
// 홈, 대화 영역, 기능 모음과 하단 탭은 dashboard.js와 toolbox.js에서 함께 그린다.
const Phone = window.MyAI ? (() => {
 const send=(action,data={})=>window.MyAI.post(JSON.stringify({action,...data}));
 const defaults=['','gemini-3.6-flash','gpt-6.1-terra','muse-spark-1.3'];
 let state=JSON.parse(MyAI.snapshot()),history=[],last='',pending=false;
 let testTicket=0,lastSample='';
 window.clearStateLog=()=>{history=[];update()};
 const names=['',...Glasses.providers];
 function options(list,id){
  return list.map(([i,name])=>`<option value="${i}" ${i===id?'selected':''}>${escapeText(name)}</option>`).join('');
 }
 function setting(){
  const id=state.provider, saved=state.saved||{}, name=names[id], live=id===2?'Realtime':'Live';
  const chips=names.slice(1).map((label,i)=>aiChip(i+1,label,saved[i+1]?'키 저장됨':'미연결',saved[i+1]?'saved':'off',id===i+1)).join('');
  $('#ai-overview').innerHTML=chips;
  $('#name-form').onsubmit=e=>{e.preventDefault();action('alias')};
  const localForm=$('#local-name-form');
  if(localForm){
   $('#local-alias').value=state.localAlias||'비서';
   localForm.onsubmit=e=>{e.preventDefault();action('localAlias')};
  }
  $('#auth').innerHTML=`
   <small id="phone-permissions" class="dev-card-sub"></small>
   <div id="ai-details">${name} · ${state.configured?'키 저장됨':'미연결'}</div>
   <div id="ai-proof" ${state.configured?'':'hidden'}>이 휴대폰에 암호화 저장됨 · ${escapeText(state.model)}</div>
   <div class="dev-btn-grid">
    ${id!==3?'<button id="live-test" class="tr-btn primary" data-native="liveTest">'+live+' 연결 시험</button>':'<button class="tr-btn" data-native="login">뮤즈 사이트 ↗</button>'}
    <button id="key-guide" class="tr-btn" data-native="guide">API 키 발급 ↗</button>
   </div>
   ${id!==3?'<p id="live-test-result" role="status" class="dev-card-sub"></p>':''}
   <details class="dev-fold">
    <summary><span>🔧 모델 ID · API 키 입력 및 재시험</span></summary>
    <div class="dev-fold-body">
     ${keyFields()}
     <p class="dev-card-sub">연결 시험 성공 시 키가 이 휴대폰에 암호화 저장됩니다.</p>
    </div>
   </details>
  `;
  $('#model').value=state.model||defaults[id];
  $('#ai-connect').dataset.native='test';
  $('#ai-off').dataset.native='clear';
  if(state.configured){
   $('#secret').placeholder='저장된 키 사용';
   $('#ai-connect').textContent='응답 재시험';
  }
  $('#settings').insertAdjacentHTML('beforeend',`<div class="set-sheet" data-sheet-panel="diag" hidden>
   <div class="set-sheet-head"><button type="button" class="set-sheet-back" data-sheet-close="1">‹ 뒤로</button><span class="set-sheet-title">🛠️ 시스템 진단</span><span style="width:48px"></span></div>
   <div id="diagnostics" class="dev-card">
    <div class="dev-btn-grid">
     <button class="tr-btn primary" data-native="diagRun">진단 실행</button>
     <button class="tr-btn" data-native="diagCopy">복사</button>
     <button class="tr-btn" data-native="diagSave">파일 저장</button>
     <button class="tr-btn" data-native="diagClear">기록 삭제</button>
    </div>
    <pre id="diag-lines" class="dev-diag-pre"></pre>
   </div>
  </div>`);
  const badge=$('#set-badge-ai');if(badge)badge.textContent=name+(state.configured?' 저장됨':' 미연결');
 }
 function route(){
  if(!$('#ai-route'))return;
  const local=$('#engine').value==='local';
  if($('#live-talk')){
   $('#live-talk').disabled=!!state.switching;
   $('#live-talk').checked=!!state.live&&(!local||state.switching);
  }
  $('#ai-route').textContent=local?'이 휴대폰에서 처리':names[state.provider]+' · '+(state.live?state.liveModel:state.model);
 }
 function bindSettings(){
  const auth=$('#auth');
  $('#wake-controls').insertAdjacentHTML('afterbegin','<div id="permission-warning" hidden><p></p><button data-native="refresh">권한 요청</button><button data-native="permissions">이 앱 권한 설정</button></div>');
  $('#wake-input').innerHTML=options(state.devices.map(d=>[d.id,d.name]),state.device);
  $('#wake-list').dataset.native='refresh';
  $('#engine').innerHTML=options([['ai',state.provider===1?'Gemini · 음성 직접 질문':names[state.provider]+' · 한국어 음성 질문'],['local','로컬 호출 · 폰 명령']],state.local?'local':'ai');
  $('#auto-row').hidden=false;
  if(state.provider===3)$('#live-row').remove();
  if(state.provider===2)$('#live-row').lastChild.textContent='자연스러운 대화 · Realtime';
  $('#voice-once').hidden=false;$('#voice-once').dataset.native='once';
  $('#wake-controls').onclick=e=>{const b=e.target.closest('[data-native]');if(b){e.stopPropagation();action(b.dataset.native)}};
  auth.onclick=e=>{
   const b=e.target.closest('[data-native]');
   if(b){e.stopPropagation();action(b.dataset.native)}
  };
  $('#ai-overview').onclick=e=>{
   const b=e.target.closest('[data-ai]');if(!b||+b.dataset.ai===state.provider)return;
   if(state.active)return alert('음성 대화를 먼저 중지하세요.');
   if($('#secret').value&&!confirm('입력 중인 키를 지우고 전환할까요?'))return;
   send('provider',{provider:+b.dataset.ai});
  };
  $('#model').oninput=$('#secret').oninput=()=>{
   testTicket++;$('#test-result').textContent='';$('#ai-connect').disabled=false;
   if($('#live-test'))$('#live-test').disabled=false;
  };
  $('#engine').onchange=e=>{
   if(state.active){e.target.value=state.local?'local':'ai';return alert('음성을 먼저 중지하세요.')}
   state.local=e.target.value==='local';send('local',{on:state.local});route();
  };
  $('#wake-input').onchange=e=>setAudio(+e.target.value);
  if($('#live-talk'))$('#live-talk').onchange=e=>{
   const on=e.target.checked;
   if(on&&!state.configured){
    e.target.checked=false;
    if($('#secret').value.trim())return action('test',true);
    $('#secret').focus();return alert('아래에서 API 키를 한 번 연결하세요.');
   }
   send('live',{on,camera:!!Cam.enabled()});
  };
  $('#auto-wake').onchange=e=>{
   const on=e.target.checked;
   if(on&&!state.local&&!state.configured){e.target.checked=false;$('#secret').focus();return alert('API 키를 입력하고 연결 시험을 눌러 주세요.')}
   send(on?'auto':'stop',{camera:!!window.Cam?.enabled()});
  };
  Cam.mount($('#wake-controls .more-body'));
  window.MamaGlasses?.mount($('#wake-controls .more-body'));
  route();
 }
 function audioRoles(){
  const micList=state.mics||[];
  return {
   choices:options(state.devices.map(d=>[d.id,d.name]),state.device),
   speakerChoices:options(state.devices.map(d=>[d.id,d.name]),state.device),
   micChoices:options(micList.map(d=>[d.id,d.name]),state.micDevice??state.device),
   active:state.active,testing:state.audioTesting,pairedAudio:state.pairedAudio
  };
 }
 function deviceActions(){
  const choices=state.devices.map(d=>[d.id,d.name]);
  return `<section id="tools" class="dev-hub">
   <div class="dev-card" ${state.pairedAudio?'hidden':''}>
    <div class="dev-card-head"><span class="dev-card-title">🎵 오디오 · 음악 정책</span><span class="dev-pill">음질 보호</span></div>
    <article><label>예비 장치<select id="backup">${options([[-1,'자동 전환 끔'],...choices],state.backup)}</select></label></article>
    <article><label>음악 재생 중<select id="music-mode" ${state.active?'disabled':''}>${options([[0,'음질 우선 · 호출 일시정지'],[1,'음질 우선 · 폰 마이크로 호출'],[2,'이어폰 마이크 유지']],state.musicMode??1)}</select></label></article>
    <p class="dev-card-sub">음악 시작 시 통화 모드를 풀어 고음질을 유지합니다. 변경은 음성 종료 후 가능합니다.</p>
   </div>
   <details class="dev-fold">
    <summary><span>🔗 네이버 지도 · 앱 실행 · 전화 연동</span></summary>
    <div class="dev-fold-body">
     <p class="dev-card-sub">지도 접근성을 켜면 “안내 종료”, “거리순 눌러 줘”를 음성으로 조작합니다.</p>
     <button class="tr-btn" data-native="mapAccess">네이버 지도 접근성 설정</button>
     <div class="dev-row"><input id="app-alias" maxlength="30" placeholder="앱 별칭 (예: 내비)"><button class="tr-btn primary" data-native="appAlias">앱 지정</button></div>
     <div class="dev-btn-grid"><button class="tr-btn" data-native="contacts">연락처 허용</button><button class="tr-btn" data-native="calling">직접 발신 허용</button></div>
    </div>
   </details>
   <details class="dev-fold">
    <summary><span>🛠️ 장치 진단 · 권한 · 원본 사진 정보</span></summary>
    <div class="dev-fold-body">
     <button class="tr-btn" data-native="refresh">전체 권한 확인 · 목록 새로고침</button>
     <button class="tr-btn" data-native="scan">BLE 검색과 서비스 조회</button>
     <div class="dev-btn-grid">
      <button class="tr-btn" data-native="profiles">안경 판별 기준</button>
      <button class="tr-btn" data-native="inspect">원본 사진 정보</button>
     </div>
    </div>
   </details>
  </section>`;
 }
 function paintDevices(){
  const cards=$('#connected-batt');
  if(cards&&battRows){
   const signature=JSON.stringify([battRows,state.paired,state.device]);
   if(cards.dataset.signature===signature)return;
   cards.dataset.signature=signature;
   const selected=state.devices.find(d=>d.id===state.device)?.name;
   const pairedOpen=!!cards.querySelector('details.dev-fold[open]');
   const connected=battRows.map(d=>{
    const batt=Number.isInteger(d.battery)&&d.battery>=0&&d.battery<=100?`<span class="dev-pill batt">🔋 ${d.battery}%</span>`:'';
    const sel=d.name===selected?'<span class="dev-pill on">사용 중</span>':'';
    return `<div class="dev-item"><div class="dev-item-main"><span class="dev-item-name">● ${escapeText(d.name)}</span><div class="dev-item-meta">${sel}${batt}${d.role?`<span>${escapeText(d.role)}</span>`:''}${!batt&&d.batteryInfo?`<span>${escapeText(d.batteryInfo)}</span>`:''}</div></div><button type="button" class="dev-item-btn" data-native="bluetooth" aria-label="${escapeText(d.name)} 관리용 Android 블루투스 설정 열기">설정</button></div>`;
   }).join('');
   const pairedList=(state.paired||[]).map(name=>`<div class="dev-item"><div class="dev-item-main"><span class="dev-item-name">○ ${escapeText(name)}</span><div class="dev-item-meta"><span>등록됨 · 미연결</span></div></div><button type="button" class="dev-item-btn" data-native="bluetooth" aria-label="${escapeText(name)} 관리용 Android 블루투스 설정 열기">연결</button></div>`).join('');
   cards.innerHTML=(connected||'<div class="dev-empty">연결된 블루투스 기기가 없습니다.</div>')+
    (pairedList?`<details class="dev-fold" style="margin-top:8px" ${pairedOpen?'open':''}><summary><span>이전에 등록한 기기 (${state.paired.length})</span></summary><div class="dev-fold-body">${pairedList}</div></details>`:'');
  }
 }
 let lastSnapshot='';
 function update(poll=false){
  const raw=MyAI.snapshot();
  if(poll===true&&raw===lastSnapshot&&Date.now()-battAt<240000)return;
  lastSnapshot=raw;
  const routes=s=>JSON.stringify([s.device,s.backup,s.active,s.pairedAudio,s.audioTesting,s.micDevice,s.mics,s.devices.map(d=>[d.id,d.name])]);
  const prior=routes(state);
  state=JSON.parse(raw);alias=state.alias;
  const actual=$('#audio-actual');
  if(actual)actual.textContent=state.audioInfo||'대기 중 · 테스트로 실제 경로를 확인하세요.';
  const permissionNote=$('#phone-permissions');
  if(permissionNote){
   const missing=[['cameraPermission','카메라'],['micPermission','마이크'],['btPermission','주변 기기'],['notificationPermission','알림']].filter(([k])=>state[k]===false).map(([,v])=>v);
   const warning=$('#permission-warning');
   if(warning){
    warning.hidden=!missing.length;
    warning.querySelector('p').textContent=(state.secondaryProfile?'별도 프로필에서 실행 중입니다. 복제 표시가 없는 앱을 열거나 여기서 권한을 허용하세요. ':'')+'필요한 권한 · '+missing.join(', ');
   }
   permissionNote.textContent=missing.length?'이 앱에서 허용 필요 · '+missing.join(', ')+' · 기기 탭에서 권한 확인을 누르세요.':'';
  }
  if(prior!==routes(state)){
   if(page===1){const y=$('main').scrollTop;render();$('main').scrollTop=y;return}
   if($('#wake-input'))$('#wake-input').innerHTML=options(state.devices.map(d=>[d.id,d.name]),state.device);
  }
  if($('#wake-input'))$('#wake-input').disabled=!!state.pairedAudio||!!state.audioTesting;
  if($('#wake-mic'))$('#wake-mic').textContent='선택한 마이크 · '+(state.mics.find(d=>d.id===state.micDevice)?.name||'미선택');
  const badge=$('#ai-badge');
  $('#subtitle').textContent=state.local?'로컬 호출':state.live?state.liveModel:state.model;
  const ver=$('#app-version');
  if(ver&&state.appLabel)ver.parentElement.firstChild.textContent=state.appLabel+' ';
  if(ver)ver.textContent='V '+(state.version||'?').split('-')[0];
  if($('#music-mode'))$('#music-mode').disabled=!!state.active;
  if($('#auto-wake')){
   $('#auto-wake').checked=!!state.auto;$('#auto-wake').disabled=!!state.switching;
   $('#engine').value=state.local?'local':'ai';
   route();
  }
  if($('#voice-once'))$('#voice-once').disabled=!!state.active;
  if($('#wake-input'))$('#wake-input').disabled=!!state.active;
  if($('#update-state')){
   $('#update-state').textContent=state.updateStatus||'';
   $('[data-native="update"]').disabled=!!state.updating;
  }
  const active=state.active;
  $('#listen').textContent=active?'음성 종료':'음성 시작';
  const phase=state.status||'대기';
  const trouble=/실패|끊김|오류|불일치|복구|불가|권한 필요/.test(phase);
  const liveOn=active&&state.streaming;
  const waiting=active&&state.waitingWake&&!liveOn&&!state.switching&&!trouble;
  const mode=state.switching?'전환 중':!active?'음성 꺼짐':phase==='음성 종료 중'?phase:
    liveOn?names[state.provider]+(state.provider===2?' Realtime':' Live'):waiting?'호출 대기':'음성 서비스';
  const title=mode;
  const detail=trouble||state.switching||phase.startsWith('음악 재생 중')?phase:!active?'마이크 꺼짐':waiting&&phase!=='음성 종료 중'?
    ((state.configured&&state.provider!==3?alias+'야 · Live / ':'')+(state.localAlias||'비서')+'야 · 로컬'):phase.replace(/^대화 중 · /,'');
  const label='● '+title+'\n'+detail;
  if(badge.textContent!==label){
   badge.textContent=label;
   badge.style.cssText='white-space:pre-line;text-align:right;line-height:1.4;max-width:58%;height:auto;overflow-wrap:anywhere;color:'+(trouble?'#ff988a':state.streaming?'#80efbd':waiting?'#ffd577':'#cfdaef');
  }
  $('#wake-status').style.display='none';
  const indicator=$('#home-state');
  if(indicator)indicator.style.display='none';
  const status=mode+' · '+detail;
  if(indicator)indicator.dataset.active=active?'true':'false';
  if($('#wake-status').textContent!==status)$('#wake-status').textContent=status;
  if(last!==status){history.unshift(new Date().toLocaleTimeString('ko-KR')+'  '+status);history.length=Math.min(history.length,60);last=status}
  const ev=Array.isArray(state.events)?state.events:[];
  const voiceEvents=Array.isArray(state.voiceEvents)?state.voiceEvents:[];
  const panel=$('#diag-lines');
  if(panel)panel.textContent=(voiceEvents.length?['[음성 진단]',...voiceEvents,'[전체 진단]',...ev]:ev).join('\n')||'기록 없음 · 진단 실행을 눌러 주세요.';
  if($('#wake-log-body'))$('#wake-log-body').textContent=[...voiceEvents,...ev,...history].slice(0,80).join('\n');
  if(indicator&&indicator.textContent!==status)indicator.textContent=status;
  battRows=state.connected??state.devices.filter(d=>d.bluetooth);
  const info=$('#connection-note');
  if(info)info.textContent=state.connectionNote||'마이크 목록에는 통화 가능한 장치만 표시됩니다.';
  paintBatt();
  Usage.mic(!!active);Usage.live(!!state.streaming);
  window.Interpreter?.syncState?.({active:!!active,phase:state.status||'',streaming:!!state.streaming});
  const sample=JSON.stringify(battRows);
  if(sample!==lastSample||Date.now()-battAt>=240000){
   lastSample=sample;battAt=Date.now();recordBattery(battRows);
  }
  const hero=$('[data-voice] span');
  if(hero)hero.innerHTML=active?'음성 종료<small>'+escapeText(mode)+' · '+escapeText(detail)+'</small>':'말로 대화하기<small>'+(state.live&&!state.local?'눌러서 실시간 대화 시작':'“'+escapeText(alias)+'야” · 눌러서 질문')+'</small>';
 }
 function setAudio(device=state.device,backup=state.backup,mic=state.micDevice){
  if(state.pairedAudio){render();return}
  if(state.audioTesting)return;
  if(state.active&&!confirm('현재 대화를 종료하고 선택한 장치로 음성을 다시 시작할까요? Live 대화 내용은 이어지지 않습니다.')){render();return}
  if(device!==undefined&&device>=0)state.device=device;
  if(mic!==undefined&&mic>=0)state.micDevice=mic;
  state.backup=backup===state.device?-1:backup;
  send('route',{device:state.device,backup:state.backup,mic:state.micDevice??-1});
  if($('#backup'))$('#backup').value=state.backup;
  refreshDevices();
 }
 function mount(){
  document.body.classList.add('android');
  testTicket++;
  if(page===3){setting();bindSettings()}
  if(page===1){
   loadMedia(false);
   const music=$('#music-mode');
   if(music)music.onchange=()=>send('musicMode',{mode:+music.value});
   const priority=$('#paired-audio');
   if(priority)priority.onchange=()=>send('pairedAudio',{enabled:priority.checked});
   $('#backup').disabled=!!state.audioTesting||!!state.pairedAudio;
   $('#backup').onchange=()=>setAudio(state.device,+$('#backup').value);
   for(const name of ['micCheck','speakerCheck']){
    const button=$(`[data-native="${name}"]`);
    if(button){button.disabled=!!state.audioTesting;button.onclick=e=>{e.stopPropagation();if(state.active)return alert('음성을 먼저 중지하세요.');send(name,{input:name==='micCheck'})}}
   }
  }
  $('#listen').onclick=voice;
  const stop=$('#speak-stop');if(stop)stop.onclick=()=>{send('speakStop')};
  const dict=$('#dictate');if(dict)dict.onclick=()=>{dict.disabled=true;$('#msg').textContent='말씀하세요…';send('dictate')};
  $('#ask').onsubmit=e=>{
   e.preventDefault();
   const input=$('#ask input'),q=input.value.trim();
   if(!q||pending)return;
   const local=Glasses.localReply(q);
   if(!local&&!/^(기억해 |기억 검색 )/.test(q)&&!state.configured)return alert('설정에서 API 키를 연결하세요.');
   input.value='';pending=true;LiveTalk.next(q);
   if(local)return answer(local);
   $('#answer p').textContent='답변을 기다리고 있어요.';
   send('ask',{text:q});
  };
  update();
 }
 // 문장 입력칸의 '말하기' 버튼: AndroidSpeech가 받아쓴 글자를 입력칸에 채운다.
 function dictated(text,error){
  const dict=$('#dictate');if(dict)dict.disabled=false;
  const input=$('#ask input');
  if(text&&input){input.value=(input.value?input.value+' ':'')+text;input.focus();$('#msg').textContent='말한 내용을 입력칸에 넣었어요. 보내기를 누르세요.';return}
  $('#msg').textContent=error?'음성 입력 실패 · '+error:'무슨 말인지 못 들었어요. 다시 눌러 말씀해 주세요.';
 }
 // AI가 읽어주는 동안에는 말하기·음성 시작 버튼을 숨기고 '음성 중지' 버튼만 보여준다.
 function speaking(on){
  const stop=$('#speak-stop'),dict=$('#dictate'),listen=$('#listen');
  if(stop)stop.hidden=!on;
  if(dict)dict.hidden=!!on;
  if(listen){if(on&&listen.textContent==='음성 시작')listen.hidden=true;else if(!on)listen.hidden=false}
 }
 function answer(text){pending=false;LiveTalk.reply('',text)}
 function talk(heard,said){pending=false;LiveTalk.reply(heard||'',said||'')}
 function voice(){send(state.active?'stop':'voice',{camera:!!window.Cam?.enabled()})}
 function tested(ticket,ok,message){
  if(ticket!==testTicket||!$('#test-result'))return;
  const elapsed=window.__mamaTestAt?Math.max(1,Date.now()-window.__mamaTestAt):0;
  const result=$('#test-result'),liveResult=$('#live-test-result');
  if(ok){
   $('#secret').value='';update();route();
   const chip=$('#ai-overview [aria-pressed=true]');
   if(state.configured){
    chip.dataset.kind='saved';chip.querySelector('small').textContent='키 저장됨';
    $('#ai-details').textContent=names[state.provider]+' · 키 저장됨';
    $('#ai-proof').hidden=false;$('#ai-proof').textContent='이 휴대폰에 암호화 저장됨 · '+state.model;
   }
  }
  const text=elapsed?`${message} (${elapsed}ms)`:message;
  result.dataset.ok=String(ok);result.textContent=text;
  if(liveResult&&window.__mamaTestType==='liveTest'){liveResult.dataset.ok=String(ok);liveResult.textContent=text;}
  $('#ai-connect').disabled=false;
  $('#ai-connect').textContent=state.configured?'응답 재시험':'연결 시험';
  if($('#live-test'))$('#live-test').disabled=false;
 }
 function action(name,enableLive=false){
  if(name==='test'||name==='liveTest'){
   const provider=state.provider,model=$('#model').value.trim(),key=String($('#secret').value??'').replace(/[\s\u200B-\u200D\uFEFF]/g,'');
   const ticket=++testTicket;
   window.__mamaTestType=name;window.__mamaTestAt=Date.now();
   if(!model||(!key&&!state.configured))return tested(ticket,false,'모델 ID와 API 키를 입력하세요.');
   if(name==='liveTest'&&(key||!state.configured))return tested(ticket,false,'먼저 일반 연결 시험으로 키를 저장하세요.');
   $('#ai-connect').disabled=true;
   if($('#live-test'))$('#live-test').disabled=true;
   $('#test-result').removeAttribute('data-ok');
   $('#test-result').textContent='연결 확인 중…';
   if($('#live-test-result')&&name==='liveTest'){$('#live-test-result').removeAttribute('data-ok');$('#live-test-result').textContent='Live 연결 확인 중…';}
   send('test',{provider,model,key,ticket,enableLive,liveTest:name==='liveTest'});return;
  }
  if(name==='appAlias')return send(name,{name:$('#app-alias').value.trim()});
  if(name==='alias')return send(name,{alias:$('#alias').value.trim()});
  if(name==='localAlias')return send(name,{localAlias:$('#local-alias').value.trim()});
  if(name==='clear'&&!confirm(names[state.provider]+' 키를 삭제하고 음성을 중지할까요?'))return;
  send(name);
 }
 function changed(){const y=$('main').scrollTop;update();render();window.Interpreter?.syncState?.(state);$('main').scrollTop=y}
 async function photo(token,id){
  let data='',why='';
  try{if(!Cam.enabled())why='카메라 사용 꺼짐';else if(document.hidden)why='화면 가림';else data=(await Cam.capture()).data}catch(e){why='촬영 실패 '+e.name+' '+e.message}
  if(!data)console.log('CAMERA_PHOTO '+why);
  // camera.js가 #answer 앞에 따로 꿒는 미리보기(#cam-shot)는 다음 촬영 때 지워진다.
  // 대화 기록(#talk-log)에 넣어 두면 전사문이 와도 사라지지 않고 계속 확인할 수 있다.
  if(data&&window.LiveTalk?.shot){
   document.querySelector('#cam-shot')?.remove();
   window.LiveTalk.shot('data:image/jpeg;base64,'+data,id);
  }
  if(data&&!document.hidden){
   const image=Array.from(document.querySelectorAll('#talk-log img')).at(-1);
   if(image?.decode)await Promise.race([image.decode().catch(()=>{}),new Promise(done=>setTimeout(done,500))]);
  }
  send('frame',{token,data:Cam.enabled()&&!document.hidden?data:''});
 }
 // 스트리밍 화면이 켜져 있으면 1초에 한 장씩 Live로 넘겨 상황 변화를 모델이 따라가게 한다.
 // 스트리밍 중에는 카메라를 새로 열지 않고 그 화면에서 프레임을 뜯는다.
 let feedTimer=0,feedNote='';
 function feedSend(data){
  // 브리지 직접 호출이 막힌 기기에서는 post 채널로 보낸다(둘 다 같은 Realtime.pushFrame 으로 들어간다).
  if(typeof window.MyAI?.liveFrame==='function'){window.MyAI.liveFrame(data);return 'bridge'}
  send('frame',{token:'live',data});return 'post';
 }
 function feed(){
  const on=!!(window.Cam?.isPreviewing?.()&&!window.Cam.glasses?.()&&window.Cam?.frame);
  if(!on&&feedTimer){clearInterval(feedTimer);feedTimer=0;feedNote='';return}
  if(on&&!feedTimer)feedTimer=setInterval(()=>{
   if(!state.active||document.hidden)return;
   try{
    const f=Cam.frame();
    if(f&&f.data){const via=feedSend(f.data);if(feedNote!==via){feedNote=via;send('log',{text:'Live 영상 프레임 전송 시작 · '+via})}}
    else if(feedNote!=='empty'){feedNote='empty';send('log',{text:'Live 영상 프레임 없음 · 스트리밍 화면 확인'})}
   }catch(e){if(feedNote!=='err'){feedNote='err';send('log',{text:'Live 영상 프레임 실패 · '+(e&&e.message||e)})}}
  },1000);
 }
 function back(){if(page===0&&!$('#tools'))return send('exit');page=0;render()}
 document.addEventListener('visibilitychange',()=>{if(!document.hidden)update()});
 let timer;
 function schedule(){
  clearTimeout(timer);
  if(!document.hidden)timer=setTimeout(()=>{if(!document.hidden){update(true);feed();schedule()}},state.audioTesting?200:state.streaming||state.switching?400:state.active?900:2000);
 }
 document.addEventListener('visibilitychange',schedule);
 schedule();
 return {paintDevices,audioRoles,setAudio,send,action,tested,photo,deviceActions,mount,voice,dictated,answer,talk,speaking,changed,back};
})() : null;
