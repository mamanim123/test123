const test = require('node:test');
const assert = require('node:assert');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');

const src = fs.readFileSync(path.join(__dirname, 'interpreter.js'), 'utf8');

function makeElement(tag) {
  const el = {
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
  return el;
}

function load(myAiMock) {
  const store = new Map();
  const root = makeElement('div');
  const ctx = {
    console,
    setTimeout,
    clearTimeout,
    JSON,
    Date,
    alert: () => {},
    navigator: {},
    localStorage: {
      getItem: (k) => (store.has(k) ? store.get(k) : null),
      setItem: (k, v) => store.set(k, String(v)),
    },
    document: {
      body: makeElement('body'),
      createElement: makeElement,
      getElementById: (id) => (id === 'interp-overlay' ? null : null),
    },
    window: {},
  };
  if (myAiMock) ctx.MyAI = myAiMock;
  ctx.window = ctx;
  vm.createContext(ctx);
  vm.runInContext(src, ctx);
  return { Interpreter: ctx.window.Interpreter, ctx, root };
}

test('Interpreter.exportText는 기록이 없으면 빈 문자열을 반환한다', () => {
  const { Interpreter } = load();
  assert.strictEqual(Interpreter.exportText(), '');
});

test('Interpreter.onTurn은 한국어/외국어 방향을 판정해 exportText에 기록한다', () => {
  const { Interpreter } = load();
  Interpreter.onTurn('t1', '안녕하세요', 'Hello', true);
  Interpreter.onTurn('t2', 'Where is the station?', '역이 어디인가요?', true);
  const exported = Interpreter.exportText();
  assert.match(exported, /\[나 → 상대\]/);
  assert.match(exported, /원문: 안녕하세요/);
  assert.match(exported, /번역: Hello/);
  assert.match(exported, /\[상대 → 나\]/);
  assert.match(exported, /번역: 역이 어디인가요\?/);
});

test('Interpreter.shareKakao는 MyAI.shareToKakao가 있으면 네이티브로 전달한다', () => {
  let shared = '';
  const { Interpreter } = load({ shareToKakao: (txt) => { shared = txt; } });
  Interpreter.onTurn('t1', '감사합니다', 'Thank you', true);
  Interpreter.shareKakao();
  assert.match(shared, /MaMa-AI 동시통역 기록/);
  assert.match(shared, /감사합니다/);
});

test('Interpreter.open과 close는 예외 없이 동작하며 방향 전환·드롭다운 UI를 렌더링한다', () => {
  const { Interpreter, ctx } = load();
  Interpreter.syncState({ active: true, phase: '통역 중' });
  Interpreter.open();
  const root = ctx.document.body.children[0];
  assert.match(root.innerHTML, /⇅ 내 방향/);
  assert.match(root.innerHTML, /interp-kakao-btn/);
  assert.match(root.innerHTML, /<select class="interp-lang-select/);
  Interpreter.close();
});
