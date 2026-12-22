const snoopTime = require('./snoop-time.cjs');
// 버튼 단독 이벤트 / 설정값(bc 48) 상관 분석
// 사용: node analyze-button.cjs <파일.cfa> [--gap 10]
const fs = require('fs');

const hex = b => b.toString('hex').match(/../g)?.join(' ') || '';

function readBtsnoop(buf) {
  if (buf.toString('latin1', 0, 8) !== 'btsnoop\0') throw new Error('btsnoop 아님');
  let p = 16;
  const recs = [];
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
  const h = acl.readUInt16LE(0) & 0x0fff;
  const dlen = acl.readUInt16LE(2);
  if (acl.length < 4 + dlen) return null;
  const l2 = acl.subarray(4, 4 + dlen);
  if (l2.length < 4 || l2.readUInt16LE(2) !== 4) return null;
  const att = l2.subarray(4);
  if (att.length < 3) return null;
  return { handle: h, attHandle: att.readUInt16LE(1), op: att[0], value: att.subarray(3) };
}

const args = process.argv.slice(2);
const file = args.find(a => !a.startsWith('--'));
const gi = args.indexOf('--gap');
const GAP = gi >= 0 ? parseFloat(args[gi + 1]) : 10;

const recs = readBtsnoop(fs.readFileSync(file));
const frames = [];
recs.forEach((r, i) => {
  if (r.data[0] !== 0x02) return;
  const f = attFromAcl(r.data.subarray(1));
  if (!f) return;
  if (f.handle !== 0x40) return;
  if (f.value[0] !== 0xbc) return;
  const payload = f.value.subarray(6, 6 + f.value.readUInt16LE(2));
  frames.push({ i, dir: (r.flags & 1) ? 'R' : 'S', cmd: f.value[1], ts: r.ts, value: f.value, payload });
});
const T0 = frames.length ? frames[0].ts : 0;
const at = f => '+' + (f.ts - T0).toFixed(2).padStart(9) + 's';

console.log('file=' + file);
console.log('records=' + recs.length + '  bcFrames=' + frames.length + '  span=' + (frames.length ? (frames[frames.length - 1].ts - T0).toFixed(1) : 0) + 's');

// 1) bc 73 알림 종류별 집계
console.log('\n=== bc 73 (안경 -> 폰 알림) kind 분포 ===');
const kinds = new Map();
for (const f of frames.filter(f => f.cmd === 0x73)) {
  const k = f.payload[0];
  const e = kinds.get(k) || { n: 0, sample: [] };
  e.n++;
  const h = hex(f.payload);
  if (!e.sample.includes(h) && e.sample.length < 6) e.sample.push(h);
  kinds.set(k, e);
}
[...kinds.entries()].sort((a, b) => b[1].n - a[1].n).forEach(([k, e]) =>
  console.log('  kind=0x' + k.toString(16).padStart(2, '0') + '  n=' + String(e.n).padStart(4) + '  samples: ' + e.sample.join(' | ')));

// 2) 촬영 명령(S 02 01 01) 선행 여부로 bc 73 kind=0x02 분류
const shots = frames.filter(f => f.dir === 'S' && f.cmd === 0x41 && hex(f.payload) === '02 01 01');
console.log('\n=== 앱 촬영 명령(bc 41 / 02 01 01) ' + shots.length + '건 ===');
shots.forEach(s => console.log('  ' + at(s) + '  ' + hex(s.value).slice(0, 60)));

console.log('\n=== bc 73 kind=0x02 (촬영 알림) 전수 — 선행 촬영 명령과의 간격 ===');
frames.filter(f => f.cmd === 0x73 && f.payload[0] === 0x02).forEach(f => {
  const prev = shots.filter(s => s.ts <= f.ts).pop();
  const gap = prev ? (f.ts - prev.ts).toFixed(2) + 's' : 'NO-PRIOR-SHOT';
  console.log('  ' + at(f) + '  payload=' + hex(f.payload) + '  ← 직전 촬영명령 간격: ' + gap);
});

// 3) 촬영 명령 없이 온 bc 73 (버튼 단독 후보) — 모든 kind
console.log('\n=== 앱 명령(bc 41) 없이 ' + GAP + '초 이상 조용한 뒤 온 bc 73 알림 ===');
const sends = frames.filter(f => f.dir === 'S');
let found = 0;
for (const f of frames.filter(f => f.cmd === 0x73)) {
  const prevSend = sends.filter(s => s.ts <= f.ts).pop();
  const gap = prevSend ? f.ts - prevSend.ts : 9999;
  if (gap >= GAP) {
    found++;
    console.log('  ' + at(f) + '  kind=0x' + f.payload[0].toString(16).padStart(2, '0') + '  payload=' + hex(f.payload) +
      '  (직전 앱전송 ' + (prevSend ? gap.toFixed(1) + 's 전' : '없음') + ')');
  }
}
console.log('  → 해당 ' + found + '건');

// 4) bc 48 설정값 전수
console.log('\n=== bc 48 (설정값) 전수 ===');
frames.filter(f => f.cmd === 0x48).forEach(f =>
  console.log('  ' + at(f) + ' ' + f.dir + '  ' + hex(f.value).slice(0, 100)));

// 5) bc 45 전수(고유 payload)
console.log('\n=== bc 45 고유 payload ===');
const u45 = new Map();
frames.filter(f => f.cmd === 0x45).forEach(f => {
  const h = hex(f.payload);
  const e = u45.get(h) || { n: 0, dir: f.dir, first: at(f) };
  e.n++;
  u45.set(h, e);
});
[...u45.entries()].forEach(([h, e]) => console.log('  n=' + String(e.n).padStart(4) + ' ' + e.dir + ' first=' + e.first + '  ' + h));

// 6) 그 외 드문 명령 전수(값 포함)
console.log('\n=== bc 48/45/73/41/fd/40/47 외 모든 명령 ===');
const known = new Set([0x41, 0x48, 0x45, 0x73, 0xfd, 0x40, 0x47]);
const others = frames.filter(f => !known.has(f.cmd));
const seen = new Set();
others.forEach(f => {
  const key = f.cmd + ':' + hex(f.payload).slice(0, 40);
  if (seen.has(key)) return;
  seen.add(key);
  console.log('  ' + at(f) + ' ' + f.dir + '  bc ' + f.cmd.toString(16).padStart(2, '0') + '  ' + hex(f.value).slice(0, 110));
});
