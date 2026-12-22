const test=require('node:test');
const assert=require('node:assert/strict');
const vm=require('node:vm');
const fs=require('node:fs');
const source=fs.readFileSync(require.resolve('./camera.js'),'utf8');

function setup(native=true,saved=null){
 const changes=[];
 let phone=0;
 const context={
  navigator:{mediaDevices:{enumerateDevices:async()=>[],getUserMedia(){phone++;throw Error('unexpected phone')}}},
  document:{querySelector:()=>null},crypto:require('node:crypto'),setTimeout,clearTimeout,
  localStorage:{getItem:()=>saved,setItem:(_,v)=>{saved=v}}
 };
 context.window=context;
 if(native)context.MyAI={selectGlassesCamera:(...args)=>changes.push(args),
  selectedGlassesPhoto:token=>context.Cam.glassesPhoto(token,'aGVsbG8=','')};
 vm.runInNewContext(source,context);
 return {context,cam:context.Cam,changes,phone:()=>phone,saved:()=>saved};
}
test('Android 안경 선택을 저장하고 휴대폰을 열지 않고 사진을 받는다',async()=>{
 const {cam,changes,phone,saved}=setup();
 const [choice]=await cam.cameras(false);
 assert.equal(choice.label,'안경 카메라');
 cam.pick(choice.id,choice.label);
 assert.deepEqual(changes.at(-1),[true,true]);
 assert.equal((await cam.capture()).data,'aGVsbG8=');
 assert.equal(cam.frame(),null);
 const restored=setup(true,saved());
 assert.equal(restored.cam.glasses(),true);
 await restored.cam.cameras(true);
 assert.equal(restored.phone(),0);
 assert.equal(phone(),0);
 cam.pick('','');
 assert.deepEqual(changes.at(-1),[false,true]);
});
test('안경 연결 오류나 미지원 영상은 폰 카메라로 대체하지 않는다',async()=>{
 const {context,cam,phone}=setup();
 cam.pick('native:glasses','안경 카메라');
 context.MyAI.selectedGlassesPhoto=t=>cam.glassesPhoto(t,'','연결 끊김');
 await assert.rejects(cam.capture(),/연결 끊김/);
 await assert.rejects(cam.startPreview(),/사진 촬영만/);
 await assert.rejects(cam.startRecord(),/사진 촬영만/);
 assert.equal(phone(),0);
 assert.equal((await setup(false).cam.cameras(false)).length,0);
});
test('안경 SDK 대기·영상 실패·시간 초과·종료 뒤 폰 미리보기를 열지 않는다',async()=>{
 const {context,cam,phone}=setup();
 context.document.querySelectorAll=()=>[];
 context.navigator.mediaDevices.enumerateDevices=async()=>[{kind:'videoinput',deviceId:'phone',label:'phone'}];
 context.confirm=()=>true;
 context.MyAI.glassesReady=()=>false;
 const actions=[];
 context.MyAI.glassesStream=on=>actions.push(on);
 cam.pick('native:glasses','안경 카메라');
 for(const reason of ['안경 영상 시작 실패','안경 영상 시간 초과','안경 Wi-Fi 연결 끊김','안경 영상 종료']){
  await cam.startPreview();
  cam.streamStatus(false,reason);
  await new Promise(r=>setImmediate(r));
  assert.equal(cam.isPreviewing(),false);
  assert.equal(cam.glasses(),true);
  assert.equal(phone(),0);
 }
 assert.deepEqual(actions,[true,true,true,true]);
});
test('안경 스트리밍은 동의를 받고 네이티브 연결만 시작하며 중지와 카메라 전환을 처리한다',async()=>{
 const {context,cam,phone}=setup();
 const actions=[];
 context.document.querySelectorAll=()=>[];
 context.MyAI.glassesReady=()=>true;
 context.MyAI.glassesStream=enable=>actions.push(enable);
 cam.pick('native:glasses','안경 카메라');
 context.confirm=()=>false;
 await cam.startPreview();
 assert.deepEqual(actions,[]);
 context.confirm=()=>true;
 await cam.startPreview();
 assert.equal(cam.isPreviewing(),true);
 assert.equal(cam.frame(),null);
 cam.stopPreview();
 assert.equal(cam.isPreviewing(),false);
 await cam.startPreview();
 cam.pick('phone','후면 카메라');
 assert.deepEqual(actions,[true,false,true,false]);
 assert.equal(phone(),0);
});
