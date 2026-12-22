// dumpsys bluetooth_manager 안의 BTSNOOP_LOG_SUMMARY(base64+zlib)를 풀어 ATT 프레임을 뽑는다.
// 사용: adb shell dumpsys bluetooth_manager | node btsnoop-dump.cjs [--all]
//       node btsnoop-dump.cjs < btsnoop_hci.log   (원본 btsnoop 파일을 그대로 넣어도 됨)
const zlib = require('zlib');
const fs = require('fs');
const all = process.argv.includes('--all');

function inflateSummary(text) {
  const lines = text.split(/\r?\n/);
  let inside = false;
  const b64 = [];
  for (const line of lines) {
    if (line.includes('BEGIN:BTSNOOP_LOG_SUMMARY')) { inside = true; continue; }
    if (line.includes('END:BTSNOOP_LOG_SUMMARY')) { inside = false; break; }
    if (inside) b64.push(line.trim());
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

function load(text) {
  if (text.startsWith('btsnoop')) return Buffer.from(text, 'latin1');
  return inflateSummary(text);
}

const ATT = { 0x52: 'WriteReq', 0x12: 'WriteCmd', 0x1b: 'Notify', 0x1d: 'Indicate',
              0x0b: 'ReadRsp', 0x13: 'WriteRsp', 0x0a: 'ReadReq' };

function parse(log) {
  const datalink = log.readUInt32BE(12);
  const h4 = datalink === 1002;
  let p = 16, n = 0;
  const rows = [];
  const seen = new Map();
  while (p + 24 <= log.length) {
    const orig = log.readUInt32BE(p);
    const incl = log.readUInt32BE(p + 4);
    const flags = log.readUInt32BE(p + 8);
    const sec = log.readUInt32BE(p + 16);
    const usec = log.readUInt32BE(p + 20);
    if (incl === 0 || p + 24 + incl > log.length) break;
    const data = log.subarray(p + 24, p + 24 + incl);
    p += 24 + incl;
    n++;
    const dir = (flags & 1) ? 'R' : 'S';
    let base = 0;
    if (h4) {
      if (data[0] !== 0x02) continue; // ACL 데이터만
      base = 1;
    }
    if (data.length < base + 8) continue;
    const aclLen = data.readUInt16LE(base + 2);
    if (aclLen < 4) continue;
    const cid = data.readUInt16LE(base + 6);
    if (cid !== 4) continue;          // ATT(4) 만
    const att = data.subarray(base + 8, base + 4 + aclLen);
    if (att.length < 3) continue;
    const op = att[0];
    if (!(op in ATT)) continue;
    const handle = att.readUInt16LE(1);
    const value = att.subarray(3);
    const hex = value.toString('hex').match(/../g)?.join(' ') || '';
    const key = dir + ' ' + ATT[op] + ' h=' + handle + ' ' + hex.slice(0, 24);
    seen.set(key, (seen.get(key) || 0) + 1);
    rows.push({ t: sec + usec / 1e6, dir, op: ATT[op], handle, hex, len: value.length });
  }
  return { datalink, h4, n, rows, seen };
}

const raw = fs.readFileSync(0);
const text = raw.toString('latin1');
const log = load(text);
if (!log) { console.log('BTSNOOP_LOG_SUMMARY 를 찾지 못했습니다.'); process.exit(1); }
const r = parse(log);
console.log('# btsnoop ' + log.length + ' bytes · datalink=' + r.datalink + ' · H4=' + r.h4 + ' · 레코드=' + r.n);
console.log('# ATT 프레임=' + r.rows.length);
console.log('\n## 반복 패턴 (횟수 내림차순)');
const sorted = [...r.seen.entries()].sort((a, b) => b[1] - a[1]);
for (const [k, v] of sorted.slice(0, all ? 400 : 60)) console.log(String(v).padStart(4) + '  ' + k);
console.log('\n## 최근 프레임 120개');
for (const x of r.rows.slice(-(all ? 4000 : 120))) {
  const ts = new Date(x.t * 1000).toISOString().slice(11, 23);
  console.log(ts + ' ' + x.dir + ' ' + x.op.padEnd(8) + ' h=' + String(x.handle).padEnd(5) + ' ' + x.hex);
}
