// CDP로 앱 WebView 안에서 안경 스캔 → 연결 → 바인드 안내가 화면에 뜨는지 확인한다.
// 사용: node cdp-bind.cjs [address]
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

  console.log('MamaGlasses:', await evalJs('typeof window.MamaGlasses + "/" + typeof window.MamaGlasses?.note'));
  await evalJs('(window.MyAI.glassesScan(), "sent")');
  await new Promise((r) => setTimeout(r, 13000));
  await evalJs(`(window.MyAI.glassesConnect(${JSON.stringify(ADDR)}, ""), "sent")`);
  await new Promise((r) => setTimeout(r, 9000));
  console.log('gl-note:', await evalJs('document.querySelector("#gl-note")?.textContent || "(none)"'));
  console.log('gl-toast:', await evalJs('document.querySelector("#gl-toast")?.textContent || "(none)"'));
  console.log('toast visible:', await evalJs('document.querySelector("#gl-toast")?.style.display || "(none)"'));
  ws.close();
  process.exit(0);
})();
