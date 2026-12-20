// 현재 WebView 화면에 뜬 안경 안내 문구를 읽는다. 사용: node cdp-toast.cjs
const http = require('http');

http.get('http://127.0.0.1:9222/json', (res) => {
  let body = '';
  res.on('data', (c) => (body += c));
  res.on('end', () => {
    const page = JSON.parse(body).find((p) => p.type === 'page');
    if (!page) { console.log('no page'); process.exit(1); }
    const ws = new WebSocket(page.webSocketDebuggerUrl);
    ws.onopen = () => ws.send(JSON.stringify({
      id: 1, method: 'Runtime.evaluate',
      params: {
        expression: 'JSON.stringify({toast:(document.querySelector("#gl-toast")||{}).textContent||"",'
          + 'display:(document.querySelector("#gl-toast")||{style:{}}).style.display||"",'
          + 'note:(document.querySelector("#gl-note")||{}).textContent||""})',
        returnByValue: true,
      },
    }));
    ws.onmessage = (ev) => {
      const m = JSON.parse(ev.data);
      if (m.id === 1) { console.log(m.result?.result?.value); process.exit(0); }
    };
  });
});
