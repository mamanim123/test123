'use strict';
// 안경 연결 · BLE 로 찾고, Wi-Fi 로 목록을 받고, 고른 파일을 폰 갤러리로 내려받는다.
// 제품명·UUID·명령은 여기 적지 않는다. 네이티브(GlassesLink)가 devices/protocols.json 으로 판단한다.
(()=>{
const q=s=>document.querySelector(s);
let rows=[],files=[];
function note(text){const el=q('#gl-note');if(el)el.textContent=text}
function render(){
 const box=q('#gl-list');if(!box)return;
 box.innerHTML='';
 for(const d of rows){
  const row=document.createElement('div');row.className='gl-row';
  const name=document.createElement('span');
  name.textContent=(d.name||'이름 없음')+' · '+(d.service?'프로토콜 확인됨':'미등록 기기');
  row.appendChild(name);
  const pick=document.createElement('button');pick.type='button';pick.textContent='연결';
  pick.onclick=()=>{note('연결 중… '+(d.name||d.address));window.MyAI?.glassesConnect?.(d.address,d.service||'')};
  row.appendChild(pick);
  box.appendChild(row);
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
  '<button type="button" id="gl-list-btn">안경 파일 목록</button>'+
  '<label>안경 Wi-Fi 이름<input id="gl-ssid" placeholder="안경이 알려준 이름"></label>'+
  '<label>비밀번호(없으면 비움)<input id="gl-pass" placeholder="핫스팟 비밀번호"></label>'+
  '<button type="button" id="gl-join">안경 Wi-Fi 연결</button>'+
  '<small id="gl-note"></small><div id="gl-list"></div></div>');
 q('#gl-scan').onclick=()=>{
  if(!window.MyAI?.glassesScan){note('안경 연결은 휴대폰 앱에서만 됩니다');return}
  note('안경 검색 중 · 10초');window.MyAI.glassesScan();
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
 devices(json){try{rows=JSON.parse(json||'[]')}catch{rows=[]}render();note(rows.length?'발견 '+rows.length+'개 · 연결할 기기를 고르세요.':'검색 결과가 없습니다. 안경을 켜고 다시 검색하세요.')},
 files(json){try{files=JSON.parse(json||'[]')}catch{files=[]}render();note(files.length?'안경 파일 '+files.length+'개':'안경에 저장된 파일이 없습니다')},
 mount
};
})();
