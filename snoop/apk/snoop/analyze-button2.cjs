const snoopTime = require('./snoop-time.cjs');
// 시간 정렬 기준 재분석: 버튼 단독 이벤트 후보 + 미확인 프레임
const fs = require('fs');
const hex = b => b.toString('hex').match(/../g)?.join(' ') || '';

function readBtsnoop(buf) {
  let p = 16; const recs = [];
  while (p + 24 <= buf.length) {
    const inclLen = buf.readUInt32BE(p + 4);
    const flags = buf.readUInt32BE(p + 8);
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

const file = process.argv[2];
const recs = readBtsnoop(fs.readFileSync(file));
console.log('records=' + recs.length);
console.log('첫 레코드 ts=' + recs[0].ts.toFixed(3) + '  마지막 ts=' + recs[recs.length - 1].ts.toFixed(3));
// 시간 역행 지점(세그먼트 경계) 찾기
let back = 0, lastTs = recs[0].ts, segs = [[0, recs[0].ts]];
for (let i = 1; i < recs.length; i++) {
  if (recs[i].ts < lastTs - 1) { back++; segs.push([i, recs[i].ts]); }
  lastTs = recs[i].ts;
}
console.log('시간 역행 ' + back + '회  세그먼트 ' + segs.length + '개: ' + segs.slice(0, 8).map(s => '#' + s[0] + '@' + s[1].toFixed(0)).join(' '));

const frames = [];
recs.forEach((r, i) => {
  if (r.data[0] !== 0x02) return;
  const f = attFromAcl(r.data.subarray(1));
  if (!f || f.handle !== 0x40 || f.value[0] !== 0xbc) return;
  frames.push({ i, dir: (r.flags & 1) ? 'R' : 'S', cmd: f.value[1], ts: r.ts,
                value: f.value, payload: f.value.subarray(6, 6 + f.value.readUInt16LE(2)) });
});
// 레코드 순서 유지하되, 시간 정렬본도 준비
const byTs = [...frames].sort((a, b) => a.ts - b.ts);
const T0 = byTs[0].ts;
const at = f => '+' + (f.ts - T0).toFixed(2).padStart(9) + 's';

const shots = byTs.filter(f => f.dir === 'S' && f.cmd === 0x41 && hex(f.payload) === '02 01 01');
console.log('\n=== bc 73 kind=0x02 vs 직전 촬영명령 (시간정렬) ===');
byTs.filter(f => f.cmd === 0x73 && f.payload[0] === 0x02).forEach(f => {
  const prev = shots.filter(s => s.ts <= f.ts).pop();
  console.log('  ' + at(f) + ' payload=' + hex(f.payload) +
    '  직전 촬영명령=' + (prev ? at(prev) + ' (간격 ' + (f.ts - prev.ts).toFixed(2) + 's)' : '없음'));
});
console.log('  촬영명령 총 ' + shots.length + '건, kind=0x02 알림 총 ' +
  byTs.filter(f => f.cmd === 0x73 && f.payload[0] === 0x02).length + '건');

// 앱이 60초 이상 아무것도 안 보낸 구간에 도착한 알림 = 버튼/하드웨어 단독 이벤트 후보
console.log('\n=== 앱 전송이 60초 이상 없던 구간의 알림 (하드웨어 단독 후보) ===');
const sends = byTs.filter(f => f.dir === 'S');
const cand = [];
for (const f of byTs.filter(f => f.cmd === 0x73)) {
  const prev = sends.filter(s => s.ts <= f.ts).pop();
  const gap = prev ? f.ts - prev.ts : 1e9;
  if (gap >= 60) cand.push({ f, gap, prev });
}
// 같은 kind 연속은 접어서 표시
let lastKind = -1;
cand.forEach(({ f, gap, prev }) => {
  const k = f.payload[0];
  if (k === lastKind && k !== 0x02 && k !== 0x26) return;
  lastKind = k;
  console.log('  ' + at(f) + '  kind=0x' + k.toString(16).padStart(2, '0') + '  ' + hex(f.payload) +
    '   (직전 앱전송 ' + (gap > 1e8 ? '없음' : gap.toFixed(1) + 's 전') + ')');
});

// kind=0x26 전수 + 전후 5프레임 문맥
console.log('\n=== bc 73 kind=0x26 전수 + 문맥 ===');
byTs.filter(f => f.cmd === 0x73 && f.payload[0] === 0x26).forEach(f => {
  const idx = byTs.indexOf(f);
  console.log('  ---- ' + at(f));
  byTs.slice(Math.max(0, idx - 3), idx + 3).forEach(g =>
    console.log('    ' + (g === f ? '>>' : '  ') + ' ' + at(g) + ' ' + g.dir + ' bc ' + g.cmd.toString(16).padStart(2, '0') + ' ' + hex(g.value).slice(0, 80)));
});

// bc ad / bc 01 등 미확인 프레임 문맥
console.log('\n=== 미확인 프레임 문맥 (bc ad / bc 01) ===');
byTs.filter(f => f.cmd === 0xad || f.cmd === 0x01).forEach(f => {
  const idx = byTs.indexOf(f);
  console.log('  ---- ' + at(f) + ' ' + f.dir + ' bc ' + f.cmd.toString(16) + ' ' + hex(f.value).slice(0, 100));
  byTs.slice(Math.max(0, idx - 3), idx + 3).forEach(g =>
    console.log('    ' + (g === f ? '>>' : '  ') + ' ' + at(g) + ' ' + g.dir + ' bc ' + g.cmd.toString(16).padStart(2, '0') + ' ' + hex(g.value).slice(0, 80)));
});

// bc 48 세션별 값 (연결 1회당 3종) — 값 변화 여부 확인
console.log('\n=== bc 48 값 세션별 (연결 간격 30초 이상이면 새 세션) ===');
let prev48 = null, sess = 0;
byTs.filter(f => f.cmd === 0x48 && f.dir === 'S').forEach(f => {
  if (!prev48 || f.ts - prev48.ts > 30) { sess++; console.log('  -- 세션 ' + sess + ' @' + at(f)); }
  prev48 = f;
  console.log('     ' + at(f) + '  ' + hex(f.value));
});
