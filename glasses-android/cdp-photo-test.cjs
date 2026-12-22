if (process.env.NODE_TEST_CONTEXT) {
  require('node:test').skip('USB 실기 조작은 직접 실행할 때만 수행',()=>{});
  return;
}
const {liveTarget,livePage} = require('../live-cdp.cjs');
// 스트리밍 ON 상태에서 촬영해 사진이 오는지 CDP로 검증한다 (V5.22 패킷 감시 검증용).
const http = require('http');

const getJson = (u) => new Promise((res, rej) => {
  http.get(u, (r) => {
    let b = '';
    r.on('data', (c) => (b += c));
    r.on('end', () => { try { res(JSON.parse(b)); } catch (e) { rej(e); } });
  }).on('error', rej);
});

(async () => {
  const pages = await getJson(liveTarget()+'/json');
  const page = livePage(pages);
  if (!page) { console.log('NO_PAGE'); return; }
  const ws = new WebSocket(page.webSocketDebuggerUrl);
  let id = 0;
  const pend = new Map();
  const send = (m, p) => new Promise((r) => { const i = ++id; pend.set(i, r); ws.send(JSON.stringify({ id: i, method: m, params: p })); });
  ws.onmessage = (e) => { const m = JSON.parse(e.data); if (m.id && pend.has(m.id)) { pend.get(m.id)(m); pend.delete(m.id); } };
  await new Promise((r) => (ws.onopen = r));
  const ev = async (x) => {
    const r = await send('Runtime.evaluate', { expression: x, awaitPromise: true, returnByValue: true });
    return r.result && r.result.result && r.result.result.value;
  };
  const sleep = (ms) => new Promise((r) => setTimeout(r, ms));

  console.log('URL', await ev('location.href'));
  console.log('streamON', await ev('(window.MyAI.glassesStream(true), "sent")'));
  await sleep(12000);
  console.log('state1', await ev('(document.querySelector(".glasses-status")||{}).textContent || "n/a"'));
  console.log('capture', await ev('(window.MyAI.glassesCapture(), "sent")'));
  await sleep(18000);
  console.log('state2', await ev('(document.querySelector(".glasses-status")||{}).textContent || "n/a"'));
  process.exit(0);
})();
