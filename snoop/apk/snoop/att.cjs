const snoopTime = require('./snoop-time.cjs');
const ops = new Map([[0x0a,'ReadReq'],[0x0b,'ReadRsp'],[0x12,'WriteReq'],[0x13,'WriteRsp'],
  [0x1b,'Notify'],[0x1d,'Indicate'],[0x52,'WriteCmd'],[0x16,'PrepareWriteReq'],[0x17,'PrepareWriteRsp']]);

function parse(buf) {
  if (buf.length < 16 || buf.toString('latin1',0,8) !== 'btsnoop\0' ||
      buf.readUInt32BE(8) !== 1 || buf.readUInt32BE(12) !== 1002)
    throw Error('btsnoop v1 HCI H4 파일이 필요합니다.');
  const frames = [], pending = new Map(), epochs = new Map();
  let records=0, first, last, incomplete=0, joined=0;
  for (let p=16; p<buf.length;) {
    if (p+24>buf.length) throw Error('잘린 레코드 헤더');
    const n=buf.readUInt32BE(p+4), dir=(buf.readUInt32BE(p+8)&1)?'R':'S';
    const ts=snoopTime(buf,p+16);
    first ??= ts;
    last=ts;
    records++;
    p+=24;
    if (p+n>buf.length) throw Error('잘린 레코드 '+records);
    const a=buf.subarray(p,p+n);
    p+=n;
    if (a[0]===4 && a[1]===5 && a.length>=7 && a[3]===0) {
      const h=a.readUInt16LE(4)&4095;
      for (const d of ['S','R']) if (pending.delete(d+h)) incomplete++;
      epochs.set(h,(epochs.get(h)||0)+1);
    }
    if (a[0]!==2 || a.length<5) continue;
    const h=a.readUInt16LE(1), aclHandle=h&4095, key=dir+aclHandle;
    const continuation=((h>>12)&3)===1;
    if (!continuation && pending.delete(key)) incomplete++;
    if (a.readUInt16LE(3)!==n-5) { pending.delete(key); incomplete++; continue; }
    const data=a.subarray(5);
    let pkt=pending.get(key);
    if (continuation) {
      if (!pkt) { incomplete++; continue; }
      pkt.parts.push(data);
      pkt.size+=data.length;
    } else {
      if (data.length<4) { incomplete++; continue; }
      pkt={i:records,ts,parts:[data],size:data.length,expected:4+data.readUInt16LE(0)};
    }
    if (pkt.size<pkt.expected) { pending.set(key,pkt); continue; }
    pending.delete(key);
    if (pkt.size!==pkt.expected) { incomplete++; continue; }
    const l2=Buffer.concat(pkt.parts);
    if (l2.readUInt16LE(2)!==4 || l2.length<5) continue;
    if (continuation) joined++;
    const op=l2[4], hasHandle=[0x0a,0x0c,0x12,0x16,0x17,0x1b,0x1d,0x52,0xd2].includes(op);
    if (hasHandle && l2.length<7) { incomplete++; continue; }
    frames.push({i:pkt.i,ts:pkt.ts,dir,aclHandle,epoch:epochs.get(aclHandle)||0,
      attHandle:hasHandle?l2.readUInt16LE(5):null,op,name:ops.get(op)||'0x'+op.toString(16),
      value:l2.subarray(hasHandle?7:5)});
  }
  frames.sort((a,b)=>a.i-b.i);
  return {records,first,last,frames,joined,incomplete:incomplete+pending.size};
}

function handle(args,key) {
  const i=args.indexOf(key);
  if (i<0) return null;
  if (!/^(?:0x[0-9a-f]+|[0-9]+)$/i.test(args[i+1])) throw Error(key+' 번호가 필요합니다.');
  return Number(args[i+1]);
}
module.exports={parse,handle};
