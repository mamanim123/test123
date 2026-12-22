// 저장된 디코딩 로그에서 안경 명령 후보 바이트를 찾는다.
// 사용: node snoop/find-commands.cjs
const fs = require('fs');
const log = fs.readFileSync('snoop/btsnoop-decoded-2026-12-22.bin');
const hex = b => b.toString('hex').match(/../g)?.join(' ') || '';
const pats = {
  'take photo 22 30': '2230',
  'open wifi 39 30': '3930',
  'get battery 17': '1700',
  'video start 02 01 14 01': '02011401',
  'video stop 02 01 15 01': '02011501',
  '0xFD bigdata': 'fd',
};
for (const [name, hx] of Object.entries(pats)) {
  const pat = Buffer.from(hx, 'hex');
  let i = 0, c = 0, first = -1;
  while ((i = log.indexOf(pat, i)) >= 0) { if (first < 0) first = i; c++; i++; if (c > 500) break; }
  console.log(name.padEnd(26) + ' count=' + c + (first >= 0 ? '  @' + first + ' :: ' + hex(log.subarray(Math.max(0, first - 6), first + 18)) : ''));
}
// 0x20/0x21 레코드 중 안경 서비스 핸들(fd..)만 추려 앞 40개
let p = 0, n = 0, rows = [];
while (p + 8 <= log.length) {
  const len = log.readUInt16LE(p);
  if (len === 0 || p + 8 + len > log.length) break;
  const d = log.subarray(p + 8, p + 8 + len);
  p += 8 + len; n++;
  const kind = d[0] >> 4;
  if (kind !== 2) continue;
  const handle = d.readUInt16LE(1);
  if ((handle & 0xff00) !== 0xfd00) continue;
  rows.push('#' + n + ' ' + ((d[0] & 1) ? 'R' : 'S') + ' h=0x' + handle.toString(16) + ' ' + hex(d.subarray(3)));
}
console.log('\n## 안경 서비스 핸들(fdxx) ACL ' + rows.length + '건');
rows.slice(0, 40).forEach(r => console.log(r));
