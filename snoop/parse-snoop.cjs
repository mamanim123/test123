// dumpsys bluetooth_manager 안의 BTSNOOP_LOG_SUMMARY(base64+zlib)를 풀어 패킷을 찾는다.
// 사용: adb shell dumpsys bluetooth_manager | node snoop/parse-snoop.cjs
const zlib = require('zlib');

function readStdin() {
  return new Promise(res => {
    let d = '';
    process.stdin.on('data', c => d += c);
    process.stdin.on('end', () => res(d));
  });
}

function inflate(text) {
  const lines = text.split(/\r?\n/);
  let inside = false;
  const b64 = [];
  for (const l of lines) {
    if (l.includes('BEGIN:BTSNOOP_LOG_SUMMARY')) { inside = true; continue; }
    if (l.includes('END:BTSNOOP_LOG_SUMMARY')) { inside = false; break; }
    if (inside) b64.push(l.trim());
  }
  if (!b64.length) return null;
  const buf = Buffer.from(b64.join(''), 'base64');
  let off = -1;
  for (let i = 0; i < 64; i++) {
    if (buf[i] === 0x78 && [0x01, 0x5e, 0x9c, 0xda].includes(buf[i + 1])) { off = i; break; }
  }
  if (off < 0) return null;
  return zlib.inflateSync(buf.subarray(off));
}

const hex = b => b.toString('hex').match(/../g)?.join(' ') || '';
const count = (buf, pat) => {
  let c = 0, i = 0;
  while ((i = buf.indexOf(pat, i)) >= 0) { c++; i++; }
  return c;
};

(async () => {
  const text = await readStdin();
  const log = inflate(text);
  if (!log) { console.log('요약 없음'); return; }
  console.log('inflated=' + log.length);
  console.log('magic=' + hex(log.subarray(0, 16)));

  // 1) 안경 프로토콜 후보 패턴
  const pats = {
    'ab 55 (폰→안경)': Buffer.from('ab55', 'hex'),
    'ac 55 (안경→폰)': Buffer.from('ac55', 'hex'),
    'bc 73 (BLE 알림)': Buffer.from('bc73', 'hex'),
    '73 bc': Buffer.from('73bc', 'hex'),
  };
  for (const [name, pat] of Object.entries(pats)) {
    const c = count(log, pat);
    console.log(name + ' count=' + c);
    if (c) {
      let i = log.indexOf(pat);
      console.log('  first ctx: ' + hex(log.subarray(Math.max(0, i - 12), i + 40)));
    }
  }

  // 2) ASCII 로 보이는 16진 문자열(스누프 로그가 텍스트일 수도)
  const ascii = log.toString('latin1');
  const looksText = /[0-9a-fA-F]{2} [0-9a-fA-F]{2}/.test(ascii.slice(0, 2000));
  console.log('textMode=' + looksText);
  if (looksText) console.log(ascii.slice(0, 800));
})();
