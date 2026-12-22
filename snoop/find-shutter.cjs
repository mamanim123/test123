// 캡처한 .bin 에서 안경 제어 프레임(0xfdxx/0xfcxx)을 페이로드별로 세어 보여준다.
// 사용: node snoop/find-shutter.cjs <파일.bin> [--frames]
const fs = require('fs');
const file = process.argv[2];
if (!file) { console.log('사용: node snoop/find-shutter.cjs snoop/captures/xxx.bin'); process.exit(1); }
const b = fs.readFileSync(file);
const hex = x => x.toString('hex').match(/../g)?.join(' ') || '';
const showFrames = process.argv.includes('--frames');

// 1) 원시 바이트 패턴
const pats = {
  'take photo 22 30': '2230',
  'open wifi 39 30': '3930',
  'shutter 02 01 01': '020101',
  'vision 02 01 06': '020106',
  'AB 55': 'ab55', 'AC 55': 'ac55',
};
console.log('## 원시 바이트 검색 (' + file + ', ' + b.length + ' bytes)');
for (const [name, hx] of Object.entries(pats)) {
  const pat = Buffer.from(hx, 'hex');
  let i = 0, c = 0, first = -1;
  while ((i = b.indexOf(pat, i)) >= 0) { if (first < 0) first = i; c++; i++; if (c > 999) break; }
  console.log('  ' + name.padEnd(20) + ' count=' + String(c).padStart(4) +
    (first >= 0 ? '  @' + first + ' :: ' + hex(b.subarray(Math.max(0, first - 8), first + 20)) : ''));
}

// 2) 레코드 순회 → 안경 핸들 페이로드 집계
let p = 0, n = 0;
const seen = new Map();
const list = [];
while (p + 8 <= b.length) {
  const len = b.readUInt16LE(p);
  if (len === 0 || p + 8 + len > b.length) break;
  const d = b.subarray(p + 8, p + 8 + len);
  p += 8 + len; n++;
  if ((d[0] >> 4) !== 2) continue;
  const handle = d.readUInt16LE(1);
  if ((handle & 0xff00) !== 0xfd00 && (handle & 0xff00) !== 0xfc00) continue;
  const pl = d.subarray(3);
  const k = '0x' + handle.toString(16) + '  ' + hex(pl);
  seen.set(k, (seen.get(k) || 0) + 1);
  list.push('#' + n + ' ' + ((d[0] & 1) ? 'R' : 'S') + ' ' + k);
}
console.log('\n## 안경 핸들(fd/fc) 페이로드 (레코드 ' + n + '개 중 ' + list.length + '건)');
[...seen.entries()].sort((a, b) => b[1] - a[1]).slice(0, 30)
  .forEach(([k, v]) => console.log('  ' + String(v).padStart(4) + '  ' + k));
if (showFrames) {
  console.log('\n## 시간순');
  list.forEach(l => console.log('  ' + l));
}
