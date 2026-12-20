// 안경 연결 → (안경 알림 대기) → 전송모드까지 CDP로 자동 시험한다.
// 사용: node cdp-flow.cjs [address]
const http = require('http');

const ADDR = process.argv[2] || '78:17:D1:4A:5D:C7';

function getJson(url) {
  return new Promise((resolve, reject) => {
    http.get(url, (res) => {
      let body = '';
      res.on('data', (c) => (body += c));
      res.on('end', () => { try { resolve(JSON.parse(body)); } catch (e) { reject(e); } });
    }).on('error', reject);
  });
}

(async () => {
  const pages = await getJson('http://127.0.0.1:9222/json');
  const page = pages.find((p) => p.type === 'page');
  if (!page) throw new Error('CDP 페이지가 없습니다');
  const ws = new WebSocket(page.webSocketDebuggerUrl);
  let id = 0;
  const pending = new Map();
  const send = (method, params) => new Promise((res) => {
    const myId = ++id;
    pending.set(myId, res);
    ws.send(JSON.stringify({ id: myId, method, params }));
  });
  ws.onmessage = (ev) => {
    const msg = JSON.parse(ev.data);
    if (msg.id && pending.has(msg.id)) { pending.get(msg.id)(msg); pending.delete(msg.id); }
  };
  await new Promise((r) => (ws.onopen = r));
  const evalJs = async (expr) => {
    const r = await send('Runtime.evaluate', { expression: expr, awaitPromise: true, returnByValue: true });
    return r.result?.result?.value;
  };
  const sleep = (ms) => new Promise((r) => setTimeout(r, ms));

  await evalJs('(window.MyAI.glassesScan(), "sent")');
  await sleep(13000);
  await evalJs(`(window.MyAI.glassesConnect(${JSON.stringify(ADDR)}, ""), "sent")`);
  await sleep(9000);
  console.log('after connect toast:', await evalJs('(document.querySelector("#gl-toast")||{}).textContent||"(none)"'));
  await evalJs('(window.MyAI.glassesTransfer(), "sent")');
  await sleep(8000);
  console.log('after transfer toast:', await evalJs('(document.querySelector("#gl-toast")||{}).textContent||"(none)"'));
  ws.close();
  process.exit(0);
})();
