'use strict';
const Toolbox=(()=>{
 const key='glasses.memory.v1';
 const groups=[
  ['내 기억',10,'물건 위치 · 주차 · 메모'],
  ['생활 도우미',5,'사물 · 글자 · 식재료',[
   ['사물 설명','이 사진에 보이는 물건과 쓰임을 설명해 줘.'],
   ['글자 읽기','사진에서 읽히는 글자를 순서대로 옮겨 줘. 불확실한 곳은 표시해 줘.'],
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
  ['장치 진단',1,'연결 · 배터리 · 실측 정보']
 ];
 function home(compact=false){
  return (compact?'':'<h2>기능 모음</h2>')+'<section class="shelf">'+groups.map(([name,i,desc],n)=>
   compact&&n===0?'':'<button data-group="'+n+'">'+icon(i)+'<span>'+name+'<small>'+desc+'</small></span></button>').join('')+'</section>';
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
  if(n===4){
   if(Phone){
    for(const [label,action] of [['앱과 전화 별칭 · 질문 공유','shortcuts'],['번역과 메시지 초안','writing']]){
     const button=document.createElement('button');button.textContent=label;button.onclick=()=>Phone.action(action);box.append(button);
    }
    return;
   }
   box.insertAdjacentHTML('beforeend','<article>Android 앱에서 전화 별칭과 앱을 등록하고 질문을 공유할 수 있습니다.</article><small>준비 중 · 알림 읽기, 일정, 타이머, 음악, 메시지, 스마트홈, PC 제어</small>');return;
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
   const b=document.createElement('button');b.innerHTML=icon(2)+'동시통역<small>양방향 · 상대 언어와 대화</small>';box.append(b);
   b.onclick=()=>{
    const lang=(prompt('상대 언어를 입력하세요. 예) 영어, 일본어','영어')||'').trim();if(!lang)return;
    if(Phone)return Phone.send('voice',{camera:false,question:lang+' 통역 시작해 줘'});
    alert('동시통역은 휴대폰 음성(Live)에서 시작합니다. 휴대폰에서 이 버튼을 누르면 '+lang+' 통역이 바로 시작됩니다.');
   };
   box.insertAdjacentHTML('beforeend','<small>동시통역 · 상대 언어를 정하면 한국어와 그 언어를 서로 번역합니다. 휴대폰에서 시작합니다. 준비 중 · 실시간 자막, 회의 녹음</small>');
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
 return {home,open,saveDevice,memoryCommand};
})();
