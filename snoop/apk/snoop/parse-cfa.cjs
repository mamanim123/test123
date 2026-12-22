const snoopTime = require('./snoop-time.cjs');
// 삼성 *#9900# 덤프의 btsnoop_hci_*.cfa (표준 btsnoop 파일) 파서
// 사용: node snoop/parse-cfa.cjs <파일.cfa> [--all] [--handle 0xfd57]
const fs = require('fs');

const ATT = {
  0x52: 'WriteReq', 0x12: 'WriteCmd', 0x1b: 'Notify', 0x1d: 'Indicate',
  0x0b: 'ReadRsp', 0x13: 'WriteRsp', 0x0a: 'ReadReq', 0x1e: 'NotifyMore',
  0x08: 'ReadByTypeReq', 0x09: 'ReadByTypeRsp', 0x10: 'ReadByGrpRsp',
  0x04: 'FindInfoReq', 0x05: 'FindInfoRsp', 0x01: 'ErrorRsp'
};
const hex = b => b.toString('hex').match(/../g)?.join(' ') || '';

function readBtsnoop(buf) {
  if (buf.toString('latin1', 0, 8) !== 'btsnoop\0') throw new Error('btsnoop 아님');
  const version = buf.readUInt32BE(8);
  const datalink = buf.readUInt32BE(12);
  let p = 16;
  const recs = [];
  while (p + 24 <= buf.length) {
    const origLen = buf.readUInt32BE(p);
    const inclLen = buf.readUInt32BE(p + 4);
    const flags = buf.readUInt32BE(p + 8);
    const ts = snoopTime(buf,p + 16);
    p += 24;
    if (p + inclLen > buf.length) break;
    const data = buf.subarray(p, p + inclLen);
    p += inclLen;
    recs.push({ origLen, inclLen, flags, ts, data });
  }
  return { version, datalink, recs };
}

// btsnoop flags: bit0 = 1 이면 수신(R), 0 이면 송신(S)
// datalink 1002 (HCI H4): data[0] = H4 packet type (0x02 = ACL)
function attFromAcl(acl) {
  // acl = [handle u16 (PB flags in high bits)][dlen u16][l2cap...]
  if (acl.length < 5) return null;
  const h = acl.readUInt16LE(0) & 0x0fff;
  const dlen = acl.readUInt16LE(2);
  if (acl.length < 4 + dlen) return null;
  const l2 = acl.subarray(4, 4 + dlen);
  if (l2.length < 4) return null;
  const cid = l2.readUInt16LE(2);
  if (cid !== 4) return null;           // ATT = 4
  const att = l2.subarray(4);
  if (att.length < 3) return null;
  const op = att[0];
  return { handle: h, op, name: ATT[op] || ('0x' + op.toString(16)),
           value: att.subarray(3), raw: att };
}

function main() {
  const args = process.argv.slice(2);
  const file = args.find(a => !a.startsWith('--'));
  const showAll = args.includes('--all');
  const hi = args.indexOf('--handle');
  const wantHandle = hi >= 0 ? args[hi + 1].toLowerCase() : null;

  const buf = fs.readFileSync(file);
  const { version, datalink, recs } = readBtsnoop(buf);
  console.log('file=' + file);
  console.log('btsnoop version=' + version + ' datalink=' + datalink + ' records=' + recs.length);
  const t0 = recs.length ? recs[0].ts : 0;
  console.log('time span: ' + new Date((recs[0]?.ts || 0)*1000).toISOString() +
              ' ~ ' + new Date((recs[recs.length - 1]?.ts || 0)*1000).toISOString());

  const frames = [];
  for (let i = 0; i < recs.length; i++) {
    const r = recs[i];
    if (r.data[0] !== 0x02) continue;            // ACL only
    const f = attFromAcl(r.data.subarray(1));
    if (!f) continue;
    const dir = (r.flags & 1) ? 'R' : 'S';
    const aclHandle = r.data.readUInt16LE(1) & 0x0fff;
    frames.push({ i, dir, aclHandle, attHandle: f.handle, op: f.name, value: f.value, ts: r.ts });
  }
  console.log('attFrames=' + frames.length);

  const sel = frames.filter(f => !wantHandle || ('0x' + f.attHandle.toString(16)) === wantHandle);
  console.log('selected=' + sel.length + (wantHandle ? ' handle=' + wantHandle : ''));

  // 핸들별 집계
  const byHandle = new Map();
  for (const f of sel) {
    const k = '0x' + f.attHandle.toString(16);
    const e = byHandle.get(k) || { n: 0, ops: new Set(), first: f, last: f };
    e.n++; e.ops.add(f.op); e.last = f;
    byHandle.set(k, e);
  }
  console.log('\n## 핸들별 요약');
  [...byHandle.entries()].sort((a, b) => b[1].n - a[1].n).forEach(([k, e]) => {
    console.log('  ' + k.padEnd(8) + String(e.n).padStart(5) + '  ops=' + [...e.ops].join(',') +
      '   last=' + hex(e.last.value).slice(0, 60));
  });

  // 값 패턴 집계
  const pat = new Map();
  for (const f of sel) {
    const k = '0x' + f.attHandle.toString(16) + ' ' + f.op + ' ' + hex(f.value);
    pat.set(k, (pat.get(k) || 0) + 1);
  }
  console.log('\n## 값 패턴 상위 60');
  [...pat.entries()].sort((a, b) => b[1] - a[1]).slice(0, 60)
    .forEach(([k, v]) => console.log(String(v).padStart(5) + '  ' + k.slice(0, 150)));

  if (showAll) {
    console.log('\n## 전체 프레임 (시간순)');
    sel.forEach(f => console.log(
      String(f.i).padStart(6) + ' +' + ((f.ts - t0) / 1000).toFixed(3).padStart(9) + 's ' +
      f.dir + ' 0x' + f.attHandle.toString(16).padEnd(6) + ' ' + f.op.padEnd(9) + ' ' + hex(f.value)));
  }

  // 안경 프로토콜 후보(AB 55 / AC 55) 검색
  console.log('\n## 프로토콜 매직 검색');
  const all = Buffer.concat(recs.map(r => r.data));
  for (const [name, pat2] of Object.entries({ 'ab55': 'ab55', 'ac55': 'ac55', 'ab 55': 'ab55', '22 30': '2230', '39 30': '3930' })) {
    const needle = Buffer.from(pat2, 'hex');
    let c = 0, i = 0;
    while ((i = all.indexOf(needle, i)) >= 0) { c++; i++; }
    console.log('  ' + name.padEnd(8) + ' count=' + c);
  }
}

main();
