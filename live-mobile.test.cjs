const test=require('node:test');
const assert=require('node:assert/strict');
const vm=require('node:vm');
const fs=require('node:fs');
function screen(localStorage){
 let now=1700000000000;
 class Clock extends Date {static now(){return now}}
 function element(){return {style:{},children:[],append(child){this.children.push(child)},set textContent(s){this.text=s;this.children=[]},get textContent(){return this.text}}}
 const p=element(),log={replaceChildren(...rows){this.rows=rows}};
 const box={dataset:{},scrollTop:10,scrollHeight:800,clientHeight:300,
  querySelector:s=>s==='p'?p:s==='#talk-log'?log:null};
 const window={},document={addEventListener(){},querySelector:()=>box,createElement:element};
 vm.runInNewContext(fs.readFileSync(require.resolve('./live-talk.js'),'utf8'),{window,document,Date:Clock,localStorage});
 return {talk:window.LiveTalk,p,log,box,advance:ms=>{now+=ms}};
}
test('안경 질문과 사진을 묶고 답변 수신 및 재시작 후에도 최근 다섯 장만 유지',()=>{
 const store=new Map();
 const storage={getItem:k=>store.get(k),setItem:(k,v)=>store.set(k,v)};
 const {talk,log,p}=screen(storage);
 const url='data:image/jpeg;base64,';
 for(let i=1;i<=6;i++){
  talk.nativeTurn(String(i),'앞에 이게 뭐야?','',false,url+i);
  talk.nativeTurn(String(i),'앞에 이게 뭐야?','설명 '+i,true);
 }
 assert.equal(p.textContent,'설명 6');
 assert.equal(log.rows.filter(r=>r.src).length,6);
 const restored=screen(storage);
 restored.talk.paint();
 assert.deepEqual(restored.log.rows.filter(r=>r.src).map(r=>r.src),[2,3,4,5,6].map(i=>url+i));
 assert.equal(restored.log.rows.at(-1).textContent,'설명 6');
});
test('동일 질문 반복과 빈 종료 이벤트에서 이전 답변 유지',()=>{
 const {talk,p,log}=screen();
 talk.nativeTurn('1','뭐야','답변');
 talk.nativeTurn('1','','',true);
 talk.nativeTurn('2','뭐야','');
 talk.nativeTurn('2','뭐야','답변 추가');
 assert.deepEqual(log.rows.map(r=>r.textContent),['뭐야','답변','뭐야']);
 assert.equal(p.textContent,'답변 추가');
});
test('늦게 도착한 사진은 요청한 대화에 남고 스크롤 위치 유지',()=>{
 const {talk,p,log,box}=screen();
 talk.nativeTurn('a','사진','분석',true);
 talk.nativeTurn('b','다음','응답');
 talk.shot('photo','a');
 assert.equal(log.rows[0].src,'photo');
 assert.equal(p.textContent,'응답');
 assert.equal(box.scrollTop,10);
});
test('전사보다 먼저 도착한 사진과 중단된 부분 응답 유지',()=>{
 const {talk,log}=screen();
 talk.shot('first','1');
 talk.nativeTurn('1','','부분');
 talk.nativeTurn('1','질문','',true);
 talk.nativeTurn('2','다음 질문','');
 assert.deepEqual(log.rows.map(r=>r.src||r.textContent),['first','질문','부분','다음 질문']);
});
test('20회 이후에도 첫 답변 유지',()=>{
 const {talk,log}=screen();
 for(let i=0;i<25;i++)talk.nativeTurn(String(i),'반복','답변 '+i,true);
 assert.equal(log.rows[1].textContent,'답변 0');
});

test('질문과 첫 답변의 표시 시각은 전사 갱신 뒤에도 유지된다',()=>{
 const {talk,p,log,advance}=screen();
 talk.nativeTurn('1','질문','');
 const first=log.rows[0].children[0].dateTime;
 advance(1200);talk.nativeTurn('1','질문 전체','답변');
 const reply=p.children[0].dateTime;
 assert.match(p.children[0].textContent,/1\.2초/);
 advance(4000);talk.nativeTurn('1','질문 전체','답변 전체',true);
 assert.equal(log.rows[0].children[0].dateTime,first);
 assert.equal(p.children[0].dateTime,reply);
});
