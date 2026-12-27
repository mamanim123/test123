'use strict';
const Toolbox=(()=>{
 const key='glasses.memory.v1';
 const groups=[
  ['내 기억',10,'물건 위치 · 주차 · 메모'],
  ['생활 도우미',5,'사물 · 글자 · 식재료',[
   ['사물 설명','이 사진에 보이는 물건과 쓰임을 설명해 줘.'],
   ['글자 읽기','사진에서 읽히는 글자를 순서대로 옮겨 줘. 불확실한 곳은 표시해 줘.'],
   ['표지판·메뉴판 핵심','보이는 표지판·메뉴판의 핵심 내용, 가격, 주의사항만 짧게 한국어로 읽어 줘. 흐린 글자는 추측하지 마.'],
   ['제품 확인','사진에서 확인되는 제품명과 모델 표기만 알려 줘.'],
   ['식재료로 요리','보이는 식재료로 가능한 요리와 추가 재료를 알려 줘.']]],
  ['작업 도우미',8,'부품 · 설명서 · 보고서',[
   ['부품 표기','보이는 전자 부품 표기와 확인이 필요한 부분을 구분해 줘.'],
   ['설명서 읽기','사진 속 설명서를 읽고 작업 순서대로 요약해 줘.'],
   ['조립 과정 기록','이 사진에 보이는 조립 상태를 작업 일지로 정리해 줘.'],
   ['작업 보고서','다음 메모를 작업 내용, 문제, 다음 단계로 정리해 줘. ',true]]],
  ['번역과 회의',6,'번역 · 자막 · 회의 요약',[
   ['사진 번역','사진 속 문장을 원문과 한국어 번역으로 정리해 줘.','shot'],
   ['문장 번역','아래 문장을 자연스러운 한국어로 번역해 줘. ',true],
   ['회의록 정리','회의 메모에서 결정 사항과 담당자, 기한을 정리해 줘. 없는 정보는 미정으로 남겨 줘. ',true]]],
  ['휴대폰과 PC',3,'전화 · 공유 · 자동화'],
  ['장치 진단',1,'연결 · 배터리 · 실측 정보'],
  ['여행 도우미',5,'지도 · 환율 · 메뉴판 · 영수증',[
   ['간판 번역','간판 원문과 한국어 뜻, 영업시간을 보이는 범위에서 알려 주세요. 흐린 글자는 추측하지 마세요.'],
   ['메뉴판 추천','메뉴 이름과 가격을 번역하고 추천 두 가지를 골라 주세요. 재료는 명시된 것과 확인이 필요한 것을 구분하세요.'],
   ['영수증 확인','개인정보와 카드번호는 제외하고 통화, 품목, 세금, 할인과 최종 결제액을 확인하세요. 합계가 맞지 않으면 표시하세요.'],
   ['시장 가격 확인','가격표에서 통화, 단위, 무게와 총액을 구분하고 확인 가능한 단가로 검산하세요. 시세나 부당 청구 여부를 단정하지 마세요.'],
   ['전시 해설','안내문을 번역하고 전시품을 쉽게 설명하세요. 사진에서 확인한 사실과 배경 지식을 구분하세요.'],
   ['주문 통역','다음 주문과 제외할 재료를 현지어와 한국어로 함께 적어 주세요. 언어와 주문: ',true],
   ['다음 코스','방문한 곳은 제외하고 다음 코스를 추천하세요. 확인하지 못한 영업시간은 미확인으로 표시하세요. 지역, 방문한 곳, 취향: ',true]]]
 ];
 function home(compact=false){
  return (compact?'':'<h2>기능 모음</h2>')+'<section class="shelf">'+groups.map(([name,i,desc],n)=>
   compact&&n===0?'':'<button data-group="'+n+'">'+icon(i)+'<span>'+name+'<small>'+desc+'</small></span></button>').join('')+'</section>';
 }
 // 통역 목소리 고정 · 전용 번역 모델은 보이스를 지정하지 않으면 턴마다 바뀐다.
 const voiceKey='glasses.voice.v1';
 const VOICES={Puck:{label:'남성'},Kore:{label:'여성'}};
 function translateVoice(){
  try{const v=localStorage.getItem(voiceKey);return VOICES[v]?v:'Puck'}catch{return 'Puck'}
 }
 function notes(){if(Phone)return JSON.parse(MyAI.notes());return JSON.parse(localStorage.getItem(key)||'[]')}
 function write(rows){localStorage.setItem(key,JSON.stringify(rows))}
 function memoryCommand(q){
  try{
   if(Phone)return MyAI.memory(q);
   const save=q.match(/^기억해\s+(.+)/);
   if(save){write([{id:crypto.randomUUID(),date:Date.now(),text:save[1]},...notes()]);return '이 브라우저에 기억했어요.'}
   if(q.startsWith('기억 검색 '))return notes().find(n=>n.text.includes(q.slice(6).trim()))?.text||'기억을 찾지 못했어요.';
  }catch{return '브라우저 저장소를 확인하세요.'}
  return '';
 }
 function memory(){
  const box=$('#tools');
  box.insertAdjacentHTML('beforeend',(Phone?'<small>이 휴대폰에만 저장됩니다.</small>':'<small>이 브라우저에만 저장됩니다. 사이트 데이터를 지우면 함께 삭제됩니다.</small>')+'<textarea id="memo" maxlength="4000" placeholder="예) 주차 위치는 지하 2층 B12"></textarea><button id="remember">기억하기</button><input id="lookup" type="search" placeholder="기억 검색" aria-label="기억 검색"><div id="entries"></div>');
  const list=()=>{
   try{
    const items=notes().filter(n=>n.text.toLowerCase().includes($('#lookup').value.trim().toLowerCase()));
    $('#entries').innerHTML=items.map(n=>'<article><small>'+new Date(n.date).toLocaleString('ko-KR')+'</small><p>'+escapeText(n.text)+'</p><button data-delete="'+escapeText(n.id)+'">삭제</button></article>').join('')||'<small>저장된 결과가 없습니다.</small>';
   }catch{$('#entries').textContent='브라우저 저장소를 확인하세요.'}
  };
  $('#remember').onclick=()=>{
   const text=$('#memo').value.trim();if(!text)return;
   const msg=memoryCommand('기억해 '+text.replaceAll('\n',' '));
   if(!msg.includes('기억했어요'))return alert(msg);
   $('#memo').value=$('#lookup').value='';list();
  };
  $('#lookup').oninput=list;
  $('#entries').onclick=e=>{
   const id=e.target.dataset.delete;if(!id||!confirm('이 기억을 삭제할까요?'))return;
   if(Phone)MyAI.forget(id);else write(notes().filter(n=>n.id!==id));list();
  };list();
 }
 function open(n){
  if(n===5){page=1;render();checkLink();return}
  const [name,,,items]=groups[n];
  $('main').innerHTML='<section id="tools"><button id="back">‹ 홈</button><h2>'+name+'</h2></section>';
  const box=$('#tools');box.onclick=e=>e.stopPropagation();
  $('#back').onclick=render;
  if(n===0)return memory();
  if(n===6)Travel.panel(box);
  if(n===4){
   if(Phone){
    for(const [label,action] of [['앱과 전화 별칭 · 질문 공유','shortcuts'],['번역과 메시지 초안','writing']]){
     const button=document.createElement('button');button.textContent=label;button.onclick=()=>Phone.action(action);box.append(button);
    }
    return;
   }
   box.insertAdjacentHTML('beforeend','<article>Android 앱에서 전화 별칭과 앱을 등록하고 질문을 공유할 수 있습니다.</article><small>준비 중 · 알림 읽기, 일정, 타이머, 음악, 메시지, 스마트홈, PC 제어</small>');return;
  }
  if(n===3){
   const hub=document.createElement('div');hub.className='tr-hub';
   const vInfo=()=>VOICES[translateVoice()];
   hub.innerHTML=`
    <div class="tr-grid">
     <button type="button" class="tr-card tr-hero listen" data-tr="listen">
      <span class="tr-ic">🎧</span>
      <strong>외국어 실시간 듣기</strong>
      <small>주변 외국어 · TV · 강연을 계속 한글 음성·자막으로 통역</small>
      <span class="tr-badge">자동 감지 → 한국어</span>
     </button>
     <button type="button" class="tr-card tr-hero bidi" data-tr="bidi">
      <span class="tr-ic">🤝</span>
      <strong>1:1 양방향 통역</strong>
      <small>대면 분할 · 180° 화면 반전으로 외국인 바로 대화</small>
      <span class="tr-badge">한국어 ↔ 12개 언어+</span>
     </button>
    </div>
    <div class="tr-sub-card">
     <div class="tr-sub-head"><span>📷 사진 · 간판 · 메뉴판 번역</span><small>글자 인식 + 한글 번역</small></div>
     <div class="tr-sub-actions">
      <button type="button" class="tr-btn primary" data-tr="shot">지금 찍어서 번역</button>
      ${Phone?'<button type="button" class="tr-btn" data-tr="album">앨범에서 고르기</button>':''}
     </div>
    </div>
    <div class="tr-sub-card">
     <div class="tr-sub-head"><span>✍️ 문장 번역</span><small>직접 입력해 자연스럽게 번역</small></div>
     <div class="tr-sub-actions">
      <button type="button" class="tr-btn" data-tr="text">문장 입력하기</button>
      <button type="button" class="tr-btn" data-tr="voice" id="tr-voice-btn">🎙 통역 목소리 · ${vInfo().label}</button>
     </div>
    </div>
    <p class="tr-foot">자동 감지로 영어·일본어·중국어·베트남어·태국어·스페인어·프랑스어·독일어·러시아어 등 주요 외국어를 지원합니다.</p>`;
   box.append(hub);
   const shotPrompt=items[0]?.[1]||'사진 속 문장을 원문과 한국어 번역으로 정리해 줘.';
   const textPrompt=items[1]?.[1]||'아래 문장을 자연스러운 한국어로 번역해 줘. ';
   hub.onclick=async(e)=>{
    const btn=e.target.closest('[data-tr]');if(!btn)return;
    const act=btn.dataset.tr;
    if(act==='listen'){
     box.closest('dialog')?.close?.();
     if(window.Interpreter?.open)return window.Interpreter.open('listen','chat');
     if(Phone)return Phone.send('voice',{camera:false,question:'',interpreter:'자동 감지',voice:translateVoice()});
     alert('실시간 듣기 통역은 Android 앱에서 시작합니다.');return;
    }
    if(act==='bidi'){
     box.closest('dialog')?.close?.();
     if(window.Interpreter?.open)return window.Interpreter.open('bidi','split');
     if(Phone)return Phone.send('voice',{camera:false,question:'',interpreter:'bidi:auto',voice:translateVoice()});
     alert('양방향 동시통역은 Android 앱에서 시작합니다.');return;
    }
    if(act==='shot'){
     const provider=picker.selectedIndex;btn.disabled=true;
     try{
      const shot=await Cam.capture(!!Phone);
      if(!box.isConnected)return;
      if(Phone){page=2;render();Phone.send('photoAsk',{prompt:shotPrompt,image:shot.data});return}
      if(!window.aiReady?.(provider)||provider>1)return alert('설정에서 Gemini 또는 GPT를 연결하세요.');
      page=2;render();Cam.show();await window.askAI(shotPrompt,'data:'+(shot.mimeType||'image/jpeg')+';base64,'+shot.data);
     }catch(err){alert(err.message)}finally{btn.disabled=false}
     return;
    }
    if(act==='album'){if(Phone)Phone.send('selectPhoto',{prompt:shotPrompt});return}
    if(act==='text'){page=2;render();$('#ask input').value=textPrompt;$('#ask input').focus();return}
    if(act==='voice'){
     try{localStorage.setItem(voiceKey,translateVoice()==='Puck'?'Kore':'Puck')}catch{}
     const vb=hub.querySelector('#tr-voice-btn');if(vb)vb.textContent='🎙 통역 목소리 · '+vInfo().label;
     return;
    }
   };
   return;
  }
  if(Phone)box.insertAdjacentHTML('beforeend','<small>사진을 선택하고 전송을 확인하세요. 글 기능은 대화창에 초안을 엽니다.</small>');
  else box.insertAdjacentHTML('beforeend','<small>카메라 기능은 확인 후 선택한 AI로 사진 한 장을 전송합니다. 글 기능은 대화창에 초안을 엽니다.</small>');
  for(const [label,prompt,typed] of items){
   // 사진 번역은 '지금 찍기'가 기본이고 앨범은 보조 버튼이다.
   if(typed==='shot'){
    const cam=document.createElement('button');cam.innerHTML=icon(5)+label+'<small>지금 찍어서 번역</small>';box.append(cam);
    cam.onclick=async()=>{
     const provider=picker.selectedIndex;
     cam.disabled=true;
     try{
      const shot=await Cam.capture(!!Phone);
      if(!box.isConnected)return;
      if(Phone){page=2;render();Phone.send('photoAsk',{prompt,image:shot.data});return}
      if(!window.aiReady?.(provider)||provider>1)return alert('설정에서 Gemini 또는 GPT를 연결하세요.');
      page=2;render();Cam.show();await window.askAI(prompt,'data:'+(shot.mimeType||'image/jpeg')+';base64,'+shot.data);
     }catch(err){alert(err.message)}finally{cam.disabled=false}
    };
    if(Phone){
     const album=document.createElement('button');album.innerHTML=icon(5)+'앨범에서 고르기<small>저장된 사진 번역</small>';box.append(album);
     album.onclick=()=>Phone.send('selectPhoto',{prompt});
    }
    continue;
   }
   const b=document.createElement('button');b.innerHTML=icon(typed?6:5)+label+'<small>'+(typed?'글 작성':'사진')+'</small>';box.append(b);
   b.onclick=async()=>{
    if(typed){page=2;render();$('#ask input').value=prompt;$('#ask input').focus();return}
    if(Phone)return Phone.send('selectPhoto',{prompt});
    if(!window.aiReady?.(picker.selectedIndex)||picker.selectedIndex>1)return alert('설정에서 Gemini 또는 GPT를 연결하세요.');
    if(!Cam.enabled())return alert('설정에서 카메라 사용을 켜세요.');
    const provider=picker.selectedIndex;
    if(!confirm('선택한 카메라 또는 예비 카메라로 촬영한 사진을 '+picker.value+'에 보낼까요?'))return;
    b.disabled=true;
    try{
     const shot=await Cam.capture();
     if(!box.isConnected||provider!==picker.selectedIndex)return;
     page=2;render();Cam.show();await window.askAI(prompt,'data:image/jpeg;base64,'+shot.data);
    }catch(err){alert(err.message)}finally{b.disabled=false}
   };
  }
  if(n===3){
   const b=document.createElement('button');b.innerHTML=icon(2)+'동시통역<small>양방향 대화 · 자동 언어 감지</small>';box.append(b);
   b.onclick=()=>{
    box.closest('dialog')?.close?.();
    if(window.Interpreter?.open)return window.Interpreter.open();
    if(Phone)return Phone.send('voice',{camera:false,question:'',interpreter:'bidi:auto',voice:translateVoice()});
    alert('동시통역은 휴대폰 음성(Live)에서 시작합니다.');
   };
   const t=document.createElement('button');
   const label=()=>t.innerHTML='통역 목소리<small>'+VOICES[translateVoice()].label+' · 눌러서 바꾸기</small>';
   t.onclick=()=>{try{localStorage.setItem(voiceKey,translateVoice()==='Puck'?'Kore':'Puck')}catch{}label()};
   label();box.append(t);
   box.insertAdjacentHTML('beforeend','<small>동시통역 · 상대 언어를 자동으로 알아내 한국어로 번역합니다. 휴대폰에서 시작합니다. 목소리는 남성/여성 중 고정할 수 있습니다. 준비 중 · 실시간 자막, 회의 녹음</small>');
  }
 }
 async function saveDevice(){
  try{
   const r=await fetch('/services').then(x=>x.json());
   if(!r.connected||r.address!==bleAddress)return alert('BLE 연결을 확인하세요.');
   const id=prompt('프로필 ID · 영문 소문자, 숫자, 붙임표만 사용');if(!id)return;
   const ad=r.advertisement||{};
   const profile={id,label:r.info?.name||bleName()||id,adapter:'standard',
    match:{serviceUuids:(ad.serviceUuids||[]).filter(u=>!/^000018[0-9a-f]{2}-0000-1000-8000-00805f9b34fb$/i.test(u)),
      manufacturerId:ad.manufacturerIds?.length===1?ad.manufacturerIds[0]:null,namePattern:''},
    features:Object.fromEntries(['audio','battery','photo','button','video'].map(k=>[k,'unknown'])),
    evidence:{},note:'연결 시 관측한 GATT 서비스 · '+r.services.map(s=>s.uuid).join(', ')};
   const result=await fetch('/profiles/save',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify(profile)}).then(x=>x.json());
   alert(result.ok?'초안을 저장했습니다. 모든 기능은 미확인입니다.':result.error||'저장 실패');
  }catch{alert('브리지 연결을 확인하세요.')}
 }
 function rememberPhoto(summary,label=''){
  const body=String(summary||'').trim().replace(/\s+/g,' ');
  if(!body)return '저장할 사진 설명이 없어요.';
  const stamp=new Date().toLocaleString('ko-KR');
  const tag=label?`[${label}] `:'[사진 기억] ';
  return memoryCommand(`기억해 ${tag}${stamp} ${body}`.slice(0,3900));
 }
 return {home,open,saveDevice,memoryCommand,rememberPhoto};
})();

const Travel=(()=>{
 const declarations=[
  {name:'convert_currency',description:'외화를 원화로 계산. 통화가 불분명하면 먼저 질문.',parameters:{type:'OBJECT',properties:{amount:{type:'NUMBER'},currency:{type:'STRING',description:'ISO 통화 코드'}},required:['amount','currency']}},
  {name:'get_location',description:'현재 위치나 주변 검색을 명시적으로 요청한 경우에만 위치 승인 요청'}
 ];
 function position(){
  return new Promise((resolve,reject)=>{
   const fail=()=>reject(Error('위치 확인 실패 · 지역명을 입력하세요.'));
   if(window.MyAI?.trip){
    if(window.tripReply)return fail();
    const timer=setTimeout(()=>window.tripReply?.(''),15000);
    window.tripReply=s=>{clearTimeout(timer);delete window.tripReply;if(!s)return fail();const [lat,lon]=s.split(',').map(Number);resolve({lat,lon,approximate:true});};
    window.MyAI.trip('location','');return;
   }
   if(!navigator.geolocation)return fail();
   navigator.geolocation.getCurrentPosition(({coords:c})=>resolve({lat:+c.latitude.toFixed(3),lon:+c.longitude.toFixed(3),accuracyMeters:Math.ceil(c.accuracy)}),fail,{timeout:8000,maximumAge:30000});
  });
 }
 async function convert(amount,currency,manual){
  const code=String(currency||'').trim().toUpperCase();
  if(!/^[A-Z]{3}$/.test(code)||!Number.isFinite(amount)||amount<=0)throw Error('금액과 통화 코드를 확인하세요.');
  let rate=Number(manual),source='직접 입력';
  if(!manual){
   const r=await fetch('https://open.er-api.com/v6/latest/USD',{credentials:'omit',referrerPolicy:'no-referrer',signal:AbortSignal.timeout(8000)});
   if(!r.ok)throw Error('환율 조회 실패');
   const data=await r.json();
   if(data.result!=='success'||!Number.isFinite(Date.parse(data.time_last_update_utc)))throw Error('환율 기준일 미확인');
   rate=data.rates?.KRW/data.rates?.[code];source='ExchangeRate-API · '+new Date(data.time_last_update_utc).toISOString();
  }
  const won=Math.round(amount*rate);
  if(!Number.isFinite(rate)||rate<=0||!Number.isSafeInteger(won))throw Error('환율 또는 금액을 확인하세요.');
  return {amount,currency:code,rate,won,source};
 }
 async function run({name,args={}}){
  try{
   if(name==='get_location'){
    if(!confirm('대략적인 위치를 이번 Live 대화의 AI에 보낼까요? 주변 검색에도 사용될 수 있습니다.'))return {error:'위치 공유 취소. 지역명을 물어보세요.'};
    return await position();
   }
   if(name==='convert_currency')return await convert(args.amount,args.currency);
   return {error:'알 수 없는 기능'};
  }catch(e){return {error:e.message||'조회 실패'};}
 }
 function panel(box){
  box.insertAdjacentHTML('beforeend',`<article><h3>주변 검색 · 길 찾기</h3>
   <input id="trip-area" aria-label="지역" placeholder="지역명 또는 현재 위치"><button id="trip-gps">현재 위치 채우기</button>
   <input id="trip-place" aria-label="검색어" placeholder="맛집, ATM 또는 목적지"><button id="trip-map">네이버 지도 검색</button>
   <small>지도 버튼을 누르면 입력한 지역과 검색어가 네이버 지도로 전달됩니다. 도보 안내는 Android에서 현재 위치를 출발지로 사용합니다.</small><p id="trip-status" role="status"></p></article>
   <article><h3>원화 환산</h3><input id="trip-sum" type="number" aria-label="외화 금액" placeholder="외화 금액"><input id="trip-code" aria-label="통화 코드" placeholder="KZT, USD, JPY" maxlength="3"><input id="trip-rate" type="number" aria-label="직접 환율" placeholder="선택: 외화 1단위당 원화"><button id="trip-convert">원화로 계산</button><small>환율을 비우면 <a href="https://www.exchangerate-api.com" target="_blank" rel="noopener noreferrer">ExchangeRate-API</a> 조회 · 수수료 제외</small><p id="trip-result" role="status"></p></article>`);
  const el=id=>box.querySelector('#trip-'+id),val=id=>el(id).value.trim();
  if(window.MyAI?.trip){
   const target=el('status').parentElement;
   const button=(title,fn)=>{const b=document.createElement('button');b.textContent=title;b.onclick=fn;target.append(b);};
   button('사진 OCR · 양방향 통역',()=>MyAI.trip('reader',''));
   button('현재 위치부터 도보 안내',()=>val('place')?MyAI.trip('walk',val('place')):el('status').textContent='목적지를 입력하세요.');
   button('택시 앱 선택',()=>MyAI.trip('taxi',''));
   button('음악 검색 재생',()=>{const q=prompt('곡명 또는 가수');if(q?.trim())MyAI.trip('music',q.trim());});
   button('방문 기록 저장',()=>{const place=val('place');if(place&&confirm(place+' 방문을 내 기억에 저장할까요?'))el('status').textContent=MyAI.memory('기억해 방문 '+new Date().toLocaleDateString()+' '+place);});
  }
  el('gps').onclick=async e=>{
   const b=e.currentTarget;b.disabled=true;el('status').textContent='위치 확인 중…';
   try{const p=await position();el('area').value=p.lat+','+p.lon;el('status').textContent='대략적인 위치입니다. 지도에서 확인하세요.';}
   catch(err){el('status').textContent=err.message;}finally{b.disabled=false;}
  };
  el('map').onclick=()=>{
   const area=val('area'),q=val('place');
   if(!q){el('status').textContent='검색어를 입력하세요.';return;}
   const term=[area,q].filter(Boolean).join(' ');
   if(window.MyAI?.trip)MyAI.trip('map',term);
   else window.open('https://map.naver.com/p/search/'+encodeURIComponent(term),'_blank','noopener,noreferrer');
  };
  el('convert').onclick=async e=>{
   const b=e.currentTarget,out=el('result');b.disabled=true;out.textContent='계산 중…';
   try{const r=await convert(Number(val('sum')),val('code'),val('rate'));out.textContent=`${r.amount} ${r.currency} ≈ ${r.won.toLocaleString('ko-KR')}원 · ${r.source}`;}
   catch(err){out.textContent='계산 실패 · 금액, 통화 코드를 확인하거나 환율을 직접 입력하세요.';}finally{b.disabled=false;}
  };
 }
 return {declarations,run,panel,convert};
})();
if(typeof window!=='undefined')window.MaMaTravel=Travel;
