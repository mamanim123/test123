const test = require('node:test');
const assert = require('node:assert/strict');
const vm = require('node:vm');
const fs = require('node:fs');

test('안경 패킷은 홈 안내를 덮거나 상단 배너를 만들지 않는다', () => {
  let ready = true;
  const window = { MyAI: { glassesReady: () => ready } };
  const elements = {
    '#home-glasses': { dataset: { state: 'on' } },
    '#home-gl-link': { classList: { toggle() {} } },
    '#home-gl-state': { textContent: '촬영 중' }
  };
  const document = { querySelector: selector => elements[selector] };
  vm.runInNewContext(fs.readFileSync('glasses-link.js', 'utf8'), { window, document });
  for (let i = 0; i < 20; i++) window.MamaGlasses.note('패킷 ' + i);
  assert.equal(elements['#home-gl-state'].textContent, '촬영 중');
  ready = false;
  window.MamaGlasses.note('연결 해제');
  assert.equal(elements['#home-glasses'].dataset.state, 'off');
  assert.equal(elements['#home-gl-link'].textContent, '안경 연결');
  elements['#gl-note'] = {};
  window.MamaGlasses.note('진단');
  assert.equal(elements['#gl-note'].textContent, '진단');
});
