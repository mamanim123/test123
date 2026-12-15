'use strict';
// 안경 없이 전 경로를 돌리기 위한 모의 백엔드. GemGlasses의 MockGlassesBackend 패턴.
// profile/finishSpeech/photo가 glasses-core.createTurn()의 어댑터 계약과 같은 모양이다.
const {createMockGlasses}=(()=>{
 const gate=()=>{let last=null;return now=>{if(last!==null&&now-last<1000)return false;last=now;return true}};
 function createMockGlasses({speech='이거 뭐야',failPhoto=false,frames=1,latency=0}={}){
  let taken=0,latest=0;
  const open=gate();
  const profile={adapter:'mock',name:'모의 안경',photo:'모의 JPEG',audio:'모의 PCM 16kHz',buttons:'모의 버튼'};
  const mock={
   profile,
   frames:()=>taken,
   // 1fps 게이트를 통과한 프레임만 새 프레임으로 친다.
   frame(now=Date.now()){if(!open(now))return false;latest=now;taken++;return true},
   finishSpeech:async()=>{if(latency)await new Promise(r=>setTimeout(r,latency));return speech},
   async photo(){
    if(failPhoto)throw Error('mock photo failure');
    mock.frame(latest?latest+1000:Date.now());
    if(!taken)throw Error('mock frame gate');
    // 실제 JPEG 대신 고정 바이트. 형식 검증만 통과하면 충분하다.
    const raw=`mock-jpeg-${taken}-${frames}`;
    const data=typeof Buffer!=='undefined'?Buffer.from(raw).toString('base64'):btoa(raw);
    return {mimeType:'image/jpeg',data};
   }
  };
  return mock;
 }
 return {createMockGlasses};
})();
if(typeof module!=='undefined')module.exports={createMockGlasses};
else if(typeof window!=='undefined')window.createMockGlasses=createMockGlasses;
