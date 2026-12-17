'use strict';
// 사진 한 장 촬영. 브라우저가 보는 카메라면 무엇이든 쓴다(노트북 웹캠, Windows에 연결한 휴대폰 등).
// 제품명으로 고르지 않는다. 안경 카메라도 나중에 같은 capture() 계약으로 붙인다.
(()=>{
const KEY='glasses.cam.v1',q=s=>document.querySelector(s);
let on=false,id='',label='',last='';
try{const s=JSON.parse(localStorage.getItem(KEY));if(s){on=!!s.on;id=typeof s.id==='string'?s.id:'';label=typeof s.label==='string'?s.label:''}}catch{}
function save(){try{localStorage.setItem(KEY,JSON.stringify({on,id,label}))}catch{}}
function note(text){const el=q('#cam-note');if(el)el.textContent=text}
function show(){
 q('#cam-shot')?.remove();let img=null;
 const anchor=q('#cam-note')||q('#answer');
 if(!last||!anchor){img?.remove();return}
 if(!img){img=document.createElement('img');img.id='cam-shot';img.alt='방금 찍은 사진';img.style.cssText='display:block;width:100%;border-radius:14px;margin-bottom:10px';if(anchor.id==='cam-note')anchor.after(img);else(anchor.querySelector('p')||anchor.lastChild).before(img)}
 img.src=last;
}
function cameraReady(ask){
 if(!window.MyAI?.snapshot||JSON.parse(MyAI.snapshot()).cameraPermission!==false)return true;
 if(ask)MyAI.post(JSON.stringify({action:'cameraPermission'}));
 note('현재 앱의 카메라 권한을 허용한 후 다시 눌러 주세요.');
 return false;
}
async function capture(force=false){
 if(!on&&!force)throw Error('카메라 사용이 꺼져 있습니다');
 if(!cameraReady(force))throw Error('이 앱의 카메라 권한을 허용하세요');
 if(!navigator.mediaDevices?.getUserMedia)throw Error('이 브라우저에서 카메라를 쓸 수 없습니다');
 if(isRecording()&&recStream){
  const pv=q('#cam-preview');
  await new Promise(done=>setTimeout(done,300));
  return shoot(pv,pv?.videoWidth||0,pv?.videoHeight||0,recStream.getVideoTracks()[0]?.label);
 }
 const video={width:{ideal:1280},height:{ideal:720}};
 if(id)video.deviceId={exact:id};else if(window.MyAI)video.facingMode={ideal:'environment'};
 let stream;
 try{stream=await navigator.mediaDevices.getUserMedia({video})}
 catch(e){const alt=window.Roles?.backupCam?.();if(e.name!=='NotAllowedError'&&alt&&alt!==id){try{stream=await navigator.mediaDevices.getUserMedia({video:Object.assign({},video,{deviceId:{exact:alt}})})}catch{}}if(!stream)throw Error(e.name==='NotAllowedError'?'카메라 권한이 없습니다':'선택한 카메라를 열지 못했습니다')}
 try{
  const track=stream.getVideoTracks()[0];
  await new Promise(done=>setTimeout(done,700)); // 밝기가 맞을 때까지 잠깐 기다린다.
  let frame,w,h;
  if(window.ImageCapture&&!window.MyAI){frame=await new ImageCapture(track).grabFrame();w=frame.width;h=frame.height}
  else{
   frame=document.createElement('video');frame.muted=true;frame.srcObject=stream;
   await frame.play();w=frame.videoWidth;h=frame.videoHeight;
  }
  return shoot(frame,w,h,track.label);
 }finally{stream.getTracks().forEach(t=>t.stop())}
}
// 녹화 중에는 카메라를 새로 열지 않고 녹화 중인 화면에서 한 장을 뜯어 쓴다(휴대폰은 카메라를 두 번 열 수 없다).
async function shoot(frame,w,h,labelText){
 if(!w||!h)throw Error('카메라 화면을 받지 못했습니다');
 const scale=Math.min(1,1024/Math.max(w,h)),canvas=document.createElement('canvas');
 canvas.width=Math.round(w*scale);canvas.height=Math.round(h*scale);
 canvas.getContext('2d').drawImage(frame,0,0,canvas.width,canvas.height);
 last=canvas.toDataURL('image/jpeg',0.8);window.Usage?.photo();show();{const im=q('#cam-shot');if(im)im.onload=()=>q('#answer')?.scrollIntoView({block:'nearest'})}
 note('촬영 '+new Date().toLocaleTimeString('ko-KR')+' · '+canvas.width+'×'+canvas.height+' · '+(labelText||'카메라'));
 return {mimeType:'image/jpeg',data:last.slice(last.indexOf(',')+1)};
}
async function list(ask){
 const box=q('#cam-input');if(!box)return;
 try{
  if(!cameraReady(ask))return;
  if(ask){const s=await navigator.mediaDevices.getUserMedia({video:true});s.getTracks().forEach(t=>t.stop())}
  const cams=(await navigator.mediaDevices.enumerateDevices()).filter(d=>d.kind==='videoinput'&&d.deviceId);
  if(!box.isConnected)return;
  box.replaceChildren(new Option('기본 카메라',''));
  for(const d of cams)box.add(new Option(d.label||'카메라 '+box.length,d.deviceId));
  if(id&&!cams.some(d=>d.deviceId===id))box.add(new Option((label||'선택한 카메라')+' · 연결 안 됨',id));
  box.value=id;
  if(ask)note(cams.length?'카메라 '+cams.length+'개 · 쓸 카메라를 고르세요.':'카메라를 찾지 못했습니다.'+(window.MyAI?' (권한 승인 확인)':''));
 }catch(e){if(ask)note(e.name==='NotAllowedError'?'이 앱의 카메라 권한과 휴대폰 카메라 접근 설정을 확인하세요.':'카메라 실패 · '+e.name);console.error('camera',e.name)}
}
// ── 영상 녹화(MediaRecorder). 카메라 고르기(id)와 같은 카메라를 쓰고, 촬영(capture)과 달리 스트림을 유지한다.
let rec=null,recStream=null,recChunks=[],recStart=0,recTick=null;
function recNote(t){const el=q('#rec-note');if(el)el.textContent=t}
function isRecording(){return !!rec&&rec.state==='recording'}
function recTime(){return isRecording()?Date.now()-recStart:0}
function pickMime(){
 if(!window.MediaRecorder)return '';
 // 휴대폰 갤러리에서 바로 재생되도록 앱(WebView)에서는 mp4를 먼저 찾는다.
 const list=window.MyAI?['video/mp4','video/webm;codecs=vp9,opus','video/webm;codecs=vp8,opus','video/webm']
                       :['video/webm;codecs=vp9,opus','video/webm;codecs=vp8,opus','video/webm','video/mp4'];
 for(const m of list)if(MediaRecorder.isTypeSupported(m))return m;
 return '';
}
function previewVideo(){
 let v=q('#cam-preview');
 if(!v){
  v=document.createElement('video');v.id='cam-preview';v.muted=true;v.playsInline=true;v.autoplay=true;
  v.style.cssText='display:none;width:100%;border-radius:14px;margin:8px 0;background:#000';
  (q('#rec-note')||q('#cam-note'))?.before(v);
 }
 return v;
}
async function startRecord(){
 if(rec)throw Error('이미 녹화 중입니다');
 if(!window.MediaRecorder)throw Error('이 브라우저에서 녹화를 쓸 수 없습니다');
 if(!cameraReady(true))throw Error('이 앱의 카메라 권한을 허용하세요');
 const video={width:{ideal:1280},height:{ideal:720}};
 if(id)video.deviceId={exact:id};else if(window.MyAI)video.facingMode={ideal:'environment'};
 try{recStream=await navigator.mediaDevices.getUserMedia({video,audio:true})}
 catch(e){
  if(e.name==='NotAllowedError')throw Error('카메라·마이크 권한을 허용하세요');
  recStream=await navigator.mediaDevices.getUserMedia({video,audio:false});
  recNote('마이크를 쓰지 못해 영상만 녹화합니다');
 }
 const pv=previewVideo();pv.srcObject=recStream;pv.style.display='block';pv.play?.().catch(()=>{});
 const mimeType=pickMime();
 rec=mimeType?new MediaRecorder(recStream,{mimeType}):new MediaRecorder(recStream);
 recChunks=[];
 rec.ondataavailable=e=>{if(e.data&&e.data.size>0)recChunks.push(e.data)};
 recStart=Date.now();
 rec.start(1000);
 return {mimeType:rec.mimeType||mimeType||'video/webm'};
}
function stopRecord(){
 return new Promise(resolve=>{
  if(!rec||rec.state==='inactive'){resolve(null);return}
  rec.onstop=()=>{
   const type=rec.mimeType||'video/webm';
   const blob=new Blob(recChunks,{type});
   const ext=type.includes('mp4')?'mp4':'webm';
   const name='mama-rec-'+new Date().toISOString().replace(/[:.]/g,'-').slice(0,19)+'.'+ext;
   const ms=Date.now()-recStart;
   recStream?.getTracks().forEach(t=>t.stop());
   const pv=q('#cam-preview');if(pv){pv.srcObject=null;pv.style.display='none'}
   rec=null;recStream=null;recChunks=[];
   resolve({blob,name,durationMs:ms});
  };
  rec.stop();
 });
}
function blobBase64(blob){
 return new Promise((ok,no)=>{const fr=new FileReader();fr.onload=()=>{const s=String(fr.result||'');ok(s.slice(s.indexOf(',')+1))};fr.onerror=()=>no(Error('녹화 파일을 읽지 못했습니다'));fr.readAsDataURL(blob)});
}
async function saveRecording(result){
 if(!result||!result.blob)return '';
 if(window.MyAI?.saveVideoBegin){ // 휴대폰 앱(WebView)은 갤러리 Movies/MaMa-AI 로 저장한다.
  const mime=result.blob.type||'video/mp4';
  const open=String(window.MyAI.saveVideoBegin(result.name,mime)||'');
  if(open)return open;
  const buf=new Uint8Array(await result.blob.arrayBuffer()),CH=128*1024;
  for(let i=0;i<buf.length;i+=CH){
   const part=buf.subarray(i,i+CH);
   let bin='';for(let j=0;j<part.length;j+=4096)bin+=String.fromCharCode.apply(null,part.subarray(j,j+4096));
   window.MyAI.saveVideoChunk(btoa(bin));
  }
  return String(window.MyAI.saveVideoEnd()||'');
 }
 if(window.MyAI?.saveVideo){
  const where=window.MyAI.saveVideo(result.name,result.blob.type||'video/mp4',await blobBase64(result.blob));
  return String(where||'');
 }
 const url=URL.createObjectURL(result.blob);
 const a=document.createElement('a');a.href=url;a.download=result.name;
 document.body.appendChild(a);a.click();a.remove();
 setTimeout(()=>URL.revokeObjectURL(url),5000);
 return result.name;
}
function mount(host){
 if(!host||q('#cam-row'))return;
 host.insertAdjacentHTML('beforeend','<label id="cam-row"><input id="cam-on" type="checkbox">카메라 사용 · 물어보면 사진 한 장 촬영</label><label>카메라<select id="cam-input"><option value="">기본 카메라</option></select></label><button type="button" id="cam-list">카메라 목록</button><button type="button" id="cam-test">시험 촬영</button><label>영상 녹화 · 위에서 고른 카메라로 소리와 함께 저장</label><button type="button" id="cam-rec">● 녹화 시작</button><small id="cam-note"></small><small id="rec-note"></small>');
 const toggle=q('#cam-on'),box=q('#cam-input');
 toggle.checked=on;
 toggle.onchange=async()=>{
  if(toggle.checked&&!confirm('Live 대화 중 보이는 것을 물으면 사진 한 장을 찍어 Gemini로 보냅니다. 보낸 사진은 화면에 표시하고 저장하지 않습니다. 다음 대화부터 적용됩니다. 켤까요?')){toggle.checked=false;return}
  on=toggle.checked;save();
  if(on)await list(true);else note('카메라 사용 꺼짐 · 다음 대화부터 적용');
 };
 box.onchange=()=>{id=box.value;label=id?box.selectedOptions[0]?.textContent||'':'';save()};
 q('#cam-list').onclick=()=>list(true);
 q('#cam-test').onclick=async()=>{note('촬영 중…');try{await capture(true)}catch(e){note(e.message)}};
 q('#cam-rec').onclick=async()=>{
  const btn=q('#cam-rec');
  if(isRecording()){
   clearInterval(recTick);recTick=null;btn.textContent='● 녹화 시작';
   const r=await stopRecord();
   if(!r){recNote('녹화 결과를 받지 못했습니다');return}
   saveRecording(r).then(where=>{
    const s=Math.round(r.durationMs/1000);
    recNote((where?'녹화 저장 · ':'녹화 저장 위치를 확인하지 못했습니다 · ')+Math.floor(s/60)+'분 '+(s%60)+'초 · '+where);
   }).catch(e=>recNote('녹화 저장 실패 · '+e.message));
   return;
  }
  try{
   recNote('녹화 준비 중…');
   await startRecord();
   btn.textContent='⏹ 녹화 중지';
   recTick=setInterval(()=>{const s=Math.floor(recTime()/1000);recNote('녹화 중 '+String(Math.floor(s/60)).padStart(2,'0')+':'+String(s%60).padStart(2,'0'))},500);
  }catch(e){recNote('녹화 실패 · '+e.message)}
 };
 list(false);
}
window.Cam={enabled:()=>on,capture,mount,show,startRecord,stopRecord,saveRecording,isRecording,elapsed:recTime,current:()=>({id,label}),pick(newId,newLabel){id=newId||'';label=id?newLabel||'':'';save();const b=q('#cam-input');if(b&&Array.from(b.options).some(o=>o.value===id))b.value=id}};
})();