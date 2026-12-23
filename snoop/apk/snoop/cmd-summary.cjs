// node cmd-summary.cjs FILE [--handle ACL] [--att ATT] [--rare 8] [--cmd HEX]
const {load}=require('./bc.cjs');
const hex=b=>b.toString('hex').match(/../g)?.join(' ')||'';
function main() {
  const args=process.argv.slice(2);
  const frames=load(args);
  if (!frames.length) return;
  for (const h of new Set(frames.map(f=>f.aclHandle))) {
    for (const dir of ['S','R']) {
      const handles=frames.filter(f=>f.aclHandle===h && f.dir===dir).map(f=>'0x'+f.attHandle.toString(16));
      console.log('ACL 0x'+h.toString(16),dir,'ATT handles:',[...new Set(handles)].join(', '));
    }
  }
  const t0=frames[0].ts;
  const argOf = (k, d) => { const i = args.indexOf(k); return i >= 0 ? args[i + 1] : d; };
  const rareMax = parseInt(argOf('--rare', '8'), 10);
  const onlyCmd = argOf('--cmd', null);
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
