if (process.env.NODE_TEST_CONTEXT) {
  require('node:test').skip('USB 실기 조작은 직접 실행할 때만 수행',()=>{});
  return;
}
const {liveTarget,livePage} = require('../live-cdp.cjs');
// 안경 Wi-Fi 원본 사진 가져오기 실기 시험.
// 사용: node snoop/wifi-media-test.cjs [안경주소] [서비스UUID]
// 1) BLE 파일 연결 → 2) 파일 전송 시험 → 3) 안경 IP 대기 → 4) media.config 목록 → 5) 파일명 정렬 마지막 사진 저장


const ADDR = process.argv[2];
const UUID = process.argv[3];
if (!ADDR || !UUID) throw Error('안경 주소와 프로필 서비스 UUID가 필요합니다.');
const CDP = liveTarget();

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
  const deadline=setTimeout(()=>ws.close(),115000);
  ws.addEventListener('close',()=>{clearTimeout(deadline);for (const p of pending.values()) p.rej(Error('CDP 연결 종료'));});
  await new Promise((res, rej) => { ws.addEventListener('open', res); ws.addEventListener('error', rej); });
  let r;
  try { r=await send('Runtime.evaluate', {expression,awaitPromise:true,returnByValue:true}); }
  finally { ws.close(); }
  if (r.exceptionDetails) throw new Error(JSON.stringify(r.exceptionDetails.exception || r.exceptionDetails));
  return r.result.value;
}

const {trial}=require('./media-trial.cjs');
(async()=>{
  if (!/^(?:[0-9a-f]{2}:){5}[0-9a-f]{2}$/i.test(ADDR) ||
      !require('../devices/protocols.json').some(p=>p.info?.transfer && p.services.includes(UUID)))
    throw Error('안경 주소와 등록된 파일 전송 서비스를 확인하세요.');
  const r=await evalJs('('+trial.toString()+')('+JSON.stringify(ADDR)+','+JSON.stringify(UUID)+','+process.argv.includes('--list-only')+')');
  for (const note of r.notes) console.log(note.replace(ADDR,'[기기]'));
  if (r.error) throw Error(r.error);
  console.log('목록',r.count,'개',r.saved?'저장 응답 '+r.saved:'목록만 확인');
})().catch(e=>{console.error(e.message);process.exitCode=1});
