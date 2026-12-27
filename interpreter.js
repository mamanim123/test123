// 전용 양방향 동시통역 UI/UX (대면 분할 + 180도 반전 + 실시간 스트리밍 자막 + 대화 타임라인)
(function(){
 const KEY='mama.interp.prefs.v1';
 const VOICE_KEY='mama.translate.voice';
 const LANGS=[
  {id:'auto',label:'자동 감지',code:''},
  {id:'영어',label:'영어',code:'en-US'},
  {id:'일본어',label:'일본어',code:'ja-JP'},
  {id:'중국어',label:'중국어',code:'zh-CN'},
  {id:'베트남어',label:'베트남어',code:'vi-VN'},
  {id:'태국어',label:'태국어',code:'th-TH'},
  {id:'스페인어',label:'스페인어',code:'es-ES'},
  {id:'프랑스어',label:'프랑스어',code:'fr-FR'},
  {id:'독일어',label:'독일어',code:'de-DE'},
  {id:'러시아어',label:'러시아어',code:'ru-RU'},
  {id:'이탈리아어',label:'이탈리아어',code:'it-IT'},
  {id:'인도네시아어',label:'인도네시아어',code:'id-ID'},
  {id:'카자흐어',label:'카자흐어',code:'kk-KZ'}
 ];
 const SIZES=['md','lg','xl'];
 let prefs={mode:'bidi',lang:'auto',view:'split',flipped:false,size:'lg'};
 try{Object.assign(prefs,JSON.parse(localStorage.getItem(KEY)||'{}'))}catch{}
 let turns=[];
 let active=false;
 let selectMode=false, selectedIds=new Set();
 let phaseText='통역을 시작하려면 아래 버튼을 누르세요';
 let root=null;

 function savePrefs(){try{localStorage.setItem(KEY,JSON.stringify(prefs))}catch{}}
 function getVoice(){try{return localStorage.getItem(VOICE_KEY)==='Kore'?'Kore':'Puck'}catch{return 'Puck'}}
 function toggleVoice(){const next=getVoice()==='Puck'?'Kore':'Puck';try{localStorage.setItem(VOICE_KEY,next)}catch{}paint();return next}

 function koRatio(text){
  const clean=(text||'').replace(/\s+/g,'');
  if(!clean)return 0;
  const ko=(clean.match(/[가-힣]/g)||[]).length;
  return ko/clean.length;
 }

 function classifyDir(heard,said){
  if(prefs.mode==='listen')return 'in';
  const hKo=koRatio(heard), sKo=koRatio(said);
  if(hKo>=0.35&&sKo<0.25)return 'out';
  if(sKo>=0.35&&hKo<0.25)return 'in';
  if(hKo>sKo+0.15)return 'out';
  return 'in';
 }

 function langCodeFor(text,dir){
  if(dir==='in')return 'ko-KR';
  const found=LANGS.find(l=>l.id===prefs.lang);
  if(found&&found.code)return found.code;
  if(/[\u3040-\u30ff]/.test(text))return 'ja-JP';
  if(/[\u4e00-\u9fff]/.test(text))return 'zh-CN';
  if(/[\u0e00-\u0e7f]/.test(text))return 'th-TH';
  return 'en-US';
 }

 function nativePhone(){return typeof Phone!=='undefined'&&Phone?Phone:null}
 function speakText(text,langCode){
  if(!text)return;
  const p=nativePhone();
  if(p?.send){
   p.send('speak',{text,lang:langCode||'ko-KR'});
   return;
  }
  if('speechSynthesis' in window){
   window.speechSynthesis.cancel();
   const u=new SpeechSynthesisUtterance(text);
   if(langCode)u.lang=langCode;
   window.speechSynthesis.speak(u);
  }
 }

 function copyText(text){
  if(!text)return;
  navigator.clipboard?.writeText(text).catch(()=>{});
 }

 function esc(s){return (s||'').replace(/[&<>"']/g,c=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]))}

 function buildInterpreterParam(){
  if(prefs.mode==='listen')return 'auto';
  return 'bidi:'+(prefs.lang||'auto');
 }

 function toggleSession(){
  const p=nativePhone();
  if(p?.send){
   if(active){
    p.send('stop');
   }else{
    p.send('voice',{
     camera:false,
     question:'',
     interpreter:buildInterpreterParam(),
     voice:getVoice()
    });
   }
   return;
  }
  alert('동시통역 음성 세션은 Android 앱(MaMa-AI)에서 동작합니다.');
 }

 function ensureRoot(){
  if(root)return root;
  const phone=document.getElementById('phone')||document.body;
  root=document.createElement('section');
  root.id='interp-screen';
  root.hidden=true;
  root.setAttribute('aria-label','실시간 동시통역');
  phone.appendChild(root);
  root.addEventListener('click',onClick);
  root.addEventListener('change',onChange);
  return root;
 }

 function onChange(e){
  const sel=e.target.closest('[data-interp-lang]');
  if(sel){
   prefs.lang=sel.value||'auto';savePrefs();paint();
   const p=nativePhone();
   if(active&&prefs.mode==='bidi'&&p?.send){
    p.send('voice',{camera:false,question:'',interpreter:buildInterpreterParam(),voice:getVoice()});
   }
   return;
  }
  const pick=e.target.closest('[data-interp-pick]');
  if(pick){
   const id=pick.dataset.interpPick;
   if(pick.checked)selectedIds.add(id);else selectedIds.delete(id);
   paint();
  }
 }

 function onClick(e){
  const btn=e.target.closest('[data-interp]');
  if(!btn)return;
  const act=btn.dataset.interp;
  if(act==='close'){close();return}
  if(act==='mode'){
   prefs.mode=btn.dataset.val;savePrefs();paint();
   const p=nativePhone();
   if(active&&p?.send){
    p.send('voice',{camera:false,question:'',interpreter:buildInterpreterParam(),voice:getVoice()});
   }
   return;
  }
  if(act==='lang'){
   prefs.lang=btn.dataset.val;savePrefs();paint();
   const p=nativePhone();
   if(active&&prefs.mode==='bidi'&&p?.send){
    p.send('voice',{camera:false,question:'',interpreter:buildInterpreterParam(),voice:getVoice()});
   }
   return;
  }
  if(act==='flip'){prefs.flipped=!prefs.flipped;savePrefs();paint();return}
  if(act==='view'){prefs.view=prefs.view==='split'?'chat':'split';savePrefs();paint();return}
  if(act==='size'){
   const idx=(SIZES.indexOf(prefs.size)+1)%SIZES.length;
   prefs.size=SIZES[idx];savePrefs();paint();return;
  }
  if(act==='voice'){toggleVoice();return}
  if(act==='kakao'){shareKakao(false);return}
  if(act==='kakaoSelected'){shareKakao(true);return}
  if(act==='clear'){
   if(!turns.length){selectMode=false;paint();return}
   selectMode=!selectMode;
   if(!selectMode)selectedIds.clear();
   paint();return;
  }
  if(act==='deleteSelected'){
   if(!selectedIds.size){alert('삭제할 대화를 선택하세요.');return}
   turns=turns.filter(t=>!selectedIds.has(String(t.id)));
   selectedIds.clear();selectMode=false;paint();return;
  }
  if(act==='deleteAll'){
   turns=[];selectedIds.clear();selectMode=false;paint();return;
  }
  if(act==='cancelSelect'){
   selectedIds.clear();selectMode=false;paint();return;
  }
  if(act==='toggle'){toggleSession();return}
  if(act==='speak'){
   const t=turns.find(x=>String(x.id)===btn.dataset.id);
   if(t)speakText(t.said||t.heard,langCodeFor(t.said||t.heard,t.dir));
   return;
  }
  if(act==='copy'){
   const t=turns.find(x=>String(x.id)===btn.dataset.id);
   if(t)copyText((t.heard?t.heard+'\n':'')+(t.said||''));
   return;
  }
 }

 function latestByDir(dir){
  for(let i=turns.length-1;i>=0;i--){
   if(turns[i].dir===dir&&(turns[i].said||turns[i].heard))return turns[i];
  }
  return null;
 }

 function paint(){
  const el=ensureRoot();
  if(el.hidden)return;
  const v=getVoice();
  const outTurn=latestByDir('out');
  const inTurn=latestByDir('in');
  const lastTurn=turns.length?turns[turns.length-1]:null;
  const lastDir=lastTurn?lastTurn.dir:'';
  const langLabel=prefs.mode==='listen'?'자동 감지 → 한국어':'한국어 ↔ '+(LANGS.find(l=>l.id===prefs.lang)?.label||'자동 감지');

  const topBar=`
   <div class="interp-top">
    <button type="button" class="interp-icon-btn" data-interp="close" aria-label="닫기">←</button>
    <div class="interp-modes" role="tablist">
     <button type="button" class="${prefs.mode==='bidi'?'on':''}" data-interp="mode" data-val="bidi">1:1 양방향</button>
     <button type="button" class="${prefs.mode==='listen'?'on':''}" data-interp="mode" data-val="listen">듣기 전용</button>
    </div>
    <div class="interp-tools">
     ${prefs.view==='split'&&prefs.mode==='bidi'?`<button type="button" class="interp-icon-btn ${prefs.flipped?'on':''}" data-interp="flip" title="상대 화면 180도 뒤집기">⇅</button>`:''}
     <button type="button" class="interp-icon-btn interp-kakao-btn" data-interp="kakao" title="카카오톡 공유">💬</button>
     <button type="button" class="interp-icon-btn" data-interp="size" title="글자 크기">Aa</button>
     <button type="button" class="interp-icon-btn ${selectMode?'on':''}" data-interp="clear" title="선택 삭제 / 전체 지우기">🗑</button>
    </div>
   </div>`;

  const otherLangs=LANGS.filter(l=>l.id!=='auto');
  const langBar=prefs.mode==='bidi'?`
   <div class="interp-langs" role="group" aria-label="상대 언어 선택">
    <button type="button" class="${prefs.lang==='auto'?'on':''}" data-interp="lang" data-val="auto">자동 감지</button>
    <select class="interp-lang-select ${prefs.lang!=='auto'?'on':''}" data-interp-lang aria-label="외국어 선택">
     <option value="auto"${prefs.lang==='auto'?' selected':''}>외국어 선택…</option>
     ${otherLangs.map(l=>`<option value="${l.id}"${prefs.lang===l.id?' selected':''}>${l.label}</option>`).join('')}
    </select>
   </div>`:`
   <div class="interp-listen-banner">어떤 외국어가 들려도 실시간 한국어 자막과 음성으로 통역합니다</div>`;

  let body='';
  if(selectMode){
   body=`
   <div class="interp-select-bar">
    <span>${selectedIds.size}개 선택됨</span>
    <div class="interp-pane-actions">
     <button type="button" class="interp-mini interp-kakao-btn" data-interp="kakaoSelected">💬 선택 카톡</button>
     <button type="button" class="interp-mini" data-interp="deleteSelected">선택 삭제</button>
     <button type="button" class="interp-mini" data-interp="deleteAll">전체 삭제</button>
     <button type="button" class="interp-mini" data-interp="cancelSelect">취소</button>
    </div>
   </div>
   <div class="interp-chat size-${prefs.size}">
    ${turns.length?turns.map(t=>{
     const idStr=String(t.id),checked=selectedIds.has(idStr);
     return `<label class="interp-bubble ${t.dir} interp-pick-item">
      <div class="interp-b-head">
       <span><input type="checkbox" data-interp-pick="${esc(idStr)}" ${checked?'checked':''}> ${t.dir==='out'?'나 → 상대':'상대 → 나'}</span>
      </div>
      ${t.heard?`<div class="interp-sub-txt">${esc(t.heard)}</div>`:''}
      <div class="interp-main-txt">${esc(t.said||'')}</div>
     </label>`;
    }).join(''):'<div class="interp-placeholder" style="margin:auto">저장된 통역 대화가 없습니다</div>'}
   </div>`;
  }else if(prefs.view==='split'){
   if(prefs.mode==='bidi'){
    body=`
    <div class="interp-split size-${prefs.size}">
     <div class="interp-pane interp-partner ${prefs.flipped?'flipped':''} ${lastDir==='out'?'active-pane':''}">
      <div class="interp-pane-head">
       <span>상대방 화면 · 외국어</span>
       <span class="interp-pane-actions">
        <button type="button" class="interp-mini ${prefs.flipped?'on':''}" data-interp="flip" title="상대방 화면 방향 전환">${prefs.flipped?'⇅ 마주보기':'⇅ 내 방향'}</button>
        ${outTurn?.said?`<button type="button" class="interp-mini" data-interp="speak" data-id="${outTurn.id}">🔊 다시 듣기</button>`:''}
       </span>
      </div>
      <div class="interp-pane-body ${outTurn&&!outTurn.end?'streaming':''}">
       ${outTurn?`<div class="interp-main-txt">${esc(outTurn.said||'번역 중…')}</div>
        ${outTurn.heard?`<div class="interp-sub-txt">${esc(outTurn.heard)}</div>`:''}`
        :`<div class="interp-placeholder">한국어로 말씀하시면 여기에 상대방 언어로 크게 표시됩니다</div>`}
      </div>
     </div>
     <div class="interp-divider">
      <span class="interp-badge ${active?'live':''}">${active?'● ':''}${esc(phaseText)} · ${esc(langLabel)}</span>
     </div>
     <div class="interp-pane interp-me ${lastDir==='in'?'active-pane':''}">
      <div class="interp-pane-head">
       <span>내 화면 · 한국어</span>
       ${inTurn?.said?`<button type="button" class="interp-mini" data-interp="speak" data-id="${inTurn.id}">🔊 다시 듣기</button>`:''}
      </div>
      <div class="interp-pane-body ${inTurn&&!inTurn.end?'streaming':''}">
       ${inTurn?`<div class="interp-main-txt">${esc(inTurn.said||'통역 중…')}</div>
        ${inTurn.heard?`<div class="interp-sub-txt">${esc(inTurn.heard)}</div>`:''}`
        :`<div class="interp-placeholder">상대방이 외국어로 말하면 여기에 한국어로 표시됩니다</div>`}
      </div>
     </div>
    </div>`;
   }else{
    body=`
    <div class="interp-split single size-${prefs.size}">
     <div class="interp-divider">
      <span class="interp-badge ${active?'live':''}">${active?'● ':''}${esc(phaseText)}</span>
     </div>
     <div class="interp-pane interp-me" style="flex:1">
      <div class="interp-pane-head">
       <span>실시간 한국어 자막</span>
       ${inTurn?.said?`<button type="button" class="interp-mini" data-interp="speak" data-id="${inTurn.id}">🔊 다시 듣기</button>`:''}
      </div>
      <div class="interp-pane-body ${inTurn&&!inTurn.end?'streaming':''}">
       ${inTurn?`<div class="interp-main-txt">${esc(inTurn.said||'통역 중…')}</div>
        ${inTurn.heard?`<div class="interp-sub-txt">${esc(inTurn.heard)}</div>`:''}`
        :`<div class="interp-placeholder">외국어 음성이 들리면 자동으로 언어를 감지해 한국어로 번역합니다</div>`}
      </div>
     </div>
    </div>`;
   }
  }else{
   body=`
   <div class="interp-chat size-${prefs.size}">
    ${turns.length?turns.map(t=>`
     <div class="interp-bubble ${t.dir} ${t.end?'':'streaming'}">
      <div class="interp-b-head">
       <span>${t.dir==='out'?'나 (한국어 → 외국어)':'상대 (외국어 → 한국어)'}</span>
       <div>
        ${t.said?`<button type="button" class="interp-mini" data-interp="speak" data-id="${t.id}">🔊</button>`:''}
        <button type="button" class="interp-mini" data-interp="copy" data-id="${t.id}">복사</button>
       </div>
      </div>
      <div class="interp-b-said">${esc(t.said||(t.end?'':'통역 중…'))}</div>
      ${t.heard?`<div class="interp-b-heard">${esc(t.heard)}</div>`:''}
     </div>`).join(''):`<div class="interp-placeholder" style="margin:auto">통역 대화 기록이 여기에 쌓입니다</div>`}
   </div>`;
  }

  const bottomBar=`
   <div class="interp-bottom">
    <button type="button" class="interp-sub-btn" data-interp="view">${prefs.view==='split'?'💬 기록':'◫ 분할'}</button>
    <button type="button" class="interp-mic ${active?'on':''}" data-interp="toggle">
     <span>${active?'■ 통역 중지':'🎙 통역 시작'}</span>
    </button>
    <button type="button" class="interp-sub-btn" data-interp="voice">${v==='Kore'?'👩 여성':'👨 남성'}</button>
   </div>`;

  el.innerHTML=topBar+langBar+body+bottomBar;
  const chat=el.querySelector('.interp-chat');
  if(chat)chat.scrollTop=chat.scrollHeight;
 }

 function open(mode,view){
  if(mode==='listen'||mode==='bidi'){prefs.mode=mode;savePrefs()}
  if(view==='split'||view==='chat'){prefs.view=view;savePrefs()}
  ensureRoot().hidden=false;
  paint();
 }
 function close(){
  if(root)root.hidden=true;
 }

 function onTurn(id,heard,said,end){
  if(!id)return;
  const dir=classifyDir(heard,said);
  const idx=turns.findIndex(t=>t.id===id);
  const item={id,heard:heard||'',said:said||'',end:!!end,dir};
  if(idx>=0)turns[idx]=item;
  else{
   turns.push(item);
   if(turns.length>60)turns=turns.slice(-60);
  }
  if(root&&!root.hidden)paint();
 }

 function exportText(onlySelected=false){
  const list=onlySelected?turns.filter(t=>selectedIds.has(String(t.id))):turns;
  if(!list.length)return '';
  const header='[MaMa-AI 동시통역 기록 · '+new Date().toLocaleString('ko-KR')+']';
  const lines=list.map(t=>{
   const tag=t.dir==='out'?'[나 → 상대]':'[상대 → 나]';
   const parts=[tag];
   if(t.heard)parts.push('원문: '+t.heard);
   if(t.said)parts.push('번역: '+t.said);
   return parts.join('\n');
  });
  return header+'\n\n'+lines.join('\n\n');
 }

 function shareKakao(onlySelected=false){
  const txt=exportText(onlySelected);
  if(!txt){alert(onlySelected?'카톡으로 보낼 대화를 선택하세요.':'공유할 통역 기록이 아직 없습니다.');return}
  if(typeof MyAI!=='undefined'&&MyAI?.shareToKakao){
   MyAI.shareToKakao(txt);
   return;
  }
  navigator.clipboard?.writeText(txt).then(()=>alert('통역 기록을 복사했습니다. 카카오톡에 붙여넣으세요.')).catch(()=>{});
 }

 function syncState(state){
  if(!state)return;
  active=!!state.active;
  const p=state.phase||state.status||'';
  if(p)phaseText=p;
  else phaseText=active?'통역 진행 중':'통역 대기 중';
  if(root&&!root.hidden)paint();
 }

 window.Interpreter={open,close,onTurn,syncState,exportText,shareKakao,isOpen:()=>!!(root&&!root.hidden)};
})();
