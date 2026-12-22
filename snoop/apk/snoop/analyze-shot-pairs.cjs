const snoopTime = require('./snoop-time.cjs');
const {photoTimeline:photoAck,snapshot}=require('../../../devices/protocols.json').find(p=>p.info?.photoTimeline).info;
// 촬영 명령 1건마다 그 뒤 15초 안에 실제로 무슨 일이 일어났는지 확인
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

console.log('촬영 명령 ' + shots.length + '건\n');
shots.forEach((s, n) => {
  const win = byTs.filter(f => f.ts > s.ts && f.ts <= s.ts + 15);
  const alert02 = win.find(f => f.cmd === 0x73 && f.payload[0] === 0x02);
  const pages = win.filter(f => f.cmd === 0xfd && f.dir === 'S' && f.payload[0] === 0x01).length;
  const jpeg = win.find(f => f.cmd === 0xfd && f.dir === 'R' && hex(f.value).includes('ff d8 ff'));
  const ack = shotResponse(s);
  console.log('[' + (n + 1) + '] +' + (s.ts - T0).toFixed(2) + 's');
  console.log('    안경 접수응답 : ' + (ack ? hex(ack.payload) : '없음'));
  console.log('    kind=0x02 알림: ' + (alert02 ? '+' + (alert02.ts - s.ts).toFixed(2) + 's  ' + hex(alert02.payload) : '❌ 없음'));
  console.log('    JPEG 페이지   : 요청 ' + pages + '건' + (jpeg ? '  · JPEG 확인 ✅' : '  · JPEG 없음'));
  console.log('    15초 내 프레임: ' + win.length + '건');
});

// 촬영 명령 없이 kind=0x02 알림이 온 적이 있는지 (전체 재확인)
console.log('\n=== 앱 촬영명령 선행 없이 온 kind=0x02 ===');
const alerts = byTs.filter(f => f.cmd === 0x73 && f.payload[0] === 0x02);
let orphan = 0;
alerts.forEach(a => {
  const prev = shots.filter(s => s.ts <= a.ts).pop();
  if (!prev || a.ts - prev.ts > 10) { orphan++; console.log('  +' + (a.ts - T0).toFixed(2) + 's ' + hex(a.payload)); }
});
console.log('  → ' + orphan + '건 (0이면 모든 0x02 는 앱 명령 뒤에만 옴)');
