const snoopTime = require('./snoop-time.cjs');
const {photoTimeline:photoAck,snapshot}=require('../../../devices/protocols.json').find(p=>p.info?.photoTimeline).info;
// 촬영 실패 순간의 전후 문맥(±4초) 원문 덤프
const fs = require('fs');
const hex = b => b.toString('hex').match(/../g)?.join(' ') || '';

function readBtsnoop(buf) {
  let p = 16; const recs = [];
  while (p + 24 <= buf.length) {
    const inclLen = buf.readUInt32BE(p + 4), flags = buf.readUInt32BE(p + 8);
    const ts = snoopTime(buf,p + 16);
    p += 24;
    if (p + inclLen > buf.length) break;
    recs.push({ flags, ts, data: buf.subarray(p, p + inclLen) });
    p += inclLen;
  }
  return recs;
}
function attFromAcl(acl) {
  if (acl.length < 5) return null;
  const h = acl.readUInt16LE(0) & 0x0fff, dlen = acl.readUInt16LE(2);
  if (acl.length < 4 + dlen) return null;
  const l2 = acl.subarray(4, 4 + dlen);
  if (l2.length < 4 || l2.readUInt16LE(2) !== 4) return null;
  const att = l2.subarray(4);
  if (att.length < 3) return null;
  return { handle: h, attHandle: att.readUInt16LE(1), op: att[0], value: att.subarray(3) };
}

const recs = readBtsnoop(fs.readFileSync(process.argv[2]));
const frames = [];
recs.forEach((r, i) => {
  if (r.data[0] !== 0x02) return;
  const f = attFromAcl(r.data.subarray(1));
  if (!f || f.handle !== 0x40 || f.value[0] !== 0xbc) return;
  frames.push({ i, dir: (r.flags & 1) ? 'R' : 'S', cmd: f.value[1], ts: r.ts,
                value: f.value, payload: f.value.subarray(6, 6 + f.value.readUInt16LE(2)) });
});
const byTs = frames.sort((a, b) => a.ts - b.ts);
const T0 = byTs[0].ts;
const shots = byTs.filter(f => f.dir === 'S' && f.cmd === snapshot.control && hex(f.payload) === hex(Buffer.from(photoAck.cmd)));
function shotResponse(s) {
  return byTs.find(f=>f.ts>s.ts && f.ts<s.ts+1 && f.cmd===snapshot.control && f.dir==='R'
    && [photoAck.ackOk,photoAck.ackFail].includes(hex(f.payload)));
}
const rejected = shots.filter(s=>shotResponse(s)?.payload.toString('hex')===photoAck.ackFail.replaceAll(' ',''));


const targets = [...new Set([shots.indexOf(rejected[0]),shots.indexOf(rejected.at(-1)),shots.indexOf(rejected.at(-1))+1])].filter(i=>i>=0 && i<shots.length && rejected.length);
targets.forEach(t => {
  const s = shots[t];
  console.log('\n======== ' + (t + 1) + '번 촬영 +' + (s.ts - T0).toFixed(2) + 's ========');
  byTs.filter(f => f.ts > s.ts - 4 && f.ts < s.ts + 4).forEach(f => {
    console.log('  +' + (f.ts - T0).toFixed(2).padStart(9) + 's ' + f.dir + ' bc ' + f.cmd.toString(16).padStart(2, '0') + '  ' + hex(f.value).slice(0, 96));
  });
});

// 촬영 명령 간격(연속 재시도 여부)
console.log('\n=== 촬영 명령 간격 ===');
shots.forEach((s, n) => {
  const gap = n ? (s.ts - shots[n - 1].ts).toFixed(1) + 's' : '-';
  const ack = shotResponse(s);
  const ok = ack && hex(ack.payload) === photoAck.ackOk;
  console.log('  [' + (n + 1) + '] +' + (s.ts - T0).toFixed(2).padStart(9) + 's  ' + (!ack ? '응답 미확인' : ok ? '성공' : '실패') + '  앞 촬영과 간격 ' + gap);
});
