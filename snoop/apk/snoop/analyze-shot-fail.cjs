const snoopTime = require('./snoop-time.cjs');
const {photoTimeline:photoAck,snapshot}=require('../../../devices/protocols.json').find(p=>p.info?.photoTimeline).info;
// 촬영 성공/실패 5:5 의 조건 찾기 — 라이브(영상) 상태·직전 명령 대조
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

// 라이브 시작/중지 타임라인
const live = byTs.filter(f => f.dir === 'S' && f.cmd === 0x41 &&
  ['02 01 14 01', '02 01 15 01'].includes(hex(f.payload)));
console.log('=== 라이브 시작/중지 타임라인 ===');
live.forEach(f => console.log('  +' + (f.ts - T0).toFixed(2).padStart(9) + 's  ' +
  (hex(f.payload) === '02 01 14 01' ? '▶ 시작' : '■ 중지')));

const shots = byTs.filter(f => f.dir === 'S' && f.cmd === snapshot.control && hex(f.payload) === hex(Buffer.from(photoAck.cmd)));
function shotResponse(s) {
  return byTs.find(f=>f.ts>s.ts && f.ts<s.ts+1 && f.cmd===snapshot.control && f.dir==='R'
    && [photoAck.ackOk,photoAck.ackFail].includes(hex(f.payload)));
}
const rejected = shots.filter(s=>shotResponse(s)?.payload.toString('hex')===photoAck.ackFail.replaceAll(' ',''));

console.log('\n=== 촬영 10건의 상태 ===');
shots.forEach((s, n) => {
  const lastLive = live.filter(l => l.ts <= s.ts).pop();
  const streaming = lastLive && hex(lastLive.payload) === '02 01 14 01';
  const ack = shotResponse(s);
  const ackPayload = ack ? hex(ack.payload) : '없음';
  const ok = ackPayload === photoAck.ackOk;
  // 촬영 직전 30초 동안 앱이 보낸 명령
  const prev = byTs.filter(f => f.dir === 'S' && f.ts <= s.ts && f.ts > s.ts - 30)
    .map(f => hex(f.payload));
  // 라이브 중지 후 경과
  const stop = live.filter(l => hex(l.payload) === '02 01 15 01' && l.ts <= s.ts).pop();
  console.log('\n[' + (n + 1) + '] +' + (s.ts - T0).toFixed(2) + 's  →  ' + (!ack ? '응답 미확인' : ok ? '✅ 성공' : '❌ 실패'));
  console.log('    응답      : ' + ackPayload);
  console.log('    라이브 중 : ' + (streaming ? '예(스트리밍 중)' : '아니오'));
  if (stop) console.log('    중지 후   : ' + (s.ts - stop.ts).toFixed(1) + 's 경과');
  console.log('    직전 30초 : ' + (prev.length ? [...new Set(prev)].join(' / ') : '없음'));
});

// 실패 시점의 bc 73 알림 종류
console.log('\n=== 거부 응답 시점 ±5초 알림 ===');
rejected.forEach((s, n) => {
  const win = byTs.filter(f => f.cmd === 0x73 && f.ts > s.ts - 5 && f.ts < s.ts + 5);
  console.log('  [' + (n + 1) + '] ' + (win.length ? win.map(f => '+' + (f.ts - s.ts).toFixed(1) + 's ' + hex(f.payload)).join(' | ') : '없음'));
});
