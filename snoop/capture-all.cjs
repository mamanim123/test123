// 사용: node snoop/capture-all.cjs <이름> "<안내문>" [--sec 60]
// capture.cjs 와 달리 핸들 필터 없이 '모든 새 프레임'을 실시간으로 찍는다.
// → 안경 버튼 알림이 0xfd/0xfc 가 아닌 다른 핸들로 와도 잡힌다.
const { execSync, spawn } = require('child_process');
const fs = require('fs');
const path = require('path');
const zlib = require('zlib');

const OUT = path.join(__dirname, 'captures');
const hex = b => b.toString('hex').replace(/(..)(?!$)/g, '$1 ').trim();

function dump() {
  return execSync('adb shell dumpsys bluetooth_manager', { maxBuffer: 1 << 26, encoding: 'latin1' });
}
function inflate(text) {
  const b64 = [];
  let inside = false;
  for (const l of text.split(/\r?\n/)) {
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
function frames(log) {
  const out = [];
  let p = 0, n = 0;
  while (p + 8 <= log.length) {
    const len = log.readUInt16LE(p);
    if (len === 0 || p + 8 + len > log.length) break;
    const d = log.subarray(p + 8, p + 8 + len);
    p += 8 + len; n++;
    if ((d[0] >> 4) !== 2) continue;
    out.push({ n, dir: (d[0] & 1) ? 'R' : 'S', handle: '0x' + d.readUInt16LE(1).toString(16), hex: hex(d.subarray(3)) });
  }
  return out;
}
function snapNow() {
  const log = inflate(dump());
  if (!log) throw new Error('BTSNOOP_LOG_SUMMARY 없음');
  return { log, fr: frames(log) };
}
const sig = f => f.dir + ' ' + f.handle + ' ' + f.hex;
function newFrames(before, after) {
  const a = before.map(sig), b = after.map(sig);
  const max = Math.min(a.length, b.length);
  for (let k = max; k >= 5; k--) {
    let ok = true;
    for (let t = 0; t < k; t++) if (a[a.length - k + t] !== b[t]) { ok = false; break; }
    if (ok) return after.slice(k);
  }
  const m = new Map();
  for (const f of before) { const k = sig(f); m.set(k, (m.get(k) || 0) + 1); }
  const out = [];
  for (const f of after) {
    const k = sig(f), c = m.get(k) || 0;
    if (c > 0) m.set(k, c - 1); else out.push(f);
  }
  return out;
}
function popup(title, msg, sec) {
  try {
    const f = path.join(__dirname, 'popup-msg.txt');
    fs.writeFileSync(f, title + '\n' + msg, 'utf8');
    spawn('powershell', ['-NoProfile', '-ExecutionPolicy', 'Bypass', '-File',
      path.join(__dirname, 'popup.ps1'), '-Path', f, '-Seconds', String(sec || 90)],
      { detached: true, stdio: 'ignore' }).unref();
    return true;
  } catch (e) { return false; }
}

const name = process.argv[2] || 'all';
const prompt = process.argv[3] || '지금 하려는 동작을 한 번 해 주세요.';
const si = process.argv.indexOf('--sec');
const limitSec = si > 0 ? Number(process.argv[si + 1]) : 60;

(async () => {
  fs.mkdirSync(OUT, { recursive: true });
  const base = snapNow();
  console.log('[1/3] 기준 ACL ' + base.fr.length + '건');
  popup('MaMa 스니핑', prompt + '\n\n지금 바로 동작해 주세요. 이 창은 닫아도 됩니다.', limitSec);
  // 폰 알림으로도 같은 안내를 띄운다(폰만 보고 있어도 보이게).
  try {
    execSync('adb shell cmd notification post -S bigtext -t "MaMa 스니핑" mama_sniff "' + prompt + '"', { stdio: 'ignore' });
  } catch (e) { /* 알림 실패는 무시 */ }
  console.log('[2/3] 팝업 표시(PC 창 + 폰 알림) → ' + prompt);

  const t0 = Date.now();
  const rows = [];
  let last = null, tick = 0;
  while (Date.now() - t0 < limitSec * 1000) {
    await new Promise(r => setTimeout(r, 1000));
    let cur;
    try { cur = snapNow(); } catch (e) { continue; }
    last = cur;
    if (++tick % 10 === 0) console.log('   … ' + ((Date.now() - t0) / 1000).toFixed(0) + 's 경과 · 새 프레임 ' + rows.length + '건');
    for (const f of newFrames(base.fr, cur.fr)) {
      const k = sig(f);
      if (rows.some(r => r.k === k)) continue;
      rows.push({ k, f, at: ((Date.now() - t0) / 1000).toFixed(1) });
      console.log('  +' + ((Date.now() - t0) / 1000).toFixed(1) + 's  ' + k);
    }
  }
  const stamp = new Date().toISOString().replace(/[:.]/g, '-').slice(0, 19);
  const file = path.join(OUT, name + '-' + stamp + '.txt');
  const lines = ['# 캡처(전체 핸들): ' + name + ' · ' + new Date().toISOString(),
    '# 안내문: ' + prompt,
    '# 기준 ACL=' + base.fr.length + ' · 이후 ACL=' + (last ? last.fr.length : 0) + ' · 새 프레임=' + rows.length, ''];
  rows.forEach(r => lines.push('+' + r.at + 's  ' + r.k));
  lines.push('', '## 이번 스냅샷 전체 (ACL)');
  if (last) last.fr.forEach(f => lines.push('#' + f.n + ' ' + f.dir + ' ' + f.handle + ' ' + f.hex));
  fs.writeFileSync(file, lines.join('\n'), 'utf8');
  if (last) fs.writeFileSync(path.join(OUT, name + '-' + stamp + '.bin'), last.log);
  console.log('[3/3] 새 프레임 ' + rows.length + '건 · 저장: ' + file);
})();
