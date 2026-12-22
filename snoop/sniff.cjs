// SKY A1 BLE 스니핑 도우미 (한 줄로 사용)
//   node snoop/sniff.cjs snap before      지금 상태 저장
//   (폰에서 동작을 한 번 수행)
//   node snoop/sniff.cjs snap after
//   node snoop/sniff.cjs diff before after 새로 나타난 프레임만 출력
//   node snoop/sniff.cjs watch            저장→Enter 대기→저장→diff 를 한 번에
const { execSync } = require('child_process');
const zlib = require('zlib');
const fs = require('fs');
const path = require('path');

const DIR = path.join(__dirname, 'snaps');
const hex = b => b.toString('hex').match(/../g)?.join(' ') || '';

function dump() {
  return execSync('adb shell dumpsys bluetooth_manager', { maxBuffer: 64 * 1024 * 1024 }).toString('latin1');
}

function inflate(text) {
  const lines = text.split(/\r?\n/);
  let inside = false; const b64 = [];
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

// 레코드 = [len u16][len u16][meta u32][data...]
// data = [type u8][handle u16][len u8][payload...]   type>>4: 2=ACL
function frames(log) {
  const out = [];
  let p = 0, n = 0;
  while (p + 8 <= log.length) {
    const len = log.readUInt16LE(p);
    if (len === 0 || p + 8 + len > log.length) break;
    const d = log.subarray(p + 8, p + 8 + len);
    p += 8 + len; n++;
    if ((d[0] >> 4) !== 2) continue;
    const handle = d.readUInt16LE(1);
    const payload = d.subarray(3);
    out.push({ n, dir: (d[0] & 1) ? 'R' : 'S', handle, hex: hex(payload) });
  }
  return out;
}

function snap(name) {
  fs.mkdirSync(DIR, { recursive: true });
  const log = inflate(dump());
  if (!log) throw new Error('BTSNOOP_LOG_SUMMARY 없음 · 블루투스 HCI 로그가 켜져 있는지 확인');
  const fr = frames(log);
  fs.writeFileSync(path.join(DIR, name + '.bin'), log);
  fs.writeFileSync(path.join(DIR, name + '.txt'), fr.map(f => '#' + f.n + ' ' + f.dir + ' 0x' + f.handle.toString(16) + ' ' + f.hex).join('\n'), 'utf8');
  console.log('saved ' + name + ' · ' + log.length + ' bytes · ACL ' + fr.length + '건');
  return fr;
}

function load(name) {
  const f = path.join(DIR, name + '.txt');
  if (!fs.existsSync(f)) throw new Error('스냅샷 없음: ' + name + ' (먼저 snap ' + name + ')');
  return fs.readFileSync(f, 'utf8').split(/\r?\n/).filter(Boolean).map(l => {
    const m = l.match(/^#(\d+) (\w) (0x[0-9a-f]+) (.*)$/);
    return m ? { n: +m[1], dir: m[2], handle: m[3], hex: m[4] } : null;
  }).filter(Boolean);
}

function diff(a, b) {
  const A = load(a), B = load(b);
  const key = f => f.dir + ' ' + f.handle + ' ' + f.hex;
  const countA = new Map();
  for (const f of A) countA.set(key(f), (countA.get(key(f)) || 0) + 1);
  const fresh = [];
  for (const f of B) {
    const k = key(f), c = countA.get(k) || 0;
    if (c > 0) countA.set(k, c - 1); else fresh.push(f);
  }
  console.log('새 프레임 ' + fresh.length + '건 (A=' + A.length + ' B=' + B.length + ')');
  fresh.forEach(f => console.log('  ' + f.dir + ' ' + f.handle + ' ' + f.hex));
  return fresh;
}

const cmd = process.argv[2];
if (cmd === 'snap') snap(process.argv[3] || 'snap');
else if (cmd === 'diff') diff(process.argv[3] || 'before', process.argv[4] || 'after');
else if (cmd === 'watch') {
  snap('before');
  console.log('이제 폰에서 원하는 동작을 한 번 하세요(촬영/설정 변경). 끝나면 Enter...');
  process.stdin.resume();
  process.stdin.once('data', () => { snap('after'); diff('before', 'after'); process.exit(0); });
} else {
  console.log('사용법:\n  node snoop/sniff.cjs snap before\n  node snoop/sniff.cjs snap after\n  node snoop/sniff.cjs diff before after\n  node snoop/sniff.cjs watch');
}
