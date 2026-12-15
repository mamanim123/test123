"""Playwright 가상 마이크로 단발 음성 질문을 검사한다. 네트워크 요청은 로컬에서 대체한다."""
import base64
import os
import tempfile
import threading
import wave
from http.server import SimpleHTTPRequestHandler,ThreadingHTTPServer
from playwright.sync_api import sync_playwright

server=ThreadingHTTPServer(('127.0.0.1',0),SimpleHTTPRequestHandler)
threading.Thread(target=server.serve_forever,daemon=True).start()
with tempfile.TemporaryDirectory() as folder, sync_playwright() as pw:
    filename=os.path.join(folder,'sample.wav')
    with wave.open(filename,'wb') as wav:
        wav.setparams((1,2,16000,0,'NONE',''))
        wav.writeframes(bytes(32000)+os.urandom(32000)+bytes(96000))
    browser=pw.chromium.launch(headless=True,args=['--use-fake-device-for-media-stream',
        '--use-fake-ui-for-media-stream','--use-file-for-fake-audio-capture='+filename])
    p=browser.new_page()
    p.set_default_timeout(9500)
    p.add_init_script("""const get=navigator.mediaDevices.getUserMedia.bind(navigator.mediaDevices);
       navigator.mediaDevices.getUserMedia=async o=>window.held=await get(o)""")
    calls=[]
    def relay(route):
        assert 'x-api-key' not in route.request.headers
        part=route.request.post_data_json['contents'][0]['parts'][1]['inlineData']
        assert part['mimeType']=='audio/wav'
        assert base64.b64decode(part['data']).startswith(b'RIFF')
        calls.append(1)
        route.fulfill(json={'ok':True,'data':{'candidates':[{'content':{'parts':[{'text':'테스트 답변'}]}}]}})
    p.route('**/ai/saved',lambda r:r.fulfill(json={'ok':True,'saved':{'gemini':{'model':'test','checked':'today'}}}))
    p.route('**/ai',relay)
    p.on('dialog',lambda d:d.accept())
    p.goto('http://127.0.0.1:%s/dashboard.html'%server.server_port,wait_until='networkidle')
    p.click('#voice-once')
    p.wait_for_function("document.querySelector('#answer p').textContent==='테스트 답변'")
    assert not p.evaluate('window.held.active')
    assert p.inner_text('#listen')=='음성 시작'
    assert len(calls)==1
    browser.close()
