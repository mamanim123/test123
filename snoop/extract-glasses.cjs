// 삼성 HCI 요약(base64+zlib) → 레코드 → 안경 프로토콜 프레임(BC 73 ...) 추출
// 사용: adb shell dumpsys bluetooth_manager | node snoop/extract-glasses.cjs
const zlib = require('zlib');
const fs = require('fs');
function readStdin() { return new Promise(r => { let d = ''; process.stdin.on('data', c => d += c); process.stdin.on('end', () => r(d)); }); }
function inflate(text) {
  const lines = text.split(/\r?\n/); let inside = false; const b64 = [];
  for (const l of lines) {
    if (l.includes('BEGIN:BTSNOOP_LOG_SUMMARY')) { inside = true; continue; }
    if (l.includes('END:BTSNOOP_LOG_SUMMARY')) { inside = false; break; }
    if (inside) b64.push(l.trim());
  }
  const buf = Buffer.from(b64.join(''), 'base64');
  let off = -1;
  for (let i = 0; i < 64; i++) if (buf[i] === 0x78 && [0x01, 0x5e, 0x9c, 0xda].includes(buf[i + 1])) { off = i; break; }
  return off < 0 ? null : zlib.inflateSync(buf.subarray(off));
}
const hex = b => b.toString('hex').match(/../g)?.join(' ') || '';

(async () => {
  const log = inflate(await readStdin());
  if (!log) { console.log('요약 없음'); return; }
  const out = [];
  out.push('# 삼성 HCI 요약 파싱 · ' + new Date().toISOString());
  out.push('# inflated=' + log.length + ' bytes');

  // 1) 레코드 순회 (8바이트 헤더: len u16 x2 + 4바이트 메타)
  let p = 0, recs = 0;
  const acl = [];
  while (p + 8 <= log.length) {
    const len = log.readUInt16LE(p);
    if (len === 0 || p + 8 + len > log.length) break;
    const data = log.subarray(p + 8, p + 8 + len);
    p += 8 + len; recs++;
    const kind = data[0] >> 4;
    if (kind === 2) acl.push({ rec: recs, dir: data[0] & 1, data });
  }
  out.push('# records=' + recs + ' acl=' + acl.length);

  // 2) ACL 레코드에서 안경 알림(BC 73) / 명령(AB 55, AC 55) 찾기
  const hits = [];
  for (const a of acl) {
    for (let i = 0; i + 2 < a.data.length; i++) {
      const b0 = a.data[i], b1 = a.data[i + 1];
      if ((b0 === 0xbc && b1 === 0x73) || (b0 === 0xab && b1 === 0x55) || (b0 === 0xac && b1 === 0x55)) {
        hits.push({ rec: a.rec, dir: a.dir ? 'R' : 'S', off: i, bytes: hex(a.data.subarray(Math.max(0, i - 4), i + 16)) });
      }
    }
  }
  out.push('# glassesFrames=' + hits.length);
  hits.forEach(h => out.push('#' + String(h.rec).padStart(5) + ' ' + h.dir + ' off=' + h.off + ' :: ' + h.bytes));

  // 3) 전체 ACL 목록(짧은 것 위주 = 제어 명령)
  out.push('');
  out.push('## 짧은 ACL 레코드(길이 20 이하)');
  acl.filter(a => a.data.length <= 20).slice(-200).forEach(a =>
    out.push('#' + String(a.rec).padStart(5) + ' ' + (a.dir ? 'R' : 'S') + ' len=' + a.data.length + ' :: ' + hex(a.data)));

  fs.writeFileSync('snoop/result-2026-12-22.txt', out.join('\n'), 'utf8');
  console.log(out.slice(0, 60).join('\n'));
  console.log('... saved snoop/result-2026-12-22.txt (' + out.length + ' lines)');
})();
