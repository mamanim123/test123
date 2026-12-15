'use strict';
const Glasses = (() => {
 const providers = ['Gemini','GPT','뮤즈'];
 const standard=Object.freeze({adapter:'standard',photo:null,buttons:null});
 const mock=Object.freeze({adapter:'mock',photo:'모의 JPEG',buttons:'모의 버튼'});
 const adapters=Object.freeze({standard,mock});
 function adapterFor(profile){return profile?.adapter==='mock'?mock:standard}
 function valid(name){return typeof name==='string' && /^[가-힣a-zA-Z0-9 ]{1,20}$/.test(name) && !!name.trim()}
 function parse(name,text,active=false){
  const compact=s=>s.toLowerCase().replace(/[\s,.!?，。！？]/g,'');
  const base=compact(name), input=compact(text);
  const trigger=[base+'야',base+'아'].find(key=>input.startsWith(key));
  if(!trigger&&!active)return null;
  return {called:!!trigger, question:trigger?input.slice(trigger.length):text.trim()};
 }
 function localReply(question,now=new Date()){
  const q=question.replace(/[\s,.!?]/g,'');
  if(/^(지금|현재)?(몇시(야|예요|에요|지)?|시간(알려줘)?)$/.test(q))
   return '지금은 '+now.toLocaleTimeString('ko-KR',{hour:'numeric',minute:'numeric'})+'입니다.';
  if(/^(오늘[이은]?)?(며칠(이야|이지)?|날짜(알려줘)?|무슨요일(이야)?)$/.test(q))
   return '오늘은 '+now.toLocaleDateString('ko-KR',{month:'long',day:'numeric',weekday:'long'})+'입니다.';
  return '';
 }
 function mode(q){return /통역/.test(q)?2:/영상|번역/.test(q)?3:/회의/.test(q)?4:/사진|보여|보이|이거|이것|앞에/.test(q)?1:0}
 // Adapter contract: finishSpeech resolves only after final audio is committed.
 function createTurn(){let locked=false;return async ({profile,finishSpeech,photo,reply})=>{
  if(locked)throw Error('이전 요청 처리 중');locked=true;
  try{
   const speech=await finishSpeech();
   let image=null, reason='';
   if(photo){if(!adapterFor(profile).photo)reason='사진 기능 미확인';else try{image=await photo();if(!image)reason='빈 사진'}catch{reason='사진 수신 실패'}}
   return await reply({speech,image,reason});
  }finally{locked=false}
 }}
 return {providers,adapters,adapterFor,valid,parse,localReply,mode,createTurn};
})();
if(typeof module!=='undefined')module.exports=Glasses;
