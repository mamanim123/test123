// 화면에 "이걸 눌러주세요"를 띄우고, 그 사이 새로 생긴 BLE 프레임을 자동으로 잡아 저장한다.
// 사용: node snoop/capture.cjs <이름> "<안내문>" [--sec 90]
//   예: node snoop/capture.cjs shutter "안경 오른쪽 버튼을 한 번 눌러 사진을 찍어 주세요"
// 결과: snoop/captures/<이름>-<시각>.txt
const { execSync, spawn } = require('child_process');
const zlib = require('zlib');
const fs = require('fs');
const path = require('path');

const OUT = path.join(__dirname, 'captures');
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
const frames = log => require('./summary.cjs').frames(log, true);
function snapNow() {
  const log = inflate(dump());
  if (!log) throw new Error('BTSNOOP_LOG_SUMMARY 없음');
  return { log, fr: frames(log) };
}
const sig = f => f.dir + ' ' + f.handle + ' ' + f.hex;
function newFrames(before, after) {
  // 스누프 버퍼는 롤링이라 앞쪽이 밀려난다 → after 의 앞부분이 before 의 꼬리와 겹친다.
  // 겹치는 길이를 찾아 그 뒤만 새 프레임으로 본다.
  const a = before.map(sig), b = after.map(sig);
  const max = Math.min(a.length, b.length);
  for (let k = max; k >= 5; k--) {
    let ok = true;
    for (let t = 0; t < k; t++) if (a[a.length - k + t] !== b[t]) { ok = false; break; }
    if (ok) return after.slice(k);
  }
  // 겹치는 꼬리가 없으면(로그가 통째로 새로워짐) 기존 다중집합 차감
  const m = new Map();
  for (const f of before) { const k = sig(f); m.set(k, (m.get(k) || 0) + 1); }
  const out = [];
  for (const f of after) {
    const k = sig(f), c = m.get(k) || 0;
    if (c > 0) m.set(k, c - 1); else out.push(f);
  }
  return out;
}
// 화면 팝업(비동기). 한글은 UTF-8 파일로 넘기고 ps1 은 영문만 읽는다.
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

const name = process.argv[2] || 'action';
const prompt = process.argv[3] || '지금 하려는 동작을 한 번 해 주세요.';
const si = process.argv.indexOf('--sec');
const limitSec = si > 0 ? Number(process.argv[si + 1]) : 90;
// CRC 검증을 통과한 제어 데이터만 표시한다.

(async () => {
  fs.mkdirSync(OUT, { recursive: true });
  console.log('[1/3] 기준 상태 저장 중…');
  const base = snapNow();
  console.log('      CRC 통과 명령 ' + base.fr.length + '건');
  console.log('[2/3] 화면에 안내를 띄웠습니다 → ' + prompt);
  popup('MaMa 스니핑', prompt + '\n\n지금 바로 동작해 주세요. 이 창은 닫아도 됩니다.', limitSec);

  const t0 = Date.now();
  const seen = new Map();
  let last = null, hitAt = 0;
  while (Date.now() - t0 < limitSec * 1000) {
    await new Promise(r => setTimeout(r, 1000));
    let cur;
    try { cur = snapNow(); } catch (e) { continue; }
    last = cur;
    for (const f of newFrames(base.fr, cur.fr)) {
      const k = f.dir + ' ' + f.handle + ' ' + f.hex;
      if (seen.has(k)) continue;
      seen.set(k, f);
      if (!hitAt) { hitAt = Date.now(); console.log('   (감지) ' + k); }
    }
    // 처음 잡은 뒤 4초 더 모은다
    if (hitAt && Date.now() - hitAt > 4000) break;
  }
  const found = [...seen.values()];
  if (!found.length) {
    console.log('[3/3] ' + limitSec + '초 동안 새 제어 프레임이 없었습니다.');
    console.log('   → 순환 요약에는 안경 데이터가 빠질 수 있습니다. 전체 HCI 덤프와 비교하세요.');
    process.exit(2);
  }
  const stamp = new Date().toISOString().replace(/[:.]/g, '-').slice(0, 19);
  const file = path.join(OUT, name + '-' + stamp + '.txt');
  const lines = [];
  lines.push('# 캡처: ' + name + ' · ' + new Date().toISOString());
  lines.push('# 안내문: ' + prompt);
  lines.push('# 기준 CRC 통과 명령=' + base.fr.length + ' · 이후 CRC 통과 명령=' + last.fr.length + ' · 새 프레임=' + found.length);
  lines.push('');
  lines.push('## 새로 생긴 프레임');
  found.forEach(f => lines.push('  ' + f.dir + ' ' + f.handle + ' ' + f.hex));
  lines.push('');
  lines.push('## 이번 스냅샷 전체 (CRC 통과 명령)');
  last.fr.forEach(f => lines.push('#' + f.n + ' ' + f.dir + ' ' + f.handle + ' ' + f.hex));
  fs.writeFileSync(file, lines.join('\n'), 'utf8');
  fs.writeFileSync(path.join(OUT, name + '-' + stamp + '.bin'), last.log);

  console.log('[3/3] 새 프레임 ' + found.length + '건');
  found.forEach(f => console.log('   ' + f.dir + ' ' + f.handle + ' ' + f.hex));
  console.log('저장: ' + file);
})();
