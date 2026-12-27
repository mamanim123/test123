// 범용 AI 안경 커스터마이징 화면 (쉬운 한국어 UI + 실측 하드웨어 제어 + 접이식 BLE 스누퍼)
(function(){
 const LOCAL_KEY='mama.glasses.custom.v1';
 let root=null, pollTimer=0, statusMsg='', devOpen=false;
 let bcCmd='46', bcPay='01 00', rawHex='02 01 01';
 const ACTION_KO={
  explain:'사진 찍고 AI 설명',
  translate:'사진 한국어 번역',
  saveOnly:'원본 사진만 저장',
  stream:'실시간 스트리밍 켜기/끄기',
  interpreter:'동시통역 열기',
  stop:'음성 중지',
  none:'사용 안 함'
 };

 function bridge(){return typeof MyAI!=='undefined'&&MyAI?MyAI:null}

 function loadState(){
  const b=bridge();
  if(b?.glassesCustomState){
   try{return JSON.parse(b.glassesCustomState())}catch{}
  }
  let cfg={singlePress:'explain',longPress:'stream',shutterSound:true,ledMode:'auto',autoSave:true};
  try{Object.assign(cfg,JSON.parse(localStorage.getItem(LOCAL_KEY)||'{}'))}catch{}
  return {config:cfg,hw:{},logs:[],ready:false,name:'미연결',address:'',autoPhoto:''};
 }

 function saveConfig(patch){
  const cur=loadState().config||{};
  const next={...cur,...patch};
  const b=bridge();
  if(b?.saveGlassesCustom){
   try{
    const saved=JSON.parse(b.saveGlassesCustom(JSON.stringify(next)));
    const parts=[];
    if('singlePress' in patch)parts.push('1번 누르기 → '+(ACTION_KO[saved.singlePress]||saved.singlePress));
    if('longPress' in patch)parts.push('2번 누르기 → '+(ACTION_KO[saved.longPress]||saved.longPress));
    if('shutterSound' in patch)parts.push('AI 설명 음성 '+(saved.shutterSound?'켜짐':'꺼짐'));
    if('autoSave' in patch)parts.push('원본 자동 저장 '+(saved.autoSave?'켜짐':'꺼짐'));
    statusMsg='저장됨 · '+(parts.join(', ')||'적용 완료');
    paint();
    return;
   }catch{}
  }
  try{localStorage.setItem(LOCAL_KEY,JSON.stringify(next))}catch{}
  statusMsg='PC 로컬 설정 저장 완료';
  paint();
 }

 function sendRaw(hex){
  const val=(hex||'').trim();
  if(!val){statusMsg='HEX 명령을 입력하세요 (예: 02 01 01)';paint();return}
  const b=bridge();
  if(b?.sendGlassesCmd){
   statusMsg=b.sendGlassesCmd(val);
   paint();
   return;
  }
  statusMsg='Android 앱에서만 BLE 명령을 전송할 수 있습니다';
  paint();
 }

 function sendBc(){
  const cVal=parseInt((bcCmd||'').replace(/[^0-9a-fA-F]/g,''),16);
  if(Number.isNaN(cVal)||cVal<0||cVal>255){statusMsg='명령 코드(cmd)는 00~FF로 입력하세요';paint();return}
  const b=bridge();
  if(b?.sendBcFrame){
   statusMsg=b.sendBcFrame(cVal,bcPay||'');
   setTimeout(paint,250);
   return;
  }
  statusMsg='Android 앱에서만 bc 프레임을 전송할 수 있습니다';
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
  root.addEventListener('input',onInput);
  root.addEventListener('toggle',e=>{
   if(e.target?.id==='custom-dev-panel')devOpen=!!e.target.open;
  },true);
  return root;
 }

 function onInput(e){
  const el=e.target;
  if(el.id==='vol-music-range'){
   const lbl=root.querySelector('#vol-music-label');
   if(lbl)lbl.textContent='안경 음악 볼륨 ('+el.value+'/16)';
  }else if(el.id==='custom-bc-cmd'){bcCmd=el.value}
  else if(el.id==='custom-bc-pay'){bcPay=el.value}
  else if(el.id==='custom-hex'){rawHex=el.value}
 }

 function onClick(e){
  const btn=e.target.closest('[data-custom]');
  if(!btn)return;
  const act=btn.dataset.custom;
  if(act==='close'){close();return}
  if(act==='refresh'){
   bridge()?.glassesVolumeRead?.();
   bridge()?.glassesWearRead?.();
   statusMsg='안경 현재 설정을 다시 불러오는 중…';
   setTimeout(paint,450);return;
  }
  if(act==='clearLogs'){bridge()?.clearGlassesBleLog?.();statusMsg='BLE 로그를 비웠습니다';paint();return}
  if(act==='sendRaw'){sendRaw(rawHex);return}
  if(act==='sendBc'){sendBc();return}
  if(act==='preset'){
   rawHex=btn.dataset.hex||'';
   const inp=root.querySelector('#custom-hex');
   if(inp)inp.value=rawHex;
   sendRaw(rawHex);
   return;
  }
  if(act==='toggleAutoPhoto'){
   bridge()?.toggleAutoPhoto?.();
   setTimeout(paint,300);
   return;
  }
  if(act==='toggleStream'){
   const stNow=!!loadState().streaming;
   bridge()?.glassesStream?.(!stNow);
   statusMsg=stNow?'안경 스트리밍 중지 요청됨':'안경 스트리밍 시작 요청됨…';
   setTimeout(paint,450);
   return;
  }
  if(act==='volApply'){
   const m=parseInt(root.querySelector('#vol-music-range')?.value||'10',10);
   const v=loadState().hw?.volume||{call:15,sys:10};
   const ok=bridge()?.glassesVolumeSet?.(m,v.call??15,v.sys??10);
   statusMsg=ok?`안경 음악 볼륨 ${m}/16 적용 중…`:'안경이 아직 연결되지 않았습니다';
   setTimeout(paint,550);return;
  }
  if(act==='volRead'){
   const ok=bridge()?.glassesVolumeRead?.();
   statusMsg=ok?'안경 볼륨 읽는 중…':'안경이 아직 연결되지 않았습니다';
   setTimeout(paint,450);return;
  }
  if(act==='wearRead'){
   const ok=bridge()?.glassesWearRead?.();
   statusMsg=ok?'착용 감지 상태 확인 중…':'안경이 아직 연결되지 않았습니다';
   setTimeout(paint,450);return;
  }
 }

 function onChange(e){
  const el=e.target;
  if(el.id==='hw-wear-toggle'){
   const next=!!el.checked;
   const ok=bridge()?.glassesWearSet?.(next);
   statusMsg=ok?`착용 감지 ${next?'켜기':'끄기'} 요청 전송됨`:'안경이 아직 연결되지 않았습니다';
   setTimeout(paint,500);
   return;
  }
  const key=el.dataset.cfg;
  if(!key)return;
  const val=el.type==='checkbox'?el.checked:el.value;
  saveConfig({[key]:val});
 }

 function paint(){
  const el=ensureRoot();
  if(el.hidden)return;
  const focusedId=document.activeElement?.id||'';
  if(focusedId==='custom-hex'||focusedId==='custom-bc-cmd'||focusedId==='custom-bc-pay'||focusedId==='vol-music-range'){
   const logEl=root.querySelector('.custom-logs');
   if(logEl){
    const logs=loadState().logs||[];
    logEl.textContent=logs.length?logs.join('\n'):'수신된 BLE 패킷이 아직 없습니다.';
   }
   return;
  }
  const prevScroll=root.querySelector('.custom-body')?.scrollTop||0;
  const st=loadState();
  const c=st.config||{};
  const hw=st.hw||{};
  const vol=hw.volume;
  const mVal=vol?vol.music:10;
  const mMax=vol?vol.musicMax:16;
  const wearOn=typeof hw.wear==='boolean'?hw.wear:true;
  const wearLabel=typeof hw.wear==='boolean'?(hw.wear?'켜짐':'꺼짐'):'확인 전';
  const logs=Array.isArray(st.logs)?st.logs:[];
  const autoOn=String(st.autoPhoto||'').startsWith('on');

  el.innerHTML=`
   <div class="custom-top">
    <button type="button" class="interp-icon-btn" data-custom="close" aria-label="닫기">←</button>
    <strong>안경 커스텀</strong>
    <button type="button" class="interp-icon-btn" data-custom="refresh" title="안경 상태 다시 읽기">↻</button>
   </div>
   <div class="custom-body">
    <article class="custom-card">
     <div class="line"><b>${esc(st.name||'안경')}</b><span class="custom-pill ${st.ready?'on':''}">${st.ready?'연결됨':'대기 중'}</span></div>
     <div class="line" style="margin-top:8px">
      <small>${st.streaming?'실시간 스트리밍 수신 중':'음성(“비서야/마마야 스트리밍 켜줘/꺼줘”)으로도 제어 가능'}</small>
      <button type="button" class="interp-mini" data-custom="toggleStream">${st.streaming?'스트리밍 중지':'스트리밍 시작'}</button>
     </div>
     ${statusMsg?`<div class="custom-msg">${esc(statusMsg)}</div>`:''}
    </article>

    <article class="custom-card">
     <h2>1. 안경 물리 버튼 동작</h2>
     <label class="custom-row"><span>1번 누르기 (사진 촬영)</span>
      <select data-cfg="singlePress">
       <option value="explain" ${c.singlePress==='explain'?'selected':''}>사진 찍고 AI 설명</option>
       <option value="translate" ${c.singlePress==='translate'?'selected':''}>사진 한국어 번역</option>
       <option value="saveOnly" ${c.singlePress==='saveOnly'?'selected':''}>원본 사진만 저장</option>
      </select>
     </label>
     <label class="custom-row"><span>2번 누르기 (녹화 종료 후)</span>
      <select data-cfg="longPress">
       <option value="none" ${(c.longPress||'none')==='none'?'selected':''}>사용 안 함 (권장)</option>
       <option value="stream" ${c.longPress==='stream'?'selected':''}>실시간 스트리밍 켜기/끄기</option>
       <option value="interpreter" ${c.longPress==='interpreter'?'selected':''}>동시통역 열기</option>
       <option value="stop" ${c.longPress==='stop'?'selected':''}>음성 중지</option>
      </select>
     </label>
     <div class="line" style="margin-top:8px">
      <small>1번 누르기 자동 분석: <b>${autoOn?'켜짐':'꺼짐'}</b></small>
      <button type="button" class="interp-mini" data-custom="toggleAutoPhoto">${autoOn?'끄기':'켜기'}</button>
     </div>
    </article>

    <article class="custom-card">
     <h2>2. 안경 본체 설정 (실측 지원)</h2>
     <label class="custom-row"><span>착용 감지 (${wearLabel})</span>
      <input id="hw-wear-toggle" type="checkbox" ${wearOn?'checked':''}>
     </label>
     <small style="display:block;margin:-2px 0 8px">안경을 벗으면 기능이 자동으로 중단됩니다.</small>

     <div class="custom-row" style="flex-direction:column;align-items:stretch;gap:6px">
      <div class="line"><span id="vol-music-label">안경 음악 볼륨 (${mVal}/${mMax})</span><button type="button" class="interp-mini" data-custom="volRead">다시 읽기</button></div>
      <div style="display:flex;gap:8px;align-items:center">
       <input id="vol-music-range" type="range" min="0" max="${mMax}" value="${mVal}" style="flex:1">
       <button type="button" class="interp-mini" data-custom="volApply">적용</button>
      </div>
     </div>
    </article>

    <article class="custom-card">
     <h2>3. 앱 안내 · 저장 설정</h2>
     <label class="custom-row"><span>AI 설명 소리로 읽어주기 (폰/이어폰)</span>
      <input type="checkbox" data-cfg="shutterSound" ${c.shutterSound!==false?'checked':''}>
     </label>
     <label class="custom-row"><span>원본 사진 갤러리 자동 저장</span>
      <input type="checkbox" data-cfg="autoSave" ${c.autoSave!==false?'checked':''}>
     </label>
     <small style="display:block;margin-top:6px">※ 안경 본체의 “찰칵” 셔터음과 LED 표시등은 순정 펌웨어 고정이라 앱에서 끌 수 없습니다.</small>
    </article>

    <details id="custom-dev-panel" class="custom-card" ${devOpen?'open':''}>
     <summary style="cursor:pointer;font-weight:700;font-size:14px">개발자용 BLE 스누퍼 / 역공학 (펼치기)</summary>
     <div style="margin-top:10px">
      <div class="line"><small>자동 CRC-16/MODBUS 프레임 전송</small><button type="button" class="interp-mini" data-custom="clearLogs">로그 지우기</button></div>
      <div class="custom-hex-row" style="margin-top:6px">
       <input id="custom-bc-cmd" type="text" value="${esc(bcCmd)}" placeholder="cmd (예: 46)" style="max-width:74px">
       <input id="custom-bc-pay" type="text" value="${esc(bcPay)}" placeholder="payload (예: 01 00)">
       <button type="button" data-custom="sendBc">전송</button>
      </div>
      <div class="custom-presets" style="margin-top:8px">
       <button type="button" class="interp-mini" data-custom="preset" data-hex="02 01 01">촬영 (02 01 01)</button>
       <button type="button" class="interp-mini" data-custom="preset" data-hex="02 01 04">전송모드</button>
       <button type="button" class="interp-mini" data-custom="wearRead">착용조회</button>
      </div>
      <div class="custom-hex-row">
       <input id="custom-hex" type="text" value="${esc(rawHex)}" placeholder="원시 HEX (예: 02 01 01)">
       <button type="button" data-custom="sendRaw">전송</button>
      </div>
      <pre class="custom-logs">${esc(logs.length?logs.join('\n'):'수신된 BLE 패킷이 아직 없습니다.')}</pre>
     </div>
    </details>
   </div>`;
  const bodyEl=el.querySelector('.custom-body');
  if(bodyEl&&prevScroll)bodyEl.scrollTop=prevScroll;
 }

 function open(){
  ensureRoot().hidden=false;
  const b=bridge();
  if(b?.glassesVolumeRead)b.glassesVolumeRead();
  if(b?.glassesWearRead)b.glassesWearRead();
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