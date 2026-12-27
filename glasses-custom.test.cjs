const test = require('node:test');
const assert = require('node:assert');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');

const src = fs.readFileSync(path.join(__dirname, 'glasses-custom.js'), 'utf8');

function makeElement(tag) {
  return {
    tagName: tag.toUpperCase(),
    id: '',
    className: '',
    hidden: false,
    innerHTML: '',
    scrollTop: 0,
    children: [],
    setAttribute() {},
    appendChild(c) { this.children.push(c); return c; },
    addEventListener() {},
    querySelector() { return null; },
    querySelectorAll() { return []; },
  };
}

function load(myAiMock) {
  const store = new Map();
  let created = null;
  const ctx = {
    console,
    setInterval: () => 1,
    clearInterval: () => {},
    setTimeout,
    clearTimeout,
    JSON,
    localStorage: {
      getItem: (k) => (store.has(k) ? store.get(k) : null),
      setItem: (k, v) => store.set(k, String(v)),
    },
    document: {
      body: makeElement('body'),
      createElement: (tag) => {
        const el = makeElement(tag);
        if (!created) created = el;
        return el;
      },
      getElementById: () => null,
    },
    window: {},
  };
  if (myAiMock) ctx.MyAI = myAiMock;
  ctx.window = ctx;
  vm.createContext(ctx);
  vm.runInContext(src, ctx);
  return { GlassesCustom: ctx.window.GlassesCustom, getRoot: () => created };
}

test('GlassesCustom.open은 네이티브 브리지 볼륨/착용감지 조회를 호출하고 화면을 그린다', () => {
  let volRead = false;
  let wearRead = false;
  const { GlassesCustom, getRoot } = load({
    glassesCustomState: () => JSON.stringify({
      config: { singlePress: 'photo', longPress: 'voice', photoQuality: 'high', wearDetect: true, beep: true, led: true },
      hw: { volume: { media: 60 } },
      logs: ['TX sdk 02 01 01'],
    }),
    glassesVolumeRead: () => { volRead = true; },
    glassesWearRead: () => { wearRead = true; },
  });
  GlassesCustom.open();
  assert.strictEqual(volRead, true);
  assert.strictEqual(wearRead, true);
  const root = getRoot();
  assert.strictEqual(root.hidden, false);
  assert.match(root.innerHTML, /안경 커스텀/);
  assert.match(root.innerHTML, /TX sdk 02 01 01/);
  GlassesCustom.close();
  assert.strictEqual(root.hidden, true);
});

test('GlassesCustom.paint는 브리지가 없어도 기본 상태로 안전하게 렌더링한다', () => {
  const { GlassesCustom, getRoot } = load(null);
  GlassesCustom.open();
  assert.match(getRoot().innerHTML, /수신된 BLE 패킷이 아직 없습니다/);
  GlassesCustom.close();
});
