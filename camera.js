'use strict';
// 사진 한 장 촬영. 브라우저가 보는 카메라면 무엇이든 쓴다(노트북 웹캠, Windows에 연결한 휴대폰 등).
// 제품명으로 고르지 않는다. 안경 카메라도 나중에 같은 capture() 계약으로 붙인다.
(()=>{
const KEY='glasses.cam.v1',q=s=>document.querySelector(s);
let on=false,id='',label='',last='';
try{const s=JSON.parse(localStorage.getItem(KEY));if(s){on=!!s.on;id=typeof s.id==='string'?s.id:'';label=typeof s.label==='string'?s.label:''}}catch{}
const glassesId='native:glasses';
const glasses=()=>id===glassesId;
const available=()=>typeof window.MyAI?.selectGlassesCamera==='function';
function syncCamera(){
 if(available())window.MyAI.selectGlassesCamera(glasses(),on);
}
function save(){try{localStorage.setItem(KEY,JSON.stringify({on,id,label}))}catch{}syncCamera()}
const requests=new Map();
function glassesPhoto(token,data,error){
 const request=requests.get(token);if(!request)return;
 requests.delete(token);clearTimeout(request.timer);
 if(!data||!glasses())request.reject(Error(error||'안경 카메라 선택을 확인하세요'));
 else request.resolve(data);
}
function captureGlasses(){
 return new Promise((resolve,reject)=>{
  if(requests.size)return reject(Error('안경 촬영이 이미 진행 중입니다'));
  if(!available())return reject(Error('안경 카메라에 연결해 주세요'));
  const token=crypto.randomUUID?.()||String(Date.now());
  const timer=setTimeout(()=>glassesPhoto(token,'','안경 사진 수신 시간 초과'),32000);
  requests.set(token,{resolve,reject,timer});
  try{window.MyAI.selectedGlassesPhoto(token)}catch(e){glassesPhoto(token,'',e.message)}
 });
}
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
 if(glasses()){
  const data=await captureGlasses();
  last='data:image/jpeg;base64,'+data;window.Usage?.photo();show();note('안경 사진 수신 완료');
  return {mimeType:'image/jpeg',data};
 }
 if(!cameraReady(force))throw Error('이 앱의 카메라 권한을 허용하세요');
 if(!navigator.mediaDevices?.getUserMedia)throw Error('이 브라우저에서 카메라를 쓸 수 없습니다');
 // 스트리밍 중이면 카메라를 새로 열지 않고 그 화면에서 한 장을 뜯는다(휴대폰은 카메라를 두 번 열 수 없다).
 if(isPreviewing()&&pvStream){
  const pv=liveVideo();
  await new Promise(done=>setTimeout(done,200));
  return shoot(pv,pv?.videoWidth||0,pv?.videoHeight||0,pvStream.getVideoTracks()[0]?.label);
 }
 if(isRecording()&&recStream){
  const pv=q('#cam-preview')||q('#cam-live');
  await new Promise(done=>setTimeout(done,300));
  return shoot(pv,pv?.videoWidth||0,pv?.videoHeight||0,recStream.getVideoTracks()[0]?.label);
 }
 let stream;
 try{stream=await openCam({width:{ideal:1280},height:{ideal:720}})}
 catch(e){throw Error(e.message==='카메라 권한을 허용하세요'?'카메라 권한이 없습니다':'선택한 카메라를 열지 못했습니다')}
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
// 스트리밍 중인 화면에서 지금 프레임 한 장을 뽑는다(Live 연속 영상 전송용). 화면·기록은 건드리지 않는다.
function frame(){
 if(glasses())return null;
 if(!pvStream)return null;
 const v=liveVideo(),w=v?.videoWidth||0,h=v?.videoHeight||0;
 if(!w||!h)return null;
 const scale=Math.min(1,1024/Math.max(w,h)),canvas=document.createElement('canvas');
 canvas.width=Math.round(w*scale);canvas.height=Math.round(h*scale);
 canvas.getContext('2d').drawImage(v,0,0,canvas.width,canvas.height);
 const url=canvas.toDataURL('image/jpeg',0.7);
 return {mimeType:'image/jpeg',data:url.slice(url.indexOf(',')+1),width:canvas.width,height:canvas.height};
}
// 카메라 이름을 한글로 바꾼다. "camera 2, facing back" → "후면 카메라 (2)"
function koLabel(raw,i){
 const s=String(raw||'').trim();
 const m=s.match(/facing\s*(front|back|external)/i),num=s.match(/(\d+)/);
 if(m){const side=m[1].toLowerCase()==='front'?'전면':m[1].toLowerCase()==='back'?'후면':'외부';return side+' 카메라'+(num?' ('+num[1]+')':'')}
 if(s&&!/^camera/i.test(s))return s;
 if(s&&num)return '카메라 '+num[1];
 return '카메라 '+(i+1);
}
// 카메라가 전면인지 후면인지(알 수 없으면 빈 값)
function faceOf(text){const s=String(text||'').toLowerCase();if(/facing\s*front|전면/.test(s))return 'front';if(/facing\s*back|후면/.test(s))return 'back';return ''}
// 고른 카메라를 저장한다(고르기 칸도 함께 맞춘다).
function pickCam(newId,newLabel){
 fbId='';
 if(glasses()&&newId!==glassesId&&glStream)stopPreview();
 const b=q('#cam-input');
 if(newId===glassesId&&isRecording()){
  if(b)b.value=id;note('녹화를 먼저 중지해 주세요');return false;
 }
 if(newId===glassesId){
  if(pvStream)stopPreview();
  on=true;const toggle=q('#cam-on');if(toggle)toggle.checked=true;
 }
 if(id!==newId){last='';q('#cam-shot')?.remove()}
 id=newId||'';label=id?newLabel||'':'';save();
 if(b&&Array.from(b.options).some(o=>o.value===id))b.value=id;
 return true;
}
// 전면↔후면을 번갈아 고른다.
async function toggleFace(){
 const cams=await cameras(false);
 const want=faceOf(label)==='front'?'back':'front';
 const hit=cams.find(c=>faceOf(c.raw||c.label)===want);
 if(!hit)throw Error((want==='front'?'전면':'후면')+' 카메라를 찾지 못했습니다');
 pickCam(hit.id,hit.label);
 return hit;
}
// 지금 이 기기에 붙어 있는 카메라 목록. ask=true 면 권한을 한 번 물어 이름까지 받아 온다.
let permProbed=false;
async function cameras(ask){
 const extra=available()?[{id:glassesId,label:'안경 카메라'}]:[];
 try{return [...extra,...await phoneCameras(ask&&!glasses())]}
 catch(e){if(extra.length)return extra;throw e}
}
async function phoneCameras(ask){
 if(!navigator.mediaDevices?.enumerateDevices)return [];
 if(!cameraReady(ask))return [];
 // 안드로이드 WebView는 권한을 받기 전에는 deviceId·이름이 비어 있다. 한 번 열어 주면 채워진다.
 if(ask&&!permProbed){
  try{const s=await navigator.mediaDevices.getUserMedia({video:true});s.getTracks().forEach(t=>t.stop());permProbed=true}
  catch(e){if(e.name==='NotAllowedError')throw Error('카메라 권한을 허용하세요')}
 }
 return dedupe((await navigator.mediaDevices.enumerateDevices()).filter(d=>d.kind==='videoinput'&&d.deviceId).map((d,i)=>({id:d.deviceId,label:koLabel(d.label,i),raw:d.label||''})));
}
// 같은 방향(전면/후면) 카메라가 여러 개 보고되면 하나만 남긴다. 지금 고른 카메라가 있으면 그것을 남긴다.
function dedupe(all){
 const out=[],seen={};
 for(const c of all){
  const f=faceOf(c.raw||c.label);
  if(!f){out.push(c);continue}
  if(!seen[f]){seen[f]=c;out.push(c);continue}
  if(c.id===id){const at=out.indexOf(seen[f]);seen[f]=c;if(at>=0)out[at]=c}
 }
 for(const c of out){const f=faceOf(c.raw||c.label);if(f&&seen[f]===c)c.label=(f==='front'?'전면':f==='back'?'후면':'외부')+' 카메라'}
 return out;
}
async function list(ask){
 const box=q('#cam-input');if(!box)return;
 try{
  if(!cameraReady(ask))return;
  const cams=await cameras(ask);
  if(!box.isConnected)return;
  box.replaceChildren(new Option('기본 카메라',''));
  for(const d of cams)box.add(new Option(d.label,d.id));
  if(id&&!cams.some(d=>d.id===id))box.add(new Option((label||'선택한 카메라')+' · 연결 안 됨',id));
  box.value=id;
  if(ask)note(cams.length?'카메라 '+cams.length+'개 · 쓸 카메라를 고르세요.':'카메라를 찾지 못했습니다.'+(window.MyAI?' (권한 승인 확인)':''));
 }catch(e){if(ask)note(e.name==='NotAllowedError'?'이 앱의 카메라 권한과 휴대폰 카메라 접근 설정을 확인하세요.':'카메라 실패 · '+e.name);console.error('camera',e.name)}
}
// ── 영상 녹화(MediaRecorder). 카메라 고르기(id)와 같은 카메라를 쓰고, 촬영(capture)과 달리 스트림을 유지한다.
let rec=null,recStream=null,recChunks=[],recStart=0,recTick=null;
let recLast='';
function recNote(t){recLast=t||'';for(const sel of ['#rec-note','#home-rec-note']){const el=q(sel);if(el)el.textContent=recLast}}
// 홈 화면과 설정 화면의 녹화 버튼 글자를 한곳에서 맞춘다.
function paintRec(){for(const b of document.querySelectorAll('[data-cam-rec]')){const l=b.querySelector('.rec-label')||b;l.textContent=isRecording()?'⏹ 녹화 중지':'● 녹화 시작'}}
function isRecording(){return !!rec&&rec.state==='recording'}
function recTime(){return isRecording()?Date.now()-recStart:0}
async function toggleRecord(){
 if(isRecording()){
  clearInterval(recTick);recTick=null;
  const r=await stopRecord();paintRec();
  if(!r){recNote('녹화 결과를 받지 못했습니다');return}
  recNote('녹화 저장 중…');
  saveRecording(r).then(where=>{
   const s=Math.round(r.durationMs/1000);
   recNote((where?'녹화 저장 · ':'녹화 저장 위치를 확인하지 못했습니다 · ')+Math.floor(s/60)+'분 '+(s%60)+'초 · '+where);
  }).catch(e=>recNote('녹화 저장 실패 · '+e.message));
  return;
 }
 try{
  recNote('녹화 준비 중…');
  await startRecord();
  paintRec();
  recTick=setInterval(()=>{const s=Math.floor(recTime()/1000);recNote('녹화 중 '+String(Math.floor(s/60)).padStart(2,'0')+':'+String(s%60).padStart(2,'0'))},500);
 }catch(e){recNote('녹화 실패 · '+e.message)}
}
function pickMime(){
 if(!window.MediaRecorder)return '';
 // 휴대폰 갤러리에서 바로 재생되도록 앱(WebView)에서는 mp4를 먼저 찾는다.
 const list=window.MyAI?['video/mp4','video/webm;codecs=vp9,opus','video/webm;codecs=vp8,opus','video/webm']
                       :['video/webm;codecs=vp9,opus','video/webm;codecs=vp8,opus','video/webm','video/mp4'];
 for(const m of list)if(MediaRecorder.isTypeSupported(m))return m;
 return '';
}
function liveVideo(){
 let v=q('#cam-live')||q('#cam-preview');
 if(!v){
  v=document.createElement('video');v.id='cam-live';v.muted=true;v.playsInline=true;v.autoplay=true;
  v.style.cssText='display:none;width:100%;border-radius:14px;margin:8px 0;background:#000';
  const home=q('#home-live');
  if(home)home.appendChild(v);else (q('#rec-note')||q('#cam-note'))?.before(v);
 }
 return v;
}
// 휴대폰 카메라를 바로 열어 스트리밍(미리보기)한다. 안경이 없어도 폰 카메라로 동작한다.
let pvStream=null,pvAudio=null,glStream=false,fbId='';
function streamStatus(active,text){
 glStream=!!active;
 if(!active)q('#gl-live-image')?.remove();
 paintLive();recNote(text);
 const el=q('#home-gl-state');if(el)el.textContent=text;
}
// 휴대폰 카메라 사이에서만 예비 입력을 찾는다.
let camFallbackBusy=false;
async function camFallback(fromName){
 if(glasses()||camFallbackBusy||isRecording())return;
 camFallbackBusy=true;
 try{
  const list=await cameras(false).catch(()=>[]);
  if(glasses())return;
  const cur=id||'';
  const next=list.find(c=>c.id!==cur&&c.id!==glassesId);
  if(!next){recNote('카메라 연결 끊김 · 다른 카메라가 없습니다');return}
  stopPreview();
  // 임시 전환이다. 저장된 선택(id)은 그대로 두고, 이번 미리보기만 fbId로 연다.
  fbId=next.id;
  recNote('카메라 전환 · '+(fromName||'이전 카메라')+' → '+next.label+' (선택은 그대로)');
  await startPreview();
 }catch(e){recNote('카메라 전환 실패 · '+e.message)}
 finally{camFallbackBusy=false}
}
function watchStream(s,label){
 const t=s?.getVideoTracks?.()[0];if(!t)return;
 t.addEventListener('ended',()=>{if(pvStream===s)camFallback(label)});
}
function streamImage(data){
 const host=q('#home-live');
 if(!glStream||!glasses()||!host||document.hidden)return;
 let img=q('#gl-live-image');
 if(!img){
  img=document.createElement('img');img.id='gl-live-image';img.alt='안경 실시간 화면';
  img.style.cssText='display:block;width:100%;max-height:45vh;object-fit:contain;background:black;border-radius:14px';
  host.appendChild(img);
 }
 img.src='data:image/jpeg;base64,'+data;
}
function isPreviewing(){return !!pvStream||glStream}
function paintLive(){for(const b of document.querySelectorAll('[data-cam-live]')){const l=b.querySelector('.live-label')||b;l.textContent=isPreviewing()?'⏹ 스트리밍 중지':'● 스트리밍 시작'}}
function attachLive(){
 if(!pvStream)return;
 const v=liveVideo();
 if(v.srcObject!==pvStream){v.srcObject=pvStream;v.play?.().catch(()=>{})}
 v.style.display='block';
}
// 저장해 둔 deviceId가 사라졌을 수 있으므로(재설치·기기 변경) 실패하면 방향 → 아무 카메라 순으로 다시 연다.
// 열린 카메라가 저장값과 다르면 그 id를 새로 저장한다.
async function openCam(size){
 if(glasses())throw Error('안경 카메라가 선택되어 있습니다');
 const base=size||{};
 const want=fbId||id;
 const tries=[];
 if(want)tries.push(Object.assign({deviceId:{exact:want}},base));
 const alt=window.Roles?.backupCam?.();
 if(alt&&alt!==want)tries.push(Object.assign({deviceId:{exact:alt}},base));
 if(window.MyAI)tries.push(Object.assign({facingMode:{ideal:'environment'}},base));
 tries.push(Object.assign({},base));
 let lastErr=null;
 for(const v of tries){
  if(glasses())throw Error('안경 카메라가 선택되어 있습니다');
  try{
   const s=await navigator.mediaDevices.getUserMedia({video:v});
   if(glasses()){s.getTracks().forEach(t=>t.stop());throw Error('카메라 선택 변경')}
   const t=s.getVideoTracks()[0],got=t?.getSettings?.().deviceId||'';
   if(!fbId&&want&&got&&got!==want)pickCam(got,koLabel(t?.label||'',0));
   return s;
  }catch(e){lastErr=e;if(e.name==='NotAllowedError')break}
 }
 throw Error(lastErr?.name==='NotAllowedError'?'카메라 권한을 허용하세요':'카메라를 열지 못했습니다');
}
async function startPreview(){
 if(glasses()){
  if(!window.MyAI?.glassesStream)throw Error('이 버전의 안경은 사진 촬영만 지원합니다');
  if(!on)throw Error('카메라 사용을 켜세요');
  if(!glStream){
   if(!window.confirm('안경 영상을 Wi-Fi Direct로 엽니다. Gemini Live 대화 중에는 화면을 꺼도 초당 약 한 장을 전송합니다. 사용 후 스트리밍 중지를 누르세요.'))return;
   streamStatus(true,'안경 Wi-Fi 연결 준비 중…');
   window.MyAI.glassesStream(true);
  }
  return {label:'안경 카메라'};
 }
 if(pvStream)return {label:pvStream.getVideoTracks()[0]?.label||'카메라'};
 if(!cameraReady(true))throw Error('이 앱의 카메라 권한을 허용하세요');
 if(!navigator.mediaDevices?.getUserMedia)throw Error('이 브라우저에서 카메라를 쓸 수 없습니다');
 pvStream=await openCam({width:{ideal:1280},height:{ideal:720}});
 attachLive();paintLive();
 const lb=label||koLabel(pvStream.getVideoTracks()[0]?.label||'',0);
 watchStream(pvStream,lb);
 if(!isRecording())recNote('스트리밍 중 · '+lb);
 return {label:lb};
}
function stopPreview(){
 if(glStream){window.MyAI?.glassesStream?.(false);streamStatus(false,'안경 스트리밍 중지');return}
 if(pvStream){pvStream.getTracks().forEach(t=>t.stop());pvStream=null}
 fbId='';
 const v=q('#cam-live');if(v){v.srcObject=null;v.style.display='none'}
 paintLive();
 if(!isRecording())recNote('스트리밍 중지');
}
async function togglePreview(){
 try{
  if(isPreviewing()){stopPreview();return}
  recNote('카메라 연결 중…');
  await startPreview();
 }catch(e){recNote('스트리밍 실패 · '+e.message)}
}
async function startRecord(){
 if(glasses())throw Error('안경은 사진 촬영만 지원합니다');
 if(rec)throw Error('이미 녹화 중입니다');
 if(!window.MediaRecorder)throw Error('이 브라우저에서 녹화를 쓸 수 없습니다');
 if(!cameraReady(true))throw Error('이 앱의 카메라 권한을 허용하세요');
 const video={width:{ideal:1280},height:{ideal:720}};
 if(pvStream){
  // 스트리밍 중이면 그 카메라를 그대로 쓴다. 휴대폰은 카메라를 두 번 열 수 없다.
  recStream=new MediaStream(pvStream.getVideoTracks());
  try{pvAudio=await navigator.mediaDevices.getUserMedia({audio:true});pvAudio.getAudioTracks().forEach(t=>recStream.addTrack(t))}
  catch(e){recNote('마이크를 쓰지 못해 영상만 녹화합니다')}
 }else{
  try{recStream=await navigator.mediaDevices.getUserMedia({video:Object.assign({},video),audio:true})}
  catch(e){
   if(e.name==='NotAllowedError')throw Error('카메라·마이크 권한을 허용하세요');
   recStream=await openCam(video);
   recNote('마이크를 쓰지 못해 영상만 녹화합니다');
  }
 }
 const pv=liveVideo();pv.srcObject=recStream;pv.style.display='block';pv.play?.().catch(()=>{});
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
   pvAudio?.getTracks().forEach(t=>t.stop());pvAudio=null;
   if(pvStream){const lv=liveVideo();lv.srcObject=pvStream;lv.play?.().catch(()=>{})}
   else{recStream?.getTracks().forEach(t=>t.stop());const pv=liveVideo();if(pv){pv.srcObject=null;pv.style.display='none'}}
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
 host.insertAdjacentHTML('beforeend','<label id="cam-row"><input id="cam-on" type="checkbox">카메라 사용 · 물어보면 사진 한 장 촬영</label><label>📷 카메라 선택<select id="cam-input"><option value="">기본 카메라</option></select></label><button type="button" id="cam-list">🔄 카메라 목록</button><button type="button" id="cam-test">📸 시험 촬영</button><button type="button" id="cam-rec" data-cam-rec="1">● 영상 녹화 시작</button><small id="cam-note"></small><small id="rec-note"></small>');
 const toggle=q('#cam-on'),box=q('#cam-input');
 toggle.checked=on;
 toggle.onchange=async()=>{
  if(toggle.checked&&!confirm('Live 대화 중 보이는 것을 물으면 사진 한 장을 찍어 Gemini로 보냅니다. 보낸 사진은 화면에 표시하고 저장하지 않습니다. 다음 대화부터 적용됩니다. 켤까요?')){toggle.checked=false;return}
  on=toggle.checked;save();
  if(on)await list(true);else note('카메라 사용 꺼짐 · 다음 대화부터 적용');
 };
 box.onchange=()=>pickCam(box.value,box.selectedOptions[0]?.textContent);
 q('#cam-list').onclick=()=>list(true);
 q('#cam-test').onclick=async()=>{note('촬영 중…');try{await capture(true)}catch(e){note(e.message)}};
 q('#cam-rec').onclick=toggleRecord;
 list(false);
}
window.Cam={enabled:()=>on,capture,frame,mount,show,startRecord,stopRecord,saveRecording,isRecording,elapsed:recTime,toggle:toggleRecord,paint:()=>{paintRec();paintLive()},lastNote:()=>recLast,startPreview,stopPreview,togglePreview,isPreviewing,attachLive,cameras,current:()=>({id,label}),pick:pickCam,facing:()=>faceOf(label),toggleFace,koLabel};
Object.assign(window.Cam,{glasses,glassesPhoto,streamStatus,streamImage});
if(glasses()&&window.MyAI?.glassesStreaming?.())glStream=true;
syncCamera();
})();
