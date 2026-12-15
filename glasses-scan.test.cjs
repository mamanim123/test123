const test = require('node:test');
const assert = require('node:assert');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');

const src = fs.readFileSync(path.join(__dirname, 'glasses-scan.js'), 'utf8');
function load(fetchImpl, storage) {
  const ctx = { window: {}, console, setTimeout, clearTimeout, JSON };
  ctx.window.localStorage = storage || { getItem: () => null, setItem: () => {} };
  if (fetchImpl) ctx.fetch = fetchImpl;
  vm.createContext(ctx);
  vm.runInContext(src, ctx);
  return ctx.window.Scan;
}

const okBody = (devices) => ({ ok: true, devices });
const res = (body) => Promise.resolve({ ok: true, json: () => Promise.resolve(body) });

test('브리지 주소 기본값은 127.0.0.1:8778', () => {
  const S = load();
  assert.strictEqual(S.base(), 'http://127.0.0.1:8778');
});

test('base()는 저장된 주소를 쓴다', () => {
  const S = load(null, { getItem: () => 'http://127.0.0.1:9000', setItem: () => {} });
  assert.strictEqual(S.base(), 'http://127.0.0.1:9000');
});

test('list()는 /devices 결과를 그대로 돌려준다', async () => {
  const calls = [];
  const S = load((url) => { calls.push(url); return res(okBody([{ name: 'M88', kind: 'glasses' }])); });
  const out = await S.list();
  assert.match(calls[0], /\/devices$/);
  assert.strictEqual(out.count, 1);
  assert.strictEqual(out.devices[0].name, 'M88');
});

test('list()는 연결 실패를 예외 대신 error로 돌려준다', async () => {
  const S = load(() => Promise.reject(new Error('ECONNREFUSED')));
  const out = await S.list();
  assert.strictEqual(out.ok, false);
  assert.strictEqual(out.count, 0);
  assert.match(out.error, /브리지|ECONNREFUSED/);
});

test('list()는 JSON이 아닌 응답에도 죽지 않는다', async () => {
  const S = load(() => Promise.resolve({ ok: true, json: () => Promise.reject(new Error('bad json')) }));
  const out = await S.list();
  assert.strictEqual(out.ok, false);
});

test('connect()는 주소를 POST로 보낸다', async () => {
  let seen = null;
  const S = load((url, opt) => { seen = { url, opt }; return res({ ok: true, connected: true }); });
  const out = await S.connect('AA:BB:CC:DD:EE:FF');
  assert.match(seen.url, /\/connect$/);
  assert.strictEqual(seen.opt.method, 'POST');
  assert.deepStrictEqual(JSON.parse(seen.opt.body), { address: 'AA:BB:CC:DD:EE:FF' });
  assert.strictEqual(out.connected, true);
});

test('connect()는 주소가 없으면 요청 없이 실패한다', async () => {
  let called = false;
  const S = load(() => { called = true; return res({ ok: true }); });
  const out = await S.connect('');
  assert.strictEqual(called, false);
  assert.strictEqual(out.ok, false);
});

test('disconnect()는 /disconnect 로 간다', async () => {
  let url = '';
  const S = load((u) => { url = u; return res({ ok: true }); });
  await S.disconnect();
  assert.match(url, /\/disconnect$/);
});

test('label()은 종류를 한글로 바꾼다', () => {
  const S = load();
  assert.strictEqual(S.label('glasses'), '안경');
  assert.strictEqual(S.label('audio'), '오디오');
  assert.strictEqual(S.label('unknown'), '미분류');
  assert.strictEqual(S.label(undefined), '미분류');
});

test('signal()은 rssi를 막대로 표시하고 없으면 물음표', () => {
  const S = load();
  assert.strictEqual(S.signal(-40), '▮▮▮▮');
  assert.strictEqual(S.signal(-60), '▮▮▮');
  assert.strictEqual(S.signal(-90), '▮');
  assert.strictEqual(S.signal(null), '?');
});

test('save()는 주소를 저장하고 last()가 돌려준다', () => {
  const store = { _v: {}, getItem(k) { return this._v[k] || null; }, setItem(k, v) { this._v[k] = v; } };
  const S = load(null, store);
  S.save('AA:BB');
  assert.strictEqual(S.last(), 'AA:BB');
});

test('세 검색이 독립적으로 완료되고 BLE 오류도 기존 목록을 지우지 않는다', async () => {
  const requests = {}, updates = [];
  const S = load(url => new Promise(resolve => { requests[url.split('/').pop()] = resolve; }));
  const done = S.search((...args) => updates.push(args));
  assert.strictEqual(Object.keys(requests).length, 3);
  requests.windows(res(okBody([{name:'K68'}])));
  await new Promise(resolve=>setImmediate(resolve));
  assert.strictEqual(updates[0][1].length,2);
  requests.ble(res({ok:false,error:'BLE failed'}));
  requests.aep(res(okBody([{name:'HTC NE35'}])));
  await done;
  const [rows,pending,errors]=updates.at(-1);
  assert.strictEqual(rows.length,2);
  assert.strictEqual(pending.length,0);
  assert.match(errors[0],/BLE failed/);
});
