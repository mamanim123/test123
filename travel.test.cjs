const test=require('node:test');
const assert=require('node:assert/strict');
const vm=require('node:vm');
const fs=require('node:fs');
function init(options={}){
 const ctx={window:{},AbortSignal,...options};
 vm.runInNewContext(fs.readFileSync(require.resolve('./toolbox.js'),'utf8'),ctx);
 return ctx.window.MaMaTravel;
}
test('수동 환율 및 잘못된 금액',async()=>{
 const t=init();assert.equal((await t.convert(100,'JPY','9')).won,900);
 await assert.rejects(t.convert(-1,'USD','1200'));
});
test('모의 교차환율과 미지원 통화',async()=>{
 const t=init({fetch:async()=>({ok:true,json:async()=>({result:'success',time_last_update_utc:'2026-01-01',rates:{KRW:1400,KZT:500}})})});
 assert.equal((await t.run({name:'convert_currency',args:{amount:1000,currency:'kzt'}})).won,2800);
 await assert.rejects(t.convert(1,'XYZ'));
});
test('위치 전송 거절',async()=>{
 const t=init({confirm:()=>false});assert.match((await t.run({name:'get_location'})).error,/취소/);
});
test('여행 도우미는 PC에서 네이버 지도로 검색하고 Android에는 검색어만 넘긴다',()=>{
 for(const mobile of [false,true]){
  const opened=[],elements={};
  const window={open:url=>opened.push(url)};
  if(mobile)window.MyAI={trip:(action,term)=>opened.push([action,term])};
  const t=init({window,MyAI:window.MyAI,document:{createElement:()=>({})}});
  const box={insertAdjacentHTML(){},querySelector(id){
   return elements[id]??={value:'',parentElement:{append(){}}};
  }};
  t.panel(box);
  box.querySelector('#trip-area').value='군산';
  box.querySelector('#trip-place').value='카페 & 빵';
  elements['#trip-map'].onclick();
  assert.deepEqual(opened,mobile?[['map','군산 카페 & 빵']]:
    ['https://map.naver.com/p/search/'+encodeURIComponent('군산 카페 & 빵')]);
 }
});
