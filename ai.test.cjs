const test=require('node:test'),a=require('node:assert/strict'),{requestFor,extractAI}=require('./ai.js');
const JPEG='data:image/jpeg;base64,bW9jaw==';
test('local request construction only',()=>{for(const id of [0,1]){const r=requestFor(id,'model-id','dummy','질문');a.match(r.options.body,/질문/);a.equal(new URL(r.url).hostname,id?'api.openai.com':'generativelanguage.googleapis.com');a.ok(!r.url.includes('dummy'))}a.throws(()=>requestFor(3,'model','dummy','q'));a.throws(()=>requestFor(0,'../','dummy','q'))});
test('response formats',()=>{a.equal(extractAI(0,{candidates:[{content:{parts:[{thought:true,text:'x'},{text:'가'}]}}]}),'가');a.equal(extractAI(1,{output:[{content:[{text:'나'}]}]}),'나');a.throws(()=>extractAI(1,{}))});

test('이미지 없으면 기존 텍스트 본문 그대로',()=>{const g=requestFor(0,'m','k','질문'),o=requestFor(1,'m','k','질문');
 a.deepEqual(JSON.parse(g.options.body).contents[0].parts,[{text:'질문'}]);
 a.equal(JSON.parse(o.options.body).input,'질문')});
test('Gemini 이미지 파트 삽입',()=>{const body=JSON.parse(requestFor(0,'m','k','사진 설명',JPEG).options.body);
 a.deepEqual(body.contents[0].parts[0],{text:'사진 설명'});
 a.deepEqual(body.contents[0].parts[1],{inlineData:{mimeType:'image/jpeg',data:'bW9jaw=='}})});
test('OpenAI 이미지 입력 삽입',()=>{const body=JSON.parse(requestFor(1,'m','k','사진 설명',JPEG).options.body);
 a.equal(body.model,'m');a.equal(body.store,false);
 a.deepEqual(body.input[0].content[0],{type:'input_text',text:'사진 설명'});
 a.deepEqual(body.input[0].content[1],{type:'input_image',image_url:JPEG})});
test('이미지 객체·잘못된 형식',()=>{const body=JSON.parse(requestFor(0,'m','k','q',{mimeType:'image/png',data:'AAAA'}).options.body);
 a.deepEqual(body.contents[0].parts[1].inlineData,{mimeType:'image/png',data:'AAAA'});
 a.throws(()=>requestFor(0,'m','k','q','not-a-data-url'));
 a.throws(()=>requestFor(0,'m','k','q',{data:'AAAA'}))});
test('키는 URL·본문에 남지 않는다',()=>{const r=requestFor(0,'m','secret','q',JPEG);
 a.ok(!r.url.includes('secret'));a.ok(!r.options.body.includes('secret'));a.equal(r.options.headers['x-goog-api-key'],'secret')});
test('Meta Model API는 선택한 질문을 보내고 답변만 읽는다',()=>{
 const r=requestFor(2,'muse-spark-1.3','secret','지구의 크기');
 a.equal(r.url,'https://api.meta.ai/v1/chat/completions');
 a.equal(r.options.headers.Authorization,'Bearer secret');
 a.deepEqual(JSON.parse(r.options.body).messages,[{role:'user',content:'지구의 크기'}]);
 a.equal(extractAI(2,{choices:[{message:{content:'답변'}}]}),'답변');
 a.throws(()=>extractAI(2,{choices:[]}));
});

test('붙여넣기로 섞인 공백·줄바꿈·제로폭 문자는 키에서 제거된다',()=>{
 const dirty=' AQ.abc\u200Bdef\n ghi\tjkl \r\n';
 const r=requestFor(0,'m',dirty,'q');
 a.equal(r.options.headers['x-goog-api-key'],'AQ.abcdefghijkl');
 const o=requestFor(1,'m',dirty,'q');
 a.equal(o.options.headers.Authorization,'Bearer AQ.abcdefghijkl');
 a.throws(()=>requestFor(0,'m',' \n\t\u200B','q'));
});
