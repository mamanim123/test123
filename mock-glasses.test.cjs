const test=require('node:test'),a=require('node:assert/strict'),g=require('./glasses-core.js'),{createMockGlasses}=require('./mock-glasses.js'),{requestFor}=require('./ai.js');
test('모의 안경: 하드웨어 없이 전 경로',async()=>{
 const mock=createMockGlasses({speech:'이거 뭐야'});
 a.equal(mock.profile.photo,'모의 JPEG');
 let reached=null;
 const out=await g.createTurn()({
  profile:mock.profile,
  finishSpeech:mock.finishSpeech,
  photo:mock.photo,
  reply:({speech,image,reason})=>{reached={speech,image,reason};
   return requestFor(0,'gemini-2.5-flash','dummy',speech,image)}});
 a.equal(reached.speech,'이거 뭐야');a.equal(reached.reason,'');a.equal(mock.frames(),1);
 a.equal(new URL(out.url).hostname,'generativelanguage.googleapis.com');
 const body=JSON.parse(out.options.body);
 a.equal(body.contents[0].parts[0].text,'이거 뭐야');
 a.equal(body.contents[0].parts[1].inlineData.mimeType,'image/jpeg');
 a.ok(body.contents[0].parts[1].inlineData.data.length>0)});
test('모의 안경: 촬영 실패해도 음성 유지',async()=>{
 const mock=createMockGlasses({speech:'질문',failPhoto:true});
 const out=await g.createTurn()({profile:mock.profile,finishSpeech:mock.finishSpeech,photo:mock.photo,reply:x=>x});
 a.equal(out.reason,'사진 수신 실패');a.equal(out.speech,'질문');a.equal(out.image,null)});
test('모의 안경: 사진 미지원 프로필은 촬영 안 함',async()=>{
 const mock=createMockGlasses();
 const out=await g.createTurn()({profile:g.adapters.standard,finishSpeech:mock.finishSpeech,photo:mock.photo,reply:x=>x});
 a.equal(out.reason,'사진 기능 미확인');a.equal(mock.frames(),0)});
test('모의 프레임은 1fps 게이트를 따른다',()=>{
 const mock=createMockGlasses();const seen=[];
 for(const t of [0,400,1000,1600,2000])if(mock.frame(t))seen.push(t);
 a.deepEqual(seen,[0,1000,2000])});
