const {info,load}=require('./bc.cjs');
const {snapshot:s,photoTimeline:ack}=info;
const {spawnSync}=require('node:child_process');

function assemble(pages) {
  const chunks=new Map();
  let total=0, duplicates=0, outOfOrder=0, size=0;
  for (const p of pages) {
    if (p.length<5 || p[0]!==s.pagePrefix) return {error:'페이지 헤더'};
    const count=p.readUInt16LE(1), index=p.readUInt16LE(3);
    if (!count && !index && p.length===5) continue;
    if (p.length===5 || index>=count || (total && count!==total)) return {error:'페이지 번호/전체 수'};
    total=count;
    const data=p.subarray(5);
    if (chunks.has(index)) {
      if (!chunks.get(index).equals(data)) return {error:'중복 내용 불일치'};
      duplicates++;
      continue;
    }
    if (index!==chunks.size) outOfOrder++;
    size+=data.length;
    if (size>4194304) return {error:'크기 초과'};
    chunks.set(index,data);
  }
  if (!total || total!==chunks.size) return {error:'페이지 부족 '+chunks.size+'/'+total};
  const jpeg=Buffer.concat(Array.from({length:total},(_,i)=>chunks.get(i)));
  if (jpeg.length<5 || jpeg.readUInt16BE(0)!==0xffd8 || jpeg[2]!==255 ||
      jpeg.readUInt16BE(jpeg.length-2)!==0xffd9) return {error:'JPEG 마커'};
  return {jpeg,total,duplicates,outOfOrder};
}

function shots(frames) {
  const trigger=f=>f.dir==='S' && f.cmd===s.control && f.payload.equals(Buffer.from(ack.cmd));
  return frames.flatMap((f,i)=>{
    if (!trigger(f)) return [];
    const window=[];
    for (let j=i+1;j<frames.length;j++) {
      const x=frames[j];
      if (x.aclHandle!==f.aclHandle) continue;
      if (x.epoch!==f.epoch || trigger(x) || x.ts-f.ts>15) break;
      if (x.ts>=f.ts && x.dir==='R') window.push(x);
    }
    const reply=window.find(x=>x.ts-f.ts<=1 && x.cmd===s.control &&
      [ack.ackOk,ack.ackFail].some(h=>x.payload.equals(Buffer.from(h.replaceAll(' ',''),'hex'))));
    const status=!reply?'미응답':reply.payload.equals(Buffer.from(ack.ackOk.replaceAll(' ',''),'hex'))?'접수':'거부';
    const ready=window.find(x=>x.cmd===s.report && x.payload[0]===s.ready);
    const pages=window.filter(x=>x.cmd===s.fetch).map(x=>x.payload);
    return [{record:f.i,status,delay:ready?(ready.ts-f.ts).toFixed(2):'-',...assemble(pages)}];
  });
}
function decodeImage(jpeg) {
  const r=spawnSync(process.env.PYTHON||(process.platform==='win32'?'python':'python3'),
    ['-c','import io,sys;from PIL import Image;im=Image.open(io.BytesIO(sys.stdin.buffer.read()));im.load();print(im.format,im.width,im.height)'],
    {input:jpeg,timeout:10000});
  if (r.error || r.status!==0) throw Error('디코딩 실패 또는 Python/Pillow 없음');
  return r.stdout.toString().trim();
}
if (require.main===module) {
  const frames=load(process.argv.slice(2));
  const results=shots(frames);
  console.log('촬영 명령',results.length,'건');
  for (const r of results) {
    console.log('#'+r.record,r.status,'알림(s)',r.delay,r.error||
      ['페이지',r.total,'동일 중복',r.duplicates,'순서 차이',r.outOfOrder,'바이트',r.jpeg.length,
       process.argv.includes('--decode')?decodeImage(r.jpeg):'JPEG 마커 확인'].join(' '));
  }
  const orphan=frames.filter(f=>f.dir==='R' && f.cmd===s.report && f.payload[0]===s.ready &&
    !frames.some(x=>x.aclHandle===f.aclHandle && x.epoch===f.epoch && x.dir==='S' && x.cmd===s.control &&
      x.payload.equals(Buffer.from(ack.cmd)) && x.i<f.i && f.ts-x.ts<=10 && f.ts>=x.ts));
  console.log('10초 내 선행 촬영 명령 없는 알림',orphan.length);
}
module.exports={assemble,shots,decodeImage};
