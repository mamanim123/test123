'use strict';
// 안경 연결 · BLE 로 찾고, Wi-Fi 로 목록을 받고, 고른 파일을 폰 갤러리로 내려받는다.
// 제품명·UUID·명령은 여기 적지 않는다. 네이티브(GlassesLink)가 devices/protocols.json 으로 판단한다.
(()=>{
const q=s=>document.querySelector(s);
let rows=[],files=[];
function note(text){
 const link=q('#home-gl-link');
 if(link)link.textContent=window.MyAI?.glassesReady?.()?'안경 연결 해제':'다시 연결';
 const status=q('#home-gl-state');if(status)status.textContent=text;
 const el=q('#gl-note');
 if(el){el.textContent=text;return}
 // 안경 패널이 안 마운트된 화면에서도 안내가 보이게 상단 배너로 띄운다.
 let bar=q('#gl-toast');
 if(!bar){
  bar=document.createElement('div');bar.id='gl-toast';
  bar.style.cssText='position:fixed;left:8px;right:8px;top:8px;z-index:99999;padding:12px 14px;border-radius:12px;'+
   'background:#1f2333;color:#f1f2fa;font-size:14px;line-height:1.4;box-shadow:0 4px 16px #0008;border:1px solid #ffffff22';
  document.body.appendChild(bar);
 }
 bar.textContent=text;bar.style.display='block';
 clearTimeout(note._t);
 note._t=setTimeout(()=>{bar.style.display='none'},20000);
}
function render(){
 const home=q('#home-gl-devices');
 if(home){
  home.replaceChildren();
  for(const d of rows){
   const button=document.createElement('button');button.type='button';
   button.textContent=(d.name||d.address)+' 연결';
   button.onclick=()=>window.MyAI.glassesConnect(d.address,d.service||'');
   home.appendChild(button);
  }
 }
 const box=q('#gl-list');if(!box)return;
 box.innerHTML='';
 for(const d of rows){
  const row=document.createElement('div');row.className='gl-row';
  const name=document.createElement('span');
  name.textContent=(d.name||'이름 없음')+' · '+(d.service?'프로토콜 확인됨':'미등록 기기');
  row.appendChild(name);
  const pick=document.createElement('button');pick.type='button';pick.textContent='카메라 연결';
  pick.onclick=()=>{note('연결 중… '+(d.name||d.address));window.MyAI?.glassesConnect?.(d.address,d.service||'')};
  const file=document.createElement('button');file.type='button';file.textContent='파일 연결 · '+(d.name||d.address);
  file.onclick=()=>window.MyAI?.glassesFileConnect?.(d.address,d.service||'');
  row.appendChild(pick);
  box.appendChild(row);
  box.appendChild(file);
 }
 for(const f of files){
  const row=document.createElement('div');row.className='gl-row';
  const name=document.createElement('span');name.textContent=f;
  row.appendChild(name);
  const get=document.createElement('button');get.type='button';get.textContent='저장';
  get.onclick=()=>{note('내려받는 중… '+f);window.MyAI?.glassesDownload?.(f)};
  row.appendChild(get);
  box.appendChild(row);
 }
}
function mount(host){
 if(!host||q('#gl-box'))return;
 host.insertAdjacentHTML('beforeend','<div id="gl-box"><label id="gl-row">안경 연결 · 찾아서 목록 받기</label>'+
  '<button type="button" id="gl-scan">안경 검색</button>'+
  '<button type="button" id="gl-companion">기본 앱 열기 · 연결 후 돌아오세요</button>'+
  '<button type="button" id="gl-capture">안경 촬영 · 갤러리에 미리보기 저장</button>'+
  '<button type="button" id="gl-transfer">전송모드 시작 · 핫스팟 받기</button>'+
  '<button type="button" id="gl-list-btn">안경 파일 목록</button>'+
  '<label>안경 Wi-Fi 이름<input id="gl-ssid" placeholder="안경이 알려준 이름"></label>'+
  '<label>비밀번호(없으면 비움)<input id="gl-pass" placeholder="핫스팟 비밀번호"></label>'+
  '<button type="button" id="gl-join">안경 Wi-Fi 연결</button>'+
  '<small id="gl-note"></small><div id="gl-list"></div></div>');
 q('#gl-scan').onclick=()=>{
  if(!window.MyAI?.glassesScan){note('안경 연결은 휴대폰 앱에서만 됩니다');return}
  note('안경 검색 중 · 10초');window.MyAI.glassesScan();
 };
 q('#gl-capture').onclick=()=>window.MyAI?.glassesCapture?.();
 q('#gl-companion').onclick=()=>window.MyAI?.glassesCompanion?.();
 q('#gl-transfer').onclick=()=>{
  if(!window.MyAI?.glassesTransfer){note('안경 연결은 휴대폰 앱에서만 됩니다');return}
  note('전송모드 요청 · 안경 핫스팟을 기다립니다');window.MyAI.glassesTransfer();
 };
 q('#gl-list-btn').onclick=()=>{
  if(!window.MyAI?.glassesList){note('안경 연결은 휴대폰 앱에서만 됩니다');return}
  note('목록 요청…');window.MyAI.glassesList();
 };
 q('#gl-join').onclick=()=>{
  if(!window.MyAI?.glassesWifi){note('안경 연결은 휴대폰 앱에서만 됩니다');return}
  window.MyAI.glassesWifi(q('#gl-ssid').value.trim(),q('#gl-pass').value);
 };
}
window.MamaGlasses={
 note(text){note(text)},
 devices(json){try{rows=JSON.parse(json||'[]')}catch{rows=[]}render();note(rows.length?'발견 '+rows.length+'개 · 연결할 기기를 고르세요.':'검색 결과가 없습니다. 안경을 켜고 다시 검색하세요.')},
 files(json){try{files=JSON.parse(json||'[]')}catch{files=[]}render();note(files.length?'안경 파일 '+files.length+'개':'안경에 저장된 파일이 없습니다')},
 mount
};
})();
