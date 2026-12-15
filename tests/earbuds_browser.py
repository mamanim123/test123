"""프로젝트 루트에서 python tests/earbuds_browser.py 실행. 가상 장치만 사용한다."""
from playwright.sync_api import sync_playwright
import threading
from http.server import ThreadingHTTPServer,SimpleHTTPRequestHandler
server=ThreadingHTTPServer(('127.0.0.1',0),SimpleHTTPRequestHandler)
threading.Thread(target=server.serve_forever,daemon=True).start()
with sync_playwright() as pw:
 b=pw.chromium.launch(headless=True,args=['--use-fake-device-for-media-stream','--use-fake-ui-for-media-stream'])
 p=b.new_page(viewport={'width':390,'height':844})
 p.set_default_timeout(9000)
 errors=[]
 p.on('pageerror',lambda e:errors.append(str(e)))
 p.add_init_script("""window.held=[];const openMic=navigator.mediaDevices.getUserMedia.bind(navigator.mediaDevices);navigator.mediaDevices.getUserMedia=async opts=>{const stream=await openMic(opts);held.push(stream);return stream}""")
 p.goto('http://127.0.0.1:%s/dashboard.html'%server.server_port,wait_until='networkidle')
 p.click('nav [data-page="1"]')
 p.click('#earbuds summary')
 p.click('#audio-list')
 p.wait_for_function("document.querySelector('#audio-in').length>1")
 print(p.inner_text('#earbuds'),errors,flush=True)
 p.select_option('#audio-in',index=1)
 p.click('#mic-test')
 p.wait_for_function("document.getElementById('audio-result').textContent.includes('신호')",timeout=11000)
 print(p.inner_text('#audio-result'),flush=True)
 assert '신호 감지' in p.inner_text('#audio-result')
 assert p.evaluate('held.every(s=>!s.active)')
 p.select_option('#audio-out',index=1)
 p.click('#tone-test')
 p.wait_for_function("document.querySelector('#audio-result').textContent.includes('재생 종료')")
 print(p.inner_text('#audio-result'),flush=True)
 assert '재생 종료' in p.inner_text('#audio-result')
 p.click('#mic-test')
 p.wait_for_function("held.length===3 && held[2].active")
 p.click('#audio-stop')
 assert p.evaluate('held.every(s=>!s.active)')
 selected=p.input_value("#audio-in")
 p.click('nav [data-page="2"]')
 for q,s in [('마마야 지금 몇 시야','지금은'),('마마야 오늘 며칠이야','오늘은')]:
  p.locator('#ask input').fill(q)
  p.locator('#ask input').press('Enter')
  print(p.inner_text('#answer p'))

  assert s in p.inner_text('#answer p')
 p.evaluate("""() => { window.SpeechRecognition=class {
    start(track){window.rec=this;this.track=track;this.onstart()}
    abort(){window.rec=null}
 }}""")
 p.on('dialog',lambda dialog:dialog.accept())
 p.click('#ai-badge')
 p.select_option('#engine','browser')
 p.click('nav [data-page="2"]')
 p.click('#listen')
 p.wait_for_function('window.rec && rec.track && rec.track.readyState==="live"')
 assert p.evaluate('rec.track.getSettings().deviceId')==selected
 assert p.inner_text('#listen')=='음성 중지'
 devices=[dict(name='First',address='00:11:22:33:44:55',connected=True),
          dict(name='Second',address='11:22:33:44:55:66',connected=False)]
 actions=[]
 def action(route):
  op=route.request.url.split('/')[-1]
  actions.append(op)
  if op=='disconnect':
   assert route.request.post_data_json=={'address':devices[0]['address']}
   devices[0]['connected']=False
  route.fulfill(json={'ok':True,'devices':devices})
 for path in ['audio','audio/disconnect','status','pair','bluetooth']:
  p.route('**/'+path,action)
 p.click('nav [data-page="1"]')
 p.locator('[data-drop]').wait_for()
 assert '등록됨 · 연결 안 됨' in p.inner_text('#audio-panel')
 p.evaluate('refreshDevices()')
 p.click('nav [data-page="2"]')
 p.wait_for_function("window.rec && rec.track.readyState==='live'")
 p.evaluate("rec.onresult({resultIndex:0,results:[{0:{transcript:'  '},isFinal:true}]})")
 assert not p.inner_text('#msg')
 assert '들린 말 ·' not in p.inner_text('#wake-status')
 assert p.inner_text('#listen')=='음성 중지'
 p.evaluate("""() => {
  speechSynthesis.cancel();
  rec.onresult({resultIndex:0,results:[{0:{transcript:'마마야 지금 몇 시야'},isFinal:true}]});
 }""")
 assert '지금은' in p.inner_text('#answer p')
 p.evaluate("speechSynthesis.cancel();rec.onresult({resultIndex:1,results:[{}, {0:{transcript:''},isFinal:true}]})")
 assert '마마야 지금 몇 시야' in p.inner_text('#wake-status')
 assert '지금은' in p.inner_text('#answer p')
 p.click('#listen')
 assert p.locator('#wake-meter').is_hidden()
 assert p.evaluate('window.rec===null')
 assert p.evaluate('held.every(s=>!s.active)')
 p.click('#listen')
 p.wait_for_function('window.rec && rec.track')
 p.evaluate('rec.onerror({error:"network"})')
 assert '서비스 연결 실패' in p.inner_text('#wake-status')
 assert p.evaluate('held.every(s=>!s.active)')
 p.click('nav [data-page="1"]')
 p.click('[data-drop]')
 p.wait_for_function("document.querySelector('#audio-panel').innerText.includes('연결을 끊었습니다')")
 assert not p.locator('[data-drop]').count()
 p.click('[data-audio=pair]')
 p.wait_for_function("document.querySelector('#audio-panel').innerText.includes('추가 창')")
 p.locator('[data-audio=bluetooth]').first.click()
 p.wait_for_function("document.querySelector('#audio-panel').innerText.includes('Windows에서 원하는')")
 assert all(a in actions for a in ['disconnect','pair','bluetooth'])
 assert not errors, errors
 b.close()
