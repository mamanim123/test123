"""자동 호출 대기와 분리 발화 시험. 오디오와 API 모두 테스트용이다."""
import os
import tempfile
import threading
import wave
from http.server import SimpleHTTPRequestHandler, ThreadingHTTPServer
from playwright.sync_api import sync_playwright

server = ThreadingHTTPServer(('127.0.0.1',0),SimpleHTTPRequestHandler)
threading.Thread(target=server.serve_forever,daemon=True).start()
with tempfile.TemporaryDirectory() as folder, sync_playwright() as pw:
    path = os.path.join(folder,'test.wav')
    with wave.open(path,'wb') as wav:
        wav.setparams((1,2,16000,0,'NONE',''))
        gap=bytes(32000)
        wav.writeframes(gap+os.urandom(22400)+gap+os.urandom(38400)+gap*10)
    browser=pw.chromium.launch(headless=True,args=['--use-fake-device-for-media-stream',
        '--use-fake-ui-for-media-stream','--use-file-for-fake-audio-capture='+path])
    p=browser.new_page()
    p.set_default_timeout(9500)
    p.add_init_script("""window.spoken=[];speechSynthesis.speak=u=>spoken.push(u.text);
      const get=navigator.mediaDevices.getUserMedia.bind(navigator.mediaDevices);
      navigator.mediaDevices.getUserMedia=async o=>window.held=await get(o)""")
    calls=[]
    errors=[]
    def wake(route):
        calls.append('wake')
        route.fulfill(json={'ok':True,'text':'마마 야'})
    def relay(route):
        calls.append('ai')
        parts=route.request.post_data_json['contents'][0]['parts']
        assert '답변만' in parts[0]['text']
        assert parts[1]['inlineData']['mimeType']=='audio/wav'
        route.fulfill(json={'ok':True,'data':{'candidates':[{'content':{'parts':[{'text':'김치찌개 어떠세요?'}]}}]}})
    p.route('**/ai/saved',lambda r:r.fulfill(json={'ok':True,'saved':{'gemini':{'model':'test','checked':'today'}}}))
    p.route('**/voice/command',wake)
    p.route('**/ai',relay)
    p.on('pageerror',lambda e:errors.append(str(e)))
    p.on('dialog',lambda d:d.accept())
    p.goto('http://127.0.0.1:%s/dashboard.html'%server.server_port,wait_until='networkidle')
    assert not p.evaluate('!!window.held')
    p.click('#ai-badge')
    p.check('#auto-wake')
    p.reload(wait_until='networkidle')
    p.click('nav [data-page="2"]')
    p.wait_for_function("document.querySelector('#wake-status').textContent.includes('질문 대기 중')")
    assert p.evaluate('spoken')==[]
    p.wait_for_function('spoken.length>0')
    assert p.evaluate('spoken')==['김치찌개 어떠세요?']
    assert calls==['wake','ai']
    p.click('#listen')
    assert not p.evaluate('held.active')
    p.click('#ai-badge')
    assert not p.is_checked('#auto-wake')
    p.reload(wait_until='networkidle')
    assert not p.evaluate('!!window.held')
    assert not errors,errors
    browser.close()
