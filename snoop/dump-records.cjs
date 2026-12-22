// 레코드 원문 앞부분을 그대로 찍어 구조를 눈으로 확인한다.
const zlib = require('zlib');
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
  return zlib.inflateSync(buf.subarray(off));
}
const hex = b => b.toString('hex').match(/../g)?.join(' ') || '';
(async () => {
  const log = inflate(await readStdin());
  let p = 0, n = 0;
  while (p + 8 <= log.length && n < 25) {
    const len = log.readUInt16LE(p);
    if (len === 0 || p + 8 + len > log.length) break;
    const data = log.subarray(p + 8, p + 8 + len);
    console.log('#' + (++n) + ' len=' + len + ' :: ' + hex(data.subarray(0, 48)));
    p += 8 + len;
  }
})();
