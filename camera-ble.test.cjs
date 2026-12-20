const test=require('node:test');
const assert=require('node:assert/strict');
const fs=require('node:fs'),vm=require('node:vm');
const script=fs.readFileSync(require.resolve('./camera.js'),'utf8');
function setup(){
 let saved=null,selected=false,opens=0,requests=0;
 const MyAI={
  selectGlassesCamera(use,enabled){selected=use&&enabled},
  selectedGlassesPhoto(token){
   requests++;
   assert.equal(selected,true);
   setImmediate(()=>window.Cam.glassesPhoto(token,'','연결 끊김'));
  }
 };
 const window={MyAI,addEventListener(){}};
 const document={querySelector:()=>null,querySelectorAll:()=>[],addEventListener(){}};
 const navigator={mediaDevices:{
  enumerateDevices:async()=>[{kind:'videoinput',deviceId:'phone',label:'후면'}],
  getUserMedia:async()=>{opens++;throw Error('휴대폰 촬영 금지')},
  addEventListener(){}
 }};
 const localStorage={getItem:()=>saved,setItem:(_,s)=>saved=s};
 const ctx={crypto:require("node:crypto"),window,MyAI,document,navigator,localStorage,confirm:()=>true,setTimeout,clearTimeout,console};
 const reload=()=>{vm.runInNewContext(script,ctx);return window.Cam};
 return {cam:reload(),reload,counts:()=>({opens,requests,selected})};
}
test('폰 카메라와 함께 Android 안경 입력을 표시하고 재시작 후 선택 유지',async()=>{
 const {cam,reload,counts}=setup();
 const [device,phone]=await cam.cameras(false);
 assert.equal(phone.id,"phone");
 assert.equal(device.id,'native:glasses');
 cam.pick(device.id,device.label);
 assert.equal(cam.enabled(),true);
 const next=reload();
 assert.equal(next.current().id,device.id);
 assert.equal(counts().selected,true);
 next.pick('phone','후면');
 assert.equal(counts().selected,false);
});
test('안경 연결 오류와 중복 촬영은 휴대폰 카메라로 대체하지 않음',async()=>{
 const {cam,counts}=setup();
 cam.pick('native:glasses','안경 카메라');
 const first=cam.capture();
 await assert.rejects(cam.capture(),/진행 중/);
 await assert.rejects(first,/연결 끊김/);
 await assert.rejects(cam.startPreview(),/사진 촬영만/);
 await assert.rejects(cam.startRecord(),/사진 촬영만/);
 assert.deepEqual(counts(),{opens:0,requests:1,selected:true});
});
