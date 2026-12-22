if (process.env.NODE_TEST_CONTEXT) {
  require('node:test').skip('USB 실기 조작은 직접 실행할 때만 수행',()=>{});
  return;
}
const {liveTarget,livePage} = require('./live-cdp.cjs');
// 5.24 실기 시험: 스트리밍 ON 상태에서 촬영 → 자동 중지·복원 + 셔터 재시도 확인용
const target = liveTarget(process.argv[2]);
const action = process.argv[3] || 'capture';

async function main() {
  const list = await (await fetch(target + '/json')).json();
  const page = livePage(list);
  if (!page) throw new Error('CDP 페이지 없음 · ' + JSON.stringify(list).slice(0, 200));
  console.log('CDP 대상:', page.title, page.url);

  const ws = new WebSocket(page.webSocketDebuggerUrl);
  let id = 0;
  const pending = new Map();
  const send = (method, params = {}) => new Promise((resolve, reject) => {
    const n = ++id;
    pending.set(n, { resolve, reject });
    ws.send(JSON.stringify({ id: n, method, params }));
  });
  ws.addEventListener('message', ev => {
    const msg = JSON.parse(ev.data);
    if (msg.id && pending.has(msg.id)) { pending.get(msg.id).resolve(msg.result); pending.delete(msg.id); }
  });
  await new Promise((res, rej) => { ws.addEventListener('open', res); ws.addEventListener('error', rej); });

  const evaluate = async expr => {
    const r = await send('Runtime.evaluate', { expression: expr, awaitPromise: true, returnByValue: true });
    if (r.exceptionDetails) return 'EXC: ' + JSON.stringify(r.exceptionDetails.exception || r.exceptionDetails);
    return r.result && r.result.value;
  };

  console.log('브리지 확인 MyAI:', await evaluate('typeof window.MyAI'));
  console.log('메서드:', await evaluate('window.MyAI ? Object.keys(window.MyAI).join(",") : "none"'));

  if (action === 'stream-only') {
    console.log('스트리밍 시작:', await evaluate('String(window.MyAI && window.MyAI.glassesStream(true))'));
    await new Promise(r => setTimeout(r, 35000));
    console.log('35초 스트림 상태:', await evaluate('document.body.innerText.includes("안경 영상 수신 중") ? "첫 프레임 수신" : document.body.innerText.includes("영상 주소 확인 중") ? "영상 주소 대기" : document.body.innerText.slice(0, 240)'));
  } else if (action === 'capture') {
    console.log('스트리밍 시작:', await evaluate('String(window.MyAI && window.MyAI.glassesStream(true))'));
    await new Promise(r => setTimeout(r, 12000));
    console.log('스트리밍 상태 재확인 · 촬영 호출:', await evaluate('String(window.MyAI && window.MyAI.glassesCapture())'));
  } else if (action === 'capture-only') {
    console.log('촬영 호출:', await evaluate('String(window.MyAI && window.MyAI.glassesCapture())'));
  } else if (action === 'stop') {
    console.log('스트리밍 중지:', await evaluate('String(window.MyAI && window.MyAI.glassesStream(false))'));
  } else if (action === 'eval') {
    console.log('결과:', await evaluate(process.argv[4]));
  }
  ws.close();
}
main().catch(e => { console.error('ERR:', e.message); process.exit(1); });
