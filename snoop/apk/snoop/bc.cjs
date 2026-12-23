const {parse,handle}=require('./att.cjs');
const info=require('../../../devices/protocols.json').find(p=>p.info?.photoTimeline).info;
function crc16(bytes) {
  let c=0xffff;
  for (const byte of bytes) {
    c^=byte;
    for (let i=0;i<8;i++) c=(c&1)?(c>>>1)^0xa001:c>>>1;
  }
  return c;
}

function decode(frames) {
  const partial=new Map(), valid=[];
  let crcErrors=0, split=0, discarded=0;
  for (const f of frames) {
    if (![0x52,0x12,0x1b,0x1d].includes(f.op)) continue;
    const key=[f.epoch,f.aclHandle,f.dir,f.attHandle].join('/');
    const prev=partial.get(key);
    let start=prev?.start||f;
    let bytes=prev?Buffer.concat([prev.bytes,f.value]):f.value;
    partial.delete(key);
    while (bytes.length) {
      const pos=bytes.indexOf(info.frame.magic);
      if (pos<0) break;
      if (pos) { bytes=bytes.subarray(pos); start=f; }
      const size=bytes.length>=6?6+bytes.readUInt16LE(2):6;
      if (bytes.length<size) {
        // 분할 도중 패킷을 잃었더라도 다음 완전한 프레임에서 재개한다.
        if (start!==f && f.value.length>=6 && f.value[0]===info.frame.magic &&
            f.value.length===6+f.value.readUInt16LE(2) && crc16(f.value.subarray(6))===f.value.readUInt16LE(4)) {
          discarded++; start=f; bytes=f.value; continue;
        }
        partial.set(key,{start,bytes});
        break;
      }
      const value=bytes.subarray(0,size), payload=value.subarray(6);
      if (crc16(payload)!==value.readUInt16LE(4)) {
        crcErrors++; bytes=bytes.subarray(1); continue;
      }
      if (start!==f) split++;
      valid.push({...start,value,payload,cmd:value[1],len:payload.length});
      bytes=bytes.subarray(size);
      start=f;
    }
  }
  valid.sort((a,b)=>a.i-b.i);
  return {valid,crcErrors,split,incomplete:partial.size+discarded};
}
function load(args) {
  const log=parse(require('node:fs').readFileSync(args[0]));
  const acl=handle(args,'--handle'), att=handle(args,'--att');
  const result=decode(log.frames.filter(f=>(acl===null||f.aclHandle===acl)&&(att===null||f.attHandle===att)));
  console.log('records='+log.records+' CRC_OK='+result.valid.length+' split='+result.split+
    ' CRC_error='+result.crcErrors+' incompleteBC='+result.incomplete);
  return result.valid;
}
module.exports={info,crc16,decode,load};
