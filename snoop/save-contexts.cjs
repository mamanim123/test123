// 삼성 HCI 요약 → 압축 해제 로그 저장 + 안경 프로토콜 패턴 문맥 덤프
// 사용: adb shell dumpsys bluetooth_manager | node snoop/save-contexts.cjs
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
  if (!b64.length) return null;
  const buf = Buffer.from(b64.join(''), 'base64');
  let off = -1;
  for (let i = 0; i < 64; i++) if (buf[i] === 0x78 && [0x01, 0x5e, 0x9c, 0xda].includes(buf[i + 1])) { off = i; break; }
  return off < 0 ? null : zlib.inflateSync(buf.subarray(off));
}
const hex = b => b.toString('hex').match(/../g)?.join(' ') || '';

(async () => {
  const log = inflate(await readStdin());
  if (!log) { console.log('요약 없음'); return; }
  fs.writeFileSync('snoop/btsnoop-decoded-2026-12-22.bin', log);

  const out = [];
  out.push('# SKY A1 BLE 스니핑 결과 · ' + new Date().toISOString());
  out.push('# 원본: dumpsys bluetooth_manager 의 BTSNOOP_LOG_SUMMARY (base64 + zlib)');
  out.push('# 압축 해제 크기: ' + log.length + ' bytes  (snoop/btsnoop-decoded-2026-12-22.bin)');
  out.push('');

  // 1) 레코드 순회: [type u8][handle u16][len u8][payload...]
  let p = 0, recs = 0, acl = 0, evt = 0;
  const recList = [];
  while (p + 8 <= log.length) {
    const len = log.readUInt16LE(p);
    if (len === 0 || p + 8 + len > log.length) break;
    const data = log.subarray(p + 8, p + 8 + len);
    p += 8 + len; recs++;
    const kind = data[0] >> 4;
    if (kind === 2) acl++; else if (kind === 1) evt++;
    recList.push({ n: recs, data });
  }
  out.push('# 레코드=' + recs + ' (ACL=' + acl + ', 이벤트=' + evt + ')');
  out.push('');

  // 2) 안경 프로토콜 패턴 문맥
  const pats = { 'bc 73 (안경→폰 알림)': 'bc73', 'ab 55 (폰→안경)': 'ab55', 'ac 55 (안경→폰)': 'ac55' };
  for (const [name, hx] of Object.entries(pats)) {
    const pat = Buffer.from(hx, 'hex');
    const found = [];
    let i = 0;
    while ((i = log.indexOf(pat, i)) >= 0) {
      found.push(i);
      i++;
      if (found.length > 200) break;
    }
    out.push('## ' + name + ' · ' + found.length + '건');
    for (const pos of found.slice(0, 40)) {
      out.push('  @' + pos + ' :: ' + hex(log.subarray(Math.max(0, pos - 8), pos + 24)));
    }
    out.push('');
  }

  // 3) ACL 레코드 전부(길이 32 이하)
  out.push('## ACL 레코드 (길이 32 이하 전부)');
  recList.filter(r => (r.data[0] >> 4) === 2 && r.data.length <= 32).forEach(r =>
    out.push('#' + String(r.n).padStart(5) + ' ' + ((r.data[0] & 1) ? 'R' : 'S') + ' len=' + r.data.length + ' :: ' + hex(r.data)));

  fs.writeFileSync('snoop/result-2026-12-22.txt', out.join('\n'), 'utf8');
  console.log(out.slice(0, 50).join('\n'));
  console.log('... saved snoop/result-2026-12-22.txt');
})();
