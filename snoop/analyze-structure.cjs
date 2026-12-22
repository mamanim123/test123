// 압축 해제된 삼성 HCI 요약 데이터의 레코드 구조를 추정한다.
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
(async () => {
  const log = inflate(await readStdin());
  console.log('len=' + log.length);
  console.log('head64: ' + hex(log.subarray(0, 64)));
  // 가설: 헤더 16바이트 + 페이로드 len
  for (const hdr of [8, 12, 16, 20, 24]) {
    let p = 0, ok = 0, n = 0;
    while (p + hdr + 2 <= log.length && n < 5000) {
      const l1 = log.readUInt16LE(p);
      const l2 = log.readUInt16LE(p + 2);
      if (l1 === 0 || l1 > 4096) break;
      n++;
      if (l1 === l2) ok++;
      p += hdr + l1;
    }
    console.log('hdr=' + hdr + ' records=' + n + ' lenMatch=' + ok + ' endP=' + p + '/' + log.length);
  }
  // uint32 BE 버전
  for (const hdr of [16, 20, 24]) {
    let p = 0, n = 0;
    while (p + hdr <= log.length && n < 5000) {
      const l = log.readUInt32BE(p);
      if (l === 0 || l > 8192) break;
      n++; p += hdr + l;
    }
    console.log('BE hdr=' + hdr + ' records=' + n + ' endP=' + p);
  }
})();
