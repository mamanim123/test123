const snoopTime = require('./snoop-time.cjs');
// btsnoop(.cfa) 에서 안경 제어 채널(ACL handle 0x40)의 'bc XX' 명령을 집계한다.
// 사용: node snoop/apk/snoop/cmd-summary.cjs <파일.cfa> [--handle 0x40] [--rare 8] [--cmd 0x22]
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
  let p = 16;
  const recs = [];
  while (p + 24 <= buf.length) {
    const origLen = buf.readUInt32BE(p);
    const inclLen = buf.readUInt32BE(p + 4);
    const flags = buf.readUInt32BE(p + 8);
    const ts = snoopTime(buf,p + 16);
    p += 24;
    if (p + inclLen > buf.length) break;
    recs.push({ origLen, inclLen, flags, ts, data: buf.subarray(p, p + inclLen) });
    p += inclLen;
  }
  return recs;
}

function attFromAcl(acl) {
  if (acl.length < 5) return null;
  const h = acl.readUInt16LE(0) & 0x0fff;
  const dlen = acl.readUInt16LE(2);
  if (acl.length < 4 + dlen) return null;
  const l2 = acl.subarray(4, 4 + dlen);
  if (l2.length < 4 || l2.readUInt16LE(2) !== 4) return null;
  const att = l2.subarray(4);
  if (att.length < 3) return null;
  return { handle: h, attHandle: att.readUInt16LE(1), op: att[0], value: att.subarray(3) };
}

function main() {
  const args = process.argv.slice(2);
  const file = args.find(a => !a.startsWith('--'));
  const argOf = (k, d) => { const i = args.indexOf(k); return i >= 0 ? args[i + 1] : d; };
  const wantHandle = argOf('--handle', '0x40').toLowerCase();
  const rareMax = parseInt(argOf('--rare', '8'), 10);
  const onlyCmd = argOf('--cmd', null);

  const recs = readBtsnoop(fs.readFileSync(file));
  const t0 = recs[0].ts;
  const frames = [];
  recs.forEach((r, i) => {
    if (r.data[0] !== 0x02) return;
    const f = attFromAcl(r.data.subarray(1));
    if (!f) return;
    if (('0x' + f.handle.toString(16)) !== wantHandle) return;
    if (f.value[0] !== 0xbc) return;               // 안경 프로토콜 프레임만
    frames.push({ i, attHandle: f.attHandle, dir: (r.flags & 1) ? 'R' : 'S', cmd: f.value[1],
                  len: f.value.readUInt16LE(2), value: f.value, ts: r.ts });
  });

  console.log('file=' + file + '  records=' + recs.length + '  bcFrames(ACL handle ' + wantHandle + ')=' + frames.length);
  for(const dir of ['S','R']) console.log(dir+' ATT handles: '+[...new Set(frames.filter(f=>f.dir===dir).map(f=>'0x'+f.attHandle.toString(16)))].join(', '));
  const span = frames.length ? (frames[frames.length - 1].ts - frames[0].ts) : 0;
  console.log('span=' + span.toFixed(1) + 's  from=' + new Date((t0 + (frames[0]?.ts - t0)) * 1000).toISOString());

  // 명령별 집계
  const byCmd = new Map();
  for (const f of frames) {
    const k = f.cmd;
    const e = byCmd.get(k) || { n: 0, dirs: new Set(), len: f.len, sample: f.value, first: f, last: f };
    e.n++; e.dirs.add(f.dir); e.last = f;
    byCmd.set(k, e);
  }
  console.log('\n## bc XX 명령 집계 (' + byCmd.size + '종)');
  [...byCmd.entries()].sort((a, b) => b[1].n - a[1].n).forEach(([c, e]) => {
    console.log('  bc ' + c.toString(16).padStart(2, '0') +
      '  n=' + String(e.n).padStart(5) +
      '  ' + [...e.dirs].join('') +
      '  len=' + e.len +
      '  sample=' + hex(e.sample).slice(0, 90));
  });

  // 드문 명령(버튼/설정 후보) 시간순
  const rare = frames.filter(f => byCmd.get(f.cmd).n <= rareMax);
  console.log('\n## 드문 명령 (n<=' + rareMax + ') 시간순 ' + rare.length + '건');
  rare.forEach(f => console.log(
    '  +' + (f.ts - frames[0].ts).toFixed(2).padStart(9) + 's ' + f.dir +
    '  bc ' + f.cmd.toString(16).padStart(2, '0') + '  ' + hex(f.value).slice(0, 120)));

  if (onlyCmd) {
    const want = parseInt(onlyCmd, 16);
    console.log('\n## bc ' + want.toString(16) + ' 전체 시간순');
    frames.filter(f => f.cmd === want).forEach(f => console.log(
      '  +' + (f.ts - frames[0].ts).toFixed(2).padStart(9) + 's ' + f.dir + '  ' + hex(f.value).slice(0, 120)));
  }
}

main();
