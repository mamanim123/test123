const test=require('node:test');
const assert=require('node:assert/strict');
const fs=require('node:fs'),vm=require('node:vm');
const script=fs.readFileSync(require.resolve('./camera.js'),'utf8');
function setup(){
 let saved=null,selected='',opens=0,requests=0,ready=false;
 const MyAI={
  glassesCameras(){return ready?'[{"id":"ble:test","label":"안경 카메라"}]':'[]'},
  selectGlassesCamera(address){selected=address},
  takeGlassesPhoto(token,address){
   requests++;
   assert.equal(address,selected);
   setImmediate(()=>window.Cam.receivePhoto(token,'','연결 끊김'));
  }
 };
 const window={MyAI,addEventListener(){}};
 const document={querySelector:()=>null,querySelectorAll:()=>[],addEventListener(){}};
 const navigator={mediaDevices:{
  enumerateDevices:async()=>{ready=true;return []},
  getUserMedia:async()=>{opens++;throw Error('휴대폰 촬영 금지')},
  addEventListener(){}
 }};
 const localStorage={getItem:()=>saved,setItem:(_,s)=>saved=s};
 const ctx={window,MyAI,document,navigator,localStorage,confirm:()=>true,setTimeout,clearTimeout,console};
 const reload=()=>{vm.runInNewContext(script,ctx);return window.Cam};
 return {cam:reload(),reload,counts:()=>({opens,requests,selected})};
}
test('안경이 장치 검색 중 확인돼도 목록에 포함하고 재시작 후 선택 유지',async()=>{
 const {cam,reload,counts}=setup();
 const [device]=await cam.cameras(false);
 assert.equal(device.id,'ble:test');
 cam.pick(device.id,device.label);
 assert.equal(cam.enabled(),true);
 const next=reload();
 assert.equal(next.current().id,device.id);
 assert.equal(counts().selected,'test');
 next.pick('phone','후면');
 assert.equal(counts().selected,'');
});
test('안경 연결 오류와 중복 촬영은 휴대폰 카메라로 대체하지 않음',async()=>{
 const {cam,counts}=setup();
 cam.pick('ble:test','안경 카메라');
 const first=cam.capture();
 await assert.rejects(cam.capture());
 await assert.rejects(first,/연결 끊김/);
 await assert.rejects(cam.startPreview(),/사진 질문/);
 await assert.rejects(cam.startRecord(),/사진 질문/);
 assert.deepEqual(counts(),{opens:0,requests:1,selected:'test'});
});
