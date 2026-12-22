// 삼성 HCI 요약(base64+zlib) → 8바이트 헤더 레코드 → ATT 프레임 추출
// 사용: adb shell dumpsys bluetooth_manager | node snoop/parse-att.cjs
const zlib = require('zlib');
function readStdin() { return new Promise(r => { let d = ''; process.stdin.on('data', c => d += c); process.stdin.on('end', () => r(d)); }); }
function inflate(text) {
  const lines = text.split(/\r?\n/); let inside = false; const b64 = [];
  for (const l of lines) {
    if (l.includes('BEGIN:BTSNOOP_LOG_SUMMARY')) { inside = true; continue; }
    if (l.includes('END:BTSNOOP_LOG_SUMMARY')) { inside = false; break; }
    if (inside) b64.push(l.trim());
  }
  if (!b64.length) return null;
  const buf = Buffer.from(b64.join(''), 'base64');
  let off = -1;
  for (let i = 0; i < 64; i++) if (buf[i] === 0x78 && [0x01, 0x5e, 0x9c, 0xda].includes(buf[i + 1])) { off = i; break; }
  return off < 0 ? null : zlib.inflateSync(buf.subarray(off));
}
const hex = b => b.toString('hex').match(/../g)?.join(' ') || '';
const ATT = { 0x52: 'WriteReq', 0x12: 'WriteCmd', 0x1b: 'Notify', 0x1d: 'Indicate',
              0x0b: 'ReadRsp', 0x13: 'WriteRsp', 0x0a: 'ReadReq', 0x1e: 'NotifyMore' };

(async () => {
  const log = inflate(await readStdin());
  let p = 0, recs = 0;
  const frames = [];
  const seen = new Map();
  while (p + 8 <= log.length) {
    const len = log.readUInt16LE(p);
    if (len === 0 || p + 8 + len > log.length) break;
    const data = log.subarray(p + 8, p + 8 + len);
    p += 8 + len; recs++;
    // 삼성 포맷: 앞 4바이트가 11 f1 2f ?? 같은 태그일 수 있다 → 휴리스틱으로 ATT 찾기
    for (let s = 0; s < Math.min(data.length, 20); s++) {
      // ACL: [handle u16][len u16][cid u16] = cid 4
      if (s + 8 > data.length) break;
      const aclLen = data.readUInt16LE(s + 2);
      if (aclLen < 4 || s + 4 + aclLen > data.length) continue;
      const cid = data.readUInt16LE(s + 4);
      if (cid !== 4) continue;
      const att = data.subarray(s + 6, s + 4 + aclLen);
      const op = att[0];
      if (!(op in ATT)) continue;
      const handle = att.readUInt16LE(1);
      const value = att.subarray(3);
      frames.push({ rec: recs, op: ATT[op], handle, value: hex(value) });
      const key = ATT[op] + ' h=' + handle + ' ' + hex(value).slice(0, 30);
      seen.set(key, (seen.get(key) || 0) + 1);
      break;
    }
  }
  console.log('records=' + recs + ' attFrames=' + frames.length);
  console.log('\n## 반복 패턴 상위 80');
  [...seen.entries()].sort((a, b) => b[1] - a[1]).slice(0, 80)
    .forEach(([k, v]) => console.log(String(v).padStart(4) + '  ' + k));
  console.log('\n## 최근 100 프레임');
  frames.slice(-100).forEach(f => console.log('#' + String(f.rec).padStart(5) + ' ' + f.op.padEnd(8) + ' h=' + String(f.handle).padEnd(5) + ' ' + f.value));
})();
