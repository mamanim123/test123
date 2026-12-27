const $=s=>document.querySelector(s);
const paths=['M3 10 12 3l9 7v11h-6v-7H9v7H3Z','M2 14l2-9h3m15 9-2-9h-3M2 13h8v3a4 4 0 1 1-8 0Zm12 0h8v3a4 4 0 1 1-8 0Zm-4 1q2-2 4 0','M3 5v5h5M3 10a9 9 0 1 1 1 7m8-10v6l4 2','M3 6h18M3 12h18M3 18h18M8 4v4m8 2v4m-6 2v4','M9 5a3 3 0 0 1 6 0v6a3 3 0 0 1-6 0ZM5 11a7 7 0 0 0 14 0m-7 7v4m-3 0h6','M2 7h5l2-3h6l2 3h5v13H2ZM8 13a4 4 0 1 0 8 0 4 4 0 1 0-8 0','M2 4h15v11H8l-5 4V4m16 5h3v13l-5-4h-6M7 8h6m-6 3h3','M2 5h20v14H2Zm8 4v6l5-3Z','M5 3h14v18H5ZM9 8h6m-6 4h6m-6 4h4','M3 10h4l5-5v14l-5-5H3Zm13-2q4 4 0 8m3-11q7 7 0 14','M6 5h12v16l-6-4-6 4Z','M5 5h14v14H5Z'];
const icon=i=>`<svg aria-hidden="true" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="${paths[i]}"/></svg>`;
const modes=['그냥 물어보기','사진 설명','대화 통역','영상 번역','회의 기록'];
const answers=['안경 배터리는 36% 남았어요. 충전 케이블을 챙겨 주세요.','창가 쪽 탁자 위에 노트북과 커피 한 잔이 있어요.','“역은 어디에 있나요?”는 일본어로 “駅はどこですか？”예요.','00:12  “다음 정류장은 중앙역입니다.”','회의 요약 · 금요일까지 안경 연결 테스트를 마치고 결과를 공유하기로 했어요.'];
const tabOrder=[0,2,1,4,3];
const tabs=['홈','기기','대화','설정','기록'];
let page=location.hash==='#ai'?3:0,device=0,current=0,logs=[];let scanList=[],scanState='idle',scanMsg='';
const picker=document.createElement('select');picker.ariaLabel='AI 선택';
Glasses.providers.forEach(name=>picker.add(new Option(name)));
let alias='마마';try{const n=localStorage.getItem('glasses.name'),ai=localStorage.getItem('glasses.ai');if(Glasses.valid(n))alias=n;if(Glasses.providers.includes(ai))picker.value=ai}catch{}
function voiceControls(){
 return `<small id="home-state" role="status" style="grid-column:1/-1;margin:0"></small>
 <small id="wake-mic" style="grid-column:1/-1"></small>
 <div id="wake-signal">
 <meter id="wake-meter" hidden min="0" max="70" value="0" aria-label="호출 마이크 신호">
 </meter>
 <small id="wake-level">
 </small>
 </div>
 <div class="more-body" style="grid-column:1/-1">
 <label>🎤 호출 마이크<select id="wake-input">
 <option value="">브라우저 기본 마이크</option>
 </select>
 </label>
 <button type="button" id="wake-list">🔄 마이크 목록 다시 읽기</button>
 <label>🧠 음성 인식 방식<select id="engine" aria-label="음성 인식 방식">
 <option value="local">로컬 한국어 · 시간과 날짜</option>
 <option value="gemini">Gemini · 음성 직접 질문</option>
 <option value="gpt">GPT Realtime · 바로 대화</option>
 <option value="browser">브라우저 · AI 자유 질문</option>
 </select></label>
 <small id="ai-route"></small>
 <label id="auto-row" hidden>
 <input id="auto-wake" type="checkbox">“${escapeText(alias)}야” 자동 대기</label>
 <label id="live-row">
 <input id="live-talk" type="checkbox">자연스러운 대화 · Live</label>
 <button id="voice-once" type="button" hidden>한 번 질문 · 호출어 없이</button>
 </div>`;
}
function aiChip(id,name,status,kind,current){
 return `<button type="button" data-ai="${id}" data-kind="${kind}" aria-pressed="${current}"><strong>${escapeText(name)}</strong><small>${escapeText(status)}</small></button>`;
}
function settingsPage(){
 const camLbl=window.Cam?.current?.()?.label||'기본 카메라';
 return `<section id="settings" class="dev-hub">
 <div id="set-home" class="set-grid">
  <button type="button" class="set-card-btn" data-sheet="voice">
   <span class="set-card-ic">🎙️</span>
   <div><div class="set-card-name">음성 · 카메라</div><span class="set-card-val amber">${escapeText(camLbl)}</span></div>
  </button>
  <button type="button" class="set-card-btn" data-sheet="ai">
   <span class="set-card-ic">🤖</span>
   <div><div class="set-card-name">AI 모델 · 시험</div><span class="set-card-val on" id="set-badge-ai">연결 확인</span></div>
  </button>
  <button type="button" class="set-card-btn" data-sheet="alias">
   <span class="set-card-ic">🗣️</span>
   <div><div class="set-card-name">호출 이름</div><span class="set-card-val">${escapeText(alias)}야</span></div>
  </button>
  ${Phone?`<button type="button" class="set-card-btn" data-sheet="update">
   <span class="set-card-ic">⬆️</span>
   <div><div class="set-card-name">업데이트 · 권한</div><span class="set-card-val">앱 관리</span></div>
  </button>
  <button type="button" class="set-card-btn" data-sheet="diag">
   <span class="set-card-ic">🛠️</span>
   <div><div class="set-card-name">시스템 진단</div><span class="set-card-val">로그 120건</span></div>
  </button>`:''}
 </div>
 <div class="set-sheet" data-sheet-panel="voice" hidden>
  <div class="set-sheet-head"><button type="button" class="set-sheet-back" data-sheet-close="1">‹ 뒤로</button><span class="set-sheet-title">🎙️ 음성 · 카메라</span><span style="width:48px"></span></div>
  <div class="dev-card"><section id="wake-controls">${voiceControls()}</section></div>
 </div>
 <div class="set-sheet" data-sheet-panel="ai" hidden>
  <div class="set-sheet-head"><button type="button" class="set-sheet-back" data-sheet-close="1">‹ 뒤로</button><span class="set-sheet-title">🤖 AI 모델 · 시험</span><span style="width:48px"></span></div>
  <div class="dev-card">
   <article id="auth"></article>
   <div id="ai-overview" aria-label="AI 연결 상태"></div>
  </div>
 </div>
 <div class="set-sheet" data-sheet-panel="alias" hidden>
  <div class="set-sheet-head"><button type="button" class="set-sheet-back" data-sheet-close="1">‹ 뒤로</button><span class="set-sheet-title">🗣️ 호출 이름</span><span style="width:48px"></span></div>
  <div class="dev-card">
   <label class="dev-field">Live 호출 이름
    <form id="name-form" class="line name-line"><input id="alias" required maxlength="${Phone?12:20}" aria-label="Live 호출 이름" value="${escapeText(alias)}"><button class="tr-btn primary">저장</button></form>
   </label>
   ${Phone?`<label class="dev-field">로컬 대기 호출 이름
    <form id="local-name-form" class="line name-line"><input id="local-alias" required maxlength="12" aria-label="로컬 대기 호출 이름" value=""><button class="tr-btn">저장</button></form>
   </label>`:''}
  </div>
 </div>
 ${Phone?`<div class="set-sheet" data-sheet-panel="update" hidden>
  <div class="set-sheet-head"><button type="button" class="set-sheet-back" data-sheet-close="1">‹ 뒤로</button><span class="set-sheet-title">⬆️ 업데이트 · 권한</span><span style="width:48px"></span></div>
  <div class="dev-card">
   <div class="dev-btn-grid">
    <button class="tr-btn primary" data-native="update">PC 업데이트</button>
    <button class="tr-btn" data-native="downloads">다운로드 APK</button>
   </div>
   <button class="tr-btn" data-native="permissions">앱 권한 설정</button>
   <small role="status" id="update-state" class="dev-card-sub"></small>
  </div>
 </div>`:''}
 </section>`;
}
document.addEventListener('click',e=>{
 const openBtn=e.target.closest?.('[data-sheet]');
 if(openBtn){
  const target=openBtn.dataset.sheet;
  const home=$('#set-home');if(home)home.hidden=true;
  document.querySelectorAll('.set-sheet').forEach(p=>p.hidden=p.dataset.sheetPanel!==target);
  return;
 }
 if(e.target.closest?.('[data-sheet-close]')){
  document.querySelectorAll('.set-sheet').forEach(p=>p.hidden=true);
  const home=$('#set-home');if(home)home.hidden=false;
 }
});
function keyFields(){
 return `<label>모델 ID<input id="model" aria-label="모델 ID" autocomplete="off"></label>
 <label>API 키<input id="secret" type="password" aria-label="API 키" placeholder="이 제공사의 API 키" autocomplete="off"></label>
 <p class="line"><button id="ai-connect">연결 시험</button><button id="ai-off">키 삭제·해제</button></p>
 <p id="test-result" role="status"></p>`;
}
function earbuds(){return `<details id="earbuds">
 <summary>이어폰 테스트 · 마이크와 소리</summary>
 <p>안경과 AI 연결 없이 시험할 수 있어요. 먼저 Windows에서 이어폰을 연결하세요.</p>
 <button id="audio-list">마이크 허용 후 장치 확인</button>
 <label>마이크<select id="audio-in"><option value="">입력 선택</option></select></label>
 <label>이어폰<select id="audio-out"><option value="">출력 선택</option></select></label>
 <div class="grid"><button id="mic-test">5초 입력 확인</button><button id="tone-test">시험음 듣기</button></div>
 <meter value="0" max="1" id="level" aria-label="마이크 입력 크기"></meter>
 <small role="status" id="audio-result">소리를 저장하거나 전송하지 않습니다.</small>
 <button id="audio-stop">테스트 중지</button>
 <p>선택한 마이크는 음성 호출에도 사용합니다. 시험음 출력 선택은 시험에만 적용되며 답변은 기본 출력으로 재생됩니다.</p>
</details>`}
function home(){
 const cam=!!window.Cam?.enabled();
 const deviceCard=`<button class="wide status" data-page="1"><span>${icon(1)}　안경과 이어폰<br><small id="home-batt"></small></span><em>기기 관리</em></button>`;
 return `<div class="home-quick">${Phone?'':deviceCard}
<button class="hero wide" data-page="2" data-voice="1">${icon(4)}<span>말로 대화하기<small>“${escapeText(alias)}야” 하고 부르거나 눌러서 시작</small></span></button>
<small id="home-state" role="status"></small>
<div class="grid">
<button style="--c:#79e0c1" data-page="2" data-type="1">${icon(6)}글로 물어보기<small>대화 화면에서 입력</small></button>
<button style="--c:#afaaff" ${Phone?'data-native="photo"':''} data-page="${cam?2:3}">${icon(5)}사진 보고 답하기<small>${Phone?'촬영 또는 사진 선택':cam?'켜짐 · Live 대화에서 “이게 뭐야?”':'꺼짐 · 설정에서 카메라 사용 켜기'}</small></button>
<button type="button" style="--c:#65e2dc;grid-column:1/-1" data-group="3">${icon(6)}번역<small>찍어서 번역 · 말해서 번역 · 동시통역</small></button>
<button style="--c:#ff9c8a" data-cam="rec" data-cam-rec="1">${icon(7)}영상 녹화<small class="rec-label">● 녹화 시작</small></button>
<button style="--c:#9ad0ff" data-cam-live="1">${icon(2)}실시간 스트리밍<small class="live-label">● 스트리밍 시작</small></button>
</div>
<label id="home-cam-row"><span>카메라</span><select id="home-cam"><option value="">카메라 찾는 중…</option></select><button type="button" id="home-cam-flip" data-cam-flip="1" title="전면과 후면 카메라를 바꿉니다">전면↔후면</button></label>
<div id="home-live"></div>
<small id="home-rec-note" role="status" style="grid-column:1/-1"></small>
<div id="home-glasses" hidden style="grid-column:1/-1">
 <small id="home-gl-state" role="status"></small>
 <button type="button" id="home-gl-scan" class="gl-btn">🔍 안경 검색</button>
 <button type="button" id="home-gl-app" class="gl-btn">📱 기본 앱 열기</button>
 <button type="button" id="home-gl-test" class="gl-btn">📸 시험 촬영</button>
 <button type="button" id="home-gl-link" class="gl-main">연결</button>
 <button hidden type="button" id="gl-auto-photo" class="gl-btn" aria-pressed="false">안경 버튼 사진 자동 설명 켜기</button>
 <small hidden id="gl-auto-status" role="status"></small>
 <div id="home-gl-devices"></div>
</div>
<button class="wide" data-page="3" style="background:#202b36">${icon(2)}　안경 연결 · 파일 받기<small>안경 검색 · Wi-Fi · 저장</small></button>${Phone?'<button class="wide home-memory" data-group="0">'+icon(10)+' 내 기억 <small>저장한 메모 찾아보기</small></button>':''}
</div>${Phone?deviceCard+'<details class="home-more"><summary>더 많은 기능</summary>'+Toolbox.home(true)+'</details>':Toolbox.home()}`}
let bleAddress='',linkMessage='',checking=false,linking=false;
const escapeText=value=>String(value??'').replace(/[&<>"']/g,ch=>'&#'+ch.charCodeAt(0)+';');
let audioRows=[],audioBusy=false,audioNotice='',audioError='',pollId=0;
function audioPanel(){
 const connected=audioRows.filter(d=>d.connected);
 const rows=audioRows.map(d=>`<div class="audio-device" style="border-left:4px solid ${d.connected?'#4ade80':'#555970'};padding-left:10px">
 <span><b>${escapeText(d.name)}</b><small>${stateTag(d.connected?2:1)}<br>${escapeText(d.address)}</small></span>
 <button ${audioBusy?'disabled':''} ${d.connected?`data-drop="${escapeText(d.address)}"`:'data-audio="bluetooth"'}>${d.connected?'연결 끊기':'Windows에서 연결'}</button></div>`).join('');
 return `<h2>블루투스 오디오</h2>
 ${audioError?`<small>${escapeText(audioError)}</small>`:rows||'<small>등록된 일반 블루투스 오디오 기기가 없습니다.</small>'}
 <div class="grid"><button data-audio="pair" ${audioBusy?'disabled':''}>새 이어폰 추가</button><button data-audio="bluetooth" ${audioBusy?'disabled':''}>Windows 연결 관리</button></div>
 <small role="status">${escapeText(audioNotice||(connected.length?'연결을 끊어도 기기 등록은 유지됩니다.':'새 이어폰은 페어링 모드에서 추가하세요.'))}</small>`;
}
function paintAudio(){
 const panel=$('#audio-panel');
 if(panel)panel.innerHTML=audioPanel();if(page===1&&$('#scan-panel'))refreshDevices();
}
async function pollAudio(){
 if(page!==1||audioBusy||!window.Scan?.audio||location.protocol==='file:')return;
 const id=++pollId;
 const r=await Scan.audio();
 if(id!==pollId||audioBusy||page!==1)return;
 const rows=r.ok?r.devices:[],err=r.ok?'':'연결 상태를 확인하지 못했습니다. 브리지와 Windows 블루투스를 확인하세요.';
 if(!err&&audioRows.some(d=>d.connected&&!rows.some(x=>x.connected&&x.address===d.address))){
  window.stopForAudioChange?.();
 }
 const changed=JSON.stringify(rows)!==JSON.stringify(audioRows)||audioError!==err;
 audioRows=rows;audioError=err;
 if(changed){audioNotice='';if(!Phone){loadMedia(false);setTimeout(()=>loadMedia(false),4000)}}
 if(changed||!$('#audio-panel')?.dataset.ready){
  paintAudio();
  if($('#audio-panel'))$('#audio-panel').dataset.ready='true';
 }
}
async function manageAudio(action,address){
 if(audioBusy)return;
 if(!window.Scan?.audio||location.protocol==='file:'){audioNotice='start-glasses.cmd로 다시 열어 주세요.';paintAudio();return}
 audioBusy=true;pollId++;
 window.stopForAudioChange?.();
 audioNotice=address?'연결 끊는 중…':'Windows 설정 여는 중…';paintAudio();
 const r=address?await Scan.dropAudio(address):await Scan[action]();
 audioBusy=false;
 await pollAudio();
 audioNotice=r.ok?(address?'연결을 끊었습니다. 다른 이어폰을 연결한 뒤 호출 마이크를 선택하세요.':
  action==='pair'?'추가 창에서 새 이어폰을 선택하세요.':'Windows에서 원하는 이어폰의 연결 또는 연결 끊기를 선택하세요.'):
  (r.error||'요청 실패')+' · Windows 연결 관리에서 확인하세요.';
 paintAudio();
}
if(!Phone)setInterval(pollAudio,3500);
window.addEventListener('focus',pollAudio);
let bleInfo=null;
// 연결 직후 브리지가 자동으로 읽은 정보를 보여 준다. 제품명으로 판정하지 않는다.
function linkSummary(){
 if(!bleAddress||!bleInfo?.services)return '';
 const i=bleInfo.info||{};
 const rows=[
  bleInfo.protocol?'통신 방식 · '+bleInfo.protocol.label:'통신 방식 · 표에 없음(표준 정보만)',...Object.entries(bleInfo.vendor||{}).map(([k,v])=>(VENDOR_LABEL[k]||k)+' '+v),typeof i.battery==='number'?'배터리 '+i.battery+'%':'표준 배터리 서비스 없음',
  [i.manufacturer,i.model].filter(Boolean).join(' ')||'기기 정보 서비스 없음',
  i.firmware?'펌웨어 '+i.firmware:'',
  i.hardware?'하드웨어 '+i.hardware:'',i.software?'소프트웨어 '+i.software:'',i.serial?'일련번호 '+i.serial:'',
  i.pnp?'제조사 번호 '+i.pnp.vendor+' · 제품 번호 '+i.pnp.product:'',
  '서비스 '+bleInfo.services.length+'개 · 제조사 전용 '+bleInfo.services.filter(s=>!/^0000[0-9a-f]{4}-0000-1000-8000-00805f9b34fb$/.test(s.uuid)).length+'개',
  bleInfo.camera?'카메라 방식 · '+bleInfo.camera:'카메라 방식 미확인 · 음성은 그대로 사용 가능', bleInfo.saved?'기기 정보 파일 저장됨 · devices/seen':'기기 정보 파일 저장 안 됨 · 브리지를 다시 시작하세요'
 ].filter(Boolean);
 return '<p><small>'+rows.map(escapeText).join('<br>')+'</small></p>';
}
const stateTag=n=>`<span style="color:${['#9aa0b5','#7aa2ff','#4ade80'][n]};font-weight:700">${['○ 새 기기','○ 등록됨 · 연결 안 됨','● 연결됨'][n]}</span>`;
const bleName=()=>{const k=(window.Scan?.known?.()||[]).find(d=>d.address===bleAddress),i=bleInfo?.info||{};return i.name||(k?.name&&!k.name.startsWith('(이름 없음)')?k.name:'')||i.model||k?.name||bleAddress};
// 역할과 스펙. 제품명으로 고르지 않고 브라우저와 기기가 알려 주는 값만 쓴다.
const ROLE_KEY='glasses.roles.v1',VENDOR_LABEL={firmware:'블루투스 칩 펌웨어',hardware:'블루투스 칩 하드웨어',wifiFirmware:'카메라·Wi-Fi 칩 펌웨어',wifiHardware:'카메라·Wi-Fi 칩 하드웨어'};
let roles={},mediaList=[],specOpen='';
try{const r=JSON.parse(localStorage.getItem(ROLE_KEY));if(r&&typeof r==='object')roles=r}catch{}
window.Roles={speaker:()=>roles.speaker?.id||'',backupCam:()=>roles.cam2?.id||''};
async function loadMedia(ask){
 const md=navigator.mediaDevices;if(!md?.enumerateDevices)return;
 try{
  if(ask){const s=Phone?await md.getUserMedia({video:true}):await md.getUserMedia({audio:true,video:true}).catch(()=>md.getUserMedia({audio:true}));s.getTracks().forEach(t=>t.stop())}
  mediaList=(await md.enumerateDevices()).filter(d=>d.deviceId&&d.label&&!['default','communications'].includes(d.deviceId));
 }catch{}
 refreshDevices();
}
function rolePanel(){
 let mic={};try{mic=JSON.parse(localStorage.getItem('glasses.mic.v1'))||{}}catch{}
 const cam=window.Cam?.current?.()||{};
 const audio=Phone?.audioRoles();
 const pick=(key,kind,cur,first)=>{
  if(audio&&kind.startsWith('audio')){
   const opts=key==='mic'?(audio.micChoices||audio.choices):(audio.speakerChoices||audio.choices);
   return `<select id="role-${key}" data-role="${key}" ${audio.testing||audio.pairedAudio?'disabled':''}>${opts||'<option disabled>연결 장치 없음</option>'}</select>`;
  }
  let list=mediaList.filter(d=>d.kind===kind);const id=cur?.id||'';
  // 카메라는 홈 화면과 같은 목록을 쓴다(Cam.cameras) — 안경 카메라가 빠져 '연결 안 됨'으로 보이던 문제
  if(kind==='videoinput'&&window.Cam&&typeof window.MyAI?.glassesStream==='function')list=[{deviceId:'native:glasses',label:'안경 카메라'},...list];
  const opts=list.map(d=>`<option value="${escapeText(d.deviceId)}" ${d.deviceId===id?'selected':''}>${escapeText(d.label)}</option>`);
  if(id&&!list.some(d=>d.deviceId===id))opts.push(`<option value="${escapeText(id)}" selected>${escapeText(cur.label||'선택한 장치')} · 지금 연결 안 됨</option>`);
  return `<select id="role-${key}" data-role="${key}"><option value="">${first}</option>${opts.join('')}</select>`;
 };
 const row=(title,body)=>`<label class="dev-field">${title}${body}</label>`;
 return `<article class="dev-card">
  <div class="dev-card-head"><span class="dev-card-title">🎛️ 장치 역할</span>${Phone?'<button class="dev-item-btn" data-native="bluetooth">＋ 새 기기</button>':''}</div>
  ${audio&&audio.pairedAudio!==undefined?`<label class="dev-toggle"><input id="paired-audio" type="checkbox" ${audio.pairedAudio?'checked':''} ${audio.testing?'disabled':''}><span>마이크·스피커 자동 전환</span></label>
  <p class="dev-card-sub">${audio.pairedAudio?'무선이어폰 → 안경 → 휴대폰 순으로 자동 전환합니다.':'마이크와 스피커를 직접 선택합니다.'} (음성 종료 후 변경)</p>`:''}
  ${row('📷 카메라',pick('cam','videoinput',cam,'기본 카메라'))}
  <details class="dev-fold">
   <summary><span>🎛️ 마이크 · 스피커 · 테스트 세부 설정</span></summary>
   <div class="dev-fold-body">
    ${row('🎤 마이크',pick('mic','audioinput',mic,'브라우저 기본 마이크'))}
    ${row('🔊 스피커 · Live 대화',pick('speaker','audiooutput',roles.speaker,'Windows 기본 출력'))}
    ${Phone?`<small id="audio-actual" role="status" class="dev-card-sub"></small><div class="dev-btn-grid"><button class="tr-btn" data-native="micCheck">마이크 테스트</button><button class="tr-btn" data-native="speakerCheck">스피커 테스트</button></div>`:''}
    ${row('🔁 예비 카메라',pick('cam2','videoinput',roles.cam2,'기본 카메라(휴대폰)'))}
    <button class="tr-btn" data-roles="1">장치 목록 다시 읽기</button>
   </div>
  </details>
 </article>`;
}
document.addEventListener('change',e=>{
 const s=e.target.closest?.('select[data-role]');if(!s)return;
 const key=s.dataset.role,id=s.value,label=id?s.selectedOptions[0]?.textContent||'':'';
 if(Phone&&key==='mic')return Phone.setAudio(undefined,undefined,+id);
 if(Phone&&key==='speaker')return Phone.setAudio(+id);
 if(key==='mic')window.selectWakeInput?.(id);
 else if(key==='cam')window.Cam?.pick?.(id,label);
 else{roles[key]=id?{id,label}:null;try{localStorage.setItem(ROLE_KEY,JSON.stringify(roles))}catch{}}
 linkMessage='역할을 저장했습니다 · '+(label||'기본 장치')+(key==='mic'?' · 음성 시작을 다시 누르세요.':'');refreshDevices();
});
function specTable(d){
 const i=d.info||{},rows=[
  ['통신 방식',d.protocol?.label||'표에 없는 방식 · 표준 정보만'],
  ['제조사',i.manufacturer],['모델',i.model],['펌웨어',i.firmware],['하드웨어',i.hardware],['소프트웨어',i.software],['일련번호',i.serial],
  ['제조사 번호',i.pnp?.vendor],['제품 번호',i.pnp?.product],
  ...Object.entries(d.vendor||{}).map(([k,x])=>[VENDOR_LABEL[k]||k,x]),
  ['배터리',typeof i.battery==='number'?i.battery+'%':''],
  ['카메라 방식',d.camera||'미확인'],
  ['참고',d.protocol?.note],
  ['마지막 확인',d.seen?new Date(d.seen).toLocaleString('ko-KR'):'']
 ].filter(r=>r[1]);
 const list=(d.uuids||[]).map(u=>/^0000[0-9a-f]{4}-0000-1000-8000-00805f9b34fb$/.test(u)?'표준 '+u.slice(4,8):'전용 '+u);
 return rows.map(([k,x])=>`<div class="line"><small>${escapeText(k)}</small><b style="text-align:right">${escapeText(x)}</b></div>`).join('')+(list.length?`<small style="display:block;white-space:pre-wrap;margin-top:8px">서비스 ${list.length}개\n${escapeText(list.join('\n'))}</small>`:'<small>서비스 목록은 다시 연결하면 채워집니다.</small>');
}
function myDevices(){
 const list=window.Scan?.known?.()||[];if(!list.length)return '';
 return '<h2>내 기기</h2>'+list.map(d=>{
  const i=d.info||{},on=d.address===bleAddress;
  const spec=[[i.manufacturer,i.model].filter(Boolean).join(' '),i.firmware?'펌웨어 '+i.firmware:'',i.hardware?'하드웨어 '+i.hardware:'',typeof i.battery==='number'?'배터리 '+i.battery+'%':'',d.services?'서비스 '+d.services+'개':'',d.camera?'카메라 '+d.camera:'카메라 방식 미확인'].filter(Boolean).join(' · ');
  return `<article style="border-left:4px solid ${on?'#4ade80':'#555970'}"><b>${escapeText(d.name||d.address)}</b> <small>${stateTag(on?2:1)}</small><p><small>${escapeText(d.address)}<br>${escapeText(spec)}</small></p><div class="grid"><button data-known="${escapeText(d.address)}" ${on||linking?'disabled':''}>${on?'연결됨':'연결'}</button><button data-forget="${escapeText(d.address)}">목록에서 삭제</button><button data-spec="${escapeText(d.address)}" style="grid-column:1/-1">${specOpen===d.address?'스펙 닫기':'스펙 보기'}</button></div>${specOpen===d.address?specTable(d):''}</article>`;
 }).join('');
}
function deviceScreen(){
 if(Phone){
  return `<div class="dev-hub">
   <article id="connected-list" class="dev-card dev-hero">
    <div class="dev-card-head"><span class="dev-card-title">👓 내 스마트안경 · 기기</span><button class="dev-item-btn" data-native="refresh">새로고침</button></div>
    <div id="connected-batt"></div>
    <small id="connection-note" class="dev-card-sub"></small>
    <div class="dev-quick-bar">
     <button class="dev-quick-pill" data-custom-open="1"><span>⚙️</span><span>안경 커스텀</span></button>
     <button class="dev-quick-pill" data-native="battery"><span>🔋</span><span>배터리</span></button>
     <button class="dev-quick-pill" data-native="bluetooth"><span>📡</span><span>블루투스</span></button>
    </div>
   </article>
   <div id="roles" class="dev-roles">${rolePanel()}</div>
   ${myDevices()}
   ${Phone.deviceActions()}
  </div>`;
 }
 return `<div class="dev-hub">
  <button class="dev-quick mint" data-custom-open="1"><span class="dev-q-ic">⚙️</span><strong>안경 커스텀 · 버튼/LED/카메라/소리</strong><small>연결된 AI 안경 기능 변경 및 BLE 값 실시간 확인</small></button>
  <small id="connected-batt"></small>
  <div id="roles" class="dev-roles">${rolePanel()}</div>
  <article id="audio-panel" class="dev-card">오디오 연결 확인 중…</article>
  <div id="scan-panel">${scanPanel()}</div>${earbuds()}
 </div>`;
}
function scanPanel(){
 const scanning=scanState==='scan';
 const groups=[['ble','저전력 블루투스 · BLE'],['aep','주변 블루투스'],['windows','Windows 등록 기기']];
 const rows=groups.map(([source,title])=>{
  const items=scanList.map((d,i)=>{
   if(d.source!==source)return '';
   const ble=source==='ble', registered=source==='windows'||d.paired||audioRows.some(a=>macOf(a.address)===macOf(d.address));
   const action=ble?(d.address===bleAddress?'연결됨':'눌러서 연결'):(audioRows.some(a=>a.connected&&macOf(a.address)===macOf(d.address))?'사용 중':registered?'전원 켜면 자동 연결':'눌러서 연결');
   const live=ble?d.address===bleAddress:audioRows.some(a=>a.connected&&macOf(a.address)===macOf(d.address));const detail=[d.address,typeof d.rssi==='number'?d.rssi+' dBm':'',d.kind!=='unknown'?Scan.label(d.kind):''].filter(Boolean).join(' · ');
   return `<button class="wide" data-pick="${i}" style="border-left:4px solid ${live?'#4ade80':registered?'#7aa2ff':'#555970'}" ${linking||ble&&bleAddress?'disabled':''}><span>${escapeText(d.name)}<br><small>${escapeText(detail)}</small></span><small style="text-align:right">${stateTag(live?2:registered?1:0)}<br>${action}</small></button>`;
  }).join('');
  return items?`<h2>${title}</h2>${items}`:'';
 }).join('');
 return `<small>기기를 페어링 모드로 두고 검색한 뒤, 목록에서 누르면 바로 연결합니다.</small>
 
 <div class="grid"><button data-scan="1" style="background:#ffc45c;color:#1b1c28;font-weight:700" ${scanning||linking?'disabled':''}>${scanning?'검색 중…':'기기 검색'}</button><button data-bt="sound">소리 설정</button></div>
 <article aria-live="polite">${bleAddress?`<b>${stateTag(2)} · ${escapeText(bleName())}</b><br><small>${escapeText(bleAddress)}</small><button data-bt="disconnect" ${linking?'disabled':''}>해제</button>`:''}${linkSummary()}${bleAddress&&bleInfo?`<strong>${escapeText(bleInfo.identity?.label||'미등록 기기')} · 카메라 미확인</strong>
 <details><summary>실측 정보와 판별 근거</summary><small>서비스 일치는 계열 추정입니다. 칩, 센서와 해상도는 별도 확인하세요.</small><pre>${escapeText(JSON.stringify({identity:bleInfo.identity,advertisement:bleInfo.advertisement,info:bleInfo.info,vendor:bleInfo.vendor,services:bleInfo.services},null,2))}</pre></details>
 <button data-profile="save">이 기기를 프로필로 저장</button>`:''}
 ${escapeText(linkMessage)}<p><small>${escapeText(scanMsg||'안경과 이어폰을 페어링 모드로 두고 검색하세요.')}</small></p></article>
 ${myDevices()}${rows}<small>같은 기기도 연결 방식별로 표시됩니다. 장치 추가 창에서 기기 이름을 직접 선택하세요. 등록 여부와 현재 오디오 연결 상태는 다를 수 있습니다.</small>
`;
}
function refreshDevices(){
 if(page!==1)return;
 const main=$('main'),top=main.scrollTop;
 $('#roles').innerHTML=rolePanel();
 if(!Phone)$('#scan-panel').innerHTML=scanPanel();
 main.scrollTop=top;
}
async function runScan(){
 if(scanState!=='idle')return;
 if(!window.Scan?.search||location.protocol==='file:'){
  scanMsg='start-glasses.cmd를 실행해 로컬 대시보드를 열어 주세요.';refreshDevices();return;
 }
 scanState='scan';scanMsg='주변 검색은 최대 45초 걸립니다.';scanList=[];linkMessage='';refreshDevices();
 await Scan.search((rows,pending,errors)=>{
  scanList=rows;
  scanMsg=[pending.length?pending.join(', ')+' 검색 중…':rows.length?'검색 완료':'검색 결과 없음',...errors].join(' · ');
  if(errors.length===3)scanMsg+=' · start-glasses.cmd로 다시 열어 주세요.';
  if(!pending.length){
   scanState='idle';
   if(!errors.length){
    const count=source=>rows.filter(d=>d.source===source).length;
    scanMsg='BLE '+count('ble')+'개 · 주변 블루투스 '+count('aep')+'개 · Windows 등록 '+count('windows')+'개';
    if(!count('ble')&&!count('aep'))scanMsg+=' · 주변 신호가 없습니다. 휴대폰 자동 연결을 잠시 끊고 페어링 모드에서 다시 검색하세요.';
   }
  }
  refreshDevices();
 });
}
async function btAction(action,address){
 if(!window.Scan||location.protocol==='file:'){
  linkMessage='start-glasses.cmd로 열어 주세요.';refreshDevices();return;
 }
 if(action==='pair'||action==='sound'){
  const r=await Scan[action]();
  linkMessage=r.ok?(action==='pair'?'Windows에서 추가한 뒤 다시 검색하세요.':'이어폰을 입력과 출력으로 선택하세요.'):r.error;
 }else{
  if(linking)return;
  linking=true;linkMessage=address?'BLE 연결 중…':'해제 중…';refreshDevices();
  const r=address?await Scan.connect(address,m=>{linkMessage=m;refreshDevices()}):await Scan.disconnect();
  linking=false;
  if(r.ok){bleAddress=r.connected?r.address:'';bleInfo=r.connected?r:null}
  linkMessage=address&&!r.connected?'연결하지 못했습니다(3회 시도). 기기 전원과 페어링 모드를 확인하고, 휴대폰에 연결돼 있으면 휴대폰 블루투스를 잠시 끄세요.'+(r.error?' · '+(/not found/i.test(r.error)?'지금 주변에서 이 기기 신호가 잡히지 않습니다':r.error):''):(r.error||'');
 }
 refreshDevices();
}
async function pickDevice(i){
 const d=scanList[i];if(!d)return;
 if(d.source==='ble')return btAction('connect',d.address);
 const same=a=>macOf(a.address)===macOf(d.address),row=audioRows.find(same);
 if(row?.connected){linkMessage=d.name+' · 이미 연결돼 사용 중입니다. 끊으려면 맨 위 블루투스 오디오에서 “연결 끊기”를 누르세요.';refreshDevices();return}
 if(row||d.source==='windows'||d.paired){linkMessage=d.name+' · 등록된 기기입니다. 전원을 켜면 자동으로 연결됩니다. 안 되면 열린 Windows 창에서 연결을 누르세요.';refreshDevices();return manageAudio('bluetooth')}
 if(linking)return;
 if(!Scan.pairAudio)return manageAudio('pair');
 linking=true;linkMessage=d.name+' · 등록하는 중… 최대 45초';refreshDevices();
 const r=await Scan.pairAudio(d.address);
 let on=false;
 if(r.ok)for(let n=0;n<8&&!on;n++){
  await new Promise(z=>setTimeout(z,1500));
  const a=await Scan.audio();
  if(a.ok){audioRows=a.devices;on=a.devices.some(x=>x.connected&&same(x))}
 }
 linking=false;
 linkMessage=d.name+(on?' · 연결됐습니다. 설정에서 마이크로 선택하세요.':r.ok?' · 등록했습니다. 아직 연결 전입니다 · 기기를 껐다 켜거나 열린 Windows 창에서 연결하세요.':' · 바로 등록하지 못했습니다('+(r.error||'오류')+'). 열린 Windows 창에서 추가하세요.');
 paintAudio();refreshDevices();
 if(!r.ok)manageAudio('pair');else if(!on)manageAudio('bluetooth');
}
async function checkLink(){
 if(page!==1||checking||linking||!window.Scan?.status||location.protocol==='file:')return;
 checking=true;
 const r=await Scan.status();checking=false;
 if(linking)return;
 const next=r.connected?r.address:'';
 if(r.connected)bleInfo=r;else if(r.ok)bleInfo=null;
 if(next!==bleAddress){
  bleAddress=next;
  linkMessage=next?'':r.ok?'BLE 연결이 끊겼습니다.':'브리지 상태 확인 실패';
  refreshDevices();
 }
}
if(!Phone)setInterval(checkLink,4000);
// PC: 기기를 새로 연결하거나 끊으면 역할 목록(마이크, 스피커, 카메라)을 다시 읽는다.
if(!Phone)navigator.mediaDevices?.addEventListener('devicechange',()=>{loadMedia(false);setTimeout(()=>loadMedia(false),3000)});
// 선택한 장치만 일시적으로 열고 음성 데이터는 저장하지 않는다.
let endAudioTest=()=>{};
function mountAudioTest(){
 const panel=$('#earbuds');
 if(!panel)return;
 const input=$('#audio-in'),output=$('#audio-out'),result=$('#audio-result'),meter=$('#level');
 const media=navigator.mediaDevices;
 let generation=0,stream,ctx,timer;
 const release=s=>s?.getTracks().forEach(track=>track.stop());
 function stop(message){
  generation++;
  clearInterval(timer);
  release(stream);stream=null;
  ctx?.close().catch(()=>{});ctx=null;
  meter.value=0;
  if(message)result.textContent=message;
 }
 const cancel=()=>stop('테스트 중지');
 const changed=()=>{stop('장치가 변경됐습니다. 다시 확인하세요.');input.value=output.value=''};
 const hide=()=>{if(document.hidden)cancel()};
 endAudioTest=()=>{
  stop();media?.removeEventListener('devicechange',changed);
  document.removeEventListener('visibilitychange',hide);
  endAudioTest=()=>{};
 };
 media?.addEventListener('devicechange',changed);
 document.addEventListener('visibilitychange',hide);
 panel.ontoggle=()=>{if(!panel.open)cancel()};
 $('#audio-stop').onclick=cancel;
 input.onchange=()=>{cancel();window.selectWakeInput?.(input.value)};
 output.onchange=cancel;
 async function run(mode){
  stop('장치 확인 중…');
  const id=generation;
  try{
   if(!media?.getUserMedia)throw Error('localhost 또는 127.0.0.1에서 열어 주세요.');
   if(mode==='list'){
    const grant=await media.getUserMedia({audio:true});
    release(grant);
    if(id!==generation)return;
    const devices=await media.enumerateDevices();
    if(id!==generation)return;
    for(const [select,kind,title] of [[input,'audioinput','입력'],[output,'audiooutput','출력']]){
     select.replaceChildren(new Option(title+' 선택',''));
     for(const d of devices.filter(d=>d.kind===kind&&d.deviceId&&!['default','communications'].includes(d.deviceId))){
      select.add(new Option(d.label||title+' '+select.length,d.deviceId));
     }
    }
    result.textContent='입력 '+(input.length-1)+'개 · 출력 '+(output.length-1)+'개. 이어폰 이름을 직접 선택하세요.';
    return;
   }
   const selected=mode==='mic'?input:output;
   if(!selected.value)throw Error('먼저 장치를 확인하고 시험할 장치를 선택하세요.');
   const audio=ctx=new AudioContext();
   await audio.resume();
   if(id!==generation)return;
   if(mode==='tone'){
    if(!audio.setSinkId)throw Error('출력 지정 미지원 · Windows 소리 설정에서 시험하세요.');
    await audio.setSinkId(output.value);
    if(id!==generation)return;
    if(audio.sinkId!==output.value)throw Error('선택한 출력을 확인할 수 없습니다.');
    const tone=audio.createOscillator(),gain=audio.createGain(),t=audio.currentTime;
    gain.gain.setValueAtTime(0,t);
    gain.gain.linearRampToValueAtTime(0.035,t+0.03);
    gain.gain.linearRampToValueAtTime(0,t+0.65);
    tone.connect(gain).connect(audio.destination);
    tone.onended=()=>{if(id===generation)stop('시험음 재생 종료 · 이어폰에서 들렸는지 확인하세요.')};
    tone.start();tone.stop(t+0.7);
    return;
   }
   const captured=await media.getUserMedia({audio:{deviceId:{exact:input.value}}});
   if(id!==generation){release(captured);return}
   stream=captured;
   const track=stream.getAudioTracks()[0];
   if(track.getSettings().deviceId!==input.value)throw Error('선택한 마이크를 확인할 수 없습니다.');
   track.onended=()=>{if(id===generation)stop('마이크 연결이 끊겼습니다.')};
   const analyser=audio.createAnalyser(),buf=new Float32Array(analyser.fftSize);
   audio.createMediaStreamSource(stream).connect(analyser);
   const start=performance.now();let peak=0;
   result.textContent='5초 동안 말씀하세요. 마이크 소리는 재생하지 않습니다.';
   timer=setInterval(()=>{
    analyser.getFloatTimeDomainData(buf);
    const rms=Math.sqrt(buf.reduce((sum,n)=>sum+n*n,0)/buf.length);
    meter.value=Math.min(1,rms*12);peak=Math.max(peak,rms);
    if(performance.now()-start>=5000)stop(peak>0.004?'입력 신호 감지 · 최대 '+Math.round(20*Math.log10(peak))+' dBFS':'신호가 작습니다. 마이크와 음소거를 확인하세요.');
   },60);
  }catch(e){
   if(id===generation)stop(e.name==='NotAllowedError'?'마이크 또는 출력 장치 권한을 확인하세요.':e.message);
  }
 }
 $('#audio-list').onclick=()=>run('list');
 $('#mic-test').onclick=()=>run('mic');
 $('#tone-test').onclick=()=>run('tone');
}
// 홈 카드: 지금 연결된 기기의 배터리. 제품명이 아니라 주소로 맞춘다.
let battRows=null,battBusy=false,battAt=0;
const macOf=v=>{const m=String(v||'').toUpperCase().match(/(?:[0-9A-F]{2}[:-]?){5}[0-9A-F]{2}/);return m?m[0].replace(/[:-]/g,''):''};
function recordBattery(rows){
 for(const r of rows)if(Number.isInteger(r.battery)&&r.battery>=0&&r.battery<=100)usageStat.batt.push({at:Date.now(),name:r.name,v:r.battery});
 if(usageStat.batt.length>400)usageStat.batt.splice(0,usageStat.batt.length-400);
 paintUsage();
}
function paintBatt(){
 if(Phone&&page===1)return Phone.paintDevices();
 const el=$('#home-batt')||$('#connected-batt');if(!el)return;
 el.textContent=!battRows?'배터리 확인 중…':battRows.length?battRows.map(r=>r.name+(r.role&&page===1?' · '+r.role:'')+' · '+(Number.isInteger(r.battery)&&r.battery>=0&&r.battery<=100?r.battery+'%':'잔량 미확인')+(r.batteryInfo?' ('+r.batteryInfo+')':'')).join('\n'):'연결된 기기 없음';
}
async function pollBatt(){
 if(Phone)return;
 if(battBusy||Date.now()-battAt<240000||location.protocol==='file:')return;battAt=Date.now();
 battBusy=true;
 try{
  const get=p=>fetch(p,{cache:'no-store'}).then(r=>r.json()).catch(()=>({}));
  const [a,b,s]=await Promise.all([get('/audio'),get('/battery'),get('/status')]);
  const known=Array.isArray(b.devices)?b.devices:[],rows=[];
  const find=(address,name)=>{const key=macOf(address);return known.find(x=>key&&macOf(x.address)===key)||known.find(x=>name&&String(x.name||'').startsWith(name))};
  for(const d of Array.isArray(a.devices)?a.devices:[]){
   if(d.connected)rows.push({mac:macOf(d.address),name:d.name||'블루투스 기기',battery:find(d.address,d.name)?.battery});
  }
  if(s.connected&&!rows.some(r=>r.mac&&r.mac===macOf(s.address))){
   const own=s.info?.battery;
   rows.push({mac:macOf(s.address),name:s.info?.model||'BLE 기기',battery:typeof own==='number'?own:find(s.address)?.battery});
  }
  battRows=rows;paintBatt();recordBattery(rows);
 }finally{battBusy=false}
}
if(!Phone)setInterval(pollBatt,60000);
window.addEventListener('focus',pollBatt);
// 대화 화면: 어느 탭에 있어도 남아 있고, 대화 탭에서만 보인다.
const talk=document.createElement('section');talk.id='talk-screen';talk.hidden=true;
talk.innerHTML='<small id="wake-status" role="status"></small><div id="msg" role="status"></div><div id="talk-select-bar" class="talk-select-bar" hidden><span data-talk-cnt>0개 선택</span><div class="interp-pane-actions"><button type="button" data-share="selected" class="talk-kakao-mini">💬 선택 카톡</button><button type="button" data-talk-del="selected">선택 삭제</button><button type="button" data-reset="talk">전체 삭제</button><button type="button" data-talk-sel="cancel">취소</button></div></div><article id="answer" aria-live="polite"><div class="line"><b>대화</b><small></small><button type="button" data-native="speakStop" title="읽어주기를 멈춥니다" style="padding:4px 10px;font-size:12px;border-radius:10px">읽기 중지</button></div><p></p></article><form id="ask" class="line" style="flex-wrap:wrap"><input required aria-label="질문 입력" placeholder="무엇이든 물어보세요" style="min-width:140px"><button hidden aria-hidden="true">보내기</button><button type="button" id="dictate" aria-label="말해서 입력">말하기</button><button type="button" id="listen">음성 시작</button><button type="button" data-share="talk" class="talk-kakao-btn" title="대화 내용을 카카오톡으로 보냅니다">💬</button><button type="button" data-talk-sel="toggle" title="대화 내용 선택 삭제·카톡 보내기">기록</button><button type="button" id="speak-stop" hidden title="읽어주기를 멈춥니다">읽기 중지</button></form>';
talk.querySelector('p').textContent='“'+alias+'야” 하고 부르거나 아래에 입력해 보세요.';
window.shareTalkToKakao=(onlySelected=false)=>{
 const useSel=onlySelected===true||(window.LiveTalk?.hasSelected?.()&&onlySelected!=='all');
 const liveTxt=window.LiveTalk?.exportText?.(useSel)||'';
 const items=typeof history!=='undefined'&&Array.isArray(history)?history.slice(0,15):[];
 let txt=liveTxt;
 if(!useSel&&!txt&&items.length){
  txt='[MaMa-AI 대화 기록 · '+new Date().toLocaleString('ko-KR')+']\n\n'
   +items.slice().reverse().map(x=>'Q: '+(x.q||'')+'\nA: '+(x.a||'')).join('\n\n');
 }else if(!useSel&&!txt){
  const pTxt=(talk.querySelector('#answer p')?.textContent||'').trim();
  if(pTxt)txt='[MaMa-AI 대화 · '+new Date().toLocaleString('ko-KR')+']\n\n'+pTxt;
 }
 if(!txt){alert(useSel?'카톡으로 보낼 대화를 선택하세요.':'공유할 대화 내용이 아직 없습니다.');return}
 if(typeof MyAI!=='undefined'&&MyAI?.shareToKakao){MyAI.shareToKakao(txt);return}
 navigator.clipboard?.writeText(txt).then(()=>alert('대화 내용을 복사했습니다. 카카오톡에 붙여넣으세요.')).catch(()=>{});
};
talk.querySelector('[data-share="talk"]')?.addEventListener('click',()=>window.shareTalkToKakao());
talk.querySelector('[data-share="selected"]')?.addEventListener('click',()=>window.shareTalkToKakao(true));
talk.querySelector('[data-talk-sel="toggle"]')?.addEventListener('click',()=>window.LiveTalk?.toggleSelect?.());
talk.querySelector('[data-talk-sel="cancel"]')?.addEventListener('click',()=>window.LiveTalk?.toggleSelect?.(false));
talk.querySelector('[data-talk-del="selected"]')?.addEventListener('click',()=>window.LiveTalk?.deleteSelected?.());
$('main').after(talk);
// 기기 사용 상태: 배터리 시험을 앱에서 보려고 이 탭 메모리에만 모은다.
const usageStat={since:Date.now(),micMs:0,micAt:0,liveMs:0,liveAt:0,lives:0,photos:0,batt:[]};
const usageSpan=ms=>{const m=Math.round(ms/60000);return m<60?m+'분':Math.floor(m/60)+'시간 '+m%60+'분'};
function paintUsage(){
 const el=$('#usage-body');if(!el)return;
 const n=Date.now(),u=usageStat,rows=[
  ['측정 시간',usageSpan(n-u.since)],
  ['마이크 열림',usageSpan(u.micMs+(u.micAt?n-u.micAt:0))],
  ['Live 대화',u.lives+'회 · '+usageSpan(u.liveMs+(u.liveAt?n-u.liveAt:0))],
  ['사진 촬영',u.photos+'장']];
 for(const name of [...new Set(u.batt.map(b=>b.name))]){
  const list=u.batt.filter(b=>b.name===name),a=list[0],z=list[list.length-1],h=(z.at-a.at)/3600000;
  rows.push([name+' 배터리',a.v+'% → '+z.v+'%'+(h>=0.25?' · 시간당 약 '+((a.v-z.v)/h).toFixed(1)+'%':' · 15분 뒤부터 계산')]);
 }
 if(!u.batt.length)rows.push(['배터리','아직 읽은 값 없음']);
 const seen={},log=[];
 for(const b of u.batt)if(seen[b.name]!==b.v){seen[b.name]=b.v;log.unshift(new Date(b.at).toLocaleTimeString('ko-KR',{hour12:false,hour:'2-digit',minute:'2-digit'})+' '+b.name+' '+b.v+'%')}
 el.innerHTML=rows.map(([k,v])=>`<div class="line"><small>${escapeText(k)}</small><b>${escapeText(v)}</b></div>`).join('')+`<small id="usage-log">${escapeText(log.slice(0,20).join('\n'))}</small>`;
}
window.Usage={
 mic(on){const n=Date.now(),u=usageStat;if(on&&!u.micAt)u.micAt=n;else if(!on&&u.micAt){u.micMs+=n-u.micAt;u.micAt=0}},
 live(on){const n=Date.now(),u=usageStat;if(on&&!u.liveAt){u.liveAt=n;u.lives++}else if(!on&&u.liveAt){u.liveMs+=n-u.liveAt;u.liveAt=0}},
 photo(){usageStat.photos++},
 reset(){const n=Date.now(),u=usageStat;Object.assign(u,{since:n,micMs:0,micAt:u.micAt?n:0,liveMs:0,liveAt:u.liveAt?n:0,lives:u.liveAt?1:0,photos:0,batt:[]});battAt=0;paintUsage();pollBatt()}
};
setInterval(paintUsage,30000);
function mountUpdater(){
 const box=$('#pc-update');
 if(!box)return;
 const button=box.querySelector('button'),message=box.querySelector('p');
 let timer;
 async function request(action){
  clearTimeout(timer);
  if(!box.isConnected)return;
  if(action!=='status')button.disabled=true;
  try{
   const result=await fetch('/phone/'+action,{method:'POST',headers:{'Content-Type':'application/json'},body:'{}'}).then(r=>r.json());
   if(!result.ok)throw Error();
   message.textContent=result.message;
   button.disabled=result.busy;
   button.textContent=result.active?'업데이트 대기 중지':'업데이트 대기 시작';
   button.onclick=()=>request(result.active?'stop':'start');
   if(result.active)timer=setTimeout(()=>request('status'),1800);
  }catch{message.textContent='최신 PC 브리지를 실행하세요.'}
 }
 request('status');
}
function render(){
 endAudioTest();
 $('#subtitle').textContent=`AI 안경 도우미 · ${picker.value} 미리보기`;
 // PC 브라우저에서는 빌드 정보가 없다. 파일 수정 시각을 대신 보여 준다.
 const ver=$('#app-version');
 if(ver&&(!Phone||ver.textContent==='v?'))ver.textContent='PC'+(Phone?'':' 미리보기');
 $('nav').innerHTML=tabOrder.map(i=>`<button class="${page===i?'on':''}" data-page="${i}">${icon(i===2?6:i===4?2:i)}${tabs[i]}</button>`).join('');
 const screens=[home(),page===1?deviceScreen():'','',page===3?settingsPage():'',
 '<h2>카카오톡으로 대화 보내기</h2><small>기본 대화와 동시통역 내용을 각각 카카오톡(나와의 채팅)으로 보낼 수 있습니다.</small><div class="line" style="margin:10px 0 18px;gap:8px"><button type="button" onclick="window.shareTalkToKakao?.()" style="padding:10px 14px;border-radius:12px;background:#fee500;color:#191919;border:none;font-weight:700">💬 기본 대화 카톡 보내기</button><button type="button" onclick="window.Interpreter?.shareKakao?.()" style="padding:10px 14px;border-radius:12px;background:#fee500;color:#191919;border:none;font-weight:700">🌐 동시통역 카톡 보내기</button></div><h2>기기 사용 상태</h2><small>이 화면을 연 뒤부터 잰 값입니다. 배터리는 4분마다 읽습니다.</small><article id="usage-body" style="margin-top:10px"></article><button data-reset="usage" style="padding:9px 14px;margin-bottom:18px">측정 다시 시작</button><h2>최근 상태 기록</h2><small>음성 상태가 바뀐 순서입니다. 최근 것이 위에 있고, 초기화를 누르거나 새로고침하면 지워집니다.</small><button data-reset="log" style="margin-top:10px;padding:9px 14px">기록 초기화</button><article style="margin-top:10px"><small id="wake-log-body" style="display:block;white-space:pre-wrap;line-height:1.7"></small></article>'];
 if(!Phone&&page===3)screens[3]+='<article id="pc-update"><h2>휴대폰 업데이트</h2><small>USB 또는 무선 디버깅으로 연결한 휴대폰 한 대에서 업데이트 요청을 받습니다. 기존 앱과 같은 서명을 사용합니다.</small><p role="status">연결 상태 확인 중…</p><button type="button" disabled>업데이트 대기 시작</button></article>';
 talk.hidden=page!==2;$('main').hidden=page===2;$('main').innerHTML=screens[page];if(page===2){window.LiveTalk?.paint?.();$('#answer').scrollTop=1e9}
 if(page===0){window.Cam?.paint?.();window.Cam?.attachLive?.();const hn=$('#home-rec-note');if(hn&&window.Cam?.lastNote?.())hn.textContent=window.Cam.lastNote();homeCamList(true)}
 // 탭 전환을 부드럽게 보여 준다(방향은 탭 클릭·스와이프에서 정한다).
 const slideTarget=page===2?$('#talk-screen'):$('main');
 if(slideDir&&slideTarget){slideTarget.style.setProperty('--slide',(slideDir>0?26:-26)+'px');slideTarget.classList.remove('page-slide');void slideTarget.offsetWidth;slideTarget.classList.add('page-slide')}
 slideDir=0;
 if(page===1||page===0)paintBatt();
 if(page===4)paintUsage();
 if(Phone){$('main').scrollTop=0;Phone.mount();return}
 if(page===3)mountUpdater();
 $('main').scrollTop=0;mountAudioTest();window.mountWake?.();window.mountAI?.();if(page===1){pollAudio();pollBatt();loadMedia(!mediaList.length&&!!Phone)}if(page===0){paintBatt();pollBatt()}
}
// 홈 화면 카메라 목록: 지금 붙어 있는 카메라를 자동으로 보여 주고, 고르면 그 카메라로 바로 스트리밍·녹화한다.
window.refreshAutoPhoto=()=>{
 const button=$('#gl-auto-photo'),status=$('#gl-auto-status');
 if(!button||!status||!window.MyAI?.autoPhotoState)return;
 const [mode,...message]=window.MyAI.autoPhotoState().split('\n');
 button.hidden=false;
 button.setAttribute('aria-pressed',String(mode==='on'));
 button.textContent=mode==='on'?'자동 설명 끄기 · 작업 취소':'안경 버튼 사진 자동 설명 켜기';
 status.textContent=message.join('\n');
 status.hidden=!status.textContent;
 button.onclick=()=>window.MyAI.toggleAutoPhoto();
};
function showGlassesChoice(){
 const panel=$('#home-glasses');if(!panel)return;
 panel.hidden=!window.Cam?.glasses?.();
 const flip=$('#home-cam-flip');if(flip)flip.disabled=!panel.hidden;
 if(panel.hidden)return;
 window.refreshAutoPhoto();
 const hint=$('#home-gl-state');
 const link=$('#home-gl-link');
 const ready=!!window.MyAI.glassesReady?.();
 const name=window.MyAI.glassesName?.()||'안경';
 panel.dataset.state=ready?'on':'off';
 link.textContent=ready?'연결 해제':'안경 연결';
 link.classList.toggle('on',ready);
 link.onclick=()=>{
  if(window.MyAI.glassesReady?.()){window.MyAI.glassesClose();hint.textContent='연결을 해제했습니다 · 다시 켜면 자동으로 붙습니다'}
  else window.MyAI.glassesReconnect();
 };
 hint.textContent=ready?'● '+name+' 연결됨 · 시험 촬영을 눌러 확인하세요':'○ 연결 안 됨 · 안경 검색을 눌러 기기를 고르세요';
 $('#home-gl-scan').onclick=()=>{hint.textContent='안경 검색 중…';window.MyAI.glassesScan()};
 $('#home-gl-app').onclick=()=>window.MyAI.glassesCompanion();
 $('#home-gl-test').onclick=async()=>{
  hint.textContent='안경 촬영 중…';
  try{await Cam.capture(true);hint.textContent='안경 사진을 갤러리에 저장했습니다'}
  catch(e){hint.textContent=e.message}
 };
}
async function homeCamList(ask){
 const box=$('#home-cam');if(!box||!window.Cam?.cameras)return;
 const say=t=>{const hn=$('#home-rec-note');if(hn)hn.textContent=t};
 try{
  const cams=await Cam.cameras(ask);
  const cur=Cam.current?.()||{};
  if(!box.isConnected)return;
  box.replaceChildren(new Option(cams.length?'기본 카메라':'카메라 없음',''));
  for(const c of cams)box.add(new Option(c.label,c.id));
  if(cur.id&&!cams.some(c=>c.id===cur.id)){box.add(new Option((window.Cam.koLabel(cur.label,0)||'선택한 카메라')+' · 지금 없음',cur.id));box.value=cur.id;}
  else box.value=cur.id||'';
  showGlassesChoice();
  if(!cams.length)say('카메라를 찾지 못했습니다.'+(window.MyAI?' 카메라 권한을 확인하세요.':''));
 }catch(e){say('카메라 목록 실패 · '+e.message)}
}
document.addEventListener('change',e=>{
 const box=e.target.closest?.('#home-cam');if(!box)return;
 const id=box.value,label=id?box.selectedOptions[0]?.textContent||'':'';
 if(window.Cam?.pick?.(id,label)===false){box.value=Cam.current().id;$('#home-rec-note').textContent='녹화를 먼저 중지하세요';return}
 showGlassesChoice();
 const say=t=>{const hn=$('#home-rec-note');if(hn)hn.textContent=t};
 if(window.Cam?.isPreviewing?.()){window.Cam.stopPreview();window.Cam.startPreview().then(r=>say('스트리밍 중 · '+(r?.label||label))).catch(err=>say('카메라 전환 실패 · '+err.message))}
 else say(id?'카메라 선택 · '+label:'기본 카메라 사용');
});
navigator.mediaDevices?.addEventListener?.('devicechange',()=>{if($('#home-cam'))homeCamList(true)});
// 전면↔후면 토글: 고른 카메라를 바꾸고, 스트리밍 중이면 그 카메라로 바로 전환한다.
async function homeCamFlip(){
 const say=t=>{const hn=$('#home-rec-note');if(hn)hn.textContent=t};
 try{
  const hit=await window.Cam.toggleFace();
  if($('#home-cam'))await homeCamList(false);
  if(window.Cam.isPreviewing?.()){
   window.Cam.stopPreview();
   const r=await window.Cam.startPreview();
   say('스트리밍 중 · '+(r?.label||hit.label));
  }else say('카메라 선택 · '+hit.label);
 }catch(e){say('전환 실패 · '+e.message)}
}
let slideDir=0;
picker.onchange=()=>{window.cancelAIRequest?.();window.chooseAIEngine?.();try{localStorage.setItem('glasses.ai',picker.value)}catch{}render()};
document.onclick=e=>{
 const b=e.target.closest('button');if(!b||b.closest("form,#earbuds,#auth,#wake-controls,#ai-overview,#pc-update"))return;
 const {page:p,mode,tool,device:d,scan,pick}=b.dataset; window.speechSynthesis?.cancel();
 if(b.dataset.sheet||b.dataset.sheetClose)return;
 if(b.dataset.cam==='rec'){window.Cam?.toggle?.();return}
 if(b.dataset.camFlip){homeCamFlip();return}
 if(b.dataset.customOpen){window.GlassesCustom?.open?.();return}
 if(b.dataset.camLive){window.Cam?.togglePreview?.();return}
 if(Phone&&b.dataset.native){Phone.action(b.dataset.native);return}
 if(b.dataset.group!==undefined){Toolbox.open(+b.dataset.group);return}
 if(b.dataset.profile){Toolbox.saveDevice();return}
 if(b.dataset.reset){if(b.dataset.reset==='usage')window.Usage.reset();else if(b.dataset.reset==='log')window.clearStateLog?.();else if(confirm('대화 내용을 모두 지울까요?')){window.LiveTalk?.clear?.();window.clearVoiceTurns?.()}return}if(b.dataset.audio||b.dataset.drop){manageAudio(b.dataset.audio,b.dataset.drop);return}
 if(b.dataset.roles){Phone?.send('refresh');loadMedia(true);return}if(b.dataset.spec){specOpen=specOpen===b.dataset.spec?'':b.dataset.spec;refreshDevices();return}if(b.dataset.known){btAction('connect',b.dataset.known);return}if(b.dataset.forget){Scan.forget(b.dataset.forget);refreshDevices();return}if(b.dataset.bt){btAction(b.dataset.bt);return}
 if(scan!==undefined){runScan();return}
 if(pick!==undefined){pickDevice(+pick);return}
 if(tool!==undefined){const msg=s=>$('#msg').textContent=s;
 if(tool==='1'&&$('#answer')?.dataset.live)return msg('실제 답변은 저장하지 않습니다.');
 if(tool==='1'){logs=[current,...logs.filter(i=>i!==current)];msg('기록에 저장했어요.');}
 else if(tool==='2')msg('재생을 멈췄어요.');
 else if(window.speechSynthesis){const a=new SpeechSynthesisUtterance($('#answer p').textContent);a.lang='ko-KR';a.onerror=()=>{if($('#msg'))msg('음성을 재생할 수 없어요.')};speechSynthesis.speak(a)}else msg('음성 재생을 지원하지 않는 브라우저입니다.');return;}
 if(p!==undefined){const from=tabOrder.indexOf(page),to=tabOrder.indexOf(+p);if(from>=0&&to>=0&&from!==to)slideDir=to>from?1:-1;page=+p;if(page===1)checkLink()}
 if(d!==undefined)device=+d;
 if(b.id==='clear')logs=[];
 if(+mode===0&&page===0){$('main form input')?.focus();$('#msg').textContent='호출 이름 뒤에 질문을 입력하세요.';return;}
 if(mode!==undefined && p===undefined && page===0 && +mode===1){window.photoDemo();return;}
 if(mode!==undefined){page=0;current=+mode;}
 render();if(b.dataset.voice){if(Phone)Phone.voice();else window.startVoice?.()}if(b.dataset.type)$('#ask input')?.focus();if(mode!==undefined){$('#answer').scrollIntoView({block:'nearest'});$('#answer').animate([{background:'#59422a'},{background:'#1d1e2b'}],600)}
};
if(Phone){
 document.documentElement.classList.add('phone-swipe');
 let swipe=null;
 const excluded='input,textarea,select,img,video,canvas,pre,dialog,[contenteditable],[data-no-swipe]';
 document.addEventListener('touchstart',e=>{
  swipe=null;
  if(e.touches.length!==1||!e.target.closest('main,#talk-screen')||e.target.closest(excluded))return;
  const t=e.touches[0];
  if(t.clientX<16||t.clientX>innerWidth-16)return;
  swipe={id:t.identifier,x:t.clientX,y:t.clientY,page,horizontal:false};
 },{passive:true});
 document.addEventListener('touchmove',e=>{
  if(!swipe)return;
  if(e.touches.length!==1){swipe=null;return}
  const t=e.touches[0],dx=Math.abs(t.clientX-swipe.x),dy=Math.abs(t.clientY-swipe.y);
  if(!swipe.horizontal){
   if(dy>=12&&dy>=dx){swipe=null;return}
   if(dx>=12&&dx>dy*1.3)swipe.horizontal=true;
  }
  if(swipe.horizontal&&e.cancelable)e.preventDefault();
 },{passive:false});
 document.addEventListener('touchcancel',()=>{swipe=null},{passive:true});
 document.addEventListener('touchend',e=>{
  const start=swipe;swipe=null;
  if(!start||start.page!==page||e.touches.length||window.getSelection()?.toString())return;
  const t=Array.from(e.changedTouches).find(t=>t.identifier===start.id);
  if(!t)return;
  const dx=t.clientX-start.x,dy=t.clientY-start.y;
  if(Math.abs(dx)<44||Math.abs(dx)<Math.abs(dy)*1.3)return;
  if(e.cancelable)e.preventDefault();
  slideDir=dx<0?1:-1;
  const next=tabOrder[tabOrder.indexOf(page)+(dx<0?1:-1)];
  if(next!==undefined)$(`nav [data-page="${next}"]`)?.click();
 },{passive:false});
}
render();
