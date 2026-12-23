// Android btsnooz v2. 기록 시각은 기기 기준이며 순환 요약은 전체 덤프와 구별한다.
const {execFileSync}=require('node:child_process');
const {inflateSync}=require('node:zlib');
const {parse}=require('./apk/snoop/att.cjs');
const {decode}=require('./apk/snoop/bc.cjs');

function convert(raw,last=0n) {
  const header=Buffer.from('6274736e6f6f700000000001000003ea','hex');
  const records=[];
  let elapsed=0n, acl=0;
  for (let p=0;p<raw.length;) {
    if (p+9>raw.length) throw Error('잘린 요약 헤더');
    const n=raw.readUInt16LE(p), orig=raw.readUInt16LE(p+2), kind=raw[p+8];
    elapsed+=BigInt(raw.readUInt32LE(p+4));
    if (!n || p+8+n>raw.length) throw Error('잘린 요약 레코드');
    const h4=new Map([[0x10,4],[0x20,1],[0x11,2],[0x21,2]]).get(kind);
    if (h4) {
      if (h4===2) acl++;
      const record=Buffer.alloc(24+n);
      record.writeUInt32BE(orig,0);
      record.writeUInt32BE(n,4);
      record.writeUInt32BE((kind<0x20?1:0)+(h4===2?0:2),8);
      record[24]=h4;
      raw.copy(record,25,p+9,p+8+n);
      records.push({record,elapsed});
    }
    p+=8+n;
  }
  const base=0x00dcddb30f2f8000n+last-elapsed;
  for (const r of records) r.record.writeBigUInt64BE(base+r.elapsed,16);
  return {cfa:Buffer.concat([header,...records.map(r=>r.record)]),acl};
}
function frames(raw,onlyBC=false) {
  const log=parse(convert(raw).cfa);
  const list=onlyBC?decode(log.frames).valid:log.frames.filter(f=>f.attHandle!==null);
  return list.map(f=>({n:f.i,dir:f.dir,handle:'0x'+f.attHandle.toString(16),
    hex:f.value.toString('hex').match(/../g)?.join(' ')||''}));
}
function capture() {
  const text=execFileSync(process.env.ADB||'adb',['shell','dumpsys','bluetooth_manager'],
    {encoding:'latin1',maxBuffer:1<<26,timeout:20000});
  const match=text.match(/BEGIN:BTSNOOP_LOG_SUMMARY[^\n]*\n([\s\S]*?)--- END:BTSNOOP_LOG_SUMMARY/);
  if (!match) throw Error('Bluetooth 요약 없음');
  const b=Buffer.from(match[1],'base64');
  if (b[0]!==2) throw Error('btsnooz v2 형식이 아닙니다.');
  return convert(inflateSync(b.subarray(9)),b.readBigUInt64LE(1));
}
if (require.main===module) {
  const fs=require('node:fs'), path=require('node:path');
  const label=process.argv[2];
  if (!/^[a-z0-9_-]+$/i.test(label||'')) throw Error('영문/숫자 작업 이름이 필요합니다.');
  const {cfa,acl}=capture(), log=parse(cfa);
  const file=path.join(__dirname,'captures',label+'-'+Date.now()+'.cfa');
  fs.mkdirSync(path.dirname(file),{recursive:true});
  fs.writeFileSync(file,cfa,{flag:'wx',mode:0o600});
  console.log(file,'ACL',acl,'ATT',log.frames.length,'CRC_OK',decode(log.frames).valid.length);
}
module.exports={convert,frames,capture};
