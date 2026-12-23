const test=require('node:test');
const assert=require('node:assert/strict');
const fs=require('node:fs');
const {convert}=require('./snoop/summary.cjs');
const {parse}=require('./snoop/apk/snoop/att.cjs');
const {decode,crc16,info}=require('./snoop/apk/snoop/bc.cjs');
const {assemble,shots}=require('./snoop/apk/snoop/analyze-shot-pairs.cjs');

function record(kind,data) {
  const b=Buffer.alloc(9);
  b.writeUInt16LE(data.length+1);
  b.writeUInt16LE(data.length+1,2);
  b.writeUInt32LE(1000000,4);
  b[8]=kind;
  return Buffer.concat([b,data]);
}
function acl(bytes,h=0x2007) {
  const b=Buffer.alloc(4);
  b.writeUInt16LE(h);
  b.writeUInt16LE(bytes.length,2);
  return Buffer.concat([b,bytes]);
}
test('요약에서 HCI 명령 제외, 방향 및 ACL/ATT 분리, 조각 재조립',()=>{
  const p=Buffer.from('040004001b340112','hex');
  const raw=Buffer.concat([record(0x20,acl(p)),record(0x11,acl(p.subarray(0,6))),
    record(0x21,acl(Buffer.from('0400040052780256','hex'))),record(0x11,acl(p.subarray(6),0x1007))]);
  const {cfa}=convert(raw);
  const log=parse(cfa);
  assert.equal(log.joined,1);
  assert.deepEqual(log.frames.map(f=>[f.i,f.dir,f.aclHandle,f.attHandle,f.value[0]]),
    [[2,'R',7,0x134,0x12],[3,'S',7,0x278,0x56]]);
  assert.equal(log.frames[1].ts-log.frames[0].ts,1);
  assert.throws(()=>parse(cfa.subarray(0,-1)),/잘린/);
  assert.throws(()=>convert(raw.subarray(0,-1)),/잘린/);
});
test('핸들이 없는 ReadRsp를 속성으로 집계하지 않는다',()=>{
  const p=Buffer.from('030004000b3412','hex');
  assert.equal(parse(convert(record(0x11,acl(p))).cfa).frames[0].attHandle,null);
});
test('명령 CRC, 분할과 결합, 다른 연결 및 세션의 부분 프레임 격리',()=>{
  assert.equal(crc16(Buffer.from('123456789')),0x4b37);
  const b=Buffer.from(info.request,'hex');
  const frame=(value,aclHandle=1,epoch=0)=>({value,aclHandle,epoch,dir:'R',op:27,attHandle:2});
  const bad=Buffer.from(b); bad[4]^=1;
  const r=decode([frame(b.subarray(0,4)),frame(b.subarray(4),2),frame(b.subarray(4),1,1),
    frame(Buffer.concat([b.subarray(4),bad,b]))]);
  assert.equal(r.valid.length,2);
  assert.equal(r.split,1);
  assert.equal(r.crcErrors,1);
  assert.equal(decode([frame(b.subarray(0,4))]).incomplete,1);
});
test('페이지 순서 복구와 동일 중복 제거, 누락·충돌·마커 오류 거부',()=>{
  const page=(index,hex)=>Buffer.from([info.snapshot.pagePrefix,2,0,index,0,...Buffer.from(hex,'hex')]);
  const a=page(0,'ffd8ff'), b=page(1,'00ffd9');
  const r=assemble([b,b,a]);
  assert.equal(r.duplicates,1);
  assert.equal(r.jpeg.toString('hex'),'ffd8ff00ffd9');
  for (const pages of [[a],[a,page(0,'00'),b],[a,page(2,'00')],[a,page(1,'00')]])
    assert.ok(assemble(pages).error);
});
const old='snoop/dumps/bluetooth-20261222/btsnoop_hci_202612221510_old.cfa';
test('실기 덤프 회귀 · 10회 응답, 썸네일 5개', {skip:!fs.existsSync(old)},()=>{
  const log=parse(fs.readFileSync(old));
  assert.equal(log.records,49384);
  const r=decode(log.frames);
  assert.deepEqual([r.valid.length,r.split,r.crcErrors],[1150,269,0]);
  const results=shots(r.valid);
  assert.equal(results.map(x=>x.status).join(''),'접수접수접수접수거부거부거부거부거부접수');
  assert.deepEqual(results.filter(x=>x.jpeg).map(x=>x.jpeg.length),[24489,23998,24428,24386,23984]);
});

test('버튼 분석은 시간창 이전의 촬영 요청도 같은 연결에서만 찾는다',()=>{
  const {timeline}=require('./snoop/apk/snoop/timeline.cjs');
  const s=info.snapshot;
  const trigger={i:1,ts:86398,aclHandle:3,epoch:0,cmd:s.control,dir:'S',payload:Buffer.from(s.shutter)};
  const notify={...trigger,i:2,ts:86401,cmd:s.report,dir:'R',payload:Buffer.from([s.ready])};
  const rows=timeline([trigger,notify,{...notify,epoch:1}],'00:00:01',1);
  assert.equal(rows.length,2);
  assert.match(rows[0],/촬영 요청 후 3.000초/);
  assert.match(rows[1],/선행 촬영 요청 없음/);
  assert.throws(()=>timeline([],'24:00:00',1));
});

test('파일 전송 시험은 첫 쓰기 실패 후의 재시도와 새 목록을 기다리고 콜백을 복원한다',async t=>{
  const {trial}=require('./snoop/media-trial.cjs');
  const ui={note(){},files(){}}, original={...ui};
  const saved=[];
  const bridge={
    glassesFileConnect(){ui.note('안경 연결됨 · 테스트')},
    glassesTransfer(){ui.note('명령을 보내지 못했습니다');ui.note('안경 Wi-Fi 주소 · 192.168.1.2')},
    glassesList(){ui.files(['1.jpg','2.jpg','3.mp4'])},
    glassesDownload(name){saved.push(name);ui.note('안경 파일 저장 · Pictures/MaMa-AI/'+name)}
  };
  global.window={MamaGlasses:ui,MyAI:bridge};
  t.after(()=>{delete global.window});
  assert.equal((await trial('','',true)).count,3);
  assert.deepEqual(saved,[]);
  assert.equal((await trial('','',false)).saved,'2.jpg');
  assert.deepEqual(saved,['2.jpg']);
  bridge.glassesFileConnect=()=>ui.note('연결 실패');
  assert.equal((await trial('','',false)).error,'연결 실패');
  assert.deepEqual(ui,original);
});
