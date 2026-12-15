/* 로컬 브리지와 같은 주소에서 검색 및 연결 요청을 보낸다. */
(function (root) {
  if(root.MyAI)return;
  const KEY = 'glasses.bridge';
  const DEFAULT = 'http://127.0.0.1:8778';

  function store() {
    try { return root.localStorage; } catch { return null; }
  }

  function base() {
    if (['127.0.0.1','localhost'].includes(root.location?.hostname)) return root.location.origin;
    try { return (store()?.getItem(KEY) || DEFAULT).replace(/\/$/, ''); } catch { return DEFAULT; }
  }

  function label(kind) {
    return ({ glasses: '안경', audio: '오디오', hid: '입력기기', wearable: '착용 기기', health: '건강 기기' })[kind] || '미분류';
  }

  function signal(rssi) {
    if (typeof rssi !== 'number') return '?';
    if (rssi >= -50) return '▮▮▮▮';
    if (rssi >= -65) return '▮▮▮';
    if (rssi >= -80) return '▮▮';
    return '▮';
  }

  function fail(error) {
    return { ok: false, devices: [], count: 0, error: String(error) };
  }

  async function json(url, opt, ms) {
    const ctl = typeof AbortController === 'function' ? new AbortController() : null;
    const timer = ctl ? setTimeout(() => ctl.abort(), ms || 20000) : null;
    try {
      const r = await fetch(url, ctl ? Object.assign({ signal: ctl.signal }, opt) : opt);
      return await r.json();
    } finally {
      if (timer) clearTimeout(timer);
    }
  }

  async function list() {
    try {
      /* 브리지는 BLE 스캔(8초)+AEP 를 합치므로 넉넉히 기다린다. */
      const body = await json(base() + '/devices', undefined, 55000);
      if (!body || body.ok !== true) return { ok: false, devices: body?.devices || [], count: body?.count || 0, error: body?.error || '브리지 응답 오류' };
      const devices = body.devices || [];
      return { ok: true, devices, count: body.count ?? devices.length, error: body.error, hint: body.hint };
    } catch (e) {
      const timedOut = e?.name === 'AbortError';
      return fail(timedOut
        ? '브리지 응답이 없습니다(55초 초과). bt_bridge.py 가 실행 중인지 확인하세요.'
        : '브리지에 연결하지 못했습니다. bt_bridge.py 를 실행했는지 확인하세요. (' + (e?.message || e) + ')');
    }
  }

  async function connectOnce(address) {
    if (!address) return { ok: false, connected: false, error: '기기를 먼저 선택하세요' };
    try {
      const body = await json(base() + '/connect', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ address }),
      }, 30000);
      if (body?.connected) save(address);
      return body;
    } catch (e) {
      return { ok: false, connected: false, error: String(e?.message || e) };
    }
  }

  const BOOK = 'glasses.devices.v1';
  const names = {};
  function known() {
    try { const v = JSON.parse(store()?.getItem(BOOK) || '[]'); return Array.isArray(v) ? v : []; } catch { return []; }
  }
  function keep(list) {
    try { store()?.setItem(BOOK, JSON.stringify(list.slice(0, 20))); } catch {}
  }
  function remember(device) {
    if (!device?.address) return;
    const list = known(), old = list.find(d => d.address === device.address) || {};
    keep([Object.assign({}, old, device, { seen: Date.now() }), ...list.filter(d => d.address !== device.address)]);
  }
  function forget(address) { keep(known().filter(d => d.address !== address)); }
  function pause() { keep(known().map(d => Object.assign({}, d, { auto: false }))); }
  function record(address, body) {
    const id = body.address || address;
    const item = { address: id, source: 'ble', auto: true, info: body.info || {}, camera: body.camera || null, protocol: body.protocol || null, vendor: body.vendor || null, uuids: (body.services || []).map(s => s.uuid),
      services: (body.services || []).length };
    const name = names[String(id).toLowerCase()];
    const real = body.info?.name || (name && !name.startsWith('(이름 없음)') ? name : '') || body.info?.model;
    if (real) item.name = real; else if (name) item.name = name;
    remember(item);
  }

  /* 화면에서는 3회까지 다시 시도한다. 자동 시험(Node)에서는 한 번만 한다. */
  async function connect(address, note) {
    const tries = root.document ? 3 : 1;
    let body = null;
    for (let n = 1; n <= tries; n++) {
      if (n > 1) {
        if (note) note('다시 시도 ' + n + '/' + tries + ' · 기기를 가까이 두세요');
        await new Promise(r => setTimeout(r, 1500));
      }
      body = await connectOnce(address);
      if (!address || body?.connected || /주소|미설치/.test(body?.error || '')) break;
    }
    if (body?.connected) record(address, body);
    return body;
  }

  /* 저장한 BLE 기기가 끊겨 있으면 2분마다 다시 연결한다. 5번 연속 실패하면 멈춘다. */
  let reviving = false, misses = 0;
  async function revive() {
    if (reviving || misses >= 5) return;
    const target = known().find(d => d.source === 'ble' && d.auto !== false);
    if (!target) return;
    reviving = true;
    try {
      const s = await action('/status');
      if (!s?.ok || s.connected) { misses = 0; return; }
      const r = await connectOnce(target.address);
      if (r?.connected) { misses = 0; record(target.address, r); } else misses++;
    } finally { reviving = false; }
  }
  if (root.document && typeof root.setInterval === 'function') {
    root.setTimeout(revive, 3000);
    root.setInterval(revive, 120000);
  }

  async function disconnect() {
    try {
      return await json(base() + '/disconnect', { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: '{}' });
    } catch (e) {
      return { ok: false, error: String(e?.message || e) };
    }
  }

  async function health() {
    try { return await json(base() + '/health'); } catch { return { ok: false }; }
  }

  function save(address) {
    try { store()?.setItem('glasses.device', address); } catch {}
  }

  function last() {
    try { return store()?.getItem('glasses.device') || ''; } catch { return ''; }
  }

  /* 웹 블루투스 폴백: Chrome/Edge + localhost/HTTPS 에서만 동작한다. */
  async function webBluetooth() {
    const bt = root.navigator?.bluetooth;
    if (!bt) return fail('웹 블루투스를 지원하지 않는 브라우저입니다.');
    try {
      const device = await bt.requestDevice({ acceptAllDevices: true });
      const d = {
        address: device.id, name: device.name || '', rssi: null,
        kind: 'unknown', why: '웹 블루투스 선택', source: 'web',
      };
      return { ok: true, devices: [d], count: 1 };
    } catch (e) {
      return fail(e?.name === 'NotFoundError' ? '선택이 취소되었습니다.' : String(e?.message || e));
    }
  }

  async function search(update) {
    const sources = { windows:'Windows 등록 기기', ble:'BLE', aep:'주변 블루투스' };
    const pending = new Set(Object.values(sources));
    const rows = [], errors = [];
    await Promise.all(Object.entries(sources).map(async ([key, title]) => {
      try {
        const result = await json(base() + '/devices/' + key, undefined, 45000);
        if (!result.ok) throw Error(result.error || '검색 실패');
        rows.push(...result.devices); result.devices.forEach(d => { if (d.address && d.name) names[String(d.address).toLowerCase()] = d.name; });
      } catch (e) {
        errors.push(title + ' · ' + (e.name === 'AbortError' ? '45초 초과' : e.message));
      }
      pending.delete(title);
      update([...rows], [...pending], [...errors]);
    }));
  }

  async function action(path,body) {
    try {
      return await json(base() + path, ['/status','/audio'].includes(path) ? undefined : {
        method:'POST', ...(body ? {headers:{'Content-Type':'application/json'},body:JSON.stringify(body)} : {})
      });
    } catch (e) { return {ok:false,error:e.message}; }
  }

  root.Scan = { audio:()=>action('/audio'), dropAudio:address=>action('/audio/disconnect',{address}),
    bluetooth:()=>action('/bluetooth'), pairAudio:address=>json(base()+'/audio/pair',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({address})},60000).catch(e=>({ok:false,error:e.name==='AbortError'?'60초 초과':e.message})), search, pair:()=>action('/pair'), sound:()=>action('/sound'), status:()=>action('/status'), base, list, connect, disconnect:()=>{pause();return disconnect()}, known, remember, forget, health, label, signal, save, last, webBluetooth };
})(typeof window !== 'undefined' ? window : globalThis);
