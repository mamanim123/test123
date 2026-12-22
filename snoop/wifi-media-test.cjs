if (process.env.NODE_TEST_CONTEXT) {
  require('node:test').skip('USB 실기 조작은 직접 실행할 때만 수행',()=>{});
  return;
}
const {liveTarget,livePage} = require('../live-cdp.cjs');
// 안경 Wi-Fi 원본 사진 가져오기 실기 시험.
// 사용: node snoop/wifi-media-test.cjs [안경주소] [서비스UUID]
// 1) BLE 파일 연결 → 2) 파일 전송 시험 → 3) 안경 IP 대기 → 4) media.config 목록 → 5) 최신 사진 저장
const { execFileSync } = require('child_process');

const ADDR = process.argv[2];
const UUID = process.argv[3];
if (!ADDR || !UUID) throw Error('안경 주소와 프로필 서비스 UUID가 필요합니다.');
const CDP = liveTarget();

const adb = (...a) => {
  try { return execFileSync(process.env.ADB || 'adb', a, { encoding: 'utf8', maxBuffer: 32 * 1024 * 1024 }); }
  catch (e) { return (e.stdout || '') + (e.stderr || ''); }
};
const sleep = ms => new Promise(r => setTimeout(r, ms));

async function evalJs(expression) {
  const list = await (await fetch(CDP + '/json')).json();
  const page = livePage(list);
  const ws = new WebSocket(page.webSocketDebuggerUrl);
  const pending = new Map();
  let id = 0;
  const send = (method, params) => new Promise((res, rej) => {
    const mid = ++id;
    pending.set(mid, { res, rej });
    ws.send(JSON.stringify({ id: mid, method, params }));
  });
  ws.addEventListener('message', ev => {
    const m = JSON.parse(ev.data);
    if (m.id && pending.has(m.id)) {
      const p = pending.get(m.id); pending.delete(m.id);
      m.error ? p.rej(new Error(JSON.stringify(m.error))) : p.res(m.result);
    }
  });
  await new Promise((res, rej) => { ws.addEventListener('open', res); ws.addEventListener('error', rej); });
  const r = await send('Runtime.evaluate', { expression, awaitPromise: true, returnByValue: true });
  ws.close();
  if (r.exceptionDetails) throw new Error(JSON.stringify(r.exceptionDetails.exception || r.exceptionDetails));
  return r.result.value;
}

const logLines = () => adb('logcat', '-d', '-s', 'MaMaDiag', 'VoiceService')
  .split(/\r?\n/).filter(l => /MaMaDiag|VoiceService/.test(l));

const note = () => evalJs("(document.querySelector('#gl-note')||{}).textContent||''");
const files = () => evalJs("(document.querySelector('#gl-list')||{}).textContent||''");

(async () => {
  console.log('== 1. BLE 파일 연결 ==');
  await evalJs(`window.MyAI.glassesFileConnect(${JSON.stringify(ADDR)},${JSON.stringify(UUID)}),'ok'`);
  for (let i = 0; i < 12; i++) {
    await sleep(1000);
    const n = await note();
    if (/연결됨|해제|실패|미확인|없습니다/.test(n)) { console.log('  note:', n); break; }
  }
  console.log('  log:', logLines().slice(-6).join('\n       '));

  console.log('== 2. 파일 전송 시험 ==');
  await evalJs("window.MyAI.glassesTransfer(),'ok'");
  let ip = '';
  for (let i = 0; i < 20; i++) {
    await sleep(1000);
    const n = await note();
    const m = n.match(/(\d+\.\d+\.\d+\.\d+)/);
    if (m) { ip = m[1]; console.log('  note:', n); break; }
    if (/못했습니다|오류|없습니다|실패/.test(n)) { console.log('  note:', n); break; }
  }
  if (!ip) {
    const logs = logLines();
    const hit = logs.join('\n').match(/안경 Wi-Fi 주소 · (\d+\.\d+\.\d+\.\d+)/);
    if (hit) ip = hit[1];
  }
  console.log('  IP:', ip || '(없음)');
  console.log('  log:', logLines().slice(-8).join('\n       '));
  console.log('  wifip2p:', adb('shell', 'dumpsys wifip2p').split(/\r?\n/).filter(l => /groupFormed|isGroupOwner|groupOwnerAddress|curState/.test(l)).join(' | '));
  console.log('  wlan0:', adb('shell', 'ip -4 addr show wlan0').split(/\r?\n/).filter(l => /inet /.test(l)).join(' ').trim());
  console.log('  p2p0 :', adb('shell', 'ip -4 addr show p2p-wlan0-0').split(/\r?\n/).filter(l => /inet /.test(l)).join(' ').trim());
  if (!ip) { console.log('== 안경 IP를 받지 못해 목록 시험을 멈춥니다 =='); return; }

  console.log('== 2-b. 폰 셸에서 HTTP 도달 확인 ==');
  console.log('  curl:', adb('shell', `curl -s -m 4 -o /dev/null -w "%{http_code}" http://${ip}/files/media.config`).trim());

  console.log('== 3. media.config 목록 ==');
  await evalJs("window.MyAI.glassesList(),'ok'");
  for (let i = 0; i < 15; i++) {
    await sleep(1000);
    const n = await note();
    if (/미디어 \d+개|실패|없습니다/.test(n)) { console.log('  note:', n); break; }
  }
  const listed = await files();
  console.log('  files:', (listed || '').slice(0, 300).replace(/\s+/g, ' '));

  console.log('== 4. 최신 사진 저장 ==');
  const names = (listed || '').split(/\s+/).filter(n => /\.(jpg|jpeg|png)$/i.test(n));
  const pick = names[names.length - 1];
  if (!pick) { console.log('  사진 파일이 목록에 없습니다'); return; }
  console.log('  대상:', pick);
  await evalJs(`window.MyAI.glassesDownload(${JSON.stringify(pick)}),'ok'`);
  for (let i = 0; i < 30; i++) {
    await sleep(1000);
    const n = await note();
    if (/저장|실패/.test(n)) { console.log('  note:', n); break; }
  }
  console.log('  log:', logLines().slice(-6).join('\n       '));
  console.log('== 5. 폰 갤러리 확인 ==');
  console.log(adb('shell', "ls -l /sdcard/Pictures/MaMa-AI | tail -5").trim());
})().catch(e => { console.log('ERR ' + e.message); process.exit(1); });
