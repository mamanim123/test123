// 범용 AI 안경 커스터마이징 화면 (물리 버튼·카메라·소리·LED + 실시간 BLE 수신/전송 모니터)
(function(){
 const LOCAL_KEY='mama.glasses.custom.v1';
 let root=null, pollTimer=0, statusMsg='';

 function bridge(){return typeof MyAI!=='undefined'&&MyAI?MyAI:null}

 function loadState(){
  const b=bridge();
  if(b?.glassesCustomState){
   try{return JSON.parse(b.glassesCustomState())}catch{}
  }
  let cfg={singlePress:'explain',longPress:'interpreter',shutterSound:true,ledMode:'auto',autoSave:true};
  try{Object.assign(cfg,JSON.parse(localStorage.getItem(LOCAL_KEY)||'{}'))}catch{}
  return {config:cfg,logs:[],ready:false,name:'미연결 (PC 또는 대기 중)',address:'',autoPhoto:''};
 }

 function saveConfig(patch){
  const cur=loadState().config||{};
  const next={...cur,...patch};
  const b=bridge();
  if(b?.saveGlassesCustom){
   try{
    const saved=JSON.parse(b.saveGlassesCustom(JSON.stringify(next)));
    statusMsg='설정 저장 완료 · '+saved.singlePress+' / 소리 '+(saved.shutterSound?'켬':'끔')+' / LED '+saved.ledMode;
    paint();
    return;
   }catch{}
  }
  try{localStorage.setItem(LOCAL_KEY,JSON.stringify(next))}catch{}
  statusMsg='PC 로컬 설정 저장 완료';
  paint();
 }

 function sendCmd(hex){
  const val=(hex||'').trim();
  if(!val){statusMsg='HEX 명령을 입력하세요 (예: 02 01 01)';paint();return}
  const b=bridge();
  if(b?.sendGlassesCmd){
   statusMsg=b.sendGlassesCmd(val);
   paint();
   return;
  }
  statusMsg='PC에서는 BLE 명령을 직접 전송할 수 없습니다 (Android 앱에서 실행)';
  paint();
 }

 function esc(s){return String(s??'').replace(/[&<>"']/g,c=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]))}

 function ensureRoot(){
  if(root)return root;
  const phone=document.getElementById('phone')||document.body;
  root=document.createElement('section');
  root.id='custom-screen';
  root.hidden=true;
  root.setAttribute('aria-label','안경 커스텀');
  phone.appendChild(root);
  root.addEventListener('click',onClick);
  root.addEventListener('change',onChange);
  return root;
 }

 function onClick(e){
  const btn=e.target.closest('[data-custom]');
  if(!btn)return;
  const act=btn.dataset.custom;
  if(act==='close'){close();return}
  if(act==='refresh'){paint();return}
  if(act==='clearLogs'){bridge()?.clearGlassesBleLog?.();statusMsg='BLE 로그를 비웠습니다';paint();return}
  if(act==='send'){
   const inp=root.querySelector('#custom-hex');
   sendCmd(inp?inp.value:'');
   return;
  }
  if(act==='preset'){
   const hex=btn.dataset.hex||'';
   const inp=root.querySelector('#custom-hex');
   if(inp)inp.value=hex;
   sendCmd(hex);
   return;
  }
  if(act==='toggleAutoPhoto'){
   bridge()?.toggleAutoPhoto?.();
   setTimeout(paint,250);
   return;
  }
 }

 function onChange(e){
  const el=e.target;
  const key=el.dataset.cfg;
  if(!key)return;
  const val=el.type==='checkbox'?el.checked:el.value;
  saveConfig({[key]:val});
 }

 function paint(){
  const el=ensureRoot();
  if(el.hidden)return;
  if(document.activeElement?.id==='custom-hex'){
   const logEl=root.querySelector('.custom-logs');
   if(logEl){
    const logs=loadState().logs||[];
    logEl.textContent=logs.length?logs.join('\n'):'수신된 BLE 값이 아직 없습니다.\n안경 버튼을 누르거나 연결하면 실제 패킷이 여기에 표시됩니다.';
   }
   return;
  }
  const prevScroll=root.querySelector('.custom-body')?.scrollTop||0;
  const st=loadState();
  const c=st.config||{};
  const logs=Array.isArray(st.logs)?st.logs:[];
  const activeInput=root.querySelector('#custom-hex');
  const prevHex=activeInput?activeInput.value:'02 01 01';

  el.innerHTML=`
   <div class="custom-top">
    <button type="button" class="interp-icon-btn" data-custom="close" aria-label="닫기">←</button>
    <strong>안경 커스텀</strong>
    <button type="button" class="interp-icon-btn" data-custom="refresh" title="새로고침">↻</button>
   </div>
   <div class="custom-body">
    <article class="custom-card">
     <div class="line"><b>연결 상태 · ${esc(st.name||'안경')}</b><span class="custom-pill ${st.ready?'on':''}">${st.ready?'SDK 준비됨':'대기/미연결'}</span></div>
     <small>${esc(st.address||'기기 탭에서 안경을 먼저 연결하세요')}${st.autoPhoto?' · '+esc(st.autoPhoto):''}</small>
     ${statusMsg?`<div class="custom-msg">${esc(statusMsg)}</div>`:''}
    </article>

    <article class="custom-card">
     <h2>1. 물리 버튼 커스터마이징 (모든 AI 안경)</h2>
     <label class="custom-row"><span>한 번 누르기 (셔터/버튼)</span>
      <select data-cfg="singlePress">
       <option value="explain" ${c.singlePress==='explain'?'selected':''}>사진 찍고 AI 설명</option>
       <option value="translate" ${c.singlePress==='translate'?'selected':''}>사진 한국어 번역</option>
       <option value="saveOnly" ${c.singlePress==='saveOnly'?'selected':''}>원본 사진만 저장</option>
      </select>
     </label>
     <label class="custom-row"><span>보조 / 길게 누르기</span>
      <select data-cfg="longPress">
       <option value="interpreter" ${c.longPress==='interpreter'?'selected':''}>동시통역 전환</option>
       <option value="stream" ${c.longPress==='stream'?'selected':''}>실시간 스트리밍</option>
       <option value="stop" ${c.longPress==='stop'?'selected':''}>음성 중지</option>
       <option value="none" ${c.longPress==='none'?'selected':''}>사용 안 함</option>
      </select>
     </label>
     <div class="line" style="margin-top:8px">
      <small>버튼 사진 자동 수신 · 분석</small>
      <button type="button" class="interp-mini" data-custom="toggleAutoPhoto">켜기/끄기 전환</button>
     </div>
    </article>

    <article class="custom-card">
     <h2>2. 카메라 · 소리 · LED 설정</h2>
     <label class="custom-row"><span>촬영 결과 음성 안내(소리)</span>
      <input type="checkbox" data-cfg="shutterSound" ${c.shutterSound!==false?'checked':''}>
     </label>
     <label class="custom-row"><span>원본 사진 갤러리 자동 저장</span>
      <input type="checkbox" data-cfg="autoSave" ${c.autoSave!==false?'checked':''}>
     </label>
     <label class="custom-row"><span>안경 LED 표시 모드</span>
      <select data-cfg="ledMode">
       <option value="auto" ${c.ledMode==='auto'?'selected':''}>자동 (기본)</option>
       <option value="dim" ${c.ledMode==='dim'?'selected':''}>절전 · 약하게</option>
       <option value="off" ${c.ledMode==='off'?'selected':''}>끄기 (지원 기기)</option>
      </select>
     </label>
    </article>

    <article class="custom-card">
     <div class="line"><h2>3. 실시간 BLE 값 수신 · 명령 테스트</h2><button type="button" class="interp-mini" data-custom="clearLogs">지우기</button></div>
     <div class="custom-presets">
      <button type="button" class="interp-mini" data-custom="preset" data-hex="02 01 01">촬영 (02 01 01)</button>
      <button type="button" class="interp-mini" data-custom="preset" data-hex="02 01 04">전송모드 (02 01 04)</button>
      <button type="button" class="interp-mini" data-custom="preset" data-hex="02 02">설정A (02 02)</button>
     </div>
     <div class="custom-hex-row">
      <input id="custom-hex" type="text" value="${esc(prevHex)}" placeholder="HEX 예: 02 01 01">
      <button type="button" data-custom="send">전송</button>
     </div>
     <pre class="custom-logs">${esc(logs.length?logs.join('\n'):'수신된 BLE 값이 아직 없습니다.\n안경 버튼을 누르거나 연결하면 실제 패킷이 여기에 표시됩니다.')}</pre>
    </article>
   </div>`;
  const bodyEl=el.querySelector('.custom-body');
  if(bodyEl&&prevScroll)bodyEl.scrollTop=prevScroll;
 }

 function open(){
  ensureRoot().hidden=false;
  paint();
  clearInterval(pollTimer);
  pollTimer=setInterval(()=>{if(root&&!root.hidden)paint()},1500);
 }
 function close(){
  clearInterval(pollTimer);pollTimer=0;
  if(root)root.hidden=true;
 }

 window.GlassesCustom={open,close,paint};
})();
